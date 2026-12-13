package com.drcmind.cleaapp.data.local.session

import io.ktor.client.plugins.cookies.CookiesStorage
import io.ktor.client.plugins.cookies.fillDefaults
import io.ktor.client.plugins.cookies.matches
import io.ktor.http.Cookie
import io.ktor.http.Url
import io.ktor.util.date.getTimeMillis
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Stockage de cookies en mémoire, comme `AcceptAllCookiesStorage`, mais
 * vidable à la demande.
 *
 * Ktor ne propose pas de `clear()` sur [io.ktor.client.plugins.cookies.CookiesStorage] ;
 * or une déconnexion doit supprimer les cookies de session (#15). Ce stockage
 * reste volontairement minimal : l'API est consommée en Bearer token, les
 * cookies ne servent qu'à transmettre ce que le serveur émet.
 */
class SessionCookieStorage : CookiesStorage {

    private val mutex = Mutex()
    private val cookies = mutableListOf<Cookie>()

    override suspend fun get(requestUrl: Url): List<Cookie> = mutex.withLock {
        val now = getTimeMillis()
        cookies.removeAll { cookie -> cookie.expires?.timestamp?.let { it < now } ?: false }
        cookies.filter { it.matches(requestUrl) }
    }

    override suspend fun addCookie(requestUrl: Url, cookie: Cookie) {
        if (cookie.name.isBlank()) return
        mutex.withLock {
            cookies.removeAll { it.name == cookie.name && it.matches(requestUrl) }
            cookies.add(cookie.fillDefaults(requestUrl))
        }
    }

    /** Supprime tous les cookies (déconnexion, expiration de session). */
    suspend fun clear() {
        mutex.withLock { cookies.clear() }
    }

    override fun close() = Unit
}
