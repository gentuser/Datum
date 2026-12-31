package io.github.gentuser.datum

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.annotation.StringRes
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.gentuser.datum.ui.dashboard.DashboardViewModel
import io.github.gentuser.datum.ui.allsensors.AllSensorsScreen
import io.github.gentuser.datum.ui.dashboard.DashboardScreen
import io.github.gentuser.datum.ui.tools.InstrumentsScreen
import io.github.gentuser.datum.ui.theme.DatumTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DatumTheme {
                DatumApp()
            }
        }
    }
}

private enum class Tab(@param:StringRes val labelRes: Int, val icon: ImageVector) {
    Dashboard(R.string.nav_tab_dashboard, Icons.Filled.Dashboard),
    Instruments(R.string.nav_tab_instruments, Icons.Filled.Explore),
    Sensors(R.string.nav_tab_sensors, Icons.Filled.Sensors)
}

@Composable
private fun DatumApp() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val viewModel: DashboardViewModel = viewModel(
        factory = DashboardViewModel.Factory(
            context.applicationContext as android.app.Application
        )
    )

    // Lifecycle hardware: ON_START avvia, ON_STOP ferma entrambi i
    // repository; onDispose ferma di nuovo (stop() e' idempotente).
    // Conseguenza: anche la rotazione (ON_STOP/ON_START) interrompe
    // data logging e sismografo, e `start()` non resetta filtri/stati.
    // selectedTab qui sotto e' remember (non Saveable): config change
    // riporta alla Dashboard e azzera gli scroll state.
    DisposableEffect(lifecycleOwner) {
        val sensorRepository = viewModel.sensorRepository
        val gpsRepository = viewModel.gpsRepository
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    sensorRepository.start()
                    gpsRepository.start()
                }
                Lifecycle.Event.ON_STOP -> {
                    gpsRepository.stop()
                    sensorRepository.stop()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            gpsRepository.stop()
            sensorRepository.stop()
        }
    }

    var selectedTab by remember { mutableStateOf(Tab.Dashboard) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { tab ->
                    val label = stringResource(tab.labelRes)
                    NavigationBarItem(
                        icon = { Icon(tab.icon, contentDescription = label) },
                        label = { Text(label) },
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab }
                    )
                }
            }
        }
    ) { innerPadding ->
        when (selectedTab) {
            Tab.Dashboard -> DashboardScreen(
                viewModel = viewModel,
                modifier = Modifier.padding(innerPadding)
            )
            Tab.Instruments -> InstrumentsScreen(
                viewModel = viewModel,
                modifier = Modifier.padding(innerPadding)
            )
            Tab.Sensors -> AllSensorsScreen(
                viewModel = viewModel,
                modifier = Modifier.padding(innerPadding)
            )
        }
    }
}
