package com.ideanotes.pro.audit.e2e

import android.content.SharedPreferences
import com.ideanotes.pro.cloud.AesGcmApiKeyCipher
import com.ideanotes.pro.data.AttachmentEntity
import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.data.NoteRepository
import com.ideanotes.pro.data.NoteSummary
import javax.crypto.KeyGenerator
import kotlinx.coroutines.flow.first
import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.ai.CloudAiDispatcher
import com.ideanotes.pro.ai.GeminiAssistantClient
import com.ideanotes.pro.ai.LocalLlmCatalog
import com.ideanotes.pro.ai.LocalLlmPromptFormatter
import com.ideanotes.pro.ai.WebSearchContextBuilder
import com.ideanotes.pro.ai.MissingApiKeyException
import com.ideanotes.pro.ai.OpenAiCompatibleAssistantClient
import com.ideanotes.pro.ai.RoutingAiAssistantClient
import com.ideanotes.pro.ai.WebSearchResult
import com.ideanotes.pro.ai.WebSearchService
import com.ideanotes.pro.cloud.AiBackendMode
import com.ideanotes.pro.cloud.AppSettings
import com.ideanotes.pro.cloud.AppSettingsProvider
import com.ideanotes.pro.cloud.AppSettingsStore
import com.ideanotes.pro.cloud.CloudAiProvider
import com.ideanotes.pro.cloud.DEFAULT_GEMINI_MODEL
import com.ideanotes.pro.cloud.BackupCodec
import com.ideanotes.pro.cloud.BackupCodecException
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.data.CanvasTableData
import com.ideanotes.pro.data.CanvasTableGeometry
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.data.PageTransferHelper
import com.ideanotes.pro.data.PaperTemplate
import com.ideanotes.pro.extensions.CoreExtensionId
import com.ideanotes.pro.extensions.ExtensionPackCodec
import com.ideanotes.pro.extensions.FlashcardEngine
import com.ideanotes.pro.extensions.RecallRating
import com.ideanotes.pro.extensions.CustomTemplateExtension
import com.ideanotes.pro.extensions.Sm2ProgressCodec
import com.ideanotes.pro.extensions.Sm2State
import com.ideanotes.pro.extensions.TemplateEngine
import com.ideanotes.pro.ink.CommittedInkBitmapCache
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.PaperViewportCuller
import com.ideanotes.pro.ink.StylusMotionPredictor
import com.ideanotes.pro.ink.VariablePressureNib
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.LassoSelectionHelper
import com.ideanotes.pro.ink.PenGestureDetector
import com.ideanotes.pro.ink.StrokeJsonCodec
import com.ideanotes.pro.ink.StylusDoubleTapDetector
import com.ideanotes.pro.ink.StylusHardwareAction
import com.ideanotes.pro.ink.StylusShortcutRouter
import com.ideanotes.pro.ink.TapEvaluationOutcome
import com.ideanotes.pro.knowledge.GraphEdge
import com.ideanotes.pro.knowledge.ForceGraphLayoutEngine
import com.ideanotes.pro.knowledge.KnowledgeGraphEngine
import com.ideanotes.pro.math.MathExpressionEvaluator
import com.ideanotes.pro.media.AudioNoteRecorder
import com.ideanotes.pro.media.AudioPlaybackState
import com.ideanotes.pro.media.AudioRecorderStatus
import com.ideanotes.pro.media.CropRect
import com.ideanotes.pro.pdf.PdfNoteEngine
import com.ideanotes.pro.media.ImageTransformHelper
import com.ideanotes.pro.media.UrlValidator
import com.ideanotes.pro.ui.AiPanelLayoutPolicy
import com.ideanotes.pro.ui.CanvasZoomHelper
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.ideanotes.pro.ui.EInkColorScheme
import com.ideanotes.pro.ui.EInkDisplayState
import com.ideanotes.pro.ui.EInkPalette
import com.ideanotes.pro.ui.ObsidianDarkColorScheme
import com.ideanotes.pro.ui.PaperLightColorScheme
import com.ideanotes.pro.ui.eInkColorSchemeFor
import com.ideanotes.pro.ui.EInkTone
import com.ideanotes.pro.ui.ImageCardInteractionHelper
import com.ideanotes.pro.ui.NotesCoordinator
import com.ideanotes.pro.ui.ObsidianDarkPalette
import com.ideanotes.pro.ui.PomodoroMode
import com.ideanotes.pro.ui.PomodoroStateMachine
import com.ideanotes.pro.ui.PomodoroUiState
import com.ideanotes.pro.ui.TextFormattingHelper
import com.ideanotes.pro.ui.WorkspaceDisplayPrefs
import com.ideanotes.pro.ui.WorkspaceErgonomicsPolicy
import com.ideanotes.pro.ui.formatCountdown
import com.ideanotes.pro.voice.VoiceDictationHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Dedicated End-to-End (E2E) User Journey Test Suite for IdeaNotes Pro v2.9.0.
 *
 * Exercises 12 complete multi-step user workflows spanning the full application stack:
 * NotesCoordinator, InMemoryNoteRepository, InkEngine, StylusDoubleTapDetector,
 * PenGestureDetector, HandDrawnTableDetector, CanvasTableModel, PageTransferHelper,
 * LassoSelectionHelper, RoutingAiAssistantClient, KnowledgeGraphEngine, TemplateEngine,
 * FlashcardEngine (SM-2), MathExpressionEvaluator, VoiceDictationHelper,
 * TextFormattingHelper, BackupCodec, UrlValidator, EInkPalette/EInkTone,
 * CanvasZoomHelper, ImageCardInteractionHelper, and PomodoroMode.
 */
class IdeaNotesProEndToEndTest {

    companion object {
        private const val INK_BLACK = 0xFF1A1C1EL
        private const val HIGHLIGHT_YELLOW = 0x80FFEB3BL
        private const val DENSITY = 2.0f
        private const val PAGE_STRIDE_PX = 884f * DENSITY // 1768 px per page
        private const val FIRST_TAP_NEAR_INK_PADDING_PX = 36f
    }

    private data class PenDispatchOutcome(
        val tapOutcome: TapEvaluationOutcome,
        val strokeCommitted: Boolean,
        val conversionTriggered: Boolean,
        val conversionResult: Result<String>? = null
    )

    private class ScriptedRecognizer(
        private val recognizeHandler: (strokes: List<InkStroke>) -> Result<String>
    ) : HandwritingRecognitionService {
        override val languageTag: String = "en-US"
        val calls = mutableListOf<List<InkStroke>>()

        override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)

