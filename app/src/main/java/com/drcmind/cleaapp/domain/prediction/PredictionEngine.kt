package com.drcmind.cleaapp.domain.prediction

import com.drcmind.cleaapp.domain.model.Prediction
import com.drcmind.cleaapp.domain.model.PredictionMethod
import com.drcmind.cleaapp.domain.model.PredictionSource
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Cycle complété fourni au moteur. Seuls les champs nécessaires au calcul sont
 * exposés : le moteur reste indépendant de Room et de l'API.
 */
data class CompletedCycleInput(
    val startDate: String,
    val cycleLength: Int?,
    val periodLength: Int?
)

/**
 * Moteur de prédiction de domaine (#31), aligné sur la formule documentée du
 * back-end (`docs` API, §4.1) :
 *
 * - moins de 3 cycles : moyenne ;
 * - 3 cycles ou plus : médiane ;
 * - valeurs aberrantes exclues par l'écart interquartile (IQR × 1,5) :
 *   méthode `median_robust` ;
 * - prochaine date = début de référence + longueur de cycle retenue ;
 * - ovulation = prochaine date − phase lutéale (14 par défaut) ;
 * - fenêtre fertile = ovulation − 5 jours … ovulation + 1 jour ;
 * - confiance 0–100 avec malus pour petit échantillon, variation et outliers.
 *
 * Le moteur est pur (aucun accès réseau/disque) et reçoit `today` pour rester
 * testable. La date de référence est le début du cycle actif s'il existe, sinon
 * le début du dernier cycle complété.
 */
object PredictionEngine {

    const val DEFAULT_LUTEAL_PHASE_LENGTH = 14
    private const val DEFAULT_PERIOD_LENGTH = 5
    private const val MIN_CYCLE_LENGTH = 15
    private const val MAX_CYCLE_LENGTH = 60
    private const val MIN_PERIOD_LENGTH = 1
    private const val MAX_PERIOD_LENGTH = 15
    private const val FERTILITY_DAYS_BEFORE_OVULATION = 5
    private const val FERTILITY_DAYS_AFTER_OVULATION = 1

    fun predict(
        completedCycles: List<CompletedCycleInput>,
        referenceStartDate: String? = null,
        lutealPhaseLength: Int = DEFAULT_LUTEAL_PHASE_LENGTH,
        today: String? = null
    ): Prediction? {
        val validLengths = completedCycles
            .mapNotNull { it.cycleLength }
            .filter { it in MIN_CYCLE_LENGTH..MAX_CYCLE_LENGTH }

        if (validLengths.isEmpty()) return null

        val sorted = validLengths.sorted()
        val (included, excludedCount) = excludeOutliers(sorted)
        val method = when {
            sorted.size < 3 -> PredictionMethod.MEAN
            excludedCount > 0 -> PredictionMethod.MEDIAN_ROBUST
            else -> PredictionMethod.MEDIAN
        }

        val referenceLength = if (method == PredictionMethod.MEAN) {
            included.average().roundToInt()
        } else {
            median(included)
        }.coerceIn(MIN_CYCLE_LENGTH, MAX_CYCLE_LENGTH)

        val baseStart = parseIso(referenceStartDate)
            ?: completedCycles.maxByOrNull { it.startDate }?.startDate?.let(::parseIso)
            ?: return null

        val safeLuteal = lutealPhaseLength.coerceIn(10, 16)
        val periodLength = completedCycles
            .mapNotNull { it.periodLength }
            .filter { it in MIN_PERIOD_LENGTH..MAX_PERIOD_LENGTH }
            .takeIf { it.isNotEmpty() }
            ?.average()
            ?.roundToInt()
            ?: DEFAULT_PERIOD_LENGTH

        // Si le cycle de référence est ancien, on avance jusqu'à la prochaine
        // occurrence future au lieu d'afficher une date passée.
        var nextStart = addDays(baseStart, referenceLength)
        val todayDate = parseIso(today)
        if (todayDate != null) {
            var guard = 0
            while (nextStart.before(todayDate) && guard < MAX_ROLL_FORWARD) {
                nextStart = addDays(nextStart, referenceLength)
                guard++
            }
        }

        val periodEnd = addDays(nextStart, (periodLength - 1).coerceAtLeast(0))
        val ovulation = addDays(nextStart, -safeLuteal)
        val fertilityStart = addDays(ovulation, -FERTILITY_DAYS_BEFORE_OVULATION)
        val fertilityEnd = addDays(ovulation, FERTILITY_DAYS_AFTER_OVULATION)

        val averageCycleLength = included.average().roundToInt()
        val medianCycleLength = median(included)
        val variation = if (included.size <= 1) {
            0
        } else {
            included.maxOf { abs(it - referenceLength) }
        }

        return Prediction(
            averageCycleLength = averageCycleLength,
            averagePeriodLength = periodLength,
            cycleVariation = variation,
            predictedPeriodStart = format(nextStart),
            predictedPeriodEnd = format(periodEnd),
            predictedOvulation = format(ovulation),
            fertilityStart = format(fertilityStart),
            fertilityEnd = format(fertilityEnd),
            confidence = confidence(
                sampleSize = sorted.size,
                variation = variation,
                outliersExcluded = excludedCount
            ),
            medianCycleLength = medianCycleLength,
            lutealPhaseLength = safeLuteal,
            method = method,
            sampleSize = sorted.size,
            outliersExcluded = excludedCount,
            source = PredictionSource.LOCAL
        )
    }

