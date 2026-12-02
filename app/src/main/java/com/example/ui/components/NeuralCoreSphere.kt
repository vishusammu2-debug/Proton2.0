package com.example.ui.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.domain.model.NeuralCoreState
import com.example.domain.performance.PerformanceProfile
import com.example.overlay.SphereMotionController
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val ElectricIceBlue = Color(0xFF38D9FF)
private val IceCyanGlow = Color(0xFF78DFFF)
private val SubtleVioletAccent = Color(0xFF806BFF)
private val DeepNavyHighlight = Color(0xFF101827)
private val DeepMidnightMid = Color(0xFF090F1B)
private val MidnightCoreBg = Color(0xFF05070D)
private val PremiumSilverRing = Color(0xFFC7D2DF)
private val SilverSlate = Color(0xFF566882)
private val ErrorCrimson = Color(0xFFFF5370)

/**
 * Hardware-accelerated, zero-allocation Continuous 360° 3D Rotating Holographic Neural Core.
 *
 * Ultra-Luxury & Battery Architecture:
 * - Zero per-frame heap allocations inside [Canvas]: pre-built [Path]s, [Brush]es, and
 *   [FloatArray] particle buffers are remembered and reused across frames.
 * - Strict circular containment: GPU-native [CircleShape] clipping keeps every glow, orbital ring,
 *   and particle strictly inside the circle.
 * - No crown, unnecessary logos, or excessive lightning.
 * - Pauses immediately on lifecycle `ON_PAUSE`/`ON_STOP`, obeys [animationsEnabled], [reducedMotion],
 *   and [performanceProfile], and reduces frame pacing when Android Power Saver is active.
 */
