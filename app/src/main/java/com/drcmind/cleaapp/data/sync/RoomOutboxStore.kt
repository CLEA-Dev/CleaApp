package com.drcmind.cleaapp.data.sync

import com.drcmind.cleaapp.data.local.room.dao.MenstrualDao
import com.drcmind.cleaapp.data.local.room.entity.OutboxEntity
import com.drcmind.cleaapp.domain.model.OutboxEntityType
import com.drcmind.cleaapp.domain.model.OutboxOperation
import com.drcmind.cleaapp.domain.model.OutboxOperationType
import com.drcmind.cleaapp.domain.sync.OutboxStore

/**
 * File d'attente persistée dans la base chiffrée (#6).
 *
 * La mise à jour de l'entité et la suppression de l'opération se font dans la
 * même transaction Room ([MenstrualDao.completeOutboxOperation]) : une mort du
 * processus ne peut pas produire un envoi « perdu » côté local.
 */
class RoomOutboxStore(
    private val dao: MenstrualDao,
    private val clock: () -> Long = { System.currentTimeMillis() }
) : OutboxStore {

    override suspend fun pending(): List<OutboxOperation> =
        dao.getPendingOutbox().map { it.toDomainOperation() }

    override suspend fun complete(operation: OutboxOperation, remoteId: String?) {
        dao.completeOutboxOperation(operation, remoteId, clock())
    }

    override suspend fun registerTransient(operation: OutboxOperation, message: String) {
        dao.markOutboxTransient(operation.id, message, clock())
    }

    override suspend fun registerPermanent(operation: OutboxOperation, message: String) {
        val now = clock()
        when (operation.entityType) {
            OutboxEntityType.CYCLE -> {
                dao.markCycleFailed(operation.entityId, now)
                // Les journées de ce cycle ne pourront jamais partir seules.
                dao.markDaysFailedForCycle(operation.entityId, now)
                dao.failOutboxForDaysOfCycle(operation.entityId, message, now)
            }
            OutboxEntityType.DAY -> dao.markDayFailed(operation.entityId, now)
        }
        dao.markOutboxFailed(operation.id, message, now)
    }
}

internal fun OutboxEntity.toDomainOperation(): OutboxOperation = OutboxOperation(
    id = id,
    entityType = runCatching { OutboxEntityType.valueOf(entityType) }
        .getOrDefault(OutboxEntityType.CYCLE),
    entityId = entityId,
    operationType = runCatching { OutboxOperationType.valueOf(operationType) }
        .getOrDefault(OutboxOperationType.UPSERT),
    payload = payload,
    attempts = attempts,
    createdAt = createdAt
)
