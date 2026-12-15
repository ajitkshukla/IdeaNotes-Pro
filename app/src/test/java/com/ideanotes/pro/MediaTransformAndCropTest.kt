package com.ideanotes.pro

import com.ideanotes.pro.cloud.BackupCodec
import com.ideanotes.pro.data.AttachmentEntity
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.data.InMemoryNoteRepository
import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.media.CropRect
import com.ideanotes.pro.media.ImageTransformHelper
import com.ideanotes.pro.ui.ImageCardInteractionHelper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaTransformAndCropTest {

    // --- CropRect tests ---

    @Test
    fun cropRect_normalized_preservesValidRect() {
        val rect = CropRect(left = 0.1f, top = 0.2f, right = 0.85f, bottom = 0.9f)
        val norm = rect.normalized()

        assertEquals(0.1f, norm.left, 1e-5f)
        assertEquals(0.2f, norm.top, 1e-5f)
        assertEquals(0.85f, norm.right, 1e-5f)
        assertEquals(0.9f, norm.bottom, 1e-5f)
        assertFalse(norm.isFullImage())
    }

    @Test
    fun cropRect_normalized_clampsOutOfBoundsAndSwapsInvertedEdges() {
        val outOfBounds = CropRect(left = -0.5f, top = -1.2f, right = 1.7f, bottom = 2.5f).normalized()
        assertEquals(0f, outOfBounds.left, 1e-5f)
        assertEquals(0f, outOfBounds.top, 1e-5f)
        assertEquals(1f, outOfBounds.right, 1e-5f)
        assertEquals(1f, outOfBounds.bottom, 1e-5f)
        assertTrue(outOfBounds.isFullImage())

        val inverted = CropRect(left = 0.8f, top = 0.9f, right = 0.2f, bottom = 0.3f).normalized()
        assertEquals(0.2f, inverted.left, 1e-5f)
        assertEquals(0.3f, inverted.top, 1e-5f)
        assertEquals(0.8f, inverted.right, 1e-5f)
        assertEquals(0.9f, inverted.bottom, 1e-5f)
    }

    @Test
    fun cropRect_normalized_enforcesMinimumSpanAtAllEdges() {
        val tinyMiddle = CropRect(left = 0.4f, top = 0.4f, right = 0.42f, bottom = 0.41f).normalized()
        assertTrue(tinyMiddle.right - tinyMiddle.left >= CropRect.MIN_CROP_SPAN - 1e-5f)
        assertTrue(tinyMiddle.bottom - tinyMiddle.top >= CropRect.MIN_CROP_SPAN - 1e-5f)
        assertEquals(0.4f, tinyMiddle.left, 1e-5f)
        assertEquals(0.55f, tinyMiddle.right, 1e-5f)

        val tinyBottomRight = CropRect(left = 0.96f, top = 0.98f, right = 0.99f, bottom = 1.0f).normalized()
        assertEquals(0.85f, tinyBottomRight.left, 1e-5f)
        assertEquals(1.0f, tinyBottomRight.right, 1e-5f)
        assertEquals(0.85f, tinyBottomRight.top, 1e-5f)
        assertEquals(1.0f, tinyBottomRight.bottom, 1e-5f)

        val nonFinite = CropRect(Float.NaN, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY, Float.NaN).normalized()
        assertEquals(0f, nonFinite.left, 1e-5f)
        assertEquals(0f, nonFinite.top, 1e-5f)
        assertEquals(1f, nonFinite.right, 1e-5f)
        assertEquals(1f, nonFinite.bottom, 1e-5f)
    }

    // --- Position & Size clamping tests ---

    @Test
    fun clampPosition_enforcesHorizontalBoundsAndNonNegativeY() {
        assertEquals(120f to 340f, ImageTransformHelper.clampPosition(120f, 340f, maxWidthPx = 800f))
        assertEquals(0f to 0f, ImageTransformHelper.clampPosition(-50f, -20f, maxWidthPx = 800f))
        assertEquals(800f to 1500f, ImageTransformHelper.clampPosition(1200f, 1500f, maxWidthPx = 800f))
        assertEquals(0f to 0f, ImageTransformHelper.clampPosition(100f, -10f, maxWidthPx = -200f))
        assertEquals(0f to 0f, ImageTransformHelper.clampPosition(Float.NaN, Float.POSITIVE_INFINITY, maxWidthPx = 800f))
    }

    @Test
    fun clampSizeDp_enforcesDefaultAndCustomBounds() {
        assertEquals(320f to 240f, ImageTransformHelper.clampSizeDp(320f, 240f))
        assertEquals(100f to 80f, ImageTransformHelper.clampSizeDp(20f, 10f))
        assertEquals(900f to 720f, ImageTransformHelper.clampSizeDp(1400f, 1000f))
        assertEquals(
            200f to 150f,
            ImageTransformHelper.clampSizeDp(120f, 500f, minW = 200f, maxW = 400f, minH = 100f, maxH = 150f)
        )
        assertEquals(320f to 240f, ImageTransformHelper.clampSizeDp(Float.NaN, Float.NEGATIVE_INFINITY))
    }

    // --- InMemoryNoteRepository.updateAttachment tests ---

    @Test
    fun inMemoryRepository_updateAttachment_persistsPositionSizeAndCrop() = runTest {
        val repo = InMemoryNoteRepository()
        val noteId = repo.insertNote(
            NoteEntity(title = "Sketch Note", body = "Diagram attached", updatedAt = 1000L)
        )
        val attachmentId = repo.insertAttachment(
            AttachmentEntity(
                noteId = noteId,
                type = AttachmentType.IMAGE.name,
                uriOrUrl = "content://media/external/images/42",
                label = "diagram.png",
                createdAt = 1100L
            )
        )

        val initial = repo.observeAttachments(noteId).first().single()
        assertEquals(-1f, initial.posX, 1e-5f)
        assertEquals(-1f, initial.posY, 1e-5f)
        assertEquals(320f, initial.widthDp, 1e-5f)
        assertEquals(240f, initial.heightDp, 1e-5f)
        assertEquals(0f, initial.cropLeft, 1e-5f)
        assertEquals(0f, initial.cropTop, 1e-5f)
        assertEquals(1f, initial.cropRight, 1e-5f)
        assertEquals(1f, initial.cropBottom, 1e-5f)

        val updatedEntity = initial.copy(
            posX = 148.5f,
            posY = 260f,
            widthDp = 480f,
            heightDp = 360f,
            cropLeft = 0.1f,
            cropTop = 0.15f,
            cropRight = 0.9f,
            cropBottom = 0.85f
        )
        repo.updateAttachment(updatedEntity)

        val reloaded = repo.observeAttachments(noteId).first().single()
        assertEquals(attachmentId, reloaded.id)
        assertEquals(148.5f, reloaded.posX, 1e-5f)
        assertEquals(260f, reloaded.posY, 1e-5f)
        assertEquals(480f, reloaded.widthDp, 1e-5f)
        assertEquals(360f, reloaded.heightDp, 1e-5f)
        assertEquals(0.1f, reloaded.cropLeft, 1e-5f)
        assertEquals(0.15f, reloaded.cropTop, 1e-5f)
        assertEquals(0.9f, reloaded.cropRight, 1e-5f)
        assertEquals(0.85f, reloaded.cropBottom, 1e-5f)

        // Updating a non-existent attachment ID is a safe no-op
        repo.updateAttachment(updatedEntity.copy(id = 9999L, label = "Ghost"))
        assertEquals(1, repo.getAllAttachmentsSnapshot().size)
    }

    // --- BackupCodec round-trip & legacy compatibility tests ---

    @Test
    fun backupCodec_roundTrip_preservesAttachmentTransformAndCropFields() {
        val notes = listOf(
            NoteEntity(
                id = 1L,
                title = "Board Notes",
                body = "Cropped whiteboard photo",
                inkStrokesJson = "[]",
                updatedAt = 1700001000000L
            )
        )
        val attachments = listOf(
            AttachmentEntity(
                id = 5L,
                noteId = 1L,
                type = AttachmentType.IMAGE.name,
                uriOrUrl = "file:///data/user/0/com.ideanotes.pro/files/cropped_images/crop_1.png",
                label = "Whiteboard",
                createdAt = 1700001000500L,
                posX = 215.25f,
                posY = 410.5f,
                widthDp = 520f,
                heightDp = 390f,
                cropLeft = 0.12f,
                cropTop = 0.08f,
                cropRight = 0.88f,
                cropBottom = 0.92f
            )
        )

        val json = BackupCodec.encode(notes, attachments, exportedAt = 1700002000000L)
        val decoded = BackupCodec.decode(json)

        assertEquals(notes, decoded.notes)
        assertEquals(1, decoded.attachments.size)
        val restored = decoded.attachments.single()
        assertEquals(attachments.single(), restored)
        assertEquals(215.25f, restored.posX, 1e-4f)
        assertEquals(410.5f, restored.posY, 1e-4f)
        assertEquals(520f, restored.widthDp, 1e-4f)
        assertEquals(390f, restored.heightDp, 1e-4f)
        assertEquals(0.12f, restored.cropLeft, 1e-4f)
        assertEquals(0.08f, restored.cropTop, 1e-4f)
        assertEquals(0.88f, restored.cropRight, 1e-4f)
        assertEquals(0.92f, restored.cropBottom, 1e-4f)

        val metadata = BackupCodec.inspect(json).getOrThrow()
        assertTrue(metadata.checksumVerified)
        assertEquals(1, metadata.attachmentCount)
    }

    @Test
    fun backupCodec_legacyV134JsonWithoutTransformFields_decodesWithDefaultsAndValidChecksum() {
        val legacyNote = NoteEntity(
            id = 7L,
            title = "Legacy v1.3.4 Note",
            body = "Created before image positioning/cropping existed.",
            inkStrokesJson = "[]",
            updatedAt = 1700000000000L
        )
        val legacyAttachment = AttachmentEntity(
            id = 21L,
            noteId = 7L,
            type = AttachmentType.IMAGE.name,
            uriOrUrl = "content://media/external/images/7",
            label = "Legacy Photo",
            createdAt = 1700000000100L
        )
        val expectedChecksum = BackupCodec.computeChecksum(listOf(legacyNote), listOf(legacyAttachment))

        // Build a v1.3.4 payload strictly omitting posX, posY, widthDp, heightDp, crop*
        val legacyJson = JSONObject().apply {
            put("app", BackupCodec.APP_IDENTIFIER)
            put("schemaVersion", 1)
            put("exportedAt", 1700000000500L)
            put("noteCount", 1)
            put("attachmentCount", 1)
            put("checksum", expectedChecksum)
            put(
                "notes",
                JSONArray().put(
                    JSONObject().apply {
                        put("id", legacyNote.id)
                        put("title", legacyNote.title)
                        put("body", legacyNote.body)
                        put("inkStrokesJson", legacyNote.inkStrokesJson)
                        put("updatedAt", legacyNote.updatedAt)
                    }
                )
            )
            put(
                "attachments",
                JSONArray().put(
                    JSONObject().apply {
                        put("id", legacyAttachment.id)
                        put("noteId", legacyAttachment.noteId)
                        put("type", legacyAttachment.type)
                        put("uriOrUrl", legacyAttachment.uriOrUrl)
                        put("label", legacyAttachment.label)
                        put("createdAt", legacyAttachment.createdAt)
                    }
                )
            )
        }.toString(2)

        val decoded = BackupCodec.decode(legacyJson)
        assertEquals(1, decoded.notes.size)
        assertEquals(1, decoded.attachments.size)

        val restored = decoded.attachments.single()
        assertEquals(legacyAttachment.id, restored.id)
        assertEquals(legacyAttachment.uriOrUrl, restored.uriOrUrl)
        assertEquals(-1f, restored.posX, 1e-5f)
        assertEquals(-1f, restored.posY, 1e-5f)
        assertEquals(320f, restored.widthDp, 1e-5f)
        assertEquals(240f, restored.heightDp, 1e-5f)
        assertEquals(0f, restored.cropLeft, 1e-5f)
        assertEquals(0f, restored.cropTop, 1e-5f)
        assertEquals(1f, restored.cropRight, 1e-5f)
        assertEquals(1f, restored.cropBottom, 1e-5f)

        val metadata = BackupCodec.inspect(legacyJson).getOrThrow()
        assertTrue(metadata.checksumVerified)
        assertEquals(1, metadata.noteCount)
        assertEquals(1, metadata.attachmentCount)
    }

    // --- ImageCardInteractionHelper (window-space resize, drag & live-bounds hit-test) ---

    @Test
    fun imageCardInteractionHelper_computeResizedSizeDp_scalesOneToOneAndClamps() {
        // 1-to-1 window-space delta at density = 2.0f (+100px = +50dp, -60px = -30dp)
        val (w1, h1) = ImageCardInteractionHelper.computeResizedSizeDp(
            startWidthDp = 320f,
            startHeightDp = 240f,
            totalDxPx = 100f,
            totalDyPx = -60f,
            density = 2f
        )
        assertEquals(370f, w1, 1e-4f)
        assertEquals(210f, h1, 1e-4f)

        // Clamps to safe minimum card dimensions (160dp x 120dp) so top pill and resize grip never overlap
        val (minW, minH) = ImageCardInteractionHelper.computeResizedSizeDp(
            startWidthDp = 200f,
            startHeightDp = 150f,
            totalDxPx = -500f,
            totalDyPx = -500f,
            density = 2f
        )
        assertEquals(ImageCardInteractionHelper.MIN_CARD_WIDTH_DP, minW, 1e-4f)
        assertEquals(ImageCardInteractionHelper.MIN_CARD_HEIGHT_DP, minH, 1e-4f)

        // Clamps to maximum bounds (900dp x 720dp)
        val (maxW, maxH) = ImageCardInteractionHelper.computeResizedSizeDp(
            startWidthDp = 800f,
            startHeightDp = 650f,
            totalDxPx = 600f,
            totalDyPx = 600f,
            density = 2f
        )
        assertEquals(ImageTransformHelper.DEFAULT_MAX_WIDTH_DP, maxW, 1e-4f)
        assertEquals(ImageTransformHelper.DEFAULT_MAX_HEIGHT_DP, maxH, 1e-4f)

        // Guards non-finite inputs and invalid density
        val (safeW, safeH) = ImageCardInteractionHelper.computeResizedSizeDp(
            startWidthDp = 300f,
            startHeightDp = 220f,
            totalDxPx = Float.NaN,
            totalDyPx = Float.POSITIVE_INFINITY,
            density = 0f
        )
        assertEquals(300f, safeW, 1e-4f)
        assertEquals(220f, safeH, 1e-4f)
    }

    @Test
    fun imageCardInteractionHelper_computeStepResizedSizeDp_appliesPlusMinusStepAndClamps() {
        val (grownW, grownH) = ImageCardInteractionHelper.computeStepResizedSizeDp(
            currentWidthDp = 320f,
            currentHeightDp = 240f,
            deltaDp = ImageCardInteractionHelper.STEP_RESIZE_DP
        )
        assertEquals(360f, grownW, 1e-4f)
        assertEquals(280f, grownH, 1e-4f)

        val (shrunkW, shrunkH) = ImageCardInteractionHelper.computeStepResizedSizeDp(
            currentWidthDp = 170f,
            currentHeightDp = 130f,
            deltaDp = -ImageCardInteractionHelper.STEP_RESIZE_DP
        )
        assertEquals(ImageCardInteractionHelper.MIN_CARD_WIDTH_DP, shrunkW, 1e-4f)
        assertEquals(ImageCardInteractionHelper.MIN_CARD_HEIGHT_DP, shrunkH, 1e-4f)
    }

    @Test
    fun imageCardInteractionHelper_computeDraggedPositionPx_usesTotalDeltaAndClampsToCanvas() {
        val (x1, y1) = ImageCardInteractionHelper.computeDraggedPositionPx(
            startX = 100f,
            startY = 200f,
            totalDxPx = 150f,
            totalDyPx = -50f,
            cardWidthPx = 400f,
            canvasWidthPx = 1000f
        )
        assertEquals(250f, x1, 1e-4f)
        assertEquals(150f, y1, 1e-4f)

        // Clamps to right edge (canvasWidthPx - cardWidthPx) and non-negative Y
        val (x2, y2) = ImageCardInteractionHelper.computeDraggedPositionPx(
            startX = 400f,
            startY = 50f,
            totalDxPx = 500f,
            totalDyPx = -200f,
            cardWidthPx = 400f,
            canvasWidthPx = 1000f
        )
        assertEquals(600f, x2, 1e-4f)
        assertEquals(0f, y2, 1e-4f)
    }

    @Test
    fun imageCardInteractionHelper_controlHandleAndCardBoundsHitTests_matchLiveRect() {
        val density = 2f
        val left = 100f
        val top = 200f
        val right = 740f // 320dp * 2
        val bottom = 680f // 240dp * 2

        // Bottom-right 64dp x 64dp resize zone (128px) + 16px outer margin
        assertTrue(
            ImageCardInteractionHelper.isPointInImageControlHandle(
                docX = right - 10f,
                docY = bottom - 10f,
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                density = density
            )
        )
        assertTrue(
            ImageCardInteractionHelper.isPointInImageControlHandle(
                docX = right + 14f,
                docY = bottom + 14f,
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                density = density
            )
        )
        assertFalse(
            ImageCardInteractionHelper.isPointInImageControlHandle(
                docX = right + 20f,
                docY = bottom + 20f,
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                density = density
            )
        )

        // Top-right 160dp x 54dp control pill zone (320px x 108px)
        assertTrue(
            ImageCardInteractionHelper.isPointInImageControlHandle(
                docX = right - 300f,
                docY = top + 40f,
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                density = density
            )
        )

        // Center of the card is inside the card (for Move mode) but NOT a control handle
        assertFalse(
            ImageCardInteractionHelper.isPointInImageControlHandle(
                docX = 350f,
                docY = 440f,
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                density = density
            )
        )
        assertTrue(
            ImageCardInteractionHelper.isPointInsideCard(
                docX = 350f,
                docY = 440f,
                left = left,
                top = top,
                right = right,
                bottom = bottom
            )
        )
        assertFalse(
            ImageCardInteractionHelper.isPointInsideCard(
                docX = 50f,
                docY = 100f,
                left = left,
                top = top,
                right = right,
                bottom = bottom
            )
        )
    }

    @Test
    fun imageCardInteractionHelper_localControlZones_remainDisjointAtMinimumCardSize() {
        val density = 2f
        val minW = ImageCardInteractionHelper.MIN_CARD_WIDTH_DP * density // 320px
        val minH = ImageCardInteractionHelper.MIN_CARD_HEIGHT_DP * density // 240px

        // Bottom-right corner is in control zone (resize handle)
        assertTrue(
            ImageCardInteractionHelper.isCardLocalPointInControlZone(
                localX = minW - 10f,
                localY = minH - 10f,
                cardWidthPx = minW,
                cardHeightPx = minH,
                density = density
            )
        )
        // Top-right pill is in control zone
        assertTrue(
            ImageCardInteractionHelper.isCardLocalPointInControlZone(
                localX = minW - 20f,
                localY = 20f,
                cardWidthPx = minW,
                cardHeightPx = minH,
                density = density
            )
        )
        // Middle vertical band between top pill (<= 104px) and bottom resize corner (>= 128px) is draggable
        assertFalse(
            ImageCardInteractionHelper.isCardLocalPointInControlZone(
                localX = minW - 20f,
                localY = 116f,
                cardWidthPx = minW,
                cardHeightPx = minH,
                density = density
            )
        )
        // Left-center of card is draggable
        assertFalse(
            ImageCardInteractionHelper.isCardLocalPointInControlZone(
                localX = 40f,
                localY = 120f,
                cardWidthPx = minW,
                cardHeightPx = minH,
                density = density
            )
        )
    }

    // --- Word-style 1-side edge stretch & selected control zone tests ---

    @Test
    fun imageCardInteractionHelper_computeEdgeResize_rightEdgeStretchesWidthOnly() {
        val result = ImageCardInteractionHelper.computeEdgeResize(
            edge = ImageCardInteractionHelper.ResizeEdge.RIGHT,
            startX = 120f,
            startY = 200f,
            startWidthDp = 300f,
            startHeightDp = 240f,
            totalDxPx = 100f, // +50dp at density 2f
            totalDyPx = 200f, // ignored for RIGHT edge
            density = 2f,
            canvasWidthPx = 1200f
        )

        assertEquals(120f, result.posX, 1e-4f)
        assertEquals(200f, result.posY, 1e-4f)
        assertEquals(350f, result.widthDp, 1e-4f)
        assertEquals(240f, result.heightDp, 1e-4f)
    }

    @Test
    fun imageCardInteractionHelper_computeEdgeResize_leftEdgeAnchorsRightEdge() {
        val density = 2f
        val startX = 200f
        val startW = 300f
        val originalRightPx = startX + startW * density // 800px

        // Drag left by 100px (-50dp dx -> +50dp width, posX shifts left by 100px)
        val stretched = ImageCardInteractionHelper.computeEdgeResize(
            edge = ImageCardInteractionHelper.ResizeEdge.LEFT,
            startX = startX,
            startY = 180f,
            startWidthDp = startW,
            startHeightDp = 220f,
            totalDxPx = -100f,
            totalDyPx = 150f, // ignored for LEFT edge
            density = density,
            canvasWidthPx = 1200f
        )
        assertEquals(100f, stretched.posX, 1e-4f)
        assertEquals(180f, stretched.posY, 1e-4f)
        assertEquals(350f, stretched.widthDp, 1e-4f)
        assertEquals(220f, stretched.heightDp, 1e-4f)
        assertEquals(originalRightPx, stretched.posX + stretched.widthDp * density, 1e-4f)

        // Drag right by 80px (+40dp dx -> -40dp width, posX shifts right by 80px)
        val shrunk = ImageCardInteractionHelper.computeEdgeResize(
            edge = ImageCardInteractionHelper.ResizeEdge.LEFT,
            startX = startX,
            startY = 180f,
            startWidthDp = startW,
            startHeightDp = 220f,
            totalDxPx = 80f,
            totalDyPx = -90f,
            density = density,
            canvasWidthPx = 1200f
        )
        assertEquals(280f, shrunk.posX, 1e-4f)
        assertEquals(180f, shrunk.posY, 1e-4f)
        assertEquals(260f, shrunk.widthDp, 1e-4f)
        assertEquals(220f, shrunk.heightDp, 1e-4f)
        assertEquals(originalRightPx, shrunk.posX + shrunk.widthDp * density, 1e-4f)
    }

    @Test
    fun imageCardInteractionHelper_computeEdgeResize_bottomEdgeStretchesHeightOnly() {
        val result = ImageCardInteractionHelper.computeEdgeResize(
            edge = ImageCardInteractionHelper.ResizeEdge.BOTTOM,
            startX = 90f,
            startY = 150f,
            startWidthDp = 320f,
            startHeightDp = 240f,
            totalDxPx = -140f, // ignored for BOTTOM edge
            totalDyPx = 120f,  // +60dp at density 2f
            density = 2f,
            canvasWidthPx = 1200f
        )

        assertEquals(90f, result.posX, 1e-4f)
        assertEquals(150f, result.posY, 1e-4f)
        assertEquals(320f, result.widthDp, 1e-4f)
        assertEquals(300f, result.heightDp, 1e-4f)
    }

    @Test
    fun imageCardInteractionHelper_computeEdgeResize_topEdgeAnchorsBottomEdge() {
        val density = 2f
        val startY = 300f
        val startH = 240f
        val originalBottomPx = startY + startH * density // 780px

        // Drag up by 100px (-50dp dy -> +50dp height, posY shifts up by 100px)
        val stretched = ImageCardInteractionHelper.computeEdgeResize(
            edge = ImageCardInteractionHelper.ResizeEdge.TOP,
            startX = 110f,
            startY = startY,
            startWidthDp = 320f,
            startHeightDp = startH,
            totalDxPx = 220f, // ignored for TOP edge
            totalDyPx = -100f,
            density = density,
            canvasWidthPx = 1200f
        )
        assertEquals(110f, stretched.posX, 1e-4f)
        assertEquals(200f, stretched.posY, 1e-4f)
        assertEquals(320f, stretched.widthDp, 1e-4f)
        assertEquals(290f, stretched.heightDp, 1e-4f)
        assertEquals(originalBottomPx, stretched.posY + stretched.heightDp * density, 1e-4f)

        // Drag down by 80px (+40dp dy -> -40dp height, posY shifts down by 80px)
        val shrunk = ImageCardInteractionHelper.computeEdgeResize(
            edge = ImageCardInteractionHelper.ResizeEdge.TOP,
            startX = 110f,
            startY = startY,
            startWidthDp = 320f,
            startHeightDp = startH,
            totalDxPx = -50f,
            totalDyPx = 80f,
            density = density,
            canvasWidthPx = 1200f
        )
        assertEquals(110f, shrunk.posX, 1e-4f)
        assertEquals(380f, shrunk.posY, 1e-4f)
        assertEquals(320f, shrunk.widthDp, 1e-4f)
        assertEquals(200f, shrunk.heightDp, 1e-4f)
        assertEquals(originalBottomPx, shrunk.posY + shrunk.heightDp * density, 1e-4f)
    }

    @Test
    fun imageCardInteractionHelper_computeEdgeResize_bottomRightAndMinMaxClamping() {
        val density = 2f

        // BOTTOM_RIGHT resizes both width and height while keeping posX/posY unchanged
        val corner = ImageCardInteractionHelper.computeEdgeResize(
            edge = ImageCardInteractionHelper.ResizeEdge.BOTTOM_RIGHT,
            startX = 140f,
            startY = 260f,
            startWidthDp = 320f,
            startHeightDp = 240f,
            totalDxPx = 100f,
            totalDyPx = -60f,
            density = density,
            canvasWidthPx = 1200f
        )
        assertEquals(140f, corner.posX, 1e-4f)
        assertEquals(260f, corner.posY, 1e-4f)
        assertEquals(370f, corner.widthDp, 1e-4f)
        assertEquals(210f, corner.heightDp, 1e-4f)

        // Min clamping on RIGHT and BOTTOM
        val minRight = ImageCardInteractionHelper.computeEdgeResize(
            edge = ImageCardInteractionHelper.ResizeEdge.RIGHT,
            startX = 50f,
            startY = 50f,
            startWidthDp = 200f,
            startHeightDp = 180f,
            totalDxPx = -500f,
            totalDyPx = 0f,
            density = density,
            canvasWidthPx = 1200f
        )
        assertEquals(ImageCardInteractionHelper.MIN_CARD_WIDTH_DP, minRight.widthDp, 1e-4f)
        assertEquals(180f, minRight.heightDp, 1e-4f)

        val minBottom = ImageCardInteractionHelper.computeEdgeResize(
            edge = ImageCardInteractionHelper.ResizeEdge.BOTTOM,
            startX = 50f,
            startY = 50f,
            startWidthDp = 200f,
            startHeightDp = 180f,
            totalDxPx = 0f,
            totalDyPx = -500f,
            density = density,
            canvasWidthPx = 1200f
        )
        assertEquals(200f, minBottom.widthDp, 1e-4f)
        assertEquals(ImageCardInteractionHelper.MIN_CARD_HEIGHT_DP, minBottom.heightDp, 1e-4f)

        // Max clamping on LEFT (posX clamps at >= 0f while right edge stays anchored at 1760px)
        // and TOP (posY clamps at >= 0f while bottom edge stays anchored at 1400px)
        val maxLeft = ImageCardInteractionHelper.computeEdgeResize(
            edge = ImageCardInteractionHelper.ResizeEdge.LEFT,
            startX = 60f,
            startY = 100f,
            startWidthDp = 850f,
            startHeightDp = 240f,
            totalDxPx = -600f,
            totalDyPx = 0f,
            density = density,
            canvasWidthPx = 1200f
        )
        assertEquals(880f, maxLeft.widthDp, 1e-4f)
        assertEquals(0f, maxLeft.posX, 1e-4f)
        assertEquals(1760f, maxLeft.posX + maxLeft.widthDp * density, 1e-4f)

        val maxTop = ImageCardInteractionHelper.computeEdgeResize(
            edge = ImageCardInteractionHelper.ResizeEdge.TOP,
            startX = 100f,
            startY = 40f,
            startWidthDp = 320f,
            startHeightDp = 680f,
            totalDxPx = 0f,
            totalDyPx = -600f,
            density = density,
            canvasWidthPx = 1200f
        )
        assertEquals(700f, maxTop.heightDp, 1e-4f)
        assertEquals(0f, maxTop.posY, 1e-4f)
        assertEquals(1400f, maxTop.posY + maxTop.heightDp * density, 1e-4f)
    }

    @Test
    fun imageCardInteractionHelper_selectedControlZone_coversAllEdgeHandlesAndLeavesCenterDraggable() {
        val density = 2f
        val cardW = 320f * density // 640px
        val cardH = 240f * density // 480px

        // Center of the card remains draggable
        assertFalse(
            ImageCardInteractionHelper.isCardLocalPointInSelectedControlZone(
                localX = cardW / 2f,
                localY = cardH / 2f,
                cardWidthPx = cardW,
                cardHeightPx = cardH,
                density = density
            )
        )
        // Left, right, top, bottom edge handles are in selected control zone
        assertTrue(
            ImageCardInteractionHelper.isCardLocalPointInSelectedControlZone(
                localX = 10f,
                localY = cardH / 2f,
                cardWidthPx = cardW,
                cardHeightPx = cardH,
                density = density
            )
        )
        assertTrue(
            ImageCardInteractionHelper.isCardLocalPointInSelectedControlZone(
                localX = cardW - 10f,
                localY = cardH / 2f,
                cardWidthPx = cardW,
                cardHeightPx = cardH,
                density = density
            )
        )
        assertTrue(
            ImageCardInteractionHelper.isCardLocalPointInSelectedControlZone(
                localX = cardW / 2f,
                localY = 10f,
                cardWidthPx = cardW,
                cardHeightPx = cardH,
                density = density
            )
        )
        assertTrue(
            ImageCardInteractionHelper.isCardLocalPointInSelectedControlZone(
                localX = cardW / 2f,
                localY = cardH - 10f,
                cardWidthPx = cardW,
                cardHeightPx = cardH,
                density = density
            )
        )
    }

    // --- v2.4.1 PDF/Image annotation perimeter & attached-stroke move tests ---

    @Test
    fun isPointOnSelectionControlPerimeter_returnsFalseForInteriorOfPdfCard() {
        val left = 100f
        val top = 200f
        val right = 740f
        val bottom = 900f
        val edgeBandPx = 36f
        val actionBarWidthPx = 328f
        val actionBarHeightPx = 96f

        // Center of the PDF page should return false so stylus writes/highlights directly on it
        assertFalse(
            ImageCardInteractionHelper.isPointOnSelectionControlPerimeter(
                docX = 420f,
                docY = 550f,
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                edgeBandPx = edgeBandPx,
                actionBarWidthPx = actionBarWidthPx,
                actionBarHeightPx = actionBarHeightPx
            )
        )

        // Upper-left interior (well inside edgeBandPx and left of top-right action bar)
        assertFalse(
            ImageCardInteractionHelper.isPointOnSelectionControlPerimeter(
                docX = left + edgeBandPx + 40f,
                docY = top + edgeBandPx + 40f,
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                edgeBandPx = edgeBandPx,
                actionBarWidthPx = actionBarWidthPx,
                actionBarHeightPx = actionBarHeightPx
            )
        )

        // Far outside the card should also return false
        assertFalse(
            ImageCardInteractionHelper.isPointOnSelectionControlPerimeter(
                docX = 20f,
                docY = 50f,
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                edgeBandPx = edgeBandPx,
                actionBarWidthPx = actionBarWidthPx,
                actionBarHeightPx = actionBarHeightPx
            )
        )
    }

    @Test
    fun isPointOnSelectionControlPerimeter_returnsTrueForEdgesAndTopRightActionBar() {
        val left = 100f
        val top = 200f
        val right = 740f
        val bottom = 900f
        val edgeBandPx = 36f
        val actionBarWidthPx = 328f
        val actionBarHeightPx = 96f

        // Left, right, top, and bottom perimeter edge bands
        assertTrue(
            ImageCardInteractionHelper.isPointOnSelectionControlPerimeter(
                docX = left + 10f,
                docY = 550f,
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                edgeBandPx = edgeBandPx,
                actionBarWidthPx = actionBarWidthPx,
                actionBarHeightPx = actionBarHeightPx
            )
        )
        assertTrue(
            ImageCardInteractionHelper.isPointOnSelectionControlPerimeter(
                docX = right - 10f,
                docY = 550f,
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                edgeBandPx = edgeBandPx,
                actionBarWidthPx = actionBarWidthPx,
                actionBarHeightPx = actionBarHeightPx
            )
        )
        assertTrue(
            ImageCardInteractionHelper.isPointOnSelectionControlPerimeter(
                docX = 350f,
                docY = top + 10f,
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                edgeBandPx = edgeBandPx,
                actionBarWidthPx = actionBarWidthPx,
                actionBarHeightPx = actionBarHeightPx
            )
        )
        assertTrue(
            ImageCardInteractionHelper.isPointOnSelectionControlPerimeter(
                docX = 350f,
                docY = bottom - 10f,
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                edgeBandPx = edgeBandPx,
                actionBarWidthPx = actionBarWidthPx,
                actionBarHeightPx = actionBarHeightPx
            )
        )

        // Top-right action bar (- / + / Crop / X)
        assertTrue(
            ImageCardInteractionHelper.isPointOnSelectionControlPerimeter(
                docX = right - 150f,
                docY = top + 60f,
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                edgeBandPx = edgeBandPx,
                actionBarWidthPx = actionBarWidthPx,
                actionBarHeightPx = actionBarHeightPx
            )
        )
    }

    @Test
    fun findStrokeIndicesInsideRect_selectsHighlightsAndPenOnPdfButExcludesOutsideStrokes() {
        val highlightOnPdf = InkStroke(
            colorArgb = 0xFFFFD54FL,
            strokeWidth = 24f,
            isHighlighter = true,
            points = listOf(
                InkPoint(x = 200f, y = 350f, timestamp = 1L),
                InkPoint(x = 500f, y = 350f, timestamp = 2L)
            )
        )
        val penNoteOnPdf = InkStroke(
            colorArgb = 0xFF1565C0L,
            strokeWidth = 5f,
            isHighlighter = false,
            points = listOf(
                InkPoint(x = 300f, y = 600f, timestamp = 3L),
                InkPoint(x = 360f, y = 640f, timestamp = 4L)
            )
        )
        val outsideStroke = InkStroke(
            colorArgb = 0xFF1A1C1EL,
            strokeWidth = 5f,
            isHighlighter = false,
            points = listOf(
                InkPoint(x = 20f, y = 40f, timestamp = 5L),
                InkPoint(x = 60f, y = 80f, timestamp = 6L)
            )
        )

        val indices = ImageCardInteractionHelper.findStrokeIndicesInsideRect(
            strokes = listOf(highlightOnPdf, penNoteOnPdf, outsideStroke),
            left = 100f,
            top = 200f,
            right = 740f,
            bottom = 900f
        )

        assertEquals(setOf(0, 1), indices)
    }

    @Test
    fun findStrokeIndicesInsideRect_returnsEmptyWhenNoStrokesOverlap() {
        val strokeAbove = InkStroke(
            colorArgb = 0xFF1A1C1EL,
            strokeWidth = 5f,
            isHighlighter = false,
            points = listOf(
                InkPoint(x = 200f, y = 40f, timestamp = 1L),
                InkPoint(x = 300f, y = 60f, timestamp = 2L)
            )
        )
        val strokeRight = InkStroke(
            colorArgb = 0xFFFFD54FL,
            strokeWidth = 24f,
            isHighlighter = true,
            points = listOf(
                InkPoint(x = 850f, y = 400f, timestamp = 3L),
                InkPoint(x = 920f, y = 420f, timestamp = 4L)
            )
        )

        val indices = ImageCardInteractionHelper.findStrokeIndicesInsideRect(
            strokes = listOf(strokeAbove, strokeRight),
            left = 100f,
            top = 200f,
            right = 740f,
            bottom = 900f
        )

        assertTrue(indices.isEmpty())
    }
}
