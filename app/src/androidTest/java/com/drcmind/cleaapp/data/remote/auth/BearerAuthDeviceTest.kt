package com.drcmind.cleaapp.data.remote.auth

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Preuve sur le vrai moteur Android (Pixel 4a, API 33) : le plugin ajoute
 * l'en-tête Bearer et la session expire sur 401.
 */
@RunWith(AndroidJUnit4::class)
class BearerAuthDeviceTest {

    private lateinit var server: MockWebServer
    private var unauthorizedCount = 0

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        unauthorizedCount = 0
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun clientFor(token: String?): HttpClient = HttpClient(Android) {
        expectSuccess = false
        install(BearerAuth) {
            tokenProvider = TokenProvider { token }
            onUnauthorized = { unauthorizedCount++ }
        }
    }

    @Test
    fun realEngineAttachesBearerToken() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("[]"))

        val client = clientFor("device-token")
        try {
            client.get(server.url("/api/cycles").toString())

            val request = server.takeRequest()
            assertEquals("Bearer device-token", request.getHeader("Authorization"))
            assertEquals("/api/cycles", request.path)
        } finally {
            client.close()
        }
    }

    @Test
    fun realEngineSendsNoHeaderWithoutToken() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401))

        val client = clientFor(null)
        try {
            client.get(server.url("/api/user").toString())

            val request = server.takeRequest()
            assertNull(request.getHeader("Authorization"))
            assertEquals(0, unauthorizedCount)
        } finally {
            client.close()
        }
    }

    @Test
    fun realEngineExpiresSessionOn401WithToken() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"message":"Unauthenticated."}"""))

        val client = clientFor("expired-token")
        try {
            val response = client.get(server.url("/api/dashboard/cycle").toString())

            assertEquals(HttpStatusCode.Unauthorized.value, response.status.value)
            assertEquals(1, unauthorizedCount)
        } finally {
            client.close()
        }
    }
}
