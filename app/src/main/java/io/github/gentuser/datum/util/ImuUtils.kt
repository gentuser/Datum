package io.github.gentuser.datum.util

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sqrt

const val STANDARD_GRAVITY_MPS2 = 9.80665f

/**
 * Calculates pitch angle in degrees from gravity vector (gx, gy, gz).
 * Range: -90° to +90°.
 */
fun calculatePitchDeg(gx: Float, gy: Float, gz: Float): Float {
    val pitchRad = atan2(-gx.toDouble(), sqrt((gy * gy + gz * gz).toDouble()))
    return Math.toDegrees(pitchRad).toFloat()
}

/**
 * Calculates roll angle in degrees from gravity vector (gx, gy, gz).
 * Range: -180° to +180°.
 */
fun calculateRollDeg(gy: Float, gz: Float): Float {
    val rollRad = atan2(gy.toDouble(), gz.toDouble())
    return Math.toDegrees(rollRad).toFloat()
}

/**
 * Calculates total 3D acceleration or vibration magnitude sqrt(x^2 + y^2 + z^2).
 */
fun calculateMagnitude(x: Float, y: Float, z: Float): Float {
    return sqrt(x * x + y * y + z * z)
}

/**
 * Converts m/s² acceleration to G-force ratio.
 */
fun mps2ToGForce(mps2: Float): Float {
    return mps2 / STANDARD_GRAVITY_MPS2
}

/**
 * Calculates total magnetic flux density in microteslas (µT) from (bx, by, bz).
 */
fun calculateMagneticFluxUt(bx: Float, by: Float, bz: Float): Float {
    return sqrt(bx * bx + by * by + bz * bz)
}

/**
 * High-pass filter to remove static gravity offset from raw accelerometer data.
 * alpha is smoothing factor (typically ~0.8f).
 */
class HighPassFilter(private val alpha: Float = 0.8f) {
    private var gravityX = 0f
    private var gravityY = 0f
    private var gravityZ = 0f

    fun filter(x: Float, y: Float, z: Float): FloatArray {
        gravityX = alpha * gravityX + (1 - alpha) * x
        gravityY = alpha * gravityY + (1 - alpha) * y
        gravityZ = alpha * gravityZ + (1 - alpha) * z

        val linearX = x - gravityX
        val linearY = y - gravityY
        val linearZ = z - gravityZ

        return floatArrayOf(linearX, linearY, linearZ)
    }

    fun reset() {
        gravityX = 0f
        gravityY = 0f
        gravityZ = 0f
    }
}

/**
 * Calculates distance in meters from steps and stride length in meters.
 */
fun calculateDistanceMeters(steps: Long, strideLengthMeters: Float = 0.75f): Float {
    return steps * strideLengthMeters
}

/**
 * Normalizes pitch tilt to 0..90° for aligner tool.
 */
fun calculateTiltDeg(pitchDeg: Float, rollDeg: Float): Float {
    val pitchRad = Math.toRadians(pitchDeg.toDouble())
    val rollRad = Math.toRadians(rollDeg.toDouble())
    // Angle between device normal (z-axis) and vertical UP/DOWN
    val cosTilt = abs(cos(pitchRad) * cos(rollRad))
    val tiltRad = Math.acos(cosTilt.coerceIn(-1.0, 1.0))
    return Math.toDegrees(tiltRad).toFloat()
}

/**
 * Physical tilt of the device screen plane from horizontal, computed
 * directly from the raw gravity vector (gx, gy, gz) — e.g. `TYPE_GRAVITY`
 * or a low-pass filtered `TYPE_ACCELEROMETER` reading:
 *
 *     tilt = acos(clamp(gz / gMag, -1f, 1f))   in degrees
 *
 * 0° = flat horizontal (screen facing up, parallel to the surface),
 * 90° = vertical. Using `|gz|` folds screen-down orientations onto the
 * same 0..90° panel tilt (the angle between the screen plane and the
 * horizontal), so the result always stays in 0..90° and moves smoothly
 * as the device is tilted either way. Returns 0° for a zero vector.
 *
 * Unlike deriving tilt from remapped orientation pitch/roll, this is
 * independent of the azimuth coordinate remapping.
 */
fun calculateTiltFromGravity(gx: Float, gy: Float, gz: Float): Float {
    val gMag = sqrt(gx * gx + gy * gy + gz * gz)
    if (gMag == 0f) return 0f
    val cosTilt = (abs(gz) / gMag).coerceIn(-1f, 1f)
    return Math.toDegrees(Math.acos(cosTilt.toDouble())).toFloat()
}

/**
 * Calculates smallest angle difference between target and current azimuth (handling 0/360 wrap).
 */
fun shortestAngleDeltaDeg(targetDeg: Float, currentDeg: Float): Float {
    var diff = (targetDeg - currentDeg) % 360f
    if (diff > 180f) diff -= 360f
    if (diff < -180f) diff += 360f
    return diff
}
