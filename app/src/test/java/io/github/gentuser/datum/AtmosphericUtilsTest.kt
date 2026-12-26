package io.github.gentuser.datum

import io.github.gentuser.datum.util.PressureTrend
import io.github.gentuser.datum.util.calculateDewPointC
import io.github.gentuser.datum.util.calculateHeatIndexC
import io.github.gentuser.datum.util.celsiusToFahrenheit
import io.github.gentuser.datum.util.evaluatePressureTrend
import io.github.gentuser.datum.util.fahrenheitToCelsius
import io.github.gentuser.datum.util.getLuxCategory
import io.github.gentuser.datum.util.metersToFeet
import io.github.gentuser.datum.util.mpsToFeetPerMinute
import io.github.gentuser.datum.util.qnhFromGpsAltitude
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AtmosphericUtilsTest {

    @Test
    fun qnhFromGpsAltitude_seaLevel_returnsPressure() {
        val qnh = qnhFromGpsAltitude(1013.25f, 0.0)
        assertNotNull(qnh)
        assertEquals(1013.25f, qnh!!, 0.1f)
    }

    @Test
    fun qnhFromGpsAltitude_atAltitude_calculatesCorrectQnh() {
        // At 1000m, station pressure is ~898.7 hPa -> sea level QNH should be ~1013.25 hPa
        val qnh = qnhFromGpsAltitude(898.7f, 1000.0)
        assertNotNull(qnh)
        assertEquals(1013.25f, qnh!!, 2.0f)
    }

    @Test
    fun qnhFromGpsAltitude_invalidInput_returnsNull() {
        assertNull(qnhFromGpsAltitude(0f, 100.0))
        assertNull(qnhFromGpsAltitude(1013.25f, Double.NaN))
    }

    @Test
    fun metersToFeet_conversion() {
        assertEquals(3.28084f, metersToFeet(1.0f), 0.001f)
        assertEquals(3280.84, metersToFeet(1000.0), 0.1)
    }

    @Test
    fun mpsToFeetPerMinute_conversion() {
        assertEquals(196.85f, mpsToFeetPerMinute(1.0f), 0.1f)
    }

    @Test
    fun dewPoint_atStandardConditions() {
        // At 20°C and 50% humidity, dew point is ~9.3°C
        val dp = calculateDewPointC(20f, 50f)
        assertNotNull(dp)
        assertEquals(9.3f, dp!!, 0.5f)
    }

    @Test
    fun celsiusFahrenheit_conversions() {
        assertEquals(32f, celsiusToFahrenheit(0f), 0.001f)
        assertEquals(212f, celsiusToFahrenheit(100f), 0.001f)
        assertEquals(0f, fahrenheitToCelsius(32f), 0.001f)
    }

    @Test
    fun heatIndex_lowTemp_returnsSameTemp() {
        val hi = calculateHeatIndexC(20f, 50f)
        assertEquals(20f, hi, 0.001f)
    }

    @Test
    fun luxCategory_returnsExpectedLabel() {
        assertTrue(getLuxCategory(0.5f).contains("Pitch Black"))
        assertTrue(getLuxCategory(300f).contains("Normal Indoor"))
        assertTrue(getLuxCategory(15000f).contains("Direct Sunlight"))
    }

    @Test
    fun pressureTrend_evaluatesRisingAndFalling() {
        val risingHistory = listOf(
            100L to 1010.0f,
            200L to 1010.2f,
            300L to 1010.8f,
            400L to 1011.5f
        )
        assertEquals(PressureTrend.RISING, evaluatePressureTrend(risingHistory))

        val fallingHistory = listOf(
            100L to 1012.0f,
            200L to 1011.8f,
            300L to 1010.8f,
            400L to 1010.1f
        )
        assertEquals(PressureTrend.FALLING, evaluatePressureTrend(fallingHistory))
    }
}
