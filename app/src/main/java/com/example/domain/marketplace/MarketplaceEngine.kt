package com.example.domain.marketplace

import com.example.domain.model.LocalUserAccount
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/**
 * Deterministic financial, eligibility, idempotency, double-entry ledger, and automatic ₹200
 * full-balance payout sweep engine for PROTON Premium Data Marketplace.
 *
 * All monetary amounts use integer [Long] paise (1 INR = 100 paise) so floating-point rounding
 * errors never happen.
 */
object MarketplaceEngine {

    const val CUSTOMER_SHARE_PERCENT = 75L
    const val PLATFORM_COMMISSION_PERCENT = 25L
    const val MIN_WITHDRAWAL_PAISE = 20_000L // ₹200.00 mandatory automatic payout threshold
    const val MAX_DAILY_WITHDRAWALS_COUNT = 5
    const val MAX_DAILY_WITHDRAWAL_PAISE = 10_000_000L // ₹1,00,000.00/day safety velocity limit

    val DEFAULT_PRICING_TIERS: List<DataSellTier> = listOf(
        DataSellTier(
            tierId = "tier_100mb",
            dataMb = 100L,
            label = "100 MB",
            pricePaise = 100L, // ₹1.00
            updatedByAdminEpochMs = 0L,
            pricingSource = "Initial Proposed Schedule (Admin-Managed via Backend)",
            planCategory = DataPlanCategory.FIXED_QUOTA,
            resalePermittedByOperator = true
        ),
        DataSellTier(
            tierId = "tier_500mb",
            dataMb = 500L,
            label = "500 MB",
            pricePaise = 500L, // ₹5.00
            updatedByAdminEpochMs = 0L,
            pricingSource = "Initial Proposed Schedule (Admin-Managed via Backend)",
            planCategory = DataPlanCategory.FIXED_QUOTA,
            resalePermittedByOperator = true
        ),
        DataSellTier(
            tierId = "tier_1gb",
            dataMb = 1024L,
            label = "1 GB",
            pricePaise = 1000L, // ₹10.00
            updatedByAdminEpochMs = 0L,
            pricingSource = "Initial Proposed Schedule (Admin-Managed via Backend)",
            planCategory = DataPlanCategory.FIXED_QUOTA,
            resalePermittedByOperator = true
        )
    )

    val UNLIMITED_RETAIL_PLAN_TIER = DataSellTier(
        tierId = "tier_unlimited_retail",
        dataMb = 2048L,
        label = "Unlimited Plan",
        pricePaise = 1500L,
        updatedByAdminEpochMs = 0L,
        pricingSource = "Disabled — Ordinary Retail Unlimited Plans Non-Transferable",
        planCategory = DataPlanCategory.UNLIMITED_PLAN,
        resalePermittedByOperator = false
    )

    /**
     * Integer-paise 75/25 revenue split.
     * Invariant: [RevenueSplit.customerSharePaise] + [RevenueSplit.platformCommissionPaise] == [grossPaise].
     */
    fun calculate7525Split(grossPaise: Long): RevenueSplit {
        require(grossPaise >= 0L) { "Gross sale amount cannot be negative." }
        val customerShare = (grossPaise * CUSTOMER_SHARE_PERCENT) / 100L
        val platformCommission = grossPaise - customerShare
        return RevenueSplit(
            grossPaise = grossPaise,
            customerSharePaise = customerShare,
            platformCommissionPaise = platformCommission
        )
    }

    fun formatPaiseToInr(paise: Long): String {
        val sign = if (paise < 0L) "-" else ""
        val absVal = abs(paise)
        val rupees = absVal / 100L
        val remPaise = absVal % 100L
        return String.format(Locale.US, "%s₹%d.%02d", sign, rupees, remPaise)
    }

    sealed class PremiumAccessResult {
        data object Eligible : PremiumAccessResult()
        data class Denied(val reason: String) : PremiumAccessResult()
    }

    /**
     * Premium-only access rule:
     * - Guest / logged-out users: denied
     * - Free or 1-month free trial users (`premiumActive == false`): denied (NO free trial for Data Marketplace)
     * - Expired Premium (`premiumExpiryEpochMs != null && premiumExpiryEpochMs <= nowMs`): denied
     */
    fun evaluatePremiumAccess(user: LocalUserAccount?, nowMs: Long = System.currentTimeMillis()): PremiumAccessResult {
        if (user == null) {
            return PremiumAccessResult.Denied(
                "Sign in to an active PROTON Premium account to access PROTON AI Data Rewards."
            )
        }
        if (!user.premiumActive) {
            return PremiumAccessResult.Denied(
                "PROTON Premium (₹5 / 6 months, manual renewal) is required. Free trials do not grant PROTON AI Data Rewards payout access."
            )
        }
        val expiry = user.premiumExpiryEpochMs
        if (expiry != null && expiry <= nowMs) {
            return PremiumAccessResult.Denied(
                "Your PROTON Premium subscription has expired. Renew Premium (₹5 / 6 months) to use PROTON AI Data Rewards."
            )
        }
        return PremiumAccessResult.Eligible
    }

