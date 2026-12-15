package com.ideanotes.pro

import com.ideanotes.pro.ai.AiQuickAction
import com.ideanotes.pro.ai.GeminiAssistantClient
import com.ideanotes.pro.ai.GeminiResponseParser
import com.ideanotes.pro.ai.LocalLlmCatalog
import com.ideanotes.pro.ai.LocalLlmModelManager
import com.ideanotes.pro.ai.LocalLlmSizeFormatter
import com.ideanotes.pro.ai.MissingApiKeyException
import com.ideanotes.pro.ai.OpenAiResponseParser
import com.ideanotes.pro.ai.WebSearchContextBuilder
import com.ideanotes.pro.ai.WebSearchParser
import com.ideanotes.pro.cloud.AiBackendMode
import com.ideanotes.pro.cloud.AppSettings
import com.ideanotes.pro.cloud.AppSettingsProvider
import com.ideanotes.pro.cloud.CloudAiProvider
import com.ideanotes.pro.cloud.DEFAULT_GEMINI_MODEL
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Isolated module contract tests for `:feature:ai`.
 */
class FeatureAiModuleTest {

    private class FakeAppSettingsProvider(
        initial: AppSettings = AppSettings()
    ) : AppSettingsProvider {
        private val _settings = MutableStateFlow(initial)
        override val settings: StateFlow<AppSettings> = _settings.asStateFlow()

        override fun getGeminiApiKey(): String = _settings.value.geminiApiKey

        override fun setGeminiApiKey(apiKey: String) {
            _settings.value = _settings.value.copy(
                geminiApiKey = apiKey,
                isCustomApiKey = apiKey.isNotBlank()
            )
        }

        override fun getPreferredModel(): String = _settings.value.preferredModel

        override fun setPreferredModel(model: String) {
            _settings.value = _settings.value.copy(preferredModel = model)
        }

        override fun getAiBackendMode(): AiBackendMode = _settings.value.aiBackendMode

        override fun setAiBackendMode(mode: AiBackendMode) {
            _settings.value = _settings.value.copy(aiBackendMode = mode)
        }

        override fun getActiveLocalModelId(): String? = _settings.value.activeLocalModelId

        override fun setActiveLocalModelId(modelId: String?) {
            _settings.value = _settings.value.copy(activeLocalModelId = modelId)
        }

        override fun recordBackup(uri: String?, timestampMillis: Long) {
            _settings.value = _settings.value.copy(
                lastBackupUri = uri,
                lastBackupAtMillis = timestampMillis
            )
        }

        override fun getCloudProvider(): CloudAiProvider = _settings.value.cloudProvider

        override fun setCloudProvider(provider: CloudAiProvider) {
            _settings.value = _settings.value.copy(cloudProvider = provider)
        }

        override fun getCloudBaseUrl(): String = _settings.value.cloudBaseUrl

        override fun setCloudBaseUrl(baseUrl: String) {
            _settings.value = _settings.value.copy(cloudBaseUrl = baseUrl)
        }

        override fun isWebSearchEnabled(): Boolean = _settings.value.webSearchEnabled

        override fun setWebSearchEnabled(enabled: Boolean) {
            _settings.value = _settings.value.copy(webSearchEnabled = enabled)
        }
    }

