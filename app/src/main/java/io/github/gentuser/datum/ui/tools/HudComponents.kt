package io.github.gentuser.datum.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.gentuser.datum.R
import io.github.gentuser.datum.data.sensors.DataLogExportStatus
import io.github.gentuser.datum.data.sensors.DataLogRecord
import io.github.gentuser.datum.data.sensors.DataLoggingState
import io.github.gentuser.datum.ui.CARDINAL_RES_16
import io.github.gentuser.datum.ui.exportErrorRes
import io.github.gentuser.datum.ui.theme.DatumTheme
import io.github.gentuser.datum.util.normalizeAzimuthDeg
import io.github.gentuser.datum.util.shortestAngleDelta
import java.util.Locale
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds

// -----------------------------------------------------------------------------
// Primitive HUD condivise: HudCard/HudLabel/HudValue, CompassDial,
// AltimeterDial, StatusDot, DataLoggingCard.
// Usate da DashboardScreen e da tutti i ToolView in Imu/Environmental/
// VirtualRadioComponents. Nessuno stato di dominio qui: i composable
// ricevono valori già calcolati (StateFlow) e delegano le azioni via callback.
// Previews: solo DataLoggingCard (Idle/Recording/Ready) — gli altri
// composable non hanno @Preview e non hanno testTag (audit accessibilità).
// -----------------------------------------------------------------------------
@Composable
fun HudCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            content()
        }
    }
}

@Composable
fun HudLabel(
    text: String,
    color: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = TextUnit.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    softWrap: Boolean = true,
    overflow: TextOverflow = TextOverflow.Clip,
    textAlign: TextAlign? = null
) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        fontSize = fontSize,
        letterSpacing = MaterialTheme.typography.labelSmall.letterSpacing,
        maxLines = maxLines,
        softWrap = softWrap,
        overflow = overflow,
        textAlign = textAlign
    )
}

