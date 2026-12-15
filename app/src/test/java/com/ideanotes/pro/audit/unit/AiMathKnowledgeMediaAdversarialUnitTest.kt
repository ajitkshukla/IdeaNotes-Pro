package com.ideanotes.pro.audit.unit

import android.speech.SpeechRecognizer
import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.ai.GeminiAssistantClient
import com.ideanotes.pro.ai.GeminiPromptBuilder
import com.ideanotes.pro.ai.GeminiResponseParser
import com.ideanotes.pro.ai.LocalLlmCatalog
import com.ideanotes.pro.ai.LocalLlmDownloadState
import com.ideanotes.pro.ai.LocalLlmModelManager
import com.ideanotes.pro.ai.LocalLlmPromptFormatter
import com.ideanotes.pro.ai.LocalLlmSizeFormatter
import com.ideanotes.pro.ai.MissingApiKeyException
import com.ideanotes.pro.ai.NoAiBackendConfiguredException
import com.ideanotes.pro.ai.RoutingAiAssistantClient
import com.ideanotes.pro.cloud.AiBackendMode
import com.ideanotes.pro.cloud.AppSettings
import com.ideanotes.pro.cloud.AppSettingsProvider
import com.ideanotes.pro.cloud.AppSettingsStore
import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.knowledge.GraphEdge
import com.ideanotes.pro.knowledge.KnowledgeGraphEngine
import com.ideanotes.pro.markdown.MarkdownBlock
import com.ideanotes.pro.markdown.parseMarkdownBlocks
import com.ideanotes.pro.math.MathExpressionEvaluator
import com.ideanotes.pro.media.CropRect
import com.ideanotes.pro.media.ImageTransformHelper
import com.ideanotes.pro.media.UrlValidator
import com.ideanotes.pro.voice.VoiceDictationHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Independent adversarial unit-test audit covering AI, Math, Knowledge Graph,
 * Markdown, Media (Image Transform & URL Validator), and Voice modules.
 */
