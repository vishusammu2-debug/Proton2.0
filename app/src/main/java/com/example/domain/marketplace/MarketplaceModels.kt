package com.example.domain.marketplace

enum class SimOperatorId(
    val displayName: String,
    val legalEntityHint: String
) {
    AIRTEL("Airtel", "Bharti Airtel Ltd."),
    JIO("Jio", "Reliance Jio Infocomm Ltd."),
    VI("Vi", "Vodafone Idea Ltd."),
    BSNL("BSNL", "Bharat Sanchar Nigam Ltd."),
    OTHER("Other Operator", "Other / Unlisted Indian Telecom Carrier")
}

enum class OperatorAuthStatus(val label: String) {
    AUTHORIZED("AUTHORIZED • COMMERCIAL API VERIFIED"),
    PARTNER_API_UNCONFIGURED("DISABLED • PARTNER API NOT AUTHORIZED"),
    NOT_AUTHORIZED("UNSUPPORTED • DATA RESALE NOT AUTHORIZED")
}

enum class DataPlanCategory(val label: String) {
    FIXED_QUOTA("Fixed Transferable Data Quota"),
    UNLIMITED_PLAN("Unlimited Retail Plan (Restricted)")
}

data class SimOperatorCompatibility(
    val operatorId: SimOperatorId,
    val carrierLabel: String,
    val mccMnc: String?,
    val detectedOnDevice: Boolean,
    val authStatus: OperatorAuthStatus,
    val transferableDataMb: Long,
    val statusExplanation: String,
    val planCategory: DataPlanCategory = DataPlanCategory.FIXED_QUOTA,
    val unlimitedResaleExplicitlyPermitted: Boolean = false
) {
    val isSellingEnabled: Boolean
        get() = authStatus == OperatorAuthStatus.AUTHORIZED && transferableDataMb > 0L

    val isUnlimitedSellingEnabled: Boolean
        get() = isSellingEnabled && unlimitedResaleExplicitlyPermitted
}

data class DataSellTier(
    val tierId: String,
    val dataMb: Long,
    val label: String,
    val pricePaise: Long,
    val updatedByAdminEpochMs: Long,
    val pricingSource: String,
    val planCategory: DataPlanCategory = DataPlanCategory.FIXED_QUOTA,
    val resalePermittedByOperator: Boolean = true
)

data class RevenueSplit(
    val grossPaise: Long,
    val customerSharePaise: Long,
    val platformCommissionPaise: Long
)

enum class DataSaleStatus(val label: String) {
    INITIATED("Initiated"),
    OPERATOR_TRANSFER_PENDING("Verifying Operator Transfer"),
    VERIFIED_SUCCESS("Verified Success"),
    FAILED("Failed"),
    REVERSED("Reversed")
}

enum class WithdrawalStatus(val label: String) {
    PROCESSING("Processing"),
    SUCCESSFUL("Successful"),
    PENDING("Pending"),
    FAILED("Failed"),
    REVERSED("Reversed")
}

enum class PayoutMethodType(val label: String) {
    UPI("UPI Instant"),
    BANK_IMPS("Bank Transfer (IMPS/NEFT)")
}

enum class DestinationVerificationStatus(val label: String) {
    UNVERIFIED_KYC_REQUIRED("Unverified • KYC & Provider Check Required"),
    PENDING_PROVIDER_CHECK("Pending Payment Provider Verification"),
    VERIFIED("Verified")
}

enum class OwnerSettlementStatus(val label: String) {
    UNVERIFIED_AUTHORIZATION_REQUIRED("Blocked • Beneficiary Ownership & Authorization Required"),
    HELD_IN_ESCROW("Held • Awaiting Approved Settlement Provider"),
    SETTLED("Settled")
}

data class OwnerSettlementConfig(
    val upiId: String = "9980536289-1@naviaxis",
    val ownershipVerified: Boolean = false,
    val accountHolderAuthorized: Boolean = false,
    val providerApproved: Boolean = false,
    val providerName: String = "Pending Approved Merchant Payout Gateway"
) {
    val canSettleCommission: Boolean
        get() = ownershipVerified && accountHolderAuthorized && providerApproved
}

data class DataSaleTransaction(
    val transactionId: String,
    val idempotencyKey: String,
    val userId: String,
    val operatorId: SimOperatorId,
    val dataMb: Long,
    val grossPaise: Long,
    val customerSharePaise: Long,
    val platformCommissionPaise: Long,
    val splitApplied: Boolean,
    val serverVerified: Boolean,
    val operatorRefId: String?,
    val status: DataSaleStatus,
    val ownerSettlementStatus: OwnerSettlementStatus,
    val statusNote: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val planCategory: DataPlanCategory = DataPlanCategory.FIXED_QUOTA
)

