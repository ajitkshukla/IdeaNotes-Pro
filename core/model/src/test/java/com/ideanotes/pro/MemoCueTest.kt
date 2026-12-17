package com.ideanotes.pro

import com.ideanotes.pro.ink.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class MemoCueTest {
    private val plain = InkStroke(7L, 3f, points = listOf(InkPoint(10f, 25f, 1000L)))
    private val cue = MemoCue("voice_12345678901234567890.m4a", 750)
    private val linked = plain.copy(memoCue = cue)

    @Test fun mixedInkAndOldFormatsKeepTimingOptional() {
        val strokes = listOf(plain, linked, linked.copy(isShape = true, memoCue = cue.copy(offsetMs = 0)),
            linked.copy(isHighlighter = true, memoCue = cue.copy(offsetMs = Int.MAX_VALUE)))
        val json = StrokeJsonCodec.encode(strokes)
        val root = JSONObject(json)
        assertEquals(1, root.getInt("v"))
        val array = root.getJSONArray("strokes")
        assertFalse(array.getJSONObject(0).has("memo"))
        assertFalse(array.getJSONObject(0).has("ms"))
        assertEquals(strokes, StrokeJsonCodec.decode(json))
        assertEquals(strokes, StrokeJsonCodec.decode(array.toString()))
    }

    @Test fun unsafeFileNamesAndNegativeOffsetsAreNeverWritten() {
        val invalid = listOf("../voice_1.m4a", "voice_x/a.m4a", "voice_x\\a.m4a", "voice_.m4a",
            "voice_file.mp3", "voice_a\u0000.m4a", "voice_" + "a".repeat(65) + ".m4a",
            "voice_a.m4a?secret", "content://example/voice_a.m4a", "voice_1.m4a\n")
        val strokes = invalid.map { plain.copy(memoCue = MemoCue(it, 0)) } +
            plain.copy(memoCue = cue.copy(offsetMs = -1))
        val json = StrokeJsonCodec.encode(strokes)
        assertFalse(json.contains("memo"))
        assertFalse(json.contains("\"ms\""))
        assertEquals(List(strokes.size) { plain }, StrokeJsonCodec.decode(json))
    }

    @Test fun malformedIncomingCuesAreIgnoredWithoutLosingInk() {
        val root = JSONObject(StrokeJsonCodec.encode(listOf(linked, linked)))
        val first = root.getJSONArray("strokes").getJSONObject(0)
        for (ms in listOf(-1, 4.75, "13", true, JSONObject.NULL, 4294967296L)) {
            first.put("ms", ms)
            assertEquals(listOf(plain, linked), StrokeJsonCodec.decode(root.toString()))
        }
        first.put("ms", 250).put("memo", "voice_../x.m4a")
        assertEquals(listOf(plain, linked), StrokeJsonCodec.decode(root.toString()))
        first.remove("memo")
        assertEquals(listOf(plain, linked), StrokeJsonCodec.decode(root.toString()))
    }

    @Test fun editingAndUndoPreserveOriginalMemoAssociation() {
        val engine = InkEngine()
        engine.load(listOf(linked))
        assertTrue(engine.translateStrokes(setOf(0), 10f, -8f))
        assertTrue(engine.recolorStrokes(setOf(0), 123L))
        assertEquals(1, engine.lockPendingOcrStrokesAsInk())
        assertTrue(engine.strokes.single().isDrawing)
        assertEquals(1, engine.deleteStrokes(setOf(0)))
        assertTrue(engine.undo())
        assertEquals(cue, engine.strokes.single().memoCue)
        assertTrue(engine.redo())
        assertTrue(engine.strokes.isEmpty())
        assertTrue(engine.undo())
        val restored = StrokeJsonCodec.decode(StrokeJsonCodec.encode(engine.strokes)).single()
        assertEquals(cue, restored.memoCue)
        assertEquals(1000L, restored.points.single().timestamp)
    }
}
