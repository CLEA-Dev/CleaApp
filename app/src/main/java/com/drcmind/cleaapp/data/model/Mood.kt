package com.drcmind.cleaapp.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Humeur d'une journée, alignée sur l'enum back-end `Mood.php`.
 *
 * La valeur neutre s'appelle `NORMAL` côté API (et non `NEUTRAL`) : c'est la
 * seule orthographe acceptée en écriture et renvoyée en lecture (#4).
 */
@Serializable
enum class Mood {
    @SerialName("VERY_GOOD") VERY_GOOD,
    @SerialName("GOOD") GOOD,
    @SerialName("NORMAL") NORMAL,
    @SerialName("BAD") BAD,
    @SerialName("VERY_BAD") VERY_BAD
}
