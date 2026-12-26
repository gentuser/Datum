package io.github.gentuser.datum.util

/** Instruments shown on the Instruments screen, in display order. */
enum class Instrument(val title: String) {
    COMPASS("Compass"),
    SPIRIT_LEVEL("Spirit Level"),
    ATTITUDE_HORIZON("Attitude Horizon"),
    SEISMOGRAPH("Seismograph"),
    EMF_DETECTOR("EMF Detector"),
    SOLAR_ALIGNER("Solar Aligner"),
    STEP_COUNTER("Step Counter"),
    DUAL_ALTIMETER("Dual Altimeter"),
    LUX_METER("Lux Meter"),
    PROXIMITY("Proximity"),
    THERMO_HYGMOMETER("Thermo-Hygrometer"),
    GPS_SPEED_RADAR("GPS Speed & Radar"),
    SOUND_LEVEL_METER("Sound dB Meter"),
    WIFI_ANALYZER("Wi-Fi Analyzer"),
    CELLULAR_INFO("Cellular Info")
}

/** Pure selection logic for the Instruments screen; persisted as enum names. */
object InstrumentSelection {

    /** Shown on first run, matching the previous "All Tools" tab. */
    val defaultSelected: Set<Instrument> = Instrument.entries.toSet()

    fun isAllSelected(selected: Set<Instrument>): Boolean =
        Instrument.entries.all { it in selected }

    fun toggle(selected: Set<Instrument>, instrument: Instrument): Set<Instrument> =
        if (instrument in selected) selected - instrument else selected + instrument

    fun selectAll(): Set<Instrument> = Instrument.entries.toSet()

    /** Selects every instrument, or clears the selection if all are selected. */
    fun toggleAll(selected: Set<Instrument>): Set<Instrument> =
        if (isAllSelected(selected)) emptySet() else selectAll()

    /** Ordinal-ordered, comma-joined enum names. Empty set encodes as "". */
    fun encode(selected: Set<Instrument>): String =
        Instrument.entries.filter { it in selected }.joinToString(",") { it.name }

    /**
     * Null (never persisted) yields [defaultSelected] so a first run shows
     * everything; a stored empty string yields an empty set, preserving an
     * explicit "deselect all".
     */
    fun decode(raw: String?): Set<Instrument> {
        if (raw == null) return defaultSelected
        if (raw.isBlank()) return emptySet()
        return raw.split(",")
            .mapNotNull { runCatching { Instrument.valueOf(it.trim()) }.getOrNull() }
            .toSet()
    }
}
