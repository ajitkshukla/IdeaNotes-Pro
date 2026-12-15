package com.ideanotes.pro

import android.app.Activity
import android.content.Context
import android.speech.SpeechRecognizer
import com.ideanotes.pro.media.AudioNoteRecorder
import com.ideanotes.pro.media.CropRect
import com.ideanotes.pro.media.ImageTransformHelper
import com.ideanotes.pro.voice.ContinuousDictationController
import com.ideanotes.pro.voice.VoiceDictationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatureCanvasObjectsModuleFeatureTest {

    @Test
    fun cropRect_fullImageAndDimensionProperties_matchContract() {
        val full = CropRect.FULL
        assertEquals(0f, full.left, 1e-5f)
        assertEquals(0f, full.top, 1e-5f)
        assertEquals(1f, full.right, 1e-5f)
        assertEquals(1f, full.bottom, 1e-5f)
        assertEquals(1f, full.width, 1e-5f)
        assertEquals(1f, full.height, 1e-5f)
        assertTrue(full.isFullImage())

        val partial = CropRect(0.1f, 0.2f, 0.7f, 0.8f)
        assertEquals(0.6f, partial.width, 1e-5f)
        assertEquals(0.6f, partial.height, 1e-5f)
        assertFalse(partial.isFullImage())

        val inverted = CropRect(0.8f, 0.9f, 0.2f, 0.3f)
        assertEquals(0f, inverted.width, 1e-5f)
        assertEquals(0f, inverted.height, 1e-5f)
    }

    @Test
    fun cropRect_normalized_clampsSwapsEnforcesMinSpanAndHandlesNonFinite() {
        val clamped = CropRect(-0.5f, -1.0f, 1.4f, 2.0f).normalized()
        assertEquals(CropRect.FULL, clamped)

        val swapped = CropRect(0.8f, 0.9f, 0.2f, 0.3f).normalized()
        assertEquals(0.2f, swapped.left, 1e-5f)
        assertEquals(0.3f, swapped.top, 1e-5f)
        assertEquals(0.8f, swapped.right, 1e-5f)
        assertEquals(0.9f, swapped.bottom, 1e-5f)

        val tinyCenter = CropRect(0.5f, 0.5f, 0.52f, 0.52f).normalized()
        assertTrue(tinyCenter.width >= CropRect.MIN_CROP_SPAN - 1e-5f)
        assertTrue(tinyCenter.height >= CropRect.MIN_CROP_SPAN - 1e-5f)

        val tinyEdge = CropRect(0.96f, 0.97f, 0.99f, 1.0f).normalized()
        assertEquals(1f, tinyEdge.right, 1e-5f)
        assertEquals(1f, tinyEdge.bottom, 1e-5f)
        assertTrue(tinyEdge.left <= 1f - CropRect.MIN_CROP_SPAN + 1e-5f)
        assertTrue(tinyEdge.top <= 1f - CropRect.MIN_CROP_SPAN + 1e-5f)

        val sanitized = CropRect(
            left = Float.NaN,
            top = Float.NEGATIVE_INFINITY,
            right = Float.POSITIVE_INFINITY,
            bottom = Float.NaN
        ).normalized(Float.NaN)
        assertTrue(sanitized.left in 0f..1f && sanitized.right in 0f..1f)
        assertTrue(sanitized.top in 0f..1f && sanitized.bottom in 0f..1f)
        assertTrue(sanitized.width >= CropRect.MIN_CROP_SPAN - 1e-5f)
        assertTrue(sanitized.height >= CropRect.MIN_CROP_SPAN - 1e-5f)
    }

    @Test
    fun imageTransformHelper_clampPosition_clampsXAndAllowsVerticalScroll() {
        val inBounds = ImageTransformHelper.clampPosition(120f, 240f, maxWidthPx = 500f)
        assertEquals(120f, inBounds.first, 1e-5f)
        assertEquals(240f, inBounds.second, 1e-5f)

        val negative = ImageTransformHelper.clampPosition(-25f, -40f, maxWidthPx = 500f)
        assertEquals(0f, negative.first, 1e-5f)
        assertEquals(0f, negative.second, 1e-5f)

        val overflowX = ImageTransformHelper.clampPosition(900f, 1400f, maxWidthPx = 500f)
        assertEquals(500f, overflowX.first, 1e-5f)
        assertEquals(1400f, overflowX.second, 1e-5f)

        val nonFinite = ImageTransformHelper.clampPosition(Float.NaN, Float.POSITIVE_INFINITY, Float.NaN)
        assertEquals(0f, nonFinite.first, 1e-5f)
        assertEquals(0f, nonFinite.second, 1e-5f)
    }

    @Test
    fun imageTransformHelper_clampSizeDp_enforcesDefaultsCustomBoundsAndFallback() {
        val minClamped = ImageTransformHelper.clampSizeDp(20f, 10f)
        assertEquals(ImageTransformHelper.DEFAULT_MIN_WIDTH_DP, minClamped.first, 1e-5f)
        assertEquals(ImageTransformHelper.DEFAULT_MIN_HEIGHT_DP, minClamped.second, 1e-5f)

        val maxClamped = ImageTransformHelper.clampSizeDp(2000f, 1500f)
        assertEquals(ImageTransformHelper.DEFAULT_MAX_WIDTH_DP, maxClamped.first, 1e-5f)
        assertEquals(ImageTransformHelper.DEFAULT_MAX_HEIGHT_DP, maxClamped.second, 1e-5f)

        val reversedBounds = ImageTransformHelper.clampSizeDp(
            widthDp = 300f,
            heightDp = 200f,
            minW = 400f,
            maxW = 150f,
            minH = 300f,
            maxH = 100f
        )
        assertEquals(300f, reversedBounds.first, 1e-5f)
        assertEquals(200f, reversedBounds.second, 1e-5f)

        val nonFinite = ImageTransformHelper.clampSizeDp(Float.NaN, Float.NEGATIVE_INFINITY)
        assertEquals(320f, nonFinite.first, 1e-5f)
        assertEquals(240f, nonFinite.second, 1e-5f)
    }

    @Test
    fun voiceDictationHelper_selectBestTranscript_handlesConfidenceAndFallbacks() {
        assertNull(VoiceDictationHelper.selectBestTranscript(null))
        assertNull(VoiceDictationHelper.selectBestTranscript(emptyList()))
        assertNull(VoiceDictationHelper.selectBestTranscript(listOf("   ", "\t")))

        assertEquals(
            "hello world",
            VoiceDictationHelper.selectBestTranscript(listOf("  ", " hello world ", "second"))
        )

        assertEquals(
            "highest confidence",
            VoiceDictationHelper.selectBestTranscript(
                candidates = listOf("low", " highest confidence ", "medium"),
                confidenceScores = floatArrayOf(0.4f, 0.94f, 0.7f)
            )
        )

        assertEquals(
            "valid option",
            VoiceDictationHelper.selectBestTranscript(
                candidates = listOf("   ", "valid option"),
                confidenceScores = floatArrayOf(0.99f, 0.35f)
            )
        )

        assertEquals(
            "first non-blank",
            VoiceDictationHelper.selectBestTranscript(
                candidates = listOf("first non-blank", "second"),
                confidenceScores = floatArrayOf(0.8f) // mismatched length -> fallback
            )
        )

        assertEquals(
            "fallback finite",
            VoiceDictationHelper.selectBestTranscript(
                candidates = listOf("fallback finite", "neg"),
                confidenceScores = floatArrayOf(Float.NaN, -1f)
            )
        )
    }

    @Test
    fun voiceDictationHelper_autoRestartPolicyAndExtractTranscriptGuards() {
        assertTrue(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_SPEECH_TIMEOUT))
        assertTrue(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_NO_MATCH))
        assertTrue(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_CLIENT))
        assertTrue(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_RECOGNIZER_BUSY))

        assertFalse(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS))
        assertFalse(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_AUDIO))
        assertFalse(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_NETWORK))
        assertFalse(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_SERVER))

        assertNull(VoiceDictationHelper.extractTranscript(Activity.RESULT_CANCELED, null))
        assertNull(VoiceDictationHelper.extractTranscript(Activity.RESULT_OK, null))
    }

    @Test
    fun audioNoteRecorderAndContinuousDictationController_exposePublicContracts() {
        val recorderClass = AudioNoteRecorder::class.java
        assertNotNull(recorderClass.getDeclaredConstructor(Context::class.java))
        val recorderMethods = recorderClass.methods.map { it.name }.toSet()
        assertTrue("isRecording" in recorderMethods)
        assertTrue("isPlaying" in recorderMethods)
        assertTrue("startRecording" in recorderMethods)
        assertTrue("stopRecording" in recorderMethods)
        assertTrue("playAudio" in recorderMethods)
        assertTrue("stopPlayback" in recorderMethods)
        assertTrue("release" in recorderMethods)

        val controllerMethods = ContinuousDictationController::class.java.methods.map { it.name }.toSet()
        assertTrue("isActive" in controllerMethods)
        assertTrue("start" in controllerMethods)
        assertTrue("stop" in controllerMethods)
        assertTrue("destroy" in controllerMethods)
    }
}
