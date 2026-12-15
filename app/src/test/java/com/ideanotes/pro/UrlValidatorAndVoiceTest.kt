package com.ideanotes.pro

import android.speech.SpeechRecognizer
import com.ideanotes.pro.media.UrlValidator
import com.ideanotes.pro.voice.VoiceDictationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlValidatorAndVoiceTest {

    // --- UrlValidator tests ---

    @Test
    fun urlValidator_autoPrependsHttpsAndNormalizesHostAndDefaultPorts() {
        val bare = UrlValidator.normalizeAndValidate("  Example.COM/docs/guide  ").getOrThrow()
        assertEquals("https://example.com/docs/guide", bare.normalizedUrl)
        assertEquals("https", bare.scheme)
        assertEquals("example.com", bare.host)
        assertEquals("example.com/docs/guide", bare.displayLabel)

        val defaultHttpsPort = UrlValidator.normalizeAndValidate("https://example.com:443/page").getOrThrow()
        assertEquals("https://example.com/page", defaultHttpsPort.normalizedUrl)

        val defaultHttpPort = UrlValidator.normalizeAndValidate("http://example.com:80/page").getOrThrow()
        assertEquals("http://example.com/page", defaultHttpPort.normalizedUrl)
        assertEquals("http", defaultHttpPort.scheme)
    }

    @Test
    fun urlValidator_prefersTrimmedCustomLabelOverExtractedLabel() {
        val withCustom = UrlValidator.normalizeAndValidate(
            rawInput = "https://www.developer.android.com/jetpack/compose/",
            customLabel = "  Compose Docs  "
        ).getOrThrow()
        assertEquals("Compose Docs", withCustom.displayLabel)

        val withBlankCustom = UrlValidator.normalizeAndValidate(
            rawInput = "https://www.developer.android.com/jetpack/compose/",
            customLabel = "   "
        ).getOrThrow()
        assertEquals("developer.android.com/jetpack/compose", withBlankCustom.displayLabel)

        val rootPath = UrlValidator.normalizeAndValidate("https://www.kotlinlang.org/").getOrThrow()
        assertEquals("kotlinlang.org", rootPath.displayLabel)
    }

    @Test
    fun urlValidator_rejectsUnsafeSchemesSpacesAndEmbeddedCredentials() {
        val jsResult = UrlValidator.normalizeAndValidate("javascript:alert(1)")
        assertTrue(jsResult.isFailure)
        assertTrue(jsResult.exceptionOrNull()?.message.orEmpty().contains("Unsupported URL scheme"))

        val fileResult = UrlValidator.normalizeAndValidate("file:///etc/passwd")
        assertTrue(fileResult.isFailure)

        val ftpResult = UrlValidator.normalizeAndValidate("ftp://files.example.com/archive.zip")
        assertTrue(ftpResult.isFailure)

        val spacesResult = UrlValidator.normalizeAndValidate("https://example.com/my note")
        assertTrue(spacesResult.isFailure)

        val controlCharResult = UrlValidator.normalizeAndValidate("https://example.com/line1\nline2")
        assertTrue(controlCharResult.isFailure)

        val credsResult = UrlValidator.normalizeAndValidate("https://user:secret@example.com/private")
        assertTrue(credsResult.isFailure)
        assertTrue(credsResult.exceptionOrNull()?.message.orEmpty().contains("credentials"))

        assertFalse(UrlValidator.isValid("   "))
    }

    @Test
    fun urlValidator_supportsIpv4AndLocalhostAndRejectsInvalidIpv4() {
        val ipv4 = UrlValidator.normalizeAndValidate("192.168.1.42:8080/api/v1").getOrThrow()
        assertEquals("https://192.168.1.42:8080/api/v1", ipv4.normalizedUrl)
        assertEquals("192.168.1.42", ipv4.host)

        val invalidIpv4 = UrlValidator.normalizeAndValidate("http://999.168.1.1/test")
        assertTrue(invalidIpv4.isFailure)

        val localhost = UrlValidator.normalizeAndValidate("localhost:3000/notes").getOrThrow()
        assertEquals("https://localhost:3000/notes", localhost.normalizedUrl)
        assertEquals("localhost", localhost.host)
        assertEquals("localhost/notes", localhost.displayLabel)
    }

    @Test
    fun urlValidator_truncatesLongPathDisplayLabelTo48Characters() {
        val longPath = "/very/long/path/segment/for/testing/label/truncation/behavior/index.html"
        val validated = UrlValidator.normalizeAndValidate("https://docs.example.com$longPath").getOrThrow()

        assertEquals(48, validated.displayLabel.length)
        assertTrue(validated.displayLabel.endsWith("…"))
        assertTrue(validated.displayLabel.startsWith("docs.example.com/very/long/"))
    }

    // --- VoiceDictationHelper.selectBestTranscript tests ---

    @Test
    fun voice_selectBestTranscript_picksHighestConfidenceScore() {
        val candidates = listOf("  draft note  ", "  final note  ", "other note")
        val scores = floatArrayOf(0.62f, 0.94f, 0.81f)

        val best = VoiceDictationHelper.selectBestTranscript(candidates, scores)
        assertEquals("final note", best)
    }

    @Test
    fun voice_selectBestTranscript_handlesUnknownNegativeOneScores() {
        // When all scores are -1f (unknown confidence), keep the first non-blank candidate
        val allUnknown = VoiceDictationHelper.selectBestTranscript(
            candidates = listOf("first option", "second option"),
            confidenceScores = floatArrayOf(-1f, -1f)
        )
        assertEquals("first option", allUnknown)

        // When a later candidate has a valid non-negative score, it beats an earlier -1f candidate
        val mixedUnknownFirst = VoiceDictationHelper.selectBestTranscript(
            candidates = listOf("unknown confidence", "measured confidence"),
            confidenceScores = floatArrayOf(-1f, 0.45f)
        )
        assertEquals("measured confidence", mixedUnknownFirst)

        // When an earlier candidate has a valid score, a later -1f does not replace it
        val mixedValidFirst = VoiceDictationHelper.selectBestTranscript(
            candidates = listOf("measured confidence", "unknown confidence"),
            confidenceScores = floatArrayOf(0.45f, -1f)
        )
        assertEquals("measured confidence", mixedValidFirst)
    }

    @Test
    fun voice_selectBestTranscript_skipsBlankEntriesAndHandlesMismatchedScores() {
        val skippedBlank = VoiceDictationHelper.selectBestTranscript(
            candidates = listOf("   ", "\t\n", "  valid speech  "),
            confidenceScores = floatArrayOf(0.99f, 0.95f, 0.50f)
        )
        assertEquals("valid speech", skippedBlank)

        val allBlank = VoiceDictationHelper.selectBestTranscript(
            candidates = listOf("", "   ", "\n"),
            confidenceScores = floatArrayOf(0.9f, 0.8f, 0.7f)
        )
        assertNull(allBlank)

        val mismatchedScores = VoiceDictationHelper.selectBestTranscript(
            candidates = listOf("  ", "fallback first", "second"),
            confidenceScores = floatArrayOf(0.9f)
        )
        assertEquals("fallback first", mismatchedScores)
    }

    @Test
    fun voice_selectBestTranscript_returnsNullForEmptyOrNullCandidates() {
        assertNull(VoiceDictationHelper.selectBestTranscript(emptyList(), floatArrayOf()))
        assertNull(VoiceDictationHelper.selectBestTranscript(emptyList(), null))
        assertNull(VoiceDictationHelper.selectBestTranscript(null, null))
    }

    // --- Continuous dictation tests ---

    @Test
    fun shouldAutoRestartDictation_returnsTrueForPauseAndTimeoutErrors() {
        assertTrue(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_SPEECH_TIMEOUT))
        assertTrue(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_NO_MATCH))
        assertTrue(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_CLIENT))
        assertTrue(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_RECOGNIZER_BUSY))
    }

    @Test
    fun shouldAutoRestartDictation_returnsFalseForFatalPermissionError() {
        assertFalse(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS))
        assertFalse(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_AUDIO))
        assertFalse(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_NETWORK))
    }

    @Test
    fun selectBestTranscript_handlesContinuousSegmentTrimming() {
        val segment = VoiceDictationHelper.selectBestTranscript(
            candidates = listOf("  \n  first continuous phrase after pause  \t ", "fallback phrase")
        )
        assertEquals("first continuous phrase after pause", segment)

        val blankSegment = VoiceDictationHelper.selectBestTranscript(
            candidates = listOf("   ", "\t")
        )
        assertNull(blankSegment)
    }
}
