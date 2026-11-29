package com.example

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.example.domain.model.SupportedLanguage
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.KannadaFontFamily
import com.example.ui.theme.LanguageTypographyHelper
import com.example.ui.theme.ManropeFontFamily
import com.example.ui.theme.OrbitronFontFamily
import com.example.ui.theme.ProtonMonoTypography
import com.example.ui.theme.ProtonNumericTypography
import com.example.ui.theme.ProtonTypography
import com.example.ui.theme.RobotoFontFamily
import com.example.ui.theme.ScriptCategory
import com.example.ui.theme.SystemFallbackFontFamily
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MixedLuxuryTypographyTest {

    @Test
    fun mixedLuxuryHierarchy_assignsOrbitronManropeInterRobotoAndJetBrainsMono() {
        // A. Orbitron — Brand identity & main screen headings (500/600/700)
        assertEquals(OrbitronFontFamily, ProtonTypography.displayLarge.fontFamily)
        assertEquals(32.sp, ProtonTypography.displayLarge.fontSize)
        assertEquals(FontWeight.Bold, ProtonTypography.displayLarge.fontWeight)

        assertEquals(OrbitronFontFamily, ProtonTypography.headlineLarge.fontFamily)
        assertEquals(28.sp, ProtonTypography.headlineLarge.fontSize)
        assertEquals(OrbitronFontFamily, ProtonTypography.headlineMedium.fontFamily)
        assertEquals(25.sp, ProtonTypography.headlineMedium.fontSize)
        assertEquals(OrbitronFontFamily, ProtonTypography.displaySmall.fontFamily)
        assertEquals(24.sp, ProtonTypography.displaySmall.fontSize)

        // B. Manrope — Interface headings, cards, navigation & buttons
        assertEquals(ManropeFontFamily, ProtonTypography.headlineSmall.fontFamily)
        assertEquals(21.sp, ProtonTypography.headlineSmall.fontSize)
        assertEquals(ManropeFontFamily, ProtonTypography.titleLarge.fontFamily)
        assertEquals(20.sp, ProtonTypography.titleLarge.fontSize)
        assertEquals(ManropeFontFamily, ProtonTypography.titleMedium.fontFamily)
        assertEquals(17.sp, ProtonTypography.titleMedium.fontSize)
        assertEquals(ManropeFontFamily, ProtonTypography.labelLarge.fontFamily)
        assertEquals(15.sp, ProtonTypography.labelLarge.fontSize)
        assertEquals(FontWeight.SemiBold, ProtonTypography.labelLarge.fontWeight)
        assertEquals(ManropeFontFamily, ProtonTypography.labelMedium.fontFamily)
        assertEquals(12.sp, ProtonTypography.labelMedium.fontSize)

        // C. Inter — Reading experience, descriptions, inputs & forms
        assertEquals(InterFontFamily, ProtonTypography.bodyLarge.fontFamily)
        assertEquals(16.sp, ProtonTypography.bodyLarge.fontSize)
        assertEquals(FontWeight.Normal, ProtonTypography.bodyLarge.fontWeight)
        assertEquals(InterFontFamily, ProtonTypography.bodyMedium.fontFamily)
        assertEquals(InterFontFamily, ProtonTypography.bodySmall.fontFamily)
        assertEquals(InterFontFamily, ProtonTypography.labelSmall.fontFamily)

        // D. Roboto Medium — Numerical display, balances, dates/times & stats
        val numeric = ProtonNumericTypography()
        assertEquals(RobotoFontFamily, numeric.displayAmount.fontFamily)
        assertEquals(FontWeight.Medium, numeric.displayAmount.fontWeight)
        assertEquals("tnum", numeric.displayAmount.fontFeatureSettings)
        assertEquals(RobotoFontFamily, numeric.financialAmount.fontFamily)
        assertEquals(FontWeight.Medium, numeric.financialAmount.fontWeight)
        assertEquals(RobotoFontFamily, numeric.statValue.fontFamily)
        assertEquals(RobotoFontFamily, numeric.dateTime.fontFamily)

        // E. JetBrains Mono — Technical identifiers, references & diagnostics
        val mono = ProtonMonoTypography()
        assertEquals(JetBrainsMonoFontFamily, mono.technicalId.fontFamily)
        assertEquals(FontWeight.Medium, mono.technicalId.fontWeight)
        assertEquals("tnum", mono.technicalId.fontFeatureSettings)
        assertEquals(JetBrainsMonoFontFamily, mono.technicalSmall.fontFamily)
        assertEquals(FontWeight.Normal, mono.technicalSmall.fontWeight)
    }

    @Test
    fun allSeventeenLanguages_neverForceOrbitronOrManropeOntoUnsupportedScripts() {
        assertEquals(17, SupportedLanguage.entries.size)

        val expectedSamples = mapOf(
            SupportedLanguage.ENGLISH to ("Hello PROTON" to Pair(ScriptCategory.LATIN, InterFontFamily)),
            SupportedLanguage.HINDI to ("नमस्ते प्रोटॉन" to Pair(ScriptCategory.DEVANAGARI, SystemFallbackFontFamily)),
            SupportedLanguage.KANNADA to ("ನಮಸ್ಕಾರ ಪ್ರೋಟಾನ್" to Pair(ScriptCategory.KANNADA, KannadaFontFamily)),
            SupportedLanguage.UTTARA_KANNADA to ("ಎಂಥಾ ಮಾರಾಯ್ರೆ" to Pair(ScriptCategory.KANNADA, KannadaFontFamily)),
            SupportedLanguage.TELUGU to ("నమస్కారం" to Pair(ScriptCategory.TELUGU, SystemFallbackFontFamily)),
            SupportedLanguage.TAMIL to ("வணக்கம்" to Pair(ScriptCategory.TAMIL, SystemFallbackFontFamily)),
            SupportedLanguage.MALAYALAM to ("നമസ്കാരം" to Pair(ScriptCategory.MALAYALAM, SystemFallbackFontFamily)),
            SupportedLanguage.MARATHI to ("नमस्कार" to Pair(ScriptCategory.DEVANAGARI, SystemFallbackFontFamily)),
            SupportedLanguage.GUJARATI to ("નમસ્તે" to Pair(ScriptCategory.GUJARATI, SystemFallbackFontFamily)),
            SupportedLanguage.BENGALI to ("নমস্কার" to Pair(ScriptCategory.BENGALI_ASSAMESE, SystemFallbackFontFamily)),
            SupportedLanguage.PUNJABI to ("ਸਤ ਸ੍ਰੀ ਅਕਾਲ" to Pair(ScriptCategory.GURMUKHI, SystemFallbackFontFamily)),
            SupportedLanguage.ODIA to ("ନମସ୍କାର" to Pair(ScriptCategory.ODIA, SystemFallbackFontFamily)),
            SupportedLanguage.ASSAMESE to ("নমস্কাৰ" to Pair(ScriptCategory.BENGALI_ASSAMESE, SystemFallbackFontFamily)),
            SupportedLanguage.URDU to ("السلام علیکم" to Pair(ScriptCategory.URDU_RTL, SystemFallbackFontFamily)),
            SupportedLanguage.SANSKRIT to ("संस्कृतम्" to Pair(ScriptCategory.DEVANAGARI, SystemFallbackFontFamily)),
            SupportedLanguage.KONKANI to ("कोंकणी" to Pair(ScriptCategory.DEVANAGARI, SystemFallbackFontFamily)),
            SupportedLanguage.MANIPURI to ("ꯃꯩꯇꯩꯂꯣꯟ" to Pair(ScriptCategory.MANIPURI, SystemFallbackFontFamily))
        )

        SupportedLanguage.entries.forEach { lang ->
            val (sample, expected) = expectedSamples.getValue(lang)
            val detected = LanguageTypographyHelper.detectScriptCategory(sample, lang)
            assertEquals("Script mismatch for ${lang.name}", expected.first, detected)
            assertEquals(
                "FontFamily mismatch for ${lang.name}",
                expected.second,
                LanguageTypographyHelper.resolveFontFamily(sample, lang)
            )

            // Even if starting from Orbitron or Manrope base style, non-Latin scripts must switch cleanly
            val fromHeadline = LanguageTypographyHelper.applyScriptFallback(
                ProtonTypography.headlineMedium,
                sample,
                lang
            )
            if (lang != SupportedLanguage.ENGLISH) {
                assertTrue(fromHeadline.fontFamily != OrbitronFontFamily)
                assertTrue(fromHeadline.fontFamily != ManropeFontFamily)
                assertEquals(expected.second, fromHeadline.fontFamily)
            }

            val expectedDir = if (lang == SupportedLanguage.URDU) LayoutDirection.Rtl else LayoutDirection.Ltr
            assertEquals(
                "Direction mismatch for ${lang.name}",
                expectedDir,
                LanguageTypographyHelper.layoutDirectionFor(sample, lang)
            )
        }
    }
}
