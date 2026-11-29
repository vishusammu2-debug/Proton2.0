package com.example.control

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.MediaStore
import android.provider.Settings

data class PhoneActionIntent(
    val actionId: String,
    val displayTitle: String,
    val targetAppName: String,
    val packageCandidates: List<String> = emptyList(),
    val requiresConfirmation: Boolean = true,
    val systemAction: String? = null
)

data class PhoneActionResult(
    val success: Boolean,
    val message: String
)

data class InstalledAppSummary(
    val appName: String,
    val packageName: String
)

/**
 * Local Android Action Router using PackageManager and verified launch Intents.
 * Never claims success when an app is missing or an Intent cannot be resolved.
 */
object PhoneActionRouter {

    private val knownApps = listOf(
        PhoneActionIntent(
            actionId = "open_youtube",
            displayTitle = "Open YouTube",
            targetAppName = "YouTube",
            packageCandidates = listOf("com.google.android.youtube"),
            requiresConfirmation = false
        ),
        PhoneActionIntent(
            actionId = "open_whatsapp",
            displayTitle = "Open WhatsApp",
            targetAppName = "WhatsApp",
            packageCandidates = listOf("com.whatsapp", "com.whatsapp.w4b"),
            requiresConfirmation = false
        ),
        PhoneActionIntent(
            actionId = "open_chrome",
            displayTitle = "Open Chrome",
            targetAppName = "Chrome",
            packageCandidates = listOf("com.android.chrome"),
            requiresConfirmation = false
        ),
        PhoneActionIntent(
            actionId = "open_camera",
            displayTitle = "Open Camera",
            targetAppName = "Camera",
            requiresConfirmation = true,
            systemAction = MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA
        ),
        PhoneActionIntent(
            actionId = "open_calculator",
            displayTitle = "Open Calculator",
            targetAppName = "Calculator",
            packageCandidates = listOf(
                "com.google.android.calculator",
                "com.android.calculator2",
                "com.coloros.calculator",
                "com.oneplus.calculator"
            ),
            requiresConfirmation = false
        ),
        PhoneActionIntent(
            actionId = "open_settings",
            displayTitle = "Open Android Settings",
            targetAppName = "Settings",
            requiresConfirmation = true,
            systemAction = Settings.ACTION_SETTINGS
        )
    )

    fun parseCommand(rawText: String): PhoneActionIntent? {
        val lower = rawText.lowercase().trim()
        val openVerbs = listOf("open ", "launch ", "start ", "ತೆರೆ", "खोलो", "ओपन ")
        val hasOpenIntent = openVerbs.any { lower.contains(it) }
        if (!hasOpenIntent) return null

        knownApps.firstOrNull { app ->
            lower.contains(app.targetAppName.lowercase()) ||
                (app.actionId == "open_settings" && lower.contains("setting"))
        }?.let { return it }

        // Generic "open <app>" command
        val afterOpen = lower.substringAfter("open ", "").trim()
            .ifBlank { lower.substringAfter("launch ", "").trim() }
        if (afterOpen.isNotBlank()) {
            return PhoneActionIntent(
                actionId = "open_generic_${afterOpen.take(24)}",
                displayTitle = "Open ${afterOpen.replaceFirstChar { it.uppercase() }}",
                targetAppName = afterOpen,
                requiresConfirmation = true
            )
        }
        return null
    }

    fun getSupportedKnownApps(context: Context): List<Pair<PhoneActionIntent, Boolean>> {
        val pm = context.packageManager
        return knownApps.map { spec ->
            val installed = isActionSupported(pm, spec)
            spec to installed
        }
    }

    fun queryLaunchableApps(context: Context, limit: Int = 24): List<InstalledAppSummary> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(mainIntent, 0)
        return resolved
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                val label = info.loadLabel(pm).toString()
                InstalledAppSummary(appName = label, packageName = pkg)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.appName.lowercase() }
            .take(limit)
    }

    fun execute(context: Context, action: PhoneActionIntent): PhoneActionResult {
        val pm = context.packageManager
        return try {
            // 1. System Intent actions (Settings, Camera)
            if (action.systemAction != null) {
                val intent = Intent(action.systemAction).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (intent.resolveActivity(pm) != null) {
                    context.startActivity(intent)
                    return PhoneActionResult(true, "Launched ${action.targetAppName} via system Intent.")
                }
                return PhoneActionResult(false, "${action.targetAppName} handler is unavailable on this device.")
            }

            // 2. Known package candidates
            for (pkg in action.packageCandidates) {
                val launchIntent = pm.getLaunchIntentForPackage(pkg)
                if (launchIntent != null) {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launchIntent)
                    return PhoneActionResult(true, "Launched ${action.targetAppName} ($pkg).")
                }
            }

            // 3. Fallback search across installed launcher apps by label
            val installedMatch = queryLaunchableApps(context, limit = 100)
                .firstOrNull { it.appName.equals(action.targetAppName, ignoreCase = true) ||
                    it.appName.contains(action.targetAppName, ignoreCase = true) }
            if (installedMatch != null) {
                val launchIntent = pm.getLaunchIntentForPackage(installedMatch.packageName)
                if (launchIntent != null) {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launchIntent)
                    return PhoneActionResult(
                        true,
                        "Launched ${installedMatch.appName} (${installedMatch.packageName})."
                    )
                }
            }

            PhoneActionResult(
                false,
                "${action.targetAppName} is not installed or cannot be launched on this device."
            )
        } catch (e: SecurityException) {
            PhoneActionResult(false, "Permission denied launching ${action.targetAppName}: ${e.localizedMessage}")
        } catch (e: Exception) {
            PhoneActionResult(false, "Failed to launch ${action.targetAppName}: ${e.localizedMessage}")
        }
    }

    private fun isActionSupported(pm: PackageManager, spec: PhoneActionIntent): Boolean {
        if (spec.systemAction != null) {
            return Intent(spec.systemAction).resolveActivity(pm) != null
        }
        return spec.packageCandidates.any { pm.getLaunchIntentForPackage(it) != null }
    }
}
