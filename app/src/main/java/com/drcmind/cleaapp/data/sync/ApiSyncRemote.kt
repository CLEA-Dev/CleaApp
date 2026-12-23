package com.drcmind.cleaapp.data.sync

import com.drcmind.cleaapp.data.local.room.dao.MenstrualDao
import com.drcmind.cleaapp.data.remote.ApiError
import com.drcmind.cleaapp.data.remote.ApiErrorKind
import com.drcmind.cleaapp.data.remote.ApiException
import com.drcmind.cleaapp.data.remote.NetworkJson
import com.drcmind.cleaapp.data.remote.api.MenstrualApiService
import com.drcmind.cleaapp.data.remote.dto.CycleDayRequestDto
import com.drcmind.cleaapp.data.remote.dto.UpdateCycleRequestDto
import com.drcmind.cleaapp.domain.model.OutboxEntityType
import com.drcmind.cleaapp.domain.model.OutboxOperation
import com.drcmind.cleaapp.domain.model.OutboxOperationType
import com.drcmind.cleaapp.domain.sync.SyncPushResult
import com.drcmind.cleaapp.domain.sync.SyncRemote
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Traduit une opération de l'outbox en appels HTTP (#6).
 *
 * L'ordre cycle → journée est garanti par le moteur ; ce convertisseur résout
 * l'identifiant serveur du cycle au moment de l'envoi, ce qui permet de créer
 * un cycle et ses journées en mode avion.
 *
 * Quand le serveur ignore `Idempotency-Key` (contrat non encore livré), la
 * reconciliation par date évite les doublons les plus probables : avant de
 * rejouer un POST après un échec transitoire, on relit les cycles/journées et
 * on adopte l'enregistrement déjà créé.
 */
class ApiSyncRemote(
    private val api: MenstrualApiService,
    private val dao: MenstrualDao,
    private val json: Json = NetworkJson
) : SyncRemote {

    override suspend fun push(operation: OutboxOperation): SyncPushResult = try {
        when (operation.entityType) {
            OutboxEntityType.CYCLE -> pushCycle(operation)
            OutboxEntityType.DAY -> pushDay(operation)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: ApiException) {
        failure(e.error, deleting = operation.operationType == OutboxOperationType.DELETE)
    } catch (e: SerializationException) {
        SyncPushResult.Permanent("Donnée locale illisible : opération abandonnée.")
    } catch (e: Exception) {
        SyncPushResult.Retryable(e.message ?: "Synchronisation interrompue.")
    }

    private suspend fun pushCycle(operation: OutboxOperation): SyncPushResult {
        val payload = json.decodeFromString<CycleSyncPayload>(operation.payload)
        val local = dao.getCycleById(operation.entityId)
        val knownRemoteId = local?.remoteId ?: payload.remoteId

        if (operation.operationType == OutboxOperationType.DELETE) {
            val remoteId = knownRemoteId ?: return SyncPushResult.Success(null)
            api.deleteCycle(remoteId)
            return SyncPushResult.Success(null)
        }

        var remoteId = knownRemoteId
        if (remoteId == null) {
            // Rejeu possible d'un POST dont la réponse s'est perdue : on
            // adopte le cycle déjà créé avec la même date de début.
            if (operation.attempts > 0) {
                remoteId = reconcileCycle(payload.startDate)
            }
            if (remoteId == null) {
                val created = api.createCycle(
                    startDate = payload.startDate,
                    notes = payload.notes,
                    idempotencyKey = operation.id
                )
                remoteId = created.id
                // POST /api/cycles n'accepte que start_date et notes : si le
                // cycle a été créé puis édité hors ligne, les dates/durées
                // supplémentaires doivent partir via PUT (#32).
                val hasEditionFields = payload.endDate != null ||
                    payload.cycleLength != null ||
                    payload.periodLength != null ||
                    payload.status != null
                if (!payload.isComplete && !hasEditionFields) {
                    return SyncPushResult.Success(remoteId)
                }
            }
        }

        val cycleLength = payload.cycleLength ?: local?.cycleLength
        val periodLength = payload.periodLength ?: local?.periodLength
        val endDate = payload.endDate ?: local?.endDate

        if (payload.isComplete && endDate != null && cycleLength != null && periodLength != null) {
            val completed = api.completeCycle(remoteId, endDate, cycleLength, periodLength)
            return SyncPushResult.Success(completed.id)
        }

        val updated = api.updateCycle(
            remoteId,
            UpdateCycleRequestDto(
                startDate = payload.startDate,
                endDate = endDate,
                cycleLength = cycleLength,
                periodLength = periodLength,
                status = payload.status,
                notes = payload.notes
            )
        )
        return SyncPushResult.Success(updated.id)
    }

    private suspend fun pushDay(operation: OutboxOperation): SyncPushResult {
        val payload = json.decodeFromString<DaySyncPayload>(operation.payload)
        val local = dao.getDayById(operation.entityId)

        if (operation.operationType == OutboxOperationType.DELETE) {
            val remoteId = payload.remoteId
            val remoteCycleId = payload.remoteCycleId
            if (remoteId == null || remoteCycleId == null) return SyncPushResult.Success(null)
            api.deleteCycleDay(remoteCycleId, remoteId)
            return SyncPushResult.Success(null)
        }

        val day = local ?: return SyncPushResult.Permanent("Journée locale introuvable.")
        val cycle = dao.getCycleById(day.cycleId)
            ?: return SyncPushResult.Deferred
        val remoteCycleId = cycle.remoteId ?: cycle.id

        // Sans identifiant serveur du cycle, inutile d'appeler l'API : le cycle
        // doit d'abord être créé (il est prioritaire dans la file).
        if (cycle.remoteId == null) return SyncPushResult.Deferred

        val request = CycleDayRequestDto(
            date = day.date,
            flow = payload.flow ?: day.flow,
            painLevel = payload.painLevel ?: day.painLevel,
            mood = payload.mood ?: day.mood,
            temperature = payload.temperature ?: day.temperature,
            weight = payload.weight ?: day.weight,
            medications = payload.medications ?: day.medications,
            notes = payload.notes ?: day.notes,
            symptomIds = dao.getSymptomsForDay(day.id).map { it.id }.takeIf { it.isNotEmpty() }
        )

        var remoteId = day.remoteId
        if (remoteId == null) {
            if (operation.attempts > 0) {
                remoteId = reconcileDay(remoteCycleId, day.date)
            }
            if (remoteId == null) {
                val created = api.addCycleDay(remoteCycleId, request, idempotencyKey = operation.id)
                return SyncPushResult.Success(created.id)
            }
        }

        val updated = api.updateCycleDay(remoteCycleId, remoteId, request)
        return SyncPushResult.Success(updated.id)
    }

    private suspend fun reconcileCycle(startDate: String): String? =
        api.getCycles().firstOrNull { it.startDate == startDate }?.id

    private suspend fun reconcileDay(remoteCycleId: String, date: String): String? =
        api.getCycleDays(remoteCycleId).firstOrNull { it.date == date }?.id

    private fun failure(error: ApiError, deleting: Boolean): SyncPushResult = when {
        error.kind in TRANSIENT -> SyncPushResult.Retryable(error.message)
        error.kind == ApiErrorKind.NOT_FOUND && deleting -> SyncPushResult.Success(null)
        else -> SyncPushResult.Permanent(error.message)
    }

    private companion object {
        val TRANSIENT = setOf(
            ApiErrorKind.NETWORK,
            ApiErrorKind.TIMEOUT,
            ApiErrorKind.SERVER,
            ApiErrorKind.RATE_LIMITED
        )
    }
}
