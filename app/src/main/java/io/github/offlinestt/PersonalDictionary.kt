package io.github.offlinestt

/**
 * A small user dictionary of words the recognizer should get right, e.g. names.
 *
 * One entry per line, in the form:
 *
 *     Phoebe = Phebe, Feebee
 *     Kubernetes
 *
 * The word on the left is the correct spelling. Spellings after "=" are ones
 * the recognizer tends to guess; when they appear in a transcript they are
 * replaced with the correct spelling. The correct spelling also fixes its own
 * casing ("phoebe" becomes "Phoebe").
 *
 * With a Parakeet model the correct spellings are additionally passed to
 * sherpa-onnx as hotwords, biasing decoding toward them so the guessed
 * spellings occur less often in the first place. Moonshine has no hotword
 * support, so there only the replacements apply.
 *
 * Pure Kotlin with no Android dependencies so it can be unit tested on the JVM.
 */
data class DictionaryEntry(val word: String, val aliases: List<String>)

object PersonalDictionary {
    /** Hotword biasing degrades with very long lists; this is a small dictionary. */
    const val MAX_ENTRIES = 200

    fun parse(text: String): List<DictionaryEntry> {
        val entries = ArrayList<DictionaryEntry>()
        val byWord = HashMap<String, Int>()
        // Every spelling (correct or guessed) is claimed by the first entry
        // that mentions it, so replacements can never chain or conflict.
        val claimed = HashSet<String>()
        for (rawLine in text.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val word = line.substringBefore('=').trim()
            if (word.isEmpty()) continue
            val wordKey = normalize(word)
            val aliases = if ('=' in line) {
                line.substringAfter('=').split(',')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() && normalize(it) != wordKey }
            } else {
                emptyList()
            }
            val existing = byWord[wordKey]
            if (existing != null) {
                // Same word listed again: merge in any new guessed spellings.
                val merged = entries[existing].aliases.toMutableList()
                for (alias in aliases) {
                    if (claimed.add(normalize(alias))) merged.add(alias)
                }
                entries[existing] = entries[existing].copy(aliases = merged)
                continue
            }
            if (entries.size >= MAX_ENTRIES) break
            if (!claimed.add(wordKey)) continue // already a guessed spelling above
            val kept = aliases.filter { claimed.add(normalize(it)) }
            byWord[wordKey] = entries.size
            entries.add(DictionaryEntry(word, kept))
        }
        return entries
    }

    /**
     * The correct spellings that can be passed to sherpa-onnx as hotwords, one
     * per line. Only letters (plus internal apostrophes, hyphens and dots, as
     * in O'Connor, Mary-Jane, example.com) encode into the Parakeet BPE
     * vocabulary; a single unencodable hotword makes sherpa-onnx drop the
     * whole set, so anything else (digits, "+", "&", ...) is left to the
     * replacement pass only.
     */
    fun hotwords(entries: List<DictionaryEntry>): String =
        entries.map { it.word }.filter { isHotwordSafe(it) }.joinToString("\n")

    private val hotwordToken = Regex("""\p{L}(?:[\p{L}'’.-]*\p{L})?""")

    private fun isHotwordSafe(word: String): Boolean =
        word.split(' ').all { it.isNotEmpty() && hotwordToken.matches(it) }

    /** Replaces guessed spellings (and wrongly-cased correct ones) in [text]. */
    fun apply(text: String, entries: List<DictionaryEntry>): String {
        if (text.isEmpty() || entries.isEmpty()) return text
        val replacement = HashMap<String, String>()
        for (entry in entries) {
            replacement[normalize(entry.word)] = entry.word
            for (alias in entry.aliases) replacement[normalize(alias)] = entry.word
        }
        // Longest first so a phrase wins over a word inside it. One regex pass,
        // so a replacement is never itself re-replaced.
        val alternatives = replacement.keys.sortedByDescending { it.length }
            .joinToString("|") { alias ->
                alias.split(" ").joinToString("""\s+""") { Regex.escape(it) }
            }
        val pattern = Regex(
            """(?<![\p{L}\p{N}])(?:$alternatives)(?![\p{L}\p{N}])""",
            RegexOption.IGNORE_CASE,
        )
        return pattern.replace(text) { match ->
            val word = replacement.getValue(normalize(match.value))
            when {
                // Shouted context: "PHOEBE" stays shouted.
                match.value.any { it.isLetter() } &&
                    match.value.none { it.isLowerCase() } &&
                    word.any { it.isLowerCase() } -> word.uppercase()
                // Sentence start for an all-lowercase word: "Kubernetes" -> "Kubernetes".
                match.value.first().isUpperCase() &&
                    word.all { !it.isLetter() || it.isLowerCase() } ->
                    word.replaceFirstChar { it.uppercaseChar() }
                else -> word
            }
        }
    }

    private fun normalize(s: String): String =
        s.trim().replace(Regex("""\s+"""), " ").lowercase()
}
