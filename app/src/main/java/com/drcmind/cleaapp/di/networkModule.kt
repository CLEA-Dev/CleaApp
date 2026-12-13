package com.drcmind.cleaapp.di

import android.util.Log
import com.drcmind.cleaapp.BuildConfig
import com.drcmind.cleaapp.data.local.session.SessionCookieStorage
import com.drcmind.cleaapp.data.remote.ApiConfig
import com.drcmind.cleaapp.data.remote.NetworkJson
import com.drcmind.cleaapp.data.remote.SensitiveHeaders
import com.drcmind.cleaapp.data.remote.auth.AuthSessionManager
import com.drcmind.cleaapp.data.remote.auth.BearerAuth
import com.drcmind.cleaapp.data.remote.auth.TokenProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.serialization.kotlinx.json.json
import org.koin.dsl.module

val networkModule = module {
    // Stockage de cookies partagé : le client Ktor y écrit, et #15 le vide à la
    // déconnexion (un cookie de session ne doit pas survivre au changement de compte).
    single { SessionCookieStorage() }

    single {
        val tokenProvider = get<TokenProvider>()
        val sessionManager = get<AuthSessionManager>()
        val cookiesStorage = get<SessionCookieStorage>()

        HttpClient(Android) {
            expectSuccess = false

            install(ContentNegotiation) {
                json(NetworkJson)
            }

            // Sans timeout explicite, une requête peut rester bloquée très
            // longtemps sur un réseau mobile dégradé (#14).
            install(HttpTimeout) {
                connectTimeoutMillis = CONNECT_TIMEOUT_MS
                requestTimeoutMillis = REQUEST_TIMEOUT_MS
                socketTimeoutMillis = SOCKET_TIMEOUT_MS
            }

            // Logs de debug uniquement : en release, aucun passage réseau n'est
            // écrit dans logcat. Les en-têtes sensibles sont masqués même en debug.
            if (BuildConfig.DEBUG) {
                install(Logging) {
                    logger = object : Logger {
                        override fun log(message: String) {
                            Log.d("Ktor", message)
                        }
                    }
                    level = LogLevel.HEADERS
                    sanitizeHeader { header -> SensitiveHeaders.isSensitive(header) }
                }
            }

            install(HttpCookies) {
                storage = cookiesStorage
            }

            install(BearerAuth) {
                this.tokenProvider = tokenProvider
                onUnauthorized = { sessionManager.onUnauthorized() }
            }

            defaultRequest {
                url("${ApiConfig.BASE_URL}/")
                header("Accept", "application/json")
                header("Content-Type", "application/json")
            }
        }
    }
}

// Valeurs alignées sur un usage mobile : assez larges pour un réseau lent,
// assez courtes pour ne pas laisser l'UI bloquée indéfiniment.
private const val CONNECT_TIMEOUT_MS = 15_000L
private const val REQUEST_TIMEOUT_MS = 30_000L
private const val SOCKET_TIMEOUT_MS = 30_000L
