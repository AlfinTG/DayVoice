package com.dayvoice

import com.dayvoice.data.export.BackupDto
import com.dayvoice.data.export.EntryDto
import com.dayvoice.domain.model.DiaryEntry
import com.dayvoice.domain.model.Mood
import com.dayvoice.domain.model.WritingMode
import com.dayvoice.domain.usecase.DraftRules
import com.dayvoice.domain.usecase.EntryGroups
import com.dayvoice.domain.usecase.TagParser
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BackupAndTagsTest {

    private val json = Json { prettyPrint = true; encodeDefaults = true; ignoreUnknownKeys = true }

    private val entry = DiaryEntry(
        id = 4L,
        title = "A good day",
        content = "Today I went to college and worked on my project.",
        originalTranscription = "today i went to college and worked on my project",
        improvedContent = "Today I went to college and worked on my project.",
        writingMode = WritingMode.NATURAL,
        entryDate = LocalDate.of(2026, 12, 9),
        createdAt = 1_000L,
        updatedAt = 2_000L,
        mood = Mood.HAPPY,
        tags = listOf("college", "project"),
        favorite = true
    )

    @Test
    fun `backup json keeps original and improved separately`() {
        val backup = BackupDto(entries = listOf(EntryDto.from(entry)))
        val raw = json.encodeToString(BackupDto.serializer(), backup)
        val decoded = json.decodeFromString(BackupDto.serializer(), raw)

        assertEquals(BackupDto.FORMAT, decoded.format)
        val restored = decoded.entries.single()
        assertEquals(entry.originalTranscription, restored.originalTranscription)
        assertEquals(entry.improvedContent, restored.improvedContent)
        assertEquals("A good day", restored.title)
        assertEquals(listOf("college", "project"), restored.tags)
        assertEquals(Mood.HAPPY, restored.toDomain().mood)
        assertEquals(LocalDate.of(2026, 12, 9), restored.toDomain().entryDate)
    }

    @Test
    fun `restored entries keep both texts`() {
        val restored = EntryDto.from(entry).toDomain()
        assertEquals(entry.content, restored.content)
        assertEquals(entry.originalTranscription, restored.originalTranscription)
        assertEquals(entry.improvedContent, restored.improvedContent)

        val edited = entry.copy(improvedContent = "Today, I went to college and worked on my project.")
        val editedRestored = EntryDto.from(edited).toDomain()
        assertTrue(editedRestored.hasAlternative)
        assertEquals(edited.originalTranscription, editedRestored.originalTranscription)
    }

    @Test
    fun `tag parser cleans and deduplicates`() {
        val tags = TagParser.parse(" Work, study  #hindi, work ")
        assertEquals(listOf("work", "study", "hindi"), tags)
    }

    @Test
    fun `tag parser limits tag count`() {
        val input = (1..30).joinToString(",") { "tag$it" }
        assertEquals(12, TagParser.parse(input).size)
    }

    @Test
    fun `draft rules avoid empty drafts`() {
        assertFalse(DraftRules.shouldPersist(DiaryEntry()))
        assertTrue(DraftRules.shouldPersist(DiaryEntry(title = "Hello")))
        assertTrue(DraftRules.shouldPersist(DiaryEntry(originalTranscription = "spoken words")))
        assertFalse(DraftRules.canSave(DiaryEntry()))
        assertTrue(DraftRules.canSave(DiaryEntry(content = "text")))
    }

    @Test
    fun `groups entries by day newest first`() {
        val day1 = entry.copy(id = 1, entryDate = LocalDate.of(2026, 12, 1))
        val day2 = entry.copy(id = 2, entryDate = LocalDate.of(2026, 12, 9))
        val day2b = entry.copy(id = 3, entryDate = LocalDate.of(2026, 12, 9))
        val groups = EntryGroups.groupByDate(listOf(day1, day2, day2b))
        assertEquals(LocalDate.of(2026, 12, 9), groups.first().first)
        assertEquals(2, groups.first().second.size)
        assertEquals(LocalDate.of(2026, 12, 1), groups.last().first)
    }

    @Test
    fun `draft json round trip`() {
        val draft = com.dayvoice.domain.model.Draft(
            title = "Unfinished",
            content = "half a thought",
            originalTranscription = "half a thought",
            entryDate = "2026-12-09",
            mood = "CALM"
        )
        val raw = json.encodeToString(com.dayvoice.domain.model.Draft.serializer(), draft)
        val decoded = json.decodeFromString(com.dayvoice.domain.model.Draft.serializer(), raw)
        assertEquals("Unfinished", decoded.title)
        assertEquals(Mood.CALM, Mood.fromName(decoded.mood))
        assertNull(decoded.improvedContent)
    }
}
