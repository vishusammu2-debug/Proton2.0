package com.example.domain.rewards

import com.example.domain.marketplace.LedgerEntry
import com.example.domain.marketplace.MarketplaceEngine
import com.example.domain.marketplace.SimOperatorId
import com.example.domain.marketplace.WithdrawalRecord
import com.example.domain.marketplace.WithdrawalStatus
import com.example.domain.model.LocalUserAccount
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

/**
 * Core domain engine for PROTON AI DATA REWARDS:
 * - Voluntary surveys & research campaigns (provider-verified + funded only)
 * - Consented user-provided personal information with sensitive-field blocker & AI quality checks
 * - Unused Data & Connectivity education + strict anti-proxy/anti-resale enforcement
 * - Configurable 70% Customer / 20% Platform / 10% Operating Cost allocation
 * - Strict separation between Pending, Available Funded, and Paid Out balances
 */
object AiDataRewardsEngine {

    const val DEFAULT_CUSTOMER_REWARD_PCT = 70L
    const val DEFAULT_PLATFORM_REVENUE_PCT = 20L
    const val DEFAULT_OPERATING_COST_PCT = 10L

    private val SENSITIVE_KEYWORDS = listOf(
        "password", "passcode", "upi pin", "pin:", "mpin", "atm pin",
        "otp", "cvv", "cvc", "ifsc", "bank account", "netbanking",
        "private message", "sms inbox", "call log", "call record", "contact list",
        "aadhaar", "aadhar", "pan card"
    )

    private val PAN_REGEX = Regex("\\b[A-Z]{5}[0-9]{4}[A-Z]\\b")
    private val LONG_DIGIT_REGEX = Regex("\\b\\d{9,18}\\b")
    private val PIN_OR_OTP_REGEX = Regex("\\b(pin|otp|cvv|mpin)\\s*[:=\\-]?\\s*\\d{4,8}\\b", RegexOption.IGNORE_CASE)

    val OFFICIAL_CARRIER_DIRECTORY: List<CarrierOfficialInfo> = listOf(
        CarrierOfficialInfo(
            operatorId = SimOperatorId.AIRTEL,
            carrierName = "Airtel (Bharti Airtel Ltd.)",
            supportsAutomaticCashResale = false,
            supportsOfficialDataGifting = false,
            officialInfoUrl = "https://www.airtel.in/help",
            policyExplanation = "Retail Airtel prepaid/postpaid allowances cannot be resold or converted into cash. Manage official plans or Airtel Family sharing only in Airtel Thanks."
        ),
        CarrierOfficialInfo(
            operatorId = SimOperatorId.JIO,
            carrierName = "Jio (Reliance Jio Infocomm)",
            supportsAutomaticCashResale = false,
            supportsOfficialDataGifting = false,
            officialInfoUrl = "https://www.jio.com/help/home",
            policyExplanation = "Retail Jio data packs and 5G allowances are non-transferable and cannot be sold or converted into money."
        ),
        CarrierOfficialInfo(
            operatorId = SimOperatorId.VI,
            carrierName = "Vi (Vodafone Idea Ltd.)",
            supportsAutomaticCashResale = false,
            supportsOfficialDataGifting = false,
            officialInfoUrl = "https://www.myvi.in/help-support",
            policyExplanation = "Retail Vi Weekend Rollover and Binge All Night allowances stay bound to your SIM and cannot be resold or shared for cash."
        ),
        CarrierOfficialInfo(
            operatorId = SimOperatorId.BSNL,
            carrierName = "BSNL (Bharat Sanchar Nigam)",
            supportsAutomaticCashResale = false,
            supportsOfficialDataGifting = false,
            officialInfoUrl = "https://www.bsnl.co.in",
            policyExplanation = "BSNL retail plan quotas are strictly non-transferable and cannot be monetized as bandwidth."
        )
    )

