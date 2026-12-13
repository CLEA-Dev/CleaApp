package com.drcmind.cleaapp.data.repository

import com.drcmind.cleaapp.data.remote.NetworkJson
import com.drcmind.cleaapp.data.remote.api.AuthApi
import com.drcmind.cleaapp.domain.model.SessionValidation
import com.drcmind.cleaapp.domain.repository.LocalSessionPurger
import com.drcmind.cleaapp.domain.repository.SessionIdentityWriter
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

/**
 * Preuves de la validation de session (#13) sans serveur réel :
 * 200 → valide, 401 → invalide + purge, 5xx → erreur serveur, coupure → réseau.
 */
class RemoteSessionValidatorTest {

    @Test
    fun `200 valide la session et rafraichit l identite`() = runTest {
        val harness = Harness {
            respond(
                content = """{"id":"1","name":"Ada","email":"ada@clea.com"}""",
                status = HttpStatusCode.OK,
                headers = jsonHeaders
            )
        }

        val result = harness.validator.validateSession()

        assertEquals(SessionValidation.VALID, result)
        assertEquals("Ada", harness.identity.savedName)
        assertEquals("ada@clea.com", harness.identity.savedEmail)
        assertEquals(0, harness.purger.calls)
        harness.close()
    }

    @Test
    fun `401 invalide la session et purge le local`() = runTest {
        val harness = Harness {
            respond(
                content = """{"message":"Unauthenticated."}""",
                status = HttpStatusCode.Unauthorized,
                headers = jsonHeaders
            )
        }

        val result = harness.validator.validateSession()

        assertEquals(SessionValidation.INVALID, result)
        assertEquals(1, harness.purger.calls)
        assertNull(harness.identity.savedName)
        harness.close()
    }

    @Test
    fun `500 ne deconnecte pas et signale une erreur serveur`() = runTest {
        val harness = Harness {
            respond(
                content = """{"message":"Server error"}""",
                status = HttpStatusCode.InternalServerError,
                headers = jsonHeaders
            )
        }

        val result = harness.validator.validateSession()

        assertEquals(SessionValidation.SERVER_ERROR, result)
        assertEquals(0, harness.purger.calls)
        harness.close()
    }

    @Test
    fun `coupure reseau ne deconnecte pas`() = runTest {
        val harness = Harness {
            throw IOException("hors ligne")
        }

        val result = harness.validator.validateSession()

        assertEquals(SessionValidation.NETWORK_ERROR, result)
        assertEquals(0, harness.purger.calls)
        harness.close()
    }

    @Test
    fun `reponse 200 illisible reste une session valide`() = runTest {
        val harness = Harness {
            respond(
                content = "pas du json",
                status = HttpStatusCode.OK,
                headers = jsonHeaders
            )
        }

        val result = harness.validator.validateSession()

        assertEquals(SessionValidation.VALID, result)
        assertEquals(0, harness.purger.calls)
        harness.close()
    }

    private class Harness(
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData
    ) {
        val identity = FakeIdentityWriter()
        val purger = FakePurger()
        private val client = HttpClient(MockEngine(handler)) {
            expectSuccess = false
            install(ContentNegotiation) { json(NetworkJson) }
            defaultRequest { url("https://clea.test/") }
        }

        val validator = RemoteSessionValidator(
            api = AuthApi(client, baseUrl = "https://clea.test"),
            identityWriter = identity,
            sessionPurger = purger
        )

        fun close() = client.close()
    }

    private companion object {
        val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
    }
}

private class FakeIdentityWriter : SessionIdentityWriter {
    var savedName: String? = null
    var savedEmail: String? = null

    override suspend fun saveUser(name: String, email: String) {
        savedName = name
        savedEmail = email
    }
}

private class FakePurger : LocalSessionPurger {
    var calls = 0
        private set

    override suspend fun purge() {
        calls++
    }
}
