package io.github.gentuser.datum.data.sensors

import io.github.gentuser.datum.util.PressureTrend

// Modelli di stato puri, senza dipendenze Android: ogni data class qui e'
// uno StateFlow pubblicato da SensorRepository (o GpsRepository per GpsFix/
// GnssRadarState) e consumato dalle schermate Compose. Le sentinelle
// usate per "nessun dato" sono eterogenee e fragili: Float.MAX_VALUE per
// minLux/minDb, null per altitudini/temperature, 0f per batteryTempC se il
// fallback batteria non legge l'intent (vedi SensorRepository).
// I default booleani di HardwareSensorSupport/DeviceCapabilities per
// hasThermoHygrometer/hasBatteryTemp sono costanti mascherate da capability.
data class SensorInfo(
    val sensorId: String,
    val name: String,
    val vendor: String,
    val type: Int,
    val typeName: String,
    val version: Int,
    val resolution: Float,
    val maxRange: Float,
    val powerUa: Float,
    val minDelayUs: Int,
    val isWakeUpSensor: Boolean,
    val isDynamicSensor: Boolean,
    val fifoMaxEvents: Int,
    val fifoReservedEvents: Int
) {
    val powerMa: Float get() = powerUa / 1000f
}

data class SensorReading(
    val info: SensorInfo,
    val values: FloatArray,
    val timestampNs: Long
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SensorReading) return false
        return info == other.info && values.contentEquals(other.values) && timestampNs == other.timestampNs
    }

    override fun hashCode(): Int {
        var result = info.hashCode()
        result = 31 * result + values.contentHashCode()
        result = 31 * result + timestampNs.hashCode()
        return result
    }
}

data class CompassState(
    val azimuthDeg: Float,
    val pitchDeg: Float,
    val rollDeg: Float
)

data class GpsFix(
    val latitude: Double,
    val longitude: Double,
    val altitudeM: Double,
    val speedMps: Float,
    val accuracyM: Float,
    val satellites: Int,
    val timeMillis: Long
)

// `label` in inglese e' codice morto: la UI usa
// Localization.MagnetometerAccuracy.labelRes(). Il flusso parte da HIGH
// prima di qualsiasi onAccuracyChanged (ottimismo non documentato).
enum class MagnetometerAccuracy(val level: Int, val label: String) {
    UNRELIABLE(0, "UNRELIABLE"),
    LOW(1, "LOW"),
    MEDIUM(2, "MEDIUM"),
    HIGH(3, "HIGH")
}

data class SpiritLevelState(
    val pitchDeg: Float = 0f,
    val rollDeg: Float = 0f,
    val tarePitchDeg: Float = 0f,
    val tareRollDeg: Float = 0f
) {
    val relativePitchDeg: Float get() = pitchDeg - tarePitchDeg
    val relativeRollDeg: Float get() = rollDeg - tareRollDeg
}

enum class SeismographStatus {
    IDLE,
    COUNTDOWN,
    CALIBRATING,
    RECORDING,
    PAUSED
}

data class SeismographSample(
    val timestampMs: Long,
    val x: Float,
    val y: Float,
    val z: Float,
    val magnitude: Float
)

data class SeismographState(
    val status: SeismographStatus = SeismographStatus.IDLE,
    val countdownSeconds: Int = 3,
    val samples: List<SeismographSample> = emptyList(),
    val currentMagnitude: Float = 0f,
    val currentGForce: Float = 0f,
    val peakMagnitude: Float = 0f,
    val peakGForce: Float = 0f,
    val baselineOffset: Float = 0f,
    val scaleMps2: Float = 5.0f,
    val alertThresholdMps2: Float = 2.0f,
    val hasExceededAlert: Boolean = false
)

data class EmfState(
    val fluxUt: Float = 0f,
    val peakUt: Float = 0f,
    val baselineUt: Float = 0f,
    val tareOffsetUt: Float = 0f,
    val alertThresholdUt: Float = 100f,
    val hasExceededAlert: Boolean = false
) {
    val relativeFluxUt: Float get() = (fluxUt - tareOffsetUt).coerceAtLeast(0f)
}

