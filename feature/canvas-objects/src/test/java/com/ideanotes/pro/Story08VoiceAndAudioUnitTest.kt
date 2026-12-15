package com.ideanotes.pro

import android.speech.SpeechRecognizer
import com.ideanotes.pro.media.AudioNoteRecorder
import com.ideanotes.pro.media.AudioPlaybackState
import com.ideanotes.pro.media.AudioRecorderStatus
import com.ideanotes.pro.voice.VoiceDictationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM JUnit 4 unit tests for STORY-08 & v3.1.7/v3.1.8 [VoiceDictationHelper] silence/backoff/fallback
 * policy, spoken punctuation formatting, and [AudioNoteRecorder] seek clamping / [AudioPlaybackState] defaults.
 */
class Story08VoiceAndAudioUnitTest {

    @Test
    fun voiceDictationHelper_silenceAndBackoffConstants_haveExpectedTypesAndValues() {
        val completeSilence: Int = VoiceDictationHelper.COMPLETE_SILENCE_MS
        val possiblyCompleteSilence: Int = VoiceDictationHelper.POSSIBLY_COMPLETE_SILENCE_MS
        val minimumSpeech: Int = VoiceDictationHelper.MINIMUM_SPEECH_MS
        val rapidNoMatchThreshold: Long = VoiceDictationHelper.RAPID_NO_MATCH_THRESHOLD_MS

        assertEquals(5_000, completeSilence)
        assertEquals(3_500, possiblyCompleteSilence)
        assertEquals(3_000, minimumSpeech)
        assertEquals(1_200L, rapidNoMatchThreshold)

        assertEquals(5, VoiceDictationHelper.MAX_CONSECUTIVE_AUTO_RESTARTS)
        assertEquals(350L, VoiceDictationHelper.BASE_RESTART_DELAY_MS)
        assertEquals(4_000L, VoiceDictationHelper.MAX_RESTART_DELAY_MS)
    }

    @Test
    fun voiceDictationHelper_isSilenceError_returnsTrueOnlyForNoMatchAndSpeechTimeout() {
        val silenceErrors = listOf(
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT
        )

        for (errorCode in silenceErrors) {
            assertTrue(
                "Expected isSilenceError($errorCode) to be true",
                VoiceDictationHelper.isSilenceError(errorCode)
            )
        }

        val nonSilenceErrors = listOf(
            SpeechRecognizer.ERROR_CLIENT,
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
            SpeechRecognizer.ERROR_AUDIO,
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
            SpeechRecognizer.ERROR_SERVER
        )

        for (errorCode in nonSilenceErrors) {
            assertFalse(
                "Expected isSilenceError($errorCode) to be false",
                VoiceDictationHelper.isSilenceError(errorCode)
            )
        }
    }

    @Test
    fun voiceDictationHelper_shouldRecreateRecognizerOnError_returnsTrueOnlyForStaleRecognizerErrors() {
        val recreateErrors = listOf(
            SpeechRecognizer.ERROR_CLIENT,
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
            SpeechRecognizer.ERROR_AUDIO
        )

        for (errorCode in recreateErrors) {
            assertTrue(
                "Expected shouldRecreateRecognizerOnError($errorCode) to be true",
                VoiceDictationHelper.shouldRecreateRecognizerOnError(errorCode)
            )
        }

        val reuseErrors = listOf(
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
        )

        for (errorCode in reuseErrors) {
            assertFalse(
                "Expected shouldRecreateRecognizerOnError($errorCode) to be false",
                VoiceDictationHelper.shouldRecreateRecognizerOnError(errorCode)
            )
        }
    }