@Composable
fun NeuralCoreSphere(
    state: NeuralCoreState,
    size: Dp = 180.dp,
    lowRamMode: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    animationsEnabled: Boolean = true,
    reducedMotion: Boolean = false,
    performanceProfile: PerformanceProfile = PerformanceProfile.AUTO
) {
    val context = LocalContext.current
    val isInspectionMode = LocalInspectionMode.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val motion = remember { SphereMotionController() }

    var frameTickNanos by remember { mutableLongStateOf(0L) }
    var isLifecycleActive by remember { mutableStateOf(true) }
    var isPowerSaveMode by remember {
        val pm = if (isInspectionMode) null else {
            runCatching { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }.getOrNull()
        }
        mutableStateOf(pm?.isPowerSaveMode == true)
    }

    // Pre-allocated drawing geometry cached per radius change (zero allocations per frame)
    val outerTicksPath = remember { Path() }
    val innerHudPath = remember { Path() }
    val particleScratch = remember { FloatArray(4) }
    var cachedRadius by remember { mutableFloatStateOf(-1f) }
    var cachedCenterX by remember { mutableFloatStateOf(-1f) }
    var cachedCenterY by remember { mutableFloatStateOf(-1f) }
    var cachedBaseBrush by remember { mutableStateOf<Brush?>(null) }
    var cachedRimBrush by remember { mutableStateOf<Brush?>(null) }
    var cachedTitaniumBrush by remember { mutableStateOf<Brush?>(null) }
    var cachedCyanCoreBrush by remember { mutableStateOf<Brush?>(null) }
    var cachedErrorCoreBrush by remember { mutableStateOf<Brush?>(null) }
    var cachedOuterRect by remember { mutableStateOf(Rect.Zero) }
    var cachedGlassRect by remember { mutableStateOf(Rect.Zero) }

    DisposableEffect(lifecycleOwner, context, isInspectionMode) {
        if (isInspectionMode) {
            return@DisposableEffect onDispose { }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    val pm = runCatching {
                        context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                    }.getOrNull()
                    isPowerSaveMode = pm?.isPowerSaveMode == true
                    isLifecycleActive = true
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isLifecycleActive = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        val powerReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) {
                    val pm = runCatching {
                        context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                    }.getOrNull()
                    isPowerSaveMode = pm?.isPowerSaveMode == true
                }
            }
        }
        val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(powerReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                context.registerReceiver(powerReceiver, filter)
            }
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { context.unregisterReceiver(powerReceiver) }
        }
    }

    val effectiveReducedDetail = lowRamMode ||
        isPowerSaveMode ||
        reducedMotion ||
        performanceProfile == PerformanceProfile.BATTERY_SAVER

    LaunchedEffect(
        isInspectionMode,
        isLifecycleActive,
        state,
        effectiveReducedDetail,
        animationsEnabled,
        reducedMotion,
        performanceProfile
    ) {
        if (isInspectionMode) {
            motion.advance(0.016f, state)
            frameTickNanos = 1L
            return@LaunchedEffect
        }
        if (!isLifecycleActive || !animationsEnabled) return@LaunchedEffect
        var lastUiUpdateNanos = 0L
        val minStepNanos = when {
            reducedMotion -> 60_000_000L // gentle ~16 FPS pulse only
            state == NeuralCoreState.SLEEP -> 50_000_000L // ~20 FPS calm breathing
            performanceProfile == PerformanceProfile.BATTERY_SAVER || isPowerSaveMode -> 45_000_000L
            lowRamMode && state == NeuralCoreState.IDLE -> 30_000_000L // smooth ~33 FPS
            performanceProfile == PerformanceProfile.PERFORMANCE -> 14_000_000L
            else -> 22_000_000L // ~45 FPS Balanced luxury motion
        }
        while (true) {
            withFrameNanos { now ->
                if (lastUiUpdateNanos == 0L) {
                    lastUiUpdateNanos = now
                } else if (now - lastUiUpdateNanos >= minStepNanos) {
                    val dtSec = ((now - lastUiUpdateNanos).coerceIn(1_000_000L, 60_000_000L)) / 1_000_000_000f
                    val motionScale = if (reducedMotion) 0.30f else 1.0f
                    motion.advance(dtSec * motionScale, state)
                    lastUiUpdateNanos = now
                    frameTickNanos = now
                }
            }
        }
    }

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = ElectricIceBlue),
                role = Role.Button,
                onClick = onClick
            )
            .semantics {
                contentDescription = "PROTON 2.0 Holographic Neural Core: ${state.label}. Tap to open assistant."
            }
            .testTag("neural_core_sphere"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val _tick = frameTickNanos
            val w = this.size.width
            val h = this.size.height
            val radius = minOf(w, h) / 2f
            if (radius <= 0f) return@Canvas
            val cx = w / 2f
            val cy = h / 2f
            val center = Offset(cx, cy)

            if (radius != cachedRadius || cx != cachedCenterX || cy != cachedCenterY) {
                cachedRadius = radius
                cachedCenterX = cx
                cachedCenterY = cy

                val outerR = radius * 0.905f
                cachedOuterRect = Rect(cx - outerR, cy - outerR, cx + outerR, cy + outerR)
                val innerR = radius * 0.68f
                val innerRect = Rect(cx - innerR, cy - innerR, cx + innerR, cy + innerR)
                val glassR = radius * 0.82f
                cachedGlassRect = Rect(cx - glassR, cy - glassR, cx + glassR, cy + glassR)

                outerTicksPath.reset()
                for (t in 0 until 24) {
                    val ang = Math.toRadians(t * 15.0)
                    val rIn = radius * if (t % 6 == 0) 0.850f else 0.880f
                    val rOut = radius * 0.935f
                    val c = cos(ang).toFloat()
                    val s = sin(ang).toFloat()
                    outerTicksPath.moveTo(cx + rIn * c, cy + rIn * s)
                    outerTicksPath.lineTo(cx + rOut * c, cy + rOut * s)
                }

                innerHudPath.reset()
                for (i in 0 until 4) {
                    innerHudPath.addArc(innerRect, i * 90f + 12f, 56f)
                }

                cachedBaseBrush = Brush.radialGradient(
                    colors = listOf(DeepNavyHighlight, DeepMidnightMid, MidnightCoreBg),
                    center = Offset(cx - radius * 0.22f, cy - radius * 0.22f),
                    radius = radius * 1.10f
                )
                cachedRimBrush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Transparent,
                        0.72f to Color.Transparent,
                        0.89f to SubtleVioletAccent.copy(alpha = 0.22f),
                        0.98f to ElectricIceBlue.copy(alpha = 0.42f),
                        1.0f to Color.Transparent
                    ),
                    center = center,
                    radius = radius
                )
                cachedTitaniumBrush = Brush.sweepGradient(
                    colors = listOf(
                        PremiumSilverRing,
                        SilverSlate,
                        ElectricIceBlue,
                        SubtleVioletAccent.copy(alpha = 0.72f),
                        PremiumSilverRing
                    ),
                    center = center
                )
                val baseHaloR = radius * 0.34f
                cachedCyanCoreBrush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFF4F7FA).copy(alpha = 0.95f),
                        IceCyanGlow.copy(alpha = 0.82f),
                        ElectricIceBlue.copy(alpha = 0.42f),
                        SubtleVioletAccent.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = baseHaloR
                )
                cachedErrorCoreBrush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFEBEE).copy(alpha = 0.94f),
                        ErrorCrimson.copy(alpha = 0.82f),
                        ErrorCrimson.copy(alpha = 0.35f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = baseHaloR
                )
            }

            draw3DHolographicSphereZeroAlloc(
                motion = motion,
                state = state,
                center = center,
                radius = radius,
                reducedDetail = effectiveReducedDetail,
                baseBrush = cachedBaseBrush!!,
                rimBrush = cachedRimBrush!!,
                titaniumBrush = cachedTitaniumBrush!!,
                cyanCoreBrush = cachedCyanCoreBrush!!,
                errorCoreBrush = cachedErrorCoreBrush!!,
                outerRect = cachedOuterRect,
                glassRect = cachedGlassRect,
                outerTicksPath = outerTicksPath,
                innerHudPath = innerHudPath,
                particleScratch = particleScratch
            )
        }
    }
}

