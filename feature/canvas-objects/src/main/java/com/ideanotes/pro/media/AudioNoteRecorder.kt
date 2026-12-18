package com.ideanotes.pro.media

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

enum class AudioRecorderStatus { IDLE, RECORDING, PLAYING, PAUSED }

data class AudioPlaybackState(
    val status: AudioRecorderStatus = AudioRecorderStatus.IDLE,
    val activeUri: String? = null,
    val isPlaying: Boolean = false,
    val isPaused: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0
)

class AudioNoteRecorder(context: Context) {

    private val appContext: Context = context.applicationContext
    private val audioManager: AudioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val lock = Any()

    private var recorder: MediaRecorder? = null
    private var activeFile: File? = null
    private var player: MediaPlayer? = null
    private var activeUri: String? = null
    private var isPrepared: Boolean = false
    private var isPausedState: Boolean = false
    private var focusRequest: AudioFocusRequest? = null

    private val _playbackState = MutableStateFlow(AudioPlaybackState())
    val playbackState: StateFlow<AudioPlaybackState> = _playbackState.asStateFlow()

    val isRecording: Boolean
        get() = synchronized(lock) { recorder != null }

    val isPlaying: Boolean
        get() = synchronized(lock) { player?.isPlaying == true }

    fun startRecording(): File = startRecording {}

