package com.drcmind.cleaapp.data.mapper

import com.drcmind.cleaapp.data.local.room.entity.CalendarDayEntity
import com.drcmind.cleaapp.data.local.room.entity.CycleEntity
import com.drcmind.cleaapp.data.local.room.entity.DayEntity
import com.drcmind.cleaapp.data.local.room.entity.PredictionEntity
import com.drcmind.cleaapp.data.local.room.entity.SymptomEntity
import com.drcmind.cleaapp.data.remote.dto.*
import com.drcmind.cleaapp.domain.model.*

// --- DTO to Domain ---

fun CycleDto.toDomain(): MenstrualCycle {
    return MenstrualCycle(
        id = id,
        startDate = startDate,
        endDate = endDate,
        cycleLength = cycleLength,
        periodLength = periodLength,
        status = status.name,
        notes = notes,
        cycleDays = cycleDays.map { it.toDomain() }
    )
}

fun CycleDayDto.toDomain(): CycleDay {
    return CycleDay(
        id = id,
        date = date,
        flow = flow.name,
        painLevel = painLevel,
        mood = mood?.name,
        temperature = temperature,
        weight = weight,
        medications = medications,
        notes = notes,
        symptoms = symptoms.map { it.toDomain() }
    )
}

fun SymptomDto.toDomain(): Symptom {
    return Symptom(
        id = id,
        name = name,
        slug = slug,
        description = description,
        icon = icon
    )
}

/**
 * Convertit une prédiction API, ou `null` si elle n'est pas exploitable.
 *
 * Le back-end peut renvoyer un objet `predictions` dont les dates sont `null`
 * (prédiction vide persistée après suppression du dernier cycle). Dans ce cas
 * l'UI doit se comporter comme « pas de prédiction » plutôt que d'afficher une
 * date vide.
 */
fun PredictionDto.toDomain(): Prediction? {
    val periodStart = predictedPeriodStart ?: return null
    val periodEnd = predictedPeriodEnd ?: return null
    val ovulation = predictedOvulation ?: return null
    return Prediction(
        averageCycleLength = averageCycleLength ?: 0,
        averagePeriodLength = averagePeriodLength ?: 0,
        cycleVariation = cycleVariation ?: 0,
        predictedPeriodStart = periodStart,
        predictedPeriodEnd = periodEnd,
        predictedOvulation = ovulation,
        fertilityStart = fertilityStart ?: "",
        fertilityEnd = fertilityEnd ?: "",
        confidence = confidence ?: 0f,
        medianCycleLength = medianCycleLength,
        lutealPhaseLength = lutealPhaseLength ?: 14,
        method = PredictionMethod.fromWire(method),
        source = PredictionSource.REMOTE,
        calculatedAt = calculatedAt
    )
}

fun StatisticsDto.toDomain(): MenstrualStats {
    return MenstrualStats(
        completedCyclesCount = completedCyclesCount,
        // Moyennes nullables pour un compte sans cycle complété (#4).
        averageCycleLength = averageCycleLength ?: 0,
        averagePeriodLength = averagePeriodLength ?: 0,
        cycleVariation = cycleVariation ?: 0
    )
}

fun DashboardDto.toDomain(): MenstrualDashboard {
    val stats = statistics?.toDomain() ?: MenstrualStats(0, 0, 0, 0)
    val prediction = predictions?.toDomain()?.copy(
        // Le dashboard ne détaille pas l'échantillon : le compteur de cycles
        // complétés est la meilleure approximation disponible.
        sampleSize = stats.completedCyclesCount
    )
    return MenstrualDashboard(
        activeCycle = activeCycle?.toDomain(),
        predictions = prediction,
        stats = stats
    )
}

// --- DTO to Entity ---

fun CycleDto.toEntity(): CycleEntity {
    return CycleEntity(
        id = id,
        startDate = startDate,
        endDate = endDate,
        cycleLength = cycleLength,
        periodLength = periodLength,
        status = status.name,
        notes = notes,
        remoteId = id,
        syncStatus = SyncStatus.SYNCED.name,
        updatedAt = 0L
    )
}

fun CycleDayDto.toEntity(): DayEntity {
    return DayEntity(
        id = id,
        cycleId = cycleId,
        date = date,
        flow = flow.name,
        painLevel = painLevel,
        mood = mood?.name,
        temperature = temperature,
        weight = weight,
        medications = medications,
        notes = notes,
        remoteId = id,
        syncStatus = SyncStatus.SYNCED.name,
        updatedAt = 0L
    )
}

fun SymptomDto.toEntity(): SymptomEntity {
    return SymptomEntity(
        id = id,
        name = name,
        slug = slug,
        description = description,
        icon = icon
    )
}

// --- Entity to Domain ---

