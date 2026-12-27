package com.ideanotes.pro.audit.uat

import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.ai.AiQuickAction
import com.ideanotes.pro.ai.CloudAiDispatcher
import com.ideanotes.pro.ai.GeminiAssistantClient
import com.ideanotes.pro.ai.GeminiPromptBuilder
import com.ideanotes.pro.ai.GeminiResponseParser
import com.ideanotes.pro.ai.LocalLlmCatalog
import com.ideanotes.pro.ai.LocalLlmPromptFormatter
import com.ideanotes.pro.ai.MissingApiKeyException
import com.ideanotes.pro.ai.NoAiBackendConfiguredException
import com.ideanotes.pro.ai.OpenAiPromptBuilder
import com.ideanotes.pro.ai.OpenAiResponseParser
import com.ideanotes.pro.ai.RoutingAiAssistantClient
import com.ideanotes.pro.ai.WebAiService
import com.ideanotes.pro.ai.WebAiSideSheetLauncher
import com.ideanotes.pro.ai.WebAiSideSheetPolicy
import com.ideanotes.pro.ai.WebSearchContextBuilder
import com.ideanotes.pro.ai.WebSearchParser
import com.ideanotes.pro.ai.WebSearchResult
import com.ideanotes.pro.ai.WebSearchService
import com.ideanotes.pro.cloud.AiBackendMode
import com.ideanotes.pro.cloud.AppSettings
import com.ideanotes.pro.cloud.AppSettingsStore
import com.ideanotes.pro.cloud.BackupCodec
import com.ideanotes.pro.cloud.BackupCodecException
import com.ideanotes.pro.cloud.CloudAiProvider
import java.io.IOException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.data.CanvasTableData
import com.ideanotes.pro.data.CanvasTableGeometry
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.data.PaperTemplate
import com.ideanotes.pro.extensions.CoreExtensionId
import com.ideanotes.pro.extensions.CustomTemplateExtension
import com.ideanotes.pro.extensions.FlashcardEngine
import com.ideanotes.pro.extensions.RecallRating
import com.ideanotes.pro.extensions.Sm2ProgressCodec
import com.ideanotes.pro.extensions.Sm2State
import com.ideanotes.pro.extensions.TemplateEngine
import com.ideanotes.pro.knowledge.ForceGraphLayoutEngine
import com.ideanotes.pro.knowledge.GraphNodePosition
import com.ideanotes.pro.knowledge.KnowledgeGraphEngine
import com.ideanotes.pro.ui.PomodoroMode
import com.ideanotes.pro.ui.PomodoroStateMachine
import com.ideanotes.pro.ui.PomodoroUiState
import com.ideanotes.pro.ink.StylusHardwareAction
import com.ideanotes.pro.ink.StylusShortcutRouter
import com.ideanotes.pro.ink.DetectedTable
import com.ideanotes.pro.ink.HandDrawnTableDetector
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.AdaptiveInkColorPolicy
import com.ideanotes.pro.ink.InkEngine
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.PenGestureDetector
import com.ideanotes.pro.ink.StrokeJsonCodec
import com.ideanotes.pro.ink.StylusDoubleTapDetector
import com.ideanotes.pro.ink.TapEvaluationOutcome
import com.ideanotes.pro.ink.CommittedInkBitmapCache
import com.ideanotes.pro.ink.PaperViewportCuller
import com.ideanotes.pro.ink.StylusMotionPredictor
import com.ideanotes.pro.ink.VariablePressureNib
import com.ideanotes.pro.media.ImageTransformHelper
import com.ideanotes.pro.media.AudioNoteRecorder
import com.ideanotes.pro.media.AudioPlaybackState
import com.ideanotes.pro.media.AudioRecorderStatus
import com.ideanotes.pro.pdf.PdfAnnotationStore
import com.ideanotes.pro.pdf.PdfDocumentAnnotations
import com.ideanotes.pro.pdf.PdfMarkupTool
import com.ideanotes.pro.pdf.PdfNormPoint
import com.ideanotes.pro.pdf.PdfNoteEngine
import com.ideanotes.pro.pdf.PdfPageAnnotationEngine
import com.ideanotes.pro.pdf.PdfPageBookmark
import com.ideanotes.pro.pdf.PdfPageStroke
import com.ideanotes.pro.pdf.PdfSearchHit
import com.ideanotes.pro.pdf.PdfStickyNote
import com.ideanotes.pro.pdf.PdfViewportCachePolicy
import com.ideanotes.pro.voice.VoiceDictationHelper
import com.ideanotes.pro.ui.CanvasZoomHelper
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.speech.SpeechRecognizer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.ideanotes.pro.ui.AiPanelLayoutPolicy
import com.ideanotes.pro.ui.DisplayPreferencesStore
import com.ideanotes.pro.ui.EInkPalette
import com.ideanotes.pro.ui.EInkColorScheme
import com.ideanotes.pro.ui.eInkColorSchemeFor
import com.ideanotes.pro.ui.ObsidianDarkColorScheme
import com.ideanotes.pro.ui.ObsidianDarkPalette
import com.ideanotes.pro.ui.PaperLightColorScheme
import java.io.File
import com.ideanotes.pro.ui.EInkTone
import com.ideanotes.pro.ui.NotesCoordinator
import com.ideanotes.pro.ui.TextFormattingHelper
import com.ideanotes.pro.ui.WorkspaceDisplayPrefs
import com.ideanotes.pro.ui.WorkspaceErgonomicsPolicy
import com.ideanotes.pro.ui.isPointInTableExteriorResizeHandle
import com.ideanotes.pro.ui.DragAndDropPayloadPolicy
import com.ideanotes.pro.ui.DropAction
import com.ideanotes.pro.ui.IncomingOsPayloadPolicy
import com.ideanotes.pro.ui.IncomingPayloadKind
import com.ideanotes.pro.ui.LockScreenPrivacyPolicy
import com.ideanotes.pro.ui.MultiWindowLaunchPolicy
import com.ideanotes.pro.ui.NativeThemeMode
import com.ideanotes.pro.ui.NativeThemePolicy
import com.ideanotes.pro.ui.StylusHandwritingRoutingPolicy
import kotlinx.coroutines.test.runTest
import com.ideanotes.pro.cloud.AesGcmApiKeyCipher
import com.ideanotes.pro.data.AttachmentEntity
import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.data.NoteSummary
import javax.crypto.KeyGenerator
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Dedicated User Acceptance Testing (UAT) & Release Sign-Off Suite for IdeaNotes Pro v2.10.0.
 *
 * Validates real-world end-user workflows for the Lenovo Idea Tab Pro Gen 2
 * (13" 3.5K 144Hz, Android 16, Lenovo Tab Pen Plus, offline Qwen 2.5 1.5B Local AI).
 */
class IdeaNotesProUatSuiteTest {

    companion object {
        private const val INK_COLOR = 0xFF141414L
        private const val STROKE_WIDTH = 4.5f
        private const val FIRST_TAP_NEAR_INK_PADDING_PX = 36f
        private const val TABLET_DENSITY = 2.0f
    }

    private data class PenDispatchResult(
        val outcome: TapEvaluationOutcome,
        val strokeCommitted: Boolean,
        val conversionTriggered: Boolean,
        val conversionResult: Result<String>? = null
    )

    private fun makeStroke(
        pts: List<Pair<Float, Float>>,
        startTimeMs: Long,
        stepMs: Long = 7L // ~144 Hz Lenovo Tab Pen Plus sampling
    ): InkStroke {
        val inkPoints = pts.mapIndexed { idx, (x, y) ->
            InkPoint(x = x, y = y, timestamp = startTimeMs + idx * stepMs, pressure = 0.65f)
        }
        return InkStroke(
            colorArgb = INK_COLOR,
            strokeWidth = STROKE_WIDTH,
            points = inkPoints
        )
    }

    private fun interpolateWaypoints(
        waypoints: List<Pair<Float, Float>>,
        startTimeMs: Long,
        stepMs: Long = 7L,
        samplesPerSegment: Int = 5
    ): InkStroke {
        val points = mutableListOf<InkPoint>()
        var t = startTimeMs
        for (i in 0 until waypoints.lastIndex) {
            val (x0, y0) = waypoints[i]
            val (x1, y1) = waypoints[i + 1]
            val startStep = if (i == 0) 0 else 1
            for (s in startStep..samplesPerSegment) {
                val frac = s.toFloat() / samplesPerSegment.toFloat()
                points.add(
                    InkPoint(
                        x = x0 + (x1 - x0) * frac,
                        y = y0 + (y1 - y0) * frac,
                        timestamp = t,
                        pressure = 0.6f
                    )
                )
                t += stepMs
            }
        }
        return InkStroke(
            colorArgb = INK_COLOR,
            strokeWidth = STROKE_WIDTH,
            points = points
        )
    }

    private fun maxTravelFromDown(stroke: InkStroke): Float {
        val down = stroke.points.first()
        var maxDist = 0f
        for (pt in stroke.points) {
            val d = hypot(pt.x - down.x, pt.y - down.y)
            if (d > maxDist) maxDist = d
        }
        return maxDist
    }

    private fun hasPendingHandwriting(strokes: List<InkStroke>): Boolean {
        return strokes.any { s ->
            !s.isHighlighter && !s.isShape && !s.isDrawing && s.points.size >= 2 &&
                (s.boundingBox()?.let { it.width >= 6f || it.height >= 6f } == true)
        }
    }

    private suspend fun dispatchPenStroke(
        detector: StylusDoubleTapDetector,
        coordinator: NotesCoordinator,
        stroke: InkStroke,
        density: Float = TABLET_DENSITY
    ): PenDispatchResult {
        val currentStrokes = coordinator.uiState.value.strokes
        val down = stroke.points.first()
        val up = stroke.points.last()
        val maxTravelPx = maxTravelFromDown(stroke)

        val outcome = detector.evaluateStroke(
            stroke = stroke,
            downX = down.x,
            downY = down.y,
            downTimeMs = down.timestamp,
            upTimeMs = up.timestamp,
            maxTravelPx = maxTravelPx,
            hasPendingHandwriting = hasPendingHandwriting(currentStrokes)
        )

        return when (outcome) {
            TapEvaluationOutcome.DOUBLE_TAP -> {
                val cluster = coordinator.findOcrClusterAt(down.x, down.y)
                val res = coordinator.commitHandwritingPreview(
                    insertAtOffset = null,
                    isMathMode = false,
                    targetStrokeIndices = cluster.ifEmpty { null },
                    density = density
                )
                PenDispatchResult(
                    outcome = outcome,
                    strokeCommitted = false,
                    conversionTriggered = true,
                    conversionResult = res
                )
            }

            TapEvaluationOutcome.FIRST_TAP -> {
                val nearExistingInk = currentStrokes.any { existing ->
                    !existing.isHighlighter && !existing.isShape && !existing.isDrawing &&
                        (existing.boundingBox()?.intersectsPoint(
                            down.x,
                            down.y,
                            padding = FIRST_TAP_NEAR_INK_PADDING_PX
                        ) == true)
                }
                if (nearExistingInk) {
                    coordinator.addStroke(stroke)
                }
                PenDispatchResult(
                    outcome = outcome,
                    strokeCommitted = nearExistingInk,
                    conversionTriggered = false
                )
            }

            TapEvaluationOutcome.STROKE -> {
                val isOrphanTapDot = maxTravelPx < 6f && currentStrokes.none { existing ->
                    !existing.isHighlighter && !existing.isShape && !existing.isDrawing &&
                        (existing.boundingBox()?.intersectsPoint(
                            down.x,
                            down.y,
                            padding = 72f
                        ) == true)
                }
                if (!isOrphanTapDot) {
                    coordinator.addStroke(stroke)
                }
                PenDispatchResult(
                    outcome = outcome,
                    strokeCommitted = !isOrphanTapDot,
                    conversionTriggered = false
                )
            }
        }
    }

    private fun stubAiService(): AiAssistantService = object : AiAssistantService {
        override suspend fun askAboutNote(
            noteTitle: String,
            noteBody: String,
            userPrompt: String
        ): Result<String> = Result.success("stub-ok")
    }

    // =========================================================================
    // UAT 01: Screenshot bug regression — writing "this" in small table cell r3c3
    // =========================================================================
    @Test
    fun uat01_writingThisInSmallTableCell_neverConvertsThiPrematurely() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = object : HandwritingRecognitionService {
            override val languageTag: String = "en-US"
            override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>): Result<String> {
                val letterStrokes = strokes.count { s ->
                    val b = s.boundingBox()
                    b != null && (b.width >= 6f || b.height >= 6f)
                }
                val dotStrokes = strokes.count { s ->
                    val b = s.boundingBox()
                    b != null && b.width < 6f && b.height < 6f
                }
                return Result.success(
                    when {
                        letterStrokes >= 5 && dotStrokes >= 1 -> "this"
                        letterStrokes == 4 && dotStrokes >= 1 -> "thi"
                        else -> "partial($letterStrokes,$dotStrokes)"
                    }
                )
            }

            override suspend fun recognizeTableCells(
                table: DetectedTable,
                strokes: List<InkStroke>
            ): Map<Pair<Int, Int>, String> = emptyMap()
        }

        val coordinator = NotesCoordinator(repo, recognizer, stubAiService())
        val detector = StylusDoubleTapDetector()
        val note = coordinator.createNewNote(
            initialTitle = "UAT-01 Table Cell Regression",
            initialBody = "Original note body"
        )

        // 3x3 table at (100, 200), 300dp x 150dp at density 2.0f -> 600x300 px
        // Cell r3c3 = (row=2, col=2): x in [500..700], y in [400..500]
        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(3, 3),
            posX = 100f,
            posY = 200f,
            widthDp = 300f,
            heightDp = 150f
        )

        suspend fun cellValue(row: Int, col: Int): String {
            val tableAtt = repo.getAllAttachmentsSnapshot().single { it.type == AttachmentType.TABLE.name }
            return CanvasTableData.decode(tableAtt.uriOrUrl).cells[row][col]
        }

        // Write 't' stem + crossbar, 'h', 'i' stem inside r3c3
        val tStem = makeStroke(listOf(528f to 424f, 528f to 446f, 528f to 468f), startTimeMs = 1000L)
        val tCross = makeStroke(listOf(518f to 438f, 529f to 438f, 540f to 438f), startTimeMs = 1100L)
        val hStroke = makeStroke(
            listOf(552f to 424f, 552f to 468f, 552f to 450f, 562f to 444f, 570f to 452f, 570f to 468f),
            startTimeMs = 1240L
        )
        val iStem = makeStroke(listOf(588f to 444f, 588f to 456f, 588f to 468f), startTimeMs = 1400L)

        listOf(tStem, tCross, hStroke, iStem).forEach { stroke ->
            assertNull(PenGestureDetector.detectScribble(stroke, compactMode = true))
            val res = dispatchPenStroke(detector, coordinator, stroke)
            assertEquals(TapEvaluationOutcome.STROKE, res.outcome)
            assertTrue(res.strokeCommitted)
            assertFalse(res.conversionTriggered)
            assertEquals("", cellValue(2, 2))
        }

        // Dot the 'i' — quick stationary tap (< 6px, <= 180ms) must NOT prematurely commit "thi"
        val iDot = makeStroke(listOf(588f to 433f, 589f to 434f), startTimeMs = 1500L, stepMs = 25L)
        val iDotRes = dispatchPenStroke(detector, coordinator, iDot)
        assertEquals(TapEvaluationOutcome.FIRST_TAP, iDotRes.outcome)
        assertTrue("i-dot must stay in inkEngine for accurate OCR", iDotRes.strokeCommitted)
        assertFalse("Dotting 'i' must NEVER trigger premature conversion", iDotRes.conversionTriggered)
        assertEquals("", cellValue(2, 2))

        // Live preview debounce firing after "thi" must remain read-only
        coordinator.refreshHandwritingPreview()
        assertEquals("thi", coordinator.uiState.value.liveHandwritingPreview)
        assertEquals("", cellValue(2, 2))
        assertEquals("Original note body", coordinator.uiState.value.body)

        // Finish writing 's' — normal stroke disarms the FIRST_TAP from the 'i' dot
        val sStroke = makeStroke(
            listOf(620f to 444f, 610f to 444f, 606f to 452f, 618f to 458f, 620f to 466f, 606f to 468f),
            startTimeMs = 1650L
        )
        val sRes = dispatchPenStroke(detector, coordinator, sStroke)
        assertEquals(TapEvaluationOutcome.STROKE, sRes.outcome)
        assertTrue(sRes.strokeCommitted)
        assertFalse(sRes.conversionTriggered)
        assertEquals("", cellValue(2, 2))

        // Intentional double-tap inside r3c3 converts full word "this"
        val tap1 = makeStroke(listOf(598f to 454f, 599f to 455f), startTimeMs = 2000L, stepMs = 30L)
        val tap2 = makeStroke(listOf(602f to 456f, 603f to 457f), startTimeMs = 2140L, stepMs = 30L)

        val tap1Res = dispatchPenStroke(detector, coordinator, tap1)
        assertEquals(TapEvaluationOutcome.FIRST_TAP, tap1Res.outcome)
        assertFalse(tap1Res.conversionTriggered)
        assertEquals("", cellValue(2, 2))

        val tap2Res = dispatchPenStroke(detector, coordinator, tap2)
        assertEquals(TapEvaluationOutcome.DOUBLE_TAP, tap2Res.outcome)
        assertTrue(tap2Res.conversionTriggered)
        assertTrue(tap2Res.conversionResult?.isSuccess == true)

        assertEquals("this", cellValue(2, 2))
        for (r in 0 until 3) {
            for (c in 0 until 3) {
                if (r == 2 && c == 2) continue
                assertEquals("Neighbor cell ($r,$c) must remain empty", "", cellValue(r, c))
            }
        }
        assertEquals("Original note body", coordinator.uiState.value.body)
        assertTrue("All r3c3 strokes should clear after conversion", coordinator.uiState.value.strokes.isEmpty())
    }

    // =========================================================================
    // UAT 02: Writing short words "he" and "it" in a table cell never triggers scribble delete
    // =========================================================================
    @Test
    fun uat02_writingShortWordsHeAndItInTableCell_neverTriggersScribbleDelete() = runTest {
        // Cursive "he" in a compact 100x40px cell at 144Hz
        val cursiveHe = interpolateWaypoints(
            waypoints = listOf(
                14f to 8f,
                14f to 34f,
                14f to 20f,
                26f to 18f,
                30f to 26f,
                30f to 34f,
                40f to 28f,
                48f to 24f,
                44f to 18f,
                38f to 24f,
                42f to 33f,
                54f to 31f
            ),
            startTimeMs = 1_000L,
            stepMs = 7L,
            samplesPerSegment = 4
        )
        assertNull("Cursive 'he' must not trigger scribble (standard)", PenGestureDetector.detectScribble(cursiveHe, compactMode = false))
        assertNull("Cursive 'he' must not trigger scribble (compact cell)", PenGestureDetector.detectScribble(cursiveHe, compactMode = true))

        // Printed "it" strokes in a compact 100x40px cell at 144Hz
        val iStem = interpolateWaypoints(listOf(22f to 16f, 22f to 34f), startTimeMs = 2_000L, stepMs = 7L, samplesPerSegment = 6)
        val iDot = makeStroke(listOf(22f to 10f, 22.5f to 10.5f), startTimeMs = 2_120L, stepMs = 7L)
        val tStem = interpolateWaypoints(listOf(38f to 8f, 38f to 34f, 43f to 34f), startTimeMs = 2_220L, stepMs = 7L, samplesPerSegment = 5)
        val tCross = interpolateWaypoints(listOf(32f to 18f, 46f to 18f), startTimeMs = 2_380L, stepMs = 7L, samplesPerSegment = 6)

        listOf(iStem, iDot, tStem, tCross).forEach { stroke ->
            assertNull("Short word 'it' stroke must not trigger scribble (standard)", PenGestureDetector.detectScribble(stroke, compactMode = false))
            assertNull("Short word 'it' stroke must not trigger scribble (compact cell)", PenGestureDetector.detectScribble(stroke, compactMode = true))
        }

        // Cursive "it" as a single stroke
        val cursiveIt = interpolateWaypoints(
            waypoints = listOf(18f to 18f, 18f to 33f, 28f to 26f, 36f to 10f, 36f to 34f, 46f to 32f),
            startTimeMs = 3_000L,
            stepMs = 7L,
            samplesPerSegment = 4
        )
        assertNull("Cursive 'it' must not trigger scribble (compact cell)", PenGestureDetector.detectScribble(cursiveIt, compactMode = true))

        // Contrast: an intentional 144Hz 4-pass horizontal scratch-out (width = 30px >= 26px,
        // height <= 12px, 4 sweeps / 3 reversals) inside a populated cell IS detected and clears ONLY that cell
        val scribblePts = mutableListOf<InkPoint>()
        var t = 4_000L
        var x = 140f
        var y = 240f
        scribblePts.add(InkPoint(x, y, t))
        repeat(30) { idx -> x += 1.0f; y = 240.0f + idx * 0.05f; t += 7L; scribblePts.add(InkPoint(x, y, t)) }
        repeat(30) { idx -> x -= 1.0f; y = 242.5f + idx * 0.05f; t += 7L; scribblePts.add(InkPoint(x, y, t)) }
        repeat(30) { idx -> x += 1.0f; y = 245.0f + idx * 0.05f; t += 7L; scribblePts.add(InkPoint(x, y, t)) }
        repeat(30) { idx -> x -= 1.0f; y = 247.5f + idx * 0.05f; t += 7L; scribblePts.add(InkPoint(x, y, t)) }

        val scribbleStroke = InkStroke(colorArgb = INK_COLOR, strokeWidth = STROKE_WIDTH, points = scribblePts)
        val scribbleBounds = PenGestureDetector.detectScribble(scribbleStroke, compactMode = true)
        assertNotNull("Intentional 4-pass cell scratch-out must still be detected", scribbleBounds)
        assertTrue("4-pass scratch-out width must be >= 26px", scribbleBounds!!.width >= 26f)
        assertTrue("4-pass scratch-out height must be <= 12px", scribbleBounds.height <= 12f)

        val repo = InMemoryNoteRepository()
        val recognizer = object : HandwritingRecognitionService {
            override val languageTag: String = "en-US"
            override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>): Result<String> = Result.success("")
            override suspend fun recognizeTableCells(table: DetectedTable, strokes: List<InkStroke>): Map<Pair<Int, Int>, String> = emptyMap()
        }
        val coordinator = NotesCoordinator(repo, recognizer, stubAiService())
        val note = coordinator.createNewNote(initialTitle = "Scribble Clear UAT")
        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(2, 2, mapOf((0 to 0) to "it", (0 to 1) to "he")),
            posX = 100f,
            posY = 200f,
            widthDp = 240f,
            heightDp = 120f
        )

        val cleared = coordinator.clearTableCellAt(
            centerX = scribbleBounds.centerX,
            centerY = scribbleBounds.centerY,
            density = TABLET_DENSITY
        )
        assertTrue("Intentional scratch-out should clear targeted cell (0,0)", cleared)
        val updatedTable = CanvasTableData.decode(
            repo.getAllAttachmentsSnapshot().single { it.type == AttachmentType.TABLE.name }.uriOrUrl
        )
        assertEquals("", updatedTable.cells[0][0])
        assertEquals("he", updatedTable.cells[0][1])
    }

    // =========================================================================
    // UAT 03: Hand-drawn 2x2 table counts 2x2 (not 3x4) and snaps cleanly
    // =========================================================================
    @Test
    fun uat03_handDrawn2x2Table_counts2x2Not3x4AndSnapsCleanly() = runTest {
        // Outer box [100..500] x [120..360] (400x240px) + 1 interior H divider (y=240) + 1 interior V divider (x=300)
        val topBorder = interpolateWaypoints(listOf(100f to 120f, 300f to 122f, 500f to 119f), startTimeMs = 1000L)
        val bottomBorder = interpolateWaypoints(listOf(102f to 360f, 300f to 358f, 498f to 361f), startTimeMs = 1200L)
        val leftBorder = interpolateWaypoints(listOf(100f to 120f, 102f to 240f, 100f to 360f), startTimeMs = 1400L)
        val rightBorder = interpolateWaypoints(listOf(500f to 120f, 498f to 240f, 500f to 360f), startTimeMs = 1600L)
        val midHorizontal = interpolateWaypoints(listOf(104f to 240f, 300f to 242f, 496f to 239f), startTimeMs = 1800L)
        val midVertical = interpolateWaypoints(listOf(300f to 122f, 298f to 240f, 302f to 358f), startTimeMs = 2000L)

        val handDrawnStrokes = listOf(topBorder, bottomBorder, leftBorder, rightBorder, midHorizontal, midVertical)
        val detected = HandDrawnTableDetector.detectTable(handDrawnStrokes)

        assertNotNull("Hand-drawn 2x2 grid must be detected", detected)
        assertEquals("Hand-drawn 2x2 table must report exactly 2 rows (not 3)", 2, detected!!.rows)
        assertEquals("Hand-drawn 2x2 table must report exactly 2 cols (not 4)", 2, detected.cols)
        assertEquals(6, detected.gridStrokeIndices.size)

        val repo = InMemoryNoteRepository()
        val recognizer = object : HandwritingRecognitionService {
            override val languageTag: String = "en-US"
            override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>): Result<String> = Result.success("")
            override suspend fun recognizeTableCells(table: DetectedTable, strokes: List<InkStroke>): Map<Pair<Int, Int>, String> = emptyMap()
        }
        val coordinator = NotesCoordinator(repo, recognizer, stubAiService())
        coordinator.createNewNote(initialTitle = "UAT-03 Hand-Drawn Table")
        handDrawnStrokes.forEach { coordinator.addStroke(it) }

        val snapResult = coordinator.convertDetectedTableToCanvasTable(density = TABLET_DENSITY)
        assertTrue("Table snap must succeed", snapResult.isSuccess)
        assertEquals("Table (2 × 2)", snapResult.getOrNull())

        val tableAtt = repo.getAllAttachmentsSnapshot().single { it.type == AttachmentType.TABLE.name }
        val tableData = CanvasTableData.decode(tableAtt.uriOrUrl)
        assertEquals(2, tableData.rows)
        assertEquals(2, tableData.cols)
        assertTrue("Snapped widthDp should fit cleanly", tableAtt.widthDp in 200f..820f)
        assertTrue("Snapped heightDp should fit cleanly", tableAtt.heightDp in 120f..700f)
        assertTrue("Grid strokes should be cleared after snapping", coordinator.uiState.value.strokes.isEmpty())
    }

    // =========================================================================
    // UAT 04: Multi-cell table handwriting converts each cell independently
    // =========================================================================
    @Test
    fun uat04_multiCellTableHandwriting_convertsEachCellIndependently() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizedCellCenters = mutableListOf<Pair<Float, Float>>()

        // 2x2 table at (80, 160), 320dp x 160dp on density=2.0f -> 640x320 px
        // Col 0: [80..400), Col 1: [400..720]
        // Row 0: [160..320), Row 1: [320..480]
        val recognizer = object : HandwritingRecognitionService {
            override val languageTag: String = "en-US"
            override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>): Result<String> {
                val box = strokes.first().boundingBox()!!
                recognizedCellCenters.add(box.centerX to box.centerY)
                val text = when {
                    box.centerX < 400f && box.centerY < 320f -> "Task"
                    box.centerX >= 400f && box.centerY < 320f -> "Owner"
                    box.centerX < 400f && box.centerY >= 320f -> "UAT Sign-Off"
                    else -> "Unexpected"
                }
                return Result.success(text)
            }

            override suspend fun recognizeTableCells(table: DetectedTable, strokes: List<InkStroke>): Map<Pair<Int, Int>, String> = emptyMap()
        }

        val coordinator = NotesCoordinator(repo, recognizer, stubAiService())
        val note = coordinator.createNewNote(initialTitle = "UAT-04 Multi-Cell", initialBody = "Header text")
        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(2, 2),
            posX = 80f,
            posY = 160f,
            widthDp = 320f,
            heightDp = 160f
        )

        // Write strokes in (0,0), (0,1), and (1,0), leaving (1,1) empty
        coordinator.addStroke(makeStroke(listOf(140f to 220f, 180f to 220f, 160f to 260f), startTimeMs = 1000L))
        coordinator.addStroke(makeStroke(listOf(460f to 220f, 520f to 220f, 490f to 260f), startTimeMs = 1200L))
        coordinator.addStroke(makeStroke(listOf(140f to 380f, 220f to 380f, 180f to 420f), startTimeMs = 1400L))

        val result = coordinator.commitHandwritingPreview(
            insertAtOffset = null,
            isMathMode = false,
            targetStrokeIndices = null,
            density = TABLET_DENSITY
        )
        assertTrue(result.isSuccess)
        assertEquals("Each populated cell must be recognized independently", 3, recognizedCellCenters.size)

        val tableAtt = repo.getAllAttachmentsSnapshot().single { it.type == AttachmentType.TABLE.name }
        val decoded = CanvasTableData.decode(tableAtt.uriOrUrl)
        assertEquals("Task", decoded.cells[0][0])
        assertEquals("Owner", decoded.cells[0][1])
        assertEquals("UAT Sign-Off", decoded.cells[1][0])
        assertEquals("", decoded.cells[1][1])
        assertEquals("Header text", coordinator.uiState.value.body)
        assertTrue(coordinator.uiState.value.strokes.isEmpty())
    }

    // =========================================================================
    // UAT 05: Local AI catalog has ungated Qwen models & symmetric fallback
    // =========================================================================
    @Test
    fun uat05_localAiCatalogHasUngatedQwenModelsAndSymmetricFallback() = runTest {
        val models = LocalLlmCatalog.MODELS
        assertTrue("Catalog must include at least 3 models", models.size >= 3)

        val qwen05b = LocalLlmCatalog.findById(LocalLlmCatalog.QWEN25_05B_ID)
        val qwen15b = LocalLlmCatalog.findById(LocalLlmCatalog.QWEN25_15B_ID)
        val smol135m = LocalLlmCatalog.findById(LocalLlmCatalog.SMOLLM_135M_ID)
        assertNotNull("Qwen 2.5 0.5B must exist in catalog", qwen05b)
        assertNotNull("Qwen 2.5 1.5B must exist in catalog", qwen15b)
        assertNotNull("SmolLM 135M must exist in catalog", smol135m)

        // Verify ungated litert-community Hugging Face .task URLs
        models.forEach { spec ->
            assertTrue("Model URL must use ungated litert-community repo: ${spec.downloadUrl}",
                spec.downloadUrl.startsWith("https://huggingface.co/litert-community/"))
            assertTrue("Model URL must resolve direct file: ${spec.downloadUrl}",
                spec.downloadUrl.contains("/resolve/main/"))
            assertTrue("Model URL must end with .task: ${spec.downloadUrl}",
                spec.downloadUrl.endsWith(".task"))
            assertFalse("Must not point to gated Meta Llama repo", spec.downloadUrl.contains("meta-llama", ignoreCase = true))
        }
        assertEquals("Qwen 2.5 1.5B must advertise 4K context for Idea Tab Pro Gen 2", 4096, qwen15b!!.contextTokens)
        assertEquals(8000, LocalLlmPromptFormatter.maxBodyCharsForContext(qwen15b.contextTokens))

        var localCalls = 0
        var cloudCalls = 0
        var localShouldFail = false

        val fakeLocal = object : AiAssistantService {
            override suspend fun askAboutNote(noteTitle: String, noteBody: String, userPrompt: String): Result<String> {
                localCalls++
                return if (localShouldFail) Result.failure(IllegalStateException("Local GPU OOM")) else Result.success("LOCAL_OK")
            }

            override suspend fun polishHandwriting(rawOcrText: String, isMarkdownTable: Boolean): Result<String> {
                localCalls++
                return Result.success("LOCAL_POLISH")
            }
        }
        val fakeCloud = object : AiAssistantService {
            override suspend fun askAboutNote(noteTitle: String, noteBody: String, userPrompt: String): Result<String> {
                cloudCalls++
                return Result.success("CLOUD_OK")
            }

            override suspend fun polishHandwriting(rawOcrText: String, isMarkdownTable: Boolean): Result<String> {
                cloudCalls++
                return Result.success("CLOUD_POLISH")
            }
        }

        // 1. LOCAL_ON_DEVICE without local model -> falls back to Cloud when API key exists
        val localMissingRouter = RoutingAiAssistantClient(
            localClient = fakeLocal,
            cloudClient = fakeCloud,
            backendModeProvider = { AiBackendMode.LOCAL_ON_DEVICE },
            isLocalModelInstalledProvider = { false },
            hasCloudApiKeyProvider = { true }
        )
        assertEquals("CLOUD_OK", localMissingRouter.askAboutNote("T", "B", "Q").getOrThrow())
        assertEquals(1, cloudCalls)
        assertEquals(0, localCalls)

        // 2. GEMINI_CLOUD without API key -> returns MissingApiKeyException naming active provider (no silent Local AI fallback in v2.8.7)
        val cloudMissingRouter = RoutingAiAssistantClient(
            localClient = fakeLocal,
            cloudClient = fakeCloud,
            backendModeProvider = { AiBackendMode.GEMINI_CLOUD },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { false },
            cloudProviderNameProvider = { CloudAiProvider.GEMINI.displayName }
        )
        val missingKeyAsk = cloudMissingRouter.askAboutNote("T", "B", "Q")
        assertTrue(missingKeyAsk.isFailure)
        assertTrue(missingKeyAsk.exceptionOrNull() is MissingApiKeyException)
        assertTrue(missingKeyAsk.exceptionOrNull()?.message.orEmpty().contains("Google Gemini"))
        val missingKeyPolish = cloudMissingRouter.polishHandwriting("raw text")
        assertTrue(missingKeyPolish.isFailure)
        assertTrue(missingKeyPolish.exceptionOrNull() is MissingApiKeyException)
        assertEquals(0, localCalls)

        // 3. LOCAL_ON_DEVICE runtime failure -> falls back to Cloud when key is available
        localShouldFail = true
        val localFailureRouter = RoutingAiAssistantClient(
            localClient = fakeLocal,
            cloudClient = fakeCloud,
            backendModeProvider = { AiBackendMode.LOCAL_ON_DEVICE },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { true }
        )
        assertEquals("CLOUD_OK", localFailureRouter.askAboutNote("T", "B", "Q").getOrThrow())
        assertEquals(2, cloudCalls)

        // 4. Neither backend configured -> actionable NoAiBackendConfiguredException
        val unconfiguredRouter = RoutingAiAssistantClient(
            localClient = fakeLocal,
            cloudClient = fakeCloud,
            backendModeProvider = { AiBackendMode.LOCAL_ON_DEVICE },
            isLocalModelInstalledProvider = { false },
            hasCloudApiKeyProvider = { false }
        )
        val noBackendResult = unconfiguredRouter.askAboutNote("T", "B", "Q")
        assertTrue(noBackendResult.isFailure)
        assertTrue(noBackendResult.exceptionOrNull() is NoAiBackendConfiguredException)
    }

    // =========================================================================
    // UAT 06: E-Ink mode frontlight tones meet high-contrast paper readability
    // =========================================================================
    @Test
    fun uat06_eInkModeAllFrontlightTonesMeetHighContrastPaperReadability() {
        assertEquals(3, EInkTone.entries.size)
        val inkLum = EInkPalette.relativeLuminance(EInkPalette.INK_PRIMARY)
        assertTrue("Primary ink luminance must be deep charcoal (< 0.05)", inkLum < 0.05)

        for (tone in EInkTone.entries) {
            val paperLum = EInkPalette.relativeLuminance(tone.paperBg)
            val primaryOnPaper = EInkPalette.contrastRatio(EInkPalette.INK_PRIMARY, tone.paperBg)
            val primaryOnCard = EInkPalette.contrastRatio(EInkPalette.INK_PRIMARY, tone.cardBg)
            val secondaryOnPaper = EInkPalette.contrastRatio(EInkPalette.INK_SECONDARY, tone.paperBg)

            assertTrue("${tone.label} paper must stay bright matte (> 0.65 luminance)", paperLum > 0.65)
            assertTrue("${tone.label} primary ink on paper must meet WCAG AAA (>= 7.0), was $primaryOnPaper", primaryOnPaper >= 7.0)
            assertTrue("${tone.label} primary ink on card must meet WCAG AAA (>= 7.0), was $primaryOnCard", primaryOnCard >= 7.0)
            assertTrue("${tone.label} secondary ink on paper must meet WCAG AA (>= 4.5), was $secondaryOnPaper", secondaryOnPaper >= 4.5)
        }

        // Tone cycling wraps cleanly: PAPER -> WARM -> AMBER -> PAPER
        assertEquals(EInkTone.WARM, EInkTone.PAPER.next())
        assertEquals(EInkTone.AMBER, EInkTone.WARM.next())
        assertEquals(EInkTone.PAPER, EInkTone.AMBER.next())

        // Display preference toggles remain isolated and reversible
        val defaults = WorkspaceDisplayPrefs()
        assertFalse(defaults.eInkMode)
        assertTrue(defaults.minimalistMode)
        val toggled = defaults.toggleEInk().toggleMinimalist()
        assertTrue(toggled.eInkMode)
        assertFalse(toggled.minimalistMode)
    }

    // =========================================================================
    // UAT 07: Backup/restore preserves notes + tables & detects metadata tampering
    // =========================================================================
    @Test
    fun uat07_backupRestorePreservesNotesTablesAndDetectsMetadataTampering() = runTest {
        val sourceRepo = InMemoryNoteRepository()
        val dummyRecognizer = object : HandwritingRecognitionService {
            override val languageTag: String = "en-US"
            override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>): Result<String> = Result.success("")
            override suspend fun recognizeTableCells(table: DetectedTable, strokes: List<InkStroke>): Map<Pair<Int, Int>, String> = emptyMap()
        }
        val sourceCoordinator = NotesCoordinator(sourceRepo, dummyRecognizer, stubAiService())

        val note = sourceCoordinator.createNewNote(
            initialTitle = "Q4 Architecture Review",
            initialBody = "Key decisions for v2.8.4 release.",
            folder = "Work"
        )
        sourceCoordinator.updatePaperTemplate(PaperTemplate.CORNELL)
        sourceCoordinator.togglePagedMode()
        sourceCoordinator.addStroke(makeStroke(listOf(40f to 60f, 120f to 60f), startTimeMs = 1000L))
        sourceCoordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(
                rows = 2,
                cols = 2,
                cellTexts = mapOf((0 to 0) to "Item", (0 to 1) to "Status", (1 to 0) to "UAT", (1 to 1) to "PASS")
            ),
            posX = 96f,
            posY = 180f,
            widthDp = 340f,
            heightDp = 160f
        )

        val backupJson = sourceCoordinator.createBackupJson()
        val metadata = BackupCodec.inspect(backupJson).getOrThrow()
        assertTrue("Backup checksum must be verified", metadata.checksumVerified)
        assertEquals(1, metadata.noteCount)
        assertEquals(1, metadata.attachmentCount)

        // Restore into a clean repository
        val restoredRepo = InMemoryNoteRepository()
        val restoredCoordinator = NotesCoordinator(restoredRepo, dummyRecognizer, stubAiService())
        val restoreResult = restoredCoordinator.restoreFromBackupJson(backupJson)
        assertTrue("Backup restore must succeed", restoreResult.isSuccess)

        val restoredNote = restoredRepo.getAllNotesSnapshot().single()
        assertEquals("Q4 Architecture Review", restoredNote.title)
        assertEquals("Key decisions for v2.8.4 release.", restoredNote.body)
        assertEquals("Work", restoredNote.folder)
        assertEquals(PaperTemplate.CORNELL.name, restoredNote.paperTemplate)
        assertTrue(restoredNote.isPaged)
        assertEquals(1, StrokeJsonCodec.decode(restoredNote.inkStrokesJson).size)

        val restoredTableAtt = restoredRepo.getAllAttachmentsSnapshot().single { it.type == AttachmentType.TABLE.name }
        val restoredTable = CanvasTableData.decode(restoredTableAtt.uriOrUrl)
        assertEquals("Item", restoredTable.cells[0][0])
        assertEquals("Status", restoredTable.cells[0][1])
        assertEquals("UAT", restoredTable.cells[1][0])
        assertEquals("PASS", restoredTable.cells[1][1])

        // Metadata tampering (modifying folder without updating SHA-256 checksum) must be rejected
        val tamperedJson = backupJson.replace("\"folder\": \"Work\"", "\"folder\": \"Tampered\"")
        assertTrue("Tampered JSON must differ from original", tamperedJson != backupJson)
        try {
            BackupCodec.decode(tamperedJson)
            fail("Expected BackupCodecException on tampered metadata checksum")
        } catch (expected: BackupCodecException) {
            assertTrue(expected.message.orEmpty().contains("checksum", ignoreCase = true))
        }

        val tamperedRestore = restoredCoordinator.restoreFromBackupJson(tamperedJson)
        assertTrue("Tampered backup restore must fail", tamperedRestore.isFailure)
        assertEquals("Work", restoredRepo.getAllNotesSnapshot().single().folder)
    }

    // =========================================================================
    // UAT 08: Zoom, resize, and text formatting behave predictably without glitches
    // =========================================================================
    @Test
    fun uat08_zoomResizeAndTextFormatting_behavePredictablyWithoutGlitches() {
        // 1. Zoom clamping, focal-point pinch math, and labels
        assertEquals(CanvasZoomHelper.MIN_ZOOM, CanvasZoomHelper.clampZoom(0.1f), 0.0001f)
        assertEquals(CanvasZoomHelper.MAX_ZOOM, CanvasZoomHelper.clampZoom(9.5f), 0.0001f)
        assertEquals(CanvasZoomHelper.DEFAULT_ZOOM, CanvasZoomHelper.clampZoom(Float.NaN), 0.0001f)
        assertEquals("150%", CanvasZoomHelper.zoomPercentLabel(1.5f))

        val focusScreenX = 320f
        val oldScrollX = 180f
        val oldZoom = 1.0f
        val newZoom = 2.0f
        val (docBeforeX, _) = CanvasZoomHelper.screenToDoc(focusScreenX, 0f, oldScrollX, 0f, oldZoom)
        val newScrollX = CanvasZoomHelper.computePinchScrollOffset(focusScreenX, oldScrollX, oldZoom, newZoom)
        val (docAfterX, _) = CanvasZoomHelper.screenToDoc(focusScreenX, 0f, newScrollX, 0f, newZoom)
        assertTrue("Pinch-to-zoom must keep document focus anchored under fingers", abs(docBeforeX - docAfterX) < 0.01f)

        // 2. Floating image & table resize/position clamping
        val (clampedW, clampedH) = ImageTransformHelper.clampSizeDp(Float.NaN, 1200f)
        assertEquals(320f, clampedW, 0.01f)
        assertEquals(ImageTransformHelper.DEFAULT_MAX_HEIGHT_DP, clampedH, 0.01f)

        val (clampedX, clampedY) = ImageTransformHelper.clampPosition(-45f, -12f, maxWidthPx = 1000f)
        assertEquals(0f, clampedX, 0.01f)
        assertEquals(0f, clampedY, 0.01f)

        val tableBounds = CanvasTableGeometry.resolveBoundsPx(
            posX = -10f,
            posY = 50f,
            widthDp = 40f, // below MIN_WIDTH_DP (180f)
            heightDp = 2000f, // above MAX_HEIGHT_DP (1200f)
            density = TABLET_DENSITY
        )
        assertEquals(0f, tableBounds.left, 0.01f)
        assertEquals(50f, tableBounds.top, 0.01f)
        assertEquals(CanvasTableGeometry.MIN_WIDTH_DP * TABLET_DENSITY, tableBounds.width, 0.01f)
        assertEquals(CanvasTableGeometry.MAX_HEIGHT_DP * TABLET_DENSITY, tableBounds.height, 0.01f)

        // 3. Text formatting: bullets, checklist cycle, indent/outdent, caret word insert, scribble word erase
        val bulleted = TextFormattingHelper.toggleBulletList("Alpha\nBeta", 0, 10)
        assertEquals("• Alpha\n• Beta", bulleted.text)
        val unbulleted = TextFormattingHelper.toggleBulletList(bulleted.text, 0, bulleted.text.length)
        assertEquals("Alpha\nBeta", unbulleted.text)

        val checked1 = TextFormattingHelper.toggleChecklist("Ship v2.8.4", 0, 11)
        assertEquals("☐ Ship v2.8.4", checked1.text)
        val checked2 = TextFormattingHelper.toggleChecklist(checked1.text, 0, checked1.text.length)
        assertEquals("☑ Ship v2.8.4", checked2.text)
        val checked3 = TextFormattingHelper.toggleChecklist(checked2.text, 0, checked2.text.length)
        assertEquals("Ship v2.8.4", checked3.text)

        val indented = TextFormattingHelper.indentLines("Line 1", 0, 6)
        assertEquals("    Line 1", indented.text)
        val outdented = TextFormattingHelper.outdentLines(indented.text, 0, indented.text.length)
        assertEquals("Line 1", outdented.text)

        val inserted = TextFormattingHelper.insertWordsAt("Hello world", 5, "IdeaNotes")
        assertEquals("Hello IdeaNotes world", inserted.text)

        val erased = TextFormattingHelper.eraseWordRange("Hello noisy world", 7, 10)
        assertEquals("Hello world", erased.text)
    }

    // =========================================================================
    // UAT 09: Writing "this is so good" in a compact table cell never triggers
    //         false scribble-to-erase on curved 's', 'o', 'g', 'd' letters
    // =========================================================================
    @Test
    fun uat09_writingThisIsSoGoodInTableCell_neverDeletesDueToScribble() = runTest {
        val repo = InMemoryNoteRepository()
        var recognizedLetterCount = 0
        var recognizedDotCount = 0

        val recognizer = object : HandwritingRecognitionService {
            override val languageTag: String = "en-US"
            override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>): Result<String> {
                val letterStrokes = strokes.count { s ->
                    val b = s.boundingBox()
                    b != null && (b.width >= 6f || b.height >= 6f)
                }
                val dotStrokes = strokes.count { s ->
                    val b = s.boundingBox()
                    b != null && b.width < 6f && b.height < 6f
                }
                recognizedLetterCount = letterStrokes
                recognizedDotCount = dotStrokes
                return Result.success(
                    if (letterStrokes == 13 && dotStrokes >= 2) {
                        "this is so good"
                    } else {
                        "incomplete($letterStrokes,$dotStrokes)"
                    }
                )
            }

            override suspend fun recognizeTableCells(
                table: DetectedTable,
                strokes: List<InkStroke>
            ): Map<Pair<Int, Int>, String> = emptyMap()
        }

        val coordinator = NotesCoordinator(repo, recognizer, stubAiService())
        val detector = StylusDoubleTapDetector()
        val note = coordinator.createNewNote(
            initialTitle = "UAT-09 Compact Cell Scribble Safety",
            initialBody = "Original note body"
        )

        // 3x3 table at (100, 200), 360dp x 150dp at density 2.0f -> 720x300 px
        // Target compact cell (row=1, col=1): x in [340..580], y in [300..400]
        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(3, 3),
            posX = 100f,
            posY = 200f,
            widthDp = 360f,
            heightDp = 150f
        )

        suspend fun cellValue(row: Int, col: Int): String {
            val tableAtt = repo.getAllAttachmentsSnapshot().single { it.type == AttachmentType.TABLE.name }
            return CanvasTableData.decode(tableAtt.uriOrUrl).cells[row][col]
        }

        // Write "this is so good" (including curved 's', 'o', 'g', 'd') at 144Hz inside cell (1, 1)
        val phraseStrokes: List<Pair<String, InkStroke>> = listOf(
            // "this"
            "t-stem" to interpolateWaypoints(listOf(356f to 330f, 356f to 360f), startTimeMs = 1_000L),
            "t-cross" to interpolateWaypoints(listOf(350f to 340f, 362f to 340f), startTimeMs = 1_120L),
            "h" to interpolateWaypoints(
                listOf(366f to 330f, 366f to 360f, 366f to 348f, 373f to 344f, 376f to 350f, 376f to 360f),
                startTimeMs = 1_240L
            ),
            "i1-stem" to interpolateWaypoints(listOf(381f to 345f, 381f to 360f), startTimeMs = 1_400L),
            "i1-dot" to makeStroke(listOf(381f to 338f, 382f to 339f), startTimeMs = 1_500L, stepMs = 25L),
            "s1" to interpolateWaypoints(
                listOf(394f to 345f, 387f to 345f, 385f to 350f, 392f to 353f, 394f to 358f, 385f to 360f),
                startTimeMs = 1_650L
            ),
            // "is"
            "i2-stem" to interpolateWaypoints(listOf(408f to 345f, 408f to 360f), startTimeMs = 1_900L),
            "i2-dot" to makeStroke(listOf(408f to 338f, 409f to 339f), startTimeMs = 2_000L, stepMs = 25L),
            "s2" to interpolateWaypoints(
                listOf(424f to 345f, 416f to 345f, 414f to 350f, 422f to 353f, 424f to 358f, 414f to 360f),
                startTimeMs = 2_150L
            ),
            // "so"
            "s3" to interpolateWaypoints(
                listOf(454f to 344f, 442f to 344f, 439f to 350f, 451f to 354f, 454f to 360f, 440f to 361f),
                startTimeMs = 2_400L
            ),
            "o1" to interpolateWaypoints(
                listOf(464f to 345f, 458f to 348f, 458f to 356f, 464f to 360f, 470f to 356f, 470f to 348f, 464f to 345f),
                startTimeMs = 2_620L
            ),
            // "good"
            "g" to interpolateWaypoints(
                listOf(
                    496f to 345f, 486f to 346f, 484f to 353f, 490f to 359f, 496f to 354f,
                    496f to 345f, 496f to 368f, 492f to 374f, 484f to 373f, 488f to 366f
                ),
                startTimeMs = 2_850L
            ),
            "o2" to interpolateWaypoints(
                listOf(508f to 345f, 502f to 348f, 502f to 356f, 508f to 360f, 514f to 356f, 514f to 348f, 508f to 345f),
                startTimeMs = 3_120L
            ),
            "o3" to interpolateWaypoints(
                listOf(526f to 345f, 520f to 348f, 520f to 356f, 526f to 360f, 532f to 356f, 532f to 348f, 526f to 345f),
                startTimeMs = 3_350L
            ),
            "d" to interpolateWaypoints(
                listOf(548f to 346f, 540f to 346f, 538f to 353f, 542f to 360f, 548f to 357f, 548f to 330f, 548f to 360f),
                startTimeMs = 3_580L
            )
        )

        phraseStrokes.forEachIndexed { idx, (label, stroke) ->
            assertNull(
                "Stroke '$label' in 'this is so good' must never trigger scribble (compact cell)",
                PenGestureDetector.detectScribble(stroke, compactMode = true)
            )
            assertNull(
                "Stroke '$label' in 'this is so good' must never trigger scribble (standard)",
                PenGestureDetector.detectScribble(stroke, compactMode = false)
            )
            val res = dispatchPenStroke(detector, coordinator, stroke)
            assertTrue("Stroke '$label' must be preserved in cell ink", res.strokeCommitted)
            assertFalse("Writing '$label' must not trigger premature conversion", res.conversionTriggered)
            assertEquals("Zero ink strokes may be lost after '$label'", idx + 1, coordinator.uiState.value.strokes.size)
            assertEquals("Cell text must remain uncommitted while writing", "", cellValue(1, 1))
        }

        // Intentional double-tap inside cell (1, 1) commits the full phrase cleanly
        val tap1 = makeStroke(listOf(450f to 352f, 451f to 353f), startTimeMs = 4_000L, stepMs = 30L)
        val tap2 = makeStroke(listOf(454f to 354f, 455f to 355f), startTimeMs = 4_140L, stepMs = 30L)

        val tap1Res = dispatchPenStroke(detector, coordinator, tap1)
        assertEquals(TapEvaluationOutcome.FIRST_TAP, tap1Res.outcome)
        assertFalse(tap1Res.conversionTriggered)
        assertEquals("", cellValue(1, 1))

        val tap2Res = dispatchPenStroke(detector, coordinator, tap2)
        assertEquals(TapEvaluationOutcome.DOUBLE_TAP, tap2Res.outcome)
        assertTrue(tap2Res.conversionTriggered)
        assertTrue("Double-tap commit must succeed", tap2Res.conversionResult?.isSuccess == true)

        assertEquals("All 13 letter strokes must reach OCR intact", 13, recognizedLetterCount)
        assertTrue("Both 'i' dots must reach OCR intact", recognizedDotCount >= 2)
        assertEquals("this is so good", cellValue(1, 1))
        for (r in 0 until 3) {
            for (c in 0 until 3) {
                if (r == 1 && c == 1) continue
                assertEquals("Neighbor cell ($r,$c) must remain empty", "", cellValue(r, c))
            }
        }
        assertEquals("Original note body", coordinator.uiState.value.body)
        assertTrue("All cell strokes should clear cleanly after commit", coordinator.uiState.value.strokes.isEmpty())
    }

    // =========================================================================
    // UAT 10: v2.8.6 Free AI Providers & Live Web Search meet tablet UAC
    // =========================================================================
    @Test
    fun uat10_v286FreeAiProvidersAndLiveWebSearch_meetTabletAcceptanceCriteria() = runTest {
        // 1. Best free models exposed as 1-tap presets across all 7 providers
        assertEquals("gemini-3.5-flash-lite", AppSettingsStore.DEFAULT_GEMINI_MODEL)
        assertEquals(7, CloudAiProvider.entries.size)
        assertTrue("Web search should default ON for fresh installs", AppSettings().webSearchEnabled)

        assertTrue(CloudAiProvider.GEMINI.freeModels.any { it.id == "gemini-3.8-flash" })
        assertEquals("gemini-3.5-flash-lite", CloudAiProvider.GEMINI.defaultModel)
        assertFalse(CloudAiProvider.GEMINI.isOpenAiCompatible)

        assertTrue(CloudAiProvider.OPENROUTER.freeModels.any { it.id == "openrouter/free" })
        assertTrue(CloudAiProvider.OPENROUTER.freeModels.any { it.id == "deepseek/deepseek-r1:free" })
        assertTrue(CloudAiProvider.OPENROUTER.freeModels.any { it.id == "deepseek/deepseek-chat:free" })
        assertTrue(CloudAiProvider.OPENROUTER.isOpenAiCompatible)

        assertTrue(CloudAiProvider.NVIDIA_NIM.freeModels.any { it.id == "deepseek-ai/deepseek-v4-flash" })
        assertTrue(CloudAiProvider.NVIDIA_NIM.freeModels.any { it.id == "deepseek-ai/deepseek-r1" })
        assertTrue(CloudAiProvider.NVIDIA_NIM.isOpenAiCompatible)

        assertTrue(CloudAiProvider.GROQ.freeModels.any { it.id == "qwen/qwen3.8-27b" })
        assertTrue(CloudAiProvider.GROQ.freeModels.any { it.id == "openai/gpt-oss-120b" })
        assertTrue(CloudAiProvider.GROQ.freeModels.any { it.id == "openai/gpt-oss-20b" })
        assertTrue(CloudAiProvider.GROQ.isOpenAiCompatible)

        assertTrue(CloudAiProvider.DEEPSEEK_DIRECT.freeModels.any { it.id == "deepseek-flash" })
        assertTrue(CloudAiProvider.DEEPSEEK_DIRECT.isOpenAiCompatible)

        assertFalse("Custom/Ollama must not require an API key", CloudAiProvider.CUSTOM_OPENAI.requiresApiKey)
        assertTrue(CloudAiProvider.CUSTOM_OPENAI.freeModels.any { it.id == "deepseek-r1:8b" })
        val ollamaSettings = AppSettings(
            geminiApiKey = "",
            cloudProvider = CloudAiProvider.CUSTOM_OPENAI,
            cloudBaseUrl = ""
        )
        assertTrue("Custom/Ollama must be usable with blank API key", ollamaSettings.hasCloudConfig)
        assertEquals("http://localhost:11434/v1", ollamaSettings.effectiveCloudBaseUrl)

        // 2. URL scheme validation blocks non-http(s) URLs in custom OpenAI endpoints
        assertEquals(
            "https://openrouter.ai/api/v1/chat/completions",
            OpenAiPromptBuilder.resolveChatCompletionsUrl("https://openrouter.ai/api/v1/")
        )
        assertEquals(
            "http://localhost:11434/v1/chat/completions",
            OpenAiPromptBuilder.resolveChatCompletionsUrl("http://localhost:11434/v1/chat/completions")
        )
        listOf("", "   ", "file:///etc/passwd", "ftp://example.com/v1", "javascript:alert(1)").forEach { badUrl ->
            try {
                OpenAiPromptBuilder.resolveChatCompletionsUrl(badUrl)
                fail("Expected IllegalArgumentException for invalid base URL: '$badUrl'")
            } catch (_: IllegalArgumentException) {
                // expected
            }
        }

        // 3. Zero-key web search HTML & Wikipedia parsers + DeepSeek <think> tag stripping
        val sampleDdgHtml = """
            <a class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fdeveloper.android.com%2Fabout%2Fversions%2F16">Android 16 Release</a>
            <a class="result__snippet">Android 16 brings desktop windowing and stylus upgrades.</a>
        """.trimIndent()
        val ddgParsed = WebSearchParser.parseDuckDuckGoHtml(sampleDdgHtml, maxResults = 3)
        assertEquals(1, ddgParsed.size)
        assertEquals("https://developer.android.com/about/versions/16", ddgParsed.first().url)

        val sampleWikiJson = """{"query":{"search":[{"title":"Android 16","snippet":"Android 16 is the <span>sixteenth</span> major release."}]}}"""
        val wikiParsed = WebSearchParser.parseWikipediaSearchJson(sampleWikiJson, maxResults = 3)
        assertEquals(1, wikiParsed.size)
        assertEquals("https://en.wikipedia.org/wiki/Android_16", wikiParsed.first().url)

        val deepSeekJson = """{"choices":[{"message":{"content":"<think>internal reasoning</think>Final concise answer."}}]}"""
        assertEquals(
            "Final concise answer.",
            OpenAiResponseParser.parseChatCompletionResponse(deepSeekJson).getOrThrow()
        )

        // 4. Live Web Search works for Local AI & OpenAI-compatible Cloud, skips for Gemini native grounding,
        //    degrades gracefully offline, and NEVER runs during OCR handwriting polish
        var webSearchCalls = 0
        var shouldFailSearch = false
        val mockWebSearch = object : WebSearchService {
            override suspend fun search(query: String, maxResults: Int): Result<List<WebSearchResult>> {
                webSearchCalls++
                return if (shouldFailSearch) {
                    Result.failure(IOException("Device offline"))
                } else {
                    Result.success(
                        listOf(
                            WebSearchResult(
                                title = "Android 16 Overview",
                                snippet = "Released with adaptive tablet productivity features.",
                                url = "https://developer.android.com/16"
                            )
                        )
                    )
                }
            }
        }

        var lastLocalPrompt = ""
        var lastCloudPrompt = ""
        val fakeLocal = object : AiAssistantService {
            override suspend fun askAboutNote(noteTitle: String, noteBody: String, userPrompt: String): Result<String> {
                lastLocalPrompt = userPrompt
                return Result.success("Local grounded reply")
            }

            override suspend fun polishHandwriting(rawOcrText: String, isMarkdownTable: Boolean): Result<String> =
                Result.success("Polished OCR text")
        }
        val fakeCloud = object : AiAssistantService {
            override suspend fun askAboutNote(noteTitle: String, noteBody: String, userPrompt: String): Result<String> {
                lastCloudPrompt = userPrompt
                return Result.success("Cloud grounded reply")
            }

            override suspend fun polishHandwriting(rawOcrText: String, isMarkdownTable: Boolean): Result<String> =
                Result.success("Cloud polished OCR")
        }

        // 4a. Local AI + Live Web Search (zero API key)
        val localRouter = RoutingAiAssistantClient(
            localClient = fakeLocal,
            cloudClient = fakeCloud,
            backendModeProvider = { AiBackendMode.LOCAL_ON_DEVICE },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { false },
            webSearchService = mockWebSearch,
            webSearchEnabledProvider = { true },
            usesNativeCloudWebSearchProvider = { false },
            currentDateProvider = { "2026-12-12" }
        )
        val localReply = localRouter.askAboutNote("Tablet Note", "Body", "What is new in Android 16?").getOrThrow()
        assertEquals(1, webSearchCalls)
        assertTrue("Local prompt must contain live web results", lastLocalPrompt.contains("Live Web Search Results"))
        assertTrue("Local reply must include Sources footer", localReply.contains("Sources:\n- Android 16 Overview (https://developer.android.com/16)"))

        // 4b. OpenAI-compatible Cloud (OpenRouter/Groq/NIM/Ollama) + Live Web Search
        val openAiRouter = RoutingAiAssistantClient(
            localClient = fakeLocal,
            cloudClient = fakeCloud,
            backendModeProvider = { AiBackendMode.GEMINI_CLOUD },
            isLocalModelInstalledProvider = { false },
            hasCloudApiKeyProvider = { true },
            webSearchService = mockWebSearch,
            webSearchEnabledProvider = { true },
            usesNativeCloudWebSearchProvider = { false },
            currentDateProvider = { "2026-12-12" }
        )
        val openAiReply = openAiRouter.askAboutNote("Tablet Note", "Body", "What is new in Android 16?").getOrThrow()
        assertEquals(2, webSearchCalls)
        assertTrue("OpenAI-compatible cloud prompt must contain live web results", lastCloudPrompt.contains("Live Web Search Results"))
        assertTrue("OpenAI-compatible reply must include Sources footer", openAiReply.contains("Sources:\n- Android 16 Overview"))

        // 4c. Gemini uses native google_search grounding (skips client-side web search)
        val geminiRouter = RoutingAiAssistantClient(
            localClient = fakeLocal,
            cloudClient = fakeCloud,
            backendModeProvider = { AiBackendMode.GEMINI_CLOUD },
            isLocalModelInstalledProvider = { false },
            hasCloudApiKeyProvider = { true },
            webSearchService = mockWebSearch,
            webSearchEnabledProvider = { true },
            usesNativeCloudWebSearchProvider = { true },
            currentDateProvider = { "2026-12-12" }
        )
        val geminiReply = geminiRouter.askAboutNote("Tablet Note", "Body", "What is new in Android 16?").getOrThrow()
        assertEquals("Gemini native grounding must not trigger client-side web search", 2, webSearchCalls)
        assertTrue("Gemini prompt should carry date anchor", lastCloudPrompt.contains("Current Date: 2026-12-12"))
        assertTrue("Gemini prompt should preserve user question", lastCloudPrompt.contains("What is new in Android 16?"))
        assertFalse("Gemini native grounding must not inject client-side web search block", lastCloudPrompt.contains("Live Web Search Results"))
        assertEquals("Cloud grounded reply", geminiReply)

        val geminiGroundedPayload = GeminiPromptBuilder.buildRequestPayloadJson(
            noteTitle = "Note",
            noteBody = "Body",
            userPrompt = "Latest news",
            enableGoogleSearch = true
        )
        assertTrue("Gemini payload must include native google_search tool", geminiGroundedPayload.contains("\"google_search\""))
        val geminiNoSearchPayload = GeminiPromptBuilder.buildRequestPayloadJson(
            noteTitle = "Note",
            noteBody = "Body",
            userPrompt = "Polish OCR",
            enableGoogleSearch = false
        )
        assertFalse("Gemini payload without search must omit google_search tool", geminiNoSearchPayload.contains("\"google_search\""))

        val geminiGroundedResponse = """
            {
              "candidates": [{
                "content": {"parts": [{"text": "Gemini native grounded answer."}]},
                "groundingMetadata": {
                  "groundingChunks": [
                    {"web": {"uri": "https://blog.google/android", "title": "Google Blog"}}
                  ]
                }
              }]
            }
        """.trimIndent()
        val parsedGemini = GeminiResponseParser.parseGenerateContentResponse(geminiGroundedResponse).getOrThrow()
        assertTrue(parsedGemini.contains("Gemini native grounded answer."))
        assertTrue(parsedGemini.contains("Sources:\n- Google Blog (https://blog.google/android)"))

        // 4d. Graceful offline degradation when web search fails (still injects Current Date anchor in v2.8.7)
        shouldFailSearch = true
        val offlineReply = localRouter.askAboutNote("Tablet Note", "Body", "What is new in Android 16?").getOrThrow()
        assertEquals(3, webSearchCalls)
        assertTrue("Offline fallback must still inject Current Date anchor", lastLocalPrompt.contains("Current Date: 2026-12-12"))
        assertTrue("Offline fallback must preserve original userPrompt", lastLocalPrompt.contains("What is new in Android 16?"))
        assertFalse("Offline fallback must not fabricate web results", lastLocalPrompt.contains("Live Web Search Results"))
        assertEquals("Local grounded reply", offlineReply)

        // 4e. Web search NEVER runs during OCR handwriting polish or note-internal quick actions
        shouldFailSearch = false
        val callsBeforePolish = webSearchCalls
        val polished = localRouter.polishHandwriting("teh quik brwn fox").getOrThrow()
        assertEquals("Polished OCR text", polished)
        assertEquals("OCR handwriting polish must never invoke web search", callsBeforePolish, webSearchCalls)
        assertFalse(WebSearchContextBuilder.shouldSearchWeb(AiQuickAction.CLEAN_HANDWRITING.instruction))
        assertFalse(WebSearchContextBuilder.shouldSearchWeb(AiQuickAction.SUMMARIZE.instruction))
        assertFalse(WebSearchContextBuilder.shouldSearchWeb(AiQuickAction.ACTION_ITEMS.instruction))
        assertTrue(WebSearchContextBuilder.shouldSearchWeb("What is the current USD to INR rate?"))

        // 4f. CloudAiDispatcher routes GEMINI to geminiClient and OpenAI-compatible providers to openAiClient
        var activeProvider = CloudAiProvider.GEMINI
        var geminiHits = 0
        var openAiHits = 0
        val dispatcher = CloudAiDispatcher(
            providerProvider = { activeProvider },
            geminiClient = object : AiAssistantService {
                override suspend fun askAboutNote(noteTitle: String, noteBody: String, userPrompt: String): Result<String> {
                    geminiHits++
                    return Result.success("GEMINI")
                }
            },
            openAiClient = object : AiAssistantService {
                override suspend fun askAboutNote(noteTitle: String, noteBody: String, userPrompt: String): Result<String> {
                    openAiHits++
                    return Result.success("OPENAI")
                }
            }
        )
        assertEquals("GEMINI", dispatcher.askAboutNote("T", "B", "Q").getOrThrow())
        activeProvider = CloudAiProvider.OPENROUTER
        assertEquals("OPENAI", dispatcher.askAboutNote("T", "B", "Q").getOrThrow())
        activeProvider = CloudAiProvider.GROQ
        assertEquals("OPENAI", dispatcher.askAboutNote("T", "B", "Q").getOrThrow())
        assertEquals(1, geminiHits)
        assertEquals(2, openAiHits)
    }

    // =========================================================================
    // UAT 11: v2.8.7 "what day is today", OpenCode Zen preset, Gemini 4 Hydrogen,
    //         non-truncating grounded prompt, and explicit MissingApiKeyException
    // =========================================================================
    @Test
    fun uat11_v287WhatDayIsTodayAndOpenCodeZen_meetTabletAcceptanceCriteria() = runTest {
        // 1. OpenCode Zen preset & Gemini 4 Hydrogen model availability
        assertEquals(7, CloudAiProvider.entries.size)
        val openCode = CloudAiProvider.OPENCODE_ZEN
        assertEquals("OpenCode Zen", openCode.displayName)
        assertEquals("https://opencode.ai/zen/v1", openCode.defaultBaseUrl)
        assertEquals("deepseek-v4.1-flash-free", openCode.defaultModel)
        assertTrue(openCode.isOpenAiCompatible)
        assertTrue(openCode.requiresApiKey)
        val openCodeModelIds = openCode.freeModels.map { it.id }
        assertTrue(openCodeModelIds.contains("deepseek-v4.1-flash-free"))
        assertTrue(openCodeModelIds.contains("big-pickle"))
        assertTrue(openCodeModelIds.contains("mimo-v2.6-flash-free"))
        assertTrue(openCodeModelIds.contains("nemotron-3-ultra-free"))
        assertEquals(
            "https://opencode.ai/zen/v1/chat/completions",
            OpenAiPromptBuilder.resolveChatCompletionsUrl(openCode.defaultBaseUrl)
        )

        assertTrue(
            "GEMINI preset must include gemini-4-hydrogen",
            CloudAiProvider.GEMINI.freeModels.any { it.id == "gemini-4-hydrogen" }
        )
        assertTrue(
            "AVAILABLE_MODELS must include gemini-4-hydrogen",
            AppSettingsStore.AVAILABLE_MODELS.contains("gemini-4-hydrogen")
        )

        // CloudAiDispatcher routes OPENCODE_ZEN to OpenAI-compatible client
        var openAiCalls = 0
        var geminiCalls = 0
        val dispatcher = CloudAiDispatcher(
            providerProvider = { CloudAiProvider.OPENCODE_ZEN },
            geminiClient = object : AiAssistantService {
                override suspend fun askAboutNote(noteTitle: String, noteBody: String, userPrompt: String): Result<String> {
                    geminiCalls++
                    return Result.success("GEMINI")
                }
            },
            openAiClient = object : AiAssistantService {
                override suspend fun askAboutNote(noteTitle: String, noteBody: String, userPrompt: String): Result<String> {
                    openAiCalls++
                    return Result.success("OPENCODE_ZEN_OK")
                }
            }
        )
        assertEquals("OPENCODE_ZEN_OK", dispatcher.askAboutNote("T", "B", "Q").getOrThrow())
        assertEquals(1, openAiCalls)
        assertEquals(0, geminiCalls)

        // 2. LocalLlmPromptFormatter.buildCompactPrompt does not truncate grounded prompts at 600 chars
        //    and switches away from "offline note assistant" when date/web context is present
        val longWebResults = (1..5).map { idx ->
            WebSearchResult(
                title = "Calendar Reference $idx",
                snippet = "Detailed live calendar and weekday verification entry #$idx with extra context to exceed 600 characters comfortably.",
                url = "https://example.com/cal/$idx"
            )
        }
        val groundedWhatDayPrompt = WebSearchContextBuilder.buildGroundedPrompt(
            userPrompt = "what day is today",
            results = longWebResults,
            currentDateIso = "Sunday, December 13, 2026"
        )
        assertTrue("Test grounded prompt should exceed legacy 600-char cap", groundedWhatDayPrompt.length > 700)

        val compactGrounded1280 = LocalLlmPromptFormatter.buildCompactPrompt(
            noteTitle = "Daily Notes",
            noteBody = "Quick scratchpad",
            userPrompt = groundedWhatDayPrompt,
            contextTokens = 1280
        )
        assertTrue("1280-context prompt must preserve Current Date", compactGrounded1280.contains("Current Date: Sunday, December 13, 2026"))
        assertTrue("1280-context prompt must preserve 'what day is today'", compactGrounded1280.contains("what day is today"))
        assertTrue("1280-context prompt must not truncate at 600 chars", compactGrounded1280.contains("[5] Calendar Reference 5"))
        assertFalse(
            "Grounded prompt must switch away from 'offline note assistant'",
            compactGrounded1280.contains("offline note assistant", ignoreCase = true)
        )
        assertTrue(
            "Grounded prompt must use helpful AI assistant preamble",
            compactGrounded1280.contains("helpful AI assistant", ignoreCase = true)
        )

        val dateOnlyPrompt = WebSearchContextBuilder.buildDateAnchoredPrompt(
            userPrompt = "what day is today",
            currentDateFull = "Sunday, December 13, 2026"
        )
        val compactDateOnly = LocalLlmPromptFormatter.buildCompactPrompt(
            noteTitle = "Daily Notes",
            noteBody = "Quick scratchpad",
            userPrompt = dateOnlyPrompt,
            contextTokens = 4096
        )
        assertFalse(
            "Date-anchored prompt must switch away from 'offline note assistant'",
            compactDateOnly.contains("offline note assistant", ignoreCase = true)
        )
        assertTrue(compactDateOnly.contains("Current Date: Sunday, December 13, 2026"))

        val ungroundedCompact = LocalLlmPromptFormatter.buildCompactPrompt(
            noteTitle = "Daily Notes",
            noteBody = "Quick scratchpad",
            userPrompt = "Summarize this note.",
            contextTokens = 1280
        )
        assertTrue(
            "Non-grounded note-internal request retains offline note assistant preamble",
            ungroundedCompact.contains("offline note assistant", ignoreCase = true)
        )

        // 3. RoutingAiAssistantClient injects full weekday + date (EEEE, MMMM d, yyyy) even offline
        var capturedOfflineLocalPrompt = ""
        val offlineWebSearch = object : WebSearchService {
            override suspend fun search(query: String, maxResults: Int): Result<List<WebSearchResult>> =
                Result.failure(IOException("Airplane mode"))
        }
        val capturingLocal = object : AiAssistantService {
            override suspend fun askAboutNote(noteTitle: String, noteBody: String, userPrompt: String): Result<String> {
                capturedOfflineLocalPrompt = userPrompt
                return Result.success("Today is Sunday, December 13, 2026.")
            }
        }
        val defaultDateOfflineRouter = RoutingAiAssistantClient(
            localClient = capturingLocal,
            cloudClient = stubAiService(),
            backendModeProvider = { AiBackendMode.LOCAL_ON_DEVICE },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { false },
            webSearchService = offlineWebSearch,
            webSearchEnabledProvider = { true },
            usesNativeCloudWebSearchProvider = { false }
        )
        val offlineDateReply = defaultDateOfflineRouter
            .askAboutNote("Daily Note", "", "what day is today")
            .getOrThrow()
        assertTrue(offlineDateReply.contains("2026"))
        val fullDateRegex = Regex(
            """Current Date: (Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday), [A-Z][a-z]+ \d{1,2}, \d{4}"""
        )
        assertTrue(
            "Default currentDateProvider must inject full EEEE, MMMM d, yyyy even offline; got: $capturedOfflineLocalPrompt",
            fullDateRegex.containsMatchIn(capturedOfflineLocalPrompt)
        )
        assertTrue(capturedOfflineLocalPrompt.contains("User Question: what day is today"))

        // 4. Cloud mode with no API key returns MissingApiKeyException naming active provider (no silent Local AI fallback)
        var localFallbackHits = 0
        val guardLocal = object : AiAssistantService {
            override suspend fun askAboutNote(noteTitle: String, noteBody: String, userPrompt: String): Result<String> {
                localFallbackHits++
                return Result.success("SHOULD_NOT_FALLBACK")
            }

            override suspend fun polishHandwriting(rawOcrText: String, isMarkdownTable: Boolean): Result<String> {
                localFallbackHits++
                return Result.success("SHOULD_NOT_FALLBACK")
            }
        }
        val openCodeNoKeyRouter = RoutingAiAssistantClient(
            localClient = guardLocal,
            cloudClient = stubAiService(),
            backendModeProvider = { AiBackendMode.GEMINI_CLOUD },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { false },
            cloudProviderNameProvider = { CloudAiProvider.OPENCODE_ZEN.displayName }
        )
        val askRes = openCodeNoKeyRouter.askAboutNote("Note", "Body", "what day is today")
        assertTrue("Cloud mode without key must fail instead of falling back to Local AI", askRes.isFailure)
        val askErr = askRes.exceptionOrNull()
        assertTrue("Expected MissingApiKeyException, got $askErr", askErr is MissingApiKeyException)
        assertTrue(
            "MissingApiKeyException must name active provider 'OpenCode Zen'",
            askErr?.message.orEmpty().contains("OpenCode Zen")
        )

        val polishRes = openCodeNoKeyRouter.polishHandwriting("raw ocr")
        assertTrue("Cloud polish without key must fail instead of falling back to Local AI", polishRes.isFailure)
        assertTrue(polishRes.exceptionOrNull() is MissingApiKeyException)
        assertTrue(polishRes.exceptionOrNull()?.message.orEmpty().contains("OpenCode Zen"))
        assertEquals("Local AI must never be invoked silently when Cloud mode lacks an API key", 0, localFallbackHits)
    }

    // =========================================================================
    // UAT 12: v2.8.8 Google Gemini default backend/model, Gemini 4 Neon preset,
    //         grounded retry + free-tier model fallback, and 429 detail cap
    // =========================================================================
    @Test
    fun uat12_v288GoogleGeminiDefaultAnd429Resilience_meetTabletAcceptanceCriteria() = runTest {
        // 1. Fresh-install defaults: GEMINI_CLOUD + CloudAiProvider.GEMINI + gemini-3.5-flash-lite
        val defaults = AppSettings()
        assertEquals(AiBackendMode.GEMINI_CLOUD, defaults.aiBackendMode)
        assertEquals(AiBackendMode.GEMINI_CLOUD, AiBackendMode.fromStoredName(null))
        assertEquals(AiBackendMode.GEMINI_CLOUD, AiBackendMode.fromStoredName("UNKNOWN_MODE"))
        assertEquals(CloudAiProvider.GEMINI, defaults.cloudProvider)
        assertEquals(CloudAiProvider.GEMINI, CloudAiProvider.fromStoredName(null))
        assertEquals("gemini-3.5-flash-lite", AppSettingsStore.DEFAULT_GEMINI_MODEL)
        assertEquals("gemini-3.5-flash-lite", CloudAiProvider.GEMINI.defaultModel)
        assertEquals("gemini-3.5-flash-lite", defaults.preferredModel)

        // 2. Gemini 4 Neon preset exposed in GEMINI.freeModels & AVAILABLE_MODELS
        assertTrue(
            "CloudAiProvider.GEMINI.freeModels must include gemini-4-neon",
            CloudAiProvider.GEMINI.freeModels.any { it.id == "gemini-4-neon" }
        )
        assertTrue(
            "AppSettingsStore.AVAILABLE_MODELS must include gemini-4-neon",
            AppSettingsStore.AVAILABLE_MODELS.contains("gemini-4-neon")
        )
        assertEquals(
            listOf("gemini-3.5-flash-lite", "gemini-3.6-flash", "gemini-3.8-flash", "gemini-2.5-flash"),
            GeminiAssistantClient.FREE_TIER_FALLBACK_MODELS
        )

        data class RecordedCall(val url: String, val body: String)

        fun buildMockHttpClient(
            handler: (callIndex: Int, url: String, body: String) -> Pair<Int, String>
        ): Pair<OkHttpClient, MutableList<RecordedCall>> {
            val recorded = mutableListOf<RecordedCall>()
            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val req = chain.request()
                    val buf = Buffer()
                    req.body?.writeTo(buf)
                    val reqBody = buf.readUtf8()
                    val idx = recorded.size
                    val url = req.url.toString()
                    recorded.add(RecordedCall(url = url, body = reqBody))
                    val (code, respBody) = handler(idx, url, reqBody)
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message("HTTP $code")
                        .body(respBody.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build()
            return client to recorded
        }

        fun okGeminiJson(text: String): String =
            """{"candidates":[{"content":{"parts":[{"text":"$text"}]}}]}"""

        fun errGeminiJson(msg: String): String =
            """{"error":{"message":"$msg"}}"""

        // 3a. Grounded 429 retries non-grounded on same model and succeeds
        val (retry429Http, retry429Calls) = buildMockHttpClient { idx, _, _ ->
            if (idx == 0) 429 to errGeminiJson("Search grounding quota exceeded")
            else 200 to okGeminiJson("Recovered without grounding (429)")
        }
        val retry429Client = GeminiAssistantClient(
            apiKeyProvider = { "test-key" },
            modelProvider = { "gemini-3.5-flash-lite" },
            httpClient = retry429Http,
            webSearchEnabledProvider = { true }
        )
        assertEquals(
            "Recovered without grounding (429)",
            retry429Client.askAboutNote("Note", "Body", "Question").getOrThrow()
        )
        assertEquals(2, retry429Calls.size)
        assertTrue(retry429Calls[0].url.contains("/models/gemini-3.5-flash-lite:generateContent"))
        assertTrue(retry429Calls[0].body.contains("\"google_search\""))
        assertTrue(retry429Calls[1].url.contains("/models/gemini-3.5-flash-lite:generateContent"))
        assertFalse(retry429Calls[1].body.contains("\"google_search\""))

        // 3b. Grounded 400 (unsupported tool) retries non-grounded on same model and succeeds
        val (retry400Http, retry400Calls) = buildMockHttpClient { idx, _, _ ->
            if (idx == 0) 400 to errGeminiJson("google_search tool is not supported for this model")
            else 200 to okGeminiJson("Recovered without grounding (400)")
        }
        val retry400Client = GeminiAssistantClient(
            apiKeyProvider = { "test-key" },
            modelProvider = { "gemini-3.5-flash-lite" },
            httpClient = retry400Http,
            webSearchEnabledProvider = { true }
        )
        assertEquals(
            "Recovered without grounding (400)",
            retry400Client.askAboutNote("Note", "Body", "Question").getOrThrow()
        )
        assertEquals(2, retry400Calls.size)
        assertTrue(retry400Calls[0].body.contains("\"google_search\""))
        assertFalse(retry400Calls[1].body.contains("\"google_search\""))

        // 3c. Grounded 403 retries non-grounded on same model and succeeds
        val (retry403Http, retry403Calls) = buildMockHttpClient { idx, _, _ ->
            if (idx == 0) 403 to errGeminiJson("Search grounding not enabled for key")
            else 200 to okGeminiJson("Recovered without grounding (403)")
        }
        val retry403Client = GeminiAssistantClient(
            apiKeyProvider = { "test-key" },
            modelProvider = { "gemini-3.5-flash-lite" },
            httpClient = retry403Http,
            webSearchEnabledProvider = { true }
        )
        assertEquals(
            "Recovered without grounding (403)",
            retry403Client.askAboutNote("Note", "Body", "Question").getOrThrow()
        )
        assertEquals(2, retry403Calls.size)
        assertTrue(retry403Calls[0].body.contains("\"google_search\""))
        assertFalse(retry403Calls[1].body.contains("\"google_search\""))

        // 3d. Persistent 429 on primary model falls back across FREE_TIER_FALLBACK_MODELS
        val (fallback429Http, fallback429Calls) = buildMockHttpClient { _, url, _ ->
            if (url.contains("/models/gemini-3.6-flash:generateContent")) {
                200 to okGeminiJson("Fallback 3.6 flash succeeded")
            } else {
                429 to errGeminiJson("Quota exhausted for requested model")
            }
        }
        val fallback429Client = GeminiAssistantClient(
            apiKeyProvider = { "test-key" },
            modelProvider = { "gemini-3.8-flash" },
            httpClient = fallback429Http,
            webSearchEnabledProvider = { true }
        )
        assertEquals(
            "Fallback 3.6 flash succeeded",
            fallback429Client.askAboutNote("Note", "Body", "Question").getOrThrow()
        )
        // Call 0: gemini-3.8-flash (grounded), Call 1: gemini-3.8-flash (non-grounded),
        // Call 2: gemini-3.5-flash-lite (429), Call 3: gemini-3.6-flash (200)
        assertEquals(4, fallback429Calls.size)
        assertTrue(fallback429Calls[0].url.contains("/models/gemini-3.8-flash:generateContent"))
        assertTrue(fallback429Calls[1].url.contains("/models/gemini-3.8-flash:generateContent"))
        assertTrue(fallback429Calls[2].url.contains("/models/gemini-3.5-flash-lite:generateContent"))
        assertTrue(fallback429Calls[3].url.contains("/models/gemini-3.6-flash:generateContent"))
        assertFalse(fallback429Calls[2].body.contains("\"google_search\""))
        assertFalse(fallback429Calls[3].body.contains("\"google_search\""))

        // 3e. 404 on requested model (e.g. gemini-4-neon without AI Pro access) falls back to free-tier models
        val (fallback404Http, fallback404Calls) = buildMockHttpClient { _, url, _ ->
            if (url.contains("/models/gemini-4-neon:generateContent")) {
                404 to errGeminiJson("Model gemini-4-neon not found for this API key")
            } else {
                200 to okGeminiJson("Fallback from 404 succeeded")
            }
        }
        val fallback404Client = GeminiAssistantClient(
            apiKeyProvider = { "test-key" },
            modelProvider = { "gemini-4-neon" },
            httpClient = fallback404Http,
            webSearchEnabledProvider = { false }
        )
        assertEquals(
            "Fallback from 404 succeeded",
            fallback404Client.askAboutNote("Note", "Body", "Question").getOrThrow()
        )
        assertEquals(2, fallback404Calls.size)
        assertTrue(fallback404Calls[0].url.contains("/models/gemini-4-neon:generateContent"))
        assertTrue(fallback404Calls[1].url.contains("/models/gemini-3.5-flash-lite:generateContent"))

        // 4. GeminiResponseParser & OpenAiResponseParser preserve upstream 429 quota details (capped at 240 chars)
        val shortQuota = "You exceeded your current quota (limit: 15 RPM on free tier)."
        val geminiShort429 = GeminiResponseParser.parseApiErrorMessage(429, errGeminiJson(shortQuota))
        assertEquals("Gemini rate limit exceeded (429): $shortQuota", geminiShort429)

        val openAiShort429 = OpenAiResponseParser.parseApiErrorMessage("OpenRouter", 429, errGeminiJson(shortQuota))
        assertEquals("OpenRouter rate limit exceeded (429): $shortQuota", openAiShort429)

        val longQuota = "Quota detail: " + "Q".repeat(300) + "TAIL_SHOULD_BE_TRUNCATED"
        val geminiLong429 = GeminiResponseParser.parseApiErrorMessage(429, errGeminiJson(longQuota))
        val geminiDetail = geminiLong429.removePrefix("Gemini rate limit exceeded (429): ")
        assertEquals(240, geminiDetail.length)
        assertFalse(geminiLong429.contains("TAIL_SHOULD_BE_TRUNCATED"))

        val openAiLong429 = OpenAiResponseParser.parseApiErrorMessage("Groq", 429, errGeminiJson(longQuota))
        val openAiDetail = openAiLong429.removePrefix("Groq rate limit exceeded (429): ")
        assertEquals(240, openAiDetail.length)
        assertFalse(openAiLong429.contains("TAIL_SHOULD_BE_TRUNCATED"))

        assertEquals(
            "Gemini rate limit exceeded (429). Wait a moment and try again.",
            GeminiResponseParser.parseApiErrorMessage(429, "")
        )
        assertEquals(
            "OpenRouter rate limit exceeded (429). Wait a moment and try again.",
            OpenAiResponseParser.parseApiErrorMessage("OpenRouter", 429, "")
        )
    }

    // =========================================================================
    // UAT 13: v2.8.9 Fast Gemini latency — greeting fast-path, fast thinkingLevel,
    //         HTTP 400 thinkingConfig retry, and 10-minute 429/grounding cooldowns
    // =========================================================================
    @Test
    fun uat13_v289FastGeminiLatency_greetingsThinkingAndCooldownsMeetTabletAcceptanceCriteria() = runTest {
        // 1. Conversational greetings skip web search; factual/date prompts still search
        assertFalse(WebSearchContextBuilder.shouldSearchWeb("hi"))
        assertFalse(WebSearchContextBuilder.shouldSearchWeb("Hi!"))
        assertFalse(WebSearchContextBuilder.shouldSearchWeb("thanks."))
        assertFalse(WebSearchContextBuilder.shouldSearchWeb("ping"))
        assertFalse(
            WebSearchContextBuilder.shouldSearchWeb(
                WebSearchContextBuilder.buildDateAnchoredPrompt("hi", "Sunday, December 13, 2026")
            )
        )
        assertTrue(WebSearchContextBuilder.shouldSearchWeb("what day is today"))
        assertTrue(
            WebSearchContextBuilder.shouldSearchWeb(
                WebSearchContextBuilder.buildDateAnchoredPrompt("what day is today", "Sunday, December 13, 2026")
            )
        )

        // 2. fastThinkingLevelForModel mapping across Gemini model families
        assertEquals("MINIMAL", GeminiPromptBuilder.fastThinkingLevelForModel("gemini-3.5-flash-lite"))
        assertEquals("MINIMAL", GeminiPromptBuilder.fastThinkingLevelForModel("gemini-3.6-flash"))
        assertEquals("LOW", GeminiPromptBuilder.fastThinkingLevelForModel("gemini-3.8-flash"))
        assertEquals("LOW", GeminiPromptBuilder.fastThinkingLevelForModel("gemini-4-hydrogen"))
        assertEquals("LOW", GeminiPromptBuilder.fastThinkingLevelForModel("gemini-4-neon"))
        assertNull(GeminiPromptBuilder.fastThinkingLevelForModel("gemini-2.5-flash"))

        val minimalPayload = GeminiPromptBuilder.buildRequestPayloadJson(
            noteTitle = "Note",
            noteBody = "Body",
            userPrompt = "hi",
            enableGoogleSearch = false,
            thinkingLevel = "MINIMAL"
        )
        assertTrue(minimalPayload.contains("\"thinkingConfig\""))
        assertTrue(minimalPayload.contains("\"thinkingLevel\":\"MINIMAL\""))
        assertFalse(minimalPayload.contains("\"google_search\""))

        val noThinkingPayload = GeminiPromptBuilder.buildRequestPayloadJson(
            noteTitle = "Note",
            noteBody = "Body",
            userPrompt = "hi",
            enableGoogleSearch = false,
            thinkingLevel = null
        )
        assertFalse(noThinkingPayload.contains("\"thinkingConfig\""))

        // Verify 10-minute cooldown constants
        assertEquals(10L * 60L * 1000L, GeminiAssistantClient.MODEL_COOLDOWN_MS)
        assertEquals(10L * 60L * 1000L, GeminiAssistantClient.GROUNDING_COOLDOWN_MS)

        data class RecordedCall(val url: String, val body: String)

        fun buildMockHttpClient(
            handler: (callIndex: Int, url: String, body: String) -> Pair<Int, String>
        ): Pair<OkHttpClient, MutableList<RecordedCall>> {
            val recorded = mutableListOf<RecordedCall>()
            val client = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val req = chain.request()
                    val buf = Buffer()
                    req.body?.writeTo(buf)
                    val reqBody = buf.readUtf8()
                    val idx = recorded.size
                    val url = req.url.toString()
                    recorded.add(RecordedCall(url = url, body = reqBody))
                    val (code, respBody) = handler(idx, url, reqBody)
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message("HTTP $code")
                        .body(respBody.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                .build()
            return client to recorded
        }

        fun okGeminiJson(text: String): String =
            """{"candidates":[{"content":{"parts":[{"text":"$text"}]}}]}"""

        fun errGeminiJson(msg: String): String =
            """{"error":{"message":"$msg"}}"""

        // 3. Greeting "hi" with webSearchEnabled=true completes in 1 fast call without google_search,
        //    while "what day is today" includes google_search
        val (greetingHttp, greetingCalls) = buildMockHttpClient { _, _, _ ->
            200 to okGeminiJson("Hello!")
        }
        val greetingClient = GeminiAssistantClient(
            apiKeyProvider = { "test-key" },
            modelProvider = { "gemini-3.5-flash-lite" },
            httpClient = greetingHttp,
            webSearchEnabledProvider = { true }
        )
        assertEquals("Hello!", greetingClient.askAboutNote("Note", "Body", "hi").getOrThrow())
        assertEquals(1, greetingCalls.size)
        assertFalse("Greeting 'hi' must skip google_search", greetingCalls[0].body.contains("\"google_search\""))
        assertTrue(
            "gemini-3.5-flash-lite must send MINIMAL thinkingLevel",
            greetingCalls[0].body.contains("\"thinkingLevel\":\"MINIMAL\"")
        )

        assertEquals("Hello!", greetingClient.askAboutNote("Note", "Body", "what day is today").getOrThrow())
        assertEquals(2, greetingCalls.size)
        assertTrue(
            "'what day is today' must include google_search",
            greetingCalls[1].body.contains("\"google_search\"")
        )

        // 4. HTTP 400 "thinking" error retries immediately without thinkingConfig and succeeds
        val (thinkingRetryHttp, thinkingRetryCalls) = buildMockHttpClient { idx, _, _ ->
            if (idx == 0) 400 to errGeminiJson("Unknown name \"thinkingConfig\" in generationConfig")
            else 200 to okGeminiJson("Recovered without thinkingConfig")
        }
        val thinkingRetryClient = GeminiAssistantClient(
            apiKeyProvider = { "test-key" },
            modelProvider = { "gemini-3.8-flash" },
            httpClient = thinkingRetryHttp,
            webSearchEnabledProvider = { false }
        )
        assertEquals(
            "Recovered without thinkingConfig",
            thinkingRetryClient.askAboutNote("Note", "Body", "Explain quantum dots").getOrThrow()
        )
        assertEquals(2, thinkingRetryCalls.size)
        assertTrue(thinkingRetryCalls[0].body.contains("\"thinkingLevel\":\"LOW\""))
        assertFalse(thinkingRetryCalls[1].body.contains("\"thinkingConfig\""))

        // 5. 10-minute grounding cooldown: after grounded 429, follow-up completes in 1 single HTTP call
        var groundingClockMs = 1_000_000L
        val (groundingCooldownHttp, groundingCooldownCalls) = buildMockHttpClient { _, _, body ->
            if (body.contains("\"google_search\"")) {
                429 to errGeminiJson("Search grounding quota exceeded")
            } else {
                200 to okGeminiJson("Non-grounded fast reply")
            }
        }
        val groundingCooldownClient = GeminiAssistantClient(
            apiKeyProvider = { "test-key" },
            modelProvider = { "gemini-3.5-flash-lite" },
            httpClient = groundingCooldownHttp,
            webSearchEnabledProvider = { true },
            clockMillisProvider = { groundingClockMs }
        )
        // First request hits grounded 429 -> retries non-grounded (2 calls) and starts 10-min grounding cooldown
        assertEquals(
            "Non-grounded fast reply",
            groundingCooldownClient.askAboutNote("Note", "Body", "what day is today").getOrThrow()
        )
        assertEquals(2, groundingCooldownCalls.size)
        assertTrue(groundingCooldownCalls[0].body.contains("\"google_search\""))
        assertFalse(groundingCooldownCalls[1].body.contains("\"google_search\""))

        // Follow-up 2 minutes later skips google_search and completes in 1 single HTTP call
        groundingClockMs += 2L * 60L * 1000L
        val callsBeforeGroundingFollowUp = groundingCooldownCalls.size
        assertEquals(
            "Non-grounded fast reply",
            groundingCooldownClient.askAboutNote("Note", "Body", "latest Android 16 news").getOrThrow()
        )
        assertEquals(
            "Follow-up within 10-min grounding cooldown must complete in 1 single HTTP call",
            1,
            groundingCooldownCalls.size - callsBeforeGroundingFollowUp
        )
        assertFalse(groundingCooldownCalls.last().body.contains("\"google_search\""))

        // After 10 minutes elapse, grounding is attempted again
        groundingClockMs += 8L * 60L * 1000L + 1L
        val callsBeforeGroundingExpiry = groundingCooldownCalls.size
        assertEquals(
            "Non-grounded fast reply",
            groundingCooldownClient.askAboutNote("Note", "Body", "latest Android 16 news").getOrThrow()
        )
        assertEquals(2, groundingCooldownCalls.size - callsBeforeGroundingExpiry)
        assertTrue(groundingCooldownCalls[callsBeforeGroundingExpiry].body.contains("\"google_search\""))

        // 6. 10-minute model 429 cooldown: throttled primary model is skipped on follow-up -> 1 single HTTP call
        var modelClockMs = 5_000_000L
        val (modelCooldownHttp, modelCooldownCalls) = buildMockHttpClient { _, url, _ ->
            if (url.contains("/models/gemini-3.8-flash:generateContent")) {
                429 to errGeminiJson("Model gemini-3.8-flash quota exceeded")
            } else {
                200 to okGeminiJson("Fast fallback 3.5-flash-lite")
            }
        }
        val modelCooldownClient = GeminiAssistantClient(
            apiKeyProvider = { "test-key" },
            modelProvider = { "gemini-3.8-flash" },
            httpClient = modelCooldownHttp,
            webSearchEnabledProvider = { true },
            clockMillisProvider = { modelClockMs }
        )
        // First request: 3.8-flash grounded (429) -> 3.8-flash non-grounded (429) -> 3.5-flash-lite (200)
        assertEquals(
            "Fast fallback 3.5-flash-lite",
            modelCooldownClient.askAboutNote("Note", "Body", "what day is today").getOrThrow()
        )
        assertEquals(3, modelCooldownCalls.size)
        assertTrue(modelCooldownCalls[0].url.contains("/models/gemini-3.8-flash:generateContent"))
        assertTrue(modelCooldownCalls[1].url.contains("/models/gemini-3.8-flash:generateContent"))
        assertTrue(modelCooldownCalls[2].url.contains("/models/gemini-3.5-flash-lite:generateContent"))

        // Follow-up 3 minutes later: both grounding AND gemini-3.8-flash are in 10-min cooldown
        // -> jumps straight to gemini-3.5-flash-lite without google_search in 1 single HTTP call
        modelClockMs += 3L * 60L * 1000L
        val callsBeforeModelFollowUp = modelCooldownCalls.size
        assertEquals(
            "Fast fallback 3.5-flash-lite",
            modelCooldownClient.askAboutNote("Note", "Body", "what day is today").getOrThrow()
        )
        assertEquals(
            "Follow-up within 10-min model cooldown must complete in 1 single HTTP call",
            1,
            modelCooldownCalls.size - callsBeforeModelFollowUp
        )
        assertTrue(modelCooldownCalls.last().url.contains("/models/gemini-3.5-flash-lite:generateContent"))
        assertFalse(modelCooldownCalls.last().body.contains("\"google_search\""))

        // After 10-minute cooldown expires, primary model gemini-3.8-flash is retried again
        modelClockMs += 7L * 60L * 1000L + 1L
        val callsBeforeModelExpiry = modelCooldownCalls.size
        assertEquals(
            "Fast fallback 3.5-flash-lite",
            modelCooldownClient.askAboutNote("Note", "Body", "what day is today").getOrThrow()
        )
        assertTrue(modelCooldownCalls[callsBeforeModelExpiry].url.contains("/models/gemini-3.8-flash:generateContent"))
    }

    // =========================================================================
    // UAT 14: v2.9.0 Obsidian dark/light UI polish, keyboard-safe AI panel,
    //         Markdown AI rendering, and release/migration integrity
    // =========================================================================
    @Test
    fun uat14_v290ObsidianUiPolishAndKeyboardSafeAiPanel_meetTabletAcceptanceCriteria() {
        fun resolveAppDir(): File {
            val direct = File("build.gradle.kts")
            if (direct.exists()) return File(".")
            val nested = File("app/build.gradle.kts")
            if (nested.exists()) return File("app")
            error("Unable to locate app module directory from ${File(".").absolutePath}")
        }

        fun composeColorToArgb(color: Color): Long {
            val a = (color.alpha * 255f + 0.5f).toLong().coerceIn(0L, 255L)
            val r = (color.red * 255f + 0.5f).toLong().coerceIn(0L, 255L)
            val g = (color.green * 255f + 0.5f).toLong().coerceIn(0L, 255L)
            val b = (color.blue * 255f + 0.5f).toLong().coerceIn(0L, 255L)
            return (a shl 24) or (r shl 16) or (g shl 8) or b
        }

        val appDir = resolveAppDir()

        // 1. Verify release metadata (>= v2.9.0 / versionCode 38) and non-destructive Room migrations
        val buildGradle = File(appDir, "build.gradle.kts").readText()
        val versionCodeMatch = Regex("""versionCode\s*=\s*(\d+)""").find(buildGradle)
        assertNotNull("versionCode must be declared in app/build.gradle.kts", versionCodeMatch)
        val versionCodeValue = versionCodeMatch!!.groupValues[1].toInt()
        assertTrue("versionCode must be >= 38 (v2.9.0+), was $versionCodeValue", versionCodeValue >= 38)
        assertTrue("versionName must be 2.9.x or newer", Regex("""versionName\s*=\s*"(2\.(9|1\d)|[3-9]\.\d+)\.\d+"""").containsMatchIn(buildGradle))

        val appDatabaseSrc = File(appDir, "src/main/java/com/ideanotes/pro/data/AppDatabase.kt").readText()
        assertTrue("AppDatabase must register non-destructive migrations", appDatabaseSrc.contains(".addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)"))
        assertFalse("AppDatabase must NOT use fallbackToDestructiveMigration", appDatabaseSrc.contains("fallbackToDestructiveMigration"))

        // 2. Verify AiPanelLayoutPolicy keyboard-safe collapse rules
        // Keyboard closed
        assertTrue(AiPanelLayoutPolicy.shouldShowQuickActions(isKeyboardVisible = false, actionsExpanded = true))
        assertFalse(AiPanelLayoutPolicy.shouldShowQuickActions(isKeyboardVisible = false, actionsExpanded = false))
        assertTrue(AiPanelLayoutPolicy.shouldShowLocalAiInstallBanner(hasInstalledLocalModel = false, isKeyboardVisible = false))
        assertFalse(AiPanelLayoutPolicy.shouldShowLocalAiInstallBanner(hasInstalledLocalModel = true, isKeyboardVisible = false))
        assertTrue(AiPanelLayoutPolicy.shouldShowAppendButton(response = "Today is **Sunday**.", isLoading = false, isKeyboardVisible = false))
        assertFalse(AiPanelLayoutPolicy.shouldShowAppendButton(response = "   ", isLoading = false, isKeyboardVisible = false))
        assertFalse(AiPanelLayoutPolicy.shouldShowAppendButton(response = "Loading...", isLoading = true, isKeyboardVisible = false))

        // Keyboard open -> quick actions, install banner, and append button all auto-collapse
        assertFalse(
            "Quick actions must auto-collapse when keyboard is open",
            AiPanelLayoutPolicy.shouldShowQuickActions(isKeyboardVisible = true, actionsExpanded = true)
        )
        assertFalse(
            "Quick actions remain hidden when keyboard is open and collapsed",
            AiPanelLayoutPolicy.shouldShowQuickActions(isKeyboardVisible = true, actionsExpanded = false)
        )
        assertFalse(
            "Local AI install banner must auto-collapse when keyboard is open",
            AiPanelLayoutPolicy.shouldShowLocalAiInstallBanner(hasInstalledLocalModel = false, isKeyboardVisible = true)
        )
        assertFalse(
            "Append to Note button must auto-collapse when keyboard is open",
            AiPanelLayoutPolicy.shouldShowAppendButton(response = "Today is **Sunday**.", isLoading = false, isKeyboardVisible = true)
        )

        // 3. Verify IdeaNotesScreen.kt and AiAssistantPanel.kt structural acceptance criteria
        val ideaNotesScreenSrc = File(appDir, "src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        assertFalse(
            "Extension AI Actions must no longer be stacked above AiAssistantPanel in IdeaNotesScreen.kt",
            ideaNotesScreenSrc.contains("Extension AI Actions")
        )
        assertTrue(
            "IdeaNotesScreen.kt must pass customAiActions into AiAssistantPanel",
            ideaNotesScreenSrc.contains("customAiActions = activeCustomAiActions")
        )
        assertTrue(
            "Floating AI FAB must be hidden when showAiPanel is true",
            Regex("""if\s*\(!showAiPanel(?:\s*&&\s*!isLockScreenMode)?\)\s*\{\s*SmallFloatingActionButton""").containsMatchIn(ideaNotesScreenSrc)
        )

        val aiPanelSrc = File(appDir, "src/main/java/com/ideanotes/pro/ui/AiAssistantPanel.kt").readText()
        assertTrue("AiAssistantPanel.kt must inspect WindowInsets.ime", aiPanelSrc.contains("WindowInsets.ime"))
        assertTrue("AiAssistantPanel.kt must use AiPanelLayoutPolicy.shouldShowQuickActions", aiPanelSrc.contains("AiPanelLayoutPolicy.shouldShowQuickActions"))
        assertTrue("AiAssistantPanel.kt must use AiPanelLayoutPolicy.shouldShowLocalAiInstallBanner", aiPanelSrc.contains("AiPanelLayoutPolicy.shouldShowLocalAiInstallBanner"))
        assertTrue("AiAssistantPanel.kt must use AiPanelLayoutPolicy.shouldShowAppendButton", aiPanelSrc.contains("AiPanelLayoutPolicy.shouldShowAppendButton"))
        assertTrue("AiAssistantPanel.kt must render AI responses via MarkdownPreviewView", aiPanelSrc.contains("MarkdownPreviewView("))

        // 4. Verify ObsidianDarkPalette, ObsidianDarkColorScheme, and PaperLightColorScheme WCAG contrast
        val canvasLum = EInkPalette.relativeLuminance(ObsidianDarkPalette.BG_CANVAS)
        assertTrue("Obsidian dark canvas must be deep matte charcoal (< 0.03 lum), was $canvasLum", canvasLum < 0.03)

        val darkPrimaryOnCanvas = EInkPalette.contrastRatio(ObsidianDarkPalette.TEXT_PRIMARY, ObsidianDarkPalette.BG_CANVAS)
        val darkPrimaryOnSidebar = EInkPalette.contrastRatio(ObsidianDarkPalette.TEXT_PRIMARY, ObsidianDarkPalette.BG_SIDEBAR)
        val darkPrimaryOnElevated = EInkPalette.contrastRatio(ObsidianDarkPalette.TEXT_PRIMARY, ObsidianDarkPalette.BG_ELEVATED)
        val darkPrimaryOnAccentContainer = EInkPalette.contrastRatio(ObsidianDarkPalette.TEXT_PRIMARY, ObsidianDarkPalette.ACCENT_CONTAINER)
        val darkSecondaryOnCanvas = EInkPalette.contrastRatio(ObsidianDarkPalette.TEXT_SECONDARY, ObsidianDarkPalette.BG_CANVAS)
        val darkSecondaryOnSidebar = EInkPalette.contrastRatio(ObsidianDarkPalette.TEXT_SECONDARY, ObsidianDarkPalette.BG_SIDEBAR)
        val darkAccentOnCanvas = EInkPalette.contrastRatio(ObsidianDarkPalette.ACCENT_PRIMARY, ObsidianDarkPalette.BG_CANVAS)

        assertTrue("Obsidian primary text on canvas must meet WCAG AAA (>= 7.0), was $darkPrimaryOnCanvas", darkPrimaryOnCanvas >= 7.0)
        assertTrue("Obsidian primary text on sidebar must meet WCAG AAA (>= 7.0), was $darkPrimaryOnSidebar", darkPrimaryOnSidebar >= 7.0)
        assertTrue("Obsidian primary text on elevated surface must meet WCAG AAA (>= 7.0), was $darkPrimaryOnElevated", darkPrimaryOnElevated >= 7.0)
        assertTrue("Obsidian primary text on accent container must meet WCAG AAA (>= 7.0), was $darkPrimaryOnAccentContainer", darkPrimaryOnAccentContainer >= 7.0)
        assertTrue("Obsidian secondary text on canvas must meet WCAG AA (>= 4.5), was $darkSecondaryOnCanvas", darkSecondaryOnCanvas >= 4.5)
        assertTrue("Obsidian secondary text on sidebar must meet WCAG AA (>= 4.5), was $darkSecondaryOnSidebar", darkSecondaryOnSidebar >= 4.5)
        assertTrue("Obsidian primary accent on canvas must meet WCAG AA (>= 4.5), was $darkAccentOnCanvas", darkAccentOnCanvas >= 4.5)

        assertEquals(Color(ObsidianDarkPalette.BG_CANVAS), ObsidianDarkColorScheme.background)
        assertEquals(Color(ObsidianDarkPalette.TEXT_PRIMARY), ObsidianDarkColorScheme.onBackground)
        assertEquals(Color(ObsidianDarkPalette.BG_SIDEBAR), ObsidianDarkColorScheme.surfaceVariant)
        assertEquals(Color(ObsidianDarkPalette.TEXT_SECONDARY), ObsidianDarkColorScheme.onSurfaceVariant)
        assertEquals(Color(ObsidianDarkPalette.ACCENT_PRIMARY), ObsidianDarkColorScheme.primary)
        assertEquals(Color(ObsidianDarkPalette.BORDER_SUBTLE), ObsidianDarkColorScheme.outline)

        val lightPrimaryTextOnBg = EInkPalette.contrastRatio(
            composeColorToArgb(PaperLightColorScheme.onBackground),
            composeColorToArgb(PaperLightColorScheme.background)
        )
        val lightSecondaryTextOnSurface = EInkPalette.contrastRatio(
            composeColorToArgb(PaperLightColorScheme.onSurfaceVariant),
            composeColorToArgb(PaperLightColorScheme.surface)
        )
        val lightOnPrimaryOnPrimary = EInkPalette.contrastRatio(
            composeColorToArgb(PaperLightColorScheme.onPrimary),
            composeColorToArgb(PaperLightColorScheme.primary)
        )
        val lightOnPrimaryContainer = EInkPalette.contrastRatio(
            composeColorToArgb(PaperLightColorScheme.onPrimaryContainer),
            composeColorToArgb(PaperLightColorScheme.primaryContainer)
        )
        assertTrue("Paper light primary text on background must meet WCAG AAA (>= 7.0), was $lightPrimaryTextOnBg", lightPrimaryTextOnBg >= 7.0)
        assertTrue("Paper light secondary text on surface must meet WCAG AA (>= 4.5), was $lightSecondaryTextOnSurface", lightSecondaryTextOnSurface >= 4.5)
        assertTrue("Paper light onPrimary on primary must meet WCAG AA (>= 4.5), was $lightOnPrimaryOnPrimary", lightOnPrimaryOnPrimary >= 4.5)
        assertTrue("Paper light onPrimaryContainer must meet WCAG AAA (>= 7.0), was $lightOnPrimaryContainer", lightOnPrimaryContainer >= 7.0)

        // 5. Verify DisplayPreferencesStore persists isDarkMode() with default = true
        val backingMap = mutableMapOf<String, Any?>()
        val fakePrefs = object : SharedPreferences {
            override fun getAll(): MutableMap<String, *> = backingMap
            override fun getString(key: String?, defValue: String?): String? = backingMap[key] as? String ?: defValue
            override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
            override fun getInt(key: String?, defValue: Int): Int = backingMap[key] as? Int ?: defValue
            override fun getLong(key: String?, defValue: Long): Long = backingMap[key] as? Long ?: defValue
            override fun getFloat(key: String?, defValue: Float): Float = backingMap[key] as? Float ?: defValue
            override fun getBoolean(key: String?, defValue: Boolean): Boolean = backingMap[key] as? Boolean ?: defValue
            override fun contains(key: String?): Boolean = backingMap.containsKey(key)
            override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
            override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
            override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
                private val pending = mutableMapOf<String, Any?>()
                override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
                override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = this
                override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
                override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
                override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
                override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
                override fun remove(key: String?): SharedPreferences.Editor = apply { if (key != null) pending[key] = null }
                override fun clear(): SharedPreferences.Editor = apply { backingMap.clear() }
                override fun commit(): Boolean { apply(); return true }
                override fun apply() {
                    pending.forEach { (k, v) -> if (v == null) backingMap.remove(k) else backingMap[k] = v }
                }
            }
        }
        val fakeContext = object : ContextWrapper(null) {
            override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = fakePrefs
        }

        val store = DisplayPreferencesStore(fakeContext)
        assertTrue("DisplayPreferencesStore.isDarkMode() must default to true", store.isDarkMode())
        store.setDarkMode(false)
        assertFalse("DisplayPreferencesStore must persist darkMode = false", store.isDarkMode())
        store.setDarkMode(true)
        assertTrue("DisplayPreferencesStore must persist darkMode = true", store.isDarkMode())

        val mainActivitySrc = File(appDir, "src/main/java/com/ideanotes/pro/MainActivity.kt").readText()
        assertTrue("MainActivity must restore darkMode from DisplayPreferencesStore", mainActivitySrc.contains("darkMode = displayPrefs.isDarkMode()"))
        assertTrue("MainActivity must persist darkMode changes", mainActivitySrc.contains("displayPrefs.setDarkMode(darkMode)"))
    }

    // =========================================================================
    // UAT 15: v2.9.1 Android 15/16 IME keyboard padding, compact AI header,
    //         dark-mode composer contrast, and release/migration integrity
    // =========================================================================
    @Test
    fun uat15_v291Android16ImeKeyboardPaddingAndCompactAiHeader_meetTabletAcceptanceCriteria() {
        fun resolveAppDir(): File {
            val direct = File("build.gradle.kts")
            if (direct.exists()) return File(".")
            val nested = File("app/build.gradle.kts")
            if (nested.exists()) return File("app")
            error("Unable to locate app module directory from ${File(".").absolutePath}")
        }

        val appDir = resolveAppDir()

        // 1. Verify v2.9.1+ release metadata and non-destructive Room migrations
        val buildGradle = File(appDir, "build.gradle.kts").readText()
        val versionCodeMatch = Regex("""versionCode\s*=\s*(\d+)""").find(buildGradle)
        assertNotNull("versionCode must be declared in app/build.gradle.kts", versionCodeMatch)
        val versionCodeValue = versionCodeMatch!!.groupValues[1].toInt()
        assertTrue("versionCode must be >= 39 for v2.9.1+, was $versionCodeValue", versionCodeValue >= 39)
        assertTrue("versionName must be 2.9.x or newer", Regex("""versionName\s*=\s*"(2\.(9|1\d)|[3-9]\.\d+)\.\d+"""").containsMatchIn(buildGradle))

        val appDatabaseSrc = File(appDir, "src/main/java/com/ideanotes/pro/data/AppDatabase.kt").readText()
        assertTrue(
            "AppDatabase must keep non-destructive migrations",
            appDatabaseSrc.contains(".addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)")
        )
        assertFalse(
            "AppDatabase must NOT use fallbackToDestructiveMigration",
            appDatabaseSrc.contains("fallbackToDestructiveMigration")
        )

        // 2. Verify IdeaNotesScreen.kt applies consumeWindowInsets(innerPadding) + imePadding()
        //    on the root Row inside Scaffold so Android 15/16 edge-to-edge lifts note editor & AI composer above IME
        val ideaNotesScreenSrc = File(appDir, "src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        val scaffoldRootRowRegex = Regex(
            """Scaffold\s*\([\s\S]*?\)\s*\{\s*innerPadding\s*->\s*Row\s*\(\s*modifier\s*=\s*Modifier\s*\.fillMaxSize\(\)\s*\.padding\(innerPadding\)\s*\.consumeWindowInsets\(innerPadding\)\s*\.imePadding\(\)"""
        )
        assertTrue(
            "IdeaNotesScreen.kt root Row inside Scaffold must apply .padding(innerPadding).consumeWindowInsets(innerPadding).imePadding()",
            scaffoldRootRowRegex.containsMatchIn(ideaNotesScreenSrc)
        )

        // 3. Verify AiAssistantPanel.kt removed redundant navigationBarsPadding(), uses compactProviderBadge,
        //    and renders composer BasicTextField with onSurface text color and primary cursor brush
        val aiPanelSrc = File(appDir, "src/main/java/com/ideanotes/pro/ui/AiAssistantPanel.kt").readText()
        assertFalse(
            "AiAssistantPanel.kt must remove redundant navigationBarsPadding()",
            aiPanelSrc.contains("navigationBarsPadding")
        )
        assertTrue(
            "AiAssistantPanel.kt header must use AiPanelLayoutPolicy.compactProviderBadge",
            aiPanelSrc.contains("AiPanelLayoutPolicy.compactProviderBadge(aiBackendMode, activeCloudProviderLabel)")
        )
        assertTrue(
            "AiAssistantPanel.kt composer BasicTextField must use MaterialTheme.colorScheme.onSurface text color",
            Regex("""BasicTextField\s*\([\s\S]*?color\s*=\s*MaterialTheme\.colorScheme\.onSurface""").containsMatchIn(aiPanelSrc)
        )
        assertTrue(
            "AiAssistantPanel.kt composer BasicTextField must use SolidColor(MaterialTheme.colorScheme.primary) cursorBrush",
            Regex("""BasicTextField\s*\([\s\S]*?cursorBrush\s*=\s*SolidColor\(MaterialTheme\.colorScheme\.primary\)""").containsMatchIn(aiPanelSrc)
        )

        // 4. Verify AiPanelLayoutPolicy.compactProviderBadge prevents truncation on 320dp AI side panel
        assertEquals(
            "Local",
            AiPanelLayoutPolicy.compactProviderBadge(AiBackendMode.LOCAL_ON_DEVICE, "Google Gemini")
        )
        assertEquals(
            "Gemini",
            AiPanelLayoutPolicy.compactProviderBadge(AiBackendMode.GEMINI_CLOUD, "Google Gemini")
        )
        assertEquals(
            "Gemini",
            AiPanelLayoutPolicy.compactProviderBadge(AiBackendMode.GEMINI_CLOUD, "  google gemini  ")
        )
        assertEquals(
            "Zen",
            AiPanelLayoutPolicy.compactProviderBadge(AiBackendMode.GEMINI_CLOUD, "OpenCode Zen")
        )
        assertEquals(
            "Custom",
            AiPanelLayoutPolicy.compactProviderBadge(AiBackendMode.GEMINI_CLOUD, "Custom OpenAI")
        )
        assertEquals(
            "Cloud",
            AiPanelLayoutPolicy.compactProviderBadge(AiBackendMode.GEMINI_CLOUD, "   ")
        )
        assertEquals(
            "Groq",
            AiPanelLayoutPolicy.compactProviderBadge(AiBackendMode.GEMINI_CLOUD, "Groq")
        )
        assertEquals(
            "OpenRouter",
            AiPanelLayoutPolicy.compactProviderBadge(AiBackendMode.GEMINI_CLOUD, "OpenRouter")
        )

        assertEquals(
            "Gemini",
            AiPanelLayoutPolicy.compactProviderBadge(AiBackendMode.GEMINI_CLOUD, CloudAiProvider.GEMINI.displayName)
        )
        assertEquals(
            "Zen",
            AiPanelLayoutPolicy.compactProviderBadge(AiBackendMode.GEMINI_CLOUD, CloudAiProvider.OPENCODE_ZEN.displayName)
        )
        assertTrue(
            "AiAssistantPanel.kt header must use compact \"AI\" title",
            aiPanelSrc.contains("text = \"AI\"")
        )
        val allCloudBadges = CloudAiProvider.entries.map {
            AiPanelLayoutPolicy.compactProviderBadge(AiBackendMode.GEMINI_CLOUD, it.displayName)
        }
        allCloudBadges.forEach { badge ->
            assertTrue("Compact provider badge '$badge' must be non-blank", badge.isNotBlank())
            assertEquals("Compact provider badge '$badge' must be trimmed", badge.trim(), badge)
        }
    }

    // =========================================================================
    // UAT 16: v2.10.0 Lenovo Pen & Stylus Pro hardware integration, selective
    //         Easy Jot, Obsidian Dark canvas & ink auto-flip, animated sidebars,
    //         and non-destructive Room migration integrity
    // =========================================================================
    @Test
    fun uat16_v2100LenovoPenStylusProAndObsidianDarkCanvas() {
        fun resolveAppDir(): File {
            val direct = File("build.gradle.kts")
            if (direct.exists()) return File(".")
            val nested = File("app/build.gradle.kts")
            if (nested.exists()) return File("app")
            error("Unable to locate app module directory from ${File(".").absolutePath}")
        }

        val appDir = resolveAppDir()

        // 1. app/build.gradle.kts: upgraded v3.0.x release metadata (versionCode >= 41) & applicationId
        val buildGradle = File(appDir, "build.gradle.kts").readText()
        assertTrue("applicationId must remain com.ideanotes.pro", buildGradle.contains("applicationId = \"com.ideanotes.pro\""))
        val vcMatch = Regex("""versionCode\s*=\s*(\d+)""").find(buildGradle)
        assertNotNull("versionCode must be declared in app/build.gradle.kts", vcMatch)
        val vcVal = vcMatch!!.groupValues[1].toInt()
        assertTrue("versionCode must be >= 41 for v3.0.x, was $vcVal", vcVal >= 41)
        assertTrue("versionName must be 3.x.x (e.g. 3.1.0)", Regex("""versionName\s*=\s*"3\.\d+\.\d+"""").containsMatchIn(buildGradle))

        // 2. AndroidManifest.xml: singleTop, lockscreen quick-note flags, CREATE_NOTE, SEND (image/* + text/plain), MAIN/LAUNCHER
        val manifest = File(appDir, "src/main/AndroidManifest.xml").readText()
        assertTrue("MainActivity must use launchMode=singleTop", manifest.contains("android:launchMode=\"singleTop\""))
        assertTrue("MainActivity must enable showWhenLocked", manifest.contains("android:showWhenLocked=\"true\""))
        assertTrue("MainActivity must enable turnScreenOn", manifest.contains("android:turnScreenOn=\"true\""))
        assertTrue("Manifest must retain MAIN action", manifest.contains("android.intent.action.MAIN"))
        assertTrue("Manifest must retain LAUNCHER category", manifest.contains("android.intent.category.LAUNCHER"))
        assertTrue("Manifest must declare ACTION_CREATE_NOTE", manifest.contains("android.intent.action.CREATE_NOTE"))
        assertTrue("Manifest must declare ACTION_SEND", manifest.contains("android.intent.action.SEND"))
        assertTrue("Manifest must accept image/* share intents", manifest.contains("android:mimeType=\"image/*\""))
        assertTrue("Manifest must accept text/plain share intents", manifest.contains("android:mimeType=\"text/plain\""))

        // 3. MainActivity.kt: selective Easy Jot (blanket decorView disable removed), ROLE_NOTES, incoming intents, clipboard paste, stylus key routing
        val mainActivitySrc = File(appDir, "src/main/java/com/ideanotes/pro/MainActivity.kt").readText()
        assertFalse(
            "MainActivity.kt must NOT disable auto-handwriting globally on window.decorView (Easy Jot support)",
            mainActivitySrc.contains("isAutoHandwritingEnabled")
        )
        assertTrue("MainActivity must check/request RoleManager.ROLE_NOTES", mainActivitySrc.contains("RoleManager.ROLE_NOTES"))
        assertTrue("MainActivity must implement requestDefaultNotesRole", mainActivitySrc.contains("fun requestDefaultNotesRole("))
        assertTrue("MainActivity must implement handleIncomingIntent", mainActivitySrc.contains("fun handleIncomingIntent("))
        assertTrue(
            "MainActivity must handle Intent.ACTION_CREATE_NOTE or IncomingPayloadKind.CREATE_NOTE",
            mainActivitySrc.contains("Intent.ACTION_CREATE_NOTE") || mainActivitySrc.contains("IncomingPayloadKind.CREATE_NOTE")
        )
        assertTrue(
            "MainActivity must handle Intent.ACTION_SEND or IncomingPayloadKind.SHARE_SINGLE_IMAGE",
            mainActivitySrc.contains("Intent.ACTION_SEND") || mainActivitySrc.contains("IncomingPayloadKind.SHARE_SINGLE_IMAGE")
        )
        assertTrue("MainActivity must copy shared images safely into filesDir/shared_captures", mainActivitySrc.contains("\"shared_captures\""))
        assertTrue("MainActivity must implement pasteClipboardImage", mainActivitySrc.contains("fun pasteClipboardImage("))
        assertTrue("MainActivity must override onKeyDown", mainActivitySrc.contains("override fun onKeyDown("))
        assertTrue("MainActivity must route hardware keys via StylusShortcutRouter.resolveAction", mainActivitySrc.contains("StylusShortcutRouter.resolveAction("))

        // Functional verification of StylusShortcutRouter & CoreExtensionId.STYLUS_PRO
        assertEquals("stylus_pro", CoreExtensionId.STYLUS_PRO.id)
        assertEquals(
            StylusHardwareAction.TOGGLE_PEN_ERASER,
            StylusShortcutRouter.resolveAction(StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY, stylusProEnabled = true, isPagedMode = false)
        )
        assertEquals(
            StylusHardwareAction.UNDO_STROKE,
            StylusShortcutRouter.resolveAction(StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_SECONDARY, stylusProEnabled = true, isPagedMode = false)
        )
        assertEquals(
            StylusHardwareAction.UNDO_STROKE,
            StylusShortcutRouter.resolveAction(StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TAIL, stylusProEnabled = true, isPagedMode = false)
        )
        assertEquals(
            StylusHardwareAction.NEXT_PAGE,
            StylusShortcutRouter.resolveAction(StylusShortcutRouter.KEYCODE_PAGE_DOWN, stylusProEnabled = true, isPagedMode = true, isTextInputFocused = false)
        )
        assertEquals(
            StylusHardwareAction.PREVIOUS_PAGE,
            StylusShortcutRouter.resolveAction(StylusShortcutRouter.KEYCODE_PAGE_UP, stylusProEnabled = true, isPagedMode = true, isTextInputFocused = false)
        )
        assertNull(
            "Hardware shortcuts must be inactive when stylus_pro extension is disabled",
            StylusShortcutRouter.resolveAction(StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY, stylusProEnabled = false, isPagedMode = true)
        )
        assertNull(
            "Page/volume remote shortcuts must not hijack focused text inputs",
            StylusShortcutRouter.resolveAction(StylusShortcutRouter.KEYCODE_VOLUME_DOWN, stylusProEnabled = true, isPagedMode = true, isTextInputFocused = true)
        )

        // 4. UnifiedNoteCanvas.kt: darkMode & hardwareToggleEraserTrigger params, Obsidian Dark canvas, ink auto-flip, local isAutoHandwritingEnabled = false
        val canvasSrc = File(appDir, "src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt").readText()
        assertTrue("UnifiedNoteCanvas must accept darkMode: Boolean = false", canvasSrc.contains("darkMode: Boolean = false"))
        assertTrue("UnifiedNoteCanvas must accept hardwareToggleEraserTrigger: Int = 0", canvasSrc.contains("hardwareToggleEraserTrigger: Int = 0"))
        assertTrue(
            "effectiveDarkCanvas / isDarkCanvas must delegate to AdaptiveInkColorPolicy.resolveIsDarkPaper",
            Regex("""val isDarkCanvas = AdaptiveInkColorPolicy\.resolveIsDarkPaper\([\s\S]{0,180}?isDarkPaperTemplate = paperTemplate == PaperTemplate\.DARK,[\s\S]{0,80}?darkMode = darkMode,[\s\S]{0,80}?eInkMode = eInkMode""")
                .containsMatchIn(canvasSrc) &&
                canvasSrc.contains("val effectiveDarkCanvas = isDarkCanvas")
        )
        assertTrue("Obsidian Dark paper background 0xFF1A1A1E must be rendered", canvasSrc.contains("0xFF1A1A1E"))
        assertTrue("Obsidian Dark rule lines 0xFF28282E must be rendered", canvasSrc.contains("0xFF28282E"))
        assertTrue("Obsidian Dark light text 0xFFE6E6EA must be rendered", canvasSrc.contains("0xFFE6E6EA"))
        assertTrue("Pen ink must auto-flip dark ink 0xFF1A1C1EL to light ink 0xFFF1F3F5L on dark canvas", canvasSrc.contains("if (selectedColor == 0xFF1A1C1EL) selectedColor = 0xFFF1F3F5L"))
        assertTrue("Pen ink must auto-flip light ink 0xFFF1F3F5L back to dark ink 0xFF1A1C1EL on light canvas", canvasSrc.contains("if (selectedColor == 0xFFF1F3F5L) selectedColor = 0xFF1A1C1EL"))
        assertTrue(
            "Drawing ComposeView must configure isAutoHandwritingEnabled dynamically via StylusHandwritingRoutingPolicy",
            canvasSrc.contains("isAutoHandwritingEnabled =") &&
                canvasSrc.contains("StylusHandwritingRoutingPolicy.shouldEnableAutoHandwritingOnCanvas")
        )

        // 5. ExtensionsHubDialogs.kt: LenovoPenStylusProCard wired when stylus_pro enabled
        val extensionsDialogSrc = File(appDir, "src/main/java/com/ideanotes/pro/ui/ExtensionsHubDialogs.kt").readText()
        assertTrue("ExtensionsHubDialog must gate LenovoPenStylusProCard on stylus_pro", extensionsDialogSrc.contains("if (\"stylus_pro\" in enabledCoreIds)"))
        assertTrue("ExtensionsHubDialog must invoke LenovoPenStylusProCard", extensionsDialogSrc.contains("LenovoPenStylusProCard("))
        assertTrue("LenovoPenStylusProCard must offer Set as Default Notes App", extensionsDialogSrc.contains("Set as Default Notes App"))
        assertTrue("LenovoPenStylusProCard must show Default Notes App Active state", extensionsDialogSrc.contains("Default Notes App Active"))
        assertTrue("LenovoPenStylusProCard must offer Paste Screenshot from Clipboard", extensionsDialogSrc.contains("Paste Screenshot from Clipboard"))

        // 6. IdeaNotesScreen.kt: AnimatedVisibility around NotesSidebar & AiAssistantPanel, More menu entries, and v2.9.1 IME insets preserved
        val screenSrc = File(appDir, "src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        assertTrue(
            "AnimatedVisibility must wrap NotesSidebar",
            Regex("""AnimatedVisibility\s*\(\s*visible\s*=\s*(?:!isFullScreen\s*&&\s*)?(?:!isLockScreenMode\s*&&\s*)?showSidebar[\s\S]{0,300}?NotesSidebar\(""").containsMatchIn(screenSrc)
        )
        assertTrue(
            "Both account and model panels must be inside the unlocked AI panel",
            Regex("""AnimatedVisibility\s*\(\s*visible\s*=\s*showAiPanel\s*&&\s*!isLockScreenMode,[\s\S]{0,600}?if \(useAccount\) \{\s*AccountAssistant\([\s\S]{0,1200}?\)\s*} else AiAssistantPanel\(""").containsMatchIn(screenSrc)
        )
        assertTrue("Minimalist More menu must contain Paste Screenshot", screenSrc.contains("Text(\"Paste Screenshot\")"))
        assertTrue("Minimalist More menu must contain Extensions Hub", screenSrc.contains("Text(\"Extensions Hub\")"))
        assertTrue(
            "v2.9.1 .consumeWindowInsets(innerPadding).imePadding() must remain intact",
            Regex("""\.padding\(innerPadding\)\s*\.consumeWindowInsets\(innerPadding\)\s*\.imePadding\(\)""").containsMatchIn(screenSrc)
        )

        // 7. Room DB Migrations: strictly non-destructive
        val appDatabaseSrc = File(appDir, "src/main/java/com/ideanotes/pro/data/AppDatabase.kt").readText()
        assertTrue(
            "AppDatabase must retain non-destructive migrations",
            appDatabaseSrc.contains(".addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)")
        )
        assertFalse(
            "AppDatabase must NOT introduce fallbackToDestructiveMigration",
            appDatabaseSrc.contains("fallbackToDestructiveMigration")
        )
    }

    // =========================================================================
    // UAT 17: STORY-01 Multi-Module Architecture Audit — 7 modules, acyclic
    //         Gradle dependency graph, clean boundaries, and Room/release parity
    // =========================================================================
    @Test
    fun uat17_story01MultiModuleArchitectureAudit() {
        fun resolveProjectRoot(): File {
            val direct = File("settings.gradle.kts")
            if (direct.exists()) return File(".").canonicalFile
            val parent = File("../settings.gradle.kts")
            if (parent.exists()) return File("..").canonicalFile
            error("Unable to locate project root (settings.gradle.kts) from ${File(".").absolutePath}")
        }

        val rootDir = resolveProjectRoot()

        // 1. settings.gradle.kts & root build.gradle.kts: all 7 modules + library/jvm plugins
        val expectedModules = listOf(
            ":core:model",
            ":core:designsystem",
            ":feature:ink",
            ":feature:canvas-objects",
            ":feature:ai",
            ":feature:extensions",
            ":app"
        )
        val settingsGradle = File(rootDir, "settings.gradle.kts").readText()
        expectedModules.forEach { module ->
            assertTrue(
                "settings.gradle.kts must include module '$module'",
                settingsGradle.contains("\"$module\"")
            )
        }

        val rootBuildGradle = File(rootDir, "build.gradle.kts").readText()
        assertTrue(
            "Root build.gradle.kts must declare com.android.library plugin",
            rootBuildGradle.contains("id(\"com.android.library\")")
        )
        assertTrue(
            "Root build.gradle.kts must declare org.jetbrains.kotlin.jvm plugin",
            rootBuildGradle.contains("id(\"org.jetbrains.kotlin.jvm\")")
        )

        // 2. Acyclic module dependency graph across all 7 build.gradle.kts files
        val projectDepRegex = Regex("""project\("([^"]+)"\)""")
        fun readProjectDeps(modulePath: String): Set<String> {
            val gradleFile = File(rootDir, "$modulePath/build.gradle.kts")
            assertTrue("Expected $modulePath/build.gradle.kts to exist", gradleFile.exists())
            return projectDepRegex.findAll(gradleFile.readText()).map { it.groupValues[1] }.toSet()
        }

        val coreModelGradle = File(rootDir, "core/model/build.gradle.kts").readText()
        assertTrue(
            ":core:model must apply org.jetbrains.kotlin.jvm",
            coreModelGradle.contains("id(\"org.jetbrains.kotlin.jvm\")")
        )
        assertFalse(
            ":core:model must NOT apply com.android.library",
            coreModelGradle.contains("com.android.library")
        )

        val expectedGraph: Map<String, Set<String>> = mapOf(
            ":core:model" to emptySet(),
            ":core:designsystem" to setOf(":core:model"),
            ":feature:ink" to setOf(":core:model", ":core:designsystem"),
            ":feature:canvas-objects" to setOf(":core:model", ":core:designsystem"),
            ":feature:ai" to setOf(":core:model", ":core:designsystem"),
            ":feature:extensions" to setOf(":core:model", ":core:designsystem"),
            ":app" to setOf(
                ":core:model",
                ":core:designsystem",
                ":feature:ink",
                ":feature:canvas-objects",
                ":feature:ai",
                ":feature:extensions"
            )
        )

        val actualGraph: Map<String, Set<String>> = mapOf(
            ":core:model" to readProjectDeps("core/model"),
            ":core:designsystem" to readProjectDeps("core/designsystem"),
            ":feature:ink" to readProjectDeps("feature/ink"),
            ":feature:canvas-objects" to readProjectDeps("feature/canvas-objects"),
            ":feature:ai" to readProjectDeps("feature/ai"),
            ":feature:extensions" to readProjectDeps("feature/extensions"),
            ":app" to readProjectDeps("app")
        )

        expectedGraph.forEach { (module, expectedDeps) ->
            assertEquals(
                "Module $module project dependencies must match acyclic architecture contract",
                expectedDeps,
                actualGraph[module]
            )
        }

        // Formal DFS cycle check across the parsed module graph
        val visiting = mutableSetOf<String>()
        val visited = mutableSetOf<String>()
        fun dfs(node: String) {
            if (node in visited) return
            assertTrue("Circular module dependency detected at $node", visiting.add(node))
            actualGraph[node].orEmpty().forEach { dep -> dfs(dep) }
            visiting.remove(node)
            visited.add(node)
        }
        actualGraph.keys.forEach { dfs(it) }

        // 3. Clean boundary enforcement across extracted modules
        fun kotlinSourcesUnder(relativeDir: String): List<File> {
            val dir = File(rootDir, relativeDir)
            assertTrue("Expected source directory $relativeDir to exist", dir.exists() && dir.isDirectory)
            val files = dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
            assertTrue("Expected at least one Kotlin source file under $relativeDir", files.isNotEmpty())
            return files
        }

        val featureAiSources = kotlinSourcesUnder("feature/ai/src/main")
        assertTrue(
            "GeminiAssistantClient.kt must reside in feature/ai/src/main",
            featureAiSources.any { it.name == "GeminiAssistantClient.kt" }
        )
        featureAiSources.forEach { file ->
            val src = file.readText()
            assertFalse(
                "${file.name} in :feature:ai must NOT import com.ideanotes.pro.BuildConfig",
                src.contains("com.ideanotes.pro.BuildConfig") || src.contains("BuildConfig")
            )
            assertFalse(
                "${file.name} in :feature:ai must NOT reference AppSettingsStore",
                src.contains("AppSettingsStore")
            )
        }

        val designSystemSources = kotlinSourcesUnder("core/designsystem/src/main")
        assertTrue(
            "EInkTheme.kt must reside in core/designsystem/src/main",
            designSystemSources.any { it.name == "EInkTheme.kt" }
        )
        designSystemSources.forEach { file ->
            val src = file.readText()
            assertFalse(
                "${file.name} in :core:designsystem must NOT reference SharedPreferences",
                src.contains("SharedPreferences")
            )
        }

        val coreModelSources = kotlinSourcesUnder("core/model/src/main")
        assertTrue(
            "ExtensionModels.kt must reside in core/model/src/main",
            coreModelSources.any { it.name == "ExtensionModels.kt" }
        )
        assertTrue(
            "StylusShortcutRouter.kt must reside in core/model/src/main",
            coreModelSources.any { it.name == "StylusShortcutRouter.kt" }
        )
        coreModelSources.forEach { file ->
            val src = file.readText()
            assertFalse(
                "${file.name} in :core:model must remain pure JVM with zero android.* imports",
                Regex("""(?m)^\s*import\s+android\.""").containsMatchIn(src)
            )
        }

        // 4. Room DB version = 4 with non-destructive migrations & preserved applicationId
        val appDatabaseSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/data/AppDatabase.kt").readText()
        assertTrue("AppDatabase must stay at version = 4", Regex("""version\s*=\s*4\b""").containsMatchIn(appDatabaseSrc))
        assertTrue("AppDatabase must define MIGRATION_1_2", appDatabaseSrc.contains("val MIGRATION_1_2"))
        assertTrue("AppDatabase must define MIGRATION_2_3", appDatabaseSrc.contains("val MIGRATION_2_3"))
        assertTrue("AppDatabase must define MIGRATION_3_4", appDatabaseSrc.contains("val MIGRATION_3_4"))
        assertTrue(
            "AppDatabase must register non-destructive migrations",
            appDatabaseSrc.contains(".addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)")
        )
        assertFalse(
            "AppDatabase must NOT use fallbackToDestructiveMigration",
            appDatabaseSrc.contains("fallbackToDestructiveMigration")
        )

        val appBuildGradle = File(rootDir, "app/build.gradle.kts").readText()
        assertTrue(
            "app/build.gradle.kts must preserve applicationId = \"com.ideanotes.pro\"",
            appBuildGradle.contains("applicationId = \"com.ideanotes.pro\"")
        )
        assertTrue(
            "app/build.gradle.kts must preserve namespace = \"com.ideanotes.pro\"",
            appBuildGradle.contains("namespace = \"com.ideanotes.pro\"")
        )
    }


    // =========================================================================
    // UAT 18: STORY-02 Main-Thread Safety, API Key Security, Backup Exclusion,
    //         Lightweight Projections & Atomic Restore Audit
    // =========================================================================
    @Test
    fun uat18_story02MainThreadSafetySecurityAndAtomicRestoreAudit() = runTest {
        fun resolveProjectRoot(): File {
            val direct = File("settings.gradle.kts")
            if (direct.exists()) return File(".").canonicalFile
            val parent = File("../settings.gradle.kts")
            if (parent.exists()) return File("..").canonicalFile
            error("Unable to locate project root (settings.gradle.kts) from ${File(".").absolutePath}")
        }

        val rootDir = resolveProjectRoot()
        val appMain = File(rootDir, "app/src/main")

        // 1. Lightweight Projection & Scoped Queries (NoteSummary, NoteDao, NoteRepository)
        val noteSummarySrc = File(appMain, "java/com/ideanotes/pro/data/NoteSummary.kt").readText()
        assertTrue("NoteSummary must be a data class", noteSummarySrc.contains("data class NoteSummary("))
        assertFalse(
            "NoteSummary must exclude inkStrokesJson to avoid loading ink blobs for list views",
            noteSummarySrc.contains("inkStrokesJson")
        )
        assertTrue(
            "NoteSummary reflective fields must not include inkStrokesJson",
            NoteSummary::class.java.declaredFields.none { it.name == "inkStrokesJson" }
        )

        val noteDaoSrc = File(appMain, "java/com/ideanotes/pro/data/NoteDao.kt").readText()
        assertTrue(
            "NoteDao must expose observeNoteSummaries(): Flow<List<NoteSummary>>",
            Regex("""@Query\("SELECT id, title, body, updatedAt, folder, isPinned, paperTemplate, isPaged FROM notes ORDER BY isPinned DESC, updatedAt DESC"\)\s*fun observeNoteSummaries\(\): Flow<List<NoteSummary>>""")
                .containsMatchIn(noteDaoSrc)
        )
        assertTrue(
            "NoteDao must expose getAllNoteSummariesSnapshot(): List<NoteSummary>",
            Regex("""@Query\("SELECT id, title, body, updatedAt, folder, isPinned, paperTemplate, isPaged FROM notes ORDER BY isPinned DESC, updatedAt DESC"\)\s*suspend fun getAllNoteSummariesSnapshot\(\): List<NoteSummary>""")
                .containsMatchIn(noteDaoSrc)
        )
        assertTrue(
            "NoteDao must expose note-scoped getAttachmentsForNote(noteId)",
            Regex("""@Query\("SELECT \* FROM attachments WHERE noteId = :noteId ORDER BY createdAt DESC"\)\s*suspend fun getAttachmentsForNote\(noteId: Long\): List<AttachmentEntity>""")
                .containsMatchIn(noteDaoSrc)
        )
        assertTrue(
            "NoteDao must expose @Transaction suspend fun restoreSnapshotAtomic",
            Regex("""@Transaction\s+suspend fun restoreSnapshotAtomic\(""").containsMatchIn(noteDaoSrc)
        )

        val noteRepoSrc = File(appMain, "java/com/ideanotes/pro/data/NoteRepository.kt").readText()
        assertTrue("RoomNoteRepository must delegate observeNoteSummaries()", noteRepoSrc.contains("override fun observeNoteSummaries(): Flow<List<NoteSummary>> = dao.observeNoteSummaries()"))
        assertTrue("RoomNoteRepository must delegate getAllNoteSummariesSnapshot()", noteRepoSrc.contains("override suspend fun getAllNoteSummariesSnapshot(): List<NoteSummary> = dao.getAllNoteSummariesSnapshot()"))
        assertTrue("RoomNoteRepository must delegate getAttachmentsForNote(noteId)", noteRepoSrc.contains("dao.getAttachmentsForNote(noteId)"))
        assertTrue("RoomNoteRepository must delegate restoreSnapshot to dao.restoreSnapshotAtomic", noteRepoSrc.contains("dao.restoreSnapshotAtomic(notes, attachments)"))

        // Runtime verification: NoteSummary projection, scoped attachment query, and atomic restore rollback
        val repo = InMemoryNoteRepository()
        val noteAId = repo.insertNote(NoteEntity(title = "Note A", body = "Body A", inkStrokesJson = "[{\"heavy\":true}]", folder = "Work", isPinned = true))
        val noteBId = repo.insertNote(NoteEntity(title = "Note B", body = "Body B", folder = "Study"))
        repo.insertAttachment(AttachmentEntity(noteId = noteAId, type = AttachmentType.TEXT_BOX.name, uriOrUrl = "Box A", label = "Text Box"))
        repo.insertAttachment(AttachmentEntity(noteId = noteBId, type = AttachmentType.TEXT_BOX.name, uriOrUrl = "Box B", label = "Text Box"))

        val summaries = repo.observeNoteSummaries().first()
        assertEquals(2, summaries.size)
        assertEquals("Note A", summaries.first().title)
        assertEquals(summaries, repo.getAllNoteSummariesSnapshot())

        val noteAAttachments = repo.getAttachmentsForNote(noteAId)
        assertEquals("Scoped attachment query must return only Note A attachments", 1, noteAAttachments.size)
        assertEquals("Box A", noteAAttachments.single().uriOrUrl)

        val preRestoreNotes = repo.getAllNotesSnapshot()
        val preRestoreAttachments = repo.getAllAttachmentsSnapshot()
        try {
            repo.restoreSnapshot(
                notes = listOf(NoteEntity(id = 500L, title = "Partial Note", body = "Should Rollback")),
                attachments = listOf(
                    AttachmentEntity(id = 600L, noteId = 99999L, type = AttachmentType.TEXT_BOX.name, uriOrUrl = "Orphan", label = "Bad FK")
                )
            )
            fail("Atomic restore must reject orphan attachment FK")
        } catch (_: IllegalArgumentException) {
            // Expected rollback
        }
        assertEquals("Failed atomic restore must not partially commit notes", preRestoreNotes, repo.getAllNotesSnapshot())
        assertEquals("Failed atomic restore must not partially commit attachments", preRestoreAttachments, repo.getAllAttachmentsSnapshot())

        // 2. Off-Main-Thread Work & Debounced Autosave (NotesCoordinator, NotesViewModel)
        val coordinatorSrc = File(appMain, "java/com/ideanotes/pro/ui/NotesCoordinator.kt").readText()
        assertTrue(
            "NotesCoordinator must accept computeDispatcher defaulting to Dispatchers.Default",
            coordinatorSrc.contains("private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default")
        )
        assertTrue(
            "NotesCoordinator must decode strokes on computeDispatcher",
            Regex("""withContext\(computeDispatcher\)\s*\{\s*StrokeJsonCodec\.decode\(""").containsMatchIn(coordinatorSrc)
        )
        assertTrue(
            "NotesCoordinator must encode strokes on computeDispatcher",
            Regex("""withContext\(computeDispatcher\)\s*\{\s*StrokeJsonCodec\.encode\(""").containsMatchIn(coordinatorSrc)
        )
        assertTrue(
            "NotesCoordinator must encode backup JSON on computeDispatcher",
            Regex("""withContext\(computeDispatcher\)\s*\{\s*BackupCodec\.encode\(""").containsMatchIn(coordinatorSrc)
        )
        assertTrue(
            "NotesCoordinator must decode backup JSON on computeDispatcher",
            Regex("""withContext\(computeDispatcher\)\s*\{\s*BackupCodec\.decode\(""").containsMatchIn(coordinatorSrc)
        )
        assertTrue(
            "NotesCoordinator.restoreFromBackupJson must delegate to restoreBackupPayload calling repository.restoreSnapshot atomically",
            coordinatorSrc.contains("restoreBackupPayload(payload.notes, payload.attachments, revision)") &&
                coordinatorSrc.contains("repository.restoreSnapshot(notes, attachments)")
        )
        val scopedAttachmentCalls = Regex("""repository\.getAttachmentsForNote\(""").findAll(coordinatorSrc).count()
        assertTrue("NotesCoordinator must use repository.getAttachmentsForNote for note-scoped lookups (found $scopedAttachmentCalls)", scopedAttachmentCalls >= 5)
        val allAttachmentSnapshotCalls = Regex("""repository\.getAllAttachmentsSnapshot\(\)""").findAll(coordinatorSrc).count()
        assertEquals("Do not read attachments separately during export", 0, allAttachmentSnapshotCalls)
        assertTrue("Room must read both tables in a transaction",
            Regex("""@Transaction\s+suspend fun getBackupSnapshot\(""").containsMatchIn(noteDaoSrc))
        assertTrue(noteRepoSrc.contains("dao.getBackupSnapshot()"))
        assertEquals("Only backup may read all notes and attachments", 1,
            Regex("""repository\.getBackupSnapshot\(\)""").findAll(coordinatorSrc).count())
        val export = coordinatorSrc.substringAfter("suspend fun createBackupJson()").substringBefore("suspend fun restoreBackupPayload")
        assertTrue("Export must use a single snapshot before encoding",
            Regex("""repository\.getBackupSnapshot\(\)[\s\S]*?BackupCodec\.encode\(""").containsMatchIn(export))
        val backupVm = File(appMain, "java/com/ideanotes/pro/ui/NotesViewModel.kt").readText()
        assertTrue(backupVm.contains("repository.getBackupSnapshot()"))
        assertFalse(backupVm.contains("repository.getAllAttachmentsSnapshot()"))

        // Runtime verification: in-memory edit deferral & explicit autosave flush
        val dummyRecognizer = object : HandwritingRecognitionService {
            override val languageTag: String = "en-US"
            override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>): Result<String> = Result.success("")
            override suspend fun recognizeTableCells(table: DetectedTable, strokes: List<InkStroke>): Map<Pair<Int, Int>, String> = emptyMap()
        }
        val coordinator = NotesCoordinator(repo, dummyRecognizer, stubAiService())
        val createdNote = coordinator.createNewNote(initialTitle = "Draft", initialBody = "Initial")
        coordinator.updateTitleInMemory("Edited Title")
        coordinator.updateBodyInMemory("Edited Body")
        assertTrue("In-memory edits must mark hasPendingAutosave", coordinator.hasPendingAutosave)
        assertEquals("Deferred autosave must not write to repository before flush", "Initial", repo.getNoteById(createdNote.id)?.body)
        coordinator.flushPendingAutosave()
        assertFalse("flushPendingAutosave must clear hasPendingAutosave", coordinator.hasPendingAutosave)
        assertEquals("Edited Title", repo.getNoteById(createdNote.id)?.title)
        assertEquals("Edited Body", repo.getNoteById(createdNote.id)?.body)

        val viewModelSrc = File(appMain, "java/com/ideanotes/pro/ui/NotesViewModel.kt").readText()
        assertTrue("NotesViewModel must declare AUTOSAVE_DEBOUNCE_MS", Regex("""const val AUTOSAVE_DEBOUNCE_MS\s*=\s*\d+L""").containsMatchIn(viewModelSrc))
        assertTrue("NotesViewModel must debounce autosave using delay(AUTOSAVE_DEBOUNCE_MS)", viewModelSrc.contains("delay(AUTOSAVE_DEBOUNCE_MS)"))
        assertTrue(
            "NotesViewModel must flush autosave via flushAutosaveInternal() and delegate to selectNoteById in selectNote",
            Regex("""fun selectNote\(note: NoteEntity\)[\s\S]{0,200}?flushAutosaveInternal\(\)[\s\S]{0,120}?selectNoteById\(note\.id\)""").containsMatchIn(viewModelSrc)
        )
        assertTrue(
            "NotesViewModel must flush autosave before selectNoteById",
            Regex("""fun selectNoteById\(noteId: Long\)[\s\S]{0,200}?flushAutosaveInternal\(\)""").containsMatchIn(viewModelSrc)
        )
        assertTrue(
            "NotesViewModel must flush autosave before exportBackupToUri",
            Regex("""fun exportBackupToUri\(uri: Uri\)[\s\S]{0,200}?flushAutosaveInternal\(\)""").containsMatchIn(viewModelSrc)
        )
        assertTrue(
            "NotesViewModel must flush autosave before importBackupFromUri",
            Regex("""fun importBackupFromUri\(uri: Uri\)[\s\S]{0,200}?flushAutosaveInternal\(\)""").containsMatchIn(viewModelSrc)
        )
        assertTrue(
            "NotesViewModel.onCleared must flush pending autosave on Dispatchers.IO",
            Regex("""override fun onCleared\(\)[\s\S]{0,350}?coordinator\.hasPendingAutosave[\s\S]{0,160}?CoroutineScope\(Dispatchers\.IO\)\.launch[\s\S]{0,120}?coordinator\.tryFlushAutosave\(\)""")
                .containsMatchIn(viewModelSrc)
        )
        assertTrue(
            "NotesViewModel must expose noteSummaries backed by observeNoteSummaries().flowOn(Dispatchers.Default)",
            Regex("""val noteSummaries:\s*StateFlow<List<NoteSummary>>\s*=\s*repository\.observeNoteSummaries\(\)\s*\.flowOn\(Dispatchers\.Default\)""")
                .containsMatchIn(viewModelSrc)
        )
        listOf("availableFolders", "availableTags", "knowledgeGraph", "flashcards", "dataviewSummary").forEach { flowName ->
            assertTrue(
                "NotesViewModel.$flowName must apply .flowOn(Dispatchers.Default)",
                Regex("""val $flowName:[\s\S]{0,320}?\.flowOn\(Dispatchers\.Default\)""").containsMatchIn(viewModelSrc)
            )
        }

        // 3. Security & Backup Exclusion (ApiKeyCipher, AppSettingsStore, XML rules, AndroidManifest)
        val cipherSrc = File(appMain, "java/com/ideanotes/pro/cloud/ApiKeyCipher.kt").readText()
        assertTrue("ApiKeyCipher must use AES/GCM/NoPadding", cipherSrc.contains("\"AES/GCM/NoPadding\""))
        assertTrue("AndroidKeystoreApiKeyCipher must use AndroidKeyStore", cipherSrc.contains("\"AndroidKeyStore\""))
        assertTrue("AndroidKeystoreApiKeyCipher must configure BLOCK_MODE_GCM", cipherSrc.contains("KeyProperties.BLOCK_MODE_GCM"))
        assertTrue("AndroidKeystoreApiKeyCipher must configure ENCRYPTION_PADDING_NONE", cipherSrc.contains("KeyProperties.ENCRYPTION_PADDING_NONE"))

        val settingsStoreSrc = File(appMain, "java/com/ideanotes/pro/cloud/AppSettingsStore.kt").readText()
        assertTrue(
            "AppSettingsStore(context) must wire AndroidKeystoreApiKeyCipher()",
            Regex("""constructor\(context: Context\)\s*:\s*this\([\s\S]{0,200}?apiKeyCipher\s*=\s*AndroidKeystoreApiKeyCipher\(\)""")
                .containsMatchIn(settingsStoreSrc)
        )

        // Runtime verification: AES-GCM encryption, tamper rejection, and legacy plaintext migration
        val aesKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val cipher = AesGcmApiKeyCipher { aesKey }
        val secretApiKey = "dummy-gemini-test-25"
        val enc1 = cipher.encrypt(secretApiKey)
        val enc2 = cipher.encrypt(secretApiKey)
        assertTrue("Encrypted key must carry enc:v1: prefix", enc1.startsWith(AesGcmApiKeyCipher.PREFIX))
        assertTrue("AES-GCM must randomize IV per encryption", enc1 != enc2)
        assertEquals(secretApiKey, cipher.decrypt(enc1))
        assertEquals(secretApiKey, cipher.decrypt(enc2))
        val tamperedCiphertext = enc1.dropLast(2) + if (enc1.endsWith("AA")) "BB" else "AA"
        assertNull("Tampered AES-GCM ciphertext must fail authentication", cipher.decrypt(tamperedCiphertext))

        val backingMap = mutableMapOf<String, Any?>()
        val fakePrefs = object : SharedPreferences {
            override fun getAll(): MutableMap<String, *> = backingMap
            override fun getString(key: String?, defValue: String?): String? = backingMap[key] as? String ?: defValue
            override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
            override fun getInt(key: String?, defValue: Int): Int = backingMap[key] as? Int ?: defValue
            override fun getLong(key: String?, defValue: Long): Long = backingMap[key] as? Long ?: defValue
            override fun getFloat(key: String?, defValue: Float): Float = backingMap[key] as? Float ?: defValue
            override fun getBoolean(key: String?, defValue: Boolean): Boolean = backingMap[key] as? Boolean ?: defValue
            override fun contains(key: String?): Boolean = backingMap.containsKey(key)
            override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
            override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
            override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
                private val pending = mutableMapOf<String, Any?>()
                override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
                override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = this
                override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
                override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
                override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
                override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply { if (key != null) pending[key] = value }
                override fun remove(key: String?): SharedPreferences.Editor = apply { if (key != null) pending[key] = null }
                override fun clear(): SharedPreferences.Editor = apply { backingMap.clear() }
                override fun commit(): Boolean { apply(); return true }
                override fun apply() {
                    pending.forEach { (k, v) -> if (v == null) backingMap.remove(k) else backingMap[k] = v }
                }
            }
        }
        val encryptedStore = AppSettingsStore(fakePrefs, buildConfigApiKeyFallback = "", apiKeyCipher = cipher)
        encryptedStore.setGeminiApiKey(secretApiKey)
        val rawStored = backingMap["gemini_api_key"] as? String
        assertNotNull("Encrypted key must be persisted in SharedPreferences", rawStored)
        assertTrue("Stored key must be encrypted with enc:v1: prefix", rawStored!!.startsWith(AesGcmApiKeyCipher.PREFIX))
        assertFalse("Plaintext API key must never be stored in SharedPreferences", rawStored.contains(secretApiKey))
        assertEquals(secretApiKey, encryptedStore.getGeminiApiKey())

        // Legacy plaintext migration on read
        backingMap["gemini_api_key"] = "legacy-plain-api-key"
        val migratedStore = AppSettingsStore(fakePrefs, buildConfigApiKeyFallback = "", apiKeyCipher = cipher)
        assertEquals("legacy-plain-api-key", migratedStore.getGeminiApiKey())
        val migratedRaw = backingMap["gemini_api_key"] as? String
        assertTrue("Legacy plaintext API key must auto-migrate to enc:v1: on read", migratedRaw.orEmpty().startsWith(AesGcmApiKeyCipher.PREFIX))

        val dataExtractionRules = File(appMain, "res/xml/data_extraction_rules.xml").readText()
        assertTrue(
            "data_extraction_rules.xml must exclude ideanotes_pro_settings.xml from cloud-backup",
            Regex("""<cloud-backup>[\s\S]*?<exclude\s+domain="sharedpref"\s+path="ideanotes_pro_settings\.xml"\s*/>[\s\S]*?</cloud-backup>""")
                .containsMatchIn(dataExtractionRules)
        )
        assertTrue(
            "data_extraction_rules.xml must exclude ideanotes_pro_settings.xml from device-transfer",
            Regex("""<device-transfer>[\s\S]*?<exclude\s+domain="sharedpref"\s+path="ideanotes_pro_settings\.xml"\s*/>[\s\S]*?</device-transfer>""")
                .containsMatchIn(dataExtractionRules)
        )

        val backupRules = File(appMain, "res/xml/backup_rules.xml").readText()
        assertTrue(
            "backup_rules.xml must exclude ideanotes_pro_settings.xml from full-backup-content",
            Regex("""<full-backup-content>[\s\S]*?<exclude\s+domain="sharedpref"\s+path="ideanotes_pro_settings\.xml"\s*/>[\s\S]*?</full-backup-content>""")
                .containsMatchIn(backupRules)
        )

        val manifestSrc = File(appMain, "AndroidManifest.xml").readText()
        assertTrue("AndroidManifest.xml must declare android:dataExtractionRules", manifestSrc.contains("android:dataExtractionRules=\"@xml/data_extraction_rules\""))
        assertTrue("AndroidManifest.xml must declare android:fullBackupContent", manifestSrc.contains("android:fullBackupContent=\"@xml/backup_rules\""))

        // 4. Room DB Backward Compatibility (AppDatabase)
        val appDatabaseSrc = File(appMain, "java/com/ideanotes/pro/data/AppDatabase.kt").readText()
        assertTrue("AppDatabase must stay at version = 4", Regex("""version\s*=\s*4\b""").containsMatchIn(appDatabaseSrc))
        assertTrue("AppDatabase must define MIGRATION_1_2", appDatabaseSrc.contains("val MIGRATION_1_2"))
        assertTrue("AppDatabase must define MIGRATION_2_3", appDatabaseSrc.contains("val MIGRATION_2_3"))
        assertTrue("AppDatabase must define MIGRATION_3_4", appDatabaseSrc.contains("val MIGRATION_3_4"))
        assertTrue(
            "AppDatabase must register non-destructive migrations",
            appDatabaseSrc.contains(".addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)")
        )
        assertFalse("AppDatabase must NOT use fallbackToDestructiveMigration", appDatabaseSrc.contains("fallbackToDestructiveMigration"))
    }


    // =========================================================================
    // UAT 19: STORY-03 144Hz Ink Engine, Offscreen Bitmap Cache, Stylus Motion
    //         Prediction & Viewport Paper Culling Audit
    // =========================================================================
    @Test
    fun uat19_story03HighRefreshInkEngineAndViewportCullingAudit() {
        fun resolveProjectRoot(): File {
            val direct = File("settings.gradle.kts")
            if (direct.exists()) return File(".").canonicalFile
            val parent = File("../settings.gradle.kts")
            if (parent.exists()) return File("..").canonicalFile
            error("Unable to locate project root (settings.gradle.kts) from ${File(".").absolutePath}")
        }

        val rootDir = resolveProjectRoot()

        // 1. Pure-JVM :core:model Boundary (InkRenderingEngine.kt)
        val inkEngineFile = File(rootDir, "core/model/src/main/java/com/ideanotes/pro/ink/InkRenderingEngine.kt")
        assertTrue("InkRenderingEngine.kt must exist in :core:model", inkEngineFile.exists())
        val inkEngineSrc = inkEngineFile.readText()
        assertFalse(
            "InkRenderingEngine.kt in :core:model must have ZERO android.* imports",
            Regex("""(?m)^\s*import\s+android\.""").containsMatchIn(inkEngineSrc)
        )
        assertTrue("InkRenderingEngine.kt must define VariablePressureNib", inkEngineSrc.contains("object VariablePressureNib"))
        assertTrue("InkRenderingEngine.kt must define PaperViewportCuller", inkEngineSrc.contains("object PaperViewportCuller"))
        assertTrue("InkRenderingEngine.kt must define StylusMotionPredictor", inkEngineSrc.contains("class StylusMotionPredictor"))

        // Runtime verification: VariablePressureNib
        val lightWidth = VariablePressureNib.computeSegmentWidth(baseWidth = 6f, pressure = 0.2f)
        val heavyWidth = VariablePressureNib.computeSegmentWidth(baseWidth = 6f, pressure = 1.2f)
        assertTrue("Higher stylus pressure must produce wider stroke ($lightWidth < $heavyWidth)", heavyWidth > lightWidth)
        assertEquals(
            "Highlighter strokes must maintain uniform baseWidth",
            24f,
            VariablePressureNib.computeSegmentWidth(baseWidth = 24f, pressure = 1.4f, isHighlighter = true),
            0.001f
        )
        assertEquals(
            "Shape strokes must maintain uniform baseWidth",
            5f,
            VariablePressureNib.computeSegmentWidth(baseWidth = 5f, pressure = 0.15f, isShape = true),
            0.001f
        )
        val pressureStroke = InkStroke(
            colorArgb = INK_COLOR,
            strokeWidth = 5f,
            points = listOf(
                InkPoint(10f, 20f, 1000L, pressure = 0.25f),
                InkPoint(30f, 22f, 1007L, pressure = 0.70f),
                InkPoint(50f, 24f, 1014L, pressure = 1.15f)
            )
        )
        val segments = VariablePressureNib.buildVariablePressureSegments(pressureStroke)
        assertEquals("3-point stroke should emit 2 midpoint-smoothed segments", 2, segments.size)
        assertTrue("Increasing pressure must widen subsequent segment", segments[1].width > segments[0].width)

        // Runtime verification: PaperViewportCuller
        val culled = PaperViewportCuller.computeLineRange(
            stepPx = 72f,
            totalSpanPx = 48000f,
            visibleStartPx = 10000f,
            visibleEndPx = 11440f,
            overscanSteps = 2
        )
        assertFalse("Visible viewport range must not be empty", culled.isEmpty)
        assertTrue("Culled startIndex must skip offscreen top lines", culled.startIndex >= 130)
        assertTrue("Culled endIndex must skip offscreen bottom lines", culled.endIndex <= 170)
        assertTrue(
            "Invalid stepPx must return empty VisibleRange",
            PaperViewportCuller.computeLineRange(stepPx = 0f, totalSpanPx = 1000f).isEmpty
        )

        // Runtime verification: StylusMotionPredictor
        val predictor = StylusMotionPredictor(lookAheadMs = 12L, maxExtrapolationPx = 48f)
        assertNull("Predictor needs at least 2 samples before predicting", predictor.predictNextPoint())
        predictor.recordSample(100f, 200f, 1000L, 0.5f)
        assertNull("Single sample must not predict", predictor.predictNextPoint())
        predictor.recordSample(114f, 200f, 1007L, 0.6f)
        predictor.recordSample(128f, 200f, 1014L, 0.7f)
        val predicted = predictor.predictNextPoint()
        assertNotNull("3 monotonic samples must yield a predicted point", predicted)
        assertTrue("Predicted X must extrapolate forward past 128f", predicted!!.x > 128f)
        assertTrue("Predicted extrapolation must stay clamped within maxExtrapolationPx", (predicted.x - 128f) <= 48.01f)
        assertEquals("Predicted timestamp must advance by lookAheadMs", 1026L, predicted.timestamp)
        predictor.reset()
        assertNull("Reset predictor must clear prior samples", predictor.predictNextPoint())

        // 2. Offscreen Cache & Stylus Prediction (:feature:ink)
        val cacheFile = File(rootDir, "feature/ink/src/main/java/com/ideanotes/pro/ink/CommittedInkBitmapCache.kt")
        assertTrue("CommittedInkBitmapCache.kt must exist in :feature:ink", cacheFile.exists())
        val cacheSrc = cacheFile.readText()
        assertEquals("MAX_BITMAP_DIM_PX must be bounded at 4096", 4096, CommittedInkBitmapCache.MAX_BITMAP_DIM_PX)
        val oversizedSpec = CommittedInkBitmapCache.computeBackingSize(canvasWidthPx = 2400, canvasHeightPx = 16000)
        assertTrue("Backing bitmap height must not exceed MAX_BITMAP_DIM_PX", oversizedSpec.bitmapHeight <= 4096)
        assertTrue("Backing bitmap width must scale proportionally", oversizedSpec.bitmapWidth in 1..4096)
        assertTrue("Oversized canvas must apply downscale factor < 1f", oversizedSpec.scale < 1f)
        assertTrue("CommittedInkBitmapCache must pool reusablePath", cacheSrc.contains("private val reusablePath = Path()"))
        assertTrue("CommittedInkBitmapCache must pool reusablePaint", cacheSrc.contains("private val reusablePaint = Paint()"))
        assertTrue("CommittedInkBitmapCache must track renderCount", cacheSrc.contains("var renderCount: Int = 0"))
        assertTrue("CommittedInkBitmapCache must expose recycle()", cacheSrc.contains("fun recycle()"))
        assertTrue("CommittedInkBitmapCache.recycle must recycle backingBitmap", cacheSrc.contains("backingBitmap?.takeIf { !it.isRecycled }?.recycle()"))

        val interceptFile = File(rootDir, "feature/ink/src/main/java/com/ideanotes/pro/ui/StylusInterceptFrameLayout.kt")
        assertTrue("StylusInterceptFrameLayout.kt must exist in :feature:ink", interceptFile.exists())
        val interceptSrc = interceptFile.readText()
        assertTrue(
            "StylusInterceptFrameLayout must expose onPredictedStylusPoint callback",
            interceptSrc.contains("var onPredictedStylusPoint: (InkPoint?) -> Unit")
        )
        assertTrue(
            "StylusInterceptFrameLayout must ingest batched historical MotionEvent samples",
            interceptSrc.contains("for (h in 0 until event.historySize)") &&
                Regex("""event\.getHistoricalX\((?:ptrIdx,\s*)?h\)""").containsMatchIn(interceptSrc) &&
                Regex("""event\.getHistoricalY\((?:ptrIdx,\s*)?h\)""").containsMatchIn(interceptSrc) &&
                interceptSrc.contains("event.getHistoricalEventTime(h)") &&
                Regex("""event\.getHistoricalPressure\((?:ptrIdx,\s*)?h\)""").containsMatchIn(interceptSrc)
        )
        assertTrue(
            "StylusInterceptFrameLayout must reset predictor and clear predicted point on pinch",
            (Regex("""fun resetCaptureState\([\s\S]{0,120}?motionPredictor\.reset\(\)[\s\S]{0,80}?onPredictedStylusPoint\(null\)""")
                .containsMatchIn(interceptSrc) &&
                Regex("""isTwoFingerGesture\([\s\S]{0,160}?resetCaptureState\(cancelStroke = true\)""")
                    .containsMatchIn(interceptSrc)) ||
                Regex("""isTwoFingerGesture\([\s\S]{0,160}?motionPredictor\.reset\(\)[\s\S]{0,80}?onPredictedStylusPoint\(null\)""")
                    .containsMatchIn(interceptSrc)
        )
        assertTrue(
            "StylusInterceptFrameLayout must reset predictor and clear predicted point on UP/CANCEL",
            Regex("""MotionEvent\.ACTION_UP,\s*MotionEvent\.ACTION_CANCEL[\s\S]{0,360}?motionPredictor\.reset\(\)[\s\S]{0,80}?onPredictedStylusPoint\(null\)""")
                .containsMatchIn(interceptSrc)
        )

        // 3. 144Hz Canvas Wiring (UnifiedNoteCanvas.kt)
        val canvasFile = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt")
        assertTrue("UnifiedNoteCanvas.kt must exist in :app", canvasFile.exists())
        val canvasSrc = canvasFile.readText()

        assertTrue(
            "UnifiedNoteCanvas must remember CommittedInkBitmapCache",
            canvasSrc.contains("val committedInkCache = remember { CommittedInkBitmapCache() }")
        )
        assertTrue(
            "UnifiedNoteCanvas must recycle committedInkCache inside DisposableEffect",
            Regex("""DisposableEffect\(Unit\)\s*\{\s*onDispose\s*\{[^}]*committedInkCache\.recycle\(\)[^}]*\}\s*\}""")
                .containsMatchIn(canvasSrc)
        )
        assertTrue(
            "UnifiedNoteCanvas must pool reusableStrokePath",
            canvasSrc.contains("val reusableStrokePath = remember { Path() }")
        )
        assertTrue(
            "UnifiedNoteCanvas must pool reusableLassoPath",
            canvasSrc.contains("val reusableLassoPath = remember { Path() }")
        )
        assertTrue(
            "UnifiedNoteCanvas must reset reusableLassoPath in lasso Canvas",
            canvasSrc.contains("reusableLassoPath.reset()")
        )
        val drawInkStrokeBody = canvasSrc.substringAfter("private fun DrawScope.drawInkStroke(")
        assertTrue("drawInkStroke must accept pooledPath: Path and reset it", drawInkStrokeBody.contains("pooledPath.reset()"))
        assertFalse(
            "drawInkStroke must NOT allocate Path() per frame",
            drawInkStrokeBody.contains("Path()")
        )
        assertTrue(
            "drawInkStroke must use VariablePressureNib.buildVariablePressureSegments for pen/draw strokes",
            drawInkStrokeBody.contains("VariablePressureNib.buildVariablePressureSegments(stroke)")
        )
        val totalPathAllocations = Regex("""\bPath\(\)""").findAll(canvasSrc).count()
        assertEquals(
            "UnifiedNoteCanvas must allocate Path() only twice (reusableStrokePath & reusableLassoPath)",
            2,
            totalPathAllocations
        )

        val drawPaperTemplateBody = canvasSrc
            .substringAfter("private fun DrawScope.drawPaperTemplate(")
            .substringBefore("private fun PenShortcutsHelpDialog")
        listOf("RULED", "GRID", "DOTS", "CORNELL", "DARK").forEach { templateName ->
            val branchStart = drawPaperTemplateBody.indexOf("PaperTemplate.$templateName ->")
            assertTrue("drawPaperTemplate must handle PaperTemplate.$templateName", branchStart >= 0)
            val nextBranch = drawPaperTemplateBody.indexOf("PaperTemplate.", startIndex = branchStart + 20)
            val branchBody = if (nextBranch > branchStart) {
                drawPaperTemplateBody.substring(branchStart, nextBranch)
            } else {
                drawPaperTemplateBody.substring(branchStart)
            }
            assertTrue(
                "drawPaperTemplate($templateName) must use PaperViewportCuller.computeLineRange",
                branchBody.contains("PaperViewportCuller.computeLineRange(")
            )
        }

        assertTrue(
            "UnifiedNoteCanvas must wire container.onPredictedStylusPoint to predictedPoint",
            Regex("""container\.onPredictedStylusPoint\s*=\s*\{[\s\S]{0,360}?predictedPoint\s*=""").containsMatchIn(canvasSrc)
        )
        assertTrue(
            "UnifiedNoteCanvas must append predictedPoint only to livePoints preview",
            Regex("""val pred = predictedPoint[\s\S]{0,900}?addAll\(activePoints\)\s*add\(pred\)""").containsMatchIn(canvasSrc)
        )
        val finishedStrokeBlock = canvasSrc
            .substringAfter("val finishedPoints = activePoints.toList()")
            .substringBefore("// 1. Stylus double-tap")
        assertFalse(
            "Committed finishedStroke must NEVER include predictedPoint",
            finishedStrokeBlock.contains("predictedPoint")
        )
    }


    // =========================================================================
    // UAT 20: STORY-04 Transactional Single-Undo Eraser, Atomic Pinch-Pan,
    //         2D Fling, Pointer-ID Palm Rejection, Real IME Focus & Page Turns
    // =========================================================================
    @Test
    fun uat20_story04GesturesPalmRejectionTransactionalEraserAndPageTurnsAudit() = runTest {
        fun resolveProjectRoot(): File {
            val direct = File("settings.gradle.kts")
            if (direct.exists()) return File(".").canonicalFile
            val parent = File("../settings.gradle.kts")
            if (parent.exists()) return File("..").canonicalFile
            error("Unable to locate project root (settings.gradle.kts) from ${File(".").absolutePath}")
        }

        val rootDir = resolveProjectRoot()

        // 1. Transactional Single-Undo Eraser (InkModels, NotesCoordinator, NotesViewModel, IdeaNotesScreen, UnifiedNoteCanvas)
        val inkEngine = InkEngine()
        val s1 = makeStroke(listOf(40f to 40f, 80f to 40f), startTimeMs = 1000L)
        val s2 = makeStroke(listOf(140f to 40f, 180f to 40f), startTimeMs = 1100L)
        val s3 = makeStroke(listOf(300f to 300f, 340f to 300f), startTimeMs = 1200L)
        inkEngine.addStroke(s1)
        inkEngine.addStroke(s2)
        inkEngine.addStroke(s3)
        assertEquals(3, inkEngine.strokes.size)

        // Single erase drag across s1 and s2 must collapse into 1 undo entry
        inkEngine.beginEraseTransaction()
        assertEquals(1, inkEngine.eraseNearInTransaction(60f, 40f, radius = 28f))
        assertEquals(1, inkEngine.eraseNearInTransaction(160f, 40f, radius = 28f))
        assertEquals(1, inkEngine.strokes.size)
        assertTrue("Non-empty erase transaction must commit 1 undo snapshot", inkEngine.endEraseTransaction())
        assertTrue(inkEngine.undo())
        assertEquals("Single undo must restore ALL strokes erased in the transaction", 3, inkEngine.strokes.size)

        // Empty erase transaction must not pollute undo stack
        inkEngine.beginEraseTransaction()
        assertEquals(0, inkEngine.eraseNearInTransaction(900f, 900f, radius = 20f))
        assertFalse("Empty erase transaction must return false", inkEngine.endEraseTransaction())

        // Coordinator-level transactional eraser runtime check
        val repo = InMemoryNoteRepository()
        val dummyRecognizer = object : HandwritingRecognitionService {
            override val languageTag: String = "en-US"
            override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>): Result<String> = Result.success("")
            override suspend fun recognizeTableCells(table: DetectedTable, strokes: List<InkStroke>): Map<Pair<Int, Int>, String> = emptyMap()
        }
        val coordinator = NotesCoordinator(repo, dummyRecognizer, stubAiService())
        coordinator.createNewNote(initialTitle = "STORY-04 Transactional Eraser")
        coordinator.addStroke(s1)
        coordinator.addStroke(s2)
        coordinator.addStroke(s3)
        coordinator.beginEraseTransaction()
        assertEquals(1, coordinator.eraseAtInTransaction(60f, 40f, 28f))
        assertEquals(1, coordinator.eraseAtInTransaction(160f, 40f, 28f))
        assertEquals(1, coordinator.uiState.value.strokes.size)
        assertTrue(coordinator.endEraseTransaction())
        coordinator.undoStroke()
        assertEquals("Coordinator single undo must restore both erased strokes", 3, coordinator.uiState.value.strokes.size)

        val inkModelsSrc = File(rootDir, "core/model/src/main/java/com/ideanotes/pro/ink/InkModels.kt").readText()
        assertTrue("InkModels.kt must define beginEraseTransaction()", inkModelsSrc.contains("fun beginEraseTransaction()"))
        assertTrue("InkModels.kt must define eraseNearInTransaction()", inkModelsSrc.contains("fun eraseNearInTransaction("))
        assertTrue("InkModels.kt must define endEraseTransaction()", inkModelsSrc.contains("fun endEraseTransaction(): Boolean"))

        val coordinatorSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/NotesCoordinator.kt").readText()
        assertTrue("NotesCoordinator must expose beginEraseTransaction()", coordinatorSrc.contains("fun beginEraseTransaction()"))
        assertTrue("NotesCoordinator must expose eraseAtInTransaction()", coordinatorSrc.contains("fun eraseAtInTransaction("))
        assertTrue("NotesCoordinator must delegate to inkEngine.eraseNearInTransaction", coordinatorSrc.contains("inkEngine.eraseNearInTransaction(x, y, radius)"))
        assertTrue("NotesCoordinator must expose suspend fun endEraseTransaction()", coordinatorSrc.contains("suspend fun endEraseTransaction(): Boolean"))

        val viewModelSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/NotesViewModel.kt").readText()
        assertTrue("NotesViewModel must expose beginEraseTransaction()", viewModelSrc.contains("fun beginEraseTransaction()"))
        assertTrue("NotesViewModel must expose eraseAtInTransaction()", viewModelSrc.contains("fun eraseAtInTransaction("))
        assertTrue("NotesViewModel must expose endEraseTransaction()", viewModelSrc.contains("fun endEraseTransaction()"))

        val screenSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        assertTrue("IdeaNotesScreen must wire onBeginEraseTransaction", screenSrc.contains("onBeginEraseTransaction = viewModel::beginEraseTransaction"))
        assertTrue("IdeaNotesScreen must wire onEraseAtInTransaction", screenSrc.contains("onEraseAtInTransaction = viewModel::eraseAtInTransaction"))
        assertTrue("IdeaNotesScreen must wire onEndEraseTransaction", screenSrc.contains("onEndEraseTransaction = viewModel::endEraseTransaction"))

        val canvasSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt").readText()
        assertTrue(
            "UnifiedNoteCanvas must detect hardware tail eraser via TOOL_TYPE_ERASER",
            canvasSrc.contains("val isHardwareEraser = ev.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER")
        )
        assertTrue(
            "UnifiedNoteCanvas must activate transactional eraser for both InkToolMode.ERASER and TOOL_TYPE_ERASER",
            canvasSrc.contains("activeGestureIsErasing = latestToolMode == InkToolMode.ERASER || isHardwareEraser")
        )
        assertTrue("UnifiedNoteCanvas must call latestOnBeginEraseTransaction()", canvasSrc.contains("latestOnBeginEraseTransaction()"))
        assertTrue("UnifiedNoteCanvas must call latestOnEraseAtInTransaction()", canvasSrc.contains("latestOnEraseAtInTransaction("))
        val endEraseCalls = Regex("""latestOnEndEraseTransaction\(\)""").findAll(canvasSrc).count()
        assertTrue("UnifiedNoteCanvas must end erase transactions on UP, CANCEL, and cancel-stroke (found $endEraseCalls)", endEraseCalls >= 3)

        // 2. Atomic Pinch-Pan, 2D Fling & Pointer-ID Palm Rejection (CanvasZoomHelper, StylusInterceptFrameLayout, UnifiedNoteCanvas)
        val pinchPan = CanvasZoomHelper.computeAtomicPinchPan(
            oldZoom = 1.0f,
            scaleFactor = 1.5f,
            oldScrollX = 100f,
            oldScrollY = 200f,
            prevFocusX = 300f,
            prevFocusY = 400f,
            currFocusX = 340f,
            currFocusY = 380f
        )
        assertEquals(1.5f, pinchPan.newZoom, 0.001f)
        // Focal doc point (400, 600) must map to currFocus (340, 380) at zoom 1.5 -> scroll = (260, 520)
        assertEquals(260f, pinchPan.newScrollX, 0.01f)
        assertEquals(520f, pinchPan.newScrollY, 0.01f)

        val flingStep1 = CanvasZoomHelper.computeDampedFlingStep(vx = 800f, vy = -600f, dtSeconds = 0.016f)
        assertFalse("Initial fling step must still be moving", flingStep1.isStopped)
        assertTrue("Fling velocity magnitude must decay over time", hypot(flingStep1.vx, flingStep1.vy) < hypot(800f, -600f))
        val flingStopped = CanvasZoomHelper.computeDampedFlingStep(vx = 10f, vy = 10f, dtSeconds = 0.016f)
        assertTrue("Sub-threshold fling velocity must stop cleanly", flingStopped.isStopped)

        val zoomHelperSrc = File(rootDir, "core/model/src/main/java/com/ideanotes/pro/ui/CanvasZoomHelper.kt").readText()
        assertTrue("CanvasZoomHelper must define computeAtomicPinchPan", zoomHelperSrc.contains("fun computeAtomicPinchPan("))
        assertTrue("CanvasZoomHelper must define computeDampedFlingStep", zoomHelperSrc.contains("fun computeDampedFlingStep("))

        val interceptSrc = File(rootDir, "feature/ink/src/main/java/com/ideanotes/pro/ui/StylusInterceptFrameLayout.kt").readText()
        assertTrue("StylusInterceptFrameLayout must track activePointerId", interceptSrc.contains("private var activePointerId: Int = MotionEvent.INVALID_POINTER_ID"))
        assertTrue("StylusInterceptFrameLayout must expose onPinchPan", interceptSrc.contains("var onPinchPan:"))
        assertTrue("StylusInterceptFrameLayout must expose onTwoFingerFling", interceptSrc.contains("var onTwoFingerFling:"))
        assertTrue(
            "isTwoFingerGesture must exclude both TOOL_TYPE_STYLUS and TOOL_TYPE_ERASER across all pointers",
            interceptSrc.contains("toolType == MotionEvent.TOOL_TYPE_STYLUS") &&
                interceptSrc.contains("toolType == MotionEvent.TOOL_TYPE_ERASER") &&
                Regex("""fun isTwoFingerGesture\(ev: MotionEvent\): Boolean[\s\S]{0,220}?isStylusOrEraserTool\(ev\.getToolType\(i\)\)""").containsMatchIn(interceptSrc)
        )
        assertTrue(
            "StylusInterceptFrameLayout must reject stray palm touches while stylus/eraser is capturing",
            Regex("""if \(capturing && isStylusOrEraserTool\(activeToolType\)\)""").findAll(interceptSrc).count() >= 2
        )
        assertTrue(
            "StylusInterceptFrameLayout must resolve active pointer via findPointerIndex(activePointerId)",
            interceptSrc.contains("event.findPointerIndex(activePointerId)")
        )

        assertTrue("UnifiedNoteCanvas must wire container.onPinchPan", canvasSrc.contains("container.onPinchPan = {"))
        assertTrue("UnifiedNoteCanvas must call CanvasZoomHelper.computeAtomicPinchPan", canvasSrc.contains("CanvasZoomHelper.computeAtomicPinchPan("))
        assertTrue("UnifiedNoteCanvas must wire container.onTwoFingerFling", canvasSrc.contains("container.onTwoFingerFling = {"))
        assertTrue("UnifiedNoteCanvas must call CanvasZoomHelper.computeDampedFlingStep", canvasSrc.contains("CanvasZoomHelper.computeDampedFlingStep("))

        // 3. Real IME Focus & Hardware Page Turns (MainActivity, IdeaNotesScreen, UnifiedNoteCanvas)
        val mainActivitySrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/MainActivity.kt").readText()
        assertTrue(
            "MainActivity.onKeyDown must query WindowInsetsCompat.Type.ime() for real IME focus",
            Regex("""ViewCompat\.getRootWindowInsets\(window\.decorView\)\s*\?\.isVisible\(WindowInsetsCompat\.Type\.ime\(\)\)\s*==\s*true""")
                .containsMatchIn(mainActivitySrc)
        )
        assertFalse(
            "MainActivity.onKeyDown must NOT pass hardcoded isTextInputFocused = false",
            mainActivitySrc.contains("isTextInputFocused = false")
        )
        assertTrue(
            "MainActivity must pass isTextInputFocused = isImeVisible to StylusShortcutRouter.resolveAction",
            mainActivitySrc.contains("isTextInputFocused = isImeVisible")
        )
        assertTrue(
            "MainActivity.onKeyDown must handle StylusHardwareAction.NEXT_PAGE and return true",
            Regex("""StylusHardwareAction\.NEXT_PAGE\s*->\s*\{\s*hardwarePageTurnDirection\s*=\s*1\s*hardwarePageTurnTrigger\+\+[\s\S]{0,80}?true\s*\}""")
                .containsMatchIn(mainActivitySrc)
        )
        assertTrue(
            "MainActivity.onKeyDown must handle StylusHardwareAction.PREVIOUS_PAGE and return true",
            Regex("""StylusHardwareAction\.PREVIOUS_PAGE\s*->\s*\{\s*hardwarePageTurnDirection\s*=\s*-1\s*hardwarePageTurnTrigger\+\+[\s\S]{0,80}?true\s*\}""")
                .containsMatchIn(mainActivitySrc)
        )
        assertTrue("MainActivity must pass hardwarePageTurnTrigger to IdeaNotesScreen", mainActivitySrc.contains("hardwarePageTurnTrigger = hardwarePageTurnTrigger"))
        assertTrue("MainActivity must pass hardwarePageTurnDirection to IdeaNotesScreen", mainActivitySrc.contains("hardwarePageTurnDirection = hardwarePageTurnDirection"))

        assertTrue("IdeaNotesScreen must forward hardwarePageTurnTrigger to UnifiedNoteCanvas", screenSrc.contains("hardwarePageTurnTrigger = hardwarePageTurnTrigger"))
        assertTrue("IdeaNotesScreen must forward hardwarePageTurnDirection to UnifiedNoteCanvas", screenSrc.contains("hardwarePageTurnDirection = hardwarePageTurnDirection"))

        assertTrue(
            "UnifiedNoteCanvas must drive paged scroll via LaunchedEffect(hardwarePageTurnTrigger)",
            Regex("""LaunchedEffect\(hardwarePageTurnTrigger\)[\s\S]{0,420}?latestIsPaged[\s\S]{0,420}?pageScrollState\.animateScrollTo\(""")
                .containsMatchIn(canvasSrc)
        )
    }


    // =========================================================================
    // UAT 21: STORY-05 Edge-to-Edge, Dark-Safe Themes, Complete M3/E-Ink
    //         Surface/Error Tokens (WCAG AA) & E-Ink Modal Dialog Routing
    // =========================================================================
    @Test
    fun uat21_story05EdgeToEdgeThemesTokensAndEInkModalRouting() {
        fun resolveProjectRoot(): File {
            val direct = File("settings.gradle.kts")
            if (direct.exists()) return File(".").canonicalFile
            val parent = File("../settings.gradle.kts")
            if (parent.exists()) return File("..").canonicalFile
            error("Unable to locate project root (settings.gradle.kts) from ${File(".").absolutePath}")
        }

        val rootDir = resolveProjectRoot()

        // 1. Edge-to-Edge + SystemBarStyle in MainActivity.kt (zero deprecated bar color setters)
        val mainActivitySrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/MainActivity.kt").readText()
        assertTrue(
            "MainActivity.kt must import enableEdgeToEdge",
            mainActivitySrc.contains("import androidx.activity.enableEdgeToEdge")
        )
        assertTrue(
            "MainActivity.kt must import SystemBarStyle",
            mainActivitySrc.contains("import androidx.activity.SystemBarStyle")
        )
        assertTrue(
            "MainActivity.kt must call enableEdgeToEdge with statusBarStyle and navigationBarStyle",
            Regex("""enableEdgeToEdge\(\s*statusBarStyle\s*=[\s\S]{0,120}?navigationBarStyle\s*=""").containsMatchIn(mainActivitySrc)
        )
        assertTrue(
            "MainActivity.kt must configure both SystemBarStyle.light and SystemBarStyle.dark",
            mainActivitySrc.contains("SystemBarStyle.light(") && mainActivitySrc.contains("SystemBarStyle.dark(")
        )
        assertFalse(
            "MainActivity.kt must NOT assign deprecated window.statusBarColor =",
            Regex("""window\.statusBarColor\s*=""").containsMatchIn(mainActivitySrc)
        )
        assertFalse(
            "MainActivity.kt must NOT assign deprecated window.navigationBarColor =",
            Regex("""window\.navigationBarColor\s*=""").containsMatchIn(mainActivitySrc)
        )

        // 2. Dark-safe #161618 themes.xml and values-night/themes.xml
        val dayThemeFile = File(rootDir, "app/src/main/res/values/themes.xml")
        val nightThemeFile = File(rootDir, "app/src/main/res/values-night/themes.xml")
        assertTrue("values/themes.xml must exist", dayThemeFile.exists())
        assertTrue("values-night/themes.xml must exist", nightThemeFile.exists())
        val dayThemeXml = dayThemeFile.readText()
        val nightThemeXml = nightThemeFile.readText()
        listOf("values/themes.xml" to dayThemeXml, "values-night/themes.xml" to nightThemeXml).forEach { (label, xml) ->
            assertTrue(
                "$label must set dark-safe #161618 windowBackground",
                xml.contains("<item name=\"android:windowBackground\">#161618</item>")
            )
            assertTrue(
                "$label must set transparent statusBarColor",
                xml.contains("<item name=\"android:statusBarColor\">@android:color/transparent</item>")
            )
            assertTrue(
                "$label must set transparent navigationBarColor",
                xml.contains("<item name=\"android:navigationBarColor\">@android:color/transparent</item>")
            )
        }

        // 3. Complete surfaceContainer* & error* M3/E-Ink tokens with WCAG AA contrast (>= 4.5:1)
        //    and LocalEInkDisplayState provided in EInkDisplaySurface
        val eInkThemeSrc = File(rootDir, "core/designsystem/src/main/java/com/ideanotes/pro/ui/EInkTheme.kt").readText()
        assertTrue(
            "EInkTheme.kt must define LocalEInkDisplayState",
            eInkThemeSrc.contains("val LocalEInkDisplayState = compositionLocalOf")
        )
        assertTrue(
            "EInkDisplaySurface must provide LocalEInkDisplayState via CompositionLocalProvider",
            Regex("""CompositionLocalProvider\(LocalEInkDisplayState provides displayState\)""").containsMatchIn(eInkThemeSrc)
        )

        val requiredTokens = listOf(
            "surfaceContainerLowest =",
            "surfaceContainerLow =",
            "surfaceContainer =",
            "surfaceContainerHigh =",
            "surfaceContainerHighest =",
            "error =",
            "onError =",
            "errorContainer =",
            "onErrorContainer ="
        )
        requiredTokens.forEach { token ->
            val count = Regex(Regex.escape(token)).findAll(eInkThemeSrc).count()
            assertTrue(
                "EInkTheme.kt must define '$token' across all 4 schemes (ObsidianDark, PaperLight, EInk, eInkColorSchemeFor); found $count",
                count >= 4
            )
        }

        // Runtime WCAG AA contrast verification (>= 4.5:1) across every M3 & E-Ink ColorScheme
        fun Color.toArgbLong(): Long = toArgb().toLong() and 0xFFFFFFFFL
        val allSchemes = buildList {
            add("ObsidianDarkColorScheme" to ObsidianDarkColorScheme)
            add("PaperLightColorScheme" to PaperLightColorScheme)
            add("EInkColorScheme" to EInkColorScheme)
            EInkTone.entries.forEach { tone ->
                add("eInkColorSchemeFor(${tone.name})" to eInkColorSchemeFor(tone))
            }
        }
        allSchemes.forEach { (schemeName, scheme) ->
            val onSurface = scheme.onSurface.toArgbLong()
            val containers = listOf(
                "surfaceContainerLowest" to scheme.surfaceContainerLowest.toArgbLong(),
                "surfaceContainerLow" to scheme.surfaceContainerLow.toArgbLong(),
                "surfaceContainer" to scheme.surfaceContainer.toArgbLong(),
                "surfaceContainerHigh" to scheme.surfaceContainerHigh.toArgbLong(),
                "surfaceContainerHighest" to scheme.surfaceContainerHighest.toArgbLong()
            )
            containers.forEach { (tokenName, bgArgb) ->
                val ratio = EInkPalette.contrastRatio(onSurface, bgArgb)
                assertTrue(
                    "$schemeName onSurface vs $tokenName must meet WCAG AA (>= 4.5:1), was $ratio",
                    ratio >= 4.5
                )
            }
            val errorRatio = EInkPalette.contrastRatio(scheme.onError.toArgbLong(), scheme.error.toArgbLong())
            assertTrue(
                "$schemeName onError vs error must meet WCAG AA (>= 4.5:1), was $errorRatio",
                errorRatio >= 4.5
            )
            val errorContainerRatio = EInkPalette.contrastRatio(
                scheme.onErrorContainer.toArgbLong(),
                scheme.errorContainer.toArgbLong()
            )
            assertTrue(
                "$schemeName onErrorContainer vs errorContainer must meet WCAG AA (>= 4.5:1), was $errorContainerRatio",
                errorContainerRatio >= 4.5
            )
        }

        // 4. All 8 modal dialogs in IdeaNotesScreen.kt routed inside EInkDisplaySurface
        val screenSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        val eInkSurfaceStart = screenSrc.indexOf("EInkDisplaySurface(")
        val scaffoldStart = screenSrc.indexOf("Scaffold(", startIndex = eInkSurfaceStart.coerceAtLeast(0))
        assertTrue("IdeaNotesScreen.kt must wrap content in EInkDisplaySurface", eInkSurfaceStart >= 0)
        assertTrue("IdeaNotesScreen.kt must host Scaffold inside EInkDisplaySurface", scaffoldStart > eInkSurfaceStart)

        val modalRegion = screenSrc.substring(eInkSurfaceStart, scaffoldStart)
        val expectedModals = listOf(
            "AddLinkDialog(",
            "SettingsDialog(",
            "NewFolderDialog(",
            "KnowledgeGraphDialog(",
            "ExtensionsHubDialog(",
            "FlashcardsStudyDialog(",
            "DataviewDashboardDialog(",
            "TemplatePickerDialog("
        )
        expectedModals.forEach { dialogCall ->
            assertTrue(
                "IdeaNotesScreen.kt must route $dialogCall inside EInkDisplaySurface",
                modalRegion.contains(dialogCall)
            )
            val beforeSurface = screenSrc.substring(0, eInkSurfaceStart)
            assertFalse(
                "$dialogCall must NOT be invoked outside/before EInkDisplaySurface",
                beforeSurface.contains(dialogCall)
            )
        }
    }


    // =========================================================================
    // UAT 22: STORY-06 Floating Icon Dock, DropdownMenu Popover, 48dp Touch
    //         Targets, Floating Pill Toast & Dictation Overlay, Tactile Haptics
    // =========================================================================
    @Test
    fun uat22_story06FloatingDockPopover48dpPillsAndHaptics() {
        fun resolveProjectRoot(): File {
            val direct = File("settings.gradle.kts")
            if (direct.exists()) return File(".").canonicalFile
            val parent = File("../settings.gradle.kts")
            if (parent.exists()) return File("..").canonicalFile
            error("Unable to locate project root (settings.gradle.kts) from ${File(".").absolutePath}")
        }

        val rootDir = resolveProjectRoot()

        // 0. Pure-JVM WorkspaceErgonomicsPolicy runtime & source verification
        assertEquals(48, WorkspaceErgonomicsPolicy.MIN_TOUCH_TARGET_DP)
        assertEquals(24, WorkspaceErgonomicsPolicy.FLOATING_DOCK_CORNER_DP)
        assertEquals(999, WorkspaceErgonomicsPolicy.PILL_CORNER_DP)
        assertEquals(2200L, WorkspaceErgonomicsPolicy.TOAST_AUTO_DISMISS_MS)
        assertFalse(WorkspaceErgonomicsPolicy.isAccessibleTouchTarget(40))
        assertTrue(WorkspaceErgonomicsPolicy.isAccessibleTouchTarget(48))
        assertEquals(48, WorkspaceErgonomicsPolicy.coerceTouchTargetDp(32))
        assertEquals(56, WorkspaceErgonomicsPolicy.coerceTouchTargetDp(56))

        val policyFile = File(rootDir, "core/designsystem/src/main/java/com/ideanotes/pro/ui/WorkspaceErgonomicsPolicy.kt")
        assertTrue("WorkspaceErgonomicsPolicy.kt must exist in :core:designsystem", policyFile.exists())

        // 1. Floating icon dock + DropdownMenu color/stroke popover picker + 48dp targets in UnifiedNoteCanvas.kt
        val canvasSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt").readText()
        assertTrue(
            "UnifiedNoteCanvas.kt must import DropdownMenu",
            canvasSrc.contains("import androidx.compose.material3.DropdownMenu")
        )
        assertTrue(
            "UnifiedNoteCanvas.kt must derive 48dp minTouchTarget from WorkspaceErgonomicsPolicy.MIN_TOUCH_TARGET_DP",
            canvasSrc.contains("val minTouchTarget = WorkspaceErgonomicsPolicy.MIN_TOUCH_TARGET_DP.dp")
        )
        assertTrue(
            "UnifiedNoteCanvas.kt floating dock must use WorkspaceErgonomicsPolicy.FLOATING_DOCK_CORNER_DP",
            canvasSrc.contains("RoundedCornerShape(WorkspaceErgonomicsPolicy.FLOATING_DOCK_CORNER_DP.dp)")
        )
        assertTrue(
            "UnifiedNoteCanvas.kt must anchor a DropdownMenu popover for color/stroke picker",
            Regex("""DropdownMenu\(\s*expanded\s*=\s*showMinimalColorStrip,\s*onDismissRequest\s*=\s*\{\s*showMinimalColorStrip\s*=\s*false\s*\}""")
                .containsMatchIn(canvasSrc)
        )
        assertTrue(
            "UnifiedNoteCanvas.kt popover must enforce 48dp minTouchTarget on color dot, swatches, and stroke size buttons",
            Regex("""\.size\(minTouchTarget\)""").findAll(canvasSrc).count() >= 4
        )
        assertTrue(
            "UnifiedNoteCanvas.kt dock chips must enforce 48dp minWidth & minHeight",
            canvasSrc.contains("Modifier.sizeIn(minWidth = minTouchTarget, minHeight = minTouchTarget)")
        )

        // 2. Transient floating pill toast (SnackbarHost custom pill + SnackbarDuration.Short) in IdeaNotesScreen.kt
        val screenSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        assertTrue(
            "IdeaNotesScreen.kt must display transient status toasts with SnackbarDuration.Short",
            screenSrc.contains("snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)")
        )
        assertTrue(
            "IdeaNotesScreen.kt must render custom pill SnackbarHost with imePadding using PILL_CORNER_DP",
            Regex("""SnackbarHost\(\s*hostState\s*=\s*snackbarHostState,[\s\S]{0,80}?\.imePadding\(\)[\s\S]{0,40}?\)\s*\{\s*data\s*->[\s\S]{0,420}?RoundedCornerShape\(WorkspaceErgonomicsPolicy\.PILL_CORNER_DP\.dp\)""")
                .containsMatchIn(screenSrc)
        )

        // 3. Floating dictation pill (AnimatedVisibility overlay, zero layout shift, 48dp Done button) in IdeaNotesScreen.kt
        assertTrue(
            "IdeaNotesScreen.kt must overlay dictation pill via AnimatedVisibility aligned BottomCenter with zero layout shift",
            Regex("""AnimatedVisibility\(\s*visible\s*=\s*isDictating,[\s\S]{0,220}?\.align\(Alignment\.BottomCenter\)[\s\S]{0,260}?RoundedCornerShape\(WorkspaceErgonomicsPolicy\.PILL_CORNER_DP\.dp\)""")
                .containsMatchIn(screenSrc)
        )
        assertTrue(
            "Done must stop dictation with a 48dp minimum touch height and an accessible label",
            Regex("""FilledTonalButton\([\s\S]{0,320}?onStartDictation\(\)[\s\S]{0,180}?\.heightIn\(min\s*=\s*48\.dp\)\.semantics\s*\{\s*contentDescription = "Stop dictation"\s*\}\s*\)\s*\{\s*Text\("Done"\)""")
                .containsMatchIn(screenSrc)
        )

        // 4. LocalHapticFeedback.current tactile haptics wired in both UnifiedNoteCanvas.kt and IdeaNotesScreen.kt
        assertTrue("UnifiedNoteCanvas.kt must read LocalHapticFeedback.current", canvasSrc.contains("val haptic = LocalHapticFeedback.current"))
        assertTrue(
            "UnifiedNoteCanvas.kt must trigger haptic.performHapticFeedback across dock controls",
            Regex("""haptic\.performHapticFeedback\(""").findAll(canvasSrc).count() >= 10
        )
        assertTrue("IdeaNotesScreen.kt must read LocalHapticFeedback.current", screenSrc.contains("val haptic = LocalHapticFeedback.current"))
        assertTrue(
            "IdeaNotesScreen.kt must trigger haptic.performHapticFeedback across top-level controls",
            Regex("""haptic\.performHapticFeedback\(""").findAll(screenSrc).count() >= 5
        )
    }


    // =========================================================================
    // UAT 23: STORY-07 Paper-Aware Table/TextBox/Image Cards, Unified Selection
    //         Chrome & Aspect-Safe Sampled Coil / Two-Pass Crop Pipeline
    // =========================================================================
    @Test
    fun uat23_story07PaperAwareCardsSelectionChromeAndSampledImages() {
        fun resolveProjectRoot(): File {
            val direct = File("settings.gradle.kts")
            if (direct.exists()) return File(".").canonicalFile
            val parent = File("../settings.gradle.kts")
            if (parent.exists()) return File("..").canonicalFile
            error("Unable to locate project root (settings.gradle.kts) from ${File(".").absolutePath}")
        }

        val rootDir = resolveProjectRoot()

        // 0. Pure-JVM runtime verification: ImageTransformHelper sampling & aspect-preserving clamp
        assertEquals(2048, ImageTransformHelper.MAX_DECODE_DIMENSION_PX)
        assertEquals(1, ImageTransformHelper.computeSampleSize(1920, 1080))
        assertEquals(2, ImageTransformHelper.computeSampleSize(4000, 3000))
        assertEquals(4, ImageTransformHelper.computeSampleSize(8000, 6000))
        assertEquals(1, ImageTransformHelper.computeSampleSize(0, -100))

        val (clampedW, clampedH) = ImageTransformHelper.clampSizePreservingAspect(
            widthDp = 600f,
            heightDp = 300f,
            aspectRatio = 2.0f
        )
        assertEquals("Aspect ratio must be preserved", 2.0f, clampedW / clampedH, 0.01f)

        // 1. Two-pass inJustDecodeBounds + inSampleSize crop pipeline in ImageTransformHelper.kt
        val transformSrc = File(rootDir, "feature/canvas-objects/src/main/java/com/ideanotes/pro/media/ImageTransformHelper.kt").readText()
        assertTrue(
            "ImageTransformHelper must define MAX_DECODE_DIMENSION_PX = 2048",
            transformSrc.contains("const val MAX_DECODE_DIMENSION_PX: Int = 2048")
        )
        assertTrue(
            "ImageTransformHelper must perform two-pass inJustDecodeBounds = true decode for both stream and file paths",
            Regex("""inJustDecodeBounds\s*=\s*true""").findAll(transformSrc).count() >= 2
        )
        assertTrue(
            "ImageTransformHelper must apply computed inSampleSize on pass 2 for both stream and file paths",
            Regex("""inSampleSize\s*=\s*sample""").findAll(transformSrc).count() >= 2
        )

        // 2. Unified selection chrome (canvasCardSelectionBorderColor), paper-aware cards & sampled Coil in AttachmentComponents.kt
        val attachmentSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/AttachmentComponents.kt").readText()
        assertTrue(
            "AttachmentComponents must define internal fun canvasCardSelectionBorderColor",
            attachmentSrc.contains("internal fun canvasCardSelectionBorderColor(")
        )
        val selectionBorderUsages = Regex("""canvasCardSelectionBorderColor\(""").findAll(attachmentSrc).count()
        assertTrue(
            "canvasCardSelectionBorderColor must be defined and used across Image, TextBox, and Table cards (found $selectionBorderUsages)",
            selectionBorderUsages >= 4
        )
        assertTrue(
            "DraggableResizableImageCard must accept isDarkPaper",
            Regex("""fun DraggableResizableImageCard\([\s\S]{0,900}?isDarkPaper:\s*Boolean""").containsMatchIn(attachmentSrc)
        )
        assertTrue(
            "DraggableResizableTextBoxCard must accept isDarkPaper",
            Regex("""fun DraggableResizableTextBoxCard\([\s\S]{0,900}?isDarkPaper:\s*Boolean""").containsMatchIn(attachmentSrc)
        )
        assertTrue(
            "DraggableResizableTableCard must accept isDarkPaper",
            Regex("""fun DraggableResizableTableCard\([\s\S]{0,900}?isDarkPaper:\s*Boolean""").containsMatchIn(attachmentSrc)
        )
        assertTrue(
            "AttachmentComponents must build sampled Coil ImageRequest with MAX_DECODE_DIMENSION_PX in card and crop preview",
            Regex("""ImageRequest\.Builder\([\s\S]{0,160}?\.size\(ImageTransformHelper\.MAX_DECODE_DIMENSION_PX\)""")
                .findAll(attachmentSrc)
                .count() >= 2
        )
        assertTrue(
            "AttachmentComponents must use iconographic drag handles in card toolbars",
            attachmentSrc.contains("Icons.Default.DragIndicator")
        )

        // 3. Paper-aware isDarkPaper forwarding from UnifiedNoteCanvas.kt to all 3 card types
        val canvasSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt").readText()
        assertTrue(
            "UnifiedNoteCanvas must pass isDarkPaper to DraggableResizableImageCard",
            Regex("""DraggableResizableImageCard\([\s\S]{0,600}?isDarkPaper\s*=\s*isDarkPaper""").containsMatchIn(canvasSrc)
        )
        assertTrue(
            "UnifiedNoteCanvas must pass isDarkPaper to DraggableResizableTextBoxCard",
            Regex("""DraggableResizableTextBoxCard\([\s\S]{0,600}?isDarkPaper\s*=\s*isDarkPaper""").containsMatchIn(canvasSrc)
        )
        assertTrue(
            "UnifiedNoteCanvas must pass isDarkPaper to DraggableResizableTableCard",
            Regex("""DraggableResizableTableCard\([\s\S]{0,600}?isDarkPaper\s*=\s*isDarkPaper""").containsMatchIn(canvasSrc)
        )
    }


    // =========================================================================
    // UAT 24: STORY-08 Spatial-Accurate PDF Table Export & Anchored Vector Ink,
    //         High-DPI Cancellable PDF Import, Resilient Dictation & Audio State
    // =========================================================================
    @Test
    fun uat24_story08PdfTableExportHighDpiImportResilientDictationAndAudio() {
        fun resolveProjectRoot(): File {
            val direct = File("settings.gradle.kts")
            if (direct.exists()) return File(".").canonicalFile
            val parent = File("../settings.gradle.kts")
            if (parent.exists()) return File("..").canonicalFile
            error("Unable to locate project root (settings.gradle.kts) from ${File(".").absolutePath}")
        }

        val rootDir = resolveProjectRoot()

        // 1. Spatial-accurate PDF export (TABLE via CanvasTableData.decode + header shading + pagination, anchored vector ink via computeInkFitTransform)
        assertEquals(1860, PdfNoteEngine.IMPORT_TARGET_WIDTH_PX)
        assertEquals(4096, PdfNoteEngine.IMPORT_MAX_HEIGHT_PX)

        val (a4W, a4H) = PdfNoteEngine.computeImportBitmapSize(595, 842)
        assertEquals(1860, a4W)
        assertEquals(2632, a4H)
        val (tallW, tallH) = PdfNoteEngine.computeImportBitmapSize(100, 1000)
        assertEquals(1860, tallW)
        assertEquals(4096, tallH)

        val (fitScale, fitOffsetX, fitOffsetY) = PdfNoteEngine.computeInkFitTransform(
            minX = 100f,
            minY = 200f,
            maxX = 500f,
            maxY = 400f,
            targetLeft = 48f,
            targetTop = 100f,
            targetWidth = 400f,
            targetHeight = 400f,
            maxScale = 1.5f
        )
        assertEquals(1.0f, fitScale, 0.001f)
        assertEquals(-52f, fitOffsetX, 0.001f)
        assertEquals(-100f, fitOffsetY, 0.001f)

        val (cappedScale, _, _) = PdfNoteEngine.computeInkFitTransform(
            minX = 0f,
            minY = 0f,
            maxX = 10f,
            maxY = 10f,
            targetLeft = 40f,
            targetTop = 40f,
            targetWidth = 400f,
            targetHeight = 400f,
            maxScale = 1.5f
        )
        assertEquals(1.5f, cappedScale, 0.001f)

        val pdfSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/pdf/PdfNoteEngine.kt").readText()
        assertTrue(
            "PdfNoteEngine must filter AttachmentType.TABLE attachments for PDF export",
            pdfSrc.contains("AttachmentType.TABLE.name")
        )
        assertTrue(
            "PdfNoteEngine must decode table payloads via CanvasTableData.decode(...)",
            pdfSrc.contains("CanvasTableData.decode(tableAttachment.uriOrUrl)")
        )
        assertTrue(
            "PdfNoteEngine must shade table header rows with tableHeaderBgPaint and bold tableHeaderTextPaint",
            pdfSrc.contains("val tableHeaderBgPaint =") &&
                pdfSrc.contains("rowIndex == 0 -> tableHeaderBgPaint") &&
                pdfSrc.contains("val tableHeaderTextPaint =")
        )
        assertTrue(
            "PdfNoteEngine must paginate tables across pages and repeat the header row on new pages",
            Regex("""if \(cursorY \+ rowHeight > CONTENT_BOTTOM_PT[\s\S]{0,120}?canvas = startNewPage\(\)[\s\S]{0,160}?if \(rowIndex > 0\)[\s\S]{0,180}?drawTableRow\([\s\S]{0,120}?rowIndex = 0""")
                .containsMatchIn(pdfSrc)
        )
        assertTrue(
            "PdfNoteEngine must compute anchored vector ink transform via computeInkFitTransform(...)",
            Regex("""val \(scale, offsetX, offsetY\) = computeInkFitTransform\([\s\S]{0,900}?drawStrokesOnCanvas\(canvas, orderedStrokes, scale, offsetX, offsetY\)""")
                .containsMatchIn(pdfSrc)
        )

        // 2. High-DPI cancellable PDF import (IMPORT_TARGET_WIDTH_PX = 1860, computeImportBitmapSize, onProgress, isCancelled + partial-file cleanup)
        assertTrue(
            "PdfNoteEngine must define IMPORT_TARGET_WIDTH_PX = 1860",
            pdfSrc.contains("const val IMPORT_TARGET_WIDTH_PX = 1860")
        )
        assertTrue(
            "PdfNoteEngine.importPdfPagesAsImages must accept onProgress and isCancelled callbacks",
            Regex("""fun importPdfPagesAsImages\([\s\S]{0,260}?onProgress:[\s\S]{0,120}?isCancelled:\s*\(\)\s*->\s*Boolean""")
                .containsMatchIn(pdfSrc)
        )
        assertTrue(
            "PdfNoteEngine.importPdfPagesAsImages must check isCancelled() to throw CancellationException and delete partial savedFiles in catch (t: Throwable)",
            Regex("""if \(isCancelled\(\)[\s\S]{0,120}?throw CancellationException\([\s\S]{0,2200}?catch \(t: Throwable\)[\s\S]{0,120}?savedFiles\.forEach[\s\S]{0,80}?\.delete\(\)[\s\S]{0,60}?throw t""")
                .containsMatchIn(pdfSrc)
        )
        assertTrue(
            "PdfNoteEngine.importPdfPagesAsImages must invoke computeImportBitmapSize and onProgress",
            pdfSrc.contains("computeImportBitmapSize(page.width, page.height)") &&
                pdfSrc.contains("onProgress?.invoke(pageIndex + 1, pagesToRender)")
        )

        // 3. Resilient dictation (Int silence/min-speech extras, bounded exponential backoff)
        assertEquals(5_000, VoiceDictationHelper.COMPLETE_SILENCE_MS)
        assertEquals(3_500, VoiceDictationHelper.POSSIBLY_COMPLETE_SILENCE_MS)
        assertEquals(3_000, VoiceDictationHelper.MINIMUM_SPEECH_MS)
        assertEquals(5, VoiceDictationHelper.MAX_CONSECUTIVE_AUTO_RESTARTS)
        assertEquals(350L, VoiceDictationHelper.BASE_RESTART_DELAY_MS)
        assertEquals(4_000L, VoiceDictationHelper.MAX_RESTART_DELAY_MS)

        assertEquals(0L, VoiceDictationHelper.computeRestartBackoffMs(0))
        assertEquals(350L, VoiceDictationHelper.computeRestartBackoffMs(1))
        assertEquals(700L, VoiceDictationHelper.computeRestartBackoffMs(2))
        assertEquals(1_400L, VoiceDictationHelper.computeRestartBackoffMs(3))
        assertEquals(2_800L, VoiceDictationHelper.computeRestartBackoffMs(4))
        assertEquals(4_000L, VoiceDictationHelper.computeRestartBackoffMs(5))
        assertEquals(4_000L, VoiceDictationHelper.computeRestartBackoffMs(12))

        val voiceSrc = File(rootDir, "feature/canvas-objects/src/main/java/com/ideanotes/pro/voice/VoiceDictationHelper.kt").readText()
        assertTrue(
            "VoiceDictationHelper must declare Int silence/min-speech constants",
            voiceSrc.contains("const val COMPLETE_SILENCE_MS: Int = 5_000") &&
                voiceSrc.contains("const val POSSIBLY_COMPLETE_SILENCE_MS: Int = 3_500") &&
                voiceSrc.contains("const val MINIMUM_SPEECH_MS: Int = 3_000")
        )
        assertTrue(
            "buildDictationIntent must pass Long silence & minimum-speech extras (.toLong())",
            voiceSrc.contains("putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, COMPLETE_SILENCE_MS.toLong())") &&
                voiceSrc.contains("putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, POSSIBLY_COMPLETE_SILENCE_MS.toLong())") &&
                voiceSrc.contains("putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, MINIMUM_SPEECH_MS.toLong())")
        )
        assertTrue(
            "ContinuousDictationController must bound auto-restarts by MAX_CONSECUTIVE_AUTO_RESTARTS and schedule computeRestartBackoffMs",
            Regex("""consecutiveErrorCount < VoiceDictationHelper\.MAX_CONSECUTIVE_AUTO_RESTARTS[\s\S]{0,700}?scheduleRestart\(\s*VoiceDictationHelper\.computeRestartBackoffMs\(consecutiveErrorCount\)""")
                .containsMatchIn(voiceSrc)
        )

        // 4. Stateful audio player (AudioRecorderStatus, AudioPlaybackState, playbackState StateFlow, pause/resume/seek/clamp, audio-focus pause sync)
        assertEquals(
            setOf(
                AudioRecorderStatus.IDLE,
                AudioRecorderStatus.RECORDING,
                AudioRecorderStatus.PLAYING,
                AudioRecorderStatus.PAUSED
            ),
            AudioRecorderStatus.entries.toSet()
        )
        val defaultAudioState = AudioPlaybackState()
        assertEquals(AudioRecorderStatus.IDLE, defaultAudioState.status)
        assertNull(defaultAudioState.activeUri)
        assertFalse(defaultAudioState.isPlaying)
        assertFalse(defaultAudioState.isPaused)
        assertEquals(0, defaultAudioState.positionMs)
        assertEquals(0, defaultAudioState.durationMs)

        assertEquals(0, AudioNoteRecorder.clampSeekPositionMs(-100, 10_000))
        assertEquals(4_500, AudioNoteRecorder.clampSeekPositionMs(4_500, 10_000))
        assertEquals(10_000, AudioNoteRecorder.clampSeekPositionMs(25_000, 10_000))
        assertEquals(0, AudioNoteRecorder.clampSeekPositionMs(500, 0))
        assertEquals(0, AudioNoteRecorder.clampSeekPositionMs(500, -50))

        val audioSrc = File(rootDir, "feature/canvas-objects/src/main/java/com/ideanotes/pro/media/AudioNoteRecorder.kt").readText()
        assertTrue(
            "AudioNoteRecorder must expose playbackState: StateFlow<AudioPlaybackState>",
            audioSrc.contains("val playbackState: StateFlow<AudioPlaybackState> = _playbackState.asStateFlow()")
        )
        assertTrue(
            "AudioNoteRecorder must expose pausePlayback(), resumePlayback(), and seekTo(positionMs: Int)",
            audioSrc.contains("fun pausePlayback(): Boolean") &&
                audioSrc.contains("fun resumePlayback(): Boolean") &&
                audioSrc.contains("fun seekTo(positionMs: Int): Boolean")
        )
        assertTrue(
            "AudioNoteRecorder.seekTo must clamp via clampSeekPositionMs",
            audioSrc.contains("val clamped = clampSeekPositionMs(positionMs, dur)")
        )
        assertTrue(
            "AudioNoteRecorder audio focus loss must pause playback and sync _playbackState to PAUSED",
            Regex("""setOnAudioFocusChangeListener[\s\S]{0,700}?current\.pause\(\)[\s\S]{0,500}?status = AudioRecorderStatus\.PAUSED,[\s\S]{0,260}?isPaused = true""")
                .containsMatchIn(audioSrc)
        )
    }


    // =========================================================================
    // UAT 25: STORY-09 AI Streaming, 1-Tap Cancel, Non-Blocking Local LLM Close,
    //         Structured aiError Banner + Retry/Dismiss, Model Labels & Smart Search
    // =========================================================================
    @Test
    fun uat25_story09AiStreamingCancelRetryNonBlockingCloseAndSmartSearch() = runTest {
        fun resolveProjectRoot(): File {
            val direct = File("settings.gradle.kts")
            if (direct.exists()) return File(".").canonicalFile
            val parent = File("../settings.gradle.kts")
            if (parent.exists()) return File("..").canonicalFile
            error("Unable to locate project root (settings.gradle.kts) from ${File(".").absolutePath}")
        }

        val rootDir = resolveProjectRoot()

        // 1. Runtime verification: Human-readable local model labels (LocalLlmCatalog.formatDisplayLabel)
        assertEquals("Qwen 2.5 0.5B Instruct", LocalLlmCatalog.formatDisplayLabel(LocalLlmCatalog.QWEN25_05B_ID))
        assertEquals("SmolLM 135M Instruct", LocalLlmCatalog.formatDisplayLabel(LocalLlmCatalog.SMOLLM_135M_ID))
        assertEquals("Qwen 2.5 1.5B Instruct", LocalLlmCatalog.formatDisplayLabel(LocalLlmCatalog.QWEN25_15B_ID))
        assertEquals("Custom Imported Model", LocalLlmCatalog.formatDisplayLabel(LocalLlmCatalog.CUSTOM_IMPORTED_ID))
        assertEquals("Custom Imported Model", LocalLlmCatalog.formatDisplayLabel(LocalLlmCatalog.CUSTOM_IMPORTED_FILENAME))
        assertEquals("Gemma 2b It", LocalLlmCatalog.formatDisplayLabel("/models/gemma_2b-it.task"))
        assertEquals("On-Device AI", LocalLlmCatalog.formatDisplayLabel("   "))

        // 2. Runtime verification: Smart web-search gating (WebSearchContextBuilder.shouldSearchWeb)
        assertFalse("Blank prompt should not trigger web search", WebSearchContextBuilder.shouldSearchWeb("   "))
        assertFalse("Greeting should not trigger web search", WebSearchContextBuilder.shouldSearchWeb("Hello!"))
        assertFalse("Note-local summarize should not trigger web search", WebSearchContextBuilder.shouldSearchWeb("Summarize this note"))
        assertFalse("Note-local grammar fix should not trigger web search", WebSearchContextBuilder.shouldSearchWeb("Fix grammar and proofread"))
        assertFalse("Internal quick action should not trigger web search", WebSearchContextBuilder.shouldSearchWeb(AiQuickAction.ACTION_ITEMS.instruction))
        assertTrue("Explicit web signal overrides note-local phrase", WebSearchContextBuilder.shouldSearchWeb("Summarize this note with latest news today"))
        assertTrue("Open factual query should allow web search", WebSearchContextBuilder.shouldSearchWeb("Who won the 2026 Nobel Prize in Physics?"))

        // 3. Runtime verification: AiPanelLayoutPolicy never allows appending error text to note body
        assertFalse(
            "Append button must be hidden when aiError is non-blank",
            AiPanelLayoutPolicy.shouldShowAppendButton(
                response = "Some response",
                isLoading = false,
                isKeyboardVisible = false,
                aiError = "Rate limit exceeded"
            )
        )
        assertTrue(
            "Append button must be shown when response is non-blank and aiError is null",
            AiPanelLayoutPolicy.shouldShowAppendButton(
                response = "Clean AI answer",
                isLoading = false,
                isKeyboardVisible = false,
                aiError = null
            )
        )

        // 4. Runtime verification: NotesCoordinator streams partial chunks and keeps aiError isolated from note body
        val streamedChunks = mutableListOf<String>()
        val streamingRepo = InMemoryNoteRepository()
        val streamingAi = object : AiAssistantService {
            override suspend fun askAboutNote(noteTitle: String, noteBody: String, userPrompt: String): Result<String> =
                Result.success("Unused non-streaming")

            override suspend fun askAboutNoteStreaming(
                noteTitle: String,
                noteBody: String,
                userPrompt: String,
                onPartialResponse: (String) -> Unit
            ): Result<String> {
                if (userPrompt.contains("FAIL_TRIGGER")) {
                    return Result.failure(IllegalStateException("Simulated AI outage"))
                }
                onPartialResponse("Chunk 1")
                streamedChunks += "Chunk 1"
                onPartialResponse("Chunk 1 + Chunk 2")
                streamedChunks += "Chunk 1 + Chunk 2"
                return Result.success("Chunk 1 + Chunk 2")
            }
        }
        val dummyRecognizer = object : HandwritingRecognitionService {
            override val languageTag: String = "en-US"
            override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>): Result<String> = Result.success("")
            override suspend fun recognizeTableCells(table: DetectedTable, strokes: List<InkStroke>): Map<Pair<Int, Int>, String> = emptyMap()
        }
        val coordinator = NotesCoordinator(repository = streamingRepo, recognizer = dummyRecognizer, aiService = streamingAi)
        coordinator.createNewNote()
        coordinator.updateBody("Original note body")
        val okRes = coordinator.askAi("Explain quantum tunneling")
        assertTrue(okRes.isSuccess)
        assertEquals(listOf("Chunk 1", "Chunk 1 + Chunk 2"), streamedChunks)
        assertEquals("Chunk 1 + Chunk 2", coordinator.uiState.value.aiResponse)
        assertNull(coordinator.uiState.value.aiError)

        val failRes = coordinator.askAi("FAIL_TRIGGER")
        assertTrue(failRes.isFailure)
        assertEquals("Simulated AI outage", coordinator.uiState.value.aiError)
        assertEquals("Original note body", coordinator.uiState.value.body)
        assertEquals("", coordinator.uiState.value.aiResponse)
        coordinator.clearAiError()
        assertNull(coordinator.uiState.value.aiError)

        // 5. Static source verification across all 8 STORY-09 files
        val geminiSrc = File(rootDir, "feature/ai/src/main/java/com/ideanotes/pro/ai/GeminiAssistantClient.kt").readText()
        assertTrue("AiAssistantService must declare askAboutNoteStreaming", geminiSrc.contains("suspend fun askAboutNoteStreaming("))
        assertTrue("GeminiAssistantClient must gate search with WebSearchContextBuilder.shouldSearchWeb", geminiSrc.contains("WebSearchContextBuilder.shouldSearchWeb(userPrompt)"))

        val localClientSrc = File(rootDir, "feature/ai/src/main/java/com/ideanotes/pro/ai/LocalLlmAssistantClient.kt").readText()
        assertTrue("LocalLlmAssistantClient must override askAboutNoteStreaming", localClientSrc.contains("override suspend fun askAboutNoteStreaming("))
        assertFalse("LocalLlmAssistantClient must NOT use blocking runBlocking", localClientSrc.contains("runBlocking"))
        assertTrue(
            "LocalLlmAssistantClient.close() must use non-blocking mutex.tryLock() with closeScope.launch fallback",
            Regex("""fun close\(\)[\s\S]{0,220}?mutex\.tryLock\(\)[\s\S]{0,220}?closeScope\.launch""").containsMatchIn(localClientSrc)
        )
        assertTrue("RoutingAiAssistantClient must gate search via WebSearchContextBuilder.shouldSearchWeb", localClientSrc.contains("WebSearchContextBuilder.shouldSearchWeb(userPrompt)"))

        val managerSrc = File(rootDir, "feature/ai/src/main/java/com/ideanotes/pro/ai/LocalLlmManager.kt").readText()
        assertTrue("LocalLlmCatalog must define formatDisplayLabel", managerSrc.contains("fun formatDisplayLabel(modelIdOrFilename: String): String"))

        val webSearchSrc = File(rootDir, "feature/ai/src/main/java/com/ideanotes/pro/ai/WebSearchClient.kt").readText()
        assertTrue("WebSearchContextBuilder must define shouldSearchWeb", webSearchSrc.contains("fun shouldSearchWeb(userPrompt: String): Boolean"))

        val coordinatorSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/NotesCoordinator.kt").readText()
        assertTrue("NotesCoordinator must call aiService.askAboutNoteStreaming", coordinatorSrc.contains("aiService.askAboutNoteStreaming("))
        assertTrue("NotesCoordinator must expose aiError on NotesUiState", coordinatorSrc.contains("val aiError: String? = null"))
        assertTrue("NotesCoordinator must expose clearAiError() and cancelAiState()", coordinatorSrc.contains("fun clearAiError()") && coordinatorSrc.contains("fun cancelAiState()"))

        val vmSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/NotesViewModel.kt").readText()
        assertTrue("NotesViewModel must track activeAiJob", vmSrc.contains("private var activeAiJob: Job? = null"))
        assertTrue(
            "NotesViewModel.cancelAiRequest() must cancel activeAiJob and reset coordinator state",
            Regex("""fun cancelAiRequest\(\)[\s\S]{0,160}?activeAiJob\?\.cancel\(\)[\s\S]{0,120}?coordinator\.cancelAiState\(\)""").containsMatchIn(vmSrc)
        )
        assertTrue("NotesViewModel must expose retryLastAiRequest() and dismissAiError()", vmSrc.contains("fun retryLastAiRequest()") && vmSrc.contains("fun dismissAiError()"))
        assertTrue("NotesViewModel must format local model labels via LocalLlmCatalog.formatDisplayLabel", vmSrc.contains("LocalLlmCatalog.formatDisplayLabel("))

        val panelSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/AiAssistantPanel.kt").readText()
        assertTrue(
            "AiAssistantPanel must render errorContainer banner with Retry and Dismiss actions",
            Regex("""if \(!aiError\.isNullOrBlank\(\)\)[\s\S]{0,360}?color = MaterialTheme\.colorScheme\.errorContainer[\s\S]{0,1800}?onClick = onDismissError[\s\S]{0,1000}?onClick = onRetryRequest[\s\S]{0,800}?text = "Retry"""")
                .containsMatchIn(panelSrc)
        )
        assertTrue(
            "AiAssistantPanel must render 1-tap Cancel button while loading",
            Regex("""onClick = onCancelRequest[\s\S]{0,800}?text = "Cancel"""").containsMatchIn(panelSrc)
        )

        val screenSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        assertTrue("IdeaNotesScreen must pass aiError = state.aiError to AiAssistantPanel", screenSrc.contains("aiError = state.aiError"))
        assertTrue("IdeaNotesScreen must wire onCancelRequest = { viewModel.cancelAiRequest() }", screenSrc.contains("onCancelRequest = { viewModel.cancelAiRequest() }"))
        assertTrue("IdeaNotesScreen must wire onRetryRequest = { viewModel.retryLastAiRequest() }", screenSrc.contains("onRetryRequest = { viewModel.retryLastAiRequest() }"))
        assertTrue("IdeaNotesScreen must wire onDismissError = { viewModel.dismissAiError() }", screenSrc.contains("onDismissError = { viewModel.dismissAiError() }"))
        assertTrue("IdeaNotesScreen must format active local model label via LocalLlmCatalog.formatDisplayLabel", screenSrc.contains("LocalLlmCatalog.formatDisplayLabel(it)"))
    }


    // =========================================================================
    // UAT 26: STORY-10 Persistent SM-2 Flashcards, ViewModel-Scoped Pomodoro,
    //         Cursor-Aware /slash Templates & Off-Main Force-Directed Graph
    // =========================================================================
    @Test
    fun uat26_story10PersistentSm2HoistedPomodoroCursorSlashAndForceGraph() {
        fun resolveProjectRoot(): File {
            val direct = File("settings.gradle.kts")
            if (direct.exists()) return File(".").canonicalFile
            val parent = File("../settings.gradle.kts")
            if (parent.exists()) return File("..").canonicalFile
            error("Unable to locate project root (settings.gradle.kts) from ${File(".").absolutePath}")
        }

        val rootDir = resolveProjectRoot()

        // 1. Runtime & static verification: Persistent SM-2 flashcard state + Room DB version = 4
        val nowMs = 1_700_000_000_000L
        val reviewed = FlashcardEngine.review(Sm2State(), RecallRating.GOOD, nowMillis = nowMs)
        assertEquals(1, reviewed.repetitions)
        assertEquals(1, reviewed.intervalDays)
        assertEquals(nowMs + 86_400_000L, reviewed.nextReviewAtMillis)

        val encodedSm2 = Sm2ProgressCodec.encode(mapOf("note1_0" to reviewed))
        val decodedSm2 = Sm2ProgressCodec.decode(encodedSm2)
        assertEquals(1, decodedSm2.size)
        assertEquals(reviewed.repetitions, decodedSm2["note1_0"]?.repetitions)
        assertEquals(reviewed.intervalDays, decodedSm2["note1_0"]?.intervalDays)
        assertEquals(reviewed.nextReviewAtMillis, decodedSm2["note1_0"]?.nextReviewAtMillis)
        assertTrue("Malformed SM-2 JSON must decode safely to emptyMap", Sm2ProgressCodec.decode("{not-json").isEmpty())

        val dbSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/data/AppDatabase.kt").readText()
        assertTrue("AppDatabase must remain at version = 4", Regex("""@Database\([\s\S]{0,120}?version\s*=\s*4\b""").containsMatchIn(dbSrc))

        val extStoreSrc = File(rootDir, "feature/extensions/src/main/java/com/ideanotes/pro/extensions/ExtensionPreferencesStore.kt").readText()
        assertTrue(
            "ExtensionPreferencesStore must expose loadFlashcardProgressJson and saveFlashcardProgressJson",
            extStoreSrc.contains("fun loadFlashcardProgressJson(): String") &&
                extStoreSrc.contains("fun saveFlashcardProgressJson(json: String)")
        )

        val vmSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/NotesViewModel.kt").readText()
        assertTrue("NotesViewModel must expose flashcardProgress StateFlow", vmSrc.contains("val flashcardProgress: StateFlow<Map<String, Sm2State>>"))
        assertTrue(
            "NotesViewModel.recordFlashcardReview must persist via Sm2ProgressCodec.encode",
            Regex("""fun recordFlashcardReview\([\s\S]{0,420}?extensionStore\.saveFlashcardProgressJson\(Sm2ProgressCodec\.encode\(updated\)\)""").containsMatchIn(vmSrc)
        )

        val dialogsSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/ExtensionsHubDialogs.kt").readText()
        assertTrue(
            "FlashcardsStudyDialog must accept sm2States and onReviewCard and display mastery reps/interval",
            Regex("""fun FlashcardsStudyDialog\([\s\S]{0,360}?sm2States:\s*Map<String,\s*Sm2State>[\s\S]{0,160}?onReviewCard:""").containsMatchIn(dialogsSrc) &&
                dialogsSrc.contains("Reps: ${'$'}{currentSm2.repetitions} · Interval: ${'$'}{currentSm2.intervalDays}d")
        )

        val screenSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        assertTrue(
            "IdeaNotesScreen must wire FlashcardsStudyDialog to flashcardProgress and recordFlashcardReview",
            screenSrc.contains("sm2States = flashcardProgress") &&
                screenSrc.contains("viewModel.recordFlashcardReview(cardId, rating)")
        )

        // 2. Runtime & static verification: ViewModel-scoped Pomodoro
        val initialPomo = PomodoroUiState()
        assertEquals(PomodoroMode.CLASSIC, initialPomo.mode)
        assertFalse(initialPomo.isRunning)
        val deepPomo = PomodoroStateMachine.toggleMode(initialPomo)
        assertEquals(PomodoroMode.DEEP, deepPomo.mode)
        assertEquals(50 * 60, deepPomo.remainingSeconds)
        val runningPomo = PomodoroStateMachine.toggleRunning(deepPomo)
        assertTrue(runningPomo.isRunning)
        assertEquals("toggleMode must be ignored while running", PomodoroMode.DEEP, PomodoroStateMachine.toggleMode(runningPomo).mode)
        val (afterTick, msg) = PomodoroStateMachine.tickOneSecond(runningPomo.copy(remainingSeconds = 1))
        assertTrue(afterTick.isBreakPhase)
        assertEquals(1, afterTick.completedSessions)
        assertNotNull(msg)
        val resetPomo = PomodoroStateMachine.reset(afterTick)
        assertFalse(resetPomo.isRunning)
        assertFalse(resetPomo.isBreakPhase)
        assertEquals(50 * 60, resetPomo.remainingSeconds)

        assertTrue("NotesViewModel must expose pomodoroState StateFlow", vmSrc.contains("val pomodoroState: StateFlow<PomodoroUiState>"))
        assertTrue(
            "NotesViewModel must expose togglePomodoroRunning, togglePomodoroMode, resetPomodoro, and cancel pomodoroJob in onCleared",
            vmSrc.contains("fun togglePomodoroRunning()") &&
                vmSrc.contains("fun togglePomodoroMode()") &&
                vmSrc.contains("fun resetPomodoro()") &&
                Regex("""override fun onCleared\(\)[\s\S]{0,600}?pomodoroJob\?\.cancel\(\)""").containsMatchIn(vmSrc)
        )

        val pomoSrc = File(rootDir, "feature/extensions/src/main/java/com/ideanotes/pro/ui/PomodoroTimerPill.kt").readText()
        assertTrue(
            "PomodoroTimerPill must accept hoisted state and callbacks",
            Regex("""fun PomodoroTimerPill\([\s\S]{0,260}?state:\s*PomodoroUiState\?[\s\S]{0,220}?onToggleRunning:[\s\S]{0,120}?onToggleMode:[\s\S]{0,120}?onReset:""").containsMatchIn(pomoSrc)
        )
        assertTrue(
            "IdeaNotesScreen must wire PomodoroTimerPill to hoisted pomodoroState and ViewModel actions",
            screenSrc.contains("state = pomodoroState") &&
                screenSrc.contains("onToggleRunning = { viewModel.togglePomodoroRunning() }") &&
                screenSrc.contains("onToggleMode = { viewModel.togglePomodoroMode() }") &&
                screenSrc.contains("onReset = { viewModel.resetPomodoro() }")
        )

        // 3. Runtime & static verification: Cursor-aware /slash templates
        val sampleTemplates = listOf(
            CustomTemplateExtension(
                id = "t_meet",
                name = "Meeting",
                slashCommand = "/meet",
                body = "### {{title}} ({{date}})"
            )
        )
        val midDoc = "Intro /meet\nClosing lines"
        val midCursor = "Intro /meet".length
        val expandedPair = TemplateEngine.expandSlashCommandAtCursor(
            body = midDoc,
            cursorIndex = midCursor,
            templates = sampleTemplates,
            noteTitle = "Sync",
            folder = "Work",
            dateStr = "2026-12-13",
            timeStr = "10:00"
        )
        assertNotNull("Mid-document /meet at cursor must expand", expandedPair)
        assertEquals("Intro ### Sync (2026-12-13)\nClosing lines", expandedPair!!.first)
        assertEquals("Intro ### Sync (2026-12-13)".length, expandedPair.second)

        val trailingExpanded = TemplateEngine.expandTrailingSlashCommand(
            body = "Header /meet",
            templates = sampleTemplates,
            noteTitle = "Sync",
            folder = "Work",
            dateStr = "2026-12-13",
            timeStr = "10:00"
        )
        assertEquals("Header ### Sync (2026-12-13)", trailingExpanded)
        assertTrue(
            "NotesViewModel must expose onBodyChangedAtCursor delegating to TemplateEngine.expandSlashCommandAtCursor",
            Regex("""fun onBodyChangedAtCursor\([\s\S]{0,900}?TemplateEngine\.expandSlashCommandAtCursor\(""").containsMatchIn(vmSrc)
        )

        // 4. Runtime & static verification: Off-main-thread force-directed pan/zoom/search Knowledge Graph
        val graphNotes = listOf(
            NoteEntity(id = 1L, title = "Alpha Hub", body = "Links to [[Beta Node]] and [[Gamma Leaf]]"),
            NoteEntity(id = 2L, title = "Beta Node", body = "Links to [[Gamma Leaf]]"),
            NoteEntity(id = 3L, title = "Gamma Leaf", body = "Standalone details")
        )
        val fullGraph = KnowledgeGraphEngine.buildGraph(graphNotes)
        assertEquals(3, fullGraph.nodes.size)
        assertEquals(3, fullGraph.edges.size)

        val filteredGraph = KnowledgeGraphEngine.filterGraph(fullGraph, "beta")
        assertEquals(1, filteredGraph.nodes.size)
        assertEquals(2L, filteredGraph.nodes.first().noteId)
        assertTrue("Filtered single-node graph must drop unmatched edges", filteredGraph.edges.isEmpty())

        val layout: Map<Long, GraphNodePosition> = ForceGraphLayoutEngine.computeLayout(
            graph = fullGraph,
            width = 800f,
            height = 600f,
            iterations = 40,
            padding = 48f
        )
        assertEquals(3, layout.size)
        layout.values.forEach { pos ->
            assertTrue("x must be finite and within padded bounds", pos.x.isFinite() && pos.x in 48f..752f)
            assertTrue("y must be finite and within padded bounds", pos.y.isFinite() && pos.y in 48f..552f)
        }

        val graphDialogSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/markdown/MarkdownPreviewView.kt").readText()
        assertTrue(
            "KnowledgeGraphDialog must compute ForceGraphLayoutEngine.computeLayout on Dispatchers.Default",
            Regex("""withContext\(Dispatchers\.Default\)\s*\{\s*ForceGraphLayoutEngine\.computeLayout\(""").containsMatchIn(graphDialogSrc)
        )
        assertTrue("KnowledgeGraphDialog must filter graph via KnowledgeGraphEngine.filterGraph", graphDialogSrc.contains("KnowledgeGraphEngine.filterGraph(graph, searchQuery)"))
        assertTrue("KnowledgeGraphDialog must support pan/zoom via detectTransformGestures", graphDialogSrc.contains("detectTransformGestures"))
        assertTrue(
            "KnowledgeGraphDialog must transform node positions by zoom + panOffset during tap hit-testing",
            Regex("""detectTapGestures[\s\S]{0,800}?pos\.x \* zoom \+ panOffset\.x[\s\S]{0,200}?pos\.y \* zoom \+ panOffset\.y""").containsMatchIn(graphDialogSrc)
        )

        // 5. Release packaging metadata in app/build.gradle.kts (versionCode >= 41, v3.0.1 hotfix)
        val appBuildGradle = File(rootDir, "app/build.gradle.kts").readText()
        assertTrue("app/build.gradle.kts must set applicationId = \"com.ideanotes.pro\"", appBuildGradle.contains("applicationId = \"com.ideanotes.pro\""))
        val vc26Match = Regex("""versionCode\s*=\s*(\d+)""").find(appBuildGradle)
        assertNotNull("versionCode must be declared in app/build.gradle.kts", vc26Match)
        val vc26Val = vc26Match!!.groupValues[1].toInt()
        assertTrue("app/build.gradle.kts versionCode must be >= 41 (42 for v3.0.1), was $vc26Val", vc26Val >= 41)
        assertTrue("app/build.gradle.kts must set versionName = 3.x.x (e.g. 3.1.0)", Regex("""versionName\s*=\s*"3\.\d+\.\d+"""").containsMatchIn(appBuildGradle))
    }


    // =========================================================================
    // UAT 27: Hotfix v3.0.1 Unobstructed Bottom-Right Table Cell, Exterior
    //         Resize Handle, fillMaxSize() Cell Editing & Stylus/Finger Routing
    // =========================================================================
    @Test
    fun uat27_v301HotfixUnobstructedTableLastCellAndExteriorResizeHandle() {
        fun resolveProjectRoot(): File {
            val direct = File("settings.gradle.kts")
            if (direct.exists()) return File(".").canonicalFile
            val parent = File("../settings.gradle.kts")
            if (parent.exists()) return File("..").canonicalFile
            error("Unable to locate project root (settings.gradle.kts) from ${File(".").absolutePath}")
        }

        val rootDir = resolveProjectRoot()

        // 1. Release packaging check for v3.0.1 hotfix (versionCode = 42, versionName = "3.0.1")
        val appBuildGradle = File(rootDir, "app/build.gradle.kts").readText()
        assertTrue("app/build.gradle.kts must set applicationId = \"com.ideanotes.pro\"", appBuildGradle.contains("applicationId = \"com.ideanotes.pro\""))
        val vc27Match = Regex("""versionCode\s*=\s*(\d+)""").find(appBuildGradle)
        assertNotNull("versionCode must be declared in app/build.gradle.kts", vc27Match)
        val vc27Val = vc27Match!!.groupValues[1].toInt()
        assertTrue("app/build.gradle.kts versionCode must be >= 41 (43 for v3.1.0), was $vc27Val", vc27Val >= 41)
        assertTrue("app/build.gradle.kts must set versionName = 3.x.x (e.g. 3.1.0)", Regex("""versionName\s*=\s*"3\.\d+\.\d+"""").containsMatchIn(appBuildGradle))

        // 2. Pure-JVM runtime verification: exterior table resize handle has 0px overlap on last cell
        val tableRight = 700f
        val tableBottom = 500f
        val handleSize = 64f
        assertFalse(
            "Point inside bottom-right cell must NOT hit exterior resize handle",
            isPointInTableExteriorResizeHandle(tableRight - 1f, tableBottom - 1f, tableRight, tableBottom, handleSize)
        )
        assertFalse(
            "Center of bottom-right cell must NOT hit exterior resize handle",
            isPointInTableExteriorResizeHandle(tableRight - 40f, tableBottom - 30f, tableRight, tableBottom, handleSize)
        )
        assertTrue(
            "Point inside exterior bottom-right handle zone must hit resize handle",
            isPointInTableExteriorResizeHandle(tableRight + 16f, tableBottom + 16f, tableRight, tableBottom, handleSize)
        )
        assertFalse(
            "Point beyond exterior handle size must NOT hit resize handle",
            isPointInTableExteriorResizeHandle(tableRight + handleSize + 1f, tableBottom + 10f, tableRight, tableBottom, handleSize)
        )
        assertFalse(
            "Non-finite or non-positive handleSizePx must safely return false",
            isPointInTableExteriorResizeHandle(Float.NaN, tableBottom + 5f, tableRight, tableBottom, handleSize) ||
                isPointInTableExteriorResizeHandle(tableRight + 5f, tableBottom + 5f, tableRight, tableBottom, 0f)
        )

        // 3. AttachmentComponents.kt: full-cell BasicTextField + exterior resize handle offset outside table bounds
        val attachmentSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/AttachmentComponents.kt").readText()
        val tableCardIdx = attachmentSrc.indexOf("fun DraggableResizableTableCard(")
        assertTrue("DraggableResizableTableCard must exist", tableCardIdx >= 0)
        val tableCardSrc = attachmentSrc.substring(tableCardIdx)
        assertTrue(
            "Table cell BasicTextField must use Modifier.fillMaxSize() for unobstructed finger typing",
            Regex("""BasicTextField\([\s\S]{0,1200}?modifier = Modifier\.fillMaxSize\(\)""").containsMatchIn(tableCardSrc)
        )
        assertTrue(
            "Table resize handle must be offset strictly outside table body at (currentWidthDp.dp, currentHeightDp.dp)",
            Regex("""\.offset\(x = currentWidthDp\.dp, y = currentHeightDp\.dp\)[\s\S]{0,3600}?contentDescription = "Resize table"""")
                .containsMatchIn(tableCardSrc)
        )

        // 4. UnifiedNoteCanvas.kt: exterior isOverTableControlHandle & unobstructed last-cell shouldInterceptMotion
        val canvasSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt").readText()
        assertTrue(
            "isOverTableControlHandle must delegate resize hit-testing to isPointInTableExteriorResizeHandle and keep toolbar outside table bounds",
            Regex("""fun isOverTableControlHandle\(docX: Float, docY: Float\): Boolean[\s\S]{0,700}?val toolbarTop = if \(showToolbarAbove\) bounds\.top - toolbarHeightPx else bounds\.bottom \+ 1f[\s\S]{0,400}?isPointInTableExteriorResizeHandle\(""")
                .containsMatchIn(canvasSrc)
        )
        assertTrue(
            "shouldInterceptMotion must pass through table control handles, capture stylus/eraser over table cells, and pass finger taps through to BasicTextField",
            Regex("""if \(isOverTableControlHandle\(docX, docY\)\) return false[\s\S]{0,2400}?if \(isOverTableCard\(docX, docY\)\)[\s\S]{0,300}?TOOL_TYPE_STYLUS \|\| toolType == MotionEvent\.TOOL_TYPE_ERASER[\s\S]{0,200}?TOOL_TYPE_FINGER[\s\S]{0,120}?latestToolMode == InkToolMode\.LASSO""")
                .containsMatchIn(canvasSrc)
        )
    }


    // =========================================================================
    // UAT 28: v3.1.0 Native Android 16 Tablet OS Integration (ROLE_NOTES,
    //         Lock-Screen Privacy, Screenshot-to-Note, Material You Dynamic
    //         Color, Predictive Back, Multi-Window, Drag-and-Drop, Tile/Widget)
    // =========================================================================
    @Test
    fun uat28_v310NativeAndroid16TabletOsIntegration() {
        fun resolveProjectRoot(): File {
            val direct = File("settings.gradle.kts")
            if (direct.exists()) return File(".").canonicalFile
            val parent = File("../settings.gradle.kts")
            if (parent.exists()) return File("..").canonicalFile
            error("Unable to locate project root (settings.gradle.kts) from ${File(".").absolutePath}")
        }

        val rootDir = resolveProjectRoot()

        // 1. Pure-JVM runtime verification of v3.1.0 Native Tablet OS Policies
        val lockedDecision = LockScreenPrivacyPolicy.evaluate(
            action = "android.intent.action.CREATE_NOTE",
            isDeviceLocked = true,
            useStylusExtra = false
        )
        assertTrue(lockedDecision.isLockedLaunch)
        assertTrue(lockedDecision.isolateFromVault)
        assertTrue(lockedDecision.showUnlockForLibraryChip)
        assertTrue(lockedDecision.preferredStylusMode)

        val unlockedDecision = LockScreenPrivacyPolicy.evaluate(
            action = "android.intent.action.MAIN",
            isDeviceLocked = false,
            useStylusExtra = false
        )
        assertFalse(unlockedDecision.isLockedLaunch)
        assertFalse(unlockedDecision.isolateFromVault)

        assertEquals(
            NativeThemeMode.E_INK,
            NativeThemePolicy.resolveThemeMode(eInkMode = true, dynamicColorEnabled = true, darkMode = true, sdkInt = 35)
        )
        assertEquals(
            NativeThemeMode.DYNAMIC_DARK,
            NativeThemePolicy.resolveThemeMode(eInkMode = false, dynamicColorEnabled = true, darkMode = true, sdkInt = 35)
        )
        assertEquals(
            NativeThemeMode.DYNAMIC_LIGHT,
            NativeThemePolicy.resolveThemeMode(eInkMode = false, dynamicColorEnabled = true, darkMode = false, sdkInt = 35)
        )
        assertEquals(
            NativeThemeMode.OBSIDIAN_DARK,
            NativeThemePolicy.resolveThemeMode(eInkMode = false, dynamicColorEnabled = false, darkMode = true, sdkInt = 35)
        )
        assertEquals(
            NativeThemeMode.PAPER_LIGHT,
            NativeThemePolicy.resolveThemeMode(eInkMode = false, dynamicColorEnabled = true, darkMode = false, sdkInt = 30)
        )

        val expectedAdjFlags = MultiWindowLaunchPolicy.FLAG_NEW_TASK or
            MultiWindowLaunchPolicy.FLAG_MULTIPLE_TASK or
            MultiWindowLaunchPolicy.FLAG_LAUNCH_ADJACENT
        assertEquals(expectedAdjFlags, MultiWindowLaunchPolicy.buildAdjacentWindowFlags())

        assertEquals(DropAction.IMPORT_PDF, DragAndDropPayloadPolicy.classifyDrop(listOf("application/pdf"), hasText = false, hasUri = true))
        assertEquals(DropAction.INSERT_IMAGE, DragAndDropPayloadPolicy.classifyDrop(listOf("image/png"), hasText = false, hasUri = true))
        assertEquals(DropAction.INSERT_TEXT, DragAndDropPayloadPolicy.classifyDrop(listOf("text/plain"), hasText = true, hasUri = false))
        assertEquals(DropAction.IGNORE, DragAndDropPayloadPolicy.classifyDrop(emptyList(), hasText = false, hasUri = false))

        assertEquals(
            IncomingPayloadKind.LOCK_SCREEN_QUICK_NOTE,
            IncomingOsPayloadPolicy.resolveRoute("android.intent.action.CREATE_NOTE", null, false, false, false, null, isDeviceLocked = true).kind
        )
        assertEquals(
            IncomingPayloadKind.SHARE_MULTIPLE_IMAGES,
            IncomingOsPayloadPolicy.resolveRoute("android.intent.action.SEND_MULTIPLE", "image/*", false, true, false, null, isDeviceLocked = false).kind
        )
        assertEquals(
            IncomingPayloadKind.OPEN_PDF,
            IncomingOsPayloadPolicy.resolveRoute("android.intent.action.VIEW", "application/pdf", true, false, false, null, isDeviceLocked = false).kind
        )
        assertEquals(
            IncomingPayloadKind.OPEN_MARKDOWN,
            IncomingOsPayloadPolicy.resolveRoute("android.intent.action.VIEW", "text/markdown", true, false, false, null, isDeviceLocked = false).kind
        )

        // 2. Story 1: ROLE_NOTES, Lock-Screen Privacy & Screenshot-to-Note
        val mainActivitySrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/MainActivity.kt").readText()
        assertTrue("MainActivity must check/request RoleManager.ROLE_NOTES", mainActivitySrc.contains("RoleManager.ROLE_NOTES"))
        assertTrue("MainActivity must evaluate LockScreenPrivacyPolicy", mainActivitySrc.contains("LockScreenPrivacyPolicy.evaluate("))
        assertTrue(
            "MainActivity must support LAUNCH_CAPTURE_CONTENT_ACTIVITY_FOR_NOTE",
            mainActivitySrc.contains("android.intent.action.LAUNCH_CAPTURE_CONTENT_ACTIVITY_FOR_NOTE")
        )

        val manifestSrc = File(rootDir, "app/src/main/AndroidManifest.xml").readText()
        assertTrue(
            "AndroidManifest must declare LAUNCH_CAPTURE_CONTENT_ACTIVITY_FOR_NOTE permission",
            manifestSrc.contains("android.permission.LAUNCH_CAPTURE_CONTENT_ACTIVITY_FOR_NOTE")
        )

        // 3. Story 2: Material You Dynamic Color, Edge-to-Edge & Predictive Back
        val themeSrc = File(rootDir, "core/designsystem/src/main/java/com/ideanotes/pro/ui/EInkTheme.kt").readText()
        assertTrue("EInkTheme must resolve NativeThemePolicy.resolveThemeMode", themeSrc.contains("NativeThemePolicy.resolveThemeMode("))
        assertTrue(
            "EInkTheme must wire dynamicDarkColorScheme and dynamicLightColorScheme",
            themeSrc.contains("dynamicDarkColorScheme(context)") && themeSrc.contains("dynamicLightColorScheme(context)")
        )
        val displayPrefsSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/DisplayPreferencesStore.kt").readText()
        assertTrue(
            "DisplayPreferencesStore must persist dynamicColorEnabled",
            displayPrefsSrc.contains("fun isDynamicColorEnabled()") && displayPrefsSrc.contains("fun setDynamicColorEnabled(")
        )
        assertTrue(
            "AndroidManifest must enable predictive back via enableOnBackInvokedCallback",
            manifestSrc.contains("android:enableOnBackInvokedCallback=\"true\"")
        )
        assertTrue("MainActivity must call enableEdgeToEdge", mainActivitySrc.contains("enableEdgeToEdge("))

        // 4. Story 3: Multi-Window Side-by-Side & Cross-App OS Drag-and-Drop
        assertTrue(
            "MainActivity must build adjacent multi-window flags via MultiWindowLaunchPolicy",
            mainActivitySrc.contains("MultiWindowLaunchPolicy.buildAdjacentWindowFlags()")
        )
        assertTrue("AndroidManifest must set resizeableActivity=true", manifestSrc.contains("android:resizeableActivity=\"true\""))
        val screenSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        assertTrue("IdeaNotesScreen must expose Open in New Window action", screenSrc.contains("Open in New Window"))
        val canvasSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt").readText()
        assertTrue(
            "UnifiedNoteCanvas must wire Modifier.dragAndDropTarget with DragAndDropPayloadPolicy",
            canvasSrc.contains(".dragAndDropTarget(") && canvasSrc.contains("DragAndDropPayloadPolicy.classifyDrop(")
        )

        // 5. Story 4: Quick Settings Tile, Home-Screen Widget, Static Shortcuts & Full Intent Filters
        val tileSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/os/QuickNoteTileService.kt").readText()
        assertTrue("QuickNoteTileService must extend TileService and launch CREATE_NOTE", tileSrc.contains("class QuickNoteTileService : TileService()") && tileSrc.contains("Intent.ACTION_CREATE_NOTE"))
        val widgetSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/os/IdeaNotesWidgetProvider.kt").readText()
        assertTrue(
            "IdeaNotesWidgetProvider must define WidgetNoteSnapshotStore and AppWidgetProvider",
            widgetSrc.contains("object WidgetNoteSnapshotStore") && widgetSrc.contains("class IdeaNotesWidgetProvider : AppWidgetProvider()")
        )
        assertTrue("MainActivity must sync latest note to WidgetNoteSnapshotStore", mainActivitySrc.contains("WidgetNoteSnapshotStore.saveLatestNote("))
        val shortcutsFile = File(rootDir, "app/src/main/res/xml/shortcuts.xml")
        assertTrue("res/xml/shortcuts.xml must exist", shortcutsFile.exists())
        assertTrue("AndroidManifest must register QuickNoteTileService", manifestSrc.contains("android:name=\".os.QuickNoteTileService\""))
        assertTrue("AndroidManifest must register IdeaNotesWidgetProvider", manifestSrc.contains("android:name=\".os.IdeaNotesWidgetProvider\""))
        assertTrue("AndroidManifest must reference @xml/shortcuts", manifestSrc.contains("android:resource=\"@xml/shortcuts\""))
        assertTrue(
            "AndroidManifest must declare SEND, SEND_MULTIPLE, and VIEW intent filters",
            manifestSrc.contains("android.intent.action.SEND") &&
                manifestSrc.contains("android.intent.action.SEND_MULTIPLE") &&
                manifestSrc.contains("android.intent.action.VIEW") &&
                manifestSrc.contains("android:mimeType=\"application/pdf\"") &&
                manifestSrc.contains("android:mimeType=\"text/markdown\"")
        )

        // 6. Story 5: Release Packaging (v3.1.0 / versionCode = 43) & Room DB version = 4 unchanged
        val appBuildGradle = File(rootDir, "app/build.gradle.kts").readText()
        assertTrue("app/build.gradle.kts must set applicationId = \"com.ideanotes.pro\"", appBuildGradle.contains("applicationId = \"com.ideanotes.pro\""))
        val vc28Match = Regex("""versionCode\s*=\s*(\d+)""").find(appBuildGradle)
        assertNotNull("versionCode must be declared in app/build.gradle.kts", vc28Match)
        val vc28Val = vc28Match!!.groupValues[1].toInt()
        assertTrue("app/build.gradle.kts versionCode must be >= 41 (44 for v3.1.1), was $vc28Val", vc28Val >= 41)
        assertTrue("app/build.gradle.kts must set versionName = 3.x.x (e.g. 3.1.1)", Regex("""versionName\s*=\s*"3\.\d+\.\d+"""").containsMatchIn(appBuildGradle))

        val dbSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/data/AppDatabase.kt").readText()
        assertTrue("AppDatabase must remain at version = 4", Regex("""@Database\([\s\S]{0,120}?version\s*=\s*4\b""").containsMatchIn(dbSrc))
    }


    // =========================================================================
    // UAT 29: v3.1.1 OS-Native Handwriting-to-Text Everywhere (Routing Policy,
    //         Default-On Pref, Dynamic isAutoHandwritingEnabled, Dock Chip & v3.1.1)
    // =========================================================================
    @Test
    fun uat29_v311OsNativeHandwritingEverywhere() {
        fun resolveProjectRoot(): File {
            val direct = File("settings.gradle.kts")
            if (direct.exists()) return File(".").canonicalFile
            val parent = File("../settings.gradle.kts")
            if (parent.exists()) return File("..").canonicalFile
            error("Unable to locate project root (settings.gradle.kts) from ${File(".").absolutePath}")
        }

        val rootDir = resolveProjectRoot()

        // 1. Pure-JVM runtime verification: StylusHandwritingRoutingPolicy (updated for v3.1.6 always-capture auto-convert Write-to-Text)
        assertFalse(
            "v3.1.6 always captures pen strokes in-app (never delegates to OS handwriting)",
            StylusHandwritingRoutingPolicy.shouldDelegateToOsHandwriting(
                osHandwritingMode = true,
                isPenTool = true,
                isMoveMode = false,
                isLassoMode = false,
                isEraserPointer = false
            )
        )
        assertFalse(
            "Draw Ink mode (osHandwritingMode=false) must NOT delegate to OS handwriting",
            StylusHandwritingRoutingPolicy.shouldDelegateToOsHandwriting(
                osHandwritingMode = false,
                isPenTool = true,
                isMoveMode = false,
                isLassoMode = false,
                isEraserPointer = false
            )
        )
        assertFalse(
            "Non-pen tool must NOT delegate to OS handwriting",
            StylusHandwritingRoutingPolicy.shouldDelegateToOsHandwriting(
                osHandwritingMode = true,
                isPenTool = false,
                isMoveMode = false,
                isLassoMode = false,
                isEraserPointer = false
            )
        )
        assertFalse(
            "Move, Lasso, or Eraser pointer must NOT delegate to OS handwriting",
            StylusHandwritingRoutingPolicy.shouldDelegateToOsHandwriting(true, true, true, false, false) ||
                StylusHandwritingRoutingPolicy.shouldDelegateToOsHandwriting(true, true, false, true, false) ||
                StylusHandwritingRoutingPolicy.shouldDelegateToOsHandwriting(true, true, false, false, true)
        )
        assertTrue(
            "Write-to-Text mode + Pen tool (not move/lasso/eraser) must auto-convert strokes to text",
            StylusHandwritingRoutingPolicy.shouldAutoConvertStrokesToText(
                osHandwritingMode = true,
                isPenTool = true,
                isMoveMode = false,
                isLassoMode = false,
                isEraserPointer = false
            )
        )
        assertFalse(
            "Draw Ink mode must NOT auto-convert strokes to text",
            StylusHandwritingRoutingPolicy.shouldAutoConvertStrokesToText(osHandwritingMode = false, isPenTool = true)
        )
        assertFalse(
            "Non-pen tool must NOT auto-convert strokes to text",
            StylusHandwritingRoutingPolicy.shouldAutoConvertStrokesToText(osHandwritingMode = true, isPenTool = false)
        )
        assertFalse(StylusHandwritingRoutingPolicy.shouldEnableAutoHandwritingOnCanvas(osHandwritingMode = true, isPenTool = true))
        assertFalse(StylusHandwritingRoutingPolicy.shouldEnableAutoHandwritingOnCanvas(osHandwritingMode = false, isPenTool = true))
        assertFalse(StylusHandwritingRoutingPolicy.shouldEnableAutoHandwritingOnCanvas(osHandwritingMode = true, isPenTool = false))
        assertEquals("Write-to-Text", StylusHandwritingRoutingPolicy.dockModeLabel(true))
        assertEquals("Draw Ink", StylusHandwritingRoutingPolicy.dockModeLabel(false))

        // 2. DisplayPreferencesStore.isOsHandwritingMode() defaults to true
        val displayPrefsSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/DisplayPreferencesStore.kt").readText()
        assertTrue(
            "DisplayPreferencesStore.isOsHandwritingMode() must default to true",
            displayPrefsSrc.contains("fun isOsHandwritingMode(): Boolean = prefs.getBoolean(KEY_OS_HANDWRITING_MODE, true)") &&
                displayPrefsSrc.contains("fun setOsHandwritingMode(enabled: Boolean)")
        )

        // 3. UnifiedNoteCanvas.kt: shouldDelegateToOsHandwriting, dynamic isAutoHandwritingEnabled & 1-tap dock chip
        val canvasSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt").readText()
        assertTrue(
            "UnifiedNoteCanvas.shouldInterceptMotion must delegate stylus via StylusHandwritingRoutingPolicy.shouldDelegateToOsHandwriting",
            Regex("""if \(ev\.getToolType\(0\) == MotionEvent\.TOOL_TYPE_STYLUS &&[\s\S]{0,360}?StylusHandwritingRoutingPolicy\.shouldDelegateToOsHandwriting\([\s\S]{0,600}?return false""")
                .containsMatchIn(canvasSrc)
        )
        assertTrue(
            "UnifiedNoteCanvas must dynamically toggle isAutoHandwritingEnabled via shouldEnableAutoHandwritingOnCanvas",
            canvasSrc.contains("isAutoHandwritingEnabled = StylusHandwritingRoutingPolicy.shouldEnableAutoHandwritingOnCanvas(") &&
                canvasSrc.contains("container.isAutoHandwritingEnabled = autoHandwriting")
        )
        assertTrue(
            "UnifiedNoteCanvas dock must expose 1-tap OS Write / Draw Ink chip via dockModeLabel",
            canvasSrc.contains("StylusHandwritingRoutingPolicy.dockModeLabel(osHandwritingMode)") &&
                canvasSrc.contains("onToggleOsHandwritingMode()")
        )

        // 4. IdeaNotesScreen.kt & MainActivity.kt end-to-end wiring
        val screenSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        assertTrue(
            "IdeaNotesScreen must accept and forward osHandwritingMode and onToggleOsHandwritingMode",
            screenSrc.contains("osHandwritingMode: Boolean = true") &&
                screenSrc.contains("onToggleOsHandwritingMode: () -> Unit = {}") &&
                screenSrc.contains("osHandwritingMode = osHandwritingMode") &&
                screenSrc.contains("onToggleOsHandwritingMode = onToggleOsHandwritingMode")
        )
        val mainActivitySrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/MainActivity.kt").readText()
        assertTrue(
            "MainActivity must load/save osHandwritingMode via displayPrefs and pass to IdeaNotesScreen",
            mainActivitySrc.contains("osHandwritingMode = displayPrefs.isOsHandwritingMode()") &&
                mainActivitySrc.contains("displayPrefs.setOsHandwritingMode(osHandwritingMode)") &&
                mainActivitySrc.contains("onToggleOsHandwritingMode = {")
        )

        // 5. Release packaging (v3.1.1+ / versionCode >= 44; v3.1.2 = 45) & Room DB version = 4 unchanged
        val appBuildGradle = File(rootDir, "app/build.gradle.kts").readText()
        assertTrue("app/build.gradle.kts must set applicationId = \"com.ideanotes.pro\"", appBuildGradle.contains("applicationId = \"com.ideanotes.pro\""))
        val vc29Match = Regex("""versionCode\s*=\s*(\d+)""").find(appBuildGradle)
        assertNotNull("versionCode must be declared in app/build.gradle.kts", vc29Match)
        val vc29Val = vc29Match!!.groupValues[1].toInt()
        assertTrue("app/build.gradle.kts versionCode must be >= 44 (45 for v3.1.2), was $vc29Val", vc29Val >= 44)
        assertTrue("app/build.gradle.kts must set versionName = 3.x.x (e.g. 3.1.2)", Regex("""versionName\s*=\s*"3\.\d+\.\d+"""").containsMatchIn(appBuildGradle))

        val dbSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/data/AppDatabase.kt").readText()
        assertTrue("AppDatabase must remain at version = 4", Regex("""@Database\([\s\S]{0,120}?version\s*=\s*4\b""").containsMatchIn(dbSrc))
    }



    // =========================================================================
    // UAT 30: v3.1.2 Full-Page OS Handwriting Surface, handwritingDetector/Handler,
    //         API 34+ Availability Check & Dismissible Settings Hint Fallback
    // =========================================================================
    @Test
    fun uat30_v312FullPageOsHandwritingAndAvailabilityFallback() {
        fun resolveProjectRoot(): File {
            val direct = File("settings.gradle.kts")
            if (direct.exists()) return File(".").canonicalFile
            val parent = File("../settings.gradle.kts")
            if (parent.exists()) return File("..").canonicalFile
            error("Unable to locate project root (settings.gradle.kts) from ${File(".").absolutePath}")
        }

        val rootDir = resolveProjectRoot()

        // 1. Pure-JVM runtime verification: StylusHandwritingRoutingPolicy (updated for v3.1.6 always-capture auto-convert Write-to-Text)
        assertFalse(
            "v3.1.6 never delegates to OS handwriting even when OS handwriting is available",
            StylusHandwritingRoutingPolicy.shouldDelegateToOsHandwriting(
                osHandwritingMode = true,
                isPenTool = true,
                isMoveMode = false,
                isLassoMode = false,
                isEraserPointer = false,
                isOsHandwritingAvailable = true
            )
        )
        assertFalse(
            "When OS handwriting is unavailable in Android Settings, must capture in-app (return false)",
            StylusHandwritingRoutingPolicy.shouldDelegateToOsHandwriting(
                osHandwritingMode = true,
                isPenTool = true,
                isMoveMode = false,
                isLassoMode = false,
                isEraserPointer = false,
                isOsHandwritingAvailable = false
            )
        )
        assertFalse(
            StylusHandwritingRoutingPolicy.shouldEnableAutoHandwritingOnCanvas(
                osHandwritingMode = true,
                isPenTool = true,
                isOsHandwritingAvailable = true
            )
        )
        assertFalse(
            StylusHandwritingRoutingPolicy.shouldEnableAutoHandwritingOnCanvas(
                osHandwritingMode = true,
                isPenTool = true,
                isOsHandwritingAvailable = false
            )
        )
        assertFalse(
            "v3.1.6 built-in Write-to-Text needs no Android Settings hint banner",
            StylusHandwritingRoutingPolicy.shouldShowOsHandwritingSettingsHint(
                osHandwritingMode = true,
                isOsHandwritingAvailable = false
            )
        )
        assertFalse(
            "Settings hint banner must NOT show when OS handwriting is available",
            StylusHandwritingRoutingPolicy.shouldShowOsHandwritingSettingsHint(
                osHandwritingMode = true,
                isOsHandwritingAvailable = true
            )
        )
        assertFalse(
            "Settings hint banner must NOT show when Draw Ink mode is selected",
            StylusHandwritingRoutingPolicy.shouldShowOsHandwritingSettingsHint(
                osHandwritingMode = false,
                isOsHandwritingAvailable = false
            )
        )

        // 2. UnifiedNoteCanvas.kt: full-page BasicTextField height, handwritingHandler + focusRequester,
        //    Layer 1 Canvas handwritingDetector, isOsHandwritingAvailable propagation & dismissible hint banner
        val canvasSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt").readText()
        assertFalse(
            "BasicTextField must NOT be capped to a 220.dp minHeight",
            canvasSrc.contains("minHeight = 220.dp")
        )
        assertTrue(
            "BasicTextField must expand to full page height via (latestPageHeightDp - TEXT_PAD_TOP - 120.dp).coerceAtLeast(viewportHeightDp) and attach focusRequester + handwritingHandler",
            Regex("""BasicTextField\([\s\S]{0,6000}?\.defaultMinSize\([\s\S]{0,200}?minHeight = \(latestPageHeightDp - TEXT_PAD_TOP - 120\.dp\)[\s\S]{0,120}?\.coerceAtLeast\(viewportHeightDp\)[\s\S]{0,200}?\.focusRequester\(bodyFocusRequester\)[\s\S]{0,900}?\.handwritingHandler\(\)""")
                .containsMatchIn(canvasSrc)
        )
        assertTrue(
            "UnifiedNoteCanvas must create bodyFocusRequester",
            canvasSrc.contains("val bodyFocusRequester = remember { FocusRequester() }")
        )
        assertTrue(
            "Layer 1 paper Canvas must attach Modifier.handwritingDetector { bodyFocusRequester.requestFocus() }",
            Regex("""// Layer 1: Configurable Paper Template background[\s\S]{0,600}?Canvas\([\s\S]{0,500}?Modifier\.handwritingDetector\s*\{\s*bodyFocusRequester\.requestFocus\(\)\s*\}""")
                .containsMatchIn(canvasSrc)
        )
        assertTrue(
            "UnifiedNoteCanvas must pass isOsHandwritingAvailable to StylusHandwritingRoutingPolicy in shouldInterceptMotion, factory, update, and settings hint",
            canvasSrc.contains("isOsHandwritingAvailable = latestOsHandwritingAvailable") &&
                canvasSrc.contains("isOsHandwritingAvailable = osHandwritingAvailable") &&
                canvasSrc.contains("StylusHandwritingRoutingPolicy.shouldShowOsHandwritingSettingsHint(")
        )
        assertTrue(
            "UnifiedNoteCanvas must show a dismissible settings hint banner with \"Enable in Settings\" wired to onOpenStylusSettings",
            canvasSrc.contains("&& !dismissedOsHandwritingHint") &&
                canvasSrc.contains("onClick = onOpenStylusSettings") &&
                canvasSrc.contains("Text(\"Enable in Settings\"") &&
                canvasSrc.contains("dismissedOsHandwritingHint = true")
        )

        // 3. MainActivity.kt & IdeaNotesScreen.kt: API 34+ isStylusHandwritingAvailable in onCreate & onResume + openStylusHandwritingSettings
        val mainActivitySrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/MainActivity.kt").readText()
        assertTrue(
            "MainActivity.onCreate() must call refreshOsHandwritingAvailability()",
            Regex("""override fun onCreate\([\s\S]{0,1400}?refreshOsHandwritingAvailability\(\)""").containsMatchIn(mainActivitySrc)
        )
        assertTrue(
            "MainActivity.onResume() must call refreshOsHandwritingAvailability()",
            Regex("""override fun onResume\(\)\s*\{[\s\S]{0,300}?refreshOsHandwritingAvailability\(\)""").containsMatchIn(mainActivitySrc)
        )
        assertTrue(
            "refreshOsHandwritingAvailability() must check isStylusHandwritingAvailable on API 34+ (UPSIDE_DOWN_CAKE)",
            Regex("""fun refreshOsHandwritingAvailability\(\)\s*\{[\s\S]{0,350}?Build\.VERSION\.SDK_INT >= Build\.VERSION_CODES\.UPSIDE_DOWN_CAKE[\s\S]{0,250}?InputMethodManager::class\.java[\s\S]{0,120}?isStylusHandwritingAvailable""")
                .containsMatchIn(mainActivitySrc)
        )
        assertTrue(
            "MainActivity must provide openStylusHandwritingSettings() launching ACTION_INPUT_METHOD_SETTINGS with ACTION_SETTINGS fallback",
            Regex("""fun openStylusHandwritingSettings\(\)\s*\{[\s\S]{0,350}?ACTION_INPUT_METHOD_SETTINGS[\s\S]{0,250}?ACTION_SETTINGS""")
                .containsMatchIn(mainActivitySrc)
        )
        assertTrue(
            "MainActivity must pass osHandwritingAvailable and onOpenStylusSettings to IdeaNotesScreen",
            mainActivitySrc.contains("osHandwritingAvailable = osHandwritingAvailable") &&
                mainActivitySrc.contains("onOpenStylusSettings = { openStylusHandwritingSettings() }")
        )

        val screenSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        assertTrue(
            "IdeaNotesScreen must accept and forward osHandwritingAvailable and onOpenStylusSettings",
            screenSrc.contains("osHandwritingAvailable: Boolean = true") &&
                screenSrc.contains("onOpenStylusSettings: () -> Unit = {}") &&
                screenSrc.contains("osHandwritingAvailable = osHandwritingAvailable") &&
                screenSrc.contains("onOpenStylusSettings = onOpenStylusSettings")
        )

        // 4. Release packaging (v3.1.2+ / versionCode >= 45) & Room DB version = 4 unchanged
        val appBuildGradle = File(rootDir, "app/build.gradle.kts").readText()
        assertTrue("app/build.gradle.kts must set applicationId = \"com.ideanotes.pro\"", appBuildGradle.contains("applicationId = \"com.ideanotes.pro\""))
        val vc30Match = Regex("""versionCode\s*=\s*(\d+)""").find(appBuildGradle)
        assertNotNull("versionCode must be declared in app/build.gradle.kts", vc30Match)
        val vc30Val = vc30Match!!.groupValues[1].toInt()
        assertTrue("app/build.gradle.kts versionCode must be >= 45, was $vc30Val", vc30Val >= 45)
        assertTrue("app/build.gradle.kts must set versionName = 3.1.x", Regex("""versionName\s*=\s*"3\.\d+\.\d+"""").containsMatchIn(appBuildGradle))

        val dbSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/data/AppDatabase.kt").readText()
        assertTrue("AppDatabase must remain at version = 4", Regex("""@Database\([\s\S]{0,120}?version\s*=\s*4\b""").containsMatchIn(dbSrc))
    }

    // =========================================================================
    // UAT 31: v3.1.3 Blurry-Ink Fix — No dynamicPageHeightDp Feedback Loop &
    //         Native-Resolution Bitmap Cache Gate with Crisp Vector Fallback
    // =========================================================================
    @Test
    fun uat31_v313NoPageHeightFeedbackLoopAndCrispNativeInk() {
        fun resolveProjectRoot(): File {
            val direct = File("settings.gradle.kts")
            if (direct.exists()) return File(".").canonicalFile
            val parent = File("../settings.gradle.kts")
            if (parent.exists()) return File("..").canonicalFile
            error("Unable to locate project root (settings.gradle.kts) from ${File(".").absolutePath}")
        }

        val rootDir = resolveProjectRoot()

        // 1. Pure-JVM runtime verification: CommittedInkBitmapCache.shouldUseNativeBitmapCache
        assertTrue(
            "1:1 native canvas within 4096px at 1.0x zoom must allow bitmap cache",
            CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                canvasWidthPx = 1920,
                canvasHeightPx = 2800,
                canvasZoom = 1.0f
            )
        )
        assertTrue(
            "Boundary 4096x4096 at 1.05x zoom must allow bitmap cache",
            CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                canvasWidthPx = CommittedInkBitmapCache.MAX_BITMAP_DIM_PX,
                canvasHeightPx = CommittedInkBitmapCache.MAX_BITMAP_DIM_PX,
                canvasZoom = 1.05f
            )
        )
        assertFalse(
            "Tall canvas exceeding MAX_BITMAP_DIM_PX must bypass bitmap cache to avoid downscale blur",
            CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                canvasWidthPx = 1920,
                canvasHeightPx = CommittedInkBitmapCache.MAX_BITMAP_DIM_PX + 1,
                canvasZoom = 1.0f
            )
        )
        assertFalse(
            "Runaway 24000dp/48000px height canvas must bypass bitmap cache",
            CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                canvasWidthPx = 1920,
                canvasHeightPx = 48000,
                canvasZoom = 1.0f
            )
        )
        assertFalse(
            "Wide canvas exceeding MAX_BITMAP_DIM_PX must bypass bitmap cache",
            CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                canvasWidthPx = CommittedInkBitmapCache.MAX_BITMAP_DIM_PX + 1,
                canvasHeightPx = 1920,
                canvasZoom = 1.0f
            )
        )
        assertFalse(
            "Zoomed-in canvas (> 1.05x) must bypass bitmap cache to avoid magnified pixelation",
            CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                canvasWidthPx = 1920,
                canvasHeightPx = 2800,
                canvasZoom = 1.06f
            )
        )
        assertFalse(
            "Non-positive canvas dimensions must bypass bitmap cache",
            CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                canvasWidthPx = 0,
                canvasHeightPx = 2800,
                canvasZoom = 1.0f
            )
        )
        assertFalse(
            "Non-finite zoom must bypass bitmap cache",
            CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                canvasWidthPx = 1920,
                canvasHeightPx = 2800,
                canvasZoom = Float.NaN
            )
        )

        // 2. UnifiedNoteCanvas.kt: No outer Column onGloballyPositioned feedback loop;
        //    measures only InlineNoteAttachments and resets inlineContentBottomPx = 0f when empty
        val canvasSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt").readText()
        val layer2Match = Regex(
            """// Layer 2: Native keyboard text editor \+ inline embedded images/media[\s\S]{0,600}?Column\(([\s\S]{0,1200}?)\)\s*\{"""
        ).find(canvasSrc)
        assertNotNull("Layer 2 outer Column wrapping BasicTextField must exist", layer2Match)
        val layer2ColumnHeader = layer2Match!!.groupValues[1]
        assertFalse(
            "Outer Layer 2 Column must NOT attach onGloballyPositioned (prevents dynamicPageHeightDp feedback loop)",
            layer2ColumnHeader.contains("onGloballyPositioned") ||
                layer2ColumnHeader.contains("inlineContentBottomPx") ||
                layer2ColumnHeader.contains("inlineAttachmentsBlockHeightPx")
        )
        assertTrue(
            "UnifiedNoteCanvas must reset inline attachment height to 0f when nonImageAttachments is empty",
            Regex("""LaunchedEffect\(nonImageAttachments\.isEmpty\(\)\)\s*\{\s*if\s*\(nonImageAttachments\.isEmpty\(\)\)\s*\{\s*(?:inlineContentBottomPx|inlineAttachmentsBlockHeightPx)\s*=\s*0f\s*\}\s*\}""")
                .containsMatchIn(canvasSrc)
        )
        assertTrue(
            "UnifiedNoteCanvas must measure only InlineNoteAttachments via onGloballyPositioned",
            Regex("""if\s*\(nonImageAttachments\.isNotEmpty\(\)\)[\s\S]{0,600}?\.onGloballyPositioned\s*\{[\s\S]{0,500}?(?:inlineContentBottomPx\s*=\s*bottom|inlineAttachmentsBlockHeightPx\s*=\s*measuredHeight)[\s\S]{0,500}?InlineNoteAttachments\(""")
                .containsMatchIn(canvasSrc)
        )

        // 3. UnifiedNoteCanvas.kt Layer 3 Canvas: native bitmap cache gate + viewport-culled vector fallback
        assertTrue(
            "Layer 3 Canvas must check CommittedInkBitmapCache.shouldUseNativeBitmapCache(canvasW, canvasH, latestCanvasZoom)",
            Regex("""val useBitmapCache\s*=\s*CommittedInkBitmapCache\.shouldUseNativeBitmapCache\(\s*canvasWidthPx\s*=\s*canvasW,\s*canvasHeightPx\s*=\s*canvasH,\s*canvasZoom\s*=\s*latestCanvasZoom\s*\)""")
                .containsMatchIn(canvasSrc)
        )
        assertTrue(
            "Layer 3 Canvas must only call committedInkCache.getOrRender when useBitmapCache is true and fall back to viewport-culled drawInkStroke",
            Regex("""val cachedBitmap\s*=\s*if\s*\(useBitmapCache\)\s*\{\s*committedInkCache\.getOrRender\([\s\S]{0,600}?\}\s*else\s*\{\s*null\s*\}[\s\S]{0,600}?else\s*\{[\s\S]{0,1000}?visibleTopPx[\s\S]{0,300}?visibleBottomPx[\s\S]{0,600}?drawInkStroke\(stroke,\s*reusableStrokePath(?:,\s*isDarkCanvas\s*=\s*latestIsDarkCanvas)?\)""")
                .containsMatchIn(canvasSrc)
        )

        // 4. Release packaging (v3.1.3+ / versionCode >= 46) & Room DB version = 4 unchanged
        val appBuildGradle = File(rootDir, "app/build.gradle.kts").readText()
        assertTrue("app/build.gradle.kts must set applicationId = \"com.ideanotes.pro\"", appBuildGradle.contains("applicationId = \"com.ideanotes.pro\""))
        val vc31Match = Regex("""versionCode\s*=\s*(\d+)""").find(appBuildGradle)
        assertNotNull("versionCode must be declared in app/build.gradle.kts", vc31Match)
        val vc31Val = vc31Match!!.groupValues[1].toInt()
        assertTrue("app/build.gradle.kts versionCode must be >= 46, was $vc31Val", vc31Val >= 46)
        assertTrue("app/build.gradle.kts must set versionName = 3.1.x", Regex("""versionName\s*=\s*"3\.\d+\.\d+"""").containsMatchIn(appBuildGradle))

        val dbSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/data/AppDatabase.kt").readText()
        assertTrue("AppDatabase must remain at version = 4", Regex("""@Database\([\s\S]{0,120}?version\s*=\s*4\b""").containsMatchIn(dbSrc))
    }

    // =========================================================================
    // UAT 32: v3.1.4 Dictation & Audio Input Fixes — Android 11+ Speech Queries,
    //         Intent Fallback Guard, Mic Mutual Exclusion, Internal Audio Copy,
    //         Above-Fold Inline Attachments & Floating Voice Memo Pill
    // =========================================================================
    @Test
    fun uat32_v314DictationAndAudioInputFixes() {
        fun resolveProjectRoot(): File {
            val direct = File("settings.gradle.kts")
            if (direct.exists()) return File(".").canonicalFile
            val parent = File("../settings.gradle.kts")
            if (parent.exists()) return File("..").canonicalFile
            error("Unable to locate project root (settings.gradle.kts) from ${File(".").absolutePath}")
        }

        val rootDir = resolveProjectRoot()

        // 1. AndroidManifest.xml: <queries> must declare BOTH RECOGNIZE_SPEECH and RecognitionService
        val manifestSrc = File(rootDir, "app/src/main/AndroidManifest.xml").readText()
        val queriesMatch = Regex("""<queries>([\s\S]*?)</queries>""").find(manifestSrc)
        assertNotNull("AndroidManifest.xml must declare a <queries> block for Android 11+ speech visibility", queriesMatch)
        val queriesBlock = queriesMatch!!.groupValues[1]
        assertTrue(
            "AndroidManifest.xml <queries> must declare android.speech.action.RECOGNIZE_SPEECH",
            queriesBlock.contains("android.speech.action.RECOGNIZE_SPEECH")
        )
        assertTrue(
            "AndroidManifest.xml <queries> must declare android.speech.RecognitionService",
            queriesBlock.contains("android.speech.RecognitionService")
        )

        // 2. VoiceDictationHelper.kt: pure-JVM runtime verification of shouldFallbackToIntent & ERROR_SERVER_DISCONNECTED
        val fallbackErrors = listOf(
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
            SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT,
            SpeechRecognizer.ERROR_SERVER,
            SpeechRecognizer.ERROR_CLIENT
        )
        for (err in fallbackErrors) {
            assertTrue(
                "shouldFallbackToIntent($err, hasDeliveredSpeech=false) must return true",
                VoiceDictationHelper.shouldFallbackToIntent(err, hasDeliveredSpeech = false)
            )
            assertFalse(
                "shouldFallbackToIntent($err, hasDeliveredSpeech=true) must return false after speech was delivered",
                VoiceDictationHelper.shouldFallbackToIntent(err, hasDeliveredSpeech = true)
            )
        }
        val nonFallbackErrors = listOf(
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
            SpeechRecognizer.ERROR_AUDIO,
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT
        )
        for (err in nonFallbackErrors) {
            assertFalse(
                "shouldFallbackToIntent($err, hasDeliveredSpeech=false) must return false",
                VoiceDictationHelper.shouldFallbackToIntent(err, hasDeliveredSpeech = false)
            )
        }
        assertTrue(
            "shouldAutoRestartDictation must include ERROR_SERVER_DISCONNECTED",
            VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_SERVER_DISCONNECTED)
        )

        val voiceSrc = File(
            rootDir,
            "feature/canvas-objects/src/main/java/com/ideanotes/pro/voice/VoiceDictationHelper.kt"
        ).readText()
        assertTrue(
            "ContinuousDictationController must accept onUnavailableFallback callback",
            voiceSrc.contains("private val onUnavailableFallback: (() -> Unit)? = null")
        )
        assertTrue(
            "ContinuousDictationController must track hasDeliveredSpeech and invoke onUnavailableFallback via shouldFallbackToIntent",
            voiceSrc.contains("private var hasDeliveredSpeech: Boolean = false") &&
                Regex("""VoiceDictationHelper\.shouldFallbackToIntent\(error, delivered\)[\s\S]{0,160}?&&\s*onUnavailableFallback != null""")
                    .containsMatchIn(voiceSrc)
        )
        assertTrue(
            "ContinuousDictationController.describeError must handle ERROR_SERVER_DISCONNECTED",
            voiceSrc.contains("SpeechRecognizer.ERROR_SERVER_DISCONNECTED ->")
        )

        // 3. MainActivity.kt: fallback wiring, mic mutual exclusion, internal audio copy, and onStop() cleanup
        val mainActivitySrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/MainActivity.kt").readText()
        assertTrue(
            "MainActivity must wire onUnavailableFallback = { launchFallbackDictation() }",
            Regex("""onUnavailableFallback\s*=\s*\{\s*launchFallbackDictation\(\)\s*\}""")
                .containsMatchIn(mainActivitySrc)
        )
        assertTrue(
            "MainActivity.startContinuousDictationSafely must stop active voice memo recording and playback before starting dictation",
            Regex("""private fun startContinuousDictationSafely\(\)[\s\S]{0,450}?isRecordingAudio[\s\S]{0,120}?toggleAudioRecording\(\)[\s\S]{0,200}?playingAudioUri[\s\S]{0,120}?toggleAudioPlayback[\s\S]{0,160}?continuousDictation\.start\(\)""")
                .containsMatchIn(mainActivitySrc)
        )
        assertTrue(
            "MainActivity.toggleVoiceMemoSafely must stop active dictation and hand off mic after 300L ms before toggling voice memo recording",
            Regex("""private fun toggleVoiceMemoSafely\(\)[\s\S]{0,200}?if\s*\(isDictating\)[\s\S]{0,100}?continuousDictation\.stop\(\)[\s\S]{0,320}?viewModel\.toggleAudioRecording\(\)[\s\S]{0,80}?300L""")
                .containsMatchIn(mainActivitySrc)
        )
        assertTrue(
            "MainActivity audioPicker must copy selected audio URI into internal storage via copyUriToInternalAudio",
            Regex("""val audioPicker\s*=[\s\S]{0,500}?copyUriToInternalAudio\(uri\)""")
                .containsMatchIn(mainActivitySrc) &&
                mainActivitySrc.contains("private fun copyUriToInternalAudio(sourceUri: Uri)")
        )
        assertTrue(
            "MainActivity.onStop must stop active continuousDictation",
            Regex("""override fun onStop\(\)[\s\S]{0,220}?::continuousDictation\.isInitialized\s*&&\s*continuousDictation\.isActive[\s\S]{0,100}?continuousDictation\.stop\(\)""")
                .containsMatchIn(mainActivitySrc)
        )

        // 4. UnifiedNoteCanvas.kt: InlineNoteAttachments BEFORE BasicTextField in Layer 2 Column,
        //    while BasicTextField retains .defaultMinSize(...) and .handwritingHandler()
        val canvasSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt").readText()
        val layer2Start = canvasSrc.indexOf("// Layer 2: Native keyboard text editor + inline embedded images/media")
        val layer25Start = canvasSrc.indexOf("// Layer 2.5: Draggable, Resizable, Croppable Embedded Images")
        assertTrue("Layer 2 and Layer 2.5 markers must exist in UnifiedNoteCanvas.kt", layer2Start >= 0 && layer25Start > layer2Start)
        val layer2Section = canvasSrc.substring(layer2Start, layer25Start)
        val inlineIdx = layer2Section.indexOf("InlineNoteAttachments(")
        val textFieldIdx = layer2Section.indexOf("BasicTextField(")
        assertTrue("InlineNoteAttachments must exist inside Layer 2 Column", inlineIdx >= 0)
        assertTrue("BasicTextField must exist inside Layer 2 Column", textFieldIdx >= 0)
        assertTrue(
            "InlineNoteAttachments must appear BEFORE BasicTextField inside Layer 2 Column so full-page minHeight never pushes audio clips off-screen",
            inlineIdx < textFieldIdx
        )
        val textFieldTail = layer2Section.substring(textFieldIdx)
        assertTrue(
            "BasicTextField must retain .defaultMinSize(...) modifier",
            textFieldTail.contains(".defaultMinSize(")
        )
        assertTrue(
            "BasicTextField must retain .handwritingHandler() modifier",
            textFieldTail.contains(".handwritingHandler()")
        )

        // 5. IdeaNotesScreen.kt: Floating Voice Memo Recording Pill Overlay
        val screenSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        assertTrue(
            "IdeaNotesScreen must render Floating Voice Memo Recording Pill Overlay with visible = state.isRecordingAudio, 'Recording voice memo…', and 'Stop & Save'",
            Regex("""visible\s*=\s*state\.isRecordingAudio[\s\S]{0,2000}?Recording voice memo…[\s\S]{0,1000}?onToggleRecordAudio\(\)[\s\S]{0,400}?Text\("Stop & Save"\)""")
                .containsMatchIn(screenSrc)
        )

        // 6. Release packaging (v3.1.4+ / versionCode >= 47) & Room DB version = 4 unchanged
        val appBuildGradle = File(rootDir, "app/build.gradle.kts").readText()
        assertTrue("app/build.gradle.kts must set applicationId = \"com.ideanotes.pro\"", appBuildGradle.contains("applicationId = \"com.ideanotes.pro\""))
        val vc32Match = Regex("""versionCode\s*=\s*(\d+)""").find(appBuildGradle)
        assertNotNull("versionCode must be declared in app/build.gradle.kts", vc32Match)
        val vc32Val = vc32Match!!.groupValues[1].toInt()
        assertTrue("app/build.gradle.kts versionCode must be >= 47, was $vc32Val", vc32Val >= 47)
        assertTrue("app/build.gradle.kts must set versionName = 3.1.x", Regex("""versionName\s*=\s*"3\.\d+\.\d+"""").containsMatchIn(appBuildGradle))

        val dbSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/data/AppDatabase.kt").readText()
        assertTrue("AppDatabase must remain at version = 4", Regex("""@Database\([\s\S]{0,120}?version\s*=\s*4\b""").containsMatchIn(dbSrc))
    }

    // =========================================================================
    // UAT 33: v3.1.5 Comprehensive Reliability & Bug Fixes — FileProvider,
    //         Media/PDF/Audio Safety, Ink Cache Safety, Canvas Coordinate Alignment,
    //         Coordinator/ViewModel Concurrency, Screen Layout & AI Client Guards
    // =========================================================================
    @Test
    fun uat33_v315ComprehensiveReliabilityAndBugFixes() {
        fun resolveProjectRoot(): File {
            val direct = File("settings.gradle.kts")
            if (direct.exists()) return File(".").canonicalFile
            val parent = File("../settings.gradle.kts")
            if (parent.exists()) return File("..").canonicalFile
            error("Unable to locate project root (settings.gradle.kts) from ${File(".").absolutePath}")
        }

        val rootDir = resolveProjectRoot()

        // 1. FileProvider registration in AndroidManifest.xml + res/xml/file_paths.xml
        val filePathsFile = File(rootDir, "app/src/main/res/xml/file_paths.xml")
        assertTrue("file_paths.xml must exist", filePathsFile.exists())
        val filePathsSrc = filePathsFile.readText()
        assertTrue(
            "file_paths.xml must expose files-path and cache-path",
            filePathsSrc.contains("<files-path") && filePathsSrc.contains("<cache-path")
        )
        val manifestSrc = File(rootDir, "app/src/main/AndroidManifest.xml").readText()
        assertTrue(
            "AndroidManifest.xml must register androidx.core.content.FileProvider with \${applicationId}.fileprovider and @xml/file_paths",
            manifestSrc.contains("android:authorities=\"\${applicationId}.fileprovider\"") &&
                Regex("""<provider[\s\S]{0,400}?androidx\.core\.content\.FileProvider[\s\S]{0,600}?android\.support\.FILE_PROVIDER_PATHS[\s\S]{0,200}?@xml/file_paths""")
                    .containsMatchIn(manifestSrc)
        )

        // 2. MainActivity.kt: copyUriToInternalMedia fallback, flushAutosaveNow in onStop, openTruncatingOutputStream("wt"), runCatching(getType)
        val mainActivitySrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/MainActivity.kt").readText()
        assertTrue(
            "MainActivity imagePicker and videoPicker must fall back to copyUriToInternalMedia when persistReadPermission fails",
            Regex("""val imagePicker\s*=[\s\S]{0,900}?copyUriToInternalMedia\(uri,\s*"image",\s*"jpg"\)""").containsMatchIn(mainActivitySrc) &&
                Regex("""val videoPicker\s*=[\s\S]{0,900}?copyUriToInternalMedia\(uri,\s*"video",\s*"mp4"\)""").containsMatchIn(mainActivitySrc)
        )
        assertTrue(
            "MainActivity.onStop() must call viewModel.flushAutosaveNow()",
            Regex("""override fun onStop\(\)[\s\S]{0,120}?viewModel\.flushAutosaveNow\(\)""").containsMatchIn(mainActivitySrc)
        )
        assertTrue(
            "MainActivity must define openTruncatingOutputStream using \"wt\"",
            Regex("""private fun openTruncatingOutputStream\(uri: Uri\)[\s\S]{0,160}?openOutputStream\(uri,\s*"wt"\)""")
                .containsMatchIn(mainActivitySrc)
        )
        assertTrue(
            "MainActivity must guard contentResolver.getType calls with runCatching",
            Regex("""runCatching\s*\{\s*contentResolver\.getType\(""").findAll(mainActivitySrc).count() >= 2
        )

        // 3. AttachmentComponents.kt: FileProvider.getUriForFile for file:// videos in InlineNoteAttachments
        val attachmentSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/AttachmentComponents.kt").readText()
        assertTrue(
            "InlineNoteAttachments must wrap file:// video URIs via FileProvider.getUriForFile",
            Regex("""AttachmentType\.VIDEO\s*->[\s\S]{0,600}?FileProvider\.getUriForFile\([\s\S]{0,200}?\.fileprovider""")
                .containsMatchIn(attachmentSrc)
        )

        // 4. AudioNoteRecorder.kt: player !== mp guard, stop active recording before playback, onError callback
        val audioRecorderSrc = File(rootDir, "feature/canvas-objects/src/main/java/com/ideanotes/pro/media/AudioNoteRecorder.kt").readText()
        assertTrue(
            "AudioNoteRecorder.playAudio must accept onError callback and stop active recording before playback",
            Regex("""fun playAudio\([\s\S]{0,160}?onError: \(String\) -> Unit = \{\}[\s\S]{0,220}?if \(recorder != null\)[\s\S]{0,80}?stopRecordingLocked\(\)""")
                .containsMatchIn(audioRecorderSrc)
        )
        assertTrue(
            "AudioNoteRecorder must guard OnCompletionListener and OnErrorListener with player !== mp",
            Regex("""setOnCompletionListener[\s\S]{0,160}?if \(player !== mp\)""").containsMatchIn(audioRecorderSrc) &&
                Regex("""setOnErrorListener[\s\S]{0,160}?if \(player !== mp\)""").containsMatchIn(audioRecorderSrc)
        )

        // 5. PdfNoteEngine.kt: "wt" truncating stream on export + cleanup of savedFiles on import error
        val pdfEngineSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/pdf/PdfNoteEngine.kt").readText()
        assertTrue(
            "PdfNoteEngine.exportNoteToPdf must open destinationUri with \"wt\" mode",
            pdfEngineSrc.contains("context.contentResolver.openOutputStream(destinationUri, \"wt\")")
        )
        assertTrue(
            "PdfNoteEngine.importPdfPagesAsImages must clean up savedFiles on error",
            Regex("""catch \(t: Throwable\)[\s\S]{0,180}?savedFiles\.forEach[\s\S]{0,80}?delete\(\)[\s\S]{0,60}?throw t""")
                .containsMatchIn(pdfEngineSrc)
        )

        // 6. CommittedInkBitmapCache.kt: no synchronous recycle in obtainBackingBitmap, OOM catch, empty-strokes early return, MutableList guard
        val inkCacheSrc = File(rootDir, "feature/ink/src/main/java/com/ideanotes/pro/ink/CommittedInkBitmapCache.kt").readText()
        val obtainMatch = Regex("""private fun obtainBackingBitmap\([\s\S]*?\n    \}""").find(inkCacheSrc)
        assertNotNull("obtainBackingBitmap must exist in CommittedInkBitmapCache", obtainMatch)
        val obtainBody = obtainMatch!!.value
        val obtainCodeOnly = obtainBody
            .replace(Regex("""//[^\n]*"""), "")
            .replace(Regex("""/\*[\s\S]*?\*/"""), "")
        assertFalse(
            "obtainBackingBitmap must NOT call synchronous .recycle() on backing bitmap",
            obtainCodeOnly.contains(".recycle()")
        )
        assertTrue(
            "obtainBackingBitmap must catch OutOfMemoryError",
            obtainBody.contains("catch (_: OutOfMemoryError)")
        )
        assertTrue(
            "CommittedInkBitmapCache.isCacheHit must guard against MutableList reference hits",
            inkCacheSrc.contains("strokes !is MutableList")
        )
        val cache = CommittedInkBitmapCache()
        assertNull(
            "Empty strokes must return null without allocating a backing bitmap",
            cache.getOrRender(emptyList(), emptySet(), 1200, 1600)
        )
        assertEquals("Empty strokes must not increment renderCount", 0, cache.renderCount)

        // 7. UnifiedNoteCanvas.kt: inlineAttachmentsBlockHeightPx & textOriginYPx, OS Write/Draw Ink chip in Full Toolbar, gated handwritingHandler, LaunchedEffect(activeNoteId) cleanup
        val canvasSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt").readText()
        assertTrue(
            "UnifiedNoteCanvas must compute textOriginYPx = textPadTopPx + inlineAttachmentsBlockHeightPx",
            canvasSrc.contains("var inlineAttachmentsBlockHeightPx by remember(activeNoteId)") &&
                canvasSrc.contains("val textOriginYPx = textPadTopPx + inlineAttachmentsBlockHeightPx")
        )
        assertTrue(
            "UnifiedNoteCanvas must expose OS Write / Draw Ink chip in both minimalist dock and full toolbar",
            Regex("""StylusHandwritingRoutingPolicy\.dockModeLabel\(osHandwritingMode\)""").findAll(canvasSrc).count() >= 2
        )
        assertTrue(
            "UnifiedNoteCanvas must gate Modifier.handwritingHandler() behind StylusHandwritingRoutingPolicy.shouldEnableAutoHandwritingOnCanvas",
            Regex("""if \(StylusHandwritingRoutingPolicy\.shouldEnableAutoHandwritingOnCanvas\([\s\S]{0,600}?\)[\s\S]{0,200}?Modifier\.handwritingHandler\(\)""")
                .containsMatchIn(canvasSrc)
        )
        assertTrue(
            "UnifiedNoteCanvas must clean up transient state in LaunchedEffect(activeNoteId)",
            Regex("""LaunchedEffect\(activeNoteId\)[\s\S]{0,500}?canvasZoom\s*=\s*1f[\s\S]{0,120}?committedInkCache\.dropBackingBitmap\(\)""")
                .containsMatchIn(canvasSrc)
        )

        // 8. NotesCoordinator.kt + NotesViewModel.kt: concurrency, initialization, crop reset, backup filtering, recordingNoteId, cancelNoteScopedJobs
        val coordinatorSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/NotesCoordinator.kt").readText()
        assertTrue(
            "NotesCoordinator must define persistenceMutex, selectionVersion, and initializedDeferred",
            coordinatorSrc.contains("private val persistenceMutex = Mutex()") &&
                coordinatorSrc.contains("private val selectionVersion = AtomicLong(0L)") &&
                coordinatorSrc.contains("private val initializedDeferred = CompletableDeferred<Unit>()")
        )
        val viewModelSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/NotesViewModel.kt").readText()
        assertTrue(
            "NotesViewModel.selectNote must delegate to selectNoteById",
            Regex("""fun selectNote\(note: NoteEntity\)[\s\S]{0,260}?selectNoteById\(note\.id\)""").containsMatchIn(viewModelSrc)
        )
        assertTrue(
            "NotesViewModel.cropAndSaveAttachment must reset crop bounds to 0f..1f",
            Regex("""fun cropAndSaveAttachment\([\s\S]{0,700}?cropLeft\s*=\s*0f,[\s\S]{0,80}?cropTop\s*=\s*0f,[\s\S]{0,80}?cropRight\s*=\s*1f,[\s\S]{0,80}?cropBottom\s*=\s*1f""")
                .containsMatchIn(viewModelSrc)
        )
        assertTrue(
            "NotesViewModel.importBackupFromUri must delegate to coordinator.restoreBackupPayload (preserving atomic FK rollback in repository.restoreSnapshot) and clear syncing state in finally",
            Regex("""fun importBackupFromUri\([\s\S]{0,1200}?coordinator\.restoreBackupPayload\(payload\.notes, payload\.attachments, revision\)[\s\S]{0,900}?finally\s*\{[\s\S]{0,120}?setSyncingDrive\(false\)""")
                .containsMatchIn(viewModelSrc) &&
                coordinatorSrc.contains("repository.restoreSnapshot(notes, attachments)")
        )
        assertTrue(
            "NotesViewModel must track recordingNoteId and define cancelNoteScopedJobs()",
            viewModelSrc.contains("private var recordingNoteId: Long? = null") &&
                viewModelSrc.contains("private fun cancelNoteScopedJobs()")
        )

        // 9. IdeaNotesScreen.kt: key(state.activeNoteId), imePadding on SnackbarHost, floating pills inside canvas Box below header
        val screenSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        assertTrue(
            "IdeaNotesScreen must wrap UnifiedNoteCanvas in key(state.activeNoteId)",
            Regex("""key\(state\.activeNoteId\)\s*\{\s*UnifiedNoteCanvas\(""").containsMatchIn(screenSrc)
        )
        assertTrue(
            "IdeaNotesScreen must apply Modifier.imePadding() on SnackbarHost",
            Regex("""SnackbarHost\([\s\S]{0,160}?modifier\s*=\s*Modifier\.imePadding\(\)""").containsMatchIn(screenSrc)
        )
        assertTrue(
            "IdeaNotesScreen must place Lock-Screen banner above canvas Box and floating dictation/voice-memo pills inside canvas Box",
            Regex("""Lock-Screen Privacy Quick Note Banner[\s\S]{0,6500}?activeEditorPane\(Modifier\.fillMaxSize\(\)\)[\s\S]{0,1200}?Floating Dictation Pill Overlay[\s\S]{0,3600}?Floating Voice Memo Recording Pill Overlay""")
                .containsMatchIn(screenSrc)
        )

        // 10. AI clients: optNonNullString, suspendCancellableCoroutine / awaitResponse, activeCallRef.get() === call, CancellationException rethrow
        val geminiSrc = File(rootDir, "feature/ai/src/main/java/com/ideanotes/pro/ai/GeminiAssistantClient.kt").readText()
        val openAiSrc = File(rootDir, "feature/ai/src/main/java/com/ideanotes/pro/ai/OpenAiCompatibleAssistantClient.kt").readText()
        val localLlmSrc = File(rootDir, "feature/ai/src/main/java/com/ideanotes/pro/ai/LocalLlmManager.kt").readText()
        assertTrue(
            "GeminiAssistantClient must define optNonNullString, awaitResponse via suspendCancellableCoroutine, and rethrow CancellationException",
            geminiSrc.contains("fun JSONObject.optNonNullString(key: String)") &&
                geminiSrc.contains("suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine") &&
                Regex("""catch \(ce: CancellationException\)\s*\{\s*throw ce""").containsMatchIn(geminiSrc)
        )
        assertTrue(
            "OpenAiCompatibleAssistantClient must define optNonNullString, awaitResponse via suspendCancellableCoroutine, and rethrow CancellationException",
            openAiSrc.contains("fun JSONObject.optNonNullString(key: String)") &&
                openAiSrc.contains("suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine") &&
                Regex("""catch \(ce: CancellationException\)\s*\{\s*throw ce""").containsMatchIn(openAiSrc)
        )
        assertTrue(
            "LocalLlmManager must guard download state updates with activeCallRef.get() === call and rethrow CancellationException in importCustomModel",
            Regex("""if \(activeCallRef\.get\(\) === call\)""").findAll(localLlmSrc).count() >= 3 &&
                Regex("""catch \(ce: CancellationException\)[\s\S]{0,160}?throw ce""").containsMatchIn(localLlmSrc)
        )
        // Pure-JVM verification: JSON null fields must NOT stringify as literal "null"
        val nullContentResult = OpenAiResponseParser.parseChatCompletionResponse("""{"choices":[{"message":{"content":null}}]}""")
        assertTrue("JSON null content must fail cleanly instead of returning literal 'null'", nullContentResult.isFailure)
        val nullGeminiResult = GeminiResponseParser.parseGenerateContentResponse("""{"candidates":[{"content":{"parts":[{"text":null}]},"finishReason":null}]}""")
        assertTrue("JSON null Gemini text must fail cleanly instead of returning literal 'null'", nullGeminiResult.isFailure)

        // 11. Release packaging (v3.1.5+ / versionCode >= 48) & Room DB version = 4 unchanged
        val appBuildGradle = File(rootDir, "app/build.gradle.kts").readText()
        assertTrue("app/build.gradle.kts must set applicationId = \"com.ideanotes.pro\"", appBuildGradle.contains("applicationId = \"com.ideanotes.pro\""))
        val vc33Match = Regex("""versionCode\s*=\s*(\d+)""").find(appBuildGradle)
        assertNotNull("versionCode must be declared in app/build.gradle.kts", vc33Match)
        val vc33Val = vc33Match!!.groupValues[1].toInt()
        assertTrue("app/build.gradle.kts versionCode must be >= 48, was $vc33Val", vc33Val >= 48)
        assertTrue("app/build.gradle.kts must set versionName = 3.1.x", Regex("""versionName\s*=\s*"3\.\d+\.\d+"""").containsMatchIn(appBuildGradle))

        val dbSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/data/AppDatabase.kt").readText()
        assertTrue("AppDatabase must remain at version = 4", Regex("""@Database\([\s\S]{0,120}?version\s*=\s*4\b""").containsMatchIn(dbSrc))
    }

    // =========================================================================
    // UAT 34: v3.1.6 Write-to-Text Always Captures Pen Strokes & Auto-Converts
    // =========================================================================
    @Test
    fun uat34_v316WriteToTextAlwaysCapturesPenStrokes() = runTest {
        fun resolveProjectRoot(): File {
            val direct = File("settings.gradle.kts")
            if (direct.exists()) return File(".").canonicalFile
            val parent = File("../settings.gradle.kts")
            if (parent.exists()) return File("..").canonicalFile
            error("Unable to locate project root (settings.gradle.kts) from ${File(".").absolutePath}")
        }

        val rootDir = resolveProjectRoot()

        // 1. Release packaging: versionCode = 49, versionName = "3.1.6", applicationId = "com.ideanotes.pro", Room DB version = 4
        val appBuildGradle = File(rootDir, "app/build.gradle.kts").readText()
        assertTrue("app/build.gradle.kts must set applicationId = \"com.ideanotes.pro\"", appBuildGradle.contains("applicationId = \"com.ideanotes.pro\""))
        val vc34Match = Regex("""versionCode\s*=\s*(\d+)""").find(appBuildGradle)
        assertNotNull("versionCode must be declared in app/build.gradle.kts", vc34Match)
        val vc34Val = vc34Match!!.groupValues[1].toInt()
        assertTrue("app/build.gradle.kts versionCode must be >= 49, was $vc34Val", vc34Val >= 49)
        assertTrue("app/build.gradle.kts must set versionName = 3.1.x", Regex("""versionName\s*=\s*"3\.\d+\.\d+"""").containsMatchIn(appBuildGradle))
        val dbSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/data/AppDatabase.kt").readText()
        assertTrue("AppDatabase must remain at version = 4", Regex("""@Database\([\s\S]{0,120}?version\s*=\s*4\b""").containsMatchIn(dbSrc))

        // 2. Pure-JVM runtime verification: StylusHandwritingRoutingPolicy
        assertEquals(850L, StylusHandwritingRoutingPolicy.AUTO_CONVERT_IDLE_DELAY_MS)
        for (osMode in listOf(false, true)) {
            for (pen in listOf(false, true)) {
                for (move in listOf(false, true)) {
                    for (lasso in listOf(false, true)) {
                        for (eraser in listOf(false, true)) {
                            for (avail in listOf(false, true)) {
                                assertFalse(
                                    "shouldDelegateToOsHandwriting must ALWAYS return false in v3.1.6",
                                    StylusHandwritingRoutingPolicy.shouldDelegateToOsHandwriting(
                                        osHandwritingMode = osMode,
                                        isPenTool = pen,
                                        isMoveMode = move,
                                        isLassoMode = lasso,
                                        isEraserPointer = eraser,
                                        isOsHandwritingAvailable = avail
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
        assertTrue(
            "shouldAutoConvertStrokesToText must be true for Pen tool in Write-to-Text mode",
            StylusHandwritingRoutingPolicy.shouldAutoConvertStrokesToText(
                osHandwritingMode = true,
                isPenTool = true,
                isMoveMode = false,
                isLassoMode = false,
                isEraserPointer = false
            )
        )
        assertFalse(
            "shouldAutoConvertStrokesToText must be false in Draw Ink mode",
            StylusHandwritingRoutingPolicy.shouldAutoConvertStrokesToText(
                osHandwritingMode = false,
                isPenTool = true,
                isMoveMode = false,
                isLassoMode = false,
                isEraserPointer = false
            )
        )
        assertFalse(
            "shouldAutoConvertStrokesToText must be false for non-Pen tools",
            StylusHandwritingRoutingPolicy.shouldAutoConvertStrokesToText(
                osHandwritingMode = true,
                isPenTool = false,
                isMoveMode = false,
                isLassoMode = false,
                isEraserPointer = false
            )
        )
        assertFalse(
            "shouldAutoConvertStrokesToText must be false in Move, Lasso, or Eraser pointer modes",
            StylusHandwritingRoutingPolicy.shouldAutoConvertStrokesToText(true, true, true, false, false) ||
                StylusHandwritingRoutingPolicy.shouldAutoConvertStrokesToText(true, true, false, true, false) ||
                StylusHandwritingRoutingPolicy.shouldAutoConvertStrokesToText(true, true, false, false, true)
        )
        assertEquals("Write-to-Text", StylusHandwritingRoutingPolicy.dockModeLabel(true))
        assertEquals("Draw Ink", StylusHandwritingRoutingPolicy.dockModeLabel(false))

        // 3. UnifiedNoteCanvas.kt: autoConvertJob cancellation on ACTION_DOWN / ACTION_CANCEL,
        //    ACTION_UP scheduling via StylusHandwritingRoutingPolicy.shouldAutoConvertStrokesToText,
        //    and cursor advancement on external bodyText insertion
        val canvasSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt").readText()
        assertTrue(
            "UnifiedNoteCanvas must define scheduleAutoConvertIfNeeded gated by StylusHandwritingRoutingPolicy.shouldAutoConvertStrokesToText",
            Regex("""fun scheduleAutoConvertIfNeeded\(\)[\s\S]{0,420}?StylusHandwritingRoutingPolicy\.shouldAutoConvertStrokesToText\([\s\S]{0,600}?autoConvertJob\?\.cancel\(\)[\s\S]{0,120}?delay\(StylusHandwritingRoutingPolicy\.AUTO_CONVERT_IDLE_DELAY_MS\)[\s\S]{0,350}?latestOnAutoConvertHandwriting\(targetOffset\)""")
                .containsMatchIn(canvasSrc)
        )
        assertTrue(
            "UnifiedNoteCanvas must cancel autoConvertJob on MotionEvent.ACTION_DOWN",
            Regex("""MotionEvent\.ACTION_DOWN\s*->\s*\{[\s\S]{0,120}?autoConvertJob\?\.cancel\(\)[\s\S]{0,60}?autoConvertJob\s*=\s*null""")
                .containsMatchIn(canvasSrc)
        )
        assertTrue(
            "UnifiedNoteCanvas must cancel autoConvertJob on MotionEvent.ACTION_CANCEL",
            Regex("""MotionEvent\.ACTION_CANCEL\s*->\s*\{[\s\S]{0,120}?autoConvertJob\?\.cancel\(\)[\s\S]{0,60}?autoConvertJob\s*=\s*null""")
                .containsMatchIn(canvasSrc)
        )
        assertTrue(
            "UnifiedNoteCanvas must schedule auto-convert on ACTION_UP after stroke completion",
            Regex("""latestOnStrokeCompleted\(finishedStroke\)[\s\S]{0,80}?scheduleAutoConvertIfNeeded\(\)""")
                .containsMatchIn(canvasSrc)
        )
        assertTrue(
            "UnifiedNoteCanvas LaunchedEffect(bodyText) must advance cursor on external bodyText append and mid-text insertion",
            Regex("""LaunchedEffect\(bodyText\)[\s\S]{0,900}?\(bodyText\.length - suffix\)\.coerceIn\(0, bodyText\.length\)""")
                .containsMatchIn(canvasSrc)
        )

        // 4. IdeaNotesScreen.kt, NotesViewModel.kt, NotesCoordinator.kt & MainActivity.kt wiring
        val screenSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        assertTrue(
            "IdeaNotesScreen must wire onAutoConvertHandwriting with forceFreshRecognition = true",
            Regex("""onAutoConvertHandwriting\s*=\s*\{\s*offset\s*->[\s\S]{0,240}?commitHandwritingPreview\([\s\S]{0,450}?forceFreshRecognition\s*=\s*true""")
                .containsMatchIn(screenSrc)
        )
        assertTrue(
            "IdeaNotesScreen overflow menu must label toggle as Write-to-Text (Pen)",
            screenSrc.contains("Write-to-Text (Pen):")
        )

        val viewModelSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/NotesViewModel.kt").readText()
        assertTrue(
            "NotesViewModel.commitHandwritingPreview must accept and forward forceFreshRecognition",
            Regex("""fun commitHandwritingPreview\([\s\S]{0,220}?forceFreshRecognition: Boolean = false[\s\S]{0,600}?forceFreshRecognition = forceFreshRecognition""")
                .containsMatchIn(viewModelSrc)
        )

        val coordinatorSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/NotesCoordinator.kt").readText()
        assertTrue(
            "NotesCoordinator.commitHandwritingPreview must support forceFreshRecognition",
            Regex("""suspend fun commitHandwritingPreview\([\s\S]{0,260}?forceFreshRecognition: Boolean = false""")
                .containsMatchIn(coordinatorSrc) &&
                coordinatorSrc.contains("if (!forceFreshRecognition && existingPreview.isNotBlank())")
        )

        val mainActivitySrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/MainActivity.kt").readText()
        assertTrue(
            "MainActivity status toast must announce Write-to-Text and Draw Ink modes",
            mainActivitySrc.contains("Write-to-Text enabled") &&
                mainActivitySrc.contains("Draw Ink mode enabled")
        )

        // 5. Pure-JVM runtime verification: NotesCoordinator.commitHandwritingPreview(forceFreshRecognition = true)
        //    bypasses stale liveHandwritingPreview and recognizes latest strokes freshly
        val repo = InMemoryNoteRepository()
        var recognizeCalls = 0
        val recognizer = object : HandwritingRecognitionService {
            override val languageTag: String = "en-US"
            override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>): Result<String> {
                recognizeCalls++
                return Result.success(if (strokes.size == 1) "Hel" else "Hello")
            }

            override suspend fun recognizeTableCells(
                table: DetectedTable,
                strokes: List<InkStroke>
            ): Map<Pair<Int, Int>, String> = emptyMap()
        }
        val coordinator = NotesCoordinator(repo, recognizer, stubAiService())
        coordinator.createNewNote(initialTitle = "UAT-34 Fresh Recognition", initialBody = "Say ")
        coordinator.addStroke(makeStroke(listOf(40f to 100f, 80f to 100f), startTimeMs = 1000L))
        coordinator.refreshHandwritingPreview()
        assertEquals("Hel", coordinator.uiState.value.liveHandwritingPreview)
        assertEquals(1, recognizeCalls)

        // Add second stroke without refreshing preview; forceFreshRecognition = true must ignore stale "Hel"
        coordinator.addStroke(makeStroke(listOf(100f to 100f, 150f to 100f), startTimeMs = 1200L))
        val commitResult = coordinator.commitHandwritingPreview(
            insertAtOffset = 4,
            isMathMode = false,
            targetStrokeIndices = null,
            forceFreshRecognition = true
        )
        assertTrue("Fresh recognition commit must succeed", commitResult.isSuccess)
        assertEquals("Hello", commitResult.getOrNull())
        assertEquals("Fresh recognition must invoke recognizer again instead of using stale preview", 2, recognizeCalls)
        assertTrue("Body must contain freshly recognized 'Hello'", coordinator.uiState.value.body.contains("Hello"))
        assertTrue("OCR strokes must clear after auto-convert", coordinator.uiState.value.strokes.isEmpty())
    }

    // =========================================================================
    // UAT 35: v3.1.7 Adaptive Ink Contrast, Apple Notes-Style Live Dictation,
    //         and Free-Floating Draggable & Renameable Audio Cards
    // =========================================================================
    @Test
    fun uat35_v317AdaptiveInkAppleNotesDictationAndDraggableAudioCards() = runTest {
        fun resolveProjectRoot(): File {
            val direct = File("settings.gradle.kts")
            if (direct.exists()) return File(".").canonicalFile
            val parent = File("../settings.gradle.kts")
            if (parent.exists()) return File("..").canonicalFile
            error("Unable to locate project root (settings.gradle.kts) from ${File(".").absolutePath}")
        }

        val rootDir = resolveProjectRoot()

        // 1. Release packaging: versionCode = 50, versionName = "3.1.7", applicationId = "com.ideanotes.pro", Room DB version = 4
        val appBuildGradle = File(rootDir, "app/build.gradle.kts").readText()
        assertTrue("app/build.gradle.kts must set applicationId = \"com.ideanotes.pro\"", appBuildGradle.contains("applicationId = \"com.ideanotes.pro\""))
        val vc35Match = Regex("""versionCode\s*=\s*(\d+)""").find(appBuildGradle)
        assertNotNull("versionCode must be declared in app/build.gradle.kts", vc35Match)
        val vc35Val = vc35Match!!.groupValues[1].toInt()
        assertTrue("app/build.gradle.kts versionCode must be >= 50, was $vc35Val", vc35Val >= 50)
        assertTrue("app/build.gradle.kts must set versionName = 3.1.x", Regex("""versionName\s*=\s*"3\.\d+\.\d+"""").containsMatchIn(appBuildGradle))
        val dbSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/data/AppDatabase.kt").readText()
        assertTrue("AppDatabase must remain at version = 4", Regex("""@Database\([\s\S]{0,120}?version\s*=\s*4\b""").containsMatchIn(dbSrc))

        // 2. Pillar 1 — Adaptive Ink Color Policy (pure-JVM runtime verification)
        // Dark achromatic ink adapts to warm ivory on dark canvas, stays dark on light canvas
        assertEquals(
            AdaptiveInkColorPolicy.DARK_CANVAS_INK_ARGB,
            AdaptiveInkColorPolicy.resolveStrokeDisplayColor(0xFF1A1C1EL, isDarkCanvas = true)
        )
        assertEquals(
            AdaptiveInkColorPolicy.DARK_CANVAS_INK_ARGB,
            AdaptiveInkColorPolicy.resolveStrokeDisplayColor(0xFF000000L, isDarkCanvas = true)
        )
        assertEquals(
            0xFF1A1C1EL,
            AdaptiveInkColorPolicy.resolveStrokeDisplayColor(0xFF1A1C1EL, isDarkCanvas = false)
        )
        // Preserves custom alpha channel when adapting
        assertEquals(
            0x80F2EDE4L,
            AdaptiveInkColorPolicy.resolveStrokeDisplayColor(0x801A1C1EL, isDarkCanvas = true)
        )
        // Light achromatic ink adapts to deep charcoal on light canvas (and PDF export), stays light on dark canvas
        assertEquals(
            AdaptiveInkColorPolicy.LIGHT_CANVAS_INK_ARGB,
            AdaptiveInkColorPolicy.resolveStrokeDisplayColor(0xFFFFFFFFL, isDarkCanvas = false)
        )
        assertEquals(
            AdaptiveInkColorPolicy.LIGHT_CANVAS_INK_ARGB,
            AdaptiveInkColorPolicy.resolveStrokeDisplayColor(0xFFF2EDE4L, isDarkCanvas = false)
        )
        assertEquals(
            0xFFF2EDE4L,
            AdaptiveInkColorPolicy.resolveStrokeDisplayColor(0xFFF2EDE4L, isDarkCanvas = true)
        )
        // Mid-gray and chromatic colors remain unchanged on both canvases
        assertEquals(0xFF808080L, AdaptiveInkColorPolicy.resolveStrokeDisplayColor(0xFF808080L, isDarkCanvas = true))
        assertEquals(0xFF808080L, AdaptiveInkColorPolicy.resolveStrokeDisplayColor(0xFF808080L, isDarkCanvas = false))
        assertEquals(0xFFD32F2FL, AdaptiveInkColorPolicy.resolveStrokeDisplayColor(0xFFD32F2FL, isDarkCanvas = true))
        assertEquals(0xFF1976D2L, AdaptiveInkColorPolicy.resolveStrokeDisplayColor(0xFF1976D2L, isDarkCanvas = false))
        // Highlighters are never remapped
        assertEquals(
            0xFFFFEB3BL,
            AdaptiveInkColorPolicy.resolveStrokeDisplayColor(0xFFFFEB3BL, isDarkCanvas = true, isHighlighter = true)
        )
        assertEquals(
            0xFF1A1C1EL,
            AdaptiveInkColorPolicy.resolveStrokeDisplayColor(0xFF1A1C1EL, isDarkCanvas = true, isHighlighter = true)
        )

        // Pillar 1 source wiring: CommittedInkBitmapCache, PdfNoteEngine, UnifiedNoteCanvas
        val inkCacheSrc = File(rootDir, "feature/ink/src/main/java/com/ideanotes/pro/ink/CommittedInkBitmapCache.kt").readText()
        assertTrue(
            "CommittedInkBitmapCache must key cache hits on isDarkCanvas and resolve stroke display color via AdaptiveInkColorPolicy",
            inkCacheSrc.contains("private var cachedIsDarkCanvas: Boolean = false") &&
                inkCacheSrc.contains("if (cachedIsDarkCanvas != isDarkCanvas) return false") &&
                inkCacheSrc.contains("AdaptiveInkColorPolicy.resolveStrokeDisplayColor(")
        )

        val pdfEngineSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/pdf/PdfNoteEngine.kt").readText()
        assertTrue(
            "PdfNoteEngine must resolve stroke colors with isDarkCanvas = false for white A4 PDF pages",
            Regex("""AdaptiveInkColorPolicy\.resolveStrokeDisplayColor\([\s\S]{0,160}?isDarkCanvas\s*=\s*false""")
                .containsMatchIn(pdfEngineSrc)
        )

        val canvasSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt").readText()
        assertTrue(
            "UnifiedNoteCanvas must pass isDarkCanvas = latestIsDarkCanvas into committedInkCache.getOrRender and all drawInkStroke call sites",
            canvasSrc.contains("isDarkCanvas = latestIsDarkCanvas") &&
                Regex("""drawInkStroke\([\s\S]{0,1200}?isDarkCanvas\s*=\s*latestIsDarkCanvas\s*\)""").findAll(canvasSrc).count() >= 4 &&
                canvasSrc.contains("AdaptiveInkColorPolicy.resolveStrokeDisplayColor(")
        )

        // 3. Pillar 2 — Apple Notes-Style Live Inline Dictation (pure-JVM runtime verification)
        assertEquals(
            "hello, world.\nSecond line?\n\nNext para!",
            VoiceDictationHelper.formatSpokenText(
                "hello comma world period new line second line question mark new paragraph next para exclamation point"
            )
        )
        assertEquals(
            "item one: alpha; beta.",
            VoiceDictationHelper.formatSpokenText("item one colon alpha semicolon beta full stop")
        )
        assertEquals("", VoiceDictationHelper.formatSpokenText("   "))

        val repo = InMemoryNoteRepository()
        val dummyRecognizer = object : HandwritingRecognitionService {
            override val languageTag: String = "en-US"
            override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>): Result<String> = Result.success("")
            override suspend fun recognizeTableCells(table: DetectedTable, strokes: List<InkStroke>): Map<Pair<Int, Int>, String> = emptyMap()
        }
        val coordinator = NotesCoordinator(repo, dummyRecognizer, stubAiService())
        val note = coordinator.createNewNote(initialTitle = "UAT-35 Live Dictation", initialBody = "Intro. Tail")

        // Insert inline at cursor offset 6 (right after "Intro.")
        coordinator.beginDictationAt(6)
        coordinator.updateDictationPartial("first")
        assertEquals("Intro. First Tail", coordinator.uiState.value.body)
        // Refining partial replaces live span in-place without duplicating
        coordinator.updateDictationPartial("first thought.")
        assertEquals("Intro. First thought. Tail", coordinator.uiState.value.body)
        // Committing final segment persists and advances anchor
        coordinator.commitDictationSegment("first thought.")
        assertEquals("Intro. First thought. Tail", coordinator.uiState.value.body)
        assertEquals("Intro. First thought. Tail", repo.getNoteById(note.id)?.body)
        // Subsequent partial appends at the advanced anchor with sentence-boundary capitalization
        coordinator.updateDictationPartial("second thought")
        assertEquals("Intro. First thought. Second thought Tail", coordinator.uiState.value.body)
        // Ending dictation session persists any active partial span cleanly
        coordinator.endDictationSession()
        assertEquals("Intro. First thought. Second thought Tail", repo.getNoteById(note.id)?.body)

        // Pillar 2 source wiring: VoiceDictationHelper, NotesViewModel, MainActivity, IdeaNotesScreen, UnifiedNoteCanvas
        val voiceSrc = File(rootDir, "feature/canvas-objects/src/main/java/com/ideanotes/pro/voice/VoiceDictationHelper.kt").readText()
        assertTrue(
            "ContinuousDictationController must flush latestPartialText in both onError and stop()",
            Regex("""override fun onError\(error: Int\)[\s\S]{0,280}?latestPartialText\.trim\(\)[\s\S]{0,180}?onFinalSegment\(VoiceDictationHelper\.formatSpokenText\(pending\)\)""")
                .containsMatchIn(voiceSrc) &&
                Regex("""fun stop\(\)[\s\S]{0,240}?latestPartialText\.trim\(\)[\s\S]{0,160}?onFinalSegment\(VoiceDictationHelper\.formatSpokenText\(pending\)\)""")
                    .containsMatchIn(voiceSrc)
        )

        val viewModelSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/NotesViewModel.kt").readText()
        assertTrue(
            "NotesViewModel must wire cursor offset, live dictation session methods, and friendly Voice Memo labels",
            viewModelSrc.contains("fun updateCursorOffset(offset: Int)") &&
                viewModelSrc.contains("fun beginDictationSession()") &&
                viewModelSrc.contains("fun updateDictationPartial(partial: String)") &&
                viewModelSrc.contains("fun commitDictationSegment(segment: String)") &&
                viewModelSrc.contains("fun endDictationSession()") &&
                viewModelSrc.contains("val memoLabel = \"Voice Memo (\${SimpleDateFormat(\"h:mm a\", Locale.getDefault()).format(Date())})\"")
        )

        val mainActivitySrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/MainActivity.kt").readText()
        assertTrue(
            "MainActivity must wire ContinuousDictationController and fallback intent to live inline dictation session",
            mainActivitySrc.contains("viewModel.updateDictationPartial(partial)") &&
                mainActivitySrc.contains("viewModel.commitDictationSegment(segment)") &&
                mainActivitySrc.contains("viewModel.beginDictationSession()") &&
                mainActivitySrc.contains("viewModel.endDictationSession()") &&
                mainActivitySrc.contains("VoiceDictationHelper.formatSpokenText(spoken)")
        )

        val screenSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        assertTrue(
            "IdeaNotesScreen must forward onCursorOffsetChanged and anchor both dictation & voice memo pills at BottomCenter",
            screenSrc.contains("onCursorOffsetChanged = { viewModel.updateCursorOffset(it) }") &&
                Regex("""visible\s*=\s*isDictating[\s\S]{0,300}?\.align\(Alignment\.BottomCenter\)[\s\S]{0,2200}?Dictating live…[\s\S]{0,1200}?Text\("Done"\)""")
                    .containsMatchIn(screenSrc) &&
                Regex("""visible\s*=\s*state\.isRecordingAudio[\s\S]{0,300}?\.align\(Alignment\.BottomCenter\)[\s\S]{0,2200}?Recording voice memo…[\s\S]{0,1200}?Text\("Stop & Save"\)""")
                    .containsMatchIn(screenSrc)
        )
        assertTrue(
            "UnifiedNoteCanvas must expose onCursorOffsetChanged and emit cursor offset updates",
            canvasSrc.contains("onCursorOffsetChanged: (Int) -> Unit = {}") &&
                canvasSrc.contains("latestOnCursorOffsetChanged(safeOffset)")
        )

        // 4. Pillar 3 — Free-Floating Draggable & Renameable Audio Cards
        val attachmentSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/AttachmentComponents.kt").readText()
        assertTrue(
            "InlineNoteAttachments must exclude AttachmentType.AUDIO so audio renders as floating canvas cards",
            Regex("""type != AttachmentType\.IMAGE\s*&&\s*type != AttachmentType\.TEXT_BOX\s*&&\s*type != AttachmentType\.TABLE\s*&&\s*type != AttachmentType\.AUDIO""").containsMatchIn(attachmentSrc)
        )
        assertTrue(
            "DraggableAudioCard must support window-space drag gesture persistence, bounds reporting, Play/Stop, Delete, and Rename Audio dialog",
            attachmentSrc.contains("fun DraggableAudioCard(") &&
                Regex("""fun DraggableAudioCard\([\s\S]{0,5000}?audioWindowDragPointerInput[\s\S]{0,5000}?Icons\.Default\.DragIndicator[\s\S]{0,4000}?Rename Audio[\s\S]{0,800}?latestAttachment\.copy\([\s\S]{0,120}?label = trimmed""")
                    .containsMatchIn(attachmentSrc)
        )
        assertTrue(
            "UnifiedNoteCanvas must render DraggableAudioCard and pass through touches when isOverAudioCard(docX, docY) is true",
            canvasSrc.contains("fun isOverAudioCard(docX: Float, docY: Float): Boolean") &&
                canvasSrc.contains("if (isOverAudioCard(docX, docY)) return false") &&
                canvasSrc.contains("DraggableAudioCard(")
        )
    }

    // =========================================================================
    // UAT 36: v3.1.8 Android 16 Dictation Error 7 Elimination & On-Device Fallback
    // =========================================================================
    @Test
    fun uat36_v318Android16DictationError7EliminationAndOnDeviceFallback() = runTest {
        fun resolveProjectRoot(): File {
            val direct = File("settings.gradle.kts")
            if (direct.exists()) return File(".").canonicalFile
            val parent = File("../settings.gradle.kts")
            if (parent.exists()) return File("..").canonicalFile
            error("Unable to locate project root (settings.gradle.kts) from ${File(".").absolutePath}")
        }

        val rootDir = resolveProjectRoot()

        // 1. Release packaging: versionCode = 51, versionName = "3.1.8", applicationId = "com.ideanotes.pro"
        val appBuildGradle = File(rootDir, "app/build.gradle.kts").readText()
        assertTrue(
            "app/build.gradle.kts must set applicationId = \"com.ideanotes.pro\"",
            appBuildGradle.contains("applicationId = \"com.ideanotes.pro\"")
        )
        val vc36Match = Regex("""versionCode\s*=\s*(\d+)""").find(appBuildGradle)
        assertNotNull("versionCode must be declared in app/build.gradle.kts", vc36Match)
        assertTrue("app/build.gradle.kts versionCode must be >= 51", vc36Match!!.groupValues[1].toInt() >= 51)
        assertTrue(
            "app/build.gradle.kts must declare versionName = 3.1.x",
            Regex("""versionName\s*=\s*"3\.\d+\.\d+"""").containsMatchIn(appBuildGradle)
        )

        // 2. Pure-JVM runtime checks on VoiceDictationHelper constants and predicates
        assertEquals(5_000, VoiceDictationHelper.COMPLETE_SILENCE_MS)
        assertEquals(3_500, VoiceDictationHelper.POSSIBLY_COMPLETE_SILENCE_MS)
        assertEquals(3_000, VoiceDictationHelper.MINIMUM_SPEECH_MS)
        assertEquals(1_200L, VoiceDictationHelper.RAPID_NO_MATCH_THRESHOLD_MS)

        assertTrue(
            "isSilenceError must return true for ERROR_NO_MATCH",
            VoiceDictationHelper.isSilenceError(SpeechRecognizer.ERROR_NO_MATCH)
        )
        assertTrue(
            "isSilenceError must return true for ERROR_SPEECH_TIMEOUT",
            VoiceDictationHelper.isSilenceError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
        )
        for (nonSilence in listOf(
            SpeechRecognizer.ERROR_CLIENT,
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
            SpeechRecognizer.ERROR_AUDIO,
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
            SpeechRecognizer.ERROR_SERVER
        )) {
            assertFalse(
                "isSilenceError($nonSilence) must return false",
                VoiceDictationHelper.isSilenceError(nonSilence)
            )
        }

        for (recreateErr in listOf(
            SpeechRecognizer.ERROR_CLIENT,
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
            SpeechRecognizer.ERROR_AUDIO
        )) {
            assertTrue(
                "shouldRecreateRecognizerOnError($recreateErr) must return true",
                VoiceDictationHelper.shouldRecreateRecognizerOnError(recreateErr)
            )
        }
        for (reuseErr in listOf(
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
            SpeechRecognizer.ERROR_SERVER
        )) {
            assertFalse(
                "shouldRecreateRecognizerOnError($reuseErr) must return false",
                VoiceDictationHelper.shouldRecreateRecognizerOnError(reuseErr)
            )
        }

        // 3. Source wiring checks on VoiceDictationHelper.kt
        val voiceSrc = File(
            rootDir,
            "feature/canvas-objects/src/main/java/com/ideanotes/pro/voice/VoiceDictationHelper.kt"
        ).readText()

        assertTrue(
            "VoiceDictationHelper.buildDictationIntent must set EXTRA_CALLING_PACKAGE when callingPackage is provided",
            voiceSrc.contains("RecognizerIntent.EXTRA_CALLING_PACKAGE") &&
                voiceSrc.contains("VoiceDictationHelper.buildDictationIntent(callingPackage = context.packageName)")
        )
        assertTrue(
            "VoiceDictationHelper.buildDictationIntent must set EXTRA_ENABLE_FORMATTING on Android 13+",
            Regex("""Build\.VERSION\.SDK_INT >= Build\.VERSION_CODES\.TIRAMISU[\s\S]{0,160}?RecognizerIntent\.EXTRA_ENABLE_FORMATTING""")
                .containsMatchIn(voiceSrc)
        )
        assertTrue(
            "ContinuousDictationController must use createListener(generation: Long) with generation != sessionGeneration guards across callbacks",
            voiceSrc.contains("private fun createListener(generation: Long): RecognitionListener") &&
                Regex("""if \(!isActive \|\| generation != sessionGeneration\) return""").findAll(voiceSrc).count() >= 4
        )
        val destroyBlockMatch = Regex("""private fun destroyRecognizer\(\)\s*\{[\s\S]*?\n\s*\}""").find(voiceSrc)
        assertNotNull("ContinuousDictationController must define destroyRecognizer()", destroyBlockMatch)
        val destroyBlock = destroyBlockMatch!!.value
        assertTrue(
            "destroyRecognizer() must call cancel() and destroy()",
            destroyBlock.contains("existing.cancel()") && destroyBlock.contains("existing.destroy()")
        )
        assertFalse(
            "destroyRecognizer() must NOT call stopListening() (which triggers Error 7 on Android 16)",
            destroyBlock.contains("stopListening")
        )
        assertTrue(
            "ContinuousDictationController must support createOnDeviceSpeechRecognizer fallback on Android 12+ (API 31+)",
            Regex("""Build\.VERSION\.SDK_INT >= Build\.VERSION_CODES\.S[\s\S]{0,160}?SpeechRecognizer\.isOnDeviceRecognitionAvailable\(context\)[\s\S]{0,120}?useOnDeviceRecognizer = true""")
                .containsMatchIn(voiceSrc) &&
                Regex("""useOnDeviceRecognizer && Build\.VERSION\.SDK_INT >= Build\.VERSION_CODES\.S[\s\S]{0,120}?SpeechRecognizer\.createOnDeviceSpeechRecognizer\(context\.applicationContext\)""")
                    .containsMatchIn(voiceSrc)
        )
        assertTrue(
            "ContinuousDictationController post-speech silence window must bound retries by MAX_POST_SPEECH_SILENCE_CYCLES and schedule non-recreating restart",
            Regex("""consecutivePostSpeechSilenceCycles <= VoiceDictationHelper\.MAX_POST_SPEECH_SILENCE_CYCLES[\s\S]{0,120}?consecutiveErrorCount = 0[\s\S]{0,140}?scheduleRestart\(300L, recreateRecognizer = false\)""")
                .containsMatchIn(voiceSrc)
        )
        assertTrue(
            "ContinuousDictationController.describeError must provide friendly messages for ERROR_NO_MATCH and ERROR_SPEECH_TIMEOUT",
            Regex("""SpeechRecognizer\.ERROR_NO_MATCH ->\s*"No speech detected — tap the mic to try again\."""")
                .containsMatchIn(voiceSrc) &&
                Regex("""SpeechRecognizer\.ERROR_SPEECH_TIMEOUT ->\s*"Dictation paused after silence — tap the mic to resume\."""")
                    .containsMatchIn(voiceSrc)
        )

        // 4. Source wiring checks on MainActivity.kt
        val mainActivitySrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/MainActivity.kt").readText()
        assertTrue(
            "MainActivity.startContinuousDictationSafely() must delay dictation start by 300L ms when stopping active audio recording",
            Regex("""private fun startContinuousDictationSafely\(\)[\s\S]{0,420}?val wasRecording = viewModel\.uiState\.value\.isRecordingAudio[\s\S]{0,120}?if \(wasRecording\)[\s\S]{0,80}?toggleAudioRecording\(\)[\s\S]{0,500}?if \(wasRecording\)\s*\{[\s\S]{0,260}?postDelayed\([\s\S]{0,260}?300L\)""")
                .containsMatchIn(mainActivitySrc)
        )
        assertTrue(
            "MainActivity.launchFallbackDictation() must pass callingPackage = packageName",
            Regex("""private fun launchFallbackDictation\(\)[\s\S]{0,220}?VoiceDictationHelper\.buildDictationIntent\(callingPackage = packageName\)""")
                .containsMatchIn(mainActivitySrc)
        )
    }

    // =========================================================================
    // UAT 37: v3.1.9 Comprehensive Bug Hunt & Stability Audit
    // =========================================================================
    @Test
    fun uat37_v319ComprehensiveBugHuntAndStabilityAudit() = runTest {
        fun resolveProjectRoot(): File {
            val direct = File("settings.gradle.kts")
            if (direct.exists()) return File(".").canonicalFile
            val parent = File("../settings.gradle.kts")
            if (parent.exists()) return File("..").canonicalFile
            error("Unable to locate project root (settings.gradle.kts) from ${File(".").absolutePath}")
        }

        val rootDir = resolveProjectRoot()

        // 1. Release invariants: applicationId, versionCode = 52, versionName = "3.1.9", Room DB version = 4
        val appBuildGradle = File(rootDir, "app/build.gradle.kts").readText()
        assertTrue(
            "app/build.gradle.kts must set applicationId = \"com.ideanotes.pro\"",
            appBuildGradle.contains("applicationId = \"com.ideanotes.pro\"")
        )
        val vc37Match = Regex("""versionCode\s*=\s*(\d+)""").find(appBuildGradle)
        assertNotNull("versionCode must be declared in app/build.gradle.kts", vc37Match)
        assertTrue(
            "app/build.gradle.kts versionCode must be >= 52",
            vc37Match!!.groupValues[1].toInt() >= 52
        )
        assertTrue(
            "app/build.gradle.kts must declare versionName = 3.x.x",
            Regex("""versionName\s*=\s*"3\.\d+\.\d+"""").containsMatchIn(appBuildGradle)
        )
        val appDatabaseSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/data/AppDatabase.kt").readText()
        assertTrue(
            "AppDatabase must remain at version = 4",
            Regex("""@Database\([\s\S]{0,120}?version\s*=\s*4\b""").containsMatchIn(appDatabaseSrc)
        )

        // 2. White-pen / invisible-ink elimination
        assertFalse(
            "E-Ink mode must override PaperTemplate.DARK and darkMode to light paper",
            AdaptiveInkColorPolicy.resolveIsDarkPaper(isDarkPaperTemplate = true, darkMode = true, eInkMode = true)
        )
        assertFalse(
            "E-Ink mode must override PaperTemplate.DARK to light paper",
            AdaptiveInkColorPolicy.resolveIsDarkPaper(isDarkPaperTemplate = true, darkMode = false, eInkMode = true)
        )
        assertTrue(
            "PaperTemplate.DARK without E-Ink must resolve to dark paper",
            AdaptiveInkColorPolicy.resolveIsDarkPaper(isDarkPaperTemplate = true, darkMode = false, eInkMode = false)
        )
        assertTrue(
            "darkMode without E-Ink must resolve to dark paper",
            AdaptiveInkColorPolicy.resolveIsDarkPaper(isDarkPaperTemplate = false, darkMode = true, eInkMode = false)
        )
        assertFalse(
            "Light template + light mode + non-E-Ink must resolve to light paper",
            AdaptiveInkColorPolicy.resolveIsDarkPaper(isDarkPaperTemplate = false, darkMode = false, eInkMode = false)
        )
        for (osMode in listOf(false, true)) {
            for (pen in listOf(false, true)) {
                for (avail in listOf(false, true)) {
                    assertFalse(
                        "StylusHandwritingRoutingPolicy.shouldEnableAutoHandwritingOnCanvas must always return false",
                        StylusHandwritingRoutingPolicy.shouldEnableAutoHandwritingOnCanvas(osMode, pen, avail)
                    )
                }
            }
        }
        val canvasSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt").readText()
        assertTrue(
            "UnifiedNoteCanvas must unify isDarkCanvas, isDarkPaper, and drawPaperTemplate via AdaptiveInkColorPolicy.resolveIsDarkPaper",
            Regex("""AdaptiveInkColorPolicy\.resolveIsDarkPaper\(""").findAll(canvasSrc).count() >= 3
        )
        assertTrue(
            "Barrel button eraser toggle back to Pen must restore lastPenColor",
            Regex("""LaunchedEffect\(hardwareToggleEraserTrigger\)[\s\S]{0,260}?toolMode = InkToolMode\.PEN[\s\S]{0,80}?selectedColor = lastPenColor""")
                .containsMatchIn(canvasSrc)
        )

        // 3. Palm-first stylus capture & palm-resting lift (StylusInterceptFrameLayout.kt)
        val interceptSrc = File(rootDir, "feature/ink/src/main/java/com/ideanotes/pro/ui/StylusInterceptFrameLayout.kt").readText()
        assertTrue(
            "StylusInterceptFrameLayout must define obtainSinglePointerEvent with includeHistory support",
            Regex("""private fun obtainSinglePointerEvent\([\s\S]{0,160}?includeHistory: Boolean = false""").containsMatchIn(interceptSrc)
        )
        assertTrue(
            "StylusInterceptFrameLayout must capture stylus arriving on ACTION_POINTER_DOWN while palm is down",
            Regex("""MotionEvent\.ACTION_POINTER_DOWN ->[\s\S]{0,500}?!capturing && isStylusOrEraserTool\(ev\.getToolType\(ev\.actionIndex\)\)[\s\S]{0,220}?obtainSinglePointerEvent\(ev, pointerIdx, MotionEvent\.ACTION_DOWN\)""")
                .containsMatchIn(interceptSrc)
        )
        assertTrue(
            "StylusInterceptFrameLayout must commit active stylus lift on ACTION_POINTER_UP while palm stays resting",
            Regex("""MotionEvent\.ACTION_POINTER_UP ->[\s\S]{0,320}?liftedPointerId == activePointerId[\s\S]{0,240}?obtainSinglePointerEvent\([\s\S]{0,120}?MotionEvent\.ACTION_UP""")
                .containsMatchIn(interceptSrc)
        )

        // 4. Async OCR stroke preservation: InkEngine.deleteStrokeReferences + NotesCoordinator + NotesViewModel
        val inkModelsSrc = File(rootDir, "core/model/src/main/java/com/ideanotes/pro/ink/InkModels.kt").readText()
        assertTrue(
            "InkEngine must define deleteStrokeReferences and clearEraseTransaction",
            inkModelsSrc.contains("fun deleteStrokeReferences(targets: List<InkStroke>): Int") &&
                inkModelsSrc.contains("private fun clearEraseTransaction()")
        )
        val coordinatorSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/NotesCoordinator.kt").readText()
        assertTrue(
            "NotesCoordinator must guard async OCR with originNoteId and isConvertingHandwriting re-entrancy guard",
            coordinatorSrc.contains("if (_uiState.value.isConvertingHandwriting) return Result.success(\"\")") &&
                Regex("""if \(_uiState\.value\.activeNoteId != originNoteId\) return""").findAll(coordinatorSrc).count() >= 6
        )
        val viewModelSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/NotesViewModel.kt").readText()
        assertTrue(
            "NotesViewModel must track and cancel handwritingJob in cancelNoteScopedJobs and onCleared",
            viewModelSrc.contains("private var handwritingJob: Job? = null") &&
                Regex("""private fun cancelNoteScopedJobs\(\)[\s\S]{0,220}?handwritingJob\?\.cancel\(\)""").containsMatchIn(viewModelSrc) &&
                Regex("""override fun onCleared\(\)[\s\S]{0,520}?handwritingJob\?\.cancel\(\)""").containsMatchIn(viewModelSrc)
        )

        // 5. Dictation stability
        assertEquals(3, VoiceDictationHelper.MAX_ZERO_SPEECH_SILENCE_CYCLES)
        assertEquals(8, VoiceDictationHelper.MAX_POST_SPEECH_SILENCE_CYCLES)
        val voiceSrc = File(rootDir, "feature/canvas-objects/src/main/java/com/ideanotes/pro/voice/VoiceDictationHelper.kt").readText()
        assertTrue(
            "VoiceDictationHelper must gate EXTRA_ENABLE_FORMATTING behind opt-in enableFormatting = false",
            voiceSrc.contains("enableFormatting: Boolean = false") &&
                voiceSrc.contains("if (enableFormatting && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)")
        )
        assertTrue(
            "NotesCoordinator must guard dictation operations with dictationMutex and expose commitFallbackDictation",
            coordinatorSrc.contains("private val dictationMutex = Mutex()") &&
                coordinatorSrc.contains("suspend fun commitFallbackDictation(segment: String, cursorOffset: Int?) = dictationMutex.withLock")
        )
        val mainActivitySrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/MainActivity.kt").readText()
        assertTrue(
            "MainActivity must commit fallback dictation via commitFallbackDictation and stop dictation on note switch",
            mainActivitySrc.contains("viewModel.commitFallbackDictation(formatted)") &&
                Regex("""LaunchedEffect\(currentUiState\.activeNoteId\)[\s\S]{0,120}?if \(isDictating\)[\s\S]{0,80}?continuousDictation\.stop\(\)""")
                    .containsMatchIn(mainActivitySrc)
        )
        assertTrue(
            "MainActivity must enforce 300ms mic handoff in both startContinuousDictationSafely and toggleVoiceMemoSafely",
            Regex("""private fun startContinuousDictationSafely\(\)[\s\S]{0,1200}?300L""").containsMatchIn(mainActivitySrc) &&
                Regex("""private fun toggleVoiceMemoSafely\(\)[\s\S]{0,450}?300L""").containsMatchIn(mainActivitySrc)
        )

        // 6. Draggable audio cards
        val attachmentSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/AttachmentComponents.kt").readText()
        val audioCardIdx = attachmentSrc.indexOf("fun DraggableAudioCard(")
        assertTrue("DraggableAudioCard must exist", audioCardIdx >= 0)
        val audioCardSrc = attachmentSrc.substring(audioCardIdx)
        assertTrue(
            "DraggableAudioCard must use window-space dragging (localToWindow) and stabilize fallbackY when hasExplicitPos",
            audioCardSrc.contains("localToWindow(") &&
                audioCardSrc.contains("if (hasExplicitPos) 0f else fallbackY")
        )
        assertFalse(
            "DraggableAudioCard label Row must NOT attach .clickable that swallows drag gestures",
            audioCardSrc.contains(".clickable(")
        )
        assertTrue(
            "NotesCoordinator.updateAttachment must perform partial-column updates for AttachmentType.AUDIO",
            Regex("""if \(attachment\.type == AttachmentType\.AUDIO\.name\)[\s\S]{0,700}?updateAttachmentGeometry\([\s\S]{0,450}?updateAttachmentContent\(""")
                .containsMatchIn(coordinatorSrc)
        )

        // 7. UI/State fixes
        assertTrue(
            "MainActivity onToggleDarkMode from E-Ink must transition cleanly to Light mode",
            Regex("""onToggleDarkMode\s*=\s*\{[\s\S]{0,120}?if \(eInkMode\)[\s\S]{0,160}?darkMode = false[\s\S]{0,120}?Light mode enabled\.""")
                .containsMatchIn(mainActivitySrc)
        )
        assertTrue(
            "MainActivity must update system bars in LaunchedEffect(eInkMode, darkMode) and awaitInitialized() in handleIncomingIntent",
            mainActivitySrc.contains("LaunchedEffect(eInkMode, darkMode)") &&
                Regex("""private fun handleIncomingIntent\([\s\S]{0,180}?viewModel\.awaitInitialized\(\)""").containsMatchIn(mainActivitySrc)
        )
        val screenSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        assertTrue(
            "IdeaNotesScreen must keep activeEditorPane in a stable Row/Box slot, keep Lock-Screen banner above canvas, add AI FAB end clearance, and pass activeNoteId to AiAssistantPanel",
            Regex("""Box\([\s\S]{0,140}?\.weight\(1f\)[\s\S]{0,80}?\.fillMaxHeight\(\)[\s\S]{0,80}?\)\s*\{\s*activeEditorPane\(Modifier\.fillMaxSize\(\)\)""")
                .containsMatchIn(screenSrc) &&
                screenSrc.contains("padding(start = 10.dp, end = 60.dp, top = 4.dp, bottom = 4.dp)") &&
                screenSrc.contains("activeNoteId = state.activeNoteId,")
        )
        val pdfEngineSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/pdf/PdfNoteEngine.kt").readText()
        assertTrue(
            "PdfNoteEngine must apply highlighter alpha 89 and sharp lineTo corners for shapes",
            pdfEngineSrc.contains("dotPaint.alpha = if (stroke.isHighlighter) 89 else 255") &&
                pdfEngineSrc.contains("paint.alpha = if (stroke.isHighlighter) 89 else 255") &&
                Regex("""if \(stroke\.isShape\)\s*\{[\s\S]{0,160}?path\.lineTo\(""").containsMatchIn(pdfEngineSrc)
        )
        assertTrue(
            "UnifiedNoteCanvas must allow Eraser/Lasso over floating cards before isOverAudioCard",
            Regex("""if \(latestToolMode == InkToolMode\.ERASER \|\|[\s\S]{0,120}?latestToolMode == InkToolMode\.LASSO \|\|[\s\S]{0,120}?TOOL_TYPE_ERASER[\s\S]{0,60}?return true[\s\S]{0,240}?if \(isOverAudioCard\(docX, docY\)\) return false""")
                .containsMatchIn(canvasSrc)
        )
        val aiPanelSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/AiAssistantPanel.kt").readText()
        assertTrue(
            "AiAssistantPanel must key prompt, lastAskedQuestion, and actionsExpanded on activeNoteId",
            aiPanelSrc.contains("var prompt by remember(activeNoteId)") &&
                aiPanelSrc.contains("var lastAskedQuestion by remember(activeNoteId)") &&
                aiPanelSrc.contains("var actionsExpanded by remember(activeNoteId)")
        )

        // Runtime check: NotesCoordinator.commitHandwritingPreview must delete ONLY the recognized strokes
        // while preserving any newly added stroke drawn during async recognition.
        val asyncRepo = InMemoryNoteRepository()
        lateinit var asyncCoordinator: NotesCoordinator
        val stroke1 = interpolateWaypoints(listOf(100f to 200f, 180f to 200f), startTimeMs = 1000L)
        val stroke2AddedDuringOcr = interpolateWaypoints(listOf(300f to 200f, 380f to 200f), startTimeMs = 2000L)
        val asyncRecognizer = object : HandwritingRecognitionService {
            override val languageTag: String = "en-US"
            override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>): Result<String> {
                asyncCoordinator.addStroke(stroke2AddedDuringOcr)
                return Result.success("Converted")
            }
            override suspend fun recognizeTableCells(table: DetectedTable, strokes: List<InkStroke>): Map<Pair<Int, Int>, String> = emptyMap()
        }
        asyncCoordinator = NotesCoordinator(asyncRepo, asyncRecognizer, stubAiService())
        asyncCoordinator.createNewNote(initialTitle = "UAT-37 Async OCR")
        asyncCoordinator.addStroke(stroke1)
        val asyncCommit = asyncCoordinator.commitHandwritingPreview(forceFreshRecognition = true)
        assertTrue("Async OCR commit must succeed", asyncCommit.isSuccess)
        assertEquals("Converted", asyncCommit.getOrNull())
        assertEquals(
            "Async OCR must delete the recognized stroke1 while preserving stroke2AddedDuringOcr",
            1,
            asyncCoordinator.uiState.value.strokes.size
        )
        assertEquals(
            "Preserved stroke must be stroke2AddedDuringOcr",
            stroke2AddedDuringOcr.points.first().x,
            asyncCoordinator.uiState.value.strokes.single().points.first().x,
            0.01f
        )
    }

    // =========================================================================
    // UAT 38: v3.2.0 Native 500+ Page PDF Reader & Annotator (STORY-PDF-01/02/03)
    // =========================================================================
    @Test
    fun uat38_v320Native500PagePdfAnnotatorAudit() = runTest {
        fun resolveProjectRoot(): File {
            val direct = File("settings.gradle.kts")
            if (direct.exists()) return File(".").canonicalFile
            val parent = File("../settings.gradle.kts")
            if (parent.exists()) return File("..").canonicalFile
            error("Unable to locate project root (settings.gradle.kts) from ${File(".").absolutePath}")
        }

        val rootDir = resolveProjectRoot()

        // 1. Release invariants: applicationId, versionCode >= 53, versionName = 3.x.x, Room DB version = 4
        val appBuildGradle = File(rootDir, "app/build.gradle.kts").readText()
        assertTrue(
            "app/build.gradle.kts must set applicationId = \"com.ideanotes.pro\"",
            appBuildGradle.contains("applicationId = \"com.ideanotes.pro\"")
        )
        val vc38Match = Regex("""versionCode\s*=\s*(\d+)\b""").find(appBuildGradle)
        assertNotNull("app/build.gradle.kts must declare versionCode", vc38Match)
        assertTrue(
            "app/build.gradle.kts versionCode must be >= 53",
            vc38Match!!.groupValues[1].toInt() >= 53
        )
        assertTrue(
            "app/build.gradle.kts must declare versionName = 3.x.x",
            Regex("""versionName\s*=\s*"3\.\d+\.\d+"""").containsMatchIn(appBuildGradle)
        )
        val appDatabaseSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/data/AppDatabase.kt").readText()
        assertTrue(
            "AppDatabase must remain at version = 4 for seamless v3.1.x -> v3.2.0 upgrades",
            Regex("""@Database\([\s\S]{0,120}?version\s*=\s*4\b""").containsMatchIn(appDatabaseSrc)
        )
        assertTrue(
            "AttachmentType must include PDF_DOCUMENT",
            AttachmentType.entries.contains(AttachmentType.PDF_DOCUMENT)
        )

        // 2. STORY-PDF-01 Runtime: PdfViewportCachePolicy bounds, prefetch ordering, aspect ratio, & eviction
        assertEquals(7, PdfViewportCachePolicy.MAX_RENDER_CACHE_PAGES)
        assertEquals(24, PdfViewportCachePolicy.MAX_THUMBNAIL_CACHE_PAGES)
        assertEquals(2048, PdfViewportCachePolicy.MAX_BITMAP_LONG_EDGE_PX)
        assertEquals(320, PdfViewportCachePolicy.MAX_THUMBNAIL_LONG_EDGE_PX)

        assertEquals(0, PdfViewportCachePolicy.clampPageIndex(-5, 520))
        assertEquals(519, PdfViewportCachePolicy.clampPageIndex(999, 520))
        assertEquals(0, PdfViewportCachePolicy.clampPageIndex(10, 0))

        assertEquals(
            listOf(250, 251, 249, 252, 248),
            PdfViewportCachePolicy.pagesToPrefetch(currentPage = 250, pageCount = 520)
        )
        assertEquals(
            listOf(0, 1, 2),
            PdfViewportCachePolicy.pagesToPrefetch(currentPage = 0, pageCount = 520)
        )
        assertEquals(
            listOf(519, 518, 517),
            PdfViewportCachePolicy.pagesToPrefetch(currentPage = 519, pageCount = 520)
        )

        val (bmpW, bmpH) = PdfViewportCachePolicy.computeTargetBitmapSize(
            pageWidthPt = 612,
            pageHeightPt = 792,
            requestedWidthPx = 4000
        )
        assertEquals("Long edge must be capped at MAX_BITMAP_LONG_EDGE_PX (2048)", 2048, maxOf(bmpW, bmpH))
        assertTrue("Aspect ratio must be preserved within 1%", abs((bmpW.toFloat() / bmpH.toFloat()) - (612f / 792f)) < 0.01f)

        val evictions = PdfViewportCachePolicy.computeEvictionCandidates(
            cachedPages = setOf(0, 10, 248, 249, 250, 251, 252, 400, 519),
            currentPage = 250,
            maxCached = PdfViewportCachePolicy.MAX_RENDER_CACHE_PAGES
        )
        assertEquals("Excess 2 pages must be evicted", 2, evictions.size)
        assertEquals("Farthest page (519, dist 269) must be evicted first", 519, evictions[0])
        assertEquals("Second farthest page (0, dist 250) must be evicted second", 0, evictions[1])

        // 3. STORY-PDF-02 Runtime: PdfPageAnnotationEngine (520-page markup, eraser, sticky notes, undo/redo, bookmarks)
        val engine = PdfPageAnnotationEngine(maxHistorySize = 60)
        engine.lastOpenedPage = 249
        val penStroke = PdfPageStroke(
            id = "s-pen-1",
            pageIndex = 0,
            points = listOf(PdfNormPoint(0.10f, 0.20f, 0.7f), PdfNormPoint(0.40f, 0.20f, 0.8f)),
            colorArgb = 0xFF1565C0L,
            widthNorm = 0.0055f
        )
        val highlightStroke = PdfPageStroke(
            id = "s-hl-1",
            pageIndex = 249,
            points = listOf(PdfNormPoint(0.20f, 0.50f), PdfNormPoint(0.75f, 0.50f)),
            colorArgb = 0xFFFFEB3BL,
            widthNorm = 0.0176f,
            isHighlighter = true
        )
        val rectShape = PdfPageStroke(
            id = "s-rect-1",
            pageIndex = 519,
            points = listOf(PdfNormPoint(0.30f, 0.30f), PdfNormPoint(0.60f, 0.60f)),
            colorArgb = 0xFFD32F2FL,
            widthNorm = 0.0055f,
            isShape = true,
            shapeType = "RECT"
        )
        engine.addStroke(penStroke)
        engine.addStroke(highlightStroke)
        engine.addStroke(rectShape)

        val sticky = PdfStickyNote(
            id = "note-249",
            pageIndex = 249,
            nx = 0.65f,
            ny = 0.35f,
            text = "Verify Theorem 4.2"
        )
        engine.addOrUpdateStickyNote(sticky)
        assertTrue(engine.toggleBookmark(519, "Appendix Z"))
        assertTrue(engine.toggleBookmark(0, "Cover"))
        assertEquals(listOf(0, 519), engine.bookmarks().map { it.pageIndex })
        assertEquals(3, engine.totalAnnotatedPages())
        assertTrue(engine.canUndo())
        assertFalse(engine.canRedo())

        // Erase near the middle of the pen stroke on page 0
        val erasedPen = engine.eraseNear(pageIndex = 0, nx = 0.25f, ny = 0.205f, radiusNorm = 0.022f)
        assertEquals(1, erasedPen)
        assertTrue(engine.strokesForPage(0).isEmpty())

        // Undo restores the erased stroke; redo erases it again
        assertTrue(engine.undo())
        assertEquals(1, engine.strokesForPage(0).size)
        assertTrue(engine.canRedo())
        assertTrue(engine.redo())
        assertTrue(engine.strokesForPage(0).isEmpty())

        // Erase shape by hitting inside/edge of RECT on page 519
        assertEquals(1, engine.eraseNear(pageIndex = 519, nx = 0.45f, ny = 0.45f, radiusNorm = 0.022f))
        assertTrue(engine.strokesForPage(519).isEmpty())
        assertTrue(engine.undo())
        assertEquals(1, engine.strokesForPage(519).size)

        // Sticky note update & delete
        engine.addOrUpdateStickyNote(sticky.copy(text = "Updated Theorem 4.2"))
        assertEquals("Updated Theorem 4.2", engine.stickyNotesForPage(249).single().text)
        assertTrue(engine.deleteStickyNote(249, "note-249"))
        assertTrue(engine.stickyNotesForPage(249).isEmpty())
        assertTrue(engine.undo())
        assertEquals(1, engine.stickyNotesForPage(249).size)

        // 4. STORY-PDF-02 Runtime: PdfAnnotationStore atomic JSON persistence & corrupt-input resilience
        val tempDir = File(System.getProperty("java.io.tmpdir"), "ideanotes_uat38_${System.nanoTime()}").apply { mkdirs() }
        try {
            val fakePdf = File(tempDir, "handbook_520p.pdf").apply { writeBytes(byteArrayOf(0x25, 0x50, 0x44, 0x46)) }
            val snap = engine.snapshot()
            PdfAnnotationStore.saveAtomic(fakePdf, snap)

            val sidecar = PdfAnnotationStore.sidecarFileForPdf(fakePdf)
            val tmpSidecar = File(sidecar.parentFile, "${sidecar.name}.tmp")
            assertTrue("Sidecar JSON file must exist", sidecar.exists())
            assertFalse("Atomic save must not leave .tmp file behind", tmpSidecar.exists())

            val reloaded = PdfAnnotationStore.load(fakePdf)
            assertEquals(snap.lastOpenedPage, reloaded.lastOpenedPage)
            assertEquals(snap.strokesByPage, reloaded.strokesByPage)
            assertEquals(snap.stickyNotesByPage, reloaded.stickyNotesByPage)
            assertEquals(snap.bookmarks.map { it.pageIndex to it.label }, reloaded.bookmarks.map { it.pageIndex to it.label })

            // Corrupt and blank JSON must degrade gracefully
            val corrupt = PdfAnnotationStore.decodeJson("{not-valid-json")
            assertEquals(0, corrupt.lastOpenedPage)
            assertTrue(corrupt.strokesByPage.isEmpty())
            assertTrue(PdfAnnotationStore.decodeJson("   ").bookmarks.isEmpty())
        } finally {
            tempDir.deleteRecursively()
        }

        // 5. STORY-PDF-03 Runtime: NotesCoordinator PDF document lifecycle & Split View coexistence
        val repo = InMemoryNoteRepository()
        val dummyRecognizer = object : HandwritingRecognitionService {
            override val languageTag: String = "en-US"
            override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>): Result<String> = Result.success("")
            override suspend fun recognizeTableCells(table: DetectedTable, strokes: List<InkStroke>): Map<Pair<Int, Int>, String> = emptyMap()
        }
        val coordinator = NotesCoordinator(repo, dummyRecognizer, stubAiService())
        val note1 = coordinator.createNewNote(initialTitle = "Reference Note", initialBody = "Side-by-side notes")
        val note2 = coordinator.createNewNote(initialTitle = "Textbook Study", initialBody = "Chapter 12")
        coordinator.importPdfDocument(
            localFileUri = "file:///tmp/textbook_520p.pdf",
            displayName = "Textbook.pdf",
            pageCount = 520
        )
        val openedPdf = coordinator.uiState.value.activePdfAttachment
        assertNotNull("importPdfDocument must immediately open the imported PDF", openedPdf)
        assertEquals(AttachmentType.PDF_DOCUMENT.name, openedPdf!!.type)
        assertEquals("Textbook.pdf (520 pages)", openedPdf.label)

        // Split View must coexist cleanly with an open PDF
        coordinator.toggleSplitView(defaultRefNoteId = note1.id)
        assertTrue("Split View must activate while PDF is open", coordinator.uiState.value.isSplitView)
        assertEquals(note1.id, coordinator.uiState.value.splitReferenceNoteId)
        assertEquals("Active PDF must stay open when toggling Split View", openedPdf.id, coordinator.uiState.value.activePdfAttachment?.id)

        // Closing and reopening PDF works cleanly
        coordinator.closePdfDocument()
        assertNull(coordinator.uiState.value.activePdfAttachment)
        coordinator.openPdfDocument(openedPdf)
        assertEquals(openedPdf.id, coordinator.uiState.value.activePdfAttachment?.id)

        // Switching to another note clears activePdfAttachment
        coordinator.selectNoteAsync(note1)
        assertNull("Switching notes must clear activePdfAttachment", coordinator.uiState.value.activePdfAttachment)
        assertEquals(note1.id, coordinator.uiState.value.activeNoteId)
        assertEquals(1, repo.getAttachmentsForNote(note2.id).count { it.type == AttachmentType.PDF_DOCUMENT.name })

        // 6. Independent Production Source Audit: Thread Safety, Zero UI Bitmap.recycle(), OOM-Safe Export, Wiring
        val rendererSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/pdf/PdfPageRendererEngine.kt").readText()
        assertTrue(
            "PdfPageRendererEngine must serialize PdfRenderer access with a coroutine Mutex",
            rendererSrc.contains("private val mutex = Mutex()") &&
                Regex("""mutex\.withLock""").findAll(rendererSrc).count() >= 5
        )
        val renderPageIdx = rendererSrc.indexOf("suspend fun renderPage(")
        val extractTextIdx = rendererSrc.indexOf("suspend fun extractPageText(")
        val closeIdx = rendererSrc.indexOf("override fun close()")
        assertTrue("renderPage, extractPageText, and close must exist", renderPageIdx >= 0 && extractTextIdx > renderPageIdx && closeIdx > extractTextIdx)
        val uiCacheSection = rendererSrc.substring(renderPageIdx, extractTextIdx) + rendererSrc.substring(closeIdx)
        assertFalse(
            "PdfPageRendererEngine must NEVER call Bitmap.recycle() on UI cache bitmaps (prevents Compose recycled-bitmap crash)",
            uiCacheSection.contains(".recycle()")
        )
        assertTrue(
            "PdfPageRendererEngine must guard native search behind Android 15 (VANILLA_ICE_CREAM)",
            rendererSrc.contains("Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM") &&
                rendererSrc.contains("page.searchText(trimmedQuery)")
        )

        val pdfEngineSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/pdf/PdfNoteEngine.kt").readText()
        assertTrue(
            "PdfNoteEngine.importPdfDocumentFile must stream to pdf_docs without upfront PNG rasterization",
            pdfEngineSrc.contains("fun importPdfDocumentFile(") &&
                pdfEngineSrc.contains("const val PDF_DOCS_DIR = \"pdf_docs\"")
        )
        assertTrue(
            "PdfNoteEngine.exportAnnotatedPdf must stream page-by-page and immediately recycle localBitmap in finally",
            pdfEngineSrc.contains("fun exportAnnotatedPdf(") &&
                Regex("""localBitmap\.recycle\(\)""").containsMatchIn(pdfEngineSrc) &&
                pdfEngineSrc.contains("drawNormalizedPdfStrokes(") &&
                pdfEngineSrc.contains("drawStickyNotesOnPdfPage(")
        )

        val annotatorScreenSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/PdfDocumentAnnotatorScreen.kt").readText()
        assertTrue(
            "PdfDocumentAnnotatorScreen must use virtualized LazyColumn and DisposableEffect cleanup closing engine",
            annotatorScreenSrc.contains("LazyColumn(") &&
                annotatorScreenSrc.contains("DisposableEffect(fileKey)") &&
                annotatorScreenSrc.contains("engine.close()") &&
                annotatorScreenSrc.contains("PdfAnnotationStore.saveAtomic(pdfFile, finalSnapshot)")
        )
        assertTrue(
            "PdfDocumentAnnotatorScreen must default to stylus-only palm rejection (allowFingerDraw = false) and support all 7 PdfMarkupTool modes",
            annotatorScreenSrc.contains("var allowFingerDraw by remember(fileKey) { mutableStateOf(false) }") &&
                PdfMarkupTool.entries.all { tool -> annotatorScreenSrc.contains("PdfMarkupTool.${tool.name}") }
        )

        val screenSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        assertTrue(
            "IdeaNotesScreen must host PdfDocumentAnnotatorPane inside activeEditorPane so Split View works seamlessly",
            Regex("""val activeEditorPane:[\s\S]{0,600}?PdfDocumentAnnotatorPane\(""").containsMatchIn(screenSrc) &&
                screenSrc.contains("AttachmentType.PDF_DOCUMENT.name")
        )

        val mainActivitySrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/MainActivity.kt").readText()
        assertTrue(
            "MainActivity must wire importPdfDocumentFile, exportAnnotatedPdf, and IdeaNotesScreen PDF callbacks",
            mainActivitySrc.contains("PdfNoteEngine.importPdfDocumentFile(this@MainActivity, uri)") &&
                mainActivitySrc.contains("PdfNoteEngine.exportAnnotatedPdf(") &&
                mainActivitySrc.contains("onOpenPdfDocument = { viewModel.openPdfDocument(it) }") &&
                mainActivitySrc.contains("onClosePdfDocument = { viewModel.closePdfDocument() }") &&
                mainActivitySrc.contains("onExportAnnotatedPdf = { file, annotations ->")
        )
    }

    // =========================================================================
    // UAT 39: v3.2.1 Full Screen Mode, PDF Region Snip, Copy/Paste PDF Text,
    //         and Direct Inline Typed Notes on PDF
    // =========================================================================
    @Test
    fun uat39_v321PdfFullScreenSnipCopyTextAndInlineNotesAudit() = runTest {
        fun resolveProjectRoot(): File {
            val direct = File("settings.gradle.kts")
            if (direct.exists()) return File(".").canonicalFile
            val parent = File("../settings.gradle.kts")
            if (parent.exists()) return File("..").canonicalFile
            error("Unable to locate project root (settings.gradle.kts) from ${File(".").absolutePath}")
        }

        val rootDir = resolveProjectRoot()

        // 1. Release invariants: applicationId, versionCode >= 54, versionName = 3.x.x, Room DB version = 4
        val appBuildGradle = File(rootDir, "app/build.gradle.kts").readText()
        assertTrue(
            "app/build.gradle.kts must set applicationId = \"com.ideanotes.pro\"",
            appBuildGradle.contains("applicationId = \"com.ideanotes.pro\"")
        )
        val vc39Match = Regex("""versionCode\s*=\s*(\d+)\b""").find(appBuildGradle)
        assertNotNull("app/build.gradle.kts must declare versionCode", vc39Match)
        assertTrue(
            "app/build.gradle.kts versionCode must be >= 54",
            vc39Match!!.groupValues[1].toInt() >= 54
        )
        assertTrue(
            "app/build.gradle.kts must declare versionName = 3.x.x",
            Regex("""versionName\s*=\s*"3\.\d+\.\d+"""").containsMatchIn(appBuildGradle)
        )
        val appDatabaseSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/data/AppDatabase.kt").readText()
        assertTrue(
            "AppDatabase must remain at version = 4 for seamless v3.2.0 -> v3.2.1 upgrades",
            Regex("""@Database\([\s\S]{0,120}?version\s*=\s*4\b""").containsMatchIn(appDatabaseSrc)
        )

        // 2. Full Screen Mode across MainActivity, IdeaNotesScreen, and PdfDocumentAnnotatorPane
        val mainActivitySrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/MainActivity.kt").readText()
        assertTrue(
            "MainActivity must manage rememberSaveable isFullScreen and immersive WindowInsetsCompat.Type.systemBars()",
            mainActivitySrc.contains("var isFullScreen by rememberSaveable { mutableStateOf(false) }") &&
                mainActivitySrc.contains("WindowCompat.getInsetsController(window, window.decorView)") &&
                mainActivitySrc.contains("WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE") &&
                mainActivitySrc.contains("insetsController.hide(WindowInsetsCompat.Type.systemBars())") &&
                mainActivitySrc.contains("insetsController.show(WindowInsetsCompat.Type.systemBars())") &&
                mainActivitySrc.contains("isFullScreen = isFullScreen") &&
                mainActivitySrc.contains("onToggleFullScreen = { isFullScreen = !isFullScreen }")
        )

        val screenSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        assertTrue(
            "IdeaNotesScreen must wire isFullScreen/onToggleFullScreen, hide chrome in full screen, and show Exit Full Screen pill for note editor",
            screenSrc.contains("isFullScreen: Boolean = false") &&
                screenSrc.contains("onToggleFullScreen: () -> Unit = {}") &&
                screenSrc.contains("visible = !isFullScreen && !isLockScreenMode && showSidebar && !state.isSplitView") &&
                screenSrc.contains("if (isFullScreen && state.activePdfAttachment == null)") &&
                screenSrc.contains("Icons.Default.FullscreenExit") &&
                Regex("""PdfDocumentAnnotatorPane\([\s\S]{0,400}?isFullScreen = isFullScreen[\s\S]{0,120}?onToggleFullScreen = onToggleFullScreen""")
                    .containsMatchIn(screenSrc)
        )

        val annotatorSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/PdfDocumentAnnotatorScreen.kt").readText()
        assertTrue(
            "PdfDocumentAnnotatorPane must support full screen chrome hiding and floating TopEnd Full-Screen pill with quick tools and exit button",
            annotatorSrc.contains("isFullScreen: Boolean = false") &&
                annotatorSrc.contains("onToggleFullScreen: () -> Unit = {}") &&
                annotatorSrc.contains("visible = !isFullScreen && showSidebar") &&
                annotatorSrc.contains("if (isFullScreen)") &&
                annotatorSrc.contains("Icons.Default.FullscreenExit")
        )

        // 3. SNIP_TO_NOTE region screenshot capture: pure-JVM math + renderer recycling + UI/Activity wiring
        assertTrue("PdfMarkupTool must include SNIP_TO_NOTE", PdfMarkupTool.entries.contains(PdfMarkupTool.SNIP_TO_NOTE))

        val normalCrop = PdfViewportCachePolicy.computeNormalizedCropRect(
            startNx = 0.25f, startNy = 0.10f, endNx = 0.75f, endNy = 0.60f,
            bitmapWidth = 1000, bitmapHeight = 2000
        )
        assertNotNull("Valid selection must produce crop rect", normalCrop)
        assertEquals(250, normalCrop!![0])
        assertEquals(200, normalCrop[1])
        assertEquals(500, normalCrop[2])
        assertEquals(1000, normalCrop[3])

        val reversedCrop = PdfViewportCachePolicy.computeNormalizedCropRect(
            startNx = 0.80f, startNy = 0.90f, endNx = 0.20f, endNy = 0.40f,
            bitmapWidth = 1000, bitmapHeight = 1000
        )
        assertNotNull("Reversed drag direction must normalize cleanly", reversedCrop)
        assertEquals(200, reversedCrop!![0])
        assertEquals(400, reversedCrop[1])
        assertEquals(600, reversedCrop[2])
        assertEquals(500, reversedCrop[3])

        val clampedCrop = PdfViewportCachePolicy.computeNormalizedCropRect(
            startNx = -0.2f, startNy = -0.1f, endNx = 1.4f, endNy = 1.2f,
            bitmapWidth = 800, bitmapHeight = 600
        )
        assertNotNull("Out-of-bounds normalized coordinates must clamp cleanly", clampedCrop)
        assertEquals(0, clampedCrop!![0])
        assertEquals(0, clampedCrop[1])
        assertEquals(800, clampedCrop[2])
        assertEquals(600, clampedCrop[3])

        assertNull(
            "Selections smaller than minEdgePx must return null",
            PdfViewportCachePolicy.computeNormalizedCropRect(0.50f, 0.50f, 0.505f, 0.505f, 1000, 1000)
        )
        assertNull(
            "Non-finite coordinates must return null",
            PdfViewportCachePolicy.computeNormalizedCropRect(Float.NaN, 0.1f, 0.5f, 0.5f, 1000, 1000)
        )
        assertNull(
            "Non-positive bitmap dimensions must return null",
            PdfViewportCachePolicy.computeNormalizedCropRect(0.1f, 0.1f, 0.5f, 0.5f, 0, 1000)
        )

        val rendererSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/pdf/PdfPageRendererEngine.kt").readText()
        assertTrue(
            "PdfPageRendererEngine.captureRegionScreenshot must use computeNormalizedCropRect and recycle local temporary bitmaps in finally",
            rendererSrc.contains("suspend fun captureRegionScreenshot(") &&
                rendererSrc.contains("PdfViewportCachePolicy.computeNormalizedCropRect(") &&
                Regex("""finally\s*\{[\s\S]{0,260}?croppedBitmap\.recycle\(\)[\s\S]{0,160}?fullBitmap\.recycle\(\)""")
                    .containsMatchIn(rendererSrc)
        )
        assertTrue(
            "MainActivity must wire onSnipPdfRegionToNote to AttachmentType.IMAGE",
            Regex("""onSnipPdfRegionToNote\s*=\s*\{[\s\S]{0,180}?viewModel\.addAttachment\(AttachmentType\.IMAGE""")
                .containsMatchIn(mainActivitySrc) &&
                screenSrc.contains("onSnipRegionToNote = onSnipPdfRegionToNote") &&
                annotatorSrc.contains("engine.captureRegionScreenshot(")
        )

        // 4. Copy & Paste PDF Text: API 35+ page.textContents, SelectionContainer + LocalClipboardManager, appendToBody
        assertTrue(
            "PdfPageRendererEngine.extractPageText must guard behind API 35 (VANILLA_ICE_CREAM) and read page.textContents",
            rendererSrc.contains("suspend fun extractPageText(pageIndex: Int): String") &&
                Regex("""suspend fun extractPageText\([\s\S]{0,400}?VANILLA_ICE_CREAM[\s\S]{0,600}?page\.textContents""")
                    .containsMatchIn(rendererSrc)
        )
        assertTrue(
            "PdfDocumentAnnotatorScreen must provide SelectionContainer, LocalClipboardManager copy, and Paste to Note action",
            annotatorSrc.contains("val clipboardManager = LocalClipboardManager.current") &&
                annotatorSrc.contains("SelectionContainer {") &&
                annotatorSrc.contains("clipboardManager.setText(AnnotatedString(extractedPageText))") &&
                annotatorSrc.contains("onInsertTextToNote(extractedPageText.trim(), pageTextDialogPage + 1)") &&
                annotatorSrc.contains("engine.extractPageText(")
        )
        assertTrue(
            "MainActivity must wire onInsertPdfTextToNote to viewModel.appendToBody",
            Regex("""onInsertPdfTextToNote\s*=\s*\{[\s\S]{0,180}?viewModel\.appendToBody\(""")
                .containsMatchIn(mainActivitySrc) &&
                screenSrc.contains("onInsertTextToNote = onInsertPdfTextToNote")
        )

        // 5. Direct Inline Typed Notes on PDF: TEXT_NOTE, isInlineBox, PdfAnnotationStore persistence, UI Surface, PDF export
        assertTrue("PdfMarkupTool must include TEXT_NOTE", PdfMarkupTool.entries.contains(PdfMarkupTool.TEXT_NOTE))

        val inlineEngine = PdfPageAnnotationEngine()
        val inlineNote = PdfStickyNote(
            id = "inline-1",
            pageIndex = 3,
            nx = 0.15f,
            ny = 0.42f,
            text = "Key formula: E = mc^2",
            colorArgb = 0xFFE3F2FDL,
            isInlineBox = true,
            widthNorm = 0.36f,
            fontSizeSp = 16f
        )
        val pinNote = PdfStickyNote(
            id = "pin-1",
            pageIndex = 3,
            nx = 0.70f,
            ny = 0.20f,
            text = "Check appendix",
            isInlineBox = false
        )
        inlineEngine.addOrUpdateStickyNote(inlineNote)
        inlineEngine.addOrUpdateStickyNote(pinNote)
        assertEquals(2, inlineEngine.stickyNotesForPage(3).size)

        val encodedInlineJson = PdfAnnotationStore.encodeJson(inlineEngine.snapshot())
        assertTrue("Encoded JSON must persist isInlineBox, widthNorm, and fontSizeSp",
            encodedInlineJson.contains("\"isInlineBox\":true") &&
                encodedInlineJson.contains("\"widthNorm\"") &&
                encodedInlineJson.contains("\"fontSizeSp\"")
        )
        val decodedInline = PdfAnnotationStore.decodeJson(encodedInlineJson)
        val restoredInline = decodedInline.stickyNotesByPage[3]?.first { it.id == "inline-1" }
        assertNotNull("Inline typed note must survive JSON round-trip", restoredInline)
        assertTrue(restoredInline!!.isInlineBox)
        assertEquals(0.36f, restoredInline.widthNorm, 0.001f)
        assertEquals(16f, restoredInline.fontSizeSp, 0.001f)
        assertEquals(0xFFE3F2FDL, restoredInline.colorArgb)
        assertEquals("Key formula: E = mc^2", restoredInline.text)

        // Backward compatibility: v3.2.0 sticky note JSON without inline fields defaults safely
        val legacyJson = """{"version":1,"lastOpenedPage":0,"stickyNotesByPage":{"0":[{"id":"legacy-1","pageIndex":0,"nx":0.2,"ny":0.3,"text":"Legacy pin"}]}}"""
        val decodedLegacy = PdfAnnotationStore.decodeJson(legacyJson).stickyNotesByPage[0]?.single()
        assertNotNull(decodedLegacy)
        assertFalse("Legacy sticky notes must default isInlineBox = false", decodedLegacy!!.isInlineBox)
        assertEquals(0.28f, decodedLegacy.widthNorm, 0.001f)
        assertEquals(13f, decodedLegacy.fontSizeSp, 0.001f)

        // Clamping out-of-range widthNorm and fontSizeSp on decode
        val clampedJson = """{"version":1,"lastOpenedPage":0,"stickyNotesByPage":{"0":[{"id":"clamp-1","pageIndex":0,"nx":0.2,"ny":0.3,"text":"Clamped","isInlineBox":true,"widthNorm":5.0,"fontSizeSp":99.0}]}}"""
        val decodedClamped = PdfAnnotationStore.decodeJson(clampedJson).stickyNotesByPage[0]?.single()
        assertNotNull(decodedClamped)
        assertEquals(0.90f, decodedClamped!!.widthNorm, 0.001f)
        assertEquals(32f, decodedClamped.fontSizeSp, 0.001f)

        assertTrue(
            "PdfDocumentAnnotatorScreen must render visible inline Surface box when note.isInlineBox is true",
            Regex("""if \(note\.isInlineBox\)\s*\{[\s\S]{0,800}?Surface\([\s\S]{0,800}?Text\([\s\S]{0,160}?text = note\.text""")
                .containsMatchIn(annotatorSrc)
        )

        val pdfEngineSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/pdf/PdfNoteEngine.kt").readText()
        assertTrue(
            "PdfNoteEngine.exportAnnotatedPdf / drawStickyNotesOnPdfPage must render inline box notes directly onto exported PDF pages",
            pdfEngineSrc.contains("drawStickyNotesOnPdfPage(") &&
                Regex("""if \(note\.isInlineBox\)\s*\{[\s\S]{0,2400}?canvas\.drawRoundRect\([\s\S]{0,600}?canvas\.drawText\(""")
                    .containsMatchIn(pdfEngineSrc)
        )
    }

    // =========================================================================
    // UAT 40: v3.5.0 Zero-API-Key Side-by-Side Web AI Side Sheet, Clipboard
    //         Reply Bridge, PDF Ask-AI & Declutter Audit
    // =========================================================================
    @Test
    fun uat40_v350ZeroApiKeyWebAiSideSheetAndDeclutterAudit() {
        fun resolveProjectRoot(): File {
            val direct = File("settings.gradle.kts")
            if (direct.exists()) return File(".").canonicalFile
            val parent = File("../settings.gradle.kts")
            if (parent.exists()) return File("..").canonicalFile
            error("Unable to locate project root (settings.gradle.kts) from ${File(".").absolutePath}")
        }

        val rootDir = resolveProjectRoot()

        // 1. Release invariants: applicationId = "com.ideanotes.pro", versionCode = 82, versionName = "3.9.15", Room DB version = 4
        val appBuildGradle = File(rootDir, "app/build.gradle.kts").readText()
        assertTrue(
            "app/build.gradle.kts must set applicationId = \"com.ideanotes.pro\"",
            appBuildGradle.contains("applicationId = \"com.ideanotes.pro\"")
        )
        assertTrue(
            "app/build.gradle.kts must declare versionCode = 82",
            Regex("""versionCode\s*=\s*82\b""").containsMatchIn(appBuildGradle)
        )
        assertTrue(
            "app/build.gradle.kts must declare versionName = \"3.9.15\"",
            Regex("""versionName\s*=\s*"3\.9\.15"""").containsMatchIn(appBuildGradle)
        )
        val appDatabaseSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/data/AppDatabase.kt").readText()
        assertTrue(
            "AppDatabase must remain at version = 4 for seamless upgrades from versions 3.2.2 through 3.4.0 to 3.9.15",
            Regex("""@Database\([\s\S]{0,120}?version\s*=\s*4\b""").containsMatchIn(appDatabaseSrc)
        )

        // 2. WebAiService & WebAiSideSheetPolicy functional audit (all 4 providers, width clamping, prompt builders)
        assertEquals(4, WebAiService.entries.size)
        assertEquals(
            listOf(WebAiService.GEMINI, WebAiService.CHATGPT, WebAiService.CLAUDE, WebAiService.PERPLEXITY),
            WebAiService.entries
        )
        assertEquals("https://gemini.google.com/app", WebAiService.GEMINI.url)
        assertEquals("https://chatgpt.com/", WebAiService.CHATGPT.url)
        assertEquals("https://claude.ai/new", WebAiService.CLAUDE.url)
        assertEquals("https://www.perplexity.ai/", WebAiService.PERPLEXITY.url)
        assertEquals(WebAiService.CLAUDE, WebAiService.fromName("claude"))
        assertEquals(WebAiService.GEMINI, WebAiService.fromName("Google Gemini"))
        assertEquals(WebAiService.PERPLEXITY, WebAiService.fromName("PERPLEXITY"))
        assertEquals(WebAiService.GEMINI, WebAiService.fromName(null))
        assertEquals(WebAiService.GEMINI, WebAiService.fromName("unknown-service"))

        assertEquals(540, WebAiSideSheetPolicy.computeSideSheetWidthPx(0))
        assertEquals(540, WebAiSideSheetPolicy.computeSideSheetWidthPx(-100))
        assertEquals(1152, WebAiSideSheetPolicy.computeSideSheetWidthPx(2560)) // 2560 * 0.45
        assertEquals(360, WebAiSideSheetPolicy.computeSideSheetWidthPx(600, 0.33f)) // min 360px
        assertEquals(320, WebAiSideSheetPolicy.computeSideSheetWidthPx(320, 0.45f)) // capped at screenWidthPx
        assertEquals(1400, WebAiSideSheetPolicy.computeSideSheetWidthPx(2000, 0.95f)) // clamped to 0.70f

        assertEquals("", WebAiSideSheetPolicy.buildPdfPromptClipboardPayload("Book.pdf", 3, "   "))
        val pdfPayload = WebAiSideSheetPolicy.buildPdfPromptClipboardPayload("Book.pdf", 3, "Theorem 1: A = B")
        assertTrue(pdfPayload.contains("From PDF \"Book.pdf\" (Page 3):"))
        assertTrue(pdfPayload.contains("Theorem 1: A = B"))
        val truncatedPdf = WebAiSideSheetPolicy.buildPdfPromptClipboardPayload("Book.pdf", 4, "X".repeat(50), maxChars = 10)
        assertTrue(truncatedPdf.contains("XXXXXXXXXX\n...[truncated]"))

        val notePayload = WebAiSideSheetPolicy.buildNotePromptClipboardPayload("  ", "Body text")
        assertEquals("From note \"Untitled\":\n\nBody text", notePayload)
        val truncatedNote = WebAiSideSheetPolicy.buildNotePromptClipboardPayload("My Note", "Y".repeat(40), maxChars = 12)
        assertTrue(truncatedNote.contains("From note \"My Note\":\n\nYYYYYYYYYYYY\n...[truncated]"))

        // 3. WebAiSideSheetLauncher audit: Custom Tabs Side Sheet intent with live CustomTabsSession + null-binder fallback,
        //    width/breakpoint/position extras, Chrome package discovery + default-browser fallback
        assertFalse(
            "copyPromptToClipboard must reject blank text safely",
            WebAiSideSheetLauncher.copyPromptToClipboard(ContextWrapper(null), "Test", "   ")
        )
        val launcherSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ai/WebAiSideSheetLauncher.kt").readText()
        assertTrue(
            "WebAiSideSheetLauncher must build ACTION_VIEW Custom Tabs Side Sheet intent using CustomTabsSession when available with null-binder fallback",
            launcherSrc.contains("CustomTabsIntent.Builder(session).build().intent") &&
                launcherSrc.contains("Intent(Intent.ACTION_VIEW, Uri.parse(service.url))") &&
                launcherSrc.contains("putBinder(WebAiSideSheetPolicy.EXTRA_SESSION, null)") &&
                launcherSrc.contains("fallback.putExtras(sessionBundle)")
        )
        assertTrue(
            "WebAiSideSheetLauncher must attach side-sheet width, breakpoint, maximization, decoration, and position extras",
            launcherSrc.contains("WebAiSideSheetPolicy.EXTRA_INITIAL_ACTIVITY_WIDTH_PX") &&
                launcherSrc.contains("WebAiSideSheetPolicy.computeSideSheetWidthPx(screenWidthPx)") &&
                launcherSrc.contains("WebAiSideSheetPolicy.EXTRA_SIDE_SHEET_BREAKPOINT_DP") &&
                launcherSrc.contains("WebAiSideSheetPolicy.EXTRA_SIDE_SHEET_ENABLE_MAXIMIZATION") &&
                launcherSrc.contains("WebAiSideSheetPolicy.EXTRA_SIDE_SHEET_DECORATION_TYPE") &&
                launcherSrc.contains("WebAiSideSheetPolicy.EXTRA_SIDE_SHEET_POSITION") &&
                launcherSrc.contains("WebAiSideSheetPolicy.SIDE_SHEET_POSITION_END")
        )
        assertTrue(
            "WebAiSideSheetLauncher must discover installed Chrome/Chromium packages and fall back to default browser",
            launcherSrc.contains("CHROME_PACKAGES") &&
                launcherSrc.contains("\"com.android.chrome\"") &&
                launcherSrc.contains("findInstalledChromePackage(context.packageManager)") &&
                Regex("""val fallbackIntent = buildSideSheetIntent\([\s\S]{0,260}?preferredPackage = null""")
                    .containsMatchIn(launcherSrc)
        )

        // 4. PdfDocumentAnnotatorPane audit: 1-tap Ask Gemini in top bar + Full Screen pill,
        //    and floating "Paste AI Reply onto Page" inline note insertion
        val annotatorSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/PdfDocumentAnnotatorScreen.kt").readText()
        assertTrue(
            "PdfDocumentAnnotatorPane must wire askWebAiCurrentPage using engine.extractPageText",
            annotatorSrc.contains("val askWebAiCurrentPage: () -> Unit =") &&
                annotatorSrc.contains("engine.extractPageText(targetPage)") &&
                annotatorSrc.contains("onAskWebAiWithPage(displayName, targetPage + 1, pageText)")
        )
        assertTrue(
            "PdfDocumentAnnotatorPane top bar must include 1-tap Ask Web AI button",
            Regex("""FilledTonalButton\([\s\S]{0,160}?onClick = askWebAiCurrentPage[\s\S]{0,600}?text = "Ask \$\{selectedWebAi\.shortLabel\}"""")
                .containsMatchIn(annotatorSrc)
        )
        assertTrue(
            "PdfDocumentAnnotatorPane Full Screen pill must include 1-tap Ask Web AI IconButton",
            Regex("""if \(isFullScreen\)\s*\{\s*Surface\([\s\S]{0,5000}?IconButton\([\s\S]{0,160}?onClick = askWebAiCurrentPage[\s\S]{0,300}?Icons\.Default\.AutoAwesome""")
                .containsMatchIn(annotatorSrc)
        )
        assertTrue(
            "PdfDocumentAnnotatorPane must show floating 'Paste AI Reply onto Page' chip inserting inline PdfStickyNote",
            annotatorSrc.contains("if (!pendingClipboardAiReply.isNullOrBlank())") &&
                annotatorSrc.contains("text = \"Paste AI Reply onto Page \${currentPage + 1}\"") &&
                Regex("""val aiNote = PdfStickyNote\([\s\S]{0,360}?isInlineBox = true[\s\S]{0,240}?annotationEngine\.addOrUpdateStickyNote\(aiNote\)[\s\S]{0,200}?onConsumeClipboardAiReplyAsPdfNote\(\)""")
                    .containsMatchIn(annotatorSrc)
        )

        // 5. AiAssistantPanel audit: leads with "Side-by-Side Web AI (No API Key)" supporting all 4 providers
        val aiPanelSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/AiAssistantPanel.kt").readText()
        val webAiCardIdx = aiPanelSrc.indexOf("Side-by-Side Web AI (No API Key)")
        val quickActionsIdx = aiPanelSrc.indexOf("AiPanelLayoutPolicy.shouldShowQuickActions")
        assertTrue(
            "AiAssistantPanel must lead with 'Side-by-Side Web AI (No API Key)' ahead of quick actions",
            webAiCardIdx > 0 && quickActionsIdx > webAiCardIdx
        )
        assertTrue(
            "AiAssistantPanel Web AI card must list all WebAiService.entries and offer both launch modes",
            aiPanelSrc.contains("WebAiService.entries.forEach") &&
                aiPanelSrc.contains("onLaunchWebAiSideSheet(selectedWebAi, false)") &&
                aiPanelSrc.contains("onLaunchWebAiSideSheet(selectedWebAi, true)") &&
                aiPanelSrc.contains("Open \${selectedWebAi.shortLabel} Side-by-Side") &&
                aiPanelSrc.contains("Copy Note & Open \${selectedWebAi.shortLabel}")
        )

        // 6. IdeaNotesScreen & AttachmentComponents audit: 1-tap header Web AI button, floating Apply AI Reply bar
        //    (Append / New Note / Replace with AlertDialog confirmation / Dismiss), PDF top banner chip remove button,
        //    and InlineNoteAttachments filtering duplicate AttachmentType.PDF_DOCUMENT cards
        val screenSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        assertTrue(
            "IdeaNotesScreen must provide 1-tap Web AI header button calling onLaunchWebAiSideSheet(selectedWebAi, true)",
            Regex("""onLaunchWebAiSideSheet\(selectedWebAi, true\)""").findAll(screenSrc).count() >= 2 &&
                screenSrc.contains("contentDescription = \"Open Web AI Side Sheet\"")
        )
        assertTrue(
            "IdeaNotesScreen must show floating Apply AI Reply bar with Append, New Note, Replace (AlertDialog), and Dismiss",
            screenSrc.contains("if (!pendingAiReply.isNullOrBlank())") &&
                screenSrc.contains("onClick = onApplyAiReplyAppend") &&
                screenSrc.contains("Text(\"Append\"") &&
                screenSrc.contains("onClick = onApplyAiReplyNewNote") &&
                screenSrc.contains("Text(\"New Note\"") &&
                screenSrc.contains("onClick = { showReplaceAiReplyConfirm = true }") &&
                screenSrc.contains("Text(\"Replace\"") &&
                screenSrc.contains("onClick = onDismissAiReply") &&
                Regex("""if \(showReplaceAiReplyConfirm && !pendingAiReply\.isNullOrBlank\(\)\)\s*\{\s*AlertDialog\([\s\S]{0,600}?onApplyAiReplyReplace\(\)""")
                    .containsMatchIn(screenSrc)
        )
        assertTrue(
            "The PDF close button must request confirmation for its attachment, never remove on tap",
            Regex("""AssistChip\([\s\S]{0,1000}?text = "PDF: \$\{att\.label\}"[\s\S]{0,600}?trailingIcon\s*=\s*\{\s*IconButton\(\s*onClick = \{ pendingPdfRemoval = att\.id \}[\s\S]{0,400}?Icons\.Default\.Close""")
                .containsMatchIn(screenSrc)
        )
        assertTrue(
            "Only confirmation for the matching attachment on the current note may remove the PDF",
            Regex("""pendingPdfRemoval\?\.let \{ id ->\s*attachments\.firstOrNull \{ it\.id == id && it\.noteId == state\.activeNoteId \}\?\.let \{ pdf ->\s*ConfirmRemoval\([\s\S]{0,300}?"Remove", \{ pendingPdfRemoval = null \}\s*\) \{\s*pendingPdfRemoval = null\s*viewModel\.removeAttachment\(pdf\)""")
                .containsMatchIn(screenSrc)
        )
        val attachmentComponentsSrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/ui/AttachmentComponents.kt").readText()
        assertTrue(
            "InlineNoteAttachments must filter out duplicate AttachmentType.PDF_DOCUMENT cards",
            Regex("""fun InlineNoteAttachments\([\s\S]{0,900}?type != AttachmentType\.PDF_DOCUMENT""")
                .containsMatchIn(attachmentComponentsSrc)
        )

        // 7. MainActivity audit: ON_RESUME clipboard watcher ignores lastSentAiClipboardText & lastDismissedClipboardText
        val mainActivitySrc = File(rootDir, "app/src/main/java/com/ideanotes/pro/MainActivity.kt").readText()
        assertTrue(
            "MainActivity ON_RESUME clipboard watcher must check awaitingWebAiReturn and ignore lastSentAiClipboardText and lastDismissedClipboardText",
            mainActivitySrc.contains("event == Lifecycle.Event.ON_RESUME && awaitingWebAiReturn") &&
                mainActivitySrc.contains("window.decorView.post") &&
                mainActivitySrc.contains("clipText != lastSentAiClipboardText") &&
                mainActivitySrc.contains("clipText != lastDismissedClipboardText") &&
                mainActivitySrc.contains("pendingAiReply = clipText") &&
                mainActivitySrc.contains("webAiReturn.resume(System.currentTimeMillis())") &&
                mainActivitySrc.contains("webAiReturn.consume(trip)") &&
                mainActivitySrc.contains("trip.accepts(description.timestamp") &&
                mainActivitySrc.contains("webAiReturn.cancel()")
        )
    }
}