private fun DrawScope.draw3DHolographicSphereZeroAlloc(
    motion: SphereMotionController,
    state: NeuralCoreState,
    center: Offset,
    radius: Float,
    reducedDetail: Boolean,
    baseBrush: Brush,
    rimBrush: Brush,
    titaniumBrush: Brush,
    cyanCoreBrush: Brush,
    errorCoreBrush: Brush,
    outerRect: Rect,
    glassRect: Rect,
    outerTicksPath: Path,
    innerHudPath: Path,
    particleScratch: FloatArray
) {
    val dim = motion.brightness
    val pulse = motion.corePulseValue
    val isError = state == NeuralCoreState.ERROR
    val accentPrimary = if (isError) ErrorCrimson else ElectricIceBlue
    val accentSecondary = if (isError) ErrorCrimson else SubtleVioletAccent

    // 1. Midnight Black & Deep Navy Sphere Base + Contained Fresnel Rim
    drawCircle(
        brush = baseBrush,
        radius = radius * 0.99f,
        center = center,
        alpha = (0.96f * dim + 0.04f).coerceIn(0.42f, 1f)
    )
    drawCircle(
        brush = rimBrush,
        radius = radius * 0.99f,
        center = center,
        alpha = dim.coerceIn(0.28f, 1f)
    )

    // 2. Continuous 360° 3D Rotating Sphere Meridians (strictly inside radius)
    val yawBaseRad = Math.toRadians(motion.sphereYawDeg.toDouble()).toFloat()
    val meridianCount = if (reducedDetail) 3 else 4
    val mR = radius * 0.80f
    val frontColor = accentPrimary.copy(alpha = (0.44f * dim).coerceIn(0.11f, 1f))
    val backColor = accentSecondary.copy(alpha = (0.18f * dim).coerceIn(0.05f, 1f))
    val frontMeridianStroke = 1.1.dp.toPx()
    val backMeridianStroke = 0.8.dp.toPx()

    rotate(degrees = 21f, pivot = center) {
        for (m in 0 until meridianCount * 2) {
            val lon = yawBaseRad + m * (PI.toFloat() / meridianCount)
            val sinLon = sin(lon.toDouble()).toFloat()
            val cosLon = cos(lon.toDouble()).toFloat()
            val rx = abs(sinLon) * mR
            val isFront = cosLon >= 0f
            val startAng = if (sinLon >= 0f) -90f else 90f
            drawArc(
                color = if (isFront) frontColor else backColor,
                startAngle = startAng,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(center.x - rx, center.y - mR),
                size = Size(rx * 2f, mR * 2f),
                style = Stroke(
                    width = if (isFront) frontMeridianStroke else backMeridianStroke,
                    cap = StrokeCap.Round
                )
            )
        }
    }

    // 3. Thin Rotating Silver & Ice-Blue 3D Tilted Orbital Rings (contained inside sphere)
    val oFrontAlpha = (0.82f * dim).coerceIn(0.22f, 1f)
    val oBackAlpha = (0.22f * dim).coerceIn(0.06f, 1f)
    drawTilted3DEllipseRing(
        center = center,
        ringRadius = radius * 0.80f,
        tiltDeg = 26f,
        yCompression = 0.56f,
        spinDeg = motion.orbit1Deg,
        frontColor = accentPrimary.copy(alpha = oFrontAlpha),
        backColor = accentSecondary.copy(alpha = oBackAlpha),
        strokePx = 1.25.dp.toPx()
    )
    drawTilted3DEllipseRing(
        center = center,
        ringRadius = radius * 0.70f,
        tiltDeg = -34f,
        yCompression = 0.60f,
        spinDeg = motion.orbit2Deg,
        frontColor = PremiumSilverRing.copy(alpha = (0.76f * dim).coerceIn(0.20f, 1f)),
        backColor = SilverSlate.copy(alpha = oBackAlpha),
        strokePx = 1.05.dp.toPx()
    )
    if (!reducedDetail) {
        drawTilted3DEllipseRing(
            center = center,
            ringRadius = radius * 0.58f,
            tiltDeg = 64f,
            yCompression = 0.48f,
            spinDeg = motion.orbit3Deg,
            frontColor = accentSecondary.copy(alpha = (0.70f * dim).coerceIn(0.18f, 1f)),
            backColor = accentSecondary.copy(alpha = oBackAlpha),
            strokePx = 0.95.dp.toPx()
        )
    }

    // 4. Minimalist Circulating Nodes Strictly Inside Sphere (zero allocations)
    val particles = SphereMotionController.defaultParticles
    val pCount = if (reducedDetail) 3 else 5
    for (i in 0 until pCount) {
        val p = particles[i]
        val theta = motion.particlePhaseRad * p.speedMul + p.phaseOffsetRad
        SphereMotionController.projectTiltedPointInto(
            out4 = particleScratch,
            thetaRad = theta,
            rNorm = (p.radiusRatio * 0.90f),
            spinRad = yawBaseRad * 0.35f,
            tiltXRad = p.inclXRad,
            tiltZRad = p.inclZRad,
            cx = center.x,
            cy = center.y,
            sphereRadius = radius
        )
        val zNorm = particleScratch[2]
        val pScale = particleScratch[3]
        val zAlpha = if (zNorm >= 0f) 0.42f + 0.50f * zNorm else (0.24f + 0.16f * zNorm).coerceAtLeast(0.08f)
        val pColor = if (zNorm >= 0f) accentPrimary else accentSecondary
        drawCircle(
            color = pColor.copy(alpha = (zAlpha * dim).coerceIn(0.05f, 1f)),
            radius = (1.45f * p.dotScale * pScale).dp.toPx(),
            center = Offset(particleScratch[0], particleScratch[1])
        )
    }

    // 5. Outer Premium Silver Ring + Precision Ticks (Clockwise)
    rotate(degrees = motion.outerTitaniumDeg, pivot = center) {
        drawArc(
            brush = titaniumBrush,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = outerRect.topLeft,
            size = outerRect.size,
            alpha = (0.88f * dim).coerceIn(0.24f, 1f),
            style = Stroke(width = 2.4.dp.toPx())
        )
        drawPath(
            path = outerTicksPath,
            color = PremiumSilverRing.copy(alpha = (0.48f * dim).coerceIn(0.14f, 1f)),
            style = Stroke(width = 1.05.dp.toPx(), cap = StrokeCap.Round)
        )
    }

    // 6. Inner Holographic Ice-Blue Ring (Counterclockwise)
    rotate(degrees = motion.innerHoloDeg, pivot = center) {
        drawPath(
            path = innerHudPath,
            color = accentPrimary.copy(alpha = (0.82f * dim).coerceIn(0.20f, 1f)),
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
        )
    }

    // 7. Electric Ice-Blue Central Energy Reactor (Calm Pulse / Active Speaking Ripple)
    val coreScale = when (state) {
        NeuralCoreState.SPEAKING -> 0.86f + 0.30f * pulse
        NeuralCoreState.LISTENING -> 0.90f + 0.22f * pulse
        NeuralCoreState.SLEEP -> 0.72f + 0.08f * pulse
        else -> 0.86f + 0.16f * pulse
    }
    val baseHaloR = radius * 0.34f
    scale(scaleX = coreScale, scaleY = coreScale, pivot = center) {
        drawCircle(
            brush = if (isError) errorCoreBrush else cyanCoreBrush,
            radius = baseHaloR,
            center = center,
            alpha = dim.coerceIn(0.26f, 1f)
        )
    }
    drawCircle(
        color = accentPrimary.copy(alpha = (0.86f * dim).coerceIn(0.22f, 1f)),
        radius = radius * 0.145f * coreScale,
        center = center,
        style = Stroke(width = 1.4.dp.toPx())
    )

    if (state == NeuralCoreState.LISTENING || state == NeuralCoreState.SPEAKING) {
        val rippleR = radius * (0.24f + 0.36f * pulse)
        drawCircle(
            color = accentPrimary.copy(alpha = ((1f - pulse) * 0.56f).coerceIn(0f, 1f)),
            radius = rippleR,
            center = center,
            style = Stroke(width = 1.4.dp.toPx())
        )
    }

    // 8. Subtle Anchored Top-Left 3D Dome Specular Highlight
    drawArc(
        color = PremiumSilverRing.copy(alpha = (0.24f * dim).coerceIn(0.06f, 1f)),
        startAngle = 205f,
        sweepAngle = 50f,
        useCenter = false,
        topLeft = glassRect.topLeft,
        size = glassRect.size,
        style = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round)
    )
}

private fun DrawScope.drawTilted3DEllipseRing(
    center: Offset,
    ringRadius: Float,
    tiltDeg: Float,
    yCompression: Float,
    spinDeg: Float,
    frontColor: Color,
    backColor: Color,
    strokePx: Float
) {
    val topLeft = Offset(center.x - ringRadius, center.y - ringRadius)
    val arcSize = Size(ringRadius * 2f, ringRadius * 2f)
    withTransform({
        rotate(degrees = tiltDeg, pivot = center)
        scale(scaleX = 1f, scaleY = yCompression, pivot = center)
    }) {
        drawArc(
            color = backColor,
            startAngle = spinDeg + 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )
        drawArc(
            color = frontColor,
            startAngle = spinDeg,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF05070D)
@Composable
private fun NeuralCoreSpherePreview() {
    com.example.ui.theme.ProtonTheme(darkTheme = true) {
        Box(modifier = Modifier.size(200.dp), contentAlignment = Alignment.Center) {
            NeuralCoreSphere(
                state = NeuralCoreState.LISTENING,
                size = 176.dp,
                lowRamMode = false,
                onClick = {}
            )
        }
    }
}
