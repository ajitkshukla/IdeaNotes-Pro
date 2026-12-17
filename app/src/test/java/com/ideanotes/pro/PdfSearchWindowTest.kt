package com.ideanotes.pro

import com.ideanotes.pro.pdf.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class PdfSearchWindowTest {
    @Test fun resumesDensePageAndReachesPage500WithoutDuplicates() = runTest {
        val expected = (0..204).map { PdfLocatedHit(0, it, emptyList()) } +
            PdfLocatedHit(499, 0, emptyList())
        suspend fun window(cursor: PdfCursor) = searchWindow(500, cursor) { page, start, max ->
            expected.filter { it.page == page && it.match >= start }.take(max)
        }
        val first = window(PdfCursor())
        assertEquals(200, first.hits.size)
        val second = window(requireNotNull(first.next))
        assertEquals(expected, first.hits + second.hits)
        assertNull(second.next)
        assertEquals(0, first.failures + second.failures)
    }

    @Test fun failedPageDoesNotHideLaterResults() = runTest {
        val result = searchWindow(3, PdfCursor()) { page, _, _ ->
            if (page == 1) throw java.io.IOException("Unreadable page")
            listOf(PdfLocatedHit(page, 0, emptyList()))
        }
        assertEquals(1, result.failures)
        assertEquals(listOf(0, 2), result.hits.map { it.page })
        assertNull(result.next)
    }

    @Test(expected = CancellationException::class)
    fun propagatesCancellation() = runTest {
        searchWindow(500, PdfCursor()) { _, _, _ -> throw CancellationException() }
        Unit
    }

    @Test fun previousRequiresCurrentResults() {
        val hits = List(2) { PdfLocatedHit(0, it, emptyList()) }
        val window = PdfWindow(hits, PdfCursor(1), 0)
        assertFalse(pdfCanGoPrevious(false, false, window, 3, 1))
        assertFalse(pdfCanGoPrevious(true, true, window, 2, 1))
        assertFalse(pdfCanGoPrevious(false, false, PdfWindow(emptyList(), null, 0), 2, 0))
        assertFalse(pdfCanGoPrevious(true, false, window, 1, 0))
        assertTrue(pdfCanGoPrevious(true, false, window, 1, 1))
        val second = PdfWindow(listOf(PdfLocatedHit(0, 200, emptyList())), null, 0)
        assertTrue(pdfCanGoPrevious(true, false, second, 2, 0))
        assertTrue(pdfCanGoPrevious(true, false, window.copy(next = null), 1, 0))
        assertTrue(pdfCanGoPrevious(true, false, PdfWindow(emptyList(), null, 1), 2, 0))
    }
}
