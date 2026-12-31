package io.github.gentuser.datum.data.sensors

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.Uri
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.telephony.CellSignalStrength
import android.telephony.CellSignalStrengthCdma
import android.telephony.CellSignalStrengthGsm
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthNr
import android.telephony.CellSignalStrengthTdscdma
import android.telephony.CellSignalStrengthWcdma
import android.telephony.SignalStrength
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import java.util.concurrent.ConcurrentHashMap
import androidx.core.content.ContextCompat
import io.github.gentuser.datum.util.DEFAULT_QNH_HPA
import io.github.gentuser.datum.util.HighPassFilter
import io.github.gentuser.datum.util.barometricAltitudeM
import io.github.gentuser.datum.util.calculateDewPointC
import io.github.gentuser.datum.util.smoothAzimuthDeg
import io.github.gentuser.datum.util.calculateDistanceMeters
import io.github.gentuser.datum.util.calculateHeatIndexC
import io.github.gentuser.datum.util.calculateMagnitude
import io.github.gentuser.datum.util.calculateMagneticFluxUt
import io.github.gentuser.datum.util.calculatePanelAzimuthDeg
import io.github.gentuser.datum.util.calculatePitchDeg
import io.github.gentuser.datum.util.calculateRollDeg
import io.github.gentuser.datum.util.calculateTiltFromGravity
import io.github.gentuser.datum.util.computeRmsDb
import io.github.gentuser.datum.util.computeSpectrumBins
import io.github.gentuser.datum.util.evaluatePressureTrend
import io.github.gentuser.datum.util.exportRecordsToCsvString
import io.github.gentuser.datum.util.formatIsoTimestamp
import io.github.gentuser.datum.util.getLuxCategory
import io.github.gentuser.datum.util.EmaFilter
import io.github.gentuser.datum.util.RateGate
import io.github.gentuser.datum.util.deadbanded
import io.github.gentuser.datum.util.getWifiBandName
import io.github.gentuser.datum.util.mps2ToGForce
import io.github.gentuser.datum.util.mpsToFeetPerMinute
import io.github.gentuser.datum.util.qnhFromGpsAltitude
import io.github.gentuser.datum.util.shortestAngleDeltaDeg
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max

/**
 * God-object del layer hardware: unico [SensorEventListener] per tutti i
 * sensori fisici, più polling Wi-Fi/telefonia, microfono e data logger CSV.
 *
 * Flusso dati (vedi anche DashboardViewModel / MainActivity.DatumApp):
 *  - `MainActivity` chiama [start] su ON_START e [stop] su ON_STOP.
 *  - [onSensorChanged] alimenta filtri EMA e [RateGate] per canale e pubblica
 *    gli stati derivati come [StateFlow] (`compassState`, `spiritLevelState`,
 *    `seismographState`, `emfState`, `solarAlignerState`, `stepCounterState`,
 *    `variometerState`, `luxMeterState`, `proximityCounterState`,
 *    `thermoHygrometerState`, `readings`, `pressureHpa`, `qnhHpa`).
 *  - [startRadioPolling] (Dispatchers.IO, ogni 2 s) pubblica
 *    `wifiSignalState` / `cellularSignalState`.
 *  - [startSoundLevelMeter] (Dispatchers.IO) pubblica `soundLevelState`.
 *  - [startDataLogging] (Dispatchers.Default, ogni 500 ms) pubblica
 *    `dataLoggingState`, campionando l'ultimo [GpsFix] via lambda.
 *
 * ATTENZIONE — confinamento thread (audit):
 *  - I callback sensore non passano un Handler esplicito: il codice non
 *    garantisce che arrivino sempre sul main thread.
 *  - `audioJob`, `radioJob` e `loggingJob` girano su IO/Default e toccano
 *    stato mutabile non sincronizzato (`soundDbFilter`, `soundGate`,
 *    `pendingSound*`, `telephonyCallbacks`) anche letto/resettato dalla UI.
 *    I filtri EMA/RateGate dichiarano esplicitamente "not thread-safe".
 *  - [start] registra i sensori ma NON riavvia audio/logging/sismografo
 *    interrotti da [stop]; i filtri EMA e gli ultimi vettori
 *    (`lastAccelerometer`, `lastMagnetometer`, `lastGravity`) non vengono
 *    resettati al riavvio.
 *
 * Costruito una sola volta per ViewModel (vedi `DashboardViewModel.init`):
 * `sensors`, `hardwareSupport` e `missingFeatures` sono snapshot calcolati
 * in costruzione, quindi sensori dinamici aggiunti dopo non compaiono mai.
 * Usa sempre `applicationContext`: non trattenere il Context dell'Activity.
 */
