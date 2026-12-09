package com.dayvoice.data.speech

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Optional voice recording attachment.
 *
 * Note: the Android speech recogniser also uses the microphone. Some devices
 * cannot record and recognise at the same time. Every error is reported to the
 * caller so the app can continue without audio.
 */
@Singleton
class AudioRecorder @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null

    fun startupDirectory(): File = File(context.filesDir, "recordings").apply { mkdirs() }

    /** Starts recording. Throws when the microphone cannot be shared. */
    fun start(): File {
        stopInternal(delete = true)
        val dir = startupDirectory()
        val file = File(dir, "entry_${System.currentTimeMillis()}.m4a")
        val created = if (Build.VERSION.SDK_INT >= 31) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        try {
            created.setAudioSource(MediaRecorder.AudioSource.MIC)
            created.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            created.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            created.setAudioEncodingBitRate(64_000)
            created.setAudioSamplingRate(44_100)
            created.setOutputFile(file.absolutePath)
            created.prepare()
            created.start()
        } catch (t: Throwable) {
            runCatching { created.release() }
            runCatching { file.delete() }
            throw t
        }
        recorder = created
        currentFile = file
        return file
    }

    /** Stops recording and returns the file when it has content. */
    fun stop(): File? {
        val file = currentFile
        stopInternal(delete = false)
        return file?.takeIf { it.exists() && it.length() > 1024 }
    }

    fun cancel() {
        stopInternal(delete = true)
    }

    private fun stopInternal(delete: Boolean) {
        val current = recorder
        recorder = null
        if (current != null) {
            runCatching { current.stop() }
            runCatching { current.release() }
        }
        val file = currentFile
        currentFile = null
        if (delete && file != null) runCatching { file.delete() }
    }
}
