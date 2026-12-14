package com.drcmind.cleaapp.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Prédictions renvoyées par `GET /api/predictions` et `GET /api/dashboard/cycle`.
 *
 * Tous les champs calculés sont nullables : après la suppression du dernier
 * cycle, le back-end persiste une prédiction vide (`predictions` non nul mais
 * dates `null`). `confidence` est exprimée sur une échelle **0–100** par l'API.
 */
@Serializable
data class PredictionDto(
    @SerialName("average_cycle_length") val averageCycleLength: Int? = null,
    @SerialName("average_period_length") val averagePeriodLength: Int? = null,
    @SerialName("median_cycle_length") val medianCycleLength: Int? = null,
    @SerialName("luteal_phase_length") val lutealPhaseLength: Int? = null,
    val method: String? = null,
    @SerialName("cycle_variation") val cycleVariation: Int? = null,
    @SerialName("predicted_period_start") val predictedPeriodStart: String? = null,
    @SerialName("predicted_period_end") val predictedPeriodEnd: String? = null,
    @SerialName("predicted_ovulation") val predictedOvulation: String? = null,
    @SerialName("fertility_start") val fertilityStart: String? = null,
    @SerialName("fertility_end") val fertilityEnd: String? = null,
    val confidence: Float? = null,
    @SerialName("calculated_at") val calculatedAt: String? = null
)
