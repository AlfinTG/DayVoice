package com.dayvoice

import com.dayvoice.domain.ai.PromptBuilder
import com.dayvoice.domain.model.SpeechLanguage
import com.dayvoice.domain.model.WritingMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WritingPromptTest {

    @Test
    fun `all ai modes forbid invention`() {
        val modes = WritingMode.entries.filter { it.usesAi }
        assertTrue(modes.isNotEmpty())
        modes.forEach { mode ->
            val prompt = PromptBuilder.systemPrompt(mode, SpeechLanguage.ENGLISH)
            assertTrue(prompt.contains("Do not invent", ignoreCase = true))
            assertTrue(prompt.contains("name", ignoreCase = true))
        }
    }

    @Test
    fun `hindi keeps devanagari instruction`() {
        val prompt = PromptBuilder.systemPrompt(WritingMode.NATURAL, SpeechLanguage.HINDI)
        assertTrue(prompt.contains("Devanagari"))
    }

    @Test
    fun `hinglish must not be translated`() {
        val prompt = PromptBuilder.systemPrompt(WritingMode.POLISHED, SpeechLanguage.HINGLISH)
        assertTrue(prompt.contains("Hinglish"))
        assertTrue(prompt.contains("Do not translate"))
    }

    @Test
    fun `original mode does not use ai`() {
        assertFalse(WritingMode.ORIGINAL.usesAi)
    }

    @Test
    fun `user prompt contains the transcription exactly`() {
        val text = "Today I met Ravi at 5 pm. It was a good day."
        val prompt = PromptBuilder.userPrompt(text)
        assertTrue(prompt.contains(text))
        assertTrue(prompt.contains("do not answer", ignoreCase = true))
    }
}