    fun startRecording(onRecorderError: () -> Unit): File = synchronized(lock) {
        stopPlaybackLocked()
        stopRecordingLocked()

        val outDir = File(appContext.filesDir, "audio_notes").apply { mkdirs() }
        val file = File.createTempFile("voice_", ".m4a", outDir)
        val mediaRecorder = try {
            createMediaRecorder()
        } catch (t: Throwable) {
            runCatching { file.delete() }
            throw t
        }

        try {
            requestAudioFocusLocked(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            mediaRecorder.apply {
                setOnErrorListener { failed, _, _ ->
                    // A late callback from a released recorder cannot stop the next memo.
                    if (synchronized(lock) { recorder === failed }) onRecorderError()
                }
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioChannels(1)
                setAudioSamplingRate(44_100)
                setAudioEncodingBitRate(128_000)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = mediaRecorder
            activeFile = file
            _playbackState.value = AudioPlaybackState(
                status = AudioRecorderStatus.RECORDING,
                activeUri = file.absolutePath,
                isPlaying = false,
                isPaused = false,
                positionMs = 0,
                durationMs = 0
            )
            file
        } catch (t: Throwable) {
            runCatching { mediaRecorder.reset() }
            runCatching { mediaRecorder.release() }
            runCatching { if (file.exists()) file.delete() }
            abandonAudioFocusLocked()
            _playbackState.value = AudioPlaybackState()
            throw t
        }
    }

    fun stopRecording(): File? = synchronized(lock) {
        stopRecordingLocked()
    }

    fun playAudio(
        uriString: String,
        onFinished: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        synchronized(lock) {
            if (recorder != null) {
                stopRecordingLocked()
            }
            stopPlaybackLocked()
            requestAudioFocusLocked(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)

            val mp = MediaPlayer()
            try {
                mp.setAudioAttributes(speechAudioAttributes())
                if (uriString.startsWith("content://") || uriString.startsWith("file://")) {
                    mp.setDataSource(appContext, Uri.parse(uriString))
                } else {
                    mp.setDataSource(uriString)
                }
                mp.setOnPreparedListener { prepared ->
                    var startFailed = false
                    synchronized(lock) {
                        if (player === prepared) {
                            isPrepared = true
                            isPausedState = false
                            val dur = runCatching { prepared.duration }.getOrDefault(0).coerceAtLeast(0)
                            runCatching { prepared.start() }.onSuccess {
                                val pos = runCatching { prepared.currentPosition }.getOrDefault(0).coerceAtLeast(0)
                                _playbackState.value = AudioPlaybackState(
                                    status = AudioRecorderStatus.PLAYING,
                                    activeUri = activeUri,
                                    isPlaying = true,
                                    isPaused = false,
                                    positionMs = pos,
                                    durationMs = dur
                                )
                            }.onFailure {
                                stopPlaybackLocked()
                                startFailed = true
                            }
                        }
                    }
                    if (startFailed) {
                        onError("Unable to play audio clip.")
                        onFinished()
                    }
                }
                mp.setOnCompletionListener {
                    synchronized(lock) {
                        if (player !== mp) return@setOnCompletionListener
                        stopPlaybackLocked()
                    }
                    onFinished()
                }
                mp.setOnErrorListener { _, _, _ ->
                    synchronized(lock) {
                        if (player !== mp) return@setOnErrorListener true
                        stopPlaybackLocked()
                    }
                    onError("Unable to play audio clip.")
                    onFinished()
                    true
                }
                player = mp
                activeUri = uriString
                isPrepared = false
                isPausedState = false
                _playbackState.value = AudioPlaybackState(
                    status = AudioRecorderStatus.PLAYING,
                    activeUri = uriString,
                    isPlaying = false,
                    isPaused = false,
                    positionMs = 0,
                    durationMs = 0
                )
                mp.prepareAsync()
            } catch (_: Throwable) {
                runCatching { mp.reset() }
                runCatching { mp.release() }
                player = null
                activeUri = null
                isPrepared = false
                isPausedState = false
                abandonAudioFocusLocked()
                _playbackState.value = AudioPlaybackState()
                onError("Unable to play audio clip.")
                onFinished()
            }
        }
    }

    fun pausePlayback(): Boolean = synchronized(lock) {
        val current = player ?: return false
        if (!isPrepared || !runCatching { current.isPlaying }.getOrDefault(false)) return false
        val paused = runCatching {
            current.pause()
            true
        }.getOrDefault(false)
        if (paused) {
            isPausedState = true
            val pos = runCatching { current.currentPosition }.getOrDefault(0).coerceAtLeast(0)
            val dur = runCatching { current.duration }.getOrDefault(0).coerceAtLeast(0)
            _playbackState.value = AudioPlaybackState(
                status = AudioRecorderStatus.PAUSED,
                activeUri = activeUri,
                isPlaying = false,
                isPaused = true,
                positionMs = pos,
                durationMs = dur
            )
        }
        paused
    }

    fun resumePlayback(): Boolean = synchronized(lock) {
        val current = player ?: return false
        if (!isPrepared || !isPausedState) return false
        requestAudioFocusLocked(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        val resumed = runCatching {
            current.start()
            true
        }.getOrDefault(false)
        if (resumed) {
            isPausedState = false
            val pos = runCatching { current.currentPosition }.getOrDefault(0).coerceAtLeast(0)
            val dur = runCatching { current.duration }.getOrDefault(0).coerceAtLeast(0)
            _playbackState.value = AudioPlaybackState(
                status = AudioRecorderStatus.PLAYING,
                activeUri = activeUri,
                isPlaying = true,
                isPaused = false,
                positionMs = pos,
                durationMs = dur
            )
        }
        resumed
    }

    fun seekTo(positionMs: Int): Boolean = synchronized(lock) {
        val current = player ?: return false
        if (!isPrepared) return false
        val dur = runCatching { current.duration }.getOrDefault(0).coerceAtLeast(0)
        val clamped = clampSeekPositionMs(positionMs, dur)
        val sought = runCatching {
            current.seekTo(clamped.toLong(), MediaPlayer.SEEK_CLOSEST)
            true
        }.getOrDefault(false)
        if (sought) {
            val playing = runCatching { current.isPlaying }.getOrDefault(false)
            isPausedState = !playing
            _playbackState.value = _playbackState.value.copy(
                status = if (playing) AudioRecorderStatus.PLAYING else AudioRecorderStatus.PAUSED,
                activeUri = activeUri,
                isPlaying = playing,
                isPaused = !playing,
                positionMs = clamped,
                durationMs = dur
            )
        }
        sought
    }

    fun currentPositionMs(): Int = synchronized(lock) {
        val current = player ?: return 0
        if (!isPrepared) return 0
        runCatching { current.currentPosition }.getOrDefault(0).coerceAtLeast(0)
    }

    fun durationMs(): Int = synchronized(lock) {
        val current = player ?: return 0
        if (!isPrepared) return 0
        runCatching { current.duration }.getOrDefault(0).coerceAtLeast(0)
    }

    fun stopPlayback() {
        synchronized(lock) {
            stopPlaybackLocked()
        }
    }

    fun release() {
        synchronized(lock) {
            stopRecordingLocked()
            stopPlaybackLocked()
        }
    }

    private fun stopRecordingLocked(): File? {
        val current = recorder ?: return null
        val finished = activeFile
        recorder = null
        activeFile = null

        var stopSucceeded = false
        try {
            current.stop()
            stopSucceeded = true
        } catch (_: RuntimeException) {
            stopSucceeded = false
        } finally {
            runCatching { current.reset() }
            runCatching { current.release() }
            abandonAudioFocusLocked()
            _playbackState.value = AudioPlaybackState()
        }

        return if (stopSucceeded && finished != null && finished.exists() && finished.length() > 0L) {
            finished
        } else {
            runCatching { finished?.delete() }
            null
        }
    }

    private fun stopPlaybackLocked() {
        val current = player
        player = null
        activeUri = null
        isPrepared = false
        isPausedState = false
        if (current != null) {
            runCatching {
                if (current.isPlaying) current.stop()
            }
            runCatching { current.reset() }
            runCatching { current.release() }
            abandonAudioFocusLocked()
        }
        if (recorder == null) {
            _playbackState.value = AudioPlaybackState()
        }
    }

    private fun createMediaRecorder(): MediaRecorder {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(appContext)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
    }

    private fun speechAudioAttributes(): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

    private fun requestAudioFocusLocked(focusGain: Int) {
        abandonAudioFocusLocked()
        val request = AudioFocusRequest.Builder(focusGain)
            .setAudioAttributes(speechAudioAttributes())
            .setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS ||
                    change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                ) {
                    synchronized(lock) {
                        val current = player
                        if (current != null &&
                            isPrepared &&
                            runCatching { current.isPlaying }.getOrDefault(false)
                        ) {
                            runCatching { current.pause() }.onSuccess {
                                isPausedState = true
                                val pos = runCatching { current.currentPosition }.getOrDefault(0).coerceAtLeast(0)
                                val dur = runCatching { current.duration }.getOrDefault(0).coerceAtLeast(0)
                                _playbackState.value = AudioPlaybackState(
                                    status = AudioRecorderStatus.PAUSED,
                                    activeUri = activeUri,
                                    isPlaying = false,
                                    isPaused = true,
                                    positionMs = pos,
                                    durationMs = dur
                                )
                            }
                        }
                    }
                }
            }
            .build()
        focusRequest = request
        runCatching { audioManager.requestAudioFocus(request) }
    }

    private fun abandonAudioFocusLocked() {
        val req = focusRequest ?: return
        focusRequest = null
        runCatching { audioManager.abandonAudioFocusRequest(req) }
    }

    companion object {
        fun clampSeekPositionMs(positionMs: Int, durationMs: Int): Int =
            if (durationMs <= 0) 0 else positionMs.coerceIn(0, durationMs)
    }
}
