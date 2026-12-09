package com.dayvoice.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dayvoice.domain.model.AppSettings
import com.dayvoice.domain.model.DiaryEntry
import com.dayvoice.domain.model.Draft
import com.dayvoice.domain.repository.EntryRepository
import com.dayvoice.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val entryRepository: EntryRepository,
    settingsRepository: SettingsRepository
) : ViewModel() {

    private val today: LocalDate = LocalDate.now()

    val settings: StateFlow<AppSettings> = settingsRepository.settings.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings()
    )

    val todayEntries: StateFlow<List<DiaryEntry>> = entryRepository.observeForDate(today).stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList()
    )

    val recentEntries: StateFlow<List<DiaryEntry>> = entryRepository.observeRecent(4).stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList()
    )

    val draft: StateFlow<Draft?> = entryRepository.observeDraft().stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), null
    )

    /** How many entries were written this week, counted from Monday. */
    val weekCount: StateFlow<Int> = entryRepository.observeAll()
        .map { entries ->
            val monday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            entries.count { !it.entryDate.isBefore(monday) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun toggleFavorite(entry: DiaryEntry) {
        viewModelScope.launch { entryRepository.setFavorite(entry.id, !entry.favorite) }
    }

    fun discardDraft() {
        viewModelScope.launch { entryRepository.clearDraft() }
    }
}
