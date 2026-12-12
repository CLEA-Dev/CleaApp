package com.drcmind.cleaapp.data.remote.auth

import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.statement.request
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode

class BearerAuthConfig {
    /** Fournit le jeton Sanctum courant (null si l'utilisatrice n'est pas connectée). */
    var tokenProvider: TokenProvider = TokenProvider { null }

    /** Appelé quand l'API répond 401 alors qu'un jeton a bien été envoyé. */
    var onUnauthorized: suspend () -> Unit = {}

    /** Routes publiques : elles ne doivent jamais recevoir d'en-tête Authorization. */
    val publicPaths: MutableSet<String> = mutableSetOf(
        "sanctum/csrf-cookie",
        "sanctum/csrf-token",
        "api/login",
        "api/register"
    )
}

/**
 * Ajoute `Authorization: Bearer <jeton>` à tous les appels protégés.
 *
 * - une seule source de vérité : tout en-tête Authorization posé à la main est remplacé ;
 * - les routes publiques (login, register, CSRF) en sont toujours exemptées ;
 * - un 401 reçu avec un jeton déclenche [BearerAuthConfig.onUnauthorized] (session expirée).
 */
val BearerAuth = createClientPlugin("BearerAuth", ::BearerAuthConfig) {
    val tokenProvider = pluginConfig.tokenProvider
    val onUnauthorized = pluginConfig.onUnauthorized
    val publicPaths = pluginConfig.publicPaths.toSet()

    onRequest { request, _ ->
        request.headers.remove(HttpHeaders.Authorization)
        val path = request.url.encodedPathSegments.joinToString("/").trimStart('/')
        if (path !in publicPaths) {
            tokenProvider.currentToken()?.trim()?.takeIf { it.isNotEmpty() }?.let { token ->
                request.headers.append(HttpHeaders.Authorization, "Bearer $token")
            }
        }
    }

    onResponse { response ->
        val tokenWasSent = response.request.headers[HttpHeaders.Authorization] != null
        if (tokenWasSent && response.status == HttpStatusCode.Unauthorized) {
            onUnauthorized()
        }
    }
}
