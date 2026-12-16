package com.ideanotes.pro

import com.ideanotes.pro.pdf.pdfNoteText
import com.ideanotes.pro.pdf.pdfPageTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PdfEditorInputTest {
    @Test
    fun pagePickerAcceptsEveryPageIncludingLongDocuments() {
        assertEquals(0, pdfPageTarget("1", 1))
        assertEquals(99_999, pdfPageTarget(" 100000 ", 100_000))
    }

    @Test
    fun invalidInputNeverMovesTheReader() {
        for (text in listOf("", " ", "-2", "0", "3.0", "1a", "11", "2147483648")) {
            assertNull(text, pdfPageTarget(text, 10))
        }
    }

    @Test
    fun blankAnnotationCannotBeSavedAsAnImplicitDeletion() {
        assertNull(pdfNoteText("  \n\t"))
        assertEquals("one\ntwo", pdfNoteText(" one\ntwo "))
    }
}
