package com.ideanotes.pro

import com.ideanotes.pro.ui.TextDragReorderHelper as Drag
import org.junit.Assert.*
import org.junit.Test

class CalculationDragTest {
    @Test fun dragFromEveryTermKeepsCalculationTogether() {
        for (expression in listOf("4 + 4 = 8", "4+4 = 8", "4+4=8", "4 + 4", "sqrt(16) + 4 = 8",
            "-4.1 × 2 = -8.2", "1 / 10000000 = 1.00000e-07")) {
            val body = "one $expression two"
            for (index in expression.indices) {
                val selected = requireNotNull(Drag.dragRangeAt(body, 4 + index, 0, body.length))
                assertEquals(expression, body.substring(selected))
                val moved = Drag.moveSelectedRange(body, selected.first, selected.last + 1, body.length)
                assertEquals("one two $expression", moved.text)
            }
        }
    }

    @Test fun preserveSoftWrapButNeverCrossParagraphOrSecondCalculation() {
        val text = "start\n4 + 4 = 8 5+5 = 10\nend"
        assertEquals(6..14, Drag.dragRangeAt(text, 10, 9, 11))
        assertEquals(16..23, Drag.dragRangeAt(text, 21, 16, 24))
        assertEquals(0..4, Drag.dragRangeAt(text, 2, 0, 5))
        assertEquals(25..27, Drag.dragRangeAt(text, 26, 25, 28))
    }

    @Test fun dropNearEquationSnapsOutsideItAndScratchStillSelectsOneToken() {
        val body = "one 4 + 4 = 8 two"
        assertEquals(4, Drag.wordDrop(body, 6))
        assertEquals(13, Drag.wordDrop(body, 11))
        assertEquals(4..4, Drag.wordAt(body, 4))
        assertEquals(14..16, Drag.dragRangeAt(body, 15, 0, body.length))
    }

    @Test fun ordinaryTokensStaySeparate() {
        val body = "abc xyz 13 14"
        assertEquals(8..9, Drag.dragRangeAt(body, 8, 0, body.length))
        assertNull(Drag.dragRangeAt(body, 10, 0, body.length))
        assertNull(Drag.dragRangeAt("https://example.org", 2, 0, 8))
        assertNull(Drag.dragRangeAt("今天天气很好。明天会下雨。", 2, 0, 13))
    }
}
