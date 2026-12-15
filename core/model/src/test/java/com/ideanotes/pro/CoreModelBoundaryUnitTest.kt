package com.ideanotes.pro

import com.ideanotes.pro.cloud.AiBackendMode
import com.ideanotes.pro.cloud.AppSettings
import com.ideanotes.pro.cloud.CloudAiProvider
import com.ideanotes.pro.cloud.DEFAULT_GEMINI_MODEL
import com.ideanotes.pro.extensions.CoreExtensionId
import com.ideanotes.pro.extensions.ExtensionPackCodec
import com.ideanotes.pro.ink.InkEngine
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.StrokeJsonCodec
import com.ideanotes.pro.ink.StylusHardwareAction
import com.ideanotes.pro.ink.StylusShortcutRouter
import com.ideanotes.pro.math.MathExpressionEvaluator
import com.ideanotes.pro.media.UrlValidator
import com.ideanotes.pro.ui.CanvasZoomHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM JUnit 4 unit tests verifying the :core:model module boundary executes
 * cleanly with zero Android SDK dependencies.
 */
class CoreModelBoundaryUnitTest {

    @Test
    fun inkEngine_addUndoRedo_maintainsStrokeHistoryAndFlags() {
        val engine = InkEngine()
        assertTrue(engine.strokes.isEmpty())
        assertFalse(engine.canUndo)
        assertFalse(engine.canRedo)

        val emptyStroke = InkStroke(colorArgb = 0xFF000000L, strokeWidth = 4f, points = emptyList())
        assertFalse(engine.addStroke(emptyStroke))

        val stroke1 = InkStroke(
            colorArgb = 0xFF112233L,
            strokeWidth = 5f,
            points = listOf(InkPoint(0f, 0f, 100L), InkPoint(10f, 15f, 120L))
        )
        val stroke2 = InkStroke(
            colorArgb = 0xFF445566L,
            strokeWidth = 8f,
            isHighlighter = true,
            points = listOf(InkPoint(20f, 20f, 200L), InkPoint(40f, 20f, 230L))
        )

        assertTrue(engine.addStroke(stroke1))
        assertTrue(engine.addStroke(stroke2))
        assertEquals(2, engine.strokes.size)
        assertTrue(engine.canUndo)
        assertFalse(engine.canRedo)

        assertTrue(engine.undo())
        assertEquals(listOf(stroke1), engine.strokes)
        assertTrue(engine.canUndo)
        assertTrue(engine.canRedo)

        assertTrue(engine.undo())
        assertTrue(engine.strokes.isEmpty())
        assertFalse(engine.canUndo)
        assertTrue(engine.canRedo)

        assertTrue(engine.redo())
        assertEquals(listOf(stroke1), engine.strokes)
        assertTrue(engine.redo())
        assertEquals(listOf(stroke1, stroke2), engine.strokes)
        assertFalse(engine.canRedo)

        // New stroke after undo clears redo history
        assertTrue(engine.undo())
        val stroke3 = InkStroke(
            colorArgb = 0xFF778899L,
            strokeWidth = 3f,
            points = listOf(InkPoint(5f, 5f, 300L))
        )
        assertTrue(engine.addStroke(stroke3))
        assertFalse(engine.canRedo)
        assertEquals(listOf(stroke1, stroke3), engine.strokes)
    }

    @Test
    fun strokeJsonCodec_roundTrip_preservesStrokesAndHandlesBlankInput() {
        val original = listOf(
            InkStroke(
                colorArgb = 0xFF1A1C1EL,
                strokeWidth = 6.5f,
                isHighlighter = false,
                isShape = false,
                isDrawing = true,
                points = listOf(
                    InkPoint(12.5f, 24.25f, 1000L, 0.75f),
                    InkPoint(30.0f, 45.5f, 1016L, 0.9f)
                )
            ),
            InkStroke(
                colorArgb = 0xFFFFD54FL,
                strokeWidth = 22f,
                isHighlighter = true,
                isShape = true,
                isDrawing = false,
                points = listOf(
                    InkPoint(100f, 50f, 2000L, 0.5f),
                    InkPoint(220f, 50f, 2050L, 0.6f)
                )
            )
        )

        val encoded = StrokeJsonCodec.encode(original)
        val decoded = StrokeJsonCodec.decode(encoded)

        assertEquals(original.size, decoded.size)
        for (i in original.indices) {
            assertEquals(original[i].colorArgb, decoded[i].colorArgb)
            assertEquals(original[i].strokeWidth, decoded[i].strokeWidth, 1e-4f)
            assertEquals(original[i].isHighlighter, decoded[i].isHighlighter)
            assertEquals(original[i].isShape, decoded[i].isShape)
            assertEquals(original[i].isDrawing, decoded[i].isDrawing)
            assertEquals(original[i].points.size, decoded[i].points.size)
            for (j in original[i].points.indices) {
                assertEquals(original[i].points[j].x, decoded[i].points[j].x, 1e-4f)
                assertEquals(original[i].points[j].y, decoded[i].points[j].y, 1e-4f)
                assertEquals(original[i].points[j].timestamp, decoded[i].points[j].timestamp)
                assertEquals(original[i].points[j].pressure, decoded[i].points[j].pressure, 1e-4f)
            }
        }

        assertTrue(StrokeJsonCodec.decode("").isEmpty())
        assertTrue(StrokeJsonCodec.decode("not-valid-json").isEmpty())
    }

