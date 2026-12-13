package com.drcmind.cleaapp.data.remote

import io.ktor.http.HttpHeaders

/**
 * En-têtes qui ne doivent jamais apparaître en clair dans logcat (#14).
 *
 * La liste couvre le jeton Sanctum, les cookies de session et les jetons CSRF.
 * La comparaison est insensible à la casse car les clients HTTP normalisent
 * parfois la casse différemment.
 */
object SensitiveHeaders {

    private val names = setOf(
        HttpHeaders.Authorization,
        HttpHeaders.ProxyAuthorization,
        HttpHeaders.Cookie,
        HttpHeaders.SetCookie,
        "X-XSRF-TOKEN",
        "X-CSRF-TOKEN"
    )

    fun isSensitive(headerName: String): Boolean =
        names.any { it.equals(headerName, ignoreCase = true) }
}
