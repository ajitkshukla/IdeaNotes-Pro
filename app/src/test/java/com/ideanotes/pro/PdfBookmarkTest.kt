package com.ideanotes.pro

import com.ideanotes.pro.pdf.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PdfBookmarkTest {
    @get:Rule val directory = TemporaryFolder()
    private val first = PdfPageBookmark(0, "Intro", 15L)
    private val second = PdfPageBookmark(3, "Chapter I", 16L)
    private val last = PdfPageBookmark(12, "Chapter II", 17L)
    private val source = PdfDocumentAnnotations(lastOpenedPage = 3, bookmarks = listOf(first, second, last))

    @Test fun namedBookmarkSurvivesAtomicSidecarReopen() {
        val pdf = directory.newFile("original.pdf")
        val engine = PdfPageAnnotationEngine(source)
        assertTrue(engine.renameBookmark(second, "  Mécanique 📐  "))
        PdfAnnotationStore.saveAtomic(pdf, engine.snapshot())
        assertEquals(source.copy(bookmarks = listOf(first, second.copy(label = "Mécanique 📐"), last)),
            PdfAnnotationStore.load(pdf))
        assertEquals(0L, pdf.length())
    }

    @Test fun staleDialogCannotRenameOrRemoveReplacement() {
        val engine = PdfPageAnnotationEngine(source)
        assertTrue(engine.removeBookmark(second))
        assertTrue(engine.toggleBookmark(3, "Other"))
        assertFalse(engine.renameBookmark(second, "Bad"))
        assertFalse(engine.removeBookmark(second))
        assertEquals("Other", engine.bookmarks()[1].label)
    }

    @Test fun invalidAndUnchangedNamesLeaveSnapshotsIntact() {
        val engine = PdfPageAnnotationEngine(source)
        for (name in listOf(" ", " Intro ", "multi\nline", "A".repeat(PDF_BOOKMARK_NAME_LIMIT + 1))) {
            assertFalse(engine.renameBookmark(first, name))
        }
        assertEquals(source, engine.snapshot())
    }

    @Test fun filteredJumpsSkipCurrentAndStopAtEachEnd() {
        val matches = PdfBookmarkMatches(source.bookmarks, 13, " CHAPTER ")
        assertEquals(listOf(second, last), matches.entries)
        assertEquals(12, matches.next(3))
        assertEquals(3, matches.previous(12))
        assertNull(matches.next(12))
        assertNull(matches.previous(3))
        assertEquals(listOf(second), PdfBookmarkMatches(source.bookmarks, 13, "4").entries)
        assertEquals(listOf(first, second), PdfBookmarkMatches(source.bookmarks, 12, "").entries)
    }

    @Test fun inkUndoDoesNotRollBackBookmarkRename() {
        val engine = PdfPageAnnotationEngine(source)
        engine.addStroke(PdfPageStroke("ink", 3, emptyList(), 0L, 0.01f))
        assertTrue(engine.renameBookmark(second, "Physics"))
        assertTrue(engine.undo())
        assertTrue(engine.strokesForPage(3).isEmpty())
        assertEquals("Physics", engine.bookmarks()[1].label)
    }
}
