package io.github.gentuser.datum

import io.github.gentuser.datum.util.EmaFilter
import io.github.gentuser.datum.util.RateGate
import io.github.gentuser.datum.util.deadbanded
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SensorUiFiltersTest {

    @Test
    fun `ema first sample passes through untouched`() {
        val filter = EmaFilter(alpha = 0.12f)
        assertNull(filter.value)
        assertEquals(42f, filter.update(42f), 0.001f)
        assertEquals(42f, filter.value!!, 0.001f)
    }

    @Test
    fun `ema moves alpha of the way toward the sample`() {
        val filter = EmaFilter(alpha = 0.5f)
        filter.update(0f)
        assertEquals(50f, filter.update(100f), 0.001f)
        assertEquals(75f, filter.update(100f), 0.001f)
    }

    @Test
    fun `ema converges on a constant target`() {
        val filter = EmaFilter(alpha = 0.18f)
        filter.update(0f)
        repeat(200) { filter.update(90f) }
        assertEquals(90f, filter.value!!, 0.01f)
    }

    @Test
    fun `ema reset clears the running value`() {
        val filter = EmaFilter(alpha = 0.5f)
        filter.update(10f)
        filter.reset()
        assertNull(filter.value)
        assertEquals(99f, filter.update(99f), 0.001f)
    }

    @Test
    fun `rate gate first call always allows`() {
        val gate = RateGate(33L, clock = { 0L })
        assertTrue(gate.allow())
    }

    @Test
    fun `rate gate blocks calls within the interval`() {
        var now = 1000L
        val gate = RateGate(33L, clock = { now })
        assertTrue(gate.allow())
        now += 32L
        assertFalse(gate.allow())
    }

    @Test
    fun `rate gate allows again once the interval elapses`() {
        var now = 1000L
        val gate = RateGate(33L, clock = { now })
        assertTrue(gate.allow())
        now += 33L
        assertTrue(gate.allow())
        now += 33L
        assertTrue(gate.allow())
    }

    @Test
    fun `rate gate reset allows the next call immediately`() {
        val gate = RateGate(33L, clock = { 0L })
        assertTrue(gate.allow())
        assertFalse(gate.allow())
        gate.reset()
        assertTrue(gate.allow())
    }

    @Test
    fun `deadband returns the new value when no previous value exists`() {
        assertEquals(5f, 5f.deadbanded(previous = null, minDelta = 1f), 0.001f)
    }

    @Test
    fun `deadband holds the previous value within the delta`() {
        assertEquals(10f, 10.2f.deadbanded(previous = 10f, minDelta = 0.3f), 0.001f)
        assertEquals(10f, 9.8f.deadbanded(previous = 10f, minDelta = 0.3f), 0.001f)
    }

    @Test
    fun `deadband passes the new value beyond the delta`() {
        assertEquals(10.5f, 10.5f.deadbanded(previous = 10f, minDelta = 0.3f), 0.001f)
        assertEquals(10.3f, 10.3f.deadbanded(previous = 10f, minDelta = 0.3f), 0.001f)
    }
}
