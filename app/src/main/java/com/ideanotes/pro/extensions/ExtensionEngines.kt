package com.ideanotes.pro.extensions

import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.knowledge.countWordsAndChars
import com.ideanotes.pro.knowledge.extractTags
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

object TemplateEngine {

    private val PLACEHOLDER_REGEX = Regex("""\{\{(title|folder|date|time)\}\}""")

    fun render(
        templateBody: String,
        noteTitle: String,
        folder: String,
        dateStr: String,
        timeStr: String
    ): String = PLACEHOLDER_REGEX.replace(templateBody) { match ->
        when (match.groupValues[1]) {
            "title" -> noteTitle
            "folder" -> folder
            "date" -> dateStr
            "time" -> timeStr
            else -> match.value
        }
    }

    fun expandSlashCommandAtCursor(
        body: String,
        cursorIndex: Int,
        templates: List<CustomTemplateExtension>,
        noteTitle: String,
        folder: String,
        dateStr: String,
        timeStr: String
    ): Pair<String, Int>? {
        if (body.isEmpty() || templates.isEmpty()) return null
        val safeCursor = cursorIndex.coerceIn(0, body.length)
        if (safeCursor == 0) return null
        val prefix = body.substring(0, safeCursor)

        val candidates = templates
            .mapNotNull { template ->
                val rawCmd = template.slashCommand.trim()
                if (rawCmd.isEmpty()) return@mapNotNull null
                val normalizedCmd = if (rawCmd.startsWith("/")) rawCmd else "/$rawCmd"
                normalizedCmd to template
            }
            .sortedByDescending { it.first.length }

        for ((command, template) in candidates) {
            if (prefix.endsWith(command, ignoreCase = true)) {
                val startIndex = safeCursor - command.length
                val hasValidBoundary = startIndex == 0 || prefix[startIndex - 1].isWhitespace()
                if (hasValidBoundary) {
                    val rendered = render(
                        templateBody = template.body,
                        noteTitle = noteTitle,
                        folder = folder,
                        dateStr = dateStr,
                        timeStr = timeStr
                    )
                    val updatedBody = prefix.substring(0, startIndex) + rendered + body.substring(safeCursor)
                    val newCursor = startIndex + rendered.length
                    return updatedBody to newCursor
                }
            }
        }
        return null
    }

    fun expandTrailingSlashCommand(
        body: String,
        templates: List<CustomTemplateExtension>,
        noteTitle: String,
        folder: String,
        dateStr: String,
        timeStr: String
    ): String? = expandSlashCommandAtCursor(
        body = body,
        cursorIndex = body.length,
        templates = templates,
        noteTitle = noteTitle,
        folder = folder,
        dateStr = dateStr,
        timeStr = timeStr
    )?.first
}

data class FlashcardItem(
    val id: String,
    val front: String,
    val back: String,
    val sourceNoteId: Long,
    val sourceNoteTitle: String
)

enum class RecallRating {
    AGAIN,
    HARD,
    GOOD,
    EASY
}

data class Sm2State(
    val repetitions: Int = 0,
    val intervalDays: Int = 1,
    val easeFactor: Double = 2.5,
    val nextReviewAtMillis: Long = 0L
)

object Sm2ProgressCodec {

    fun encode(states: Map<String, Sm2State>): String {
        val sb = StringBuilder()
        sb.append('{')
        var first = true
        for ((cardId, state) in states) {
            if (!first) sb.append(',')
            first = false
            appendJsonString(sb, cardId)
            val safeReps = state.repetitions.coerceAtLeast(0)
            val safeInterval = state.intervalDays.coerceAtLeast(1)
            val safeEase = if (state.easeFactor.isFinite()) max(1.3, state.easeFactor) else 2.5
            val safeNextReview = state.nextReviewAtMillis.coerceAtLeast(0L)
            sb.append(":{\"repetitions\":")
            sb.append(safeReps)
            sb.append(",\"intervalDays\":")
            sb.append(safeInterval)
            sb.append(",\"easeFactor\":")
            sb.append(safeEase)
            sb.append(",\"nextReviewAtMillis\":")
            sb.append(safeNextReview)
            sb.append('}')
        }
        sb.append('}')
        return sb.toString()
    }

