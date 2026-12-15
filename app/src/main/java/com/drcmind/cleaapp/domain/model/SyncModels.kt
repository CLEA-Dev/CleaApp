package com.drcmind.cleaapp.domain.model

/**
 * État de synchronisation d'un enregistrement local (#6).
 *
 * [PENDING] : la mutation existe sur l'appareil et attend son envoi.
 * [FAILED] : le serveur a refusé la mutation (validation, conflit, session) ;
 *            l'UI doit l'exposer et proposer une action, jamais l'ignorer.
 * [SYNCED] : l'enregistrement est connu du serveur.
 */
enum class SyncStatus {
    SYNCED,
    PENDING,
    FAILED;

    companion object {
        fun fromWire(value: String?): SyncStatus =
            entries.firstOrNull { it.name == value } ?: SYNCED
    }
}

/** Entité concernée par une opération de l'outbox. */
enum class OutboxEntityType {
    CYCLE,
    DAY
}

enum class OutboxOperationType {
    UPSERT,
    DELETE
}

/**
 * Opération de synchronisation persistée (#6).
 *
 * [id] reste stable lors de la coalescence d'une même entité : il sert de clé
 * d'idempotence envoyée au serveur (`Idempotency-Key`), afin qu'un rejeu après
 * perte de réponse ne crée pas de doublon.
 */
data class OutboxOperation(
    val id: String,
    val entityType: OutboxEntityType,
    val entityId: String,
    val operationType: OutboxOperationType,
    val payload: String,
    val attempts: Int = 0,
    val createdAt: Long = 0L
)

/** État agrégé exposé à l'interface pour le bandeau de synchronisation. */
data class SyncUiInfo(
    val pendingCount: Int = 0,
    val failedCount: Int = 0,
    val lastError: String? = null,
    val isOnline: Boolean = true
) {
    val hasWork: Boolean get() = pendingCount > 0 || failedCount > 0
}
