package com.drcmind.cleaapp.data.remote.auth

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BearerAuthPluginTest {

    private data class Captured(val path: String, val authHeaders: List<String>)

    private class FakeTokenProvider(private val token: String?) : TokenProvider {
        override suspend fun currentToken(): String? = token
    }

    private class Harness(
        token: String?,
        status: HttpStatusCode = HttpStatusCode.OK
    ) {
        val captured = mutableListOf<Captured>()
        var unauthorizedCount = 0
        val client: HttpClient = HttpClient(MockEngine { request ->
            captured += Captured(
                path = request.url.encodedPath,
                authHeaders = request.headers.getAll(HttpHeaders.Authorization) ?: emptyList()
            )
            respond(content = "", status = status)
        }) {
            expectSuccess = false
            install(BearerAuth) {
                tokenProvider = FakeTokenProvider(token)
                onUnauthorized = { unauthorizedCount++ }
            }
        }
    }

    @Test
    fun `attaches the bearer token exactly once`() = runTest {
        val harness = Harness(token = "abc123")

        harness.client.get("https://clea.test/api/cycles")

        val call = harness.captured.single()
        assertEquals("/api/cycles", call.path)
        assertEquals(listOf("Bearer abc123"), call.authHeaders)
    }

    @Test
    fun `sends no authorization header when there is no token`() = runTest {
        val harness = Harness(token = null)

        harness.client.get("https://clea.test/api/cycles")

        assertTrue(harness.captured.single().authHeaders.isEmpty())
    }

    @Test
    fun `never sends the token to public auth routes`() = runTest {
        val harness = Harness(token = "abc123")

        harness.client.post("https://clea.test/api/login") {
            header(HttpHeaders.Authorization, "Bearer stale")
        }
        harness.client.post("https://clea.test/api/register")
        harness.client.get("https://clea.test/sanctum/csrf-token")

        assertEquals(3, harness.captured.size)
        assertTrue(
            "En-tête Authorization inattendu : ${harness.captured.filter { it.authHeaders.isNotEmpty() }}",
            harness.captured.all { it.authHeaders.isEmpty() }
        )
    }

    @Test
    fun `replaces a manually set authorization header instead of duplicating it`() = runTest {
        val harness = Harness(token = "new-token")

        harness.client.get("https://clea.test/api/dashboard/cycle") {
            header(HttpHeaders.Authorization, "Bearer old-token")
        }

        assertEquals(listOf("Bearer new-token"), harness.captured.single().authHeaders)
    }

    @Test
    fun `expires the session on 401 when a token was sent`() = runTest {
        val harness = Harness(token = "expired", status = HttpStatusCode.Unauthorized)

        harness.client.get("https://clea.test/api/cycles")

        assertEquals(1, harness.unauthorizedCount)
    }

    @Test
    fun `does not expire the session on 401 without token`() = runTest {
        val harness = Harness(token = null, status = HttpStatusCode.Unauthorized)

        harness.client.post("https://clea.test/api/login")

        assertEquals(0, harness.unauthorizedCount)
    }

    @Test
    fun `does not expire the session when the call succeeds`() = runTest {
        val harness = Harness(token = "valid", status = HttpStatusCode.OK)

        harness.client.get("https://clea.test/api/dashboard/cycle")

        assertEquals(0, harness.unauthorizedCount)
    }
}