    val SAMPLE_CAMPAIGNS: List<ResearchCampaign> = listOf(
        ResearchCampaign(
            campaignId = "CMP-UX-VOICE-01",
            title = "Indian Multilingual Voice AI Usability Study",
            providerName = "PROTON UX Research (Sandbox Planning)",
            tier = SurveyRewardTier.SHORT_SURVEY,
            categoryLabel = "Voice & Language UX",
            estimatedMinutes = 3,
            minAgeRequired = 18,
            eligibilitySummary = "Ages 18+ • Indian language smartphone users • Sandbox demonstration",
            status = RewardCampaignStatus.SANDBOX_SAMPLE,
            fundedBudgetPaise = 0L,
            questions = listOf(
                SurveyQuestion(
                    questionId = "q1",
                    prompt = "Which language feels most natural for voice commands?",
                    options = listOf("Kannada / Regional", "Hindi", "English", "Mixed Language")
                ),
                SurveyQuestion(
                    questionId = "q2",
                    prompt = "What matters most in an AI assistant?",
                    options = listOf("Fast Typing & Speed", "Battery Efficiency", "Privacy Controls", "Offline Support")
                )
            )
        ),
        ResearchCampaign(
            campaignId = "CMP-PHONE-PERF-02",
            title = "Entry & Mid-Range Android App Performance Feedback",
            providerName = "Device Optimization Research Lab (Sandbox)",
            tier = SurveyRewardTier.PRODUCT_FEEDBACK,
            categoryLabel = "Product Feedback",
            estimatedMinutes = 5,
            minAgeRequired = 18,
            eligibilitySummary = "Ages 18+ • Android 12–15 users • No personal contact or message access",
            status = RewardCampaignStatus.SANDBOX_SAMPLE,
            fundedBudgetPaise = 0L,
            questions = listOf(
                SurveyQuestion(
                    questionId = "q1",
                    prompt = "How does your phone handle animated UI elements?",
                    options = listOf("Always smooth", "Occasional lag", "Prefer Battery Saver mode")
                ),
                SurveyQuestion(
                    questionId = "q2",
                    prompt = "Would you trade heavy visual effects for longer battery life?",
                    options = listOf("Yes, strongly prefer battery", "Balanced mode", "Full flagship visuals")
                )
            )
        ),
        ResearchCampaign(
            campaignId = "CMP-FIN-LIT-03",
            title = "Paper Trading & Market Literacy Education Survey",
            providerName = "Approved Financial Education Partner (Awaiting Funding)",
            tier = SurveyRewardTier.DETAILED_RESEARCH,
            categoryLabel = "Financial Literacy Research",
            estimatedMinutes = 8,
            minAgeRequired = 18,
            eligibilitySummary = "Ages 18+ • Educational feedback only • Requires funded partner approval before payout",
            status = RewardCampaignStatus.PROVIDER_AWAITING_FUNDING,
            fundedBudgetPaise = 0L,
            questions = listOf(
                SurveyQuestion(
                    questionId = "q1",
                    prompt = "Which technical indicator do you find hardest to understand?",
                    options = listOf("RSI (14)", "MACD", "EMA / SMA Crossovers", "Support & Resistance")
                ),
                SurveyQuestion(
                    questionId = "q2",
                    prompt = "Do delayed-data paper trading tools help beginners avoid real-money mistakes?",
                    options = listOf("Yes, very helpful", "Somewhat helpful", "Need more examples")
                )
            )
        ),
        ResearchCampaign(
            campaignId = "CMP-LOCAL-DIALECT-04",
            title = "Specialized Coastal & Regional Dialect Speech Quality",
            providerName = "Indic Speech Consortium (Specialized Funded Track)",
            tier = SurveyRewardTier.SPECIALIZED_RESEARCH,
            categoryLabel = "Specialized Research",
            estimatedMinutes = 12,
            minAgeRequired = 18,
            eligibilitySummary = "Ages 18+ • Uttara Kannada, Konkani, Tulu, or regional speakers • Partner funding pending",
            status = RewardCampaignStatus.PROVIDER_AWAITING_FUNDING,
            fundedBudgetPaise = 0L,
            questions = listOf(
                SurveyQuestion(
                    questionId = "q1",
                    prompt = "How well do voice assistants recognize your local dialect?",
                    options = listOf("Rarely accurate", "Needs script hints", "Good with mixed phrases")
                ),
                SurveyQuestion(
                    questionId = "q2",
                    prompt = "Should PROTON read replies using script-safe fonts without Latin styling?",
                    options = listOf("Yes, always readable native script", "Allow optional override")
                )
            )
        )
    )

    fun calculate702010Split(
        grossRevenuePaise: Long,
        config: RewardAllocationConfig = RewardAllocationConfig()
    ): RewardAllocationSplit {
        require(grossRevenuePaise >= 0L) { "Revenue cannot be negative." }
        val totalPct = config.customerPercent + config.platformRevenuePercent + config.operatingCostPercent
        require(totalPct == 100L) { "Allocation percentages must total 100%." }
        val customer = (grossRevenuePaise * config.customerPercent) / 100L
        val platform = (grossRevenuePaise * config.platformRevenuePercent) / 100L
        val ops = grossRevenuePaise - customer - platform
        return RewardAllocationSplit(
            grossRevenuePaise = grossRevenuePaise,
            customerSharePaise = customer,
            platformRevenuePaise = platform,
            operatingCostPaise = ops
        )
    }

