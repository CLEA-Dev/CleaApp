package com.drcmind.cleaapp.data.remote

import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.UnknownHostException

/**
 * Vérifie le mapping centralisé des erreurs API (#14).
 *
 * Le point sensible n'est pas seulement le code HTTP : c'est qu'aucun message
 * affiché ne contienne de détail technique (classe d'exception, URL, corps
 * brut, jeton) et que les erreurs de validation restent exploitables par champ.
 */
class ApiErrorMapperTest {

    @Test
    fun `401 devient une session expiree comprehensible`() {
        val error = ApiErrorMapper.fromResponse(
            HttpStatusCode.Unauthorized,
            """{"message":"Unauthenticated."}"""
        )

        assertEquals(ApiErrorKind.UNAUTHORIZED, error.kind)
        assertEquals(401, error.httpStatus)
        assertTrue(error.message.contains("session", ignoreCase = true))
        assertNoTechnicalDetail(error.message)
    }

    @Test
    fun `403 et 404 ne revelent pas l implementation`() {
        val forbidden = ApiErrorMapper.fromResponse(HttpStatusCode.Forbidden, "")
        val missing = ApiErrorMapper.fromResponse(HttpStatusCode.NotFound, "")

        assertEquals(ApiErrorKind.FORBIDDEN, forbidden.kind)
        assertEquals(ApiErrorKind.NOT_FOUND, missing.kind)
        assertNoTechnicalDetail(forbidden.message)
        assertNoTechnicalDetail(missing.message)
    }

    @Test
    fun `422 conserve les erreurs par champ et masque le message technique`() {
        val error = ApiErrorMapper.fromResponse(
            HttpStatusCode.UnprocessableEntity,
            """
            {
              "message": "The given data was invalid.",
              "errors": {
                "email": ["Cette adresse e-mail est déjà utilisée.", "Format invalide."],
                "password": ["Le mot de passe est trop court."]
              }
            }
            """.trimIndent()
        )

        assertEquals(ApiErrorKind.VALIDATION, error.kind)
        assertEquals(2, error.fieldErrors.getValue("email").size)
        assertEquals(listOf("Le mot de passe est trop court."), error.fieldErrors["password"])
        assertFalse("Le message anglais générique ne doit pas être affiché", error.message.contains("given data"))
        assertNoTechnicalDetail(error.message)
    }

    @Test
    fun `422 sans corps reste actionnable`() {
        val error = ApiErrorMapper.fromResponse(HttpStatusCode.UnprocessableEntity, "<html>")

        assertEquals(ApiErrorKind.VALIDATION, error.kind)
        assertTrue(error.fieldErrors.isEmpty())
        assertTrue(error.message.contains("invalide", ignoreCase = true))
        assertNoTechnicalDetail(error.message)
    }

    @Test
    fun `429 et 5xx invitent a reessayer sans jargon`() {
        val rateLimited = ApiErrorMapper.fromResponse(HttpStatusCode.TooManyRequests, "")
        val serverError = ApiErrorMapper.fromResponse(HttpStatusCode.InternalServerError, "")
        val unavailable = ApiErrorMapper.fromResponse(HttpStatusCode.ServiceUnavailable, "")

        assertEquals(ApiErrorKind.RATE_LIMITED, rateLimited.kind)
        assertEquals(ApiErrorKind.SERVER, serverError.kind)
        assertEquals(ApiErrorKind.SERVER, unavailable.kind)
        assertNoTechnicalDetail(rateLimited.message)
        assertNoTechnicalDetail(serverError.message)
        assertNoTechnicalDetail(unavailable.message)
    }

    @Test
    fun `un code inattendu ne devient pas un message technique`() {
        val error = ApiErrorMapper.fromResponse(HttpStatusCode.BadGateway, "")

        assertEquals(ApiErrorKind.SERVER, error.kind)
        assertNoTechnicalDetail(error.message)
    }

    @Test
    fun `les pannes reseau et timeouts ont des messages distincts`() {
        val offline = ApiErrorMapper.fromThrowable(UnknownHostException("clea.hercialabs.com"))
        val io = ApiErrorMapper.fromThrowable(IOException("socket closed"))
        val timeout = ApiErrorMapper.fromThrowable(HttpRequestTimeoutException("https://clea.test", 30_000))
        val connectTimeout = ApiErrorMapper.fromThrowable(ConnectTimeoutException("connect timeout", null))
        val serialization = ApiErrorMapper.fromThrowable(SerializationException("Unexpected JSON token"))

        assertEquals(ApiErrorKind.NETWORK, offline.kind)
        assertEquals(ApiErrorKind.NETWORK, io.kind)
        assertEquals(ApiErrorKind.TIMEOUT, timeout.kind)
        assertEquals(ApiErrorKind.TIMEOUT, connectTimeout.kind)
        assertNoTechnicalDetail(offline.message)
        assertNoTechnicalDetail(io.message)
        assertNoTechnicalDetail(timeout.message)
        assertNoTechnicalDetail(connectTimeout.message)
        assertNoTechnicalDetail(serialization.message)
        assertFalse("L'URL ne doit pas fuir dans le message", timeout.message.contains("clea.test"))
        assertFalse("L'hôte ne doit pas fuir dans le message", offline.message.contains("hercialabs"))
    }

    @Test
    fun `une cause inconnue est traduite sans exposer la classe`() {
        val error = ApiErrorMapper.fromThrowable(
            IllegalStateException("Null pointer at com.drcmind.cleaapp.SecretRepository")
        )

        assertEquals(ApiErrorKind.UNEXPECTED, error.kind)
        assertNoTechnicalDetail(error.message)
        assertFalse(error.message.contains("SecretRepository"))
    }

    @Test
    fun `toApiException transporte le message mais rejette l annulation`() {
        val wrapped = IOException("Connection reset").toApiException()

        assertEquals(ApiErrorKind.NETWORK, wrapped.error.kind)
        assertEquals(wrapped.error.message, wrapped.message)
        assertNull("Aucun code HTTP pour une panne réseau", wrapped.error.httpStatus)

        var cancelled = false
        try {
            CancellationException("écran quitté").toApiException()
        } catch (e: CancellationException) {
            cancelled = true
        }
        assertTrue("L'annulation de coroutine doit être propagée", cancelled)
    }

    @Test
    fun `un ApiException deja traduit n est pas re emballe`() {
        val original = ApiException(ApiError("Message clair", ApiErrorKind.VALIDATION))
        val again = original.toApiException()

        assertEquals(original, again)
    }

    private fun assertNoTechnicalDetail(message: String) {
        val forbidden = listOf(
            "Exception",
            "java.",
            "kotlin.",
            "io.ktor",
            "http://",
            "https://",
            "clea.test",
            "Bearer",
            "token",
            "SQL",
            "null"
        )
        forbidden.forEach { fragment ->
            assertFalse(
                "Le message utilisateur ne doit pas contenir « $fragment » : $message",
                message.contains(fragment, ignoreCase = true)
            )
        }
    }
}
