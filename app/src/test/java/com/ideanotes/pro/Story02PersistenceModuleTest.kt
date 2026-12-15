package com.ideanotes.pro

import com.ideanotes.pro.data.AttachmentEntity
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.data.NoteDao
import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.data.NoteSummary
import com.ideanotes.pro.data.PaperTemplate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import kotlin.coroutines.Continuation

@OptIn(ExperimentalCoroutinesApi::class)
class Story02PersistenceModuleTest {

    @Test
    fun observeNoteSummaries_ordersByPinnedThenUpdatedAtDesc_andReactsToMutations() = runTest {
        val repo = InMemoryNoteRepository()
        val emissions = mutableListOf<List<NoteSummary>>()
        val collectorJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repo.observeNoteSummaries().collect { emissions.add(it) }
        }

        assertEquals(emptyList<NoteSummary>(), emissions.last())

        val unpinnedOldId = repo.insertNote(
            NoteEntity(
                title = "Unpinned Old",
                body = "Body A",
                inkStrokesJson = """[{"points":[{"x":1,"y":2}]}]""",
                updatedAt = 1_000L,
                folder = "Work",
                isPinned = false,
                paperTemplate = PaperTemplate.RULED.name,
                isPaged = false
            )
        )
        val unpinnedNewId = repo.insertNote(
            NoteEntity(
                title = "Unpinned New",
                body = "Body B",
                inkStrokesJson = """[{"points":[{"x":3,"y":4}]}]""",
                updatedAt = 5_000L,
                folder = "Personal",
                isPinned = false,
                paperTemplate = PaperTemplate.GRID.name,
                isPaged = true
            )
        )
        val pinnedOldId = repo.insertNote(
            NoteEntity(
                title = "Pinned Old",
                body = "Body C",
                updatedAt = 2_000L,
                folder = "Archive",
                isPinned = true,
                paperTemplate = PaperTemplate.DOTS.name,
                isPaged = false
            )
        )
        val pinnedNewId = repo.insertNote(
            NoteEntity(
                title = "Pinned New",
                body = "Body D",
                updatedAt = 4_000L,
                folder = "Work",
                isPinned = true,
                paperTemplate = PaperTemplate.CORNELL.name,
                isPaged = true
            )
        )

        assertEquals(
            listOf(pinnedNewId, pinnedOldId, unpinnedNewId, unpinnedOldId),
            emissions.last().map { it.id }
        )

        // Update: pin the previously unpinned old note and bump its updatedAt above all others
        val promoted = requireNotNull(repo.getNoteById(unpinnedOldId)).copy(
            title = "Promoted Pinned",
            updatedAt = 9_000L,
            isPinned = true
        )
        repo.updateNote(promoted)

        assertEquals(
            listOf(unpinnedOldId, pinnedNewId, pinnedOldId, unpinnedNewId),
            emissions.last().map { it.id }
        )
        assertEquals("Promoted Pinned", emissions.last().first().title)
        assertTrue(emissions.last().first().isPinned)

        // Delete: remove pinnedNewId and verify reactive emission drops it
        repo.deleteNote(requireNotNull(repo.getNoteById(pinnedNewId)))

        assertEquals(
            listOf(unpinnedOldId, pinnedOldId, unpinnedNewId),
            emissions.last().map { it.id }
        )
        assertTrue(
            "Expected reactive emissions for initial state plus all inserts, update, and delete",
            emissions.size >= 7
        )

