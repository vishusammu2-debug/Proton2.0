package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val ProtonDarkColorScheme = darkColorScheme(
    primary = IceBlue,
    onPrimary = MidnightBlack,
    primaryContainer = NavyGlass,
    onPrimaryContainer = PremiumSilver,
    secondary = SubtleViolet,
    onSecondary = TextPrimaryDark,
    secondaryContainer = Color(0xFF1F1C3D),
    onSecondaryContainer = TextPrimaryDark,
    tertiary = IceBlueBright,
    onTertiary = MidnightBlack,
    background = MidnightBlack,
    onBackground = TextPrimaryDark,
    surface = DeepNavy,
    onSurface = TextPrimaryDark,
    surfaceVariant = NavyGlass,
    onSurfaceVariant = TextSecondaryDark,
    outline = SilverBorder,
    error = AlertCrimson,
    onError = MidnightBlack
)

private val ProtonLightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightSurface,
    primaryContainer = LightSurfaceVariant,
    onPrimaryContainer = TextPrimaryLight,
    secondary = LightSecondary,
    onSecondary = LightSurface,
    tertiary = LightTertiary,
    onTertiary = LightSurface,
    background = LightVoid,
    onBackground = TextPrimaryLight,
    surface = LightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = TextSecondaryLight,
    outline = Color(0xFFC5D0DC),
    error = AlertCrimson,
    onError = LightSurface
)

private val ProtonShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun ProtonTheme(
    darkTheme: Boolean = true,
    fontPreset: ProtonFontPreset = ProtonFontPreset.MIXED_LUXURY,
    fontScale: Float = 1.0f,
    fontWeightMode: ProtonFontWeightMode = ProtonFontWeightMode.DEFAULT,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) ProtonDarkColorScheme else ProtonLightColorScheme
    val dynamicTypography = remember(fontPreset, fontScale, fontWeightMode) {
        buildDynamicProtonTypography(fontPreset, fontScale, fontWeightMode)
    }
    val numericTypography = remember(fontScale, fontWeightMode) {
        buildDynamicNumericTypography(fontScale, fontWeightMode)
    }
    val monoTypography = remember(fontScale, fontWeightMode) {
        buildDynamicMonoTypography(fontScale, fontWeightMode)
    }
    val appearanceConfig = remember(fontPreset, fontScale, fontWeightMode) {
        ProtonAppearanceConfig(
            fontPreset = fontPreset,
            fontScale = fontScale.coerceIn(0.85f, 1.30f),
            weightMode = fontWeightMode
        )
    }

    CompositionLocalProvider(
        LocalProtonNumericTypography provides numericTypography,
        LocalProtonMonoTypography provides monoTypography,
        LocalProtonAppearanceConfig provides appearanceConfig
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = dynamicTypography,
            shapes = ProtonShapes,
            content = content
        )
    }
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    ProtonTheme(darkTheme = darkTheme, content = content)
}
