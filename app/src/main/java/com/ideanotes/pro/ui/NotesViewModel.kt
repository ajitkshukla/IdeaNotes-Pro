package com.ideanotes.pro.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ideanotes.pro.ai.CloudAiDispatcher
import com.ideanotes.pro.ai.GeminiAssistantClient
import com.ideanotes.pro.ai.LiveWebSearchClient
import com.ideanotes.pro.ai.LocalLlmAssistantClient
import com.ideanotes.pro.ai.LocalLlmCatalog
import com.ideanotes.pro.ai.LocalLlmDownloadState
import com.ideanotes.pro.ai.NotesAgentAction
import com.ideanotes.pro.ai.LocalLlmModelManager
import com.ideanotes.pro.ai.OpenAiCompatibleAssistantClient
import com.ideanotes.pro.ai.RoutingAiAssistantClient
import com.ideanotes.pro.cloud.AiBackendMode
import com.ideanotes.pro.cloud.AppSettings
import com.ideanotes.pro.cloud.AppSettingsStore
import com.ideanotes.pro.cloud.CloudAiProvider
import com.ideanotes.pro.cloud.DriveBackupManager
import com.ideanotes.pro.data.AppDatabase
import com.ideanotes.pro.data.AttachmentEntity
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.data.CanvasTableData
import com.ideanotes.pro.data.CanvasTableGeometry
import com.ideanotes.pro.data.CanvasTableHitTest
import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.data.NoteSummary
import com.ideanotes.pro.data.PaperTemplate
import com.ideanotes.pro.data.RoomNoteRepository
import com.ideanotes.pro.extensions.CoreExtensionId
import com.ideanotes.pro.extensions.CustomAiActionExtension
import com.ideanotes.pro.extensions.CustomExtensionPack
import com.ideanotes.pro.extensions.CustomTemplateExtension
import com.ideanotes.pro.extensions.DataviewEngine
import com.ideanotes.pro.extensions.DataviewSummary
import com.ideanotes.pro.extensions.ExtensionPackCodec
import com.ideanotes.pro.extensions.ExtensionPreferencesStore
import com.ideanotes.pro.extensions.FlashcardEngine
import com.ideanotes.pro.extensions.FlashcardItem
import com.ideanotes.pro.extensions.RecallRating
import com.ideanotes.pro.extensions.Sm2ProgressCodec
import com.ideanotes.pro.extensions.Sm2State
import com.ideanotes.pro.extensions.TemplateEngine
import com.ideanotes.pro.ink.HandwritingRecognizer
import com.ideanotes.pro.ink.InkBounds
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.knowledge.KnowledgeGraph
import com.ideanotes.pro.knowledge.buildGraph
import com.ideanotes.pro.knowledge.extractTags
import com.ideanotes.pro.media.AudioNoteRecorder
import com.ideanotes.pro.media.CropRect
import com.ideanotes.pro.media.ImageTransformHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class NotesViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = RoomNoteRepository(AppDatabase.getInstance(application).noteDao())
    private val settingsStore = AppSettingsStore(application)
    private val extensionStore = ExtensionPreferencesStore(application)
    val driveBackup = DriveBackupManager(application)
    private val audioRecorder = AudioNoteRecorder(application)

    private val localLlmManager = LocalLlmModelManager(application, settingsStore)
    private val localLlmClient = LocalLlmAssistantClient(application) {
        localLlmManager.getActiveModelDescriptor()
    }
    private val webSearchClient = LiveWebSearchClient()
    private val geminiClient = GeminiAssistantClient(
        apiKeyProvider = { settingsStore.getGeminiApiKey() },
        modelProvider = { settingsStore.getPreferredModel() },
        webSearchEnabledProvider = { settingsStore.isWebSearchEnabled() }
    )
    private val openAiClient = OpenAiCompatibleAssistantClient(
        providerProvider = { settingsStore.getCloudProvider() },
        apiKeyProvider = { settingsStore.getGeminiApiKey() },
        modelProvider = { settingsStore.getPreferredModel() },
        baseUrlProvider = { settingsStore.settings.value.effectiveCloudBaseUrl }
    )
    private val cloudAiDispatcher = CloudAiDispatcher(
        providerProvider = { settingsStore.getCloudProvider() },
        geminiClient = geminiClient,
        openAiClient = openAiClient
    )
    private val routingAiClient = RoutingAiAssistantClient(
        localClient = localLlmClient,
        cloudClient = cloudAiDispatcher,
        backendModeProvider = { settingsStore.getAiBackendMode() },
        isLocalModelInstalledProvider = { localLlmManager.getActiveModelDescriptor() != null },
        hasCloudApiKeyProvider = { settingsStore.settings.value.hasCloudConfig },
        webSearchService = webSearchClient,
        webSearchEnabledProvider = { settingsStore.isWebSearchEnabled() },
        usesNativeCloudWebSearchProvider = { settingsStore.getCloudProvider() == CloudAiProvider.GEMINI },
        cloudProviderNameProvider = { settingsStore.getCloudProvider().displayName }
    )

    private val coordinator = NotesCoordinator(
        repository = repository,
        recognizer = HandwritingRecognizer("en-US"),
        aiService = routingAiClient
    )

    private var previewJob: Job? = null
    private var handwritingJob: Job? = null
    private var autosaveJob: Job? = null
    private var activeAiJob: Job? = null
    private var pomodoroJob: Job? = null
    private var localModelDownloadJob: Job? = null
    private var recordingNoteId: Long? = null
    private var lastCursorOffset: Int? = null

    private val _lastPointerPos = MutableStateFlow(24f to -1f)
    val lastPointerPos: StateFlow<Pair<Float, Float>> = _lastPointerPos.asStateFlow()

    private val _enabledCoreExtensions = MutableStateFlow(extensionStore.loadEnabledCoreIds())
    val enabledCoreExtensions: StateFlow<Set<String>> = _enabledCoreExtensions.asStateFlow()

    private val _customExtensionPacks = MutableStateFlow(extensionStore.loadCustomPacks())
    val customExtensionPacks: StateFlow<List<CustomExtensionPack>> = _customExtensionPacks.asStateFlow()

    private val _pomodoroState = MutableStateFlow(PomodoroUiState())
    val pomodoroState: StateFlow<PomodoroUiState> = _pomodoroState.asStateFlow()

    private val _flashcardProgress = MutableStateFlow(
        Sm2ProgressCodec.decode(extensionStore.loadFlashcardProgressJson())
    )
    val flashcardProgress: StateFlow<Map<String, Sm2State>> = _flashcardProgress.asStateFlow()

    val localLlmDownloadState: StateFlow<LocalLlmDownloadState> = localLlmManager.downloadState
    val installedLocalModelIds: StateFlow<Set<String>> = localLlmManager.installedModelIds
    val activeLocalModelId: StateFlow<String?> = localLlmManager.activeModelId
    val activeLocalModelDisplayLabel: StateFlow<String> = activeLocalModelId
        .map { id -> if (id.isNullOrBlank()) "" else LocalLlmCatalog.formatDisplayLabel(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val noteSummaries: StateFlow<List<NoteSummary>> = repository.observeNoteSummaries()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notes: StateFlow<List<NoteEntity>> = repository.observeAllNotes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val availableFolders: StateFlow<List<String>> = noteSummaries
        .map { allNotes ->
            val customFolders = allNotes.map { it.folder.trim().ifEmpty { "General" } }
            (DEFAULT_FOLDERS + customFolders).distinct()
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DEFAULT_FOLDERS)

    val availableTags: StateFlow<List<String>> = noteSummaries
        .map { allNotes ->
            allNotes.flatMap { extractTags(it.body) }.distinct().sorted()
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val knowledgeGraph: StateFlow<KnowledgeGraph> = notes
        .map { allNotes -> buildGraph(allNotes) }
        .flowOn(Dispatchers.Default)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            KnowledgeGraph(emptyList(), emptyList(), emptyMap())
        )

    val activeTemplates: StateFlow<List<CustomTemplateExtension>> = customExtensionPacks
        .map { packs ->
            ExtensionPackCodec.builtInTemplates() +
                packs.filter { it.enabled }.flatMap { it.templates }
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            ExtensionPackCodec.builtInTemplates()
        )

    val activeCustomAiActions: StateFlow<List<CustomAiActionExtension>> = customExtensionPacks
        .map { packs ->
            packs.filter { it.enabled }.flatMap { it.aiActions }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val flashcards: StateFlow<List<FlashcardItem>> = notes
        .map { allNotes -> FlashcardEngine.extractCards(allNotes) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dataviewSummary: StateFlow<DataviewSummary> = notes
        .map { allNotes -> DataviewEngine.buildSummary(allNotes) }
        .flowOn(Dispatchers.Default)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            DataviewSummary(
                totalNotes = 0,
                totalWords = 0,
                pinnedNotes = 0,
                openTasks = emptyList(),
                completedTasksCount = 0,
                notesByFolder = emptyMap(),
                tagCounts = emptyMap()
            )
        )

    val uiState: StateFlow<EditorUiState> = coordinator.uiState
    val settings: StateFlow<AppSettings> = settingsStore.settings

    val activeAttachments: StateFlow<List<AttachmentEntity>> = coordinator.activeNoteId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeAttachments(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val splitReferenceAttachments: StateFlow<List<AttachmentEntity>> = uiState
        .map { it.splitReferenceNoteId }
        .distinctUntilChanged()
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeAttachments(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            coordinator.initializeIfEmpty()
            scheduleLivePreview(immediate = true)
        }
    }

    suspend fun awaitInitialized() {
        coordinator.awaitInitialized()
    }

    private fun cancelNoteScopedJobs() {
        activeAiJob?.cancel()
        activeAiJob = null
        previewJob?.cancel()
        previewJob = null
        handwritingJob?.cancel()
        handwritingJob = null
        lastCursorOffset = null
        coordinator.cancelAiState()
    }

    private fun stopActiveRecordingIfNeeded(discardForNoteId: Long? = null) {
        if (!uiState.value.isRecordingAudio && recordingNoteId == null) return
        val targetNoteId = recordingNoteId ?: uiState.value.activeNoteId
        recordingNoteId = null
        val recordedFile = audioRecorder.stopRecording()
        coordinator.setRecordingAudio(false)
        if (recordedFile == null) {
            if (discardForNoteId == null) {
                coordinator.showStatus("Could not save the recording. Check free space and record a longer memo.")
            }
            return
        }
        if (discardForNoteId != null && targetNoteId == discardForNoteId) {
            runCatching { recordedFile.delete() }
            return
        }
        if (targetNoteId == null) {
            runCatching { recordedFile.delete() }
            return
        }
        viewModelScope.launch {
            val saved = persistRecordedMemo(
                noteExists = { repository.getNoteById(targetNoteId) != null },
                onDeleted = { recordedFile.delete() }
            ) {
                val memoLabel = "Voice Memo (${SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())})"
                coordinator.addAttachment(
                    type = AttachmentType.AUDIO,
                    uriOrUrl = recordedFile.absolutePath,
                    label = memoLabel,
                    targetNoteId = targetNoteId
                ).getOrThrow()
            }
            if (!saved) coordinator.showStatus("Could not attach the voice memo. The audio file was retained.")
        }
    }

    fun selectNote(note: NoteEntity) {
        if (note.id == uiState.value.activeNoteId) {
            viewModelScope.launch {
                flushAutosaveInternal()
            }
            return
        }
        selectNoteById(note.id)
    }

    fun selectNoteById(noteId: Long) {
        cancelNoteScopedJobs()
        stopActiveRecordingIfNeeded()
        viewModelScope.launch {
            if (!flushAutosaveInternal()) return@launch
            coordinator.tryEditorOperation {
                if (coordinator.selectNoteByIdAsync(noteId) != null) {
                    scheduleLivePreview(immediate = true)
                }
            }
        }
    }

    fun updatePointerPosition(x: Float, y: Float) {
        if (x.isFinite() && y.isFinite()) {
            _lastPointerPos.value = x.coerceAtLeast(0f) to y.coerceAtLeast(0f)
        }
    }

    // Keep the operation across rotation and leave the saved UI draft intact until success.
    data class ReplySave(val reply: String, val completed: Boolean = false)
    private val _replySave = MutableStateFlow<ReplySave?>(null)
    val replySave = _replySave.asStateFlow()

    fun consumeReplySave(saved: ReplySave) {
        if (saved.completed) _replySave.compareAndSet(saved, null)
    }

    fun createNoteFromAiReply(reply: String) {
        if (reply.isBlank() || !_replySave.compareAndSet(null, ReplySave(reply))) return
        cancelNoteScopedJobs()
        stopActiveRecordingIfNeeded()
        viewModelScope.launch {
            try {
                // createNewNote reserves selection before suspending and drains pending edits.
                coordinator.createNoteFromAiReply(reply)
                _replySave.value = ReplySave(reply, completed = true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                _replySave.value = null
                coordinator.showStatus("Could not confirm save. Check your notes before retrying.")
            }
        }
    }

    fun createNewNote() {
        cancelNoteScopedJobs()
        stopActiveRecordingIfNeeded()
        viewModelScope.launch {
            if (!flushAutosaveInternal()) return@launch
            coordinator.tryEditorOperation {
                coordinator.createNewNote()
            }
        }
    }

    fun deleteNote(note: NoteEntity) {
        val isActiveNote = note.id == uiState.value.activeNoteId
        if (isActiveNote) {
            cancelNoteScopedJobs()
        }
        if (recordingNoteId == note.id || (recordingNoteId == null && isActiveNote)) {
            stopActiveRecordingIfNeeded(discardForNoteId = note.id)
        }
        viewModelScope.launch {
            val playingUri = uiState.value.playingAudioUri
            if (playingUri != null) {
                val noteAttachments = repository.getAttachmentsForNote(note.id)
                if (noteAttachments.any { it.uriOrUrl == playingUri }) {
                    audioRecorder.stopPlayback()
                    coordinator.setPlayingAudioUri(null)
                }
            }
            if (!flushAutosaveInternal()) return@launch
            coordinator.deleteNote(note)
        }
    }

    fun updateTitle(title: String) {
        coordinator.updateTitleInMemory(title)
        scheduleDebouncedAutosave()
    }

    internal fun isCurrentGestureInk(noteId: Long?, ink: List<InkStroke>): Boolean {
        val current = uiState.value
        return noteId != null && noteId == current.activeNoteId && !current.isConvertingHandwriting &&
            !current.isPolishingHandwriting && coordinator.matchesReviewedInk(ink)
    }

    internal suspend fun recognizeFraction(noteId: Long?, reviewed: List<InkStroke>): String? =
        coordinator.recognizeFraction(noteId, reviewed)

    internal fun appendReviewedCopy(
        noteId: Long?, preview: String?, ink: List<com.ideanotes.pro.ink.InkStroke>, text: String
    ): Boolean {
        val current = uiState.value
        if (noteId == null || current.activeNoteId != noteId || text.isBlank() ||
            current.isConvertingHandwriting || current.isPolishingHandwriting
        ) return false
        if (preview != null && (current.isPreviewLoading || current.liveHandwritingPreview != preview ||
                !coordinator.matchesReviewedInk(ink) || current.detectedTable != null)
        ) return false
        val separator = if (current.body.isEmpty() || current.body.endsWith("\n")) "" else "\n"
        updateBody(current.body + separator + text)
        if (preview != null) keepPendingHandwritingAsInk()
        return true
    }

    internal fun editBodyIfCurrent(owner: Long?, before: String, after: String): Boolean {
        val now = uiState.value
        if (owner == null || owner != now.activeNoteId || before != now.body || now.isSyncingDrive) {
            showStatus("The note changed. Please try again.")
            return false
        }
        coordinator.updateBodyInMemory(after)
        scheduleDebouncedAutosave()
        return true
    }

    fun updateBody(body: String) {
        var finalBody = body
        if (CoreExtensionId.TEMPLATES.id in _enabledCoreExtensions.value &&
            (body.endsWith(" ") || body.endsWith("\n"))
        ) {
            val state = uiState.value
            val now = Date()
            val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now)
            val timeStr = SimpleDateFormat("HH:mm", Locale.US).format(now)
            val templates = ExtensionPackCodec.builtInTemplates() +
                _customExtensionPacks.value.filter { it.enabled }.flatMap { it.templates }
            val expanded = TemplateEngine.expandTrailingSlashCommand(
                body = body.dropLast(1),
                templates = templates,
                noteTitle = state.title.ifBlank { "Untitled" },
                folder = state.folder.ifBlank { "General" },
                dateStr = dateStr,
                timeStr = timeStr
            )
            if (expanded != null) {
                finalBody = expanded
                coordinator.showStatus("Expanded template")
            }
        }
        coordinator.updateBodyInMemory(finalBody)
        scheduleDebouncedAutosave()
    }

    fun onBodyChangedAtCursor(body: String, cursorIndex: Int): Pair<String, Int>? {
        if (CoreExtensionId.TEMPLATES.id in _enabledCoreExtensions.value) {
            val state = uiState.value
            val now = Date()
            val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now)
            val timeStr = SimpleDateFormat("HH:mm", Locale.US).format(now)
            val templates = ExtensionPackCodec.builtInTemplates() +
                _customExtensionPacks.value.filter { it.enabled }.flatMap { it.templates }
            val expanded = TemplateEngine.expandSlashCommandAtCursor(
                body = body,
                cursorIndex = cursorIndex,
                templates = templates,
                noteTitle = state.title.ifBlank { "Untitled" },
                folder = state.folder.ifBlank { "General" },
                dateStr = dateStr,
                timeStr = timeStr
            )
            if (expanded != null) {
                coordinator.updateBodyInMemory(expanded.first)
                scheduleDebouncedAutosave()
                coordinator.showStatus("Expanded template")
                return expanded
            }
        }
        updateBody(body)
        return null
    }

    fun togglePomodoroRunning() {
        val next = PomodoroStateMachine.toggleRunning(_pomodoroState.value)
        _pomodoroState.value = next
        pomodoroJob?.cancel()
        pomodoroJob = null
        if (next.isRunning) {
            pomodoroJob = viewModelScope.launch {
                while (_pomodoroState.value.isRunning) {
                    delay(1000L)
                    val (ticked, phaseMessage) = PomodoroStateMachine.tickOneSecond(_pomodoroState.value)
                    _pomodoroState.value = ticked
                    if (!phaseMessage.isNullOrBlank()) {
                        coordinator.showStatus(phaseMessage)
                    }
                }
            }
        }
    }

    fun togglePomodoroMode() {
        _pomodoroState.value = PomodoroStateMachine.toggleMode(_pomodoroState.value)
    }

    fun resetPomodoro() {
        pomodoroJob?.cancel()
        pomodoroJob = null
        _pomodoroState.value = PomodoroStateMachine.reset(_pomodoroState.value)
    }

    fun setPomodoroCustomMinutes(focusMinutes: Int, breakMinutes: Int) {
        pomodoroJob?.cancel()
        pomodoroJob = null
        _pomodoroState.value = PomodoroStateMachine.setCustomMinutes(
            state = _pomodoroState.value,
            focusMinutes = focusMinutes,
            breakMinutes = breakMinutes
        )
        val updated = _pomodoroState.value
        coordinator.showStatus("Timer set to ${updated.effectiveFocusMinutes}m focus / ${updated.effectiveBreakMinutes}m break.")
    }

    fun executeAgentAction(
        action: NotesAgentAction,
        onConfirmDelete: (Long) -> Unit = {}
    ) {
        when (action) {
            is NotesAgentAction.AppendNote -> {
                appendToBody(action.text)
                showStatus("Appended AI text to note.")
            }
            is NotesAgentAction.ReplaceNote -> {
                updateBody(action.text)
                showStatus("Replaced note body from AI.")
            }
            is NotesAgentAction.CreateNote -> {
                viewModelScope.launch {
                    if (!flushAutosaveInternal()) return@launch
                    coordinator.tryEditorOperation("Could not create note from AI.") {
                        coordinator.createNewNote(
                            initialTitle = action.title,
                            initialBody = action.body,
                            folder = action.folder
                        )
                        showStatus("Created \"${action.title.ifBlank { "Untitled" }}\".")
                    }
                }
            }
            is NotesAgentAction.RenameNote -> {
                updateTitle(action.title)
                showStatus("Renamed note to \"${action.title}\".")
            }
            is NotesAgentAction.MoveFolder -> {
                updateNoteFolder(action.folder)
                showStatus("Moved note to \"${action.folder}\".")
            }
            is NotesAgentAction.SetPinned -> {
                val activeId = _uiState.value.activeNoteId ?: return
                if (_uiState.value.isPinned != action.pinned) togglePinNote(activeId)
            }
            is NotesAgentAction.AddTasks -> {
                val block = action.items.joinToString("\n") { "- [ ] $it" }
                appendToBody(block)
                showStatus("Added ${action.items.size} task${if (action.items.size == 1) "" else "s"}.")
            }
            is NotesAgentAction.OpenNote -> {
                val target = action.noteId?.let { id -> notes.value.firstOrNull { it.id == id } }
                    ?: notes.value.firstOrNull { it.title.equals(action.title, ignoreCase = true) }
                if (target != null) {
                    selectNote(target)
                } else {
                    showStatus("Note \"${action.title}\" not found.")
                }
            }
            is NotesAgentAction.DeleteNote -> {
                val target = action.noteId?.let { id -> notes.value.firstOrNull { it.id == id } }
                    ?: notes.value.firstOrNull { it.title.equals(action.title, ignoreCase = true) }
                if (target != null) {
                    onConfirmDelete(target.id)
                } else {
                    showStatus("Note \"${action.title}\" not found.")
                }
            }
        }
    }

    fun recordFlashcardReview(
        cardId: String,
        rating: RecallRating,
        nowMillis: Long = System.currentTimeMillis()
    ): Sm2State {
        val current = _flashcardProgress.value[cardId] ?: Sm2State()
        val next = FlashcardEngine.review(current, rating, nowMillis)
        val updated = _flashcardProgress.value + (cardId to next)
        _flashcardProgress.value = updated
        extensionStore.saveFlashcardProgressJson(Sm2ProgressCodec.encode(updated))
        return next
    }

    private fun scheduleDebouncedAutosave() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(AUTOSAVE_DEBOUNCE_MS)
            coordinator.tryFlushAutosave()
        }
    }

    fun flushAutosaveNow() {
        autosaveJob?.cancel()
        autosaveJob = null
        if (!coordinator.hasPendingAutosave) return
        viewModelScope.launch(Dispatchers.IO) {
            withContext(NonCancellable) {
                coordinator.tryFlushAutosave()
            }
        }
    }

    private suspend fun flushAutosaveInternal(): Boolean {
        autosaveJob?.cancel()
        autosaveJob = null
        return coordinator.tryFlushAutosave()
    }

    fun appendToBody(text: String) { viewModelScope.launch { coordinator.appendToBody(text) } }
    fun updateCursorOffset(offset: Int) { lastCursorOffset = offset }
    private val dictationRequest by lazy { DictationRequest(coordinator) }
    private var fallbackDictation: NotesCoordinator.DictationSession? = null

    fun beginDictationSession() {
        dictationRequest.begin(lastCursorOffset)
    }

    private fun dispatchDictation(action: suspend (NotesCoordinator.DictationSession) -> Unit) {
        val session = dictationRequest.live ?: return
        viewModelScope.launch { coordinator.tryEditorOperation("Could not save dictation. Retry saving this note.") { action(session) } }
    }

    fun updateDictationPartial(partial: String) {
        dispatchDictation { coordinator.updateDictationPartial(partial, it) }
    }

    fun commitDictationSegment(segment: String) {
        dispatchDictation { coordinator.commitDictationSegment(segment, it) }
    }

    fun endDictationSession() {
        dispatchDictation { coordinator.endDictationSession(it) }
        dictationRequest.stopLive()
    }

    fun isDictationRequestCurrent(): Boolean = dictationRequest.isCurrent()

    fun beginFallbackDictation(): Boolean {
        fallbackDictation = dictationRequest.takeFallback() ?: return false
        return true
    }

    fun commitFallbackDictation(segment: String) {
        val session = fallbackDictation ?: return
        fallbackDictation = null
        viewModelScope.launch {
            coordinator.tryEditorOperation("Could not save dictation. Retry saving this note.") {
                if (coordinator.commitFallbackDictation(segment, session)) {
                    showStatus("Dictation added to note.")
                } else {
                    showStatus("Note changed. Dictation was not inserted.")
                }
            }
        }
    }
    fun updatePaperTemplate(template: PaperTemplate) { viewModelScope.launch { coordinator.updatePaperTemplate(template) } }
    fun togglePagedMode() { viewModelScope.launch { coordinator.togglePagedMode() } }
    fun toggleSplitView() {
        val activeId = uiState.value.activeNoteId
        val defaultRefId = notes.value.firstOrNull { it.id != activeId }?.id
            ?: notes.value.firstOrNull()?.id
        coordinator.toggleSplitView(defaultRefId)
    }
    fun selectSplitReferenceNote(noteId: Long?) = coordinator.selectSplitReferenceNote(noteId)
    fun swapSplitPanes() {
        cancelNoteScopedJobs()
        stopActiveRecordingIfNeeded()
        viewModelScope.launch {
            if (!flushAutosaveInternal()) return@launch
            coordinator.tryEditorOperation {
                coordinator.swapSplitPanes()
                scheduleLivePreview(immediate = true)
            }
        }
    }
    fun togglePinActiveNote() { viewModelScope.launch { coordinator.togglePinActiveNote() } }
    fun togglePinNote(noteId: Long) { viewModelScope.launch { coordinator.togglePinNote(noteId) } }
    fun updateNoteFolder(folder: String) { viewModelScope.launch { coordinator.updateNoteFolder(folder) } }
    fun selectFolderFilter(folder: String) = coordinator.selectFolderFilter(folder)
    fun selectTagFilter(tag: String?) = coordinator.selectTagFilter(tag)
    fun toggleMarkdownPreview(preview: Boolean? = null) = coordinator.toggleMarkdownPreview(preview)
    fun toggleKnowledgeGraph(show: Boolean) = coordinator.toggleKnowledgeGraph(show)
    fun togglePalmRejection() = coordinator.togglePalmRejection()
    fun toggleAiPanel() = coordinator.toggleAiPanel()

    fun downloadLocalModel(modelId: String) {
        localModelDownloadJob?.cancel()
        localModelDownloadJob = viewModelScope.launch {
            val result = localLlmManager.downloadModel(modelId)
            result.onSuccess {
                localLlmClient.invalidateCache()
                val name = LocalLlmCatalog.findById(modelId)?.displayName ?: "Local AI model"
                coordinator.showStatus("$name installed & active (offline).")
            }.onFailure { err ->
                if (err !is CancellationException) {
                    coordinator.showStatus("Local AI download failed: ${err.message}")
                }
            }
        }
    }

    fun cancelLocalModelDownload() {
        localLlmManager.cancelDownload()
        localModelDownloadJob?.cancel()
        localModelDownloadJob = null
        coordinator.showStatus("Canceled model download.")
    }

    fun selectLocalModel(modelId: String) {
        if (localLlmManager.setActiveModel(modelId)) {
            viewModelScope.launch {
                localLlmClient.invalidateCache()
            }
            val name = LocalLlmCatalog.formatDisplayLabel(modelId)
            coordinator.showStatus("Active on-device AI: $name.")
        }
    }

    fun deleteLocalModel(modelId: String) {
        viewModelScope.launch {
            if (activeLocalModelId.value == modelId) {
                localLlmClient.invalidateCache()
            }
            localLlmManager.deleteModel(modelId)
            coordinator.showStatus("Deleted local AI model to free storage.")
        }
    }

    fun importLocalModelFromUri(uri: Uri) {
        localModelDownloadJob?.cancel()
        localModelDownloadJob = viewModelScope.launch {
            val result = localLlmManager.importCustomModel(getApplication<Application>().contentResolver, uri)
            result.onSuccess {
                localLlmClient.invalidateCache()
                coordinator.showStatus("Imported custom .task model & enabled Local AI.")
            }.onFailure { err ->
                coordinator.showStatus("Model import failed: ${err.message}")
            }
        }
    }

    fun getInstalledLocalModelSizeBytes(modelId: String): Long =
        localLlmManager.getInstalledSizeBytes(modelId)

    fun setAiBackendMode(mode: AiBackendMode) {
        settingsStore.setAiBackendMode(mode)
        val cloudLabel = settingsStore.getCloudProvider().displayName
        coordinator.showStatus(
            when (mode) {
                AiBackendMode.LOCAL_ON_DEVICE -> "Switched AI Assistant to Local AI (Offline)."
                AiBackendMode.GEMINI_CLOUD -> "Switched AI Assistant to $cloudLabel."
            }
        )
    }

    fun toggleCoreExtension(ext: CoreExtensionId) {
        val current = _enabledCoreExtensions.value
        val updated = if (ext.id in current) current - ext.id else current + ext.id
        _enabledCoreExtensions.value = updated
        extensionStore.saveEnabledCoreIds(updated)
        val stateLabel = if (ext.id in updated) "Enabled" else "Disabled"
        coordinator.showStatus("$stateLabel ${ext.title}.")
    }

    fun toggleCustomPack(packId: String) {
        val updated = _customExtensionPacks.value.map { pack ->
            if (pack.id == packId) pack.copy(enabled = !pack.enabled) else pack
        }
        _customExtensionPacks.value = updated
        extensionStore.saveCustomPacks(updated)
    }

    fun removeCustomPack(packId: String) {
        val target = _customExtensionPacks.value.firstOrNull { it.id == packId }
        val updated = _customExtensionPacks.value.filterNot { it.id == packId }
        _customExtensionPacks.value = updated
        extensionStore.saveCustomPacks(updated)
        if (target != null) {
            coordinator.showStatus("Removed extension pack: ${target.name}.")
        }
    }

    fun installStarterStudyPack() {
        val starter = ExtensionPackCodec.starterStudyPack()
        val current = _customExtensionPacks.value
        val existingIndex = current.indexOfFirst { it.id == starter.id }
        val updated = if (existingIndex >= 0) {
            current.mapIndexed { idx, pack ->
                if (idx == existingIndex) pack.copy(enabled = true) else pack
            }
        } else {
            current + starter
        }
        _customExtensionPacks.value = updated
        extensionStore.saveCustomPacks(updated)
        coordinator.showStatus(
            if (existingIndex >= 0) "${starter.name} is already installed and enabled."
            else "Installed ${starter.name}!"
        )
    }

    fun importExtensionPackJson(rawJson: String) {
        ExtensionPackCodec.decodePack(rawJson)
            .onSuccess { pack ->
                val current = _customExtensionPacks.value
                val exists = current.any { it.id == pack.id }
                val updated = if (exists) {
                    current.map { if (it.id == pack.id) pack else it }
                } else {
                    current + pack
                }
                _customExtensionPacks.value = updated
                extensionStore.saveCustomPacks(updated)
                coordinator.showStatus("Imported extension pack: ${pack.name}.")
            }
            .onFailure { err ->
                coordinator.showStatus("Extension import failed: ${err.message}")
            }
    }

    fun exportSampleExtensionPackJson(): String =
        ExtensionPackCodec.encodePack(ExtensionPackCodec.starterStudyPack())

    fun openOrCreateDailyNote() {
        cancelNoteScopedJobs()
        stopActiveRecordingIfNeeded()
        viewModelScope.launch {
            if (!flushAutosaveInternal()) return@launch
            coordinator.tryEditorOperation {
                coordinator.openOrCreateDailyNote()
                scheduleLivePreview(immediate = true)
            }
        }
    }

    fun insertTemplate(template: CustomTemplateExtension) {
        viewModelScope.launch {
            coordinator.insertRenderedTemplate(template)
        }
    }

    fun createNoteFromTemplate(template: CustomTemplateExtension) {
        viewModelScope.launch {
            if (!flushAutosaveInternal()) return@launch
            coordinator.tryEditorOperation("Could not create note from template.") {
                coordinator.createNoteFromTemplate(template)
            }
        }
    }

    private val wikiChoice = MutableStateFlow<String?>(null)
    val ambiguousWikiTitle: StateFlow<String?> = wikiChoice.asStateFlow()
    fun clearWikiChoice() { wikiChoice.value = null }

    fun renameWithLinks(id: Long, expectedTitle: String, newTitle: String) {
        viewModelScope.launch {
            if (!flushAutosaveInternal()) return@launch
            coordinator.tryEditorOperation("Could not rename this note. Check the title and retry.") {
                try {
                    val count = coordinator.renameWithLinks(id, expectedTitle, newTitle)
                    showStatus(when (count) {
                        0 -> "Note renamed."
                        1 -> "Renamed and updated links in one note."
                        else -> "Renamed and updated links in $count notes."
                    })
                } catch (invalid: IllegalArgumentException) {
                    showStatus(invalid.message ?: "Choose another title.")
                }
            }
        }
    }

    fun openOrCreateWikiLink(title: String) {
        cancelNoteScopedJobs()
        stopActiveRecordingIfNeeded()
        viewModelScope.launch {
            if (!flushAutosaveInternal()) return@launch
            coordinator.tryEditorOperation {
                coordinator.openOrCreateWikiLink(title) { wikiChoice.value = it }
                scheduleLivePreview(immediate = true)
            }
        }
    }

    internal val folderImport = FolderImport(
        viewModelScope,
        preview = { files -> coordinator.previewFolder(files) },
        insert = { files, plan, copies ->
            check(coordinator.tryBeginBackupTransfer())
            try {
                coordinator.importFolder(files, plan, copies)
            } finally {
                coordinator.setSyncingDrive(false)
            }
        }
    )

    internal fun readTextFolder(uri: Uri) {
        folderImport.start {
            scanTextFolder(getApplication<Application>().contentResolver, uri)
        }
    }

    private var pendingArchive: MarkdownArchive? = null

    internal suspend fun prepareMarkdownArchive(): Boolean {
        if (pendingArchive != null || !coordinator.tryBeginBackupTransfer()) {
            if (pendingArchive != null) showStatus("Finish the previous ZIP export first.")
            return false
        }
        try {
            val notes = coordinator.markdownSnapshot()
            if (notes.isEmpty()) {
                showStatus("No notes to export.")
                return false
            }
            pendingArchive = MarkdownArchive(notes)
            return true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            showStatus("Could not save and capture all notes. Keep this note open and retry.")
            return false
        } finally {
            coordinator.setSyncingDrive(false)
        }
    }

    internal fun finishMarkdownArchive(uri: Uri?) {
        val archive = pendingArchive
        pendingArchive = null
        if (uri == null) return
        if (archive == null) {
            showStatus("ZIP export expired. Start a new export.")
            return
        }
        viewModelScope.launch {
            if (!coordinator.tryBeginBackupTransfer()) {
                showStatus("ZIP export interrupted. Retry after the current operation finishes.")
                return@launch
            }
            try {
                runInterruptible(Dispatchers.IO) {
                    val resolver = getApplication<Application>().contentResolver
                    // SAF CreateDocument creates a fresh file. Never reopen a previous destination.
                    val output = resolver.openOutputStream(uri, "w") ?: error("No destination")
                    archive.writeTo(output)
                }
                showStatus("Saved Markdown text for ${archive.size} notes.")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                showStatus("ZIP export failed. Discard the incomplete file and retry.")
            } finally {
                coordinator.setSyncingDrive(false)
            }
        }
    }

    internal val pendingTextCopy = PendingTextCopy()
    private var textTarget: NotesCoordinator.TextImportTarget? = null

    internal fun finishTextCopy(uri: Uri?, markdown: Boolean) {
        val document = pendingTextCopy.take()
        if (uri == null) return
        if (document == null) {
            showStatus("Export expired. Select the note and export again.")
            return
        }
        viewModelScope.launch {
            try {
                runInterruptible(Dispatchers.IO) {
                    val resolver = getApplication<Application>().contentResolver
                    val output = runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull()
                        ?: resolver.openOutputStream(uri, "w") ?: error("No destination")
                    document.writeCopy(output, markdown)
                }
                showStatus(if (markdown) "Saved a Markdown copy." else "Saved a plain text copy.")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                showStatus("Could not save the copy. Try another location.")
            }
        }
    }

    internal fun beginTextImport(): Boolean {
        if (textTarget != null) return false
        textTarget = coordinator.textImportTarget()
        return true
    }

    internal fun finishTextImport(uri: Uri?) {
        val target = textTarget
        textTarget = null
        if (uri == null) return
        if (target == null) {
            showStatus("Choose the text file again to import it.")
            return
        }
        viewModelScope.launch {
            val document = try {
                runInterruptible(Dispatchers.IO) {
                    val resolver = getApplication<Application>().contentResolver
                    val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { cursor ->
                            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
                        }
                    TextDocument.read(name) { checkNotNull(resolver.openInputStream(uri)) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                showStatus((error as? TextImportError)?.feedback ?: "Could not read the file. Check access and retry.")
                return@launch
            }
            if (!flushAutosaveInternal()) return@launch
            if (target.version == coordinator.textImportTarget().version) {
                cancelNoteScopedJobs()
                stopActiveRecordingIfNeeded()
            }
            coordinator.tryEditorOperation("Could not confirm import. Check your notes before retrying.") {
                coordinator.importTextCopy(target, document)
                showStatus("Imported a new note. The original file is unchanged.")
            }
        }
    }

    fun importPdfPages(pageUris: List<String>) {
        viewModelScope.launch {
            coordinator.importPdfPages(pageUris)
        }
    }

    fun importPdfDocument(localFileUri: String, displayName: String, pageCount: Int) {
        viewModelScope.launch {
            coordinator.importPdfDocument(localFileUri, displayName, pageCount)
        }
    }

    fun openPdfDocument(attachment: AttachmentEntity) = coordinator.openPdfDocument(attachment)

    fun closePdfDocument() = coordinator.closePdfDocument()

    fun addStroke(stroke: InkStroke) {
        previewJob?.cancel()
        viewModelScope.launch {
            coordinator.addStroke(stroke)
            scheduleLivePreview()
        }
    }

    fun eraseAt(x: Float, y: Float, radius: Float) {
        viewModelScope.launch {
            coordinator.eraseAt(x, y, radius)
            scheduleLivePreview()
        }
    }

    fun beginEraseTransaction() {
        coordinator.beginEraseTransaction()
    }

    fun eraseAtInTransaction(x: Float, y: Float, radius: Float) {
        coordinator.eraseAtInTransaction(x, y, radius)
    }

    fun erasePartiallyInTransaction(x: Float, y: Float, radius: Float) {
        coordinator.eraseAtInTransaction(x, y, radius, partial = true)
    }

    fun endEraseTransaction() {
        viewModelScope.launch {
            if (coordinator.endEraseTransaction()) {
                scheduleLivePreview()
            }
        }
    }

    fun undoStroke() {
        viewModelScope.launch {
            coordinator.undoStroke()
            scheduleLivePreview()
        }
    }

    fun redoStroke() {
        viewModelScope.launch {
            coordinator.redoStroke()
            scheduleLivePreview()
        }
    }

    fun clearStrokes() {
        previewJob?.cancel()
        viewModelScope.launch { coordinator.clearStrokes() }
    }

    fun findStrokeGroupAt(x: Float, y: Float): Set<Int> = coordinator.findStrokeGroupAt(x, y)

    fun findOcrClusterAt(x: Float, y: Float): Set<Int> = coordinator.findOcrClusterAt(x, y)

    fun keepPendingHandwritingAsInk() {
        previewJob?.cancel()
        viewModelScope.launch {
            coordinator.keepPendingHandwritingAsInk()
        }
    }

    fun moveStrokes(indices: Set<Int>, dx: Float, dy: Float) {
        viewModelScope.launch {
            coordinator.moveStrokes(indices, dx, dy)
        }
    }

    fun rotateShapes(indices: Set<Int>, degrees: Float) {
        viewModelScope.launch {
            coordinator.rotateShapes(indices, degrees)
        }
    }

    fun resizeStrokes(indices: Set<Int>, targetBounds: InkBounds) {
        viewModelScope.launch {
            coordinator.resizeStrokes(indices, targetBounds)
        }
    }

    fun deleteSelectedStrokes(indices: Set<Int>) {
        viewModelScope.launch {
            coordinator.deleteSelectedStrokes(indices)
            scheduleLivePreview()
        }
    }

    fun recolorSelectedStrokes(indices: Set<Int>, colorArgb: Long) {
        viewModelScope.launch {
            coordinator.recolorSelectedStrokes(indices, colorArgb)
        }
    }

    fun duplicateSelectedStrokes(indices: Set<Int>, onDuplicated: (Set<Int>) -> Unit = {}) {
        viewModelScope.launch {
            val newIndices = coordinator.duplicateSelectedStrokes(indices)
            onDuplicated(newIndices)
            scheduleLivePreview()
        }
    }

    private val displayDensity: Float
        get() = getApplication<Application>().resources.displayMetrics.density
            .takeIf { it.isFinite() && it > 0f } ?: 1f

    fun convertSelectedStrokesToText(indices: Set<Int>) {
        previewJob?.cancel()
        handwritingJob?.cancel()
        handwritingJob = viewModelScope.launch {
            coordinator.convertSelectedStrokesToText(indices, density = displayDensity)
            scheduleLivePreview()
        }
    }

    fun eraseInBounds(bounds: InkBounds) {
        viewModelScope.launch {
            val removed = coordinator.eraseInBounds(bounds)
            if (removed > 0) {
                coordinator.showStatus("Erased scribbled handwriting.")
                scheduleLivePreview()
            }
        }
    }

    fun commitHandwritingPreview(
        insertAtOffset: Int? = null,
        isMathMode: Boolean = false,
        targetStrokeIndices: Set<Int>? = null,
        forceFreshRecognition: Boolean = false,
        pen: PenConversion? = null
    ) {
        previewJob?.cancel()
        handwritingJob?.cancel()
        handwritingJob = viewModelScope.launch {
            coordinator.commitHandwritingPreview(
                insertAtOffset = insertAtOffset,
                isMathMode = isMathMode,
                targetStrokeIndices = targetStrokeIndices,
                density = displayDensity,
                forceFreshRecognition = forceFreshRecognition, pen = pen
            )
            if (uiState.value.strokes.any { !it.isHighlighter && !it.isShape && !it.isDrawing }) {
                scheduleLivePreview(immediate = true)
            }
        }
    }

    fun convertDetectedTableToCanvasTable() {
        previewJob?.cancel()
        handwritingJob?.cancel()
        handwritingJob = viewModelScope.launch {
            coordinator.convertDetectedTableToCanvasTable(density = displayDensity)
        }
    }

    fun insertDetectedTableAsMarkdown() {
        previewJob?.cancel()
        handwritingJob?.cancel()
        handwritingJob = viewModelScope.launch {
            coordinator.insertDetectedTableAsMarkdown()
        }
    }

    fun polishAndInsertHandwriting(density: Float = displayDensity) {
        previewJob?.cancel()
        handwritingJob?.cancel()
        val isLocalActive = settings.value.aiBackendMode == AiBackendMode.LOCAL_ON_DEVICE &&
            installedLocalModelIds.value.isNotEmpty()
        val safeDensity = if (density.isFinite() && density > 0f) density else displayDensity
        handwritingJob = viewModelScope.launch {
            coordinator.polishAndInsertHandwriting(
                isLocalAiActive = isLocalActive,
                density = safeDensity
            )
        }
    }

    private fun scheduleLivePreview(immediate: Boolean = false) {
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            if (!immediate) delay(480L)
            coordinator.refreshHandwritingPreview()
        }
    }

    fun addAttachment(
        type: AttachmentType,
        uriOrUrl: String,
        label: String,
        posX: Float? = null,
        posY: Float? = null
    ) {
        val resolvedX = posX ?: if (type == AttachmentType.IMAGE) _lastPointerPos.value.first else -1f
        val resolvedY = posY ?: if (type == AttachmentType.IMAGE) _lastPointerPos.value.second else -1f
        viewModelScope.launch {
            coordinator.addAttachment(type, uriOrUrl, label, resolvedX, resolvedY)
        }
    }

    fun addTextBox(
        initialText: String = "",
        posX: Float? = null,
        posY: Float? = null
    ) {
        val resolvedX = posX ?: _lastPointerPos.value.first.takeIf { it >= 0f } ?: 40f
        val resolvedY = posY ?: _lastPointerPos.value.second.takeIf { it >= 0f } ?: 140f
        viewModelScope.launch {
            coordinator.addTextBox(initialText, resolvedX, resolvedY)
        }
    }

    fun addCanvasTable(
        tableData: CanvasTableData = CanvasTableData.create(3, 3),
        posX: Float? = null,
        posY: Float? = null,
        widthDp: Float = 360f,
        heightDp: Float = 180f
    ) {
        val resolvedX = posX ?: _lastPointerPos.value.first.takeIf { it >= 0f } ?: 40f
        val resolvedY = posY ?: _lastPointerPos.value.second.takeIf { it >= 0f } ?: 140f
        viewModelScope.launch {
            coordinator.addBlankCanvasTable(
                tableData = tableData,
                posX = resolvedX,
                posY = resolvedY,
                widthDp = widthDp,
                heightDp = heightDp
            )
        }
    }

    fun updateCanvasTableData(attachment: AttachmentEntity, tableData: CanvasTableData) {
        viewModelScope.launch {
            coordinator.updateCanvasTableData(attachment, tableData)
        }
    }

    fun clearTableCellAt(
        centerX: Float,
        centerY: Float,
        density: Float = displayDensity
    ): Boolean {
        val safeDensity = if (density.isFinite() && density > 0f) density else displayDensity
        val hitsNonBlankCell = activeAttachments.value.any { att ->
            if (att.type != AttachmentType.TABLE.name) return@any false
            val tableData = CanvasTableData.decode(att.uriOrUrl)
            val bounds = CanvasTableGeometry.resolveBoundsPx(
                posX = att.posX,
                posY = att.posY,
                widthDp = att.widthDp,
                heightDp = att.heightDp,
                density = safeDensity
            )
            val hit = CanvasTableHitTest.findTargetCell(
                strokeCenterX = centerX,
                strokeCenterY = centerY,
                tableLeftPx = bounds.left,
                tableTopPx = bounds.top,
                tableWidthPx = bounds.width,
                tableHeightPx = bounds.height,
                rows = tableData.rows,
                cols = tableData.cols
            ) ?: return@any false
            tableData.cells.getOrNull(hit.first)?.getOrNull(hit.second).orEmpty().isNotBlank()
        }
        if (hitsNonBlankCell) {
            viewModelScope.launch {
                coordinator.clearTableCellAt(centerX, centerY, safeDensity)
            }
        }
        return hitsNonBlankCell
    }

    fun updateAttachmentGeometry(
        attachmentId: Long,
        posX: Float,
        posY: Float,
        widthDp: Float,
        heightDp: Float
    ) {
        viewModelScope.launch {
            coordinator.updateAttachmentGeometry(attachmentId, posX, posY, widthDp, heightDp)
        }
    }

    fun updateAttachmentGeometry(attachment: AttachmentEntity) {
        viewModelScope.launch { coordinator.updateAttachmentGeometry(attachment) }
    }

    fun updateAttachment(attachment: AttachmentEntity) {
        viewModelScope.launch { coordinator.updateAttachment(attachment) }
    }

    fun cropAndSaveAttachment(attachment: AttachmentEntity, crop: CropRect) {
        viewModelScope.launch {
            val normalized = crop.normalized()
            val result = withContext(Dispatchers.IO) {
                ImageTransformHelper.cropImageToLocalFile(
                    getApplication(),
                    attachment.uriOrUrl,
                    normalized
                )
            }
            result.onSuccess { croppedUri ->
                coordinator.updateAttachment(
                    attachment.copy(
                        uriOrUrl = croppedUri,
                        cropLeft = 0f,
                        cropTop = 0f,
                        cropRight = 1f,
                        cropBottom = 1f
                    )
                )
                coordinator.showStatus("Cropped image.")
            }.onFailure { err ->
                coordinator.showStatus("Crop failed: ${err.message}")
            }
        }
    }

    fun removeAttachment(attachment: AttachmentEntity) {
        if (attachment.type == AttachmentType.AUDIO.name &&
            uiState.value.playingAudioUri == attachment.uriOrUrl
        ) {
            audioRecorder.stopPlayback()
            coordinator.setPlayingAudioUri(null)
        }
        viewModelScope.launch { coordinator.removeAttachment(attachment) }
    }

    fun toggleAudioRecording() {
        if (uiState.value.isRecordingAudio) {
            stopActiveRecordingIfNeeded()
        } else {
            val targetNoteId = coordinator.tryBeginMemo() ?: return
            runCatching {
                audioRecorder.stopPlayback()
                coordinator.setPlayingAudioUri(null)
                audioRecorder.startRecording {
                    stopActiveRecordingIfNeeded()
                }
                recordingNoteId = targetNoteId
                coordinator.showStatus("Recording voice memo...")
            }.onFailure { err ->
                recordingNoteId = null
                coordinator.setRecordingAudio(false)
                coordinator.showStatus(
                    if (err is SecurityException) "Allow microphone access in app settings, then try again."
                    else "Could not record. Check free space and close other apps using the microphone."
                )
            }
        }
    }

    fun toggleAudioPlayback(uri: String) {
        if (uiState.value.isRecordingAudio) {
            stopActiveRecordingIfNeeded()
        }
        if (uiState.value.playingAudioUri == uri) {
            audioRecorder.stopPlayback()
            coordinator.setPlayingAudioUri(null)
        } else {
            coordinator.setPlayingAudioUri(uri)
            audioRecorder.playAudio(
                uri,
                onError = { msg -> coordinator.showStatus(msg) },
                onFinished = {
                    if (uiState.value.playingAudioUri == uri) {
                        coordinator.setPlayingAudioUri(null)
                    }
                }
            )
        }
    }

    fun askAi(prompt: String) {
        activeAiJob?.cancel()
        activeAiJob = viewModelScope.launch {
            coordinator.askAi(prompt)
        }
    }

    fun cancelAiRequest() {
        activeAiJob?.cancel()
        activeAiJob = null
        coordinator.cancelAiState()
    }

    fun retryLastAiRequest() {
        val lastPrompt = uiState.value.lastAiPrompt
        if (lastPrompt.isNotBlank()) {
            askAi(lastPrompt)
        }
    }

    fun dismissAiError() {
        coordinator.clearAiError()
    }

    fun updateGeminiSettings(apiKey: String, model: String) {
        settingsStore.setGeminiApiKey(apiKey)
        settingsStore.setPreferredModel(model)
        coordinator.showStatus("Saved AI settings ($model).")
    }

    fun updateAiSettings(
        provider: CloudAiProvider,
        apiKey: String,
        model: String,
        customBaseUrl: String,
        webSearchEnabled: Boolean
    ) {
        val resolvedModel = model.trim().ifBlank { provider.defaultModel }
        settingsStore.setCloudProvider(provider)
        settingsStore.setGeminiApiKey(apiKey)
        settingsStore.setPreferredModel(resolvedModel)
        settingsStore.setCloudBaseUrl(
            if (provider == CloudAiProvider.CUSTOM_OPENAI) customBaseUrl.trim() else ""
        )
        settingsStore.setWebSearchEnabled(webSearchEnabled)
        val webLabel = if (webSearchEnabled) "Web ON" else "Web OFF"
        coordinator.showStatus("Saved AI settings (${provider.displayName} · $resolvedModel · $webLabel).")
    }

    fun toggleWebSearch() {
        val nextEnabled = !settingsStore.isWebSearchEnabled()
        settingsStore.setWebSearchEnabled(nextEnabled)
        coordinator.showStatus(
            if (nextEnabled) "Live Web Search enabled for AI Assistant."
            else "Live Web Search disabled."
        )
    }

    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch {
            if (!coordinator.tryBeginBackupTransfer()) return@launch
            try {
                if (!flushAutosaveInternal()) return@launch
                coordinator.showStatus("Saving backup…")
                val (allNotes, allAttachments) = try {
                    repository.getBackupSnapshot()
                } catch (ce: CancellationException) {
                    throw ce
                } catch (err: Exception) {
                    coordinator.showStatus("Could not read notes for backup. Please retry.")
                    return@launch
                }
                driveBackup.exportBackupToUri(uri, allNotes, allAttachments)
                    .onSuccess { summary ->
                        settingsStore.recordBackup(uri.toString(), summary.exportedAt)
                        coordinator.showStatus(summary.message)
                    }
                    .onFailure { err ->
                        coordinator.showStatus("Backup error: ${err.message}")
                    }
            } finally {
                coordinator.setSyncingDrive(false)
            }
        }
    }

    fun importBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            if (!coordinator.tryBeginBackupTransfer()) return@launch
            try {
                if (!flushAutosaveInternal()) return@launch
                cancelNoteScopedJobs()
                coordinator.showStatus("Checking backup before restore…")
                val revision = coordinator.autosaveRevision
                driveBackup.importBackupFromUri(uri)
                    .onSuccess { payload ->
                        try {
                            coordinator.restoreBackupPayload(payload.notes, payload.attachments, revision)
                            scheduleLivePreview(immediate = true)
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (err: Exception) {
                            coordinator.showStatus(
                                if (err is BackupEditConflict)
                                    "Notes changed during restore. Review your edits and try again."
                                else "Restore failed. Check your notes and the backup file before retrying."
                            )
                        }
                    }
                    .onFailure { err ->
                        coordinator.showStatus("Restore error: ${err.message}")
                    }
            } finally {
                coordinator.setSyncingDrive(false)
            }
        }
    }

    fun showStatus(message: String) = coordinator.showStatus(message)
    fun clearStatus() = coordinator.clearStatus()

    override fun onCleared() {
        super.onCleared()
        autosaveJob?.cancel()
        autosaveJob = null
        if (coordinator.hasPendingAutosave) {
            CoroutineScope(Dispatchers.IO).launch {
                coordinator.tryFlushAutosave()
            }
        }
        activeAiJob?.cancel()
        activeAiJob = null
        pomodoroJob?.cancel()
        pomodoroJob = null
        previewJob?.cancel()
        previewJob = null
        handwritingJob?.cancel()
        handwritingJob = null
        localModelDownloadJob?.cancel()
        localLlmManager.cancelDownload()
        localLlmClient.close()
        audioRecorder.release()
    }

    companion object {
        const val AUTOSAVE_DEBOUNCE_MS = 350L
        val DEFAULT_FOLDERS = listOf("All", "General", "Work", "Study", "Personal")
    }
}
