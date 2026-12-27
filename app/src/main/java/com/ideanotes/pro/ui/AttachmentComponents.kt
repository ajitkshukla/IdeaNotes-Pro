package com.ideanotes.pro.ui

import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ideanotes.pro.data.AttachmentEntity
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.data.CanvasTableData
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.media.CropRect
import com.ideanotes.pro.media.ImageTransformHelper
import kotlin.math.roundToInt

@Composable
internal fun ConfirmCanvasRemoval(
    title: String,
    message: String,
    action: String = "Remove",
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message, maxLines = 5, overflow = TextOverflow.Ellipsis) },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onConfirm()
            }) { Text(action, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

internal enum class TableEdge(val label: String) {
    LAST_ROW("row"), LAST_COLUMN("column");

    fun populatedCells(table: CanvasTableData): Int = when (this) {
        LAST_ROW -> table.cells.last().count { it.isNotEmpty() }
        LAST_COLUMN -> table.cells.count { it.last().isNotEmpty() }
    }

    fun removeFrom(table: CanvasTableData) = when (this) {
        LAST_ROW -> table.removeRow()
        LAST_COLUMN -> table.removeCol()
    }
}

/**
 * Renders static inline attachments (videos and links) cleanly inside the note column.
 * Image, text box, table, and audio attachments are rendered on the infinite canvas via their
 * respective floating draggable cards ([DraggableResizableImageCard], [DraggableResizableTextBoxCard],
 * [DraggableResizableTableCard], and [DraggableAudioCard]).
 */
@Composable
fun InlineNoteAttachments(
    attachments: List<AttachmentEntity>,
    playingAudioUri: String?,
    onToggleAudio: (String) -> Unit,
    onDeleteAttachment: (AttachmentEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val nonImageAttachments = remember(attachments) {
        attachments.filter { item ->
            val type = runCatching { AttachmentType.valueOf(item.type) }
                .getOrDefault(AttachmentType.LINK)
            type != AttachmentType.IMAGE &&
                type != AttachmentType.TEXT_BOX &&
                type != AttachmentType.TABLE &&
                type != AttachmentType.AUDIO &&
                type != AttachmentType.PDF_DOCUMENT
        }
    }
    if (nonImageAttachments.isEmpty()) return

    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        nonImageAttachments.forEach { item ->
            var confirmRemoval by remember(item.noteId, item.id, item.uriOrUrl) { mutableStateOf(false) }
            if (confirmRemoval) {
                ConfirmCanvasRemoval(
                    title = "Remove attachment?",
                    message = "Remove this attachment from the note?\n${item.label}",
                    onDismiss = { confirmRemoval = false },
                    onConfirm = { onDeleteAttachment(item) }
                )
            }
            val type = runCatching { AttachmentType.valueOf(item.type) }
                .getOrDefault(AttachmentType.LINK)

            Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                ),
                modifier = Modifier
                    .fillMaxWidth(0.75f)
                    .clickable {
                        when (type) {
                            AttachmentType.LINK -> runCatching { uriHandler.openUri(item.uriOrUrl) }
                                .onFailure {
                                    android.widget.Toast.makeText(context, "Couldn’t open this link.", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            AttachmentType.AUDIO -> onToggleAudio(item.uriOrUrl)
                            AttachmentType.VIDEO -> {
                                runCatching {
                                    val parsedUri = Uri.parse(item.uriOrUrl)
                                    val launchUri = if (parsedUri.scheme.equals("file", ignoreCase = true) && !parsedUri.path.isNullOrBlank()) {
                                        FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            File(parsedUri.path!!)
                                        )
                                    } else {
                                        parsedUri
                                    }
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(launchUri, "video/*")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(intent)
                                }.onFailure {
                                    android.widget.Toast.makeText(context, "Couldn’t open this video.", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }
                            AttachmentType.IMAGE, AttachmentType.TEXT_BOX, AttachmentType.TABLE, AttachmentType.PDF_DOCUMENT -> Unit
                        }
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when (type) {
                        AttachmentType.VIDEO -> {
                            Icon(Icons.Default.Videocam, contentDescription = "Video")
                        }
                        AttachmentType.AUDIO -> {
                            val isPlaying = playingAudioUri == item.uriOrUrl
                            Icon(
                                if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = "Play audio"
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.Default.Audiotrack, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        AttachmentType.LINK -> {
                            Icon(Icons.Default.Link, contentDescription = "Link")
                        }
                        AttachmentType.IMAGE, AttachmentType.TEXT_BOX, AttachmentType.TABLE, AttachmentType.PDF_DOCUMENT -> Unit
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { confirmRemoval = true },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Remove attachment ${item.label}",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Pure-Kotlin geometry, resize, drag, and hit-test helper for [DraggableResizableImageCard]
 * and [UnifiedNoteCanvas]. Kept free of Android/Compose runtime dependencies for JVM unit tests.
 */
object ImageCardInteractionHelper {
    // Minimum card size guarantees the top-right pill (160dp x 52dp) and bottom-right
    // resize handle (56dp x 56dp) stay visually and spatially disjoint at all times.
    const val MIN_CARD_WIDTH_DP: Float = 160f
    const val MIN_CARD_HEIGHT_DP: Float = 120f
    const val STEP_RESIZE_DP: Float = 40f

    const val RESIZE_HANDLE_HIT_ZONE_DP: Float = 64f
    const val RESIZE_HANDLE_OUTER_MARGIN_PX: Float = 16f
    const val TOP_PILL_HIT_WIDTH_DP: Float = 160f
    const val TOP_PILL_HIT_HEIGHT_DP: Float = 54f
    const val TOP_PILL_OUTER_MARGIN_PX: Float = 8f

    const val CARD_DRAG_CORNER_GUARD_DP: Float = 56f
    const val CARD_DRAG_TOP_GUARD_WIDTH_DP: Float = 160f
    const val CARD_DRAG_TOP_GUARD_HEIGHT_DP: Float = 52f

    fun clampCardSizeDp(widthDp: Float, heightDp: Float): Pair<Float, Float> {
        return ImageTransformHelper.clampSizeDp(
            widthDp = widthDp,
            heightDp = heightDp,
            minW = MIN_CARD_WIDTH_DP,
            minH = MIN_CARD_HEIGHT_DP
        )
    }

    /**
     * Computes clamped card dimensions in dp from a window-space total drag delta in pixels.
     */
    fun computeResizedSizeDp(
        startWidthDp: Float,
        startHeightDp: Float,
        totalDxPx: Float,
        totalDyPx: Float,
        density: Float
    ): Pair<Float, Float> {
        val safeDensity = if (density.isFinite() && density > 0f) density else 1f
        val safeDxDp = if (totalDxPx.isFinite()) totalDxPx / safeDensity else 0f
        val safeDyDp = if (totalDyPx.isFinite()) totalDyPx / safeDensity else 0f
        return clampCardSizeDp(startWidthDp + safeDxDp, startHeightDp + safeDyDp)
    }

    /**
     * Computes clamped card dimensions in dp for a discrete +/- step resize button tap.
     */
    fun computeStepResizedSizeDp(
        currentWidthDp: Float,
        currentHeightDp: Float,
        deltaDp: Float
    ): Pair<Float, Float> {
        val safeDelta = if (deltaDp.isFinite()) deltaDp else 0f
        return clampCardSizeDp(currentWidthDp + safeDelta, currentHeightDp + safeDelta)
    }

    /**
     * Computes clamped card (x, y) canvas position in pixels from a window-space total drag delta.
     */
    fun computeDraggedPositionPx(
        startX: Float,
        startY: Float,
        totalDxPx: Float,
        totalDyPx: Float,
        cardWidthPx: Float,
        canvasWidthPx: Float
    ): Pair<Float, Float> {
        val safeDx = if (totalDxPx.isFinite()) totalDxPx else 0f
        val safeDy = if (totalDyPx.isFinite()) totalDyPx else 0f
        val safeCardW = if (cardWidthPx.isFinite() && cardWidthPx > 0f) cardWidthPx else 0f
        val effectiveCanvasW = if (canvasWidthPx.isFinite() && canvasWidthPx > 0f) canvasWidthPx else 1200f
        val maxX = (effectiveCanvasW - safeCardW).coerceAtLeast(0f)
        return ImageTransformHelper.clampPosition(startX + safeDx, startY + safeDy, maxX)
    }

    /**
     * Returns true if document coordinate ([docX], [docY]) lies over the image card's
     * bottom-right resize zone (64dp x 64dp + 16px outer margin) or top-right control pill
     * zone (160dp x 54dp + 8px outer margin).
     */
    fun isPointInImageControlHandle(
        docX: Float,
        docY: Float,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        density: Float
    ): Boolean {
        if (!docX.isFinite() || !docY.isFinite() ||
            !left.isFinite() || !top.isFinite() || !right.isFinite() || !bottom.isFinite() ||
            right <= left || bottom <= top
        ) {
            return false
        }
        val safeDensity = if (density.isFinite() && density > 0f) density else 1f
        val resizeZonePx = RESIZE_HANDLE_HIT_ZONE_DP * safeDensity
        val topPillWPx = TOP_PILL_HIT_WIDTH_DP * safeDensity
        val topPillHPx = TOP_PILL_HIT_HEIGHT_DP * safeDensity

        val inResize = docX in (right - resizeZonePx)..(right + RESIZE_HANDLE_OUTER_MARGIN_PX) &&
            docY in (bottom - resizeZonePx)..(bottom + RESIZE_HANDLE_OUTER_MARGIN_PX)
        val inTopPill = docX in (right - topPillWPx)..(right + TOP_PILL_OUTER_MARGIN_PX) &&
            docY in (top - TOP_PILL_OUTER_MARGIN_PX)..(top + topPillHPx)
        return inResize || inTopPill
    }

    /**
     * Returns true if document coordinate ([docX], [docY]) lies anywhere inside the card bounds.
     */
    fun isPointInsideCard(
        docX: Float,
        docY: Float,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float
    ): Boolean {
        if (!docX.isFinite() || !docY.isFinite() ||
            !left.isFinite() || !top.isFinite() || !right.isFinite() || !bottom.isFinite() ||
            right <= left || bottom <= top
        ) {
            return false
        }
        return docX in left..right && docY in top..bottom
    }

    /**
     * Returns true if a local touch point inside the card should be yielded to either the
     * bottom-right resize handle or the top-right control pill rather than starting a card drag.
     */
    fun isCardLocalPointInControlZone(
        localX: Float,
        localY: Float,
        cardWidthPx: Float,
        cardHeightPx: Float,
        density: Float
    ): Boolean {
        if (!localX.isFinite() || !localY.isFinite() ||
            !cardWidthPx.isFinite() || !cardHeightPx.isFinite() ||
            cardWidthPx <= 0f || cardHeightPx <= 0f
        ) {
            return false
        }
        val safeDensity = if (density.isFinite() && density > 0f) density else 1f
        val cornerGuardPx = CARD_DRAG_CORNER_GUARD_DP * safeDensity
        val topGuardW = CARD_DRAG_TOP_GUARD_WIDTH_DP * safeDensity
        val topGuardH = CARD_DRAG_TOP_GUARD_HEIGHT_DP * safeDensity

        val inResizeCorner = localX >= cardWidthPx - cornerGuardPx && localY >= cardHeightPx - cornerGuardPx
        val inTopRightControls = !inResizeCorner && localX >= cardWidthPx - topGuardW && localY <= topGuardH
        return inResizeCorner || inTopRightControls
    }

    const val EDGE_HANDLE_LONG_DP: Float = 48f
    const val EDGE_HANDLE_SHORT_DP: Float = 28f

    enum class ResizeEdge { LEFT, RIGHT, TOP, BOTTOM, BOTTOM_RIGHT }

    data class CardRectDp(
        val posX: Float,
        val posY: Float,
        val widthDp: Float,
        val heightDp: Float
    )

    /**
     * Computes Word-style 1-side edge stretch or corner resize geometry from a window-space
     * total drag delta. LEFT keeps the right edge anchored; TOP keeps the bottom edge anchored.
     */
    @Suppress("UNUSED_PARAMETER")
    fun computeEdgeResize(
        edge: ResizeEdge,
        startX: Float,
        startY: Float,
        startWidthDp: Float,
        startHeightDp: Float,
        totalDxPx: Float,
        totalDyPx: Float,
        density: Float,
        canvasWidthPx: Float
    ): CardRectDp {
        val safeDensity = if (density.isFinite() && density > 0f) density else 1f
        val safeStartX = if (startX.isFinite()) startX.coerceAtLeast(0f) else 0f
        val safeStartY = if (startY.isFinite()) startY.coerceAtLeast(0f) else 0f
        val (safeStartW, safeStartH) = clampCardSizeDp(startWidthDp, startHeightDp)
        val dxDp = if (totalDxPx.isFinite()) totalDxPx / safeDensity else 0f
        val dyDp = if (totalDyPx.isFinite()) totalDyPx / safeDensity else 0f

        return when (edge) {
            ResizeEdge.RIGHT -> {
                val (newW, _) = clampCardSizeDp(safeStartW + dxDp, safeStartH)
                CardRectDp(
                    posX = safeStartX,
                    posY = safeStartY,
                    widthDp = newW,
                    heightDp = safeStartH
                )
            }
            ResizeEdge.LEFT -> {
                val origRightPx = safeStartX + safeStartW * safeDensity
                val (desiredW, _) = clampCardSizeDp(safeStartW - dxDp, safeStartH)
                val candidatePosX = (origRightPx - desiredW * safeDensity).coerceAtLeast(0f)
                val (newW, _) = clampCardSizeDp((origRightPx - candidatePosX) / safeDensity, safeStartH)
                val newPosX = (origRightPx - newW * safeDensity).coerceAtLeast(0f)
                CardRectDp(
                    posX = newPosX,
                    posY = safeStartY,
                    widthDp = newW,
                    heightDp = safeStartH
                )
            }
            ResizeEdge.BOTTOM -> {
                val (_, newH) = clampCardSizeDp(safeStartW, safeStartH + dyDp)
                CardRectDp(
                    posX = safeStartX,
                    posY = safeStartY,
                    widthDp = safeStartW,
                    heightDp = newH
                )
            }
            ResizeEdge.TOP -> {
                val origBottomPx = safeStartY + safeStartH * safeDensity
                val (_, desiredH) = clampCardSizeDp(safeStartW, safeStartH - dyDp)
                val candidatePosY = (origBottomPx - desiredH * safeDensity).coerceAtLeast(0f)
                val (_, newH) = clampCardSizeDp(safeStartW, (origBottomPx - candidatePosY) / safeDensity)
                val newPosY = (origBottomPx - newH * safeDensity).coerceAtLeast(0f)
                CardRectDp(
                    posX = safeStartX,
                    posY = newPosY,
                    widthDp = safeStartW,
                    heightDp = newH
                )
            }
            ResizeEdge.BOTTOM_RIGHT -> {
                val (newW, newH) = computeResizedSizeDp(
                    startWidthDp = safeStartW,
                    startHeightDp = safeStartH,
                    totalDxPx = totalDxPx,
                    totalDyPx = totalDyPx,
                    density = safeDensity
                )
                CardRectDp(
                    posX = safeStartX,
                    posY = safeStartY,
                    widthDp = newW,
                    heightDp = newH
                )
            }
        }
    }

    /**
     * Returns true if a local touch point inside a selected image card falls on the top-right
     * control pill, the bottom-right corner handle, or any of the 4 Word-style edge stretch handles.
     */
    fun isCardLocalPointInSelectedControlZone(
        localX: Float,
        localY: Float,
        cardWidthPx: Float,
        cardHeightPx: Float,
        density: Float
    ): Boolean {
        if (isCardLocalPointInControlZone(localX, localY, cardWidthPx, cardHeightPx, density)) {
            return true
        }
        if (!localX.isFinite() || !localY.isFinite() ||
            !cardWidthPx.isFinite() || !cardHeightPx.isFinite() ||
            cardWidthPx <= 0f || cardHeightPx <= 0f
        ) {
            return false
        }
        val safeDensity = if (density.isFinite() && density > 0f) density else 1f
        val halfLongPx = (EDGE_HANDLE_LONG_DP * safeDensity) / 2f
        val shortPx = EDGE_HANDLE_SHORT_DP * safeDensity
        val centerX = cardWidthPx / 2f
        val centerY = cardHeightPx / 2f

        val inLeftEdge = localX <= shortPx && localY in (centerY - halfLongPx)..(centerY + halfLongPx)
        val inRightEdge = localX >= cardWidthPx - shortPx && localY in (centerY - halfLongPx)..(centerY + halfLongPx)
        val inTopEdge = localY <= shortPx && localX in (centerX - halfLongPx)..(centerX + halfLongPx)
        val inBottomEdge = localY >= cardHeightPx - shortPx && localX in (centerX - halfLongPx)..(centerX + halfLongPx)
        return inLeftEdge || inRightEdge || inTopEdge || inBottomEdge
    }

    /**
     * Returns true ONLY when (docX, docY) hits the selected image/PDF card's
     * top-right action pill (- / + / Crop / X) OR its outer perimeter resize edge/corner handles,
     * and FALSE for the interior body so stylus Pen/Highlight/Draw/Eraser strokes annotate
     * directly on top of the PDF/image without accidentally dragging it!
     */
    fun isPointOnSelectionControlPerimeter(
        docX: Float,
        docY: Float,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        edgeBandPx: Float,
        actionBarWidthPx: Float,
        actionBarHeightPx: Float
    ): Boolean {
        if (!docX.isFinite() || !docY.isFinite() ||
            !left.isFinite() || !top.isFinite() || !right.isFinite() || !bottom.isFinite() ||
            right <= left || bottom <= top
        ) {
            return false
        }
        val safeEdge = if (edgeBandPx.isFinite() && edgeBandPx >= 0f) edgeBandPx else 0f
        val safeBarW = if (actionBarWidthPx.isFinite() && actionBarWidthPx >= 0f) actionBarWidthPx else 0f
        val safeBarH = if (actionBarHeightPx.isFinite() && actionBarHeightPx >= 0f) actionBarHeightPx else 0f

        if (docX !in (left - safeEdge)..(right + safeEdge) ||
            docY !in (top - safeEdge)..(bottom + safeEdge)
        ) {
            return false
        }

        val inActionBar = docX in (right - safeBarW)..(right + safeEdge) &&
            docY in (top - safeEdge)..(top + safeBarH)
        if (inActionBar) return true

        val nearLeft = docX <= left + safeEdge
        val nearRight = docX >= right - safeEdge
        val nearTop = docY <= top + safeEdge
        val nearBottom = docY >= bottom - safeEdge
        return nearLeft || nearRight || nearTop || nearBottom
    }

    /**
     * Finds indices of all [InkStroke]s whose bounding-box center lies inside the given
     * PDF/image card rectangle so annotations move together with the PDF/image.
     */
    fun findStrokeIndicesInsideRect(
        strokes: List<InkStroke>,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        paddingPx: Float = 8f
    ): Set<Int> {
        if (strokes.isEmpty() ||
            !left.isFinite() || !top.isFinite() || !right.isFinite() || !bottom.isFinite() ||
            right <= left || bottom <= top
        ) {
            return emptySet()
        }
        val safePad = if (paddingPx.isFinite() && paddingPx >= 0f) paddingPx else 0f
        val minX = left - safePad
        val maxX = right + safePad
        val minY = top - safePad
        val maxY = bottom + safePad
        val matched = linkedSetOf<Int>()
        for ((idx, stroke) in strokes.withIndex()) {
            val box = stroke.boundingBox() ?: continue
            if (box.centerX in minX..maxX && box.centerY in minY..maxY) {
                matched.add(idx)
            }
        }
        return matched
    }
}

internal fun canvasCardSelectionBorderColor(
    isSelected: Boolean,
    isDarkPaper: Boolean,
    isEInkMode: Boolean,
    primaryColor: Color,
    outlineColor: Color
): Color = when {
    isSelected && isEInkMode -> outlineColor
    isSelected -> primaryColor
    isEInkMode -> outlineColor
    isDarkPaper -> Color(0xFF3E4556)
    else -> outlineColor.copy(alpha = 0.55f)
}

// Drag in window coordinates so relayout of the moving box never feeds back
// into its next delta. Commit a single write only for a normal one-pointer up.
@Composable
private fun CardDragSurface(
    id: Long, x: Float, y: Float, zoom: Float, canvasWidth: Float,
    onStart: () -> Unit, onPreview: (Float, Float) -> Unit,
    onCommit: (Float, Float) -> Unit, description: String, modifier: Modifier = Modifier
) {
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val origin by rememberUpdatedState(Offset(x, y))
    val start by rememberUpdatedState(onStart)
    val preview by rememberUpdatedState(onPreview)
    val commit by rememberUpdatedState(onCommit)
    Box(modifier.fillMaxSize().onGloballyPositioned { coords = it }
        .semantics { contentDescription = description }
        .pointerInput(id, zoom, canvasWidth) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val anchor = coords?.takeIf { it.isAttached }?.localToWindow(down.position)
                    ?: return@awaitEachGesture
                down.consume()
                start()
                val initial = origin
                val scale = CanvasZoomHelper.clampZoom(zoom)
                var moved = false
                var released = false
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.size != 1) break
                        val change = event.changes.single()
                        if (change.id != down.id || change.isConsumed) break
                        val window = coords?.takeIf { it.isAttached }?.localToWindow(change.position) ?: break
                        val delta = window - anchor
                        change.consume()
                        if (moved || delta.getDistance() > viewConfiguration.touchSlop * 0.5f) {
                            moved = true
                            val (left, top) = ImageCardInteractionHelper.computeDraggedPositionPx(
                                initial.x, initial.y, delta.x / scale, delta.y / scale,
                                size.width.toFloat(), canvasWidth
                            )
                            preview(left, top)
                            if (!change.pressed && (left != initial.x || top != initial.y)) commit(left, top)
                        }
                        if (!change.pressed) {
                            released = true
                            break
                        }
                    }
                } finally {
                    if (moved && !released) preview(initial.x, initial.y)
                }
            }
        })
}

/**
 * Free-positioned, draggable, resizable, and croppable image card rendered directly on the
 * infinite note canvas (between the text layer and stylus ink layer).
 */
@Composable
fun DraggableResizableImageCard(
    item: AttachmentEntity,
    defaultY: Float,
    canvasWidthPx: Float,
    onUpdateAttachment: (AttachmentEntity) -> Unit,
    onRequestCrop: (AttachmentEntity) -> Unit,
    onDeleteAttachment: (AttachmentEntity) -> Unit,
    modifier: Modifier = Modifier,
    onBoundsChanged: (Rect) -> Unit = {},
    isSelected: Boolean = false,
    onSelect: () -> Unit = {},
    pageCount: Int = 1,
    currentPageIndex: Int = 0,
    onMoveToPage: ((Int) -> Unit)? = null,
    canvasZoom: Float = 1f,
    isDarkPaper: Boolean = false,
    isEInkMode: Boolean = false,
    moveMode: Boolean = false
) {
    val density = LocalDensity.current
    val context = LocalContext.current

    val initialX = if (item.posX < 0f || item.posY < 0f) 24f else item.posX
    val initialY = if (item.posX < 0f || item.posY < 0f) defaultY.coerceAtLeast(0f) else item.posY

    var currentX by remember(item.id, item.posX, item.posY, defaultY) {
        mutableFloatStateOf(initialX)
    }
    var currentY by remember(item.id, item.posX, item.posY, defaultY) {
        mutableFloatStateOf(initialY)
    }
    var currentWidthDp by remember(item.id, item.widthDp) {
        mutableFloatStateOf(
            ImageCardInteractionHelper.clampCardSizeDp(item.widthDp, item.heightDp).first
        )
    }
    var currentHeightDp by remember(item.id, item.heightDp) {
        mutableFloatStateOf(
            ImageCardInteractionHelper.clampCardSizeDp(item.widthDp, item.heightDp).second
        )
    }

    var handleCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var rightEdgeCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var leftEdgeCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var bottomEdgeCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var topEdgeCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var showDeleteConfirm by remember(item.id) { mutableStateOf(false) }
    var showMoveToPageDialog by remember(item.id) { mutableStateOf(false) }

    val latestItem by rememberUpdatedState(item)
    val latestOnMoveToPage by rememberUpdatedState(onMoveToPage)
    val latestCanvasWidthPx by rememberUpdatedState(canvasWidthPx)
    val latestOnUpdate by rememberUpdatedState(onUpdateAttachment)
    val latestOnRequestCrop by rememberUpdatedState(onRequestCrop)
    val latestOnDelete by rememberUpdatedState(onDeleteAttachment)
    val latestOnBoundsChanged by rememberUpdatedState(onBoundsChanged)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestCanvasZoom by rememberUpdatedState(canvasZoom)

    fun applyStepResize(deltaDp: Float) {
        val (clampedW, clampedH) = ImageCardInteractionHelper.computeStepResizedSizeDp(
            currentWidthDp = currentWidthDp,
            currentHeightDp = currentHeightDp,
            deltaDp = deltaDp
        )
        currentWidthDp = clampedW
        currentHeightDp = clampedH
        latestOnUpdate(
            latestItem.copy(
                posX = currentX,
                posY = currentY,
                widthDp = clampedW,
                heightDp = clampedH
            )
        )
    }

    fun Modifier.edgeStretchPointerInput(
        edge: ImageCardInteractionHelper.ResizeEdge,
        coordsProvider: () -> LayoutCoordinates?
    ): Modifier = pointerInput(item.id, edge) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            down.consume()
            val startWindowPos = coordsProvider()?.localToWindow(down.position) ?: down.position
            val startX = currentX
            val startY = currentY
            val startW = currentWidthDp
            val startH = currentHeightDp
            var resized = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) {
                    change.consume()
                    break
                }
                change.consume()
                val currWindowPos = coordsProvider()?.localToWindow(change.position) ?: change.position
                val safeZoom = CanvasZoomHelper.clampZoom(latestCanvasZoom)
                val totalDxPx = (currWindowPos.x - startWindowPos.x) / safeZoom
                val totalDyPx = (currWindowPos.y - startWindowPos.y) / safeZoom
                if (kotlin.math.abs(totalDxPx) > 0.5f || kotlin.math.abs(totalDyPx) > 0.5f) {
                    resized = true
                    val rect = ImageCardInteractionHelper.computeEdgeResize(
                        edge = edge,
                        startX = startX,
                        startY = startY,
                        startWidthDp = startW,
                        startHeightDp = startH,
                        totalDxPx = totalDxPx,
                        totalDyPx = totalDyPx,
                        density = density.density,
                        canvasWidthPx = latestCanvasWidthPx
                    )
                    currentX = rect.posX
                    currentY = rect.posY
                    currentWidthDp = rect.widthDp
                    currentHeightDp = rect.heightDp
                }
            }
            if (resized) {
                latestOnUpdate(
                    latestItem.copy(
                        posX = currentX,
                        posY = currentY,
                        widthDp = currentWidthDp,
                        heightDp = currentHeightDp
                    )
                )
            }
        }
    }

    val borderWidth = if (isSelected || moveMode) 2.dp else 1.dp
    val borderColor = canvasCardSelectionBorderColor(
        isSelected = isSelected || moveMode,
        isDarkPaper = isDarkPaper,
        isEInkMode = isEInkMode,
        primaryColor = MaterialTheme.colorScheme.primary,
        outlineColor = MaterialTheme.colorScheme.outline
    )
    val cardBackground = when {
        isEInkMode -> MaterialTheme.colorScheme.surface
        isDarkPaper -> Color(0xFF1E222D)
        else -> Color.White
    }
    val handleAccentColor = if (isEInkMode) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary
    val toolbarContainerColor = when {
        isEInkMode -> MaterialTheme.colorScheme.surface
        isDarkPaper -> Color(0xFF282E3D).copy(alpha = 0.92f)
        else -> Color.Black.copy(alpha = 0.68f)
    }
    val toolbarContentColor = if (isEInkMode) MaterialTheme.colorScheme.onSurface else Color.White

    Box(
        modifier = modifier
            .offset { IntOffset(currentX.roundToInt(), currentY.roundToInt()) }
            .size(currentWidthDp.dp, currentHeightDp.dp)
            .onGloballyPositioned { coords ->
                val pos = coords.positionInParent()
                latestOnBoundsChanged(
                    Rect(
                        left = pos.x,
                        top = pos.y,
                        right = pos.x + coords.size.width.toFloat(),
                        bottom = pos.y + coords.size.height.toFloat()
                    )
                )
            }
            .clip(RoundedCornerShape(12.dp))
            .border(borderWidth, borderColor, RoundedCornerShape(12.dp))
            .background(cardBackground)
    ) {
        val imageRequest = remember(item.uriOrUrl, isEInkMode) {
            ImageRequest.Builder(context)
                .data(item.uriOrUrl)
                .size(ImageTransformHelper.MAX_DECODE_DIMENSION_PX)
                .crossfade(!isEInkMode)
                .build()
        }
        AsyncImage(
            model = imageRequest,
            contentDescription = item.label,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize()
        )

        // Controls are later siblings. Only their actual hit areas reserve input.
        CardDragSurface(
            item.id, currentX, currentY, latestCanvasZoom, latestCanvasWidthPx,
            onStart = { latestOnSelect() },
            onPreview = { x, y -> currentX = x; currentY = y },
            onCommit = { x, y -> latestOnUpdate(latestItem.copy(posX = x, posY = y)) },
            description = if (moveMode) "Drag image to move" else "Select image"
        )
        if (isSelected) {
            // 1. Right-edge stretch handle (stretches width from the right)
            Box(
                contentAlignment = Alignment.CenterEnd,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(width = 28.dp, height = 48.dp)
                    .onGloballyPositioned { rightEdgeCoords = it }
                    .edgeStretchPointerInput(
                        edge = ImageCardInteractionHelper.ResizeEdge.RIGHT,
                        coordsProvider = { rightEdgeCoords }
                    )
            ) {
                Box(
                    modifier = Modifier
                        .padding(end = 3.dp)
                        .size(width = 6.dp, height = 34.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(handleAccentColor)
                        .border(1.dp, Color.White, RoundedCornerShape(3.dp))
                )
            }

            // 2. Left-edge stretch handle (stretches width from the left, right edge anchored)
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(width = 28.dp, height = 48.dp)
                    .onGloballyPositioned { leftEdgeCoords = it }
                    .edgeStretchPointerInput(
                        edge = ImageCardInteractionHelper.ResizeEdge.LEFT,
                        coordsProvider = { leftEdgeCoords }
                    )
            ) {
                Box(
                    modifier = Modifier
                        .padding(start = 3.dp)
                        .size(width = 6.dp, height = 34.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(handleAccentColor)
                        .border(1.dp, Color.White, RoundedCornerShape(3.dp))
                )
            }

            // 3. Bottom-edge stretch handle (stretches height from the bottom)
            Box(
                contentAlignment = Alignment.BottomCenter,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .size(width = 48.dp, height = 28.dp)
                    .onGloballyPositioned { bottomEdgeCoords = it }
                    .edgeStretchPointerInput(
                        edge = ImageCardInteractionHelper.ResizeEdge.BOTTOM,
                        coordsProvider = { bottomEdgeCoords }
                    )
            ) {
                Box(
                    modifier = Modifier
                        .padding(bottom = 3.dp)
                        .size(width = 34.dp, height = 6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(handleAccentColor)
                        .border(1.dp, Color.White, RoundedCornerShape(3.dp))
                )
            }

            // 4. Top-edge stretch handle (stretches height from the top, bottom edge anchored)
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .size(width = 48.dp, height = 28.dp)
                    .onGloballyPositioned { topEdgeCoords = it }
                    .edgeStretchPointerInput(
                        edge = ImageCardInteractionHelper.ResizeEdge.TOP,
                        coordsProvider = { topEdgeCoords }
                    )
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 3.dp)
                        .size(width = 34.dp, height = 6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(handleAccentColor)
                        .border(1.dp, Color.White, RoundedCornerShape(3.dp))
                )
            }

            // Top-right compact overlay pill with Shrink (-), Enlarge (+), Crop, and Delete buttons
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = toolbarContainerColor,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .border(
                        width = 1.dp,
                        color = if (isEInkMode) borderColor else Color.Transparent,
                        shape = RoundedCornerShape(16.dp)
                    )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    IconButton(
                        onClick = { applyStepResize(-ImageCardInteractionHelper.STEP_RESIZE_DP) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.Remove,
                            contentDescription = "Shrink image",
                            tint = toolbarContentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = { applyStepResize(ImageCardInteractionHelper.STEP_RESIZE_DP) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = "Enlarge image",
                            tint = toolbarContentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = { latestOnRequestCrop(latestItem) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.Crop,
                            contentDescription = "Crop image",
                            tint = toolbarContentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    if (pageCount > 1 && latestOnMoveToPage != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = toolbarContentColor.copy(alpha = 0.16f),
                            modifier = Modifier
                                .semantics { contentDescription = "Move image to page" }
                                .clickable { showMoveToPageDialog = true }
                                .padding(horizontal = 2.dp)
                        ) {
                            Text(
                                text = "Page ↗",
                                style = MaterialTheme.typography.labelSmall,
                                color = toolbarContentColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Remove image",
                            tint = toolbarContentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // 5. Bottom-right corner resize grip (resizes both width & height)
            Box(
                contentAlignment = Alignment.BottomEnd,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(52.dp)
                    .onGloballyPositioned { handleCoords = it }
                    .edgeStretchPointerInput(
                        edge = ImageCardInteractionHelper.ResizeEdge.BOTTOM_RIGHT,
                        coordsProvider = { handleCoords }
                    )
            ) {
                Surface(
                    shape = RoundedCornerShape(topStart = 10.dp, bottomEnd = 10.dp),
                    color = handleAccentColor.copy(alpha = if (isEInkMode) 1f else 0.9f),
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.OpenInFull,
                            contentDescription = "Resize image",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Remove image?") },
            text = { Text("Remove this image from the note?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        latestOnDelete(latestItem)
                    }
                ) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showMoveToPageDialog && pageCount > 1 && latestOnMoveToPage != null) {
        MoveToPagePickerDialog(
            currentPageIndex = currentPageIndex,
            pageCount = pageCount,
            itemTitle = "Image",
            onDismiss = { showMoveToPageDialog = false },
            onSelectPage = { targetPage ->
                showMoveToPageDialog = false
                latestOnMoveToPage?.invoke(targetPage)
            }
        )
    }
}

/**
 * Free-positioned, draggable, resizable floating text box card rendered directly on the
 * infinite note canvas. Uses window-space 1-to-1 total-delta drag (via top header bar)
 * and corner resize gestures matching [DraggableResizableImageCard].
 */
@Composable
fun DraggableResizableTextBoxCard(
    item: AttachmentEntity,
    defaultY: Float,
    canvasWidthPx: Float,
    isDarkPaper: Boolean,
    onUpdateAttachment: (AttachmentEntity) -> Unit,
    onDeleteAttachment: (AttachmentEntity) -> Unit,
    onMergeToNote: (AttachmentEntity) -> Unit = {},
    onBoundsChanged: (Long, Rect) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
    pageCount: Int = 1,
    currentPageIndex: Int = 0,
    onMoveToPage: ((Int) -> Unit)? = null,
    canvasZoom: Float = 1f,
    isSelected: Boolean = false,
    isEInkMode: Boolean = false,
    textEditingEnabled: Boolean = true,
    editingByTap: Boolean = false,
    onTapToEdit: (() -> Unit)? = null,
    moveMode: Boolean = false
) {
    val density = LocalDensity.current

    val initialX = if (item.posX < 0f || item.posY < 0f) 24f else item.posX
    val initialY = if (item.posX < 0f || item.posY < 0f) defaultY.coerceAtLeast(0f) else item.posY

    var currentX by remember(item.id, item.posX, item.posY, defaultY) {
        mutableFloatStateOf(initialX)
    }
    var currentY by remember(item.id, item.posX, item.posY, defaultY) {
        mutableFloatStateOf(initialY)
    }
    var currentWidthDp by remember(item.id, item.widthDp) {
        mutableFloatStateOf(
            ImageCardInteractionHelper.clampCardSizeDp(item.widthDp, item.heightDp).first
        )
    }
    var currentHeightDp by remember(item.id, item.heightDp) {
        mutableFloatStateOf(
            ImageCardInteractionHelper.clampCardSizeDp(item.widthDp, item.heightDp).second
        )
    }

    var text by remember(item.id) { mutableStateOf(item.uriOrUrl) }
    var lastEmittedText by remember(item.id) { mutableStateOf(item.uriOrUrl) }
    val pendingEmits = remember(item.id) { ArrayDeque<String>() }

    LaunchedEffect(item.id, item.uriOrUrl) {
        if (item.uriOrUrl == lastEmittedText) {
            pendingEmits.clear()
        } else if (pendingEmits.contains(item.uriOrUrl)) {
            while (pendingEmits.isNotEmpty() && pendingEmits.first() != item.uriOrUrl) {
                pendingEmits.removeFirst()
            }
            if (pendingEmits.isNotEmpty()) pendingEmits.removeFirst()
        } else {
            text = item.uriOrUrl
            lastEmittedText = item.uriOrUrl
            pendingEmits.clear()
        }
    }

    var cardCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var headerCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var handleCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var showDeleteConfirm by remember(item.id) { mutableStateOf(false) }
    var showMoveToPageDialog by remember(item.id) { mutableStateOf(false) }

    val latestItem by rememberUpdatedState(item)
    val latestOnMoveToPage by rememberUpdatedState(onMoveToPage)
    val latestCanvasWidthPx by rememberUpdatedState(canvasWidthPx)
    val latestOnUpdate by rememberUpdatedState(onUpdateAttachment)
    val latestOnDelete by rememberUpdatedState(onDeleteAttachment)
    val latestOnMergeToNote by rememberUpdatedState(onMergeToNote)
    val latestOnBoundsChanged by rememberUpdatedState(onBoundsChanged)
    val latestCanvasZoom by rememberUpdatedState(canvasZoom)

    val cardBackground = when {
        isEInkMode -> MaterialTheme.colorScheme.surface
        isDarkPaper -> Color(0xFF232733)
        else -> Color(0xFFFFFDF7)
    }
    val headerBackground = when {
        isEInkMode -> MaterialTheme.colorScheme.surfaceVariant
        isDarkPaper -> Color(0xFF2D3342)
        else -> Color(0xFFF3EFE2)
    }
    val textColor = when {
        isDarkPaper -> Color(0xFFE6E6EA)
        isEInkMode -> Color(0xFF141414)
        else -> Color(0xFF1A1C1E)
    }
    val placeholderColor = textColor.copy(alpha = 0.45f)
    val headerContentColor = MaterialTheme.colorScheme.onSecondaryContainer
    var hasFieldFocus by remember(item.id) { mutableStateOf(false) }
    val showChrome = isSelected || editingByTap || hasFieldFocus || moveMode || text.isEmpty()
    val borderWidth = if (showChrome) 1.dp else 0.dp
    val borderColor = if (showChrome) {
        canvasCardSelectionBorderColor(
            isSelected = isSelected || editingByTap || hasFieldFocus || moveMode,
            isDarkPaper = isDarkPaper,
            isEInkMode = isEInkMode,
            primaryColor = MaterialTheme.colorScheme.primary,
            outlineColor = MaterialTheme.colorScheme.outline
        ).copy(alpha = if (isSelected || editingByTap || hasFieldFocus) 0.7f else 0.45f)
    } else {
        Color.Transparent
    }
    val textFillColor = if (showChrome && !isEInkMode) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.04f)
    } else {
        Color.Transparent
    }

    fun applyStepResize(deltaDp: Float) {
        val (clampedW, clampedH) = ImageCardInteractionHelper.computeStepResizedSizeDp(
            currentWidthDp = currentWidthDp,
            currentHeightDp = currentHeightDp,
            deltaDp = deltaDp
        )
        currentWidthDp = clampedW
        currentHeightDp = clampedH
        latestOnUpdate(
            latestItem.copy(
                uriOrUrl = text,
                posX = currentX,
                posY = currentY,
                widthDp = clampedW,
                heightDp = clampedH
            )
        )
    }

    val boxFocus = remember(item.id) { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(editingByTap) {
        if (editingByTap) {
            boxFocus.requestFocus()
            keyboard?.show()
        }
    }

    val pillBelow = currentY < with(density) { 48.dp.toPx() }

    // Root container positioned at the exact (posX, posY) paper coordinate.
    // Resting state has ZERO box fill, border, header bar, or resize handle so
    // text looks written directly on the ruled paper. Controls float outside the
    // text bounds only while selected, editing, empty, or in Move mode.
    Box(
        modifier = modifier
            .offset { IntOffset(currentX.roundToInt(), currentY.roundToInt()) }
            .zIndex(if (showChrome) 5f else 0f)
    ) {
        Box(
            modifier = Modifier
                .width(currentWidthDp.dp)
                .heightIn(min = 30.dp)
                .onGloballyPositioned { coords ->
                    cardCoords = coords
                    val pos = coords.positionInParent()
                    val parentOffset = coords.parentLayoutCoordinates?.positionInParent() ?: Offset.Zero
                    latestOnBoundsChanged(
                        latestItem.id,
                        Rect(
                            offset = Offset(parentOffset.x + pos.x, parentOffset.y + pos.y),
                            size = Size(coords.size.width.toFloat(), coords.size.height.toFloat())
                        )
                    )
                }
                .clip(RoundedCornerShape(6.dp))
                .then(
                    if (showChrome) Modifier.border(borderWidth, borderColor, RoundedCornerShape(6.dp))
                    else Modifier
                )
                .background(textFillColor)
        ) {
            // Bare paper-native editable text matching main note typography
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (onTapToEdit != null && !editingByTap)
                            Modifier.clickable(onClickLabel = "Edit floating text", onClick = onTapToEdit)
                        else Modifier
                    )
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                BasicTextField(
                    value = text,
                    enabled = textEditingEnabled,
                    onValueChange = { updated ->
                        text = updated
                        lastEmittedText = updated
                        pendingEmits.addLast(updated)
                        if (pendingEmits.size > 32) pendingEmits.removeFirst()
                        latestOnUpdate(
                            latestItem.copy(
                                uriOrUrl = updated,
                                posX = currentX,
                                posY = currentY,
                                widthDp = currentWidthDp,
                                heightDp = currentHeightDp
                            )
                        )
                    },
                    textStyle = TextStyle(
                        color = textColor,
                        fontSize = 18.sp,
                        lineHeight = 28.sp,
                        fontFamily = if (isEInkMode) FontFamily.Serif else MaterialTheme.typography.bodyLarge.fontFamily
                    ),
                    cursorBrush = SolidColor(
                        if (isDarkPaper) Color(0xFF8AB4F8)
                        else if (isEInkMode) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(boxFocus)
                        .onFocusChanged { hasFieldFocus = it.isFocused }
                        .defaultMinSize(minHeight = 28.dp),
                    decorationBox = { innerTextField ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 28.dp)
                        ) {
                            if (text.isEmpty()) {
                                Text(
                                    text = if (onTapToEdit != null && !editingByTap) "Tap to type…" else "Type here...",
                                    style = TextStyle(
                                        color = placeholderColor,
                                        fontSize = 18.sp,
                                        lineHeight = 28.sp,
                                        fontFamily = if (isEInkMode) FontFamily.Serif else MaterialTheme.typography.bodyLarge.fontFamily
                                    )
                                )
                            }
                            innerTextField()
                        }
                    }
                )
            }

            if (moveMode) {
                // Drag straight on the text anywhere on the page in Move mode.
                CardDragSurface(
                    item.id, currentX, currentY, latestCanvasZoom, latestCanvasWidthPx,
                    onStart = {},
                    onPreview = { x, y -> currentX = x; currentY = y },
                    onCommit = { x, y ->
                        latestOnUpdate(latestItem.copy(posX = x, posY = y, uriOrUrl = text))
                    },
                    description = "Drag floating text to move"
                )
            }

            // Subtle width-resize corner grip only while selected/editing/moving
            if (showChrome) {
                Box(
                    contentAlignment = Alignment.BottomEnd,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(28.dp)
                        .onGloballyPositioned { handleCoords = it }
                        .pointerInput(item.id) {
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial
                                )
                                down.consume()
                                val startWindowPos = handleCoords?.localToWindow(down.position) ?: down.position
                                val startW = currentWidthDp
                                val startH = currentHeightDp
                                var resized = false
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        change.consume()
                                        break
                                    }
                                    change.consume()
                                    val currWindowPos = handleCoords?.localToWindow(change.position) ?: change.position
                                    val safeZoom = CanvasZoomHelper.clampZoom(latestCanvasZoom)
                                    val totalDxPx = (currWindowPos.x - startWindowPos.x) / safeZoom
                                    val totalDyPx = (currWindowPos.y - startWindowPos.y) / safeZoom
                                    if (kotlin.math.abs(totalDxPx) > 0.5f || kotlin.math.abs(totalDyPx) > 0.5f) {
                                        resized = true
                                        val (clampedW, clampedH) = ImageCardInteractionHelper.computeResizedSizeDp(
                                            startWidthDp = startW,
                                            startHeightDp = startH,
                                            totalDxPx = totalDxPx,
                                            totalDyPx = totalDyPx,
                                            density = density.density
                                        )
                                        currentWidthDp = clampedW
                                        currentHeightDp = clampedH
                                    }
                                }
                                if (resized) {
                                    latestOnUpdate(
                                        latestItem.copy(
                                            uriOrUrl = text,
                                            posX = currentX,
                                            posY = currentY,
                                            widthDp = currentWidthDp,
                                            heightDp = currentHeightDp
                                        )
                                    )
                                }
                            }
                        }
                ) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                        modifier = Modifier.size(16.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.OpenInFull,
                                contentDescription = "Resize text width",
                                tint = Color.White,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
                }
            }
        }

        // Compact floating action pill rendered ONLY while selected/editing/moving/empty.
        // Anchored above the text (or below when near top edge) so the text itself never shifts.
        if (showChrome) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                border = if (isEInkMode) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
                shadowElevation = if (isEInkMode) 0.dp else 4.dp,
                modifier = Modifier
                    .align(if (pillBelow) Alignment.BottomStart else Alignment.TopStart)
                    .offset(y = if (pillBelow) 34.dp else (-36).dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .onGloballyPositioned { headerCoords = it }
                            .pointerInput(item.id) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(
                                        requireUnconsumed = false,
                                        pass = PointerEventPass.Initial
                                    )
                                    down.consume()
                                    val startWindowPos = headerCoords?.localToWindow(down.position)
                                        ?: cardCoords?.localToWindow(down.position)
                                        ?: down.position
                                    val startX = currentX
                                    val startY = currentY
                                    var moved = false
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) {
                                            change.consume()
                                            break
                                        }
                                        val currWindowPos = headerCoords?.localToWindow(change.position)
                                            ?: cardCoords?.localToWindow(change.position)
                                            ?: change.position
                                        val safeZoom = CanvasZoomHelper.clampZoom(latestCanvasZoom)
                                        val totalDxPx = (currWindowPos.x - startWindowPos.x) / safeZoom
                                        val totalDyPx = (currWindowPos.y - startWindowPos.y) / safeZoom
                                        if (kotlin.math.abs(totalDxPx) > 0.5f || kotlin.math.abs(totalDyPx) > 0.5f) {
                                            moved = true
                                            change.consume()
                                            val widthPx = with(density) { currentWidthDp.dp.toPx() }
                                            val (clampedX, clampedY) = ImageCardInteractionHelper.computeDraggedPositionPx(
                                                startX = startX,
                                                startY = startY,
                                                totalDxPx = totalDxPx,
                                                totalDyPx = totalDyPx,
                                                cardWidthPx = widthPx,
                                                canvasWidthPx = latestCanvasWidthPx
                                            )
                                            currentX = clampedX
                                            currentY = clampedY
                                        }
                                    }
                                    if (moved) {
                                        latestOnUpdate(
                                            latestItem.copy(
                                                uriOrUrl = text,
                                                posX = currentX,
                                                posY = currentY,
                                                widthDp = currentWidthDp,
                                                heightDp = currentHeightDp
                                            )
                                        )
                                    }
                                }
                            }
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DragIndicator,
                            contentDescription = "Drag floating text",
                            tint = headerContentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = { applyStepResize(-ImageCardInteractionHelper.STEP_RESIZE_DP) },
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            Icons.Default.Remove,
                            contentDescription = "Shrink text width",
                            tint = headerContentColor,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    IconButton(
                        onClick = { applyStepResize(ImageCardInteractionHelper.STEP_RESIZE_DP) },
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = "Enlarge text width",
                            tint = headerContentColor,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    if (text.isNotBlank()) {
                        TextButton(
                            onClick = {
                                latestOnMergeToNote(
                                    latestItem.copy(
                                        uriOrUrl = text,
                                        posX = currentX,
                                        posY = currentY,
                                        widthDp = currentWidthDp,
                                        heightDp = currentHeightDp
                                    )
                                )
                            },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(26.dp)
                                .semantics { contentDescription = "Move back into left-aligned note text" }
                        ) {
                            Text(
                                text = "To left",
                                style = MaterialTheme.typography.labelSmall,
                                color = headerContentColor,
                                maxLines = 1
                            )
                        }
                    }
                    if (pageCount > 1 && latestOnMoveToPage != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            modifier = Modifier
                                .semantics { contentDescription = "Move text box to page" }
                                .clickable { showMoveToPageDialog = true }
                                .padding(horizontal = 2.dp)
                        ) {
                            Text(
                                text = "Page ↗",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Remove floating text",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Remove text box?") },
            text = { Text("Remove this text box from the note?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        latestOnDelete(latestItem)
                    }
                ) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showMoveToPageDialog && pageCount > 1 && latestOnMoveToPage != null) {
        MoveToPagePickerDialog(
            currentPageIndex = currentPageIndex,
            pageCount = pageCount,
            itemTitle = "Text Box",
            onDismiss = { showMoveToPageDialog = false },
            onSelectPage = { targetPage ->
                showMoveToPageDialog = false
                latestOnMoveToPage?.invoke(targetPage)
            }
        )
    }
}

/**
 * Compact Material 3 dialog allowing 1-tap transfer of any canvas object to another page.
 */
@Composable
fun MoveToPagePickerDialog(
    currentPageIndex: Int,
    pageCount: Int,
    itemTitle: String,
    onDismiss: () -> Unit,
    onSelectPage: (Int) -> Unit
) {
    val safePageCount = pageCount.coerceAtLeast(1)
    val pageIndices = remember(safePageCount) { (0 until safePageCount).toList() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move $itemTitle to Page") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Currently on Page ${currentPageIndex + 1}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                pageIndices.chunked(3).forEach { rowPages ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowPages.forEach { pageIdx ->
                            val isCurrent = pageIdx == currentPageIndex
                            FilterChip(
                                selected = isCurrent,
                                enabled = !isCurrent,
                                onClick = { onSelectPage(pageIdx) },
                                label = {
                                    Text(
                                        text = if (isCurrent) "Page ${pageIdx + 1} ✓" else "Page ${pageIdx + 1}",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(3 - rowPages.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Free-positioned, draggable, resizable interactive canvas table card.
 * Renders a crisp rows x cols grid with editable cells and a selection-only floating control bar.
 */
@Composable
fun DraggableResizableTableCard(
    attachment: AttachmentEntity,
    isSelected: Boolean,
    isEInkMode: Boolean = false,
    isPenMode: Boolean = false,
    pageCount: Int = 1,
    currentPageIndex: Int = 0,
    onSelect: () -> Unit,
    onDismissControls: () -> Unit = {},
    onUpdateGeometry: (posX: Float, posY: Float, widthDp: Float, heightDp: Float) -> Unit,
    onUpdateTableData: (CanvasTableData) -> Unit,
    onMoveToPage: ((Int) -> Unit)? = null,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    canvasZoom: Float = 1f,
    isDarkPaper: Boolean = false,
    textEditingEnabled: Boolean = true
) {
    val density = LocalDensity.current
    val minTableWidthDp = 180f
    val minTableHeightDp = 96f
    val maxTableSizeDp = 1200f

    val initialX = attachment.posX.coerceAtLeast(0f)
    val initialY = attachment.posY.coerceAtLeast(0f)

    var currentX by remember(attachment.id, attachment.posX) {
        mutableFloatStateOf(initialX)
    }
    var currentY by remember(attachment.id, attachment.posY) {
        mutableFloatStateOf(initialY)
    }
    var currentWidthDp by remember(attachment.id, attachment.widthDp) {
        mutableFloatStateOf(attachment.widthDp.coerceIn(minTableWidthDp, maxTableSizeDp))
    }
    var currentHeightDp by remember(attachment.id, attachment.heightDp) {
        mutableFloatStateOf(attachment.heightDp.coerceIn(minTableHeightDp, maxTableSizeDp))
    }

    var tableData by remember(attachment.id) {
        mutableStateOf(CanvasTableData.decode(attachment.uriOrUrl))
    }
    var lastEmittedJson by remember(attachment.id) {
        mutableStateOf(attachment.uriOrUrl)
    }
    val pendingEmits = remember(attachment.id) { ArrayDeque<String>() }

    LaunchedEffect(attachment.id, attachment.uriOrUrl) {
        if (attachment.uriOrUrl == lastEmittedJson) {
            pendingEmits.clear()
        } else if (pendingEmits.contains(attachment.uriOrUrl)) {
            while (pendingEmits.isNotEmpty() && pendingEmits.first() != attachment.uriOrUrl) {
                pendingEmits.removeFirst()
            }
            if (pendingEmits.isNotEmpty()) pendingEmits.removeFirst()
        } else {
            tableData = CanvasTableData.decode(attachment.uriOrUrl)
            lastEmittedJson = attachment.uriOrUrl
            pendingEmits.clear()
        }
    }

    var dragHandleCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var resizeHandleCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var showDeleteConfirm by remember(attachment.id) { mutableStateOf(false) }
    var showMoveToPageDialog by remember(attachment.id) { mutableStateOf(false) }

    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestOnUpdateGeometry by rememberUpdatedState(onUpdateGeometry)
    val latestOnUpdateTableData by rememberUpdatedState(onUpdateTableData)
    val latestOnMoveToPage by rememberUpdatedState(onMoveToPage)
    val latestOnDelete by rememberUpdatedState(onDelete)
    val latestCanvasZoom by rememberUpdatedState(canvasZoom)

    fun emitTableUpdate(next: CanvasTableData) {
        tableData = next
        val encoded = CanvasTableData.encode(next)
        lastEmittedJson = encoded
        pendingEmits.addLast(encoded)
        if (pendingEmits.size > 32) pendingEmits.removeFirst()
        latestOnUpdateTableData(next)
    }

    var pendingEdge by remember(attachment.id, tableData) { mutableStateOf<TableEdge?>(null) }

    fun requestRemoval(edge: TableEdge) {
        if (edge.populatedCells(tableData) == 0) emitTableUpdate(edge.removeFrom(tableData))
        else pendingEdge = edge
    }

    pendingEdge?.let { edge ->
        val count = edge.populatedCells(tableData)
        val snapshot = tableData
        ConfirmCanvasRemoval(
            title = "Remove last ${edge.label}?",
            message = if (count == 1) "One cell contains text that will be deleted."
                      else "$count cells contain text that will be deleted.",
            onDismiss = { pendingEdge = null },
            onConfirm = {
                if (snapshot == tableData) emitTableUpdate(edge.removeFrom(snapshot))
            }
        )
    }

    val tableBackground = when {
        isEInkMode -> MaterialTheme.colorScheme.surface
        isDarkPaper -> Color(0xFF1E222D)
        else -> Color(0xFFFFFFFF)
    }
    val headerBackground = when {
        isEInkMode -> MaterialTheme.colorScheme.surfaceVariant
        isDarkPaper -> Color(0xFF282E3D)
        else -> Color(0xFFF3F5F8)
    }
    val cellBorderColor = when {
        isEInkMode -> MaterialTheme.colorScheme.outline
        isDarkPaper -> Color(0xFF3E4556)
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val outerBorderColor = canvasCardSelectionBorderColor(
        isSelected = isSelected,
        isDarkPaper = isDarkPaper,
        isEInkMode = isEInkMode,
        primaryColor = MaterialTheme.colorScheme.primary,
        outlineColor = MaterialTheme.colorScheme.outline
    )
    val outerBorderWidth = if (isSelected) 2.dp else 1.dp
    val cellTextColor = when {
        isEInkMode -> MaterialTheme.colorScheme.onSurface
        isDarkPaper -> Color(0xFFF1F3F5)
        else -> Color(0xFF1A1C1E)
    }
    val toolbarContainerColor = when {
        isEInkMode -> MaterialTheme.colorScheme.surface
        isDarkPaper -> Color(0xFF282E3D)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val toolbarContentColor = when {
        isEInkMode -> MaterialTheme.colorScheme.onSurface
        isDarkPaper -> Color(0xFFF1F3F5)
        else -> MaterialTheme.colorScheme.onSurface
    }

    Box(
        modifier = modifier
            .offset { IntOffset(currentX.roundToInt(), currentY.roundToInt()) }
    ) {
        // Table body occupying exact (posX, posY, widthDp, heightDp)
        Box(
            modifier = Modifier
                .size(currentWidthDp.dp, currentHeightDp.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(tableBackground)
                .border(outerBorderWidth, outerBorderColor, RoundedCornerShape(8.dp))
                .pointerInput(attachment.id, isPenMode) {
                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Final
                        )
                        val isStylus = down.type == PointerType.Stylus || down.type == PointerType.Eraser
                        if (!isPenMode || !isStylus) {
                            latestOnSelect()
                        }
                    }
                }
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                for (r in 0 until tableData.rows) {
                    val isHeader = r == 0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .background(if (isHeader) headerBackground else tableBackground)
                    ) {
                        for (c in 0 until tableData.cols) {
                            val cellValue = tableData.cells.getOrNull(r)?.getOrNull(c).orEmpty()
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .border(1.dp, cellBorderColor)
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                BasicTextField(
                                    value = cellValue,
                                    enabled = textEditingEnabled,
                                    onValueChange = { updated ->
                                        latestOnSelect()
                                        emitTableUpdate(tableData.withCellText(r, c, updated))
                                    },
                                    textStyle = TextStyle(
                                        color = cellTextColor,
                                        fontSize = if (isHeader) 13.sp else 12.sp,
                                        fontWeight = if (isHeader) FontWeight.SemiBold else FontWeight.Normal,
                                        lineHeight = 16.sp
                                    ),
                                    cursorBrush = SolidColor(
                                        if (isDarkPaper) Color(0xFF8AB4F8)
                                        else if (isEInkMode) MaterialTheme.colorScheme.onSurface
                                        else MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom-right corner resize handle anchored OUTSIDE the table body (0px overlap on last cell)
        if (isSelected) {
            Box(
                contentAlignment = Alignment.TopStart,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = currentWidthDp.dp, y = currentHeightDp.dp)
                    .size(32.dp)
                    .onGloballyPositioned { resizeHandleCoords = it }
                    .pointerInput(attachment.id) {
                        awaitEachGesture {
                            val down = awaitFirstDown(
                                requireUnconsumed = false,
                                pass = PointerEventPass.Initial
                            )
                            down.consume()
                            val startWindowPos = resizeHandleCoords?.localToWindow(down.position)
                                ?: down.position
                            val startW = currentWidthDp
                            val startH = currentHeightDp
                            var resized = false
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                change.consume()
                                val currWindowPos = resizeHandleCoords?.localToWindow(change.position)
                                    ?: change.position
                                val safeZoom = CanvasZoomHelper.clampZoom(latestCanvasZoom)
                                val totalDxPx = (currWindowPos.x - startWindowPos.x) / safeZoom
                                val totalDyPx = (currWindowPos.y - startWindowPos.y) / safeZoom
                                if (kotlin.math.abs(totalDxPx) > 0.5f || kotlin.math.abs(totalDyPx) > 0.5f) {
                                    resized = true
                                    val safeDensity = density.density.coerceAtLeast(1f)
                                    currentWidthDp = (startW + totalDxPx / safeDensity)
                                        .coerceIn(minTableWidthDp, maxTableSizeDp)
                                    currentHeightDp = (startH + totalDyPx / safeDensity)
                                        .coerceIn(minTableHeightDp, maxTableSizeDp)
                                }
                            }
                            if (resized) {
                                latestOnUpdateGeometry(
                                    currentX,
                                    currentY,
                                    currentWidthDp,
                                    currentHeightDp
                                )
                            }
                        }
                    }
            ) {
                Surface(
                    shape = RoundedCornerShape(topStart = 4.dp, topEnd = 8.dp, bottomStart = 8.dp, bottomEnd = 8.dp),
                    color = if (isEInkMode) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                    modifier = Modifier.size(26.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.OpenInFull,
                            contentDescription = "Resize table",
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }

        // Compact floating control bar right above (or cleanly below when near top) the table when selected
        if (isSelected) {
            val toolbarThresholdPx = with(density) { 42.dp.toPx() }
            val showToolbarAbove = currentY >= toolbarThresholdPx
            val toolbarOffsetY = if (showToolbarAbove) (-40).dp else (currentHeightDp.dp + 4.dp)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = toolbarContainerColor,
                shadowElevation = if (isEInkMode) 0.dp else 3.dp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(y = toolbarOffsetY)
                    .border(
                        width = 1.dp,
                        color = outerBorderColor,
                        shape = RoundedCornerShape(10.dp)
                    )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    // Drag handle
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .onGloballyPositioned { dragHandleCoords = it }
                            .pointerInput(attachment.id) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(
                                        requireUnconsumed = false,
                                        pass = PointerEventPass.Initial
                                    )
                                    down.consume()
                                    val startWindowPos = dragHandleCoords?.localToWindow(down.position)
                                        ?: down.position
                                    val startX = currentX
                                    val startY = currentY
                                    var moved = false
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) {
                                            change.consume()
                                            break
                                        }
                                        change.consume()
                                        val currWindowPos = dragHandleCoords?.localToWindow(change.position)
                                            ?: change.position
                                        val safeZoom = CanvasZoomHelper.clampZoom(latestCanvasZoom)
                                        val totalDxPx = (currWindowPos.x - startWindowPos.x) / safeZoom
                                        val totalDyPx = (currWindowPos.y - startWindowPos.y) / safeZoom
                                        if (kotlin.math.abs(totalDxPx) > 0.5f || kotlin.math.abs(totalDyPx) > 0.5f) {
                                            moved = true
                                            currentX = (startX + totalDxPx).coerceAtLeast(0f)
                                            currentY = (startY + totalDyPx).coerceAtLeast(0f)
                                        }
                                    }
                                    if (moved) {
                                        latestOnUpdateGeometry(
                                            currentX,
                                            currentY,
                                            currentWidthDp,
                                            currentHeightDp
                                        )
                                    }
                                }
                            }
                    ) {
                        Icon(
                            imageVector = Icons.Default.DragIndicator,
                            contentDescription = "Drag table",
                            tint = toolbarContentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    TableControlChip(
                        label = "+R",
                        enabled = tableData.rows < CanvasTableData.MAX_ROWS,
                        contentColor = toolbarContentColor,
                        contentDescription = "Add table row",
                        onClick = { emitTableUpdate(tableData.addRow()) }
                    )
                    TableControlChip(
                        label = "-R",
                        enabled = tableData.rows > CanvasTableData.MIN_ROWS,
                        contentColor = toolbarContentColor,
                        contentDescription = "Remove table row",
                        onClick = { requestRemoval(TableEdge.LAST_ROW) }
                    )
                    TableControlChip(
                        label = "+C",
                        enabled = tableData.cols < CanvasTableData.MAX_COLS,
                        contentColor = toolbarContentColor,
                        contentDescription = "Add table column",
                        onClick = { emitTableUpdate(tableData.addCol()) }
                    )
                    TableControlChip(
                        label = "-C",
                        enabled = tableData.cols > CanvasTableData.MIN_COLS,
                        contentColor = toolbarContentColor,
                        contentDescription = "Remove table column",
                        onClick = { requestRemoval(TableEdge.LAST_COLUMN) }
                    )

                    if (pageCount > 1 && latestOnMoveToPage != null) {
                        TableControlChip(
                            label = "Page ↗",
                            enabled = true,
                            contentColor = if (isEInkMode) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                            contentDescription = "Move table to page",
                            onClick = { showMoveToPageDialog = true }
                        )
                    }

                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Remove table",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    IconButton(
                        onClick = onDismissControls,
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss table controls",
                            tint = toolbarContentColor,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Remove table?") },
            text = { Text("Remove this table from the note?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        latestOnDelete()
                    }
                ) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showMoveToPageDialog && pageCount > 1 && latestOnMoveToPage != null) {
        MoveToPagePickerDialog(
            currentPageIndex = currentPageIndex,
            pageCount = pageCount,
            itemTitle = "Table",
            onDismiss = { showMoveToPageDialog = false },
            onSelectPage = { targetPage ->
                showMoveToPageDialog = false
                latestOnMoveToPage?.invoke(targetPage)
            }
        )
    }
}

@Composable
private fun TableControlChip(
    label: String,
    enabled: Boolean,
    contentColor: Color,
    contentDescription: String? = null,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = contentColor.copy(alpha = if (enabled) 0.10f else 0.04f),
        modifier = Modifier
            .semantics {
                if (contentDescription != null) {
                    this.contentDescription = contentDescription
                }
            }
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 1.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = contentColor.copy(alpha = if (enabled) 1f else 0.38f),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
        )
    }
}

/**
 * Interactive crop dialog showing a live darkened crop window preview over the image,
 * quick aspect presets (Full, Square, 4:3, 16:9), and Left/Right/Top/Bottom edge sliders.
 */
@Composable
fun ImageCropDialog(
    attachment: AttachmentEntity,
    onDismiss: () -> Unit,
    onApplyCrop: (CropRect) -> Unit
) {
    var left by remember(attachment.id) { mutableFloatStateOf(0f) }
    var top by remember(attachment.id) { mutableFloatStateOf(0f) }
    var right by remember(attachment.id) { mutableFloatStateOf(1f) }
    var bottom by remember(attachment.id) { mutableFloatStateOf(1f) }
    var selectedPreset by remember(attachment.id) { mutableStateOf("Full") }

    val minSpan = CropRect.MIN_CROP_SPAN

    fun applyPreset(name: String, l: Float, t: Float, r: Float, b: Float) {
        selectedPreset = name
        left = l
        top = t
        right = r
        bottom = b
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Crop Image") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Bounded image preview with live crop window overlay
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black)
                ) {
                    val cropContext = LocalContext.current
                    val cropPreviewRequest = remember(attachment.uriOrUrl) {
                        ImageRequest.Builder(cropContext)
                            .data(attachment.uriOrUrl)
                            .size(ImageTransformHelper.MAX_DECODE_DIMENSION_PX)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = cropPreviewRequest,
                        contentDescription = attachment.label,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize()
                    )

                    Canvas(modifier = Modifier.matchParentSize()) {
                        val w = size.width
                        val h = size.height
                        val lPx = (left * w).coerceIn(0f, w)
                        val tPx = (top * h).coerceIn(0f, h)
                        val rPx = (right * w).coerceIn(lPx, w)
                        val bPx = (bottom * h).coerceIn(tPx, h)
                        val scrim = Color.Black.copy(alpha = 0.55f)

                        // Top scrim
                        if (tPx > 0f) {
                            drawRect(color = scrim, topLeft = Offset.Zero, size = Size(w, tPx))
                        }
                        // Bottom scrim
                        if (bPx < h) {
                            drawRect(color = scrim, topLeft = Offset(0f, bPx), size = Size(w, h - bPx))
                        }
                        // Left scrim
                        if (lPx > 0f) {
                            drawRect(color = scrim, topLeft = Offset(0f, tPx), size = Size(lPx, bPx - tPx))
                        }
                        // Right scrim
                        if (rPx < w) {
                            drawRect(color = scrim, topLeft = Offset(rPx, tPx), size = Size(w - rPx, bPx - tPx))
                        }

                        // Active crop window border
                        drawRect(
                            color = Color.White,
                            topLeft = Offset(lPx, tPx),
                            size = Size((rPx - lPx).coerceAtLeast(1f), (bPx - tPx).coerceAtLeast(1f)),
                            style = Stroke(width = 2.5.dp.toPx())
                        )

                        // Subtle rule-of-thirds grid lines inside active crop window
                        val cropW = rPx - lPx
                        val cropH = bPx - tPx
                        val gridColor = Color.White.copy(alpha = 0.4f)
                        for (i in 1..2) {
                            val gx = lPx + cropW * (i / 3f)
                            drawLine(gridColor, Offset(gx, tPx), Offset(gx, bPx), strokeWidth = 1f)
                            val gy = tPx + cropH * (i / 3f)
                            drawLine(gridColor, Offset(lPx, gy), Offset(rPx, gy), strokeWidth = 1f)
                        }
                    }
                }

                // Quick preset chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedPreset == "Full",
                        onClick = { applyPreset("Full", 0f, 0f, 1f, 1f) },
                        label = { Text("Full") }
                    )
                    FilterChip(
                        selected = selectedPreset == "Square",
                        onClick = { applyPreset("Square", 0.15f, 0.15f, 0.85f, 0.85f) },
                        label = { Text("Square") }
                    )
                    FilterChip(
                        selected = selectedPreset == "4:3",
                        onClick = { applyPreset("4:3", 0.10f, 0.125f, 0.90f, 0.875f) },
                        label = { Text("4:3") }
                    )
                    FilterChip(
                        selected = selectedPreset == "16:9",
                        onClick = { applyPreset("16:9", 0.05f, 0.22f, 0.95f, 0.78f) },
                        label = { Text("16:9") }
                    )
                }

                // Edge sliders
                Text("Left: ${(left * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
                Slider(
                    value = left,
                    onValueChange = {
                        selectedPreset = "Custom"
                        left = it.coerceIn(0f, (right - minSpan).coerceAtLeast(0f))
                    },
                    valueRange = 0f..1f
                )

                Text("Right: ${(right * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
                Slider(
                    value = right,
                    onValueChange = {
                        selectedPreset = "Custom"
                        right = it.coerceIn((left + minSpan).coerceAtMost(1f), 1f)
                    },
                    valueRange = 0f..1f
                )

                Text("Top: ${(top * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
                Slider(
                    value = top,
                    onValueChange = {
                        selectedPreset = "Custom"
                        top = it.coerceIn(0f, (bottom - minSpan).coerceAtLeast(0f))
                    },
                    valueRange = 0f..1f
                )

                Text("Bottom: ${(bottom * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
                Slider(
                    value = bottom,
                    onValueChange = {
                        selectedPreset = "Custom"
                        bottom = it.coerceIn((top + minSpan).coerceAtMost(1f), 1f)
                    },
                    valueRange = 0f..1f
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onApplyCrop(CropRect(left, top, right, bottom).normalized())
                }
            ) {
                Text("Apply Crop")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun AddLinkDialog(
    onDismiss: () -> Unit,
    onConfirm: (url: String, label: String) -> Unit
) {
    var url by remember { mutableStateOf("https://") }
    var label by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Attach Web Link") },
        text = {
            Column {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Display Label (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = url.trim()
                    if (trimmed.isNotBlank()) {
                        onConfirm(trimmed, label.trim().ifBlank { trimmed })
                    }
                }
            ) { Text("Attach") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Free-positioned, draggable, and renameable audio card rendered directly on the infinite note canvas.
 * Supports dragging via the left drag handle or card body, toggling playback, renaming via dialog,
 * and deletion.
 */
@Composable
fun DraggableAudioCard(
    attachment: AttachmentEntity,
    fallbackX: Float,
    fallbackY: Float,
    canvasZoom: Float = 1f,
    isPlaying: Boolean,
    onToggleAudio: (String) -> Unit,
    onUpdateAttachment: (AttachmentEntity) -> Unit,
    onDeleteAttachment: (AttachmentEntity) -> Unit,
    onBoundsChanged: (Rect) -> Unit = {},
    modifier: Modifier = Modifier,
    canvasWidthPx: Float = 0f,
    isDarkPaper: Boolean = false,
    isEInkMode: Boolean = false
) {
    val density = LocalDensity.current
    val cardWidthDp = 280.dp
    val cardWidthPx = with(density) { cardWidthDp.toPx() }

    val initialX = if (attachment.posX < 0f || attachment.posY < 0f) {
        fallbackX.coerceAtLeast(0f)
    } else {
        attachment.posX
    }
    val initialY = if (attachment.posX < 0f || attachment.posY < 0f) {
        fallbackY.coerceAtLeast(0f)
    } else {
        attachment.posY
    }

    val hasExplicitPos = attachment.posX >= 0f && attachment.posY >= 0f
    var currentX by remember(attachment.id) { mutableFloatStateOf(initialX) }
    var currentY by remember(attachment.id) { mutableFloatStateOf(initialY) }
    var isDragging by remember(attachment.id) { mutableStateOf(false) }
    var cardCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var handleCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var labelCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    LaunchedEffect(
        attachment.id,
        attachment.posX,
        attachment.posY,
        if (hasExplicitPos) 0f else fallbackX,
        if (hasExplicitPos) 0f else fallbackY
    ) {
        if (!isDragging) {
            currentX = initialX
            currentY = initialY
        }
    }

    var showRenameDialog by remember(attachment.id) { mutableStateOf(false) }
    var renameText by remember(attachment.id, attachment.label) { mutableStateOf(attachment.label) }

    val latestAttachment by rememberUpdatedState(attachment)
    val latestCanvasWidthPx by rememberUpdatedState(canvasWidthPx)
    val latestCanvasZoom by rememberUpdatedState(canvasZoom)
    val latestOnToggleAudio by rememberUpdatedState(onToggleAudio)
    val latestOnUpdate by rememberUpdatedState(onUpdateAttachment)
    val latestOnDelete by rememberUpdatedState(onDeleteAttachment)
    val latestOnBoundsChanged by rememberUpdatedState(onBoundsChanged)

    var confirmAudioRemoval by remember(attachment.noteId, attachment.id, attachment.uriOrUrl) {
        mutableStateOf(false)
    }
    if (confirmAudioRemoval) {
        ConfirmCanvasRemoval(
            title = "Remove recording?",
            message = "Remove this recording from the note?\n${attachment.label}",
            onDismiss = { confirmAudioRemoval = false },
            onConfirm = { latestOnDelete(latestAttachment) }
        )
    }

    fun Modifier.audioWindowDragPointerInput(
        coordsProvider: () -> LayoutCoordinates?
    ): Modifier = pointerInput(attachment.id) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            down.consume()
            val startWindowPos = (coordsProvider() ?: cardCoords)?.localToWindow(down.position) ?: down.position
            val startX = currentX
            val startY = currentY
            var moved = false
            isDragging = true
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        change.consume()
                        break
                    }
                    val currWindowPos = (coordsProvider() ?: cardCoords)?.localToWindow(change.position) ?: change.position
                    val safeZoom = CanvasZoomHelper.clampZoom(latestCanvasZoom)
                    val totalDxPx = (currWindowPos.x - startWindowPos.x) / safeZoom
                    val totalDyPx = (currWindowPos.y - startWindowPos.y) / safeZoom
                    if (kotlin.math.abs(totalDxPx) > 0.5f || kotlin.math.abs(totalDyPx) > 0.5f) {
                        moved = true
                        change.consume()
                        val effectiveCanvasW = if (latestCanvasWidthPx.isFinite() && latestCanvasWidthPx > 0f) {
                            latestCanvasWidthPx
                        } else {
                            1200f / safeZoom
                        }
                        val maxX = (effectiveCanvasW - cardWidthPx).coerceAtLeast(0f)
                        currentX = (startX + totalDxPx).coerceIn(0f, maxX)
                        currentY = (startY + totalDyPx).coerceAtLeast(0f)
                    }
                }
            } finally {
                isDragging = false
            }
            if (moved) {
                latestOnUpdate(
                    latestAttachment.copy(
                        posX = currentX,
                        posY = currentY
                    )
                )
            }
        }
    }

    val containerColor = when {
        isEInkMode -> MaterialTheme.colorScheme.surface
        isPlaying && isDarkPaper -> Color(0xFF28344A)
        isPlaying -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
        isDarkPaper -> Color(0xFF232733)
        else -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f)
    }
    val contentColor = when {
        isEInkMode -> MaterialTheme.colorScheme.onSurface
        isDarkPaper -> Color(0xFFF1F3F5)
        isPlaying -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }
    val borderColor = canvasCardSelectionBorderColor(
        isSelected = isPlaying,
        isDarkPaper = isDarkPaper,
        isEInkMode = isEInkMode,
        primaryColor = MaterialTheme.colorScheme.primary,
        outlineColor = MaterialTheme.colorScheme.outline
    )

    val cardShape = RoundedCornerShape(14.dp)

    Surface(
        shape = cardShape,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(if (isPlaying) 1.5.dp else 1.dp, borderColor),
        shadowElevation = if (isEInkMode) 0.dp else 3.dp,
        modifier = modifier
            .offset { IntOffset(currentX.roundToInt(), currentY.roundToInt()) }
            .width(cardWidthDp)
            .onGloballyPositioned { coords ->
                cardCoords = coords
                val pos = coords.positionInParent()
                latestOnBoundsChanged(
                    Rect(
                        offset = pos,
                        size = Size(coords.size.width.toFloat(), coords.size.height.toFloat())
                    )
                )
            }
            .semantics { contentDescription = "Audio attachment: ${attachment.label}" }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(28.dp)
                    .onGloballyPositioned { handleCoords = it }
                    .audioWindowDragPointerInput { handleCoords }
            ) {
                Icon(
                    imageVector = Icons.Default.DragIndicator,
                    contentDescription = "Drag audio card",
                    tint = contentColor.copy(alpha = 0.65f),
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = { latestOnToggleAudio(latestAttachment.uriOrUrl) },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Stop audio" else "Play audio",
                    modifier = Modifier.size(20.dp)
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .onGloballyPositioned { labelCoords = it }
                    .audioWindowDragPointerInput { labelCoords }
                    .padding(vertical = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Audiotrack,
                    contentDescription = null,
                    tint = contentColor.copy(alpha = 0.8f),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = attachment.label,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            IconButton(
                onClick = {
                    renameText = latestAttachment.label
                    showRenameDialog = true
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Rename audio",
                    modifier = Modifier.size(16.dp)
                )
            }
            IconButton(
                onClick = { confirmAudioRemoval = true },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Remove audio",
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Audio") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Audio name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = renameText.trim()
                        if (trimmed.isNotBlank()) {
                            latestOnUpdate(
                                latestAttachment.copy(
                                    label = trimmed,
                                    posX = currentX,
                                    posY = currentY
                                )
                            )
                        }
                        showRenameDialog = false
                    }
                ) {
                    Text("Rename")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