data class PayoutDestination(
    val destinationId: String,
    val userId: String,
    val methodType: PayoutMethodType,
    val accountHolderName: String,
    val maskedAccountOrUpi: String,
    val maskedUpiId: String,
    val ifscCode: String?,
    val maskedMobileNumber: String,
    val mobileVerified: Boolean,
    val encryptedPayload: String,
    val kycAttested: Boolean,
    val adultOrGuardianConfirmed: Boolean,
    val verificationStatus: DestinationVerificationStatus,
    val verificationNote: String,
    val updatedAtEpochMs: Long
)

data class WithdrawalRecord(
    val withdrawalId: String,
    val idempotencyKey: String,
    val userId: String,
    val destinationId: String,
    val methodType: PayoutMethodType,
    val maskedDestination: String,
    val amountPaise: Long,
    val workflowStep: Int,
    val status: WithdrawalStatus,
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

sealed interface AutoWithdrawalEvaluation {
    data class BelowThreshold(
        val availableBalancePaise: Long,
        val minimumThresholdPaise: Long
    ) : AutoWithdrawalEvaluation

    data class Blocked(
        val reason: String
    ) : AutoWithdrawalEvaluation

    data class EligibleForFullSweep(
        val sweepAmountPaise: Long,
        val destination: PayoutDestination
    ) : AutoWithdrawalEvaluation
}

enum class LedgerEntrySide {
    DEBIT,
    CREDIT
}

data class LedgerEntry(
    val entryId: String,
    val transactionRefId: String,
    val accountCode: String,
    val side: LedgerEntrySide,
    val amountPaise: Long,
    val currency: String = "INR",
    val description: String,
    val createdAtEpochMs: Long
)

data class CustomerEarningsSummary(
    val totalDataSoldMb: Long,
    val totalGrossSalePaise: Long,
    val totalCustomerEarningsPaise: Long,
    val totalPlatformCommissionPaise: Long,
    val availableBalancePaise: Long,
    val pendingWithdrawalsPaise: Long,
    val completedWithdrawalsPaise: Long,
    val failedTransactionsCount: Int,
    val reversedTransactionsCount: Int,
    val isLedgerBalanced: Boolean,
    val pendingOrDisputedSalesPaise: Long = 0L
)

data class ReconciliationReport(
    val generatedAtEpochMs: Long,
    val ownerUpiId: String,
    val ownerSettlementEligible: Boolean,
    val verifiedSalesCount: Int,
    val grossVolumePaise: Long,
    val totalCustomerCreditsPaise: Long,
    val totalPlatformCommissionPaise: Long,
    val settledCommissionPaise: Long,
    val heldCommissionPaise: Long,
    val ledgerBalanced: Boolean,
    val ledgerDiscrepancyPaise: Long
)

data class AuditLogEntry(
    val logId: String,
    val userId: String,
    val actorUid: String,
    val actionType: String,
    val entityType: String,
    val entityId: String,
    val summary: String,
    val beforeState: String? = null,
    val afterState: String? = null,
    val createdAtEpochMs: Long
)

data class AdminDashboardMetrics(
    val totalVerifiedSalesCount: Int = 0,
    val totalGrossSalesPaise: Long = 0L,
    val totalCustomerEarningsPaise: Long = 0L,
    val totalPlatformCommissionPaise: Long = 0L,
    val pendingPayoutsCount: Int = 0,
    val pendingPayoutsPaise: Long = 0L,
    val successfulPayoutsCount: Int = 0,
    val successfulPayoutsPaise: Long = 0L,
    val failedPayoutsCount: Int = 0,
    val retryableFailedPayoutsCount: Int = 0,
    val totalCustomersCount: Int = 0,
    val auditLogsCount: Int = 0,
    val sandboxModeActive: Boolean = true,
    val databaseBackupStatus: String = "Cloud Firestore Enterprise Connected • Multi-Region Replication (Scheduled GCP Export / PITR requires project billing setup)"
)

enum class SupportTicketCategory(val label: String) {
    DELAYED_PAYOUT("Delayed Payout"),
    FAILED_TRANSFER("Failed Data Transfer"),
    REVERSED_PAYMENT("Reversed Payment"),
    KYC_BANK_VERIFICATION("KYC / Bank / UPI Verification"),
    OPERATOR_ELIGIBILITY("Operator Compatibility & Pricing"),
    OTHER("Other Marketplace Issue")
}

enum class SupportTicketStatus(val label: String) {
    LOCAL_DRAFT_PENDING_SYNC("Saved Locally • Backend Sync Required"),
    SUBMITTED("Submitted to Support"),
    IN_REVIEW("In Review"),
    RESOLVED("Resolved")
}

data class SupportComplaintTicket(
    val ticketId: String,
    val userId: String,
    val category: SupportTicketCategory,
    val relatedTxId: String?,
    val subject: String,
    val description: String,
    val status: SupportTicketStatus,
    val createdAtEpochMs: Long
)
