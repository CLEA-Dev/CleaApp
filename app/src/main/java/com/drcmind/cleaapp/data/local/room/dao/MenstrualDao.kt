package com.drcmind.cleaapp.data.local.room.dao

import androidx.room.*
import com.drcmind.cleaapp.data.local.room.entity.*
import com.drcmind.cleaapp.data.model.CycleStatus
import com.drcmind.cleaapp.domain.model.OutboxEntityType
import com.drcmind.cleaapp.domain.model.OutboxOperation
import kotlinx.coroutines.flow.Flow

@Dao
interface MenstrualDao {

    // --- Cycles ---
    @Query("SELECT * FROM cycles ORDER BY startDate DESC")
    fun getCyclesFlow(): Flow<List<CycleEntity>>

    @Query("SELECT * FROM cycles ORDER BY startDate DESC")
    suspend fun getAllCycles(): List<CycleEntity>

    @Query("SELECT * FROM cycles WHERE id = :id")
    suspend fun getCycleById(id: String): CycleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCycles(cycles: List<CycleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCycle(cycle: CycleEntity)

    @Query("DELETE FROM cycles WHERE id = :id")
    suspend fun deleteCycle(id: String)

    @Query("SELECT * FROM cycles WHERE status = :status ORDER BY startDate DESC LIMIT 1")
    suspend fun getActiveCycle(status: CycleStatus): CycleEntity?

    @Query("SELECT * FROM cycles WHERE status = :status ORDER BY startDate DESC")
    suspend fun getCompletedCycles(status: CycleStatus): List<CycleEntity>

    @Query("SELECT * FROM cycles WHERE remoteId = :remoteId LIMIT 1")
    suspend fun getCycleByRemoteId(remoteId: String): CycleEntity?

    @Query("SELECT * FROM cycles WHERE syncStatus = 'PENDING' AND startDate = :startDate LIMIT 1")
    suspend fun getPendingCycleByStartDate(startDate: String): CycleEntity?

    /** Met à jour un cycle après un envoi réussi, sans changer son identifiant local. */
    @Query("UPDATE cycles SET remoteId = :remoteId, syncStatus = 'SYNCED', updatedAt = :now WHERE id = :id")
    suspend fun markCycleSynced(id: String, remoteId: String?, now: Long)

    @Query("UPDATE cycles SET syncStatus = 'FAILED', updatedAt = :now WHERE id = :id")
    suspend fun markCycleFailed(id: String, now: Long)


    @Transaction
    @Query("""
        SELECT * FROM cycle_days 
        WHERE cycleId = (SELECT id FROM cycles WHERE status = :status ORDER BY startDate DESC LIMIT 1)
        ORDER BY date ASC
    """)
    suspend fun getActiveCycleDays(status: CycleStatus): List<DayEntity>

    // --- Days ---
    @Query("SELECT * FROM cycle_days WHERE cycleId = :cycleId ORDER BY date ASC")
    suspend fun getDaysForCycle(cycleId: String): List<DayEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDays(days: List<DayEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDay(day: DayEntity)

    @Query("DELETE FROM cycle_days WHERE id = :id")
    suspend fun deleteDay(id: String)

    @Query("SELECT * FROM cycle_days WHERE id = :id")
    suspend fun getDayById(id: String): DayEntity?

    @Query("SELECT * FROM cycle_days WHERE remoteId = :remoteId LIMIT 1")
    suspend fun getDayByRemoteId(remoteId: String): DayEntity?

    @Query("SELECT * FROM cycle_days WHERE cycleId = :cycleId AND date = :date LIMIT 1")
    suspend fun getDayByCycleAndDate(cycleId: String, date: String): DayEntity?

    @Query("UPDATE cycle_days SET remoteId = :remoteId, syncStatus = 'SYNCED', updatedAt = :now WHERE id = :id")
    suspend fun markDaySynced(id: String, remoteId: String?, now: Long)

    @Query("UPDATE cycle_days SET syncStatus = 'FAILED', updatedAt = :now WHERE id = :id")
    suspend fun markDayFailed(id: String, now: Long)

    @Query("UPDATE cycle_days SET syncStatus = 'FAILED', updatedAt = :now WHERE cycleId = :cycleId")
    suspend fun markDaysFailedForCycle(cycleId: String, now: Long)

    @Query("DELETE FROM day_symptoms WHERE dayId = :dayId")
    suspend fun deleteSymptomsForDay(dayId: String)


    // --- Symptoms ---
    @Query("SELECT * FROM symptoms")
    suspend fun getAllSymptoms(): List<SymptomEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSymptoms(symptoms: List<SymptomEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDaySymptomCrossRef(crossRef: List<DaySymptomCrossRef>)

    @Query("""
        SELECT * FROM symptoms 
        WHERE id IN (SELECT symptomId FROM day_symptoms WHERE dayId = :dayId)
    """)
    suspend fun getSymptomsForDay(dayId: String): List<SymptomEntity>

    // --- Prédictions (#31) ---
    // Cache mono-ligne : la dernière prédiction connue, accessible hors ligne.
    @Query("SELECT * FROM prediction_cache WHERE id = 1")
    suspend fun getPrediction(): PredictionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPrediction(prediction: PredictionEntity)

    @Query("DELETE FROM prediction_cache")
    suspend fun clearPrediction()

    // --- Calendrier (#11) ---
    @Query("SELECT * FROM calendar_days WHERE month = :month ORDER BY date ASC")
    suspend fun getCalendarDays(month: String): List<CalendarDayEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCalendarDays(days: List<CalendarDayEntity>)

    @Query("DELETE FROM calendar_days WHERE month = :month")
    suspend fun deleteCalendarMonth(month: String)

    /**
     * Remplace un mois sans toucher aux autres. Une réponse vide doit aussi
     * effacer un cache obsolète : le serveur fait foi.
     */
    @Transaction
    suspend fun replaceCalendarMonth(month: String, days: List<CalendarDayEntity>) {
        deleteCalendarMonth(month)
        if (days.isNotEmpty()) upsertCalendarDays(days)
    }

    // --- Outbox de synchronisation (#6) ---
    // Une opération par entité, coalescée par l'index unique (entityType, entityId).

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOutbox(operation: OutboxEntity)

    @Query(
        "SELECT * FROM outbox_operations WHERE state = 'PENDING' " +
            "ORDER BY priority ASC, createdAt ASC"
    )
    suspend fun getPendingOutbox(): List<OutboxEntity>

    @Query("SELECT * FROM outbox_operations WHERE entityType = :entityType AND entityId = :entityId LIMIT 1")
    suspend fun getOutboxForEntity(entityType: String, entityId: String): OutboxEntity?

    @Query("UPDATE outbox_operations SET attempts = attempts + 1, lastError = :error, updatedAt = :now WHERE id = :id")
    suspend fun markOutboxTransient(id: String, error: String, now: Long)

    @Query(
        "UPDATE outbox_operations SET state = 'FAILED', attempts = attempts + 1, " +
            "lastError = :error, updatedAt = :now WHERE id = :id"
    )
    suspend fun markOutboxFailed(id: String, error: String, now: Long)

    @Query("UPDATE outbox_operations SET state = 'PENDING', attempts = 0, lastError = NULL, updatedAt = :now WHERE state = 'FAILED'")
    suspend fun resetFailedOutbox(now: Long)

    @Query("DELETE FROM outbox_operations WHERE id = :id")
    suspend fun deleteOutbox(id: String)

    @Query("DELETE FROM outbox_operations WHERE entityType = :entityType AND entityId = :entityId")
    suspend fun deleteOutboxForEntity(entityType: String, entityId: String)

    @Query("DELETE FROM outbox_operations WHERE entityType = 'DAY' AND entityId IN (SELECT id FROM cycle_days WHERE cycleId = :cycleId)")
    suspend fun deleteOutboxForDaysOfCycle(cycleId: String)

    /**
     * Un cycle refusé définitivement rend ses journées non envoyables : elles
     * passent aussi en échec pour être visibles et rejouables ensemble.
     */
    @Query(
        "UPDATE outbox_operations SET state = 'FAILED', attempts = attempts + 1, " +
            "lastError = :error, updatedAt = :now " +
            "WHERE entityType = 'DAY' AND state = 'PENDING' AND entityId IN " +
            "(SELECT id FROM cycle_days WHERE cycleId = :cycleId)"
    )
    suspend fun failOutboxForDaysOfCycle(cycleId: String, error: String, now: Long)

    @Query("SELECT COUNT(*) FROM outbox_operations WHERE state = 'PENDING'")
    fun observePendingOutboxCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM outbox_operations WHERE state = 'FAILED'")
    fun observeFailedOutboxCount(): Flow<Int>

    @Query(
        "SELECT lastError FROM outbox_operations WHERE state = 'FAILED' AND lastError IS NOT NULL " +
            "ORDER BY updatedAt DESC LIMIT 1"
    )
    fun observeLastSyncError(): Flow<String?>

    @Query("DELETE FROM outbox_operations")
    suspend fun clearOutbox()

    @Query("UPDATE cycle_days SET cycleId = :newCycleId WHERE cycleId = :oldCycleId")
    suspend fun updateDaysCycleId(oldCycleId: String, newCycleId: String)

    @Query("UPDATE OR REPLACE day_symptoms SET dayId = :newDayId WHERE dayId = :oldDayId")
    suspend fun moveDaySymptoms(oldDayId: String, newDayId: String)

    /**
     * Une entité créée hors ligne porte un UUID local. Après envoi, son
     * identifiant serveur devient la clé primaire : les lectures distantes
     * (dashboard, calendrier) ne créent alors plus de doublon.
     */
    @Transaction
    suspend fun promoteCycle(localId: String, remoteId: String, now: Long) {
        val local = getCycleById(localId) ?: return
        if (getCycleById(remoteId) == null) {
            insertCycle(local.copy(id = remoteId, remoteId = remoteId, syncStatus = "SYNCED", updatedAt = now))
        }
        updateDaysCycleId(localId, remoteId)
        deleteCycle(localId)
    }

    @Transaction
    suspend fun promoteDay(localId: String, remoteId: String, now: Long) {
        val local = getDayById(localId) ?: return
        if (getDayById(remoteId) == null) {
            insertDay(local.copy(id = remoteId, remoteId = remoteId, syncStatus = "SYNCED", updatedAt = now))
        }
        moveDaySymptoms(localId, remoteId)
        deleteDay(localId)
    }

    /** Écriture locale + mise en file atomiques : jamais l'une sans l'autre. */
    @Transaction
    suspend fun insertCycleWithOutbox(cycle: CycleEntity, operation: OutboxEntity) {
        insertCycle(cycle)
        upsertOutbox(operation)
    }

    /**
     * [symptomIds] à `null` conserve les symptômes existants (mise à jour d'une
     * journée sans toucher aux sélections) ; une liste remplace la sélection.
     */
    @Transaction
    suspend fun upsertDayWithOutbox(
        day: DayEntity,
        operation: OutboxEntity,
        symptomIds: List<String>? = null
    ) {
        insertDay(day)
        if (symptomIds != null) {
            deleteSymptomsForDay(day.id)
            if (symptomIds.isNotEmpty()) {
                insertDaySymptomCrossRef(symptomIds.map { DaySymptomCrossRef(day.id, it) })
            }
        }
        upsertOutbox(operation)
    }

    @Transaction
    suspend fun deleteCycleWithOutbox(cycleId: String, operation: OutboxEntity?) {
        deleteOutboxForDaysOfCycle(cycleId)
        if (operation == null) {
            deleteOutboxForEntity("CYCLE", cycleId)
        } else {
            upsertOutbox(operation)
        }
        deleteCycle(cycleId)
    }

    @Transaction
    suspend fun deleteDayWithOutbox(dayId: String, operation: OutboxEntity?) {
        if (operation == null) {
            deleteOutboxForEntity("DAY", dayId)
        } else {
            upsertOutbox(operation)
        }
        deleteDay(dayId)
    }

    /**
     * Termine une opération : l'entité locale reçoit son identifiant distant et
     * l'opération disparaît dans la même transaction. En cas de mort du
     * processus entre l'envoi et ce commit, la clé d'idempotence permet au
     * serveur de ne pas recréer l'enregistrement.
     */
    @Transaction
    suspend fun completeOutboxOperation(operation: OutboxOperation, remoteId: String?, now: Long) {
        when (operation.entityType) {
            OutboxEntityType.CYCLE ->
                if (remoteId != null && remoteId != operation.entityId) {
                    promoteCycle(operation.entityId, remoteId, now)
                } else {
                    markCycleSynced(operation.entityId, remoteId, now)
                }
            OutboxEntityType.DAY ->
                if (remoteId != null && remoteId != operation.entityId) {
                    promoteDay(operation.entityId, remoteId, now)
                } else {
                    markDaySynced(operation.entityId, remoteId, now)
                }
        }
        deleteOutbox(operation.id)
    }

    // --- Purge de session (#15) ---
    // Ordre imposé par les clés étrangères : associations, jours, cycles, puis
    // catalogue. Les jours utilisent ON DELETE CASCADE côté Room, mais la purge
    // explicite rend le résultat indépendant de la version du schéma.

    @Query("DELETE FROM day_symptoms")
    suspend fun clearDaySymptoms()

    @Query("DELETE FROM cycle_days")
    suspend fun clearDays()

    @Query("DELETE FROM cycles")
    suspend fun clearCycles()

    @Query("DELETE FROM symptoms")
    suspend fun clearSymptoms()

    @Query("DELETE FROM calendar_days")
    suspend fun clearCalendar()
}
