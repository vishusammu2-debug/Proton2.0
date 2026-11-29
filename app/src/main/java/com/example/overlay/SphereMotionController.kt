package com.example.overlay

import com.example.domain.model.NeuralCoreState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class OrbitParticleSpec(
    val radiusRatio: Float,
    val inclXRad: Float,
    val inclZRad: Float,
    val phaseOffsetRad: Float,
    val speedMul: Float,
    val dotScale: Float
)

/**
 * Pure-Kotlin, zero-allocation continuous 360-degree 3D rotation and orbital motion integrator.
 * Uses delta-time accumulation with exponential smoothing so state transitions
 * (Idle <-> Listening <-> Thinking <-> Speaking <-> Sleep) never produce sudden angle jumps.
 */
class SphereMotionController {

    var sphereYawDeg: Float = 0f
        private set
    var outerTitaniumDeg: Float = 0f
        private set
    var innerHoloDeg: Float = 360f
        private set
    var orbit1Deg: Float = 0f
        private set
    var orbit2Deg: Float = 120f
        private set
    var orbit3Deg: Float = 240f
        private set
    var particlePhaseRad: Float = 0f
        private set
    var pulsePhaseRad: Float = 0f
        private set
    var precessionRad: Float = 0f
        private set

    var brightness: Float = 0.90f
        private set
    var corePulseValue: Float = 0.5f
        private set
    var currentSpeedMultiplier: Float = 1.0f
        private set

    private var smoothedOrbit1Mul: Float = 1.0f
    private var smoothedOrbit2Mul: Float = 1.4f
    private var smoothedOrbit3Mul: Float = 1.8f
    private var smoothedPulseRate: Float = 2.0f

    fun advance(dtSeconds: Float, state: NeuralCoreState) {
        val dt = dtSeconds.coerceIn(0.001f, 0.05f)
        val lerpAlpha = (dt * 4.5f).coerceIn(0f, 1f)

        val targetSpeed: Float
        val targetBrightness: Float
        val targetO1: Float
        val targetO2: Float
        val targetO3: Float
        val targetPulseRate: Float

        when (state) {
            NeuralCoreState.IDLE -> {
                targetSpeed = 1.0f
                targetBrightness = 0.90f
                targetO1 = 1.0f
                targetO2 = 1.45f
                targetO3 = 1.90f
                targetPulseRate = 2.1f
            }
            NeuralCoreState.LISTENING -> {
                targetSpeed = 1.65f
                targetBrightness = 1.0f
                targetO1 = 1.55f
                targetO2 = 2.15f
                targetO3 = 2.80f
                targetPulseRate = 4.4f
            }
            NeuralCoreState.THINKING -> {
                targetSpeed = 2.15f
                targetBrightness = 1.0f
                targetO1 = 2.60f
                targetO2 = 4.10f
                targetO3 = 5.60f
                targetPulseRate = 3.5f
            }
            NeuralCoreState.SPEAKING -> {
                targetSpeed = 1.35f
                targetBrightness = 1.0f
                targetO1 = 1.45f
                targetO2 = 1.95f
                targetO3 = 2.50f
                targetPulseRate = 6.6f
            }
            NeuralCoreState.SLEEP -> {
                targetSpeed = 0.28f
                targetBrightness = 0.36f
                targetO1 = 0.28f
                targetO2 = 0.32f
                targetO3 = 0.38f
                targetPulseRate = 0.85f
            }
            NeuralCoreState.ERROR -> {
                targetSpeed = 1.15f
                targetBrightness = 0.95f
                targetO1 = 1.20f
                targetO2 = 1.65f
                targetO3 = 2.10f
                targetPulseRate = 5.2f
            }
        }

        currentSpeedMultiplier += (targetSpeed - currentSpeedMultiplier) * lerpAlpha
        brightness += (targetBrightness - brightness) * lerpAlpha
        smoothedOrbit1Mul += (targetO1 - smoothedOrbit1Mul) * lerpAlpha
        smoothedOrbit2Mul += (targetO2 - smoothedOrbit2Mul) * lerpAlpha
        smoothedOrbit3Mul += (targetO3 - smoothedOrbit3Mul) * lerpAlpha
        smoothedPulseRate += (targetPulseRate - smoothedPulseRate) * lerpAlpha

        // Continuous 360-degree modulo integration (no resets or jumps)
        sphereYawDeg = wrap360(sphereYawDeg + dt * 34f * currentSpeedMultiplier)
        outerTitaniumDeg = wrap360(outerTitaniumDeg + dt * 24f * currentSpeedMultiplier) // Clockwise
        innerHoloDeg = wrap360(innerHoloDeg - dt * 38f * currentSpeedMultiplier) // Counterclockwise
        orbit1Deg = wrap360(orbit1Deg + dt * 42f * smoothedOrbit1Mul)
        orbit2Deg = wrap360(orbit2Deg - dt * 58f * smoothedOrbit2Mul)
        orbit3Deg = wrap360(orbit3Deg + dt * 74f * smoothedOrbit3Mul)

        val twoPi = (2.0 * PI).toFloat()
        particlePhaseRad = (particlePhaseRad + dt * 1.15f * currentSpeedMultiplier) % twoPi
        pulsePhaseRad = (pulsePhaseRad + dt * smoothedPulseRate) % twoPi
        precessionRad = (precessionRad + dt * 0.72f * currentSpeedMultiplier) % twoPi

        val primaryWave = (sin(pulsePhaseRad.toDouble()).toFloat() + 1f) * 0.5f
        corePulseValue = if (state == NeuralCoreState.SPEAKING) {
            val harmonic = (sin((pulsePhaseRad * 2.3f).toDouble()).toFloat() + 1f) * 0.5f
            (0.65f * primaryWave + 0.35f * harmonic).coerceIn(0f, 1f)
        } else {
            primaryWave
        }
    }

