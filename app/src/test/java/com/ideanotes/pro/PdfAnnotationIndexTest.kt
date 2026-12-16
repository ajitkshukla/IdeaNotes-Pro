package com.ideanotes.pro

import com.ideanotes.pro.pdf.PdfAnnotationEntry
import com.ideanotes.pro.pdf.PdfDocumentAnnotations
import com.ideanotes.pro.pdf.PdfPageAnnotationEngine
import com.ideanotes.pro.pdf.PdfPageBookmark
import com.ideanotes.pro.pdf.PdfPageStroke
import com.ideanotes.pro.pdf.PdfStickyNote
import com.ideanotes.pro.pdf.annotationIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfAnnotationIndexTest {
    private val mark = PdfPageStroke("ink", 2, emptyList(), 0L, 0.01f)
    private val note = PdfStickyNote("pin", 2, 0.1f, 0.2f, "First note")
    private val document = PdfDocumentAnnotations(
        strokesByPage = mapOf(
            499 to listOf(mark.copy(pageIndex = 499)),
            2 to listOf(mark, mark.copy(id = "highlight", isHighlighter = true)),
            7 to emptyList()
        ),
        stickyNotesByPage = mapOf(
            2 to listOf(note, note.copy(id = "typed", isInlineBox = true,
                text = "Intro ".repeat(40) + "Newton’s\n  law " + "continued ".repeat(30))),
            0 to listOf(note.copy(pageIndex = 0, text = "Summary")),
            510 to listOf(note.copy(pageIndex = 510))
        ),
        bookmarks = listOf(PdfPageBookmark(4))
    )

    @Test
    fun onlyAnnotatedPagesInDocumentOrderWithDistinctCounts() {
        assertEquals(
            listOf(
                PdfAnnotationEntry(0, 0, 0, 1, "Summary"),
                PdfAnnotationEntry(2, 1, 1, 2, "First note"),
                PdfAnnotationEntry(499, 1, 0, 0, null)
            ),
            document.annotationIndex(500, "  ")
        )
    }

    @Test
    fun findsInlineTextAcrossLineBreaksAndShowsMatchedContext() {
        val hit = document.annotationIndex(500, " NEWTON’S law ").single()
        assertEquals(2, hit.pageIndex)
        val preview = requireNotNull(hit.snippet)
        assertTrue(preview.contains("Newton’s law"))
        assertTrue(preview.length <= 120)
        assertTrue(document.annotationIndex(500, "absent").isEmpty())
    }

    @Test
    fun pageNumbersAreOneBasedAndIncludeInkOnlyPages() {
        assertEquals(499, document.annotationIndex(500, "500").single().pageIndex)
        assertTrue(document.annotationIndex(500, "499").isEmpty())
    }

    @Test
    fun annotationChangesAndUndoRefreshIndexWithoutChangingOldSnapshot() {
        val engine = PdfPageAnnotationEngine()
        engine.addOrUpdateStickyNote(note)
        val before = engine.snapshot()
        engine.deleteStickyNote(2, note.id)
        assertTrue(engine.snapshot().annotationIndex(500, "").isEmpty())
        assertTrue(engine.undo())
        assertEquals(before.annotationIndex(500, ""), engine.snapshot().annotationIndex(500, ""))
        assertEquals(2, before.annotationIndex(500, "first").single().pageIndex)
    }
}