class AiMathKnowledgeMediaAdversarialUnitTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    // =========================================================================
    // 1. MathExpressionEvaluator
    // =========================================================================

    @Test
    fun math_operatorPrecedenceAndUnaryMinus_followsStandardAlgebraicRules() {
        assertEquals(14.0, MathExpressionEvaluator.evaluate("2 + 3 * 4").getOrThrow().numericValue, 1e-9)
        assertEquals(-9.0, MathExpressionEvaluator.evaluate("-3^2").getOrThrow().numericValue, 1e-9)
        assertEquals(9.0, MathExpressionEvaluator.evaluate("(-3)^2").getOrThrow().numericValue, 1e-9)
        assertEquals(512.0, MathExpressionEvaluator.evaluate("2^3^2").getOrThrow().numericValue, 1e-9)
        assertEquals(0.125, MathExpressionEvaluator.evaluate("2^-3").getOrThrow().numericValue, 1e-9)
        assertEquals(5.0, MathExpressionEvaluator.evaluate("--5").getOrThrow().numericValue, 1e-9)
        assertEquals(3.0, MathExpressionEvaluator.evaluate("((2 + 3) * (4 - 1)) / 5").getOrThrow().numericValue, 1e-9)
    }

    @Test
    fun math_trailingEqualsAndImplicitMultiplication_evaluatesAccurately() {
        assertEquals(14.0, MathExpressionEvaluator.evaluate("2(3+4) = ").getOrThrow().numericValue, 1e-9)
        assertEquals(45.0, MathExpressionEvaluator.evaluate("(2+3)(4+5)?").getOrThrow().numericValue, 1e-9)
        assertEquals(2.0 * Math.PI, MathExpressionEvaluator.evaluate("2pi").getOrThrow().numericValue, 1e-9)
        assertEquals(12.0, MathExpressionEvaluator.evaluate("3sqrt(16) =").getOrThrow().numericValue, 1e-9)
        assertEquals(24.0, MathExpressionEvaluator.evaluate("2x3X4 =").getOrThrow().numericValue, 1e-9)
        assertEquals(30.0, MathExpressionEvaluator.evaluate("200 * 15%").getOrThrow().numericValue, 1e-9)
        assertEquals(2.0, MathExpressionEvaluator.evaluate("17 % 5").getOrThrow().numericValue, 1e-9)
    }

    @Test
    fun math_unicodeMathSymbols_supportsOperatorsAndSuperscript() {
        assertEquals(7.0, MathExpressionEvaluator.evaluate("12 × 3 ÷ 4 − 2 =").getOrThrow().numericValue, 1e-9)
        assertEquals(17.0, MathExpressionEvaluator.evaluate("√144 + √(9 + 16)").getOrThrow().numericValue, 1e-9)
        assertEquals(2.0 * Math.PI, MathExpressionEvaluator.evaluate("2π").getOrThrow().numericValue, 1e-9)

        val squared = MathExpressionEvaluator.evaluate("5²")
        assertTrue(
            "Expected Unicode superscript '5²' to normalize to '5^2' and evaluate to 25, but got: ${squared.exceptionOrNull()?.message}",
            squared.isSuccess
        )
        assertEquals(25.0, squared.getOrThrow().numericValue, 1e-9)
    }

    @Test
    fun math_domainErrorsAndOverflow_returnFailureSafely() {
        val failingExpressions = listOf(
            "1 / 0",
            "10 % 0",
            "sqrt(-1)",
            "log(0)",
            "log(-10)",
            "ln(0)",
            "ln(-5)",
            "10^1000",
            "(-2)^0.5"
        )
        for (expr in failingExpressions) {
            val result = MathExpressionEvaluator.evaluate(expr)
            assertTrue("Expected failure for domain/overflow expression '$expr'", result.isFailure)
        }
    }

    @Test
    fun math_malformedAndInjectionInputs_returnFailureWithoutCrashing() {
        val invalidInputs = listOf(
            "",
            "   ",
            "=",
            "???",
            "++",
            "1..2",
            ".",
            "(((1)",
            "1 + 2)",
            "sqrt(4",
            "sqrt 4",
            "unknownFunc(2)",
            "1; DROP TABLE notes;--",
            "<script>alert(1)</script>"
        )
        for (input in invalidInputs) {
            val result = MathExpressionEvaluator.evaluate(input)
            assertTrue("Expected failure for malformed input '$input'", result.isFailure)
        }
    }

    @Test
    fun math_smallPositiveNonZeroResult_preservesScientificPrecision() {
        val micro = MathExpressionEvaluator.evaluate("1 / 10000000").getOrThrow()
        assertEquals(1e-7, micro.numericValue, 1e-12)

        val pico = MathExpressionEvaluator.evaluate("10^-13").getOrThrow()
        assertTrue(
            "Expected 10^-13 to preserve its non-zero value (~1e-13) instead of being zeroed out, got ${pico.numericValue} ('${pico.formattedResult}')",
            pico.numericValue > 0.0 && pico.formattedResult != "0"
        )
    }

    // =========================================================================
    // 2. KnowledgeGraphEngine
    // =========================================================================

    @Test
    fun knowledgeGraph_wikiLinks_handlesCaseInsensitivityDuplicatesAndSelfLinks() {
        val alpha = NoteEntity(id = 1L, title = "Alpha", body = "Links to [[Beta]] and [[Does Not Exist]]")
        val beta = NoteEntity(
            id = 2L,
            title = "Beta",
            body = "References [[alpha]], [[ALPHA]], [[  Alpha  ]], and self-link [[Beta]]"
        )

        val graph = KnowledgeGraphEngine.buildGraph(listOf(alpha, beta))

        assertEquals(2, graph.nodes.size)
        assertEquals(
            setOf(GraphEdge(1L, 2L), GraphEdge(2L, 1L)),
            graph.edges.toSet()
        )
        assertEquals(2, graph.nodes.first { it.noteId == 1L }.linkCount)
        assertEquals(2, graph.nodes.first { it.noteId == 2L }.linkCount)
        assertEquals(listOf(beta), graph.backlinks[1L])
        assertEquals(listOf(alpha), graph.backlinks[2L])
    }

    @Test
    fun knowledgeGraph_aliasedWikiLinks_resolvesTargetAndBuildsEdge() {
        val extracted = KnowledgeGraphEngine.extractWikiLinks("See [[Project Alpha|Alpha Overview]] for details.")
        assertEquals(
            "Expected aliased WikiLink [[Project Alpha|Alpha Overview]] to extract target 'Project Alpha'",
            listOf("Project Alpha"),
            extracted
        )

        val target = NoteEntity(id = 10L, title = "Project Alpha", body = "Spec")
        val source = NoteEntity(id = 11L, title = "Index", body = "Open [[Project Alpha|Alpha Overview]]")
        val graph = KnowledgeGraphEngine.buildGraph(listOf(target, source))

        assertEquals(listOf(GraphEdge(11L, 10L)), graph.edges)
        assertEquals(listOf(source), graph.backlinks[10L])
    }

    @Test
    fun knowledgeGraph_emptyAndNestedBrackets_doNotCrashOrEmitEmptyTargets() {
        assertTrue(KnowledgeGraphEngine.extractWikiLinks("[[]] [[   ]] [[\t]]").isEmpty())
        assertTrue(KnowledgeGraphEngine.extractWikiLinks("[[Unclosed link").isEmpty())
        assertTrue(KnowledgeGraphEngine.extractWikiLinks("[[Line1\nLine2]]").isEmpty())

        val nested = KnowledgeGraphEngine.extractWikiLinks("Text [[Outer [[Inner]]]] end")
        assertTrue("Nested brackets should not emit empty strings", nested.all { it.isNotBlank() })
        assertTrue("Nested brackets should safely extract inner target", "Inner" in nested)
    }

    @Test
    fun knowledgeGraph_cyclesAndOrphanNotes_computeDegreesAndBacklinksCorrectly() {
        val a = NoteEntity(id = 1L, title = "Node A", body = "-> [[Node B]]")
        val b = NoteEntity(id = 2L, title = "Node B", body = "-> [[Node C]]")
        val c = NoteEntity(id = 3L, title = "Node C", body = "-> [[Node A]]")
        val orphan = NoteEntity(id = 4L, title = "Orphan", body = "No links here")
        val blankTitle = NoteEntity(id = 5L, title = "   ", body = "Links to [[Node A]]")

        val graph = KnowledgeGraphEngine.buildGraph(listOf(a, b, c, orphan, blankTitle))

        assertEquals(5, graph.nodes.size)
        assertEquals(4, graph.edges.size)
        assertEquals(0, graph.nodes.first { it.noteId == 4L }.linkCount)
        assertEquals(emptyList<NoteEntity>(), graph.backlinks[4L])
        assertEquals("Untitled", graph.nodes.first { it.noteId == 5L }.title)
        assertEquals(setOf(3L, 5L), graph.backlinks[1L]?.map { it.id }?.toSet())
    }

    @Test
    fun knowledgeGraph_extractTagsAndWordCount_ignoresHeadingsAndCountsProperly() {
        val text = "# Heading\n## Subheading\nWork on #Kotlin, #kotlin, #idea-notes_2, ignore email#tag and #123."
        val tags = KnowledgeGraphEngine.extractTags(text)
        assertEquals(listOf("#kotlin", "#idea-notes_2"), tags)

        assertEquals(0 to 0, KnowledgeGraphEngine.countWordsAndChars(""))
        assertEquals(0 to 4, KnowledgeGraphEngine.countWordsAndChars(" \n\t "))
        assertEquals(3 to 15, KnowledgeGraphEngine.countWordsAndChars("  one   two\n3  "))
    }

    // =========================================================================
    // 3. MarkdownPreviewView (parseMarkdownBlocks)
    // =========================================================================

    @Test
    fun markdown_headingsChecklistsBulletsNumbered_parsesBlockTypesAccurately() {
        val md = """
            # Title
            ###### Deep Heading
            ####### Not A Heading
            - [ ] Unchecked item
            - [x] Checked lower
            * [X] Checked upper
            - Regular bullet
            • Unicode bullet
            1. First step
            2) Second step
        """.trimIndent()

        val blocks = parseMarkdownBlocks(md)

        assertEquals(
            listOf(
                MarkdownBlock.Heading(1, "Title"),
                MarkdownBlock.Heading(6, "Deep Heading"),
                MarkdownBlock.Paragraph("####### Not A Heading"),
                MarkdownBlock.Checklist(false, "Unchecked item"),
                MarkdownBlock.Checklist(true, "Checked lower"),
                MarkdownBlock.Checklist(true, "Checked upper"),
                MarkdownBlock.Bullet("Regular bullet"),
                MarkdownBlock.Bullet("Unicode bullet"),
                MarkdownBlock.Numbered(1, "First step"),
                MarkdownBlock.Numbered(2, "Second step")
            ),
            blocks
        )
    }

    @Test
    fun markdown_codeFences_handlesClosedUnclosedAndCrlfLineEndings() {
        val closed = "Intro\r\n```kotlin\r\n# not a heading\r\n- [ ] not a checklist\r\n```\r\nOutro"
        val closedBlocks = parseMarkdownBlocks(closed)
        assertEquals(
            listOf(
                MarkdownBlock.Paragraph("Intro"),
                MarkdownBlock.CodeBlock("# not a heading\n- [ ] not a checklist"),
                MarkdownBlock.Paragraph("Outro")
            ),
            closedBlocks
        )

        val unclosed = "```\nval x = 42\nval y = 99"
        val unclosedBlocks = parseMarkdownBlocks(unclosed)
        assertEquals(
            listOf(MarkdownBlock.CodeBlock("val x = 42\nval y = 99")),
            unclosedBlocks
        )
    }

    @Test
    fun markdown_xssAndUnclosedFormattingMarkers_preservesPlainTextSafely() {
        assertTrue(parseMarkdownBlocks("   \r\n\t  ").isEmpty())

        val adversarial = """
            <script>alert('xss')</script>
            <img src=x onerror=alert(1)>
            **unclosed bold and *unclosed italic and `unclosed code
        """.trimIndent()

        val blocks = parseMarkdownBlocks(adversarial)
        assertEquals(1, blocks.size)
        val paragraph = blocks.first() as MarkdownBlock.Paragraph
        assertTrue(paragraph.text.contains("<script>alert('xss')</script>"))
        assertTrue(paragraph.text.contains("**unclosed bold"))
    }

    @Test
    fun markdown_pipeTable_preservesAllRowsWithoutDroppingContent() {
        val tableMd = """
            | Metric | Value |
            | --- | --- |
            | Latency | 12ms |
        """.trimIndent()

        val blocks = parseMarkdownBlocks(tableMd)
        assertTrue("Table markdown should produce at least one rendered block", blocks.isNotEmpty())
        val rendered = blocks.joinToString("\n") { block ->
            when (block) {
                is MarkdownBlock.Paragraph -> block.text
                is MarkdownBlock.CodeBlock -> block.code
                is MarkdownBlock.Heading -> block.text
                is MarkdownBlock.Bullet -> block.text
                is MarkdownBlock.Numbered -> block.text
                is MarkdownBlock.Checklist -> block.text
            }
        }
        assertTrue(rendered.contains("Metric"))
        assertTrue(rendered.contains("Latency"))
        assertTrue(rendered.contains("12ms"))
    }

    // =========================================================================
    // 4. ImageTransformHelper & CropRect
    // =========================================================================

    @Test
    fun imageTransform_cropRectNormalized_clampsOutOfBoundsAndSwapsInvertedEdges() {
        val outOfBounds = CropRect(-0.5f, -0.25f, 1.8f, 2.5f).normalized()
        assertEquals(CropRect.FULL, outOfBounds)
        assertTrue(outOfBounds.isFullImage())

        val inverted = CropRect(left = 0.8f, top = 0.9f, right = 0.2f, bottom = 0.1f).normalized()
        assertEquals(0.2f, inverted.left, 1e-5f)
        assertEquals(0.1f, inverted.top, 1e-5f)
        assertEquals(0.8f, inverted.right, 1e-5f)
        assertEquals(0.9f, inverted.bottom, 1e-5f)
        assertFalse(inverted.isFullImage())

        val nonFinite = CropRect(Float.NaN, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY, Float.NaN).normalized()
        assertEquals(CropRect.FULL, nonFinite)
    }

    @Test
    fun imageTransform_cropRectNormalized_enforcesMinSpanOnZeroAreaAndEdgeCrops() {
        val centerZero = CropRect(0.5f, 0.5f, 0.5f, 0.5f).normalized()
        assertTrue(centerZero.width >= CropRect.MIN_CROP_SPAN - 1e-5f)
        assertTrue(centerZero.height >= CropRect.MIN_CROP_SPAN - 1e-5f)

        val bottomRightZero = CropRect(1f, 1f, 1f, 1f).normalized()
        assertEquals(0.85f, bottomRightZero.left, 1e-5f)
        assertEquals(0.85f, bottomRightZero.top, 1e-5f)
        assertEquals(1f, bottomRightZero.right, 1e-5f)
        assertEquals(1f, bottomRightZero.bottom, 1e-5f)

        val topLeftZero = CropRect(0f, 0f, 0f, 0f).normalized()
        assertEquals(0f, topLeftZero.left, 1e-5f)
        assertEquals(0f, topLeftZero.top, 1e-5f)
        assertEquals(0.15f, topLeftZero.right, 1e-5f)
        assertEquals(0.15f, topLeftZero.bottom, 1e-5f)
    }

    @Test
    fun imageTransform_clampPositionAndSizeDp_handlesExtremesInvertedBoundsAndNonFinite() {
        assertEquals(0f to 0f, ImageTransformHelper.clampPosition(-50f, -20f, 800f))
        assertEquals(800f to 1200f, ImageTransformHelper.clampPosition(1500f, 1200f, 800f))
        assertEquals(0f to 0f, ImageTransformHelper.clampPosition(100f, -5f, -100f))
        assertEquals(0f to 0f, ImageTransformHelper.clampPosition(Float.NaN, Float.POSITIVE_INFINITY, Float.NaN))

        assertEquals(
            ImageTransformHelper.DEFAULT_MIN_WIDTH_DP to ImageTransformHelper.DEFAULT_MIN_HEIGHT_DP,
            ImageTransformHelper.clampSizeDp(10f, 5f)
        )
        assertEquals(
            ImageTransformHelper.DEFAULT_MAX_WIDTH_DP to ImageTransformHelper.DEFAULT_MAX_HEIGHT_DP,
            ImageTransformHelper.clampSizeDp(5000f, 5000f)
        )
        // Inverted min > max should swap safely
        assertEquals(200f to 150f, ImageTransformHelper.clampSizeDp(250f, 150f, minW = 200f, maxW = 100f, minH = 300f, maxH = 100f))
        // Non-finite inputs fall back to default 320x240 clamped
        assertEquals(320f to 240f, ImageTransformHelper.clampSizeDp(Float.NaN, Float.POSITIVE_INFINITY))
    }

    // =========================================================================
    // 5. UrlValidator
    // =========================================================================

    @Test
    fun urlValidator_validHttpHttpsAndMissingScheme_normalizesCorrectly() {
        val httpDefaultPort = UrlValidator.normalizeAndValidate("http://EXAMPLE.COM:80/docs").getOrThrow()
        assertEquals("http://example.com/docs", httpDefaultPort.normalizedUrl)
        assertEquals("http", httpDefaultPort.scheme)
        assertEquals("example.com", httpDefaultPort.host)

        val httpsDefaultPort = UrlValidator.normalizeAndValidate("https://www.example.com:443/guide/").getOrThrow()
        assertEquals("https://www.example.com/guide/", httpsDefaultPort.normalizedUrl)
        assertEquals("example.com/guide", httpsDefaultPort.displayLabel)

        val missingScheme = UrlValidator.normalizeAndValidate("ideanotes.app/roadmap", customLabel = "Roadmap").getOrThrow()
        assertEquals("https://ideanotes.app/roadmap", missingScheme.normalizedUrl)
        assertEquals("Roadmap", missingScheme.displayLabel)

        val longLabel = UrlValidator.extractDisplayLabel("https://example.com/" + "a".repeat(80))
        assertEquals(48, longLabel.length)
        assertTrue(longLabel.endsWith("…"))
    }

    @Test
    fun urlValidator_dangerousAndMalformedSchemes_areRejected() {
        val rejectedUrls = listOf(
            "",
            "   ",
            "javascript:alert(1)",
            "JAVASCRIPT:void(0)",
            "file:///etc/passwd",
            "data:text/html,<script>alert(1)</script>",
            "vbscript:msgbox(1)",
            "ftp://files.example.com/archive.zip",
            "mailto:user@example.com",
            "https://example.com/has space",
            "https://example.com/line\nbreak",
            "https://user:secret@example.com/private",
            "http://",
            "://missing-scheme.com"
        )
        for (url in rejectedUrls) {
            assertFalse("Expected URL '$url' to be rejected", UrlValidator.isValid(url))
        }
    }

    @Test
    fun urlValidator_localhostIpv4Ipv6AndPunycode_validatesHostRules() {
        assertTrue(UrlValidator.isValid("http://localhost:3000/api"))
        assertTrue(UrlValidator.isValid("localhost:8080/health"))
        assertTrue(UrlValidator.isValid("http://127.0.0.1:8080"))
        assertTrue(UrlValidator.isValid("http://[::1]:8080/test"))
        assertTrue(UrlValidator.isValid("https://xn--mnchen-3ya.de/info"))

        assertFalse(UrlValidator.isValid("http://999.0.0.1"))
        assertFalse(UrlValidator.isValid("https://intranet"))
        val oversizedHost = "https://" + ("a".repeat(60) + ".").repeat(5) + "com"
        assertFalse("Host exceeding 253 chars must be rejected", UrlValidator.isValid(oversizedHost))
    }

    @Test
    fun urlValidator_percentEncodedPathAndQuery_doesNotDoubleEncode() {
        val raw = "https://example.com/hello%20world?q=a%26b#sec%201"
        val normalized = UrlValidator.normalizeAndValidate(raw).getOrThrow().normalizedUrl
        assertFalse(
            "Percent-encoded sequences must not be double-encoded into %25XX, got: $normalized",
            normalized.contains("%25")
        )
        assertEquals(raw, normalized)
    }

    // =========================================================================
    // 6. VoiceDictationHelper
    // =========================================================================

    @Test
    fun voiceDictation_selectBestTranscript_handlesConfidenceScoresBlanksAndNan() {
        assertNull(VoiceDictationHelper.selectBestTranscript(null))
        assertNull(VoiceDictationHelper.selectBestTranscript(emptyList()))
        assertNull(VoiceDictationHelper.selectBestTranscript(listOf("   ", "\t")))

        // Picks highest confidence among non-blank candidates
        assertEquals(
            "quarterly review",
            VoiceDictationHelper.selectBestTranscript(
                candidates = listOf("quarterly revue", "  quarterly review  ", "   "),
                confidenceScores = floatArrayOf(0.62f, 0.94f, 0.99f)
            )
        )

        // Mismatched scores array falls back to first non-blank candidate
        assertEquals(
            "first valid",
            VoiceDictationHelper.selectBestTranscript(
                candidates = listOf("  ", " first valid ", "second"),
                confidenceScores = floatArrayOf(0.1f)
            )
        )

        // NaN confidence on candidate 0 must NOT beat a valid high-confidence candidate 1
        val nanPick = VoiceDictationHelper.selectBestTranscript(
            candidates = listOf("garbled", "clear transcript"),
            confidenceScores = floatArrayOf(Float.NaN, 0.92f)
        )
        assertEquals(
            "Candidate with Float.NaN confidence must not beat a candidate with 0.92f confidence",
            "clear transcript",
            nanPick
        )
    }

    @Test
    fun voiceDictation_shouldAutoRestartDictation_classifiesTransientVsFatalErrors() {
        val restartable = listOf(
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_CLIENT,
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY
        )
        for (code in restartable) {
            assertTrue("Expected error $code to auto-restart", VoiceDictationHelper.shouldAutoRestartDictation(code))
        }

        val fatal = listOf(
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
            SpeechRecognizer.ERROR_AUDIO,
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
            SpeechRecognizer.ERROR_SERVER,
            -1
        )
        for (code in fatal) {
            assertFalse("Expected error $code NOT to auto-restart", VoiceDictationHelper.shouldAutoRestartDictation(code))
        }
    }

    // =========================================================================
    // 7. AI Modules (GeminiAssistantClient, LocalLlmAssistantClient, LocalLlmManager)
    // =========================================================================

    @Test
    fun gemini_promptBuilderAndResponseParser_handlesValidBlockedMalformedAndErrorResponses() = runTest {
        val payloadJson = GeminiPromptBuilder.buildRequestPayloadJson(
            noteTitle = "   ",
            noteBody = "Quote \"test\" \\ newline\nend",
            userPrompt = "Summarize"
        )
        val parsedPayload = JSONObject(payloadJson)
        val promptText = parsedPayload
            .getJSONArray("contents")
            .getJSONObject(0)
            .getJSONArray("parts")
            .getJSONObject(0)
            .getString("text")
        assertTrue(promptText.contains("Note Title: (Untitled)"))
        assertTrue(promptText.contains("Quote \"test\" \\ newline"))

        val multiPartJson = """
            {
              "candidates": [{
                "content": {
                  "parts": [
                    { "text": "  Part one  " },
                    { "text": "   " },
                    { "text": "Part two" }
                  ]
                },
                "finishReason": "STOP"
              }]
            }
        """.trimIndent()
        assertEquals(
            "Part one\nPart two",
            GeminiResponseParser.parseGenerateContentResponse(multiPartJson).getOrThrow()
        )

        assertTrue(GeminiResponseParser.parseGenerateContentResponse("").isFailure)
        assertTrue(GeminiResponseParser.parseGenerateContentResponse("{broken json").isFailure)

        val blocked = GeminiResponseParser.parseGenerateContentResponse(
            """{"promptFeedback":{"blockReason":"SAFETY"}}"""
        )
        assertTrue(blocked.isFailure)
        assertTrue(blocked.exceptionOrNull()?.message?.contains("SAFETY") == true)

        val maxTokensEmpty = GeminiResponseParser.parseGenerateContentResponse(
            """{"candidates":[{"content":{"parts":[]},"finishReason":"MAX_TOKENS"}]}"""
        )
        assertTrue(maxTokensEmpty.isFailure)
        assertTrue(maxTokensEmpty.exceptionOrNull()?.message?.contains("MAX_TOKENS") == true)

        assertTrue(GeminiResponseParser.parseApiErrorMessage(401, "{}").contains("API key", ignoreCase = true))
        assertTrue(GeminiResponseParser.parseApiErrorMessage(429, "{}").contains("rate limit", ignoreCase = true))
        assertTrue(
            GeminiResponseParser.parseApiErrorMessage(500, "<html>Bad Gateway</html>")
                .contains("500")
        )

        val clientWithBlankKey = GeminiAssistantClient(apiKeyProvider = { "   " })
        val missingKeyResult = clientWithBlankKey.askAboutNote("T", "B", "Q")
        assertTrue(missingKeyResult.isFailure)
        assertTrue(missingKeyResult.exceptionOrNull() is MissingApiKeyException)
    }

    @Test
    fun localLlm_promptFormatter_truncatesOversizedNotesAndSanitizesChatterAndFences() {
        assertEquals(2400, LocalLlmPromptFormatter.maxBodyCharsForContext(1280))
        assertEquals(4500, LocalLlmPromptFormatter.maxBodyCharsForContext(2048))
        assertEquals(8000, LocalLlmPromptFormatter.maxBodyCharsForContext(4096))

        val hugeBody = "x".repeat(5000)
        val compactPrompt = LocalLlmPromptFormatter.buildCompactPrompt(
            noteTitle = "A".repeat(300),
            noteBody = hugeBody,
            userPrompt = "   ",
            contextTokens = 1280
        )
        assertTrue(compactPrompt.contains(LocalLlmPromptFormatter.TRUNCATION_SUFFIX))
        assertTrue(compactPrompt.contains("Request: Summarize this note."))
        assertFalse(compactPrompt.contains("A".repeat(141)))

        val tablePrompt = LocalLlmPromptFormatter.buildHandwritingPolishPrompt("| a | b |", isMarkdownTable = true)
        assertTrue(tablePrompt.contains("Markdown table"))

        assertEquals("", LocalLlmPromptFormatter.sanitizePolishedOutput("   "))
        assertEquals(
            "- Buy milk\n- Call Alex",
            LocalLlmPromptFormatter.sanitizePolishedOutput(
                "Here is the cleaned text:\n```markdown\n- Buy milk\n- Call Alex\n```"
            )
        )
        assertEquals(
            "| Col1 | Col2 |",
            LocalLlmPromptFormatter.sanitizePolishedOutput(
                "```\nPolished Markdown table: | Col1 | Col2 |\n```"
            )
        )
        assertEquals(
            "Single line",
            LocalLlmPromptFormatter.sanitizePolishedOutput("```Single line```")
        )
    }

    @Test
    fun routingAiClient_routesAndFallsBackAcrossLocalAndCloudModes() = runTest {
        var localCalls = 0
        var cloudCalls = 0

        val fakeLocal = object : AiAssistantService {
            override suspend fun askAboutNote(noteTitle: String, noteBody: String, userPrompt: String): Result<String> {
                localCalls++
                return Result.success("local-answer")
            }
        }
        val fakeCloud = object : AiAssistantService {
            override suspend fun askAboutNote(noteTitle: String, noteBody: String, userPrompt: String): Result<String> {
                cloudCalls++
                return Result.success("cloud-answer")
            }
        }

        // Neither backend configured -> NoAiBackendConfiguredException
        val noneRouter = RoutingAiAssistantClient(
            localClient = fakeLocal,
            cloudClient = fakeCloud,
            backendModeProvider = { AiBackendMode.LOCAL_ON_DEVICE },
            isLocalModelInstalledProvider = { false },
            hasCloudApiKeyProvider = { false }
        )
        val noneResult = noneRouter.askAboutNote("T", "B", "Q")
        assertTrue(noneResult.isFailure)
        assertTrue(noneResult.exceptionOrNull() is NoAiBackendConfiguredException)

        // Blank polishHandwriting short-circuits without calling any backend
        assertEquals("", noneRouter.polishHandwriting("   ").getOrThrow())
        assertEquals(0, localCalls)
        assertEquals(0, cloudCalls)

        // LOCAL_ON_DEVICE without local model falls back to cloud when API key exists
        val localToCloudRouter = RoutingAiAssistantClient(
            localClient = fakeLocal,
            cloudClient = fakeCloud,
            backendModeProvider = { AiBackendMode.LOCAL_ON_DEVICE },
            isLocalModelInstalledProvider = { false },
            hasCloudApiKeyProvider = { true }
        )
        assertEquals("cloud-answer", localToCloudRouter.askAboutNote("T", "B", "Q").getOrThrow())
        assertEquals(1, cloudCalls)

        // GEMINI_CLOUD without API key must fail explicitly with MissingApiKeyException (no silent local fallback)
        val cloudWithoutKeyRouter = RoutingAiAssistantClient(
            localClient = fakeLocal,
            cloudClient = fakeCloud,
            backendModeProvider = { AiBackendMode.GEMINI_CLOUD },
            isLocalModelInstalledProvider = { true },
            hasCloudApiKeyProvider = { false },
            cloudProviderNameProvider = { "Google Gemini" }
        )
        val missingKeyResult = cloudWithoutKeyRouter.askAboutNote("T", "B", "Q")
        assertTrue(
            "When GEMINI_CLOUD has no API key configured, router must fail with MissingApiKeyException instead of silently falling back to localClient",
            missingKeyResult.isFailure
        )
        assertTrue(missingKeyResult.exceptionOrNull() is MissingApiKeyException)
        assertEquals(0, localCalls)
    }

    @Test
    fun localLlmManager_catalogIntegrityFormattingAndModelFileLifecycle() = runTest {
        // Catalog integrity checks
        val models = LocalLlmCatalog.MODELS
        assertTrue(models.isNotEmpty())
        assertEquals(models.size, models.map { it.id }.toSet().size)
        assertEquals(models.size, models.map { it.filename }.toSet().size)
        for (spec in models) {
            assertTrue("Filename ${spec.filename} must end with .task", spec.filename.endsWith(".task"))
            assertTrue("Expected positive size for ${spec.id}", spec.expectedSizeBytes > 0L)
            assertTrue("Expected context >= 1280 for ${spec.id}", spec.contextTokens >= 1280)
            val validated = UrlValidator.normalizeAndValidate(spec.downloadUrl)
            assertTrue("Catalog URL for ${spec.id} must be valid HTTPS", validated.isSuccess)
            assertEquals("https", validated.getOrThrow().scheme)
        }
        assertEquals(0L, LocalLlmCatalog.customImportedSpec(-500L).expectedSizeBytes)
        assertNull(LocalLlmCatalog.findById("nonexistent_model"))

        // Size & progress formatter edge cases
        assertEquals("0 MB", LocalLlmSizeFormatter.formatCompactSize(0L))
        assertEquals("0 MB", LocalLlmSizeFormatter.formatCompactSize(-1024L))
        assertEquals("1 MB", LocalLlmSizeFormatter.formatCompactSize(1L))
        assertEquals("1.52 GB", LocalLlmSizeFormatter.formatCompactSize(1556L * 1024L * 1024L))
        val overProgress = LocalLlmDownloadState.Downloading("m", bytesDownloaded = 200L, totalBytes = 100L)
        assertEquals(1f, overProgress.progressFloat, 1e-6f)
        assertEquals(100, overProgress.progressPercent)
        val zeroTotal = LocalLlmDownloadState.Downloading("m", bytesDownloaded = 50L, totalBytes = 0L)
        assertEquals(0f, zeroTotal.progressFloat, 1e-6f)

        // Model file lifecycle with temp directory & fake settings
        val modelsDir = tempFolder.newFolder("local_models")
        val fakeSettings = FakeAppSettingsProvider()
        val manager = LocalLlmModelManager(modelsDir = modelsDir, settingsStore = fakeSettings)

        assertFalse(manager.hasAnyInstalledModel())
        assertNull(manager.getActiveModelDescriptor())
        assertFalse(manager.setActiveModel(LocalLlmCatalog.QWEN25_05B_ID))

        // Zero-byte corrupt model file must NOT be treated as installed
        val qwenSpec = LocalLlmCatalog.findById(LocalLlmCatalog.QWEN25_05B_ID)!!
        val qwenFile = File(modelsDir, qwenSpec.filename)
        qwenFile.writeBytes(ByteArray(0))
        manager.refreshInstalledModels()
        assertFalse(manager.isModelInstalled(qwenSpec.id))
        assertFalse(manager.hasAnyInstalledModel())

        // Non-empty model file is detected and auto-activated
        qwenFile.writeBytes(byteArrayOf(1, 2, 3, 4))
        manager.refreshInstalledModels()
        assertTrue(manager.isModelInstalled(qwenSpec.id))
        assertTrue(manager.hasAnyInstalledModel())
        val descriptor = manager.getActiveModelDescriptor()
        assertNotNull(descriptor)
        assertEquals(qwenSpec.id, descriptor?.modelId)
        assertEquals(qwenSpec.contextTokens, descriptor?.contextTokens)

        // Delete cleans up both .task and .task.part and clears active model
        val partFile = File(modelsDir, "${qwenSpec.filename}.part").apply { writeBytes(byteArrayOf(9)) }
        assertTrue(manager.deleteModel(qwenSpec.id))
        assertFalse(qwenFile.exists())
        assertFalse(partFile.exists())
        assertNull(manager.activeModelId.value)

        // Unknown model download fails with IllegalArgumentException
        val unknownDownload = manager.downloadModel("not_a_real_model")
        assertTrue(unknownDownload.isFailure)
        assertTrue(unknownDownload.exceptionOrNull() is IllegalArgumentException)
    }

    private class FakeAppSettingsProvider : AppSettingsProvider {
        private var apiKey: String = ""
        private var preferredModel: String = AppSettingsStore.DEFAULT_GEMINI_MODEL
        private var backendMode: AiBackendMode = AiBackendMode.LOCAL_ON_DEVICE
        private var activeLocalModelId: String? = null
        private val _settings = MutableStateFlow(AppSettings())
        override val settings: StateFlow<AppSettings> = _settings.asStateFlow()

        override fun getGeminiApiKey(): String = apiKey
        override fun setGeminiApiKey(apiKey: String) { this.apiKey = apiKey }
        override fun getPreferredModel(): String = preferredModel
        override fun setPreferredModel(model: String) { this.preferredModel = model }
        override fun getAiBackendMode(): AiBackendMode = backendMode
        override fun setAiBackendMode(mode: AiBackendMode) { this.backendMode = mode }
        override fun getActiveLocalModelId(): String? = activeLocalModelId
        override fun setActiveLocalModelId(modelId: String?) { this.activeLocalModelId = modelId }
        override fun recordBackup(uri: String?, timestampMillis: Long) = Unit
    }
}
