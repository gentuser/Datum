package io.github.gentuser.datum.data.sensors

import android.content.Context
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.content.pm.PackageManager
import android.location.LocationManager
import android.location.LocationRequest
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// Repository GPS/GNSS, separata da SensorRepository: LocationListener su
// GPS_PROVIDER (fallback NETWORK_PROVIDER) + GnssStatus.Callback per il radar
// satelliti. Chiamata da MainActivity.DatumApp su ON_START/ON_STOP (e da
// DashboardViewModel.onCleared). Stato: fix, gnssRadarState, isAvailable.
// ATTENZIONE (audit R1): start() ritorna senza retry se manca il permesso o
// nessun provider e' abilitato; chi concede il permesso in sessione non
// riavvia il GPS finche' non si va in background e si torna. Vedi anche i
// commenti su start()/onProviderEnabled() qui sotto.
class GpsRepository(context: Context) : LocationListener {

    private val appContext = context.applicationContext

    private val locationManager =
        appContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private val _fix = MutableStateFlow<GpsFix?>(null)
    val fix: StateFlow<GpsFix?> = _fix.asStateFlow()

    private val _gnssRadarState = MutableStateFlow(GnssRadarState())
    val gnssRadarState: StateFlow<GnssRadarState> = _gnssRadarState.asStateFlow()

    private val _isAvailable = MutableStateFlow(false)
    val isAvailable: StateFlow<Boolean> = _isAvailable.asStateFlow()

    private var running = false
    private var activeProvider: String? = null
    private var satelliteCount = 0

    private val gnssStatusCallback = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatus) {
            satelliteCount = status.satelliteCount
            _fix.value?.let { _fix.value = it.copy(satellites = satelliteCount) }

            val list = mutableListOf<GnssSatelliteInfo>()
            var used = 0
            for (i in 0 until status.satelliteCount) {
                val svid = status.getSvid(i)
                val cType = status.getConstellationType(i)
                val cName = getConstellationName(cType)
                val elev = status.getElevationDegrees(i)
                val az = status.getAzimuthDegrees(i)
                val cn0 = status.getCn0DbHz(i)
                val usedInFix = status.usedInFix(i)
                if (usedInFix) used++
                list.add(GnssSatelliteInfo(svid, cType, cName, elev, az, cn0, usedInFix))
            }
            _gnssRadarState.value = GnssRadarState(
                satellites = list,
                usedCount = used,
                totalCount = status.satelliteCount
            )
        }
    }

    private fun hasLocationPermission(): Boolean = ContextCompat.checkSelfPermission(
        appContext, android.Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(
            appContext, android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

    // BUG R1 (audit): se il permesso manca o nessun provider e' abilitato,
    // ritorna lasciando running=false. PermissionGate non richiama start()
    // dopo il grant, quindi il GPS resta spento fino al prossimo ON_START.
    // runCatching su registerGnssStatusCallback inghiotte l'errore e running
    // viene comunque impostato a true (righe qui sotto).
    fun start() {
        if (running) return
        if (!hasLocationPermission()) {
            // Don't touch LocationManager without permission: a denied
            // request would throw SecurityException and mask the reason.
            _isAvailable.value = false
            return
        }
        val provider = when {
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ->
                LocationManager.GPS_PROVIDER
            locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ->
                LocationManager.NETWORK_PROVIDER
            else -> null
        } ?: return

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val request = LocationRequest.Builder(1000L)
                    .setQuality(LocationRequest.QUALITY_HIGH_ACCURACY)
                    .setMinUpdateIntervalMillis(1000L)
                    .setMinUpdateDistanceMeters(1f)
                    .setMaxUpdateDelayMillis(2000L)
                    .build()
                locationManager.requestLocationUpdates(
                    provider, request, ContextCompat.getMainExecutor(appContext), this
                )
            } else {
                @Suppress("DEPRECATION")
                locationManager.requestLocationUpdates(
                    provider,
                    1000L,
                    1f,
                    this
                )
            }
            runCatching { locationManager.registerGnssStatusCallback(gnssStatusCallback) }
            activeProvider = provider
            running = true
            _isAvailable.value = true
        } catch (_: SecurityException) {
            _isAvailable.value = false
        }
    }

    /** Idempotent: safe to call from ON_STOP, DisposableEffect.onDispose and onCleared. */
    fun stop() {
        if (!running) return
        running = false
        activeProvider = null
        runCatching { locationManager.removeUpdates(this) }
        runCatching { locationManager.unregisterGnssStatusCallback(gnssStatusCallback) }
        _isAvailable.value = false
    }

    // satelliteCount e' una plain var condivisa con onSatelliteStatusChanged
    // (che riscrive _fix con copy(satellites=...)): sovrascritture
    // concorrenti tra i due callback possono perdere un aggiornamento.
    override fun onLocationChanged(location: Location) {
        _fix.value = location.toGpsFix(satelliteCount)
    }

    // BUG R1 (audit): imposta solo _isAvailable=true senza richiedere update
    // se start() aveva fallito per provider disabilitato: isAvailable puo'
    // risultare true mentre running==false e nessun fix arriva.
    override fun onProviderEnabled(provider: String) {
        _isAvailable.value = true
    }

    override fun onProviderDisabled(provider: String) {
        if (provider == activeProvider) _isAvailable.value = false
    }

    override fun onStatusChanged(
        provider: String?,
        status: Int,
        extras: android.os.Bundle?
    ) = Unit
}

private fun Location.toGpsFix(satellites: Int): GpsFix = GpsFix(
    latitude = latitude,
    longitude = longitude,
    altitudeM = if (hasAltitude()) altitude else Double.NaN,
    speedMps = if (hasSpeed()) speed else 0f,
    accuracyM = if (hasAccuracy()) accuracy else Float.NaN,
    satellites = satellites,
    timeMillis = time
)

// Nomi costellazione in inglese: la UI li rimappa a R.string via
// Localization.constellationLabelRes() con uguaglianza esatta (audit R6).
private fun getConstellationName(type: Int): String {
    return when (type) {
        GnssStatus.CONSTELLATION_GPS -> "GPS"
        GnssStatus.CONSTELLATION_SBAS -> "SBAS"
        GnssStatus.CONSTELLATION_GLONASS -> "GLONASS"
        GnssStatus.CONSTELLATION_QZSS -> "QZSS"
        GnssStatus.CONSTELLATION_BEIDOU -> "BeiDou"
        GnssStatus.CONSTELLATION_GALILEO -> "Galileo"
        GnssStatus.CONSTELLATION_IRNSS -> "NavIC"
        else -> "UNKNOWN"
    }
}
