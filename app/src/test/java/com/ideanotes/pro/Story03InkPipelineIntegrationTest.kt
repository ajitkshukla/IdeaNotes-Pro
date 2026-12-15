package com.ideanotes.pro

import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.data.PaperTemplate
import com.ideanotes.pro.ink.CommittedInkBitmapCache
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.LassoSelectionHelper
import com.ideanotes.pro.ink.PaperViewportCuller
import com.ideanotes.pro.ink.StrokeJsonCodec
import com.ideanotes.pro.ink.StylusMotionPredictor
import com.ideanotes.pro.ink.VariablePressureNib
import com.ideanotes.pro.ui.CanvasZoomHelper
import com.ideanotes.pro.ui.NotesCoordinator
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlin.math.abs
import kotlin.math.floor
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * STORY-03 Tier 4 Dedicated Integration Test Suite.
 *
 * Verifies end-to-end integration across `:core:model`, `:feature:ink`, and `:app`
 * for the ultra-low-latency ink rendering pipeline:
 * - Multi-stroke persistence with pressure preservation into [VariablePressureNib]
 * - [StylusMotionPredictor] + [CanvasZoomHelper.screenToDoc] coordinate transformation
 * - [PaperViewportCuller.computeLineRange] viewport scrolling across [PaperTemplate] modes
 * - [CommittedInkBitmapCache.computeBackingSize] bounded sizing with multi-page
 *   [LassoSelectionHelper.computePageCount] heights
 * - `UnifiedNoteCanvas.kt` wiring and `DisposableEffect` bitmap cache cleanup contracts
 */
class Story03InkPipelineIntegrationTest {

