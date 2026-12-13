# Third-party licenses and attributions

Offline Voice Typing itself is licensed under the Apache License 2.0 (see `LICENSE`).

## Software

| Component | License | Notes |
|---|---|---|
| [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) (Kotlin API and native libraries, including bundled ONNX Runtime) | Apache-2.0 | Speech recognition runtime. The AAR is downloaded at build time by `scripts/fetch-sherpa-onnx.sh`. |
| [Apache Commons Compress](https://commons.apache.org/proper/commons-compress/) | Apache-2.0 | Extracts the downloaded model archives (tar + bzip2). |
| AndroidX (core, appcompat, lifecycle) | Apache-2.0 | |
| [Material Components for Android](https://github.com/material-components/material-components-android) | Apache-2.0 | |
| [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines) | Apache-2.0 | |

## Speech models (downloaded by the user at runtime, not bundled in the APK)

Models are downloaded from the [sherpa-onnx `asr-models` release](https://github.com/k2-fsa/sherpa-onnx/releases/tag/asr-models), which hosts int8/quantized conversions of the original models.

- **NVIDIA Parakeet TDT 0.6B v2 and v3** (NeMo): licensed under [CC-BY-4.0](https://creativecommons.org/licenses/by/4.0/). Attribution: "Parakeet TDT 0.6B" by NVIDIA, https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3 and https://huggingface.co/nvidia/parakeet-tdt-0.6b-v2. The models are converted to ONNX int8 format by the sherpa-onnx project; this is a modification of the original.
- **Moonshine Base and Tiny** by Useful Sensors / Moonshine AI: the license is set by the upstream project (https://github.com/moonshine-ai/moonshine). I believe the English models are released under the MIT license, but this has not been verified here; please see upstream for the authoritative terms.

Model licenses apply to the models only, not to this app's source code.
