package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.control.InstalledAppSummary
import com.example.data.local.ProtonSettingsState
import com.example.domain.model.ChatMessage
import com.example.domain.model.SavedNote
import com.example.domain.model.SupportedLanguage
import com.example.overlay.OverlayUiState
import com.example.ui.components.ProtonOutlinedTextField
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.CyberBorder
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.LocalProtonMonoTypography
import com.example.ui.theme.ManropeFontFamily
import com.example.ui.theme.TerminalGreen
import com.example.ui.theme.VoidObsidian
import com.example.ui.theme.rememberScriptTextStyle

@Composable
fun SettingsScreen(
    settings: ProtonSettingsState,
    overlayUiState: OverlayUiState,
    savedMessages: List<ChatMessage>,
    savedNotes: List<SavedNote>,
    installedApps: List<InstalledAppSummary>,
    onToggleOverlay: () -> Unit,
    onStopOverlay: () -> Unit,
    onDismissOverlayDenied: () -> Unit,
    onToggleAutoDetect: (Boolean) -> Unit,
    onSelectLanguage: (SupportedLanguage) -> Unit,
    onToggleMaleVoice: (Boolean) -> Unit,
    onToggleVoiceOutput: (Boolean) -> Unit,
    onToggleLowData: (Boolean) -> Unit,
    onToggleLowRam: (Boolean) -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onDeleteNote: (Long) -> Unit,
    onNavigateFontSettings: () -> Unit = {},
    onNavigateBatterySettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val filterState = rememberTextFieldState()
    val filterKeyboardOpts = remember { KeyboardOptions(imeAction = ImeAction.Search) }
    val filteredLanguages by remember(filterState) {
        derivedStateOf {
            val q = filterState.text.toString().trim()
            if (q.isEmpty()) SupportedLanguage.entries
            else SupportedLanguage.entries.filter {
                it.displayName.contains(q, ignoreCase = true) ||
                    it.nativeName.contains(q, ignoreCase = true)
            }
        }
    }
    val filteredApps by remember(filterState, installedApps) {
        derivedStateOf {
            val q = filterState.text.toString().trim()
            if (q.isEmpty()) installedApps.take(10)
            else installedApps.filter {
                it.appName.contains(q, ignoreCase = true) ||
                    it.packageName.contains(q, ignoreCase = true)
            }.take(10)
        }
    }

    val mono = LocalProtonMonoTypography.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Settings & Offline Vault", style = MaterialTheme.typography.headlineMedium, color = ElectricCyan)

        ProtonOutlinedTextField(
            state = filterState,
            label = { Text("Search Languages or Installed Apps") },
            placeholder = { Text("e.g. Kannada, Hindi, Chrome...") },
            keyboardOptions = filterKeyboardOpts,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_filter_input")
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f)),
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onNavigateFontSettings)
                    .testTag("settings_open_font_button")
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.FontDownload, contentDescription = null, tint = ElectricCyan)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("Font & Size", style = MaterialTheme.typography.titleSmall)
                        Text(settings.fontPreset.displayName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, TerminalGreen.copy(alpha = 0.65f)),
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onNavigateBatterySettings)
                    .testTag("settings_open_battery_button")
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Speed, contentDescription = null, tint = TerminalGreen)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("Battery Mode", style = MaterialTheme.typography.titleSmall)
                        Text(settings.performanceProfile.title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }

        // Core Controls
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, CyberBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("System, Voice & Realme C53 Optimization", style = MaterialTheme.typography.titleSmall, color = ElectricBlue)
                SettingSwitchRow(
                    label = "Floating Neural Core Overlay",
                    checked = overlayUiState.isOverlayRunning,
                    onCheckedChange = { wantRunning ->
                        if (wantRunning) {
                            if (!overlayUiState.isOverlayRunning) onToggleOverlay()
                        } else {
                            onStopOverlay()
                        }
                    },
                    tag = "switch_overlay"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Settings.canDrawOverlays(): ${if (overlayUiState.hasOverlayPermission) "Granted" else "Not Granted"}",
                        style = mono.technicalSmall,
                        color = if (overlayUiState.hasOverlayPermission) TerminalGreen else CautionAmber,
                        modifier = Modifier.testTag("settings_overlay_permission_status")
                    )
                    if (overlayUiState.isOverlayRunning) {
                        OutlinedButton(
                            onClick = onStopOverlay,
                            border = BorderStroke(1.dp, TerminalGreen),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("stop_floating_bubble_button")
                        ) {
                            Icon(Icons.Default.StopCircle, contentDescription = null, tint = TerminalGreen)
                            Spacer(Modifier.width(6.dp))
                            Text("Stop Floating Bubble", color = TerminalGreen)
                        }
                    }
                }
                if (overlayUiState.showDeniedExplanation || (!overlayUiState.isOverlayRunning && !overlayUiState.statusMessage.isNullOrBlank())) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = BorderStroke(1.dp, CautionAmber),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_overlay_denied_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.WarningAmber, contentDescription = "Overlay Permission Required", tint = CautionAmber)
                                Spacer(Modifier.width(8.dp))
                                Text("Overlay Permission Required", style = MaterialTheme.typography.titleSmall, color = CautionAmber)
                            }
                            Text(
                                text = overlayUiState.statusMessage
                                    ?: "Enable 'Display over other apps' in Android Settings so PROTON 2.0 can show the floating sphere.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onToggleOverlay,
                                    colors = ButtonDefaults.buttonColors(containerColor = CautionAmber, contentColor = VoidObsidian),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("settings_retry_overlay_button")
                                ) {
                                    Text("Retry", style = MaterialTheme.typography.labelLarge)
                                }
                                TextButton(
                                    onClick = onDismissOverlayDenied,
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Dismiss")
                                }
                            }
                        }
                    }
                }
                SettingSwitchRow("Auto-Detect Language (17 Indian)", settings.autoDetectLanguage, onToggleAutoDetect, "switch_autodetect")
                SettingSwitchRow("Male Voice TTS Profile", settings.preferMaleVoice, onToggleMaleVoice, "switch_male_voice")
                SettingSwitchRow("Spoken Voice Answers", settings.voiceOutputEnabled, onToggleVoiceOutput, "switch_voice_out")
                SettingSwitchRow("Low-Data Mode (Reels & Feeds)", settings.lowDataMode, onToggleLowData, "switch_low_data")
                SettingSwitchRow("Low-RAM Animation Saver (Realme C53)", settings.lowRamOptimized, onToggleLowRam, "switch_low_ram")
                SettingSwitchRow("Cyber-Obsidian Dark Theme", settings.darkTheme, onToggleDarkTheme, "switch_dark_theme")
            }
        }

        // All 17 Languages Reference Grid
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, CyberBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("17 Supported Indian Languages", style = MaterialTheme.typography.titleSmall, color = ElectricCyan)
                Spacer(Modifier.height(6.dp))
                filteredLanguages.forEachIndexed { idx, lang ->
                    val langStyle = rememberScriptTextStyle(
                        baseStyle = MaterialTheme.typography.bodyMedium,
                        text = lang.nativeName,
                        activeLanguage = lang
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${idx + 1}. ${lang.displayName} (${lang.nativeName})",
                            style = langStyle,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { onSelectLanguage(lang) },
                            enabled = settings.manualLanguage != lang
                        ) {
                            Text(if (settings.manualLanguage == lang) "Active" else "Select", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // Offline Saved Notes & Saved Conversations
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, CyberBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Offline Saved Vault", style = MaterialTheme.typography.titleSmall, color = TerminalGreen)
                Text(
                    "Note: Live Gemini responses and NSE/BSE quotes require internet access; saved chats, notes, and user-imported videos remain accessible offline.",
                    style = MaterialTheme.typography.labelSmall,
                    color = CautionAmber
                )
                Text("Saved Chats: ${savedMessages.size} • Saved Notes: ${savedNotes.size}", style = MaterialTheme.typography.bodyMedium)
                savedNotes.forEach { note ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${note.category} • ${note.title}", style = MaterialTheme.typography.titleSmall)
                            Text(note.content, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onDeleteNote(note.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Note")
                        }
                    }
                }
            }
        }

        // Installed Apps Detected via PackageManager
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, CyberBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Detected Launchable Apps (${installedApps.size})", style = MaterialTheme.typography.titleSmall, color = ElectricBlue)
                Spacer(Modifier.height(4.dp))
                filteredApps.forEach { app ->
                    Text("• ${app.appName} (${app.packageName})", style = mono.technicalSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = ManropeFontFamily),
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}
