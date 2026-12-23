package com.ideanotes.pro.ui

import com.ideanotes.pro.data.AttachmentEntity
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.data.CanvasTableData

internal data class PreviewTableItem(
    val id: Long,
    val label: String,
    val data: CanvasTableData
)

internal data class PreviewObjectsContent(
    val textBoxes: List<String>,
    val tables: List<PreviewTableItem>
) {
    val isEmpty: Boolean get() = textBoxes.isEmpty() && tables.isEmpty()
}

internal object PreviewObjectsPolicy {
    fun extract(attachments: List<AttachmentEntity>): PreviewObjectsContent {
        val boxes = mutableListOf<String>()
        val tables = mutableListOf<PreviewTableItem>()
        for (att in attachments) {
            when {
                att.type.equals(AttachmentType.TEXT_BOX.name, ignoreCase = true) -> {
                    val trimmed = att.uriOrUrl.trim()
                    if (trimmed.isNotEmpty()) {
                        boxes += trimmed
                    }
                }
                att.type.equals(AttachmentType.TABLE.name, ignoreCase = true) -> {
                    val decoded = CanvasTableData.decode(att.uriOrUrl)
                    val hasContent = decoded.cells.any { row -> row.any { it.isNotBlank() } }
                    if (hasContent) {
                        tables += PreviewTableItem(
                            id = att.id,
                            label = att.label.ifBlank { "Table (${decoded.rows}×${decoded.cols})" },
                            data = decoded
                        )
                    }
                }
            }
        }
        return PreviewObjectsContent(textBoxes = boxes, tables = tables)
    }
}
