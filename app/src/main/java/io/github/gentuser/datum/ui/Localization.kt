package io.github.gentuser.datum.ui

import android.hardware.Sensor
import androidx.annotation.StringRes
import io.github.gentuser.datum.R
import io.github.gentuser.datum.data.sensors.MagnetometerAccuracy
import io.github.gentuser.datum.util.Instrument
import io.github.gentuser.datum.util.PressureTrend
import io.github.gentuser.datum.util.normalizeAzimuthDeg

// Ponte di localizzazione: enum/chiavi -> @StringRes. ATTENZIONE (audit R6):
// le funzioni qui sotto (missingFeature*, exportErrorRes,
// cellularNetworkLabelRes, commonValueRes, constellationLabelRes) fanno
// match esatto su stringhe in INGLESE prodotte da SensorRepository/
// GpsRepository; un typo rompe la traduzione in silenzio (fallback `?: raw`
// inglese). Da sostituire con enum/sealed con labelRes(), come gia' fatto
// per MagnetometerAccuracy, PressureTrend, Instrument e Lux.
val CARDINAL_RES_16: List<Int> = listOf(
    R.string.cardinal_n,
    R.string.cardinal_nne,
    R.string.cardinal_ne,
    R.string.cardinal_ene,
    R.string.cardinal_e,
    R.string.cardinal_ese,
    R.string.cardinal_se,
    R.string.cardinal_sse,
    R.string.cardinal_s,
    R.string.cardinal_ssw,
    R.string.cardinal_sw,
    R.string.cardinal_wsw,
    R.string.cardinal_w,
    R.string.cardinal_wnw,
    R.string.cardinal_nw,
    R.string.cardinal_nnw
)

@StringRes
fun cardinalResFromAzimuth(azimuthDeg: Float): Int {
    val normalized = normalizeAzimuthDeg(azimuthDeg)
    val index = ((normalized + 11.25f) / 22.5f).toInt() % 16
    return CARDINAL_RES_16[index]
}

@StringRes
fun MagnetometerAccuracy.labelRes(): Int = when (this) {
    MagnetometerAccuracy.UNRELIABLE -> R.string.accuracy_unreliable
    MagnetometerAccuracy.LOW -> R.string.accuracy_low
    MagnetometerAccuracy.MEDIUM -> R.string.accuracy_medium
    MagnetometerAccuracy.HIGH -> R.string.accuracy_high
}

@StringRes
fun PressureTrend.labelRes(): Int = when (this) {
    PressureTrend.RISING -> R.string.trend_rising
    PressureTrend.STEADY -> R.string.trend_steady
    PressureTrend.FALLING -> R.string.trend_falling
}

@StringRes
fun luxCategoryRes(lux: Float): Int = when {
    lux < 1f -> R.string.lux_pitch_black
    lux < 10f -> R.string.lux_night_very_dark
    lux < 100f -> R.string.lux_dim_indoor
    lux < 500f -> R.string.lux_normal_indoor
    lux < 2000f -> R.string.lux_bright_indoor
    lux < 10000f -> R.string.lux_daylight_shade
    else -> R.string.lux_direct_sunlight
}

@StringRes
fun Instrument.titleRes(): Int = when (this) {
    Instrument.COMPASS -> R.string.instrument_compass
    Instrument.SPIRIT_LEVEL -> R.string.instrument_spirit_level
    Instrument.ATTITUDE_HORIZON -> R.string.instrument_attitude_horizon
    Instrument.SEISMOGRAPH -> R.string.instrument_seismograph
    Instrument.EMF_DETECTOR -> R.string.instrument_emf_detector
    Instrument.SOLAR_ALIGNER -> R.string.instrument_solar_aligner
    Instrument.STEP_COUNTER -> R.string.instrument_step_counter
    Instrument.DUAL_ALTIMETER -> R.string.instrument_dual_altimeter
    Instrument.LUX_METER -> R.string.instrument_lux_meter
    Instrument.PROXIMITY -> R.string.instrument_proximity
    Instrument.THERMO_HYGMOMETER -> R.string.instrument_thermo_hygrometer
    Instrument.GPS_SPEED_RADAR -> R.string.instrument_gps_speed_radar
    Instrument.SOUND_LEVEL_METER -> R.string.instrument_sound_level_meter
    Instrument.WIFI_ANALYZER -> R.string.instrument_wifi_analyzer
    Instrument.CELLULAR_INFO -> R.string.instrument_cellular_info
}

