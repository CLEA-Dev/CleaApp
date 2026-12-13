package com.drcmind.cleaapp.data.repository

import com.drcmind.cleaapp.data.local.datastore.AuthDataStore
import com.drcmind.cleaapp.data.local.session.SessionPurger
import com.drcmind.cleaapp.data.remote.api.AuthApi
import com.drcmind.cleaapp.data.remote.dto.*
import com.drcmind.cleaapp.domain.model.AuthResult
import com.drcmind.cleaapp.domain.model.User
import com.drcmind.cleaapp.domain.repository.AuthRepository
import io.ktor.client.call.body
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class AuthRepositoryImpl(
    private val api: AuthApi,
    private val dataStore: AuthDataStore,
    private val sessionPurger: SessionPurger
) : AuthRepository {

    override suspend fun login(email: String, password: String): AuthResult<Unit> {
        return try {
            val response = api.login(LoginRequestDto(email, password))

            if (response.status == HttpStatusCode.OK) {
                val authResponse = response.body<AuthResponseDto>()
                if (authResponse.accessToken != null) {
                    dataStore.saveToken(authResponse.accessToken)
                    authResponse.user?.let { dataStore.saveUser(it.name, it.email) }
                    AuthResult.Success(Unit)
                } else {
                    AuthResult.Error("Échec : Jeton d'accès manquant.")
                }
            } else {
                handleResponseError(response)
            }
        } catch (e: Exception) {
            AuthResult.Error("Erreur de connexion : ${e.message}")
        }
    }

    override suspend fun register(name: String, email: String, password: String, passwordConfirmation: String): AuthResult<Unit> {
        return try {
            val response = api.register(RegisterRequestDto(name = name, email = email, password = password, passwordConfirmation = passwordConfirmation))
            if (response.status == HttpStatusCode.OK || response.status == HttpStatusCode.Created) {
                val authResponse = response.body<AuthResponseDto>()
                if (authResponse.accessToken != null) {
                    dataStore.saveToken(authResponse.accessToken)
                }
                dataStore.saveUser(name, email)
                AuthResult.Success(Unit)
            } else {
                handleResponseError(response)
            }
        } catch (e: Exception) {
            AuthResult.Error("Erreur lors de l'inscription.")
        }
    }

    override suspend fun getUser(): AuthResult<User> {
        val cached = cachedUser()
        return try {
            val response = api.getUser()
            if (response.status == HttpStatusCode.OK) {
                val userDto = response.body<UserDto>()
                dataStore.saveUser(userDto.name, userDto.email)
                AuthResult.Success(userDto.toDomain())
            } else if (response.status == HttpStatusCode.Unauthorized) {
                // Le BearerAuth a déjà purgé la session : on ne masque pas l'expiration
                // derrière un profil en cache.
                AuthResult.Error("Session expirée. Veuillez vous reconnecter.")
            } else {
                cached?.let { AuthResult.Success(it) } ?: AuthResult.Error("Impossible de charger le profil.")
            }
        } catch (e: Exception) {
            cached?.let { AuthResult.Success(it) } ?: AuthResult.Error("Session expirée ou erreur réseau.")
        }
    }

    /**
     * Déconnexion locale garantie, même si le serveur est injoignable ou
     * répond une erreur : le jeton, les cookies et les données de santé locales
     * sont purgés dans tous les cas (#15).
     */
    override suspend fun logout(): AuthResult<Unit> {
        runCatching { api.logout() }
        sessionPurger.purge()
        return AuthResult.Success(Unit)
    }

    override suspend fun updateProfile(name: String, email: String): AuthResult<Unit> {
        return try {
            val response = api.updateProfile(UpdateProfileRequestDto(name, email))
            if (response.status == HttpStatusCode.OK) {
                dataStore.saveUser(name, email)
                AuthResult.Success(Unit)
            } else {
                handleResponseError(response)
            }
        } catch (e: Exception) {
            AuthResult.Error("Mise à jour impossible.")
        }
    }

    override suspend fun updatePassword(currentPassword: String, newPassword: String, newPasswordConfirmation: String): AuthResult<Unit> {
        return try {
            val response = api.updatePassword(UpdatePasswordRequestDto(currentPassword, newPassword, newPasswordConfirmation))
            if (response.status == HttpStatusCode.OK) {
                AuthResult.Success(Unit)
            } else {
                handleResponseError(response)
            }
        } catch (e: Exception) {
            AuthResult.Error("Échec du changement de mot de passe.")
        }
    }

    override suspend fun isLoggedIn(): Boolean = dataStore.authToken.firstOrNull() != null

    private suspend fun cachedUser(): User? {
        val name = dataStore.userName.firstOrNull()
        val email = dataStore.userEmail.firstOrNull()
        return if (!name.isNullOrBlank() && !email.isNullOrBlank()) {
            User(name = name, email = email)
        } else {
            null
        }
    }

    private fun UserDto.toDomain(): User = User(
        id = id,
        name = name,
        email = email,
        role = role
    )

    private suspend fun handleResponseError(response: HttpResponse): AuthResult.Error {
        val body = try { response.bodyAsText() } catch (e: Exception) { "" }
        return try {
            val json = Json.parseToJsonElement(body).jsonObject
            val errorsObject = json["errors"]?.jsonObject ?: json
            val fieldErrors = mutableMapOf<String, List<String>>()

            errorsObject.forEach { (key, value) ->
                if (key != "message") {
                    when (value) {
                        is JsonArray -> fieldErrors[key] = value.map { it.jsonPrimitive.content }
                        else -> fieldErrors[key] = listOf(value.jsonPrimitive.content)
                    }
                }
            }

            val message = json["message"]?.jsonPrimitive?.content ?: "Données invalides"
            AuthResult.Error(message, fieldErrors)
        } catch (e: Exception) {
            AuthResult.Error("Erreur serveur (${response.status.value})")
        }
    }
}
