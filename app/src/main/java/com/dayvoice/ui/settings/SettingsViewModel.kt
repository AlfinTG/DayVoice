package com.dayvoice.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dayvoice.data.export.ExportManager
import com.dayvoice.data.reminder.ReminderScheduler
import com.dayvoice.domain.ai.AiConfig
import com.dayvoice.domain.ai.AiWritingProvider
import com.dayvoice.domain.model.AppSettings
import com.dayvoice.domain.model.SpeechLanguage
import com.dayvoice.domain.model.ThemeMode
import com.dayvoice.domain.model.WritingMode
import com.dayvoice.domain.repository.EntryRepository
import com.dayvoice.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val entryRepository: EntryRepository,
    private val aiProvider: AiWritingProvider,
    private val exportManager: ExportManager,
    private val reminderScheduler: ReminderScheduler,
    @ApplicationContext private val context: Context
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings()
    )

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    fun setTheme(mode: ThemeMode) = update { it.copy(themeMode = mode) }
    fun setLanguage(language: SpeechLanguage) = update { it.copy(speechLanguage = language) }
    fun setOnDeviceSpeech(value: Boolean) = update { it.copy(preferOnDeviceSpeech = value) }
    fun acknowledgeCloudSpeech(value: Boolean) = update { it.copy(cloudSpeechAcknowledged = value) }
    fun setKeepAudio(value: Boolean) = update { it.copy(keepAudio = value) }
    fun setAiEnabled(value: Boolean) = update { it.copy(aiEnabled = value) }
    fun setAiEndpoint(value: String) = update { it.copy(aiEndpoint = value) }
    fun setAiModel(value: String) = update { it.copy(aiModel = value) }
    fun setAiApiKey(value: String) = update { it.copy(aiApiKey = value) }
    fun setAiConsent(value: Boolean) = update { it.copy(aiConsent = value) }
    fun setWritingMode(mode: WritingMode) = update { it.copy(writingMode = mode) }
    fun setAppLock(value: Boolean) = update { it.copy(appLockEnabled = value) }
    fun setAutoLockMinutes(minutes: Int) = update { it.copy(autoLockMinutes = minutes) }

    fun setRemindersEnabled(value: Boolean) {
        update { it.copy(remindersEnabled = value) }
        viewModelScope.launch { reminderScheduler.apply(settingsRepository.current()) }
    }

    fun setReminderTime(hour: Int, minute: Int) {
        update { it.copy(reminderHour = hour, reminderMinute = minute) }
        viewModelScope.launch { reminderScheduler.apply(settingsRepository.current()) }
    }

    fun testAi() = launchAction("Testing the AI connection…") {
        val current = settingsRepository.current()
        val reply = aiProvider.testConnection(
            AiConfig(current.aiEndpoint, current.aiModel, current.aiApiKey)
        )
        _messages.emit(reply)
    }

    fun exportAllTxt(uri: Uri) = launchAction("Exporting entries…") {
        val entries = entryRepository.getAll()
        if (entries.isEmpty()) {
            _messages.emit("There are no entries to export yet.")
            return@launchAction
        }
        val text = entries.joinToString("\n\n────────────────────\n\n") { exportManager.entryAsText(it) }
        exportManager.writeText(uri, text)
        _messages.emit("Exported ${entries.size} entries as plain text. This file is not encrypted.")
    }

    fun exportAllJson(uri: Uri) = launchAction("Exporting entries…") {
        val entries = entryRepository.getAll()
        if (entries.isEmpty()) {
            _messages.emit("There are no entries to export yet.")
            return@launchAction
        }
        exportManager.writeText(uri, exportManager.entriesAsJson(entries))
        _messages.emit("Exported ${entries.size} entries as JSON. This file is not encrypted.")
    }

    fun exportAllPdf(uri: Uri) = launchAction("Building the PDF…") {
        val entries = entryRepository.getAll()
        if (entries.isEmpty()) {
            _messages.emit("There are no entries to export yet.")
            return@launchAction
        }
        exportManager.writePdf(uri, entries)
        _messages.emit("PDF created with ${entries.size} entries. This file is not encrypted.")
    }

    fun backup(uri: Uri) = launchAction("Creating the backup…") {
        val entries = entryRepository.getAll()
        exportManager.writeBackup(uri, entries, settingsRepository.current())
        _messages.emit("Backup created with ${entries.size} entries. Keep it somewhere safe; it is not encrypted.")
    }

    fun restore(uri: Uri) = launchAction("Restoring the backup…") {
        val backup = exportManager.readBackup(uri)
        if (backup.entries.isEmpty()) {
            _messages.emit("This backup contains no entries.")
            return@launchAction
        }
        val folder = File(context.filesDir, "recordings")
        val entries = backup.entries.map { dto ->
            val audio = dto.audioFileName
                ?.let { File(folder, File(it).name) }
                ?.takeIf { it.exists() }
                ?.absolutePath
            dto.toDomain().copy(audioPath = audio)
        }
        entryRepository.saveAll(entries)
        _messages.emit("Restored ${entries.size} entries. They were added to your journal.")
    }

    private fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { settingsRepository.update(transform) }
    }

    private fun launchAction(busyMessage: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            try {
                block()
            } catch (t: Throwable) {
                _messages.emit(t.message ?: busyMessage)
            } finally {
                _busy.value = false
            }
        }
    }
}
