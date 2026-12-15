package com.ideanotes.pro.ai

import android.content.SharedPreferences
import com.ideanotes.pro.cloud.AiBackendMode
import com.ideanotes.pro.cloud.AppSettingsStore
import com.ideanotes.pro.cloud.CloudAiProvider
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class V286AiRoutingAndSettingsIntegrationTest {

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
                val changedKeys = linkedSetOf<String>()
                if (clearAll) {
                    changedKeys.addAll(data.keys)
                    data.clear()
                }
                removals.forEach { key ->
                    if (data.remove(key) != null) changedKeys.add(key)
                }
                pending.forEach { (key, value) ->
                    data[key] = value
                    changedKeys.add(key)
                }
                listeners.toList().forEach { listener ->
                    changedKeys.forEach { key ->
                        listener.onSharedPreferenceChanged(this@InMemorySharedPreferences, key)
                    }
                }
            }
        }
    }

    private data class RecordedAskCall(
        val noteTitle: String,
        val noteBody: String,
        val userPrompt: String
    )

    private data class RecordedPolishCall(
        val rawOcrText: String,
        val isMarkdownTable: Boolean
    )

    private class RecordingAiService(
        private val tag: String,
        private val askResponder: (RecordedAskCall) -> Result<String> = { call ->
            Result.success("$tag-ANSWER:${call.userPrompt}")
        },
        private val polishResponder: (RecordedPolishCall) -> Result<String> = { call ->
            Result.success("$tag-POLISHED:${call.rawOcrText}")
        }
    ) : AiAssistantService {
        val askCalls = mutableListOf<RecordedAskCall>()
        val polishCalls = mutableListOf<RecordedPolishCall>()

        override suspend fun askAboutNote(
            noteTitle: String,
            noteBody: String,
            userPrompt: String
        ): Result<String> {
            val call = RecordedAskCall(noteTitle, noteBody, userPrompt)
            askCalls += call
            return askResponder(call)
        }

        override suspend fun polishHandwriting(
            rawOcrText: String,
            isMarkdownTable: Boolean
        ): Result<String> {
            val call = RecordedPolishCall(rawOcrText, isMarkdownTable)
            polishCalls += call
            return polishResponder(call)
        }
    }

    private class RecordingWebSearchService(
        private val responder: (query: String, maxResults: Int) -> Result<List<WebSearchResult>>
    ) : WebSearchService {
        val queries = mutableListOf<String>()

        override suspend fun search(query: String, maxResults: Int): Result<List<WebSearchResult>> {
            queries += query
            return responder(query, maxResults)
        }
    }

    private fun readRequestBody(request: Request): String {
        val buffer = Buffer()
        request.body?.writeTo(buffer)
        return buffer.readUtf8()
    }

    @Test
    fun appSettingsStore_persistsAndReloadsCloudProviderBaseUrlModelAndWebSearchAcrossInstances() {
        val prefs = InMemorySharedPreferences()

        val writer = AppSettingsStore(prefs = prefs, buildConfigApiKeyFallback = "")
        assertEquals(CloudAiProvider.GEMINI, writer.getCloudProvider())
        assertEquals("", writer.getCloudBaseUrl())
        assertEquals(AppSettingsStore.DEFAULT_GEMINI_MODEL, writer.getPreferredModel())
        assertTrue(writer.isWebSearchEnabled())
        assertFalse(writer.settings.value.hasCloudConfig)

        val cases = listOf(
            Triple(CloudAiProvider.OPENCODE_ZEN, "https://opencode.ai/zen/v1", "deepseek-v4.1-flash-free") to true,
            Triple(CloudAiProvider.OPENROUTER, "https://openrouter.ai/api/v1", "deepseek/deepseek-r1:free") to false,
            Triple(CloudAiProvider.NVIDIA_NIM, "https://integrate.api.nvidia.com/v1", "deepseek-ai/deepseek-v4-flash") to true,
            Triple(CloudAiProvider.GROQ, "https://api.groq.com/openai/v1", "qwen/qwen3.8-27b") to false,
            Triple(CloudAiProvider.DEEPSEEK_DIRECT, "https://api.deepseek.com/v1", "deepseek-v4-pro") to true,
            Triple(CloudAiProvider.CUSTOM_OPENAI, "http://192.168.1.50:11434/v1", "deepseek-r1:8b") to true
        )

        for ((config, webSearch) in cases) {
            val (provider, baseUrl, model) = config
            writer.setCloudProvider(provider)
            writer.setCloudBaseUrl("  $baseUrl  ")
            writer.setPreferredModel("  $model  ")
            writer.setWebSearchEnabled(webSearch)

            // Reload via a brand-new AppSettingsStore instance backed by the same SharedPreferences
            val reloaded = AppSettingsStore(prefs = prefs, buildConfigApiKeyFallback = "")
            assertEquals(provider, reloaded.getCloudProvider())
            assertEquals(baseUrl, reloaded.getCloudBaseUrl())
            assertEquals(model, reloaded.getPreferredModel())
            assertEquals(webSearch, reloaded.isWebSearchEnabled())

            val snapshot = reloaded.settings.value
            assertEquals(provider, snapshot.cloudProvider)
            assertEquals(baseUrl, snapshot.cloudBaseUrl)
            assertEquals(baseUrl, snapshot.effectiveCloudBaseUrl)
            assertEquals(model, snapshot.preferredModel)
            assertEquals(webSearch, snapshot.webSearchEnabled)
            assertEquals(!provider.requiresApiKey, snapshot.hasCloudConfig)
        }
    }

    @Test
    fun appSettingsStore_blankCloudBaseUrlFallsBackToProviderDefaultAfterReload() {
        val prefs = InMemorySharedPreferences()
        val writer = AppSettingsStore(prefs = prefs, buildConfigApiKeyFallback = "")
        writer.setCloudProvider(CloudAiProvider.NVIDIA_NIM)
        writer.setCloudBaseUrl("https://custom.nim.proxy/v1")
        writer.setCloudBaseUrl("   ")

        val reloaded = AppSettingsStore(prefs = prefs, buildConfigApiKeyFallback = "")
        assertEquals("", reloaded.getCloudBaseUrl())
        assertEquals(
            CloudAiProvider.NVIDIA_NIM.defaultBaseUrl,
            reloaded.settings.value.effectiveCloudBaseUrl
        )
    }

    @Test
    fun cloudAiDispatcher_routesGeminiToGeminiClientAndAllOpenAiProvidersToOpenAiClient() = runTest {
        val prefs = InMemorySharedPreferences()
        val settingsStore = AppSettingsStore(prefs = prefs, buildConfigApiKeyFallback = "")
        val geminiClient = RecordingAiService("GEMINI")
        val openAiClient = RecordingAiService("OPENAI")
        val dispatcher = CloudAiDispatcher(
            providerProvider = { settingsStore.getCloudProvider() },
            geminiClient = geminiClient,
            openAiClient = openAiClient
        )

        // GEMINI -> geminiClient for both askAboutNote and polishHandwriting
        settingsStore.setCloudProvider(CloudAiProvider.GEMINI)
        val geminiAsk = dispatcher.askAboutNote("Note", "Body", "Explain")
        val geminiPolish = dispatcher.polishHandwriting("helo wrld", isMarkdownTable = false)
        assertEquals("GEMINI-ANSWER:Explain", geminiAsk.getOrNull())
        assertEquals("GEMINI-POLISHED:helo wrld", geminiPolish.getOrNull())
        assertEquals(1, geminiClient.askCalls.size)
        assertEquals(1, geminiClient.polishCalls.size)
        assertEquals(0, openAiClient.askCalls.size)
        assertEquals(0, openAiClient.polishCalls.size)

        // All OpenAI-compatible providers -> openAiClient for both askAboutNote and polishHandwriting
        val openAiProviders = listOf(
            CloudAiProvider.OPENCODE_ZEN,
            CloudAiProvider.OPENROUTER,
            CloudAiProvider.NVIDIA_NIM,
            CloudAiProvider.GROQ,
            CloudAiProvider.DEEPSEEK_DIRECT,
            CloudAiProvider.CUSTOM_OPENAI
        )

        openAiProviders.forEachIndexed { idx, provider ->
            settingsStore.setCloudProvider(provider)
            val askRes = dispatcher.askAboutNote("Title-$idx", "Body-$idx", "Prompt-${provider.name}")
            val polishRes = dispatcher.polishHandwriting("ocr-${provider.name}", isMarkdownTable = idx % 2 == 1)

            assertTrue("Expected success for ${provider.name}", askRes.isSuccess)
            assertEquals("OPENAI-ANSWER:Prompt-${provider.name}", askRes.getOrNull())
            assertTrue("Expected polish success for ${provider.name}", polishRes.isSuccess)
            assertEquals("OPENAI-POLISHED:ocr-${provider.name}", polishRes.getOrNull())
            assertEquals(idx + 1, openAiClient.askCalls.size)
            assertEquals(idx + 1, openAiClient.polishCalls.size)
            assertEquals(idx % 2 == 1, openAiClient.polishCalls.last().isMarkdownTable)
        }

        // Gemini client must not have received any of the OpenAI-compatible requests
        assertEquals(1, geminiClient.askCalls.size)
        assertEquals(1, geminiClient.polishCalls.size)
    }

    @Test
    fun routingClient_localAiWithWebSearchEnabled_fetchesResultsInjectsDateAndAppendsSources() = runTest {
        val localClient = RecordingAiService(
            tag = "LOCAL",
            askResponder = { Result.success("Based on live web results, Donald Trump is the current US president.") }
        )
        val cloudClient = RecordingAiService("CLOUD")
        val searchResults = listOf(
            WebSearchResult(
                title = "President of the United States - WhiteHouse.gov",
                snippet = "Donald J. Trump serves as the 47th President of the United States.",
                url = "https://www.whitehouse.gov/administration/"
            ),
            WebSearchResult(
                title = "President of the United States - Wikipedia",
                snippet = "The incumbent president of the United States is Donald Trump.",
                url = "https://en.wikipedia.org/wiki/President_of_the_United_States"
            )
        )
        val webSearch = RecordingWebSearchService { _, _ -> Result.success(searchResults) }

        val router = RoutingAiAssistantClient(
            localClient = localClient,
            cloudClient = cloudClient,
            backendModeProvider = { AiBackendMode.LOCAL_ON_DEVICE },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { false },
            webSearchService = webSearch,
            webSearchEnabledProvider = { true },
            usesNativeCloudWebSearchProvider = { false },
            currentDateProvider = { "2026-12-12" }
        )

        val question = "Who is the current US president?"
        val result = router.askAboutNote("Civics Notes", "Quick fact check", question)

        assertTrue(result.isSuccess)
        assertEquals(listOf(question), webSearch.queries)
        assertEquals(1, localClient.askCalls.size)
        assertEquals(0, cloudClient.askCalls.size)

        val promptPassedToLocal = localClient.askCalls.single().userPrompt
        assertTrue(promptPassedToLocal.contains("Current Date: 2026-12-12"))
        assertTrue(promptPassedToLocal.contains("Live Web Search Results"))
        assertTrue(promptPassedToLocal.contains("[1] President of the United States - WhiteHouse.gov:"))
        assertTrue(promptPassedToLocal.contains("[2] President of the United States - Wikipedia:"))
        assertTrue(promptPassedToLocal.contains("User Question: $question"))

        val finalAnswer = result.getOrThrow()
        assertTrue(finalAnswer.startsWith("Based on live web results, Donald Trump is the current US president."))
        assertTrue(finalAnswer.contains("\n\nSources:\n"))
        assertTrue(finalAnswer.contains("- President of the United States - WhiteHouse.gov (https://www.whitehouse.gov/administration/)"))
        assertTrue(finalAnswer.contains("- President of the United States - Wikipedia (https://en.wikipedia.org/wiki/President_of_the_United_States)"))
    }

    @Test
    fun routingClient_localAiWithWebSearchDisabled_skipsWebSearchAndPassesRawPrompt() = runTest {
        val localClient = RecordingAiService("LOCAL")
        val cloudClient = RecordingAiService("CLOUD")
        val webSearch = RecordingWebSearchService { _, _ ->
            Result.success(listOf(WebSearchResult("Title", "Snippet", "https://example.com")))
        }

        val router = RoutingAiAssistantClient(
            localClient = localClient,
            cloudClient = cloudClient,
            backendModeProvider = { AiBackendMode.LOCAL_ON_DEVICE },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { false },
            webSearchService = webSearch,
            webSearchEnabledProvider = { false },
            usesNativeCloudWebSearchProvider = { false },
            currentDateProvider = { "2026-12-12" }
        )

        val result = router.askAboutNote("Note", "Body", "Who is the current US president?")
        assertTrue(result.isSuccess)
        assertTrue(webSearch.queries.isEmpty())
        assertEquals(
            "Current Date: 2026-12-12\nUser Question: Who is the current US president?",
            localClient.askCalls.single().userPrompt
        )
        assertFalse(result.getOrThrow().contains("Sources:"))
    }

    @Test
    fun routingClient_openAiCompatibleCloudProvider_injectsWebSearchContextAndAppendsSources() = runTest {
        val prefs = InMemorySharedPreferences()
        val settingsStore = AppSettingsStore(prefs = prefs, buildConfigApiKeyFallback = "")
        settingsStore.setAiBackendMode(AiBackendMode.GEMINI_CLOUD)
        settingsStore.setCloudProvider(CloudAiProvider.OPENROUTER)
        settingsStore.setGeminiApiKey("sk-or-test-key")
        settingsStore.setWebSearchEnabled(true)

        val localClient = RecordingAiService("LOCAL")
        val geminiClient = RecordingAiService("GEMINI")
        val openAiClient = RecordingAiService(
            tag = "OPENAI",
            askResponder = { Result.success("OpenRouter grounded reply.") }
        )
        val cloudDispatcher = CloudAiDispatcher(
            providerProvider = { settingsStore.getCloudProvider() },
            geminiClient = geminiClient,
            openAiClient = openAiClient
        )
        val webSearch = RecordingWebSearchService { _, _ ->
            Result.success(
                listOf(
                    WebSearchResult(
                        title = "Android 17 Release Notes",
                        snippet = "Android 17 introduced new tablet stylus APIs.",
                        url = "https://developer.android.com/about/versions/17"
                    )
                )
            )
        }

        val router = RoutingAiAssistantClient(
            localClient = localClient,
            cloudClient = cloudDispatcher,
            backendModeProvider = { settingsStore.getAiBackendMode() },
            isLocalModelInstalledProvider = { false },
            hasCloudApiKeyProvider = { settingsStore.settings.value.hasCloudConfig },
            webSearchService = webSearch,
            webSearchEnabledProvider = { settingsStore.isWebSearchEnabled() },
            usesNativeCloudWebSearchProvider = { settingsStore.getCloudProvider() == CloudAiProvider.GEMINI },
            currentDateProvider = { "2026-12-12" }
        )

        val result = router.askAboutNote("Dev Notes", "Tablet roadmap", "What is new in Android 17?")
        assertTrue(result.isSuccess)
        assertEquals(1, webSearch.queries.size)
        assertEquals(0, localClient.askCalls.size)
        assertEquals(0, geminiClient.askCalls.size)
        assertEquals(1, openAiClient.askCalls.size)

        val sentPrompt = openAiClient.askCalls.single().userPrompt
        assertTrue(sentPrompt.contains("Current Date: 2026-12-12"))
        assertTrue(sentPrompt.contains("Android 17 introduced new tablet stylus APIs."))
        assertTrue(sentPrompt.contains("User Question: What is new in Android 17?"))

        val answer = result.getOrThrow()
        assertTrue(answer.startsWith("OpenRouter grounded reply."))
        assertTrue(answer.contains("\n\nSources:\n- Android 17 Release Notes (https://developer.android.com/about/versions/17)"))
    }

    @Test
    fun routingClient_geminiNativeGrounding_doesNotDoubleCallWebSearchService() = runTest {
        val prefs = InMemorySharedPreferences()
        val settingsStore = AppSettingsStore(prefs = prefs, buildConfigApiKeyFallback = "")
        settingsStore.setAiBackendMode(AiBackendMode.GEMINI_CLOUD)
        settingsStore.setCloudProvider(CloudAiProvider.GEMINI)
        settingsStore.setGeminiApiKey("dummy-gemini-test-13")
        settingsStore.setWebSearchEnabled(true)

        val localClient = RecordingAiService("LOCAL")
        val geminiClient = RecordingAiService(
            tag = "GEMINI",
            askResponder = {
                Result.success(
                    "Native Gemini answer.\n\nSources:\n- Official Source (https://example.org/official)"
                )
            }
        )
        val openAiClient = RecordingAiService("OPENAI")
        val cloudDispatcher = CloudAiDispatcher(
            providerProvider = { settingsStore.getCloudProvider() },
            geminiClient = geminiClient,
            openAiClient = openAiClient
        )
        val webSearch = RecordingWebSearchService { _, _ ->
            Result.success(listOf(WebSearchResult("ShouldNotBeCalled", "Snippet", "https://unused.example")))
        }

        val router = RoutingAiAssistantClient(
            localClient = localClient,
            cloudClient = cloudDispatcher,
            backendModeProvider = { settingsStore.getAiBackendMode() },
            isLocalModelInstalledProvider = { false },
            hasCloudApiKeyProvider = { settingsStore.settings.value.hasCloudConfig },
            webSearchService = webSearch,
            webSearchEnabledProvider = { settingsStore.isWebSearchEnabled() },
            usesNativeCloudWebSearchProvider = { settingsStore.getCloudProvider() == CloudAiProvider.GEMINI },
            currentDateProvider = { "2026-12-12" }
        )

        val question = "Who is the current US president?"
        val result = router.askAboutNote("Civics", "Notes", question)

        assertTrue(result.isSuccess)
        assertTrue("WebSearchService must NOT be called when Gemini native search is active", webSearch.queries.isEmpty())
        assertEquals(1, geminiClient.askCalls.size)
        assertEquals(0, openAiClient.askCalls.size)
        assertEquals(
            "Current Date: 2026-12-12\nUser Question: $question",
            geminiClient.askCalls.single().userPrompt
        )
        assertEquals(
            "Native Gemini answer.\n\nSources:\n- Official Source (https://example.org/official)",
            result.getOrThrow()
        )
    }

    @Test
    fun routingClient_fullStackWithHttpInterceptors_verifiesGeminiNativeToolAndOpenAiHeaders() = runTest {
        val prefs = InMemorySharedPreferences()
        val settingsStore = AppSettingsStore(prefs = prefs, buildConfigApiKeyFallback = "")
        settingsStore.setAiBackendMode(AiBackendMode.GEMINI_CLOUD)
        settingsStore.setWebSearchEnabled(true)

        val capturedRequests = mutableListOf<Pair<Request, String>>()
        val stubHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val reqBody = readRequestBody(req)
                capturedRequests += req to reqBody

                val responseJson = if (req.url.toString().contains("generativelanguage.googleapis.com")) {
                    """
                    {
                      "candidates": [{
                        "content": { "parts": [{ "text": "Gemini native grounded reply." }] },
                        "groundingMetadata": {
                          "groundingChunks": [{
                            "web": { "title": "Google Grounded Doc", "uri": "https://grounded.example.com/doc" }
                          }]
                        }
                      }]
                    }
                    """.trimIndent()
                } else {
                    """
                    {
                      "choices": [{
                        "message": {
                          "content": "<think>internal reasoning</think>OpenAI compatible grounded reply."
                        }
                      }]
                    }
                    """.trimIndent()
                }

                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(responseJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val geminiClient = GeminiAssistantClient(
            apiKeyProvider = { settingsStore.getGeminiApiKey() },
            modelProvider = { settingsStore.getPreferredModel() },
            httpClient = stubHttpClient,
            webSearchEnabledProvider = { settingsStore.isWebSearchEnabled() }
        )
        val openAiClient = OpenAiCompatibleAssistantClient(
            providerProvider = { settingsStore.getCloudProvider() },
            apiKeyProvider = { settingsStore.getGeminiApiKey() },
            modelProvider = { settingsStore.getPreferredModel() },
            baseUrlProvider = { settingsStore.settings.value.effectiveCloudBaseUrl },
            httpClient = stubHttpClient
        )
        val dispatcher = CloudAiDispatcher(
            providerProvider = { settingsStore.getCloudProvider() },
            geminiClient = geminiClient,
            openAiClient = openAiClient
        )
        val webSearch = RecordingWebSearchService { _, _ ->
            Result.success(
                listOf(
                    WebSearchResult("External Result", "Fresh snippet", "https://external.example.com/page")
                )
            )
        }
        val router = RoutingAiAssistantClient(
            localClient = RecordingAiService("LOCAL"),
            cloudClient = dispatcher,
            backendModeProvider = { settingsStore.getAiBackendMode() },
            isLocalModelInstalledProvider = { false },
            hasCloudApiKeyProvider = { settingsStore.settings.value.hasCloudConfig },
            webSearchService = webSearch,
            webSearchEnabledProvider = { settingsStore.isWebSearchEnabled() },
            usesNativeCloudWebSearchProvider = { settingsStore.getCloudProvider() == CloudAiProvider.GEMINI },
            currentDateProvider = { "2026-12-12" }
        )

        // 1. Gemini provider: native Google Search tool enabled, no external WebSearchService call
        settingsStore.setCloudProvider(CloudAiProvider.GEMINI)
        settingsStore.setGeminiApiKey("gemini-live-key")
        settingsStore.setPreferredModel("gemini-3.8-flash")
        val geminiRes = router.askAboutNote("News", "Brief", "Latest tech headlines")
        assertTrue(geminiRes.isSuccess)
        assertTrue(webSearch.queries.isEmpty())
        val (geminiReq, geminiBody) = capturedRequests.last()
        assertTrue(geminiReq.url.toString().contains("/models/gemini-3.8-flash:generateContent?key=gemini-live-key"))
        val geminiJson = JSONObject(geminiBody)
        assertTrue(geminiJson.has("tools"))
        assertTrue(geminiRes.getOrThrow().contains("Gemini native grounded reply."))
        assertTrue(geminiRes.getOrThrow().contains("- Google Grounded Doc (https://grounded.example.com/doc)"))

        // 2. Groq provider: external WebSearchService injected, Bearer header sent, <think> stripped
        settingsStore.setCloudProvider(CloudAiProvider.GROQ)
        settingsStore.setGeminiApiKey("gsk-test-token")
        settingsStore.setCloudBaseUrl("")
        settingsStore.setPreferredModel("qwen/qwen3.8-27b")
        val groqRes = router.askAboutNote("News", "Brief", "Latest tech headlines")
        assertTrue(groqRes.isSuccess)
        assertEquals(1, webSearch.queries.size)
        val (groqReq, groqBody) = capturedRequests.last()
        assertEquals("https://api.groq.com/openai/v1/chat/completions", groqReq.url.toString())
        assertEquals("Bearer gsk-test-token", groqReq.header("Authorization"))
        assertTrue(groqBody.contains("Current Date: 2026-12-12"))
        assertTrue(groqBody.contains("Fresh snippet"))
        val groqAnswer = groqRes.getOrThrow()
        assertFalse(groqAnswer.contains("<think>"))
        assertTrue(groqAnswer.startsWith("OpenAI compatible grounded reply."))
        assertTrue(groqAnswer.contains("- External Result (https://external.example.com/page)"))

        // 3. Custom OpenAI (Ollama) without API key: hasCloudConfig is true, no Authorization header
        settingsStore.setCloudProvider(CloudAiProvider.CUSTOM_OPENAI)
        settingsStore.setGeminiApiKey("")
        settingsStore.setCloudBaseUrl("http://127.0.0.1:11434/v1")
        settingsStore.setPreferredModel("deepseek-r1:8b")
        assertTrue(settingsStore.settings.value.hasCloudConfig)
        val ollamaRes = router.askAboutNote("Local Server", "Notes", "Check latest status")
        assertTrue(ollamaRes.isSuccess)
        assertEquals(2, webSearch.queries.size)
        val (ollamaReq, _) = capturedRequests.last()
        assertEquals("http://127.0.0.1:11434/v1/chat/completions", ollamaReq.url.toString())
        assertNull(ollamaReq.header("Authorization"))
        assertTrue(ollamaRes.getOrThrow().contains("- External Result (https://external.example.com/page)"))
    }

    @Test
    fun routingClient_offlineResilience_returnsLocalAndCloudAnswersWhenWebSearchFails() = runTest {
        val localClient = RecordingAiService(
            tag = "LOCAL",
            askResponder = { Result.success("Offline local fallback answer.") }
        )
        val cloudClient = RecordingAiService(
            tag = "CLOUD",
            askResponder = { Result.success("Cloud answer without web search.") }
        )

        // Case A: WebSearchService returns Result.failure(IOException)
        val failingResultSearch = RecordingWebSearchService { _, _ ->
            Result.failure(IOException("Unable to resolve host html.duckduckgo.com"))
        }
        val localRouter = RoutingAiAssistantClient(
            localClient = localClient,
            cloudClient = cloudClient,
            backendModeProvider = { AiBackendMode.LOCAL_ON_DEVICE },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { false },
            webSearchService = failingResultSearch,
            webSearchEnabledProvider = { true },
            usesNativeCloudWebSearchProvider = { false },
            currentDateProvider = { "Sunday, December 13, 2026" }
        )

        val localAnswer = localRouter.askAboutNote("Trip", "Notes", "Who is the current US president?")
        assertTrue("Local AI must succeed even when WebSearchService returns failure", localAnswer.isSuccess)
        assertEquals("Offline local fallback answer.", localAnswer.getOrThrow())
        assertEquals(
            "Current Date: Sunday, December 13, 2026\nUser Question: Who is the current US president?",
            localClient.askCalls.single().userPrompt
        )
        assertFalse(localAnswer.getOrThrow().contains("Sources:"))

        // Case B: WebSearchService throws an uncaught IOException directly
        val throwingSearch = object : WebSearchService {
            var calls = 0
            override suspend fun search(query: String, maxResults: Int): Result<List<WebSearchResult>> {
                calls++
                throw IOException("Socket timeout")
            }
        }
        val cloudRouter = RoutingAiAssistantClient(
            localClient = localClient,
            cloudClient = cloudClient,
            backendModeProvider = { AiBackendMode.GEMINI_CLOUD },
            isLocalModelInstalledProvider = { false },
            hasCloudApiKeyProvider = { true },
            webSearchService = throwingSearch,
            webSearchEnabledProvider = { true },
            usesNativeCloudWebSearchProvider = { false },
            currentDateProvider = { "Sunday, December 13, 2026" }
        )

        val cloudAnswer = cloudRouter.askAboutNote("Trip", "Notes", "Current weather in Dallas")
        assertTrue("Cloud AI must succeed even when WebSearchService throws", cloudAnswer.isSuccess)
        assertEquals(1, throwingSearch.calls)
        assertEquals("Cloud answer without web search.", cloudAnswer.getOrThrow())
        assertEquals(
            "Current Date: Sunday, December 13, 2026\nUser Question: Current weather in Dallas",
            cloudClient.askCalls.single().userPrompt
        )
        assertFalse(cloudAnswer.getOrThrow().contains("Sources:"))
    }

    @Test
    fun routingClient_polishHandwritingNeverInvokesWebSearchInLocalOrCloudModes() = runTest {
        val localClient = RecordingAiService(
            tag = "LOCAL",
            polishResponder = { call ->
                if (call.isMarkdownTable) {
                    Result.success("Here is the cleaned Markdown table:\n```markdown\n| A | B |\n| --- | --- |\n| 1 | 2 |\n```")
                } else {
                    Result.success("Cleaned text: Meeting at 3 PM.")
                }
            }
        )
        val cloudClient = RecordingAiService(
            tag = "CLOUD",
            polishResponder = { Result.success("```\nPolished cloud OCR\n```") }
        )
        val webSearch = RecordingWebSearchService { _, _ ->
            error("WebSearchService must never be called during polishHandwriting")
        }

        var currentMode = AiBackendMode.LOCAL_ON_DEVICE
        var nativeCloudSearch = false
        val router = RoutingAiAssistantClient(
            localClient = localClient,
            cloudClient = cloudClient,
            backendModeProvider = { currentMode },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { true },
            webSearchService = webSearch,
            webSearchEnabledProvider = { true },
            usesNativeCloudWebSearchProvider = { nativeCloudSearch }
        )

        val localProse = router.polishHandwriting("meetng at 3pm", isMarkdownTable = false)
        assertTrue(localProse.isSuccess)
        assertEquals("Meeting at 3 PM.", localProse.getOrThrow())

        val localTable = router.polishHandwriting("| A | B |\n| --- | --- |\n| 1 | 2 |", isMarkdownTable = true)
        assertTrue(localTable.isSuccess)
        assertEquals("| A | B |\n| --- | --- |\n| 1 | 2 |", localTable.getOrThrow())

        currentMode = AiBackendMode.GEMINI_CLOUD
        nativeCloudSearch = false
        val openAiPolish = router.polishHandwriting("raw ocr text", isMarkdownTable = false)
        assertTrue(openAiPolish.isSuccess)
        assertEquals("Polished cloud OCR", openAiPolish.getOrThrow())

        nativeCloudSearch = true
        val geminiPolish = router.polishHandwriting("raw ocr text", isMarkdownTable = false)
        assertTrue(geminiPolish.isSuccess)
        assertEquals("Polished cloud OCR", geminiPolish.getOrThrow())

        assertTrue("polishHandwriting must never invoke WebSearchService", webSearch.queries.isEmpty())
    }

    @Test
    fun routingClient_localFailureFallback_respectsNativeVsExternalCloudWebSearch() = runTest {
        val failingLocal = RecordingAiService(
            tag = "LOCAL",
            askResponder = { Result.failure(IllegalStateException("GPU OOM")) }
        )
        val cloudClient = RecordingAiService(
            tag = "CLOUD",
            askResponder = { Result.success("Fallback cloud reply.") }
        )
        val webSearch = RecordingWebSearchService { _, _ ->
            Result.success(
                listOf(WebSearchResult("Live Fact", "Updated fact snippet.", "https://facts.example.com/1"))
            )
        }

        // Fallback to Gemini (native search): passes raw userPrompt and skips external Sources footer
        val geminiFallbackRouter = RoutingAiAssistantClient(
            localClient = failingLocal,
            cloudClient = cloudClient,
            backendModeProvider = { AiBackendMode.LOCAL_ON_DEVICE },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { true },
            webSearchService = webSearch,
            webSearchEnabledProvider = { true },
            usesNativeCloudWebSearchProvider = { true },
            currentDateProvider = { "2026-12-12" }
        )
        val geminiRes = geminiFallbackRouter.askAboutNote("Title", "Body", "Who won yesterday?")
        assertTrue(geminiRes.isSuccess)
        assertEquals("Who won yesterday?", cloudClient.askCalls.last().userPrompt)
        assertEquals("Fallback cloud reply.", geminiRes.getOrThrow())

        // Fallback to OpenAI-compatible cloud (non-native): passes groundedPrompt and appends Sources footer
        val openAiFallbackRouter = RoutingAiAssistantClient(
            localClient = failingLocal,
            cloudClient = cloudClient,
            backendModeProvider = { AiBackendMode.LOCAL_ON_DEVICE },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { true },
            webSearchService = webSearch,
            webSearchEnabledProvider = { true },
            usesNativeCloudWebSearchProvider = { false },
            currentDateProvider = { "2026-12-12" }
        )
        val openAiRes = openAiFallbackRouter.askAboutNote("Title", "Body", "Who won yesterday?")
        assertTrue(openAiRes.isSuccess)
        assertTrue(cloudClient.askCalls.last().userPrompt.contains("Current Date: 2026-12-12"))
        assertTrue(openAiRes.getOrThrow().contains("\n\nSources:\n- Live Fact (https://facts.example.com/1)"))
    }

    @Test
    fun routingClient_noteInternalQuickActions_skipWebSearchEvenWhenEnabled() = runTest {
        val localClient = RecordingAiService("LOCAL")
        val cloudClient = RecordingAiService("CLOUD")
        val webSearch = RecordingWebSearchService { _, _ ->
            Result.success(listOf(WebSearchResult("Unused", "Unused", "https://unused.example")))
        }

        val router = RoutingAiAssistantClient(
            localClient = localClient,
            cloudClient = cloudClient,
            backendModeProvider = { AiBackendMode.LOCAL_ON_DEVICE },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { false },
            webSearchService = webSearch,
            webSearchEnabledProvider = { true },
            usesNativeCloudWebSearchProvider = { false }
        )

        val internalPrompts = listOf(
            AiQuickAction.SUMMARIZE.instruction,
            AiQuickAction.CLEAN_HANDWRITING.instruction,
            AiQuickAction.ACTION_ITEMS.instruction
        )
        for (prompt in internalPrompts) {
            val res = router.askAboutNote("Meeting", "Notes about Q4", prompt)
            assertTrue(res.isSuccess)
            assertFalse(res.getOrThrow().contains("Sources:"))
        }
        assertTrue("Note-internal quick actions should not trigger web search", webSearch.queries.isEmpty())
    }

    @Test
    fun v287_openCodeZen_persistsAcrossInstancesAndDispatchesToZenEndpointWithFreeModels() = runTest {
        val prefs = InMemorySharedPreferences()
        val writer = AppSettingsStore(prefs = prefs, buildConfigApiKeyFallback = "")
        writer.setAiBackendMode(AiBackendMode.GEMINI_CLOUD)
        writer.setCloudProvider(CloudAiProvider.OPENCODE_ZEN)
        writer.setCloudBaseUrl("")
        writer.setGeminiApiKey("zen-free-api-key")
        writer.setPreferredModel("deepseek-v4.1-flash-free")

        // Reload via fresh AppSettingsStore instance backed by same SharedPreferences
        val reloaded = AppSettingsStore(prefs = prefs, buildConfigApiKeyFallback = "")
        assertEquals(CloudAiProvider.OPENCODE_ZEN, reloaded.getCloudProvider())
        assertEquals("https://opencode.ai/zen/v1", reloaded.settings.value.effectiveCloudBaseUrl)
        assertEquals("deepseek-v4.1-flash-free", reloaded.getPreferredModel())
        assertTrue(reloaded.settings.value.hasCloudConfig)

        val capturedRequests = mutableListOf<Pair<Request, String>>()
        val stubHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val reqBody = readRequestBody(req)
                capturedRequests += req to reqBody
                val responseJson = """
                    {
                      "choices": [{
                        "message": {
                          "content": "<think>zen chain</think>OpenCode Zen reply."
                        }
                      }]
                    }
                """.trimIndent()
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(responseJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val geminiClient = RecordingAiService("GEMINI")
        val openAiClient = OpenAiCompatibleAssistantClient(
            providerProvider = { reloaded.getCloudProvider() },
            apiKeyProvider = { reloaded.getGeminiApiKey() },
            modelProvider = { reloaded.getPreferredModel() },
            baseUrlProvider = { reloaded.settings.value.effectiveCloudBaseUrl },
            httpClient = stubHttpClient
        )
        val dispatcher = CloudAiDispatcher(
            providerProvider = { reloaded.getCloudProvider() },
            geminiClient = geminiClient,
            openAiClient = openAiClient
        )

        // Dispatch with deepseek-v4.1-flash-free
        val deepSeekRes = dispatcher.askAboutNote("Arch Note", "Kotlin coroutines", "Summarize")
        assertTrue(deepSeekRes.isSuccess)
        assertEquals("OpenCode Zen reply.", deepSeekRes.getOrThrow())
        assertEquals(0, geminiClient.askCalls.size)
        val (req1, body1) = capturedRequests.last()
        assertEquals("https://opencode.ai/zen/v1/chat/completions", req1.url.toString())
        assertEquals("Bearer zen-free-api-key", req1.header("Authorization"))
        assertEquals("deepseek-v4.1-flash-free", JSONObject(body1).getString("model"))

        // Switch model to big-pickle, reload again, and dispatch
        reloaded.setPreferredModel("big-pickle")
        val reloadedAgain = AppSettingsStore(prefs = prefs, buildConfigApiKeyFallback = "")
        assertEquals(CloudAiProvider.OPENCODE_ZEN, reloadedAgain.getCloudProvider())
        assertEquals("big-pickle", reloadedAgain.getPreferredModel())

        val bigPickleRes = dispatcher.askAboutNote("Arch Note", "Kotlin coroutines", "List key points")
        assertTrue(bigPickleRes.isSuccess)
        assertEquals("OpenCode Zen reply.", bigPickleRes.getOrThrow())
        val (req2, body2) = capturedRequests.last()
        assertEquals("https://opencode.ai/zen/v1/chat/completions", req2.url.toString())
        assertEquals("Bearer zen-free-api-key", req2.header("Authorization"))
        assertEquals("big-pickle", JSONObject(body2).getString("model"))
        assertEquals(0, geminiClient.askCalls.size)
    }

    @Test
    fun v287_explicitCloudModeWithoutApiKey_returnsMissingApiKeyWithProviderNameAndNeverFallsBackToLocal() = runTest {
        val prefs = InMemorySharedPreferences()
        val settingsStore = AppSettingsStore(prefs = prefs, buildConfigApiKeyFallback = "")
        settingsStore.setAiBackendMode(AiBackendMode.GEMINI_CLOUD)
        settingsStore.setGeminiApiKey("")

        val localClient = RecordingAiService("LOCAL")
        val cloudClient = RecordingAiService("CLOUD")
        val webSearch = RecordingWebSearchService { _, _ ->
            error("WebSearchService must not be called when API key is missing")
        }

        val router = RoutingAiAssistantClient(
            localClient = localClient,
            cloudClient = cloudClient,
            backendModeProvider = { settingsStore.getAiBackendMode() },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { settingsStore.settings.value.hasCloudConfig },
            webSearchService = webSearch,
            webSearchEnabledProvider = { true },
            usesNativeCloudWebSearchProvider = { settingsStore.getCloudProvider() == CloudAiProvider.GEMINI },
            cloudProviderNameProvider = { settingsStore.getCloudProvider().displayName }
        )

        val providers = listOf(
            CloudAiProvider.OPENCODE_ZEN to "OpenCode Zen",
            CloudAiProvider.OPENROUTER to "OpenRouter",
            CloudAiProvider.GEMINI to "Google Gemini"
        )

        for ((provider, expectedDisplayName) in providers) {
            settingsStore.setCloudProvider(provider)
            assertFalse("Expected hasCloudConfig=false for ${provider.name} without key", settingsStore.settings.value.hasCloudConfig)

            val askResult = router.askAboutNote("Note", "Body", "what day is today")
            assertTrue("askAboutNote must fail for ${provider.name} without API key", askResult.isFailure)
            val askErr = askResult.exceptionOrNull()
            assertTrue(
                "Expected MissingApiKeyException for ${provider.name}, got $askErr",
                askErr is MissingApiKeyException
            )
            assertTrue(
                "Expected error message to mention '$expectedDisplayName', got '${askErr?.message}'",
                askErr?.message?.contains(expectedDisplayName) == true
            )

            val polishResult = router.polishHandwriting("raw ocr text", isMarkdownTable = false)
            assertTrue("polishHandwriting must fail for ${provider.name} without API key", polishResult.isFailure)
            val polishErr = polishResult.exceptionOrNull()
            assertTrue(
                "Expected MissingApiKeyException for polishHandwriting on ${provider.name}, got $polishErr",
                polishErr is MissingApiKeyException
            )
            assertTrue(
                "Expected polish error message to mention '$expectedDisplayName', got '${polishErr?.message}'",
                polishErr?.message?.contains(expectedDisplayName) == true
            )
        }

        assertTrue("Explicit Cloud mode must NEVER silently fall back to localClient for askAboutNote", localClient.askCalls.isEmpty())
        assertTrue("Explicit Cloud mode must NEVER silently fall back to localClient for polishHandwriting", localClient.polishCalls.isEmpty())
        assertTrue("cloudClient must not be called when API key is missing", cloudClient.askCalls.isEmpty())
        assertTrue("cloudClient polish must not be called when API key is missing", cloudClient.polishCalls.isEmpty())
        assertTrue("webSearch must not be called when API key is missing", webSearch.queries.isEmpty())
    }

    @Test
    fun v287_localAiWhenWebSearchFailsOrReturnsEmpty_injectsDateAnchoredPrompt() = runTest {
        val dateAnchor = "Sunday, December 13, 2026"
        val question = "what day is today"
        val expectedAnchoredPrompt = WebSearchContextBuilder.buildDateAnchoredPrompt(
            userPrompt = question,
            currentDateFull = dateAnchor
        )
        assertEquals("Current Date: $dateAnchor\nUser Question: $question", expectedAnchoredPrompt)

        val searchCases: List<Pair<String, WebSearchService>> = listOf(
            "failureResult" to RecordingWebSearchService { _, _ ->
                Result.failure(IOException("No internet connection"))
            },
            "thrownException" to object : WebSearchService {
                override suspend fun search(query: String, maxResults: Int): Result<List<WebSearchResult>> {
                    throw IOException("Network unreachable")
                }
            },
            "emptyResults" to RecordingWebSearchService { _, _ ->
                Result.success(emptyList())
            }
        )

        for ((label, searchService) in searchCases) {
            val localClient = RecordingAiService(
                tag = "LOCAL",
                askResponder = { Result.success("Today is Sunday, December 13, 2026.") }
            )
            val cloudClient = RecordingAiService("CLOUD")
            val router = RoutingAiAssistantClient(
                localClient = localClient,
                cloudClient = cloudClient,
                backendModeProvider = { AiBackendMode.LOCAL_ON_DEVICE },
                isLocalModelInstalledProvider = { true },
                hasCloudApiKeyProvider = { false },
                webSearchService = searchService,
                webSearchEnabledProvider = { true },
                usesNativeCloudWebSearchProvider = { false },
                currentDateProvider = { dateAnchor }
            )

            val res = router.askAboutNote("Daily Note", "Offline notes", question)
            assertTrue("Expected success for case=$label", res.isSuccess)
            assertEquals("Today is Sunday, December 13, 2026.", res.getOrThrow())
            assertFalse("No Sources footer should be added for case=$label", res.getOrThrow().contains("Sources:"))
            assertEquals(1, localClient.askCalls.size)
            assertEquals(0, cloudClient.askCalls.size)

            val passedPrompt = localClient.askCalls.single().userPrompt
            assertEquals("Date-anchored prompt mismatch for case=$label", expectedAnchoredPrompt, passedPrompt)

            // Verify LocalLlmPromptFormatter preserves both lines and uses the grounded preamble
            val compactPrompt = LocalLlmPromptFormatter.buildCompactPrompt(
                noteTitle = "Daily Note",
                noteBody = "Offline notes",
                userPrompt = passedPrompt,
                contextTokens = 1280
            )
            assertTrue(compactPrompt.contains("using the Current Date and Live Web Search Results provided"))
            assertTrue(compactPrompt.contains("Current Date: $dateAnchor"))
            assertTrue(compactPrompt.contains("User Question: $question"))
        }
    }

    @Test
    fun v287_localAiWithFourLongWebSearchResults_keepsUserQuestionIntactAtTopBeforeSnippets() = runTest {
        val dateAnchor = "Sunday, December 13, 2026"
        val question = "what day is today"
        val longSnippetBase = "Detailed calendar and world clock summary covering time zones, daylight saving schedules, ISO week numbers, and astronomical seasons across global regions. ".repeat(4)
        val fourLongResults = (1..4).map { idx ->
            WebSearchResult(
                title = "World Clock & Calendar Reference Entry #$idx - Comprehensive Global Date Guide",
                snippet = "Entry $idx: $longSnippetBase",
                url = "https://calendar.example.org/entry/$idx"
            )
        }

        val localClient = RecordingAiService(
            tag = "LOCAL",
            askResponder = { Result.success("Today is Sunday, December 13, 2026.") }
        )
        val webSearch = RecordingWebSearchService { _, _ -> Result.success(fourLongResults) }
        val router = RoutingAiAssistantClient(
            localClient = localClient,
            cloudClient = RecordingAiService("CLOUD"),
            backendModeProvider = { AiBackendMode.LOCAL_ON_DEVICE },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { false },
            webSearchService = webSearch,
            webSearchEnabledProvider = { true },
            usesNativeCloudWebSearchProvider = { false },
            currentDateProvider = { dateAnchor }
        )

        val res = router.askAboutNote("Daily Note", "Planning my week", question)
        assertTrue(res.isSuccess)
        assertEquals(listOf(question), webSearch.queries)

        val passedPrompt = localClient.askCalls.single().userPrompt
        val dateIdx = passedPrompt.indexOf("Current Date: $dateAnchor")
        val questionIdx = passedPrompt.indexOf("User Question: $question")
        val resultsHeaderIdx = passedPrompt.indexOf("Live Web Search Results")
        val firstSnippetIdx = passedPrompt.indexOf("[1] ")

        assertTrue("Current Date must be present", dateIdx >= 0)
        assertTrue("User Question must be present", questionIdx >= 0)
        assertTrue("Live Web Search Results header must be present", resultsHeaderIdx >= 0)
        assertTrue("First snippet [1] must be present", firstSnippetIdx >= 0)
        assertTrue("Current Date must precede User Question", dateIdx < questionIdx)
        assertTrue("User Question must appear at the top before Live Web Search Results", questionIdx < resultsHeaderIdx)
        assertTrue("User Question must appear before snippet [1]", questionIdx < firstSnippetIdx)

        // Verify LocalLlmPromptFormatter keeps User Question intact at the top even under 1280-token cap (1400 request chars)
        val compactPrompt = LocalLlmPromptFormatter.buildCompactPrompt(
            noteTitle = "Daily Note",
            noteBody = "Planning my week",
            userPrompt = passedPrompt,
            contextTokens = 1280
        )
        val compactQuestionIdx = compactPrompt.indexOf("User Question: $question")
        val compactFirstSnippetIdx = compactPrompt.indexOf("[1] ")
        assertTrue("User Question must remain intact in compact local prompt", compactQuestionIdx >= 0)
        assertTrue("User Question must precede snippets in compact local prompt", compactQuestionIdx < compactFirstSnippetIdx)

        val answer = res.getOrThrow()
        assertTrue(answer.contains("\n\nSources:\n"))
        for (idx in 1..4) {
            assertTrue(answer.contains("https://calendar.example.org/entry/$idx"))
        }
    }

    @Test
    fun v288_freshAppSettingsStore_defaultsToGeminiCloudFlashLiteAndPersistsSwitchToGemini4Neon() {
        val prefs = InMemorySharedPreferences()
        val freshStore = AppSettingsStore(prefs = prefs, buildConfigApiKeyFallback = "")

        assertEquals(AiBackendMode.GEMINI_CLOUD, freshStore.getAiBackendMode())
        assertEquals(CloudAiProvider.GEMINI, freshStore.getCloudProvider())
        assertEquals("gemini-3.5-flash-lite", freshStore.getPreferredModel())
        assertEquals("gemini-3.5-flash-lite", AppSettingsStore.DEFAULT_GEMINI_MODEL)
        assertEquals("gemini-3.5-flash-lite", CloudAiProvider.GEMINI.defaultModel)
        assertTrue(freshStore.isWebSearchEnabled())

        val initialSnapshot = freshStore.settings.value
        assertEquals(AiBackendMode.GEMINI_CLOUD, initialSnapshot.aiBackendMode)
        assertEquals(CloudAiProvider.GEMINI, initialSnapshot.cloudProvider)
        assertEquals("gemini-3.5-flash-lite", initialSnapshot.preferredModel)
        assertTrue(CloudAiProvider.GEMINI.freeModels.any { it.id == "gemini-4-neon" })

        // Switch to gemini-4-neon and verify persistence across a fresh AppSettingsStore instance
        freshStore.setPreferredModel("gemini-4-neon")
        val reloaded = AppSettingsStore(prefs = prefs, buildConfigApiKeyFallback = "")
        assertEquals("gemini-4-neon", reloaded.getPreferredModel())
        assertEquals("gemini-4-neon", reloaded.settings.value.preferredModel)
        assertEquals(AiBackendMode.GEMINI_CLOUD, reloaded.getAiBackendMode())
        assertEquals(CloudAiProvider.GEMINI, reloaded.getCloudProvider())
    }

    @Test
    fun v288_cloudAiDispatcher_gemini429GroundingError_recoversByRetryingNonGrounded() = runTest {
        val prefs = InMemorySharedPreferences()
        val settingsStore = AppSettingsStore(prefs = prefs, buildConfigApiKeyFallback = "")
        settingsStore.setGeminiApiKey("dummy-gemini-test-14")
        settingsStore.setWebSearchEnabled(true)

        val capturedRequests = mutableListOf<Pair<Request, String>>()
        val stubHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val reqBody = readRequestBody(req)
                capturedRequests += req to reqBody
                val isGrounded = JSONObject(reqBody).has("tools")

                if (isGrounded) {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(429)
                        .message("Too Many Requests")
                        .body(
                            """{"error":{"message":"Quota exceeded for Google Search grounding."}}"""
                                .toResponseBody("application/json".toMediaType())
                        )
                        .build()
                } else {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(
                            """{"candidates":[{"content":{"parts":[{"text":"Recovered non-grounded Gemini reply."}]}}]}"""
                                .toResponseBody("application/json".toMediaType())
                        )
                        .build()
                }
            }
            .build()

        val geminiClient = GeminiAssistantClient(
            apiKeyProvider = { settingsStore.getGeminiApiKey() },
            modelProvider = { settingsStore.getPreferredModel() },
            httpClient = stubHttpClient,
            webSearchEnabledProvider = { settingsStore.isWebSearchEnabled() }
        )
        val openAiClient = RecordingAiService("OPENAI")
        val dispatcher = CloudAiDispatcher(
            providerProvider = { settingsStore.getCloudProvider() },
            geminiClient = geminiClient,
            openAiClient = openAiClient
        )

        val result = dispatcher.askAboutNote("Project Notes", "Draft summary", "Summarize key updates")
        assertTrue("Expected non-grounded retry to recover from 429 grounding error", result.isSuccess)
        assertEquals("Recovered non-grounded Gemini reply.", result.getOrThrow())
        assertEquals(0, openAiClient.askCalls.size)

        assertEquals(2, capturedRequests.size)
        val (firstReq, firstBody) = capturedRequests[0]
        val (secondReq, secondBody) = capturedRequests[1]
        assertTrue(firstReq.url.toString().contains("/models/gemini-3.5-flash-lite:generateContent"))
        assertTrue("First attempt must enable google_search tool", JSONObject(firstBody).has("tools"))
        assertTrue(secondReq.url.toString().contains("/models/gemini-3.5-flash-lite:generateContent"))
        assertFalse("Second attempt must retry without google_search tool", JSONObject(secondBody).has("tools"))
    }

    @Test
    fun v288_cloudAiDispatcher_gemini429ModelQuotaOn38Flash_fallsBackTo35FlashLite() = runTest {
        val prefs = InMemorySharedPreferences()
        val settingsStore = AppSettingsStore(prefs = prefs, buildConfigApiKeyFallback = "")
        settingsStore.setGeminiApiKey("dummy-gemini-test-15")
        settingsStore.setPreferredModel("gemini-3.8-flash")
        settingsStore.setWebSearchEnabled(true)

        val capturedRequests = mutableListOf<Pair<Request, String>>()
        val stubHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val reqBody = readRequestBody(req)
                capturedRequests += req to reqBody
                val url = req.url.toString()

                if (url.contains("/models/gemini-3.8-flash:generateContent")) {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(429)
                        .message("Too Many Requests")
                        .body(
                            """{"error":{"message":"Quota exceeded for model gemini-3.8-flash."}}"""
                                .toResponseBody("application/json".toMediaType())
                        )
                        .build()
                } else if (url.contains("/models/gemini-3.5-flash-lite:generateContent")) {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(
                            """{"candidates":[{"content":{"parts":[{"text":"Recovered via gemini-3.5-flash-lite fallback."}]}}]}"""
                                .toResponseBody("application/json".toMediaType())
                        )
                        .build()
                } else {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(500)
                        .message("Unexpected Model")
                        .body("{}".toResponseBody("application/json".toMediaType()))
                        .build()
                }
            }
            .build()

        val geminiClient = GeminiAssistantClient(
            apiKeyProvider = { settingsStore.getGeminiApiKey() },
            modelProvider = { settingsStore.getPreferredModel() },
            httpClient = stubHttpClient,
            webSearchEnabledProvider = { settingsStore.isWebSearchEnabled() }
        )
        val openAiClient = RecordingAiService("OPENAI")
        val dispatcher = CloudAiDispatcher(
            providerProvider = { settingsStore.getCloudProvider() },
            geminiClient = geminiClient,
            openAiClient = openAiClient
        )

        val result = dispatcher.askAboutNote("Study Notes", "Distributed systems", "Explain consensus")
        assertTrue("Expected fallback to gemini-3.5-flash-lite to succeed", result.isSuccess)
        assertEquals("Recovered via gemini-3.5-flash-lite fallback.", result.getOrThrow())
        assertEquals(0, openAiClient.askCalls.size)

        assertEquals(3, capturedRequests.size)
        assertTrue(capturedRequests[0].first.url.toString().contains("/models/gemini-3.8-flash:generateContent"))
        assertTrue(JSONObject(capturedRequests[0].second).has("tools"))
        assertTrue(capturedRequests[1].first.url.toString().contains("/models/gemini-3.8-flash:generateContent"))
        assertFalse(JSONObject(capturedRequests[1].second).has("tools"))
        assertTrue(capturedRequests[2].first.url.toString().contains("/models/gemini-3.5-flash-lite:generateContent"))
        assertFalse(JSONObject(capturedRequests[2].second).has("tools"))
    }

    @Test
    fun v288_cloudAiDispatcher_gemini429AllFallbacksExhausted_surfacesUpstreamQuotaMessage() = runTest {
        val prefs = InMemorySharedPreferences()
        val settingsStore = AppSettingsStore(prefs = prefs, buildConfigApiKeyFallback = "")
        settingsStore.setGeminiApiKey("dummy-gemini-test-16")
        settingsStore.setPreferredModel("gemini-3.8-flash")
        settingsStore.setWebSearchEnabled(true)

        val upstreamQuotaMsg = "Resource has been exhausted (e.g. check quota) for free tier."
        val capturedRequests = mutableListOf<Pair<Request, String>>()
        val stubHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val reqBody = readRequestBody(req)
                capturedRequests += req to reqBody
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(429)
                    .message("Too Many Requests")
                    .body(
                        """{"error":{"message":"$upstreamQuotaMsg"}}"""
                            .toResponseBody("application/json".toMediaType())
                    )
                    .build()
            }
            .build()

        val geminiClient = GeminiAssistantClient(
            apiKeyProvider = { settingsStore.getGeminiApiKey() },
            modelProvider = { settingsStore.getPreferredModel() },
            httpClient = stubHttpClient,
            webSearchEnabledProvider = { settingsStore.isWebSearchEnabled() }
        )
        val openAiClient = RecordingAiService("OPENAI")
        val dispatcher = CloudAiDispatcher(
            providerProvider = { settingsStore.getCloudProvider() },
            geminiClient = geminiClient,
            openAiClient = openAiClient
        )

        val result = dispatcher.askAboutNote("Study Notes", "Distributed systems", "Explain consensus")
        assertTrue("Expected failure when primary and all fallback models return 429", result.isFailure)
        val errorMessage = result.exceptionOrNull()?.message.orEmpty()
        assertTrue("Expected 429 code in error message, got: $errorMessage", errorMessage.contains("429"))
        assertTrue(
            "Expected upstream quota message to be surfaced, got: $errorMessage",
            errorMessage.contains(upstreamQuotaMsg)
        )
        assertEquals(0, openAiClient.askCalls.size)

        // Attempt order: gemini-3.8-flash (grounded), gemini-3.8-flash (non-grounded),
        // then FREE_TIER_FALLBACK_MODELS minus gemini-3.8-flash: 3.5-flash-lite, 3.6-flash, 2.5-flash
        val expectedModels = listOf(
            "gemini-3.8-flash",
            "gemini-3.8-flash",
            "gemini-3.5-flash-lite",
            "gemini-3.6-flash",
            "gemini-2.5-flash"
        )
        assertEquals(expectedModels.size, capturedRequests.size)
        expectedModels.forEachIndexed { idx, expectedModel ->
            assertTrue(
                "Attempt $idx expected model $expectedModel, got ${capturedRequests[idx].first.url}",
                capturedRequests[idx].first.url.toString().contains("/models/$expectedModel:generateContent")
            )
            val expectedTools = (idx == 0)
            assertEquals(
                "Attempt $idx tools flag mismatch",
                expectedTools,
                JSONObject(capturedRequests[idx].second).has("tools")
            )
        }
    }

    @Test
    fun v289_routingToGemini_conversationalGreetingWithWebSearchEnabled_makesSingleNonGroundedMinimalThinkingCall() = runTest {
        val prefs = InMemorySharedPreferences()
        val settingsStore = AppSettingsStore(prefs = prefs, buildConfigApiKeyFallback = "")
        settingsStore.setAiBackendMode(AiBackendMode.GEMINI_CLOUD)
        settingsStore.setCloudProvider(CloudAiProvider.GEMINI)
        settingsStore.setGeminiApiKey("dummy-gemini-test-17")
        settingsStore.setWebSearchEnabled(true)

        val capturedRequests = mutableListOf<Pair<Request, String>>()
        val stubHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val reqBody = readRequestBody(req)
                capturedRequests += req to reqBody
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(
                        """{"candidates":[{"content":{"parts":[{"text":"Hello! How can I help with your note?"}]}}]}"""
                            .toResponseBody("application/json".toMediaType())
                    )
                    .build()
            }
            .build()

        val geminiClient = GeminiAssistantClient(
            apiKeyProvider = { settingsStore.getGeminiApiKey() },
            modelProvider = { settingsStore.getPreferredModel() },
            httpClient = stubHttpClient,
            webSearchEnabledProvider = { settingsStore.isWebSearchEnabled() }
        )
        val openAiClient = RecordingAiService("OPENAI")
        val dispatcher = CloudAiDispatcher(
            providerProvider = { settingsStore.getCloudProvider() },
            geminiClient = geminiClient,
            openAiClient = openAiClient
        )
        val webSearch = RecordingWebSearchService { _, _ ->
            error("External WebSearchService must not be called for Gemini greeting")
        }
        val router = RoutingAiAssistantClient(
            localClient = RecordingAiService("LOCAL"),
            cloudClient = dispatcher,
            backendModeProvider = { settingsStore.getAiBackendMode() },
            isLocalModelInstalledProvider = { false },
            hasCloudApiKeyProvider = { settingsStore.settings.value.hasCloudConfig },
            webSearchService = webSearch,
            webSearchEnabledProvider = { settingsStore.isWebSearchEnabled() },
            usesNativeCloudWebSearchProvider = { settingsStore.getCloudProvider() == CloudAiProvider.GEMINI },
            currentDateProvider = { "Sunday, December 13, 2026" }
        )

        val result = router.askAboutNote("Quick Note", "Draft body", "hi")
        assertTrue("Expected greeting call to succeed", result.isSuccess)
        assertEquals("Hello! How can I help with your note?", result.getOrThrow())
        assertTrue(webSearch.queries.isEmpty())
        assertEquals(0, openAiClient.askCalls.size)

        assertEquals("Greeting must make exactly 1 HTTP call", 1, capturedRequests.size)
        val (req, body) = capturedRequests.single()
        assertTrue(
            "Expected default gemini-3.5-flash-lite endpoint, got ${req.url}",
            req.url.toString().contains("/models/gemini-3.5-flash-lite:generateContent")
        )
        val bodyJson = JSONObject(body)
        assertFalse("Conversational greeting must NOT include google_search tools", bodyJson.has("tools"))
        val thinkingLevel = bodyJson
            .getJSONObject("generationConfig")
            .getJSONObject("thinkingConfig")
            .getString("thinkingLevel")
        assertEquals("MINIMAL", thinkingLevel)
    }

    @Test
    fun v289_sequentialPrompts_whenPreferred38FlashIs429Throttled_secondPromptSkipsDirectlyTo35FlashLite() = runTest {
        val prefs = InMemorySharedPreferences()
        val settingsStore = AppSettingsStore(prefs = prefs, buildConfigApiKeyFallback = "")
        settingsStore.setAiBackendMode(AiBackendMode.GEMINI_CLOUD)
        settingsStore.setCloudProvider(CloudAiProvider.GEMINI)
        settingsStore.setGeminiApiKey("dummy-gemini-test-18")
        settingsStore.setPreferredModel("gemini-3.8-flash")
        settingsStore.setWebSearchEnabled(true)

        var fakeClockMs = 1_000_000L
        val capturedRequests = mutableListOf<Pair<Request, String>>()
        val stubHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val reqBody = readRequestBody(req)
                capturedRequests += req to reqBody
                val url = req.url.toString()

                if (url.contains("/models/gemini-3.8-flash:generateContent")) {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(429)
                        .message("Too Many Requests")
                        .body(
                            """{"error":{"message":"Quota exceeded for model gemini-3.8-flash."}}"""
                                .toResponseBody("application/json".toMediaType())
                        )
                        .build()
                } else if (url.contains("/models/gemini-3.5-flash-lite:generateContent")) {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(
                            """{"candidates":[{"content":{"parts":[{"text":"Answer from gemini-3.5-flash-lite."}]}}]}"""
                                .toResponseBody("application/json".toMediaType())
                        )
                        .build()
                } else {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(500)
                        .message("Unexpected Model")
                        .body("{}".toResponseBody("application/json".toMediaType()))
                        .build()
                }
            }
            .build()

        val geminiClient = GeminiAssistantClient(
            apiKeyProvider = { settingsStore.getGeminiApiKey() },
            modelProvider = { settingsStore.getPreferredModel() },
            httpClient = stubHttpClient,
            webSearchEnabledProvider = { settingsStore.isWebSearchEnabled() },
            clockMillisProvider = { fakeClockMs }
        )
        val openAiClient = RecordingAiService("OPENAI")
        val dispatcher = CloudAiDispatcher(
            providerProvider = { settingsStore.getCloudProvider() },
            geminiClient = geminiClient,
            openAiClient = openAiClient
        )
        val router = RoutingAiAssistantClient(
            localClient = RecordingAiService("LOCAL"),
            cloudClient = dispatcher,
            backendModeProvider = { settingsStore.getAiBackendMode() },
            isLocalModelInstalledProvider = { false },
            hasCloudApiKeyProvider = { settingsStore.settings.value.hasCloudConfig },
            webSearchService = RecordingWebSearchService { _, _ ->
                error("External WebSearchService must not be called for Gemini")
            },
            webSearchEnabledProvider = { settingsStore.isWebSearchEnabled() },
            usesNativeCloudWebSearchProvider = { settingsStore.getCloudProvider() == CloudAiProvider.GEMINI },
            currentDateProvider = { "Sunday, December 13, 2026" }
        )

        // Prompt 1: gemini-3.8-flash is 429-throttled -> falls back to gemini-3.5-flash-lite
        val firstRes = router.askAboutNote("Study Notes", "Distributed systems", "Explain Raft consensus")
        assertTrue("Prompt 1 should recover via gemini-3.5-flash-lite", firstRes.isSuccess)
        assertEquals("Answer from gemini-3.5-flash-lite.", firstRes.getOrThrow())
        assertTrue(
            "Prompt 1 should end on gemini-3.5-flash-lite",
            capturedRequests.last().first.url.toString().contains("/models/gemini-3.5-flash-lite:generateContent")
        )
        val requestsAfterPrompt1 = capturedRequests.size

        // Prompt 2 (5 seconds later, still within cooldown): goes straight to gemini-3.5-flash-lite in 1 HTTP call
        fakeClockMs += 5_000L
        val secondRes = router.askAboutNote("Study Notes", "Distributed systems", "Explain Paxos consensus")
        assertTrue("Prompt 2 should succeed via cached fallback model", secondRes.isSuccess)
        assertEquals("Answer from gemini-3.5-flash-lite.", secondRes.getOrThrow())
        assertEquals(0, openAiClient.askCalls.size)

        val prompt2Requests = capturedRequests.drop(requestsAfterPrompt1)
        assertEquals("Prompt 2 must make exactly 1 HTTP call", 1, prompt2Requests.size)
        val (prompt2Req, prompt2Body) = prompt2Requests.single()
        assertFalse(
            "Prompt 2 must make 0 wasted 429 calls to gemini-3.8-flash",
            prompt2Req.url.toString().contains("/models/gemini-3.8-flash:generateContent")
        )
        assertTrue(
            "Prompt 2 must go straight to gemini-3.5-flash-lite, got ${prompt2Req.url}",
            prompt2Req.url.toString().contains("/models/gemini-3.5-flash-lite:generateContent")
        )
        val prompt2Json = JSONObject(prompt2Body)
        assertFalse("Prompt 2 must skip cooled-down google_search grounding", prompt2Json.has("tools"))
        assertEquals(
            "MINIMAL",
            prompt2Json.getJSONObject("generationConfig").getJSONObject("thinkingConfig").getString("thinkingLevel")
        )
    }
}
