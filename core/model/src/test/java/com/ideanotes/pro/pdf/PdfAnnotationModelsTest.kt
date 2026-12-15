package com.ideanotes.pro.pdf

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PdfAnnotationModelsTest {

    // -------------------------------------------------------------------------
    // PdfViewportCachePolicy tests
    // -------------------------------------------------------------------------

    @Test
    fun clampPageIndex_handlesBoundsAndEmptyDocument() {
        assertEquals(0, PdfViewportCachePolicy.clampPageIndex(-5, 500))
        assertEquals(0, PdfViewportCachePolicy.clampPageIndex(0, 500))
        assertEquals(250, PdfViewportCachePolicy.clampPageIndex(250, 500))
        assertEquals(499, PdfViewportCachePolicy.clampPageIndex(499, 500))
        assertEquals(499, PdfViewportCachePolicy.clampPageIndex(500, 500))
        assertEquals(999, PdfViewportCachePolicy.clampPageIndex(1500, 1000))
        assertEquals(0, PdfViewportCachePolicy.clampPageIndex(10, 0))
        assertEquals(0, PdfViewportCachePolicy.clampPageIndex(-1, -3))
    }

    @Test
    fun pagesToPrefetch_500Pages_startMiddleAndLast() {
        // Start page 0: current + forward only
        assertEquals(
            listOf(0, 1, 2),
            PdfViewportCachePolicy.pagesToPrefetch(currentPage = 0, pageCount = 500)
        )
        // Middle page 250: center, +1, -1, +2, -2
        assertEquals(
            listOf(250, 251, 249, 252, 248),
            PdfViewportCachePolicy.pagesToPrefetch(currentPage = 250, pageCount = 500)
        )
        // Last page 499: current + backward only
        assertEquals(
            listOf(499, 498, 497),
            PdfViewportCachePolicy.pagesToPrefetch(currentPage = 499, pageCount = 500)
        )
    }

    @Test
    fun pagesToPrefetch_1000Pages_startMiddleLastAndEdgeCases() {
        assertEquals(
            listOf(0, 1, 2),
            PdfViewportCachePolicy.pagesToPrefetch(currentPage = 0, pageCount = 1000)
        )
        assertEquals(
            listOf(500, 501, 499, 502, 498),
            PdfViewportCachePolicy.pagesToPrefetch(currentPage = 500, pageCount = 1000)
        )
        assertEquals(
            listOf(999, 998, 997),
            PdfViewportCachePolicy.pagesToPrefetch(currentPage = 999, pageCount = 1000)
        )
        // Radius 0 returns only current page
        assertEquals(
            listOf(250),
            PdfViewportCachePolicy.pagesToPrefetch(currentPage = 250, pageCount = 1000, radius = 0)
        )
        // Empty document returns empty list
        assertTrue(PdfViewportCachePolicy.pagesToPrefetch(currentPage = 0, pageCount = 0).isEmpty())
    }

    @Test
    fun computeEvictionCandidates_keepsCacheAtOrBelowMaxByEvictingFarthestPages() {
        // Under or at limit -> no eviction
        val smallCache = setOf(247, 248, 249, 250, 251, 252, 253)
        assertEquals(PdfViewportCachePolicy.MAX_RENDER_CACHE_PAGES, smallCache.size)
        assertTrue(
            PdfViewportCachePolicy.computeEvictionCandidates(smallCache, currentPage = 250).isEmpty()
        )

        // Over limit on a 500-page document -> evicts farthest pages until size == 7
        val largeCache = setOf(0, 10, 100, 248, 249, 250, 251, 252, 253, 300, 499)
        val evicted = PdfViewportCachePolicy.computeEvictionCandidates(
            cachedPages = largeCache,
            currentPage = 250
        )
        assertEquals(largeCache.size - PdfViewportCachePolicy.MAX_RENDER_CACHE_PAGES, evicted.size)
        // Farthest from 250: 0 (dist 250), 499 (dist 249), 10 (dist 240), 100 (dist 150)
        assertEquals(listOf(0, 499, 10, 100), evicted)

        val remaining = largeCache - evicted.toSet()
        assertEquals(PdfViewportCachePolicy.MAX_RENDER_CACHE_PAGES, remaining.size)
        assertTrue(remaining.containsAll(listOf(248, 249, 250, 251, 252, 253, 300)))
    }

    @Test
    fun computeTargetBitmapSize_preservesAspectRatioCapsAt2048AndEnforcesMinimum1x1() {
        // Portrait US Letter (612 x 792) at modest width -> aspect preserved, uncapped
        val (w1, h1) = PdfViewportCachePolicy.computeTargetBitmapSize(
            pageWidthPt = 612,
            pageHeightPt = 792,
            requestedWidthPx = 1000
        )
        assertEquals(1000, w1)
        assertEquals(1294, h1)
        assertTrue(abs((h1.toDouble() / w1) - (792.0 / 612.0)) < 0.01)

        // Portrait US Letter at huge requested width -> height capped at MAX_BITMAP_LONG_EDGE_PX (2048)
        val (w2, h2) = PdfViewportCachePolicy.computeTargetBitmapSize(
            pageWidthPt = 612,
            pageHeightPt = 792,
            requestedWidthPx = 4000
        )
        assertEquals(PdfViewportCachePolicy.MAX_BITMAP_LONG_EDGE_PX, h2)
        assertTrue(w2 in 1..PdfViewportCachePolicy.MAX_BITMAP_LONG_EDGE_PX)
        assertTrue(abs((h2.toDouble() / w2) - (792.0 / 612.0)) < 0.01)

        // Landscape (792 x 612) at huge requested width -> width capped at 2048
        val (w3, h3) = PdfViewportCachePolicy.computeTargetBitmapSize(
            pageWidthPt = 792,
            pageHeightPt = 612,
            requestedWidthPx = 5000
        )
        assertEquals(PdfViewportCachePolicy.MAX_BITMAP_LONG_EDGE_PX, w3)
        assertTrue(h3 in 1..PdfViewportCachePolicy.MAX_BITMAP_LONG_EDGE_PX)
        assertTrue(abs((w3.toDouble() / h3) - (792.0 / 612.0)) < 0.01)

        // Degenerate zero/negative and extreme aspect inputs always return >= 1x1
        val (wZero, hZero) = PdfViewportCachePolicy.computeTargetBitmapSize(0, -10, 0)
        assertTrue(wZero >= 1 && hZero >= 1)

        val (wExtreme, hExtreme) = PdfViewportCachePolicy.computeTargetBitmapSize(
            pageWidthPt = 100000,
            pageHeightPt = 1,
            requestedWidthPx = 4096
        )
        assertEquals(PdfViewportCachePolicy.MAX_BITMAP_LONG_EDGE_PX, wExtreme)
        assertEquals(1, hExtreme)
    }

    // -------------------------------------------------------------------------
    // PdfPageAnnotationEngine tests
    // -------------------------------------------------------------------------

    private fun makeStroke(
        id: String,
        pageIndex: Int,
        points: List<PdfNormPoint> = listOf(PdfNormPoint(0.1f, 0.2f), PdfNormPoint(0.5f, 0.2f)),
        colorArgb: Long = 0xFF1E88E5L,
        widthNorm: Float = 0.004f,
        isHighlighter: Boolean = false,
        isShape: Boolean = false,
        shapeType: String = ""
    ) = PdfPageStroke(
        id = id,
        pageIndex = pageIndex,
        points = points,
        colorArgb = colorArgb,
        widthNorm = widthNorm,
        isHighlighter = isHighlighter,
        isShape = isShape,
        shapeType = shapeType
    )

    @Test
    fun multiPageStrokeIsolation_acrossPages0To511_andToolMetadataPreservation() {
        val engine = PdfPageAnnotationEngine()

        val penPage0 = makeStroke(
            id = "pen-0",
            pageIndex = 0,
            colorArgb = 0xFF000000L,
            widthNorm = 0.003f,
            isHighlighter = false,
            isShape = false
        )
        val highlighterPage128 = makeStroke(
            id = "hl-128",
            pageIndex = 128,
            colorArgb = 0x66FFEB3BL,
            widthNorm = 0.025f,
            isHighlighter = true,
            isShape = false
        )
        val linePage256 = makeStroke(
            id = "line-256",
            pageIndex = 256,
            points = listOf(PdfNormPoint(0.1f, 0.1f), PdfNormPoint(0.9f, 0.9f)),
            colorArgb = 0xFFE53935L,
            widthNorm = 0.005f,
            isShape = true,
            shapeType = "LINE"
        )
        val rectPage511 = makeStroke(
            id = "rect-511",
            pageIndex = 511,
            points = listOf(PdfNormPoint(0.2f, 0.2f), PdfNormPoint(0.7f, 0.6f)),
            colorArgb = 0xFF43A047L,
            widthNorm = 0.006f,
            isShape = true,
            shapeType = "RECT"
        )

        engine.addStroke(penPage0)
        engine.addStroke(highlighterPage128)
        engine.addStroke(linePage256)
        engine.addStroke(rectPage511)

        assertEquals(listOf(penPage0), engine.strokesForPage(0))
        assertEquals(listOf(highlighterPage128), engine.strokesForPage(128))
        assertEquals(listOf(linePage256), engine.strokesForPage(256))
        assertEquals(listOf(rectPage511), engine.strokesForPage(511))
        assertTrue(engine.strokesForPage(1).isEmpty())
        assertTrue(engine.strokesForPage(510).isEmpty())

        assertTrue(engine.strokesForPage(128).single().isHighlighter)
        assertTrue(engine.strokesForPage(256).single().isShape)
        assertEquals("LINE", engine.strokesForPage(256).single().shapeType)
        assertTrue(engine.strokesForPage(511).single().isShape)
        assertEquals("RECT", engine.strokesForPage(511).single().shapeType)
        assertEquals(4, engine.totalAnnotatedPages())
    }

    @Test
    fun eraseNear_pointAndSegmentHitTesting_isStrictlyScopedToTargetPage() {
        val engine = PdfPageAnnotationEngine()

        // Horizontal segment from (0.1, 0.5) to (0.9, 0.5) on page 10 and page 11
        val segPage10 = makeStroke(
            id = "seg-10",
            pageIndex = 10,
            points = listOf(PdfNormPoint(0.1f, 0.5f), PdfNormPoint(0.9f, 0.5f))
        )
        val dotPage10 = makeStroke(
            id = "dot-10",
            pageIndex = 10,
            points = listOf(PdfNormPoint(0.2f, 0.2f))
        )
        val segPage11 = makeStroke(
            id = "seg-11",
            pageIndex = 11,
            points = listOf(PdfNormPoint(0.1f, 0.5f), PdfNormPoint(0.9f, 0.5f))
        )

        engine.addStroke(segPage10)
        engine.addStroke(dotPage10)
        engine.addStroke(segPage11)

        // Miss far away -> 0 erased
        assertEquals(0, engine.eraseNear(pageIndex = 10, nx = 0.8f, ny = 0.9f, radiusNorm = 0.03f))
        assertEquals(2, engine.strokesForPage(10).size)

        // Segment midpoint hit at (0.5, 0.51) with radius 0.02 (far from endpoints 0.1 and 0.9)
        assertEquals(1, engine.eraseNear(pageIndex = 10, nx = 0.5f, ny = 0.51f, radiusNorm = 0.02f))
        assertEquals(listOf(dotPage10), engine.strokesForPage(10))
        // Page 11 identical stroke must remain untouched
        assertEquals(listOf(segPage11), engine.strokesForPage(11))

        // Point hit on dotPage10 at (0.205, 0.205)
        assertEquals(1, engine.eraseNear(pageIndex = 10, nx = 0.205f, ny = 0.205f, radiusNorm = 0.02f))
        assertTrue(engine.strokesForPage(10).isEmpty())
        assertEquals(1, engine.totalAnnotatedPages())
    }

    @Test
    fun stickyNotes_addUpdateDelete_andTotalAnnotatedPages() {
        val engine = PdfPageAnnotationEngine()
        val noteV1 = PdfStickyNote(
            id = "note-1",
            pageIndex = 42,
            nx = 0.3f,
            ny = 0.4f,
            text = "Check citation"
        )
        engine.addOrUpdateStickyNote(noteV1)
        assertEquals(listOf(noteV1), engine.stickyNotesForPage(42))
        assertEquals(1, engine.totalAnnotatedPages())

        // Update same note id in place
        val noteV2 = noteV1.copy(text = "Verified citation", nx = 0.35f)
        engine.addOrUpdateStickyNote(noteV2)
        assertEquals(listOf(noteV2), engine.stickyNotesForPage(42))
        assertEquals(1, engine.totalAnnotatedPages())

        // Adding a stroke on the same page should not double-count totalAnnotatedPages
        engine.addStroke(makeStroke("s-42", pageIndex = 42))
        assertEquals(1, engine.totalAnnotatedPages())

        // Delete missing note returns false
        assertFalse(engine.deleteStickyNote(pageIndex = 42, noteId = "does-not-exist"))
        assertFalse(engine.deleteStickyNote(pageIndex = 99, noteId = "note-1"))

        // Delete real note returns true; page still counted because of stroke
        assertTrue(engine.deleteStickyNote(pageIndex = 42, noteId = "note-1"))
        assertTrue(engine.stickyNotesForPage(42).isEmpty())
        assertEquals(1, engine.totalAnnotatedPages())
    }

    @Test
    fun bookmarks_toggleAndSortedLookup() {
        val engine = PdfPageAnnotationEngine()
        assertFalse(engine.isBookmarked(300))

        assertTrue(engine.toggleBookmark(300, label = "Appendix"))
        assertTrue(engine.toggleBookmark(12, label = "Intro"))
        assertTrue(engine.isBookmarked(300))
        assertTrue(engine.isBookmarked(12))
        assertEquals(listOf(12, 300), engine.bookmarks().map { it.pageIndex })

        // Toggle off
        assertFalse(engine.toggleBookmark(300))
        assertFalse(engine.isBookmarked(300))
        assertEquals(listOf(12), engine.bookmarks().map { it.pageIndex })
    }

    @Test
    fun clearPageAnnotations_clearsOnlyTargetPageAndSupportsUndo() {
        val engine = PdfPageAnnotationEngine()
        engine.addStroke(makeStroke("s-5", pageIndex = 5))
        engine.addOrUpdateStickyNote(PdfStickyNote("n-5", pageIndex = 5, nx = 0.5f, ny = 0.5f, text = "Note"))
        engine.addStroke(makeStroke("s-6", pageIndex = 6))
        engine.toggleBookmark(5, label = "Keep bookmark")

        assertFalse(engine.clearPageAnnotations(99))
        assertTrue(engine.clearPageAnnotations(5))

        assertTrue(engine.strokesForPage(5).isEmpty())
        assertTrue(engine.stickyNotesForPage(5).isEmpty())
        assertEquals(1, engine.strokesForPage(6).size)
        assertTrue(engine.isBookmarked(5))
        assertEquals(1, engine.totalAnnotatedPages())

        // Undo restores page 5 strokes and sticky notes
        assertTrue(engine.undo())
        assertEquals(1, engine.strokesForPage(5).size)
        assertEquals(1, engine.stickyNotesForPage(5).size)
        assertEquals(2, engine.totalAnnotatedPages())
    }

    @Test
    fun undoRedo_enforces60StepHistoryLimitAndRestoresState() {
        val engine = PdfPageAnnotationEngine()

        // Perform 65 stroke additions (exceeding default 60-step cap)
        for (i in 1..65) {
            engine.addStroke(makeStroke("s-$i", pageIndex = i))
        }
        assertEquals(65, engine.totalAnnotatedPages())
        assertTrue(engine.canUndo())
        assertFalse(engine.canRedo())

        // Undo should succeed exactly 60 times, leaving the oldest 5 strokes
        var undoCount = 0
        while (engine.undo()) {
            undoCount++
        }
        assertEquals(60, undoCount)
        assertFalse(engine.canUndo())
        assertTrue(engine.canRedo())
        assertEquals(5, engine.totalAnnotatedPages())
        assertEquals(1, engine.strokesForPage(5).size)
        assertTrue(engine.strokesForPage(6).isEmpty())

        // Redo should succeed exactly 60 times, restoring all 65 strokes
        var redoCount = 0
        while (engine.redo()) {
            redoCount++
        }
        assertEquals(60, redoCount)
        assertFalse(engine.canRedo())
        assertEquals(65, engine.totalAnnotatedPages())
        assertEquals(1, engine.strokesForPage(65).size)

        // New edit after undo clears redo stack
        assertTrue(engine.undo())
        assertTrue(engine.canRedo())
        engine.addStroke(makeStroke("branch", pageIndex = 500))
        assertFalse(engine.canRedo())
        assertEquals(1, engine.strokesForPage(500).size)
    }

    // -------------------------------------------------------------------------
    // v3.2.1: computeNormalizedCropRect, TEXT_NOTE / SNIP_TO_NOTE & inline boxes
    // -------------------------------------------------------------------------

    @Test
    fun computeNormalizedCropRect_normalAndReversedDrags_matchExactly() {
        val normal = PdfViewportCachePolicy.computeNormalizedCropRect(
            startNx = 0.1f,
            startNy = 0.2f,
            endNx = 0.6f,
            endNy = 0.7f,
            bitmapWidth = 1000,
            bitmapHeight = 800
        )
        assertNotNull(normal)
        assertArrayEquals(intArrayOf(100, 160, 500, 400), normal)

        val reversed = PdfViewportCachePolicy.computeNormalizedCropRect(
            startNx = 0.6f,
            startNy = 0.7f,
            endNx = 0.1f,
            endNy = 0.2f,
            bitmapWidth = 1000,
            bitmapHeight = 800
        )
        assertNotNull(reversed)
        assertArrayEquals(normal, reversed)
    }

    @Test
    fun computeNormalizedCropRect_clampsOutOfBoundsCoordinates() {
        val fullClamped = PdfViewportCachePolicy.computeNormalizedCropRect(
            startNx = -0.2f,
            startNy = -0.2f,
            endNx = 1.4f,
            endNy = 1.4f,
            bitmapWidth = 1000,
            bitmapHeight = 800
        )
        assertNotNull(fullClamped)
        assertArrayEquals(intArrayOf(0, 0, 1000, 800), fullClamped)

        val partialClamped = PdfViewportCachePolicy.computeNormalizedCropRect(
            startNx = -0.2f,
            startNy = 0.25f,
            endNx = 0.5f,
            endNy = 1.4f,
            bitmapWidth = 1000,
            bitmapHeight = 800
        )
        assertNotNull(partialClamped)
        assertArrayEquals(intArrayOf(0, 200, 500, 600), partialClamped)
    }

    @Test
    fun computeNormalizedCropRect_tinySelectionAndInvalidBitmapDimensions_returnNull() {
        // Width < default minEdgePx (12): 0.005 * 1000 = 5px
        assertNull(
            PdfViewportCachePolicy.computeNormalizedCropRect(
                startNx = 0.5f,
                startNy = 0.2f,
                endNx = 0.505f,
                endNy = 0.6f,
                bitmapWidth = 1000,
                bitmapHeight = 800
            )
        )
        // Height < default minEdgePx (12): 0.01 * 800 = 8px
        assertNull(
            PdfViewportCachePolicy.computeNormalizedCropRect(
                startNx = 0.2f,
                startNy = 0.5f,
                endNx = 0.6f,
                endNy = 0.51f,
                bitmapWidth = 1000,
                bitmapHeight = 800
            )
        )
        // Custom minEdgePx threshold: 20px width is below minEdgePx = 24
        assertNull(
            PdfViewportCachePolicy.computeNormalizedCropRect(
                startNx = 0.1f,
                startNy = 0.1f,
                endNx = 0.12f,
                endNy = 0.3f,
                bitmapWidth = 1000,
                bitmapHeight = 1000,
                minEdgePx = 24
            )
        )
        // Zero and negative bitmap dimensions
        assertNull(PdfViewportCachePolicy.computeNormalizedCropRect(0.1f, 0.1f, 0.5f, 0.5f, 0, 800))
        assertNull(PdfViewportCachePolicy.computeNormalizedCropRect(0.1f, 0.1f, 0.5f, 0.5f, 1000, 0))
        assertNull(PdfViewportCachePolicy.computeNormalizedCropRect(0.1f, 0.1f, 0.5f, 0.5f, -100, 800))
        assertNull(PdfViewportCachePolicy.computeNormalizedCropRect(0.1f, 0.1f, 0.5f, 0.5f, 1000, -50))
        assertNull(PdfViewportCachePolicy.computeNormalizedCropRect(0.1f, 0.1f, 0.5f, 0.5f, 0, -1))
    }

    @Test
    fun markupTools_includeTextNoteAndSnipToNote_andInlineBoxStickyNoteLifecycle() {
        val toolNames = PdfMarkupTool.values().map { it.name }
        assertTrue(toolNames.contains("TEXT_NOTE"))
        assertTrue(toolNames.contains("SNIP_TO_NOTE"))
        assertEquals(PdfMarkupTool.TEXT_NOTE, PdfMarkupTool.valueOf("TEXT_NOTE"))
        assertEquals(PdfMarkupTool.SNIP_TO_NOTE, PdfMarkupTool.valueOf("SNIP_TO_NOTE"))

        val engine = PdfPageAnnotationEngine()
        val inlineV1 = PdfStickyNote(
            id = "inline-p7",
            pageIndex = 7,
            nx = 0.18f,
            ny = 0.24f,
            text = "Key theorem summary",
            isInlineBox = true,
            widthNorm = 0.32f,
            fontSizeSp = 15f
        )
        val inlinePage12 = PdfStickyNote(
            id = "inline-p12",
            pageIndex = 12,
            nx = 0.55f,
            ny = 0.40f,
            text = "Separate page box",
            isInlineBox = true,
            widthNorm = 0.40f,
            fontSizeSp = 16f
        )

        // Upsert on page 7 and verify page isolation
        engine.addOrUpdateStickyNote(inlineV1)
        assertEquals(listOf(inlineV1), engine.stickyNotesForPage(7))
        assertTrue(engine.stickyNotesForPage(8).isEmpty())
        assertTrue(engine.stickyNotesForPage(12).isEmpty())
        assertTrue(engine.stickyNotesForPage(7).single().isInlineBox)
        assertEquals(0.32f, engine.stickyNotesForPage(7).single().widthNorm, 1e-6f)
        assertEquals(15f, engine.stickyNotesForPage(7).single().fontSizeSp, 1e-6f)

        // Add on page 12 and verify page 7 remains isolated
        engine.addOrUpdateStickyNote(inlinePage12)
        assertEquals(listOf(inlineV1), engine.stickyNotesForPage(7))
        assertEquals(listOf(inlinePage12), engine.stickyNotesForPage(12))
        assertEquals(2, engine.totalAnnotatedPages())

        // Upsert update on page 7 in place
        val inlineV2 = inlineV1.copy(text = "Updated theorem summary", widthNorm = 0.44f, fontSizeSp = 18f)
        engine.addOrUpdateStickyNote(inlineV2)
        assertEquals(listOf(inlineV2), engine.stickyNotesForPage(7))
        assertEquals(listOf(inlinePage12), engine.stickyNotesForPage(12))

        // Undo reverts page 7 update to inlineV1 while keeping page 12 intact
        assertTrue(engine.undo())
        assertEquals(listOf(inlineV1), engine.stickyNotesForPage(7))
        assertEquals(listOf(inlinePage12), engine.stickyNotesForPage(12))

        // Second undo removes page 12 note, keeping page 7 inlineV1
        assertTrue(engine.undo())
        assertEquals(listOf(inlineV1), engine.stickyNotesForPage(7))
        assertTrue(engine.stickyNotesForPage(12).isEmpty())

        // Third undo removes page 7 note
        assertTrue(engine.undo())
        assertTrue(engine.stickyNotesForPage(7).isEmpty())
        assertEquals(0, engine.totalAnnotatedPages())

        // Redo replays all three steps faithfully
        assertTrue(engine.redo())
        assertEquals(listOf(inlineV1), engine.stickyNotesForPage(7))
        assertTrue(engine.redo())
        assertEquals(listOf(inlinePage12), engine.stickyNotesForPage(12))
        assertTrue(engine.redo())
        assertEquals(listOf(inlineV2), engine.stickyNotesForPage(7))
        assertEquals(2, engine.totalAnnotatedPages())
    }
}
