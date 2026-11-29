package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "data_sale_transactions",
    indices = [Index(value = ["idempotencyKey"], unique = true)]
)
data class DataSaleTransactionEntity(
    @PrimaryKey val transactionId: String,
    val idempotencyKey: String,
    val userId: String,
    val operatorId: String,
    val dataMb: Long,
    val grossPaise: Long,
    val customerSharePaise: Long,
    val platformCommissionPaise: Long,
    val splitApplied: Boolean,
    val serverVerified: Boolean,
    val operatorRefId: String?,
    val status: String,
    val ownerSettlementStatus: String,
    val statusNote: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val planCategory: String = "FIXED_QUOTA"
)

@Entity(tableName = "payout_destinations")
data class PayoutDestinationEntity(
    @PrimaryKey val destinationId: String,
    val userId: String,
    val methodType: String,
    val accountHolderName: String,
    val maskedAccountOrUpi: String,
    val maskedUpiId: String,
    val ifscCode: String?,
    val maskedMobileNumber: String,
    val mobileVerified: Boolean,
    val encryptedPayload: String,
    val kycAttested: Boolean,
    val adultOrGuardianConfirmed: Boolean,
    val verificationStatus: String,
    val verificationNote: String,
    val updatedAtEpochMs: Long
)

@Entity(
    tableName = "withdrawal_requests",
    indices = [Index(value = ["idempotencyKey"], unique = true)]
)
data class WithdrawalRequestEntity(
    @PrimaryKey val withdrawalId: String,
    val idempotencyKey: String,
    val userId: String,
    val destinationId: String,
    val methodType: String,
    val maskedDestination: String,
    val amountPaise: Long,
    val workflowStep: Int,
    val status: String,
    val providerStatusMessage: String,
    val estimatedResolutionText: String,
    val providerReferenceId: String?,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val retryCount: Int = 0,
    val maxRetries: Int = 3,
    val retryableFailure: Boolean = false,
    val failureCode: String? = null
)

@Entity(tableName = "double_entry_ledger")
data class DoubleEntryLedgerEntity(
    @PrimaryKey val entryId: String,
    val transactionRefId: String,
    val accountCode: String,
    val side: String,
    val amountPaise: Long,
    val currency: String,
    val description: String,
    val createdAtEpochMs: Long
)

@Entity(tableName = "support_complaints")
data class SupportComplaintEntity(
    @PrimaryKey val ticketId: String,
    val userId: String,
    val category: String,
    val relatedTxId: String?,
    val subject: String,
    val description: String,
    val status: String,
    val createdAtEpochMs: Long
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey val logId: String,
    val userId: String,
    val actorUid: String,
    val actionType: String,
    val entityType: String,
    val entityId: String,
    val summary: String,
    val beforeState: String?,
    val afterState: String?,
    val createdAtEpochMs: Long
)

@Entity(
    tableName = "reward_submissions",
    indices = [Index(value = ["idempotencyKey"], unique = true)]
)
data class RewardSubmissionEntity(
    @PrimaryKey val submissionId: String,
    val idempotencyKey: String,
    val userId: String,
    val campaignId: String,
    val campaignTitle: String,
    val providerName: String,
    val tierLabel: String,
    val estimatedPaise: Long,
    val verifiedFundedPaise: Long,
    val verificationState: String,
    val answersSummary: String,
    val qualityScore: Int,
    val statusNote: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

@Entity(tableName = "personal_consents")
data class PersonalConsentEntity(
    @PrimaryKey val consentId: String,
    val userId: String,
    val fieldType: String,
    val providedValue: String,
    val purposeExplanation: String,
    val accessScope: String,
    val isAdultOrGuardianConfirmed: Boolean,
    val consentGranted: Boolean,
    val anonymizationHash: String,
    val qualityScore: Int,
    val qualityFeedback: String,
    val withdrawnAtEpochMs: Long?,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)
