package com.dayvoice.data.speech

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.dayvoice.domain.model.SpeechLanguage
import com.dayvoice.domain.voice.SpeechEvent
import com.dayvoice.domain.voice.SpeechFailure
import com.dayvoice.domain.voice.SpeechProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Speech recognition through the Android [SpeechRecognizer].
 *
 * The session stays open until the user taps Stop. Silent gaps and short
 * results do not end it: the recogniser restarts itself and the recognised
 * words are joined, so a long entry is spoken in one go.
 *
 * Dayvoice never receives audio: it only receives the transcript that the
 * speech service returns.
 */
@Singleton
class AndroidSpeechProvider @Inject constructor(
    @ApplicationContext private val context: Context
) : SpeechProvider {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var stopHandler: (() -> Unit)? = null

    override val onDeviceAvailable: Boolean
        get() = when {
            Build.VERSION.SDK_INT >= 33 -> SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
            Build.VERSION.SDK_INT >= 31 -> true
            else -> false
        }

    override fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    override fun listen(language: SpeechLanguage, preferOnDevice: Boolean): Flow<SpeechEvent> = callbackFlow {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            trySend(SpeechEvent.Failure(SpeechFailure.PERMISSION_DENIED, "Microphone permission is needed to record."))
            close()
            return@callbackFlow
        }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            trySend(SpeechEvent.Failure(SpeechFailure.NO_RECOGNISER, "No speech recognition service is available on this device."))
            close()
            return@callbackFlow
        }

        val useOnDevice = preferOnDevice && Build.VERSION.SDK_INT >= 31 && onDeviceAvailable
        val intent = intentFor(language, useOnDevice)

        var closed = false
        var cancelled = false
        var stopping = false
        var accumulator = ""
        var lastPartial = ""
        var restarts = 0

        fun emit(event: SpeechEvent) {
            if (!closed) trySend(event)
        }

        fun combined(): String = listOf(accumulator, lastPartial)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .replace(Regex("\\s+"), " ")
            .trim()

        fun destroy() {
            stopHandler = null
            val current = recognizer ?: return
            recognizer = null
            runCatching { current.cancel() }
            runCatching { current.destroy() }
        }

        fun finish() {
            if (closed) return
            closed = true
            val text = combined()
            if (text.isNotBlank()) {
                trySend(SpeechEvent.Final(text))
            } else {
                trySend(SpeechEvent.Failure(SpeechFailure.NO_MATCH, "I did not catch any words. Try again."))
            }
            mainHandler.postDelayed({ destroy() }, 200)
            close()
        }

        fun fail(kind: SpeechFailure, message: String) {
            if (closed) return
            closed = true
            trySend(SpeechEvent.Failure(kind, message, combined()))
            mainHandler.postDelayed({ destroy() }, 200)
            close()
        }

        /** Runs on the main thread. */
        fun startSession() {
            if (closed || cancelled) return
            val current = recognizer
            if (current == null) {
                fail(SpeechFailure.CLIENT, "Speech recognition stopped. Try again.")
                return
            }
            try {
                current.startListening(intent)
                emit(SpeechEvent.Listening)
            } catch (t: Throwable) {
                fail(SpeechFailure.BUSY, "The microphone is busy. Try again in a moment.")
            }
        }

        /** Runs on the main thread, after a short result or a silent gap. */
        fun restartSoon(delayMs: Long = 220L) {
            if (closed || cancelled) return
            restarts += 1
            if (restarts > 80) {
                finish()
                return
            }
            mainHandler.postDelayed({
                if (!closed && !cancelled) startSession()
            }, delayMs)
        }

        mainHandler.post {
            if (cancelled) return@post
            destroy()
            val created = try {
                if (useOnDevice && Build.VERSION.SDK_INT >= 31) {
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                } else {
                    SpeechRecognizer.createSpeechRecognizer(context)
                }
            } catch (t: Throwable) {
                null
            }
            if (created == null) {
                fail(
                    SpeechFailure.NO_RECOGNISER,
                    if (useOnDevice) "On-device recognition is not available. Turn it off in Settings."
                    else "Speech recognition could not be started."
                )
                return@post
            }
            recognizer = created
            created.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    emit(SpeechEvent.Ready)
                }

                override fun onBeginningOfSpeech() {
                    emit(SpeechEvent.Listening)
                }

                override fun onRmsChanged(rmsdB: Float) {
                    val normalised = ((rmsdB.coerceIn(-2f, 10f) + 2f) / 12f)
                    emit(SpeechEvent.Level(normalised))
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() = Unit

                override fun onError(error: Int) {
                    val kind = mapError(error)
                    if (stopping) {
                        finish()
                        return
                    }
                    when (kind) {
                        // Words were heard but the segment ended. Keep the session open.
                        SpeechFailure.NO_MATCH, SpeechFailure.SPEECH_TIMEOUT, SpeechFailure.CLIENT -> {
                            lastPartial = ""
                            restartSoon(if (kind == SpeechFailure.CLIENT) 400L else 180L)
                        }
                        else -> fail(kind, messageFor(kind, error))
                    }
                }

                override fun onResults(results: Bundle?) {
                    val text = results.bestText()
                    lastPartial = ""
                    val merged = if (accumulator.isBlank()) text else "$accumulator $text"
                    if (text.isNotBlank()) {
                        accumulator = merged.replace(Regex("\\s+"), " ").trim()
                        emit(SpeechEvent.Partial(accumulator))
                    }
                    if (stopping) {
                        finish()
                    } else {
                        restartSoon()
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val text = partialResults.bestText()
                    if (text.isNotBlank()) {
                        lastPartial = text
                        emit(SpeechEvent.Partial(combined()))
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
            stopHandler = {
                stopping = true
                val current = recognizer
                if (current == null) {
                    finish()
                } else {
                    runCatching { current.stopListening() }
                    mainHandler.postDelayed({
                        if (!closed && stopping) finish()
                    }, 2_500L)
                }
            }
            startSession()
        }

        awaitClose {
            cancelled = true
            stopHandler = null
            mainHandler.post { destroy() }
        }
    }

    override fun stop() {
        mainHandler.post { stopHandler?.invoke() }
    }

    override fun cancel() {
        mainHandler.post {
            stopHandler = null
            releaseRecognizer()
        }
    }

    private fun releaseRecognizer() {
        val current = recognizer ?: return
        recognizer = null
        runCatching { current.cancel() }
        runCatching { current.destroy() }
    }

    private fun intentFor(language: SpeechLanguage, onDevice: Boolean): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language.localeTag)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, language.localeTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            // Long silence windows: the user stops the session, not the timer.
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 15_000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 15_000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2_000L)
            if (Build.VERSION.SDK_INT >= 23) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, onDevice)
            }
        }

    private fun Bundle?.bestText(): String {
        this ?: return ""
        val list = getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
        return list.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
    }

    private fun mapError(error: Int): SpeechFailure = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH -> SpeechFailure.NO_MATCH
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SpeechFailure.SPEECH_TIMEOUT
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> SpeechFailure.NETWORK
        SpeechRecognizer.ERROR_AUDIO -> SpeechFailure.AUDIO
        SpeechRecognizer.ERROR_CLIENT -> SpeechFailure.CLIENT
        SpeechRecognizer.ERROR_SERVER, SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> SpeechFailure.SERVER
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> SpeechFailure.BUSY
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> SpeechFailure.PERMISSION_DENIED
        else -> SpeechFailure.UNKNOWN
    }

    private fun messageFor(kind: SpeechFailure, code: Int): String = when (kind) {
        SpeechFailure.PERMISSION_DENIED -> "Microphone permission is blocked. Allow it in system settings."
        SpeechFailure.NO_MATCH -> "I did not catch any words. Try again."
        SpeechFailure.SPEECH_TIMEOUT -> "No speech was heard. Tap the microphone and speak."
        SpeechFailure.NETWORK -> "Speech recognition needs a network connection right now. Check your connection or turn on on-device recognition."
        SpeechFailure.AUDIO -> "The microphone could not record. Check that no other app is using it."
        SpeechFailure.BUSY -> "The microphone is busy. Try again in a moment."
        SpeechFailure.CLIENT -> "Speech recognition stopped. Try again."
        SpeechFailure.SERVER -> "The speech service had a problem. Try again."
        SpeechFailure.NO_RECOGNISER -> "No speech recognition service is available."
        SpeechFailure.UNKNOWN -> "Speech recognition failed (code $code). Try again."
    }
}