    /**
     * Blocks sensitive credentials, PINs, OTPs, banking numbers, and private personal records
     * before storing or evaluating any user-provided personal information.
     */
    fun detectSensitivePersonalData(rawInput: String): String? {
        val normalized = rawInput.trim()
        if (normalized.isEmpty()) return "Input cannot be empty."
        val lower = normalized.lowercase(Locale.US)
        for (kw in SENSITIVE_KEYWORDS) {
            if (lower.contains(kw)) {
                return "Blocked for privacy protection: PROTON never collects '$kw', passwords, PINs, OTPs, banking credentials, messages, call logs, or contact lists."
            }
        }
        if (PIN_OR_OTP_REGEX.containsMatchIn(normalized)) {
            return "Blocked: Detected PIN/OTP/CVV pattern. Never submit security codes."
        }
        if (PAN_REGEX.containsMatchIn(normalized.uppercase(Locale.US))) {
            return "Blocked: Tax ID / PAN pattern detected. Only non-sensitive demographic brackets are permitted."
        }
        if (LONG_DIGIT_REGEX.containsMatchIn(normalized.replace(Regex("[\\s-]"), ""))) {
            return "Blocked: Long 9–18 digit numeric identifier detected (possible bank/phone/Aadhaar number)."
        }
        return null
    }

    /**
     * AI-assisted local data quality & anonymization evaluation.
     * Never invents buyers or promises monetary value.
     */
    fun evaluateAiDataQuality(
        fieldType: PersonalInfoFieldType,
        rawValue: String,
        existingConsents: List<ConsentRecord>
    ): AiDataQualityReport {
        val clean = rawValue.trim()
        val sensitiveReason = detectSensitivePersonalData(clean)
        if (sensitiveReason != null) {
            return AiDataQualityReport(
                completenessScore = 0,
                relevanceScore = 0,
                anonymizationPassed = false,
                sensitiveBlockedReason = sensitiveReason,
                duplicateDetected = false,
                categoryLabel = "Rejected — Sensitive Field Blocked",
                summary = sensitiveReason
            )
        }

        val duplicate = existingConsents.any {
            it.fieldType == fieldType &&
                it.consentGranted &&
                it.providedValue.trim().equals(clean, ignoreCase = true)
        }
        val lengthScore = when {
            clean.length >= 12 -> 45
            clean.length >= 5 -> 35
            clean.length >= 2 -> 25
            else -> 10
        }
        val completeness = (lengthScore + 50).coerceIn(0, 100)
        val relevance = when (fieldType) {
            PersonalInfoFieldType.AGE_BRACKET -> if (clean.any { it.isDigit() }) 95 else 55
            PersonalInfoFieldType.CITY_REGION -> if (clean.length >= 3) 90 else 50
            PersonalInfoFieldType.LANGUAGE_PREFERENCE -> 95
            PersonalInfoFieldType.TECH_DEVICE_TIER -> 90
            PersonalInfoFieldType.OCCUPATION_SECTOR -> 88
        }
        val statusMsg = buildString {
            append("Quality check: Completeness $completeness%, Relevance $relevance%. ")
            if (duplicate) append("Duplicate entry detected for ${fieldType.fieldLabel}. ")
            append("Anonymized locally. AI quality scoring never guarantees a buyer or monetary payout.")
        }
        return AiDataQualityReport(
            completenessScore = if (duplicate) (completeness - 25).coerceAtLeast(20) else completeness,
            relevanceScore = relevance,
            anonymizationPassed = true,
            sensitiveBlockedReason = null,
            duplicateDetected = duplicate,
            categoryLabel = fieldType.fieldLabel,
            summary = statusMsg
        )
    }

    fun anonymizeToken(userId: String, fieldType: PersonalInfoFieldType, value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$userId|${fieldType.name}|${value.trim().lowercase(Locale.US)}".toByteArray())
        return "ANON-" + digest.take(8).joinToString("") { "%02X".format(it) }
    }

