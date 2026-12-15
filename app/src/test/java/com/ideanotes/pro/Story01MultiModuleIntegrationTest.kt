package com.ideanotes.pro

import android.content.SharedPreferences
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.ai.CloudAiDispatcher
import com.ideanotes.pro.ai.GeminiAssistantClient
import com.ideanotes.pro.ai.LiveWebSearchClient
import com.ideanotes.pro.ai.LocalLlmCatalog
import com.ideanotes.pro.ai.OpenAiCompatibleAssistantClient
import com.ideanotes.pro.ai.RoutingAiAssistantClient
import com.ideanotes.pro.ai.WebSearchContextBuilder
import com.ideanotes.pro.cloud.AiBackendMode
import com.ideanotes.pro.cloud.AppSettings
import com.ideanotes.pro.cloud.AppSettingsProvider
import com.ideanotes.pro.cloud.AppSettingsStore
import com.ideanotes.pro.cloud.CloudAiProvider
import com.ideanotes.pro.cloud.DEFAULT_GEMINI_MODEL
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.extensions.CoreExtensionId
import com.ideanotes.pro.extensions.ExtensionPackCodec
import com.ideanotes.pro.extensions.ExtensionPreferencesStore
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.StrokeJsonCodec
import com.ideanotes.pro.ink.StylusHardwareAction
import com.ideanotes.pro.ink.StylusShortcutRouter
import com.ideanotes.pro.media.CropRect
import com.ideanotes.pro.media.ImageTransformHelper
import com.ideanotes.pro.media.UrlValidator
import com.ideanotes.pro.ui.EInkPalette
import com.ideanotes.pro.ui.EInkTone
import com.ideanotes.pro.ui.NotesCoordinator
import com.ideanotes.pro.ui.ObsidianDarkColorScheme
import com.ideanotes.pro.ui.PaperLightColorScheme
import com.ideanotes.pro.ui.WorkspaceDisplayPrefs
import com.ideanotes.pro.ui.eInkColorSchemeFor
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * STORY-01 Tier 4 Multi-Module Integration Test Suite.
 *
 * Verifies that `:app` cleanly wires all 6 extracted modules together:
 * - `:core:model`
 * - `:core:designsystem`
 * - `:feature:ink`
 * - `:feature:canvas-objects`
 * - `:feature:ai`
 * - `:feature:extensions`
 */
class Story01MultiModuleIntegrationTest {

    private class InMemorySharedPreferences : SharedPreferences {
        private val data = linkedMapOf<String, Any?>()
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
            private val pending = linkedMapOf<String, Any?>()
            private val removals = linkedSetOf<String>()
            private var clearAll = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
                if (key != null) {
                    if (value == null) removals.add(key) else {
                        removals.remove(key)
                        pending[key] = value
                    }
                }
            }

