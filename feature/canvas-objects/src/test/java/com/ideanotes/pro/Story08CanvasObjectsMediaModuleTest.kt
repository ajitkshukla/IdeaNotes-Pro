package com.ideanotes.pro

import android.speech.SpeechRecognizer
import com.ideanotes.pro.media.AudioNoteRecorder
import com.ideanotes.pro.media.AudioPlaybackState
import com.ideanotes.pro.media.AudioRecorderStatus
import com.ideanotes.pro.voice.ContinuousDictationController
import com.ideanotes.pro.voice.VoiceDictationHelper
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Modifier

class Story08CanvasObjectsMediaModuleTest {

    @Test
    fun voiceDictationHelper_usesIntSilenceAndMinimumSpeechExtrasWithoutLongLiterals() {
        assertEquals(5_000, VoiceDictationHelper.COMPLETE_SILENCE_MS)
        assertEquals(3_500, VoiceDictationHelper.POSSIBLY_COMPLETE_SILENCE_MS)
        assertEquals(3_000, VoiceDictationHelper.MINIMUM_SPEECH_MS)

        val helperClass = VoiceDictationHelper::class.java
        assertEquals(Int::class.java, helperClass.getField("COMPLETE_SILENCE_MS").type)
        assertEquals(Int::class.java, helperClass.getField("POSSIBLY_COMPLETE_SILENCE_MS").type)
        assertEquals(Int::class.java, helperClass.getField("MINIMUM_SPEECH_MS").type)

        val source = locateCanvasObjectsFile("src/main/java/com/ideanotes/pro/voice/VoiceDictationHelper.kt").readText()
        val intentBlock = extractBlock(source, "fun buildDictationIntent(")

        assertTrue(
            "buildDictationIntent must pass COMPLETE_SILENCE_MS Int constant",
            intentBlock.contains("putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, COMPLETE_SILENCE_MS.toLong())")
        )
        assertTrue(
            "buildDictationIntent must pass POSSIBLY_COMPLETE_SILENCE_MS Int constant",
            intentBlock.contains("putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, POSSIBLY_COMPLETE_SILENCE_MS.toLong())")
        )
        assertTrue(
            "buildDictationIntent must pass MINIMUM_SPEECH_MS Int constant",
            intentBlock.contains("putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, MINIMUM_SPEECH_MS.toLong())")
        )
        assertFalse("buildDictationIntent must not pass Long literal 10_000L", intentBlock.contains("10_000L"))
        assertFalse("buildDictationIntent must not pass Long literal 8_000L", intentBlock.contains("8_000L"))
        assertFalse("buildDictationIntent must not pass Long literal 30_000L", intentBlock.contains("30_000L"))
    }

