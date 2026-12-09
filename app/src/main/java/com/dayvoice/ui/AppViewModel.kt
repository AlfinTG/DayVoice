package com.dayvoice.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dayvoice.data.reminder.ReminderScheduler
import com.dayvoice.domain.model.AppSettings
import com.dayvoice.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppViewModel @Inject constructor(
    settingsRepository: SettingsRepository,
    private val reminderScheduler: ReminderScheduler
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppSettings()
    )

    private val _locked = MutableStateFlow(false)
    val locked: StateFlow<Boolean> = _locked.asStateFlow()

    private var lockDecided = false
    private var backgroundedAt = 0L
    private var reminderSignature: String? = null

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect { current ->
                if (!lockDecided) {
                    lockDecided = true
                    _locked.value = current.appLockEnabled
                } else if (!current.appLockEnabled) {
                    _locked.value = false
                }
                val signature = "${current.remindersEnabled}-${current.reminderHour}-${current.reminderMinute}"
                if (signature != reminderSignature) {
                    reminderSignature = signature
                    reminderScheduler.apply(current)
                }
            }
        }
    }

    fun onBackground() {
        backgroundedAt = System.currentTimeMillis()
    }

    fun onForeground() {
        if (!lockDecided) return
        val current = settings.value
        if (!current.appLockEnabled) return
        val away = System.currentTimeMillis() - backgroundedAt
        if (backgroundedAt > 0L && away >= current.autoLockMinutes * 60_000L) {
            _locked.value = true
        }
    }

    fun unlock() {
        backgroundedAt = 0L
        _locked.value = false
    }

    fun lockNow() {
        _locked.value = true
    }
}
