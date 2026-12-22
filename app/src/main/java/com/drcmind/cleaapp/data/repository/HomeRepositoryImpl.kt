package com.drcmind.cleaapp.data.repository

import com.drcmind.cleaapp.data.remote.api.HomeApiService
import com.drcmind.cleaapp.data.remote.dto.toDomain
import com.drcmind.cleaapp.data.remote.dto.toHomeDashboard
import com.drcmind.cleaapp.domain.model.ContentArticle
import com.drcmind.cleaapp.domain.model.ContentCategory
import com.drcmind.cleaapp.domain.model.HomeDashboard
import com.drcmind.cleaapp.domain.repository.HomeRepository

/**
 * Accueil local-first : le réseau est la source de vérité, mais la dernière
 * réponse réussie est conservée en mémoire (et dans DataStore pour le dashboard)
 * pour rester lisible hors ligne. En cas d'échec sans cache, l'erreur remonte :
 * l'UI ne doit pas transformer une panne en « absence de contenu ».
 */
class HomeRepositoryImpl(
    private val api: HomeApiService,
    private val cache: HomeCache
) : HomeRepository {

    override suspend fun getDashboard(): Result<HomeDashboard> = runCatching {
        api.getDashboard().toHomeDashboard()
    }.onSuccess { cache.saveDashboard(it) }.recoverCatching { error ->
        cache.loadDashboard()?.copy(fromCache = true) ?: throw error
    }

    override suspend fun getCategories(): Result<List<ContentCategory>> = runCatching {
        api.getCategories().data.map { it.toDomain() }
    }.onSuccess { cache.saveCategories(it) }.recoverCatching { error ->
        cache.loadCategories() ?: throw error
    }

    override suspend fun getArticles(category: String?): Result<List<ContentArticle>> = runCatching {
        api.getArticles(category).data.map { it.toDomain() }.also {
            if (cache is com.drcmind.cleaapp.data.local.datastore.HomeCacheDataStore) {
                cache.saveArticles(category, it)
            }
        }
    }.recoverCatching { error ->
        cache.loadArticles(category) ?: throw error
    }

    override suspend fun getArticle(slug: String): Result<ContentArticle> = runCatching {
        api.getArticle(slug).data?.toDomain()
            ?: error("Article introuvable")
    }
}

/** Cache de session de l'accueil, injectable pour les tests JVM. */
interface HomeCache {
    fun saveDashboard(dashboard: HomeDashboard)
    fun loadDashboard(): HomeDashboard?
    fun saveCategories(categories: List<ContentCategory>)
    fun loadCategories(): List<ContentCategory>?
    fun loadArticles(category: String?): List<ContentArticle>?
    fun clear()
}

class InMemoryHomeCache : HomeCache {
    private var dashboard: HomeDashboard? = null
    private var categories: List<ContentCategory>? = null
    private val articles = mutableMapOf<String?, List<ContentArticle>>()

    override fun saveDashboard(dashboard: HomeDashboard) {
        this.dashboard = dashboard
    }

    override fun loadDashboard(): HomeDashboard? = dashboard

    override fun saveCategories(categories: List<ContentCategory>) {
        this.categories = categories
    }

    override fun loadCategories(): List<ContentCategory>? = categories

    override fun loadArticles(category: String?): List<ContentArticle>? = articles[category]

    override fun clear() {
        dashboard = null
        categories = null
        articles.clear()
    }
}
