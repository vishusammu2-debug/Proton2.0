package com.example.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.example.data.local.AuditLogEntity
import com.example.data.local.DataSaleTransactionEntity
import com.example.data.local.DoubleEntryLedgerEntity
import com.example.data.local.PayoutDestinationEntity
import com.example.data.local.PayoutVaultCrypto
import com.example.data.local.PersonalConsentEntity
import com.example.data.local.ProtonDao
import com.example.data.local.ProtonDatabase
import com.example.data.local.RewardSubmissionEntity
import com.example.data.local.SupportComplaintEntity
import com.example.data.local.WithdrawalRequestEntity
import com.example.data.marketplace.InitiateSaleRequestDto
import com.example.data.marketplace.InitiateWithdrawalRequestDto
import com.example.data.marketplace.MarketplaceBackendClient
import com.example.data.marketplace.MarketplaceNotificationHelper
import com.example.data.marketplace.SimOperatorDetector
import com.example.data.remote.CloudRehydrationBundle
import com.example.data.remote.FirestoreCustomerRepository
import com.example.domain.marketplace.AuditLogEntry
import com.example.domain.marketplace.AutoWithdrawalEvaluation
import com.example.domain.marketplace.DataPlanCategory
import com.example.domain.marketplace.DataSaleStatus
import com.example.domain.marketplace.DataSaleTransaction
import com.example.domain.marketplace.DataSellTier
import com.example.domain.marketplace.DestinationVerificationStatus
import com.example.domain.marketplace.LedgerEntry
import com.example.domain.marketplace.LedgerEntrySide
import com.example.domain.marketplace.MarketplaceEngine
import com.example.domain.marketplace.OwnerSettlementConfig
import com.example.domain.marketplace.OwnerSettlementStatus
import com.example.domain.marketplace.PayoutDestination
import com.example.domain.marketplace.PayoutMethodType
import com.example.domain.marketplace.SimOperatorCompatibility
import com.example.domain.marketplace.SimOperatorId
import com.example.domain.marketplace.SupportComplaintTicket
import com.example.domain.marketplace.SupportTicketCategory
import com.example.domain.marketplace.SupportTicketStatus
import com.example.domain.marketplace.WithdrawalRecord
import com.example.domain.marketplace.WithdrawalStatus
import com.example.domain.model.LocalUserAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

data class BackendMarketplaceSyncResult(
    val backendConfigured: Boolean,
    val backendReachable: Boolean,
    val pricingTiers: List<DataSellTier>,
    val operators: List<SimOperatorCompatibility>,
    val ownerConfig: OwnerSettlementConfig,
    val statusNotice: String
)