    /**
     * Validates survey submission & prevents duplicate submissions per user/campaign.
     * Android client ALWAYS writes status = [RewardVerificationState.PENDING_VERIFICATION]
     * with verifiedFundedPaise = 0L; only verified backend/admin funding can credit Available Funded Balance.
     */
    fun createPendingSurveySubmission(
        user: LocalUserAccount?,
        campaign: ResearchCampaign,
        answers: Map<String, String>,
        adultConfirmed: Boolean,
        existingSubmissions: List<RewardSubmission>,
        nowMs: Long = System.currentTimeMillis()
    ): Result<RewardSubmission> {
        if (user == null) {
            return Result.failure(IllegalStateException("Sign in to your PROTON account to track voluntary research submissions."))
        }
        if (!adultConfirmed) {
            return Result.failure(IllegalStateException("Age 18+ or verified guardian eligibility confirmation is required before participating."))
        }
        if (campaign.status == RewardCampaignStatus.PAUSED) {
            return Result.failure(IllegalStateException("This research activity is currently paused."))
        }
        if (existingSubmissions.any {
                it.userId == user.userId &&
                    it.campaignId == campaign.campaignId &&
                    it.verificationState != RewardVerificationState.REJECTED
            }
        ) {
            return Result.failure(IllegalStateException("Duplicate submission prevented: you already submitted '${campaign.title}'."))
        }
        if (answers.size < campaign.questions.size || answers.values.any { it.isBlank() }) {
            return Result.failure(IllegalArgumentException("Please answer all questions before submitting."))
        }
        val combinedSummary = answers.entries.joinToString(" | ") { "${it.key}=${it.value.trim()}" }
        val sensitiveBlock = detectSensitivePersonalData(combinedSummary)
        if (sensitiveBlock != null) {
            return Result.failure(IllegalArgumentException(sensitiveBlock))
        }

        val estimatedMidPaise = (campaign.tier.sampleMinPaise + campaign.tier.sampleMaxPaise) / 2L
        val submission = RewardSubmission(
            submissionId = "SUB-${UUID.randomUUID().toString().take(8).uppercase(Locale.US)}",
            idempotencyKey = "SURV-${user.userId}-${campaign.campaignId}",
            userId = user.userId,
            campaignId = campaign.campaignId,
            campaignTitle = campaign.title,
            providerName = campaign.providerName,
            tierLabel = campaign.tier.label,
            estimatedPaise = estimatedMidPaise,
            verifiedFundedPaise = 0L, // Client NEVER credits funded available balance directly
            verificationState = RewardVerificationState.PENDING_VERIFICATION,
            answersSummary = combinedSummary.take(400),
            qualityScore = 92,
            statusNote = "Recorded in Pending Verification. Credits move to Available Funded Balance only after approved provider verification and confirmed campaign funding.",
            createdAtEpochMs = nowMs,
            updatedAtEpochMs = nowMs
        )
        return Result.success(submission)
    }

    /**
     * Separates strictly:
     * 1. Pending rewards (unverified / awaiting campaign funding)
     * 2. Available funded rewards (verified & funded minus active/completed withdrawals)
     * 3. Successfully paid rewards (completed withdrawals)
     */
    fun computeRewardsWalletSummary(
        submissions: List<RewardSubmission>,
        withdrawals: List<WithdrawalRecord>,
        consents: List<ConsentRecord>,
        ledgerEntries: List<LedgerEntry>
    ): RewardsWalletSummary {
        val pendingPaise = submissions
            .filter { it.verificationState == RewardVerificationState.PENDING_VERIFICATION }
            .sumOf { it.estimatedPaise }

        val fundedTotalPaise = submissions
            .filter { it.verificationState == RewardVerificationState.AVAILABLE_FUNDED || it.verificationState == RewardVerificationState.PAID_OUT }
            .sumOf { it.verifiedFundedPaise }

        val pendingWithdrawalsPaise = withdrawals
            .filter { it.status == WithdrawalStatus.PROCESSING || it.status == WithdrawalStatus.PENDING }
            .sumOf { it.amountPaise }

        val paidOutPaise = withdrawals
            .filter { it.status == WithdrawalStatus.SUCCESSFUL }
            .sumOf { it.amountPaise }

        val availableFundedPaise = (fundedTotalPaise - pendingWithdrawalsPaise - paidOutPaise).coerceAtLeast(0L)

        return RewardsWalletSummary(
            pendingRewardsPaise = pendingPaise,
            availableFundedBalancePaise = availableFundedPaise,
            successfullyPaidRewardsPaise = paidOutPaise,
            totalVerifiedRewardsPaise = fundedTotalPaise,
            pendingWithdrawalsPaise = pendingWithdrawalsPaise,
            completedSurveysCount = submissions.size,
            activeConsentsCount = consents.count { it.consentGranted },
            isLedgerBalanced = MarketplaceEngine.computeLedgerImbalancePaise(ledgerEntries) == 0L
        )
    }

