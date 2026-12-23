package com.drcmind.cleaapp.data.repository

import com.drcmind.cleaapp.data.remote.NetworkJson
import com.drcmind.cleaapp.data.remote.api.MenstrualApiService
import com.drcmind.cleaapp.data.sync.ApiSyncRemote
import com.drcmind.cleaapp.data.sync.RoomOutboxStore
import com.drcmind.cleaapp.domain.model.OutboxEntityType
import com.drcmind.cleaapp.domain.model.SyncStatus
import com.drcmind.cleaapp.domain.repository.NoopSyncScheduler
import com.drcmind.cleaapp.domain.sync.SyncEngine
import com.drcmind.cleaapp.domain.sync.SyncRunResult
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * Écritures hors ligne et synchronisation idempotente (#6).
 *
 * Ces tests simulent une coupure réseau complète, puis un retour de connexion :
 * un cycle créé, une journée journalisée et une clôture doivent être conservés
 * localement et envoyés **une seule fois**.
 */
class OfflineWriteTest {

    private val dao = FakeMenstrualDao()
    private val backend = FakeBackend()

    private fun repository() = MenstrualRepositoryImpl(
        api = MenstrualApiService(backend.client),
        dao = dao,
        syncScheduler = NoopSyncScheduler,
        clock = { 1_000L }
    ) { TODAY }

    private fun engine(now: Long = 2_000L) = SyncEngine(
        RoomOutboxStore(dao, clock = { now }),
        ApiSyncRemote(MenstrualApiService(backend.client), dao)
    )

    @Test
    fun `mode avion - creer journaliser et cloturer ne perd rien`() = runTest {
        backend.offline = true
        val repository = repository()

        val cycle = repository.createCycle("2026-07-01", "notes hors ligne").getOrThrow()
        assertEquals(SyncStatus.PENDING, cycle.syncStatus)
        assertNotEquals("remote-cycle", cycle.id)

        val day = repository.addCycleDay(
            cycleId = cycle.id,
            date = "2026-07-01",
            flow = "MEDIUM",
            painLevel = 3,
            mood = "NORMAL",
            temperature = null,
            weight = null,
            medications = null,
            notes = null,
            symptomIds = emptyList()
        ).getOrThrow()
        assertEquals(SyncStatus.PENDING, day.syncStatus)

        val completed = repository.completeCycle(cycle.id, "2026-07-28", 28, 5).getOrThrow()
        assertEquals("COMPLETED", completed.status)
        assertEquals(SyncStatus.PENDING, completed.syncStatus)

        // Room reste consultable et la file contient un cycle + une journée.
        val localCycle = dao.getCycleById(cycle.id)
        assertNotNull(localCycle)
        assertEquals("COMPLETED", localCycle!!.status)
        assertEquals(1, dao.getDaysForCycle(cycle.id).size)

        val pending = dao.getPendingOutbox()
        assertEquals(2, pending.size)
        assertEquals(
            listOf(OutboxEntityType.CYCLE.name, OutboxEntityType.DAY.name),
            pending.map { it.entityType }
        )
        // La clôture a coalescé l'opération de création : même identifiant.
        assertEquals(pending.first().id, dao.getOutboxForEntity("CYCLE", cycle.id)?.id)
    }

    @Test
    fun `retour reseau - chaque mutation part exactement une fois`() = runTest {
        backend.offline = true
        val repository = repository()
        val cycle = repository.createCycle("2026-07-01", null).getOrThrow()
        repository.addCycleDay(
            cycle.id, "2026-07-01", "MEDIUM", 3, "NORMAL",
            null, null, null, null, emptyList()
        ).getOrThrow()
        repository.completeCycle(cycle.id, "2026-07-28", 28, 5).getOrThrow()

        backend.offline = false
        assertEquals(SyncRunResult.Completed, engine().syncOnce())

        val promoted = dao.getCycleById("remote-cycle")
        assertNotNull("Le cycle doit prendre l'identifiant serveur", promoted)
        assertEquals(SyncStatus.SYNCED, SyncStatus.fromWire(promoted!!.syncStatus))
        assertEquals("COMPLETED", promoted.status)
        assertEquals(1, backend.cycleCreateAttempts)
        assertEquals(1, backend.cycleCompleteAttempts)
        assertEquals(1, backend.dayCreateAttempts)

        val promotedDays = dao.getDaysForCycle("remote-cycle")
        assertEquals(1, promotedDays.size)
        assertEquals("remote-day", promotedDays.single().id)
        assertEquals("remote-cycle", promotedDays.single().cycleId)
        assertTrue("La file doit être vide", dao.getPendingOutbox().isEmpty())

        val mutationsBefore = backend.mutationRequests()
        assertEquals(SyncRunResult.Completed, engine(now = 3_000L).syncOnce())
        assertEquals(
            "Un second passage ne doit rien renvoyer",
            mutationsBefore,
            backend.mutationRequests()
        )
    }

    @Test
    fun `apres une reponse perdue le cycle existant est adopte sans doublon`() = runTest {
        backend.offline = false
        backend.failFirstCycleCreate = true
        val repository = repository()
        val cycle = repository.createCycle("2026-07-01", null).getOrThrow()

        val first = engine().syncOnce()
        assertTrue("Une panne 5xx doit programmer un nouvel essai", first is SyncRunResult.Retry)
        assertEquals(1, backend.cycleCreateAttempts)
        assertEquals(1, dao.getPendingOutbox().single().attempts)

        // Le serveur avait en réalité créé le cycle : la reconciliation le
        // retrouve par sa date de début au lieu de recréer un doublon.
        backend.failFirstCycleCreate = false
        backend.existingCycleStartDate = "2026-07-01"
        assertEquals(SyncRunResult.Completed, engine(now = 3_000L).syncOnce())

        assertEquals(1, backend.cycleCreateAttempts)
        assertNotNull(dao.getCycleById("remote-cycle"))
        assertEquals("ACTIVE", dao.getCycleById("remote-cycle")?.status)
    }

    @Test
    fun `un refus metier est visible et rejouable sans boucle`() = runTest {
        backend.offline = false
        backend.rejectCycleCreate = true
        val repository = repository()
        val cycle = repository.createCycle("2026-07-01", null).getOrThrow()

        assertEquals(SyncRunResult.Completed, engine().syncOnce())

        val failed = dao.getCycleById(cycle.id)
        assertEquals("FAILED", failed?.syncStatus)
        assertEquals("FAILED", dao.getOutboxForEntity("CYCLE", cycle.id)?.state)
        assertEquals(1, backend.cycleCreateAttempts)

        dao.resetFailedOutbox(now = 4_000L)
        assertEquals("PENDING", dao.getOutboxForEntity("CYCLE", cycle.id)?.state)
    }

    private class FakeBackend {
        var offline = false
        var failFirstCycleCreate = false
        var rejectCycleCreate = false
        var existingCycleStartDate: String? = null

        var cycleCreateAttempts = 0
        var dayCreateAttempts = 0
        var cycleCompleteAttempts = 0

        val requests = mutableListOf<Pair<HttpMethod, String>>()

        val client = HttpClient(MockEngine { request -> handle(request) }) {
            install(ContentNegotiation) { json(NetworkJson) }
            defaultRequest { url("https://clea.test/") }
        }

        fun mutationRequests(): List<Pair<HttpMethod, String>> =
            requests.filter { it.first != HttpMethod.Get }

        private suspend fun MockRequestHandleScope.handle(request: HttpRequestData): HttpResponseData {
            requests += request.method to request.url.encodedPath
            if (offline) throw IOException("Réseau indisponible")

            val path = request.url.encodedPath
            return when {
                request.method == HttpMethod.Post && path == "/api/cycles" -> {
                    cycleCreateAttempts++
                    when {
                        rejectCycleCreate -> respondJson(
                            """{"message":"Données invalides","errors":{"start_date":["déjà utilisée"]}}""",
                            HttpStatusCode.UnprocessableEntity
                        )
                        failFirstCycleCreate && cycleCreateAttempts == 1 -> respondJson(
                            """{"message":"Server Error"}""",
                            HttpStatusCode.InternalServerError
                        )
                        else -> respondJson(cycleJson("remote-cycle", "ACTIVE"), HttpStatusCode.Created)
                    }
                }
                request.method == HttpMethod.Get && path == "/api/cycles" -> {
                    val existing = existingCycleStartDate
                    if (existing == null) {
                        respondJson("[]", HttpStatusCode.OK)
                    } else {
                        respondJson("[${cycleJson("remote-cycle", "ACTIVE", startDate = existing)}]", HttpStatusCode.OK)
                    }
                }
                request.method == HttpMethod.Post && path == "/api/cycles/remote-cycle/complete" -> {
                    cycleCompleteAttempts++
                    respondJson(cycleJson("remote-cycle", "COMPLETED"), HttpStatusCode.OK)
                }
                request.method == HttpMethod.Post && path == "/api/cycles/remote-cycle/days" -> {
                    dayCreateAttempts++
                    respondJson(dayJson(), HttpStatusCode.Created)
                }
                request.method == HttpMethod.Put && path == "/api/cycles/remote-cycle" -> {
                    respondJson(cycleJson("remote-cycle", "ACTIVE"), HttpStatusCode.OK)
                }
                request.method == HttpMethod.Put && path == "/api/cycles/remote-cycle/days/remote-day" -> {
                    respondJson(dayJson(), HttpStatusCode.OK)
                }
                else -> respondJson("""{"message":"Unexpected"}""", HttpStatusCode.NotFound)
            }
        }

        private fun MockRequestHandleScope.respondJson(
            content: String,
            status: HttpStatusCode
        ): HttpResponseData = respond(
            content = content,
            status = status,
            headers = headersOf(HttpHeaders.ContentType, "application/json")
        )

        private fun cycleJson(
            id: String,
            status: String,
            startDate: String = "2026-07-01"
        ): String = """
            {
              "id": "$id",
              "start_date": "$startDate",
              "end_date": "2026-07-28",
              "cycle_length": 28,
              "period_length": 5,
              "status": "$status",
              "notes": null,
              "cycle_days": []
            }
        """.trimIndent()

        private fun dayJson(): String = """
            {
              "id": "remote-day",
              "cycle_id": "remote-cycle",
              "date": "2026-07-01",
              "flow": "MEDIUM",
              "pain_level": 3,
              "mood": "NORMAL",
              "temperature": null,
              "weight": null,
              "medications": null,
              "notes": null,
              "symptoms": []
            }
        """.trimIndent()
    }

    private companion object {
        // Postérieur à la date de clôture (2026-07-28) pour respecter les
        // validations de dates ajoutées en #32.
        const val TODAY = "2026-07-30"
    }
}