    @Test
    fun voiceDictationHelper_autoRestartPolicyAndExponentialBackoff_areBounded() {
        assertEquals(5, VoiceDictationHelper.MAX_CONSECUTIVE_AUTO_RESTARTS)
        assertEquals(350L, VoiceDictationHelper.BASE_RESTART_DELAY_MS)
        assertEquals(4_000L, VoiceDictationHelper.MAX_RESTART_DELAY_MS)

        assertEquals(0L, VoiceDictationHelper.computeRestartBackoffMs(-1))
        assertEquals(0L, VoiceDictationHelper.computeRestartBackoffMs(0))
        assertEquals(350L, VoiceDictationHelper.computeRestartBackoffMs(1))
        assertEquals(700L, VoiceDictationHelper.computeRestartBackoffMs(2))
        assertEquals(1_400L, VoiceDictationHelper.computeRestartBackoffMs(3))
        assertEquals(2_800L, VoiceDictationHelper.computeRestartBackoffMs(4))
        assertEquals(4_000L, VoiceDictationHelper.computeRestartBackoffMs(5))
        assertEquals(4_000L, VoiceDictationHelper.computeRestartBackoffMs(10))

        assertTrue(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_SPEECH_TIMEOUT))
        assertTrue(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_NO_MATCH))
        assertTrue(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_CLIENT))
        assertTrue(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_RECOGNIZER_BUSY))

        assertFalse(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS))
        assertFalse(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_AUDIO))
        assertFalse(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_NETWORK))
        assertFalse(VoiceDictationHelper.shouldAutoRestartDictation(SpeechRecognizer.ERROR_SERVER))
    }

    @Test
    fun continuousDictationController_tracksAndResetsConsecutiveErrorsWithBoundedBackoff() {
        val controllerClass = ContinuousDictationController::class.java
        assertEquals(Int::class.java, controllerClass.getDeclaredField("consecutiveErrorCount").type)

        val source = locateCanvasObjectsFile("src/main/java/com/ideanotes/pro/voice/VoiceDictationHelper.kt").readText()
        val controllerBlock = extractBlock(source, "class ContinuousDictationController(")

        val startBlock = extractBlock(controllerBlock, "fun start()")
        assertTrue("start() must reset consecutiveErrorCount", startBlock.contains("consecutiveErrorCount = 0"))

        val stopBlock = extractBlock(controllerBlock, "fun stop()")
        assertTrue("stop() must reset consecutiveErrorCount", stopBlock.contains("consecutiveErrorCount = 0"))

        val onResultsBlock = extractBlock(controllerBlock, "override fun onResults(results: Bundle?)")
        assertTrue("onResults must reset consecutiveErrorCount", onResultsBlock.contains("consecutiveErrorCount = 0"))

        val onPartialBlock = extractBlock(controllerBlock, "override fun onPartialResults(partialResults: Bundle?)")
        assertTrue(
            "onPartialResults must reset consecutiveErrorCount when partial transcript is non-blank",
            onPartialBlock.contains("if (!partial.isNullOrBlank())") &&
                onPartialBlock.contains("consecutiveErrorCount = 0")
        )

        val onErrorBlock = extractBlock(controllerBlock, "override fun onError(error: Int)")
        assertTrue(
            "onError must bound retries with MAX_CONSECUTIVE_AUTO_RESTARTS",
            onErrorBlock.contains("consecutiveErrorCount < VoiceDictationHelper.MAX_CONSECUTIVE_AUTO_RESTARTS")
        )
        val scheduleRestartRegex = Regex(
            """scheduleRestart\s*\(\s*VoiceDictationHelper\.computeRestartBackoffMs\(consecutiveErrorCount\)\s*,\s*recreateRecognizer\s*="""
        )
        assertTrue(
            "onError must increment consecutiveErrorCount and schedule backoff delay via computeRestartBackoffMs with recreateRecognizer",
            onErrorBlock.contains("consecutiveErrorCount += 1") &&
                scheduleRestartRegex.containsMatchIn(onErrorBlock)
        )
    }

    @Test
    fun audioNoteRecorder_exposesPlaybackStateFlowAndControlMethodsContract() {
        val recorderClass = AudioNoteRecorder::class.java

        val getPlaybackState = recorderClass.getMethod("getPlaybackState")
        assertEquals(StateFlow::class.java, getPlaybackState.returnType)
        assertTrue(Modifier.isPublic(getPlaybackState.modifiers))

        val pauseMethod = recorderClass.getMethod("pausePlayback")
        assertEquals(Boolean::class.java, pauseMethod.returnType)
        assertTrue(Modifier.isPublic(pauseMethod.modifiers))

        val resumeMethod = recorderClass.getMethod("resumePlayback")
        assertEquals(Boolean::class.java, resumeMethod.returnType)
        assertTrue(Modifier.isPublic(resumeMethod.modifiers))

        val seekToMethod = recorderClass.getMethod("seekTo", Int::class.java)
        assertEquals(Boolean::class.java, seekToMethod.returnType)
        assertTrue(Modifier.isPublic(seekToMethod.modifiers))

        val currentPosMethod = recorderClass.getMethod("currentPositionMs")
        assertEquals(Int::class.java, currentPosMethod.returnType)
        assertTrue(Modifier.isPublic(currentPosMethod.modifiers))

        val durationMethod = recorderClass.getMethod("durationMs")
        assertEquals(Int::class.java, durationMethod.returnType)
        assertTrue(Modifier.isPublic(durationMethod.modifiers))

        val defaultState = AudioPlaybackState()
        assertEquals(AudioRecorderStatus.IDLE, defaultState.status)
        assertNull(defaultState.activeUri)
        assertFalse(defaultState.isPlaying)
        assertFalse(defaultState.isPaused)
        assertEquals(0, defaultState.positionMs)
        assertEquals(0, defaultState.durationMs)
        assertEquals(
            listOf(
                AudioRecorderStatus.IDLE,
                AudioRecorderStatus.RECORDING,
                AudioRecorderStatus.PLAYING,
                AudioRecorderStatus.PAUSED
            ),
            AudioRecorderStatus.entries
        )
    }

    @Test
    fun audioNoteRecorder_clampSeekPositionMs_clampsAcrossBoundaryInputs() {
        assertEquals(0, AudioNoteRecorder.clampSeekPositionMs(500, 0))
        assertEquals(0, AudioNoteRecorder.clampSeekPositionMs(500, -1_000))
        assertEquals(0, AudioNoteRecorder.clampSeekPositionMs(-250, 10_000))
        assertEquals(4_500, AudioNoteRecorder.clampSeekPositionMs(4_500, 10_000))
        assertEquals(10_000, AudioNoteRecorder.clampSeekPositionMs(15_000, 10_000))
    }

    @Test
    fun audioNoteRecorder_sourceContract_updatesPlaybackStateOnAudioFocusLoss() {
        val source = locateCanvasObjectsFile("src/main/java/com/ideanotes/pro/media/AudioNoteRecorder.kt").readText()
        val focusBlock = extractBlock(source, "private fun requestAudioFocusLocked(focusGain: Int)")

        assertTrue(
            "Audio focus listener must handle AUDIOFOCUS_LOSS",
            focusBlock.contains("AudioManager.AUDIOFOCUS_LOSS")
        )
        assertTrue(
            "Audio focus listener must handle AUDIOFOCUS_LOSS_TRANSIENT",
            focusBlock.contains("AudioManager.AUDIOFOCUS_LOSS_TRANSIENT")
        )
        assertTrue(
            "Audio focus loss must pause playback and emit PAUSED AudioPlaybackState",
            focusBlock.contains("current.pause()") &&
                focusBlock.contains("isPausedState = true") &&
                focusBlock.contains("_playbackState.value = AudioPlaybackState(") &&
                focusBlock.contains("status = AudioRecorderStatus.PAUSED") &&
                focusBlock.contains("isPlaying = false") &&
                focusBlock.contains("isPaused = true")
        )
    }

    private fun locateCanvasObjectsFile(relativePath: String): File {
        val candidates = listOf(
            File(relativePath),
            File("feature/canvas-objects/$relativePath")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Unable to locate $relativePath from ${File(".").absolutePath}")
    }

    private fun extractBlock(source: String, signature: String): String {
        val startIdx = source.indexOf(signature)
        assertTrue("Expected signature not found: $signature", startIdx >= 0)
        val openBrace = source.indexOf('{', startIdx)
        assertTrue("Expected opening brace for: $signature", openBrace >= 0)

        var depth = 0
        for (i in openBrace until source.length) {
            when (source[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) {
                        return source.substring(startIdx, i + 1)
                    }
                }
            }
        }
        error("Unclosed block for signature: $signature")
    }
}
