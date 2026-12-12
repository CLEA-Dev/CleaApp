package com.drcmind.cleaapp.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Réponse de `GET /api/dashboard/cycle`.
 *
 * Les trois blocs sont nullables : un compte neuf n'a ni cycle actif ni
 * prédiction, et le back-end peut omettre des clés selon l'état des données.
 */
@Serializable
data class DashboardDto(
    @SerialName("active_cycle") val activeCycle: CycleDto? = null,
    val predictions: PredictionDto? = null,
    val statistics: StatisticsDto? = null
)
