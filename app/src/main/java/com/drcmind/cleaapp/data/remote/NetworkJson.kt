package com.drcmind.cleaapp.data.remote

import kotlinx.serialization.json.Json

/**
 * Configuration JSON unique, partagée par le client Ktor et les tests de
 * contrat, pour éviter toute divergence entre production et fixtures.
 *
 * `coerceInputValues` est la ceinture de sécurité : un `null` renvoyé par
 * Laravel sur un champ non nullable reprend sa valeur par défaut au lieu de
 * faire échouer toute la réponse.
 */
val NetworkJson: Json = Json {
    prettyPrint = true
    isLenient = true
    ignoreUnknownKeys = true
    coerceInputValues = true
    // Sur un PUT partiel, les champs null ne doivent pas écraser une valeur
    // existante côté serveur : ils sont simplement omis du corps.
    explicitNulls = false
}
