package com.dayvoice.domain.model

/**
 * Language used for speech recognition.
 * HINGLISH uses the English recogniser with an Indian English tag: mixed
 * Hindi/English speech is handled by the provider when it supports it.
 */
enum class SpeechLanguage(
    val label: String,
    val localeTag: String,
    val prompt: String
) {
    ENGLISH("English", "en-IN", "Speak in English"),
    HINDI("Hindi", "hi-IN", "Speak in Hindi"),
    HINGLISH("Hinglish (mixed)", "en-IN", "Speak naturally in Hindi and English");

    companion object {
        fun fromName(name: String?): SpeechLanguage = entries.firstOrNull { it.name == name } ?: ENGLISH
    }
}
