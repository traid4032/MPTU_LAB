package ua.mptu.alertmap.domain

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.mptu.alertmap.InMemoryHistory
import ua.mptu.alertmap.InMemoryPrefs
import ua.mptu.alertmap.StubAlertsRepository
import ua.mptu.alertmap.assessment
import ua.mptu.alertmap.core.AppError
import ua.mptu.alertmap.domain.model.AlertStatus
import ua.mptu.alertmap.domain.model.RiskLevel
import ua.mptu.alertmap.domain.usecase.AlertTransition
import ua.mptu.alertmap.domain.usecase.AlertTransitionDetector
import ua.mptu.alertmap.domain.usecase.AssessRiskUseCase
import ua.mptu.alertmap.domain.usecase.CheckMyRegionUseCase
import ua.mptu.alertmap.overview

class AssessRiskUseCaseTest {
    @Test
    fun invalidRegionId_returnsValidationError_withoutNetworkCall() = runTest {
        val repo = StubAlertsRepository(risks = mutableListOf(Result.success(assessment(RiskLevel.HIGH))))
        val result = AssessRiskUseCase(repo, InMemoryHistory())("Київ")
        assertTrue(result.exceptionOrNull() is AppError.Validation)
        assertEquals(0, repo.riskCalls)
    }

    @Test
    fun success_isSavedToHistory() = runTest {
        val history = InMemoryHistory()
        val repo = StubAlertsRepository(risks = mutableListOf(Result.success(assessment(RiskLevel.HIGH))))
        AssessRiskUseCase(repo, history)("UA-32")
        assertEquals(1, history.items.size)
        assertEquals(RiskLevel.HIGH, history.items[0].level)
        assertEquals("готово", history.items[0].status)
    }

    @Test
    fun unknownResult_andErrors_areNotSaved() = runTest {
        val history = InMemoryHistory()
        val repo = StubAlertsRepository(risks = mutableListOf(
            Result.success(assessment(RiskLevel.UNKNOWN)), Result.failure(AppError.Network())))
        val uc = AssessRiskUseCase(repo, history)
        uc("UA-32"); uc("UA-32")
        assertTrue(history.items.isEmpty())
    }
}

class AlertTransitionTest {
    @Test
    fun detectsStartAndEnd() {
        assertEquals(AlertTransition.STARTED, AlertTransitionDetector.detect(AlertStatus.NONE, AlertStatus.ACTIVE))
        assertEquals(AlertTransition.STARTED, AlertTransitionDetector.detect(AlertStatus.NONE, AlertStatus.PARTIAL))
        assertEquals(AlertTransition.ENDED, AlertTransitionDetector.detect(AlertStatus.ACTIVE, AlertStatus.NONE))
        assertNull(AlertTransitionDetector.detect(AlertStatus.ACTIVE, AlertStatus.ACTIVE))
        assertNull(AlertTransitionDetector.detect(null, AlertStatus.ACTIVE)) // перший запуск
    }

    @Test
    fun checkMyRegion_notifiesOnlyOnChange() {
        val prefs = InMemoryPrefs("UA-46")
        val uc = CheckMyRegionUseCase(prefs)
        assertNull(uc(overview()))                                  // перший знімок — запам'ятати
        assertEquals(AlertTransition.STARTED, uc(overview("UA-46"))?.transition)
        assertNull(uc(overview("UA-46")))                           // без змін — без повтору
        assertEquals(AlertTransition.ENDED, uc(overview())?.transition)
    }

    @Test
    fun checkMyRegion_withoutMyRegion_doesNothing() {
        assertNull(CheckMyRegionUseCase(InMemoryPrefs(null))(overview("UA-46")))
    }
}
