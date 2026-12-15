package com.ideanotes.pro.voice

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM JUnit 4 regression tests for IdeaNotes Pro v3.1.9 `:feature:canvas-objects` fixes:
 * - Bounded zero-speech & post-speech silence cycle constants (`MAX_ZERO_SPEECH_SILENCE_CYCLES == 3`,
 *   `MAX_POST_SPEECH_SILENCE_CYCLES == 8`)
 * - `Long` silence/minimum-speech extras (`toLong()`) per Android `RecognizerIntent` contract
 * - `enableFormatting` default `false` / opt-in `true`
 * - `ContinuousDictationController` bounded zero-speech / post-speech error-7 loop elimination
 */
class V319VoiceDictationRegressionTest {

    @Test
    fun silenceCycleConstants_matchV319BoundedContract() {
        assertEquals(3, VoiceDictationHelper.MAX_ZERO_SPEECH_SILENCE_CYCLES)
        assertEquals(8, VoiceDictationHelper.MAX_POST_SPEECH_SILENCE_CYCLES)
        assertEquals(5_000, VoiceDictationHelper.COMPLETE_SILENCE_MS)
        assertEquals(3_500, VoiceDictationHelper.POSSIBLY_COMPLETE_SILENCE_MS)
        assertEquals(3_000, VoiceDictationHelper.MINIMUM_SPEECH_MS)
        assertEquals(Int::class.java, VoiceDictationHelper::class.java.getField("MAX_ZERO_SPEECH_SILENCE_CYCLES").type)
        assertEquals(Int::class.java, VoiceDictationHelper::class.java.getField("MAX_POST_SPEECH_SILENCE_CYCLES").type)
    }

    @Test
    fun buildDictationIntent_passesLongExtrasAndOptInEnableFormattingDefaultFalse() {
        val source = locateVoiceDictationHelperFile().readText()
        val intentBlock = extractBlock(source, "fun buildDictationIntent(")

        // Verify enableFormatting defaults to false and is opt-in
        assertTrue(
            "buildDictationIntent must declare enableFormatting: Boolean = false",
            intentBlock.contains("enableFormatting: Boolean = false")
        )
        assertTrue(
            "EXTRA_ENABLE_FORMATTING must be gated behind enableFormatting && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU",
            intentBlock.contains("if (enableFormatting && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)") &&
                intentBlock.contains("RecognizerIntent.EXTRA_ENABLE_FORMATTING")
        )

        // Verify silence & minimum speech extras are passed as Long via .toLong()
        assertTrue(
            "EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS must use COMPLETE_SILENCE_MS.toLong()",
            intentBlock.contains(
                "putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, COMPLETE_SILENCE_MS.toLong())"
            )
        )
        assertTrue(
            "EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS must use POSSIBLY_COMPLETE_SILENCE_MS.toLong()",
            intentBlock.contains(
                "putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, POSSIBLY_COMPLETE_SILENCE_MS.toLong())"
            )
        )
        assertTrue(
            "EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS must use MINIMUM_SPEECH_MS.toLong()",
            intentBlock.contains(
                "putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, MINIMUM_SPEECH_MS.toLong())"
            )
        )

        // Verify reflective method signature includes trailing Boolean parameter (enableFormatting)
        val methods = VoiceDictationHelper::class.java.methods.filter { it.name == "buildDictationIntent" }
        assertTrue(
            "buildDictationIntent must expose 6-arg overload ending in Boolean enableFormatting",
            methods.any { m ->
                m.parameterTypes.size == 6 &&
                    m.parameterTypes[5] == Boolean::class.javaPrimitiveType
            }
        )
    }