    @Test
    fun voiceDictationHelper_formatSpokenText_replacesSpokenPunctuationAndLineCommands() {
        assertEquals("", VoiceDictationHelper.formatSpokenText(""))
        assertEquals("", VoiceDictationHelper.formatSpokenText("   \t  "))

        assertEquals(
            "hello world.",
            VoiceDictationHelper.formatSpokenText("hello world period")
        )
        assertEquals(
            "end of thought.",
            VoiceDictationHelper.formatSpokenText("end of thought full stop")
        )
        assertEquals(
            "apples, bananas, and pears",
            VoiceDictationHelper.formatSpokenText("apples comma bananas comma and pears")
        )
        assertEquals(
            "are you ready?",
            VoiceDictationHelper.formatSpokenText("are you ready question mark")
        )
        assertEquals(
            "great job!",
            VoiceDictationHelper.formatSpokenText("great job exclamation point")
        )
        assertEquals(
            "watch out!",
            VoiceDictationHelper.formatSpokenText("watch out exclamation mark")
        )
        assertEquals(
            "line one\nLine two",
            VoiceDictationHelper.formatSpokenText("line one new line line two")
        )
        assertEquals(
            "first paragraph\n\nSecond paragraph",
            VoiceDictationHelper.formatSpokenText("first paragraph new paragraph second paragraph")
        )
        assertEquals(
            "summary: item one; item two",
            VoiceDictationHelper.formatSpokenText("summary colon item one semicolon item two")
        )
    }

    @Test
    fun voiceDictationHelper_formatSpokenText_cleansSpacesBeforePunctuationAndAroundNewlines() {
        assertEquals(
            "hello, world. How are you? Fine!",
            VoiceDictationHelper.formatSpokenText("  hello   comma   world   period   how are you   question mark   fine   exclamation point  ")
        )
        assertEquals(
            "alpha: beta; gamma.",
            VoiceDictationHelper.formatSpokenText("alpha   colon   beta   semicolon   gamma   full stop")
        )
        assertEquals(
            "top\nMiddle\n\nBottom",
            VoiceDictationHelper.formatSpokenText("  top   new line   middle   new paragraph   bottom  ")
        )
    }

    @Test
    fun voiceDictationHelper_formatSpokenText_capitalizesAfterSentenceBoundariesAndIsCaseInsensitive() {
        assertEquals(
            "first sentence. Second sentence! Third question? Fourth line\nFifth line",
            VoiceDictationHelper.formatSpokenText(
                "first sentence PERIOD second sentence EXCLAMATION POINT third question QUESTION MARK fourth line NEW LINE fifth line"
            )
        )
        assertEquals(
            "done. Next step.",
            VoiceDictationHelper.formatSpokenText("done Full Stop next step Period")
        )
    }

    @Test
    fun voiceDictationHelper_computeRestartBackoffMs_doublesExponentiallyAndCapsAtMax() {
        assertEquals(0L, VoiceDictationHelper.computeRestartBackoffMs(-5))
        assertEquals(0L, VoiceDictationHelper.computeRestartBackoffMs(-1))
        assertEquals(0L, VoiceDictationHelper.computeRestartBackoffMs(0))

        assertEquals(350L, VoiceDictationHelper.computeRestartBackoffMs(1))
        assertEquals(700L, VoiceDictationHelper.computeRestartBackoffMs(2))
        assertEquals(1_400L, VoiceDictationHelper.computeRestartBackoffMs(3))
        assertEquals(2_800L, VoiceDictationHelper.computeRestartBackoffMs(4))
        assertEquals(4_000L, VoiceDictationHelper.computeRestartBackoffMs(5))
        assertEquals(4_000L, VoiceDictationHelper.computeRestartBackoffMs(10))
        assertEquals(
            VoiceDictationHelper.MAX_RESTART_DELAY_MS,
            VoiceDictationHelper.computeRestartBackoffMs(100)
        )
    }

    @Test
    fun audioNoteRecorder_clampSeekPositionMs_clampsAcrossAllBoundaries() {
        // Non-positive duration always returns 0
        assertEquals(0, AudioNoteRecorder.clampSeekPositionMs(positionMs = 500, durationMs = 0))
        assertEquals(0, AudioNoteRecorder.clampSeekPositionMs(positionMs = 0, durationMs = 0))
        assertEquals(0, AudioNoteRecorder.clampSeekPositionMs(positionMs = 1_500, durationMs = -100))
        assertEquals(0, AudioNoteRecorder.clampSeekPositionMs(positionMs = -250, durationMs = -100))

        // Negative position clamps to 0
        assertEquals(0, AudioNoteRecorder.clampSeekPositionMs(positionMs = -1, durationMs = 10_000))
        assertEquals(0, AudioNoteRecorder.clampSeekPositionMs(positionMs = -5_000, durationMs = 10_000))

        // Position exceeding duration clamps to duration
        assertEquals(10_000, AudioNoteRecorder.clampSeekPositionMs(positionMs = 10_001, durationMs = 10_000))
        assertEquals(10_000, AudioNoteRecorder.clampSeekPositionMs(positionMs = 99_999, durationMs = 10_000))

        // In-range positions (including endpoints) remain unchanged
        assertEquals(0, AudioNoteRecorder.clampSeekPositionMs(positionMs = 0, durationMs = 10_000))
        assertEquals(4_250, AudioNoteRecorder.clampSeekPositionMs(positionMs = 4_250, durationMs = 10_000))
        assertEquals(10_000, AudioNoteRecorder.clampSeekPositionMs(positionMs = 10_000, durationMs = 10_000))
    }

