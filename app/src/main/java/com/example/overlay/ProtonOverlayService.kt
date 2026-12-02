package com.example.overlay

import android.annotation.SuppressLint
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Choreographer
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.toColorInt
import androidx.core.graphics.withRotation
import androidx.core.graphics.withTranslation
import com.example.BuildConfig
import com.example.MainActivity
import com.example.R
import com.example.domain.model.NeuralCoreState
import com.example.domain.performance.PerformanceProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

class ProtonOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var sphereView: Proton3DSphereView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var controlsView: View? = null
    private var systemReceiverRegistered = false

    private var cachedScreenW: Int = 0
    private var cachedScreenH: Int = 0
    private var cachedBubbleSizePx: Int = 0
    private var cachedOrbitronTypeface: Typeface? = null
    private var cachedManropeTypeface: Typeface? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val systemStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> sphereView?.setScreenActive(false)
                Intent.ACTION_SCREEN_ON -> sphereView?.setScreenActive(true)
                Intent.ACTION_BATTERY_LOW -> sphereView?.setLowPowerMode(true)
                Intent.ACTION_BATTERY_OKAY -> updatePowerModeFromSystem()
                PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> updatePowerModeFromSystem()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        registerSystemReceiver()
        serviceScope.launch {
            coreState.collect { state ->
                sphereView?.setCoreState(state)
            }
        }
        serviceScope.launch {
            appInForeground.collect { inFg ->
                sphereView?.setAppInForeground(inFg)
            }
        }
        serviceScope.launch {
            animationsEnabled.collect { enabled ->
                sphereView?.setAnimationsEnabled(enabled)
            }
        }
        serviceScope.launch {
            reducedMotion.collect { reduced ->
                sphereView?.setReducedMotion(reduced)
            }
        }
        serviceScope.launch {
            performanceProfile.collect { profile ->
                sphereView?.setPerformanceProfile(profile)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopOverlayAndSelf(errorMessage = null)
            return START_NOT_STICKY
        }

        // Never pretend permission was granted — abort immediately if missing
        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "Overlay permission missing when service started.")
            stopOverlayAndSelf("Overlay permission (SYSTEM_ALERT_WINDOW) is not granted.")
            return START_NOT_STICKY
        }

        createNotificationChannel()
        try {
            val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), fgType)
        } catch (e: Exception) {
            val msg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                e is ForegroundServiceStartNotAllowedException
            ) {
                "Android 15 blocked starting foreground overlay from background. Open PROTON 2.0 to start."
            } else {
                "Unable to start overlay foreground notification: ${e.localizedMessage}"
            }
            Log.e(TAG, msg, e)
            stopOverlayAndSelf(msg)
            return START_NOT_STICKY
        }

        if (sphereView == null) {
            val attached = attachFloatingBubble()
            if (!attached) {
                stopOverlayAndSelf("WindowManager rejected overlay attachment.")
                return START_NOT_STICKY
            }
        }
        updatePowerModeFromSystem()

        _lastError.value = null
        _isRunning.value = true
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        refreshCachedScreenMetrics()
        val view = sphereView ?: return
        val params = bubbleParams ?: return
        val maxX = (cachedScreenW - cachedBubbleSizePx).coerceAtLeast(0)
        val maxY = (cachedScreenH - cachedBubbleSizePx).coerceAtLeast(0)
        val clampedX = params.x.coerceIn(0, maxX)
        val clampedY = params.y.coerceIn(0, maxY)
        if (clampedX != params.x || clampedY != params.y) {
            params.x = clampedX
            params.y = clampedY
            lastBubbleX = clampedX
            lastBubbleY = clampedY
            if (view.isAttachedToWindow) {
                try {
                    windowManager?.updateViewLayout(view, params)
                } catch (_: IllegalArgumentException) {
                }
            }
        }
    }

    override fun onDestroy() {
        _isRunning.value = false
        mainHandler.removeCallbacksAndMessages(null)
        unregisterSystemReceiver()
        detachControlsPopup()
        detachFloatingBubble()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun updatePowerModeFromSystem() {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isPowerSave = pm?.isPowerSaveMode == true
        val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 100
        val lowBattery = pct in 1..18
        sphereView?.setLowPowerMode(isPowerSave || lowBattery)
    }

    private fun refreshCachedScreenMetrics() {
        val wm = windowManager ?: (getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.also {
            windowManager = it
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            val bounds = wm.currentWindowMetrics.bounds
            cachedScreenW = bounds.width()
            cachedScreenH = bounds.height()
        } else {
            val metrics = resources.displayMetrics
            cachedScreenW = metrics.widthPixels
            cachedScreenH = metrics.heightPixels
        }
    }

    private fun registerSystemReceiver() {
        if (systemReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_BATTERY_LOW)
            addAction(Intent.ACTION_BATTERY_OKAY)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(systemStateReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(systemStateReceiver, filter)
        }
        systemReceiverRegistered = true
    }

    private fun unregisterSystemReceiver() {
        if (!systemReceiverRegistered) return
        try {
            unregisterReceiver(systemStateReceiver)
        } catch (_: Exception) {
        } finally {
            systemReceiverRegistered = false
        }
    }

    private fun stopOverlayAndSelf(errorMessage: String?) {
        _lastError.value = errorMessage
        _isRunning.value = false
        mainHandler.removeCallbacksAndMessages(null)
        detachControlsPopup()
        detachFloatingBubble()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachFloatingBubble(): Boolean {
        return try {
            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            windowManager = wm
            val density = resources.displayMetrics.density
            val sizePx = (74 * density).toInt()
            cachedBubbleSizePx = sizePx
            refreshCachedScreenMetrics()

            val minTopY = (44 * density).toInt()
            val minBottomClearance = (72 * density).toInt()
            val maxX = (cachedScreenW - sizePx).coerceAtLeast(0)
            val maxY = (cachedScreenH - sizePx - minBottomClearance).coerceAtLeast(minTopY)

            val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }

            // Dock along right screen edge so centered dashboard controls stay unobstructed
            val defaultRightX = (cachedScreenW - sizePx - (10 * density).toInt()).coerceIn(0, maxX)
            val startX = (lastBubbleX ?: defaultRightX).coerceIn(0, maxX)
            val startY = (lastBubbleY ?: (168 * density).toInt()).coerceIn(minTopY, maxY)
            lastBubbleX = startX
            lastBubbleY = startY

            val params = WindowManager.LayoutParams(
                sizePx,
                sizePx,
                layoutType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = startX
                y = startY
            }
            bubbleParams = params

            val touchSlop = ViewConfiguration.get(this).scaledTouchSlop.coerceAtLeast(10)
            val longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong().coerceIn(380L, 650L)

            val view = Proton3DSphereView(this).apply {
                contentDescription = getString(R.string.cd_neural_core)
                setCoreState(coreState.value)
                setAnimationsEnabled(animationsEnabled.value)
                setReducedMotion(reducedMotion.value)
                setPerformanceProfile(performanceProfile.value)
                setAppInForeground(appInForeground.value)

                var initialX = 0
                var initialY = 0
                var touchX = 0f
                var touchY = 0f
                var isDragging = false
                var longPressTriggered = false

                val longPressRunnable = Runnable {
                    if (!isDragging) {
                        longPressTriggered = true
                        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        toggleControlsPopup()
                    }
                }

                setOnTouchListener { targetView, event ->
                    val curMinTopY = (36 * density).toInt()
                    val curMaxX = (cachedScreenW - sizePx).coerceAtLeast(0)
                    val curMaxY = (cachedScreenH - sizePx - (64 * density).toInt()).coerceAtLeast(curMinTopY)

                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            initialX = params.x
                            initialY = params.y
                            touchX = event.rawX
                            touchY = event.rawY
                            isDragging = false
                            longPressTriggered = false
                            mainHandler.removeCallbacks(longPressRunnable)
                            mainHandler.postDelayed(longPressRunnable, longPressTimeout)
                            true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val dx = (event.rawX - touchX).roundToInt()
                            val dy = (event.rawY - touchY).roundToInt()
                            if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                                if (!isDragging) {
                                    isDragging = true
                                    mainHandler.removeCallbacks(longPressRunnable)
                                    detachControlsPopup()
                                }
                                val nextX = (initialX + dx).coerceIn(0, curMaxX)
                                val nextY = (initialY + dy).coerceIn(curMinTopY, curMaxY)
                                if (nextX != params.x || nextY != params.y) {
                                    params.x = nextX
                                    params.y = nextY
                                    lastBubbleX = nextX
                                    lastBubbleY = nextY
                                    if (targetView.isAttachedToWindow) {
                                        try {
                                            wm.updateViewLayout(targetView, params)
                                        } catch (e: IllegalArgumentException) {
                                            Log.w(TAG, "Overlay view detached during drag: ${e.message}")
                                        }
                                    }
                                }
                            }
                            true
                        }
                        MotionEvent.ACTION_UP -> {
                            mainHandler.removeCallbacks(longPressRunnable)
                            if (!isDragging && !longPressTriggered) {
                                if (controlsView != null) {
                                    detachControlsPopup()
                                } else {
                                    targetView.performClick()
                                    if (_coreState.value == NeuralCoreState.SLEEP) {
                                        _coreState.value = NeuralCoreState.IDLE
                                        onCoreStateRequested?.invoke(NeuralCoreState.IDLE)
                                    }
                                    openAssistantActivity(startVoice = false)
                                }
                            }
                            true
                        }
                        MotionEvent.ACTION_CANCEL -> {
                            mainHandler.removeCallbacks(longPressRunnable)
                            false
                        }
                        else -> false
                    }
                }
            }

            wm.addView(view, params)
            sphereView = view
            view.setScreenActive(true)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach WindowManager floating bubble", e)
            _lastError.value = "Failed to attach floating bubble: ${e.localizedMessage}"
            false
        }
    }

    private fun toggleControlsPopup() {
        if (controlsView != null) {
            detachControlsPopup()
        } else {
            showControlsPopup()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showControlsPopup() {
        if (!Settings.canDrawOverlays(this)) return
        val wm = windowManager ?: return
        val anchor = bubbleParams ?: return
        detachControlsPopup()

        val density = resources.displayMetrics.density
        val dp = { v: Int -> (v * density).toInt() }
        refreshCachedScreenMetrics()

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val cardBg = GradientDrawable().apply {
            setColor("#F5050D1C".toColorInt())
            cornerRadius = 18f * density
            setStroke(dp(1), "#7DF9FF".toColorInt())
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg
            setPadding(dp(12), dp(10), dp(12), dp(10))
            elevation = 10f * density
        }

        val orbitronTypeface = cachedOrbitronTypeface ?: runCatching {
            ResourcesCompat.getFont(this, R.font.orbitron)
        }.getOrNull()?.let { Typeface.create(it, Typeface.BOLD) }?.also {
            cachedOrbitronTypeface = it
        } ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)

        val manropeTypeface = cachedManropeTypeface ?: runCatching {
            ResourcesCompat.getFont(this, R.font.manrope)
        }.getOrNull()?.also {
            cachedManropeTypeface = it
        } ?: Typeface.SANS_SERIF

        val header = TextView(this).apply {
            text = getString(R.string.overlay_controls_header)
            setTextColor("#7DF9FF".toColorInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            letterSpacing = 0.04f
            typeface = orbitronTypeface
            setPadding(dp(4), 0, dp(4), dp(8))
        }
        panel.addView(header)

        fun createActionButton(label: String, textColorHex: String, strokeHex: String, onClick: () -> Unit): Button {
            val btnBg = GradientDrawable().apply {
                setColor("#111D33".toColorInt())
                cornerRadius = 12f * density
                setStroke(dp(1), strokeHex.toColorInt())
            }
            return Button(this).apply {
                text = label
                isAllCaps = false
                typeface = manropeTypeface
                setTextColor(textColorHex.toColorInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                background = btnBg
                minHeight = dp(48)
                minimumHeight = dp(48)
                setPadding(dp(14), dp(6), dp(14), dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(6)
                }
                setOnClickListener { onClick() }
            }
        }

        panel.addView(
            createActionButton("Open Assistant", "#E8F6FF", "#0A84FF") {
                detachControlsPopup()
                openAssistantActivity(startVoice = false)
            }
        )
        panel.addView(
            createActionButton("Voice Command", "#7DF9FF", "#7DF9FF") {
                detachControlsPopup()
                openAssistantActivity(startVoice = true)
            }
        )
        val isSleeping = _coreState.value == NeuralCoreState.SLEEP
        panel.addView(
            createActionButton(
                label = if (isSleeping) "Wake Core" else "Sleep Mode",
                textColorHex = "#B8CCE0",
                strokeHex = "#4F6B88"
            ) {
                val next = if (_coreState.value == NeuralCoreState.SLEEP) NeuralCoreState.IDLE else NeuralCoreState.SLEEP
                _coreState.value = next
                onCoreStateRequested?.invoke(next)
                detachControlsPopup()
            }
        )
        panel.addView(
            createActionButton("Stop Floating Bubble", "#FF6B81", "#FF3B5C") {
                stopOverlayAndSelf(errorMessage = null)
            }
        )
        panel.addView(
            createActionButton("Dismiss", "#9DB2CC", "#334766") {
                detachControlsPopup()
            }.apply {
                (layoutParams as LinearLayout.LayoutParams).bottomMargin = 0
            }
        )

        panel.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                detachControlsPopup()
                true
            } else {
                false
            }
        }

        val estimatedW = dp(200)
        val estimatedH = dp(286)
        val targetX = if (anchor.x + anchor.width + dp(10) + estimatedW <= cachedScreenW) {
            anchor.x + anchor.width + dp(10)
        } else {
            (anchor.x - estimatedW - dp(10)).coerceAtLeast(dp(8))
        }
        val targetY = anchor.y.coerceIn(dp(24), (cachedScreenH - estimatedH - dp(24)).coerceAtLeast(dp(24)))

        val controlParams = WindowManager.LayoutParams(
            estimatedW,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = targetX
            y = targetY
        }

        try {
            wm.addView(panel, controlParams)
            controlsView = panel
        } catch (e: Exception) {
            Log.w(TAG, "Unable to attach controls popup: ${e.message}")
        }
    }

    private fun detachControlsPopup() {
        val view = controlsView ?: return
        controlsView = null
        try {
            if (view.isAttachedToWindow) {
                windowManager?.removeViewImmediate(view)
            }
        } catch (_: Exception) {
        }
    }

    private fun openAssistantActivity(startVoice: Boolean) {
        try {
            val launch = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_OPEN_ASSISTANT, true)
                putExtra(EXTRA_START_VOICE, startVoice)
            }
            startActivity(launch)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open MainActivity from overlay tap", e)
        }
    }

    private fun detachFloatingBubble() {
        val view = sphereView ?: return
        sphereView = null
        view.releaseResources()
        try {
            if (view.isAttachedToWindow) {
                windowManager?.removeViewImmediate(view)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error removing floating bubble: ${e.message}")
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.overlay_notification_channel),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Controls for the PROTON 2.0 Floating Neural Core"
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_OPEN_ASSISTANT, true)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, ProtonOverlayService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_proton_notification)
            .setContentTitle(getString(R.string.overlay_notification_title))
            .setContentText(getString(R.string.overlay_notification_text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.cd_stop_overlay), stopIntent)
            .build()
    }

    /**
     * Hardware-accelerated, zero-allocation Choreographer-paced 3D rotating JARVIS-inspired
     * holographic sphere View.
     *
     * Key optimizations:
     * - Single Choreographer.FrameCallback synced directly to display VSync with exact integer
     *   frame-stride pacing (smooth 30-45+ FPS on Realme C53 60Hz/90Hz with zero uneven skips).
     * - Hardware oval clipping via ViewOutlineProvider (no software clipPath stencil per frame).
     * - All Path / Paint / Gradient / RectF / FloatArray objects pre-built in onSizeChanged().
     * - Uses analytical canvas.rotate + canvas.scale + drawArc (~24 calls/frame) instead of
     *   bitmap resampling or hundreds of drawLine segments.
     */
    private class Proton3DSphereView(context: Context) : View(context) {

        private val motion = SphereMotionController()
        private val choreographer = Choreographer.getInstance()
        private val density = resources.displayMetrics.density

        private var currentState: NeuralCoreState = NeuralCoreState.IDLE
        private var lowPowerMode: Boolean = false
        private var appInForegroundMode: Boolean = false
        private var screenActive: Boolean = true
        private var viewVisible: Boolean = true
        private var attachedToWindowFlag: Boolean = false
        private var animationsEnabledFlag: Boolean = true
        private var reducedMotionFlag: Boolean = false
        private var performanceProfileFlag: PerformanceProfile = PerformanceProfile.AUTO

        private var isCallbackScheduled: Boolean = false
        private var lastFrameNanos: Long = 0L
        private var vsyncTickCounter: Int = 0
        private var refreshRateHz: Float = 60f

        // Pre-allocated drawing geometry (zero allocations in onDraw)
        private val outerRect = RectF()
        private val innerRect = RectF()
        private val glassRect = RectF()
        private val meridianRect = RectF()
        private val orbitalRect = RectF()
        private val outerTicksPath = Path()
        private val innerHudPath = Path()
        private val particleScratch = FloatArray(4)

        private var centerX: Float = 0f
        private var centerY: Float = 0f
        private var sphereRadius: Float = 0f
        private var baseHaloR: Float = 0f

        private var baseSphereShader: RadialGradient? = null
        private var rimFresnelShader: RadialGradient? = null
        private var titaniumSweepShader: SweepGradient? = null
        private var cyanCoreShader: RadialGradient? = null
        private var errorCoreShader: RadialGradient? = null

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val meridianPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val orbitalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val titaniumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.4f * density
        }
        private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.05f * density
            strokeCap = Paint.Cap.ROUND
        }
        private val innerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.8f * density
            strokeCap = Paint.Cap.ROUND
        }
        private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val coreGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val coreStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.4f * density
        }
        private val glassArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.7f * density
            strokeCap = Paint.Cap.ROUND
        }

        private val frameCallback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                isCallbackScheduled = false
                if (!shouldAnimate()) {
                    lastFrameNanos = 0L
                    return
                }

                val stride = computeFrameStride()
                vsyncTickCounter++
                if (vsyncTickCounter >= stride) {
                    vsyncTickCounter = 0
                    if (lastFrameNanos != 0L) {
                        val dtSec = ((frameTimeNanos - lastFrameNanos).coerceIn(1_000_000L, 60_000_000L)) / 1_000_000_000f
                        val motionScale = if (reducedMotionFlag) 0.30f else 1.0f
                        motion.advance(dtSec * motionScale, currentState)
                        invalidate()
                    }
                    lastFrameNanos = frameTimeNanos
                } else if (lastFrameNanos == 0L) {
                    lastFrameNanos = frameTimeNanos
                }

                scheduleNextFrame()
            }
        }

        init {
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setOval(0, 0, view.width, view.height)
                }
            }
        }

        fun setCoreState(state: NeuralCoreState) {
            if (currentState == state) return
            currentState = state
            vsyncTickCounter = 0
            invalidate()
        }

        fun setLowPowerMode(enabled: Boolean) {
            lowPowerMode = enabled
        }

        fun setAppInForeground(inForeground: Boolean) {
            appInForegroundMode = inForeground
        }

        fun setScreenActive(active: Boolean) {
            screenActive = active
            syncAnimationState()
        }

        fun setAnimationsEnabled(enabled: Boolean) {
            animationsEnabledFlag = enabled
            syncAnimationState()
            invalidate()
        }

        fun setReducedMotion(reduced: Boolean) {
            reducedMotionFlag = reduced
            vsyncTickCounter = 0
            invalidate()
        }

        fun setPerformanceProfile(profile: PerformanceProfile) {
            performanceProfileFlag = profile
            vsyncTickCounter = 0
        }

        fun releaseResources() {
            stopCallbacks()
        }

        private fun shouldAnimate(): Boolean {
            return attachedToWindowFlag && viewVisible && screenActive && animationsEnabledFlag
        }

        private fun computeFrameStride(): Int {
            val is90HzOrHigher = refreshRateHz >= 80f
            return when {
                reducedMotionFlag || currentState == NeuralCoreState.SLEEP -> if (is90HzOrHigher) 5 else 3
                lowPowerMode || performanceProfileFlag == PerformanceProfile.BATTERY_SAVER || appInForegroundMode ->
                    if (is90HzOrHigher) 4 else 3
                performanceProfileFlag == PerformanceProfile.PERFORMANCE -> if (is90HzOrHigher) 2 else 1
                currentState == NeuralCoreState.IDLE -> if (is90HzOrHigher) 3 else 2
                else -> if (is90HzOrHigher) 2 else 1
            }
        }

        private fun syncAnimationState() {
            if (shouldAnimate()) {
                scheduleNextFrame()
            } else {
                stopCallbacks()
            }
        }

        private fun scheduleNextFrame() {
            if (isCallbackScheduled || !shouldAnimate()) return
            isCallbackScheduled = true
            choreographer.postFrameCallback(frameCallback)
        }

        private fun stopCallbacks() {
            if (isCallbackScheduled) {
                choreographer.removeFrameCallback(frameCallback)
                isCallbackScheduled = false
            }
            lastFrameNanos = 0L
            vsyncTickCounter = 0
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            attachedToWindowFlag = true
            refreshRateHz = display?.refreshRate ?: 60f
            syncAnimationState()
        }

        override fun onDetachedFromWindow() {
            attachedToWindowFlag = false
            stopCallbacks()
            super.onDetachedFromWindow()
        }

        override fun onWindowVisibilityChanged(visibility: Int) {
            super.onWindowVisibilityChanged(visibility)
            viewVisible = visibility == VISIBLE
            syncAnimationState()
        }

        override fun performClick(): Boolean = super.performClick()

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            centerX = w / 2f
            centerY = h / 2f
            val r = minOf(centerX, centerY) - 1f
            sphereRadius = r
            if (r <= 0f) return

            val outerR = r * 0.915f
            outerRect.set(centerX - outerR, centerY - outerR, centerX + outerR, centerY + outerR)
            val innerR = r * 0.70f
            innerRect.set(centerX - innerR, centerY - innerR, centerX + innerR, centerY + innerR)
            val glassR = r * 0.83f
            glassRect.set(centerX - glassR, centerY - glassR, centerX + glassR, centerY + glassR)

            // Pre-build outer titanium precision tick Path once (rotated cleanly on GPU)
            outerTicksPath.reset()
            for (t in 0 until 24) {
                val ang = Math.toRadians(t * 15.0)
                val rIn = r * if (t % 6 == 0) 0.855f else 0.888f
                val rOut = r * 0.945f
                val c = cos(ang).toFloat()
                val s = sin(ang).toFloat()
                outerTicksPath.moveTo(centerX + rIn * c, centerY + rIn * s)
                outerTicksPath.lineTo(centerX + rOut * c, centerY + rOut * s)
            }

            // Pre-build inner holographic HUD ring Path once
            innerHudPath.reset()
            for (i in 0 until 4) {
                innerHudPath.addArc(innerRect, i * 90f + 10f, 60f)
            }

            baseSphereShader = RadialGradient(
                centerX - r * 0.22f, centerY - r * 0.22f, r * 1.10f,
                intArrayOf(
                    "#101827".toColorInt(),
                    "#090F1B".toColorInt(),
                    "#05070D".toColorInt()
                ),
                null,
                Shader.TileMode.CLAMP
            )
            rimFresnelShader = RadialGradient(
                centerX, centerY, r,
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.TRANSPARENT,
                    Color.argb(56, 128, 107, 255),
                    Color.argb(115, 56, 217, 255),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.72f, 0.88f, 0.98f, 1.0f),
                Shader.TileMode.CLAMP
            )
            titaniumSweepShader = SweepGradient(
                centerX, centerY,
                intArrayOf(
                    "#C7D2DF".toColorInt(),
                    "#566882".toColorInt(),
                    "#38D9FF".toColorInt(),
                    "#806BFF".toColorInt(),
                    "#C7D2DF".toColorInt()
                ),
                null
            )
            baseHaloR = r * 0.34f
            cyanCoreShader = RadialGradient(
                0f, 0f, baseHaloR,
                intArrayOf(
                    Color.argb(242, 244, 247, 250),
                    Color.argb(205, 120, 223, 255),
                    Color.argb(105, 56, 217, 255),
                    Color.argb(40, 128, 107, 255),
                    Color.TRANSPARENT
                ),
                null,
                Shader.TileMode.CLAMP
            )
            errorCoreShader = RadialGradient(
                0f, 0f, baseHaloR,
                intArrayOf(
                    Color.argb(240, 255, 235, 238),
                    Color.argb(210, 255, 83, 112),
                    Color.argb(95, 255, 83, 112),
                    Color.TRANSPARENT
                ),
                null,
                Shader.TileMode.CLAMP
            )
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = centerX
            val cy = centerY
            val r = sphereRadius
            if (r <= 0f) return

            val dim = motion.brightness
            val pulse = motion.corePulseValue
            val isError = currentState == NeuralCoreState.ERROR
            val reducedDetail = lowPowerMode || reducedMotionFlag || performanceProfileFlag == PerformanceProfile.BATTERY_SAVER
            val pR = if (isError) 255 else 56
            val pG = if (isError) 83 else 217
            val pB = if (isError) 112 else 255
            val bR = if (isError) 255 else 128
            val bG = if (isError) 83 else 107
            val bB = if (isError) 112 else 255

            // 1. Midnight Black & Deep Navy Sphere Base + Fresnel Ice-Blue Rim (contained inside circle)
            bgPaint.shader = baseSphereShader
            bgPaint.alpha = (245 * dim + 10).toInt().coerceIn(100, 255)
            canvas.drawCircle(cx, cy, r * 0.99f, bgPaint)

            rimPaint.shader = rimFresnelShader
            rimPaint.alpha = (255 * dim).toInt().coerceIn(70, 255)
            canvas.drawCircle(cx, cy, r * 0.99f, rimPaint)

            // 2. Continuous 360° 3D Rotating Sphere Meridians
            val yawBaseRad = Math.toRadians(motion.sphereYawDeg.toDouble()).toFloat()
            val meridianCount = if (reducedDetail) 3 else 4
            val mR = r * 0.80f
            val frontAlpha = (118 * dim).toInt().coerceIn(28, 255)
            val backAlpha = (44 * dim).toInt().coerceIn(10, 255)
            val frontColor = Color.argb(frontAlpha, pR, pG, pB)
            val backColor = Color.argb(backAlpha, bR, bG, bB)

            canvas.save()
            canvas.rotate(21f, cx, cy)
            for (m in 0 until meridianCount * 2) {
                val lon = yawBaseRad + m * (Math.PI.toFloat() / meridianCount)
                val sinLon = sin(lon.toDouble()).toFloat()
                val cosLon = cos(lon.toDouble()).toFloat()
                val rx = abs(sinLon) * mR
                val isFront = cosLon >= 0f
                meridianPaint.color = if (isFront) frontColor else backColor
                meridianPaint.strokeWidth = (if (isFront) 1.1f else 0.8f) * density
                meridianRect.set(cx - rx, cy - mR, cx + rx, cy + mR)
                val startAng = if (sinLon >= 0f) -90f else 90f
                canvas.drawArc(meridianRect, startAng, 180f, false, meridianPaint)
            }
            canvas.restore()

            // 3. Thin Silver & Ice-Blue 3D Tilted Orbital Rings Strictly Inside Circle
            val oFrontAlpha = (205 * dim).toInt().coerceIn(50, 255)
            val oBackAlpha = (54 * dim).toInt().coerceIn(16, 255)
            drawTilted3DEllipseRing(
                canvas, cx, cy, r * 0.80f, 26f, 0.56f, motion.orbit1Deg,
                Color.argb(oFrontAlpha, pR, pG, pB),
                Color.argb(oBackAlpha, bR, bG, bB),
                1.25f * density
            )
            drawTilted3DEllipseRing(
                canvas, cx, cy, r * 0.70f, -34f, 0.60f, motion.orbit2Deg,
                Color.argb((192 * dim).toInt(), 199, 210, 223),
                Color.argb(oBackAlpha, 86, 104, 130),
                1.05f * density
            )
            if (!reducedDetail) {
                drawTilted3DEllipseRing(
                    canvas, cx, cy, r * 0.58f, 64f, 0.48f, motion.orbit3Deg,
                    Color.argb((178 * dim).toInt(), bR, bG, bB),
                    Color.argb(oBackAlpha, bR, bG, bB),
                    0.95f * density
                )
            }

            // 4. Minimalist Circulating Nodes Strictly Inside Sphere
            val particles = SphereMotionController.defaultParticles
            val pCount = if (reducedDetail) 3 else 5
            for (i in 0 until pCount) {
                val p = particles[i]
                val theta = motion.particlePhaseRad * p.speedMul + p.phaseOffsetRad
                SphereMotionController.projectTiltedPointInto(
                    out4 = particleScratch,
                    thetaRad = theta,
                    rNorm = p.radiusRatio * 0.90f,
                    spinRad = yawBaseRad * 0.35f,
                    tiltXRad = p.inclXRad,
                    tiltZRad = p.inclZRad,
                    cx = cx,
                    cy = cy,
                    sphereRadius = r
                )
                val zNorm = particleScratch[2]
                val pScale = particleScratch[3]
                val zAlpha = if (zNorm >= 0f) 0.42f + 0.50f * zNorm else (0.24f + 0.16f * zNorm).coerceAtLeast(0.08f)
                val alphaByte = (zAlpha * dim * 255f).toInt().coerceIn(14, 255)
                particlePaint.color = if (zNorm >= 0f) {
                    Color.argb(alphaByte, pR, pG, pB)
                } else {
                    Color.argb(alphaByte, bR, bG, bB)
                }
                canvas.drawCircle(particleScratch[0], particleScratch[1], 1.45f * p.dotScale * pScale * density, particlePaint)
            }

            // 5. Outer Titanium Ring + Batched Precision Ticks (Clockwise)
            canvas.save()
            canvas.rotate(motion.outerTitaniumDeg, cx, cy)
            titaniumPaint.shader = titaniumSweepShader
            titaniumPaint.alpha = (225 * dim).toInt().coerceIn(55, 255)
            canvas.drawArc(outerRect, 0f, 360f, false, titaniumPaint)
            tickPaint.color = Color.argb((140 * dim).toInt().coerceIn(35, 255), 194, 212, 232)
            canvas.drawPath(outerTicksPath, tickPaint)
            canvas.restore()

            // 6. Inner Holographic Cyan Ring (Counterclockwise)
            canvas.save()
            canvas.rotate(motion.innerHoloDeg, cx, cy)
            innerRingPaint.color = Color.argb((210 * dim).toInt().coerceIn(45, 255), pR, pG, pB)
            canvas.drawPath(innerHudPath, innerRingPaint)
            canvas.restore()

            // 7. Ice-Blue Central Energy Reactor (Gentle Pulse / Active Speaking Pulse)
            val coreScale = when (currentState) {
                NeuralCoreState.SPEAKING -> 0.85f + 0.34f * pulse
                NeuralCoreState.LISTENING -> 0.90f + 0.24f * pulse
                NeuralCoreState.SLEEP -> 0.72f + 0.10f * pulse
                else -> 0.86f + 0.18f * pulse
            }
            coreGlowPaint.shader = if (isError) errorCoreShader else cyanCoreShader
            coreGlowPaint.alpha = (255 * dim).toInt().coerceIn(60, 255)
            canvas.withTranslation(cx, cy) {
                scale(coreScale, coreScale)
                drawCircle(0f, 0f, baseHaloR, coreGlowPaint)
            }

            coreStrokePaint.color = Color.argb((215 * dim).toInt(), pR, pG, pB)
            canvas.drawCircle(cx, cy, r * 0.15f * coreScale, coreStrokePaint)

            if (currentState == NeuralCoreState.LISTENING || currentState == NeuralCoreState.SPEAKING) {
                val rippleR = r * (0.24f + 0.38f * pulse)
                coreStrokePaint.color = Color.argb(((1f - pulse) * 145f).toInt().coerceIn(0, 255), pR, pG, pB)
                canvas.drawCircle(cx, cy, rippleR, coreStrokePaint)
            }

            // 8. Subtle Anchored Top-Left 3D Dome Specular Highlight
            glassArcPaint.color = Color.argb((68 * dim).toInt(), 194, 212, 232)
            canvas.drawArc(glassRect, 205f, 52f, false, glassArcPaint)
        }

        private fun drawTilted3DEllipseRing(
            canvas: Canvas,
            cx: Float,
            cy: Float,
            ringRadius: Float,
            tiltDeg: Float,
            yCompression: Float,
            spinDeg: Float,
            frontColor: Int,
            backColor: Int,
            strokePx: Float
        ) {
            orbitalPaint.strokeWidth = strokePx
            canvas.withRotation(tiltDeg, cx, cy) {
                scale(1f, yCompression, cx, cy)
                orbitalRect.set(cx - ringRadius, cy - ringRadius, cx + ringRadius, cy + ringRadius)
                // Back arc
                orbitalPaint.color = backColor
                drawArc(orbitalRect, spinDeg + 180f, 180f, false, orbitalPaint)
                // Front bright arc
                orbitalPaint.color = frontColor
                drawArc(orbitalRect, spinDeg, 180f, false, orbitalPaint)
            }
        }
    }

    companion object {
        private const val TAG = "ProtonOverlayService"
        private const val CHANNEL_ID = "proton_neural_overlay"
        private const val NOTIFICATION_ID = 2026
        const val ACTION_STOP = "com.example.overlay.ACTION_STOP"
        const val EXTRA_OPEN_ASSISTANT = "open_assistant"
        const val EXTRA_START_VOICE = "start_voice"

        @Volatile
        private var lastBubbleX: Int? = null

        @Volatile
        private var lastBubbleY: Int? = null

        @Volatile
        var onCoreStateRequested: ((NeuralCoreState) -> Unit)? = null

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _lastError = MutableStateFlow<String?>(null)
        val lastError: StateFlow<String?> = _lastError.asStateFlow()

        private val _coreState = MutableStateFlow(NeuralCoreState.IDLE)
        val coreState: StateFlow<NeuralCoreState> = _coreState.asStateFlow()

        private val _appInForeground = MutableStateFlow(true)
        val appInForeground: StateFlow<Boolean> = _appInForeground.asStateFlow()

        private val _animationsEnabled = MutableStateFlow(true)
        val animationsEnabled: StateFlow<Boolean> = _animationsEnabled.asStateFlow()

        private val _reducedMotion = MutableStateFlow(false)
        val reducedMotion: StateFlow<Boolean> = _reducedMotion.asStateFlow()

        private val _performanceProfile = MutableStateFlow(PerformanceProfile.AUTO)
        val performanceProfile: StateFlow<PerformanceProfile> = _performanceProfile.asStateFlow()

        fun updateCoreState(state: NeuralCoreState) {
            _coreState.value = state
        }

        fun setAppInForeground(inForeground: Boolean) {
            _appInForeground.value = inForeground
        }

        fun updatePerformanceConfig(
            animationsEnabled: Boolean,
            reducedMotion: Boolean,
            profile: PerformanceProfile
        ) {
            _animationsEnabled.value = animationsEnabled
            _reducedMotion.value = reducedMotion
            _performanceProfile.value = profile
        }

        fun start(context: Context): Boolean {
            if (!Settings.canDrawOverlays(context)) {
                _lastError.value = "Cannot start floating bubble: Display over other apps permission is missing."
                return false
            }
            return try {
                val intent = Intent(context, ProtonOverlayService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                true
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start ProtonOverlayService", e)
                _lastError.value = "Failed to start floating bubble service: ${e.localizedMessage}"
                false
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, ProtonOverlayService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "Failed stopping overlay service: ${e.message}")
            } finally {
                _isRunning.value = false
            }
        }

        fun clearError() {
            _lastError.value = null
        }
    }
}
