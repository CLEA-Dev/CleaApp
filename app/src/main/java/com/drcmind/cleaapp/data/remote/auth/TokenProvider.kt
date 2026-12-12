package com.drcmind.cleaapp.data.remote.auth

import com.drcmind.cleaapp.data.local.datastore.AuthDataStore
import kotlinx.coroutines.flow.firstOrNull

/**
 * Source unique du jeton Sanctum utilisé par le client HTTP.
 *
 * L'interface existe pour pouvoir tester le plugin [BearerAuth] sans Android
 * (le vrai stockage est chiffré via Android Keystore).
 */
fun interface TokenProvider {
    suspend fun currentToken(): String?
}

/** Implémentation réelle : lit le jeton chiffré du DataStore. */
class AuthDataStoreTokenProvider(
    private val authDataStore: AuthDataStore
) : TokenProvider {
    override suspend fun currentToken(): String? =
        authDataStore.authToken.firstOrNull()?.takeIf { it.isNotBlank() }
}
