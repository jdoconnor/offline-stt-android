package io.github.offlinestt

import android.content.Context
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed class DictationState {
    object Idle : DictationState()
    data class Recording(val level: Float = 0f) : DictationState()
    object Transcribing : DictationState()
    data class Error(val message: String) : DictationState()
}

object DictationController {
    private val main = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow<DictationState>(DictationState.Idle)
    val state: StateFlow<DictationState> = _state.asStateFlow()

    private lateinit var app: Context
    private var recorder: AudioRecorder? = null
    private var listener: ((String) -> Unit)? = null
    private var serviceUsed = false
    private var pendingStart = false

    fun setListener(l: ((String) -> Unit)?) { listener = l }

    fun isBusy() = _state.value is DictationState.Recording || _state.value is DictationState.Transcribing

    /** Must be called from the main thread. */
    fun start(c: Context) {
        if (isBusy() || pendingStart) return
        app = c.applicationContext
        if (ModelManager.installedSelected(app) == null) {
            fail("No model installed. Open the app and download one.")
            return
        }
        if (androidx.core.content.ContextCompat.checkSelfPermission(app, android.Manifest.permission.RECORD_AUDIO)
            != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            fail("Microphone permission missing. Open the app to grant it.")
            return
        }
        Transcriber.preload(app)
        pendingStart = true
        try {
            RecordingService.start(app)
            serviceUsed = true
            // Safety net: if the service never reports in, record directly.
            main.postDelayed({ if (pendingStart) { serviceUsed = false; beginRecording() } }, 1500)
        } catch (t: Throwable) {
            serviceUsed = false
            beginRecording()
        }
    }

    fun onServiceReady() { main.post { if (pendingStart) beginRecording() } }
    fun onServiceFailed() { main.post { serviceUsed = false; if (pendingStart) beginRecording() } }

    private fun beginRecording() {
        pendingStart = false
        val r = AudioRecorder(
            onLevel = { lvl -> main.post { if (_state.value is DictationState.Recording) _state.value = DictationState.Recording(lvl) } },
            onAutoStop = { main.post { stop() } },
        )
        if (!r.start()) {
            stopService()
            fail("Could not start the microphone.")
            return
        }
        recorder = r
        _state.value = DictationState.Recording()
    }

    private fun stopService() {
        if (serviceUsed) { RecordingService.stop(app); serviceUsed = false }
    }

    fun stop() {
        val r = recorder ?: return
        recorder = null
        val samples = r.stop()
        stopService()
        if (samples.size < 16000 / 5) { _state.value = DictationState.Idle; return }
        _state.value = DictationState.Transcribing
        Transcriber.transcribe(app, samples) { res ->
            res.onSuccess { text ->
                _state.value = DictationState.Idle
                if (text.isNotBlank()) listener?.invoke(text)
            }.onFailure { fail(it.message ?: "Transcription failed") }
        }
    }

    fun cancel() {
        pendingStart = false
        recorder?.stop()
        recorder = null
        if (::app.isInitialized) stopService()
        _state.value = DictationState.Idle
    }

    private fun fail(msg: String) {
        _state.value = DictationState.Error(msg)
        main.postDelayed({ if (_state.value is DictationState.Error) _state.value = DictationState.Idle }, 4000)
    }
}
