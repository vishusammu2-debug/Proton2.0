package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.ProtonSettingsState
import com.example.domain.performance.DeviceBatterySnapshot
import com.example.domain.performance.PerformanceProfile
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.IceBlue
import com.example.ui.theme.IceBlueBright
import com.example.ui.theme.LocalProtonMonoTypography
import com.example.ui.theme.LocalProtonNumericTypography
import com.example.ui.theme.SilverBorder
import com.example.ui.theme.SubtleViolet
import com.example.ui.theme.TerminalGreen

@Composable
fun BatteryPerformanceScreen(
    settings: ProtonSettingsState,
    snapshot: DeviceBatterySnapshot,
    onSelectProfile: (PerformanceProfile) -> Unit,
    onToggleBubbleAnimations: (Boolean) -> Unit,
    onToggleReducedMotion: (Boolean) -> Unit,
    onToggleAutoLowBattery: (Boolean) -> Unit,
    onToggleWakeWordListening: (Boolean) -> Unit,
    onToggleLowRam: (Boolean) -> Unit,
    onRefreshSnapshot: () -> Unit,
    modifier: Modifier = Modifier
) {
    val numeric = LocalProtonNumericTypography.current
    val mono = LocalProtonMonoTypography.current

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
                Icon(Icons.Default.Speed, contentDescription = null, tint = IceBlue, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("Battery & Performance", style = MaterialTheme.typography.headlineMedium, color = IceBlue)
                    Text(
                        "Universal Android Optimization & Realme C53 Adaptive FPS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(
                onClick = onRefreshSnapshot,
                modifier = Modifier.testTag("battery_refresh_button")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh Device Telemetry", tint = IceBlue)
            }
        }

        // Live Device Telemetry Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(
                1.dp,
                if (snapshot.lowBatteryReductionActive) CautionAmber else TerminalGreen
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("battery_telemetry_card")
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (snapshot.isCharging) Icons.Default.BatteryChargingFull else Icons.Default.BatteryStd,
                            contentDescription = null,
                            tint = if (snapshot.isCharging || snapshot.batteryPercent > 25) TerminalGreen else CautionAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Live Device Snapshot", style = MaterialTheme.typography.titleMedium, color = IceBlueBright)
                    }
                    Text(
                        text = "${snapshot.batteryPercent}%${if (snapshot.isCharging) " • Charging" else ""}",
                        style = numeric.statValue,
                        color = if (snapshot.batteryPercent <= 20 && !snapshot.isCharging) CautionAmber else TerminalGreen
                    )
                }
                TelemetryRow("Effective Mode", snapshot.effectiveProfile.title, mono.technicalId)
                TelemetryRow("Target Sphere Frame Step", "${snapshot.frameDelayMs} ms (~${(1000L / snapshot.frameDelayMs.coerceAtLeast(1L))} FPS)", numeric.statValue)
                TelemetryRow("Device RAM Detected", "${snapshot.totalRamMb} MB (Low-RAM flag: ${snapshot.isLowRamDevice})", mono.technicalSmall)
                TelemetryRow("Android OS Battery Saver", if (snapshot.isOsPowerSaveEnabled) "ON" else "OFF", mono.technicalSmall)
                TelemetryRow("Secondary Orbit Rings", if (snapshot.enableSecondaryOrbits) "Enabled" else "Paused for Power", mono.technicalSmall)
                Text(
                    text = snapshot.statusExplanation,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (snapshot.lowBatteryReductionActive) CautionAmber else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Performance Profile Picker
        Text("Performance Profile", style = MaterialTheme.typography.titleMedium, color = IceBlue)
        PerformanceProfile.entries.forEach { profile ->
            val selected = settings.performanceProfile == profile
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (selected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface
                ),
                border = BorderStroke(1.dp, if (selected) IceBlue else SilverBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectProfile(profile) }
                    .testTag("perf_profile_${profile.id}")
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
                            text = profile.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (selected) IceBlue else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = profile.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (selected) {
                        Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = IceBlue)
                    }
                }
            }
        }

        // Granular Animation & Background Controls
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, SilverBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Animation, Motion & Wake Controls", style = MaterialTheme.typography.titleMedium, color = IceBlueBright)
                PerfSwitchRow(
                    label = "Neural Core & Floating Bubble Animations",
                    subtitle = "Disabling keeps the sphere crisp and static with minimal GPU usage.",
                    checked = settings.bubbleAnimationsEnabled,
                    onCheckedChange = onToggleBubbleAnimations,
                    tag = "perf_switch_bubble_anim"
                )
                PerfSwitchRow(
                    label = "Reduced-Motion Accessibility Mode",
                    subtitle = "Replaces multi-orbit spins with calm low-FPS breathing.",
                    checked = settings.reducedMotion,
                    onCheckedChange = onToggleReducedMotion,
                    tag = "perf_switch_reduced_motion"
                )
                PerfSwitchRow(
                    label = "Auto Battery-Saver at <= 20%",
                    subtitle = "Automatically throttles non-essential visuals when unplugged at low battery.",
                    checked = settings.autoLowBatteryOptimize,
                    onCheckedChange = onToggleAutoLowBattery,
                    tag = "perf_switch_auto_low_battery"
                )
                PerfSwitchRow(
                    label = "Low-RAM Entry-Device Mode (4 GB / Realme C53)",
                    subtitle = "Caps particle density and background refresh cadence.",
                    checked = settings.lowRamOptimized,
                    onCheckedChange = onToggleLowRam,
                    tag = "perf_switch_low_ram"
                )
                PerfSwitchRow(
                    label = "Hey Proton Wake Listening Preference",
                    subtitle = "Only activates Android SpeechRecognizer while Assistant/Bubble is listening; never records silently in background.",
                    checked = settings.wakeWordListeningEnabled,
                    onCheckedChange = onToggleWakeWordListening,
                    tag = "perf_switch_wake_word"
                )
            }
        }

        Surface(
            color = SubtleViolet.copy(alpha = 0.12f),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, SubtleViolet),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Background Power Architecture: Neural Core animations pause automatically whenever PROTON moves to the background (`ON_PAUSE`/`ON_STOP`), the floating overlay drops to low-FPS sleep pacing during screen-off/inactivity, and no infinite background wake locks are held.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

@Composable
private fun TelemetryRow(label: String, value: String, style: androidx.compose.ui.text.TextStyle) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = style, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun PerfSwitchRow(
    label: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}
