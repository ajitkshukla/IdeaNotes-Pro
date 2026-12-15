package com.ideanotes.pro.ai

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import com.ideanotes.pro.cloud.AiBackendMode
import com.ideanotes.pro.cloud.AppSettingsProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

data class LocalLlmModelSpec(
    val id: String,
    val displayName: String,
    val badge: String,
    val description: String,
    val downloadUrl: String,
    val filename: String,
    val expectedSizeBytes: Long,
    val contextTokens: Int,
    val isCustomImport: Boolean = false
) {
    val sizeLabel: String
        get() = LocalLlmSizeFormatter.formatCompactSize(expectedSizeBytes)
}

data class ActiveLocalModelDescriptor(
    val modelId: String,
    val displayName: String,
    val filePath: String,
    val contextTokens: Int
)

object LocalLlmCatalog {
    const val QWEN25_05B_ID = "qwen25_05b"
    const val SMOLLM_135M_ID = "smollm_135m"
    const val QWEN25_15B_ID = "qwen25_15b"
    const val CUSTOM_IMPORTED_ID = "custom_imported"
    const val CUSTOM_IMPORTED_FILENAME = "custom_imported.task"

    val MODELS: List<LocalLlmModelSpec> = listOf(
        LocalLlmModelSpec(
            id = QWEN25_05B_ID,
            displayName = "Qwen 2.5 0.5B Instruct",
            badge = "Recommended",
            description = "Fast & accurate for note cleanup, summaries, and Q&A.",
            downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
            filename = "qwen25_05b_q8_ekv1280.task",
            expectedSizeBytes = 521L * 1024L * 1024L,
            contextTokens = 1280
        ),
        LocalLlmModelSpec(
            id = SMOLLM_135M_ID,
            displayName = "SmolLM 135M Instruct",
            badge = "Ultra-Light",
            description = "Instant download & ultra-fast responses on any device.",
            downloadUrl = "https://huggingface.co/litert-community/SmolLM-135M-Instruct/resolve/main/SmolLM-135M-Instruct_multi-prefill-seq_q8_ekv1280.task",
            filename = "smollm_135m_q8_ekv1280.task",
            expectedSizeBytes = 159L * 1024L * 1024L,
            contextTokens = 1280
        ),
        LocalLlmModelSpec(
            id = QWEN25_15B_ID,
            displayName = "Qwen 2.5 1.5B Instruct",
            badge = "Best Quality · 4K Context",
            description = "Strongest reasoning on Snapdragon 8s Gen 4 with 4K context.",
            downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.task",
            filename = "qwen25_15b_q8_ekv4096.task",
            expectedSizeBytes = 1556L * 1024L * 1024L,
            contextTokens = 4096
        )
    )

    fun customImportedSpec(sizeBytes: Long = 0L): LocalLlmModelSpec = LocalLlmModelSpec(
        id = CUSTOM_IMPORTED_ID,
        displayName = "Custom Imported Model",
        badge = "Imported .task",
        description = "User-imported MediaPipe .task model stored privately on device.",
        downloadUrl = "",
        filename = CUSTOM_IMPORTED_FILENAME,
        expectedSizeBytes = sizeBytes.coerceAtLeast(0L),
        contextTokens = 4096,
        isCustomImport = true
    )

    private val KNOWN_MODEL_EXTENSIONS = listOf(".task", ".litertlm", ".bin", ".gguf", ".tflite")
    private val WHITESPACE_SPLIT_REGEX = Regex("""\s+""")

    fun findById(modelId: String): LocalLlmModelSpec? =
        MODELS.firstOrNull { it.id == modelId }

    fun formatDisplayLabel(modelIdOrFilename: String): String {
        val trimmed = modelIdOrFilename.trim()
        if (trimmed.isBlank()) return "On-Device AI"

        findById(trimmed)?.let { return it.displayName }

        if (trimmed.equals(CUSTOM_IMPORTED_ID, ignoreCase = true) ||
            trimmed.equals(CUSTOM_IMPORTED_FILENAME, ignoreCase = true)
        ) {
            return "Custom Imported Model"
        }

        val baseName = trimmed.substringAfterLast('/').substringAfterLast('\\')
        val withoutExtension = KNOWN_MODEL_EXTENSIONS.fold(baseName) { acc, ext ->
            if (acc.endsWith(ext, ignoreCase = true)) {
                acc.dropLast(ext.length)
            } else {
                acc
            }
        }
        val normalized = withoutExtension
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
            .split(WHITESPACE_SPLIT_REGEX)
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                word.replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString()
                }
            }
        return normalized.ifBlank { "On-Device AI" }
    }
}

