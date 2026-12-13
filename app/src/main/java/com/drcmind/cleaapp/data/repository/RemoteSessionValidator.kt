package com.drcmind.cleaapp.data.repository

import com.drcmind.cleaapp.data.remote.api.AuthApi
import com.drcmind.cleaapp.data.remote.dto.UserDto
import com.drcmind.cleaapp.domain.model.SessionValidation
import com.drcmind.cleaapp.domain.repository.LocalSessionPurger
import com.drcmind.cleaapp.domain.repository.SessionIdentityWriter
import com.drcmind.cleaapp.domain.repository.SessionValidator
import io.ktor.client.call.body
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException

/**
 * Valide le jeton au démarrage en interrogeant `GET /api/user` (#13).
 *
 * La distinction entre les échecs est volontaire :
 * - **401** : le serveur rejette le jeton → session invalide, purge locale ;
 * - **5xx / réponse inattendue** : le serveur ne peut pas statuer → session
 *   conservée, l'app reste utilisable en local ;
 * - **exception réseau** : appareil hors ligne → session conservée.
 *
 * Seul un 401 déconnecte : une coupure réseau ne doit pas obliger à se
 * reconnecter ni effacer l'historique de santé.
 */
class RemoteSessionValidator(
    private val api: AuthApi,
    private val identityWriter: SessionIdentityWriter,
    private val sessionPurger: LocalSessionPurger
) : SessionValidator {

    override suspend fun validateSession(): SessionValidation {
        return try {
            val response = api.getUser()
            when (response.status) {
                HttpStatusCode.OK -> {
                    // Profil rafraîchi : le nom/e-mail en cache reste à jour.
                    runCatching { response.body<UserDto>() }
                        .getOrNull()
                        ?.let { identityWriter.saveUser(it.name, it.email) }
                    SessionValidation.VALID
                }

                HttpStatusCode.Unauthorized -> {
                    // Purge explicite même si le plugin BearerAuth l'a déjà fait :
                    // la sécurité ne doit pas dépendre d'un effet de bord du client.
                    sessionPurger.purge()
                    SessionValidation.INVALID
                }

                else -> SessionValidation.SERVER_ERROR
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SessionValidation.NETWORK_ERROR
        }
    }
}