    fun decode(rawJson: String): Map<String, Sm2State> {
        if (rawJson.isBlank()) return emptyMap()
        return try {
            val parser = JsonParser(rawJson)
            val root = parser.parseValue() as? Map<*, *> ?: return emptyMap()
            val result = LinkedHashMap<String, Sm2State>()
            for ((rawKey, rawVal) in root) {
                val cardId = rawKey as? String ?: continue
                val obj = rawVal as? Map<*, *> ?: continue
                val repsNum = obj["repetitions"] as? Number ?: continue
                val intervalNum = obj["intervalDays"] as? Number ?: continue
                val easeNum = obj["easeFactor"] as? Number ?: continue
                val nextReviewRaw = obj["nextReviewAtMillis"]
                if (nextReviewRaw != null && nextReviewRaw !is Number) continue

                val easeDouble = easeNum.toDouble()
                val safeEase = if (easeDouble.isFinite()) max(1.3, easeDouble) else 2.5
                val safeNextReview = (nextReviewRaw as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L

                result[cardId] = Sm2State(
                    repetitions = repsNum.toInt().coerceAtLeast(0),
                    intervalDays = intervalNum.toInt().coerceAtLeast(1),
                    easeFactor = safeEase,
                    nextReviewAtMillis = safeNextReview
                )
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun appendJsonString(sb: StringBuilder, value: String) {
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append("\\u")
                        sb.append(ch.code.toString(16).padStart(4, '0'))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
    }

    private class JsonParser(private val input: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= input.length) throw IllegalArgumentException("Unexpected end of JSON")
            return when (input[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't', 'f' -> parseBoolean()
                'n' -> parseNull()
                else -> parseNumber()
            }
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // '{'
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (pos < input.length && input[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                if (pos >= input.length || input[pos] != '"') {
                    throw IllegalArgumentException("Expected string key at $pos")
                }
                val key = parseString()
                skipWhitespace()
                if (pos >= input.length || input[pos] != ':') {
                    throw IllegalArgumentException("Expected ':' at $pos")
                }
                pos++
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                if (pos >= input.length) throw IllegalArgumentException("Unterminated object")
                when (input[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            val list = ArrayList<Any?>()
            skipWhitespace()
            if (pos < input.length && input[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                list.add(parseValue())
                skipWhitespace()
                if (pos >= input.length) throw IllegalArgumentException("Unterminated array")
                when (input[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
                }
            }
        }

        private fun parseString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < input.length) {
                val ch = input[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= input.length) throw IllegalArgumentException("Unterminated escape")
                        when (val esc = input[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > input.length) throw IllegalArgumentException("Invalid unicode escape")
                                val hex = input.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Invalid escape: \\$esc")
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun parseBoolean(): Boolean {
            return when {
                input.startsWith("true", pos) -> {
                    pos += 4
                    true
                }
                input.startsWith("false", pos) -> {
                    pos += 5
                    false
                }
                else -> throw IllegalArgumentException("Invalid boolean at $pos")
            }
        }

        private fun parseNull(): Any? {
            if (input.startsWith("null", pos)) {
                pos += 4
                return null
            }
            throw IllegalArgumentException("Invalid null at $pos")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (pos < input.length && input[pos] == '-') pos++
            var hasDigits = false
            while (pos < input.length && input[pos].isDigit()) {
                hasDigits = true
                pos++
            }
            var isFloating = false
            if (pos < input.length && input[pos] == '.') {
                isFloating = true
                pos++
                while (pos < input.length && input[pos].isDigit()) {
                    pos++
                }
            }
            if (pos < input.length && (input[pos] == 'e' || input[pos] == 'E')) {
                isFloating = true
                pos++
                if (pos < input.length && (input[pos] == '+' || input[pos] == '-')) pos++
                while (pos < input.length && input[pos].isDigit()) {
                    pos++
                }
            }
            if (!hasDigits) throw IllegalArgumentException("Invalid number at $start")
            val token = input.substring(start, pos)
            return if (isFloating) {
                token.toDouble()
            } else {
                token.toLongOrNull() ?: token.toDouble()
            }
        }

        private fun skipWhitespace() {
            while (pos < input.length && input[pos].isWhitespace()) {
                pos++
            }
        }
    }
}

object FlashcardEngine {

    private const val MILLIS_PER_DAY = 86_400_000L

    private val LEADING_BULLET_PREFIX = Regex("""^(?:[-*•]\s*(?:\[[ xX]\]\s*)?|[☐☑]\s*)""")
    private val LEADING_Q_PREFIX = Regex("""^(?:[Qq]:)\s*""")
    private val LEADING_A_PREFIX = Regex("""^(?:[Aa]:)\s*""")

    fun extractCardsFromNote(note: NoteEntity): List<FlashcardItem> {
        if (note.body.isBlank()) return emptyList()

        val sourceTitle = note.title.ifBlank { "Untitled" }
        val cards = mutableListOf<FlashcardItem>()

        note.body.lines().forEachIndexed { lineIndex, rawLine ->
            val sepIndex = rawLine.indexOf("::")
            if (sepIndex < 0) return@forEachIndexed

            val front = rawLine.substring(0, sepIndex)
                .trim()
                .replace(LEADING_BULLET_PREFIX, "")
                .trim()
                .replace(LEADING_Q_PREFIX, "")
                .trim()

            val back = rawLine.substring(sepIndex + 2)
                .trim()
                .replace(LEADING_A_PREFIX, "")
                .trim()

            if (front.isNotBlank() && back.isNotBlank()) {
                cards.add(
                    FlashcardItem(
                        id = "${note.id}_$lineIndex",
                        front = front,
                        back = back,
                        sourceNoteId = note.id,
                        sourceNoteTitle = sourceTitle
                    )
                )
            }
        }

        return cards
    }

    fun extractCards(notes: List<NoteEntity>): List<FlashcardItem> =
        notes.flatMap { extractCardsFromNote(it) }

    fun review(
        current: Sm2State,
        rating: RecallRating,
        nowMillis: Long = System.currentTimeMillis()
    ): Sm2State {
        val safeEase = if (current.easeFactor.isFinite()) current.easeFactor else 2.5
        val safeReps = current.repetitions.coerceAtLeast(0)
        val safeInterval = current.intervalDays.coerceAtLeast(1)

        if (rating == RecallRating.AGAIN) {
            return Sm2State(
                repetitions = 0,
                intervalDays = 1,
                easeFactor = max(1.3, safeEase - 0.2),
                nextReviewAtMillis = nowMillis + 1L * MILLIS_PER_DAY
            )
        }

        val quality = when (rating) {
            RecallRating.HARD -> 3
            RecallRating.GOOD -> 4
            RecallRating.EASY -> 5
            RecallRating.AGAIN -> 1
        }

        val delta = 0.1 - (5 - quality) * (0.08 + (5 - quality) * 0.02)
        val updatedEase = max(1.3, safeEase + delta)
        val updatedReps = safeReps + 1

        val baseInterval = when (updatedReps) {
            1 -> 1
            2 -> 6
            else -> (safeInterval * updatedEase).roundToInt().coerceAtLeast(1)
        }

        val updatedInterval = when (rating) {
            RecallRating.HARD -> if (updatedReps == 1) 1 else max(1, (baseInterval * 0.8).roundToInt())
            RecallRating.GOOD -> baseInterval
            RecallRating.EASY -> if (updatedReps == 1) 4 else max(baseInterval + 1, (baseInterval * 1.3).roundToInt())
            RecallRating.AGAIN -> 1
        }

        return Sm2State(
            repetitions = updatedReps,
            intervalDays = updatedInterval,
            easeFactor = updatedEase,
            nextReviewAtMillis = nowMillis + updatedInterval.toLong() * MILLIS_PER_DAY
        )
    }
}

data class DataviewTask(
    val noteId: Long,
    val noteTitle: String,
    val folder: String,
    val lineIndex: Int,
    val text: String,
    val isCompleted: Boolean
)

data class DataviewSummary(
    val totalNotes: Int,
    val totalWords: Int,
    val pinnedNotes: Int,
    val openTasks: List<DataviewTask>,
    val completedTasksCount: Int,
    val notesByFolder: Map<String, Int>,
    val tagCounts: Map<String, Int>
)

object DataviewEngine {

    fun buildSummary(notes: List<NoteEntity>): DataviewSummary {
        var totalWords = 0
        var pinnedNotes = 0
        var completedTasksCount = 0
        val openTasks = mutableListOf<DataviewTask>()
        val folderCounts = mutableMapOf<String, Int>()
        val tagCounts = mutableMapOf<String, Int>()

        for (note in notes) {
            if (note.isPinned) pinnedNotes++

            totalWords += countWordsAndChars(note.body).first

            val folderName = note.folder.trim().ifBlank { "General" }
            folderCounts[folderName] = (folderCounts[folderName] ?: 0) + 1

            val noteTags = extractTags("${note.title}\n${note.body}")
            for (tag in noteTags) {
                tagCounts[tag] = (tagCounts[tag] ?: 0) + 1
            }

            val noteTitle = note.title.ifBlank { "Untitled" }
            note.body.lines().forEachIndexed { lineIndex, rawLine ->
                val trimmed = rawLine.trimStart()
                when {
                    trimmed.startsWith("- [ ] ") -> {
                        val taskText = trimmed.removePrefix("- [ ] ").trim()
                        if (taskText.isNotEmpty()) {
                            openTasks.add(
                                DataviewTask(
                                    noteId = note.id,
                                    noteTitle = noteTitle,
                                    folder = folderName,
                                    lineIndex = lineIndex,
                                    text = taskText,
                                    isCompleted = false
                                )
                            )
                        }
                    }
                    trimmed.startsWith("☐ ") -> {
                        val taskText = trimmed.removePrefix("☐ ").trim()
                        if (taskText.isNotEmpty()) {
                            openTasks.add(
                                DataviewTask(
                                    noteId = note.id,
                                    noteTitle = noteTitle,
                                    folder = folderName,
                                    lineIndex = lineIndex,
                                    text = taskText,
                                    isCompleted = false
                                )
                            )
                        }
                    }
                    trimmed.startsWith("- [x] ", ignoreCase = true) -> {
                        val taskText = trimmed.substring(6).trim()
                        if (taskText.isNotEmpty()) {
                            completedTasksCount++
                        }
                    }
                    trimmed.startsWith("☑ ") -> {
                        val taskText = trimmed.removePrefix("☑ ").trim()
                        if (taskText.isNotEmpty()) {
                            completedTasksCount++
                        }
                    }
                }
            }
        }

        val sortedFolders = folderCounts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .associate { it.key to it.value }

        val sortedTags = tagCounts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .associate { it.key to it.value }

        return DataviewSummary(
            totalNotes = notes.size,
            totalWords = totalWords,
            pinnedNotes = pinnedNotes,
            openTasks = openTasks,
            completedTasksCount = completedTasksCount,
            notesByFolder = sortedFolders,
            tagCounts = sortedTags
        )
    }
}

object DailyNoteHelper {

    fun formatDateTitle(epochMillis: Long = System.currentTimeMillis()): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return formatter.format(Date(epochMillis))
    }

    fun buildDailyNoteBody(dateStr: String): String = """
        # Daily Note — $dateStr

        ## Top Priorities
        - [ ] 
        - [ ] 
        - [ ] 

        ## Notes & Highlights
        - 

        ## End-of-Day Reflection
        - Biggest win: 
        - Tomorrow's focus: 

        #daily
    """.trimIndent()
}