    @Test
    fun stylusShortcutRouter_primarySecondaryAndTailKeys_mapToStylusActions() {
        assertEquals(
            StylusHardwareAction.TOGGLE_PEN_ERASER,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY,
                stylusProEnabled = true,
                isPagedMode = false,
                isTextInputFocused = true
            )
        )
        assertEquals(
            StylusHardwareAction.UNDO_STROKE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_SECONDARY,
                stylusProEnabled = true,
                isPagedMode = false
            )
        )
        assertEquals(
            StylusHardwareAction.UNDO_STROKE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TAIL,
                stylusProEnabled = true,
                isPagedMode = true
            )
        )
        assertNull(
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_PRIMARY,
                stylusProEnabled = false,
                isPagedMode = true
            )
        )
    }

    @Test
    fun stylusShortcutRouter_pageAndVolumeKeys_respectPagedModeAndTextFocus() {
        assertEquals(
            StylusHardwareAction.NEXT_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_DOWN,
                stylusProEnabled = true,
                isPagedMode = true,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.PREVIOUS_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_UP,
                stylusProEnabled = true,
                isPagedMode = true,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.NEXT_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_VOLUME_DOWN,
                stylusProEnabled = true,
                isPagedMode = true,
                isTextInputFocused = false
            )
        )
        assertEquals(
            StylusHardwareAction.PREVIOUS_PAGE,
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_VOLUME_UP,
                stylusProEnabled = true,
                isPagedMode = true,
                isTextInputFocused = false
            )
        )

        // Blocked when not in paged mode or when text input has focus
        assertNull(
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_DOWN,
                stylusProEnabled = true,
                isPagedMode = false,
                isTextInputFocused = false
            )
        )
        assertNull(
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_PAGE_UP,
                stylusProEnabled = true,
                isPagedMode = true,
                isTextInputFocused = true
            )
        )
        assertNull(
            StylusShortcutRouter.resolveAction(
                keyCode = StylusShortcutRouter.KEYCODE_STYLUS_BUTTON_TERTIARY,
                stylusProEnabled = true,
                isPagedMode = true
            )
        )
    }

    @Test
    fun canvasZoomHelper_clampZoom_enforcesBoundsAndNonFiniteFallback() {
        assertTrue(CanvasZoomHelper.MIN_ZOOM < CanvasZoomHelper.DEFAULT_ZOOM)
        assertTrue(CanvasZoomHelper.DEFAULT_ZOOM < CanvasZoomHelper.MAX_ZOOM)

        assertEquals(CanvasZoomHelper.MIN_ZOOM, CanvasZoomHelper.clampZoom(0.1f), 1e-6f)
        assertEquals(CanvasZoomHelper.MIN_ZOOM, CanvasZoomHelper.clampZoom(-5f), 1e-6f)
        assertEquals(CanvasZoomHelper.MAX_ZOOM, CanvasZoomHelper.clampZoom(10f), 1e-6f)
        assertEquals(1.75f, CanvasZoomHelper.clampZoom(1.75f), 1e-6f)
        assertEquals(CanvasZoomHelper.DEFAULT_ZOOM, CanvasZoomHelper.clampZoom(Float.NaN), 1e-6f)
        assertEquals(CanvasZoomHelper.DEFAULT_ZOOM, CanvasZoomHelper.clampZoom(Float.POSITIVE_INFINITY), 1e-6f)
        assertEquals(CanvasZoomHelper.DEFAULT_ZOOM, CanvasZoomHelper.clampZoom(Float.NEGATIVE_INFINITY), 1e-6f)
    }

    @Test
    fun canvasZoomHelper_coordinateTransformPinchScrollAndLabel_maintainInvariants() {
        val (docX, docY) = CanvasZoomHelper.screenToDoc(
            screenX = 100f,
            screenY = 200f,
            scrollX = 50f,
            scrollY = 100f,
            zoom = 2.0f
        )
        assertEquals(75f, docX, 1e-4f)
        assertEquals(150f, docY, 1e-4f)

        val zoomedInScroll = CanvasZoomHelper.computePinchScrollOffset(
            focusScreen = 200f,
            currentScroll = 100f,
            oldZoom = 1.0f,
            newZoom = 2.0f
        )
        assertEquals(400f, zoomedInScroll, 1e-4f)

        val nonNegativeScroll = CanvasZoomHelper.computePinchScrollOffset(
            focusScreen = 400f,
            currentScroll = 0f,
            oldZoom = 2.0f,
            newZoom = 0.5f
        )
        assertEquals(0f, nonNegativeScroll, 1e-4f)

        assertEquals("50%", CanvasZoomHelper.zoomPercentLabel(0.1f))
        assertEquals("150%", CanvasZoomHelper.zoomPercentLabel(1.5f))
        assertEquals("300%", CanvasZoomHelper.zoomPercentLabel(9.0f))
    }

    @Test
    fun mathExpressionEvaluator_arithmeticPrecedenceAndOcrNormalization_evaluateAccurately() {
        val precedence = MathExpressionEvaluator.evaluate("2 + 3 * 4").getOrThrow()
        assertEquals(14.0, precedence.numericValue, 1e-9)
        assertEquals("14", precedence.formattedResult)

        val grouped = MathExpressionEvaluator.evaluate("(2 + 3) * 4 - 6 / 2").getOrThrow()
        assertEquals(17.0, grouped.numericValue, 1e-9)
        assertEquals("17", grouped.formattedResult)

        val power = MathExpressionEvaluator.evaluate("2^3^2").getOrThrow()
        assertEquals(512.0, power.numericValue, 1e-9)
        assertEquals("512", power.formattedResult)

        val ocrOperators = MathExpressionEvaluator.evaluate("12 × 3 ÷ 4 =").getOrThrow()
        assertEquals(9.0, ocrOperators.numericValue, 1e-9)
        assertEquals("9", ocrOperators.formattedResult)

        val sqrtAndPower = MathExpressionEvaluator.evaluate("√144 + 5²").getOrThrow()
        assertEquals(37.0, sqrtAndPower.numericValue, 1e-9)
        assertEquals("37", sqrtAndPower.formattedResult)
    }

    @Test
    fun mathExpressionEvaluator_invalidInputsAndDomainErrors_returnFailure() {
        assertTrue(MathExpressionEvaluator.evaluate("").isFailure)
        assertTrue(MathExpressionEvaluator.evaluate("   = ").isFailure)
        assertTrue(MathExpressionEvaluator.evaluate("10 / 0").isFailure)
        assertTrue(MathExpressionEvaluator.evaluate("sqrt(-9)").isFailure)
        assertTrue(MathExpressionEvaluator.evaluate("(2 + 3").isFailure)
    }

    @Test
    fun urlValidator_validHttpsAndBareDomains_normalizeCleanly() {
        val httpsResult = UrlValidator.normalizeAndValidate(
            "https://Example.COM:443/docs/guide?tab=1#top"
        ).getOrThrow()
        assertEquals("https", httpsResult.scheme)
        assertEquals("example.com", httpsResult.host)
        assertEquals("https://example.com/docs/guide?tab=1#top", httpsResult.normalizedUrl)
        assertEquals("example.com/docs/guide", httpsResult.displayLabel)

        val bareResult = UrlValidator.normalizeAndValidate("www.ideanotes.dev/notes").getOrThrow()
        assertEquals("https", bareResult.scheme)
        assertEquals("https://www.ideanotes.dev/notes", bareResult.normalizedUrl)
        assertEquals("ideanotes.dev/notes", bareResult.displayLabel)

        val customLabeled = UrlValidator.normalizeAndValidate(
            rawInput = "https://ideanotes.dev/spec",
            customLabel = "  Spec Doc  "
        ).getOrThrow()
        assertEquals("Spec Doc", customLabeled.displayLabel)
    }

    @Test
    fun urlValidator_dangerousAndInvalidSchemes_areRejected() {
        assertFalse(UrlValidator.isValid("javascript:alert(1)"))
        assertTrue(UrlValidator.normalizeAndValidate("javascript:alert(1)").isFailure)
        assertTrue(UrlValidator.normalizeAndValidate("JAVASCRIPT:void(0)").isFailure)
        assertTrue(UrlValidator.normalizeAndValidate("file:///etc/passwd").isFailure)
        assertTrue(UrlValidator.normalizeAndValidate("data:text/html,<script>alert(1)</script>").isFailure)
        assertTrue(UrlValidator.normalizeAndValidate("ftp://example.com/archive.zip").isFailure)
        assertTrue(UrlValidator.normalizeAndValidate("https://user:pass@example.com").isFailure)
        assertTrue(UrlValidator.normalizeAndValidate("   ").isFailure)
    }

    @Test
    fun coreExtensionId_stylusProAndDefaultEnabledIds_coverAllSixCoreExtensions() {
        assertEquals("stylus_pro", CoreExtensionId.STYLUS_PRO.id)
        assertTrue(CoreExtensionId.STYLUS_PRO.defaultEnabled)
        assertEquals(CoreExtensionId.STYLUS_PRO, CoreExtensionId.fromId("stylus_pro"))
        assertNull(CoreExtensionId.fromId("nonexistent_extension"))

        val defaults = CoreExtensionId.defaultEnabledIds()
        assertEquals(6, defaults.size)
        assertEquals(
            setOf(
                "daily_notes",
                "pomodoro_timer",
                "flashcards_sm2",
                "templates_slash",
                "dataview_dashboard",
                "stylus_pro"
            ),
            defaults
        )
    }

    @Test
    fun appSettingsContract_defaultGeminiModelAndAppSettingsFlags_areConsistent() {
        assertEquals("gemini-3.5-flash-lite", DEFAULT_GEMINI_MODEL)

        val defaults = AppSettings()
        assertEquals("", defaults.geminiApiKey)
        assertEquals(DEFAULT_GEMINI_MODEL, defaults.preferredModel)
        assertEquals(AiBackendMode.GEMINI_CLOUD, defaults.aiBackendMode)
        assertEquals(CloudAiProvider.GEMINI, defaults.cloudProvider)
        assertTrue(defaults.webSearchEnabled)
        assertFalse(defaults.hasApiKey)
        assertFalse(defaults.hasCloudConfig)
        assertEquals(CloudAiProvider.GEMINI.defaultBaseUrl, defaults.effectiveCloudBaseUrl)

        val configured = defaults.copy(
            geminiApiKey = "test-api-key",
            cloudBaseUrl = "  https://custom.proxy.example/v1  "
        )
        assertTrue(configured.hasApiKey)
        assertTrue(configured.hasCloudConfig)
        assertEquals("https://custom.proxy.example/v1", configured.effectiveCloudBaseUrl)

        val ollamaNoKey = defaults.copy(
            geminiApiKey = "",
            cloudProvider = CloudAiProvider.CUSTOM_OPENAI
        )
        assertFalse(ollamaNoKey.hasApiKey)
        assertTrue(ollamaNoKey.hasCloudConfig)
        assertEquals(CloudAiProvider.CUSTOM_OPENAI.defaultBaseUrl, ollamaNoKey.effectiveCloudBaseUrl)
    }

    @Test
    fun appSettingsContract_aiBackendModeAndCloudAiProvider_resolveStoredNamesAndPresets() {
        assertEquals(AiBackendMode.LOCAL_ON_DEVICE, AiBackendMode.fromStoredName("LOCAL_ON_DEVICE"))
        assertEquals(AiBackendMode.GEMINI_CLOUD, AiBackendMode.fromStoredName("GEMINI_CLOUD"))
        assertEquals(AiBackendMode.GEMINI_CLOUD, AiBackendMode.fromStoredName(null))
        assertEquals(AiBackendMode.GEMINI_CLOUD, AiBackendMode.fromStoredName("UNKNOWN"))

        assertEquals(CloudAiProvider.GROQ, CloudAiProvider.fromStoredName("GROQ"))
        assertEquals(CloudAiProvider.CUSTOM_OPENAI, CloudAiProvider.fromStoredName("CUSTOM_OPENAI"))
        assertEquals(CloudAiProvider.GEMINI, CloudAiProvider.fromStoredName(null))
        assertEquals(CloudAiProvider.GEMINI, CloudAiProvider.fromStoredName("UNKNOWN"))

        assertEquals(DEFAULT_GEMINI_MODEL, CloudAiProvider.GEMINI.defaultModel)
        assertFalse(CloudAiProvider.GEMINI.isOpenAiCompatible)
        assertTrue(CloudAiProvider.CUSTOM_OPENAI.isOpenAiCompatible)
        assertFalse(CloudAiProvider.CUSTOM_OPENAI.requiresApiKey)

        for (provider in CloudAiProvider.entries) {
            assertTrue(provider.displayName.isNotBlank())
            assertTrue(provider.defaultBaseUrl.isNotBlank())
            assertTrue(provider.defaultModel.isNotBlank())
            assertTrue(provider.freeModels.isNotEmpty())
            assertNotNull(provider.freeModels.firstOrNull { it.id == provider.defaultModel })
        }
    }

    @Test
    fun extensionPackCodec_starterStudyPack_roundTripsCleanlyOnPureJvm() {
        val starter = ExtensionPackCodec.starterStudyPack()
        val encoded = ExtensionPackCodec.encodePack(starter)
        val decoded = ExtensionPackCodec.decodePack(encoded).getOrThrow()

        assertEquals(starter.id, decoded.id)
        assertEquals(starter.name, decoded.name)
        assertEquals(starter.templates.size, decoded.templates.size)
        assertEquals(starter.aiActions.size, decoded.aiActions.size)
    }
}
