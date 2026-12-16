package com.ideanotes.pro.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ideanotes.pro.ai.*
import com.ideanotes.pro.extensions.CustomAiActionExtension

internal enum class StudyPreset(val label: String, val instruction: String) {
    QUIZ("Quiz", "Ask me one question at a time about the supplied material. Wait for my answer, give feedback, then continue for up to five questions."),
    CARDS("Flashcards", "Using only the supplied material, create up to eight flashcards. Return only one Question :: Answer pair per line, with no headings or numbering."),
    MATH("Check math", "Check each step of the supplied calculation, including units and signs. Identify the first error and show a corrected derivation. Flag ambiguous handwriting instead of guessing."),
    OUTLINE("Outline", "Turn the supplied material into a Markdown study outline with headings and short bullets. Separate open questions from confirmed facts.")
}

// Switch the leading preset while retaining any instructions or excerpt the user typed.
internal fun StudyPreset.applyToDraft(draft: String): String {
    val active = StudyPreset.entries.firstOrNull {
        draft == it.instruction || draft.startsWith(it.instruction + "\n\n")
    }
    val remainder = when {
        active == null -> draft
        active.instruction == draft -> ""
        else -> draft.drop(active.instruction.length + 2)
    }
    return if (remainder.isBlank()) instruction else "$instruction\n\n$remainder"
}

/** Google handles account access in the browser. No account state is inferred here. */
@Composable
internal fun AccountAssistant(
    service: WebAiService,
    onSelect: (WebAiService) -> Unit,
    question: String,
    onQuestion: (String) -> Unit,
    includeNote: Boolean,
    onInclude: (Boolean) -> Unit,
    title: String,
    body: String,
    actions: List<CustomAiActionExtension>,
    open: (WebAiService, String?) -> Unit,
    previewReply: (String) -> Unit,
    otherModels: () -> Unit,
    close: () -> Unit
) {
    val payload = remember(question, title, body, includeNote) {
        accountPrompt(question, title, body, includeNote)
    }
    var showPreview by remember(service, includeNote) { mutableStateOf(false) }
    var paste by remember { mutableStateOf(false) }
    var reply by remember { mutableStateOf("") }
    if (paste) {
        AlertDialog(
            onDismissRequest = { paste = false },
            title = { Text("Bring back a reply") },
            text = {
                OutlinedTextField(value = reply, onValueChange = { reply = it },
                    label = { Text("Paste the reply here") }, minLines = 3, maxLines = 8)
            },
            confirmButton = {
                TextButton(enabled = reply.isNotBlank(), onClick = {
                    previewReply(reply.trim())
                    reply = ""
                    paste = false
                    close()
                }) { Text("Preview") }
            },
            dismissButton = { TextButton(onClick = { paste = false }) { Text("Cancel") } }
        )
    }
    Surface(Modifier.width(320.dp).fillMaxHeight(), tonalElevation = 1.dp) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(service.displayName, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = close) { Text("Close") }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WebAiService.entries.forEach { option ->
                        FilterChip(selected = option == service, onClick = { onSelect(option) },
                            label = { Text(option.shortLabel) })
                    }
                }
                OutlinedButton(onClick = { open(service, null) }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (service == WebAiService.GEMINI) "Open Gemini / Sign in with Google"
                        else "Open ${service.shortLabel} / Sign in")
                }
                Text("Sign in on the provider’s site. No API key needed. Opening the site alone shares no note text.",
                    style = MaterialTheme.typography.bodySmall)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AiQuickAction.entries.forEach { item ->
                        SuggestionChip(onClick = { onQuestion(item.instruction) },
                            label = { Text(item.label) })
                    }
                    actions.forEach { item ->
                        SuggestionChip(onClick = { onQuestion(item.prompt) },
                            label = { Text(item.label) })
                    }
                }
                Text("Study tools", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StudyPreset.entries.forEach { item ->
                        SuggestionChip(onClick = { onQuestion(item.applyToDraft(question)) },
                            label = { Text(item.label) })
                    }
                }
                OutlinedTextField(value = question, onValueChange = onQuestion,
                    modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 5,
                    label = { Text("Ask ${service.shortLabel}") })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = includeNote, onCheckedChange = onInclude)
                    Text("Include note title and typed text", style = MaterialTheme.typography.bodyMedium)
                }
                if (includeNote) {
                    Text(if (title.isBlank() && body.isBlank()) "No typed text. Convert handwriting first."
                        else "Ink, files and attachments are excluded.", style = MaterialTheme.typography.bodySmall)
                }
                if (!includeNote) {
                    Text("Only your prompt will be copied. Paste an excerpt or select the checkbox to include this note.",
                        style = MaterialTheme.typography.bodySmall)
                }
                if (payload.isNotBlank() && payload.length <= MAX_WEB_PROMPT) {
                    TextButton(onClick = { showPreview = !showPreview }) {
                        Text(if (showPreview) "Hide prompt" else "Preview prompt (${payload.length} characters)")
                    }
                    if (showPreview) {
                        Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small) {
                            Text(payload, Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (payload.length > MAX_WEB_PROMPT) {
                    Text("Too much text. Uncheck the note and paste an excerpt of up to 12,000 characters.",
                        color = MaterialTheme.colorScheme.error)
                }
                Text("Paste and send in ${service.shortLabel}. Copy the answer and return to preview it before inserting.",
                    style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { paste = true }) { Text("Paste a reply manually") }
                TextButton(onClick = otherModels) { Text("Local models and API settings") }
            }
            Button(enabled = payload.isNotBlank() && payload.length <= MAX_WEB_PROMPT,
                modifier = Modifier.fillMaxWidth(), onClick = { open(service, payload) }) {
                Text("Copy prompt & open ${service.shortLabel}")
            }
        }
    }
}
