package com.ideanotes.pro

import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import com.ideanotes.pro.voice.ContinuousDictationController
import com.ideanotes.pro.voice.VoiceDictationHelper
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
@LooperMode(LooperMode.Mode.PAUSED)
class BlankRecognitionTest {
    private val finals = mutableListOf<String>()
    private var fallbacks = 0
    private val errors = mutableListOf<String>()

    // Drive the real listener without requesting access to a physical microphone.
    private fun listener(): RecognitionListener {
        val controller = ContinuousDictationController(
            RuntimeEnvironment.getApplication(), {}, { finals.add(it) }, {},
            { errors.add(it) }, { fallbacks++ }
        )
        val type = controller.javaClass
        type.getDeclaredField("isActive").apply { isAccessible = true }.setBoolean(controller, true)
        return type.getDeclaredMethod("createListener", Long::class.javaPrimitiveType)
            .apply { isAccessible = true }.invoke(controller, 0L) as RecognitionListener
    }

    private fun result(text: String) = Bundle().apply {
        putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(text))
    }

    @Test fun blankSuccessesReachFallbackOnceAndIgnoreLateEvents() {
        val listener = listener()
        repeat(VoiceDictationHelper.MAX_ZERO_SPEECH_SILENCE_CYCLES - 1) {
            listener.onResults(result("  "))
            assertEquals(0, fallbacks)
        }
        listener.onResults(null)
        listener.onResults(result("late"))
        assertEquals(1, fallbacks)
        assertTrue(finals.isEmpty())
    }

    @Test fun blankFinalKeepsPartialAndBoundsPostSpeechSilence() {
        val listener = listener()
        listener.onPartialResults(result("keep me"))
        listener.onResults(result(""))
        assertEquals(listOf("keep me"), finals)
        repeat(VoiceDictationHelper.MAX_POST_SPEECH_SILENCE_CYCLES) {
            listener.onResults(null)
        }
        assertTrue(errors.isEmpty())
        listener.onResults(null)
        assertEquals(1, errors.size)
        assertEquals(0, fallbacks)
        assertEquals(listOf("keep me"), finals)
    }
}
