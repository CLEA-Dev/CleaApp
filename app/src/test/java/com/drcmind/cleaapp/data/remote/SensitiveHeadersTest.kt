package com.drcmind.cleaapp.data.remote

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Vérifie la liste d'en-têtes masqués dans les logs Ktor (#14).
 */
class SensitiveHeadersTest {

    @Test
    fun `les secrets d authentification sont masques`() {
        listOf(
            "Authorization",
            "authorization",
            "Proxy-Authorization",
            "Cookie",
            "Set-Cookie",
            "X-XSRF-TOKEN",
            "x-csrf-token"
        ).forEach { header ->
            assertTrue("$header doit être masqué", SensitiveHeaders.isSensitive(header))
        }
    }

    @Test
    fun `les en-tetes ordinaires restent visibles pour le diagnostic`() {
        listOf("Accept", "Content-Type", "User-Agent", "X-Request-Id").forEach { header ->
            assertFalse("$header n'est pas sensible", SensitiveHeaders.isSensitive(header))
        }
    }
}
