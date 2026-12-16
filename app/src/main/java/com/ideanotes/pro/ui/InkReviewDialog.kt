package com.ideanotes.pro.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.ideanotes.pro.math.CalculationPreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
internal fun InkReviewDialog(
    initial: String,
    math: Boolean,
    fromInk: Boolean,
    dismiss: () -> Unit,
    append: (String) -> Boolean
) {
    // Only the standalone calculator can be restored without an ink identity check.
    var input by if (math && !fromInk) {
        rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    } else {
        remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    }
    var overLimit by remember { mutableStateOf(false) }
    fun edit(next: TextFieldValue) {
        overLimit = math && !fromInk && next.text.length > 2048
        if (!overLimit) input = next
    }
    var stale by remember { mutableStateOf(false) }
    val source = input.text
    var equation by remember(source, math) { mutableStateOf<String?>(null) }
    var calculating by remember(source, math) {
        mutableStateOf(math && source.isNotBlank() && source.length <= 2048)
    }
    LaunchedEffect(source, math) {
        if (!calculating) return@LaunchedEffect
        delay(100)
        equation = withContext(Dispatchers.Default) { CalculationPreview.render(source) }
        calculating = false
    }
    var paragraphs by remember { mutableStateOf(false) }
    val output = remember(input.text, math, paragraphs, equation) {
        if (math) equation else HandwritingReflow.copy(input.text, paragraphs).takeIf { it.isNotBlank() }
    }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(if (!math) "Review handwriting" else if (fromInk) "Review calculation" else "Calculator") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = input, onValueChange = { edit(it) }, isError = overLimit,
                    label = { Text(if (math) "Expression" else "Recognized text") },
                    modifier = Modifier.fillMaxWidth(), maxLines = 5
                )
                if (fromInk && !math) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !paragraphs, onClick = { paragraphs = false }, label = { Text("Keep lines") })
                        FilterChip(selected = paragraphs, onClick = { paragraphs = true }, label = { Text("Reflow paragraphs") })
                    }
                    if (paragraphs && output != null) {
                        Text("Text to add", style = MaterialTheme.typography.labelLarge)
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
                            Text(output, modifier = Modifier.fillMaxWidth().padding(12.dp))
                        }
                        Text("Edit the lines above. Leave a blank line between paragraphs.", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (overLimit) Text("Edit exceeds 2,048 characters. Shorten the expression.", color = MaterialTheme.colorScheme.error)
                if (math) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (symbol in listOf("x", "y", "=", "\n", "×", "÷", "^", "√", "∛", "!", "% of ", "(", ")", "π")) {
                            AssistChip(onClick = {
                                val start = input.selection.min
                                val next = input.text.replaceRange(start, input.selection.max, symbol)
                                edit(TextFieldValue(next, TextRange(start + symbol.length)))
                            }, label = { Text(if (symbol == "\n") "New row" else symbol) })
                        }
                    }
                    Text(equation ?: when {
                        calculating -> "Calculating…"
                        source.isBlank() -> "Try 2(x + 1) = 8 or ∛27 + 5!"
                        input.text.length > 2048 -> "Use at most 2,048 characters."
                        source.contains('y', true) || ';' in source || '\n' in source ->
                            "Enter two linear equations in x and y, one per row. Use up to 512 characters per equation."
                        input.text.contains('x', ignoreCase = true) && '=' in input.text ->
                            "Use a linear equation in x (up to 512 characters). Use × to multiply."
                        else -> "Check the expression and its symbols."
                    }, style = MaterialTheme.typography.titleMedium)
                    if (source.isBlank()) {
                        Text("For two equations, try x + y = 3 and x − y = 1 on separate rows.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text(if (fromInk) "Adds a copy at the end of this note and keeps the ink." else "Calculates offline. Add the result to the end of this note.")
                if (stale) Text("The note changed. Close and reopen this preview.", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(enabled = output != null && !overLimit && !stale, onClick = {
                if (source == input.text && !overLimit && !stale) {
                    if (output != null && append(output)) dismiss() else stale = true
                }
            }) { Text(if (math) "Add calculation" else "Add text") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } }
    )
}
