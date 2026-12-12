package com.drcmind.cleaapp.data.remote

import com.drcmind.cleaapp.data.model.Mood
import com.drcmind.cleaapp.data.remote.api.AuthApi
import com.drcmind.cleaapp.data.remote.api.MenstrualApiService
import com.drcmind.cleaapp.data.remote.dto.CycleDayRequestDto
import com.drcmind.cleaapp.data.remote.dto.LoginRequestDto
import com.drcmind.cleaapp.data.remote.dto.UpdateCycleRequestDto
import com.drcmind.cleaapp.data.remote.dto.UpdatePasswordRequestDto
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * Vérifie ce que l'app envoie réellement au back-end : méthode HTTP, chemin et
 * corps JSON. Ces tests auraient attrapé le PATCH du mot de passe et les
 * durées sérialisées en chaînes (#4).
 */
class ApiRequestContractTest {

    private data class Captured(
        val method: HttpMethod,
        val path: String,
        val body: String
    )

    private class Harness {
        val captured = mutableListOf<Captured>()

        val client = HttpClient(MockEngine { request ->
            captured += Captured(
                method = request.method,
                path = request.url.encodedPath,
                body = request.body.toByteArray().decodeToString()
            )
            respond(
                content = """{"id":"x","cycle_id":"c1","date":"2026-12-01","flow":"MEDIUM","status":"ACTIVE","start_date":"2026-12-01"}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json")
            )
        }) {
            install(ContentNegotiation) { json(NetworkJson) }
            defaultRequest { url("https://clea.test/") }
        }

        val menstrual = MenstrualApiService(client)
        val auth = AuthApi(client)
    }

    private fun Captured.json() = Json.parseToJsonElement(body).jsonObject

    @Test
    fun `complete cycle envoie des entiers`() = runTest {
        val harness = Harness()

        harness.menstrual.completeCycle("c1", "2026-12-28", 28, 5)

        val request = harness.captured.single()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("/api/cycles/c1/complete", request.path)

        val body = request.json()
        assertEquals(JsonPrimitive(28), body["cycle_length"])
        assertEquals(JsonPrimitive(5), body["period_length"])
        assertEquals(JsonPrimitive("2026-12-28"), body["end_date"])
    }

    @Test
    fun `mise a jour de cycle envoie des entiers`() = runTest {
        val harness = Harness()

        harness.menstrual.updateCycle("c1", UpdateCycleRequestDto(cycleLength = 30, periodLength = 4))

        val request = harness.captured.single()
        assertEquals(HttpMethod.Put, request.method)
        assertEquals("/api/cycles/c1", request.path)

        val body = request.json()
        assertEquals(JsonPrimitive(30), body["cycle_length"])
        assertEquals(JsonPrimitive(4), body["period_length"])
        // PUT partiel : les champs non fournis sont omis, pas envoyés à null.
        assertFalse(body.containsKey("end_date"))
        assertFalse(body.containsKey("notes"))
    }

    @Test
    fun `saisie quotidienne envoie NORMAL et des types corrects`() = runTest {
        val harness = Harness()

        harness.menstrual.addCycleDay(
            "c1",
            CycleDayRequestDto(
                date = "2026-12-01",
                flow = "MEDIUM",
                painLevel = 4,
                mood = Mood.NORMAL.name,
                symptomIds = listOf("s1")
            )
        )

        val request = harness.captured.single()
        assertEquals("/api/cycles/c1/days", request.path)

        val body = request.json()
        assertEquals(JsonPrimitive("NORMAL"), body["mood"])
        assertEquals(JsonPrimitive(4), body["pain_level"])
        assertEquals(JsonArray(listOf(JsonPrimitive("s1"))), body["symptom_ids"])
        assertFalse("La température non saisie doit être omise", body.containsKey("temperature"))
    }

    @Test
    fun `changement de mot de passe utilise PUT`() = runTest {
        val harness = Harness()

        harness.auth.updatePassword(UpdatePasswordRequestDto("Ancien1!", "Nouveau1!", "Nouveau1!"))

        val request = harness.captured.single()
        assertEquals(HttpMethod.Put, request.method)
        assertEquals("/api/user/password", request.path)

        val body = request.json()
        assertEquals(JsonPrimitive("Ancien1!"), body["current_password"])
        assertEquals(JsonPrimitive("Nouveau1!"), body["new_password"])
    }

    @Test
    fun `le login ne demande plus de jeton CSRF`() = runTest {
        val harness = Harness()

        harness.auth.login(LoginRequestDto("test@clea.com", "Secret1!"))

        val request = harness.captured.single()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("/api/login", request.path)
        assertEquals("test@clea.com", request.json()["email"]?.let { (it as JsonPrimitive).content })
    }
}
