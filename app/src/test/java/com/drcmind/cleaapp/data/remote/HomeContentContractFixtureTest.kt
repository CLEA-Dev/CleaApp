package com.drcmind.cleaapp.data.remote

import com.drcmind.cleaapp.data.remote.dto.ContentArticleEnvelopeDto
import com.drcmind.cleaapp.data.remote.dto.ContentCategoriesEnvelopeDto
import com.drcmind.cleaapp.data.remote.dto.ContentListEnvelopeDto
import com.drcmind.cleaapp.data.remote.dto.HomeDashboardDto
import com.drcmind.cleaapp.data.remote.dto.toDomain
import com.drcmind.cleaapp.data.remote.dto.toHomeDashboard
import kotlinx.serialization.decodeFromString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contrats de lecture (#23/#5) vérifiés sur des fixtures JSON représentatives
 * des réponses Laravel. Un changement de forme casse ici avant de casser l'UI.
 */
class HomeContentContractFixtureTest {

    private fun fixture(name: String): String {
        val stream = javaClass.classLoader?.getResourceAsStream("fixtures/$name")
            ?: error("Fixture manquante : fixtures/$name")
        return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    @Test
    fun `dashboard home se deserialise et se mappe`() {
        val dto = NetworkJson.decodeFromString<HomeDashboardDto>(fixture("home_dashboard.json"))

        val dashboard = dto.toHomeDashboard()

        assertEquals("2026-09-20", dashboard.date)
        assertEquals("Douceur", dashboard.message?.title)
        assertEquals("Les jours de règles...", dashboard.message?.body)
        assertEquals(12, dashboard.nextPeriod?.daysUntil)
        assertEquals("2026-10-02", dashboard.nextPeriod?.predictedStart)
        assertEquals("2026-09-18", dashboard.nextPeriod?.predictedOvulation)
        assertEquals(83.5f, dashboard.nextPeriod?.confidence)
        assertEquals(7, dashboard.todayTasks?.total)
        assertEquals(2, dashboard.todayTasks?.done)
        assertEquals("Prendre ma vitamine", dashboard.todayTasks?.items?.firstOrNull()?.title)
        assertEquals("comprendre-mon-cycle", dashboard.recommendedArticle?.slug)
        assertEquals(2, dashboard.unreadNotificationsCount)
        assertFalse(dashboard.fromCache)
    }

    @Test
    fun `categories de contenu se deserialisent`() {
        val dto = NetworkJson.decodeFromString<ContentCategoriesEnvelopeDto>(
            fixture("content_categories.json")
        )

        assertTrue(dto.success)
        assertEquals(1, dto.data.size)
        val category = dto.data.first().toDomain()
        assertEquals("cycle-menstruel", category.slug)
        assertEquals("Cycle menstruel", category.name)
        assertEquals(2, category.publishedArticlesCount)
        assertEquals("cycle", category.icon)
    }

    @Test
    fun `liste articles se deserialise avec categorie imbriquee`() {
        val dto = NetworkJson.decodeFromString<ContentListEnvelopeDto>(
            fixture("content_articles.json")
        )

        assertTrue(dto.success)
        assertEquals(1, dto.data.size)
        val article = dto.data.first().toDomain()
        assertEquals("comprendre-son-cycle", article.slug)
        assertEquals("Comprendre son cycle", article.title)
        assertEquals("Les bases du cycle.", article.excerpt)
        assertEquals("Cycle menstruel", article.categoryName)
        assertEquals(4, article.readingTimeMinutes)
        assertNotNull(article.bodyMarkdown)
    }

    @Test
    fun `detail article se deserialise`() {
        val dto = NetworkJson.decodeFromString<ContentArticleEnvelopeDto>(
            fixture("content_article_detail.json")
        )

        assertTrue(dto.success)
        val article = dto.data?.toDomain()
        assertNotNull(article)
        assertEquals("comprendre-son-cycle", article?.slug)
        assertEquals("Cycle menstruel", article?.categoryName)
        assertTrue(article?.bodyMarkdown?.contains("# Cycle") == true)
    }
}
