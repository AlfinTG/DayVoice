package com.dayvoice.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dayvoice.domain.model.SpeechLanguage
import com.dayvoice.domain.model.ThemeMode
import com.dayvoice.domain.model.WritingMode
import com.dayvoice.ui.components.SectionLabel

private enum class Choice {
    THEME, LANGUAGE, MODE, TIME, AUTO_LOCK
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var choice by remember { mutableStateOf<Choice?>(null) }
    var showKey by remember { mutableStateOf(false) }
    var apiKeyDraft by remember(settings.aiApiKey) { mutableStateOf(settings.aiApiKey) }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    val txtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri -> uri?.let(viewModel::exportAllTxt) }
    val jsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(viewModel::exportAllJson) }
    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri -> uri?.let(viewModel::exportAllPdf) }
    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri -> uri?.let(viewModel::backup) }
    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::restore) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 8.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                item {
                    SettingsSection("Appearance") {
                        RowSetting(
                            title = "Theme",
                            subtitle = "Light, dark or follow the system",
                            value = settings.themeMode.label,
                            onClick = { choice = Choice.THEME }
                        )
                    }
                }

                item {
                    SettingsSection("Voice") {
                        RowSetting(
                            title = "Speech language",
                            subtitle = "Used when you speak",
                            value = settings.speechLanguage.label,
                            onClick = { choice = Choice.LANGUAGE }
                        )
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        SwitchSetting(
                            title = "Prefer on-device recognition",
                            subtitle = "Uses the offline recogniser when your phone has one. Falls back to the device speech service when it does not.",
                            checked = settings.preferOnDeviceSpeech,
                            onCheckedChange = viewModel::setOnDeviceSpeech
                        )
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        SwitchSetting(
                            title = "Keep the voice recording",
                            subtitle = "Also saves the audio with the entry. Some phones cannot record and listen at the same time.",
                            checked = settings.keepAudio,
                            onCheckedChange = viewModel::setKeepAudio
                        )
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        SwitchSetting(
                            title = "I understand how speech recognition works",
                            subtitle = "Dayvoice does not send your audio anywhere. Your phone's speech service may use the network if no offline model exists.",
                            checked = settings.cloudSpeechAcknowledged,
                            onCheckedChange = viewModel::acknowledgeCloudSpeech
                        )
                    }
                }

                item {
                    SettingsSection("AI writing assistant") {
                        SwitchSetting(
                            title = "Use an AI writing service",
                            subtitle = "Off by default. Nothing is sent unless you allow it for an entry.",
                            checked = settings.aiEnabled,
                            onCheckedChange = viewModel::setAiEnabled
                        )
                        if (settings.aiEnabled) {
                            HorizontalDivider(Modifier.padding(vertical = 6.dp))
                            OutlinedTextField(
                                value = settings.aiEndpoint,
                                onValueChange = viewModel::setAiEndpoint,
                                label = { Text("API endpoint (https)") },
                                placeholder = { Text("https://api.example.com/v1/chat/completions") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = settings.aiModel,
                                onValueChange = viewModel::setAiModel,
                                label = { Text("Model name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = apiKeyDraft,
                                onValueChange = { apiKeyDraft = it },
                                label = { Text("API key") },
                                singleLine = true,
                                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showKey = !showKey }) {
                                        Icon(
                                            imageVector = if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                            contentDescription = if (showKey) "Hide key" else "Show key"
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                "The key is encrypted with the Android Keystore and stays on this phone.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    viewModel.setAiApiKey(apiKeyDraft)
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                }) { Text("Save key") }
                                TextButton(onClick = { viewModel.testAi() }) { Text("Test connection") }
                            }
                            HorizontalDivider(Modifier.padding(vertical = 8.dp))
                            SwitchSetting(
                                title = "Allow sending entry text to the AI service",
                                subtitle = "When off, Dayvoice asks before the first send and keeps the text on the phone.",
                                checked = settings.aiConsent,
                                onCheckedChange = viewModel::setAiConsent
                            )
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            RowSetting(
                                title = "Default writing mode",
                                subtitle = settings.writingMode.description,
                                value = settings.writingMode.label,
                                onClick = { choice = Choice.MODE }
                            )
                            if (!settings.aiEndpointIsHttps) {
                                Text(
                                    "The endpoint must start with https://. Dayvoice refuses to send text over an unencrypted connection.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                item {
                    SettingsSection("Privacy and security") {
                        SwitchSetting(
                            title = "App lock",
                            subtitle = "Ask for your fingerprint, face or device PIN before Dayvoice opens.",
                            checked = settings.appLockEnabled,
                            onCheckedChange = viewModel::setAppLock
                        )
                        if (settings.appLockEnabled) {
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            RowSetting(
                                title = "Lock again after",
                                subtitle = "Time away before the app locks itself",
                                value = "${settings.autoLockMinutes} min",
                                onClick = { choice = Choice.AUTO_LOCK }
                            )
                        }
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        Column(Modifier.padding(vertical = 6.dp)) {
                            Text("What stays on this phone", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Your entries are stored in an encrypted database on this device. " +
                                    "The database key is held by the Android Keystore. There is no account, no advertising and no tracking. " +
                                    "Text leaves the phone only when you use the AI service and give consent. " +
                                    "System cloud backup is disabled for Dayvoice.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                item {
                    SettingsSection("Daily reminder") {
                        SwitchSetting(
                            title = "Gentle daily reminder",
                            subtitle = "One quiet notification a day. A missed day is only a missed day.",
                            checked = settings.remindersEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && Build.VERSION.SDK_INT >= 33) {
                                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                viewModel.setRemindersEnabled(enabled)
                            }
                        )
                        if (settings.remindersEnabled) {
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            RowSetting(
                                title = "Reminder time",
                                subtitle = "A notification at this time each day",
                                value = "%02d:%02d".format(settings.reminderHour, settings.reminderMinute),
                                onClick = { choice = Choice.TIME }
                            )
                        }
                    }
                }

                item {
                    SettingsSection("Export and backup") {
                        Text(
                            "Files you create are not encrypted. Store them somewhere you trust.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        ActionRow("Export all entries as text") {
                            txtLauncher.launch("dayvoice-entries.txt")
                        }
                        ActionRow("Export all entries as PDF") {
                            pdfLauncher.launch("dayvoice-entries.pdf")
                        }
                        ActionRow("Export all entries as JSON") {
                            jsonLauncher.launch("dayvoice-entries.json")
                        }
                        ActionRow("Create a full backup (zip)") {
                            backupLauncher.launch("dayvoice-backup.zip")
                        }
                        ActionRow("Restore from a backup") {
                            restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                        }
                    }
                }

                item {
                    SettingsSection("About") {
                        Text("Dayvoice 1.0.0", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "A private, voice-first diary. No ads, no account, no tracking. " +
                                "Your words belong to you.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    when (choice) {
        Choice.THEME -> ChoiceDialog(
            title = "Theme",
            options = ThemeMode.entries.map { it.name to it.label },
            selected = settings.themeMode.name,
            onPick = {
                viewModel.setTheme(ThemeMode.valueOf(it))
                choice = null
            },
            onDismiss = { choice = null }
        )
        Choice.LANGUAGE -> ChoiceDialog(
            title = "Speech language",
            options = SpeechLanguage.entries.map { it.name to it.label },
            selected = settings.speechLanguage.name,
            onPick = {
                viewModel.setLanguage(SpeechLanguage.valueOf(it))
                choice = null
            },
            onDismiss = { choice = null }
        )
        Choice.MODE -> ChoiceDialog(
            title = "Default writing mode",
            options = WritingMode.entries.map { it.name to it.label },
            selected = settings.writingMode.name,
            onPick = {
                viewModel.setWritingMode(WritingMode.valueOf(it))
                choice = null
            },
            onDismiss = { choice = null }
        )
        Choice.AUTO_LOCK -> ChoiceDialog(
            title = "Lock again after",
            options = listOf("1" to "1 minute", "5" to "5 minutes", "15" to "15 minutes", "30" to "30 minutes", "60" to "1 hour"),
            selected = settings.autoLockMinutes.toString(),
            onPick = {
                viewModel.setAutoLockMinutes(it.toIntOrNull() ?: 5)
                choice = null
            },
            onDismiss = { choice = null }
        )
        Choice.TIME -> TimeDialog(
            hour = settings.reminderHour,
            minute = settings.reminderMinute,
            onPick = { hour, minute ->
                viewModel.setReminderTime(hour, minute)
                choice = null
            },
            onDismiss = { choice = null }
        )
        null -> Unit
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Column {
        SectionLabel(title)
        Spacer(Modifier.height(6.dp))
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) { content() }
        }
    }
}

@Composable
private fun SwitchSetting(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun RowSetting(title: String, subtitle: String, value: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = androidx.compose.ui.graphics.Color.Transparent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun ActionRow(title: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(title, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun ChoiceDialog(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                options.forEach { (key, label) ->
                    TextButton(onClick = { onPick(key) }, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(label, modifier = Modifier.weight(1f))
                            if (key == selected) Text("✓", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun TimeDialog(
    hour: Int,
    minute: Int,
    onPick: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val times = remember {
        buildList {
            for (h in 0..23) {
                for (m in listOf(0, 30)) add(h to m)
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reminder time") },
        text = {
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(times) { (h, m) ->
                    val label = "%02d:%02d".format(h, m)
                    TextButton(onClick = { onPick(h, m) }, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth()) {
                            Text(label, modifier = Modifier.weight(1f))
                            if (h == hour && m == minute) Text("✓", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
