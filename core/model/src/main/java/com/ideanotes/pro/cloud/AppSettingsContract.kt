package com.ideanotes.pro.cloud

import kotlinx.coroutines.flow.StateFlow

const val DEFAULT_GEMINI_MODEL = "gemini-3.5-flash-lite"

enum class AiBackendMode(val label: String) {
    LOCAL_ON_DEVICE("Local AI"),
    GEMINI_CLOUD("Cloud");

    companion object {
        fun fromStoredName(raw: String?): AiBackendMode =
            entries.firstOrNull { it.name == raw } ?: GEMINI_CLOUD
    }
}

data class CloudModelPreset(
    val id: String,
    val label: String,
    val badge: String
)

enum class CloudAiProvider(
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val signupHint: String,
    val isOpenAiCompatible: Boolean,
    val requiresApiKey: Boolean,
    val freeModels: List<CloudModelPreset>
) {
    GEMINI(
        displayName = "Google Gemini",
        defaultBaseUrl = "https://generativelanguage.googleapis.com",
        defaultModel = "gemini-3.5-flash-lite",
        signupHint = "Free key (or AI Pro credits): aistudio.google.com/apikey",
        isOpenAiCompatible = false,
        requiresApiKey = true,
        freeModels = listOf(
            CloudModelPreset("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite", "Free • High Quota"),
            CloudModelPreset("gemini-3.6-flash", "Gemini 3.6 Flash", "Free"),
            CloudModelPreset("gemini-3.8-flash", "Gemini 3.8 Flash", "Free • Latest"),
            CloudModelPreset("gemini-4-hydrogen", "Gemini 4 Hydrogen", "Free • New"),
            CloudModelPreset("gemini-4-neon", "Gemini 4 Neon", "AI Pro Credits"),
            CloudModelPreset("gemini-2.5-flash", "Gemini 2.5 Flash", "Free • Legacy")
        )
    ),
    OPENCODE_ZEN(
        displayName = "OpenCode Zen",
        defaultBaseUrl = "https://opencode.ai/zen/v1",
        defaultModel = "deepseek-v4.1-flash-free",
        signupHint = "Free key (same as Obsidian OpenCode): opencode.ai/auth",
        isOpenAiCompatible = true,
        requiresApiKey = true,
        freeModels = listOf(
            CloudModelPreset("deepseek-v4.1-flash-free", "DeepSeek V4.1 Flash", "Free"),
            CloudModelPreset("big-pickle", "Big Pickle", "Free"),
            CloudModelPreset("mimo-v2.6-flash-free", "MiMo V2.6 Flash", "Free"),
            CloudModelPreset("nemotron-3-ultra-free", "Nemotron 3 Ultra", "Free")
        )
    ),
    OPENROUTER(
        displayName = "OpenRouter",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultModel = "openrouter/free",
        signupHint = "Free key (no card): openrouter.ai/keys",
        isOpenAiCompatible = true,
        requiresApiKey = true,
        freeModels = listOf(
            CloudModelPreset("openrouter/free", "Auto Free Router", "Free • Best"),
            CloudModelPreset("deepseek/deepseek-r1:free", "DeepSeek R1", "Free • Reasoning"),
            CloudModelPreset("deepseek/deepseek-chat:free", "DeepSeek V3", "Free • Chat")
        )
    ),
    NVIDIA_NIM(
        displayName = "NVIDIA NIM",
        defaultBaseUrl = "https://integrate.api.nvidia.com/v1",
        defaultModel = "deepseek-ai/deepseek-v4-flash",
        signupHint = "Free developer key: build.nvidia.com",
        isOpenAiCompatible = true,
        requiresApiKey = true,
        freeModels = listOf(
            CloudModelPreset("deepseek-ai/deepseek-v4-flash", "DeepSeek V4 Flash", "Free"),
            CloudModelPreset("deepseek-ai/deepseek-r1", "DeepSeek R1", "Free • Reasoning"),
            CloudModelPreset("nvidia/nemotron-3.5-lightning-30b-a3b", "Nemotron 3.5 30B", "Free • Fast"),
            CloudModelPreset("meta/llama-3.3-70b-instruct", "Llama 3.3 70B", "Free")
        )
    ),
    GROQ(
        displayName = "Groq",
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        defaultModel = "qwen/qwen3.8-27b",
        signupHint = "Free key (no card, 30 RPM): console.groq.com/keys",
        isOpenAiCompatible = true,
        requiresApiKey = true,
        freeModels = listOf(
            CloudModelPreset("qwen/qwen3.8-27b", "Qwen 3.8 27B", "Free • 450 tok/s"),
            CloudModelPreset("openai/gpt-oss-120b", "GPT-OSS 120B", "Free"),
            CloudModelPreset("openai/gpt-oss-20b", "GPT-OSS 20B", "Free • Fast")
        )
    ),
    DEEPSEEK_DIRECT(
        displayName = "DeepSeek Direct",
        defaultBaseUrl = "https://api.deepseek.com/v1",
        defaultModel = "deepseek-flash",
        signupHint = "API key: platform.deepseek.com",
        isOpenAiCompatible = true,
        requiresApiKey = true,
        freeModels = listOf(
            CloudModelPreset("deepseek-flash", "DeepSeek V4.1 Flash", "Low Cost"),
            CloudModelPreset("deepseek-v4-pro", "DeepSeek V4 Pro", "Flagship")
        )
    ),
    CUSTOM_OPENAI(
        displayName = "Custom / Ollama",
        defaultBaseUrl = "http://localhost:11434/v1",
        defaultModel = "deepseek-r1:8b",
        signupHint = "Any OpenAI-compatible URL (Ollama, LM Studio, Cerebras)",
        isOpenAiCompatible = true,
        requiresApiKey = false,
        freeModels = listOf(
            CloudModelPreset("deepseek-r1:8b", "DeepSeek R1 8B (Ollama)", "Local"),
            CloudModelPreset("qwen2.5:7b", "Qwen 2.5 7B (Ollama)", "Local")
        )
    );

    companion object {
        fun fromStoredName(raw: String?): CloudAiProvider =
            entries.firstOrNull { it.name == raw } ?: GEMINI
    }
}

