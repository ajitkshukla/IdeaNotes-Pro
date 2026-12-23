package com.ideanotes.pro

import com.ideanotes.pro.data.AttachmentEntity
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.data.CanvasTableData
import com.ideanotes.pro.extensions.ExtensionPackCodec
import com.ideanotes.pro.extensions.TemplateEngine
import com.ideanotes.pro.ui.PreviewObjectsPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V399AllInOneTest {

    @Test
    fun previewObjectsPolicy_extractsPopulatedTextBoxesAndTablesAndSkipsEmpty() {
        val populatedTable = CanvasTableData.create(
            rows = 2,
            cols = 2,
            cellTexts = mapOf((0 to 0) to "Item", (0 to 1) to "Status", (1 to 0) to "Spec", (1 to 1) to "Done")
        )
        val emptyTable = CanvasTableData.create(3, 3)

        val attachments = listOf(
            AttachmentEntity(id = 1L, noteId = 10L, type = AttachmentType.TEXT_BOX.name, uriOrUrl = "   ", label = "Blank"),
            AttachmentEntity(id = 2L, noteId = 10L, type = AttachmentType.TEXT_BOX.name, uriOrUrl = "Key idea card", label = "Box"),
            AttachmentEntity(id = 3L, noteId = 10L, type = AttachmentType.TABLE.name, uriOrUrl = CanvasTableData.encode(emptyTable), label = "Empty"),
            AttachmentEntity(id = 4L, noteId = 10L, type = AttachmentType.TABLE.name, uriOrUrl = CanvasTableData.encode(populatedTable), label = "Roadmap"),
            AttachmentEntity(id = 5L, noteId = 10L, type = AttachmentType.TABLE.name, uriOrUrl = "{not json", label = "Bad"),
            AttachmentEntity(id = 6L, noteId = 10L, type = AttachmentType.IMAGE.name, uriOrUrl = "content://img", label = "Photo")
        )

        val extracted = PreviewObjectsPolicy.extract(attachments)
        assertFalse(extracted.isEmpty)
        assertEquals(listOf("Key idea card"), extracted.textBoxes)
        assertEquals(1, extracted.tables.size)
        assertEquals("Roadmap", extracted.tables.single().label)
        assertEquals("Done", extracted.tables.single().data.cells[1][1])
    }

    @Test
    fun previewObjectsPolicy_returnsEmptyWhenOnlyBlankObjectsExist() {
        val extracted = PreviewObjectsPolicy.extract(
            listOf(
                AttachmentEntity(id = 1L, noteId = 1L, type = AttachmentType.TEXT_BOX.name, uriOrUrl = "", label = "Box"),
                AttachmentEntity(id = 2L, noteId = 1L, type = AttachmentType.TABLE.name, uriOrUrl = CanvasTableData.encode(CanvasTableData.create(3, 3)), label = "Grid")
            )
        )
        assertTrue(extracted.isEmpty)
    }

    @Test
    fun builtInTemplates_expandIdeaAndProjectSlashCommands() {
        val templates = ExtensionPackCodec.builtInTemplates()
        val idea = TemplateEngine.expandTrailingSlashCommand(
            body = "/idea",
            templates = templates,
            noteTitle = "Study Copilot",
            folder = "Work",
            dateStr = "2026-12-22",
            timeStr = "20:15"
        )
        assertNotNull(idea)
        assertTrue(idea!!.contains("# Idea: Study Copilot"))
        assertTrue(idea.contains("#idea"))
        assertTrue(idea.contains("## Next Experiment"))

        val project = TemplateEngine.expandTrailingSlashCommand(
            body = "/project",
            templates = templates,
            noteTitle = "Q1 Launch",
            folder = "Work",
            dateStr = "2026-12-22",
            timeStr = "20:15"
        )
        assertNotNull(project)
        assertTrue(project!!.contains("# Project: Q1 Launch"))
        assertTrue(project.contains("#work"))
        assertTrue(project.contains("- [ ] Define spec"))
    }
}
