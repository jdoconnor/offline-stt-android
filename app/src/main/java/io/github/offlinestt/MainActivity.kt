package io.github.offlinestt

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private lateinit var micStatus: TextView
    private lateinit var notifStatus: TextView
    private lateinit var accStatus: TextView
    private lateinit var micBtn: Button
    private lateinit var notifBtn: Button
    private lateinit var modelList: LinearLayout
    private lateinit var testBtn: Button
    private lateinit var testResult: TextView

    private val micLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }
    private val notifLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        micStatus = findViewById(R.id.micStatus)
        notifStatus = findViewById(R.id.notifStatus)
        accStatus = findViewById(R.id.accStatus)
        micBtn = findViewById(R.id.micBtn)
        notifBtn = findViewById(R.id.notifBtn)
        modelList = findViewById(R.id.modelList)
        testBtn = findViewById(R.id.testBtn)
        testResult = findViewById(R.id.testResult)

        micBtn.setOnClickListener { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }
        notifBtn.setOnClickListener {
            if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        findViewById<Button>(R.id.privacyBtn).setOnClickListener {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(getString(R.string.privacy_url))))
            } catch (_: android.content.ActivityNotFoundException) {}
        }
        findViewById<Button>(R.id.accBtn).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        if (Build.VERSION.SDK_INT < 33) findViewById<View>(R.id.notifRow).visibility = View.GONE

        val sw = findViewById<com.google.android.material.materialswitch.MaterialSwitch>(R.id.bubbleSwitch)
        sw.isChecked = Prefs.bubbleEnabled(this)
        sw.setOnCheckedChangeListener { _, c -> Prefs.setBubbleEnabled(this, c) }

        val sizeLabel = findViewById<TextView>(R.id.bubbleSizeLabel)
        val slider = findViewById<com.google.android.material.slider.Slider>(R.id.bubbleSizeSlider)
        fun setSizeUi(dp: Int) { slider.value = dp.toFloat(); sizeLabel.text = "Mic button size: $dp dp" }
        val initDp = (Prefs.bubbleSizeDp(this).coerceIn(Prefs.MIN_BUBBLE_DP, Prefs.MAX_BUBBLE_DP) / 2) * 2
        setSizeUi(initDp)
        slider.addOnChangeListener { _, v, fromUser ->
            val dp = v.toInt()
            sizeLabel.text = "Mic button size: $dp dp"
            if (fromUser) Prefs.setBubbleSizeDp(this, dp)
        }
        findViewById<Button>(R.id.gboardPresetBtn).setOnClickListener {
            val dm = resources.displayMetrics
            val size = Prefs.GBOARD_BUBBLE_DP
            val sizePx = (size * dm.density).toInt()
            val toolbarPx = (48 * dm.density).toInt()
            val x = (dm.widthPixels - sizePx - (4 * dm.density).toInt()).coerceAtLeast(0)
            val off = -sizePx - (toolbarPx - sizePx) / 2
            Prefs.setBubbleSizeDp(this, size)
            Prefs.setBubblePos(this, x, off)
            setSizeUi(size)
        }
        findViewById<Button>(R.id.resetPosBtn).setOnClickListener { Prefs.clearBubblePos(this) }

        val group = findViewById<RadioGroup>(R.id.modeGroup)
        group.check(if (Prefs.insertMode(this) == Prefs.MODE_SET_TEXT) R.id.modeSet else R.id.modePaste)
        group.setOnCheckedChangeListener { _, id ->
            Prefs.setInsertMode(this, if (id == R.id.modeSet) Prefs.MODE_SET_TEXT else Prefs.MODE_PASTE)
        }

        testBtn.setOnClickListener {
            when (DictationController.state.value) {
                is DictationState.Recording -> DictationController.stop()
                is DictationState.Idle, is DictationState.Error -> DictationController.start(this)
                else -> {}
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { ModelManager.state.collect { renderModels() } }
                launch { ModelManager.installedVersion.collect { renderModels() } }
                launch { DictationController.state.collect { renderTest(it) } }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        DictationController.setListener { runOnUiThread { testResult.text = it } }
    }

    override fun onStop() {
        // The accessibility service re-registers its own listener when the bubble is used.
        super.onStop()
        DictationAccessibilityService.instance?.let { DictationController.setListener(null); it.rebindListener() }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun renderTest(s: DictationState) {
        testBtn.text = when (s) {
            is DictationState.Recording -> "Recording... tap to stop"
            is DictationState.Transcribing -> "Transcribing..."
            else -> "Tap to record"
        }
        testBtn.isEnabled = s !is DictationState.Transcribing
        if (s is DictationState.Error) testResult.text = s.message
    }

    private fun refresh() {
        val mic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        micStatus.text = "Microphone: " + if (mic) "granted" else "not granted"
        micBtn.visibility = if (mic) View.GONE else View.VISIBLE
        val notif = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        notifStatus.text = "Notifications: " + if (notif) "granted" else "not granted"
        notifBtn.visibility = if (notif) View.GONE else View.VISIBLE
        accStatus.text = "Accessibility service: " + if (accessibilityEnabled()) "enabled" else "disabled"
        renderModels()
    }

    private fun accessibilityEnabled(): Boolean {
        val s = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val me = "$packageName/${DictationAccessibilityService::class.java.name}"
        val meShort = "$packageName/.DictationAccessibilityService"
        return s.split(':').any { it.equals(me, true) || it.equals(meShort, true) }
    }

    private fun renderModels() {
        modelList.removeAllViews()
        val dl = ModelManager.state.value
        val selected = Prefs.selectedModel(this)
        for (m in ModelCatalog.models) {
            val row = LayoutInflater.from(this).inflate(R.layout.item_model, modelList, false)
            val installed = ModelManager.isInstalled(this, m)
            val radio = row.findViewById<RadioButton>(R.id.radio)
            radio.isChecked = m.id == selected
            radio.text = m.title
            radio.setOnClickListener { Prefs.setSelectedModel(this, m.id); Transcriber.unload(); renderModels() }
            val running = dl is DownloadState.Running && dl.modelId == m.id
            val failed = dl as? DownloadState.Failed
            row.findViewById<TextView>(R.id.desc).text =
                "${m.description} (~${m.sizeMb} MB) " + when {
                    installed -> "Installed."
                    running -> "Downloading..."
                    failed != null && failed.modelId == m.id -> "Failed: ${failed.message}"
                    else -> "Not installed."
                }
            val pb = row.findViewById<ProgressBar>(R.id.progress)
            pb.visibility = if (running) View.VISIBLE else View.GONE
            if (running) {
                val r = dl as DownloadState.Running
                pb.max = 1000
                pb.progress = if (r.total > 0) (r.bytes * 1000 / r.total).toInt().coerceIn(0, 1000) else 0
            }
            val dlBtn = row.findViewById<Button>(R.id.downloadBtn)
            val cancelBtn = row.findViewById<Button>(R.id.cancelBtn)
            val delBtn = row.findViewById<Button>(R.id.deleteBtn)
            val anyRunning = dl is DownloadState.Running
            dlBtn.visibility = if (!installed && !running) View.VISIBLE else View.GONE
            dlBtn.isEnabled = !anyRunning
            cancelBtn.visibility = if (running) View.VISIBLE else View.GONE
            delBtn.visibility = if (installed) View.VISIBLE else View.GONE
            dlBtn.setOnClickListener { ModelManager.clearFailure(); ModelDownloadService.start(this, m) }
            cancelBtn.setOnClickListener { ModelDownloadService.cancel(this) }
            delBtn.setOnClickListener { ModelManager.delete(this, m); renderModels() }
            modelList.addView(row)
        }
    }
}
