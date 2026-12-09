package com.dayvoice.domain.voice

import com.dayvoice.domain.model.SpeechLanguage
import kotlinx.coroutines.flow.Flow

sealed interface SpeechEvent {
    data object Ready : SpeechEvent
    data object Listening : SpeechEvent
    data class Partial(val text: String) : SpeechEvent
    data class Final(val text: String) : SpeechEvent
    /** Normalised 0f..1f microphone level for the waveform. */
    data class Level(val level: Float) : SpeechEvent
    data class Failure(val kind: SpeechFailure, val message: String, val partialText: String = "") : SpeechEvent
}

enum class SpeechFailure {
    PERMISSION_DENIED,
    NO_RECOGNISER,
    NO_MATCH,
    SPEECH_TIMEOUT,
    NETWORK,
    BUSY,
    AUDIO,
    CLIENT,
    SERVER,
    UNKNOWN
}

/**
 * Speech-to-text provider. Swap the implementation without touching the UI.
 * The default implementation uses the Android [android.speech.SpeechRecognizer].
 */
interface SpeechProvider {
    /** True when the device offers an on-device recogniser. */
    val onDeviceAvailable: Boolean

    /** True when any recogniser is available. */
    fun isAvailable(): Boolean

    /**
     * Starts one recognition session. The flow ends after [SpeechEvent.Final]
     * or [SpeechEvent.Failure]. Audio is handled by the Android recogniser;
     * Dayvoice itself sends nothing to a network.
     */
    fun listen(language: SpeechLanguage, preferOnDevice: Boolean): Flow<SpeechEvent>

    /** Ask the recogniser to stop and return the result. */
    fun stop()

    /** Drop the session and release the microphone. */
    fun cancel()
}
