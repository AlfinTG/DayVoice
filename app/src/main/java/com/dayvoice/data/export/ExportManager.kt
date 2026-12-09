package com.dayvoice.data.export

import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.dayvoice.domain.model.AppSettings
import com.dayvoice.domain.model.DiaryEntry
import com.dayvoice.domain.model.Mood
import com.dayvoice.domain.model.WritingMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class EntryDto(
    val id: Long,
    val title: String,
    val content: String,
    val originalTranscription: String? = null,
    val improvedContent: String? = null,
    val writingMode: String? = null,
    val entryDate: String,
    val createdAt: Long,
    val updatedAt: Long,
    val mood: String? = null,
    val tags: List<String> = emptyList(),
    val favorite: Boolean = false,
    val highlights: String? = null,
    val learned: String? = null,
    val grateful: String? = null,
    val goalsTomorrow: String? = null,
    val thoughts: String? = null,
    val audioFileName: String? = null
) {
    fun toDomain(): DiaryEntry = DiaryEntry(
        id = 0L,
        title = title,
        content = content,
        originalTranscription = originalTranscription,
        improvedContent = improvedContent,
        writingMode = writingMode?.let { WritingMode.fromName(it) },
        entryDate = runCatching { LocalDate.parse(entryDate) }.getOrDefault(LocalDate.now()),
        createdAt = createdAt,
        updatedAt = updatedAt,
        mood = Mood.fromName(mood),
        tags = tags,
        favorite = favorite,
        highlights = highlights,
        learned = learned,
        grateful = grateful,
        goalsTomorrow = goalsTomorrow,
        thoughts = thoughts
    )

    companion object {
        fun from(entry: DiaryEntry, audioFileName: String? = null): EntryDto = EntryDto(
            id = entry.id,
            title = entry.title,
            content = entry.content,
            originalTranscription = entry.originalTranscription,
            improvedContent = entry.improvedContent,
            writingMode = entry.writingMode?.name,
            entryDate = entry.entryDate.toString(),
            createdAt = entry.createdAt,
            updatedAt = entry.updatedAt,
            mood = entry.mood?.name,
            tags = entry.tags,
            favorite = entry.favorite,
            highlights = entry.highlights,
            learned = entry.learned,
            grateful = entry.grateful,
            goalsTomorrow = entry.goalsTomorrow,
            thoughts = entry.thoughts,
            audioFileName = audioFileName
        )
    }
}

@Serializable
data class BackupDto(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val exportedAt: String = LocalDateTime.now().toString(),
    val entries: List<EntryDto> = emptyList(),
    val settings: Map<String, String> = emptyMap(),
    val includesAudio: Boolean = false
) {
    companion object {
        const val FORMAT = "dayvoice-backup"
        const val VERSION = 1
    }
}

class ExportException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Text, PDF and JSON export plus full backup and restore.
 * Everything is written to a URI that the user chooses through the system file picker.
 */
