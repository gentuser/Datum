package io.github.gentuser.datum.util

import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Converts speed in meters per second to kilometers per hour.
 */
fun mpsToKmh(mps: Float): Float = mps * 3.6f

/**
 * Converts speed in meters per second to knots.
 */
fun mpsToKnots(mps: Float): Float = mps * 1.9438445f

/**
 * Converts frequency in MHz to human-readable Wi-Fi band string.
 */
fun getWifiBandName(freqMhz: Int): String {
    return when (freqMhz) {
        in 2400..2499 -> "2.4 GHz"
        in 4900..5899 -> "5 GHz"
        in 5925..7125 -> "6 GHz"
        else -> if (freqMhz > 0) "$freqMhz MHz" else "N/A"
    }
}

/**
 * Computes approximate sound pressure level in dB SPL from short PCM samples.
 */
fun computeRmsDb(buffer: ShortArray, readSize: Int): Float {
    if (readSize <= 0) return 0f
    var sum = 0.0
    for (i in 0 until readSize) {
        val sample = buffer[i].toDouble()
        sum += sample * sample
    }
    val rms = sqrt(sum / readSize)
    if (rms <= 0.0) return 0f
    val db = 20.0 * log10(rms / 32767.0) + 90.0
    return db.toFloat().coerceIn(0f, 120f)
}

/**
 * Bins 512 PCM samples into 16 frequency spectrum energy bands (approximate FFT bins).
 */
fun computeSpectrumBins(buffer: ShortArray, readSize: Int, binCount: Int = 16): FloatArray {
    val bins = FloatArray(binCount)
    if (readSize <= 0) return bins

    val chunkSize = (readSize / binCount).coerceAtLeast(1)
    for (b in 0 until binCount) {
        var sum = 0.0
        val start = b * chunkSize
        val end = ((b + 1) * chunkSize).coerceAtMost(readSize)
        for (i in start until end) {
            val s = buffer[i].toDouble()
            sum += s * s
        }
        val count = (end - start).coerceAtLeast(1)
        val rms = sqrt(sum / count)
        val norm = (rms / 32767.0).toFloat().coerceIn(0f, 1f)
        bins[b] = norm
    }
    return bins
}

/**
 * Converts elevation and azimuth angles in degrees to polar 2D canvas coordinates (x, y).
 */
fun satellitePolarToCartesian(
    elevationDeg: Float,
    azimuthDeg: Float,
    centerX: Float,
    centerY: Float,
    maxRadius: Float
): Pair<Float, Float> {
    val normElevation = elevationDeg.coerceIn(0f, 90f)
    // 90 deg elevation = zenith (center), 0 deg elevation = horizon (outer edge)
    val r = maxRadius * (1f - (normElevation / 90f))
    val azRad = Math.toRadians((azimuthDeg - 90f).toDouble())
    val x = centerX + (r * cos(azRad)).toFloat()
    val y = centerY + (r * sin(azRad)).toFloat()
    return x to y
}
