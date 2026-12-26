package io.github.gentuser.datum

import io.github.gentuser.datum.util.Instrument
import io.github.gentuser.datum.util.InstrumentSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstrumentSelectionTest {

    @Test
    fun `default selection shows all instruments`() {
        assertEquals(Instrument.entries.toSet(), InstrumentSelection.defaultSelected)
        assertTrue(InstrumentSelection.isAllSelected(InstrumentSelection.defaultSelected))
    }

    @Test
    fun `toggle adds then removes an instrument`() {
        val start = setOf(Instrument.COMPASS)
        assertEquals(
            setOf(Instrument.COMPASS, Instrument.LUX_METER),
            InstrumentSelection.toggle(start, Instrument.LUX_METER)
        )
        assertEquals(
            emptySet<Instrument>(),
            InstrumentSelection.toggle(start, Instrument.COMPASS)
        )
    }

    @Test
    fun `toggleAll selects all then clears`() {
        assertEquals(
            Instrument.entries.toSet(),
            InstrumentSelection.toggleAll(setOf(Instrument.COMPASS))
        )
        assertEquals(
            emptySet<Instrument>(),
            InstrumentSelection.toggleAll(Instrument.entries.toSet())
        )
    }

    @Test
    fun `decode null restores default, stored empty string stays empty`() {
        assertEquals(Instrument.entries.toSet(), InstrumentSelection.decode(null))
        assertEquals(emptySet<Instrument>(), InstrumentSelection.decode(""))
    }

    @Test
    fun `encode decode round trip preserves ordinal order and drops unknown names`() {
        val selected = setOf(Instrument.WIFI_ANALYZER, Instrument.COMPASS, Instrument.LUX_METER)
        val encoded = InstrumentSelection.encode(selected)
        assertEquals("COMPASS,LUX_METER,WIFI_ANALYZER", encoded)
        assertEquals(selected, InstrumentSelection.decode(encoded))
        assertEquals(
            setOf(Instrument.COMPASS),
            InstrumentSelection.decode(" COMPASS ,NOT_A_TOOL")
        )
    }

    @Test
    fun `isAllSelected is false for a partial selection`() {
        assertFalse(InstrumentSelection.isAllSelected(Instrument.entries.toSet() - Instrument.COMPASS))
        assertFalse(InstrumentSelection.isAllSelected(emptySet()))
    }
}