// `name` in inglese: i preset vengono mostrati cosi' anche nelle UI
// localizzate (i nomi dei preset non passano da R.string).
data class SolarAlignerPreset(
    val name: String,
    val targetAzimuthDeg: Float,
    val targetTiltDeg: Float
)

data class SolarAlignerState(
    val targetAzimuthDeg: Float = 180f,
    val targetTiltDeg: Float = 35f,
    val currentAzimuthDeg: Float = 0f,
    val currentTiltDeg: Float = 0f,
    val azimuthDeltaDeg: Float = 0f,
    val tiltDeltaDeg: Float = 0f,
    val isAligned: Boolean = false
)

data class StepCounterState(
    val sessionSteps: Long = 0L,
    val totalHardwareSteps: Long = 0L,
    val initialHardwareSteps: Long? = null,
    val strideLengthMeters: Float = 0.75f,
    val estimatedDistanceMeters: Float = 0f,
    val hasPermission: Boolean = false,
    val usesFallbackDetector: Boolean = false
)

data class VariometerState(
    val gpsAltitudeM: Double? = null,
    val baroAltitudeM: Float? = null,
    val qnhHpa: Float = 1013.25f,
    val verticalSpeedMps: Float = 0f,
    val verticalSpeedFpm: Float = 0f,
    val pressureHistory: List<Pair<Long, Float>> = emptyList(),
    val pressureTrend: PressureTrend = PressureTrend.STEADY
)

data class LuxMeterState(
    val currentLux: Float = 0f,
    val minLux: Float = Float.MAX_VALUE,
    val maxLux: Float = 0f,
    val avgLux: Float = 0f,
    val sampleCount: Long = 0L,
    // Stringa inglese di AtmosphericUtils.getLuxCategory(): la UI la usa
    // solo come sentinel "N/A" e ricalcola la label localizzata via
    // luxCategoryRes() (due scale di soglie duplicate, audit R6).
    val qualitativeLevel: String = "N/A"
)

data class ProximityCounterState(
    val count: Long = 0L,
    val isNear: Boolean = false,
    val distanceCm: Float = 0f,
    val maxRangeCm: Float = 5.0f
)

data class ThermoHygrometerState(
    val ambientTempC: Float? = null,
    val humidityPercent: Float? = null,
    val dewPointC: Float? = null,
    val heatIndexC: Float? = null,
    val batteryTempC: Float? = null,
    val isUsingBatteryFallback: Boolean = false
)

data class GnssSatelliteInfo(
    val svid: Int,
    val constellationType: Int,
    val constellationName: String,
    val elevationDeg: Float,
    val azimuthDeg: Float,
    val cn0DbHz: Float,
    val usedInFix: Boolean
)

data class GnssRadarState(
    val satellites: List<GnssSatelliteInfo> = emptyList(),
    val usedCount: Int = 0,
    val totalCount: Int = 0
)

data class SoundLevelState(
    val currentDb: Float = 0f,
    val minDb: Float = Float.MAX_VALUE,
    val maxDb: Float = 0f,
    val peakDb: Float = 0f,
    val spectrumBins: FloatArray = FloatArray(16),
    val isRecording: Boolean = false,
    val hasPermission: Boolean = false
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SoundLevelState) return false
        return currentDb == other.currentDb &&
                minDb == other.minDb &&
                maxDb == other.maxDb &&
                peakDb == other.peakDb &&
                spectrumBins.contentEquals(other.spectrumBins) &&
                isRecording == other.isRecording &&
                hasPermission == other.hasPermission
    }

    override fun hashCode(): Int {
        var result = currentDb.hashCode()
        result = 31 * result + minDb.hashCode()
        result = 31 * result + maxDb.hashCode()
        result = 31 * result + peakDb.hashCode()
        result = 31 * result + spectrumBins.contentHashCode()
        result = 31 * result + isRecording.hashCode()
        result = 31 * result + hasPermission.hashCode()
        return result
    }
}

