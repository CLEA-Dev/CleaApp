package com.drcmind.cleaapp.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Corps de requêtes typés pour le module cycle.
 *
 * On n'envoie jamais de `Map<String, Any?>` à Ktor : kotlinx.serialization ne
 * sait pas sérialiser `Any` sans sérialiseur contextuel, ce qui faisait échouer
 * l'enregistrement d'une journée au runtime. Les champs `null` sont omis du
 * JSON (`explicitNulls = false`), ce qui permet de ne modifier que les champs
 * réellement fournis sur un PUT.
 */

@Serializable
data class CreateCycleRequestDto(
    @SerialName("start_date") val startDate: String,
    val notes: String? = null
)

@Serializable
data class UpdateCycleRequestDto(
    @SerialName("start_date") val startDate: String? = null,
    @SerialName("end_date") val endDate: String? = null,
    @SerialName("cycle_length") val cycleLength: Int? = null,
    @SerialName("period_length") val periodLength: Int? = null,
    val status: String? = null,
    val notes: String? = null
)

@Serializable
data class CompleteCycleRequestDto(
    @SerialName("end_date") val endDate: String,
    @SerialName("cycle_length") val cycleLength: Int? = null,
    @SerialName("period_length") val periodLength: Int? = null
)

@Serializable
data class CycleDayRequestDto(
    val date: String? = null,
    val flow: String? = null,
    @SerialName("pain_level") val painLevel: Int? = null,
    val mood: String? = null,
    val temperature: Float? = null,
    val weight: Float? = null,
    val medications: String? = null,
    val notes: String? = null,
    @SerialName("symptom_ids") val symptomIds: List<String>? = null
)

@Serializable
data class SymptomSeverityDto(
    val id: String,
    val severity: Int = 1
)

@Serializable
data class AttachSymptomsRequestDto(
    val symptoms: List<SymptomSeverityDto>
)
