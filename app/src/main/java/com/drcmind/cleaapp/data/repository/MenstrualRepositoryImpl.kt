package com.drcmind.cleaapp.data.repository

import com.drcmind.cleaapp.data.local.room.dao.MenstrualDao
import com.drcmind.cleaapp.data.local.room.entity.CycleEntity
import com.drcmind.cleaapp.data.local.room.entity.DayEntity
import com.drcmind.cleaapp.data.local.room.entity.OutboxEntity
import com.drcmind.cleaapp.data.mapper.toDomain
import com.drcmind.cleaapp.data.mapper.toEntity
import com.drcmind.cleaapp.data.model.CycleStatus
import com.drcmind.cleaapp.data.remote.ApiError
import com.drcmind.cleaapp.data.remote.ApiErrorKind
import com.drcmind.cleaapp.data.remote.ApiException
import com.drcmind.cleaapp.data.remote.NetworkJson
import com.drcmind.cleaapp.data.remote.api.MenstrualApiService
import com.drcmind.cleaapp.data.remote.dto.CycleDayRequestDto
import com.drcmind.cleaapp.data.remote.dto.CycleDto
import com.drcmind.cleaapp.data.remote.dto.CycleDayDto
import com.drcmind.cleaapp.data.remote.dto.UpdateCycleRequestDto
import com.drcmind.cleaapp.data.remote.toApiException
import com.drcmind.cleaapp.data.sync.CycleSyncPayload
import com.drcmind.cleaapp.data.sync.DaySyncPayload
import com.drcmind.cleaapp.domain.model.*
import com.drcmind.cleaapp.domain.prediction.CompletedCycleInput
import com.drcmind.cleaapp.domain.prediction.PredictionEngine
import com.drcmind.cleaapp.domain.repository.MenstrualRepository
import com.drcmind.cleaapp.domain.repository.NoopSyncScheduler
import com.drcmind.cleaapp.domain.repository.SyncScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.encodeToString
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Repository du cycle, **local-first** depuis #6.
 *
 * Toute mutation écrit d'abord dans Room puis met une opération dans l'outbox :
 * l'écran répond immédiatement, même en mode avion. La synchronisation part
 * ensuite via [SyncScheduler] (WorkManager, contrainte réseau).
 *
 * Les lectures distantes ne remplacent jamais un enregistrement encore en
 * attente : sinon un rafraîchissement de dashboard effacerait visuellement une
 * saisie que l'utilisatrice vient de faire.
 */
