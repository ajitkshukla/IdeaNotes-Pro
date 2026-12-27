package com.ideanotes.pro.ui

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.ViewSidebar
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ideanotes.pro.ai.WebAiService
import androidx.compose.ui.platform.LocalFocusManager
import com.ideanotes.pro.pdf.annotationIndex
import com.ideanotes.pro.pdf.PdfAnnotationEntry
import com.ideanotes.pro.pdf.PdfAnnotationStore
import com.ideanotes.pro.pdf.pdfPageTarget
import com.ideanotes.pro.pdf.pdfNoteText
import com.ideanotes.pro.pdf.PdfDocumentAnnotations
import com.ideanotes.pro.pdf.PdfMarkupTool
import com.ideanotes.pro.pdf.PdfNormPoint
import com.ideanotes.pro.pdf.PdfPageAnnotationEngine
import com.ideanotes.pro.pdf.PdfPageBookmark
import com.ideanotes.pro.pdf.PdfBookmarkMatches
import com.ideanotes.pro.pdf.PDF_BOOKMARK_NAME_LIMIT
import com.ideanotes.pro.pdf.PdfPageRendererEngine
import com.ideanotes.pro.pdf.PdfPageStroke
import com.ideanotes.pro.pdf.PdfCursor
import com.ideanotes.pro.pdf.pdfCanGoPrevious
import com.ideanotes.pro.pdf.PdfLocatedHit
import com.ideanotes.pro.pdf.PdfHitBox
import com.ideanotes.pro.pdf.PdfWindow
import com.ideanotes.pro.pdf.AnnotationKind
import kotlinx.coroutines.ensureActive
import com.ideanotes.pro.pdf.PdfStickyNote
import com.ideanotes.pro.pdf.PdfViewportCachePolicy
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val PDF_COLOR_SWATCHES = listOf(
    "Black" to 0xFF1A1C1EL,
    "Blue" to 0xFF1565C0L,
    "Red" to 0xFFD32F2FL,
    "Green" to 0xFF2E7D32L,
    "Yellow" to 0xFFFFEB3BL,
    "Pink" to 0xFFEC407AL,
    "Orange" to 0xFFFB8C00L
)

private val PDF_WIDTH_PRESETS = listOf(
    "Thin" to 0.0028f,
    "Med" to 0.0055f,
    "Thick" to 0.0110f
)

private const val PDF_HIGHLIGHTER_ALPHA = 0.35f
private const val PDF_HIGHLIGHTER_WIDTH_MULTIPLIER = 3.2f
private const val PDF_ERASER_RADIUS_NORM = 0.022f
private val PDF_DARK_PAGE_BG = Color(0xFF1A1B1E)

/**
 * Linear RGBA color matrix mapping white PDF pages (#FFFFFF) to matte charcoal
 * (#1A1B1E) and black text (#000000) to soft off-white (#E4E6EB) while keeping
 * alpha untouched. Applied strictly to rendered PDF page bitmaps so user ink,
 * highlights, sticky notes, and exported PDFs keep their original colors.
 */
internal fun pdfDarkModeColorMatrix(): FloatArray = floatArrayOf(
    -0.792f, 0f, 0f, 0f, 228f,
    0f, -0.796f, 0f, 0f, 230f,
    0f, 0f, -0.804f, 0f, 235f,
    0f, 0f, 0f, 1f, 0f
)

private val PDF_INLINE_NOTE_COLORS = listOf(
    "Cream" to 0xFFFFF9C4L,
    "Sky" to 0xFFE3F2FDL,
    "Mint" to 0xFFE8F5E9L,
    "Rose" to 0xFFFCE4ECL,
    "White" to 0xFFFFFFFFL
)

private val PDF_INLINE_NOTE_FONT_SIZES = listOf(
    "Small" to 11f,
    "Med" to 13f,
    "Large" to 16f
)

private data class StickyNoteDialogState(
    val pageIndex: Int,
    val existingNote: PdfStickyNote?,
    val nx: Float,
    val ny: Float,
    val isInlineBox: Boolean = existingNote?.isInlineBox ?: false
)

private data class SnipSelection(
    val startNx: Float,
    val startNy: Float,
    val endNx: Float,
    val endNy: Float
)

private fun PointerType.isPen() = this == PointerType.Stylus || this == PointerType.Eraser

// One guard for the entire scroll viewport. A palm can rest on a different
// page from the pen and remain there after the pen is lifted.
internal class PdfPalmGuard {
    private var blocking = false
    private var penAt: Long? = null
    private var delayedPalm = false

    fun suppressTouch(
        penContact: Boolean,
        touchPressed: Boolean,
        uptimeMillis: Long = 0,
        annotationEnabled: Boolean = false,
        newSingleTouch: Boolean = false,
        pinching: Boolean = false
    ): Boolean {
        if (penContact) penAt = uptimeMillis
        // Any touch overlapping the pen must lift, even if another finger joins.
        if (penContact || blocking) {
            blocking = touchPressed
            delayedPalm = false
            return true
        }
        // A palm can land just after pen-up. Only quarantine a new single
        // annotation contact, never pan-only navigation or an intentional pinch.
        if (pinching) delayedPalm = false
        val lastPen = penAt
        if (annotationEnabled && newSingleTouch && !pinching && lastPen != null &&
            uptimeMillis - lastPen in 0L..500L
        ) delayedPalm = true
        val suppress = delayedPalm
        if (!touchPressed) delayedPalm = false
        return suppress
    }
}

internal fun pdfCanEditNote(tool: PdfMarkupTool): Boolean =
    tool == PdfMarkupTool.TEXT_NOTE || tool == PdfMarkupTool.STICKY_NOTE

private fun Modifier.protectPdfViewport(
    engine: PdfPageRendererEngine,
    annotationEnabled: androidx.compose.runtime.State<Boolean>
) = pointerInput(engine) {
    awaitPointerEventScope {
        val guard = PdfPalmGuard()
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val fingers = event.changes.count { it.type == PointerType.Touch && it.pressed }
            val suppress = guard.suppressTouch(
                penContact = event.changes.any { it.type.isPen() && (it.pressed || it.previousPressed) },
                touchPressed = fingers > 0,
                uptimeMillis = event.changes.firstOrNull()?.uptimeMillis ?: continue,
                annotationEnabled = annotationEnabled.value,
                newSingleTouch = fingers == 1 && event.changes.any {
                    it.type == PointerType.Touch && it.pressed && !it.previousPressed
                },
                pinching = fingers >= 2
            )
            if (suppress) {
                event.changes.forEach { if (it.type == PointerType.Touch) it.consume() }
            }
        }
    }
}

internal enum class PdfGesture { PEN, PINCH, SINGLE }

internal fun pdfGesture(pressed: List<PointerType>): PdfGesture = when {
    pressed.any { it.isPen() } -> PdfGesture.PEN
    pressed.size >= 2 && pressed.all { it == PointerType.Touch } -> PdfGesture.PINCH
    else -> PdfGesture.SINGLE
}

private fun PointerEvent.pdfGesture(): PdfGesture =
    pdfGesture(changes.mapNotNull { if (it.pressed) it.type else null })