    @Test
    fun audioPlaybackState_defaultsAndCopySemantics_matchIdleContract() {
        val defaults = AudioPlaybackState()
        assertEquals(AudioRecorderStatus.IDLE, defaults.status)
        assertNull(defaults.activeUri)
        assertFalse(defaults.isPlaying)
        assertFalse(defaults.isPaused)
        assertEquals(0, defaults.positionMs)
        assertEquals(0, defaults.durationMs)

        val playing = defaults.copy(
            status = AudioRecorderStatus.PLAYING,
            activeUri = "file:///audio/note.m4a",
            isPlaying = true,
            isPaused = false,
            positionMs = 1_200,
            durationMs = 15_000
        )
        assertEquals(AudioRecorderStatus.PLAYING, playing.status)
        assertEquals("file:///audio/note.m4a", playing.activeUri)
        assertTrue(playing.isPlaying)
        assertFalse(playing.isPaused)
        assertEquals(1_200, playing.positionMs)
        assertEquals(15_000, playing.durationMs)
    }

    @Test
    fun voiceDictationHelper_shouldFallbackToIntent_returnsTrueBeforeSpeechDeliveredForFallbackErrors() {
        val fallbackErrors = listOf(
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
            SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT,
            SpeechRecognizer.ERROR_SERVER,
            SpeechRecognizer.ERROR_CLIENT
        )

        for (errorCode in fallbackErrors) {
            assertTrue(
                "Expected shouldFallbackToIntent($errorCode, hasDeliveredSpeech = false) to be true",
                VoiceDictationHelper.shouldFallbackToIntent(errorCode, hasDeliveredSpeech = false)
            )
        }
    }

    @Test
    fun voiceDictationHelper_shouldFallbackToIntent_returnsFalseAfterSpeechDeliveredAndForNonFallbackErrors() {
        val fallbackErrors = listOf(
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
            SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT,
            SpeechRecognizer.ERROR_SERVER,
            SpeechRecognizer.ERROR_CLIENT
        )

        for (errorCode in fallbackErrors) {
            assertFalse(
                "Expected shouldFallbackToIntent($errorCode, hasDeliveredSpeech = true) to be false",
                VoiceDictationHelper.shouldFallbackToIntent(errorCode, hasDeliveredSpeech = true)
            )
        }

        val nonFallbackErrors = listOf(
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
            SpeechRecognizer.ERROR_AUDIO,
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT
        )

        for (errorCode in nonFallbackErrors) {
            assertFalse(
                "Expected shouldFallbackToIntent($errorCode, hasDeliveredSpeech = false) to be false",
                VoiceDictationHelper.shouldFallbackToIntent(errorCode, hasDeliveredSpeech = false)
            )
            assertFalse(
                "Expected shouldFallbackToIntent($errorCode, hasDeliveredSpeech = true) to be false",
                VoiceDictationHelper.shouldFallbackToIntent(errorCode, hasDeliveredSpeech = true)
            )
        }
    }

    @Test
    fun voiceDictationHelper_shouldAutoRestartDictation_allowsServerDisconnectedAndRejectsFatalErrors() {
        val restartableErrors = listOf(
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_CLIENT,
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY
        )

        for (errorCode in restartableErrors) {
            assertTrue(
                "Expected shouldAutoRestartDictation($errorCode) to be true",
                VoiceDictationHelper.shouldAutoRestartDictation(errorCode)
            )
        }

        val nonRestartableErrors = listOf(
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
            SpeechRecognizer.ERROR_AUDIO
        )

        for (errorCode in nonRestartableErrors) {
            assertFalse(
                "Expected shouldAutoRestartDictation($errorCode) to be false",
                VoiceDictationHelper.shouldAutoRestartDictation(errorCode)
            )
        }
    }
}
