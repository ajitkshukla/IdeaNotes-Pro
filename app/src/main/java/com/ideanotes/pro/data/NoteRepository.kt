package com.ideanotes.pro.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal fun requireSameOwner(existingOwner: Long?, incoming: AttachmentEntity) {
    require(existingOwner == null || existingOwner == incoming.noteId) {
        "Attachment ${incoming.id} already belongs to another note."
    }
}

data class BackupSnapshot(
    val notes: List<NoteEntity>,
    val attachments: List<AttachmentEntity>
)

/** Run the conflict check on the same committed rows used for the insert transaction. */
fun interface FolderInsertPlan {
    fun newNotes(current: List<NoteSummary>): List<NoteEntity>
}

interface NoteRepository {
    suspend fun insertFolderCopies(plan: FolderInsertPlan): Int =
        throw UnsupportedOperationException("Atomic folder import is unavailable.")

    /** Atomic rename and repair. Counts source notes whose body changed, including self-links. */
    suspend fun renameWithLinks(id: Long, expectedTitle: String, newTitle: String): Int =
        throw UnsupportedOperationException("This repository cannot rename linked notes atomically.")


    /** Both collections must reflect the same committed state. */
    suspend fun getBackupSnapshot(): BackupSnapshot

    fun observeAllNotes(): Flow<List<NoteEntity>>
    suspend fun getAllNotesSnapshot(): List<NoteEntity>
    fun observeNoteSummaries(): Flow<List<NoteSummary>> =
        observeAllNotes().map { notes -> notes.map(NoteSummary::fromEntity) }
    suspend fun getAllNoteSummariesSnapshot(): List<NoteSummary> =
        getAllNotesSnapshot().map(NoteSummary::fromEntity)
    suspend fun getNoteById(id: Long): NoteEntity?
    suspend fun insertNote(note: NoteEntity): Long
    suspend fun updateNote(note: NoteEntity)
    suspend fun deleteNote(note: NoteEntity)

    fun observeAttachments(noteId: Long): Flow<List<AttachmentEntity>>
    suspend fun getAttachmentsForNote(noteId: Long): List<AttachmentEntity> =
        getAllAttachmentsSnapshot().filter { it.noteId == noteId }
    suspend fun getAllAttachmentsSnapshot(): List<AttachmentEntity>
    suspend fun insertAttachment(attachment: AttachmentEntity): Long
    suspend fun updateAttachment(attachment: AttachmentEntity)
    suspend fun updateAttachmentGeometry(
        attachmentId: Long,
        posX: Float,
        posY: Float,
        widthDp: Float,
        heightDp: Float
    )
    suspend fun updateAttachmentContent(
        attachmentId: Long,
        uriOrUrl: String,
        label: String
    )
    /** Consume ink only if the exact table used for hit testing still accepts the text. */
    suspend fun commitTableRecognition(expected: AttachmentEntity, updated: CanvasTableData): Boolean

    suspend fun deleteAttachment(attachment: AttachmentEntity)

    suspend fun addCanvasTable(
        noteId: Long,
        tableData: CanvasTableData,
        posX: Float,
        posY: Float,
        widthDp: Float,
        heightDp: Float
    ): Long {
        return insertAttachment(
            AttachmentEntity(
                noteId = noteId,
                type = AttachmentType.TABLE.name,
                uriOrUrl = CanvasTableData.encode(tableData),
                label = "${tableData.rows}×${tableData.cols} Table",
                posX = posX,
                posY = posY,
                widthDp = widthDp,
                heightDp = heightDp
            )
        )
    }

    suspend fun updateCanvasTableData(
        attachment: AttachmentEntity,
        tableData: CanvasTableData
    ) {
        updateAttachmentContent(
            attachmentId = attachment.id,
            uriOrUrl = CanvasTableData.encode(tableData),
            label = "${tableData.rows}×${tableData.cols} Table"
        )
    }

    suspend fun restoreSnapshot(
        notes: List<NoteEntity>,
        attachments: List<AttachmentEntity>
    ) {
        for (note in notes) {
            insertNote(note)
        }
        for (attachment in attachments) {
            insertAttachment(attachment)
        }
    }
}

