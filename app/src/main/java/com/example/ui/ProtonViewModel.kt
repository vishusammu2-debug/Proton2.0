package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.credentials.CredentialManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiRepository
import com.example.ai.LocalSampleAiRepository
import com.example.control.InstalledAppSummary
import com.example.control.PhoneActionIntent
import com.example.control.PhoneActionRouter
import com.example.data.local.ProtonSettingsState
import com.example.data.local.SecurityCrypto
import com.example.data.local.WatchlistEntity
import com.example.data.market.MarketRepository
import com.example.data.remote.AdminCloudSnapshot
import com.example.data.remote.FirestoreCustomerRepository
import com.example.data.remote.GoogleAuthManager
import com.example.data.marketplace.MarketplaceBackendClient
import com.example.data.repository.AiDataRewardsRepository
import com.example.data.repository.DataMarketplaceRepository
import com.example.data.repository.ProtonRepository
import com.example.domain.assistant.FontVoiceCommand
import com.example.domain.assistant.FontVoiceCommandParser
import com.example.domain.marketplace.AdminDashboardMetrics
import com.example.domain.marketplace.AuditLogEntry
import com.example.domain.marketplace.LedgerEntry
import com.example.domain.marketplace.MarketplaceEngine
import com.example.domain.marketplace.OwnerSettlementConfig
import com.example.domain.marketplace.PayoutDestination
import com.example.domain.marketplace.PayoutMethodType
import com.example.domain.marketplace.SupportComplaintTicket
import com.example.domain.marketplace.SupportTicketCategory
import com.example.domain.marketplace.WithdrawalRecord
import com.example.domain.model.ChatMessage
import com.example.domain.model.LocalUserAccount
import com.example.domain.model.NeuralCoreState
import com.example.domain.model.PaperOrder
import com.example.domain.model.PaperPosition
import com.example.domain.model.ReelItem
import com.example.domain.model.SavedNote
import com.example.domain.model.StockQuoteResult
import com.example.domain.model.SupportedLanguage
import com.example.domain.model.UpiPaymentOrder
import com.example.domain.performance.BatteryPerformanceMonitor
import com.example.domain.performance.DeviceBatterySnapshot
import com.example.domain.performance.PerformanceProfile
import com.example.domain.rewards.AiDataRewardsEngine
import com.example.domain.rewards.CarrierOfficialInfo
import com.example.domain.rewards.ConnectivityCheckResult
import com.example.domain.rewards.ConsentRecord
import com.example.domain.rewards.FinancialSeparationSummary
import com.example.domain.rewards.PersonalInfoFieldType
import com.example.domain.rewards.ResearchCampaign
import com.example.domain.rewards.RewardAllocationConfig
import com.example.domain.rewards.RewardSubmission
import com.example.domain.rewards.RewardsWalletSummary
import com.example.language.LanguageDetectionResult
import com.example.language.LanguageDetector
import com.example.overlay.OverlayPermissionHelper
import com.example.overlay.OverlayPermissionStateMachine
import com.example.overlay.OverlayUiState
import com.example.overlay.ProtonOverlayService
import com.example.ui.theme.ProtonFontPreset
import com.example.ui.theme.ProtonFontWeightMode
import com.example.voice.ProtonVoiceManager
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

sealed interface DashboardUiState {
    data object InitialLoading : DashboardUiState
    data class Ready(val isNetworkAvailable: Boolean) : DashboardUiState
    data class Error(val message: String) : DashboardUiState
}

sealed interface AiChatUiState {
    data object Idle : AiChatUiState
    data class Generating(val query: String) : AiChatUiState
    data object Ready : AiChatUiState
    data class Error(val message: String, val failedQuery: String) : AiChatUiState
}

sealed interface MarketUiState {
    data object Idle : MarketUiState
    data object Loading : MarketUiState
    data class Loaded(val quote: StockQuoteResult) : MarketUiState
    data class Error(val message: String) : MarketUiState
}

data class OtpSessionUiState(
    val otpRequested: Boolean = false,
    val cooldownSecondsRemaining: Int = 0,
    val expirySecondsRemaining: Int = 0,
    val attemptsUsed: Int = 0,
    val maxAttempts: Int = 3,
    val statusMessage: String? = null
)

data class AiDataRewardsUiState(
    val isLoading: Boolean = false,
    val backendConfigured: Boolean = MarketplaceBackendClient.isBackendConfigured(),
    val statusNotice: String = "Sandbox Research Mode: Surveys & voluntary contributions remain Pending until approved partner funding is confirmed.",
    val campaigns: List<ResearchCampaign> = AiDataRewardsEngine.SAMPLE_CAMPAIGNS,
    val carrierDirectory: List<CarrierOfficialInfo> = AiDataRewardsEngine.OFFICIAL_CARRIER_DIRECTORY,
    val allocationConfig: RewardAllocationConfig = RewardAllocationConfig(),
    val submissions: List<RewardSubmission> = emptyList(),
    val consents: List<ConsentRecord> = emptyList(),
    val connectivityCheck: ConnectivityCheckResult? = null,
    val payoutDestinations: List<PayoutDestination> = emptyList(),
    val withdrawals: List<WithdrawalRecord> = emptyList(),
    val ledgerEntries: List<LedgerEntry> = emptyList(),
    val supportTickets: List<SupportComplaintTicket> = emptyList(),
    val auditLogs: List<AuditLogEntry> = emptyList(),
    val walletSummary: RewardsWalletSummary = AiDataRewardsEngine.computeRewardsWalletSummary(
        emptyList(),
        emptyList(),
        emptyList(),
        emptyList()
    ),
    val financialSeparation: FinancialSeparationSummary = AiDataRewardsEngine.computeFinancialSeparationSummary(
        emptyList(),
        emptyList()
    ),
    val actionFeedback: String? = null
)

