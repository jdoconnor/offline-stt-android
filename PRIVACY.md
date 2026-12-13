# Privacy Policy

Offline Voice Typing runs speech recognition entirely on your device.

## Summary

- Your audio and the text it is transcribed into never leave your device.
- No analytics, advertising, crash reporting or tracking of any kind.
- No accounts or sign-in.
- The only network use is a one-time download of the speech model you choose, from GitHub releases (`https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/...`). Your device makes a normal HTTPS request to GitHub, which GitHub may log as it does for any download. The app sends no personal data with it.
- No audio or transcript is saved. Audio is kept in memory only while you record and while it is being transcribed, then discarded. Transcribed text is not logged or stored by the app.

## Permissions and why they are needed

| Permission | Why |
|---|---|
| `RECORD_AUDIO` | To capture your speech when you tap the mic button. Recording only happens while you have started a dictation (maximum 5 minutes). |
| `INTERNET` | Only to download a speech model once. Not used during dictation. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE` | Keeps recording running reliably, with a visible notification, while you dictate into another app. |
| `FOREGROUND_SERVICE_DATA_SYNC` | Keeps the large model download running with a progress notification. |
| `POST_NOTIFICATIONS` | Shows the recording and download notifications (Android 13+). |
| Accessibility service | Detects when the keyboard is open so the mic button can be shown, finds the focused text field, reads that field's current text and cursor position only to insert the transcription in the right place, and performs the insert (paste or set-text). Window content is not stored or transmitted. |

## Clipboard

To insert text, the app temporarily places the transcription on the clipboard and triggers a paste, then restores your previous clipboard content shortly afterwards. If insertion into the field fails, the transcribed text is left on the clipboard (and a "Copied to clipboard" message is shown) so you can paste it yourself. The clipboard is local to your device; the app does not read it for any other purpose or send it anywhere.

## Data on your device

The app stores your settings (selected model, button size and position, insertion mode) and the downloaded model files in its private app storage. Uninstalling the app or using "Delete" on a model removes them. Auto-backup is disabled.

## Contact

Questions or concerns: please open an issue at https://github.com/jdoconnor/offline-stt-android/issues.
