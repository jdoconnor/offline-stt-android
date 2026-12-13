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
3. Download a speech model (the recommended Parakeet v3 is about 640 MB, downloaded from GitHub releases; use Wi-Fi).
4. Tap "Enable accessibility service" and turn on "Offline Voice Typing". On Android 13+, sideloaded apps may have the toggle greyed out: open Settings > Apps > Offline Voice Typing, tap the three-dot menu and choose "Allow restricted settings", then try again.
5. Open any app, tap a text field, and use the mic button above the keyboard. Drag it to reposition (it can sit over the keyboard's own mic); long-press while recording to cancel. In Settings you can change the mic button size with a slider, and "Match Gboard voice button" sizes and places it exactly over Gboard's built-in mic ("Reset position" restores the default spot).

Use the Test area in the app to check your setup.

## Privacy

Audio never leaves the device. The only network access is the one-time model download from GitHub releases. The accessibility service is used only to detect the keyboard, show the button and insert the transcribed text. See [PRIVACY.md](PRIVACY.md) for the full policy and a list of permissions.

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

## Releasing

Pushes to `main` build and publish a signed release APK via `.github/workflows/release.yml` (unit tests run first). Release builds use R8 minification and resource shrinking. Add these repository secrets (Settings > Secrets and variables > Actions):

- `RELEASE_KEYSTORE_BASE64`: the keystore file, base64-encoded
- `RELEASE_KEYSTORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`

Generate a keystore and its base64 form:

```sh
keytool -genkeypair -v -keystore release.keystore -alias offlinestt \
  -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 release.keystore   # paste into RELEASE_KEYSTORE_BASE64 (macOS: base64 -i release.keystore)
```

**Back up the keystore and its passwords somewhere safe, and never commit them.** If you lose the key you cannot publish updates that install over existing releases. Without the secrets, the release workflow falls back to the debug key (with a warning).

## License

Apache License 2.0, see [LICENSE](LICENSE). Third-party software and model licenses and attributions (including CC-BY-4.0 attribution for NVIDIA Parakeet) are in [NOTICE.md](NOTICE.md).
