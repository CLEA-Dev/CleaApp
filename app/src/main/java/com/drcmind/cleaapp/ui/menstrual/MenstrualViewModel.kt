package com.drcmind.cleaapp.ui.menstrual

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drcmind.cleaapp.domain.model.AuthResult
import com.drcmind.cleaapp.domain.model.CalendarDay
import com.drcmind.cleaapp.domain.model.CalendarMonth
import com.drcmind.cleaapp.domain.model.MenstrualDashboard
import com.drcmind.cleaapp.domain.model.Symptom
import com.drcmind.cleaapp.domain.model.SyncUiInfo
import com.drcmind.cleaapp.domain.model.User
import com.drcmind.cleaapp.domain.repository.AuthRepository
import com.drcmind.cleaapp.domain.repository.MenstrualRepository
import com.drcmind.cleaapp.domain.repository.NoopSyncStatusProvider
import com.drcmind.cleaapp.domain.repository.SyncStatusProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

data class MenstrualState(
    val dashboard: MenstrualDashboard? = null,
    val symptoms: List<Symptom> = emptyList(),
    val user: User? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    val isSuccess: Boolean = false,
    // --- Calendrier (#11) ---
    val calendarMonth: String = CalendarMonth.current(),
    val calendarDays: List<CalendarDay> = emptyList(),
    val selectedCalendarDate: String? = null,
    val isCalendarLoading: Boolean = false,
    val calendarError: String? = null,
    // --- Synchronisation hors ligne (#6) ---
    val syncInfo: SyncUiInfo = SyncUiInfo()
)

class MenstrualViewModel(
    private val repository: MenstrualRepository,
    private val authRepository: AuthRepository,
    private val savedStateHandle: SavedStateHandle,
    private val syncStatusProvider: SyncStatusProvider = NoopSyncStatusProvider
) : ViewModel() {

    private val _state = MutableStateFlow(MenstrualState())
    val state = _state.asStateFlow()

    private var calendarJob: Job? = null

    init {
        // Navigation mensuelle sauvegardable : le mois et la sélection survivent
        // à une rotation et à une mort de process (SavedStateHandle).
        val restoredMonth = CalendarMonth.normalize(savedStateHandle[KEY_CALENDAR_MONTH])
        val restoredSelection = savedStateHandle.get<String>(KEY_SELECTED_DATE)
        _state.update {
            it.copy(
                calendarMonth = restoredMonth,
                selectedCalendarDate = restoredSelection
            )
        }
        refreshAll()
        loadCalendar(restoredMonth)
        viewModelScope.launch {
            syncStatusProvider.observeSyncInfo().collect { info ->
                _state.update { it.copy(syncInfo = info) }
            }
        }
    }

    private fun getCurrentDateString(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    }

    fun refreshAll() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            
            val symptomsDeferred = async { repository.getSymptoms() }
            val dashboardDeferred = async { repository.getDashboard() }
            val userDeferred = async { authRepository.getUser() }

            val symptomsResult = symptomsDeferred.await()
            val dashboardResult = dashboardDeferred.await()
            val userResult = userDeferred.await()

            _state.update { currentState ->
                val user = when (userResult) {
                    is AuthResult.Success -> userResult.data
                    else -> currentState.user
                }
                currentState.copy(
                    isLoading = false,
                    symptoms = symptomsResult.getOrDefault(currentState.symptoms),
                    // On ne remplace par null que si on n'avait rien avant
                    dashboard = dashboardResult.getOrNull() ?: currentState.dashboard,
                    user = user,
                    error = if (dashboardResult.isFailure) dashboardResult.exceptionOrNull()?.message else null
                )
            }
        }
    }

    fun startNewCycle(startDate: String? = null, notes: String? = null) {
        val date = startDate ?: getCurrentDateString()
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            repository.createCycle(date, notes)
                .onSuccess {
                    refreshAll()
                    loadCalendar()
                }
                .onFailure { error ->
                    _state.update { it.copy(error = error.message, isLoading = false) }
                }
        }
    }

    fun completeCycle(id: String, endDate: String, cycleLength: Int, periodLength: Int) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            repository.completeCycle(id, endDate, cycleLength, periodLength)
                .onSuccess {
                    refreshAll()
                    loadCalendar()
                }
                .onFailure { error ->
                    _state.update { it.copy(error = error.message, isLoading = false) }
                }
        }
    }

    fun addDailyLog(cycleId: String, date: String, flow: String, painLevel: Int, mood: String, symptomIds: List<String>) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, isSuccess = false, error = null) }
            repository.addCycleDay(
                cycleId = cycleId, date = date, flow = flow, painLevel = painLevel,
                mood = mood, temperature = null, weight = null, medications = null, notes = null,
                symptomIds = symptomIds
            ).onSuccess {
                _state.update { it.copy(isSuccess = true) }
                refreshAll()
                loadCalendar()
            }.onFailure { error ->
                _state.update { it.copy(error = error.message, isLoading = false) }
            }
        }
    }
    
    // --- Calendrier (#11) ---

    fun showCalendarMonth(month: String) {
        val normalized = CalendarMonth.normalize(month)
        if (normalized == _state.value.calendarMonth) return
        savedStateHandle[KEY_SELECTED_DATE] = null
        _state.update {
            it.copy(
                calendarMonth = normalized,
                calendarDays = emptyList(),
                selectedCalendarDate = null,
                calendarError = null
            )
        }
        loadCalendar(normalized)
    }

    fun showPreviousMonth() {
        showCalendarMonth(CalendarMonth.shift(_state.value.calendarMonth, -1))
    }

    fun showNextMonth() {
        showCalendarMonth(CalendarMonth.shift(_state.value.calendarMonth, 1))
    }

    fun showCurrentMonth() {
        showCalendarMonth(CalendarMonth.current())
    }

    fun selectCalendarDay(date: String) {
        if (date.length != 10) return
        savedStateHandle[KEY_SELECTED_DATE] = date
        _state.update { it.copy(selectedCalendarDate = date) }
    }

    fun loadCalendar(month: String = _state.value.calendarMonth) {
        val normalized = CalendarMonth.normalize(month)
        calendarJob?.cancel()
        savedStateHandle[KEY_CALENDAR_MONTH] = normalized
        _state.update {
            it.copy(
                calendarMonth = normalized,
                isCalendarLoading = true,
                calendarError = null
            )
        }
        calendarJob = viewModelScope.launch {
            repository.getCalendar(normalized)
                .onSuccess { days ->
                    _state.update { current ->
                        if (current.calendarMonth == normalized) {
                            current.copy(
                                calendarDays = days,
                                isCalendarLoading = false,
                                calendarError = null
                            )
                        } else {
                            current
                        }
                    }
                }
                .onFailure { error ->
                    _state.update { current ->
                        if (current.calendarMonth == normalized) {
                            current.copy(
                                calendarDays = emptyList(),
                                isCalendarLoading = false,
                                calendarError = error.message ?: "Calendrier indisponible"
                            )
                        } else {
                            current
                        }
                    }
                }
        }
    }

    fun resetSuccess() {
        _state.update { it.copy(isSuccess = false) }
    }

    /** Relance les opérations refusées depuis le bandeau (#6). */
    fun retrySync() {
        viewModelScope.launch {
            syncStatusProvider.retryFailed()
        }
    }

    private companion object {
        const val KEY_CALENDAR_MONTH = "calendar_month"
        const val KEY_SELECTED_DATE = "calendar_selected_date"
    }
}