        collectorJob.cancel()
    }

    @Test
    fun getAllNoteSummariesSnapshot_returnsAccurateLightweightSummariesWithoutInkStrokes() = runTest {
        val heavyInkJson = "[" + (1..200).joinToString(",") { i ->
            """{"id":"s$i","points":[{"x":$i,"y":${i * 2}}]}"""
        } + "]"

        val repo = InMemoryNoteRepository(
            initialNotes = listOf(
                NoteEntity(
                    id = 1L,
                    title = "Sketch Heavy",
                    body = "Diagram notes",
                    inkStrokesJson = heavyInkJson,
                    updatedAt = 2_000L,
                    folder = "Design",
                    isPinned = false,
                    paperTemplate = PaperTemplate.BLANK.name,
                    isPaged = true
                ),
                NoteEntity(
                    id = 2L,
                    title = "Pinned Spec",
                    body = "Architecture spec",
                    inkStrokesJson = heavyInkJson,
                    updatedAt = 1_500L,
                    folder = "Engineering",
                    isPinned = true,
                    paperTemplate = PaperTemplate.DARK.name,
                    isPaged = false
                )
            )
        )

        val summaries = repo.getAllNoteSummariesSnapshot()
        assertEquals(2, summaries.size)

        // Verify ordering (pinned first) and full field accuracy
        assertEquals(
            NoteSummary(
                id = 2L,
                title = "Pinned Spec",
                body = "Architecture spec",
                updatedAt = 1_500L,
                folder = "Engineering",
                isPinned = true,
                paperTemplate = PaperTemplate.DARK.name,
                isPaged = false
            ),
            summaries[0]
        )
        assertEquals(
            NoteSummary(
                id = 1L,
                title = "Sketch Heavy",
                body = "Diagram notes",
                updatedAt = 2_000L,
                folder = "Design",
                isPinned = false,
                paperTemplate = PaperTemplate.BLANK.name,
                isPaged = true
            ),
            summaries[1]
        )

        // Verify NoteSummary projection omits inkStrokesJson
        val declaredFieldNames = NoteSummary::class.java.declaredFields.map { it.name }.toSet()
        assertFalse(
            "NoteSummary must not carry heavy inkStrokesJson payload",
            declaredFieldNames.contains("inkStrokesJson")
        )
    }

    @Test
    fun getAttachmentsForNote_filtersByNoteId_ordersByCreatedAtDesc_andReturnsEmptyForUnknownNote() = runTest {
        val repo = InMemoryNoteRepository()
        val noteA = repo.insertNote(NoteEntity(title = "Note A", updatedAt = 1_000L))
        val noteB = repo.insertNote(NoteEntity(title = "Note B", updatedAt = 2_000L))

        val attA1 = repo.insertAttachment(
            AttachmentEntity(
                noteId = noteA,
                type = AttachmentType.IMAGE.name,
                uriOrUrl = "content://img/a1",
                label = "Oldest A",
                createdAt = 1_000L
            )
        )
        val attA3 = repo.insertAttachment(
            AttachmentEntity(
                noteId = noteA,
                type = AttachmentType.LINK.name,
                uriOrUrl = "https://example.com/newest",
                label = "Newest A",
                createdAt = 3_000L
            )
        )
        val attA2 = repo.insertAttachment(
            AttachmentEntity(
                noteId = noteA,
                type = AttachmentType.AUDIO.name,
                uriOrUrl = "content://audio/a2",
                label = "Middle A",
                createdAt = 2_000L
            )
        )
        val attB1 = repo.insertAttachment(
            AttachmentEntity(
                noteId = noteB,
                type = AttachmentType.VIDEO.name,
                uriOrUrl = "content://video/b1",
                label = "Only B",
                createdAt = 9_999L
            )
        )

        val noteAAttachments = repo.getAttachmentsForNote(noteA)
        assertEquals(listOf(attA3, attA2, attA1), noteAAttachments.map { it.id })
        assertTrue(noteAAttachments.all { it.noteId == noteA })

        val noteBAttachments = repo.getAttachmentsForNote(noteB)
        assertEquals(listOf(attB1), noteBAttachments.map { it.id })
        assertTrue(noteBAttachments.all { it.noteId == noteB })

        val unknownAttachments = repo.getAttachmentsForNote(999_999L)
        assertTrue(unknownAttachments.isEmpty())
    }

    @Test
    fun restoreSnapshot_keepsNewMemoAndRejectsOwnershipChangesAtomically() = runTest {
        val note = NoteEntity(id = 1, title = "Local")
        val memo = AttachmentEntity(10, 1, "AUDIO", "content://memo", "Memo")
        val repo = InMemoryNoteRepository(listOf(note), listOf(memo))
        val restored = note.copy(title = "Restored")
        repo.restoreSnapshot(listOf(restored), emptyList())
        assertEquals(listOf(memo), repo.getAllAttachmentsSnapshot())

        val error = runCatching {
            repo.restoreSnapshot(
                listOf(note, NoteEntity(id = 2)),
                listOf(memo.copy(id = 11), memo.copy(noteId = 2))
            )
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals(listOf(restored), repo.getAllNotesSnapshot())
        assertEquals(listOf(memo), repo.getAllAttachmentsSnapshot())
    }

    @Test
    fun restoreSnapshot_atomicSuccess_restoresAllRecordsAndAdvancesAutoGeneratedIdsWithoutCollision() = runTest {
        val repo = InMemoryNoteRepository()

        val restoredNotes = listOf(
            NoteEntity(
                id = 10L,
                title = "Restored Ten",
                body = "First restored",
                updatedAt = 2_000L,
                isPinned = false
            ),
            NoteEntity(
                id = 25L,
                title = "Restored TwentyFive",
                body = "Second restored",
                updatedAt = 3_000L,
                isPinned = true
            )
        )
        val restoredAttachments = listOf(
            AttachmentEntity(
                id = 100L,
                noteId = 10L,
                type = AttachmentType.IMAGE.name,
                uriOrUrl = "content://restored/100",
                label = "Img 100",
                createdAt = 1_500L
            ),
            AttachmentEntity(
                id = 250L,
                noteId = 25L,
                type = AttachmentType.LINK.name,
                uriOrUrl = "https://example.com/250",
                label = "Link 250",
                createdAt = 2_500L
            )
        )

        repo.restoreSnapshot(restoredNotes, restoredAttachments)

        assertEquals(listOf(25L, 10L), repo.getAllNotesSnapshot().map { it.id })
        assertEquals(listOf(25L, 10L), repo.getAllNoteSummariesSnapshot().map { it.id })
        assertEquals(listOf(100L), repo.getAttachmentsForNote(10L).map { it.id })
        assertEquals(listOf(250L), repo.getAttachmentsForNote(25L).map { it.id })

        // Subsequent auto-generated IDs must exceed restored high-water marks without collision
        val nextNoteId = repo.insertNote(NoteEntity(id = 0L, title = "Post-Restore Note", updatedAt = 4_000L))
        assertTrue("Expected nextNoteId ($nextNoteId) > 25", nextNoteId > 25L)

        val nextAttachmentId = repo.insertAttachment(
            AttachmentEntity(
                id = 0L,
                noteId = nextNoteId,
                type = AttachmentType.TEXT_BOX.name,
                uriOrUrl = "Post-restore note text",
                label = "Text",
                createdAt = 4_500L
            )
        )
        assertTrue("Expected nextAttachmentId ($nextAttachmentId) > 250", nextAttachmentId > 250L)

        assertEquals(3, repo.getAllNotesSnapshot().size)
        assertEquals(3, repo.getAllAttachmentsSnapshot().size)
        assertNotNull(repo.getNoteById(10L))
        assertNotNull(repo.getNoteById(25L))
        assertNotNull(repo.getNoteById(nextNoteId))
    }

    @Test
    fun restoreSnapshot_atomicRollbackOnBadForeignKey_throwsAndLeavesExistingStateUnchanged() = runTest {
        val existingNote = NoteEntity(
            id = 1L,
            title = "Existing Seed Note",
            body = "Must survive rollback",
            updatedAt = 1_000L,
            isPinned = true
        )
        val existingAttachment = AttachmentEntity(
            id = 1L,
            noteId = 1L,
            type = AttachmentType.IMAGE.name,
            uriOrUrl = "content://seed/1",
            label = "Seed Img",
            createdAt = 1_100L
        )
        val repo = InMemoryNoteRepository(
            initialNotes = listOf(existingNote),
            initialAttachments = listOf(existingAttachment)
        )

        val beforeNotes = repo.getAllNotesSnapshot()
        val beforeSummaries = repo.getAllNoteSummariesSnapshot()
        val beforeAttachments = repo.getAllAttachmentsSnapshot()

        val candidateNotes = listOf(
            NoteEntity(id = 50L, title = "Transient Note 50", updatedAt = 5_000L),
            NoteEntity(id = 51L, title = "Transient Note 51", updatedAt = 6_000L)
        )
        val candidateAttachments = listOf(
            AttachmentEntity(
                id = 500L,
                noteId = 50L,
                type = AttachmentType.LINK.name,
                uriOrUrl = "https://example.com/valid-before-bad",
                label = "Valid In Batch",
                createdAt = 5_500L
            ),
            AttachmentEntity(
                id = 501L,
                noteId = 9_999L, // Non-existent foreign key
                type = AttachmentType.IMAGE.name,
                uriOrUrl = "content://bad/fk",
                label = "Orphan Attachment",
                createdAt = 5_600L
            )
        )

        try {
            repo.restoreSnapshot(candidateNotes, candidateAttachments)
            fail("Expected IllegalArgumentException on bad foreign key during restoreSnapshot")
        } catch (expected: IllegalArgumentException) {
            assertTrue(
                "Error message should reference missing noteId 9999",
                expected.message?.contains("9999") == true
            )
        }

        // Zero partial mutation: notes, summaries, and attachments must remain 100% identical
        assertEquals(beforeNotes, repo.getAllNotesSnapshot())
        assertEquals(beforeSummaries, repo.getAllNoteSummariesSnapshot())
        assertEquals(beforeAttachments, repo.getAllAttachmentsSnapshot())
        assertEquals(beforeSummaries, repo.observeNoteSummaries().first())
        assertNull(repo.getNoteById(50L))
        assertNull(repo.getNoteById(51L))
        assertTrue(repo.getAttachmentsForNote(50L).isEmpty())

        // Rolled-back batch must not have advanced the auto-generated ID sequence
        val subsequentId = repo.insertNote(NoteEntity(id = 0L, title = "After Rollback", updatedAt = 7_000L))
        assertEquals(2L, subsequentId)
    }

    @Test
    fun noteDaoContract_hasExpectedSummaryAttachmentMethodsAndTransactionAnnotationOnRestoreSnapshotAtomic() {
        val daoClass = NoteDao::class.java
        val methodsByName = daoClass.declaredMethods.groupBy { it.name }

        val observeSummaries = methodsByName["observeNoteSummaries"]?.singleOrNull()
        assertNotNull("NoteDao.observeNoteSummaries must exist", observeSummaries)
        assertEquals(0, observeSummaries!!.parameterCount)
        assertEquals(Flow::class.java, observeSummaries.returnType)

        val summariesSnapshot = methodsByName["getAllNoteSummariesSnapshot"]?.singleOrNull()
        assertNotNull("NoteDao.getAllNoteSummariesSnapshot must exist", summariesSnapshot)
        assertEquals(listOf(Continuation::class.java), summariesSnapshot!!.parameterTypes.toList())

        val attachmentsForNote = methodsByName["getAttachmentsForNote"]?.singleOrNull()
        assertNotNull("NoteDao.getAttachmentsForNote must exist", attachmentsForNote)
        assertEquals(
            listOf(Long::class.javaPrimitiveType, Continuation::class.java),
            attachmentsForNote!!.parameterTypes.toList()
        )

        val restoreAtomic = methodsByName["restoreSnapshotAtomic"]?.singleOrNull()
        assertNotNull("NoteDao.restoreSnapshotAtomic must exist", restoreAtomic)
        assertEquals(
            listOf(List::class.java, List::class.java, Continuation::class.java),
            restoreAtomic!!.parameterTypes.toList()
        )

        // Room's @Transaction has CLASS (BINARY) retention, so verify it directly from compiled class bytecode
        val annotationDescriptors = readMethodAnnotationDescriptors(daoClass, "restoreSnapshotAtomic")
        assertTrue(
            "Expected @androidx.room.Transaction on NoteDao.restoreSnapshotAtomic, found: $annotationDescriptors",
            annotationDescriptors.contains("Landroidx/room/Transaction;")
        )
    }

    @Test
    fun deleteNote_cascadesAttachmentRemovalAndUpdatesSummaryStream() = runTest {
        val repo = InMemoryNoteRepository()
        val noteId = repo.insertNote(NoteEntity(title = "To Delete", updatedAt = 1_000L))
        repo.insertAttachment(
            AttachmentEntity(
                noteId = noteId,
                type = AttachmentType.IMAGE.name,
                uriOrUrl = "content://img/cascade",
                label = "Cascade Img",
                createdAt = 1_500L
            )
        )

        assertEquals(1, repo.getAllNoteSummariesSnapshot().size)
        assertEquals(1, repo.getAttachmentsForNote(noteId).size)

        repo.deleteNote(requireNotNull(repo.getNoteById(noteId)))

        assertTrue(repo.getAllNoteSummariesSnapshot().isEmpty())
        assertTrue(repo.observeNoteSummaries().first().isEmpty())
        assertTrue(repo.getAttachmentsForNote(noteId).isEmpty())
        assertTrue(repo.getAllAttachmentsSnapshot().isEmpty())
    }

    private fun readMethodAnnotationDescriptors(
        clazz: Class<*>,
        targetMethodName: String
    ): Set<String> {
        val resourcePath = clazz.name.replace('.', '/') + ".class"
        val classBytes = clazz.classLoader?.getResourceAsStream(resourcePath)?.use { it.readBytes() }
            ?: error("Unable to load bytecode for ${clazz.name} at $resourcePath")

        val input = DataInputStream(ByteArrayInputStream(classBytes))
        val magic = input.readInt()
        assertEquals("Valid JVM classfile magic", 0xCAFEBABE.toInt(), magic)
        input.readUnsignedShort() // minor_version
        input.readUnsignedShort() // major_version

        val constantPoolCount = input.readUnsignedShort()
        val utf8Pool = arrayOfNulls<String>(constantPoolCount)
        var index = 1
        while (index < constantPoolCount) {
            when (val tag = input.readUnsignedByte()) {
                1 -> {
                    val length = input.readUnsignedShort()
                    val bytes = ByteArray(length)
                    input.readFully(bytes)
                    utf8Pool[index] = String(bytes, Charsets.UTF_8)
                }
                3, 4, 9, 10, 11, 12, 17, 18 -> input.skipBytesFully(4)
                5, 6 -> {
                    input.skipBytesFully(8)
                    index++
                }
                7, 8, 16, 19, 20 -> input.skipBytesFully(2)
                15 -> input.skipBytesFully(3)
                else -> error("Unsupported constant pool tag: $tag")
            }
            index++
        }

        input.skipBytesFully(6) // access_flags, this_class, super_class
        val interfacesCount = input.readUnsignedShort()
        input.skipBytesFully(interfacesCount * 2)

        val fieldsCount = input.readUnsignedShort()
        repeat(fieldsCount) {
            input.skipBytesFully(6)
            val attrCount = input.readUnsignedShort()
            repeat(attrCount) {
                input.readUnsignedShort()
                val attrLen = input.readInt()
                input.skipBytesFully(attrLen)
            }
        }

        val descriptors = mutableSetOf<String>()
        val methodsCount = input.readUnsignedShort()
        repeat(methodsCount) {
            input.readUnsignedShort() // access_flags
            val nameIndex = input.readUnsignedShort()
            input.readUnsignedShort() // descriptor_index
            val methodName = utf8Pool[nameIndex]
            val attrCount = input.readUnsignedShort()
            repeat(attrCount) {
                val attrNameIndex = input.readUnsignedShort()
                val attrLen = input.readInt()
                val attrName = utf8Pool[attrNameIndex]
                if (methodName == targetMethodName &&
                    (attrName == "RuntimeInvisibleAnnotations" || attrName == "RuntimeVisibleAnnotations")
                ) {
                    val attrBytes = ByteArray(attrLen)
                    input.readFully(attrBytes)
                    val attrInput = DataInputStream(ByteArrayInputStream(attrBytes))
                    val numAnnotations = attrInput.readUnsignedShort()
                    repeat(numAnnotations) {
                        val typeIndex = attrInput.readUnsignedShort()
                        utf8Pool[typeIndex]?.let { descriptors.add(it) }
                        val numPairs = attrInput.readUnsignedShort()
                        repeat(numPairs) {
                            attrInput.readUnsignedShort()
                            skipElementValue(attrInput)
                        }
                    }
                } else {
                    input.skipBytesFully(attrLen)
                }
            }
        }
        return descriptors
    }

    private fun skipElementValue(input: DataInputStream) {
        when (val tag = input.readUnsignedByte().toChar()) {
            'B', 'C', 'D', 'F', 'I', 'J', 'S', 'Z', 's', 'c' -> input.skipBytesFully(2)
            'e' -> input.skipBytesFully(4)
            '@' -> {
                input.readUnsignedShort()
                val numPairs = input.readUnsignedShort()
                repeat(numPairs) {
                    input.readUnsignedShort()
                    skipElementValue(input)
                }
            }
            '[' -> {
                val numValues = input.readUnsignedShort()
                repeat(numValues) { skipElementValue(input) }
            }
            else -> error("Unsupported annotation element_value tag: $tag")
        }
    }

    private fun DataInputStream.skipBytesFully(count: Int) {
        var remaining = count
        while (remaining > 0) {
            val skipped = skipBytes(remaining)
            if (skipped <= 0) error("Unexpected EOF while skipping $remaining bytes")
            remaining -= skipped
        }
    }
}
