package com.drcmind.cleaapp.domain.repository

import com.drcmind.cleaapp.domain.model.ContentArticle
import com.drcmind.cleaapp.domain.model.ContentCategory
import com.drcmind.cleaapp.domain.model.HomeDashboard

/**
 * Données de l'accueil V1 (#23). `Result.failure` porte une `ApiException`
 * ou une erreur réseau : l'UI doit afficher l'erreur, pas un écran vide.
 */
interface HomeRepository {
    suspend fun getDashboard(): Result<HomeDashboard>
    suspend fun getCategories(): Result<List<ContentCategory>>
    suspend fun getArticles(category: String? = null): Result<List<ContentArticle>>
    suspend fun getArticle(slug: String): Result<ContentArticle>
}
