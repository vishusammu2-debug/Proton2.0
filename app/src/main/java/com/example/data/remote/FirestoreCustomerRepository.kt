package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.local.PayoutVaultCrypto
import com.example.domain.marketplace.AuditLogEntry
import com.example.domain.marketplace.DataPlanCategory
import com.example.domain.marketplace.DataSaleStatus
import com.example.domain.marketplace.DataSaleTransaction
import com.example.domain.marketplace.DestinationVerificationStatus
import com.example.domain.marketplace.LedgerEntry
import com.example.domain.marketplace.LedgerEntrySide
import com.example.domain.marketplace.OwnerSettlementStatus
import com.example.domain.marketplace.PayoutDestination
import com.example.domain.marketplace.PayoutMethodType
import com.example.domain.marketplace.SimOperatorId
import com.example.domain.marketplace.SupportComplaintTicket
import com.example.domain.marketplace.SupportTicketCategory
import com.example.domain.marketplace.SupportTicketStatus
import com.example.domain.marketplace.WithdrawalRecord
import com.example.domain.marketplace.WithdrawalStatus
import com.example.domain.rewards.ConsentRecord
import com.example.domain.rewards.PersonalInfoFieldType
import com.example.domain.rewards.RewardSubmission
import com.example.domain.rewards.RewardVerificationState
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale
import java.util.UUID

data class CloudCustomerProfile(
    val userId: String = "",
    val fullName: String = "",
    val maskedEmail: String = "",
    val maskedPhone: String = "",
    val verificationStatus: String = "",
    val accountStatus: String = "ACTIVE",
    val premiumActive: Boolean = false,
    val retentionHold: Boolean = true,
    val registrationEpochMs: Long = 0L,
    val updatedEpochMs: Long = 0L
)

data class CloudRehydrationBundle(
    val profile: CloudCustomerProfile?,
    val destinations: List<PayoutDestination>,
    val sales: List<DataSaleTransaction>,
    val withdrawals: List<WithdrawalRecord>,
    val ledgerEntries: List<LedgerEntry>,
    val auditLogs: List<AuditLogEntry>,
    val supportTickets: List<SupportComplaintTicket>,
    val rewardSubmissions: List<RewardSubmission> = emptyList(),
    val consentRecords: List<ConsentRecord> = emptyList()
)

data class AdminCloudSnapshot(
    val customers: List<CloudCustomerProfile>,
    val allSales: List<DataSaleTransaction>,
    val allWithdrawals: List<WithdrawalRecord>,
    val recentAuditLogs: List<AuditLogEntry>
)

/**
 * Server-side permanent customer database repository backed by Cloud Firestore Enterprise
 * using the explicit [R.string.firestore_database_id] database instance.
 *
 * Strictly enforces:
 * - Auth gating (`requireUserId()` before any read/write).
 * - Mandatory `FieldValue.serverTimestamp()` + `ServerTimestampBehavior.ESTIMATE`.
 * - Immutable audit logs and non-deletable financial/ledger records.
 * - Cross-device & post-reinstall data hydration.
 */
