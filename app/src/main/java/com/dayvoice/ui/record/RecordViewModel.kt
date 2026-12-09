package com.dayvoice.ui.record

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dayvoice.data.speech.AudioRecorder
import com.dayvoice.domain.ai.AiConfig
import com.dayvoice.domain.ai.AiRequest
import com.dayvoice.domain.ai.LocalTextFormatter
import com.dayvoice.domain.model.DiaryEntry
import com.dayvoice.domain.model.Draft
import com.dayvoice.domain.model.Mood
import com.dayvoice.domain.model.SpeechLanguage
import com.dayvoice.domain.model.WritingMode
import com.dayvoice.domain.repository.EntryRepository
import com.dayvoice.domain.repository.SettingsRepository
import com.dayvoice.domain.voice.SpeechEvent
import com.dayvoice.domain.voice.SpeechFailure
import com.dayvoice.domain.voice.SpeechProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import javax.inject.Inject

enum class RecordPhase { IDLE, LISTENING, REVIEW, SAVING, SAVED }

data class RecordUiState(
    val phase: RecordPhase = RecordPhase.IDLE,
    val title: String = "",
    val original: String = "",
    val partial: String = "",
    val improved: String? = null,
    val selectedOriginal: Boolean = false,
    val mode: WritingMode = WritingMode.NATURAL,
    val language: SpeechLanguage = SpeechLanguage.ENGLISH,
    val onDevice: Boolean = true,
    val keepAudio: Boolean = true,
    val aiReady: Boolean = false,
    val aiConsent: Boolean = false,
    val isImproving: Boolean = false,
    val aiUsed: Boolean = false,
    val localFallback: Boolean = false,
    val aiMessage: String? = null,
    val error: String? = null,
    val errorKind: SpeechFailure? = null,
    val level: Float = 0f,
    val elapsedSeconds: Int = 0,
    val isStopping: Boolean = false,
    val mood: Mood? = null,
    val audioPath: String? = null,
    val audioNote: String? = null,
    val showAiConsent: Boolean = false,
    val loadingSettings: Boolean = true,
    val savedEntryId: Long? = null
) {
    val content: String
        get() = if (selectedOriginal) original else improved?.takeIf { it.isNotBlank() } ?: original

    val hasComparison: Boolean
        get() = !improved.isNullOrBlank() && improved != original
}

sealed interface RecordEvent {
    data class Saved(val id: Long) : RecordEvent
    data object OpenEditor : RecordEvent
}

