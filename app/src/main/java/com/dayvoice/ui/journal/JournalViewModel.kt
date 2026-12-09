package com.dayvoice.ui.journal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dayvoice.domain.model.DiaryEntry
import com.dayvoice.domain.model.Mood
import com.dayvoice.domain.repository.EntryFilter
import com.dayvoice.domain.repository.EntryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class JournalViewModel @Inject constructor(
    private val entryRepository: EntryRepository
) : ViewModel() {

    private val _filter = MutableStateFlow(EntryFilter())
    val filter: StateFlow<EntryFilter> = _filter.asStateFlow()

    val entries: StateFlow<List<DiaryEntry>> = _filter
        .debounce(180)
        .flatMapLatest { entryRepository.observeFiltered(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val tags: StateFlow<List<String>> = entryRepository.observeTags().stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList()
    )

    fun setQuery(query: String) {
        _filter.value = _filter.value.copy(query = query)
    }

    fun setMood(mood: Mood?) {
        _filter.value = _filter.value.copy(mood = mood)
    }

    fun setTag(tag: String?) {
        _filter.value = _filter.value.copy(tag = tag)
    }

    fun toggleFavoritesOnly() {
        _filter.value = _filter.value.copy(favoritesOnly = !_filter.value.favoritesOnly)
    }

    fun clearFilters() {
        _filter.value = EntryFilter()
    }

    fun toggleFavorite(entry: DiaryEntry) {
        viewModelScope.launch { entryRepository.setFavorite(entry.id, !entry.favorite) }
    }
}