class RoomNoteRepository(
    private val dao: NoteDao
) : NoteRepository {

    override suspend fun insertFolderCopies(plan: FolderInsertPlan): Int = dao.insertFolderCopies(plan)

    override suspend fun renameWithLinks(id: Long, expectedTitle: String, newTitle: String): Int =
        dao.renameWithLinks(id, expectedTitle, newTitle)

    override suspend fun getBackupSnapshot(): BackupSnapshot = dao.getBackupSnapshot()

    override fun observeAllNotes(): Flow<List<NoteEntity>> = dao.observeAllNotes()
    override suspend fun getAllNotesSnapshot(): List<NoteEntity> = dao.getAllNotesSnapshot()
    override fun observeNoteSummaries(): Flow<List<NoteSummary>> = dao.observeNoteSummaries()
    override suspend fun getAllNoteSummariesSnapshot(): List<NoteSummary> = dao.getAllNoteSummariesSnapshot()
    override suspend fun getNoteById(id: Long): NoteEntity? = dao.getNoteById(id)
    override suspend fun insertNote(note: NoteEntity): Long = dao.insertNote(note)
    override suspend fun updateNote(note: NoteEntity) = dao.updateNote(note)
    override suspend fun deleteNote(note: NoteEntity) = dao.deleteNote(note)

    override fun observeAttachments(noteId: Long): Flow<List<AttachmentEntity>> =
        dao.observeAttachments(noteId)
    override suspend fun getAttachmentsForNote(noteId: Long): List<AttachmentEntity> =
        dao.getAttachmentsForNote(noteId)
    override suspend fun getAllAttachmentsSnapshot(): List<AttachmentEntity> =
        dao.getAllAttachmentsSnapshot()
    override suspend fun insertAttachment(attachment: AttachmentEntity): Long =
        dao.insertAttachment(attachment)
    override suspend fun updateAttachment(attachment: AttachmentEntity) =
        dao.updateAttachment(attachment)
    override suspend fun updateAttachmentGeometry(
        attachmentId: Long,
        posX: Float,
        posY: Float,
        widthDp: Float,
        heightDp: Float
    ) = dao.updateAttachmentGeometry(attachmentId, posX, posY, widthDp, heightDp)
    override suspend fun updateAttachmentContent(
        attachmentId: Long,
        uriOrUrl: String,
        label: String
    ) = dao.updateAttachmentContent(attachmentId, uriOrUrl, label)
    override suspend fun commitTableRecognition(expected: AttachmentEntity, updated: CanvasTableData): Boolean =
        dao.commitTableRecognition(
            expected.id, expected.noteId, expected.createdAt, expected.uriOrUrl,
            CanvasTableData.encode(updated), expected.posX, expected.posY, expected.widthDp, expected.heightDp
        ) == 1

    override suspend fun deleteAttachment(attachment: AttachmentEntity) =
        dao.deleteAttachment(attachment)

    override suspend fun restoreSnapshot(
        notes: List<NoteEntity>,
        attachments: List<AttachmentEntity>
    ) = dao.restoreSnapshotAtomic(notes, attachments)
}

