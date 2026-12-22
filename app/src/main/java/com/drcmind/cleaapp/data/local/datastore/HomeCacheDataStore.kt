package com.drcmind.cleaapp.data.local.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.drcmind.cleaapp.data.remote.NetworkJson
import com.drcmind.cleaapp.data.repository.HomeCache
import com.drcmind.cleaapp.domain.model.ContentArticle
import com.drcmind.cleaapp.domain.model.ContentCategory
import com.drcmind.cleaapp.domain.model.HomeDashboard
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString

/**
 * Cache non sensible de l'accueil (#23) : uniquement des données de lecture
 * déjà affichées, jamais de jeton ni de donnée de santé sensible chiffrée dans
 * la base Room. Le dashboard est donc disponible hors ligne sans exposer le
 * token. Les articles sont mis en cache par catégorie.
 */
class HomeCacheDataStore(
    private val dataStore: DataStore<Preferences>
) : HomeCache {

    constructor(context: Context) : this(context.dataStore)

    private var inMemoryDashboard: HomeDashboard? = null
    private var inMemoryCategories: List<ContentCategory>? = null
    private val inMemoryArticles = mutableMapOf<String?, List<ContentArticle>>()

    override fun saveDashboard(dashboard: HomeDashboard) {
        inMemoryDashboard = dashboard
        runCatching {
            runBlocking {
                dataStore.edit { it[DASHBOARD_KEY] = NetworkJson.encodeToString(dashboard) }
            }
        }
    }

    override fun loadDashboard(): HomeDashboard? = inMemoryDashboard ?: runCatching {
        runBlocking {
            dataStore.data.first()[DASHBOARD_KEY]?.let {
                NetworkJson.decodeFromString<HomeDashboard>(it)
            }
        }
    }.getOrNull()

    override fun saveCategories(categories: List<ContentCategory>) {
        inMemoryCategories = categories
    }

    override fun loadCategories(): List<ContentCategory>? = inMemoryCategories

    override fun loadArticles(category: String?): List<ContentArticle>? = inMemoryArticles[category]

    fun saveArticles(category: String?, articles: List<ContentArticle>) {
        inMemoryArticles[category] = articles
    }

    override fun clear() {
        inMemoryDashboard = null
        inMemoryCategories = null
        inMemoryArticles.clear()
        runCatching {
            runBlocking {
                dataStore.edit { it.remove(DASHBOARD_KEY) }
            }
        }
    }

    private companion object {
        val DASHBOARD_KEY = stringPreferencesKey("home_dashboard_cache")
    }
}