@Composable
fun HudValue(value: String, unit: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            text = value,
            style = MaterialTheme.typography.displayLarge,
            color = color,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.size(8.dp))
        Text(
            text = unit,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun CompassDial(
    azimuthDeg: Float?,
    modifier: Modifier = Modifier
) {
    // Draw-phase unwrapped angle: the FloatArray is mutated inside the
    // Canvas draw scope, never during composition, so needle redraws do
    // not recompose the parent. rotate() accepts any angle, so advancing
    // by the shortest arc avoids the 359° → 0° jump. Inertia now comes
    // from the repository's circular EMA (alpha 0.12), not a spring.
    // NOTE (audit): `unwrapped` e' stato `remember` senza key: sopravvive
    // a cambi di sorgente e a azimuthDeg == null (ago fermo sull'ultimo
    // valore). La Box sotto forza `.size(280.dp)`, che prevale su ogni
    // dimensione passata dal chiamante (size(260.dp) in CompassToolView,
    // height(240.dp) in DashboardScreen): il dial e' sempre 280x280 dp.
    val unwrapped = remember { floatArrayOf(azimuthDeg?.let { normalizeAzimuthDeg(it) } ?: 0f) }
    val target = azimuthDeg?.let { normalizeAzimuthDeg(it) }

    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val accent = MaterialTheme.colorScheme.tertiary
    val labelColor = MaterialTheme.colorScheme.onSurface
    val textMeasurer = rememberTextMeasurer()
    val cardinalLabels = CARDINAL_RES_16.map { stringResource(it) }

    Box(
        modifier = modifier.size(280.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (target != null) {
                unwrapped[0] += shortestAngleDelta(unwrapped[0], target)
            }
            val azimuth = normalizeAzimuthDeg(unwrapped[0])
            val cx = size.width / 2f
            val cy = size.height / 2f
            val radius = size.minDimension / 2f - 12f
            val innerRadius = radius * 0.72f

            drawCircle(
                color = tickColor.copy(alpha = 0.35f),
                radius = radius,
                center = Offset(cx, cy),
                style = Stroke(width = 1.5.dp.toPx())
            )
            drawCircle(
                color = tickColor.copy(alpha = 0.25f),
                radius = innerRadius,
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx())
            )

            withTransform({
                rotate(-azimuth, pivot = Offset(cx, cy))
            }) {
                for (i in 0 until 72) {
                    val angle = Math.toRadians((i * 5.0 - 90.0)).toFloat()
                    val isCardinal = i % 6 == 0
                    val isMajor = i % 2 == 0
                    val outer = if (isCardinal) radius else if (isMajor) radius - 10.dp.toPx() else radius - 5.dp.toPx()
                    val inner = if (isCardinal) radius - 16.dp.toPx() else outer - 6.dp.toPx()
                    val color = if (isCardinal) primary else tickColor
                    drawLine(
                        color = color,
                        start = Offset(cx + cos(angle) * inner, cy + sin(angle) * inner),
                        end = Offset(cx + cos(angle) * outer, cy + sin(angle) * outer),
                        strokeWidth = if (isCardinal) 2.dp.toPx() else 1.dp.toPx(),
                        cap = StrokeCap.Butt
                    )
                }
                // Cardinal labels rotated with dial.
                cardinalLabels.forEachIndexed { index, label ->
                    val angle = Math.toRadians((index * 22.5 - 90.0))
                    val x = cx + cos(angle) * innerRadius * 0.88f
                    val y = cy + sin(angle) * innerRadius * 0.88f
                    val result = textMeasurer.measure(
                        text = label,
                        style = TextStyle(
                            color = labelColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    drawText(
                        textLayoutResult = result,
                        topLeft = Offset(
                            x.toFloat() - result.size.width / 2f,
                            y.toFloat() - result.size.height / 2f
                        )
                    )
                }
            }

            // Fixed aircraft / pointer symbol.
            val pointerPath = Path().apply {
                moveTo(cx, cy - radius * 0.45f)
                lineTo(cx - 10.dp.toPx(), cy + 8.dp.toPx())
                lineTo(cx, cy + 2.dp.toPx())
                lineTo(cx + 10.dp.toPx(), cy + 8.dp.toPx())
                close()
            }
            drawPath(pointerPath, color = secondary)
            drawCircle(color = accent, radius = 4.dp.toPx(), center = Offset(cx, cy))
        }

        CompassDegreeText(azimuthDeg = azimuthDeg, primary = primary, tickColor = tickColor)
    }
}

/**
 * Numeric compass readout in its own composable so digit updates never
 * recompose the dial. Deadband: holds the last shown degree until the
 * angle moves at least 0.3°, so the digits don't flicker at rest.
 */
@Composable
private fun CompassDegreeText(azimuthDeg: Float?, primary: Color, tickColor: Color) {
    // Deadband 0.3°: `displayed` parte da 0f, quindi un primo azimut di
    // 359°/1°/350° resta mostrato come 000° finche' non si muove di
    // >= 0.3° dal valore stale. Se azimuthDeg diventa null, si mostra
    // comunque l'ultimo valore (il ramo else mostra "no data" solo per
    // il Text, ma displayed non viene resettato).
    var displayed by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(azimuthDeg) {
        val target = azimuthDeg?.let { normalizeAzimuthDeg(it) } ?: return@LaunchedEffect
        if (kotlin.math.abs(shortestAngleDelta(displayed, target)) >= 0.3f) {
            displayed = target
        }
    }
    if (azimuthDeg != null) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = String.format(Locale.US, "%03d°", displayed.toInt()),
                style = MaterialTheme.typography.headlineMedium,
                color = primary
            )
        }
    } else {
        Text(
            text = stringResource(R.string.compass_no_data),
            style = MaterialTheme.typography.headlineMedium,
            color = tickColor
        )
    }
}

@Composable
fun AltimeterDial(
    label: String,
    valueM: Float?,
    unit: String = "m",
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary
) {
    HudCard(modifier = modifier.fillMaxWidth()) {
        HudLabel(label, color = color)
        Spacer(modifier = Modifier.height(4.dp))
        if (valueM == null) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = stringResource(R.string.value_placeholder_altitude),
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = unit,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            // "%.1f".format() senza Locale: il separatore decimale segue il
            // locale di sistema (inconsistente con stringResource(format_1f)
            // altrove). `unit` default "m" e' hardcoded: i chiamanti non lo
            // passano mai, quindi la localizzazione delle unita' e' bypassata.
            HudValue(
                value = "%.1f".format(valueM),
                unit = unit,
                color = color
            )
        }
    }
}

@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(10.dp)
            .padding(0.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(color = color, radius = size.minDimension / 2f)
        }
    }
}

