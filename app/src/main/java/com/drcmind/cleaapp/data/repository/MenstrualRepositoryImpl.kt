package com.drcmind.cleaapp.data.repository

import com.drcmind.cleaapp.data.local.room.dao.MenstrualDao
import com.drcmind.cleaapp.data.mapper.toDomain
import com.drcmind.cleaapp.data.mapper.toEntity
import com.drcmind.cleaapp.data.model.CycleStatus
import com.drcmind.cleaapp.data.remote.ApiError
import com.drcmind.cleaapp.data.remote.ApiErrorKind
import com.drcmind.cleaapp.data.remote.ApiException
import com.drcmind.cleaapp.data.remote.api.MenstrualApiService
import com.drcmind.cleaapp.data.remote.dto.CycleDayRequestDto
import com.drcmind.cleaapp.data.remote.dto.UpdateCycleRequestDto
import com.drcmind.cleaapp.data.remote.toApiException
import com.drcmind.cleaapp.domain.model.*
import com.drcmind.cleaapp.domain.prediction.CompletedCycleInput
import com.drcmind.cleaapp.domain.prediction.PredictionEngine
import com.drcmind.cleaapp.domain.repository.MenstrualRepository
import kotlinx.coroutines.CancellationException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MenstrualRepositoryImpl(
    private val api: MenstrualApiService,
    private val dao: MenstrualDao,
    private val todayProvider: () -> String = {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }
) : MenstrualRepository {

    override suspend fun getCycles(): Result<List<MenstrualCycle>> = try {
        val remote = api.getCycles()
        dao.insertCycles(remote.map { it.toEntity() })
        Result.success(remote.map { it.toDomain() })
    } catch (e: Exception) {
        val failure = e.toApiException()
        val local = dao.getAllCycles()
        if (local.isNotEmpty()) Result.success(local.map { it.toDomain() }) else Result.failure(failure)
    }

    override suspend fun createCycle(startDate: String, notes: String?): Result<MenstrualCycle> = try {
        val cycle = api.createCycle(startDate, notes)
        dao.insertCycle(cycle.toEntity())
        Result.success(cycle.toDomain())
    } catch (e: Exception) {
        Result.failure(e.toApiException())
    }

    override suspend fun getCycle(id: String): Result<MenstrualCycle> = try {
        val dto = api.getCycle(id)
        dao.insertCycle(dto.toEntity())
        dao.insertDays(dto.cycleDays.map { it.toEntity() })
        Result.success(dto.toDomain())
    } catch (e: Exception) {
        val failure = e.toApiException()
        dao.getCycleById(id)?.let { local ->
            val days = dao.getDaysForCycle(id).map { it.toDomain() }
            Result.success(local.toDomain(days))
        } ?: Result.failure(failure)
    }

    override suspend fun updateCycle(id: String, startDate: String?, endDate: String?, cycleLength: Int?, periodLength: Int?, status: String?, notes: String?): Result<MenstrualCycle> = try {
        val updated = api.updateCycle(id, UpdateCycleRequestDto(
            startDate = startDate,
            endDate = endDate,
            cycleLength = cycleLength,
            periodLength = periodLength,
            status = status,
            notes = notes
        ))
        dao.insertCycle(updated.toEntity())
        Result.success(updated.toDomain())
    } catch (e: Exception) {
        Result.failure(e.toApiException())
    }

    override suspend fun deleteCycle(id: String): Result<Unit> = try {
        api.deleteCycle(id)
        dao.deleteCycle(id)
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e.toApiException())
    }

    override suspend fun completeCycle(id: String, endDate: String, cycleLength: Int, periodLength: Int): Result<MenstrualCycle> = try {
        val completed = api.completeCycle(id, endDate, cycleLength, periodLength)
        dao.insertCycle(completed.toEntity())
        Result.success(completed.toDomain())
    } catch (e: Exception) {
        Result.failure(e.toApiException())
    }

    override suspend fun getCycleDays(cycleId: String): Result<List<CycleDay>> = try {
        val remote = api.getCycleDays(cycleId)
        dao.insertDays(remote.map { it.toEntity() })
        Result.success(remote.map { it.toDomain() })
    } catch (e: Exception) {
        // Hors ligne : les jours déjà synchronisés restent consultables.
        Result.success(dao.getDaysForCycle(cycleId).map { it.toDomain() })
    }

    override suspend fun addCycleDay(cycleId: String, date: String, flow: String, painLevel: Int?, mood: String?, temperature: Float?, weight: Float?, medications: String?, notes: String?, symptomIds: List<String>?): Result<CycleDay> = try {
        val day = api.addCycleDay(cycleId, CycleDayRequestDto(
            date = date,
            flow = flow,
            painLevel = painLevel,
            mood = mood,
            temperature = temperature,
            weight = weight,
            medications = medications,
            notes = notes,
            symptomIds = symptomIds
        ))
        dao.insertDay(day.toEntity())
        Result.success(day.toDomain())
    } catch (e: Exception) {
        Result.failure(e.toApiException())
    }

    override suspend fun updateCycleDay(cycleId: String, dayId: String, flow: String?, painLevel: Int?, mood: String?, temperature: Float?, weight: Float?, medications: String?, notes: String?): Result<CycleDay> = try {
        val updated = api.updateCycleDay(cycleId, dayId, CycleDayRequestDto(
            flow = flow,
            painLevel = painLevel,
            mood = mood,
            temperature = temperature,
            weight = weight,
            medications = medications,
            notes = notes
        ))
        dao.insertDay(updated.toEntity())
        Result.success(updated.toDomain())
    } catch (e: Exception) {
        Result.failure(e.toApiException())
    }

    override suspend fun deleteCycleDay(cycleId: String, dayId: String): Result<Unit> = try {
        api.deleteCycleDay(cycleId, dayId)
        dao.deleteDay(dayId)
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e.toApiException())
    }

    override suspend fun attachSymptomsToDay(cycleId: String, dayId: String, symptoms: List<Pair<String, Int>>): Result<Unit> = try {
        api.attachSymptomsToDay(cycleId, dayId, symptoms)
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e.toApiException())
    }

    override suspend fun getSymptoms(): Result<List<Symptom>> = try {
        val remote = api.getSymptoms()
        dao.insertSymptoms(remote.map { it.toEntity() })
        Result.success(remote.map { it.toDomain() })
    } catch (e: Exception) {
        Result.success(dao.getAllSymptoms().map { it.toDomain() })
    }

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
            remote.activeCycle?.let { dao.insertCycle(it.toEntity()) }
            remote.activeCycle?.cycleDays?.map { it.toEntity() }?.let { dao.insertDays(it) }
            val dashboard = remote.toDomain()
            dashboard.predictions?.let { persistPrediction(it) } ?: clearPredictionCache()
            Result.success(dashboard)
        } catch (e: Exception) {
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
        completedCycles: List<com.drcmind.cleaapp.data.local.room.entity.CycleEntity>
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

    private fun today(): String = todayProvider()
}
