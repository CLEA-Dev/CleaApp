package com.drcmind.cleaapp.ui.menstrual

import androidx.lifecycle.SavedStateHandle
import com.drcmind.cleaapp.domain.model.CalendarDayType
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

/**
 * Navigation mensuelle sauvegardable (#11) : le mois affiché et le jour
 * sélectionné sont conservés dans [SavedStateHandle] et le chargement reste
 * cohérent quand on change rapidement de mois.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MenstrualViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeMenstrualRepository()
    private val authRepository = FakeAuthRepository()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `le mois courant est charge au demarrage`() = runTest(dispatcher) {
        val month = "2026-08"
        repository.calendarHandler = { requested ->
            Result.success(listOf(calendarDay("$requested-02", CalendarDayType.ACTUAL_PERIOD)))
        }
        val handle = SavedStateHandle(mapOf("calendar_month" to month))

        val viewModel = MenstrualViewModel(repository, authRepository, handle)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(month, state.calendarMonth)
        assertEquals(1, state.calendarDays.size)
        assertEquals(CalendarDayType.ACTUAL_PERIOD, state.calendarDays.first().type)
        assertTrue(repository.requestedMonths.contains(month))
        assertNull(state.calendarError)
    }

    @Test
    fun `changer de mois met a jour le handle et recharge le calendrier`() = runTest(dispatcher) {
        repository.calendarHandler = { requested ->
            Result.success(listOf(calendarDay("$requested-10", CalendarDayType.OVULATION)))
        }
        val handle = SavedStateHandle(mapOf("calendar_month" to "2026-08"))
        val viewModel = MenstrualViewModel(repository, authRepository, handle)
        advanceUntilIdle()

        viewModel.showCalendarMonth("2026-09")
        advanceUntilIdle()

        assertEquals("2026-09", viewModel.state.value.calendarMonth)
        assertEquals("2026-09", handle.get<String>("calendar_month"))
        assertTrue(repository.requestedMonths.contains("2026-09"))
        assertEquals("2026-09-10", viewModel.state.value.calendarDays.single().date)
    }

    @Test
    fun `le mois precedent et le mois suivant passent par le handle`() = runTest(dispatcher) {
        val handle = SavedStateHandle(mapOf("calendar_month" to "2026-01"))
        val viewModel = MenstrualViewModel(repository, authRepository, handle)
        advanceUntilIdle()

        viewModel.showPreviousMonth()
        advanceUntilIdle()
        assertEquals("2025-12", viewModel.state.value.calendarMonth)

        viewModel.showNextMonth()
        advanceUntilIdle()
        assertEquals("2026-01", viewModel.state.value.calendarMonth)
    }

    @Test
    fun `le jour selectionne survit a la restauration`() = runTest(dispatcher) {
        val handle = SavedStateHandle(
            mapOf(
                "calendar_month" to "2026-08",
                "calendar_selected_date" to "2026-08-11"
            )
        )

        val viewModel = MenstrualViewModel(repository, authRepository, handle)
        advanceUntilIdle()

        assertEquals("2026-08-11", viewModel.state.value.selectedCalendarDate)

        viewModel.selectCalendarDay("2026-08-25")
        assertEquals("2026-08-25", viewModel.state.value.selectedCalendarDate)
        assertEquals("2026-08-25", handle.get<String>("calendar_selected_date"))
    }

    @Test
    fun `changer de mois efface la selection`() = runTest(dispatcher) {
        val handle = SavedStateHandle(
            mapOf(
                "calendar_month" to "2026-08",
                "calendar_selected_date" to "2026-08-11"
            )
        )
        val viewModel = MenstrualViewModel(repository, authRepository, handle)
        advanceUntilIdle()

        viewModel.showCalendarMonth("2026-09")
        advanceUntilIdle()

        assertNull(viewModel.state.value.selectedCalendarDate)
        assertNull(handle.get<String>("calendar_selected_date"))
    }

    @Test
    fun `un echec de chargement est visible sans casser le mois`() = runTest(dispatcher) {
        repository.calendarHandler = { Result.failure(IllegalStateException("Réseau indisponible")) }
        val viewModel = MenstrualViewModel(
            repository,
            authRepository,
            SavedStateHandle(mapOf("calendar_month" to "2026-08"))
        )
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals("2026-08", state.calendarMonth)
        assertTrue(state.calendarDays.isEmpty())
        assertEquals("Réseau indisponible", state.calendarError)
        assertTrue(!state.isCalendarLoading)
    }

    @Test
    fun `un mois invalide retombe sur le mois courant`() = runTest(dispatcher) {
        val viewModel = MenstrualViewModel(
            repository,
            authRepository,
            SavedStateHandle(mapOf("calendar_month" to "2026-99"))
        )
        advanceUntilIdle()

        assertTrue(viewModel.state.value.calendarMonth.matches(Regex("\\d{4}-\\d{2}")))
        assertTrue(viewModel.state.value.calendarMonth != "2026-99")
    }
}
