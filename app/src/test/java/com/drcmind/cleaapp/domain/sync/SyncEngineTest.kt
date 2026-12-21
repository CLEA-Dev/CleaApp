package com.drcmind.cleaapp.domain.sync

import com.drcmind.cleaapp.domain.model.OutboxEntityType
import com.drcmind.cleaapp.domain.model.OutboxOperation
import com.drcmind.cleaapp.domain.model.OutboxOperationType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Garanties du moteur de synchronisation (#6) : ordre, arrêt sur panne
 * rejouable, refus définitif visible, dépendance différée et prise en compte
 * d'une saisie faite pendant l'envoi.
 */
class SyncEngineTest {

    private class FakeStore(initial: List<OutboxOperation>) : OutboxStore {
        val pending = initial.toMutableList()
        val completed = mutableListOf<Pair<OutboxOperation, String?>>()
        val transient = mutableListOf<Pair<OutboxOperation, String>>()
        val permanent = mutableListOf<Pair<OutboxOperation, String>>()
        var onPending: (() -> Unit)? = null

        override suspend fun pending(): List<OutboxOperation> {
            val snapshot = pending.toList()
            val callback = onPending
            onPending = null
            callback?.invoke()
            return snapshot
        }

        override suspend fun complete(operation: OutboxOperation, remoteId: String?) {
            pending.removeAll { it.id == operation.id }
            completed += operation to remoteId
        }

        override suspend fun registerTransient(operation: OutboxOperation, message: String) {
            transient += operation to message
        }

        override suspend fun registerPermanent(operation: OutboxOperation, message: String) {
            pending.removeAll { it.id == operation.id }
            permanent += operation to message
        }
    }

    private class ScriptedRemote(
        private val results: Map<String, SyncPushResult>
    ) : SyncRemote {
        val calls = mutableListOf<String>()

        override suspend fun push(operation: OutboxOperation): SyncPushResult {
            calls += operation.id
            return results[operation.id] ?: error("Opération inattendue : ${operation.id}")
        }
    }

    private fun cycle(id: String, createdAt: Long = 0L) = OutboxOperation(
        id = id,
        entityType = OutboxEntityType.CYCLE,
        entityId = "local-$id",
        operationType = OutboxOperationType.UPSERT,
        payload = "{}",
        createdAt = createdAt
    )

    private fun day(id: String, createdAt: Long = 0L) = OutboxOperation(
        id = id,
        entityType = OutboxEntityType.DAY,
        entityId = "local-$id",
        operationType = OutboxOperationType.UPSERT,
        payload = "{}",
        createdAt = createdAt
    )

    @Test
    fun `un envoi reussi retire l operation et transmet l identifiant distant`() = runTest {
        val store = FakeStore(listOf(cycle("c1")))
        val remote = ScriptedRemote(mapOf("c1" to SyncPushResult.Success("remote-c1")))

        val result = SyncEngine(store, remote).syncOnce()

        assertEquals(SyncRunResult.Completed, result)
        assertEquals(listOf("c1"), remote.calls)
        assertEquals("remote-c1", store.completed.single().second)
        assertTrue(store.pending.isEmpty())
    }

    @Test
    fun `une panne rejouable interrompt le passage en conservant l ordre`() = runTest {
        val store = FakeStore(listOf(cycle("c1"), day("d1")))
        val remote = ScriptedRemote(
            mapOf("c1" to SyncPushResult.Retryable("Réseau indisponible"))
        )

        val result = SyncEngine(store, remote).syncOnce()

        assertTrue(result is SyncRunResult.Retry)
        assertEquals(listOf("c1"), remote.calls)
        assertEquals(2, store.pending.size)
        assertEquals("Réseau indisponible", store.transient.single().second)
    }

    @Test
    fun `un refus definitif est marque en echec sans bloquer les suivantes`() = runTest {
        val store = FakeStore(listOf(cycle("c1"), day("d1")))
        val remote = ScriptedRemote(
            mapOf(
                "c1" to SyncPushResult.Permanent("Cycle refusé"),
                "d1" to SyncPushResult.Success("remote-d1")
            )
        )

        val result = SyncEngine(store, remote).syncOnce()

        assertEquals(SyncRunResult.Completed, result)
        assertEquals(listOf("c1", "d1"), remote.calls)
        assertEquals("Cycle refusé", store.permanent.single().second)
        assertEquals("remote-d1", store.completed.single().second)
    }

    @Test
    fun `une dependance differee reste en attente sans consommer de tentative`() = runTest {
        val store = FakeStore(listOf(day("d1")))
        val remote = ScriptedRemote(mapOf("d1" to SyncPushResult.Deferred))

        val result = SyncEngine(store, remote).syncOnce()

        assertEquals(SyncRunResult.Completed, result)
        assertEquals(listOf("d1"), remote.calls)
        assertEquals(1, store.pending.size)
        assertTrue(store.transient.isEmpty())
        assertTrue(store.permanent.isEmpty())
    }

    @Test
    fun `une saisie ajoutee pendant l envoi est traitee dans le meme passage`() = runTest {
        val store = FakeStore(listOf(cycle("c1")))
        val remote = ScriptedRemote(
            mapOf(
                "c1" to SyncPushResult.Success("remote-c1"),
                "d1" to SyncPushResult.Success("remote-d1")
            )
        )

        // La journée est mise en file après la première lecture de la file,
        // comme le ferait l'écran pendant l'envoi du cycle.
        store.onPending = { store.pending += day("d1") }

        val result = SyncEngine(store, remote).syncOnce()

        assertEquals(SyncRunResult.Completed, result)
        assertEquals(listOf("c1", "d1"), remote.calls)
        assertTrue(store.pending.isEmpty())
    }
}