object LocalLlmSizeFormatter {
    private const val BYTES_PER_MB = 1024.0 * 1024.0
    private const val BYTES_PER_GB = 1024.0 * 1024.0 * 1024.0

    fun formatCompactSize(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        return if (bytes >= BYTES_PER_GB) {
            String.format(Locale.US, "%.2f GB", bytes / BYTES_PER_GB)
        } else {
            val mb = (bytes / BYTES_PER_MB).roundToInt().coerceAtLeast(1)
            "$mb MB"
        }
    }

    fun formatDownloadProgress(bytesDownloaded: Long, totalBytes: Long): String {
        val safeDownloaded = bytesDownloaded.coerceAtLeast(0L)
        val downloadedMb = (safeDownloaded / BYTES_PER_MB).roundToInt()
        return if (totalBytes > 0L) {
            val totalMb = (totalBytes / BYTES_PER_MB).roundToInt().coerceAtLeast(1)
            val percent = ((safeDownloaded.toDouble() / totalBytes.toDouble()) * 100.0)
                .roundToInt()
                .coerceIn(0, 100)
            "Downloading… $downloadedMb / $totalMb MB ($percent%)"
        } else {
            "Downloading… $downloadedMb MB"
        }
    }
}

sealed class LocalLlmDownloadState {
    data object Idle : LocalLlmDownloadState()

