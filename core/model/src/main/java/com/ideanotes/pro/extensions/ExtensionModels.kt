package com.ideanotes.pro.extensions

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class CoreExtensionId(
    val id: String,
    val title: String,
    val description: String,
    val defaultEnabled: Boolean
) {
    DAILY_NOTES(
        id = "daily_notes",
        title = "Daily Notes",
        description = "1-tap journal note for today (YYYY-MM-DD) in the Daily folder.",
        defaultEnabled = true
    ),
    POMODORO_TIMER(
        id = "pomodoro_timer",
        title = "Pomodoro Study Timer",
        description = "Compact 25/5 or 50/10 focus timer pill in the editor header.",
        defaultEnabled = true
    ),
    FLASHCARDS(
        id = "flashcards_sm2",
        title = "Flashcards & Active Recall",
        description = "Auto-extract Q::A cards from notes and study with spaced repetition.",
        defaultEnabled = true
    ),
    TEMPLATES(
        id = "templates_slash",
        title = "Smart Templates & /Slash",
        description = "Insert Cornell, Lecture, Meeting, and custom templates with {{date}} variables.",
        defaultEnabled = true
    ),
    DATAVIEW(
        id = "dataview_dashboard",
        title = "Dataview Tasks & Stats",
        description = "Aggregate open checklists, folders, tags, and word counts across all notes.",
        defaultEnabled = true
    ),
    STYLUS_PRO(
        id = "stylus_pro",
        title = "Lenovo Pen & Stylus Pro",
        description = "Default Notes role (New note), Partial Screenshot share/paste, Remote Control button shortcuts, and selective Easy Jot.",
        defaultEnabled = true
    );

    companion object {
        fun defaultEnabledIds(): Set<String> =
            values().filter { it.defaultEnabled }.map { it.id }.toSet()

        fun fromId(id: String): CoreExtensionId? =
            values().firstOrNull { it.id == id }
    }
}

data class CustomTemplateExtension(
    val id: String,
    val name: String,
    val slashCommand: String,
    val body: String
)

data class CustomAiActionExtension(
    val id: String,
    val label: String,
    val prompt: String
)

data class CustomExtensionPack(
    val id: String,
    val name: String,
    val description: String,
    val version: String = "1.0",
    val enabled: Boolean = true,
    val templates: List<CustomTemplateExtension> = emptyList(),
    val aiActions: List<CustomAiActionExtension> = emptyList()
)

object ExtensionPackCodec {

    private val NON_ALNUM_REGEX = Regex("[^a-z0-9]+")

    fun encodePack(pack: CustomExtensionPack): String =
        packToJson(pack).toString()

    fun decodePack(rawJson: String): Result<CustomExtensionPack> {
        if (rawJson.isBlank()) {
            return Result.failure(IllegalArgumentException("Extension pack JSON cannot be blank."))
        }
        return try {
            val obj = JSONObject(rawJson)
            jsonToPack(obj)
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Invalid extension pack JSON: ${e.message}", e))
        }
    }

    fun encodePacks(packs: List<CustomExtensionPack>): String {
        val array = JSONArray()
        for (pack in packs) {
            array.put(packToJson(pack))
        }
        return array.toString()
    }

