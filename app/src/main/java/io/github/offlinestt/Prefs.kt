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

    /** Bubble x position in px from the left; -1 means right edge. */
    fun bubbleX(c: Context) = sp(c).getInt("bx", -1)
    /** Offset in px above keyboard top edge. */
    fun bubbleOffset(c: Context) = sp(c).getInt("by", -1)
    fun setBubblePos(c: Context, x: Int, offset: Int) =
        sp(c).edit().putInt("bx", x).putInt("by", offset).apply()
}
