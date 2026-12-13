package com.drcmind.cleaapp.ui.session

import com.drcmind.cleaapp.domain.model.SessionValidation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Résultat de la validation de session effectuée au démarrage (#13).
 *
 * Sert à prévenir l'écran d'accueil quand les données ne viennent pas d'être
 * confirmées par le serveur (hors ligne ou serveur en erreur). Un jeton
 * simplement absent ou invalide ne produit pas de bandeau : l'utilisatrice est
 * déjà renvoyée vers la connexion.
 */
class StartupSessionStatus {

    private val _status = MutableStateFlow<SessionValidation?>(null)
    val status: StateFlow<SessionValidation?> = _status.asStateFlow()

    fun record(result: SessionValidation) {
        _status.value = when (result) {
            SessionValidation.NETWORK_ERROR,
            SessionValidation.SERVER_ERROR -> result

            SessionValidation.VALID,
            SessionValidation.INVALID -> null
        }
    }

    /** Rentre dans le rang après une validation réussie (ex. rafraîchissement). */
    fun clear() {
        _status.value = null
    }
}
