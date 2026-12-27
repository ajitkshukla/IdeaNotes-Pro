package com.ideanotes.pro.ai

import org.json.JSONArray
import org.json.JSONObject

sealed interface NotesAgentAction {
    val summary: String

    data class AppendNote(val text: String) : NotesAgentAction {
        override val summary: String = "Append text to current note"
    }

    data class ReplaceNote(val text: String) : NotesAgentAction {
        override val summary: String = "Replace current note body"
    }

    data class CreateNote(
        val title: String,
        val body: String,
        val folder: String = "General"
    ) : NotesAgentAction {
        override val summary: String = "Create note \"${title.ifBlank { "Untitled" }}\" in ${folder.ifBlank { "General" }}"
    }

    data class RenameNote(val title: String) : NotesAgentAction {
        override val summary: String = "Rename current note to \"$title\""
    }

    data class MoveFolder(val folder: String) : NotesAgentAction {
        override val summary: String = "Move current note to \"$folder\""
    }

    data class SetPinned(val pinned: Boolean) : NotesAgentAction {
        override val summary: String = if (pinned) "Pin current note" else "Unpin current note"
    }

    data class AddTasks(val items: List<String>) : NotesAgentAction {
        override val summary: String = "Add ${items.size} task${if (items.size == 1) "" else "s"}"
    }

    data class OpenNote(val title: String, val noteId: Long? = null) : NotesAgentAction {
        override val summary: String = "Open note \"$title\""
    }

    data class DeleteNote(val title: String, val noteId: Long? = null) : NotesAgentAction {
        override val summary: String = "Delete note \"$title\""
    }
}

data class ParsedAgentReply(
    val displayText: String,
    val actions: List<NotesAgentAction>
)

/**
 * Pure parser and prompt-instruction builder allowing API / local AI models
 * (or pasted replies from Gemini / ChatGPT / Claude) to propose safe,
 * one-tap executable actions across IdeaNotes Pro.
 */
object NotesAgentPolicy {

    const val ACTION_FENCE_TAG = "ideanotes-actions"

    private val actionBlockRegex = Regex(
        """```ideanotes-actions\s*([\s\S]*?)```""",
        setOf(RegexOption.IGNORE_CASE)
    )

    private val actionIntentRegex = Regex(
        """\b(create\s+(?:a\s+|new\s+)?note|new\s+note|rename\s+(?:this\s+|the\s+)?note|rename\s+to|move\s+(?:this\s+|the\s+)?note|move\s+to\s+(?:folder|general|work|study|research|personal)|(?:un)?pin\s+(?:this|the)\s+note|add\s+(?:a\s+|these\s+)?(?:task|tasks|todo|to-do|todos|checklist)|delete\s+(?:this|the)?\s*note|open\s+(?:the\s+)?note|switch\s+to\s+note|append\s+.+\s+to\s+(?:this|the)?\s*note|replace\s+(?:this|the)?\s*note|rewrite\s+(?:this|the)?\s*note|organize\s+(?:my|this|the)\s+note)\b""",
        setOf(RegexOption.IGNORE_CASE)
    )

    fun shouldAttachAgentInstruction(prompt: String): Boolean {
        val clean = prompt.trim()
        if (clean.isEmpty()) return false
        return actionIntentRegex.containsMatchIn(clean)
    }

    fun stripStreamingActionBlock(partial: String): String {
        val marker = partial.indexOf("```ideanotes-actions", ignoreCase = true)
        return if (marker >= 0) partial.substring(0, marker).trimEnd() else partial
    }

