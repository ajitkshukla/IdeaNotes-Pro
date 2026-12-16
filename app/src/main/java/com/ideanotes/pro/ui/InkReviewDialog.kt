package com.ideanotes.pro.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.ideanotes.pro.math.MathExpressionEvaluator

@Composable
internal fun InkReviewDialog(
    initial: String,
    math: Boolean,
    fromInk: Boolean,
    dismiss: () -> Unit,
    append: (String) -> Boolean
) {
    var input by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    var stale by remember { mutableStateOf(false) }
    val equation = remember(input.text, math) {
        if (math) MathExpressionEvaluator.evaluate(input.text).getOrNull()?.let {
            "${it.normalizedExpression} = ${it.formattedResult}"
        } else null
    }
    val output = if (math) equation else input.text.trim().takeIf { it.isNotBlank() }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(if (!math) "Review handwriting" else if (fromInk) "Review calculation" else "Calculator") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = input, onValueChange = { input = it },
                    label = { Text(if (math) "Expression" else "Recognized text") },
                    modifier = Modifier.fillMaxWidth(), maxLines = 5
                )
                if (math) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (symbol in listOf("×", "÷", "^", "√", "∛", "!", "% of ", "(", ")", "π")) {
                            AssistChip(onClick = {
                                val start = input.selection.min
                                val next = input.text.replaceRange(start, input.selection.max, symbol)
                                input = TextFieldValue(next, TextRange(start + symbol.length))
                            }, label = { Text(symbol) })
                        }
                    }
                    Text(equation ?: when {
                        input.text.isBlank() -> "Try 15% of 200 or ∛27 + 5!"
                        input.text.length > 2048 -> "Use at most 2,048 characters."
                        else -> "Check the expression and its symbols."
                    }, style = MaterialTheme.typography.titleMedium)
                }
                Text(if (fromInk) "Adds a copy at the end of this note and keeps the ink." else "Calculates offline. Add the result to the end of this note.")
                if (stale) Text("The note changed. Close and reopen this preview.", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(enabled = output != null && !stale, onClick = {
                if (output != null && append(output)) dismiss() else stale = true
            }) { Text(if (math) "Add calculation" else "Add text") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } }
    )
}
