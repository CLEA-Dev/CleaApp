package com.drcmind.cleaapp.data.remote.dto

import com.drcmind.cleaapp.domain.model.ContentArticle
import com.drcmind.cleaapp.domain.model.ContentCategory
import com.drcmind.cleaapp.domain.model.ContentLibrary
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ContentCategoryDto(
    val id: String? = null,
    val name: String? = null,
    val slug: String? = null,
    val description: String? = null,
    val icon: String? = null,
    @SerialName("published_articles_count") val publishedArticlesCount: Int = 0
)

@Serializable
data class ContentArticleDto(
    val id: String? = null,
    val title: String? = null,
    val slug: String? = null,
    val excerpt: String? = null,
    @SerialName("cover_image_url") val coverImageUrl: String? = null,
    @SerialName("reading_time_minutes") val readingTimeMinutes: Int? = null,
    val category: ContentCategoryDto? = null,
    @SerialName("category_name") val categoryName: String? = null,
    @SerialName("body_markdown") val bodyMarkdown: String? = null
)

@Serializable
data class ContentListEnvelopeDto(
    val success: Boolean = true,
    val data: List<ContentArticleDto> = emptyList()
)

@Serializable
data class ContentCategoriesEnvelopeDto(
    val success: Boolean = true,
    val data: List<ContentCategoryDto> = emptyList()
)

@Serializable
data class ContentArticleEnvelopeDto(
    val success: Boolean = true,
    val data: ContentArticleDto? = null
)

fun ContentCategoryDto.toDomain(): ContentCategory = ContentCategory(
    id = id.orEmpty(),
    name = name.orEmpty(),
    slug = slug.orEmpty(),
    description = description,
    icon = icon,
    publishedArticlesCount = publishedArticlesCount
)

fun ContentArticleDto.toDomain(): ContentArticle = ContentArticle(
    id = id.orEmpty(),
    title = title.orEmpty(),
    slug = slug.orEmpty(),
    excerpt = excerpt,
    coverImageUrl = coverImageUrl,
    readingTimeMinutes = readingTimeMinutes,
    categoryName = category?.name ?: categoryName,
    bodyMarkdown = bodyMarkdown
)

fun mergeContentLibrary(
    categories: List<ContentCategoryDto>,
    articles: List<ContentArticleDto>,
    fromCache: Boolean = false
): ContentLibrary = ContentLibrary(
    categories = categories.filter { it.slug.orEmpty().isNotBlank() }.map { it.toDomain() },
    articles = articles.filter { it.slug.orEmpty().isNotBlank() }.map { it.toDomain() },
    fromCache = fromCache
)
