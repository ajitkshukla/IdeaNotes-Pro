package com.ideanotes.pro

import com.ideanotes.pro.ui.TextDragReorderHelper as Drag
import org.junit.Assert.*
import org.junit.Test

class DirectWordDragTest {
    @Test fun penInsideWordMovesWholeWordWithoutSplittingItsNeighbor() {
        val text = "one two three"
        val word = requireNotNull(Drag.wordAt(text, 5))
        assertEquals(4..6, word)
        assertEquals("one three two", Drag.moveSelectedRange(text, word.first, word.last + 1, Drag.wordDrop(text, 12)).text)
        assertEquals("two one three", Drag.moveSelectedRange(text, word.first, word.last + 1, Drag.wordDrop(text, 1)).text)
    }
    @Test fun whitespaceAndInvalidPositionsDoNotStartWordDrag() {
        assertNull(Drag.wordAt("a b", 1))
        assertNull(Drag.wordAt("a", -1))
        assertNull(Drag.wordAt("a", 1))
        assertNull(Drag.wordAt("", 0))
        assertNull(Drag.wordAt("one\ntwo", 3))
    }
    @Test fun wrappedOrUnsegmentedTextRequiresExplicitSelection() {
        assertNull(Drag.wordAt("https://example.org", 2, 0, 8))
        assertNull(Drag.wordAt("https://example.org", 10, 8, 19))
        assertNull(Drag.wordAt("今天天气很好。明天会下雨。", 2))
        assertEquals(4..6, Drag.wordAt("one two three", 5, 4, 7))
    }
    @Test fun emojiAndCombiningMarksStayTogether() {
        val text = "a 🌱 e\u0301"
        assertEquals(2..3, Drag.wordAt(text, 3))
        assertEquals(4, Drag.wordDrop(text, 3))
        assertEquals(5..6, Drag.wordAt(text, 6))
    }
}
