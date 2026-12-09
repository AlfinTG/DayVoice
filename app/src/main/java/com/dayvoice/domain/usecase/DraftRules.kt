package com.dayvoice.domain.usecase

import com.dayvoice.domain.model.DiaryEntry

/** Rules used by the editor to decide when a draft is worth saving. */
object DraftRules {
    fun shouldPersist(entry: DiaryEntry): Boolean =
        entry.title.isNotBlank() ||
            entry.content.isNotBlank() ||
            !entry.originalTranscription.isNullOrBlank()

    fun canSave(entry: DiaryEntry): Boolean =
        entry.content.isNotBlank() || entry.title.isNotBlank()
}

object TagParser {
    /** Accepts "work, study  hindi" and returns clean, unique tags. */
    fun parse(input: String): List<String> =
        input.split(',', ';', ' ')
            .map { it.trim().removePrefix("#").lowercase() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(12)

    fun join(tags: List<String>): String = tags.joinToString(", ")
}

/** Simple helpers for grouping entries in the UI. */
object EntryGroups {
    fun groupByDate(entries: List<DiaryEntry>): List<Pair<java.time.LocalDate, List<DiaryEntry>>> =
        entries.groupBy { it.entryDate }
            .toSortedMap(compareByDescending { it })
            .map { (date, list) -> date to list.sortedByDescending { it.createdAt } }
}
