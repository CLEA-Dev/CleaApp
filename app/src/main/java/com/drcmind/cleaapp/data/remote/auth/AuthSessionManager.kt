package com.drcmind.cleaapp.data.remote.auth

import com.drcmind.cleaapp.data.local.datastore.AuthDataStore
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.firstOrNull

/**
 * Gère la fin de session côté application : purge le jeton local et prévient l'UI.
 *
 * La purge complète des données de santé (Room, cookies) est traitée par #15 ;
 * ici on garantit qu'un 401 ne laisse pas un jeton invalide en place.
 */
class AuthSessionManager(
    private val authDataStore: AuthDataStore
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
        authDataStore.clearToken()
        authDataStore.clearUser()
        _unauthorized.tryEmit(Unit)
    }
}
