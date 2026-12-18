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
    @Test fun emojiAndCombiningMarksStayTogether() {
        val text = "a 🌱 e\u0301"
        assertEquals(2..3, Drag.wordAt(text, 3))
        assertEquals(4, Drag.wordDrop(text, 3))
        assertEquals(5..6, Drag.wordAt(text, 6))
    }
}
