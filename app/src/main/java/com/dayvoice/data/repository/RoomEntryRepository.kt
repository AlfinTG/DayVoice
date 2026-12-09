package com.dayvoice.data.repository

import com.dayvoice.data.local.DiaryEntryDao
import com.dayvoice.data.local.DiaryEntryEntity
import com.dayvoice.data.local.DraftDao
import com.dayvoice.data.local.DraftEntity
import com.dayvoice.domain.model.DiaryEntry
import com.dayvoice.domain.model.Draft
import com.dayvoice.domain.model.Mood
import com.dayvoice.domain.model.WritingMode
import com.dayvoice.domain.repository.EntryFilter
import com.dayvoice.domain.repository.EntryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG_SEPARATOR = ","

@Singleton
class RoomEntryRepository @Inject constructor(
    private val entryDao: DiaryEntryDao,
    private val draftDao: DraftDao,
    private val json: Json
) : EntryRepository {

    override fun observeAll(): Flow<List<DiaryEntry>> =
        entryDao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeRecent(limit: Int): Flow<List<DiaryEntry>> =
        entryDao.observeRecent(limit).map { list -> list.map { it.toDomain() } }

    override fun observeForDate(date: LocalDate): Flow<List<DiaryEntry>> =
        entryDao.observeByDate(date.toString()).map { list -> list.map { it.toDomain() } }

    override fun observeEntry(id: Long): Flow<DiaryEntry?> =
        entryDao.observeById(id).map { it?.toDomain() }

    override fun observeDatesWithEntries(): Flow<List<LocalDate>> =
        entryDao.observeDates().map { dates ->
            dates.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.sortedDescending()
        }

    override fun observeTags(): Flow<List<String>> =
        entryDao.observeTagRows().map { rows ->
            rows.flatMap { row -> row.split(TAG_SEPARATOR).filter { it.isNotBlank() } }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedByDescending { it.value }
                .map { it.key }
        }

    override fun observeFiltered(filter: EntryFilter): Flow<List<DiaryEntry>> =
        entryDao.search(
            query = filter.query.trim(),
            mood = filter.mood?.name,
            tagPattern = filter.tag?.takeIf { it.isNotBlank() }?.let { "%$TAG_SEPARATOR$it$TAG_SEPARATOR%" }.orEmpty(),
            favoritesOnly = if (filter.favoritesOnly) 1 else 0
        ).map { list -> list.map { it.toDomain() } }

    override suspend fun get(id: Long): DiaryEntry? = entryDao.getById(id)?.toDomain()

    override suspend fun getAll(): List<DiaryEntry> = entryDao.getAll().map { it.toDomain() }

    override suspend fun upsert(entry: DiaryEntry): Long {
        val now = System.currentTimeMillis()
        val entity = entry.toEntity(updatedAt = now)
        return if (entity.id == 0L) {
            entryDao.insert(entity)
        } else {
            entryDao.update(entity)
            entity.id
        }
    }

    override suspend fun saveAll(entries: List<DiaryEntry>) {
        entryDao.insertAll(entries.map { it.toEntity(updatedAt = System.currentTimeMillis()) })
    }

    override suspend fun delete(id: Long) = entryDao.deleteById(id)

    override suspend fun setFavorite(id: Long, favorite: Boolean) =
        entryDao.setFavorite(id, favorite, System.currentTimeMillis())

    override fun observeDraft(): Flow<Draft?> = combine(draftDao.observe(), kotlinx.coroutines.flow.flowOf(Unit)) { entity, _ ->
        entity?.let {
            runCatching { json.decodeFromString<Draft>(it.payload) }.getOrNull()
        }
    }

    override suspend fun saveDraft(draft: Draft) {
        val payload = json.encodeToString(Draft.serializer(), draft.copy(updatedAt = System.currentTimeMillis()))
        draftDao.save(DraftEntity(payload = payload, updatedAt = System.currentTimeMillis()))
    }

    override suspend fun clearDraft() = draftDao.clear()
}

private fun List<String>.toTagString(): String =
    if (isEmpty()) "" else TAG_SEPARATOR + joinToString(TAG_SEPARATOR) { it.trim().lowercase() } + TAG_SEPARATOR

private fun String.toTags(): List<String> =
    split(TAG_SEPARATOR).map { it.trim() }.filter { it.isNotBlank() }

internal fun DiaryEntryEntity.toDomain(): DiaryEntry = DiaryEntry(
    id = id,
    title = title,
    content = content,
    originalTranscription = originalTranscription,
    improvedContent = improvedContent,
    writingMode = writingMode?.let { WritingMode.fromName(it) },
    entryDate = runCatching { LocalDate.parse(entryDate) }.getOrDefault(LocalDate.now()),
    createdAt = createdAt,
    updatedAt = updatedAt,
    mood = Mood.fromName(mood),
    tags = tags.toTags(),
    favorite = favorite,
    audioPath = audioPath,
    highlights = highlights,
    learned = learned,
    grateful = grateful,
    goalsTomorrow = goalsTomorrow,
    thoughts = thoughts
)

internal fun DiaryEntry.toEntity(updatedAt: Long): DiaryEntryEntity = DiaryEntryEntity(
    id = id,
    title = title.trim(),
    content = content.trim(),
    originalTranscription = originalTranscription,
    improvedContent = improvedContent,
    writingMode = writingMode?.name,
    entryDate = entryDate.toString(),
    createdAt = if (createdAt <= 0L) System.currentTimeMillis() else createdAt,
    updatedAt = updatedAt,
    mood = mood?.name,
    tags = tags.toTagString(),
    favorite = favorite,
    audioPath = audioPath,
    highlights = highlights,
    learned = learned,
    grateful = grateful,
    goalsTomorrow = goalsTomorrow,
    thoughts = thoughts
)