data class WifiSignalState(
    val rssiDbm: Int = 0,
    val signalLevel: Int = 0,
    val qualityPercent: Int = 0,
    val linkSpeedMbps: Int = 0,
    val frequencyMhz: Int = 0,
    val bandName: String = "N/A",
    val ssid: String = "N/A",
    val bssid: String = "N/A",
    val isConnected: Boolean = false
)

data class SimSignalInfo(
    /** 0-based SIM slot index. */
    val slotIndex: Int = 0,
    val subscriptionId: Int = -1,
    val operatorName: String = "Unknown",
    /** Real dBm reading, or null when unavailable/invalid (never faked as 0). */
    val signalDbm: Int? = null,
    val signalLevel: Int = 0,
    val networkType: String = "N/A"
)

data class CellularSignalState(
    val networkType: String = "N/A",
    val signalDbm: Int = 0,
    val signalLevel: Int = 0,
    val operatorName: String = "N/A",
    val isConnected: Boolean = false,
    val hasPermission: Boolean = false,
    /** One entry per active SIM (single entry on single-SIM / no-permission fallback). */
    val sims: List<SimSignalInfo> = emptyList()
)

data class DataLogRecord(
    val timestampMs: Long = System.currentTimeMillis(),
    val timestampIso: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val gpsAltitudeM: Double? = null,
    val baroAltitudeM: Float? = null,
    val pressureHpa: Float? = null,
    val azimuthDeg: Float? = null,
    val accelX: Float? = null,
    val accelY: Float? = null,
    val accelZ: Float? = null,
    val magX: Float? = null,
    val magY: Float? = null,
    val magZ: Float? = null,
    val magTotalUt: Float? = null,
    val lux: Float? = null
)

// Error.message e' una stringa inglese mappata a R.string da
// Localization.exportErrorRes() via uguaglianza esatta: un refactor del
// testo rompe la localizzazione in silenzio (audit R6). Nessuna guardia di
// re-entrancy su Exporting: vedi SensorRepository.exportCsvToUriAsync.
sealed interface DataLogExportStatus {
    data object Idle : DataLogExportStatus
    data object Exporting : DataLogExportStatus
    data class Success(val recordCount: Int) : DataLogExportStatus
    data class Error(val message: String) : DataLogExportStatus
}

data class DataLoggingState(
    val isRecording: Boolean = false,
    val recordCount: Int = 0,
    val logRecords: List<DataLogRecord> = emptyList(),
    val startedAtMs: Long? = null,
    val exportStatus: DataLogExportStatus = DataLogExportStatus.Idle
)

data class HardwareSensorSupport(
    val hasCompass: Boolean = false,
    val hasSpiritLevel: Boolean = false,
    val hasArtificialHorizon: Boolean = false,
    val hasSeismograph: Boolean = false,
    val hasMagnetometer: Boolean = false,
    val hasSolarAligner: Boolean = false,
    val hasStepCounter: Boolean = false,
    val hasDualAltimeter: Boolean = false,
    val hasLuxMeter: Boolean = false,
    val hasProximityCounter: Boolean = false,
    val hasThermoHygrometer: Boolean = false,
    val hasGnssRadar: Boolean = true,
    val hasSoundLevelMeter: Boolean = true,
    val hasWifiAnalyzer: Boolean = true,
    val hasCellularInfo: Boolean = true
)

data class DeviceCapabilities(
    val sensorCount: Int = 0,
    val hasGps: Boolean = false,
    val hasMicrophone: Boolean = false,
    val hasWifi: Boolean = false,
    val hasTelephony: Boolean = false,
    val hasCamera: Boolean = false,
    val hasBatteryTemp: Boolean = true,
    val sensorSupport: HardwareSensorSupport = HardwareSensorSupport()
)

// Stringhe in inglese prodotte da SensorRepository.missingFeatures e
// rimappate a R.string da Localization.missingFeatureNameRes/ReasonRes
// con uguaglianza esatta: fragile, da sostituire con enum/sealed (R6).
// `requiredSensor` e' mostrato grezzo (es. "TYPE_MAGNETIC_FIELD").
data class MissingFeatureInfo(
    val featureName: String,
    val requiredSensor: String,
    val reason: String
)
