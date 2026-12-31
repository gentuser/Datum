package io.github.gentuser.datum.ui.tools

import android.Manifest
import android.os.Build

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.gentuser.datum.R
import io.github.gentuser.datum.ui.dashboard.DashboardViewModel
import io.github.gentuser.datum.ui.titleRes
import io.github.gentuser.datum.util.Instrument
import io.github.gentuser.datum.util.InstrumentSelection
import io.github.gentuser.datum.ui.tools.ArtificialHorizonToolView
import io.github.gentuser.datum.ui.tools.CellularSignalToolView
import io.github.gentuser.datum.ui.tools.CompassToolView
import io.github.gentuser.datum.ui.tools.DualAltimeterVariometerToolView
import io.github.gentuser.datum.ui.tools.GpsSpeedometerRadarToolView
import io.github.gentuser.datum.ui.tools.HudCard
import io.github.gentuser.datum.ui.tools.LuxMeterToolView
import io.github.gentuser.datum.ui.tools.MetalEmfToolView
import io.github.gentuser.datum.ui.tools.ProximityCounterToolView
import io.github.gentuser.datum.ui.tools.SeismographToolView
import io.github.gentuser.datum.ui.tools.SolarAlignerToolView
import io.github.gentuser.datum.ui.tools.SoundLevelMeterToolView
import io.github.gentuser.datum.ui.tools.SpiritLevelToolView
import io.github.gentuser.datum.ui.tools.StepCounterToolView
import io.github.gentuser.datum.ui.tools.ThermoHygrometerToolView
import io.github.gentuser.datum.ui.tools.WifiAnalyzerToolView

