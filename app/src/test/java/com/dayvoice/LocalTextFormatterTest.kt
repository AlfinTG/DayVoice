package com.dayvoice

import com.dayvoice.domain.ai.LocalTextFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalTextFormatterTest {

    @Test
    fun `capitalises sentences and fixes spacing`() {
        val result = LocalTextFormatter.tidy("today was good .i went to college and met   my friend")
        assertEquals("Today was good. I went to college and met my friend.", result)
    }

    @Test
    fun `removes doubled words`() {
        val result = LocalTextFormatter.tidy("I went went to the the market")
        assertFalse(result.contains("went went"))
        assertFalse(result.contains("the the"))
    }

    @Test
    fun `keeps numbers and names`() {
        val result = LocalTextFormatter.tidy("I met Ravi at 5 pm near Sector 21")
        assertTrue(result.contains("Ravi"))
        assertTrue(result.contains("5 pm"))
        assertTrue(result.contains("Sector 21"))
    }

    @Test
    fun `adds a final period`() {
        val result = LocalTextFormatter.tidy("a long day")
        assertEquals("A long day.", result)
    }

    @Test
    fun `empty text stays empty`() {
        assertEquals("", LocalTextFormatter.tidy("   "))
    }

    @Test
    fun `suggests a short title`() {
        val title = LocalTextFormatter.suggestTitle(
            "Today was a pretty good day. I attended my college classes and worked on my project."
        )
        assertTrue(title.length <= 48)
        assertEquals("Today was a pretty good day", title)
    }

    @Test
    fun `paragraphs keep all sentences`() {
        val input = "One. Two. Three. Four. Five. Six. Seven."
        val formatted = LocalTextFormatter.tidyWithParagraphs(input)
        val sentenceCount = formatted.split(Regex("[.!?]")).count { it.isNotBlank() }
        assertEquals(7, sentenceCount)
    }
}
