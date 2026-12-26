package io.github.gentuser.datum.util

import kotlin.math.ln
import kotlin.math.pow

enum class PressureTrend(val label: String, val symbol: String) {
    RISING("Rising", "↑"),
    STEADY("Steady", "→"),
    FALLING("Falling", "↓")
}

/**
 * Calculates QNH reference sea level pressure (hPa) given current station pressure (hPa)
 * and known GPS altitude in meters.
 */
fun qnhFromGpsAltitude(pressureHpa: Float, gpsAltitudeM: Double): Float? {
    if (pressureHpa <= 0f || gpsAltitudeM.isNaN() || gpsAltitudeM < -500.0 || gpsAltitudeM > 9000.0) return null
    val term = 1.0 - (gpsAltitudeM / 44330.0)
    if (term <= 0.0) return null
    return (pressureHpa / term.pow(5.255)).toFloat()
}

/**
 * Converts meters to feet.
 */
fun metersToFeet(meters: Float): Float = meters * 3.28084f

/**
 * Converts double meters to feet.
 */
fun metersToFeet(meters: Double): Double = meters * 3.28084

/**
 * Converts meters per second to feet per minute.
 */
fun mpsToFeetPerMinute(mps: Float): Float = mps * 196.85039f

/**
 * Calculates Dew Point in °C using Magnus-Tetens formula.
 */
fun calculateDewPointC(tempC: Float, humidityPercent: Float): Float? {
    if (humidityPercent <= 0f || humidityPercent > 100f) return null
    val a = 17.27f
    val b = 237.7f
    val alpha = ((a * tempC) / (b + tempC)) + ln((humidityPercent / 100f).toDouble()).toFloat()
    val denominator = a - alpha
    if (denominator == 0f) return null
    return (b * alpha) / denominator
}

/**
 * Converts °C to °F.
 */
fun celsiusToFahrenheit(c: Float): Float = c * 1.8f + 32f

/**
 * Converts °F to °C.
 */
fun fahrenheitToCelsius(f: Float): Float = (f - 32f) / 1.8f

/**
 * Calculates Heat Index / Apparent Temperature in °C using Rothfusz regression equation.
 */
fun calculateHeatIndexC(tempC: Float, humidityPercent: Float): Float {
    val tempF = celsiusToFahrenheit(tempC)
    if (tempF < 80f) return tempC

    val rh = humidityPercent.toDouble()
    val t = tempF.toDouble()

    val hiF = -42.379 + 2.04901523 * t + 10.14333127 * rh -
            0.22475541 * t * rh - 6.83783e-3 * t * t -
            5.481717e-2 * rh * rh + 1.22874e-3 * t * t * rh +
            8.5282e-4 * t * rh * rh - 1.99e-6 * t * t * rh * rh

    return fahrenheitToCelsius(hiF.toFloat())
}

/**
 * Returns qualitative lighting level description from illuminance in Lux.
 */
fun getLuxCategory(lux: Float): String {
    return when {
        lux < 1f -> "Pitch Black (< 1 lx)"
        lux < 10f -> "Night / Very Dark (1-10 lx)"
        lux < 100f -> "Dim Indoor (10-100 lx)"
        lux < 500f -> "Normal Indoor (100-500 lx)"
        lux < 2000f -> "Bright Indoor (500-2000 lx)"
        lux < 10000f -> "Daylight / Shade (2000-10000 lx)"
        else -> "Direct Sunlight (> 10000 lx)"
    }
}

/**
 * Evaluates pressure trend over timestamped pressure readings.
 */
fun evaluatePressureTrend(history: List<Pair<Long, Float>>): PressureTrend {
    if (history.size < 4) return PressureTrend.STEADY
    val firstHalfAvg = history.take(history.size / 2).map { it.second }.average()
    val secondHalfAvg = history.takeLast(history.size / 2).map { it.second }.average()
    val delta = secondHalfAvg - firstHalfAvg
    return when {
        delta > 0.15 -> PressureTrend.RISING
        delta < -0.15 -> PressureTrend.FALLING
        else -> PressureTrend.STEADY
    }
}
