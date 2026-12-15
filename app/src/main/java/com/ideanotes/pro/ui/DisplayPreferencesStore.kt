package com.ideanotes.pro.ui

import android.content.Context

/**
 * SharedPreferences-backed persistence for display preferences.
 */
class DisplayPreferencesStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEInkMode(): Boolean = prefs.getBoolean(KEY_E_INK_MODE, false)

    fun setEInkMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_E_INK_MODE, enabled).apply()
    }

    fun isMinimalistMode(): Boolean = prefs.getBoolean(KEY_MINIMALIST_MODE, true)

    fun setMinimalistMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MINIMALIST_MODE, enabled).apply()
    }

    fun getEInkTone(): EInkTone {
        val saved = prefs.getString(KEY_EINK_TONE, null) ?: return EInkTone.PAPER
        return EInkTone.entries.firstOrNull { it.name == saved } ?: EInkTone.PAPER
    }

    fun setEInkTone(tone: EInkTone) {
        prefs.edit().putString(KEY_EINK_TONE, tone.name).apply()
    }

    fun isDarkMode(): Boolean = prefs.getBoolean(KEY_DARK_MODE, true)

    fun setDarkMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_MODE, enabled).apply()
    }

    fun isDynamicColorEnabled(): Boolean = prefs.getBoolean(KEY_DYNAMIC_COLOR, true)

    fun setDynamicColorEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
    }

    fun isOsHandwritingMode(): Boolean = prefs.getBoolean(KEY_OS_HANDWRITING_MODE, true)

    fun setOsHandwritingMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_OS_HANDWRITING_MODE, enabled).apply()
    }

    companion object {
        private const val PREFS_NAME = "ideanotes_display_prefs"
        private const val KEY_E_INK_MODE = "e_ink_mode"
        private const val KEY_MINIMALIST_MODE = "minimalist_mode"
        private const val KEY_EINK_TONE = "eink_tone"
        private const val KEY_DARK_MODE = "dark_mode"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color_enabled"
        private const val KEY_OS_HANDWRITING_MODE = "os_handwriting_mode"
    }
}
