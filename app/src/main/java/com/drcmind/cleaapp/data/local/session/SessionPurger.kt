package com.drcmind.cleaapp.data.local.session

import android.util.Log
import com.drcmind.cleaapp.data.local.datastore.AuthDataStore
import com.drcmind.cleaapp.data.local.room.dao.MenstrualDao
import com.drcmind.cleaapp.data.repository.HomeCache
import com.drcmind.cleaapp.domain.repository.LocalSessionPurger

/**
 * Purge tout ce qui rattache l'appareil au compte courant (#15).
 *
 * À appeler à la déconnexion **et** quand la session expire : une personne qui
 * reprend le téléphone ne doit retrouver ni historique de cycles, ni jeton, ni
 * cookie de session. L'état d'onboarding reste intact (voir [AuthDataStore]).
 *
 * Chaque étape est indépendante : si le nettoyage de la base échoue, le jeton
 * doit malgré tout disparaître, sinon l'appareil resterait authentifié.
 */
class SessionPurger(
    private val dao: MenstrualDao,
    private val authDataStore: AuthDataStore,
    private val cookiesStorage: SessionCookieStorage,
    private val homeCache: HomeCache? = null
) : LocalSessionPurger {

    override suspend fun purge() {
        // La session d'abord : c'est la garantie de sécurité la plus importante.
        runCatching { authDataStore.clearSession() }
            .onFailure { Log.w(TAG, "Échec de la purge des préférences de session", it) }

        // Une session (ou un 401) ne peut exister que pour un compte déjà passé
        // par l'onboarding. Le marquer ici évite qu'un redémarrage après logout
        // rejoue les écrans de présentation au lieu d'afficher le Login.
        runCatching { authDataStore.setOnboardingCompleted() }
            .onFailure { Log.w(TAG, "Échec de la persistance de l'onboarding", it) }

        runCatching { cookiesStorage.clear() }
            .onFailure { Log.w(TAG, "Échec de la purge des cookies", it) }

        runCatching { homeCache?.clear() }
            .onFailure { Log.w(TAG, "Échec de la purge du cache d'accueil", it) }

        // Données de santé locales, dans l'ordre des clés étrangères.
        runCatching {
            dao.clearCalendar()
            dao.clearPrediction()
            dao.clearOutbox()
            dao.clearDaySymptoms()
            dao.clearDays()
            dao.clearCycles()
            dao.clearSymptoms()
        }.onFailure { Log.w(TAG, "Échec de la purge des données de santé locales", it) }
    }

    private companion object {
        const val TAG = "SessionPurger"
    }
}
