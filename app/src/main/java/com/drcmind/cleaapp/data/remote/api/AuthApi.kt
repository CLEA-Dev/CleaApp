package com.drcmind.cleaapp.data.remote.api

import com.drcmind.cleaapp.data.remote.ApiConfig
import com.drcmind.cleaapp.data.remote.dto.LoginRequestDto
import com.drcmind.cleaapp.data.remote.dto.RegisterRequestDto
import com.drcmind.cleaapp.data.remote.dto.UpdatePasswordRequestDto
import com.drcmind.cleaapp.data.remote.dto.UpdateProfileRequestDto
import io.ktor.client.HttpClient
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.get
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.contentType

/**
 * Authentification et gestion de compte.
 *
 * L'API est utilisée en mode **Bearer token** (Sanctum) : aucun CSRF n'est
 * nécessaire sur les routes `api/` (le CSRF ne concerne que l'auth par
 * cookie). L'ancien appel `/sanctum/csrf-token` n'existe d'ailleurs pas côté
 * Laravel et est supprimé (#4).
 *
 * Plus aucun en-tête `Authorization` n'est posé ici : le plugin
 * [com.drcmind.cleaapp.data.remote.auth.BearerAuth] l'ajoute à tous les appels
 * protégés (source unique de vérité).
 */
class AuthApi(
    private val client: HttpClient,
    private val baseUrl: String = ApiConfig.BASE_URL
) {

    suspend fun login(request: LoginRequestDto): HttpResponse {
        return client.post("$baseUrl/api/login") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    suspend fun register(request: RegisterRequestDto): HttpResponse {
        return client.post("$baseUrl/api/register") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    suspend fun getUser(): HttpResponse {
        return client.get("$baseUrl/api/user")
    }

    suspend fun updateProfile(request: UpdateProfileRequestDto): HttpResponse {
        return client.patch("$baseUrl/api/user") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    /** `PUT /api/user/password` — le back-end expose PUT, pas PATCH (405 sinon). */
    suspend fun updatePassword(request: UpdatePasswordRequestDto): HttpResponse {
        return client.put("$baseUrl/api/user/password") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    suspend fun logout(): HttpResponse {
        return client.post("$baseUrl/api/logout")
    }
}
