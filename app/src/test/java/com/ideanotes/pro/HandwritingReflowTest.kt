package com.ideanotes.pro

import com.ideanotes.pro.ui.HandwritingReflow
import org.junit.Assert.assertEquals
import org.junit.Test

class HandwritingReflowTest {
    @Test fun joinsSoftBreaksAndKeepsParagraphs() {
        assertEquals("\nTitle", HandwritingReflow.copy("\nTitle", true))
        assertEquals("First line wraps.\n\nNext paragraph", HandwritingReflow.copy(
            "First line\r\n wraps.\r\n\r\nNext\rparagraph", true))
    }

    @Test fun preservesListBoundariesAndHeadings() {
        val original = "# Plan\nThings to do:\n• Buy\nmilk\n1. Pack\n2) Walk\n- [ ] Read\n☐ Call"
        assertEquals(original.replace("Buy\nmilk", "Buy milk"), HandwritingReflow.copy(original, true))
    }

    @Test fun preservesFencesTablesAndHardBreaks() {
        val source = "Example\n~~~kt\nval a =\n  1\n~~~\n| a | b |\n| 1 | 2 |\nline  \nbreak\n> quote"
        assertEquals(source, HandwritingReflow.copy(source, true))
    }

    @Test fun switchingLayoutsKeepsCorrectionsAndPunctuation() {
        val draft = "Revised 📝\nword-\nchoice"
        assertEquals("Revised 📝 word- choice", HandwritingReflow.copy(draft, true))
        assertEquals(draft, HandwritingReflow.copy(draft, false))
        assertEquals("", HandwritingReflow.copy(" \n ", true))
    }
}
