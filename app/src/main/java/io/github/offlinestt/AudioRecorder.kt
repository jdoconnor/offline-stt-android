package io.github.offlinestt

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlin.math.sqrt

class AudioRecorder(
    private val onLevel: (Float) -> Unit,
    private val onAutoStop: () -> Unit,
) {
    private val sr = AudioChunker.SAMPLE_RATE
    private val maxSamples = AudioChunker.MAX_RECORDING_SAMPLES
    @Volatile private var running = false
    private var rec: AudioRecord? = null
    private var thread: Thread? = null
    private var buf = FloatArray(sr * 30)
    private var n = 0

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        val minBuf = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuf <= 0) return false
        val r = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION, sr,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf * 4,
            )
        } catch (_: Throwable) { return false }
        if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); return false }
        try { r.startRecording() } catch (_: Throwable) { r.release(); return false }
        if (r.recordingState != AudioRecord.RECORDSTATE_RECORDING) { r.release(); return false }
        rec = r
        n = 0
        running = true
        thread = Thread({
            val s = ShortArray(sr / 20)
            while (running) {
                val got = r.read(s, 0, s.size)
                if (got <= 0) { if (got < 0) break else continue }
                var sum = 0.0
                if (n + got > buf.size) buf = buf.copyOf(minOf(maxSamples, buf.size * 2).coerceAtLeast(n + got))
                for (i in 0 until got) {
                    val f = s[i] / 32768f
                    if (n < buf.size) buf[n++] = f
                    sum += f * f
                }
                onLevel(sqrt(sum / got).toFloat())
                if (n >= maxSamples) { running = false; onAutoStop(); break }
            }
        }, "audio-reader").also { it.start() }
        return true
    }

    fun stop(): FloatArray {
        running = false
        if (Thread.currentThread() !== thread) try { thread?.join(500) } catch (_: InterruptedException) {}
        rec?.let { try { it.stop() } catch (_: Throwable) {}; it.release() }
        rec = null
        return buf.copyOf(n)
    }
}
