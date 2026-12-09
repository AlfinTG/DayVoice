package com.dayvoice.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dayvoice.data.security.KeystoreCrypto
import com.dayvoice.domain.model.AppSettings
import com.dayvoice.domain.model.SpeechLanguage
import com.dayvoice.domain.model.ThemeMode
import com.dayvoice.domain.model.WritingMode
import com.dayvoice.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "dayvoice_settings")

@Singleton
class DataStoreSettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val crypto: KeystoreCrypto
) : SettingsRepository {

    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val SPEECH_LANGUAGE = stringPreferencesKey("speech_language")
        val PREFER_ON_DEVICE = booleanPreferencesKey("prefer_on_device")
        val CLOUD_SPEECH_ACK = booleanPreferencesKey("cloud_speech_ack")
        val KEEP_AUDIO = booleanPreferencesKey("keep_audio")
        val AI_ENABLED = booleanPreferencesKey("ai_enabled")
        val AI_ENDPOINT = stringPreferencesKey("ai_endpoint")
        val AI_MODEL = stringPreferencesKey("ai_model")
        val AI_KEY_ENCRYPTED = stringPreferencesKey("ai_key_encrypted")
        val AI_CONSENT = booleanPreferencesKey("ai_consent")
        val WRITING_MODE = stringPreferencesKey("writing_mode")
        val APP_LOCK = booleanPreferencesKey("app_lock")
        val AUTO_LOCK_MINUTES = intPreferencesKey("auto_lock_minutes")
        val REMINDERS = booleanPreferencesKey("reminders")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
    }

    override val settings: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val defaults = AppSettings()
        AppSettings(
            themeMode = ThemeMode.entries.firstOrNull { it.name == prefs[Keys.THEME] } ?: defaults.themeMode,
            speechLanguage = SpeechLanguage.fromName(prefs[Keys.SPEECH_LANGUAGE]),
            preferOnDeviceSpeech = prefs[Keys.PREFER_ON_DEVICE] ?: defaults.preferOnDeviceSpeech,
            cloudSpeechAcknowledged = prefs[Keys.CLOUD_SPEECH_ACK] ?: defaults.cloudSpeechAcknowledged,
            keepAudio = prefs[Keys.KEEP_AUDIO] ?: defaults.keepAudio,
            aiEnabled = prefs[Keys.AI_ENABLED] ?: defaults.aiEnabled,
            aiEndpoint = prefs[Keys.AI_ENDPOINT] ?: defaults.aiEndpoint,
            aiModel = prefs[Keys.AI_MODEL] ?: defaults.aiModel,
            aiApiKey = prefs[Keys.AI_KEY_ENCRYPTED]?.let { crypto.decrypt(it) }.orEmpty(),
            aiConsent = prefs[Keys.AI_CONSENT] ?: defaults.aiConsent,
            writingMode = WritingMode.fromName(prefs[Keys.WRITING_MODE]),
            appLockEnabled = prefs[Keys.APP_LOCK] ?: defaults.appLockEnabled,
            autoLockMinutes = prefs[Keys.AUTO_LOCK_MINUTES] ?: defaults.autoLockMinutes,
            remindersEnabled = prefs[Keys.REMINDERS] ?: defaults.remindersEnabled,
            reminderHour = prefs[Keys.REMINDER_HOUR] ?: defaults.reminderHour,
            reminderMinute = prefs[Keys.REMINDER_MINUTE] ?: defaults.reminderMinute
        )
    }

    override suspend fun current(): AppSettings = settings.first()

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.settingsDataStore.edit { prefs ->
            val old = settingsSnapshot(prefs)
            val new = transform(old)
            prefs[Keys.THEME] = new.themeMode.name
            prefs[Keys.SPEECH_LANGUAGE] = new.speechLanguage.name
            prefs[Keys.PREFER_ON_DEVICE] = new.preferOnDeviceSpeech
            prefs[Keys.CLOUD_SPEECH_ACK] = new.cloudSpeechAcknowledged
            prefs[Keys.KEEP_AUDIO] = new.keepAudio
            prefs[Keys.AI_ENABLED] = new.aiEnabled
            prefs[Keys.AI_ENDPOINT] = new.aiEndpoint.trim()
            prefs[Keys.AI_MODEL] = new.aiModel.trim()
            prefs[Keys.AI_CONSENT] = new.aiConsent
            prefs[Keys.WRITING_MODE] = new.writingMode.name
            prefs[Keys.APP_LOCK] = new.appLockEnabled
            prefs[Keys.AUTO_LOCK_MINUTES] = new.autoLockMinutes
            prefs[Keys.REMINDERS] = new.remindersEnabled
            prefs[Keys.REMINDER_HOUR] = new.reminderHour
            prefs[Keys.REMINDER_MINUTE] = new.reminderMinute
            if (new.aiApiKey != old.aiApiKey) {
                if (new.aiApiKey.isBlank()) {
                    prefs.remove(Keys.AI_KEY_ENCRYPTED)
                } else {
                    prefs[Keys.AI_KEY_ENCRYPTED] = crypto.encrypt(new.aiApiKey.trim())
                }
            }
        }
    }

    private fun settingsSnapshot(prefs: Preferences): AppSettings = AppSettings(
        themeMode = ThemeMode.entries.firstOrNull { it.name == prefs[Keys.THEME] } ?: ThemeMode.SYSTEM,
        speechLanguage = SpeechLanguage.fromName(prefs[Keys.SPEECH_LANGUAGE]),
        preferOnDeviceSpeech = prefs[Keys.PREFER_ON_DEVICE] ?: true,
        cloudSpeechAcknowledged = prefs[Keys.CLOUD_SPEECH_ACK] ?: false,
        keepAudio = prefs[Keys.KEEP_AUDIO] ?: false,
        aiEnabled = prefs[Keys.AI_ENABLED] ?: false,
        aiEndpoint = prefs[Keys.AI_ENDPOINT] ?: AppSettings().aiEndpoint,
        aiModel = prefs[Keys.AI_MODEL] ?: AppSettings().aiModel,
        aiApiKey = prefs[Keys.AI_KEY_ENCRYPTED]?.let { crypto.decrypt(it) }.orEmpty(),
        aiConsent = prefs[Keys.AI_CONSENT] ?: false,
        writingMode = WritingMode.fromName(prefs[Keys.WRITING_MODE]),
        appLockEnabled = prefs[Keys.APP_LOCK] ?: false,
        autoLockMinutes = prefs[Keys.AUTO_LOCK_MINUTES] ?: 5,
        remindersEnabled = prefs[Keys.REMINDERS] ?: false,
        reminderHour = prefs[Keys.REMINDER_HOUR] ?: 21,
        reminderMinute = prefs[Keys.REMINDER_MINUTE] ?: 0
    )
}
