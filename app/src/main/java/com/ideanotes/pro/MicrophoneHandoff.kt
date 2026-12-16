package com.ideanotes.pro

/** Main-thread ownership of the next mic start, including permission and release delays. */
internal class MicrophoneHandoff {
    enum class Target { DICTATION, MEMO }
    class Request(val target: Target, val noteId: Long)

    private var started = false
    var pending: Request? = null
        private set

    fun onStart() { started = true }

    fun onStop() {
        started = false
        pending = null
    }

    fun reserve(target: Target, noteId: Long?): Request? {
        if (!started || pending != null || noteId == null) return null
        return Request(target, noteId).also { pending = it }
    }

    fun launchPermission(request: Request, launch: () -> Unit): Boolean {
        if (pending !== request) return false
        return try {
            launch()
            true
        } catch (_: RuntimeException) {
            if (pending === request) pending = null
            false
        }
    }

    fun consume(request: Request, noteId: Long?): Boolean {
        if (pending !== request) return false
        pending = null
        return started && request.noteId == noteId
    }
}