    fun buildAgentInstruction(
        folders: List<String>,
        libraryTitles: List<String>
    ): String {
        val folderList = folders.filter { it.isNotBlank() && it != "All" }.take(12).joinToString(", ")
        val titleList = libraryTitles.filter { it.isNotBlank() }.take(20).joinToString(", ")
        return buildString {
            appendLine("[IdeaNotes Action Capability]")
            appendLine("You may propose app actions ONLY when the user asks you to edit, create, organize, add tasks, open, or delete notes.")
            appendLine("When proposing actions, append a fenced block ```ideanotes-actions containing a JSON array of action objects:")
            appendLine("""[{"type":"append_note","text":"..."},{"type":"replace_note","text":"..."},{"type":"create_note","title":"...","body":"...","folder":"General"},{"type":"rename_note","title":"..."},{"type":"move_folder","folder":"Work"},{"type":"set_pinned","pinned":true},{"type":"add_tasks","items":["Task 1"]},{"type":"open_note","title":"..."},{"type":"delete_note","title":"..."}]""")
            if (folderList.isNotBlank()) appendLine("Existing folders: $folderList")
            if (titleList.isNotBlank()) appendLine("Recent note titles: $titleList")
            appendLine("Always keep your brief human explanation outside the ```ideanotes-actions block.")
        }
    }

    fun parseResponse(raw: String): ParsedAgentReply {
        if (raw.isBlank() || !raw.contains(ACTION_FENCE_TAG, ignoreCase = true)) {
            return ParsedAgentReply(displayText = raw, actions = emptyList())
        }
        val actions = mutableListOf<NotesAgentAction>()
        val cleaned = actionBlockRegex.replace(raw) { match ->
            val jsonText = match.groupValues[1].trim()
            actions.addAll(parseActionsJson(jsonText))
            ""
        }.trim()
        return ParsedAgentReply(
            displayText = cleaned.ifBlank { if (actions.isNotEmpty()) "Proposed ${actions.size} action${if (actions.size == 1) "" else "s"} below." else raw },
            actions = actions
        )
    }

    private fun parseActionsJson(jsonText: String): List<NotesAgentAction> {
        if (jsonText.isBlank()) return emptyList()
        return runCatching {
            val array = if (jsonText.startsWith("[")) {
                JSONArray(jsonText)
            } else {
                JSONArray().put(JSONObject(jsonText))
            }
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val action = parseSingleAction(obj) ?: continue
                    add(action)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun parseSingleAction(obj: JSONObject): NotesAgentAction? {
        return when (obj.optString("type").trim().lowercase()) {
            "append_note", "append" -> {
                val text = obj.optString("text").trim()
                if (text.isNotEmpty()) NotesAgentAction.AppendNote(text) else null
            }
            "replace_note", "replace" -> {
                val text = obj.optString("text").trim()
                if (text.isNotEmpty()) NotesAgentAction.ReplaceNote(text) else null
            }
            "create_note", "create" -> {
                val title = obj.optString("title").trim()
                val body = obj.optString("body")
                val folder = obj.optString("folder").trim().ifBlank { "General" }
                if (title.isNotEmpty() || body.isNotBlank()) {
                    NotesAgentAction.CreateNote(title = title, body = body, folder = folder)
                } else null
            }
            "rename_note", "rename" -> {
                val title = obj.optString("title").trim()
                if (title.isNotEmpty()) NotesAgentAction.RenameNote(title) else null
            }
            "move_folder", "move" -> {
                val folder = obj.optString("folder").trim()
                if (folder.isNotEmpty()) NotesAgentAction.MoveFolder(folder) else null
            }
            "set_pinned", "pin" -> {
                NotesAgentAction.SetPinned(obj.optBoolean("pinned", true))
            }
            "add_tasks", "tasks" -> {
                val itemsArray = obj.optJSONArray("items") ?: return null
                val items = buildList {
                    for (j in 0 until itemsArray.length()) {
                        val item = itemsArray.optString(j).trim()
                        if (item.isNotEmpty()) add(item)
                    }
                }
                if (items.isNotEmpty()) NotesAgentAction.AddTasks(items) else null
            }
            "open_note", "open" -> {
                val title = obj.optString("title").trim()
                val id = obj.optLong("noteId", -1L).takeIf { it > 0L }
                if (title.isNotEmpty() || id != null) NotesAgentAction.OpenNote(title, id) else null
            }
            "delete_note", "delete" -> {
                val title = obj.optString("title").trim()
                val id = obj.optLong("noteId", -1L).takeIf { it > 0L }
                if (title.isNotEmpty() || id != null) NotesAgentAction.DeleteNote(title, id) else null
            }
            else -> null
        }
    }
}
