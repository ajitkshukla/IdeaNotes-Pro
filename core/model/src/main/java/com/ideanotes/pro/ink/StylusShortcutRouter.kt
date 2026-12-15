package com.ideanotes.pro.ink

enum class StylusHardwareAction {
    TOGGLE_PEN_ERASER,
    UNDO_STROKE,
    NEXT_PAGE,
    PREVIOUS_PAGE
}

object StylusShortcutRouter {
    const val KEYCODE_VOLUME_UP = 24
    const val KEYCODE_VOLUME_DOWN = 25
    const val KEYCODE_PAGE_UP = 92
    const val KEYCODE_PAGE_DOWN = 93
    const val KEYCODE_STYLUS_BUTTON_PRIMARY = 308
    const val KEYCODE_STYLUS_BUTTON_SECONDARY = 309
    const val KEYCODE_STYLUS_BUTTON_TERTIARY = 310
    const val KEYCODE_STYLUS_BUTTON_TAIL = 311

    /**
     * Maps a hardware stylus / Lenovo Remote Control keycode to an in-app action.
     * Returns null when the Stylus Pro extension is disabled, when a text input is focused
     * (for volume/page keys so normal typing/media isn't hijacked), or for unmapped keys.
     */
    fun resolveAction(
        keyCode: Int,
        stylusProEnabled: Boolean,
        isPagedMode: Boolean,
        isTextInputFocused: Boolean = false
    ): StylusHardwareAction? {
        if (!stylusProEnabled) return null
        return when (keyCode) {
            KEYCODE_STYLUS_BUTTON_PRIMARY -> StylusHardwareAction.TOGGLE_PEN_ERASER
            KEYCODE_STYLUS_BUTTON_SECONDARY,
            KEYCODE_STYLUS_BUTTON_TAIL -> StylusHardwareAction.UNDO_STROKE
            KEYCODE_PAGE_DOWN -> if (!isTextInputFocused && isPagedMode) StylusHardwareAction.NEXT_PAGE else null
            KEYCODE_PAGE_UP -> if (!isTextInputFocused && isPagedMode) StylusHardwareAction.PREVIOUS_PAGE else null
            KEYCODE_VOLUME_DOWN -> if (!isTextInputFocused && isPagedMode) StylusHardwareAction.NEXT_PAGE else null
            KEYCODE_VOLUME_UP -> if (!isTextInputFocused && isPagedMode) StylusHardwareAction.PREVIOUS_PAGE else null
            else -> null
        }
    }
}