@Composable
fun PdfDocumentAnnotatorPane(
    pdfFile: File,
    displayName: String,
    onClose: () -> Unit,
    onExportAnnotatedPdf: (File, PdfDocumentAnnotations) -> Unit,
    onShowStatus: (String) -> Unit,
    modifier: Modifier = Modifier,
    isFullScreen: Boolean = false,
    onToggleFullScreen: () -> Unit = {},
    onSnipRegionToNote: (imageUri: String, pageNumber: Int) -> Unit = { _, _ -> },
    onInsertTextToNote: (text: String, pageNumber: Int) -> Unit = { _, _ -> },
    selectedWebAi: WebAiService = WebAiService.GEMINI,
    onAskWebAiWithPage: (pdfName: String, pageNumber: Int, pageText: String) -> Unit = { _, _, _ -> },
    pendingClipboardAiReply: String? = null,
    onConsumeClipboardAiReplyAsPdfNote: () -> Unit = {},
    darkMode: Boolean = false
) {
    val fileKey = pdfFile.absolutePath
    var invertPdfInDarkMode by remember(fileKey, darkMode) { mutableStateOf(darkMode) }
    val darkPdfColorFilter = remember { ColorFilter.colorMatrix(ColorMatrix(pdfDarkModeColorMatrix())) }
    val effectiveDarkPageFilter = if (invertPdfInDarkMode) darkPdfColorFilter else null
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    val engineResult = remember(fileKey) {
        runCatching { PdfPageRendererEngine(pdfFile) }
    }
    val engine = engineResult.getOrNull()

    if (engine == null || engine.pageCount <= 0) {
        Surface(
            modifier = modifier
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Unable to open PDF: $displayName",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = engineResult.exceptionOrNull()?.message
                        ?: "The PDF file may be missing or corrupted.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onClose) {
                    Text("Back to Notes")
                }
            }
        }
        return
    }

    val pageCount = engine.pageCount
    val listState = rememberLazyListState()

    var annotationEngine by remember(fileKey) { mutableStateOf(PdfPageAnnotationEngine()) }
    var annotationsLoaded by remember(fileKey) { mutableStateOf(false) }
    var annotationRevision by remember(fileKey) { mutableIntStateOf(0) }
    var currentPage by remember(fileKey) { mutableIntStateOf(0) }

    var activeTool by remember(fileKey) { mutableStateOf(PdfMarkupTool.PEN) }
    var allowFingerDraw by remember(fileKey) { mutableStateOf(false) }
    val touchCanAnnotate = rememberUpdatedState(
        pdfCanEditNote(activeTool) || activeTool == PdfMarkupTool.SNIP_TO_NOTE ||
            activeTool == PdfMarkupTool.TEXT_SELECT ||
            (allowFingerDraw && activeTool != PdfMarkupTool.PAN_ONLY)
    )
    var selectedPdfText by remember(fileKey) { mutableStateOf("") }
    var selectedPdfTextPage by remember(fileKey) { mutableIntStateOf(-1) }
    var selectedPdfTextBoxes by remember(fileKey) { mutableStateOf<List<PdfHitBox>>(emptyList()) }
    var activeColorArgb by remember(fileKey) { mutableStateOf(0xFF1565C0L) }
    var activeWidthNorm by remember(fileKey) { mutableFloatStateOf(0.0055f) }
    var zoomScale by remember(fileKey) { mutableFloatStateOf(1.0f) }

    var showSidebar by remember(fileKey) { mutableStateOf(false) }
    var sidebarTab by remember(fileKey) { mutableIntStateOf(0) } // 0 = All Pages, 1 = Bookmarks, 2 = Annotations
    var showSearchBar by remember(fileKey) { mutableStateOf(false) }
    var searchQuery by remember(fileKey) { mutableStateOf("") }
    class SearchRequest(val text: String, val cursors: List<PdfCursor>, val backwards: Boolean = false) {
        val origin = listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
    }
    var submittedSearch by remember(fileKey) { mutableStateOf<SearchRequest?>(null) }
    var cursors by remember(fileKey) { mutableStateOf(listOf(PdfCursor())) }
    var window by remember(fileKey) { mutableStateOf(PdfWindow(emptyList(), null, 0)) }
    var pendingHit by remember(fileKey) { mutableStateOf<PdfLocatedHit?>(null) }
    LaunchedEffect(isFullScreen, showSearchBar) {
        if (isFullScreen || !showSearchBar) {
            submittedSearch = null
            pendingHit = null
        }
    }
    val isSearching = submittedSearch != null
    val searchHits = window.hits
    var activeHitIndex by remember(fileKey) { mutableIntStateOf(0) }
    var hasSearched by remember(fileKey) { mutableStateOf(false) }

    var showGoToPageDialog by remember(fileKey) { mutableStateOf(false) }
    var goToPageInput by remember(fileKey) { mutableStateOf("") }
    var stickyDialog by remember(fileKey) { mutableStateOf<StickyNoteDialogState?>(null) }
    var showPageTextDialog by remember(fileKey) { mutableStateOf(false) }
    var pageTextDialogPage by remember(fileKey) { mutableIntStateOf(0) }
    var extractedPageText by remember(fileKey) { mutableStateOf("") }
    var isExtractingPageText by remember(fileKey) { mutableStateOf(false) }

    var isScrubbing by remember(fileKey) { mutableStateOf(false) }
    var scrubPageFloat by remember(fileKey) { mutableFloatStateOf(0f) }

    var saveFailed by remember(fileKey) { mutableStateOf(false) }
    var retrySave by remember(fileKey) { mutableIntStateOf(0) }
    var savedRevision by remember(fileKey) { mutableIntStateOf(0) }
    var loadFailed by remember(fileKey) { mutableStateOf(false) }
    var editorReady by remember(fileKey) { mutableStateOf(false) }
    var editorBusy by remember(fileKey) { mutableStateOf(false) }
    DisposableEffect(fileKey) {
        val editor = try {
            PdfAnnotationStore.tryOpenEditor(pdfFile)
        } catch (_: Exception) {
            loadFailed = true
            null
        }
        editorReady = editor != null
        editorBusy = editor == null && !loadFailed
        onDispose {
            try {
                if (editor != null && annotationsLoaded) {
                    annotationEngine.lastOpenedPage = currentPage
                    val finalSnapshot = annotationEngine.snapshot()
                    PdfAnnotationStore.enqueue {
                        PdfAnnotationStore.saveAtomic(pdfFile, finalSnapshot)
                    }.invokeOnCompletion { failure ->
                        if (failure != null) {
                            android.os.Handler(context.mainLooper).post {
                                onShowStatus("Could not save PDF annotations for $displayName")
                            }
                        }
                    }
                }
            } finally {
                // A new editor's queued load must follow the final save above.
                editor?.close()
                engine.close()
            }
        }
    }

    // Load sidecar annotations on IO and jump to lastOpenedPage
    if (editorReady) LaunchedEffect(fileKey) {
        val loaded = try {
            PdfAnnotationStore.enqueue { PdfAnnotationStore.load(pdfFile) }.await()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            loadFailed = true
            return@LaunchedEffect
        }
        val restoredEngine = PdfPageAnnotationEngine(loaded)
        val startPage = PdfViewportCachePolicy.clampPageIndex(loaded.lastOpenedPage, pageCount)
        restoredEngine.lastOpenedPage = startPage
        annotationEngine = restoredEngine
        currentPage = startPage
        scrubPageFloat = startPage.toFloat()
        annotationsLoaded = true
        annotationRevision++
        if (startPage > 0) {
            listState.scrollToItem(startPage)
        }
    }

    if (!annotationsLoaded) {
        Column(modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (editorBusy) {
                Text("This PDF is already open. Close the other editor before reopening it here.")
            } else if (loadFailed) {
                Text("Could not read PDF annotations. The original file is unchanged.")
            } else {
                CircularProgressIndicator()
            }
            Button(onClick = onClose) { Text("Back to Notes") }
        }
        return
    }

    // Track current visible page from LazyColumn
    LaunchedEffect(listState, pageCount) {
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val visible = layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) {
                listState.firstVisibleItemIndex
            } else {
                val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                visible.minByOrNull { item ->
                    abs((item.offset + item.size / 2) - viewportCenter)
                }?.index ?: listState.firstVisibleItemIndex
            }
        }
            .distinctUntilChanged()
            .collect { visibleIdx ->
                val clamped = PdfViewportCachePolicy.clampPageIndex(visibleIdx, pageCount)
                currentPage = clamped
                if (!isScrubbing) {
                    scrubPageFloat = clamped.toFloat()
                }
            }
    }

    // Persist annotations asynchronously when modified or when page changes
    LaunchedEffect(fileKey, annotationRevision, currentPage, retrySave) {
        val revision = annotationRevision
        annotationEngine.lastOpenedPage = currentPage
        delay(250L)
        val snap = annotationEngine.snapshot()
        try {
            PdfAnnotationStore.enqueue { PdfAnnotationStore.saveAtomic(pdfFile, snap) }.await()
            savedRevision = revision
            saveFailed = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            saveFailed = true
        }
    }

    val jumpToPage: (Int) -> Unit = { target ->
        submittedSearch = null
        pendingHit = null
        val clamped = PdfViewportCachePolicy.clampPageIndex(target, pageCount)
        currentPage = clamped
        scrubPageFloat = clamped.toFloat()
        coroutineScope.launch {
            listState.scrollToItem(clamped)
        }
    }

    val exportCopy: () -> Unit = {
        annotationEngine.lastOpenedPage = currentPage
        onExportAnnotatedPdf(pdfFile, annotationEngine.snapshot())
    }

    val askWebAiCurrentPage: () -> Unit = {
        val targetPage = currentPage
        coroutineScope.launch {
            val pageText = withContext(Dispatchers.IO) {
                engine.extractPageText(targetPage)
            }
            onAskWebAiWithPage(displayName, targetPage + 1, pageText)
        }
    }

    val isCurrentBookmarked = remember(annotationRevision, currentPage) {
        annotationEngine.isBookmarked(currentPage)
    }
    val annotatedPagesCount = remember(annotationRevision) {
        annotationEngine.totalAnnotatedPages()
    }
    val canUndo = remember(annotationRevision) { annotationEngine.canUndo() }
    val canRedo = remember(annotationRevision) { annotationEngine.canRedo() }
    val bookmarksList = remember(annotationRevision) { annotationEngine.bookmarks() }

    // Go-to-Page Dialog
    val openPagePicker: () -> Unit = {
        goToPageInput = (currentPage + 1).toString()
        showGoToPageDialog = true
    }
    if (showGoToPageDialog) {
        val target = pdfPageTarget(goToPageInput, pageCount)
        val go: () -> Unit = {
            if (target != null) {
                jumpToPage(target)
                showGoToPageDialog = false
            }
        }
        AlertDialog(
            onDismissRequest = { showGoToPageDialog = false },
            title = { Text("Go to Page") },
            text = {
                OutlinedTextField(
                    value = goToPageInput,
                    onValueChange = { input ->
                        goToPageInput = input
                    },
                    label = { Text("Page number") },
                    isError = goToPageInput.isNotBlank() && target == null,
                    supportingText = { Text("Enter a page from 1 to $pageCount") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Go
                    ),
                    keyboardActions = KeyboardActions(onGo = { go() }),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(enabled = target != null, onClick = go) {
                    Text("Go")
                }
            },
            dismissButton = {
                TextButton(onClick = { showGoToPageDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Sticky Note & Inline Typed Note Add / Edit / Delete Dialog
    stickyDialog?.let { dlg ->
        var noteText by remember(dlg) { mutableStateOf(dlg.existingNote?.text.orEmpty()) }
        var noteColorArgb by remember(dlg) {
            mutableStateOf(
                dlg.existingNote?.colorArgb
                    ?: if (dlg.isInlineBox) 0xFFFFF9C4L else 0xFFFFF59DL
            )
        }
        var noteFontSizeSp by remember(dlg) {
            mutableFloatStateOf(dlg.existingNote?.fontSizeSp ?: 13f)
        }
        val noteWidthNorm = dlg.existingNote?.widthNorm ?: if (dlg.isInlineBox) 0.32f else 0.28f

        AlertDialog(
            onDismissRequest = { stickyDialog = null },
            title = {
                Text(
                    when {
                        dlg.isInlineBox && dlg.existingNote != null ->
                            "Edit Note on Page ${dlg.pageIndex + 1}"
                        dlg.isInlineBox ->
                            "Write Note on Page ${dlg.pageIndex + 1}"
                        dlg.existingNote != null ->
                            "Edit Sticky Note (Page ${dlg.pageIndex + 1})"
                        else ->
                            "Add Sticky Note (Page ${dlg.pageIndex + 1})"
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text(if (dlg.isInlineBox) "Typed note on PDF" else "Note text") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (dlg.isInlineBox) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Tint:", style = MaterialTheme.typography.labelSmall)
                            for ((_, argb) in PDF_INLINE_NOTE_COLORS) {
                                val selected = noteColorArgb == argb
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                            shape = CircleShape
                                        )
                                        .clickable { noteColorArgb = argb }
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Size:", style = MaterialTheme.typography.labelSmall)
                            for ((label, spVal) in PDF_INLINE_NOTE_FONT_SIZES) {
                                FilterChip(
                                    selected = abs(noteFontSizeSp - spVal) < 0.5f,
                                    onClick = { noteFontSizeSp = spVal },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = pdfNoteText(noteText) != null,
                    onClick = {
                        val trimmed = pdfNoteText(noteText)
                        if (trimmed != null) {
                            val updated = PdfStickyNote(
                                id = dlg.existingNote?.id ?: UUID.randomUUID().toString(),
                                pageIndex = dlg.pageIndex,
                                nx = dlg.nx,
                                ny = dlg.ny,
                                text = trimmed,
                                colorArgb = noteColorArgb,
                                isInlineBox = dlg.isInlineBox,
                                widthNorm = noteWidthNorm,
                                fontSizeSp = noteFontSizeSp
                            )
                            annotationEngine.addOrUpdateStickyNote(updated)
                            annotationRevision++
                            stickyDialog = null
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (dlg.existingNote != null) {
                        TextButton(
                            onClick = {
                                annotationEngine.deleteStickyNote(dlg.pageIndex, dlg.existingNote.id)
                                annotationRevision++
                                stickyDialog = null
                            }
                        ) {
                            Text("Delete", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(onClick = { stickyDialog = null }) {
                        Text("Cancel")
                    }
                }
            }
        )
    }

    // Copy & Paste Page Text Dialog
    if (showPageTextDialog) {
        AlertDialog(
            onDismissRequest = { showPageTextDialog = false },
            title = { Text("Page ${pageTextDialogPage + 1} Text") },
            text = {
                if (isExtractingPageText) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Extracting text from Page ${pageTextDialogPage + 1}...",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    SelectionContainer {
                        OutlinedTextField(
                            value = extractedPageText,
                            onValueChange = { extractedPageText = it },
                            label = { Text("Select or trim excerpt") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp, max = 300.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(extractedPageText))
                            onShowStatus("Copied page text.")
                        },
                        enabled = !isExtractingPageText && extractedPageText.isNotBlank()
                    ) {
                        Text("Copy")
                    }
                    Button(
                        onClick = {
                            onInsertTextToNote(extractedPageText.trim(), pageTextDialogPage + 1)
                            showPageTextDialog = false
                        },
                        enabled = !isExtractingPageText && extractedPageText.isNotBlank()
                    ) {
                        Text("Paste to Note")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showPageTextDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    val cornerRadius = if (isFullScreen) 0.dp else 12.dp
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .then(
                if (isFullScreen) Modifier
                else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(cornerRadius))
            ),
        shape = RoundedCornerShape(cornerRadius),
        color = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Top Bar: Close, Title, Page Chip, Bookmark, Sidebar, Search, Copy Text, Full Screen, Export
            if (!isFullScreen) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TextButton(
                        onClick = onClose,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Notes",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Notes", style = MaterialTheme.typography.labelLarge)
                    }

                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 160.dp)
                    )

                    AssistChip(
                        onClick = openPagePicker,
                        label = {
                            Text(
                                text = "Page ${currentPage + 1} / $pageCount",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    )

                    IconButton(
                        onClick = {
                            val added = annotationEngine.toggleBookmark(
                                pageIndex = currentPage,
                                label = "Page ${currentPage + 1}"
                            )
                            annotationRevision++
                            onShowStatus(
                                if (added) "Bookmarked page ${currentPage + 1}."
                                else "Removed bookmark from page ${currentPage + 1}."
                            )
                        }
                    ) {
                        Icon(
                            imageVector = if (isCurrentBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = if (isCurrentBookmarked) "Remove Bookmark" else "Bookmark Page",
                            tint = if (isCurrentBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(onClick = { showSidebar = !showSidebar }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ViewSidebar,
                            contentDescription = "Pages, bookmarks and annotations",
                            tint = if (showSidebar) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(onClick = { showSearchBar = !showSearchBar; submittedSearch = null }) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search PDF Text",
                            tint = if (showSearchBar) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = {
                            val targetPage = currentPage
                            pageTextDialogPage = targetPage
                            extractedPageText = ""
                            isExtractingPageText = true
                            showPageTextDialog = true
                            coroutineScope.launch {
                                val textResult = engine.extractPageText(targetPage)
                                extractedPageText = if (textResult.isNotBlank()) {
                                    textResult
                                } else if (!engine.isNativeSearchSupported()) {
                                    "PDF text extraction requires Android 15 (API 35) or newer. You can still use Snip to capture any region as an image."
                                } else {
                                    "No embedded text layer found on Page ${targetPage + 1} (it may be a scanned image). You can use Snip to capture a region."
                                }
                                isExtractingPageText = false
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy Page Text",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(onClick = onToggleFullScreen) {
                        Icon(
                            imageVector = if (isFullScreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                            contentDescription = if (isFullScreen) "Exit Full Screen" else "Full Screen",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    FilledTonalButton(
                        onClick = askWebAiCurrentPage,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "Ask ${selectedWebAi.shortLabel}",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Ask ${selectedWebAi.shortLabel}",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }

                    OutlinedButton(
                        onClick = exportCopy,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FileDownload,
                            contentDescription = "Export Annotated PDF",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Export copy", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            }

            // 2. Inline Search Bar (optional)
            if (!isFullScreen && showSearchBar) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 1.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        if (!engine.isNativeSearchSupported()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "In-PDF text search requires Android 15 (API 35) or newer.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { showSearchBar = false; submittedSearch = null }) {
                                    Icon(Icons.Default.Close, contentDescription = "Close Search")
                                }
                            }
                        } else {
                            fun resetSearch() {
                                submittedSearch = null
                                pendingHit = null
                                cursors = listOf(PdfCursor())
                                activeHitIndex = 0
                                window = PdfWindow(emptyList(), null, 0)
                                hasSearched = false
                            }
                            val runSearch: () -> Unit = {
                                if (!isSearching && searchQuery.isNotBlank()) {
                                    resetSearch()
                                    submittedSearch = SearchRequest(searchQuery.trim(), cursors)
                                }
                            }
                            // Leaving search or editing the query cancels the pending jump.
                            LaunchedEffect(fileKey, submittedSearch) {
                                val request = submittedSearch ?: return@LaunchedEffect
                                try {
                                    val result = engine.findWindow(request.text, request.cursors.last())
                                    if (submittedSearch === request && showSearchBar && !isFullScreen) {
                                        window = result
                                        cursors = request.cursors
                                        activeHitIndex = if (request.backwards) result.hits.lastIndex.coerceAtLeast(0) else 0
                                        hasSearched = true
                                        if (!listState.isScrollInProgress && request.origin ==
                                            (listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset)) {
                                            pendingHit = result.hits.getOrNull(activeHitIndex)
                                        }
                                    }
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    if (submittedSearch === request) onShowStatus("Could not search this PDF.")
                                } finally {
                                    if (submittedSearch === request) submittedSearch = null
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = {
                                        searchQuery = it
                                        resetSearch()
                                    },
                                    placeholder = { Text("Search inside PDF...") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = runSearch,
                                    enabled = searchQuery.isNotBlank() && !isSearching
                                ) {
                                    Text(if (isSearching) "Searching..." else "Find")
                                }
                                if (hasSearched && !isSearching) {
                                    Text(
                                        text = if (searchHits.isEmpty()) (if (window.failures > 0) "Incomplete" else "0 hits")
                                        else "${(cursors.size - 1) * 200 + activeHitIndex + 1} / ${(cursors.size - 1) * 200 + searchHits.size}" +
                                            if (window.next != null) "+" else "",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (activeHitIndex == 0 && cursors.size > 1) {
                                            pendingHit = null
                                            submittedSearch = SearchRequest(searchQuery.trim(), cursors.dropLast(1), true)
                                        } else if (searchHits.isNotEmpty()) {
                                            activeHitIndex = if (activeHitIndex == 0) searchHits.lastIndex else activeHitIndex - 1
                                            pendingHit = searchHits[activeHitIndex]
                                        }
                                    },
                                    enabled = pdfCanGoPrevious(hasSearched, isSearching, window, cursors.size, activeHitIndex)
                                ) {
                                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Previous Hit")
                                }
                                IconButton(
                                    onClick = {
                                        val more = window.next
                                        if (activeHitIndex == searchHits.lastIndex && more != null) {
                                            pendingHit = null
                                            submittedSearch = SearchRequest(searchQuery.trim(), cursors + more)
                                        } else if (searchHits.isNotEmpty()) {
                                            activeHitIndex = (activeHitIndex + 1) % searchHits.size
                                            pendingHit = searchHits[activeHitIndex]
                                        }
                                    },
                                    enabled = !isSearching && searchHits.isNotEmpty() &&
                                        (activeHitIndex < searchHits.lastIndex || window.next != null || cursors.size == 1)
                                ) {
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Next Hit")
                                }
                                IconButton(onClick = { showSearchBar = false; submittedSearch = null }) {
                                    Icon(Icons.Default.Close, contentDescription = "Close Search")
                                }
                            }
                            if (hasSearched && window.failures > 0) {
                                Text("Incomplete search · ${window.failures} page(s) could not be read in this batch.",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            // 3. Markup Toolbar
            if (!isFullScreen) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 0.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val toolItems = listOf(
                        Triple(PdfMarkupTool.PAN_ONLY, "Pan", Icons.Default.PanTool),
                        Triple(PdfMarkupTool.PEN, "Pen", Icons.Default.Brush),
                        Triple(PdfMarkupTool.HIGHLIGHTER, "Highlight", Icons.Default.BorderColor),
                        Triple(PdfMarkupTool.TEXT_SELECT, "Select", Icons.Default.SelectAll),
                        Triple(PdfMarkupTool.TEXT_NOTE, "Type", Icons.Default.TextFields),
                        Triple(PdfMarkupTool.SNIP_TO_NOTE, "Snip", Icons.Default.Crop),
                        Triple(PdfMarkupTool.SHAPE_LINE, "Line", Icons.Default.HorizontalRule),
                        Triple(PdfMarkupTool.SHAPE_RECT, "Rect", Icons.Default.CropSquare),
                        Triple(PdfMarkupTool.STICKY_NOTE, "Note", Icons.AutoMirrored.Filled.StickyNote2),
                        Triple(PdfMarkupTool.ERASER, "Eraser", Icons.Default.CleaningServices)
                    )
                    for ((tool, label, icon) in toolItems) {
                        FilterChip(
                            selected = activeTool == tool,
                            onClick = { activeTool = tool },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        )
                    }

                    VerticalDivider(modifier = Modifier.height(24.dp))

                    FilterChip(
                        selected = allowFingerDraw,
                        onClick = { allowFingerDraw = !allowFingerDraw },
                        label = { Text("Finger Draw", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.TouchApp,
                                contentDescription = "Toggle Finger Draw",
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    )

                    VerticalDivider(modifier = Modifier.height(24.dp))

                    IconButton(
                        onClick = {
                            if (annotationEngine.undo()) {
                                annotationRevision++
                            }
                        },
                        enabled = canUndo
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Undo,
                            contentDescription = "Undo"
                        )
                    }
                    IconButton(
                        onClick = {
                            if (annotationEngine.redo()) {
                                annotationRevision++
                            }
                        },
                        enabled = canRedo
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Redo,
                            contentDescription = "Redo"
                        )
                    }

                    VerticalDivider(modifier = Modifier.height(24.dp))

                    // Zoom Controls: - / 100% / +
                    IconButton(
                        onClick = { zoomScale = (zoomScale - 0.25f).coerceIn(1.0f, 3.5f) },
                        enabled = zoomScale > 1.01f
                    ) {
                        Icon(Icons.Default.ZoomOut, contentDescription = "Zoom Out")
                    }
                    TextButton(
                        onClick = { zoomScale = 1.0f },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${(zoomScale * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    IconButton(
                        onClick = { zoomScale = (zoomScale + 0.25f).coerceIn(1.0f, 3.5f) },
                        enabled = zoomScale < 3.49f
                    ) {
                        Icon(Icons.Default.ZoomIn, contentDescription = "Zoom In")
                    }

                    if (darkMode) {
                        VerticalDivider(modifier = Modifier.height(24.dp))
                        FilterChip(
                            selected = invertPdfInDarkMode,
                            onClick = { invertPdfInDarkMode = !invertPdfInDarkMode },
                            label = {
                                Text(
                                    text = if (invertPdfInDarkMode) "Dark PDF" else "Original",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (invertPdfInDarkMode) Icons.Default.DarkMode else Icons.Default.LightMode,
                                    contentDescription = if (invertPdfInDarkMode) "Switch to original bright PDF colors" else "Adapt PDF for dark mode",
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        )
                    }

                    VerticalDivider(modifier = Modifier.height(24.dp))

                    // Color Swatches
                    for ((colorName, argb) in PDF_COLOR_SWATCHES) {
                        val isSelected = activeColorArgb == argb
                        Box(
                            modifier = Modifier
                                .semantics {
                                    contentDescription = "$colorName ink"
                                    selected = isSelected
                                }
                                .clickable { activeColorArgb = argb }
                                .padding(8.dp)
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                        )
                    }

                    VerticalDivider(modifier = Modifier.height(24.dp))

                    // Width Presets
                    for ((wLabel, wNorm) in PDF_WIDTH_PRESETS) {
                        FilterChip(
                            selected = abs(activeWidthNorm - wNorm) < 0.0005f,
                            onClick = { activeWidthNorm = wNorm },
                            label = { Text(wLabel, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            // 4. Main Content Area: Optional Thumbnails/Bookmarks Sidebar + Virtualized 500+ Page LazyColumn
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                AnimatedVisibility(
                    visible = !isFullScreen && showSidebar,
                    enter = expandHorizontally(),
                    exit = shrinkHorizontally()
                ) {
                    Row(modifier = Modifier.fillMaxHeight()) {
                        PdfNavigationSidebar(
                            engine = engine,
                            pageCount = pageCount,
                            currentPage = currentPage,
                            selectedTab = sidebarTab,
                            bookmarks = bookmarksList,
                            annotationEngine = annotationEngine,
                            annotationRevision = annotationRevision,
                            onSelectTab = { sidebarTab = it },
                            onSelectPage = jumpToPage,
                            onBookmarksChanged = { annotationRevision++ },
                            invertColors = invertPdfInDarkMode,
                            pageColorFilter = effectiveDarkPageFilter,
                            modifier = Modifier
                                .width(220.dp)
                                .fillMaxHeight()
                        )
                        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.45f))
                ) {
                    val viewportWidthDp = maxWidth
                    val contentWidthDp = (viewportWidthDp * zoomScale).coerceAtLeast(viewportWidthDp)
                    val horizontalPaddingDp = 16.dp
                    val pageRenderWidthPx = with(density) {
                        ((contentWidthDp - horizontalPaddingDp * 2).coerceAtLeast(240.dp))
                            .toPx()
                            .roundToInt()
                            .coerceIn(320, PdfViewportCachePolicy.MAX_BITMAP_LONG_EDGE_PX)
                    }
                    val hScrollState = rememberScrollState()
                    LaunchedEffect(engine, pendingHit, showSearchBar, isFullScreen) {
                        val hit = pendingHit ?: return@LaunchedEffect
                        if (!showSearchBar || isFullScreen) return@LaunchedEffect
                        try {
                            val box = hit.boxes.firstOrNull()
                            val ratio = engine.getPageAspectRatio(hit.page).coerceIn(0.35f, 3f)
                            if (pendingHit != hit || listState.isScrollInProgress) return@LaunchedEffect
                            val width = with(density) { (contentWidthDp - horizontalPaddingDp * 2).toPx() }
                            val viewport = listState.layoutInfo.viewportSize
                            val y = ((box?.top ?: 0f) * width / ratio - viewport.height * .32f)
                                .roundToInt().coerceAtLeast(0)
                            listState.scrollToItem(hit.page, y)
                            if (pendingHit !== hit) return@LaunchedEffect
                            if (box != null && hScrollState.maxValue > 0) {
                                val x = (box.left * width - viewport.width * .2f).roundToInt()
                                hScrollState.scrollTo(x.coerceIn(0, hScrollState.maxValue))
                            }
                        } finally {
                            if (pendingHit === hit) pendingHit = null
                        }
                    }

                    // Prefetch nearby pages using PdfViewportCachePolicy
                    LaunchedEffect(engine, currentPage, pageRenderWidthPx, listState.isScrollInProgress) {
                        // Give visible pages priority while flinging, scrubbing or zooming.
                        if (listState.isScrollInProgress) return@LaunchedEffect
                        delay(150L)
                        val prefetchPages = PdfViewportCachePolicy.pagesToPrefetch(
                            currentPage = currentPage,
                            pageCount = pageCount
                        )
                        for (idx in prefetchPages) {
                            engine.renderPage(
                                pageIndex = idx,
                                requestedWidthPx = pageRenderWidthPx,
                                currentCenterPage = currentPage
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .protectPdfViewport(engine, touchCanAnnotate)
                            .horizontalScroll(hScrollState, enabled = zoomScale > 1.01f)
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .width(contentWidthDp)
                                .fillMaxHeight(),
                            contentPadding = PaddingValues(
                                horizontal = horizontalPaddingDp,
                                vertical = 14.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(
                                count = pageCount,
                                key = { pageIdx -> "pdf_page_$pageIdx" }
                            ) { pageIndex ->
                                val pageStrokes = remember(engine, annotationRevision, pageIndex) {
                                    annotationEngine.strokesForPage(pageIndex)
                                }
                                val pageStickyNotes = remember(engine, annotationRevision, pageIndex) {
                                    annotationEngine.stickyNotesForPage(pageIndex)
                                }
                                PdfAnnotatablePageItem(
                                    engine = engine,
                                    pageIndex = pageIndex,
                                    pageCount = pageCount,
                                    activeMatch = if (showSearchBar && !isFullScreen)
                                        searchHits.getOrNull(activeHitIndex)?.takeIf { it.page == pageIndex }?.boxes.orEmpty()
                                        else emptyList(),
                                    selectedTextBoxes = if (selectedPdfTextPage == pageIndex) selectedPdfTextBoxes else emptyList(),
                                    currentCenterPage = currentPage,
                                    requestedWidthPx = pageRenderWidthPx,
                                    strokes = pageStrokes,
                                    stickyNotes = pageStickyNotes,
                                    activeTool = activeTool,
                                    allowFingerDraw = allowFingerDraw,
                                    activeColorArgb = activeColorArgb,
                                    activeWidthNorm = activeWidthNorm,
                                    onStrokeCommitted = { stroke ->
                                        annotationEngine.addStroke(stroke)
                                        annotationRevision++
                                    },
                                    onEraseAt = { nx, ny ->
                                        val removed = annotationEngine.eraseNear(
                                            pageIndex = pageIndex,
                                            nx = nx,
                                            ny = ny,
                                            radiusNorm = PDF_ERASER_RADIUS_NORM
                                        )
                                        if (removed > 0) {
                                            annotationRevision++
                                        }
                                    },
                                    onTapAddStickyNote = { nx, ny, isInlineBox ->
                                        stickyDialog = StickyNoteDialogState(
                                            pageIndex = pageIndex,
                                            existingNote = null,
                                            nx = nx,
                                            ny = ny,
                                            isInlineBox = isInlineBox
                                        )
                                    },
                                    onTapExistingStickyNote = { existing ->
                                        stickyDialog = StickyNoteDialogState(
                                            pageIndex = pageIndex,
                                            existingNote = existing,
                                            nx = existing.nx,
                                            ny = existing.ny,
                                            isInlineBox = existing.isInlineBox
                                        )
                                    },
                                    onSnipRegion = { startNx, startNy, endNx, endNy ->
                                        coroutineScope.launch {
                                            val result = engine.captureRegionScreenshot(
                                                context = context,
                                                pageIndex = pageIndex,
                                                startNx = startNx,
                                                startNy = startNy,
                                                endNx = endNx,
                                                endNy = endNy
                                            )
                                            result.onSuccess { uri ->
                                                onSnipRegionToNote(uri, pageIndex + 1)
                                                onShowStatus("Snipped Page ${pageIndex + 1} region to note.")
                                                activeTool = PdfMarkupTool.PEN
                                            }.onFailure { err ->
                                                onShowStatus(err.message ?: "Unable to snip PDF region.")
                                            }
                                        }
                                    },
                                    onSelectTextRegion = { startNx, startNy, endNx, endNy ->
                                        coroutineScope.launch {
                                            val result = engine.selectTextInRegion(pageIndex, startNx, startNy, endNx, endNy)
                                            if (result != null && result.text.isNotBlank()) {
                                                selectedPdfText = result.text
                                                selectedPdfTextPage = pageIndex
                                                selectedPdfTextBoxes = result.boxes
                                            } else {
                                                selectedPdfText = ""
                                                selectedPdfTextPage = -1
                                                selectedPdfTextBoxes = emptyList()
                                                onShowStatus(
                                                    if (!engine.isNativeSearchSupported()) {
                                                        "Direct PDF text selection requires Android 15+."
                                                    } else {
                                                        "No selectable text in that region — try dragging across text or use Snip."
                                                    }
                                                )
                                            }
                                        }
                                    },
                                    onPinchZoom = { zoomChange ->
                                        zoomScale = (zoomScale * zoomChange).coerceIn(1.0f, 3.5f)
                                    },
                                    invertColors = invertPdfInDarkMode,
                                    pageColorFilter = effectiveDarkPageFilter,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            if (!isFullScreen) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // 5. Bottom Fast Page-Jump Scrubber
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        // Reserve space on the bottom-right so the floating AI toggle FAB never overlaps status text.
                        .padding(start = 14.dp, end = 68.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val displayedPage = if (isScrubbing) {
                        scrubPageFloat.roundToInt().coerceIn(0, pageCount - 1)
                    } else {
                        currentPage
                    }
                    Text(
                        text = "Page ${displayedPage + 1} / $pageCount",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.widthIn(min = 96.dp)
                    )

                    Slider(
                        value = scrubPageFloat.coerceIn(0f, (pageCount - 1).coerceAtLeast(1).toFloat()),
                        onValueChange = { value ->
                            isScrubbing = true
                            scrubPageFloat = value
                        },
                        onValueChangeFinished = {
                            val target = scrubPageFloat.roundToInt().coerceIn(0, pageCount - 1)
                            isScrubbing = false
                            jumpToPage(target)
                        },
                        valueRange = 0f..(pageCount - 1).coerceAtLeast(1).toFloat(),
                        enabled = pageCount > 1,
                        modifier = Modifier.weight(1f)
                    )

                    Text(
                        text = when {
                            saveFailed -> "Unsaved"
                            savedRevision != annotationRevision -> "Saving…"
                            else -> "$annotatedPagesCount annotated · Saved"
                        },
                        modifier = Modifier.clickable(onClickLabel = "Browse annotations") {
                            sidebarTab = 2
                            showSidebar = true
                        }.padding(vertical = 8.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
            }
            if (saveFailed) {
                Surface(color = MaterialTheme.colorScheme.errorContainer) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Save failed. Retry or export a copy before closing.",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall
                        )
                        TextButton(onClick = exportCopy) { Text("Export copy") }
                        TextButton(onClick = { retrySave++ }) { Text("Retry") }
                    }
                }
            }
        }

        // Floating Selected PDF Text Action Bar (Add to Note / Copy / Ask AI / Clear)
        if (selectedPdfText.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = if (isFullScreen) 18.dp else 56.dp)
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = selectedPdfText.take(44) + if (selectedPdfText.length > 44) "…" else "",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 220.dp)
                    )
                    Button(
                        onClick = {
                            onInsertTextToNote(selectedPdfText, (selectedPdfTextPage + 1).coerceAtLeast(1))
                            onShowStatus("Added selected PDF text to note.")
                            selectedPdfText = ""
                            selectedPdfTextPage = -1
                            selectedPdfTextBoxes = emptyList()
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text("Add to Note", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(selectedPdfText))
                            onShowStatus("Copied selected PDF text.")
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text("Copy", style = MaterialTheme.typography.labelSmall)
                    }
                    FilledTonalButton(
                        onClick = {
                            onAskWebAiWithPage(
                                displayName,
                                (selectedPdfTextPage + 1).coerceAtLeast(1),
                                selectedPdfText
                            )
                            selectedPdfText = ""
                            selectedPdfTextPage = -1
                            selectedPdfTextBoxes = emptyList()
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text("Ask ${selectedWebAi.shortLabel}", style = MaterialTheme.typography.labelSmall)
                    }
                    IconButton(
                        onClick = {
                            selectedPdfText = ""
                            selectedPdfTextPage = -1
                            selectedPdfTextBoxes = emptyList()
                        },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear selected PDF text",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Sleek Floating Full-Screen Pill Overlay at TopEnd
        if (isFullScreen) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Page ${currentPage + 1}/$pageCount",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable(onClick = openPagePicker).padding(8.dp)
                    )

                    VerticalDivider(modifier = Modifier.height(20.dp))

                    val quickTools = listOf(
                        Triple(PdfMarkupTool.PEN, "Pen", Icons.Default.Brush),
                        Triple(PdfMarkupTool.HIGHLIGHTER, "Highlighter", Icons.Default.BorderColor),
                        Triple(PdfMarkupTool.TEXT_SELECT, "Select Text", Icons.Default.SelectAll),
                        Triple(PdfMarkupTool.TEXT_NOTE, "Type", Icons.Default.TextFields),
                        Triple(PdfMarkupTool.SNIP_TO_NOTE, "Snip", Icons.Default.Crop),
                        Triple(PdfMarkupTool.ERASER, "Eraser", Icons.Default.CleaningServices)
                    )
                    for ((tool, label, icon) in quickTools) {
                        val selected = activeTool == tool
                        IconButton(
                            onClick = { activeTool = tool },
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else Color.Transparent
                                )
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = label,
                                tint = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    VerticalDivider(modifier = Modifier.height(20.dp))

                    IconButton(
                        onClick = {
                            if (annotationEngine.undo()) {
                                annotationRevision++
                            }
                        },
                        enabled = canUndo,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Undo,
                            contentDescription = "Undo",
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(
                        onClick = askWebAiCurrentPage,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "Ask ${selectedWebAi.shortLabel}",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(
                        onClick = onToggleFullScreen,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FullscreenExit,
                            contentDescription = "Exit Full Screen",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Floating Paste AI Reply onto current PDF page chip
        if (!pendingClipboardAiReply.isNullOrBlank()) {
            Surface(
                onClick = {
                    val replyText = pendingClipboardAiReply.trim().take(1500)
                    if (replyText.isNotEmpty()) {
                        val aiNote = PdfStickyNote(
                            id = UUID.randomUUID().toString(),
                            pageIndex = currentPage,
                            nx = 0.08f,
                            ny = 0.12f,
                            text = replyText,
                            colorArgb = 0xFFE3F2FDL,
                            isInlineBox = true,
                            widthNorm = 0.45f,
                            fontSizeSp = 12f
                        )
                        annotationEngine.addOrUpdateStickyNote(aiNote)
                        annotationRevision++
                        onShowStatus("Pasted AI reply onto Page ${currentPage + 1}.")
                        onConsumeClipboardAiReplyAsPdfNote()
                    }
                },
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 84.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentPaste,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Paste AI Reply onto Page ${currentPage + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun PdfNavigationSidebar(
    engine: PdfPageRendererEngine,
    pageCount: Int,
    currentPage: Int,
    selectedTab: Int,
    bookmarks: List<PdfPageBookmark>,
    annotationEngine: PdfPageAnnotationEngine,
    annotationRevision: Int,
    onSelectTab: (Int) -> Unit,
    onSelectPage: (Int) -> Unit,
    onBookmarksChanged: () -> Unit,
    invertColors: Boolean = false,
    pageColorFilter: ColorFilter? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = selectedTab == 0,
                onClick = { onSelectTab(0) },
                label = { Text("All Pages", style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = selectedTab == 1,
                onClick = { onSelectTab(1) },
                label = { Text("Bookmarks (${bookmarks.size})", style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.weight(1f)
            )
        }

        FilterChip(
            selected = selectedTab == 2,
            onClick = { onSelectTab(2) },
            label = { Text("Annotations", style = MaterialTheme.typography.labelMedium) },
            leadingIcon = { Icon(Icons.Default.BorderColor, contentDescription = null, modifier = Modifier.size(16.dp)) },
            modifier = Modifier.fillMaxWidth()
        )

        var query by remember(engine) { mutableStateOf("") }
        var kind by remember(engine) { mutableStateOf(AnnotationKind.ALL) }
        Spacer(Modifier.height(8.dp))

        if (selectedTab == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    count = pageCount,
                    key = { idx -> "thumb_$idx" }
                ) { pageIdx ->
                    val isSelected = pageIdx == currentPage
                    val isBookmarked = remember(annotationRevision, pageIdx) {
                        annotationEngine.isBookmarked(pageIdx)
                    }
                    val hasAnnotations = remember(annotationRevision, pageIdx) {
                        annotationEngine.strokesForPage(pageIdx).isNotEmpty() ||
                            annotationEngine.stickyNotesForPage(pageIdx).isNotEmpty()
                    }
                    var thumbBitmap by remember(engine, pageIdx) { mutableStateOf<Bitmap?>(null) }

                    LaunchedEffect(engine, pageIdx) {
                        thumbBitmap = engine.renderThumbnail(pageIdx, currentPage)
                    }

                    Surface(
                        onClick = { onSelectPage(pageIdx) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(8.dp)
                            )
                    ) {
                        Column(
                            modifier = Modifier.padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(112.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (invertColors) PDF_DARK_PAGE_BG else Color.White),
                                contentAlignment = Alignment.Center
                            ) {
                                val bmp = thumbBitmap
                                if (bmp != null && !bmp.isRecycled) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Page ${pageIdx + 1} thumbnail",
                                        contentScale = ContentScale.Fit,
                                        colorFilter = pageColorFilter,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Page ${pageIdx + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (hasAnnotations) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.tertiary)
                                        )
                                    }
                                    if (isBookmarked) {
                                        Icon(
                                            imageVector = Icons.Default.Bookmark,
                                            contentDescription = "Bookmarked",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else if (selectedTab == 2) {
            val snapshot = remember(engine, annotationRevision) { annotationEngine.snapshot() }
            var matches by remember(engine, annotationRevision, query, kind) {
                mutableStateOf<List<PdfAnnotationEntry>?>(null)
            }
            LaunchedEffect(engine, annotationRevision, query, kind) {
                val searchText = query
                val filter = kind
                if (searchText.isNotBlank()) delay(160L)
                matches = withContext(Dispatchers.Default) {
                    snapshot.annotationIndex(pageCount, searchText, filter) { ensureActive() }
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for ((value, label) in listOf(AnnotationKind.ALL to "All", AnnotationKind.INK to "Ink",
                    AnnotationKind.HIGHLIGHTS to "Highlights", AnnotationKind.NOTES to "Notes")) {
                    FilterChip(selected = kind == value, onClick = { kind = value }, label = { Text(label) })
                }
            }
            val focus = LocalFocusManager.current
            OutlinedTextField(
                value = query,
                onValueChange = {
                    if (query != it) {
                        query = it
                        matches = null
                    }
                },
                label = { Text("Note text or #page") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = ""; matches = null }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear annotation search")
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            val entries = matches
            when {
                entries == null -> CircularProgressIndicator(modifier = Modifier.size(20.dp))
                entries.isEmpty() -> Text(
                    if (query.isBlank() && kind == AnnotationKind.ALL) "Draw, highlight or add a note to see pages here."
                    else "No matching annotations. Try a page number or words from a note.",
                    style = MaterialTheme.typography.bodySmall
                )
                else -> {
                    Text(
                        if (entries.size == 1) "1 page" else "${entries.size} pages",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Spacer(Modifier.height(6.dp))
                    LazyColumn(
                        state = remember(query, kind) { androidx.compose.foundation.lazy.LazyListState() },
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(entries, key = { it.pageIndex }) { entry ->
                            val current = entry.pageIndex == currentPage
                            Surface(
                                onClick = {
                                    focus.clearFocus()
                                    onSelectPage(entry.pageIndex)
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (current) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth().semantics { selected = current }
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text("Page ${entry.pageIndex + 1}", style = MaterialTheme.typography.titleSmall)
                                    entry.snippet?.let {
                                        Text(it, maxLines = 3, overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.bodySmall)
                                    }
                                    val counts = buildList {
                                        if (entry.inkCount > 0) add("Ink ${entry.inkCount}")
                                        if (entry.highlightCount > 0) add("Highlights ${entry.highlightCount}")
                                        if (entry.matchedNotes > 0) add("Matched notes ${entry.matchedNotes}")
                                        if (entry.noteCount > 0) add("Notes ${entry.noteCount}")
                                    }
                                    Text(counts.joinToString(" · "), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (bookmarks.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No bookmarks yet.\nTap the bookmark icon in the top bar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                PdfBookmarkBrowser(
                    annotationEngine, bookmarks, pageCount, currentPage, onSelectPage, onBookmarksChanged
                )
            }
        }
    }
}

@Composable
private fun PdfBookmarkBrowser(
    engine: PdfPageAnnotationEngine,
    bookmarks: List<PdfPageBookmark>,
    pageCount: Int,
    currentPage: Int,
    onSelectPage: (Int) -> Unit,
    onChanged: () -> Unit
) {
    var query by remember(engine) { mutableStateOf("") }
    var editing by remember(engine) { mutableStateOf<PdfPageBookmark?>(null) }
    val matches = remember(bookmarks, pageCount, query) { PdfBookmarkMatches(bookmarks, pageCount, query) }
    val previous = matches.previous(currentPage)
    val next = matches.next(currentPage)
    OutlinedTextField(
        value = query, onValueChange = { query = it }, singleLine = true,
        label = { Text("Name or page", style = MaterialTheme.typography.bodySmall) },
        modifier = Modifier.fillMaxWidth()
    )
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(enabled = previous != null, onClick = { previous?.let(onSelectPage) }) {
            Icon(Icons.Default.KeyboardArrowUp, "Previous matching bookmark")
        }
        Text("${matches.entries.size} found", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        IconButton(enabled = next != null, onClick = { next?.let(onSelectPage) }) {
            Icon(Icons.Default.KeyboardArrowDown, "Next matching bookmark")
        }
    }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(matches.entries) { bookmark ->
            val page = "Page ${bookmark.pageIndex + 1}"
            Surface(
                onClick = { onSelectPage(bookmark.pageIndex) },
                shape = RoundedCornerShape(8.dp),
                color = if (bookmark.pageIndex == currentPage) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                        if (bookmark.label.isNotBlank() && bookmark.label != page) {
                            Text(bookmark.label, style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                        Text(page, style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { editing = bookmark }) {
                        Icon(Icons.Default.BorderColor, "Edit bookmark for $page", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
    editing?.let { bookmark ->
        var name by remember(bookmark) { mutableStateOf(bookmark.label) }
        val canSave = bookmark.canRenameTo(name)
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Bookmark on page ${bookmark.pageIndex + 1}") },
            text = {
                Column {
                    OutlinedTextField(
                        value = name, onValueChange = { name = it }, singleLine = true,
                        label = { Text("Bookmark name") },
                        isError = name.trim().length > PDF_BOOKMARK_NAME_LIMIT,
                        supportingText = { Text("${name.trim().length} / $PDF_BOOKMARK_NAME_LIMIT") }
                    )
                    TextButton(onClick = {
                        if (engine.removeBookmark(bookmark)) onChanged()
                        editing = null
                    }) { Text("Remove bookmark", color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                Button(enabled = canSave, onClick = {
                    if (engine.renameBookmark(bookmark, name)) {
                        query = ""
                        onChanged()
                    }
                    editing = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun PdfAnnotatablePageItem(
    engine: PdfPageRendererEngine,
    pageIndex: Int,
    pageCount: Int,
    activeMatch: List<PdfHitBox>,
    selectedTextBoxes: List<PdfHitBox> = emptyList(),
    currentCenterPage: Int,
    requestedWidthPx: Int,
    strokes: List<PdfPageStroke>,
    stickyNotes: List<PdfStickyNote>,
    activeTool: PdfMarkupTool,
    allowFingerDraw: Boolean,
    activeColorArgb: Long,
    activeWidthNorm: Float,
    onStrokeCommitted: (PdfPageStroke) -> Unit,
    onEraseAt: (Float, Float) -> Unit,
    onTapAddStickyNote: (Float, Float, Boolean) -> Unit,
    onTapExistingStickyNote: (PdfStickyNote) -> Unit,
    onSnipRegion: (Float, Float, Float, Float) -> Unit,
    onSelectTextRegion: (Float, Float, Float, Float) -> Unit = { _, _, _, _ -> },
    onPinchZoom: (Float) -> Unit,
    invertColors: Boolean = false,
    pageColorFilter: ColorFilter? = null,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    var aspectRatio by remember(engine, pageIndex) { mutableFloatStateOf(0.7727f) }
    var pageBitmap by remember(engine, pageIndex) { mutableStateOf<Bitmap?>(null) }
    var renderFailed by remember(engine, pageIndex) { mutableStateOf(false) }
    var renderAttempt by remember(engine, pageIndex) { mutableIntStateOf(0) }
    var liveStroke by remember(engine, pageIndex) { mutableStateOf<PdfPageStroke?>(null) }
    var liveSnip by remember(engine, pageIndex) { mutableStateOf<SnipSelection?>(null) }

    val latestTool by rememberUpdatedState(activeTool)
    val latestAllowFinger by rememberUpdatedState(allowFingerDraw)
    val latestColor by rememberUpdatedState(activeColorArgb)
    val latestWidth by rememberUpdatedState(activeWidthNorm)
    val latestCommit by rememberUpdatedState(onStrokeCommitted)
    val latestErase by rememberUpdatedState(onEraseAt)
    val latestTapSticky by rememberUpdatedState(onTapAddStickyNote)
    val latestSnipRegion by rememberUpdatedState(onSnipRegion)
    val latestSelectTextRegion by rememberUpdatedState(onSelectTextRegion)
    val latestPinchZoom by rememberUpdatedState(onPinchZoom)

    LaunchedEffect(engine, pageIndex) {
        aspectRatio = engine.getPageAspectRatio(pageIndex)
    }

    LaunchedEffect(engine, pageIndex, requestedWidthPx, renderAttempt) {
        renderFailed = false
        val rendered = engine.renderPage(
            pageIndex = pageIndex,
            requestedWidthPx = requestedWidthPx,
            currentCenterPage = currentCenterPage
        )
        if (rendered != null) {
            pageBitmap = rendered
        } else if (pageBitmap == null) {
            renderFailed = true
        }
    }

    val ready = pageBitmap != null
    val orderedStrokes = remember(strokes) { strokes.sortedBy { if (it.isHighlighter) 0 else 1 } }
    Column(modifier = modifier) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio.coerceIn(0.35f, 3.0f))
                .shadow(elevation = 3.dp, shape = RoundedCornerShape(4.dp))
                .clip(RoundedCornerShape(4.dp))
                .background(if (invertColors) PDF_DARK_PAGE_BG else Color.White)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(4.dp))
                .pointerInput(engine, pageIndex, ready) {
                    if (!ready) return@pointerInput
                    awaitPointerEventScope {
                        var pending: PointerEvent? = null
                        while (true) {
                            val event = pending ?: awaitPointerEvent()
                            pending = null
                            val gesture = event.pdfGesture()
                            if (gesture != PdfGesture.PEN &&
                                event.changes.any { it.type == PointerType.Touch && it.isConsumed }
                            ) continue
                            if (gesture == PdfGesture.PINCH) {
                                liveStroke = null
                                liveSnip = null
                                val zoomChange = event.calculateZoom()
                                if (zoomChange.isFinite() && abs(zoomChange - 1f) > 0.005f) {
                                    latestPinchZoom(zoomChange)
                                }
                                event.changes.forEach { change ->
                                    if (change.positionChanged()) change.consume()
                                }
                                continue
                            }

                            val down = event.changes.firstOrNull {
                                !it.isConsumed && it.pressed && !it.previousPressed && (gesture != PdfGesture.PEN || it.type.isPen())
                            } ?: continue
                            val pointerType = down.type
                            val isStylusOrEraser = pointerType.isPen()
                            fun interruptTouch(move: PointerEvent): Boolean {
                                if (isStylusOrEraser) {
                                    // Prevent the parent list from scrolling under the pen.
                                    move.changes.forEach { if (it.type == PointerType.Touch) it.consume() }
                                    return false
                                }
                                if (move.pdfGesture() == PdfGesture.SINGLE) {
                                    return move.changes.any { it.type == PointerType.Touch && it.isConsumed }
                                }
                                // Replay this event so the outer loop sees the initial pen down.
                                pending = move
                                return true
                            }
                            val currentTool = latestTool
                            val isEffectiveEraser = pointerType == PointerType.Eraser ||
                                currentTool == PdfMarkupTool.ERASER
                            val shouldHandle = when {
                                isStylusOrEraser ->
                                    currentTool != PdfMarkupTool.PAN_ONLY || pointerType == PointerType.Eraser
                                currentTool == PdfMarkupTool.SNIP_TO_NOTE ||
                                    currentTool == PdfMarkupTool.TEXT_SELECT ||
                                    currentTool == PdfMarkupTool.TEXT_NOTE ->
                                    true
                                else ->
                                    latestAllowFinger && currentTool != PdfMarkupTool.PAN_ONLY
                            }
                            if (!shouldHandle) continue

                            val pageW = size.width.toFloat().coerceAtLeast(1f)
                            val pageH = size.height.toFloat().coerceAtLeast(1f)
                            val startNx = (down.position.x / pageW).coerceIn(0f, 1f)
                            val startNy = (down.position.y / pageH).coerceIn(0f, 1f)
                            val startPressure = down.pressure.takeIf { it.isFinite() && it > 0f } ?: 0.5f
                            if (isStylusOrEraser) {
                                event.changes.forEach { if (it.type == PointerType.Touch) it.consume() }
                            }
                            down.consume()

                            val pointerId = down.id

                            if (isEffectiveEraser) {
                                latestErase(startNx, startNy)
                                while (true) {
                                    val moveEvent = awaitPointerEvent()
                                    if (interruptTouch(moveEvent)) break
                                    val change = moveEvent.changes.firstOrNull { it.id == pointerId } ?: break
                                    if (!change.pressed) {
                                        change.consume()
                                        break
                                    }
                                    val nx = (change.position.x / pageW).coerceIn(0f, 1f)
                                    val ny = (change.position.y / pageH).coerceIn(0f, 1f)
                                    latestErase(nx, ny)
                                    change.consume()
                                }
                                continue
                            }

                            if (currentTool == PdfMarkupTool.SNIP_TO_NOTE || currentTool == PdfMarkupTool.TEXT_SELECT) {
                                var endNx = startNx
                                var endNy = startNy
                                liveSnip = SnipSelection(startNx, startNy, endNx, endNy)
                                var aborted = false
                                while (true) {
                                    val moveEvent = awaitPointerEvent()
                                    if (interruptTouch(moveEvent)) {
                                        aborted = true
                                        liveSnip = null
                                        break
                                    }
                                    val change = moveEvent.changes.firstOrNull { it.id == pointerId } ?: break
                                    endNx = (change.position.x / pageW).coerceIn(0f, 1f)
                                    endNy = (change.position.y / pageH).coerceIn(0f, 1f)
                                    liveSnip = SnipSelection(startNx, startNy, endNx, endNy)
                                    change.consume()
                                    if (!change.pressed) break
                                }
                                liveSnip = null
                                if (!aborted) {
                                    if (currentTool == PdfMarkupTool.TEXT_SELECT) {
                                        latestSelectTextRegion(startNx, startNy, endNx, endNy)
                                    } else {
                                        latestSnipRegion(startNx, startNy, endNx, endNy)
                                    }
                                }
                                continue
                            }

                            if (currentTool == PdfMarkupTool.STICKY_NOTE || currentTool == PdfMarkupTool.TEXT_NOTE) {
                                val startPos = down.position
                                var maxDrag = 0f
                                var released = false
                                while (true) {
                                    val moveEvent = awaitPointerEvent()
                                    if (interruptTouch(moveEvent)) {
                                        break
                                    }
                                    val change = moveEvent.changes.firstOrNull { it.id == pointerId } ?: break
                                    val dist = hypot(
                                        (change.position.x - startPos.x).toDouble(),
                                        (change.position.y - startPos.y).toDouble()
                                    ).toFloat()
                                    if (dist > maxDrag) maxDrag = dist
                                    change.consume()
                                    if (!change.pressed) {
                                        released = true
                                        break
                                    }
                                }
                                if (released && maxDrag < viewConfiguration.touchSlop) {
                                    latestTapSticky(startNx, startNy, currentTool == PdfMarkupTool.TEXT_NOTE)
                                }
                                continue
                            }

                            // PEN, HIGHLIGHTER, SHAPE_LINE, SHAPE_RECT
                            val isHighlighter = currentTool == PdfMarkupTool.HIGHLIGHTER
                            val isShape = currentTool == PdfMarkupTool.SHAPE_LINE ||
                                currentTool == PdfMarkupTool.SHAPE_RECT
                            val shapeType = when (currentTool) {
                                PdfMarkupTool.SHAPE_LINE -> "LINE"
                                PdfMarkupTool.SHAPE_RECT -> "RECT"
                                else -> ""
                            }
                            val strokeWidthNorm = if (isHighlighter) {
                                latestWidth * PDF_HIGHLIGHTER_WIDTH_MULTIPLIER
                            } else {
                                latestWidth
                            }
                            val strokeId = UUID.randomUUID().toString()
                            val startPoint = PdfNormPoint(startNx, startNy, startPressure)
                            val points = mutableListOf(startPoint)

                            liveStroke = PdfPageStroke(
                                id = strokeId,
                                pageIndex = pageIndex,
                                points = points.toList(),
                                colorArgb = latestColor,
                                widthNorm = strokeWidthNorm,
                                isHighlighter = isHighlighter,
                                isShape = isShape,
                                shapeType = shapeType
                            )

                            var strokeInterrupted = false
                            while (true) {
                                val moveEvent = awaitPointerEvent()
                                if (interruptTouch(moveEvent)) {
                                    strokeInterrupted = true
                                    liveStroke = null
                                    break
                                }
                                val change = moveEvent.changes.firstOrNull { it.id == pointerId } ?: break
                                val nx = (change.position.x / pageW).coerceIn(0f, 1f)
                                val ny = (change.position.y / pageH).coerceIn(0f, 1f)
                                val pressure = change.pressure.takeIf { it.isFinite() && it > 0f } ?: 0.5f
                                val nextPt = PdfNormPoint(nx, ny, pressure)

                                if (isShape) {
                                    if (points.size == 1) {
                                        points.add(nextPt)
                                    } else {
                                        points[points.lastIndex] = nextPt
                                    }
                                } else {
                                    val last = points.last()
                                    val dx = nx - last.nx
                                    val dy = ny - last.ny
                                    if (dx * dx + dy * dy >= 0.000004f) {
                                        points.add(nextPt)
                                    }
                                }

                                liveStroke = PdfPageStroke(
                                    id = strokeId,
                                    pageIndex = pageIndex,
                                    points = points.toList(),
                                    colorArgb = latestColor,
                                    widthNorm = strokeWidthNorm,
                                    isHighlighter = isHighlighter,
                                    isShape = isShape,
                                    shapeType = shapeType
                                )
                                change.consume()
                                if (!change.pressed) break
                            }

                            val finished = liveStroke
                            liveStroke = null
                            if (!strokeInterrupted && finished != null && finished.points.isNotEmpty()) {
                                latestCommit(finished)
                            }
                        }
                    }
                }
        ) {
            val bmp = pageBitmap
            if (bmp != null && !bmp.isRecycled) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "PDF Page ${pageIndex + 1}",
                    contentScale = ContentScale.FillBounds,
                    colorFilter = pageColorFilter,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (renderFailed) {
                            Text("Could not render page ${pageIndex + 1}", color = if (invertColors) Color(0xFFE4E6EB) else Color.DarkGray)
                            Button(onClick = { renderAttempt++ }) { Text("Retry page") }
                        } else {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Rendering page ${pageIndex + 1}...",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.Gray
                            )
                        }
                    }
                }
            }

            // Vector Markup & Live Snip Marquee Overlay
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (!ready) return@Canvas
                for (box in activeMatch) {
                    val origin = Offset(box.left * size.width, box.top * size.height)
                    val extent = Size((box.right - box.left) * size.width, (box.bottom - box.top) * size.height)
                    drawRect(Color(0x66FFC107), origin, extent)
                    drawRect(Color(0xFFAD4700), origin, extent, style = Stroke(1.5.dp.toPx()))
                }
                for (box in selectedTextBoxes) {
                    val origin = Offset(box.left * size.width, box.top * size.height)
                    val extent = Size((box.right - box.left) * size.width, (box.bottom - box.top) * size.height)
                    drawRect(Color(0x551565C0), origin, extent)
                    drawRect(Color(0xFF1565C0), origin, extent, style = Stroke(1.dp.toPx()))
                }
                for (stroke in orderedStrokes) {
                    drawNormalizedPdfPageStroke(stroke)
                }
                liveStroke?.let { current ->
                    drawNormalizedPdfPageStroke(current)
                }
                liveSnip?.let { sel ->
                    val left = min(sel.startNx, sel.endNx) * size.width
                    val top = min(sel.startNy, sel.endNy) * size.height
                    val rectW = max(1f, abs(sel.endNx - sel.startNx) * size.width)
                    val rectH = max(1f, abs(sel.endNy - sel.startNy) * size.height)
                    val accent = Color(0xFF1565C0)
                    drawRect(
                        color = accent.copy(alpha = 0.16f),
                        topLeft = Offset(left, top),
                        size = Size(rectW, rectH)
                    )
                    drawRect(
                        color = accent,
                        topLeft = Offset(left, top),
                        size = Size(rectW, rectH),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Square, join = StrokeJoin.Miter)
                    )
                    val cornerLen = min(14.dp.toPx(), min(rectW, rectH) * 0.45f)
                    val cornerStroke = 3.5.dp.toPx()
                    val right = left + rectW
                    val bottom = top + rectH
                    // Top-left corner
                    drawLine(accent, Offset(left, top), Offset(left + cornerLen, top), strokeWidth = cornerStroke)
                    drawLine(accent, Offset(left, top), Offset(left, top + cornerLen), strokeWidth = cornerStroke)
                    // Top-right corner
                    drawLine(accent, Offset(right, top), Offset(right - cornerLen, top), strokeWidth = cornerStroke)
                    drawLine(accent, Offset(right, top), Offset(right, top + cornerLen), strokeWidth = cornerStroke)
                    // Bottom-left corner
                    drawLine(accent, Offset(left, bottom), Offset(left + cornerLen, bottom), strokeWidth = cornerStroke)
                    drawLine(accent, Offset(left, bottom), Offset(left, bottom - cornerLen), strokeWidth = cornerStroke)
                    // Bottom-right corner
                    drawLine(accent, Offset(right, bottom), Offset(right - cornerLen, bottom), strokeWidth = cornerStroke)
                    drawLine(accent, Offset(right, bottom), Offset(right, bottom - cornerLen), strokeWidth = cornerStroke)
                }
            }

            // Clickable Inline Typed Notes & Pin-Style Sticky Note Badges
            val boxWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val boxHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            if (ready) for (note in stickyNotes) {
                // Drawing across a note must not transfer keyboard focus to a dialog.
                val editNote = if (pdfCanEditNote(activeTool)) {
                    Modifier.clickable { onTapExistingStickyNote(note) }
                } else Modifier
                if (note.isInlineBox) {
                    val inlineWidthPx = (note.widthNorm.coerceIn(0.15f, 0.85f) * boxWidthPx)
                    val inlineWidthDp = with(density) { inlineWidthPx.toDp() }
                    val offsetX = (note.nx * boxWidthPx)
                        .roundToInt()
                        .coerceIn(0, (boxWidthPx - inlineWidthPx).roundToInt().coerceAtLeast(0))
                    val offsetY = (note.ny * boxHeightPx)
                        .roundToInt()
                        .coerceIn(0, (boxHeightPx - 36f).roundToInt().coerceAtLeast(0))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(note.colorArgb).copy(alpha = 0.94f),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .offset { IntOffset(offsetX, offsetY) }
                            .then(editNote)
                            .width(inlineWidthDp)
                            .border(1.dp, Color(0xFF795548).copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                    ) {
                        Text(
                            text = note.text,
                            fontSize = note.fontSizeSp.coerceIn(9f, 24f).sp,
                            lineHeight = (note.fontSizeSp.coerceIn(9f, 24f) * 1.28f).sp,
                            color = Color(0xFF1F1F1F),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                } else {
                    val offsetX = (note.nx * boxWidthPx).roundToInt().coerceIn(0, (boxWidthPx - 28f).roundToInt().coerceAtLeast(0))
                    val offsetY = (note.ny * boxHeightPx).roundToInt().coerceIn(0, (boxHeightPx - 28f).roundToInt().coerceAtLeast(0))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(note.colorArgb),
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .offset { IntOffset(offsetX, offsetY) }
                            .then(editNote)
                            .border(1.dp, Color(0xFFB7950B), RoundedCornerShape(6.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.StickyNote2,
                                contentDescription = "Sticky Note",
                                tint = Color(0xFF5D4037),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = note.text.take(24),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF3E2723),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 120.dp)
                            )
                        }
                    }
                }
            }
        }

        // Subtle Page Footer Label
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, start = 4.dp, end = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Page ${pageIndex + 1} of $pageCount",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (strokes.isNotEmpty() || stickyNotes.isNotEmpty()) {
                Text(
                    text = "${strokes.size} strokes · ${stickyNotes.size} notes",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

private fun DrawScope.drawNormalizedPdfPageStroke(stroke: PdfPageStroke) {
    val pts = stroke.points
    if (pts.isEmpty()) return

    val baseColor = Color(stroke.colorArgb)
    val drawColor = if (stroke.isHighlighter) {
        baseColor.copy(alpha = PDF_HIGHLIGHTER_ALPHA)
    } else {
        baseColor
    }
    val strokeWidthPx = (stroke.widthNorm * size.width).coerceAtLeast(1.5f)
    val w = size.width
    val h = size.height

    if (stroke.isShape && pts.size >= 2) {
        val a = pts.first()
        val b = pts.last()
        val ax = a.nx * w
        val ay = a.ny * h
        val bx = b.nx * w
        val by = b.ny * h
        if (stroke.shapeType.equals("RECT", ignoreCase = true)) {
            val left = min(ax, bx)
            val top = min(ay, by)
            val rectW = max(1f, abs(bx - ax))
            val rectH = max(1f, abs(by - ay))
            drawRect(
                color = drawColor,
                topLeft = Offset(left, top),
                size = Size(rectW, rectH),
                style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            return
        }
        if (stroke.shapeType.equals("LINE", ignoreCase = true)) {
            drawLine(
                color = drawColor,
                start = Offset(ax, ay),
                end = Offset(bx, by),
                strokeWidth = strokeWidthPx,
                cap = StrokeCap.Round
            )
            return
        }
    }

    if (pts.size == 1) {
        drawCircle(
            color = drawColor,
            radius = strokeWidthPx / 2f,
            center = Offset(pts[0].nx * w, pts[0].ny * h)
        )
        return
    }

    val path = Path().apply {
        moveTo(pts[0].nx * w, pts[0].ny * h)
        for (i in 1 until pts.size) {
            val prev = pts[i - 1]
            val curr = pts[i]
            val px = prev.nx * w
            val py = prev.ny * h
            val cx = curr.nx * w
            val cy = curr.ny * h
            quadraticTo(px, py, (px + cx) / 2f, (py + cy) / 2f)
        }
        val last = pts.last()
        lineTo(last.nx * w, last.ny * h)
    }
    drawPath(
        path = path,
        color = drawColor,
        style = Stroke(
            width = strokeWidthPx,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
}
