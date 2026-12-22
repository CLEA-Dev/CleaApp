package com.drcmind.cleaapp.data.remote.api

import com.drcmind.cleaapp.data.remote.ApiErrorMapper
import com.drcmind.cleaapp.data.remote.ApiException
import com.drcmind.cleaapp.data.remote.dto.*
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess

/**
 * Endpoints d'accueil V1 (#23) : tableau de bord temps réel et bibliothèque
 * de contenus. Les erreurs HTTP sont traduites avant décodage, comme pour
 * [MenstrualApiService] : un 401 ne doit jamais devenir un écran vide.
 */
class HomeApiService(private val client: HttpClient) {

    suspend fun getDashboard(): HomeDashboardDto =
        client.get("api/dashboard").decodeOrThrow()

    suspend fun getCategories(): ContentCategoriesEnvelopeDto =
        client.get("api/content/categories").decodeOrThrow()

    suspend fun getArticles(category: String? = null): ContentListEnvelopeDto =
        client.get("api/content/articles") {
            category?.let { parameter("category", it) }
        }.decodeOrThrow()

    suspend fun getArticle(slug: String): ContentArticleEnvelopeDto =
        client.get("api/content/articles/$slug").decodeOrThrow()

    private suspend inline fun <reified T> HttpResponse.decodeOrThrow(): T {
        if (!status.isSuccess()) {
            val rawBody = runCatching { bodyAsText() }.getOrDefault("")
            throw ApiException(ApiErrorMapper.fromResponse(status, rawBody))
        }
        return body()
    }
}