data class AdminDashboardUiState(
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val metrics: AdminDashboardMetrics = MarketplaceEngine.computeAdminMetrics(
        sales = emptyList(),
        withdrawals = emptyList(),
        customersCount = 0,
        auditLogsCount = 0,
        sandboxModeActive = true
    ),
    val totalSubmissionsCount: Int = 0,
    val pendingSubmissionsCount: Int = 0,
    val activeConsentsCount: Int = 0,
    val walletSummary: RewardsWalletSummary = AiDataRewardsEngine.computeRewardsWalletSummary(
        emptyList(),
        emptyList(),
        emptyList(),
        emptyList()
    ),
    val financialSeparation: FinancialSeparationSummary = AiDataRewardsEngine.computeFinancialSeparationSummary(
        emptyList(),
        emptyList()
    ),
    val snapshot: AdminCloudSnapshot? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class ProtonViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ProtonRepository(application)
    private val firestoreCustomerRepo = FirestoreCustomerRepository(application)
    private val marketplaceRepository = DataMarketplaceRepository(application)
    private val rewardsRepository = AiDataRewardsRepository(application, marketplaceRepository)
    private val marketRepository = MarketRepository()
    private val aiRepository: AiRepository = LocalSampleAiRepository()
    val voiceManager = ProtonVoiceManager(application)

    private val connectivityManager =
        application.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private var networkCallbackRegistered = false

    private val _isNetworkAvailable = MutableStateFlow(checkCurrentNetworkAvailable())
    val isNetworkAvailable: StateFlow<Boolean> = _isNetworkAvailable.asStateFlow()

    private val _dashboardUiState = MutableStateFlow<DashboardUiState>(DashboardUiState.InitialLoading)
    val dashboardUiState: StateFlow<DashboardUiState> = _dashboardUiState.asStateFlow()

    private val _aiChatState = MutableStateFlow<AiChatUiState>(AiChatUiState.Idle)
    val aiChatState: StateFlow<AiChatUiState> = _aiChatState.asStateFlow()

    val settings: StateFlow<ProtonSettingsState> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ProtonSettingsState())

    val messages: StateFlow<List<ChatMessage>> = repository.messages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedOfflineMessages: StateFlow<List<ChatMessage>> = repository.savedOfflineMessages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedNotes: StateFlow<List<SavedNote>> = repository.savedNotes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val watchlist: StateFlow<List<WatchlistEntity>> = repository.watchlist
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val paperPositions: StateFlow<List<PaperPosition>> = repository.paperPositions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val paperOrders: StateFlow<List<PaperOrder>> = repository.paperOrders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reels: StateFlow<List<ReelItem>> = repository.reels
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeUser: StateFlow<LocalUserAccount?> = repository.activeUser
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val upiOrders: StateFlow<List<UpiPaymentOrder>> = repository.upiOrders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val overlayRunning: StateFlow<Boolean> = ProtonOverlayService.isRunning

    private val _overlayUiState = MutableStateFlow(
        OverlayUiState(
            hasOverlayPermission = OverlayPermissionHelper.hasOverlayPermission(application),
            isOverlayRunning = ProtonOverlayService.isRunning.value
        )
    )
    val overlayUiState: StateFlow<OverlayUiState> = _overlayUiState.asStateFlow()

    private val _coreState = MutableStateFlow(NeuralCoreState.IDLE)
    val coreState: StateFlow<NeuralCoreState> = _coreState.asStateFlow()

    private val _lastDetection = MutableStateFlow<LanguageDetectionResult?>(null)
    val lastDetection: StateFlow<LanguageDetectionResult?> = _lastDetection.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _voiceStatus = MutableStateFlow("Tap Mic or say 'Hey Proton' while listening")
    val voiceStatus: StateFlow<String> = _voiceStatus.asStateFlow()

    private val _pendingPhoneAction = MutableStateFlow<PhoneActionIntent?>(null)
    val pendingPhoneAction: StateFlow<PhoneActionIntent?> = _pendingPhoneAction.asStateFlow()

    private val _actionStatus = MutableStateFlow<String?>(null)
    val actionStatus: StateFlow<String?> = _actionStatus.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppSummary>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppSummary>> = _installedApps.asStateFlow()

    private val _knownApps = MutableStateFlow<List<Pair<PhoneActionIntent, Boolean>>>(emptyList())
    val knownApps: StateFlow<List<Pair<PhoneActionIntent, Boolean>>> = _knownApps.asStateFlow()

    private val _marketState = MutableStateFlow<MarketUiState>(MarketUiState.Idle)
    val marketState: StateFlow<MarketUiState> = _marketState.asStateFlow()

    private val _selectedSymbol = MutableStateFlow("^NSEI")
    val selectedSymbol: StateFlow<String> = _selectedSymbol.asStateFlow()

    private val _tradeFeedback = MutableStateFlow<String?>(null)
    val tradeFeedback: StateFlow<String?> = _tradeFeedback.asStateFlow()

    private val _authFeedback = MutableStateFlow<String?>(null)
    val authFeedback: StateFlow<String?> = _authFeedback.asStateFlow()

    private val _otpState = MutableStateFlow(OtpSessionUiState())
    val otpState: StateFlow<OtpSessionUiState> = _otpState.asStateFlow()

    private val _paymentFeedback = MutableStateFlow<String?>(null)
    val paymentFeedback: StateFlow<String?> = _paymentFeedback.asStateFlow()

    private data class RewardsMetaState(
        val isLoading: Boolean = false,
        val backendConfigured: Boolean = MarketplaceBackendClient.isBackendConfigured(),
        val statusNotice: String = "Sandbox Research Mode: Surveys & voluntary contributions remain Pending until approved partner funding is confirmed.",
        val connectivityCheck: ConnectivityCheckResult? = null,
        val feedback: String? = null
    )

    private val _rewardsMeta = MutableStateFlow(RewardsMetaState())

    private val _batterySnapshot = MutableStateFlow(
        BatteryPerformanceMonitor.readSnapshot(application, ProtonSettingsState())
    )
    val batterySnapshot: StateFlow<DeviceBatterySnapshot> = _batterySnapshot.asStateFlow()

    private val _voiceNavRoute = MutableStateFlow<String?>(null)
    val voiceNavRoute: StateFlow<String?> = _voiceNavRoute.asStateFlow()

    val cloudUser: StateFlow<FirebaseUser?> = GoogleAuthManager.authStateFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val effectiveUser: StateFlow<LocalUserAccount?> = combine(activeUser, cloudUser) { local, fb ->
        local ?: fb?.toFallbackLocalUser()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val isAdminVerified: StateFlow<Boolean> = cloudUser
        .map { GoogleAuthManager.isVerifiedAdmin(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _isGoogleSignInLoading = MutableStateFlow(false)
    val isGoogleSignInLoading: StateFlow<Boolean> = _isGoogleSignInLoading.asStateFlow()

    private val _cloudSyncStatus = MutableStateFlow<String?>(null)
    val cloudSyncStatus: StateFlow<String?> = _cloudSyncStatus.asStateFlow()

    private val _adminSnapshot = MutableStateFlow<AdminCloudSnapshot?>(null)
    private val _adminLoading = MutableStateFlow(false)
    private val _adminError = MutableStateFlow<String?>(null)

    private val cloudAuditLogsFlow = cloudUser.flatMapLatest { user ->
        val uid = user?.uid
        if (uid.isNullOrBlank()) {
            flowOf(emptyList())
        } else {
            firestoreCustomerRepo.observeCustomerAuditLogs(uid)
                .catch { e ->
                    if (e is CancellationException) throw e
                    emit(emptyList())
                }
        }
    }

    private data class RewardsInputPart1(
        val user: LocalUserAccount?,
        val meta: RewardsMetaState,
        val submissions: List<RewardSubmission>,
        val consents: List<ConsentRecord>,
        val sales: List<com.example.domain.marketplace.DataSaleTransaction>
    )

    private data class RewardsInputPart2(
        val destinations: List<PayoutDestination>,
        val withdrawals: List<WithdrawalRecord>,
        val ledger: List<LedgerEntry>,
        val tickets: List<SupportComplaintTicket>,
        val localAudits: List<AuditLogEntry>
    )

    private val rewardsPart1Flow = combine(
        effectiveUser,
        _rewardsMeta,
        rewardsRepository.rewardSubmissions,
        rewardsRepository.personalConsents,
        marketplaceRepository.dataSales
    ) { user, meta, submissions, consents, sales ->
        RewardsInputPart1(user, meta, submissions, consents, sales)
    }

    private val rewardsPart2Flow = combine(
        marketplaceRepository.payoutDestinations,
        marketplaceRepository.withdrawals,
        marketplaceRepository.ledgerEntries,
        marketplaceRepository.supportTickets,
        marketplaceRepository.auditLogs
    ) { destinations, withdrawals, ledger, tickets, localAudits ->
        RewardsInputPart2(destinations, withdrawals, ledger, tickets, localAudits)
    }

    val aiDataRewardsUiState: StateFlow<AiDataRewardsUiState> = combine(
        rewardsPart1Flow,
        rewardsPart2Flow,
        cloudAuditLogsFlow
    ) { part1, part2, cloudAudits ->
        val uid = part1.user?.userId
        val scopedSubmissions = if (uid == null) emptyList() else part1.submissions.filter { it.userId == uid }
        val scopedConsents = if (uid == null) emptyList() else part1.consents.filter { it.userId == uid }
        val scopedSales = if (uid == null) emptyList() else part1.sales.filter { it.userId == uid }
        val scopedDestinations = if (uid == null) emptyList() else part2.destinations.filter { it.userId == uid }
        val scopedWithdrawals = if (uid == null) emptyList() else part2.withdrawals.filter { it.userId == uid }
        val scopedTxRefs = (
            scopedSubmissions.map { it.submissionId } +
                scopedWithdrawals.map { it.withdrawalId } +
                scopedSales.map { it.transactionId }
            ).toSet()
        val scopedLedger = if (uid == null) emptyList() else part2.ledger.filter { it.transactionRefId in scopedTxRefs }
        val scopedTickets = if (uid == null) emptyList() else part2.tickets.filter { it.userId == uid }
        val scopedLocalAudits = if (uid == null) emptyList() else part2.localAudits.filter { it.userId == uid }
        val mergedAudits = (scopedLocalAudits + cloudAudits)
            .distinctBy { "${it.actionType}_${it.entityId}_${it.summary}" }
            .sortedByDescending { it.createdAtEpochMs }

        AiDataRewardsUiState(
            isLoading = part1.meta.isLoading,
            backendConfigured = part1.meta.backendConfigured,
            statusNotice = part1.meta.statusNotice,
            campaigns = AiDataRewardsEngine.SAMPLE_CAMPAIGNS,
            carrierDirectory = AiDataRewardsEngine.OFFICIAL_CARRIER_DIRECTORY,
            allocationConfig = RewardAllocationConfig(),
            submissions = scopedSubmissions,
            consents = scopedConsents,
            connectivityCheck = part1.meta.connectivityCheck,
            payoutDestinations = scopedDestinations,
            withdrawals = scopedWithdrawals,
            ledgerEntries = scopedLedger,
            supportTickets = scopedTickets,
            auditLogs = mergedAudits,
            walletSummary = AiDataRewardsEngine.computeRewardsWalletSummary(
                submissions = scopedSubmissions,
                withdrawals = scopedWithdrawals,
                consents = scopedConsents,
                ledgerEntries = scopedLedger
            ),
            financialSeparation = AiDataRewardsEngine.computeFinancialSeparationSummary(
                submissions = scopedSubmissions,
                withdrawals = scopedWithdrawals
            ),
            actionFeedback = part1.meta.feedback
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AiDataRewardsUiState()
    )

    val adminDashboardUiState: StateFlow<AdminDashboardUiState> = combine(
        _adminLoading,
        _adminError,
        _adminSnapshot,
        aiDataRewardsUiState,
        effectiveUser
    ) { loading, error, snapshot, rewardsState, curUser ->
        val sales = snapshot?.allSales.orEmpty()
        val withdrawals = snapshot?.allWithdrawals ?: rewardsState.withdrawals
        val customersCount = snapshot?.customers?.size ?: if (curUser != null) 1 else 0
        val auditCount = snapshot?.recentAuditLogs?.size ?: rewardsState.auditLogs.size
        AdminDashboardUiState(
            isLoading = loading,
            errorMessage = error,
            metrics = MarketplaceEngine.computeAdminMetrics(
                sales = sales,
                withdrawals = withdrawals,
                customersCount = customersCount,
                auditLogsCount = auditCount,
                sandboxModeActive = !rewardsState.backendConfigured
            ),
            totalSubmissionsCount = rewardsState.submissions.size,
            pendingSubmissionsCount = rewardsState.submissions.count {
                it.verificationState == com.example.domain.rewards.RewardVerificationState.PENDING_VERIFICATION
            },
            activeConsentsCount = rewardsState.consents.count { it.consentGranted },
            walletSummary = rewardsState.walletSummary,
            financialSeparation = rewardsState.financialSeparation,
            snapshot = snapshot
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AdminDashboardUiState()
    )

    private var aiRequestJob: Job? = null
    private var marketRequestJob: Job? = null
    private var otpCountdownJob: Job? = null

    val aiProviderBanner: String get() = aiRepository.providerBanner
    val isAiCloudConnected: Boolean get() = aiRepository.isCloudConnected

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            updateNetworkState(true)
        }

        override fun onLost(network: Network) {
            updateNetworkState(checkCurrentNetworkAvailable())
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val hasInternet = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            updateNetworkState(hasInternet)
        }
    }

    init {
        registerNetworkCallback()
        initializeDashboard()

        viewModelScope.launch {
            settings.collect { s ->
                _batterySnapshot.value = BatteryPerformanceMonitor.readSnapshot(getApplication(), s)
                ProtonOverlayService.updatePerformanceConfig(
                    animationsEnabled = s.bubbleAnimationsEnabled,
                    reducedMotion = s.reducedMotion,
                    profile = s.performanceProfile
                )
            }
        }
        viewModelScope.launch {
            ProtonOverlayService.isRunning.collect { running ->
                _overlayUiState.value = _overlayUiState.value.copy(isOverlayRunning = running)
            }
        }
        viewModelScope.launch {
            ProtonOverlayService.lastError.collect { err ->
                if (!err.isNullOrBlank()) {
                    _overlayUiState.value = _overlayUiState.value.copy(statusMessage = err)
                }
            }
        }
        viewModelScope.launch {
            _coreState.collect { state ->
                ProtonOverlayService.updateCoreState(state)
            }
        }
        ProtonOverlayService.onCoreStateRequested = { requested ->
            _coreState.value = requested
        }

        viewModelScope.launch {
            cloudUser.collect { fbUser ->
                if (fbUser == null) {
                    _adminSnapshot.value = null
                    _adminError.value = null
                    _cloudSyncStatus.value = null
                } else {
                    syncAndRehydrateForUser(fbUser)
                }
            }
        }

        // Defer TTS binding until after initial frame so cold startup never stutters
        viewModelScope.launch {
            delay(300)
            voiceManager.initTts()
        }
        refreshInstalledApps()
    }

    private suspend fun syncAndRehydrateForUser(fbUser: FirebaseUser) {
        _cloudSyncStatus.value = "Syncing & restoring customer database from Cloud Firestore..."
        val local = activeUser.value
        val profileRes = firestoreCustomerRepo.ensureCustomerProfile(
            firebaseUser = fbUser,
            fallbackName = local?.fullName.orEmpty(),
            fallbackPhone = local?.phone.orEmpty()
        )
        val rehydrateRes = marketplaceRepository.rehydrateFromCloud()
        _cloudSyncStatus.value = if (profileRes.isSuccess && rehydrateRes.isSuccess) {
            val bundle = rehydrateRes.getOrNull()
            val count = (bundle?.sales?.size ?: 0) + (bundle?.withdrawals?.size ?: 0) + (bundle?.destinations?.size ?: 0)
            "Cloud database synced (${fbUser.email ?: fbUser.uid}) • Restored $count record(s)."
        } else {
            val err = profileRes.exceptionOrNull()?.localizedMessage ?: rehydrateRes.exceptionOrNull()?.localizedMessage
            "Cloud sync warning: ${err ?: "Unable to connect to Firestore right now."}"
        }
    }

    fun initializeDashboard() {
        viewModelScope.launch {
            _dashboardUiState.value = DashboardUiState.InitialLoading
            try {
                withTimeout(5_000L) {
                    repository.seedDefaultsIfEmpty()
                }
                val online = checkCurrentNetworkAvailable()
                _isNetworkAvailable.value = online
                _dashboardUiState.value = DashboardUiState.Ready(isNetworkAvailable = online)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _dashboardUiState.value = DashboardUiState.Error(
                    e.localizedMessage ?: "Failed to initialize local PROTON storage."
                )
            }
        }
    }

    private fun updateNetworkState(online: Boolean) {
        _isNetworkAvailable.value = online
        val cur = _dashboardUiState.value
        if (cur is DashboardUiState.Ready) {
            _dashboardUiState.value = cur.copy(isNetworkAvailable = online)
        }
    }

    private fun checkCurrentNetworkAvailable(): Boolean {
        val cm = connectivityManager ?: return false
        return try {
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    private fun registerNetworkCallback() {
        if (networkCallbackRegistered) return
        try {
            connectivityManager?.registerDefaultNetworkCallback(networkCallback)
            networkCallbackRegistered = true
        } catch (_: Exception) {
            networkCallbackRegistered = false
        }
    }

    fun sendChatMessage(rawInput: String) {
        val text = rawInput.trim()
        if (text.isEmpty()) return

        // Duplicate-request protection while already generating identical or active prompt
        val currentAi = _aiChatState.value
        if (currentAi is AiChatUiState.Generating && currentAi.query.equals(text, ignoreCase = true)) {
            return
        }

        aiRequestJob?.cancel()
        val currentSettings = settings.value

        aiRequestJob = viewModelScope.launch {
            _aiChatState.value = AiChatUiState.Generating(text)
            val detection = LanguageDetector.detect(text)
            _lastDetection.value = detection
            val activeLang = if (currentSettings.autoDetectLanguage) {
                detection.primaryLanguage
            } else {
                currentSettings.manualLanguage
            }

            repository.addMessage(
                ChatMessage(
                    role = "user",
                    content = text,
                    detectedLanguage = activeLang,
                    secondaryLanguage = detection.secondaryLanguage,
                    isMixedLanguage = detection.isMixed,
                    confidence = detection.confidence,
                    needsClarification = detection.needsClarification
                )
            )

            // Handle local voice/text typography commands instantly
            val fontCmd = FontVoiceCommandParser.parse(text)
            if (fontCmd != null) {
                val cmdReply = applyFontVoiceCommand(fontCmd, currentSettings)
                repository.addMessage(
                    ChatMessage(
                        role = "assistant",
                        content = cmdReply,
                        detectedLanguage = SupportedLanguage.ENGLISH,
                        actionNote = "Typography & Appearance"
                    )
                )
                _aiChatState.value = AiChatUiState.Ready
                if (currentSettings.voiceOutputEnabled) {
                    _coreState.value = NeuralCoreState.SPEAKING
                    val speechDone = CompletableDeferred<Unit>()
                    val started = voiceManager.speak(
                        text = cmdReply,
                        language = SupportedLanguage.ENGLISH,
                        preferMaleVoice = currentSettings.preferMaleVoice,
                        onFinished = { speechDone.complete(Unit) }
                    ) { status -> _voiceStatus.value = status }
                    if (started) {
                        withTimeoutOrNull(6_000L) { speechDone.await() }
                    }
                }
                _coreState.value = NeuralCoreState.IDLE
                return@launch
            }

            _coreState.value = NeuralCoreState.THINKING
            try {
                // Bounded retry (up to 1 retry on transient non-timeout error) with hard timeout
                val reply = runCatching {
                    aiRepository.generateReply(
                        userText = text,
                        history = messages.value,
                        autoDetectEnabled = currentSettings.autoDetectLanguage,
                        manualLanguage = currentSettings.manualLanguage
                    )
                }.recoverCatching { firstErr ->
                    if (firstErr is TimeoutCancellationException || firstErr is CancellationException) {
                        throw firstErr
                    }
                    delay(200)
                    aiRepository.generateReply(
                        userText = text,
                        history = messages.value,
                        autoDetectEnabled = currentSettings.autoDetectLanguage,
                        manualLanguage = currentSettings.manualLanguage
                    )
                }.getOrThrow()

                _lastDetection.value = reply.detectionResult
                _pendingPhoneAction.value = reply.proposedAction

                repository.addMessage(
                    ChatMessage(
                        role = "assistant",
                        content = reply.text,
                        detectedLanguage = reply.detectedLanguage,
                        secondaryLanguage = reply.detectionResult.secondaryLanguage,
                        isMixedLanguage = reply.detectionResult.isMixed,
                        confidence = reply.detectionResult.confidence,
                        needsClarification = reply.detectionResult.needsClarification,
                        actionNote = reply.proposedAction?.displayTitle
                    )
                )
                _aiChatState.value = AiChatUiState.Ready

                if (currentSettings.voiceOutputEnabled) {
                    _coreState.value = NeuralCoreState.SPEAKING
                    val speechDone = CompletableDeferred<Unit>()
                    val started = voiceManager.speak(
                        text = reply.text,
                        language = reply.detectedLanguage,
                        preferMaleVoice = currentSettings.preferMaleVoice,
                        onFinished = { speechDone.complete(Unit) }
                    ) { status -> _voiceStatus.value = status }
                    if (started) {
                        withTimeoutOrNull(8_000L) { speechDone.await() }
                    }
                }
                _coreState.value = NeuralCoreState.IDLE
            } catch (e: CancellationException) {
                _aiChatState.value = AiChatUiState.Idle
                _coreState.value = NeuralCoreState.IDLE
                throw e
            } catch (e: TimeoutCancellationException) {
                _aiChatState.value = AiChatUiState.Error(
                    message = "Gemini / AI request timed out. Check connection and tap Retry.",
                    failedQuery = text
                )
                triggerBriefErrorState("Assistant request timed out.")
            } catch (e: Exception) {
                val msg = if (isAiCloudConnected && !isNetworkAvailable.value) {
                    "Network unavailable. Turn internet on and tap Retry."
                } else {
                    e.localizedMessage ?: "Gemini service unavailable."
                }
                _aiChatState.value = AiChatUiState.Error(message = msg, failedQuery = text)
                triggerBriefErrorState(msg)
            }
        }
    }

    fun cancelAiGeneration() {
        aiRequestJob?.cancel()
        aiRequestJob = null
        _aiChatState.value = AiChatUiState.Idle
        _coreState.value = NeuralCoreState.IDLE
    }

    fun retryLastAiMessage() {
        val err = _aiChatState.value as? AiChatUiState.Error ?: return
        sendChatMessage(err.failedQuery)
    }

    fun startVoiceListening() {
        val currentSettings = settings.value
        val lang = if (currentSettings.autoDetectLanguage) {
            _lastDetection.value?.primaryLanguage ?: SupportedLanguage.ENGLISH
        } else {
            currentSettings.manualLanguage
        }
        _coreState.value = NeuralCoreState.LISTENING
        _partialTranscript.value = ""
        _voiceStatus.value = "Listening (${lang.displayName})... Say 'Hey Proton' + command"
        voiceManager.startListening(
            language = lang,
            onPartial = { _partialTranscript.value = it },
            onFinal = { transcript ->
                _partialTranscript.value = ""
                _coreState.value = NeuralCoreState.IDLE
                sendChatMessage(transcript)
            },
            onError = { err ->
                _partialTranscript.value = ""
                triggerBriefErrorState(err)
            }
        )
    }

    private fun triggerBriefErrorState(message: String) {
        _voiceStatus.value = message
        _coreState.value = NeuralCoreState.ERROR
        viewModelScope.launch {
            delay(1400)
            if (_coreState.value == NeuralCoreState.ERROR) {
                _coreState.value = NeuralCoreState.IDLE
            }
        }
    }

    fun stopVoiceListening() {
        voiceManager.stopListening()
        voiceManager.stopSpeaking()
        _coreState.value = NeuralCoreState.IDLE
        _voiceStatus.value = "Voice stopped."
    }

    fun toggleCoreSleepMode() {
        _coreState.value = if (_coreState.value == NeuralCoreState.SLEEP) {
            _voiceStatus.value = "Neural Core awake and ready."
            NeuralCoreState.IDLE
        } else {
            _voiceStatus.value = "Neural Core in low-power sleep standby."
            NeuralCoreState.SLEEP
        }
    }

    fun executePhoneAction(context: Context, action: PhoneActionIntent) {
        val result = PhoneActionRouter.execute(context, action)
        _actionStatus.value = if (result.success) "SUCCESS: ${result.message}" else "FAILED: ${result.message}"
        _pendingPhoneAction.value = null
        viewModelScope.launch {
            repository.addMessage(
                ChatMessage(
                    role = "assistant",
                    content = "[Phone Control Router] ${result.message}",
                    detectedLanguage = settings.value.manualLanguage,
                    actionNote = action.displayTitle
                )
            )
        }
    }

    fun dismissPendingPhoneAction() {
        _pendingPhoneAction.value = null
    }

    fun refreshInstalledApps() {
        viewModelScope.launch {
            val (apps, known) = withContext(Dispatchers.IO) {
                val appContext = getApplication<Application>()
                PhoneActionRouter.queryLaunchableApps(appContext, limit = 20) to
                    PhoneActionRouter.getSupportedKnownApps(appContext)
            }
            _installedApps.value = apps
            _knownApps.value = known
        }
    }

    fun saveMessageOffline(messageId: Long, saved: Boolean) {
        viewModelScope.launch { repository.toggleMessageOffline(messageId, saved) }
    }

    fun saveEducationalNote(title: String, content: String, category: String) {
        if (title.isBlank() || content.isBlank()) return
        viewModelScope.launch {
            repository.saveNote(
                title = title,
                content = content,
                languageId = settings.value.manualLanguage.id,
                category = category
            )
        }
    }

    fun deleteNote(id: Long) {
        viewModelScope.launch { repository.deleteNote(id) }
    }

    fun clearConversation() {
        cancelAiGeneration()
        viewModelScope.launch { repository.clearConversation(keepSavedOffline = true) }
    }

    // Market & Paper Trading (lazy-loaded on Trading screen, deduplicated, cached, bounded timeout)
    fun ensureInitialMarketLoaded() {
        if (_marketState.value is MarketUiState.Idle) {
            loadMarketSymbol(_selectedSymbol.value, forceRefresh = false)
        }
    }

    fun loadMarketSymbol(
        symbol: String,
        range: String = "3mo",
        interval: String = "1d",
        forceRefresh: Boolean = true
    ) {
        val normalized = MarketRepository.normalizeIndianSymbol(symbol)
        if (!forceRefresh && marketRequestJob?.isActive == true && _selectedSymbol.value == normalized) {
            return
        }
        _selectedSymbol.value = normalized
        marketRequestJob?.cancel()

        marketRequestJob = viewModelScope.launch {
            if (!checkCurrentNetworkAvailable() && forceRefresh) {
                _marketState.value = MarketUiState.Error(
                    "Internet connection is off. Reconnect to mobile data or Wi-Fi and tap Retry."
                )
                return@launch
            }
            _marketState.value = MarketUiState.Loading
            try {
                val res = marketRepository.fetchStockQuote(normalized, range, interval, forceRefresh)
                _marketState.value = res.fold(
                    onSuccess = { MarketUiState.Loaded(it) },
                    onFailure = { MarketUiState.Error(it.message ?: "Market data unavailable.") }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _marketState.value = MarketUiState.Error(e.localizedMessage ?: "Market loading failed.")
            }
        }
    }

    fun addToWatchlist(symbol: String, name: String, exchange: String) {
        viewModelScope.launch {
            repository.addWatchlistSymbol(MarketRepository.normalizeIndianSymbol(symbol), name, exchange)
        }
    }

    fun removeFromWatchlist(symbol: String) {
        viewModelScope.launch { repository.removeWatchlistSymbol(symbol) }
    }

    fun placePaperOrder(side: String, quantity: Int) {
        val loaded = (_marketState.value as? MarketUiState.Loaded)?.quote
        if (loaded == null) {
            _tradeFeedback.value = "Cannot place paper order without a loaded market price."
            return
        }
        viewModelScope.launch {
            val result = repository.executePaperTrade(
                symbol = loaded.symbol,
                exchange = loaded.exchange,
                side = side,
                quantity = quantity,
                price = loaded.price
            )
            _tradeFeedback.value = result.fold(onSuccess = { it }, onFailure = { it.message })
        }
    }

    fun resetPaperPortfolio() {
        viewModelScope.launch {
            repository.resetPaperPortfolio()
            _tradeFeedback.value = "Virtual portfolio reset to ₹1,00,000.00"
        }
    }

    // Reels
    fun importUserVideo(uri: Uri, title: String, description: String) {
        viewModelScope.launch {
            try {
                getApplication<Application>().contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            repository.importUserVideo(uri, title, description)
        }
    }

    fun toggleReelOffline(id: String, saved: Boolean) {
        viewModelScope.launch { repository.setReelOffline(id, saved) }
    }

    // Account & OTP
    fun registerAccount(
        fullName: String,
        email: String,
        phone: String,
        password: String,
        confirmPassword: String
    ) {
        if (fullName.trim().length < 2) {
            _authFeedback.value = "Full name is required."
            return
        }
        if (!SecurityCrypto.isValidEmail(email)) {
            _authFeedback.value = "Enter a valid email address."
            return
        }
        if (!SecurityCrypto.isValidIndianOrE164Phone(phone)) {
            _authFeedback.value = "Enter a valid Indian (+91) or E.164 phone number."
            return
        }
        val pwErr = SecurityCrypto.validatePasswordStrength(password)
        if (pwErr != null) {
            _authFeedback.value = pwErr
            return
        }
        if (password != confirmPassword) {
            _authFeedback.value = "Passwords do not match."
            return
        }

        viewModelScope.launch {
            val res = repository.registerLocalAccount(fullName, email, phone, password)
            _authFeedback.value = res.fold(
                onSuccess = {
                    "Local profile created (PBKDF2 hashed). Connect Firebase Auth/backend to issue Email & SMS OTPs and lock server-side trial dates."
                },
                onFailure = { it.message ?: "Registration failed" }
            )
        }
    }

    fun loginAccount(email: String, password: String) {
        viewModelScope.launch {
            val res = repository.loginLocalAccount(email, password)
            _authFeedback.value = res.fold(
                onSuccess = { "Signed in to local session (${it.email})." },
                onFailure = { it.message ?: "Login failed" }
            )
        }
    }

    fun requestOtpVerification(channel: String) {
        if (_otpState.value.cooldownSecondsRemaining > 0) return
        _otpState.value = OtpSessionUiState(
            otpRequested = true,
            cooldownSecondsRemaining = 45,
            expirySecondsRemaining = 300,
            attemptsUsed = _otpState.value.attemptsUsed,
            statusMessage = "$channel OTP dispatch requires the PROTON backend / Firebase Auth SMS & Email service. Never bypass OTP verification locally."
        )
        otpCountdownJob?.cancel()
        otpCountdownJob = viewModelScope.launch {
            while (_otpState.value.cooldownSecondsRemaining > 0 || _otpState.value.expirySecondsRemaining > 0) {
                delay(1000)
                val cur = _otpState.value
                _otpState.value = cur.copy(
                    cooldownSecondsRemaining = (cur.cooldownSecondsRemaining - 1).coerceAtLeast(0),
                    expirySecondsRemaining = (cur.expirySecondsRemaining - 1).coerceAtLeast(0)
                )
            }
        }
    }

    fun submitOtpAttempt(code: String) {
        val cur = _otpState.value
        if (cur.expirySecondsRemaining == 0 && cur.otpRequested) {
            _otpState.value = cur.copy(
                statusMessage = "Authentication session expired. Request a fresh OTP."
            )
            return
        }
        if (cur.attemptsUsed >= cur.maxAttempts) {
            _otpState.value = cur.copy(
                statusMessage = "Maximum OTP attempts (3) reached. Wait for resend cooldown."
            )
            return
        }
        _otpState.value = cur.copy(
            attemptsUsed = cur.attemptsUsed + 1,
            statusMessage = "Verification denied: Backend OTP verification endpoint is not connected. Account remains unverified."
        )
    }

    fun recoverPassword(email: String, newPassword: String) {
        val pwErr = SecurityCrypto.validatePasswordStrength(newPassword)
        if (pwErr != null) {
            _authFeedback.value = pwErr
            return
        }
        viewModelScope.launch {
            val res = repository.updatePassword(email, newPassword)
            _authFeedback.value = res.fold(
                onSuccess = { "Local password hash updated. Configure backend email reset for production." },
                onFailure = { it.message ?: "Reset failed" }
            )
        }
    }

    fun changePassword(currentPassword: String, newPassword: String, confirmNewPassword: String) {
        if (currentPassword.isEmpty()) {
            _authFeedback.value = "Enter your current password."
            return
        }
        val pwErr = SecurityCrypto.validatePasswordStrength(newPassword)
        if (pwErr != null) {
            _authFeedback.value = pwErr
            return
        }
        if (newPassword != confirmNewPassword) {
            _authFeedback.value = "New passwords do not match."
            return
        }
        viewModelScope.launch {
            val res = repository.changeActivePassword(currentPassword, newPassword)
            _authFeedback.value = res.fold(
                onSuccess = { "Password updated securely with PBKDF2-HMAC-SHA256." },
                onFailure = { it.message ?: "Password change failed" }
            )
        }
    }

    fun updateProfile(fullName: String, phone: String) {
        if (fullName.trim().length < 2) {
            _authFeedback.value = "Full name must be at least 2 characters."
            return
        }
        if (!SecurityCrypto.isValidIndianOrE164Phone(phone)) {
            _authFeedback.value = "Enter a valid Indian (+91) or E.164 phone number."
            return
        }
        viewModelScope.launch {
            val res = repository.updateActiveProfile(fullName, phone)
            _authFeedback.value = res.fold(
                onSuccess = { "Profile updated (${it.fullName})." },
                onFailure = { it.message ?: "Profile update failed" }
            )
        }
    }

    fun logout() {
        otpCountdownJob?.cancel()
        viewModelScope.launch {
            repository.logout()
            _authFeedback.value = "Session cleared."
        }
    }

    fun startGoogleSignIn(activityContext: Context) {
        if (_isGoogleSignInLoading.value) return
        _isGoogleSignInLoading.value = true
        val credentialManager = CredentialManager.create(activityContext)
        GoogleAuthManager.onGoogleSignInClicked(
            context = activityContext,
            credentialManager = credentialManager,
            onAuthSuccess = { fbUser ->
                _isGoogleSignInLoading.value = false
                _authFeedback.value = "Google Sign-In active (${fbUser.email ?: fbUser.uid}). Permanent customer database linked."
                viewModelScope.launch { syncAndRehydrateForUser(fbUser) }
            },
            onAuthError = { err ->
                _isGoogleSignInLoading.value = false
                _authFeedback.value = err
            },
            onAuthCancelled = {
                _isGoogleSignInLoading.value = false
                _authFeedback.value = "Google Sign-In was cancelled."
            },
            scope = viewModelScope
        )
    }

    fun signOutGoogleCloud(context: Context) {
        val credentialManager = CredentialManager.create(context)
        GoogleAuthManager.signOut(
            credentialManager = credentialManager,
            scope = viewModelScope,
            onBeforeAuthSignOut = {
                _adminSnapshot.value = null
                _adminError.value = null
                _cloudSyncStatus.value = null
            },
            onSignOutComplete = {
                _authFeedback.value = "Signed out from Google Cloud session."
            }
        )
    }

    fun rehydrateCloudCustomerDatabase() {
        val fbUser = cloudUser.value
        if (fbUser == null) {
            _authFeedback.value = "Sign in with Google first to restore your permanent cloud customer records."
            return
        }
        viewModelScope.launch {
            syncAndRehydrateForUser(fbUser)
            _authFeedback.value = _cloudSyncStatus.value
        }
    }

    fun deleteAccount() {
        otpCountdownJob?.cancel()
        viewModelScope.launch {
            val cloudClosed = if (cloudUser.value != null) {
                firestoreCustomerRepo.closeAccountPreservingFinancialHistory()
            } else {
                Result.success(Unit)
            }
            val res = repository.deleteActiveAccount()
            _authFeedback.value = if (res.isSuccess && cloudClosed.isSuccess) {
                "Account PII anonymized and local session cleared. Financial transactions, ledger entries, and audit logs remain preserved per legal compliance rules."
            } else {
                res.exceptionOrNull()?.message
                    ?: cloudClosed.exceptionOrNull()?.message
                    ?: "Account closure could not complete cleanly."
            }
        }
    }

    private var lastUpiOrderAtMs: Long = 0L

    // UPI Payment Flow (Honest Merchant Verification Guard)
    fun initiateUpiPaymentCheck(context: Context, beneficiaryUpiId: String) {
        val now = System.currentTimeMillis()
        if (now - lastUpiOrderAtMs < 1500L) return
        lastUpiOrderAtMs = now
        viewModelScope.launch {
            if (!com.example.data.local.PayoutVaultCrypto.isValidUpiVpa(beneficiaryUpiId)) {
                _paymentFeedback.value = "Invalid UPI beneficiary identifier configured."
                return@launch
            }
            val order = repository.createPendingUpiOrder(beneficiaryUpiId)
            _paymentFeedback.value =
                "Order ${order.orderId} created as SETUP WARNING. Personal/unverified UPI ID ($beneficiaryUpiId) cannot auto-activate Premium without server-side payment gateway webhook verification."

            val uri = Uri.Builder()
                .scheme("upi")
                .authority("pay")
                .appendQueryParameter("pa", beneficiaryUpiId)
                .appendQueryParameter("pn", "PROTON 2.0 Premium (Unverified)")
                .appendQueryParameter("tr", order.orderId)
                .appendQueryParameter("tn", "PROTON Premium 6 Months")
                .appendQueryParameter("am", "5.00")
                .appendQueryParameter("cu", "INR")
                .build()
            val upiIntent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val canResolve = upiIntent.resolveActivity(context.packageManager) != null
            if (!canResolve) {
                _paymentFeedback.value =
                    "Order ${order.orderId} logged. No UPI app installed on this device, and merchant backend verification is required before activating Premium."
            }
        }
    }

    private suspend fun applyFontVoiceCommand(
        cmd: FontVoiceCommand,
        currentSettings: ProtonSettingsState
    ): String {
        return when (cmd) {
            is FontVoiceCommand.SetPreset -> {
                repository.setFontPreset(cmd.preset)
                "Switched Latin typography preset to ${cmd.preset.displayName}. Indian & RTL scripts remain readable via automatic Noto fallback."
            }
            is FontVoiceCommand.AdjustTextScale -> {
                val next = (currentSettings.fontScale + cmd.delta).coerceIn(0.85f, 1.30f)
                repository.setFontScale(next)
                "Adjusted PROTON text scale to ${(next * 100).toInt()}%."
            }
            is FontVoiceCommand.SetWeightMode -> {
                repository.setFontWeightMode(cmd.mode)
                "Updated font weight mode to ${cmd.mode.displayName}."
            }
            FontVoiceCommand.RestoreDefaults -> {
                repository.restoreDefaultAppearance()
                "Restored default Mixed Luxury typography (Orbitron, Manrope, Inter, Roboto, JetBrains Mono at 100%)."
            }
            FontVoiceCommand.OpenOrListFonts -> {
                _voiceNavRoute.value = com.example.ui.screens.ProtonRoutes.FONT_SETTINGS
                "Opening Font & Appearance settings. Available presets: Mixed Luxury, Orbitron, Manrope, Inter, Roboto, and JetBrains Mono."
            }
        }
    }

    fun consumeVoiceNavRoute() {
        _voiceNavRoute.value = null
    }

    // PROTON AI Data Rewards
    private fun FirebaseUser.toFallbackLocalUser() = LocalUserAccount(
        userId = uid,
        fullName = displayName?.takeIf { it.isNotBlank() } ?: "PROTON Cloud User",
        email = email ?: "",
        phone = phoneNumber ?: "",
        passwordHash = "",
        passwordSalt = "",
        emailVerified = isEmailVerified,
        phoneVerified = !phoneNumber.isNullOrBlank(),
        verificationStatus = if (isEmailVerified) "GOOGLE_VERIFIED" else "GOOGLE_SIGNED_IN",
        trialStartEpochMs = 0L,
        trialExpiryEpochMs = 0L,
        premiumActive = false,
        premiumExpiryEpochMs = null,
        createdAtEpochMs = System.currentTimeMillis()
    )

    private fun effectiveRewardsUser(): LocalUserAccount? {
        return effectiveUser.value ?: activeUser.value ?: cloudUser.value?.toFallbackLocalUser()
    }

    fun submitRewardSurvey(
        campaign: ResearchCampaign,
        answers: Map<String, String>,
        adultConfirmed: Boolean
    ) {
        viewModelScope.launch {
            val res = rewardsRepository.submitSurveyResponse(
                user = effectiveRewardsUser(),
                campaign = campaign,
                answers = answers,
                adultConfirmed = adultConfirmed
            )
            _rewardsMeta.value = _rewardsMeta.value.copy(
                feedback = res.fold(
                    onSuccess = {
                        "Submission ${it.submissionId} saved as Pending Verification. Funded balance credits only after approved partner verification."
                    },
                    onFailure = { it.message ?: "Unable to submit research survey." }
                )
            )
        }
    }

    fun saveConsentedPersonalInfo(
        fieldType: PersonalInfoFieldType,
        rawValue: String,
        adultOrGuardianConfirmed: Boolean,
        consentGranted: Boolean
    ) {
        viewModelScope.launch {
            val res = rewardsRepository.saveConsentedPersonalInfo(
                user = effectiveRewardsUser(),
                fieldType = fieldType,
                rawValue = rawValue,
                adultOrGuardianConfirmed = adultOrGuardianConfirmed,
                consentGranted = consentGranted
            )
            _rewardsMeta.value = _rewardsMeta.value.copy(
                feedback = res.fold(
                    onSuccess = { (rec, quality) ->
                        "Saved ${rec.fieldType.fieldLabel} (${rec.anonymizationHash}) • Quality ${(quality.completenessScore + quality.relevanceScore) / 2}% • Consent=${if (rec.consentGranted) "Granted" else "Paused"}"
                    },
                    onFailure = { it.message ?: "Contribution blocked." }
                )
            )
        }
    }

    fun withdrawPersonalConsent(record: ConsentRecord) {
        viewModelScope.launch {
            rewardsRepository.withdrawConsentAndPause(effectiveRewardsUser()?.userId, record)
            _rewardsMeta.value = _rewardsMeta.value.copy(
                feedback = "Consent withdrawn for ${record.fieldType.fieldLabel}. Processing paused."
            )
        }
    }

    fun deletePersonalInfoRecord(record: ConsentRecord) {
        viewModelScope.launch {
            rewardsRepository.deletePersonalInfoRecord(
                userId = effectiveRewardsUser()?.userId,
                consentId = record.consentId,
                fieldLabel = record.fieldType.fieldLabel
            )
            _rewardsMeta.value = _rewardsMeta.value.copy(
                feedback = "Permanently deleted ${record.fieldType.fieldLabel} (${record.consentId})."
            )
        }
    }

    fun runConnectivityCheck() {
        viewModelScope.launch {
            val check = rewardsRepository.runConnectivityCheck()
            _rewardsMeta.value = _rewardsMeta.value.copy(
                connectivityCheck = check,
                feedback = "Checked network: ${check.transportLabel} (${check.carrierDetected})."
            )
        }
    }

    fun savePayoutDestination(
        existingDestinationId: String?,
        methodType: PayoutMethodType,
        accountHolderName: String,
        bankAccountNumber: String,
        ifscCode: String,
        upiId: String,
        mobileNumber: String,
        kycAttested: Boolean,
        adultOrGuardianConfirmed: Boolean
    ) {
        viewModelScope.launch {
            val res = marketplaceRepository.savePayoutDestination(
                user = effectiveRewardsUser(),
                existingDestinationId = existingDestinationId,
                methodType = methodType,
                accountHolderName = accountHolderName,
                bankAccountNumber = bankAccountNumber,
                ifscCode = ifscCode,
                upiId = upiId,
                mobileNumber = mobileNumber,
                kycAttested = kycAttested,
                adultOrGuardianConfirmed = adultOrGuardianConfirmed
            )
            _rewardsMeta.value = _rewardsMeta.value.copy(
                feedback = res.fold(
                    onSuccess = {
                        val verb = if (existingDestinationId != null) "Updated" else "Saved"
                        "$verb ${it.maskedAccountOrUpi} • ${it.maskedUpiId} (${it.verificationStatus.label})."
                    },
                    onFailure = { it.message ?: "Could not save payout destination." }
                )
            )
        }
    }

    fun deletePayoutDestination(destinationId: String) {
        viewModelScope.launch {
            marketplaceRepository.removePayoutDestination(
                userId = effectiveRewardsUser()?.userId,
                destinationId = destinationId
            )
            _rewardsMeta.value = _rewardsMeta.value.copy(feedback = "Payout destination removed.")
        }
    }

    fun triggerRewardsSweepWithdrawal(destination: PayoutDestination?) {
        viewModelScope.launch {
            val res = rewardsRepository.triggerRewardsSweepWithdrawal(
                user = effectiveRewardsUser(),
                destination = destination
            )
            _rewardsMeta.value = _rewardsMeta.value.copy(
                feedback = res.fold(
                    onSuccess = { "Reward Sweep ${it.withdrawalId} (${it.status.label}): ${it.providerStatusMessage}" },
                    onFailure = { it.message ?: "Withdrawal blocked." }
                )
            )
        }
    }

    fun retryFailedWithdrawal(record: WithdrawalRecord) {
        viewModelScope.launch {
            val res = rewardsRepository.retryFailedRewardWithdrawal(
                user = effectiveRewardsUser(),
                failedRecord = record
            )
            _rewardsMeta.value = _rewardsMeta.value.copy(
                feedback = res.fold(
                    onSuccess = { "Safe Retry #${it.retryCount} (${it.status.label}): ${it.providerStatusMessage}" },
                    onFailure = { it.message ?: "Retry blocked." }
                )
            )
        }
    }

    fun reconcilePendingWithdrawals() {
        viewModelScope.launch {
            val res = marketplaceRepository.reconcilePendingWithdrawals(effectiveRewardsUser()?.userId)
            _rewardsMeta.value = _rewardsMeta.value.copy(
                feedback = res.fold(onSuccess = { it }, onFailure = { it.message ?: "Reconciliation unavailable." })
            )
        }
    }

    fun loadAdminDashboardSnapshot() {
        if (!isAdminVerified.value) {
            _adminError.value = "Restricted Access: Verified platform administrator Google Sign-In required."
            return
        }
        viewModelScope.launch {
            _adminLoading.value = true
            _adminError.value = null
            val res = firestoreCustomerRepo.fetchAdminGlobalSnapshot()
            _adminLoading.value = false
            res.fold(
                onSuccess = { _adminSnapshot.value = it },
                onFailure = { _adminError.value = it.localizedMessage ?: "Failed to load admin snapshot." }
            )
        }
    }

    fun submitSupportComplaint(
        category: SupportTicketCategory,
        relatedTxId: String?,
        subject: String,
        description: String
    ) {
        viewModelScope.launch {
            val res = marketplaceRepository.submitSupportComplaint(
                userId = effectiveRewardsUser()?.userId,
                category = category,
                relatedTxId = relatedTxId,
                subject = subject,
                description = description
            )
            _rewardsMeta.value = _rewardsMeta.value.copy(
                feedback = res.fold(
                    onSuccess = { "Ticket ${it.ticketId} recorded (${it.status.label})." },
                    onFailure = { it.message ?: "Could not submit ticket." }
                )
            )
        }
    }

    fun clearRewardsFeedback() {
        _rewardsMeta.value = _rewardsMeta.value.copy(feedback = null)
    }

    fun refreshBatterySnapshot() {
        _batterySnapshot.value = BatteryPerformanceMonitor.readSnapshot(getApplication(), settings.value)
    }

    // Overlay & Settings
    fun refreshOverlayPermission(context: Context) {
        val granted = OverlayPermissionHelper.hasOverlayPermission(context)
        if (!granted && overlayRunning.value) {
            ProtonOverlayService.stop(context)
        }
        val (nextState, action) = OverlayPermissionStateMachine.onReturnedFromSettings(
            current = _overlayUiState.value.copy(isOverlayRunning = overlayRunning.value && granted),
            actualPermissionGranted = granted
        )
        _overlayUiState.value = nextState
        if (action == OverlayPermissionStateMachine.Action.StartBubbleService && granted) {
            startOverlayIfPermitted(context)
        }
    }

    fun onOverlayToggleClicked(context: Context, openOverlaySettings: (Intent) -> Unit) {
        val granted = OverlayPermissionHelper.hasOverlayPermission(context)
        val (nextState, action) = OverlayPermissionStateMachine.onToggleClicked(
            current = _overlayUiState.value.copy(isOverlayRunning = overlayRunning.value),
            actualPermissionGranted = granted
        )
        _overlayUiState.value = nextState

        when (action) {
            OverlayPermissionStateMachine.Action.StopBubbleService -> stopOverlayBubble(context)
            OverlayPermissionStateMachine.Action.StartBubbleService -> startOverlayIfPermitted(context)
            OverlayPermissionStateMachine.Action.OpenOverlaySettings -> {
                val settingsIntent = OverlayPermissionHelper.buildManageOverlayIntent(context)
                if (settingsIntent != null) {
                    openOverlaySettings(settingsIntent)
                } else {
                    _overlayUiState.value = _overlayUiState.value.copy(
                        awaitingSettingsReturn = false,
                        showDeniedExplanation = true,
                        statusMessage = "Unable to open Android overlay settings screen on this device."
                    )
                }
            }
            OverlayPermissionStateMachine.Action.None -> Unit
        }
    }

    fun onReturnedFromOverlaySettings(context: Context) {
        refreshOverlayPermission(context)
    }

    fun stopOverlayBubble(context: Context) {
        ProtonOverlayService.stop(context)
        _overlayUiState.value = _overlayUiState.value.copy(
            isOverlayRunning = false,
            awaitingSettingsReturn = false,
            statusMessage = "Floating bubble stopped."
        )
    }

    fun dismissOverlayDeniedExplanation() {
        _overlayUiState.value = _overlayUiState.value.copy(showDeniedExplanation = false)
    }

    fun setAutoDetect(enabled: Boolean) = viewModelScope.launch { repository.setAutoDetect(enabled) }
    fun setManualLanguage(language: SupportedLanguage) = viewModelScope.launch { repository.setManualLanguage(language) }
    fun setPreferMaleVoice(enabled: Boolean) = viewModelScope.launch { repository.setPreferMaleVoice(enabled) }
    fun setVoiceOutputEnabled(enabled: Boolean) = viewModelScope.launch { repository.setVoiceOutputEnabled(enabled) }
    fun setLowDataMode(enabled: Boolean) = viewModelScope.launch { repository.setLowDataMode(enabled) }
    fun setLowRamOptimized(enabled: Boolean) = viewModelScope.launch { repository.setLowRamOptimized(enabled) }
    fun setDarkTheme(enabled: Boolean) = viewModelScope.launch { repository.setDarkTheme(enabled) }

    fun setFontPreset(preset: ProtonFontPreset) = viewModelScope.launch { repository.setFontPreset(preset) }
    fun setFontScale(scale: Float) = viewModelScope.launch { repository.setFontScale(scale) }
    fun setFontWeightMode(mode: ProtonFontWeightMode) = viewModelScope.launch { repository.setFontWeightMode(mode) }
    fun restoreDefaultAppearance() = viewModelScope.launch { repository.restoreDefaultAppearance() }

    fun setPerformanceProfile(profile: PerformanceProfile) = viewModelScope.launch { repository.setPerformanceProfile(profile) }
    fun setReducedMotion(enabled: Boolean) = viewModelScope.launch { repository.setReducedMotion(enabled) }
    fun setBubbleAnimationsEnabled(enabled: Boolean) = viewModelScope.launch { repository.setBubbleAnimationsEnabled(enabled) }
    fun setAutoLowBatteryOptimize(enabled: Boolean) = viewModelScope.launch { repository.setAutoLowBatteryOptimize(enabled) }
    fun setWakeWordListeningEnabled(enabled: Boolean) = viewModelScope.launch { repository.setWakeWordListeningEnabled(enabled) }

    private fun startOverlayIfPermitted(context: Context) {
        if (!OverlayPermissionHelper.hasOverlayPermission(context)) {
            _overlayUiState.value = _overlayUiState.value.copy(
                hasOverlayPermission = false,
                showDeniedExplanation = true,
                statusMessage = "Overlay permission is required before starting the floating bubble."
            )
            return
        }
        ProtonOverlayService.clearError()
        val started = ProtonOverlayService.start(context)
        if (!started) {
            _overlayUiState.value = _overlayUiState.value.copy(
                statusMessage = ProtonOverlayService.lastError.value
                    ?: "Unable to start floating bubble service."
            )
        }
    }

    override fun onCleared() {
        aiRequestJob?.cancel()
        marketRequestJob?.cancel()
        otpCountdownJob?.cancel()
        if (networkCallbackRegistered) {
            try {
                connectivityManager?.unregisterNetworkCallback(networkCallback)
            } catch (_: Exception) {
            }
            networkCallbackRegistered = false
        }
        ProtonOverlayService.onCoreStateRequested = null
        voiceManager.shutdown()
        super.onCleared()
    }
}