class MenstrualRepositoryImpl(
    private val api: MenstrualApiService,
    private val dao: MenstrualDao,
    private val syncScheduler: SyncScheduler = NoopSyncScheduler,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val todayProvider: () -> String = {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }
) : MenstrualRepository {

    // --- Cycles ---

    override suspend fun getCycles(): Result<List<MenstrualCycle>> = try {
        val remote = runCatching { api.getCycles() }
        remote.onSuccess { cycles -> cycles.forEach { persistRemoteCycle(it, persistDays = false) } }
        val local = dao.getAllCycles()
        val failure = remote.exceptionOrNull()
        when {
            local.isNotEmpty() -> Result.success(local.map { it.toDomain() })
            failure != null -> Result.failure(failure.toApiException())
            else -> Result.success(emptyList())
        }
    } catch (e: Exception) {
        Result.failure(e.toApiException())
    }

    override suspend fun createCycle(startDate: String, notes: String?): Result<MenstrualCycle> = try {
        val validStart = when (val result = CycleInputValidator.validateStartDate(startDate, today())) {
            is CycleInputResult.Invalid -> return validationFailure(result.message)
            is CycleInputResult.Valid -> result.value
        }
        val now = clock()
        val duplicate = dao.getPendingCycleByStartDate(validStart)
        if (duplicate != null) {
            Result.success(duplicate.toDomain())
        } else {
            val cycle = CycleEntity(
                id = UUID.randomUUID().toString(),
                startDate = validStart,
                endDate = null,
                cycleLength = null,
                periodLength = null,
                status = CycleStatus.ACTIVE.name,
                notes = notes,
                remoteId = null,
                syncStatus = SyncStatus.PENDING.name,
                updatedAt = now
            )
            val payload = CycleSyncPayload(
                startDate = validStart,
                notes = notes,
                isNew = true
            )
            dao.insertCycleWithOutbox(cycle, cycleOperation(cycle, payload, OutboxOperationType.UPSERT, now))
            syncScheduler.requestSync()
            Result.success(cycle.toDomain())
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e.toApiException())
    }

    override suspend fun getCycle(id: String): Result<MenstrualCycle> = try {
        val local = findCycle(id)
        if (local == null) {
            val dto = api.getCycle(id)
            persistRemoteCycle(dto)
            Result.success(dto.toDomain())
        } else {
            val remoteResult = local.remoteId?.let { remoteId -> runCatching { api.getCycle(remoteId) } }
            val failure = remoteResult?.exceptionOrNull()?.toApiException()
            if (failure != null && !isOfflineFailure(failure)) {
                Result.failure(failure)
            } else {
                remoteResult?.getOrNull()?.let { persistRemoteCycle(it) }
                val days = dao.getDaysForCycle(local.id).map { it.toDomain() }
                Result.success((findCycle(local.id) ?: local).toDomain(days))
            }
        }
    } catch (e: Exception) {
        Result.failure(e.toApiException())
    }

    override suspend fun updateCycle(
        id: String,
        startDate: String?,
        endDate: String?,
        cycleLength: Int?,
        periodLength: Int?,
        status: String?,
        notes: String?
    ): Result<MenstrualCycle> = try {
        val now = clock()
        val current = findCycle(id) ?: return missingLocal("Ce cycle n'existe plus sur cet appareil.")
        val validStart = when (val result = CycleInputValidator.validateStartDate(
            startDate ?: current.startDate,
            today()
        )) {
            is CycleInputResult.Invalid -> return validationFailure(result.message)
            is CycleInputResult.Valid -> result.value
        }
        val validEnd = when (val candidate = endDate ?: current.endDate) {
            null -> null
            else -> when (val result = CycleInputValidator.validateEndDate(candidate, validStart, today())) {
                is CycleInputResult.Invalid -> return validationFailure(result.message)
                is CycleInputResult.Valid -> result.value
            }
        }
        cycleLength?.let {
            val result = CycleInputValidator.validateCycleLengthRange(it)
            if (result is CycleInputResult.Invalid) return validationFailure(result.message)
        }
        periodLength?.let {
            val result = CycleInputValidator.validatePeriodLengthRange(it)
            if (result is CycleInputResult.Invalid) return validationFailure(result.message)
        }
        val updated = current.copy(
            startDate = validStart,
            endDate = validEnd,
            cycleLength = cycleLength ?: current.cycleLength,
            periodLength = periodLength ?: current.periodLength,
            status = status ?: current.status,
            notes = notes ?: current.notes,
            syncStatus = SyncStatus.PENDING.name,
            updatedAt = now
        )
        val payload = CycleSyncPayload(
            startDate = updated.startDate,
            endDate = updated.endDate,
            cycleLength = updated.cycleLength,
            periodLength = updated.periodLength,
            status = updated.status,
            notes = updated.notes,
            isNew = updated.remoteId == null,
            remoteId = updated.remoteId
        )
        dao.insertCycleWithOutbox(
            updated,
            cycleOperation(updated, payload, OutboxOperationType.UPSERT, now)
        )
        syncScheduler.requestSync()
        Result.success(updated.toDomain(dao.getDaysForCycle(updated.id).map { it.toDomain() }))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e.toApiException())
    }

    override suspend fun deleteCycle(id: String): Result<Unit> = try {
        val now = clock()
        val cycle = findCycle(id) ?: return Result.success(Unit)
        val operation = cycle.remoteId?.let { remoteId ->
            val payload = CycleSyncPayload(
                startDate = cycle.startDate,
                notes = cycle.notes,
                remoteId = remoteId
            )
            cycleOperation(
                cycle,
                payload,
                OutboxOperationType.DELETE,
                now
            )
        }
        dao.deleteCycleWithOutbox(cycle.id, operation)
        syncScheduler.requestSync()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e.toApiException())
    }

    override suspend fun completeCycle(
        id: String,
        endDate: String,
        cycleLength: Int,
        periodLength: Int
    ): Result<MenstrualCycle> = try {
        val now = clock()
        val current = findCycle(id) ?: return missingLocal("Ce cycle n'existe plus sur cet appareil.")
        val validEnd = when (val result = CycleInputValidator.validateEndDate(endDate, current.startDate, today())) {
            is CycleInputResult.Invalid -> return validationFailure(result.message)
            is CycleInputResult.Valid -> result.value
        }
        val derivedCycleLength = CycleInputValidator.deriveCycleLength(current.startDate, validEnd)
            ?: return validationFailure("La durée du cycle ne peut pas être calculée à partir de ces dates.")
        val validCycleLength = when (val result = CycleInputValidator.validateCycleLength(
            cycleLength.toString(),
            derivedCycleLength
        )) {
            is CycleInputResult.Invalid -> return validationFailure(result.message)
            is CycleInputResult.Valid -> result.value
        }
        val validPeriodLength = when (val result = CycleInputValidator.validatePeriodLengthRange(periodLength)) {
            is CycleInputResult.Invalid -> return validationFailure(result.message)
            is CycleInputResult.Valid -> result.value
        }
        val completed = current.copy(
            endDate = validEnd,
            cycleLength = validCycleLength,
            periodLength = validPeriodLength,
            status = CycleStatus.COMPLETED.name,
            syncStatus = SyncStatus.PENDING.name,
            updatedAt = now
        )
        val payload = CycleSyncPayload(
            startDate = completed.startDate,
            endDate = validEnd,
            cycleLength = validCycleLength,
            periodLength = validPeriodLength,
            status = completed.status,
            notes = completed.notes,
            isNew = completed.remoteId == null,
            isComplete = true,
            remoteId = completed.remoteId
        )
        dao.insertCycleWithOutbox(
            completed,
            cycleOperation(completed, payload, OutboxOperationType.UPSERT, now)
        )
        syncScheduler.requestSync()
        Result.success(completed.toDomain(dao.getDaysForCycle(completed.id).map { it.toDomain() }))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e.toApiException())
    }

    // --- Days ---

    override suspend fun getCycleDays(cycleId: String): Result<List<CycleDay>> = try {
        val local = findCycle(cycleId)
        if (local == null) {
            val remote = api.getCycleDays(cycleId)
            remote.forEach { persistRemoteDay(it) }
            Result.success(remote.map { it.toDomain() })
        } else {
            // Hors ligne ou cycle jamais envoyé : Room reste la vérité locale.
            runCatching { local.remoteId?.let { api.getCycleDays(it) } }
                .getOrNull()
                ?.forEach { persistRemoteDay(it) }
            Result.success(dao.getDaysForCycle(local.id).map { it.toDomain() })
        }
    } catch (e: Exception) {
        Result.success(dao.getDaysForCycle(cycleId).map { it.toDomain() })
    }

    override suspend fun addCycleDay(
        cycleId: String,
        date: String,
        flow: String,
        painLevel: Int?,
        mood: String?,
        temperature: Float?,
        weight: Float?,
        medications: String?,
        notes: String?,
        symptomIds: List<String>?
    ): Result<CycleDay> = try {
        val validDate = when (val result = CycleInputValidator.validateDayDate(date, today())) {
            is CycleInputResult.Invalid -> return validationFailure(result.message)
            is CycleInputResult.Valid -> result.value
        }
        val now = clock()
        val cycle = findCycle(cycleId) ?: return missingLocal("Ce cycle n'existe plus sur cet appareil.")
        val existing = dao.getDayByCycleAndDate(cycle.id, validDate)
        val day = DayEntity(
            id = existing?.id ?: UUID.randomUUID().toString(),
            cycleId = cycle.id,
            date = validDate,
            flow = flow,
            painLevel = painLevel,
            mood = mood,
            temperature = temperature,
            weight = weight,
            medications = medications,
            notes = notes,
            remoteId = existing?.remoteId,
            syncStatus = SyncStatus.PENDING.name,
            updatedAt = now
        )
        val payload = day.payload(isNew = day.remoteId == null)
        dao.upsertDayWithOutbox(
            day,
            dayOperation(day, payload, OutboxOperationType.UPSERT, now),
            symptomIds
        )
        syncScheduler.requestSync()
        Result.success(day.toDomain(dao.getSymptomsForDay(day.id).map { it.toDomain() }))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e.toApiException())
    }

    override suspend fun updateCycleDay(
        cycleId: String,
        dayId: String,
        flow: String?,
        painLevel: Int?,
        mood: String?,
        temperature: Float?,
        weight: Float?,
        medications: String?,
        notes: String?
    ): Result<CycleDay> = try {
        val now = clock()
        val current = findDay(dayId) ?: return missingLocal("Cette journée n'existe plus sur cet appareil.")
        val updated = current.copy(
            flow = flow ?: current.flow,
            painLevel = painLevel ?: current.painLevel,
            mood = mood ?: current.mood,
            temperature = temperature ?: current.temperature,
            weight = weight ?: current.weight,
            medications = medications ?: current.medications,
            notes = notes ?: current.notes,
            syncStatus = SyncStatus.PENDING.name,
            updatedAt = now
        )
        dao.upsertDayWithOutbox(
            updated,
            dayOperation(updated, updated.payload(isNew = updated.remoteId == null), OutboxOperationType.UPSERT, now)
        )
        syncScheduler.requestSync()
        Result.success(updated.toDomain())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e.toApiException())
    }

    override suspend fun deleteCycleDay(cycleId: String, dayId: String): Result<Unit> = try {
        val now = clock()
        val day = findDay(dayId) ?: return Result.success(Unit)
        val cycle = findCycle(day.cycleId)
        val operation = if (day.remoteId != null && cycle != null) {
            val payload = DaySyncPayload(
                date = day.date,
                remoteId = day.remoteId,
                remoteCycleId = cycle.remoteId ?: cycle.id
            )
            dayOperation(day, payload, OutboxOperationType.DELETE, now)
        } else {
            null
        }
        dao.deleteDayWithOutbox(day.id, operation)
        syncScheduler.requestSync()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e.toApiException())
    }

    override suspend fun attachSymptomsToDay(
        cycleId: String,
        dayId: String,
        symptoms: List<Pair<String, Int>>
    ): Result<Unit> = try {
        val now = clock()
        val current = findDay(dayId) ?: return missingLocal("Cette journée n'existe plus sur cet appareil.")
        val updated = current.copy(syncStatus = SyncStatus.PENDING.name, updatedAt = now)
        dao.upsertDayWithOutbox(
            updated,
            dayOperation(updated, updated.payload(isNew = updated.remoteId == null), OutboxOperationType.UPSERT, now),
            symptoms.map { it.first }
        )
        syncScheduler.requestSync()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e.toApiException())
    }

    // --- Symptoms ---

    override suspend fun getSymptoms(): Result<List<Symptom>> = try {
        val remote = api.getSymptoms()
        dao.insertSymptoms(remote.map { it.toEntity() })
        Result.success(remote.map { it.toDomain() })
    } catch (e: Exception) {
        Result.success(dao.getAllSymptoms().map { it.toDomain() })
    }

    // --- Predictions ---

    override suspend fun getPredictions(): Result<Prediction> {
        return try {
            val prediction = api.getPredictions().toDomain()
            if (prediction != null) {
                persistPrediction(prediction)
                Result.success(prediction)
            } else {
                // Réponse vide : le back-end a supprimé la prédiction. Ne pas
                // ressusciter une estimation locale obsolète.
                clearPredictionCache()
                Result.failure(predictionsUnavailable())
            }
        } catch (e: Exception) {
            val failure = e.toApiException()
            val fallback = fallbackPrediction(failure)
            if (fallback != null) Result.success(fallback) else Result.failure(failure)
        }
    }

    override suspend fun getDashboard(): Result<MenstrualDashboard> {
        return try {
            val remote = api.getDashboard()
            remote.activeCycle?.let { persistRemoteCycle(it) }
            val dashboard = remote.toDomain()
            dashboard.predictions?.let { persistPrediction(it) } ?: clearPredictionCache()
            // Room est la source de vérité des cycles : une saisie locale en
            // attente reste visible après un rafraîchissement réussi.
            Result.success(dashboard.copy(activeCycle = loadActiveCycleFromRoom() ?: dashboard.activeCycle))
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            val failure = e.toApiException()
            if (!isOfflineFailure(failure)) {
                Result.failure(failure)
            } else {
                buildOfflineDashboard()?.let { Result.success(it) } ?: Result.failure(failure)
            }
        }
    }

    override suspend fun getCalendar(month: String): Result<List<CalendarDay>> {
        val normalized = CalendarMonth.normalize(month)
        return try {
            val remote = api.getCalendar(normalized).days
                .map { it.toDomain() }
                .filter { it.date.startsWith("$normalized-") }
                .sortedBy { it.date }
            // Le serveur fait foi : un mois vide efface aussi le cache local.
            persistCalendarMonth(normalized, remote)
            Result.success(remote)
        } catch (e: Exception) {
            // Le changement de mois annule le chargement précédent : ce n'est
            // pas une panne, il faut laisser la coroutine s'arrêter.
            if (e is CancellationException) throw e
            val failure = e.toApiException()
            if (!isOfflineFailure(failure)) {
                Result.failure(failure)
            } else {
                val cached = runCatching { dao.getCalendarDays(normalized) }
                    .getOrDefault(emptyList())
                    .map { it.toDomain() }
                when {
                    cached.isNotEmpty() -> Result.success(cached)
                    else -> buildLocalCalendar(normalized)
                        ?.let { Result.success(it) }
                        ?: Result.failure(failure)
                }
            }
        }
    }

    // --- Persistance distante protégée ---

    /**
     * Une réponse serveur ne doit pas écraser une modification locale pas
     * encore envoyée. On ignore donc l'entité distante si la ligne locale est
     * `PENDING` ou `FAILED`.
     */
    private suspend fun persistRemoteCycle(dto: CycleDto, persistDays: Boolean = true) {
        val existing = dao.getCycleById(dto.id)
        if (existing == null || existing.syncStatus == SyncStatus.SYNCED.name) {
            dao.insertCycle(dto.toEntity())
        }
        if (persistDays) dto.cycleDays.forEach { persistRemoteDay(it) }
    }

    private suspend fun persistRemoteDay(dto: CycleDayDto) {
        val existing = dao.getDayById(dto.id)
        if (existing == null || existing.syncStatus == SyncStatus.SYNCED.name) {
            dao.insertDay(dto.toEntity())
        }
    }

    private suspend fun loadActiveCycleFromRoom(): MenstrualCycle? {
        val cycle = dao.getActiveCycle(CycleStatus.ACTIVE) ?: return null
        return cycle.toDomain(dao.getDaysForCycle(cycle.id).map { it.toDomain() })
    }

    private suspend fun findCycle(id: String): CycleEntity? =
        dao.getCycleById(id) ?: dao.getCycleByRemoteId(id)

    private suspend fun findDay(id: String): DayEntity? =
        dao.getDayById(id) ?: dao.getDayByRemoteId(id)

    // --- Outbox (#6) ---

    private suspend fun cycleOperation(
        cycle: CycleEntity,
        payload: CycleSyncPayload,
        type: OutboxOperationType,
        now: Long
    ): OutboxEntity {
        val existing = dao.getOutboxForEntity(OutboxEntityType.CYCLE.name, cycle.id)
        return OutboxEntity(
            id = existing?.id ?: UUID.randomUUID().toString(),
            entityType = OutboxEntityType.CYCLE.name,
            entityId = cycle.id,
            operationType = type.name,
            payload = NetworkJson.encodeToString(payload),
            priority = PRIORITY_CYCLE,
            state = OutboxEntity.STATE_PENDING,
            attempts = 0,
            lastError = null,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
    }

    private suspend fun dayOperation(
        day: DayEntity,
        payload: DaySyncPayload,
        type: OutboxOperationType,
        now: Long
    ): OutboxEntity {
        val existing = dao.getOutboxForEntity(OutboxEntityType.DAY.name, day.id)
        return OutboxEntity(
            id = existing?.id ?: UUID.randomUUID().toString(),
            entityType = OutboxEntityType.DAY.name,
            entityId = day.id,
            operationType = type.name,
            payload = NetworkJson.encodeToString(payload),
            priority = PRIORITY_DAY,
            state = OutboxEntity.STATE_PENDING,
            attempts = 0,
            lastError = null,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
    }

    private fun DayEntity.payload(isNew: Boolean) = DaySyncPayload(
        date = date,
        flow = flow,
        painLevel = painLevel,
        mood = mood,
        temperature = temperature,
        weight = weight,
        medications = medications,
        notes = notes,
        isNew = isNew,
        remoteId = remoteId
    )

    private companion object {
        const val PRIORITY_CYCLE = 0
        const val PRIORITY_DAY = 1
    }

    // --- Repli local (prédiction et calendrier) ---

    private suspend fun persistCalendarMonth(month: String, days: List<CalendarDay>) {
        runCatching {
            dao.replaceCalendarMonth(month, days.map { it.toEntity(month) })
        }
    }

    /**
     * Replie le mois sur les données déjà présentes sur l'appareil : jours du
     * cycle actif (seuls les flux réels comptent, #11) et projection issue de
     * la prédiction en cache. Retourne `null` si aucune source locale n'existe.
     */
    private suspend fun buildLocalCalendar(month: String): List<CalendarDay>? {
        val active = dao.getActiveCycle(CycleStatus.ACTIVE)
        val activeDays = if (active != null) {
            dao.getActiveCycleDays(CycleStatus.ACTIVE)
        } else {
            emptyList()
        }
        val prediction = cachedPrediction()
        if (active == null && prediction == null) return null

        val byDate = linkedMapOf<String, CalendarDay>()

        prediction?.let { value ->
            datesForMonth(value.predictedPeriodStart, value.predictedPeriodEnd, month)
                .forEach { date ->
                    if (date !in byDate) {
                        byDate[date] = CalendarDay(
                            date = date,
                            type = CalendarDayType.PREDICTED_PERIOD,
                            source = "local",
                            isPeriod = true
                        )
                    }
                }
            if (value.predictedOvulation.startsWith("$month-")) {
                byDate[value.predictedOvulation] = CalendarDay(
                    date = value.predictedOvulation,
                    type = CalendarDayType.OVULATION,
                    source = "local",
                    isFertile = true,
                    isOvulation = true
                )
            }
            datesForMonth(value.fertilityStart, value.fertilityEnd, month)
                .forEach { date ->
                    if (date !in byDate) {
                        byDate[date] = CalendarDay(
                            date = date,
                            type = CalendarDayType.FERTILE,
                            source = "local",
                            isFertile = true
                        )
                    }
                }
        }

        activeDays
            .filter { it.date.startsWith("$month-") }
            .forEach { day ->
                val hasFlow = day.flow.isNotBlank() && day.flow != "NONE"
                byDate[day.date] = CalendarDay(
                    date = day.date,
                    type = if (hasFlow) CalendarDayType.ACTUAL_PERIOD else CalendarDayType.ACTUAL_LOGGED,
                    source = "local",
                    isPeriod = hasFlow,
                    cycleId = active?.id,
                    cycleDayId = day.id,
                    flow = day.flow
                )
            }

        val days = byDate.values.sortedBy { it.date }
        persistCalendarMonth(month, days)
        return days
    }

    private fun datesForMonth(start: String, end: String, month: String): List<String> {
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            isLenient = false
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        val startDate = runCatching { format.parse(start) }.getOrNull() ?: return emptyList()
        val endDate = runCatching { format.parse(end) }.getOrNull() ?: return emptyList()
        if (endDate.before(startDate)) return emptyList()

        val calendar = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            time = startDate
        }
        val dates = mutableListOf<String>()
        var guard = 0
        while (!calendar.time.after(endDate) && guard < 366) {
            val value = format.format(calendar.time)
            if (value.startsWith("$month-")) dates += value
            calendar.add(java.util.Calendar.DAY_OF_MONTH, 1)
            guard++
        }
        return dates
    }

    /**
     * Repli uniquement pour une panne réseau/serveur. Un 401/403/422 doit
     * remonter tel quel : masquer une erreur d'autorisation derrière un cache
     * donnerait une fausse impression de session valide.
     */
    private fun isOfflineFailure(failure: ApiException): Boolean =
        failure.error.kind in setOf(
            ApiErrorKind.NETWORK,
            ApiErrorKind.TIMEOUT,
            ApiErrorKind.SERVER
        )

    private suspend fun fallbackPrediction(failure: ApiException): Prediction? {
        if (!isOfflineFailure(failure)) return null
        return cachedPrediction() ?: computeLocalPrediction()
    }

    private suspend fun buildOfflineDashboard(): MenstrualDashboard? {
        val activeCycleEntity = dao.getActiveCycle(CycleStatus.ACTIVE)
        val activeCycle = activeCycleEntity?.let { cycle ->
            val days = dao.getActiveCycleDays(CycleStatus.ACTIVE)
            cycle.toDomain(days.map { it.toDomain() })
        }
        val completedCycles = dao.getCompletedCycles(CycleStatus.COMPLETED)
        if (activeCycle == null && completedCycles.isEmpty()) return null

        // Une prédiction synchronisée est plus fiable qu'un recalcul local :
        // on ne recalcule qu'en son absence.
        val prediction = cachedPrediction() ?: computeLocalPrediction()
        val stats = if (prediction != null) {
            MenstrualStats(
                completedCyclesCount = prediction.sampleSize,
                averageCycleLength = prediction.averageCycleLength,
                averagePeriodLength = prediction.averagePeriodLength,
                cycleVariation = prediction.cycleVariation
            )
        } else {
            computeLocalStats(completedCycles)
        }

        return MenstrualDashboard(
            activeCycle = activeCycle,
            predictions = prediction,
            stats = stats
        )
    }

    private suspend fun cachedPrediction(): Prediction? =
        runCatching { dao.getPrediction()?.toDomain() }.getOrNull()

    /**
     * Recalcule hors ligne à partir des cycles déjà synchronisés (#31), avec la
     * même formule que le back-end. Le résultat est persisté pour rester
     * disponible à la prochaine ouverture, et marqué [PredictionSource.LOCAL].
     */
    private suspend fun computeLocalPrediction(): Prediction? {
        val completed = dao.getCompletedCycles(CycleStatus.COMPLETED)
        if (completed.isEmpty()) return null

        val active = dao.getActiveCycle(CycleStatus.ACTIVE)
        val luteal = cachedPrediction()?.lutealPhaseLength
            ?: PredictionEngine.DEFAULT_LUTEAL_PHASE_LENGTH

        val prediction = PredictionEngine.predict(
            completedCycles = completed.map {
                CompletedCycleInput(
                    startDate = it.startDate,
                    cycleLength = it.cycleLength,
                    periodLength = it.periodLength
                )
            },
            referenceStartDate = active?.startDate,
            lutealPhaseLength = luteal,
            today = today()
        ) ?: return null

        persistPrediction(prediction)
        return prediction
    }

    private fun computeLocalStats(
        completedCycles: List<CycleEntity>
    ): MenstrualStats {
        if (completedCycles.isEmpty()) return MenstrualStats(0, 28, 5, 0)
        val lengths = completedCycles.mapNotNull { it.cycleLength }.filter { it > 0 }
        val periodLengths = completedCycles.mapNotNull { it.periodLength }.filter { it > 0 }
        return MenstrualStats(
            completedCyclesCount = completedCycles.size,
            averageCycleLength = if (lengths.isNotEmpty()) lengths.average().toInt() else 28,
            averagePeriodLength = if (periodLengths.isNotEmpty()) periodLengths.average().toInt() else 5,
            cycleVariation = if (lengths.size > 1) lengths.max() - lengths.min() else 0
        )
    }

    private suspend fun persistPrediction(prediction: Prediction) {
        // Le cache est un accélérateur, pas une condition de succès : une
        // écriture locale qui échoue ne doit pas casser l'écran.
        runCatching { dao.upsertPrediction(prediction.toEntity()) }
    }

    private suspend fun clearPredictionCache() {
        runCatching { dao.clearPrediction() }
    }

    private fun predictionsUnavailable(): ApiException = ApiException(
        ApiError(
            message = "Les prédictions ne sont pas encore disponibles.",
            kind = ApiErrorKind.SERVER
        )
    )

    private fun <T> missingLocal(message: String): Result<T> = Result.failure(
        ApiException(ApiError(message = message, kind = ApiErrorKind.NOT_FOUND))
    )

    private fun <T> validationFailure(message: String): Result<T> = Result.failure(
        ApiException(ApiError(message = message, kind = ApiErrorKind.VALIDATION))
    )

    private fun today(): String = todayProvider()
}
