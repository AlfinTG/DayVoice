package com.dayvoice.domain.model

/**
 * Writing modes for the AI assistant. The instruction is sent to the provider.
 * Meaning must always be preserved and nothing may be invented.
 */
enum class WritingMode(val label: String, val description: String, val instruction: String) {
    NATURAL(
        label = "Natural",
        description = "Fix grammar only. Keep my style.",
        instruction = "Correct grammar, spelling and punctuation only. Keep the writer's own wording, rhythm and voice. Do not restructure sentences that are already clear."
    ),
    POLISHED(
        label = "Polished",
        description = "Clearer sentences and flow.",
        instruction = "Improve sentence structure, grammar, punctuation and readability. You may split or merge sentences. Keep the writer's voice and every fact."
    ),
    REFLECTIVE(
        label = "Reflective",
        description = "Flows gently, keeps my thoughts.",
        instruction = "Make the writing flow naturally and gently, as a thoughtful diary entry. Keep the writer's actual thoughts, feelings and events exactly as described."
    ),
    CONCISE(
        label = "Concise",
        description = "Shorter. No repeated parts.",
        instruction = "Remove repetition and filler. Keep every important detail, name, number and feeling. Do not add new content."
    ),
    ORIGINAL(
        label = "Original",
        description = "Keep the transcription as it is.",
        instruction = ""
    );

    val usesAi: Boolean get() = this != ORIGINAL

    companion object {
        fun fromName(name: String?): WritingMode = entries.firstOrNull { it.name == name } ?: NATURAL
    }
}