data class AppSettings(
    val geminiApiKey: String = "",
    val preferredModel: String = DEFAULT_GEMINI_MODEL,
    val isCustomApiKey: Boolean = false,
    val lastBackupAtMillis: Long? = null,
    val lastBackupUri: String? = null,
    val aiBackendMode: AiBackendMode = AiBackendMode.GEMINI_CLOUD,
    val activeLocalModelId: String? = null,
    val cloudProvider: CloudAiProvider = CloudAiProvider.GEMINI,
    val cloudBaseUrl: String = "",
    val webSearchEnabled: Boolean = true
) {
    val hasApiKey: Boolean
        get() = geminiApiKey.isNotBlank()

    val effectiveCloudBaseUrl: String
        get() = cloudBaseUrl.trim().ifBlank { cloudProvider.defaultBaseUrl }

    val hasCloudConfig: Boolean
        get() = geminiApiKey.isNotBlank() || !cloudProvider.requiresApiKey
}

interface AppSettingsProvider {
    val settings: StateFlow<AppSettings>
    fun getGeminiApiKey(): String
    fun setGeminiApiKey(apiKey: String)
    fun getPreferredModel(): String
    fun setPreferredModel(model: String)
    fun getAiBackendMode(): AiBackendMode
    fun setAiBackendMode(mode: AiBackendMode)
    fun getActiveLocalModelId(): String?
    fun setActiveLocalModelId(modelId: String?)
    fun recordBackup(uri: String?, timestampMillis: Long = System.currentTimeMillis())

    fun getCloudProvider(): CloudAiProvider = CloudAiProvider.GEMINI
    fun setCloudProvider(provider: CloudAiProvider) {}
    fun getCloudBaseUrl(): String = ""
    fun setCloudBaseUrl(baseUrl: String) {}
    fun isWebSearchEnabled(): Boolean = true
    fun setWebSearchEnabled(enabled: Boolean) {}
}
