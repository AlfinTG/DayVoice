package com.dayvoice.domain.model

import java.time.LocalDate

/**
 * A single diary entry.
 *
 * [originalTranscription] is kept for the whole life of the entry, even when the
 * user accepts an AI version. Nothing replaces it.
 */
data class DiaryEntry(
    val id: Long = 0L,
    val title: String = "",
    val content: String = "",
    val originalTranscription: String? = null,
    val improvedContent: String? = null,
    val writingMode: WritingMode? = null,
    val entryDate: LocalDate = LocalDate.now(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val mood: Mood? = null,
    val tags: List<String> = emptyList(),
    val favorite: Boolean = false,
    val audioPath: String? = null,
    val highlights: String? = null,
    val learned: String? = null,
    val grateful: String? = null,
    val goalsTomorrow: String? = null,
    val thoughts: String? = null
) {
    /** True when the entry has an AI or locally formatted variant to compare. */
    val hasAlternative: Boolean
        get() = !improvedContent.isNullOrBlank() && improvedContent != content

    /** Words in the saved content. */
    val wordCount: Int
        get() = content.split(Regex("\\s+")).count { it.isNotBlank() }
}