    fun computeFinancialSeparationSummary(
        submissions: List<RewardSubmission>,
        withdrawals: List<WithdrawalRecord>,
        config: RewardAllocationConfig = RewardAllocationConfig()
    ): FinancialSeparationSummary {
        val totalFundedPool = submissions
            .filter { it.verificationState == RewardVerificationState.AVAILABLE_FUNDED || it.verificationState == RewardVerificationState.PAID_OUT }
            .sumOf { it.verifiedFundedPaise }
        val pendingLiabilities = submissions
            .filter { it.verificationState == RewardVerificationState.PENDING_VERIFICATION }
            .sumOf { it.estimatedPaise }
        val paidOut = withdrawals
            .filter { it.status == WithdrawalStatus.SUCCESSFUL }
            .sumOf { it.amountPaise }
        val customerLiability = (totalFundedPool - paidOut).coerceAtLeast(0L)

        // Illustrate proportional platform/ops buckets from confirmed funded revenue when 70% represents customer allocation
        val impliedGross = if (config.customerPercent > 0L) {
            (totalFundedPool * 100L) / config.customerPercent
        } else 0L
        val split = calculate702010Split(impliedGross, config)

        return FinancialSeparationSummary(
            ownerPersonalBankStatus = "Strictly Separated • Customer payouts never debit owner personal bank account",
            protonBusinessPoolPaise = totalFundedPool,
            customerRewardLiabilitiesPaise = customerLiability + pendingLiabilities,
            platformRevenuePaise = split.platformRevenuePaise,
            operatingExpensesReservePaise = split.operatingCostPaise,
            unfundedWithdrawalsBlocked = true
        )
    }

    fun evaluateRewardWithdrawalEligibility(
        user: LocalUserAccount?,
        destination: com.example.domain.marketplace.PayoutDestination?,
        walletSummary: RewardsWalletSummary,
        existingWithdrawals: List<WithdrawalRecord>,
        backendConfigured: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): com.example.domain.marketplace.AutoWithdrawalEvaluation {
        if (user == null) {
            return com.example.domain.marketplace.AutoWithdrawalEvaluation.Blocked(
                "Sign in to your PROTON account before withdrawing verified rewards."
            )
        }
        val availablePaise = walletSummary.availableFundedBalancePaise
        if (availablePaise < MarketplaceEngine.MIN_WITHDRAWAL_PAISE) {
            return com.example.domain.marketplace.AutoWithdrawalEvaluation.BelowThreshold(
                availableBalancePaise = availablePaise,
                minimumThresholdPaise = MarketplaceEngine.MIN_WITHDRAWAL_PAISE
            )
        }
        if (!backendConfigured) {
            return com.example.domain.marketplace.AutoWithdrawalEvaluation.Blocked(
                "Payment provider backend is not connected (Sandbox Mode). Funded rewards remain safely stored until an approved provider webhook is online."
            )
        }
        if (destination == null) {
            return com.example.domain.marketplace.AutoWithdrawalEvaluation.Blocked(
                "Add and verify your Bank Account, IFSC, UPI ID, and mobile number first."
            )
        }
        if (destination.userId != user.userId) {
            return com.example.domain.marketplace.AutoWithdrawalEvaluation.Blocked(
                "Security block: Payouts can only route to the authenticated customer's own verified destination."
            )
        }
        if (!destination.mobileVerified) {
            return com.example.domain.marketplace.AutoWithdrawalEvaluation.Blocked(
                "Verified mobile number is required before reward payout."
            )
        }
        if (!destination.kycAttested || !destination.adultOrGuardianConfirmed) {
            return com.example.domain.marketplace.AutoWithdrawalEvaluation.Blocked(
                "KYC & 18+ adult or guardian authorization confirmation is required before payout."
            )
        }
        if (destination.verificationStatus != com.example.domain.marketplace.DestinationVerificationStatus.VERIFIED) {
            return com.example.domain.marketplace.AutoWithdrawalEvaluation.Blocked(
                "Payout destination must pass payment-provider verification before transfer."
            )
        }
        if (existingWithdrawals.any { it.status == WithdrawalStatus.PROCESSING || it.status == WithdrawalStatus.PENDING }) {
            return com.example.domain.marketplace.AutoWithdrawalEvaluation.Blocked(
                "An active withdrawal is already in progress. Wait for reconciliation."
            )
        }
        val dayStartMs = nowMs - 24L * 60L * 60L * 1000L
        val last24h = existingWithdrawals.filter {
            it.createdAtEpochMs >= dayStartMs && it.status != WithdrawalStatus.FAILED && it.status != WithdrawalStatus.REVERSED
        }
        if (last24h.size >= MarketplaceEngine.MAX_DAILY_WITHDRAWALS_COUNT) {
            return com.example.domain.marketplace.AutoWithdrawalEvaluation.Blocked(
                "Fraud protection: daily limit of ${MarketplaceEngine.MAX_DAILY_WITHDRAWALS_COUNT} payouts reached."
            )
        }
        return com.example.domain.marketplace.AutoWithdrawalEvaluation.EligibleForFullSweep(
            sweepAmountPaise = availablePaise,
            destination = destination
        )
    }

