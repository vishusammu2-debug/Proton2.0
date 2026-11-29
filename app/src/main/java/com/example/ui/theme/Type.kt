package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * PROTON 2.0 — Final Mixed Luxury Material 3 Typography Scale:
 * - A. Orbitron (500/600/700): Brand title, splash/main headings, selected AI/core headings (24–34sp)
 * - B. Manrope (400/500/600/700): Section headings (19–22sp), card headings (16–18sp), nav & buttons (14–16sp)
 * - C. Inter (400/500): AI chat, descriptions, instructions, forms, inputs, long reading (12–16sp)
 * - D. Roboto (500): Financial amounts, balances, dates/times, stats via [LocalProtonNumericTypography]
 * - E. JetBrains Mono (400/500): Technical IDs, references, system statuses via [LocalProtonMonoTypography]
 * - F. Noto Sans Kannada + system Indic/RTL fallback via [LanguageTypographyHelper]
 */
val ProtonTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = OrbitronFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = 0.6.sp
    ),
    displayMedium = TextStyle(
        fontFamily = OrbitronFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        letterSpacing = 0.5.sp
    ),
    displaySmall = TextStyle(
        fontFamily = OrbitronFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = 0.4.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = OrbitronFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        letterSpacing = 0.5.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = OrbitronFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 25.sp,
        lineHeight = 33.sp,
        letterSpacing = 0.4.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp
    ),
    titleLarge = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 27.sp,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp
    ),
    titleSmall = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.5.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.1.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.5.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp
    ),
    bodySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.15.sp
    ),
    labelLarge = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp
    ),
    labelSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.15.sp
    )
)

fun buildDynamicProtonTypography(
    preset: ProtonFontPreset = ProtonFontPreset.MIXED_LUXURY,
    fontScale: Float = 1.0f,
    weightMode: ProtonFontWeightMode = ProtonFontWeightMode.DEFAULT
): Typography {
    if (preset == ProtonFontPreset.MIXED_LUXURY &&
        fontScale == 1.0f &&
        weightMode == ProtonFontWeightMode.DEFAULT
    ) {
        return ProtonTypography
    }
    val scale = fontScale.coerceIn(0.85f, 1.30f)
    val familyOverride: FontFamily? = preset.overrideFontFamily

    fun adapt(style: TextStyle, isBrandTitle: Boolean = false): TextStyle {
        val chosenFamily = familyOverride ?: style.fontFamily
        val adjustedWeight = when {
            weightMode.targetWeight != null -> {
                if (chosenFamily == OrbitronFontFamily && weightMode.targetWeight.weight < 500) {
                    FontWeight.Medium
                } else {
                    weightMode.targetWeight
                }
            }
            else -> style.fontWeight
        }
        val adjustedTracking = if (familyOverride == JetBrainsMonoFontFamily && !isBrandTitle) {
            0.sp
        } else {
            style.letterSpacing
        }
        return style.copy(
            fontFamily = chosenFamily,
            fontWeight = adjustedWeight,
            fontSize = (style.fontSize.value * scale).sp,
            lineHeight = (style.lineHeight.value * scale).sp,
            letterSpacing = adjustedTracking
        )
    }

    return Typography(
        displayLarge = adapt(ProtonTypography.displayLarge, isBrandTitle = true),
        displayMedium = adapt(ProtonTypography.displayMedium, isBrandTitle = true),
        displaySmall = adapt(ProtonTypography.displaySmall, isBrandTitle = true),
        headlineLarge = adapt(ProtonTypography.headlineLarge, isBrandTitle = true),
        headlineMedium = adapt(ProtonTypography.headlineMedium, isBrandTitle = true),
        headlineSmall = adapt(ProtonTypography.headlineSmall),
        titleLarge = adapt(ProtonTypography.titleLarge),
        titleMedium = adapt(ProtonTypography.titleMedium),
        titleSmall = adapt(ProtonTypography.titleSmall),
        bodyLarge = adapt(ProtonTypography.bodyLarge),
        bodyMedium = adapt(ProtonTypography.bodyMedium),
        bodySmall = adapt(ProtonTypography.bodySmall),
        labelLarge = adapt(ProtonTypography.labelLarge),
        labelMedium = adapt(ProtonTypography.labelMedium),
        labelSmall = adapt(ProtonTypography.labelSmall)
    )
}
