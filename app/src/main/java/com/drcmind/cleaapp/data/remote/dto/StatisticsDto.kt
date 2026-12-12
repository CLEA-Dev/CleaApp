package com.drcmind.cleaapp.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Statistiques du dashboard.
 *
 * Pour une utilisatrice sans cycle complété, le back-end renvoie `null` pour
 * les moyennes et la variation. Ces champs sont donc nullables : sinon le
 * premier chargement du dashboard échoue à la désérialisation (#4).
 */
@Serializable
data class StatisticsDto(
    @SerialName("completed_cycles_count") val completedCyclesCount: Int = 0,
    @SerialName("average_cycle_length") val averageCycleLength: Int? = null,
    @SerialName("average_period_length") val averagePeriodLength: Int? = null,
    @SerialName("median_cycle_length") val medianCycleLength: Int? = null,
    val method: String? = null,
    @SerialName("cycle_variation") val cycleVariation: Int? = null
)
