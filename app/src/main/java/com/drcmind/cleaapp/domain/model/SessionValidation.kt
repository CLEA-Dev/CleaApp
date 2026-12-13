package com.drcmind.cleaapp.domain.model

/**
 * Résultat de la validation du jeton au démarrage (#13).
 *
 * On distingue volontairement une session invalide d'une panne transitoire :
 * seule une réponse 401 doit déconnecter l'utilisatrice. Un serveur en erreur
 * ou une coupure réseau ne prouvent pas que le jeton est mort.
 */
enum class SessionValidation {
    /** Le serveur a accepté le jeton et renvoyé le profil. */
    VALID,

    /** 401 : jeton expiré ou révoqué. La session locale a été purgée. */
    INVALID,

    /** Serveur joignable mais en erreur (5xx, réponse inattendue). */
    SERVER_ERROR,

    /** Serveur injoignable ou délai dépassé : le jeton est conservé. */
    NETWORK_ERROR
}
