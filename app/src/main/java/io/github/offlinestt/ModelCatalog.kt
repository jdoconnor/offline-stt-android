package io.github.offlinestt

import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineMoonshineModelConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import java.io.File

enum class Kind { PARAKEET, MOONSHINE }

data class ModelInfo(
    val id: String,
    val title: String,
    val description: String,
    val sizeMb: Int,
    val kind: Kind,
) {
    val url get() = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/$id.tar.bz2"

    /**
     * [hotwords] enables BPE hotword encoding for Parakeet; it needs the
     * model's bpe.vocab, so callers must check it exists first
     * ([ModelManager.hasBpeVocab]). Moonshine ignores it.
     */
    fun buildConfig(dir: File, threads: Int, hotwords: Boolean = false): OfflineModelConfig {
        fun p(n: String) = File(dir, n).absolutePath
        return when (kind) {
            Kind.PARAKEET -> OfflineModelConfig(
                transducer = OfflineTransducerModelConfig(
                    encoder = p("encoder.int8.onnx"),
                    decoder = p("decoder.int8.onnx"),
                    joiner = p("joiner.int8.onnx"),
                ),
                tokens = p("tokens.txt"),
                modelType = "nemo_transducer",
                numThreads = threads,
                modelingUnit = if (hotwords) "bpe" else "",
                bpeVocab = if (hotwords) p("bpe.vocab") else "",
            )
            Kind.MOONSHINE -> OfflineModelConfig(
                moonshine = OfflineMoonshineModelConfig(
                    encoder = p("encoder_model.ort"),
                    mergedDecoder = p("decoder_model_merged.ort"),
                ),
                tokens = p("tokens.txt"),
                numThreads = threads,
            )
        }
    }
}

object ModelCatalog {
    val models = listOf(
        ModelInfo(
            "sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8",
            "Parakeet TDT 0.6B v3 (recommended)",
            "25 European languages, best accuracy. Needs about 1.5 GB RAM.",
            640, Kind.PARAKEET,
        ),
        ModelInfo(
            "sherpa-onnx-nemo-parakeet-tdt-0.6b-v2-int8",
            "Parakeet TDT 0.6B v2",
            "English only, very accurate.",
            630, Kind.PARAKEET,
        ),
        ModelInfo(
            "sherpa-onnx-moonshine-base-en-quantized-2026-02-27",
            "Moonshine Base",
            "English only, small and fast.",
            140, Kind.MOONSHINE,
        ),
        ModelInfo(
            "sherpa-onnx-moonshine-tiny-en-quantized-2026-02-27",
            "Moonshine Tiny",
            "English only, tiniest and fastest.",
            60, Kind.MOONSHINE,
        ),
    )
    val DEFAULT = models[0]
    fun byId(id: String) = models.firstOrNull { it.id == id } ?: DEFAULT
}