    data class Downloading(
        val modelId: String,
        val bytesDownloaded: Long,
        val totalBytes: Long
    ) : LocalLlmDownloadState() {
        val progressFloat: Float
            get() = if (totalBytes > 0L) {
                (bytesDownloaded.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
            } else {
                0f
            }

        val progressPercent: Int
            get() = (progressFloat * 100f).roundToInt().coerceIn(0, 100)

        fun formattedProgress(): String =
            LocalLlmSizeFormatter.formatDownloadProgress(bytesDownloaded, totalBytes)
    }

    data class Importing(val message: String = "Importing .task model…") : LocalLlmDownloadState()

    data class Completed(val modelId: String, val message: String) : LocalLlmDownloadState()

    data class Error(val modelId: String?, val message: String) : LocalLlmDownloadState()
}

class LocalLlmModelManager(
    private val modelsDir: File,
    private val settingsStore: AppSettingsProvider,
    private val httpClient: OkHttpClient = defaultDownloadClient()
) {
    constructor(
        context: Context,
        settingsStore: AppSettingsProvider,
        httpClient: OkHttpClient = defaultDownloadClient()
    ) : this(
        modelsDir = File(context.applicationContext.filesDir, MODELS_DIR_NAME),
        settingsStore = settingsStore,
        httpClient = httpClient
    )

    companion object {
        const val MODELS_DIR_NAME = "local_llm_models"
        private const val BUFFER_SIZE_BYTES = 64 * 1024
        private const val PROGRESS_EMIT_STEP_BYTES = 256L * 1024L

        fun defaultDownloadClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val activeCallRef = AtomicReference<Call?>(null)

    private val _downloadState = MutableStateFlow<LocalLlmDownloadState>(LocalLlmDownloadState.Idle)
    val downloadState: StateFlow<LocalLlmDownloadState> = _downloadState.asStateFlow()

    private val _installedModelIds = MutableStateFlow<Set<String>>(emptySet())
    val installedModelIds: StateFlow<Set<String>> = _installedModelIds.asStateFlow()

    private val _activeModelId = MutableStateFlow<String?>(null)
    val activeModelId: StateFlow<String?> = _activeModelId.asStateFlow()

    init {
        refreshInstalledModels()
    }

    fun refreshInstalledModels() {
        val installed = linkedSetOf<String>()
        for (spec in LocalLlmCatalog.MODELS) {
            val file = File(modelsDir, spec.filename)
            if (file.exists() && file.length() > 0L) {
                installed.add(spec.id)
            }
        }
        val customFile = File(modelsDir, LocalLlmCatalog.CUSTOM_IMPORTED_FILENAME)
        if (customFile.exists() && customFile.length() > 0L) {
            installed.add(LocalLlmCatalog.CUSTOM_IMPORTED_ID)
        }
        _installedModelIds.value = installed

        val storedActive = settingsStore.getActiveLocalModelId()
        val resolvedActive = when {
            storedActive != null && storedActive in installed -> storedActive
            installed.isNotEmpty() -> installed.first().also { settingsStore.setActiveLocalModelId(it) }
            else -> {
                if (storedActive != null) settingsStore.setActiveLocalModelId(null)
                null
            }
        }
        _activeModelId.value = resolvedActive
    }

    fun isModelInstalled(modelId: String): Boolean {
        val file = getModelFile(modelId) ?: return false
        return file.exists() && file.length() > 0L
    }

    fun hasAnyInstalledModel(): Boolean = _installedModelIds.value.isNotEmpty()

    fun getModelFile(modelId: String): File? {
        val filename = when (modelId) {
            LocalLlmCatalog.CUSTOM_IMPORTED_ID -> LocalLlmCatalog.CUSTOM_IMPORTED_FILENAME
            else -> LocalLlmCatalog.findById(modelId)?.filename ?: return null
        }
        return File(modelsDir, filename)
    }

    fun getInstalledSizeBytes(modelId: String): Long {
        val file = getModelFile(modelId) ?: return 0L
        return if (file.exists()) file.length() else 0L
    }

    fun getActiveModelDescriptor(): ActiveLocalModelDescriptor? {
        val currentId = _activeModelId.value ?: settingsStore.getActiveLocalModelId() ?: return null
        val file = getModelFile(currentId) ?: return null
        if (!file.exists() || file.length() <= 0L) return null
        val spec = if (currentId == LocalLlmCatalog.CUSTOM_IMPORTED_ID) {
            LocalLlmCatalog.customImportedSpec(file.length())
        } else {
            LocalLlmCatalog.findById(currentId) ?: return null
        }
        return ActiveLocalModelDescriptor(
            modelId = spec.id,
            displayName = spec.displayName,
            filePath = file.absolutePath,
            contextTokens = spec.contextTokens
        )
    }

    fun setActiveModel(modelId: String): Boolean {
        if (!isModelInstalled(modelId)) return false
        settingsStore.setActiveLocalModelId(modelId)
        settingsStore.setAiBackendMode(AiBackendMode.LOCAL_ON_DEVICE)
        _activeModelId.value = modelId
        return true
    }

    fun deleteModel(modelId: String): Boolean {
        val file = getModelFile(modelId) ?: return false
        val partFile = File(modelsDir, "${file.name}.part")
        if (partFile.exists()) partFile.delete()
        val deleted = !file.exists() || file.delete()
        refreshInstalledModels()
        return deleted
    }

    fun cancelDownload() {
        activeCallRef.getAndSet(null)?.cancel()
        if (_downloadState.value is LocalLlmDownloadState.Downloading) {
            _downloadState.value = LocalLlmDownloadState.Idle
        }
    }

    fun clearDownloadStatus() {
        if (_downloadState.value !is LocalLlmDownloadState.Downloading &&
            _downloadState.value !is LocalLlmDownloadState.Importing
        ) {
            _downloadState.value = LocalLlmDownloadState.Idle
        }
    }

    suspend fun downloadModel(modelId: String): Result<File> = withContext(Dispatchers.IO) {
        val spec = LocalLlmCatalog.findById(modelId)
            ?: return@withContext Result.failure(IllegalArgumentException("Unknown local model: $modelId"))

        if (!modelsDir.exists() && !modelsDir.mkdirs()) {
            val err = IOException("Unable to create local models directory.")
            _downloadState.value = LocalLlmDownloadState.Error(modelId, err.message ?: "Storage error")
            return@withContext Result.failure(err)
        }

        val finalFile = File(modelsDir, spec.filename)
        val partFile = File(modelsDir, "${spec.filename}.part")

        cancelDownload()
        if (partFile.exists()) partFile.delete()

        _downloadState.value = LocalLlmDownloadState.Downloading(
            modelId = modelId,
            bytesDownloaded = 0L,
            totalBytes = spec.expectedSizeBytes
        )

        val request = Request.Builder()
            .url(spec.downloadUrl)
            .header("User-Agent", "IdeaNotesPro/2.7.0 (Android; MediaPipe-GenAI)")
            .build()
        val call = httpClient.newCall(request)
        activeCallRef.set(call)

        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Download failed (HTTP ${response.code}). Check your internet connection and try again.")
                }
                val body = response.body ?: throw IOException("Empty download response from server.")
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: spec.expectedSizeBytes

                var bytesReadTotal = 0L
                var lastReportedBytes = 0L
                val buffer = ByteArray(BUFFER_SIZE_BYTES)

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            if (call.isCanceled()) {
                                throw CancellationException("Download canceled by user.")
                            }
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            bytesReadTotal += read
                            if (bytesReadTotal - lastReportedBytes >= PROGRESS_EMIT_STEP_BYTES) {
                                lastReportedBytes = bytesReadTotal
                                _downloadState.value = LocalLlmDownloadState.Downloading(
                                    modelId = modelId,
                                    bytesDownloaded = bytesReadTotal,
                                    totalBytes = totalBytes
                                )
                            }
                        }
                        output.flush()
                    }
                }

                if (bytesReadTotal <= 0L) {
                    throw IOException("Downloaded model file was empty.")
                }

                _downloadState.value = LocalLlmDownloadState.Downloading(
                    modelId = modelId,
                    bytesDownloaded = bytesReadTotal,
                    totalBytes = totalBytes.coerceAtLeast(bytesReadTotal)
                )

                promotePartFileAtomically(partFile, finalFile)
                refreshInstalledModels()
                setActiveModel(modelId)
                _downloadState.value = LocalLlmDownloadState.Completed(
                    modelId = modelId,
                    message = "${spec.displayName} installed & active (offline)."
                )
                Result.success(finalFile)
            }
        } catch (ce: CancellationException) {
            partFile.delete()
            if (activeCallRef.get() === call) {
                _downloadState.value = LocalLlmDownloadState.Idle
            }
            Result.failure(ce)
        } catch (t: Throwable) {
            partFile.delete()
            if (call.isCanceled()) {
                if (activeCallRef.get() === call) {
                    _downloadState.value = LocalLlmDownloadState.Idle
                }
                Result.failure(CancellationException("Download canceled."))
            } else {
                val msg = t.message?.takeIf { it.isNotBlank() } ?: "Model download failed."
                if (activeCallRef.get() === call) {
                    _downloadState.value = LocalLlmDownloadState.Error(modelId, msg)
                }
                Result.failure(t)
            }
        } finally {
            activeCallRef.compareAndSet(call, null)
        }
    }

    suspend fun importCustomModel(
        contentResolver: ContentResolver,
        uri: Uri
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!modelsDir.exists() && !modelsDir.mkdirs()) {
            val err = IOException("Unable to create local models directory.")
            _downloadState.value = LocalLlmDownloadState.Error(LocalLlmCatalog.CUSTOM_IMPORTED_ID, err.message ?: "Storage error")
            return@withContext Result.failure(err)
        }

        val finalFile = File(modelsDir, LocalLlmCatalog.CUSTOM_IMPORTED_FILENAME)
        val partFile = File(modelsDir, "${LocalLlmCatalog.CUSTOM_IMPORTED_FILENAME}.part")
        if (partFile.exists()) partFile.delete()

        _downloadState.value = LocalLlmDownloadState.Importing("Importing local .task model…")

        try {
            val input = contentResolver.openInputStream(uri)
                ?: throw IOException("Unable to open selected .task file.")
            var copied = 0L
            val buffer = ByteArray(BUFFER_SIZE_BYTES)
            input.use { stream ->
                FileOutputStream(partFile).use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = stream.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        copied += read
                    }
                    output.flush()
                }
            }
            if (copied <= 0L) {
                throw IOException("Selected model file is empty.")
            }
            promotePartFileAtomically(partFile, finalFile)
            refreshInstalledModels()
            setActiveModel(LocalLlmCatalog.CUSTOM_IMPORTED_ID)
            _downloadState.value = LocalLlmDownloadState.Completed(
                modelId = LocalLlmCatalog.CUSTOM_IMPORTED_ID,
                message = "Imported custom .task model (${LocalLlmSizeFormatter.formatCompactSize(copied)})."
            )
            Result.success(finalFile)
        } catch (ce: CancellationException) {
            partFile.delete()
            _downloadState.value = LocalLlmDownloadState.Idle
            throw ce
        } catch (err: Throwable) {
            partFile.delete()
            _downloadState.value = LocalLlmDownloadState.Error(
                modelId = LocalLlmCatalog.CUSTOM_IMPORTED_ID,
                message = err.message ?: "Failed to import .task model."
            )
            Result.failure(err)
        }
    }

    private fun promotePartFileAtomically(partFile: File, finalFile: File) {
        if (finalFile.exists() && !finalFile.delete()) {
            throw IOException("Unable to replace existing model file: ${finalFile.name}")
        }
        if (!partFile.renameTo(finalFile)) {
            partFile.copyTo(finalFile, overwrite = true)
            partFile.delete()
        }
    }
}