    fun validateSalePreconditions(
        user: LocalUserAccount?,
        operator: SimOperatorCompatibility,
        tier: DataSellTier,
        backendConfigured: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): String? {
        val access = evaluatePremiumAccess(user, nowMs)
        if (access is PremiumAccessResult.Denied) return access.reason

        if (tier.planCategory == DataPlanCategory.UNLIMITED_PLAN &&
            (!tier.resalePermittedByOperator || !operator.isUnlimitedSellingEnabled)
        ) {
            return "Ordinary retail unlimited-plan data on ${operator.operatorId.displayName} is NOT transferable without explicit commercial operator resale authorization."
        }
        if (!backendConfigured) {
            return "PROTON Marketplace backend server is not connected. Real-money sales require server verification, operator APIs, and gateway webhooks."
        }
        if (operator.authStatus != OperatorAuthStatus.AUTHORIZED) {
            return "${operator.operatorId.displayName} data resale is disabled: ${operator.statusExplanation}"
        }
        if (operator.transferableDataMb < tier.dataMb) {
            return "Insufficient verified transferable data quota on ${operator.operatorId.displayName} (${operator.transferableDataMb} MB available, ${tier.label} required)."
        }
        if (tier.pricePaise <= 0L) {
            return "Invalid sale tier price."
        }
        return null
    }

    /**
     * Applies verified operator transfer + atomic 75/25 split + double-entry ledger entries.
     * Prevents double-commission deduction and blocks unverified earnings credits.
     */
    fun applyVerifiedDataSale(
        tx: DataSaleTransaction,
        operatorTransferConfirmed: Boolean,
        serverSignatureVerified: Boolean,
        operatorReferenceId: String,
        ownerConfig: OwnerSettlementConfig,
        existingEntries: List<LedgerEntry>,
        nowMs: Long = System.currentTimeMillis()
    ): Result<Pair<DataSaleTransaction, List<LedgerEntry>>> {
        if (tx.splitApplied || tx.status == DataSaleStatus.VERIFIED_SUCCESS) {
            return Result.failure(IllegalStateException("Idempotent guard: revenue split already applied for ${tx.transactionId}."))
        }
        if (!operatorTransferConfirmed || !serverSignatureVerified || operatorReferenceId.isBlank()) {
            return Result.failure(IllegalStateException("Cannot credit earnings before verified telecom transfer and server signature verification."))
        }
        val split = calculate7525Split(tx.grossPaise)
        val ownerSettlementStatus = if (ownerConfig.canSettleCommission) {
            OwnerSettlementStatus.SETTLED
        } else {
            OwnerSettlementStatus.UNVERIFIED_AUTHORIZATION_REQUIRED
        }
        val updatedTx = tx.copy(
            customerSharePaise = split.customerSharePaise,
            platformCommissionPaise = split.platformCommissionPaise,
            splitApplied = true,
            serverVerified = true,
            operatorRefId = operatorReferenceId,
            status = DataSaleStatus.VERIFIED_SUCCESS,
            ownerSettlementStatus = ownerSettlementStatus,
            statusNote = "Verified by telecom operator ($operatorReferenceId). Split 75/25 applied once (${formatPaiseToInr(split.customerSharePaise)} customer / ${formatPaiseToInr(split.platformCommissionPaise)} platform).",
            updatedAtEpochMs = nowMs
        )

        val saleTag = tx.transactionId
        val alreadyHasSaleEntries = existingEntries.any { it.transactionRefId == saleTag }
        if (alreadyHasSaleEntries) {
            return Result.failure(IllegalStateException("Ledger guard: journal entries already exist for $saleTag."))
        }

        val newEntries = listOf(
            LedgerEntry(
                entryId = "LE-${UUID.randomUUID().toString().take(8)}",
                transactionRefId = saleTag,
                accountCode = "ASSET_TELECOM_RECEIVABLE",
                side = LedgerEntrySide.DEBIT,
                amountPaise = split.grossPaise,
                description = "Verified data sale ${tx.dataMb}MB (${tx.operatorId.displayName})",
                createdAtEpochMs = nowMs
            ),
            LedgerEntry(
                entryId = "LE-${UUID.randomUUID().toString().take(8)}",
                transactionRefId = saleTag,
                accountCode = "LIABILITY_CUSTOMER_WALLET_${tx.userId}",
                side = LedgerEntrySide.CREDIT,
                amountPaise = split.customerSharePaise,
                description = "75% customer share for $saleTag",
                createdAtEpochMs = nowMs
            ),
            LedgerEntry(
                entryId = "LE-${UUID.randomUUID().toString().take(8)}",
                transactionRefId = saleTag,
                accountCode = "REVENUE_PLATFORM_COMMISSION_25PCT",
                side = LedgerEntrySide.CREDIT,
                amountPaise = split.platformCommissionPaise,
                description = "25% platform commission (${ownerConfig.upiId}) for $saleTag",
                createdAtEpochMs = nowMs
            )
        )
        return Result.success(updatedTx to newEntries)
    }

