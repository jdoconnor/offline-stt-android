package io.github.offlinestt

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

sealed class DownloadState {
    object Idle : DownloadState()
    data class Running(val modelId: String, val bytes: Long, val total: Long) : DownloadState()
    data class Failed(val modelId: String, val message: String) : DownloadState()
}

object ModelManager {
    private val _state = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val state: StateFlow<DownloadState> = _state.asStateFlow()

    /** Bumped whenever installed models change, so UIs can refresh. */
    private val _installedVersion = MutableStateFlow(0)
    val installedVersion: StateFlow<Int> = _installedVersion.asStateFlow()

    private val cancelled = AtomicBoolean(false)

    private fun root(c: Context) = File(c.applicationContext.filesDir, "models").apply { mkdirs() }
    fun modelDir(c: Context, m: ModelInfo) = File(root(c), m.id)
    fun isInstalled(c: Context, m: ModelInfo) = File(modelDir(c, m), ".complete").exists()

    /**
     * Whether the downloaded copy carries the BPE vocabulary hotwords need.
     * Parakeet archives gained bpe.vocab in December 2026, so an older
     * download can be installed and working yet lack it.
     */
    fun hasBpeVocab(c: Context, m: ModelInfo) = File(modelDir(c, m), "bpe.vocab").isFile

    fun installedSelected(c: Context): ModelInfo? {
        val sel = ModelCatalog.byId(Prefs.selectedModel(c))
        if (isInstalled(c, sel)) return sel
        return ModelCatalog.models.firstOrNull { isInstalled(c, it) }
    }

    fun cancel() { cancelled.set(true) }

    fun delete(c: Context, m: ModelInfo) {
        modelDir(c, m).deleteRecursively()
        File(root(c), m.id + ".part").deleteRecursively()
        Transcriber.unload()
        _installedVersion.value++
    }

    /** Blocking; run from a background thread. */
    fun download(c: Context, m: ModelInfo) {
        cancelled.set(false)
        val part = File(root(c), m.id + ".part")
        val target = modelDir(c, m)
        _state.value = DownloadState.Running(m.id, 0, 0)
        try {
            part.deleteRecursively()
            part.mkdirs()
            var conn = URL(m.url).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = true
            conn.connectTimeout = 20000
            conn.readTimeout = 30000
            // Manually follow cross-protocol redirects if needed.
            var hops = 0
            while (conn.responseCode in 300..399 && hops++ < 6) {
                val loc = conn.getHeaderField("Location") ?: break
                conn.disconnect()
                conn = URL(URL(m.url), loc).openConnection() as HttpURLConnection
                conn.connectTimeout = 20000
                conn.readTimeout = 30000
            }
            if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong.let { if (it > 0) it else m.sizeMb * 1024L * 1024L }
            var count = 0L
            var lastEmit = 0L
            val counting = object : FilterInputStream(conn.inputStream) {
                override fun read(): Int = super.read().also { if (it >= 0) tick(1) }
                override fun read(b: ByteArray, off: Int, len: Int): Int =
                    super.read(b, off, len).also { if (it > 0) tick(it.toLong()) }
                private fun tick(n: Long) {
                    if (cancelled.get()) throw IOException("cancelled")
                    count += n
                    if (count - lastEmit > 256 * 1024) {
                        lastEmit = count
                        _state.value = DownloadState.Running(m.id, count, total)
                    }
                }
            }
            val partCanon = part.canonicalPath
            TarArchiveInputStream(BZip2CompressorInputStream(BufferedInputStream(counting, 1 shl 16), true)).use { tar ->
                val prefix = m.id + "/"
                while (true) {
                    val e = tar.nextEntry ?: break
                    var name = e.name.removePrefix("./")
                    if (name.startsWith(prefix)) name = name.removePrefix(prefix)
                    else if (name == m.id) continue
                    if (name.isEmpty()) continue
                    val out = File(part, name)
                    if (!out.canonicalPath.startsWith(partCanon + File.separator)) {
                        throw IOException("Illegal archive entry: ${e.name}")
                    }
                    if (e.isDirectory) {
                        out.mkdirs()
                    } else if (e.isFile) {
                        out.parentFile?.mkdirs()
                        FileOutputStream(out).use { copy(tar, it) }
                    }
                }
            }
            target.deleteRecursively()
            if (!part.renameTo(target)) throw IOException("Could not move model into place")
            File(target, ".complete").writeText("ok")
            _state.value = DownloadState.Idle
            _installedVersion.value++
        } catch (t: Throwable) {
            part.deleteRecursively()
            _state.value = if (cancelled.get()) DownloadState.Idle
            else DownloadState.Failed(m.id, t.message ?: t.javaClass.simpleName)
        }
    }

    private fun copy(i: InputStream, o: java.io.OutputStream) {
        val buf = ByteArray(1 shl 16)
        while (true) {
            val n = i.read(buf)
            if (n < 0) break
            o.write(buf, 0, n)
        }
    }

    fun clearFailure() { if (_state.value is DownloadState.Failed) _state.value = DownloadState.Idle }
}
