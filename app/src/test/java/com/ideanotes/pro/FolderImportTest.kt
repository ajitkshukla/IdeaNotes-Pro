package com.ideanotes.pro

import com.ideanotes.pro.ui.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FolderImportTest {
    private val note = FolderFile("Ideas", "Next", "Version 1")
    private val scan = FolderScan(listOf(note), 0)
    private val plan = FolderPlan(listOf(note), emptyList(), 0)

    @Test fun previewDoesNotWriteAndOldConfirmationCannotCommitANewPreview() = runTest {
        var writes = 0
        val importer = FolderImport(this, { plan }) { files, expected, copies ->
            assertEquals(scan.files, files)
            assertEquals(plan, expected)
            assertFalse(copies)
            writes++
            writes
        }
        importer.start { scan }
        runCurrent()
        val previous = importer.state.value as FolderImportState.Review
        importer.dismiss()
        importer.start { scan }
        runCurrent()
        importer.confirm(previous, true)
        runCurrent()
        assertEquals(0, writes)
        val active = importer.state.value as FolderImportState.Review
        importer.confirm(active, false)
        importer.confirm(active, true)
        importer.dismiss()
        assertSame(FolderImportState.Saving, importer.state.value)
        runCurrent()
        assertEquals(1, writes)
        assertEquals("Import complete", (importer.state.value as FolderImportState.Message).title)
    }

    @Test fun conflictOnlyRequiresExplicitOptInAndFailureDoesNotReportSuccess() = runTest {
        var invoked = false
        val conflicts = FolderPlan(emptyList(), listOf(note.copy(title = "Next (import 2)")), 0)
        val importer = FolderImport(this, { conflicts }) { _, _, include ->
            assertTrue(include)
            invoked = true
            error("Stale snapshot")
        }
        importer.start { scan }
        runCurrent()
        val review = importer.state.value as FolderImportState.Review
        importer.confirm(review, false)
        runCurrent()
        assertFalse(invoked)
        importer.confirm(review, true)
        runCurrent()
        assertTrue(invoked)
        assertEquals("Import stopped", (importer.state.value as FolderImportState.Message).title)
    }

    @Test fun cancellationAndProviderFailureNeverWriteOrLeakProviderMessages() = runTest {
        val pending = CompletableDeferred<FolderScan>()
        val importer = FolderImport(this, { error("unexpected preview") }) { _, _, _ -> error("unexpected insert") }
        importer.start { pending.await() }
        runCurrent()
        importer.dismiss()
        pending.complete(scan)
        runCurrent()
        assertNull(importer.state.value)
        importer.start { throw SecurityException("private metadata") }
        runCurrent()
        val result = importer.state.value as FolderImportState.Message
        assertFalse(result.text.contains("metadata"))
        assertEquals("Could not preview folder", result.title)
    }
}
