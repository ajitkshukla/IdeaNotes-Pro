package com.ideanotes.pro.ai

/** A browser trip allows one clipboard check. Never persist this permission across recreation. */
internal class WebAiReturn {
    private var launched: Long? = null
    private var pending: Window? = null
    val awaiting get() = launched != null

    fun start(now: Long) {
        pending = null
        launched = now
    }

    fun cancel() {
        launched = null
        pending = null
    }

    fun resume(now: Long): Window? {
        val start = launched ?: return null
        launched = null
        return Window(start, now).also { pending = it }
    }

    fun consume(window: Window): Boolean {
        if (pending !== window) return false
        pending = null
        return true
    }

    class Window(private val start: Long, private val end: Long) {
        // ClipDescription.timestamp uses wall clock milliseconds. Fail closed on missing
        // timestamps, a clock rollback, or a clipboard replacement after the return.
        fun accepts(timestamp: Long, sensitive: Boolean): Boolean =
            !sensitive && timestamp > 0 && timestamp > start && timestamp <= end
    }
}
