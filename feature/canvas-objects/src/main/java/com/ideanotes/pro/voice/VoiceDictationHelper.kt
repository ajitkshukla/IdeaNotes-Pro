package com.ideanotes.pro.voice

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

object VoiceDictationHelper {

    const val COMPLETE_SILENCE_MS: Int = 5_000
    const val POSSIBLY_COMPLETE_SILENCE_MS: Int = 3_500
    const val MINIMUM_SPEECH_MS: Int = 3_000
    const val RAPID_NO_MATCH_THRESHOLD_MS: Long = 1_200L
    const val MAX_CONSECUTIVE_AUTO_RESTARTS: Int = 5
    const val BASE_RESTART_DELAY_MS: Long = 350L
    const val MAX_RESTART_DELAY_MS: Long = 4_000L
    const val MAX_ZERO_SPEECH_SILENCE_CYCLES: Int = 3
    const val MAX_POST_SPEECH_SILENCE_CYCLES: Int = 8

    private val SPOKEN_COMMAND_REPLACEMENTS: List<Pair<Regex, String>> = listOf(
        Regex("\\bnew\\s+paragraph\\b", RegexOption.IGNORE_CASE) to "\n\n",
        Regex("\\bnew\\s+line\\b", RegexOption.IGNORE_CASE) to "\n",
        Regex("\\bfull\\s+stop\\b", RegexOption.IGNORE_CASE) to ".",
        Regex("\\bperiod\\b", RegexOption.IGNORE_CASE) to ".",
        Regex("\\bcomma\\b", RegexOption.IGNORE_CASE) to ",",
        Regex("\\bquestion\\s+mark\\b", RegexOption.IGNORE_CASE) to "?",
        Regex("\\bexclamation\\s+point\\b", RegexOption.IGNORE_CASE) to "!",
        Regex("\\bexclamation\\s+mark\\b", RegexOption.IGNORE_CASE) to "!",
        Regex("\\bcolon\\b", RegexOption.IGNORE_CASE) to ":",
        Regex("\\bsemicolon\\b", RegexOption.IGNORE_CASE) to ";"
    )
    private val SPACE_BEFORE_PUNCTUATION = Regex("[ \\t]+([.,?!:;])")
    private val MULTIPLE_HORIZONTAL_SPACES = Regex("[ \\t]{2,}")
    private val SPACES_AROUND_NEWLINE = Regex("[ \\t]*\\n[ \\t]*")

    fun formatSpokenText(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""

        var text = trimmed
        for ((pattern, replacement) in SPOKEN_COMMAND_REPLACEMENTS) {
            text = pattern.replace(text, replacement)
        }
        text = SPACE_BEFORE_PUNCTUATION.replace(text, "$1")
        text = MULTIPLE_HORIZONTAL_SPACES.replace(text, " ")
        text = SPACES_AROUND_NEWLINE.replace(text, "\n")
        text = text.trim(' ', '\t')

        val sb = StringBuilder(text.length)
        var capitalizeNext = false
        for (ch in text) {
            if (capitalizeNext && ch.isLetter()) {
                sb.append(ch.uppercaseChar())
                capitalizeNext = false
            } else {
                sb.append(ch)
                if (ch == '.' || ch == '?' || ch == '!' || ch == '\n') {
                    capitalizeNext = true
                } else if (!ch.isWhitespace()) {
                    capitalizeNext = false
                }
            }
        }
        return sb.toString()
    }

