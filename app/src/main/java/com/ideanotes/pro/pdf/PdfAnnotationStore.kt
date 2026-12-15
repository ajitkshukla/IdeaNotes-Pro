package com.ideanotes.pro.pdf

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object PdfAnnotationStore {

    fun sidecarFileForPdf(pdfFile: File): File =
        File(pdfFile.parentFile, "${pdfFile.name}.annotations.json")

    fun encodeJson(annotations: PdfDocumentAnnotations): String {
        val root = JSONObject()
        root.put("version", annotations.version)
        root.put("lastOpenedPage", annotations.lastOpenedPage)

        val strokesObj = JSONObject()
        for ((pageIndex, strokes) in annotations.strokesByPage) {
            if (strokes.isEmpty()) continue
            val arr = JSONArray()
            for (stroke in strokes) {
                val sObj = JSONObject()
                sObj.put("id", stroke.id)
                sObj.put("pageIndex", stroke.pageIndex)
                sObj.put("colorArgb", stroke.colorArgb)
                sObj.put("widthNorm", stroke.widthNorm.toDouble())
                sObj.put("isHighlighter", stroke.isHighlighter)
                sObj.put("isShape", stroke.isShape)
                sObj.put("shapeType", stroke.shapeType)
                val ptsArr = JSONArray()
                for (pt in stroke.points) {
                    val pObj = JSONObject()
                    pObj.put("nx", pt.nx.toDouble())
                    pObj.put("ny", pt.ny.toDouble())
                    pObj.put("pressure", pt.pressure.toDouble())
                    ptsArr.put(pObj)
                }
                sObj.put("points", ptsArr)
                arr.put(sObj)
            }
            strokesObj.put(pageIndex.toString(), arr)
        }
        root.put("strokesByPage", strokesObj)

        val notesObj = JSONObject()
        for ((pageIndex, notes) in annotations.stickyNotesByPage) {
            if (notes.isEmpty()) continue
            val arr = JSONArray()
            for (note in notes) {
                val nObj = JSONObject()
                nObj.put("id", note.id)
                nObj.put("pageIndex", note.pageIndex)
                nObj.put("nx", note.nx.toDouble())
                nObj.put("ny", note.ny.toDouble())
                nObj.put("text", note.text)
                nObj.put("colorArgb", note.colorArgb)
                nObj.put("isInlineBox", note.isInlineBox)
                nObj.put("widthNorm", note.widthNorm.toDouble())
                nObj.put("fontSizeSp", note.fontSizeSp.toDouble())
                arr.put(nObj)
            }
            notesObj.put(pageIndex.toString(), arr)
        }
        root.put("stickyNotesByPage", notesObj)

        val bookmarksArr = JSONArray()
        for (bm in annotations.bookmarks) {
            val bObj = JSONObject()
            bObj.put("pageIndex", bm.pageIndex)
            bObj.put("label", bm.label)
            bObj.put("createdAt", bm.createdAt)
            bookmarksArr.put(bObj)
        }
        root.put("bookmarks", bookmarksArr)

        return root.toString()
    }

    fun decodeJson(raw: String): PdfDocumentAnnotations {
        if (raw.isBlank()) return PdfDocumentAnnotations()
        return try {
            val root = JSONObject(raw)
            val version = root.optInt("version", 1)
            val lastOpenedPage = root.optInt("lastOpenedPage", 0).coerceAtLeast(0)

            val strokesByPage = mutableMapOf<Int, List<PdfPageStroke>>()
            val strokesObj = root.optJSONObject("strokesByPage")
            if (strokesObj != null) {
                val keys = strokesObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val pageIdx = key.toIntOrNull() ?: continue
                    val arr = strokesObj.optJSONArray(key) ?: continue
                    val pageStrokes = mutableListOf<PdfPageStroke>()
                    for (i in 0 until arr.length()) {
                        val sObj = arr.optJSONObject(i) ?: continue
                        try {
                            val id = sObj.optString("id", "")
                            if (id.isEmpty()) continue
                            val pIdx = sObj.optInt("pageIndex", pageIdx)
                            val colorArgb = sObj.optLong("colorArgb", 0xFF000000L)
                            val widthNorm = sObj.optDouble("widthNorm", 0.004).toFloat()
                            val isHighlighter = sObj.optBoolean("isHighlighter", false)
                            val isShape = sObj.optBoolean("isShape", false)
                            val shapeType = sObj.optString("shapeType", "")
                            val ptsArr = sObj.optJSONArray("points")
                            val points = mutableListOf<PdfNormPoint>()
                            if (ptsArr != null) {
                                for (j in 0 until ptsArr.length()) {
                                    val pObj = ptsArr.optJSONObject(j)
                                    if (pObj != null) {
                                        val nx = pObj.optDouble("nx", Double.NaN)
                                        val ny = pObj.optDouble("ny", Double.NaN)
                                        if (!nx.isNaN() && !ny.isNaN()) {
                                            val pressure = pObj.optDouble("pressure", 0.5).toFloat()
                                            points.add(PdfNormPoint(nx.toFloat(), ny.toFloat(), pressure))
                                        }
                                    }
                                }
                            }
                            pageStrokes.add(
                                PdfPageStroke(
                                    id = id,
                                    pageIndex = pIdx,
                                    points = points,
                                    colorArgb = colorArgb,
                                    widthNorm = widthNorm,
                                    isHighlighter = isHighlighter,
                                    isShape = isShape,
                                    shapeType = shapeType
                                )
                            )
                        } catch (_: Throwable) {
                            // Skip malformed stroke entry defensively
                        }
                    }
                    if (pageStrokes.isNotEmpty()) {
                        strokesByPage[pageIdx] = pageStrokes
                    }
                }
            }

            val stickyNotesByPage = mutableMapOf<Int, List<PdfStickyNote>>()
            val notesObj = root.optJSONObject("stickyNotesByPage")
            if (notesObj != null) {
                val keys = notesObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val pageIdx = key.toIntOrNull() ?: continue
                    val arr = notesObj.optJSONArray(key) ?: continue
                    val pageNotes = mutableListOf<PdfStickyNote>()
                    for (i in 0 until arr.length()) {
                        val nObj = arr.optJSONObject(i) ?: continue
                        try {
                            val id = nObj.optString("id", "")
                            if (id.isEmpty()) continue
                            val pIdx = nObj.optInt("pageIndex", pageIdx)
                            val nx = nObj.optDouble("nx", Double.NaN)
                            val ny = nObj.optDouble("ny", Double.NaN)
                            if (nx.isNaN() || ny.isNaN()) continue
                            val text = nObj.optString("text", "")
                            val colorArgb = nObj.optLong("colorArgb", 0xFFFFF59DL)
                            val isInlineBox = nObj.optBoolean("isInlineBox", false)
                            val rawWidthNorm = nObj.optDouble("widthNorm", 0.28).toFloat()
                            val widthNorm = if (rawWidthNorm.isFinite()) {
                                rawWidthNorm.coerceIn(0.12f, 0.90f)
                            } else {
                                0.28f
                            }
                            val rawFontSizeSp = nObj.optDouble("fontSizeSp", 13.0).toFloat()
                            val fontSizeSp = if (rawFontSizeSp.isFinite()) {
                                rawFontSizeSp.coerceIn(8f, 32f)
                            } else {
                                13f
                            }
                            pageNotes.add(
                                PdfStickyNote(
                                    id = id,
                                    pageIndex = pIdx,
                                    nx = nx.toFloat(),
                                    ny = ny.toFloat(),
                                    text = text,
                                    colorArgb = colorArgb,
                                    isInlineBox = isInlineBox,
                                    widthNorm = widthNorm,
                                    fontSizeSp = fontSizeSp
                                )
                            )
                        } catch (_: Throwable) {
                            // Skip malformed sticky note entry defensively
                        }
                    }
                    if (pageNotes.isNotEmpty()) {
                        stickyNotesByPage[pageIdx] = pageNotes
                    }
                }
            }

            val bookmarks = mutableListOf<PdfPageBookmark>()
            val bookmarksArr = root.optJSONArray("bookmarks")
            if (bookmarksArr != null) {
                for (i in 0 until bookmarksArr.length()) {
                    val bObj = bookmarksArr.optJSONObject(i) ?: continue
                    try {
                        val pageIdx = bObj.optInt("pageIndex", -1)
                        if (pageIdx < 0) continue
                        val label = bObj.optString("label", "")
                        val createdAt = bObj.optLong("createdAt", 0L)
                        bookmarks.add(PdfPageBookmark(pageIndex = pageIdx, label = label, createdAt = createdAt))
                    } catch (_: Throwable) {
                        // Skip malformed bookmark entry defensively
                    }
                }
            }

            PdfDocumentAnnotations(
                version = version,
                lastOpenedPage = lastOpenedPage,
                strokesByPage = strokesByPage,
                stickyNotesByPage = stickyNotesByPage,
                bookmarks = bookmarks
            )
        } catch (_: Throwable) {
            PdfDocumentAnnotations()
        }
    }

    fun load(pdfFile: File): PdfDocumentAnnotations {
        val sidecar = sidecarFileForPdf(pdfFile)
        if (!sidecar.exists() || !sidecar.isFile) return PdfDocumentAnnotations()
        return try {
            decodeJson(sidecar.readText(Charsets.UTF_8))
        } catch (_: Throwable) {
            PdfDocumentAnnotations()
        }
    }

    fun saveAtomic(pdfFile: File, annotations: PdfDocumentAnnotations) {
        val sidecar = sidecarFileForPdf(pdfFile)
        sidecar.parentFile?.mkdirs()
        val tmpFile = File(sidecar.parentFile, "${sidecar.name}.tmp")
        val payload = encodeJson(annotations)
        tmpFile.writeText(payload, Charsets.UTF_8)
        if (!tmpFile.renameTo(sidecar)) {
            tmpFile.copyTo(sidecar, overwrite = true)
            tmpFile.delete()
        }
    }
}
