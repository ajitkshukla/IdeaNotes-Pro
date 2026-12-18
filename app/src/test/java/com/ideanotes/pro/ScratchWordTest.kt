package com.ideanotes.pro

import com.ideanotes.pro.ui.TextFormattingHelper
import org.junit.Assert.*
import org.junit.Test

class ScratchWordTest {
    private val body = "one two three\nfour"
    private fun erase(left: Float, right: Float) =
        TextFormattingHelper.eraseScribbledWord(body, 0, 13, left, right) {
            it * 10f to (it + 1) * 10f
        }?.text

    @Test fun whitespaceAndMarginsDoNotEraseNeighbors() {
        assertNull(erase(30f, 40f))
        assertNull(erase(131f, 180f))
        assertNull(erase(-40f, -5f))
        assertNull(erase(36f, 36f))
    }

    @Test fun verticalAndHorizontalScratchDeleteOnlyMostCoveredWord() {
        assertEquals("one three\nfour", erase(51f, 51f))
        assertEquals("one three\nfour", erase(28f, 82f))
        assertEquals("one two\nfour", erase(86f, 152f))
    }

    @Test fun ambiguousTargetsNeverExpandBeyondTheTouchedLine() {
        for ((text, line) in listOf("https://example.org" to 0..7, "https://example.org" to 8..18,
            "今天天气很好。明天会下雨。" to 0..12, "สวัสดี" to 0..5)) {
            assertNull(TextFormattingHelper.eraseScribbledWord(text, line.first, line.last + 1, 0f, 20f) {
                (it - line.first) * 10f to (it - line.first + 1) * 10f
            })
        }
    }

    @Test fun visualOrderCanDifferFromStringOrder() {
        val edited = TextFormattingHelper.eraseScribbledWord("אב גד", 0, 5, 2f, 19f) {
            (4 - it) * 10f to (5 - it) * 10f
        }
        assertEquals("אב", edited?.text)
    }
}
