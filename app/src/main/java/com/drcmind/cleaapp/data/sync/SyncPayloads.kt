package com.drcmind.cleaapp.data.sync

import kotlinx.serialization.Serializable

/**
 * Contenu sérialisé d'une opération de synchronisation (#6).
 *
 * Le payload fige les valeurs au moment de la saisie : l'utilisatrice peut
 * continuer à modifier l'écran sans altérer une opération déjà en cours
 * d'envoi. Une modification ultérieure coalesce l'opération et réécrit le
 * payload (même identifiant d'idempotence).
 */
@Serializable
data class CycleSyncPayload(
    val startDate: String,
    val endDate: String? = null,
    val cycleLength: Int? = null,
    val periodLength: Int? = null,
    val status: String? = null,
    val notes: String? = null,
    /** `true` si le serveur ne connaît pas encore ce cycle (POST). */
    val isNew: Boolean = false,
    /** `true` si la clôture doit passer par `POST /cycles/{id}/complete`. */
    val isComplete: Boolean = false,
    /** Identifiant serveur connu, utile pour une suppression hors ligne. */
    val remoteId: String? = null
)

@Serializable
data class DaySyncPayload(
    val date: String,
    val flow: String? = null,
    val painLevel: Int? = null,
    val mood: String? = null,
    val temperature: Float? = null,
    val weight: Float? = null,
    val medications: String? = null,
    val notes: String? = null,
    /** `true` si la journée n'existe pas encore côté serveur (POST). */
    val isNew: Boolean = false,
    val remoteId: String? = null,
    /** Nécessaire pour une suppression : la journée locale a déjà disparu. */
    val remoteCycleId: String? = null
)
