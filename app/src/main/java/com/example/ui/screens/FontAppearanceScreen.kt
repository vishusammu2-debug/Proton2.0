package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.ProtonSettingsState
import com.example.domain.model.SupportedLanguage
import com.example.ui.theme.IceBlue
import com.example.ui.theme.IceBlueBright
import com.example.ui.theme.LocalProtonMonoTypography
import com.example.ui.theme.LocalProtonNumericTypography
import com.example.ui.theme.MidnightBlack
import com.example.ui.theme.SilverBorder
import com.example.ui.theme.SubtleViolet
import com.example.ui.theme.TerminalGreen
import com.example.ui.theme.rememberScriptTextStyle
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun FontAppearanceScreen(
    settings: ProtonSettingsState,
    onSelectFontPreset: (com.example.ui.theme.ProtonFontPreset) -> Unit,
    onSetFontScale: (Float) -> Unit,
    onSelectWeightMode: (com.example.ui.theme.ProtonFontWeightMode) -> Unit,
    onRestoreDefaults: () -> Unit,
    onTryVoiceFontCommand: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val numeric = LocalProtonNumericTypography.current
    val mono = LocalProtonMonoTypography.current
    val scalePercent = (settings.fontScale * 100f).roundToInt()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.FontDownload, contentDescription = null, tint = IceBlue, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Font & Appearance",
                        style = MaterialTheme.typography.headlineMedium,
                        color = IceBlue
                    )
                    Text(
                        text = "Mixed Luxury Typography • Real-Time Live Preview",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Live Multi-Script Preview Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, IceBlue.copy(alpha = 0.7f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("font_live_preview_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("PROTON 2.0", style = MaterialTheme.typography.headlineLarge, color = IceBlue)
                    Text(
                        text = "₹1,240.50",
                        style = numeric.displayAmount,
                        color = TerminalGreen
                    )
                }
                Text(
                    text = "Luxury minimal interface crafted for instant clarity and speed.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "ಕನ್ನಡ (ಉತ್ತರ ಕನ್ನಡ): ಎಂಥಾ ಮಾರಾಯ್ರೆ, ಆರಾಮಿದ್ದೀರಾ?",
                    style = rememberScriptTextStyle(
                        baseStyle = MaterialTheme.typography.bodyMedium,
                        text = "ಕನ್ನಡ ಎಂಥಾ ಮಾರಾಯ್ರೆ",
                        activeLanguage = SupportedLanguage.UTTARA_KANNADA
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "हिन्दी: नमस्ते, PROTON AI आपकी सेवा में है।",
                    style = rememberScriptTextStyle(
                        baseStyle = MaterialTheme.typography.bodyMedium,
                        text = "नमस्ते",
                        activeLanguage = SupportedLanguage.HINDI
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "PRESET=${settings.fontPreset.id.uppercase(Locale.US)} • SCALE=${scalePercent}% • WEIGHT=${settings.fontWeightMode.displayName}",
                    style = mono.technicalSmall,
                    color = IceBlueBright
                )
                Text(
                    text = "Indic & Urdu RTL scripts automatically preserve native Noto/system readability.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Text Size Slider
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, SilverBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Global Text Scale", style = MaterialTheme.typography.titleMedium, color = IceBlueBright)
                    Text(
                        text = "${scalePercent}%",
                        style = numeric.statValue,
                        color = IceBlue,
                        modifier = Modifier.testTag("font_scale_value_text")
                    )
                }
                Slider(
                    value = settings.fontScale,
                    onValueChange = onSetFontScale,
                    valueRange = 0.85f..1.30f,
                    steps = 8,
                    colors = SliderDefaults.colors(
                        thumbColor = IceBlue,
                        activeTrackColor = IceBlue,
                        inactiveTrackColor = SilverBorder
                    ),
                    modifier = Modifier.testTag("font_scale_slider")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Compact (85%)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Default (100%)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Large (130%)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Font Weight Selector
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, SilverBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Typography Weight Emphasis", style = MaterialTheme.typography.titleMedium, color = IceBlueBright)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    com.example.ui.theme.ProtonFontWeightMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.fontWeightMode == mode,
                            onClick = { onSelectWeightMode(mode) },
                            label = { Text(mode.displayName) },
                            modifier = Modifier.testTag("font_weight_chip_${mode.id}")
                        )
                    }
                }
            }
        }

        // Curated Font Presets
        Text("Curated Latin Typography Presets", style = MaterialTheme.typography.titleMedium, color = IceBlue)
        com.example.ui.theme.ProtonFontPreset.entries.forEach { preset ->
            val selected = settings.fontPreset == preset
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (selected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface
                ),
                border = BorderStroke(1.dp, if (selected) IceBlue else SilverBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectFontPreset(preset) }
                    .testTag("font_preset_card_${preset.id}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = preset.displayName,
                            style = if (preset.overrideFontFamily != null) {
                                MaterialTheme.typography.titleMedium.copy(fontFamily = preset.overrideFontFamily)
                            } else {
                                MaterialTheme.typography.titleMedium
                            },
                            color = if (selected) IceBlue else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = preset.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (selected) {
                        Icon(Icons.Default.CheckCircle, contentDescription = "Active", tint = IceBlue)
                    }
                }
            }
        }

        // Voice Font Control Card
        Surface(
            color = SubtleViolet.copy(alpha = 0.14f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, SubtleViolet),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Mic, contentDescription = null, tint = SubtleViolet, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Voice Typography Commands", style = MaterialTheme.typography.titleSmall, color = IceBlueBright)
                }
                Text(
                    text = "Try saying or typing in AI Chat:\n• \"Hey Proton, change font\"\n• \"Use Orbitron font\" / \"Use Inter font\"\n• \"Increase text size\" / \"Make the text smaller\"\n• \"Restore default font\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onTryVoiceFontCommand,
                    border = BorderStroke(1.dp, IceBlue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("font_open_assistant_voice_button")
                ) {
                    Icon(Icons.Default.Mic, contentDescription = null, tint = IceBlue, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Try Voice Command in Assistant", color = IceBlue)
                }
            }
        }

        Button(
            onClick = onRestoreDefaults,
            colors = ButtonDefaults.buttonColors(containerColor = IceBlue, contentColor = MidnightBlack),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("font_restore_defaults_button")
        ) {
            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Restore Mixed Luxury Defaults", style = MaterialTheme.typography.labelLarge)
        }
    }
}
