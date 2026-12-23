package com.drcmind.cleaapp.domain.model

import java.text.SimpleDateFormat
import java.util.*

data class MenstrualCycle(
    val id: String,
    val startDate: String,
    val endDate: String?,
    val cycleLength: Int?,
    val periodLength: Int?,
    val status: String,
    val notes: String?,
    val cycleDays: List<CycleDay> = emptyList(),
    /** État de synchronisation local (#6). */
    val syncStatus: SyncStatus = SyncStatus.SYNCED
)

fun MenstrualCycle.getCurrentDay(): Int {
    return try {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val start = sdf.parse(startDate) ?: return 1
        val today = Date()
        val diff = today.time - start.time
        ((diff / (1000 * 60 * 60 * 24)).toInt() + 1).coerceAtLeast(1)
    } catch (e: Exception) { 1 }
}

data class CycleDay(
    val id: String,
    val date: String,
    val flow: String,
    val painLevel: Int?,
    val mood: String?,
    val temperature: Float?,
    val weight: Float?,
    val medications: String?,
    val notes: String?,
    val symptoms: List<Symptom> = emptyList(),
    /** État de synchronisation local (#6). */
    val syncStatus: SyncStatus = SyncStatus.SYNCED
)

data class Symptom(
    val id: String,
    val name: String,
    val slug: String,
    val description: String?,
    val icon: String?
)

/** Méthode de calcul renvoyée par l'API (`mean`, `median`, `median_robust`). */
enum class PredictionMethod(val wireName: String) {
    MEAN("mean"),
    MEDIAN("median"),
    MEDIAN_ROBUST("median_robust");

    companion object {
        fun fromWire(value: String?): PredictionMethod? =
            entries.firstOrNull { it.wireName == value }
    }
}

/**
 * Provenance d'une prédiction :
 * - [REMOTE] : calculée par le back-end et reçue à l'instant ;
 * - [CACHE] : dernière prédiction synchronisée, relue hors ligne ;
 * - [LOCAL] : recalculée sur l'appareil faute de réseau.
 */
enum class PredictionSource {
    REMOTE,
    CACHE,
    LOCAL
}

data class Prediction(
    val averageCycleLength: Int,
    val averagePeriodLength: Int,
    val cycleVariation: Int,
    val predictedPeriodStart: String,
    val predictedPeriodEnd: String,
    val predictedOvulation: String,
    val fertilityStart: String,
    val fertilityEnd: String,
    val confidence: Float,
    val medianCycleLength: Int? = null,
    val lutealPhaseLength: Int = 14,
    val method: PredictionMethod? = null,
    /** Nombre de cycles complets utilisés pour le calcul. */
    val sampleSize: Int = 0,
    /** Cycles atypiques écartés par le calcul robuste. */
    val outliersExcluded: Int = 0,
    val source: PredictionSource = PredictionSource.REMOTE,
    val calculatedAt: String? = null
)

/**
 * Explique, en une phrase, sur quoi repose l'estimation et ce qui la limite.
 * L'objectif (#31) est que l'incertitude soit visible, pas seulement un
 * pourcentage de confiance sans contexte.
 */
fun Prediction.uncertaintyNote(): String {
    val sample = when {
        sampleSize <= 0 -> "Estimation basée sur votre historique"
        sampleSize == 1 -> "Estimation basée sur 1 cycle : fiabilité limitée"
        sampleSize < 3 -> "Estimation basée sur $sampleSize cycles : fiabilité limitée"
        else -> "Estimation basée sur $sampleSize cycles"
    }
    val outliers = if (outliersExcluded > 0) {
        val plural = if (outliersExcluded > 1) "cycles atypiques écartés" else "cycle atypique écarté"
        " · $outliersExcluded $plural"
    } else {
        ""
    }
    val offline = when (source) {
        PredictionSource.REMOTE -> ""
        PredictionSource.CACHE -> " · dernière estimation synchronisée"
        PredictionSource.LOCAL -> " · calcul hors ligne"
    }
    return sample + outliers + offline
}

fun Prediction.getFertilityRange(): List<String> {
    val dates = mutableListOf<String>()
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    try {
        val start = sdf.parse(fertilityStart)
        val end = sdf.parse(fertilityEnd)
        if (start != null && end != null) {
            val cal = Calendar.getInstance()
            cal.time = start
            while (!cal.time.after(end)) {
                dates.add(sdf.format(cal.time))
                cal.add(Calendar.DATE, 1)
            }
        }
    } catch (e: Exception) {}
    return dates
}

data class MenstrualDashboard(
    val activeCycle: MenstrualCycle?,
    val predictions: Prediction?,
    val stats: MenstrualStats
)

fun MenstrualDashboard.getPhaseName(): String {
    val day = activeCycle?.getCurrentDay() ?: return "Analyse en cours"
    // Sans cycle complété, la moyenne est nulle côté API : on garde un repli lisible.
    val periodLength = stats.averagePeriodLength.takeIf { it > 0 } ?: 5
    val ovulationDay = predictions?.predictedOvulation?.let { predOvulation ->
        try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val start = sdf.parse(activeCycle?.startDate ?: "") ?: return "Phase Folliculaire"
            val ovulation = sdf.parse(predOvulation)
            if (ovulation != null) {
                val diff = (ovulation.time - start.time) / (1000 * 60 * 60 * 24)
                (diff + 1).toInt().coerceAtLeast(periodLength + 1)
            } else 14
        } catch (e: Exception) { 14 }
    } ?: 14
    return when {
        day <= periodLength -> "Phase Menstruelle"
        day < ovulationDay -> "Phase Folliculaire"
        day == ovulationDay -> "Phase d'Ovulation"
        else -> "Phase Lutéale"
    }
}

fun MenstrualDashboard.getPhaseDescription(): String = when (getPhaseName()) {
    "Phase Menstruelle" ->
        "Votre corps se renouvelle. Privilégiez le repos, la chaleur douce et une bonne hydratation."
    "Phase Folliculaire" ->
        "Votre énergie remonte progressivement. Un bon moment pour planifier et initier vos projets."
    "Phase d'Ovulation" ->
        "Votre énergie est généralement à son pic. Période de fertilité estimée élevée."
    "Phase Lutéale" ->
        "Ralentissez le rythme si besoin et écoutez vos ressentis avant les prochaines règles."
    else ->
        "Notez vos données quotidiennes pour affiner les estimations de votre cycle."
}

data class MenstrualStats(
    val completedCyclesCount: Int,
    val averageCycleLength: Int,
    val averagePeriodLength: Int,
    val cycleVariation: Int
)
