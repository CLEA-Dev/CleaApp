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
 */
class AuthSessionManager(
    private val authDataStore: AuthDataStore,
    private val sessionPurger: SessionPurger
) {
    private val _unauthorized = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    /** Émis une fois quand la session expire (401 sur un appel authentifié). */
    val unauthorized: SharedFlow<Unit> = _unauthorized.asSharedFlow()

    suspend fun onUnauthorized() {
        // Plusieurs appels peuvent échouer en parallèle : on n'émet qu'une fois.
        if (authDataStore.authToken.firstOrNull().isNullOrBlank()) return
        sessionPurger.purge()
        _unauthorized.tryEmit(Unit)
    }
}
