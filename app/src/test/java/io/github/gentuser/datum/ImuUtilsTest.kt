package io.github.gentuser.datum

import io.github.gentuser.datum.data.sensors.EmfState
import io.github.gentuser.datum.data.sensors.SolarAlignerState
import io.github.gentuser.datum.data.sensors.SpiritLevelState
import io.github.gentuser.datum.util.HighPassFilter
import io.github.gentuser.datum.util.calculateDistanceMeters
import io.github.gentuser.datum.util.calculateMagnitude
import io.github.gentuser.datum.util.calculateMagneticFluxUt
import io.github.gentuser.datum.util.calculatePitchDeg
import io.github.gentuser.datum.util.calculateRollDeg
import io.github.gentuser.datum.util.calculateTiltDeg
import io.github.gentuser.datum.util.calculateTiltFromGravity
import io.github.gentuser.datum.util.mps2ToGForce
import io.github.gentuser.datum.util.shortestAngleDeltaDeg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImuUtilsTest {

    @Test
    fun pitchAndRoll_flatDevice_returnsZero() {
        val pitch = calculatePitchDeg(0f, 0f, 9.8f)
        val roll = calculateRollDeg(0f, 9.8f)
        assertEquals(0f, pitch, 0.1f)
        assertEquals(0f, roll, 0.1f)
    }

    @Test
    fun pitch_tiltedForward_returnsPositive() {
        val pitch = calculatePitchDeg(-5f, 0f, 8.5f)
        assertTrue(pitch > 0f)
    }

    @Test
    fun magnitude_calculatedCorrectly() {
        val mag = calculateMagnitude(3f, 4f, 0f)
        assertEquals(5f, mag, 0.001f)
    }

    @Test
    fun gForce_conversion() {
        val g = mps2ToGForce(9.80665f)
        assertEquals(1.0f, g, 0.001f)
    }

    @Test
    fun magneticFlux_calculatedCorrectly() {
        val flux = calculateMagneticFluxUt(30f, 0f, 40f)
        assertEquals(50f, flux, 0.001f)
    }

    @Test
    fun highPassFilter_removesStaticComponent() {
        val filter = HighPassFilter(0.8f)
        var result = floatArrayOf(0f, 0f, 0f)
        repeat(20) {
            result = filter.filter(0f, 0f, 9.8f)
        }
        assertEquals(0f, result[2], 0.2f)
    }

    @Test
    fun distanceMeters_calculatedFromSteps() {
        val dist = calculateDistanceMeters(1000L, 0.75f)
        assertEquals(750f, dist, 0.001f)
    }

    @Test
    fun shortestAngleDelta_wrapsAround360() {
        assertEquals(10f, shortestAngleDeltaDeg(10f, 0f), 0.001f)
        assertEquals(-10f, shortestAngleDeltaDeg(350f, 0f), 0.001f)
        assertEquals(-20f, shortestAngleDeltaDeg(10f, 30f), 0.001f)
        assertEquals(10f, shortestAngleDeltaDeg(5f, 355f), 0.001f)
    }

    @Test
    fun tiltDeg_flatDevice_returnsZero() {
        val tilt = calculateTiltDeg(0f, 0f)
        assertEquals(0f, tilt, 0.1f)
    }

    @Test
    fun tiltFromGravity_flatScreenUp_returnsZero() {
        assertEquals(0f, calculateTiltFromGravity(0f, 0f, 9.8f), 0.1f)
    }

    @Test
    fun tiltFromGravity_vertical_returns90() {
        assertEquals(90f, calculateTiltFromGravity(9.8f, 0f, 0f), 0.1f)
        assertEquals(90f, calculateTiltFromGravity(0f, 9.8f, 0f), 0.1f)
    }

    @Test
    fun tiltFromGravity_halfTilt_returns45() {
        // gz = g * cos(45°), horizontal component = g * sin(45°)
        assertEquals(45f, calculateTiltFromGravity(6.93f, 0f, 6.93f), 0.5f)
    }

    @Test
    fun tiltFromGravity_screenDownFlat_returnsZero() {
        // Folded to 0..90°: a face-down flat device is the same panel tilt
        // as face-up flat, not 180°.
        assertEquals(0f, calculateTiltFromGravity(0f, 0f, -9.8f), 0.1f)
    }

    @Test
    fun tiltFromGravity_zeroVector_returnsZero() {
        assertEquals(0f, calculateTiltFromGravity(0f, 0f, 0f), 0.001f)
    }

    @Test
    fun spiritLevelState_tareOffsetSubtractsCorrectly() {
        val state = SpiritLevelState(
            pitchDeg = 5.2f,
            rollDeg = -3.1f,
            tarePitchDeg = 5.0f,
            tareRollDeg = -3.0f
        )
        assertEquals(0.2f, state.relativePitchDeg, 0.001f)
        assertEquals(-0.1f, state.relativeRollDeg, 0.001f)
    }

    @Test
    fun emfState_relativeFluxAndAlertThreshold() {
        val state = EmfState(
            fluxUt = 120f,
            tareOffsetUt = 40f,
            alertThresholdUt = 70f
        )
        assertEquals(80f, state.relativeFluxUt, 0.001f)
        assertTrue(state.relativeFluxUt >= state.alertThresholdUt)
    }

    @Test
    fun solarAlignerState_alignmentCheck() {
        val alignedState = SolarAlignerState(
            targetAzimuthDeg = 180f,
            targetTiltDeg = 35f,
            currentAzimuthDeg = 181f,
            currentTiltDeg = 34.5f,
            azimuthDeltaDeg = -1f,
            tiltDeltaDeg = 0.5f,
            isAligned = true
        )
        assertTrue(alignedState.isAligned)

        val misalignedState = SolarAlignerState(
            targetAzimuthDeg = 180f,
            targetTiltDeg = 35f,
            currentAzimuthDeg = 200f,
            currentTiltDeg = 35f,
            azimuthDeltaDeg = -20f,
            tiltDeltaDeg = 0f,
            isAligned = false
        )
        assertFalse(misalignedState.isAligned)
    }
}
