package com.drcmind.cleaapp.data.local.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.drcmind.cleaapp.data.local.security.TokenCipher
import com.drcmind.cleaapp.domain.repository.SessionIdentityWriter
import com.drcmind.cleaapp.domain.repository.SessionStateProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "auth_prefs")

/**
 * Préférences locales de session : jeton chiffré, identité affichable et état
 * d'onboarding.
 *
 * Le [DataStore] est injecté pour que les tests instrumentés puissent utiliser
 * un fichier temporaire au lieu des préférences réelles de l'application.
 */
class AuthDataStore(
    private val dataStore: DataStore<Preferences>
) : SessionStateProvider, SessionIdentityWriter {

    constructor(context: Context) : this(context.dataStore)

    private val cipher = TokenCipher()

    companion object {
        val TOKEN_KEY = stringPreferencesKey("auth_token")
        val ONBOARDING_COMPLETED_KEY = booleanPreferencesKey("onboarding_completed")
        val USER_NAME_KEY = stringPreferencesKey("user_name")
        val USER_EMAIL_KEY = stringPreferencesKey("user_email")
    }

    override val authToken: Flow<String?> = dataStore.data.map { preferences ->
        preferences[TOKEN_KEY]?.let { encrypted ->
            runCatching { cipher.decrypt(encrypted) }.getOrNull()
        }
    }

    override val isOnboardingCompleted: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[ONBOARDING_COMPLETED_KEY] ?: false
    }

    val userName: Flow<String?> = dataStore.data.map { preferences ->
        preferences[USER_NAME_KEY]
    }

    val userEmail: Flow<String?> = dataStore.data.map { preferences ->
        preferences[USER_EMAIL_KEY]
    }

    suspend fun saveToken(token: String) {
        dataStore.edit { preferences ->
            preferences[TOKEN_KEY] = cipher.encrypt(token)
        }
    }

    override suspend fun saveUser(name: String, email: String) {
        dataStore.edit { preferences ->
            preferences[USER_NAME_KEY] = name
            preferences[USER_EMAIL_KEY] = email
        }
    }

    suspend fun clearToken() {
        dataStore.edit { preferences ->
            preferences.remove(TOKEN_KEY)
        }
    }

    suspend fun clearUser() {
        dataStore.edit { preferences ->
            preferences.remove(USER_NAME_KEY)
            preferences.remove(USER_EMAIL_KEY)
        }
    }

    /**
     * Supprime tout ce qui identifie la session (jeton + nom + e-mail).
     *
     * L'état d'onboarding est volontairement conservé : la déconnexion ne doit
     * pas réafficher les écrans de présentation (#15).
     */
    suspend fun clearSession() {
        dataStore.edit { preferences ->
            preferences.remove(TOKEN_KEY)
            preferences.remove(USER_NAME_KEY)
            preferences.remove(USER_EMAIL_KEY)
        }
    }

    suspend fun setOnboardingCompleted() {
        dataStore.edit { preferences ->
            preferences[ONBOARDING_COMPLETED_KEY] = true
        }
    }
}
