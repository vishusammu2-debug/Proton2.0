package com.example.domain.rewards

import com.example.domain.marketplace.SimOperatorId

enum class RewardsCategoryTab(val title: String, val shortLabel: String) {
    SURVEYS_RESEARCH("Surveys & Research", "Surveys"),
    PERSONAL_INFO("Voluntary Info", "Personal Info"),
    UNUSED_DATA_INFO("Unused Data & Connectivity", "Connectivity"),
    WALLET_PAYOUTS("Wallet & Payouts", "Wallet")
}

enum class SurveyRewardTier(
    val label: String,
    val planningRangeText: String,
    val sampleMinPaise: Long,
    val sampleMaxPaise: Long
) {
    SHORT_SURVEY(
        label = "Short Survey",
        planningRangeText = "₹2–₹20 (Illustrative planning range, not guaranteed)",
        sampleMinPaise = 200L,
        sampleMaxPaise = 2000L
    ),
    DETAILED_RESEARCH(
        label = "Detailed Survey",
        planningRangeText = "₹10–₹100 (Illustrative planning range, not guaranteed)",
        sampleMinPaise = 1000L,
        sampleMaxPaise = 10000L
    ),
    PRODUCT_FEEDBACK(
        label = "Product Feedback",
        planningRangeText = "₹5–₹50 (Illustrative planning range, not guaranteed)",
        sampleMinPaise = 500L,
        sampleMaxPaise = 5000L
    ),
    SPECIALIZED_RESEARCH(
        label = "Specialized Research",
        planningRangeText = "Individually funded campaign rates (Verified partners only)",
        sampleMinPaise = 2500L,
        sampleMaxPaise = 25000L
    )
}

enum class RewardCampaignStatus(val label: String) {
    SANDBOX_SAMPLE("Sandbox Planning Campaign • No Live Payout"),
    PROVIDER_AWAITING_FUNDING("Awaiting Verified Provider Funding"),
    ACTIVE_FUNDED("Verified & Funded Campaign"),
    PAUSED("Paused")
}

data class SurveyQuestion(
    val questionId: String,
    val prompt: String,
    val options: List<String>
)

data class ResearchCampaign(
    val campaignId: String,
    val title: String,
    val providerName: String,
    val tier: SurveyRewardTier,
    val categoryLabel: String,
    val estimatedMinutes: Int,
    val minAgeRequired: Int = 18,
    val eligibilitySummary: String,
    val status: RewardCampaignStatus,
    val fundedBudgetPaise: Long,
    val questions: List<SurveyQuestion>
)

enum class RewardVerificationState(val label: String) {
    PENDING_VERIFICATION("Pending Provider Verification"),
    AVAILABLE_FUNDED("Verified & Funded"),
    PAID_OUT("Paid Out"),
    REJECTED("Rejected / Ineligible")
}

data class RewardSubmission(
    val submissionId: String,
    val idempotencyKey: String,
    val userId: String,
    val campaignId: String,
    val campaignTitle: String,
    val providerName: String,
    val tierLabel: String,
    val estimatedPaise: Long,
    val verifiedFundedPaise: Long,
    val verificationState: RewardVerificationState,
    val answersSummary: String,
    val qualityScore: Int,
    val statusNote: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

enum class PersonalInfoFieldType(
    val fieldLabel: String,
    val whyRequested: String,
    val whoCanAccess: String,
    val examplePlaceholder: String,
    val retentionDays: Int = 180
) {
    AGE_BRACKET(
        fieldLabel = "Age Group Bracket (e.g., 25–34)",
        whyRequested = "Ensures adult eligibility (18+) and demographic grouping for approved UX research.",
        whoCanAccess = "PROTON anonymization engine & aggregated campaign reports only.",
        examplePlaceholder = "25–34"
    ),
    CITY_REGION(
        fieldLabel = "City / State Region (Non-exact)",
        whyRequested = "Helps localize Indian language support and regional survey relevance.",
        whoCanAccess = "Aggregated regional statistics only (never street/GPS address).",
        examplePlaceholder = "Uttara Kannada, Karnataka"
    ),
    LANGUAGE_PREFERENCE(
        fieldLabel = "Preferred Languages",
        whyRequested = "Improves Indian multilingual AI & survey matching.",
        whoCanAccess = "PROTON language personalization & approved research quotas.",
        examplePlaceholder = "Kannada, Hindi, English"
    ),
    TECH_DEVICE_TIER(
        fieldLabel = "Device Category & App UX Feedback",
        whyRequested = "Helps researchers optimize apps for entry-level & mid-range Android devices.",
        whoCanAccess = "Aggregated device-performance research reports.",
        examplePlaceholder = "Mid-range Android 14/15 smartphone"
    ),
    OCCUPATION_SECTOR(
        fieldLabel = "Broad Industry / Study Field",
        whyRequested = "Matches voluntary product-feedback studies without identifying employers.",
        whoCanAccess = "Anonymized sector cohorts for contracted product teams.",
        examplePlaceholder = "Retail / Student / Engineering"
    )
}

data class AiDataQualityReport(
    val completenessScore: Int,
    val relevanceScore: Int,
    val anonymizationPassed: Boolean,
    val sensitiveBlockedReason: String?,
    val duplicateDetected: Boolean,
    val categoryLabel: String,
    val summary: String
)

data class ConsentRecord(
    val consentId: String,
    val userId: String,
    val fieldType: PersonalInfoFieldType,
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

data class RewardAllocationConfig(
    val customerPercent: Long = 70L,
    val platformRevenuePercent: Long = 20L,
    val operatingCostPercent: Long = 10L
)

data class RewardAllocationSplit(
    val grossRevenuePaise: Long,
    val customerSharePaise: Long,
    val platformRevenuePaise: Long,
    val operatingCostPaise: Long
)

data class RewardsWalletSummary(
    val pendingRewardsPaise: Long,
    val availableFundedBalancePaise: Long,
    val successfullyPaidRewardsPaise: Long,
    val totalVerifiedRewardsPaise: Long,
    val pendingWithdrawalsPaise: Long,
    val completedSurveysCount: Int,
    val activeConsentsCount: Int,
    val isLedgerBalanced: Boolean
)

data class FinancialSeparationSummary(
    val ownerPersonalBankStatus: String,
    val protonBusinessPoolPaise: Long,
    val customerRewardLiabilitiesPaise: Long,
    val platformRevenuePaise: Long,
    val operatingExpensesReservePaise: Long,
    val unfundedWithdrawalsBlocked: Boolean = true
)

data class CarrierOfficialInfo(
    val operatorId: SimOperatorId,
    val carrierName: String,
    val supportsAutomaticCashResale: Boolean = false,
    val supportsOfficialDataGifting: Boolean,
    val officialInfoUrl: String,
    val policyExplanation: String
)

data class ConnectivityCheckResult(
    val checkedAtEpochMs: Long,
    val transportLabel: String,
    val isMetered: Boolean,
    val carrierDetected: String,
    val complianceStatement: String
)
