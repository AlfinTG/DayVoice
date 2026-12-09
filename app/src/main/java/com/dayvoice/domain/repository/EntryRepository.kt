package com.dayvoice.domain.repository

import com.dayvoice.domain.model.DiaryEntry
import com.dayvoice.domain.model.Draft
import com.dayvoice.domain.model.Mood
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** Filter for journal search. */
data class EntryFilter(
    val query: String = "",
    val mood: Mood? = null,
    val tag: String? = null,
    val favoritesOnly: Boolean = false
) {
    val isActive: Boolean
        get() = query.isNotBlank() || mood != null || !tag.isNullOrBlank() || favoritesOnly
}

interface EntryRepository {
    fun observeAll(): Flow<List<DiaryEntry>>
    fun observeRecent(limit: Int): Flow<List<DiaryEntry>>
    fun observeForDate(date: LocalDate): Flow<List<DiaryEntry>>
    fun observeEntry(id: Long): Flow<DiaryEntry?>
    fun observeDatesWithEntries(): Flow<List<LocalDate>>
    fun observeTags(): Flow<List<String>>
    fun observeFiltered(filter: EntryFilter): Flow<List<DiaryEntry>>

    suspend fun get(id: Long): DiaryEntry?
    suspend fun getAll(): List<DiaryEntry>
    suspend fun upsert(entry: DiaryEntry): Long
    suspend fun saveAll(entries: List<DiaryEntry>)
    suspend fun delete(id: Long)
    suspend fun setFavorite(id: Long, favorite: Boolean)

    // Drafts
    fun observeDraft(): Flow<Draft?>
    suspend fun saveDraft(draft: Draft)
    suspend fun clearDraft()
}
