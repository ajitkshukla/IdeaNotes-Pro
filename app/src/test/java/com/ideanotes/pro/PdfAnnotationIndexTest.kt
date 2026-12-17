package com.ideanotes.pro

import com.ideanotes.pro.pdf.AnnotationKind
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

    @Test fun explicitPageDoesNotMatchNumericNoteText() {
        val doc = document.copy(stickyNotesByPage = mapOf(
            2 to listOf(note.copy(text = "See page 500 and #500"))
        ))
        assertEquals(listOf(2, 499), doc.annotationIndex(500, "500").map { it.pageIndex })
        val exact = doc.annotationIndex(500, " #500 ").single()
        assertEquals(499, exact.pageIndex)
        assertEquals(0, exact.matchedNotes)
        assertTrue(doc.annotationIndex(500, "#0").isEmpty())
        assertTrue(doc.annotationIndex(500, "#501").isEmpty())
        assertTrue(doc.annotationIndex(500, "#500", AnnotationKind.NOTES).isEmpty())
    }

    @Test fun filtersSelectPagesWithoutChangingCounts() {
        fun pages(kind: AnnotationKind) = document.annotationIndex(500, "", kind).map { it.pageIndex }
        assertEquals(listOf(0, 2, 499), pages(AnnotationKind.ALL))
        assertEquals(listOf(2, 499), pages(AnnotationKind.INK))
        assertEquals(listOf(2), pages(AnnotationKind.HIGHLIGHTS))
        assertEquals(listOf(0, 2), pages(AnnotationKind.NOTES))
        assertEquals(document.annotationIndex(500, "")[1],
            document.annotationIndex(500, "3", AnnotationKind.HIGHLIGHTS).single())
        assertTrue(document.annotationIndex(500, "Summary", AnnotationKind.INK).isEmpty())
    }

    @Test fun countsMatchingNotesOnceEachAndRetainsFirstMatch() {
        val doc = document.copy(stickyNotesByPage = mapOf(2 to listOf(
            note.copy(text = "Unrelated"),
            note.copy(id = "second", text = "Orbit orbit"),
            note.copy(id = "third", text = "ORBIT", isInlineBox = true)
        )))
        val hit = doc.annotationIndex(500, "orbit", AnnotationKind.INK).single()
        assertEquals(2, hit.matchedNotes)
        assertEquals(3, hit.noteCount)
        assertEquals("Orbit orbit", hit.snippet)
        assertEquals(0, doc.annotationIndex(500, "#3").single().matchedNotes)
    }

    @Test fun cancellationPropagatesWithinOneDensePage() {
        val doc = document.copy(strokesByPage = emptyMap(), stickyNotesByPage = mapOf(
            2 to List(100) { note.copy(id = "n$it") }
        ))
        var checks = 0
        try {
            doc.annotationIndex(500, "absent") {
                if (++checks == 10) throw java.util.concurrent.CancellationException()
            }
            throw AssertionError("The scan failed to cancel inside a page")
        } catch (_: java.util.concurrent.CancellationException) {
            assertEquals(10, checks)
        }
    }
}