    private fun wrap360(deg: Float): Float {
        val m = deg % 360f
        return if (m < 0f) m + 360f else m
    }

    companion object {
        private const val CAMERA_DISTANCE = 3.2f

        val defaultParticles: List<OrbitParticleSpec> = listOf(
            OrbitParticleSpec(0.76f, 0.42f, 0.15f, 0.0f, 1.0f, 1.0f),
            OrbitParticleSpec(0.68f, -0.58f, 0.45f, 1.1f, 1.25f, 0.9f),
            OrbitParticleSpec(0.80f, 0.85f, -0.30f, 2.3f, 0.85f, 1.1f),
            OrbitParticleSpec(0.54f, -0.25f, -0.75f, 3.4f, 1.40f, 0.85f),
            OrbitParticleSpec(0.72f, 1.05f, 0.62f, 4.2f, 1.10f, 0.95f),
            OrbitParticleSpec(0.46f, 0.30f, -0.45f, 5.1f, 1.55f, 0.8f),
            OrbitParticleSpec(0.82f, -0.92f, -0.18f, 0.7f, 0.92f, 1.05f),
            OrbitParticleSpec(0.60f, 0.65f, 0.88f, 2.9f, 1.32f, 0.88f)
        )

        /**
         * Zero-allocation 3D particle projection writing into pre-allocated [out4] array:
         * out4[0] = screenX, out4[1] = screenY, out4[2] = zNorm (-1..1), out4[3] = perspectiveScale.
         */
        fun projectTiltedPointInto(
            out4: FloatArray,
            thetaRad: Float,
            rNorm: Float,
            spinRad: Float,
            tiltXRad: Float,
            tiltZRad: Float,
            cx: Float,
            cy: Float,
            sphereRadius: Float
        ) {
            val a = (thetaRad + spinRad).toDouble()
            val x0 = rNorm * cos(a).toFloat()
            val z0 = rNorm * sin(a).toFloat()

            val cosX = cos(tiltXRad.toDouble()).toFloat()
            val sinX = sin(tiltXRad.toDouble()).toFloat()
            val y1 = -z0 * sinX
            val z1 = z0 * cosX

            val cosZ = cos(tiltZRad.toDouble()).toFloat()
            val sinZ = sin(tiltZRad.toDouble()).toFloat()
            val x2 = x0 * cosZ - y1 * sinZ
            val y2 = x0 * sinZ + y1 * cosZ

            val clampedZ = z1.coerceIn(-1f, 1f)
            val perspective = CAMERA_DISTANCE / (CAMERA_DISTANCE - clampedZ * 0.72f)
            out4[0] = cx + x2 * sphereRadius * perspective * 0.84f
            out4[1] = cy + y2 * sphereRadius * perspective * 0.84f
            out4[2] = clampedZ
            out4[3] = perspective
        }
    }
}
