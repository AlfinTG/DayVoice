package com.dayvoice.domain.ai

/**
 * A small, local text formatter used when AI is off, not configured, or fails.
 * It only fixes punctuation, spacing, capitalisation and repeated words. It never
 * changes meaning and never sends text anywhere.
 */
object LocalTextFormatter {

    private val sentenceStartsAfter = Regex("([.!?]\\s+|\\n+)([a-z])")
    private val repeatedWord = Regex("\\b(\\p{L}+)(\\s+\\1\\b)+", RegexOption.IGNORE_CASE)
    private val spaceBeforePunctuation = Regex("\\s+([,.!?;:])")
    private val missingSpaceAfterPunctuation = Regex("([,.!?;:])(?=[A-Za-z\\u0900-\\u097F])")
    private val multiSpace = Regex("[ \\t]{2,}")
    private val fillerAtStart = Regex("^(?:(?:um|uh|erm|hmm|so)\\b[ ,]*)+", RegexOption.IGNORE_CASE)

    fun tidy(raw: String): String {
        if (raw.isBlank()) return ""
        var text = raw.replace("\r\n", "\n").trim()
        text = fillerAtStart.replace(text, "")
        text = multiSpace.replace(text, " ")
        text = text.replace(Regex("\\s+\\n"), "\n")
        text = spaceBeforePunctuation.replace(text, "$1")
        text = text.replace(",", ", ")
            .replace("\\s+".toRegex(), " ")
        text = text.replace(Regex("\\s+([.!?])"), "$1")
        // Standalone lower-case "i" becomes "I".
        text = text.replace(Regex("\\bi\\b"), "I")
        text = text.replace(Regex("\\bi'"), "I'")
        text = repeatedWord.replace(text, "$1")
        text = missingSpaceAfterPunctuation.replace(text, "$1 ")
        text = sentenceStartsAfter.replace(text) { m ->
            m.groupValues[1] + m.groupValues[2].uppercase()
        }
        text = text.replace(Regex("^([a-z])")) { it.value.uppercase() }
        text = text.trim()
        if (text.isNotEmpty() && text.last() !in charArrayOf('.', '!', '?', '"', ')')) {
            text += "."
        }
        return text
    }

    /** Keeps paragraph breaks readable: one paragraph per two or three sentences. */
    fun tidyWithParagraphs(raw: String): String {
        val tidied = tidy(raw)
        if (tidied.isBlank()) return ""
        val sentences = tidied.split(Regex("(?<=[.!?])\\s+")).filter { it.isNotBlank() }
        if (sentences.size < 4) return tidied
        return sentences.chunked(3).joinToString("\n\n") { it.joinToString(" ") }
    }

    /** Friendly title from the first sentence. The user can always edit it. */
    fun suggestTitle(text: String, maxChars: Int = 48): String {
        val clean = tidy(text).replace("\n", " ").trim()
        if (clean.isBlank()) return ""
        val firstSentence = clean.split(Regex("(?<=[.!?])\\s+")).firstOrNull().orEmpty().trimEnd('.', '!', '?')
        val candidate = firstSentence.ifBlank { clean }
        val words = candidate.split(" ")
        val short = if (candidate.length <= maxChars) {
            candidate
        } else {
            val builder = StringBuilder()
            for (word in words) {
                if (builder.length + word.length + 1 > maxChars) break
                if (builder.isNotEmpty()) builder.append(' ')
                builder.append(word)
            }
            builder.toString().ifBlank { candidate.take(maxChars) }
        }
        return short.replaceFirstChar { it.uppercase() }.trim()
    }
}
