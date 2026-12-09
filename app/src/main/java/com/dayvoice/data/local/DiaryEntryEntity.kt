package com.dayvoice.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Stored form of a diary entry. [tags] is a comma wrapped string
 * (",work,study,") so like-queries can match whole tags.
 */
@Entity(
    tableName = "entries",
    indices = [Index("entryDate"), Index("favorite"), Index("mood")]
)
data class DiaryEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String = "",
    val content: String = "",
    val originalTranscription: String? = null,
    val improvedContent: String? = null,
    val writingMode: String? = null,
    val entryDate: String,
    val createdAt: Long,
    val updatedAt: Long,
    val mood: String? = null,
    val tags: String = "",
    val favorite: Boolean = false,
    val audioPath: String? = null,
    val highlights: String? = null,
    val learned: String? = null,
    val grateful: String? = null,
    val goalsTomorrow: String? = null,
    val thoughts: String? = null
)

/** One unfinished entry at a time, stored as JSON. */
@Entity(tableName = "draft")
data class DraftEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val payload: String,
    val updatedAt: Long
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}
