package com.ideanotes.pro

import com.ideanotes.pro.ui.persistRecordedMemo
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class RecordedMemoTest {
    @Test fun teardownDuringLookupStillAttachesExactlyOnce() = runTest {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var writes = 0
        val save = launch {
            persistRecordedMemo(
                noteExists = { entered.complete(Unit); release.await(); true },
                onDeleted = { fail("unexpected deletion") }
            ) { writes++ }
        }
        entered.await()
        save.cancel()
        release.complete(Unit)
        save.join()
        assertEquals(1, writes)
    }

    @Test fun failedLookupOrInsertRetainsRecording() = runTest {
        for (failLookup in listOf(true, false)) {
            val result = persistRecordedMemo(
                noteExists = { if (failLookup) throw IOException() else true },
                onDeleted = { fail("deletion on storage failure") }
            ) { throw IOException() }
            assertFalse(result)
        }
    }

    @Test fun deletedOwnerDoesNotRedirectToSelectedNote() = runTest {
        var removed = false
        assertTrue(persistRecordedMemo({ false }, { removed = true }) { fail("unexpected attachment") })
        assertTrue(removed)
    }
}
