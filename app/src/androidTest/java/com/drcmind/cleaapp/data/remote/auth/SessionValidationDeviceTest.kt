package com.drcmind.cleaapp.data.remote.auth

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.drcmind.cleaapp.data.remote.NetworkJson
import com.drcmind.cleaapp.data.remote.api.AuthApi
import com.drcmind.cleaapp.data.repository.RemoteSessionValidator
import com.drcmind.cleaapp.domain.model.SessionValidation
import com.drcmind.cleaapp.domain.repository.LocalSessionPurger
import com.drcmind.cleaapp.domain.repository.SessionIdentityWriter
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.serialization.kotlinx.json.json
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
 * Preuve sur le vrai moteur Android (Pixel 4a, API 33) : la validation de
 * session au démarrage distingue bien un 200 d'un 401 (#13).
 */
@RunWith(AndroidJUnit4::class)
class SessionValidationDeviceTest {

    private lateinit var server: MockWebServer
    private lateinit var client: HttpClient
    private lateinit var identity: RecordingIdentityWriter
    private lateinit var purger: CountingPurger
    private lateinit var validator: RemoteSessionValidator

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = HttpClient(Android) {
            expectSuccess = false
            install(ContentNegotiation) { json(NetworkJson) }
            defaultRequest { url(server.url("/").toString()) }
        }
        identity = RecordingIdentityWriter()
        purger = CountingPurger()
        validator = RemoteSessionValidator(
            api = AuthApi(client, baseUrl = server.url("/").toString().trimEnd('/')),
            identityWriter = identity,
            sessionPurger = purger
        )
    }

    @After
    fun tearDown() {
        client.close()
        server.shutdown()
    }

    @Test
    fun jetonAccepteValideLaSession() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("""{"id":"1","name":"Ada","email":"ada@clea.com"}""")
        )

        val result = validator.validateSession()

        assertEquals(SessionValidation.VALID, result)
        assertEquals("Ada", identity.savedName)
        assertEquals(0, purger.calls)
    }

    @Test
    fun jetonRejetePurgeLaSessionLocale() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setHeader("Content-Type", "application/json")
                .setBody("""{"message":"Unauthenticated."}""")
        )

        val result = validator.validateSession()

        assertEquals(SessionValidation.INVALID, result)
        assertEquals(1, purger.calls)
        assertNull(identity.savedName)
    }
}

private class RecordingIdentityWriter : SessionIdentityWriter {
    var savedName: String? = null
        private set

    override suspend fun saveUser(name: String, email: String) {
        savedName = name
    }
}

private class CountingPurger : LocalSessionPurger {
    var calls = 0
        private set

    override suspend fun purge() {
        calls++
    }
}
