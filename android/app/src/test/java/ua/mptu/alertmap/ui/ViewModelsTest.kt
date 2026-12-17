package ua.mptu.alertmap.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ua.mptu.alertmap.InMemoryHistory
import ua.mptu.alertmap.InMemoryPrefs
import ua.mptu.alertmap.StubAlertsRepository
import ua.mptu.alertmap.assessment
import ua.mptu.alertmap.core.AppError
import ua.mptu.alertmap.domain.model.RiskLevel
import ua.mptu.alertmap.domain.usecase.AssessRiskUseCase
import ua.mptu.alertmap.domain.usecase.CheckMyRegionUseCase
import ua.mptu.alertmap.domain.usecase.GetAlertsUseCase
import ua.mptu.alertmap.overview
import ua.mptu.alertmap.ui.map.MapUiState
import ua.mptu.alertmap.ui.map.MapViewModel
import ua.mptu.alertmap.ui.region.RegionViewModel
import ua.mptu.alertmap.ui.region.RiskUiState

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelsTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun regionVm(repo: StubAlertsRepository) = RegionViewModel(
        "UA-32", "Київська область", GetAlertsUseCase(repo), AssessRiskUseCase(repo, InMemoryHistory()), InMemoryPrefs())

    @Test
    fun assess_errorThenRetry_showsSuccessWithoutRestart() = runTest(dispatcher) {
        val repo = StubAlertsRepository(
            alerts = mutableListOf(Result.success(overview("UA-32"))),
            risks = mutableListOf(Result.failure(AppError.Network()), Result.success(assessment(RiskLevel.HIGH))),
        )
        val vm = regionVm(repo)
        vm.assess(); advanceUntilIdle()
        assertTrue(vm.state.value.risk is RiskUiState.Error)
        vm.assess(); advanceUntilIdle()
        assertTrue(vm.state.value.risk is RiskUiState.Success)
    }

    @Test
    fun assess_unknown_showsNoResult() = runTest(dispatcher) {
        val repo = StubAlertsRepository(mutableListOf(Result.success(overview())),
            mutableListOf(Result.success(assessment(RiskLevel.UNKNOWN))))
        val vm = regionVm(repo)
        vm.assess(); advanceUntilIdle()
        assertTrue(vm.state.value.risk is RiskUiState.NoResult)
    }

    @Test
    fun assess_doubleTap_makesSingleRequest() = runTest(dispatcher) {
        val repo = StubAlertsRepository(mutableListOf(Result.success(overview())),
            mutableListOf(Result.success(assessment(RiskLevel.LOW))))
        val vm = regionVm(repo)
        vm.assess(); vm.assess(); vm.assess(); advanceUntilIdle()
        assertEquals(1, repo.riskCalls)
    }

    @Test
    fun map_keepsDataWhenRefreshFails_andNotifiesOnAlertStart() = runTest(dispatcher) {
        val repo = StubAlertsRepository(alerts = mutableListOf(
            Result.success(overview()), Result.success(overview("UA-46")), Result.failure(AppError.SourceUnavailable())))
        val events = mutableListOf<CheckMyRegionUseCase.Event>()
        val prefs = InMemoryPrefs("UA-46")
        val vm = MapViewModel(GetAlertsUseCase(repo), CheckMyRegionUseCase(prefs), prefs, { events += it }, autoStart = false)
        vm.refresh(); advanceUntilIdle()
        vm.refresh(); advanceUntilIdle()
        assertEquals(1, events.size)
        vm.refresh(); advanceUntilIdle()
        val s = vm.state.value
        assertTrue(s is MapUiState.Content)
        s as MapUiState.Content
        assertEquals(1, s.overview.activeCount)
        assertTrue(s.refreshError != null)
    }
}
