package com.dayvoice.ui.editor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dayvoice.domain.ai.AiConfig
import com.dayvoice.domain.ai.AiRequest
import com.dayvoice.domain.ai.AiWritingProvider
import com.dayvoice.domain.ai.LocalTextFormatter
import com.dayvoice.domain.model.DiaryEntry
import com.dayvoice.domain.model.Draft
import com.dayvoice.domain.model.Mood
import com.dayvoice.domain.model.WritingMode
import com.dayvoice.domain.repository.EntryRepository
import com.dayvoice.domain.repository.SettingsRepository
import com.dayvoice.domain.usecase.DraftRules
import com.dayvoice.domain.usecase.TagParser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

enum class ReflectionField { HIGHLIGHTS, LEARNED, GRATEFUL, GOALS, THOUGHTS }

data class EditorUiState(
    val loading: Boolean = true,
    val entryId: Long = 0L,
    val title: String = "",
    val content: String = "",
    val original: String? = null,
    val improved: String? = null,
    val mode: WritingMode = WritingMode.NATURAL,
    val entryDate: LocalDate = LocalDate.now(),
    val createdAt: Long = 0L,
    val mood: Mood? = null,
    val tagsText: String = "",
    val favorite: Boolean = false,
    val highlights: String = "",
    val learned: String = "",
    val grateful: String = "",
    val goalsTomorrow: String = "",
    val thoughts: String = "",
    val showReflection: Boolean = false,
    val showOriginalTab: Boolean = false,
    val isImproving: Boolean = false,
    val aiReady: Boolean = false,
    val aiConsent: Boolean = false,
    val showConsentDialog: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val saved: Boolean = false,
    val deleted: Boolean = false,
    val showDeleteConfirm: Boolean = false,
    val audioPath: String? = null,
    val draftSavedAt: Long = 0L
) {
    val hasOriginal: Boolean
        get() = !original.isNullOrBlank()

    val canSave: Boolean
        get() = content.isNotBlank() || title.isNotBlank()
}