fun CycleEntity.toDomain(days: List<CycleDay> = emptyList()): MenstrualCycle {
    return MenstrualCycle(
        id = id,
        startDate = startDate,
        endDate = endDate,
        cycleLength = cycleLength,
        periodLength = periodLength,
        status = status,
        notes = notes,
        cycleDays = days,
        syncStatus = SyncStatus.fromWire(syncStatus)
    )
}

fun DayEntity.toDomain(symptoms: List<Symptom> = emptyList()): CycleDay {
    return CycleDay(
        id = id,
        date = date,
        flow = flow,
        painLevel = painLevel,
        mood = mood,
        temperature = temperature,
        weight = weight,
        medications = medications,
        notes = notes,
        symptoms = symptoms,
        syncStatus = SyncStatus.fromWire(syncStatus)
    )
}

fun SymptomEntity.toDomain(): Symptom {
    return Symptom(
        id = id,
        name = name,
        slug = slug,
        description = description,
        icon = icon
    )
}

// --- Prediction cache (#31) ---

/**
 * Relit le cache en distinguant l'origine : une prédiction calculée par l'API
 * puis relue devient [PredictionSource.CACHE] ; une estimation produite sur
 * l'appareil reste [PredictionSource.LOCAL] pour que l'UI l'annonce.
 */
fun PredictionEntity.toDomain(): Prediction {
    return Prediction(
        averageCycleLength = averageCycleLength,
        averagePeriodLength = averagePeriodLength,
        cycleVariation = cycleVariation,
        predictedPeriodStart = predictedPeriodStart,
        predictedPeriodEnd = predictedPeriodEnd,
        predictedOvulation = predictedOvulation,
        fertilityStart = fertilityStart,
        fertilityEnd = fertilityEnd,
        confidence = confidence,
        medianCycleLength = medianCycleLength,
        lutealPhaseLength = lutealPhaseLength,
        method = PredictionMethod.fromWire(method),
        sampleSize = sampleSize,
        outliersExcluded = outliersExcluded,
        source = if (source == PredictionSource.LOCAL.name) {
            PredictionSource.LOCAL
        } else {
            PredictionSource.CACHE
        },
        calculatedAt = calculatedAt
    )
}

fun Prediction.toEntity(now: Long = System.currentTimeMillis()): PredictionEntity {
    return PredictionEntity(
        averageCycleLength = averageCycleLength,
        averagePeriodLength = averagePeriodLength,
        medianCycleLength = medianCycleLength,
        lutealPhaseLength = lutealPhaseLength,
        method = method?.wireName,
        cycleVariation = cycleVariation,
        predictedPeriodStart = predictedPeriodStart,
        predictedPeriodEnd = predictedPeriodEnd,
        predictedOvulation = predictedOvulation,
        fertilityStart = fertilityStart,
        fertilityEnd = fertilityEnd,
        confidence = confidence,
        sampleSize = sampleSize,
        outliersExcluded = outliersExcluded,
        // On ne persiste jamais CACHE : c'est un état de lecture.
        source = if (source == PredictionSource.LOCAL) {
            PredictionSource.LOCAL.name
        } else {
            PredictionSource.REMOTE.name
        },
        calculatedAt = calculatedAt,
        updatedAt = now
    )
}

// --- Calendar cache (#11) ---

fun CalendarDayDto.toDomain(): CalendarDay {
    return CalendarDay(
        date = date,
        type = CalendarDayType.fromWire(type),
        source = source,
        isPeriod = period,
        isFertile = fertile,
        isOvulation = ovulation,
        cycleId = cycleId,
        cycleDayId = cycleDayId,
        flow = flow
    )
}

fun CalendarDayEntity.toDomain(): CalendarDay {
    return CalendarDay(
        date = date,
        type = CalendarDayType.fromWire(type),
        source = source,
        isPeriod = period,
        isFertile = fertile,
        isOvulation = ovulation,
        cycleId = cycleId,
        cycleDayId = cycleDayId,
        flow = flow
    )
}

/**
 * Le mois est déduit de la date (`yyyy-MM`). Une date malformée est conservée
 * telle quelle mais rattachée au mois fourni par l'appelant, afin de ne jamais
 * perdre une entrée à cause d'un caractère inattendu.
 */
fun CalendarDay.toEntity(
    month: String,
    now: Long = System.currentTimeMillis()
): CalendarDayEntity {
    val derivedMonth = date.take(7).takeIf { MONTH_PREFIX.matches(it) } ?: month
    return CalendarDayEntity(
        date = date,
        month = derivedMonth,
        type = type.wireName,
        source = source,
        period = isPeriod,
        fertile = isFertile,
        ovulation = isOvulation,
        cycleId = cycleId,
        cycleDayId = cycleDayId,
        flow = flow,
        updatedAt = now
    )
}

/** Préfixe `yyyy-MM` d'une date ISO, utilisé pour rattacher un jour à son mois. */
private val MONTH_PREFIX = Regex("""\d{4}-(0[1-9]|1[0-2])""")
