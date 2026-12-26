package com.vocalmentor.ai

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max

private const val SAMPLE_RATE = 16000
private const val MAX_SECONDS = 15

/** Records 16 kHz, mono, 16-bit audio into a WAV file. */
class WavRecorder {
    @Volatile
    private var recording = false
    private var worker: Thread? = null
    private val mainThread = Handler(Looper.getMainLooper())

    // The screen asks for microphone permission before calling this.
    @SuppressLint("MissingPermission")
    fun start(
        file: File,
        onProgress: (seconds: Float, level: Float) -> Unit,
        onFinished: (success: Boolean) -> Unit
    ): Boolean {
        if (worker?.isAlive == true) return false

        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuffer <= 0) return false

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, max(minBuffer, SAMPLE_RATE)
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return false
        }

        recording = true
        worker = Thread {
            var success = false
            try {
                recorder.startRecording()
                RandomAccessFile(file, "rw").use { output ->
                    output.setLength(0)
                    output.write(ByteArray(44)) // space for the header
                    val samples = ShortArray(SAMPLE_RATE / 10)
                    var dataBytes = 0
                    while (recording && dataBytes < SAMPLE_RATE * 2 * MAX_SECONDS) {
                        val count = recorder.read(samples, 0, samples.size)
                        check(count >= 0) { "Microphone read failed" }
                        val bytes = ByteBuffer.allocate(count * 2).order(ByteOrder.LITTLE_ENDIAN)
                        var peak = 0
                        for (i in 0 until count) {
                            bytes.putShort(samples[i])
                            peak = max(peak, abs(samples[i].toInt()))
                        }
                        output.write(bytes.array())
                        dataBytes += count * 2
                        val seconds = dataBytes / (SAMPLE_RATE * 2f)
                        val level = peak / 32768f
                        mainThread.post { onProgress(seconds, level) }
                    }
                    output.seek(0)
                    output.write(wavHeader(dataBytes))
                    success = dataBytes > 0
                }
            } catch (e: Exception) {
                success = false
            } finally {
                recording = false
                recorder.release()
                if (!success) file.delete()
                mainThread.post { onFinished(success) }
            }
        }.also { it.start() }
        return true
    }

    fun stop() {
        recording = false
    }

    private fun wavHeader(dataBytes: Int): ByteArray =
        ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt(36 + dataBytes)
            .put("WAVE".toByteArray())
            .put("fmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(1) // PCM, mono
            .putInt(SAMPLE_RATE).putInt(SAMPLE_RATE * 2)
            .putShort(2).putShort(16) // bytes per sample, bits per sample
            .put("data".toByteArray()).putInt(dataBytes)
            .array()
}