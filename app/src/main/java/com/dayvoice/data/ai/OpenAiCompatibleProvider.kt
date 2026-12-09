package com.dayvoice.data.ai

import com.dayvoice.domain.ai.AiConfig
import com.dayvoice.domain.ai.AiException
import com.dayvoice.domain.ai.AiRequest
import com.dayvoice.domain.ai.AiWritingProvider
import com.dayvoice.domain.ai.PromptBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.IOException
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Calls any OpenAI-compatible chat completions endpoint that the user configures.
 * No endpoint, model or key is hard-coded: all three come from Settings.
 */
@Singleton
class OpenAiCompatibleProvider @Inject constructor(
    private val json: Json
) : AiWritingProvider {

    override suspend fun improve(request: AiRequest, config: AiConfig): String = withContext(Dispatchers.IO) {
        if (!config.isConfigured) {
            throw AiException("Add an AI endpoint, a model and an API key in Settings first.")
        }
        if (!config.endpoint.startsWith("https://", ignoreCase = true)) {
            throw AiException("The AI endpoint must start with https:// so your text is sent encrypted.")
        }
        val body = buildJsonObject {
            put("model", config.model)
            put("temperature", 0.3)
            put("max_tokens", maxOf(256, request.text.length))
            put(
                "messages",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("role", "system")
                            put("content", PromptBuilder.systemPrompt(request.mode, request.language))
                        }
                    )
                    add(
                        buildJsonObject {
                            put("role", "user")
                            put("content", PromptBuilder.userPrompt(request.text, request.title))
                        }
                    )
                }
            )
        }.toString()

        val raw = post(config, body, timeoutMs = 60_000)
        val content = extractContent(raw)
        if (content.isBlank()) throw AiException("The AI service returned an empty answer.")
        cleanOutput(content)
    }

    override suspend fun testConnection(config: AiConfig): String = withContext(Dispatchers.IO) {
        if (!config.isConfigured) throw AiException("Fill in the endpoint, model and API key first.")
        if (!config.endpoint.startsWith("https://", ignoreCase = true)) {
            throw AiException("The AI endpoint must start with https://.")
        }
        val body = buildJsonObject {
            put("model", config.model)
            put("max_tokens", 16)
            put(
                "messages",
                buildJsonArray {
                    add(buildJsonObject { put("role", "user"); put("content", "Reply with the single word: ready") })
                }
            )
        }.toString()
        val raw = post(config, body, timeoutMs = 30_000)
        val content = extractContent(raw)
        if (content.isBlank()) throw AiException("The service replied, but with an empty answer.")
        "Connected. Reply: ${content.take(40)}"
    }

    private fun post(config: AiConfig, body: String, timeoutMs: Int): String {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(config.endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 20_000
                readTimeout = timeoutMs
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Authorization", "Bearer ${config.apiKey}")
                setRequestProperty("Accept", "application/json")
            }
            OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { it.write(body) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            return when {
                code in 200..299 -> text
                code == 401 || code == 403 -> throw AiException("The AI service refused the API key. Check the key in Settings.")
                code == 404 -> throw AiException("The AI endpoint or model was not found (404). Check the endpoint and model name.")
                code == 429 -> throw AiException("The AI service is rate limiting requests. Wait a little and try again.")
                code in 500..599 -> throw AiException("The AI service had a server error ($code). Try again later.")
                else -> throw AiException("The AI service returned an error ($code). ${errorMessage(text)}")
            }
        } catch (e: AiException) {
            throw e
        } catch (e: SocketTimeoutException) {
            throw AiException("The AI service took too long to answer. Your text is safe; try again.", e)
        } catch (e: UnknownHostException) {
            throw AiException("Cannot reach the AI service. Check your internet connection.", e)
        } catch (e: IOException) {
            throw AiException("Network problem while contacting the AI service. Your text is safe.", e)
        } finally {
            connection?.disconnect()
        }
    }

    private fun extractContent(raw: String): String {
        val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
            ?: throw AiException("The AI service sent a reply that Dayvoice cannot read.")
        root["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull()?.let {
            throw AiException("AI service error: $it")
        }
        val choices = root["choices"]?.jsonArray ?: return ""
        val first = choices.firstOrNull()?.jsonObject ?: return ""
        val message = first["message"]?.jsonObject
        message?.get("content")?.jsonPrimitive?.contentOrNull()?.let { return it }
        return first["text"]?.jsonPrimitive?.contentOrNull().orEmpty()
    }

    private fun kotlinx.serialization.json.JsonPrimitive.contentOrNull(): String? =
        runCatching { content }.getOrNull()

    private fun errorMessage(text: String): String =
        runCatching {
            json.parseToJsonElement(text).jsonObject["error"]?.jsonObject
                ?.get("message")?.jsonPrimitive?.content
        }.getOrNull().orEmpty()

    private fun cleanOutput(text: String): String {
        var clean = text.trim()
        if (clean.startsWith("```")) {
            clean = clean.removePrefix("```")
            clean = clean.removePrefix("text").removePrefix("markdown")
            if (clean.endsWith("```")) clean = clean.dropLast(3)
        }
        return clean.trim()
    }
}
