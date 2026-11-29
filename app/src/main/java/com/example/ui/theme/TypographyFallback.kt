package com.example.ui.theme

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.SupportedLanguage

@OptIn(ExperimentalTextApi::class)
private fun buildVariableFont(resId: Int, weight: FontWeight): Font {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Font(
            resId = resId,
            weight = weight,
            variationSettings = FontVariation.Settings(
                FontVariation.weight(weight.weight)
            )
        )
    } else {
        Font(resId = resId, weight = weight)
    }
}

/** A. ORBITRON — Main brand identity (500, 600, 700). */
val OrbitronFontFamily: FontFamily = FontFamily(
    buildVariableFont(R.font.orbitron, FontWeight.Medium),
    buildVariableFont(R.font.orbitron, FontWeight.SemiBold),
    buildVariableFont(R.font.orbitron, FontWeight.Bold)
)

/** B. MANROPE — Premium interface (400, 500, 600, 700). */
val ManropeFontFamily: FontFamily = FontFamily(
    buildVariableFont(R.font.manrope, FontWeight.Normal),
    buildVariableFont(R.font.manrope, FontWeight.Medium),
    buildVariableFont(R.font.manrope, FontWeight.SemiBold),
    buildVariableFont(R.font.manrope, FontWeight.Bold)
)

/** C. INTER — Comfortable reading experience (400, 500, 600, 700). */
val InterFontFamily: FontFamily = FontFamily(
    buildVariableFont(R.font.inter, FontWeight.Normal),
    buildVariableFont(R.font.inter, FontWeight.Medium),
    buildVariableFont(R.font.inter, FontWeight.SemiBold),
    buildVariableFont(R.font.inter, FontWeight.Bold)
)

/** D. ROBOTO — Numerical display & classic Android clarity (400, 500, 600, 700). */
val RobotoFontFamily: FontFamily = FontFamily(
    buildVariableFont(R.font.roboto, FontWeight.Normal),
    buildVariableFont(R.font.roboto, FontWeight.Medium),
    buildVariableFont(R.font.roboto, FontWeight.SemiBold),
    buildVariableFont(R.font.roboto, FontWeight.Bold)
)

/** E. JETBRAINS MONO — Technical identifiers, statuses & precision terminal (400, 500, 600, 700). */
val JetBrainsMonoFontFamily: FontFamily = FontFamily(
    buildVariableFont(R.font.jetbrains_mono, FontWeight.Normal),
    buildVariableFont(R.font.jetbrains_mono, FontWeight.Medium),
    buildVariableFont(R.font.jetbrains_mono, FontWeight.SemiBold),
    buildVariableFont(R.font.jetbrains_mono, FontWeight.Bold)
)

/** F. NOTO SANS KANNADA — Dedicated offline Kannada & Uttara Kannada dialect rendering. */
val KannadaFontFamily: FontFamily = FontFamily(
    buildVariableFont(R.font.noto_sans_kannada, FontWeight.Normal),
    buildVariableFont(R.font.noto_sans_kannada, FontWeight.Medium),
    buildVariableFont(R.font.noto_sans_kannada, FontWeight.SemiBold),
    buildVariableFont(R.font.noto_sans_kannada, FontWeight.Bold)
)

/** System fallback (Roboto + Android Noto Indic/Arabic stack) for other Indian & RTL scripts. */
val SystemFallbackFontFamily: FontFamily = FontFamily.SansSerif

enum class ProtonFontPreset(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val overrideFontFamily: FontFamily?
) {
    MIXED_LUXURY(
        id = "mixed_luxury",
        displayName = "Mixed Luxury (Default)",
        subtitle = "Orbitron headings • Manrope UI • Inter body • Roboto nums • Mono tech",
        overrideFontFamily = null
    ),
    ORBITRON(
        id = "orbitron",
        displayName = "Orbitron Futuristic",
        subtitle = "Geometric sci-fi precision for Latin headings & UI",
        overrideFontFamily = OrbitronFontFamily
    ),
    MANROPE(
        id = "manrope",
        displayName = "Manrope Luxury",
        subtitle = "Contemporary automotive luxury readability",
        overrideFontFamily = ManropeFontFamily
    ),
    INTER(
        id = "inter",
        displayName = "Inter Minimal",
        subtitle = "Ultra-clean distraction-free interface",
        overrideFontFamily = InterFontFamily
    ),
    ROBOTO(
        id = "roboto",
        displayName = "Roboto Classic",
        subtitle = "Balanced Android typography across all screens",
        overrideFontFamily = RobotoFontFamily
    ),
    JETBRAINS_MONO(
        id = "jetbrains_mono",
        displayName = "JetBrains Mono",
        subtitle = "Technical developer & telemetry console look",
        overrideFontFamily = JetBrainsMonoFontFamily
    );

    companion object {
        fun fromId(id: String?): ProtonFontPreset =
            entries.firstOrNull { it.id == id } ?: MIXED_LUXURY
    }
}

