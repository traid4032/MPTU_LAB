package ua.mptu.alertmap.ui.region

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.mptu.alertmap.core.toAppError
import ua.mptu.alertmap.domain.model.RegionAlert
import ua.mptu.alertmap.domain.model.RiskAssessment
import ua.mptu.alertmap.domain.model.RiskLevel
import ua.mptu.alertmap.domain.repository.UserPrefs
import ua.mptu.alertmap.domain.usecase.AssessRiskUseCase
import ua.mptu.alertmap.domain.usecase.GetAlertsUseCase

sealed interface RiskUiState {
    data object Idle : RiskUiState
    data object Loading : RiskUiState
    data class Success(val assessment: RiskAssessment) : RiskUiState
    /** Запит успішний, але придатного результату немає (застарілі дані). */
    data class NoResult(val assessment: RiskAssessment) : RiskUiState
    data class Error(val message: String) : RiskUiState
}

data class RegionUiState(
    val regionId: String,
    val regionName: String,
    val alert: RegionAlert? = null,
    val alertError: String? = null,
    val isMine: Boolean = false,
    val risk: RiskUiState = RiskUiState.Idle,
)

class RegionViewModel(
    private val regionId: String,
    regionName: String,
    private val getAlerts: GetAlertsUseCase,
    private val assessRisk: AssessRiskUseCase,
    private val prefs: UserPrefs,
) : ViewModel() {

    private val _state = MutableStateFlow(
        RegionUiState(regionId, regionName, isMine = prefs.myRegionId.value == regionId)
    )
    val state: StateFlow<RegionUiState> = _state.asStateFlow()
    private var riskJob: Job? = null

    init {
        loadStatus()
    }

    fun loadStatus() {
        viewModelScope.launch {
            getAlerts().fold(
                onSuccess = { o -> _state.update { it.copy(alert = o.find(regionId), alertError = null) } },
                onFailure = { e -> _state.update { it.copy(alertError = e.toAppError().userMessage) } },
            )
        }
    }

    /** AI-оцінка ризику. Повторне натискання під час запиту ігнорується (одна активна задача). */
    fun assess() {
        if (riskJob?.isActive == true) return
        _state.update { it.copy(risk = RiskUiState.Loading) }
        riskJob = viewModelScope.launch {
            val result = assessRisk(regionId)
            _state.update { s ->
                s.copy(
                    risk = result.fold(
                        onSuccess = { a ->
                            if (a.level == RiskLevel.UNKNOWN) RiskUiState.NoResult(a) else RiskUiState.Success(a)
                        },
                        onFailure = { e -> RiskUiState.Error(e.toAppError().userMessage) },
                    ),
                    alert = result.getOrNull()?.let { a -> s.alert?.copy(status = a.currentStatus) } ?: s.alert,
                )
            }
        }
    }

    fun toggleMine() {
        val newValue = if (_state.value.isMine) null else regionId
        prefs.setMyRegion(newValue)
        _state.value.alert?.let { if (newValue != null) prefs.saveLastKnownStatus(regionId, it.status) }
        _state.update { it.copy(isMine = newValue != null) }
    }
}
