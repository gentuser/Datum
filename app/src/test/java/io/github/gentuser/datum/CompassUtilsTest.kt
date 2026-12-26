package io.github.gentuser.datum

import io.github.gentuser.datum.util.normalizeAzimuthDeg
import io.github.gentuser.datum.util.shortestAngleDelta
import io.github.gentuser.datum.util.smoothAzimuthDeg
import org.junit.Assert.assertEquals
import org.junit.Test

class CompassUtilsTest {

    @Test
    fun `first sample passes through normalized`() {
        assertEquals(359f, smoothAzimuthDeg(null, 359f), 0.001f)
        assertEquals(10f, smoothAzimuthDeg(null, -350f), 0.001f)
    }

    @Test
    fun `wrap 359 to 1 moves forward not backward`() {
        val smoothed = smoothAzimuthDeg(359f, 1f, alpha = 0.5f)
        // Shortest arc is +2°, half-step lands at 360 -> normalized 0.
        assertEquals(0f, smoothed, 0.001f)
        assertEquals(1f, smoothAzimuthDeg(359f, 1f, alpha = 1f), 0.001f)
    }

    @Test
    fun `wrap 1 to 359 moves backward not forward`() {
        assertEquals(0f, smoothAzimuthDeg(1f, 359f, alpha = 0.5f), 0.001f)
        assertEquals(359f, smoothAzimuthDeg(1f, 359f, alpha = 1f), 0.001f)
    }

    @Test
    fun `default alpha gives inertia`() {
        val smoothed = smoothAzimuthDeg(0f, 90f)
        assertEquals(10.8f, smoothed, 0.001f) // 90 * 0.12
    }

    @Test
    fun `shortestAngleDelta picks the short way`() {
        assertEquals(2f, shortestAngleDelta(359f, 1f), 0.001f)
        assertEquals(-2f, shortestAngleDelta(1f, 359f), 0.001f)
        // Exact antipode: formula reports -180 both ways (equidistant).
        assertEquals(-180f, shortestAngleDelta(0f, 180f), 0.001f)
        assertEquals(-180f, shortestAngleDelta(180f, 0f), 0.001f)
    }

    @Test
    fun `normalize handles negatives and overflow`() {
        assertEquals(0f, normalizeAzimuthDeg(360f), 0.001f)
        assertEquals(350f, normalizeAzimuthDeg(-10f), 0.001f)
    }
}