enum class ProtonFontWeightMode(
    val id: String,
    val displayName: String,
    val targetWeight: FontWeight?
) {
    DEFAULT("default", "Default Hierarchy", null),
    REGULAR("regular", "Regular (400)", FontWeight.Normal),
    MEDIUM("medium", "Medium (500)", FontWeight.Medium),
    SEMIBOLD("semibold", "SemiBold (600)", FontWeight.SemiBold),
    BOLD("bold", "Bold (700)", FontWeight.Bold);

    companion object {
        fun fromId(id: String?): ProtonFontWeightMode =
            entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

@Immutable
data class ProtonAppearanceConfig(
    val fontPreset: ProtonFontPreset = ProtonFontPreset.MIXED_LUXURY,
    val fontScale: Float = 1.0f,
    val weightMode: ProtonFontWeightMode = ProtonFontWeightMode.DEFAULT
)

enum class ScriptCategory {
    LATIN,
    KANNADA,
    DEVANAGARI,
    TELUGU,
    TAMIL,
    MALAYALAM,
    GUJARATI,
    BENGALI_ASSAMESE,
    GURMUKHI,
    ODIA,
    URDU_RTL,
    MANIPURI
}

object LanguageTypographyHelper {

    fun detectScriptCategory(
        text: String,
        activeLanguage: SupportedLanguage? = null
    ): ScriptCategory {
        for (ch in text) {
            when (ch.code) {
                in 0x0C80..0x0CFF -> return ScriptCategory.KANNADA
                in 0x0900..0x097F -> return ScriptCategory.DEVANAGARI
                in 0x0C00..0x0C7F -> return ScriptCategory.TELUGU
                in 0x0B80..0x0BFF -> return ScriptCategory.TAMIL
                in 0x0D00..0x0D7F -> return ScriptCategory.MALAYALAM
                in 0x0A80..0x0AFF -> return ScriptCategory.GUJARATI
                in 0x0980..0x09FF -> return ScriptCategory.BENGALI_ASSAMESE
                in 0x0A00..0x0A7F -> return ScriptCategory.GURMUKHI
                in 0x0B00..0x0B7F -> return ScriptCategory.ODIA
                in 0x0600..0x06FF -> return ScriptCategory.URDU_RTL
                in 0xABC0..0xABFF -> return ScriptCategory.MANIPURI
            }
        }
        return when (activeLanguage) {
            SupportedLanguage.KANNADA, SupportedLanguage.UTTARA_KANNADA -> ScriptCategory.KANNADA
            SupportedLanguage.HINDI, SupportedLanguage.MARATHI,
            SupportedLanguage.SANSKRIT, SupportedLanguage.KONKANI -> ScriptCategory.DEVANAGARI
            SupportedLanguage.TELUGU -> ScriptCategory.TELUGU
            SupportedLanguage.TAMIL -> ScriptCategory.TAMIL
            SupportedLanguage.MALAYALAM -> ScriptCategory.MALAYALAM
            SupportedLanguage.GUJARATI -> ScriptCategory.GUJARATI
            SupportedLanguage.BENGALI, SupportedLanguage.ASSAMESE -> ScriptCategory.BENGALI_ASSAMESE
            SupportedLanguage.PUNJABI -> ScriptCategory.GURMUKHI
            SupportedLanguage.ODIA -> ScriptCategory.ODIA
            SupportedLanguage.URDU -> ScriptCategory.URDU_RTL
            SupportedLanguage.MANIPURI -> ScriptCategory.MANIPURI
            else -> ScriptCategory.LATIN
        }
    }

    /**
     * Never forces Orbitron, Manrope, or JetBrains Mono onto unsupported Indic/RTL scripts.
     * Latin defaults to the caller's FontFamily (default InterFontFamily or selected Latin preset).
     */
    fun fontFamilyForScript(
        category: ScriptCategory,
        latinFontFamily: FontFamily = InterFontFamily
    ): FontFamily = when (category) {
        ScriptCategory.LATIN -> latinFontFamily
        ScriptCategory.KANNADA -> KannadaFontFamily
        ScriptCategory.DEVANAGARI,
        ScriptCategory.TELUGU,
        ScriptCategory.TAMIL,
        ScriptCategory.MALAYALAM,
        ScriptCategory.GUJARATI,
        ScriptCategory.BENGALI_ASSAMESE,
        ScriptCategory.GURMUKHI,
        ScriptCategory.ODIA,
        ScriptCategory.URDU_RTL,
        ScriptCategory.MANIPURI -> SystemFallbackFontFamily
    }

    fun resolveFontFamily(
        text: String,
        activeLanguage: SupportedLanguage? = null,
        latinFontFamily: FontFamily = InterFontFamily
    ): FontFamily = fontFamilyForScript(detectScriptCategory(text, activeLanguage), latinFontFamily)

    fun isRtlScript(
        text: String,
        activeLanguage: SupportedLanguage? = null
    ): Boolean = detectScriptCategory(text, activeLanguage) == ScriptCategory.URDU_RTL

    fun layoutDirectionFor(
        text: String,
        activeLanguage: SupportedLanguage? = null
    ): LayoutDirection = if (isRtlScript(text, activeLanguage)) {
        LayoutDirection.Rtl
    } else {
        LayoutDirection.Ltr
    }

    fun applyScriptFallback(
        baseStyle: TextStyle,
        text: String,
        activeLanguage: SupportedLanguage? = null
    ): TextStyle {
        val category = detectScriptCategory(text, activeLanguage)
        if (category == ScriptCategory.LATIN) return baseStyle
        val fallbackFamily = fontFamilyForScript(category)
        val adjustedLineHeight = if (baseStyle.fontSize != TextUnit.Unspecified) {
            (baseStyle.fontSize.value * 1.48f).sp
        } else {
            baseStyle.lineHeight
        }
        return baseStyle.copy(
            fontFamily = fallbackFamily,
            letterSpacing = 0.sp,
            lineHeight = adjustedLineHeight
        )
    }
}

@Composable
fun rememberScriptTextStyle(
    baseStyle: TextStyle,
    text: String,
    activeLanguage: SupportedLanguage? = null
): TextStyle {
    val category = remember(text, activeLanguage) {
        LanguageTypographyHelper.detectScriptCategory(text, activeLanguage)
    }
    return remember(baseStyle, category) {
        if (category == ScriptCategory.LATIN) {
            baseStyle
        } else {
            val fallbackFamily = LanguageTypographyHelper.fontFamilyForScript(category)
            val adjustedLineHeight = if (baseStyle.fontSize != TextUnit.Unspecified) {
                (baseStyle.fontSize.value * 1.48f).sp
            } else {
                baseStyle.lineHeight
            }
            baseStyle.copy(
                fontFamily = fallbackFamily,
                letterSpacing = 0.sp,
                lineHeight = adjustedLineHeight
            )
        }
    }
}

/** Roboto Medium (500) numerical styles for balances, amounts, dates/times, and stats. */
@Immutable
data class ProtonNumericTypography(
    val displayAmount: TextStyle = TextStyle(
        fontFamily = RobotoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.2).sp,
        fontFeatureSettings = "tnum"
    ),
    val financialAmount: TextStyle = TextStyle(
        fontFamily = RobotoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
        fontFeatureSettings = "tnum"
    ),
    val statValue: TextStyle = TextStyle(
        fontFamily = RobotoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
        fontFeatureSettings = "tnum"
    ),
    val dateTime: TextStyle = TextStyle(
        fontFamily = RobotoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp,
        fontFeatureSettings = "tnum"
    )
)

/** JetBrains Mono technical styles for IDs, statuses, references, diagnostics, and packages. */
@Immutable
data class ProtonMonoTypography(
    val displayValue: TextStyle = TextStyle(
        fontFamily = RobotoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.2).sp,
        fontFeatureSettings = "tnum"
    ),
    val metricValue: TextStyle = TextStyle(
        fontFamily = RobotoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
        fontFeatureSettings = "tnum"
    ),
    val technicalId: TextStyle = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.5.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
        fontFeatureSettings = "tnum"
    ),
    val technicalSmall: TextStyle = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.5.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp,
        fontFeatureSettings = "tnum"
    )
)

