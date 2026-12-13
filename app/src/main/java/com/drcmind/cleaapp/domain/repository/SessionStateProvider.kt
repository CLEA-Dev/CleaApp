package com.drcmind.cleaapp.domain.repository

import com.drcmind.cleaapp.domain.model.SessionValidation
import kotlinx.coroutines.flow.Flow

/**
 * État de session minimal nécessaire au démarrage de l'app.
 *
 * Abstrait `AuthDataStore` pour que la décision de navigation du splash soit
 * testable sans Android Keystore.
 */
interface SessionStateProvider {
    val authToken: Flow<String?>
    val isOnboardingCompleted: Flow<Boolean>
}

/**
 * Écriture de l'identité affichable après validation du jeton (#13).
 *
 * Séparé de [SessionStateProvider] pour que les tests JVM puissent vérifier la
 * mise à jour du profil sans instancier le chiffrement Android.
 */
interface SessionIdentityWriter {
    suspend fun saveUser(name: String, email: String)
}

/**
 * Purge locale de la session (jeton, cookies, données de santé).
 *
 * Abstrait `SessionPurger` pour que la validation de session soit testable
 * sans Room ni DataStore réels.
 */
interface LocalSessionPurger {
    suspend fun purge()
}

/**
 * Valide le jeton auprès du serveur au démarrage (#13).
 *
 * Ne s'appuie pas sur le cache : contrairement à [AuthRepository.getUser], un
 * échec réseau ne doit pas être masqué par un profil local.
 */
interface SessionValidator {
    suspend fun validateSession(): SessionValidation
}
