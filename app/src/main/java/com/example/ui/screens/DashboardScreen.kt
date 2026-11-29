package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BubbleChart
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.local.ProtonSettingsState
import com.example.domain.model.LocalUserAccount
import com.example.domain.model.NeuralCoreState
import com.example.overlay.OverlayUiState
import com.example.ui.DashboardUiState
import com.example.ui.components.NeuralCoreSphere
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.IceBlue
import com.example.ui.theme.IceBlueBright
import com.example.ui.theme.LocalProtonMonoTypography
import com.example.ui.theme.LuxuryGold
import com.example.ui.theme.LuxuryGoldDeep
import com.example.ui.theme.MidnightBlack
import com.example.ui.theme.NavyGlass
import com.example.ui.theme.OrbitronFontFamily
import com.example.ui.theme.PremiumSilver
import com.example.ui.theme.SilverBorder
import com.example.ui.theme.SubtleViolet
import com.example.ui.theme.TerminalGreen
import java.util.concurrent.TimeUnit

object ProtonRoutes {
    const val DASHBOARD = "dashboard"
    const val ASSISTANT = "assistant"
    const val TRADING = "trading"
    const val REELS = "reels"
    const val MEMBERSHIP = "membership"
    const val DATA_REWARDS = "data_rewards"
    const val FONT_SETTINGS = "font_settings"
    const val BATTERY_SETTINGS = "battery_settings"
    const val ADMIN_DASHBOARD = "admin_dashboard"
    const val PROFILE = "profile"
    const val SETTINGS = "settings"
}

