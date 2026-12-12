package io.github.offlinestt

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import java.util.concurrent.Executors
import kotlin.math.abs

object Transcriber {
    private const val SR = 16000
    private const val MAX_CHUNK = 28 * SR
    private const val IDLE_MS = 5 * 60 * 1000L

    private val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "transcriber") }
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: OfflineRecognizer? = null
    private var loadedId: String? = null
    private val unloadRunnable = Runnable { exec.execute { release() } }

    private fun release() {
        recognizer?.release()
        recognizer = null
        loadedId = null
    }

    fun unload() { exec.execute { release() } }

    private fun scheduleUnload() {
        main.removeCallbacks(unloadRunnable)
        main.postDelayed(unloadRunnable, IDLE_MS)
    }

    private fun ensureLoaded(c: Context): OfflineRecognizer {
        val model = ModelManager.installedSelected(c) ?: error("No model installed. Download one in the app.")
        recognizer?.let { if (loadedId == model.id) return it }
        release()
        val cfg = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = SR, featureDim = 80),
            modelConfig = model.buildConfig(ModelManager.modelDir(c, model), Prefs.threads(c)),
        )
        val r = OfflineRecognizer(assetManager = null, config = cfg)
        recognizer = r
        loadedId = model.id
        return r
    }

    fun preload(c: Context) {
        val app = c.applicationContext
        if (ModelManager.installedSelected(app) == null) return
        main.removeCallbacks(unloadRunnable)
        exec.execute { try { ensureLoaded(app) } catch (_: Throwable) {} }
        scheduleUnload()
    }

    /** Calls back on the main thread. */
    fun transcribe(c: Context, samples: FloatArray, cb: (Result<String>) -> Unit) {
        val app = c.applicationContext
        main.removeCallbacks(unloadRunnable)
        exec.execute {
            val res = runCatching {
                val r = ensureLoaded(app)
                chunk(samples).joinToString(" ") { decode(r, it) }.trim()
            }
            main.post { scheduleUnload(); cb(res) }
        }
    }

    private fun decode(r: OfflineRecognizer, s: FloatArray): String {
        val stream = r.createStream()
        try {
            stream.acceptWaveform(s, SR)
            r.decode(stream)
            return r.getResult(stream).text.trim()
        } finally {
            stream.release()
        }
    }

    internal fun chunk(s: FloatArray): List<FloatArray> {
        if (s.size <= MAX_CHUNK) return listOf(s)
        val out = ArrayList<FloatArray>()
        val frame = SR / 20 // 50 ms
        var start = 0
        while (s.size - start > MAX_CHUNK) {
            val end = start + MAX_CHUNK
            val searchFrom = end - 4 * SR
            var best = end
            var bestE = Double.MAX_VALUE
            var f = searchFrom
            while (f + frame <= end) {
                var e = 0.0
                for (i in f until f + frame) e += abs(s[i].toDouble())
                if (e < bestE) { bestE = e; best = f + frame / 2 }
                f += frame
            }
            out.add(s.copyOfRange(start, best))
            start = best
        }
        out.add(s.copyOfRange(start, s.size))
        return out
    }
}