fun buildDynamicNumericTypography(
    fontScale: Float = 1.0f,
    weightMode: ProtonFontWeightMode = ProtonFontWeightMode.DEFAULT
): ProtonNumericTypography {
    val scale = fontScale.coerceIn(0.85f, 1.30f)
    val base = ProtonNumericTypography()
    fun adapt(style: TextStyle): TextStyle = style.copy(
        fontSize = (style.fontSize.value * scale).sp,
        lineHeight = (style.lineHeight.value * scale).sp,
        fontWeight = weightMode.targetWeight ?: style.fontWeight
    )
    return ProtonNumericTypography(
        displayAmount = adapt(base.displayAmount),
        financialAmount = adapt(base.financialAmount),
        statValue = adapt(base.statValue),
        dateTime = adapt(base.dateTime)
    )
}

fun buildDynamicMonoTypography(
    fontScale: Float = 1.0f,
    weightMode: ProtonFontWeightMode = ProtonFontWeightMode.DEFAULT
): ProtonMonoTypography {
    val scale = fontScale.coerceIn(0.85f, 1.30f)
    val base = ProtonMonoTypography()
    fun adapt(style: TextStyle): TextStyle = style.copy(
        fontSize = (style.fontSize.value * scale).sp,
        lineHeight = (style.lineHeight.value * scale).sp,
        fontWeight = weightMode.targetWeight ?: style.fontWeight
    )
    return ProtonMonoTypography(
        displayValue = adapt(base.displayValue),
        metricValue = adapt(base.metricValue),
        technicalId = adapt(base.technicalId),
        technicalSmall = adapt(base.technicalSmall)
    )
}

val LocalProtonNumericTypography = staticCompositionLocalOf { ProtonNumericTypography() }
val LocalProtonMonoTypography = staticCompositionLocalOf { ProtonMonoTypography() }
val LocalProtonAppearanceConfig = staticCompositionLocalOf { ProtonAppearanceConfig() }
