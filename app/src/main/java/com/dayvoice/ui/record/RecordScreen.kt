package com.dayvoice.ui.record

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dayvoice.domain.model.Mood
import com.dayvoice.domain.model.SpeechLanguage
import com.dayvoice.domain.model.WritingMode
import com.dayvoice.ui.components.MoodPicker
import com.dayvoice.ui.components.RecordingOrb
import com.dayvoice.ui.components.SectionLabel
import com.dayvoice.util.formatDuration
import com.dayvoice.util.formatLongDate
import kotlinx.coroutines.flow.collectLatest
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordScreen(
    onClose: () -> Unit,
    onSaved: () -> Unit,
    onEditDraft: () -> Unit,
    viewModel: RecordViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) viewModel.startListening()
        else viewModel.dismissError()
    }
    var showModeMenu by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is RecordEvent.Saved -> onSaved()
                RecordEvent.OpenEditor -> onEditDraft()
            }
        }
    }

    fun beginListening() {
        if (hasPermission) viewModel.startListening()
        else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    val speaking = state.phase == RecordPhase.IDLE || state.phase == RecordPhase.LISTENING

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = LocalDate.now().formatLongDate(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = {
                    if (state.phase == RecordPhase.LISTENING) viewModel.cancelListening() else onClose()
                }) {
                    Icon(Icons.Filled.Close, contentDescription = "Close")
                }
            }

            if (speaking) {
                SpeakStage(
                    state = state,
                    onBegin = { beginListening() },
                    onStop = viewModel::stopListening,
                    onCancel = viewModel::cancelListening,
                    onLanguage = viewModel::setLanguage,
                    onToggleOnDevice = viewModel::toggleOnDevice
                )
            } else {
                ReviewStage(
                    viewModel = viewModel,
                    state = state,
                    showModeMenu = showModeMenu,
                    onToggleModeMenu = { showModeMenu = !showModeMenu }
                )
            }

            state.error?.let { message ->
                Spacer(Modifier.height(16.dp))
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.1f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(message, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(6.dp))
                        Row {
                            TextButton(onClick = viewModel::retry) { Text("Try again") }
                            if (state.errorKind != null) {
                                TextButton(onClick = {
                                    viewModel.dismissError()
                                    onClose()
                                }) { Text("Close") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.showAiConsent) {
        AiConsentDialog(
            onAllow = viewModel::allowAiConsent,
            onDecline = viewModel::declineAiConsent
        )
    }
}

@Composable
private fun SpeakStage(
    state: RecordUiState,
    onBegin: () -> Unit,
    onStop: () -> Unit,
    onCancel: () -> Unit,
    onLanguage: (SpeechLanguage) -> Unit,
    onToggleOnDevice: () -> Unit
) {
    val listening = state.phase == RecordPhase.LISTENING
    val liveText = state.partial.trim()

    Spacer(Modifier.height(10.dp))
    Text(
        text = when {
            state.isStopping -> "Finishing your words…"
            listening -> "Listening"
            else -> "Speak your day"
        },
        style = MaterialTheme.typography.headlineMedium
    )
    Spacer(Modifier.height(4.dp))
    Text(
        text = when {
            state.isStopping -> "One moment."
            listening -> "Speak as long as you like. Tap Stop when you are done."
            else -> "Tap the button below, then speak. No typing needed."
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Spacer(Modifier.height(18.dp))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        RecordingOrb(listening = listening && !state.isStopping, level = state.level)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (listening) state.elapsedSeconds.formatDuration() else "0:00",
                style = MaterialTheme.typography.displaySmall,
                color = if (listening) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimary
            )
            Spacer(Modifier.height(6.dp))
            Icon(
                imageVector = if (listening) Icons.Filled.Stop else Icons.Filled.Mic,
                contentDescription = null,
                modifier = Modifier.size(26.dp),
                tint = MaterialTheme.colorScheme.onPrimary
            )
        }
    }

    Spacer(Modifier.height(18.dp))
    AnimatedVisibility(
        visible = listening && liveText.isNotBlank(),
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut()
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = liveText,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .padding(16.dp)
                    .heightIn(max = 180.dp)
            )
        }
    }

    Spacer(Modifier.height(22.dp))
    if (listening) {
        Button(
            onClick = onStop,
            enabled = !state.isStopping,
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp),
            shape = MaterialTheme.shapes.large
        ) {
            if (state.isStopping) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(Modifier.size(10.dp))
                Text("Finishing…")
            } else {
                Icon(Icons.Filled.Stop, contentDescription = null)
                Spacer(Modifier.size(10.dp))
                Text("Stop and keep it", style = MaterialTheme.typography.titleMedium)
            }
        }
        Spacer(Modifier.height(6.dp))
        TextButton(
            onClick = onCancel,
            enabled = !state.isStopping,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Cancel this recording") }
    } else {
        Button(
            onClick = onBegin,
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp),
            shape = MaterialTheme.shapes.large
        ) {
            Icon(Icons.Filled.Mic, contentDescription = null)
            Spacer(Modifier.size(10.dp))
            Text("Start speaking", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            SpeechLanguage.entries.forEach { language ->
                FilterChip(
                    selected = state.language == language,
                    onClick = { onLanguage(language) },
                    label = { Text(language.label) },
                    modifier = Modifier.padding(horizontal = 3.dp)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            AssistChip(
                onClick = onToggleOnDevice,
                label = { Text(if (state.onDevice) "On-device first" else "Phone speech service") }
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Your phone turns speech into text. Dayvoice does not send your voice anywhere. " +
                "If the phone has no offline recogniser, its speech service may need a network connection.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
    Spacer(Modifier.height(24.dp))
}

@Composable
private fun ReviewStage(
    viewModel: RecordViewModel,
    state: RecordUiState,
    showModeMenu: Boolean,
    onToggleModeMenu: () -> Unit
) {
    Spacer(Modifier.height(6.dp))
    Text("Your entry", style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(4.dp))
    Text(
        "Check the words, then save. Your original is always kept.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Spacer(Modifier.height(16.dp))
    SectionLabel("Title")
    OutlinedTextField(
        value = state.title,
        onValueChange = viewModel::updateTitle,
        singleLine = true,
        placeholder = { Text("A title for today") },
        modifier = Modifier.fillMaxWidth()
    )

    Spacer(Modifier.height(14.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        SectionLabel("Writing mode", Modifier.weight(1f))
        TextButton(onClick = onToggleModeMenu) { Text(state.mode.label) }
    }
    if (showModeMenu) {
        ModePicker(
            selected = state.mode,
            onPick = { mode ->
                viewModel.setMode(mode)
                onToggleModeMenu()
                viewModel.regenerate()
            }
        )
    }

    Spacer(Modifier.height(10.dp))
    ComparisonCard(viewModel = viewModel, state = state)

    Spacer(Modifier.height(10.dp))
    state.aiMessage?.let { message ->
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = if (state.aiUsed) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    state.audioNote?.let { note ->
        Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    Spacer(Modifier.height(18.dp))
    SectionLabel("Mood (optional)")
    Spacer(Modifier.height(8.dp))
    MoodPicker(selected = state.mood, onSelect = viewModel::setMood)

    Spacer(Modifier.height(22.dp))
    Button(
        onClick = viewModel::save,
        enabled = state.phase != RecordPhase.SAVING && state.phase != RecordPhase.SAVED,
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
        shape = MaterialTheme.shapes.large
    ) {
        if (state.phase == RecordPhase.SAVING) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary
            )
        } else {
            Text("Save entry", style = MaterialTheme.typography.titleMedium)
        }
    }
    Spacer(Modifier.height(4.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onClick = viewModel::editInEditor) { Text("Edit text") }
        TextButton(onClick = viewModel::regenerate, enabled = !state.isImproving) { Text("Regenerate") }
        TextButton(onClick = { viewModel.cancelReview() }) { Text("Start over") }
    }
    Spacer(Modifier.height(30.dp))
}

@Composable
private fun AiConsentDialog(onAllow: () -> Unit, onDecline: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDecline,
        title = { Text("Send this text to the AI service?") },
        text = {
            Text(
                "Dayvoice will send only this entry's transcription to the AI endpoint saved in Settings. " +
                    "No audio, account or other entries are sent. The service may keep the text according to its own policy. " +
                    "You can change this in Settings at any time."
            )
        },
        confirmButton = { TextButton(onClick = onAllow) { Text("Send and improve") } },
        dismissButton = { TextButton(onClick = onDecline) { Text("Keep on device") } }
    )
}

@Composable
private fun ComparisonCard(viewModel: RecordViewModel, state: RecordUiState) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            if (state.hasComparison) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !state.selectedOriginal,
                        onClick = viewModel::showImproved,
                        label = { Text(if (state.aiUsed) "Improved" else "Formatted") }
                    )
                    FilterChip(
                        selected = state.selectedOriginal,
                        onClick = viewModel::showOriginal,
                        label = { Text("Original") }
                    )
                    if (state.isImproving) {
                        Box(Modifier.height(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            if (state.selectedOriginal) {
                Text(
                    text = state.original,
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "This is exactly what you said. It is always kept with the entry.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                OutlinedTextField(
                    value = state.improved ?: state.original,
                    onValueChange = viewModel::updateContent,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodyLarge,
                    minLines = 6
                )
                if (state.hasComparison) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "You can edit this text before saving.",
                        style = MaterialTheme.typography.bodySmall,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ModePicker(selected: WritingMode, onPick: (WritingMode) -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp)) {
            WritingMode.entries.forEach { mode ->
                TextButton(
                    onClick = { onPick(mode) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.textButtonColors()
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                            Text(mode.label, style = MaterialTheme.typography.titleMedium)
                            Text(
                                mode.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (selected == mode) {
                            Text("✓", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}