// Fragile: uguaglianza esatta sui literal di SensorRepository.missingFeatures.
@StringRes
fun missingFeatureNameRes(featureName: String): Int? = when (featureName) {
    "Compass & Azimuth" -> R.string.missing_compass_name
    "Spirit Level / Inclinometer" -> R.string.missing_spirit_level_name
    "Artificial Horizon" -> R.string.missing_artificial_horizon_name
    "Seismograph & Vibrometer" -> R.string.missing_seismograph_name
    "Metal & EMF Detector" -> R.string.missing_emf_name
    "Solar / Antenna Aligner" -> R.string.missing_solar_name
    "Step Counter" -> R.string.missing_step_counter_name
    "Barometric Altimeter & Variometer" -> R.string.missing_dual_altimeter_name
    "Lux Light Meter" -> R.string.missing_lux_name
    "Proximity Counter" -> R.string.missing_proximity_name
    "Ambient Temperature" -> R.string.missing_ambient_temp_name
    else -> null
}

@StringRes
fun missingFeatureReasonRes(reason: String): Int? = when (reason) {
    "Rotation Vector / Magnetometer not present." -> R.string.missing_compass_reason
    "Gravity / Accelerometer not present." -> R.string.missing_spirit_level_reason
    "Gyroscope / Rotation Vector not present." -> R.string.missing_artificial_horizon_reason
    "Linear Acceleration sensor not present." -> R.string.missing_seismograph_reason
    "Magnetometer sensor not present." -> R.string.missing_emf_reason
    "Rotation Vector sensor not present." -> R.string.missing_solar_reason
    "Step counter/detector hardware not present." -> R.string.missing_step_counter_reason
    "Barometer pressure sensor not present." -> R.string.missing_dual_altimeter_reason
    "Ambient light sensor not present." -> R.string.missing_lux_reason
    "Proximity optical sensor not present." -> R.string.missing_proximity_reason
    "Ambient temperature sensor not present (using Battery Temp fallback)." -> R.string.missing_ambient_temp_reason
    else -> null
}

@StringRes
fun standardSensorTypeRes(type: Int): Int? = when (type) {
    Sensor.TYPE_ACCELEROMETER -> R.string.sensor_type_accelerometer
    Sensor.TYPE_MAGNETIC_FIELD -> R.string.sensor_type_magnetometer
    Sensor.TYPE_GYROSCOPE -> R.string.sensor_type_gyroscope
    Sensor.TYPE_LIGHT -> R.string.sensor_type_light
    Sensor.TYPE_PRESSURE -> R.string.sensor_type_pressure
    Sensor.TYPE_PROXIMITY -> R.string.sensor_type_proximity
    Sensor.TYPE_GRAVITY -> R.string.sensor_type_gravity
    Sensor.TYPE_LINEAR_ACCELERATION -> R.string.sensor_type_linear_acceleration
    Sensor.TYPE_ROTATION_VECTOR -> R.string.sensor_type_rotation_vector
    Sensor.TYPE_RELATIVE_HUMIDITY -> R.string.sensor_type_relative_humidity
    Sensor.TYPE_AMBIENT_TEMPERATURE -> R.string.sensor_type_ambient_temperature
    Sensor.TYPE_STEP_COUNTER -> R.string.sensor_type_step_counter
    Sensor.TYPE_STEP_DETECTOR -> R.string.sensor_type_step_detector
    else -> null
}

// Fragile: dipende dai literal di SensorRepository.exportCsvToUriAsync.
@StringRes
fun exportErrorRes(message: String): Int? = when (message) {
    "No recorded snapshots to export" -> R.string.export_error_no_snapshots
    "Failed to write CSV file" -> R.string.export_error_failed_write
    else -> null
}

@StringRes
fun cellularNetworkLabelRes(raw: String): Int? = when (raw) {
    "N/A" -> R.string.common_na
    "4G (LTE)" -> R.string.cellular_network_4g_lte
    "5G (NR)" -> R.string.cellular_network_5g_nr
    "3G (HSPA+)" -> R.string.cellular_network_3g_hspa_plus
    "3G (UMTS)" -> R.string.cellular_network_3g_umts
    "2G (EDGE/GSM)" -> R.string.cellular_network_2g_edge_gsm
    "Cellular Available" -> R.string.cellular_available
    else -> null
}

@StringRes
fun commonValueRes(raw: String): Int? = when (raw) {
    "N/A" -> R.string.common_na
    "Mobile Network" -> R.string.mobile_network
    "Unknown" -> R.string.cellular_unknown
    else -> null
}

// Fragile: dipende dai literal di GpsRepository.getConstellationName.
@StringRes
fun constellationLabelRes(raw: String): Int? = when (raw) {
    "GPS" -> R.string.constellation_gps
    "SBAS" -> R.string.constellation_sbas
    "GLONASS" -> R.string.constellation_glonass
    "QZSS" -> R.string.constellation_qzss
    "BeiDou" -> R.string.constellation_beidou
    "Galileo" -> R.string.constellation_galileo
    "NavIC" -> R.string.constellation_navic
    "UNKNOWN" -> R.string.constellation_unknown
    else -> null
}
