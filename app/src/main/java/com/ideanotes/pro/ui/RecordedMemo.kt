package com.ideanotes.pro.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

// Finish the short Room write even if the Activity finishes immediately after onStop.
// Only remove a recording when the owning note is known to have been deleted.
internal suspend fun persistRecordedMemo(
    noteExists: suspend () -> Boolean,
    onDeleted: () -> Unit,
    attach: suspend () -> Unit
): Boolean = withContext(NonCancellable) {
    try {
        if (noteExists()) attach() else onDeleted()
        true
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        false
    }
}
