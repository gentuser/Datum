package io.github.gentuser.datum

import io.github.gentuser.datum.data.sensors.EmfState
import io.github.gentuser.datum.data.sensors.SolarAlignerState
import io.github.gentuser.datum.data.sensors.SpiritLevelState
import io.github.gentuser.datum.util.HighPassFilter
import io.github.gentuser.datum.util.calculateDistanceMeters
import io.github.gentuser.datum.util.calculateMagnitude
import io.github.gentuser.datum.util.calculateMagneticFluxUt
import io.github.gentuser.datum.util.calculatePanelAzimuthDeg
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
    fun tiltFromGravity_topEdgeRaised_isPositive() {
        // Top edge higher than the bottom edge, screen facing away/up
        // like a solar panel: gy > 0.
        assertEquals(90f, calculateTiltFromGravity(0f, 9.8f, 0f), 0.1f)
        // gz = g * cos(45°), gy = g * sin(45°)
        assertEquals(45f, calculateTiltFromGravity(0f, 6.93f, 6.93f), 0.5f)
        // Solar-panel pose at the default target: gz = g * cos(35°),
        // gy = g * sin(35°) reads +35° (azimuth 180° comes from compass).
        assertEquals(35f, calculateTiltFromGravity(0f, 5.62f, 8.03f), 0.5f)
    }

    @Test
    fun tiltFromGravity_topEdgeLowered_isNegative() {
        // Top edge lower than the bottom edge: gy < 0.
        assertEquals(-90f, calculateTiltFromGravity(0f, -9.8f, 0f), 0.1f)
        // Same magnitude as the raised case, opposite sign — the unsigned
        // acos(|gz|) version folded these two together.
        assertEquals(-45f, calculateTiltFromGravity(0f, -6.93f, 6.93f), 0.5f)
    }

    @Test
    fun tiltFromGravity_rollOnly_returnsZero() {
        // gx is the roll axis and must not affect forward/backward tilt.
        assertEquals(0f, calculateTiltFromGravity(9.8f, 0f, 0f), 0.1f)
    }

    @Test
    fun tiltFromGravity_zeroVector_returnsZero() {
        assertEquals(0f, calculateTiltFromGravity(0f, 0f, 0f), 0.001f)
    }

    @Test
    fun panelAzimuth_topEdgeNorth_panelFacesSouth() {
        // Phone flat on a panel facing South: the top edge points
        // North (raw azimuth 0°), the panel faces South (180°).
        assertEquals(180f, calculatePanelAzimuthDeg(0f), 0.001f)
        // And the reverse: top edge South (180°) = panel facing North (0°).
        assertEquals(0f, calculatePanelAzimuthDeg(180f), 0.001f)
    }

    @Test
    fun panelAzimuth_wrapsAround360() {
        assertEquals(315f, calculatePanelAzimuthDeg(135f), 0.001f)
        assertEquals(179f, calculatePanelAzimuthDeg(359f), 0.001f)
        assertEquals(270f, calculatePanelAzimuthDeg(90f), 0.001f)
        // Negative inputs are normalized: -90° ≡ 270° raw → 90° facing,
        // -180° ≡ 180° raw → 0° facing.
        assertEquals(90f, calculatePanelAzimuthDeg(-90f), 0.001f)
        assertEquals(0f, calculatePanelAzimuthDeg(-180f), 0.001f)
    }

    @Test
    fun panelPose_south35deg_reads180And35() {
        // Verification pose: phone flat on a panel facing South,
        // tilted +35° (top edge higher than bottom edge, screen toward
        // the South sky). Raw compass azimuth follows the top edge
        // (North, 0°); gravity for +35° is gy = g*sin(35°), gz = g*cos(35°).
        val panelAzimuth = calculatePanelAzimuthDeg(0f)
        val tilt = calculateTiltFromGravity(0f, 5.62f, 8.03f)
        assertEquals(180f, panelAzimuth, 0.001f)
        assertEquals(35f, tilt, 0.5f)
        // Against the default Solar South target both deltas are ~0,
        // so the reticle is centered.
        assertEquals(0f, shortestAngleDeltaDeg(180f, panelAzimuth), 0.001f)
        assertEquals(0f, 35f - tilt, 0.5f)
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
