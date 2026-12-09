package com.dayvoice.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dayvoice.domain.model.WritingMode
import com.dayvoice.ui.components.ConfirmDialog
import com.dayvoice.ui.components.MoodPicker
import com.dayvoice.ui.components.SectionLabel
import com.dayvoice.util.formatLongDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    onClose: () -> Unit,
    viewModel: EditorViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showModePicker by remember { mutableStateOf(false) }

    LaunchedEffect(state.saved, state.deleted) {
        if (state.saved || state.deleted) onClose()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (state.entryId > 0L) "Edit entry" else "New entry",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::toggleFavorite) {
                        Icon(
                            imageVector = if (state.favorite) Icons.Filled.Star else Icons.Outlined.Star,
                            contentDescription = "Favourite",
                            tint = if (state.favorite) MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (state.entryId > 0L) {
                        IconButton(onClick = viewModel::requestDelete) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete entry")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.background, tonalElevation = 0.dp) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = viewModel::save,
                        enabled = state.canSave,
                        modifier = Modifier.weight(1f)
                    ) { Text("Save entry") }
                    TextButton(onClick = viewModel::discardDraft) { Text("Discard draft") }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        if (state.loading) {
            Column(
                Modifier
                    .padding(padding)
                    .fillMaxSize(),
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator(Modifier.padding(24.dp))
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = state.entryDate.formatLongDate(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            TextField(
                value = state.title,
                onValueChange = viewModel::updateTitle,
                placeholder = { Text("Title", style = MaterialTheme.typography.headlineSmall) },
                textStyle = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.fillMaxWidth(),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                )
            )

            TextField(
                value = state.content,
                onValueChange = viewModel::updateContent,
                placeholder = { Text("Write or speak your day…") },
                textStyle = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                )
            )

            if (state.original != null) {
                ComparisonSection(
                    state = state,
                    onShowOriginal = { viewModel.showOriginalTab(true) },
                    onShowDiary = { viewModel.showOriginalTab(false) },
                    onUseOriginal = viewModel::useOriginalText,
                    onUseImproved = viewModel::useImprovedText
                )
            }

            Spacer(Modifier.height(14.dp))
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Writing mode", style = MaterialTheme.typography.labelMedium)
                            Text(
                                text = state.mode.label,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        TextButton(onClick = { showModePicker = !showModePicker }) { Text("Change") }
                    }
                    if (showModePicker) {
                        WritingMode.entries.forEach { mode ->
                            TextButton(
                                onClick = {
                                    viewModel.setMode(mode)
                                    showModePicker = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(Modifier.fillMaxWidth()) {
                                    Text(mode.label, modifier = Modifier.weight(1f))
                                    if (state.mode == mode) Text("✓", color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Button(
                            onClick = viewModel::requestImprovement,
                            enabled = !state.isImproving
                        ) {
                            if (state.isImproving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.height(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.height(18.dp))
                                Text("  Improve text")
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (state.aiReady)
                            "Uses the AI service from Settings. Your original text is always kept."
                        else
                            "AI is off. Improve formats the text on this device (punctuation and spacing only).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            SectionLabel("Mood (optional)")
            Spacer(Modifier.height(8.dp))
            MoodPicker(selected = state.mood, onSelect = viewModel::setMood)

            Spacer(Modifier.height(18.dp))
            OutlinedTextField(
                value = state.tagsText,
                onValueChange = viewModel::updateTags,
                label = { Text("Tags (optional)") },
                placeholder = { Text("work, family, health") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(14.dp))
            TextButton(onClick = viewModel::toggleReflection) {
                Text(if (state.showReflection) "Hide reflection prompts" else "Add a reflection (optional)")
            }
            if (state.showReflection) {
                ReflectionFieldEditor("Highlights of today", state.highlights) {
                    viewModel.updateReflection(ReflectionField.HIGHLIGHTS, it)
                }
                ReflectionFieldEditor("Something I learned", state.learned) {
                    viewModel.updateReflection(ReflectionField.LEARNED, it)
                }
                ReflectionFieldEditor("Grateful for", state.grateful) {
                    viewModel.updateReflection(ReflectionField.GRATEFUL, it)
                }
                ReflectionFieldEditor("Goals for tomorrow", state.goalsTomorrow) {
                    viewModel.updateReflection(ReflectionField.GOALS, it)
                }
                ReflectionFieldEditor("Other thoughts", state.thoughts) {
                    viewModel.updateReflection(ReflectionField.THOUGHTS, it)
                }
            }

            state.message?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            state.error?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            if (state.draftSavedAt > 0L) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Draft saved on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(40.dp))
        }
    }

    if (state.showDeleteConfirm) {
        ConfirmDialog(
            title = "Delete this entry?",
            text = "This entry will be removed from this device. This cannot be undone.",
            onConfirm = viewModel::delete,
            onDismiss = viewModel::dismissDelete
        )
    }

    if (state.showConsentDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissConsent,
            title = { Text("Send this text to the AI service?") },
            text = {
                Text(
                    "Only the text of this entry is sent to the AI endpoint in Settings. " +
                        "No audio and no other entries are sent. You can turn this off in Settings."
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::allowConsentAndImprove) { Text("Send and improve") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissConsent) { Text("Keep on device") }
            }
        )
    }
}

@Composable
private fun ComparisonSection(
    state: EditorUiState,
    onShowOriginal: () -> Unit,
    onShowDiary: () -> Unit,
    onUseOriginal: () -> Unit,
    onUseImproved: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !state.showOriginalTab, onClick = onShowDiary, label = { Text("Diary text") })
                FilterChip(selected = state.showOriginalTab, onClick = onShowOriginal, label = { Text("Original speech") })
            }
            Spacer(Modifier.height(10.dp))
            if (state.showOriginalTab) {
                Text(state.original.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onUseOriginal) { Text("Use this as the diary text") }
            } else {
                Text(
                    text = "Your original transcription is kept with this entry and is never overwritten.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!state.improved.isNullOrBlank() && state.improved != state.content) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onUseImproved) { Text("Use the improved version") }
                }
            }
        }
    }
}

@Composable
private fun ReflectionFieldEditor(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        minLines = 2
    )
}
