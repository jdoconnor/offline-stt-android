package io.github.offlinestt

import kotlin.math.abs

/** Pure audio splitting logic, kept free of Android classes so it can be unit tested. */
object AudioChunker {
    const val SAMPLE_RATE = 16000
    const val MAX_CHUNK_SAMPLES = 28 * SAMPLE_RATE
    const val MAX_RECORDING_SAMPLES = SAMPLE_RATE * 60 * 5

    /** Splits [s] into chunks of at most 28 s, cutting at the quietest 50 ms frame in the last 4 s. */
    fun chunk(s: FloatArray): List<FloatArray> {
        if (s.size <= MAX_CHUNK_SAMPLES) return listOf(s)
        val out = ArrayList<FloatArray>()
        val frame = SAMPLE_RATE / 20 // 50 ms
        var start = 0
        while (s.size - start > MAX_CHUNK_SAMPLES) {
            val end = start + MAX_CHUNK_SAMPLES
            val searchFrom = end - 4 * SAMPLE_RATE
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