// Schermata strumenti (tab 2): rende solo gli Instrument in
// `viewModel.selectedInstruments` (persistiti in SharedPreferences da
// DashboardViewModel). ATTENZIONE: sottoscrive 16 StateFlow INCONDIZIONATAMENTE
// (collectAsState, non WithLifecycle) anche per strumenti deselezionati:
// ogni emissione a 33 ms (bussola, spirit level, sismografo) ricompone
// tutto lo schermo. I `rememberPermissionState(...)` sono chiamati dentro
// branch `if (selected)` (step, GPS, audio, telefono): rememberLauncher...
// andrebbe dichiarato incondizionatamente in cima. I tool gated passano
// `state.copy(hasPermission = true)` invece di sincronizzare il flag nel
// repository — setActivityPermissionGranted/setAudioPermissionGranted
// restano metodi morti.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InstrumentsScreen(
    viewModel: DashboardViewModel,
    modifier: Modifier = Modifier
) {
    val repository = viewModel.sensorRepository
    val compassState by repository.compassState.collectAsState()
    val magnetometerAccuracy by repository.magnetometerAccuracy.collectAsState()
    val spiritLevelState by repository.spiritLevelState.collectAsState()
    val seismographState by repository.seismographState.collectAsState()
    val emfState by repository.emfState.collectAsState()
    val solarAlignerState by repository.solarAlignerState.collectAsState()
    val stepCounterState by repository.stepCounterState.collectAsState()
    val variometerState by repository.variometerState.collectAsState()
    val luxMeterState by repository.luxMeterState.collectAsState()
    val proximityCounterState by repository.proximityCounterState.collectAsState()
    val thermoHygrometerState by repository.thermoHygrometerState.collectAsState()
    val soundLevelState by repository.soundLevelState.collectAsState()
    val wifiSignalState by repository.wifiSignalState.collectAsState()
    val cellularSignalState by repository.cellularSignalState.collectAsState()

    val gpsFix by viewModel.gpsRepository.fix.collectAsState()
    val gnssRadarState by viewModel.gpsRepository.gnssRadarState.collectAsState()

    val hw = repository.hardwareSupport

    val selectedInstruments by viewModel.selectedInstruments.collectAsState()
    var showInstrumentMenu by remember { mutableStateOf(false) }

    if (showInstrumentMenu) {
        InstrumentSelectionSheet(
            selected = selectedInstruments,
            onToggle = viewModel::toggleInstrument,
            onToggleAll = viewModel::toggleAllInstruments,
            onDismiss = { showInstrumentMenu = false }
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { showInstrumentMenu = true }) {
                Icon(
                    imageVector = Icons.Default.Menu,
                    contentDescription = stringResource(R.string.instruments_select_instruments)
                )
            }
            Text(
                text = if (InstrumentSelection.isAllSelected(selectedInstruments)) {
                    stringResource(R.string.instruments_all_instruments)
                } else if (selectedInstruments.isEmpty()) {
                    stringResource(R.string.instruments_no_instruments_selected)
                } else {
                    pluralStringResource(
                        R.plurals.instruments_selected_count,
                        selectedInstruments.size,
                        selectedInstruments.size
                    )
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
        }

        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.instruments_sensors_hub_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )

            // Section 1: Motion & Orientation (IMU)
            if (Instrument.COMPASS in selectedInstruments) {
                HudCard(modifier = Modifier.fillMaxWidth()) {
                    CompassToolView(
                        compassState = compassState,
                        accuracy = magnetometerAccuracy,
                        hasHardware = hw.hasCompass
                    )
                }
            }

            if (Instrument.SPIRIT_LEVEL in selectedInstruments) {
                HudCard(modifier = Modifier.fillMaxWidth()) {
                    SpiritLevelToolView(
                        state = spiritLevelState,
                        hasHardware = hw.hasSpiritLevel,
                        onTare = { repository.tareSpiritLevel() },
                        onResetTare = { repository.resetSpiritLevelTare() }
                    )
                }
            }

            if (Instrument.ATTITUDE_HORIZON in selectedInstruments) {
                HudCard(modifier = Modifier.fillMaxWidth()) {
                    ArtificialHorizonToolView(
                        compassState = compassState,
                        hasHardware = hw.hasArtificialHorizon
                    )
                }
            }

            if (Instrument.SEISMOGRAPH in selectedInstruments) {
                HudCard(modifier = Modifier.fillMaxWidth()) {
                    SeismographToolView(
                        state = seismographState,
                        hasHardware = hw.hasSeismograph,
                        onStart = { repository.startSeismographCountdown() },
                        onPause = { repository.pauseSeismograph() },
                        onReset = { repository.resetSeismograph() },
                        onSetScale = { repository.setSeismographScale(it) },
                        onSetAlertThreshold = { repository.setSeismographAlertThreshold(it) }
                    )
                }
            }

            if (Instrument.EMF_DETECTOR in selectedInstruments) {
                HudCard(modifier = Modifier.fillMaxWidth()) {
                    MetalEmfToolView(
                        state = emfState,
                        hasHardware = hw.hasMagnetometer,
                        onTare = { repository.tareEmfBaseline() },
                        onResetTare = { repository.resetEmfBaseline() },
                        onSetAlertThreshold = { repository.setEmfAlertThreshold(it) }
                    )
                }
            }

            if (Instrument.SOLAR_ALIGNER in selectedInstruments) {
                HudCard(modifier = Modifier.fillMaxWidth()) {
                    SolarAlignerToolView(
                        state = solarAlignerState,
                        hasHardware = hw.hasSolarAligner,
                        onSetTarget = { az, tilt -> repository.setSolarTarget(az, tilt) }
                    )
                }
            }

            if (Instrument.STEP_COUNTER in selectedInstruments) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val stepPermission = rememberPermissionState(Manifest.permission.ACTIVITY_RECOGNITION)
                    PermissionGate(
                        state = stepPermission,
                        title = stringResource(R.string.activity_recognition_permission_required_title),
                        explanation = stringResource(R.string.permission_activity_recognition_explanation),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        HudCard(modifier = Modifier.fillMaxWidth()) {
                            StepCounterToolView(
                                state = stepCounterState.copy(hasPermission = true),
                                hasHardware = hw.hasStepCounter,
                                onRequestPermission = stepPermission.request,
                                onReset = { repository.resetStepCounter() },
                                onSetStrideLength = { repository.setStrideLength(it) }
                            )
                        }
                    }
                } else {
                    HudCard(modifier = Modifier.fillMaxWidth()) {
                        StepCounterToolView(
                            state = stepCounterState.copy(hasPermission = true),
                            hasHardware = hw.hasStepCounter,
                            onRequestPermission = {},
                            onReset = { repository.resetStepCounter() },
                            onSetStrideLength = { repository.setStrideLength(it) }
                        )
                    }
                }
            }

            // Section 2: Environmental & Atmospheric
            if (Instrument.DUAL_ALTIMETER in selectedInstruments) {
                HudCard(modifier = Modifier.fillMaxWidth()) {
                    DualAltimeterVariometerToolView(
                        state = variometerState,
                        gpsFix = gpsFix,
                        hasHardware = hw.hasDualAltimeter,
                        onCalibrateQnhWithGps = { repository.calibrateQnhWithGps(it) },
                        onSetQnhManual = { repository.setQnh(it) }
                    )
                }
            }

            if (Instrument.LUX_METER in selectedInstruments) {
                HudCard(modifier = Modifier.fillMaxWidth()) {
                    LuxMeterToolView(
                        state = luxMeterState,
                        hasHardware = hw.hasLuxMeter,
                        onResetStats = { repository.resetLuxStats() }
                    )
                }
            }

            if (Instrument.PROXIMITY in selectedInstruments) {
                HudCard(modifier = Modifier.fillMaxWidth()) {
                    ProximityCounterToolView(
                        state = proximityCounterState,
                        hasHardware = hw.hasProximityCounter,
                        onResetCount = { repository.resetProximityCounter() }
                    )
                }
            }

            if (Instrument.THERMO_HYGMOMETER in selectedInstruments) {
                HudCard(modifier = Modifier.fillMaxWidth()) {
                    ThermoHygrometerToolView(
                        state = thermoHygrometerState,
                        hasHardware = hw.hasThermoHygrometer
                    )
                }
            }

            // Section 3: Virtual & Radio Sensors
            if (Instrument.GPS_SPEED_RADAR in selectedInstruments) {
                val locationPermission = rememberPermissionState(Manifest.permission.ACCESS_FINE_LOCATION)
                PermissionGate(
                    state = locationPermission,
                    title = stringResource(R.string.permission_location_required_title),
                    explanation = stringResource(R.string.permission_location_speedometer_explanation),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    HudCard(modifier = Modifier.fillMaxWidth()) {
                        GpsSpeedometerRadarToolView(
                            gpsFix = gpsFix,
                            radarState = gnssRadarState,
                            hasHardware = hw.hasGnssRadar
                        )
                    }
                }
            }

            if (Instrument.SOUND_LEVEL_METER in selectedInstruments) {
                val audioPermission = rememberPermissionState(Manifest.permission.RECORD_AUDIO)
                PermissionGate(
                    state = audioPermission,
                    title = stringResource(R.string.permission_microphone_required_title),
                    explanation = stringResource(R.string.permission_microphone_explanation_long),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    HudCard(modifier = Modifier.fillMaxWidth()) {
                        SoundLevelMeterToolView(
                            state = soundLevelState.copy(hasPermission = true),
                            hasHardware = hw.hasSoundLevelMeter,
                            onRequestPermission = audioPermission.request,
                            onStart = { repository.startSoundLevelMeter() },
                            onStop = { repository.stopSoundLevelMeter() },
                            onResetStats = { repository.resetSoundStats() }
                        )
                    }
                }
            }

            if (Instrument.WIFI_ANALYZER in selectedInstruments) {
                HudCard(modifier = Modifier.fillMaxWidth()) {
                    WifiAnalyzerToolView(
                        state = wifiSignalState,
                        hasHardware = hw.hasWifiAnalyzer
                    )
                }
            }

            if (Instrument.CELLULAR_INFO in selectedInstruments) {
                val phonePermission = rememberPermissionState(Manifest.permission.READ_PHONE_STATE)
                PermissionGate(
                    state = phonePermission,
                    title = stringResource(R.string.permission_phone_state_required_title),
                    explanation = stringResource(R.string.permission_phone_state_explanation_long),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    HudCard(modifier = Modifier.fillMaxWidth()) {
                        CellularSignalToolView(
                            state = cellularSignalState.copy(hasPermission = true),
                            hasHardware = hw.hasCellularInfo
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InstrumentSelectionSheet(
    selected: Set<Instrument>,
    onToggle: (Instrument) -> Unit,
    onToggleAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState()
    val allSelected = InstrumentSelection.isAllSelected(selected)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Text(
            text = stringResource(R.string.instruments_select_instruments),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleAll)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = allSelected, onCheckedChange = null)
                Text(
                    text = stringResource(
                        if (allSelected) {
                            R.string.instruments_all_instruments_deselect_all
                        } else {
                            R.string.instruments_all_instruments
                        }
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Instrument.entries.forEach { instrument ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggle(instrument) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = instrument in selected,
                        onCheckedChange = null
                    )
                    Text(text = stringResource(instrument.titleRes()))
                }
            }
        }
    }
}