        override suspend fun recognize(strokes: List<InkStroke>): Result<String> {
            calls.add(strokes)
            return recognizeHandler(strokes)
        }
    }

    private class StubAiService(
        private val askHandler: (title: String, body: String, prompt: String) -> Result<String> =
            { _, _, _ -> Result.success("AI ok") },
        private val polishHandler: ((rawOcr: String, isMarkdownTable: Boolean) -> Result<String>)? = null
    ) : AiAssistantService {
        var askCalls = 0
        var polishCalls = 0

        override suspend fun askAboutNote(
            noteTitle: String,
            noteBody: String,
            userPrompt: String
        ): Result<String> {
            askCalls++
            return askHandler(noteTitle, noteBody, userPrompt)
        }

        override suspend fun polishHandwriting(
            rawOcrText: String,
            isMarkdownTable: Boolean
        ): Result<String> {
            polishCalls++
            return polishHandler?.invoke(rawOcrText, isMarkdownTable)
                ?: super.polishHandwriting(rawOcrText, isMarkdownTable)
        }
    }

    private fun makeStroke(
        pts: List<Pair<Float, Float>>,
        startTimeMs: Long = 1000L,
        stepMs: Long = 10L,
        colorArgb: Long = INK_BLACK,
        strokeWidth: Float = 4f,
        isHighlighter: Boolean = false,
        isShape: Boolean = false,
        isDrawing: Boolean = false
    ): InkStroke = InkStroke(
        colorArgb = colorArgb,
        strokeWidth = strokeWidth,
        isHighlighter = isHighlighter,
        points = pts.mapIndexed { idx, (x, y) ->
            InkPoint(x = x, y = y, timestamp = startTimeMs + idx * stepMs, pressure = 0.65f)
        },
        isShape = isShape,
        isDrawing = isDrawing
    )

    private fun lineStroke(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        startTimeMs: Long
    ): InkStroke = makeStroke(
        pts = listOf(
            x1 to y1,
            ((x1 + x2) * 0.5f) to ((y1 + y2) * 0.5f),
            x2 to y2
        ),
        startTimeMs = startTimeMs
    )

    private fun wordStroke(
        cx: Float,
        cy: Float,
        startTimeMs: Long = 1000L,
        colorArgb: Long = INK_BLACK,
        isHighlighter: Boolean = false,
        isDrawing: Boolean = false
    ): InkStroke = makeStroke(
        pts = listOf(
            (cx - 14f) to (cy - 6f),
            cx to (cy + 6f),
            (cx + 14f) to (cy - 6f)
        ),
        startTimeMs = startTimeMs,
        colorArgb = colorArgb,
        isHighlighter = isHighlighter,
        isDrawing = isDrawing
    )

    private fun rectLassoPolygon(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float
    ): List<InkPoint> = listOf(
        InkPoint(left, top, 100L),
        InkPoint(right, top, 110L),
        InkPoint(right, bottom, 120L),
        InkPoint(left, bottom, 130L),
        InkPoint(left, top, 140L)
    )

    private fun maxTravelFromDown(stroke: InkStroke): Float {
        val down = stroke.points.first()
        var maxDist = 0f
        for (pt in stroke.points) {
            val d = hypot(pt.x - down.x, pt.y - down.y)
            if (d > maxDist) maxDist = d
        }
        return maxDist
    }

    private fun hasPendingHandwriting(strokes: List<InkStroke>): Boolean =
        strokes.any { s ->
            !s.isHighlighter && !s.isShape && !s.isDrawing && s.points.size >= 2 &&
                (s.boundingBox()?.let { it.width >= 6f || it.height >= 6f } == true)
        }

    /**
     * Mirrors UnifiedNoteCanvas.kt's ACTION_UP dispatch for Pen mode.
     */
    private suspend fun dispatchPenActionUp(
        detector: StylusDoubleTapDetector,
        coordinator: NotesCoordinator,
        stroke: InkStroke,
        density: Float = DENSITY
    ): PenDispatchOutcome {
        val currentStrokes = coordinator.uiState.value.strokes
        val down = stroke.points.first()
        val up = stroke.points.last()
        val maxTravel = maxTravelFromDown(stroke)

        val outcome = detector.evaluateStroke(
            stroke = stroke,
            downX = down.x,
            downY = down.y,
            downTimeMs = down.timestamp,
            upTimeMs = up.timestamp,
            maxTravelPx = maxTravel,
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
                PenDispatchOutcome(
                    tapOutcome = outcome,
                    strokeCommitted = false,
                    conversionTriggered = true,
                    conversionResult = res
                )
            }

            TapEvaluationOutcome.FIRST_TAP -> {
                val nearInk = currentStrokes.any { existing ->
                    !existing.isHighlighter && !existing.isShape && !existing.isDrawing &&
                        (existing.boundingBox()?.intersectsPoint(
                            down.x,
                            down.y,
                            padding = FIRST_TAP_NEAR_INK_PADDING_PX
                        ) == true)
                }
                if (nearInk) {
                    coordinator.addStroke(stroke)
                }
                PenDispatchOutcome(
                    tapOutcome = outcome,
                    strokeCommitted = nearInk,
                    conversionTriggered = false
                )
            }

            TapEvaluationOutcome.STROKE -> {
                val isOrphanTapDot = maxTravel < 6f && currentStrokes.none { existing ->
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
                PenDispatchOutcome(
                    tapOutcome = outcome,
                    strokeCommitted = !isOrphanTapDot,
                    conversionTriggered = false
                )
            }
        }
    }

    private fun strokesCenter(strokes: List<InkStroke>): Pair<Float, Float> {
        val minX = strokes.mapNotNull { it.boundingBox()?.minX }.minOrNull() ?: 0f
        val maxX = strokes.mapNotNull { it.boundingBox()?.maxX }.maxOrNull() ?: 0f
        val minY = strokes.mapNotNull { it.boundingBox()?.minY }.minOrNull() ?: 0f
        val maxY = strokes.mapNotNull { it.boundingBox()?.maxY }.maxOrNull() ?: 0f
        return ((minX + maxX) * 0.5f) to ((minY + maxY) * 0.5f)
    }

    // =========================================================================
    // E2E JOURNEY 1: Student Study Session (Stylus + Interactive Table + Local AI + Flashcards)
    // =========================================================================

    @Test
    fun e2eJourney1_studentStudySession_templateHandDrawnTableIDotLocalAiPolishAndSm2Flashcards() = runTest {
        val repo = InMemoryNoteRepository()

        val recognizer = ScriptedRecognizer { strokes ->
            val (cx, cy) = strokesCenter(strokes)
            val letterStrokes = strokes.count { s ->
                val b = s.boundingBox()
                b != null && (b.width >= 6f || b.height >= 6f)
            }
            val dotStrokes = strokes.count { s ->
                val b = s.boundingBox()
                b != null && b.width < 6f && b.height < 6f
            }
            val text = when {
                // Header row of 2x2 table (y in [100..240))
                cy < 240f && cx < 350f -> "Organelle"
                cy < 240f && cx >= 350f -> "Function"
                // Cell (1, 1): x in [350..600], y in [240..380]
                cx >= 350f && letterStrokes >= 5 && dotStrokes >= 1 -> "this"
                cx >= 350f && letterStrokes == 4 && dotStrokes >= 1 -> "thi"
                // Cell (1, 0): x in [100..350), y in [240..380] — noisy OCR to be polished by Local AI
                cx < 350f -> "mitocondria"
                else -> "partial($letterStrokes,$dotStrokes)"
            }
            Result.success(text)
        }

        val localAi = StubAiService(
            polishHandler = { rawOcr, _ ->
                // Simulate realistic local LLM chatter + code fence that RoutingAiAssistantClient sanitizes
                if (rawOcr.equals("mitocondria", ignoreCase = true)) {
                    Result.success("Here is the cleaned text:\n```text\nMitochondria\n```")
                } else {
                    Result.success(rawOcr)
                }
            }
        )
        val cloudAi = StubAiService(
            askHandler = { _, _, _ -> Result.failure(AssertionError("Cloud AI should not be called when Local AI succeeds")) }
        )
        val routingAi = RoutingAiAssistantClient(
            localClient = localAi,
            cloudClient = cloudAi,
            backendModeProvider = { AiBackendMode.LOCAL_ON_DEVICE },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { false }
        )

        val coordinator = NotesCoordinator(repo, recognizer, routingAi)
        val detector = StylusDoubleTapDetector()

        // Step 1: Create note in "Biology" folder
        val note = coordinator.createNewNote(
            initialTitle = "Cell Biology 101",
            initialBody = "",
            folder = "Biology"
        )
        assertEquals("Biology", coordinator.uiState.value.folder)
        assertEquals("Biology", repo.getNoteById(note.id)!!.folder)

        // Step 2: Apply /lecture template via TemplateEngine slash-command expansion
        val templates = ExtensionPackCodec.builtInTemplates()
        val expandedLecture = TemplateEngine.expandTrailingSlashCommand(
            body = "/lecture",
            templates = templates,
            noteTitle = note.title,
            folder = note.folder,
            dateStr = "2026-12-12",
            timeStr = "09:30"
        )
        assertNotNull("Built-in /lecture slash command must expand", expandedLecture)
        assertTrue(expandedLecture!!.contains("# Lecture: Cell Biology 101"))
        assertTrue(expandedLecture.contains("Course: Biology"))
        coordinator.updateBody(expandedLecture)
        val bodyAfterTemplate = coordinator.uiState.value.body

        // Step 3: Draw a 2x2 hand-drawn table with ink: x in [100..600] (250dp @ 2x), y in [100..380] (140dp @ 2x)
        // Cols: [100..350), [350..600]; Rows: [100..240), [240..380]
        coordinator.addStroke(lineStroke(100f, 100f, 600f, 100f, 1000L))
        coordinator.addStroke(lineStroke(100f, 240f, 600f, 240f, 1060L))
        coordinator.addStroke(lineStroke(100f, 380f, 600f, 380f, 1120L))
        coordinator.addStroke(lineStroke(100f, 100f, 100f, 380f, 1180L))
        coordinator.addStroke(lineStroke(350f, 100f, 350f, 380f, 1240L))
        coordinator.addStroke(lineStroke(600f, 100f, 600f, 380f, 1300L))
        // Add header labels inside top row cells (0,0) and (0,1)
        coordinator.addStroke(wordStroke(220f, 170f, 1400L))
        coordinator.addStroke(wordStroke(470f, 170f, 1460L))

        val preview = coordinator.refreshHandwritingPreview()
        assertTrue(preview.isSuccess)
        assertEquals(2, coordinator.uiState.value.detectedTable?.rows)
        assertEquals(2, coordinator.uiState.value.detectedTable?.cols)

        // Step 4: Double-tap converts hand-drawn grid into interactive TABLE attachment
        val tableTap1 = makeStroke(listOf(222f to 172f, 223f to 173f), startTimeMs = 1800L, stepMs = 25L)
        val tableTap2 = makeStroke(listOf(224f to 173f, 225f to 174f), startTimeMs = 1920L, stepMs = 25L)
        assertEquals(TapEvaluationOutcome.FIRST_TAP, dispatchPenActionUp(detector, coordinator, tableTap1).tapOutcome)
        val tableConvert = dispatchPenActionUp(detector, coordinator, tableTap2)
        assertEquals(TapEvaluationOutcome.DOUBLE_TAP, tableConvert.tapOutcome)
        assertTrue(tableConvert.conversionTriggered)
        assertTrue(tableConvert.conversionResult?.isSuccess == true)
        assertTrue(coordinator.uiState.value.strokes.isEmpty())

        suspend fun readTable(): CanvasTableData {
            val att = repo.getAllAttachmentsSnapshot().single { it.type == AttachmentType.TABLE.name }
            return CanvasTableData.decode(att.uriOrUrl)
        }

        val initialTable = readTable()
        assertEquals(2, initialTable.rows)
        assertEquals(2, initialTable.cols)
        assertEquals("Organelle", initialTable.cells[0][0])
        assertEquals("Function", initialTable.cells[0][1])
        assertEquals("", initialTable.cells[1][0])
        assertEquals("", initialTable.cells[1][1])

        // Step 5: Write "this" (with i-dot) in cell (1, 1): x in [350..600], y in [240..380]
        val tStem = makeStroke(listOf(420f to 274f, 420f to 296f, 420f to 318f), startTimeMs = 3000L)
        val tBar = makeStroke(listOf(410f to 290f, 420f to 290f, 432f to 290f), startTimeMs = 3100L)
        val hStroke = makeStroke(
            listOf(444f to 274f, 444f to 318f, 444f to 300f, 454f to 294f, 462f to 302f, 462f to 318f),
            startTimeMs = 3220L
        )
        val iStem = makeStroke(listOf(480f to 294f, 480f to 306f, 480f to 318f), startTimeMs = 3360L)
        val iDot = makeStroke(listOf(480f to 283f, 481f to 284f), startTimeMs = 3450L, stepMs = 25L)

        for (stroke in listOf(tStem, tBar, hStroke, iStem)) {
            val r = dispatchPenActionUp(detector, coordinator, stroke)
            assertEquals(TapEvaluationOutcome.STROKE, r.tapOutcome)
            assertTrue(r.strokeCommitted)
            assertFalse(r.conversionTriggered)
        }

        // i-dot must be preserved near existing ink and MUST NOT prematurely convert
        val iDotResult = dispatchPenActionUp(detector, coordinator, iDot)
        assertEquals(TapEvaluationOutcome.FIRST_TAP, iDotResult.tapOutcome)
        assertTrue("i-dot must be committed into inkEngine", iDotResult.strokeCommitted)
        assertFalse("i-dot must never trigger premature conversion", iDotResult.conversionTriggered)
        assertEquals("", readTable().cells[1][1])
        assertEquals(5, coordinator.uiState.value.strokes.size)

        // Complete 's' stroke — resets armed FIRST_TAP from i-dot
        val sStroke = makeStroke(
            listOf(512f to 294f, 502f to 294f, 498f to 302f, 510f to 308f, 512f to 316f, 498f to 318f),
            startTimeMs = 3580L
        )
        val sResult = dispatchPenActionUp(detector, coordinator, sStroke)
        assertEquals(TapEvaluationOutcome.STROKE, sResult.tapOutcome)
        assertFalse(sResult.conversionTriggered)
        assertEquals(6, coordinator.uiState.value.strokes.size)

        // Step 6: Intentional double-tap commits "this" into cell (1, 1)
        val cellTap1 = makeStroke(listOf(490f to 304f, 491f to 305f), startTimeMs = 3900L, stepMs = 25L)
        val cellTap2 = makeStroke(listOf(493f to 305f, 494f to 306f), startTimeMs = 4030L, stepMs = 25L)
        assertEquals(TapEvaluationOutcome.FIRST_TAP, dispatchPenActionUp(detector, coordinator, cellTap1).tapOutcome)
        val cellCommit = dispatchPenActionUp(detector, coordinator, cellTap2)
        assertEquals(TapEvaluationOutcome.DOUBLE_TAP, cellCommit.tapOutcome)
        assertTrue(cellCommit.conversionTriggered)
        assertTrue(cellCommit.conversionResult?.isSuccess == true)

        assertEquals("this", readTable().cells[1][1])
        assertEquals(bodyAfterTemplate, coordinator.uiState.value.body)
        assertTrue(coordinator.uiState.value.strokes.isEmpty())

        // Step 7: Write noisy OCR ink in cell (1, 0) and polish with Local AI (✨ AI)
        coordinator.addStroke(wordStroke(220f, 310f, startTimeMs = 5000L))
        val polishResult = coordinator.polishAndInsertHandwriting(isLocalAiActive = true, density = DENSITY)
        assertTrue(polishResult.isSuccess)
        assertEquals("Mitochondria", polishResult.getOrNull())
        assertEquals(1, localAi.polishCalls)
        assertEquals(0, cloudAi.askCalls)
        assertEquals("Polished 1 table cell(s) with Local AI", coordinator.uiState.value.statusMessage)

        val polishedTable = readTable()
        assertEquals("Mitochondria", polishedTable.cells[1][0])
        assertEquals("this", polishedTable.cells[1][1])
        assertTrue(coordinator.uiState.value.strokes.isEmpty())

        // Step 8: Add Biology flashcards to note, extract with FlashcardEngine, and review with SM-2
        coordinator.appendToBody(
            """
            - Q: Mitochondria :: A: Powerhouse of the cell that generates ATP
            - Ribosome :: Site of protein synthesis
            """.trimIndent()
        )
        val savedNote = repo.getNoteById(note.id)!!
        val cards = FlashcardEngine.extractCardsFromNote(savedNote)
        assertTrue("Expected at least 3 cards (template + 2 added)", cards.size >= 3)
        val mitoCard = cards.first { it.front == "Mitochondria" }
        assertEquals("Powerhouse of the cell that generates ATP", mitoCard.back)
        assertEquals(note.id, mitoCard.sourceNoteId)
        assertEquals("Cell Biology 101", mitoCard.sourceNoteTitle)

        // SM-2 spaced repetition progression: GOOD -> GOOD -> EASY -> AGAIN
        var sm2 = Sm2State()
        sm2 = FlashcardEngine.review(sm2, RecallRating.GOOD)
        assertEquals(1, sm2.repetitions)
        assertEquals(1, sm2.intervalDays)

        sm2 = FlashcardEngine.review(sm2, RecallRating.GOOD)
        assertEquals(2, sm2.repetitions)
        assertEquals(6, sm2.intervalDays)

        val easeBeforeEasy = sm2.easeFactor
        sm2 = FlashcardEngine.review(sm2, RecallRating.EASY)
        assertEquals(3, sm2.repetitions)
        assertTrue("EASY must increase interval beyond 6 days", sm2.intervalDays > 6)
        assertTrue("EASY must increase ease factor", sm2.easeFactor > easeBeforeEasy)

        sm2 = FlashcardEngine.review(sm2, RecallRating.AGAIN)
        assertEquals(0, sm2.repetitions)
        assertEquals(1, sm2.intervalDays)
        assertTrue("Ease factor must never fall below 1.3", sm2.easeFactor >= 1.3)
    }

    // =========================================================================
    // E2E JOURNEY 2: Multi-Page Paged Notebook + Table Page ↗ + Lasso + Scribble
    // =========================================================================

    @Test
    fun e2eJourney2_multiPagePagedNotebook_tableDragPageTransferScribbleCursiveSafetyAndLassoMove() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = ScriptedRecognizer { strokes ->
            val (cx, _) = strokesCenter(strokes)
            // Table is dragged by dx=+80 -> left=180, width=600 -> col0=[180..480), col1=[480..780]
            Result.success(if (cx < 480f) "LeftCell" else "He it")
        }
        val coordinator = NotesCoordinator(repo, recognizer, StubAiService())
        val detector = StylusDoubleTapDetector()

        // Step 1: Create note and enable Paged mode
        val note = coordinator.createNewNote(
            initialTitle = "Paged Lab Notebook",
            initialBody = "Page 1 Lab Summary"
        )
        coordinator.togglePagedMode()
        assertTrue(coordinator.uiState.value.isPaged)
        assertTrue(repo.getNoteById(note.id)!!.isPaged)

        // Step 2: Create 2x2 interactive table on Page 1 with pre-filled cells + unconverted in-cell ink
        // Table at (100, 200), 300dp x 150dp @ 2x -> 600x300 px
        val tableId = coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(
                rows = 2,
                cols = 2,
                cellTexts = mapOf(
                    (0 to 0) to "WrongDraft",
                    (1 to 0) to "KeepValue"
                )
            ),
            posX = 100f,
            posY = 200f,
            widthDp = 300f,
            heightDp = 150f
        )
        val initialTableAtt = repo.getAllAttachmentsSnapshot().single { it.id == tableId }
        val initialBounds = CanvasTableGeometry.resolveBoundsPx(
            initialTableAtt.posX,
            initialTableAtt.posY,
            initialTableAtt.widthDp,
            initialTableAtt.heightDp,
            DENSITY
        )

        // Unconverted ink inside cell (0,0) and outside strokes on Page 1
        val insideCell00Ink = wordStroke(240f, 270f, startTimeMs = 1000L)
        val page1OutsideA = wordStroke(200f, 920f, startTimeMs = 1100L)
        val page1OutsideB = wordStroke(260f, 940f, startTimeMs = 1200L)
        coordinator.addStroke(insideCell00Ink)
        coordinator.addStroke(page1OutsideA)
        coordinator.addStroke(page1OutsideB)

        // Step 3: Drag table on Page 1 by (+80, +60) -> new origin (180, 260); enclosed ink moves with it
        val dragDx = 80f
        val dragDy = 60f
        val enclosedBeforeDrag = ImageCardInteractionHelper.findStrokeIndicesInsideRect(
            strokes = coordinator.uiState.value.strokes,
            left = initialBounds.left,
            top = initialBounds.top,
            right = initialBounds.right,
            bottom = initialBounds.bottom
        )
        assertEquals(setOf(0), enclosedBeforeDrag)
        assertTrue(coordinator.moveStrokes(enclosedBeforeDrag, dragDx, dragDy))
        coordinator.updateAttachmentGeometry(
            initialTableAtt.copy(
                posX = initialTableAtt.posX + dragDx,
                posY = initialTableAtt.posY + dragDy
            )
        )

        val draggedTable = repo.getAllAttachmentsSnapshot().single { it.id == tableId }
        assertEquals(180f, draggedTable.posX, 0.01f)
        assertEquals(260f, draggedTable.posY, 0.01f)
        assertEquals(320f, coordinator.uiState.value.strokes[0].boundingBox()!!.centerX, 0.01f)
        assertEquals(330f, coordinator.uiState.value.strokes[0].boundingBox()!!.centerY, 0.01f)
        // Page 1 outside strokes did not move
        assertEquals(920f, coordinator.uiState.value.strokes[1].boundingBox()!!.centerY, 0.01f)

        // Step 4: Move table to Page 3 (index 2) via PageTransferHelper + NotesCoordinator
        val draggedBounds = CanvasTableGeometry.resolveBoundsPx(
            draggedTable.posX,
            draggedTable.posY,
            draggedTable.widthDp,
            draggedTable.heightDp,
            DENSITY
        )
        val targetPage3Y = PageTransferHelper.computeTargetPageY(
            currentY = draggedBounds.top,
            targetPageIndex = 2,
            pageStridePx = PAGE_STRIDE_PX,
            itemHeightPx = draggedBounds.height,
            bottomMarginPx = 40f * DENSITY
        )
        val pageDeltaY = targetPage3Y - draggedBounds.top
        assertTrue(pageDeltaY > PAGE_STRIDE_PX)

        val enclosedBeforeTransfer = ImageCardInteractionHelper.findStrokeIndicesInsideRect(
            strokes = coordinator.uiState.value.strokes,
            left = draggedBounds.left,
            top = draggedBounds.top,
            right = draggedBounds.right,
            bottom = draggedBounds.bottom
        )
        assertEquals(setOf(0), enclosedBeforeTransfer)
        assertTrue(coordinator.moveStrokes(enclosedBeforeTransfer, 0f, pageDeltaY))
        coordinator.updateAttachment(draggedTable.copy(posY = targetPage3Y))

        val p3Table = repo.getAllAttachmentsSnapshot().single { it.id == tableId }
        assertEquals(2, PageTransferHelper.computePageIndex(p3Table.posY, PAGE_STRIDE_PX, pageCount = 3))
        assertEquals(2, PageTransferHelper.computePageIndex(coordinator.uiState.value.strokes[0].boundingBox()!!.centerY, PAGE_STRIDE_PX, 3))
        assertEquals(0, PageTransferHelper.computePageIndex(coordinator.uiState.value.strokes[1].boundingBox()!!.centerY, PAGE_STRIDE_PX, 3))
        assertEquals(0, PageTransferHelper.computePageIndex(coordinator.uiState.value.strokes[2].boundingBox()!!.centerY, PAGE_STRIDE_PX, 3))

        // Step 5: Scribble-erase cell (0, 0) on Page 3 — clears both its ink and text, keeping (1, 0) intact
        val p3Bounds = CanvasTableGeometry.resolveBoundsPx(
            p3Table.posX,
            p3Table.posY,
            p3Table.widthDp,
            p3Table.heightDp,
            DENSITY
        )
        // Cell (0,0) center: x ~ p3Bounds.left + 150 = 330, y ~ p3Bounds.top + 75
        val c00Y = p3Bounds.top + 60f
        val scribble00 = makeStroke(
            pts = listOf(
                280f to c00Y, 320f to (c00Y + 2f), 360f to (c00Y + 4f),
                320f to (c00Y + 8f), 280f to (c00Y + 10f),
                320f to (c00Y + 14f), 360f to (c00Y + 16f),
                320f to (c00Y + 20f), 280f to (c00Y + 22f),
                320f to (c00Y + 24f), 360f to (c00Y + 26f)
            ),
            startTimeMs = 2500L,
            stepMs = 15L
        )
        val scribbleBounds = PenGestureDetector.detectScribble(scribble00, compactMode = true)
        assertNotNull("Dense compact scribble inside Page 3 cell (0,0) must be detected", scribbleBounds)

        val erasedCount = coordinator.eraseInBounds(scribbleBounds!!)
        assertEquals(1, erasedCount)
        assertTrue(coordinator.clearTableCellAt(scribbleBounds.centerX, scribbleBounds.centerY, density = DENSITY))

        val tableAfterScribble = CanvasTableData.decode(repo.getAllAttachmentsSnapshot().single { it.id == tableId }.uriOrUrl)
        assertEquals("", tableAfterScribble.cells[0][0])
        assertEquals("KeepValue", tableAfterScribble.cells[1][0])

        // Step 6: Write cursive "He" and "it" inside cell (0, 1) on Page 3 — must NEVER trigger false scribble
        // Cell (0, 1) on Page 3: x in [480..780], y in [p3Bounds.top..p3Bounds.top + 150]
        val c01BaseY = p3Bounds.top + 45f
        val hLeftStem = makeStroke(
            listOf(520f to c01BaseY, 520f to (c01BaseY + 24f), 520f to (c01BaseY + 48f)),
            startTimeMs = 3000L
        )
        val hCrossAndE = makeStroke(
            listOf(
                520f to (c01BaseY + 24f), 540f to (c01BaseY + 24f), 540f to (c01BaseY + 2f), 540f to (c01BaseY + 48f),
                554f to (c01BaseY + 34f), 564f to (c01BaseY + 26f), 558f to (c01BaseY + 23f), 554f to (c01BaseY + 36f),
                564f to (c01BaseY + 46f), 576f to (c01BaseY + 40f)
            ),
            startTimeMs = 3120L
        )
        val iAndT = makeStroke(
            listOf(
                605f to (c01BaseY + 20f), 605f to (c01BaseY + 46f), 619f to (c01BaseY + 44f),
                627f to (c01BaseY + 4f), 627f to (c01BaseY + 46f), 641f to (c01BaseY + 42f)
            ),
            startTimeMs = 3300L
        )
        val tBar = makeStroke(
            listOf(617f to (c01BaseY + 18f), 627f to (c01BaseY + 18f), 639f to (c01BaseY + 18f)),
            startTimeMs = 3420L
        )
        val iDot = makeStroke(
            listOf(605f to (c01BaseY + 8f), 606f to (c01BaseY + 9f)),
            startTimeMs = 3510L,
            stepMs = 25L
        )

        for (stroke in listOf(hLeftStem, hCrossAndE, iAndT, tBar, iDot)) {
            assertNull("Cursive stroke must not trigger compact scribble", PenGestureDetector.detectScribble(stroke, compactMode = true))
            assertNull("Cursive stroke must not trigger standard scribble", PenGestureDetector.detectScribble(stroke, compactMode = false))
            val dispatch = dispatchPenActionUp(detector, coordinator, stroke)
            assertFalse(dispatch.conversionTriggered)
        }

        // Double-tap cell (0, 1) to commit "He it"
        val tap1 = makeStroke(listOf(560f to (c01BaseY + 30f), 561f to (c01BaseY + 31f)), startTimeMs = 4000L, stepMs = 25L)
        val tap2 = makeStroke(listOf(562f to (c01BaseY + 31f), 563f to (c01BaseY + 32f)), startTimeMs = 4120L, stepMs = 25L)
        assertEquals(TapEvaluationOutcome.FIRST_TAP, dispatchPenActionUp(detector, coordinator, tap1).tapOutcome)
        val commit01 = dispatchPenActionUp(detector, coordinator, tap2)
        assertEquals(TapEvaluationOutcome.DOUBLE_TAP, commit01.tapOutcome)
        assertTrue(commit01.conversionResult?.isSuccess == true)

        val tableAfterCursive = CanvasTableData.decode(repo.getAllAttachmentsSnapshot().single { it.id == tableId }.uriOrUrl)
        assertEquals("He it", tableAfterCursive.cells[0][1])
        assertEquals("KeepValue", tableAfterCursive.cells[1][0])

        // Step 7: Lasso remaining strokes on Page 1 and move them to Page 2 (index 1)
        assertEquals(2, coordinator.uiState.value.strokes.size)
        val lassoPoly = rectLassoPolygon(160f, 880f, 300f, 980f)
        val selectedIndices = LassoSelectionHelper.findStrokesInLasso(coordinator.uiState.value.strokes, lassoPoly)
        assertEquals(setOf(0, 1), selectedIndices)

        val selBounds = LassoSelectionHelper.computeSelectionBounds(coordinator.uiState.value.strokes, selectedIndices)!!
        val targetPage2Y = PageTransferHelper.computeTargetPageY(
            currentY = selBounds.minY,
            targetPageIndex = 1,
            pageStridePx = PAGE_STRIDE_PX,
            itemHeightPx = selBounds.height,
            bottomMarginPx = 40f * DENSITY
        )
        assertTrue(coordinator.moveStrokes(selectedIndices, 0f, targetPage2Y - selBounds.minY))

        val finalStrokes = coordinator.uiState.value.strokes
        assertEquals(2, finalStrokes.size)
        assertTrue(
            "Both lassoed strokes must now reside on Page 2 (index 1)",
            finalStrokes.all {
                PageTransferHelper.computePageIndex(it.boundingBox()!!.centerY, PAGE_STRIDE_PX, 3) == 1
            }
        )
        assertEquals("Page 1 Lab Summary", coordinator.uiState.value.body)
    }

    // =========================================================================
    // E2E JOURNEY 3: Offline-First Local AI -> Cloud Fallback -> Knowledge Graph
    // =========================================================================

    @Test
    fun e2eJourney3_offlineFirstLocalAi_cloudFallback_andKnowledgeGraphWikiLinksLifecycle() = runTest {
        val repo = InMemoryNoteRepository()
        var localAiHealthy = true
        val localClient = StubAiService(
            askHandler = { title, _, _ ->
                if (localAiHealthy) {
                    Result.success("Local AI summary for $title")
                } else {
                    Result.failure(IllegalStateException("On-device GPU inference failed"))
                }
            }
        )
        val cloudClient = StubAiService(
            askHandler = { title, _, _ ->
                Result.success("Gemini Cloud fallback for $title")
            }
        )
        val routingAi = RoutingAiAssistantClient(
            localClient = localClient,
            cloudClient = cloudClient,
            backendModeProvider = { AiBackendMode.LOCAL_ON_DEVICE },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { true }
        )

        val coordinator = NotesCoordinator(repo, ScriptedRecognizer { Result.success("") }, routingAi)

        // Step 1: Create 3 notes with standard [[Note B]] and aliased [[Note C|Overview]] WikiLinks
        val noteA = coordinator.createNewNote(
            initialTitle = "Note A",
            initialBody = "Connects to [[Note B]] and see [[Note C|Overview]] for background."
        )
        val noteB = coordinator.createNewNote(
            initialTitle = "Note B",
            initialBody = "References [[Note C]] directly."
        )
        val noteC = coordinator.createNewNote(
            initialTitle = "Note C",
            initialBody = "Foundational overview #research"
        )

        // Step 2: Build KnowledgeGraphEngine graph and verify edges, backlinks, and degrees
        assertEquals(listOf("Note B", "Note C"), KnowledgeGraphEngine.extractWikiLinks(noteA.body))

        val initialGraph = KnowledgeGraphEngine.buildGraph(repo.getAllNotesSnapshot())
        assertEquals(3, initialGraph.nodes.size)
        assertEquals(
            setOf(
                GraphEdge(noteA.id, noteB.id),
                GraphEdge(noteA.id, noteC.id),
                GraphEdge(noteB.id, noteC.id)
            ),
            initialGraph.edges.toSet()
        )
        assertEquals(
            setOf(noteA.id, noteB.id),
            initialGraph.backlinks[noteC.id]!!.map { it.id }.toSet()
        )
        assertEquals(
            listOf(noteA.id),
            initialGraph.backlinks[noteB.id]!!.map { it.id }
        )
        assertEquals(2, initialGraph.nodes.single { it.noteId == noteA.id }.linkCount)
        assertEquals(2, initialGraph.nodes.single { it.noteId == noteC.id }.linkCount)

        // Step 3: Ask AI on Note A with Local AI active -> handled 100% locally
        coordinator.selectNote(repo.getNoteById(noteA.id)!!)
        val localRes = coordinator.askAi("Summarize linked concepts")
        assertTrue(localRes.isSuccess)
        assertEquals("Local AI summary for Note A", localRes.getOrNull())
        assertEquals("Local AI summary for Note A", coordinator.uiState.value.aiResponse)
        assertEquals(1, localClient.askCalls)
        assertEquals(0, cloudClient.askCalls)

        // Step 4: Simulate Local AI failure with Cloud API key configured -> seamless Cloud fallback
        localAiHealthy = false
        val fallbackRes = coordinator.askAi("Explain deeper connections")
        assertTrue(fallbackRes.isSuccess)
        assertEquals("Gemini Cloud fallback for Note A", fallbackRes.getOrNull())
        assertEquals("Gemini Cloud fallback for Note A", coordinator.uiState.value.aiResponse)
        assertEquals(2, localClient.askCalls)
        assertEquals(1, cloudClient.askCalls)

        // Step 5: Remove aliased [[Note C|Overview]] link from Note A and verify graph updates cleanly
        coordinator.updateBody("Connects only to [[Note B]] now.")
        val updatedGraph = KnowledgeGraphEngine.buildGraph(repo.getAllNotesSnapshot())
        assertEquals(
            setOf(
                GraphEdge(noteA.id, noteB.id),
                GraphEdge(noteB.id, noteC.id)
            ),
            updatedGraph.edges.toSet()
        )
        assertEquals(
            listOf(noteB.id),
            updatedGraph.backlinks[noteC.id]!!.map { it.id }
        )
        assertEquals(1, updatedGraph.nodes.single { it.noteId == noteA.id }.linkCount)
        assertEquals(1, updatedGraph.nodes.single { it.noteId == noteC.id }.linkCount)
    }

    // =========================================================================
    // E2E JOURNEY 4: Math + Voice Dictation + Text Box Detach/Return + Formatting
    // =========================================================================

    @Test
    fun e2eJourney4_mathSuperscript_voiceDictationNanTrap_formattingAndTextBoxStaleSnapshotGuard() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = ScriptedRecognizer { Result.success("5² + 10^-13") }
        val coordinator = NotesCoordinator(repo, recognizer, StubAiService())

        coordinator.createNewNote(initialTitle = "Physics Scratchpad", initialBody = "")

        // Step 1: Write "5² + 10^-13" in Math mode -> verify preview & commit
        val directEval = MathExpressionEvaluator.evaluate("5² + 10^-13").getOrThrow()
        assertEquals("5^2 + 10^-13", directEval.normalizedExpression)
        assertEquals("25", directEval.formattedResult)
        assertEquals(25.0 + 1e-13, directEval.numericValue, 1e-15)

        coordinator.addStroke(wordStroke(160f, 180f, startTimeMs = 1000L))
        val previewRes = coordinator.refreshHandwritingPreview()
        assertTrue(previewRes.isSuccess)
        assertEquals("5² + 10^-13", coordinator.uiState.value.liveHandwritingPreview)
        assertEquals("5^2 + 10^-13 = 25", coordinator.uiState.value.mathSolutionPreview)

        val commitRes = coordinator.commitHandwritingPreview(isMathMode = true)
        assertTrue(commitRes.isSuccess)
        assertEquals("5^2 + 10^-13 = 25", commitRes.getOrNull())
        assertEquals("5^2 + 10^-13 = 25", coordinator.uiState.value.body)
        assertTrue(coordinator.uiState.value.strokes.isEmpty())

        // Step 2: Stream voice dictation candidates including Float.NaN confidence trap
        val dictatedLine1 = VoiceDictationHelper.selectBestTranscript(
            candidates = listOf("corrupted noise", "Measure voltage drop", "Measure voltage carefully"),
            confidenceScores = floatArrayOf(Float.NaN, 0.71f, 0.94f)
        )
        assertEquals("Measure voltage carefully", dictatedLine1)

        val dictatedLine2 = VoiceDictationHelper.selectBestTranscript(
            candidates = listOf("Record temperature drift", "fallback candidate"),
            confidenceScores = floatArrayOf(0.88f, Float.NaN)
        )
        assertEquals("Record temperature drift", dictatedLine2)

        coordinator.appendToBody(dictatedLine1!!)
        coordinator.appendToBody(dictatedLine2!!)
        assertEquals(
            "5^2 + 10^-13 = 25\nMeasure voltage carefully\nRecord temperature drift",
            coordinator.uiState.value.body
        )

        // Step 3: Select & format the two dictated lines with TextFormattingHelper
        val bodyBeforeFormat = coordinator.uiState.value.body
        val linesStart = bodyBeforeFormat.indexOf("Measure")
        val linesEnd = bodyBeforeFormat.length

        val bulleted = TextFormattingHelper.toggleBulletList(bodyBeforeFormat, linesStart, linesEnd)
        assertTrue(bulleted.text.contains("• Measure voltage carefully"))
        assertTrue(bulleted.text.contains("• Record temperature drift"))

        val indented = TextFormattingHelper.indentLines(bulleted.text, linesStart, bulleted.text.length, spaces = 2)
        assertTrue(indented.text.contains("  • Measure voltage carefully"))

        val checklist = TextFormattingHelper.toggleChecklist(indented.text, linesStart, indented.text.length)
        assertTrue(checklist.text.contains("  ☐ Measure voltage carefully"))
        assertTrue(checklist.text.contains("  ☐ Record temperature drift"))

        coordinator.updateBody(checklist.text)

        // Step 4: Detach "carefully" into floating TEXT_BOX, edit text, then drag with STALE snapshot
        val currentBody = coordinator.uiState.value.body
        val wordStart = currentBody.indexOf("carefully")
        val wordEnd = wordStart + "carefully".length
        val detachedWord = currentBody.substring(wordStart, wordEnd)
        assertEquals("carefully", detachedWord)

        val bodyWithoutWord = TextFormattingHelper.eraseWordRange(currentBody, wordStart, wordEnd).text
        coordinator.updateBody(bodyWithoutWord)
        assertFalse(coordinator.uiState.value.body.contains("carefully"))

        val boxId = coordinator.addTextBox(initialText = detachedWord, posX = 80f, posY = 220f).getOrThrow()
        val staleSnapshot = repo.getAllAttachmentsSnapshot().single { it.id == boxId }
        assertEquals("carefully", staleSnapshot.uriOrUrl)

        // User edits text box content
        coordinator.updateAttachment(staleSnapshot.copy(uriOrUrl = "carefully calibrated at 20C"))
        assertEquals(
            "carefully calibrated at 20C",
            repo.getAllAttachmentsSnapshot().single { it.id == boxId }.uriOrUrl
        )

        // Stale drag callback arrives carrying the OLD text ("carefully") + NEW coordinates (260, 340)
        coordinator.updateAttachment(staleSnapshot.copy(posX = 260f, posY = 340f))
        val afterStaleDrag = repo.getAllAttachmentsSnapshot().single { it.id == boxId }
        assertEquals(260f, afterStaleDrag.posX, 0.01f)
        assertEquals(340f, afterStaleDrag.posY, 0.01f)
        assertEquals(
            "Stale drag snapshot must NOT clobber newer text box edit",
            "carefully calibrated at 20C",
            afterStaleDrag.uriOrUrl
        )

        // Step 5: Return edited text box back to note body and remove floating box
        coordinator.appendToBody(afterStaleDrag.uriOrUrl)
        coordinator.removeAttachment(afterStaleDrag)

        assertTrue(coordinator.uiState.value.body.endsWith("carefully calibrated at 20C"))
        assertTrue(repo.getAllAttachmentsSnapshot().none { it.id == boxId })
    }

    // =========================================================================
    // E2E JOURNEY 5: Full Disaster Recovery (Backup Export -> Tamper Check -> Clean Restore)
    // =========================================================================

    @Test
    fun e2eJourney5_fullDisasterRecovery_multiNotebookBackupTamperDetectionAndCleanRestore() = runTest {
        val sourceRepo = InMemoryNoteRepository()
        val sourceCoordinator = NotesCoordinator(
            sourceRepo,
            ScriptedRecognizer { Result.success("") },
            StubAiService()
        )

        // Step 1: Populate multiple notebooks with paged notes, TABLE, TEXT_BOX, IMAGE (NaN geometry), LINK, and ink
        val note1 = sourceCoordinator.createNewNote(
            initialTitle = "Architecture Spec",
            initialBody = "Core distributed design #arch",
            folder = "Engineering"
        )
        sourceCoordinator.togglePagedMode()
        sourceCoordinator.togglePinActiveNote()
        sourceCoordinator.updatePaperTemplate(PaperTemplate.DOTS)
        sourceCoordinator.addStroke(wordStroke(140f, 180f, startTimeMs = 1000L))
        sourceCoordinator.addStroke(
            wordStroke(240f, 220f, startTimeMs = 1100L, colorArgb = HIGHLIGHT_YELLOW, isHighlighter = true)
        )

        sourceCoordinator.addCanvasTable(
            noteId = note1.id,
            tableData = CanvasTableData.create(
                rows = 2,
                cols = 2,
                cellTexts = mapOf((0 to 0) to "Service", (0 to 1) to "SLA", (1 to 0) to "Sync", (1 to 1) to "99.9%")
            ),
            posX = 90f,
            posY = 260f,
            widthDp = 320f,
            heightDp = 160f
        )
        sourceCoordinator.addTextBox(initialText = "Critical failover note", posX = 120f, posY = 500f).getOrThrow()

        // IMAGE attachment with corrupted NaN geometry that BackupCodec must sanitize
        val imageId = sourceCoordinator.addAttachment(
            type = AttachmentType.IMAGE,
            uriOrUrl = "content://media/diagram_v2.png",
            label = "System Diagram",
            posX = 50f,
            posY = 120f
        ).getOrThrow()
        sourceCoordinator.updateAttachmentGeometry(
            attachmentId = imageId,
            posX = Float.NaN,
            posY = 120f,
            widthDp = Float.NaN,
            heightDp = 200f
        )

        // Second notebook note with percent-encoded LINK validated via UrlValidator
        val rawPercentUrl = "https://en.wikipedia.org/wiki/Caf%C3%A9_culture?q=a%20b#history"
        val validatedUrl = UrlValidator.normalizeAndValidate(rawPercentUrl, "Cafe Reference").getOrThrow()
        assertEquals(rawPercentUrl, validatedUrl.normalizedUrl)
        assertEquals("Cafe Reference", validatedUrl.displayLabel)

        val note2 = sourceCoordinator.createNewNote(
            initialTitle = "Reading List",
            initialBody = "Cultural history notes",
            folder = "Personal"
        )
        sourceCoordinator.addAttachment(
            type = AttachmentType.LINK,
            uriOrUrl = rawPercentUrl,
            label = "Cafe Reference"
        ).getOrThrow()

        // Step 2: Export backup with BackupCodec via NotesCoordinator
        val backupJson = sourceCoordinator.createBackupJson()
        val metadata = BackupCodec.inspect(backupJson).getOrThrow()
        assertEquals(2, metadata.noteCount)
        assertEquals(4, metadata.attachmentCount)
        assertTrue(metadata.checksumVerified)

        // Step 3: Verify tampering with folder, isPinned, or posX fails checksum verification
        fun assertTamperRejected(label: String, mutate: (JSONObject) -> Unit) {
            val tampered = JSONObject(backupJson)
            mutate(tampered)
            var failedWithChecksum = false
            try {
                BackupCodec.decode(tampered.toString())
            } catch (e: BackupCodecException) {
                failedWithChecksum = e.message?.contains("checksum", ignoreCase = true) == true
            }
            assertTrue("Tampering '$label' must fail BackupCodec checksum verification", failedWithChecksum)
        }

        assertTamperRejected("folder") { root ->
            root.getJSONArray("notes").getJSONObject(0).put("folder", "TamperedFolder")
        }
        assertTamperRejected("isPinned") { root ->
            val firstNote = root.getJSONArray("notes").getJSONObject(0)
            firstNote.put("isPinned", !firstNote.getBoolean("isPinned"))
        }
        assertTamperRejected("posX") { root ->
            val firstAtt = root.getJSONArray("attachments").getJSONObject(0)
            firstAtt.put("posX", firstAtt.getDouble("posX") + 42.0)
        }

        // Step 4: Restore clean backup into a brand-new repository and verify 100% fidelity
        val freshRepo = InMemoryNoteRepository()
        val freshCoordinator = NotesCoordinator(
            freshRepo,
            ScriptedRecognizer { Result.success("") },
            StubAiService()
        )
        val restoreRes = freshCoordinator.restoreFromBackupJson(backupJson)
        assertTrue("Clean backup must restore cleanly", restoreRes.isSuccess)

        val restoredNotes = freshRepo.getAllNotesSnapshot()
        assertEquals(2, restoredNotes.size)

        val restoredNote1 = freshRepo.getNoteById(note1.id)!!
        assertEquals("Architecture Spec", restoredNote1.title)
        assertEquals("Engineering", restoredNote1.folder)
        assertTrue(restoredNote1.isPaged)
        assertTrue(restoredNote1.isPinned)
        assertEquals(PaperTemplate.DOTS.name, restoredNote1.paperTemplate)
        val restoredStrokes = StrokeJsonCodec.decode(restoredNote1.inkStrokesJson)
        assertEquals(2, restoredStrokes.size)
        assertTrue(restoredStrokes[1].isHighlighter)

        val restoredNote2 = freshRepo.getNoteById(note2.id)!!
        assertEquals("Reading List", restoredNote2.title)
        assertEquals("Personal", restoredNote2.folder)

        val restoredAtts = freshRepo.getAllAttachmentsSnapshot()
        assertEquals(4, restoredAtts.size)

        val restoredTable = CanvasTableData.decode(restoredAtts.single { it.type == AttachmentType.TABLE.name }.uriOrUrl)
        assertEquals("99.9%", restoredTable.cells[1][1])

        val restoredBox = restoredAtts.single { it.type == AttachmentType.TEXT_BOX.name }
        assertEquals("Critical failover note", restoredBox.uriOrUrl)
        assertEquals(120f, restoredBox.posX, 0.01f)
        assertEquals(500f, restoredBox.posY, 0.01f)

        val restoredImage = restoredAtts.single { it.type == AttachmentType.IMAGE.name }
        assertEquals("NaN posX must be sanitized to -1f", -1f, restoredImage.posX, 0.001f)
        assertEquals(120f, restoredImage.posY, 0.001f)
        assertEquals("NaN widthDp must be sanitized to 320f", 320f, restoredImage.widthDp, 0.001f)
        assertEquals(200f, restoredImage.heightDp, 0.001f)

        val restoredLink = restoredAtts.single { it.type == AttachmentType.LINK.name }
        assertEquals(rawPercentUrl, restoredLink.uriOrUrl)
        assertEquals("Cafe Reference", restoredLink.label)
    }

    // =========================================================================
    // E2E JOURNEY 6: Authentic E-Ink + Zoom + Pomodoro Focus Workflow
    // =========================================================================

    @Test
    fun e2eJourney6_authenticEInkContrast_canvasZoomRoundTrip_edgeResizeAnchoringAndPomodoroFormatting() {
        // Step 1: Verify all EInkTone presets maintain WCAG high-contrast readability + tone cycling
        for (tone in EInkTone.entries) {
            val primaryOnPaper = EInkPalette.contrastRatio(EInkPalette.INK_PRIMARY, tone.paperBg)
            val primaryOnCard = EInkPalette.contrastRatio(EInkPalette.INK_PRIMARY, tone.cardBg)
            val secondaryOnPaper = EInkPalette.contrastRatio(EInkPalette.INK_SECONDARY, tone.paperBg)

            assertTrue(
                "EInkTone.${tone.name} primary-on-paper contrast ($primaryOnPaper) must meet WCAG AAA (>= 7.0)",
                primaryOnPaper >= 7.0
            )
            assertTrue(
                "EInkTone.${tone.name} primary-on-card contrast ($primaryOnCard) must meet WCAG AAA (>= 7.0)",
                primaryOnCard >= 7.0
            )
            assertTrue(
                "EInkTone.${tone.name} secondary-on-paper contrast ($secondaryOnPaper) must meet WCAG AA (>= 4.5)",
                secondaryOnPaper >= 4.5
            )
        }
        assertEquals(EInkTone.WARM, EInkTone.PAPER.next())
        assertEquals(EInkTone.AMBER, EInkTone.WARM.next())
        assertEquals(EInkTone.PAPER, EInkTone.AMBER.next())

        val prefs = WorkspaceDisplayPrefs().toggleEInk().toggleMinimalist()
        assertTrue(prefs.eInkMode)
        assertFalse(prefs.minimalistMode)

        // Step 2: CanvasZoomHelper round-trips screen <-> doc coordinates and rounds 1.15f -> "115%"
        assertEquals("115%", CanvasZoomHelper.zoomPercentLabel(1.15f))
        assertEquals("50%", CanvasZoomHelper.zoomPercentLabel(0.1f))
        assertEquals("300%", CanvasZoomHelper.zoomPercentLabel(5.0f))
        assertEquals(CanvasZoomHelper.DEFAULT_ZOOM, CanvasZoomHelper.clampZoom(Float.NaN), 0.001f)

        val zoomLevels = listOf(0.5f, 1.0f, 1.15f, 2.25f, 3.0f)
        val scrollX = 180f
        val scrollY = 340f
        val screenX = 420f
        val screenY = 260f
        for (z in zoomLevels) {
            val (docX, docY) = CanvasZoomHelper.screenToDoc(screenX, screenY, scrollX, scrollY, z)
            val roundTripScreenX = docX * z - scrollX
            val roundTripScreenY = docY * z - scrollY
            assertEquals("screenX round-trip failed at zoom=$z", screenX, roundTripScreenX, 0.01f)
            assertEquals("screenY round-trip failed at zoom=$z", screenY, roundTripScreenY, 0.01f)
        }

        val pinchScroll = CanvasZoomHelper.computePinchScrollOffset(
            focusScreen = 300f,
            currentScroll = 150f,
            oldZoom = 1.0f,
            newZoom = 2.0f
        )
        val (docBefore, _) = CanvasZoomHelper.screenToDoc(300f, 0f, 150f, 0f, 1.0f)
        val (docAfter, _) = CanvasZoomHelper.screenToDoc(300f, 0f, pinchScroll, 0f, 2.0f)
        assertEquals("Pinch zoom must keep focal document coordinate anchored", docBefore, docAfter, 0.01f)

        // Step 3: ImageCardInteractionHelper.computeEdgeResize keeps right/bottom edges anchored at origin
        val startX = 100f
        val startY = 80f
        val startW = 240f
        val startH = 180f
        val origRightPx = startX + startW * DENSITY // 580f
        val origBottomPx = startY + startH * DENSITY // 440f

        // Drag LEFT edge aggressively past x=0 (totalDxPx = -400f) -> posX clamps at 0f, right edge stays 580f
        val leftPastOrigin = ImageCardInteractionHelper.computeEdgeResize(
            edge = ImageCardInteractionHelper.ResizeEdge.LEFT,
            startX = startX,
            startY = startY,
            startWidthDp = startW,
            startHeightDp = startH,
            totalDxPx = -400f,
            totalDyPx = 0f,
            density = DENSITY,
            canvasWidthPx = 1200f
        )
        assertEquals(0f, leftPastOrigin.posX, 0.01f)
        assertEquals(
            "Right edge must remain anchored when LEFT handle hits origin",
            origRightPx,
            leftPastOrigin.posX + leftPastOrigin.widthDp * DENSITY,
            0.01f
        )

        // Drag TOP edge aggressively past y=0 (totalDyPx = -300f) -> posY clamps at 0f, bottom edge stays 440f
        val topPastOrigin = ImageCardInteractionHelper.computeEdgeResize(
            edge = ImageCardInteractionHelper.ResizeEdge.TOP,
            startX = startX,
            startY = startY,
            startWidthDp = startW,
            startHeightDp = startH,
            totalDxPx = 0f,
            totalDyPx = -300f,
            density = DENSITY,
            canvasWidthPx = 1200f
        )
        assertEquals(0f, topPastOrigin.posY, 0.01f)
        assertEquals(
            "Bottom edge must remain anchored when TOP handle hits origin",
            origBottomPx,
            topPastOrigin.posY + topPastOrigin.heightDp * DENSITY,
            0.01f
        )

        // Step 4: PomodoroMode presets and exact countdown formatting
        assertEquals("25/5", PomodoroMode.CLASSIC.label)
        assertEquals("25:00", formatCountdown(PomodoroMode.CLASSIC.focusMinutes * 60))
        assertEquals("05:00", formatCountdown(PomodoroMode.CLASSIC.breakMinutes * 60))

        assertEquals("50/10", PomodoroMode.DEEP.label)
        assertEquals("50:00", formatCountdown(PomodoroMode.DEEP.focusMinutes * 60))
        assertEquals("10:00", formatCountdown(PomodoroMode.DEEP.breakMinutes * 60))

        assertEquals("09:59", formatCountdown(599))
        assertEquals("01:01", formatCountdown(61))
        assertEquals("00:05", formatCountdown(5))
        assertEquals("00:00", formatCountdown(0))
        assertEquals("00:00", formatCountdown(-15))
    }

    // =========================================================================
    // E2E JOURNEY 7: Tablet Table-Cell Writing ("this is so good") + 4-Pass Erase + Backup Round-Trip
    // =========================================================================

    @Test
    fun e2eJourney7_writingThisIsSoGoodInTableCells_noFalseScribbleOrPrematureConvert_thenIntentional4PassErase() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = ScriptedRecognizer { strokes ->
            val letterStrokes = strokes.count { s ->
                val b = s.boundingBox()
                b != null && (b.width >= 6f || b.height >= 6f)
            }
            val dotStrokes = strokes.count { s ->
                val b = s.boundingBox()
                b != null && b.width < 6f && b.height < 6f
            }
            if (letterStrokes == 13 && dotStrokes >= 2) {
                Result.success("this is so good")
            } else {
                Result.success("incomplete(letters=$letterStrokes,dots=$dotStrokes)")
            }
        }
        val coordinator = NotesCoordinator(repo, recognizer, StubAiService())
        val detector = StylusDoubleTapDetector()

        // Step 1: Create note with a 2x2 interactive table
        // Table bounds @ 2x density: x in [100..820], y in [200..520]
        // Col 0: [100..460), Col 1: [460..820]; Row 0: [200..360), Row 1: [360..520]
        val note = coordinator.createNewNote(
            initialTitle = "Tablet Review",
            initialBody = "Quick impressions:",
            folder = "Reviews"
        )
        val tableId = coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(
                rows = 2,
                cols = 2,
                cellTexts = mapOf(
                    (0 to 0) to "Notes",
                    (0 to 1) to "Rating",
                    (1 to 0) to "",
                    (1 to 1) to "OldDraft"
                )
            ),
            posX = 100f,
            posY = 200f,
            widthDp = 360f,
            heightDp = 160f
        )

        suspend fun readTable(): CanvasTableData {
            val att = repo.getAllAttachmentsSnapshot().single { it.id == tableId }
            return CanvasTableData.decode(att.uriOrUrl)
        }

        // Step 2: Handwrite "this is so good" inside cell (1, 0) [x in 100..460, y in 360..520]
        // Includes two i-dots ("this", "is"), three 's' curves, three 'o' loops, 'g', and 'd'.
        val phraseStrokes = listOf(
            // "this"
            "t-stem" to makeStroke(listOf(126f to 404f, 126f to 427f, 126f to 450f), startTimeMs = 1000L),
            "t-bar" to makeStroke(listOf(118f to 422f, 126f to 422f, 136f to 422f), startTimeMs = 1100L),
            "h" to makeStroke(
                listOf(144f to 404f, 144f to 450f, 144f to 434f, 154f to 428f, 160f to 434f, 160f to 450f),
                startTimeMs = 1200L
            ),
            "i1-stem" to makeStroke(listOf(170f to 428f, 170f to 439f, 170f to 450f), startTimeMs = 1320L),
            "i1-dot" to makeStroke(listOf(170f to 417f, 171f to 418f), startTimeMs = 1400L, stepMs = 25L),
            "s1" to makeStroke(
                listOf(
                    192f to 428f, 183f to 428f, 180f to 434f, 186f to 439f,
                    193f to 443f, 191f to 449f, 182f to 450f, 179f to 448f
                ),
                startTimeMs = 1500L
            ),
            // "is"
            "i2-stem" to makeStroke(listOf(220f to 428f, 220f to 439f, 220f to 450f), startTimeMs = 1680L),
            "i2-dot" to makeStroke(listOf(220f to 417f, 221f to 418f), startTimeMs = 1760L, stepMs = 25L),
            "s2" to makeStroke(
                listOf(
                    246f to 428f, 237f to 428f, 234f to 434f, 240f to 439f,
                    247f to 443f, 245f to 449f, 236f to 450f, 233f to 448f
                ),
                startTimeMs = 1860L
            ),
            // "so"
            "s3" to makeStroke(
                listOf(
                    286f to 428f, 277f to 428f, 274f to 434f, 280f to 439f,
                    287f to 443f, 285f to 449f, 276f to 450f, 273f to 448f
                ),
                startTimeMs = 2040L
            ),
            "o1" to makeStroke(
                listOf(
                    306f to 428f, 298f to 432f, 296f to 440f, 300f to 448f,
                    308f to 450f, 315f to 446f, 316f to 436f, 312f to 429f, 306f to 428f
                ),
                startTimeMs = 2180L
            ),
            // "good"
            "g" to makeStroke(
                listOf(
                    354f to 428f, 344f to 432f, 342f to 442f, 348f to 449f,
                    356f to 444f, 358f to 430f, 358f to 456f, 355f to 470f,
                    346f to 472f, 340f to 466f
                ),
                startTimeMs = 2360L
            ),
            "o2" to makeStroke(
                listOf(
                    376f to 428f, 368f to 432f, 366f to 440f, 370f to 448f,
                    378f to 450f, 385f to 446f, 386f to 436f, 382f to 429f, 376f to 428f
                ),
                startTimeMs = 2520L
            ),
            "o3" to makeStroke(
                listOf(
                    402f to 428f, 394f to 432f, 392f to 440f, 396f to 448f,
                    404f to 450f, 411f to 446f, 412f to 436f, 408f to 429f, 402f to 428f
                ),
                startTimeMs = 2670L
            ),
            "d" to makeStroke(
                listOf(
                    434f to 432f, 425f to 428f, 420f to 438f, 424f to 449f,
                    434f to 446f, 436f to 404f, 436f to 432f, 436f to 450f
                ),
                startTimeMs = 2820L
            )
        )

        for ((label, stroke) in phraseStrokes) {
            assertNull(
                "Stroke '$label' must NOT falsely trigger compact table-cell scribble",
                PenGestureDetector.detectScribble(stroke, compactMode = true)
            )
            assertNull(
                "Stroke '$label' must NOT falsely trigger standard scribble",
                PenGestureDetector.detectScribble(stroke, compactMode = false)
            )
            val outcome = dispatchPenActionUp(detector, coordinator, stroke)
            assertTrue("Stroke '$label' must be committed", outcome.strokeCommitted)
            assertFalse("Stroke '$label' must NOT prematurely trigger conversion", outcome.conversionTriggered)
            if (label.endsWith("-dot")) {
                assertEquals(TapEvaluationOutcome.FIRST_TAP, outcome.tapOutcome)
            } else {
                assertEquals(TapEvaluationOutcome.STROKE, outcome.tapOutcome)
            }
            assertEquals("Cell (1,0) must stay empty until intentional double-tap", "", readTable().cells[1][0])
        }

        assertEquals(
            "All 15 strokes of 'this is so good' must remain intact on canvas",
            15,
            coordinator.uiState.value.strokes.size
        )
        assertEquals(0, recognizer.calls.size)

        // Step 3: Intentional double-tap inside cell (1, 0) commits "this is so good"
        val commitTap1 = makeStroke(listOf(280f to 438f, 281f to 439f), startTimeMs = 3300L, stepMs = 25L)
        val commitTap2 = makeStroke(listOf(282f to 439f, 283f to 440f), startTimeMs = 3440L, stepMs = 25L)
        val tap1Outcome = dispatchPenActionUp(detector, coordinator, commitTap1)
        assertEquals(TapEvaluationOutcome.FIRST_TAP, tap1Outcome.tapOutcome)
        assertFalse(tap1Outcome.conversionTriggered)

        val tap2Outcome = dispatchPenActionUp(detector, coordinator, commitTap2)
        assertEquals(TapEvaluationOutcome.DOUBLE_TAP, tap2Outcome.tapOutcome)
        assertTrue(tap2Outcome.conversionTriggered)
        assertTrue(tap2Outcome.conversionResult?.isSuccess == true)
        assertEquals(1, recognizer.calls.size)

        val tableAfterCommit = readTable()
        assertEquals("this is so good", tableAfterCommit.cells[1][0])
        assertEquals("OldDraft", tableAfterCommit.cells[1][1])
        assertEquals("Quick impressions:", coordinator.uiState.value.body)
        assertTrue(coordinator.uiState.value.strokes.isEmpty())

        // Step 4: Intentionally scratch out different cell (1, 1) ("OldDraft") with a 4-pass scribble
        // Also add an unconverted ink stroke in cell (1, 1) to verify both ink & text erasure
        val draftInkInCell11 = wordStroke(620f, 432f, startTimeMs = 4000L)
        coordinator.addStroke(draftInkInCell11)
        assertEquals(1, coordinator.uiState.value.strokes.size)

        // 4 horizontal sweeps (3 reversals) inside cell (1, 1): x in [560..680], y in [420..442]
        val fourPassScribble = makeStroke(
            pts = listOf(
                560f to 420f, 620f to 422f, 680f to 424f,
                620f to 428f, 560f to 430f,
                620f to 434f, 680f to 436f,
                620f to 440f, 560f to 442f
            ),
            startTimeMs = 4300L,
            stepMs = 20L
        )
        val scribbleBounds = PenGestureDetector.detectScribble(fourPassScribble, compactMode = true)
        assertNotNull("Intentional 4-pass scribble in cell (1,1) must be detected in compactMode", scribbleBounds)

        detector.reset()
        val erasedStrokes = coordinator.eraseInBounds(scribbleBounds!!)
        assertEquals(1, erasedStrokes)
        assertTrue(
            "Clearing table cell (1,1) at 4-pass scribble center must succeed",
            coordinator.clearTableCellAt(scribbleBounds.centerX, scribbleBounds.centerY, density = DENSITY)
        )

        val tableAfterErase = readTable()
        assertEquals("Notes", tableAfterErase.cells[0][0])
        assertEquals("Rating", tableAfterErase.cells[0][1])
        assertEquals("this is so good", tableAfterErase.cells[1][0])
        assertEquals("", tableAfterErase.cells[1][1])
        assertTrue(coordinator.uiState.value.strokes.isEmpty())

        // Step 5: Full BackupCodec round-trip of the saved table into a fresh repository
        val backupJson = coordinator.createBackupJson()
        val backupMeta = BackupCodec.inspect(backupJson).getOrThrow()
        assertTrue("Backup checksum must verify cleanly", backupMeta.checksumVerified)
        assertEquals(1, backupMeta.noteCount)
        assertEquals(1, backupMeta.attachmentCount)

        val decodedPayload = BackupCodec.decode(backupJson)
        val decodedTable = CanvasTableData.decode(
            decodedPayload.attachments.single { it.type == AttachmentType.TABLE.name }.uriOrUrl
        )
        assertEquals("this is so good", decodedTable.cells[1][0])
        assertEquals("", decodedTable.cells[1][1])

        val freshRepo = InMemoryNoteRepository()
        val freshCoordinator = NotesCoordinator(
            freshRepo,
            ScriptedRecognizer { Result.success("") },
            StubAiService()
        )
        val restoreRes = freshCoordinator.restoreFromBackupJson(backupJson)
        assertTrue("Backup must restore cleanly into fresh repository", restoreRes.isSuccess)

        val restoredTableAtt = freshRepo.getAllAttachmentsSnapshot().single { it.type == AttachmentType.TABLE.name }
        val restoredTable = CanvasTableData.decode(restoredTableAtt.uriOrUrl)
        assertEquals(2, restoredTable.rows)
        assertEquals(2, restoredTable.cols)
        assertEquals("Notes", restoredTable.cells[0][0])
        assertEquals("Rating", restoredTable.cells[0][1])
        assertEquals("this is so good", restoredTable.cells[1][0])
        assertEquals("", restoredTable.cells[1][1])
        assertEquals("Quick impressions:", freshRepo.getNoteById(note.id)!!.body)
    }

    // =========================================================================
    // E2E JOURNEY 8: v2.8.6 Free Cloud Providers + Live Web Search (Local -> Cloud Switch + Backup)
    // =========================================================================

    @Test
    fun e2eJourney8_v286FreeCloudProvidersAndLiveWebSearch_localAndCloudSwitch() = runTest {
        val repo = InMemoryNoteRepository()

        // In-memory AppSettingsProvider mirroring user edits in Settings
        val settingsState = MutableStateFlow(
            AppSettings(
                geminiApiKey = "",
                preferredModel = CloudAiProvider.GEMINI.defaultModel,
                aiBackendMode = AiBackendMode.LOCAL_ON_DEVICE,
                activeLocalModelId = "qwen2.5-1.5b-instruct",
                cloudProvider = CloudAiProvider.GEMINI,
                cloudBaseUrl = "",
                webSearchEnabled = true
            )
        )
        val settingsStore = object : AppSettingsProvider {
            override val settings: StateFlow<AppSettings> = settingsState.asStateFlow()
            override fun getGeminiApiKey(): String = settingsState.value.geminiApiKey
            override fun setGeminiApiKey(apiKey: String) {
                settingsState.value = settingsState.value.copy(geminiApiKey = apiKey.trim())
            }
            override fun getPreferredModel(): String = settingsState.value.preferredModel
            override fun setPreferredModel(model: String) {
                settingsState.value = settingsState.value.copy(preferredModel = model.trim())
            }
            override fun getAiBackendMode(): AiBackendMode = settingsState.value.aiBackendMode
            override fun setAiBackendMode(mode: AiBackendMode) {
                settingsState.value = settingsState.value.copy(aiBackendMode = mode)
            }
            override fun getActiveLocalModelId(): String? = settingsState.value.activeLocalModelId
            override fun setActiveLocalModelId(modelId: String?) {
                settingsState.value = settingsState.value.copy(activeLocalModelId = modelId)
            }
            override fun recordBackup(uri: String?, timestampMillis: Long) {
                settingsState.value = settingsState.value.copy(
                    lastBackupUri = uri,
                    lastBackupAtMillis = timestampMillis
                )
            }
            override fun getCloudProvider(): CloudAiProvider = settingsState.value.cloudProvider
            override fun setCloudProvider(provider: CloudAiProvider) {
                settingsState.value = settingsState.value.copy(cloudProvider = provider)
            }
            override fun getCloudBaseUrl(): String = settingsState.value.cloudBaseUrl
            override fun setCloudBaseUrl(baseUrl: String) {
                settingsState.value = settingsState.value.copy(cloudBaseUrl = baseUrl.trim())
            }
            override fun isWebSearchEnabled(): Boolean = settingsState.value.webSearchEnabled
            override fun setWebSearchEnabled(enabled: Boolean) {
                settingsState.value = settingsState.value.copy(webSearchEnabled = enabled)
            }
        }

        // Stubbed WebSearchService returning live 2026 web context
        val searchQueries = mutableListOf<String>()
        val stubWebSearch = object : WebSearchService {
            override suspend fun search(query: String, maxResults: Int): Result<List<WebSearchResult>> {
                searchQueries.add(query)
                val lower = query.lowercase()
                return if (lower.contains("president")) {
                    Result.success(
                        listOf(
                            WebSearchResult(
                                title = "President of the United States (2026) - WhiteHouse.gov",
                                snippet = "Donald Trump is the 47th and current President of the United States, inaugurated on January 20, 2025, serving in 2026.",
                                url = "https://www.whitehouse.gov/administration/donald-trump/"
                            ),
                            WebSearchResult(
                                title = "List of presidents of the United States - Wikipedia",
                                snippet = "Donald Trump assumed office on January 20, 2025 as the 47th president.",
                                url = "https://en.wikipedia.org/wiki/President_of_the_United_States"
                            )
                        )
                    )
                } else {
                    Result.success(
                        listOf(
                            WebSearchResult(
                                title = "2026 U.S. Federal Policy Priorities - Federal Register",
                                snippet = "Key 2026 priorities include domestic manufacturing incentives, energy infrastructure permitting reform, and AI governance standards.",
                                url = "https://www.federalregister.gov/2026-policy-priorities"
                            )
                        )
                    )
                }
            }
        }

        // Stubbed Local AI that verifies live web context was injected into its prompt
        val localPromptsReceived = mutableListOf<String>()
        val localClient = StubAiService(
            askHandler = { _, _, prompt ->
                localPromptsReceived.add(prompt)
                assertTrue(
                    "Local AI prompt must include Current Date and Live Web Search Results",
                    prompt.contains("Current Date: 2026-12-12") &&
                        prompt.contains("Live Web Search Results") &&
                        prompt.contains("Donald Trump")
                )
                Result.success(
                    "As of 2026, the current President of the United States is Donald Trump (47th President, inaugurated January 20, 2025)."
                )
            }
        )

        // Stubbed Gemini client must never be invoked when NVIDIA_NIM is selected
        val geminiClient = StubAiService(
            askHandler = { _, _, _ ->
                Result.failure(AssertionError("Gemini client must not be called when NVIDIA_NIM is active"))
            }
        )

        // Real OpenAiCompatibleAssistantClient backed by an intercepting OkHttpClient (no live network)
        data class CapturedCloudRequest(
            val url: String,
            val authHeader: String?,
            val refererHeader: String?,
            val titleHeader: String?,
            val bodyJson: String
        )
        val capturedCloudRequests = mutableListOf<CapturedCloudRequest>()
        val interceptingHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val buffer = Buffer()
                req.body?.writeTo(buffer)
                val bodyStr = buffer.readUtf8()
                capturedCloudRequests.add(
                    CapturedCloudRequest(
                        url = req.url.toString(),
                        authHeader = req.header("Authorization"),
                        refererHeader = req.header("HTTP-Referer"),
                        titleHeader = req.header("X-Title"),
                        bodyJson = bodyStr
                    )
                )

                val responseJson = JSONObject().apply {
                    put("id", "chatcmpl-v286-e2e")
                    put("object", "chat.completion")
                    put(
                        "choices",
                        org.json.JSONArray().put(
                            JSONObject().apply {
                                put("index", 0)
                                put(
                                    "message",
                                    JSONObject().apply {
                                        put("role", "assistant")
                                        put(
                                            "content",
                                            "<think>Reviewing live 2026 Federal Register search snippet before drafting concise note summary.</think>\n" +
                                                "In 2026, key U.S. administration priorities focus on domestic manufacturing incentives, energy infrastructure permitting reform, and AI governance standards."
                                        )
                                    }
                                )
                            }
                        )
                    )
                }.toString()

                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(responseJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val openAiClient = OpenAiCompatibleAssistantClient(
            providerProvider = { settingsStore.getCloudProvider() },
            apiKeyProvider = { settingsStore.getGeminiApiKey() },
            modelProvider = { settingsStore.getPreferredModel() },
            baseUrlProvider = { settingsStore.settings.value.effectiveCloudBaseUrl },
            httpClient = interceptingHttpClient
        )

        val cloudAiDispatcher = CloudAiDispatcher(
            providerProvider = { settingsStore.getCloudProvider() },
            geminiClient = geminiClient,
            openAiClient = openAiClient
        )

        val routingAi = RoutingAiAssistantClient(
            localClient = localClient,
            cloudClient = cloudAiDispatcher,
            backendModeProvider = { settingsStore.getAiBackendMode() },
            isLocalModelInstalledProvider = { settingsStore.getActiveLocalModelId() != null },
            hasCloudApiKeyProvider = { settingsStore.settings.value.hasCloudConfig },
            webSearchService = stubWebSearch,
            webSearchEnabledProvider = { settingsStore.isWebSearchEnabled() },
            usesNativeCloudWebSearchProvider = { settingsStore.getCloudProvider() == CloudAiProvider.GEMINI },
            currentDateProvider = { "2026-12-12" }
        )

        val coordinator = NotesCoordinator(
            repository = repo,
            recognizer = ScriptedRecognizer { Result.success("") },
            aiService = routingAi
        )

        val note = coordinator.createNewNote(
            initialTitle = "2026 Current Events Briefing",
            initialBody = "Research log for December 2026:",
            folder = "Research"
        )

        // Step 1: Local AI with Live Web Search enabled asks "Who is the current US president?"
        assertEquals(AiBackendMode.LOCAL_ON_DEVICE, settingsStore.getAiBackendMode())
        assertTrue(settingsStore.isWebSearchEnabled())

        val localAskRes = coordinator.askAi("Who is the current US president?")
        assertTrue("Local AI grounded request must succeed", localAskRes.isSuccess)
        assertFalse("aiLoading must be false after completion", coordinator.uiState.value.aiLoading)
        assertEquals(1, localClient.askCalls)
        assertEquals(0, geminiClient.askCalls)
        assertEquals(0, capturedCloudRequests.size)
        assertEquals(listOf("Who is the current US president?"), searchQueries)

        val localResponse = coordinator.uiState.value.aiResponse
        assertTrue("Local AI answer must contain current grounded 2026 answer", localResponse.contains("Donald Trump"))
        assertTrue("Local AI answer must include Sources: citation footer", localResponse.contains("Sources:"))
        assertTrue(
            "Local AI Sources footer must cite live 2026 URL",
            localResponse.contains("https://www.whitehouse.gov/administration/donald-trump/")
        )

        // Step 2: Switch in Settings to NVIDIA NIM free DeepSeek V4 Flash model and ask follow-up
        settingsStore.setAiBackendMode(AiBackendMode.GEMINI_CLOUD)
        settingsStore.setCloudProvider(CloudAiProvider.NVIDIA_NIM)
        settingsStore.setPreferredModel("deepseek-ai/deepseek-v4-flash")
        settingsStore.setGeminiApiKey("nvapi-free-e2e-test-key")
        assertTrue(settingsStore.settings.value.hasCloudConfig)
        assertEquals(
            "https://integrate.api.nvidia.com/v1",
            settingsStore.settings.value.effectiveCloudBaseUrl
        )
        assertTrue(
            "NVIDIA NIM presets must include deepseek-ai/deepseek-v4-flash",
            CloudAiProvider.NVIDIA_NIM.freeModels.any { it.id == "deepseek-ai/deepseek-v4-flash" }
        )

        val followUpPrompt = "What are the key 2026 U.S. federal policy priorities?"
        val cloudAskRes = coordinator.askAi(followUpPrompt)
        assertTrue("Cloud AI (NVIDIA NIM DeepSeek) request must succeed", cloudAskRes.isSuccess)
        assertFalse("aiLoading must be false after cloud completion", coordinator.uiState.value.aiLoading)
        assertEquals(1, localClient.askCalls)
        assertEquals(0, geminiClient.askCalls)
        assertEquals(1, capturedCloudRequests.size)
        assertEquals(2, searchQueries.size)

        // Verify exact OpenAI-compatible request sent to NVIDIA NIM
        val cloudReq = capturedCloudRequests.single()
        assertEquals("https://integrate.api.nvidia.com/v1/chat/completions", cloudReq.url)
        assertEquals("Bearer nvapi-free-e2e-test-key", cloudReq.authHeader)
        assertEquals("https://ideanotes.pro", cloudReq.refererHeader)
        assertEquals("IdeaNotes Pro", cloudReq.titleHeader)

        val payloadJson = JSONObject(cloudReq.bodyJson)
        assertEquals("deepseek-ai/deepseek-v4-flash", payloadJson.getString("model"))
        val userMessageContent = payloadJson.getJSONArray("messages").getJSONObject(1).getString("content")
        assertTrue("Cloud payload must contain live 2026 web grounding", userMessageContent.contains("Current Date: 2026-12-12"))
        assertTrue("Cloud payload must contain live web search snippet", userMessageContent.contains("Federal Register"))

        // Verify clean <think>-free output with live web Sources: citation
        val cloudResponse = coordinator.uiState.value.aiResponse
        assertFalse("Cloud response must strip <think> opening tag", cloudResponse.contains("<think>", ignoreCase = true))
        assertFalse("Cloud response must strip </think> closing tag", cloudResponse.contains("</think>", ignoreCase = true))
        assertFalse(
            "Cloud response must not leak internal reasoning text",
            cloudResponse.contains("Reviewing live 2026 Federal Register search snippet")
        )
        assertTrue(
            "Cloud response must contain grounded 2026 policy answer",
            cloudResponse.contains("domestic manufacturing incentives") &&
                cloudResponse.contains("AI governance standards")
        )
        assertTrue("Cloud response must include Sources: footer", cloudResponse.contains("Sources:"))
        assertTrue(
            "Cloud response Sources footer must include live 2026 URL",
            cloudResponse.contains("https://www.federalregister.gov/2026-policy-priorities")
        )

        // Step 3: Append AI answer to note and run full BackupCodec export/import round-trip + SHA-256 verification
        coordinator.appendToBody(cloudResponse)
        val expectedBody = coordinator.uiState.value.body
        assertTrue(expectedBody.startsWith("Research log for December 2026:"))
        assertTrue(expectedBody.contains("domestic manufacturing incentives"))
        assertTrue(expectedBody.contains("Sources:"))
        assertFalse(expectedBody.contains("<think>", ignoreCase = true))
        assertEquals(expectedBody, repo.getNoteById(note.id)!!.body)

        val backupJson = coordinator.createBackupJson()
        val backupRoot = JSONObject(backupJson)
        val checksumHex = backupRoot.getString("checksum")
        assertEquals("SHA-256 checksum must be 64 hex chars", 64, checksumHex.length)
        assertTrue("SHA-256 checksum must be lowercase hex", checksumHex.matches(Regex("^[0-9a-f]{64}$")))

        val meta = BackupCodec.inspect(backupJson).getOrThrow()
        assertTrue("Backup SHA-256 checksum must verify 100%", meta.checksumVerified)
        assertEquals(1, meta.noteCount)
        assertEquals(0, meta.attachmentCount)

        // Confirm SHA-256 tamper detection catches any mutation of the appended AI answer
        val tamperedRoot = JSONObject(backupJson)
        tamperedRoot.getJSONArray("notes").getJSONObject(0).put("body", "$expectedBody [tampered]")
        var tamperRejected = false
        try {
            BackupCodec.decode(tamperedRoot.toString())
        } catch (e: BackupCodecException) {
            tamperRejected = e.message?.contains("checksum", ignoreCase = true) == true
        }
        assertTrue("Tampering with backed-up note body must fail SHA-256 verification", tamperRejected)

        // Restore clean backup into a fresh repository and verify 100% body fidelity
        val freshRepo = InMemoryNoteRepository()
        val freshCoordinator = NotesCoordinator(
            repository = freshRepo,
            recognizer = ScriptedRecognizer { Result.success("") },
            aiService = StubAiService()
        )
        val restoreRes = freshCoordinator.restoreFromBackupJson(backupJson)
        assertTrue("Clean backup restore must succeed", restoreRes.isSuccess)

        val restoredNote = freshRepo.getNoteById(note.id)
        assertNotNull("Restored note must exist in fresh repository", restoredNote)
        assertEquals("2026 Current Events Briefing", restoredNote!!.title)
        assertEquals("Research", restoredNote.folder)
        assertEquals(expectedBody, restoredNote.body)
        assertEquals(expectedBody, freshCoordinator.uiState.value.body)
    }

    // =========================================================================
    // E2E JOURNEY 9: v2.8.7 "what day is today" Local AI (No 600-Char Truncation) + OpenCode Zen (No Silent Fallback)
    // =========================================================================

    @Test
    fun e2eJourney9_v287WhatDayIsTodayLocalAndOpenCodeZen_noTruncationAndNoSilentFallback() = runTest {
        val repo = InMemoryNoteRepository()

        val settingsState = MutableStateFlow(
            AppSettings(
                geminiApiKey = "",
                preferredModel = CloudAiProvider.GEMINI.defaultModel,
                aiBackendMode = AiBackendMode.LOCAL_ON_DEVICE,
                activeLocalModelId = "qwen2.5-1.5b-instruct",
                cloudProvider = CloudAiProvider.GEMINI,
                cloudBaseUrl = "",
                webSearchEnabled = true
            )
        )
        val settingsStore = object : AppSettingsProvider {
            override val settings: StateFlow<AppSettings> = settingsState.asStateFlow()
            override fun getGeminiApiKey(): String = settingsState.value.geminiApiKey
            override fun setGeminiApiKey(apiKey: String) {
                settingsState.value = settingsState.value.copy(geminiApiKey = apiKey.trim())
            }
            override fun getPreferredModel(): String = settingsState.value.preferredModel
            override fun setPreferredModel(model: String) {
                settingsState.value = settingsState.value.copy(preferredModel = model.trim())
            }
            override fun getAiBackendMode(): AiBackendMode = settingsState.value.aiBackendMode
            override fun setAiBackendMode(mode: AiBackendMode) {
                settingsState.value = settingsState.value.copy(aiBackendMode = mode)
            }
            override fun getActiveLocalModelId(): String? = settingsState.value.activeLocalModelId
            override fun setActiveLocalModelId(modelId: String?) {
                settingsState.value = settingsState.value.copy(activeLocalModelId = modelId)
            }
            override fun recordBackup(uri: String?, timestampMillis: Long) {
                settingsState.value = settingsState.value.copy(
                    lastBackupUri = uri,
                    lastBackupAtMillis = timestampMillis
                )
            }
            override fun getCloudProvider(): CloudAiProvider = settingsState.value.cloudProvider
            override fun setCloudProvider(provider: CloudAiProvider) {
                settingsState.value = settingsState.value.copy(cloudProvider = provider)
            }
            override fun getCloudBaseUrl(): String = settingsState.value.cloudBaseUrl
            override fun setCloudBaseUrl(baseUrl: String) {
                settingsState.value = settingsState.value.copy(cloudBaseUrl = baseUrl.trim())
            }
            override fun isWebSearchEnabled(): Boolean = settingsState.value.webSearchEnabled
            override fun setWebSearchEnabled(enabled: Boolean) {
                settingsState.value = settingsState.value.copy(webSearchEnabled = enabled)
            }
        }

        // 4 long DuckDuckGo results whose combined grounded prompt easily exceeds the legacy 600-char limit
        val ddgResults = listOf(
            WebSearchResult(
                title = "Today's Date & Day of the Week - TimeAndDate",
                snippet = "Today is Sunday, December 13, 2026 in the Gregorian calendar. Week 50 of the year 2026 with 18 days remaining until the end of the calendar year across North American and European time zones.",
                url = "https://www.timeanddate.com/date/today"
            ),
            WebSearchResult(
                title = "December 13, 2026 Calendar Reference - Calendarpedia",
                snippet = "December 13, 2026 falls on a Sunday, the second Sunday of December and the 347th day of the common year 2026. Full printable monthly and weekly schedules are provided for reference.",
                url = "https://www.calendarpedia.com/december-2026-calendar.html"
            ),
            WebSearchResult(
                title = "What Day Is It Today? Live World Clock - NIST Time",
                snippet = "Official synchronized atomic clock reference confirming Sunday, December 13, 2026 with standard winter time offsets active across United States continental zones and UTC references.",
                url = "https://www.time.gov/current-day"
            ),
            WebSearchResult(
                title = "December 13 Historical Events & Observances - Wikipedia",
                snippet = "December 13 is the 347th day of the year in the Gregorian calendar; in 2026 it occurs on a Sunday and includes Saint Lucy's Day observances and annual winter calendar milestones.",
                url = "https://en.wikipedia.org/wiki/December_13"
            )
        )
        val searchQueries = mutableListOf<String>()
        val stubWebSearch = object : WebSearchService {
            override suspend fun search(query: String, maxResults: Int): Result<List<WebSearchResult>> {
                searchQueries.add(query)
                return Result.success(ddgResults.take(maxResults))
            }
        }

        val capturedRawLocalPrompts = mutableListOf<String>()
        val capturedCompactLocalPrompts = mutableListOf<String>()
        val localClient = StubAiService(
            askHandler = { title, body, prompt ->
                capturedRawLocalPrompts.add(prompt)
                val compactPrompt = LocalLlmPromptFormatter.buildCompactPrompt(
                    noteTitle = title,
                    noteBody = body,
                    userPrompt = prompt,
                    contextTokens = 1280
                )
                capturedCompactLocalPrompts.add(compactPrompt)
                Result.success("Today is Sunday, December 13, 2026.")
            }
        )

        val geminiClient = StubAiService(
            askHandler = { _, _, _ ->
                Result.failure(AssertionError("Gemini client must not be called in Local AI or OpenCode Zen mode"))
            }
        )

        data class CapturedCloudRequest(
            val url: String,
            val authHeader: String?,
            val refererHeader: String?,
            val titleHeader: String?,
            val bodyJson: String
        )
        val capturedCloudRequests = mutableListOf<CapturedCloudRequest>()
        val interceptingHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val buffer = Buffer()
                req.body?.writeTo(buffer)
                val bodyStr = buffer.readUtf8()
                capturedCloudRequests.add(
                    CapturedCloudRequest(
                        url = req.url.toString(),
                        authHeader = req.header("Authorization"),
                        refererHeader = req.header("HTTP-Referer"),
                        titleHeader = req.header("X-Title"),
                        bodyJson = bodyStr
                    )
                )

                val responseJson = JSONObject().apply {
                    put("id", "chatcmpl-v287-opencode-zen-e2e")
                    put("object", "chat.completion")
                    put(
                        "choices",
                        org.json.JSONArray().put(
                            JSONObject().apply {
                                put("index", 0)
                                put(
                                    "message",
                                    JSONObject().apply {
                                        put("role", "assistant")
                                        put(
                                            "content",
                                            "Today is Sunday, December 13, 2026 (answered via OpenCode Zen DeepSeek V4.1 Flash)."
                                        )
                                    }
                                )
                            }
                        )
                    )
                }.toString()

                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(responseJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val openAiClient = OpenAiCompatibleAssistantClient(
            providerProvider = { settingsStore.getCloudProvider() },
            apiKeyProvider = { settingsStore.getGeminiApiKey() },
            modelProvider = { settingsStore.getPreferredModel() },
            baseUrlProvider = { settingsStore.settings.value.effectiveCloudBaseUrl },
            httpClient = interceptingHttpClient
        )

        val cloudAiDispatcher = CloudAiDispatcher(
            providerProvider = { settingsStore.getCloudProvider() },
            geminiClient = geminiClient,
            openAiClient = openAiClient
        )

        val routingAi = RoutingAiAssistantClient(
            localClient = localClient,
            cloudClient = cloudAiDispatcher,
            backendModeProvider = { settingsStore.getAiBackendMode() },
            isLocalModelInstalledProvider = { settingsStore.getActiveLocalModelId() != null },
            hasCloudApiKeyProvider = { settingsStore.settings.value.hasCloudConfig },
            webSearchService = stubWebSearch,
            webSearchEnabledProvider = { settingsStore.isWebSearchEnabled() },
            usesNativeCloudWebSearchProvider = { settingsStore.getCloudProvider() == CloudAiProvider.GEMINI },
            currentDateProvider = { "Sunday, December 13, 2026" },
            cloudProviderNameProvider = { settingsStore.getCloudProvider().displayName }
        )

        val coordinator = NotesCoordinator(
            repository = repo,
            recognizer = ScriptedRecognizer { Result.success("") },
            aiService = routingAi
        )

        coordinator.createNewNote(
            initialTitle = "Daily Check-In",
            initialBody = "Quick schedule check for today.",
            folder = "Daily"
        )

        // Step 1: User asks "what day is today" on Local AI with 4 long DuckDuckGo results
        val localRes = coordinator.askAi("what day is today")
        assertTrue("Local AI grounded date query must succeed", localRes.isSuccess)
        assertFalse("aiLoading must be false after Local AI completion", coordinator.uiState.value.aiLoading)
        assertEquals(1, localClient.askCalls)
        assertEquals(0, geminiClient.askCalls)
        assertEquals(0, capturedCloudRequests.size)
        assertEquals(listOf("what day is today"), searchQueries)

        val rawGroundedPrompt = capturedRawLocalPrompts.single()
        assertTrue(
            "4 long DuckDuckGo results must produce a grounded prompt longer than the old 600-char cap (actual=${rawGroundedPrompt.length})",
            rawGroundedPrompt.length > 600
        )

        val compactPrompt = capturedCompactLocalPrompts.single()
        assertTrue(
            "LocalLlmPromptFormatter.buildCompactPrompt must preserve 'Sunday, December 13, 2026'",
            compactPrompt.contains("Sunday, December 13, 2026")
        )
        assertTrue(
            "LocalLlmPromptFormatter.buildCompactPrompt must preserve 'what day is today'",
            compactPrompt.contains("what day is today")
        )
        assertTrue(
            "LocalLlmPromptFormatter.buildCompactPrompt must preserve all 4 DuckDuckGo results without 600-char truncation",
            compactPrompt.contains("[1]") &&
                compactPrompt.contains("[2]") &&
                compactPrompt.contains("[3]") &&
                compactPrompt.contains("[4]")
        )
        assertTrue(
            "Compact prompt must include grounded system preamble",
            compactPrompt.contains("Current Date and Live Web Search Results")
        )

        val localResponse = coordinator.uiState.value.aiResponse
        assertTrue(
            "Local AI response must contain grounded date answer",
            localResponse.contains("Sunday, December 13, 2026")
        )
        assertTrue("Local AI response must include Sources: footer", localResponse.contains("Sources:"))
        assertTrue(
            "Local AI Sources footer must cite DuckDuckGo result URLs",
            localResponse.contains("https://www.timeanddate.com/date/today") &&
                localResponse.contains("https://en.wikipedia.org/wiki/December_13")
        )

        // Step 2: User switches to CloudAiProvider.OPENCODE_ZEN with NO API key -> explicit MissingApiKeyException, NO silent Local AI fallback
        settingsStore.setAiBackendMode(AiBackendMode.GEMINI_CLOUD)
        settingsStore.setCloudProvider(CloudAiProvider.OPENCODE_ZEN)
        settingsStore.setPreferredModel("deepseek-v4.1-flash-free")
        assertEquals("", settingsStore.getGeminiApiKey())
        assertFalse("hasCloudConfig must be false when OpenCode Zen has no API key", settingsStore.settings.value.hasCloudConfig)

        val missingKeyRes = coordinator.askAi("what day is today")
        assertTrue("Cloud mode without API key must return failure", missingKeyRes.isFailure)
        assertTrue(
            "Failure must be MissingApiKeyException",
            missingKeyRes.exceptionOrNull() is MissingApiKeyException
        )
        assertFalse("aiLoading must be false after missing-key failure", coordinator.uiState.value.aiLoading)
        assertEquals("Local AI must NOT be called silently when OpenCode Zen has no API key", 1, localClient.askCalls)
        assertEquals("No HTTP request may be sent when OpenCode Zen has no API key", 0, capturedCloudRequests.size)
        assertEquals(0, geminiClient.askCalls)

        val missingKeyMessage = coordinator.uiState.value.aiError.orEmpty()
        assertTrue(
            "UI aiError must surface the OpenCode Zen missing API key message",
            missingKeyMessage.contains("OpenCode Zen") &&
                missingKeyMessage.contains("No API key configured", ignoreCase = true)
        )
        assertEquals(
            "UI aiResponse must stay clean on failure",
            "",
            coordinator.uiState.value.aiResponse
        )

        // Step 3: User saves OpenCode Zen key and selects deepseek-v4.1-flash-free -> hits https://opencode.ai/zen/v1/chat/completions cleanly
        settingsStore.setGeminiApiKey("oczen-free-e2e-test-key")
        settingsStore.setPreferredModel("deepseek-v4.1-flash-free")
        assertTrue("hasCloudConfig must be true once OpenCode Zen key is saved", settingsStore.settings.value.hasCloudConfig)
        assertEquals(
            "https://opencode.ai/zen/v1",
            settingsStore.settings.value.effectiveCloudBaseUrl
        )
        assertTrue(
            "OpenCode Zen presets must include deepseek-v4.1-flash-free",
            CloudAiProvider.OPENCODE_ZEN.freeModels.any { it.id == "deepseek-v4.1-flash-free" }
        )

        val zenRes = coordinator.askAi("what day is today")
        assertTrue("OpenCode Zen request must succeed with saved API key", zenRes.isSuccess)
        assertFalse("aiLoading must be false after OpenCode Zen completion", coordinator.uiState.value.aiLoading)
        assertEquals("Local AI must still not be called in OpenCode Zen mode", 1, localClient.askCalls)
        assertEquals(0, geminiClient.askCalls)
        assertEquals(1, capturedCloudRequests.size)

        val zenReq = capturedCloudRequests.single()
        assertEquals("https://opencode.ai/zen/v1/chat/completions", zenReq.url)
        assertEquals("Bearer oczen-free-e2e-test-key", zenReq.authHeader)
        assertEquals("https://ideanotes.pro", zenReq.refererHeader)
        assertEquals("IdeaNotes Pro", zenReq.titleHeader)

        val zenPayload = JSONObject(zenReq.bodyJson)
        assertEquals("deepseek-v4.1-flash-free", zenPayload.getString("model"))
        val zenUserContent = zenPayload.getJSONArray("messages").getJSONObject(1).getString("content")
        assertTrue("OpenCode Zen payload must include Sunday, December 13, 2026", zenUserContent.contains("Sunday, December 13, 2026"))
        assertTrue("OpenCode Zen payload must include user question", zenUserContent.contains("what day is today"))

        val zenResponse = coordinator.uiState.value.aiResponse
        assertTrue(
            "OpenCode Zen response must return the grounded answer",
            zenResponse.contains("Sunday, December 13, 2026") &&
                zenResponse.contains("OpenCode Zen DeepSeek V4.1 Flash")
        )
        assertTrue("OpenCode Zen response must include Sources: footer", zenResponse.contains("Sources:"))
    }

    // =========================================================================
    // E2E JOURNEY 10: v2.8.8 Google Gemini Default + 429 Auto-Fallback & Upstream Quota Error
    // =========================================================================

    @Test
    fun e2eJourney10_v288GoogleGeminiDefaultAnd429AutoFallback_recoversFirstPromptCleanly() = runTest {
        val repo = InMemoryNoteRepository()

        // Step 1: Verify fresh-install defaults are Google Gemini Cloud + gemini-3.5-flash-lite + Web ON
        val freshSettings = AppSettings()
        assertEquals(AiBackendMode.GEMINI_CLOUD, freshSettings.aiBackendMode)
        assertEquals(CloudAiProvider.GEMINI, freshSettings.cloudProvider)
        assertEquals("gemini-3.5-flash-lite", freshSettings.preferredModel)
        assertEquals("gemini-3.5-flash-lite", AppSettingsStore.DEFAULT_GEMINI_MODEL)
        assertEquals("gemini-3.5-flash-lite", CloudAiProvider.GEMINI.defaultModel)
        assertEquals(AiBackendMode.GEMINI_CLOUD, AiBackendMode.fromStoredName(null))
        assertEquals(CloudAiProvider.GEMINI, CloudAiProvider.fromStoredName(null))
        assertTrue("Web search must default to ON", freshSettings.webSearchEnabled)
        assertFalse("Fresh install without API key must have hasCloudConfig = false", freshSettings.hasCloudConfig)

        val settingsState = MutableStateFlow(freshSettings)
        val settingsStore = object : AppSettingsProvider {
            override val settings: StateFlow<AppSettings> = settingsState.asStateFlow()
            override fun getGeminiApiKey(): String = settingsState.value.geminiApiKey
            override fun setGeminiApiKey(apiKey: String) {
                settingsState.value = settingsState.value.copy(geminiApiKey = apiKey.trim())
            }
            override fun getPreferredModel(): String = settingsState.value.preferredModel
            override fun setPreferredModel(model: String) {
                settingsState.value = settingsState.value.copy(preferredModel = model.trim())
            }
            override fun getAiBackendMode(): AiBackendMode = settingsState.value.aiBackendMode
            override fun setAiBackendMode(mode: AiBackendMode) {
                settingsState.value = settingsState.value.copy(aiBackendMode = mode)
            }
            override fun getActiveLocalModelId(): String? = settingsState.value.activeLocalModelId
            override fun setActiveLocalModelId(modelId: String?) {
                settingsState.value = settingsState.value.copy(activeLocalModelId = modelId)
            }
            override fun recordBackup(uri: String?, timestampMillis: Long) {
                settingsState.value = settingsState.value.copy(
                    lastBackupUri = uri,
                    lastBackupAtMillis = timestampMillis
                )
            }
            override fun getCloudProvider(): CloudAiProvider = settingsState.value.cloudProvider
            override fun setCloudProvider(provider: CloudAiProvider) {
                settingsState.value = settingsState.value.copy(cloudProvider = provider)
            }
            override fun getCloudBaseUrl(): String = settingsState.value.cloudBaseUrl
            override fun setCloudBaseUrl(baseUrl: String) {
                settingsState.value = settingsState.value.copy(cloudBaseUrl = baseUrl.trim())
            }
            override fun isWebSearchEnabled(): Boolean = settingsState.value.webSearchEnabled
            override fun setWebSearchEnabled(enabled: Boolean) {
                settingsState.value = settingsState.value.copy(webSearchEnabled = enabled)
            }
        }

        // Local AI, OpenAI-compatible client, and external DuckDuckGo search must NOT be called for native Gemini Cloud
        val localClient = StubAiService(
            askHandler = { _, _, _ ->
                Result.failure(AssertionError("Local AI must not be called in Google Gemini Cloud mode"))
            }
        )
        val unusedOpenAiClient = StubAiService(
            askHandler = { _, _, _ ->
                Result.failure(AssertionError("OpenAI-compatible client must not be called when provider is GEMINI"))
            }
        )
        val externalSearchQueries = mutableListOf<String>()
        val stubWebSearch = object : WebSearchService {
            override suspend fun search(query: String, maxResults: Int): Result<List<WebSearchResult>> {
                externalSearchQueries.add(query)
                return Result.success(emptyList())
            }
        }

        data class CapturedGeminiCall(
            val url: String,
            val model: String,
            val hasGoogleSearchTool: Boolean
        )
        val capturedCalls = mutableListOf<CapturedGeminiCall>()
        var mockResponder: (CapturedGeminiCall) -> Pair<Int, String> = { 500 to "{}" }

        fun geminiOkJson(replyText: String): String = JSONObject().apply {
            put(
                "candidates",
                org.json.JSONArray().put(
                    JSONObject().apply {
                        put(
                            "content",
                            JSONObject().apply {
                                put(
                                    "parts",
                                    org.json.JSONArray().put(JSONObject().put("text", replyText))
                                )
                            }
                        )
                    }
                )
            )
        }.toString()

        fun geminiErrorJson(code: Int, message: String): String = JSONObject().apply {
            put(
                "error",
                JSONObject().apply {
                    put("code", code)
                    put("message", message)
                    put("status", "RESOURCE_EXHAUSTED")
                }
            )
        }.toString()

        val interceptingHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val buffer = Buffer()
                req.body?.writeTo(buffer)
                val bodyStr = buffer.readUtf8()
                val payload = JSONObject(bodyStr)
                val hasGoogleSearch = payload.optJSONArray("tools")?.let { tools ->
                    (0 until tools.length()).any { idx ->
                        tools.optJSONObject(idx)?.has("google_search") == true
                    }
                } == true
                val urlStr = req.url.toString()
                val model = urlStr.substringAfter("/models/").substringBefore(":generateContent")
                val call = CapturedGeminiCall(
                    url = urlStr,
                    model = model,
                    hasGoogleSearchTool = hasGoogleSearch
                )
                capturedCalls.add(call)

                val (statusCode, responseBody) = mockResponder(call)
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(statusCode)
                    .message(if (statusCode in 200..299) "OK" else "Too Many Requests")
                    .body(responseBody.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        var fakeClockMs = 1_700_000_000_000L
        val geminiClient = GeminiAssistantClient(
            apiKeyProvider = { settingsStore.getGeminiApiKey() },
            modelProvider = { settingsStore.getPreferredModel() },
            httpClient = interceptingHttpClient,
            webSearchEnabledProvider = { settingsStore.isWebSearchEnabled() },
            clockMillisProvider = { fakeClockMs }
        )
        val cloudAiDispatcher = CloudAiDispatcher(
            providerProvider = { settingsStore.getCloudProvider() },
            geminiClient = geminiClient,
            openAiClient = unusedOpenAiClient
        )
        val routingAi = RoutingAiAssistantClient(
            localClient = localClient,
            cloudClient = cloudAiDispatcher,
            backendModeProvider = { settingsStore.getAiBackendMode() },
            isLocalModelInstalledProvider = { settingsStore.getActiveLocalModelId() != null },
            hasCloudApiKeyProvider = { settingsStore.settings.value.hasCloudConfig },
            webSearchService = stubWebSearch,
            webSearchEnabledProvider = { settingsStore.isWebSearchEnabled() },
            usesNativeCloudWebSearchProvider = { settingsStore.getCloudProvider() == CloudAiProvider.GEMINI },
            cloudProviderNameProvider = { settingsStore.getCloudProvider().displayName }
        )

        val coordinator = NotesCoordinator(
            repository = repo,
            recognizer = ScriptedRecognizer { Result.success("") },
            aiService = routingAi
        )
        coordinator.createNewNote(
            initialTitle = "Quick Welcome Note",
            initialBody = "Testing Gemini v2.8.8 default setup.",
            folder = "General"
        )

        // Step 2: User pastes a new Gemini API key and sends "what day is today" with Web ON
        // Grounded call returns 429 -> automatic non-grounded retry on gemini-3.5-flash-lite succeeds cleanly
        settingsStore.setGeminiApiKey("dummy-gemini-test-19")
        assertTrue(settingsStore.settings.value.hasCloudConfig)
        assertTrue(settingsStore.isWebSearchEnabled())

        mockResponder = { call ->
            if (call.hasGoogleSearchTool) {
                429 to geminiErrorJson(429, "Quota exceeded for Google Search grounding.")
            } else {
                200 to geminiOkJson("Hi! I'm ready to help with your notes.")
            }
        }

        val retryRes = coordinator.askAi("what day is today")
        assertTrue("Grounded 429 must recover cleanly via non-grounded retry", retryRes.isSuccess)
        assertFalse("aiLoading must be false after recovery", coordinator.uiState.value.aiLoading)
        assertEquals("Hi! I'm ready to help with your notes.", coordinator.uiState.value.aiResponse)
        assertFalse(
            "Recovered response must not surface a 429 error",
            coordinator.uiState.value.aiResponse.contains("429")
        )
        assertEquals(2, capturedCalls.size)
        assertEquals("gemini-3.5-flash-lite", capturedCalls[0].model)
        assertTrue("First attempt must use native google_search grounding", capturedCalls[0].hasGoogleSearchTool)
        assertTrue(
            "Request URL must carry pasted Gemini API key",
            capturedCalls[0].url.contains("key=dummy-gemini-test-19")
        )
        assertEquals("gemini-3.5-flash-lite", capturedCalls[1].model)
        assertFalse("Retry must disable google_search grounding", capturedCalls[1].hasGoogleSearchTool)

        // Step 3: Default model returns 429 on BOTH grounded and non-grounded calls ->
        // automatic free-tier model fallback (gemini-3.6-flash) succeeds cleanly without showing 429
        fakeClockMs += GeminiAssistantClient.GROUNDING_COOLDOWN_MS + 1_000L
        capturedCalls.clear()
        mockResponder = { call ->
            if (call.model == "gemini-3.5-flash-lite") {
                429 to geminiErrorJson(429, "Quota exceeded for gemini-3.5-flash-lite.")
            } else {
                200 to geminiOkJson("Hello from Gemini 3.6 Flash fallback!")
            }
        }

        val fallbackModelRes = coordinator.askAi("what day is today")
        assertTrue("429 on default model must recover cleanly via free-tier fallback model", fallbackModelRes.isSuccess)
        assertFalse("aiLoading must be false after fallback recovery", coordinator.uiState.value.aiLoading)
        assertEquals("Hello from Gemini 3.6 Flash fallback!", coordinator.uiState.value.aiResponse)
        assertFalse(
            "Fallback response must not show a 429 error",
            coordinator.uiState.value.aiResponse.contains("429")
        )
        assertEquals(
            listOf("gemini-3.5-flash-lite", "gemini-3.5-flash-lite", "gemini-3.6-flash"),
            capturedCalls.map { it.model }
        )
        assertEquals(listOf(true, false, false), capturedCalls.map { it.hasGoogleSearchTool })

        // Step 4: ALL models return 429 with an upstream Google quota message ->
        // uiState.value.aiError surfaces that exact upstream detail instead of swallowing it
        fakeClockMs += GeminiAssistantClient.MODEL_COOLDOWN_MS + 1_000L
        capturedCalls.clear()
        val exactUpstreamQuotaMsg = "Quota exceeded for metric: generate_content_free_tier_requests, limit: 0"
        mockResponder = { _ ->
            429 to geminiErrorJson(429, exactUpstreamQuotaMsg)
        }

        val all429Res = coordinator.askAi("what day is today")
        assertTrue("Request must fail when every fallback model returns 429", all429Res.isFailure)
        assertFalse("aiLoading must be false after exhausted 429 failure", coordinator.uiState.value.aiLoading)

        val surfacedError = coordinator.uiState.value.aiError.orEmpty()
        assertTrue(
            "uiState.value.aiError must include HTTP 429 context (actual='$surfacedError')",
            surfacedError.contains("429")
        )
        assertTrue(
            "uiState.value.aiError must surface exact upstream Google quota detail (actual='$surfacedError')",
            surfacedError.contains(exactUpstreamQuotaMsg)
        )
        assertEquals(
            "uiState.value.aiResponse must stay clean on exhausted 429 failure",
            "",
            coordinator.uiState.value.aiResponse
        )
        assertEquals(
            "Client must try primary grounded, primary non-grounded, and all remaining free-tier fallbacks",
            listOf(
                "gemini-3.5-flash-lite",
                "gemini-3.5-flash-lite",
                "gemini-3.6-flash",
                "gemini-3.8-flash",
                "gemini-2.5-flash"
            ),
            capturedCalls.map { it.model }
        )
        assertEquals(listOf(true, false, false, false, false), capturedCalls.map { it.hasGoogleSearchTool })
        assertEquals("Local AI must never be invoked", 0, localClient.askCalls)
        assertEquals("OpenAI-compatible client must never be invoked", 0, unusedOpenAiClient.askCalls)
        assertTrue("External DuckDuckGo search must not be called for native Gemini", externalSearchQueries.isEmpty())
    }

    // =========================================================================
    // E2E JOURNEY 11: v2.8.9 Fast Gemini Chat (Skip Search on Greetings, MINIMAL Thinking & Cooldown Cache)
    // =========================================================================

    @Test
    fun e2eJourney11_v289FastGeminiChat_skipsSearchOnGreetingsUsesMinimalThinkingAndCachesCooldown() = runTest {
        val repo = InMemoryNoteRepository()

        val settingsState = MutableStateFlow(
            AppSettings(
                geminiApiKey = "dummy-gemini-test-20",
                preferredModel = "gemini-3.5-flash-lite",
                aiBackendMode = AiBackendMode.GEMINI_CLOUD,
                cloudProvider = CloudAiProvider.GEMINI,
                webSearchEnabled = true
            )
        )
        val settingsStore = object : AppSettingsProvider {
            override val settings: StateFlow<AppSettings> = settingsState.asStateFlow()
            override fun getGeminiApiKey(): String = settingsState.value.geminiApiKey
            override fun setGeminiApiKey(apiKey: String) {
                settingsState.value = settingsState.value.copy(geminiApiKey = apiKey.trim())
            }
            override fun getPreferredModel(): String = settingsState.value.preferredModel
            override fun setPreferredModel(model: String) {
                settingsState.value = settingsState.value.copy(preferredModel = model.trim())
            }
            override fun getAiBackendMode(): AiBackendMode = settingsState.value.aiBackendMode
            override fun setAiBackendMode(mode: AiBackendMode) {
                settingsState.value = settingsState.value.copy(aiBackendMode = mode)
            }
            override fun getActiveLocalModelId(): String? = settingsState.value.activeLocalModelId
            override fun setActiveLocalModelId(modelId: String?) {
                settingsState.value = settingsState.value.copy(activeLocalModelId = modelId)
            }
            override fun recordBackup(uri: String?, timestampMillis: Long) {
                settingsState.value = settingsState.value.copy(
                    lastBackupUri = uri,
                    lastBackupAtMillis = timestampMillis
                )
            }
            override fun getCloudProvider(): CloudAiProvider = settingsState.value.cloudProvider
            override fun setCloudProvider(provider: CloudAiProvider) {
                settingsState.value = settingsState.value.copy(cloudProvider = provider)
            }
            override fun getCloudBaseUrl(): String = settingsState.value.cloudBaseUrl
            override fun setCloudBaseUrl(baseUrl: String) {
                settingsState.value = settingsState.value.copy(cloudBaseUrl = baseUrl.trim())
            }
            override fun isWebSearchEnabled(): Boolean = settingsState.value.webSearchEnabled
            override fun setWebSearchEnabled(enabled: Boolean) {
                settingsState.value = settingsState.value.copy(webSearchEnabled = enabled)
            }
        }

        val localClient = StubAiService(
            askHandler = { _, _, _ ->
                Result.failure(AssertionError("Local AI must not be called in Google Gemini Cloud mode"))
            }
        )
        val unusedOpenAiClient = StubAiService(
            askHandler = { _, _, _ ->
                Result.failure(AssertionError("OpenAI-compatible client must not be called for native Gemini"))
            }
        )
        val externalSearchQueries = mutableListOf<String>()
        val stubWebSearch = object : WebSearchService {
            override suspend fun search(query: String, maxResults: Int): Result<List<WebSearchResult>> {
                externalSearchQueries.add(query)
                return Result.success(emptyList())
            }
        }

        data class CapturedFastGeminiCall(
            val url: String,
            val model: String,
            val hasGoogleSearchTool: Boolean,
            val thinkingLevel: String?
        )
        val capturedCalls = mutableListOf<CapturedFastGeminiCall>()
        var mockResponder: (CapturedFastGeminiCall) -> Pair<Int, String> = { 500 to "{}" }

        fun geminiOkJson(replyText: String): String = JSONObject().apply {
            put(
                "candidates",
                org.json.JSONArray().put(
                    JSONObject().apply {
                        put(
                            "content",
                            JSONObject().apply {
                                put(
                                    "parts",
                                    org.json.JSONArray().put(JSONObject().put("text", replyText))
                                )
                            }
                        )
                    }
                )
            )
        }.toString()

        fun geminiErrorJson(code: Int, message: String): String = JSONObject().apply {
            put(
                "error",
                JSONObject().apply {
                    put("code", code)
                    put("message", message)
                    put("status", "RESOURCE_EXHAUSTED")
                }
            )
        }.toString()

        val interceptingHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val buffer = Buffer()
                req.body?.writeTo(buffer)
                val payload = JSONObject(buffer.readUtf8())
                val hasGoogleSearch = payload.optJSONArray("tools")?.let { tools ->
                    (0 until tools.length()).any { idx ->
                        tools.optJSONObject(idx)?.has("google_search") == true
                    }
                } == true
                val thinkingLevel = payload
                    .optJSONObject("generationConfig")
                    ?.optJSONObject("thinkingConfig")
                    ?.optString("thinkingLevel", "")
                    ?.takeIf { it.isNotBlank() }
                val urlStr = req.url.toString()
                val model = urlStr.substringAfter("/models/").substringBefore(":generateContent")
                val call = CapturedFastGeminiCall(
                    url = urlStr,
                    model = model,
                    hasGoogleSearchTool = hasGoogleSearch,
                    thinkingLevel = thinkingLevel
                )
                capturedCalls.add(call)

                val (statusCode, responseBody) = mockResponder(call)
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(statusCode)
                    .message(if (statusCode in 200..299) "OK" else "Too Many Requests")
                    .body(responseBody.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        var fakeClockMs = 1_750_000_000_000L
        val geminiClient = GeminiAssistantClient(
            apiKeyProvider = { settingsStore.getGeminiApiKey() },
            modelProvider = { settingsStore.getPreferredModel() },
            httpClient = interceptingHttpClient,
            webSearchEnabledProvider = { settingsStore.isWebSearchEnabled() },
            clockMillisProvider = { fakeClockMs }
        )
        val cloudAiDispatcher = CloudAiDispatcher(
            providerProvider = { settingsStore.getCloudProvider() },
            geminiClient = geminiClient,
            openAiClient = unusedOpenAiClient
        )
        val routingAi = RoutingAiAssistantClient(
            localClient = localClient,
            cloudClient = cloudAiDispatcher,
            backendModeProvider = { settingsStore.getAiBackendMode() },
            isLocalModelInstalledProvider = { settingsStore.getActiveLocalModelId() != null },
            hasCloudApiKeyProvider = { settingsStore.settings.value.hasCloudConfig },
            webSearchService = stubWebSearch,
            webSearchEnabledProvider = { settingsStore.isWebSearchEnabled() },
            usesNativeCloudWebSearchProvider = { settingsStore.getCloudProvider() == CloudAiProvider.GEMINI },
            currentDateProvider = { "Sunday, December 13, 2026" },
            cloudProviderNameProvider = { settingsStore.getCloudProvider().displayName }
        )

        val coordinator = NotesCoordinator(
            repository = repo,
            recognizer = ScriptedRecognizer { Result.success("") },
            aiService = routingAi
        )
        coordinator.createNewNote(
            initialTitle = "Fast Gemini Chat",
            initialBody = "Science study notes.",
            folder = "General"
        )

        // Step 1: User types "hi" with Web ON on gemini-3.5-flash-lite ->
        // completes in 1 single HTTP call with NO google_search tool and thinkingLevel == "MINIMAL"
        mockResponder = { _ ->
            200 to geminiOkJson("Hi! How can I help with your science notes?")
        }

        val greetingRes = coordinator.askAi("hi")
        assertTrue("Greeting must succeed cleanly", greetingRes.isSuccess)
        assertFalse("aiLoading must be false after greeting", coordinator.uiState.value.aiLoading)
        assertEquals("Hi! How can I help with your science notes?", coordinator.uiState.value.aiResponse)
        assertEquals("Greeting must complete in 1 single HTTP call", 1, capturedCalls.size)
        assertEquals("gemini-3.5-flash-lite", capturedCalls[0].model)
        assertFalse("Greeting must skip google_search tool even with Web ON", capturedCalls[0].hasGoogleSearchTool)
        assertEquals("gemini-3.5-flash-lite must use MINIMAL thinkingLevel", "MINIMAL", capturedCalls[0].thinkingLevel)

        // Step 2: Upgraded user with saved gemini-3.8-flash asks "what day is today" ->
        // gemini-3.8-flash returns 429, falls back to gemini-3.5-flash-lite
        settingsStore.setPreferredModel("gemini-3.8-flash")
        capturedCalls.clear()
        mockResponder = { call ->
            if (call.model == "gemini-3.8-flash") {
                429 to geminiErrorJson(429, "Quota exceeded for gemini-3.8-flash.")
            } else {
                200 to geminiOkJson("Today is Sunday, December 13, 2026.")
            }
        }

        val dateRes = coordinator.askAi("what day is today")
        assertTrue("Date question must recover via gemini-3.5-flash-lite fallback", dateRes.isSuccess)
        assertFalse("aiLoading must be false after fallback", coordinator.uiState.value.aiLoading)
        assertEquals("Today is Sunday, December 13, 2026.", coordinator.uiState.value.aiResponse)
        assertEquals(
            "gemini-3.8-flash grounded + non-grounded 429 must fall back to gemini-3.5-flash-lite",
            listOf("gemini-3.8-flash", "gemini-3.8-flash", "gemini-3.5-flash-lite"),
            capturedCalls.map { it.model }
        )
        assertEquals(listOf(true, false, false), capturedCalls.map { it.hasGoogleSearchTool })
        assertEquals(listOf("LOW", "LOW", "MINIMAL"), capturedCalls.map { it.thinkingLevel })

        // Step 3: Follow-up question "explain photosynthesis" within the 10-minute cooldown window ->
        // goes directly to gemini-3.5-flash-lite in 1 single HTTP call (zero wasted 429 round-trips to gemini-3.8-flash)
        fakeClockMs += 5_000L
        capturedCalls.clear()
        mockResponder = { call ->
            if (call.model == "gemini-3.8-flash") {
                429 to geminiErrorJson(429, "Should never be hit during cooldown!")
            } else {
                200 to geminiOkJson("Photosynthesis converts sunlight, water, and CO2 into glucose and oxygen.")
            }
        }

        val followUpRes = coordinator.askAi("explain photosynthesis")
        assertTrue("Follow-up question must succeed immediately on cached fallback model", followUpRes.isSuccess)
        assertFalse("aiLoading must be false after follow-up", coordinator.uiState.value.aiLoading)
        assertEquals(
            "Photosynthesis converts sunlight, water, and CO2 into glucose and oxygen.",
            coordinator.uiState.value.aiResponse
        )
        assertEquals(
            "Follow-up must complete in 1 single HTTP call with zero wasted 429 round-trips",
            1,
            capturedCalls.size
        )
        assertEquals("gemini-3.5-flash-lite", capturedCalls[0].model)
        assertFalse("Grounding cooldown must also suppress google_search retry overhead", capturedCalls[0].hasGoogleSearchTool)
        assertEquals("MINIMAL", capturedCalls[0].thinkingLevel)
        assertTrue(
            "Zero calls to throttled gemini-3.8-flash during cooldown",
            capturedCalls.none { it.model == "gemini-3.8-flash" }
        )
        assertEquals("Local AI must never be invoked", 0, localClient.askCalls)
        assertEquals("OpenAI-compatible client must never be invoked", 0, unusedOpenAiClient.askCalls)
        assertTrue("External DuckDuckGo search must not be called for native Gemini", externalSearchQueries.isEmpty())
    }

    // =========================================================================
    // E2E JOURNEY 12: v2.9.0 Obsidian Dark Polish & Keyboard-Safe AI Assistant Panel
    // =========================================================================

    @Test
    fun e2eJourney12_v290ObsidianDarkPolishAndKeyboardSafeAiPanel_endToEndFlow() = runTest {
        // Step 1: Verify Obsidian Dark palette meets WCAG AAA primary text contrast (>= 7.0)
        // and WCAG AA secondary text & accent contrast (>= 4.5) across matte charcoal surfaces
        val primaryOnCanvas = EInkPalette.contrastRatio(ObsidianDarkPalette.TEXT_PRIMARY, ObsidianDarkPalette.BG_CANVAS)
        val primaryOnSidebar = EInkPalette.contrastRatio(ObsidianDarkPalette.TEXT_PRIMARY, ObsidianDarkPalette.BG_SIDEBAR)
        val primaryOnElevated = EInkPalette.contrastRatio(ObsidianDarkPalette.TEXT_PRIMARY, ObsidianDarkPalette.BG_ELEVATED)
        val primaryOnAccentContainer = EInkPalette.contrastRatio(ObsidianDarkPalette.TEXT_PRIMARY, ObsidianDarkPalette.ACCENT_CONTAINER)
        assertTrue("Primary text on canvas must meet WCAG AAA >= 7.0 (actual=$primaryOnCanvas)", primaryOnCanvas >= 7.0)
        assertTrue("Primary text on sidebar must meet WCAG AAA >= 7.0 (actual=$primaryOnSidebar)", primaryOnSidebar >= 7.0)
        assertTrue("Primary text on elevated surface must meet WCAG AAA >= 7.0 (actual=$primaryOnElevated)", primaryOnElevated >= 7.0)
        assertTrue("Primary text on accent container must meet WCAG AAA >= 7.0 (actual=$primaryOnAccentContainer)", primaryOnAccentContainer >= 7.0)

        val secondaryOnCanvas = EInkPalette.contrastRatio(ObsidianDarkPalette.TEXT_SECONDARY, ObsidianDarkPalette.BG_CANVAS)
        val secondaryOnSidebar = EInkPalette.contrastRatio(ObsidianDarkPalette.TEXT_SECONDARY, ObsidianDarkPalette.BG_SIDEBAR)
        val secondaryOnElevated = EInkPalette.contrastRatio(ObsidianDarkPalette.TEXT_SECONDARY, ObsidianDarkPalette.BG_ELEVATED)
        assertTrue("Secondary text on canvas must meet WCAG AA >= 4.5 (actual=$secondaryOnCanvas)", secondaryOnCanvas >= 4.5)
        assertTrue("Secondary text on sidebar must meet WCAG AA >= 4.5 (actual=$secondaryOnSidebar)", secondaryOnSidebar >= 4.5)
        assertTrue("Secondary text on elevated surface must meet WCAG AA >= 4.5 (actual=$secondaryOnElevated)", secondaryOnElevated >= 4.5)

        val accentOnCanvas = EInkPalette.contrastRatio(ObsidianDarkPalette.ACCENT_PRIMARY, ObsidianDarkPalette.BG_CANVAS)
        val accentOnSidebar = EInkPalette.contrastRatio(ObsidianDarkPalette.ACCENT_PRIMARY, ObsidianDarkPalette.BG_SIDEBAR)
        assertTrue("Primary accent on canvas must meet WCAG AA >= 4.5 (actual=$accentOnCanvas)", accentOnCanvas >= 4.5)
        assertTrue("Primary accent on sidebar must meet WCAG AA >= 4.5 (actual=$accentOnSidebar)", accentOnSidebar >= 4.5)

        // Verify stepped matte charcoal surface elevation hierarchy
        assertTrue(
            EInkPalette.relativeLuminance(ObsidianDarkPalette.BG_CANVAS) <
                EInkPalette.relativeLuminance(ObsidianDarkPalette.BG_SIDEBAR)
        )
        assertTrue(
            EInkPalette.relativeLuminance(ObsidianDarkPalette.BG_SIDEBAR) <
                EInkPalette.relativeLuminance(ObsidianDarkPalette.BG_ELEVATED)
        )

        // Step 2: Wire full Cloud Gemini stack (no local model installed, Web Search ON, gemini-3.5-flash-lite)
        val repo = InMemoryNoteRepository()
        val settingsState = MutableStateFlow(
            AppSettings(
                geminiApiKey = "dummy-gemini-test-21",
                preferredModel = "gemini-3.5-flash-lite",
                aiBackendMode = AiBackendMode.GEMINI_CLOUD,
                cloudProvider = CloudAiProvider.GEMINI,
                activeLocalModelId = null,
                webSearchEnabled = true
            )
        )
        val settingsStore = object : AppSettingsProvider {
            override val settings: StateFlow<AppSettings> = settingsState.asStateFlow()
            override fun getGeminiApiKey(): String = settingsState.value.geminiApiKey
            override fun setGeminiApiKey(apiKey: String) {
                settingsState.value = settingsState.value.copy(geminiApiKey = apiKey.trim())
            }
            override fun getPreferredModel(): String = settingsState.value.preferredModel
            override fun setPreferredModel(model: String) {
                settingsState.value = settingsState.value.copy(preferredModel = model.trim())
            }
            override fun getAiBackendMode(): AiBackendMode = settingsState.value.aiBackendMode
            override fun setAiBackendMode(mode: AiBackendMode) {
                settingsState.value = settingsState.value.copy(aiBackendMode = mode)
            }
            override fun getActiveLocalModelId(): String? = settingsState.value.activeLocalModelId
            override fun setActiveLocalModelId(modelId: String?) {
                settingsState.value = settingsState.value.copy(activeLocalModelId = modelId)
            }
            override fun recordBackup(uri: String?, timestampMillis: Long) {
                settingsState.value = settingsState.value.copy(
                    lastBackupUri = uri,
                    lastBackupAtMillis = timestampMillis
                )
            }
            override fun getCloudProvider(): CloudAiProvider = settingsState.value.cloudProvider
            override fun setCloudProvider(provider: CloudAiProvider) {
                settingsState.value = settingsState.value.copy(cloudProvider = provider)
            }
            override fun getCloudBaseUrl(): String = settingsState.value.cloudBaseUrl
            override fun setCloudBaseUrl(baseUrl: String) {
                settingsState.value = settingsState.value.copy(cloudBaseUrl = baseUrl.trim())
            }
            override fun isWebSearchEnabled(): Boolean = settingsState.value.webSearchEnabled
            override fun setWebSearchEnabled(enabled: Boolean) {
                settingsState.value = settingsState.value.copy(webSearchEnabled = enabled)
            }
        }

        val localClient = StubAiService(
            askHandler = { _, _, _ ->
                Result.failure(AssertionError("Local AI must not be invoked in Gemini Cloud mode"))
            }
        )
        val unusedOpenAiClient = StubAiService(
            askHandler = { _, _, _ ->
                Result.failure(AssertionError("OpenAI-compatible client must not be invoked for native Gemini"))
            }
        )
        val externalSearchQueries = mutableListOf<String>()
        val stubWebSearch = object : WebSearchService {
            override suspend fun search(query: String, maxResults: Int): Result<List<WebSearchResult>> {
                externalSearchQueries.add(query)
                return Result.success(emptyList())
            }
        }

        data class CapturedV290GeminiCall(
            val url: String,
            val model: String,
            val hasGoogleSearchTool: Boolean,
            val thinkingLevel: String?
        )
        val capturedCalls = mutableListOf<CapturedV290GeminiCall>()
        val markdownReply = "Hi! **IdeaNotes Pro** is ready to help:\n- Summarize your note\n- Extract action items"

        val geminiOkResponseJson = JSONObject().apply {
            put(
                "candidates",
                org.json.JSONArray().put(
                    JSONObject().apply {
                        put(
                            "content",
                            JSONObject().apply {
                                put(
                                    "parts",
                                    org.json.JSONArray().put(JSONObject().put("text", markdownReply))
                                )
                            }
                        )
                    }
                )
            )
        }.toString()

        val interceptingHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val buffer = Buffer()
                req.body?.writeTo(buffer)
                val payload = JSONObject(buffer.readUtf8())
                val hasGoogleSearch = payload.optJSONArray("tools")?.let { tools ->
                    (0 until tools.length()).any { idx ->
                        tools.optJSONObject(idx)?.has("google_search") == true
                    }
                } == true
                val thinkingLevel = payload
                    .optJSONObject("generationConfig")
                    ?.optJSONObject("thinkingConfig")
                    ?.optString("thinkingLevel", "")
                    ?.takeIf { it.isNotBlank() }
                val urlStr = req.url.toString()
                val model = urlStr.substringAfter("/models/").substringBefore(":generateContent")
                capturedCalls.add(
                    CapturedV290GeminiCall(
                        url = urlStr,
                        model = model,
                        hasGoogleSearchTool = hasGoogleSearch,
                        thinkingLevel = thinkingLevel
                    )
                )
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(geminiOkResponseJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val geminiClient = GeminiAssistantClient(
            apiKeyProvider = { settingsStore.getGeminiApiKey() },
            modelProvider = { settingsStore.getPreferredModel() },
            httpClient = interceptingHttpClient,
            webSearchEnabledProvider = { settingsStore.isWebSearchEnabled() },
            clockMillisProvider = { 1_760_000_000_000L }
        )
        val cloudAiDispatcher = CloudAiDispatcher(
            providerProvider = { settingsStore.getCloudProvider() },
            geminiClient = geminiClient,
            openAiClient = unusedOpenAiClient
        )
        val routingAi = RoutingAiAssistantClient(
            localClient = localClient,
            cloudClient = cloudAiDispatcher,
            backendModeProvider = { settingsStore.getAiBackendMode() },
            isLocalModelInstalledProvider = { settingsStore.getActiveLocalModelId() != null },
            hasCloudApiKeyProvider = { settingsStore.settings.value.hasCloudConfig },
            webSearchService = stubWebSearch,
            webSearchEnabledProvider = { settingsStore.isWebSearchEnabled() },
            usesNativeCloudWebSearchProvider = { settingsStore.getCloudProvider() == CloudAiProvider.GEMINI },
            currentDateProvider = { "Sunday, December 13, 2026" },
            cloudProviderNameProvider = { settingsStore.getCloudProvider().displayName }
        )

        val coordinator = NotesCoordinator(
            repository = repo,
            recognizer = ScriptedRecognizer { Result.success("") },
            aiService = routingAi
        )
        val note = coordinator.createNewNote(
            initialTitle = "Obsidian Dark Workspace",
            initialBody = "Testing keyboard-safe AI Assistant panel.",
            folder = "General"
        )

        // Step 3: User opens AI Assistant panel (keyboard hidden, no local model installed, blank response)
        val hasInstalledLocalModel = settingsStore.getActiveLocalModelId() != null
        assertFalse("No local model installed in this scenario", hasInstalledLocalModel)
        var isKeyboardVisible = false
        val actionsExpanded = coordinator.uiState.value.aiResponse.isBlank()
        assertTrue("Quick actions start expanded when response is blank", actionsExpanded)

        assertTrue(
            "Quick actions must be visible when panel opens with keyboard hidden",
            AiPanelLayoutPolicy.shouldShowQuickActions(isKeyboardVisible, actionsExpanded)
        )
        assertTrue(
            "Local AI install banner must be visible when no local model is installed and keyboard is hidden",
            AiPanelLayoutPolicy.shouldShowLocalAiInstallBanner(hasInstalledLocalModel, isKeyboardVisible)
        )
        assertFalse(
            "Append button must be hidden before any AI response exists",
            AiPanelLayoutPolicy.shouldShowAppendButton(
                response = coordinator.uiState.value.aiResponse,
                isLoading = coordinator.uiState.value.aiLoading,
                isKeyboardVisible = isKeyboardVisible
            )
        )

        // Step 4: User taps input field -> soft keyboard opens -> quick actions, install banner,
        // and append button all collapse cleanly via AiPanelLayoutPolicy
        isKeyboardVisible = true
        assertFalse(
            "Quick actions must collapse when keyboard opens",
            AiPanelLayoutPolicy.shouldShowQuickActions(isKeyboardVisible, actionsExpanded)
        )
        assertFalse(
            "Local AI install banner must collapse when keyboard opens",
            AiPanelLayoutPolicy.shouldShowLocalAiInstallBanner(hasInstalledLocalModel, isKeyboardVisible)
        )
        assertFalse(
            "Append button must stay hidden while keyboard is open (even with non-blank response)",
            AiPanelLayoutPolicy.shouldShowAppendButton(
                response = "Previous response",
                isLoading = false,
                isKeyboardVisible = isKeyboardVisible
            )
        )

        // Step 5: User sends "hi" on gemini-3.5-flash-lite ->
        // 1 single fast HTTP call with thinkingLevel == "MINIMAL" and zero google_search tools
        val hiRes = coordinator.askAi("hi")
        assertTrue("Fast greeting on gemini-3.5-flash-lite must succeed", hiRes.isSuccess)
        assertFalse("aiLoading must be false after completion", coordinator.uiState.value.aiLoading)
        val aiResponse = coordinator.uiState.value.aiResponse
        assertTrue("AI response must be non-blank Markdown", aiResponse.isNotBlank())
        assertEquals(markdownReply, aiResponse)

        assertEquals("Greeting must complete in 1 single fast HTTP call", 1, capturedCalls.size)
        assertEquals("gemini-3.5-flash-lite", capturedCalls[0].model)
        assertEquals("MINIMAL", capturedCalls[0].thinkingLevel)
        assertFalse("Greeting must include zero google_search tools", capturedCalls[0].hasGoogleSearchTool)
        assertEquals("Local AI must not be called", 0, localClient.askCalls)
        assertEquals("OpenAI-compatible client must not be called", 0, unusedOpenAiClient.askCalls)
        assertTrue("External search must not be called", externalSearchQueries.isEmpty())

        // While keyboard is still open, append button remains collapsed so composer + transcript stay visible
        assertFalse(
            "Append button must stay collapsed while keyboard is still open",
            AiPanelLayoutPolicy.shouldShowAppendButton(
                response = aiResponse,
                isLoading = coordinator.uiState.value.aiLoading,
                isKeyboardVisible = isKeyboardVisible
            )
        )

        // Step 6: User dismisses keyboard -> Append to Note button becomes visible for the non-blank Markdown response
        isKeyboardVisible = false
        assertTrue(
            "Append button must become visible once keyboard is dismissed and non-blank response is ready",
            AiPanelLayoutPolicy.shouldShowAppendButton(
                response = aiResponse,
                isLoading = coordinator.uiState.value.aiLoading,
                isKeyboardVisible = isKeyboardVisible
            )
        )
        assertFalse(
            "Append button must stay hidden if loading were active",
            AiPanelLayoutPolicy.shouldShowAppendButton(
                response = aiResponse,
                isLoading = true,
                isKeyboardVisible = isKeyboardVisible
            )
        )

        // User taps Append to Note -> Markdown response is appended cleanly to note body
        coordinator.appendToBody(aiResponse)
        val updatedNote = repo.getNoteById(note.id)!!
        assertTrue(updatedNote.body.contains("Testing keyboard-safe AI Assistant panel."))
        assertTrue(updatedNote.body.contains("**IdeaNotes Pro**"))
    }

    // =========================================================================
    // E2E JOURNEY 13 (v2.10.0):
    // Stylus Pro Extension (Lenovo Pen & Remote Control Shortcuts, Selective
    // Easy Jot Guard, Extension Opt-Out) + Obsidian Dark Canvas Contract Flow
    // =========================================================================

    private fun resolveAppDir(): File {
        val userDir = File(System.getProperty("user.dir") ?: ".")
        return when {
            File(userDir, "src/main/java/com/ideanotes/pro").isDirectory -> userDir
            File(userDir, "app/src/main/java/com/ideanotes/pro").isDirectory -> File(userDir, "app")
            else -> userDir
        }
    }

    private fun resolveProjectRoot(): File {
        val appDir = resolveAppDir()
        return if (File(appDir, "settings.gradle.kts").isFile) {
            appDir
        } else {
            appDir.parentFile ?: appDir
        }
    }

    @Test
    fun e2eJourney13_v2100StylusProExtensionAndObsidianDarkCanvas_endToEndFlow() = runTest {
        // Step 1: User starts with default core extensions -> STYLUS_PRO is active by default
        var enabledCoreIds = CoreExtensionId.defaultEnabledIds()
        assertTrue(
            "STYLUS_PRO must be enabled by default in CoreExtensionId.defaultEnabledIds()",
            CoreExtensionId.STYLUS_PRO.id in enabledCoreIds
        )
        assertEquals("stylus_pro", CoreExtensionId.STYLUS_PRO.id)
        assertTrue(CoreExtensionId.STYLUS_PRO.defaultEnabled)
        assertEquals(CoreExtensionId.STYLUS_PRO, CoreExtensionId.fromId("stylus_pro"))

        // Wire coordinator + in-memory repository to exercise real note + paged + undo state
        val repo = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(
            repository = repo,
            recognizer = ScriptedRecognizer { Result.success("") },
            aiService = StubAiService()
        )
        val note = coordinator.createNewNote(
            initialTitle = "Lenovo Pen Study Session",
            initialBody = "Obsidian dark canvas hardware shortcut check.",
            folder = "Study"
        )
        assertFalse("Note starts in continuous scroll mode", coordinator.uiState.value.isPaged)

        // Commit a stroke so Stylus UNDO_STROKE can undo it end-to-end
        val sampleStroke = makeStroke(
            pts = listOf(100f to 120f, 180f to 125f),
            startTimeMs = 1000L
        )
        coordinator.addStroke(sampleStroke)
        assertEquals(1, coordinator.uiState.value.strokes.size)

        // Step 2: Lenovo Pen primary, secondary, and tail buttons in continuous mode
        var stylusProEnabled = CoreExtensionId.STYLUS_PRO.id in enabledCoreIds
        var isPaged = coordinator.uiState.value.isPaged
        assertEquals(
            StylusHardwareAction.TOGGLE_PEN_ERASER,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY,
                stylusProEnabled = stylusProEnabled,
                isPagedMode = isPaged,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.UNDO_STROKE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_SECONDARY,
                stylusProEnabled = stylusProEnabled,
                isPagedMode = isPaged,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.UNDO_STROKE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TAIL,
                stylusProEnabled = stylusProEnabled,
                isPagedMode = isPaged,
                isTextInputFocused = false
            )
        )
        assertNull(
            "Unmapped tertiary stylus button must return null",
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TERTIARY,
                stylusProEnabled = stylusProEnabled,
                isPagedMode = isPaged,
                isTextInputFocused = false
            )
        )
        assertNull(
            "Volume down must not hijack media volume in continuous (non-paged) mode",
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_VOLUME_DOWN,
                stylusProEnabled = stylusProEnabled,
                isPagedMode = isPaged,
                isTextInputFocused = false
            )
        )

        // Dispatch UNDO_STROKE action into NotesCoordinator and verify stroke is undone
        coordinator.undoStroke()
        assertEquals(0, coordinator.uiState.value.strokes.size)

        // Step 3: User switches to paged study mode -> Remote Control page/volume buttons navigate pages
        coordinator.togglePagedMode()
        isPaged = coordinator.uiState.value.isPaged
        assertTrue("Note must now be in paged study mode", isPaged)

        assertEquals(
            StylusHardwareAction.NEXT_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_DOWN,
                stylusProEnabled = stylusProEnabled,
                isPagedMode = isPaged,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.NEXT_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_VOLUME_DOWN,
                stylusProEnabled = stylusProEnabled,
                isPagedMode = isPaged,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.PREVIOUS_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_UP,
                stylusProEnabled = stylusProEnabled,
                isPagedMode = isPaged,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.PREVIOUS_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_VOLUME_UP,
                stylusProEnabled = stylusProEnabled,
                isPagedMode = isPaged,
                isTextInputFocused = false
            )
        )

        // Step 4: User focuses AI composer / note title (isTextInputFocused = true, allowing Easy Jot)
        // -> volume/page buttons return null so typing/media is never hijacked, while stylus primary
        // button still toggles pen/eraser
        assertNull(
            "PAGE_DOWN must yield when text input is focused",
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_DOWN,
                stylusProEnabled = stylusProEnabled,
                isPagedMode = isPaged,
                isTextInputFocused = true
            )
        )
        assertNull(
            "PAGE_UP must yield when text input is focused",
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_UP,
                stylusProEnabled = stylusProEnabled,
                isPagedMode = isPaged,
                isTextInputFocused = true
            )
        )
        assertNull(
            "VOLUME_DOWN must yield when text input is focused",
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_VOLUME_DOWN,
                stylusProEnabled = stylusProEnabled,
                isPagedMode = isPaged,
                isTextInputFocused = true
            )
        )
        assertNull(
            "VOLUME_UP must yield when text input is focused",
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_VOLUME_UP,
                stylusProEnabled = stylusProEnabled,
                isPagedMode = isPaged,
                isTextInputFocused = true
            )
        )
        assertEquals(
            "Stylus primary button must still toggle pen/eraser even when text input is focused",
            StylusHardwareAction.TOGGLE_PEN_ERASER,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY,
                stylusProEnabled = stylusProEnabled,
                isPagedMode = isPaged,
                isTextInputFocused = true
            )
        )
        assertEquals(
            "Stylus secondary button must still undo even when text input is focused",
            StylusHardwareAction.UNDO_STROKE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_SECONDARY,
                stylusProEnabled = stylusProEnabled,
                isPagedMode = isPaged,
                isTextInputFocused = true
            )
        )

        // Step 5: User disables STYLUS_PRO in Extensions Hub -> all hardware shortcuts immediately return null
        enabledCoreIds = enabledCoreIds - CoreExtensionId.STYLUS_PRO.id
        stylusProEnabled = CoreExtensionId.STYLUS_PRO.id in enabledCoreIds
        assertFalse("STYLUS_PRO must be disabled after opt-out", stylusProEnabled)

        val allMappedKeyCodes = listOf(
            StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY,
            StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_SECONDARY,
            StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TAIL,
            StylusShortcutRouter.KEYCODE_PAGE_DOWN,
            StylusShortcutRouter.KEYCODE_PAGE_UP,
            StylusShortcutRouter.KEYCODE_VOLUME_DOWN,
            StylusShortcutRouter.KEYCODE_VOLUME_UP
        )
        for (keyCode in allMappedKeyCodes) {
            assertNull(
                "Keycode $keyCode must return null when STYLUS_PRO is disabled (paged=true)",
                StylusShortcutRouter.resolveAction(
                    keyCode = keyCode,
                    stylusProEnabled = false,
                    isPagedMode = true,
                    isTextInputFocused = false
                )
            )
            assertNull(
                "Keycode $keyCode must return null when STYLUS_PRO is disabled (paged=false)",
                StylusShortcutRouter.resolveAction(
                    keyCode = keyCode,
                    stylusProEnabled = false,
                    isPagedMode = false,
                    isTextInputFocused = false
                )
            )
        }

        // Step 6: Verify Obsidian Dark canvas pure-Kotlin contrast invariants and UnifiedNoteCanvas / IdeaNotesScreen contracts
        val obsidianCanvasPaperBg = 0xFF1A1A1EL
        val obsidianDeskGapBg = 0xFF0E1015L
        val darkPaperTextContrast = EInkPalette.contrastRatio(ObsidianDarkPalette.TEXT_PRIMARY, obsidianCanvasPaperBg)
        assertTrue(
            "Obsidian Dark canvas text (#E6E6EA on #1A1A1E) must meet WCAG AAA >= 7.0 (actual=$darkPaperTextContrast)",
            darkPaperTextContrast >= 7.0
        )
        assertTrue(
            "Paged desk gap must be darker than Obsidian Dark paper sheet",
            EInkPalette.relativeLuminance(obsidianDeskGapBg) < EInkPalette.relativeLuminance(obsidianCanvasPaperBg)
        )
        assertTrue(
            "Obsidian Dark paper sheet must sit below elevated matte surfaces",
            EInkPalette.relativeLuminance(obsidianCanvasPaperBg) < EInkPalette.relativeLuminance(ObsidianDarkPalette.BG_ELEVATED)
        )

        val appDir = resolveAppDir()
        val unifiedCanvasSrc = File(appDir, "src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt").readText()
        assertTrue(
            "UnifiedNoteCanvas.kt must derive isDarkPaper from PaperTemplate.DARK or darkMode without eInkMode",
            unifiedCanvasSrc.contains("val isDarkPaper = AdaptiveInkColorPolicy.resolveIsDarkPaper(")
        )
        assertTrue(
            "UnifiedNoteCanvas.kt drawPaperTemplate must use Obsidian Dark charcoal surface #1A1A1E",
            unifiedCanvasSrc.contains("val useObsidianDark = AdaptiveInkColorPolicy.resolveIsDarkPaper(") &&
                unifiedCanvasSrc.contains("useObsidianDark -> Color(0xFF1A1A1E)")
        )
        assertTrue(
            "UnifiedNoteCanvas.kt must render high-contrast #E6E6EA body text on dark paper",
            unifiedCanvasSrc.contains("isDarkPaper -> Color(0xFFE6E6EA)")
        )
        assertTrue(
            "UnifiedNoteCanvas.kt must disable Android auto-handwriting (Easy Jot) on the ink canvas surface",
            unifiedCanvasSrc.contains("isAutoHandwritingEnabled = false")
        )

        val ideaNotesScreenSrc = File(appDir, "src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        assertTrue(
            "IdeaNotesScreen.kt must accept darkMode and hardwareToggleEraserTrigger parameters",
            ideaNotesScreenSrc.contains("darkMode: Boolean = false") &&
                ideaNotesScreenSrc.contains("hardwareToggleEraserTrigger: Int = 0")
        )
        assertTrue(
            "IdeaNotesScreen.kt must forward darkMode and hardwareToggleEraserTrigger into UnifiedNoteCanvas",
            ideaNotesScreenSrc.contains("darkMode = darkMode,") &&
                ideaNotesScreenSrc.contains("hardwareToggleEraserTrigger = hardwareToggleEraserTrigger,")
        )

        // Ensure the created study note remained intact and persisted in paged mode
        val persistedNote = repo.getNoteById(note.id)!!
        assertTrue(persistedNote.isPaged)
        assertTrue(persistedNote.body.contains("Obsidian dark canvas"))
    }

    // =========================================================================
    // E2E JOURNEY 14 (STORY-01):
    // Multi-Module Boundary & Full Workflow (:core:model, :core:designsystem,
    // :feature:ink, :feature:ai, :feature:extensions, :feature:canvas-objects, :app)
    // =========================================================================

    @Test
    fun e2eJourney14_story01MultiModuleBoundaryAndFullWorkflow_endToEndFlow() = runTest {
        // Step 1: Wire full cross-module stack (:core:model + :feature:ink + :feature:ai + :app)
        val repo = InMemoryNoteRepository()
        val settingsState = MutableStateFlow(
            AppSettings(
                geminiApiKey = "dummy-gemini-test-22",
                preferredModel = DEFAULT_GEMINI_MODEL,
                aiBackendMode = AiBackendMode.GEMINI_CLOUD,
                cloudProvider = CloudAiProvider.GEMINI,
                activeLocalModelId = null,
                webSearchEnabled = false
            )
        )
        val settingsStore = object : AppSettingsProvider {
            override val settings: StateFlow<AppSettings> = settingsState.asStateFlow()
            override fun getGeminiApiKey(): String = settingsState.value.geminiApiKey
            override fun setGeminiApiKey(apiKey: String) {
                settingsState.value = settingsState.value.copy(geminiApiKey = apiKey.trim())
            }
            override fun getPreferredModel(): String = settingsState.value.preferredModel
            override fun setPreferredModel(model: String) {
                settingsState.value = settingsState.value.copy(preferredModel = model.trim())
            }
            override fun getAiBackendMode(): AiBackendMode = settingsState.value.aiBackendMode
            override fun setAiBackendMode(mode: AiBackendMode) {
                settingsState.value = settingsState.value.copy(aiBackendMode = mode)
            }
            override fun getActiveLocalModelId(): String? = settingsState.value.activeLocalModelId
            override fun setActiveLocalModelId(modelId: String?) {
                settingsState.value = settingsState.value.copy(activeLocalModelId = modelId)
            }
            override fun recordBackup(uri: String?, timestampMillis: Long) {
                settingsState.value = settingsState.value.copy(
                    lastBackupUri = uri,
                    lastBackupAtMillis = timestampMillis
                )
            }
            override fun getCloudProvider(): CloudAiProvider = settingsState.value.cloudProvider
            override fun setCloudProvider(provider: CloudAiProvider) {
                settingsState.value = settingsState.value.copy(cloudProvider = provider)
            }
            override fun getCloudBaseUrl(): String = settingsState.value.cloudBaseUrl
            override fun setCloudBaseUrl(baseUrl: String) {
                settingsState.value = settingsState.value.copy(cloudBaseUrl = baseUrl.trim())
            }
            override fun isWebSearchEnabled(): Boolean = settingsState.value.webSearchEnabled
            override fun setWebSearchEnabled(enabled: Boolean) {
                settingsState.value = settingsState.value.copy(webSearchEnabled = enabled)
            }
        }

        val capturedModels = mutableListOf<String>()
        val aiSummaryReply = "Modular architecture verified across 7 Gradle modules."
        val geminiResponseJson = JSONObject().apply {
            put(
                "candidates",
                org.json.JSONArray().put(
                    JSONObject().apply {
                        put(
                            "content",
                            JSONObject().apply {
                                put(
                                    "parts",
                                    org.json.JSONArray().put(JSONObject().put("text", aiSummaryReply))
                                )
                            }
                        )
                    }
                )
            )
        }.toString()

        val mockHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val model = req.url.toString().substringAfter("/models/").substringBefore(":generateContent")
                capturedModels.add(model)
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(geminiResponseJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val geminiClient = GeminiAssistantClient(
            apiKeyProvider = { settingsStore.getGeminiApiKey() },
            modelProvider = { settingsStore.getPreferredModel() },
            httpClient = mockHttpClient,
            webSearchEnabledProvider = { settingsStore.isWebSearchEnabled() },
            clockMillisProvider = { 1_765_000_000_000L }
        )
        val unusedOpenAiClient = StubAiService(
            askHandler = { _, _, _ -> Result.failure(AssertionError("OpenAI client should not be called for Gemini")) }
        )
        val cloudDispatcher = CloudAiDispatcher(
            providerProvider = { settingsStore.getCloudProvider() },
            geminiClient = geminiClient,
            openAiClient = unusedOpenAiClient
        )
        val localClient = StubAiService(
            askHandler = { _, _, _ -> Result.failure(AssertionError("Local AI should not be called in Cloud mode")) }
        )
        val routingAi = RoutingAiAssistantClient(
            localClient = localClient,
            cloudClient = cloudDispatcher,
            backendModeProvider = { settingsStore.getAiBackendMode() },
            isLocalModelInstalledProvider = { settingsStore.getActiveLocalModelId() != null },
            hasCloudApiKeyProvider = { settingsStore.settings.value.hasCloudConfig },
            webSearchEnabledProvider = { settingsStore.isWebSearchEnabled() },
            usesNativeCloudWebSearchProvider = { settingsStore.getCloudProvider() == CloudAiProvider.GEMINI },
            currentDateProvider = { "Sunday, December 13, 2026" },
            cloudProviderNameProvider = { settingsStore.getCloudProvider().displayName }
        )

        val recognizer = ScriptedRecognizer { strokes ->
            if (strokes.isEmpty()) Result.success("") else Result.success("Modular Ink")
        }
        val coordinator = NotesCoordinator(
            repository = repo,
            recognizer = recognizer,
            aiService = routingAi
        )

        // Note creation (:app)
        val note = coordinator.createNewNote(
            initialTitle = "STORY-01 Modularization E2E",
            initialBody = "Initial architecture note.",
            folder = "Architecture"
        )
        assertEquals("STORY-01 Modularization E2E", coordinator.uiState.value.title)
        assertEquals("Architecture", repo.getNoteById(note.id)!!.folder)

        // Step 2: Ink stroke creation + codec round-trip (:core:model) + handwriting preview (:feature:ink)
        val stroke1 = wordStroke(160f, 200f, startTimeMs = 1000L)
        val stroke2 = wordStroke(240f, 200f, startTimeMs = 1200L)
        coordinator.addStroke(stroke1)
        coordinator.addStroke(stroke2)
        assertEquals(2, coordinator.uiState.value.strokes.size)

        val encodedStrokes = StrokeJsonCodec.encode(coordinator.uiState.value.strokes)
        val decodedStrokes = StrokeJsonCodec.decode(encodedStrokes)
        assertEquals(2, decodedStrokes.size)

        val ocrPreview = coordinator.refreshHandwritingPreview()
        assertTrue("Handwriting preview via :feature:ink must succeed", ocrPreview.isSuccess)
        assertEquals("Modular Ink", coordinator.uiState.value.liveHandwritingPreview)
        assertEquals(1, recognizer.calls.size)

        // Step 3: Stylus hardware undo (:core:model StylusShortcutRouter -> :app NotesCoordinator)
        assertEquals(
            StylusHardwareAction.TOGGLE_PEN_ERASER,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY,
                stylusProEnabled = true,
                isPagedMode = false,
                isTextInputFocused = false
            )
        )
        val undoAction = StylusShortcutRouter.resolveAction(
            keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_SECONDARY,
            stylusProEnabled = true,
            isPagedMode = false,
            isTextInputFocused = false
        )
        assertEquals(StylusHardwareAction.UNDO_STROKE, undoAction)
        coordinator.undoStroke()
        assertEquals("Stylus hardware undo must remove the latest stroke", 1, coordinator.uiState.value.strokes.size)

        // Step 4: Theme switch across :core:designsystem (Standard -> E-Ink Warm -> Obsidian Dark)
        var displayPrefs = WorkspaceDisplayPrefs()
        assertFalse(displayPrefs.eInkMode)
        displayPrefs = displayPrefs.toggleEInk()
        assertTrue(displayPrefs.eInkMode)
        val activeTone = EInkTone.PAPER.next()
        assertEquals(EInkTone.WARM, activeTone)
        val eInkContrast = EInkPalette.contrastRatio(EInkPalette.INK_PRIMARY, activeTone.paperBg)
        assertTrue("E-Ink Warm contrast must meet WCAG AAA >= 7.0 (actual=$eInkContrast)", eInkContrast >= 7.0)

        displayPrefs = displayPrefs.toggleEInk()
        assertFalse("Switching back from E-Ink enables standard/Obsidian Dark canvas", displayPrefs.eInkMode)
        val obsidianContrast = EInkPalette.contrastRatio(ObsidianDarkPalette.TEXT_PRIMARY, ObsidianDarkPalette.BG_CANVAS)
        assertTrue("Obsidian Dark contrast must meet WCAG AAA >= 7.0 (actual=$obsidianContrast)", obsidianContrast >= 7.0)

        // Step 5: AI settings contract (:core:model) + Gemini request & dispatch (:feature:ai)
        assertEquals(DEFAULT_GEMINI_MODEL, settingsStore.getPreferredModel())
        assertTrue(settingsStore.settings.value.hasCloudConfig)

        val aiResult = coordinator.askAi("Summarize module boundaries")
        assertTrue("AI request through :feature:ai must succeed", aiResult.isSuccess)
        assertEquals(aiSummaryReply, coordinator.uiState.value.aiResponse)
        assertEquals(listOf(DEFAULT_GEMINI_MODEL), capturedModels)
        coordinator.appendToBody(coordinator.uiState.value.aiResponse)

        // Switching provider to CUSTOM_OPENAI satisfies AppSettings contract without an API key
        settingsStore.setGeminiApiKey("")
        settingsStore.setCloudProvider(CloudAiProvider.CUSTOM_OPENAI)
        assertEquals(CloudAiProvider.CUSTOM_OPENAI.defaultBaseUrl, settingsStore.settings.value.effectiveCloudBaseUrl)
        assertTrue(
            "CUSTOM_OPENAI must report hasCloudConfig=true even with blank API key",
            settingsStore.settings.value.hasCloudConfig
        )

        // Step 6: Extension check (:core:model + :feature:extensions) & Canvas Objects (:feature:canvas-objects)
        val defaultExtensions = CoreExtensionId.defaultEnabledIds()
        assertTrue(CoreExtensionId.STYLUS_PRO.id in defaultExtensions)
        assertTrue(CoreExtensionId.POMODORO_TIMER.id in defaultExtensions)
        assertEquals("25:00", formatCountdown(PomodoroMode.CLASSIC.focusMinutes * 60))
        assertEquals("50:00", formatCountdown(PomodoroMode.DEEP.focusMinutes * 60))
        assertNull(
            "Disabling STYLUS_PRO must disable stylus hardware undo routing",
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_SECONDARY,
                stylusProEnabled = false,
                isPagedMode = false,
                isTextInputFocused = false
            )
        )

        val clampedPos = ImageTransformHelper.clampPosition(x = -25f, y = -10f, maxWidthPx = 800f)
        assertEquals(0f to 0f, clampedPos)
        val clampedSize = ImageTransformHelper.clampSizeDp(widthDp = 50f, heightDp = 1200f)
        assertEquals(ImageTransformHelper.DEFAULT_MIN_WIDTH_DP to ImageTransformHelper.DEFAULT_MAX_HEIGHT_DP, clampedSize)
        val normalizedCrop = CropRect(left = 0.8f, top = 0.9f, right = 0.2f, bottom = 0.1f).normalized()
        assertTrue(normalizedCrop.width >= CropRect.MIN_CROP_SPAN)
        assertTrue(normalizedCrop.height >= CropRect.MIN_CROP_SPAN)

        val bestTranscript = VoiceDictationHelper.selectBestTranscript(
            candidates = listOf("rough draft", "Final modularization check passed"),
            confidenceScores = floatArrayOf(0.42f, 0.96f)
        )
        assertEquals("Final modularization check passed", bestTranscript)
        coordinator.appendToBody(bestTranscript!!)

        val finalNote = repo.getNoteById(note.id)!!
        assertTrue(finalNote.body.contains("Initial architecture note."))
        assertTrue(finalNote.body.contains(aiSummaryReply))
        assertTrue(finalNote.body.contains("Final modularization check passed"))

        // Step 7: Verify physical multi-module boundaries on disk
        val rootDir = resolveProjectRoot()
        val settingsGradle = File(rootDir, "settings.gradle.kts").readText()
        val expectedModules = listOf(
            ":core:model",
            ":core:designsystem",
            ":feature:ink",
            ":feature:canvas-objects",
            ":feature:ai",
            ":feature:extensions",
            ":app"
        )
        for (module in expectedModules) {
            assertTrue("settings.gradle.kts must include $module", settingsGradle.contains("\"$module\""))
        }

        val expectedModuleFiles = listOf(
            "core/model/src/main/java/com/ideanotes/pro/cloud/AppSettingsContract.kt",
            "core/designsystem/src/main/java/com/ideanotes/pro/ui/EInkTheme.kt",
            "feature/ink/src/main/java/com/ideanotes/pro/ink/HandwritingRecognizer.kt",
            "feature/ai/src/main/java/com/ideanotes/pro/ai/GeminiAssistantClient.kt",
            "feature/extensions/src/main/java/com/ideanotes/pro/ui/PomodoroTimerPill.kt",
            "feature/canvas-objects/src/main/java/com/ideanotes/pro/media/ImageTransformHelper.kt",
            "app/src/main/java/com/ideanotes/pro/ui/NotesCoordinator.kt"
        )
        for (relPath in expectedModuleFiles) {
            assertTrue("Expected STORY-01 module file at $relPath", File(rootDir, relPath).isFile)
        }
    }

    private class Story02InMemorySharedPreferences : SharedPreferences {
        private val data = LinkedHashMap<String, Any?>()
        private val listeners = mutableSetOf<SharedPreferences.OnSharedPreferenceChangeListener>()

        override fun getAll(): MutableMap<String, *> = LinkedHashMap(data)

        override fun getString(key: String?, defValue: String?): String? =
            (data[key] as? String) ?: defValue

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (data[key] as? Set<String>)?.toMutableSet() ?: defValues

        override fun getInt(key: String?, defValue: Int): Int =
            (data[key] as? Int) ?: defValue

        override fun getLong(key: String?, defValue: Long): Long =
            (data[key] as? Long) ?: defValue

        override fun getFloat(key: String?, defValue: Float): Float =
            (data[key] as? Float) ?: defValue

        override fun getBoolean(key: String?, defValue: Boolean): Boolean =
            (data[key] as? Boolean) ?: defValue

        override fun contains(key: String?): Boolean = data.containsKey(key)

        override fun edit(): SharedPreferences.Editor = EditorImpl()

        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) {
            if (listener != null) listeners.add(listener)
        }

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) {
            if (listener != null) listeners.remove(listener)
        }

        private inner class EditorImpl : SharedPreferences.Editor {
            private val pending = LinkedHashMap<String, Any?>()
            private val removals = mutableSetOf<String>()
            private var clearAll = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor {
                if (key != null) {
                    if (value == null) {
                        removals.add(key)
                        pending.remove(key)
                    } else {
                        pending[key] = value
                        removals.remove(key)
                    }
                }
                return this
            }

            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor {
                if (key != null) {
                    if (values == null) {
                        removals.add(key)
                        pending.remove(key)
                    } else {
                        pending[key] = values.toSet()
                        removals.remove(key)
                    }
                }
                return this
            }

            override fun putInt(key: String?, value: Int): SharedPreferences.Editor {
                if (key != null) {
                    pending[key] = value
                    removals.remove(key)
                }
                return this
            }

            override fun putLong(key: String?, value: Long): SharedPreferences.Editor {
                if (key != null) {
                    pending[key] = value
                    removals.remove(key)
                }
                return this
            }

            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor {
                if (key != null) {
                    pending[key] = value
                    removals.remove(key)
                }
                return this
            }

            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor {
                if (key != null) {
                    pending[key] = value
                    removals.remove(key)
                }
                return this
            }

            override fun remove(key: String?): SharedPreferences.Editor {
                if (key != null) {
                    removals.add(key)
                    pending.remove(key)
                }
                return this
            }

            override fun clear(): SharedPreferences.Editor {
                clearAll = true
                pending.clear()
                removals.clear()
                return this
            }

            override fun commit(): Boolean {
                apply()
                return true
            }

            override fun apply() {
                val changedKeys = mutableSetOf<String>()
                if (clearAll) {
                    changedKeys.addAll(data.keys)
                    data.clear()
                }
                for (key in removals) {
                    if (data.containsKey(key)) {
                        data.remove(key)
                        changedKeys.add(key)
                    }
                }
                for ((key, value) in pending) {
                    data[key] = value
                    changedKeys.add(key)
                }
                for (key in changedKeys) {
                    for (listener in listeners.toList()) {
                        listener.onSharedPreferenceChanged(this@Story02InMemorySharedPreferences, key)
                    }
                }
            }
        }
    }

    private class SpyingNoteRepository(
        private val delegate: InMemoryNoteRepository = InMemoryNoteRepository()
    ) : NoteRepository by delegate {
        var updateNoteCalls: Int = 0
        val getAttachmentsForNoteCalls = mutableListOf<Long>()
        var getAllAttachmentsSnapshotCalls: Int = 0

        override suspend fun updateNote(note: NoteEntity) {
            updateNoteCalls++
            delegate.updateNote(note)
        }

        override suspend fun getAttachmentsForNote(noteId: Long): List<AttachmentEntity> {
            getAttachmentsForNoteCalls.add(noteId)
            return delegate.getAttachmentsForNote(noteId)
        }

        override suspend fun getAllAttachmentsSnapshot(): List<AttachmentEntity> {
            getAllAttachmentsSnapshotCalls++
            return delegate.getAllAttachmentsSnapshot()
        }
    }

    // =========================================================================
    // E2E JOURNEY 15: STORY-02 Autosave, Atomic Restore, Encrypted Keys & Summaries
    // =========================================================================

    @Test
    fun e2eJourney15_story02AutosaveAtomicRestoreEncryptedKeysAndSummaries_endToEndFlow() = runTest {
        // Step 1: Legacy plaintext API key in SharedPreferences is transparently migrated
        // to "enc:v1:" AES-256-GCM ciphertext by AppSettingsStore + AesGcmApiKeyCipher,
        // and updating the key persists ciphertext only.
        val secretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val cipher = AesGcmApiKeyCipher { secretKey }
        val prefs = Story02InMemorySharedPreferences()
        val legacyPlainKey = "dummy-gemini-test-23"
        prefs.edit().putString("gemini_api_key", legacyPlainKey).apply()
        assertEquals(legacyPlainKey, prefs.getString("gemini_api_key", null))

        val settingsStore = AppSettingsStore(
            prefs = prefs,
            buildConfigApiKeyFallback = "",
            apiKeyCipher = cipher
        )

        assertEquals(legacyPlainKey, settingsStore.getGeminiApiKey())
        assertEquals(legacyPlainKey, settingsStore.settings.value.geminiApiKey)
        assertTrue(settingsStore.settings.value.isCustomApiKey)

        val migratedStoredValue = prefs.getString("gemini_api_key", null)
        assertNotNull("Migrated API key must remain stored in SharedPreferences", migratedStoredValue)
        assertTrue(
            "Migrated API key must use enc:v1: AES-GCM prefix",
            migratedStoredValue!!.startsWith(AesGcmApiKeyCipher.PREFIX)
        )
        assertFalse(
            "Migrated raw value must not contain plaintext legacy key",
            migratedStoredValue.contains(legacyPlainKey)
        )
        assertEquals(legacyPlainKey, cipher.decrypt(migratedStoredValue))

        val updatedPlainKey = "dummy-gemini-test-24"
        settingsStore.setGeminiApiKey(updatedPlainKey)
        assertEquals(updatedPlainKey, settingsStore.getGeminiApiKey())
        assertEquals(updatedPlainKey, settingsStore.settings.value.geminiApiKey)

        val updatedStoredValue = prefs.getString("gemini_api_key", null)
        assertNotNull(updatedStoredValue)
        assertTrue(
            "Updated API key must persist with enc:v1: prefix",
            updatedStoredValue!!.startsWith(AesGcmApiKeyCipher.PREFIX)
        )
        assertFalse(
            "Updated raw value must not contain plaintext key",
            updatedStoredValue.contains(updatedPlainKey)
        )
        assertFalse(
            "Updated ciphertext must differ from migrated ciphertext",
            updatedStoredValue == migratedStoredValue
        )
        assertEquals(updatedPlainKey, cipher.decrypt(updatedStoredValue))

        // Reloading a fresh AppSettingsStore from the same prefs decrypts the updated key seamlessly
        val reloadedSettingsStore = AppSettingsStore(
            prefs = prefs,
            buildConfigApiKeyFallback = "",
            apiKeyCipher = cipher
        )
        assertEquals(updatedPlainKey, reloadedSettingsStore.getGeminiApiKey())

        // Step 2: Create a note, add an ink stroke and a floating TEXT_BOX attachment,
        // then perform rapid in-memory typing verifying zero premature DB writes until
        // flushPendingAutosave().
        val spyingRepo = SpyingNoteRepository()
        var capturedAiTitle = ""
        var capturedAiBody = ""
        var capturedAiPrompt = ""
        val aiService = StubAiService(
            askHandler = { title, body, prompt ->
                capturedAiTitle = title
                capturedAiBody = body
                capturedAiPrompt = prompt
                Result.success("STORY-02 AI summary using scoped text box.")
            }
        )
        val recognizer = ScriptedRecognizer { Result.success("Ink preview") }
        val coordinator = NotesCoordinator(
            repository = spyingRepo,
            recognizer = recognizer,
            aiService = aiService
        )

        // Seed an unrelated note with its own TEXT_BOX to verify scoped lookup isolation in Step 4
        val otherNote = coordinator.createNewNote(
            initialTitle = "Unrelated Archive Note",
            initialBody = "Archive body.",
            folder = "Archive"
        )
        val otherBoxResult = coordinator.addTextBox(
            initialText = "Other-note private box that must never leak",
            posX = 32f,
            posY = 96f
        )
        assertTrue(otherBoxResult.isSuccess)

        val primaryNote = coordinator.createNewNote(
            initialTitle = "Initial Draft Title",
            initialBody = "Initial draft body.",
            folder = "Engineering"
        )
        val inkStroke = wordStroke(190f, 230f, startTimeMs = 1500L)
        coordinator.addStroke(inkStroke)
        assertEquals(1, coordinator.uiState.value.strokes.size)

        val textBoxContent = "Floating TEXT_BOX: AES-GCM + atomic backup + scoped AI"
        val textBoxResult = coordinator.addTextBox(
            initialText = textBoxContent,
            posX = 72f,
            posY = 184f
        )
        assertTrue("Adding floating TEXT_BOX attachment must succeed", textBoxResult.isSuccess)

        val dbWritesBeforeTyping = spyingRepo.updateNoteCalls

        // Rapid in-memory keystrokes must update UI state immediately with zero DB writes
        coordinator.updateTitleInMemory("STORY-02")
        coordinator.updateTitleInMemory("STORY-02 Perf")
        coordinator.updateTitleInMemory("STORY-02 Hardening Spec")
        coordinator.updateBodyInMemory("Line 1: Debounced typing")
        coordinator.updateBodyInMemory("Line 1: Debounced typing\nLine 2: Atomic restore")
        coordinator.updateBodyInMemory(
            "Line 1: Debounced typing\nLine 2: Atomic restore\nLine 3: Encrypted keys"
        )

        assertEquals("STORY-02 Hardening Spec", coordinator.uiState.value.title)
        assertEquals(
            "Line 1: Debounced typing\nLine 2: Atomic restore\nLine 3: Encrypted keys",
            coordinator.uiState.value.body
        )
        assertEquals(
            "Rapid in-memory typing must trigger zero premature DB writes",
            dbWritesBeforeTyping,
            spyingRepo.updateNoteCalls
        )
        assertEquals("Initial Draft Title", spyingRepo.getNoteById(primaryNote.id)!!.title)
        assertEquals("Initial draft body.", spyingRepo.getNoteById(primaryNote.id)!!.body)

        // Flushing pending autosave coalesces all in-memory edits into a single DB write
        coordinator.flushPendingAutosave()
        assertEquals(
            "flushPendingAutosave must perform exactly one coalesced DB write",
            dbWritesBeforeTyping + 1,
            spyingRepo.updateNoteCalls
        )
        val flushedEntity = spyingRepo.getNoteById(primaryNote.id)!!
        assertEquals("STORY-02 Hardening Spec", flushedEntity.title)
        assertEquals(
            "Line 1: Debounced typing\nLine 2: Atomic restore\nLine 3: Encrypted keys",
            flushedEntity.body
        )
        assertEquals(1, StrokeJsonCodec.decode(flushedEntity.inkStrokesJson).size)

        // Redundant flush with no new dirty edits must be a no-op
        coordinator.flushPendingAutosave()
        assertEquals(dbWritesBeforeTyping + 1, spyingRepo.updateNoteCalls)

        // Step 3: Observe repository.observeNoteSummaries() and verify lightweight NoteSummary
        // reflects flushed title/body/folder without inkStrokesJson.
        val summaries = spyingRepo.observeNoteSummaries().first()
        val primarySummary = summaries.firstOrNull { it.id == primaryNote.id }
        assertNotNull("observeNoteSummaries must emit the flushed note", primarySummary)
        assertEquals("STORY-02 Hardening Spec", primarySummary!!.title)
        assertEquals(
            "Line 1: Debounced typing\nLine 2: Atomic restore\nLine 3: Encrypted keys",
            primarySummary.body
        )
        assertEquals("Engineering", primarySummary.folder)
        assertFalse(primarySummary.isPinned)
        assertTrue(
            "NoteSummary must not declare inkStrokesJson field",
            NoteSummary::class.java.declaredFields.none { it.name == "inkStrokesJson" }
        )
        assertTrue(
            "Underlying NoteEntity retains inkStrokesJson separately from NoteSummary",
            NoteEntity::class.java.declaredFields.any { it.name == "inkStrokesJson" } &&
                flushedEntity.inkStrokesJson != "[]"
        )

        // Step 4: Run coordinator.askAi(...) and confirm scoped attachment lookup
        // (getAttachmentsForNote) supplies TEXT_BOX content without scanning all attachments.
        spyingRepo.getAttachmentsForNoteCalls.clear()
        val fullScansBeforeAi = spyingRepo.getAllAttachmentsSnapshotCalls

        val aiPrompt = "Summarize the STORY-02 hardening spec and floating box."
        val aiResult = coordinator.askAi(aiPrompt)
        assertTrue("coordinator.askAi must succeed", aiResult.isSuccess)
        assertEquals("STORY-02 AI summary using scoped text box.", coordinator.uiState.value.aiResponse)
        assertEquals(listOf(primaryNote.id), spyingRepo.getAttachmentsForNoteCalls)
        assertEquals(
            "askAi must use scoped getAttachmentsForNote instead of scanning all attachments",
            fullScansBeforeAi,
            spyingRepo.getAllAttachmentsSnapshotCalls
        )
        assertEquals("STORY-02 Hardening Spec", capturedAiTitle)
        assertEquals(aiPrompt, capturedAiPrompt)
        assertTrue(capturedAiBody.contains("Line 3: Encrypted keys"))
        assertTrue(capturedAiBody.contains("[Floating Text Boxes]"))
        assertTrue(capturedAiBody.contains(textBoxContent))
        assertFalse(
            "Scoped attachment lookup must not include other notes' TEXT_BOX content",
            capturedAiBody.contains("Other-note private box")
        )

        // Step 5: Export backup JSON, attempt corrupt & orphan-FK restores verifying existing
        // data survives untouched, then restore valid backup JSON and confirm full recovery.
        val validBackupJson = coordinator.createBackupJson()
        val inspectedMeta = BackupCodec.inspect(validBackupJson).getOrThrow()
        assertTrue("Exported backup checksum must verify", inspectedMeta.checksumVerified)
        assertEquals(2, inspectedMeta.noteCount)
        assertEquals(2, inspectedMeta.attachmentCount)

        val notesBeforeFailedRestores = spyingRepo.getAllNotesSnapshot()
        val attachmentsBeforeFailedRestores = spyingRepo.getAllAttachmentsSnapshot()

        // 5a: Corrupt / truncated JSON restore must fail cleanly without touching existing data
        val corruptRestoreResult = coordinator.restoreFromBackupJson("{corrupt-backup-payload")
        assertTrue("Corrupt backup JSON must fail restore", corruptRestoreResult.isFailure)
        assertEquals(notesBeforeFailedRestores, spyingRepo.getAllNotesSnapshot())
        assertEquals(attachmentsBeforeFailedRestores, spyingRepo.getAllAttachmentsSnapshot())

        // 5b: Checksum-valid backup JSON containing an orphan-FK attachment must roll back atomically
        val orphanFkBackupJson = BackupCodec.encode(
            notes = listOf(
                NoteEntity(
                    id = 500L,
                    title = "Rolled Back Note",
                    body = "Must never survive atomic rollback",
                    folder = "Temp"
                )
            ),
            attachments = listOf(
                AttachmentEntity(
                    id = 600L,
                    noteId = 999_999L,
                    type = AttachmentType.TEXT_BOX.name,
                    uriOrUrl = "Orphan FK attachment",
                    label = "Orphan"
                )
            )
        )
        val orphanRestoreResult = coordinator.restoreFromBackupJson(orphanFkBackupJson)
        assertTrue("Orphan-FK backup restore must fail atomically", orphanRestoreResult.isFailure)
        assertNull("Rolled-back note must not be committed", spyingRepo.getNoteById(500L))
        assertEquals(notesBeforeFailedRestores, spyingRepo.getAllNotesSnapshot())
        assertEquals(attachmentsBeforeFailedRestores, spyingRepo.getAllAttachmentsSnapshot())

        // 5c: Simulate losing the primary note (and its cascaded attachment), then restore the valid backup
        coordinator.deleteNote(flushedEntity)
        assertNull("Primary note must be deleted before restore verification", spyingRepo.getNoteById(primaryNote.id))
        assertTrue(spyingRepo.getAttachmentsForNote(primaryNote.id).isEmpty())

        val validRestoreResult = coordinator.restoreFromBackupJson(validBackupJson)
        assertTrue("Valid backup JSON restore must succeed", validRestoreResult.isSuccess)

        val restoredPrimary = spyingRepo.getNoteById(primaryNote.id)
        assertNotNull("Primary note must be recovered from backup", restoredPrimary)
        assertEquals("STORY-02 Hardening Spec", restoredPrimary!!.title)
        assertEquals(
            "Line 1: Debounced typing\nLine 2: Atomic restore\nLine 3: Encrypted keys",
            restoredPrimary.body
        )
        assertEquals("Engineering", restoredPrimary.folder)
        val restoredStrokes = StrokeJsonCodec.decode(restoredPrimary.inkStrokesJson)
        assertEquals("Ink stroke must be recovered from backup", 1, restoredStrokes.size)

        val restoredAttachments = spyingRepo.getAttachmentsForNote(primaryNote.id)
        assertEquals("Floating TEXT_BOX attachment must be recovered from backup", 1, restoredAttachments.size)
        assertEquals(AttachmentType.TEXT_BOX.name, restoredAttachments.first().type)
        assertEquals(textBoxContent, restoredAttachments.first().uriOrUrl)

        // Selecting the recovered note reloads its persisted strokes into the editor UI state
        val selectedRecovered = coordinator.selectNoteByIdAsync(primaryNote.id)
        assertNotNull(selectedRecovered)
        assertEquals(1, coordinator.uiState.value.strokes.size)
        assertEquals("STORY-02 Hardening Spec", coordinator.uiState.value.title)
        assertNotNull("Other note must remain intact after restore", spyingRepo.getNoteById(otherNote.id))
    }

    // -------------------------------------------------------------------------
    // E2E Journey 16: STORY-03 High-Refresh 144Hz Ink Physics, Culling & Prediction
    // -------------------------------------------------------------------------

    @Test
    fun e2eJourney16_story03HighRefreshInkPhysicsCullingAndPrediction_endToEndFlow() = runTest {
        val repo = InMemoryNoteRepository()
        val aiService = StubAiService()
        val recognizer = ScriptedRecognizer { Result.success("144Hz stylus test") }
        val coordinator = NotesCoordinator(
            repository = repo,
            recognizer = recognizer,
            aiService = aiService
        )

        // Step 1: Create note, switch paper template to PaperTemplate.DOTS, and verify
        // PaperViewportCuller culls off-screen dots on a scrolled multi-page canvas.
        val writingNote = coordinator.createNewNote(
            initialTitle = "STORY-03 144Hz Lenovo Tab Pen Plus Session",
            initialBody = "Variable-pressure ink physics & viewport culling validation.",
            folder = "Sketching"
        )
        coordinator.updatePaperTemplate(PaperTemplate.DOTS)
        assertEquals(PaperTemplate.DOTS, coordinator.uiState.value.paperTemplate)
        assertEquals(PaperTemplate.DOTS.name, repo.getNoteById(writingNote.id)?.paperTemplate)

        val dotStepPx = 48f
        val canvasWidthPx = 2_400f
        val multiPageHeightPx = 9_600f
        val visibleStartPx = 3_600f
        val visibleEndPx = 5_040f

        val yRange = PaperViewportCuller.computeLineRange(
            stepPx = dotStepPx,
            totalSpanPx = multiPageHeightPx,
            visibleStartPx = visibleStartPx,
            visibleEndPx = visibleEndPx,
            overscanSteps = 2
        )
        val xRange = PaperViewportCuller.computeLineRange(
            stepPx = dotStepPx,
            totalSpanPx = canvasWidthPx
        )
        assertFalse("Visible Y range must not be empty", yRange.isEmpty)
        assertFalse("Visible X range must not be empty", xRange.isEmpty)
        assertEquals("Off-screen top dot rows must be culled with 2-step overscan", 73, yRange.startIndex)
        assertEquals("Off-screen bottom dot rows must be culled with 2-step overscan", 107, yRange.endIndex)
        assertEquals(1, xRange.startIndex)
        assertEquals(50, xRange.endIndex)

        val fullDotCount = 200 * 50
        val culledDotCount = (yRange.endIndex - yRange.startIndex + 1) * (xRange.endIndex - xRange.startIndex + 1)
        assertTrue(
            "Viewport culler must skip >75% of off-screen dots on a scrolled multi-page canvas",
            culledDotCount < fullDotCount / 4
        )

        // Step 2: Stream 144Hz (~7ms interval) stylus samples through StylusMotionPredictor
        // with variable pressure (0.2f -> 1.1f -> 0.3f), verifying smooth look-ahead
        // prediction and clean reset on pen-up.
        val predictor = StylusMotionPredictor(lookAheadMs = 12L, maxExtrapolationPx = 48f)
        val pressures = listOf(0.2f, 0.35f, 0.6f, 0.85f, 1.1f, 0.95f, 0.7f, 0.45f, 0.3f)
        val recordedPoints = mutableListOf<InkPoint>()
        var previousPredictedX = Float.NEGATIVE_INFINITY
        var currentX = 120f
        var currentY = 3_720f
        val baseTimestampMs = 10_000L

        pressures.forEachIndexed { index, pressure ->
            val timestampMs = baseTimestampMs + index * 7L // ~144Hz sampling cadence
            val point = InkPoint(
                x = currentX,
                y = currentY,
                timestamp = timestampMs,
                pressure = pressure
            )
            recordedPoints.add(point)
            predictor.recordSample(point.x, point.y, point.timestamp, point.pressure)

            val predicted = predictor.predictNextPoint()
            if (index == 0) {
                assertNull("First sample alone must not produce a prediction", predicted)
            } else {
                assertNotNull("Sample #$index at 144Hz must produce a look-ahead prediction", predicted)
                val pred = predicted!!
                assertEquals(timestampMs + 12L, pred.timestamp)
                assertEquals(pressure, pred.pressure, 1e-4f)
                assertTrue("Predicted X must advance ahead of latest sample", pred.x > point.x)
                assertTrue(
                    "Predicted X must advance monotonically along the stroke",
                    pred.x > previousPredictedX
                )
                val extrapolationDist = hypot(pred.x - point.x, pred.y - point.y)
                assertTrue("Extrapolation distance must be positive", extrapolationDist > 0f)
                assertTrue(
                    "Extrapolation distance must remain bounded by maxExtrapolationPx",
                    extrapolationDist <= 48.001f
                )
                previousPredictedX = pred.x
            }

            // Smooth forward stylus glide with gentle curvature
            currentX += 14f + index * 0.5f
            currentY += 3.5f + index * 0.25f
        }

        // Pen-up resets predictor state cleanly with no residual velocity
        predictor.reset()
        assertNull("Predictor must return null immediately after pen-up reset", predictor.predictNextPoint())
        predictor.recordSample(x = 500f, y = 4_000f, timestampMs = 20_000L, pressure = 0.4f)
        assertNull(
            "Single sample of a new stroke after reset must not carry stale velocity",
            predictor.predictNextPoint()
        )

        // Step 3: Commit variable-pressure InkStroke to NotesCoordinator, verify
        // VariablePressureNib produces tapered widths, verify CommittedInkBitmapCache
        // caps backing memory at 4096px, and verify persistActiveNote -> selectNoteAsync
        // round-trip preserves all pressures intact.
        val variablePressureStroke = InkStroke(
            colorArgb = 0xFF1A1C1EL,
            strokeWidth = 6f,
            isHighlighter = false,
            points = recordedPoints
        )
        coordinator.addStroke(variablePressureStroke)
        assertEquals(1, coordinator.uiState.value.strokes.size)

        val segments = VariablePressureNib.buildVariablePressureSegments(variablePressureStroke)
        assertEquals(recordedPoints.size - 1, segments.size)
        val entryWidth = segments.first().width
        val peakWidth = segments.maxOf { it.width }
        val exitWidth = segments.last().width
        assertTrue(
            "Entry stroke width ($entryWidth) must taper narrower than peak width ($peakWidth)",
            entryWidth < peakWidth
        )
        assertTrue(
            "Exit stroke width ($exitWidth) must taper narrower than peak width ($peakWidth)",
            exitWidth < peakWidth
        )
        for (i in 0 until segments.lastIndex) {
            assertEquals(segments[i].x1, segments[i + 1].x0, 1e-4f)
            assertEquals(segments[i].y1, segments[i + 1].y0, 1e-4f)
        }

        val cappedSpec = CommittedInkBitmapCache.computeBackingSize(
            canvasWidthPx = canvasWidthPx.toInt(),
            canvasHeightPx = multiPageHeightPx.toInt()
        )
        assertEquals(
            "Tall multi-page backing height must be capped at 4096px",
            CommittedInkBitmapCache.MAX_BITMAP_DIM_PX,
            cappedSpec.bitmapHeight
        )
        assertEquals(1_024, cappedSpec.bitmapWidth)
        assertTrue("Downscale factor must be < 1f when exceeding 4096px", cappedSpec.scale < 1f)
        assertEquals(4_096f / 9_600f, cappedSpec.scale, 1e-5f)

        val unscaledSpec = CommittedInkBitmapCache.computeBackingSize(
            canvasWidthPx = 1_920,
            canvasHeightPx = 2_880
        )
        assertEquals(1_920, unscaledSpec.bitmapWidth)
        assertEquals(2_880, unscaledSpec.bitmapHeight)
        assertEquals(1f, unscaledSpec.scale, 1e-5f)

        // Switch away to a blank note, then reload the persisted note via selectNoteAsync
        coordinator.createNewNote(initialTitle = "Scratch Note", initialBody = "")
        assertTrue("Scratch note must start with zero strokes", coordinator.uiState.value.strokes.isEmpty())

        val persistedEntity = repo.getNoteById(writingNote.id)
        assertNotNull("Writing note must be persisted in repository", persistedEntity)
        coordinator.selectNoteAsync(persistedEntity!!)

        assertEquals(PaperTemplate.DOTS, coordinator.uiState.value.paperTemplate)
        assertEquals(1, coordinator.uiState.value.strokes.size)

        val reloadedStroke = coordinator.uiState.value.strokes.single()
        assertEquals(recordedPoints.size, reloadedStroke.points.size)
        recordedPoints.zip(reloadedStroke.points).forEach { (expected, actual) ->
            assertEquals(expected.x, actual.x, 1e-3f)
            assertEquals(expected.y, actual.y, 1e-3f)
            assertEquals(expected.timestamp, actual.timestamp)
            assertEquals(expected.pressure, actual.pressure, 1e-4f)
        }
        assertEquals(0.2f, reloadedStroke.points.first().pressure, 1e-4f)
        assertEquals(1.1f, reloadedStroke.points[4].pressure, 1e-4f)
        assertEquals(0.3f, reloadedStroke.points.last().pressure, 1e-4f)

        val reloadedSegments = VariablePressureNib.buildVariablePressureSegments(reloadedStroke)
        assertEquals(segments.size, reloadedSegments.size)
        segments.zip(reloadedSegments).forEach { (originalSeg, reloadedSeg) ->
            assertEquals(originalSeg.width, reloadedSeg.width, 1e-4f)
        }
    }

    // -------------------------------------------------------------------------
    // E2E Journey 17: STORY-04 Atomic Pinch/Pan/Fling, Transactional Eraser & Page Turns
    // -------------------------------------------------------------------------

    @Test
    fun e2eJourney17_story04AtomicPinchPanFlingTransactionalEraserAndPageTurns_endToEndFlow() = runTest {
        val repo = InMemoryNoteRepository()
        val aiService = StubAiService()
        val recognizer = ScriptedRecognizer { Result.success("Epic 2 canvas test") }
        val coordinator = NotesCoordinator(
            repository = repo,
            recognizer = recognizer,
            aiService = aiService
        )

        // Step 1: Create a note, switch to paged mode via togglePagedMode(), and draw 4 strokes.
        val pagedNote = coordinator.createNewNote(
            initialTitle = "STORY-04 Epic 2 Canvas Navigation & Eraser",
            initialBody = "Atomic pinch/pan/fling, transactional eraser, and page-turn shortcuts.",
            folder = "Notebooks"
        )
        assertFalse("New note should start in infinite scroll mode", coordinator.uiState.value.isPaged)
        coordinator.togglePagedMode()
        assertTrue("togglePagedMode must enable paged notebook mode", coordinator.uiState.value.isPaged)
        assertTrue("Paged mode must persist in repository", repo.getNoteById(pagedNote.id)?.isPaged == true)

        val stroke1 = InkStroke(
            colorArgb = 0xFF1A1C1EL,
            strokeWidth = 5f,
            points = listOf(
                InkPoint(100f, 100f, 1_000L, 0.5f),
                InkPoint(220f, 100f, 1_010L, 0.6f)
            )
        )
        val stroke2 = InkStroke(
            colorArgb = 0xFF1A1C1EL,
            strokeWidth = 5f,
            points = listOf(
                InkPoint(100f, 200f, 2_000L, 0.5f),
                InkPoint(220f, 200f, 2_010L, 0.6f)
            )
        )
        val stroke3 = InkStroke(
            colorArgb = 0xFF1A1C1EL,
            strokeWidth = 5f,
            points = listOf(
                InkPoint(100f, 300f, 3_000L, 0.5f),
                InkPoint(220f, 300f, 3_010L, 0.6f)
            )
        )
        val stroke4 = InkStroke(
            colorArgb = 0xFF1A1C1EL,
            strokeWidth = 5f,
            points = listOf(
                InkPoint(100f, 500f, 4_000L, 0.5f),
                InkPoint(220f, 500f, 4_010L, 0.6f)
            )
        )

        coordinator.addStroke(stroke1)
        coordinator.addStroke(stroke2)
        coordinator.addStroke(stroke3)
        coordinator.addStroke(stroke4)
        assertEquals(4, coordinator.uiState.value.strokes.size)

        // Step 2: Simulate a continuous eraser sweep (beginEraseTransaction -> erase 3 strokes
        // -> endEraseTransaction), verify 1 stroke remains, verify a single undoStroke()
        // restores all 4 strokes, and redoStroke() re-applies the erase cleanly.
        coordinator.beginEraseTransaction()
        assertEquals(1, coordinator.eraseAtInTransaction(160f, 100f, 24f))
        assertEquals(1, coordinator.eraseAtInTransaction(160f, 200f, 24f))
        assertEquals(1, coordinator.eraseAtInTransaction(160f, 300f, 24f))
        val committed = coordinator.endEraseTransaction()
        assertTrue("Transactional eraser sweep must commit a single undoable entry", committed)
        assertEquals(1, coordinator.uiState.value.strokes.size)
        assertEquals(500f, coordinator.uiState.value.strokes.single().points.first().y, 1e-3f)

        coordinator.undoStroke()
        assertEquals(
            "Single undoStroke() must restore all 4 strokes erased in the transaction",
            4,
            coordinator.uiState.value.strokes.size
        )
        assertTrue("Redo must become available after undoing eraser transaction", coordinator.uiState.value.canRedo)

        coordinator.redoStroke()
        assertEquals(
            "redoStroke() must re-apply the entire 3-stroke erase transaction cleanly",
            1,
            coordinator.uiState.value.strokes.size
        )
        assertEquals(500f, coordinator.uiState.value.strokes.single().points.first().y, 1e-3f)
        assertEquals(
            1,
            StrokeJsonCodec.decode(repo.getNoteById(pagedNote.id)!!.inkStrokesJson).size
        )

        // Step 3: Verify CanvasZoomHelper.computeAtomicPinchPan locks document focus during
        // simultaneous pinch + two-finger pan, and computeDampedFlingStep decays a 2D fling
        // smoothly to rest.
        val oldZoom = 1.0f
        val scaleFactor = 1.5f
        val oldScrollX = 200f
        val oldScrollY = 300f
        val prevFocusX = 400f
        val prevFocusY = 500f
        val currFocusX = 460f
        val currFocusY = 440f

        val docBefore = CanvasZoomHelper.screenToDoc(
            screenX = prevFocusX,
            screenY = prevFocusY,
            scrollX = oldScrollX,
            scrollY = oldScrollY,
            zoom = oldZoom
        )
        val pinchPan = CanvasZoomHelper.computeAtomicPinchPan(
            oldZoom = oldZoom,
            scaleFactor = scaleFactor,
            oldScrollX = oldScrollX,
            oldScrollY = oldScrollY,
            prevFocusX = prevFocusX,
            prevFocusY = prevFocusY,
            currFocusX = currFocusX,
            currFocusY = currFocusY,
            maxScrollX = 5_000f,
            maxScrollY = 10_000f
        )
        assertEquals(1.5f, pinchPan.newZoom, 1e-4f)
        assertEquals(440f, pinchPan.newScrollX, 1e-3f)
        assertEquals(760f, pinchPan.newScrollY, 1e-3f)

        val docAfter = CanvasZoomHelper.screenToDoc(
            screenX = currFocusX,
            screenY = currFocusY,
            scrollX = pinchPan.newScrollX,
            scrollY = pinchPan.newScrollY,
            zoom = pinchPan.newZoom
        )
        assertEquals("Atomic pinch+pan must lock document X under moving fingers", docBefore.first, docAfter.first, 1e-3f)
        assertEquals("Atomic pinch+pan must lock document Y under moving fingers", docBefore.second, docAfter.second, 1e-3f)

        val dtFrame = 1f / 144f
        var velocity = CanvasZoomHelper.computeDampedFlingStep(
            vx = 1_800f,
            vy = -1_200f,
            dtSeconds = dtFrame
        )
        var prevSpeed = hypot(1_800f, -1_200f)
        assertFalse("Initial high-velocity 2D fling step must not stop immediately", velocity.isStopped)
        var frames = 0
        while (!velocity.isStopped && frames < 300) {
            val currentSpeed = hypot(velocity.vx, velocity.vy)
            assertTrue(
                "2D fling speed must decay monotonically on frame $frames",
                currentSpeed < prevSpeed
            )
            prevSpeed = currentSpeed
            velocity = CanvasZoomHelper.computeDampedFlingStep(
                vx = velocity.vx,
                vy = velocity.vy,
                dtSeconds = dtFrame
            )
            frames++
        }
        assertTrue("2D damped fling must decay smoothly to rest", velocity.isStopped)
        assertEquals(0f, velocity.vx, 1e-6f)
        assertEquals(0f, velocity.vy, 1e-6f)
        assertTrue("Fling should run multiple frames before resting", frames in 10..299)

        // Step 4: Verify StylusShortcutRouter.resolveAction maps KEYCODE_PAGE_DOWN /
        // KEYCODE_PAGE_UP to NEXT_PAGE / PREVIOUS_PAGE when IME is closed, and suppresses
        // both when IME is open (isTextInputFocused = true).
        val isPaged = coordinator.uiState.value.isPaged
        assertEquals(
            StylusHardwareAction.NEXT_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_DOWN,
                stylusProEnabled = true,
                isPagedMode = isPaged,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.PREVIOUS_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_UP,
                stylusProEnabled = true,
                isPagedMode = isPaged,
                isTextInputFocused = false
            )
        )
        assertNull(
            "KEYCODE_PAGE_DOWN must be suppressed when IME is open",
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_DOWN,
                stylusProEnabled = true,
                isPagedMode = isPaged,
                isTextInputFocused = true
            )
        )
        assertNull(
            "KEYCODE_PAGE_UP must be suppressed when IME is open",
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_UP,
                stylusProEnabled = true,
                isPagedMode = isPaged,
                isTextInputFocused = true
            )
        )
    }

    // -------------------------------------------------------------------------
    // E2E Journey 18: STORY-05 Edge-to-Edge & E-Ink Modal Consistency
    // -------------------------------------------------------------------------

    @Test
    fun e2eJourney18_story05EdgeToEdgeAndEInkModalConsistency() {
        fun Color.toArgbLong(): Long {
            val a = (alpha * 255f).roundToInt().coerceIn(0, 255).toLong()
            val r = (red * 255f).roundToInt().coerceIn(0, 255).toLong()
            val g = (green * 255f).roundToInt().coerceIn(0, 255).toLong()
            val b = (blue * 255f).roundToInt().coerceIn(0, 255).toLong()
            return (a shl 24) or (r shl 16) or (g shl 8) or b
        }

        fun assertM3SurfaceAndErrorContrast(label: String, scheme: ColorScheme) {
            val surfaceContainers = listOf(
                "surfaceContainerLowest" to scheme.surfaceContainerLowest,
                "surfaceContainerLow" to scheme.surfaceContainerLow,
                "surfaceContainer" to scheme.surfaceContainer,
                "surfaceContainerHigh" to scheme.surfaceContainerHigh,
                "surfaceContainerHighest" to scheme.surfaceContainerHighest
            )
            surfaceContainers.forEach { (tokenName, containerColor) ->
                assertNotEquals("$label.$tokenName must be specified", Color.Unspecified, containerColor)
                val containerContrast = EInkPalette.contrastRatio(
                    fgArgb = scheme.onSurface.toArgbLong(),
                    bgArgb = containerColor.toArgbLong()
                )
                assertTrue(
                    "$label onSurface/$tokenName contrast ($containerContrast) must meet WCAG AA (>= 4.5)",
                    containerContrast >= 4.5
                )
            }

            assertNotEquals("$label.error must be specified", Color.Unspecified, scheme.error)
            assertNotEquals("$label.onError must be specified", Color.Unspecified, scheme.onError)
            assertNotEquals("$label.errorContainer must be specified", Color.Unspecified, scheme.errorContainer)
            assertNotEquals("$label.onErrorContainer must be specified", Color.Unspecified, scheme.onErrorContainer)

            val errorContrast = EInkPalette.contrastRatio(
                fgArgb = scheme.onError.toArgbLong(),
                bgArgb = scheme.error.toArgbLong()
            )
            assertTrue(
                "$label onError/error contrast ($errorContrast) must meet WCAG AA (>= 4.5)",
                errorContrast >= 4.5
            )

            val errorContainerContrast = EInkPalette.contrastRatio(
                fgArgb = scheme.onErrorContainer.toArgbLong(),
                bgArgb = scheme.errorContainer.toArgbLong()
            )
            assertTrue(
                "$label onErrorContainer/errorContainer contrast ($errorContainerContrast) must meet WCAG AA (>= 4.5)",
                errorContainerContrast >= 4.5
            )
        }

        // Step 1: Switch through ObsidianDarkColorScheme, PaperLightColorScheme,
        // EInkColorScheme, and all EInkTone.entries (PAPER, WARM, AMBER), validating
        // complete M3 surfaceContainer* & error* tokens and WCAG AA contrast (>= 4.5:1).
        val coreSchemes = listOf(
            "ObsidianDarkColorScheme" to ObsidianDarkColorScheme,
            "PaperLightColorScheme" to PaperLightColorScheme,
            "EInkColorScheme" to EInkColorScheme
        )
        coreSchemes.forEach { (label, scheme) ->
            assertM3SurfaceAndErrorContrast(label, scheme)
        }

        assertEquals(
            listOf(EInkTone.PAPER, EInkTone.WARM, EInkTone.AMBER),
            EInkTone.entries
        )
        EInkTone.entries.forEach { tone ->
            val toneScheme = eInkColorSchemeFor(tone)
            assertM3SurfaceAndErrorContrast("EInkTone.${tone.name}", toneScheme)
            assertEquals(Color(tone.paperBg), toneScheme.surfaceContainerLowest)
            assertEquals(Color(tone.paperBg), toneScheme.surfaceContainerLow)
            assertEquals(Color(tone.cardBg), toneScheme.surfaceContainer)
            assertEquals(Color(tone.surfaceVariant), toneScheme.surfaceContainerHigh)
            assertEquals(Color(tone.ruledLine), toneScheme.surfaceContainerHighest)
        }

        // Step 2: Cycle WorkspaceDisplayPrefs toggles (toggleEInk, toggleMinimalist) and
        // EInkTone.next(), verifying EInkDisplayState remains valid and consistent across
        // every transition.
        var prefs = WorkspaceDisplayPrefs()
        assertFalse(prefs.eInkMode)
        assertTrue(prefs.minimalistMode)

        var activeTone = EInkTone.PAPER
        val visitedTones = mutableListOf<EInkTone>()

        // Enable E-Ink, toggle minimalist mode off/on, and cycle through all tones + wrap-around
        prefs = prefs.toggleEInk()
        assertTrue("toggleEInk must enable E-Ink mode", prefs.eInkMode)
        assertTrue("toggleEInk must preserve minimalistMode", prefs.minimalistMode)

        prefs = prefs.toggleMinimalist()
        assertFalse("toggleMinimalist must disable minimalistMode", prefs.minimalistMode)
        assertTrue("toggleMinimalist must preserve eInkMode", prefs.eInkMode)

        repeat(EInkTone.entries.size) {
            visitedTones.add(activeTone)
            val displayState = EInkDisplayState(eInkMode = prefs.eInkMode, eInkTone = activeTone)
            assertTrue(displayState.eInkMode)
            assertEquals(activeTone, displayState.eInkTone)
            assertM3SurfaceAndErrorContrast(
                "ActiveDisplayState.${displayState.eInkTone.name}",
                eInkColorSchemeFor(displayState.eInkTone)
            )
            activeTone = activeTone.next()
        }

        assertEquals(
            "EInkTone.next() must visit PAPER -> WARM -> AMBER in order",
            listOf(EInkTone.PAPER, EInkTone.WARM, EInkTone.AMBER),
            visitedTones
        )
        assertEquals("EInkTone.next() must wrap back to PAPER", EInkTone.PAPER, activeTone)

        // Disable E-Ink and restore minimalist mode; EInkDisplayState reflects clean state
        prefs = prefs.toggleMinimalist().toggleEInk()
        assertFalse(prefs.eInkMode)
        assertTrue(prefs.minimalistMode)
        val restoredState = EInkDisplayState(eInkMode = prefs.eInkMode, eInkTone = activeTone)
        assertFalse(restoredState.eInkMode)
        assertEquals(EInkTone.PAPER, restoredState.eInkTone)
    }

    // -------------------------------------------------------------------------
    // E2E Journey 19: STORY-06 Floating Dock, Pill Toasts, Dictation Pill & Haptics
    // -------------------------------------------------------------------------

    @Test
    fun e2eJourney19_story06FloatingDockToastsAndHaptics() {
        // Step 1: Verify WorkspaceErgonomicsPolicy enforces 48dp accessible touch targets
        // and canonical floating dock / pill corner radii and toast auto-dismiss timing.
        assertEquals(48, WorkspaceErgonomicsPolicy.MIN_TOUCH_TARGET_DP)
        assertEquals(24, WorkspaceErgonomicsPolicy.FLOATING_DOCK_CORNER_DP)
        assertEquals(999, WorkspaceErgonomicsPolicy.PILL_CORNER_DP)
        assertEquals(2200L, WorkspaceErgonomicsPolicy.TOAST_AUTO_DISMISS_MS)

        assertFalse(WorkspaceErgonomicsPolicy.isAccessibleTouchTarget(36))
        assertFalse(WorkspaceErgonomicsPolicy.isAccessibleTouchTarget(47))
        assertTrue(WorkspaceErgonomicsPolicy.isAccessibleTouchTarget(48))
        assertTrue(WorkspaceErgonomicsPolicy.isAccessibleTouchTarget(56))

        assertEquals(48, WorkspaceErgonomicsPolicy.coerceTouchTargetDp(32))
        assertEquals(48, WorkspaceErgonomicsPolicy.coerceTouchTargetDp(48))
        assertEquals(64, WorkspaceErgonomicsPolicy.coerceTouchTargetDp(64))

        // Step 2: Confirm UnifiedNoteCanvas.kt wires the Minimalist floating icon dock,
        // 48dp minimum touch targets, anchored DropdownMenu color/stroke popover picker,
        // and LocalHapticFeedback tactile responses.
        val appDir = resolveAppDir()
        val unifiedCanvasSrc = File(appDir, "src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt").readText()
        assertTrue(
            "UnifiedNoteCanvas.kt must reference WorkspaceErgonomicsPolicy.MIN_TOUCH_TARGET_DP",
            unifiedCanvasSrc.contains("WorkspaceErgonomicsPolicy.MIN_TOUCH_TARGET_DP.dp")
        )
        assertTrue(
            "UnifiedNoteCanvas.kt must shape the floating icon dock with FLOATING_DOCK_CORNER_DP",
            unifiedCanvasSrc.contains("RoundedCornerShape(WorkspaceErgonomicsPolicy.FLOATING_DOCK_CORNER_DP.dp)")
        )
        assertTrue(
            "UnifiedNoteCanvas.kt must host the anchored DropdownMenu color/stroke popover picker",
            unifiedCanvasSrc.contains("DropdownMenu(") &&
                unifiedCanvasSrc.contains("expanded = showMinimalColorStrip")
        )
        assertTrue(
            "UnifiedNoteCanvas.kt must integrate LocalHapticFeedback and performHapticFeedback",
            unifiedCanvasSrc.contains("LocalHapticFeedback.current") &&
                unifiedCanvasSrc.contains("haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)")
        )

        // Step 3: Confirm IdeaNotesScreen.kt wires the floating pill toast, floating
        // dictation pill overlay (zero layout shift), and LocalHapticFeedback.
        val screenSrc = File(appDir, "src/main/java/com/ideanotes/pro/ui/IdeaNotesScreen.kt").readText()
        assertTrue(
            "IdeaNotesScreen.kt must render a floating pill SnackbarHost toast using PILL_CORNER_DP",
            Regex("""SnackbarHost\(\s*hostState\s*=\s*snackbarHostState[\s\S]{0,120}?\)""").containsMatchIn(screenSrc) &&
                screenSrc.contains("RoundedCornerShape(WorkspaceErgonomicsPolicy.PILL_CORNER_DP.dp)") &&
                screenSrc.contains("MaterialTheme.colorScheme.inverseSurface")
        )
        assertTrue(
            "IdeaNotesScreen.kt must render the floating dictation pill overlay with errorContainer",
            screenSrc.contains("visible = isDictating") &&
                screenSrc.contains("MaterialTheme.colorScheme.errorContainer") &&
                screenSrc.contains("Modifier.heightIn(min = 48.dp)")
        )
        assertTrue(
            "IdeaNotesScreen.kt must integrate LocalHapticFeedback and performHapticFeedback",
            screenSrc.contains("LocalHapticFeedback.current") &&
                screenSrc.contains("haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)")
        )
    }

    // -------------------------------------------------------------------------
    // E2E Journey 20: STORY-07 Paper-Aware Cards & Sampled Image Decoding
    // -------------------------------------------------------------------------

    @Test
    fun e2eJourney20_story07PaperAwareCardsAndSampledImages() {
        // Step 1: Validate ImageTransformHelper.computeSampleSize computes power-of-two
        // inSampleSize values bounded by MAX_DECODE_DIMENSION_PX (2048px).
        assertEquals(2048, ImageTransformHelper.MAX_DECODE_DIMENSION_PX)
        assertEquals(1, ImageTransformHelper.computeSampleSize(1024, 768))
        assertEquals(1, ImageTransformHelper.computeSampleSize(2048, 2048))
        assertEquals(2, ImageTransformHelper.computeSampleSize(4096, 3072))
        assertEquals(4, ImageTransformHelper.computeSampleSize(8192, 6144))
        assertEquals(8, ImageTransformHelper.computeSampleSize(10000, 5000))
        assertEquals(1, ImageTransformHelper.computeSampleSize(0, 4096))
        assertEquals(1, ImageTransformHelper.computeSampleSize(-100, 4096))
        assertEquals(1, ImageTransformHelper.computeSampleSize(4096, 3072, maxDimPx = 0))

        // Step 2: Validate ImageTransformHelper.clampSizePreservingAspect enforces min/max
        // bounds while preserving aspect ratios and safely falling back on invalid ratios.
        val (w16x9, h16x9) = ImageTransformHelper.clampSizePreservingAspect(
            widthDp = 480f,
            heightDp = 270f,
            aspectRatio = 16f / 9f
        )
        assertEquals(480f, w16x9, 1e-3f)
        assertEquals(270f, h16x9, 1e-3f)
        assertEquals(16f / 9f, w16x9 / h16x9, 1e-3f)

        val (clampedWideW, clampedWideH) = ImageTransformHelper.clampSizePreservingAspect(
            widthDp = 1200f,
            heightDp = 675f,
            aspectRatio = 16f / 9f
        )
        assertEquals(ImageTransformHelper.DEFAULT_MAX_WIDTH_DP, clampedWideW, 1e-3f)
        assertEquals(506.25f, clampedWideH, 1e-2f)
        assertEquals(16f / 9f, clampedWideW / clampedWideH, 1e-3f)

        val (clampedTallW, clampedTallH) = ImageTransformHelper.clampSizePreservingAspect(
            widthDp = 500f,
            heightDp = 1000f,
            aspectRatio = 0.5f
        )
        assertEquals(ImageTransformHelper.DEFAULT_MAX_HEIGHT_DP, clampedTallH, 1e-3f)
        assertEquals(360f, clampedTallW, 1e-3f)
        assertEquals(0.5f, clampedTallW / clampedTallH, 1e-3f)

        val (fallbackW, fallbackH) = ImageTransformHelper.clampSizePreservingAspect(
            widthDp = 50f,
            heightDp = 50f,
            aspectRatio = 0f
        )
        assertEquals(ImageTransformHelper.DEFAULT_MIN_WIDTH_DP, fallbackW, 1e-3f)
        assertEquals(ImageTransformHelper.DEFAULT_MIN_HEIGHT_DP, fallbackH, 1e-3f)

        // Step 3: Verify paper-aware card styling & bounded image decoding wiring across
        // AttachmentComponents.kt and UnifiedNoteCanvas.kt.
        val appDir = resolveAppDir()
        val attachmentsSrc = File(appDir, "src/main/java/com/ideanotes/pro/ui/AttachmentComponents.kt").readText()
        assertTrue(
            "AttachmentComponents.kt must define canvasCardSelectionBorderColor with isDarkPaper and isEInkMode",
            attachmentsSrc.contains("internal fun canvasCardSelectionBorderColor(") &&
                attachmentsSrc.contains("isDarkPaper: Boolean") &&
                attachmentsSrc.contains("isEInkMode: Boolean")
        )
        assertTrue(
            "AttachmentComponents.kt must cap decoded image requests to ImageTransformHelper.MAX_DECODE_DIMENSION_PX",
            attachmentsSrc.contains(".size(ImageTransformHelper.MAX_DECODE_DIMENSION_PX)")
        )
        assertTrue(
            "AttachmentComponents.kt must wire paper-aware dark surface styling into image, text-box, and table cards",
            attachmentsSrc.contains("fun DraggableResizableImageCard(") &&
                attachmentsSrc.contains("fun DraggableResizableTextBoxCard(") &&
                attachmentsSrc.contains("fun DraggableResizableTableCard(") &&
                attachmentsSrc.contains("isDarkPaper -> Color(0xFF1E222D)") &&
                attachmentsSrc.contains("isDarkPaper -> Color(0xFF232733)")
        )

        val unifiedCanvasSrc = File(appDir, "src/main/java/com/ideanotes/pro/ui/UnifiedNoteCanvas.kt").readText()
        assertTrue(
            "UnifiedNoteCanvas.kt must compute isDarkPaper from PaperTemplate.DARK or darkMode without eInkMode",
            unifiedCanvasSrc.contains("val isDarkPaper = AdaptiveInkColorPolicy.resolveIsDarkPaper(")
        )
        val darkPaperPropCount = Regex("""isDarkPaper\s*=\s*isDarkPaper""").findAll(unifiedCanvasSrc).count()
        assertTrue(
            "UnifiedNoteCanvas.kt must propagate isDarkPaper to image, text-box, and table cards (found $darkPaperPropCount)",
            darkPaperPropCount >= 3
        )
    }

    // -------------------------------------------------------------------------
    // E2E Journey 21: STORY-08 PDF Table Export, High-DPI Import, Dictation & Audio
    // -------------------------------------------------------------------------

    @Test
    fun e2eJourney21_story08PdfTableExportHighDpiImportResilientDictationAndAudioPlayer() {
        // Step 1: High-DPI PDF page sizing + spatial ink fit transform + CanvasTableData
        // round-trip for PDF table export.
        val (a4WidthPx, a4HeightPx) = PdfNoteEngine.computeImportBitmapSize(595, 842)
        assertEquals(PdfNoteEngine.IMPORT_TARGET_WIDTH_PX, a4WidthPx)
        assertEquals(1860, a4WidthPx)
        assertEquals(2632, a4HeightPx)
        assertEquals(842.0 / 595.0, a4HeightPx.toDouble() / a4WidthPx.toDouble(), 0.01)

        val (cappedWidthPx, cappedHeightPx) = PdfNoteEngine.computeImportBitmapSize(100, 1000)
        assertEquals(PdfNoteEngine.IMPORT_TARGET_WIDTH_PX, cappedWidthPx)
        assertEquals(PdfNoteEngine.IMPORT_MAX_HEIGHT_PX, cappedHeightPx)

        val (fitScale, fitOffsetX, fitOffsetY) = PdfNoteEngine.computeInkFitTransform(
            minX = 120f,
            minY = 200f,
            maxX = 1120f,
            maxY = 700f,
            targetLeft = 40f,
            targetTop = 100f,
            targetWidth = 515f,
            targetHeight = 300f
        )
        assertEquals(0.515f, fitScale, 1e-4f)
        assertEquals(40f, 120f * fitScale + fitOffsetX, 1e-3f)
        assertEquals(555f, 1120f * fitScale + fitOffsetX, 1e-3f)
        assertEquals(100f, 200f * fitScale + fitOffsetY, 1e-3f)
        assertTrue(700f * fitScale + fitOffsetY <= 400.01f)

        val (cappedScale, _, _) = PdfNoteEngine.computeInkFitTransform(
            minX = 0f,
            minY = 0f,
            maxX = 50f,
            maxY = 50f,
            targetLeft = 40f,
            targetTop = 40f,
            targetWidth = 500f,
            targetHeight = 500f,
            maxScale = 1.5f
        )
        assertEquals(1.5f, cappedScale, 1e-4f)

        val exportTable = CanvasTableData(
            rows = 2,
            cols = 3,
            cells = listOf(
                listOf("Milestone", "Owner", "Status"),
                listOf("STORY-08", "Audio/PDF", "Verified")
            )
        )
        val encodedTableJson = CanvasTableData.encode(exportTable)
        val decodedTable = CanvasTableData.decode(encodedTableJson)
        assertEquals(exportTable.rows, decodedTable.rows)
        assertEquals(exportTable.cols, decodedTable.cols)
        assertEquals(exportTable.cells, decodedTable.cells)

        // Step 2: Continuous dictation bounded exponential backoff up to MAX_CONSECUTIVE_AUTO_RESTARTS.
        assertEquals(5, VoiceDictationHelper.MAX_CONSECUTIVE_AUTO_RESTARTS)
        assertEquals(0L, VoiceDictationHelper.computeRestartBackoffMs(0))

        val expectedBackoffs = listOf(350L, 700L, 1_400L, 2_800L, 4_000L, 4_000L)
        val observedBackoffs = (1..6).map { attempt ->
            VoiceDictationHelper.computeRestartBackoffMs(attempt)
        }
        assertEquals(expectedBackoffs, observedBackoffs)
        for (i in 1 until observedBackoffs.size) {
            assertTrue(
                "Dictation restart backoff must be monotonically non-decreasing",
                observedBackoffs[i] >= observedBackoffs[i - 1]
            )
            assertTrue(
                "Dictation restart backoff must never exceed MAX_RESTART_DELAY_MS",
                observedBackoffs[i] <= VoiceDictationHelper.MAX_RESTART_DELAY_MS
            )
        }

        // Step 3: Stateful audio playback seek clamping & AudioPlaybackState transitions
        // (IDLE -> PLAYING -> PAUSED -> IDLE).
        assertEquals(0, AudioNoteRecorder.clampSeekPositionMs(-500, 60_000))
        assertEquals(15_000, AudioNoteRecorder.clampSeekPositionMs(15_000, 60_000))
        assertEquals(60_000, AudioNoteRecorder.clampSeekPositionMs(90_000, 60_000))
        assertEquals(0, AudioNoteRecorder.clampSeekPositionMs(12_000, 0))
        assertEquals(0, AudioNoteRecorder.clampSeekPositionMs(12_000, -100))

        val clipUri = "file:///storage/emulated/0/IdeaNotesPro/voice_story08.m4a"
        val clipDurationMs = 60_000

        val idleState = AudioPlaybackState()
        assertEquals(AudioRecorderStatus.IDLE, idleState.status)
        assertFalse(idleState.isPlaying)
        assertFalse(idleState.isPaused)
        assertNull(idleState.activeUri)
        assertEquals(0, idleState.positionMs)

        val playingState = idleState.copy(
            status = AudioRecorderStatus.PLAYING,
            activeUri = clipUri,
            isPlaying = true,
            isPaused = false,
            positionMs = AudioNoteRecorder.clampSeekPositionMs(15_000, clipDurationMs),
            durationMs = clipDurationMs
        )
        assertEquals(AudioRecorderStatus.PLAYING, playingState.status)
        assertTrue(playingState.isPlaying)
        assertFalse(playingState.isPaused)
        assertEquals(clipUri, playingState.activeUri)
        assertEquals(15_000, playingState.positionMs)

        val pausedState = playingState.copy(
            status = AudioRecorderStatus.PAUSED,
            isPlaying = false,
            isPaused = true,
            positionMs = AudioNoteRecorder.clampSeekPositionMs(30_000, clipDurationMs)
        )
        assertEquals(AudioRecorderStatus.PAUSED, pausedState.status)
        assertFalse(pausedState.isPlaying)
        assertTrue(pausedState.isPaused)
        assertEquals(30_000, pausedState.positionMs)

        val resetIdleState = AudioPlaybackState()
        assertEquals(AudioRecorderStatus.IDLE, resetIdleState.status)
        assertFalse(resetIdleState.isPlaying)
        assertFalse(resetIdleState.isPaused)
        assertNull(resetIdleState.activeUri)
        assertEquals(0, resetIdleState.positionMs)
    }

    // -------------------------------------------------------------------------
    // E2E Journey 22: STORY-09 AI Streaming, Cancel, Error/Retry, Model Labels & Smart Search
    // -------------------------------------------------------------------------

    @Test
    fun e2eJourney22_story09AiStreamingCancelErrorRetryModelLabelsAndSmartSearch() = runTest {
        // Step 1: Smart web-search gating skips web search for note-local prompts
        // ("Summarize this note") while enabling web search for live queries
        // ("What is the latest Android 16 release?").
        val localSummaryPrompt = "Summarize this note"
        val liveReleasePrompt = "What is the latest Android 16 release?"

        assertFalse(
            "Note-local prompt must skip web search",
            WebSearchContextBuilder.shouldSearchWeb(localSummaryPrompt)
        )
        assertTrue(
            "Live release query must enable web search",
            WebSearchContextBuilder.shouldSearchWeb(liveReleasePrompt)
        )

        val searchQueries = mutableListOf<String>()
        val spyWebSearch = object : WebSearchService {
            override suspend fun search(query: String, maxResults: Int): Result<List<WebSearchResult>> {
                searchQueries.add(query)
                return Result.success(
                    listOf(
                        WebSearchResult(
                            title = "Android 16 Release Overview",
                            url = "https://developer.android.com/about/versions/16",
                            snippet = "Android 16 introduces adaptive layouts and predictive back improvements."
                        )
                    )
                )
            }
        }
        val routedClient = RoutingAiAssistantClient(
            localClient = StubAiService(),
            cloudClient = StubAiService(askHandler = { _, _, prompt -> Result.success("Reply for: $prompt") }),
            backendModeProvider = { AiBackendMode.GEMINI_CLOUD },
            isLocalModelInstalledProvider = { false },
            hasCloudApiKeyProvider = { true },
            webSearchService = spyWebSearch,
            webSearchEnabledProvider = { true },
            usesNativeCloudWebSearchProvider = { false }
        )

        val localResult = routedClient.askAboutNote("Sprint Notes", "Ship STORY-09", localSummaryPrompt)
        assertTrue(localResult.isSuccess)
        assertTrue(
            "Note-local prompt must trigger zero web search calls",
            searchQueries.isEmpty()
        )

        val liveResult = routedClient.askAboutNote("Android Notes", "Check release", liveReleasePrompt)
        assertTrue(liveResult.isSuccess)
        assertEquals("Live query must trigger exactly one web search", 1, searchQueries.size)
        assertTrue(
            "Grounded live response must include web source attribution",
            liveResult.getOrThrow().contains("Android 16 Release Overview")
        )

        // Step 2: Human-readable local model label formatting strips raw .task / .litertlm
        // filenames and directories via LocalLlmCatalog.formatDisplayLabel(...).
        val taskLabel = LocalLlmCatalog.formatDisplayLabel("gemma3-1b-it-int4.task")
        assertFalse("Formatted label must strip .task extension", taskLabel.contains(".task", ignoreCase = true))
        assertEquals("Gemma3 1b It Int4", taskLabel)

        val litertLabel = LocalLlmCatalog.formatDisplayLabel("/data/user/0/models/qwen2.5_1.5b_instruct.litertlm")
        assertFalse("Formatted label must strip .litertlm extension", litertLabel.contains(".litertlm", ignoreCase = true))
        assertFalse("Formatted label must strip directory path", litertLabel.contains("/"))
        assertEquals("Qwen2.5 1.5b Instruct", litertLabel)

        assertEquals("Custom Imported Model", LocalLlmCatalog.formatDisplayLabel("custom_imported"))
        assertEquals("On-Device AI", LocalLlmCatalog.formatDisplayLabel("   "))

        // Step 3: NotesCoordinator streams partial tokens -> handles failure cleanly into
        // aiError without touching note body -> recovers via clearAiError() / retry ->
        // handles cancelAiState().
        val repo = InMemoryNoteRepository()
        val observedStreamedSnapshots = mutableListOf<String>()
        var failNextRequest = false

        val streamingAiService = object : AiAssistantService {
            override suspend fun askAboutNote(
                noteTitle: String,
                noteBody: String,
                userPrompt: String
            ): Result<String> = Result.success("Non-streaming fallback")

            override suspend fun askAboutNoteStreaming(
                noteTitle: String,
                noteBody: String,
                userPrompt: String,
                onPartialResponse: (String) -> Unit
            ): Result<String> {
                if (failNextRequest) {
                    return Result.failure(IllegalStateException("Network timeout while streaming response"))
                }
                val chunks = listOf(
                    "Android 16",
                    "Android 16 introduces",
                    "Android 16 introduces adaptive layouts and edge-to-edge."
                )
                chunks.forEach { partial ->
                    onPartialResponse(partial)
                    observedStreamedSnapshots.add(partial)
                }
                return Result.success(chunks.last())
            }
        }

        val coordinator = NotesCoordinator(
            repository = repo,
            recognizer = ScriptedRecognizer { Result.success("OCR") },
            aiService = streamingAiService
        )
        val originalBody = "Protected note body that must remain intact during AI failures."
        val activeNote = coordinator.createNewNote(
            initialTitle = "STORY-09 AI Resilience Note",
            initialBody = originalBody,
            folder = "AI"
        )

        // 3a: Streaming happy path updates aiResponse progressively and finishes cleanly
        val streamResult = coordinator.askAi(liveReleasePrompt)
        assertTrue(streamResult.isSuccess)
        assertEquals(3, observedStreamedSnapshots.size)
        assertEquals(
            "Android 16 introduces adaptive layouts and edge-to-edge.",
            coordinator.uiState.value.aiResponse
        )
        assertFalse(coordinator.uiState.value.aiLoading)
        assertNull(coordinator.uiState.value.aiError)

        // 3b: Failure populates aiError cleanly without modifying the active note body
        failNextRequest = true
        val failedResult = coordinator.askAi("Retry with simulated failure")
        assertTrue(failedResult.isFailure)
        assertEquals("Network timeout while streaming response", coordinator.uiState.value.aiError)
        assertFalse(coordinator.uiState.value.aiLoading)
        assertEquals(originalBody, coordinator.uiState.value.body)
        assertEquals(originalBody, repo.getNoteById(activeNote.id)?.body)
        assertFalse(
            "Append-to-note action must remain hidden while aiError is active",
            AiPanelLayoutPolicy.shouldShowAppendButton(
                response = coordinator.uiState.value.aiResponse,
                isLoading = coordinator.uiState.value.aiLoading,
                isKeyboardVisible = false,
                aiError = coordinator.uiState.value.aiError
            )
        )

        // 3c: clearAiError() clears the error state and subsequent retry succeeds
        coordinator.clearAiError()
        assertNull("clearAiError must reset aiError to null", coordinator.uiState.value.aiError)

        failNextRequest = false
        val retryResult = coordinator.askAi(localSummaryPrompt)
        assertTrue(retryResult.isSuccess)
        assertNull(coordinator.uiState.value.aiError)
        assertFalse(coordinator.uiState.value.aiLoading)
        assertEquals(
            "Android 16 introduces adaptive layouts and edge-to-edge.",
            coordinator.uiState.value.aiResponse
        )

        // 3d: cancelAiState() resets loading & error states cleanly without touching note body
        failNextRequest = true
        coordinator.askAi("Trigger error before cancel")
        assertNotNull(coordinator.uiState.value.aiError)
        coordinator.cancelAiState()
        assertFalse("cancelAiState must clear aiLoading", coordinator.uiState.value.aiLoading)
        assertNull("cancelAiState must clear aiError", coordinator.uiState.value.aiError)
        assertEquals(originalBody, coordinator.uiState.value.body)
    }

    // -------------------------------------------------------------------------
    // E2E Journey 23: STORY-10 Persistent Flashcards, Hoisted Pomodoro, Cursor Templates & Force Graph
    // -------------------------------------------------------------------------

    @Test
    fun e2eJourney23_story10PersistentFlashcardsHoistedPomodoroCursorTemplatesAndForceGraph() {
        // Step 1: Extract flashcards from notes, review across GOOD / EASY / AGAIN with explicit
        // nowMillis, serialize with Sm2ProgressCodec.encode, reload with Sm2ProgressCodec.decode,
        // and verify persisted repetitions, intervalDays, easeFactor, and nextReviewAtMillis.
        val studyNotes = listOf(
            NoteEntity(
                id = 101L,
                title = "Kotlin Coroutines",
                body = """
                    - What is structured concurrency? :: Child coroutines are scoped to their parent lifecycle.
                    - Q: What dispatcher is best for blocking I/O? :: A: Dispatchers.IO
                """.trimIndent(),
                folder = "Study"
            ),
            NoteEntity(
                id = 102L,
                title = "Android Rendering",
                body = "What is the 144Hz frame budget? :: ~6.94 milliseconds per frame.",
                folder = "Study"
            )
        )
        val extractedCards = FlashcardEngine.extractCards(studyNotes)
        assertEquals(3, extractedCards.size)

        val dayMs = 86_400_000L
        val t0 = 1_760_000_000_000L
        val t1 = t0 + dayMs

        val card0AfterGood1 = FlashcardEngine.review(Sm2State(), RecallRating.GOOD, nowMillis = t0)
        val card0AfterGood2 = FlashcardEngine.review(card0AfterGood1, RecallRating.GOOD, nowMillis = t1)

        val card1AfterEasy = FlashcardEngine.review(Sm2State(), RecallRating.EASY, nowMillis = t0)

        val card2AfterGood = FlashcardEngine.review(Sm2State(), RecallRating.GOOD, nowMillis = t0)
        val card2AfterAgain = FlashcardEngine.review(card2AfterGood, RecallRating.AGAIN, nowMillis = t1)

        val progressToPersist = linkedMapOf(
            extractedCards[0].id to card0AfterGood2,
            extractedCards[1].id to card1AfterEasy,
            extractedCards[2].id to card2AfterAgain
        )
        val encodedJson = Sm2ProgressCodec.encode(progressToPersist)
        val decodedProgress = Sm2ProgressCodec.decode(encodedJson)
        assertEquals(progressToPersist.size, decodedProgress.size)

        progressToPersist.forEach { (cardId, expected) ->
            val actual = decodedProgress[cardId]
            assertNotNull("Decoded SM-2 progress must include card $cardId", actual)
            assertEquals(expected.repetitions, actual!!.repetitions)
            assertEquals(expected.intervalDays, actual.intervalDays)
            assertEquals(expected.easeFactor, actual.easeFactor, 1e-6)
            assertEquals(expected.nextReviewAtMillis, actual.nextReviewAtMillis)
        }
        assertEquals(2, decodedProgress[extractedCards[0].id]!!.repetitions)
        assertEquals(6, decodedProgress[extractedCards[0].id]!!.intervalDays)
        assertEquals(t1 + 6L * dayMs, decodedProgress[extractedCards[0].id]!!.nextReviewAtMillis)
        assertEquals(0, decodedProgress[extractedCards[2].id]!!.repetitions)
        assertEquals(1, decodedProgress[extractedCards[2].id]!!.intervalDays)
        assertEquals(t1 + 1L * dayMs, decodedProgress[extractedCards[2].id]!!.nextReviewAtMillis)

        // Step 2: Run a full Pomodoro focus -> break -> focus lifecycle via PomodoroStateMachine,
        // verifying completedSessions increments and reset preserves completedSessions.
        var pomodoro = PomodoroUiState()
        assertEquals(PomodoroMode.CLASSIC, pomodoro.mode)
        assertFalse(pomodoro.isBreakPhase)
        assertFalse(pomodoro.isRunning)
        assertEquals(25 * 60, pomodoro.remainingSeconds)
        assertEquals(0, pomodoro.completedSessions)

        pomodoro = PomodoroStateMachine.toggleRunning(pomodoro)
        assertTrue(pomodoro.isRunning)

        var focusCompleteMessage: String? = null
        repeat(25 * 60) {
            val (nextState, message) = PomodoroStateMachine.tickOneSecond(pomodoro)
            pomodoro = nextState
            if (message != null) focusCompleteMessage = message
        }
        assertNotNull("Completing focus phase must emit a transition banner message", focusCompleteMessage)
        assertTrue("Timer must enter break phase after focus completes", pomodoro.isBreakPhase)
        assertEquals(5 * 60, pomodoro.remainingSeconds)
        assertEquals(1, pomodoro.completedSessions)

        var breakCompleteMessage: String? = null
        repeat(5 * 60) {
            val (nextState, message) = PomodoroStateMachine.tickOneSecond(pomodoro)
            pomodoro = nextState
            if (message != null) breakCompleteMessage = message
        }
        assertNotNull("Completing break phase must emit a transition banner message", breakCompleteMessage)
        assertFalse("Timer must return to focus phase after break completes", pomodoro.isBreakPhase)
        assertEquals(25 * 60, pomodoro.remainingSeconds)
        assertEquals(1, pomodoro.completedSessions)

        // Advance partially into second focus session, then reset and confirm completedSessions survives
        repeat(10) {
            pomodoro = PomodoroStateMachine.tickOneSecond(pomodoro).first
        }
        assertEquals(25 * 60 - 10, pomodoro.remainingSeconds)
        pomodoro = PomodoroStateMachine.reset(pomodoro)
        assertFalse(pomodoro.isRunning)
        assertFalse(pomodoro.isBreakPhase)
        assertEquals(25 * 60, pomodoro.remainingSeconds)
        assertEquals(
            "PomodoroStateMachine.reset must preserve completedSessions count",
            1,
            pomodoro.completedSessions
        )

        // Step 3: Mid-document /slash template expansion via TemplateEngine.expandSlashCommandAtCursor
        // preserving surrounding note text and computing the exact post-expansion cursor index.
        val standupTemplate = CustomTemplateExtension(
            id = "tpl_standup",
            name = "Daily Standup",
            slashCommand = "/standup",
            body = "## Standup ({{date}} — {{title}})\n- Done:\n- Next:"
        )
        val beforeText = "Sprint context above.\n"
        val slashToken = "/standup"
        val afterText = "\nTrailing action items remain intact."
        val initialDoc = beforeText + slashToken + afterText
        val cursorAtSlashEnd = beforeText.length + slashToken.length

        val expansion = TemplateEngine.expandSlashCommandAtCursor(
            body = initialDoc,
            cursorIndex = cursorAtSlashEnd,
            templates = listOf(standupTemplate),
            noteTitle = "STORY-10 Extensions",
            folder = "Engineering",
            dateStr = "2026-12-13",
            timeStr = "20:48"
        )
        assertNotNull("Mid-document /standup command must expand", expansion)
        val (expandedBody, newCursorIndex) = expansion!!
        val expectedRendered = "## Standup (2026-12-13 — STORY-10 Extensions)\n- Done:\n- Next:"
        assertEquals(beforeText + expectedRendered + afterText, expandedBody)
        assertEquals(beforeText.length + expectedRendered.length, newCursorIndex)
        assertEquals(afterText, expandedBody.substring(newCursorIndex))
        assertFalse(expandedBody.contains("/standup"))

        // Step 4: Build a multi-note KnowledgeGraph, filter it with KnowledgeGraphEngine.filterGraph,
        // and compute a deterministic bounded layout via ForceGraphLayoutEngine.computeLayout.
        val graphNotes = listOf(
            NoteEntity(
                id = 201L,
                title = "Kotlin Architecture",
                body = "Links to [[Kotlin Coroutines]] and [[Kotlin Compose UI]] plus [[Weekend Groceries]]."
            ),
            NoteEntity(
                id = 202L,
                title = "Kotlin Coroutines",
                body = "Used heavily by [[Kotlin Architecture]] and [[Kotlin Compose UI]]."
            ),
            NoteEntity(
                id = 203L,
                title = "Kotlin Compose UI",
                body = "Renders state produced by [[Kotlin Coroutines]]."
            ),
            NoteEntity(
                id = 204L,
                title = "Weekend Groceries",
                body = "Apples, coffee beans, oat milk."
            )
        )
        val fullGraph = KnowledgeGraphEngine.buildGraph(graphNotes)
        assertEquals(4, fullGraph.nodes.size)
        assertTrue(fullGraph.edges.isNotEmpty())

        val filteredGraph = KnowledgeGraphEngine.filterGraph(fullGraph, "kotlin")
        assertEquals(3, filteredGraph.nodes.size)
        val filteredIds = filteredGraph.nodes.map { it.noteId }.toSet()
        assertEquals(setOf(201L, 202L, 203L), filteredIds)
        assertTrue(
            "Filtered graph must drop edges referencing excluded nodes",
            filteredGraph.edges.isNotEmpty() &&
                filteredGraph.edges.all { it.fromNoteId in filteredIds && it.toNoteId in filteredIds }
        )

        val layoutWidth = 800f
        val layoutHeight = 600f
        val layoutPadding = 48f
        val layoutFirst = ForceGraphLayoutEngine.computeLayout(
            graph = filteredGraph,
            width = layoutWidth,
            height = layoutHeight,
            iterations = 60,
            padding = layoutPadding
        )
        val layoutSecond = ForceGraphLayoutEngine.computeLayout(
            graph = filteredGraph,
            width = layoutWidth,
            height = layoutHeight,
            iterations = 60,
            padding = layoutPadding
        )
        assertEquals("ForceGraphLayoutEngine must be deterministic", layoutFirst, layoutSecond)
        assertEquals(filteredIds, layoutFirst.keys)
        layoutFirst.values.forEach { pos ->
            assertTrue("Node X (${pos.x}) must be finite and within padded bounds", pos.x.isFinite() && pos.x in layoutPadding..(layoutWidth - layoutPadding))
            assertTrue("Node Y (${pos.y}) must be finite and within padded bounds", pos.y.isFinite() && pos.y in layoutPadding..(layoutHeight - layoutPadding))
        }
        val distinctCoords = layoutFirst.values.map { it.x to it.y }.toSet()
        assertEquals("Distinct nodes must not collapse onto identical coordinates", 3, distinctCoords.size)
    }
}