class FirestoreCustomerRepository(
    private val dbProvider: () -> FirebaseFirestore?,
    private val authProvider: () -> FirebaseAuth?
) {
    constructor(
        db: FirebaseFirestore,
        auth: FirebaseAuth = Firebase.auth
    ) : this(dbProvider = { db }, authProvider = { auth })

    constructor(context: Context) : this(
        dbProvider = {
            val appCtx = context.applicationContext
            if (FirebaseApp.getApps(appCtx).isEmpty()) {
                runCatching { FirebaseApp.initializeApp(appCtx) }
            }
            if (FirebaseApp.getApps(appCtx).isNotEmpty()) {
                runCatching {
                    FirebaseFirestore.getInstance(appCtx.getString(R.string.firestore_database_id))
                }.getOrNull()
            } else {
                null
            }
        },
        authProvider = {
            val appCtx = context.applicationContext
            if (FirebaseApp.getApps(appCtx).isEmpty()) {
                runCatching { FirebaseApp.initializeApp(appCtx) }
            }
            if (FirebaseApp.getApps(appCtx).isNotEmpty()) {
                runCatching { Firebase.auth }.getOrNull()
            } else {
                null
            }
        }
    )

    private val db: FirebaseFirestore
        get() = dbProvider() ?: throw IllegalStateException("Firebase Firestore is not initialized.")

    private val auth: FirebaseAuth?
        get() = authProvider()

    private fun requireUserId(): String {
        return auth?.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Google Sign-In required before accessing cloud customer database.")
    }

    suspend fun ensureCustomerProfile(
        firebaseUser: FirebaseUser,
        fallbackName: String = "",
        fallbackPhone: String = ""
    ): Result<CloudCustomerProfile> {
        val uid = firebaseUser.uid
        val docPath = "customers/$uid"
        return try {
            val docRef = db.collection("customers").document(uid)
            val snap = docRef.get().await()
            val maskedEmail = PayoutVaultCrypto.maskUpiId(firebaseUser.email ?: "user@proton.in")
            val rawName = (firebaseUser.displayName ?: fallbackName).trim().ifBlank { "PROTON Customer" }.take(100)
            val maskedPhone = if (fallbackPhone.isNotBlank()) PayoutVaultCrypto.maskMobileNumber(fallbackPhone) else "Not Added"

            if (!snap.exists()) {
                val createPayload = mapOf(
                    "userId" to uid,
                    "fullName" to rawName,
                    "maskedEmail" to maskedEmail,
                    "maskedPhone" to maskedPhone,
                    "verificationStatus" to if (firebaseUser.isEmailVerified) "GOOGLE_EMAIL_VERIFIED" else "GOOGLE_SIGNED_IN",
                    "accountStatus" to "ACTIVE",
                    "premiumActive" to false,
                    "retentionHold" to true,
                    "registrationAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
                recordAuditLog(
                    userId = uid,
                    actionType = "CUSTOMER_REGISTERED",
                    entityType = "CustomerProfile",
                    entityId = uid,
                    summary = "Permanent cloud customer profile initialized on Google Sign-In."
                )
            } else {
                val existingStatus = snap.getString("accountStatus") ?: "ACTIVE"
                if (existingStatus == "ACTIVE") {
                    docRef.update(
                        mapOf(
                            "fullName" to rawName,
                            "maskedEmail" to maskedEmail,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            val updatedSnap = docRef.get().await()
            Result.success(parseCustomerProfile(updatedSnap) ?: CloudCustomerProfile(userId = uid, fullName = rawName))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun rehydrateCustomerWorkspace(): Result<CloudRehydrationBundle> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val basePath = "customers/$uid"
        return try {
            val profileSnap = db.collection("customers").document(uid).get().await()
            val destSnaps = db.collection("customers").document(uid).collection("payout_destinations").get().await()
            val saleSnaps = db.collection("customers").document(uid).collection("data_sales")
                .orderBy("createdAt", Query.Direction.DESCENDING).get().await()
            val wdrSnaps = db.collection("customers").document(uid).collection("withdrawals")
                .orderBy("createdAt", Query.Direction.DESCENDING).get().await()
            val ledgerSnaps = db.collection("customers").document(uid).collection("ledger_entries")
                .orderBy("createdAt", Query.Direction.DESCENDING).get().await()
            val auditSnaps = db.collection("customers").document(uid).collection("audit_logs")
                .orderBy("createdAt", Query.Direction.DESCENDING).get().await()
            val ticketSnaps = db.collection("customers").document(uid).collection("support_tickets")
                .orderBy("createdAt", Query.Direction.DESCENDING).get().await()
            val rewardSnaps = db.collection("customers").document(uid).collection("reward_submissions")
                .orderBy("createdAt", Query.Direction.DESCENDING).get().await()
            val consentSnaps = db.collection("customers").document(uid).collection("consent_records")
                .orderBy("createdAt", Query.Direction.DESCENDING).get().await()

            Result.success(
                CloudRehydrationBundle(
                    profile = if (profileSnap.exists()) parseCustomerProfile(profileSnap) else null,
                    destinations = destSnaps.documents.mapNotNull { parsePayoutDestination(it, uid) },
                    sales = saleSnaps.documents.mapNotNull { parseDataSale(it, uid) },
                    withdrawals = wdrSnaps.documents.mapNotNull { parseWithdrawal(it, uid) },
                    ledgerEntries = ledgerSnaps.documents.mapNotNull { parseLedgerEntry(it) },
                    auditLogs = auditSnaps.documents.mapNotNull { parseAuditLog(it, uid) },
                    supportTickets = ticketSnaps.documents.mapNotNull { parseSupportTicket(it, uid) },
                    rewardSubmissions = rewardSnaps.documents.mapNotNull { parseRewardSubmission(it, uid) },
                    consentRecords = consentSnaps.documents.mapNotNull { parseConsentRecord(it, uid) }
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, basePath)
            Result.failure(e)
        }
    }

    fun observeCustomerAuditLogs(userId: String): Flow<List<AuditLogEntry>> = flow {
        val firestore = dbProvider()
        val uid = auth?.currentUser?.uid
        if (firestore == null || uid.isNullOrBlank() || uid != userId) {
            emit(emptyList())
            return@flow
        }
        val path = "customers/$uid/audit_logs"
        emitAll(
            firestore.collection("customers").document(uid).collection("audit_logs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snap -> snap.documents.mapNotNull { parseAuditLog(it, uid) } }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun syncPayoutDestination(dest: PayoutDestination): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val docPath = "customers/$uid/payout_destinations/${dest.destinationId}"
        return try {
            val docRef = db.collection("customers").document(uid)
                .collection("payout_destinations").document(dest.destinationId)
            val snap = docRef.get().await()
            val safeStatus = if (dest.verificationStatus == DestinationVerificationStatus.VERIFIED) {
                DestinationVerificationStatus.PENDING_PROVIDER_CHECK.name
            } else {
                dest.verificationStatus.name
            }
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "methodType" to dest.methodType.name,
                    "accountHolderName" to dest.accountHolderName,
                    "maskedAccountOrUpi" to dest.maskedAccountOrUpi,
                    "maskedUpiId" to dest.maskedUpiId,
                    "ifscCode" to dest.ifscCode,
                    "maskedMobileNumber" to dest.maskedMobileNumber,
                    "mobileVerified" to dest.mobileVerified,
                    "encryptedPayload" to dest.encryptedPayload,
                    "kycAttested" to dest.kycAttested,
                    "adultOrGuardianConfirmed" to dest.adultOrGuardianConfirmed,
                    "verificationStatus" to safeStatus,
                    "verificationNote" to dest.verificationNote,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updatePayload = mapOf(
                    "methodType" to dest.methodType.name,
                    "accountHolderName" to dest.accountHolderName,
                    "maskedAccountOrUpi" to dest.maskedAccountOrUpi,
                    "maskedUpiId" to dest.maskedUpiId,
                    "ifscCode" to dest.ifscCode,
                    "maskedMobileNumber" to dest.maskedMobileNumber,
                    "mobileVerified" to dest.mobileVerified,
                    "encryptedPayload" to dest.encryptedPayload,
                    "kycAttested" to dest.kycAttested,
                    "adultOrGuardianConfirmed" to dest.adultOrGuardianConfirmed,
                    "verificationStatus" to safeStatus,
                    "verificationNote" to dest.verificationNote,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeCloudPayoutDestination(destinationId: String): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val docPath = "customers/$uid/payout_destinations/$destinationId"
        return try {
            db.collection("customers").document(uid)
                .collection("payout_destinations").document(destinationId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncWithdrawal(record: WithdrawalRecord): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val docPath = "customers/$uid/withdrawals/${record.withdrawalId}"
        return try {
            val docRef = db.collection("customers").document(uid)
                .collection("withdrawals").document(record.withdrawalId)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "idempotencyKey" to record.idempotencyKey,
                    "destinationId" to record.destinationId,
                    "methodType" to record.methodType.name,
                    "maskedDestination" to record.maskedDestination,
                    "amountPaise" to record.amountPaise,
                    "workflowStep" to record.workflowStep,
                    "status" to record.status.name,
                    "providerStatusMessage" to record.providerStatusMessage,
                    "estimatedResolutionText" to record.estimatedResolutionText,
                    "providerReferenceId" to record.providerReferenceId,
                    "retryCount" to record.retryCount,
                    "maxRetries" to record.maxRetries,
                    "retryableFailure" to record.retryableFailure,
                    "failureCode" to record.failureCode,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "idempotencyKey" to record.idempotencyKey,
                        "workflowStep" to record.workflowStep,
                        "status" to record.status.name,
                        "providerStatusMessage" to record.providerStatusMessage,
                        "retryCount" to record.retryCount,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncSupportTicket(ticket: SupportComplaintTicket): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val docPath = "customers/$uid/support_tickets/${ticket.ticketId}"
        return try {
            val payload = mapOf(
                "userId" to uid,
                "category" to ticket.category.name,
                "relatedTxId" to ticket.relatedTxId,
                "subject" to ticket.subject,
                "description" to ticket.description,
                "status" to ticket.status.name,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("customers").document(uid)
                .collection("support_tickets").document(ticket.ticketId)
                .set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncRewardSubmission(submission: RewardSubmission): Result<Unit> {
        val uid = auth?.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("Google Sign-In required before syncing reward submissions."))
        val docPath = "customers/$uid/reward_submissions/${submission.submissionId}"
        return try {
            val payload = mapOf(
                "userId" to uid,
                "idempotencyKey" to submission.idempotencyKey,
                "campaignId" to submission.campaignId,
                "campaignTitle" to submission.campaignTitle,
                "providerName" to submission.providerName,
                "tierLabel" to submission.tierLabel,
                "estimatedPaise" to submission.estimatedPaise,
                "verifiedFundedPaise" to 0L, // Client never self-credits funded balance
                "verificationState" to RewardVerificationState.PENDING_VERIFICATION.name,
                "qualityScore" to submission.qualityScore,
                "statusNote" to submission.statusNote,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("customers").document(uid)
                .collection("reward_submissions").document(submission.submissionId)
                .set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncConsentRecord(record: ConsentRecord): Result<Unit> {
        val uid = auth?.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("Google Sign-In required before syncing consent records."))
        val docPath = "customers/$uid/consent_records/${record.consentId}"
        return try {
            val docRef = db.collection("customers").document(uid)
                .collection("consent_records").document(record.consentId)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "fieldType" to record.fieldType.name,
                    "purposeExplanation" to record.purposeExplanation,
                    "accessScope" to record.accessScope,
                    "isAdultOrGuardianConfirmed" to record.isAdultOrGuardianConfirmed,
                    "consentGranted" to record.consentGranted,
                    "anonymizationHash" to record.anonymizationHash,
                    "qualityScore" to record.qualityScore,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "consentGranted" to record.consentGranted,
                        "anonymizationHash" to record.anonymizationHash,
                        "qualityScore" to record.qualityScore,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudConsentRecord(consentId: String): Result<Unit> {
        val uid = auth?.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("Google Sign-In required before deleting cloud consent records."))
        val docPath = "customers/$uid/consent_records/$consentId"
        return try {
            db.collection("customers").document(uid)
                .collection("consent_records").document(consentId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordAuditLog(
        userId: String,
        actionType: String,
        entityType: String,
        entityId: String,
        summary: String,
        beforeState: String? = null,
        afterState: String? = null
    ): Result<AuditLogEntry> {
        val uid = auth?.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("Unauthenticated cloud audit log write skipped."))
        val targetUid = userId.takeIf { it.isNotBlank() } ?: uid
        val logId = "AUD-${UUID.randomUUID().toString().take(10).uppercase(Locale.US)}"
        val docPath = "customers/$targetUid/audit_logs/$logId"
        return try {
            val payload = mapOf(
                "userId" to targetUid,
                "actorUid" to uid,
                "actionType" to actionType,
                "entityType" to entityType,
                "entityId" to entityId,
                "summary" to summary.take(400),
                "beforeState" to beforeState?.take(400),
                "afterState" to afterState?.take(400),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("customers").document(targetUid)
                .collection("audit_logs").document(logId)
                .set(payload).await()

            Result.success(
                AuditLogEntry(
                    logId = logId,
                    userId = targetUid,
                    actorUid = uid,
                    actionType = actionType,
                    entityType = entityType,
                    entityId = entityId,
                    summary = summary,
                    beforeState = beforeState,
                    afterState = afterState,
                    createdAtEpochMs = System.currentTimeMillis()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Lawful retention & privacy closure: anonymizes personal identifiers on `/customers/{uid}`
     * while preserving legally required financial transactions, ledger entries, and audit logs.
     */
    suspend fun closeAccountPreservingFinancialHistory(): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val docPath = "customers/$uid"
        return try {
            db.collection("customers").document(uid).update(
                mapOf(
                    "fullName" to "Anonymized Customer",
                    "maskedEmail" to "anon***@redacted.local",
                    "maskedPhone" to "REDACTED",
                    "accountStatus" to "ANONYMIZED_CLOSED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            recordAuditLog(
                userId = uid,
                actionType = "ACCOUNT_ANONYMIZED_CLOSED",
                entityType = "CustomerProfile",
                entityId = uid,
                summary = "Customer PII anonymized; financial sales, withdrawals, ledger, and audit logs retained per compliance policy."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun fetchAdminGlobalSnapshot(): Result<AdminCloudSnapshot> {
        val currentUser = auth?.currentUser
        if (!GoogleAuthManager.isVerifiedAdmin(currentUser)) {
            return Result.failure(SecurityException("Access denied: Verified administrator account required."))
        }
        return try {
            val custSnaps = db.collection("customers").limit(200).get().await()
            val salesSnaps = db.collectionGroup("data_sales").limit(300).get().await()
            val wdrSnaps = db.collectionGroup("withdrawals").limit(300).get().await()
            val auditSnaps = db.collectionGroup("audit_logs").limit(200).get().await()

            Result.success(
                AdminCloudSnapshot(
                    customers = custSnaps.documents.mapNotNull { parseCustomerProfile(it) },
                    allSales = salesSnaps.documents.mapNotNull { parseDataSale(it, it.getString("userId") ?: "") },
                    allWithdrawals = wdrSnaps.documents.mapNotNull { parseWithdrawal(it, it.getString("userId") ?: "") },
                    recentAuditLogs = auditSnaps.documents.mapNotNull { parseAuditLog(it, it.getString("userId") ?: "") }
                        .sortedByDescending { it.createdAtEpochMs }
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "admin_collection_groups")
            Result.failure(e)
        }
    }

    private fun parseCustomerProfile(doc: DocumentSnapshot): CloudCustomerProfile? {
        val regTs = doc.getTimestamp("registrationAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val updTs = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        return CloudCustomerProfile(
            userId = doc.getString("userId") ?: doc.id,
            fullName = doc.getString("fullName") ?: "",
            maskedEmail = doc.getString("maskedEmail") ?: "",
            maskedPhone = doc.getString("maskedPhone") ?: "",
            verificationStatus = doc.getString("verificationStatus") ?: "",
            accountStatus = doc.getString("accountStatus") ?: "ACTIVE",
            premiumActive = doc.getBoolean("premiumActive") ?: false,
            retentionHold = doc.getBoolean("retentionHold") ?: true,
            registrationEpochMs = regTs?.toDate()?.time ?: 0L,
            updatedEpochMs = updTs?.toDate()?.time ?: 0L
        )
    }

    private fun parsePayoutDestination(doc: DocumentSnapshot, defaultUid: String): PayoutDestination? {
        val updTs = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val methodRaw = doc.getString("methodType") ?: PayoutMethodType.UPI.name
        val statusRaw = doc.getString("verificationStatus") ?: DestinationVerificationStatus.UNVERIFIED_KYC_REQUIRED.name
        return PayoutDestination(
            destinationId = doc.id,
            userId = doc.getString("userId") ?: defaultUid,
            methodType = PayoutMethodType.entries.firstOrNull { it.name == methodRaw } ?: PayoutMethodType.UPI,
            accountHolderName = doc.getString("accountHolderName") ?: return null,
            maskedAccountOrUpi = doc.getString("maskedAccountOrUpi") ?: return null,
            maskedUpiId = doc.getString("maskedUpiId") ?: "",
            ifscCode = doc.getString("ifscCode"),
            maskedMobileNumber = doc.getString("maskedMobileNumber") ?: "",
            mobileVerified = doc.getBoolean("mobileVerified") ?: false,
            encryptedPayload = doc.getString("encryptedPayload") ?: "",
            kycAttested = doc.getBoolean("kycAttested") ?: false,
            adultOrGuardianConfirmed = doc.getBoolean("adultOrGuardianConfirmed") ?: false,
            verificationStatus = DestinationVerificationStatus.entries.firstOrNull { it.name == statusRaw }
                ?: DestinationVerificationStatus.UNVERIFIED_KYC_REQUIRED,
            verificationNote = doc.getString("verificationNote") ?: "",
            updatedAtEpochMs = updTs?.toDate()?.time ?: 0L
        )
    }

    private fun parseDataSale(doc: DocumentSnapshot, defaultUid: String): DataSaleTransaction? {
        val createdTs = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val updatedTs = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val opRaw = doc.getString("operatorId") ?: SimOperatorId.OTHER.name
        val planRaw = doc.getString("planCategory") ?: DataPlanCategory.FIXED_QUOTA.name
        val statusRaw = doc.getString("status") ?: DataSaleStatus.FAILED.name
        val ownerRaw = doc.getString("ownerSettlementStatus") ?: OwnerSettlementStatus.UNVERIFIED_AUTHORIZATION_REQUIRED.name
        return DataSaleTransaction(
            transactionId = doc.id,
            idempotencyKey = doc.getString("idempotencyKey") ?: doc.id,
            userId = doc.getString("userId") ?: defaultUid,
            operatorId = SimOperatorId.entries.firstOrNull { it.name == opRaw } ?: SimOperatorId.OTHER,
            dataMb = doc.getLong("dataMb") ?: 0L,
            grossPaise = doc.getLong("grossPaise") ?: 0L,
            customerSharePaise = doc.getLong("customerSharePaise") ?: 0L,
            platformCommissionPaise = doc.getLong("platformCommissionPaise") ?: 0L,
            splitApplied = doc.getBoolean("splitApplied") ?: false,
            serverVerified = doc.getBoolean("serverVerified") ?: false,
            operatorRefId = doc.getString("operatorRefId"),
            status = DataSaleStatus.entries.firstOrNull { it.name == statusRaw } ?: DataSaleStatus.FAILED,
            ownerSettlementStatus = OwnerSettlementStatus.entries.firstOrNull { it.name == ownerRaw }
                ?: OwnerSettlementStatus.UNVERIFIED_AUTHORIZATION_REQUIRED,
            statusNote = doc.getString("statusNote") ?: "",
            createdAtEpochMs = createdTs?.toDate()?.time ?: 0L,
            updatedAtEpochMs = updatedTs?.toDate()?.time ?: 0L,
            planCategory = DataPlanCategory.entries.firstOrNull { it.name == planRaw } ?: DataPlanCategory.FIXED_QUOTA
        )
    }

    private fun parseWithdrawal(doc: DocumentSnapshot, defaultUid: String): WithdrawalRecord? {
        val createdTs = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val updatedTs = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val methodRaw = doc.getString("methodType") ?: PayoutMethodType.UPI.name
        val statusRaw = doc.getString("status") ?: WithdrawalStatus.PENDING.name
        return WithdrawalRecord(
            withdrawalId = doc.id,
            idempotencyKey = doc.getString("idempotencyKey") ?: doc.id,
            userId = doc.getString("userId") ?: defaultUid,
            destinationId = doc.getString("destinationId") ?: "",
            methodType = PayoutMethodType.entries.firstOrNull { it.name == methodRaw } ?: PayoutMethodType.UPI,
            maskedDestination = doc.getString("maskedDestination") ?: "",
            amountPaise = doc.getLong("amountPaise") ?: 0L,
            workflowStep = (doc.getLong("workflowStep") ?: 7L).toInt(),
            status = WithdrawalStatus.entries.firstOrNull { it.name == statusRaw } ?: WithdrawalStatus.PENDING,
            providerStatusMessage = doc.getString("providerStatusMessage") ?: "",
            estimatedResolutionText = doc.getString("estimatedResolutionText") ?: "",
            providerReferenceId = doc.getString("providerReferenceId"),
            createdAtEpochMs = createdTs?.toDate()?.time ?: 0L,
            updatedAtEpochMs = updatedTs?.toDate()?.time ?: 0L,
            retryCount = (doc.getLong("retryCount") ?: 0L).toInt(),
            maxRetries = (doc.getLong("maxRetries") ?: 3L).toInt(),
            retryableFailure = doc.getBoolean("retryableFailure") ?: false,
            failureCode = doc.getString("failureCode")
        )
    }

    private fun parseLedgerEntry(doc: DocumentSnapshot): LedgerEntry? {
        val createdTs = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val sideRaw = doc.getString("side") ?: LedgerEntrySide.DEBIT.name
        return LedgerEntry(
            entryId = doc.id,
            transactionRefId = doc.getString("transactionRefId") ?: return null,
            accountCode = doc.getString("accountCode") ?: return null,
            side = LedgerEntrySide.entries.firstOrNull { it.name == sideRaw } ?: LedgerEntrySide.DEBIT,
            amountPaise = doc.getLong("amountPaise") ?: 0L,
            currency = doc.getString("currency") ?: "INR",
            description = doc.getString("description") ?: "",
            createdAtEpochMs = createdTs?.toDate()?.time ?: 0L
        )
    }

    private fun parseAuditLog(doc: DocumentSnapshot, defaultUid: String): AuditLogEntry? {
        val createdTs = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        return AuditLogEntry(
            logId = doc.id,
            userId = doc.getString("userId") ?: defaultUid,
            actorUid = doc.getString("actorUid") ?: defaultUid,
            actionType = doc.getString("actionType") ?: return null,
            entityType = doc.getString("entityType") ?: return null,
            entityId = doc.getString("entityId") ?: "",
            summary = doc.getString("summary") ?: "",
            beforeState = doc.getString("beforeState"),
            afterState = doc.getString("afterState"),
            createdAtEpochMs = createdTs?.toDate()?.time ?: (Timestamp.now().toDate().time)
        )
    }

    private fun parseSupportTicket(doc: DocumentSnapshot, defaultUid: String): SupportComplaintTicket? {
        val createdTs = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val catRaw = doc.getString("category") ?: SupportTicketCategory.OTHER.name
        val statusRaw = doc.getString("status") ?: SupportTicketStatus.SUBMITTED.name
        return SupportComplaintTicket(
            ticketId = doc.id,
            userId = doc.getString("userId") ?: defaultUid,
            category = SupportTicketCategory.entries.firstOrNull { it.name == catRaw } ?: SupportTicketCategory.OTHER,
            relatedTxId = doc.getString("relatedTxId"),
            subject = doc.getString("subject") ?: return null,
            description = doc.getString("description") ?: "",
            status = SupportTicketStatus.entries.firstOrNull { it.name == statusRaw } ?: SupportTicketStatus.SUBMITTED,
            createdAtEpochMs = createdTs?.toDate()?.time ?: 0L
        )
    }

    private fun parseRewardSubmission(doc: DocumentSnapshot, defaultUid: String): RewardSubmission? {
        val createdTs = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val updatedTs = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val stateRaw = doc.getString("verificationState") ?: RewardVerificationState.PENDING_VERIFICATION.name
        return RewardSubmission(
            submissionId = doc.id,
            idempotencyKey = doc.getString("idempotencyKey") ?: doc.id,
            userId = doc.getString("userId") ?: defaultUid,
            campaignId = doc.getString("campaignId") ?: return null,
            campaignTitle = doc.getString("campaignTitle") ?: "",
            providerName = doc.getString("providerName") ?: "",
            tierLabel = doc.getString("tierLabel") ?: "",
            estimatedPaise = doc.getLong("estimatedPaise") ?: 0L,
            verifiedFundedPaise = doc.getLong("verifiedFundedPaise") ?: 0L,
            verificationState = RewardVerificationState.entries.firstOrNull { it.name == stateRaw }
                ?: RewardVerificationState.PENDING_VERIFICATION,
            answersSummary = doc.getString("answersSummary") ?: "Synced from Cloud",
            qualityScore = (doc.getLong("qualityScore") ?: 0L).toInt(),
            statusNote = doc.getString("statusNote") ?: "",
            createdAtEpochMs = createdTs?.toDate()?.time ?: 0L,
            updatedAtEpochMs = updatedTs?.toDate()?.time ?: 0L
        )
    }

    private fun parseConsentRecord(doc: DocumentSnapshot, defaultUid: String): ConsentRecord? {
        val createdTs = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val updatedTs = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val fieldRaw = doc.getString("fieldType") ?: PersonalInfoFieldType.LANGUAGE_PREFERENCE.name
        val field = PersonalInfoFieldType.entries.firstOrNull { it.name == fieldRaw }
            ?: PersonalInfoFieldType.LANGUAGE_PREFERENCE
        val granted = doc.getBoolean("consentGranted") ?: false
        val updatedMs = updatedTs?.toDate()?.time ?: 0L
        return ConsentRecord(
            consentId = doc.id,
            userId = doc.getString("userId") ?: defaultUid,
            fieldType = field,
            providedValue = "",
            purposeExplanation = doc.getString("purposeExplanation") ?: field.whyRequested,
            accessScope = doc.getString("accessScope") ?: field.whoCanAccess,
            isAdultOrGuardianConfirmed = doc.getBoolean("isAdultOrGuardianConfirmed") ?: false,
            consentGranted = granted,
            anonymizationHash = doc.getString("anonymizationHash") ?: "",
            qualityScore = (doc.getLong("qualityScore") ?: 0L).toInt(),
            qualityFeedback = if (granted) "Active consent synced from Cloud." else "Consent paused / withdrawn.",
            withdrawnAtEpochMs = if (granted) null else updatedMs,
            createdAtEpochMs = createdTs?.toDate()?.time ?: 0L,
            updatedAtEpochMs = updatedMs
        )
    }
}
