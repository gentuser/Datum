package io.github.gentuser.datum.ui.tools

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.gentuser.datum.R
import io.github.gentuser.datum.data.sensors.CellularSignalState
import io.github.gentuser.datum.data.sensors.SimSignalInfo
import io.github.gentuser.datum.data.sensors.GnssRadarState
import io.github.gentuser.datum.data.sensors.GpsFix
import io.github.gentuser.datum.data.sensors.SoundLevelState
import io.github.gentuser.datum.data.sensors.WifiSignalState
import io.github.gentuser.datum.ui.cellularNetworkLabelRes
import io.github.gentuser.datum.ui.commonValueRes
import io.github.gentuser.datum.util.mpsToKmh
import io.github.gentuser.datum.util.mpsToKnots
import io.github.gentuser.datum.util.satellitePolarToCartesian

// -----------------------------------------------------------------------------
// Strumenti virtuali / radio (Tool 12-15), renderizzati da InstrumentsScreen.
// -----------------------------------------------------------------------------
// Stato da GpsRepository (GpsFix, GnssRadarState) e SensorRepository
// (SoundLevelState, WifiSignalState, CellularSignalState). Le conversioni
// (m/s -> km/h/nodi, bande Wi-Fi, dB, proiezione polare satelliti) stanno in
// util/RadioAudioUtils.kt. Le etichette di rete/operator/costellazione
// passano da Localizzazione via uguaglianza di stringhe in inglese
// (cellularNetworkLabelRes, commonValueRes, constellationLabelRes): fragile,
// da sostituire con enum (audit R6).
// -----------------------------------------------------------------------------
// Tool 12: GPS Speedometer & GNSS Satellite Radar
// -----------------------------------------------------------------------------
@Composable
fun GpsSpeedometerRadarToolView(
    gpsFix: GpsFix?,
    radarState: GnssRadarState,
    hasHardware: Boolean,
    modifier: Modifier = Modifier
) {
    if (!hasHardware) {
        HardwareUnavailableCard(
            toolName = stringResource(R.string.tool_gps_speedometer_radar),
            sensorName = "FEATURE_LOCATION_GPS",
            modifier = modifier
        )
        return
    }

    // gpsFix == null (nessun fix / permission revocata) e gpsFix.speedMps
    // == 0f (fermo, oppure Location senza hasSpeed()) sono indistinguibili
    // qui: si mostra 0.0 in tutti i casi. Il radar usa satellitePolarToCartesian()
    // (azimut 0 = Nord in alto, elevazione 90 = centro).
    val speedMps = gpsFix?.speedMps ?: 0f
    val speedKmh = mpsToKmh(speedMps)
    val speedKnots = mpsToKnots(speedMps)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            HudLabel(stringResource(R.string.gps_speedometer_gnss_radar_label))
            Icon(Icons.Filled.Radar, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = stringResource(R.string.format_1f, speedKmh),
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(stringResource(R.string.unit_kmh), style = MaterialTheme.typography.labelSmall)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = stringResource(R.string.format_1f, speedMps),
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary
                )
                Text(stringResource(R.string.unit_ms), style = MaterialTheme.typography.labelSmall)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = stringResource(R.string.format_1f, speedKnots),
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.tertiary
                )
                Text(stringResource(R.string.unit_knots), style = MaterialTheme.typography.labelSmall)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Polar Sky-Plot Radar Canvas
        Text(
            text = stringResource(R.string.gps_sky_plot_format, radarState.usedCount, radarState.totalCount),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(4.dp))

        Box(
            modifier = Modifier
                .size(220.dp)
                .background(Color.Black, CircleShape)
                .border(2.dp, MaterialTheme.colorScheme.outline, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val radius = size.minDimension / 2f - 10.dp.toPx()

                // Radar target circles (0 deg, 30 deg, 60 deg elevation)
                drawCircle(Color.Gray.copy(alpha = 0.3f), radius = radius, style = Stroke(1.dp.toPx()))
                drawCircle(Color.Gray.copy(alpha = 0.3f), radius = radius * 0.66f, style = Stroke(1.dp.toPx()))
                drawCircle(Color.Gray.copy(alpha = 0.3f), radius = radius * 0.33f, style = Stroke(1.dp.toPx()))

                // Radar N/E/S/W lines
                drawLine(Color.Gray.copy(alpha = 0.3f), Offset(cx - radius, cy), Offset(cx + radius, cy), 1.dp.toPx())
                drawLine(Color.Gray.copy(alpha = 0.3f), Offset(cx, cy - radius), Offset(cx, cy + radius), 1.dp.toPx())

                // Draw satellites
                radarState.satellites.forEach { sat ->
                    val (sx, sy) = satellitePolarToCartesian(
                        sat.elevationDeg,
                        sat.azimuthDeg,
                        cx,
                        cy,
                        radius
                    )
                    val color = when (sat.constellationName) {
                        "GPS" -> Color.Cyan
                        "Galileo" -> Color.Blue
                        "GLONASS" -> Color.Red
                        "BeiDou" -> Color.Yellow
                        else -> Color.Green
                    }
                    if (sat.usedInFix) {
                        drawCircle(color, radius = 6.dp.toPx(), center = Offset(sx, sy))
                    } else {
                        drawCircle(color, radius = 5.dp.toPx(), center = Offset(sx, sy), style = Stroke(1.5.dp.toPx()))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Constellation Color Legend
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            LegendItem(stringResource(R.string.constellation_gps), Color.Cyan)
            LegendItem(stringResource(R.string.constellation_galileo), Color.Blue)
            LegendItem(stringResource(R.string.constellation_glonass), Color.Red)
            LegendItem(stringResource(R.string.constellation_beidou), Color.Yellow)
        }
    }
}

@Composable
private fun LegendItem(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, CircleShape)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, fontSize = 10.sp)
    }
}

