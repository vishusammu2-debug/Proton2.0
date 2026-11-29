package com.example.overlay

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

data class OverlayUiState(
    val hasOverlayPermission: Boolean = false,
    val isOverlayRunning: Boolean = false,
    val awaitingSettingsReturn: Boolean = false,
    val showDeniedExplanation: Boolean = false,
    val statusMessage: String? = null
)

/**
 * Pure state-transition logic for overlay permission & floating bubble activation.
 * Guarantees we never pretend permission is granted and never auto-loop Settings.
 */
object OverlayPermissionStateMachine {

    sealed interface Action {
        data object StartBubbleService : Action
        data object StopBubbleService : Action
        data object OpenOverlaySettings : Action
        data object None : Action
    }

    fun onToggleClicked(
        current: OverlayUiState,
        actualPermissionGranted: Boolean
    ): Pair<OverlayUiState, Action> {
        if (current.isOverlayRunning) {
            return current.copy(
                hasOverlayPermission = actualPermissionGranted,
                showDeniedExplanation = false,
                statusMessage = "Floating bubble stopped."
            ) to Action.StopBubbleService
        }

        if (actualPermissionGranted) {
            return current.copy(
                hasOverlayPermission = true,
                awaitingSettingsReturn = false,
                showDeniedExplanation = false,
                statusMessage = null
            ) to Action.StartBubbleService
        }

        // Permission is missing -> ask user once via ACTION_MANAGE_OVERLAY_PERMISSION
        return current.copy(
            hasOverlayPermission = false,
            awaitingSettingsReturn = true,
            showDeniedExplanation = false,
            statusMessage = "Opening Android Display over other apps settings..."
        ) to Action.OpenOverlaySettings
    }

    fun onReturnedFromSettings(
        current: OverlayUiState,
        actualPermissionGranted: Boolean
    ): Pair<OverlayUiState, Action> {
        // Clear awaitingSettingsReturn immediately so Settings is NEVER reopened automatically
        if (actualPermissionGranted) {
            val shouldStart = current.awaitingSettingsReturn && !current.isOverlayRunning
            val updatedMessage = when {
                current.awaitingSettingsReturn || current.showDeniedExplanation ->
                    "Overlay permission granted."
                else -> current.statusMessage
            }
            return current.copy(
                hasOverlayPermission = true,
                awaitingSettingsReturn = false,
                showDeniedExplanation = false,
                statusMessage = updatedMessage
            ) to if (shouldStart) Action.StartBubbleService else Action.None
        }

        val wasDeniedAfterPrompt = current.awaitingSettingsReturn || current.showDeniedExplanation
        return current.copy(
            hasOverlayPermission = false,
            awaitingSettingsReturn = false,
            showDeniedExplanation = wasDeniedAfterPrompt,
            statusMessage = if (wasDeniedAfterPrompt) {
                "Overlay permission denied. Enable 'Display over other apps' for PROTON 2.0 and tap Retry."
            } else {
                current.statusMessage
            }
        ) to Action.None
    }
}

object OverlayPermissionHelper {

    fun hasOverlayPermission(context: Context): Boolean {
        return Settings.canDrawOverlays(context)
    }

    fun buildOverlayPackageUri(packageName: String): Uri {
        return Uri.fromParts("package", packageName, null)
    }

    fun buildManageOverlayIntent(context: Context): Intent? {
        val pm = context.packageManager
        val packageSpecific = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            buildOverlayPackageUri(context.packageName)
        )
        if (packageSpecific.resolveActivity(pm) != null) {
            return packageSpecific
        }
        val generic = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
        return if (generic.resolveActivity(pm) != null) generic else null
    }
}
