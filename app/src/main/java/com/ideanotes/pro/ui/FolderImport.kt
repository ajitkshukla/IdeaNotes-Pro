package com.ideanotes.pro.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal sealed interface FolderImportState {
    class Reading : FolderImportState
    class Review(val scan: FolderScan, val plan: FolderPlan) : FolderImportState
    object Saving : FolderImportState
    class Message(val title: String, val text: String) : FolderImportState
}

// Owned by the ViewModel on the main thread. File contents never enter a saved-state Bundle.
internal class FolderImport(
    private val scope: CoroutineScope,
    private val preview: suspend (List<FolderFile>) -> FolderPlan,
    private val insert: suspend (List<FolderFile>, FolderPlan, Boolean) -> Int
) {
    private val current = MutableStateFlow<FolderImportState?>(null)
    val state = current.asStateFlow()
    private var reading: Job? = null

    fun dismiss() {
        if (current.value === FolderImportState.Saving) return
        current.value = null
        reading?.cancel()
        reading = null
    }

    fun start(scan: suspend () -> FolderScan) {
        if (current.value != null) return
        val ticket = FolderImportState.Reading()
        current.value = ticket
        reading = scope.launch {
            try {
                val result = scan()
                ensureActive()
                val next = if (result.files.isEmpty()) {
                    FolderImportState.Message("No readable notes",
                        "Choose a folder with UTF-8 .md, .markdown or .txt files. Skipped ${result.skipped} entries.")
                } else FolderImportState.Review(result, preview(result.files))
                ensureActive()
                current.compareAndSet(ticket, next)
            } catch (cancelled: CancellationException) {
                current.compareAndSet(ticket, null)
                throw cancelled
            } catch (failure: Exception) {
                current.compareAndSet(ticket, FolderImportState.Message("Could not preview folder",
                    (failure as? TextImportError)?.feedback
                        ?: "No files were imported. Check folder access and save any pending edits before retrying."))
            }
        }
    }

    fun confirm(review: FolderImportState.Review, copies: Boolean) {
        if (review.plan.additions.isEmpty() && (!copies || review.plan.copies.isEmpty())) return
        if (!current.compareAndSet(review, FolderImportState.Saving)) return
        scope.launch {
            current.value = try {
                val count = insert(review.scan.files, review.plan, copies)
                FolderImportState.Message("Import complete",
                    "Added $count ${if (count == 1) "note" else "notes"}. Open All in the sidebar and clear any search or tag filters to see them.")
            } catch (cancelled: CancellationException) {
                current.value = null
                throw cancelled
            } catch (_: Exception) {
                FolderImportState.Message("Import stopped",
                    "The library may have changed, or saving was unavailable. Finish any recording or transfer and preview the folder again.")
            }
        }
    }
}
