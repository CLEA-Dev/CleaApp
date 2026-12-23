package com.drcmind.cleaapp.ui.menstrual

import androidx.lifecycle.SavedStateHandle
import com.drcmind.cleaapp.domain.model.CycleDay
import com.drcmind.cleaapp.domain.model.MenstrualCycle
import com.drcmind.cleaapp.domain.model.SyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Parcours historique / édition de cycles antérieurs dans le ViewModel (#32). */
@OptIn(ExperimentalCoroutinesApi::class)
class CycleHistoryViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeMenstrualRepository()
    private val authRepository = FakeAuthRepository()

    private val previousCycle = MenstrualCycle(
        id = "cycle-mai",
        startDate = "2026-05-10",
        endDate = "2026-06-06",
        cycleLength = 28,
        periodLength = 5,
        status = "COMPLETED",
        notes = "Cycle antérieur",
        cycleDays = listOf(
            CycleDay(
                id = "day-1",
                date = "2026-05-10",
                flow = "MEDIUM",
                painLevel = 2,
                mood = "NORMAL",
                temperature = null,
                weight = null,
                medications = null,
                notes = null
            )
        ),
        syncStatus = SyncStatus.SYNCED
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(): MenstrualViewModel = MenstrualViewModel(
        repository,
        authRepository,
        SavedStateHandle()
    )

    @Test
    fun `ouvrir l historique charge les cycles et les details`() = runTest(dispatcher) {
        repository.cyclesHandler = { Result.success(listOf(previousCycle)) }
        repository.cycleHandler = { Result.success(previousCycle) }
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.openHistory()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.history.isOpen)
        assertEquals(listOf(previousCycle), viewModel.state.value.history.cycles)

        viewModel.selectCycle(previousCycle.id)
        advanceUntilIdle()
        assertEquals(previousCycle, viewModel.state.value.history.selectedCycle)
        assertEquals(1, viewModel.state.value.history.selectedCycle!!.cycleDays.size)
    }

    @Test
    fun `une erreur de validation d edition est affichee sans toucher au repository`() = runTest(dispatcher) {
        repository.cyclesHandler = { Result.success(listOf(previousCycle)) }
        repository.cycleHandler = { Result.success(previousCycle) }
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.openHistory()
        viewModel.selectCycle(previousCycle.id)
        advanceUntilIdle()

        viewModel.updateCycleDetails(
            id = previousCycle.id,
            startDate = "2026-06-01",
            endDate = "2026-05-10",
            cycleLength = 28,
            periodLength = 5,
            notes = null
        )
        advanceUntilIdle()

        assertTrue(repository.updatedCycleIds.isEmpty())
        assertTrue(viewModel.state.value.history.actionError!!.contains("postérieure"))
        assertNull(viewModel.state.value.history.actionMessage)
    }

    @Test
    fun `editer et supprimer un cycle met a jour l historique`() = runTest(dispatcher) {
        var stored = previousCycle
        repository.cyclesHandler = { Result.success(listOf(stored)) }
        repository.cycleHandler = { Result.success(stored) }
        repository.updateCycleHandler = { _, startDate, endDate, cycleLength, periodLength, _, notes ->
            stored = stored.copy(
                startDate = startDate ?: stored.startDate,
                endDate = endDate,
                cycleLength = cycleLength,
                periodLength = periodLength,
                notes = notes,
                syncStatus = SyncStatus.PENDING
            )
            Result.success(stored)
        }
        repository.deleteCycleHandler = {
            stored = stored.copy(notes = "supprimé")
            Result.success(Unit)
        }
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.openHistory()
        viewModel.selectCycle(previousCycle.id)
        advanceUntilIdle()

        viewModel.updateCycleDetails(
            id = previousCycle.id,
            startDate = "2026-05-11",
            endDate = "2026-06-07",
            cycleLength = 28,
            periodLength = 5,
            notes = "Ajusté"
        )
        advanceUntilIdle()

        assertEquals(listOf(previousCycle.id), repository.updatedCycleIds)
        assertEquals("Cycle mis à jour.", viewModel.state.value.history.actionMessage)
        assertEquals("2026-05-11", stored.startDate)
        assertEquals(SyncStatus.PENDING, stored.syncStatus)

        viewModel.deleteCycle(previousCycle.id)
        advanceUntilIdle()

        assertEquals(listOf(previousCycle.id), repository.deletedCycleIds)
        assertEquals("Cycle supprimé.", viewModel.state.value.history.actionMessage)
        assertNull(viewModel.state.value.history.selectedCycle)
    }
}
