package com.example

import com.example.domain.assistant.FontVoiceCommand
import com.example.domain.assistant.FontVoiceCommandParser
import com.example.domain.marketplace.AutoWithdrawalEvaluation
import com.example.domain.marketplace.DestinationVerificationStatus
import com.example.domain.marketplace.PayoutDestination
import com.example.domain.marketplace.PayoutMethodType
import com.example.domain.marketplace.WithdrawalRecord
import com.example.domain.marketplace.WithdrawalStatus
import com.example.domain.model.LocalUserAccount
import com.example.domain.model.SupportedLanguage
import com.example.domain.performance.BatteryPerformanceMonitor
import com.example.domain.performance.PerformanceProfile
import com.example.domain.rewards.AiDataRewardsEngine
import com.example.domain.rewards.PersonalInfoFieldType
import com.example.domain.rewards.RewardAllocationConfig
import com.example.domain.rewards.RewardVerificationState
import com.example.ui.theme.KannadaFontFamily
import com.example.ui.theme.LanguageTypographyHelper
import com.example.ui.theme.OrbitronFontFamily
import com.example.ui.theme.ProtonFontPreset
import com.example.ui.theme.ProtonFontWeightMode
import com.example.ui.theme.SystemFallbackFontFamily
import com.example.ui.theme.buildDynamicProtonTypography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiDataRewardsAndFontTest {

    private fun sampleUser(userId: String = "usr_rewards_1") = LocalUserAccount(
        userId = userId,
        fullName = "Sammu Rao",
        email = "sammu@proton.in",
        phone = "+919980536289",
        passwordHash = "hash",
        passwordSalt = "salt",
        emailVerified = true,
        phoneVerified = true,
        verificationStatus = "VERIFIED",
        trialStartEpochMs = 1_000L,
        trialExpiryEpochMs = 10_000_000L,
        premiumActive = true,
        premiumExpiryEpochMs = 99_999_999_999L,
        createdAtEpochMs = 1_000L
    )

    private fun sampleVerifiedDest(userId: String = "usr_rewards_1") = PayoutDestination(
        destinationId = "DEST-RWD-1",
        userId = userId,
        methodType = PayoutMethodType.UPI,
        accountHolderName = "Sammu Rao",
        maskedAccountOrUpi = "sa***@oksbi",
        maskedUpiId = "sa***@oksbi",
        ifscCode = "SBIN0001234",
        maskedMobileNumber = "+91-XXXXXX6289",
        mobileVerified = true,
        encryptedPayload = "KS_GCM:token",
        kycAttested = true,
        adultOrGuardianConfirmed = true,
        verificationStatus = DestinationVerificationStatus.VERIFIED,
        verificationNote = "Verified",
        updatedAtEpochMs = 1_000L
    )

    @Test
    fun `70 20 10 allocation split preserves exact sum across even and odd paise`() {
        val split1000 = AiDataRewardsEngine.calculate702010Split(10_000L) // ₹100.00
        assertEquals(7_000L, split1000.customerSharePaise)
        assertEquals(2_000L, split1000.platformRevenuePaise)
        assertEquals(1_000L, split1000.operatingCostPaise)

        for (paise in listOf(0L, 1L, 7L, 99L, 333L, 12_345L)) {
            val split = AiDataRewardsEngine.calculate702010Split(paise, RewardAllocationConfig())
            assertEquals(paise, split.customerSharePaise + split.platformRevenuePaise + split.operatingCostPaise)
        }
    }

    @Test
    fun `survey submission stays pending, blocks under-18, prevents duplicates, and never funds wallet`() {
        val user = sampleUser()
        val campaign = AiDataRewardsEngine.SAMPLE_CAMPAIGNS.first()
        val answers = campaign.questions.associate { it.questionId to it.options.first() }

        // Under-18 / unconfirmed rejected
        assertTrue(
            AiDataRewardsEngine.createPendingSurveySubmission(
                user = user,
                campaign = campaign,
                answers = answers,
                adultConfirmed = false,
                existingSubmissions = emptyList()
            ).isFailure
        )

        // Valid submission always has verifiedFundedPaise == 0L and PENDING_VERIFICATION
        val firstSub = AiDataRewardsEngine.createPendingSurveySubmission(
            user = user,
            campaign = campaign,
            answers = answers,
            adultConfirmed = true,
            existingSubmissions = emptyList()
        ).getOrThrow()
        assertEquals(RewardVerificationState.PENDING_VERIFICATION, firstSub.verificationState)
        assertEquals(0L, firstSub.verifiedFundedPaise)
        assertTrue(firstSub.estimatedPaise > 0L)

        // Duplicate submission for same campaign blocked
        assertTrue(
            AiDataRewardsEngine.createPendingSurveySubmission(
                user = user,
                campaign = campaign,
                answers = answers,
                adultConfirmed = true,
                existingSubmissions = listOf(firstSub)
            ).isFailure
        )

        // Wallet strictly isolates pending from available funded balance and blocks ₹200 withdrawal
        val wallet = AiDataRewardsEngine.computeRewardsWalletSummary(
            submissions = listOf(firstSub),
            withdrawals = emptyList(),
            consents = emptyList(),
            ledgerEntries = emptyList()
        )
        assertEquals(firstSub.estimatedPaise, wallet.pendingRewardsPaise)
        assertEquals(0L, wallet.availableFundedBalancePaise)
        assertEquals(0L, wallet.successfullyPaidRewardsPaise)

        val eval = AiDataRewardsEngine.evaluateRewardWithdrawalEligibility(
            user = user,
            destination = sampleVerifiedDest(user.userId),
            walletSummary = wallet,
            existingWithdrawals = emptyList(),
            backendConfigured = true
        )
        assertTrue(eval is AutoWithdrawalEvaluation.BelowThreshold)
    }

    @Test
    fun `funded reward sweep unlocks only after verified funded balance reaches 200 INR`() {
        val user = sampleUser()
        val dest = sampleVerifiedDest(user.userId)
        val pendingSub = AiDataRewardsEngine.createPendingSurveySubmission(
            user = user,
            campaign = AiDataRewardsEngine.SAMPLE_CAMPAIGNS.first(),
            answers = AiDataRewardsEngine.SAMPLE_CAMPAIGNS.first().questions.associate { it.questionId to it.options.first() },
            adultConfirmed = true,
            existingSubmissions = emptyList()
        ).getOrThrow()
        val fundedSub = pendingSub.copy(
            submissionId = "SUB-FUNDED-1",
            campaignId = "CMP-FUNDED",
            verificationState = RewardVerificationState.AVAILABLE_FUNDED,
            verifiedFundedPaise = 25_000L // ₹250.00 verified funded
        )
        val paidWdr = WithdrawalRecord(
            withdrawalId = "WDR-OLD-1",
            idempotencyKey = "IDEM-OLD-1",
            userId = user.userId,
            destinationId = dest.destinationId,
            methodType = PayoutMethodType.UPI,
            maskedDestination = dest.maskedAccountOrUpi,
            amountPaise = 5_000L, // ₹50.00 already paid
            workflowStep = 10,
            status = WithdrawalStatus.SUCCESSFUL,
            providerStatusMessage = "Paid",
            estimatedResolutionText = "Done",
            providerReferenceId = "UTR-1",
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 2_000L
        )
        // Net available = ₹250 - ₹50 = ₹200.00 (20,000p) -> eligible!
        val wallet = AiDataRewardsEngine.computeRewardsWalletSummary(
            submissions = listOf(pendingSub, fundedSub),
            withdrawals = listOf(paidWdr),
            consents = emptyList(),
            ledgerEntries = emptyList()
        )
        assertEquals(pendingSub.estimatedPaise, wallet.pendingRewardsPaise)
        assertEquals(20_000L, wallet.availableFundedBalancePaise)
        assertEquals(5_000L, wallet.successfullyPaidRewardsPaise)

        val sweep = AiDataRewardsEngine.initiateRewardSweepWithdrawal(
            user = user,
            destination = dest,
            walletSummary = wallet,
            existingWithdrawals = listOf(paidWdr),
            idempotencyKey = "IDEM-SWEEP-NEW",
            backendConfigured = true
        ).getOrThrow().first
        assertEquals(20_000L, sweep.amountPaise)
        assertEquals(WithdrawalStatus.PROCESSING, sweep.status)
    }

    @Test
    fun `sensitive field blocker rejects passwords, PINs, OTPs, PAN, bank numbers, and call logs`() {
        val blockedInputs = listOf(
            "My password is secret123",
            "UPI PIN 4521",
            "OTP: 882910",
            "CVV 912",
            "ABCDE1234F",
            "123456789012",
            "Access my call log and private message inbox"
        )
        blockedInputs.forEach { bad ->
            val reason = AiDataRewardsEngine.detectSensitivePersonalData(bad)
            assertNotNull("Expected sensitive data block for '$bad'", reason)
            val report = AiDataRewardsEngine.evaluateAiDataQuality(
                fieldType = PersonalInfoFieldType.AGE_BRACKET,
                rawValue = bad,
                existingConsents = emptyList()
            )
            assertFalse(report.anonymizationPassed)
            assertNotNull(report.sensitiveBlockedReason)
        }

        val safeReport = AiDataRewardsEngine.evaluateAiDataQuality(
            fieldType = PersonalInfoFieldType.CITY_REGION,
            rawValue = "Uttara Kannada, Karnataka",
            existingConsents = emptyList()
        )
        assertNull(safeReport.sensitiveBlockedReason)
        assertTrue(safeReport.anonymizationPassed)
        assertTrue(safeReport.completenessScore >= 80)
        assertTrue(safeReport.relevanceScore >= 85)
    }

    @Test
    fun `official carrier directory never claims automatic mobile data cash conversion`() {
        assertEquals(4, AiDataRewardsEngine.OFFICIAL_CARRIER_DIRECTORY.size)
        AiDataRewardsEngine.OFFICIAL_CARRIER_DIRECTORY.forEach { carrier ->
            assertFalse(carrier.supportsAutomaticCashResale)
            assertTrue(carrier.officialInfoUrl.startsWith("https://"))
        }
    }

    @Test
    fun `dynamic font typography applies scale and preserves Kannada and Urdu RTL fallbacks`() {
        val orbitronScaled = buildDynamicProtonTypography(
            preset = ProtonFontPreset.ORBITRON,
            fontScale = 1.25f,
            weightMode = ProtonFontWeightMode.BOLD
        )
        assertEquals(OrbitronFontFamily, orbitronScaled.bodyLarge.fontFamily)
        assertEquals(20f, orbitronScaled.bodyLarge.fontSize.value, 0.05f)

        val clampedSmall = buildDynamicProtonTypography(
            preset = ProtonFontPreset.INTER,
            fontScale = 0.50f, // clamps to 0.85f
            weightMode = ProtonFontWeightMode.DEFAULT
        )
        assertEquals(16f * 0.85f, clampedSmall.bodyLarge.fontSize.value, 0.05f)

        // Kannada & Urdu RTL must NEVER receive Latin font families
        val kannadaFallback = LanguageTypographyHelper.applyScriptFallback(
            baseStyle = orbitronScaled.bodyLarge,
            text = "ಎಂಥಾ ಮಾರಾಯ್ರೆ",
            activeLanguage = SupportedLanguage.UTTARA_KANNADA
        )
        assertEquals(KannadaFontFamily, kannadaFallback.fontFamily)

        val urduFallback = LanguageTypographyHelper.applyScriptFallback(
            baseStyle = orbitronScaled.bodyLarge,
            text = "سلام دنیا",
            activeLanguage = SupportedLanguage.URDU
        )
        assertEquals(SystemFallbackFontFamily, urduFallback.fontFamily)
        assertTrue(LanguageTypographyHelper.isRtlScript("سلام دنیا", SupportedLanguage.URDU))
    }

    @Test
    fun `voice font command parser recognizes preset, resize, restore, and settings commands`() {
        assertEquals(FontVoiceCommand.OpenOrListFonts, FontVoiceCommandParser.parse("Hey Proton, change font"))
        assertEquals(FontVoiceCommand.SetPreset(ProtonFontPreset.ORBITRON), FontVoiceCommandParser.parse("Use Orbitron font"))
        assertEquals(FontVoiceCommand.SetPreset(ProtonFontPreset.INTER), FontVoiceCommandParser.parse("Switch to Inter"))
        assertEquals(FontVoiceCommand.AdjustTextScale(+0.08f), FontVoiceCommandParser.parse("Increase text size"))
        assertEquals(FontVoiceCommand.AdjustTextScale(-0.08f), FontVoiceCommandParser.parse("Make the text smaller"))
        assertEquals(FontVoiceCommand.RestoreDefaults, FontVoiceCommandParser.parse("Restore default font"))
        assertNull(FontVoiceCommandParser.parse("Explain Nifty 50 RSI indicator"))
    }

    @Test
    fun `battery performance monitor throttles low battery, OS power saver, and mid-range RAM properly`() {
        assertEquals(
            PerformanceProfile.BATTERY_SAVER,
            BatteryPerformanceMonitor.evaluateEffectiveProfile(
                selectedProfile = PerformanceProfile.AUTO,
                batteryPercent = 18,
                isCharging = false,
                isOsPowerSaveEnabled = false,
                isLowRamDevice = false,
                totalRamMb = 8192L,
                autoLowBatteryOptimize = true,
                reducedMotion = false
            )
        )
        assertEquals(
            PerformanceProfile.BALANCED,
            BatteryPerformanceMonitor.evaluateEffectiveProfile(
                selectedProfile = PerformanceProfile.AUTO,
                batteryPercent = 80,
                isCharging = false,
                isOsPowerSaveEnabled = false,
                isLowRamDevice = false,
                totalRamMb = 4096L,
                autoLowBatteryOptimize = true,
                reducedMotion = false
            )
        )
        assertEquals(
            PerformanceProfile.BATTERY_SAVER,
            BatteryPerformanceMonitor.evaluateEffectiveProfile(
                selectedProfile = PerformanceProfile.PERFORMANCE,
                batteryPercent = 95,
                isCharging = true,
                isOsPowerSaveEnabled = false,
                isLowRamDevice = false,
                totalRamMb = 8192L,
                autoLowBatteryOptimize = true,
                reducedMotion = true
            )
        )
    }
}
