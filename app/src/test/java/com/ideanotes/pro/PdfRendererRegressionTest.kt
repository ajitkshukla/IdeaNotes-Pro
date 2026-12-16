package com.ideanotes.pro

import androidx.compose.ui.input.pointer.PointerType
import com.ideanotes.pro.pdf.PdfViewportCachePolicy
import com.ideanotes.pro.pdf.closePdfAfterRender
import com.ideanotes.pro.pdf.pdfCacheWidthSufficient
import com.ideanotes.pro.pdf.trimPdfCache
import com.ideanotes.pro.pdf.trimPdfBytes
import com.ideanotes.pro.pdf.PdfMarkupTool
import com.ideanotes.pro.ui.PdfPalmGuard
import com.ideanotes.pro.ui.pdfCanEditNote
import com.ideanotes.pro.ui.PdfGesture
import com.ideanotes.pro.ui.pdfGesture
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicReference

class PdfRendererRegressionTest {
    @Test
    fun palmStaysSuppressedUntilFinalLiftEvenWithNewPenStroke() {
        val guard = PdfPalmGuard()
        assertFalse(guard.suppressTouch(false, true))
        assertTrue(guard.suppressTouch(true, true))
        assertTrue(guard.suppressTouch(false, true))
        assertTrue(guard.suppressTouch(true, true))
        assertTrue(guard.suppressTouch(false, true))
        assertTrue(guard.suppressTouch(false, false))
        assertFalse(guard.suppressTouch(false, true))
    }

    @Test
    fun penWithoutPalmDoesNotLockOutNextTouch() {
        val guard = PdfPalmGuard()
        assertTrue(guard.suppressTouch(true, false))
        assertFalse(guard.suppressTouch(false, true))
    }

    @Test
    fun drawingAcrossANoteCannotOpenItsTextEditor() {
        assertEquals(
            setOf(PdfMarkupTool.TEXT_NOTE, PdfMarkupTool.STICKY_NOTE),
            PdfMarkupTool.entries.filter(::pdfCanEditNote).toSet()
        )
    }

    @Test
    fun pagesOfDifferentSizesStayWithinByteBudgetAcrossLargeJumps() {
        val cache = linkedMapOf(0 to 12L, 1 to 8L, 2 to 16L, 999 to 12L)
        cache.trimPdfBytes(center = 0, newest = 999, budget = 24L) { it }
        assertEquals(setOf(0, 999), cache.keys)
        for (page in 1000..5000 step 19) {
            cache[page] = (page % 16 + 1).toLong()
            cache.trimPdfBytes(center = page, newest = page, budget = 24L) { it }
            assertTrue(cache.values.sum() <= 24L)
            assertTrue(page in cache)
        }
    }

    @Test
    fun portraitAtLongEdgeLimitSatisfiesRepeatedWideRequest() {
        val requested = PdfViewportCachePolicy.MAX_BITMAP_LONG_EDGE_PX
        val (width, height) = PdfViewportCachePolicy.computeTargetBitmapSize(595, 842, requested)
        assertTrue(width < requested)
        assertTrue(pdfCacheWidthSufficient(width, height, requested))
        assertFalse(pdfCacheWidthSufficient(width / 2, height / 2, requested))
    }

    @Test
    fun distantInsertionsRetainNewestWithoutExceedingEitherLimit() {
        for (limit in listOf(PdfViewportCachePolicy.MAX_RENDER_CACHE_PAGES,
            PdfViewportCachePolicy.MAX_THUMBNAIL_CACHE_PAGES)) {
            val cache = linkedMapOf<Int, Int>()
            for (page in 0..500 step 7) {
                cache[page] = page
                cache.trimPdfCache(0, limit, page)
                assertTrue(page in cache)
                assertTrue(cache.size <= limit)
            }
            assertEquals(limit, cache.size)
        }
    }

    @Test
    fun penWinsOverPalmsInEitherOrderAndOnlyTouchPinches() {
        val palm = PointerType.Touch
        for (pen in listOf(PointerType.Stylus, PointerType.Eraser)) {
            assertEquals(PdfGesture.PEN, pdfGesture(listOf(palm, pen)))
            assertEquals(PdfGesture.PEN, pdfGesture(listOf(pen, palm, palm)))
        }
        assertEquals(PdfGesture.PINCH, pdfGesture(listOf(palm, palm)))
        assertEquals(PdfGesture.SINGLE, pdfGesture(listOf(palm, PointerType.Mouse)))
    }

    @Test(timeout = 6000)
    fun closeReturnsWhileRenderingAndWaitsOffCallerThread() = runBlocking {
        val mutex = Mutex(locked = true)
        val caller = Thread.currentThread()
        val cleanupThread = AtomicReference<Thread>()
        val job = closePdfAfterRender(mutex) { cleanupThread.set(Thread.currentThread()) }
        assertFalse(job.isCompleted)
        mutex.unlock()
        withTimeout(4000) { job.join() }
        assertTrue(cleanupThread.get() != null && cleanupThread.get() !== caller)
    }
}