    private class ImmediateCoroutineDispatcher : CoroutineDispatcher() {
        override fun isDispatchNeeded(context: CoroutineContext): Boolean = true
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            block.run()
        }
    }

    private class FakeHandwritingRecognitionService : HandwritingRecognitionService {
        override val languageTag: String = "en-US"
        override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
        override suspend fun recognize(strokes: List<InkStroke>): Result<String> = Result.success("")
    }

    private class FakeAiAssistantService : AiAssistantService {
        override suspend fun askAboutNote(
            noteTitle: String,
            noteBody: String,
            userPrompt: String
        ): Result<String> = Result.success("ok")
    }

    private fun resolveUnifiedNoteCanvasFile(): File {
        val candidates = listOf(
            File("src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt"),
            File("app/src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt")
        )
        return candidates.firstOrNull { it.isFile }
            ?: error(
                "Could not locate UnifiedNoteCanvas.kt from user.dir=${System.getProperty("user.dir")}"
            )
    }

    @Test
    fun multiStrokeCapture_persistsViaStrokeJsonCodec_reloadsViaSelectNoteAsync_andPreservesVariablePressureSegments() =
        runTest {
            val repository = InMemoryNoteRepository()
            val coordinator = NotesCoordinator(
                repository = repository,
                recognizer = FakeHandwritingRecognitionService(),
                aiService = FakeAiAssistantService(),
                computeDispatcher = ImmediateCoroutineDispatcher()
            )

            val note = coordinator.createNewNote(
                initialTitle = "STORY-03 Ink Pipeline",
                initialBody = "Variable pressure test"
            )

            val ascendingPressurePen = InkStroke(
                colorArgb = 0xFF1A1C1EL,
                strokeWidth = 6f,
                isHighlighter = false,
                points = listOf(
                    InkPoint(x = 20f, y = 40f, timestamp = 1000L, pressure = 0.2f),
                    InkPoint(x = 60f, y = 48f, timestamp = 1008L, pressure = 0.55f),
                    InkPoint(x = 110f, y = 62f, timestamp = 1016L, pressure = 0.95f),
                    InkPoint(x = 170f, y = 84f, timestamp = 1024L, pressure = 1.35f)
                )
            )
            val taperingPen = InkStroke(
                colorArgb = 0xFF1565C0L,
                strokeWidth = 5f,
                isHighlighter = false,
                points = listOf(
                    InkPoint(x = 30f, y = 140f, timestamp = 2000L, pressure = 1.25f),
                    InkPoint(x = 95f, y = 152f, timestamp = 2010L, pressure = 0.75f),
                    InkPoint(x = 165f, y = 160f, timestamp = 2020L, pressure = 0.25f)
                )
            )
            val highlighterStroke = InkStroke(
                colorArgb = 0xFFFFD54FL,
                strokeWidth = 24f,
                isHighlighter = true,
                points = listOf(
                    InkPoint(x = 20f, y = 210f, timestamp = 3000L, pressure = 0.3f),
                    InkPoint(x = 120f, y = 210f, timestamp = 3012L, pressure = 1.1f),
                    InkPoint(x = 220f, y = 210f, timestamp = 3024L, pressure = 0.6f)
                )
            )
            val shapeStroke = InkStroke(
                colorArgb = 0xFF2E7D32L,
                strokeWidth = 4f,
                isHighlighter = false,
                isShape = true,
                points = listOf(
                    InkPoint(x = 40f, y = 260f, timestamp = 4000L, pressure = 0.25f),
                    InkPoint(x = 180f, y = 260f, timestamp = 4010L, pressure = 1.3f),
                    InkPoint(x = 180f, y = 340f, timestamp = 4020L, pressure = 0.4f)
                )
            )

            coordinator.addStroke(ascendingPressurePen)
            coordinator.addStroke(taperingPen)
            coordinator.addStroke(highlighterStroke)
            coordinator.addStroke(shapeStroke)

            // Verify raw repository persistence via StrokeJsonCodec
            val persisted = repository.getNoteById(note.id)
            assertNotNull("Persisted note must exist in repository", persisted)
            val codecDecoded = StrokeJsonCodec.decode(persisted!!.inkStrokesJson)
            assertEquals(4, codecDecoded.size)
            assertEquals(0.2f, codecDecoded[0].points[0].pressure, 0.001f)
            assertEquals(1.35f, codecDecoded[0].points[3].pressure, 0.001f)

            // Switch to a different note so UI state is cleared, then reload via selectNoteAsync
            coordinator.createNewNote(initialTitle = "Blank Note", initialBody = "")
            assertTrue(coordinator.uiState.value.strokes.isEmpty())

            coordinator.selectNoteAsync(persisted)
            val reloadedStrokes = coordinator.uiState.value.strokes
            assertEquals(4, reloadedStrokes.size)

            // Build variable-pressure segments from reloaded strokes and compare with pre-persistence
            val ascendingSegments = VariablePressureNib.buildVariablePressureSegments(reloadedStrokes[0])
            val expectedAscending = VariablePressureNib.buildVariablePressureSegments(ascendingPressurePen)
            assertEquals(3, ascendingSegments.size)
            assertEquals(expectedAscending, ascendingSegments)
            assertTrue(
                "Ascending pressure stroke must produce strictly widening segments",
                ascendingSegments[0].width < ascendingSegments[1].width &&
                    ascendingSegments[1].width < ascendingSegments[2].width
            )
            // Verify continuity from start point through midpoints to final endpoint
            assertEquals(20f, ascendingSegments.first().x0, 0.001f)
            assertEquals(40f, ascendingSegments.first().y0, 0.001f)
            assertEquals(170f, ascendingSegments.last().x1, 0.001f)
            assertEquals(84f, ascendingSegments.last().y1, 0.001f)
            for (i in 0 until ascendingSegments.lastIndex) {
                assertEquals(ascendingSegments[i].x1, ascendingSegments[i + 1].x0, 0.001f)
                assertEquals(ascendingSegments[i].y1, ascendingSegments[i + 1].y0, 0.001f)
            }

            // Tapering stroke must strictly narrow across segments
            val taperingSegments = VariablePressureNib.buildVariablePressureSegments(reloadedStrokes[1])
            assertEquals(2, taperingSegments.size)
            assertTrue(
                "Tapering pressure stroke must produce strictly narrowing segments",
                taperingSegments[0].width > taperingSegments[1].width
            )

            // Highlighter and shape strokes must remain constant-width despite varying pressure
            val highlighterSegments = VariablePressureNib.buildVariablePressureSegments(reloadedStrokes[2])
            assertEquals(2, highlighterSegments.size)
            assertTrue(highlighterSegments.all { abs(it.width - 24f) < 0.001f })

            val shapeSegments = VariablePressureNib.buildVariablePressureSegments(reloadedStrokes[3])
            assertEquals(2, shapeSegments.size)
            assertTrue(shapeSegments.all { abs(it.width - 4f) < 0.001f })
        }

    @Test
    fun stylusMotionPredictor_integratedWithCanvasZoomHelperScreenToDoc_matchesDocumentTrajectoryAtZoom1_5() {
        val zoom = 1.5f
        val scrollX = 180f
        val scrollY = 420f
        val lookAheadMs = 12L

        // Constant-velocity screen-space stroke: vx = 1.5 px/ms, vy = 0.75 px/ms
        // In document space at zoom = 1.5f, doc velocity must be (1.0, 0.5) doc-px/ms.
        val predictor = StylusMotionPredictor(lookAheadMs = lookAheadMs, maxExtrapolationPx = 48f)
        val screenSamples = listOf(
            InkPoint(x = 120f, y = 210f, timestamp = 1000L, pressure = 0.6f),
            InkPoint(x = 132f, y = 216f, timestamp = 1008L, pressure = 0.7f),
            InkPoint(x = 144f, y = 222f, timestamp = 1016L, pressure = 0.82f)
        )

        for (sample in screenSamples) {
            predictor.recordSample(sample.x, sample.y, sample.timestamp, sample.pressure)
        }

        val predictedScreen = predictor.predictNextPoint()
        assertNotNull("Predictor must emit a look-ahead point after 3 valid samples", predictedScreen)
        assertEquals(1016L + lookAheadMs, predictedScreen!!.timestamp)
        assertEquals(0.82f, predictedScreen.pressure, 0.001f)

        val (lastDocX, lastDocY) = CanvasZoomHelper.screenToDoc(
            screenX = screenSamples.last().x,
            screenY = screenSamples.last().y,
            scrollX = scrollX,
            scrollY = scrollY,
            zoom = zoom
        )
        val (predDocX, predDocY) = CanvasZoomHelper.screenToDoc(
            screenX = predictedScreen.x,
            screenY = predictedScreen.y,
            scrollX = scrollX,
            scrollY = scrollY,
            zoom = zoom
        )

        // Expected doc-space displacement over 12ms at doc velocity (1.0, 0.5) is (+12.0, +6.0)
        assertEquals(lastDocX + 12f, predDocX, 0.01f)
        assertEquals(lastDocY + 6f, predDocY, 0.01f)

        // Verify reset clears history and curved/accelerating trajectory continues forward in doc space
        predictor.reset()
        assertNull("After reset, predictor must not predict without samples", predictor.predictNextPoint())

        predictor.recordSample(200f, 300f, 2000L, 0.5f)
        predictor.recordSample(212f, 304f, 2008L, 0.65f)
        predictor.recordSample(230f, 314f, 2016L, 0.85f)
        val curvedScreen = predictor.predictNextPoint()
        assertNotNull(curvedScreen)

        val (curveLastDocX, curveLastDocY) = CanvasZoomHelper.screenToDoc(230f, 314f, scrollX, scrollY, zoom)
        val (curvePredDocX, curvePredDocY) = CanvasZoomHelper.screenToDoc(
            curvedScreen!!.x,
            curvedScreen.y,
            scrollX,
            scrollY,
            zoom
        )
        assertTrue("Curved doc-space prediction must advance in +X", curvePredDocX > curveLastDocX)
        assertTrue("Curved doc-space prediction must advance in +Y", curvePredDocY > curveLastDocY)
        val docDeltaX = curvePredDocX - curveLastDocX
        val docDeltaY = curvePredDocY - curveLastDocY
        val docJump = kotlin.math.hypot(docDeltaX, docDeltaY)
        assertTrue(
            "Doc-space extrapolation must remain bounded by maxExtrapolationPx / zoom",
            docJump <= (48f / zoom) + 0.01f
        )
    }

    @Test
    fun paperViewportCuller_acrossDotsRuledAndGridTemplates_coversVisibleBandWithoutGapsAcrossScrollPositions() {
        val density = 2f
        val templateStepPx = mapOf(
            PaperTemplate.RULED to 36f * density, // 72px
            PaperTemplate.GRID to 28f * density,  // 56px
            PaperTemplate.DOTS to 24f * density   // 48px
        )
        val totalHeightPx = 12_000f
        val viewportHeightPx = 1_200f
        val scrollPositions = listOf(
            0f,                                   // top
            (totalHeightPx - viewportHeightPx) / 2f, // middle (5400px)
            totalHeightPx - viewportHeightPx      // bottom (10800px)
        )

        for ((template, stepPx) in templateStepPx) {
            val maxValidIndex = floor(totalHeightPx / stepPx).toInt()

            for (scrollTop in scrollPositions) {
                val scrollBottom = scrollTop + viewportHeightPx
                val range = PaperViewportCuller.computeLineRange(
                    stepPx = stepPx,
                    totalSpanPx = totalHeightPx,
                    visibleStartPx = scrollTop,
                    visibleEndPx = scrollBottom
                )

                assertFalse("$template at scrollTop=$scrollTop must produce non-empty range", range.isEmpty)
                assertTrue(range.startIndex >= 1)
                assertTrue(range.endIndex <= maxValidIndex)
                assertTrue(
                    "$template should cull majority of offscreen lines on tall canvas",
                    (range.endIndex - range.startIndex + 1) < maxValidIndex / 3
                )

                // Every line whose coordinate falls inside [scrollTop, scrollBottom] must be emitted
                for (lineIdx in 1..maxValidIndex) {
                    val y = lineIdx * stepPx
                    if (y in scrollTop..scrollBottom) {
                        assertTrue(
                            "$template missing visible line index=$lineIdx (y=$y) for [$scrollTop..$scrollBottom]",
                            lineIdx in range.startIndex..range.endIndex
                        )
                    }
                }
            }

            // Sweep contiguous viewport bands from top to bottom and verify zero gaps at seams
            val coveredIndices = mutableSetOf<Int>()
            var bandStart = 0f
            while (bandStart < totalHeightPx) {
                val bandEnd = (bandStart + viewportHeightPx).coerceAtMost(totalHeightPx)
                val bandRange = PaperViewportCuller.computeLineRange(
                    stepPx = stepPx,
                    totalSpanPx = totalHeightPx,
                    visibleStartPx = bandStart,
                    visibleEndPx = bandEnd
                )
                for (i in bandRange.startIndex..bandRange.endIndex) {
                    coveredIndices.add(i)
                }
                bandStart = bandEnd
            }
            assertEquals(
                "$template contiguous scroll sweep must cover all $maxValidIndex lines without gaps",
                (1..maxValidIndex).toSet(),
                coveredIndices
            )
        }

        // Verify horizontal culling for GRID and DOTS across zoomed horizontal scroll offsets
        for (template in listOf(PaperTemplate.GRID, PaperTemplate.DOTS)) {
            val stepPx = templateStepPx.getValue(template)
            val totalWidthPx = 3_600f
            val xRange = PaperViewportCuller.computeLineRange(
                stepPx = stepPx,
                totalSpanPx = totalWidthPx,
                visibleStartPx = 900f,
                visibleEndPx = 1_900f
            )
            assertFalse(xRange.isEmpty)
            val firstVisibleCol = kotlin.math.ceil(900f / stepPx).toInt()
            val lastVisibleCol = floor(1_900f / stepPx).toInt()
            assertTrue(firstVisibleCol in xRange.startIndex..xRange.endIndex)
            assertTrue(lastVisibleCol in xRange.startIndex..xRange.endIndex)
        }
    }

    @Test
    fun committedInkBitmapCache_computeBackingSize_staysBoundedAt4096PxForLargeMultiPageCanvases() {
        val cache = CommittedInkBitmapCache()
        val pageStridePx = 884f * 2f // 1768px per page at xhdpi density (matches PAGE_STRIDE_DP)
        val canvasWidthPx = 1440

        // 1. Single-page canvas fits under 4096px with 1:1 scale
        val singlePages = LassoSelectionHelper.computePageCount(
            contentMaxYPx = 900f,
            pageHeightPx = pageStridePx,
            minPages = 1
        )
        assertEquals(1, singlePages)
        val singleHeightPx = (singlePages * pageStridePx).toInt()
        val singleSpec = cache.computeBackingSize(canvasWidthPx, singleHeightPx)
        assertEquals(canvasWidthPx, singleSpec.bitmapWidth)
        assertEquals(singleHeightPx, singleSpec.bitmapHeight)
        assertEquals(1f, singleSpec.scale, 0.0001f)

        // 2. Multi-page canvas (e.g. 6 pages = 10,608px tall) downscales uniformly to <= 4096px
        val multiPages = LassoSelectionHelper.computePageCount(
            contentMaxYPx = 9_500f,
            pageHeightPx = pageStridePx,
            minPages = 1
        )
        assertTrue("Expected multi-page count >= 5, got $multiPages", multiPages >= 5)
        val multiHeightPx = (multiPages * pageStridePx).toInt()
        assertTrue(multiHeightPx > CommittedInkBitmapCache.MAX_BITMAP_DIM_PX)

        val multiSpec = cache.computeBackingSize(canvasWidthPx, multiHeightPx)
        assertEquals(CommittedInkBitmapCache.computeBackingSize(canvasWidthPx, multiHeightPx), multiSpec)
        assertTrue(multiSpec.bitmapWidth in 1..CommittedInkBitmapCache.MAX_BITMAP_DIM_PX)
        assertTrue(multiSpec.bitmapHeight in 1..CommittedInkBitmapCache.MAX_BITMAP_DIM_PX)
        assertEquals(CommittedInkBitmapCache.MAX_BITMAP_DIM_PX, multiSpec.bitmapHeight)
        assertEquals(
            CommittedInkBitmapCache.MAX_BITMAP_DIM_PX.toFloat() / multiHeightPx.toFloat(),
            multiSpec.scale,
            0.0001f
        )
        val originalAspect = canvasWidthPx.toFloat() / multiHeightPx.toFloat()
        val scaledAspect = multiSpec.bitmapWidth.toFloat() / multiSpec.bitmapHeight.toFloat()
        assertEquals("Backing bitmap must preserve canvas aspect ratio", originalAspect, scaledAspect, 0.01f)

        // 3. Max 30-page notebook (53,040px tall) stays strictly bounded at <= 4096px
        val maxPages = LassoSelectionHelper.computePageCount(
            contentMaxYPx = 120_000f,
            pageHeightPx = pageStridePx,
            minPages = 1
        )
        assertEquals(30, maxPages)
        val maxHeightPx = (maxPages * pageStridePx).toInt()
        val maxSpec = cache.computeBackingSize(canvasWidthPx, maxHeightPx)
        assertTrue(maxSpec.bitmapWidth in 1..CommittedInkBitmapCache.MAX_BITMAP_DIM_PX)
        assertTrue(maxSpec.bitmapHeight in 1..CommittedInkBitmapCache.MAX_BITMAP_DIM_PX)
        assertEquals(CommittedInkBitmapCache.MAX_BITMAP_DIM_PX, maxSpec.bitmapHeight)
        assertTrue(maxSpec.scale > 0f && maxSpec.scale < 1f)
    }

    @Test
    fun unifiedNoteCanvas_wiresCommittedInkCachePooledPathsPredictionNibAndPaperCullerWithDisposeCleanup() {
        val canvasFile = resolveUnifiedNoteCanvasFile()
        val source = canvasFile.readText()

        // 1. CommittedInkBitmapCache instantiation, rendering, and DisposableEffect recycle() cleanup
        assertTrue(
            "UnifiedNoteCanvas must instantiate CommittedInkBitmapCache via remember",
            source.contains("val committedInkCache = remember { CommittedInkBitmapCache() }")
        )
        val disposeRecyclePattern = Regex(
            """DisposableEffect\(Unit\)\s*\{[\s\S]*?onDispose\s*\{[\s\S]*?committedInkCache\.recycle\(\)[\s\S]*?\}[\s\S]*?\}"""
        )
        assertTrue(
            "UnifiedNoteCanvas must dispose CommittedInkBitmapCache via DisposableEffect + onDispose { ... committedInkCache.recycle() ... }",
            disposeRecyclePattern.containsMatchIn(source)
        )
        assertTrue(
            "UnifiedNoteCanvas must query committedInkCache.getOrRender during canvas drawing",
            source.contains("committedInkCache.getOrRender(")
        )

        // 2. Pooled Path reuse for strokes and lasso polygon
        assertTrue(
            "UnifiedNoteCanvas must remember reusableStrokePath",
            source.contains("val reusableStrokePath = remember { Path() }")
        )
        assertTrue(
            "UnifiedNoteCanvas must remember reusableLassoPath",
            source.contains("val reusableLassoPath = remember { Path() }")
        )
        assertTrue(
            "UnifiedNoteCanvas must reset and draw reusableLassoPath without per-frame Path allocations",
            source.contains("reusableLassoPath.reset()") &&
                source.contains("path = reusableLassoPath")
        )

        // 3. Stylus prediction wiring via onPredictedStylusPoint + CanvasZoomHelper.screenToDoc
        assertTrue(
            "UnifiedNoteCanvas must wire container.onPredictedStylusPoint",
            source.contains("container.onPredictedStylusPoint =")
        )
        assertTrue(
            "onPredictedStylusPoint must transform predicted coordinates via CanvasZoomHelper.screenToDoc",
            source.contains("CanvasZoomHelper.screenToDoc(pt.x, pt.y, scrollX, scrollY, zoom)")
        )

        // 4. VariablePressureNib integration in drawInkStroke
        assertTrue(
            "UnifiedNoteCanvas must compute dot widths via VariablePressureNib.computeSegmentWidth",
            source.contains("VariablePressureNib.computeSegmentWidth(")
        )
        assertTrue(
            "UnifiedNoteCanvas must render pen strokes via VariablePressureNib.buildVariablePressureSegments",
            source.contains("VariablePressureNib.buildVariablePressureSegments(stroke)")
        )

        // 5. PaperViewportCuller integration across paper templates
        assertTrue(
            "UnifiedNoteCanvas must cull paper rules/grid/dots via PaperViewportCuller.computeLineRange",
            source.contains("PaperViewportCuller.computeLineRange(")
        )
        val cullerCallCount = Regex("""PaperViewportCuller\.computeLineRange\(""").findAll(source).count()
        assertTrue(
            "PaperViewportCuller.computeLineRange should be wired across RULED, GRID, DOTS, CORNELL, and DARK templates (found $cullerCallCount calls)",
            cullerCallCount >= 6
        )
    }
}
