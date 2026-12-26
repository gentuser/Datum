package io.github.gentuser.datum

import io.github.gentuser.datum.util.computeRmsDb
import io.github.gentuser.datum.util.computeSpectrumBins
import io.github.gentuser.datum.util.getWifiBandName
import io.github.gentuser.datum.util.mpsToKmh
import io.github.gentuser.datum.util.mpsToKnots
import io.github.gentuser.datum.util.satellitePolarToCartesian
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioAudioUtilsTest {

    @Test
    fun mpsToKmh_convertsCorrectly() {
        assertEquals(36.0f, mpsToKmh(10.0f), 0.001f)
    }

    @Test
    fun mpsToKnots_convertsCorrectly() {
        assertEquals(19.4384f, mpsToKnots(10.0f), 0.01f)
    }

    @Test
    fun getWifiBandName_identifiesBands() {
        assertEquals("2.4 GHz", getWifiBandName(2412))
        assertEquals("5 GHz", getWifiBandName(5180))
        assertEquals("6 GHz", getWifiBandName(6000))
    }

    @Test
    fun computeRmsDb_calculatesDbRange() {
        val silentBuffer = ShortArray(512) { 0 }
        assertEquals(0f, computeRmsDb(silentBuffer, 512), 0.001f)

        val maxBuffer = ShortArray(512) { 32767 }
        val maxDb = computeRmsDb(maxBuffer, 512)
        assertTrue(maxDb in 85f..95f)
    }

    @Test
    fun computeSpectrumBins_returnsArray() {
        val buffer = ShortArray(512) { (it * 50).toShort() }
        val bins = computeSpectrumBins(buffer, 512, 16)
        assertEquals(16, bins.size)
    }

    @Test
    fun satellitePolarToCartesian_zenithIsCenter() {
        val (x, y) = satellitePolarToCartesian(90f, 0f, 100f, 100f, 80f)
        assertEquals(100f, x, 0.01f)
        assertEquals(100f, y, 0.01f)
    }
}