    /**
     * Handles failed or reversed data transfer safely without crediting unearned balance.
     */
    fun applyTransferFailureOrReversal(
        tx: DataSaleTransaction,
        reversed: Boolean,
        reason: String,
        existingEntries: List<LedgerEntry>,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<DataSaleTransaction, List<LedgerEntry>> {
        val nextStatus = if (reversed) DataSaleStatus.REVERSED else DataSaleStatus.FAILED
        val updatedTx = tx.copy(
            status = nextStatus,
            statusNote = reason,
            updatedAtEpochMs = nowMs
        )
        val reversalEntries = if (reversed && tx.splitApplied && existingEntries.none { it.transactionRefId == "${tx.transactionId}_REV" }) {
            listOf(
                LedgerEntry(
                    entryId = "LE-${UUID.randomUUID().toString().take(8)}",
                    transactionRefId = "${tx.transactionId}_REV",
                    accountCode = "LIABILITY_CUSTOMER_WALLET_${tx.userId}",
                    side = LedgerEntrySide.DEBIT,
                    amountPaise = tx.customerSharePaise,
                    description = "Reversal debit (customer 75%) for ${tx.transactionId}",
                    createdAtEpochMs = nowMs
                ),
                LedgerEntry(
                    entryId = "LE-${UUID.randomUUID().toString().take(8)}",
                    transactionRefId = "${tx.transactionId}_REV",
                    accountCode = "REVENUE_PLATFORM_COMMISSION_25PCT",
                    side = LedgerEntrySide.DEBIT,
                    amountPaise = tx.platformCommissionPaise,
                    description = "Reversal debit (platform 25%) for ${tx.transactionId}",
                    createdAtEpochMs = nowMs
                ),
                LedgerEntry(
                    entryId = "LE-${UUID.randomUUID().toString().take(8)}",
                    transactionRefId = "${tx.transactionId}_REV",
                    accountCode = "ASSET_TELECOM_RECEIVABLE",
                    side = LedgerEntrySide.CREDIT,
                    amountPaise = tx.grossPaise,
                    description = "Reversal credit for ${tx.transactionId}: $reason",
                    createdAtEpochMs = nowMs
                )
            )
        } else {
            emptyList()
        }
        return updatedTx to reversalEntries
    }

    /**
     * Evaluates the ₹200 minimum automatic withdrawal sweep policy:
     * - Below ₹200 (20,000 paise): refuses payout.
     * - At or above ₹200 with verified destination & no active lock: returns [AutoWithdrawalEvaluation.EligibleForFullSweep]
     *   containing the ENTIRE verified available balance (e.g., ₹200 -> ₹200, ₹350 -> ₹350, ₹850 -> ₹850).
     * - Pending, unverified, disputed, or reversed sales are NEVER included in [summary.availableBalancePaise].
     */
    fun evaluateAutoWithdrawalEligibility(
        user: LocalUserAccount?,
        destination: PayoutDestination?,
        summary: CustomerEarningsSummary,
        existingWithdrawals: List<WithdrawalRecord>,
        backendConfigured: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): AutoWithdrawalEvaluation {
        val access = evaluatePremiumAccess(user, nowMs)
        if (access is PremiumAccessResult.Denied) {
            return AutoWithdrawalEvaluation.Blocked(access.reason)
        }
        if (summary.availableBalancePaise < MIN_WITHDRAWAL_PAISE) {
            return AutoWithdrawalEvaluation.BelowThreshold(
                availableBalancePaise = summary.availableBalancePaise,
                minimumThresholdPaise = MIN_WITHDRAWAL_PAISE
            )
        }
        if (!backendConfigured) {
            return AutoWithdrawalEvaluation.Blocked("Payment provider backend is not connected. Payouts stay queued until approved provider is online.")
        }
        if (destination == null) {
            return AutoWithdrawalEvaluation.Blocked("Add and verify your Bank Account, IFSC, UPI ID, and mobile number before payout.")
        }
        if (destination.userId != user!!.userId) {
            return AutoWithdrawalEvaluation.Blocked("Security block: Payouts can only route to the authenticated customer's own verified destination.")
        }
        if (!destination.mobileVerified) {
            return AutoWithdrawalEvaluation.Blocked("Verified mobile number is required before automatic payout.")
        }
        if (!destination.kycAttested || !destination.adultOrGuardianConfirmed) {
            return AutoWithdrawalEvaluation.Blocked("KYC, tax & adult/guardian authorization confirmation is required before payout.")
        }
        if (destination.verificationStatus != DestinationVerificationStatus.VERIFIED) {
            return AutoWithdrawalEvaluation.Blocked("Payout destination must pass payment-provider verification before automatic transfer.")
        }
        if (existingWithdrawals.any { it.status == WithdrawalStatus.PROCESSING || it.status == WithdrawalStatus.PENDING }) {
            return AutoWithdrawalEvaluation.Blocked("An active payout is already in progress. Waiting for reconciliation before sweeping again.")
        }
        val dayStartMs = nowMs - 24L * 60L * 60L * 1000L
        val last24hWithdrawals = existingWithdrawals.filter {
            it.createdAtEpochMs >= dayStartMs && it.status != WithdrawalStatus.FAILED && it.status != WithdrawalStatus.REVERSED
        }
        if (last24hWithdrawals.size >= MAX_DAILY_WITHDRAWALS_COUNT) {
            return AutoWithdrawalEvaluation.Blocked("Fraud protection: daily limit of $MAX_DAILY_WITHDRAWALS_COUNT payouts reached.")
        }
        val last24hPaise = last24hWithdrawals.sumOf { it.amountPaise }
        if (last24hPaise + summary.availableBalancePaise > MAX_DAILY_WITHDRAWAL_PAISE) {
            return AutoWithdrawalEvaluation.Blocked("Fraud protection: exceeds 24h withdrawal limit of ${formatPaiseToInr(MAX_DAILY_WITHDRAWAL_PAISE)}.")
        }
        return AutoWithdrawalEvaluation.EligibleForFullSweep(
            sweepAmountPaise = summary.availableBalancePaise,
            destination = destination
        )
    }

    /**
     * Triggers an automatic payout sweeping 100% of the customer's verified available balance
     * whenever the ₹200 (20,000 paise) minimum threshold is met. Never caps the sweep to ₹200.
     */
    fun triggerAutomaticFullSweepWithdrawal(
        user: LocalUserAccount?,
        destination: PayoutDestination?,
        summary: CustomerEarningsSummary,
        existingWithdrawals: List<WithdrawalRecord>,
        idempotencyKey: String,
        backendConfigured: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): Result<Pair<WithdrawalRecord, List<LedgerEntry>>> {
        val eval = evaluateAutoWithdrawalEligibility(
            user = user,
            destination = destination,
            summary = summary,
            existingWithdrawals = existingWithdrawals,
            backendConfigured = backendConfigured,
            nowMs = nowMs
        )
        return when (eval) {
            is AutoWithdrawalEvaluation.BelowThreshold -> {
                Result.failure(
                    IllegalStateException(
                        "Automatic withdrawal blocked: verified balance ${formatPaiseToInr(eval.availableBalancePaise)} is below the ₹200.00 minimum threshold."
                    )
                )
            }
            is AutoWithdrawalEvaluation.Blocked -> {
                Result.failure(IllegalStateException(eval.reason))
            }
            is AutoWithdrawalEvaluation.EligibleForFullSweep -> {
                initiateWithdrawal(
                    user = user,
                    amountPaise = eval.sweepAmountPaise,
                    destination = eval.destination,
                    summary = summary,
                    existingWithdrawals = existingWithdrawals,
                    idempotencyKey = idempotencyKey,
                    backendConfigured = backendConfigured,
                    nowMs = nowMs
                )
            }
        }
    }

    /**
     * Evaluates customer payout eligibility, rate limits, fraud checks, and idempotency before initiating withdrawal.
     */
    fun initiateWithdrawal(
        user: LocalUserAccount?,
        amountPaise: Long,
        destination: PayoutDestination?,
        summary: CustomerEarningsSummary,
        existingWithdrawals: List<WithdrawalRecord>,
        idempotencyKey: String,
        backendConfigured: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): Result<Pair<WithdrawalRecord, List<LedgerEntry>>> {
        val access = evaluatePremiumAccess(user, nowMs)
        if (access is PremiumAccessResult.Denied) {
            return Result.failure(IllegalStateException(access.reason))
        }
        if (!backendConfigured) {
            return Result.failure(IllegalStateException("Payment provider backend is not configured. Withdrawals cannot execute locally."))
        }
        if (destination == null) {
            return Result.failure(IllegalStateException("Add and verify your Bank Account, UPI ID, and mobile number before withdrawing."))
        }
        if (destination.userId != user!!.userId) {
            return Result.failure(IllegalStateException("Security block: Payouts can only go to the authenticated customer's own verified destination."))
        }
        if (!destination.mobileVerified) {
            return Result.failure(IllegalStateException("Verified mobile number is required before withdrawing earnings."))
        }
        if (!destination.kycAttested || !destination.adultOrGuardianConfirmed) {
            return Result.failure(IllegalStateException("KYC, tax & adult/guardian authorization confirmation is required before payout."))
        }
        if (destination.verificationStatus != DestinationVerificationStatus.VERIFIED) {
            return Result.failure(IllegalStateException("Payout destination must pass payment-provider verification before transfer."))
        }
        if (amountPaise < MIN_WITHDRAWAL_PAISE) {
            return Result.failure(IllegalArgumentException("Minimum withdrawal is ${formatPaiseToInr(MIN_WITHDRAWAL_PAISE)}."))
        }
        if (amountPaise > summary.availableBalancePaise) {
            return Result.failure(IllegalStateException("Insufficient verified earnings (${formatPaiseToInr(summary.availableBalancePaise)} available)."))
        }
        if (existingWithdrawals.any { it.idempotencyKey == idempotencyKey }) {
            return Result.failure(IllegalStateException("Duplicate payout request blocked by idempotency key."))
        }
        if (existingWithdrawals.any { it.status == WithdrawalStatus.PROCESSING || it.status == WithdrawalStatus.PENDING }) {
            return Result.failure(IllegalStateException("An active payout is already in progress. Wait for reconciliation before initiating another."))
        }

        // Daily velocity & fraud cap check
        val dayStartMs = nowMs - 24L * 60L * 60L * 1000L
        val last24hWithdrawals = existingWithdrawals.filter {
            it.createdAtEpochMs >= dayStartMs && it.status != WithdrawalStatus.FAILED && it.status != WithdrawalStatus.REVERSED
        }
        if (last24hWithdrawals.size >= MAX_DAILY_WITHDRAWALS_COUNT) {
            return Result.failure(IllegalStateException("Fraud protection: daily limit of $MAX_DAILY_WITHDRAWALS_COUNT payouts reached."))
        }
        val last24hPaise = last24hWithdrawals.sumOf { it.amountPaise }
        if (last24hPaise + amountPaise > MAX_DAILY_WITHDRAWAL_PAISE) {
            return Result.failure(IllegalStateException("Fraud protection: exceeds 24h withdrawal limit of ${formatPaiseToInr(MAX_DAILY_WITHDRAWAL_PAISE)}."))
        }

        val withdrawalId = "WDR-${UUID.randomUUID().toString().take(8).uppercase(Locale.US)}"
        val record = WithdrawalRecord(
            withdrawalId = withdrawalId,
            idempotencyKey = idempotencyKey,
            userId = user.userId,
            destinationId = destination.destinationId,
            methodType = destination.methodType,
            maskedDestination = destination.maskedAccountOrUpi,
            amountPaise = amountPaise,
            workflowStep = 7,
            status = WithdrawalStatus.PROCESSING,
            providerStatusMessage = "Full-balance auto payout (${formatPaiseToInr(amountPaise)}) submitted via ${destination.methodType.label}. Target 2–5 min where supported.",
            estimatedResolutionText = "Target 2–5 min (subject to banking/NPCI rails)",
            providerReferenceId = null,
            createdAtEpochMs = nowMs,
            updatedAtEpochMs = nowMs,
            retryCount = 0,
            maxRetries = 3,
            retryableFailure = false,
            failureCode = null
        )
        val reserveEntries = listOf(
            LedgerEntry(
                entryId = "LE-${UUID.randomUUID().toString().take(8)}",
                transactionRefId = withdrawalId,
                accountCode = "LIABILITY_CUSTOMER_WALLET_${user.userId}",
                side = LedgerEntrySide.DEBIT,
                amountPaise = amountPaise,
                description = "Auto-sweep withdrawal reserve for $withdrawalId (${destination.maskedAccountOrUpi})",
                createdAtEpochMs = nowMs
            ),
            LedgerEntry(
                entryId = "LE-${UUID.randomUUID().toString().take(8)}",
                transactionRefId = withdrawalId,
                accountCode = "LIABILITY_PAYOUT_CLEARING",
                side = LedgerEntrySide.CREDIT,
                amountPaise = amountPaise,
                description = "Clearing hold for $withdrawalId",
                createdAtEpochMs = nowMs
            )
        )
        return Result.success(record to reserveEntries)
    }

    /**
     * Safely prepares a bounded retry for a confirmed temporary gateway failure (`FAILED` + `retryableFailure = true`).
     * Never retries an active `PROCESSING`/`PENDING` or terminal `SUCCESSFUL`/`REVERSED` payout.
     */
    fun prepareSafeRetry(
        failedRecord: WithdrawalRecord,
        summary: CustomerEarningsSummary,
        existingWithdrawals: List<WithdrawalRecord>,
        backendConfigured: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): Result<Pair<WithdrawalRecord, List<LedgerEntry>>> {
        if (!backendConfigured) {
            return Result.failure(IllegalStateException("Payment provider backend is offline; retry paused."))
        }
        if (failedRecord.status != WithdrawalStatus.FAILED) {
            return Result.failure(IllegalStateException("Only FAILED payouts can be retried (current: ${failedRecord.status.label})."))
        }
        if (!failedRecord.retryableFailure) {
            return Result.failure(IllegalStateException("Permanent payout failure (${failedRecord.failureCode ?: "INVALID_DESTINATION"}) cannot be auto-retried. Update bank/UPI details first."))
        }
        if (failedRecord.retryCount >= failedRecord.maxRetries) {
            return Result.failure(IllegalStateException("Maximum retry limit (${failedRecord.maxRetries}) reached for ${failedRecord.withdrawalId}."))
        }
        if (existingWithdrawals.any { it.status == WithdrawalStatus.PROCESSING || it.status == WithdrawalStatus.PENDING }) {
            return Result.failure(IllegalStateException("Another payout is currently active; retry queued safely."))
        }
        if (failedRecord.amountPaise < MIN_WITHDRAWAL_PAISE || failedRecord.amountPaise > summary.availableBalancePaise) {
            return Result.failure(IllegalStateException("Insufficient verified balance (${formatPaiseToInr(summary.availableBalancePaise)}) for safe retry."))
        }

        val nextAttempt = failedRecord.retryCount + 1
        val retryKey = "${failedRecord.idempotencyKey}-R$nextAttempt"
        val updated = failedRecord.copy(
            idempotencyKey = retryKey,
            workflowStep = 7,
            status = WithdrawalStatus.PROCESSING,
            retryCount = nextAttempt,
            retryableFailure = false,
            providerStatusMessage = "Safe retry #$nextAttempt of ${failedRecord.maxRetries} submitted to payment provider.",
            estimatedResolutionText = "Target 2–5 min retry reconciliation",
            updatedAtEpochMs = nowMs
        )
        val reserveTag = "${failedRecord.withdrawalId}_R$nextAttempt"
        val reserveEntries = listOf(
            LedgerEntry(
                entryId = "LE-${UUID.randomUUID().toString().take(8)}",
                transactionRefId = reserveTag,
                accountCode = "LIABILITY_CUSTOMER_WALLET_${failedRecord.userId}",
                side = LedgerEntrySide.DEBIT,
                amountPaise = failedRecord.amountPaise,
                description = "Retry #$nextAttempt reserve for ${failedRecord.withdrawalId}",
                createdAtEpochMs = nowMs
            ),
            LedgerEntry(
                entryId = "LE-${UUID.randomUUID().toString().take(8)}",
                transactionRefId = reserveTag,
                accountCode = "LIABILITY_PAYOUT_CLEARING",
                side = LedgerEntrySide.CREDIT,
                amountPaise = failedRecord.amountPaise,
                description = "Retry #$nextAttempt clearing hold for ${failedRecord.withdrawalId}",
                createdAtEpochMs = nowMs
            )
        )
        return Result.success(updated to reserveEntries)
    }

    /**
     * Processes idempotent payment-provider webhook callbacks & reconciliation polling
     * (Steps 8–10: Processing -> Pending / Successful / Failed / Reversed).
     */
    fun applyPayoutWebhookCallback(
        record: WithdrawalRecord,
        callbackEventId: String,
        processedCallbackIds: MutableSet<String>,
        newStatus: WithdrawalStatus,
        providerReferenceId: String?,
        providerMessage: String,
        estimatedResolution: String,
        existingEntries: List<LedgerEntry>,
        retryableFailure: Boolean = false,
        failureCode: String? = null,
        nowMs: Long = System.currentTimeMillis()
    ): Result<Pair<WithdrawalRecord, List<LedgerEntry>>> {
        if (!processedCallbackIds.add(callbackEventId)) {
            return Result.failure(IllegalStateException("Duplicate callback ignored ($callbackEventId)."))
        }
        if (record.status == WithdrawalStatus.SUCCESSFUL && newStatus != WithdrawalStatus.REVERSED) {
            return Result.failure(IllegalStateException("Payout ${record.withdrawalId} is already settled; duplicate callback rejected."))
        }
        if (record.status == WithdrawalStatus.FAILED && newStatus == WithdrawalStatus.SUCCESSFUL) {
            return Result.failure(IllegalStateException("Failed payout ${record.withdrawalId} cannot be marked successful without a new idempotency key."))
        }

        val updatedRecord = record.copy(
            workflowStep = when (newStatus) {
                WithdrawalStatus.PROCESSING -> 7
                WithdrawalStatus.PENDING -> 8
                WithdrawalStatus.SUCCESSFUL -> 10
                WithdrawalStatus.FAILED -> 9
                WithdrawalStatus.REVERSED -> 10
            },
            status = newStatus,
            providerStatusMessage = providerMessage,
            estimatedResolutionText = estimatedResolution,
            providerReferenceId = providerReferenceId ?: record.providerReferenceId,
            retryableFailure = if (newStatus == WithdrawalStatus.FAILED) retryableFailure else false,
            failureCode = if (newStatus == WithdrawalStatus.FAILED) failureCode else null,
            updatedAtEpochMs = nowMs
        )

        val entries = when (newStatus) {
            WithdrawalStatus.SUCCESSFUL -> {
                val txRef = "${record.withdrawalId}_SETTLE"
                if (existingEntries.any { it.transactionRefId == txRef }) emptyList()
                else listOf(
                    LedgerEntry(
                        entryId = "LE-${UUID.randomUUID().toString().take(8)}",
                        transactionRefId = txRef,
                        accountCode = "LIABILITY_PAYOUT_CLEARING",
                        side = LedgerEntrySide.DEBIT,
                        amountPaise = record.amountPaise,
                        description = "Provider settled $providerReferenceId",
                        createdAtEpochMs = nowMs
                    ),
                    LedgerEntry(
                        entryId = "LE-${UUID.randomUUID().toString().take(8)}",
                        transactionRefId = txRef,
                        accountCode = "ASSET_PAYOUT_BANK_POOL",
                        side = LedgerEntrySide.CREDIT,
                        amountPaise = record.amountPaise,
                        description = "Disbursed to ${record.maskedDestination}",
                        createdAtEpochMs = nowMs
                    )
                )
            }
            WithdrawalStatus.FAILED, WithdrawalStatus.REVERSED -> {
                val attemptTag = if (record.retryCount > 0) "_R${record.retryCount}" else ""
                val txRef = "${record.withdrawalId}${attemptTag}_REFUND"
                if (existingEntries.any { it.transactionRefId == txRef }) emptyList()
                else listOf(
                    LedgerEntry(
                        entryId = "LE-${UUID.randomUUID().toString().take(8)}",
                        transactionRefId = txRef,
                        accountCode = "LIABILITY_PAYOUT_CLEARING",
                        side = LedgerEntrySide.DEBIT,
                        amountPaise = record.amountPaise,
                        description = "Return clearing hold (${newStatus.label})",
                        createdAtEpochMs = nowMs
                    ),
                    LedgerEntry(
                        entryId = "LE-${UUID.randomUUID().toString().take(8)}",
                        transactionRefId = txRef,
                        accountCode = "LIABILITY_CUSTOMER_WALLET_${record.userId}",
                        side = LedgerEntrySide.CREDIT,
                        amountPaise = record.amountPaise,
                        description = "Restored balance after ${newStatus.label} (${record.withdrawalId})",
                        createdAtEpochMs = nowMs
                    )
                )
            }
            WithdrawalStatus.PROCESSING, WithdrawalStatus.PENDING -> emptyList()
        }
        return Result.success(updatedRecord to entries)
    }

    fun computeEarningsSummary(
        sales: List<DataSaleTransaction>,
        withdrawals: List<WithdrawalRecord>,
        ledgerEntries: List<LedgerEntry>
    ): CustomerEarningsSummary {
        val verifiedSales = sales.filter { it.status == DataSaleStatus.VERIFIED_SUCCESS && it.serverVerified }
        val pendingOrDisputedSalesPaise = sales
            .filter {
                it.status == DataSaleStatus.INITIATED ||
                    it.status == DataSaleStatus.OPERATOR_TRANSFER_PENDING ||
                    it.status == DataSaleStatus.REVERSED
            }
            .sumOf { calculate7525Split(it.grossPaise).customerSharePaise }

        val totalSoldMb = verifiedSales.sumOf { it.dataMb }
        val totalGross = verifiedSales.sumOf { it.grossPaise }
        val totalCustomerEarned = verifiedSales.sumOf { it.customerSharePaise }
        val totalCommission = verifiedSales.sumOf { it.platformCommissionPaise }

        val pendingWithdrawals = withdrawals
            .filter { it.status == WithdrawalStatus.PROCESSING || it.status == WithdrawalStatus.PENDING }
            .sumOf { it.amountPaise }
        val completedWithdrawals = withdrawals
            .filter { it.status == WithdrawalStatus.SUCCESSFUL }
            .sumOf { it.amountPaise }

        val availableBalance = (totalCustomerEarned - pendingWithdrawals - completedWithdrawals).coerceAtLeast(0L)
        val failedCount = sales.count { it.status == DataSaleStatus.FAILED } +
            withdrawals.count { it.status == WithdrawalStatus.FAILED }
        val reversedCount = sales.count { it.status == DataSaleStatus.REVERSED } +
            withdrawals.count { it.status == WithdrawalStatus.REVERSED }

        return CustomerEarningsSummary(
            totalDataSoldMb = totalSoldMb,
            totalGrossSalePaise = totalGross,
            totalCustomerEarningsPaise = totalCustomerEarned,
            totalPlatformCommissionPaise = totalCommission,
            availableBalancePaise = availableBalance,
            pendingWithdrawalsPaise = pendingWithdrawals,
            completedWithdrawalsPaise = completedWithdrawals,
            failedTransactionsCount = failedCount,
            reversedTransactionsCount = reversedCount,
            isLedgerBalanced = computeLedgerImbalancePaise(ledgerEntries) == 0L,
            pendingOrDisputedSalesPaise = pendingOrDisputedSalesPaise
        )
    }

    fun computeAdminMetrics(
        sales: List<DataSaleTransaction>,
        withdrawals: List<WithdrawalRecord>,
        customersCount: Int,
        auditLogsCount: Int,
        sandboxModeActive: Boolean
    ): AdminDashboardMetrics {
        val verified = sales.filter { it.status == DataSaleStatus.VERIFIED_SUCCESS && it.serverVerified }
        val pending = withdrawals.filter { it.status == WithdrawalStatus.PROCESSING || it.status == WithdrawalStatus.PENDING }
        val successful = withdrawals.filter { it.status == WithdrawalStatus.SUCCESSFUL }
        val failed = withdrawals.filter { it.status == WithdrawalStatus.FAILED }
        return AdminDashboardMetrics(
            totalVerifiedSalesCount = verified.size,
            totalGrossSalesPaise = verified.sumOf { it.grossPaise },
            totalCustomerEarningsPaise = verified.sumOf { it.customerSharePaise },
            totalPlatformCommissionPaise = verified.sumOf { it.platformCommissionPaise },
            pendingPayoutsCount = pending.size,
            pendingPayoutsPaise = pending.sumOf { it.amountPaise },
            successfulPayoutsCount = successful.size,
            successfulPayoutsPaise = successful.sumOf { it.amountPaise },
            failedPayoutsCount = failed.size,
            retryableFailedPayoutsCount = failed.count { it.retryableFailure && it.retryCount < it.maxRetries },
            totalCustomersCount = customersCount,
            auditLogsCount = auditLogsCount,
            sandboxModeActive = sandboxModeActive
        )
    }

    fun computeLedgerImbalancePaise(entries: List<LedgerEntry>): Long {
        val debits = entries.filter { it.side == LedgerEntrySide.DEBIT }.sumOf { it.amountPaise }
        val credits = entries.filter { it.side == LedgerEntrySide.CREDIT }.sumOf { it.amountPaise }
        return debits - credits
    }

    fun buildReconciliationReport(
        ownerConfig: OwnerSettlementConfig,
        sales: List<DataSaleTransaction>,
        ledgerEntries: List<LedgerEntry>,
        nowMs: Long = System.currentTimeMillis()
    ): ReconciliationReport {
        val verifiedSales = sales.filter { it.status == DataSaleStatus.VERIFIED_SUCCESS && it.serverVerified }
        val settledComm = verifiedSales
            .filter { it.ownerSettlementStatus == OwnerSettlementStatus.SETTLED }
            .sumOf { it.platformCommissionPaise }
        val heldComm = verifiedSales
            .filter { it.ownerSettlementStatus != OwnerSettlementStatus.SETTLED }
            .sumOf { it.platformCommissionPaise }
        val imbalance = computeLedgerImbalancePaise(ledgerEntries)

        return ReconciliationReport(
            generatedAtEpochMs = nowMs,
            ownerUpiId = ownerConfig.upiId,
            ownerSettlementEligible = ownerConfig.canSettleCommission,
            verifiedSalesCount = verifiedSales.size,
            grossVolumePaise = verifiedSales.sumOf { it.grossPaise },
            totalCustomerCreditsPaise = verifiedSales.sumOf { it.customerSharePaise },
            totalPlatformCommissionPaise = verifiedSales.sumOf { it.platformCommissionPaise },
            settledCommissionPaise = settledComm,
            heldCommissionPaise = heldComm,
            ledgerBalanced = imbalance == 0L,
            ledgerDiscrepancyPaise = imbalance
        )
    }
}