    @Test
    fun continuousDictationController_boundsZeroSpeechAndPostSpeechSilenceCyclesAndEliminatesError7Loops() {
        val controllerClass = ContinuousDictationController::class.java
        assertEquals(Int::class.java, controllerClass.getDeclaredField("consecutiveZeroSpeechCycles").type)
        assertEquals(Int::class.java, controllerClass.getDeclaredField("consecutivePostSpeechSilenceCycles").type)

        val source = locateVoiceDictationHelperFile().readText()
        val controllerBlock = extractBlock(source, "class ContinuousDictationController(")

        // Both counters must be reset on start, stop, onPartialResults, and onResults
        val startBlock = extractBlock(controllerBlock, "fun start()")
        assertTrue(startBlock.contains("consecutiveZeroSpeechCycles = 0"))
        assertTrue(startBlock.contains("consecutivePostSpeechSilenceCycles = 0"))

        val stopBlock = extractBlock(controllerBlock, "fun stop()")
        assertTrue(stopBlock.contains("consecutiveZeroSpeechCycles = 0"))
        assertTrue(stopBlock.contains("consecutivePostSpeechSilenceCycles = 0"))
        assertTrue(stopBlock.contains("mainHandler.removeCallbacksAndMessages(null)"))

        val onPartialBlock = extractBlock(controllerBlock, "override fun onPartialResults(partialResults: Bundle?)")
        assertTrue(onPartialBlock.contains("consecutiveZeroSpeechCycles = 0"))
        assertTrue(onPartialBlock.contains("consecutivePostSpeechSilenceCycles = 0"))

        val onResultsBlock = extractBlock(controllerBlock, "override fun onResults(results: Bundle?)")
        assertTrue(onResultsBlock.contains("consecutiveZeroSpeechCycles = 0"))
        assertTrue(onResultsBlock.contains("consecutivePostSpeechSilenceCycles = 0"))

        // onError must bound zero-speech silence cycles and post-speech silence cycles separately
        val onErrorBlock = extractBlock(controllerBlock, "override fun onError(error: Int)")
        assertTrue(
            "Zero-speech silence branch must increment consecutiveZeroSpeechCycles and bound by MAX_ZERO_SPEECH_SILENCE_CYCLES",
            onErrorBlock.contains("consecutiveZeroSpeechCycles += 1") &&
                onErrorBlock.contains("consecutiveZeroSpeechCycles < VoiceDictationHelper.MAX_ZERO_SPEECH_SILENCE_CYCLES")
        )
        assertTrue(
            "Zero-speech branch must escalate to on-device recognizer on retry >= 2 and recreate recognizer",
            onErrorBlock.contains("consecutiveZeroSpeechCycles >= 2") &&
                onErrorBlock.contains("useOnDeviceRecognizer = true") &&
                onErrorBlock.contains("recreateRecognizer = true")
        )
        assertTrue(
            "Zero-speech exhaustion must stop and invoke onUnavailableFallback",
            onErrorBlock.contains("onUnavailableFallback.invoke()")
        )
        assertTrue(
            "Post-speech silence branch must increment consecutivePostSpeechSilenceCycles and bound by MAX_POST_SPEECH_SILENCE_CYCLES",
            onErrorBlock.contains("consecutivePostSpeechSilenceCycles += 1") &&
                onErrorBlock.contains("consecutivePostSpeechSilenceCycles <= VoiceDictationHelper.MAX_POST_SPEECH_SILENCE_CYCLES")
        )
        assertTrue(
            "Post-speech exhaustion must stop and report ERROR_SPEECH_TIMEOUT",
            onErrorBlock.contains("describeError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT)")
        )
        assertFalse(
            "Controller must not pass enableFormatting = true by default when starting listening session",
            controllerBlock.contains("enableFormatting = true")
        )
    }

    private fun locateVoiceDictationHelperFile(): File {
        val candidates = listOf(
            File("src/main/java/com/ideanotes/pro/voice/VoiceDictationHelper.kt"),
            File("feature/canvas-objects/src/main/java/com/ideanotes/pro/voice/VoiceDictationHelper.kt")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Unable to locate VoiceDictationHelper.kt from ${File(".").absolutePath}")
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
