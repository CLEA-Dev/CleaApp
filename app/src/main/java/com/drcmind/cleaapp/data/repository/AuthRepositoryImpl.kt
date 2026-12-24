package com.drcmind.cleaapp.data.repository

import com.drcmind.cleaapp.data.local.datastore.AuthDataStore
import com.drcmind.cleaapp.data.local.session.SessionPurger
import com.drcmind.cleaapp.data.remote.ApiErrorMapper
import com.drcmind.cleaapp.data.remote.api.AuthApi
import com.drcmind.cleaapp.data.remote.auth.AuthSessionManager
import com.drcmind.cleaapp.data.remote.dto.*
import com.drcmind.cleaapp.data.remote.toApiException
import com.drcmind.cleaapp.domain.model.AuthResult
import com.drcmind.cleaapp.domain.model.User
import com.drcmind.cleaapp.domain.repository.AuthRepository
import io.ktor.client.call.body
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withTimeout

class AuthRepositoryImpl(
    private val api: AuthApi,
    private val dataStore: AuthDataStore,
    private val sessionPurger: SessionPurger,
    private val sessionManager: AuthSessionManager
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
                    AuthResult.Error("Échec : jeton d'accès manquant.")
                }
            } else if (response.status == HttpStatusCode.Unauthorized) {
                // Un 401 au login signifie « identifiants refusés », pas une
                // session expirée : le message doit rester compréhensible.
                AuthResult.Error("E-mail ou mot de passe incorrect.")
            } else {
                handleResponseError(response)
            }
        } catch (e: Exception) {
            AuthResult.Error(e.toApiException().message)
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
            AuthResult.Error(e.toApiException().message)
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
            val failure = e.toApiException()
            cached?.let { AuthResult.Success(it) } ?: AuthResult.Error(failure.message)
        }
    }

    /**
     * Déconnexion locale garantie, même si le serveur est injoignable ou
     * répond une erreur : le jeton, les cookies et les données de santé locales
     * sont purgés dans tous les cas (#15).
     */
    override suspend fun logout(): AuthResult<Unit> {
        // Invalidation serveur "best effort" avec un plafond court : sur un
        // réseau dégradé, l'utilisateur ne doit pas rester bloqué sur le profil
        // avant que la purge locale et le retour au Login soient effectués.
        runCatching { withTimeout(LOGOUT_TIMEOUT_MS) { api.logout() } }
        sessionPurger.purge()
        // La navigation vers le Login est pilotée par la couche session, pas
        // par un LaunchedEffect de ProfileScreen qui peut être manqué si son
        // ViewModel est recréé pendant la purge.
        sessionManager.notifySessionEnded()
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
            AuthResult.Error(e.toApiException().message)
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
            AuthResult.Error(e.toApiException().message)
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

    /**
     * Mapping centralisé (#14) : 401/422/429/5xx renvoient un message non
     * technique, et les erreurs de validation Laravel restent attachées aux
     * champs concernés.
     */
    private suspend fun handleResponseError(response: HttpResponse): AuthResult.Error {
        val body = runCatching { response.bodyAsText() }.getOrDefault("")
        val error = ApiErrorMapper.fromResponse(response.status, body)
        return AuthResult.Error(error.message, error.fieldErrors)
    }

    private companion object {
        const val LOGOUT_TIMEOUT_MS = 3_000L
    }
}
