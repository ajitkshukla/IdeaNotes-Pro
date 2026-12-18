package com.ideanotes.pro.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ideanotes.pro.data.AttachmentEntity
import com.ideanotes.pro.ink.InkStroke
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
internal fun MemoReplayDialog(
    viewModel: NotesViewModel, owner: Long, attachments: List<AttachmentEntity>,
    strokes: List<InkStroke>, close: () -> Unit
) {
    val dir = LocalContext.current.filesDir
    val choices by produceState<List<MemoTimeline>?>(null, owner, attachments, strokes) {
        value = null
        value = withContext(Dispatchers.IO) { memoTimelines(dir, owner, attachments, strokes) }
    }
    var selection by remember(owner) { mutableStateOf<Long?>(null) }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.safeDrawingPadding().padding(12.dp).widthIn(max = 1100.dp).fillMaxSize(),
            shape = MaterialTheme.shapes.extraLarge
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Ink replay", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = close) { Text("Close") }
                }
                val available = choices
                when {
                    available == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    available.isEmpty() -> Column(Modifier.padding(vertical = 20.dp)) {
                        Text("No linked recordings here", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))
                        Text("Start a voice memo, write on this note, then choose Stop & Save. Replay needs the original recording on this device and at least one linked stroke. Older memos still play from their audio cards.")
                    }
                    else -> {
                        val current = available.firstOrNull { it.attachment.id == selection } ?: available.first()
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            available.forEachIndexed { index, timeline ->
                                FilterChip(
                                    selected = current === timeline,
                                    onClick = { selection = timeline.attachment.id },
                                    label = {
                                        Text("${index + 1} · ${timeline.attachment.label}", Modifier.widthIn(max = 260.dp),
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                )
                            }
                        }
                        key(current.attachment.id, current.attachment.uriOrUrl) {
                            ReplayPlayer(viewModel, current, close)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.ReplayPlayer(viewModel: NotesViewModel, timeline: MemoTimeline, close: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val uri = timeline.attachment.uriOrUrl
    val state by viewModel.audioPlayback.collectAsState()
    val active = state.activeUri == uri
    val ready = active && (state.isPlaying || state.isPaused)
    val duration = if (ready) state.durationMs else 0
    var position by remember { mutableIntStateOf(0) }
    var scrub by remember { mutableStateOf<Int?>(null) }
    var pending by remember { mutableStateOf<Int?>(null) }
    val displayed = scrub ?: pending ?: position
    DisposableEffect(lifecycle, uri) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.stopReplay(uri)
                close()
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            viewModel.stopReplay(uri)
        }
    }
    fun valid(): Boolean {
        val note = viewModel.uiState.value
        return lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
            note.activeNoteId == timeline.attachment.noteId && !note.isRecordingAudio &&
            !note.isSyncingDrive && timeline.attachment in viewModel.activeAttachments.value
    }
    fun start(at: Int) {
        if (!valid() || viewModel.audioPlayback.value.activeUri == uri) return
        pending = at
        viewModel.toggleAudioPlayback(uri)
        if (viewModel.audioPlayback.value.activeUri != uri) pending = null
    }
    fun seek(at: Int) {
        if (!valid()) return
        when {
            !active -> start(at)
            !ready -> pending = at
            else -> {
                position = at.coerceIn(0, duration)
                viewModel.seekReplay(uri, position)
            }
        }
    }
    LaunchedEffect(active, ready, state.isPlaying) {
        if (!active) {
            pending = null
            scrub = null
            position = 0
        } else if (ready) {
            val target = pending
            pending = null
            if (target != null && target > 0) {
                seek(target)
                delay(100)
            }
            do {
                position = viewModel.replayPosition(uri).coerceIn(0, duration)
                if (state.isPlaying) delay(80)
            } while (state.isPlaying && state.activeUri == uri)
        }
    }
    Text("Tap a stroke to jump to its audio. Future strokes appear faint.",
        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 6.dp))
    MemoInkCanvas(timeline.strokes, displayed, ::seek, Modifier.weight(1f).fillMaxWidth())
    Slider(
        value = displayed.coerceIn(0, duration.coerceAtLeast(1)).toFloat(),
        valueRange = 0f..duration.coerceAtLeast(1).toFloat(),
        enabled = ready && duration > 0,
        onValueChange = { scrub = it.toInt() },
        onValueChangeFinished = { scrub?.let { seek(it) }; scrub = null }
    )
    Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(enabled = !active || ready, onClick = {
            if (valid()) when {
                !active -> start(0)
                state.isPaused -> viewModel.resumeReplay(uri)
                state.isPlaying -> viewModel.pauseReplay(uri)
            }
        }) {
            Text(when {
                !active -> "Play"
                state.isPaused -> "Resume"
                state.isPlaying -> "Pause"
                else -> "Loading…"
            })
        }
        Text("${memoTime(displayed)} / ${if (duration > 0) memoTime(duration) else "–:––"}")
        TextButton(enabled = ready, onClick = { seek((position - 5000).coerceAtLeast(0)) }) { Text("−5 s") }
        TextButton(enabled = ready, onClick = { seek(position.coerceAtMost(Int.MAX_VALUE - 5000) + 5000) }) { Text("+5 s") }
        Text("${timeline.strokes.size} strokes", style = MaterialTheme.typography.labelMedium)
    }
}
