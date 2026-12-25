package com.drcmind.cleaapp.data.remote.auth

import com.drcmind.cleaapp.data.local.datastore.AuthDataStore
import com.drcmind.cleaapp.data.local.session.SessionPurger
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.firstOrNull

/**
 * Gère la fin de session côté application : purge les données locales et
 * prévient l'UI.
 *
 * Un 401 avec un jeton signifie que la session n'est plus valide : on applique
 * la même purge qu'une déconnexion explicite (jeton, identité, cookies, données
 * de santé) pour éviter qu'un autre compte retrouve l'historique du précédent.
 * Les deux chemins émettent [unauthorized] afin que la navigation vers le Login
 * ne dépende jamais du cycle de vie d'un écran ou d'un ViewModel.
 */
class AuthSessionManager(
    private val authDataStore: AuthDataStore,
    private val sessionPurger: SessionPurger
) {
    private val _unauthorized = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    /** Émis à la fin de la session : déconnexion explicite ou 401. */
    val unauthorized: SharedFlow<Unit> = _unauthorized.asSharedFlow()

    suspend fun onUnauthorized() {
        val hadSession = !authDataStore.authToken.firstOrNull().isNullOrBlank()
        if (hadSession) {
            // Plusieurs appels peuvent échouer en parallèle : on ne purge qu'une fois.
            sessionPurger.purge()
        }
        // Toujours prévenir l'UI. Si le logout a déjà purgé la session mais que
        // l'événement de navigation a été manqué (recréation, ancienne pile),
        // les 401 suivants doivent encore ramener au Login au lieu de laisser
        // l'utilisateur sur un écran authentifié avec des erreurs "session expirée".
        notifySessionEnded()
    }

    /** Prévient l'UI après une purge locale, sans dépendre de l'écran courant. */
    fun notifySessionEnded() {
        _unauthorized.tryEmit(Unit)
    }
}