    fun buildDictationIntent(
        prompt: String = "Speak your note",
        locale: Locale = Locale.getDefault(),
        preferOffline: Boolean = false,
        maxResults: Int = 3,
        callingPackage: String? = null,
        enableFormatting: Boolean = false
    ): Intent {
        val languageTag = locale.toLanguageTag()
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, maxResults.coerceIn(1, 5))
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            if (!callingPackage.isNullOrBlank()) {
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, callingPackage)
            }
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, COMPLETE_SILENCE_MS.toLong())
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, POSSIBLY_COMPLETE_SILENCE_MS.toLong())
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, MINIMUM_SPEECH_MS.toLong())
            if (enableFormatting && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                putExtra(
                    RecognizerIntent.EXTRA_ENABLE_FORMATTING,
                    RecognizerIntent.FORMATTING_OPTIMIZE_LATENCY
                )
            }
        }
    }

    fun isSilenceError(errorCode: Int): Boolean =
        errorCode == SpeechRecognizer.ERROR_NO_MATCH ||
            errorCode == SpeechRecognizer.ERROR_SPEECH_TIMEOUT

    fun shouldAutoRestartDictation(errorCode: Int): Boolean = when (errorCode) {
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
        SpeechRecognizer.ERROR_NO_MATCH,
        SpeechRecognizer.ERROR_CLIENT,
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
        SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> true
        else -> false
    }

    fun shouldRecreateRecognizerOnError(errorCode: Int): Boolean = when (errorCode) {
        SpeechRecognizer.ERROR_CLIENT,
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
        SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
        SpeechRecognizer.ERROR_AUDIO -> true
        else -> false
    }

    fun shouldFallbackToIntent(errorCode: Int, hasDeliveredSpeech: Boolean): Boolean {
        if (hasDeliveredSpeech) return false
        return when (errorCode) {
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
            SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT,
            SpeechRecognizer.ERROR_SERVER,
            SpeechRecognizer.ERROR_CLIENT -> true
            else -> false
        }
    }

    fun computeRestartBackoffMs(consecutiveErrors: Int): Long {
        if (consecutiveErrors <= 0) return 0L
        val shift = (consecutiveErrors - 1).coerceAtMost(4)
        return (BASE_RESTART_DELAY_MS * (1L shl shift)).coerceAtMost(MAX_RESTART_DELAY_MS)
    }

    fun isDictationAvailable(context: Context): Boolean {
        if (SpeechRecognizer.isRecognitionAvailable(context)) return true
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        val pm = context.packageManager
        val matches = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        return matches.isNotEmpty()
    }

    fun extractTranscript(resultCode: Int, data: Intent?): String? {
        if (resultCode != Activity.RESULT_OK || data == null) return null
        val matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        val scores = data.getFloatArrayExtra(RecognizerIntent.EXTRA_CONFIDENCE_SCORES)
        return selectBestTranscript(matches, scores)
    }

    fun selectBestTranscript(
        candidates: List<String>?,
        confidenceScores: FloatArray? = null
    ): String? {
        if (candidates.isNullOrEmpty()) return null

        if (confidenceScores != null && confidenceScores.size == candidates.size) {
            var bestText: String? = null
            var bestScore = Float.NEGATIVE_INFINITY
            for (i in candidates.indices) {
                val cleaned = candidates[i].trim()
                if (cleaned.isEmpty()) continue
                val score = confidenceScores[i]
                val isValidScore = score.isFinite() && score >= 0f
                if (bestText == null) {
                    bestText = cleaned
                    if (isValidScore) {
                        bestScore = score
                    }
                } else if (isValidScore && score > bestScore) {
                    bestText = cleaned
                    bestScore = score
                }
            }
            if (bestText != null) return bestText
        }

        return candidates.asSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
    }
}

