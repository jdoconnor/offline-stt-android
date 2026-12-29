package io.github.offlinestt

import org.junit.Assert.assertEquals
import org.junit.Test

class PersonalDictionaryTest {
    private fun apply(text: String, dict: String): String =
        PersonalDictionary.apply(text, PersonalDictionary.parse(dict))

    @Test
    fun parsesWordsAndGuessedSpellings() {
        val entries = PersonalDictionary.parse(
            """
            Phoebe = Phebe, Feebee
            Kubernetes

            # a comment
            Mary-Jane = Mary Jane
            """.trimIndent(),
        )
        assertEquals(
            listOf(
                DictionaryEntry("Phoebe", listOf("Phebe", "Feebee")),
                DictionaryEntry("Kubernetes", emptyList()),
                DictionaryEntry("Mary-Jane", listOf("Mary Jane")),
            ),
            entries,
        )
    }

    @Test
    fun replacesGuessedSpellings() {
        assertEquals(
            "Tell Phoebe I said hi, Phoebe said.",
            apply(
                "Tell Phebe I said hi, feebee said.",
                "Phoebe = Phebe, Feebee",
            ),
        )
    }

    @Test
    fun fixesCasingOfCorrectSpelling() {
        assertEquals(
            "phoebe met phoebe. PHOEBE!",
            apply("phoebe met phoebe. PHOEBE!", "phoebe"),
        )
        assertEquals("Phoebe left.", apply("phoebe left.", "Phoebe"))
        // A capitalized transcript of an all-lowercase word keeps its capital,
        // as at the start of a sentence.
        assertEquals(
            "Kubernetes runs it; we use kubernetes.",
            apply("Kubernetes runs it; we use kubernetes.", "kubernetes"),
        )
    }

    @Test
    fun onlyWholeWords() {
        assertEquals(
            "Phebes and aphebe stay, Phoebe goes.",
            apply("Phebes and aphebe stay, Phebe goes.", "Phoebe = Phebe"),
        )
    }

    @Test
    fun phrasesWinOverWordsInsideThem() {
        assertEquals(
            "Mary-Jane and Janet",
            apply("Mary Jane and Jane", "Mary-Jane = Mary Jane\nJanet = Jane"),
        )
    }

    @Test
    fun replacementsDoNotChain() {
        // "Phebe" becomes "Phoebe"; that result must not be re-replaced.
        assertEquals(
            "Phoebe",
            apply("Phebe", "Phoebe = Phebe\nFeebee = Phoebe"),
        )
    }

    @Test
    fun firstEntryClaimsASpelling() {
        val entries = PersonalDictionary.parse("Phoebe = Phebe\nFeebee = Phebe, Phoebe")
        assertEquals(
            listOf(
                DictionaryEntry("Phoebe", listOf("Phebe")),
                DictionaryEntry("Feebee", emptyList()),
            ),
            entries,
        )
    }

    @Test
    fun duplicateWordsMerge() {
        val entries = PersonalDictionary.parse("Phoebe = Phebe\nphoebe = Feebee")
        assertEquals(
            listOf(DictionaryEntry("Phoebe", listOf("Phebe", "Feebee"))),
            entries,
        )
    }

    @Test
    fun punctuationAroundMatchesIsKept() {
        assertEquals(
            "\"Phoebe,\" she said (to Phoebe).",
            apply("\"Phebe,\" she said (to phebe).", "Phoebe = Phebe"),
        )
    }

    @Test
    fun hotwordsOnlyIncludeEncodableWords() {
        val entries = PersonalDictionary.parse(
            """
            Phoebe = Phebe
            O'Connor
            Mary-Jane
            example.com
            C++
            AT&T
            Room 101
            """.trimIndent(),
        )
        assertEquals("Phoebe\nO'Connor\nMary-Jane\nexample.com", PersonalDictionary.hotwords(entries))
    }

    @Test
    fun emptyDictionaryChangesNothing() {
        assertEquals("Phebe", apply("Phebe", ""))
        assertEquals("", PersonalDictionary.hotwords(emptyList()))
    }
}