@Composable
fun DataLoggingCard(
    state: DataLoggingState,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onExportCsv: () -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    // ATTENZIONE (audit, da verificare su dispositivo): la key
    // `state.recordCount` ricrea questo stato ad ogni record (2 Hz) mentre
    // il LaunchedEffect sottostante e' keyed solo su isRecording/startedAtMs
    // e non si rilancia: il tick puo' scrivere su uno stato orfano.
    var elapsedMs by remember(state.isRecording, state.startedAtMs, state.recordCount) {
        val initial = when {
            state.isRecording && state.startedAtMs != null ->
                (System.currentTimeMillis() - state.startedAtMs).coerceAtLeast(0L)
            state.logRecords.size >= 2 ->
                (state.logRecords.last().timestampMs - state.logRecords.first().timestampMs).coerceAtLeast(0L)
            else -> 0L
        }
        mutableLongStateOf(initial)
    }

    LaunchedEffect(state.isRecording, state.startedAtMs) {
        val startedAt = state.startedAtMs ?: return@LaunchedEffect
        if (!state.isRecording) return@LaunchedEffect
        while (true) {
            elapsedMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
            delay(500.milliseconds)
        }
    }

    val statusColor = when {
        state.isRecording -> MaterialTheme.colorScheme.error
        state.exportStatus is DataLogExportStatus.Exporting -> MaterialTheme.colorScheme.primary
        state.recordCount > 0 -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val statusLabel = stringResource(
        when {
            state.isRecording -> R.string.status_rec
            state.exportStatus is DataLogExportStatus.Exporting -> R.string.status_saving
            state.recordCount > 0 -> R.string.status_ready
            else -> R.string.status_idle
        }
    )

    HudCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            HudLabel(stringResource(R.string.data_logging_label))
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(color = statusColor)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = statusColor
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                HudLabel(stringResource(R.string.samples_label), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = state.recordCount.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                HudLabel(stringResource(R.string.elapsed_label), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = formatElapsedDuration(elapsedMs),
                    style = MaterialTheme.typography.titleLarge,
                    color = if (state.isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                HudLabel(stringResource(R.string.rate_label), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = stringResource(R.string.rate_value),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.data_logging_channels),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(12.dp))

        val exportEnabled = !state.isRecording &&
            state.recordCount > 0 &&
            state.exportStatus !is DataLogExportStatus.Exporting

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.isRecording) {
                Button(
                    onClick = onStopRecording,
                    modifier = Modifier.weight(1f).height(44.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.Stop,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.stop_label),
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                        fontSize = 12.sp, letterSpacing = 0.sp
                    )
                }
            } else {
                Button(
                    onClick = onStartRecording,
                    modifier = Modifier.weight(1f).height(44.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.FiberManualRecord,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.record_label),
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                        fontSize = 12.sp, letterSpacing = 0.sp
                    )
                }
            }

            OutlinedButton(
                onClick = onExportCsv,
                enabled = exportEnabled,
                modifier = Modifier.weight(1f).height(44.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.primary
                ),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (exportEnabled) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.outline
                    }
                )
            ) {
                Icon(
                    imageVector = Icons.Filled.FileDownload,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    stringResource(R.string.export_label),
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    fontSize = 12.sp, letterSpacing = 0.sp
                )
            }

            if (!state.isRecording && state.recordCount > 0) {
                IconButton(onClick = onClearLogs) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = stringResource(R.string.clear_logs_content_description),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        when (val exportStatus = state.exportStatus) {
            DataLogExportStatus.Idle -> Unit
            DataLogExportStatus.Exporting -> {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.export_writing_csv),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            is DataLogExportStatus.Success -> {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.export_success_format, exportStatus.recordCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
            is DataLogExportStatus.Error -> {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = exportErrorRes(exportStatus.message)?.let { stringResource(it) }
                        ?: exportStatus.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun formatElapsedDuration(elapsedMs: Long): String {
    val totalSeconds = (elapsedMs / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return stringResource(R.string.format_mm_ss, minutes, seconds)
}

@Preview(name = "Data Logging - Idle")
@Composable
private fun DataLoggingCardIdlePreview() {
    DatumTheme {
        DataLoggingCard(
            state = DataLoggingState(),
            onStartRecording = {},
            onStopRecording = {},
            onExportCsv = {},
            onClearLogs = {}
        )
    }
}

@Preview(name = "Data Logging - Recording")
@Composable
private fun DataLoggingCardRecordingPreview() {
    DatumTheme {
        DataLoggingCard(
            state = DataLoggingState(
                isRecording = true,
                recordCount = 24,
                startedAtMs = System.currentTimeMillis() - 12_000L
            ),
            onStartRecording = {},
            onStopRecording = {},
            onExportCsv = {},
            onClearLogs = {}
        )
    }
}

@Preview(name = "Data Logging - Ready to Export")
@Composable
private fun DataLoggingCardReadyPreview() {
    DatumTheme {
        DataLoggingCard(
            state = DataLoggingState(
                isRecording = false,
                recordCount = 42,
                logRecords = listOf(
                    DataLogRecord(timestampMs = 1000L),
                    DataLogRecord(timestampMs = 22_000L)
                ),
                exportStatus = DataLogExportStatus.Success(42)
            ),
            onStartRecording = {},
            onStopRecording = {},
            onExportCsv = {},
            onClearLogs = {}
        )
    }
}
