package com.drcmind.cleaapp.domain.model

/** Message rotation affiché sur l'accueil (#23, `GET /api/dashboard`). */
data class DailyMessage(
    val id: String? = null,
    val title: String? = null,
    val body: String
)

/** Prochaine règle estimée, fournie par le tableau de bord back-end (#23). */
data class NextPeriodInfo(
    val predictedStart: String? = null,
    val predictedEnd: String? = null,
    val predictedOvulation: String? = null,
    val daysUntil: Int? = null,
    val confidence: Float? = null
)

/**
 * Données d'accueil. `fromCache` est vrai quand le réseau a échoué et que la
 * dernière réponse reçue est réaffichée : l'UI doit le dire explicitement.
 */
data class HomeDashboard(
    val date: String? = null,
    val message: DailyMessage? = null,
    val nextPeriod: NextPeriodInfo? = null,
    val todayTasks: TodayTasks? = null,
    val recommendedArticle: ContentArticle? = null,
    val unreadNotificationsCount: Int = 0,
    val fromCache: Boolean = false
)

/** Tâches du jour remontées par `GET /api/dashboard` (#23). */
data class TodayTasks(
    val items: List<TodayTask> = emptyList(),
    val total: Int = 0,
    val done: Int = 0
)

data class TodayTask(
    val id: String? = null,
    val kind: String? = null,
    val title: String,
    val category: String? = null,
    val dueAt: String? = null,
    val status: String? = null
)

data class ContentCategory(
    val id: String,
    val name: String,
    val slug: String,
    val description: String? = null,
    val icon: String? = null,
    val publishedArticlesCount: Int = 0
)

data class ContentArticle(
    val id: String,
    val title: String,
    val slug: String,
    val excerpt: String? = null,
    val coverImageUrl: String? = null,
    val readingTimeMinutes: Int? = null,
    val categoryName: String? = null,
    val bodyMarkdown: String? = null
)

data class ContentLibrary(
    val categories: List<ContentCategory> = emptyList(),
    val articles: List<ContentArticle> = emptyList(),
    val fromCache: Boolean = false
)
