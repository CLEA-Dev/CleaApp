package com.drcmind.cleaapp.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Preuve que le plugin de logs Ktor (#14) ne peut pas écrire un jeton, un
 * cookie ou un jeton CSRF dans logcat, même au niveau `HEADERS`.
 */
class LogSanitizationTest {

    @Test
    fun `les en-tetes sensibles sont masques dans les logs`() = runTest {
        val logs = mutableListOf<String>()

        val client = HttpClient(MockEngine {
            respond(
                content = """{"ok":true}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.SetCookie, "session=secret-cookie")
            )
        }) {
            install(Logging) {
                logger = object : Logger {
                    override fun log(message: String) {
                        logs += message
                    }
                }
                level = LogLevel.HEADERS
                sanitizeHeader { header -> SensitiveHeaders.isSensitive(header) }
            }
        }

        client.get("https://clea.test/api/user") {
            header(HttpHeaders.Authorization, "Bearer super-secret-token")
            header(HttpHeaders.Cookie, "session=secret-cookie")
            header("X-XSRF-TOKEN", "secret-csrf")
            header("X-Request-Id", "visible-request-id")
        }
        client.close()

        val joined = logs.joinToString("\n")
        assertTrue("Le plugin de logs doit être actif dans ce test", joined.contains("visible-request-id"))
        listOf(
            "super-secret-token",
            "secret-cookie",
            "secret-csrf",
            "Bearer"
        ).forEach { secret ->
            assertFalse("« $secret » ne doit jamais apparaître dans les logs", joined.contains(secret))
        }
    }
}
