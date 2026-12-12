package io.github.offlinestt

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityNodeInfo

object TextInserter {
    private val main = Handler(Looper.getMainLooper())

    /** Returns true if the text was inserted (or at least left on the clipboard is NOT counted). */
    fun insert(c: Context, node: AccessibilityNodeInfo, text: String, mode: String): Boolean {
        node.refresh()
        val (cur, selStart, selEnd) = currentText(node)
        val needSpace = selStart > 0 && cur.length >= selStart && !cur[selStart - 1].isWhitespace()
        val out = if (needSpace) " $text" else text
        if (mode == Prefs.MODE_SET_TEXT && !node.isPassword) {
            if (setText(node, cur, selStart, selEnd, out)) return true
        }
        return paste(c, node, out)
    }

    private fun currentText(n: AccessibilityNodeInfo): Triple<String, Int, Int> {
        val t = if (n.isShowingHintText) "" else (n.text?.toString() ?: "")
        var s = n.textSelectionStart
        var e = n.textSelectionEnd
        if (s < 0 || e < 0 || s > t.length || e > t.length) { s = t.length; e = t.length }
        if (s > e) { val x = s; s = e; e = x }
        return Triple(t, s, e)
    }

    private fun setText(n: AccessibilityNodeInfo, cur: String, s: Int, e: Int, ins: String): Boolean {
        val newText = cur.substring(0, s) + ins + cur.substring(e)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, newText)
        }
        if (!n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return false
        val pos = s + ins.length
        val sel = Bundle().apply {
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, pos)
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, pos)
        }
        n.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, sel)
        return true
    }

    private fun paste(c: Context, n: AccessibilityNodeInfo, text: String): Boolean {
        val cm = c.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val old: ClipData? = try { cm.primaryClip } catch (_: Throwable) { null }
        cm.setPrimaryClip(ClipData.newPlainText("dictation", text))
        val ok = n.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        if (ok) {
            if (old != null) main.postDelayed({ try { cm.setPrimaryClip(old) } catch (_: Throwable) {} }, 500)
        }
        return ok
    }
}
