package com.example.domain.performance

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import com.example.data.local.ProtonSettingsState

enum class PerformanceProfile(
    val id: String,
    val title: String,
    val summary: String
) {
    AUTO(
        id = "auto",
        title = "Auto Adaptive",
        summary = "Adapts animation FPS and background tasks to device RAM, OS power saver, and battery level."
    ),
    BATTERY_SAVER(
        id = "battery_saver",
        title = "Battery Saver",
        summary = "Lowers sphere FPS (~20 FPS), disables secondary glow passes, and restricts optional background fetches."
    ),
    BALANCED(
        id = "balanced",
        title = "Balanced (Recommended)",
        summary = "Smooth 40 FPS animations, responsive touch & AI streaming, optimal for Realme C53 & mid-range phones."
    ),
    PERFORMANCE(
        id = "performance",
        title = "Performance",
        summary = "Full 60 FPS Neural Core orbital physics and smooth flagship transitions."
    );

    companion object {
        fun fromId(id: String?): PerformanceProfile =
            entries.firstOrNull { it.id == id } ?: AUTO
    }
}

data class DeviceBatterySnapshot(
    val batteryPercent: Int,
    val isCharging: Boolean,
    val isOsPowerSaveEnabled: Boolean,
    val isLowRamDevice: Boolean,
    val totalRamMb: Long,
    val effectiveProfile: PerformanceProfile,
    val frameDelayMs: Long,
    val enableSecondaryOrbits: Boolean,
    val lowBatteryReductionActive: Boolean,
    val statusExplanation: String
)

object BatteryPerformanceMonitor {

    fun evaluateEffectiveProfile(
        selectedProfile: PerformanceProfile,
        batteryPercent: Int,
        isCharging: Boolean,
        isOsPowerSaveEnabled: Boolean,
        isLowRamDevice: Boolean,
        totalRamMb: Long,
        autoLowBatteryOptimize: Boolean,
        reducedMotion: Boolean
    ): PerformanceProfile {
        if (reducedMotion) return PerformanceProfile.BATTERY_SAVER
        if (selectedProfile != PerformanceProfile.AUTO) {
            if (autoLowBatteryOptimize && !isCharging && batteryPercent in 1..15) {
                return PerformanceProfile.BATTERY_SAVER
            }
            return selectedProfile
        }
        if (isOsPowerSaveEnabled) return PerformanceProfile.BATTERY_SAVER
        if (autoLowBatteryOptimize && !isCharging && batteryPercent in 1..20) {
            return PerformanceProfile.BATTERY_SAVER
        }
        if (isLowRamDevice || totalRamMb in 1..4096) {
            return PerformanceProfile.BALANCED
        }
        return if (totalRamMb >= 7500) PerformanceProfile.PERFORMANCE else PerformanceProfile.BALANCED
    }

    fun readSnapshot(
        context: Context,
        settings: ProtonSettingsState
    ): DeviceBatterySnapshot {
        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 85

        val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val isCharging = plugged > 0

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val osPowerSave = runCatching { powerManager?.isPowerSaveMode == true }.getOrDefault(false)

        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isLowRam = runCatching { activityManager?.isLowRamDevice == true }.getOrDefault(false)
        val memInfo = ActivityManager.MemoryInfo()
        val totalRamMb = runCatching {
            activityManager?.getMemoryInfo(memInfo)
            memInfo.totalMem / (1024L * 1024L)
        }.getOrDefault(4096L)

        val effective = evaluateEffectiveProfile(
            selectedProfile = settings.performanceProfile,
            batteryPercent = batteryPct,
            isCharging = isCharging,
            isOsPowerSaveEnabled = osPowerSave,
            isLowRamDevice = isLowRam,
            totalRamMb = totalRamMb,
            autoLowBatteryOptimize = settings.autoLowBatteryOptimize,
            reducedMotion = settings.reducedMotion
        )

        val lowBatteryActive = (settings.autoLowBatteryOptimize && !isCharging && batteryPct in 1..20) || osPowerSave
        val frameDelayMs = when {
            !settings.bubbleAnimationsEnabled || settings.reducedMotion -> 120L
            effective == PerformanceProfile.BATTERY_SAVER -> 48L
            effective == PerformanceProfile.BALANCED -> 25L
            else -> 16L
        }
        val secondaryOrbits = effective != PerformanceProfile.BATTERY_SAVER &&
            !settings.reducedMotion &&
            settings.bubbleAnimationsEnabled

        val explanation = when {
            settings.reducedMotion -> "Reduced-motion mode active: gentle core pulse only."
            osPowerSave -> "Android Battery Saver is ON — non-essential animations throttled."
            lowBatteryActive -> "Low battery ($batteryPct%) detected — automatically switched to Battery Saver."
            effective == PerformanceProfile.BATTERY_SAVER -> "Battery Saver active (~20 FPS sphere cap, reduced visual complexity)."
            effective == PerformanceProfile.BALANCED -> "Balanced adaptive mode (~40 FPS smooth draw, optimized for mid-range & Realme C53)."
            else -> "High Performance active (60 FPS orbital animation)."
        }

        return DeviceBatterySnapshot(
            batteryPercent = batteryPct,
            isCharging = isCharging,
            isOsPowerSaveEnabled = osPowerSave,
            isLowRamDevice = isLowRam,
            totalRamMb = totalRamMb,
            effectiveProfile = effective,
            frameDelayMs = frameDelayMs,
            enableSecondaryOrbits = secondaryOrbits,
            lowBatteryReductionActive = lowBatteryActive,
            statusExplanation = explanation
        )
    }
}
