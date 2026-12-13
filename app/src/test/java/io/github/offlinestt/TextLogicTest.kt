package io.github.offlinestt

import org.junit.Assert.*
import org.junit.Test

class TextLogicTest {
    @Test fun validSelectionKept() {
        assertEquals(2 to 4, TextLogic.normalizeSelection(10, 2, 4))
    }

    @Test fun reversedSelectionIsSwapped() {
        assertEquals(2 to 4, TextLogic.normalizeSelection(10, 4, 2))
    }

    @Test fun invalidSelectionMovesToEnd() {
        assertEquals(5 to 5, TextLogic.normalizeSelection(5, -1, -1))
        assertEquals(5 to 5, TextLogic.normalizeSelection(5, 0, 9))
        assertEquals(5 to 5, TextLogic.normalizeSelection(5, 9, 2))
    }

    @Test fun spaceAddedAfterNonWhitespace() {
        assertEquals(" world", TextLogic.withLeadingSpace("hello", 5, "world"))
    }

    @Test fun noSpaceAtStartOrAfterWhitespace() {
        assertEquals("world", TextLogic.withLeadingSpace("", 0, "world"))
        assertEquals("world", TextLogic.withLeadingSpace("hello ", 6, "world"))
        assertEquals("world", TextLogic.withLeadingSpace("hello\n", 6, "world"))
        assertEquals("world", TextLogic.withLeadingSpace("hello", 0, "world"))
    }

    @Test fun noSpaceWhenSelectionBeyondText() {
        assertEquals("x", TextLogic.withLeadingSpace("ab", 5, "x"))
    }

    @Test fun replaceRangeInsertsAndReplacesSelection() {
        assertEquals("hello world", TextLogic.replaceRange("hello ", 6, 6, "world"))
        assertEquals("hello there!", TextLogic.replaceRange("hello world!", 6, 11, "there"))
        assertEquals("start middle end", TextLogic.replaceRange("start end", 5, 5, " middle"))
    }
}
