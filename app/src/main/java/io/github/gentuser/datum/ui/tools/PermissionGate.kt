package io.github.gentuser.datum.ui.tools

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import io.github.gentuser.datum.R

// Gate unico per le 4 permission pericolose (ACCESS_FINE_LOCATION,
// RECORD_AUDIO, ACTIVITY_RECOGNITION, READ_PHONE_STATE). ATTENZIONE
// (audit): lo stato e' rememberSaveable inizializzato una sola volta: se
// l'utente concede da Settings dopo un diniego permanente, al ritorno
// `granted` resta false finche' non si ricrea la composition. Non esiste
// un callback onGranted: concedere LOCATION non richiama
// gpsRepository.start() (bug R1). I call site in InstrumentsScreen lo
// chiamano dentro branch `if (selected)`: rememberLauncher... andrebbe
// dichiarato incondizionatamente in cima allo schermo.
/**
 * State for a single dangerous permission. The system prompt is launched
 * only when [request] is invoked from a visible denial card, never at
 * startup or when the owning tool is not on screen.
 */
data class PermissionState(
    val granted: Boolean,
    val permanentlyDenied: Boolean,
    val request: () -> Unit
)

@Composable
fun rememberPermissionState(permission: String): PermissionState {
    val context = LocalContext.current
    var granted by rememberSaveable {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, permission) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var denied by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { result ->
        granted = result
        if (!result) denied = true
    }
    // Euristic fragile: `shouldShowRequestPermissionRationale` e' false
    // anche se LocalContext non e' un'Activity (il `as?` torna null e
    // `== true` e' false), e si azzera dopo rotazioni/grandi rientri.
    // Permanently denied == denied at least once and the system no longer
    // shows a rationale (user checked "don't ask again" / denied twice).
    val permanentlyDenied = denied &&
        (context as? Activity)?.let {
            !ActivityCompat.shouldShowRequestPermissionRationale(it, permission)
        } == true
    return PermissionState(
        granted = granted,
        permanentlyDenied = permanentlyDenied,
        request = { launcher.launch(permission) }
    )
}

/** Renders [content] when granted, otherwise a denial card with explanation. */
@Composable
fun PermissionGate(
    state: PermissionState,
    title: String,
    explanation: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    if (state.granted) {
        content()
    } else {
        PermissionDeniedCard(
            title = title,
            explanation = explanation,
            permanentlyDenied = state.permanentlyDenied,
            onRequest = state.request,
            modifier = modifier
        )
    }
}

@Composable
fun PermissionDeniedCard(
    title: String,
    explanation: String,
    permanentlyDenied: Boolean,
    onRequest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Text(
                text = explanation,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            if (permanentlyDenied) {
                Text(
                    text = stringResource(R.string.permission_permanently_denied),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Button(
                    onClick = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null)
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    },
                    modifier = Modifier.height(44.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(stringResource(R.string.permission_open_settings), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, letterSpacing = 0.sp)
                }
            } else {
                Button(
                    onClick = onRequest,
                    modifier = Modifier.height(44.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(stringResource(R.string.permission_grant_permission), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, letterSpacing = 0.sp)
                }
            }
        }
    }
}
