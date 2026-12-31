package io.github.gentuser.datum.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CompassCalibration
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.gentuser.datum.R
import io.github.gentuser.datum.data.sensors.CompassState
import io.github.gentuser.datum.data.sensors.EmfState
import io.github.gentuser.datum.data.sensors.MagnetometerAccuracy
import io.github.gentuser.datum.data.sensors.SeismographState
import io.github.gentuser.datum.data.sensors.SeismographStatus
import io.github.gentuser.datum.data.sensors.SolarAlignerPreset
import io.github.gentuser.datum.data.sensors.SolarAlignerState
import io.github.gentuser.datum.data.sensors.SpiritLevelState
import io.github.gentuser.datum.data.sensors.StepCounterState
import io.github.gentuser.datum.ui.cardinalResFromAzimuth
import io.github.gentuser.datum.ui.labelRes
import io.github.gentuser.datum.util.normalizeAzimuthDeg
import io.github.gentuser.datum.util.shortestAngleDelta
import kotlin.math.abs
import kotlin.math.hypot

// -----------------------------------------------------------------------------
// Strumenti IMU / orientamento (Tool 1-7), renderizzati da InstrumentsScreen.
// -----------------------------------------------------------------------------
// Tutti i composable qui sotto sono STATELESS: ricevono uno stato derivato
// (es. CompassState, SeismographState) prodotto da SensorRepository via
// StateFlow + callback `onX` che delegano al repository. Nessuna logica
// sensore vive in UI: i filtri EMA/RateGate sono in SensorRepository, tranne
// due eccezioni documentate in-place (CompassDial e ArtificialHorizon).
// Se `hasHardware == false` ogni tool mostra HardwareUnavailableCard.
// I Canvas usano dimensioni fisse (200-260 dp): su schermi stretti o in
// landscape possono sforare (vedi audit, refactor "token di dimensione").
// Le etichette sono localizzate via R.string; i valori numerici usano
// stringResource con formati %1$.xf (localizzati da Android).
// -----------------------------------------------------------------------------
@Composable
fun HardwareUnavailableCard(
    toolName: String,
    sensorName: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        ),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.error)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = stringResource(R.string.hardware_unavailable_format, toolName),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = stringResource(R.string.hardware_unavailable_reason_format, sensorName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Tool 1: Compass & Azimuth
// -----------------------------------------------------------------------------
@Composable
fun CompassToolView(
    compassState: CompassState?,
    accuracy: MagnetometerAccuracy,
    hasHardware: Boolean,
    modifier: Modifier = Modifier
) {
    if (!hasHardware) {
        HardwareUnavailableCard(
            toolName = stringResource(R.string.tool_compass_azimuth),
            sensorName = "TYPE_ROTATION_VECTOR / TYPE_MAGNETIC_FIELD",
            modifier = modifier
        )
        return
    }

    var showCalibrationDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            HudLabel(stringResource(R.string.compass_azimuth_label))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val accColor = when (accuracy) {
                    MagnetometerAccuracy.HIGH -> MaterialTheme.colorScheme.tertiary
                    MagnetometerAccuracy.MEDIUM -> Color(0xFFFFC107)
                    MagnetometerAccuracy.LOW -> Color(0xFFFF9800)
                    MagnetometerAccuracy.UNRELIABLE -> MaterialTheme.colorScheme.error
                }
                StatusDot(color = accColor)
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.compass_accuracy_format, stringResource(accuracy.labelRes())),
                    style = MaterialTheme.typography.labelSmall,
                    color = accColor,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (accuracy == MagnetometerAccuracy.LOW || accuracy == MagnetometerAccuracy.UNRELIABLE) {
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
                    Icon(
                        imageVector = Icons.Filled.CompassCalibration,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.compass_low_accuracy_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        // ATTENZIONE: CompassDial applica un secondo `.size(280.dp)` sulla
        // Box, che prevale su questo size(260.dp) — il dial e' sempre 280 dp
        // (stesso problema per il height(240.dp) in DashboardScreen).
        CompassDial(
            azimuthDeg = compassState?.azimuthDeg,
            modifier = Modifier.size(260.dp)
        )

        if (compassState != null) {
            val azimuth = normalizeAzimuthDeg(compassState.azimuthDeg)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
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
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedButton(
            onClick = { showCalibrationDialog = true },
            modifier = Modifier.fillMaxWidth().height(44.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Icon(Icons.Filled.CompassCalibration, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                stringResource(R.string.compass_calibration_prompt_title),
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                fontSize = 12.sp, letterSpacing = 0.sp
            )
        }
    }

    if (showCalibrationDialog) {
        AlertDialog(
            onDismissRequest = { showCalibrationDialog = false },
            title = { Text(stringResource(R.string.compass_calibration_title)) },
            text = {
                Text(stringResource(R.string.compass_calibration_instructions))
            },
            confirmButton = {
                TextButton(
                    onClick = { showCalibrationDialog = false },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(stringResource(R.string.common_ok), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, letterSpacing = 0.sp)
                }
            }
        )
    }
}

// -----------------------------------------------------------------------------
// Tool 2: Spirit Level / Inclinometer (2D & 3D)
// -----------------------------------------------------------------------------
@Composable
fun SpiritLevelToolView(
    state: SpiritLevelState,
    hasHardware: Boolean,
    onTare: () -> Unit,
    onResetTare: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!hasHardware) {
        HardwareUnavailableCard(
            toolName = stringResource(R.string.tool_spirit_level),
            sensorName = "TYPE_GRAVITY / TYPE_ACCELEROMETER",
            modifier = modifier
        )
        return
    }

    val relPitch = state.relativePitchDeg
    val relRoll = state.relativeRollDeg
    val isLevel = abs(relPitch) <= 0.5f && abs(relRoll) <= 0.5f

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            HudLabel(stringResource(R.string.spirit_level_inclinometer_label))
            if (isLevel) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.spirit_level_zero_display),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 2D Bullseye Level Canvas
        Box(
            modifier = Modifier.size(220.dp),
            contentAlignment = Alignment.Center
        ) {
            val ringColor = MaterialTheme.colorScheme.onSurfaceVariant
            val levelColor = MaterialTheme.colorScheme.tertiary
            val accentColor = if (isLevel) levelColor else MaterialTheme.colorScheme.primary

            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val maxRadius = size.minDimension / 2f - 10.dp.toPx()

                // Target rings
                drawCircle(color = ringColor.copy(alpha = 0.2f), radius = maxRadius, style = Stroke(1.5.dp.toPx()))
                drawCircle(color = ringColor.copy(alpha = 0.3f), radius = maxRadius * 0.66f, style = Stroke(1.dp.toPx()))
                drawCircle(color = ringColor.copy(alpha = 0.4f), radius = maxRadius * 0.33f, style = Stroke(1.dp.toPx()))
                drawCircle(color = accentColor.copy(alpha = 0.5f), radius = 12.dp.toPx(), style = Stroke(1.5.dp.toPx()))

                // Crosshairs
                drawLine(ringColor.copy(alpha = 0.3f), Offset(cx - maxRadius, cy), Offset(cx + maxRadius, cy), 1.dp.toPx())
                drawLine(ringColor.copy(alpha = 0.3f), Offset(cx, cy - maxRadius), Offset(cx, cy + maxRadius), 1.dp.toPx())

                // Bubble offset based on roll (x) and pitch (y)
                val scale = maxRadius / 30f // 30 degrees max displacement
                val bubbleX = (cx + (relRoll * scale)).coerceIn(cx - maxRadius, cx + maxRadius)
                val bubbleY = (cy + (relPitch * scale)).coerceIn(cy - maxRadius, cy + maxRadius)

                drawCircle(color = accentColor, radius = 10.dp.toPx(), center = Offset(bubbleX, bubbleY))
                drawCircle(color = Color.White.copy(alpha = 0.6f), radius = 3.dp.toPx(), center = Offset(bubbleX - 3.dp.toPx(), bubbleY - 3.dp.toPx()))
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                HudLabel(stringResource(R.string.pitch_label))
                Text(
                    text = stringResource(R.string.signed_degree_format, relPitch),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (abs(relPitch) <= 0.5f) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                HudLabel(stringResource(R.string.roll_label))
                Text(
                    text = stringResource(R.string.signed_degree_format, relRoll),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (abs(relRoll) <= 0.5f) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onTare,
                modifier = Modifier.weight(1f).height(44.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    stringResource(R.string.spirit_zero_tare),
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    fontSize = 12.sp, letterSpacing = 0.sp
                )
            }
            OutlinedButton(
                onClick = onResetTare,
                modifier = Modifier.weight(1f).height(44.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    stringResource(R.string.spirit_reset_tare),
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    fontSize = 12.sp, letterSpacing = 0.sp
                )
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Tool 3: Artificial Horizon
// -----------------------------------------------------------------------------
@Composable
fun ArtificialHorizonToolView(
    compassState: CompassState?,
    hasHardware: Boolean,
    modifier: Modifier = Modifier
) {
    if (!hasHardware) {
        HardwareUnavailableCard(
            toolName = stringResource(R.string.tool_artificial_horizon),
            sensorName = "TYPE_GYROSCOPE / TYPE_ROTATION_VECTOR",
            modifier = modifier
        )
        return
    }

    // UI-layer inertia: the repository already EMA-filters pitch/roll, but
    // at the raw sensor rate. Re-smooth here on the display frame clock
    // (steady 30-60 Hz) with a shortest-arc EMA (alpha 0.15) so the horizon
    // glides instead of chasing residual noise. [smoothedPitch] /
    // [smoothedRoll] are only read inside the Canvas draw lambda (plus the
    // two readout Texts), so sensor updates redraw the horizon without
    // recomposing this Column or the rest of the screen.
    // CORREZIONE audit: la frase sopra e' inexacta — smoothedPitch/Roll sono
    // mutableFloatStateOf letti dai Text della Column, quindi ogni frame
    // con delta != 0 ricompone questo sottoalbero (non solo redraw Canvas).
    // Il loop resta attivo a 60 fps anche con compassState == null
    // (return@withFrameNanos, ma while(true) continua).
    val latestCompassState by rememberUpdatedState(compassState)
    var smoothedPitch by remember { mutableFloatStateOf(0f) }
    var smoothedRoll by remember { mutableFloatStateOf(0f) }
    var horizonInitialized by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos {
                val raw = latestCompassState ?: return@withFrameNanos
                if (!horizonInitialized) {
                    smoothedPitch = raw.pitchDeg
                    smoothedRoll = raw.rollDeg
                    horizonInitialized = true
                } else {
                    smoothedPitch += shortestAngleDelta(smoothedPitch, raw.pitchDeg) * 0.15f
                    smoothedRoll += shortestAngleDelta(smoothedRoll, raw.rollDeg) * 0.15f
                }
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HudLabel(stringResource(R.string.artificial_horizon_label))
        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .size(240.dp)
                .border(2.dp, MaterialTheme.colorScheme.outline, CircleShape)
                .background(Color.Black, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            val skyColor = Color(0xFF1E88E5)
            val groundColor = Color(0xFF795548)
            val horizonLineWidth = 2.dp

            Canvas(modifier = Modifier.fillMaxSize()) {
                // Read smoothed state inside the draw lambda: updates the
                // horizon (pitch ladder, horizon line, roll arc) via redraw
                // only, not full recomposition.
                val pitch = smoothedPitch
                val roll = smoothedRoll
                val cx = size.width / 2f
                val cy = size.height / 2f
                val radius = size.minDimension / 2f

                // Clip drawing inside circle
                val path = Path().apply {
                    addOval(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
                }

                withTransform({
                    clipPath(path)
                    rotate(-roll, pivot = Offset(cx, cy))
                }) {
                    val pixelsPerDegree = radius / 40f
                    val pitchYOffset = pitch * pixelsPerDegree

                    // Sky (Top)
                    drawRect(
                        color = skyColor,
                        topLeft = Offset(cx - radius * 2, cy - radius * 3 + pitchYOffset),
                        size = Size(radius * 4, radius * 3)
                    )
                    // Ground (Bottom)
                    drawRect(
                        color = groundColor,
                        topLeft = Offset(cx - radius * 2, cy + pitchYOffset),
                        size = Size(radius * 4, radius * 3)
                    )
                    // Horizon line
                    drawLine(
                        color = Color.White,
                        start = Offset(cx - radius * 1.5f, cy + pitchYOffset),
                        end = Offset(cx + radius * 1.5f, cy + pitchYOffset),
                        strokeWidth = horizonLineWidth.toPx()
                    )

                    // Pitch ladder lines
                    val stepDeg = 10
                    for (p in -30..30 step stepDeg) {
                        if (p == 0) continue
                        val y = cy + (pitch - p) * pixelsPerDegree
                        if (y in (cy - radius)..(cy + radius)) {
                            val lineW = if (abs(p) % 20 == 0) 50.dp.toPx() else 30.dp.toPx()
                            drawLine(
                                color = Color.White.copy(alpha = 0.8f),
                                start = Offset(cx - lineW / 2, y),
                                end = Offset(cx + lineW / 2, y),
                                strokeWidth = 1.5.dp.toPx()
                            )
                        }
                    }
                }

                // Fixed Aircraft Reticle
                val reticleColor = Color(0xFFFFC107)
                drawLine(reticleColor, Offset(cx - 40.dp.toPx(), cy), Offset(cx - 15.dp.toPx(), cy), 3.dp.toPx())
                drawLine(reticleColor, Offset(cx - 15.dp.toPx(), cy), Offset(cx - 15.dp.toPx(), cy + 10.dp.toPx()), 3.dp.toPx())
                drawLine(reticleColor, Offset(cx + 15.dp.toPx(), cy), Offset(cx + 40.dp.toPx(), cy), 3.dp.toPx())
                drawLine(reticleColor, Offset(cx + 15.dp.toPx(), cy), Offset(cx + 15.dp.toPx(), cy + 10.dp.toPx()), 3.dp.toPx())
                drawCircle(reticleColor, radius = 4.dp.toPx(), center = Offset(cx, cy))
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.pitch_label),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.signed_degree_format, smoothedPitch),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.roll_label),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.signed_degree_format, smoothedRoll),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Tool 4: Seismograph / Vibrometer & G-Meter
// -----------------------------------------------------------------------------

/**
 * Compact pill selector for the seismograph scale / alarm chips.
 *
 * FilterChip in Material3 1.4.0 exposes no contentPadding (fixed 32dp height
 * and internal horizontal padding), so a Surface pill is used to guarantee
 * the 10dp / 6dp padding and single-line, 12sp label required to fit all
 * four chips on one row.
 */
@Composable
private fun SeismographPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(50),
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        border = if (selected) {
            null
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                letterSpacing = 0.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

// Stato: SensorRepository.startSeismographCountdown() guida
// IDLE -> COUNTDOWN -> CALIBRATING -> RECORDING (pause -> PAUSED).
// Il grafico disegna x/y/z (rosso/verde/blu) e magnitude (giallo) da
// state.samples (cap 150 in SensorRepository.SEISMOGRAPH_CAPACITY),
// clampati a ±scaleMps2. scale/alert usano chip 44dp con maxLines=1:
// le label lunghe in DE/FR vengono troncate, non andate a capo.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SeismographToolView(
    state: SeismographState,
    hasHardware: Boolean,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onSetScale: (Float) -> Unit,
    onSetAlertThreshold: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!hasHardware) {
        HardwareUnavailableCard(
            toolName = stringResource(R.string.tool_seismograph_vibrometer),
            sensorName = "TYPE_LINEAR_ACCELERATION / TYPE_ACCELEROMETER",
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
            HudLabel(stringResource(R.string.seismograph_g_meter_label))
            StatusDot(
                color = when (state.status) {
                    SeismographStatus.RECORDING -> MaterialTheme.colorScheme.tertiary
                    SeismographStatus.COUNTDOWN, SeismographStatus.CALIBRATING -> Color(0xFFFF9800)
                    SeismographStatus.PAUSED -> Color(0xFFFFC107)
                    SeismographStatus.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (state.hasExceededAlert) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.peak_alert_format, state.alertThresholdMps2),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        if (state.status == SeismographStatus.COUNTDOWN) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.place_phone_flat),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = stringResource(R.string.starting_in_format, state.countdownSeconds),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        } else if (state.status == SeismographStatus.CALIBRATING) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
            ) {
                Text(
                    text = stringResource(R.string.calibrating_baseline),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(10.dp),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }

        // Live Waveform Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .background(Color.Black, RoundedCornerShape(8.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val midY = h / 2f
                val scale = (h / 2f) / state.scaleMps2

                // Grid lines
                drawLine(Color.DarkGray, Offset(0f, midY), Offset(w, midY), 1.dp.toPx())
                drawLine(Color.Gray.copy(alpha = 0.3f), Offset(0f, midY - scale * (state.scaleMps2 / 2)), Offset(w, midY - scale * (state.scaleMps2 / 2)), 1.dp.toPx())
                drawLine(Color.Gray.copy(alpha = 0.3f), Offset(0f, midY + scale * (state.scaleMps2 / 2)), Offset(w, midY + scale * (state.scaleMps2 / 2)), 1.dp.toPx())

                val samples = state.samples
                if (samples.size > 1) {
                    val dx = w / (samples.size - 1)
                    val pathX = Path()
                    val pathY = Path()
                    val pathZ = Path()
                    val pathMag = Path()

                    samples.forEachIndexed { i, s ->
                        val xPos = i * dx
                        val yX = midY - (s.x * scale).coerceIn(-midY, midY)
                        val yY = midY - (s.y * scale).coerceIn(-midY, midY)
                        val yZ = midY - (s.z * scale).coerceIn(-midY, midY)
                        val yMag = midY - (s.magnitude * scale).coerceIn(-midY, midY)

                        if (i == 0) {
                            pathX.moveTo(xPos, yX)
                            pathY.moveTo(xPos, yY)
                            pathZ.moveTo(xPos, yZ)
                            pathMag.moveTo(xPos, yMag)
                        } else {
                            pathX.lineTo(xPos, yX)
                            pathY.lineTo(xPos, yY)
                            pathZ.lineTo(xPos, yZ)
                            pathMag.lineTo(xPos, yMag)
                        }
                    }

                    drawPath(pathX, Color.Red, style = Stroke(1.5.dp.toPx()))
                    drawPath(pathY, Color.Green, style = Stroke(1.5.dp.toPx()))
                    drawPath(pathZ, Color.Blue, style = Stroke(1.5.dp.toPx()))
                    drawPath(pathMag, Color.Yellow, style = Stroke(2.dp.toPx()))
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Equal-weight columns: the m/s^2 value stays on its own first line
        // and the G-force on a second line, so MAG ATTUALE / MAG PICCO
        // never collide or break mid-unit.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                HudLabel(stringResource(R.string.current_mag_label))
                Text(
                    text = stringResource(R.string.mag_mps2_format, state.currentMagnitude),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.mag_g_format, state.currentGForce),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.End
            ) {
                HudLabel(stringResource(R.string.peak_mag_label))
                Text(
                    text = stringResource(R.string.mag_mps2_format, state.peakMagnitude),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.mag_g_format, state.peakGForce),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Scale & Alert Selectors: the label sits on its own line above
        // its chip group, and a plain Row (equal-weight pills) keeps all
        // four chips on a single row. The scale format uses %1$.1f (not
        // toInt() with %1$d), so 0.5f renders as ±0.5m/s², not ±0m/s².
        Text(
            text = stringResource(R.string.scale_label),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            softWrap = false
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(0.5f, 2.0f, 5.0f, 20.0f).forEach { sc ->
                SeismographPillChip(
                    label = stringResource(R.string.scale_slider_value_format, sc),
                    selected = state.scaleMps2 == sc,
                    onClick = { onSetScale(sc) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.alert_label),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            softWrap = false
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(0.5f, 1.0f, 2.0f, 5.0f).forEach { th ->
                SeismographPillChip(
                    label = stringResource(R.string.alert_slider_value_format, th),
                    selected = state.alertThresholdMps2 == th,
                    onClick = { onSetAlertThreshold(th) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Control Buttons: equal weight + height so both stay on one row.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.status == SeismographStatus.RECORDING) {
                Button(
                    onClick = onPause,
                    modifier = Modifier.weight(1f).height(44.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        stringResource(R.string.seismograph_stop),
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                        fontSize = 12.sp, letterSpacing = 0.sp
                    )
                }
            } else {
                Button(
                    onClick = onStart,
                    modifier = Modifier.weight(1f).height(44.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        stringResource(R.string.start_3s_count),
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                        fontSize = 12.sp, letterSpacing = 0.sp
                    )
                }
            }
            OutlinedButton(
                onClick = onReset,
                modifier = Modifier.weight(1f).height(44.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    stringResource(R.string.common_reset),
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    fontSize = 12.sp, letterSpacing = 0.sp
                )
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Tool 5: Metal / EMF Detector
// -----------------------------------------------------------------------------
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MetalEmfToolView(
    state: EmfState,
    hasHardware: Boolean,
    onTare: () -> Unit,
    onResetTare: () -> Unit,
    onSetAlertThreshold: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!hasHardware) {
        HardwareUnavailableCard(
            toolName = stringResource(R.string.tool_metal_emf_detector),
            sensorName = "TYPE_MAGNETIC_FIELD",
            modifier = modifier
        )
        return
    }

    val relFlux = state.relativeFluxUt

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            HudLabel(stringResource(R.string.metal_emf_detector_label))
            StatusDot(
                color = if (state.hasExceededAlert) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.tertiary
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (state.hasExceededAlert) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.magnetic_anomaly_detected_format, state.alertThresholdUt),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        // Arc Gauge Canvas
        Box(
            modifier = Modifier.size(200.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val radius = size.minDimension / 2f - 10.dp.toPx()

                // Background arc
                drawArc(
                    color = Color.DarkGray,
                    startAngle = 135f,
                    sweepAngle = 270f,
                    useCenter = false,
                    style = Stroke(12.dp.toPx(), cap = StrokeCap.Round)
                )

                // Colored value arc (0 to 200 uT max)
                val fraction = (relFlux / 200f).coerceIn(0f, 1f)
                val arcColor = when {
                    relFlux >= state.alertThresholdUt -> Color.Red
                    relFlux >= 60f -> Color(0xFFFFC107)
                    else -> Color.Green
                }

                drawArc(
                    color = arcColor,
                    startAngle = 135f,
                    sweepAngle = 270f * fraction,
                    useCenter = false,
                    style = Stroke(12.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = stringResource(R.string.format_1f, relFlux),
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (state.hasExceededAlert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.unit_ut),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = stringResource(R.string.total_flux_format, state.fluxUt), style = MaterialTheme.typography.bodySmall)
            Text(text = stringResource(R.string.peak_flux_format, state.peakUt), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(8.dp))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(stringResource(R.string.alert_threshold_label), style = MaterialTheme.typography.bodySmall)
            listOf(60f, 100f, 150f, 200f).forEach { th ->
                FilterChip(
                    selected = state.alertThresholdUt == th,
                    onClick = { onSetAlertThreshold(th) },
                    label = {
                        Text(
                            stringResource(R.string.alert_threshold_slider_format, th.toInt()),
                            fontSize = 11.sp, letterSpacing = 0.sp,
                            maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onTare,
                modifier = Modifier.weight(1f).height(44.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    stringResource(R.string.tare_ambient),
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    fontSize = 12.sp, letterSpacing = 0.sp
                )
            }
            OutlinedButton(
                onClick = onResetTare,
                modifier = Modifier.weight(1f).height(44.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    stringResource(R.string.reset_baseline),
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    fontSize = 12.sp, letterSpacing = 0.sp
                )
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Tool 6: Solar / Antenna Aligner
// -----------------------------------------------------------------------------
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SolarAlignerToolView(
    state: SolarAlignerState,
    hasHardware: Boolean,
    onSetTarget: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!hasHardware) {
        HardwareUnavailableCard(
            toolName = stringResource(R.string.tool_solar_antenna_aligner),
            sensorName = "TYPE_ROTATION_VECTOR / TYPE_GRAVITY",
            modifier = modifier
        )
        return
    }

    var showCustomDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Title takes the full width on its own line so the long
        // "ALLINEATORE SOLARE / ANTENNA" label never squeezes a sibling
        // badge into a narrow, wrapping column.
        HudLabel(
            stringResource(R.string.solar_antenna_aligner_label),
            modifier = Modifier.fillMaxWidth(),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )

        // Aligned badge on its own centered pill row below the title
        // (not beside it in the title Row), so it never wraps on any
        // language or screen width. The parent Column is centered, so
        // the pill centers itself.
        if (state.isAligned) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.aligned),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Preset Selector: FlowRow wraps onto a second line instead of
        // squeezing chips (e.g. "Parabolica") into vertical stacks.
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val presets = listOf(
                SolarAlignerPreset(stringResource(R.string.solar_south), 180f, 35f),
                SolarAlignerPreset(stringResource(R.string.solar_north), 0f, 35f),
                SolarAlignerPreset(stringResource(R.string.satellite_dish), 135f, 40f)
            )
            presets.forEach { preset ->
                val selected = state.targetAzimuthDeg == preset.targetAzimuthDeg && state.targetTiltDeg == preset.targetTiltDeg
                FilterChip(
                    selected = selected,
                    onClick = { onSetTarget(preset.targetAzimuthDeg, preset.targetTiltDeg) },
                    label = {
                    Text(
                        preset.name, fontSize = 11.sp, letterSpacing = 0.sp,
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                    )
                }
                )
            }
            FilterChip(
                selected = false,
                onClick = { showCustomDialog = true },
                label = {
                    Text(
                        stringResource(R.string.custom_preset), fontSize = 11.sp, letterSpacing = 0.sp,
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                    )
                }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Target Crosshair View
        Box(
            modifier = Modifier.size(220.dp),
            contentAlignment = Alignment.Center
        ) {
            val strokeColor = MaterialTheme.colorScheme.onSurfaceVariant
            val lockColor = MaterialTheme.colorScheme.tertiary
            val accentColor = if (state.isAligned) lockColor else MaterialTheme.colorScheme.primary

            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val radius = size.minDimension / 2f - 10.dp.toPx()

                // Target rings
                drawCircle(strokeColor.copy(alpha = 0.3f), radius = radius, style = Stroke(1.5.dp.toPx()))
                drawCircle(accentColor.copy(alpha = 0.4f), radius = 25.dp.toPx(), style = Stroke(2.dp.toPx()))

                // Center crosshair
                drawLine(strokeColor.copy(alpha = 0.4f), Offset(cx - radius, cy), Offset(cx + radius, cy), 1.dp.toPx())
                drawLine(strokeColor.copy(alpha = 0.4f), Offset(cx, cy - radius), Offset(cx, cy + radius), 1.dp.toPx())

                // Reticle offset based on Azimuth delta (x) and Tilt delta (y).
                // Both deltas are signed (target - current): tilting
                // backward (negative tilt vs a positive target) pushes the
                // reticle away from the center instead of showing centered.
                // Clamp radially so the reticle stays inside the outer circle
                // (independent per-axis clamps would let it sit in the
                // corners, outside the circle).
                val scale = radius / 40f
                val rawX = cx + (state.azimuthDeltaDeg * scale)
                val rawY = cy + (state.tiltDeltaDeg * scale)
                val maxDist = (radius - 10.dp.toPx()).coerceAtLeast(0f)
                val dx = rawX - cx
                val dy = rawY - cy
                val dist = hypot(dx, dy)
                val (reticleX, reticleY) = if (dist > maxDist && dist > 0f) {
                    val factor = maxDist / dist
                    cx + dx * factor to cy + dy * factor
                } else {
                    rawX to rawY
                }

                drawCircle(accentColor, radius = 10.dp.toPx(), center = Offset(reticleX, reticleY))
                drawLine(accentColor, Offset(reticleX - 15.dp.toPx(), reticleY), Offset(reticleX + 15.dp.toPx(), reticleY), 2.dp.toPx())
                drawLine(accentColor, Offset(reticleX, reticleY - 15.dp.toPx()), Offset(reticleX, reticleY + 15.dp.toPx()), 2.dp.toPx())
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.aligner_azimuth_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.aligner_current_format, state.currentAzimuthDeg),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(
                        R.string.aligner_target_delta_format,
                        state.targetAzimuthDeg, state.azimuthDeltaDeg
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp, letterSpacing = 0.sp,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.aligner_tilt_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.aligner_current_format, state.currentTiltDeg),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(
                        R.string.aligner_target_delta_format,
                        state.targetTiltDeg, state.tiltDeltaDeg
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp, letterSpacing = 0.sp,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Compact "how to use" footer: the aligner assumes the phone
        // rests flat on the panel (screen up, top edge up), which is
        // what makes the panel-facing azimuth / tilt geometry above hold.
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp).padding(top = 1.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.aligner_how_to_use),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    letterSpacing = 0.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    // Dialog custom target: `remember` dentro l'if ricrea lo stato ad ogni
    // apertura (se state cambia con dialog aperto, input non si aggiorna).
    // `toFloatOrNull()` accetta solo il punto decimale e `setSolarTarget()`
    // non normalizza/coerciona: valori fuori 0..360 / -90..90 passano
    // silenziosamente (audit R5). Nessun keyboardType numerico.
    if (showCustomDialog) {
        var azInput by remember { mutableStateOf(state.targetAzimuthDeg.toString()) }
        var tiltInput by remember { mutableStateOf(state.targetTiltDeg.toString()) }

        AlertDialog(
            onDismissRequest = { showCustomDialog = false },
            title = { Text(stringResource(R.string.set_target_alignment_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = azInput,
                        onValueChange = { azInput = it },
                        label = { Text(stringResource(R.string.target_azimuth_label)) }
                    )
                    OutlinedTextField(
                        value = tiltInput,
                        onValueChange = { tiltInput = it },
                        label = { Text(stringResource(R.string.target_tilt_label)) }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val az = azInput.toFloatOrNull() ?: state.targetAzimuthDeg
                        val tilt = tiltInput.toFloatOrNull() ?: state.targetTiltDeg
                        onSetTarget(az, tilt)
                        showCustomDialog = false
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(stringResource(R.string.common_set), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, letterSpacing = 0.sp)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCustomDialog = false },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(stringResource(R.string.common_cancel), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, letterSpacing = 0.sp)
                }
            }
        )
    }
}

// -----------------------------------------------------------------------------
// Tool 7: Step Counter
// -----------------------------------------------------------------------------
@Composable
fun StepCounterToolView(
    state: StepCounterState,
    hasHardware: Boolean,
    onRequestPermission: () -> Unit,
    onReset: () -> Unit,
    onSetStrideLength: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!hasHardware) {
        HardwareUnavailableCard(
            toolName = stringResource(R.string.tool_step_counter),
            sensorName = "TYPE_STEP_COUNTER / TYPE_STEP_DETECTOR / ACCELEROMETER",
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
            HudLabel(stringResource(R.string.step_counter_pedometer_label))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.DirectionsWalk,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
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
                            text = stringResource(R.string.activity_recognition_permission_required_title),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.step_counter_grant_hint),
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

        Text(
            text = "${state.sessionSteps}",
            style = MaterialTheme.typography.displayLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = stringResource(R.string.steps_this_session),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                HudLabel(stringResource(R.string.est_distance_label))
                Text(
                    text = stringResource(R.string.format_2f_km, state.estimatedDistanceMeters / 1000f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                HudLabel(stringResource(R.string.stride_length_label))
                Text(
                    text = stringResource(R.string.format_2f_m, state.strideLengthMeters),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.adjust_stride_format, state.strideLengthMeters),
                style = MaterialTheme.typography.bodySmall
            )
            // Slider 0.4..1.2 m, ma SensorRepository.setStrideLength()
            // coerciona a 0.3..1.5: i due range non coincidono (audit).
            Slider(
                value = state.strideLengthMeters,
                onValueChange = { onSetStrideLength(it) },
                valueRange = 0.4f..1.2f,
                steps = 16
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedButton(
            onClick = onReset,
            modifier = Modifier.fillMaxWidth().height(44.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Icon(Icons.Filled.Refresh, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                stringResource(R.string.reset_session_counter),
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                fontSize = 12.sp, letterSpacing = 0.sp
            )
        }
    }
}
