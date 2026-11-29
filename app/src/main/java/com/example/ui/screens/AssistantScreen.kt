package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.control.PhoneActionIntent
import com.example.data.local.ProtonSettingsState
import com.example.domain.model.ChatMessage
import com.example.domain.model.NeuralCoreState
import com.example.domain.model.SupportedLanguage
import com.example.language.LanguageDetectionResult
import com.example.ui.AiChatUiState
import com.example.ui.components.NeuralCoreSphere
import com.example.ui.components.ProtonOutlinedTextField
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.CyberBorder
import com.example.ui.theme.CyberSlate
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.LanguageTypographyHelper
import com.example.ui.theme.LocalProtonMonoTypography
import com.example.ui.theme.ManropeFontFamily
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.OrbitronFontFamily
import com.example.ui.theme.TerminalGreen
import com.example.ui.theme.VoidObsidian
import com.example.ui.theme.rememberScriptTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Composable
fun AssistantScreen(
    coreState: NeuralCoreState,
    aiChatState: AiChatUiState,
    isNetworkAvailable: Boolean,
    messages: List<ChatMessage>,
    settings: ProtonSettingsState,
    lastDetection: LanguageDetectionResult?,
    partialTranscript: String,
    voiceStatus: String,
    pendingAction: PhoneActionIntent?,
    actionStatus: String?,
    knownApps: List<Pair<PhoneActionIntent, Boolean>>,
    aiBanner: String,
    onSendMessage: (String) -> Unit,
    onCancelGeneration: () -> Unit,
    onRetryGeneration: () -> Unit,
    onStartVoice: () -> Unit,
    onStopVoice: () -> Unit,
    onExecuteAction: (PhoneActionIntent) -> Unit,
    onDismissAction: () -> Unit,
    onToggleAutoDetect: (Boolean) -> Unit,
    onSelectLanguage: (SupportedLanguage) -> Unit,
    onSaveMessageOffline: (Long, Boolean) -> Unit,
    onClearConversation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val inputState = rememberTextFieldState()
    val chatKeyboardOpts = remember {
        KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Send
        )
    }
    var showLanguageMenu by remember { mutableStateOf(false) }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onStartVoice()
    }

    if (pendingAction != null) {
        AlertDialog(
            onDismissRequest = onDismissAction,
            title = { Text("Confirm Phone Control Action") },
            text = {
                Text("Execute local Android action: ${pendingAction.displayTitle}? PROTON will use PackageManager and Android Intents and report the real result.")
            },
            confirmButton = {
                Button(
                    onClick = { onExecuteAction(pendingAction) },
                    modifier = Modifier.testTag("confirm_phone_action_button")
                ) {
                    Text("Launch")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissAction) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        // Top Header + Neural Core Mini + Language Detection Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NeuralCoreSphere(
                    state = coreState,
                    size = 48.dp,
                    lowRamMode = settings.lowRamOptimized,
                    animationsEnabled = settings.bubbleAnimationsEnabled,
                    reducedMotion = settings.reducedMotion,
                    performanceProfile = settings.performanceProfile,
                    onClick = {
                        if (coreState == NeuralCoreState.LISTENING) onStopVoice() else onStartVoice()
                    }
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "PROTON AI Assistant",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = OrbitronFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 18.sp,
                            letterSpacing = 0.4.sp
                        ),
                        color = ElectricCyan
                    )
                    Text(
                        text = if (lastDetection != null) {
                            "Detected: ${lastDetection.primaryLanguage.displayName}" +
                                if (lastDetection.isMixed) " + EN" else ""
                        } else {
                            "Auto-Detect: 17 Indian Languages"
                        },
                        style = LocalProtonMonoTypography.current.technicalSmall,
                        color = ElectricBlue
                    )
                }
            }
            IconButton(
                onClick = onClearConversation,
                modifier = Modifier.testTag("clear_chat_button")
            ) {
                Icon(Icons.Default.DeleteSweep, contentDescription = "Clear Conversation", tint = CautionAmber)
            }
        }

        Spacer(Modifier.height(6.dp))

        // Honest Firebase / Offline Connectivity Notice
        Surface(
            color = CyberSlate,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, if (isNetworkAvailable) CautionAmber else AlertCrimson),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = if (!isNetworkAvailable) {
                    "Network offline — local language detection & phone control available; cloud Gemini requires internet."
                } else {
                    aiBanner
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (isNetworkAvailable) CautionAmber else AlertCrimson,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        Spacer(Modifier.height(8.dp))

        // Auto-Detect Toggle + Manual Language Switcher (17 Indian Languages)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Auto-Detect", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.width(6.dp))
                Switch(
                    checked = settings.autoDetectLanguage,
                    onCheckedChange = onToggleAutoDetect,
                    modifier = Modifier.testTag("auto_detect_switch")
                )
            }
            BoxIconLanguageDropdown(
                selected = settings.manualLanguage,
                expanded = showLanguageMenu,
                onExpand = { showLanguageMenu = true },
                onDismiss = { showLanguageMenu = false },
                onSelect = {
                    onSelectLanguage(it)
                    showLanguageMenu = false
                }
            )
        }

        // Quick Phone Control Chips (pre-queried asynchronously on Dispatchers.IO)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            knownApps.forEach { (action, installed) ->
                AssistChip(
                    onClick = { onExecuteAction(action) },
                    label = {
                        Text(
                            text = if (installed) action.targetAppName else "${action.targetAppName} (N/A)",
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.AutoMirrored.Filled.Launch,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = if (installed) TerminalGreen else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
            }
        }

        if (actionStatus != null) {
            Text(
                text = actionStatus,
                style = MaterialTheme.typography.labelSmall,
                color = if (actionStatus.startsWith("SUCCESS")) TerminalGreen else CautionAmber,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }

        // Explicit AI Generation / Error Status Strip (with Cancel & Retry)
        when (aiChatState) {
            is AiChatUiState.Generating -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LinearProgressIndicator(
                        color = ElectricCyan,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onCancelGeneration,
                        modifier = Modifier.testTag("cancel_ai_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Cancel")
                    }
                }
            }
            is AiChatUiState.Error -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, AlertCrimson),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = aiChatState.message,
                            style = MaterialTheme.typography.labelSmall,
                            color = AlertCrimson,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onRetryGeneration,
                            modifier = Modifier.testTag("retry_ai_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Retry")
                        }
                    }
                }
            }
            else -> Unit
        }

        if (partialTranscript.isNotBlank()) {
            Text(
                text = "Hearing: $partialTranscript",
                style = MaterialTheme.typography.bodyMedium,
                color = ElectricCyan,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        } else {
            Text(
                text = voiceStatus,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 2.dp)
            )
        }

        // Conversation List
        val listState = rememberLazyListState()
        LaunchedEffect(messages.size) {
            if (messages.isNotEmpty()) {
                listState.animateScrollToItem(messages.lastIndex)
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, CyberBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("Try PROTON 2.0 in any of 17 Indian languages:", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "• English: \"Open Chrome\" or \"Explain RSI\"\n" +
                                    "• ಕನ್ನಡ: \"ನಮಸ್ಕಾರ, ಹೇಗಿದ್ದೀರಾ?\"\n" +
                                    "• ಉತ್ತರ ಕನ್ನಡ: \"ಎಂಥಾ ಮಾರಾಯ್ರೆ, ಆತಾ ಹೇಗಿದ್ದಿ?\"\n" +
                                    "• हिन्दी: \"नमस्ते, कैलकुलेटर खोलो\"\n" +
                                    "• Kanglish / Hinglish: \"Nanna Chrome open madi\"",
                                style = rememberScriptTextStyle(
                                    baseStyle = MaterialTheme.typography.bodyMedium,
                                    text = "ಕನ್ನಡ",
                                    activeLanguage = SupportedLanguage.KANNADA
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            items(messages, key = { it.id }) { msg ->
                val isUser = msg.role == "user"
                val contentStyle = rememberScriptTextStyle(
                    baseStyle = MaterialTheme.typography.bodyLarge,
                    text = msg.content,
                    activeLanguage = msg.detectedLanguage
                )
                val nativeBadgeStyle = rememberScriptTextStyle(
                    baseStyle = MaterialTheme.typography.labelSmall,
                    text = msg.detectedLanguage.nativeName,
                    activeLanguage = msg.detectedLanguage
                )
                val msgLayoutDirection = remember(msg.content, msg.detectedLanguage) {
                    LanguageTypographyHelper.layoutDirectionFor(msg.content, msg.detectedLanguage)
                }
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isUser) {
                            CyberSlate
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    border = BorderStroke(1.dp, if (isUser) NeonViolet else CyberBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${if (isUser) "You" else "PROTON"} • ${msg.detectedLanguage.nativeName}",
                                style = nativeBadgeStyle,
                                color = if (isUser) ElectricCyan else ElectricBlue
                            )
                            IconButton(
                                onClick = { onSaveMessageOffline(msg.id, !msg.isSavedOffline) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.BookmarkAdd,
                                    contentDescription = "Save Offline",
                                    tint = if (msg.isSavedOffline) TerminalGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides msgLayoutDirection) {
                            Text(
                                text = msg.content,
                                style = contentStyle,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Composer Row + Voice Mic
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ProtonOutlinedTextField(
                state = inputState,
                placeholder = { Text("Ask in any of 17 languages...") },
                keyboardOptions = chatKeyboardOpts,
                onKeyboardAction = {
                    val query = inputState.text.toString()
                    if (query.isNotBlank() && aiChatState !is AiChatUiState.Generating) {
                        onSendMessage(query)
                        inputState.clearText()
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_input_field")
            )
            IconButton(
                onClick = {
                    if (coreState == NeuralCoreState.LISTENING) {
                        onStopVoice()
                    } else {
                        val hasMic = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasMic) onStartVoice() else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                modifier = Modifier
                    .size(48.dp)
                    .background(
                        if (coreState == NeuralCoreState.LISTENING) CautionAmber else CyberSlate,
                        RoundedCornerShape(12.dp)
                    )
                    .testTag("voice_mic_button")
            ) {
                Icon(
                    imageVector = if (coreState == NeuralCoreState.LISTENING) Icons.Default.Stop else Icons.Default.Mic,
                    contentDescription = "Voice Input",
                    tint = if (coreState == NeuralCoreState.LISTENING) VoidObsidian else ElectricCyan
                )
            }
            Button(
                onClick = {
                    val query = inputState.text.toString()
                    if (query.isNotBlank()) {
                        onSendMessage(query)
                        inputState.clearText()
                    }
                },
                enabled = aiChatState !is AiChatUiState.Generating,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = VoidObsidian),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("send_chat_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
            }
        }
    }
}

@Composable
private fun BoxIconLanguageDropdown(
    selected: SupportedLanguage,
    expanded: Boolean,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    onSelect: (SupportedLanguage) -> Unit
) {
    androidx.compose.foundation.layout.Box {
        OutlinedButton(
            onClick = onExpand,
            modifier = Modifier.testTag("language_selector_button")
        ) {
            Text(
                text = "${selected.displayName} (${selected.nativeName})",
                style = rememberScriptTextStyle(
                    baseStyle = MaterialTheme.typography.labelMedium,
                    text = selected.nativeName,
                    activeLanguage = selected
                )
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
            SupportedLanguage.entries.forEach { lang ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "${lang.displayName} • ${lang.nativeName}",
                            style = rememberScriptTextStyle(
                                baseStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = ManropeFontFamily),
                                text = lang.nativeName,
                                activeLanguage = lang
                            )
                        )
                    },
                    onClick = { onSelect(lang) }
                )
            }
        }
    }
}
