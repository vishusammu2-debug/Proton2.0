package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.overlay.ProtonOverlayService
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AiDataRewardsScreen
import com.example.ui.screens.AssistantScreen
import com.example.ui.screens.BatteryPerformanceScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FontAppearanceScreen
import com.example.ui.screens.MembershipScreen
import com.example.ui.screens.ProfileAccountScreen
import com.example.ui.screens.ProtonRoutes
import com.example.ui.screens.ReelsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TradingScreen
import com.example.ui.theme.IceBlue
import com.example.ui.theme.IceBlueBright
import com.example.ui.theme.ProtonTheme

private data class ProtonNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val tag: String
)

private val primaryNavItems = listOf(
    ProtonNavItem(ProtonRoutes.DASHBOARD, "Home", Icons.Default.Dashboard, "nav_dashboard"),
    ProtonNavItem(ProtonRoutes.ASSISTANT, "AI", Icons.Default.AutoAwesome, "nav_assistant"),
    ProtonNavItem(ProtonRoutes.TRADING, "Trade", Icons.Default.CandlestickChart, "nav_trading"),
    ProtonNavItem(ProtonRoutes.REELS, "Reels", Icons.Default.PlayCircle, "nav_reels"),
    ProtonNavItem(ProtonRoutes.MEMBERSHIP, "Premium", Icons.Default.WorkspacePremium, "nav_membership")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProtonApp(
    viewModel: ProtonViewModel,
    openAssistantOnLaunch: Boolean = false,
    startVoiceOnLaunch: Boolean = false,
    onAssistantLaunchHandled: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ProtonRoutes.DASHBOARD

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val voiceNavRoute by viewModel.voiceNavRoute.collectAsStateWithLifecycle()

    var askedNotificationPermission by rememberSaveable { mutableStateOf(false) }
    var showNotificationsDialog by rememberSaveable { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    val overlaySettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.onReturnedFromOverlaySettings(context)
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    ProtonOverlayService.setAppInForeground(true)
                    viewModel.refreshOverlayPermission(context)
                    viewModel.refreshBatterySnapshot()
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    ProtonOverlayService.setAppInForeground(false)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            ProtonOverlayService.setAppInForeground(false)
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val handleToggleOverlay: () -> Unit = remember(viewModel, context) {
        {
            val overlayState = viewModel.overlayUiState.value
            if (overlayState.hasOverlayPermission &&
                !overlayState.isOverlayRunning &&
                !askedNotificationPermission &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                askedNotificationPermission = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            viewModel.onOverlayToggleClicked(context) { settingsIntent ->
                overlaySettingsLauncher.launch(settingsIntent)
            }
        }
    }

    val launchVoicePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.startVoiceListening()
    }

    LaunchedEffect(openAssistantOnLaunch, startVoiceOnLaunch) {
        if (openAssistantOnLaunch || startVoiceOnLaunch) {
            navController.navigate(ProtonRoutes.ASSISTANT) {
                launchSingleTop = true
            }
            if (startVoiceOnLaunch) {
                val hasMic = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (hasMic) {
                    viewModel.startVoiceListening()
                } else {
                    launchVoicePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
            onAssistantLaunchHandled()
        }
    }

    val navigateTo: (String) -> Unit = remember(navController) {
        { route ->
            if (navController.currentBackStackEntry?.destination?.route != route) {
                navController.navigate(route) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
    }

    LaunchedEffect(voiceNavRoute) {
        val route = voiceNavRoute
        if (route != null) {
            navigateTo(route)
            viewModel.consumeVoiceNavRoute()
        }
    }

    val isInspectionMode = LocalInspectionMode.current
    if (!isInspectionMode && context is ComponentActivity) {
        SideEffect {
            val barStyle = if (settings.darkTheme) {
                SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            } else {
                SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
            }
            context.enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
        }
    }

    val isPrimaryRoute = remember(currentRoute) {
        primaryNavItems.any { it.route == currentRoute }
    }
    val topBarSubtitle = remember(currentRoute) {
        when (currentRoute) {
            ProtonRoutes.DASHBOARD -> "The Ultimate AI Assistant"
            ProtonRoutes.ASSISTANT -> "Neural Voice & 17 Languages"
            ProtonRoutes.TRADING -> "NSE / BSE Trading Education"
            ProtonRoutes.REELS -> "Authorized Reels Feed"
            ProtonRoutes.MEMBERSHIP -> "PROTON Premium & Trial"
            ProtonRoutes.DATA_REWARDS -> "AI Data Rewards & Wallet"
            ProtonRoutes.FONT_SETTINGS -> "Font & Appearance"
            ProtonRoutes.BATTERY_SETTINGS -> "Battery & Performance"
            ProtonRoutes.ADMIN_DASHBOARD -> "Admin Operations Console"
            ProtonRoutes.PROFILE -> "Account & Cloud Sync"
            ProtonRoutes.SETTINGS -> "Settings & Offline Vault"
            else -> "The Ultimate AI Assistant"
        }
    }

    ProtonTheme(
        darkTheme = settings.darkTheme,
        fontPreset = settings.fontPreset,
        fontScale = settings.fontScale,
        fontWeightMode = settings.fontWeightMode
    ) {
        if (showNotificationsDialog) {
            val isNetworkAvailable by viewModel.isNetworkAvailable.collectAsStateWithLifecycle()
            val batterySnap by viewModel.batterySnapshot.collectAsStateWithLifecycle()
            val rewardsState by viewModel.aiDataRewardsUiState.collectAsStateWithLifecycle()
            AlertDialog(
                onDismissRequest = { showNotificationsDialog = false },
                title = { Text("PROTON Status Center", style = MaterialTheme.typography.titleMedium, color = IceBlue) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("• Network: ${if (isNetworkAvailable) "Online" else "Offline Vault Active"}", style = MaterialTheme.typography.bodySmall)
                        Text("• Battery Mode: ${batterySnap.effectiveProfile.title} (${batterySnap.batteryPercent}%)", style = MaterialTheme.typography.bodySmall)
                        Text("• AI Data Rewards: ${rewardsState.submissions.size} submission(s), ${rewardsState.consents.count { it.consentGranted }} active consent(s)", style = MaterialTheme.typography.bodySmall)
                        Text("• Font Preset: ${settings.fontPreset.displayName} (${(settings.fontScale * 100).toInt()}%)", style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showNotificationsDialog = false }) { Text("Close") }
                }
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    TopAppBar(
                        navigationIcon = {
                            if (!isPrimaryRoute) {
                                IconButton(
                                    onClick = {
                                        if (!navController.popBackStack()) {
                                            navigateTo(ProtonRoutes.DASHBOARD)
                                        }
                                    },
                                    modifier = Modifier.testTag("topbar_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Navigate Back"
                                    )
                                }
                            }
                        },
                        title = {
                            Column {
                                Text(
                                    text = "PROTON 2.0",
                                    style = MaterialTheme.typography.displaySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = topBarSubtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { showNotificationsDialog = true },
                                modifier = Modifier.testTag("topbar_notifications_button")
                            ) {
                                Icon(Icons.Default.Notifications, contentDescription = "Status Notifications")
                            }
                            IconButton(
                                onClick = { navigateTo(ProtonRoutes.PROFILE) },
                                modifier = Modifier.testTag("topbar_profile_button")
                            ) {
                                Icon(Icons.Default.AccountCircle, contentDescription = "Account & OTP")
                            }
                            IconButton(
                                onClick = { navigateTo(ProtonRoutes.SETTINGS) },
                                modifier = Modifier.testTag("topbar_settings_button")
                            ) {
                                Icon(Icons.Default.Settings, contentDescription = "Settings & Offline")
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            primaryNavItems.forEach { item ->
                                NavigationBarItem(
                                    selected = currentRoute == item.route,
                                    onClick = { navigateTo(item.route) },
                                    icon = { Icon(item.icon, contentDescription = item.label) },
                                    label = { Text(item.label, style = MaterialTheme.typography.labelMedium) },
                                    modifier = Modifier.testTag(item.tag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                val railSafeModifier = if (useRail) {
                    Modifier.windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                    )
                } else {
                    Modifier
                }
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                        .then(railSafeModifier)
                ) {
                    if (useRail) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                            primaryNavItems.forEach { item ->
                                NavigationRailItem(
                                    selected = currentRoute == item.route,
                                    onClick = { navigateTo(item.route) },
                                    icon = { Icon(item.icon, contentDescription = item.label) },
                                    label = { Text(item.label, style = MaterialTheme.typography.labelMedium) },
                                    modifier = Modifier.testTag(item.tag)
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = ProtonRoutes.DASHBOARD,
                        enterTransition = { EnterTransition.None },
                        exitTransition = { ExitTransition.None },
                        popEnterTransition = { EnterTransition.None },
                        popExitTransition = { ExitTransition.None },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        composable(ProtonRoutes.DASHBOARD) {
                            val dashboardUiState by viewModel.dashboardUiState.collectAsStateWithLifecycle()
                            val coreState by viewModel.coreState.collectAsStateWithLifecycle()
                            val activeUser by viewModel.activeUser.collectAsStateWithLifecycle()
                            val overlayUiState by viewModel.overlayUiState.collectAsStateWithLifecycle()
                            val voiceStatus by viewModel.voiceStatus.collectAsStateWithLifecycle()
                            val isAdminVerified by viewModel.isAdminVerified.collectAsStateWithLifecycle()

                            DashboardScreen(
                                dashboardUiState = dashboardUiState,
                                coreState = coreState,
                                settings = settings,
                                activeUser = activeUser,
                                overlayUiState = overlayUiState,
                                aiBanner = viewModel.aiProviderBanner,
                                voiceStatus = voiceStatus,
                                isAdminVerified = isAdminVerified,
                                onRetryInit = { viewModel.initializeDashboard() },
                                onNavigate = navigateTo,
                                onQuickVoiceTap = { viewModel.startVoiceListening() },
                                onToggleSleepMode = { viewModel.toggleCoreSleepMode() },
                                onToggleOverlay = handleToggleOverlay,
                                onStopOverlay = { viewModel.stopOverlayBubble(context) },
                                onDismissOverlayDenied = { viewModel.dismissOverlayDeniedExplanation() }
                            )
                        }
                        composable(ProtonRoutes.ASSISTANT) {
                            val coreState by viewModel.coreState.collectAsStateWithLifecycle()
                            val aiChatState by viewModel.aiChatState.collectAsStateWithLifecycle()
                            val isNetworkAvailable by viewModel.isNetworkAvailable.collectAsStateWithLifecycle()
                            val messages by viewModel.messages.collectAsStateWithLifecycle()
                            val lastDetection by viewModel.lastDetection.collectAsStateWithLifecycle()
                            val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
                            val voiceStatus by viewModel.voiceStatus.collectAsStateWithLifecycle()
                            val pendingAction by viewModel.pendingPhoneAction.collectAsStateWithLifecycle()
                            val actionStatus by viewModel.actionStatus.collectAsStateWithLifecycle()
                            val knownApps by viewModel.knownApps.collectAsStateWithLifecycle()

                            AssistantScreen(
                                coreState = coreState,
                                aiChatState = aiChatState,
                                isNetworkAvailable = isNetworkAvailable,
                                messages = messages,
                                settings = settings,
                                lastDetection = lastDetection,
                                partialTranscript = partialTranscript,
                                voiceStatus = voiceStatus,
                                pendingAction = pendingAction,
                                actionStatus = actionStatus,
                                knownApps = knownApps,
                                aiBanner = viewModel.aiProviderBanner,
                                onSendMessage = { viewModel.sendChatMessage(it) },
                                onCancelGeneration = { viewModel.cancelAiGeneration() },
                                onRetryGeneration = { viewModel.retryLastAiMessage() },
                                onStartVoice = { viewModel.startVoiceListening() },
                                onStopVoice = { viewModel.stopVoiceListening() },
                                onExecuteAction = { viewModel.executePhoneAction(context, it) },
                                onDismissAction = { viewModel.dismissPendingPhoneAction() },
                                onToggleAutoDetect = { viewModel.setAutoDetect(it) },
                                onSelectLanguage = { viewModel.setManualLanguage(it) },
                                onSaveMessageOffline = { id, saved -> viewModel.saveMessageOffline(id, saved) },
                                onClearConversation = { viewModel.clearConversation() }
                            )
                        }
                        composable(ProtonRoutes.TRADING) {
                            val marketState by viewModel.marketState.collectAsStateWithLifecycle()
                            val selectedSymbol by viewModel.selectedSymbol.collectAsStateWithLifecycle()
                            val watchlist by viewModel.watchlist.collectAsStateWithLifecycle()
                            val paperPositions by viewModel.paperPositions.collectAsStateWithLifecycle()
                            val paperOrders by viewModel.paperOrders.collectAsStateWithLifecycle()
                            val tradeFeedback by viewModel.tradeFeedback.collectAsStateWithLifecycle()

                            TradingScreen(
                                marketState = marketState,
                                selectedSymbol = selectedSymbol,
                                watchlist = watchlist,
                                paperCash = settings.paperCashBalance,
                                paperPositions = paperPositions,
                                paperOrders = paperOrders,
                                tradeFeedback = tradeFeedback,
                                onEnsureLoaded = { viewModel.ensureInitialMarketLoaded() },
                                onSearchSymbol = { viewModel.loadMarketSymbol(it, forceRefresh = true) },
                                onAddWatchlist = { sym, name, ex -> viewModel.addToWatchlist(sym, name, ex) },
                                onPlacePaperOrder = { side, qty -> viewModel.placePaperOrder(side, qty) },
                                onResetPaper = { viewModel.resetPaperPortfolio() },
                                onSaveEduNote = { t, c, cat -> viewModel.saveEducationalNote(t, c, cat) }
                            )
                        }
                        composable(ProtonRoutes.REELS) {
                            val reels by viewModel.reels.collectAsStateWithLifecycle()

                            ReelsScreen(
                                reels = reels,
                                lowDataMode = settings.lowDataMode,
                                onToggleLowData = { viewModel.setLowDataMode(it) },
                                onImportVideo = { uri, title, desc -> viewModel.importUserVideo(uri, title, desc) },
                                onToggleOffline = { id, saved -> viewModel.toggleReelOffline(id, saved) }
                            )
                        }
                        composable(ProtonRoutes.MEMBERSHIP) {
                            val activeUser by viewModel.activeUser.collectAsStateWithLifecycle()
                            val upiOrders by viewModel.upiOrders.collectAsStateWithLifecycle()
                            val paymentFeedback by viewModel.paymentFeedback.collectAsStateWithLifecycle()

                            MembershipScreen(
                                activeUser = activeUser,
                                upiOrders = upiOrders,
                                paymentFeedback = paymentFeedback,
                                onInitiateUpiCheck = { upi -> viewModel.initiateUpiPaymentCheck(context, upi) },
                                onNavigateProfile = { navigateTo(ProtonRoutes.PROFILE) },
                                onNavigateDataRewards = { navigateTo(ProtonRoutes.DATA_REWARDS) }
                            )
                        }
                        composable(ProtonRoutes.DATA_REWARDS) {
                            val activeUser by viewModel.effectiveUser.collectAsStateWithLifecycle()
                            val rewardsState by viewModel.aiDataRewardsUiState.collectAsStateWithLifecycle()

                            AiDataRewardsScreen(
                                activeUser = activeUser,
                                uiState = rewardsState,
                                onSubmitSurvey = { c, ans, adult -> viewModel.submitRewardSurvey(c, ans, adult) },
                                onSavePersonalInfo = { f, v, adult, consent -> viewModel.saveConsentedPersonalInfo(f, v, adult, consent) },
                                onWithdrawConsent = { rec -> viewModel.withdrawPersonalConsent(rec) },
                                onDeleteConsentRecord = { rec -> viewModel.deletePersonalInfoRecord(rec) },
                                onRunConnectivityCheck = { viewModel.runConnectivityCheck() },
                                onSaveDestination = { editId, m, holder, acc, ifsc, upi, mobile, kyc, adult ->
                                    viewModel.savePayoutDestination(editId, m, holder, acc, ifsc, upi, mobile, kyc, adult)
                                },
                                onDeleteDestination = { id -> viewModel.deletePayoutDestination(id) },
                                onRequestRewardsSweep = { dest -> viewModel.triggerRewardsSweepWithdrawal(dest) },
                                onRetryWithdrawal = { record -> viewModel.retryFailedWithdrawal(record) },
                                onReconcilePending = { viewModel.reconcilePendingWithdrawals() },
                                onSubmitTicket = { cat, tx, subj, desc -> viewModel.submitSupportComplaint(cat, tx, subj, desc) },
                                onClearFeedback = { viewModel.clearRewardsFeedback() },
                                onNavigateProfile = { navigateTo(ProtonRoutes.PROFILE) }
                            )
                        }
                        composable(ProtonRoutes.FONT_SETTINGS) {
                            FontAppearanceScreen(
                                settings = settings,
                                onSelectFontPreset = { viewModel.setFontPreset(it) },
                                onSetFontScale = { viewModel.setFontScale(it) },
                                onSelectWeightMode = { viewModel.setFontWeightMode(it) },
                                onRestoreDefaults = { viewModel.restoreDefaultAppearance() },
                                onTryVoiceFontCommand = { navigateTo(ProtonRoutes.ASSISTANT) }
                            )
                        }
                        composable(ProtonRoutes.BATTERY_SETTINGS) {
                            val batterySnapshot by viewModel.batterySnapshot.collectAsStateWithLifecycle()

                            BatteryPerformanceScreen(
                                settings = settings,
                                snapshot = batterySnapshot,
                                onSelectProfile = { viewModel.setPerformanceProfile(it) },
                                onToggleBubbleAnimations = { viewModel.setBubbleAnimationsEnabled(it) },
                                onToggleReducedMotion = { viewModel.setReducedMotion(it) },
                                onToggleAutoLowBattery = { viewModel.setAutoLowBatteryOptimize(it) },
                                onToggleWakeWordListening = { viewModel.setWakeWordListeningEnabled(it) },
                                onToggleLowRam = { viewModel.setLowRamOptimized(it) },
                                onRefreshSnapshot = { viewModel.refreshBatterySnapshot() }
                            )
                        }
                        composable(ProtonRoutes.ADMIN_DASHBOARD) {
                            val isAdminVerified by viewModel.isAdminVerified.collectAsStateWithLifecycle()
                            val adminState by viewModel.adminDashboardUiState.collectAsStateWithLifecycle()
                            val rewardsState by viewModel.aiDataRewardsUiState.collectAsStateWithLifecycle()

                            AdminDashboardScreen(
                                isAdminVerified = isAdminVerified,
                                uiState = adminState,
                                backendReachable = rewardsState.backendConfigured,
                                onRefresh = { viewModel.loadAdminDashboardSnapshot() },
                                onNavigateProfile = { navigateTo(ProtonRoutes.PROFILE) },
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }
                        composable(ProtonRoutes.PROFILE) {
                            val activeUser by viewModel.activeUser.collectAsStateWithLifecycle()
                            val authFeedback by viewModel.authFeedback.collectAsStateWithLifecycle()
                            val otpState by viewModel.otpState.collectAsStateWithLifecycle()
                            val cloudUser by viewModel.cloudUser.collectAsStateWithLifecycle()
                            val isAdminVerified by viewModel.isAdminVerified.collectAsStateWithLifecycle()
                            val isGoogleSignInLoading by viewModel.isGoogleSignInLoading.collectAsStateWithLifecycle()
                            val cloudSyncStatus by viewModel.cloudSyncStatus.collectAsStateWithLifecycle()

                            ProfileAccountScreen(
                                activeUser = activeUser,
                                authFeedback = authFeedback,
                                otpState = otpState,
                                cloudUser = cloudUser,
                                isAdminVerified = isAdminVerified,
                                isGoogleSignInLoading = isGoogleSignInLoading,
                                cloudSyncStatus = cloudSyncStatus,
                                onGoogleSignIn = { ctx -> viewModel.startGoogleSignIn(ctx) },
                                onGoogleSignOut = { ctx -> viewModel.signOutGoogleCloud(ctx) },
                                onRehydrateCloud = { viewModel.rehydrateCloudCustomerDatabase() },
                                onOpenAdminDashboard = { navigateTo(ProtonRoutes.ADMIN_DASHBOARD) },
                                onRegister = { n, e, p, pw, cpw -> viewModel.registerAccount(n, e, p, pw, cpw) },
                                onLogin = { e, pw -> viewModel.loginAccount(e, pw) },
                                onRequestOtp = { ch -> viewModel.requestOtpVerification(ch) },
                                onSubmitOtp = { code -> viewModel.submitOtpAttempt(code) },
                                onRecoverPassword = { e, npw -> viewModel.recoverPassword(e, npw) },
                                onChangePassword = { cur, npw, cnpw -> viewModel.changePassword(cur, npw, cnpw) },
                                onUpdateProfile = { n, p -> viewModel.updateProfile(n, p) },
                                onLogout = { viewModel.logout() },
                                onDeleteAccount = { viewModel.deleteAccount() }
                            )
                        }
                        composable(ProtonRoutes.SETTINGS) {
                            val overlayUiState by viewModel.overlayUiState.collectAsStateWithLifecycle()
                            val savedMessages by viewModel.savedOfflineMessages.collectAsStateWithLifecycle()
                            val savedNotes by viewModel.savedNotes.collectAsStateWithLifecycle()
                            val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()

                            SettingsScreen(
                                settings = settings,
                                overlayUiState = overlayUiState,
                                savedMessages = savedMessages,
                                savedNotes = savedNotes,
                                installedApps = installedApps,
                                onToggleOverlay = handleToggleOverlay,
                                onStopOverlay = { viewModel.stopOverlayBubble(context) },
                                onDismissOverlayDenied = { viewModel.dismissOverlayDeniedExplanation() },
                                onToggleAutoDetect = { viewModel.setAutoDetect(it) },
                                onSelectLanguage = { viewModel.setManualLanguage(it) },
                                onToggleMaleVoice = { viewModel.setPreferMaleVoice(it) },
                                onToggleVoiceOutput = { viewModel.setVoiceOutputEnabled(it) },
                                onToggleLowData = { viewModel.setLowDataMode(it) },
                                onToggleLowRam = { viewModel.setLowRamOptimized(it) },
                                onToggleDarkTheme = { viewModel.setDarkTheme(it) },
                                onDeleteNote = { viewModel.deleteNote(it) },
                                onNavigateFontSettings = { navigateTo(ProtonRoutes.FONT_SETTINGS) },
                                onNavigateBatterySettings = { navigateTo(ProtonRoutes.BATTERY_SETTINGS) }
                            )
                        }
                    }
                }
            }
        }
    }
}
