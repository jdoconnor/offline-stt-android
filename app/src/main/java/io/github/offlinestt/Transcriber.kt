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
    private var loadedKey: String? = null
    private val unloadRunnable = Runnable { exec.execute { release() } }

    /** A loaded recognizer plus the dictionary state it was loaded for. */
    private class Loaded(
        val recognizer: OfflineRecognizer,
        /** Hotwords to pass per stream; empty when biasing is unavailable. */
        val hotwords: String,
        val entries: List<DictionaryEntry>,
    )

    private fun release() {
        recognizer?.release()
        recognizer = null
        loadedKey = null
    }

    fun unload() { exec.execute { release() } }

    private fun scheduleUnload() {
        main.removeCallbacks(unloadRunnable)
        main.postDelayed(unloadRunnable, IDLE_MS)
    }

    private fun ensureLoaded(c: Context): Loaded {
        val model = ModelManager.installedSelected(c) ?: error("No model installed. Download one in the app.")
        val entries = PersonalDictionary.parse(Prefs.dictionary(c))
        // Hotword biasing needs a Parakeet model whose download includes
        // bpe.vocab. Without it (Moonshine, or an older Parakeet download)
        // the dictionary still applies as spelling corrections afterwards.
        val hotwords = if (model.kind == Kind.PARAKEET && ModelManager.hasBpeVocab(c, model)) {
            PersonalDictionary.hotwords(entries)
        } else {
            ""
        }
        // Beam search is only switched on while the dictionary has biasable
        // words, so an empty dictionary keeps the original greedy decoding.
        // The words themselves are passed per stream, so editing them does
        // not need a reload; only flipping biasing on or off does.
        val key = model.id + if (hotwords.isNotEmpty()) "|hotwords" else ""
        recognizer?.let { if (loadedKey == key) return Loaded(it, hotwords, entries) }
        release()
        val cfg = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = SR, featureDim = 80),
            modelConfig = model.buildConfig(
                ModelManager.modelDir(c, model), Prefs.threads(c),
                hotwords = hotwords.isNotEmpty(),
            ),
            decodingMethod = if (hotwords.isNotEmpty()) "modified_beam_search" else "greedy_search",
            hotwordsScore = 1.5f,
        )
        val r = OfflineRecognizer(assetManager = null, config = cfg)
        recognizer = r
        loadedKey = key
        return Loaded(r, hotwords, entries)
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
                val loaded = ensureLoaded(app)
                val text = chunk(samples).joinToString(" ") { decode(loaded, it) }.trim()
                PersonalDictionary.apply(text, loaded.entries)
            }
            main.post { scheduleUnload(); cb(res) }
        }
    }

    private fun decode(loaded: Loaded, s: FloatArray): String {
        val r = loaded.recognizer
        val stream = if (loaded.hotwords.isEmpty()) r.createStream() else r.createStream(loaded.hotwords)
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
