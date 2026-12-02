package com.example.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.local.PersonalConsentEntity
import com.example.data.local.ProtonDao
import com.example.data.local.ProtonDatabase
import com.example.data.local.RewardSubmissionEntity
import com.example.data.marketplace.SimOperatorDetector
import com.example.data.remote.FirestoreCustomerRepository
import com.example.domain.model.LocalUserAccount
import com.example.domain.rewards.AiDataQualityReport
import com.example.domain.rewards.AiDataRewardsEngine
import com.example.domain.rewards.ConnectivityCheckResult
import com.example.domain.rewards.ConsentRecord
import com.example.domain.rewards.PersonalInfoFieldType
import com.example.domain.rewards.ResearchCampaign
import com.example.domain.rewards.RewardSubmission
import com.example.domain.rewards.RewardVerificationState
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

class AiDataRewardsRepository(
    private val context: Context,
    private val dao: ProtonDao,
    private val firestoreRepo: FirestoreCustomerRepository,
    private val payoutRepo: DataMarketplaceRepository,
    private val db: ProtonDatabase? = null
) {
    constructor(context: Context, payoutRepo: DataMarketplaceRepository) : this(
        context = context.applicationContext,
        dao = ProtonDatabase.getInstance(context).protonDao(),
        firestoreRepo = FirestoreCustomerRepository(context.applicationContext),
        payoutRepo = payoutRepo,
        db = ProtonDatabase.getInstance(context)
    )

    private val rewardsMutex = Mutex()

    private suspend fun <T> runInTransaction(block: suspend () -> T): T {
        val database = db
        return if (database != null) database.withTransaction { block() } else block()
    }

    val rewardSubmissions: Flow<List<RewardSubmission>> = dao.observeRewardSubmissions().map { rows ->
        rows.map { it.toDomain() }
    }

    val personalConsents: Flow<List<ConsentRecord>> = dao.observePersonalConsents().map { rows ->
        rows.map { it.toDomain() }
    }

    suspend fun submitSurveyResponse(
        user: LocalUserAccount?,
        campaign: ResearchCampaign,
        answers: Map<String, String>,
        adultConfirmed: Boolean
    ): Result<RewardSubmission> = withContext(Dispatchers.IO) {
        val existing = dao.observeRewardSubmissions().first().map { it.toDomain() }
            .filter { user == null || it.userId == user.userId }
        val result = AiDataRewardsEngine.createPendingSurveySubmission(
            user = user,
            campaign = campaign,
            answers = answers,
            adultConfirmed = adultConfirmed,
            existingSubmissions = existing
        )
        if (result.isFailure) return@withContext result

        val submission = result.getOrThrow()
        dao.insertRewardSubmission(submission.toEntity())
        firestoreRepo.syncRewardSubmission(submission)
        payoutRepo.appendAuditLog(
            userId = submission.userId,
            actionType = "SURVEY_SUBMITTED_PENDING",
            entityType = "RewardSubmission",
            entityId = submission.submissionId,
            summary = "Submitted voluntary survey '${campaign.title}' -> PENDING_VERIFICATION (₹0.00 funded until verified)."
        )
        Result.success(submission)
    }

    suspend fun saveConsentedPersonalInfo(
        user: LocalUserAccount?,
        fieldType: PersonalInfoFieldType,
        rawValue: String,
        adultOrGuardianConfirmed: Boolean,
        consentGranted: Boolean
    ): Result<Pair<ConsentRecord, AiDataQualityReport>> = withContext(Dispatchers.IO) {
        if (user == null) {
            return@withContext Result.failure(IllegalStateException("Sign in to your PROTON account to manage consented personal data."))
        }
        if (!adultOrGuardianConfirmed) {
            return@withContext Result.failure(IllegalStateException("Age 18+ or verified parent/guardian consent confirmation is required."))
        }

        val existing = dao.observePersonalConsents().first().map { it.toDomain() }
            .filter { it.userId == user.userId }
        val quality = AiDataRewardsEngine.evaluateAiDataQuality(fieldType, rawValue, existing)
        if (!quality.anonymizationPassed || quality.sensitiveBlockedReason != null) {
            return@withContext Result.failure(
                IllegalArgumentException(quality.sensitiveBlockedReason ?: quality.summary)
            )
        }

        val now = System.currentTimeMillis()
        val existingForField = existing.firstOrNull { it.fieldType == fieldType }
        val consentId = existingForField?.consentId
            ?: "CNS-${UUID.randomUUID().toString().take(8).uppercase(Locale.US)}"
        val record = ConsentRecord(
            consentId = consentId,
            userId = user.userId,
            fieldType = fieldType,
            providedValue = rawValue.trim(),
            purposeExplanation = fieldType.whyRequested,
            accessScope = fieldType.whoCanAccess,
            isAdultOrGuardianConfirmed = true,
            consentGranted = consentGranted,
            anonymizationHash = AiDataRewardsEngine.anonymizeToken(user.userId, fieldType, rawValue),
            qualityScore = (quality.completenessScore + quality.relevanceScore) / 2,
            qualityFeedback = quality.summary,
            withdrawnAtEpochMs = if (consentGranted) null else now,
            createdAtEpochMs = existingForField?.createdAtEpochMs ?: now,
            updatedAtEpochMs = now
        )
        dao.upsertPersonalConsent(record.toEntity())
        firestoreRepo.syncConsentRecord(record)
        payoutRepo.appendAuditLog(
            userId = user.userId,
            actionType = if (consentGranted) "CONSENT_GRANTED_SAVED" else "CONSENT_SAVED_PAUSED",
            entityType = "ConsentRecord",
            entityId = consentId,
            summary = "Saved ${fieldType.fieldLabel} (${record.anonymizationHash}), consent=$consentGranted, quality=${record.qualityScore}%"
        )
        Result.success(record to quality)
    }

    suspend fun withdrawConsentAndPause(
        userId: String?,
        record: ConsentRecord
    ): Result<ConsentRecord> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val updated = record.copy(
            consentGranted = false,
            withdrawnAtEpochMs = now,
            updatedAtEpochMs = now
        )
        dao.upsertPersonalConsent(updated.toEntity())
        firestoreRepo.syncConsentRecord(updated)
        if (!userId.isNullOrBlank()) {
            payoutRepo.appendAuditLog(
                userId = userId,
                actionType = "CONSENT_WITHDRAWN",
                entityType = "ConsentRecord",
                entityId = record.consentId,
                summary = "User withdrew consent for ${record.fieldType.fieldLabel}."
            )
        }
        Result.success(updated)
    }

    suspend fun deletePersonalInfoRecord(
        userId: String?,
        consentId: String,
        fieldLabel: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        dao.deletePersonalConsent(consentId)
        firestoreRepo.deleteCloudConsentRecord(consentId)
        if (!userId.isNullOrBlank()) {
            payoutRepo.appendAuditLog(
                userId = userId,
                actionType = "CONSENT_RECORD_DELETED",
                entityType = "ConsentRecord",
                entityId = consentId,
                summary = "User permanently deleted voluntary contribution ($fieldLabel)."
            )
        }
        Result.success(Unit)
    }

    suspend fun runConnectivityCheck(): ConnectivityCheckResult = withContext(Dispatchers.IO) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = cm?.getNetworkCapabilities(activeNetwork)
        val transport = when {
            caps == null -> "Offline / No Active Network"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi Connected"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Cellular Data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Other Network"
        }
        val metered = cm?.isActiveNetworkMetered ?: true
        val operators = SimOperatorDetector.detectDeviceAndIndianOperators(context)
        val detectedCarrier = operators.firstOrNull { it.detectedOnDevice }?.carrierLabel
            ?: "Not detected without SIM state permission"

        ConnectivityCheckResult(
            checkedAtEpochMs = System.currentTimeMillis(),
            transportLabel = transport,
            isMetered = metered,
            carrierDetected = detectedCarrier,
            complianceStatement = "Educational connectivity status only. PROTON never routes third-party proxy traffic, never shares background SIM bandwidth, and never converts unused mobile plan data into cash."
        )
    }

    suspend fun triggerRewardsSweepWithdrawal(
        user: LocalUserAccount?,
        destination: com.example.domain.marketplace.PayoutDestination?
    ): Result<com.example.domain.marketplace.WithdrawalRecord> = withContext(Dispatchers.IO) {
        rewardsMutex.withLock {
            val uid = user?.userId
            val submissions = dao.observeRewardSubmissions().first().map { it.toDomain() }
                .filter { uid != null && it.userId == uid }
            val consents = dao.observePersonalConsents().first().map { it.toDomain() }
                .filter { uid != null && it.userId == uid }
            val withdrawals = payoutRepo.withdrawals.first()
                .filter { uid != null && it.userId == uid }
            val userRefs = (submissions.map { it.submissionId } + withdrawals.map { it.withdrawalId }).toSet()
            val ledger = payoutRepo.ledgerEntries.first().filter { it.transactionRefId in userRefs }
            val wallet = AiDataRewardsEngine.computeRewardsWalletSummary(submissions, withdrawals, consents, ledger)
            val idempotencyKey = "RWD-WDR-${UUID.randomUUID()}"
            val backendConfigured = com.example.data.marketplace.MarketplaceBackendClient.isBackendConfigured()

            val prepared = AiDataRewardsEngine.initiateRewardSweepWithdrawal(
                user = user,
                destination = destination,
                walletSummary = wallet,
                existingWithdrawals = withdrawals,
                idempotencyKey = idempotencyKey,
                backendConfigured = backendConfigured
            )
            if (prepared.isFailure) return@withLock Result.failure(prepared.exceptionOrNull()!!)

            val (localRecord, reserveEntries) = prepared.getOrThrow()
            val api = com.example.data.marketplace.MarketplaceBackendClient.createServiceOrNull()
                ?: return@withLock Result.failure(IllegalStateException("Reward payout provider backend is not configured (Sandbox Mode)."))

            try {
                val remote = api.initiateWithdrawal(
                    idempotencyKey = idempotencyKey,
                    body = com.example.data.marketplace.InitiateWithdrawalRequestDto(
                        userId = user!!.userId,
                        destinationId = destination!!.destinationId,
                        amountPaise = localRecord.amountPaise
                    )
                )
                val synced = localRecord.copy(
                    withdrawalId = remote.withdrawalId,
                    providerReferenceId = remote.providerReferenceId,
                    providerStatusMessage = remote.providerMessage,
                    estimatedResolutionText = remote.estimatedResolution,
                    status = com.example.domain.marketplace.WithdrawalStatus.entries.firstOrNull {
                        it.name.equals(remote.status, ignoreCase = true)
                    } ?: com.example.domain.marketplace.WithdrawalStatus.PENDING,
                    retryableFailure = remote.retryableFailure,
                    failureCode = remote.failureCode
                )
                runInTransaction {
                    dao.upsertWithdrawal(
                        com.example.data.local.WithdrawalRequestEntity(
                            withdrawalId = synced.withdrawalId,
                            idempotencyKey = synced.idempotencyKey,
                            userId = synced.userId,
                            destinationId = synced.destinationId,
                            methodType = synced.methodType.name,
                            maskedDestination = synced.maskedDestination,
                            amountPaise = synced.amountPaise,
                            workflowStep = synced.workflowStep,
                            status = synced.status.name,
                            providerStatusMessage = synced.providerStatusMessage,
                            estimatedResolutionText = synced.estimatedResolutionText,
                            providerReferenceId = synced.providerReferenceId,
                            createdAtEpochMs = synced.createdAtEpochMs,
                            updatedAtEpochMs = synced.updatedAtEpochMs,
                            retryCount = synced.retryCount,
                            maxRetries = synced.maxRetries,
                            retryableFailure = synced.retryableFailure,
                            failureCode = synced.failureCode
                        )
                    )
                    dao.insertLedgerEntriesIgnoreConflicts(
                        reserveEntries.map {
                            com.example.data.local.DoubleEntryLedgerEntity(
                                entryId = it.entryId,
                                transactionRefId = it.transactionRefId,
                                accountCode = it.accountCode,
                                side = it.side.name,
                                amountPaise = it.amountPaise,
                                currency = it.currency,
                                description = it.description,
                                createdAtEpochMs = it.createdAtEpochMs
                            )
                        }
                    )
                }
                firestoreRepo.syncWithdrawal(synced)
                payoutRepo.appendAuditLog(
                    userId = user.userId,
                    actionType = "REWARD_WITHDRAWAL_INITIATED",
                    entityType = "WithdrawalRecord",
                    entityId = synced.withdrawalId,
                    summary = "Reward sweep ${com.example.domain.marketplace.MarketplaceEngine.formatPaiseToInr(synced.amountPaise)} -> ${synced.maskedDestination} (${synced.status.name})"
                )
                Result.success(synced)
            } catch (e: Exception) {
                Result.failure(
                    IllegalStateException("Withdrawal paused due to network interruption (${e.localizedMessage ?: "timeout"}). Available funded rewards untouched.")
                )
            }
        }
    }

    suspend fun retryFailedRewardWithdrawal(
        user: LocalUserAccount?,
        failedRecord: com.example.domain.marketplace.WithdrawalRecord
    ): Result<com.example.domain.marketplace.WithdrawalRecord> = withContext(Dispatchers.IO) {
        if (user == null || user.userId != failedRecord.userId) {
            return@withContext Result.failure(IllegalStateException("Sign in as the account owner before retrying reward withdrawal."))
        }
        rewardsMutex.withLock {
            val uid = user.userId
            val submissions = dao.observeRewardSubmissions().first().map { it.toDomain() }
                .filter { it.userId == uid }
            val consents = dao.observePersonalConsents().first().map { it.toDomain() }
                .filter { it.userId == uid }
            val withdrawals = payoutRepo.withdrawals.first()
                .filter { it.userId == uid }
            val userRefs = (submissions.map { it.submissionId } + withdrawals.map { it.withdrawalId }).toSet()
            val ledger = payoutRepo.ledgerEntries.first().filter { it.transactionRefId in userRefs }
            val wallet = AiDataRewardsEngine.computeRewardsWalletSummary(submissions, withdrawals, consents, ledger)
            val backendConfigured = com.example.data.marketplace.MarketplaceBackendClient.isBackendConfigured()

            val summaryForRetry = com.example.domain.marketplace.CustomerEarningsSummary(
                totalDataSoldMb = 0L,
                totalGrossSalePaise = wallet.totalVerifiedRewardsPaise,
                totalCustomerEarningsPaise = wallet.totalVerifiedRewardsPaise,
                totalPlatformCommissionPaise = 0L,
                availableBalancePaise = wallet.availableFundedBalancePaise,
                pendingWithdrawalsPaise = wallet.pendingWithdrawalsPaise,
                completedWithdrawalsPaise = wallet.successfullyPaidRewardsPaise,
                failedTransactionsCount = 0,
                reversedTransactionsCount = 0,
                isLedgerBalanced = wallet.isLedgerBalanced,
                pendingOrDisputedSalesPaise = wallet.pendingRewardsPaise
            )

            val prepared = com.example.domain.marketplace.MarketplaceEngine.prepareSafeRetry(
                failedRecord = failedRecord,
                summary = summaryForRetry,
                existingWithdrawals = withdrawals,
                backendConfigured = backendConfigured
            )
            if (prepared.isFailure) return@withLock Result.failure(prepared.exceptionOrNull()!!)

            val (localRetry, reserveEntries) = prepared.getOrThrow()
            val api = com.example.data.marketplace.MarketplaceBackendClient.createServiceOrNull()
                ?: return@withLock Result.failure(IllegalStateException("Reward payout provider backend is offline; safe retry paused."))

            try {
                val remote = api.initiateWithdrawal(
                    idempotencyKey = localRetry.idempotencyKey,
                    body = com.example.data.marketplace.InitiateWithdrawalRequestDto(
                        userId = user.userId,
                        destinationId = localRetry.destinationId,
                        amountPaise = localRetry.amountPaise
                    )
                )
                val synced = localRetry.copy(
                    providerReferenceId = remote.providerReferenceId,
                    providerStatusMessage = remote.providerMessage,
                    estimatedResolutionText = remote.estimatedResolution,
                    status = com.example.domain.marketplace.WithdrawalStatus.entries.firstOrNull {
                        it.name.equals(remote.status, ignoreCase = true)
                    } ?: com.example.domain.marketplace.WithdrawalStatus.PROCESSING,
                    retryableFailure = remote.retryableFailure,
                    failureCode = remote.failureCode,
                    updatedAtEpochMs = System.currentTimeMillis()
                )
                runInTransaction {
                    dao.upsertWithdrawal(
                        com.example.data.local.WithdrawalRequestEntity(
                            withdrawalId = synced.withdrawalId,
                            idempotencyKey = synced.idempotencyKey,
                            userId = synced.userId,
                            destinationId = synced.destinationId,
                            methodType = synced.methodType.name,
                            maskedDestination = synced.maskedDestination,
                            amountPaise = synced.amountPaise,
                            workflowStep = synced.workflowStep,
                            status = synced.status.name,
                            providerStatusMessage = synced.providerStatusMessage,
                            estimatedResolutionText = synced.estimatedResolutionText,
                            providerReferenceId = synced.providerReferenceId,
                            createdAtEpochMs = synced.createdAtEpochMs,
                            updatedAtEpochMs = synced.updatedAtEpochMs,
                            retryCount = synced.retryCount,
                            maxRetries = synced.maxRetries,
                            retryableFailure = synced.retryableFailure,
                            failureCode = synced.failureCode
                        )
                    )
                    dao.insertLedgerEntriesIgnoreConflicts(
                        reserveEntries.map {
                            com.example.data.local.DoubleEntryLedgerEntity(
                                entryId = it.entryId,
                                transactionRefId = it.transactionRefId,
                                accountCode = it.accountCode,
                                side = it.side.name,
                                amountPaise = it.amountPaise,
                                currency = it.currency,
                                description = it.description,
                                createdAtEpochMs = it.createdAtEpochMs
                            )
                        }
                    )
                }
                firestoreRepo.syncWithdrawal(synced)
                payoutRepo.appendAuditLog(
                    userId = user.userId,
                    actionType = "REWARD_WITHDRAWAL_SAFE_RETRY",
                    entityType = "WithdrawalRecord",
                    entityId = synced.withdrawalId,
                    summary = "Reward safe retry #${synced.retryCount} (${synced.status.name})"
                )
                Result.success(synced)
            } catch (e: Exception) {
                Result.failure(
                    IllegalStateException("Reward retry paused due to network interruption (${e.localizedMessage ?: "timeout"}). Available funded balance untouched.")
                )
            }
        }
    }

    private fun RewardSubmissionEntity.toDomain() = RewardSubmission(
        submissionId = submissionId,
        idempotencyKey = idempotencyKey,
        userId = userId,
        campaignId = campaignId,
        campaignTitle = campaignTitle,
        providerName = providerName,
        tierLabel = tierLabel,
        estimatedPaise = estimatedPaise,
        verifiedFundedPaise = verifiedFundedPaise,
        verificationState = RewardVerificationState.entries.firstOrNull { it.name == verificationState }
            ?: RewardVerificationState.PENDING_VERIFICATION,
        answersSummary = answersSummary,
        qualityScore = qualityScore,
        statusNote = statusNote,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs
    )

    private fun RewardSubmission.toEntity() = RewardSubmissionEntity(
        submissionId = submissionId,
        idempotencyKey = idempotencyKey,
        userId = userId,
        campaignId = campaignId,
        campaignTitle = campaignTitle,
        providerName = providerName,
        tierLabel = tierLabel,
        estimatedPaise = estimatedPaise,
        verifiedFundedPaise = verifiedFundedPaise,
        verificationState = verificationState.name,
        answersSummary = answersSummary,
        qualityScore = qualityScore,
        statusNote = statusNote,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs
    )

    private fun PersonalConsentEntity.toDomain() = ConsentRecord(
        consentId = consentId,
        userId = userId,
        fieldType = PersonalInfoFieldType.entries.firstOrNull { it.name == fieldType }
            ?: PersonalInfoFieldType.LANGUAGE_PREFERENCE,
        providedValue = providedValue,
        purposeExplanation = purposeExplanation,
        accessScope = accessScope,
        isAdultOrGuardianConfirmed = isAdultOrGuardianConfirmed,
        consentGranted = consentGranted,
        anonymizationHash = anonymizationHash,
        qualityScore = qualityScore,
        qualityFeedback = qualityFeedback,
        withdrawnAtEpochMs = withdrawnAtEpochMs,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs
    )

    private fun ConsentRecord.toEntity() = PersonalConsentEntity(
        consentId = consentId,
        userId = userId,
        fieldType = fieldType.name,
        providedValue = providedValue,
        purposeExplanation = purposeExplanation,
        accessScope = accessScope,
        isAdultOrGuardianConfirmed = isAdultOrGuardianConfirmed,
        consentGranted = consentGranted,
        anonymizationHash = anonymizationHash,
        qualityScore = qualityScore,
        qualityFeedback = qualityFeedback,
        withdrawnAtEpochMs = withdrawnAtEpochMs,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs
    )
}
