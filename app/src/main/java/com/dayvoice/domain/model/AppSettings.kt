package com.dayvoice.domain.model

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

/**
 * All user options. The default set keeps the app fully local:
 * no AI, no audio retention, no reminders, no app lock.
 */
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,

    // Voice
    val speechLanguage: SpeechLanguage = SpeechLanguage.ENGLISH,
    val preferOnDeviceSpeech: Boolean = true,
    val cloudSpeechAcknowledged: Boolean = false,
    val keepAudio: Boolean = false,

    // AI writing
    val aiEnabled: Boolean = false,
    val aiEndpoint: String = "https://api.openai.com/v1/chat/completions",
    val aiModel: String = "gpt-4o-mini",
    val aiApiKey: String = "",
    val aiConsent: Boolean = false,
    val writingMode: WritingMode = WritingMode.NATURAL,

    // Privacy
    val appLockEnabled: Boolean = false,
    val autoLockMinutes: Int = 5,

    // Reminders
    val remindersEnabled: Boolean = false,
    val reminderHour: Int = 21,
    val reminderMinute: Int = 0
) {
    /** AI can be used only when it is switched on, has a key and consent is given. */
    val aiReady: Boolean
        get() = aiEnabled && aiApiKey.isNotBlank() && aiEndpoint.isNotBlank() && aiModel.isNotBlank()

    val aiEndpointIsHttps: Boolean
        get() = aiEndpoint.trim().startsWith("https://", ignoreCase = true)
}