    /**
     * IQR × 1,5 sur les longueurs triées. Avec moins de 3 cycles, l'échantillon
     * est trop petit pour juger un outlier : tout est conservé.
     */
    private fun excludeOutliers(sorted: List<Int>): Pair<List<Int>, Int> {
        if (sorted.size < 3) return sorted to 0

        val q1 = percentile(sorted, 0.25)
        val q3 = percentile(sorted, 0.75)
        val iqr = q3 - q1
        val lowerBound = q1 - 1.5 * iqr
        val upperBound = q3 + 1.5 * iqr

        val included = sorted.filter { it >= lowerBound && it <= upperBound }
        return if (included.isEmpty()) {
            sorted to 0
        } else {
            included to (sorted.size - included.size)
        }
    }

    private fun percentile(sorted: List<Int>, percentile: Double): Double {
        val index = (sorted.size - 1) * percentile
        val lower = floor(index).toInt()
        val upper = ceil(index).toInt()
        if (lower == upper) return sorted[lower].toDouble()
        val weight = index - lower
        return sorted[lower] * (1 - weight) + sorted[upper] * weight
    }

    private fun median(values: List<Int>): Int =
        percentile(values.sorted(), 0.5).roundToInt()

    private fun confidence(
        sampleSize: Int,
        variation: Int,
        outliersExcluded: Int
    ): Float {
        val samplePenalty = when {
            sampleSize <= 1 -> 35f
            sampleSize == 2 -> 20f
            sampleSize <= 5 -> 8f
            else -> 0f
        }
        val variationPenalty = (variation * 5).coerceAtMost(30).toFloat()
        // Malus documenté par l'API quand des cycles atypiques sont écartés.
        val outlierPenalty = if (outliersExcluded > 0) 10f else 0f

        val raw = (100f - samplePenalty - variationPenalty - outlierPenalty)
            .coerceIn(0f, 100f)
        return (raw * 10).roundToInt() / 10f
    }

    private fun parseIso(value: String?): Date? {
        if (value.isNullOrBlank()) return null
        return runCatching { isoFormat().parse(value) }.getOrNull()
    }

    private fun format(date: Date): String = isoFormat().format(date)

    private fun addDays(date: Date, days: Int): Date {
        val calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        calendar.time = date
        calendar.add(Calendar.DAY_OF_MONTH, days)
        return calendar.time
    }

    private fun isoFormat(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("UTC")
        }

    private const val MAX_ROLL_FORWARD = 60
}
