package com.drcmind.cleaapp.data.remote.dto

import com.drcmind.cleaapp.domain.model.DailyMessage
import com.drcmind.cleaapp.domain.model.HomeDashboard
import com.drcmind.cleaapp.domain.model.NextPeriodInfo
import com.drcmind.cleaapp.domain.model.TodayTask
import com.drcmind.cleaapp.domain.model.TodayTasks
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class HomeDashboardDto(
    val success: Boolean = true,
    val data: HomeDashboardDataDto? = null,
    @SerialName("clea_message") val cleaMessage: DailyMessageDto? = null,
    @SerialName("next_period") val nextPeriod: NextPeriodDto? = null,
    @SerialName("today_tasks") val todayTasks: TodayTasksDto? = null,
    @SerialName("recommended_article") val recommendedArticle: ContentArticleDto? = null,
    @SerialName("unread_notifications_count") val unreadNotificationsCount: Int = 0,
    val date: String? = null
)

@Serializable
data class DailyMessageDto(
    val id: String? = null,
    val title: String? = null,
    val body: String? = null,
    val text: String? = null,
    val message: String? = null,
    val content: String? = null
) {
    val displayBody: String
        get() = listOfNotNull(body, text, message, content).firstOrNull().orEmpty()
}

@Serializable
data class NextPeriodDto(
    @SerialName("predicted_period_start") val predictedStart: String? = null,
    @SerialName("predicted_period_end") val predictedEnd: String? = null,
    @SerialName("predicted_ovulation") val predictedOvulation: String? = null,
    @SerialName("days_until") val daysUntil: Int? = null,
    val confidence: Float? = null
)

@Serializable
data class TodayTasksDto(
    val items: List<TodayTaskDto> = emptyList(),
    val total: Int = 0,
    val done: Int = 0
)

@Serializable
data class TodayTaskDto(
    val id: String? = null,
    val kind: String? = null,
    val title: String? = null,
    val category: String? = null,
    @SerialName("due_at") val dueAt: String? = null,
    val status: String? = null
)

@Serializable
data class HomeDashboardDataDto(
    val date: String? = null,
    @SerialName("clea_message") val cleaMessage: DailyMessageDto? = null,
    @SerialName("next_period") val nextPeriod: NextPeriodDto? = null,
    @SerialName("today_tasks") val todayTasks: TodayTasksDto? = null,
    @SerialName("recommended_article") val recommendedArticle: ContentArticleDto? = null,
    @SerialName("unread_notifications_count") val unreadNotificationsCount: Int = 0
)

fun HomeDashboardDto.toHomeDashboard(fromCache: Boolean = false): HomeDashboard {
    val payload = data
    val messageDto = cleaMessage ?: payload?.cleaMessage
    val nextPeriodDto = nextPeriod ?: payload?.nextPeriod
    val tasksDto = todayTasks ?: payload?.todayTasks
    val articleDto = recommendedArticle ?: payload?.recommendedArticle
    return HomeDashboard(
        date = date ?: payload?.date,
        message = messageDto?.takeIf { it.displayBody.isNotBlank() }?.let {
            DailyMessage(id = it.id, title = it.title, body = it.displayBody)
        },
        nextPeriod = nextPeriodDto?.toDomain(),
        todayTasks = tasksDto?.toDomain(),
        recommendedArticle = articleDto?.takeIf { it.slug.orEmpty().isNotBlank() }?.toDomain(),
        unreadNotificationsCount = if (payload != null && unreadNotificationsCount == 0) {
            payload.unreadNotificationsCount
        } else {
            unreadNotificationsCount
        },
        fromCache = fromCache
    )
}

private fun NextPeriodDto.toDomain(): NextPeriodInfo? = takeIf {
    predictedStart != null || predictedEnd != null || predictedOvulation != null || daysUntil != null
}?.let {
    NextPeriodInfo(
        predictedStart = it.predictedStart,
        predictedEnd = it.predictedEnd,
        predictedOvulation = it.predictedOvulation,
        daysUntil = it.daysUntil,
        confidence = it.confidence
    )
}

private fun TodayTasksDto.toDomain(): TodayTasks = TodayTasks(
    items = items.filter { it.title.orEmpty().isNotBlank() }.map {
        TodayTask(
            id = it.id,
            kind = it.kind,
            title = it.title.orEmpty(),
            category = it.category,
            dueAt = it.dueAt,
            status = it.status
        )
    },
    total = total,
    done = done
)