// -----------------------------------------------------------------------------
// Tool 13: Sound Level Meter & Basic FFT Analyzer
// -----------------------------------------------------------------------------
@Composable
fun SoundLevelMeterToolView(
    state: SoundLevelState,
    hasHardware: Boolean,
    onRequestPermission: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onResetStats: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!hasHardware) {
        HardwareUnavailableCard(
            toolName = stringResource(R.string.tool_sound_level),
            sensorName = "FEATURE_MICROPHONE",
            modifier = modifier
        )
        return
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            HudLabel(stringResource(R.string.sound_level_fft_analyzer_label))
            Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (!state.hasPermission) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.permission_microphone_required_title),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(R.string.sound_level_grant_hint),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Button(
                        onClick = onRequestPermission,
                        modifier = Modifier.height(44.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(stringResource(R.string.permission_grant), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, letterSpacing = 0.sp)
                    }
                }
            }
        }

        // NOTA: computeSpectrumBins() NON e' una FFT vera (e' energia per
        // chunk temporali, vedi RadioAudioUtils) e computeRmsDb() usa un
        // offset arbitrario +90 con clamp a 0: il silenzio vale 0.0 dB e
        // minDb mostra 0.0 invece di "—". Nome "FFT Analyzer" fuorviante.
        Text(
            text = stringResource(R.string.format_1f, state.currentDb),
            style = MaterialTheme.typography.displayLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            stringResource(R.string.decibels_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Spectrum Bins View
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
                .background(Color.Black, RoundedCornerShape(8.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val bins = state.spectrumBins
                if (bins.isNotEmpty()) {
                    val barW = w / bins.size
                    bins.forEachIndexed { i, norm ->
                        val barH = (h * norm).coerceIn(2f, h)
                        drawRect(
                            color = Color.Green,
                            topLeft = Offset(i * barW + 1.dp.toPx(), h - barH),
                            size = Size(barW - 2.dp.toPx(), barH)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                HudLabel(stringResource(R.string.min_db))
                Text(
                    if (state.minDb == Float.MAX_VALUE) {
                        stringResource(R.string.value_placeholder_dash)
                    } else {
                        stringResource(R.string.format_1f, state.minDb)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                HudLabel(stringResource(R.string.max_db))
                Text(
                    stringResource(R.string.format_1f, state.maxDb),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                HudLabel(stringResource(R.string.peak_db))
                Text(
                    stringResource(R.string.format_1f, state.peakDb),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Avvia / Reset: equal weight + height so both stay on one row.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.isRecording) {
                Button(
                    onClick = onStop,
                    modifier = Modifier.weight(1f).height(44.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Filled.Pause, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.common_pause), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, letterSpacing = 0.sp)
                }
            } else {
                Button(
                    onClick = onStart,
                    modifier = Modifier.weight(1f).height(44.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.common_start), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, letterSpacing = 0.sp)
                }
            }
            OutlinedButton(
                onClick = onResetStats,
                modifier = Modifier.weight(1f).height(44.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.sound_reset_stats), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, letterSpacing = 0.sp)
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Tool 14: Wi-Fi Signal Analyzer
// -----------------------------------------------------------------------------
@Composable
fun WifiAnalyzerToolView(
    state: WifiSignalState,
    hasHardware: Boolean,
    modifier: Modifier = Modifier
) {
    if (!hasHardware) {
        HardwareUnavailableCard(
            toolName = stringResource(R.string.tool_wifi_signal_analyzer),
            sensorName = "FEATURE_WIFI",
            modifier = modifier
        )
        return
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            HudLabel(stringResource(R.string.wifi_analyzer_label))
            Icon(Icons.Filled.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.wifi_rssi_format, state.rssiDbm),
            style = MaterialTheme.typography.displayLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        // Su API 31+ senza ACCESS_FINE_LOCATION, WifiManager.connectionInfo
        // restituisce SSID "<unknown ssid>" e BSSID 02:00:00:00:00:00:
        // qui vengono mostrati come se fossero reali. La qualita' % usa
        // l'euristica ((rssi+100)*2) in SensorRepository, non uno standard.
        Text(
            text = stringResource(
                R.string.wifi_ssid_format,
                commonValueRes(state.ssid)?.let { stringResource(it) } ?: state.ssid
            ),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                HudLabel(
                    stringResource(R.string.wifi_band_label),
                    modifier = Modifier.fillMaxWidth(),
                    fontSize = 10.sp,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Text(
                    commonValueRes(state.bandName)?.let { stringResource(it) } ?: state.bandName,
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                HudLabel(
                    stringResource(R.string.wifi_link_speed_label),
                    modifier = Modifier.fillMaxWidth(),
                    fontSize = 10.sp,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Text(
                    stringResource(R.string.wifi_link_speed_format, state.linkSpeedMbps),
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                HudLabel(
                    stringResource(R.string.wifi_quality_label),
                    modifier = Modifier.fillMaxWidth(),
                    fontSize = 10.sp,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Text(
                    stringResource(R.string.wifi_quality_format, state.qualityPercent),
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.tertiary,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Tool 15: Cellular Signal Info
// -----------------------------------------------------------------------------
// `state.sims` viene popolato da SensorRepository.updateCellularInfo():
// senza READ_PHONE_STATE resta la entry di fallback (slot 0, signalDbm
// null -> "-- dBm"), ma isConnected e' comunque true e networkType
// puo' essere "Cellular Available" anche senza servizio. Le label di
// rete/operator passano da cellularNetworkLabelRes/commonValueRes via
// stringhe inglesi (audit R6).
@Composable
fun CellularSignalToolView(
    state: CellularSignalState,
    hasHardware: Boolean,
    modifier: Modifier = Modifier
) {
    if (!hasHardware) {
        HardwareUnavailableCard(
            toolName = stringResource(R.string.tool_cellular_info),
            sensorName = "FEATURE_TELEPHONY",
            modifier = modifier
        )
        return
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            HudLabel(stringResource(R.string.cellular_signal_info_label))
            Icon(Icons.Filled.CellTower, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Allow wrapping: at displaySmall a long label (e.g. the Italian
        // "Rete cellulare disconnessa") was truncated to "Rete cellulare dis…"
        // with single-line ellipsis.
        Text(
            text = cellularNetworkLabelRes(state.networkType)?.let { stringResource(it) } ?: state.networkType,
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        // Per-SIM blocks already show each operator; only repeat it for the
        // single-SIM / fallback rendering below.
        if (state.sims.size <= 1) {
            Text(
                text = stringResource(
                    R.string.cellular_operator_format,
                    commonValueRes(state.operatorName)?.let { stringResource(it) } ?: state.operatorName
                ),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (state.sims.isNotEmpty()) {
            state.sims.forEachIndexed { index, sim ->
                if (index > 0) {
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(8.dp))
                }
                SimSignalBlock(sim)
                Spacer(modifier = Modifier.height(8.dp))
            }
        } else {
            SimSignalBlock(
                SimSignalInfo(
                    slotIndex = 0,
                    operatorName = state.operatorName,
                    signalDbm = state.signalDbm.takeIf { it != 0 },
                    signalLevel = state.signalLevel
                ),
                showHeader = false
            )
        }
    }
}

/** One SIM's operator + dBm / level pair. Columns share weight and a 12.dp gap. */
@Composable
private fun SimSignalBlock(sim: SimSignalInfo, showHeader: Boolean = true) {
    if (showHeader) {
        Text(
            text = stringResource(
                R.string.cellular_sim_format,
                sim.slotIndex + 1,
                commonValueRes(sim.operatorName)?.let { stringResource(it) } ?: sim.operatorName
            ),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(4.dp))
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.cellular_signal_strength_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sim.signalDbm?.let { stringResource(R.string.cellular_signal_dbm_format, it) }
                    ?: stringResource(R.string.cellular_dbm_unavailable),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.cellular_signal_level_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.cellular_signal_level_format, sim.signalLevel.coerceIn(0, 4)),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.tertiary,
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
            )
        }
    }
}
