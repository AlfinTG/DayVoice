package com.dayvoice.domain.model

import kotlinx.serialization.Serializable

/**
 * An unfinished entry. Saved to the database while the user types or reviews,
 * and restored when the app opens again.
 */
@Serializable
data class Draft(
    val entryId: Long? = null,
    val title: String = "",
    val content: String = "",
    val originalTranscription: String? = null,
    val improvedContent: String? = null,
    val writingMode: String? = null,
    val entryDate: String,
    val mood: String? = null,
    val tags: List<String> = emptyList(),
    val favorite: Boolean = false,
    val highlights: String = "",
    val learned: String = "",
    val grateful: String = "",
    val goalsTomorrow: String = "",
    val thoughts: String = "",
    val updatedAt: Long = 0L
) {
    val isEmpty: Boolean
        get() = title.isBlank() && content.isBlank() && originalTranscription.isNullOrBlank()
}
