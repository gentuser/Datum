package io.github.gentuser.datum.ui.tools

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CompassCalibration
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.gentuser.datum.R
import io.github.gentuser.datum.data.sensors.GpsFix
import io.github.gentuser.datum.data.sensors.LuxMeterState
import io.github.gentuser.datum.data.sensors.ProximityCounterState
import io.github.gentuser.datum.data.sensors.ThermoHygrometerState
import io.github.gentuser.datum.data.sensors.VariometerState
import io.github.gentuser.datum.ui.labelRes
import io.github.gentuser.datum.ui.luxCategoryRes
import io.github.gentuser.datum.util.celsiusToFahrenheit
import io.github.gentuser.datum.util.metersToFeet
import kotlin.math.abs
import kotlin.math.log10

// -----------------------------------------------------------------------------
// Strumenti ambientali (Tool 8-11), renderizzati da InstrumentsScreen.
// -----------------------------------------------------------------------------
// Come in ImuComponents: composable stateless che ricevono uno stato
// StateFlow da SensorRepository (VariometerState, LuxMeterState,
// ProximityCounterState, ThermoHygrometerState) + callback. Le formule
// (barometro, punto di rugiada, heat index, trend pressione) stanno in
// util/AtmosphericUtils.kt e util/BarometricAltitude.kt.
// Nota: ThermoHygrometerState.qualitativeLevel / getLuxCategory() in util
// sono stringhe INGLESI duplicate: qui si usa luxCategoryRes() (localizzato)
// e il campo del modello viene usato solo come sentinel "N/A".
// -----------------------------------------------------------------------------
// Tool 8: Dual Altimeter & Variometer
// -----------------------------------------------------------------------------
@Composable
fun DualAltimeterVariometerToolView(
    state: VariometerState,
    gpsFix: GpsFix?,
    hasHardware: Boolean,
    onCalibrateQnhWithGps: (Double) -> Unit,
    onSetQnhManual: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!hasHardware) {
        HardwareUnavailableCard(
            toolName = stringResource(R.string.tool_dual_altimeter_variometer),
            sensorName = stringResource(R.string.sensor_type_pressure),
            modifier = modifier
        )
        return
    }

    var showQnhDialog by remember { mutableStateOf(false) }
    val gpsAltM = gpsFix?.altitudeM?.takeIf { !it.isNaN() }
    val baroAltM = state.baroAltitudeM

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.dual_altimeter_variometer_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = MaterialTheme.typography.labelSmall.letterSpacing,
                modifier = Modifier.weight(1f),
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(
                    R.string.trend_format,
                    state.pressureTrend.symbol,
                    stringResource(state.pressureTrend.labelRes()).uppercase()
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
                fontWeight = FontWeight.Bold,
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Side-by-Side Dual Altimeter Display
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Card(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = stringResource(R.string.barometric_alt_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = MaterialTheme.typography.labelSmall.letterSpacing,
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (baroAltM == null) {
                            stringResource(R.string.altitude_no_data_m)
                        } else {
                            stringResource(R.string.format_1f_m, baroAltM)
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (baroAltM == null) {
                            stringResource(R.string.altitude_no_data_ft)
                        } else {
                            stringResource(R.string.format_1f_ft, metersToFeet(baroAltM))
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Card(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = stringResource(R.string.gps_altitude_label_env),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        letterSpacing = MaterialTheme.typography.labelSmall.letterSpacing,
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (gpsAltM == null) {
                            stringResource(R.string.altitude_no_data_m)
                        } else {
                            stringResource(R.string.format_1f_m, gpsAltM)
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = if (gpsAltM == null) {
                            stringResource(R.string.altitude_no_data_ft)
                        } else {
                            stringResource(R.string.format_1f_ft, metersToFeet(gpsAltM))
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Variometer Vertical Speed
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    HudLabel(stringResource(R.string.variometer_vert_speed_label))
                    Spacer(modifier = Modifier.height(4.dp))
                    // Dead-zone: tiny speeds round to -0.0 and print as
                    // "-0,0 m/s (-0 ft/min)"; snap them to exact zero.
                    val displayVsMps = if (abs(state.verticalSpeedMps) < 0.05f) 0f else state.verticalSpeedMps
                    val displayVsFpm = if (abs(state.verticalSpeedMps) < 0.05f) 0f else state.verticalSpeedFpm
                    Text(
                        text = stringResource(R.string.variometer_value, displayVsMps, displayVsFpm),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            displayVsMps > 0.3f -> Color.Green
                            displayVsMps < -0.3f -> Color.Red
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
                Icon(
                    imageVector = Icons.Filled.Air,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Live Pressure Trend Line Graph
        if (state.pressureHistory.size > 1) {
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
                    val history = state.pressureHistory
                    val minP = history.minOf { it.second } - 0.5f
                    val maxP = history.maxOf { it.second } + 0.5f
                    val pRange = (maxP - minP).coerceAtLeast(1.0f)
                    val dx = w / (history.size - 1)

                    val path = Path()
                    history.forEachIndexed { i, pair ->
                        val x = i * dx
                        val y = h - ((pair.second - minP) / pRange * h)
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, Color.Cyan, style = Stroke(2.dp.toPx()))
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // QNH Calibration Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { gpsAltM?.let { onCalibrateQnhWithGps(it) } },
                enabled = gpsAltM != null,
                modifier = Modifier.weight(1f).height(44.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Filled.CompassCalibration, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    stringResource(R.string.calibrate_with_gps),
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    fontSize = 12.sp, letterSpacing = 0.sp
                )
            }
            OutlinedButton(
                onClick = { showQnhDialog = true },
                modifier = Modifier.weight(1f).height(44.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    stringResource(R.string.qnh_current_format, state.qnhHpa),
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    fontSize = 12.sp, letterSpacing = 0.sp
                )
            }
        }
    }

    // BUG locale (audit R5, stessa copia in DashboardScreen): "%.2f".format()
    // senza Locale produce "1013,25" in it-IT, ma toFloatOrNull() accetta
    // solo il punto -> la conferma fallisce e il dialog si chiude comunque.
    // Fix: String.format(Locale.US, ...) + input.replace(',', '.') + tenere
    // aperto il dialog su input invalido. Nessun keyboardType numerico.
    if (showQnhDialog) {
        var input by remember { mutableStateOf("%.2f".format(state.qnhHpa)) }
        AlertDialog(
            onDismissRequest = { showQnhDialog = false },
            title = { Text(stringResource(R.string.qnh_dialog_title)) },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text(stringResource(R.string.qnh_pressure_label)) },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        input.toFloatOrNull()?.takeIf { it > 0f }?.let { onSetQnhManual(it) }
                        showQnhDialog = false
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(stringResource(R.string.common_set), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, letterSpacing = 0.sp)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showQnhDialog = false },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(stringResource(R.string.common_cancel), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, letterSpacing = 0.sp)
                }
            }
        )
    }
}

// -----------------------------------------------------------------------------
// Tool 9: Lux Meter / Light Meter
// -----------------------------------------------------------------------------
@Composable
fun LuxMeterToolView(
    state: LuxMeterState,
    hasHardware: Boolean,
    onResetStats: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!hasHardware) {
        HardwareUnavailableCard(
            toolName = stringResource(R.string.tool_lux_meter),
            sensorName = "TYPE_LIGHT",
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
            HudLabel(stringResource(R.string.lux_meter_light_meter_label))
            Icon(Icons.Filled.LightMode, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.format_1f, state.currentLux),
            style = MaterialTheme.typography.displayLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = stringResource(R.string.lux_lx_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(8.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        ) {
            // state.qualitativeLevel e' la stringa INGLESE di
            // getLuxCategory() (modello): usata solo come sentinel "N/A".
            // La label mostrata viene ricalcolata localizzata via
            // luxCategoryRes(currentLux) — le due scale di soglie sono
            // duplicate e possono divergere (audit R6).
            val luxLabel = if (state.sampleCount == 0L && state.qualitativeLevel == "N/A") {
                stringResource(R.string.lux_na)
            } else {
                stringResource(luxCategoryRes(state.currentLux))
            }
            Text(
                text = luxLabel,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Visual Intensity Bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp)
                .background(Color.DarkGray, RoundedCornerShape(10.dp))
        ) {
            val fraction = if (state.currentLux <= 0f) 0f
            else (log10(state.currentLux.toDouble() + 1.0) / log10(50000.0)).toFloat().coerceIn(0f, 1f)

            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    color = Color.Yellow,
                    topLeft = Offset(0f, 0f),
                    size = Size(size.width * fraction, size.height)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                HudLabel(stringResource(R.string.lux_min))
                Text(
                    text = if (state.sampleCount == 0L) {
                        stringResource(R.string.value_placeholder_dash)
                    } else {
                        stringResource(R.string.format_1f, state.minLux)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                HudLabel(stringResource(R.string.lux_max))
                Text(
                    text = stringResource(R.string.format_1f, state.maxLux),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                HudLabel(stringResource(R.string.lux_avg))
                Text(
                    text = stringResource(R.string.format_1f, state.avgLux),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedButton(
            onClick = onResetStats,
            modifier = Modifier.fillMaxWidth().height(44.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Icon(Icons.Filled.Refresh, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                stringResource(R.string.lux_reset_stats),
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                fontSize = 12.sp, letterSpacing = 0.sp
            )
        }
    }
}

// -----------------------------------------------------------------------------
// Tool 10: Proximity Counter
// -----------------------------------------------------------------------------
@Composable
fun ProximityCounterToolView(
    state: ProximityCounterState,
    hasHardware: Boolean,
    onResetCount: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!hasHardware) {
        HardwareUnavailableCard(
            toolName = stringResource(R.string.missing_proximity_name),
            sensorName = "TYPE_PROXIMITY",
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
            HudLabel(stringResource(R.string.proximity_counter_label))
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(color = if (state.isNear) Color.Green else Color.Gray)
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(if (state.isNear) R.string.proximity_near else R.string.proximity_far),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (state.isNear) Color.Green else Color.Gray
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "${state.count}",
            style = MaterialTheme.typography.displayLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = stringResource(R.string.proximity_trigger_count_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Live raw distance and near/far state, side by side under the
        // counter, so it is obvious whether the sensor is actually firing.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.proximity_label),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.proximity_distance_format, state.distanceCm),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.proximity_state_label),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(if (state.isNear) R.string.proximity_near else R.string.proximity_far),
                    style = MaterialTheme.typography.labelLarge,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (state.isNear) Color.Green else Color.Gray,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.proximity_distance_max_range_format, state.distanceCm, state.maxRangeCm),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedButton(
            onClick = onResetCount,
            modifier = Modifier.fillMaxWidth().height(44.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Icon(Icons.Filled.Refresh, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                stringResource(R.string.proximity_reset),
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                fontSize = 12.sp, letterSpacing = 0.sp
            )
        }
    }
}

// -----------------------------------------------------------------------------
// Tool 11: Thermo-Hygrometer & Battery Temp
// -----------------------------------------------------------------------------
// NOTA: HardwareSensorSupport.hasThermoHygrometer e' sempre true (fallback
// temperatura batteria), quindi il ramo HardwareUnavailableCard qui sopra
// e' di fatto irraggiungibile. Senza TYPE_AMBIENT_TEMPERATURE si mostra
// batteryTempC — che vale 0.0f se registerReceiver restituisce null (vedi
// SensorRepository.updateBatteryTemperatureFallback).
@Composable
fun ThermoHygrometerToolView(
    state: ThermoHygrometerState,
    hasHardware: Boolean,
    modifier: Modifier = Modifier
) {
    if (!hasHardware) {
        HardwareUnavailableCard(
            toolName = stringResource(R.string.tool_thermo_hygrometer),
            sensorName = "TYPE_AMBIENT_TEMPERATURE / TYPE_RELATIVE_HUMIDITY",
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
            HudLabel(stringResource(R.string.thermo_hygrometer_diagnostics_label))
            Icon(Icons.Filled.Thermostat, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (state.isUsingBatteryFallback) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.BatteryChargingFull,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.ambient_temp_missing_fallback_message),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                HudLabel(
                    stringResource(
                        if (state.isUsingBatteryFallback) R.string.battery_temp_label else R.string.ambient_temp_label
                    )
                )
                val tempC = if (state.isUsingBatteryFallback) state.batteryTempC else state.ambientTempC
                Text(
                    text = if (tempC == null) {
                        stringResource(R.string.temp_no_data_c)
                    } else {
                        stringResource(R.string.format_1f_celsius, tempC)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = if (tempC == null) {
                        stringResource(R.string.temp_no_data_f)
                    } else {
                        stringResource(R.string.format_1f_fahrenheit, celsiusToFahrenheit(tempC))
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                HudLabel(stringResource(R.string.relative_humidity_abbrev_label))
                val hum = state.humidityPercent
                Text(
                    text = if (hum == null) {
                        stringResource(R.string.humidity_no_data)
                    } else {
                        stringResource(R.string.format_percent_1f, hum)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Calculated Parameters (Dew Point & Heat Index)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                HudLabel(stringResource(R.string.dew_point_label))
                val dp = state.dewPointC
                Text(
                    text = if (dp == null) {
                        stringResource(R.string.value_placeholder_dash)
                    } else {
                        stringResource(R.string.format_1f_celsius, dp)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                HudLabel(stringResource(R.string.heat_index_label))
                val hi = state.heatIndexC
                Text(
                    text = if (hi == null) {
                        stringResource(R.string.value_placeholder_dash)
                    } else {
                        stringResource(R.string.format_1f_celsius, hi)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
