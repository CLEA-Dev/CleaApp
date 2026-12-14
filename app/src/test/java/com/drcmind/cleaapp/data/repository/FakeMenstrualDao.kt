package com.drcmind.cleaapp.data.repository

import com.drcmind.cleaapp.data.local.room.dao.MenstrualDao
import com.drcmind.cleaapp.data.local.room.entity.CalendarDayEntity
import com.drcmind.cleaapp.data.local.room.entity.CycleEntity
import com.drcmind.cleaapp.data.local.room.entity.DayEntity
import com.drcmind.cleaapp.data.local.room.entity.DaySymptomCrossRef
import com.drcmind.cleaapp.data.local.room.entity.PredictionEntity
import com.drcmind.cleaapp.data.local.room.entity.SymptomEntity
import com.drcmind.cleaapp.data.model.CycleStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * DAO en mémoire pour tester le repository sans Room (#31).
 *
 * Il respecte la sémantique utile des requêtes : tri par date, filtre par
 * statut, cascade des jours et cache mono-ligne de prédiction.
 */
class FakeMenstrualDao : MenstrualDao {

    private val cycleState = MutableStateFlow<List<CycleEntity>>(emptyList())
    private val dayState = MutableStateFlow<List<DayEntity>>(emptyList())
    private val symptomState = MutableStateFlow<List<SymptomEntity>>(emptyList())
    private val daySymptomState = MutableStateFlow<List<DaySymptomCrossRef>>(emptyList())
    private val calendarState = MutableStateFlow<List<CalendarDayEntity>>(emptyList())

    var prediction: PredictionEntity? = null
        private set
    var predictionWrites = 0
        private set
    var predictionClears = 0
        private set
    var calendarWrites = 0
        private set

    override fun getCyclesFlow(): Flow<List<CycleEntity>> = cycleState

    override suspend fun getAllCycles(): List<CycleEntity> =
        cycleState.value.sortedByDescending { it.startDate }

    override suspend fun getCycleById(id: String): CycleEntity? =
        cycleState.value.firstOrNull { it.id == id }

    override suspend fun insertCycles(cycles: List<CycleEntity>) {
        cycles.forEach { insertCycle(it) }
    }

    override suspend fun insertCycle(cycle: CycleEntity) {
        cycleState.value = (cycleState.value.filterNot { it.id == cycle.id } + cycle)
            .sortedByDescending { it.startDate }
    }

    override suspend fun deleteCycle(id: String) {
        val dayIds = dayState.value.filter { it.cycleId == id }.map { it.id }.toSet()
        cycleState.value = cycleState.value.filterNot { it.id == id }
        dayState.value = dayState.value.filterNot { it.cycleId == id }
        daySymptomState.value = daySymptomState.value.filterNot { it.dayId in dayIds }
    }

    override suspend fun getActiveCycle(status: CycleStatus): CycleEntity? =
        cycleState.value
            .filter { it.status == status.name }
            .maxByOrNull { it.startDate }

    override suspend fun getCompletedCycles(status: CycleStatus): List<CycleEntity> =
        cycleState.value
            .filter { it.status == status.name }
            .sortedByDescending { it.startDate }

    override suspend fun getActiveCycleDays(status: CycleStatus): List<DayEntity> {
        val active = getActiveCycle(status) ?: return emptyList()
        return dayState.value.filter { it.cycleId == active.id }.sortedBy { it.date }
    }

    override suspend fun getDaysForCycle(cycleId: String): List<DayEntity> =
        dayState.value.filter { it.cycleId == cycleId }.sortedBy { it.date }

    override suspend fun insertDays(days: List<DayEntity>) {
        days.forEach { insertDay(it) }
    }

    override suspend fun insertDay(day: DayEntity) {
        dayState.value = dayState.value.filterNot { it.id == day.id } + day
    }

    override suspend fun deleteDay(id: String) {
        dayState.value = dayState.value.filterNot { it.id == id }
        daySymptomState.value = daySymptomState.value.filterNot { it.dayId == id }
    }

    override suspend fun getAllSymptoms(): List<SymptomEntity> = symptomState.value

    override suspend fun insertSymptoms(symptoms: List<SymptomEntity>) {
        val byId = symptomState.value.associateBy { it.id }.toMutableMap()
        symptoms.forEach { byId[it.id] = it }
        symptomState.value = byId.values.toList()
    }

    override suspend fun insertDaySymptomCrossRef(crossRef: List<DaySymptomCrossRef>) {
        val merged = (daySymptomState.value + crossRef)
            .distinctBy { it.dayId to it.symptomId }
        daySymptomState.value = merged
    }

    override suspend fun getSymptomsForDay(dayId: String): List<SymptomEntity> {
        val ids = daySymptomState.value.filter { it.dayId == dayId }.map { it.symptomId }.toSet()
        return symptomState.value.filter { it.id in ids }
    }

    override suspend fun getPrediction(): PredictionEntity? = prediction

    override suspend fun upsertPrediction(prediction: PredictionEntity) {
        this.prediction = prediction
        predictionWrites++
    }

    override suspend fun clearPrediction() {
        prediction = null
        predictionClears++
    }

    override suspend fun getCalendarDays(month: String): List<CalendarDayEntity> =
        calendarState.value.filter { it.month == month }.sortedBy { it.date }

    override suspend fun upsertCalendarDays(days: List<CalendarDayEntity>) {
        val byDate = calendarState.value.associateBy { it.date }.toMutableMap()
        days.forEach { byDate[it.date] = it }
        calendarState.value = byDate.values.toList()
        calendarWrites++
    }

    override suspend fun deleteCalendarMonth(month: String) {
        calendarState.value = calendarState.value.filterNot { it.month == month }
    }

    override suspend fun clearCalendar() {
        calendarState.value = emptyList()
    }

    override suspend fun clearDaySymptoms() {
        daySymptomState.value = emptyList()
    }

    override suspend fun clearDays() {
        dayState.value = emptyList()
    }

    override suspend fun clearCycles() {
        cycleState.value = emptyList()
    }

    override suspend fun clearSymptoms() {
        symptomState.value = emptyList()
        daySymptomState.value = emptyList()
    }
}
