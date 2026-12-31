package io.github.gentuser.datum.ui.allsensors

import android.hardware.Sensor
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.gentuser.datum.R
import io.github.gentuser.datum.data.sensors.SensorReading
import io.github.gentuser.datum.ui.dashboard.DashboardViewModel
import io.github.gentuser.datum.ui.standardSensorTypeRes
import io.github.gentuser.datum.ui.tools.HudCard
import io.github.gentuser.datum.ui.tools.HudLabel

private val STANDARD_SENSOR_TYPES = listOf(
    Sensor.TYPE_ACCELEROMETER,
    Sensor.TYPE_MAGNETIC_FIELD,
    Sensor.TYPE_GYROSCOPE,
    Sensor.TYPE_LIGHT,
    Sensor.TYPE_PRESSURE,
    Sensor.TYPE_PROXIMITY,
    Sensor.TYPE_GRAVITY,
    Sensor.TYPE_LINEAR_ACCELERATION,
    Sensor.TYPE_ROTATION_VECTOR,
    Sensor.TYPE_RELATIVE_HUMIDITY,
    Sensor.TYPE_AMBIENT_TEMPERATURE,
    Sensor.TYPE_STEP_COUNTER,
    Sensor.TYPE_STEP_DETECTOR
)

// Tab 3: inventario hardware. `sensors` e' lo snapshot calcolato in
// SensorRepository.init (non un flusso): sensori dinamici aggiunti dopo
// non compaiono mai. `readings` e' aggiornato a 100 ms (gate), quindi
// collectAsState() qui ricompone la LazyColumn a ritmo di sensore.
// STANDARD_SENSOR_TYPES duplica Localization.standardSensorTypeRes():
// aggiungere un tipo standard va fatto in entrambi i posti.
@Composable
fun AllSensorsScreen(viewModel: DashboardViewModel, modifier: Modifier = Modifier) {
    val sensors = viewModel.sensorRepository.sensors
    val readings by viewModel.sensorRepository.readings.collectAsState()

    val detectedTypeSet = sensors.map { it.type }.toSet()
    val missingStandardSensors = STANDARD_SENSOR_TYPES.filter { it !in detectedTypeSet }

    LazyColumn(
        modifier = modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.detected_sensors_format, sensors.size),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
        }

        items(sensors, key = { it.sensorId }) { info ->
            val reading = readings[info.sensorId]
            HudCard(modifier = Modifier.fillMaxWidth()) {
                HudLabel(info.typeName)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = info.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = info.vendor,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (reading == null) {
                    Text(
                        text = stringResource(R.string.no_data_yet),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    SensorValues(reading)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(
                        R.string.sensors_power_details_format,
                        info.powerMa,
                        info.powerUa,
                        info.maxRange,
                        info.resolution,
                        info.minDelayUs
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(
                        R.string.sensors_flags_format,
                        info.isWakeUpSensor.toString(),
                        info.isDynamicSensor.toString(),
                        info.fifoMaxEvents,
                        info.fifoReservedEvents,
                        info.version
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (missingStandardSensors.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.unavailable_sensors_format, missingStandardSensors.size),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold
                )
            }

            items(missingStandardSensors, key = { it }) { sensorType ->
                val sensorNameRes = standardSensorTypeRes(sensorType)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = sensorNameRes?.let { stringResource(it) } ?: "TYPE_$sensorType",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = stringResource(R.string.sensor_not_present),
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

@Composable
private fun SensorValues(reading: SensorReading) {
    if (reading.values.isEmpty()) {
        Text(
            text = stringResource(R.string.ambient_temp_missing_fallback),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        return
    }
    reading.values.forEachIndexed { index, value ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (index == 0) {
                    stringResource(R.string.sensor_values_label)
                } else {
                    stringResource(R.string.sensor_index_format, index)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.format_4f, value),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
