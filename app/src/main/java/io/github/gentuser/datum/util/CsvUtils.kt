package io.github.gentuser.datum.util

import io.github.gentuser.datum.data.sensors.DataLogRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val isoDateFormat = ThreadLocal.withInitial {
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
}

private val fileNameDateFormat = ThreadLocal.withInitial {
    SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
}

fun formatIsoTimestamp(timestampMs: Long): String {
    return isoDateFormat.get()!!.format(Date(timestampMs))
}

fun generateCsvFileName(timestampMs: Long = System.currentTimeMillis()): String {
    val stamp = fileNameDateFormat.get()!!.format(Date(timestampMs))
    return "datum_log_$stamp.csv"
}

fun generateCsvHeader(): String {
    return "timestamp_iso,timestamp_ms,latitude,longitude,gps_alt_m,baro_alt_m,pressure_hpa,azimuth_deg,accel_x,accel_y,accel_z,mag_x,mag_y,mag_z,mag_total_ut,lux"
}

fun formatLogRecordToCsvLine(record: DataLogRecord): String {
    return buildString {
        append(record.timestampIso)
        append(',')
        append(record.timestampMs)
        append(',')
        append(record.latitude?.let { "%.6f".format(Locale.US, it) } ?: "")
        append(',')
        append(record.longitude?.let { "%.6f".format(Locale.US, it) } ?: "")
        append(',')
        append(record.gpsAltitudeM?.let { "%.2f".format(Locale.US, it) } ?: "")
        append(',')
        append(record.baroAltitudeM?.let { "%.2f".format(Locale.US, it) } ?: "")
        append(',')
        append(record.pressureHpa?.let { "%.2f".format(Locale.US, it) } ?: "")
        append(',')
        append(record.azimuthDeg?.let { "%.1f".format(Locale.US, it) } ?: "")
        append(',')
        append(record.accelX?.let { "%.4f".format(Locale.US, it) } ?: "")
        append(',')
        append(record.accelY?.let { "%.4f".format(Locale.US, it) } ?: "")
        append(',')
        append(record.accelZ?.let { "%.4f".format(Locale.US, it) } ?: "")
        append(',')
        append(record.magX?.let { "%.2f".format(Locale.US, it) } ?: "")
        append(',')
        append(record.magY?.let { "%.2f".format(Locale.US, it) } ?: "")
        append(',')
        append(record.magZ?.let { "%.2f".format(Locale.US, it) } ?: "")
        append(',')
        append(record.magTotalUt?.let { "%.2f".format(Locale.US, it) } ?: "")
        append(',')
        append(record.lux?.let { "%.1f".format(Locale.US, it) } ?: "")
    }
}

fun exportRecordsToCsvString(records: List<DataLogRecord>): String {
    val sb = StringBuilder()
    sb.append(generateCsvHeader()).append('\n')
    records.forEach { record ->
        sb.append(formatLogRecordToCsvLine(record)).append('\n')
    }
    return sb.toString()
}
