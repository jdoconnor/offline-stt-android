package io.github.offlinestt

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    const val MODE_PASTE = "paste"
    const val MODE_SET_TEXT = "set_text"

    private fun sp(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    fun bubbleEnabled(c: Context) = sp(c).getBoolean("bubble", true)
    fun setBubbleEnabled(c: Context, v: Boolean) = sp(c).edit().putBoolean("bubble", v).apply()

    fun insertMode(c: Context) = sp(c).getString("mode", MODE_PASTE) ?: MODE_PASTE
    fun setInsertMode(c: Context, v: String) = sp(c).edit().putString("mode", v).apply()

    fun selectedModel(c: Context): String =
        sp(c).getString("model", ModelCatalog.DEFAULT.id) ?: ModelCatalog.DEFAULT.id
    fun setSelectedModel(c: Context, v: String) = sp(c).edit().putString("model", v).apply()

    fun threads(c: Context) = sp(c).getInt("threads", 4)

    /** Raw personal-dictionary text, one entry per line; see [PersonalDictionary]. */
    fun dictionary(c: Context): String = sp(c).getString("dict", "") ?: ""
    fun setDictionary(c: Context, v: String) = sp(c).edit().putString("dict", v).apply()

    const val MIN_BUBBLE_DP = 32
    const val MAX_BUBBLE_DP = 96
    const val GBOARD_BUBBLE_DP = 44
    const val DEFAULT_BUBBLE_DP = 56

    fun bubbleSizeDp(c: Context) = sp(c).getInt("bsize", DEFAULT_BUBBLE_DP)
    fun setBubbleSizeDp(c: Context, v: Int) = sp(c).edit().putInt("bsize", v).apply()

    /** Bubble x position in px from the left; null (unset, or legacy -1) means right edge. */
    fun bubbleX(c: Context): Int? = sp(c).let { if (it.contains("bx")) it.getInt("bx", -1).takeIf { v -> v >= 0 } else null }
    /** Gap in px between bubble bottom and keyboard top edge; negative = inside keyboard; null = unset. */
    fun bubbleOffset(c: Context): Int? = sp(c).let { if (it.contains("by")) it.getInt("by", 0) else null }
    fun setBubblePos(c: Context, x: Int, offset: Int) =
        sp(c).edit().putInt("bx", x).putInt("by", offset).apply()
    fun clearBubblePos(c: Context) = sp(c).edit().remove("bx").remove("by").apply()

    fun registerListener(c: Context, l: SharedPreferences.OnSharedPreferenceChangeListener) =
        sp(c).registerOnSharedPreferenceChangeListener(l)
    fun unregisterListener(c: Context, l: SharedPreferences.OnSharedPreferenceChangeListener) =
        sp(c).unregisterOnSharedPreferenceChangeListener(l)
}
