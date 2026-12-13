package io.github.offlinestt

/** Pure text-insertion helpers, kept free of Android classes so they can be unit tested. */
object TextLogic {
    /** Clamps an invalid selection to the end of the text and orders start <= end. */
    fun normalizeSelection(length: Int, start: Int, end: Int): Pair<Int, Int> {
        var s = start
        var e = end
        if (s < 0 || e < 0 || s > length || e > length) { s = length; e = length }
        if (s > e) { val x = s; s = e; e = x }
        return s to e
    }

    /** Prepends a space when the character before the cursor is not whitespace. */
    fun withLeadingSpace(cur: String, selStart: Int, text: String): String {
        val needSpace = selStart > 0 && cur.length >= selStart && !cur[selStart - 1].isWhitespace()
        return if (needSpace) " $text" else text
    }

    fun replaceRange(cur: String, s: Int, e: Int, ins: String): String =
        cur.substring(0, s) + ins + cur.substring(e)
}
