package com.ideanotes.pro.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ideanotes.pro.ink.InkStroke

private fun Path.trace(line: MemoInkTrace, count: Int) {
    reset()
    moveTo(line.x.first(), line.y.first())
    for (i in 1 until count) lineTo(line.x[i], line.y[i])
}

private class ReplayLine(val line: MemoInkTrace) {
    val path = Path().apply { trace(line, line.x.size) }
    val style = Stroke(line.width, cap = StrokeCap.Round, join = StrokeJoin.Round)
}

private fun DrawScope.drawReplayLine(item: ReplayLine, path: Path, count: Int, color: Color) {
    val line = item.line
    val ink = if (line.stroke.isHighlighter) color.copy(alpha = color.alpha * 0.5f) else color
    if (count == 1) {
        drawCircle(ink, line.width / 2, Offset(line.x[0], line.y[0]))
    } else {
        drawPath(path, ink, style = item.style)
    }
}

/** Display only. Playback and seeks never change the editable stroke list or its undo history. */
@Composable
internal fun MemoInkCanvas(
    strokes: List<InkStroke>,
    positionMs: Int,
    onSeek: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current.density
    val palette = MaterialTheme.colorScheme
    val seek by rememberUpdatedState(onSeek)
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val traces = remember(strokes, viewport, density) {
        memoInkLayout(strokes, viewport.width, viewport.height, density)
    }
    val lines = remember(traces) { traces.map(::ReplayLine) }
    val partial = remember { Path() }
    val future = palette.onSurface.copy(alpha = .2f)
    Canvas(modifier.clip(RoundedCornerShape(16.dp)).background(palette.surface)
        .onSizeChanged { viewport = it }
        .semantics { contentDescription = "Handwriting replay. Tap a stroke to seek to its start." }
        .pointerInput(traces, density) {
            detectTapGestures { tap ->
                nearestMemoCue(traces, tap.x, tap.y, 16.dp.toPx())?.let(seek)
            }
        }
    ) {
        val active = lines.indexOfLast { it.line.startMs <= positionMs }
        for (index in lines.indices) {
            val item = lines[index]
            val line = item.line
            val total = line.x.size
            if (index > active) {
                drawReplayLine(item, item.path, total, future)
                continue
            }
            val visible = if (index == active) line.visibleCount(positionMs) else total
            val playing = index == active && (visible < total || positionMs - line.startMs < 900)
            val color = if (playing) palette.primary else palette.onSurface
            if (visible < total) {
                drawReplayLine(item, item.path, total, future)
                partial.trace(line, visible)
                drawReplayLine(item, partial, visible, color)
            } else {
                drawReplayLine(item, item.path, total, color)
            }
            if (playing) {
                val tip = Offset(line.x[visible - 1], line.y[visible - 1])
                drawCircle(palette.primary.copy(alpha = .18f), 10.dp.toPx(), tip)
                drawCircle(palette.primary, 4.dp.toPx(), tip)
            }
        }
    }
}