            override fun putStringSet(
                key: String?,
                values: MutableSet<String>?
            ): SharedPreferences.Editor = apply {
                if (key != null) {
                    if (values == null) removals.add(key) else {
                        removals.remove(key)
                        pending[key] = values.toSet()
                    }
                }
            }

            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
                if (key != null) {
                    removals.remove(key)
                    pending[key] = value
                }
            }

            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
                if (key != null) {
                    removals.remove(key)
                    pending[key] = value
                }
            }

            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply {
                if (key != null) {
                    removals.remove(key)
                    pending[key] = value
                }
            }

            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply {
                if (key != null) {
                    removals.remove(key)
                    pending[key] = value
                }
            }

            override fun remove(key: String?): SharedPreferences.Editor = apply {
                if (key != null) {
                    pending.remove(key)
                    removals.add(key)
                }
            }

            override fun clear(): SharedPreferences.Editor = apply {
                clearAll = true
                pending.clear()
                removals.clear()
            }

            override fun commit(): Boolean {
                apply()
                return true
            }

            override fun apply() {
                val changed = mutableSetOf<String>()
                if (clearAll) {
                    changed.addAll(data.keys)
                    data.clear()
                }
                for (key in removals) {
                    if (data.remove(key) != null) changed.add(key)
                }
                for ((k, v) in pending) {
                    data[k] = v
                    changed.add(k)
                }
                for (listener in listeners.toList()) {
                    for (key in changed) {
                        listener.onSharedPreferenceChanged(this@InMemorySharedPreferences, key)
                    }
                }
            }
        }
    }

    private class StubRecognizer(
        private val recognizedText: String = "Multi-module OCR"
    ) : HandwritingRecognitionService {
        override val languageTag: String = "en-US"
        override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
        override suspend fun recognize(strokes: List<InkStroke>): Result<String> =
            Result.success(if (strokes.isEmpty()) "" else recognizedText)
    }

    private class StubAiService(
        private val responseText: String = "Stub AI summary"
    ) : AiAssistantService {
        override suspend fun askAboutNote(
            noteTitle: String,
            noteBody: String,
            userPrompt: String
        ): Result<String> = Result.success(responseText)
    }

    private fun sampleStroke(
        startX: Float,
        startY: Float,
        timestamp: Long,
        colorArgb: Long = 0xFF141414L,
        strokeWidth: Float = 4f,
        isHighlighter: Boolean = false
    ): InkStroke = InkStroke(
        colorArgb = colorArgb,
        strokeWidth = strokeWidth,
        isHighlighter = isHighlighter,
        points = listOf(
            InkPoint(x = startX, y = startY, timestamp = timestamp, pressure = 0.6f),
            InkPoint(x = startX + 35f, y = startY + 10f, timestamp = timestamp + 12L, pressure = 0.7f),
            InkPoint(x = startX + 70f, y = startY + 2f, timestamp = timestamp + 24L, pressure = 0.55f)
        )
    )

    private fun Color.toArgbLong(): Long = toArgb().toLong() and 0xFFFFFFFFL

    private fun buildMockHttpClient(
        handler: (Request, String) -> Response
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val request = chain.request()
            val bodyText = request.body?.let { body ->
                Buffer().also { body.writeTo(it) }.readUtf8()
            }.orEmpty()
            handler(request, bodyText)
        }
        .build()

    private fun jsonResponse(request: Request, code: Int, json: String): Response =
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "Error")
            .body(json.toResponseBody("application/json".toMediaType()))
            .build()

    private fun htmlResponse(request: Request, code: Int, html: String): Response =
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "Error")
            .body(html.toResponseBody("text/html".toMediaType()))
            .build()

    // -------------------------------------------------------------------------
    // 1. :app + :core:model (NotesCoordinator, InMemoryNoteRepository, InkStroke,
    //    InkPoint, StrokeJsonCodec, CoreExtensionId.STYLUS_PRO, AppSettings)
    // -------------------------------------------------------------------------

    @Test
    fun appCoordinatorAndRepository_integrateCoreModelInkCodecExtensionsAndSettings() = runTest {
        val repository = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(
            repository = repository,
            recognizer = StubRecognizer(),
            aiService = StubAiService()
        )
        val settingsProvider: AppSettingsProvider = AppSettingsStore(
            prefs = InMemorySharedPreferences(),
            buildConfigApiKeyFallback = ""
        )

        val note = coordinator.createNewNote(
            initialTitle = "Architecture Spec",
            initialBody = "Core model integration verification"
        )
        val penStroke = sampleStroke(startX = 20f, startY = 40f, timestamp = 1000L)
        val highlighterStroke = sampleStroke(
            startX = 20f,
            startY = 90f,
            timestamp = 2000L,
            colorArgb = 0x66FFEE58L,
            strokeWidth = 18f,
            isHighlighter = true
        )

        coordinator.addStroke(penStroke)
        coordinator.addStroke(highlighterStroke)
        assertEquals(2, coordinator.uiState.value.strokes.size)
        assertTrue(coordinator.uiState.value.canUndo)

        // Verify persistence into InMemoryNoteRepository via StrokeJsonCodec
        val persisted = repository.getNoteById(note.id)
        assertNotNull(persisted)
        val decodedStrokes = StrokeJsonCodec.decode(persisted!!.inkStrokesJson)
        assertEquals(2, decodedStrokes.size)
        assertEquals(3, decodedStrokes[0].points.size)
        assertFalse(decodedStrokes[0].isHighlighter)
        assertTrue(decodedStrokes[1].isHighlighter)

        // Verify undo/redo state sync with repository
        coordinator.undoStroke()
        assertEquals(1, coordinator.uiState.value.strokes.size)
        assertTrue(coordinator.uiState.value.canRedo)
        coordinator.redoStroke()
        assertEquals(2, coordinator.uiState.value.strokes.size)

        // Verify CoreExtensionId.STYLUS_PRO and AppSettings contract from :core:model
        assertTrue(CoreExtensionId.STYLUS_PRO.id in CoreExtensionId.defaultEnabledIds())
        assertEquals(CoreExtensionId.STYLUS_PRO, CoreExtensionId.fromId("stylus_pro"))

        val initialSettings: AppSettings = settingsProvider.settings.value
        assertEquals(DEFAULT_GEMINI_MODEL, initialSettings.preferredModel)
        assertEquals(CloudAiProvider.GEMINI, initialSettings.cloudProvider)
        assertFalse(initialSettings.hasApiKey)

        settingsProvider.setGeminiApiKey("test-key-story01")
        assertTrue(settingsProvider.settings.value.hasApiKey)
        assertTrue(settingsProvider.settings.value.hasCloudConfig)
    }

    // -------------------------------------------------------------------------
    // 2. :app + :core:designsystem + :core:model (ObsidianDarkColorScheme,
    //    PaperLightColorScheme, eInkColorSchemeFor, StylusShortcutRouter)
    // -------------------------------------------------------------------------

    @Test
    fun appThemeWiring_integratesDesignSystemSchemesWithCoreModelStylusRouter() = runTest {
        // Verify distinct light, dark, and E-Ink tone color schemes from :core:designsystem
        assertNotEquals(ObsidianDarkColorScheme.background, PaperLightColorScheme.background)
        val eInkSchemes = EInkTone.entries.associateWith { eInkColorSchemeFor(it) }
        assertEquals(EInkTone.entries.size, eInkSchemes.size)
        assertNotEquals(
            eInkSchemes.getValue(EInkTone.PAPER).background,
            eInkSchemes.getValue(EInkTone.AMBER).background
        )

        // Verify WCAG AAA readability contrast across all E-Ink tones
        for ((_, scheme) in eInkSchemes) {
            val contrast = EInkPalette.contrastRatio(
                fgArgb = scheme.onBackground.toArgbLong(),
                bgArgb = scheme.background.toArgbLong()
            )
            assertTrue("Expected high E-Ink contrast >= 7.0, got $contrast", contrast >= 7.0)
        }

        // Wire WorkspaceDisplayPrefs with NotesCoordinator paged mode and StylusShortcutRouter
        val prefs = WorkspaceDisplayPrefs().toggleEInk().toggleMinimalist()
        assertTrue(prefs.eInkMode)
        assertFalse(prefs.minimalistMode)

        val repository = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(
            repository = repository,
            recognizer = StubRecognizer(),
            aiService = StubAiService()
        )
        coordinator.createNewNote(initialTitle = "E-Ink Stylus Session")
        coordinator.togglePagedMode()
        assertTrue(coordinator.uiState.value.isPaged)
        coordinator.addStroke(sampleStroke(startX = 10f, startY = 10f, timestamp = 500L))
        assertEquals(1, coordinator.uiState.value.strokes.size)

        val stylusEnabled = CoreExtensionId.STYLUS_PRO.id in CoreExtensionId.defaultEnabledIds()
        assertEquals(
            StylusHardwareAction.TOGGLE_PEN_ERASER,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY,
                stylusProEnabled = stylusEnabled,
                isPagedMode = coordinator.uiState.value.isPaged
            )
        )
        assertEquals(
            StylusHardwareAction.NEXT_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_DOWN,
                stylusProEnabled = stylusEnabled,
                isPagedMode = coordinator.uiState.value.isPaged,
                isTextInputFocused = false
            )
        )
        assertNull(
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_DOWN,
                stylusProEnabled = stylusEnabled,
                isPagedMode = coordinator.uiState.value.isPaged,
                isTextInputFocused = true
            )
        )

        // Route secondary stylus button -> UNDO_STROKE directly into NotesCoordinator
        val undoAction = StylusShortcutRouter.resolveAction(
            keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_SECONDARY,
            stylusProEnabled = stylusEnabled,
            isPagedMode = coordinator.uiState.value.isPaged
        )
        assertEquals(StylusHardwareAction.UNDO_STROKE, undoAction)
        if (undoAction == StylusHardwareAction.UNDO_STROKE) {
            coordinator.undoStroke()
        }
        assertEquals(0, coordinator.uiState.value.strokes.size)
    }

    // -------------------------------------------------------------------------
    // 3. :app + :feature:ai via :core:model's AppSettingsProvider contract
    //    (GeminiAssistantClient, OpenAiCompatibleAssistantClient,
    //     LiveWebSearchClient, LocalLlmCatalog)
    // -------------------------------------------------------------------------

    @Test
    fun appSettingsProvider_wiresFeatureAiGeminiOpenAiWebSearchAndLocalCatalog() = runTest {
        val settingsProvider: AppSettingsProvider = AppSettingsStore(
            prefs = InMemorySharedPreferences(),
            buildConfigApiKeyFallback = ""
        )

        val capturedRequests = mutableListOf<Pair<String, String>>()
        val mockHttp = buildMockHttpClient { request, bodyText ->
            val url = request.url.toString()
            capturedRequests += url to bodyText
            when {
                url.contains("generativelanguage.googleapis.com") -> jsonResponse(
                    request,
                    200,
                    """{"candidates":[{"content":{"parts":[{"text":"Gemini grounded reply"}]}}]}"""
                )
                url.contains("api.groq.com/openai/v1/chat/completions") -> jsonResponse(
                    request,
                    200,
                    """{"choices":[{"message":{"content":"<think>reasoning</think>Groq concise reply"}}]}"""
                )
                url.contains("html.duckduckgo.com") -> htmlResponse(
                    request,
                    200,
                    """
                    <html><body>
                      <a class="result__a" href="https://duckduckgo.com/l/?uddg=https%3A%2F%2Fkotlinlang.org%2Fdocs%2Freleases.html">Kotlin Releases</a>
                      <a class="result__snippet">Latest stable Kotlin compiler and multiplatform tooling updates.</a>
                    </body></html>
                    """.trimIndent()
                )
                else -> jsonResponse(request, 404, """{"error":{"message":"Unexpected URL: $url"}}""")
            }
        }

        val geminiClient = GeminiAssistantClient(
            apiKeyProvider = { settingsProvider.getGeminiApiKey() },
            modelProvider = { settingsProvider.getPreferredModel() },
            httpClient = mockHttp,
            webSearchEnabledProvider = { settingsProvider.isWebSearchEnabled() }
        )
        val openAiClient = OpenAiCompatibleAssistantClient(
            providerProvider = { settingsProvider.getCloudProvider() },
            apiKeyProvider = { settingsProvider.getGeminiApiKey() },
            modelProvider = { settingsProvider.getPreferredModel() },
            baseUrlProvider = { settingsProvider.settings.value.effectiveCloudBaseUrl },
            httpClient = mockHttp
        )
        val cloudDispatcher = CloudAiDispatcher(
            providerProvider = { settingsProvider.getCloudProvider() },
            geminiClient = geminiClient,
            openAiClient = openAiClient
        )
        val webSearchClient = LiveWebSearchClient(httpClient = mockHttp)

        // 1) Gemini cloud routing via AppSettingsProvider
        settingsProvider.setCloudProvider(CloudAiProvider.GEMINI)
        settingsProvider.setGeminiApiKey("gemini-test-key")
        settingsProvider.setPreferredModel("gemini-3.5-flash-lite")
        settingsProvider.setWebSearchEnabled(true)

        val geminiResult = cloudDispatcher.askAboutNote(
            noteTitle = "Kotlin Notes",
            noteBody = "Modularization checklist",
            userPrompt = "What is the latest Kotlin release news today?"
        )
        assertTrue(geminiResult.isSuccess)
        assertEquals("Gemini grounded reply", geminiResult.getOrNull())
        val geminiPayload = JSONObject(capturedRequests.last().second)
        assertTrue(geminiPayload.has("tools"))

        // 2) OpenAI-compatible (Groq) routing via same AppSettingsProvider
        settingsProvider.setCloudProvider(CloudAiProvider.GROQ)
        settingsProvider.setGeminiApiKey("groq-test-key")
        settingsProvider.setPreferredModel(CloudAiProvider.GROQ.defaultModel)

        val groqResult = cloudDispatcher.askAboutNote(
            noteTitle = "Kotlin Notes",
            noteBody = "Modularization checklist",
            userPrompt = "Summarize this note"
        )
        assertTrue(groqResult.isSuccess)
        assertEquals("Groq concise reply", groqResult.getOrNull())
        assertTrue(capturedRequests.last().first.endsWith("/chat/completions"))

        // 3) LiveWebSearchClient + WebSearchContextBuilder
        val searchResults = webSearchClient.search("latest Kotlin release", maxResults = 3).getOrThrow()
        assertEquals(1, searchResults.size)
        assertEquals("https://kotlinlang.org/docs/releases.html", searchResults.first().url)
        val groundedPrompt = WebSearchContextBuilder.buildGroundedPrompt(
            userPrompt = "What is the latest Kotlin release?",
            results = searchResults,
            currentDateIso = "2026-12-13"
        )
        assertTrue(groundedPrompt.contains("Live Web Search Results"))
        assertTrue(groundedPrompt.contains("Kotlin Releases"))

        // 4) LocalLlmCatalog integration with AppSettingsProvider
        assertTrue(LocalLlmCatalog.MODELS.isNotEmpty())
        val defaultLocal = LocalLlmCatalog.findById(LocalLlmCatalog.QWEN25_05B_ID)
        assertNotNull(defaultLocal)
        settingsProvider.setAiBackendMode(AiBackendMode.LOCAL_ON_DEVICE)
        settingsProvider.setActiveLocalModelId(defaultLocal!!.id)
        assertEquals(AiBackendMode.LOCAL_ON_DEVICE, settingsProvider.getAiBackendMode())
        assertEquals(LocalLlmCatalog.QWEN25_05B_ID, settingsProvider.getActiveLocalModelId())
    }

    // -------------------------------------------------------------------------
    // 4. :app NotesCoordinator + :feature:ai RoutingAiAssistantClient + LiveWebSearchClient
    // -------------------------------------------------------------------------

    @Test
    fun appCoordinator_integratesFeatureAiRoutingAndWebSearchGroundingEndToEnd() = runTest {
        val settingsProvider: AppSettingsProvider = AppSettingsStore(
            prefs = InMemorySharedPreferences(),
            buildConfigApiKeyFallback = ""
        ).apply {
            setCloudProvider(CloudAiProvider.GROQ)
            setGeminiApiKey("groq-routing-key")
            setPreferredModel(CloudAiProvider.GROQ.defaultModel)
            setAiBackendMode(AiBackendMode.GEMINI_CLOUD)
            setWebSearchEnabled(true)
        }

        val mockHttp = buildMockHttpClient { request, bodyText ->
            val url = request.url.toString()
            when {
                url.contains("html.duckduckgo.com") -> htmlResponse(
                    request,
                    200,
                    """
                    <html><body>
                      <a class="result__a" href="https://duckduckgo.com/l/?uddg=https%3A%2F%2Fdeveloper.android.com%2Fstudio">Android Studio Release Notes</a>
                      <a class="result__snippet">Official Android Gradle Plugin and Studio updates.</a>
                    </body></html>
                    """.trimIndent()
                )
                url.contains("api.groq.com/openai/v1/chat/completions") -> {
                    assertTrue(
                        "Expected web search results injected into grounded prompt",
                        bodyText.contains("Android Studio Release Notes")
                    )
                    jsonResponse(
                        request,
                        200,
                        """{"choices":[{"message":{"content":"Android Studio is up to date."}}]}"""
                    )
                }
                else -> jsonResponse(request, 404, """{"error":"unexpected"}""")
            }
        }

        val openAiClient = OpenAiCompatibleAssistantClient(
            providerProvider = { settingsProvider.getCloudProvider() },
            apiKeyProvider = { settingsProvider.getGeminiApiKey() },
            modelProvider = { settingsProvider.getPreferredModel() },
            baseUrlProvider = { settingsProvider.settings.value.effectiveCloudBaseUrl },
            httpClient = mockHttp
        )
        val routingClient = RoutingAiAssistantClient(
            localClient = StubAiService("Local fallback"),
            cloudClient = openAiClient,
            backendModeProvider = { settingsProvider.getAiBackendMode() },
            isLocalModelInstalledProvider = { false },
            hasCloudApiKeyProvider = { settingsProvider.settings.value.hasCloudConfig },
            webSearchService = LiveWebSearchClient(httpClient = mockHttp),
            webSearchEnabledProvider = { settingsProvider.isWebSearchEnabled() },
            usesNativeCloudWebSearchProvider = { settingsProvider.getCloudProvider() == CloudAiProvider.GEMINI },
            currentDateProvider = { "Sunday, December 13, 2026" },
            cloudProviderNameProvider = { settingsProvider.getCloudProvider().displayName }
        )

        val coordinator = NotesCoordinator(
            repository = InMemoryNoteRepository(),
            recognizer = StubRecognizer(),
            aiService = routingClient
        )
        coordinator.createNewNote(
            initialTitle = "Build Pipeline",
            initialBody = "Gradle multi-module migration"
        )

        val result = coordinator.askAi("What is the latest Android Studio release today?")
        assertTrue(result.isSuccess)
        val reply = coordinator.uiState.value.aiResponse
        assertTrue(reply.contains("Android Studio is up to date."))
        assertTrue(reply.contains("Sources:"))
        assertTrue(reply.contains("https://developer.android.com/studio"))
    }

    // -------------------------------------------------------------------------
    // 5. :app + :feature:extensions + :feature:canvas-objects + :core:model
    //    (CoreExtensionId, ExtensionPackCodec, CropRect, UrlValidator — no conflicts)
    // -------------------------------------------------------------------------

    @Test
    fun appIntegratesFeatureExtensionsAndCanvasObjects_withoutClasspathConflicts() = runTest {
        val repository = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(
            repository = repository,
            recognizer = StubRecognizer(),
            aiService = StubAiService()
        )
        val note = coordinator.createNewNote(initialTitle = "Canvas & Extensions Note")

        // Verify :feature:extensions models & codec round-trip + template insertion into :app
        val starterPack = ExtensionPackCodec.starterStudyPack()
        val encodedPacks = ExtensionPackCodec.encodePacks(listOf(starterPack))
        val decodedPacks = ExtensionPackCodec.decodePacks(encodedPacks)
        assertEquals(1, decodedPacks.size)
        assertEquals(starterPack.id, decodedPacks.first().id)
        assertTrue(CoreExtensionId.TEMPLATES.id in CoreExtensionId.defaultEnabledIds())

        coordinator.insertRenderedTemplate(decodedPacks.first().templates.first())
        assertTrue(coordinator.uiState.value.body.contains("# Exam Review: Canvas & Extensions Note"))

        // Verify :feature:canvas-objects (CropRect + ImageTransformHelper)
        val rawCrop = CropRect(left = 0.85f, top = 0.90f, right = 0.10f, bottom = 0.20f)
        val normalizedCrop = rawCrop.normalized()
        assertFalse(normalizedCrop.isFullImage())
        assertTrue(CropRect.FULL.isFullImage())
        assertTrue(normalizedCrop.width >= CropRect.MIN_CROP_SPAN)
        assertTrue(normalizedCrop.height >= CropRect.MIN_CROP_SPAN)

        val (clampedX, clampedY) = ImageTransformHelper.clampPosition(x = -25f, y = 180f, maxWidthPx = 600f)
        val (clampedW, clampedH) = ImageTransformHelper.clampSizeDp(widthDp = 40f, heightDp = 1200f)
        assertEquals(0f, clampedX, 0.001f)
        assertEquals(180f, clampedY, 0.001f)
        assertEquals(ImageTransformHelper.DEFAULT_MIN_WIDTH_DP, clampedW, 0.001f)
        assertEquals(ImageTransformHelper.DEFAULT_MAX_HEIGHT_DP, clampedH, 0.001f)

        // Verify UrlValidator integration through NotesCoordinator.addAttachment(LINK)
        val validLinkResult = coordinator.addAttachment(
            type = AttachmentType.LINK,
            uriOrUrl = "developer.android.com/jetpack/compose",
            label = ""
        )
        assertTrue(validLinkResult.isSuccess)
        val invalidLinkResult = coordinator.addAttachment(
            type = AttachmentType.LINK,
            uriOrUrl = "javascript:alert(1)",
            label = "Blocked"
        )
        assertTrue(invalidLinkResult.isFailure)
        assertFalse(UrlValidator.isValid("javascript:alert(1)"))

        val attachments = repository.getAllAttachmentsSnapshot().filter { it.noteId == note.id }
        assertEquals(1, attachments.size)
        assertEquals("https://developer.android.com/jetpack/compose", attachments.first().uriOrUrl)

        // Verify single canonical classloader identity across extracted modules (no duplicate classes)
        val appClassLoader = NotesCoordinator::class.java.classLoader
        assertSame(appClassLoader, CoreExtensionId::class.java.classLoader)
        assertSame(appClassLoader, ExtensionPackCodec::class.java.classLoader)
        assertSame(appClassLoader, ExtensionPreferencesStore::class.java.classLoader)
        assertSame(appClassLoader, CropRect::class.java.classLoader)
        assertSame(appClassLoader, UrlValidator::class.java.classLoader)
        assertSame(appClassLoader, AppSettingsProvider::class.java.classLoader)
        assertSame(appClassLoader, InkStroke::class.java.classLoader)
    }

    // -------------------------------------------------------------------------
    // 6. Full 6-Module End-to-End Smoke Pipeline (:app + all 6 extracted modules)
    // -------------------------------------------------------------------------

    @Test
    fun fullSixModulePipeline_noteLifecycleWithInkTemplatesLinksCropAndBackup() = runTest {
        val settingsProvider: AppSettingsProvider = AppSettingsStore(
            prefs = InMemorySharedPreferences(),
            buildConfigApiKeyFallback = ""
        ).apply {
            setCloudProvider(CloudAiProvider.GEMINI)
            setGeminiApiKey("story01-e2e-key")
            setPreferredModel(DEFAULT_GEMINI_MODEL)
        }

        val mockHttp = buildMockHttpClient { request, _ ->
            jsonResponse(
                request,
                200,
                """{"candidates":[{"content":{"parts":[{"text":"Six-module synthesis complete."}]}}]}"""
            )
        }
        val geminiClient = GeminiAssistantClient(
            apiKeyProvider = { settingsProvider.getGeminiApiKey() },
            modelProvider = { settingsProvider.getPreferredModel() },
            httpClient = mockHttp
        )

        val repository = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(
            repository = repository,
            recognizer = StubRecognizer("Handwritten architecture note"),
            aiService = geminiClient
        )

        // 1. Create note & insert template from :core:model / :feature:extensions
        coordinator.createNewNote(initialTitle = "STORY-01 Release Readiness")
        coordinator.insertRenderedTemplate(ExtensionPackCodec.builtInTemplates().first())

        // 2. Add ink stroke (:core:model) & convert via :feature:ink recognizer
        coordinator.addStroke(sampleStroke(startX = 30f, startY = 60f, timestamp = 1234L))
        val ocrResult = coordinator.convertHandwritingToText(clearCanvasAfter = false)
        assertEquals("Handwritten architecture note", ocrResult.getOrNull())
        assertTrue(coordinator.uiState.value.body.contains("Handwritten architecture note"))

        // 3. Validate link (:core:model) & clamp image canvas coordinates (:feature:canvas-objects)
        val linkAdded = coordinator.addAttachment(
            type = AttachmentType.LINK,
            uriOrUrl = "https://kotlinlang.org",
            label = "Kotlin"
        )
        assertTrue(linkAdded.isSuccess)
        val crop = CropRect(0.1f, 0.1f, 0.9f, 0.9f).normalized()
        assertEquals(0.8f, crop.width, 0.001f)
        val (imgX, imgY) = ImageTransformHelper.clampPosition(120f, 240f, 800f)
        val imgAdded = coordinator.addAttachment(
            type = AttachmentType.IMAGE,
            uriOrUrl = "file:///tmp/diagram.png",
            label = "Architecture Diagram",
            posX = imgX,
            posY = imgY
        )
        assertTrue(imgAdded.isSuccess)

        // 4. Ask AI via :feature:ai wired to :core:model AppSettingsProvider
        val aiResult = coordinator.askAi("Summarize readiness")
        assertTrue(aiResult.isSuccess)
        assertEquals("Six-module synthesis complete.", coordinator.uiState.value.aiResponse)

        // 5. Verify :core:designsystem theme tone & backup/restore round-trip
        val warmScheme = eInkColorSchemeFor(EInkTone.WARM)
        assertEquals(Color(EInkTone.WARM.paperBg), warmScheme.background)

        val backupJson = coordinator.createBackupJson()
        val restoredRepo = InMemoryNoteRepository()
        val restoredCoordinator = NotesCoordinator(
            repository = restoredRepo,
            recognizer = StubRecognizer(),
            aiService = StubAiService()
        )
        val restoredPayload = restoredCoordinator.restoreFromBackupJson(backupJson).getOrThrow()
        assertEquals(1, restoredPayload.notes.size)
        assertEquals(2, restoredPayload.attachments.size)
        assertEquals(1, restoredCoordinator.uiState.value.strokes.size)
    }
}
