package io.github.gentuser.datum.util

const val DEFAULT_QNH_HPA = 1013.25f

fun barometricAltitudeM(pressureHpa: Float, qnhHpa: Float): Float? {
    if (pressureHpa <= 0f || qnhHpa <= 0f) return null
    return (44330f * (1f - Math.pow((pressureHpa / qnhHpa).toDouble(), 1.0 / 5.255).toFloat()))
}
