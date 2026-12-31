package io.github.gentuser.datum.ui.dashboard

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.gentuser.datum.data.sensors.DataLoggingState
import io.github.gentuser.datum.data.sensors.GpsRepository
import io.github.gentuser.datum.data.sensors.SensorRepository
import io.github.gentuser.datum.util.Instrument
import io.github.gentuser.datum.util.InstrumentSelection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// Unica ViewModel dell'app (nessun ViewModel per-tool, nessun DI):
// costruisce eager SensorRepository/GpsRepository in init, espone i flussi
// e persiste la selezione strumenti in SharedPreferences (PREFS_NAME).
// onCleared() ferma entrambi i repository (terza chiamata a stop(), oltre
// a ON_STOP e onDispose). selectAllInstruments() e' codice morto (nessun
// chiamante). persistSelectedInstruments() usa apply(): l'ultima modifica
// puo' perdersi se il processo muore subito dopo il tap.
class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    val sensorRepository = SensorRepository(application.applicationContext, viewModelScope)
    val gpsRepository = GpsRepository(application.applicationContext)

    private val preferences = application.applicationContext.getSharedPreferences(
        PREFS_NAME, Context.MODE_PRIVATE
    )

    private val _selectedInstruments = MutableStateFlow(
        InstrumentSelection.decode(preferences.getString(KEY_SELECTED_INSTRUMENTS, null))
    )
    val selectedInstruments: StateFlow<Set<Instrument>> = _selectedInstruments.asStateFlow()

    fun toggleInstrument(instrument: Instrument) {
        _selectedInstruments.update { InstrumentSelection.toggle(it, instrument) }
        persistSelectedInstruments()
    }

    fun toggleAllInstruments() {
        _selectedInstruments.update { InstrumentSelection.toggleAll(it) }
        persistSelectedInstruments()
    }

    fun selectAllInstruments() {
        _selectedInstruments.value = InstrumentSelection.selectAll()
        persistSelectedInstruments()
    }

    private fun persistSelectedInstruments() {
        preferences.edit()
            .putString(KEY_SELECTED_INSTRUMENTS, InstrumentSelection.encode(_selectedInstruments.value))
            .apply()
    }

    val dataLoggingState: StateFlow<DataLoggingState> = sensorRepository.dataLoggingState

    // Lambda samplata a ogni tick (500 ms) in SensorRepository: ogni record
    // prende l'ultimo fix GPS al momento del campionamento.
    fun startDataLogging() {
        sensorRepository.startDataLogging { gpsRepository.fix.value }
    }

    fun stopDataLogging() {
        sensorRepository.stopDataLogging()
    }

    fun clearDataLogs() {
        sensorRepository.clearDataLogs()
    }

    override fun onCleared() {
        super.onCleared()
        gpsRepository.stop()
        sensorRepository.stop()
    }

    fun exportDataLogsToUri(uri: Uri) {
        viewModelScope.launch {
            sensorRepository.exportCsvToUriAsync(getApplication(), uri)
        }
    }

    companion object {
        private const val PREFS_NAME = "datum_preferences"
        private const val KEY_SELECTED_INSTRUMENTS = "selected_instruments"
    }

    class Factory(private val application: Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(DashboardViewModel::class.java)) {
                return DashboardViewModel(application) as T
            }
            error("Unknown ViewModel class: $modelClass")
        }
    }
}
