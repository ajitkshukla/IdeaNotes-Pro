package com.ideanotes.pro

import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.cloud.BackupCodec
import com.ideanotes.pro.data.AttachmentEntity
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.data.NoteRepository
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.StrokeJsonCodec
import com.ideanotes.pro.ui.PenInsertion
import com.ideanotes.pro.ui.PenConversion
import com.ideanotes.pro.ui.NotesCoordinator
import com.ideanotes.pro.ui.TextDocument
import com.ideanotes.pro.ui.FolderFile
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveCancellationRegressionTest {
    private val a = NoteEntity(id = 1L, title = "A", body = "original")
    private val b = NoteEntity(id = 2L, title = "B", body = "untouched")
    private val stored = InMemoryNoteRepository(listOf(a, b))
    private val repository = GatedRepository(stored)

    private class Gate {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()

        suspend fun pause() {
            entered.complete(Unit)
            release.await()
        }
    }

    // Intercept only the next operation. Retries go through to the actual in-memory store.
    private class GatedRepository(private val stored: InMemoryNoteRepository) : NoteRepository by stored {
        var nextRead: Gate? = null
        var nextWrite: Gate? = null
        var nextSnapshot: Gate? = null
        var nextRestore: Gate? = null
        var failNextWrite = false

        override suspend fun getAllNotesSnapshot(): List<NoteEntity> {
            val snapshot = stored.getAllNotesSnapshot()
            nextSnapshot?.let {
                nextSnapshot = null
                it.pause()
            }
            return snapshot
        }

        override suspend fun restoreSnapshot(
            notes: List<NoteEntity>,
            attachments: List<AttachmentEntity>
        ) {
            nextRestore?.let {
                nextRestore = null
                it.pause()
            }
            stored.restoreSnapshot(notes, attachments)
        }

        override suspend fun getNoteById(id: Long): NoteEntity? {
            val snapshot = stored.getNoteById(id)
            nextRead?.let {
                nextRead = null
                it.pause()
            }
            return snapshot
        }

        override suspend fun updateNote(note: NoteEntity) {
            nextWrite?.let {
                nextWrite = null
                it.pause()
            }
            if (failNextWrite) {
                failNextWrite = false
                throw IOException("Simulated failed write")
            }
            stored.updateNote(note)
        }
    }

    private fun TestScope.editor(
        source: NoteRepository = repository,
        recognition: suspend (List<InkStroke>) -> Result<String> = { Result.success("") }
    ) = NotesCoordinator(
        repository = source,
        recognizer = object : HandwritingRecognitionService {
            override val languageTag = "en-US"
            override suspend fun ensureModelDownloaded() = Result.success(Unit)
            override suspend fun recognize(strokes: List<InkStroke>) = recognition(strokes)
        },
        aiService = object : AiAssistantService {
            override suspend fun askAboutNote(
                noteTitle: String, noteBody: String, userPrompt: String
            ) = Result.success("")
        },
        computeDispatcher = StandardTestDispatcher(testScheduler)
    ).apply { selectNote(a) }

    @Test
    fun importingCopiesPreservesSelectedNoteDraftAndSkipsConflictsByDefault() = runTest {
        val editor = editor()
        val files = listOf(FolderFile(a.folder, a.title, "external"), FolderFile(a.folder, "New", "notes"))
        editor.updateBodyInMemory("last draft")
        val plan = editor.previewFolder(files)
        assertEquals(1, plan.copies.size)
        assertEquals(1, plan.additions.size)
        val revision = editor.autosaveRevision
        assertEquals(1, editor.importFolder(files, plan, includeCopies = false))
        assertTrue(editor.autosaveRevision > revision)
        assertEquals(a.id, editor.uiState.value.activeNoteId)
        assertEquals("last draft", stored.getNoteById(a.id)?.body)
        assertEquals("last draft", editor.uiState.value.body)
        assertEquals(3, stored.getAllNotesSnapshot().size)
        val retry = editor.previewFolder(files)
        assertEquals(1, editor.importFolder(files, retry, includeCopies = true))
        assertEquals("external", stored.getAllNotesSnapshot().single { it.title == retry.copies.single().title }.body)
        assertEquals("last draft", stored.getNoteById(a.id)?.body)
    }

    @Test
    fun folderImportRejectsChangedPlanWithoutPartialAdditions() = runTest {
        val editor = editor()
        val files = listOf(FolderFile(a.folder, "Free", "safe"), FolderFile(a.folder, "Race", "external"))
        val plan = editor.previewFolder(files)
        val id = stored.insertNote(NoteEntity(title = "Race", body = "local"))
        val error = runCatching { editor.importFolder(files, plan, true) }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
        assertEquals("local", stored.getNoteById(id)?.body)
        assertEquals(3, stored.getAllNotesSnapshot().size)
    }

    @Test
    fun folderImportDoesNotClearEditsMadeDuringSave() = runTest {
        val editor = editor()
        val files = listOf(FolderFile(a.folder, "Fresh", "external"))
        val plan = editor.previewFolder(files)
        editor.updateBodyInMemory("before")
        val write = Gate()
        repository.nextWrite = write
        val importing = async { runCatching { editor.importFolder(files, plan, false) } }
        write.entered.await()
        editor.updateBodyInMemory("during")
        write.release.complete(Unit)
        assertTrue(importing.await().exceptionOrNull() is IllegalStateException)
        assertEquals(2, stored.getAllNotesSnapshot().size)
        assertTrue(editor.hasPendingAutosave)
        editor.flushPendingAutosave()
        assertEquals("during", stored.getNoteById(a.id)?.body)
    }

    @Test
    fun backupReservationSurvivesSuspendedAutosaveAndReleasesForRetry() = runTest {
        val editor = editor()
        editor.updateTitleInMemory("Waiting for disk")
        val write = Gate()
        repository.nextWrite = write
        assertTrue(editor.tryBeginBackupTransfer())
        val saving = launch { editor.flushPendingAutosave() }
        write.entered.await()
        assertFalse(editor.tryBeginBackupTransfer())
        assertTrue(editor.uiState.value.isSyncingDrive)
        write.release.complete(Unit)
        saving.join()
        assertEquals("Waiting for disk", stored.getNoteById(a.id)?.title)
        assertFalse(editor.tryBeginBackupTransfer())
        editor.setSyncingDrive(false)
        assertTrue(editor.tryBeginBackupTransfer())
        editor.setSyncingDrive(false)
    }

    @Test
    fun delayedMemoStartWaitsForRestoreAndUsesRestoredNote() = runTest {
        val editor = editor()
        assertTrue(editor.tryBeginBackupTransfer())
        assertNull(editor.tryBeginMemo())
        assertFalse(editor.uiState.value.isRecordingAudio)
        editor.restoreBackupPayload(listOf(b), emptyList())
        assertNull(editor.tryBeginMemo())
        editor.setSyncingDrive(false)
        assertEquals(b.id, editor.tryBeginMemo())
        assertTrue(editor.uiState.value.isRecordingAudio)
        assertFalse(editor.tryBeginBackupTransfer())
        editor.setRecordingAudio(false)
        assertTrue(editor.tryBeginBackupTransfer())
    }

    @Test
    fun activeRecordingBlocksTransferWithoutStoppingMemo() = runTest {
        val editor = editor()
        editor.setRecordingAudio(true)
        assertFalse(editor.tryBeginBackupTransfer())
        assertTrue(editor.uiState.value.isRecordingAudio)
        assertFalse(editor.uiState.value.isSyncingDrive)
        assertTrue(editor.uiState.value.statusMessage.orEmpty().contains("Stop recording"))
        editor.setRecordingAudio(false)
        assertTrue(editor.tryBeginBackupTransfer())
        editor.setSyncingDrive(false)
    }

    @Test
    fun queuedFinalAndStopCannotOverwriteNewSessionAtDifferentCaret() = runTest {
        val editor = editor()
        val old = requireNotNull(editor.beginDictationAt(a.body.length))
        val write = Gate()
        repository.nextWrite = write
        val saving = launch { editor.commitDictationSegment("first", old) }
        write.entered.await()
        val late = launch(start = CoroutineStart.UNDISPATCHED) {
            editor.commitDictationSegment("obsolete", old)
        }
        val stop = launch(start = CoroutineStart.UNDISPATCHED) { editor.endDictationSession(old) }
        val fresh = requireNotNull(editor.beginDictationAt(0))
        write.release.complete(Unit)
        saving.join()
        late.join()
        stop.join()
        editor.updateDictationPartial("new", fresh)
        editor.endDictationSession(fresh)
        assertEquals("New original first", stored.getNoteById(a.id)?.body)
        assertEquals(b, stored.getNoteById(b.id))
    }

    @Test
    fun backupIncludesPendingEditsBeforeDebounce() = runTest {
        val editor = editor()
        editor.updateBodyInMemory("last words before export")
        val payload = BackupCodec.decode(editor.createBackupJson())
        assertEquals("last words before export", payload.notes.single { it.id == a.id }.body)
        assertEquals(b, payload.notes.single { it.id == b.id })
        assertFalse(editor.hasPendingAutosave)
    }

    @Test
    fun backupAbortsOnWriteFailureAndCanRetry() = runTest {
        val editor = editor()
        editor.updateTitleInMemory("recover me")
        repository.failNextWrite = true
        val failure = runCatching { editor.createBackupJson() }.exceptionOrNull()
        assertTrue(failure is IOException)
        assertTrue(editor.hasPendingAutosave)
        assertEquals(a, stored.getNoteById(a.id))
        val retry = BackupCodec.decode(editor.createBackupJson())
        assertEquals("recover me", retry.notes.single { it.id == a.id }.title)
    }

    @Test
    fun backupNeverPairsPreDeleteNoteWithPostCascadeAttachments() = runTest {
        val memo = AttachmentEntity(10, b.id, "AUDIO", "content://memo", "Memo")
        stored.insertAttachment(memo)
        val editor = editor(object : NoteRepository by stored {
            // Force a delete into the gap if export reads the two tables separately.
            override suspend fun getAllNotesSnapshot(): List<NoteEntity> {
                val notes = stored.getAllNotesSnapshot()
                stored.deleteNote(b)
                return notes
            }
        })
        val payload = BackupCodec.decode(editor.createBackupJson())
        assertEquals(b, payload.notes.single { it.id == b.id })
        assertEquals(listOf(memo), payload.attachments)
    }

    @Test
    fun slowTextImportCreatesNewNoteWithoutChangingSubsequentSelection() = runTest {
        val editor = editor()
        val target = editor.textImportTarget()
        editor.updateBodyInMemory("preserved")
        editor.selectNoteByIdAsync(b.id)
        editor.importTextCopy(target, TextDocument("Imported", "new content"))
        assertEquals("preserved", stored.getNoteById(a.id)?.body)
        assertEquals(b, stored.getNoteById(b.id))
        assertEquals(b.id, editor.uiState.value.activeNoteId)
        val imported = stored.getAllNotesSnapshot().single { it.id != a.id && it.id != b.id }
        assertEquals("Imported", imported.title)
        assertEquals("new content", imported.body)
    }

    @Test
    fun textImportSavesDraftBeforeOpeningTheNewNote() = runTest {
        val editor = editor()
        editor.updateBodyInMemory("current draft")
        editor.importTextCopy(editor.textImportTarget(), TextDocument("Copy", "incoming"))
        assertEquals("current draft", stored.getNoteById(a.id)?.body)
        assertEquals("incoming", editor.uiState.value.body)
        assertEquals("Copy", editor.uiState.value.title)
        assertEquals(3, stored.getAllNotesSnapshot().size)
    }

    @Test
    fun aiReply_isInsertedOnceEvenWhenSelectionChangesDuringInsert() = runTest {
        val insert = Gate()
        val editor = editor(object : NoteRepository by stored {
            override suspend fun insertNote(note: NoteEntity): Long {
                insert.pause()
                return stored.insertNote(note)
            }
        })
        val reply = "first line\nsecond line"
        editor.updateBodyInMemory("draft A")
        val saving = launch { editor.createNoteFromAiReply(reply) }
        insert.entered.await()
        assertNull(editor.uiState.value.statusMessage)
        editor.selectNoteByIdAsync(b.id)
        insert.release.complete(Unit)
        saving.join()

        assertEquals(b.id, editor.uiState.value.activeNoteId)
        assertEquals(b.body, editor.uiState.value.body)
        assertEquals("draft A", stored.getNoteById(a.id)?.body)
        assertEquals(b, stored.getNoteById(b.id))
        val created = stored.getAllNotesSnapshot().single { it.id != a.id && it.id != b.id }
        assertEquals(reply, created.body)
        assertEquals("Created new note with AI reply.", editor.uiState.value.statusMessage)
    }

    @Test
    fun cancelledDebounce_keepsDraftForLifecycleFlush() = runTest {
        val editor = editor()
        editor.updateTitleInMemory("Draft")
        editor.updateBodyInMemory("last words")
        val write = Gate()
        repository.nextWrite = write
        val debounce = launch { editor.flushPendingAutosave() }
        write.entered.await()
        debounce.cancelAndJoin()

        assertEquals(a, stored.getNoteById(a.id))
        assertTrue(editor.hasPendingAutosave)
        editor.flushPendingAutosave()
        val saved = requireNotNull(stored.getNoteById(a.id))
        assertEquals("Draft", saved.title)
        assertEquals("last words", saved.body)
        assertFalse(editor.hasPendingAutosave)
    }

    @Test
    fun failedWrite_keepsDraftUntilSuccessfulRetry() = runTest {
        val editor = editor()
        editor.updateBodyInMemory("retry me")
        repository.failNextWrite = true
        try {
            editor.flushPendingAutosave()
        } catch (_: IOException) {
            // A caller may receive the failure. The draft still has to be retryable.
        }
        assertFalse(repository.failNextWrite)
        assertEquals(a, stored.getNoteById(a.id))
        assertTrue(editor.hasPendingAutosave)
        editor.flushPendingAutosave()
        assertEquals("retry me", stored.getNoteById(a.id)?.body)
        assertFalse(editor.hasPendingAutosave)
    }

    @Test
    fun uiFlush_reportsFailureAndAllowsRetry() = runTest {
        val editor = editor()
        editor.updateBodyInMemory("keep this")
        repository.failNextWrite = true
        assertFalse(editor.tryFlushAutosave())
        assertTrue(editor.uiState.value.statusMessage.orEmpty().contains("Save failed"))
        assertTrue(editor.hasPendingAutosave)
        assertTrue(editor.tryFlushAutosave())
        assertEquals("keep this", stored.getNoteById(a.id)?.body)
    }

    @Test
    fun delayedImportCannotOverwriteAnAiNoteBeingInserted() = runTest {
        val insert = Gate()
        val editor = editor(object : NoteRepository by stored {
            override suspend fun insertNote(note: NoteEntity): Long {
                insert.pause()
                return stored.insertNote(note)
            }
        })
        val beforeDownload = editor.autosaveRevision
        val saving = launch { editor.createNoteFromAiReply("New reply") }
        insert.entered.await()
        val restore = async {
            runCatching {
                editor.restoreBackupPayload(
                    listOf(NoteEntity(id = 3, body = "Old backup")), emptyList(), beforeDownload
                )
            }
        }
        testScheduler.runCurrent()
        insert.release.complete(Unit)
        saving.join()
        assertTrue(restore.await().exceptionOrNull() is IllegalStateException)
        assertEquals("New reply", stored.getNoteById(3)?.body)
        assertEquals(3, stored.getAllNotesSnapshot().size)
    }

    @Test
    fun sidebarPinCannotWriteAnOlderBodyAfterSelectionAndAutosave() = runTest {
        val editor = editor()
        val read = Gate()
        repository.nextRead = read
        val pin = launch { editor.togglePinNote(b.id) }
        read.entered.await()
        val edit = launch {
            editor.selectNoteByIdAsync(b.id)
            editor.updateBodyInMemory("New body")
            editor.flushPendingAutosave()
        }
        testScheduler.runCurrent()
        read.release.complete(Unit)
        pin.join()
        edit.join()
        val saved = requireNotNull(stored.getNoteById(b.id))
        assertEquals("New body", saved.body)
        assertTrue(saved.isPinned)
        assertTrue(editor.uiState.value.isPinned)
    }

    @Test
    fun delayedImportCannotResurrectDeletedNote() = runTest {
        val editor = editor()
        val beforeDownload = editor.autosaveRevision
        editor.deleteNote(b)
        val result = runCatching {
            editor.restoreBackupPayload(listOf(b), emptyList(), beforeDownload)
        }
        assertTrue(result.exceptionOrNull() is IllegalStateException)
        assertNull(stored.getNoteById(b.id))
    }

    @Test
    fun ambiguousBackupIdsLeaveEditorAndDatabaseUnchanged() = runTest {
        val editor = editor()
        val before = stored.getAllNotesSnapshot()
        val memo = AttachmentEntity(4, a.id, "AUDIO", "content://memo", "Memo")
        val changed = a.copy(body = "Imported")
        for ((notes, attachments) in listOf(
            listOf(changed.copy(id = 0)) to emptyList<AttachmentEntity>(),
            listOf(changed.copy(id = Long.MAX_VALUE)) to emptyList<AttachmentEntity>(),
            listOf(changed, a) to emptyList<AttachmentEntity>(),
            listOf(changed) to listOf(memo, memo.copy(label = "Another")),
            listOf(changed) to listOf(memo.copy(id = 0))
        )) {
            val result = runCatching { editor.restoreBackupPayload(notes, attachments) }
            assertTrue(result.exceptionOrNull() is IllegalArgumentException)
            assertEquals(before, stored.getAllNotesSnapshot())
            assertTrue(stored.getAllAttachmentsSnapshot().isEmpty())
            assertEquals(a.id, editor.uiState.value.activeNoteId)
            assertEquals(a.body, editor.uiState.value.body)
        }
    }

    @Test
    fun delayedImport_cannotOverwriteAlreadyFlushedDraft() = runTest {
        val editor = editor()
        val read = Gate()
        val restore = async {
            val revision = editor.autosaveRevision
            read.pause()
            runCatching { editor.restoreBackupPayload(listOf(a), emptyList(), revision) }
        }
        read.entered.await()
        editor.updateBodyInMemory("edited during download")
        assertTrue(editor.tryFlushAutosave())
        assertFalse(editor.hasPendingAutosave)
        read.release.complete(Unit)
        assertTrue(restore.await().exceptionOrNull() is IllegalStateException)
        assertEquals("edited during download", stored.getNoteById(a.id)?.body)
        assertEquals("edited during download", editor.uiState.value.body)
    }

    @Test
    fun failedLateWrite_keepsEditorDuringSelectionAndCreation() = runTest {
        for (create in listOf(false, true)) {
            val editor = editor()
            val read = Gate()
            repository.nextRead = read
            val transition = async {
                editor.tryEditorOperation {
                    if (create) editor.createNewNote() else editor.selectNoteByIdAsync(b.id)
                }
            }
            read.entered.await()
            editor.updateBodyInMemory("late edit $create")
            repository.failNextWrite = true
            read.release.complete(Unit)
            assertFalse(transition.await())
            assertEquals(a.id, editor.uiState.value.activeNoteId)
            assertTrue(editor.hasPendingAutosave)
            assertTrue(editor.tryFlushAutosave())
            assertEquals("late edit $create", stored.getNoteById(a.id)?.body)
            assertEquals(b, stored.getNoteById(b.id))
        }
    }

    @Test
    fun olderWriteCompletion_cannotAcknowledgeANewerEdit() = runTest {
        val editor = editor()
        editor.updateBodyInMemory("first")
        val write = Gate()
        repository.nextWrite = write
        val save = launch { editor.flushPendingAutosave() }
        write.entered.await()
        editor.updateBodyInMemory("second")
        write.release.complete(Unit)
        save.join()

        if (stored.getNoteById(a.id)?.body != "second") {
            assertTrue(editor.hasPendingAutosave)
        }
        editor.flushPendingAutosave()
        assertEquals("second", stored.getNoteById(a.id)?.body)
        assertFalse(editor.hasPendingAutosave)
    }

    @Test
    fun editWhileDestinationLoads_isSavedOnlyToTheOutgoingNote() = runTest {
        val editor = editor()
        val read = Gate()
        repository.nextRead = read
        val switch = async { editor.selectNoteByIdAsync(b.id) }
        read.entered.await()
        editor.updateBodyInMemory("A before switch")
        read.release.complete(Unit)

        assertEquals(b, switch.await())
        assertEquals(b.id, editor.uiState.value.activeNoteId)
        assertEquals(b.body, editor.uiState.value.body)
        assertEquals("A before switch", stored.getNoteById(a.id)?.body)
        assertEquals(b, stored.getNoteById(b.id))
        assertFalse(editor.hasPendingAutosave)
    }

    @Test
    fun reselectingStaleSnapshotOfActiveNote_doesNotRollBackEditorOrStorage() = runTest {
        val editor = editor()
        editor.updateBodyInMemory("still editing")
        editor.selectNoteAsync(a)
        assertEquals("still editing", editor.uiState.value.body)
        editor.flushPendingAutosave()
        assertEquals("still editing", stored.getNoteById(a.id)?.body)
        assertFalse(editor.hasPendingAutosave)
    }

    @Test
    fun titleEditedDuringRestore_recoversDraftWithoutOverwritingImportedTextOrInk() = runTest {
        verifyRestoreRace(editBeforeImport = true)
        verifyRestoreRace(editBeforeImport = false)
    }

    private suspend fun TestScope.verifyRestoreRace(editBeforeImport: Boolean) {
        val store = InMemoryNoteRepository(listOf(a, b))
        val source = GatedRepository(store)
        val editor = editor(source)
        val ink = listOf(
            InkStroke(
                colorArgb = 0xFF112233L,
                strokeWidth = 4f,
                points = listOf(InkPoint(1f, 2f, 10L), InkPoint(9f, 7f, 20L))
            )
        )
        val imported = a.copy(title = "Backup", body = "restored", inkStrokesJson = StrokeJsonCodec.encode(ink))
        val restore = Gate()
        source.nextRestore = restore
        // A Drive download may leave a new edit pending before the import even begins.
        if (editBeforeImport) editor.updateTitleInMemory("Late title")
        val job = launch { editor.restoreBackupPayload(listOf(imported), emptyList()) }
        restore.entered.await()
        if (!editBeforeImport) editor.updateTitleInMemory("Late title")
        restore.release.complete(Unit)
        job.join()
        editor.flushPendingAutosave()

        val restored = requireNotNull(store.getNoteById(a.id))
        assertEquals(imported.body, restored.body)
        assertEquals(ink, StrokeJsonCodec.decode(restored.inkStrokesJson))
        val recovered = store.getAllNotesSnapshot().single { it.id != a.id && it.id != b.id }
        assertTrue(recovered.title.contains("Late title"))
        assertEquals(a.body, recovered.body)
        assertEquals(b, store.getNoteById(b.id))
        assertTrue(editor.uiState.value.statusMessage.orEmpty().contains("Recovered", ignoreCase = true))
    }

    @Test
    fun selectingDeletedNoteWhileReplacementLoads_leavesAValidEditableNote() = runTest {
        verifyDeleteRace(selectDeleted = true)
    }

    @Test
    fun selectingAnotherSurvivorWhileReplacementLoads_keepsTheExplicitSelection() = runTest {
        verifyDeleteRace(selectDeleted = false)
    }

    private suspend fun TestScope.verifyDeleteRace(selectDeleted: Boolean) {
        val editor = editor()
        // B sorts first, so selecting C must override the default replacement.
        val c = NoteEntity(id = 3L, title = "C", body = "other note", updatedAt = 1L)
        stored.insertNote(c)
        val snapshot = Gate()
        repository.nextSnapshot = snapshot
        val deletion = launch { editor.deleteNote(a) }
        snapshot.entered.await()
        assertNull(stored.getNoteById(a.id))
        val selection = async { editor.selectNoteByIdAsync(if (selectDeleted) a.id else c.id) }
        testScheduler.runCurrent()
        snapshot.release.complete(Unit)
        deletion.join()
        val selected = selection.await()

        val activeId = requireNotNull(editor.uiState.value.activeNoteId)
        assertEquals(activeId, editor.activeNoteId.value)
        if (selectDeleted) {
            assertNull(selected)
        } else {
            assertEquals(c.id, selected?.id)
            assertEquals(c.id, activeId)
        }
        val survivor = requireNotNull(stored.getNoteById(activeId))
        assertEquals(survivor.body, editor.uiState.value.body)
        editor.updateBodyInMemory("next edit")
        editor.flushPendingAutosave()
        assertEquals("next edit", stored.getNoteById(activeId)?.body)
        assertFalse(editor.hasPendingAutosave)
        assertNull(stored.getNoteById(a.id))
    }

    private fun sampleStroke(x: Float, time: Long) = InkStroke(
        colorArgb = 0xFF112233L,
        strokeWidth = 4f,
        points = listOf(InkPoint(x, 2f, time), InkPoint(x + 8f, 7f, time + 10L))
    )

    private fun fractionStrokes(): List<InkStroke> = listOf(
        sampleStroke(40f, 10L).copy(points = listOf(InkPoint(40f, 10f, 10L), InkPoint(40f, 35f, 20L))),
        sampleStroke(10f, 30L).copy(points = listOf(InkPoint(10f, 50f, 30L), InkPoint(90f, 50f, 40L))),
        sampleStroke(30f, 50L).copy(points = listOf(InkPoint(30f, 60f, 50L), InkPoint(55f, 78f, 60L)))
    )

    @Test
    fun fractionRecognition_readsGroupsWithoutDividerAndPreservesNote() = runTest {
        val ink = fractionStrokes()
        val calls = mutableListOf<InkStroke>()
        val editor = editor(recognition = { group ->
            calls.add(group.single())
            Result.success(" " + calls.size + " ")
        })
        ink.forEach { editor.addStroke(it) }
        assertEquals("(1)/(2)", editor.recognizeFraction(a.id, ink))
        assertEquals(2, calls.size)
        assertTrue(calls[0] === ink[0] && calls[1] === ink[2])
        assertTrue(editor.matchesReviewedInk(ink))
        assertEquals(a.body, editor.uiState.value.body)
        assertEquals(a.body, stored.getNoteById(a.id)?.body)
    }

    @Test
    fun fractionRecognition_rejectsAmbiguousBarsAndStaleIdentityBeforeOcr() = runTest {
        var calls = 0
        val editor = editor(recognition = { calls++; Result.success("1") })
        val ink = fractionStrokes()
        ink.forEach { editor.addStroke(it) }
        assertNull(editor.recognizeFraction(b.id, ink))
        assertNull(editor.recognizeFraction(a.id, ink.map { it.copy() }))
        val extraBar = ink[1].copy(points = listOf(InkPoint(10f, 42f, 70L), InkPoint(90f, 42f, 80L)))
        editor.addStroke(extraBar)
        assertNull(editor.recognizeFraction(a.id, ink + extraBar))
        assertEquals(0, calls)
        assertTrue(editor.matchesReviewedInk(ink + extraBar))
    }

    @Test
    fun fractionRecognition_discardsDelayedResultAfterEqualLookingReplacement() = runTest {
        val gate = Gate()
        var calls = 0
        val editor = editor(recognition = {
            if (++calls == 2) gate.pause()
            Result.success(calls.toString())
        })
        val ink = fractionStrokes()
        ink.forEach { editor.addStroke(it) }
        val reading = async { editor.recognizeFraction(a.id, ink) }
        gate.entered.await()
        editor.deleteSelectedStrokes(setOf(2))
        val replacement = ink.last().copy()
        editor.addStroke(replacement)
        gate.release.complete(Unit)
        assertNull(reading.await())
        assertTrue(editor.matchesReviewedInk(ink.take(2) + replacement))
        assertEquals(a.body, editor.uiState.value.body)
    }

    @Test
    fun failedShapeCreationAndMoveRetryWithoutDuplication() = runTest {
        val editor = editor()
        val shape = sampleStroke(10f, 20L).copy(isDrawing = true, isShape = true)
        editor.updateBodyInMemory("preserve draft")
        repository.failNextWrite = true
        editor.addStroke(shape)
        assertTrue(editor.uiState.value.statusMessage.orEmpty().contains("Save failed"))
        assertTrue(editor.hasPendingAutosave)
        assertEquals(a, stored.getNoteById(a.id))
        assertTrue(editor.tryFlushAutosave())
        val beforeMove = stored.getNoteById(a.id)
        editor.clearStatus()
        repository.failNextWrite = true
        assertTrue(editor.moveStrokes(setOf(0), 21f, 33f))
        assertTrue(editor.uiState.value.statusMessage.orEmpty().contains("Save failed"))
        assertEquals(beforeMove, stored.getNoteById(a.id))
        assertTrue(editor.hasPendingAutosave)
        assertTrue(editor.tryFlushAutosave())
        val reopened = editor(stored)
        reopened.selectNoteByIdAsync(a.id)
        assertEquals("preserve draft", reopened.uiState.value.body)
        assertEquals(listOf(shape.translated(21f, 33f)), reopened.uiState.value.strokes)
        assertEquals(b, stored.getNoteById(b.id))
    }

    @Test
    fun failedScratchUndoAndRedoPreservePendingTextAndInkForRetry() = runTest {
        val editor = editor()
        val strokes = listOf(sampleStroke(1f, 10L), sampleStroke(20f, 30L), sampleStroke(40f, 50L))
        for (stroke in strokes) editor.addStroke(stroke)
        val remaining = listOf(strokes.last())

        suspend fun verify(body: String, expected: List<InkStroke>, edit: suspend () -> Unit) {
            val before = stored.getNoteById(a.id)
            editor.updateBodyInMemory(body)
            editor.clearStatus()
            repository.failNextWrite = true
            edit()
            assertFalse(repository.failNextWrite)
            assertTrue(editor.uiState.value.statusMessage.orEmpty().contains("Save failed"))
            assertEquals(before, stored.getNoteById(a.id))
            assertTrue(editor.hasPendingAutosave)
            assertEquals(expected, editor.uiState.value.strokes)
            assertTrue(editor.tryFlushAutosave())
            assertFalse(editor.hasPendingAutosave)
            val reopened = editor(stored)
            reopened.selectNoteByIdAsync(a.id)
            assertEquals(body, reopened.uiState.value.body)
            assertEquals(expected, reopened.uiState.value.strokes)
            assertEquals(b, stored.getNoteById(b.id))
        }

        verify("scratch", remaining) { editor.deleteSelectedStrokes(setOf(0, 1)) }
        assertTrue(editor.uiState.value.canUndo)
        verify("undo", strokes) { editor.undoStroke() }
        assertTrue(editor.uiState.value.canRedo)
        verify("redo", remaining) { editor.redoStroke() }
    }

    @Test
    fun cancelledScratchSaveIsDrainedBeforeSwitchingNotes() = runTest {
        val editor = editor()
        editor.addStroke(sampleStroke(1f, 10L))
        val gate = Gate()
        repository.nextWrite = gate
        val deletion = launch { editor.deleteSelectedStrokes(setOf(0)) }
        gate.entered.await()
        deletion.cancelAndJoin()
        assertTrue(editor.hasPendingAutosave)
        assertTrue(editor.uiState.value.strokes.isEmpty())
        editor.selectNoteByIdAsync(b.id)
        assertEquals(b.id, editor.uiState.value.activeNoteId)
        assertFalse(editor.hasPendingAutosave)
        assertTrue(StrokeJsonCodec.decode(requireNotNull(stored.getNoteById(a.id)).inkStrokesJson).isEmpty())
        assertEquals(b, stored.getNoteById(b.id))
    }

    @Test
    fun reviewedInkRequiresTheSameStrokeInstances() = runTest {
        val editor = editor()
        val original = sampleStroke(1f, 10L)
        editor.addStroke(original)
        val reviewed = editor.uiState.value.strokes.toList()
        assertTrue(editor.matchesReviewedInk(reviewed))
        editor.clearStrokes()
        assertFalse(editor.matchesReviewedInk(reviewed))
        editor.addStroke(original.copy())
        assertEquals(reviewed, editor.uiState.value.strokes)
        assertFalse(editor.matchesReviewedInk(reviewed))
        assertTrue(editor.matchesReviewedInk(editor.uiState.value.strokes))
    }

    @Test
    fun failedKeepInkWriteRetainsReviewedCopyAndLockedStrokeForRetry() = runTest {
        val editor = editor()
        val stroke = sampleStroke(1f, 10L)
        editor.addStroke(stroke)
        val before = requireNotNull(stored.getNoteById(a.id))
        assertEquals(listOf(stroke), StrokeJsonCodec.decode(before.inkStrokesJson))

        val reviewed = a.body + "\nReviewed text"
        val locked = listOf(stroke.copy(isDrawing = true))
        editor.updateBodyInMemory(reviewed)
        repository.failNextWrite = true
        editor.keepPendingHandwritingAsInk()

        assertFalse(repository.failNextWrite)
        assertEquals(before, stored.getNoteById(a.id))
        assertTrue(editor.hasPendingAutosave)
        assertEquals(reviewed, editor.uiState.value.body)
        assertEquals(locked, editor.uiState.value.strokes)

        editor.flushPendingAutosave()
        assertFalse(editor.hasPendingAutosave)
        val reopened = editor(stored)
        reopened.selectNoteByIdAsync(a.id)
        assertEquals(reviewed, reopened.uiState.value.body)
        assertEquals(locked, reopened.uiState.value.strokes)
        assertEquals(b, stored.getNoteById(b.id))
    }

    @Test
    fun penTargetConvertsOnlyCurrentPhraseAtVisibleOffset() = runTest {
        val first = sampleStroke(50f, 20L)
        val second = sampleStroke(70f, 30L)
        val old = sampleStroke(1f, 10L)
        val editor = editor(recognition = {
            assertEquals(listOf(first, second), it)
            Result.success("new")
        })
        listOf(old, first, second).forEach { editor.addStroke(it) }
        val target = PenInsertion(a.id, "original", 0).append(first).append(second)
        val request = PenConversion(target) { true }
        editor.commitHandwritingPreview(target.offset, forceFreshRecognition = true, pen = request).getOrThrow()
        val saved = requireNotNull(stored.getNoteById(a.id))
        assertEquals("new original", saved.body)
        assertEquals(listOf(old), StrokeJsonCodec.decode(saved.inkStrokesJson))
    }

    @Test
    fun delayedPenConversionPreservesInkWhenTargetOrDraftChanges() = runTest {
        for (editDraft in listOf(false, true)) {
            val gate = Gate()
            val editor = editor(recognition = {
                gate.pause()
                Result.success("stale")
            })
            val stroke = sampleStroke(1f, 10L)
            editor.addStroke(stroke)
            val target = PenInsertion(a.id, "original", 2).append(stroke)
            var current = true
            val request = PenConversion(target) { current }
            val conversion = async {
                editor.commitHandwritingPreview(target.offset, forceFreshRecognition = true, pen = request)
            }
            gate.entered.await()
            if (editDraft) editor.updateBody("changed") else current = false
            gate.release.complete(Unit)
            assertEquals("", conversion.await().getOrThrow())
            assertEquals(if (editDraft) "changed" else "original", editor.uiState.value.body)
            assertEquals(listOf(stroke), editor.uiState.value.strokes)
        }
    }

    @Test
    fun handwritingRecognition_preservesStrokesDrawnDuringRecognition() = runTest {
        val gate = Gate()
        val editor = editor(recognition = {
            gate.pause()
            Result.success("recognized")
        })
        val original = sampleStroke(1f, 10L)
        val later = sampleStroke(50f, 30L)
        editor.addStroke(original)
        val conversion = async { editor.convertHandwritingToText(clearCanvasAfter = true) }
        gate.entered.await()
        editor.addStroke(later)
        gate.release.complete(Unit)
        conversion.await().getOrThrow()

        assertEquals("original\nrecognized", editor.uiState.value.body)
        assertEquals(listOf(later), editor.uiState.value.strokes)
        val saved = requireNotNull(stored.getNoteById(a.id))
        assertEquals("original\nrecognized", saved.body)
        assertEquals(listOf(later), StrokeJsonCodec.decode(saved.inkStrokesJson))
    }

    @Test
    fun handwritingRecognition_doesNotModifyAnotherNote() = runTest {
        val gate = Gate()
        val editor = editor(recognition = {
            gate.pause()
            Result.success("recognized")
        })
        editor.addStroke(sampleStroke(1f, 10L))
        val conversion = async { editor.convertHandwritingToText(clearCanvasAfter = true) }
        gate.entered.await()
        editor.selectNoteByIdAsync(b.id)
        val later = sampleStroke(50f, 30L)
        editor.addStroke(later)
        gate.release.complete(Unit)
        conversion.await().getOrThrow()

        assertEquals(b.body, editor.uiState.value.body)
        assertEquals(listOf(later), editor.uiState.value.strokes)
        assertEquals(b.body, stored.getNoteById(b.id)?.body)
        assertEquals(a.body, stored.getNoteById(a.id)?.body)
        assertFalse(editor.uiState.value.isConvertingHandwriting)
    }

    @Test
    fun commitAfterNewStroke_recognizesBothInsteadOfDeletingUnpreviewedInk() = runTest {
        val editor = editor(recognition = { Result.success("count ${it.size}") })
        editor.addStroke(sampleStroke(1f, 10L))
        assertEquals("count 1", editor.refreshHandwritingPreview().getOrThrow())
        editor.addStroke(sampleStroke(50f, 30L))

        assertEquals("count 2", editor.commitHandwritingPreview().getOrThrow())
        val saved = requireNotNull(stored.getNoteById(a.id))
        assertEquals("original\ncount 2", saved.body)
        assertTrue(StrokeJsonCodec.decode(saved.inkStrokesJson).isEmpty())
    }

    @Test
    fun polishAfterEqualLookingReplacement_requiresNewRecognition() = runTest {
        var calls = 0
        val editor = editor(recognition = { Result.success("pass ${++calls}") })
        val first = sampleStroke(1f, 10L)
        editor.addStroke(first)
        editor.refreshHandwritingPreview().getOrThrow()
        editor.deleteSelectedStrokes(setOf(0))
        editor.addStroke(first.copy())

        assertEquals("pass 2", editor.polishAndInsertHandwriting().getOrThrow())
        assertEquals(2, calls)
    }

    @Test
    fun latePreviewFromPreviousNote_cannotReplaceNewerPreview() = runTest {
        val gate = Gate()
        var calls = 0
        val editor = editor(recognition = {
            if (++calls == 1) {
                gate.pause()
                Result.success("stale")
            } else {
                Result.success("current")
            }
        })
        editor.addStroke(sampleStroke(1f, 10L))
        val stale = async { editor.refreshHandwritingPreview() }
        gate.entered.await()
        editor.selectNoteByIdAsync(b.id)
        editor.addStroke(sampleStroke(1f, 10L))
        editor.refreshHandwritingPreview().getOrThrow()
        gate.release.complete(Unit)
        stale.await().getOrThrow()

        assertEquals("current", editor.uiState.value.liveHandwritingPreview)
        assertEquals("current", editor.commitHandwritingPreview().getOrThrow())
        assertEquals(2, calls)
    }

    @Test
    fun simultaneousEquationPreview_preservesInkAndNote() = runTest {
        val input = "x+y=3;x-y=1"
        val editor = editor(recognition = { Result.success(input) })
        val stroke = sampleStroke(1f, 10L)
        editor.addStroke(stroke)

        assertEquals(input, editor.refreshHandwritingPreview().getOrThrow())
        val state = editor.uiState.value
        assertEquals(input, state.liveHandwritingPreview)
        assertTrue(state.mathSolutionPreview.contains("x = 2, y = 1"))
        assertTrue(state.strokes.single() === stroke)
        assertEquals(a.body, state.body)
        assertEquals(a.body, stored.getNoteById(a.id)?.body)
    }

    @Test fun renameFlushesDraftAndKeepsSelfLinksAfterNextSave() = runTest {
        val editor = editor()
        val stroke = sampleStroke(1f, 10L)
        editor.addStroke(stroke)
        stored.updateNote(b.copy(body = "Visit [[Draft|here]]"))
        editor.updateTitleInMemory("Draft")
        editor.updateBodyInMemory("Edited [[Draft]]")
        assertTrue(editor.hasPendingAutosave)

        assertEquals(2, editor.renameWithLinks(a.id, "Draft", "River"))
        assertEquals("River", editor.uiState.value.title)
        assertEquals("Edited [[River]]", editor.uiState.value.body)
        assertEquals(listOf(stroke), editor.uiState.value.strokes)
        assertEquals("Visit [[River|here]]", stored.getNoteById(b.id)?.body)
        editor.updateBodyInMemory(editor.uiState.value.body + " again")
        editor.flushPendingAutosave()
        val saved = requireNotNull(stored.getNoteById(a.id))
        assertEquals("River", saved.title)
        assertEquals("Edited [[River]] again", saved.body)
        assertEquals(listOf(stroke), StrokeJsonCodec.decode(saved.inkStrokesJson))
    }

    @Test fun staleSelectionAfterRenameCannotUndoRepairedLinksOnAutosave() = runTest {
        val editor = editor()
        stored.updateNote(b.copy(body = "See [[A]]"))
        val staleB = requireNotNull(stored.getNoteById(b.id))
        assertEquals(1, editor.renameWithLinks(a.id, "A", "River"))
        assertEquals("See [[River]]", stored.getNoteById(b.id)?.body)

        editor.selectNoteAsync(staleB)
        assertEquals(b.id, editor.uiState.value.activeNoteId)
        editor.updateBodyInMemory(editor.uiState.value.body + " today")
        editor.flushPendingAutosave()
        assertEquals("See [[River]] today", stored.getNoteById(b.id)?.body)
    }

    @Test fun staleRenameDoesNotChangeTitleOrLinks() = runTest {
        val editor = editor()
        stored.updateNote(b.copy(body = "[[A]]"))
        val before = stored.getBackupSnapshot()
        try {
            editor.renameWithLinks(a.id, "Prior title", "New title")
            throw AssertionError("Expected stale rename rejection")
        } catch (_: IllegalArgumentException) {
            assertEquals(before, stored.getBackupSnapshot())
            assertEquals(a.title, editor.uiState.value.title)
        }
    }

    @Test fun duplicateLinkRequestsChoiceWithoutOpeningOrCreating() = runTest {
        val editor = editor()
        stored.insertNote(NoteEntity(id = 3L, title = " b ", folder = "Other"))
        val before = stored.getBackupSnapshot()
        var requested: String? = null
        assertNull(editor.openOrCreateWikiLink("B") { requested = it })
        assertEquals("B", requested)
        assertEquals(a.id, editor.uiState.value.activeNoteId)
        assertEquals(before, stored.getBackupSnapshot())
    }

    @Test
    fun manualOcrKeepsEqualLookingAppendByIdentity() = runTest {
        val gate = Gate()
        val editor = editor(recognition = {
            gate.pause()
            Result.success("recognized")
        })
        val original = sampleStroke(1f, 10L)
        val later = original.copy()
        editor.addStroke(original)
        val conversion = async { editor.commitHandwritingPreview(forceFreshRecognition = true) }
        gate.entered.await()
        editor.addStroke(later)
        gate.release.complete(Unit)
        assertEquals("recognized", conversion.await().getOrThrow())
        assertTrue(editor.matchesReviewedInk(listOf(later)))
        val saved = requireNotNull(stored.getNoteById(a.id))
        assertEquals("original\nrecognized", saved.body)
        assertEquals(listOf(later), StrokeJsonCodec.decode(saved.inkStrokesJson))
    }

    @Test
    fun manualOcrRejectsReplacedOriginalEvenWithNewInk() = runTest {
        val gate = Gate()
        val editor = editor(recognition = {
            gate.pause()
            Result.success("stale")
        })
        val original = sampleStroke(1f, 10L)
        val replacement = original.copy()
        val later = sampleStroke(50f, 30L)
        editor.addStroke(original)
        val conversion = async { editor.commitHandwritingPreview(forceFreshRecognition = true) }
        gate.entered.await()
        editor.deleteSelectedStrokes(setOf(0))
        editor.addStroke(replacement)
        editor.addStroke(later)
        gate.release.complete(Unit)
        assertEquals("", conversion.await().getOrThrow())
        assertEquals(a.body, editor.uiState.value.body)
        assertTrue(editor.matchesReviewedInk(listOf(replacement, later)))
    }

    @Test
    fun penConversionRejectsAppendedInkEvenWithCurrentAnchor() = runTest {
        val gate = Gate()
        val editor = editor(recognition = {
            gate.pause()
            Result.success("stale")
        })
        val original = sampleStroke(1f, 10L)
        val later = sampleStroke(50f, 30L)
        editor.addStroke(original)
        val target = PenInsertion(a.id, a.body, 0).append(original)
        val request = PenConversion(target) { true }
        val conversion = async {
            editor.commitHandwritingPreview(target.offset, forceFreshRecognition = true, pen = request)
        }
        gate.entered.await()
        editor.addStroke(later)
        gate.release.complete(Unit)
        assertEquals("", conversion.await().getOrThrow())
        assertEquals(a.body, editor.uiState.value.body)
        assertTrue(editor.matchesReviewedInk(listOf(original, later)))
    }

    @Test
    fun previewConversionUndoRedoRestoresInkAndBodyTogether() = runTest {
        val editor = editor(recognition = { Result.success("recognized") })
        val ink = sampleStroke(1f, 10L)
        val later = sampleStroke(50f, 30L)
        editor.addStroke(ink)
        editor.refreshHandwritingPreview().getOrThrow()
        editor.commitHandwritingPreview().getOrThrow()
        assertEquals("original\nrecognized", editor.uiState.value.body)
        assertTrue(editor.uiState.value.strokes.isEmpty())
        editor.addStroke(later)
        editor.undoStroke()
        assertEquals("original\nrecognized", editor.uiState.value.body)
        editor.undoStroke()
        assertEquals(a.body, editor.uiState.value.body)
        assertEquals(listOf(ink), editor.uiState.value.strokes)
        val undone = requireNotNull(stored.getNoteById(a.id))
        assertEquals(a.body, undone.body)
        assertEquals(listOf(ink), StrokeJsonCodec.decode(undone.inkStrokesJson))
        editor.redoStroke()
        assertEquals("original\nrecognized", editor.uiState.value.body)
        assertTrue(editor.uiState.value.strokes.isEmpty())
        editor.redoStroke()
        assertEquals(listOf(later), editor.uiState.value.strokes)
        val redone = requireNotNull(stored.getNoteById(a.id))
        assertEquals("original\nrecognized", redone.body)
        assertEquals(listOf(later), StrokeJsonCodec.decode(redone.inkStrokesJson))
    }

    @Test
    fun conversionUndoPreservesAppendedTextAndRejectsConflictingEdit() = runTest {
        val editor = editor(recognition = { Result.success("recognized") })
        val ink = sampleStroke(1f, 10L)
        editor.addStroke(ink)
        editor.commitHandwritingPreview().getOrThrow()
        editor.updateBody("original\nrecognized\nlater")
        editor.undoStroke()
        assertEquals("original\nlater", editor.uiState.value.body)
        assertEquals(listOf(ink), editor.uiState.value.strokes)
        editor.redoStroke()
        assertEquals("original\nrecognized\nlater", editor.uiState.value.body)
        editor.updateBody("edited converted text")
        editor.undoStroke()
        assertEquals("edited converted text", editor.uiState.value.body)
        assertTrue(editor.uiState.value.strokes.isEmpty())
        assertTrue(editor.uiState.value.canUndo)
    }

    @Test
    fun directConversionUndoRestoresOriginalInkAndRemovesText() = runTest {
        val editor = editor(recognition = { Result.success("recognized") })
        val ink = sampleStroke(1f, 10L)
        editor.addStroke(ink)
        editor.convertHandwritingToText(clearCanvasAfter = true).getOrThrow()
        editor.undoStroke()
        assertEquals(a.body, editor.uiState.value.body)
        assertEquals(listOf(ink), editor.uiState.value.strokes)
        editor.redoStroke()
        assertEquals("original\nrecognized", editor.uiState.value.body)
        assertTrue(editor.uiState.value.strokes.isEmpty())
    }

}
