package com.ideanotes.pro.audit.integration

import android.speech.SpeechRecognizer
import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.ai.GeminiAssistantClient
import com.ideanotes.pro.ai.GeminiResponseParser
import com.ideanotes.pro.ai.LocalLlmCatalog
import com.ideanotes.pro.ai.LocalLlmModelManager
import com.ideanotes.pro.ai.MissingApiKeyException
import com.ideanotes.pro.ai.NoAiBackendConfiguredException
import com.ideanotes.pro.ai.RoutingAiAssistantClient
import com.ideanotes.pro.cloud.AiBackendMode
import com.ideanotes.pro.cloud.AppSettings
import com.ideanotes.pro.cloud.AppSettingsProvider
import com.ideanotes.pro.cloud.BackupCodec
import com.ideanotes.pro.cloud.BackupCodecException
import com.ideanotes.pro.data.AttachmentEntity
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.data.CanvasTableData
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.data.PaperTemplate
import com.ideanotes.pro.extensions.CoreExtensionId
import com.ideanotes.pro.extensions.CustomTemplateExtension
import com.ideanotes.pro.extensions.DailyNoteHelper
import com.ideanotes.pro.extensions.DataviewEngine
import com.ideanotes.pro.extensions.ExtensionPackCodec
import com.ideanotes.pro.extensions.FlashcardEngine
import com.ideanotes.pro.extensions.RecallRating
import com.ideanotes.pro.extensions.Sm2State
import com.ideanotes.pro.extensions.TemplateEngine
import com.ideanotes.pro.ink.DetectedTable
import com.ideanotes.pro.ink.HandDrawnTableDetector
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.StrokeJsonCodec
import com.ideanotes.pro.knowledge.GraphEdge
import com.ideanotes.pro.knowledge.KnowledgeGraphEngine
import com.ideanotes.pro.math.MathExpressionEvaluator
import com.ideanotes.pro.ui.NotesCoordinator
import com.ideanotes.pro.ui.PomodoroMode
import com.ideanotes.pro.ui.formatCountdown
import com.ideanotes.pro.voice.VoiceDictationHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

/**
 * Independent Integration QA Audit Suite #6 for IdeaNotes Pro v2.8.4.
 *
 * Exercises end-to-end cross-module interactions across NotesCoordinator,
 * RoutingAiAssistantClient / LocalLlmModelManager / GeminiAssistantClient,
 * AI per-cell table polishing, BackupCodec, KnowledgeGraphEngine,
 * MathExpressionEvaluator, VoiceDictationHelper, and ExtensionEngines.
 */
class AiExtensionsBackupIntegrationAuditTest {

    // -------------------------------------------------------------------------
    // Shared Fakes & Test Builders
    // -------------------------------------------------------------------------

    private class FakeSettingsProvider(
        initialMode: AiBackendMode = AiBackendMode.GEMINI_CLOUD,
        initialLocalModelId: String? = null,
        initialApiKey: String = ""
    ) : AppSettingsProvider {
        private var apiKey = initialApiKey
        private var preferredModel = "gemini-3.5-flash-lite"
        private var mode = initialMode
        private var activeLocalModelId = initialLocalModelId
        private val _settings = MutableStateFlow(snapshot())
        override val settings: StateFlow<AppSettings> = _settings

        override fun getGeminiApiKey(): String = apiKey
        override fun setGeminiApiKey(apiKey: String) {
            this.apiKey = apiKey
            _settings.value = snapshot()
        }

        override fun getPreferredModel(): String = preferredModel
        override fun setPreferredModel(model: String) {
            this.preferredModel = model
            _settings.value = snapshot()
        }

        override fun getAiBackendMode(): AiBackendMode = mode
        override fun setAiBackendMode(mode: AiBackendMode) {
            this.mode = mode
            _settings.value = snapshot()
        }

        override fun getActiveLocalModelId(): String? = activeLocalModelId
        override fun setActiveLocalModelId(modelId: String?) {
            this.activeLocalModelId = modelId
            _settings.value = snapshot()
        }

        override fun recordBackup(uri: String?, timestampMillis: Long) = Unit

        private fun snapshot() = AppSettings(
            geminiApiKey = apiKey,
            preferredModel = preferredModel,
            aiBackendMode = mode,
            activeLocalModelId = activeLocalModelId
        )
    }

    private data class CapturedAiCall(
        val noteTitle: String,
        val noteBody: String,
        val userPrompt: String
    )

    private class ConfigurableAiService(
        var askHandler: suspend (noteTitle: String, noteBody: String, userPrompt: String) -> Result<String> =
            { title, _, prompt -> Result.success("AI($title): $prompt") },
        var polishHandler: suspend (rawOcrText: String, isMarkdownTable: Boolean) -> Result<String> =
            { raw, _ -> Result.success(raw.trim()) }
    ) : AiAssistantService {
        val askCalls = mutableListOf<CapturedAiCall>()
        val polishCalls = mutableListOf<Pair<String, Boolean>>()

        override suspend fun askAboutNote(
            noteTitle: String,
            noteBody: String,
            userPrompt: String
        ): Result<String> {
            askCalls.add(CapturedAiCall(noteTitle, noteBody, userPrompt))
            return askHandler(noteTitle, noteBody, userPrompt)
        }

        override suspend fun polishHandwriting(
            rawOcrText: String,
            isMarkdownTable: Boolean
        ): Result<String> {
            polishCalls.add(rawOcrText to isMarkdownTable)
            return polishHandler(rawOcrText, isMarkdownTable)
        }
    }

    private class ConfigurableRecognizer(
        override val languageTag: String = "en-US",
        var recognizeHandler: suspend (List<InkStroke>) -> Result<String> = { Result.success("") }
    ) : HandwritingRecognitionService {
        val recognizeCalls = mutableListOf<List<InkStroke>>()

        override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)

