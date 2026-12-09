package com.dayvoice.ui.journal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dayvoice.domain.model.DiaryEntry
import com.dayvoice.domain.model.Mood
import com.dayvoice.domain.usecase.EntryGroups
import com.dayvoice.ui.components.EntryCard
import com.dayvoice.util.formatLongDate
import com.dayvoice.util.formatShortDate

@Composable
fun JournalScreen(
    onOpenEntry: (Long) -> Unit,
    onRecord: () -> Unit,
    viewModel: JournalViewModel = hiltViewModel()
) {
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val tags by viewModel.tags.collectAsStateWithLifecycle()
    var showMoodMenu by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onRecord,
                icon = { Icon(Icons.Filled.Mic, contentDescription = null) },
                text = { Text("Speak") }
            )
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(16.dp))
            Text("Journal", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = filter.query,
                onValueChange = viewModel::setQuery,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Search your entries") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (filter.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setQuery("") }) {
                            Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {})
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = filter.favoritesOnly,
                    onClick = viewModel::toggleFavoritesOnly,
                    label = { Text("Favourites") },
                    leadingIcon = { Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.height(16.dp)) }
                )
                MoodFilterChip(filter.mood, onClick = { showMoodMenu = true })
                if (filter.isActive) {
                    FilterChip(selected = false, onClick = viewModel::clearFilters, label = { Text("Clear") })
                }
            }
            if (showMoodMenu) {
                MoodMenu(
                    selected = filter.mood,
                    onPick = { mood ->
                        viewModel.setMood(mood)
                        showMoodMenu = false
                    },
                    onDismiss = { showMoodMenu = false }
                )
            }
            if (tags.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                TagFilterRow(tags = tags, selected = filter.tag, onPick = viewModel::setTag)
            }
            Spacer(Modifier.height(12.dp))

            if (entries.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (filter.isActive) "No entries match this search."
                        else "Your journal is empty. Speak your first entry.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val groups = EntryGroups.groupByDate(entries)
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp)
                ) {
                    groups.forEach { (date, dayEntries) ->
                        item(key = "header-$date") {
                            Text(
                                text = date.formatLongDate(),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                        items(dayEntries, key = { it.id }) { entry ->
                            EntryCard(
                                entry = entry,
                                onClick = { onOpenEntry(entry.id) },
                                onFavoriteClick = { viewModel.toggleFavorite(entry) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MoodFilterChip(mood: Mood?, onClick: () -> Unit) {
    FilterChip(
        selected = mood != null,
        onClick = onClick,
        label = { Text(mood?.let { "${it.emoji} ${it.label}" } ?: "Mood") }
    )
}

@Composable
private fun MoodMenu(selected: Mood?, onPick: (Mood?) -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Close") }
        },
        text = {
            Column {
                Text("Filter by mood", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Mood.entries.forEach { mood ->
                    androidx.compose.material3.TextButton(
                        onClick = { onPick(if (selected == mood) null else mood) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("${mood.emoji}  ${mood.label}")
                            if (selected == mood) {
                                Spacer(Modifier.weight(1f))
                                Text("✓", color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    )
}

@Composable
private fun TagFilterRow(tags: List<String>, selected: String?, onPick: (String?) -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(tags) { tag ->
            FilterChip(
                selected = selected == tag,
                onClick = { onPick(if (selected == tag) null else tag) },
                label = { Text("#$tag") }
            )
        }
    }
}

@Composable
private fun EntryHint(entry: DiaryEntry) {
    Text(entry.entryDate.formatShortDate(), style = MaterialTheme.typography.labelMedium)
}
