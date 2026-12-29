package io.github.offlinestt

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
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
    private lateinit var dictionaryStatus: TextView

    private val micLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }
    private val notifLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Edge-to-edge (enforced at targetSdk 35): the window no longer
        // resizes for the keyboard, so apply system-bar and IME insets as
        // padding on the scroll view ourselves. Without this the keyboard
        // covers whatever is being typed near the bottom, like the
        // personal dictionary.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)
        val root = findViewById<ScrollView>(R.id.rootScroll)
        val dictionaryInput = findViewById<EditText>(R.id.dictionaryInput)
        fun scrollDictionaryIntoView() {
            root.post {
                val rect = Rect()
                dictionaryInput.getDrawingRect(rect)
                root.offsetDescendantRectToMyCoords(dictionaryInput, rect)
                val margin = (16 * resources.displayMetrics.density).toInt()
                val target = rect.bottom + margin - (root.height - root.paddingBottom)
                if (target > root.scrollY) root.smoothScrollTo(0, target)
            }
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            if (ime.bottom > 0 && dictionaryInput.hasFocus()) scrollDictionaryIntoView()
            insets
        }
        dictionaryInput.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) scrollDictionaryIntoView()
        }
        micStatus = findViewById(R.id.micStatus)
        notifStatus = findViewById(R.id.notifStatus)
        accStatus = findViewById(R.id.accStatus)
        micBtn = findViewById(R.id.micBtn)
        notifBtn = findViewById(R.id.notifBtn)
        modelList = findViewById(R.id.modelList)
        testBtn = findViewById(R.id.testBtn)
        testResult = findViewById(R.id.testResult)
        dictionaryStatus = findViewById(R.id.dictionaryStatus)

        micBtn.setOnClickListener { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }
        notifBtn.setOnClickListener {
            if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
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

        dictionaryInput.setText(Prefs.dictionary(this))
        // Saved as you type; the transcriber picks edits up on its next run.
        dictionaryInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                Prefs.setDictionary(this@MainActivity, s?.toString() ?: "")
                updateDictionaryStatus()
                // The field grows as lines are added; keep its bottom
                // above the keyboard.
                if (dictionaryInput.hasFocus()) scrollDictionaryIntoView()
            }
        })
        updateDictionaryStatus()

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

    private fun updateDictionaryStatus() {
        val entries = PersonalDictionary.parse(Prefs.dictionary(this))
        if (entries.isEmpty()) {
            dictionaryStatus.text = "No words yet. Changes save automatically."
            return
        }
        val words = if (entries.size == 1) "1 word" else "${entries.size} words"
        val model = ModelManager.installedSelected(this)
        dictionaryStatus.text = "$words saved. " + when {
            model == null -> "Changes save automatically."
            model.kind == Kind.MOONSHINE ->
                "Spelling corrections apply; Moonshine can't bias recognition, Parakeet can."
            !ModelManager.hasBpeVocab(this, model) ->
                "Spelling corrections apply. Re-download the model to also bias " +
                    "recognition — your copy is missing bpe.vocab."
            PersonalDictionary.hotwords(entries).isEmpty() ->
                "Spelling corrections apply; none of these words can bias " +
                    "recognition (only letters, apostrophes and hyphens can)."
            else -> "Biasing recognition and correcting spellings."
        }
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
        updateDictionaryStatus()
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
        // Which model is in use decides whether dictionary biasing can work.
        updateDictionaryStatus()
    }
}