@HiltViewModel
class EditorViewModel @Inject constructor(
    private val entryRepository: EntryRepository,
    private val settingsRepository: SettingsRepository,
    private val aiProvider: AiWritingProvider,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val requestedId: Long = savedStateHandle.get<Long>("entryId") ?: -1L

    private val _state = MutableStateFlow(EditorUiState(entryId = requestedId.coerceAtLeast(0L), loading = true))
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    private var autosaveJob: Job? = null

    init {
        load()
    }

    private fun load() {
        viewModelScope.launch {
            val settings = settingsRepository.current()
            if (requestedId > 0L) {
                val entry = entryRepository.get(requestedId)
                if (entry == null) {
                    _state.update {
                        it.copy(loading = false, error = "This entry no longer exists.")
                    }
                    return@launch
                }
                _state.update {
                    it.copy(
                        loading = false,
                        entryId = entry.id,
                        title = entry.title,
                        content = entry.content,
                        original = entry.originalTranscription,
                        improved = entry.improvedContent,
                        mode = entry.writingMode ?: settings.writingMode,
                        entryDate = entry.entryDate,
                        createdAt = entry.createdAt,
                        mood = entry.mood,
                        tagsText = TagParser.join(entry.tags),
                        favorite = entry.favorite,
                        highlights = entry.highlights.orEmpty(),
                        learned = entry.learned.orEmpty(),
                        grateful = entry.grateful.orEmpty(),
                        goalsTomorrow = entry.goalsTomorrow.orEmpty(),
                        thoughts = entry.thoughts.orEmpty(),
                        showReflection = listOf(
                            entry.highlights, entry.learned, entry.grateful,
                            entry.goalsTomorrow, entry.thoughts
                        ).any { !it.isNullOrBlank() },
                        aiReady = settings.aiReady,
                        aiConsent = settings.aiConsent,
                        audioPath = entry.audioPath
                    )
                }
                return@launch
            }

            val draft = entryRepository.observeDraft().first()
            if (draft != null && !draft.isEmpty) {
                _state.update {
                    it.copy(
                        loading = false,
                        entryId = draft.entryId ?: 0L,
                        title = draft.title,
                        content = draft.content,
                        original = draft.originalTranscription,
                        improved = draft.improvedContent,
                        mode = WritingMode.fromName(draft.writingMode),
                        entryDate = runCatching { LocalDate.parse(draft.entryDate) }.getOrDefault(LocalDate.now()),
                        mood = Mood.fromName(draft.mood),
                        tagsText = TagParser.join(draft.tags),
                        favorite = draft.favorite,
                        highlights = draft.highlights,
                        learned = draft.learned,
                        grateful = draft.grateful,
                        goalsTomorrow = draft.goalsTomorrow,
                        thoughts = draft.thoughts,
                        showReflection = listOf(
                            draft.highlights, draft.learned, draft.grateful,
                            draft.goalsTomorrow, draft.thoughts
                        ).any { it.isNotBlank() },
                        message = "Restored your unfinished entry.",
                        aiReady = settings.aiReady,
                        aiConsent = settings.aiConsent
                    )
                }
            } else {
                _state.update {
                    it.copy(loading = false, mode = settings.writingMode, aiReady = settings.aiReady, aiConsent = settings.aiConsent)
                }
            }
        }
    }

    fun updateTitle(value: String) {
        _state.update { it.copy(title = value) }
        scheduleAutosave()
    }

    fun updateContent(value: String) {
        _state.update { it.copy(content = value) }
        scheduleAutosave()
    }

    fun updateTags(value: String) {
        _state.update { it.copy(tagsText = value) }
        scheduleAutosave()
    }

    fun setMood(mood: Mood?) {
        _state.update { it.copy(mood = mood) }
        scheduleAutosave()
    }

    fun updateReflection(field: ReflectionField, value: String) {
        _state.update {
            when (field) {
                ReflectionField.HIGHLIGHTS -> it.copy(highlights = value)
                ReflectionField.LEARNED -> it.copy(learned = value)
                ReflectionField.GRATEFUL -> it.copy(grateful = value)
                ReflectionField.GOALS -> it.copy(goalsTomorrow = value)
                ReflectionField.THOUGHTS -> it.copy(thoughts = value)
            }
        }
        scheduleAutosave()
    }

    fun toggleReflection() {
        _state.update { it.copy(showReflection = !it.showReflection) }
    }

    fun toggleFavorite() {
        _state.update { it.copy(favorite = !it.favorite) }
    }

    fun setMode(mode: WritingMode) {
        _state.update { it.copy(mode = mode) }
    }

    fun showOriginalTab(show: Boolean) {
        _state.update { it.copy(showOriginalTab = show) }
    }

    fun useImprovedText() {
        _state.update { it.copy(content = it.improved ?: it.content, showOriginalTab = false) }
        scheduleAutosave()
    }

    fun useOriginalText() {
        val original = _state.value.original ?: return
        _state.update { it.copy(content = original, showOriginalTab = false) }
        scheduleAutosave()
    }

    fun requestImprovement() {
        val current = _state.value
        val source = current.content.takeIf { it.isNotBlank() } ?: current.original.orEmpty()
        if (source.isBlank()) {
            _state.update { it.copy(error = "Write or speak something first.") }
            return
        }
        if (!current.aiReady) {
            val formatted = LocalTextFormatter.tidyWithParagraphs(source)
            _state.update {
                it.copy(
                    improved = formatted,
                    showOriginalTab = false,
                    message = "AI is off. The text was formatted on this device."
                )
            }
            return
        }
        if (!current.aiConsent) {
            _state.update { it.copy(showConsentDialog = true) }
            return
        }
        improve(source)
    }

    fun allowConsentAndImprove() {
        _state.update { it.copy(showConsentDialog = false, aiConsent = true) }
        viewModelScope.launch { settingsRepository.update { it.copy(aiConsent = true) } }
        val source = _state.value.content.takeIf { it.isNotBlank() } ?: _state.value.original.orEmpty()
        if (source.isNotBlank()) improve(source)
    }

    fun dismissConsent() {
        _state.update { it.copy(showConsentDialog = false) }
    }

    fun requestDelete() {
        _state.update { it.copy(showDeleteConfirm = true) }
    }

    fun dismissDelete() {
        _state.update { it.copy(showDeleteConfirm = false) }
    }

    fun delete() {
        val id = _state.value.entryId
        viewModelScope.launch {
            if (id > 0L) entryRepository.delete(id)
            entryRepository.clearDraft()
            _state.update { it.copy(deleted = true, showDeleteConfirm = false) }
        }
    }

    fun save() {
        val current = _state.value
        if (!current.canSave) {
            _state.update { it.copy(error = "Add a title or some text before saving.") }
            return
        }
        val content = current.content.trim()
        val entry = DiaryEntry(
            id = current.entryId,
            title = current.title.trim().ifBlank { LocalTextFormatter.suggestTitle(content) },
            content = content,
            originalTranscription = current.original,
            improvedContent = current.improved,
            writingMode = current.mode,
            entryDate = current.entryDate,
            createdAt = current.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            mood = current.mood,
            tags = TagParser.parse(current.tagsText),
            favorite = current.favorite,
            audioPath = current.audioPath,
            highlights = current.highlights.ifBlank { null },
            learned = current.learned.ifBlank { null },
            grateful = current.grateful.ifBlank { null },
            goalsTomorrow = current.goalsTomorrow.ifBlank { null },
            thoughts = current.thoughts.ifBlank { null }
        )
        viewModelScope.launch {
            try {
                val id = entryRepository.upsert(entry)
                entryRepository.clearDraft()
                _state.update { it.copy(saved = true, entryId = id) }
            } catch (t: Throwable) {
                _state.update { it.copy(error = "Could not save this entry. ${t.message.orEmpty()}") }
            }
        }
    }

    fun discardDraft() {
        viewModelScope.launch { entryRepository.clearDraft() }
        _state.update {
            it.copy(
                title = "",
                content = "",
                original = null,
                improved = null,
                mood = null,
                tagsText = "",
                highlights = "",
                learned = "",
                grateful = "",
                goalsTomorrow = "",
                thoughts = "",
                message = "Draft discarded."
            )
        }
    }

    fun clearMessage() {
        _state.update { it.copy(message = null, error = null) }
    }

    private fun improve(source: String) {
        val current = _state.value
        viewModelScope.launch {
            _state.update { it.copy(isImproving = true, message = null, error = null) }
            try {
                val settings = settingsRepository.current()
                val result = aiProvider.improve(
                    request = AiRequest(
                        text = source,
                        mode = current.mode,
                        language = settings.speechLanguage,
                        title = current.title.ifBlank { null }
                    ),
                    config = AiConfig(settings.aiEndpoint, settings.aiModel, settings.aiApiKey)
                )
                _state.update {
                    it.copy(
                        isImproving = false,
                        improved = result,
                        showOriginalTab = false,
                        message = "Improved by ${settings.aiModel}. Your original text is kept."
                    )
                }
            } catch (t: Throwable) {
                val formatted = LocalTextFormatter.tidyWithParagraphs(source)
                _state.update {
                    it.copy(
                        isImproving = false,
                        improved = formatted,
                        message = "${t.message ?: "The AI service is unavailable."} The text was formatted on this device instead."
                    )
                }
            }
        }
    }

    private fun scheduleAutosave() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(700)
            val current = _state.value
            val probe = DiaryEntry(
                id = current.entryId,
                title = current.title,
                content = current.content,
                originalTranscription = current.original,
                createdAt = current.createdAt
            )
            if (!DraftRules.shouldPersist(probe)) return@launch
            val draft = Draft(
                entryId = current.entryId.takeIf { it > 0L },
                title = current.title,
                content = current.content,
                originalTranscription = current.original,
                improvedContent = current.improved,
                writingMode = current.mode.name,
                entryDate = current.entryDate.toString(),
                mood = current.mood?.name,
                tags = TagParser.parse(current.tagsText),
                favorite = current.favorite,
                highlights = current.highlights,
                learned = current.learned,
                grateful = current.grateful,
                goalsTomorrow = current.goalsTomorrow,
                thoughts = current.thoughts,
                updatedAt = System.currentTimeMillis()
            )
            entryRepository.saveDraft(draft)
            _state.update { it.copy(draftSavedAt = System.currentTimeMillis()) }
        }
    }

}
