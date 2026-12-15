package com.ideanotes.pro.extensions

import android.content.Context
import android.content.SharedPreferences

class ExtensionPreferencesStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadEnabledCoreIds(): Set<String> {
        if (!prefs.contains(KEY_ENABLED_CORE_IDS)) {
            return CoreExtensionId.defaultEnabledIds()
        }
        return prefs.getStringSet(KEY_ENABLED_CORE_IDS, emptySet())?.toSet() ?: emptySet()
    }

    fun saveEnabledCoreIds(ids: Set<String>) {
        prefs.edit()
            .putStringSet(KEY_ENABLED_CORE_IDS, ids.toSet())
            .apply()
    }

    fun loadCustomPacks(): List<CustomExtensionPack> {
        val rawJson = prefs.getString(KEY_CUSTOM_PACKS_JSON, null) ?: return emptyList()
        return ExtensionPackCodec.decodePacks(rawJson)
    }

    fun saveCustomPacks(packs: List<CustomExtensionPack>) {
        prefs.edit()
            .putString(KEY_CUSTOM_PACKS_JSON, ExtensionPackCodec.encodePacks(packs))
            .apply()
    }

    fun loadFlashcardProgressJson(): String =
        prefs.getString(KEY_FLASHCARD_SM2_JSON, null) ?: "{}"

    fun saveFlashcardProgressJson(json: String) {
        prefs.edit()
            .putString(KEY_FLASHCARD_SM2_JSON, json)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "ideanotes_extensions"
        private const val KEY_ENABLED_CORE_IDS = "enabled_core_ids"
        private const val KEY_CUSTOM_PACKS_JSON = "custom_packs_json"
        private const val KEY_FLASHCARD_SM2_JSON = "flashcard_sm2_json"
    }
}