class SensorRepository(
    private val context: Context,
    private val scope: CoroutineScope
) : SensorEventListener {

    private val sensorManager =
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private val wifiManager =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    private val telephonyManager =
        context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager

    private val subscriptionManager =
        context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as SubscriptionManager

    private val packageManager = context.packageManager

    val sensors: List<SensorInfo> = sensorManager.getSensorList(Sensor.TYPE_ALL)
        .map { it.toSensorInfo() }

    val hardwareSupport = HardwareSensorSupport(
        hasCompass = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null ||
                (sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null &&
                 sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null),
        hasSpiritLevel = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY) != null ||
                sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null,
        hasArtificialHorizon = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null ||
                sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null ||
                (sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null &&
                 sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null),
        hasSeismograph = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION) != null ||
                sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null,
        hasMagnetometer = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null,
        hasSolarAligner = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null ||
                (sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null &&
                 sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null),
        hasStepCounter = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null ||
                sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR) != null ||
                sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null,
        hasDualAltimeter = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE) != null,
        hasLuxMeter = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT) != null,
        hasProximityCounter = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY) != null,
        hasThermoHygrometer = true,
        hasGnssRadar = packageManager.hasSystemFeature(PackageManager.FEATURE_LOCATION_GPS),
        hasSoundLevelMeter = packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE),
        hasWifiAnalyzer = packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI),
        hasCellularInfo = packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
    )

    val deviceCapabilities = DeviceCapabilities(
        sensorCount = sensors.size,
        hasGps = packageManager.hasSystemFeature(PackageManager.FEATURE_LOCATION_GPS),
        hasMicrophone = packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE),
        hasWifi = packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI),
        hasTelephony = packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY),
        hasCamera = packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY),
        hasBatteryTemp = true,
        sensorSupport = hardwareSupport
    )

    val missingFeatures: List<MissingFeatureInfo> = buildList {
        if (!hardwareSupport.hasCompass) add(MissingFeatureInfo("Compass & Azimuth", "TYPE_ROTATION_VECTOR / TYPE_MAGNETIC_FIELD", "Rotation Vector / Magnetometer not present."))
        if (!hardwareSupport.hasSpiritLevel) add(MissingFeatureInfo("Spirit Level / Inclinometer", "TYPE_GRAVITY / TYPE_ACCELEROMETER", "Gravity / Accelerometer not present."))
        if (!hardwareSupport.hasArtificialHorizon) add(MissingFeatureInfo("Artificial Horizon", "TYPE_GYROSCOPE / TYPE_ROTATION_VECTOR", "Gyroscope / Rotation Vector not present."))
        if (!hardwareSupport.hasSeismograph) add(MissingFeatureInfo("Seismograph & Vibrometer", "TYPE_LINEAR_ACCELERATION / TYPE_ACCELEROMETER", "Linear Acceleration sensor not present."))
        if (!hardwareSupport.hasMagnetometer) add(MissingFeatureInfo("Metal & EMF Detector", "TYPE_MAGNETIC_FIELD", "Magnetometer sensor not present."))
        if (!hardwareSupport.hasSolarAligner) add(MissingFeatureInfo("Solar / Antenna Aligner", "TYPE_ROTATION_VECTOR", "Rotation Vector sensor not present."))
        if (!hardwareSupport.hasStepCounter) add(MissingFeatureInfo("Step Counter", "TYPE_STEP_COUNTER / TYPE_STEP_DETECTOR", "Step counter/detector hardware not present."))
        if (!hardwareSupport.hasDualAltimeter) add(MissingFeatureInfo("Barometric Altimeter & Variometer", "TYPE_PRESSURE", "Barometer pressure sensor not present."))
        if (!hardwareSupport.hasLuxMeter) add(MissingFeatureInfo("Lux Light Meter", "TYPE_LIGHT", "Ambient light sensor not present."))
        if (!hardwareSupport.hasProximityCounter) add(MissingFeatureInfo("Proximity Counter", "TYPE_PROXIMITY", "Proximity optical sensor not present."))
        if (sensorManager.getDefaultSensor(Sensor.TYPE_AMBIENT_TEMPERATURE) == null) add(MissingFeatureInfo("Ambient Temperature", "TYPE_AMBIENT_TEMPERATURE", "Ambient temperature sensor not present (using Battery Temp fallback)."))
    }

    private val _readings = MutableStateFlow<Map<String, SensorReading>>(emptyMap())
    val readings: StateFlow<Map<String, SensorReading>> = _readings.asStateFlow()

    private val _compassState = MutableStateFlow<CompassState?>(null)
    val compassState: StateFlow<CompassState?> = _compassState.asStateFlow()

    private val _magnetometerAccuracy = MutableStateFlow(MagnetometerAccuracy.HIGH)
    val magnetometerAccuracy: StateFlow<MagnetometerAccuracy> = _magnetometerAccuracy.asStateFlow()

    private val _spiritLevelState = MutableStateFlow(SpiritLevelState())
    val spiritLevelState: StateFlow<SpiritLevelState> = _spiritLevelState.asStateFlow()

    private val _seismographState = MutableStateFlow(SeismographState())
    val seismographState: StateFlow<SeismographState> = _seismographState.asStateFlow()

    private val _emfState = MutableStateFlow(EmfState())
    val emfState: StateFlow<EmfState> = _emfState.asStateFlow()

    private val _solarAlignerState = MutableStateFlow(SolarAlignerState())
    val solarAlignerState: StateFlow<SolarAlignerState> = _solarAlignerState.asStateFlow()

    private val _stepCounterState = MutableStateFlow(StepCounterState())
    val stepCounterState: StateFlow<StepCounterState> = _stepCounterState.asStateFlow()

    private val _variometerState = MutableStateFlow(VariometerState())
    val variometerState: StateFlow<VariometerState> = _variometerState.asStateFlow()

    private val _luxMeterState = MutableStateFlow(LuxMeterState())
    val luxMeterState: StateFlow<LuxMeterState> = _luxMeterState.asStateFlow()

    private val _proximityCounterState = MutableStateFlow(ProximityCounterState())
    val proximityCounterState: StateFlow<ProximityCounterState> = _proximityCounterState.asStateFlow()

    private val _thermoHygrometerState = MutableStateFlow(ThermoHygrometerState())
    val thermoHygrometerState: StateFlow<ThermoHygrometerState> = _thermoHygrometerState.asStateFlow()

    private val _soundLevelState = MutableStateFlow(SoundLevelState())
    val soundLevelState: StateFlow<SoundLevelState> = _soundLevelState.asStateFlow()

    private val _wifiSignalState = MutableStateFlow(WifiSignalState())
    val wifiSignalState: StateFlow<WifiSignalState> = _wifiSignalState.asStateFlow()

    private val _cellularSignalState = MutableStateFlow(CellularSignalState())
    val cellularSignalState: StateFlow<CellularSignalState> = _cellularSignalState.asStateFlow()

    private val _dataLoggingState = MutableStateFlow(DataLoggingState())
    val dataLoggingState: StateFlow<DataLoggingState> = _dataLoggingState.asStateFlow()

    private val _pressureHpa = MutableStateFlow<Float?>(null)
    val pressureHpa: StateFlow<Float?> = _pressureHpa.asStateFlow()

    private val _qnhHpa = MutableStateFlow(DEFAULT_QNH_HPA)
    val qnhHpa: StateFlow<Float> = _qnhHpa.asStateFlow()

    val barometricAltitudeM: StateFlow<Float?> = combine(pressureHpa, qnhHpa) { pressure, qnh ->
        if (pressure == null) null else barometricAltitudeM(pressure, qnh)
    }.stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
        initialValue = null
    )

    private var lastAccelerometer: FloatArray? = null
    private var lastMagnetometer: FloatArray? = null
    // Latest gravity vector: raw TYPE_GRAVITY when available, otherwise a
    // low-pass filtered TYPE_ACCELEROMETER vector (see updateGravityFallback).
    // Solar-aligner tilt is computed from this directly, not from the
    // remapped compass pitch/roll.
    private var lastGravity: FloatArray? = null
    private val highPassFilter = HighPassFilter(0.85f)

    // UI cadence / smoothing: raw events still feed the filters and peak
    // trackers, but StateFlows are only rewritten when their gate opens.
    // Drop-based: a gate miss discards that sample for UI purposes; the
    // next emission carries the newest smoothed value.
    private val pendingReadings = mutableMapOf<String, SensorReading>()
    private val readingsGate = RateGate(READINGS_INTERVAL_MS)

    private val compassPitchFilter = EmaFilter(0.18f)
    private val compassRollFilter = EmaFilter(0.18f)
    private val compassGate = RateGate(33L)
    private val solarAlignerGate = RateGate(33L)
    // Solar aligner smoothing: circular EMA for azimuth (alpha 0.08) so
    // 0°/360° crossings glide along the shortest arc, and scalar EMA for
    // tilt at the same alpha 0.08. The low alpha gives the reticle and the
    // AZIMUT / INCLINAZIONE readouts physical inertia, so holding the
    // phone by hand does not jitter them. Null azimuth means "no sample
    // yet" — the first reading passes through untouched.
    private var solarAzimuthDeg: Float? = null
    private val solarTiltFilter = EmaFilter(0.08f)

    private val spiritPitchFilter = EmaFilter(0.18f)
    private val spiritRollFilter = EmaFilter(0.18f)
    private val spiritGate = RateGate(33L)

    private val seismographBuffer = ArrayDeque<SeismographSample>()
    private val seismographGate = RateGate(33L)
    private var pendingPeakMagnitude = 0f
    private var pendingPeakGForce = 0f
    private var pendingAlert = false

    private val emfFluxFilter = EmaFilter(0.12f)
    private val emfGate = RateGate(200L)
    private var pendingEmfPeakUt = 0f

    private val pressureFilter = EmaFilter(0.12f)
    private val pressureGate = RateGate(200L)

    private val luxFilter = EmaFilter(0.15f)
    private val luxGate = RateGate(200L)

    private val soundDbFilter = EmaFilter(0.15f)
    private val soundGate = RateGate(200L)
    private var pendingSoundMin: Float? = null
    private var pendingSoundMax = 0f
    private var pendingSoundPeak = 0f

    private val thermoGate = RateGate(200L)

    private var countdownJob: Job? = null
    private val calibrationSamples = mutableListOf<Float>()

    private var lastStepDetectorTimestampMs = 0L

    private val altitudeSamples = mutableListOf<Pair<Long, Float>>()
    private val pressureHistory = mutableListOf<Pair<Long, Float>>()

    private var previousProximityIsNear: Boolean? = null
    private val proximityGate = RateGate(33L)
    private var pendingProximityCount: Long? = null
    // Binary proximity sensors only ever report 0f (near) or maximumRange
    // (far); an intermediate reading proves this one is continuous.
    private var proximityIsBinary: Boolean? = null

    private var audioJob: Job? = null
    private var radioJob: Job? = null

    // Latest SignalStrength per subscriptionId, fed by TelephonyCallback
    // registrations (API 31+). The 2 s poll reads from this cache.
    private val signalStrengthBySubId = ConcurrentHashMap<Int, SignalStrength>()
    private val telephonyCallbacks = mutableMapOf<Int, TelephonyCallback>()
    private var loggingJob: Job? = null

    private var running = false

    fun setQnh(value: Float) {
        if (value > 0f) {
            _qnhHpa.value = value
            _variometerState.value = _variometerState.value.copy(qnhHpa = value)
        }
    }

    /**
     * Avvia sensori + radio polling + fallback temperatura batteria.
     * Idempotente via [running]. Chiamato solo da `DatumApp` su ON_START:
     * non riavvia audio/logging/sismografo interrotti da [stop] e non
     * resetta filtri EMA/gate/vettori cached — lo stato si riavvia “sporco”.
     * Il ritorno di `registerListener` viene ignorato (es. permesso
     * ACTIVITY_RECOGNITION mancante su TYPE_STEP_COUNTER/DETECTOR).
     */
    fun start() {
        if (running) return
        running = true
        // Drop the stale near/far edge state so an object already in range
        // at (re)start does not count as a fresh approach.
        previousProximityIsNear = null
        pendingProximityCount = null
        sensorManager.getSensorList(Sensor.TYPE_ALL).forEach { sensor ->
            // High-rate channels get GAME cadence so smoothing/peaks see the
            // true signal; slow sensors keep UI cadence (or NORMAL for
            // barometer/light). UI emission is still gated in onSensorChanged.
            val delay = when (sensor.type) {
                Sensor.TYPE_ACCELEROMETER,
                Sensor.TYPE_LINEAR_ACCELERATION,
                Sensor.TYPE_GRAVITY,
                Sensor.TYPE_ROTATION_VECTOR,
                Sensor.TYPE_MAGNETIC_FIELD,
                Sensor.TYPE_GYROSCOPE -> SensorManager.SENSOR_DELAY_GAME
                Sensor.TYPE_PRESSURE,
                Sensor.TYPE_LIGHT -> SensorManager.SENSOR_DELAY_NORMAL
                // Proximity is a low-rate, edge-triggered sensor: UI cadence
                // is ample and keeps the near/far state fresh without churn.
                Sensor.TYPE_PROXIMITY -> SensorManager.SENSOR_DELAY_UI
                else -> SensorManager.SENSOR_DELAY_UI
            }
            sensorManager.registerListener(this, sensor, delay)
        }
        updateBatteryTemperatureFallback()
        startRadioPolling()
    }

    /**
     * Idempotent full teardown: sensors, audio, radio polling, logging, countdown.
     * Chiamato su ON_STOP, onDispose e onCleared (i richiami extra sono no-op
     * perche' [running] e' gia' false). NOTE (audit R2): cancella
     * [countdownJob] ma non riporta `SeismographStatus` a IDLE — se ON_STOP
     * arriva durante COUNTDOWN/CALIBRATING, la UI resta bloccata su
     * “Starting in 3…” a ripresa. `radioJob?.cancel()` non fa join: il loop
     * puo' completare un giro di `updateCellularInfo()` dopo
     * `unregisterAllTelephonyCallbacks()`.
     */
    fun stop() {
        if (!running) return
        running = false
        sensorManager.unregisterListener(this)
        countdownJob?.cancel()
        countdownJob = null
        stopSoundLevelMeter()
        stopDataLogging()
        unregisterAllTelephonyCallbacks()
        radioJob?.cancel()
        radioJob = null
    }

    // Entry point di tutti i sensori. Nessun Handler: il thread di consegna
    // non e' garantito dal codice. Alcuni rami sotto usano indexing diretto
    // (event.values[0]/[1]/[2], es. TYPE_GRAVITY/ACCELEROMETER) mentre altri
    // usano getOrNull: un evento con array corto crasherebbe qui.
    override fun onSensorChanged(event: SensorEvent) {
        val info = event.sensor.toSensorInfo()
        val reading = SensorReading(
            info = info,
            values = event.values.copyOf(),
            timestampNs = event.timestamp
        )
        // Raw readings feed the data logger at full rate; the public
        // StateFlow is republished as a copy at most every 100 ms.
        pendingReadings[info.sensorId] = reading
        if (readingsGate.allow()) {
            _readings.value = pendingReadings.toMap()
        }

        when (event.sensor.type) {
            Sensor.TYPE_PRESSURE -> {
                val hpa = event.values.getOrNull(0)
                if (hpa != null && hpa > 0f) {
                    val smoothed = pressureFilter.update(hpa)
                    if (pressureGate.allow()) {
                        _pressureHpa.value = smoothed
                        processPressureForVariometer(smoothed)
                    }
                }
            }
            Sensor.TYPE_ROTATION_VECTOR -> {
                updateCompassFromRotationVector(event.values)
            }
            Sensor.TYPE_GRAVITY -> {
                lastGravity = event.values.copyOf()
                updateSpiritLevel(event.values[0], event.values[1], event.values[2])
                // Tilt source for the solar aligner: feed it from gravity
                // directly, not only via the compass publish path.
                updateSolarAligner()
            }
            Sensor.TYPE_ACCELEROMETER -> {
                lastAccelerometer = event.values.copyOf()
                val hasGravitySensor =
                    sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY) != null
                if (!hasGravitySensor) {
                    // No dedicated gravity sensor: low-pass the raw
                    // accelerometer into the gravity estimate used for tilt.
                    updateGravityFallback(event.values)
                }
                updateCompassFromAccelMag()
                if (!hasGravitySensor) {
                    updateSpiritLevel(event.values[0], event.values[1], event.values[2])
                    // Compass publish may not have run (e.g. no magnetometer);
                    // still refresh the aligner from the gravity estimate.
                    updateSolarAligner()
                }
                processAccelerometerForSeismograph(event.values)
                processFallbackStepDetector(event.values, event.timestamp / 1_000_000L)
            }
            Sensor.TYPE_LINEAR_ACCELERATION -> {
                processLinearAccelerationForSeismograph(event.values)
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                lastMagnetometer = event.values.copyOf()
                updateCompassFromAccelMag()
                processEmfData(event.values)
            }
            Sensor.TYPE_STEP_COUNTER -> {
                processStepCounter(event.values.getOrNull(0)?.toLong() ?: 0L)
            }
            Sensor.TYPE_STEP_DETECTOR -> {
                processStepDetector()
            }
            Sensor.TYPE_LIGHT -> {
                processLuxData(event.values.getOrNull(0) ?: 0f)
            }
            Sensor.TYPE_PROXIMITY -> {
                val dist = event.values.getOrNull(0) ?: 0f
                val maxR = event.sensor.maximumRange.takeIf { it > 0f } ?: 5f
                processProximityData(dist, maxR)
            }
            Sensor.TYPE_AMBIENT_TEMPERATURE -> {
                val tempC = event.values.getOrNull(0) ?: return
                updateThermoHygrometer(ambientTempC = tempC)
            }
            Sensor.TYPE_RELATIVE_HUMIDITY -> {
                val humidity = event.values.getOrNull(0) ?: return
                updateThermoHygrometer(humidityPercent = humidity)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        if (sensor?.type == Sensor.TYPE_MAGNETIC_FIELD || sensor?.type == Sensor.TYPE_ROTATION_VECTOR) {
            val accEnum = when (accuracy) {
                SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> MagnetometerAccuracy.HIGH
                SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> MagnetometerAccuracy.MEDIUM
                SensorManager.SENSOR_STATUS_ACCURACY_LOW -> MagnetometerAccuracy.LOW
                else -> MagnetometerAccuracy.UNRELIABLE
            }
            _magnetometerAccuracy.value = accEnum
        }
    }

    // Compass inertia: azimuth passes through a circular low-pass filter
    // (shortest-arc EMA, alpha ~0.12) so the needle glides instead of jittering.
    // Pitch/roll use the same kind of scalar EMA (alpha 0.18) and the flow is
    // gated to ~30 Hz so the horizon does not chase raw sensor noise.
    private fun publishCompass(az: Float, pitch: Float, roll: Float) {
        val smoothedPitch = compassPitchFilter.update(pitch)
        val smoothedRoll = compassRollFilter.update(roll)
        if (!compassGate.allow()) return
        val smoothed = smoothAzimuthDeg(_compassState.value?.azimuthDeg, az)
        _compassState.value = CompassState(azimuthDeg = smoothed, pitchDeg = smoothedPitch, rollDeg = smoothedRoll)
        // updateSolarAligner() gates itself; azimuth is the only input it
        // takes from here — tilt comes from the gravity vector.
        updateSolarAligner()
    }

    private fun updateCompassFromRotationVector(values: FloatArray) {
        val rotationMatrix = FloatArray(9)
        SensorManager.getRotationMatrixFromVector(rotationMatrix, values)
        // Remap to a handheld / upright HUD frame (same as the accel+mag
        // path): new X = device X, new Y = device Z (screen normal), so the
        // new Z axis is vertical when the phone is held upright and pitch
        // reads 0.0 deg. In the raw device frame pitch was ~+/-90 deg
        // upright, pushing the horizon to the top/bottom edge. With this
        // remap, tilting the top backward (nose up) yields positive pitch
        // and forward (nose down) yields negative pitch.
        val remapped = FloatArray(9)
        SensorManager.remapCoordinateSystem(
            rotationMatrix,
            SensorManager.AXIS_X,
            SensorManager.AXIS_Z,
            remapped
        )
        val orientation = FloatArray(3)
        SensorManager.getOrientation(remapped, orientation)
        publishCompass(
            Math.toDegrees(orientation[0].toDouble()).toFloat(),
            Math.toDegrees(orientation[1].toDouble()).toFloat(),
            Math.toDegrees(orientation[2].toDouble()).toFloat()
        )
        // updateSolarAligner() is now called gated from publishCompass()
    }

    private fun updateCompassFromAccelMag() {
        val gravity = lastAccelerometer ?: return
        val geomagnetic = lastMagnetometer ?: return
        val r = FloatArray(9)
        val i = FloatArray(9)
        if (!SensorManager.getRotationMatrix(r, i, gravity, geomagnetic)) return
        val remapped = FloatArray(9)
        SensorManager.remapCoordinateSystem(
            r,
            SensorManager.AXIS_X,
            SensorManager.AXIS_Z,
            remapped
        )
        val orientation = FloatArray(3)
        SensorManager.getOrientation(remapped, orientation)
        publishCompass(
            Math.toDegrees(orientation[0].toDouble()).toFloat(),
            Math.toDegrees(orientation[1].toDouble()).toFloat(),
            Math.toDegrees(orientation[2].toDouble()).toFloat()
        )
        // updateSolarAligner() is now called gated from publishCompass()
    }

    private fun updateSpiritLevel(gx: Float, gy: Float, gz: Float) {
        val pitch = spiritPitchFilter.update(calculatePitchDeg(gx, gy, gz))
        val roll = spiritRollFilter.update(calculateRollDeg(gy, gz))
        if (!spiritGate.allow()) return
        _spiritLevelState.value = _spiritLevelState.value.copy(
            pitchDeg = pitch,
            rollDeg = roll
        )
    }

    fun tareSpiritLevel() {
        val current = _spiritLevelState.value
        _spiritLevelState.value = current.copy(
            tarePitchDeg = current.pitchDeg,
            tareRollDeg = current.rollDeg
        )
    }

    fun resetSpiritLevelTare() {
        _spiritLevelState.value = _spiritLevelState.value.copy(
            tarePitchDeg = 0f,
            tareRollDeg = 0f
        )
    }

    // Macchina a stati: IDLE -> COUNTDOWN (3 s) -> CALIBRATING (1 s, media
    // di calibrationSamples come baselineOffset) -> RECORDING. PAUSED via
    // pauseSeismograph(). Se non arrivano campioni in CALIBRATING la baseline
    // resta 0f in silenzio. countdownJob vive su `scope` (viewModelScope):
    // cancellato da stop()/reset()/pause, ma stop() non resetta lo status.
    fun startSeismographCountdown() {
        if (_seismographState.value.status == SeismographStatus.RECORDING) return
        countdownJob?.cancel()
        _seismographState.value = _seismographState.value.copy(
            status = SeismographStatus.COUNTDOWN,
            countdownSeconds = 3
        )
        countdownJob = scope.launch {
            for (sec in 3 downTo 1) {
                _seismographState.value = _seismographState.value.copy(countdownSeconds = sec)
                delay(1000L)
            }
            calibrationSamples.clear()
            seismographBuffer.clear()
            pendingPeakMagnitude = 0f
            pendingPeakGForce = 0f
            pendingAlert = false
            _seismographState.value = _seismographState.value.copy(
                status = SeismographStatus.CALIBRATING,
                countdownSeconds = 0
            )
            delay(1000L)
            val baseline = if (calibrationSamples.isNotEmpty()) calibrationSamples.average().toFloat() else 0f
            seismographBuffer.clear()
            pendingPeakMagnitude = 0f
            pendingPeakGForce = 0f
            pendingAlert = false
            _seismographState.value = _seismographState.value.copy(
                status = SeismographStatus.RECORDING,
                baselineOffset = baseline
            )
        }
    }

    fun pauseSeismograph() {
        countdownJob?.cancel()
        _seismographState.value = _seismographState.value.copy(status = SeismographStatus.PAUSED)
    }

    fun resetSeismograph() {
        countdownJob?.cancel()
        seismographBuffer.clear()
        pendingPeakMagnitude = 0f
        pendingPeakGForce = 0f
        pendingAlert = false
        _seismographState.value = SeismographState(
            scaleMps2 = _seismographState.value.scaleMps2,
            alertThresholdMps2 = _seismographState.value.alertThresholdMps2
        )
    }

    fun setSeismographScale(scaleMps2: Float) {
        _seismographState.value = _seismographState.value.copy(scaleMps2 = scaleMps2)
    }

    fun setSeismographAlertThreshold(thresholdMps2: Float) {
        _seismographState.value = _seismographState.value.copy(alertThresholdMps2 = thresholdMps2)
    }

    private fun processLinearAccelerationForSeismograph(values: FloatArray) {
        val x = values.getOrNull(0) ?: 0f
        val y = values.getOrNull(1) ?: 0f
        val z = values.getOrNull(2) ?: 0f
        handleSeismographData(x, y, z)
    }

    private fun processAccelerometerForSeismograph(values: FloatArray) {
        if (sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION) != null) return
        val filtered = highPassFilter.filter(values[0], values[1], values[2])
        handleSeismographData(filtered[0], filtered[1], filtered[2])
    }

    private fun handleSeismographData(x: Float, y: Float, z: Float) {
        val rawMag = calculateMagnitude(x, y, z)
        val currentState = _seismographState.value

        when (currentState.status) {
            SeismographStatus.CALIBRATING -> {
                calibrationSamples.add(rawMag)
            }
            SeismographStatus.RECORDING -> {
                // Accumulate every event into the ring; peaks track the raw
                // (unsmoothed) signal so true spikes are never averaged away.
                val adjMag = (rawMag - currentState.baselineOffset).coerceAtLeast(0f)
                val gForce = mps2ToGForce(adjMag)
                seismographBuffer.addLast(SeismographSample(System.currentTimeMillis(), x, y, z, adjMag))
                if (seismographBuffer.size > SEISMOGRAPH_CAPACITY) seismographBuffer.removeFirst()
                if (adjMag > pendingPeakMagnitude) pendingPeakMagnitude = adjMag
                if (gForce > pendingPeakGForce) pendingPeakGForce = gForce
                if (adjMag >= currentState.alertThresholdMps2) pendingAlert = true

                if (!seismographGate.allow()) return
                _seismographState.value = currentState.copy(
                    samples = seismographBuffer.toList(),
                    currentMagnitude = adjMag,
                    currentGForce = gForce,
                    peakMagnitude = pendingPeakMagnitude,
                    peakGForce = pendingPeakGForce,
                    hasExceededAlert = pendingAlert
                )
            }
            else -> Unit
        }
    }

    private fun processEmfData(values: FloatArray) {
        val bx = values.getOrNull(0) ?: 0f
        val by = values.getOrNull(1) ?: 0f
        val bz = values.getOrNull(2) ?: 0f
        val flux = calculateMagneticFluxUt(bx, by, bz)

        // Peak from the raw flux (no smoothing loss), stashed and flushed
        // with the next gated emission; the displayed flux is EMA-damped so
        // the needle stops buzzing on magnetometer noise.
        if (flux > pendingEmfPeakUt) pendingEmfPeakUt = flux
        val smoothed = emfFluxFilter.update(flux)
        if (!emfGate.allow()) return

        val state = _emfState.value
        val relFlux = (smoothed - state.tareOffsetUt).coerceAtLeast(0f)
        val alert = relFlux >= state.alertThresholdUt
        _emfState.value = state.copy(
            fluxUt = smoothed.deadbanded(state.fluxUt, 0.1f),
            peakUt = maxOf(state.peakUt, pendingEmfPeakUt),
            hasExceededAlert = alert
        )
    }

    fun tareEmfBaseline() {
        _emfState.value = _emfState.value.copy(tareOffsetUt = emfFluxFilter.value ?: 0f)
    }

    fun resetEmfBaseline() {
        emfFluxFilter.reset()
        pendingEmfPeakUt = 0f
        _emfState.value = _emfState.value.copy(
            tareOffsetUt = 0f,
            peakUt = 0f
        )
    }

    fun setEmfAlertThreshold(thresholdUt: Float) {
        _emfState.value = _emfState.value.copy(alertThresholdUt = thresholdUt)
    }

    /**
     * Low-pass (per-component EMA, alpha 0.2) of raw accelerometer samples
     * into [lastGravity], used only when no dedicated TYPE_GRAVITY sensor
     * exists. Responsive enough that the aligner tilt tracks the phone
     * immediately, smooth enough to reject hand tremor.
     */
    private fun updateGravityFallback(values: FloatArray) {
        if (values.size < 3) return
        val prev = lastGravity
        lastGravity = if (prev == null || prev.size < 3) {
            values.copyOf()
        } else {
            floatArrayOf(
                prev[0] + 0.2f * (values[0] - prev[0]),
                prev[1] + 0.2f * (values[1] - prev[1]),
                prev[2] + 0.2f * (values[2] - prev[2])
            )
        }
    }

    private fun updateSolarAligner(force: Boolean = false) {
        if (!force && !solarAlignerGate.allow()) return
        val comp = compassState.value ?: return
        val gravity = lastGravity ?: return
        val current = _solarAlignerState.value

        // Tilt is computed cleanly from the raw gravity vector
        // (TYPE_GRAVITY, or the low-pass filtered accelerometer fallback) —
        // not from compass pitch/roll, which come from the AXIS_X/AXIS_Z
        // remapped orientation and can freeze the readout when the azimuth
        // stays put. Azimuth still comes from the compass.
        // Signed, so a panel tilted the wrong way (top edge lower) reads
        // negative instead of folding onto the target.
        val tiltDeg = calculateTiltFromGravity(gravity[0], gravity[1], gravity[2])

        // Panel-facing azimuth: the compass azimuth follows the top edge,
        // which points uphill when the phone rests flat on a panel, so the
        // direction the panel faces is 180° away from the raw reading
        // (raw 0°/North top edge = panel facing South 180°). Convert before
        // smoothing so the EMA runs in the panel frame. See
        // calculatePanelAzimuthDeg.
        val rawAzimuth = comp.azimuthDeg
        val panelAzimuth = calculatePanelAzimuthDeg(rawAzimuth)

        // Low-pass filter before deriving deltas: azimuth along the
        // shortest arc (handles 0°/360° wrap, alpha 0.08), tilt linearly
        // (alpha 0.08, see solarTiltFilter). The heavy inertia keeps the
        // reticle and the numeric readouts from jittering on raw sensor
        // noise when holding the phone by hand.
        val smoothedAzimuth = smoothAzimuthDeg(solarAzimuthDeg, panelAzimuth, 0.08f)
        solarAzimuthDeg = smoothedAzimuth
        val smoothedTilt = solarTiltFilter.update(tiltDeg)

        val azDelta = shortestAngleDeltaDeg(current.targetAzimuthDeg, smoothedAzimuth)
        // Signed on purpose: a backward tilt (current < 0 vs a positive
        // target) yields a large positive delta instead of folding onto
        // the target, so the reticle moves away from the center.
        val tiltDelta = current.targetTiltDeg - smoothedTilt
        val aligned = abs(azDelta) <= 2.5f && abs(tiltDelta) <= 2.5f

        _solarAlignerState.value = current.copy(
            currentAzimuthDeg = smoothedAzimuth,
            currentTiltDeg = smoothedTilt,
            azimuthDeltaDeg = azDelta,
            tiltDeltaDeg = tiltDelta,
            isAligned = aligned
        )
    }

    fun setSolarTarget(azimuthDeg: Float, tiltDeg: Float) {
        _solarAlignerState.value = _solarAlignerState.value.copy(
            targetAzimuthDeg = azimuthDeg,
            targetTiltDeg = tiltDeg
        )
        updateSolarAligner(force = true)
    }

    private fun processStepCounter(totalSteps: Long) {
        val current = _stepCounterState.value
        val initial = current.initialHardwareSteps ?: totalSteps
        val session = (totalSteps - initial).coerceAtLeast(0L)
        val dist = calculateDistanceMeters(session, current.strideLengthMeters)

        _stepCounterState.value = current.copy(
            sessionSteps = session,
            totalHardwareSteps = totalSteps,
            initialHardwareSteps = initial,
            estimatedDistanceMeters = dist
        )
    }

    private fun processStepDetector() {
        val current = _stepCounterState.value
        val session = current.sessionSteps + 1L
        val dist = calculateDistanceMeters(session, current.strideLengthMeters)

        _stepCounterState.value = current.copy(
            sessionSteps = session,
            estimatedDistanceMeters = dist
        )
    }

    // Fallback solo senza TYPE_STEP_COUNTER/DETECTOR: picco di modulo
    // accelerometro > 12.5 m/s^2 con refractory 350 ms. Senza isteresi e
    // con soglia vicina a 1g (~9.81) e' rumoroso; setAudioPermissionGranted/
    // setActivityPermissionGranted restano metodi morti (la UI usa .copy()).
    private fun processFallbackStepDetector(values: FloatArray, nowMs: Long) {
        if (sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null ||
            sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR) != null) return

        val mag = calculateMagnitude(values[0], values[1], values[2])
        if (mag > 12.5f && (nowMs - lastStepDetectorTimestampMs) > 350L) {
            lastStepDetectorTimestampMs = nowMs
            val current = _stepCounterState.value
            val session = current.sessionSteps + 1L
            val dist = calculateDistanceMeters(session, current.strideLengthMeters)
            _stepCounterState.value = current.copy(
                sessionSteps = session,
                estimatedDistanceMeters = dist,
                usesFallbackDetector = true
            )
        }
    }

    // BUG noto (audit R4): se nessun evento TYPE_STEP_COUNTER e' ancora
    // arrivato, `current.totalHardwareSteps == 0L` e `initialHardwareSteps`
    // diventa 0L non-null; il prossimo processStepCounter() calcola
    // `session = totalSteps - 0` (passi cumulati dal boot) invece di 0.
    // Fix atteso: `initialHardwareSteps = null` qui, lasciando che il
    // prossimo evento hardware fissi il baseline.
    fun resetStepCounter() {
        val current = _stepCounterState.value
        _stepCounterState.value = current.copy(
            sessionSteps = 0L,
            initialHardwareSteps = current.totalHardwareSteps,
            estimatedDistanceMeters = 0f
        )
    }

    fun setStrideLength(meters: Float) {
        val valid = meters.coerceIn(0.3f, 1.5f)
        val current = _stepCounterState.value
        val dist = calculateDistanceMeters(current.sessionSteps, valid)
        _stepCounterState.value = current.copy(
            strideLengthMeters = valid,
            estimatedDistanceMeters = dist
        )
    }

    fun setActivityPermissionGranted(granted: Boolean) {
        _stepCounterState.value = _stepCounterState.value.copy(hasPermission = granted)
    }

    private fun processPressureForVariometer(pressureHpa: Float) {
        val nowMs = System.currentTimeMillis()
        val qnh = _qnhHpa.value
        val baroAlt = barometricAltitudeM(pressureHpa, qnh) ?: return

        altitudeSamples.add(nowMs to baroAlt)
        if (altitudeSamples.size > 10) altitudeSamples.removeAt(0)

        pressureHistory.add(nowMs to pressureHpa)
        if (pressureHistory.size > 50) pressureHistory.removeAt(0)

        var vsMps = 0f
        if (altitudeSamples.size >= 2) {
            val dtSec = (altitudeSamples.last().first - altitudeSamples.first().first) / 1000f
            val dhM = altitudeSamples.last().second - altitudeSamples.first().second
            if (dtSec > 0.1f) {
                vsMps = dhM / dtSec
            }
        }
        val vsFpm = mpsToFeetPerMinute(vsMps)
        val trend = evaluatePressureTrend(pressureHistory)

        _variometerState.value = _variometerState.value.copy(
            baroAltitudeM = baroAlt,
            qnhHpa = qnh,
            verticalSpeedMps = vsMps,
            verticalSpeedFpm = vsFpm,
            pressureHistory = pressureHistory.toList(),
            pressureTrend = trend
        )
    }

    fun calibrateQnhWithGps(gpsAltM: Double) {
        val pressure = _pressureHpa.value ?: return
        val calculatedQnh = qnhFromGpsAltitude(pressure, gpsAltM) ?: return
        setQnh(calculatedQnh)
    }

    // Pending min/max/avg/count accumulate every raw sample; the whole state
    // is flushed at most every 200 ms with the EMA-damped displayed value.
    private var pendingLuxMin: Float? = null
    private var pendingLuxMax = 0f
    private var pendingLuxCount = 0L
    private var pendingLuxAvg = 0f

    private fun processLuxData(lux: Float) {
        if (pendingLuxMin == null || lux < pendingLuxMin!!) pendingLuxMin = lux
        if (lux > pendingLuxMax) pendingLuxMax = lux
        pendingLuxCount += 1
        pendingLuxAvg = (pendingLuxAvg * (pendingLuxCount - 1) + lux) / pendingLuxCount

        val smoothed = luxFilter.update(lux)
        if (!luxGate.allow()) return

        val base = _luxMeterState.value
        _luxMeterState.value = base.copy(
            currentLux = smoothed.deadbanded(base.currentLux, 0.5f),
            minLux = if (base.sampleCount == 0L) pendingLuxMin!! else minOf(base.minLux, pendingLuxMin!!),
            maxLux = maxOf(base.maxLux, pendingLuxMax),
            avgLux = if (base.sampleCount > 0L) (base.avgLux * base.sampleCount + pendingLuxAvg * pendingLuxCount) / (base.sampleCount + pendingLuxCount) else pendingLuxAvg,
            sampleCount = base.sampleCount + pendingLuxCount,
            qualitativeLevel = getLuxCategory(smoothed)
        )
        pendingLuxMin = null
        pendingLuxMax = 0f
        pendingLuxCount = 0L
        pendingLuxAvg = 0f
    }

    fun resetLuxStats() {
        luxFilter.reset()
        pendingLuxMin = null
        pendingLuxMax = 0f
        pendingLuxCount = 0L
        pendingLuxAvg = 0f
        val currentLux = _luxMeterState.value.currentLux
        _luxMeterState.value = LuxMeterState(
            currentLux = currentLux,
            qualitativeLevel = getLuxCategory(currentLux)
        )
    }

    private fun processProximityData(distCm: Float, maxRangeCm: Float) {
        val current = _proximityCounterState.value
        val effectiveMaxRange = if (maxRangeCm > 0f) maxRangeCm else 5f

        // Binary sensors only ever report 0f (near) or maximumRange (far);
        // the first intermediate reading proves this one is continuous, and
        // the threshold is picked accordingly before classifying this event.
        if (distCm >= 0f && distCm != 0f && distCm != effectiveMaxRange) {
            proximityIsBinary = false
        } else if (proximityIsBinary == null) {
            proximityIsBinary = true
        }
        val threshold = if (proximityIsBinary == true) {
            effectiveMaxRange / 2f
        } else {
            minOf(effectiveMaxRange, 5f)
        }
        val isNearNow = distCm >= 0f && distCm < threshold

        // Rising-edge counting only: far -> near (object approaching).
        // Every event is inspected so no crossing is lost, but emission is
        // gated to ~30 Hz; holding an object in range never double-counts.
        if (previousProximityIsNear == false && isNearNow) {
            pendingProximityCount = (pendingProximityCount ?: current.count) + 1L
        }
        previousProximityIsNear = isNearNow

        if (!proximityGate.allow()) return
        _proximityCounterState.value = current.copy(
            count = pendingProximityCount ?: current.count,
            isNear = isNearNow,
            distanceCm = distCm,
            maxRangeCm = effectiveMaxRange
        )
        pendingProximityCount = null
    }

    fun resetProximityCounter() {
        pendingProximityCount = null
        previousProximityIsNear = null
        _proximityCounterState.value = _proximityCounterState.value.copy(count = 0L)
    }

    private fun updateThermoHygrometer(
        ambientTempC: Float? = _thermoHygrometerState.value.ambientTempC,
        humidityPercent: Float? = _thermoHygrometerState.value.humidityPercent
    ) {
        val current = _thermoHygrometerState.value
        val newTemp = ambientTempC ?: current.ambientTempC
        val newHum = humidityPercent ?: current.humidityPercent

        var dp: Float? = null
        var hi: Float? = null
        if (newTemp != null && newHum != null) {
            dp = calculateDewPointC(newTemp, newHum)
            hi = calculateHeatIndexC(newTemp, newHum)
        }

        if (!thermoGate.allow()) return
        _thermoHygrometerState.value = current.copy(
            ambientTempC = newTemp,
            humidityPercent = newHum,
            dewPointC = dp,
            heatIndexC = hi
        )
    }

    // Fallback: senza TYPE_AMBIENT_TEMPERATURE si mostra la temperatura
    // batteria. Se registerReceiver restituisce null, il default 0 qui sotto
    // produce 0.0 °C invece di "no data" — serve un sentinel null (audit).
    private fun updateBatteryTemperatureFallback() {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val battTempC = tempTenths / 10.0f
        val hasAmbient = sensorManager.getDefaultSensor(Sensor.TYPE_AMBIENT_TEMPERATURE) != null

        _thermoHygrometerState.value = _thermoHygrometerState.value.copy(
            batteryTempC = battTempC,
            isUsingBatteryFallback = !hasAmbient
        )
    }

    fun setAudioPermissionGranted(granted: Boolean) {
        _soundLevelState.value = _soundLevelState.value.copy(hasPermission = granted)
        if (!granted) stopSoundLevelMeter()
    }

    // Loop microfono su Dispatchers.IO. `soundDbFilter`, `soundGate` e i
    // `pendingSound*` sono condivisi con resetSoundStats()/stopSoundLevelMeter()
    // chiamati dalla UI senza sincronizzazione; all'avvio non vengono
    // resettati (min/max/peak della sessione precedente possono trapelare).
    // `audioJob?.cancel()` non fa join: un secondo AudioRecord puo' partire
    // mentre il primo rilascia il microfono.
    fun startSoundLevelMeter() {
        if (_soundLevelState.value.isRecording) return
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPerm) {
            _soundLevelState.value = _soundLevelState.value.copy(hasPermission = false)
            return
        }

        _soundLevelState.value = _soundLevelState.value.copy(hasPermission = true, isRecording = true)
        audioJob?.cancel()
        audioJob = scope.launch(Dispatchers.IO) {
            val sampleRate = 44100
            val minBufSize = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(2048)

            var recorder: AudioRecord? = null
            try {
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBufSize
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    _soundLevelState.value = _soundLevelState.value.copy(isRecording = false)
                    return@launch
                }
                recorder.startRecording()
                val buffer = ShortArray(minBufSize)

                while (isActive) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        val db = computeRmsDb(buffer, read)
                        // Min/max/peak track raw dB, stashed and flushed with
                        // the next gated emission so peaks are never lost.
                        if (pendingSoundMin == null || db < pendingSoundMin!!) pendingSoundMin = db
                        if (db > pendingSoundMax) pendingSoundMax = db
                        if (db > pendingSoundPeak) pendingSoundPeak = db

                        val smoothed = soundDbFilter.update(db)
                        if (!soundGate.allow()) continue
                        val curr = _soundLevelState.value
                        _soundLevelState.value = curr.copy(
                            currentDb = smoothed.deadbanded(curr.currentDb, 0.2f),
                            minDb = if (curr.minDb == Float.MAX_VALUE) pendingSoundMin!! else minOf(curr.minDb, pendingSoundMin!!),
                            maxDb = maxOf(curr.maxDb, pendingSoundMax),
                            peakDb = maxOf(curr.peakDb, pendingSoundPeak),
                            spectrumBins = computeSpectrumBins(buffer, read, 16)
                        )
                        pendingSoundMin = null
                        pendingSoundMax = 0f
                        pendingSoundPeak = 0f
                    }
                    delay(50L)
                }
            } catch (_: Exception) {
                _soundLevelState.value = _soundLevelState.value.copy(isRecording = false)
            } finally {
                runCatching {
                    recorder?.stop()
                    recorder?.release()
                }
            }
        }
    }

    fun stopSoundLevelMeter() {
        audioJob?.cancel()
        audioJob = null
        _soundLevelState.value = _soundLevelState.value.copy(isRecording = false)
    }

    fun resetSoundStats() {
        soundDbFilter.reset()
        pendingSoundMin = null
        pendingSoundMax = 0f
        pendingSoundPeak = 0f
        val currDb = _soundLevelState.value.currentDb
        _soundLevelState.value = _soundLevelState.value.copy(
            minDb = currDb,
            maxDb = currDb,
            peakDb = currDb
        )
    }

    /**
     * Starts periodic logging. [gpsFixProvider] is sampled on every tick
     * rather than captured once, so each record uses the latest GPS fix.
     *
     * ATTENZIONE: `DataLoggingState.logRecords` cresce in RAM senza cap e
     * `sampleDataLogRecord()` fa `logRecords + record` a ogni tick (2 Hz)
     * -> memoria illimitata e copia O(n) per record (O(n^2) complessivo).
     * Nessun foreground service: ON_STOP chiama [stop] -> [stopDataLogging]
     * e la registrazione si interrompe silenziosamente (audit R3).
     */
    fun startDataLogging(gpsFixProvider: () -> GpsFix?) {
        if (_dataLoggingState.value.isRecording) return
        val startedAt = System.currentTimeMillis()
        _dataLoggingState.value = DataLoggingState(
            isRecording = true,
            recordCount = 0,
            logRecords = emptyList(),
            startedAtMs = startedAt,
            exportStatus = DataLogExportStatus.Idle
        )
        loggingJob?.cancel()
        loggingJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                sampleDataLogRecord(gpsFixProvider())
                delay(DATA_LOG_INTERVAL_MS)
            }
        }
    }

    fun stopDataLogging() {
        loggingJob?.cancel()
        loggingJob = null
        _dataLoggingState.update { it.copy(isRecording = false) }
    }

    fun clearDataLogs() {
        loggingJob?.cancel()
        loggingJob = null
        _dataLoggingState.value = DataLoggingState()
    }

    private fun sampleDataLogRecord(gpsFix: GpsFix?) {
        val nowMs = System.currentTimeMillis()
        val nowIso = formatIsoTimestamp(nowMs)

        val currentReadings = _readings.value.values
        val accelReading = currentReadings.find { it.info.type == Sensor.TYPE_ACCELEROMETER }
        val magReading = currentReadings.find { it.info.type == Sensor.TYPE_MAGNETIC_FIELD }
        val lightReading = currentReadings.find { it.info.type == Sensor.TYPE_LIGHT }

        val ax = accelReading?.values?.getOrNull(0)
        val ay = accelReading?.values?.getOrNull(1)
        val az = accelReading?.values?.getOrNull(2)

        val mx = magReading?.values?.getOrNull(0)
        val my = magReading?.values?.getOrNull(1)
        val mz = magReading?.values?.getOrNull(2)
        val magTot = if (mx != null && my != null && mz != null) calculateMagneticFluxUt(mx, my, mz) else null

        val pressure = _pressureHpa.value
        val baroAlt = pressure?.let { barometricAltitudeM(it, _qnhHpa.value) }
            ?: _variometerState.value.baroAltitudeM

        val record = DataLogRecord(
            timestampMs = nowMs,
            timestampIso = nowIso,
            latitude = gpsFix?.latitude,
            longitude = gpsFix?.longitude,
            gpsAltitudeM = gpsFix?.altitudeM?.takeIf { !it.isNaN() },
            baroAltitudeM = baroAlt,
            pressureHpa = pressure,
            azimuthDeg = _compassState.value?.azimuthDeg,
            accelX = ax,
            accelY = ay,
            accelZ = az,
            magX = mx,
            magY = my,
            magZ = mz,
            magTotalUt = magTot,
            lux = lightReading?.values?.getOrNull(0)
        )

        _dataLoggingState.update { curr ->
            if (!curr.isRecording) return@update curr
            val updatedRecords = curr.logRecords + record
            curr.copy(
                recordCount = updatedRecords.size,
                logRecords = updatedRecords
            )
        }
    }

    fun exportCsvToUri(context: Context, uri: Uri, records: List<DataLogRecord> = _dataLoggingState.value.logRecords): Boolean {
        return try {
            val csvString = exportRecordsToCsvString(records)
            val stream = context.contentResolver.openOutputStream(uri) ?: return false
            stream.use { outputStream ->
                outputStream.write(csvString.toByteArray(Charsets.UTF_8))
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    // Scrive lo snapshot corrente su Dispatchers.IO. Nessuna guardia di
    // re-entrancy: due lanci paralleli scrivono sullo stesso Uri e si
    // sovrascrivono; durante la registrazione esporta uno snapshot mentre i
    // record continuano ad accumularsi. I messaggi di errore sono stringhe
    // inglesi mappate a R.string da ui/exportErrorRes() via uguaglianza
    // esatta (audit R6).
    suspend fun exportCsvToUriAsync(context: Context, uri: Uri): Boolean {
        val snapshot = _dataLoggingState.value.logRecords
        if (snapshot.isEmpty()) {
            _dataLoggingState.update {
                it.copy(exportStatus = DataLogExportStatus.Error("No recorded snapshots to export"))
            }
            return false
        }
        _dataLoggingState.update { it.copy(exportStatus = DataLogExportStatus.Exporting) }
        val success = withContext(Dispatchers.IO) {
            exportCsvToUri(context, uri, snapshot)
        }
        _dataLoggingState.update {
            it.copy(
                exportStatus = if (success) {
                    DataLogExportStatus.Success(snapshot.size)
                } else {
                    DataLogExportStatus.Error("Failed to write CSV file")
                }
            )
        }
        return success
    }

    private fun startRadioPolling() {
        if (!running) return
        radioJob?.cancel()
        radioJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                updateWifiInfo()
                updateCellularInfo()
                delay(2000L)
            }
        }
    }

    private fun updateWifiInfo() {
        runCatching {
            @Suppress("DEPRECATION")
            val info: WifiInfo? = wifiManager.connectionInfo
            if (info == null || info.networkId == -1) {
                _wifiSignalState.value = WifiSignalState(isConnected = false)
                return
            }
            val rssi = info.rssi
            val level = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                wifiManager.calculateSignalLevel(rssi)
            } else {
                @Suppress("DEPRECATION")
                WifiManager.calculateSignalLevel(rssi, 5)
            }
            val quality = ((rssi + 100) * 2).coerceIn(0, 100)
            val freq = info.frequency
            val band = getWifiBandName(freq)

            _wifiSignalState.value = WifiSignalState(
                rssiDbm = rssi,
                signalLevel = level,
                qualityPercent = quality,
                linkSpeedMbps = info.linkSpeed,
                frequencyMhz = freq,
                bandName = band,
                ssid = info.ssid.replace("\"", ""),
                bssid = info.bssid ?: "N/A",
                isConnected = true
            )
        }.onFailure {
            _wifiSignalState.value = WifiSignalState(isConnected = false)
        }
    }

    private fun hasPhoneStatePermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

    /** Validate a raw dBm value: 0 / Int.MAX_VALUE / positive / implausibly low all mean "unknown". */
    private fun validDbm(raw: Int): Int? =
        raw.takeIf { it != 0 && it != Int.MAX_VALUE && it < 0 && it > -200 }

    private fun extractDbmLevel(ss: SignalStrength): Pair<Int?, Int> {
        // SignalStrength exposes no unified dBm getter; take it from the
        // per-technology cell entries, falling back to legacy GSM/CDMA fields.
        val cellDbm = ss.cellSignalStrengths.firstNotNullOfOrNull { cs ->
            val raw = when (cs) {
                is CellSignalStrengthGsm -> cs.dbm
                is CellSignalStrengthCdma -> cs.dbm
                is CellSignalStrengthLte -> cs.dbm
                is CellSignalStrengthWcdma -> cs.dbm
                is CellSignalStrengthNr -> cs.dbm
                is CellSignalStrengthTdscdma -> cs.dbm
                else -> null
            }
            raw?.let(::validDbm)
        }
        val legacyDbm = cellDbm ?: when {
            ss.isGsm() -> validDbm(-113 + 2 * ss.gsmSignalStrength)
            ss.cdmaDbm != Int.MAX_VALUE -> validDbm(ss.cdmaDbm)
            ss.evdoDbm != Int.MAX_VALUE -> validDbm(ss.evdoDbm)
            else -> null
        }
        return legacyDbm to ss.level.coerceIn(0, 4)
    }

    /**
     * Read real signal strength for [simTm]. API 31+ uses the TelephonyCallback
     * cache; below that (and as a cache-miss safety net) the validated
     * TelephonyManager getter. Returns (null, 0) when no valid reading exists.
     */
    private fun readSignalStrength(simTm: TelephonyManager, subscriptionId: Int): Pair<Int?, Int> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            signalStrengthBySubId[subscriptionId]?.let { return extractDbmLevel(it) }
        }
        @Suppress("DEPRECATION")
        val ss = runCatching { simTm.signalStrength }.getOrNull() ?: return null to 0
        return extractDbmLevel(ss)
    }

    private fun networkTypeString(simTm: TelephonyManager): String {
        @Suppress("DEPRECATION")
        val netTypeInt = runCatching { simTm.dataNetworkType }
            .getOrDefault(TelephonyManager.NETWORK_TYPE_UNKNOWN)
        return when (netTypeInt) {
            TelephonyManager.NETWORK_TYPE_LTE -> "4G (LTE)"
            TelephonyManager.NETWORK_TYPE_NR -> "5G (NR)"
            TelephonyManager.NETWORK_TYPE_HSDPA, TelephonyManager.NETWORK_TYPE_HSPA,
            TelephonyManager.NETWORK_TYPE_HSPAP -> "3G (HSPA+)"
            TelephonyManager.NETWORK_TYPE_UMTS -> "3G (UMTS)"
            TelephonyManager.NETWORK_TYPE_EDGE, TelephonyManager.NETWORK_TYPE_GPRS -> "2G (EDGE/GSM)"
            else -> "Cellular Available"
        }
    }

    // Keep one TelephonyCallback (API 31+) registered per active subscription.
    // ATTENZIONE: gira su radioJob (Dispatchers.IO, ogni 2 s) mentre
    // unregisterAllTelephonyCallbacks() gira su main in stop(): la mappa
    // `telephonyCallbacks` (mutableMapOf, non sincronizzata) e' condivisa
    // tra i due thread -> possibile ConcurrentModificationException (audit R2).
    private fun syncTelephonyCallbacks(subs: List<SubscriptionInfo>) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val desired = subs.map { it.subscriptionId }.toSet()
        telephonyCallbacks.keys.filter { it !in desired }.toList().forEach { subId ->
            val cb = telephonyCallbacks.remove(subId) ?: return@forEach
            runCatching {
                runCatching { telephonyManager.createForSubscriptionId(subId) }
                    .getOrDefault(telephonyManager)
                    .unregisterTelephonyCallback(cb)
            }
            signalStrengthBySubId.remove(subId)
        }
        subs.forEach { sub ->
            if (sub.subscriptionId in telephonyCallbacks) return@forEach
            val cb = object : TelephonyCallback(), TelephonyCallback.SignalStrengthsListener {
                override fun onSignalStrengthsChanged(signalStrength: SignalStrength) {
                    signalStrengthBySubId[sub.subscriptionId] = signalStrength
                }
            }
            val registered = runCatching {
                telephonyManager.createForSubscriptionId(sub.subscriptionId)
                    .registerTelephonyCallback(ContextCompat.getMainExecutor(context), cb)
                true
            }.getOrDefault(false)
            if (registered) telephonyCallbacks[sub.subscriptionId] = cb
        }
    }

    private fun unregisterAllTelephonyCallbacks() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        telephonyCallbacks.forEach { (subId, cb) ->
            runCatching {
                runCatching { telephonyManager.createForSubscriptionId(subId) }
                    .getOrDefault(telephonyManager)
                    .unregisterTelephonyCallback(cb)
            }
            signalStrengthBySubId.remove(subId)
        }
        telephonyCallbacks.clear()
    }

    private fun updateCellularInfo() {
        runCatching {
            val hasPerm = hasPhoneStatePermission()
            val subs: List<SubscriptionInfo> = if (hasPerm) {
                runCatching { subscriptionManager.activeSubscriptionInfoList }.getOrNull().orEmpty()
            } else {
                emptyList()
            }
            val sims: List<SimSignalInfo> = if (subs.isEmpty()) {
                // Fallback: single default TelephonyManager (no permission or 1 SIM).
                val subId = runCatching { SubscriptionManager.getDefaultSubscriptionId() }
                    .getOrDefault(-1)
                val opName = runCatching { telephonyManager.networkOperatorName }
                    .getOrNull()?.takeIf { it.isNotBlank() } ?: "Unknown"
                val (dbm, level) = readSignalStrength(telephonyManager, subId)
                listOf(
                    SimSignalInfo(
                        slotIndex = 0,
                        subscriptionId = subId,
                        operatorName = opName,
                        signalDbm = dbm,
                        signalLevel = level,
                        networkType = networkTypeString(telephonyManager)
                    )
                )
            } else {
                syncTelephonyCallbacks(subs)
                subs.mapIndexed { index, sub ->
                    val simTm = runCatching {
                        telephonyManager.createForSubscriptionId(sub.subscriptionId)
                    }.getOrDefault(telephonyManager)
                    val opName = sub.carrierName?.toString()?.takeIf { it.isNotBlank() }
                        ?: runCatching { simTm.networkOperatorName }.getOrNull()
                            ?.takeIf { it.isNotBlank() } ?: "Unknown"
                    val (dbm, level) = readSignalStrength(simTm, sub.subscriptionId)
                    SimSignalInfo(
                        slotIndex = sub.simSlotIndex.takeIf { it >= 0 } ?: index,
                        subscriptionId = sub.subscriptionId,
                        operatorName = opName,
                        signalDbm = dbm,
                        signalLevel = level,
                        networkType = networkTypeString(simTm)
                    )
                }
            }
            val first = sims.firstOrNull()
            _cellularSignalState.value = CellularSignalState(
                networkType = first?.networkType ?: "N/A",
                signalDbm = first?.signalDbm ?: 0,
                signalLevel = first?.signalLevel ?: 0,
                operatorName = first?.operatorName ?: "N/A",
                isConnected = sims.isNotEmpty(),
                hasPermission = hasPerm,
                sims = sims
            )
        }.onFailure {
            _cellularSignalState.value = CellularSignalState(isConnected = false)
        }
    }

    companion object {
        const val DATA_LOG_INTERVAL_MS = 500L
        const val READINGS_INTERVAL_MS = 100L
        const val SEISMOGRAPH_CAPACITY = 150
    }
}

private fun Sensor.toSensorInfo(): SensorInfo = SensorInfo(
    sensorId = "$id:$type",
    name = name,
    vendor = vendor,
    type = type,
    typeName = runCatching { getStringType() }.getOrNull()?.takeIf { it.isNotBlank() } ?: "TYPE_$type",
    version = version,
    resolution = resolution,
    maxRange = maximumRange,
    powerUa = power,
    minDelayUs = minDelay,
    isWakeUpSensor = isWakeUpSensor,
    isDynamicSensor = isDynamicSensor,
    fifoMaxEvents = fifoMaxEventCount,
    fifoReservedEvents = fifoReservedEventCount
)
