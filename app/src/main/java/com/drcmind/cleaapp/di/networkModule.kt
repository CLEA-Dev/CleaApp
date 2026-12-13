package com.drcmind.cleaapp.di

import android.util.Log
import com.drcmind.cleaapp.BuildConfig
import com.drcmind.cleaapp.data.local.session.SessionCookieStorage
import com.drcmind.cleaapp.data.remote.ApiConfig
import com.drcmind.cleaapp.data.remote.NetworkJson
import com.drcmind.cleaapp.data.remote.auth.AuthSessionManager
import com.drcmind.cleaapp.data.remote.auth.BearerAuth
import com.drcmind.cleaapp.data.remote.auth.TokenProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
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

            install(Logging) {
                logger = object : Logger {
                    override fun log(message: String) {
                        Log.d("Ktor", message)
                    }
                }
                level = if (BuildConfig.DEBUG) LogLevel.HEADERS else LogLevel.NONE
                // Jamais de jeton ni de cookie en clair dans logcat.
                sanitizeHeader { header ->
                    header == HttpHeaders.Authorization || header == HttpHeaders.Cookie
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
