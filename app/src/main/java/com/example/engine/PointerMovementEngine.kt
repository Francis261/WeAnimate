package com.example.engine

import androidx.compose.ui.geometry.Offset
import com.example.data.model.DirectionalControllerConfig
import com.example.data.model.ResponseCurve
import com.example.data.model.VirtualJoystickConfig
import com.example.data.model.VirtualMouseConfig
import com.example.data.model.VirtualTouchpadConfig
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sign

/**
 * Pure frame-rate-independent movement physics for all virtual drawing controllers.
 */
object PointerMovementEngine {

    data class VelocityState(
        val vx: Float = 0f,
        val vy: Float = 0f,
    )

    fun applyResponseCurve(magnitude: Float, curve: ResponseCurve): Float {
        val t = magnitude.coerceIn(0f, 1f)
        return when (curve) {
            ResponseCurve.LINEAR -> t
            ResponseCurve.EASE_IN -> t * t
            ResponseCurve.EASE_OUT -> 1f - (1f - t) * (1f - t)
            ResponseCurve.S_CURVE -> t * t * (3f - 2f * t)
            ResponseCurve.QUADRATIC -> t.pow(2.4f)
        }
    }

    /**
     * Applies smooth dead-zone remapping so output rises cleanly from 0 outside the dead zone.
     */
    fun applyDeadZone(rawX: Float, rawY: Float, deadZone: Float): Offset {
        val dz = deadZone.coerceIn(0f, 0.55f)
        val mag = hypot(rawX, rawY)
        if (mag <= dz || mag < 0.0001f) return Offset.Zero
        val remapped = ((mag - dz) / (1f - dz)).coerceIn(0f, 1f)
        return Offset((rawX / mag) * remapped, (rawY / mag) * remapped)
    }

    /**
     * Advances joystick velocity for frame step [dtSec] with acceleration, deceleration,
     * smoothing, response curve, dead-zone, diagonal constraint, and axis inversion.
     */
    fun stepJoystickVelocity(
        stickX: Float,
        stickY: Float,
        currentVelocity: VelocityState,
        config: VirtualJoystickConfig,
        dtSec: Float,
        precisionMode: Boolean = false,
    ): VelocityState {
        val dt = dtSec.coerceIn(0.001f, 0.1f)
        var inX = stickX.coerceIn(-1f, 1f)
        var inY = stickY.coerceIn(-1f, 1f)

        if (!config.enableDiagonalMovement && (abs(inX) > 0f || abs(inY) > 0f)) {
            if (abs(inX) >= abs(inY)) inY = 0f else inX = 0f
        }
        if (config.invertX) inX = -inX
        if (config.invertY) inY = -inY

        val dzVec = applyDeadZone(inX, inY, config.deadZone)
        val mag = hypot(dzVec.x, dzVec.y)
        val targetVx: Float
        val targetVy: Float

        if (mag <= 0.0001f) {
            targetVx = 0f
            targetVy = 0f
        } else {
            val curved = applyResponseCurve(mag, config.responseCurve)
            val precisionScale = if (precisionMode) 0.28f else 1f
            val baseSpeed = (config.minSpeed + (config.maxSpeed - config.minSpeed) * curved) *
                config.sensitivity.coerceIn(0.15f, 3.0f) * precisionScale
            targetVx = (dzVec.x / mag) * baseSpeed
            targetVy = (dzVec.y / mag) * baseSpeed
        }

        val accelerating = abs(targetVx) > abs(currentVelocity.vx) || abs(targetVy) > abs(currentVelocity.vy)
        val rate = if (accelerating) config.acceleration.coerceIn(1f, 30f) else config.deceleration.coerceIn(1f, 35f)
        val smoothDamp = (1f - config.smoothing.coerceIn(0f, 0.88f)).coerceIn(0.12f, 1f)
        val blend = (rate * dt * smoothDamp).coerceIn(0f, 1f)

        val nextVx = currentVelocity.vx + (targetVx - currentVelocity.vx) * blend
        val nextVy = currentVelocity.vy + (targetVy - currentVelocity.vy) * blend
        return if (hypot(nextVx, nextVy) < 0.0005f && mag <= 0.0001f) {
            VelocityState(0f, 0f)
        } else {
            VelocityState(nextVx, nextVy)
        }
    }

    /**
     * Converts a relative mouse pad finger drag delta (in dp/px units normalized by pad scale)
     * into a cursor delta using speed, acceleration, and smoothing.
     */
    fun computeMouseDelta(
        dxPx: Float,
        dyPx: Float,
        padSizePx: Float,
        config: VirtualMouseConfig,
        precisionMode: Boolean = false,
    ): Offset {
        val normScale = padSizePx.coerceAtLeast(80f)
        val rawDx = dxPx / normScale
        val rawDy = dyPx / normScale
        val mag = hypot(rawDx, rawDy)
        if (mag < 0.00001f) return Offset.Zero
        val accelFactor = (1f + (mag * 18f) * (config.pointerAcceleration.coerceIn(1f, 3f) - 1f)).coerceIn(1f, 3.5f)
        val precisionScale = if (precisionMode) 0.28f else 1f
        val smoothScale = (1f - config.pointerSmoothing.coerceIn(0f, 0.8f) * 0.45f)
        val gain = config.pointerSpeed.coerceIn(0.2f, 3.5f) * accelFactor * precisionScale * smoothScale
        return Offset(rawDx * gain, rawDy * gain)
    }

    /**
     * Converts a touchpad relative finger drag delta into a cursor delta with independent
     * horizontal/vertical sensitivity, pointer speed, acceleration, and precision mode.
     */
    fun computeTouchpadDelta(
        dxPx: Float,
        dyPx: Float,
        padWidthPx: Float,
        padHeightPx: Float,
        config: VirtualTouchpadConfig,
        precisionMode: Boolean = false,
    ): Offset {
        val rawDx = dxPx / padWidthPx.coerceAtLeast(80f)
        val rawDy = dyPx / padHeightPx.coerceAtLeast(60f)
        val mag = hypot(rawDx, rawDy)
        if (mag < 0.00001f) return Offset.Zero
        val accel = (1f + mag * 15f * (config.acceleration.coerceIn(1f, 3f) - 1f)).coerceIn(1f, 3.5f)
        val modeScale = if (precisionMode) config.precisionSensitivity.coerceIn(0.08f, 1f) else 1f
        val speed = config.pointerSpeed.coerceIn(0.2f, 3.5f) * accel * modeScale
        return Offset(
            x = rawDx * config.horizontalSensitivity.coerceIn(0.2f, 3.0f) * speed,
            y = rawDy * config.verticalSensitivity.coerceIn(0.2f, 3.0f) * speed,
        )
    }

    /**
     * Computes a discrete 8-way directional movement vector honoring diagonal normalization
     * and sensitivity.
     */
    fun computeDirectionalStep(
        dirX: Int,
        dirY: Int,
        config: DirectionalControllerConfig,
        precisionMode: Boolean = false,
    ): Offset {
        val sx = dirX.toFloat().sign
        val sy = dirY.toFloat().sign
        if (sx == 0f && sy == 0f) return Offset.Zero
        val isDiag = sx != 0f && sy != 0f
        val diagFactor = if (isDiag) config.diagonalSpeedFactor.coerceIn(0.4f, 1.2f) else 1f
        val precisionFactor = if (precisionMode) 0.25f else 1f
        val step = config.stepSizeNorm.coerceIn(0.001f, 0.08f) *
            config.directionalSensitivity.coerceIn(0.2f, 3.0f) *
            diagFactor * precisionFactor
        return Offset(sx * step, sy * step)
    }
}