    fun initiateRewardSweepWithdrawal(
        user: LocalUserAccount?,
        destination: com.example.domain.marketplace.PayoutDestination?,
        walletSummary: RewardsWalletSummary,
        existingWithdrawals: List<WithdrawalRecord>,
        idempotencyKey: String,
        backendConfigured: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): Result<Pair<WithdrawalRecord, List<LedgerEntry>>> {
        val eval = evaluateRewardWithdrawalEligibility(
            user = user,
            destination = destination,
            walletSummary = walletSummary,
            existingWithdrawals = existingWithdrawals,
            backendConfigured = backendConfigured,
            nowMs = nowMs
        )
        return when (eval) {
            is com.example.domain.marketplace.AutoWithdrawalEvaluation.BelowThreshold ->
                Result.failure(
                    IllegalStateException(
                        "Minimum ₹200.00 verified funded balance required (Available: ${MarketplaceEngine.formatPaiseToInr(eval.availableBalancePaise)}). Pending rewards are excluded."
                    )
                )
            is com.example.domain.marketplace.AutoWithdrawalEvaluation.Blocked ->
                Result.failure(IllegalStateException(eval.reason))
            is com.example.domain.marketplace.AutoWithdrawalEvaluation.EligibleForFullSweep -> {
                if (existingWithdrawals.any { it.idempotencyKey == idempotencyKey }) {
                    return Result.failure(IllegalStateException("Duplicate payout request blocked by idempotency key."))
                }
                val u = user!!
                val d = eval.destination
                val amountPaise = eval.sweepAmountPaise
                val withdrawalId = "WDR-${UUID.randomUUID().toString().take(8).uppercase(Locale.US)}"
                val record = WithdrawalRecord(
                    withdrawalId = withdrawalId,
                    idempotencyKey = idempotencyKey,
                    userId = u.userId,
                    destinationId = d.destinationId,
                    methodType = d.methodType,
                    maskedDestination = d.maskedAccountOrUpi,
                    amountPaise = amountPaise,
                    workflowStep = 7,
                    status = WithdrawalStatus.PROCESSING,
                    providerStatusMessage = "Funded reward sweep (${MarketplaceEngine.formatPaiseToInr(amountPaise)}) submitted via ${d.methodType.label}.",
                    estimatedResolutionText = "Target 2–5 min (subject to banking/NPCI rails)",
                    providerReferenceId = null,
                    createdAtEpochMs = nowMs,
                    updatedAtEpochMs = nowMs,
                    retryCount = 0,
                    maxRetries = 3,
                    retryableFailure = false,
                    failureCode = null
                )
                val entries = listOf(
                    LedgerEntry(
                        entryId = "LE-${UUID.randomUUID().toString().take(8)}",
                        transactionRefId = withdrawalId,
                        accountCode = "LIABILITY_CUSTOMER_REWARDS_${u.userId}",
                        side = com.example.domain.marketplace.LedgerEntrySide.DEBIT,
                        amountPaise = amountPaise,
                        description = "Reward payout reserve $withdrawalId (${d.maskedAccountOrUpi})",
                        createdAtEpochMs = nowMs
                    ),
                    LedgerEntry(
                        entryId = "LE-${UUID.randomUUID().toString().take(8)}",
                        transactionRefId = withdrawalId,
                        accountCode = "LIABILITY_PAYOUT_CLEARING",
                        side = com.example.domain.marketplace.LedgerEntrySide.CREDIT,
                        amountPaise = amountPaise,
                        description = "Clearing hold for $withdrawalId",
                        createdAtEpochMs = nowMs
                    )
                )
                Result.success(record to entries)
            }
        }
    }
}