@Singleton
class ExportManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json
) {
    private val dateFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy")

    fun entryAsText(entry: DiaryEntry): String = buildString {
        appendLine(entry.title.ifBlank { "Diary entry" })
        appendLine(entry.entryDate.format(dateFormatter))
        entry.mood?.let { appendLine("Mood: ${it.label}") }
        if (entry.tags.isNotEmpty()) appendLine("Tags: ${entry.tags.joinToString(", ")}")
        appendLine()
        appendLine(entry.content)
        if (!entry.originalTranscription.isNullOrBlank() && entry.originalTranscription != entry.content) {
            appendLine()
            appendLine("--- Original transcription ---")
            appendLine(entry.originalTranscription)
        }
    }

    fun entriesAsJson(entries: List<DiaryEntry>): String =
        json.encodeToString(
            BackupDto.serializer(),
            BackupDto(entries = entries.map { EntryDto.from(it) })
        )

    suspend fun writeText(uri: Uri, text: String) = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
            } ?: throw ExportException("Could not open the selected file.")
        } catch (e: ExportException) {
            throw e
        } catch (t: Throwable) {
            throw ExportException("Could not write the file.", t)
        }
    }

    suspend fun writePdf(uri: Uri, entries: List<DiaryEntry>) = withContext(Dispatchers.IO) {
        val document = PdfDocument()
        val paint = Paint().apply {
            isAntiAlias = true
            textSize = 11f
            color = android.graphics.Color.BLACK
        }
        val titlePaint = Paint().apply {
            isAntiAlias = true
            textSize = 16f
            isFakeBoldText = true
            color = android.graphics.Color.BLACK
        }
        val metaPaint = Paint().apply {
            isAntiAlias = true
            textSize = 9f
            color = android.graphics.Color.DKGRAY
        }
        val pageWidth = 595
        val pageHeight = 842
        val margin = 48f
        val maxWidth = pageWidth - margin * 2
        var pageNumber = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas = page.canvas
        var y = margin + 14f

        fun newPage() {
            document.finishPage(page)
            pageNumber += 1
            page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            canvas = page.canvas
            y = margin + 14f
        }

        fun ensureSpace(needed: Float) {
            if (y + needed > pageHeight - margin) newPage()
        }

        for ((index, entry) in entries.withIndex()) {
            if (index > 0) { ensureSpace(24f); y += 18f }
            ensureSpace(60f)
            canvas.drawText(entry.title.ifBlank { "Diary entry" }.take(70), margin, y, titlePaint)
            y += 18f
            canvas.drawText(entry.entryDate.format(dateFormatter).plus(entry.mood?.let { "  ·  ${it.label}" }.orEmpty()), margin, y, metaPaint)
            y += 20f
            val paragraphs = entry.content.split("\n")
            for (paragraph in paragraphs) {
                val lines = wrapText(paragraph.ifBlank { " " }, paint, maxWidth)
                for (line in lines) {
                    ensureSpace(16f)
                    canvas.drawText(line, margin, y, paint)
                    y += 15f
                }
                y += 4f
            }
        }
        document.finishPage(page)
        try {
            val output = context.contentResolver.openOutputStream(uri)
                ?: throw ExportException("Could not open the selected file.")
            output.use { document.writeTo(it) }
        } catch (e: ExportException) {
            throw e
        } catch (t: Throwable) {
            throw ExportException("Could not write the PDF.", t)
        } finally {
            document.close()
        }
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        if (text.isBlank()) return listOf("")
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (word in text.split(" ")) {
            if (word.isEmpty()) continue
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = StringBuilder(candidate)
            } else {
                if (current.isNotEmpty()) lines += current.toString()
                if (paint.measureText(word) > maxWidth) {
                    var rest = word
                    while (paint.measureText(rest) > maxWidth && rest.length > 1) {
                        var cut = rest.length
                        while (cut > 1 && paint.measureText(rest.substring(0, cut)) > maxWidth) cut--
                        lines += rest.substring(0, cut)
                        rest = rest.substring(cut)
                    }
                    current = StringBuilder(rest)
                } else {
                    current = StringBuilder(word)
                }
            }
        }
        if (current.isNotEmpty()) lines += current.toString()
        return if (lines.isEmpty()) listOf("") else lines
    }

    /**
     * Writes a zip file with entries.json and the kept recordings.
     * The zip itself is not encrypted: the user is warned in the UI.
     */
    suspend fun writeBackup(uri: Uri, entries: List<DiaryEntry>, settings: AppSettings) = withContext(Dispatchers.IO) {
        val dtos = mutableListOf<EntryDto>()
        val audioFiles = mutableListOf<Pair<String, File>>()
        for (entry in entries) {
            val audio = entry.audioPath?.let { File(it) }?.takeIf { it.exists() }
            val name = audio?.let { "recordings/${entry.id}_${it.name}" }
            if (audio != null && name != null) audioFiles += name to audio
            dtos += EntryDto.from(entry, name)
        }
        val backup = BackupDto(
            entries = dtos,
            includesAudio = audioFiles.isNotEmpty(),
            settings = mapOf(
                "themeMode" to settings.themeMode.name,
                "speechLanguage" to settings.speechLanguage.name,
                "writingMode" to settings.writingMode.name,
                "remindersEnabled" to settings.remindersEnabled.toString(),
                "reminderHour" to settings.reminderHour.toString(),
                "reminderMinute" to settings.reminderMinute.toString()
            )
        )
        try {
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                ZipOutputStream(stream.buffered()).use { zip ->
                    zip.putNextEntry(ZipEntry("entries.json"))
                    zip.write(json.encodeToString(BackupDto.serializer(), backup).toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                    for ((name, file) in audioFiles) {
                        zip.putNextEntry(ZipEntry(name))
                        file.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            } ?: throw ExportException("Could not open the selected file.")
        } catch (e: ExportException) {
            throw e
        } catch (t: Throwable) {
            throw ExportException("Could not write the backup.", t)
        }
    }

    suspend fun readBackup(uri: Uri): BackupDto = withContext(Dispatchers.IO) {
        var backupJson: String? = null
        val audioFolder = File(context.filesDir, "recordings").apply { mkdirs() }
        try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ZipInputStream(stream.buffered()).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (entry.name == "entries.json") {
                            backupJson = zip.readBytes().toString(Charsets.UTF_8)
                        } else if (entry.name.startsWith("recordings/")) {
                            val target = File(audioFolder, File(entry.name).name)
                            FileOutputStream(target).use { out -> zip.copyTo(out) }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            } ?: throw ExportException("Could not read the selected backup.")
        } catch (e: ExportException) {
            throw e
        } catch (t: Throwable) {
            throw ExportException("This file is not a Dayvoice backup, or it is damaged.", t)
        }
        val raw = backupJson ?: throw ExportException("This file is not a Dayvoice backup.")
        val backup = try {
            json.decodeFromString(BackupDto.serializer(), raw)
        } catch (t: Throwable) {
            throw ExportException("The backup content is damaged.", t)
        }
        if (backup.format != BackupDto.FORMAT) throw ExportException("This is not a Dayvoice backup.")
        backup
    }
}
