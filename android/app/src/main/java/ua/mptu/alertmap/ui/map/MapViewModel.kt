package ua.mptu.alertmap.ui.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import ua.mptu.alertmap.core.toAppError
import ua.mptu.alertmap.domain.model.AlertsOverview
import ua.mptu.alertmap.domain.repository.UserPrefs
import ua.mptu.alertmap.domain.usecase.CheckMyRegionUseCase
import ua.mptu.alertmap.domain.usecase.GetAlertsUseCase

sealed interface MapUiState {
    data object Loading : MapUiState
    data class Error(val message: String) : MapUiState
    /** Дані є; refreshError — помилка останнього оновлення (показуємо банер, дані лишаються). */
    data class Content(
        val overview: AlertsOverview,
        val myRegionId: String?,
        val isRefreshing: Boolean = false,
        val refreshError: String? = null,
    ) : MapUiState
}

class MapViewModel(
    private val getAlerts: GetAlertsUseCase,
    private val checkMyRegion: CheckMyRegionUseCase,
    private val prefs: UserPrefs,
    private val onAlertEvent: (CheckMyRegionUseCase.Event) -> Unit,
    private val pollIntervalMs: Long = 30_000,
    autoStart: Boolean = true,
) : ViewModel() {

    private val _state = MutableStateFlow<MapUiState>(MapUiState.Loading)
    val state: StateFlow<MapUiState> = _state.asStateFlow()

    private var pollJob: Job? = null
    private var loadJob: Job? = null

    init {
        if (autoStart) startPolling()
    }

    fun startPolling() {
        if (pollJob?.isActive == true) return
        pollJob = viewModelScope.launch {
            while (isActive) {
                load()
                delay(pollIntervalMs)
            }
        }
    }

    fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    /** Ручне оновлення / повтор після помилки (без перезапуску застосунку). */
    fun refresh() {
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val current = _state.value
        if (current is MapUiState.Content) _state.value = current.copy(isRefreshing = true)
        else _state.value = MapUiState.Loading

        getAlerts().fold(
            onSuccess = { overview ->
                checkMyRegion(overview)?.let(onAlertEvent)
                _state.value = MapUiState.Content(overview, prefs.myRegionId.value)
            },
            onFailure = { e ->
                val msg = e.toAppError().userMessage
                _state.update { s ->
                    if (s is MapUiState.Content) s.copy(isRefreshing = false, refreshError = msg)
                    else MapUiState.Error(msg)
                }
            },
        )
    }

    fun onMyRegionChanged() {
        _state.update { s -> if (s is MapUiState.Content) s.copy(myRegionId = prefs.myRegionId.value) else s }
    }
}
