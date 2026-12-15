package com.drcmind.cleaapp.data.repository

import com.drcmind.cleaapp.data.local.room.dao.MenstrualDao
import com.drcmind.cleaapp.data.local.room.entity.CalendarDayEntity
import com.drcmind.cleaapp.data.local.room.entity.CycleEntity
import com.drcmind.cleaapp.data.local.room.entity.DayEntity
import com.drcmind.cleaapp.data.local.room.entity.DaySymptomCrossRef
import com.drcmind.cleaapp.data.local.room.entity.OutboxEntity
import com.drcmind.cleaapp.data.local.room.entity.PredictionEntity
import com.drcmind.cleaapp.data.local.room.entity.SymptomEntity
import com.drcmind.cleaapp.data.model.CycleStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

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

    // --- Synchronisation hors ligne (#6) ---

    private val outboxState = MutableStateFlow<List<OutboxEntity>>(emptyList())

    override suspend fun getCycleByRemoteId(remoteId: String): CycleEntity? =
        cycleState.value.firstOrNull { it.remoteId == remoteId }

    override suspend fun getPendingCycleByStartDate(startDate: String): CycleEntity? =
        cycleState.value.firstOrNull { it.startDate == startDate && it.syncStatus == "PENDING" }

    override suspend fun markCycleSynced(id: String, remoteId: String?, now: Long) {
        cycleState.value = cycleState.value.map {
            if (it.id == id) it.copy(remoteId = remoteId, syncStatus = "SYNCED", updatedAt = now) else it
        }
    }

    override suspend fun markCycleFailed(id: String, now: Long) {
        cycleState.value = cycleState.value.map {
            if (it.id == id) it.copy(syncStatus = "FAILED", updatedAt = now) else it
        }
    }

    override suspend fun getDayById(id: String): DayEntity? =
        dayState.value.firstOrNull { it.id == id }

    override suspend fun getDayByRemoteId(remoteId: String): DayEntity? =
        dayState.value.firstOrNull { it.remoteId == remoteId }

    override suspend fun getDayByCycleAndDate(cycleId: String, date: String): DayEntity? =
        dayState.value.firstOrNull { it.cycleId == cycleId && it.date == date }

    override suspend fun markDaySynced(id: String, remoteId: String?, now: Long) {
        dayState.value = dayState.value.map {
            if (it.id == id) it.copy(remoteId = remoteId, syncStatus = "SYNCED", updatedAt = now) else it
        }
    }

    override suspend fun markDayFailed(id: String, now: Long) {
        dayState.value = dayState.value.map {
            if (it.id == id) it.copy(syncStatus = "FAILED", updatedAt = now) else it
        }
    }

    override suspend fun markDaysFailedForCycle(cycleId: String, now: Long) {
        dayState.value = dayState.value.map {
            if (it.cycleId == cycleId) it.copy(syncStatus = "FAILED", updatedAt = now) else it
        }
    }

    override suspend fun deleteSymptomsForDay(dayId: String) {
        daySymptomState.value = daySymptomState.value.filterNot { it.dayId == dayId }
    }

    override suspend fun updateDaysCycleId(oldCycleId: String, newCycleId: String) {
        dayState.value = dayState.value.map {
            if (it.cycleId == oldCycleId) it.copy(cycleId = newCycleId) else it
        }
    }

    override suspend fun moveDaySymptoms(oldDayId: String, newDayId: String) {
        daySymptomState.value = (daySymptomState.value.filterNot { it.dayId == oldDayId } +
            daySymptomState.value.filter { it.dayId == oldDayId }.map { it.copy(dayId = newDayId) })
            .distinctBy { it.dayId to it.symptomId }
    }

    override suspend fun upsertOutbox(operation: OutboxEntity) {
        outboxState.value = outboxState.value.filterNot {
            it.id == operation.id ||
                (it.entityType == operation.entityType && it.entityId == operation.entityId)
        } + operation
    }

    override suspend fun getPendingOutbox(): List<OutboxEntity> =
        outboxState.value
            .filter { it.state == OutboxEntity.STATE_PENDING }
            .sortedWith(compareBy({ it.priority }, { it.createdAt }))

    override suspend fun getOutboxForEntity(entityType: String, entityId: String): OutboxEntity? =
        outboxState.value.firstOrNull { it.entityType == entityType && it.entityId == entityId }

    override suspend fun markOutboxTransient(id: String, error: String, now: Long) {
        outboxState.value = outboxState.value.map {
            if (it.id == id) it.copy(attempts = it.attempts + 1, lastError = error, updatedAt = now) else it
        }
    }

    override suspend fun markOutboxFailed(id: String, error: String, now: Long) {
        outboxState.value = outboxState.value.map {
            if (it.id == id) {
                it.copy(state = OutboxEntity.STATE_FAILED, attempts = it.attempts + 1, lastError = error, updatedAt = now)
            } else {
                it
            }
        }
    }

    override suspend fun failOutboxForDaysOfCycle(cycleId: String, error: String, now: Long) {
        val dayIds = dayState.value.filter { it.cycleId == cycleId }.map { it.id }.toSet()
        outboxState.value = outboxState.value.map {
            if (it.entityType == "DAY" && it.entityId in dayIds && it.state == OutboxEntity.STATE_PENDING) {
                it.copy(state = OutboxEntity.STATE_FAILED, attempts = it.attempts + 1, lastError = error, updatedAt = now)
            } else {
                it
            }
        }
    }

    override suspend fun resetFailedOutbox(now: Long) {
        outboxState.value = outboxState.value.map {
            if (it.state == OutboxEntity.STATE_FAILED) {
                it.copy(state = OutboxEntity.STATE_PENDING, attempts = 0, lastError = null, updatedAt = now)
            } else {
                it
            }
        }
    }

    override suspend fun deleteOutbox(id: String) {
        outboxState.value = outboxState.value.filterNot { it.id == id }
    }

    override suspend fun deleteOutboxForEntity(entityType: String, entityId: String) {
        outboxState.value = outboxState.value.filterNot {
            it.entityType == entityType && it.entityId == entityId
        }
    }

    override suspend fun deleteOutboxForDaysOfCycle(cycleId: String) {
        val dayIds = dayState.value.filter { it.cycleId == cycleId }.map { it.id }.toSet()
        outboxState.value = outboxState.value.filterNot { it.entityType == "DAY" && it.entityId in dayIds }
    }

    override fun observePendingOutboxCount(): Flow<Int> =
        outboxState.map { entries -> entries.count { it.state == OutboxEntity.STATE_PENDING } }

    override fun observeFailedOutboxCount(): Flow<Int> =
        outboxState.map { entries -> entries.count { it.state == OutboxEntity.STATE_FAILED } }

    override fun observeLastSyncError(): Flow<String?> =
        outboxState.map { entries ->
            entries.filter { it.state == OutboxEntity.STATE_FAILED }
                .sortedByDescending { it.updatedAt }
                .firstOrNull { !it.lastError.isNullOrBlank() }
                ?.lastError
        }

    override suspend fun clearOutbox() {
        outboxState.value = emptyList()
    }
}