@Composable
fun DashboardScreen(
    dashboardUiState: DashboardUiState,
    coreState: NeuralCoreState,
    settings: ProtonSettingsState,
    activeUser: LocalUserAccount?,
    overlayUiState: OverlayUiState,
    aiBanner: String,
    voiceStatus: String,
    isAdminVerified: Boolean = false,
    onRetryInit: () -> Unit,
    onNavigate: (String) -> Unit,
    onQuickVoiceTap: () -> Unit,
    onToggleSleepMode: () -> Unit,
    onToggleOverlay: () -> Unit,
    onStopOverlay: () -> Unit,
    onDismissOverlayDenied: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onQuickVoiceTap()
    }

    val trialBadgeLabel = remember(activeUser) {
        if (activeUser == null) {
            "Guest Mode"
        } else if (activeUser.premiumActive) {
            "Premium"
        } else {
            val remDays = TimeUnit.MILLISECONDS.toDays(
                (activeUser.trialExpiryEpochMs - System.currentTimeMillis()).coerceAtLeast(0L)
            )
            if (remDays > 0) "Trial ${remDays}d" else "Trial Expired"
        }
    }

    val greetingName = remember(activeUser) {
        activeUser?.fullName?.trim()?.substringBefore(' ')?.takeIf { it.isNotBlank() } ?: "Explorer"
    }

    val modulePairs = remember(settings.autoDetectLanguage, settings.manualLanguage, isAdminVerified, settings.fontPreset, settings.performanceProfile) {
        buildList {
            add(DashboardTile("AI Chat & Voice", "Ask Anything • 17 Languages", Icons.Default.AutoAwesome, IceBlue, ProtonRoutes.ASSISTANT, "tile_assistant"))
            add(DashboardTile("Trading Education", "NSE/BSE • Smart Insights", Icons.Default.CandlestickChart, TerminalGreen, ProtonRoutes.TRADING, "tile_trading"))
            add(DashboardTile("Reels Feed", "Vertical Video • Low-Data", Icons.Default.PlayCircle, SubtleViolet, ProtonRoutes.REELS, "tile_reels"))
            add(DashboardTile("AI Data Rewards", "Surveys • Voluntary Info", Icons.Default.CardGiftcard, IceBlueBright, ProtonRoutes.DATA_REWARDS, "tile_data_rewards"))
            add(DashboardTile("Font & Appearance", settings.fontPreset.displayName, Icons.Default.FontDownload, PremiumSilver, ProtonRoutes.FONT_SETTINGS, "tile_font_settings"))
            add(DashboardTile("Battery & Speed", settings.performanceProfile.title, Icons.Default.Speed, TerminalGreen, ProtonRoutes.BATTERY_SETTINGS, "tile_battery_settings"))
            add(DashboardTile("PROTON Premium", "₹5 / 6 Months • Manual", Icons.Default.WorkspacePremium, LuxuryGold, ProtonRoutes.MEMBERSHIP, "tile_premium"))
            add(
                DashboardTile(
                    "Language & Vault",
                    if (settings.autoDetectLanguage) "Auto-Detect (17 Langs)" else settings.manualLanguage.displayName,
                    Icons.Default.Language,
                    IceBlue,
                    ProtonRoutes.SETTINGS,
                    "tile_settings"
                )
            )
            add(DashboardTile("Account & Cloud", "Google Sync • Security", Icons.Default.AccountCircle, IceBlueBright, ProtonRoutes.PROFILE, "tile_profile"))
            if (isAdminVerified) {
                add(DashboardTile("Admin Console", "Rewards • Audit • Payouts", Icons.Default.AdminPanelSettings, SubtleViolet, ProtonRoutes.ADMIN_DASHBOARD, "tile_admin_dashboard"))
            }
        }.chunked(2)
    }

    val monoTypography = LocalProtonMonoTypography.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Luxury Header & Greeting
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Hello, $greetingName!",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        if (activeUser != null) {
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = "Verified Session",
                                tint = IceBlue,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = "Smarter • Faster • Always With You",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                AssistChip(
                    onClick = { onNavigate(ProtonRoutes.MEMBERSHIP) },
                    label = {
                        Text(trialBadgeLabel, style = MaterialTheme.typography.labelMedium, color = LuxuryGold)
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Default.WorkspacePremium,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = LuxuryGold
                        )
                    },
                    modifier = Modifier.testTag("dashboard_status_chip")
                )
            }
        }

        // Non-blocking startup / network / error status banner
        item(key = "state_banner") {
            when (dashboardUiState) {
                is DashboardUiState.InitialLoading -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, SilverBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("PROTON 2.0", style = MaterialTheme.typography.displaySmall, color = IceBlue)
                            Text("Initializing local workspace...", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            LinearProgressIndicator(color = IceBlue, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                is DashboardUiState.Error -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, AlertCrimson),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Initialization Error", style = MaterialTheme.typography.titleSmall, color = AlertCrimson)
                                Text(dashboardUiState.message, style = MaterialTheme.typography.bodySmall)
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(onClick = onRetryInit) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Retry")
                            }
                        }
                    }
                }
                is DashboardUiState.Ready -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!dashboardUiState.isNetworkAvailable) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, AlertCrimson),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dashboard_offline_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.WifiOff, contentDescription = "Offline", tint = AlertCrimson, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Network unavailable — offline vault, local voice, & saved content active.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SilverBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = aiBanner,
                                style = MaterialTheme.typography.labelSmall,
                                color = IceBlueBright,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        // Midnight Hero Stage: Neural Core Sphere + Interactive Voice Pill
        item(key = "neural_core_hero") {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, IceBlue.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.surface,
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                )
                            )
                        )
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    NeuralCoreSphere(
                        state = coreState,
                        size = 176.dp,
                        lowRamMode = settings.lowRamOptimized,
                        animationsEnabled = settings.bubbleAnimationsEnabled,
                        reducedMotion = settings.reducedMotion,
                        performanceProfile = settings.performanceProfile,
                        onClick = { onNavigate(ProtonRoutes.ASSISTANT) }
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = coreState.label,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = OrbitronFontFamily,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.5.sp
                            ),
                            color = when (coreState) {
                                NeuralCoreState.ERROR -> MaterialTheme.colorScheme.error
                                NeuralCoreState.SLEEP -> MaterialTheme.colorScheme.onSurfaceVariant
                                else -> IceBlue
                            }
                        )
                        AssistChip(
                            onClick = onToggleSleepMode,
                            label = {
                                Text(
                                    text = if (coreState == NeuralCoreState.SLEEP) "Wake" else "Sleep",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            modifier = Modifier.testTag("dashboard_sleep_toggle")
                        )
                    }
                    Text(
                        text = voiceStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Mockup-style "AI Assistant Online • Say 'Hey Proton'" + Float Bubble Controls
        item(key = "quick_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        val hasMic = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasMic) {
                            onQuickVoiceTap()
                            onNavigate(ProtonRoutes.ASSISTANT)
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IceBlue, contentColor = MidnightBlack),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1.15f)
                        .height(50.dp)
                        .testTag("dashboard_voice_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(TerminalGreen, CircleShape)
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Say \"Hey Proton\"", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }

                OutlinedButton(
                    onClick = if (overlayUiState.isOverlayRunning) onStopOverlay else onToggleOverlay,
                    border = BorderStroke(1.dp, if (overlayUiState.isOverlayRunning) TerminalGreen else SubtleViolet),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(0.85f)
                        .height(50.dp)
                        .testTag("dashboard_overlay_button")
                ) {
                    Icon(
                        imageVector = if (overlayUiState.isOverlayRunning) Icons.Default.StopCircle else Icons.Default.BubbleChart,
                        contentDescription = null,
                        tint = if (overlayUiState.isOverlayRunning) TerminalGreen else SubtleViolet,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (overlayUiState.isOverlayRunning) "Stop Bubble" else "Float Core",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (overlayUiState.isOverlayRunning) TerminalGreen else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }
        }

        // Actual Settings.canDrawOverlays() & Bubble Service status indicator
        item(key = "overlay_status") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Overlay: ${if (overlayUiState.hasOverlayPermission) "Granted" else "Not Granted"}",
                        style = monoTypography.technicalSmall,
                        color = if (overlayUiState.hasOverlayPermission) TerminalGreen else CautionAmber,
                        modifier = Modifier.testTag("dashboard_overlay_permission_status")
                    )
                    Text(
                        text = if (overlayUiState.isOverlayRunning) "Bubble: Active" else "Bubble: Stopped",
                        style = monoTypography.technicalSmall,
                        color = if (overlayUiState.isOverlayRunning) IceBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("dashboard_overlay_service_status")
                    )
                }

                if (overlayUiState.showDeniedExplanation || (!overlayUiState.isOverlayRunning && !overlayUiState.statusMessage.isNullOrBlank())) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = BorderStroke(1.dp, CautionAmber),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_overlay_denied_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.WarningAmber,
                                    contentDescription = "Overlay Permission Required",
                                    tint = CautionAmber,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Display Over Other Apps Required",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CautionAmber
                                )
                            }
                            Text(
                                text = overlayUiState.statusMessage
                                    ?: "PROTON 2.0 needs Android's 'Display over other apps' permission to float the Neural Core sphere over other apps. Tap Retry to open Android Settings, enable it for PROTON 2.0, then return.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onToggleOverlay,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CautionAmber,
                                        contentColor = MidnightBlack
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("dashboard_retry_overlay_button")
                                ) {
                                    Text("Retry", style = MaterialTheme.typography.labelLarge)
                                }
                                TextButton(
                                    onClick = onDismissOverlayDenied,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("dashboard_dismiss_overlay_button")
                                ) {
                                    Text("Dismiss")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Glassmorphic Command Center Grid
        items(
            items = modulePairs,
            key = { pair -> pair.first().tag }
        ) { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { tile ->
                    DashboardModuleCard(
                        tile = tile,
                        onClick = { onNavigate(tile.route) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        // Luxury Gold Upgrade Banner (inspired by dashboard mockup)
        item(key = "go_premium_banner") {
            Card(
                colors = CardDefaults.cardColors(containerColor = LuxuryGoldDeep.copy(alpha = 0.72f)),
                border = BorderStroke(1.dp, LuxuryGold.copy(alpha = 0.85f)),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigate(ProtonRoutes.MEMBERSHIP) }
                    .testTag("dashboard_go_premium_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .background(LuxuryGold.copy(alpha = 0.18f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = LuxuryGold)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Go Premium • ₹5 / 6 Months", style = MaterialTheme.typography.titleSmall, color = LuxuryGold)
                            Text(
                                "Manual renewal • Ad-free neural workflows & offline vault",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        color = LuxuryGold,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "Explore",
                            style = MaterialTheme.typography.labelMedium,
                            color = MidnightBlack,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Settings Footer Strip
        item(key = "settings_footer") {
            Card(
                colors = CardDefaults.cardColors(containerColor = NavyGlass),
                border = BorderStroke(1.dp, SilverBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigate(ProtonRoutes.SETTINGS) }
                    .testTag("dashboard_settings_strip")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Settings, contentDescription = "Settings", tint = IceBlueBright)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("System, Offline Cache & APK Guide", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Preset: ${settings.fontPreset.displayName} • Profile: ${settings.performanceProfile.title}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private data class DashboardTile(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val route: String,
    val tag: String
)

@Composable
private fun DashboardModuleCard(
    tile: DashboardTile,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, SilverBorder),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .height(114.dp)
            .clickable(onClick = onClick)
            .testTag(tile.tag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(tile.accent.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(tile.icon, contentDescription = tile.title, tint = tile.accent, modifier = Modifier.size(20.dp))
            }
            Column {
                Text(tile.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                Text(
                    tile.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        }
    }
}
