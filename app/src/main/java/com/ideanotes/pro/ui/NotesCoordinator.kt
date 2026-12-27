package com.ideanotes.pro.ui

import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.ai.NotesAgentAction
import com.ideanotes.pro.ai.NotesAgentPolicy
import com.ideanotes.pro.cloud.BackupCodec
import com.ideanotes.pro.cloud.BackupPayload
import com.ideanotes.pro.data.AttachmentEntity
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.data.CanvasTableData
import com.ideanotes.pro.data.CanvasTableGeometry
import com.ideanotes.pro.data.CanvasTableHitTest
import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.data.NoteRepository
import com.ideanotes.pro.data.PaperTemplate
import com.ideanotes.pro.extensions.CustomTemplateExtension
import com.ideanotes.pro.extensions.DailyNoteHelper
import com.ideanotes.pro.extensions.TemplateEngine
import com.ideanotes.pro.ink.DetectedTable
import com.ideanotes.pro.ink.HandDrawnTableDetector
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.InkBounds
import com.ideanotes.pro.ink.InkBodyEdit
import com.ideanotes.pro.ink.InkEngine
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.ShapeStrokeGenerator
import com.ideanotes.pro.ink.StrokeJsonCodec
import com.ideanotes.pro.math.CalculationPreview
import com.ideanotes.pro.math.MathExpressionEvaluator
import com.ideanotes.pro.media.UrlValidator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class EditorUiState(
    val activeNoteId: Long? = null,
    val title: String = "",
    val body: String = "",
    val folder: String = "General",
    val isPinned: Boolean = false,
    val paperTemplate: PaperTemplate = PaperTemplate.RULED,
    val isPaged: Boolean = false,
    val isSplitView: Boolean = false,
    val splitReferenceNoteId: Long? = null,
    val strokes: List<InkStroke> = emptyList(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val stylusOnlyPalmRejection: Boolean = true,
    val liveHandwritingPreview: String = "",
    val mathSolutionPreview: String = "",
    val detectedTable: DetectedTable? = null,
    val isPreviewLoading: Boolean = false,
    val isConvertingHandwriting: Boolean = false,
    val isPolishingHandwriting: Boolean = false,
    val isMarkdownPreview: Boolean = false,
    val selectedFolder: String = "All",
    val selectedTag: String? = null,
    val showKnowledgeGraph: Boolean = false,
    val isRecordingAudio: Boolean = false,
    val dictationCaretOffset: Int? = null,
    val playingAudioUri: String? = null,
    val isAiPanelOpen: Boolean = true,
    val aiLoading: Boolean = false,
    val aiResponse: String = "",
    val proposedAgentActions: List<NotesAgentAction> = emptyList(),
    val aiError: String? = null,
    val lastAiPrompt: String = "",
    val statusMessage: String? = null,
    val isSyncingDrive: Boolean = false,
    val activePdfAttachment: AttachmentEntity? = null
)

internal class BackupEditConflict : IllegalStateException(
    "Notes changed while reading the backup. Review your edits before retrying."
)

/** A single phrase, anchored to the exact visible draft and pen position. */
class PenInsertion(
    val owner: Long?,
    val body: String,
    val offset: Int,
    val ink: List<InkStroke> = emptyList(),
    val inTable: Boolean = false
) {
    fun append(stroke: InkStroke) = PenInsertion(owner, body, offset, ink + stroke, inTable)

    // Match references, never indexes captured before a move, undo or deletion.
    fun resolve(current: List<InkStroke>): Set<Int>? {
        if (ink.isEmpty()) return null
        val indices = linkedSetOf<Int>()
        for (index in current.indices.reversed()) {
            if (current[index] === ink[ink.lastIndex - indices.size]) {
                indices.add(index)
                if (indices.size == ink.size) return indices
            }
        }
        return null
    }
}

class PenConversion(val target: PenInsertion, val stillCurrent: () -> Boolean)

class NotesCoordinator(
    private val repository: NoteRepository,
    private val recognizer: HandwritingRecognitionService,
    private val aiService: AiAssistantService,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default
) {
    private val inkEngine = InkEngine()
    // An edit (including an equal-looking replacement), note load or newer
    // request invalidates any recognition result still in flight.
    private val previewVersion = AtomicLong(0L)
    private val persistenceMutex = Mutex()
    // Creating a note must not block navigation during a slow insert. Only a
    // restore needs to exclude ID allocation while checking its revision.
    // Never acquire persistenceMutex while holding this lock.
    private val insertRestoreMutex = Mutex()
    private val dictationMutex = Mutex()
    // Identity distinguishes a new session even after returning to the same note.
    class DictationSession internal constructor(
        val noteId: Long,
        internal val cursor: Int?,
        internal val originalBody: String
    )
    private var liveSession: DictationSession? = null

    internal fun ownsEditor(session: DictationSession?): Boolean =
        session != null && session === liveSession && session.noteId == _uiState.value.activeNoteId

    // An import must never overwrite a draft flushed while the file was being read.
    private val savedRevision = AtomicLong()
    internal val autosaveRevision: Long get() = savedRevision.get()
    private val selectionVersion = AtomicLong(0L)
    private val initializedDeferred = CompletableDeferred<Unit>()

    // A background save may acknowledge only the exact edit it captured.
    private val pendingEdit = AtomicReference<Any?>(null)
    // A failed or cancelled recovery insert must also retry as an insert.
    private var recoverySourceId: Long? = null
    internal val hasPendingAutosave: Boolean get() = pendingEdit.get() != null

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val _activeNoteId = MutableStateFlow<Long?>(null)
    val activeNoteId: StateFlow<Long?> = _activeNoteId.asStateFlow()

    private val initialTextBoxContent = mutableMapOf<Long, String>()
    private val supersededTextBoxContent = mutableMapOf<Long, MutableSet<String>>()
    @Volatile
    private var dictationAnchorOffset: Int? = null
    @Volatile
    private var dictationLiveSpanLength: Int = 0

    suspend fun awaitInitialized() {
        initializedDeferred.await()
    }

    suspend fun initializeIfEmpty(): NoteEntity {
        return try {
            val existing = repository.getAllNotesSnapshot()
            if (existing.isEmpty()) {
                createNewNote(
                    initialTitle = "Welcome to IdeaNotes Pro",
                    initialBody = "Built for your 13\" Lenovo Idea Tab Pro Gen 2.\n\n" +
                        "• Type with your keyboard and write with your Lenovo Tab Pen Plus on the same page.\n" +
                        "• Watch your handwriting appear in the live preview bar, then double-tap to convert it into text.\n" +
                        "• Use Math mode to solve handwritten equations, Paper Templates, Markdown Preview, [[WikiLinks]], #tags, Knowledge Graph, PDF Import/Export, and the AI panel."
                )
            } else {
                if (_uiState.value.activeNoteId == null) {
                    selectNoteAsync(existing.first())
                }
                existing.first()
            }
        } finally {
            initializedDeferred.complete(Unit)
        }
    }

    fun selectNote(note: NoteEntity) {
        selectionVersion.incrementAndGet()
        val decoded = StrokeJsonCodec.decode(note.inkStrokesJson)
        applySelectedNote(note, decoded)
    }

    suspend fun selectNoteAsync(note: NoteEntity) {
        selectAsync(note.id, note)
    }

    suspend fun selectNoteByIdAsync(noteId: Long): NoteEntity? = selectAsync(noteId, null)

    private suspend fun selectAsync(noteId: Long, detached: NoteEntity?): NoteEntity? {
        val targetVersion = selectionVersion.incrementAndGet()
        return persistenceMutex.withLock {
            if (selectionVersion.get() != targetVersion) return@withLock null
            // Even an inactive snapshot can predate a committed wiki-link repair.
            // Only the entity-taking API supports opening a detached note.
            val note = repository.getNoteById(noteId) ?: detached ?: return@withLock null
            val decoded = withContext(computeDispatcher) {
                StrokeJsonCodec.decode(note.inkStrokesJson)
            }
            applyAfterSaveLocked(targetVersion, note, decoded)
        }
    }

    // The editor remains writable while loading, decoding and saving. Drain any
    // edits made during those suspensions before replacing its state.
    private suspend fun applyAfterSaveLocked(
        targetVersion: Long,
        note: NoteEntity,
        decoded: List<InkStroke>
    ): NoteEntity? {
        var saved: NoteEntity? = null
        while (selectionVersion.get() == targetVersion && hasPendingAutosave) {
            saved = savePendingLocked() ?: break
        }
        if (selectionVersion.get() != targetVersion) return null
        if (saved != null && saved.id == note.id) return saved
        applySelectedNote(note, decoded)
        return note
    }

    private fun applySelectedNote(note: NoteEntity, decodedStrokes: List<InkStroke>) {
        previewVersion.incrementAndGet()
        inkEngine.load(decodedStrokes)
        recoverySourceId = null
        pendingEdit.set(null)
        liveSession = null
        dictationAnchorOffset = null
        dictationLiveSpanLength = 0
        _activeNoteId.value = note.id
        _uiState.value = _uiState.value.copy(
            activeNoteId = note.id,
            dictationCaretOffset = null,
            title = note.title,
            body = note.body,
            folder = note.folder.ifBlank { "General" },
            isPinned = note.isPinned,
            paperTemplate = PaperTemplate.fromName(note.paperTemplate),
            isPaged = note.isPaged,
            strokes = inkEngine.strokes,
            canUndo = inkEngine.canUndo,
            canRedo = inkEngine.canRedo,
            liveHandwritingPreview = "",
            mathSolutionPreview = "",
            detectedTable = null,
            isPreviewLoading = false,
            isPolishingHandwriting = false,
            isConvertingHandwriting = false,
            aiLoading = false,
            aiResponse = "",
            proposedAgentActions = emptyList(),
            aiError = null,
            lastAiPrompt = "",
            statusMessage = null,
            activePdfAttachment = null
        )
    }

    internal data class TextImportTarget(val version: Long, val folder: String)

    internal fun textImportTarget() = TextImportTarget(
        selectionVersion.get(), _uiState.value.selectedFolder.takeUnless { it == "All" } ?: "General"
    )

    internal suspend fun importTextCopy(target: TextImportTarget, document: TextDocument) {
        val created = insertNewNote(document.title, document.body, target.folder)
        persistenceMutex.withLock {
            // A later selection wins, even if the picker or document provider was slow.
            if (selectionVersion.compareAndSet(target.version, target.version + 1)) {
                applyAfterSaveLocked(target.version + 1, created, emptyList())
            }
        }
    }

    suspend fun createNoteFromAiReply(reply: String) {
        createNewNote(initialBody = reply)
        showStatus("Created new note with AI reply.")
    }

    suspend fun createNewNote(
        initialTitle: String = "",
        initialBody: String = "",
        folder: String? = null
    ): NoteEntity {
        val targetVersion = selectionVersion.incrementAndGet()
        val created = insertNewNote(initialTitle, initialBody, folder)
        persistenceMutex.withLock {
            applyAfterSaveLocked(targetVersion, created, emptyList())
        }
        return created
    }

    private suspend fun insertNewNote(initialTitle: String, initialBody: String, folder: String?): NoteEntity {
        val resolvedFolder = folder?.trim()?.ifEmpty { null }
            ?: _uiState.value.selectedFolder.takeUnless { it == "All" }
            ?: "General"
        val draft = NoteEntity(
            title = initialTitle,
            body = initialBody,
            inkStrokesJson = StrokeJsonCodec.encode(emptyList()),
            updatedAt = System.currentTimeMillis(),
            folder = resolvedFolder,
            isPinned = false,
            paperTemplate = PaperTemplate.RULED.name,
            isPaged = false
        )
        val id = insertRestoreMutex.withLock {
            try {
                repository.insertNote(draft)
            } finally {
                // A cancelled insert may have already committed.
                savedRevision.incrementAndGet()
            }
        }
        return repository.getNoteById(id) ?: NoteEntity(
            id = id,
            title = initialTitle,
            body = initialBody,
            folder = resolvedFolder,
            isPaged = false
        )
    }

    suspend fun deleteNote(note: NoteEntity) {
        persistenceMutex.withLock {
            savedRevision.incrementAndGet()
            repository.deleteNote(note)
            if (_uiState.value.splitReferenceNoteId == note.id) {
                _uiState.value = _uiState.value.copy(splitReferenceNoteId = null)
            }
            if (_uiState.value.activeNoteId != note.id) return
            // No later flush may write back a deleted note.
            _activeNoteId.value = null
            _uiState.value = _uiState.value.copy(activeNoteId = null, dictationCaretOffset = null)
            pendingEdit.set(null)
            liveSession = null
            dictationAnchorOffset = null
            dictationLiveSpanLength = 0
            recoverySourceId = null
        }
        val candidate = repository.getAllNotesSnapshot().firstOrNull()
        persistenceMutex.withLock {
            // A successful concurrent selection wins. A missing target must
            // not suppress fallback, and the candidate may since have gone.
            if (_uiState.value.activeNoteId != null) return
            val replacement = candidate?.let { repository.getNoteById(it.id) }
                ?: repository.getAllNotesSnapshot().firstOrNull()
                ?: insertNewNote("", "", null)
            val decoded = withContext(computeDispatcher) {
                StrokeJsonCodec.decode(replacement.inkStrokesJson)
            }
            if (_uiState.value.activeNoteId == null) applySelectedNote(replacement, decoded)
        }
    }

    fun updateTitleInMemory(newTitle: String) {
        _uiState.value = _uiState.value.copy(title = newTitle)
        pendingEdit.set(Any())
    }

    fun updateBodyInMemory(newBody: String) {
        if (dictationAnchorOffset != null) {
            dictationAnchorOffset = null
            dictationLiveSpanLength = 0
        }
        _uiState.value = _uiState.value.copy(body = newBody, dictationCaretOffset = null)
        pendingEdit.set(Any())
    }

    internal suspend fun tryFlushAutosave(): Boolean =
        tryEditorOperation("Save failed. Keep this note open and retry.") { flushPendingAutosave() }

    // A second write can become necessary after the initial flush while a
    // destination loads. Guard the whole operation, including that final drain.
    internal suspend fun tryEditorOperation(
        errorMessage: String = "Could not finish changing notes. Check your notes before retrying.",
        operation: suspend () -> Unit
    ): Boolean = try {
        operation()
        true
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        showStatus(errorMessage)
        false
    }

    suspend fun flushPendingAutosave() {
        persistenceMutex.withLock { savePendingLocked() }
    }

    suspend fun updateTitle(newTitle: String) {
        _uiState.value = _uiState.value.copy(title = newTitle)
        persistActiveNote()
    }

    suspend fun updateBody(newBody: String) {
        _uiState.value = _uiState.value.copy(body = newBody)
        persistActiveNote()
    }

    suspend fun appendToBody(text: String) {
        if (text.isBlank()) return
        val current = _uiState.value.body
        val separator = if (current.isBlank() || current.endsWith("\n")) "" else "\n"
        updateBody(current + separator + text.trim())
    }

    fun beginDictationAt(cursorOffset: Int?): DictationSession? {
        val state = _uiState.value
        liveSession = state.activeNoteId?.let { DictationSession(it, cursorOffset, state.body) }
        val len = _uiState.value.body.length
        dictationAnchorOffset = (cursorOffset ?: len).coerceIn(0, len)
        dictationLiveSpanLength = 0
        _uiState.update { it.copy(dictationCaretOffset = dictationAnchorOffset.takeIf { liveSession != null }) }
        return liveSession
    }

    suspend fun updateDictationPartial(partial: String, session: DictationSession? = liveSession) = dictationMutex.withLock {
        if (!ownsEditor(session)) return@withLock
        if (partial.isEmpty()) return@withLock
        val currentBody = _uiState.value.body
        val anchor = (dictationAnchorOffset ?: currentBody.length).coerceIn(0, currentBody.length)
        if (dictationAnchorOffset == null) {
            dictationAnchorOffset = anchor
        }
        val spanEnd = (anchor + dictationLiveSpanLength).coerceIn(anchor, currentBody.length)
        val inserted = prepareDictationInsertion(currentBody, anchor, spanEnd, partial)
        val newBody = currentBody.substring(0, anchor) + inserted + currentBody.substring(spanEnd)
        dictationLiveSpanLength = inserted.length
        _uiState.value = _uiState.value.copy(body = newBody, dictationCaretOffset = anchor + inserted.length)
        if (newBody != currentBody) pendingEdit.set(Any())
    }

    suspend fun commitDictationSegment(segment: String, session: DictationSession? = liveSession) = dictationMutex.withLock {
        if (!ownsEditor(session)) return@withLock
        if (segment.isEmpty()) return@withLock
        val currentBody = _uiState.value.body
        val anchor = (dictationAnchorOffset ?: currentBody.length).coerceIn(0, currentBody.length)
        val spanEnd = (anchor + dictationLiveSpanLength).coerceIn(anchor, currentBody.length)
        val inserted = prepareDictationInsertion(currentBody, anchor, spanEnd, segment)
        val newBody = currentBody.substring(0, anchor) + inserted + currentBody.substring(spanEnd)
        dictationAnchorOffset = anchor + inserted.length
        dictationLiveSpanLength = 0
        _uiState.update { it.copy(body = newBody, dictationCaretOffset = anchor + inserted.length) }
        persistActiveNote(expectedNoteId = session?.noteId)
    }

    suspend fun commitFallbackDictation(segment: String, cursorOffset: Int?) = dictationMutex.withLock {
        insertFallback(segment, cursorOffset)
    }

    internal suspend fun commitFallbackDictation(segment: String, session: DictationSession): Boolean =
        dictationMutex.withLock {
            if (!ownsEditor(session)) return@withLock false
            // stop() clears the live anchor before automatic fallback. Only reuse
            // its original offset if the editor still contains the original text.
            val cursor = session.cursor.takeIf { _uiState.value.body == session.originalBody }
            if (_uiState.value.body != session.originalBody) {
                dictationAnchorOffset = null
                dictationLiveSpanLength = 0
            }
            insertFallback(segment, cursor)
            true
        }

    private suspend fun insertFallback(segment: String, cursorOffset: Int?) {
        if (segment.isEmpty()) return
        val currentBody = _uiState.value.body
        val anchor = (dictationAnchorOffset ?: cursorOffset ?: currentBody.length).coerceIn(0, currentBody.length)
        val spanEnd = (anchor + dictationLiveSpanLength).coerceIn(anchor, currentBody.length)
        val inserted = prepareDictationInsertion(currentBody, anchor, spanEnd, segment)
        val newBody = currentBody.substring(0, anchor) + inserted + currentBody.substring(spanEnd)
        dictationAnchorOffset = null
        dictationLiveSpanLength = 0
        _uiState.update { it.copy(dictationCaretOffset = null) }
        updateBody(newBody)
    }

    suspend fun endDictationSession(session: DictationSession? = liveSession) = dictationMutex.withLock {
        if (!ownsEditor(session)) return@withLock
        val needsFlush = dictationLiveSpanLength > 0
        // Clear before suspending so an older save cannot reset a new session.
        dictationAnchorOffset = null
        dictationLiveSpanLength = 0
        _uiState.update { it.copy(dictationCaretOffset = null) }
        if (needsFlush) flushPendingAutosave()
    }

    private fun prepareDictationInsertion(
        body: String,
        anchor: Int,
        spanEnd: Int,
        text: String
    ): String {
        val prefixTrimmedEnd = body.substring(0, anchor).trimEnd(' ', '\t')
        val needsCapital = prefixTrimmedEnd.isEmpty() ||
            prefixTrimmedEnd.last() in charArrayOf('.', '?', '!', '\n')
        val casedText = if (needsCapital && text.isNotEmpty() && text[0].isLetter()) {
            text[0].uppercaseChar() + text.substring(1)
        } else {
            text
        }
        val startsWithPunctOrNewline = casedText.isNotEmpty() &&
            casedText[0] in charArrayOf('.', ',', '?', '!', ':', ';', '\n')
        val needsLeadingSpace = anchor > 0 && !body[anchor - 1].isWhitespace() && !startsWithPunctOrNewline
        val needsTrailingSpace = spanEnd < body.length &&
            !body[spanEnd].isWhitespace() &&
            casedText.isNotEmpty() &&
            !casedText.last().isWhitespace() &&
            casedText.last() != '\n'
        val withLeading = if (needsLeadingSpace) " $casedText" else casedText
        return if (needsTrailingSpace) "$withLeading " else withLeading
    }

    suspend fun openOrCreateDailyNote(dateTitle: String = DailyNoteHelper.formatDateTitle()): NoteEntity {
        val cleanDate = dateTitle.trim().ifEmpty { DailyNoteHelper.formatDateTitle() }
        val allNotes = repository.getAllNotesSnapshot()
        val existing = allNotes.firstOrNull {
            it.title.trim().equals(cleanDate, ignoreCase = true)
        }
        return if (existing != null) {
            val selected = selectNoteByIdAsync(existing.id) ?: return existing
            showStatus("Opened daily note: $cleanDate")
            selected
        } else {
            val created = createNewNote(
                initialTitle = cleanDate,
                initialBody = DailyNoteHelper.buildDailyNoteBody(cleanDate),
                folder = "Daily"
            )
            showStatus("Created daily note: $cleanDate")
            created
        }
    }

    suspend fun insertRenderedTemplate(template: CustomTemplateExtension) {
        val state = _uiState.value
        val now = Date()
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now)
        val timeStr = SimpleDateFormat("HH:mm", Locale.US).format(now)
        val rendered = TemplateEngine.render(
            templateBody = template.body,
            noteTitle = state.title.ifBlank { "Untitled" },
            folder = state.folder.ifBlank { "General" },
            dateStr = dateStr,
            timeStr = timeStr
        )
        appendToBody(rendered)
        showStatus("Inserted template: ${template.name}")
    }

    suspend fun createNoteFromTemplate(template: CustomTemplateExtension): NoteEntity {
        val resolvedFolder = _uiState.value.selectedFolder.takeUnless { it == "All" } ?: "General"
        val now = Date()
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now)
        val timeStr = SimpleDateFormat("HH:mm", Locale.US).format(now)
        val rendered = TemplateEngine.render(
            templateBody = template.body,
            noteTitle = template.name.ifBlank { "Untitled" },
            folder = resolvedFolder,
            dateStr = dateStr,
            timeStr = timeStr
        )
        val created = createNewNote(
            initialTitle = template.name,
            initialBody = rendered,
            folder = resolvedFolder
        )
        showStatus("Created note from ${template.name}")
        return created
    }

    suspend fun updatePaperTemplate(template: PaperTemplate) {
        _uiState.value = _uiState.value.copy(paperTemplate = template)
        persistActiveNote()
    }

    suspend fun togglePagedMode() {
        val nextPaged = !_uiState.value.isPaged
        _uiState.value = _uiState.value.copy(isPaged = nextPaged)
        persistActiveNote()
        showStatus(
            if (nextPaged) "Switched to Paged notebook mode."
            else "Switched to Infinite scroll mode."
        )
    }

    fun toggleSplitView(defaultRefNoteId: Long? = null) {
        val nextSplit = !_uiState.value.isSplitView
        val resolvedRef = if (nextSplit && _uiState.value.splitReferenceNoteId == null) {
            defaultRefNoteId
        } else {
            _uiState.value.splitReferenceNoteId
        }
        _uiState.value = _uiState.value.copy(
            isSplitView = nextSplit,
            splitReferenceNoteId = resolvedRef
        )
    }

    fun selectSplitReferenceNote(noteId: Long?) {
        _uiState.value = _uiState.value.copy(splitReferenceNoteId = noteId)
    }

    suspend fun swapSplitPanes() {
        val currentActiveId = _uiState.value.activeNoteId
        val currentRefId = _uiState.value.splitReferenceNoteId ?: return
        if (currentActiveId == currentRefId) return
        // Selection drains pending edits before switching panes.
        selectNoteByIdAsync(currentRefId) ?: return
        _uiState.value = _uiState.value.copy(splitReferenceNoteId = currentActiveId)
        showStatus("Swapped split view panes.")
    }

    suspend fun togglePinActiveNote() {
        val nextPinned = !_uiState.value.isPinned
        _uiState.value = _uiState.value.copy(isPinned = nextPinned)
        persistActiveNote()
    }

    suspend fun togglePinNote(noteId: Long) {
        if (noteId == _uiState.value.activeNoteId) {
            togglePinActiveNote()
            return
        }
        // The repository writes the entire row. Keep the read and write
        // together so a restore or an editor save cannot land between them.
        persistenceMutex.withLock {
            if (noteId == _uiState.value.activeNoteId) {
                _uiState.update { it.copy(isPinned = !it.isPinned) }
                pendingEdit.set(Any())
                savePendingLocked()
            } else {
                val target = repository.getNoteById(noteId) ?: return
                savedRevision.incrementAndGet()
                repository.updateNote(target.copy(isPinned = !target.isPinned))
            }
        }
    }

    suspend fun updateNoteFolder(folder: String) {
        val normalized = folder.trim().ifEmpty { "General" }
        _uiState.value = _uiState.value.copy(folder = normalized)
        persistActiveNote()
    }

    fun selectFolderFilter(folder: String) {
        _uiState.value = _uiState.value.copy(selectedFolder = folder.trim().ifEmpty { "All" })
    }

    fun selectTagFilter(tag: String?) {
        _uiState.value = _uiState.value.copy(selectedTag = tag?.trim()?.ifEmpty { null })
    }

    fun toggleMarkdownPreview(preview: Boolean? = null) {
        _uiState.value = _uiState.value.copy(
            isMarkdownPreview = preview ?: !_uiState.value.isMarkdownPreview
        )
    }

    fun toggleKnowledgeGraph(show: Boolean) {
        _uiState.value = _uiState.value.copy(showKnowledgeGraph = show)
    }

    internal suspend fun renameWithLinks(id: Long, expectedTitle: String, newTitle: String): Int =
        persistenceMutex.withLock {
            fun valid() = _uiState.value.let {
                it.activeNoteId == id && it.title == expectedTitle && !it.isSyncingDrive
            } && recoverySourceId == null
            require(valid()) { "The note changed or a transfer is active. Reopen the note." }
            while (hasPendingAutosave && valid()) savePendingLocked() ?: break
            require(valid() && !hasPendingAutosave) { "Finish saving before renaming." }
            val title = newTitle.trim()
            // Finish the in-memory transition even if the caller leaves during the Room commit.
            withContext(kotlinx.coroutines.NonCancellable) {
                val count = repository.renameWithLinks(id, expectedTitle, title)
                savedRevision.incrementAndGet()
                _uiState.update { latest ->
                    if (latest.activeNoteId != id) latest else latest.copy(
                        title = if (latest.title == expectedTitle) title else latest.title,
                        body = com.ideanotes.pro.knowledge.repairWikiTargets(latest.body, expectedTitle, title)
                    )
                }
                count
            }
        }

    suspend fun openOrCreateWikiLink(title: String, onAmbiguous: (String) -> Unit = {}): NoteEntity? {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return null
        val key = cleanTitle.lowercase(Locale.ROOT)
        val origin = selectionVersion.get()
        val matches = repository.getAllNoteSummariesSnapshot().filter {
            it.title.trim().lowercase(Locale.ROOT) == key
        }
        if (selectionVersion.get() != origin) return null
        if (matches.size > 1) {
            onAmbiguous(cleanTitle)
            return null
        }
        val existing = matches.singleOrNull()
        return if (existing != null) {
            val selected = selectNoteByIdAsync(existing.id) ?: return null
            showStatus("Opened [[${selected.title}]]")
            selected
        } else {
            val created = createNewNote(initialTitle = cleanTitle, initialBody = "")
            showStatus("Created [[$cleanTitle]]")
            created
        }
    }

    suspend fun importPdfPages(
        pageUris: List<String>,
        targetNoteId: Long? = null
    ): Int {
        val noteId = targetNoteId ?: _uiState.value.activeNoteId ?: return 0
        if (pageUris.isEmpty()) return 0
        pageUris.forEachIndexed { index, uri ->
            repository.insertAttachment(
                AttachmentEntity(
                    noteId = noteId,
                    type = AttachmentType.IMAGE.name,
                    uriOrUrl = uri,
                    label = "PDF Page ${index + 1}",
                    posX = 40f,
                    posY = 80f + index * 780f,
                    widthDp = 560f,
                    heightDp = 740f
                )
            )
        }
        val suffix = if (pageUris.size == 1) "" else "s"
        showStatus("Imported ${pageUris.size} PDF page$suffix for annotation.")
        return pageUris.size
    }

    suspend fun importPdfDocument(
        localFileUri: String,
        displayName: String,
        pageCount: Int
    ) {
        val activeId = _uiState.value.activeNoteId ?: return
        val pdfLabel = DisplayLabelPolicy.formatPdfLabel(displayName, pageCount)
        val entity = AttachmentEntity(
            noteId = activeId,
            type = AttachmentType.PDF_DOCUMENT.name,
            uriOrUrl = localFileUri,
            label = pdfLabel
        )
        val insertedId = repository.insertAttachment(entity)
        val inserted = entity.copy(id = insertedId)
        _uiState.value = _uiState.value.copy(activePdfAttachment = inserted)
        showStatus("Opened $pdfLabel.")
    }

    fun openPdfDocument(attachment: AttachmentEntity) {
        _uiState.value = _uiState.value.copy(activePdfAttachment = attachment)
    }

    fun closePdfDocument() {
        _uiState.value = _uiState.value.copy(activePdfAttachment = null)
    }

    fun togglePalmRejection() {
        _uiState.value = _uiState.value.copy(
            stylusOnlyPalmRejection = !_uiState.value.stylusOnlyPalmRejection
        )
    }

    fun toggleAiPanel() {
        _uiState.value = _uiState.value.copy(isAiPanelOpen = !_uiState.value.isAiPanelOpen)
    }

    suspend fun addStroke(stroke: InkStroke) {
        if (inkEngine.addStroke(stroke)) {
            trySaveInkEdit()
        }
    }

    suspend fun eraseAt(x: Float, y: Float, radius: Float) {
        if (inkEngine.eraseNear(x, y, radius) > 0) {
            syncInkStateAndPersist()
        }
    }

    fun beginEraseTransaction() {
        inkEngine.beginEraseTransaction()
    }

    fun eraseAtInTransaction(x: Float, y: Float, radius: Float, partial: Boolean = false): Int {
        val removed = if (partial) inkEngine.eraseNearInTransaction(x, y, radius, partial = true)
        else inkEngine.eraseNearInTransaction(x, y, radius)
        if (removed > 0) {
            publishInkChange()
        }
        return removed
    }

    suspend fun endEraseTransaction(): Boolean {
        val committed = inkEngine.endEraseTransaction()
        if (committed) {
            syncInkStateAndPersist()
        }
        return committed
    }

    suspend fun eraseInBounds(bounds: InkBounds): Int {
        val removed = inkEngine.eraseInBounds(bounds)
        if (removed > 0) {
            syncInkStateAndPersist()
        }
        return removed
    }

    fun findStrokeGroupAt(x: Float, y: Float): Set<Int> {
        return inkEngine.findStrokeGroupAt(x, y)
    }

    fun findOcrClusterAt(x: Float, y: Float): Set<Int> {
        return inkEngine.findOcrStrokeClusterAt(x, y)
    }

    // An equal-looking replacement is still new ink that the user hasn't reviewed.
    internal fun matchesReviewedInk(reviewed: List<InkStroke>): Boolean {
        val current = inkEngine.strokes
        return current.size == reviewed.size && current.indices.all { current[it] === reviewed[it] }
    }

    internal suspend fun recognizeFraction(noteId: Long?, reviewed: List<InkStroke>): String? {
        val version = previewVersion.get()
        fun current(): Boolean {
            val state = _uiState.value
            return noteId != null && state.activeNoteId == noteId && previewVersion.get() == version &&
                state.detectedTable == null && !state.isPreviewLoading && !state.isConvertingHandwriting &&
                !state.isPolishingHandwriting && matchesReviewedInk(reviewed)
        }
        if (!current()) return null
        val strokes = inkEngine.ocrStrokes()
        val (top, bottom) = withContext(computeDispatcher) {
            if (HandDrawnTableDetector.detectTable(strokes) != null) null else FractionLayout.split(strokes)
        } ?: return null
        suspend fun read(group: List<InkStroke>): String? {
            if (!current()) return null
            val result = recognizer.recognize(group).getOrNull()?.trim() ?: return null
            return result.takeIf { current() && it.isNotBlank() && it.length <= 1020 }
        }
        return try {
            val numerator = read(top) ?: return null
            val denominator = read(bottom) ?: return null
            "($numerator)/($denominator)"
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    suspend fun keepPendingHandwritingAsInk() {
        val locked = inkEngine.lockPendingOcrStrokesAsInk()
        if (locked > 0) {
            _uiState.value = _uiState.value.copy(
                liveHandwritingPreview = "",
                mathSolutionPreview = "",
                detectedTable = null,
                isPreviewLoading = false
            )
            // The reviewed text and locked strokes share a pending draft. Leave
            // both available to the next flush if the immediate write fails.
            if (trySaveInkEdit()) showStatus("Kept handwriting as ink — ready to write more.")
        }
    }

    suspend fun moveStrokes(indices: Set<Int>, dx: Float, dy: Float): Boolean {
        val moved = inkEngine.translateStrokes(indices, dx, dy)
        if (moved) {
            trySaveInkEdit()
        }
        return moved
    }

    suspend fun rotateShapes(indices: Set<Int>, degrees: Float): Boolean {
        val rotated = inkEngine.rotateShapes(indices, degrees)
        if (rotated) trySaveInkEdit()
        return rotated
    }

    suspend fun resizeStrokes(indices: Set<Int>, targetBounds: InkBounds): Boolean {
        val resized = inkEngine.resizeStrokes(indices, targetBounds)
        if (resized) {
            trySaveInkEdit()
        }
        return resized
    }

    suspend fun deleteSelectedStrokes(indices: Set<Int>) {
        val removed = inkEngine.deleteStrokes(indices)
        if (removed > 0 && trySaveInkEdit()) {
            val suffix = if (removed == 1) "" else "s"
            showStatus("Deleted $removed selected stroke$suffix.")
        }
    }

    suspend fun recolorSelectedStrokes(indices: Set<Int>, colorArgb: Long) {
        if (inkEngine.recolorStrokes(indices, colorArgb)) {
            syncInkStateAndPersist()
            showStatus("Recolored selected strokes.")
        }
    }

    suspend fun duplicateSelectedStrokes(indices: Set<Int>): Set<Int> {
        val newIndices = inkEngine.duplicateStrokes(indices)
        if (newIndices.isNotEmpty()) {
            syncInkStateAndPersist()
            val suffix = if (newIndices.size == 1) "" else "s"
            showStatus("Duplicated ${newIndices.size} stroke$suffix.")
        }
        return newIndices
    }

    suspend fun convertSelectedStrokesToText(
        indices: Set<Int>,
        density: Float = 1f
    ): Result<String> {
        val allStrokes = inkEngine.strokes
        val validIndices = indices.filter { it in allStrokes.indices }.toSet()
        if (validIndices.isEmpty()) {
            showStatus("No strokes selected to convert.")
            return Result.success("")
        }
        val indexedSelected = validIndices.sorted().map { it to allStrokes[it] }
        val tableResult = tryConvertIndexedStrokesForInteractiveTables(
            indexedCandidates = indexedSelected,
            expandToAllPendingInHitTables = false,
            isMathMode = false,
            density = density
        )
        if (tableResult != null) {
            return tableResult
        }
        val selected = indexedSelected.map { it.second }
        val originNoteId = _uiState.value.activeNoteId
        _uiState.update {
            it.copy(
                isConvertingHandwriting = true,
                statusMessage = "Converting selected strokes to text..."
            )
        }
        val result = try {
            recognizer.recognize(selected)
        } finally {
            _uiState.update { it.copy(isConvertingHandwriting = false) }
        }
        if (_uiState.value.activeNoteId != originNoteId) return Result.success("")
        result.onSuccess { recognized ->
            val trimmed = recognized.trim()
            if (trimmed.isBlank()) {
                showStatus("No text detected in selected strokes.")
            } else {
                val body = _uiState.value.body
                val separator = if (body.isBlank() || body.endsWith("\n")) "" else "\n"
                val replacement = body + separator + trimmed
                if (selected.any { target -> inkEngine.strokes.none { it === target } }) return Result.success("")
                if (inkEngine.deleteStrokeReferences(selected, InkBodyEdit(body, replacement)) == 0) {
                    return Result.success("")
                }
                publishInkChange(replacement)
                persistActiveNote(expectedNoteId = originNoteId)
                if (_uiState.value.activeNoteId == originNoteId) showStatus("Converted selected strokes to text.")
            }
        }.onFailure { err ->
            showStatus("Handwriting error: ${err.message}")
        }
        return result
    }

    // Publish the changed strokes and undo history before suspending. The pending
    // revision survives a failed write, so retry saves the edit without replaying it.
    private suspend fun trySaveInkEdit(): Boolean =
        tryEditorOperation("Save failed. Keep this note open and retry.") {
            syncInkStateAndPersist()
        }

    suspend fun undoStroke() = applyInkHistory(undo = true)

    suspend fun redoStroke() = applyInkHistory(undo = false)

    private suspend fun applyInkHistory(undo: Boolean) {
        val state = _uiState.value
        val edit = if (undo) inkEngine.nextUndoBodyEdit else inkEngine.nextRedoBodyEdit
        val body = edit?.applyTo(state.body, undo)
        if (edit != null && body == null) {
            showStatus("Converted text has changed. Undo the text edit first to protect your note.")
            return
        }
        val changed = if (undo) inkEngine.undo() else inkEngine.redo()
        if (!changed) return
        publishInkChange(body)
        tryEditorOperation("Save failed. Keep this note open and retry.") {
            persistActiveNote(expectedNoteId = state.activeNoteId)
        }
    }

    suspend fun clearStrokes() {
        if (inkEngine.clear()) {
            _uiState.value = _uiState.value.copy(
                liveHandwritingPreview = "",
                mathSolutionPreview = "",
                detectedTable = null,
                isPreviewLoading = false
            )
            syncInkStateAndPersist()
        }
    }

    suspend fun clearOcrStrokes() {
        if (inkEngine.clearOcrStrokes()) {
            _uiState.value = _uiState.value.copy(
                liveHandwritingPreview = "",
                mathSolutionPreview = "",
                detectedTable = null,
                isPreviewLoading = false
            )
            syncInkStateAndPersist()
        } else {
            _uiState.value = _uiState.value.copy(
                liveHandwritingPreview = "",
                mathSolutionPreview = "",
                detectedTable = null,
                isPreviewLoading = false
            )
        }
    }

    /**
     * Updates the live handwriting-to-text preview WITHOUT mutating the note body.
     * Also computes a live math solution preview when the recognized text is a valid math expression.
     * The user commits this preview to the note by double-tapping.
     */
    suspend fun refreshHandwritingPreview(): Result<String> {
        val request = previewVersion.incrementAndGet()
        val strokes = inkEngine.ocrStrokes()
        if (strokes.isEmpty()) {
            _uiState.value = _uiState.value.copy(
                liveHandwritingPreview = "",
                mathSolutionPreview = "",
                detectedTable = null,
                isPreviewLoading = false
            )
            return Result.success("")
        }
        val table = HandDrawnTableDetector.detectTable(strokes)
        if (table != null) {
            val previewLabel = "Table (${table.rows} × ${table.cols})"
            _uiState.value = _uiState.value.copy(
                detectedTable = table,
                liveHandwritingPreview = previewLabel,
                mathSolutionPreview = "",
                isPreviewLoading = false
            )
            return Result.success(previewLabel)
        }
        _uiState.value = _uiState.value.copy(isPreviewLoading = true, detectedTable = null)
        val result = recognizer.recognize(strokes)
        if (previewVersion.get() != request) return Result.success("")
        result.onSuccess { recognized ->
            val trimmed = recognized.trim()
            val mathSolved = withContext(computeDispatcher) {
                CalculationPreview.render(trimmed).orEmpty()
            }
            if (previewVersion.get() != request) return Result.success("")
            _uiState.value = _uiState.value.copy(
                liveHandwritingPreview = trimmed,
                mathSolutionPreview = mathSolved,
                detectedTable = null,
                isPreviewLoading = false
            )
        }.onFailure {
            _uiState.value = _uiState.value.copy(
                detectedTable = null,
                isPreviewLoading = false
            )
        }
        return result
    }

    /**
     * Triggered on double-tap: converts/commits the current handwriting preview into
     * the unified note body and clears the converted ink strokes (undoable).
     * When [isMathMode] is true and the preview evaluates as a valid math expression,
     * inserts the solved equation (`normalizedExpression = formattedResult`).
     */
    suspend fun commitHandwritingPreview(
        insertAtOffset: Int? = null,
        isMathMode: Boolean = false,
        targetStrokeIndices: Set<Int>? = null,
        density: Float = 1f,
        forceFreshRecognition: Boolean = false,
        pen: PenConversion? = null
    ): Result<String> {
        if (_uiState.value.isConvertingHandwriting) return Result.success("")
        val source = _uiState.value
        val originVersion = selectionVersion.get()
        val allowed = pen?.target?.resolve(source.strokes)
        fun currentDraft(): Boolean {
            val now = _uiState.value
            if (originVersion != selectionVersion.get() || source.activeNoteId != now.activeNoteId) return false
            if (insertAtOffset != null && source.body != now.body) return false
            if (source.strokes !== now.strokes) {
                // Manual OCR may finish after new strokes were appended. InkEngine
                // snapshots copy the list but retain the original stroke references.
                val original = source.strokes
                val current = now.strokes
                if (pen != null || current.size <= original.size) return false
                if (original.indices.any { original[it] !== current[it] }) return false

                // deleteStrokeReferences removes every occurrence of a target.
                // Reject an appended alias rather than deleting new ink.
                val identities = java.util.Collections.newSetFromMap(
                    java.util.IdentityHashMap<InkStroke, Boolean>()
                )
                identities.addAll(original)
                if ((original.size until current.size).any { current[it] in identities }) return false
            }
            if (pen == null) return true
            val anchor = pen.target
            return allowed != null && pen.stillCurrent() && anchor.owner == now.activeNoteId &&
                anchor.body == now.body && insertAtOffset == anchor.offset && anchor.offset in 0..now.body.length
        }
        suspend fun replaceInk(converted: List<InkStroke>, textToCommit: String): Boolean {
            // Publish the replacement before suspending for persistence. Saving the body
            // first could leave both ink and text on disk or resume in a different note.
            if (!currentDraft()) return false
            val body = _uiState.value.body
            val replacement = if (insertAtOffset != null) {
                TextFormattingHelper.insertWordsAt(body, insertAtOffset, textToCommit).text
            } else {
                val separator = if (body.isBlank() || body.endsWith("\n")) "" else "\n"
                body + separator + textToCommit.trim()
            }
            if (inkEngine.deleteStrokeReferences(converted, InkBodyEdit(body, replacement)) == 0) {
                return false
            }
            publishInkChange(replacement)
            return tryEditorOperation("Save failed. Keep this note open and retry.") {
                persistActiveNote(expectedNoteId = source.activeNoteId)
            } && _uiState.value.activeNoteId == source.activeNoteId
        }
        if (!currentDraft()) return Result.success("")
        if (targetStrokeIndices != null && targetStrokeIndices.isNotEmpty()) {
            val allStrokes = inkEngine.strokes
            val validIndices = targetStrokeIndices.filter {
                it in allStrokes.indices &&
                    !allStrokes[it].isHighlighter &&
                    !allStrokes[it].isShape &&
                    !allStrokes[it].isDrawing
            }.toSet()
            if (validIndices.isNotEmpty()) {
                val indexedSelected = inkEngine.ocrStrokesWithIndices(allowedIndices = validIndices)
                val selectedStrokes = indexedSelected.map { it.second }
                if (selectedStrokes.isEmpty()) {
                    showStatus("No text detected in selected handwriting.")
                    return Result.success("")
                }
                val tableInSelection = HandDrawnTableDetector.detectTable(selectedStrokes)
                if (tableInSelection != null) {
                    return convertDetectedTableToCanvasTable(
                        table = tableInSelection,
                        indexedPending = indexedSelected,
                        density = density
                    )
                }
                val fullIndexedPending = inkEngine.ocrStrokesWithIndices()
                val fullPendingStrokes = fullIndexedPending.map { it.second }
                val fullDetectedTable = HandDrawnTableDetector.detectTable(fullPendingStrokes)
                if (fullDetectedTable != null) {
                    val clusterCenter = computeStrokesCenter(selectedStrokes)
                    val hitsDetectedTable = clusterCenter != null &&
                        fullDetectedTable.bounds.intersectsPoint(clusterCenter.first, clusterCenter.second, padding = 24f)
                    if (hitsDetectedTable) {
                        return convertDetectedTableToCanvasTable(
                            table = fullDetectedTable,
                            indexedPending = fullIndexedPending,
                            density = density
                        )
                    }
                }
                val tableResult = tryConvertIndexedStrokesForInteractiveTables(
                    indexedCandidates = indexedSelected,
                    expandToAllPendingInHitTables = true,
                    isMathMode = isMathMode,
                    density = density
                )
                if (tableResult != null) {
                    return tableResult
                }
                val originNoteId = _uiState.value.activeNoteId
                _uiState.update { it.copy(isConvertingHandwriting = true) }
                val result = try {
                    recognizer.recognize(selectedStrokes)
                } finally {
                    _uiState.update { it.copy(isConvertingHandwriting = false) }
                }
                if (_uiState.value.activeNoteId != originNoteId || !currentDraft()) return Result.success("")
                val recognizedText = result.getOrElse { err ->
                    showStatus("Handwriting error: ${err.message}")
                    return Result.failure(err)
                }.trim()
                if (recognizedText.isBlank()) {
                    showStatus("No text detected in selected handwriting.")
                    return Result.success("")
                }
                val solvedEquation = if (isMathMode) {
                    MathExpressionEvaluator.evaluate(recognizedText)
                        .getOrNull()
                        ?.let { "${it.normalizedExpression} = ${it.formattedResult}" }
                } else {
                    null
                }
                val textToCommit = solvedEquation ?: recognizedText
                if (!replaceInk(selectedStrokes, textToCommit)) return Result.success("")
                showStatus(
                    when {
                        solvedEquation != null -> "Solved & inserted: $solvedEquation"
                        insertAtOffset != null -> "Inserted selected handwriting at caret."
                        else -> "Converted selected handwriting to text."
                    }
                )
                return Result.success(textToCommit)
            }
        }

        val existingPreview = _uiState.value.liveHandwritingPreview.trim()
        val indexedPending = inkEngine.ocrStrokesWithIndices(allowedIndices = allowed)
        val strokes = indexedPending.map { it.second }
        val detectedTable = HandDrawnTableDetector.detectTable(strokes)
        if (detectedTable != null && strokes.isNotEmpty()) {
            return convertDetectedTableToCanvasTable(
                table = detectedTable,
                indexedPending = indexedPending,
                density = density
            )
        }

        if (indexedPending.isNotEmpty()) {
            val tableResult = tryConvertIndexedStrokesForInteractiveTables(
                indexedCandidates = indexedPending,
                expandToAllPendingInHitTables = false,
                isMathMode = isMathMode,
                density = density
            )
            if (tableResult != null) {
                return tableResult
            }
        }

        // A moved or removed table must never redirect a cell's handwriting to the body.
        if (!currentDraft() || pen?.target?.inTable == true) return Result.success("")
        if (forceFreshRecognition) {
            if (strokes.isEmpty()) {
                return Result.success("")
            }
        } else if (existingPreview.isBlank() && strokes.isEmpty()) {
            return Result.success("")
        }

        val originNoteId = _uiState.value.activeNoteId
        val recognizedText = if (!forceFreshRecognition && existingPreview.isNotBlank()) {
            existingPreview
        } else {
            _uiState.update { it.copy(isConvertingHandwriting = true) }
            val result = try {
                recognizer.recognize(strokes)
            } finally {
                _uiState.update { it.copy(isConvertingHandwriting = false) }
            }
            if (_uiState.value.activeNoteId != originNoteId || !currentDraft()) return Result.success("")
            result.getOrElse { err ->
                showStatus("Handwriting error: ${err.message}")
                return Result.failure(err)
            }.trim()
        }

        if (recognizedText.isBlank()) {
            showStatus("No text detected in handwriting.")
            return Result.success("")
        }

        val solvedEquation = if (isMathMode) {
            MathExpressionEvaluator.evaluate(recognizedText)
                .getOrNull()
                ?.let { "${it.normalizedExpression} = ${it.formattedResult}" }
        } else {
            null
        }
        val textToCommit = solvedEquation ?: recognizedText

        if (!replaceInk(strokes, textToCommit)) return Result.success("")
        showStatus(
            when {
                solvedEquation != null -> "Solved & inserted: $solvedEquation"
                insertAtOffset != null -> "Inserted handwritten text at caret."
                else -> "Converted handwriting to text."
            }
        )
        return Result.success(textToCommit)
    }

    suspend fun convertDetectedTableToCanvasTable(density: Float = 1f): Result<String> {
        val indexedPending = inkEngine.ocrStrokesWithIndices()
        val strokes = indexedPending.map { it.second }
        val table = HandDrawnTableDetector.detectTable(strokes)
            ?: return Result.success("")
        return convertDetectedTableToCanvasTable(
            table = table,
            indexedPending = indexedPending,
            density = density
        )
    }

    private suspend fun convertDetectedTableToCanvasTable(
        table: DetectedTable,
        indexedPending: List<Pair<Int, InkStroke>>,
        density: Float = 1f
    ): Result<String> {
        val noteId = _uiState.value.activeNoteId
            ?: return Result.failure(IllegalStateException("No active note selected."))
        val pendingStrokes = indexedPending.map { it.second }
        if (pendingStrokes.isEmpty()) return Result.success("")

        val originNoteId = noteId
        val cellTexts = if (table.cellStrokeIndices.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    isConvertingHandwriting = true,
                    statusMessage = "Reading ${table.rows}×${table.cols} table cells..."
                )
            }
            try {
                recognizer.recognizeTableCells(table, pendingStrokes)
            } finally {
                _uiState.update { it.copy(isConvertingHandwriting = false) }
            }
        } else {
            emptyMap()
        }
        if (_uiState.value.activeNoteId != originNoteId) return Result.success("")

        val tableData = CanvasTableData.create(table.rows, table.cols, cellTexts)
        val safeDensity = if (density.isFinite() && density > 0f) density else 1f
        val widthDp = (table.bounds.width / safeDensity).coerceIn(220f, 820f)
        val heightDp = (table.bounds.height / safeDensity).coerceIn(120f, 700f)
        val posX = table.left.coerceAtLeast(16f)
        val posY = table.top.coerceAtLeast(16f)

        repository.addCanvasTable(
            noteId = noteId,
            tableData = tableData,
            posX = posX,
            posY = posY,
            widthDp = widthDp,
            heightDp = heightDp
        )
        if (_uiState.value.activeNoteId != originNoteId) return Result.success("")

        consumeConvertedTableInk(table, pendingStrokes, cellTexts, tableData.rows, tableData.cols)

        _uiState.value = _uiState.value.copy(
            detectedTable = null,
            liveHandwritingPreview = "",
            mathSolutionPreview = "",
            isPreviewLoading = false
        )
        syncInkStateAndPersist()
        showStatus("Converted to ${table.rows}×${table.cols} interactive table")
        return Result.success("Table (${table.rows} × ${table.cols})")
    }

    // Detector indices belong to the submitted snapshot. Keep failed cells, cells
    // outside the output dimensions, unrelated ink and strokes added while awaiting OCR.
    private fun consumeConvertedTableInk(
        table: DetectedTable,
        submitted: List<InkStroke>,
        cellTexts: Map<Pair<Int, Int>, String>,
        rows: Int = table.rows,
        cols: Int = table.cols
    ) {
        val consumed = table.gridStrokeIndices.toMutableSet()
        for ((cell, indices) in table.cellStrokeIndices) {
            if (cell.first in 0 until rows && cell.second in 0 until cols && !cellTexts[cell].isNullOrBlank()) {
                consumed.addAll(indices)
            }
        }
        inkEngine.deleteStrokeReferences(consumed.mapNotNull { submitted.getOrNull(it) })
    }

    // Only accept formatting changes. A valid-looking table can still drop,
    // replace or reorder OCR results. Ambiguous escaped pipes use the raw table.
    private fun preservesTableCells(raw: String, polished: String, columns: Int): Boolean {
        val expected = raw.lines()
        val actual = polished.lines()
        if (actual.size != expected.size) return false
        val separator = Regex(":?-{3,}:?")
        return actual.indices.all { i ->
            val line = actual[i].trim()
            if (!line.startsWith('|') || !line.endsWith('|') || line.length < 2) return@all false
            val cells = line.drop(1).dropLast(1).split('|').map { it.trim() }
            cells.size == columns && if (i == 1) {
                cells.all { separator.matches(it) }
            } else {
                cells == expected[i].drop(1).dropLast(1).split('|').map { it.trim() }
            }
        }
    }

    private fun computeStrokesCenter(strokes: List<InkStroke>): Pair<Float, Float>? {
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (stroke in strokes) {
            val box = stroke.boundingBox() ?: continue
            if (box.minX < minX) minX = box.minX
            if (box.minY < minY) minY = box.minY
            if (box.maxX > maxX) maxX = box.maxX
            if (box.maxY > maxY) maxY = box.maxY
        }
        if (!minX.isFinite() || !minY.isFinite() || !maxX.isFinite() || !maxY.isFinite()) {
            return null
        }
        return ((minX + maxX) * 0.5f) to ((minY + maxY) * 0.5f)
    }

    private suspend fun tryConvertIndexedStrokesForInteractiveTables(
        indexedCandidates: List<Pair<Int, InkStroke>>,
        expandToAllPendingInHitTables: Boolean,
        isMathMode: Boolean,
        density: Float
    ): Result<String>? {
        val originNoteId = _uiState.value.activeNoteId ?: return null
        if (indexedCandidates.isEmpty()) return null
        val safeDensity = if (density.isFinite() && density > 0f) density else 1f
        val tableAttachments = repository.getAttachmentsForNote(originNoteId).filter {
            it.type == AttachmentType.TABLE.name
        }
        if (_uiState.value.activeNoteId != originNoteId) return Result.success("")
        if (tableAttachments.isEmpty()) return null

        val fullPendingIndexed = if (expandToAllPendingInHitTables) {
            inkEngine.ocrStrokesWithIndices()
        } else {
            indexedCandidates
        }
        val strokeLookup = (fullPendingIndexed + indexedCandidates).toMap()
        val claimedIndices = mutableSetOf<Int>()
        val matchedTablePlans = mutableListOf<Triple<AttachmentEntity, CanvasTableData, Map<Pair<Int, Int>, List<Int>>>>()

        for (att in tableAttachments) {
            val tableData = CanvasTableData.decode(att.uriOrUrl)
            val bounds = CanvasTableGeometry.resolveBoundsPx(
                posX = att.posX,
                posY = att.posY,
                widthDp = att.widthDp,
                heightDp = att.heightDp,
                density = safeDensity
            )
            val seedBuckets = CanvasTableHitTest.bucketStrokesIntoTableCells(
                indexedStrokes = indexedCandidates.filter { it.first !in claimedIndices },
                tableLeftPx = bounds.left,
                tableTopPx = bounds.top,
                tableWidthPx = bounds.width,
                tableHeightPx = bounds.height,
                rows = tableData.rows,
                cols = tableData.cols
            )
            if (seedBuckets.isEmpty()) continue
            val effectiveBuckets = if (expandToAllPendingInHitTables) {
                CanvasTableHitTest.bucketStrokesIntoTableCells(
                    indexedStrokes = fullPendingIndexed.filter { it.first !in claimedIndices },
                    tableLeftPx = bounds.left,
                    tableTopPx = bounds.top,
                    tableWidthPx = bounds.width,
                    tableHeightPx = bounds.height,
                    rows = tableData.rows,
                    cols = tableData.cols
                )
            } else {
                seedBuckets
            }
            if (effectiveBuckets.isNotEmpty()) {
                effectiveBuckets.values.forEach { claimedIndices.addAll(it) }
                matchedTablePlans.add(Triple(att, tableData, effectiveBuckets))
            }
        }
        if (matchedTablePlans.isEmpty()) return null

        var updatedCellCount = 0
        var lastUpdatedCell: Pair<Int, Int>? = null
        val committedTexts = mutableListOf<String>()
        var tableConflict = false
        val strokesToDelete = mutableListOf<InkStroke>()

        _uiState.update { it.copy(isConvertingHandwriting = true) }
        try {
            for ((att, initialTableData, buckets) in matchedTablePlans) {
                val sortedBuckets = buckets.entries.sortedWith(
                    compareBy<Map.Entry<Pair<Int, Int>, List<Int>>>({ it.key.first }, { it.key.second })
                )
                var updatedTable = initialTableData
                val tableTexts = mutableListOf<String>()
                val tableStrokes = mutableListOf<InkStroke>()
                var tableLastCell: Pair<Int, Int>? = null
                for ((cell, strokeIndices) in sortedBuckets) {
                    val cellStrokes = strokeIndices.sorted().mapNotNull { strokeLookup[it] }
                    if (cellStrokes.isEmpty()) continue
                    val recResult = recognizer.recognize(cellStrokes)
                    if (_uiState.value.activeNoteId != originNoteId) return Result.success("")
                    val recognized = recResult.getOrElse { err ->
                        showStatus("Handwriting error: ${err.message}")
                        return Result.failure(err)
                    }.trim()
                    if (recognized.isBlank()) continue
                    val solvedEquation = if (isMathMode) {
                        MathExpressionEvaluator.evaluate(recognized)
                            .getOrNull()
                            ?.let { "${it.normalizedExpression} = ${it.formattedResult}" }
                    } else {
                        null
                    }
                    val textToCommit = solvedEquation ?: recognized
                    updatedTable = updatedTable.appendCellText(cell.first, cell.second, textToCommit)
                    tableLastCell = cell
                    tableTexts.add(textToCommit)
                    tableStrokes.addAll(cellStrokes)
                }
                if (tableTexts.isNotEmpty()) {
                    if (repository.commitTableRecognition(att, updatedTable)) {
                        committedTexts.addAll(tableTexts)
                        strokesToDelete.addAll(tableStrokes)
                        updatedCellCount += tableTexts.size
                        lastUpdatedCell = tableLastCell
                    } else {
                        tableConflict = true
                    }
                    if (_uiState.value.activeNoteId != originNoteId) return Result.success("")
                }
            }
        } finally {
            _uiState.update { it.copy(isConvertingHandwriting = false) }
        }
        if (_uiState.value.activeNoteId != originNoteId) return Result.success("")

        if (updatedCellCount == 0) {
            showStatus(if (tableConflict) TABLE_CONFLICT else "No text detected in table handwriting.")
            return Result.success("")
        }

        if (strokesToDelete.isNotEmpty()) {
            inkEngine.deleteStrokeReferences(strokesToDelete)
        }
        _uiState.value = _uiState.value.copy(
            liveHandwritingPreview = "",
            mathSolutionPreview = "",
            detectedTable = null,
            isPreviewLoading = false
        )
        syncInkStateAndPersist()
        if (tableConflict) {
            showStatus(TABLE_CONFLICT)
        } else if (updatedCellCount == 1 && lastUpdatedCell != null) {
            showStatus("Added to table cell (${lastUpdatedCell.first + 1}, ${lastUpdatedCell.second + 1})")
        } else {
            showStatus("Filled $updatedCellCount table cells")
        }
        return Result.success(committedTexts.joinToString(" "))
    }

    suspend fun clearTableCellAt(
        centerX: Float,
        centerY: Float,
        density: Float = 1f
    ): Boolean {
        val noteId = _uiState.value.activeNoteId ?: return false
        val safeDensity = if (density.isFinite() && density > 0f) density else 1f
        val tableAttachments = repository.getAttachmentsForNote(noteId).filter {
            it.type == AttachmentType.TABLE.name
        }
        for (att in tableAttachments) {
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
            ) ?: continue
            val (row, col) = hit
            val currentText = tableData.cells.getOrNull(row)?.getOrNull(col).orEmpty()
            if (currentText.isNotBlank()) {
                val updated = tableData.withCellText(row, col, "")
                updateCanvasTableData(att, updated)
                showStatus("Cleared table cell (${row + 1}, ${col + 1})")
                return true
            }
        }
        return false
    }

    suspend fun insertDetectedTableAsMarkdown() {
        val originNoteId = _uiState.value.activeNoteId
        val strokes = inkEngine.ocrStrokes()
        val table = HandDrawnTableDetector.detectTable(strokes) ?: return
        val cellTexts = if (table.cellStrokeIndices.isNotEmpty() && strokes.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    isConvertingHandwriting = true,
                    statusMessage = "Reading ${table.rows}×${table.cols} table cells..."
                )
            }
            try {
                recognizer.recognizeTableCells(table, strokes)
            } finally {
                _uiState.update { it.copy(isConvertingHandwriting = false) }
            }
        } else {
            emptyMap()
        }
        if (_uiState.value.activeNoteId != originNoteId) return
        val md = HandDrawnTableDetector.buildMarkdownTable(table.rows, table.cols, cellTexts)
        appendToBody(md)
        if (_uiState.value.activeNoteId != originNoteId) return
        consumeConvertedTableInk(table, strokes, cellTexts)
        _uiState.update {
            it.copy(
                liveHandwritingPreview = "",
                mathSolutionPreview = "",
                detectedTable = null,
                isPreviewLoading = false
            )
        }
        syncInkStateAndPersist()
        showStatus("Inserted ${table.rows}×${table.cols} Markdown table")
    }

    suspend fun polishAndInsertHandwriting(
        isLocalAiActive: Boolean = true,
        density: Float = 1f
    ): Result<String> {
        if (_uiState.value.isPolishingHandwriting) return Result.success("")
        val originNoteId = _uiState.value.activeNoteId
        val indexedPending = inkEngine.ocrStrokesWithIndices()
        val strokes = indexedPending.map { it.second }
        val table = HandDrawnTableDetector.detectTable(strokes)
        val existingPreview = _uiState.value.liveHandwritingPreview.trim()

        if (table != null) {
            _uiState.update { it.copy(isPolishingHandwriting = true) }
            return try {
                val cellTexts = if (table.cellStrokeIndices.isNotEmpty() && strokes.isNotEmpty()) {
                    recognizer.recognizeTableCells(table, strokes)
                } else {
                    emptyMap()
                }
                if (_uiState.value.activeNoteId != originNoteId) return Result.success("")
                val rawMarkdown = HandDrawnTableDetector.buildMarkdownTable(table.rows, table.cols, cellTexts)
                val polished = aiService.polishHandwriting(rawMarkdown, isMarkdownTable = true)
                    .getOrNull()
                    ?.trim()
                    .orEmpty()
                if (_uiState.value.activeNoteId != originNoteId) return Result.success("")
                val usedAi = preservesTableCells(rawMarkdown, polished, table.cols)
                val finalMarkdown = if (usedAi) polished else rawMarkdown
                appendToBody(finalMarkdown)
                if (_uiState.value.activeNoteId != originNoteId) return Result.success("")
                consumeConvertedTableInk(table, strokes, cellTexts)
                _uiState.update {
                    it.copy(
                        liveHandwritingPreview = "",
                        mathSolutionPreview = "",
                        detectedTable = null,
                        isPreviewLoading = false
                    )
                }
                syncInkStateAndPersist()
                showStatus(
                    when {
                        usedAi && isLocalAiActive -> "Polished with Local AI"
                        usedAi -> "Polished with AI"
                        else -> "Inserted ${table.rows}×${table.cols} Markdown table"
                    }
                )
                Result.success(finalMarkdown)
            } finally {
                _uiState.update { it.copy(isPolishingHandwriting = false) }
            }
        }

        val noteId = originNoteId
        if (noteId != null && indexedPending.isNotEmpty()) {
            val safeDensity = if (density.isFinite() && density > 0f) density else 1f
            val tableAttachments = repository.getAttachmentsForNote(noteId).filter {
                it.type == AttachmentType.TABLE.name
            }
            if (_uiState.value.activeNoteId != originNoteId) return Result.success("")
            if (tableAttachments.isNotEmpty()) {
                val strokeLookup = indexedPending.toMap()
                val claimedIndices = mutableSetOf<Int>()
                val matchedTablePlans = mutableListOf<Triple<AttachmentEntity, CanvasTableData, Map<Pair<Int, Int>, List<Int>>>>()

                for (att in tableAttachments) {
                    val tableData = CanvasTableData.decode(att.uriOrUrl)
                    val bounds = CanvasTableGeometry.resolveBoundsPx(
                        posX = att.posX,
                        posY = att.posY,
                        widthDp = att.widthDp,
                        heightDp = att.heightDp,
                        density = safeDensity
                    )
                    val buckets = CanvasTableHitTest.bucketStrokesIntoTableCells(
                        indexedStrokes = indexedPending.filter { it.first !in claimedIndices },
                        tableLeftPx = bounds.left,
                        tableTopPx = bounds.top,
                        tableWidthPx = bounds.width,
                        tableHeightPx = bounds.height,
                        rows = tableData.rows,
                        cols = tableData.cols
                    )
                    if (buckets.isNotEmpty()) {
                        buckets.values.forEach { claimedIndices.addAll(it) }
                        matchedTablePlans.add(Triple(att, tableData, buckets))
                    }
                }

                if (matchedTablePlans.isNotEmpty()) {
                    _uiState.update { it.copy(isPolishingHandwriting = true) }
                    return try {
                        var tableConflict = false
                        var polishedCellCount = 0
                        var aiPolishedAny = false
                        val committedTexts = mutableListOf<String>()
                        val strokesToDelete = mutableListOf<InkStroke>()

                        for ((att, initialTableData, buckets) in matchedTablePlans) {
                            val sortedBuckets = buckets.entries.sortedWith(
                                compareBy<Map.Entry<Pair<Int, Int>, List<Int>>>({ it.key.first }, { it.key.second })
                            )
                            var updatedTable = initialTableData
                            val tableTexts = mutableListOf<String>()
                            val tableStrokes = mutableListOf<InkStroke>()
                            var tableUsedAi = false
                            for ((cell, strokeIndices) in sortedBuckets) {
                                val cellStrokes = strokeIndices.sorted().mapNotNull { strokeLookup[it] }
                                if (cellStrokes.isEmpty()) continue
                                val rawCellText = recognizer.recognize(cellStrokes)
                                    .getOrNull()
                                    ?.trim()
                                    .orEmpty()
                                if (_uiState.value.activeNoteId != originNoteId) return Result.success("")
                                if (rawCellText.isBlank()) continue
                                val polishResult = aiService.polishHandwriting(
                                    rawOcrText = rawCellText,
                                    isMarkdownTable = false
                                )
                                if (_uiState.value.activeNoteId != originNoteId) return Result.success("")
                                val polishedCellText = polishResult.getOrNull()?.trim().orEmpty()
                                if (polishResult.isSuccess && polishedCellText.isNotBlank()) {
                                    tableUsedAi = true
                                }
                                val finalCellText = polishedCellText.ifBlank { rawCellText }
                                updatedTable = updatedTable.appendCellText(cell.first, cell.second, finalCellText)
                                tableTexts.add(finalCellText)
                                tableStrokes.addAll(cellStrokes)
                            }
                            if (tableTexts.isNotEmpty()) {
                                if (repository.commitTableRecognition(att, updatedTable)) {
                                    committedTexts.addAll(tableTexts)
                                    strokesToDelete.addAll(tableStrokes)
                                    polishedCellCount += tableTexts.size
                                    aiPolishedAny = aiPolishedAny || tableUsedAi
                                } else {
                                    tableConflict = true
                                }
                                if (_uiState.value.activeNoteId != originNoteId) return Result.success("")
                            }
                        }

                        if (polishedCellCount == 0) {
                            showStatus(if (tableConflict) TABLE_CONFLICT else "No text detected in table handwriting.")
                            Result.success("")
                        } else {
                            if (strokesToDelete.isNotEmpty()) {
                                inkEngine.deleteStrokeReferences(strokesToDelete)
                            }
                            _uiState.update {
                                it.copy(
                                    liveHandwritingPreview = "",
                                    mathSolutionPreview = "",
                                    detectedTable = null,
                                    isPreviewLoading = false
                                )
                            }
                            syncInkStateAndPersist()
                            val aiLabel = if (isLocalAiActive) "Local AI" else "AI"
                            showStatus(
                                if (tableConflict) {
                                    TABLE_CONFLICT
                                } else if (aiPolishedAny) {
                                    "Polished $polishedCellCount table cell(s) with $aiLabel"
                                } else {
                                    "Filled $polishedCellCount table cell(s) (OCR fallback)"
                                }
                            )
                            Result.success(committedTexts.joinToString(" "))
                        }
                    } finally {
                        _uiState.update { it.copy(isPolishingHandwriting = false) }
                    }
                }
            }
        }

        if (existingPreview.isBlank() && strokes.isEmpty()) {
            return Result.success("")
        }

        _uiState.update { it.copy(isPolishingHandwriting = true) }
        return try {
            val rawText = if (existingPreview.isNotBlank()) {
                existingPreview
            } else {
                recognizer.recognize(strokes).getOrNull()?.trim().orEmpty()
            }
            if (_uiState.value.activeNoteId != originNoteId) return Result.success("")
            if (rawText.isBlank()) {
                showStatus("No text detected in handwriting.")
                return Result.success("")
            }
            val polished = aiService.polishHandwriting(rawText, isMarkdownTable = false)
                .getOrNull()
                ?.trim()
                .orEmpty()
            if (_uiState.value.activeNoteId != originNoteId) return Result.success("")
            val usedAi = polished.isNotBlank()
            val finalText = if (usedAi) polished else rawText
            appendToBody(finalText)
            inkEngine.deleteStrokeReferences(strokes)
            _uiState.update {
                it.copy(
                    liveHandwritingPreview = "",
                    mathSolutionPreview = "",
                    detectedTable = null,
                    isPreviewLoading = false
                )
            }
            syncInkStateAndPersist()
            showStatus(
                when {
                    usedAi && isLocalAiActive -> "Polished with Local AI"
                    usedAi -> "Polished with AI"
                    else -> "Converted handwriting to text."
                }
            )
            Result.success(finalText)
        } finally {
            _uiState.update { it.copy(isPolishingHandwriting = false) }
        }
    }

    suspend fun convertHandwritingToText(clearCanvasAfter: Boolean = false): Result<String> {
        val originNoteId = _uiState.value.activeNoteId ?: return Result.success("")
        val originVersion = selectionVersion.get()
        val strokes = inkEngine.ocrStrokes()
        if (strokes.isEmpty()) {
            showStatus("Write something with the pen first.")
            return Result.success("")
        }
        _uiState.update {
            it.copy(isConvertingHandwriting = true, statusMessage = "Recognizing handwriting on-device...")
        }
        try {
            val result = recognizer.recognize(strokes)
            if (_uiState.value.activeNoteId != originNoteId || selectionVersion.get() != originVersion) {
                return Result.success("")
            }
            result.onSuccess { recognized ->
                if (recognized.isBlank()) {
                    showStatus("No text detected in the current strokes.")
                } else {
                    // Apply text and ink changes before the first suspension. Only
                    // remove strokes submitted to OCR, not strokes drawn meanwhile.
                    val current = _uiState.value.body
                    val separator = if (current.isBlank() || current.endsWith("\n")) "" else "\n"
                    val replacement = current + separator + recognized.trim()
                    if (clearCanvasAfter) {
                        if (strokes.any { target -> inkEngine.strokes.none { it === target } }) return Result.success("")
                        if (inkEngine.deleteStrokeReferences(strokes, InkBodyEdit(current, replacement)) == 0) {
                            return Result.success("")
                        }
                    }
                    previewVersion.incrementAndGet()
                    _uiState.update {
                        it.copy(
                            body = replacement,
                            isPreviewLoading = false,
                            strokes = inkEngine.strokes,
                            canUndo = inkEngine.canUndo,
                            canRedo = inkEngine.canRedo,
                            detectedTable = null,
                            liveHandwritingPreview = "",
                            mathSolutionPreview = ""
                        )
                    }
                    persistActiveNote(expectedNoteId = originNoteId)
                    if (_uiState.value.activeNoteId == originNoteId && selectionVersion.get() == originVersion) {
                        showStatus("Converted handwriting to text.")
                    }
                }
            }.onFailure { err ->
                showStatus("Handwriting error: ${err.message}")
            }
            return result
        } finally {
            if (_uiState.value.activeNoteId == originNoteId && selectionVersion.get() == originVersion) {
                _uiState.update { it.copy(isConvertingHandwriting = false) }
            }
        }
    }

    suspend fun addAttachment(
        type: AttachmentType,
        uriOrUrl: String,
        label: String,
        posX: Float = -1f,
        posY: Float = -1f,
        targetNoteId: Long? = null
    ): Result<Long> {
        val noteId = targetNoteId ?: _uiState.value.activeNoteId
            ?: return Result.failure(IllegalStateException("No active note selected."))

        val (finalUri, finalLabel) = if (type == AttachmentType.LINK) {
            val validated = UrlValidator.normalizeAndValidate(uriOrUrl, label).getOrElse { err ->
                showStatus(err.message ?: "Invalid link URL.")
                return Result.failure(err)
            }
            validated.normalizedUrl to validated.displayLabel
        } else {
            uriOrUrl to label.ifBlank { type.name }
        }

        val id = repository.insertAttachment(
            AttachmentEntity(
                noteId = noteId,
                type = type.name,
                uriOrUrl = finalUri,
                label = finalLabel,
                posX = posX,
                posY = posY
            )
        )
        showStatus("Added ${type.name.lowercase()} attachment.")
        return Result.success(id)
    }

    suspend fun addTextBox(
        initialText: String = "",
        posX: Float = 40f,
        posY: Float = 140f
    ): Result<Long> {
        val noteId = _uiState.value.activeNoteId
            ?: return Result.failure(IllegalStateException("No active note selected."))
        val id = repository.insertAttachment(
            AttachmentEntity(
                noteId = noteId,
                type = AttachmentType.TEXT_BOX.name,
                uriOrUrl = initialText,
                label = "Text Box",
                posX = posX,
                posY = posY,
                widthDp = 260f,
                heightDp = 120f
            )
        )
        initialTextBoxContent[id] = initialText
        supersededTextBoxContent.remove(id)
        showStatus("Added floating text box.")
        return Result.success(id)
    }

    suspend fun addCanvasTable(
        noteId: Long,
        tableData: CanvasTableData,
        posX: Float,
        posY: Float,
        widthDp: Float,
        heightDp: Float
    ): Long {
        val id = repository.addCanvasTable(
            noteId = noteId,
            tableData = tableData,
            posX = posX,
            posY = posY,
            widthDp = widthDp,
            heightDp = heightDp
        )
        showStatus("Added ${tableData.rows}×${tableData.cols} interactive table.")
        return id
    }

    suspend fun addBlankCanvasTable(
        tableData: CanvasTableData = CanvasTableData.create(3, 3),
        posX: Float = 40f,
        posY: Float = 140f,
        widthDp: Float = 360f,
        heightDp: Float = 180f
    ): Result<Long> {
        val noteId = _uiState.value.activeNoteId
            ?: return Result.failure(IllegalStateException("No active note selected."))
        val id = addCanvasTable(
            noteId = noteId,
            tableData = tableData,
            posX = posX,
            posY = posY,
            widthDp = widthDp,
            heightDp = heightDp
        )
        return Result.success(id)
    }

    suspend fun updateCanvasTableData(
        attachment: AttachmentEntity,
        tableData: CanvasTableData
    ) {
        repository.updateCanvasTableData(attachment, tableData)
    }

    suspend fun updateAttachmentGeometry(
        attachmentId: Long,
        posX: Float,
        posY: Float,
        widthDp: Float,
        heightDp: Float
    ) {
        repository.updateAttachmentGeometry(attachmentId, posX, posY, widthDp, heightDp)
    }

    suspend fun updateAttachmentGeometry(attachment: AttachmentEntity) {
        repository.updateAttachmentGeometry(
            attachmentId = attachment.id,
            posX = attachment.posX,
            posY = attachment.posY,
            widthDp = attachment.widthDp,
            heightDp = attachment.heightDp
        )
    }

    suspend fun updateAttachment(attachment: AttachmentEntity) {
        if (attachment.type == AttachmentType.TABLE.name) {
            repository.updateAttachmentGeometry(
                attachmentId = attachment.id,
                posX = attachment.posX,
                posY = attachment.posY,
                widthDp = attachment.widthDp,
                heightDp = attachment.heightDp
            )
            return
        }
        if (attachment.type == AttachmentType.AUDIO.name) {
            val existing = repository.getAttachmentsForNote(attachment.noteId).firstOrNull { it.id == attachment.id }
            if (existing != null) {
                val contentChanged = attachment.label != existing.label || attachment.uriOrUrl != existing.uriOrUrl
                val geometryChanged = attachment.posX != existing.posX ||
                    attachment.posY != existing.posY ||
                    attachment.widthDp != existing.widthDp ||
                    attachment.heightDp != existing.heightDp
                if (!contentChanged) {
                    if (geometryChanged) {
                        repository.updateAttachmentGeometry(
                            attachmentId = attachment.id,
                            posX = attachment.posX,
                            posY = attachment.posY,
                            widthDp = attachment.widthDp,
                            heightDp = attachment.heightDp
                        )
                    }
                    return
                }
                if (!geometryChanged) {
                    repository.updateAttachmentContent(
                        attachmentId = attachment.id,
                        uriOrUrl = attachment.uriOrUrl,
                        label = attachment.label
                    )
                    return
                }
            }
        }
        if (attachment.type == AttachmentType.TEXT_BOX.name) {
            val existing = repository.getAttachmentsForNote(attachment.noteId).firstOrNull { it.id == attachment.id }
            if (existing != null) {
                val contentChanged = attachment.uriOrUrl != existing.uriOrUrl || attachment.label != existing.label
                val geometryChanged = attachment.posX != existing.posX ||
                    attachment.posY != existing.posY ||
                    attachment.widthDp != existing.widthDp ||
                    attachment.heightDp != existing.heightDp
                if (!contentChanged) {
                    if (geometryChanged) {
                        repository.updateAttachmentGeometry(
                            attachmentId = attachment.id,
                            posX = attachment.posX,
                            posY = attachment.posY,
                            widthDp = attachment.widthDp,
                            heightDp = attachment.heightDp
                        )
                    }
                    return
                }
                if (!geometryChanged) {
                    supersededTextBoxContent.getOrPut(attachment.id) { mutableSetOf() }.apply {
                        add(existing.uriOrUrl)
                        remove(attachment.uriOrUrl)
                    }
                    repository.updateAttachmentContent(
                        attachmentId = attachment.id,
                        uriOrUrl = attachment.uriOrUrl,
                        label = attachment.label
                    )
                    return
                }
                val isStaleSnapshot = supersededTextBoxContent[attachment.id]?.contains(attachment.uriOrUrl) == true ||
                    (initialTextBoxContent[attachment.id]?.let { initText ->
                        existing.uriOrUrl != initText && attachment.uriOrUrl == initText
                    } == true) ||
                    (attachment.uriOrUrl.isBlank() && existing.uriOrUrl.isNotBlank())
                if (isStaleSnapshot) {
                    repository.updateAttachmentGeometry(
                        attachmentId = attachment.id,
                        posX = attachment.posX,
                        posY = attachment.posY,
                        widthDp = attachment.widthDp,
                        heightDp = attachment.heightDp
                    )
                    return
                }
                supersededTextBoxContent.getOrPut(attachment.id) { mutableSetOf() }.apply {
                    add(existing.uriOrUrl)
                    remove(attachment.uriOrUrl)
                }
            }
        }
        repository.updateAttachment(attachment)
    }

    suspend fun removeAttachment(attachment: AttachmentEntity) {
        initialTextBoxContent.remove(attachment.id)
        supersededTextBoxContent.remove(attachment.id)
        if (_uiState.value.activePdfAttachment?.id == attachment.id) {
            _uiState.value = _uiState.value.copy(activePdfAttachment = null)
        }
        repository.deleteAttachment(attachment)
    }

    suspend fun askAi(prompt: String): Result<String> {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank()) return Result.success("")
        _uiState.value = _uiState.value.copy(
            aiLoading = true,
            isAiPanelOpen = true,
            aiError = null,
            aiResponse = "",
            proposedAgentActions = emptyList(),
            lastAiPrompt = cleanPrompt
        )
        return try {
            val activeNoteId = _uiState.value.activeNoteId
            val textBoxAttachments = if (activeNoteId != null) {
                repository.getAttachmentsForNote(activeNoteId).filter {
                    it.type == AttachmentType.TEXT_BOX.name &&
                        it.uriOrUrl.isNotBlank()
                }.sortedBy { it.id }
            } else {
                emptyList()
            }
            val effectiveBody = if (textBoxAttachments.isEmpty()) {
                _uiState.value.body
            } else {
                val boxesText = textBoxAttachments.joinToString("\n") { it.uriOrUrl.trim() }
                "${_uiState.value.body}\n\n[Floating Text Boxes]\n$boxesText"
            }
            val promptWithAgent = if (NotesAgentPolicy.shouldAttachAgentInstruction(cleanPrompt)) {
                val agentMeta = runCatching {
                    val all = repository.getAllNotesSnapshot()
                    val folders = all.map { it.folder }.distinct()
                    val titles = all.take(20).map { it.title.ifBlank { "Untitled Note" } }
                    NotesAgentPolicy.buildAgentInstruction(folders, titles)
                }.getOrDefault("")
                if (agentMeta.isBlank()) cleanPrompt else "$cleanPrompt\n\n$agentMeta"
            } else {
                cleanPrompt
            }
            val result = aiService.askAboutNoteStreaming(
                noteTitle = _uiState.value.title,
                noteBody = effectiveBody,
                userPrompt = promptWithAgent
            ) { partial ->
                _uiState.value = _uiState.value.copy(
                    aiResponse = NotesAgentPolicy.stripStreamingActionBlock(partial)
                )
            }
            result.onSuccess { reply ->
                val parsed = NotesAgentPolicy.parseResponse(reply)
                _uiState.value = _uiState.value.copy(
                    aiResponse = parsed.displayText,
                    proposedAgentActions = parsed.actions,
                    aiLoading = false,
                    aiError = null
                )
            }.onFailure { err ->
                if (err is CancellationException) {
                    _uiState.value = _uiState.value.copy(aiLoading = false, aiError = null)
                    throw err
                }
                _uiState.value = _uiState.value.copy(
                    aiLoading = false,
                    aiError = err.message?.takeIf { it.isNotBlank() }
                        ?: "AI request failed. Please try again."
                )
            }
            result
        } catch (ce: CancellationException) {
            _uiState.value = _uiState.value.copy(aiLoading = false, aiError = null)
            throw ce
        } finally {
            _uiState.value = _uiState.value.copy(aiLoading = false)
        }
    }

    fun clearAiError() {
        _uiState.value = _uiState.value.copy(aiError = null)
    }

    fun cancelAiState() {
        _uiState.value = _uiState.value.copy(aiLoading = false, aiError = null)
    }

    // Freeze the committed projection before launching the picker. Never substitute
    // the filtered sidebar list, which omits notes and may lag behind autosave.
    internal suspend fun markdownSnapshot() = persistenceMutex.withLock {
        savePendingLocked()
        check(!hasPendingAutosave)
        repository.getAllNoteSummariesSnapshot().also { check(!hasPendingAutosave) }
    }

    internal suspend fun previewFolder(files: List<FolderFile>): FolderPlan {
        val current = markdownSnapshot()
        return withContext(computeDispatcher) { planFolder(files, current) }
    }

    internal suspend fun importFolder(
        files: List<FolderFile>,
        preview: FolderPlan,
        includeCopies: Boolean
    ): Int = persistenceMutex.withLock {
        savePendingLocked()
        check(!hasPendingAutosave) { "Save pending edits and rescan the folder." }
        insertRestoreMutex.withLock {
            // A cancellation can arrive after SQLite commits. Invalidate an older restore
            // request conservatively without touching the active note or its undo stack.
            savedRevision.incrementAndGet()
            repository.insertFolderCopies { current ->
                val fresh = planFolder(files, current)
                check(!hasPendingAutosave && fresh == preview) { "Notes changed. Rescan the folder." }
                val rows = if (includeCopies) fresh.additions + fresh.copies else fresh.additions
                rows.map { NoteEntity(folder = it.folder, title = it.title, body = it.body) }
            }
        }
    }

    suspend fun createBackupJson(): String {
        flushPendingAutosave()
        val (notes, attachments) = repository.getBackupSnapshot()
        return withContext(computeDispatcher) {
            BackupCodec.encode(notes, attachments)
        }
    }

    private inline fun <T> requireRestoreIds(rows: List<T>, idOf: (T) -> Long) {
        val seen = HashSet<Long>()
        for (row in rows) {
            val id = idOf(row)
            require(id in 1L until Long.MAX_VALUE && seen.add(id)) {
                "Backup contains an invalid or duplicate record ID."
            }
        }
    }

    suspend fun restoreBackupPayload(
        notes: List<NoteEntity>,
        attachments: List<AttachmentEntity>,
        expectedRevision: Long = autosaveRevision
    ) {
        val firstNote = notes.firstOrNull()
        val recovered = persistenceMutex.withLock {
            // Decode before committing so no stale editor state can be saved
            // between a successful import and displaying the restored note.
            val decoded = withContext(computeDispatcher) {
                // Zero invokes Room auto-allocation, which would leave the editor
                // pointing at ID 0. Duplicate IDs silently replace earlier rows.
                requireRestoreIds(notes) { it.id }
                requireRestoreIds(attachments) { it.id }
                firstNote?.let { StrokeJsonCodec.decode(it.inkStrokesJson) }.orEmpty()
            }
            insertRestoreMutex.withLock {
                if (autosaveRevision != expectedRevision) throw BackupEditConflict()
                savedRevision.incrementAndGet()
                repository.restoreSnapshot(notes, attachments)
            }
            initialTextBoxContent.clear()
            supersededTextBoxContent.clear()
            _uiState.update { it.copy(splitReferenceNoteId = null) }
            if (firstNote == null) return@withLock false
            val activeId = _uiState.value.activeNoteId
            // Edits may already be pending after reading the backup file.
            val conflict = activeId != null && hasPendingAutosave && notes.any { it.id == activeId }
            if (conflict) recoverySourceId = activeId
            applyAfterSaveLocked(selectionVersion.incrementAndGet(), firstNote, decoded)
            conflict
        }
        if (firstNote == null) createNewNote()
        val summary = "Restored ${notes.size} notes and ${attachments.size} attachments."
        showStatus(if (recovered) "$summary Recovered edits in a separate note." else summary)
    }

    suspend fun restoreFromBackupJson(rawJson: String): Result<BackupPayload> {
        val revision = autosaveRevision
        return runCatching {
            val payload = withContext(computeDispatcher) {
                BackupCodec.decode(rawJson)
            }
            restoreBackupPayload(payload.notes, payload.attachments, revision)
            payload
        }.onFailure { err ->
            showStatus("Restore failed: ${err.message}")
        }
    }

    // The delayed microphone handoff can finish after the backup picker returns.
    internal fun tryBeginMemo(): Long? {
        while (true) {
            val state = _uiState.value
            if (state.isRecordingAudio) return null
            if (state.isSyncingDrive) {
                showStatus("Wait for the backup or restore to finish before recording.")
                return null
            }
            val id = state.activeNoteId ?: return null
            if (_uiState.compareAndSet(state, state.copy(isRecordingAudio = true))) return id
        }
    }

    fun setRecordingAudio(recording: Boolean) {
        _uiState.update { it.copy(isRecordingAudio = recording) }
    }

    fun setPlayingAudioUri(uri: String?) {
        _uiState.update { it.copy(playingAudioUri = uri) }
    }

    // Reserve the transfer before autosave suspends. Picker callbacks can race
    // even when the sidebar already shows both actions as disabled.
    internal fun tryBeginBackupTransfer(): Boolean {
        while (true) {
            val state = _uiState.value
            if (state.isSyncingDrive) return false
            if (state.isRecordingAudio) {
                showStatus("Stop recording before backing up or restoring notes.")
                return false
            }
            if (_uiState.compareAndSet(state, state.copy(isSyncingDrive = true))) return true
        }
    }

    fun setSyncingDrive(syncing: Boolean) {
        _uiState.update { it.copy(isSyncingDrive = syncing) }
    }

    fun showStatus(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun publishInkChange(replacementBody: String? = null) {
        previewVersion.incrementAndGet()
        _uiState.update {
            it.copy(
                body = replacementBody ?: it.body,
                strokes = inkEngine.strokes,
                canUndo = inkEngine.canUndo,
                canRedo = inkEngine.canRedo,
                liveHandwritingPreview = "",
                mathSolutionPreview = "",
                detectedTable = null,
                isPreviewLoading = false
            )
        }
    }

    private suspend fun syncInkStateAndPersist() {
        val targetNoteId = _uiState.value.activeNoteId
        publishInkChange()
        persistActiveNote(expectedNoteId = targetNoteId)
    }

    private suspend fun persistActiveNote(expectedNoteId: Long? = null) {
        val id = _uiState.value.activeNoteId ?: return
        if (expectedNoteId != null && id != expectedNoteId) return
        pendingEdit.set(Any())
        persistenceMutex.withLock {
            if (_uiState.value.activeNoteId == id) savePendingLocked()
        }
    }

    private suspend fun savePendingLocked(): NoteEntity? {
        val revision = pendingEdit.get() ?: return null
        val state = _uiState.value
        val id = state.activeNoteId ?: return null
        val encodedStrokes = withContext(computeDispatcher) {
            StrokeJsonCodec.encode(state.strokes)
        }
        if (_uiState.value.activeNoteId != id) return null
        val note = NoteEntity(
            id = id,
            title = state.title,
            body = state.body,
            inkStrokesJson = encodedStrokes,
            updatedAt = System.currentTimeMillis(),
            folder = state.folder,
            isPinned = state.isPinned,
            paperTemplate = state.paperTemplate.name,
            isPaged = state.isPaged
        )
        // Advance before the suspension, including writes cancelled after the DB commit.
        savedRevision.incrementAndGet()
        if (recoverySourceId == id) {
            // Reserve the restored ID for the backup. Any edits made during
            // insertion will be drained to the newly assigned ID instead.
            val recoveredId = repository.insertNote(note.copy(id = 0L))
            if (_uiState.value.activeNoteId == id) {
                recoverySourceId = null
                _activeNoteId.value = recoveredId
                _uiState.update { it.copy(activeNoteId = recoveredId) }
                pendingEdit.compareAndSet(revision, null)
            }
            return note.copy(id = recoveredId)
        }
        repository.updateNote(note)
        if (_uiState.value.activeNoteId == id) pendingEdit.compareAndSet(revision, null)
        return note
    }
}

private const val TABLE_CONFLICT = "Table changed during recognition. Ink for that table was kept."

// Capture on the user's tap, before permission prompts or a delayed mic handoff.
// stop() ends live delivery before the controller requests automatic fallback.
internal class DictationRequest(private val editor: NotesCoordinator) {
    private var origin: NotesCoordinator.DictationSession? = null
    var live: NotesCoordinator.DictationSession? = null
        private set

    fun begin(cursor: Int?) {
        origin = editor.beginDictationAt(cursor)
        live = origin
    }

    fun stopLive() { live = null }

    fun isCurrent() = editor.ownsEditor(origin)

    fun takeFallback(): NotesCoordinator.DictationSession? {
        if (!isCurrent()) return null
        val session = origin
        origin = null
        stopLive()
        return session
    }
}
