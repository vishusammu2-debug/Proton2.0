package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.local.ChatMessageEntity
import com.example.data.local.LocalUserEntity
import com.example.data.local.PaperOrderEntity
import com.example.data.local.PaperPositionEntity
import com.example.data.local.ProtonDao
import com.example.data.local.ProtonDatabase
import com.example.data.local.ProtonPreferences
import com.example.data.local.ProtonSettingsState
import com.example.data.local.ReelEntity
import com.example.data.local.SavedNoteEntity
import com.example.data.local.SecurityCrypto
import com.example.data.local.UpiOrderEntity
import com.example.data.local.WatchlistEntity
import com.example.domain.model.ChatMessage
import com.example.domain.model.LocalUserAccount
import com.example.domain.model.PaperOrder
import com.example.domain.model.PaperPosition
import com.example.domain.model.PaymentOrderStatus
import com.example.domain.model.ReelItem
import com.example.domain.model.SavedNote
import com.example.domain.model.SupportedLanguage
import com.example.domain.model.UpiPaymentOrder
import com.example.domain.model.VerificationStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

class ProtonRepository(
    private val dao: ProtonDao,
    private val prefs: ProtonPreferences
) {
    constructor(context: Context) : this(
        dao = ProtonDatabase.getInstance(context).protonDao(),
        prefs = ProtonPreferences(context)
    )

    private val paperTradeMutex = Mutex()

    val settings: Flow<ProtonSettingsState> = prefs.settings

    val messages: Flow<List<ChatMessage>> = dao.observeMessages().map { list ->
        list.map { it.toDomain() }
    }

    val savedOfflineMessages: Flow<List<ChatMessage>> = dao.observeSavedOfflineMessages().map { list ->
        list.map { it.toDomain() }
    }

    val savedNotes: Flow<List<SavedNote>> = dao.observeSavedNotes().map { list ->
        list.map {
            SavedNote(
                id = it.id,
                title = it.title,
                content = it.content,
                languageId = it.languageId,
                category = it.category,
                timestampMs = it.timestampMs
            )
        }
    }

    val watchlist: Flow<List<WatchlistEntity>> = dao.observeWatchlist()

    val paperPositions: Flow<List<PaperPosition>> = dao.observePaperPositions().map { list ->
        list.map { PaperPosition(it.symbol, it.exchange, it.quantity, it.avgBuyPrice) }
    }

    val paperOrders: Flow<List<PaperOrder>> = dao.observePaperOrders().map { list ->
        list.map { PaperOrder(it.id, it.symbol, it.side, it.quantity, it.executionPrice, it.timestampMs) }
    }

    val reels: Flow<List<ReelItem>> = dao.observeReels().map { list ->
        list.map {
            ReelItem(
                id = it.id,
                title = it.title,
                description = it.description,
                sourceLabel = it.sourceLabel,
                videoUri = it.videoUri,
                isUserImported = it.isUserImported,
                isSavedOffline = it.isSavedOffline,
                durationLabel = it.durationLabel
            )
        }
    }

    val upiOrders: Flow<List<UpiPaymentOrder>> = dao.observeUpiOrders().map { list ->
        list.map {
            UpiPaymentOrder(
                orderId = it.orderId,
                beneficiaryUpiId = it.beneficiaryUpiId,
                amountInr = it.amountInr,
                durationMonths = it.durationMonths,
                status = PaymentOrderStatus.entries.firstOrNull { s -> s.name == it.status }
                    ?: PaymentOrderStatus.MERCHANT_VERIFICATION_REQUIRED,
                note = it.note,
                createdAtEpochMs = it.createdAtEpochMs
            )
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val activeUser: Flow<LocalUserAccount?> = prefs.settings.flatMapLatest { s ->
        val uid = s.activeUserId
        if (uid.isNullOrBlank()) flowOf(null)
        else dao.observeUser(uid).map { it?.toDomain() }
    }

    suspend fun seedDefaultsIfEmpty() = withContext(Dispatchers.IO) {
        if (dao.observeWatchlist().first().isEmpty()) {
            val defaults = listOf(
                WatchlistEntity("^NSEI", "NIFTY 50 Index", "NSE", System.currentTimeMillis()),
                WatchlistEntity("RELIANCE.NS", "Reliance Industries", "NSE", System.currentTimeMillis() + 1),
                WatchlistEntity("TCS.NS", "Tata Consultancy Services", "NSE", System.currentTimeMillis() + 2),
                WatchlistEntity("HDFCBANK.NS", "HDFC Bank", "NSE", System.currentTimeMillis() + 3)
            )
            defaults.forEach { dao.upsertWatchlist(it) }
        }
        if (dao.observeReels().first().isEmpty()) {
            // Authorized Google/Android public domain / CC-licensed educational streams
            val sampleReels = listOf(
                ReelEntity(
                    id = "cc_blender_bbb",
                    title = "Open Source Animation Showcase (CC-BY)",
                    description = "Authorized Creative Commons 3.0 stream (Blender Foundation). Import your own local videos using the + Import Video button.",
                    sourceLabel = "Blender Foundation • CC-BY 3.0",
                    videoUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4",
                    isUserImported = false,
                    isSavedOffline = false,
                    durationLabel = "0:15"
                ),
                ReelEntity(
                    id = "cc_for_bigger_escapes",
                    title = "Neural Visual Stream (Public Sample)",
                    description = "Authorized public sample video stream for testing low-data Reels playback on Realme C53.",
                    sourceLabel = "Google Media Samples • Authorized",
                    videoUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4",
                    isUserImported = false,
                    isSavedOffline = false,
                    durationLabel = "0:15"
                )
            )
            sampleReels.forEach { dao.insertReel(it) }
        }
    }

    // Chat & Notes
    suspend fun addMessage(message: ChatMessage): Long {
        return dao.insertMessage(message.toEntity())
    }

    suspend fun toggleMessageOffline(id: Long, saved: Boolean) {
        dao.setMessageSavedOffline(id, saved)
    }

    suspend fun clearConversation(keepSavedOffline: Boolean = true) {
        if (keepSavedOffline) dao.clearUnsavedMessages() else dao.clearAllMessages()
    }

    suspend fun saveNote(title: String, content: String, languageId: String, category: String) {
        dao.insertNote(
            SavedNoteEntity(
                title = title.take(80),
                content = content,
                languageId = languageId,
                category = category,
                timestampMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteNote(id: Long) = dao.deleteNote(id)

    // Watchlist & Paper Trading
    suspend fun addWatchlistSymbol(symbol: String, name: String, exchange: String) {
        dao.upsertWatchlist(WatchlistEntity(symbol, name, exchange, System.currentTimeMillis()))
    }

    suspend fun removeWatchlistSymbol(symbol: String) = dao.removeWatchlist(symbol)

    suspend fun executePaperTrade(
        symbol: String,
        exchange: String,
        side: String,
        quantity: Int,
        price: Double
    ): Result<String> = paperTradeMutex.withLock {
        val normalizedSide = side.trim().uppercase()
        if (normalizedSide != "BUY" && normalizedSide != "SELL") {
            return@withLock Result.failure(IllegalArgumentException("Order side must be BUY or SELL."))
        }
        if (quantity <= 0 || !price.isFinite() || price <= 0.0) {
            return@withLock Result.failure(IllegalArgumentException("Quantity and price must be positive."))
        }
        val orderValue = quantity.toDouble() * price
        if (!orderValue.isFinite() || orderValue <= 0.0) {
            return@withLock Result.failure(IllegalArgumentException("Order total exceeds valid bounds."))
        }
        val currentCash = prefs.settings.first().paperCashBalance
        val existing = dao.observePaperPositions().first().firstOrNull { it.symbol == symbol }

        if (normalizedSide == "BUY") {
            if (orderValue > currentCash) {
                return@withLock Result.failure(IllegalStateException("Insufficient virtual balance (₹${"%.2f".format(currentCash)})."))
            }
            val newQty = (existing?.quantity ?: 0) + quantity
            val newAvg = if (existing == null) price else {
                ((existing.quantity * existing.avgBuyPrice) + orderValue) / newQty
            }
            dao.upsertPaperPosition(PaperPositionEntity(symbol, exchange, newQty, newAvg))
            prefs.setPaperCashBalance(currentCash - orderValue)
        } else {
            if (existing == null || existing.quantity < quantity) {
                return@withLock Result.failure(IllegalStateException("Insufficient virtual shares of $symbol to sell."))
            }
            val remaining = existing.quantity - quantity
            if (remaining == 0) dao.deletePaperPosition(symbol)
            else dao.upsertPaperPosition(existing.copy(quantity = remaining))
            prefs.setPaperCashBalance(currentCash + orderValue)
        }

        dao.insertPaperOrder(
            PaperOrderEntity(
                symbol = symbol,
                side = normalizedSide,
                quantity = quantity,
                executionPrice = price,
                timestampMs = System.currentTimeMillis()
            )
        )
        Result.success("Virtual $normalizedSide order executed: $quantity × $symbol @ ₹${"%.2f".format(price)}")
    }

    suspend fun resetPaperPortfolio() = paperTradeMutex.withLock {
        dao.clearPaperPositions()
        dao.clearPaperOrders()
        prefs.setPaperCashBalance(100_000.0)
    }

    // Reels
    suspend fun importUserVideo(uri: Uri, title: String, description: String) {
        val id = "user_${UUID.randomUUID().toString().take(8)}"
        dao.insertReel(
            ReelEntity(
                id = id,
                title = title.ifBlank { "Imported Local Video" },
                description = description.ifBlank { "User-selected local video via Android Photo Picker." },
                sourceLabel = "User Imported • Offline Ready",
                videoUri = uri.toString(),
                isUserImported = true,
                isSavedOffline = true,
                durationLabel = "LOCAL"
            )
        )
    }

    suspend fun setReelOffline(id: String, saved: Boolean) = dao.setReelSavedOffline(id, saved)

    suspend fun deleteReel(id: String) = dao.deleteReel(id)

    // Account Registration & Session (honest local-only mode when backend auth is unprovisioned)
    suspend fun registerLocalAccount(
        fullName: String,
        email: String,
        phone: String,
        password: String
    ): Result<LocalUserAccount> = withContext(Dispatchers.Default) {
        val trimmedEmail = email.trim().lowercase()
        val existing = dao.findUserByEmail(trimmedEmail)
        if (existing != null) {
            return@withContext Result.failure(IllegalStateException("An account with $trimmedEmail already exists."))
        }
        val salt = SecurityCrypto.generateSaltBase64()
        val hash = SecurityCrypto.hashPassword(password, salt)
        val now = System.currentTimeMillis()
        val thirtyDaysMs = 30L * 24L * 60L * 60L * 1000L
        val user = LocalUserEntity(
            userId = "usr_${UUID.randomUUID().toString().take(12)}",
            fullName = fullName.trim(),
            email = trimmedEmail,
            phone = phone.trim(),
            passwordHash = hash,
            passwordSalt = salt,
            emailVerified = false, // NEVER mark verified without backend auth service confirmation
            phoneVerified = false,
            verificationStatus = VerificationStatus.UNVERIFIED_BACKEND_REQUIRED.name,
            trialStartEpochMs = now,
            trialExpiryEpochMs = now + thirtyDaysMs,
            premiumActive = false,
            premiumExpiryEpochMs = null,
            createdAtEpochMs = now
        )
        dao.upsertUser(user)
        prefs.setActiveUserId(user.userId)
        Result.success(user.toDomain())
    }

    suspend fun loginLocalAccount(email: String, password: String): Result<LocalUserAccount> = withContext(Dispatchers.Default) {
        val user = dao.findUserByEmail(email.trim().lowercase())
            ?: return@withContext Result.failure(IllegalStateException("Account not found for that email."))
        if (!SecurityCrypto.verifyPassword(password, user.passwordSalt, user.passwordHash)) {
            return@withContext Result.failure(IllegalArgumentException("Incorrect password."))
        }
        prefs.setActiveUserId(user.userId)
        Result.success(user.toDomain())
    }

    suspend fun updatePassword(email: String, newPassword: String): Result<Unit> = withContext(Dispatchers.Default) {
        val user = dao.findUserByEmail(email.trim().lowercase())
            ?: return@withContext Result.failure(IllegalStateException("No account registered with that email."))
        val salt = SecurityCrypto.generateSaltBase64()
        val hash = SecurityCrypto.hashPassword(newPassword, salt)
        dao.upsertUser(user.copy(passwordHash = hash, passwordSalt = salt))
        Result.success(Unit)
    }

    suspend fun changeActivePassword(
        currentPassword: String,
        newPassword: String
    ): Result<Unit> = withContext(Dispatchers.Default) {
        val uid = prefs.settings.first().activeUserId
            ?: return@withContext Result.failure(IllegalStateException("No active session."))
        val user = dao.getUserById(uid)
            ?: return@withContext Result.failure(IllegalStateException("Account not found."))
        if (!SecurityCrypto.verifyPassword(currentPassword, user.passwordSalt, user.passwordHash)) {
            return@withContext Result.failure(IllegalArgumentException("Current password is incorrect."))
        }
        val salt = SecurityCrypto.generateSaltBase64()
        val hash = SecurityCrypto.hashPassword(newPassword, salt)
        dao.upsertUser(user.copy(passwordHash = hash, passwordSalt = salt))
        Result.success(Unit)
    }

    suspend fun updateActiveProfile(
        fullName: String,
        phone: String
    ): Result<LocalUserAccount> = withContext(Dispatchers.IO) {
        val uid = prefs.settings.first().activeUserId
            ?: return@withContext Result.failure(IllegalStateException("No active session."))
        val user = dao.getUserById(uid)
            ?: return@withContext Result.failure(IllegalStateException("Account not found."))
        val updated = user.copy(
            fullName = fullName.trim(),
            phone = phone.trim()
        )
        dao.upsertUser(updated)
        Result.success(updated.toDomain())
    }

    suspend fun logout() {
        prefs.setActiveUserId(null)
    }

    suspend fun deleteActiveAccount(): Result<Unit> {
        val uid = prefs.settings.first().activeUserId
            ?: return Result.failure(IllegalStateException("No active session."))
        val existing = dao.getUserById(uid)
        if (existing != null) {
            dao.upsertUser(
                existing.copy(
                    fullName = "Anonymized Customer",
                    email = "closed_$uid@redacted.local",
                    phone = "REDACTED",
                    verificationStatus = "ANONYMIZED_CLOSED"
                )
            )
        }
        dao.clearAllMessages()
        dao.clearUpiOrders()
        prefs.setActiveUserId(null)
        return Result.success(Unit)
    }

    // UPI Order Logging (NEVER activates Premium without backend verification)
    suspend fun createPendingUpiOrder(beneficiaryUpiId: String): UpiPaymentOrder {
        val orderId = "PROTON-${System.currentTimeMillis().toString().takeLast(6)}-${UUID.randomUUID().toString().take(4).uppercase()}"
        val entity = UpiOrderEntity(
            orderId = orderId,
            beneficiaryUpiId = beneficiaryUpiId,
            amountInr = 5,
            durationMonths = 6,
            status = PaymentOrderStatus.MERCHANT_VERIFICATION_REQUIRED.name,
            note = "Beneficiary unverified for commercial merchant settlement; backend webhook verification required before activating Premium.",
            createdAtEpochMs = System.currentTimeMillis()
        )
        dao.insertUpiOrder(entity)
        return UpiPaymentOrder(
            orderId = entity.orderId,
            beneficiaryUpiId = entity.beneficiaryUpiId,
            amountInr = entity.amountInr,
            durationMonths = entity.durationMonths,
            status = PaymentOrderStatus.MERCHANT_VERIFICATION_REQUIRED,
            note = entity.note,
            createdAtEpochMs = entity.createdAtEpochMs
        )
    }

    // Settings writers
    suspend fun setAutoDetect(enabled: Boolean) = prefs.setAutoDetect(enabled)
    suspend fun setManualLanguage(language: SupportedLanguage) = prefs.setManualLanguage(language)
    suspend fun setPreferMaleVoice(enabled: Boolean) = prefs.setPreferMaleVoice(enabled)
    suspend fun setVoiceOutputEnabled(enabled: Boolean) = prefs.setVoiceOutputEnabled(enabled)
    suspend fun setLowDataMode(enabled: Boolean) = prefs.setLowDataMode(enabled)
    suspend fun setLowRamOptimized(enabled: Boolean) = prefs.setLowRamOptimized(enabled)
    suspend fun setDarkTheme(enabled: Boolean) = prefs.setDarkTheme(enabled)

    suspend fun setFontPreset(preset: com.example.ui.theme.ProtonFontPreset) = prefs.setFontPreset(preset)
    suspend fun setFontScale(scale: Float) = prefs.setFontScale(scale)
    suspend fun setFontWeightMode(mode: com.example.ui.theme.ProtonFontWeightMode) = prefs.setFontWeightMode(mode)
    suspend fun restoreDefaultAppearance() = prefs.restoreDefaultAppearance()

    suspend fun setPerformanceProfile(profile: com.example.domain.performance.PerformanceProfile) =
        prefs.setPerformanceProfile(profile)
    suspend fun setReducedMotion(enabled: Boolean) = prefs.setReducedMotion(enabled)
    suspend fun setBubbleAnimationsEnabled(enabled: Boolean) = prefs.setBubbleAnimationsEnabled(enabled)
    suspend fun setAutoLowBatteryOptimize(enabled: Boolean) = prefs.setAutoLowBatteryOptimize(enabled)
    suspend fun setWakeWordListeningEnabled(enabled: Boolean) = prefs.setWakeWordListeningEnabled(enabled)

    private fun ChatMessageEntity.toDomain(): ChatMessage = ChatMessage(
        id = id,
        conversationId = conversationId,
        role = role,
        content = content,
        detectedLanguage = SupportedLanguage.fromId(detectedLanguageId),
        secondaryLanguage = secondaryLanguageId?.let { SupportedLanguage.fromId(it) },
        isMixedLanguage = isMixedLanguage,
        confidence = confidence,
        needsClarification = needsClarification,
        actionNote = actionNote,
        isSavedOffline = isSavedOffline,
        timestampMs = timestampMs
    )

    private fun ChatMessage.toEntity(): ChatMessageEntity = ChatMessageEntity(
        id = id,
        conversationId = conversationId,
        role = role,
        content = content,
        detectedLanguageId = detectedLanguage.id,
        secondaryLanguageId = secondaryLanguage?.id,
        isMixedLanguage = isMixedLanguage,
        confidence = confidence,
        needsClarification = needsClarification,
        actionNote = actionNote,
        isSavedOffline = isSavedOffline,
        timestampMs = timestampMs
    )

    private fun LocalUserEntity.toDomain(): LocalUserAccount = LocalUserAccount(
        userId = userId,
        fullName = fullName,
        email = email,
        phone = phone,
        passwordHash = passwordHash,
        passwordSalt = passwordSalt,
        emailVerified = emailVerified,
        phoneVerified = phoneVerified,
        verificationStatus = verificationStatus,
        trialStartEpochMs = trialStartEpochMs,
        trialExpiryEpochMs = trialExpiryEpochMs,
        premiumActive = premiumActive,
        premiumExpiryEpochMs = premiumExpiryEpochMs,
        createdAtEpochMs = createdAtEpochMs
    )
}
