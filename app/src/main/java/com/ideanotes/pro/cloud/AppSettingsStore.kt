package com.ideanotes.pro.cloud

import android.content.Context
import android.content.SharedPreferences
import com.ideanotes.pro.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppSettingsStore(
    private val prefs: SharedPreferences,
    private val buildConfigApiKeyFallback: String = BuildConfig.GEMINI_API_KEY,
    private val apiKeyCipher: ApiKeyCipher? = null
) : AppSettingsProvider {

    constructor(context: Context) : this(
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
        apiKeyCipher = AndroidKeystoreApiKeyCipher()
    )

    companion object {
        const val PREFS_NAME = "ideanotes_pro_settings"
        const val DEFAULT_GEMINI_MODEL = com.ideanotes.pro.cloud.DEFAULT_GEMINI_MODEL

        val AVAILABLE_MODELS: List<String> = CloudAiProvider.GEMINI.freeModels.map { it.id }

        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_PREFERRED_MODEL = "preferred_gemini_model"
        private const val KEY_LAST_BACKUP_AT = "last_backup_at_millis"
        private const val KEY_LAST_BACKUP_URI = "last_backup_uri"
        private const val KEY_AI_BACKEND_MODE = "ai_backend_mode"
        private const val KEY_ACTIVE_LOCAL_MODEL_ID = "active_local_model_id"
        private const val KEY_CLOUD_AI_PROVIDER = "cloud_ai_provider"
        private const val KEY_CLOUD_AI_BASE_URL = "cloud_ai_base_url"
        private const val KEY_AI_WEB_SEARCH_ENABLED = "ai_web_search_enabled"
    }

    private val _settings = MutableStateFlow(readSnapshot())
    override val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    override fun getGeminiApiKey(): String {
        val stored = readStoredGeminiApiKey()
        return stored.ifBlank { buildConfigApiKeyFallback.trim() }
    }

    override fun setGeminiApiKey(apiKey: String) {
        val cleaned = apiKey.trim()
        prefs.edit().apply {
            if (cleaned.isEmpty()) {
                remove(KEY_GEMINI_API_KEY)
            } else {
                val valueToStore = apiKeyCipher?.encrypt(cleaned) ?: cleaned
                putString(KEY_GEMINI_API_KEY, valueToStore)
            }
        }.apply()
        _settings.value = readSnapshot()
    }

    override fun getPreferredModel(): String {
        return prefs.getString(KEY_PREFERRED_MODEL, null)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_GEMINI_MODEL
    }

    override fun setPreferredModel(model: String) {
        val cleaned = model.trim().ifEmpty { DEFAULT_GEMINI_MODEL }
        prefs.edit().putString(KEY_PREFERRED_MODEL, cleaned).apply()
        _settings.value = readSnapshot()
    }

    override fun getAiBackendMode(): AiBackendMode {
        return AiBackendMode.fromStoredName(prefs.getString(KEY_AI_BACKEND_MODE, null))
    }

    override fun setAiBackendMode(mode: AiBackendMode) {
        prefs.edit().putString(KEY_AI_BACKEND_MODE, mode.name).apply()
        _settings.value = readSnapshot()
    }

    override fun getActiveLocalModelId(): String? {
        return prefs.getString(KEY_ACTIVE_LOCAL_MODEL_ID, null)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    override fun setActiveLocalModelId(modelId: String?) {
        val cleaned = modelId?.trim().orEmpty()
        prefs.edit().apply {
            if (cleaned.isEmpty()) remove(KEY_ACTIVE_LOCAL_MODEL_ID)
            else putString(KEY_ACTIVE_LOCAL_MODEL_ID, cleaned)
        }.apply()
        _settings.value = readSnapshot()
    }

    override fun recordBackup(uri: String?, timestampMillis: Long) {
        prefs.edit().apply {
            putLong(KEY_LAST_BACKUP_AT, timestampMillis)
            if (uri.isNullOrBlank()) remove(KEY_LAST_BACKUP_URI)
            else putString(KEY_LAST_BACKUP_URI, uri)
        }.apply()
        _settings.value = readSnapshot()
    }

    override fun getCloudProvider(): CloudAiProvider {
        return CloudAiProvider.fromStoredName(prefs.getString(KEY_CLOUD_AI_PROVIDER, null))
    }

    override fun setCloudProvider(provider: CloudAiProvider) {
        prefs.edit().putString(KEY_CLOUD_AI_PROVIDER, provider.name).apply()
        _settings.value = readSnapshot()
    }

    override fun getCloudBaseUrl(): String {
        return prefs.getString(KEY_CLOUD_AI_BASE_URL, null)?.trim().orEmpty()
    }

    override fun setCloudBaseUrl(baseUrl: String) {
        val cleaned = baseUrl.trim()
        prefs.edit().apply {
            if (cleaned.isEmpty()) remove(KEY_CLOUD_AI_BASE_URL)
            else putString(KEY_CLOUD_AI_BASE_URL, cleaned)
        }.apply()
        _settings.value = readSnapshot()
    }

    override fun isWebSearchEnabled(): Boolean {
        return prefs.getBoolean(KEY_AI_WEB_SEARCH_ENABLED, true)
    }

    override fun setWebSearchEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AI_WEB_SEARCH_ENABLED, enabled).apply()
        _settings.value = readSnapshot()
    }

    private fun readStoredGeminiApiKey(): String {
        val raw = prefs.getString(KEY_GEMINI_API_KEY, null)?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        val cipher = apiKeyCipher ?: return raw
        return if (cipher.isEncrypted(raw)) {
            cipher.decrypt(raw).orEmpty().trim()
        } else {
            val encrypted = cipher.encrypt(raw)
            if (encrypted != raw) {
                prefs.edit().putString(KEY_GEMINI_API_KEY, encrypted).apply()
            }
            raw
        }
    }

    private fun readSnapshot(): AppSettings {
        val storedKey = readStoredGeminiApiKey()
        val effectiveKey = storedKey.ifBlank { buildConfigApiKeyFallback.trim() }
        val lastBackupAt = if (prefs.contains(KEY_LAST_BACKUP_AT)) {
            prefs.getLong(KEY_LAST_BACKUP_AT, 0L).takeIf { it > 0L }
        } else null
        return AppSettings(
            geminiApiKey = effectiveKey,
            preferredModel = getPreferredModel(),
            isCustomApiKey = storedKey.isNotEmpty(),
            lastBackupAtMillis = lastBackupAt,
            lastBackupUri = prefs.getString(KEY_LAST_BACKUP_URI, null),
            aiBackendMode = getAiBackendMode(),
            activeLocalModelId = getActiveLocalModelId(),
            cloudProvider = getCloudProvider(),
            cloudBaseUrl = getCloudBaseUrl(),
            webSearchEnabled = isWebSearchEnabled()
        )
    }
}
