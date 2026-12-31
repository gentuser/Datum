package io.github.gentuser.datum.ui.dashboard

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import io.github.gentuser.datum.R
import io.github.gentuser.datum.ui.cardinalResFromAzimuth
import io.github.gentuser.datum.ui.missingFeatureNameRes
import io.github.gentuser.datum.ui.missingFeatureReasonRes
import io.github.gentuser.datum.ui.tools.AltimeterDial
import io.github.gentuser.datum.ui.tools.CompassDial
import io.github.gentuser.datum.ui.tools.DataLoggingCard
import io.github.gentuser.datum.ui.tools.HudCard
import io.github.gentuser.datum.ui.tools.PermissionGate
import io.github.gentuser.datum.ui.tools.rememberPermissionState
import io.github.gentuser.datum.ui.tools.HudLabel
import io.github.gentuser.datum.ui.tools.HudValue
import io.github.gentuser.datum.ui.tools.StatusDot
import io.github.gentuser.datum.util.generateCsvFileName
import io.github.gentuser.datum.util.normalizeAzimuthDeg

// Schermata Dashboard (tab 1): riepilogo hardware, DataLoggingCard,
// widget GPS (dietro PermissionGate), bussola e altimetro barometrico.
// `caps`/`hw`/`missing` sono snapshot calcolati in SensorRepository.init:
// se un sensore dinamico compare dopo, la schermata non lo vede mai.
// `collectAsState()` (non WithLifecycle) su 7 flussi. Il permesso GPS qui
// e' locale a questa schermata: concederlo NON richiama
// gpsRepository.start() (vedi audit R1) — serve andare in background e
// tornare. I `gpsFix!!` sotto sono protetti dai branch null/NaN ma
// fragili: preferire smart-cast su copie locali.
@Composable
fun DashboardScreen(viewModel: DashboardViewModel, modifier: Modifier = Modifier) {
    val repository = viewModel.sensorRepository
    val caps = repository.deviceCapabilities
    val hw = repository.hardwareSupport
    val missing = repository.missingFeatures

    val compassState by repository.compassState.collectAsState()
    val pressure by repository.pressureHpa.collectAsState()
    val qnh by repository.qnhHpa.collectAsState()
    val baroAlt by repository.barometricAltitudeM.collectAsState()
    val gpsFix by viewModel.gpsRepository.fix.collectAsState()
    val gpsAvailable by viewModel.gpsRepository.isAvailable.collectAsState()
    val dataLoggingState by viewModel.dataLoggingState.collectAsState()

    // GPS permission is requested lazily here, not at app startup.
    val locationPermission = rememberPermissionState(android.Manifest.permission.ACCESS_FINE_LOCATION)

    val createCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            viewModel.exportDataLogsToUri(uri)
        }
    }

    var showQnhDialog by remember { mutableStateOf(false) }
    var expandMissingSection by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.dashboard_hardware_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )

        // 1. Hardware Summary Header Card
        HudCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Sensors,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.dashboard_sensors_detected, caps.sensorCount),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.dashboard_capabilities_subtitle_text),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                CapabilityBadge(stringResource(R.string.capability_gps), caps.hasGps)
                CapabilityBadge(stringResource(R.string.capability_camera), caps.hasCamera)
                CapabilityBadge(stringResource(R.string.capability_mic), caps.hasMicrophone)
                CapabilityBadge(stringResource(R.string.capability_wifi), caps.hasWifi)
                CapabilityBadge(stringResource(R.string.capability_cellular), caps.hasTelephony)
                CapabilityBadge(stringResource(R.string.capability_battery_temp), caps.hasBatteryTemp)
            }
        }

        // 2. CSV Data Logging Card
        DataLoggingCard(
            state = dataLoggingState,
            onStartRecording = { viewModel.startDataLogging() },
            // Stop + lancio immediato del picker SAF: se l'utente annulla
            // (uri == null nel callback), nessun export e nessun feedback
            // (exportStatus resta Idle). Il controllo recordCount > 0 e'
            // solo qui in UI: l'errore "No recorded snapshots" del
            // repository e' di fatto irraggiungibile da questa schermata.
            onStopRecording = {
                viewModel.stopDataLogging()
                if (viewModel.dataLoggingState.value.recordCount > 0) {
                    createCsvLauncher.launch(generateCsvFileName())
                }
            },
            onExportCsv = {
                if (viewModel.dataLoggingState.value.recordCount > 0) {
                    createCsvLauncher.launch(generateCsvFileName())
                }
            },
            onClearLogs = { viewModel.clearDataLogs() }
        )

        // 3. Dynamic Tool Widgets (Only rendered if hardware sensor is present)

        // GPS Widget
        if (caps.hasGps) {
            PermissionGate(
                state = locationPermission,
                title = stringResource(R.string.permission_location_required_title),
                explanation = stringResource(R.string.permission_location_explanation_dashboard),
                modifier = Modifier.fillMaxWidth()
            ) {
                HudCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HudLabel(stringResource(R.string.gps_gnss_location_label))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(
                            color = if (gpsAvailable) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.padding(horizontal = 6.dp))
                        Text(
                            text = stringResource(if (gpsAvailable) R.string.gps_fix else R.string.gps_no_fix),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (gpsAvailable) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.error
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (gpsFix == null) {
                    Text(
                        text = stringResource(R.string.gps_no_coordinates_placeholder),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = stringResource(R.string.gps_coordinates, gpsFix!!.latitude, gpsFix!!.longitude),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column {
                        HudLabel(stringResource(R.string.gps_speed_label))
                        Text(
                            text = if (gpsFix == null) {
                                stringResource(R.string.value_placeholder_decimal)
                            } else {
                                stringResource(R.string.gps_speed_value, gpsFix!!.speedMps * 3.6f)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Column {
                        HudLabel(stringResource(R.string.gps_altitude_label))
                        Text(
                            text = if (gpsFix == null || gpsFix!!.altitudeM.isNaN()) {
                                stringResource(R.string.value_placeholder_decimal)
                            } else {
                                stringResource(R.string.gps_altitude_value, gpsFix!!.altitudeM)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Column {
                        HudLabel(stringResource(R.string.gps_accuracy_label))
                        Text(
                            text = if (gpsFix == null || gpsFix!!.accuracyM.isNaN()) {
                                stringResource(R.string.value_placeholder_decimal)
                            } else {
                                stringResource(R.string.gps_accuracy_value, gpsFix!!.accuracyM)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Column {
                        HudLabel(stringResource(R.string.gps_sats_label))
                        Text(
                            text = gpsFix?.satellites?.toString() ?: stringResource(R.string.value_placeholder_dash),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                } // Row
            } // HudCard
            } // PermissionGate
        } // if (caps.hasGps)

        // Compass Widget
        if (hw.hasCompass) {
            HudCard(modifier = Modifier.fillMaxWidth()) {
                HudLabel(stringResource(R.string.compass_azimuth_label))
                CompassDial(
                    azimuthDeg = compassState?.azimuthDeg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                )
                if (compassState != null) {
                    val azimuth = normalizeAzimuthDeg(compassState!!.azimuthDeg)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(cardinalResFromAzimuth(azimuth)),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.compass_azimuth, azimuth.toInt()),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(
                                R.string.compass_pitch_roll,
                                compassState!!.pitchDeg,
                                compassState!!.rollDeg
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Barometer / Altimeter Widget
        if (hw.hasDualAltimeter) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AltimeterDial(
                    label = stringResource(R.string.barometric_altitude_label),
                    valueM = baroAlt,
                    color = MaterialTheme.colorScheme.primary
                )
                HudCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            HudLabel(stringResource(R.string.baro_pressure_label))
                            HudValue(
                                value = pressure?.let { stringResource(R.string.format_1f, it) }
                                    ?: stringResource(R.string.value_placeholder_altitude),
                                unit = stringResource(R.string.unit_hpa)
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            HudLabel(stringResource(R.string.qnh_reference_label))
                            TextButton(
                                onClick = { showQnhDialog = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.qnh_value, qnh),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.secondary,
                                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Expandable Section: Missing / Unavailable Hardware Features
        if (missing.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
                )
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandMissingSection = !expandMissingSection },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.unavailable_features_count_format, missing.size),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Icon(
                            imageVector = if (expandMissingSection) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }

                    AnimatedVisibility(visible = expandMissingSection) {
                        Column(
                            modifier = Modifier.padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.unavailable_features_explanation),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            missing.forEach { item ->
                                val localizedName = missingFeatureNameRes(item.featureName)?.let { stringResource(it) }
                                    ?: item.featureName
                                val localizedReason = missingFeatureReasonRes(item.reason)?.let { stringResource(it) }
                                    ?: item.reason
                                Row(verticalAlignment = Alignment.Top) {
                                    Icon(
                                        imageVector = Icons.Filled.Warning,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Column {
                                        Text(
                                            text = localizedName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.unavailable_feature_required,
                                                item.requiredSensor,
                                                localizedReason
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showQnhDialog) {
        // BUG locale (audit R5, stessa copia in EnvironmentalComponents):
        // format senza Locale -> "1013,25" in it-IT, ma toFloatOrNull()
        // accetta solo il punto; la conferma fallisce e il dialog si chiude.
        var input by remember { mutableStateOf("%.2f".format(qnh)) }
        AlertDialog(
            onDismissRequest = { showQnhDialog = false },
            title = { Text(stringResource(R.string.qnh_dialog_title_dashboard)) },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text(stringResource(R.string.qnh_pressure_dialog_label)) },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        input.toFloatOrNull()?.takeIf { it > 0f }?.let { repository.setQnh(it) }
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

@Composable
private fun CapabilityBadge(label: String, isPresent: Boolean) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isPresent) MaterialTheme.colorScheme.tertiaryContainer
            else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusDot(
                color = if (isPresent) MaterialTheme.colorScheme.tertiary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (isPresent) MaterialTheme.colorScheme.onTertiaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
