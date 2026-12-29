# Offline Voice Typing

A floating microphone button for Android that appears whenever the soft keyboard opens. Tap it, speak, tap again, and the transcription is typed into the focused text field. Speech recognition runs entirely on the device using [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx), so it works with no internet connection once a model is downloaded.

## Getting the APK

- **From CI:** open the latest run of the "Build APK" workflow in the Actions tab and download the `offline-voice-typing-apk` artifact.
- **Build locally:**
  ```sh
  scripts/fetch-sherpa-onnx.sh   # downloads the sherpa-onnx AAR into app/libs/
  ./gradlew assembleDebug        # APK in app/build/outputs/apk/debug/
  ```

Debug builds use a committed debug keystore, so APKs from different builds can update each other.

## Setup on the phone

1. Install the APK.
2. Open the app and grant the microphone permission (and notifications on Android 13+).
3. Download a speech model (the recommended Parakeet v3 is about 640 MB; use Wi-Fi).
4. Tap "Enable accessibility service" and turn on "Offline Voice Typing". On Android 13+, sideloaded apps may have the toggle greyed out: open Settings > Apps > Offline Voice Typing, tap the three-dot menu and choose "Allow restricted settings", then try again.
5. Open any app, tap a text field, and use the mic button above the keyboard. Drag it to reposition (it can sit over the keyboard's own mic); long-press while recording to cancel. In Settings you can change the mic button size with a slider, and "Match Gboard voice button" sizes and places it exactly over Gboard's built-in mic ("Reset position" restores the default spot).

Use the Test area in the app to check your setup.

## Personal dictionary

Names and other words the recognizer keeps misspelling can go in the personal dictionary in the app, one per line. After `=` list the spellings it tends to guess instead:

```
Phoebe = Phebe, Feebee
Kubernetes
```

Guessed spellings in a transcript are replaced with the correct one, and the correct spelling's own casing is fixed too. With a Parakeet model the words also bias recognition itself (sherpa-onnx hotwords, which switches decoding to beam search while the dictionary is non-empty), so the guessed spellings should occur less often in the first place. Moonshine cannot bias recognition, so there only the replacements apply. Parakeet downloads from before December 2026 lack the `bpe.vocab` file biasing needs; the app says so under the dictionary, and re-downloading the model fixes it. Changes save as you type. If two entries claim the same spelling, the first one wins.

## Privacy

Audio never leaves the device. The only network access is the one-time model download from GitHub releases. The accessibility service is used only to detect the keyboard, show the button and insert the transcribed text.

## Models

| Model | Languages | Size |
|---|---|---|
| Parakeet TDT 0.6B v3 (default) | 25 European languages | ~640 MB |
| Parakeet TDT 0.6B v2 | English | ~630 MB |
| Moonshine Base | English | small |
| Moonshine Tiny | English | tiny, fastest |

Models are unloaded from memory after 5 minutes of inactivity.

## Limitations

- Text insertion goes through accessibility actions; some apps, custom editors and WebViews handle paste or set-text poorly. Try the other insertion mode in settings. If insertion fails the text is left on the clipboard.
- The large Parakeet models need a lot of RAM (around 1.5 GB while loaded); use Moonshine on low-memory devices.
- Recordings are capped at 5 minutes; long audio is split into chunks of up to about 28 seconds.
- Only arm64-v8a devices are supported.
