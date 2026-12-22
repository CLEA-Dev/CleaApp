package com.drcmind.cleaapp.data.repository

import com.drcmind.cleaapp.data.remote.NetworkJson
import com.drcmind.cleaapp.data.remote.api.HomeApiService
import com.drcmind.cleaapp.data.remote.dto.toHomeDashboard
import com.drcmind.cleaapp.domain.model.ContentCategory
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.fullPath
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

private const val DASHBOARD_JSON = """
{
  "success": true,
  "data": {
    "date": "2026-09-20",
    "clea_message": {"id": "m1", "title": "Douceur", "body": "Les jours de règles..."},
    "next_period": {
      "predicted_period_start": "2026-10-02",
      "predicted_ovulation": "2026-09-18",
      "days_until": 12,
      "confidence": 83.5
    },
    "today_tasks": {"items": [{"id": "t1", "title": "Prendre ma vitamine"}], "total": 7, "done": 2},
    "recommended_article": {"id": "a1", "title": "Comprendre mon cycle", "slug": "comprendre-mon-cycle"},
    "unread_notifications_count": 2
  },
  "unread_notifications_count": 2
}
"""

private const val ARTICLES_JSON = """
{"success": true, "data": [
  {"id": "a1", "title": "Guide", "slug": "guide", "excerpt": "Extrait", "reading_time_minutes": 4,
   "category": {"name": "Planning familial", "slug": "planning-familial"}}
]}
"""

private const val CATEGORIES_JSON = """
{"success": true, "data": [
  {"id": "c1", "name": "Planning familial", "slug": "planning-familial", "published_articles_count": 1}
]}
"""

/** Contrat V1 (#23) : un seul appel d'accueil, cache explicite, erreurs visibles. */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeRepositoryTest {

    @Test
    fun `le dashboard mappe le contrat GET api dashboard`() = runTest {
        val response = NetworkJson.decodeFromString<com.drcmind.cleaapp.data.remote.dto.HomeDashboardDto>(DASHBOARD_JSON)
        val dashboard = response.toHomeDashboard()

        assertEquals("Douceur", dashboard.message?.title)
        assertEquals("Les jours de règles...", dashboard.message?.body)
        assertEquals(12, dashboard.nextPeriod?.daysUntil)
        assertEquals("2026-10-02", dashboard.nextPeriod?.predictedStart)
        assertEquals(7, dashboard.todayTasks?.total)
        assertEquals(2, dashboard.todayTasks?.done)
        assertEquals("comprendre-mon-cycle", dashboard.recommendedArticle?.slug)
        assertEquals(2, dashboard.unreadNotificationsCount)
        assertFalse(dashboard.fromCache)
    }

    @Test
    fun `le cache sert une derniere reponse reussie hors ligne`() = runTest {
        var call = 0
        val api = HomeApiService(
            HttpClient(MockEngine { request ->
                assertEquals("/api/dashboard", request.url.fullPath)
                call++
                if (call == 1) {
                    respond(
                        content = DASHBOARD_JSON,
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                    )
                } else {
                    throw IOException("réseau indisponible")
                }
            }) {
                install(ContentNegotiation) { json(NetworkJson) }
            }
        )
        val repository = HomeRepositoryImpl(api, InMemoryHomeCache())

        assertTrue(repository.getDashboard().isSuccess)
        val offline = repository.getDashboard()

        assertTrue(offline.isSuccess)
        assertTrue(offline.getOrThrow().fromCache)
        assertEquals("Douceur", offline.getOrThrow().message?.title)
    }

    @Test
    fun `une erreur sans cache reste une erreur`() = runTest {
        val api = HomeApiService(
            HttpClient(MockEngine { respond("{\"message\":\"Unauthenticated.\"}", HttpStatusCode.Unauthorized) }) {
                install(ContentNegotiation) { json(NetworkJson) }
            }
        )
        val repository = HomeRepositoryImpl(api, InMemoryHomeCache())

        val result = repository.getDashboard()

        assertTrue(result.isFailure)
    }

    @Test
    fun `les articles sont filtres par categorie et mappes`() = runTest {
        val api = HomeApiService(
            HttpClient(MockEngine { request ->
                assertEquals("/api/content/articles", request.url.encodedPath)
                assertEquals("planning-familial", request.url.parameters["category"])
                respond(
                    content = ARTICLES_JSON,
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
            }) {
                install(ContentNegotiation) { json(NetworkJson) }
            }
        )
        val repository = HomeRepositoryImpl(api, InMemoryHomeCache())

        val articles = repository.getArticles("planning-familial").getOrThrow()

        assertEquals(1, articles.size)
        assertEquals("Planning familial", articles.first().categoryName)
        assertEquals("guide", articles.first().slug)
    }

    @Test
    fun `les categories sont mappes pour les cartes V1`() = runTest {
        val api = HomeApiService(
            HttpClient(MockEngine {
                respond(
                    content = CATEGORIES_JSON,
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
            }) {
                install(ContentNegotiation) { json(NetworkJson) }
            }
        )
        val repository = HomeRepositoryImpl(api, InMemoryHomeCache())

        val categories: List<ContentCategory> = repository.getCategories().getOrThrow()

        assertEquals("planning-familial", categories.first().slug)
        assertEquals("Planning familial", categories.first().name)
    }
}
