package com.drcmind.cleaapp.data.repository

import com.drcmind.cleaapp.data.remote.ApiErrorKind
import com.drcmind.cleaapp.data.remote.ApiException
import com.drcmind.cleaapp.data.remote.NetworkJson
import com.drcmind.cleaapp.data.remote.api.MenstrualApiService
import com.drcmind.cleaapp.data.sync.ApiSyncRemote
import com.drcmind.cleaapp.data.sync.CycleSyncPayload
import com.drcmind.cleaapp.data.sync.RoomOutboxStore
import com.drcmind.cleaapp.domain.model.OutboxEntityType
import com.drcmind.cleaapp.domain.repository.NoopSyncScheduler
import com.drcmind.cleaapp.domain.sync.SyncEngine
import com.drcmind.cleaapp.domain.sync.SyncRunResult
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * Saisie et édition de cycles antérieurs, hors ligne puis synchronisés (#32).
 *
 * Vérifie que les mutations passent bien par l'outbox et que les erreurs de
 * validation sont explicites au lieu d'être remplacées par 28/5.
 */
class PreviousCyclesTest {

    private val dao = FakeMenstrualDao()
    private val backend = FakeBackend()

    private fun repository() = MenstrualRepositoryImpl(
        api = MenstrualApiService(backend.client),
        dao = dao,
        syncScheduler = NoopSyncScheduler,
        clock = { 1_000L }
    ) { TODAY }

    private fun engine() = SyncEngine(
        RoomOutboxStore(dao, clock = { 2_000L }),
        ApiSyncRemote(MenstrualApiService(backend.client), dao)
    )

    @Test
    fun `cycle anteieur edition hors ligne puis synchronise`() = runTest {
        backend.offline = true
        val repository = repository()

        val cycle = repository.createCycle("2026-05-10", "Cycle de mai").getOrThrow()
        repository.addCycleDay(
            cycleId = cycle.id,
            date = "2026-05-10",
            flow = "MEDIUM",
            painLevel = 3,
            mood = "NORMAL",
            temperature = null,
            weight = null,
            medications = null,
            notes = null,
            symptomIds = emptyList()
        ).getOrThrow()
        repository.updateCycle(
            id = cycle.id,
            startDate = "2026-05-11",
            endDate = "2026-06-07",
            cycleLength = 28,
            periodLength = 5,
            status = null,
            notes = "Ajusté"
        ).getOrThrow()

        val pending = dao.getPendingOutbox()
        assertEquals(2, pending.size)
        val cycleOperation = pending.single { it.entityType == OutboxEntityType.CYCLE.name }
        val payload = NetworkJson.decodeFromString<CycleSyncPayload>(cycleOperation.payload)
        assertEquals("2026-05-11", payload.startDate)
        assertEquals("2026-06-07", payload.endDate)
        assertEquals(28, payload.cycleLength)
        assertEquals(5, payload.periodLength)
        assertEquals("Ajusté", payload.notes)
        assertEquals(1, dao.getDaysForCycle(cycle.id).size)

        backend.offline = false
        assertEquals(SyncRunResult.Completed, engine().syncOnce())

        val put = backend.captured.single { it.method == HttpMethod.Put && it.path == "/api/cycles/remote-cycle" }
        val body = Json.parseToJsonElement(put.body).jsonObject
        assertEquals("2026-05-11", body["start_date"]?.toString()?.trim('"'))
        assertEquals("2026-06-07", body["end_date"]?.toString()?.trim('"'))
        assertEquals(28, body["cycle_length"]?.toString()?.toInt())
        assertEquals(5, body["period_length"]?.toString()?.toInt())
        assertTrue(dao.getPendingOutbox().isEmpty())
    }

    @Test
    fun `dates et durees invalides renvoient une erreur de validation sans ecrire dans l outbox`() = runTest {
        val repository = repository()
        backend.offline = true

        val invalidStarts = listOf("2026-07-31", "2026-02-30", "1899-01-01", "10/05/2026")
        invalidStarts.forEach { raw ->
            assertValidationFailure(repository.createCycle(raw, null), "start=$raw")
        }
        assertTrue(dao.getAllCycles().isEmpty())
        assertTrue(dao.getPendingOutbox().isEmpty())

        val cycle = repository.createCycle("2026-05-10", null).getOrThrow()
        assertValidationFailure(
            repository.updateCycle(cycle.id, startDate = "2026-05-20", endDate = "2026-05-18", cycleLength = null, periodLength = null, status = null, notes = null),
            "end before start"
        )
        assertValidationFailure(
            repository.updateCycle(cycle.id, startDate = null, endDate = null, cycleLength = 0, periodLength = null, status = null, notes = null),
            "cycle_length=0"
        )
        assertValidationFailure(
            repository.updateCycle(cycle.id, startDate = null, endDate = null, cycleLength = null, periodLength = 31, status = null, notes = null),
            "period_length=31"
        )
        assertValidationFailure(
            repository.completeCycle(cycle.id, "2026-05-20", 50, 5),
            "incohérence cycle_length"
        )
        assertValidationFailure(
            repository.addCycleDay(cycle.id, "2026-07-31", "MEDIUM", null, null, null, null, null, null, emptyList()),
            "journée future"
        )

        assertEquals("ACTIVE", dao.getCycleById(cycle.id)?.status)
        assertEquals(1, dao.getPendingOutbox().size)
    }

    @Test
    fun `supprimer un cycle jamais synchronise ne laisse aucune operation`() = runTest {
        backend.offline = true
        val repository = repository()

        val cycle = repository.createCycle("2026-05-10", null).getOrThrow()
        repository.deleteCycle(cycle.id).getOrThrow()

        assertTrue(dao.getAllCycles().isEmpty())
        assertTrue(dao.getPendingOutbox().isEmpty())
        assertFalse(backend.captured.any { it.method != HttpMethod.Get })
    }

    private fun assertValidationFailure(result: Result<*>, context: String) {
        val error = result.exceptionOrNull()
        assertTrue("$context devait échouer", error is ApiException)
        assertEquals(
            "$context devait être une erreur de validation",
            ApiErrorKind.VALIDATION,
            (error as ApiException).error.kind
        )
        assertTrue("Message utilisateur attendu", error.error.message.isNotBlank())
    }

    private data class CapturedRequest(
        val method: HttpMethod,
        val path: String,
        val body: String
    )

    private class FakeBackend {
        var offline = false
        val captured = mutableListOf<CapturedRequest>()

        val client = HttpClient(MockEngine { request ->
            captured += CapturedRequest(
                method = request.method,
                path = request.url.encodedPath,
                body = request.body.toByteArray().decodeToString()
            )
            if (offline) throw IOException("Réseau indisponible")

            val path = request.url.encodedPath
            respondJson(
                when {
                    request.method == HttpMethod.Post && path == "/api/cycles" ->
                        cycleJson("remote-cycle", "ACTIVE", startDate = "2026-05-11")
                    request.method == HttpMethod.Put && path == "/api/cycles/remote-cycle" ->
                        cycleJson("remote-cycle", "ACTIVE", startDate = "2026-05-11")
                    request.method == HttpMethod.Post && path == "/api/cycles/remote-cycle/days" ->
                        dayJson()
                    request.method == HttpMethod.Get && path == "/api/cycles" -> "[]"
                    else -> """{"message":"Unexpected"}"""
                },
                if (request.method == HttpMethod.Post && path == "/api/cycles") {
                    HttpStatusCode.Created
                } else {
                    HttpStatusCode.OK
                }
            )
        }) {
            install(ContentNegotiation) { json(NetworkJson) }
            defaultRequest { url("https://clea.test/") }
        }

        private fun MockRequestHandleScope.respondJson(
            content: String,
            status: HttpStatusCode
        ): HttpResponseData = respond(
            content = content,
            status = status,
            headers = headersOf(HttpHeaders.ContentType, "application/json")
        )

        private fun cycleJson(id: String, status: String, startDate: String): String = """
            {
              "id": "$id",
              "start_date": "$startDate",
              "end_date": "2026-06-07",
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
              "date": "2026-05-11",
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
        const val TODAY = "2026-07-30"
    }
}
