package io.github.offlinestt

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.Toast
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences
import android.content.res.ColorStateList
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlin.math.abs

class DictationAccessibilityService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(Dispatchers.Main)
    private var stateJob: Job? = null

    private lateinit var wm: WindowManager
    private var bubble: FrameLayout? = null
    private var icon: ImageView? = null
    private var progress: ProgressBar? = null
    private var lp: WindowManager.LayoutParams? = null
    private var kbTop = 0
    private var kbVisible = false
    private var dragging = false
    private var rememberedNode: AccessibilityNodeInfo? = null
    private val sizeDp get() = Prefs.bubbleSizeDp(this).coerceIn(Prefs.MIN_BUBBLE_DP, Prefs.MAX_BUBBLE_DP)
    private val sizePx get() = (sizeDp * resources.displayMetrics.density).toInt()
    private var bubbleSizePx = 0
    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "bsize" || key == "bx" || key == "by") main.post { evaluateKeyboard() }
    }

    private val evaluate = Runnable { evaluateKeyboard() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        DictationController.setListener { deliver(it) }
        stateJob = scope.launch { DictationController.state.collect { renderState(it) } }
        instance = this
        Prefs.registerListener(this, prefListener)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        main.removeCallbacks(evaluate)
        main.postDelayed(evaluate, 150)
    }

    override fun onInterrupt() {}

    fun rebindListener() { DictationController.setListener { deliver(it) } }

    override fun onDestroy() {
        instance = null
        Prefs.unregisterListener(this, prefListener)
        main.removeCallbacksAndMessages(null)
        DictationController.setListener(null)
        stateJob?.cancel()
        scope.cancel()
        removeBubble()
        super.onDestroy()
    }

    private fun evaluateKeyboard() {
        var top = -1
        try {
            for (w in windows) {
                if (w.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                    val r = Rect()
                    w.getBoundsInScreen(r)
                    if (r.height() > 0) top = r.top
                }
            }
        } catch (_: Throwable) {}
        val visible = top >= 0
        val busy = DictationController.isBusy()
        if (visible && Prefs.bubbleEnabled(this)) {
            val first = !kbVisible
            kbVisible = true
            kbTop = top
            showBubble()
            if (first) Transcriber.preload(this)
        } else {
            kbVisible = false
            if (!busy) removeBubble()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showBubble() {
        val s = sizePx
        val dm = resources.displayMetrics
        val x = (Prefs.bubbleX(this) ?: (dm.widthPixels - s - (12 * dm.density).toInt()))
            .coerceIn(0, (dm.widthPixels - s).coerceAtLeast(0))
        val off = Prefs.bubbleOffset(this) ?: (8 * dm.density).toInt()
        val y = (kbTop - s - off).coerceIn(0, (dm.heightPixels - s).coerceAtLeast(0))
        if (bubble != null && bubbleSizePx != s) removeBubble()
        if (bubble == null) {
            bubbleSizePx = s
            val v = FrameLayout(this)
            v.background = ContextCompat.getDrawable(this, R.drawable.bubble_bg)?.mutate()
            val img = ImageView(this).apply {
                setImageResource(R.drawable.ic_mic)
                imageTintList = ColorStateList.valueOf(0xFFFFFFFF.toInt())
                val p = (s * 0.25f).toInt()
                setPadding(p, p, p, p)
            }
            val pb = ProgressBar(this).apply {
                isIndeterminate = true
                visibility = View.GONE
                indeterminateTintList = ColorStateList.valueOf(0xFFFFFFFF.toInt())
            }
            v.addView(img, FrameLayout.LayoutParams(s, s))
            val q = (s * 0.21f).toInt()
            v.addView(pb, FrameLayout.LayoutParams(s, s).also { })
            pb.setPadding(q, q, q, q)
            v.elevation = 6 * dm.density
            v.contentDescription = "Dictation microphone button"
            attachTouch(v)
            val params = WindowManager.LayoutParams(
                s, s, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT,
            ).apply { gravity = Gravity.TOP or Gravity.START; this.x = x; this.y = y }
            try { wm.addView(v, params) } catch (_: Throwable) { return }
            bubble = v; icon = img; progress = pb; lp = params
            renderState(DictationController.state.value)
        } else if (!dragging) {
            lp?.let { it.x = x; it.y = y; try { wm.updateViewLayout(bubble, it) } catch (_: Throwable) {} }
        }
    }

    private fun removeBubble() {
        bubble?.let { try { wm.removeView(it) } catch (_: Throwable) {} }
        bubble = null; icon = null; progress = null; lp = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachTouch(v: View) {
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0
        var moved = false; var longFired = false
        val slop = 8 * resources.displayMetrics.density
        val longPress = Runnable {
            if (!moved && DictationController.state.value is DictationState.Recording) {
                longFired = true
                DictationController.cancel()
                Toast.makeText(this, "Dictation cancelled", Toast.LENGTH_SHORT).show()
            }
        }
        v.setOnTouchListener { _, e ->
            val p = lp ?: return@setOnTouchListener false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = p.x; startY = p.y
                    moved = false; longFired = false; dragging = true
                    main.postDelayed(longPress, 600)
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (!moved && (abs(dx) > slop || abs(dy) > slop)) { moved = true; main.removeCallbacks(longPress) }
                    if (moved) {
                        val dm = resources.displayMetrics
                        p.x = (startX + dx).toInt().coerceIn(0, dm.widthPixels - sizePx)
                        p.y = (startY + dy).toInt().coerceIn(0, dm.heightPixels - sizePx)
                        try { wm.updateViewLayout(v, p) } catch (_: Throwable) {}
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    main.removeCallbacks(longPress)
                    dragging = false
                    if (moved) {
                        Prefs.setBubblePos(this, p.x, kbTop - sizePx - p.y)
                    } else if (!longFired && e.actionMasked == MotionEvent.ACTION_UP) {
                        onTap()
                    }
                }
            }
            true
        }
    }

    private fun onTap() {
        when (DictationController.state.value) {
            is DictationState.Recording -> DictationController.stop()
            is DictationState.Transcribing -> {}
            else -> {
                rememberedNode = findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                    ?.takeIf { it.isEditable }
                DictationController.start(this)
            }
        }
    }

    private fun renderState(s: DictationState) {
        val v = bubble ?: return
        val img = icon ?: return
        val pb = progress ?: return
        when (s) {
            is DictationState.Recording -> {
                v.background.setTint(0xFFD32F2F.toInt())
                pb.visibility = View.GONE; img.visibility = View.VISIBLE
                val sc = 1f + (s.level * 6f).coerceAtMost(if (sizeDp <= 48) 0.15f else 0.35f)
                v.animate().scaleX(sc).scaleY(sc).setDuration(80).start()
            }
            is DictationState.Transcribing -> {
                v.background.setTint(0xFF455A64.toInt())
                v.animate().scaleX(1f).scaleY(1f).setDuration(80).start()
                img.visibility = View.GONE; pb.visibility = View.VISIBLE
            }
            else -> {
                v.background.setTint(ContextCompat.getColor(this, R.color.accent))
                v.animate().scaleX(1f).scaleY(1f).setDuration(80).start()
                img.visibility = View.VISIBLE; pb.visibility = View.GONE
                if (s is DictationState.Error) Toast.makeText(this, s.message, Toast.LENGTH_LONG).show()
                if (!kbVisible) removeBubble()
            }
        }
    }

    private fun deliver(text: String) {
        val node = findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }
            ?: rememberedNode?.also { it.refresh() }
        val ok = node != null && try {
            TextInserter.insert(this, node, text, Prefs.insertMode(this))
        } catch (_: Throwable) { false }
        if (!ok) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("dictation", text))
            Toast.makeText(this, "Copied to clipboard", Toast.LENGTH_SHORT).show()
        }
        rememberedNode = null
    }

    companion object {
        @Volatile var instance: DictationAccessibilityService? = null
    }
}