@HiltViewModel
class RecordViewModel @Inject constructor(
    private val speechProvider: SpeechProvider,
    private val entryRepository: EntryRepository,
    private val settingsRepository: SettingsRepository,
    private val aiProvider: com.dayvoice.domain.ai.AiWritingProvider,
    private val audioRecorder: AudioRecorder
) : ViewModel() {

    private val _state = MutableStateFlow(RecordUiState())
    val state: StateFlow<RecordUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<RecordEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<RecordEvent> = _events.asSharedFlow()

    private var speechJob: Job? = null
    private var timerJob: Job? = null
    private var audioFile: File? = null

    init {
        viewModelScope.launch {
            val settings = settingsRepository.current()
            _state.update {
                it.copy(
                    language = settings.speechLanguage,
                    onDevice = settings.preferOnDeviceSpeech,
                    keepAudio = settings.keepAudio,
                    mode = settings.writingMode,
                    aiReady = settings.aiReady,
                    aiConsent = settings.aiConsent,
                    loadingSettings = false
                )
            }
        }
    }

    fun startListening() {
        if (_state.value.phase == RecordPhase.LISTENING) {
            stopListening()
            return
        }
        if (!speechProvider.isAvailable()) {
            _state.update {
                it.copy(
                    error = "This device has no speech recognition service. You can still type an entry.",
                    errorKind = SpeechFailure.NO_RECOGNISER
                )
            }
            return
        }
        audioFile = if (_state.value.keepAudio) startAudioRecording() else null
        _state.update {
            it.copy(
                phase = RecordPhase.LISTENING,
                partial = "",
                error = null,
                errorKind = null,
                level = 0f,
                elapsedSeconds = 0,
                isStopping = false,
                audioPath = null,
                audioNote = null,
                aiMessage = null,
                savedEntryId = null
            )
        }
        startTimer()
        val language = _state.value.language
        val onDevice = _state.value.onDevice
        speechJob?.cancel()
        speechJob = viewModelScope.launch {
            speechProvider.listen(language, onDevice).collect { event ->
                when (event) {
                    SpeechEvent.Ready, SpeechEvent.Listening -> Unit
                    is SpeechEvent.Level -> _state.update { it.copy(level = event.level) }
                    is SpeechEvent.Partial -> _state.update { it.copy(partial = event.text) }
                    is SpeechEvent.Final -> onFinal(event.text)
                    is SpeechEvent.Failure -> onFailure(event)
                }
            }
        }
    }

    fun stopListening() {
        if (_state.value.phase != RecordPhase.LISTENING) return
        _state.update { it.copy(isStopping = true, level = 0f) }
        speechProvider.stop()
    }

    fun cancelListening() {
        speechJob?.cancel()
        speechProvider.cancel()
        audioRecorder.cancel()
        audioFile = null
        stopTimer()
        _state.update {
            it.copy(
                phase = RecordPhase.IDLE,
                partial = "",
                level = 0f,
                elapsedSeconds = 0,
                isStopping = false,
                audioPath = null,
                audioNote = null
            )
        }
    }

    fun cancelReview() {
        _state.update {
            it.copy(
                phase = RecordPhase.IDLE,
                original = "",
                partial = "",
                improved = null,
                title = "",
                selectedOriginal = false,
                mood = null,
                audioPath = null,
                aiMessage = null,
                aiUsed = false,
                localFallback = false,
                level = 0f,
                elapsedSeconds = 0,
                isStopping = false
            )
        }
        viewModelScope.launch { entryRepository.clearDraft() }
    }

    fun retry() {
        _state.update { it.copy(error = null, errorKind = null, phase = RecordPhase.IDLE) }
        startListening()
    }

    fun dismissError() {
        _state.update { it.copy(error = null, errorKind = null) }
    }

    fun setLanguage(language: SpeechLanguage) {
        _state.update { it.copy(language = language) }
        viewModelScope.launch {
            settingsRepository.update { it.copy(speechLanguage = language) }
        }
    }

    fun toggleOnDevice() {
        val newValue = !_state.value.onDevice
        _state.update { it.copy(onDevice = newValue) }
        viewModelScope.launch { settingsRepository.update { it.copy(preferOnDeviceSpeech = newValue) } }
    }

    fun setMode(mode: WritingMode) {
        _state.update { it.copy(mode = mode, selectedOriginal = mode == WritingMode.ORIGINAL) }
    }

    fun updateTitle(title: String) {
        _state.update { it.copy(title = title) }
    }

    fun updateContent(text: String) {
        _state.update {
            if (it.selectedOriginal) it.copy(original = text)
            else it.copy(improved = text)
        }
    }

    fun setMood(mood: Mood?) {
        _state.update { it.copy(mood = mood) }
    }

    fun showOriginal() {
        _state.update { it.copy(selectedOriginal = true) }
    }

    fun showImproved() {
        _state.update { it.copy(selectedOriginal = false) }
    }

    fun regenerate() {
        val current = _state.value
        if (current.original.isBlank()) return
        if (!current.aiReady) {
            _state.update {
                it.copy(
                    improved = LocalTextFormatter.tidyWithParagraphs(current.original),
                    localFallback = true,
                    aiUsed = false,
                    aiMessage = "AI is off, so the text was formatted on this device."
                )
            }
            return
        }
        if (!current.aiConsent) {
            _state.update { it.copy(showAiConsent = true) }
            return
        }
        improve()
    }

    fun allowAiConsent() {
        _state.update { it.copy(showAiConsent = false, aiConsent = true) }
        viewModelScope.launch { settingsRepository.update { it.copy(aiConsent = true) } }
        improve()
    }

    fun declineAiConsent() {
        _state.update {
            it.copy(
                showAiConsent = false,
                improved = LocalTextFormatter.tidyWithParagraphs(it.original),
                localFallback = true,
                aiUsed = false,
                aiMessage = "AI was skipped. The text was formatted on this device."
            )
        }
    }

    fun save() {
        val current = _state.value
        val content = current.content.trim()
        if (content.isBlank()) {
            _state.update { it.copy(error = "There is nothing to save yet. Speak or type some text.") }
            return
        }
        _state.update { it.copy(phase = RecordPhase.SAVING) }
        viewModelScope.launch {
            try {
                val entry = DiaryEntry(
                    title = current.title.trim().ifBlank { LocalTextFormatter.suggestTitle(content) },
                    content = content,
                    originalTranscription = current.original.ifBlank { null },
                    improvedContent = current.improved,
                    writingMode = current.mode,
                    entryDate = LocalDate.now(),
                    mood = current.mood,
                    audioPath = current.audioPath
                )
                val id = entryRepository.upsert(entry)
                entryRepository.clearDraft()
                _state.update { it.copy(phase = RecordPhase.SAVED, savedEntryId = id) }
                _events.emit(RecordEvent.Saved(id))
            } catch (t: Throwable) {
                _state.update {
                    it.copy(
                        phase = RecordPhase.REVIEW,
                        error = "The entry could not be saved. Your text is still here. ${t.message.orEmpty()}"
                    )
                }
            }
        }
    }

    fun editInEditor() {
        persistDraft { _events.tryEmit(RecordEvent.OpenEditor) }
    }

    override fun onCleared() {
        super.onCleared()
        speechProvider.cancel()
        audioRecorder.cancel()
        stopTimer()
    }

    private fun onFinal(text: String) {
        stopTimer()
        speechProvider.cancel()
        val audio = stopAudioRecording()
        val cleaned = text.trim()
        if (cleaned.isBlank()) {
            _state.update {
                it.copy(
                    phase = RecordPhase.IDLE,
                    error = "I did not catch any words. Try again, a little closer to the microphone.",
                    errorKind = SpeechFailure.NO_MATCH,
                    level = 0f,
                    isStopping = false
                )
            }
            return
        }
        val mode = _state.value.mode
        val preview = if (mode.usesAi) LocalTextFormatter.tidyWithParagraphs(cleaned) else null
        _state.update {
            it.copy(
                phase = RecordPhase.REVIEW,
                partial = "",
                original = cleaned,
                improved = preview,
                title = LocalTextFormatter.suggestTitle(cleaned),
                selectedOriginal = mode == WritingMode.ORIGINAL,
                level = 0f,
                isStopping = false,
                audioPath = audio?.absolutePath,
                audioNote = if (_state.value.keepAudio && audio == null)
                    "The recording could not be kept on this device, but your text is safe." else null,
                localFallback = preview != null,
                aiUsed = false
            )
        }
        persistDraft()
        val current = _state.value
        if (current.mode.usesAi && current.aiReady) {
            if (current.aiConsent) improve() else _state.update { it.copy(showAiConsent = true) }
        } else if (current.mode.usesAi) {
            _state.update {
                it.copy(
                    aiMessage = "AI is off. The text was formatted on this device.",
                    localFallback = true
                )
            }
        }
    }

    private fun onFailure(event: SpeechEvent.Failure) {
        stopTimer()
        speechProvider.cancel()
        val audio = stopAudioRecording()
        val partialText = event.partialText.trim()
        if (partialText.isNotBlank()) {
            onFinal(partialText)
            return
        }
        _state.update {
            it.copy(
                phase = RecordPhase.IDLE,
                error = event.message,
                errorKind = event.kind,
                level = 0f,
                isStopping = false,
                audioPath = audio?.absolutePath
            )
        }
    }

    private fun improve() {
        val current = _state.value
        if (current.original.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(isImproving = true, aiMessage = null) }
            try {
                val settings = settingsRepository.current()
                val result = aiProvider.improve(
                    request = AiRequest(
                        text = current.original,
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
                        aiUsed = true,
                        localFallback = false,
                        aiMessage = "Improved by ${settings.aiModel}. Your original is kept.",
                        selectedOriginal = false
                    )
                }
            } catch (t: Throwable) {
                _state.update {
                    it.copy(
                        isImproving = false,
                        improved = LocalTextFormatter.tidyWithParagraphs(current.original),
                        localFallback = true,
                        aiUsed = false,
                        aiMessage = "${t.message ?: "The AI service is unavailable."} Your text is safe and was formatted on this device."
                    )
                }
            }
        }
    }

    private fun persistDraft(onDone: (() -> Unit)? = null) {
        val current = _state.value
        val draft = Draft(
            entryId = null,
            title = current.title,
            content = current.content,
            originalTranscription = current.original.ifBlank { null },
            improvedContent = current.improved,
            writingMode = current.mode.name,
            entryDate = LocalDate.now().toString(),
            mood = current.mood?.name,
            updatedAt = System.currentTimeMillis()
        )
        if (draft.isEmpty) return
        viewModelScope.launch {
            entryRepository.saveDraft(draft)
            onDone?.invoke()
        }
    }

    @Suppress("unused")
    private fun startAudioRecording(): File? {
        return try {
            audioRecorder.start()
        } catch (t: Throwable) {
            _state.update {
                it.copy(audioNote = "Audio could not be recorded (the microphone may be busy). Your text is safe.")
            }
            null
        }
    }

    private fun stopAudioRecording(): File? = try {
        val file = audioRecorder.stop()
        audioFile = file
        file
    } catch (t: Throwable) {
        null
    } finally {
        audioFile = null
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1_000)
                _state.update { it.copy(elapsedSeconds = it.elapsedSeconds + 1) }
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }
}