class InMemoryNoteRepository(
    initialNotes: List<NoteEntity> = emptyList(),
    initialAttachments: List<AttachmentEntity> = emptyList()
) : NoteRepository {

    private val mutex = Mutex()
    private val notesFlow = MutableStateFlow<Map<Long, NoteEntity>>(emptyMap())
    private val attachmentsFlow = MutableStateFlow<Map<Long, AttachmentEntity>>(emptyMap())

    private var nextNoteId: Long = 1L
    private var nextAttachmentId: Long = 1L

    init {
        val seedNotes = LinkedHashMap<Long, NoteEntity>()
        for (note in initialNotes) {
            val id = if (note.id == 0L) nextNoteId++ else {
                if (note.id >= nextNoteId) nextNoteId = note.id + 1
                note.id
            }
            seedNotes[id] = note.copy(id = id)
        }
        notesFlow.value = seedNotes

        val seedAttachments = LinkedHashMap<Long, AttachmentEntity>()
        for (attachment in initialAttachments) {
            require(seedNotes.containsKey(attachment.noteId)) {
                "Foreign key constraint failed: noteId=${attachment.noteId} does not exist."
            }
            val id = if (attachment.id == 0L) nextAttachmentId++ else {
                if (attachment.id >= nextAttachmentId) nextAttachmentId = attachment.id + 1
                attachment.id
            }
            seedAttachments[id] = attachment.copy(id = id)
        }
        attachmentsFlow.value = seedAttachments
    }

    override suspend fun insertFolderCopies(plan: FolderInsertPlan): Int = mutex.withLock {
        val before = notesFlow.value
        val rows = plan.newNotes(sortNotes(before.values).map(NoteSummary::fromEntity))
        val after = before.toMutableMap()
        var next = nextNoteId
        for (row in rows) {
            require(row.id == 0L)
            check(next in 1L until Long.MAX_VALUE && next !in after)
            after[next] = row.copy(id = next)
            next++
        }
        nextNoteId = next
        notesFlow.value = after
        rows.size
    }

    override suspend fun renameWithLinks(id: Long, expectedTitle: String, newTitle: String): Int = mutex.withLock {
        val before = notesFlow.value
        val rename = WikiRename(before.values.map(NoteSummary::fromEntity), id, expectedTitle, newTitle)
        var changed = 0
        val updated = before.mapValues { (key, note) ->
            val body = rename.repair(note.body)
            if (body != note.body) changed++
            note.copy(title = if (key == id) rename.title else note.title, body = body)
        }
        notesFlow.value = updated
        changed
    }

    override suspend fun getBackupSnapshot(): BackupSnapshot = mutex.withLock {
        BackupSnapshot(sortNotes(notesFlow.value.values), sortAttachments(attachmentsFlow.value.values))
    }

    override fun observeAllNotes(): Flow<List<NoteEntity>> =
        notesFlow.map { map -> sortNotes(map.values) }

    override suspend fun getAllNotesSnapshot(): List<NoteEntity> =
        mutex.withLock { sortNotes(notesFlow.value.values) }

    override fun observeNoteSummaries(): Flow<List<NoteSummary>> =
        notesFlow.map { map -> sortNotes(map.values).map(NoteSummary::fromEntity) }

    override suspend fun getAllNoteSummariesSnapshot(): List<NoteSummary> =
        mutex.withLock { sortNotes(notesFlow.value.values).map(NoteSummary::fromEntity) }

    override suspend fun getNoteById(id: Long): NoteEntity? =
        mutex.withLock { notesFlow.value[id] }

    override suspend fun insertNote(note: NoteEntity): Long = mutex.withLock {
        val assignedId = if (note.id == 0L) {
            nextNoteId++
        } else {
            if (note.id >= nextNoteId) nextNoteId = note.id + 1
            note.id
        }
        val stored = note.copy(id = assignedId)
        val updated = notesFlow.value.toMutableMap().apply { put(assignedId, stored) }
        notesFlow.value = updated
        assignedId
    }

    override suspend fun updateNote(note: NoteEntity) = mutex.withLock {
        if (!notesFlow.value.containsKey(note.id)) return@withLock
        val updated = notesFlow.value.toMutableMap().apply { put(note.id, note) }
        notesFlow.value = updated
    }

    override suspend fun deleteNote(note: NoteEntity) = mutex.withLock {
        if (!notesFlow.value.containsKey(note.id)) return@withLock
        notesFlow.value = notesFlow.value.toMutableMap().apply { remove(note.id) }
        attachmentsFlow.value = attachmentsFlow.value.filterValues { it.noteId != note.id }
    }

    override fun observeAttachments(noteId: Long): Flow<List<AttachmentEntity>> =
        attachmentsFlow.map { map ->
            sortAttachments(map.values.filter { it.noteId == noteId })
        }

    override suspend fun getAttachmentsForNote(noteId: Long): List<AttachmentEntity> =
        mutex.withLock { sortAttachments(attachmentsFlow.value.values.filter { it.noteId == noteId }) }

    override suspend fun getAllAttachmentsSnapshot(): List<AttachmentEntity> =
        mutex.withLock { sortAttachments(attachmentsFlow.value.values) }

    override suspend fun insertAttachment(attachment: AttachmentEntity): Long = mutex.withLock {
        require(notesFlow.value.containsKey(attachment.noteId)) {
            "Foreign key constraint failed: noteId=${attachment.noteId} does not exist."
        }
        val assignedId = if (attachment.id == 0L) {
            nextAttachmentId++
        } else {
            if (attachment.id >= nextAttachmentId) nextAttachmentId = attachment.id + 1
            attachment.id
        }
        val stored = attachment.copy(id = assignedId)
        val updated = attachmentsFlow.value.toMutableMap().apply { put(assignedId, stored) }
        attachmentsFlow.value = updated
        assignedId
    }

    override suspend fun updateAttachment(attachment: AttachmentEntity) = mutex.withLock {
        if (!attachmentsFlow.value.containsKey(attachment.id)) return@withLock
        require(notesFlow.value.containsKey(attachment.noteId)) {
            "Foreign key constraint failed: noteId=${attachment.noteId} does not exist."
        }
        val updated = attachmentsFlow.value.toMutableMap().apply { put(attachment.id, attachment) }
        attachmentsFlow.value = updated
    }

    override suspend fun updateAttachmentGeometry(
        attachmentId: Long,
        posX: Float,
        posY: Float,
        widthDp: Float,
        heightDp: Float
    ) = mutex.withLock {
        val existing = attachmentsFlow.value[attachmentId] ?: return@withLock
        val updated = existing.copy(
            posX = posX,
            posY = posY,
            widthDp = widthDp,
            heightDp = heightDp
        )
        attachmentsFlow.value = attachmentsFlow.value.toMutableMap().apply { put(attachmentId, updated) }
    }

    override suspend fun updateAttachmentContent(
        attachmentId: Long,
        uriOrUrl: String,
        label: String
    ) = mutex.withLock {
        val existing = attachmentsFlow.value[attachmentId] ?: return@withLock
        val updated = existing.copy(
            uriOrUrl = uriOrUrl,
            label = label
        )
        attachmentsFlow.value = attachmentsFlow.value.toMutableMap().apply { put(attachmentId, updated) }
    }

    override suspend fun commitTableRecognition(expected: AttachmentEntity, updated: CanvasTableData): Boolean =
        mutex.withLock {
            val current = attachmentsFlow.value[expected.id] ?: return@withLock false
            if (current.type != AttachmentType.TABLE.name || current.noteId != expected.noteId ||
                current.createdAt != expected.createdAt || current.uriOrUrl != expected.uriOrUrl ||
                current.posX != expected.posX || current.posY != expected.posY ||
                current.widthDp != expected.widthDp || current.heightDp != expected.heightDp
            ) return@withLock false
            attachmentsFlow.value = attachmentsFlow.value + (current.id to current.copy(uriOrUrl = CanvasTableData.encode(updated)))
            true
        }

    override suspend fun deleteAttachment(attachment: AttachmentEntity) = mutex.withLock {
        if (!attachmentsFlow.value.containsKey(attachment.id)) return@withLock
        attachmentsFlow.value = attachmentsFlow.value.toMutableMap().apply { remove(attachment.id) }
    }

    override suspend fun restoreSnapshot(
        notes: List<NoteEntity>,
        attachments: List<AttachmentEntity>
    ) = mutex.withLock {
        val nextNotes = notesFlow.value.toMutableMap()
        val nextAttachments = attachmentsFlow.value.toMutableMap()
        var candidateNextNoteId = nextNoteId
        var candidateNextAttachmentId = nextAttachmentId

        for (note in notes) {
            val assignedId = if (note.id == 0L) {
                candidateNextNoteId++
            } else {
                if (note.id >= candidateNextNoteId) candidateNextNoteId = note.id + 1
                note.id
            }
            nextNotes[assignedId] = note.copy(id = assignedId)
        }

        for (attachment in attachments) {
            require(nextNotes.containsKey(attachment.noteId)) {
                "Foreign key constraint failed: noteId=${attachment.noteId} does not exist."
            }
            val assignedId = if (attachment.id == 0L) {
                candidateNextAttachmentId++
            } else {
                if (attachment.id >= candidateNextAttachmentId) candidateNextAttachmentId = attachment.id + 1
                attachment.id
            }
            requireSameOwner(nextAttachments[assignedId]?.noteId, attachment)
            nextAttachments[assignedId] = attachment.copy(id = assignedId)
        }

        notesFlow.value = nextNotes
        attachmentsFlow.value = nextAttachments
        nextNoteId = candidateNextNoteId
        nextAttachmentId = candidateNextAttachmentId
    }

    private fun sortNotes(notes: Collection<NoteEntity>): List<NoteEntity> =
        notes.sortedWith(
            compareByDescending<NoteEntity> { it.isPinned }
                .thenByDescending { it.updatedAt }
                .thenByDescending { it.id }
        )

    private fun sortAttachments(attachments: Collection<AttachmentEntity>): List<AttachmentEntity> =
        attachments.sortedWith(
            compareByDescending<AttachmentEntity> { it.createdAt }.thenByDescending { it.id }
        )
}
