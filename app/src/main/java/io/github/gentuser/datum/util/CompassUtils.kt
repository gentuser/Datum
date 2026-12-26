package io.github.gentuser.datum.util

val CARDINALS_16 = listOf(
    "N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE",
    "S", "SSO", "SO", "OSO", "O", "ONO", "NO", "NNO"
)

fun normalizeAzimuthDeg(azimuthDeg: Float): Float {
    var value = azimuthDeg % 360f
    if (value < 0f) value += 360f
    return value
}

/**
 * Circular exponential moving average for azimuth: interpolates along the
 * shortest arc so 359° -> 0° (and 0° -> 359°) moves a couple of degrees
 * instead of spinning the long way round. [current] null means no sample yet.
 * Returns a normalized 0..360 azimuth; [alpha] in (0, 1] controls inertia —
 * lower values give a heavier, slower compass.
 */
fun smoothAzimuthDeg(current: Float?, targetDeg: Float, alpha: Float = 0.12f): Float {
    val normalizedTarget = normalizeAzimuthDeg(targetDeg)
    if (current == null) return normalizedTarget
    val delta = ((normalizedTarget - current + 540f) % 360f) - 180f
    return normalizeAzimuthDeg(current + delta * alpha)
}

/** Shortest signed angular distance from [current] to [target] in (-180, 180]. */
fun shortestAngleDelta(current: Float, target: Float): Float =
    ((target - current + 540f) % 360f) - 180f

fun cardinalFromAzimuth(azimuthDeg: Float): String {
    val normalized = normalizeAzimuthDeg(azimuthDeg)
    val index = ((normalized + 11.25f) / 22.5f).toInt() % 16
    return CARDINALS_16[index]
}
