package com.example.data.model

import androidx.compose.runtime.Immutable

@Immutable
data class LearningIdeaItem(
    val id: Int,
    val title: String,
    val author: String,
    val date: String,
    val link: String,
    val summary: String,
    val image: String,
    val translatedTitle: String? = null,
    val translatedSummary: String? = null
) {
    val displayTitle: String
        get() = translatedTitle?.takeIf { it.isNotBlank() } ?: title

    val displaySummary: String
        get() = translatedSummary?.takeIf { it.isNotBlank() } ?: summary
}

@Immutable
data class LearningIdeasResponse(
    val success: Boolean,
    val source: String,
    val total: Int,
    val page: Int,
    val totalPages: Int,
    val perPage: Int,
    val data: List<LearningIdeaItem>
)

@Immutable
data class LearningIdeaDetail(
    val title: String,
    val author: String,
    val date: String,
    val content: String,
    val images: List<String>,
    val sourceUrl: String,
    val success: Boolean,
    val timestamp: String
)
