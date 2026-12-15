package com.drcmind.cleaapp.data.local.room.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * File d'attente persistante des mutations (#6).
 *
 * Une seule opération par entité (index unique `entityType` + `entityId`) :
 * plusieurs modifications hors ligne sont coalescées en un seul envoi. `id`
 * est conservé lors de la coalescence et sert de clé d'idempotence.
 *
 * `priority` garantit que les cycles partent avant leurs jours. `state` vaut
 * `PENDING` ou `FAILED` ; les opérations réussies sont supprimées dans la même
 * transaction que la mise à jour de l'entité.
 */
@Entity(
    tableName = "outbox_operations",
    indices = [
        Index(value = ["state", "priority", "createdAt"]),
        Index(value = ["entityType", "entityId"], unique = true)
    ]
)
data class OutboxEntity(
    @PrimaryKey val id: String,
    val entityType: String,
    val entityId: String,
    val operationType: String,
    val payload: String,
    val priority: Int,
    val state: String = STATE_PENDING,
    val attempts: Int = 0,
    val lastError: String? = null,
    val createdAt: Long,
    val updatedAt: Long
) {
    companion object {
        const val STATE_PENDING = "PENDING"
        const val STATE_FAILED = "FAILED"
    }
}
