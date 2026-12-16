package com.ideanotes.pro.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ideanotes.pro.ink.ShapeKind
import com.ideanotes.pro.ink.ShapeStrokeGenerator

@Composable
internal fun ShapePicker(selected: ShapeKind, choose: (ShapeKind) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    AssistChip(
        onClick = { expanded = true },
        label = { Text(selected.label) },
        trailingIcon = { Icon(Icons.Default.ArrowDropDown, "Choose shape") }
    )
    if (!expanded) return
    AlertDialog(
        onDismissRequest = { expanded = false },
        title = { Text("Choose shape") },
        text = {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(96.dp),
                modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(ShapeKind.entries, key = { it.name }) { kind ->
                    val active = kind == selected
                    val colors = MaterialTheme.colorScheme
                    Surface(
                        color = if (active) colors.primaryContainer else colors.surfaceVariant,
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Column(
                            modifier = Modifier.selectable(active, role = Role.RadioButton) {
                                expanded = false
                                choose(kind)
                            }.padding(horizontal = 4.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            ShapeThumbnail(kind)
                            Spacer(Modifier.height(6.dp))
                            Text(kind.label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { expanded = false }) { Text("Cancel") } }
    )
}

@Composable
private fun ShapeThumbnail(kind: ShapeKind) {
    val color = LocalContentColor.current
    val points = remember(kind) {
        val width = when (kind) {
            ShapeKind.LINE, ShapeKind.ARROW, ShapeKind.CIRCLE, ShapeKind.RECTANGLE,
            ShapeKind.PARALLELOGRAM, ShapeKind.TRAPEZOID -> 120f
            else -> 80f
        }
        val left = (120f - width) / 2
        ShapeStrokeGenerator.generate(kind, left, 0f, left + width, 80f, 0L, 1f, 0L).points
    }
    Canvas(Modifier.size(42.dp, 30.dp)) {
        val scale = minOf((size.width - 4.dp.toPx()) / 120f, (size.height - 4.dp.toPx()) / 80f)
        var previous: Offset? = null
        for (point in points) {
            val next = center + Offset((point.x - 60f) * scale, (point.y - 40f) * scale)
            previous?.let { drawLine(color, it, next, 1.8.dp.toPx(), StrokeCap.Round) }
            previous = next
        }
    }
}
