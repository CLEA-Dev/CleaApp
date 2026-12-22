package com.drcmind.cleaapp.ui.home

import com.drcmind.cleaapp.domain.model.ContentArticle
import com.drcmind.cleaapp.domain.model.ContentCategory
import com.drcmind.cleaapp.domain.model.DailyMessage
import com.drcmind.cleaapp.domain.model.HomeDashboard
import com.drcmind.cleaapp.domain.repository.HomeRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

private class FakeHomeRepository : HomeRepository {
    var dashboardResult: Result<HomeDashboard> = Result.success(
        HomeDashboard(message = DailyMessage(title = "Astuce", body = "Conseil réel"))
    )
    var categoriesResult: Result<List<ContentCategory>> = Result.success(emptyList())
    var articlesResult: Result<List<ContentArticle>> = Result.success(
        listOf(ContentArticle(id = "1", title = "Article", slug = "article"))
    )
    var articleResult: Result<ContentArticle> = Result.success(
        ContentArticle(id = "1", title = "Article", slug = "article", bodyMarkdown = "# Texte")
    )
    val requestedCategories = mutableListOf<String?>()

    override suspend fun getDashboard(): Result<HomeDashboard> = dashboardResult

    override suspend fun getCategories(): Result<List<ContentCategory>> = categoriesResult

    override suspend fun getArticles(category: String?): Result<List<ContentArticle>> {
        requestedCategories += category
        return articlesResult
    }

    override suspend fun getArticle(slug: String): Result<ContentArticle> = articleResult
}

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeHomeRepository()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `l astuce du jour vient du dashboard au demarrage`() = runTest(dispatcher) {
        val viewModel = HomeViewModel(repository)
        advanceUntilIdle()

        assertEquals("Astuce", viewModel.state.value.dashboard?.message?.title)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `une erreur reseau est affichee et non deguisee en etat vide`() = runTest(dispatcher) {
        repository.dashboardResult = Result.failure(IOException("Serveur indisponible"))

        val viewModel = HomeViewModel(repository)
        advanceUntilIdle()

        assertNull(viewModel.state.value.dashboard)
        assertEquals("Serveur indisponible", viewModel.state.value.error)
    }

    @Test
    fun `les cartes Guides et Planning chargent leurs articles`() = runTest(dispatcher) {
        val viewModel = HomeViewModel(repository)
        advanceUntilIdle()

        viewModel.loadArticles(null)
        viewModel.loadArticles("planning-familial")
        advanceUntilIdle()

        assertEquals(listOf(null, "planning-familial"), repository.requestedCategories)
        assertEquals("Article", viewModel.state.value.articles.first().title)
        assertNull(viewModel.state.value.libraryError)
    }

    @Test
    fun `une liste vide pour raison d erreur remonte l erreur`() = runTest(dispatcher) {
        repository.articlesResult = Result.failure(IOException("Impossible de charger les articles."))
        val viewModel = HomeViewModel(repository)
        advanceUntilIdle()

        viewModel.loadArticles("planning-familial")
        advanceUntilIdle()

        assertTrue(viewModel.state.value.articles.isEmpty())
        assertEquals("Impossible de charger les articles.", viewModel.state.value.libraryError)
    }

    @Test
    fun `un article ouvert est charge avec son corps`() = runTest(dispatcher) {
        val viewModel = HomeViewModel(repository)
        advanceUntilIdle()

        viewModel.loadArticle("article")
        advanceUntilIdle()

        assertEquals("# Texte", viewModel.state.value.article?.bodyMarkdown)
        assertNull(viewModel.state.value.articleError)
    }
}
