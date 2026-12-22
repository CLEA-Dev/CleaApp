package com.drcmind.cleaapp.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drcmind.cleaapp.domain.model.ContentArticle
import com.drcmind.cleaapp.domain.model.ContentCategory
import com.drcmind.cleaapp.domain.model.HomeDashboard
import com.drcmind.cleaapp.domain.model.SyncUiInfo
import com.drcmind.cleaapp.domain.repository.HomeRepository
import com.drcmind.cleaapp.domain.repository.NoopSyncStatusProvider
import com.drcmind.cleaapp.domain.repository.SyncStatusProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val dashboard: HomeDashboard? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    // Bibliothèque de contenus (Guides / Planning familial)
    val categories: List<ContentCategory> = emptyList(),
    val articles: List<ContentArticle> = emptyList(),
    val isLibraryLoading: Boolean = false,
    val libraryError: String? = null,
    val article: ContentArticle? = null,
    val isArticleLoading: Boolean = false,
    val articleError: String? = null,
    // Synchronisation des écritures hors ligne (#6)
    val syncInfo: SyncUiInfo = SyncUiInfo()
)

/**
 * État de l'accueil V1 (#23). Les failures sont conservées telles quelles :
 * l'UI affiche « impossible de charger » plutôt qu'un faux écran vide.
 */
class HomeViewModel(
    private val repository: HomeRepository,
    private val syncStatusProvider: SyncStatusProvider = NoopSyncStatusProvider
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state = _state.asStateFlow()

    init {
        refreshDashboard()
        loadCategories()
        viewModelScope.launch {
            syncStatusProvider.observeSyncInfo().collect { info ->
                _state.update { it.copy(syncInfo = info) }
            }
        }
    }

    fun refreshDashboard() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            repository.getDashboard()
                .onSuccess { dashboard -> _state.update { it.copy(dashboard = dashboard, isLoading = false) } }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            isLoading = false,
                            error = error.message ?: "Impossible de charger l'accueil."
                        )
                    }
                }
        }
    }

    fun loadCategories() {
        viewModelScope.launch {
            repository.getCategories()
                .onSuccess { categories -> _state.update { it.copy(categories = categories) } }
                .onFailure { /* Les catégories ne bloquent pas l'accueil. */ }
        }
    }

    fun loadArticles(category: String?) {
        viewModelScope.launch {
            _state.update { it.copy(isLibraryLoading = true, libraryError = null) }
            repository.getArticles(category)
                .onSuccess { articles ->
                    _state.update { it.copy(articles = articles, isLibraryLoading = false) }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            isLibraryLoading = false,
                            articles = emptyList(),
                            libraryError = error.message ?: "Impossible de charger les articles."
                        )
                    }
                }
        }
    }

    fun loadArticle(slug: String) {
        viewModelScope.launch {
            _state.update {
                it.copy(isArticleLoading = true, articleError = null, article = null)
            }
            repository.getArticle(slug)
                .onSuccess { article -> _state.update { it.copy(article = article, isArticleLoading = false) } }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            isArticleLoading = false,
                            articleError = error.message ?: "Impossible d'ouvrir cet article."
                        )
                    }
                }
        }
    }

    fun retrySync() {
        viewModelScope.launch { syncStatusProvider.retryFailed() }
    }
}
