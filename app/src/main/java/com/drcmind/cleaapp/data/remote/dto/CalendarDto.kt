package com.drcmind.cleaapp.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Réponse de `GET /api/calendar` (#11).
 *
 * `type` reste une chaîne : une valeur ajoutée côté back-end ne doit pas
 * casser le décodage. Le mapping domaine la ramène à `neutral`.
 */
@Serializable
data class CalendarDto(
    val month: String = "",
    val months: Int = 1,
    val days: List<CalendarDayDto> = emptyList(),
    @SerialName("predictions_used") val predictionsUsed: PredictionDto? = null
)

@Serializable
data class CalendarDayDto(
    val date: String = "",
    val type: String = "neutral",
    val source: String? = null,
    val period: Boolean = false,
    val fertile: Boolean = false,
    val ovulation: Boolean = false,
    @SerialName("cycle_id") val cycleId: String? = null,
    @SerialName("cycle_day_id") val cycleDayId: String? = null,
    val flow: String? = null
)