        override suspend fun recognize(strokes: List<InkStroke>): Result<String> {
            recognizeCalls.add(strokes)
            return recognizeHandler(strokes)
        }
    }

    private fun penStroke(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        timestampStart: Long = 1000L,
        colorArgb: Long = 0xFF1A1C1EL,
        width: Float = 4f,
        isHighlighter: Boolean = false,
        isShape: Boolean = false,
        isDrawing: Boolean = false
    ): InkStroke = InkStroke(
        colorArgb = colorArgb,
        strokeWidth = width,
        isHighlighter = isHighlighter,
        points = listOf(
            InkPoint(x = startX, y = startY, timestamp = timestampStart, pressure = 0.6f),
            InkPoint(x = (startX + endX) * 0.5f, y = (startY + endY) * 0.5f, timestamp = timestampStart + 10L, pressure = 0.65f),
            InkPoint(x = endX, y = endY, timestamp = timestampStart + 20L, pressure = 0.55f)
        ),
        isShape = isShape,
        isDrawing = isDrawing
    )

    private fun lineStroke(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        steps: Int = 10
    ): InkStroke {
        val pts = (0..steps).map { i ->
            val t = i.toFloat() / steps.toFloat()
            InkPoint(
                x = x1 + (x2 - x1) * t,
                y = y1 + (y2 - y1) * t,
                timestamp = 1000L + i * 10L
            )
        }
        return InkStroke(colorArgb = 0xFF1A1C1EL, strokeWidth = 4f, points = pts)
    }

    // -------------------------------------------------------------------------
    // 1. AI Routing & Fallback
    // -------------------------------------------------------------------------

    @Test
    fun aiRouting_localModelInstallSwitchDelete_routesLocalThenFallsBackToCloudThenActionableError() = runTest {
        val tempDir = createTempDirectory("audit_local_llm").toFile()
        try {
            val settings = FakeSettingsProvider(
                initialMode = AiBackendMode.LOCAL_ON_DEVICE,
                initialApiKey = "test-cloud-key"
            )
            val modelManager = LocalLlmModelManager(modelsDir = tempDir, settingsStore = settings)
            val localService = ConfigurableAiService(
                askHandler = { title, body, prompt -> Result.success("LOCAL[$title]: $prompt | len=${body.length}") }
            )
            val cloudService = ConfigurableAiService(
                askHandler = { title, _, prompt -> Result.success("CLOUD[$title]: $prompt") }
            )

            val router = RoutingAiAssistantClient(
                localClient = localService,
                cloudClient = cloudService,
                backendModeProvider = { settings.getAiBackendMode() },
                isLocalModelInstalledProvider = { modelManager.hasAnyInstalledModel() },
                hasCloudApiKeyProvider = { settings.getGeminiApiKey().isNotBlank() },
                currentDateProvider = { "Sunday, December 13, 2026" }
            )

            val repo = InMemoryNoteRepository()
            val coordinator = NotesCoordinator(repo, ConfigurableRecognizer(), router)
            coordinator.createNewNote(initialTitle = "Architecture", initialBody = "Main note content")
            coordinator.addTextBox(initialText = "Floating box detail").getOrThrow()

            // Step 1: Install a local model file -> RoutingAiAssistantClient routes to LOCAL
            val qwenSpec = LocalLlmCatalog.findById(LocalLlmCatalog.QWEN25_05B_ID)!!
            File(tempDir, qwenSpec.filename).writeBytes(ByteArray(2048) { 7 })
            modelManager.refreshInstalledModels()
            assertTrue(modelManager.hasAnyInstalledModel())

            val localRes = coordinator.askAi("Summarize")
            assertTrue(localRes.isSuccess)
            assertTrue(
                localRes.getOrThrow().startsWith(
                    "LOCAL[Architecture]: Current Date: Sunday, December 13, 2026\nUser Question: Summarize"
                )
            )
            assertFalse(coordinator.uiState.value.aiLoading)
            assertEquals(1, localService.askCalls.size)
            assertEquals(0, cloudService.askCalls.size)
            // Verify floating TEXT_BOX content is included in context passed to AI
            assertTrue(localService.askCalls.single().noteBody.contains("Floating box detail"))

            // Step 2: Delete local model while cloud key exists -> graceful fallback to CLOUD
            assertTrue(modelManager.deleteModel(qwenSpec.id))
            assertFalse(modelManager.hasAnyInstalledModel())

            val fallbackRes = coordinator.askAi("Action items")
            assertTrue(fallbackRes.isSuccess)
            assertEquals(
                "CLOUD[Architecture]: Current Date: Sunday, December 13, 2026\nUser Question: Action items",
                fallbackRes.getOrThrow()
            )
            assertFalse(coordinator.uiState.value.aiLoading)
            assertEquals(1, localService.askCalls.size)
            assertEquals(1, cloudService.askCalls.size)

            // Step 3: Clear cloud API key -> neither backend configured -> actionable error
            settings.setGeminiApiKey("")
            val noBackendRes = coordinator.askAi("Explain")
            assertTrue(noBackendRes.isFailure)
            assertTrue(noBackendRes.exceptionOrNull() is NoAiBackendConfiguredException)
            assertFalse(coordinator.uiState.value.aiLoading)
            assertTrue(coordinator.uiState.value.aiError.orEmpty().contains("On-Device Local AI"))
            assertEquals("Main note content", coordinator.uiState.value.body)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun aiRouting_localFailureBlankPromptAndMalformedGeminiResponses_neverHangOrCorruptNote() = runTest {
        val repo = InMemoryNoteRepository()
        val failingLocal = ConfigurableAiService(
            askHandler = { _, _, _ -> Result.failure(IllegalStateException("Local GPU inference failed")) }
        )
        val blankKeyGemini = GeminiAssistantClient(apiKeyProvider = { "   " })

        var mode = AiBackendMode.LOCAL_ON_DEVICE
        var hasLocal = true
        val router = RoutingAiAssistantClient(
            localClient = failingLocal,
            cloudClient = blankKeyGemini,
            backendModeProvider = { mode },
            isLocalModelInstalledProvider = { hasLocal },
            hasCloudApiKeyProvider = { false },
            cloudProviderNameProvider = { "Google Gemini" }
        )

        val coordinator = NotesCoordinator(repo, ConfigurableRecognizer(), router)
        val note = coordinator.createNewNote(initialTitle = "Stability", initialBody = "Original body text")

        // 1. Local AI failure surfaces cleanly, resets aiLoading, never corrupts note body
        val failRes = coordinator.askAi("Summarize")
        assertTrue(failRes.isFailure)
        assertFalse(coordinator.uiState.value.aiLoading)
        assertEquals("Local GPU inference failed", coordinator.uiState.value.aiError)
        assertEquals("Original body text", coordinator.uiState.value.body)
        assertEquals("Original body text", repo.getNoteById(note.id)!!.body)

        // 2. Blank prompt short-circuits without calling AI backend
        val blankRes = coordinator.askAi("   \n\t ")
        assertTrue(blankRes.isSuccess)
        assertEquals("", blankRes.getOrNull())
        assertEquals(1, failingLocal.askCalls.size)

        // 3a. Explicit GEMINI_CLOUD when hasCloud=false & hasLocal=true returns MissingApiKeyException and never falls back to localClient
        mode = AiBackendMode.GEMINI_CLOUD
        val explicitCloudMissingKeyRes = coordinator.askAi("Expand")
        assertTrue(explicitCloudMissingKeyRes.isFailure)
        assertTrue(explicitCloudMissingKeyRes.exceptionOrNull() is MissingApiKeyException)
        assertTrue(explicitCloudMissingKeyRes.exceptionOrNull()!!.message!!.contains("Google Gemini"))
        assertFalse(coordinator.uiState.value.aiLoading)
        assertTrue(coordinator.uiState.value.aiError.orEmpty().contains("Google Gemini"))
        assertEquals(1, failingLocal.askCalls.size)

        // 3b. When neither local nor cloud is configured, router returns NoAiBackendConfiguredException cleanly
        hasLocal = false
        val noBackendRes = coordinator.askAi("Expand")
        assertTrue(noBackendRes.isFailure)
        assertTrue(noBackendRes.exceptionOrNull() is NoAiBackendConfiguredException)
        assertFalse(coordinator.uiState.value.aiLoading)

        // 3c. Direct GeminiAssistantClient with blank API key returns MissingApiKeyException cleanly
        val missingKeyRes = blankKeyGemini.askAboutNote("Stability", "Original body text", "Expand")
        assertTrue(missingKeyRes.isFailure)
        assertTrue(missingKeyRes.exceptionOrNull() is MissingApiKeyException)
        assertTrue(missingKeyRes.exceptionOrNull()!!.message!!.contains("API key", ignoreCase = true))

        // 4. GeminiResponseParser handles empty, malformed, safety-blocked, and truncated responses without crashing
        assertTrue(GeminiResponseParser.parseGenerateContentResponse("").isFailure)
        assertTrue(GeminiResponseParser.parseGenerateContentResponse("{malformed json").isFailure)
        val safetyBlocked = GeminiResponseParser.parseGenerateContentResponse(
            """{"promptFeedback":{"blockReason":"SAFETY"}}"""
        )
        assertTrue(safetyBlocked.isFailure)
        assertTrue(safetyBlocked.exceptionOrNull()!!.message!!.contains("SAFETY"))

        val emptyCandidates = GeminiResponseParser.parseGenerateContentResponse("""{"candidates":[]}""")
        assertTrue(emptyCandidates.isFailure)

        val emptyPartsMaxTokens = GeminiResponseParser.parseGenerateContentResponse(
            """{"candidates":[{"content":{"parts":[]},"finishReason":"MAX_TOKENS"}]}"""
        )
        assertTrue(emptyPartsMaxTokens.isFailure)
        assertTrue(emptyPartsMaxTokens.exceptionOrNull()!!.message!!.contains("MAX_TOKENS"))

        assertTrue(GeminiResponseParser.parseApiErrorMessage(401, "{}").contains("401"))
        assertTrue(GeminiResponseParser.parseApiErrorMessage(429, "{}").contains("429"))
        assertTrue(GeminiResponseParser.parseApiErrorMessage(500, """{"error":{"message":"Internal"}}""").contains("Internal"))
    }

    @Test
    fun aiRouting_polishHandwritingSanitizesChatterAndFencesAcrossLocalAndCloudModes() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = ConfigurableRecognizer(
            recognizeHandler = { Result.success("helo wrld raw ocr") }
        )
        val local = ConfigurableAiService(
            polishHandler = { _, _ ->
                Result.success("Here is the cleaned text:\n```markdown\nHello, world! Polished locally.\n```")
            }
        )
        val cloud = ConfigurableAiService(
            polishHandler = { _, _ ->
                Result.success("Cleaned text: Hello, world! Polished in cloud.")
            }
        )
        var mode = AiBackendMode.LOCAL_ON_DEVICE
        val router = RoutingAiAssistantClient(
            localClient = local,
            cloudClient = cloud,
            backendModeProvider = { mode },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { true }
        )

        val coordinator = NotesCoordinator(repo, recognizer, router)
        coordinator.createNewNote(initialTitle = "Polish Routing", initialBody = "Intro")

        // Local polish
        coordinator.addStroke(penStroke(20f, 40f, 120f, 40f))
        val localPolish = coordinator.polishAndInsertHandwriting(isLocalAiActive = true)
        assertTrue(localPolish.isSuccess)
        assertEquals("Hello, world! Polished locally.", localPolish.getOrNull())
        assertEquals("Intro\nHello, world! Polished locally.", coordinator.uiState.value.body)
        assertEquals("Polished with Local AI", coordinator.uiState.value.statusMessage)
        assertFalse(coordinator.uiState.value.isPolishingHandwriting)
        assertTrue(coordinator.uiState.value.strokes.isEmpty())
        assertEquals(1, local.polishCalls.size)
        assertEquals(0, cloud.polishCalls.size)

        // Cloud polish
        mode = AiBackendMode.GEMINI_CLOUD
        coordinator.addStroke(penStroke(20f, 80f, 140f, 80f, timestampStart = 2000L))
        val cloudPolish = coordinator.polishAndInsertHandwriting(isLocalAiActive = false)
        assertTrue(cloudPolish.isSuccess)
        assertEquals("Hello, world! Polished in cloud.", cloudPolish.getOrNull())
        assertEquals(
            "Intro\nHello, world! Polished locally.\nHello, world! Polished in cloud.",
            coordinator.uiState.value.body
        )
        assertEquals("Polished with AI", coordinator.uiState.value.statusMessage)
        assertEquals(1, cloud.polishCalls.size)
    }

    @Test
    fun aiRouting_localRuntimeFailure_fallsBackToCloudWhenCloudConfigured() = runTest {
        val repo = InMemoryNoteRepository()
        val failingLocal = ConfigurableAiService(
            askHandler = { _, _, _ -> Result.failure(IllegalStateException("Local GPU OOM")) },
            polishHandler = { _, _ -> Result.failure(IllegalStateException("Local polish runtime crash")) }
        )
        val cloud = ConfigurableAiService(
            askHandler = { title, _, prompt -> Result.success("CLOUD_FALLBACK[$title]: $prompt") },
            polishHandler = { raw, _ -> Result.success("Cloud polished: $raw") }
        )
        val router = RoutingAiAssistantClient(
            localClient = failingLocal,
            cloudClient = cloud,
            backendModeProvider = { AiBackendMode.LOCAL_ON_DEVICE },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { true },
            currentDateProvider = { "Sunday, December 13, 2026" }
        )
        val recognizer = ConfigurableRecognizer(recognizeHandler = { Result.success("raw ocr text") })
        val coordinator = NotesCoordinator(repo, recognizer, router)
        coordinator.createNewNote(initialTitle = "Resilience", initialBody = "Core notes")

        // askAboutNote: local fails at runtime -> seamlessly falls back to cloud with date-anchored prompt
        val askRes = coordinator.askAi("Summarize")
        assertTrue(askRes.isSuccess)
        val expectedFallback = "CLOUD_FALLBACK[Resilience]: Current Date: Sunday, December 13, 2026\nUser Question: Summarize"
        assertEquals(expectedFallback, askRes.getOrThrow())
        assertEquals(expectedFallback, coordinator.uiState.value.aiResponse)
        assertFalse(coordinator.uiState.value.aiLoading)
        assertEquals(1, failingLocal.askCalls.size)
        assertEquals(1, cloud.askCalls.size)

        // polishHandwriting: local fails at runtime -> seamlessly falls back to cloud
        coordinator.addStroke(penStroke(20f, 40f, 120f, 40f))
        val polishRes = coordinator.polishAndInsertHandwriting(isLocalAiActive = true)
        assertTrue(polishRes.isSuccess)
        assertEquals("Cloud polished: raw ocr text", polishRes.getOrThrow())
        assertFalse(coordinator.uiState.value.isPolishingHandwriting)
        assertEquals(1, failingLocal.polishCalls.size)
        assertEquals(1, cloud.polishCalls.size)
    }

    @Test
    fun askAi_unexpectedExceptionFromService_resetsAiLoadingInFinally() = runTest {
        val repo = InMemoryNoteRepository()
        val throwingAi = ConfigurableAiService(
            askHandler = { _, _, _ -> throw RuntimeException("Unexpected native crash") }
        )
        val coordinator = NotesCoordinator(repo, ConfigurableRecognizer(), throwingAi)
        coordinator.createNewNote(initialTitle = "Crash Guard", initialBody = "Unchanged body")

        var caught: RuntimeException? = null
        try {
            coordinator.askAi("Analyze")
        } catch (e: RuntimeException) {
            caught = e
        }

        assertNotNull(caught)
        assertEquals("Unexpected native crash", caught!!.message)
        assertFalse(coordinator.uiState.value.aiLoading)
        assertEquals("Unchanged body", coordinator.uiState.value.body)
    }

    // -------------------------------------------------------------------------
    // 2. ✨ AI Per-Cell Table Polish with Failure Fallback
    // -------------------------------------------------------------------------

    @Test
    fun aiPerCellTablePolish_cleansOcrTyposPerCellAndPreservesExistingCellsAndNoteBody() = runTest {
        val repo = InMemoryNoteRepository()
        // Table bounds at density=2.0f: posX=100, posY=200, 300dp x 150dp -> 600x300 px
        // 2x2 grid:
        //   Cols: [100..400), [400..700]
        //   Rows: [200..350), [350..500]
        val recognizer = ConfigurableRecognizer(
            recognizeHandler = { strokes ->
                val box = strokes.first().boundingBox()!!
                val text = when {
                    box.centerX >= 400f && box.centerY < 350f -> "Qyt"
                    box.centerX < 400f && box.centerY >= 350f -> "Aples"
                    box.centerX >= 400f && box.centerY >= 350f -> "42 pcs"
                    else -> "Unknown"
                }
                Result.success(text)
            }
        )
        val aiService = ConfigurableAiService(
            polishHandler = { raw, isMarkdownTable ->
                assertFalse("Per-cell interactive table polish should use isMarkdownTable=false", isMarkdownTable)
                val cleaned = when (raw) {
                    "Qyt" -> "Qty"
                    "Aples" -> "Apples"
                    "42 pcs" -> "42 pcs."
                    else -> raw
                }
                Result.success(cleaned)
            }
        )

        val coordinator = NotesCoordinator(repo, recognizer, aiService)
        val note = coordinator.createNewNote(initialTitle = "Inventory", initialBody = "Keep this body intact")
        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(2, 2, mapOf((0 to 0) to "Item")),
            posX = 100f,
            posY = 200f,
            widthDp = 300f,
            heightDp = 150f
        )

        // Write strokes into (0,1), (1,0), (1,1)
        coordinator.addStroke(penStroke(450f, 250f, 550f, 270f, timestampStart = 1000L))
        coordinator.addStroke(penStroke(160f, 410f, 260f, 430f, timestampStart = 2000L))
        coordinator.addStroke(penStroke(460f, 410f, 560f, 430f, timestampStart = 3000L))

        val result = coordinator.polishAndInsertHandwriting(isLocalAiActive = true, density = 2.0f)
        assertTrue(result.isSuccess)
        assertFalse(coordinator.uiState.value.isPolishingHandwriting)
        assertEquals("Polished 3 table cell(s) with Local AI", coordinator.uiState.value.statusMessage)
        assertEquals(3, aiService.polishCalls.size)

        val savedTable = repo.getAllAttachmentsSnapshot().single { it.type == AttachmentType.TABLE.name }
        val decoded = CanvasTableData.decode(savedTable.uriOrUrl)
        assertEquals("Item", decoded.cells[0][0])
        assertEquals("Qty", decoded.cells[0][1])
        assertEquals("Apples", decoded.cells[1][0])
        assertEquals("42 pcs.", decoded.cells[1][1])

        // Note body untouched and cell ink strokes cleared
        assertEquals("Keep this body intact", coordinator.uiState.value.body)
        assertTrue(coordinator.uiState.value.strokes.isEmpty())
    }

    @Test
    fun aiPerCellTablePolish_partialAndTotalAiFailureOrBlankResponse_fallsBackToRawOcrWithoutWipingCells() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = ConfigurableRecognizer(
            recognizeHandler = { strokes ->
                val box = strokes.first().boundingBox()!!
                val text = when {
                    box.centerX < 400f && box.centerY < 350f -> "RawHdr"
                    box.centerX >= 400f && box.centerY < 350f -> "RawCol2"
                    box.centerX < 400f && box.centerY >= 350f -> "RawRow2"
                    else -> "RawEnd"
                }
                Result.success(text)
            }
        )

        // Scenario A: Partial failure — cell 1 polished, cell 2 returns failure, cell 3 returns blank
        val aiService = ConfigurableAiService(
            polishHandler = { raw, _ ->
                when (raw) {
                    "RawHdr" -> Result.success("Header")
                    "RawCol2" -> Result.failure(RuntimeException("LLM timeout"))
                    "RawRow2" -> Result.success("   ")
                    else -> Result.failure(RuntimeException("Unavailable"))
                }
            }
        )

        val coordinator = NotesCoordinator(repo, recognizer, aiService)
        val note = coordinator.createNewNote(initialTitle = "Fallback Table", initialBody = "Body untouched")
        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(2, 2, mapOf((1 to 1) to "Existing")),
            posX = 100f,
            posY = 200f,
            widthDp = 300f,
            heightDp = 150f
        )

        coordinator.addStroke(penStroke(150f, 250f, 250f, 270f, timestampStart = 1000L)) // (0,0)
        coordinator.addStroke(penStroke(450f, 250f, 550f, 270f, timestampStart = 2000L)) // (0,1)
        coordinator.addStroke(penStroke(150f, 410f, 250f, 430f, timestampStart = 3000L)) // (1,0)

        val partialRes = coordinator.polishAndInsertHandwriting(isLocalAiActive = true, density = 2.0f)
        assertTrue(partialRes.isSuccess)
        assertFalse(coordinator.uiState.value.isPolishingHandwriting)

        val afterPartial = CanvasTableData.decode(
            repo.getAllAttachmentsSnapshot().single { it.type == AttachmentType.TABLE.name }.uriOrUrl
        )
        assertEquals("Header", afterPartial.cells[0][0])
        assertEquals("RawCol2", afterPartial.cells[0][1])
        assertEquals("RawRow2", afterPartial.cells[1][0])
        assertEquals("Existing", afterPartial.cells[1][1])
        assertTrue(coordinator.uiState.value.strokes.isEmpty())

        // Scenario B: Total AI failure across all cells -> falls back to raw OCR & appends cleanly
        aiService.polishHandler = { _, _ -> Result.failure(IllegalStateException("Offline error")) }
        coordinator.addStroke(penStroke(450f, 410f, 550f, 430f, timestampStart = 4000L)) // (1,1) -> appends to "Existing"
        coordinator.addStroke(penStroke(450f, 260f, 550f, 280f, timestampStart = 5000L)) // (0,1) -> appends to "RawCol2"

        val totalFailRes = coordinator.polishAndInsertHandwriting(isLocalAiActive = true, density = 2.0f)
        assertTrue(totalFailRes.isSuccess)
        assertEquals("Filled 2 table cell(s) (OCR fallback)", coordinator.uiState.value.statusMessage)
        assertFalse(coordinator.uiState.value.isPolishingHandwriting)

        val afterTotalFail = CanvasTableData.decode(
            repo.getAllAttachmentsSnapshot().single { it.type == AttachmentType.TABLE.name }.uriOrUrl
        )
        assertEquals("Existing RawEnd", afterTotalFail.cells[1][1])
        assertEquals("RawCol2 RawCol2", afterTotalFail.cells[0][1])
        assertEquals("Body untouched", coordinator.uiState.value.body)
    }

    @Test
    fun aiHandDrawnTablePolish_successAndFailureFallback_preservesMarkdownTable() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = ConfigurableRecognizer(
            recognizeHandler = { Result.success("CelVal") }
        )
        val aiService = ConfigurableAiService(
            polishHandler = { _, isMarkdownTable ->
                assertTrue(isMarkdownTable)
                Result.success("| CelVal |  |\n| :--- | ---: |\n|  |  |")
            }
        )
        val coordinator = NotesCoordinator(repo, recognizer, aiService)
        coordinator.createNewNote(initialTitle = "Hand Table", initialBody = "Summary:")

        suspend fun draw2x2GridWithCellInk() {
            // 2x2 framed grid (6 strokes)
            coordinator.addStroke(lineStroke(100f, 100f, 400f, 100f))
            coordinator.addStroke(lineStroke(100f, 300f, 400f, 300f))
            coordinator.addStroke(lineStroke(100f, 100f, 100f, 300f))
            coordinator.addStroke(lineStroke(400f, 100f, 400f, 300f))
            coordinator.addStroke(lineStroke(100f, 200f, 400f, 200f))
            coordinator.addStroke(lineStroke(250f, 100f, 250f, 300f))
            // Ink inside top-left cell (0,0)
            coordinator.addStroke(penStroke(140f, 140f, 190f, 160f, timestampStart = 5000L))
        }

        // 1. AI succeeds
        draw2x2GridWithCellInk()
        assertNotNull(HandDrawnTableDetector.detectTable(coordinator.uiState.value.strokes))
        val successRes = coordinator.polishAndInsertHandwriting(isLocalAiActive = true)
        assertTrue(successRes.isSuccess)
        assertTrue(coordinator.uiState.value.body.contains("| CelVal |  |\n| :--- | ---: |"))
        assertEquals("Polished with Local AI", coordinator.uiState.value.statusMessage)
        assertTrue(coordinator.uiState.value.strokes.isEmpty())

        // 2. AI fails -> falls back to raw ML Kit Markdown table
        aiService.polishHandler = { _, _ -> Result.failure(RuntimeException("Model unavailable")) }
        draw2x2GridWithCellInk()
        val fallbackRes = coordinator.polishAndInsertHandwriting(isLocalAiActive = true)
        assertTrue(fallbackRes.isSuccess)
        assertTrue(fallbackRes.getOrThrow().contains("CelVal"))
        assertTrue(coordinator.uiState.value.body.contains("CelVal"))
        assertEquals("Inserted 2×2 Markdown table", coordinator.uiState.value.statusMessage)
        assertTrue(coordinator.uiState.value.strokes.isEmpty())
    }

    @Test
    fun handDrawnTablePolish_aiReturnsNonTableProse_fallsBackToRawMarkdownTable() = runTest {
        val repo = InMemoryNoteRepository()
        val recognizer = ConfigurableRecognizer(
            recognizeHandler = { Result.success("RawCell") }
        )
        val aiService = ConfigurableAiService(
            polishHandler = { _, isMarkdownTable ->
                assertTrue(isMarkdownTable)
                Result.success("Sure! Here is a clean prose summary of your handwritten notes without any table pipes.")
            }
        )
        val coordinator = NotesCoordinator(repo, recognizer, aiService)
        coordinator.createNewNote(initialTitle = "Table Guard", initialBody = "Header:")

        // Draw 2x2 framed grid (6 strokes) + ink inside top-left cell (0,0)
        coordinator.addStroke(lineStroke(100f, 100f, 400f, 100f))
        coordinator.addStroke(lineStroke(100f, 300f, 400f, 300f))
        coordinator.addStroke(lineStroke(100f, 100f, 100f, 300f))
        coordinator.addStroke(lineStroke(400f, 100f, 400f, 300f))
        coordinator.addStroke(lineStroke(100f, 200f, 400f, 200f))
        coordinator.addStroke(lineStroke(250f, 100f, 250f, 300f))
        coordinator.addStroke(penStroke(140f, 140f, 190f, 160f, timestampStart = 5000L))

        assertNotNull(HandDrawnTableDetector.detectTable(coordinator.uiState.value.strokes))
        val result = coordinator.polishAndInsertHandwriting(isLocalAiActive = true)
        assertTrue(result.isSuccess)

        val inserted = result.getOrThrow()
        assertTrue(inserted.contains("|"))
        assertTrue(inserted.contains("RawCell"))
        assertFalse(inserted.contains("prose summary"))
        assertTrue(coordinator.uiState.value.body.contains("RawCell"))
        assertFalse(coordinator.uiState.value.body.contains("prose summary"))
        assertEquals("Inserted 2×2 Markdown table", coordinator.uiState.value.statusMessage)
        assertFalse(coordinator.uiState.value.isPolishingHandwriting)
        assertTrue(coordinator.uiState.value.strokes.isEmpty())
        assertEquals(1, aiService.polishCalls.size)
        assertTrue(aiService.polishCalls.single().second)
    }

    // -------------------------------------------------------------------------
    // 3. Full Backup Export -> Import Round-Trip
    // -------------------------------------------------------------------------

    @Test
    fun backupRoundTrip_notebooksPagedTableTextBoxImageInkPinned_preserves100PercentFidelity() = runTest {
        val sourceRepo = InMemoryNoteRepository()
        val sourceCoord = NotesCoordinator(sourceRepo, ConfigurableRecognizer(), ConfigurableAiService())

        // Note 1: Pinned, Paged, Cornell template, Work notebook, rich ink & multiple attachment types
        val workNote = sourceCoord.createNewNote(
            initialTitle = "Q4 Architecture",
            initialBody = "Page 1: Core design\n\nPage 2: Migration plan",
            folder = "Work"
        )
        sourceCoord.togglePinActiveNote()
        sourceCoord.togglePagedMode()
        sourceCoord.updatePaperTemplate(PaperTemplate.CORNELL)

        val pen = penStroke(15f, 25f, 95f, 45f, timestampStart = 100L, colorArgb = 0xFF0044CCL, width = 5f)
        val highlight = penStroke(10f, 30f, 110f, 30f, timestampStart = 200L, colorArgb = 0x80FFEB3BL, width = 18f, isHighlighter = true)
        val shape = penStroke(200f, 200f, 320f, 280f, timestampStart = 300L, isShape = true)
        sourceCoord.addStroke(pen)
        sourceCoord.addStroke(highlight)
        sourceCoord.addStroke(shape)

        val tableData = CanvasTableData.create(
            rows = 3,
            cols = 2,
            cellTexts = mapOf(
                (0 to 0) to "Metric",
                (0 to 1) to "Target",
                (1 to 0) to "Latency | p99",
                (1 to 1) to "< 50ms",
                (2 to 0) to "Uptime",
                (2 to 1) to "99.95%"
            )
        )
        val tableAttId = sourceCoord.addCanvasTable(
            noteId = workNote.id,
            tableData = tableData,
            posX = 48f,
            posY = 180f,
            widthDp = 420f,
            heightDp = 220f
        )
        val textBoxId = sourceCoord.addTextBox(
            initialText = "Callout: Ship before Friday",
            posX = 64f,
            posY = 440f
        ).getOrThrow()
        val imageId = sourceCoord.addAttachment(
            type = AttachmentType.IMAGE,
            uriOrUrl = "content://media/images/diagram_99.png",
            label = "System Diagram",
            posX = 120f,
            posY = 600f
        ).getOrThrow()
        // Apply custom crop & dimensions to the image attachment
        val rawImage = sourceRepo.getAllAttachmentsSnapshot().single { it.id == imageId }
        sourceCoord.updateAttachment(
            rawImage.copy(
                widthDp = 512f,
                heightDp = 384f,
                cropLeft = 0.1f,
                cropTop = 0.15f,
                cropRight = 0.85f,
                cropBottom = 0.9f
            )
        )
        val linkId = sourceCoord.addAttachment(
            type = AttachmentType.LINK,
            uriOrUrl = "developer.android.com/jetpack",
            label = "Jetpack Docs"
        ).getOrThrow()

        // Note 2: Physics notebook, Grid template, Audio attachment, ink stroke
        val physicsNote = sourceCoord.createNewNote(
            initialTitle = "Electromagnetism",
            initialBody = "Maxwell equations overview",
            folder = "Physics"
        )
        sourceCoord.updatePaperTemplate(PaperTemplate.GRID)
        val physicsStroke = penStroke(300f, 120f, 380f, 160f, timestampStart = 500L)
        sourceCoord.addStroke(physicsStroke)
        val audioId = sourceCoord.addAttachment(
            type = AttachmentType.AUDIO,
            uriOrUrl = "file:///storage/audio/lecture3.m4a",
            label = "Lecture 3"
        ).getOrThrow()

        // Note 3: Daily notebook, Dark template, Video attachment
        val dailyNote = sourceCoord.createNewNote(
            initialTitle = "2026-12-12",
            initialBody = DailyNoteHelper.buildDailyNoteBody("2026-12-12"),
            folder = "Daily"
        )
        sourceCoord.updatePaperTemplate(PaperTemplate.DARK)
        val videoId = sourceCoord.addAttachment(
            type = AttachmentType.VIDEO,
            uriOrUrl = "content://media/video/demo.mp4",
            label = "Demo Clip"
        ).getOrThrow()

        // Export & inspect backup JSON
        val backupJson = sourceCoord.createBackupJson()
        val metadata = BackupCodec.inspect(backupJson).getOrThrow()
        assertTrue(metadata.checksumVerified)
        assertEquals(BackupCodec.CURRENT_SCHEMA_VERSION, metadata.schemaVersion)
        assertEquals(3, metadata.noteCount)
        assertEquals(6, metadata.attachmentCount)

        // Restore into a completely fresh repository + coordinator
        val destRepo = InMemoryNoteRepository()
        val destCoord = NotesCoordinator(destRepo, ConfigurableRecognizer(), ConfigurableAiService())
        val restoreResult = destCoord.restoreFromBackupJson(backupJson)
        assertTrue(restoreResult.isSuccess)
        assertEquals("Restored 3 notes and 6 attachments.", destCoord.uiState.value.statusMessage)

        // Verify 100% note fidelity
        assertEquals(3, destRepo.getAllNotesSnapshot().size)
        val rWork = destRepo.getNoteById(workNote.id)!!
        assertEquals("Q4 Architecture", rWork.title)
        assertEquals("Page 1: Core design\n\nPage 2: Migration plan", rWork.body)
        assertEquals("Work", rWork.folder)
        assertTrue(rWork.isPinned)
        assertTrue(rWork.isPaged)
        assertEquals(PaperTemplate.CORNELL.name, rWork.paperTemplate)
        assertEquals(listOf(pen, highlight, shape), StrokeJsonCodec.decode(rWork.inkStrokesJson))

        val rPhysics = destRepo.getNoteById(physicsNote.id)!!
        assertEquals("Physics", rPhysics.folder)
        assertFalse(rPhysics.isPinned)
        assertFalse(rPhysics.isPaged)
        assertEquals(PaperTemplate.GRID.name, rPhysics.paperTemplate)
        assertEquals(listOf(physicsStroke), StrokeJsonCodec.decode(rPhysics.inkStrokesJson))

        val rDaily = destRepo.getNoteById(dailyNote.id)!!
        assertEquals("Daily", rDaily.folder)
        assertEquals(PaperTemplate.DARK.name, rDaily.paperTemplate)

        // Verify 100% attachment fidelity (TABLE, TEXT_BOX, IMAGE geometry/crop, LINK, AUDIO, VIDEO)
        val byId = destRepo.getAllAttachmentsSnapshot().associateBy { it.id }
        assertEquals(6, byId.size)

        val rTable = byId[tableAttId]!!
        assertEquals(workNote.id, rTable.noteId)
        assertEquals(AttachmentType.TABLE.name, rTable.type)
        assertEquals(48f, rTable.posX, 0.001f)
        assertEquals(180f, rTable.posY, 0.001f)
        assertEquals(420f, rTable.widthDp, 0.001f)
        assertEquals(220f, rTable.heightDp, 0.001f)
        val decodedTable = CanvasTableData.decode(rTable.uriOrUrl)
        assertEquals(tableData, decodedTable)

        val rTextBox = byId[textBoxId]!!
        assertEquals(AttachmentType.TEXT_BOX.name, rTextBox.type)
        assertEquals("Callout: Ship before Friday", rTextBox.uriOrUrl)
        assertEquals(64f, rTextBox.posX, 0.001f)
        assertEquals(440f, rTextBox.posY, 0.001f)

        val rImage = byId[imageId]!!
        assertEquals(AttachmentType.IMAGE.name, rImage.type)
        assertEquals(512f, rImage.widthDp, 0.001f)
        assertEquals(384f, rImage.heightDp, 0.001f)
        assertEquals(0.1f, rImage.cropLeft, 0.001f)
        assertEquals(0.15f, rImage.cropTop, 0.001f)
        assertEquals(0.85f, rImage.cropRight, 0.001f)
        assertEquals(0.9f, rImage.cropBottom, 0.001f)

        assertEquals("https://developer.android.com/jetpack", byId[linkId]!!.uriOrUrl)
        assertEquals("file:///storage/audio/lecture3.m4a", byId[audioId]!!.uriOrUrl)
        assertEquals("content://media/video/demo.mp4", byId[videoId]!!.uriOrUrl)
    }

    @Test
    fun backupCodec_tamperedTableCellJsonAndInvalidSchemaVersion_rejectedCleanly() = runTest {
        val sourceRepo = InMemoryNoteRepository()
        val sourceCoord = NotesCoordinator(sourceRepo, ConfigurableRecognizer(), ConfigurableAiService())
        val note = sourceCoord.createNewNote(initialTitle = "Ledger", initialBody = "Q4")
        sourceCoord.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(2, 2, mapOf((0 to 0) to "Revenue", (0 to 1) to "1000")),
            posX = 40f,
            posY = 120f,
            widthDp = 320f,
            heightDp = 160f
        )

        val validJson = sourceCoord.createBackupJson()

        // 1. Tampering with a table cell value inside uriOrUrl fails checksum validation
        val tamperedTableJson = validJson.replace("1000", "9999")
        val destRepo = InMemoryNoteRepository()
        val destCoord = NotesCoordinator(destRepo, ConfigurableRecognizer(), ConfigurableAiService())
        val tamperedRes = destCoord.restoreFromBackupJson(tamperedTableJson)
        assertTrue(tamperedRes.isFailure)
        assertTrue(tamperedRes.exceptionOrNull() is BackupCodecException)
        assertTrue(tamperedRes.exceptionOrNull()!!.message!!.contains("checksum mismatch", ignoreCase = true))
        assertTrue(destRepo.getAllNotesSnapshot().isEmpty())
        assertTrue(destRepo.getAllAttachmentsSnapshot().isEmpty())

        // 2. Unsupported schema version & blank payload fail cleanly
        val futureSchemaJson = validJson.replace("\"schemaVersion\": 1", "\"schemaVersion\": 99")
        val schemaRes = destCoord.restoreFromBackupJson(futureSchemaJson)
        assertTrue(schemaRes.isFailure)
        assertTrue(schemaRes.exceptionOrNull() is BackupCodecException)
        assertTrue(destCoord.restoreFromBackupJson("   ").isFailure)
    }

    // -------------------------------------------------------------------------
    // 4. Knowledge Graph + Note Lifecycle
    // -------------------------------------------------------------------------

    @Test
    fun knowledgeGraph_wikiLinksBacklinksAndLinkRemovalOrRename_updatesWithZeroStaleEdges() = runTest {
        val repo = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(repo, ConfigurableRecognizer(), ConfigurableAiService())

        val arch = coordinator.createNewNote(
            initialTitle = "Architecture",
            initialBody = "Uses [[Storage Engine]], [[AI Router]], self [[Architecture]], and missing [[Ghost]]."
        )
        val storage = coordinator.createNewNote(
            initialTitle = "Storage Engine",
            initialBody = "Back to [[architecture]] overview."
        )
        val aiRouter = coordinator.createNewNote(
            initialTitle = "AI Router",
            initialBody = "Routes requests between local and cloud."
        )

        // Initial graph: arch -> storage, arch -> aiRouter, storage -> arch (no self-loop, no ghost)
        val initialGraph = KnowledgeGraphEngine.buildGraph(repo.getAllNotesSnapshot())
        assertEquals(3, initialGraph.nodes.size)
        assertEquals(
            setOf(
                GraphEdge(arch.id, storage.id),
                GraphEdge(arch.id, aiRouter.id),
                GraphEdge(storage.id, arch.id)
            ),
            initialGraph.edges.toSet()
        )
        assertEquals(listOf(arch.id), initialGraph.backlinks[aiRouter.id]!!.map { it.id })
        assertEquals(listOf(storage.id), initialGraph.backlinks[arch.id]!!.map { it.id })
        assertEquals(3, initialGraph.nodes.single { it.noteId == arch.id }.linkCount)

        // Remove [[AI Router]] from Architecture -> zero stale edges to AI Router
        coordinator.selectNote(repo.getNoteById(arch.id)!!)
        coordinator.updateBody("Uses [[Storage Engine]] only.")

        val afterRemoval = KnowledgeGraphEngine.buildGraph(repo.getAllNotesSnapshot())
        assertEquals(
            setOf(
                GraphEdge(arch.id, storage.id),
                GraphEdge(storage.id, arch.id)
            ),
            afterRemoval.edges.toSet()
        )
        assertTrue(afterRemoval.backlinks[aiRouter.id]!!.isEmpty())
        assertEquals(0, afterRemoval.nodes.single { it.noteId == aiRouter.id }.linkCount)

        // Rename "Storage Engine" -> "Room Storage": old [[Storage Engine]] link no longer produces a stale edge
        coordinator.selectNote(repo.getNoteById(storage.id)!!)
        coordinator.updateTitle("Room Storage")

        val afterRename = KnowledgeGraphEngine.buildGraph(repo.getAllNotesSnapshot())
        assertEquals(setOf(GraphEdge(storage.id, arch.id)), afterRename.edges.toSet())
        assertTrue(afterRename.backlinks[storage.id]!!.isEmpty())

        // Update Architecture to link [[Room Storage]] -> edge reconnects cleanly
        coordinator.selectNote(repo.getNoteById(arch.id)!!)
        coordinator.updateBody("Uses [[Room Storage]] now.")
        val afterRelink = KnowledgeGraphEngine.buildGraph(repo.getAllNotesSnapshot())
        assertTrue(GraphEdge(arch.id, storage.id) in afterRelink.edges)
        assertEquals(listOf(arch.id), afterRelink.backlinks[storage.id]!!.map { it.id })
    }

    @Test
    fun knowledgeGraph_openOrCreateWikiLinkAndNoteDeletion_cleansUpNodesEdgesAndTags() = runTest {
        val repo = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(repo, ConfigurableRecognizer(), ConfigurableAiService())

        val hub = coordinator.createNewNote(
            initialTitle = "Hub",
            initialBody = "# Heading\nSee [[Sprint Goals]] #Planning #q4"
        )
        assertEquals(listOf("#planning", "#q4"), KnowledgeGraphEngine.extractTags(hub.body))

        // openOrCreateWikiLink creates missing note and switches to it
        val sprint = coordinator.openOrCreateWikiLink("Sprint Goals")
        assertNotNull(sprint)
        assertEquals("Sprint Goals", sprint!!.title)
        assertEquals(sprint.id, coordinator.activeNoteId.value)

        // Calling again with different casing reopens the existing note without duplicating
        coordinator.selectNote(repo.getNoteById(hub.id)!!)
        val reopened = coordinator.openOrCreateWikiLink("  sprint goals  ")
        assertEquals(sprint.id, reopened!!.id)
        assertEquals(2, repo.getAllNotesSnapshot().size)

        // Add backlink from Sprint Goals -> Hub
        coordinator.updateBody("Linked from [[Hub]]")
        val linkedGraph = KnowledgeGraphEngine.buildGraph(repo.getAllNotesSnapshot())
        assertEquals(2, linkedGraph.edges.size)

        // Delete Sprint Goals -> graph has zero stale edges or ghost backlinks
        coordinator.deleteNote(repo.getNoteById(sprint.id)!!)
        val postDeleteGraph = KnowledgeGraphEngine.buildGraph(repo.getAllNotesSnapshot())
        assertEquals(1, postDeleteGraph.nodes.size)
        assertTrue(postDeleteGraph.edges.isEmpty())
        assertTrue(postDeleteGraph.backlinks[hub.id]!!.isEmpty())
        assertEquals(0, postDeleteGraph.nodes.single { it.noteId == hub.id }.linkCount)
    }

    // -------------------------------------------------------------------------
    // 5. Math Mode End-to-End
    // -------------------------------------------------------------------------

    @Test
    fun mathMode_livePreviewAndDoubleTapCommitAtCaretAndInTableCell_preservesSurroundingText() = runTest {
        val repo = InMemoryNoteRepository()
        var nextOcr = "2(3 + 4) × 5 ="
        val recognizer = ConfigurableRecognizer(recognizeHandler = { Result.success(nextOcr) })
        val coordinator = NotesCoordinator(repo, recognizer, ConfigurableAiService())

        val note = coordinator.createNewNote(
            initialTitle = "Math Scratchpad",
            initialBody = "Result: and next step."
        )

        // 1. Write math ink -> live preview solves WITHOUT mutating note body
        coordinator.addStroke(penStroke(30f, 60f, 160f, 60f, timestampStart = 1000L))
        val previewRes = coordinator.refreshHandwritingPreview()
        assertTrue(previewRes.isSuccess)
        assertEquals("2(3 + 4) × 5 =", coordinator.uiState.value.liveHandwritingPreview)
        assertEquals("2*(3 + 4) * 5 = 70", coordinator.uiState.value.mathSolutionPreview)
        assertEquals("Result: and next step.", coordinator.uiState.value.body)

        // 2. Double-tap commit in Math mode at caret offset 7 ("Result:| and next step.")
        val commitRes = coordinator.commitHandwritingPreview(
            insertAtOffset = 7,
            isMathMode = true
        )
        assertTrue(commitRes.isSuccess)
        assertEquals("2*(3 + 4) * 5 = 70", commitRes.getOrNull())
        assertEquals("Result: 2*(3 + 4) * 5 = 70 and next step.", coordinator.uiState.value.body)
        assertEquals("Result: 2*(3 + 4) * 5 = 70 and next step.", repo.getNoteById(note.id)!!.body)
        assertEquals("", coordinator.uiState.value.liveHandwritingPreview)
        assertEquals("", coordinator.uiState.value.mathSolutionPreview)
        assertTrue(coordinator.uiState.value.strokes.isEmpty())
        assertTrue(coordinator.uiState.value.canUndo)
        assertEquals("Solved & inserted: 2*(3 + 4) * 5 = 70", coordinator.uiState.value.statusMessage)

        // 3. Math mode inside an interactive TABLE cell
        coordinator.addCanvasTable(
            noteId = note.id,
            tableData = CanvasTableData.create(2, 2),
            posX = 100f,
            posY = 200f,
            widthDp = 300f,
            heightDp = 150f
        )
        nextOcr = "√144 + 15% * 200 ="
        // Write inside cell (0,1): x in [400..700], y in [200..350] at density=2.0f
        coordinator.addStroke(penStroke(450f, 250f, 560f, 270f, timestampStart = 2000L))
        val tableMathCommit = coordinator.commitHandwritingPreview(isMathMode = true, density = 2.0f)
        assertTrue(tableMathCommit.isSuccess)
        assertEquals("sqrt(144) + 15% * 200 = 42", tableMathCommit.getOrNull())

        val savedTable = CanvasTableData.decode(
            repo.getAllAttachmentsSnapshot().single { it.type == AttachmentType.TABLE.name }.uriOrUrl
        )
        assertEquals("sqrt(144) + 15% * 200 = 42", savedTable.cells[0][1])
        // Surrounding note body completely untouched
        assertEquals("Result: 2*(3 + 4) * 5 = 70 and next step.", coordinator.uiState.value.body)
    }

    @Test
    fun mathMode_invalidMathExpressions_gracefullyFallBackWithoutCrashingOrCorruptingBody() = runTest {
        val repo = InMemoryNoteRepository()
        val invalidExpressions = listOf(
            "10 / 0",
            "sqrt(-16)",
            "2 + * 3",
            "Meeting at 3pm"
        )
        var currentExpr = ""
        val recognizer = ConfigurableRecognizer(recognizeHandler = { Result.success(currentExpr) })
        val coordinator = NotesCoordinator(repo, recognizer, ConfigurableAiService())
        coordinator.createNewNote(initialTitle = "Invalid Math", initialBody = "Header")

        var expectedBody = "Header"
        for ((idx, expr) in invalidExpressions.withIndex()) {
            assertTrue(
                "Expected MathExpressionEvaluator to reject '$expr'",
                MathExpressionEvaluator.evaluate(expr).isFailure
            )
            currentExpr = expr
            coordinator.addStroke(penStroke(20f, 40f + idx * 30f, 120f, 40f + idx * 30f, timestampStart = 1000L + idx * 500L))

            val preview = coordinator.refreshHandwritingPreview()
            assertTrue(preview.isSuccess)
            assertEquals(expr, coordinator.uiState.value.liveHandwritingPreview)
            assertEquals("", coordinator.uiState.value.mathSolutionPreview)

            val commit = coordinator.commitHandwritingPreview(isMathMode = true)
            assertTrue(commit.isSuccess)
            assertEquals(expr, commit.getOrNull())
            expectedBody = "$expectedBody\n$expr"
            assertEquals(expectedBody, coordinator.uiState.value.body)
            assertTrue(coordinator.uiState.value.strokes.isEmpty())
        }
    }

    // -------------------------------------------------------------------------
    // 6. Voice Dictation -> Note Body + Undo
    // -------------------------------------------------------------------------

    @Test
    fun voiceDictation_partialAndFinalSegmentsIntoCoordinator_cleanSpacingPunctuationAndUndoIsolation() = runTest {
        val repo = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(repo, ConfigurableRecognizer(), ConfigurableAiService())
        val note = coordinator.createNewNote(
            initialTitle = "Voice Memo",
            initialBody = "Meeting agenda:"
        )

        // Add an ink stroke alongside typed text to verify ink undo never clobbers dictated body
        coordinator.addStroke(penStroke(20f, 20f, 80f, 20f, timestampStart = 100L))
        assertEquals(1, coordinator.uiState.value.strokes.size)

        val preDictationBody = coordinator.uiState.value.body
        var livePartialBuffer = ""

        // Stream partial transcripts -> update live buffer only, NEVER mutate persisted note body
        val partial1 = VoiceDictationHelper.selectBestTranscript(listOf("  ship v2.8  ", "ship"))
        livePartialBuffer = partial1.orEmpty()
        assertEquals("ship v2.8", livePartialBuffer)
        assertEquals("Meeting agenda:", coordinator.uiState.value.body)

        // Commit final segment 1 using confidence scores -> picks highest-confidence candidate
        val final1 = VoiceDictationHelper.selectBestTranscript(
            candidates = listOf("  ship v2.8 today ", "  Ship v2.8.3 today.  ", "skip v2.8.3"),
            confidenceScores = floatArrayOf(0.55f, 0.96f, 0.40f)
        )
        assertEquals("Ship v2.8.3 today.", final1)
        livePartialBuffer = ""
        coordinator.appendToBody(final1!!)

        // Blank/pause segment ignored cleanly
        val blankPause = VoiceDictationHelper.selectBestTranscript(listOf("   ", "\n\t"))
        assertNull(blankPause)

        // Commit final segment 2 with leading/trailing whitespace & punctuation
        val final2 = VoiceDictationHelper.selectBestTranscript(
            candidates = listOf("  Verify backup checksums!  "),
            confidenceScores = floatArrayOf(-1f)
        )
        assertEquals("Verify backup checksums!", final2)
        coordinator.appendToBody(final2!!)

        val expectedAfterDictation = "Meeting agenda:\nShip v2.8.3 today.\nVerify backup checksums!"
        assertEquals(expectedAfterDictation, coordinator.uiState.value.body)
        assertEquals(expectedAfterDictation, repo.getNoteById(note.id)!!.body)
        assertEquals("", livePartialBuffer)

        // Auto-restart policy distinguishes transient pauses from fatal errors
        assertTrue(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_SPEECH_TIMEOUT))
        assertTrue(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_NO_MATCH))
        assertFalse(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS))
        assertFalse(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_NETWORK))

        // Undoing ink stroke must NOT alter dictated text body
        coordinator.undoStroke()
        assertTrue(coordinator.uiState.value.strokes.isEmpty())
        assertEquals(expectedAfterDictation, coordinator.uiState.value.body)

        // Reverting dictated body restores exact pre-dictation snapshot cleanly
        coordinator.updateBody(preDictationBody)
        assertEquals("Meeting agenda:", coordinator.uiState.value.body)
        assertEquals("Meeting agenda:", repo.getNoteById(note.id)!!.body)
    }

    // -------------------------------------------------------------------------
    // 7. Extensions Pipeline (Templates, Slash Commands, Pomodoro, Daily Notes, Flashcards, Dataview)
    // -------------------------------------------------------------------------

    @Test
    fun extensionsPipeline_templateInsertionSlashExpansionAndDailyNote_neverClobberExistingContent() = runTest {
        val repo = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(repo, ConfigurableRecognizer(), ConfigurableAiService())

        val workNote = coordinator.createNewNote(
            initialTitle = "Q4 Review",
            initialBody = "Existing notes before template.",
            folder = "Engineering"
        )

        // 1. Insert built-in template -> renders variables & appends without clobbering existing body
        val meetingTemplate = ExtensionPackCodec.builtInTemplates().first { it.slashCommand == "/meeting" }
        coordinator.insertRenderedTemplate(meetingTemplate)
        val afterTemplate = coordinator.uiState.value.body
        assertTrue(afterTemplate.startsWith("Existing notes before template.\n"))
        assertTrue(afterTemplate.contains("# Meeting: Q4 Review"))
        assertTrue(afterTemplate.contains("Workspace: Engineering"))
        assertFalse(afterTemplate.contains("{{title}}"))
        assertFalse(afterTemplate.contains("{{folder}}"))
        assertEquals("Inserted template: Meeting Agenda", coordinator.uiState.value.statusMessage)

        // 2. Expand trailing slash command from starter pack without clobbering preceding text
        val allTemplates = ExtensionPackCodec.builtInTemplates() + ExtensionPackCodec.starterStudyPack().templates
        val withSlash = "$afterTemplate\n/exam-review"
        val expanded = TemplateEngine.expandTrailingSlashCommand(
            body = withSlash,
            templates = allTemplates,
            noteTitle = coordinator.uiState.value.title,
            folder = coordinator.uiState.value.folder,
            dateStr = "2026-12-12",
            timeStr = "14:30"
        )
        assertNotNull(expanded)
        assertTrue(expanded!!.startsWith("Existing notes before template."))
        assertTrue(expanded.contains("# Exam Review: Q4 Review"))
        assertTrue(expanded.contains("Date: 2026-12-12 | Folder: Engineering"))
        assertFalse(expanded.endsWith("/exam-review"))
        coordinator.updateBody(expanded)

        // URL ending in a slash command path must NOT falsely expand
        assertNull(
            TemplateEngine.expandTrailingSlashCommand(
                body = "Check https://example.com/meeting",
                templates = allTemplates,
                noteTitle = "Q4 Review",
                folder = "Engineering",
                dateStr = "2026-12-12",
                timeStr = "14:30"
            )
        )

        // 3. Open or create Daily Note -> creates new note in "Daily" folder without touching Q4 Review
        val daily = coordinator.openOrCreateDailyNote("2026-12-12")
        assertEquals("2026-12-12", daily.title)
        assertEquals("Daily", daily.folder)
        assertEquals("Created daily note: 2026-12-12", coordinator.uiState.value.statusMessage)
        assertTrue(coordinator.uiState.value.body.contains("# Daily Note — 2026-12-12"))

        // Add custom entry to daily note, switch away, then reopen daily note -> zero clobbering, zero duplicates
        coordinator.appendToBody("- Completed integration audit")
        coordinator.selectNote(repo.getNoteById(workNote.id)!!)
        assertTrue(coordinator.uiState.value.body.startsWith("Existing notes before template."))

        val reopenedDaily = coordinator.openOrCreateDailyNote("  2026-12-12  ")
        assertEquals(daily.id, reopenedDaily.id)
        assertEquals(2, repo.getAllNotesSnapshot().size)
        assertTrue(coordinator.uiState.value.body.contains("- Completed integration audit"))
        assertEquals("Opened daily note: 2026-12-12", coordinator.uiState.value.statusMessage)
    }

    @Test
    fun extensionsPipeline_pomodoroModesCountdownFormattingAndCoreExtensions_handleBoundariesCleanly() {
        // Pomodoro presets
        assertEquals("25/5", PomodoroMode.CLASSIC.label)
        assertEquals(25, PomodoroMode.CLASSIC.focusMinutes)
        assertEquals(5, PomodoroMode.CLASSIC.breakMinutes)
        assertEquals("50/10", PomodoroMode.DEEP.label)
        assertEquals(50, PomodoroMode.DEEP.focusMinutes)
        assertEquals(10, PomodoroMode.DEEP.breakMinutes)

        // Countdown formatting including boundaries and negative clamping
        assertEquals("25:00", formatCountdown(PomodoroMode.CLASSIC.focusMinutes * 60))
        assertEquals("05:00", formatCountdown(PomodoroMode.CLASSIC.breakMinutes * 60))
        assertEquals("50:00", formatCountdown(PomodoroMode.DEEP.focusMinutes * 60))
        assertEquals("04:09", formatCountdown(249))
        assertEquals("00:00", formatCountdown(0))
        assertEquals("00:00", formatCountdown(-120))

        // Core extensions default enabled set includes all 6 modules
        val defaults = CoreExtensionId.defaultEnabledIds()
        assertEquals(6, defaults.size)
        assertTrue(CoreExtensionId.POMODORO_TIMER.id in defaults)
        assertTrue(CoreExtensionId.DAILY_NOTES.id in defaults)
        assertTrue(CoreExtensionId.TEMPLATES.id in defaults)
        assertTrue(CoreExtensionId.FLASHCARDS.id in defaults)
        assertTrue(CoreExtensionId.DATAVIEW.id in defaults)
        assertTrue(CoreExtensionId.STYLUS_PRO.id in defaults)

        // Custom extension pack round-trip preserves templates & AI actions
        val pack = ExtensionPackCodec.starterStudyPack()
        val decoded = ExtensionPackCodec.decodePack(ExtensionPackCodec.encodePack(pack)).getOrThrow()
        assertEquals(pack, decoded)
    }

    @Test
    fun extensionsPipeline_flashcardsAndDataviewAcrossTemplateAndDailyNotes_endToEndConsistency() = runTest {
        val repo = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(repo, ConfigurableRecognizer(), ConfigurableAiService())

        // Note 1: Lecture template + custom Q::A flashcards + pinned + tag
        coordinator.createNewNote(initialTitle = "Algorithms", initialBody = "#cs #midterm", folder = "Study")
        coordinator.togglePinActiveNote()
        val lectureTemplate = ExtensionPackCodec.builtInTemplates().first { it.slashCommand == "/lecture" }
        coordinator.insertRenderedTemplate(lectureTemplate)
        coordinator.appendToBody("Binary Search :: O(log n) lookup on sorted arrays")
        coordinator.appendToBody("- [x] Finish sorting lab #cs")

        // Note 2: Daily note with custom open task
        coordinator.openOrCreateDailyNote("2026-12-12")
        coordinator.appendToBody("- [ ] Practice spaced repetition #midterm")

        val allNotes = repo.getAllNotesSnapshot()

        // Flashcards extracted across all notes (Lecture template's "## Flashcards (Q::A)" heading + "Term :: Definition" + "Binary Search :: ...")
        val cards = FlashcardEngine.extractCards(allNotes)
        assertEquals(3, cards.size)
        assertTrue(cards.any { it.front == "Term" && it.back == "Definition" })
        assertTrue(cards.any { it.front == "Binary Search" && it.back == "O(log n) lookup on sorted arrays" })

        // SM-2 progression on extracted card
        val r1 = FlashcardEngine.review(Sm2State(), RecallRating.GOOD)
        val r2 = FlashcardEngine.review(r1, RecallRating.GOOD)
        val lapsed = FlashcardEngine.review(r2, RecallRating.AGAIN)
        val recovered = FlashcardEngine.review(lapsed, RecallRating.EASY)
        assertEquals(1, r1.intervalDays)
        assertEquals(6, r2.intervalDays)
        assertEquals(0, lapsed.repetitions)
        assertEquals(1, lapsed.intervalDays)
        assertEquals(4, recovered.intervalDays)
        assertTrue(lapsed.easeFactor >= 1.3)

        // Dataview aggregates tasks, folders, tags, and pinned count accurately
        val summary = DataviewEngine.buildSummary(allNotes)
        assertEquals(2, summary.totalNotes)
        assertEquals(1, summary.pinnedNotes)
        assertEquals(1, summary.notesByFolder["Study"])
        assertEquals(1, summary.notesByFolder["Daily"])
        // Open tasks: "Review notes within 24 hours" (from Lecture template) + "Practice spaced repetition #midterm"
        assertEquals(2, summary.openTasks.size)
        assertEquals(1, summary.completedTasksCount)
        assertEquals(2, summary.tagCounts["#midterm"])
        assertEquals(1, summary.tagCounts["#cs"])
        assertEquals(1, summary.tagCounts["#daily"])
    }
}
