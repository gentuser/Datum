package io.github.gentuser.datum

import io.github.gentuser.datum.util.DEFAULT_QNH_HPA
import io.github.gentuser.datum.util.barometricAltitudeM
import io.github.gentuser.datum.util.cardinalFromAzimuth
import io.github.gentuser.datum.util.normalizeAzimuthDeg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SensorMathTest {

    @Test
    fun normalizeAzimuth_wrapsNegativeAndOver360() {
        assertEquals(0f, normalizeAzimuthDeg(0f), 0.001f)
        assertEquals(0f, normalizeAzimuthDeg(360f), 0.001f)
        assertEquals(350f, normalizeAzimuthDeg(-10f), 0.001f)
        assertEquals(10f, normalizeAzimuthDeg(370f), 0.001f)
        assertEquals(359f, normalizeAzimuthDeg(-1f), 0.001f)
    }

    @Test
    fun cardinalFromAzimuth_returnsExpectedItalianCardinals() {
        assertEquals("N", cardinalFromAzimuth(0f))
        assertEquals("NNE", cardinalFromAzimuth(22.5f))
        assertEquals("NE", cardinalFromAzimuth(45f))
        assertEquals("E", cardinalFromAzimuth(90f))
        assertEquals("SSO", cardinalFromAzimuth(202.5f))
        assertEquals("SO", cardinalFromAzimuth(225f))
        assertEquals("O", cardinalFromAzimuth(270f))
        assertEquals("N", cardinalFromAzimuth(359f))
        assertEquals("N", cardinalFromAzimuth(-0.5f))
        assertEquals("N", cardinalFromAzimuth(720f))
    }

    @Test
    fun barometricAltitude_atQnh_isZero() {
        val alt = barometricAltitudeM(DEFAULT_QNH_HPA, DEFAULT_QNH_HPA)
        assertTrue(alt != null && abs(alt!!) < 0.01f)
    }

    @Test
    fun barometricAltitude_lowerPressure_isHigher() {
        val seaLevel = barometricAltitudeM(1013.25f, 1013.25f)!!
        val highPressure = barometricAltitudeM(900f, 1013.25f)!!
        assertTrue(highPressure > seaLevel)
    }

    @Test
    fun barometricAltitude_nonPositive_returnsNull() {
        assertNull(barometricAltitudeM(0f, 1013.25f))
        assertNull(barometricAltitudeM(-1f, 1013.25f))
        assertNull(barometricAltitudeM(1013.25f, 0f))
        assertNull(barometricAltitudeM(1013.25f, -10f))
    }
}
