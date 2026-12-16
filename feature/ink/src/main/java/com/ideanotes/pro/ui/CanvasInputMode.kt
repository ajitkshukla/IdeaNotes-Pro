package com.ideanotes.pro.ui

/** Typing is an explicit per-note choice. Neither touch nor elapsed time enables it. */
enum class CanvasInputMode {
    WRITING, TYPING;

    fun toggleTyping() = if (this == TYPING) WRITING else TYPING

    fun onPointerDown(stylusOrEraser: Boolean) = if (stylusOrEraser) WRITING else this

    fun acceptsText(nativeHandwriting: Boolean) = this == TYPING || nativeHandwriting
}