    private fun stubbedOkHttpClient(
        responseJson: String,
        onRequestUrl: (String) -> Unit
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(Interceptor { chain ->
            val request = chain.request()
            onRequestUrl(request.url.toString())
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(responseJson.toResponseBody("application/json".toMediaType()))
                .build()
        })
        .build()

    @Test
    fun geminiAssistantClientInstantiatesWithSettingsProviderAndInjectedDefaultApiKey() = runTest {
        val settingsProvider = FakeAppSettingsProvider(
            AppSettings(
                geminiApiKey = "",
                preferredModel = DEFAULT_GEMINI_MODEL,
                webSearchEnabled = false
            )
        )
        var capturedUrl: String? = null
        val stubJson = """{"candidates":[{"content":{"parts":[{"text":"Clean module response."}]}}]}"""
        val client = GeminiAssistantClient(
            apiKeyProvider = { settingsProvider.getGeminiApiKey() },
            modelProvider = { settingsProvider.getPreferredModel() },
            httpClient = stubbedOkHttpClient(stubJson) { capturedUrl = it },
            webSearchEnabledProvider = { settingsProvider.isWebSearchEnabled() },
            defaultApiKey = "injected-module-key"
        )

        val fallbackResult = client.askAboutNote(
            noteTitle = "Architecture",
            noteBody = "Modularized AI feature",
            userPrompt = "Summarize this note"
        )
        assertTrue("Expected success using injected defaultApiKey", fallbackResult.isSuccess)
        assertEquals("Clean module response.", fallbackResult.getOrNull())
        assertTrue(
            "Request URL should use injected defaultApiKey when provider key is blank",
            capturedUrl.orEmpty().contains("key=injected-module-key")
        )

        settingsProvider.setGeminiApiKey("user-override-key")
        val customKeyResult = client.askAboutNote(
            noteTitle = "Architecture",
            noteBody = "Modularized AI feature",
            userPrompt = "Summarize this note"
        )
        assertTrue("Expected success using custom AppSettingsProvider key", customKeyResult.isSuccess)
        assertTrue(
            "Request URL should prefer AppSettingsProvider API key over defaultApiKey",
            capturedUrl.orEmpty().contains("key=user-override-key")
        )
    }

    @Test
    fun geminiAssistantClientFailsWithMissingApiKeyWhenBothSourcesAreBlank() = runTest {
        val settingsProvider = FakeAppSettingsProvider(AppSettings(geminiApiKey = ""))
        val client = GeminiAssistantClient(
            apiKeyProvider = { settingsProvider.getGeminiApiKey() },
            modelProvider = { settingsProvider.getPreferredModel() },
            webSearchEnabledProvider = { false },
            defaultApiKey = ""
        )

        val result = client.askAboutNote("Title", "Body", "Explain this")
        assertTrue(result.isFailure)
        assertTrue(
            "Expected MissingApiKeyException when no API key is configured",
            result.exceptionOrNull() is MissingApiKeyException
        )
    }

    @Test
    fun webSearchPromptClassificationFiltersGreetingsAndInternalNoteActions() {
        assertFalse(WebSearchContextBuilder.shouldSearchWeb(""))
        assertFalse(WebSearchContextBuilder.shouldSearchWeb("   "))
        assertFalse(WebSearchContextBuilder.shouldSearchWeb("hi"))
        assertFalse(WebSearchContextBuilder.shouldSearchWeb("Hello!"))
        assertFalse(WebSearchContextBuilder.shouldSearchWeb("thanks."))
        assertFalse(WebSearchContextBuilder.shouldSearchWeb(AiQuickAction.SUMMARIZE.instruction))
        assertFalse(WebSearchContextBuilder.shouldSearchWeb(AiQuickAction.CLEAN_HANDWRITING.instruction))
        assertFalse(WebSearchContextBuilder.shouldSearchWeb(AiQuickAction.ACTION_ITEMS.instruction))

        val dateAnchoredGreeting = WebSearchContextBuilder.buildDateAnchoredPrompt(
            userPrompt = "Good morning!",
            currentDateFull = "Sunday, December 13, 2026"
        )
        assertFalse(
            "Date-anchored greeting should still skip web search",
            WebSearchContextBuilder.shouldSearchWeb(dateAnchoredGreeting)
        )

        val dateAnchoredQuery = WebSearchContextBuilder.buildDateAnchoredPrompt(
            userPrompt = "What are the latest Kotlin 2.1 release highlights?",
            currentDateFull = "Sunday, December 13, 2026"
        )
        assertTrue(
            "Factual query should trigger web search",
            WebSearchContextBuilder.shouldSearchWeb(dateAnchoredQuery)
        )
        assertTrue(
            "Explain action should remain eligible for web search",
            WebSearchContextBuilder.shouldSearchWeb(AiQuickAction.EXPLAIN.instruction)
        )
    }

    @Test
    fun webSearchContextBuilderAndParserWorkInIsolation() {
        val html = """
            <div class="result">
                <a class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fkotlinlang.org%2Fdocs%2Fhome.html">Kotlin Docs</a>
                <a class="result__snippet">Official &amp; complete Kotlin documentation.</a>
            </div>
        """.trimIndent()
        val parsed = WebSearchParser.parseDuckDuckGoHtml(html, maxResults = 3)
        assertEquals(1, parsed.size)
        assertEquals("Kotlin Docs", parsed.first().title)
        assertEquals("Official & complete Kotlin documentation.", parsed.first().snippet)
        assertEquals("https://kotlinlang.org/docs/home.html", parsed.first().url)

        val grounded = WebSearchContextBuilder.buildGroundedPrompt(
            userPrompt = "Explain Kotlin coroutines",
            results = parsed,
            currentDateIso = "2026-12-13"
        )
        assertTrue(grounded.contains("Current Date: 2026-12-13"))
        assertTrue(grounded.contains("[1] Kotlin Docs: Official & complete Kotlin documentation."))

        val withFooter = WebSearchContextBuilder.appendSourcesFooter("Coroutines simplify async code.", parsed)
        assertTrue(withFooter.contains("\n\nSources:\n- Kotlin Docs (https://kotlinlang.org/docs/home.html)"))
        assertEquals(
            "appendSourcesFooter must be idempotent",
            withFooter,
            WebSearchContextBuilder.appendSourcesFooter(withFooter, parsed)
        )
    }

    @Test
    fun localLlmCatalogModelSpecsAreCompleteAndValid() {
        assertEquals(3, LocalLlmCatalog.MODELS.size)

        val ids = LocalLlmCatalog.MODELS.map { it.id }.toSet()
        val filenames = LocalLlmCatalog.MODELS.map { it.filename }.toSet()
        assertEquals(LocalLlmCatalog.MODELS.size, ids.size)
        assertEquals(LocalLlmCatalog.MODELS.size, filenames.size)

        for (spec in LocalLlmCatalog.MODELS) {
            assertTrue("${spec.id} displayName must be non-blank", spec.displayName.isNotBlank())
            assertTrue("${spec.id} badge must be non-blank", spec.badge.isNotBlank())
            assertTrue("${spec.id} description must be non-blank", spec.description.isNotBlank())
            assertTrue("${spec.id} downloadUrl must use HTTPS", spec.downloadUrl.startsWith("https://"))
            assertTrue("${spec.id} filename must end with .task", spec.filename.endsWith(".task"))
            assertTrue("${spec.id} expectedSizeBytes must be positive", spec.expectedSizeBytes > 0L)
            assertTrue("${spec.id} contextTokens must be positive", spec.contextTokens > 0)
            assertTrue("${spec.id} sizeLabel must be non-blank", spec.sizeLabel.isNotBlank())
            assertFalse("${spec.id} built-in model must not be marked as custom import", spec.isCustomImport)
            assertEquals(spec, LocalLlmCatalog.findById(spec.id))
        }

        assertNotNull(LocalLlmCatalog.findById(LocalLlmCatalog.QWEN25_05B_ID))
        assertNotNull(LocalLlmCatalog.findById(LocalLlmCatalog.SMOLLM_135M_ID))
        assertNotNull(LocalLlmCatalog.findById(LocalLlmCatalog.QWEN25_15B_ID))
        assertNull(LocalLlmCatalog.findById("nonexistent_model_id"))

        val customSpec = LocalLlmCatalog.customImportedSpec(sizeBytes = -50L)
        assertEquals(LocalLlmCatalog.CUSTOM_IMPORTED_ID, customSpec.id)
        assertEquals(LocalLlmCatalog.CUSTOM_IMPORTED_FILENAME, customSpec.filename)
        assertEquals(0L, customSpec.expectedSizeBytes)
        assertTrue(customSpec.isCustomImport)

        assertEquals("0 MB", LocalLlmSizeFormatter.formatCompactSize(0L))
        assertEquals("521 MB", LocalLlmSizeFormatter.formatCompactSize(521L * 1024L * 1024L))
        assertEquals("1.52 GB", LocalLlmSizeFormatter.formatCompactSize(1556L * 1024L * 1024L))
    }

    @Test
    fun localLlmModelManagerTracksInstalledAndActiveModelsInIsolation() {
        val tempDir = Files.createTempDirectory("ideanotes_feature_ai_test").toFile()
        try {
            val settingsProvider = FakeAppSettingsProvider()
            val manager = LocalLlmModelManager(
                modelsDir = tempDir,
                settingsStore = settingsProvider
            )

            assertFalse(manager.hasAnyInstalledModel())
            assertNull(manager.getActiveModelDescriptor())
            assertFalse(manager.setActiveModel(LocalLlmCatalog.SMOLLM_135M_ID))

            val spec = LocalLlmCatalog.findById(LocalLlmCatalog.SMOLLM_135M_ID)!!
            val modelFile = File(tempDir, spec.filename)
            modelFile.writeBytes(ByteArray(1024) { 1 })

            manager.refreshInstalledModels()
            assertTrue(manager.hasAnyInstalledModel())
            assertTrue(manager.isModelInstalled(spec.id))
            assertTrue(manager.setActiveModel(spec.id))
            assertEquals(AiBackendMode.LOCAL_ON_DEVICE, settingsProvider.getAiBackendMode())
            assertEquals(spec.id, settingsProvider.getActiveLocalModelId())

            val descriptor = manager.getActiveModelDescriptor()
            assertNotNull(descriptor)
            assertEquals(spec.id, descriptor?.modelId)
            assertEquals(spec.displayName, descriptor?.displayName)
            assertEquals(spec.contextTokens, descriptor?.contextTokens)
            assertEquals(modelFile.absolutePath, descriptor?.filePath)

            assertTrue(manager.deleteModel(spec.id))
            assertFalse(manager.hasAnyInstalledModel())
            assertNull(manager.getActiveModelDescriptor())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun openAiResponseParser_parseChatCompletionResponse_rejectsJsonNullContentInsteadOfReturningLiteralNull() {
        val rawJson = """{"choices":[{"message":{"content":null}}]}"""

        val result = OpenAiResponseParser.parseChatCompletionResponse(rawJson)

        assertTrue(
            "Expected failure when OpenAI message.content is JSON null, got: ${result.getOrNull()}",
            result.isFailure
        )
        assertNull("Parser must not return literal \"null\" for JSON null content", result.getOrNull())
    }

    @Test
    fun geminiResponseParser_parseGenerateContentResponse_ignoresJsonNullBlockReasonAndReturnsAnswer() {
        val rawJson = """{"promptFeedback":{"blockReason":null},"candidates":[{"content":{"parts":[{"text":"Valid answer"}]}}]}"""

        val result = GeminiResponseParser.parseGenerateContentResponse(rawJson)

        assertTrue(
            "Expected success when promptFeedback.blockReason is JSON null, got error: ${result.exceptionOrNull()?.message}",
            result.isSuccess
        )
        assertEquals("Valid answer", result.getOrNull())
    }
}
