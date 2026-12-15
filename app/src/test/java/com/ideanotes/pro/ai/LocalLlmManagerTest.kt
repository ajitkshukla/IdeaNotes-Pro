package com.ideanotes.pro.ai

import com.ideanotes.pro.cloud.AiBackendMode
import com.ideanotes.pro.cloud.AppSettings
import com.ideanotes.pro.cloud.AppSettingsProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class LocalLlmManagerTest {

    private class FakeSettingsProvider(
        initialMode: AiBackendMode = AiBackendMode.LOCAL_ON_DEVICE,
        initialLocalModelId: String? = null,
        initialApiKey: String = ""
    ) : AppSettingsProvider {
        private var apiKey = initialApiKey
        private var preferredModel = "gemini-2.5-flash"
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

    private class FakeAiService(
        private val tag: String,
        private val polishResponseProvider: ((String, Boolean) -> String)? = null
    ) : AiAssistantService {
        var callCount: Int = 0
        var polishCallCount: Int = 0
        override suspend fun askAboutNote(
            noteTitle: String,
            noteBody: String,
            userPrompt: String
        ): Result<String> {
            callCount++
            return Result.success("$tag:$noteTitle:$userPrompt")
        }

        override suspend fun polishHandwriting(
            rawOcrText: String,
            isMarkdownTable: Boolean
        ): Result<String> {
            polishCallCount++
            val custom = polishResponseProvider?.invoke(rawOcrText, isMarkdownTable)
            return Result.success(custom ?: "$tag:POLISH:$isMarkdownTable:$rawOcrText")
        }
    }

    @Test
    fun modelCatalogIntegrity_isValidAndUnique() {
        val models = LocalLlmCatalog.MODELS
        assertEquals(3, models.size)

        val ids = models.map { it.id }
        val filenames = models.map { it.filename }
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(filenames.size, filenames.toSet().size)

        assertTrue(LocalLlmCatalog.QWEN25_05B_ID in ids)
        assertTrue(LocalLlmCatalog.SMOLLM_135M_ID in ids)
        assertTrue(LocalLlmCatalog.QWEN25_15B_ID in ids)

        models.forEach { spec ->
            assertTrue("ID should not be blank", spec.id.isNotBlank())
            assertTrue("Display name should not be blank", spec.displayName.isNotBlank())
            assertTrue("URL must be HTTPS: ${spec.downloadUrl}", spec.downloadUrl.startsWith("https://"))
            assertTrue("URL must end with .task: ${spec.downloadUrl}", spec.downloadUrl.endsWith(".task"))
            assertTrue("Filename must end with .task: ${spec.filename}", spec.filename.endsWith(".task"))
            assertTrue("Expected size must be positive", spec.expectedSizeBytes > 0L)
            assertTrue("Context tokens must be positive", spec.contextTokens >= 1280)
        }
    }

    @Test
    fun promptFormatter_trimsBodyBasedOnContextWindow() {
        val longBody = "A".repeat(10_000)

        val prompt1280 = LocalLlmPromptFormatter.buildCompactPrompt(
            noteTitle = "Physics Lecture",
            noteBody = longBody,
            userPrompt = "Summarize key ideas",
            contextTokens = 1280
        )
        val prompt4096 = LocalLlmPromptFormatter.buildCompactPrompt(
            noteTitle = "Physics Lecture",
            noteBody = longBody,
            userPrompt = "Summarize key ideas",
            contextTokens = 4096
        )

        assertTrue(prompt1280.contains(LocalLlmPromptFormatter.TRUNCATION_SUFFIX))
        assertTrue(prompt4096.contains(LocalLlmPromptFormatter.TRUNCATION_SUFFIX))
        assertTrue(
            "4K context prompt should preserve significantly more body than 1280 context prompt",
            prompt4096.length > prompt1280.length + 4000
        )
        assertTrue(prompt1280.length < 3000)
        assertTrue(prompt4096.length < 9000)
    }

    @Test
    fun promptFormatter_preservesShortNotesAndHandlesBlankInputs() {
        val shortPrompt = LocalLlmPromptFormatter.buildCompactPrompt(
            noteTitle = "  ",
            noteBody = "Short study note about mitosis.",
            userPrompt = "Explain",
            contextTokens = 1280
        )
        assertTrue(shortPrompt.contains("Title: (Untitled)"))
        assertTrue(shortPrompt.contains("Short study note about mitosis."))
        assertFalse(shortPrompt.contains(LocalLlmPromptFormatter.TRUNCATION_SUFFIX))
    }

    @Test
    fun routingClient_routesToLocalWhenLocalModeAndInstalled() = runTest {
        val local = FakeAiService("LOCAL")
        val cloud = FakeAiService("CLOUD")
        val router = RoutingAiAssistantClient(
            localClient = local,
            cloudClient = cloud,
            backendModeProvider = { AiBackendMode.LOCAL_ON_DEVICE },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { true },
            currentDateProvider = { "Sunday, December 13, 2026" }
        )

        val result = router.askAboutNote("Title", "Body", "Summarize")
        assertTrue(result.isSuccess)
        assertEquals(
            "LOCAL:Title:Current Date: Sunday, December 13, 2026\nUser Question: Summarize",
            result.getOrNull()
        )
        assertEquals(1, local.callCount)
        assertEquals(0, cloud.callCount)
    }

    @Test
    fun routingClient_routesToCloudWhenCloudModeSelected() = runTest {
        val local = FakeAiService("LOCAL")
        val cloud = FakeAiService("CLOUD")
        val router = RoutingAiAssistantClient(
            localClient = local,
            cloudClient = cloud,
            backendModeProvider = { AiBackendMode.GEMINI_CLOUD },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { true },
            currentDateProvider = { "Sunday, December 13, 2026" }
        )

        val result = router.askAboutNote("Title", "Body", "Summarize")
        assertTrue(result.isSuccess)
        assertEquals(
            "CLOUD:Title:Current Date: Sunday, December 13, 2026\nUser Question: Summarize",
            result.getOrNull()
        )
        assertEquals(0, local.callCount)
        assertEquals(1, cloud.callCount)
    }

    @Test
    fun routingClient_returnsActionableErrorWhenNeitherBackendIsReady() = runTest {
        val local = FakeAiService("LOCAL")
        val cloud = FakeAiService("CLOUD")
        val router = RoutingAiAssistantClient(
            localClient = local,
            cloudClient = cloud,
            backendModeProvider = { AiBackendMode.LOCAL_ON_DEVICE },
            isLocalModelInstalledProvider = { false },
            hasCloudApiKeyProvider = { false }
        )

        val result = router.askAboutNote("Title", "Body", "Summarize")
        assertTrue(result.isFailure)
        val err = result.exceptionOrNull()
        assertTrue(err is NoAiBackendConfiguredException)
        val msg = err?.message.orEmpty()
        assertTrue(msg.contains("On-Device Local AI"))
        assertTrue(msg.contains("Extensions"))
        assertTrue(msg.contains("Settings"))
        assertEquals(0, local.callCount)
        assertEquals(0, cloud.callCount)
    }

    @Test
    fun downloadState_formattingHelpersComputeProgressCleanly() {
        val downloaded = 142L * 1024L * 1024L
        val total = 521L * 1024L * 1024L
        val state = LocalLlmDownloadState.Downloading(
            modelId = LocalLlmCatalog.QWEN25_05B_ID,
            bytesDownloaded = downloaded,
            totalBytes = total
        )

        assertEquals(27, state.progressPercent)
        assertEquals("Downloading… 142 / 521 MB (27%)", state.formattedProgress())

        val unknownTotal = LocalLlmDownloadState.Downloading(
            modelId = LocalLlmCatalog.SMOLLM_135M_ID,
            bytesDownloaded = 45L * 1024L * 1024L,
            totalBytes = -1L
        )
        assertEquals(0f, unknownTotal.progressFloat, 0.0001f)
        assertEquals("Downloading… 45 MB", unknownTotal.formattedProgress())

        assertEquals("521 MB", LocalLlmSizeFormatter.formatCompactSize(521L * 1024L * 1024L))
        assertEquals("1.52 GB", LocalLlmSizeFormatter.formatCompactSize(1556L * 1024L * 1024L))
    }

    @Test
    fun modelManager_tracksInstallationActivationAndDeletion() {
        val tempDir = createTempDirectory("local_llm_test").toFile()
        try {
            val settings = FakeSettingsProvider()
            val manager = LocalLlmModelManager(modelsDir = tempDir, settingsStore = settings)
            assertFalse(manager.hasAnyInstalledModel())
            assertNull(manager.getActiveModelDescriptor())

            val qwenSpec = LocalLlmCatalog.findById(LocalLlmCatalog.QWEN25_05B_ID)!!
            val modelFile = File(tempDir, qwenSpec.filename)
            modelFile.writeBytes(ByteArray(1024) { 1 })

            manager.refreshInstalledModels()
            assertTrue(manager.isModelInstalled(qwenSpec.id))
            assertTrue(manager.hasAnyInstalledModel())
            assertEquals(qwenSpec.id, manager.activeModelId.value)
            assertEquals(modelFile.absolutePath, manager.getActiveModelDescriptor()?.filePath)

            assertTrue(manager.deleteModel(qwenSpec.id))
            assertFalse(manager.isModelInstalled(qwenSpec.id))
            assertNull(manager.activeModelId.value)
            assertNull(manager.getActiveModelDescriptor())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun handwritingPolishPrompt_buildsUltraLeanTextAndTablePrompts() {
        val textPrompt = LocalLlmPromptFormatter.buildHandwritingPolishPrompt(
            rawOcrText = "  Helo wrld  ",
            isMarkdownTable = false
        )
        assertEquals(
            "Fix handwriting OCR typos, spacing, and punctuation. Use clean Markdown bullets/headings only if clearly implied. Output ONLY the cleaned text with no commentary:\n\nHelo wrld",
            textPrompt
        )

        val tableInput = "| H1 | H2 |\n| --- | --- |\n| 1 | 2 |"
        val tablePrompt = LocalLlmPromptFormatter.buildHandwritingPolishPrompt(
            rawOcrText = tableInput,
            isMarkdownTable = true
        )
        assertEquals(
            "Fix OCR typos in this Markdown table and keep the exact row/column structure. Output ONLY the cleaned Markdown table with no commentary:\n\n$tableInput",
            tablePrompt
        )
    }

    @Test
    fun sanitizePolishedOutput_stripsCodeFencesAndChatterPrefixesWhilePreservingTables() {
        val fencedMarkdown = "```markdown\n| H1 | H2 |\n| --- | --- |\n| Alpha | Beta |\n```"
        assertEquals(
            "| H1 | H2 |\n| --- | --- |\n| Alpha | Beta |",
            LocalLlmPromptFormatter.sanitizePolishedOutput(fencedMarkdown)
        )

        val plainFence = "```\nHello, world!\n```"
        assertEquals(
            "Hello, world!",
            LocalLlmPromptFormatter.sanitizePolishedOutput(plainFence)
        )

        val chatterText = "Here is the cleaned text:\nMeeting notes at 3 PM."
        assertEquals(
            "Meeting notes at 3 PM.",
            LocalLlmPromptFormatter.sanitizePolishedOutput(chatterText)
        )

        val chatterAndFenceTable = "Here is the cleaned Markdown table:\n```markdown\n| Col 1 | Col 2 |\n| --- | --- |\n| A | B |\n```"
        assertEquals(
            "| Col 1 | Col 2 |\n| --- | --- |\n| A | B |",
            LocalLlmPromptFormatter.sanitizePolishedOutput(chatterAndFenceTable)
        )

        val cleanTable = "| H1 | H2 | H3 |\n| --- | --- |\n| x | y | z |"
        assertEquals(
            cleanTable,
            LocalLlmPromptFormatter.sanitizePolishedOutput(cleanTable)
        )
    }

    @Test
    fun routingClient_polishHandwritingRoutesAndSanitizes() = runTest {
        val local = FakeAiService("LOCAL") { _, _ ->
            "Here is the cleaned text:\n```markdown\nCleaned notes\n```"
        }
        val cloud = FakeAiService("CLOUD") { _, _ ->
            "Cleaned text: Cloud notes"
        }
        val localRouter = RoutingAiAssistantClient(
            localClient = local,
            cloudClient = cloud,
            backendModeProvider = { AiBackendMode.LOCAL_ON_DEVICE },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { true }
        )

        val localResult = localRouter.polishHandwriting("raw ocr", isMarkdownTable = false)
        assertTrue(localResult.isSuccess)
        assertEquals("Cleaned notes", localResult.getOrNull())
        assertEquals(1, local.polishCallCount)
        assertEquals(0, cloud.polishCallCount)

        val cloudRouter = RoutingAiAssistantClient(
            localClient = local,
            cloudClient = cloud,
            backendModeProvider = { AiBackendMode.GEMINI_CLOUD },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { true }
        )

        val cloudResult = cloudRouter.polishHandwriting("raw ocr", isMarkdownTable = false)
        assertTrue(cloudResult.isSuccess)
        assertEquals("Cloud notes", cloudResult.getOrNull())
        assertEquals(1, local.polishCallCount)
        assertEquals(1, cloud.polishCallCount)
    }
}
