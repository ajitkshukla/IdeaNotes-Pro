package com.ideanotes.pro

import com.ideanotes.pro.ai.AiAssistantService
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.ink.HandwritingRecognitionService
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.pdf.PdfAnnotationStore
import com.ideanotes.pro.pdf.PdfDocumentAnnotations
import com.ideanotes.pro.pdf.PdfNormPoint
import com.ideanotes.pro.pdf.PdfPageBookmark
import com.ideanotes.pro.pdf.PdfPageStroke
import com.ideanotes.pro.pdf.PdfStickyNote
import com.ideanotes.pro.ui.NotesCoordinator
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class V320PdfAnnotatorIntegrationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class FakeRecognizer : HandwritingRecognitionService {
        override val languageTag: String = "en-US"
        override suspend fun ensureModelDownloaded(): Result<Unit> = Result.success(Unit)
        override suspend fun recognize(strokes: List<InkStroke>): Result<String> = Result.success("ok")
    }

    private class FakeAi : AiAssistantService {
        override suspend fun askAboutNote(
            noteTitle: String,
            noteBody: String,
            userPrompt: String
        ): Result<String> = Result.success("ok")
    }

    private fun sampleMultiPageAnnotations(): PdfDocumentAnnotations {
        val penStroke = PdfPageStroke(
            id = "pen-0",
            pageIndex = 0,
            points = listOf(PdfNormPoint(0.1f, 0.2f, 0.4f), PdfNormPoint(0.3f, 0.4f, 0.8f)),
            colorArgb = 0xFF111111L,
            widthNorm = 0.004f,
            isHighlighter = false,
            isShape = false,
            shapeType = ""
        )
        val highlighterStroke = PdfPageStroke(
            id = "hl-0",
            pageIndex = 0,
            points = listOf(PdfNormPoint(0.2f, 0.5f, 0.5f), PdfNormPoint(0.8f, 0.5f, 0.5f)),
            colorArgb = 0x66FFEB3BL,
            widthNorm = 0.022f,
            isHighlighter = true,
            isShape = false,
            shapeType = ""
        )
        val lineStroke = PdfPageStroke(
            id = "line-205",
            pageIndex = 205,
            points = listOf(PdfNormPoint(0.1f, 0.1f, 0.5f), PdfNormPoint(0.9f, 0.9f, 0.5f)),
            colorArgb = 0xFFE53935L,
            widthNorm = 0.005f,
            isHighlighter = false,
            isShape = true,
            shapeType = "LINE"
        )
        val rectStroke = PdfPageStroke(
            id = "rect-412",
            pageIndex = 412,
            points = listOf(PdfNormPoint(0.15f, 0.25f, 0.5f), PdfNormPoint(0.65f, 0.75f, 0.5f)),
            colorArgb = 0xFF1E88E5L,
            widthNorm = 0.006f,
            isHighlighter = false,
            isShape = true,
            shapeType = "RECT"
        )
        val sticky0 = PdfStickyNote(
            id = "sn-0",
            pageIndex = 0,
            nx = 0.4f,
            ny = 0.6f,
            text = "Executive summary note",
            colorArgb = 0xFFFFF59DL
        )
        val sticky412 = PdfStickyNote(
            id = "sn-412",
            pageIndex = 412,
            nx = 0.75f,
            ny = 0.2f,
            text = "Key formula on p.413",
            colorArgb = 0xFFCCFF90L
        )
        val bookmarks = listOf(
            PdfPageBookmark(pageIndex = 0, label = "Cover", createdAt = 1700000000000L),
            PdfPageBookmark(pageIndex = 412, label = "Chapter 14", createdAt = 1700000050000L)
        )
        return PdfDocumentAnnotations(
            version = 1,
            lastOpenedPage = 412,
            strokesByPage = mapOf(
                0 to listOf(penStroke, highlighterStroke),
                205 to listOf(lineStroke),
                412 to listOf(rectStroke)
            ),
            stickyNotesByPage = mapOf(
                0 to listOf(sticky0),
                412 to listOf(sticky412)
            ),
            bookmarks = bookmarks
        )
    }

    // -------------------------------------------------------------------------
    // PdfAnnotationStore tests
    // -------------------------------------------------------------------------

    @Test
    fun editorExcludesAliasesUntilFinalSaveIsQueued() = kotlinx.coroutines.runBlocking {
        val pdf = tempFolder.newFile("session.pdf")
        val alias = File(pdf.parentFile, "./session.pdf")
        val document = sampleMultiPageAnnotations()
        val owner = checkNotNull(PdfAnnotationStore.tryOpenEditor(pdf))
        owner.use {
            assertNull(PdfAnnotationStore.tryOpenEditor(alias))
            checkNotNull(PdfAnnotationStore.tryOpenEditor(tempFolder.newFile("other.pdf"))).close()
            PdfAnnotationStore.enqueue { PdfAnnotationStore.saveAtomic(pdf, document) }
        }
        checkNotNull(PdfAnnotationStore.tryOpenEditor(alias)).use {
            owner.close() // A stale close must not release the successor.
            assertNull(PdfAnnotationStore.tryOpenEditor(pdf))
            assertEquals(document, PdfAnnotationStore.enqueue { PdfAnnotationStore.load(alias) }.await())
        }
    }

    @Test
    fun editorCanReopenAfterFailedLoadWithoutReplacingSidecar() {
        val pdf = tempFolder.newFile("broken.pdf")
        val sidecar = PdfAnnotationStore.sidecarFileForPdf(pdf)
        sidecar.writeText("invalid")
        val owner = checkNotNull(PdfAnnotationStore.tryOpenEditor(pdf))
        assertTrue(runCatching { owner.use { PdfAnnotationStore.load(pdf) } }.isFailure)
        checkNotNull(PdfAnnotationStore.tryOpenEditor(pdf)).close()
        assertEquals("invalid", sidecar.readText())
    }

    @Test
    fun pdfAnnotationStore_encodeDecodeJson_roundTripsMultiPageStrokesNotesBookmarksAndLastPage() {
        val original = sampleMultiPageAnnotations()
        val encoded = PdfAnnotationStore.encodeJson(original)
        val decoded = PdfAnnotationStore.decodeJson(encoded)

        assertEquals(1, decoded.version)
        assertEquals(412, decoded.lastOpenedPage)
        assertEquals(original.strokesByPage, decoded.strokesByPage)
        assertEquals(original.stickyNotesByPage, decoded.stickyNotesByPage)
        assertEquals(original.bookmarks, decoded.bookmarks)
    }

    @Test
    fun pdfAnnotationStore_decodeJson_defensivelyHandlesEmptyAndMalformedPayloads() {
        assertEquals(PdfDocumentAnnotations(), PdfAnnotationStore.decodeJson(""))
        assertEquals(PdfDocumentAnnotations(), PdfAnnotationStore.decodeJson("   \n\t  "))
        assertEquals(PdfDocumentAnnotations(), PdfAnnotationStore.decodeJson("{not-valid-json"))
        assertEquals(PdfDocumentAnnotations(), PdfAnnotationStore.decodeJson("[1, 2, 3]"))

        // Partially malformed payload skips bad entries without throwing and clamps negative page
        val partialJson = """
            {
              "version": 1,
              "lastOpenedPage": -9,
              "strokesByPage": {
                "badKey": [{"id": "x"}],
                "5": [
                  {"id": "", "points": []},
                  {"id": "valid-stroke", "pageIndex": 5, "colorArgb": 4278190080, "widthNorm": 0.005, "points": [{"nx": 0.1, "ny": 0.2}, {"nx": "bad"}]}
                ]
              },
              "stickyNotesByPage": {
                "5": [
                  {"id": "missing-coords"},
                  {"id": "valid-note", "pageIndex": 5, "nx": 0.5, "ny": 0.5, "text": "ok"}
                ]
              },
              "bookmarks": [
                {"pageIndex": -1, "label": "invalid"},
                {"pageIndex": 12, "label": "valid"}
              ]
            }
        """.trimIndent()

        val decoded = PdfAnnotationStore.decodeJson(partialJson)
        assertEquals(0, decoded.lastOpenedPage)
        assertEquals(1, decoded.strokesByPage[5]?.size)
        assertEquals("valid-stroke", decoded.strokesByPage[5]?.single()?.id)
        assertEquals(1, decoded.strokesByPage[5]?.single()?.points?.size)
        assertEquals(1, decoded.stickyNotesByPage[5]?.size)
        assertEquals("valid-note", decoded.stickyNotesByPage[5]?.single()?.id)
        assertEquals(1, decoded.bookmarks.size)
        assertEquals(12, decoded.bookmarks.single().pageIndex)
    }

    @Test
    fun editableLoadRejectsDamagedSidecarsWithoutChangingBytes() {
        val pdf = tempFolder.newFile("damaged.pdf")
        val sidecar = PdfAnnotationStore.sidecarFileForPdf(pdf)
        val valid = PdfAnnotationStore.encodeJson(sampleMultiPageAnnotations())
        for (raw in listOf("", "{", "{}", valid + "junk", valid.replace("pen-0", ""))) {
            sidecar.writeText(raw)
            assertTrue(runCatching { PdfAnnotationStore.load(pdf) }.isFailure)
            assertEquals(raw, sidecar.readText())
        }
    }

    @Test
    fun editableLoadRejectsCoercedFieldsEvenWhenAllEntryCountsMatch() {
        val pdf = tempFolder.newFile("coercion.pdf")
        val sidecar = PdfAnnotationStore.sidecarFileForPdf(pdf)
        val valid = PdfAnnotationStore.encodeJson(sampleMultiPageAnnotations())
        val corruptions = listOf<(org.json.JSONObject) -> Unit>(
            { it.put("version", 1.5) },
            { it.getJSONArray("bookmarks").getJSONObject(0).put("label", org.json.JSONObject()) },
            { it.getJSONArray("bookmarks").getJSONObject(0).put("label", org.json.JSONObject.NULL) },
            { it.getJSONArray("bookmarks").getJSONObject(0).remove("label") },
            { it.getJSONObject("strokesByPage").getJSONArray("0").getJSONObject(0).put("colorArgb", "red") },
            { it.getJSONObject("stickyNotesByPage").getJSONArray("0").getJSONObject(0).put("widthNorm", 5) }
        )
        for (corrupt in corruptions) {
            val raw = org.json.JSONObject(valid).also(corrupt).toString()
            sidecar.writeText(raw)
            assertTrue(runCatching { PdfAnnotationStore.load(pdf) }.isFailure)
            assertEquals(raw, sidecar.readText())
        }
    }

    @Test
    fun queuedReopenWaitsForDelayedWriteAndFinalSnapshot() = kotlinx.coroutines.runBlocking {
        val pdf = tempFolder.newFile("delayed.pdf")
        val old = sampleMultiPageAnnotations()
        val latest = old.copy(lastOpenedPage = 77)
        val release = java.util.concurrent.CountDownLatch(1)
        val delayed = PdfAnnotationStore.enqueue {
            check(release.await(5, java.util.concurrent.TimeUnit.SECONDS))
            PdfAnnotationStore.saveAtomic(pdf, old)
        }
        val close = PdfAnnotationStore.enqueue { PdfAnnotationStore.saveAtomic(pdf, latest) }
        val reopen = PdfAnnotationStore.enqueue { PdfAnnotationStore.load(pdf) }
        release.countDown()
        delayed.await()
        close.await()
        assertEquals(latest, reopen.await())
        assertEquals(latest, PdfAnnotationStore.load(pdf))
    }

    @Test
    fun failedEncodingKeepsLastGoodSnapshotAndCleansTemporaryFile() {
        val pdf = tempFolder.newFile("failed.pdf")
        val old = sampleMultiPageAnnotations()
        PdfAnnotationStore.saveAtomic(pdf, old)
        val bad = old.copy(strokesByPage = mapOf(
            0 to listOf(old.strokesByPage.getValue(0).first().copy(widthNorm = Float.NaN))
        ))
        assertTrue(runCatching { PdfAnnotationStore.saveAtomic(pdf, bad) }.isFailure)
        assertEquals(old, PdfAnnotationStore.load(pdf))
        assertTrue(tempFolder.root.listFiles()!!.none { it.extension == "tmp" })
    }

    @Test
    fun pdfAnnotationStore_saveAtomicAndLoad_persistsWithoutLeavingTmpArtifact() {
        val dir = tempFolder.newFolder("pdf_store_test")
        val pdfFile = File(dir, "textbook_520p.pdf").apply { writeText("%PDF-1.4") }

        // Loading before any sidecar exists returns empty defaults
        assertEquals(PdfDocumentAnnotations(), PdfAnnotationStore.load(pdfFile))

        val original = sampleMultiPageAnnotations()
        PdfAnnotationStore.saveAtomic(pdfFile, original)

        val sidecar = PdfAnnotationStore.sidecarFileForPdf(pdfFile)
        assertTrue("Expected sidecar file to exist", sidecar.exists())
        val tmpFiles = dir.listFiles { _, name -> name.endsWith(".tmp") } ?: emptyArray()
        assertEquals("Expected zero .tmp files left behind", 0, tmpFiles.size)

        val loaded = PdfAnnotationStore.load(pdfFile)
        assertEquals(original, loaded)

        // Overwrite existing sidecar cleanly
        val updated = original.copy(lastOpenedPage = 499)
        PdfAnnotationStore.saveAtomic(pdfFile, updated)
        val tmpFilesAfterOverwrite = dir.listFiles { _, name -> name.endsWith(".tmp") } ?: emptyArray()
        assertEquals(0, tmpFilesAfterOverwrite.size)
        assertEquals(499, PdfAnnotationStore.load(pdfFile).lastOpenedPage)
    }

    // -------------------------------------------------------------------------
    // NotesCoordinator PDF lifecycle integration tests
    // -------------------------------------------------------------------------

    @Test
    fun notesCoordinator_importOpenCloseSwitchAndDeletePdfAttachmentLifecycle() = runTest {
        val repo = InMemoryNoteRepository()
        val coordinator = NotesCoordinator(repo, FakeRecognizer(), FakeAi())

        // Without an active note, importPdfDocument is a safe no-op
        coordinator.importPdfDocument("file:///tmp/orphan.pdf", "orphan.pdf", 10)
        assertNull(coordinator.uiState.value.activePdfAttachment)

        val note1 = coordinator.createNewNote(initialTitle = "Algorithms", initialBody = "Notes")
        val note2 = coordinator.createNewNote(initialTitle = "Systems", initialBody = "Other")
        coordinator.selectNote(note1)

        // Import a 520-page PDF into note1
        coordinator.importPdfDocument(
            localFileUri = "file:///storage/algorithms_520p.pdf",
            displayName = "algorithms_520p.pdf",
            pageCount = 520
        )

        val activePdf = coordinator.uiState.value.activePdfAttachment
        assertNotNull(activePdf)
        assertEquals(note1.id, activePdf!!.noteId)
        assertEquals(AttachmentType.PDF_DOCUMENT.name, activePdf.type)
        assertEquals("file:///storage/algorithms_520p.pdf", activePdf.uriOrUrl)
        assertEquals("algorithms_520p.pdf (520 pages)", activePdf.label)

        val storedAttachments = repo.getAttachmentsForNote(note1.id)
        assertEquals(1, storedAttachments.size)
        assertEquals(activePdf, storedAttachments.single())

        // closePdfDocument clears activePdfAttachment
        coordinator.closePdfDocument()
        assertNull(coordinator.uiState.value.activePdfAttachment)

        // openPdfDocument re-opens it
        coordinator.openPdfDocument(activePdf)
        assertEquals(activePdf, coordinator.uiState.value.activePdfAttachment)

        // Switching to note2 clears activePdfAttachment
        coordinator.selectNote(note2)
        assertNull(coordinator.uiState.value.activePdfAttachment)

        // Switch back to note1, open PDF, add another attachment, delete the other attachment -> PDF stays open
        coordinator.selectNote(note1)
        coordinator.openPdfDocument(activePdf)
        coordinator.addAttachment(AttachmentType.LINK, "https://example.com", "Ref")
        val linkAttachment = repo.getAttachmentsForNote(note1.id).first { it.type == AttachmentType.LINK.name }
        coordinator.removeAttachment(linkAttachment)
        assertEquals(activePdf, coordinator.uiState.value.activePdfAttachment)

        // Deleting the active PDF attachment clears activePdfAttachment and removes it from repository
        coordinator.removeAttachment(activePdf)
        assertNull(coordinator.uiState.value.activePdfAttachment)
        assertFalse(repo.getAttachmentsForNote(note1.id).any { it.id == activePdf.id })
    }

    // -------------------------------------------------------------------------
    // v3.2.1: Inline text box persistence & legacy v3.2.0 backwards compatibility
    // -------------------------------------------------------------------------

    @Test
    fun pdfAnnotationStore_roundTripsInlineTextBoxFieldsAndDecodesLegacyV320StickyNotes() {
        val inlineBoxNote = PdfStickyNote(
            id = "inline-box-1",
            pageIndex = 3,
            nx = 0.22f,
            ny = 0.35f,
            text = "Margin annotation box",
            colorArgb = 0xFFE3F2FDL,
            isInlineBox = true,
            widthNorm = 0.36f,
            fontSizeSp = 15.5f
        )
        val annotations = PdfDocumentAnnotations(
            version = 1,
            lastOpenedPage = 3,
            stickyNotesByPage = mapOf(3 to listOf(inlineBoxNote))
        )

        val encoded = PdfAnnotationStore.encodeJson(annotations)
        val decoded = PdfAnnotationStore.decodeJson(encoded)
        val restored = decoded.stickyNotesByPage[3]?.single()

        assertNotNull(restored)
        assertEquals(inlineBoxNote, restored)
        assertTrue(restored!!.isInlineBox)
        assertEquals(0.36f, restored.widthNorm, 1e-5f)
        assertEquals(15.5f, restored.fontSizeSp, 1e-5f)

        // Legacy v3.2.0 JSON object omitting isInlineBox, widthNorm, and fontSizeSp
        val legacyV320Json = """
            {
              "version": 1,
              "lastOpenedPage": 9,
              "strokesByPage": {},
              "stickyNotesByPage": {
                "9": [
                  {
                    "id": "legacy-sn-9",
                    "pageIndex": 9,
                    "nx": 0.45,
                    "ny": 0.62,
                    "text": "Legacy v3.2.0 sticky note",
                    "colorArgb": 4294964637
                  }
                ]
              },
              "bookmarks": []
            }
        """.trimIndent()

        val legacyDecoded = PdfAnnotationStore.decodeJson(legacyV320Json)
        val legacyPdf = tempFolder.newFile("legacy.pdf")
        PdfAnnotationStore.sidecarFileForPdf(legacyPdf).writeText(legacyV320Json)
        assertEquals(legacyDecoded, PdfAnnotationStore.load(legacyPdf))
        val legacyNote = legacyDecoded.stickyNotesByPage[9]?.single()

        assertNotNull(legacyNote)
        assertEquals("legacy-sn-9", legacyNote!!.id)
        assertEquals(9, legacyNote.pageIndex)
        assertEquals(0.45f, legacyNote.nx, 1e-5f)
        assertEquals(0.62f, legacyNote.ny, 1e-5f)
        assertEquals("Legacy v3.2.0 sticky note", legacyNote.text)
        assertFalse(legacyNote.isInlineBox)
        assertEquals(0.28f, legacyNote.widthNorm, 1e-5f)
        assertEquals(13f, legacyNote.fontSizeSp, 1e-5f)
    }
}