    fun decodePacks(rawJson: String): List<CustomExtensionPack> {
        if (rawJson.isBlank()) return emptyList()
        return try {
            val array = JSONArray(rawJson)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    jsonToPack(obj).getOrNull()?.let { add(it) }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun starterStudyPack(): CustomExtensionPack = CustomExtensionPack(
        id = "pack_study_power",
        name = "Study Power Pack",
        description = "Exam review and research templates plus 3 Gemini study actions for active recall.",
        version = "1.0",
        enabled = true,
        templates = listOf(
            CustomTemplateExtension(
                id = "tpl_exam_review",
                name = "Exam Review Sheet",
                slashCommand = "/exam-review",
                body = """
                    # Exam Review: {{title}}
                    Date: {{date}} | Folder: {{folder}}

                    ## High-Yield Checklist
                    - [ ] Review lecture slides and core concepts
                    - [ ] Complete timed practice problems
                    - [ ] Drill weak flashcards

                    ## Active Recall Cards
                    Key Concept :: Concise definition or mechanism

                    ## Common Pitfalls & Formulas
                    - 
                """.trimIndent()
            ),
            CustomTemplateExtension(
                id = "tpl_research_paper",
                name = "Research Paper Notes",
                slashCommand = "/research",
                body = """
                    # Research Paper: {{title}}
                    Date: {{date}} | Folder: {{folder}}

                    ## Citation & Context
                    - Authors / Year: 
                    - Core Research Question: 

                    ## Methodology
                    - 

                    ## Key Findings
                    - 

                    ## Limitations & Open Questions
                    - [ ] Follow up on related work
                """.trimIndent()
            )
        ),
        aiActions = listOf(
            CustomAiActionExtension(
                id = "ai_quiz_me_mcq",
                label = "Quiz Me (5 MCQs)",
                prompt = "Create 5 challenging multiple-choice questions (A-D) based on this note to test deep understanding. Provide an answer key with brief 1-sentence explanations at the end."
            ),
            CustomAiActionExtension(
                id = "ai_explain_feynman",
                label = "Explain Simply (Feynman)",
                prompt = "Explain the core ideas in this note using the Feynman Technique: plain everyday language, one concrete analogy, and a short list of any conceptual gaps or prerequisites to review."
            ),
            CustomAiActionExtension(
                id = "ai_extract_formulas",
                label = "Extract Key Formulas",
                prompt = "Extract all key formulas, equations, theorems, and technical definitions from this note into a clean Markdown reference list, noting what each variable represents."
            )
        )
    )

    fun builtInTemplates(): List<CustomTemplateExtension> = listOf(
        CustomTemplateExtension(
            id = "builtin_cornell",
            name = "Cornell Study Notes",
            slashCommand = "/cornell",
            body = """
                # {{title}}
                Date: {{date}} {{time}} | Folder: {{folder}}

                ## Cues & Questions
                - 

                ## Main Notes
                - 

                ## Summary
                - 
            """.trimIndent()
        ),
        CustomTemplateExtension(
            id = "builtin_lecture",
            name = "Lecture Notes",
            slashCommand = "/lecture",
            body = """
                # Lecture: {{title}}
                Date: {{date}} {{time}} | Course: {{folder}}

                ## Learning Objectives
                - [ ] 

                ## Key Topics
                - 

                ## Flashcards (Q::A)
                Term :: Definition

                ## Action Items
                - [ ] Review notes within 24 hours
            """.trimIndent()
        ),
        CustomTemplateExtension(
            id = "builtin_meeting",
            name = "Meeting Agenda",
            slashCommand = "/meeting",
            body = """
                # Meeting: {{title}}
                Date: {{date}} {{time}} | Workspace: {{folder}}

                ## Attendees
                - 

                ## Agenda
                1. 

                ## Decisions
                - 

                ## Action Items
                - [ ] Owner — Next step
            """.trimIndent()
        ),
        CustomTemplateExtension(
            id = "builtin_study_plan",
            name = "Study Plan",
            slashCommand = "/study",
            body = """
                # Study Plan: {{title}}
                Date: {{date}} | Subject: {{folder}}

                ## Focus Goal
                - 

                ## Study Tasks
                - [ ] Read & annotate core material
                - [ ] Summarize key takeaways
                - [ ] Practice active recall cards

                ## Reflection
                - What clicked: 
                - Needs review: 
            """.trimIndent()
        ),
        CustomTemplateExtension(
            id = "builtin_idea",
            name = "Brainstorm & Idea Map",
            slashCommand = "/idea",
            body = """
                # Idea: {{title}}
                Date: {{date}} | Space: {{folder}} #idea

                ## Spark / Problem
                - 

                ## Raw Ideas
                - 
                - 

                ## Pros & Risks
                - Upside: 
                - Constraint / Risk: 

                ## Next Experiment
                - [ ] Test smallest possible prototype
            """.trimIndent()
        ),
        CustomTemplateExtension(
            id = "builtin_project",
            name = "Project Brief",
            slashCommand = "/project",
            body = """
                # Project: {{title}}
                Date: {{date}} | Workspace: {{folder}} #work

                ## Goal & Success Metric
                - 

                ## Scope
                - In scope: 
                - Out of scope: 

                ## Milestones
                - [ ] Define spec
                - [ ] Build MVP
                - [ ] Review & ship

                ## Decisions & Open Questions
                - 
            """.trimIndent()
        )
    )

    private fun packToJson(pack: CustomExtensionPack): JSONObject {
        val templatesArray = JSONArray()
        for (tpl in pack.templates) {
            templatesArray.put(
                JSONObject().apply {
                    put("id", tpl.id)
                    put("name", tpl.name)
                    put("slashCommand", tpl.slashCommand)
                    put("body", tpl.body)
                }
            )
        }

        val aiActionsArray = JSONArray()
        for (action in pack.aiActions) {
            aiActionsArray.put(
                JSONObject().apply {
                    put("id", action.id)
                    put("label", action.label)
                    put("prompt", action.prompt)
                }
            )
        }

        return JSONObject().apply {
            put("id", pack.id)
            put("name", pack.name)
            put("description", pack.description)
            put("version", pack.version)
            put("enabled", pack.enabled)
            put("templates", templatesArray)
            put("aiActions", aiActionsArray)
        }
    }

    private fun jsonToPack(obj: JSONObject): Result<CustomExtensionPack> {
        val name = obj.safeString("name").trim()
        if (name.isBlank()) {
            return Result.failure(IllegalArgumentException("Extension pack 'name' must not be blank."))
        }

        val id = obj.safeString("id").trim().ifBlank { "pack_${slugify(name)}" }
        val description = obj.safeString("description").trim()
        val version = obj.safeString("version", "1.0").trim().ifBlank { "1.0" }
        val enabled = if (obj.isNull("enabled")) true else obj.optBoolean("enabled", true)

        val templates = mutableListOf<CustomTemplateExtension>()
        val templatesArray = obj.optJSONArray("templates")
        if (templatesArray != null) {
            for (i in 0 until templatesArray.length()) {
                val tObj = templatesArray.optJSONObject(i) ?: continue
                val tName = tObj.safeString("name").trim()
                val tBody = tObj.safeString("body")
                if (tName.isBlank() || tBody.isBlank()) continue
                val rawSlash = tObj.safeString("slashCommand").trim()
                val slashCommand = when {
                    rawSlash.isBlank() -> "/${slugify(tName)}"
                    rawSlash.startsWith("/") -> rawSlash
                    else -> "/$rawSlash"
                }
                val tId = tObj.safeString("id").trim().ifBlank { "${id}_tpl_${i + 1}" }
                templates.add(
                    CustomTemplateExtension(
                        id = tId,
                        name = tName,
                        slashCommand = slashCommand,
                        body = tBody
                    )
                )
            }
        }

        val aiActions = mutableListOf<CustomAiActionExtension>()
        val aiActionsArray = obj.optJSONArray("aiActions")
        if (aiActionsArray != null) {
            for (i in 0 until aiActionsArray.length()) {
                val aObj = aiActionsArray.optJSONObject(i) ?: continue
                val label = aObj.safeString("label").trim()
                val prompt = aObj.safeString("prompt").trim()
                if (label.isBlank() || prompt.isBlank()) continue
                val aId = aObj.safeString("id").trim().ifBlank { "${id}_ai_${i + 1}" }
                aiActions.add(
                    CustomAiActionExtension(
                        id = aId,
                        label = label,
                        prompt = prompt
                    )
                )
            }
        }

        return Result.success(
            CustomExtensionPack(
                id = id,
                name = name,
                description = description,
                version = version,
                enabled = enabled,
                templates = templates,
                aiActions = aiActions
            )
        )
    }

    private fun JSONObject.safeString(key: String, default: String = ""): String =
        if (isNull(key)) default else optString(key, default)

    private fun slugify(input: String): String =
        input.lowercase(Locale.ROOT)
            .replace(NON_ALNUM_REGEX, "_")
            .trim('_')
            .ifBlank { "custom" }
}
