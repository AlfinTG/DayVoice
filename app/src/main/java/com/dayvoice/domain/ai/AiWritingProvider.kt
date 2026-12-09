package com.dayvoice.domain.ai

import com.dayvoice.domain.model.SpeechLanguage
import com.dayvoice.domain.model.WritingMode

/** Provider-independent request for a writing improvement. */
data class AiRequest(
    val text: String,
    val mode: WritingMode,
    val language: SpeechLanguage,
    val title: String? = null
)

/** User supplied configuration. The key is never compiled into the app. */
data class AiConfig(
    val endpoint: String,
    val model: String,
    val apiKey: String
) {
    val isConfigured: Boolean
        get() = endpoint.isNotBlank() && model.isNotBlank() && apiKey.isNotBlank()
}

class AiException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Writing assistant provider. Any HTTP provider with an OpenAI-compatible
 * chat completions API can be used by changing the endpoint and model.
 */
interface AiWritingProvider {
    suspend fun improve(request: AiRequest, config: AiConfig): String
    suspend fun testConnection(config: AiConfig): String
}
