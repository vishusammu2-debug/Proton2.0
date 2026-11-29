package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.SupportedLanguage
import com.example.domain.performance.PerformanceProfile
import com.example.ui.theme.ProtonFontPreset
import com.example.ui.theme.ProtonFontWeightMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.protonDataStore by preferencesDataStore(name = "proton_settings")

data class ProtonSettingsState(
    val autoDetectLanguage: Boolean = true,
    val manualLanguage: SupportedLanguage = SupportedLanguage.ENGLISH,
    val preferMaleVoice: Boolean = true,
    val voiceOutputEnabled: Boolean = true,
    val lowDataMode: Boolean = false,
    val lowRamOptimized: Boolean = true,
    val darkTheme: Boolean = true,
    val activeUserId: String? = null,
    val paperCashBalance: Double = 100_000.0,
    val fontPreset: ProtonFontPreset = ProtonFontPreset.MIXED_LUXURY,
    val fontScale: Float = 1.0f,
    val fontWeightMode: ProtonFontWeightMode = ProtonFontWeightMode.DEFAULT,
    val performanceProfile: PerformanceProfile = PerformanceProfile.AUTO,
    val reducedMotion: Boolean = false,
    val bubbleAnimationsEnabled: Boolean = true,
    val autoLowBatteryOptimize: Boolean = true,
    val wakeWordListeningEnabled: Boolean = false
)

class ProtonPreferences(private val context: Context) {

    private object Keys {
        val AUTO_DETECT = booleanPreferencesKey("auto_detect_language")
        val MANUAL_LANG = stringPreferencesKey("manual_language_id")
        val MALE_VOICE = booleanPreferencesKey("prefer_male_voice")
        val VOICE_OUTPUT = booleanPreferencesKey("voice_output_enabled")
        val LOW_DATA = booleanPreferencesKey("low_data_mode")
        val LOW_RAM = booleanPreferencesKey("low_ram_optimized")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val ACTIVE_USER_ID = stringPreferencesKey("active_user_id")
        val PAPER_CASH = doublePreferencesKey("paper_cash_balance")
        val FONT_PRESET = stringPreferencesKey("font_preset")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val FONT_WEIGHT_MODE = stringPreferencesKey("font_weight_mode")
        val PERFORMANCE_PROFILE = stringPreferencesKey("performance_profile")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val BUBBLE_ANIMATIONS = booleanPreferencesKey("bubble_animations_enabled")
        val AUTO_LOW_BATTERY = booleanPreferencesKey("auto_low_battery_optimize")
        val WAKE_WORD_LISTENING = booleanPreferencesKey("wake_word_listening_enabled")
    }

    val settings: Flow<ProtonSettingsState> = context.protonDataStore.data.map { prefs ->
        ProtonSettingsState(
            autoDetectLanguage = prefs[Keys.AUTO_DETECT] ?: true,
            manualLanguage = SupportedLanguage.fromId(prefs[Keys.MANUAL_LANG]),
            preferMaleVoice = prefs[Keys.MALE_VOICE] ?: true,
            voiceOutputEnabled = prefs[Keys.VOICE_OUTPUT] ?: true,
            lowDataMode = prefs[Keys.LOW_DATA] ?: false,
            lowRamOptimized = prefs[Keys.LOW_RAM] ?: true,
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            activeUserId = prefs[Keys.ACTIVE_USER_ID],
            paperCashBalance = prefs[Keys.PAPER_CASH] ?: 100_000.0,
            fontPreset = ProtonFontPreset.fromId(prefs[Keys.FONT_PRESET]),
            fontScale = (prefs[Keys.FONT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.30f),
            fontWeightMode = ProtonFontWeightMode.fromId(prefs[Keys.FONT_WEIGHT_MODE]),
            performanceProfile = PerformanceProfile.fromId(prefs[Keys.PERFORMANCE_PROFILE]),
            reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false,
            bubbleAnimationsEnabled = prefs[Keys.BUBBLE_ANIMATIONS] ?: true,
            autoLowBatteryOptimize = prefs[Keys.AUTO_LOW_BATTERY] ?: true,
            wakeWordListeningEnabled = prefs[Keys.WAKE_WORD_LISTENING] ?: false
        )
    }

    suspend fun setAutoDetect(enabled: Boolean) {
        context.protonDataStore.edit { it[Keys.AUTO_DETECT] = enabled }
    }

    suspend fun setManualLanguage(language: SupportedLanguage) {
        context.protonDataStore.edit { it[Keys.MANUAL_LANG] = language.id }
    }

    suspend fun setPreferMaleVoice(enabled: Boolean) {
        context.protonDataStore.edit { it[Keys.MALE_VOICE] = enabled }
    }

    suspend fun setVoiceOutputEnabled(enabled: Boolean) {
        context.protonDataStore.edit { it[Keys.VOICE_OUTPUT] = enabled }
    }

    suspend fun setLowDataMode(enabled: Boolean) {
        context.protonDataStore.edit { it[Keys.LOW_DATA] = enabled }
    }

    suspend fun setLowRamOptimized(enabled: Boolean) {
        context.protonDataStore.edit { it[Keys.LOW_RAM] = enabled }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.protonDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setActiveUserId(userId: String?) {
        context.protonDataStore.edit {
            if (userId == null) it.remove(Keys.ACTIVE_USER_ID)
            else it[Keys.ACTIVE_USER_ID] = userId
        }
    }

    suspend fun setPaperCashBalance(balance: Double) {
        context.protonDataStore.edit { it[Keys.PAPER_CASH] = balance }
    }

    suspend fun setFontPreset(preset: ProtonFontPreset) {
        context.protonDataStore.edit { it[Keys.FONT_PRESET] = preset.id }
    }

    suspend fun setFontScale(scale: Float) {
        context.protonDataStore.edit { it[Keys.FONT_SCALE] = scale.coerceIn(0.85f, 1.30f) }
    }

    suspend fun setFontWeightMode(mode: ProtonFontWeightMode) {
        context.protonDataStore.edit { it[Keys.FONT_WEIGHT_MODE] = mode.id }
    }

    suspend fun restoreDefaultAppearance() {
        context.protonDataStore.edit {
            it[Keys.FONT_PRESET] = ProtonFontPreset.MIXED_LUXURY.id
            it[Keys.FONT_SCALE] = 1.0f
            it[Keys.FONT_WEIGHT_MODE] = ProtonFontWeightMode.DEFAULT.id
        }
    }

    suspend fun setPerformanceProfile(profile: PerformanceProfile) {
        context.protonDataStore.edit { it[Keys.PERFORMANCE_PROFILE] = profile.id }
    }

    suspend fun setReducedMotion(enabled: Boolean) {
        context.protonDataStore.edit { it[Keys.REDUCED_MOTION] = enabled }
    }

    suspend fun setBubbleAnimationsEnabled(enabled: Boolean) {
        context.protonDataStore.edit { it[Keys.BUBBLE_ANIMATIONS] = enabled }
    }

    suspend fun setAutoLowBatteryOptimize(enabled: Boolean) {
        context.protonDataStore.edit { it[Keys.AUTO_LOW_BATTERY] = enabled }
    }

    suspend fun setWakeWordListeningEnabled(enabled: Boolean) {
        context.protonDataStore.edit { it[Keys.WAKE_WORD_LISTENING] = enabled }
    }
}