class DataMarketplaceRepository(
    private val context: Context,
    private val dao: ProtonDao,
    private val firestoreRepo: FirestoreCustomerRepository,
    private val db: ProtonDatabase? = null
) {
    constructor(context: Context) : this(
        context = context.applicationContext,
        dao = ProtonDatabase.getInstance(context).protonDao(),
        firestoreRepo = FirestoreCustomerRepository(context.applicationContext),
        db = ProtonDatabase.getInstance(context)
    )

    private val marketplaceMutex = Mutex()

    private suspend fun <T> runInTransaction(block: suspend () -> T): T {
        val database = db
        return if (database != null) database.withTransaction { block() } else block()
    }

    val dataSales: Flow<List<DataSaleTransaction>> = dao.observeDataSales().map { list ->
        list.map { it.toDomain() }
    }

    val payoutDestinations: Flow<List<PayoutDestination>> = dao.observePayoutDestinations().map { list ->
        list.map { it.toDomain() }
    }

    val withdrawals: Flow<List<WithdrawalRecord>> = dao.observeWithdrawals().map { list ->
        list.map { it.toDomain() }
    }

    val ledgerEntries: Flow<List<LedgerEntry>> = dao.observeLedgerEntries().map { list ->
        list.map { it.toDomain() }
    }

    val supportTickets: Flow<List<SupportComplaintTicket>> = dao.observeSupportTickets().map { list ->
        list.map { it.toDomain() }
    }

    val auditLogs: Flow<List<AuditLogEntry>> = dao.observeAuditLogs().map { list ->
        list.map { it.toDomain() }
    }

    /**
     * Rehydrates Room cache from Firestore permanent storage after reinstall or device migration.
     */
    suspend fun rehydrateFromCloud(): Result<CloudRehydrationBundle> = withContext(Dispatchers.IO) {
        val result = firestoreRepo.rehydrateCustomerWorkspace()
        result.onSuccess { bundle ->
            val existingConsentsById = dao.observePersonalConsents().first().associateBy { it.consentId }
            runInTransaction {
                bundle.destinations.forEach { dao.upsertPayoutDestination(it.toEntity()) }
                bundle.sales.forEach { dao.upsertDataSale(it.toEntity()) }
                bundle.withdrawals.forEach { dao.upsertWithdrawal(it.toEntity()) }
                if (bundle.ledgerEntries.isNotEmpty()) {
                    dao.insertLedgerEntriesIgnoreConflicts(bundle.ledgerEntries.map { it.toEntity() })
                }
                bundle.supportTickets.forEach { dao.upsertSupportTicket(it.toEntity()) }
                dao.insertAuditLogs(bundle.auditLogs.map { it.toEntity() })
                bundle.rewardSubmissions.forEach { sub ->
                    dao.upsertRewardSubmission(
                        RewardSubmissionEntity(
                            submissionId = sub.submissionId,
                            idempotencyKey = sub.idempotencyKey,
                            userId = sub.userId,
                            campaignId = sub.campaignId,
                            campaignTitle = sub.campaignTitle,
                            providerName = sub.providerName,
                            tierLabel = sub.tierLabel,
                            estimatedPaise = sub.estimatedPaise,
                            verifiedFundedPaise = sub.verifiedFundedPaise,
                            verificationState = sub.verificationState.name,
                            answersSummary = sub.answersSummary,
                            qualityScore = sub.qualityScore,
                            statusNote = sub.statusNote,
                            createdAtEpochMs = sub.createdAtEpochMs,
                            updatedAtEpochMs = sub.updatedAtEpochMs
                        )
                    )
                }
                bundle.consentRecords.forEach { rec ->
                    val preservedValue = existingConsentsById[rec.consentId]?.providedValue.orEmpty()
                    dao.upsertPersonalConsent(
                        PersonalConsentEntity(
                            consentId = rec.consentId,
                            userId = rec.userId,
                            fieldType = rec.fieldType.name,
                            providedValue = preservedValue,
                            purposeExplanation = rec.purposeExplanation,
                            accessScope = rec.accessScope,
                            isAdultOrGuardianConfirmed = rec.isAdultOrGuardianConfirmed,
                            consentGranted = rec.consentGranted,
                            anonymizationHash = rec.anonymizationHash,
                            qualityScore = rec.qualityScore,
                            qualityFeedback = rec.qualityFeedback,
                            withdrawnAtEpochMs = rec.withdrawnAtEpochMs,
                            createdAtEpochMs = rec.createdAtEpochMs,
                            updatedAtEpochMs = rec.updatedAtEpochMs
                        )
                    )
                }
            }
        }
        result
    }

    suspend fun appendAuditLog(
        userId: String,
        actionType: String,
        entityType: String,
        entityId: String,
        summary: String,
        beforeState: String? = null,
        afterState: String? = null
    ) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val localEntry = AuditLogEntry(
            logId = "AUD-${UUID.randomUUID().toString().take(10).uppercase(Locale.US)}",
            userId = userId,
            actorUid = userId,
            actionType = actionType,
            entityType = entityType,
            entityId = entityId,
            summary = summary,
            beforeState = beforeState,
            afterState = afterState,
            createdAtEpochMs = now
        )
        dao.insertAuditLog(localEntry.toEntity())
        firestoreRepo.recordAuditLog(
            userId = userId,
            actionType = actionType,
            entityType = entityType,
            entityId = entityId,
            summary = summary,
            beforeState = beforeState,
            afterState = afterState
        )
    }

    suspend fun refreshMarketplaceMetadata(): BackendMarketplaceSyncResult = withContext(Dispatchers.IO) {
        val api = MarketplaceBackendClient.createServiceOrNull()
        if (api == null) {
            val operators = SimOperatorDetector.detectDeviceAndIndianOperators(context)
            return@withContext BackendMarketplaceSyncResult(
                backendConfigured = false,
                backendReachable = false,
                pricingTiers = MarketplaceEngine.DEFAULT_PRICING_TIERS,
                operators = operators,
                ownerConfig = OwnerSettlementConfig(),
                statusNotice = "Sandbox Mode: Official telecom partner APIs & merchant payout gateway are not configured yet. Automatic payouts unlock at ₹200.00 once live providers are authorized."
            )
        }

        return@withContext try {
            val remote = api.fetchMarketplaceConfig()
            val tiers = remote.pricingTiers
                .filter { it.dataMb > 0 && it.pricePaise > 0 }
                .map {
                    DataSellTier(
                        tierId = it.tierId,
                        dataMb = it.dataMb,
                        label = it.label,
                        pricePaise = it.pricePaise,
                        updatedByAdminEpochMs = it.updatedByAdminEpochMs,
                        pricingSource = "Admin-Configured via PROTON Backend",
                        planCategory = DataPlanCategory.FIXED_QUOTA,
                        resalePermittedByOperator = true
                    )
                }
                .ifEmpty { MarketplaceEngine.DEFAULT_PRICING_TIERS }

            val authorizedMap = remote.operators
                .filter { it.authorized && it.transferableDataMb > 0 }
                .mapNotNull { dto ->
                    val id = SimOperatorId.entries.firstOrNull { it.name.equals(dto.operatorId, ignoreCase = true) }
                    id?.let { it to dto.transferableDataMb }
                }
                .toMap()

            val unlimitedAllowedSet = remote.operators
                .filter { it.authorized && it.unlimitedResalePermitted }
                .mapNotNull { dto ->
                    SimOperatorId.entries.firstOrNull { it.name.equals(dto.operatorId, ignoreCase = true) }
                }
                .toSet()

            val operators = SimOperatorDetector.detectDeviceAndIndianOperators(
                context = context,
                backendAuthorizedOperators = authorizedMap,
                unlimitedPermittedOperators = unlimitedAllowedSet
            )
            val ownerConfig = OwnerSettlementConfig(
                upiId = "9980536289-1@naviaxis",
                ownershipVerified = remote.ownerUpiVerified,
                accountHolderAuthorized = remote.ownerAuthorizationObtained,
                providerApproved = remote.payoutProviderApproved,
                providerName = if (remote.payoutProviderApproved) "Approved Merchant Payout Gateway" else "Awaiting Merchant Provider Approval"
            )
            BackendMarketplaceSyncResult(
                backendConfigured = true,
                backendReachable = true,
                pricingTiers = tiers,
                operators = operators,
                ownerConfig = ownerConfig,
                statusNotice = "Connected to PROTON Marketplace backend. Operator eligibility, unlimited-plan checks, and admin pricing synced."
            )
        } catch (e: Exception) {
            val operators = SimOperatorDetector.detectDeviceAndIndianOperators(context)
            BackendMarketplaceSyncResult(
                backendConfigured = true,
                backendReachable = false,
                pricingTiers = MarketplaceEngine.DEFAULT_PRICING_TIERS,
                operators = operators,
                ownerConfig = OwnerSettlementConfig(),
                statusNotice = "Backend unreachable (${e.localizedMessage ?: "network interruption"}). Real-money selling paused safely until server connection recovers."
            )
        }
    }

    suspend fun savePayoutDestination(
        user: LocalUserAccount?,
        existingDestinationId: String? = null,
        methodType: PayoutMethodType,
        accountHolderName: String,
        bankAccountNumber: String,
        ifscCode: String,
        upiId: String,
        mobileNumber: String,
        kycAttested: Boolean,
        adultOrGuardianConfirmed: Boolean
    ): Result<PayoutDestination> = withContext(Dispatchers.Default) {
        if (user == null) {
            return@withContext Result.failure(IllegalStateException("Sign in before adding payout details."))
        }
        if (!PayoutVaultCrypto.isValidAccountHolderName(accountHolderName)) {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid account holder name (letters, spaces, or periods only)."))
        }

        val digitsOnly = bankAccountNumber.replace(Regex("[\\s-]"), "")
        if (!PayoutVaultCrypto.isValidBankAccountNumber(digitsOnly)) {
            return@withContext Result.failure(IllegalArgumentException("Bank account number must be 9–18 digits."))
        }

        val normIfsc = ifscCode.trim().uppercase(Locale.US)
        if (!PayoutVaultCrypto.isValidIfsc(normIfsc)) {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid 11-character Indian IFSC code (e.g., HDFC0001234)."))
        }

        val cleanUpi = upiId.trim()
        if (!PayoutVaultCrypto.isValidUpiVpa(cleanUpi)) {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid UPI ID (e.g., name@bank). Never enter a UPI PIN."))
        }
        if (PayoutVaultCrypto.conflictsWithOwnerSettlement(cleanUpi)) {
            return@withContext Result.failure(IllegalArgumentException("Customer payout UPI must remain separate from the PROTON platform owner settlement account."))
        }

        val cleanMobile = mobileNumber.trim()
        if (!PayoutVaultCrypto.isValidMobileNumber(cleanMobile)) {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid Indian (+91) or E.164 mobile number."))
        }

        val maskedAccount = PayoutVaultCrypto.maskAccountNumber(digitsOnly)
        val maskedUpi = PayoutVaultCrypto.maskUpiId(cleanUpi)
        val maskedMobile = PayoutVaultCrypto.maskMobileNumber(cleanMobile)
        val primaryMasked = if (methodType == PayoutMethodType.UPI) maskedUpi else maskedAccount

        val rawSecretPayload = "CUST|${methodType.name}|${accountHolderName.trim()}|$digitsOnly|$normIfsc|$cleanUpi|$cleanMobile"
        val encrypted = PayoutVaultCrypto.encryptSensitiveField(rawSecretPayload)
        val now = System.currentTimeMillis()
        val destId = existingDestinationId?.takeIf { it.isNotBlank() }
            ?: "DEST-${UUID.randomUUID().toString().take(8).uppercase(Locale.US)}"

        val status = if (kycAttested && adultOrGuardianConfirmed && user.phoneVerified) {
            DestinationVerificationStatus.PENDING_PROVIDER_CHECK
        } else {
            DestinationVerificationStatus.UNVERIFIED_KYC_REQUIRED
        }
        val note = when {
            !user.phoneVerified ->
                "Encrypted with AES-256-GCM. Verify mobile number via backend OTP and complete payment-provider penny-drop before payouts."
            status == DestinationVerificationStatus.PENDING_PROVIDER_CHECK ->
                "Encrypted with AES-256-GCM. Penny-drop / VPA beneficiary verification requires connected payment provider."
            else ->
                "Encrypted with AES-256-GCM. Complete KYC & adult/guardian eligibility confirmation before payout."
        }

        val entity = PayoutDestinationEntity(
            destinationId = destId,
            userId = user.userId,
            methodType = methodType.name,
            accountHolderName = accountHolderName.trim(),
            maskedAccountOrUpi = primaryMasked,
            maskedUpiId = maskedUpi,
            ifscCode = normIfsc,
            maskedMobileNumber = maskedMobile,
            mobileVerified = user.phoneVerified,
            encryptedPayload = encrypted,
            kycAttested = kycAttested,
            adultOrGuardianConfirmed = adultOrGuardianConfirmed,
            verificationStatus = status.name,
            verificationNote = note,
            updatedAtEpochMs = now
        )
        dao.upsertPayoutDestination(entity)
        val domain = entity.toDomain()
        firestoreRepo.syncPayoutDestination(domain)
        appendAuditLog(
            userId = user.userId,
            actionType = if (existingDestinationId != null) "PAYOUT_DEST_UPDATED" else "PAYOUT_DEST_CREATED",
            entityType = "PayoutDestination",
            entityId = destId,
            summary = "Saved encrypted payout details ($primaryMasked / $maskedUpi), status=${status.name}"
        )
        Result.success(domain)
    }

    suspend fun removePayoutDestination(userId: String?, destinationId: String) = withContext(Dispatchers.IO) {
        dao.deletePayoutDestination(destinationId)
        firestoreRepo.removeCloudPayoutDestination(destinationId)
        if (!userId.isNullOrBlank()) {
            appendAuditLog(
                userId = userId,
                actionType = "PAYOUT_DEST_REMOVED",
                entityType = "PayoutDestination",
                entityId = destinationId,
                summary = "Customer removed payout destination $destinationId."
            )
        }
    }

    suspend fun submitDataSale(
        user: LocalUserAccount?,
        operator: SimOperatorCompatibility,
        tier: DataSellTier,
        ownerConfig: OwnerSettlementConfig
    ): Result<DataSaleTransaction> = withContext(Dispatchers.IO) {
        val backendConfigured = MarketplaceBackendClient.isBackendConfigured()
        val validationError = MarketplaceEngine.validateSalePreconditions(
            user = user,
            operator = operator,
            tier = tier,
            backendConfigured = backendConfigured
        )
        if (validationError != null) {
            return@withContext Result.failure(IllegalStateException(validationError))
        }
        val api = MarketplaceBackendClient.createServiceOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Backend service unavailable."))

        val idempotencyKey = "SALE-${UUID.randomUUID()}"
        val now = System.currentTimeMillis()
        return@withContext try {
            val res = api.initiateDataSale(
                idempotencyKey = idempotencyKey,
                body = InitiateSaleRequestDto(
                    userId = user!!.userId,
                    operatorId = operator.operatorId.name,
                    tierId = tier.tierId,
                    expectedPricePaise = tier.pricePaise,
                    planCategory = tier.planCategory.name
                )
            )
            val draft = DataSaleTransaction(
                transactionId = res.transactionId,
                idempotencyKey = idempotencyKey,
                userId = user.userId,
                operatorId = operator.operatorId,
                dataMb = tier.dataMb,
                grossPaise = res.grossPaise,
                customerSharePaise = 0L,
                platformCommissionPaise = 0L,
                splitApplied = false,
                serverVerified = false,
                operatorRefId = res.operatorReferenceId,
                status = DataSaleStatus.OPERATOR_TRANSFER_PENDING,
                ownerSettlementStatus = OwnerSettlementStatus.UNVERIFIED_AUTHORIZATION_REQUIRED,
                statusNote = res.message,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
                planCategory = tier.planCategory
            )

            val existingEntries = dao.observeLedgerEntries().first().map { it.toDomain() }
            if (res.status.equals("VERIFIED_SUCCESS", ignoreCase = true) && !res.operatorReferenceId.isNullOrBlank()) {
                val applied = MarketplaceEngine.applyVerifiedDataSale(
                    tx = draft,
                    operatorTransferConfirmed = true,
                    serverSignatureVerified = true,
                    operatorReferenceId = res.operatorReferenceId,
                    ownerConfig = ownerConfig,
                    existingEntries = existingEntries,
                    nowMs = now
                ).getOrThrow()
                runInTransaction {
                    dao.upsertDataSale(applied.first.toEntity())
                    dao.insertLedgerEntriesIgnoreConflicts(applied.second.map { it.toEntity() })
                }
                appendAuditLog(
                    userId = user.userId,
                    actionType = "DATA_SALE_VERIFIED",
                    entityType = "DataSaleTransaction",
                    entityId = applied.first.transactionId,
                    summary = "Verified sale ${applied.first.dataMb}MB (${applied.first.operatorId.displayName}) gross=${MarketplaceEngine.formatPaiseToInr(applied.first.grossPaise)} customer=${MarketplaceEngine.formatPaiseToInr(applied.first.customerSharePaise)}"
                )
                // Evaluate automatic ₹200 full-balance sweep after verified credit
                maybeTriggerAutoSweepAfterSale(user)
                Result.success(applied.first)
            } else {
                dao.upsertDataSale(draft.toEntity())
                appendAuditLog(
                    userId = user.userId,
                    actionType = "DATA_SALE_PENDING",
                    entityType = "DataSaleTransaction",
                    entityId = draft.transactionId,
                    summary = "Sale awaiting telecom verification: ${draft.statusNote}"
                )
                Result.success(draft)
            }
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException("Network/backend error during data transfer (${e.localizedMessage ?: "unavailable"}). No data sold and no balance credited.")
            )
        }
    }

    private suspend fun maybeTriggerAutoSweepAfterSale(user: LocalUserAccount) {
        val destinations = dao.observePayoutDestinations().first().map { it.toDomain() }
        val verifiedDest = destinations.firstOrNull {
            it.userId == user.userId &&
                it.verificationStatus == DestinationVerificationStatus.VERIFIED &&
                it.mobileVerified
        } ?: return
        triggerAutoFullSweepWithdrawal(user = user, destination = verifiedDest)
    }

    /**
     * Triggers an automatic full-balance withdrawal sweep (minimum ₹200 / 20,000 paise).
     * Never caps at ₹200 — sweeps 100% of verified available balance (e.g. ₹200, ₹350, ₹850).
     */
    suspend fun triggerAutoFullSweepWithdrawal(
        user: LocalUserAccount?,
        destination: PayoutDestination?
    ): Result<WithdrawalRecord> = withContext(Dispatchers.IO) {
        marketplaceMutex.withLock {
            val uid = user?.userId
            val sales = dao.observeDataSales().first().map { it.toDomain() }
                .filter { uid != null && it.userId == uid }
            val withdrawals = dao.observeWithdrawals().first().map { it.toDomain() }
                .filter { uid != null && it.userId == uid }
            val userRefs = (sales.map { it.transactionId } + withdrawals.map { it.withdrawalId }).toSet()
            val ledger = dao.observeLedgerEntries().first().map { it.toDomain() }
                .filter { it.transactionRefId in userRefs }
            val summary = MarketplaceEngine.computeEarningsSummary(sales, withdrawals, ledger)
            val idempotencyKey = "AUTO-WDR-${UUID.randomUUID()}"

            val prepared = MarketplaceEngine.triggerAutomaticFullSweepWithdrawal(
                user = user,
                destination = destination,
                summary = summary,
                existingWithdrawals = withdrawals,
                idempotencyKey = idempotencyKey,
                backendConfigured = MarketplaceBackendClient.isBackendConfigured()
            )
            if (prepared.isFailure) {
                return@withLock Result.failure(prepared.exceptionOrNull()!!)
            }
            val (localRecord, reserveEntries) = prepared.getOrThrow()
            val api = MarketplaceBackendClient.createServiceOrNull()
                ?: return@withLock Result.failure(IllegalStateException("Backend service unavailable."))

            try {
                val remote = api.initiateWithdrawal(
                    idempotencyKey = idempotencyKey,
                    body = InitiateWithdrawalRequestDto(
                        userId = user!!.userId,
                        destinationId = destination!!.destinationId,
                        amountPaise = localRecord.amountPaise
                    )
                )
                val syncedRecord = localRecord.copy(
                    withdrawalId = remote.withdrawalId,
                    providerReferenceId = remote.providerReferenceId,
                    providerStatusMessage = remote.providerMessage,
                    estimatedResolutionText = remote.estimatedResolution,
                    status = parseWithdrawalStatus(remote.status),
                    retryableFailure = remote.retryableFailure,
                    failureCode = remote.failureCode
                )
                runInTransaction {
                    dao.upsertWithdrawal(syncedRecord.toEntity())
                    dao.insertLedgerEntriesIgnoreConflicts(reserveEntries.map { it.toEntity() })
                }
                firestoreRepo.syncWithdrawal(syncedRecord)
                appendAuditLog(
                    userId = user.userId,
                    actionType = "AUTO_WITHDRAWAL_INITIATED",
                    entityType = "WithdrawalRecord",
                    entityId = syncedRecord.withdrawalId,
                    summary = "Full-balance sweep ${MarketplaceEngine.formatPaiseToInr(syncedRecord.amountPaise)} -> ${syncedRecord.maskedDestination} (${syncedRecord.status.name})"
                )
                if (syncedRecord.status == WithdrawalStatus.SUCCESSFUL || syncedRecord.status == WithdrawalStatus.FAILED) {
                    emitPayoutNotification(syncedRecord)
                }
                Result.success(syncedRecord)
            } catch (e: Exception) {
                Result.failure(
                    IllegalStateException("Automatic withdrawal paused due to network interruption (${e.localizedMessage ?: "timeout"}). Available balance untouched.")
                )
            }
        }
    }

    suspend fun retryFailedWithdrawal(
        user: LocalUserAccount?,
        failedRecord: WithdrawalRecord
    ): Result<WithdrawalRecord> = withContext(Dispatchers.IO) {
        if (user == null || user.userId != failedRecord.userId) {
            return@withContext Result.failure(IllegalStateException("Authenticated customer match required to retry payout."))
        }
        marketplaceMutex.withLock {
            val uid = user.userId
            val sales = dao.observeDataSales().first().map { it.toDomain() }
                .filter { it.userId == uid }
            val withdrawals = dao.observeWithdrawals().first().map { it.toDomain() }
                .filter { it.userId == uid }
            val userRefs = (sales.map { it.transactionId } + withdrawals.map { it.withdrawalId }).toSet()
            val ledger = dao.observeLedgerEntries().first().map { it.toDomain() }
                .filter { it.transactionRefId in userRefs }
            val summary = MarketplaceEngine.computeEarningsSummary(sales, withdrawals, ledger)

            val prep = MarketplaceEngine.prepareSafeRetry(
                failedRecord = failedRecord,
                summary = summary,
                existingWithdrawals = withdrawals,
                backendConfigured = MarketplaceBackendClient.isBackendConfigured()
            )
            if (prep.isFailure) return@withLock Result.failure(prep.exceptionOrNull()!!)
            val (retryRecord, reserveEntries) = prep.getOrThrow()
            val api = MarketplaceBackendClient.createServiceOrNull()
                ?: return@withLock Result.failure(IllegalStateException("Backend service unavailable."))

            try {
                val remote = api.initiateWithdrawal(
                    idempotencyKey = retryRecord.idempotencyKey,
                    body = InitiateWithdrawalRequestDto(
                        userId = user.userId,
                        destinationId = retryRecord.destinationId,
                        amountPaise = retryRecord.amountPaise
                    )
                )
                val updated = retryRecord.copy(
                    providerReferenceId = remote.providerReferenceId,
                    providerStatusMessage = remote.providerMessage,
                    estimatedResolutionText = remote.estimatedResolution,
                    status = parseWithdrawalStatus(remote.status),
                    retryableFailure = remote.retryableFailure,
                    failureCode = remote.failureCode,
                    updatedAtEpochMs = System.currentTimeMillis()
                )
                runInTransaction {
                    dao.upsertWithdrawal(updated.toEntity())
                    dao.insertLedgerEntriesIgnoreConflicts(reserveEntries.map { it.toEntity() })
                }
                firestoreRepo.syncWithdrawal(updated)
                appendAuditLog(
                    userId = user.userId,
                    actionType = "WITHDRAWAL_SAFE_RETRY",
                    entityType = "WithdrawalRecord",
                    entityId = updated.withdrawalId,
                    summary = "Retry #${updated.retryCount} submitted for ${MarketplaceEngine.formatPaiseToInr(updated.amountPaise)}: ${updated.status.name}"
                )
                if (updated.status == WithdrawalStatus.SUCCESSFUL || updated.status == WithdrawalStatus.FAILED) {
                    emitPayoutNotification(updated)
                }
                Result.success(updated)
            } catch (e: Exception) {
                Result.failure(
                    IllegalStateException("Safe retry paused due to network interruption (${e.localizedMessage ?: "timeout"}). Balance preserved.")
                )
            }
        }
    }

    suspend fun reconcilePendingWithdrawals(userId: String? = null): Result<String> = withContext(Dispatchers.IO) {
        val api = MarketplaceBackendClient.createServiceOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Cannot reconcile pending payouts while backend service is unconfigured."))
        marketplaceMutex.withLock {
            val pending = dao.observeWithdrawals().first()
                .map { it.toDomain() }
                .filter {
                    (userId == null || it.userId == userId) &&
                        (it.status == WithdrawalStatus.PROCESSING || it.status == WithdrawalStatus.PENDING)
                }
            if (pending.isEmpty()) {
                return@withLock Result.success("All withdrawals are already reconciled.")
            }
            var updatedCount = 0
            val processedIds = mutableSetOf<String>()
            for (item in pending) {
                if (!MarketplaceBackendClient.isValidResourceId(item.withdrawalId)) continue
                runCatching {
                    val remote = api.fetchWithdrawalStatus(item.withdrawalId)
                    val targetStatus = parseWithdrawalStatus(remote.status)
                    if (targetStatus != item.status) {
                        val ledger = dao.observeLedgerEntries().first().map { it.toDomain() }
                        val res = MarketplaceEngine.applyPayoutWebhookCallback(
                            record = item,
                            callbackEventId = "POLL-${item.withdrawalId}-${remote.status}",
                            processedCallbackIds = processedIds,
                            newStatus = targetStatus,
                            providerReferenceId = remote.providerReferenceId,
                            providerMessage = remote.providerMessage,
                            estimatedResolution = remote.estimatedResolution,
                            existingEntries = ledger,
                            retryableFailure = remote.retryableFailure,
                            failureCode = remote.failureCode
                        )
                        if (res.isSuccess) {
                            val (updated, entries) = res.getOrThrow()
                            runInTransaction {
                                dao.upsertWithdrawal(updated.toEntity())
                                if (entries.isNotEmpty()) {
                                    dao.insertLedgerEntriesIgnoreConflicts(entries.map { it.toEntity() })
                                }
                            }
                            firestoreRepo.syncWithdrawal(updated)
                            appendAuditLog(
                                userId = updated.userId,
                                actionType = "WITHDRAWAL_STATUS_${updated.status.name}",
                                entityType = "WithdrawalRecord",
                                entityId = updated.withdrawalId,
                                summary = "Status ${item.status.name} -> ${updated.status.name}: ${updated.providerStatusMessage}"
                            )
                            if (updated.status == WithdrawalStatus.SUCCESSFUL ||
                                updated.status == WithdrawalStatus.FAILED ||
                                updated.status == WithdrawalStatus.REVERSED
                            ) {
                                emitPayoutNotification(updated)
                            }
                            updatedCount++
                        }
                    }
                }
            }
            Result.success("Reconciliation checked ${pending.size} pending payout(s); updated $updatedCount.")
        }
    }

    private fun emitPayoutNotification(record: WithdrawalRecord) {
        val amountText = MarketplaceEngine.formatPaiseToInr(record.amountPaise)
        val title = when (record.status) {
            WithdrawalStatus.SUCCESSFUL -> "PROTON Payout Successful ($amountText)"
            WithdrawalStatus.FAILED -> "PROTON Payout Failed ($amountText)"
            WithdrawalStatus.REVERSED -> "PROTON Payout Reversed ($amountText)"
            else -> "PROTON Payout Update ($amountText)"
        }
        val body = "${record.withdrawalId} -> ${record.maskedDestination}: ${record.providerStatusMessage}"
        MarketplaceNotificationHelper.notifyPayoutStatus(
            context = context,
            title = title,
            message = body,
            notificationId = record.withdrawalId.hashCode()
        )
    }

    suspend fun submitSupportComplaint(
        userId: String?,
        category: SupportTicketCategory,
        relatedTxId: String?,
        subject: String,
        description: String
    ): Result<SupportComplaintTicket> = withContext(Dispatchers.IO) {
        if (subject.trim().length < 4) {
            return@withContext Result.failure(IllegalArgumentException("Please enter a short complaint subject (at least 4 characters)."))
        }
        if (description.trim().length < 10) {
            return@withContext Result.failure(IllegalArgumentException("Please describe the issue in at least 10 characters."))
        }
        val now = System.currentTimeMillis()
        val backendConfigured = MarketplaceBackendClient.isBackendConfigured()
        val ticket = SupportComplaintTicket(
            ticketId = "SUP-${UUID.randomUUID().toString().take(8).uppercase(Locale.US)}",
            userId = userId ?: "guest",
            category = category,
            relatedTxId = relatedTxId?.trim()?.takeIf { it.isNotEmpty() },
            subject = subject.trim(),
            description = description.trim(),
            status = if (backendConfigured) SupportTicketStatus.SUBMITTED else SupportTicketStatus.LOCAL_DRAFT_PENDING_SYNC,
            createdAtEpochMs = now
        )
        dao.upsertSupportTicket(ticket.toEntity())
        firestoreRepo.syncSupportTicket(ticket)
        if (!userId.isNullOrBlank()) {
            appendAuditLog(
                userId = userId,
                actionType = "SUPPORT_TICKET_CREATED",
                entityType = "SupportTicket",
                entityId = ticket.ticketId,
                summary = "${ticket.category.label}: ${ticket.subject}"
            )
        }
        Result.success(ticket)
    }

    private fun parseWithdrawalStatus(raw: String): WithdrawalStatus {
        return WithdrawalStatus.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
            ?: WithdrawalStatus.PENDING
    }

    private fun DataSaleTransactionEntity.toDomain() = DataSaleTransaction(
        transactionId = transactionId,
        idempotencyKey = idempotencyKey,
        userId = userId,
        operatorId = SimOperatorId.entries.firstOrNull { it.name == operatorId } ?: SimOperatorId.OTHER,
        dataMb = dataMb,
        grossPaise = grossPaise,
        customerSharePaise = customerSharePaise,
        platformCommissionPaise = platformCommissionPaise,
        splitApplied = splitApplied,
        serverVerified = serverVerified,
        operatorRefId = operatorRefId,
        status = DataSaleStatus.entries.firstOrNull { it.name == status } ?: DataSaleStatus.FAILED,
        ownerSettlementStatus = OwnerSettlementStatus.entries.firstOrNull { it.name == ownerSettlementStatus }
            ?: OwnerSettlementStatus.UNVERIFIED_AUTHORIZATION_REQUIRED,
        statusNote = statusNote,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
        planCategory = DataPlanCategory.entries.firstOrNull { it.name == planCategory } ?: DataPlanCategory.FIXED_QUOTA
    )

    private fun DataSaleTransaction.toEntity() = DataSaleTransactionEntity(
        transactionId = transactionId,
        idempotencyKey = idempotencyKey,
        userId = userId,
        operatorId = operatorId.name,
        dataMb = dataMb,
        grossPaise = grossPaise,
        customerSharePaise = customerSharePaise,
        platformCommissionPaise = platformCommissionPaise,
        splitApplied = splitApplied,
        serverVerified = serverVerified,
        operatorRefId = operatorRefId,
        status = status.name,
        ownerSettlementStatus = ownerSettlementStatus.name,
        statusNote = statusNote,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
        planCategory = planCategory.name
    )

    private fun PayoutDestinationEntity.toDomain() = PayoutDestination(
        destinationId = destinationId,
        userId = userId,
        methodType = PayoutMethodType.entries.firstOrNull { it.name == methodType } ?: PayoutMethodType.UPI,
        accountHolderName = accountHolderName,
        maskedAccountOrUpi = maskedAccountOrUpi,
        maskedUpiId = maskedUpiId,
        ifscCode = ifscCode,
        maskedMobileNumber = maskedMobileNumber,
        mobileVerified = mobileVerified,
        encryptedPayload = encryptedPayload,
        kycAttested = kycAttested,
        adultOrGuardianConfirmed = adultOrGuardianConfirmed,
        verificationStatus = DestinationVerificationStatus.entries.firstOrNull { it.name == verificationStatus }
            ?: DestinationVerificationStatus.UNVERIFIED_KYC_REQUIRED,
        verificationNote = verificationNote,
        updatedAtEpochMs = updatedAtEpochMs
    )

    private fun PayoutDestination.toEntity() = PayoutDestinationEntity(
        destinationId = destinationId,
        userId = userId,
        methodType = methodType.name,
        accountHolderName = accountHolderName,
        maskedAccountOrUpi = maskedAccountOrUpi,
        maskedUpiId = maskedUpiId,
        ifscCode = ifscCode,
        maskedMobileNumber = maskedMobileNumber,
        mobileVerified = mobileVerified,
        encryptedPayload = encryptedPayload,
        kycAttested = kycAttested,
        adultOrGuardianConfirmed = adultOrGuardianConfirmed,
        verificationStatus = verificationStatus.name,
        verificationNote = verificationNote,
        updatedAtEpochMs = updatedAtEpochMs
    )

    private fun WithdrawalRequestEntity.toDomain() = WithdrawalRecord(
        withdrawalId = withdrawalId,
        idempotencyKey = idempotencyKey,
        userId = userId,
        destinationId = destinationId,
        methodType = PayoutMethodType.entries.firstOrNull { it.name == methodType } ?: PayoutMethodType.UPI,
        maskedDestination = maskedDestination,
        amountPaise = amountPaise,
        workflowStep = workflowStep,
        status = WithdrawalStatus.entries.firstOrNull { it.name == status } ?: WithdrawalStatus.PENDING,
        providerStatusMessage = providerStatusMessage,
        estimatedResolutionText = estimatedResolutionText,
        providerReferenceId = providerReferenceId,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
        retryCount = retryCount,
        maxRetries = maxRetries,
        retryableFailure = retryableFailure,
        failureCode = failureCode
    )

    private fun WithdrawalRecord.toEntity() = WithdrawalRequestEntity(
        withdrawalId = withdrawalId,
        idempotencyKey = idempotencyKey,
        userId = userId,
        destinationId = destinationId,
        methodType = methodType.name,
        maskedDestination = maskedDestination,
        amountPaise = amountPaise,
        workflowStep = workflowStep,
        status = status.name,
        providerStatusMessage = providerStatusMessage,
        estimatedResolutionText = estimatedResolutionText,
        providerReferenceId = providerReferenceId,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
        retryCount = retryCount,
        maxRetries = maxRetries,
        retryableFailure = retryableFailure,
        failureCode = failureCode
    )

    private fun DoubleEntryLedgerEntity.toDomain() = LedgerEntry(
        entryId = entryId,
        transactionRefId = transactionRefId,
        accountCode = accountCode,
        side = LedgerEntrySide.entries.firstOrNull { it.name == side } ?: LedgerEntrySide.DEBIT,
        amountPaise = amountPaise,
        currency = currency,
        description = description,
        createdAtEpochMs = createdAtEpochMs
    )

    private fun LedgerEntry.toEntity() = DoubleEntryLedgerEntity(
        entryId = entryId,
        transactionRefId = transactionRefId,
        accountCode = accountCode,
        side = side.name,
        amountPaise = amountPaise,
        currency = currency,
        description = description,
        createdAtEpochMs = createdAtEpochMs
    )

    private fun SupportComplaintEntity.toDomain() = SupportComplaintTicket(
        ticketId = ticketId,
        userId = userId,
        category = SupportTicketCategory.entries.firstOrNull { it.name == category } ?: SupportTicketCategory.OTHER,
        relatedTxId = relatedTxId,
        subject = subject,
        description = description,
        status = SupportTicketStatus.entries.firstOrNull { it.name == status } ?: SupportTicketStatus.LOCAL_DRAFT_PENDING_SYNC,
        createdAtEpochMs = createdAtEpochMs
    )

    private fun SupportComplaintTicket.toEntity() = SupportComplaintEntity(
        ticketId = ticketId,
        userId = userId,
        category = category.name,
        relatedTxId = relatedTxId,
        subject = subject,
        description = description,
        status = status.name,
        createdAtEpochMs = createdAtEpochMs
    )

    private fun AuditLogEntity.toDomain() = AuditLogEntry(
        logId = logId,
        userId = userId,
        actorUid = actorUid,
        actionType = actionType,
        entityType = entityType,
        entityId = entityId,
        summary = summary,
        beforeState = beforeState,
        afterState = afterState,
        createdAtEpochMs = createdAtEpochMs
    )

    private fun AuditLogEntry.toEntity() = AuditLogEntity(
        logId = logId,
        userId = userId,
        actorUid = actorUid,
        actionType = actionType,
        entityType = entityType,
        entityId = entityId,
        summary = summary,
        beforeState = beforeState,
        afterState = afterState,
        createdAtEpochMs = createdAtEpochMs
    )
}
