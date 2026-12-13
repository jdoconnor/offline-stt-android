package io.github.offlinestt

import org.junit.Assert.*
import org.junit.Test

class AudioChunkerTest {
    private val sr = AudioChunker.SAMPLE_RATE
    private val max = AudioChunker.MAX_CHUNK_SAMPLES

    @Test fun constants() {
        assertEquals(16000, sr)
        assertEquals(28 * 16000, max)
        assertEquals(5 * 60 * 16000, AudioChunker.MAX_RECORDING_SAMPLES)
    }

    @Test fun shortAudioIsSingleChunk() {
        val s = FloatArray(10 * sr) { 0.1f }
        val out = AudioChunker.chunk(s)
        assertEquals(1, out.size)
        assertSame(s, out[0])
    }

    @Test fun exactlyMaxIsSingleChunk() {
        assertEquals(1, AudioChunker.chunk(FloatArray(max)).size)
    }

    @Test fun emptyInputGivesOneEmptyChunk() {
        val out = AudioChunker.chunk(FloatArray(0))
        assertEquals(1, out.size)
        assertEquals(0, out[0].size)
    }

    @Test fun splitsAtQuietestFrameInLastFourSeconds() {
        val s = FloatArray(max + 5 * sr) { 0.5f }
        // Silence a bit before the hard limit, inside the 4 s search window.
        val silenceStart = max - 2 * sr
        for (i in silenceStart until silenceStart + sr / 20) s[i] = 0f
        val out = AudioChunker.chunk(s)
        assertEquals(2, out.size)
        assertEquals(silenceStart + sr / 40, out[0].size)
    }

    @Test fun chunksNeverExceedMaxAndPreserveAllSamples() {
        val total = AudioChunker.MAX_RECORDING_SAMPLES
        val s = FloatArray(total) { i -> if ((i / 800) % 7 == 0) 0.01f else 0.3f }
        val out = AudioChunker.chunk(s)
        assertTrue(out.size >= total / max)
        assertTrue(out.all { it.size in 1..max })
        assertEquals(total, out.sumOf { it.size })
        // Concatenation reproduces the input exactly.
        var pos = 0
        for (c in out) {
            for (v in c) assertEquals(s[pos++], v, 0f)
        }
    }

    @Test fun splitPointStaysWithinSearchWindow() {
        val s = FloatArray(max * 2) { 0.2f }
        val out = AudioChunker.chunk(s)
        assertTrue(out[0].size >= max - 4 * sr)
        assertTrue(out[0].size <= max)
    }
}
