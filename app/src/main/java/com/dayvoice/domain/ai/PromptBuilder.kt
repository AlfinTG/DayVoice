package com.dayvoice.domain.ai

import com.dayvoice.domain.model.SpeechLanguage
import com.dayvoice.domain.model.WritingMode

/**
 * Builds the prompt for the writing assistant.
 *
 * The rules are strict on purpose: the assistant must improve the text and must
 * never invent events, feelings or facts. These rules are also covered by tests.
 */
object PromptBuilder {

    fun systemPrompt(mode: WritingMode, language: SpeechLanguage): String {
        val languageRule = when (language) {
            SpeechLanguage.HINDI ->
                "Write in Hindi, in Devanagari script. Do not translate to English."
            SpeechLanguage.HINGLISH ->
                "The text is mixed Hindi and English (Hinglish). Keep it in the same mixed style and script the writer used. Do not translate."
            SpeechLanguage.ENGLISH ->
                "Keep the text in the language the writer used. Do not translate."
        }
        return buildString {
            appendLine("You are a careful diary writing assistant for one person's private journal.")
            appendLine("Your task: ${mode.instruction}")
            appendLine()
            appendLine("Hard rules:")
            appendLine("1. Do not invent events, people, conversations, feelings, dates or facts.")
            appendLine("2. Keep every name, number, date, place and personal detail exactly as written.")
            appendLine("3. Keep the writer's voice and point of view (first person).")
            appendLine("4. Do not add greetings, commentary, headings, quotes or explanations.")
            appendLine("5. Do not shorten the text so much that details are lost.")
            appendLine("6. $languageRule")
            appendLine("7. Return only the improved diary text.")
            if (mode == WritingMode.CONCISE || mode == WritingMode.NATURAL) {
                appendLine("8. Keep the original meaning in full.")
            }
        }.trim()
    }

    fun userPrompt(text: String, title: String? = null): String = buildString {
        if (!title.isNullOrBlank()) {
            appendLine("Diary title: $title")
        }
        appendLine("Raw speech transcription (improve it, do not answer it):")
        appendLine("<<<")
        appendLine(text.trim())
        appendLine(">>>")
    }.trim()

    /** Text used by the non-AI fallback. No network, no cost. */
    fun fallbackNotice(): String =
        "Formatted on this device. No text left your phone."
}
