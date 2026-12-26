package io.github.gentuser.datum

import io.github.gentuser.datum.data.sensors.DataLogRecord
import io.github.gentuser.datum.util.exportRecordsToCsvString
import io.github.gentuser.datum.util.formatIsoTimestamp
import io.github.gentuser.datum.util.formatLogRecordToCsvLine
import io.github.gentuser.datum.util.generateCsvFileName
import io.github.gentuser.datum.util.generateCsvHeader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvUtilsTest {

    @Test
    fun generateCsvHeader_containsExpectedColumns() {
        val header = generateCsvHeader()
        assertTrue(header.contains("timestamp_iso"))
        assertTrue(header.contains("latitude"))
        assertTrue(header.contains("longitude"))
        assertTrue(header.contains("pressure_hpa"))
        assertTrue(header.contains("lux"))
    }

    @Test
    fun formatIsoTimestamp_formatsUtc() {
        val timestamp = 1700000000000L
        val formatted = formatIsoTimestamp(timestamp)
        assertTrue(formatted.endsWith("Z"))
    }

    @Test
    fun formatLogRecordToCsvLine_formatsValues() {
        val record = DataLogRecord(
            timestampMs = 1700000000000L,
            timestampIso = "2023-11-14T22:13:20.000Z",
            latitude = 37.774929,
            longitude = -122.419416,
            gpsAltitudeM = 150.5,
            baroAltitudeM = 148.2f,
            pressureHpa = 1012.35f,
            azimuthDeg = 180.5f,
            accelX = 0.1234f,
            accelY = -0.5678f,
            accelZ = 9.8066f,
            magX = 25.12f,
            magY = -12.34f,
            magZ = 45.67f,
            magTotalUt = 53.5f,
            lux = 350.5f
        )
        val line = formatLogRecordToCsvLine(record)
        assertTrue(line.contains("2023-11-14T22:13:20.000Z"))
        assertTrue(line.contains("37.774929"))
        assertTrue(line.contains("-122.419416"))
        assertTrue(line.contains("1012.35"))
        assertTrue(line.contains("350.5"))
    }

    @Test
    fun exportRecordsToCsvString_includesHeaderAndLines() {
        val records = listOf(
            DataLogRecord(timestampMs = 1000L, timestampIso = "T1", pressureHpa = 1013.25f),
            DataLogRecord(timestampMs = 2000L, timestampIso = "T2", pressureHpa = 1012.00f)
        )
        val csv = exportRecordsToCsvString(records)
        val lines = csv.trim().split('\n')
        assertEquals(3, lines.size)
        assertEquals(generateCsvHeader(), lines[0])
        assertTrue(lines[1].contains("T1"))
        assertTrue(lines[2].contains("T2"))
    }

    @Test
    fun generateCsvFileName_formatsUtcCsvName() {
        val fileName = generateCsvFileName(1700000000000L)
        assertEquals("datum_log_20231114_221320.csv", fileName)
    }

    @Test
    fun formatLogRecordToCsvLine_handlesMissingSensorsAsEmptyCells() {
        val record = DataLogRecord(timestampMs = 1000L, timestampIso = "T1")
        val line = formatLogRecordToCsvLine(record)
        assertEquals("T1,1000,,,,,,,,,,,,,,", line)
    }
}