class ContinuousDictationController(
    private val context: Context,
    private val onPartialTranscript: (String) -> Unit,
    private val onFinalSegment: (String) -> Unit,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onError: (String) -> Unit,
    private val onUnavailableFallback: (() -> Unit)? = null
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var consecutiveErrorCount: Int = 0
    private var consecutiveZeroSpeechCycles: Int = 0
    private var consecutivePostSpeechSilenceCycles: Int = 0
    private var hasDeliveredSpeech: Boolean = false
    private var latestPartialText: String = ""
    private var sessionGeneration: Long = 0L
    private var sessionStartElapsedMs: Long = 0L
    private var readyForSpeechReceived: Boolean = false
    private var useOnDeviceRecognizer: Boolean = false
    private var pendingRestartRunnable: Runnable? = null

    var isActive: Boolean = false
        private set

    private fun createListener(generation: Long): RecognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (!isActive || generation != sessionGeneration) return
            readyForSpeechReceived = true
        }

        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        override fun onPartialResults(partialResults: Bundle?) {
            if (!isActive || generation != sessionGeneration) return
            val partial = VoiceDictationHelper.selectBestTranscript(
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            )
            if (!partial.isNullOrBlank() && partial != latestPartialText) {
                consecutiveErrorCount = 0
                consecutiveZeroSpeechCycles = 0
                consecutivePostSpeechSilenceCycles = 0
                hasDeliveredSpeech = true
                latestPartialText = partial
                onPartialTranscript(VoiceDictationHelper.formatSpokenText(partial))
            }
        }

        override fun onResults(results: Bundle?) {
            if (!isActive || generation != sessionGeneration) return
            val segment = VoiceDictationHelper.selectBestTranscript(
                results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION),
                results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
            ) ?: latestPartialText.takeIf { it.isNotBlank() }
            if (segment.isNullOrBlank()) {
                // Some recognizers return an empty success instead of ERROR_NO_MATCH.
                onError(SpeechRecognizer.ERROR_NO_MATCH)
                return
            }
            // Invalidate terminal-session callbacks before scheduling another segment.
            sessionGeneration += 1
            consecutiveErrorCount = 0
            latestPartialText = ""
            onPartialTranscript("")
            consecutiveZeroSpeechCycles = 0
            consecutivePostSpeechSilenceCycles = 0
            hasDeliveredSpeech = true
            onFinalSegment(VoiceDictationHelper.formatSpokenText(segment))
            if (isActive) {
                scheduleRestart(150L, recreateRecognizer = false)
            }
        }

        override fun onError(error: Int) {
            if (!isActive || generation != sessionGeneration) return
            sessionGeneration += 1
            val pending = latestPartialText.trim()
            latestPartialText = ""
            if (pending.isNotBlank()) {
                hasDeliveredSpeech = true
                onFinalSegment(VoiceDictationHelper.formatSpokenText(pending))
            }
            onPartialTranscript("")

            if (VoiceDictationHelper.isSilenceError(error)) {
                if (!hasDeliveredSpeech) {
                    consecutiveZeroSpeechCycles += 1
                    consecutiveErrorCount += 1
                    if (consecutiveZeroSpeechCycles < VoiceDictationHelper.MAX_ZERO_SPEECH_SILENCE_CYCLES) {
                        if (consecutiveZeroSpeechCycles >= 2 &&
                            !useOnDeviceRecognizer &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
                        ) {
                            useOnDeviceRecognizer = true
                        }
                        if (isActive) {
                            scheduleRestart(
                                VoiceDictationHelper.computeRestartBackoffMs(consecutiveErrorCount),
                                recreateRecognizer = true
                            )
                        }
                    } else {
                        stop()
                        if (onUnavailableFallback != null) {
                            onUnavailableFallback.invoke()
                        } else {
                            onError(describeError(error))
                        }
                    }
                } else {
                    consecutivePostSpeechSilenceCycles += 1
                    if (consecutivePostSpeechSilenceCycles <= VoiceDictationHelper.MAX_POST_SPEECH_SILENCE_CYCLES) {
                        consecutiveErrorCount = 0
                        if (isActive) {
                            scheduleRestart(300L, recreateRecognizer = false)
                        }
                    } else {
                        stop()
                        onError(describeError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT))
                    }
                }
            } else if (isActive &&
                VoiceDictationHelper.shouldAutoRestartDictation(error) &&
                consecutiveErrorCount < VoiceDictationHelper.MAX_CONSECUTIVE_AUTO_RESTARTS
            ) {
                consecutiveErrorCount += 1
                val mustRecreate = VoiceDictationHelper.shouldRecreateRecognizerOnError(error)
                scheduleRestart(
                    VoiceDictationHelper.computeRestartBackoffMs(consecutiveErrorCount),
                    recreateRecognizer = mustRecreate
                )
            } else {
                val delivered = hasDeliveredSpeech
                stop()
                if (VoiceDictationHelper.shouldFallbackToIntent(error, delivered) &&
                    onUnavailableFallback != null
                ) {
                    onUnavailableFallback.invoke()
                } else {
                    onError(describeError(error))
                }
            }
        }
    }

    fun start() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            if (onUnavailableFallback != null) {
                onUnavailableFallback.invoke()
            } else {
                onError("On-device speech recognizer unavailable.")
            }
            return
        }
        consecutiveErrorCount = 0
        consecutiveZeroSpeechCycles = 0
        consecutivePostSpeechSilenceCycles = 0
        hasDeliveredSpeech = false
        latestPartialText = ""
        useOnDeviceRecognizer = false
        isActive = true
        onListeningChanged(true)
        startListeningSession(recreateRecognizer = true)
    }

    fun stop() {
        val pending = latestPartialText.trim()
        latestPartialText = ""
        if (pending.isNotBlank()) {
            onFinalSegment(VoiceDictationHelper.formatSpokenText(pending))
        }
        sessionGeneration += 1
        isActive = false
        consecutiveErrorCount = 0
        consecutiveZeroSpeechCycles = 0
        consecutivePostSpeechSilenceCycles = 0
        hasDeliveredSpeech = false
        readyForSpeechReceived = false
        pendingRestartRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRestartRunnable = null
        mainHandler.removeCallbacksAndMessages(null)
        onPartialTranscript("")
        onListeningChanged(false)
        runOnMain {
            destroyRecognizer()
        }
    }

    fun destroy() {
        stop()
    }

    private fun startListeningSession(recreateRecognizer: Boolean) {
        runOnMain {
            if (!isActive) return@runOnMain
            runCatching {
                if (recreateRecognizer || speechRecognizer == null) {
                    sessionGeneration += 1
                    destroyRecognizer()
                    val recognizer = if (useOnDeviceRecognizer && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        SpeechRecognizer.createOnDeviceSpeechRecognizer(context.applicationContext)
                    } else {
                        SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
                    }
                    speechRecognizer = recognizer
                }
                sessionGeneration += 1
                speechRecognizer?.setRecognitionListener(createListener(sessionGeneration))
                readyForSpeechReceived = false
                sessionStartElapsedMs = android.os.SystemClock.elapsedRealtime()
                speechRecognizer?.startListening(
                    VoiceDictationHelper.buildDictationIntent(
                        callingPackage = context.packageName,
                        maxResults = 1,
                        preferOffline = useOnDeviceRecognizer,
                        enableFormatting = true
                    )
                )
            }.onFailure { err ->
                val delivered = hasDeliveredSpeech
                stop()
                if (!delivered && onUnavailableFallback != null) {
                    onUnavailableFallback.invoke()
                } else {
                    onError("Dictation error: ${err.message ?: "unable to start speech recognizer"}")
                }
            }
        }
    }

    private fun scheduleRestart(delayMs: Long, recreateRecognizer: Boolean) {
        pendingRestartRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable {
            pendingRestartRunnable = null
            if (isActive) {
                startListeningSession(recreateRecognizer = recreateRecognizer)
            }
        }
        pendingRestartRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    private fun destroyRecognizer() {
        val existing = speechRecognizer
        speechRecognizer = null
        if (existing != null) {
            runCatching { existing.cancel() }
            runCatching { existing.destroy() }
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun describeError(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH ->
            "No speech detected — tap the mic to try again."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
            "Dictation paused after silence — tap the mic to resume."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
            "Allow microphone access in app settings, then tap the mic again."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
        SpeechRecognizer.ERROR_AUDIO ->
            "Close other apps using the microphone, then tap the mic again."
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            "Check your internet connection, then tap the mic again."
        SpeechRecognizer.ERROR_SERVER ->
            "Speech recognition service error."
        SpeechRecognizer.ERROR_TOO_MANY_REQUESTS ->
            "Too many speech recognition requests. Please wait a moment and try again."
        SpeechRecognizer.ERROR_SERVER_DISCONNECTED ->
            "Speech recognition service disconnected."
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ->
            "Selected dictation language is not supported on this device."
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
            "Download the speech language pack in Settings, then try again."
        SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT ->
            "Unable to verify speech recognition language support."
        else ->
            "Dictation stopped (error $error)."
    }
}
