package com.ideanotes.pro.ui

import android.os.Build
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.handwriting.handwritingDetector
import androidx.compose.foundation.text.handwriting.handwritingHandler
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.filled.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.ideanotes.pro.data.AttachmentEntity
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.data.CanvasTableData
import com.ideanotes.pro.data.CanvasTableGeometry
import com.ideanotes.pro.data.PageTransferHelper
import com.ideanotes.pro.data.PaperTemplate
import com.ideanotes.pro.ink.AdaptiveInkColorPolicy
import com.ideanotes.pro.ink.CommittedInkBitmapCache
import com.ideanotes.pro.ink.InkBounds
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import com.ideanotes.pro.ink.LassoSelectionHelper
import com.ideanotes.pro.ink.PenInkGesture
import com.ideanotes.pro.ink.PaperViewportCuller
import com.ideanotes.pro.ink.PenGesture
import com.ideanotes.pro.ink.PenGestureDetector
import com.ideanotes.pro.ink.FreehandShape
import com.ideanotes.pro.ink.PenShape
import com.ideanotes.pro.ink.ShapeTarget
import com.ideanotes.pro.ink.ShapeKind
import com.ideanotes.pro.ink.ShapeDrag
import com.ideanotes.pro.ink.ShapeResizeHandle
import com.ideanotes.pro.ink.ShapeResizeHelper
import com.ideanotes.pro.ink.StylusDoubleTapDetector
import com.ideanotes.pro.ink.TapEvaluationOutcome
import com.ideanotes.pro.ink.VariablePressureNib
import com.ideanotes.pro.media.CropRect
import com.ideanotes.pro.media.ImageTransformHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

enum class InkToolMode {
    PEN, DRAW, MATH, HIGHLIGHTER, MOVE, LASSO, ERASER, SHAPE
}

private val PAGE_HEIGHT_DP = 860.dp
private val PAGE_GAP_DP = 24.dp
private val PAGE_STRIDE_DP = 884.dp

private const val HIGHLIGHTER_YELLOW = 0xFFFFD54FL
private const val PEN_DEFAULT_WIDTH = 5f
private const val PEN_MIN_WIDTH = 2f
private const val PEN_MAX_WIDTH = 36f
private const val HIGHLIGHTER_DEFAULT_WIDTH = 24f
private const val HIGHLIGHTER_MIN_WIDTH = 12f
private const val HIGHLIGHTER_MAX_WIDTH = 96f
private const val ERASER_RADIUS_PX = 28f
private const val FIRST_TAP_NEAR_INK_PADDING_PX = 36f

private val TEXT_PAD_START = 20.dp
private val TEXT_PAD_END = 20.dp
private val TEXT_PAD_TOP = 16.dp

private val inkPalette = listOf(
    0xFF1A1C1EL,
    0xFFF1F3F5L,
    0xFF1565C0L,
    0xFFC62828L,
    0xFF2E7D32L,
    HIGHLIGHTER_YELLOW
)

/**
 * Unified infinite-scroll single-page note surface powered by native Android
 * StylusInterceptFrameLayout so:
 * - Stylus events (Lenovo Tab Pen Plus) are intercepted BEFORE BasicTextField or Gboard's
 *   Android 14–16 system stylus-to-text IME can ever hijack or cancel them.
 * - Touch can scroll and zoom the page. Only Type enables tap-to-edit.
 *   Pen contact immediately returns the canvas to writing mode.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun UnifiedNoteCanvas(
    bodyText: String,
    onBodyChange: (String) -> Unit,
    dictationCaretOffset: Int? = null,
    onEditBodyIfCurrent: (Long?, String, String) -> Boolean = { _, before, after ->
        if (before == bodyText) { onBodyChange(after); true } else false
    },
    paperTemplate: PaperTemplate = PaperTemplate.RULED,
    attachments: List<AttachmentEntity> = emptyList(),
    playingAudioUri: String? = null,
    onToggleAudio: (String) -> Unit = {},
    onUpdateAttachment: (AttachmentEntity) -> Unit = {},
    onCropAttachment: (AttachmentEntity, CropRect) -> Unit = { _, _ -> },
    onDeleteAttachment: (AttachmentEntity) -> Unit = {},
    onAddTextBox: (Float, Float) -> Unit = { _, _ -> },
    onAddTable: () -> Unit = {},
    onAddTableAt: (Float, Float) -> Unit = { _, _ -> onAddTable() },
    onUpdateTableData: (AttachmentEntity, CanvasTableData) -> Unit = { _, _ -> },
    onScribbleClearTableCell: (centerX: Float, centerY: Float, density: Float) -> Boolean = { _, _, _ -> false },
    onDetachSelectedTextToBox: (text: String, posX: Float?, posY: Float?) -> Unit = { _, _, _ -> },
    onMergeTextBoxToNote: (AttachmentEntity) -> Unit = {},
    onPointerPositionChanged: (x: Float, y: Float) -> Unit = { _, _ -> },
    onCursorOffsetChanged: (Int) -> Unit = {},
    strokes: List<InkStroke>,
    stylusOnlyPalmRejection: Boolean,
    livePreview: String,
    mathSolutionPreview: String = "",
    isPreviewLoading: Boolean,
    isConverting: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    onTogglePalmRejection: () -> Unit,
    onStrokeCompleted: (InkStroke) -> Unit,
    onEraseAt: (x: Float, y: Float, radius: Float) -> Unit,
    onBeginEraseTransaction: () -> Unit = {},
    onEraseAtInTransaction: (Float, Float, Float) -> Unit = { x, y, r -> onEraseAt(x, y, r) },
    onPartialEraseAtInTransaction: (Float, Float, Float) -> Unit = onEraseAtInTransaction,
    onEndEraseTransaction: () -> Unit = {},
    onEraseInBounds: (InkBounds) -> Unit,
    onFindStrokeGroup: (x: Float, y: Float) -> Set<Int>,
    onMoveStrokes: (indices: Set<Int>, dx: Float, dy: Float) -> Unit,
    onResizeStrokes: (indices: Set<Int>, targetBounds: InkBounds) -> Unit = { _, _ -> },
    onRotateShapes: (Set<Int>, Float) -> Unit = { _, _ -> },
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClear: () -> Unit,
    onDoubleTapConvert: (insertAtOffset: Int?, isMathMode: Boolean, targetStrokeIndices: Set<Int>?) -> Unit,
    onAutoConvertHandwriting: (PenConversion) -> Unit = { request -> onDoubleTapConvert(request.target.offset, false, null) },
    onFindOcrClusterAt: (Float, Float) -> Set<Int> = { _, _ -> emptySet() },
    onKeepHandwritingAsInk: () -> Unit = {},
    onReadFraction: suspend (Long?, List<InkStroke>) -> String? = { _, _ -> null },
    onAppendReviewedCopy: (Long?, String?, List<InkStroke>, String) -> Boolean = { _, _, _, _ -> false },
    onShowStatus: (String) -> Unit,
    isPaged: Boolean = false,
    activeNoteId: Long? = null,
    onInkGestureCurrent: (Long?, List<InkStroke>) -> Boolean = { _, _ -> false },
    onDeleteSelectedStrokes: (Set<Int>) -> Unit = {},
    onRecolorSelectedStrokes: (Set<Int>, Long) -> Unit = { _, _ -> },
    onDuplicateSelectedStrokes: (Set<Int>, (Set<Int>) -> Unit) -> Unit = { _, _ -> },
    onConvertSelectedStrokes: (Set<Int>) -> Unit = {},
    eInkMode: Boolean = false,
    eInkTone: EInkTone = EInkTone.PAPER,
    detectedTableLabel: String? = null,
    onConvertTableToCanvas: () -> Unit = {},
    onConvertTableToMarkdown: () -> Unit = {},
    isPolishingHandwriting: Boolean = false,
    canPolishWithAi: Boolean = false,
    onPolishHandwritingWithAi: (density: Float) -> Unit = {},
    minimalistMode: Boolean = true,
    darkMode: Boolean = false,
    hardwareToggleEraserTrigger: Int = 0,
    hardwarePageTurnTrigger: Int = 0,
    hardwarePageTurnDirection: Int = 0,
    onDropText: (String) -> Unit = {},
    onDropImageUri: (String) -> Unit = {},
    onDropPdfUri: (String) -> Unit = {},
    osHandwritingMode: Boolean = true,
    onToggleOsHandwritingMode: () -> Unit = {},
    osHandwritingAvailable: Boolean = true,
    onOpenStylusSettings: () -> Unit = {},
    suppressBodyFocus: Boolean = false,
    canvasInput: MutableState<CanvasInputMode>,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val parentComposition = rememberCompositionContext()
    val textPadStartPx = with(density) { TEXT_PAD_START.toPx() }
    val textPadTopPx = with(density) { TEXT_PAD_TOP.toPx() }
    var inlineAttachmentsBlockHeightPx by remember(activeNoteId) { mutableFloatStateOf(0f) }
    val textOriginYPx = textPadTopPx + inlineAttachmentsBlockHeightPx
    val latestTextOriginYPx by rememberUpdatedState(textOriginYPx)

    // TextFieldValue synced cleanly with bodyText; tracks lastEmittedBody so fast typing never flickers
    var textFieldValue by remember { mutableStateOf(TextFieldValue(bodyText, TextRange(bodyText.length))) }
    var lastEmittedBody by remember { mutableStateOf(bodyText) }
    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    var textContentHeightPx by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(bodyText) {
        if (bodyText != lastEmittedBody && bodyText != textFieldValue.text) {
            val oldText = textFieldValue.text
            val minLen = minOf(oldText.length, bodyText.length)
            var prefix = 0
            while (prefix < minLen && oldText[prefix] == bodyText[prefix]) {
                prefix++
            }
            var suffix = 0
            val maxSuffix = minLen - prefix
            while (suffix < maxSuffix &&
                oldText[oldText.length - 1 - suffix] == bodyText[bodyText.length - 1 - suffix]
            ) {
                suffix++
            }
            val safeCursor = (bodyText.length - suffix).coerceIn(0, bodyText.length)
            textFieldValue = TextFieldValue(bodyText, TextRange(safeCursor))
            lastEmittedBody = bodyText
        }
    }

    fun applyTextEdit(result: TextEditResult, statusMsg: String? = null) {
        val safeCursor = result.cursor.coerceIn(0, result.text.length)
        textFieldValue = TextFieldValue(result.text, TextRange(safeCursor))
        lastEmittedBody = result.text
        onBodyChange(result.text)
        if (statusMsg != null) onShowStatus(statusMsg)
    }

    // Ink & tool state
    var toolMode by remember { mutableStateOf(InkToolMode.PEN) }
    var partialEraser by remember { mutableStateOf(true) }
    var eraserRadiusDp by remember { mutableFloatStateOf(18f) }
    var showEraserOptions by remember { mutableStateOf(false) }
    val latestPartialEraser by rememberUpdatedState(partialEraser)
    val latestEraserRadiusDp by rememberUpdatedState(eraserRadiusDp)
    // The AndroidView child composition outlives note and tool changes.
    val latestInputMode by rememberUpdatedState(canvasInput.value)
    val latestSuppressBodyFocus by rememberUpdatedState(suppressBodyFocus)
    val latestDictationCaretOffset by rememberUpdatedState(dictationCaretOffset)
    val typing = canvasInput.value == CanvasInputMode.TYPING
    val shapeContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val shapePrefs = remember(shapeContext) { shapeContext.getSharedPreferences("canvas_tools", 0) }
    var autoShapes by remember(shapePrefs) { mutableStateOf(shapePrefs.getBoolean("auto_shapes", false)) }
    var tidyThisStroke by remember { mutableStateOf(false) }
    var showRuler by remember { mutableStateOf(false) }
    var showProtractor by remember { mutableStateOf(false) }
    var snapLength by remember { mutableStateOf(false) }
    var snapAngles by remember { mutableStateOf(false) }
    var selectedShape by remember { mutableStateOf(ShapeKind.RECTANGLE) }
    var selectedColor by remember { mutableLongStateOf(inkPalette.first()) }
    var lastPenColor by remember { mutableLongStateOf(inkPalette.first()) }
    var lastHighlighterColor by remember { mutableLongStateOf(CanvasZoomHelper.HIGHLIGHTER_PALETTE.first()) }
    var penWidth by remember { mutableFloatStateOf(PEN_DEFAULT_WIDTH) }
    var highlighterWidth by remember { mutableFloatStateOf(HIGHLIGHTER_DEFAULT_WIDTH) }
    var inkGestures by remember(activeNoteId) { mutableStateOf(false) }
    var gestureAtDown by remember { mutableStateOf(false) }
    var pendingGesture by remember(activeNoteId) { mutableStateOf<PenInkGesture?>(null) }
    var penShortcutsEnabled by remember { mutableStateOf(true) }
    var confirmClear by remember(activeNoteId, strokes) { mutableStateOf(false) }
    if (confirmClear) {
        ConfirmCanvasRemoval(
            title = "Clear all ink?",
            message = "This removes all handwriting, drawings and highlights across this note. Typed text and attachments stay in place.",
            action = "Clear ink",
            onDismiss = { confirmClear = false },
            onConfirm = onClear
        )
    }
    var showShortcutsDialog by remember { mutableStateOf(false) }
    var showMinimalColorStrip by remember { mutableStateOf(false) }
    var showShapePopover by remember { mutableStateOf(false) }
    var showInsertFormatPopover by remember { mutableStateOf(false) }
    var showStylusOptionsPopover by remember { mutableStateOf(false) }

    val activeWidth = if (toolMode == InkToolMode.HIGHLIGHTER) highlighterWidth else penWidth
    val isDarkCanvas = AdaptiveInkColorPolicy.resolveIsDarkPaper(
        isDarkPaperTemplate = paperTemplate == PaperTemplate.DARK,
        darkMode = darkMode,
        eInkMode = eInkMode
    )
    val effectiveDarkCanvas = isDarkCanvas

    LaunchedEffect(effectiveDarkCanvas) {
        if (effectiveDarkCanvas) {
            if (selectedColor == 0xFF1A1C1EL) selectedColor = 0xFFF1F3F5L
            if (lastPenColor == 0xFF1A1C1EL) lastPenColor = 0xFFF1F3F5L
        } else {
            if (selectedColor == 0xFFF1F3F5L) selectedColor = 0xFF1A1C1EL
            if (lastPenColor == 0xFFF1F3F5L) lastPenColor = 0xFF1A1C1EL
        }
    }

    LaunchedEffect(hardwareToggleEraserTrigger) {
        if (hardwareToggleEraserTrigger > 0) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (toolMode == InkToolMode.ERASER) {
                toolMode = InkToolMode.PEN
                selectedColor = lastPenColor
            } else {
                toolMode = InkToolMode.ERASER
            }
            onShowStatus(if (toolMode == InkToolMode.ERASER) "Stylus button: Eraser" else "Stylus button: Pen")
        }
    }

    // Offscreen committed-stroke bitmap cache & zero-allocation pooled paths
    val committedInkCache = remember { CommittedInkBitmapCache() }
    var flingJob by remember { mutableStateOf<Job?>(null) }
    var autoConvertJob by remember { mutableStateOf<Job?>(null) }
    var review by remember(activeNoteId) { mutableStateOf<ReviewSource?>(null) }
    var calculatorNoteId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Long?>(null) }
    val openCalculator = activeNoteId != null && calculatorNoteId == activeNoteId
    (if (openCalculator) ReviewSource(math = true) else review)?.let { source ->
        InkReviewDialog(
            initial = source.preview.orEmpty(), math = source.math, fromInk = source.preview != null,
            dismiss = {
                calculatorNoteId = null
                review = null
            },
            readFraction = if (source.math && source.preview != null) {
                { onReadFraction(activeNoteId, source.ink) }
            } else null,
            append = { onAppendReviewedCopy(activeNoteId, source.preview, source.ink, it) }
        )
    }
    LaunchedEffect(toolMode) {
        if (toolMode != InkToolMode.PEN) canvasInput.value = CanvasInputMode.WRITING
    }
    LaunchedEffect(activeNoteId, osHandwritingMode, toolMode) {
        autoConvertJob?.cancel()
        autoConvertJob = null
    }
    DisposableEffect(Unit) {
        onDispose {
            autoConvertJob?.cancel()
            flingJob?.cancel()
            committedInkCache.recycle()
        }
    }
    val reusableStrokePath = remember { Path() }
    val reusableLassoPath = remember { Path() }

    // Active drawing / shape / drag state (observed directly by the Compose ink Canvas)
    val activePoints = remember { mutableStateListOf<InkPoint>() }
    var predictedPoint by remember { mutableStateOf<InkPoint?>(null) }
    var shapeDrag by remember { mutableStateOf<ShapeDrag?>(null) }
    var shapeCurrent by remember { mutableStateOf<Offset?>(null) }
    var eraserReticle by remember { mutableStateOf<Offset?>(null) }
    var movingShape by remember(activeNoteId, toolMode) { mutableStateOf<ShapeTarget?>(null) }
    var deleteShape by remember(activeNoteId, toolMode) { mutableStateOf<ShapeTarget?>(null) }
    var selectedShapeIndices by remember(activeNoteId) { mutableStateOf<Set<Int>>(emptySet()) }
    var pendingSelectShapeStroke by remember(activeNoteId) { mutableStateOf<InkStroke?>(null) }
    var activeResizeHandle by remember { mutableStateOf<ShapeResizeHandle?>(null) }
    var resizeInitialBounds by remember { mutableStateOf<InkBounds?>(null) }
    var resizePreviewBounds by remember { mutableStateOf<InkBounds?>(null) }
    var resizeStartDoc by remember { mutableStateOf(Offset.Zero) }
    var draggingIndices by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var dragDelta by remember { mutableStateOf(Offset.Zero) }
    var dragStartDocPos by remember { mutableStateOf(Offset.Zero) }
    var strokeDownDocPos by remember { mutableStateOf(Offset.Zero) }
    var strokeDownTimeMs by remember { mutableLongStateOf(0L) }
    var strokeMaxTravelPx by remember { mutableFloatStateOf(0f) }
    var activeGestureIsErasing by remember { mutableStateOf(false) }

    // Freeform Lasso selection state
    val lassoPathPoints = remember { mutableStateListOf<InkPoint>() }
    var lassoSelectedIndices by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var lassoDragging by remember { mutableStateOf(false) }
    var lassoDragStart by remember { mutableStateOf(Offset.Zero) }
    var lassoDragDelta by remember { mutableStateOf(Offset.Zero) }
    var showLassoMoveToPageDialog by remember { mutableStateOf(false) }

    LaunchedEffect(toolMode, strokes.size) {
        if (toolMode != InkToolMode.LASSO) {
            lassoSelectedIndices = emptySet()
            lassoPathPoints.clear()
            lassoDragging = false
            lassoDragDelta = Offset.Zero
            showLassoMoveToPageDialog = false
        } else {
            val valid = lassoSelectedIndices.filter { it in strokes.indices }.toSet()
            if (valid.size != lassoSelectedIndices.size) {
                lassoSelectedIndices = valid
            }
        }
    }

    // Caret insertion target from `^` pen shortcut
    var pendingInsertOffset by remember { mutableStateOf<Int?>(null) }

    // Separate from the BasicTextField selection left behind by Move or Type.
    var penTarget by remember { mutableStateOf<PenInsertion?>(null) }
    DisposableEffect(activeNoteId) {
        onDispose { penTarget = null }
    }
    LaunchedEffect(activeNoteId, toolMode, osHandwritingMode, typing, bodyText) {
        if (toolMode != InkToolMode.PEN || typing || !osHandwritingMode ||
            penTarget?.body != bodyText || penTarget?.owner != activeNoteId
        ) penTarget = null
        if (toolMode != InkToolMode.PEN || typing) pendingInsertOffset = null
    }

    LaunchedEffect(strokes) {
        val target = penTarget
        if (target != null && target.ink.isNotEmpty() && target.resolve(strokes) == null &&
            target.ink.none { candidate -> strokes.any { it === candidate } }
        ) penTarget = null
        val pendingShape = pendingSelectShapeStroke
        if (pendingShape != null) {
            val foundIdx = strokes.indexOfFirst { it === pendingShape }
            if (foundIdx >= 0) {
                selectedShapeIndices = setOf(foundIdx)
                pendingSelectShapeStroke = null
            }
        }
        if (selectedShapeIndices.isNotEmpty()) {
            val valid = selectedShapeIndices.filter { it in strokes.indices }.toSet()
            if (valid.size != selectedShapeIndices.size) selectedShapeIndices = valid
        }
    }

    // Double-tap tracking for stylus convert gesture
    val doubleTapDetector = remember { StylusDoubleTapDetector() }
    LaunchedEffect(toolMode) {
        doubleTapDetector.reset()
    }

    val hasHandwritingStrokes = remember(strokes) {
        strokes.any { s ->
            !s.isHighlighter && !s.isShape && !s.isDrawing && s.points.size >= 2 &&
                (s.boundingBox()?.let { it.width >= 6f || it.height >= 6f } == true)
        }
    }
    val hasMeaningfulPreview = remember(livePreview, mathSolutionPreview) {
        val trimmed = livePreview.trim()
        mathSolutionPreview.isNotBlank() ||
            (trimmed.isNotEmpty() && !trimmed.matches(Regex("""^[.\s·…,:;'-]+$""")))
    }
    var canvasWidthPx by remember { mutableFloatStateOf(0f) }
    var croppingAttachment by remember { mutableStateOf<AttachmentEntity?>(null) }
    var selectedImageId by remember { mutableStateOf<Long?>(null) }
    var selectedTableId by remember { mutableStateOf<Long?>(null) }
    var editingBoxId by remember(activeNoteId) { mutableStateOf<Long?>(null) }
    var lastInkLiftMs by remember { mutableLongStateOf(-350L) }
    val imageCardBounds = remember { mutableStateMapOf<Long, Rect>() }
    val textBoxBounds = remember { mutableStateMapOf<Long, Rect>() }
    val audioCardBounds = remember { mutableStateMapOf<Long, Rect>() }

    // In-document select-and-drag text reordering state
    var outerSurfaceCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var dragPillCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var isDraggingSelectedText by remember { mutableStateOf(false) }
    var textDropOffset by remember { mutableStateOf<Int?>(null) }
    var dragGhostPosInSurface by remember { mutableStateOf<Offset?>(null) }
    var dragSnapshotText by remember { mutableStateOf("") }
    var dragSnapshotSelStart by remember { mutableIntStateOf(0) }
    var dragSnapshotSelEnd by remember { mutableIntStateOf(0) }
    var directTextDragging by remember { mutableStateOf(false) }
    var directTextDownDoc by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(attachments) {
        val validImageIds = attachments
            .asSequence()
            .filter { it.type == AttachmentType.IMAGE.name }
            .map { it.id }
            .toSet()
        imageCardBounds.keys.retainAll(validImageIds)
        if (selectedImageId != null && selectedImageId !in validImageIds) {
            selectedImageId = null
        }

        val validTextBoxIds = attachments
            .asSequence()
            .filter { it.type == AttachmentType.TEXT_BOX.name }
            .map { it.id }
            .toSet()
        textBoxBounds.keys.retainAll(validTextBoxIds)
        if (editingBoxId != null && editingBoxId !in validTextBoxIds) editingBoxId = null

        val validAudioIds = attachments
            .asSequence()
            .filter { it.type == AttachmentType.AUDIO.name }
            .map { it.id }
            .toSet()
        audioCardBounds.keys.retainAll(validAudioIds)

        val validTableIds = attachments
            .asSequence()
            .filter { it.type == AttachmentType.TABLE.name }
            .map { it.id }
            .toSet()
        if (selectedTableId != null && selectedTableId !in validTableIds) {
            selectedTableId = null
        }
    }

    // Infinite scroll state, zoom state & dynamically expanding page height (bounded safely)
    val pageScrollState = rememberScrollState()
    val pageHorizontalScrollState = rememberScrollState()
    var canvasZoom by remember { mutableFloatStateOf(CanvasZoomHelper.DEFAULT_ZOOM) }
    val maxInkYPx = remember(strokes) {
        strokes.maxOfOrNull { s -> s.points.maxOfOrNull { it.y } ?: 0f } ?: 0f
    }
    val maxImageBottomPx = remember(attachments, density, textContentHeightPx, textOriginYPx) {
        var maxBottom = 0f
        var imageIdx = 0
        var textBoxIdx = 0
        var audioIdx = 0
        attachments.forEach { att ->
            val attType = runCatching { AttachmentType.valueOf(att.type) }.getOrNull()
            if (attType == AttachmentType.IMAGE ||
                attType == AttachmentType.TEXT_BOX ||
                attType == AttachmentType.TABLE ||
                attType == AttachmentType.AUDIO
            ) {
                val fallbackY = when (attType) {
                    AttachmentType.IMAGE -> maxOf(textOriginYPx + textContentHeightPx + 32f, 120f) + imageIdx * 260f
                    AttachmentType.TEXT_BOX -> maxOf(textOriginYPx + textContentHeightPx + 32f, 140f) + textBoxIdx * 220f
                    AttachmentType.AUDIO -> maxOf(textOriginYPx + textContentHeightPx + 32f, 120f) + audioIdx * 72f
                    else -> 140f
                }
                val y = if (att.posX < 0f || att.posY < 0f) fallbackY else att.posY
                val hPx = with(density) {
                    if (attType == AttachmentType.AUDIO) 64.dp.toPx() else att.heightDp.dp.toPx()
                }
                val bottom = y + hPx
                if (bottom > maxBottom) maxBottom = bottom
                if (attType == AttachmentType.IMAGE) imageIdx++
                else if (attType == AttachmentType.TEXT_BOX) textBoxIdx++
                else if (attType == AttachmentType.AUDIO) audioIdx++
            }
        }
        maxBottom
    }
    val coroutineScope = rememberCoroutineScope()
    var manualPageCount by remember { mutableIntStateOf(1) }
    LaunchedEffect(activeNoteId, toolMode) {
        shapeDrag = null
        shapeCurrent = null
        selectedTableId = null
        editingBoxId = null
    }
    LaunchedEffect(activeNoteId) {
        flingJob?.cancel()
        flingJob = null
        lassoSelectedIndices = emptySet()
        lassoPathPoints.clear()
        lassoDragging = false
        lassoDragDelta = Offset.Zero
        showLassoMoveToPageDialog = false
        pendingInsertOffset = null
        croppingAttachment = null
        canvasZoom = 1f
        audioCardBounds.clear()
        committedInkCache.dropBackingBitmap()
    }
    LaunchedEffect(activeNoteId, isPaged) {
        manualPageCount = 1
    }
    val textBottomPx = textOriginYPx + textContentHeightPx
    val contentMaxPx = maxOf(
        maxInkYPx,
        textBottomPx,
        maxImageBottomPx
    )
    val pageStridePx = with(density) { PAGE_STRIDE_DP.toPx() }
    val computedPageCount = if (isPaged) {
        LassoSelectionHelper.computePageCount(
            contentMaxYPx = contentMaxPx,
            pageHeightPx = pageStridePx,
            minPages = manualPageCount
        )
    } else {
        1
    }
    val dynamicPageHeightDp = with(density) {
        if (isPaged) {
            (PAGE_STRIDE_DP * computedPageCount).coerceIn(PAGE_HEIGHT_DP, 26520.dp)
        } else {
            InkFramePolicy.pageHeightDp((contentMaxPx + 720f).toDp().value).dp
        }
    }
    val useBitmapCache = CommittedInkBitmapCache.shouldUseNativeBitmapCache(
        canvasWidthPx = canvasWidthPx.roundToInt(),
        canvasHeightPx = with(density) { dynamicPageHeightDp.toPx().roundToInt() },
        canvasZoom = canvasZoom
    )
    LaunchedEffect(useBitmapCache, strokes.isEmpty()) {
        if (!useBitmapCache || strokes.isEmpty()) {
            committedInkCache.invalidate()
            committedInkCache.dropBackingBitmap()
        }
    }
    val currentPageIndex = if (isPaged && pageStridePx > 0f) {
        (((pageScrollState.value.toFloat() / canvasZoom) + pageStridePx * 0.35f) / pageStridePx)
            .toInt()
            .coerceIn(0, (computedPageCount - 1).coerceAtLeast(0))
    } else {
        0
    }


    // Keep latest callbacks/state accessible inside native MotionEvent handler and child ComposeView
    val latestPalmRejection by rememberUpdatedState(stylusOnlyPalmRejection)
    val latestPaperTemplate by rememberUpdatedState(paperTemplate)
    val latestEInkMode by rememberUpdatedState(eInkMode)
    val latestEInkTone by rememberUpdatedState(eInkTone)
    val latestDarkMode by rememberUpdatedState(darkMode)
    val latestIsDarkCanvas by rememberUpdatedState(isDarkCanvas)
    val latestIsPaged by rememberUpdatedState(isPaged)
    val latestComputedPageCount by rememberUpdatedState(computedPageCount)
    val latestToolMode by rememberUpdatedState(toolMode)
    val latestNoteId by rememberUpdatedState(activeNoteId)
    val latestSelectedShape by rememberUpdatedState(selectedShape)
    val latestSelectedColor by rememberUpdatedState(selectedColor)
    val latestActiveWidth by rememberUpdatedState(activeWidth)
    val latestHasHandwriting by rememberUpdatedState(hasHandwritingStrokes)
    val latestPenShortcuts by rememberUpdatedState(penShortcutsEnabled)
    val latestCommit by rememberUpdatedState(onStrokeCompleted)
    val latestOnEraseAt by rememberUpdatedState(onEraseAt)
    val latestOnBeginEraseTransaction by rememberUpdatedState(onBeginEraseTransaction)
    val latestOnEraseAtInTransaction by rememberUpdatedState(onEraseAtInTransaction)
    val latestOnPartialEraseAtInTransaction by rememberUpdatedState(onPartialEraseAtInTransaction)
    val latestOnEndEraseTransaction by rememberUpdatedState(onEndEraseTransaction)
    val latestOnEraseInBounds by rememberUpdatedState(onEraseInBounds)
    val latestHardwarePageTurnDirection by rememberUpdatedState(hardwarePageTurnDirection)
    val latestOnDropText by rememberUpdatedState(onDropText)
    val latestOnDropImageUri by rememberUpdatedState(onDropImageUri)
    val latestOnDropPdfUri by rememberUpdatedState(onDropPdfUri)
    val latestOsHandwritingMode by rememberUpdatedState(osHandwritingMode)
    val latestOsHandwritingAvailable by rememberUpdatedState(osHandwritingAvailable)
    val bodyFocusRequester = remember { FocusRequester() }
    var dismissedOsHandwritingHint by remember { mutableStateOf(false) }
    LaunchedEffect(osHandwritingMode) {
        if (osHandwritingMode) {
            dismissedOsHandwritingHint = false
        }
    }
    val latestOnFindStrokeGroup by rememberUpdatedState(onFindStrokeGroup)
    val latestOnMoveStrokes by rememberUpdatedState(onMoveStrokes)
    val latestOnResizeStrokes by rememberUpdatedState(onResizeStrokes)
    val latestOnDoubleTapConvert by rememberUpdatedState(onDoubleTapConvert)
    val latestOnAutoConvertHandwriting by rememberUpdatedState(onAutoConvertHandwriting)
    val latestOnFindOcrClusterAt by rememberUpdatedState(onFindOcrClusterAt)
    val latestOnKeepHandwritingAsInk by rememberUpdatedState(onKeepHandwritingAsInk)
    val latestOnShowStatus by rememberUpdatedState(onShowStatus)
    val latestStrokes by rememberUpdatedState(strokes)
    val latestRaster by rememberUpdatedState(remember(strokes) { InkFramePolicy.rasterPrefix(strokes) })
    var handoff by remember { mutableStateOf<InkHandoff?>(null) }
    val latestPageHeightDp by rememberUpdatedState(dynamicPageHeightDp)
    val latestEditBodyIfCurrent by rememberUpdatedState(onEditBodyIfCurrent)
    val latestOnBodyChange by rememberUpdatedState(onBodyChange)
    val latestAttachments by rememberUpdatedState(attachments)
    val latestPlayingAudioUri by rememberUpdatedState(playingAudioUri)
    val latestOnToggleAudio by rememberUpdatedState(onToggleAudio)
    val latestOnUpdateAttachment by rememberUpdatedState(onUpdateAttachment)
    val latestOnDeleteAttachment by rememberUpdatedState(onDeleteAttachment)
    val latestOnDetachSelectedTextToBox by rememberUpdatedState(onDetachSelectedTextToBox)
    val latestOnMergeTextBoxToNote by rememberUpdatedState(onMergeTextBoxToNote)
    val latestOnPointerPositionChanged by rememberUpdatedState(onPointerPositionChanged)
    val latestOnCursorOffsetChanged by rememberUpdatedState(onCursorOffsetChanged)
    val latestSelectedImageId by rememberUpdatedState(selectedImageId)
    val latestSelectedTableId by rememberUpdatedState(selectedTableId)
    val latestOnUpdateTableData by rememberUpdatedState(onUpdateTableData)
    val latestOnScribbleClearTableCell by rememberUpdatedState(onScribbleClearTableCell)
    val latestTextFieldValue by rememberUpdatedState(textFieldValue)
    val latestTextLayout by rememberUpdatedState(textLayoutResult)
    val latestCanvasZoom by rememberUpdatedState(canvasZoom)

    LaunchedEffect(hardwarePageTurnTrigger) {
        val direction = latestHardwarePageTurnDirection
        if (hardwarePageTurnTrigger > 0 && latestIsPaged && direction != 0) {
            flingJob?.cancel()
            flingJob = null
            val pageStepPx = pageStridePx * latestCanvasZoom
            val targetY = (pageScrollState.value + direction * pageStepPx)
                .roundToInt()
                .coerceIn(0, pageScrollState.maxValue.coerceAtLeast(0))
            pageScrollState.animateScrollTo(targetY)
        }
    }

    LaunchedEffect(textFieldValue.selection.end, textFieldValue.text.length) {
        val safeOffset = textFieldValue.selection.end.coerceIn(0, textFieldValue.text.length)
        latestOnCursorOffsetChanged(safeOffset)
    }

    LaunchedEffect(textFieldValue.selection, textFieldValue.text, textLayoutResult, textOriginYPx) {
        val layout = textLayoutResult ?: return@LaunchedEffect
        val offset = textFieldValue.selection.end.coerceIn(0, textFieldValue.text.length)
        runCatching {
            val cursorRect = layout.getCursorRect(offset)
            val docX = (cursorRect.left + textPadStartPx).coerceAtLeast(24f)
            val docY = (cursorRect.bottom + textOriginYPx + 16f).coerceAtLeast(textOriginYPx)
            latestOnPointerPositionChanged(docX, docY)
        }
    }

    fun isStylusOrEraserEvent(ev: MotionEvent): Boolean {
        val t = ev.getToolType(0)
        return t == MotionEvent.TOOL_TYPE_STYLUS || t == MotionEvent.TOOL_TYPE_ERASER
    }

    fun resolveImageCardBounds(att: AttachmentEntity, imageIdx: Int): Rect {
        imageCardBounds[att.id]?.let { return it }
        val densityVal = density.density
        val (clampedW, clampedH) = ImageCardInteractionHelper.clampCardSizeDp(att.widthDp, att.heightDp)
        val wPx = clampedW * densityVal
        val hPx = clampedH * densityVal
        val fallbackY = maxOf(textOriginYPx + textContentHeightPx + 32f, 120f) + imageIdx * 260f
        val left = if (att.posX < 0f || att.posY < 0f) 24f else att.posX
        val top = if (att.posX < 0f || att.posY < 0f) fallbackY else att.posY
        return Rect(left = left, top = top, right = left + wPx, bottom = top + hPx)
    }

    fun isOverImageControlHandle(docX: Float, docY: Float): Boolean {
        val selectedId = latestSelectedImageId ?: return false
        val edgeBandPx = with(density) { 18.dp.toPx() }
        val actionBarWidthPx = with(density) { 164.dp.toPx() }
        val actionBarHeightPx = with(density) { 48.dp.toPx() }
        var imageIdx = 0
        for (att in latestAttachments) {
            if (att.type != AttachmentType.IMAGE.name) continue
            val bounds = resolveImageCardBounds(att, imageIdx)
            imageIdx++
            if (att.id == selectedId) {
                return ImageCardInteractionHelper.isPointOnSelectionControlPerimeter(
                    docX = docX,
                    docY = docY,
                    left = bounds.left,
                    top = bounds.top,
                    right = bounds.right,
                    bottom = bounds.bottom,
                    edgeBandPx = edgeBandPx,
                    actionBarWidthPx = actionBarWidthPx,
                    actionBarHeightPx = actionBarHeightPx
                )
            }
        }
        return false
    }

    fun isOverImageCard(docX: Float, docY: Float): Boolean {
        var imageIdx = 0
        for (att in latestAttachments) {
            if (att.type != AttachmentType.IMAGE.name) continue
            val bounds = resolveImageCardBounds(att, imageIdx)
            imageIdx++
            if (ImageCardInteractionHelper.isPointInsideCard(
                    docX = docX,
                    docY = docY,
                    left = bounds.left,
                    top = bounds.top,
                    right = bounds.right,
                    bottom = bounds.bottom
                )
            ) {
                return true
            }
        }
        return false
    }

    fun resolveTextBoxBounds(att: AttachmentEntity, textBoxIdx: Int): Rect {
        textBoxBounds[att.id]?.let { return it }
        val densityVal = density.density
        val (clampedW, clampedH) = ImageCardInteractionHelper.clampCardSizeDp(att.widthDp, att.heightDp)
        val wPx = clampedW * densityVal
        val hPx = clampedH * densityVal
        val fallbackY = maxOf(textOriginYPx + textContentHeightPx + 32f, 140f) + textBoxIdx * 220f
        val left = if (att.posX < 0f || att.posY < 0f) 24f else att.posX
        val top = if (att.posX < 0f || att.posY < 0f) fallbackY else att.posY
        return Rect(left = left, top = top, right = left + wPx, bottom = top + hPx)
    }

    fun isOverTextBox(docX: Float, docY: Float, margin: Float = 12f): Boolean {
        var tbIdx = 0
        for (att in latestAttachments) {
            if (att.type != AttachmentType.TEXT_BOX.name) continue
            val bounds = resolveTextBoxBounds(att, tbIdx)
            tbIdx++
            if (docX in (bounds.left - margin)..(bounds.right + margin) &&
                docY in (bounds.top - margin)..(bounds.bottom + margin)
            ) {
                return true
            }
        }
        return false
    }

    fun resolveAudioCardBounds(att: AttachmentEntity, audioIdx: Int): Rect {
        audioCardBounds[att.id]?.let { return it }
        val densityVal = density.density
        val wPx = 280f * densityVal
        val hPx = 56f * densityVal
        val fallbackY = maxOf(textOriginYPx + textContentHeightPx + 32f, 120f) + audioIdx * 72f
        val left = if (att.posX < 0f || att.posY < 0f) 24f else att.posX
        val top = if (att.posX < 0f || att.posY < 0f) fallbackY else att.posY
        return Rect(left = left, top = top, right = left + wPx, bottom = top + hPx)
    }

    fun isOverAudioCard(docX: Float, docY: Float): Boolean {
        val margin = 12f
        var audioIdx = 0
        for (att in latestAttachments) {
            if (att.type != AttachmentType.AUDIO.name) continue
            val bounds = resolveAudioCardBounds(att, audioIdx)
            audioIdx++
            if (docX in (bounds.left - margin)..(bounds.right + margin) &&
                docY in (bounds.top - margin)..(bounds.bottom + margin)
            ) {
                return true
            }
        }
        return false
    }

    fun resolveTableCardBounds(att: AttachmentEntity): Rect {
        val b = CanvasTableGeometry.resolveBoundsPx(
            posX = att.posX,
            posY = att.posY,
            widthDp = att.widthDp,
            heightDp = att.heightDp,
            density = density.density
        )
        return Rect(left = b.left, top = b.top, right = b.right, bottom = b.bottom)
    }

    fun isOverTableControlHandle(docX: Float, docY: Float): Boolean {
        val selectedId = latestSelectedTableId ?: return false
        val att = latestAttachments.firstOrNull {
            it.id == selectedId && it.type == AttachmentType.TABLE.name
        } ?: return false
        val bounds = resolveTableCardBounds(att)
        val toolbarHeightPx = with(density) { 42.dp.toPx() }
        val toolbarWidthPx = with(density) { 320.dp.toPx() }
        val resizeZonePx = with(density) { 32.dp.toPx() }
        val showToolbarAbove = bounds.top >= toolbarHeightPx
        val toolbarTop = if (showToolbarAbove) bounds.top - toolbarHeightPx else bounds.bottom + 1f
        val toolbarBottom = if (showToolbarAbove) bounds.top - 1f else bounds.bottom + toolbarHeightPx
        val inToolbar = docX in (bounds.left - 8f)..(maxOf(bounds.right, bounds.left + toolbarWidthPx) + 8f) &&
            docY in toolbarTop..toolbarBottom
        val inResize = isPointInTableExteriorResizeHandle(
            docX = docX,
            docY = docY,
            tableRightPx = bounds.right,
            tableBottomPx = bounds.bottom,
            handleSizePx = resizeZonePx
        )
        return inToolbar || inResize
    }

    fun isOverTableCard(docX: Float, docY: Float): Boolean {
        for (att in latestAttachments) {
            if (att.type != AttachmentType.TABLE.name) continue
            val bounds = resolveTableCardBounds(att)
            if (ImageCardInteractionHelper.isPointInsideCard(
                    docX = docX,
                    docY = docY,
                    left = bounds.left,
                    top = bounds.top,
                    right = bounds.right,
                    bottom = bounds.bottom
                )
            ) {
                return true
            }
        }
        return false
    }

    fun placeVisibleFloatingObject(widthDp: Float, heightDp: Float): Pair<Float, Float>? {
        flingJob?.cancel()
        selectedTableId = null
        selectedImageId = null
        editingBoxId = null
        val viewport = outerSurfaceCoords?.size ?: return null
        val zoom = canvasZoom.coerceAtLeast(0.01f)
        val left = pageHorizontalScrollState.value / zoom
        val top = pageScrollState.value / zoom
        val view = FloatingBoxPolicy.Bounds(
            left, top,
            minOf(canvasWidthPx, left + viewport.width / zoom),
            minOf(with(density) { dynamicPageHeightDp.toPx() }, top + viewport.height / zoom)
        )
        var image = 0
        var box = 0
        var audio = 0
        val occupied = mutableListOf<FloatingBoxPolicy.Bounds>()
        // Reserve the top text line band so inserted objects do not cover typing or placeholder text.
        val topTextReserveBottom = textOriginYPx + with(density) { 44.dp.toPx() }
        if (top < topTextReserveBottom) {
            occupied += FloatingBoxPolicy.Bounds(
                left = 0f,
                top = 0f,
                right = canvasWidthPx,
                bottom = topTextReserveBottom
            )
        }
        attachments.forEach { item ->
            val rect = when (item.type) {
                AttachmentType.TABLE.name -> resolveTableCardBounds(item)
                AttachmentType.TEXT_BOX.name -> resolveTextBoxBounds(item, box++)
                AttachmentType.IMAGE.name -> resolveImageCardBounds(item, image++)
                AttachmentType.AUDIO.name -> resolveAudioCardBounds(item, audio++)
                else -> return@forEach
            }
            occupied += FloatingBoxPolicy.Bounds(rect.left, rect.top, rect.right, rect.bottom)
        }
        return FloatingBoxPolicy.place(view, density.density, occupied, widthDp = widthDp, heightDp = heightDp)
    }

    fun addVisibleTextBox() {
        val (x, y) = placeVisibleFloatingObject(widthDp = 260f, heightDp = 120f) ?: return
        onAddTextBox(x, y)
    }

    fun addVisibleTable() {
        val pos = placeVisibleFloatingObject(widthDp = 360f, heightDp = 180f)
        if (pos != null) {
            onAddTableAt(pos.first, pos.second)
        } else {
            onAddTable()
        }
    }

    fun moveAttachmentToPage(
        att: AttachmentEntity,
        currentLeft: Float,
        currentTop: Float,
        targetPageIndex: Int
    ) {
        val densityVal = density.density
        val itemHeightPx = if (att.type == AttachmentType.TABLE.name) {
            resolveTableCardBounds(att).height
        } else {
            att.heightDp * densityVal
        }
        val bottomMarginPx = with(density) { (PAGE_GAP_DP + 16.dp).toPx() }
        val newY = PageTransferHelper.computeTargetPageY(
            currentY = currentTop,
            targetPageIndex = targetPageIndex,
            pageStridePx = pageStridePx,
            itemHeightPx = itemHeightPx,
            bottomMarginPx = bottomMarginPx
        )
        val deltaY = newY - currentTop
        if ((att.type == AttachmentType.IMAGE.name || att.type == AttachmentType.TABLE.name) && abs(deltaY) >= 1f) {
            val bounds = if (att.type == AttachmentType.TABLE.name) {
                val b = resolveTableCardBounds(att)
                Rect(
                    left = currentLeft,
                    top = currentTop,
                    right = currentLeft + b.width,
                    bottom = currentTop + b.height
                )
            } else {
                val (oldW, oldH) = ImageCardInteractionHelper.clampCardSizeDp(att.widthDp, att.heightDp)
                Rect(
                    left = currentLeft,
                    top = currentTop,
                    right = currentLeft + oldW * densityVal,
                    bottom = currentTop + oldH * densityVal
                )
            }
            val attachedStrokeIndices = ImageCardInteractionHelper.findStrokeIndicesInsideRect(
                strokes = latestStrokes,
                left = bounds.left,
                top = bounds.top,
                right = bounds.right,
                bottom = bounds.bottom
            )
            if (attachedStrokeIndices.isNotEmpty()) {
                latestOnMoveStrokes(attachedStrokeIndices, 0f, deltaY)
            }
        }
        latestOnUpdateAttachment(
            att.copy(
                posX = currentLeft,
                posY = newY,
                widthDp = att.widthDp,
                heightDp = att.heightDp
            )
        )
        coroutineScope.launch {
            pageScrollState.animateScrollTo((targetPageIndex * pageStridePx * latestCanvasZoom).roundToInt())
        }
        latestOnShowStatus("Moved to Page ${targetPageIndex + 1}")
    }

    fun isOverSelectedText(docX: Float, docY: Float): Boolean {
        val tfv = latestTextFieldValue
        if (tfv.selection.collapsed) return false
        val layout = latestTextLayout ?: return false
        if (layout.layoutInput.text.text != tfv.text) return false
        val s = tfv.selection.min.coerceIn(0, tfv.text.length)
        val e = tfv.selection.max.coerceIn(s, tfv.text.length)
        for (i in s until e) {
            if (tfv.text[i].isWhitespace()) continue
            val box = runCatching { layout.getBoundingBox(i) }.getOrNull() ?: continue
            if (docX in (box.left + textPadStartPx - 6f)..(box.right + textPadStartPx + 6f) &&
                docY in (box.top + textOriginYPx - 6f)..(box.bottom + textOriginYPx + 6f)
            ) {
                return true
            }
        }
        return false
    }

    fun moveWordAt(ev: MotionEvent, docX: Float, docY: Float): IntRange? {
        if (ev.getToolType(0) != MotionEvent.TOOL_TYPE_STYLUS) return null
        val layout = latestTextLayout ?: return null
        val text = latestTextFieldValue.text
        if (text.isEmpty() || layout.layoutInput.text.text != text) return null
        val local = Offset(docX - textPadStartPx, docY - latestTextOriginYPx)
        val offset = layout.getOffsetForPosition(local)
        // Cursor positions can point just after the glyph under the pen.
        for (index in offset downTo offset - 1) {
            if (index in text.indices && layout.getBoundingBox(index).contains(local)) {
                val selection = latestTextFieldValue.selection
                if (!selection.collapsed && index in selection.min until selection.max) {
                    return selection.min until selection.max
                }
                val line = layout.getLineForOffset(index)
                return TextDragReorderHelper.dragRangeAt(
                    text, index, layout.getLineStart(line), layout.getLineEnd(line, visibleEnd = true)
                )
            }
        }
        return null
    }

    fun activeResizableSelection(): Pair<Set<Int>, InkBounds>? {
        val indices = when {
            latestToolMode == InkToolMode.LASSO && lassoSelectedIndices.isNotEmpty() -> lassoSelectedIndices
            selectedShapeIndices.isNotEmpty() -> selectedShapeIndices
            else -> return null
        }
        val bounds = LassoSelectionHelper.computeSelectionBounds(latestStrokes, indices) ?: return null
        return indices to bounds
    }

    fun hitActiveResizeHandle(docX: Float, docY: Float): Pair<ShapeResizeHandle, InkBounds>? {
        val (_, bounds) = activeResizableSelection() ?: return null
        val safeZoom = latestCanvasZoom.coerceAtLeast(0.25f)
        val isLasso = latestToolMode == InkToolMode.LASSO
        val handleRadiusPx = with(density) { (if (isLasso) 6.dp else 6.5.dp).toPx() } / safeZoom
        val padPx = ShapeResizeHelper.effectivePadPx(bounds, if (isLasso) 12f else 10f, handleRadiusPx * 6.5f)
        val hitRadiusPx = with(density) { 24.dp.toPx() } / safeZoom
        val handle = ShapeResizeHelper.hitTestHandle(docX, docY, bounds, padPx, hitRadiusPx) ?: return null
        return handle to bounds
    }

    fun shouldInterceptMotion(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            // Includes synthetic pen-down when a palm was already resting on the page.
            canvasInput.value = canvasInput.value.onPointerDown(isStylusOrEraserEvent(ev))
            flingJob?.cancel()
            flingJob = null
        }
        val (docX, docY) = CanvasZoomHelper.screenToDoc(
            ev.x,
            ev.y,
            pageHorizontalScrollState.value.toFloat(),
            pageScrollState.value.toFloat(),
            latestCanvasZoom
        )
        if (hitActiveResizeHandle(docX, docY) != null) return true
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            editingBoxId?.let { id ->
                if (textBoxBounds[id]?.contains(Offset(docX, docY)) != true) editingBoxId = null
            }
            if (!isOverTableControlHandle(docX, docY) && !isOverTableCard(docX, docY)) selectedTableId = null
        }
        // Never hijack the image card's Resize arrow or -/+/Crop/Delete buttons, even with stylus!
        if (isOverImageControlHandle(docX, docY)) return false
        // Never hijack a selected table's floating control bar or exterior bottom-right resize handle!
        if (isOverTableControlHandle(docX, docY)) return false
        // Allow Eraser/Lasso (and hardware stylus eraser) over floating audio cards & text boxes
        if (latestToolMode == InkToolMode.ERASER ||
            latestToolMode == InkToolMode.LASSO ||
            ev.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER
        ) {
            return true
        }
        // Embedded audio and text controls handle their own gestures.
        if (isOverAudioCard(docX, docY)) return false
        if (isOverTextBox(docX, docY, margin = 0f)) return false
        // In OS-native handwriting mode with the Pen tool, delegate stylus (not hardware eraser)
        // directly to Android 16 / Gboard / Lenovo Easy Jot across main body, table cells, and text boxes.
        if (ev.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS &&
            StylusHandwritingRoutingPolicy.shouldDelegateToOsHandwriting(
                osHandwritingMode = latestOsHandwritingMode,
                isPenTool = latestToolMode == InkToolMode.PEN,
                isMoveMode = latestToolMode == InkToolMode.MOVE,
                isLassoMode = latestToolMode == InkToolMode.LASSO,
                isEraserPointer = false,
                isOsHandwritingAvailable = latestOsHandwritingAvailable
            )
        ) {
            return false
        }
        // Over an interactive table's cell grid: ALWAYS capture stylus/eraser strokes (including
        // the bottom-right cell, since the resize handle sits strictly outside the table bounds) so
        // BasicTextField / system stylus-handwriting IME never hijacks handwriting or scribble-to-delete;
        // let finger touches pass through to focus and edit cells natively.
        if (isOverTableCard(docX, docY)) {
            val toolType = ev.getToolType(0)
            if (toolType == MotionEvent.TOOL_TYPE_STYLUS || toolType == MotionEvent.TOOL_TYPE_ERASER) {
                return latestToolMode != InkToolMode.MOVE
            }
            if (toolType == MotionEvent.TOOL_TYPE_FINGER) {
                return latestToolMode == InkToolMode.LASSO
            }
            return latestToolMode != InkToolMode.MOVE
        }
        // Never hijack touches inside a floating text box (with 12px margin) so typing,
        // dragging its header, resizing its corner, and tapping -/+/X work smoothly with finger & stylus!
        if (isOverTextBox(docX, docY)) return false
        // Only an explicit typing session can move selected text with a finger.
        if (canvasInput.value == CanvasInputMode.TYPING && !latestTextFieldValue.selection.collapsed &&
            latestToolMode != InkToolMode.ERASER &&
            latestToolMode != InkToolMode.LASSO &&
            isOverSelectedText(docX, docY)
        ) {
            return true
        }
        if (canvasInput.value == CanvasInputMode.TYPING && !isStylusOrEraserEvent(ev)) return false
        // In Move mode, never hijack touches inside an image card so dragging images works seamlessly
        if (latestToolMode == InkToolMode.MOVE && (isOverImageCard(docX, docY) || isOverTableCard(docX, docY))) return false
        return when {
            latestToolMode == InkToolMode.MOVE -> latestOnFindStrokeGroup(docX, docY).isNotEmpty() ||
                moveWordAt(ev, docX, docY) != null
            latestToolMode == InkToolMode.LASSO -> true
            latestPalmRejection -> isStylusOrEraserEvent(ev)
            else -> true
        }
    }

    fun insertionAt(point: Offset, table: Boolean = false): PenInsertion? {
        val body = textFieldValue.text
        val offset = when {
            table || body.isEmpty() -> 0
            pendingInsertOffset != null -> pendingInsertOffset!!.coerceIn(0, body.length)
            else -> {
                val layout = latestTextLayout?.takeIf { it.layoutInput.text.text == body } ?: return null
                val y = point.y - latestTextOriginYPx
                when {
                    y < 0f -> 0
                    y >= layout.getLineBottom(layout.lineCount - 1) -> body.length
                    else -> layout.getOffsetForPosition(Offset(point.x - textPadStartPx, y))
                }
            }
        }
        if (!table) {
            textFieldValue = textFieldValue.copy(selection = TextRange(offset))
            if (point.y > latestTextOriginYPx + textContentHeightPx + 48f && offset == body.length) {
                latestOnShowStatus("Writing at the end of the text. Use a text box for free placement.")
            }
        }
        return PenInsertion(latestNoteId, body, offset, inTable = table)
    }

    fun currentConversion(): PenConversion? {
        val anchor = penTarget ?: return null
        if (anchor.ink.isEmpty()) return null
        return PenConversion(anchor) {
            penTarget === anchor && latestNoteId == anchor.owner && latestOsHandwritingMode &&
                latestToolMode == InkToolMode.PEN && canvasInput.value == CanvasInputMode.WRITING &&
                activePoints.isEmpty() && textFieldValue.text == anchor.body &&
                (anchor.inTable || textFieldValue.selection == TextRange(anchor.offset))
        }
    }

    fun latestOnStrokeCompleted(stroke: InkStroke) {
        val transaction = InkHandoff(latestStrokes, stroke)
        if (latestToolMode == InkToolMode.PEN && latestOsHandwritingMode &&
            !stroke.isShape && !stroke.isDrawing && !stroke.isHighlighter
        ) {
            val table = isOverTableCard(strokeDownDocPos.x, strokeDownDocPos.y)
            val previous = penTarget?.takeIf {
                it.owner == latestNoteId && it.body == textFieldValue.text && it.inTable == table &&
                    (it.ink.isEmpty() || handoff?.previewFor(latestStrokes) === it.ink.last() ||
                        it.resolve(latestStrokes) != null)
            }
            val start = previous ?: insertionAt(strokeDownDocPos, table)
            penTarget = start?.append(stroke)
            pendingInsertOffset = null
            if (start == null) latestOnShowStatus("Kept ink. Tap a text position and try again.")
        }
        handoff = transaction
        latestCommit(stroke)
        // The outer StateFlow collector may miss the child draw's frame. Never leave a
        // ghost if the editor rejects a submission or an immediate undo cancels it.
        coroutineScope.launch {
            repeat(2) { withFrameNanos { } }
            if (handoff === transaction) handoff = null
        }
    }

    fun scheduleAutoConvertIfNeeded() {
        if (!StylusHandwritingRoutingPolicy.shouldAutoConvertStrokesToText(
                osHandwritingMode = latestOsHandwritingMode,
                isPenTool = latestToolMode == InkToolMode.PEN,
                isMoveMode = latestToolMode == InkToolMode.MOVE,
                isLassoMode = latestToolMode == InkToolMode.LASSO,
                isEraserPointer = false
            )
        ) {
            return
        }
        autoConvertJob?.cancel()
        autoConvertJob = coroutineScope.launch {
            delay(StylusHandwritingRoutingPolicy.AUTO_CONVERT_IDLE_DELAY_MS)
            if (activePoints.isEmpty() && latestOsHandwritingMode && latestToolMode == InkToolMode.PEN) {
                val targetOffset = currentConversion() ?: return@launch
                latestOnAutoConvertHandwriting(targetOffset)
            }
        }
    }

    fun eraseAtPoint(x: Float, y: Float, radius: Float) {
        if (latestPartialEraser) latestOnPartialEraseAtInTransaction(x, y, radius)
        else latestOnEraseAtInTransaction(x, y, radius)
    }

    fun handleMotionEvent(ev: MotionEvent) {
        val scrollX = pageHorizontalScrollState.value.toFloat()
        val scrollY = pageScrollState.value.toFloat()
        val zoom = latestCanvasZoom
        val (docX, docY) = CanvasZoomHelper.screenToDoc(ev.x, ev.y, scrollX, scrollY, zoom)
        val isHardwareEraser = ev.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                autoConvertJob?.cancel()
                autoConvertJob = null
                flingJob?.cancel()
                flingJob = null
                predictedPoint = null
                if (latestSelectedImageId != null && !isOverImageControlHandle(docX, docY)) {
                    selectedImageId = null
                }
                val resizeHit = hitActiveResizeHandle(docX, docY)
                if (resizeHit != null) {
                    activeResizeHandle = resizeHit.first
                    resizeInitialBounds = resizeHit.second
                    resizePreviewBounds = resizeHit.second
                    resizeStartDoc = Offset(docX, docY)
                    return
                }
                if (latestToolMode != InkToolMode.LASSO && latestToolMode != InkToolMode.MOVE &&
                    selectedShapeIndices.isNotEmpty()
                ) {
                    selectedShapeIndices = emptySet()
                }
                if (latestSelectedTableId != null && !isOverTableControlHandle(docX, docY) && !isOverTableCard(docX, docY)) {
                    selectedTableId = null
                }
                // Lasso can select typed text even while the pen is active.
                // Drag the selected glyphs directly without a second toolbar gesture.
                if ((canvasInput.value == CanvasInputMode.TYPING || latestToolMode == InkToolMode.LASSO) &&
                    !latestTextFieldValue.selection.collapsed &&
                    latestToolMode != InkToolMode.ERASER && !isHardwareEraser &&
                    isOverSelectedText(docX, docY)
                ) {
                    directTextDragging = true
                    directTextDownDoc = Offset(docX, docY)
                    dragSnapshotText = latestTextFieldValue.text
                    dragSnapshotSelStart = latestTextFieldValue.selection.min
                    dragSnapshotSelEnd = latestTextFieldValue.selection.max
                    isDraggingSelectedText = true
                    dragGhostPosInSurface = Offset(ev.x, ev.y)
                    return
                }
                if (latestToolMode == InkToolMode.LASSO) {
                    // Dismiss the previous text selection even when this gesture is just a tap.
                    if (!textFieldValue.selection.collapsed) {
                        textFieldValue = textFieldValue.copy(selection = TextRange(textFieldValue.selection.end))
                    }
                    val selBounds = if (lassoSelectedIndices.isNotEmpty()) {
                        LassoSelectionHelper.computeSelectionBounds(latestStrokes, lassoSelectedIndices)
                    } else {
                        null
                    }
                    if (selBounds != null && selBounds.intersectsPoint(docX, docY, padding = 20f)) {
                        lassoDragging = true
                        lassoDragStart = Offset(docX, docY)
                        lassoDragDelta = Offset.Zero
                    } else {
                        lassoDragging = false
                        lassoDragDelta = Offset.Zero
                        lassoSelectedIndices = emptySet()
                        lassoPathPoints.clear()
                        lassoPathPoints.add(
                            InkPoint(
                                x = docX,
                                y = docY,
                                timestamp = ev.eventTime,
                                pressure = normalizePressure(ev.pressure)
                            )
                        )
                    }
                    return
                }

                if (latestToolMode == InkToolMode.MOVE) {
                    val group = latestOnFindStrokeGroup(docX, docY)
                    if (group.isEmpty()) {
                        selectedShapeIndices = emptySet()
                        val word = moveWordAt(ev, docX, docY) ?: return
                        directTextDragging = true
                        directTextDownDoc = Offset(docX, docY)
                        dragSnapshotText = latestTextFieldValue.text
                        dragSnapshotSelStart = word.first
                        dragSnapshotSelEnd = word.last + 1
                        textDropOffset = null
                        isDraggingSelectedText = true
                        dragGhostPosInSurface = Offset(ev.x, ev.y)
                        return
                    }
                    movingShape = ShapeTarget.from(group, latestStrokes)
                    draggingIndices = group
                    dragDelta = Offset.Zero
                    dragStartDocPos = Offset(docX, docY)
                    return
                }

                activeGestureIsErasing = latestToolMode == InkToolMode.ERASER || isHardwareEraser
                if (activeGestureIsErasing) {
                    val effectiveEraserRadiusPx = with(density) { latestEraserRadiusDp.dp.toPx() } / zoom.coerceAtLeast(0.01f)
                    latestOnBeginEraseTransaction()
                    eraserReticle = Offset(docX, docY)
                    eraseAtPoint(docX, docY, effectiveEraserRadiusPx)
                    return
                }

                if (latestToolMode == InkToolMode.SHAPE) {
                    shapeDrag = ShapeDrag(
                        activeNoteId, latestSelectedShape, docX, docY,
                        latestSelectedColor, latestActiveWidth, snapAngles,
                        showRuler, showProtractor, snapLength, density.density
                    )
                    shapeCurrent = Offset(docX, docY)
                    return
                }

                // Pen, Draw, Math, or Highlighter stroke start
                tidyThisStroke = when (latestToolMode) {
                    InkToolMode.DRAW -> autoShapes
                    InkToolMode.PEN -> autoShapes && ev.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS &&
                        !isOverTableCard(docX, docY)
                    else -> false
                }
                gestureAtDown = inkGestures && latestPenShortcuts && latestToolMode == InkToolMode.PEN &&
                    ev.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS
                strokeDownDocPos = Offset(docX, docY)
                strokeDownTimeMs = ev.eventTime
                strokeMaxTravelPx = 0f
                activePoints.clear()
                activePoints.add(
                    InkPoint(
                        x = docX,
                        y = docY,
                        timestamp = ev.eventTime,
                        pressure = normalizePressure(ev.pressure)
                    )
                )
            }

            MotionEvent.ACTION_MOVE -> {
                val rHandle = activeResizeHandle
                val rInit = resizeInitialBounds
                if (rHandle != null && rInit != null) {
                    val safeZoom = latestCanvasZoom.coerceAtLeast(0.25f)
                    resizePreviewBounds = ShapeResizeHelper.computeResizedBounds(
                        initial = rInit,
                        handle = rHandle,
                        dx = docX - resizeStartDoc.x,
                        dy = docY - resizeStartDoc.y,
                        minSpanPx = 16f / safeZoom
                    )
                    return
                }
                if (directTextDragging) {
                    dragGhostPosInSurface = Offset(ev.x, ev.y)
                    val layout = latestTextLayout
                    textDropOffset = if (layout != null) {
                        runCatching {
                            layout.getOffsetForPosition(
                                Offset(
                                    (docX - textPadStartPx).coerceAtLeast(0f),
                                    (docY - textOriginYPx).coerceIn(0f, layout.size.height.toFloat().coerceAtLeast(0f))
                                )
                            )
                        }.getOrNull()?.let { offset ->
                            if (latestToolMode == InkToolMode.MOVE) TextDragReorderHelper.wordDrop(dragSnapshotText, offset)
                            else offset
                        }
                    } else {
                        null
                    }
                    return
                }
                if (latestToolMode == InkToolMode.LASSO) {
                    if (lassoDragging) {
                        val delta = Offset(docX - lassoDragStart.x, docY - lassoDragStart.y)
                        lassoDragDelta = if (LassoInput.exceedsTap(delta.x, delta.y, zoom, density.density)) {
                            delta
                        } else Offset.Zero
                    } else {
                        for (h in 0 until ev.historySize) {
                            val (hx, hy) = CanvasZoomHelper.screenToDoc(
                                ev.getHistoricalX(0, h),
                                ev.getHistoricalY(0, h),
                                scrollX,
                                scrollY,
                                zoom
                            )
                            lassoPathPoints.add(
                                InkPoint(
                                    x = hx,
                                    y = hy,
                                    timestamp = ev.getHistoricalEventTime(h),
                                    pressure = normalizePressure(ev.getHistoricalPressure(0, h))
                                )
                            )
                        }
                        lassoPathPoints.add(
                            InkPoint(
                                x = docX,
                                y = docY,
                                timestamp = ev.eventTime,
                                pressure = normalizePressure(ev.pressure)
                            )
                        )
                    }
                    return
                }

                if (latestToolMode == InkToolMode.MOVE) {
                    if (draggingIndices.isNotEmpty()) {
                        val delta = Offset(docX - dragStartDocPos.x, docY - dragStartDocPos.y)
                        if (movingShape == null || dragDelta != Offset.Zero ||
                            delta.getDistance() * zoom >= 6f * density.density
                        ) dragDelta = delta
                    }
                    return
                }

                if (activeGestureIsErasing) {
                    val effectiveEraserRadiusPx = with(density) { latestEraserRadiusDp.dp.toPx() } / zoom.coerceAtLeast(0.01f)
                    for (h in 0 until ev.historySize) {
                        val (hx, hy) = CanvasZoomHelper.screenToDoc(
                            ev.getHistoricalX(0, h),
                            ev.getHistoricalY(0, h),
                            scrollX,
                            scrollY,
                            zoom
                        )
                        eraseAtPoint(hx, hy, effectiveEraserRadiusPx)
                    }
                    eraserReticle = Offset(docX, docY)
                    eraseAtPoint(docX, docY, effectiveEraserRadiusPx)
                    return
                }

                if (latestToolMode == InkToolMode.SHAPE) {
                    shapeCurrent = Offset(docX, docY)
                    return
                }

                // Append all 144Hz historical samples + current point
                for (h in 0 until ev.historySize) {
                    val (hx, hy) = CanvasZoomHelper.screenToDoc(
                        ev.getHistoricalX(0, h),
                        ev.getHistoricalY(0, h),
                        scrollX,
                        scrollY,
                        zoom
                    )
                    val d = hypot(hx - strokeDownDocPos.x, hy - strokeDownDocPos.y)
                    if (d > strokeMaxTravelPx) strokeMaxTravelPx = d
                    activePoints.add(
                        InkPoint(
                            x = hx,
                            y = hy,
                            timestamp = ev.getHistoricalEventTime(h),
                            pressure = normalizePressure(ev.getHistoricalPressure(0, h))
                        )
                    )
                }
                val dist = hypot(docX - strokeDownDocPos.x, docY - strokeDownDocPos.y)
                if (dist > strokeMaxTravelPx) strokeMaxTravelPx = dist
                activePoints.add(
                    InkPoint(
                        x = docX,
                        y = docY,
                        timestamp = ev.eventTime,
                        pressure = normalizePressure(ev.pressure)
                    )
                )
            }

            MotionEvent.ACTION_UP -> {
                if (isStylusOrEraserEvent(ev)) lastInkLiftMs = ev.eventTime
                predictedPoint = null
                val rHandle = activeResizeHandle
                val rPreview = resizePreviewBounds
                if (rHandle != null && rPreview != null) {
                    val targetIndices = activeResizableSelection()?.first ?: emptySet()
                    activeResizeHandle = null
                    resizeInitialBounds = null
                    resizePreviewBounds = null
                    if (targetIndices.isNotEmpty()) {
                        latestOnResizeStrokes(targetIndices, rPreview)
                    }
                    return
                }
                if (directTextDragging) {
                    val movedDist = hypot(docX - directTextDownDoc.x, docY - directTextDownDoc.y)
                    val snapText = dragSnapshotText
                    val snapS = dragSnapshotSelStart
                    val snapE = dragSnapshotSelEnd
                    val dropOff = textDropOffset
                    val layout = latestTextLayout
                    directTextDragging = false
                    isDraggingSelectedText = false
                    dragGhostPosInSurface = null
                    textDropOffset = null
                    if (movedDist >= 14f) {
                        val dropFreeform = shouldDetachTextDrop(
                            layout = layout,
                            docX = docX,
                            docY = docY,
                            textPadStartPx = textPadStartPx,
                            textOriginYPx = latestTextOriginYPx,
                            textContentHeightPx = textContentHeightPx
                        )
                        if (dropFreeform) {
                            val s = minOf(snapS, snapE).coerceIn(0, snapText.length)
                            val e = maxOf(snapS, snapE).coerceIn(0, snapText.length)
                            val detached = if (s < e) snapText.substring(s, e).trim() else ""
                            if (detached.isNotEmpty()) {
                                val (remaining, safeCursor) = removeTextRangeCleanly(snapText, s, e)
                                if (latestEditBodyIfCurrent(activeNoteId, snapText, remaining)) {
                                    textFieldValue = TextFieldValue(remaining, TextRange(safeCursor))
                                    lastEmittedBody = remaining
                                    latestOnDetachSelectedTextToBox(
                                        detached,
                                        docX.coerceAtLeast(24f),
                                        docY.coerceAtLeast(24f)
                                    )
                                    latestOnShowStatus("Placed selected text freely on page.")
                                }
                            }
                        } else if (dropOff != null) {
                            val moved = TextDragReorderHelper.moveSelectedRange(snapText, snapS, snapE, dropOff)
                            if (moved.text != snapText && latestEditBodyIfCurrent(activeNoteId, snapText, moved.text)) {
                                textFieldValue = TextFieldValue(
                                    moved.text,
                                    TextRange(moved.newSelectionEnd)
                                )
                                lastEmittedBody = moved.text
                                latestOnShowStatus("Moved selected text.")
                            }
                        }
                    } else if (movedDist < 14f) {
                        val layout = latestTextLayout
                        if (layout != null) {
                            runCatching {
                                val tapOff = layout.getOffsetForPosition(
                                    Offset(
                                        (docX - textPadStartPx).coerceAtLeast(0f),
                                        (docY - textOriginYPx).coerceIn(0f, layout.size.height.toFloat().coerceAtLeast(0f))
                                    )
                                ).coerceIn(0, latestTextFieldValue.text.length)
                                textFieldValue = latestTextFieldValue.copy(selection = TextRange(tapOff))
                            }
                        }
                    }
                    return
                }
                if (latestToolMode == InkToolMode.LASSO) {
                    if (lassoDragging) {
                        val group = lassoSelectedIndices
                        val delta = lassoDragDelta
                        lassoDragging = false
                        lassoDragDelta = Offset.Zero
                        if (group.isNotEmpty() && delta != Offset.Zero) {
                            latestOnMoveStrokes(group, delta.x, delta.y)
                        } else {
                            lassoSelectedIndices = emptySet()
                        }
                    } else {
                        val polygon = lassoPathPoints.toList()
                        lassoPathPoints.clear()
                        val start = polygon.firstOrNull() ?: return
                        if (polygon.size < 3 || polygon.none {
                                LassoInput.exceedsTap(it.x - start.x, it.y - start.y, zoom, density.density)
                            }) return
                        val selected = LassoSelectionHelper.findStrokesInLasso(latestStrokes, polygon)
                        lassoSelectedIndices = selected
                        if (selected.isNotEmpty()) {
                            val suffix = if (selected.size == 1) "" else "s"
                            latestOnShowStatus("Selected ${selected.size} stroke$suffix — drag to move or use action bar.")
                        } else if (polygon.size >= 3) {
                            var minX = Float.POSITIVE_INFINITY
                            var minY = Float.POSITIVE_INFINITY
                            var maxX = Float.NEGATIVE_INFINITY
                            var maxY = Float.NEGATIVE_INFINITY
                            for (pt in polygon) {
                                if (pt.x < minX) minX = pt.x
                                if (pt.y < minY) minY = pt.y
                                if (pt.x > maxX) maxX = pt.x
                                if (pt.y > maxY) maxY = pt.y
                            }
                            val lassoBounds = InkBounds(minX = minX, minY = minY, maxX = maxX, maxY = maxY)

                            // Check if lasso overlaps typed text
                            val layout = textLayoutResult
                            var selectedText = false
                            if (layout != null && layout.layoutInput.text.text == textFieldValue.text &&
                                textFieldValue.text.isNotEmpty() && textContentHeightPx > 0f &&
                                lassoBounds.maxY >= textOriginYPx && lassoBounds.minY <= textOriginYPx + textContentHeightPx
                            ) {
                                runCatching {
                                    val localTop = (lassoBounds.minY - textOriginYPx).coerceIn(0f, textContentHeightPx)
                                    val localBottom = (lassoBounds.maxY - textOriginYPx).coerceIn(0f, textContentHeightPx)
                                    val firstLine = layout.getLineForVerticalPosition(localTop)
                                    val lastLine = layout.getLineForVerticalPosition(localBottom)
                                    val text = textFieldValue.text
                                    val scanStart = layout.getLineStart(firstLine).coerceIn(0, text.length)
                                    val scanEnd = layout.getLineEnd(lastLine, visibleEnd = true).coerceIn(scanStart, text.length)
                                    var firstHit = -1
                                    var lastHit = -1
                                    for (i in scanStart until scanEnd) {
                                        if (text[i].isWhitespace()) continue
                                        val box = layout.getBoundingBox(i)
                                        val docCx = (box.left + box.right) * 0.5f + textPadStartPx
                                        val docCy = (box.top + box.bottom) * 0.5f + textOriginYPx
                                        if (LassoSelectionHelper.isPointInPolygon(docCx, docCy, polygon)) {
                                            if (firstHit == -1) firstHit = i
                                            lastHit = i
                                        }
                                    }
                                    if (firstHit != -1) {
                                        val s = if (firstHit > 0 && text[firstHit].isLowSurrogate()) firstHit - 1 else firstHit
                                        val e = if (lastHit < text.lastIndex && text[lastHit].isHighSurrogate()) lastHit + 2 else lastHit + 1
                                        if (s < e && text.substring(s, e).isNotBlank()) {
                                            textFieldValue = textFieldValue.copy(selection = TextRange(s, e))
                                            latestOnShowStatus("Lasso selected text — drag, nudge, or tap → Box.")
                                            selectedText = true
                                        }
                                    }
                                }
                            }
                            if (selectedText) return

                            // Check if lasso intersects any image card
                            val matchedImageId = imageCardBounds.entries.firstOrNull { (_, rect) ->
                                lassoBounds.maxX >= rect.left &&
                                    lassoBounds.minX <= rect.right &&
                                    lassoBounds.maxY >= rect.top &&
                                    lassoBounds.minY <= rect.bottom
                            }?.key
                            if (matchedImageId != null) {
                                selectedImageId = matchedImageId
                                latestOnShowStatus("Lasso selected image.")
                                return
                            }

                            if ((lassoBounds.maxX - lassoBounds.minX) >= 20f ||
                                (lassoBounds.maxY - lassoBounds.minY) >= 20f
                            ) {
                                latestOnShowStatus("No ink, text, or image inside lasso.")
                            }
                        }
                    }
                    return
                }

                if (latestToolMode == InkToolMode.MOVE) {
                    val group = draggingIndices
                    val delta = dragDelta
                    draggingIndices = emptySet()
                    dragDelta = Offset.Zero
                    val shape = movingShape
                    movingShape = null
                    if (shape != null && (!shape.matches(latestStrokes) ||
                            !onInkGestureCurrent(activeNoteId, shape.ink))) {
                        latestOnShowStatus("Ink changed. Tap the shape again.")
                    } else if (shape != null && delta == Offset.Zero &&
                        hypot(docX - dragStartDocPos.x, docY - dragStartDocPos.y) * zoom < 6f * density.density
                    ) {
                        selectedShapeIndices = setOf(shape.index)
                        latestOnShowStatus("Drag handles to resize, drag shape to move, or use the action bar.")
                    } else if (group.isNotEmpty() && hypot(delta.x, delta.y) >= 1f) {
                        if (shape != null) selectedShapeIndices = setOf(shape.index)
                        latestOnMoveStrokes(group, delta.x, delta.y)
                    }
                    return
                }

                if (activeGestureIsErasing) {
                    latestOnEndEraseTransaction()
                    eraserReticle = null
                    activeGestureIsErasing = false
                    doubleTapDetector.reset()
                    return
                }

                if (latestToolMode == InkToolMode.SHAPE) {
                    val result = shapeDrag?.resolve(activeNoteId, docX, docY, ev.eventTime)
                    shapeDrag = null
                    shapeCurrent = null
                    if (result != null) {
                        pendingSelectShapeStroke = result.stroke
                        latestOnStrokeCompleted(result.stroke)
                    }
                    return
                }

                val finishedPoints = activePoints.toList()
                activePoints.clear()
                if (finishedPoints.isEmpty()) return

                val isDrawMode = latestToolMode == InkToolMode.DRAW
                val finishedStroke = InkStroke(
                    colorArgb = latestSelectedColor,
                    strokeWidth = latestActiveWidth,
                    isHighlighter = latestToolMode == InkToolMode.HIGHLIGHTER,
                    points = finishedPoints,
                    isDrawing = isDrawMode
                )

                // A tap between phrases explicitly pins the next insertion point. Dots
                // and double taps within a phrase continue through the normal detector.
                if (latestToolMode == InkToolMode.PEN && latestOsHandwritingMode &&
                    ev.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS &&
                    ev.eventTime - strokeDownTimeMs in 0L..StylusDoubleTapDetector.DEFAULT_TAP_MAX_DURATION_MS &&
                    maxOf(strokeMaxTravelPx, hypot(docX - strokeDownDocPos.x, docY - strokeDownDocPos.y)) *
                        zoom < StylusDoubleTapDetector.DEFAULT_TAP_MAX_TRAVEL_PX &&
                    penTarget?.ink.isNullOrEmpty() && !isOverTableCard(docX, docY) &&
                    !latestHasHandwriting
                ) {
                    doubleTapDetector.reset()
                    pendingInsertOffset = null
                    penTarget = insertionAt(strokeDownDocPos)
                    return
                }

                // 1. Stylus double-tap converts handwriting to text (or solves equation in Math mode)
                when (
                    doubleTapDetector.evaluateStroke(
                        stroke = finishedStroke,
                        downX = strokeDownDocPos.x,
                        downY = strokeDownDocPos.y,
                        downTimeMs = strokeDownTimeMs,
                        upTimeMs = ev.eventTime,
                        maxTravelPx = strokeMaxTravelPx,
                        hasPendingHandwriting = latestHasHandwriting
                    )
                ) {
                    TapEvaluationOutcome.DOUBLE_TAP -> {
                        currentConversion()?.let {
                            latestOnAutoConvertHandwriting(it)
                            return
                        }
                        val targetOffset = pendingInsertOffset
                        pendingInsertOffset = null
                        val cluster = latestOnFindOcrClusterAt(strokeDownDocPos.x, strokeDownDocPos.y)
                        latestOnDoubleTapConvert(
                            targetOffset,
                            latestToolMode == InkToolMode.MATH,
                            cluster.ifEmpty { null }
                        )
                        return
                    }
                    TapEvaluationOutcome.FIRST_TAP -> {
                        val nearExistingInk = latestStrokes.any { existing ->
                            !existing.isHighlighter && !existing.isShape && !existing.isDrawing &&
                                (existing.boundingBox()?.intersectsPoint(
                                    strokeDownDocPos.x,
                                    strokeDownDocPos.y,
                                    padding = FIRST_TAP_NEAR_INK_PADDING_PX
                                ) == true)
                        }
                        if (!nearExistingInk && latestToolMode == InkToolMode.PEN && latestOsHandwritingMode &&
                            !isOverTableCard(docX, docY) && ev.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS
                        ) {
                            pendingInsertOffset = null
                            val old = penTarget
                            val tapped = insertionAt(strokeDownDocPos)
                            if (tapped != null) {
                                penTarget = PenInsertion(tapped.owner, tapped.body, tapped.offset,
                                    old?.takeIf { it.body == tapped.body && !it.inTable }?.ink.orEmpty())
                                if (currentConversion() != null) scheduleAutoConvertIfNeeded()
                            }
                        }
                        if (isDrawMode || nearExistingInk) {
                            latestOnStrokeCompleted(finishedStroke)
                            if (!isDrawMode) {
                                scheduleAutoConvertIfNeeded()
                            }
                        }
                        return
                    }
                    TapEvaluationOutcome.STROKE -> Unit
                }

                // 2. Dense Target-Gated Scribble-to-Erase (works across Pen, Draw, and Math modes;
                //    deletes touched handwriting, drawings, shapes, table cells, text boxes, and typed words!)
                if (latestPenShortcuts && (latestToolMode == InkToolMode.PEN || latestToolMode == InkToolMode.DRAW || latestToolMode == InkToolMode.MATH)) {
                    val strokeBox = finishedStroke.boundingBox()
                    val isOverTable = strokeBox != null && isOverTableCard(strokeBox.centerX, strokeBox.centerY)
                    if (gestureAtDown && inkGestures && latestToolMode == InkToolMode.PEN && !isOverTable) {
                        val proposal = PenInkGesture.propose(finishedStroke, latestStrokes)
                        if (proposal != null) {
                            doubleTapDetector.reset()
                            pendingGesture = proposal
                            return
                        }
                    }
                    val scribbleBounds = PenGestureDetector.detectScribble(finishedStroke, compactMode = isOverTable)
                    if (scribbleBounds != null) {
                        doubleTapDetector.reset()
                        val scx = scribbleBounds.centerX
                        val scy = scribbleBounds.centerY
                        val reviewMode = gestureAtDown && inkGestures && latestToolMode == InkToolMode.PEN && !isOverTable
                        val includeHighlighters = isOverTable || latestToolMode == InkToolMode.DRAW
                        val inkTargets = PenInkGesture.erasedInkTargets(
                            bounds = scribbleBounds,
                            ink = latestStrokes,
                            includeDrawingsAndShapes = true,
                            includeHighlighters = includeHighlighters,
                            review = reviewMode
                        )
                        if (inkTargets.isNotEmpty()) {
                            if (onInkGestureCurrent(activeNoteId, latestStrokes)) {
                                selectedShapeIndices = emptySet()
                                lassoSelectedIndices = emptySet()
                                onDeleteSelectedStrokes(inkTargets)
                                latestOnShowStatus("Erased scribbled ink.")
                            } else {
                                latestOnShowStatus("Ink changed. Repeat the gesture.")
                            }
                            if (isOverTable) latestOnScribbleClearTableCell(scx, scy, density.density)
                            return
                        }
                        if (latestOnScribbleClearTableCell(scx, scy, density.density)) return
                        val hitTextBox = latestAttachments
                            .filter { it.type == AttachmentType.TEXT_BOX.name }
                            .firstOrNull { att ->
                                textBoxBounds[att.id]?.contains(Offset(scx, scy)) == true
                            }
                        if (hitTextBox != null && hitTextBox.uriOrUrl.isNotBlank()) {
                            val boxRect = textBoxBounds[hitTextBox.id]
                            if (boxRect != null && boxRect.width > 16f && boxRect.height > 16f) {
                                val headerOffsetPx = with(density) { 32.dp.toPx() }
                                val contentTop = (boxRect.top + headerOffsetPx).coerceAtMost(boxRect.bottom - 1f)
                                val contentH = (boxRect.bottom - contentTop).coerceAtLeast(1f)
                                val updatedBoxText = TextFormattingHelper.eraseScribbledTextInBox(
                                    boxText = hitTextBox.uriOrUrl,
                                    normMinX = (scribbleBounds.minX - boxRect.left) / boxRect.width,
                                    normMaxX = (scribbleBounds.maxX - boxRect.left) / boxRect.width,
                                    normCenterY = (scy - contentTop) / contentH
                                )
                                if (updatedBoxText != null) {
                                    latestOnUpdateAttachment(hitTextBox.copy(uriOrUrl = updatedBoxText))
                                    latestOnShowStatus("Erased scribbled text.")
                                    return
                                }
                            }
                        }
                        val layout = textLayoutResult
                        val body = textFieldValue.text
                        val y = scy - latestTextOriginYPx
                        if (!isOverTable && layout != null && body.isNotEmpty() &&
                            layout.layoutInput.text.text == body && textContentHeightPx > 0f &&
                            scribbleBounds.maxY >= latestTextOriginYPx - 8f &&
                            scribbleBounds.minY <= latestTextOriginYPx + textContentHeightPx + 8f
                        ) {
                            val clampedY = y.coerceIn(0f, (textContentHeightPx - 1f).coerceAtLeast(0f))
                            val line = layout.getLineForVerticalPosition(clampedY)
                            val edited = TextFormattingHelper.eraseScribbledWord(
                                body, layout.getLineStart(line), layout.getLineEnd(line, visibleEnd = true),
                                scribbleBounds.minX - textPadStartPx, scribbleBounds.maxX - textPadStartPx
                            ) { index ->
                                val box = layout.getBoundingBox(index)
                                box.left to box.right
                            }
                            if (edited != null) {
                                if (latestEditBodyIfCurrent(activeNoteId, body, edited.text)) {
                                    textFieldValue = TextFieldValue(edited.text, TextRange(edited.cursor.coerceIn(0, edited.text.length)))
                                    lastEmittedBody = edited.text
                                    latestOnShowStatus("Erased scribbled text.")
                                }
                                return
                            }
                        }
                        // A scratch on empty space is ink, never a space or caret shortcut.
                        latestOnStrokeCompleted(finishedStroke)
                        scheduleAutoConvertIfNeeded()
                        return
                    }

                    // 3. Pen Shortcuts ONLY when drawn directly over actual typed characters on that line
                    //    (never on blank space to the right of short lines, and never mid-handwriting near ink!)
                    val layout = textLayoutResult
                    if (latestToolMode == InkToolMode.PEN && latestPenShortcuts && layout != null && textFieldValue.text.isNotEmpty() && textContentHeightPx > 0f) {
                        val localStartX = strokeDownDocPos.x - textPadStartPx
                        val localStartY = strokeDownDocPos.y - textOriginYPx
                        val isDirectlyOnTypedText = runCatching {
                            if (localStartY < -8f || localStartY > textContentHeightPx + 12f) {
                                false
                            } else {
                                val line = layout.getLineForVerticalPosition(
                                    localStartY.coerceIn(0f, textContentHeightPx)
                                )
                                val lineLeft = layout.getLineLeft(line)
                                val lineRight = layout.getLineRight(line)
                                val lineTop = layout.getLineTop(line)
                                val lineBottom = layout.getLineBottom(line)
                                (lineRight - lineLeft) > 4f &&
                                    localStartX in (lineLeft - 6f)..(lineRight + 16f) &&
                                    localStartY in (lineTop - 10f)..(lineBottom + 10f)
                            }
                        }.getOrDefault(false)

                        val nearExistingInk = latestStrokes.any { existing ->
                            !existing.isHighlighter && !existing.isShape &&
                                (existing.boundingBox()?.intersectsPoint(
                                    strokeDownDocPos.x,
                                    strokeDownDocPos.y,
                                    padding = 96f
                                ) == true)
                        }

                        if (isDirectlyOnTypedText && !nearExistingInk) {
                            when (val gesture = PenGestureDetector.detectPenShortcutOverText(finishedPoints)) {
                                is PenGesture.InsertSpace -> {
                                    runCatching {
                                        val off = layout.getOffsetForPosition(
                                            Offset(
                                                (gesture.x - textPadStartPx).coerceAtLeast(0f),
                                                (gesture.y - textOriginYPx).coerceIn(0f, layout.size.height.toFloat())
                                            )
                                        )
                                        applyTextEdit(
                                            TextFormattingHelper.insertSpaceAt(textFieldValue.text, off),
                                            "Inserted space."
                                        )
                                    }
                                    return
                                }
                                is PenGesture.InsertNewLine -> {
                                    runCatching {
                                        val off = layout.getOffsetForPosition(
                                            Offset(
                                                (gesture.x - textPadStartPx).coerceAtLeast(0f),
                                                (gesture.y - textOriginYPx).coerceIn(0f, layout.size.height.toFloat())
                                            )
                                        )
                                        applyTextEdit(
                                            TextFormattingHelper.insertNewLineAt(textFieldValue.text, off),
                                            "Inserted new line."
                                        )
                                    }
                                    return
                                }
                                is PenGesture.InsertCaret -> {
                                    runCatching {
                                        val off = layout.getOffsetForPosition(
                                            Offset(
                                                (gesture.x - textPadStartPx).coerceAtLeast(0f),
                                                (gesture.y - textOriginYPx).coerceIn(0f, layout.size.height.toFloat())
                                            )
                                        )
                                        penTarget = null
                                        pendingInsertOffset = off
                                        textFieldValue = textFieldValue.copy(selection = TextRange(off))
                                        latestOnShowStatus("Insert point set — write words & double-tap to insert here.")
                                    }
                                    return
                                }
                                is PenGesture.ScribbleErase, PenGesture.None -> Unit
                            }
                        }
                    }
                }

                // 4. Commit stroke (Draw mode saves freehand sketches with isDrawing=true, excluded from OCR;
                //    Pen & Math modes ignore orphan accidental tap dots)
                val isOrphanTapDot = !isDrawMode && latestToolMode != InkToolMode.HIGHLIGHTER && strokeMaxTravelPx < 6f && latestStrokes.none { existing ->
                    !existing.isHighlighter && !existing.isShape && !existing.isDrawing &&
                        (existing.boundingBox()?.intersectsPoint(
                            strokeDownDocPos.x,
                            strokeDownDocPos.y,
                            padding = 72f
                        ) == true)
                }
                if (!isOrphanTapDot) {
                    val committed = when {
                        isDrawMode && tidyThisStroke -> FreehandShape.tidy(finishedStroke, zoom)
                        latestToolMode == InkToolMode.PEN && tidyThisStroke ->
                            PenShape.recognize(finishedStroke, density.density, zoom)
                        else -> finishedStroke
                    }
                    if (committed.isShape) {
                        pendingSelectShapeStroke = committed
                    }
                    latestOnStrokeCompleted(committed)
                    if (!committed.isShape) scheduleAutoConvertIfNeeded()
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                autoConvertJob?.cancel()
                autoConvertJob = null
                doubleTapDetector.reset()
                activePoints.clear()
                predictedPoint = null
                shapeDrag = null
                shapeCurrent = null
                eraserReticle = null
                movingShape = null
                activeResizeHandle = null
                resizeInitialBounds = null
                resizePreviewBounds = null
                draggingIndices = emptySet()
                dragDelta = Offset.Zero
                lassoPathPoints.clear()
                lassoDragging = false
                lassoDragDelta = Offset.Zero
                if (activeGestureIsErasing) {
                    latestOnEndEraseTransaction()
                }
                activeGestureIsErasing = false
                directTextDragging = false
                isDraggingSelectedText = false
                dragGhostPosInSurface = null
                textDropOffset = null
            }
        }
    }

    deleteShape?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteShape = null },
            title = { Text("Delete shape?") },
            text = { Text("Only the tapped shape will be removed. Undo restores it.") },
            confirmButton = {
                TextButton(onClick = {
                    deleteShape = null
                    if (target.matches(latestStrokes) && onInkGestureCurrent(activeNoteId, target.ink)) {
                        onDeleteSelectedStrokes(setOf(target.index))
                    } else {
                        latestOnShowStatus("Ink changed. Tap the shape again.")
                    }
                }) { Text("Delete shape", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteShape = null }) { Text("Cancel") }
            }
        )
    }

    pendingGesture?.let { proposal ->
        fun resolve(keep: Boolean) {
            pendingGesture = null
            if (!proposal.stillMatches(latestStrokes) || !onInkGestureCurrent(activeNoteId, proposal.ink)) {
                latestOnShowStatus("Ink changed. Repeat the gesture.")
                return
            }
            if (keep) {
                latestOnStrokeCompleted(proposal.original)
            } else if (proposal.erase) {
                onDeleteSelectedStrokes(proposal.indices)
            } else {
                toolMode = InkToolMode.LASSO
                lassoSelectedIndices = proposal.indices
            }
        }
        AlertDialog(
            onDismissRequest = { pendingGesture = null },
            title = { Text(if (proposal.erase) "Erase scratched ink?" else "Select circled ink?") },
            text = {
                val count = proposal.indices.size
                val targets = if (count == 1) "1 stroke" else "$count strokes"
                Text(if (proposal.erase) "Remove $targets in full. Undo restores them together."
                    else "Switch to Lasso with $targets selected.")
            },
            confirmButton = {
                TextButton(onClick = { resolve(false) }) { Text(if (proposal.erase) "Erase" else "Select") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { pendingGesture = null }) { Text("Cancel") }
                    TextButton(onClick = { resolve(true) }) { Text("Keep mark") }
                }
            }
        )
    }

    if (showShortcutsDialog) {
        PenShortcutsHelpDialog(onDismiss = { showShortcutsDialog = false })
    }

    if (showLassoMoveToPageDialog && computedPageCount > 1 && lassoSelectedIndices.isNotEmpty()) {
        val selBounds = LassoSelectionHelper.computeSelectionBounds(latestStrokes, lassoSelectedIndices)
        val currentY = selBounds?.minY ?: 0f
        val selHeightPx = selBounds?.height ?: 120f
        val lassoPageIdx = PageTransferHelper.computePageIndex(currentY, pageStridePx, computedPageCount)
        MoveToPagePickerDialog(
            currentPageIndex = lassoPageIdx,
            pageCount = computedPageCount,
            itemTitle = "Selection",
            onDismiss = { showLassoMoveToPageDialog = false },
            onSelectPage = { targetPageIndex ->
                showLassoMoveToPageDialog = false
                val targets = lassoSelectedIndices
                if (targets.isNotEmpty()) {
                    val bottomMarginPx = with(density) { (PAGE_GAP_DP + 16.dp).toPx() }
                    val newY = PageTransferHelper.computeTargetPageY(
                        currentY = currentY,
                        targetPageIndex = targetPageIndex,
                        pageStridePx = pageStridePx,
                        itemHeightPx = selHeightPx,
                        bottomMarginPx = bottomMarginPx
                    )
                    val deltaY = newY - currentY
                    lassoSelectedIndices = emptySet()
                    if (abs(deltaY) >= 0.5f) {
                        latestOnMoveStrokes(targets, 0f, deltaY)
                    }
                    coroutineScope.launch {
                        pageScrollState.animateScrollTo((targetPageIndex * pageStridePx * latestCanvasZoom).roundToInt())
                    }
                    latestOnShowStatus("Moved to Page ${targetPageIndex + 1}")
                }
            }
        )
    }

    croppingAttachment?.let { target ->
        ImageCropDialog(
            attachment = target,
            onDismiss = { croppingAttachment = null },
            onApplyCrop = { cropRect ->
                croppingAttachment = null
                onCropAttachment(target, cropRect)
            }
        )
    }

    val toolbarPrimaryBg = if (eInkMode) {
        MaterialTheme.colorScheme.surfaceVariant
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    }
    val toolbarSecondaryBg = if (eInkMode) {
        MaterialTheme.colorScheme.surfaceVariant
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    }
    val toolbarDividerThickness = if (eInkMode) 1.dp else 0.5.dp
    val chipColors = if (eInkMode) {
        FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surface,
            labelColor = MaterialTheme.colorScheme.onSurface,
            iconColor = MaterialTheme.colorScheme.onSurface,
            selectedContainerColor = MaterialTheme.colorScheme.onSurface,
            selectedLabelColor = MaterialTheme.colorScheme.surface,
            selectedLeadingIconColor = MaterialTheme.colorScheme.surface
        )
    } else {
        FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
        )
    }
    val displayedPalette = if (toolMode == InkToolMode.HIGHLIGHTER) {
        CanvasZoomHelper.HIGHLIGHTER_PALETTE
    } else {
        inkPalette
    }

    @Composable
    fun TidyDrawingChip() {
        val pen = toolMode == InkToolMode.PEN
        if (!pen && toolMode != InkToolMode.DRAW) return
        val enabled = autoShapes
        FilterChip(
            selected = enabled,
            onClick = {
                autoShapes = !autoShapes
                shapePrefs.edit().putBoolean("auto_shapes", autoShapes).apply()
            },
            label = { Text(if (enabled) "Auto shapes: On" else "Auto shapes: Off") },
            modifier = Modifier.sizeIn(minHeight = 48.dp),
            colors = chipColors
        )
    }

    @Composable
    fun AngleSnapChip() {
        if (!ShapeDrag.supportsSnap(selectedShape)) return
        FilterChip(
            selected = showRuler,
            onClick = { showRuler = !showRuler },
            label = { Text("Ruler") },
            modifier = Modifier.sizeIn(minHeight = 48.dp),
            colors = chipColors
        )
        if (showRuler) {
            FilterChip(
                selected = snapLength,
                onClick = { snapLength = !snapLength },
                label = { Text("Snap 10 dp") },
                modifier = Modifier.sizeIn(minHeight = 48.dp),
                colors = chipColors
            )
        }
        FilterChip(
            selected = showProtractor,
            onClick = { showProtractor = !showProtractor },
            label = { Text("Protractor") },
            modifier = Modifier.sizeIn(minHeight = 48.dp),
            colors = chipColors
        )
        FilterChip(
            selected = snapAngles,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                snapAngles = !snapAngles
            },
            label = { Text("Snap 15°") },
            modifier = Modifier.sizeIn(minHeight = 48.dp),
            colors = chipColors
        )
    }

    val minTouchTarget = WorkspaceErgonomicsPolicy.MIN_TOUCH_TARGET_DP.dp

    @Composable
    fun PenShortcutControls() {
        FilterChip(
            selected = penShortcutsEnabled,
            onClick = {
                penShortcutsEnabled = !penShortcutsEnabled
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                latestOnShowStatus(
                    if (penShortcutsEnabled) "Pen shortcuts on. Scratch to erase."
                    else "Pen shortcuts off. Scratch to erase is disabled."
                )
            },
            label = { Text(ToolbarInteraction.shortcutsLabel(penShortcutsEnabled)) },
            colors = chipColors
        )
        IconButton(
            onClick = { showShortcutsDialog = true },
            modifier = Modifier.size(minTouchTarget)
        ) {
            Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = "Pen shortcuts guide", modifier = Modifier.size(20.dp))
        }
        if (toolMode == InkToolMode.PEN) {
            FilterChip(
                selected = penShortcutsEnabled && inkGestures,
                enabled = penShortcutsEnabled,
                onClick = {
                    inkGestures = !inkGestures
                    if (inkGestures) latestOnShowStatus("Circle ink to select or scratch across ink to erase. Review before applying.")
                },
                label = { Text("Ink gestures") },
                colors = chipColors
            )
        }
    }

    @Composable
    fun TypingChip() {
        FilterChip(
            selected = typing,
            onClick = {
                if (toolMode != InkToolMode.PEN) {
                    toolMode = InkToolMode.PEN
                    selectedColor = lastPenColor
                }
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                canvasInput.value = canvasInput.value.toggleTyping()
            },
            label = { Text(if (typing) "Done typing" else "Type") },
            leadingIcon = { Icon(Icons.Default.Keyboard, contentDescription = null) },
            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
            colors = chipColors
        )
    }

    fun selectPaletteColor(argb: Long) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        canvasInput.value = CanvasInputMode.WRITING
        if (toolMode == InkToolMode.HIGHLIGHTER) {
            selectedColor = argb
            lastHighlighterColor = argb
        } else if (argb == HIGHLIGHTER_YELLOW) {
            selectedColor = argb
            lastHighlighterColor = argb
            toolMode = InkToolMode.HIGHLIGHTER
        } else {
            selectedColor = argb
            lastPenColor = argb
            if (toolMode != InkToolMode.SHAPE &&
                toolMode != InkToolMode.DRAW &&
                toolMode != InkToolMode.MATH
            ) {
                toolMode = InkToolMode.PEN
            }
        }
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)),
        tonalElevation = if (eInkMode) 0.dp else 1.dp,
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Single Slim Floating Icon-First Canvas Dock (Flexcil / Goodnotes style — maximizes writing space)
            @Composable
            fun SlimToolIcon(
                selected: Boolean,
                onClick: () -> Unit,
                contentDescription: String,
                icon: androidx.compose.ui.graphics.vector.ImageVector
            ) {
                Box(
                    modifier = Modifier
                        .size(minTouchTarget)
                        .padding(3.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            when {
                                selected && eInkMode -> MaterialTheme.colorScheme.onSurface
                                selected -> MaterialTheme.colorScheme.primaryContainer
                                else -> Color.Transparent
                            }
                        )
                        .clickable(onClick = onClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = contentDescription,
                        tint = when {
                            selected && eInkMode -> MaterialTheme.colorScheme.surface
                            selected -> MaterialTheme.colorScheme.onPrimaryContainer
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(toolbarPrimaryBg)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                val isCompactToolbar = maxWidth < 860.dp
                Surface(
                    shape = RoundedCornerShape(WorkspaceErgonomicsPolicy.FLOATING_DOCK_CORNER_DP.dp),
                    color = if (eInkMode) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    tonalElevation = if (eInkMode) 0.dp else 3.dp,
                    shadowElevation = if (eInkMode) 0.dp else 4.dp,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (eInkMode) {
                            MaterialTheme.colorScheme.outline
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .horizontalScroll(rememberScrollState(), flingBehavior = ToolbarInteraction),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                        // Type mode toggle
                        SlimToolIcon(
                            selected = typing,
                            onClick = {
                                if (toolMode != InkToolMode.PEN) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    toolMode = InkToolMode.PEN
                                    selectedColor = lastPenColor
                                }
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                canvasInput.value = canvasInput.value.toggleTyping()
                            },
                            contentDescription = if (typing) "Done typing" else "Type",
                            icon = Icons.Default.Keyboard
                        )

                        // Active Color/Stroke Dot Button + anchored DropdownMenu Popover Picker
                        Box(contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .size(minTouchTarget)
                                    .clip(CircleShape)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showMinimalColorStrip = !showMinimalColorStrip
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color(selectedColor))
                                        .border(
                                            width = if (showMinimalColorStrip) 2.5.dp else 1.5.dp,
                                            color = if (showMinimalColorStrip) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outline
                                            },
                                            shape = CircleShape
                                        )
                                )
                            }

                            DropdownMenu(
                                expanded = showMinimalColorStrip,
                                onDismissRequest = { showMinimalColorStrip = false }
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        displayedPalette.forEach { argb ->
                                            val selected = toolMode != InkToolMode.ERASER &&
                                                toolMode != InkToolMode.MOVE &&
                                                toolMode != InkToolMode.LASSO &&
                                                selectedColor == argb
                                            Box(
                                                modifier = Modifier
                                                    .size(minTouchTarget)
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        selectPaletteColor(argb)
                                                        showMinimalColorStrip = false
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(26.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(argb))
                                                        .border(
                                                            width = if (selected) 2.5.dp else 1.dp,
                                                            color = if (selected) MaterialTheme.colorScheme.primary else Color.Gray,
                                                            shape = CircleShape
                                                        )
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        IconButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                if (toolMode == InkToolMode.HIGHLIGHTER) {
                                                    highlighterWidth = (highlighterWidth - 4f).coerceAtLeast(HIGHLIGHTER_MIN_WIDTH)
                                                } else {
                                                    penWidth = (penWidth - 2f).coerceAtLeast(PEN_MIN_WIDTH)
                                                }
                                            },
                                            modifier = Modifier.size(minTouchTarget)
                                        ) {
                                            Icon(
                                                Icons.Default.Remove,
                                                contentDescription = "Decrease ink size",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(((activeWidth / 2f).coerceIn(4f, 16f)).dp)
                                                .clip(CircleShape)
                                                .background(Color(selectedColor))
                                                .border(0.5.dp, Color.Gray.copy(alpha = 0.5f), CircleShape)
                                        )
                                        Text(
                                            text = "${activeWidth.roundToInt()} px",
                                            style = MaterialTheme.typography.labelMedium,
                                            modifier = Modifier.padding(horizontal = 4.dp)
                                        )
                                        IconButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                if (toolMode == InkToolMode.HIGHLIGHTER) {
                                                    highlighterWidth = (highlighterWidth + 4f).coerceAtMost(HIGHLIGHTER_MAX_WIDTH)
                                                } else {
                                                    penWidth = (penWidth + 2f).coerceAtMost(PEN_MAX_WIDTH)
                                                }
                                            },
                                            modifier = Modifier.size(minTouchTarget)
                                        ) {
                                            Icon(
                                                Icons.Default.Add,
                                                contentDescription = "Increase ink size",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Primary Core Tools (single slim row)
                        SlimToolIcon(
                            selected = !typing && toolMode == InkToolMode.PEN,
                            onClick = {
                                canvasInput.value = CanvasInputMode.WRITING
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                toolMode = InkToolMode.PEN
                                selectedColor = lastPenColor
                            },
                            contentDescription = "Pen",
                            icon = Icons.Default.Edit
                        )
                        SlimToolIcon(
                            selected = toolMode == InkToolMode.DRAW,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                toolMode = InkToolMode.DRAW
                                selectedColor = lastPenColor
                            },
                            contentDescription = "Draw",
                            icon = Icons.Default.Gesture
                        )
                        SlimToolIcon(
                            selected = toolMode == InkToolMode.HIGHLIGHTER,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                toolMode = InkToolMode.HIGHLIGHTER
                                selectedColor = lastHighlighterColor
                            },
                            contentDescription = "Highlight",
                            icon = Icons.Default.Brush
                        )
                        Box {
                            SlimToolIcon(
                                selected = toolMode == InkToolMode.ERASER,
                                onClick = {
                                    if (toolMode == InkToolMode.ERASER) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showEraserOptions = true
                                    } else {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        toolMode = InkToolMode.ERASER
                                        latestOnShowStatus("Eraser active. Tap eraser again for mode and size.")
                                    }
                                },
                                contentDescription = "Eraser",
                                icon = Icons.Default.CleaningServices
                            )
                            DropdownMenu(
                                expanded = showEraserOptions,
                                onDismissRequest = { showEraserOptions = false }
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("Eraser mode", style = MaterialTheme.typography.labelLarge)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        FilterChip(selected = partialEraser, onClick = { partialEraser = true },
                                            label = { Text("Partial ink") })
                                        FilterChip(selected = !partialEraser, onClick = { partialEraser = false },
                                            label = { Text("Whole stroke") })
                                    }
                                    Text("Size", style = MaterialTheme.typography.labelLarge)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(8f to "Small", 18f to "Medium", 32f to "Large").forEach { (radius, name) ->
                                            FilterChip(selected = eraserRadiusDp == radius,
                                                onClick = { eraserRadiusDp = radius }, label = { Text(name) })
                                        }
                                    }
                                    Text("Shapes erase as complete objects.", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }

                        // Shapes button + anchored popover (never expands a 2nd toolbar row)
                        Box {
                            SlimToolIcon(
                                selected = toolMode == InkToolMode.SHAPE,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    toolMode = InkToolMode.SHAPE
                                    selectedColor = lastPenColor
                                    showShapePopover = true
                                },
                                contentDescription = "Shapes",
                                icon = Icons.Default.Category
                            )
                            DropdownMenu(
                                expanded = showShapePopover,
                                onDismissRequest = { showShapePopover = false }
                            ) {
                                Column(
                                    modifier = Modifier
                                        .widthIn(min = 240.dp, max = 320.dp)
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("Insert Shape", style = MaterialTheme.typography.labelLarge)
                                    ShapePicker(selectedShape) {
                                        selectedShape = it
                                        showShapePopover = false
                                    }
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState(), flingBehavior = ToolbarInteraction),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        AngleSnapChip()
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        FilterChip(
                                            selected = autoShapes,
                                            onClick = {
                                                autoShapes = !autoShapes
                                                shapePrefs.edit().putBoolean("auto_shapes", autoShapes).apply()
                                            },
                                            label = { Text(if (autoShapes) "Auto shapes: On" else "Auto shapes: Off") },
                                            modifier = Modifier.sizeIn(minWidth = minTouchTarget, minHeight = minTouchTarget),
                                            colors = chipColors
                                        )
                                    }
                                }
                            }
                        }

                        SlimToolIcon(
                            selected = toolMode == InkToolMode.MOVE,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                toolMode = InkToolMode.MOVE
                                latestOnShowStatus("Tap a shape to resize. Drag images, text boxes, shapes, or words.")
                            },
                            contentDescription = "Move and resize",
                            icon = Icons.Default.OpenWith
                        )
                        SlimToolIcon(
                            selected = toolMode == InkToolMode.LASSO,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                toolMode = InkToolMode.LASSO
                            },
                            contentDescription = "Lasso",
                            icon = Icons.Default.SelectAll
                        )
                        SlimToolIcon(
                            selected = toolMode == InkToolMode.MATH,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                toolMode = InkToolMode.MATH
                                selectedColor = lastPenColor
                            },
                            contentDescription = "Math",
                            icon = Icons.Default.Calculate
                        )

                        // Insert & Text Formatting popover
                        Box {
                            SlimToolIcon(
                                selected = showInsertFormatPopover,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showInsertFormatPopover = !showInsertFormatPopover
                                },
                                contentDescription = "Insert objects and format text",
                                icon = Icons.Default.Add
                            )
                            DropdownMenu(
                                expanded = showInsertFormatPopover,
                                onDismissRequest = { showInsertFormatPopover = false }
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        AssistChip(
                                            onClick = {
                                                showInsertFormatPopover = false
                                                addVisibleTextBox()
                                            },
                                            label = { Text("+ Text Box", style = MaterialTheme.typography.labelMedium) },
                                            leadingIcon = { Icon(Icons.Default.TextFields, null, modifier = Modifier.size(16.dp)) }
                                        )
                                        AssistChip(
                                            onClick = {
                                                showInsertFormatPopover = false
                                                addVisibleTable()
                                            },
                                            label = { Text("+ Table", style = MaterialTheme.typography.labelMedium) },
                                            leadingIcon = { Icon(Icons.Default.GridOn, null, modifier = Modifier.size(16.dp)) }
                                        )
                                        AssistChip(
                                            onClick = {
                                                showInsertFormatPopover = false
                                                calculatorNoteId = activeNoteId
                                            },
                                            enabled = activeNoteId != null,
                                            label = { Text("Calculator", style = MaterialTheme.typography.labelMedium) }
                                        )
                                    }
                                    HorizontalDivider()
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(
                                            onClick = {
                                                applyTextEdit(TextFormattingHelper.outdentLines(textFieldValue.text, textFieldValue.selection.start, textFieldValue.selection.end))
                                            },
                                            modifier = Modifier.size(minTouchTarget)
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.FormatIndentDecrease, contentDescription = "Outdent", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            onClick = {
                                                applyTextEdit(TextFormattingHelper.indentLines(textFieldValue.text, textFieldValue.selection.start, textFieldValue.selection.end))
                                            },
                                            modifier = Modifier.size(minTouchTarget)
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.FormatIndentIncrease, contentDescription = "Indent", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            onClick = {
                                                applyTextEdit(TextFormattingHelper.toggleBulletList(textFieldValue.text, textFieldValue.selection.start, textFieldValue.selection.end))
                                            },
                                            modifier = Modifier.size(minTouchTarget)
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = "Bullet list", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            onClick = {
                                                applyTextEdit(TextFormattingHelper.toggleNumberedList(textFieldValue.text, textFieldValue.selection.start, textFieldValue.selection.end))
                                            },
                                            modifier = Modifier.size(minTouchTarget)
                                        ) {
                                            Icon(Icons.Default.FormatListNumbered, contentDescription = "Numbered list", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            onClick = {
                                                applyTextEdit(TextFormattingHelper.toggleChecklist(textFieldValue.text, textFieldValue.selection.start, textFieldValue.selection.end))
                                            },
                                            modifier = Modifier.size(minTouchTarget)
                                        ) {
                                            Icon(Icons.Default.CheckBox, contentDescription = "Checklist", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }

                        if (!minimalistMode) {
                            FilterChip(
                                selected = osHandwritingMode,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleOsHandwritingMode()
                                },
                                label = {
                                    Text(
                                        text = if (isCompactToolbar) {
                                            if (osHandwritingMode) "Text" else "Ink"
                                        } else {
                                            StylusHandwritingRoutingPolicy.dockModeLabel(osHandwritingMode)
                                        },
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (osHandwritingMode) Icons.Default.TextFields else Icons.Default.Gesture,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                colors = chipColors,
                                modifier = Modifier.sizeIn(minWidth = minTouchTarget, minHeight = minTouchTarget)
                            )
                        }

                        // Stylus & Ink Options popover
                        Box {
                            SlimToolIcon(
                                selected = showStylusOptionsPopover,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showStylusOptionsPopover = !showStylusOptionsPopover
                                },
                                contentDescription = "Stylus and ink options",
                                icon = Icons.Default.Settings
                            )
                            DropdownMenu(
                                expanded = showStylusOptionsPopover,
                                onDismissRequest = { showStylusOptionsPopover = false }
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        FilterChip(
                                            selected = osHandwritingMode,
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onToggleOsHandwritingMode()
                                            },
                                            label = { Text(StylusHandwritingRoutingPolicy.dockModeLabel(osHandwritingMode)) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = if (osHandwritingMode) Icons.Default.TextFields else Icons.Default.Gesture,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            colors = chipColors,
                                            modifier = Modifier.sizeIn(minWidth = minTouchTarget, minHeight = minTouchTarget)
                                        )
                                        FilterChip(
                                            selected = stylusOnlyPalmRejection,
                                            onClick = onTogglePalmRejection,
                                            label = { Text(if (stylusOnlyPalmRejection) "Pen only" else "Draw with Touch") },
                                            colors = chipColors,
                                            modifier = Modifier.sizeIn(minHeight = minTouchTarget)
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        TidyDrawingChip()
                                        PenShortcutControls()
                                    }
                                    if (strokes.isNotEmpty()) {
                                        HorizontalDivider()
                                        TextButton(
                                            onClick = {
                                                showStylusOptionsPopover = false
                                                confirmClear = true
                                            }
                                        ) {
                                            Icon(Icons.Default.DeleteSweep, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Clear all ink", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                        }

                        Box(
                            modifier = Modifier
                                .padding(horizontal = 2.dp)
                                .width(1.dp)
                                .height(22.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant)
                        )
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onUndo()
                            },
                            enabled = canUndo,
                            modifier = Modifier.size(minTouchTarget)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo ink", modifier = Modifier.size(20.dp))
                        }
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onRedo()
                            },
                            enabled = canRedo,
                            modifier = Modifier.size(minTouchTarget)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo ink", modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            HorizontalDivider(thickness = toolbarDividerThickness)

            // Unified Infinitely Scrollable Paper Surface wrapped in native StylusInterceptFrameLayout
            val outerPaperBg = when {
                eInkMode -> Color(eInkTone.paperBg)
                effectiveDarkCanvas -> Color(0xFF1A1A1E)
                else -> Color(0xFFFCFBF8)
            }
            var isDragHovering by remember { mutableStateOf(false) }
            val canvasDragAndDropTarget = remember {
                object : DragAndDropTarget {
                    override fun onStarted(event: DragAndDropEvent) {
                        isDragHovering = true
                    }

                    override fun onEntered(event: DragAndDropEvent) {
                        isDragHovering = true
                    }

                    override fun onExited(event: DragAndDropEvent) {
                        isDragHovering = false
                    }

                    override fun onEnded(event: DragAndDropEvent) {
                        isDragHovering = false
                    }

                    override fun onDrop(event: DragAndDropEvent): Boolean {
                        isDragHovering = false
                        val dragEvent = event.toAndroidDragEvent()
                        val clipData = dragEvent.clipData ?: return false
                        if (clipData.itemCount <= 0) return false
                        val desc = dragEvent.clipDescription ?: clipData.description
                        val mimeTypes = if (desc != null) {
                            (0 until desc.mimeTypeCount).mapNotNull { idx -> desc.getMimeType(idx) }
                        } else {
                            emptyList()
                        }
                        val item = clipData.getItemAt(0)
                        val uri = item.uri
                        val text = item.text?.toString()?.trim()
                        return when (
                            DragAndDropPayloadPolicy.classifyDrop(
                                mimeTypes = mimeTypes,
                                hasText = !text.isNullOrEmpty(),
                                hasUri = uri != null
                            )
                        ) {
                            DropAction.IMPORT_PDF -> uri?.let { latestOnDropPdfUri(it.toString()); true } ?: false
                            DropAction.INSERT_IMAGE -> uri?.let { latestOnDropImageUri(it.toString()); true } ?: false
                            DropAction.INSERT_TEXT -> if (!text.isNullOrEmpty()) {
                                latestOnDropText(text)
                                true
                            } else {
                                false
                            }
                            DropAction.IGNORE -> false
                        }
                    }
                }
            }
            if (StylusHandwritingRoutingPolicy.shouldShowOsHandwritingSettingsHint(
                    osHandwritingMode = osHandwritingMode,
                    isOsHandwritingAvailable = osHandwritingAvailable
                ) && !dismissedOsHandwritingHint
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "OS handwriting is off in Android Settings — using built-in pen ink.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        TextButton(
                            onClick = onOpenStylusSettings,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("Enable in Settings", style = MaterialTheme.typography.labelMedium)
                        }
                        IconButton(
                            onClick = { dismissedOsHandwritingHint = true },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss handwriting settings hint",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(outerPaperBg)
                    .then(
                        if (isDragHovering) {
                            Modifier.border(3.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            Modifier
                        }
                    )
                    .dragAndDropTarget(
                        shouldStartDragAndDrop = { event ->
                            val desc = event.toAndroidDragEvent().clipDescription
                            val mimeTypes = if (desc != null) {
                                (0 until desc.mimeTypeCount).mapNotNull { idx -> desc.getMimeType(idx) }
                            } else {
                                emptyList()
                            }
                            DragAndDropPayloadPolicy.classifyDrop(
                                mimeTypes = mimeTypes,
                                hasText = mimeTypes.any { it.startsWith("text/") },
                                hasUri = true
                            ) != DropAction.IGNORE
                        },
                        target = canvasDragAndDropTarget
                    )
                    .onGloballyPositioned { outerSurfaceCoords = it }
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        val container = StylusInterceptFrameLayout(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                        val childCompose = ComposeView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            // isAutoHandwritingEnabled = false is applied dynamically when drawing vector ink
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                isAutoHandwritingEnabled = StylusHandwritingRoutingPolicy.shouldEnableAutoHandwritingOnCanvas(
                                    osHandwritingMode = latestOsHandwritingMode,
                                    isPenTool = latestToolMode == InkToolMode.PEN,
                                    isOsHandwritingAvailable = latestOsHandwritingAvailable
                                )
                            }
                            setParentCompositionContext(parentComposition)
                            setContent {
                                val keyboard = LocalSoftwareKeyboardController.current
                                val focus = LocalFocusManager.current
                                val editing = latestInputMode.acceptsText(
                                    StylusHandwritingRoutingPolicy.shouldEnableAutoHandwritingOnCanvas(
                                        osHandwritingMode = latestOsHandwritingMode,
                                        isPenTool = latestToolMode == InkToolMode.PEN,
                                        isOsHandwritingAvailable = latestOsHandwritingAvailable
                                    )
                                )
                                LaunchedEffect(latestInputMode, editingBoxId) {
                                    if (editingBoxId != null && latestInputMode != CanvasInputMode.TYPING) return@LaunchedEffect
                                    editingBoxId = null
                                    if (latestInputMode == CanvasInputMode.TYPING) {
                                        if (!latestSuppressBodyFocus) {
                                            bodyFocusRequester.requestFocus()
                                            keyboard?.show()
                                        }
                                    } else if (!editing) {
                                        focus.clearFocus(force = true)
                                        keyboard?.hide()
                                    }
                                }
                                val isDarkPaper = AdaptiveInkColorPolicy.resolveIsDarkPaper(
                                    isDarkPaperTemplate = latestPaperTemplate == PaperTemplate.DARK,
                                    darkMode = latestDarkMode,
                                    eInkMode = latestEInkMode
                                )
                                val currentZoom = canvasZoom
                                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                    val viewportWidthDp = maxWidth
                                    val viewportHeightDp = maxHeight
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .verticalScroll(pageScrollState)
                                            .horizontalScroll(pageHorizontalScrollState)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(viewportWidthDp * currentZoom)
                                                .height(latestPageHeightDp * currentZoom)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                                                    .requiredSize(
                                                        width = viewportWidthDp,
                                                        height = latestPageHeightDp
                                                    )
                                                    .graphicsLayer {
                                                        scaleX = currentZoom
                                                        scaleY = currentZoom
                                                        transformOrigin = TransformOrigin(0f, 0f)
                                                    }
                                                    .onGloballyPositioned { coords ->
                                                        val w = coords.size.width.toFloat()
                                                        if (abs(w - canvasWidthPx) > 4f) {
                                                            canvasWidthPx = w
                                                        }
                                                    }
                                            ) {
                                        val imageAttachments = latestAttachments.filter {
                                            runCatching { AttachmentType.valueOf(it.type) }.getOrNull() == AttachmentType.IMAGE
                                        }
                                        val textBoxAttachments = latestAttachments.filter {
                                            runCatching { AttachmentType.valueOf(it.type) }.getOrNull() == AttachmentType.TEXT_BOX
                                        }
                                        val tableAttachments = latestAttachments.filter {
                                            runCatching { AttachmentType.valueOf(it.type) }.getOrNull() == AttachmentType.TABLE
                                        }
                                        val audioAttachments = latestAttachments.filter {
                                            runCatching { AttachmentType.valueOf(it.type) }.getOrNull() == AttachmentType.AUDIO
                                        }
                                        val nonImageAttachments = latestAttachments.filter {
                                            val type = runCatching { AttachmentType.valueOf(it.type) }.getOrDefault(AttachmentType.LINK)
                                            type != AttachmentType.IMAGE && type != AttachmentType.TEXT_BOX && type != AttachmentType.TABLE && type != AttachmentType.AUDIO
                                        }

                                        val anglePaint = remember {
                                            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                                                textAlign = android.graphics.Paint.Align.CENTER
                                                color = android.graphics.Color.WHITE
                                                isFakeBoldText = true
                                            }
                                        }
                                        val pagedLabelPaint = remember {
                                            android.graphics.Paint().apply {
                                                isAntiAlias = true
                                                textAlign = android.graphics.Paint.Align.RIGHT
                                            }
                                        }

                                        // Layer 1: Configurable Paper Template background (+ discrete Paged sheets)
                                        Canvas(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .then(
                                                    if (StylusHandwritingRoutingPolicy.shouldEnableAutoHandwritingOnCanvas(
                                                            osHandwritingMode = latestOsHandwritingMode,
                                                            isPenTool = latestToolMode == InkToolMode.PEN,
                                                            isOsHandwritingAvailable = latestOsHandwritingAvailable
                                                        )
                                                    ) {
                                                        Modifier.handwritingDetector { bodyFocusRequester.requestFocus() }
                                                    } else {
                                                        Modifier
                                                    }
                                                )
                                                .pointerInput(Unit) {
                                                    detectTapGestures {
                                                        selectedImageId = null
                                                        selectedTableId = null
                                                    }
                                                }
                                        ) {
                                            val safeZoom = latestCanvasZoom.coerceAtLeast(0.01f)
                                            val scrollY = pageScrollState.value.toFloat()
                                            val visibleTopPx = scrollY / safeZoom
                                            val visibleBottomPx = (scrollY + viewportHeightDp.toPx()) / safeZoom
                                            drawPaperTemplate(
                                                template = latestPaperTemplate,
                                                eInkMode = latestEInkMode,
                                                eInkTone = latestEInkTone,
                                                darkMode = latestDarkMode,
                                                visibleTopPx = visibleTopPx,
                                                visibleBottomPx = visibleBottomPx
                                            )
                                            if (latestIsPaged) {
                                                val pageHeightPx = PAGE_HEIGHT_DP.toPx()
                                                val pageGapPx = PAGE_GAP_DP.toPx()
                                                val stridePx = PAGE_STRIDE_DP.toPx()
                                                val isDark = isDarkPaper
                                                val deskGapColor = if (isDark) Color(0xFF0E1015) else Color(0xFFE0E2E8)
                                                val borderColor = if (isDark) Color(0xFF3A3F4B) else Color(0xFFC5C9D1)
                                                val labelPaint = pagedLabelPaint.apply {
                                                    textSize = 12.sp.toPx()
                                                    color = if (isDark) {
                                                        android.graphics.Color.argb(185, 180, 188, 204)
                                                    } else {
                                                        android.graphics.Color.argb(170, 90, 96, 110)
                                                    }
                                                }
                                                for (i in 0 until latestComputedPageCount) {
                                                    val pageTop = i * stridePx
                                                    val pageBottom = pageTop + pageHeightPx
                                                    drawRect(
                                                        color = borderColor,
                                                        topLeft = Offset(1f, pageTop + 1f),
                                                        size = Size(
                                                            (size.width - 2f).coerceAtLeast(0f),
                                                            (pageHeightPx - 2f).coerceAtLeast(0f)
                                                        ),
                                                        style = Stroke(width = 1.5f)
                                                    )
                                                    drawContext.canvas.nativeCanvas.drawText(
                                                        "Page ${i + 1}",
                                                        (size.width - 18.dp.toPx()).coerceAtLeast(48f),
                                                        pageBottom - 12.dp.toPx(),
                                                        labelPaint
                                                    )
                                                    if (pageBottom < size.height) {
                                                        drawRect(
                                                            color = deskGapColor,
                                                            topLeft = Offset(0f, pageBottom),
                                                            size = Size(size.width, pageGapPx)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        // Layer 2: Native keyboard text editor + inline embedded images/media
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(
                                                    start = TEXT_PAD_START,
                                                    end = TEXT_PAD_END,
                                                    top = TEXT_PAD_TOP,
                                                    bottom = 120.dp
                                                )
                                        ) {
                                            LaunchedEffect(nonImageAttachments.isEmpty()) {
                                                if (nonImageAttachments.isEmpty()) {
                                                    inlineAttachmentsBlockHeightPx = 0f
                                                }
                                            }
                                            if (nonImageAttachments.isNotEmpty()) {
                                                Box(
                                                    modifier = Modifier.onGloballyPositioned { coords ->
                                                        val measuredHeight = coords.size.height.toFloat() + with(density) { 14.dp.toPx() }
                                                        if (abs(measuredHeight - inlineAttachmentsBlockHeightPx) > 1f) {
                                                            inlineAttachmentsBlockHeightPx = measuredHeight
                                                        }
                                                    }
                                                ) {
                                                    InlineNoteAttachments(
                                                        attachments = nonImageAttachments,
                                                        playingAudioUri = latestPlayingAudioUri,
                                                        onToggleAudio = latestOnToggleAudio,
                                                        onDeleteAttachment = latestOnDeleteAttachment
                                                    )
                                                }
                                                Spacer(Modifier.height(14.dp))
                                            }

                                            Box(modifier = Modifier.fillMaxWidth()) {
                                                if (textFieldValue.text.isEmpty()) {
                                                    Text(
                                                        text = if (latestInputMode == CanvasInputMode.TYPING) "Start typing…"
                                                            else "Write with your pen or choose Type for the keyboard.",
                                                        style = MaterialTheme.typography.bodyLarge.copy(
                                                            fontSize = 18.sp,
                                                            lineHeight = 28.sp,
                                                            fontFamily = if (latestEInkMode) FontFamily.Serif else MaterialTheme.typography.bodyLarge.fontFamily
                                                        ),
                                                        color = if (isDarkPaper) {
                                                            Color(0xFF9AA0A6).copy(alpha = 0.65f)
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                                        }
                                                    )
                                                }
                                                BasicTextField(
                                                    value = textFieldValue,
                                                    enabled = editing,
                                                    onValueChange = { updated ->
                                                        if (selectedImageId != null) {
                                                            selectedImageId = null
                                                        }
                                                        if (selectedTableId != null) {
                                                            selectedTableId = null
                                                        }
                                                        textFieldValue = updated
                                                        if (updated.text != lastEmittedBody) {
                                                            lastEmittedBody = updated.text
                                                            latestOnBodyChange(updated.text)
                                                        }
                                                    },
                                                    onTextLayout = { layout ->
                                                        textLayoutResult = layout
                                                        val actualBottom = if (layout.lineCount > 0) {
                                                            layout.getLineBottom(layout.lineCount - 1)
                                                        } else {
                                                            0f
                                                        }
                                                        if (abs(actualBottom - textContentHeightPx) > 4f) {
                                                            textContentHeightPx = actualBottom
                                                        }
                                                    },
                                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                                        fontSize = 18.sp,
                                                        lineHeight = 28.sp,
                                                        fontFamily = if (latestEInkMode) FontFamily.Serif else MaterialTheme.typography.bodyLarge.fontFamily,
                                                        color = when {
                                                            isDarkPaper -> Color(0xFFE6E6EA)
                                                            latestEInkMode -> Color(0xFF141414)
                                                            else -> Color(0xFF1A1C1E)
                                                        }
                                                    ),
                                                    cursorBrush = SolidColor(
                                                        when {
                                                            isDarkPaper -> Color(0xFF8AB4F8)
                                                            latestEInkMode -> Color(0xFF141414)
                                                            else -> MaterialTheme.colorScheme.primary
                                                        }
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .defaultMinSize(
                                                            minHeight = (latestPageHeightDp - TEXT_PAD_TOP - 120.dp)
                                                                .coerceAtLeast(viewportHeightDp)
                                                        )
                                                        .focusRequester(bodyFocusRequester)
                                                        .then(
                                                            if (StylusHandwritingRoutingPolicy.shouldEnableAutoHandwritingOnCanvas(
                                                                    osHandwritingMode = latestOsHandwritingMode,
                                                                    isPenTool = latestToolMode == InkToolMode.PEN,
                                                                    isOsHandwritingAvailable = latestOsHandwritingAvailable
                                                                )
                                                            ) {
                                                                Modifier.handwritingHandler()
                                                            } else {
                                                                Modifier
                                                            }
                                                        )
                                                )
                                            }
                                        }

                                        // Layer 2.5: Draggable, Resizable, Croppable Embedded Images
                                        imageAttachments.forEachIndexed { index, imgItem ->
                                            key(imgItem.id) {
                                                val fallbackY = maxOf(latestTextOriginYPx + textContentHeightPx + 32f, 120f) + index * 260f
                                                DraggableResizableImageCard(
                                                    item = imgItem,
                                                    moveMode = latestToolMode == InkToolMode.MOVE,
                                                    defaultY = fallbackY,
                                                    canvasWidthPx = canvasWidthPx,
                                                    isDarkPaper = isDarkPaper,
                                                    onUpdateAttachment = { updatedAtt ->
                                                        val densityVal = density.density
                                                        val (oldW, oldH) = ImageCardInteractionHelper.clampCardSizeDp(
                                                            imgItem.widthDp,
                                                            imgItem.heightDp
                                                        )
                                                        val oldLeft = if (imgItem.posX < 0f || imgItem.posY < 0f) 24f else imgItem.posX
                                                        val oldTop = if (imgItem.posX < 0f || imgItem.posY < 0f) {
                                                            fallbackY.coerceAtLeast(0f)
                                                        } else {
                                                            imgItem.posY
                                                        }
                                                        val oldRight = oldLeft + oldW * densityVal
                                                        val oldBottom = oldTop + oldH * densityVal
                                                        val newLeft = if (updatedAtt.posX >= 0f) updatedAtt.posX else oldLeft
                                                        val newTop = if (updatedAtt.posY >= 0f) updatedAtt.posY else oldTop
                                                        val dx = newLeft - oldLeft
                                                        val dy = newTop - oldTop
                                                        val moved = hypot(dx, dy) >= 1f &&
                                                            abs(updatedAtt.widthDp - imgItem.widthDp) < 0.5f &&
                                                            abs(updatedAtt.heightDp - imgItem.heightDp) < 0.5f
                                                        if (moved) {
                                                            val attachedStrokeIndices = ImageCardInteractionHelper.findStrokeIndicesInsideRect(
                                                                strokes = latestStrokes,
                                                                left = oldLeft,
                                                                top = oldTop,
                                                                right = oldRight,
                                                                bottom = oldBottom
                                                            )
                                                            if (attachedStrokeIndices.isNotEmpty()) {
                                                                latestOnMoveStrokes(attachedStrokeIndices, dx, dy)
                                                            }
                                                        }
                                                        latestOnUpdateAttachment(updatedAtt)
                                                    },
                                                    onRequestCrop = { croppingAttachment = it },
                                                    onDeleteAttachment = latestOnDeleteAttachment,
                                                    onBoundsChanged = { rect ->
                                                        imageCardBounds[imgItem.id] = rect
                                                    },
                                                    isSelected = latestSelectedImageId == imgItem.id,
                                                    onSelect = {
                                                        selectedTableId = null
                                                        selectedImageId = imgItem.id
                                                    },
                                                    pageCount = latestComputedPageCount,
                                                    currentPageIndex = PageTransferHelper.computePageIndex(
                                                        y = if (imgItem.posX < 0f || imgItem.posY < 0f) fallbackY.coerceAtLeast(0f) else imgItem.posY,
                                                        pageStridePx = pageStridePx,
                                                        pageCount = latestComputedPageCount
                                                    ),
                                                    onMoveToPage = { targetPage ->
                                                        val curX = if (imgItem.posX < 0f || imgItem.posY < 0f) 24f else imgItem.posX
                                                        val curY = if (imgItem.posX < 0f || imgItem.posY < 0f) fallbackY.coerceAtLeast(0f) else imgItem.posY
                                                        moveAttachmentToPage(
                                                            att = imgItem,
                                                            currentLeft = curX,
                                                            currentTop = curY,
                                                            targetPageIndex = targetPage
                                                        )
                                                    },
                                                    canvasZoom = canvasZoom
                                                )
                                            }
                                        }

                                        // Layer 2.5c: Interactive Draggable, Resizable Canvas Tables
                                        tableAttachments.forEach { tableAtt ->
                                            key(tableAtt.id) {
                                                val tablePosX = tableAtt.posX.coerceAtLeast(0f)
                                                val tablePosY = tableAtt.posY.coerceAtLeast(0f)
                                                DraggableResizableTableCard(
                                                    attachment = tableAtt,
                                                    textEditingEnabled = editing,
                                                    isSelected = latestToolMode == InkToolMode.MOVE && latestSelectedTableId == tableAtt.id,
                                                    isEInkMode = latestEInkMode,
                                                    isDarkPaper = isDarkPaper,
                                                    isPenMode = latestToolMode != InkToolMode.MOVE,
                                                    pageCount = latestComputedPageCount,
                                                    currentPageIndex = PageTransferHelper.computePageIndex(
                                                        y = tablePosY,
                                                        pageStridePx = pageStridePx,
                                                        pageCount = latestComputedPageCount
                                                    ),
                                                    onSelect = {
                                                        selectedImageId = null
                                                        if (latestToolMode == InkToolMode.MOVE) selectedTableId = tableAtt.id
                                                    },
                                                    onDismissControls = { selectedTableId = null },
                                                    onUpdateGeometry = { posX, posY, widthDp, heightDp ->
                                                        val oldBounds = resolveTableCardBounds(tableAtt)
                                                        val oldW = tableAtt.widthDp.coerceIn(180f, 1200f)
                                                        val oldH = tableAtt.heightDp.coerceIn(96f, 1200f)
                                                        val dx = posX - oldBounds.left
                                                        val dy = posY - oldBounds.top
                                                        val movedWithoutResize = (abs(dx) >= 1f || abs(dy) >= 1f) &&
                                                            abs(widthDp - oldW) < 1f &&
                                                            abs(heightDp - oldH) < 1f
                                                        if (movedWithoutResize) {
                                                            val attachedStrokeIndices = ImageCardInteractionHelper.findStrokeIndicesInsideRect(
                                                                strokes = latestStrokes,
                                                                left = oldBounds.left,
                                                                top = oldBounds.top,
                                                                right = oldBounds.right,
                                                                bottom = oldBounds.bottom
                                                            )
                                                            if (attachedStrokeIndices.isNotEmpty()) {
                                                                latestOnMoveStrokes(attachedStrokeIndices, dx, dy)
                                                            }
                                                        }
                                                        latestOnUpdateAttachment(
                                                            tableAtt.copy(
                                                                posX = posX,
                                                                posY = posY,
                                                                widthDp = widthDp,
                                                                heightDp = heightDp
                                                            )
                                                        )
                                                    },
                                                    onUpdateTableData = { updatedData ->
                                                        latestOnUpdateTableData(tableAtt, updatedData)
                                                    },
                                                    onMoveToPage = { targetPage ->
                                                        moveAttachmentToPage(
                                                            att = tableAtt,
                                                            currentLeft = tablePosX,
                                                            currentTop = tablePosY,
                                                            targetPageIndex = targetPage
                                                        )
                                                    },
                                                    onDelete = {
                                                        if (selectedTableId == tableAtt.id) {
                                                            selectedTableId = null
                                                        }
                                                        latestOnDeleteAttachment(tableAtt)
                                                    },
                                                    canvasZoom = canvasZoom
                                                )
                                            }
                                        }

                                        // Layer 2.5d: Free-Floating Draggable & Renameable Audio Cards
                                        audioAttachments.forEachIndexed { index, audioAtt ->
                                            key(audioAtt.id) {
                                                val fallbackY = maxOf(latestTextOriginYPx + textContentHeightPx + 32f, 120f) + index * 72f
                                                DraggableAudioCard(
                                                    attachment = audioAtt,
                                                    fallbackX = 24f,
                                                    fallbackY = fallbackY,
                                                    canvasZoom = canvasZoom,
                                                    isPlaying = latestPlayingAudioUri == audioAtt.uriOrUrl,
                                                    onToggleAudio = latestOnToggleAudio,
                                                    onUpdateAttachment = latestOnUpdateAttachment,
                                                    onDeleteAttachment = latestOnDeleteAttachment,
                                                    onBoundsChanged = { rect ->
                                                        audioCardBounds[audioAtt.id] = rect
                                                    },
                                                    canvasWidthPx = canvasWidthPx,
                                                    isDarkPaper = isDarkPaper,
                                                    isEInkMode = latestEInkMode
                                                )
                                            }
                                        }

                                        // Layer 2.5e: Free-Floating Draggable, Resizable Text Boxes
                                        // Draw the newest box last even when older objects fill the viewport.
                                        for (index in textBoxAttachments.indices.reversed()) {
                                            val tbItem = textBoxAttachments[index]
                                            key(tbItem.id) {
                                                val fallbackY = maxOf(latestTextOriginYPx + textContentHeightPx + 32f, 140f) + index * 220f
                                                val curX = if (tbItem.posX < 0f || tbItem.posY < 0f) 24f else tbItem.posX
                                                val curY = if (tbItem.posX < 0f || tbItem.posY < 0f) fallbackY.coerceAtLeast(0f) else tbItem.posY
                                                DraggableResizableTextBoxCard(
                                                    item = tbItem,
                                                    moveMode = latestToolMode == InkToolMode.MOVE,
                                                    textEditingEnabled = editing || editingBoxId == tbItem.id,
                                                    defaultY = fallbackY,
                                                    canvasWidthPx = canvasWidthPx,
                                                    isDarkPaper = isDarkPaper,
                                                    isEInkMode = latestEInkMode,
                                                    editingByTap = editingBoxId == tbItem.id,
                                                    isSelected = editingBoxId == tbItem.id,
                                                    onTapToEdit = if (!editing && (latestToolMode == InkToolMode.PEN || latestToolMode == InkToolMode.LASSO)) ({
                                                        selectedTableId = null
                                                        selectedImageId = null
                                                        editingBoxId = tbItem.id
                                                    }) else null,
                                                    onUpdateAttachment = latestOnUpdateAttachment,
                                                    onDeleteAttachment = latestOnDeleteAttachment,
                                                    onMergeToNote = latestOnMergeTextBoxToNote,
                                                    onBoundsChanged = { id, rect ->
                                                        textBoxBounds[id] = rect
                                                    },
                                                    pageCount = latestComputedPageCount,
                                                    currentPageIndex = PageTransferHelper.computePageIndex(
                                                        y = curY,
                                                        pageStridePx = pageStridePx,
                                                        pageCount = latestComputedPageCount
                                                    ),
                                                    onMoveToPage = { targetPage ->
                                                        moveAttachmentToPage(
                                                            att = tbItem,
                                                            currentLeft = curX,
                                                            currentTop = curY,
                                                            targetPageIndex = targetPage
                                                        )
                                                    },
                                                    canvasZoom = canvasZoom
                                                )
                                            }
                                        }

                                        // Layer 3: Pure Non-Interactive Ink Rendering Overlay
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            var dragMinX = Float.POSITIVE_INFINITY
                                            var dragMinY = Float.POSITIVE_INFINITY
                                            var dragMaxX = Float.NEGATIVE_INFINITY
                                            var dragMaxY = Float.NEGATIVE_INFINITY

                                            val activeLassoDragIndices = if (lassoDragging) lassoSelectedIndices else emptySet()
                                            val activeResizingIndices = if (activeResizeHandle != null && resizePreviewBounds != null) {
                                                activeResizableSelection()?.first ?: emptySet()
                                            } else emptySet()
                                            val excludedIndices: Set<Int> = buildSet {
                                                addAll(draggingIndices)
                                                addAll(activeLassoDragIndices)
                                                addAll(activeResizingIndices)
                                            }

                                            val canvasW = size.width.toInt()
                                            val canvasH = size.height.toInt()
                                            val useBitmapCache = CommittedInkBitmapCache.shouldUseNativeBitmapCache(
                                                canvasWidthPx = canvasW,
                                                canvasHeightPx = canvasH,
                                                canvasZoom = latestCanvasZoom
                                            )
                                            val cachedBitmap = if (useBitmapCache) {
                                                committedInkCache.getOrRender(
                                                    strokes = if (excludedIndices.isEmpty()) latestRaster else emptyList(),
                                                    excludedIndices = excludedIndices,
                                                    canvasWidthPx = canvasW,
                                                    canvasHeightPx = canvasH,
                                                    isDarkCanvas = latestIsDarkCanvas
                                                )
                                            } else {
                                                null
                                            }
                                            if (cachedBitmap != null) {
                                                drawImage(image = cachedBitmap, dstSize = IntSize(canvasW, canvasH))
                                                for (i in latestRaster.size until latestStrokes.size) {
                                                    drawInkStroke(latestStrokes[i], reusableStrokePath, latestIsDarkCanvas)
                                                }
                                            } else {
                                                val safeZoom = latestCanvasZoom.coerceAtLeast(0.01f)
                                                val scrollY = pageScrollState.value.toFloat()
                                                val visibleTopPx = scrollY / safeZoom - 120f
                                                val visibleBottomPx = (scrollY + viewportHeightDp.toPx()) / safeZoom + 120f
                                                latestStrokes.forEachIndexed { idx, stroke ->
                                                    if (idx !in excludedIndices) {
                                                        val bounds = stroke.boundingBox()
                                                        if (bounds == null || (bounds.maxY >= visibleTopPx && bounds.minY <= visibleBottomPx)) {
                                                            drawInkStroke(stroke, reusableStrokePath, isDarkCanvas = latestIsDarkCanvas)
                                                        }
                                                    }
                                                }
                                            }

                                            if (excludedIndices.isNotEmpty()) {
                                                val rInit = resizeInitialBounds
                                                val rPrev = resizePreviewBounds
                                                for (idx in excludedIndices) {
                                                    val stroke = latestStrokes.getOrNull(idx) ?: continue
                                                    val rendered = when {
                                                        activeResizeHandle != null && rInit != null && rPrev != null && idx in activeResizingIndices -> {
                                                            stroke.scaledToBounds(rInit, rPrev)
                                                        }
                                                        idx in draggingIndices -> {
                                                            stroke.translated(dragDelta.x, dragDelta.y).also { moved ->
                                                                moved.boundingBox()?.let { b ->
                                                                    if (b.minX < dragMinX) dragMinX = b.minX
                                                                    if (b.minY < dragMinY) dragMinY = b.minY
                                                                    if (b.maxX > dragMaxX) dragMaxX = b.maxX
                                                                    if (b.maxY > dragMaxY) dragMaxY = b.maxY
                                                                }
                                                            }
                                                        }
                                                        lassoDragging && idx in lassoSelectedIndices -> {
                                                            stroke.translated(lassoDragDelta.x, lassoDragDelta.y)
                                                        }
                                                        else -> continue
                                                    }
                                                    drawInkStroke(rendered, reusableStrokePath, isDarkCanvas = latestIsDarkCanvas)
                                                }
                                            }

                                            if (draggingIndices.isNotEmpty() && dragMinX.isFinite()) {
                                                val pad = 10f
                                                drawRect(
                                                    color = Color(0xFF3F51B5),
                                                    topLeft = Offset(dragMinX - pad, dragMinY - pad),
                                                    size = Size(
                                                        (dragMaxX - dragMinX) + pad * 2f,
                                                        (dragMaxY - dragMinY) + pad * 2f
                                                    ),
                                                    style = Stroke(
                                                        width = 2.5f,
                                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                                                    )
                                                )
                                            }

                                            if (lassoPathPoints.size >= 2) {
                                                reusableLassoPath.reset()
                                                reusableLassoPath.moveTo(lassoPathPoints[0].x, lassoPathPoints[0].y)
                                                for (i in 1 until lassoPathPoints.size) {
                                                    reusableLassoPath.lineTo(lassoPathPoints[i].x, lassoPathPoints[i].y)
                                                }
                                                // Only the pen-up hit test closes the polygon. A fill would
                                                // also implicitly connect the last point back to the first.
                                                drawPath(
                                                    path = reusableLassoPath,
                                                    color = Color(0xFF6750A4),
                                                    style = Stroke(
                                                        width = 2.5f,
                                                        cap = StrokeCap.Round,
                                                        join = StrokeJoin.Round,
                                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                                                    )
                                                )
                                            }

                                            if (lassoSelectedIndices.isNotEmpty()) {
                                                val selBounds = if (activeResizeHandle != null && resizePreviewBounds != null &&
                                                    latestToolMode == InkToolMode.LASSO
                                                ) resizePreviewBounds
                                                else LassoSelectionHelper.computeSelectionBounds(latestStrokes, lassoSelectedIndices)
                                                selBounds?.let { b ->
                                                    val ox = if (lassoDragging) lassoDragDelta.x else 0f
                                                    val oy = if (lassoDragging) lassoDragDelta.y else 0f
                                                    val shifted = InkBounds(b.minX + ox, b.minY + oy, b.maxX + ox, b.maxY + oy)
                                                    val safeZ = latestCanvasZoom.coerceAtLeast(0.25f)
                                                    val handleRadius = 6.dp.toPx() / safeZ
                                                    val pad = ShapeResizeHelper.effectivePadPx(shifted, 12f, handleRadius * 6.5f)
                                                    val topLeft = Offset(shifted.minX - pad, shifted.minY - pad)
                                                    val boxSize = Size(
                                                        (shifted.maxX - shifted.minX) + pad * 2f,
                                                        (shifted.maxY - shifted.minY) + pad * 2f
                                                    )
                                                    drawRect(
                                                        color = Color(0x166750A4),
                                                        topLeft = topLeft,
                                                        size = boxSize
                                                    )
                                                    drawRect(
                                                        color = Color(0xFF6750A4),
                                                        topLeft = topLeft,
                                                        size = boxSize,
                                                        style = Stroke(
                                                            width = 2.5f / safeZ,
                                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                                                        )
                                                    )
                                                    val handleStroke = 2.dp.toPx() / safeZ
                                                    ShapeResizeHelper.handlePositions(shifted, pad).values.forEach { (hx, hy) ->
                                                        drawCircle(color = Color.White, radius = handleRadius, center = Offset(hx, hy))
                                                        drawCircle(color = Color(0xFF6750A4), radius = handleRadius, center = Offset(hx, hy), style = Stroke(width = handleStroke))
                                                    }
                                                }
                                            }

                                            if (selectedShapeIndices.isNotEmpty() && latestToolMode != InkToolMode.LASSO) {
                                                val shapeBounds = if (activeResizeHandle != null && resizePreviewBounds != null) {
                                                    resizePreviewBounds
                                                } else {
                                                    LassoSelectionHelper.computeSelectionBounds(latestStrokes, selectedShapeIndices)
                                                }
                                                shapeBounds?.let { b ->
                                                    val ox = if (draggingIndices.isNotEmpty() && selectedShapeIndices.any { it in draggingIndices }) dragDelta.x else 0f
                                                    val oy = if (draggingIndices.isNotEmpty() && selectedShapeIndices.any { it in draggingIndices }) dragDelta.y else 0f
                                                    val shifted = InkBounds(b.minX + ox, b.minY + oy, b.maxX + ox, b.maxY + oy)
                                                    val safeZ = latestCanvasZoom.coerceAtLeast(0.25f)
                                                    val handleRadius = 6.5.dp.toPx() / safeZ
                                                    val pad = ShapeResizeHelper.effectivePadPx(shifted, 10f, handleRadius * 6.5f)
                                                    val accent = if (latestEInkMode) Color.Black else Color(0xFF3F51B5)
                                                    drawRect(
                                                        color = accent,
                                                        topLeft = Offset(shifted.minX - pad, shifted.minY - pad),
                                                        size = Size((shifted.maxX - shifted.minX) + pad * 2f, (shifted.maxY - shifted.minY) + pad * 2f),
                                                        style = Stroke(
                                                            width = 2f / safeZ,
                                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                                                        )
                                                    )
                                                    val handleStroke = 2.dp.toPx() / safeZ
                                                    ShapeResizeHelper.handlePositions(shifted, pad).values.forEach { (hx, hy) ->
                                                        drawCircle(color = Color.White, radius = handleRadius, center = Offset(hx, hy))
                                                        drawCircle(color = accent, radius = handleRadius, center = Offset(hx, hy), style = Stroke(width = handleStroke))
                                                    }
                                                }
                                            }

                                            handoff?.previewFor(latestStrokes)?.let {
                                                drawInkStroke(it, reusableStrokePath, latestIsDarkCanvas)
                                            }
                                            if (activePoints.isNotEmpty()) {
                                                val pred = predictedPoint
                                                val livePoints: List<InkPoint> = if (
                                                    pred != null &&
                                                    (latestToolMode == InkToolMode.PEN ||
                                                        latestToolMode == InkToolMode.DRAW ||
                                                        latestToolMode == InkToolMode.MATH ||
                                                        latestToolMode == InkToolMode.HIGHLIGHTER)
                                                ) {
                                                    ArrayList<InkPoint>(activePoints.size + 1).apply {
                                                        addAll(activePoints)
                                                        add(pred)
                                                    }
                                                } else {
                                                    activePoints
                                                }
                                                drawInkStroke(
                                                    InkStroke(
                                                        colorArgb = latestSelectedColor,
                                                        strokeWidth = latestActiveWidth,
                                                        isHighlighter = latestToolMode == InkToolMode.HIGHLIGHTER,
                                                        points = livePoints,
                                                        isDrawing = latestToolMode == InkToolMode.DRAW
                                                    ),
                                                    reusableStrokePath,
                                                    isDarkCanvas = latestIsDarkCanvas
                                                )
                                            }

                                            val cursor = shapeCurrent
                                            if (cursor != null) {
                                                shapeDrag?.resolve(latestNoteId, cursor.x, cursor.y, 0L)?.let { preview ->
                                                    drawInkStroke(preview.stroke, reusableStrokePath, isDarkCanvas = latestIsDarkCanvas)
                                                    if (preview.angleDegrees != null) {
                                                        drawAngleGuide(preview, anglePaint, latestCanvasZoom)
                                                    }
                                                }
                                            }

                                            eraserReticle?.let { center ->
                                                drawCircle(
                                                    color = Color(0x88C62828),
                                                    radius = with(density) { latestEraserRadiusDp.dp.toPx() } / latestCanvasZoom.coerceAtLeast(0.01f),
                                                    center = center,
                                                    style = Stroke(width = 2.5f)
                                                )
                                            }

                                            val showPenCaret = latestToolMode == InkToolMode.PEN &&
                                                latestOsHandwritingMode && latestInputMode == CanvasInputMode.WRITING &&
                                                penTarget?.inTable != true
                                            val dropOffset = when {
                                                isDraggingSelectedText -> textDropOffset
                                                latestDictationCaretOffset != null -> latestDictationCaretOffset
                                                showPenCaret -> pendingInsertOffset ?: penTarget?.offset ?: textFieldValue.selection.end
                                                else -> null
                                            }
                                            val layoutForDrop = textLayoutResult
                                            if (dropOffset != null && layoutForDrop != null &&
                                                layoutForDrop.layoutInput.text.text == textFieldValue.text
                                            ) {
                                                runCatching {
                                                    val safeOffset = dropOffset.coerceIn(0, textFieldValue.text.length)
                                                    val caretRect = layoutForDrop.getCursorRect(safeOffset)
                                                    val cx = caretRect.left + textPadStartPx
                                                    val topY = caretRect.top + latestTextOriginYPx
                                                    val bottomY = caretRect.bottom + latestTextOriginYPx
                                                    val caretColor = when {
                                                        latestEInkMode -> Color.Black
                                                        isDarkPaper -> Color(0xFF91D8FF)
                                                        else -> Color(0xFF004BA8)
                                                    }
                                                    drawLine(
                                                        color = caretColor,
                                                        start = Offset(cx, topY),
                                                        end = Offset(cx, bottomY),
                                                        strokeWidth = 4f,
                                                        cap = StrokeCap.Round
                                                    )
                                                    drawCircle(
                                                        color = caretColor,
                                                        radius = 6f,
                                                        center = Offset(cx, topY)
                                                    )
                                                }
                                            }
                                        }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        container.addView(childCompose)
                        container
                    },
                    update = { container ->
                        val autoHandwriting = StylusHandwritingRoutingPolicy.shouldEnableAutoHandwritingOnCanvas(
                            osHandwritingMode = osHandwritingMode,
                            isPenTool = toolMode == InkToolMode.PEN,
                            isOsHandwritingAvailable = osHandwritingAvailable
                        )
                        // isAutoHandwritingEnabled = false is applied dynamically when drawing vector ink
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            container.isAutoHandwritingEnabled = autoHandwriting
                            (container.getChildAt(0) as? ComposeView)?.let { childCompose ->
                                childCompose.isAutoHandwritingEnabled = autoHandwriting
                            }
                        }
                        container.onPenContact = {
                            canvasInput.value = CanvasInputMode.WRITING
                        }
                        container.reserveTouchForNavigation = {
                            latestPalmRejection && canvasInput.value == CanvasInputMode.WRITING
                        }
                        container.allowCardTouch = { ev ->
                            val (x, y) = CanvasZoomHelper.screenToDoc(
                                ev.x, ev.y, pageHorizontalScrollState.value.toFloat(),
                                pageScrollState.value.toFloat(), latestCanvasZoom
                            )
                            if (hitActiveResizeHandle(x, y) != null) true else when (latestToolMode) {
                                InkToolMode.LASSO -> isOverSelectedText(x, y) ||
                                    (lassoSelectedIndices.isNotEmpty() &&
                                        LassoSelectionHelper.computeSelectionBounds(latestStrokes, lassoSelectedIndices)
                                            ?.intersectsPoint(x, y, padding = 20f) == true)
                                InkToolMode.MOVE -> isOverTextBox(x, y, margin = 0f) ||
                                    (!isOverAudioCard(x, y) && (isOverTableCard(x, y) ||
                                        isOverTableControlHandle(x, y) || isOverImageCard(x, y))) ||
                                    latestOnFindStrokeGroup(x, y).isNotEmpty()
                                InkToolMode.PEN -> {
                                    val point = Offset(x, y)
                                    val box = latestAttachments.asSequence()
                                        .filter { it.type == AttachmentType.TEXT_BOX.name }
                                        .mapNotNull { textBoxBounds[it.id] }
                                        .firstOrNull { it.contains(point) }
                                    box != null && FloatingBoxPolicy.allowFinger(
                                        (y - box.top) / density.density,
                                        ev.touchMajor / density.density,
                                        ev.eventTime - lastInkLiftMs
                                    )
                                }
                                else -> false
                            }
                        }
                        container.shouldInterceptMotionEvent = ::shouldInterceptMotion
                        container.onInterceptedMotionEvent = ::handleMotionEvent
                        container.onPredictedStylusPoint = { pt ->
                            if (pt == null) {
                                predictedPoint = null
                            } else {
                                val scrollX = pageHorizontalScrollState.value.toFloat()
                                val scrollY = pageScrollState.value.toFloat()
                                val zoom = latestCanvasZoom
                                val (docX, docY) = CanvasZoomHelper.screenToDoc(pt.x, pt.y, scrollX, scrollY, zoom)
                                predictedPoint = pt.copy(
                                    x = docX,
                                    y = docY,
                                    pressure = normalizePressure(pt.pressure)
                                )
                            }
                        }
                        container.onCancelActiveStroke = {
                            activePoints.clear()
                            predictedPoint = null
                            shapeDrag = null
                            shapeCurrent = null
                            activeResizeHandle = null
                            resizeInitialBounds = null
                            resizePreviewBounds = null
                            lassoPathPoints.clear()
                            if (activeGestureIsErasing) {
                                latestOnEndEraseTransaction()
                            }
                            activeGestureIsErasing = false
                            eraserReticle = null
                            directTextDragging = false
                            isDraggingSelectedText = false
                            dragGhostPosInSurface = null
                            textDropOffset = null
                        }
                        container.onPinchStateChanged = { isPinching ->
                            if (isPinching) {
                                flingJob?.cancel()
                                flingJob = null
                            }
                        }
                        container.onPinchPan = { scaleFactor, prevFx, prevFy, currFx, currFy ->
                            flingJob?.cancel()
                            flingJob = null
                            // Use immediate relative scroll for pure translation. Launching
                            // an absolute scroll coroutine per event can lose successive deltas.
                            if (scaleFactor == 1f) {
                                pageHorizontalScrollState.dispatchRawDelta(prevFx - currFx)
                                pageScrollState.dispatchRawDelta(prevFy - currFy)
                            } else {
                            val oldZoom = canvasZoom
                            val projectedZoom = CanvasZoomHelper.clampZoom(oldZoom * scaleFactor)
                            val maxScrollX = maxOf(
                                pageHorizontalScrollState.maxValue.toFloat(),
                                (canvasWidthPx * (projectedZoom - 1f)).coerceAtLeast(0f)
                            )
                            val maxScrollY = if (pageScrollState.maxValue > 0) {
                                maxOf(
                                    pageScrollState.maxValue.toFloat(),
                                    pageScrollState.maxValue.toFloat() * (projectedZoom / oldZoom.coerceAtLeast(0.01f))
                                )
                            } else {
                                Float.POSITIVE_INFINITY
                            }
                            val result = CanvasZoomHelper.computeAtomicPinchPan(
                                oldZoom = oldZoom,
                                scaleFactor = scaleFactor,
                                oldScrollX = pageHorizontalScrollState.value.toFloat(),
                                oldScrollY = pageScrollState.value.toFloat(),
                                prevFocusX = prevFx,
                                prevFocusY = prevFy,
                                currFocusX = currFx,
                                currFocusY = currFy,
                                maxScrollX = maxScrollX,
                                maxScrollY = maxScrollY
                            )
                            canvasZoom = result.newZoom
                            coroutineScope.launch {
                                pageHorizontalScrollState.scrollTo(result.newScrollX.roundToInt())
                                pageScrollState.scrollTo(result.newScrollY.roundToInt())
                            }
                            }
                        }
                        container.onTwoFingerFling = { vx, vy ->
                            flingJob?.cancel()
                            flingJob = coroutineScope.launch {
                                var curVx = vx
                                var curVy = vy
                                var scrollXF = pageHorizontalScrollState.value.toFloat()
                                var scrollYF = pageScrollState.value.toFloat()
                                var lastFrameNanos = withFrameNanos { it }
                                while (true) {
                                    val frameNanos = withFrameNanos { it }
                                    val dtSec = ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
                                    lastFrameNanos = frameNanos
                                    val next = CanvasZoomHelper.computeDampedFlingStep(
                                        vx = curVx,
                                        vy = curVy,
                                        dtSeconds = dtSec
                                    )
                                    if (next.isStopped) break
                                    curVx = next.vx
                                    curVy = next.vy
                                    val maxX = pageHorizontalScrollState.maxValue.toFloat().coerceAtLeast(0f)
                                    val maxY = pageScrollState.maxValue.toFloat().coerceAtLeast(0f)
                                    scrollXF = (scrollXF - curVx * dtSec).coerceIn(0f, maxX)
                                    scrollYF = (scrollYF - curVy * dtSec).coerceIn(0f, maxY)
                                    pageHorizontalScrollState.scrollTo(scrollXF.roundToInt())
                                    pageScrollState.scrollTo(scrollYF.roundToInt())
                                    val xAtEdge = curVx == 0f || scrollXF <= 0f || scrollXF >= maxX
                                    val yAtEdge = curVy == 0f || scrollYF <= 0f || scrollYF >= maxY
                                    if (xAtEdge && yAtEdge) break
                                }
                            }
                        }
                        container.onPinchZoom = { _, _, _ -> }
                    }
                )

                // Floating Top-End Action Pills (Insert Caret & Drag Selected Text)
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Floating Caret Insert Indicator (when `^` shortcut is active)
                    if (pendingInsertOffset != null) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shadowElevation = 3.dp
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                            ) {
                                Text(
                                    text = "Insert caret active • write & double-tap",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                IconButton(
                                    onClick = { pendingInsertOffset = null },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear insert caret", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                }

                // Floating Selection-Adjacent Action Bar (Grip + 1-tap Word Move ←/→/↑/↓ & Detach to Box)
                if ((!textFieldValue.selection.collapsed || isDraggingSelectedText) && textLayoutResult != null) {
                    val selLayout = textLayoutResult
                    val surfaceW = outerSurfaceCoords?.size?.width ?: 1080
                    val surfaceH = outerSurfaceCoords?.size?.height ?: 800
                    val pillApproxWidthPx = with(density) { 236.dp.toPx() }.roundToInt()
                    val pillApproxHeightPx = with(density) { 46.dp.toPx() }.roundToInt()
                    val maxOffsetX = (surfaceW - pillApproxWidthPx - 12).coerceAtLeast(12)
                    val maxOffsetY = (surfaceH - pillApproxHeightPx - 12).coerceAtLeast(8)
                    val selBox = if (selLayout != null && textFieldValue.text.isNotEmpty()) {
                        runCatching {
                            val anchorIdx = textFieldValue.selection.min.coerceIn(
                                0,
                                (textFieldValue.text.length - 1).coerceAtLeast(0)
                            )
                            selLayout.getBoundingBox(anchorIdx)
                        }.getOrNull()
                    } else {
                        null
                    }
                    val anchorX = if (selBox != null) {
                        ((selBox.left + textPadStartPx) * canvasZoom - pageHorizontalScrollState.value).roundToInt()
                    } else {
                        ((surfaceW - pillApproxWidthPx) / 2).coerceAtLeast(12)
                    }
                    val anchorY = if (selBox != null) {
                        ((selBox.top + textOriginYPx) * canvasZoom - pageScrollState.value - with(density) { 56.dp.toPx() }).roundToInt()
                    } else {
                        12
                    }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shadowElevation = 4.dp,
                        // Keep the pointer-input node alive for grip drags, but never
                        // obscure the placement target while a selection is moving.
                        modifier = Modifier.graphicsLayer {
                            alpha = if (isDraggingSelectedText) 0f else 1f
                        }.offset {
                            IntOffset(
                                anchorX.coerceIn(12, maxOffsetX),
                                anchorY.coerceIn(8, maxOffsetY)
                            )
                        }
                    ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .onGloballyPositioned { dragPillCoords = it }
                                        .pointerInput(Unit) {
                                            awaitEachGesture {
                                                val down = awaitFirstDown(
                                                    requireUnconsumed = false,
                                                    pass = PointerEventPass.Initial
                                                )
                                                val currentTfv = latestTextFieldValue
                                                val snapStart = currentTfv.selection.start
                                                val snapEnd = currentTfv.selection.end
                                                if (snapStart == snapEnd) return@awaitEachGesture
                                                dragSnapshotText = currentTfv.text
                                                dragSnapshotSelStart = snapStart
                                                dragSnapshotSelEnd = snapEnd
                                                down.consume()
                                                isDraggingSelectedText = true
                                                try {
                                                    while (true) {
                                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                        if (!change.pressed) {
                                                            change.consume()
                                                            break
                                                        }
                                                        change.consume()
                                                        val windowPos = dragPillCoords?.localToWindow(change.position)
                                                        val localInSurface = if (windowPos != null) {
                                                            outerSurfaceCoords?.windowToLocal(windowPos)
                                                        } else {
                                                            null
                                                        }
                                                        dragGhostPosInSurface = localInSurface
                                                        val layout = latestTextLayout
                                                        if (localInSurface != null && layout != null) {
                                                            val (docX, docY) = CanvasZoomHelper.screenToDoc(
                                                                localInSurface.x,
                                                                localInSurface.y,
                                                                pageHorizontalScrollState.value.toFloat(),
                                                                pageScrollState.value.toFloat(),
                                                                latestCanvasZoom
                                                            )
                                                            val tx = (docX - textPadStartPx).coerceAtLeast(0f)
                                                            val ty = (docY - latestTextOriginYPx).coerceIn(
                                                                0f,
                                                                layout.size.height.toFloat().coerceAtLeast(0f)
                                                            )
                                                            textDropOffset = runCatching {
                                                                layout.getOffsetForPosition(Offset(tx, ty))
                                                            }.getOrNull()
                                                        }
                                                    }
                                                    val finalGhost = dragGhostPosInSurface
                                                    val layout = latestTextLayout
                                                    val dropCoords = if (finalGhost != null) {
                                                        CanvasZoomHelper.screenToDoc(
                                                            finalGhost.x,
                                                            finalGhost.y,
                                                            pageHorizontalScrollState.value.toFloat(),
                                                            pageScrollState.value.toFloat(),
                                                            latestCanvasZoom
                                                        )
                                                    } else null
                                                    val droppedOutsideText = dropCoords != null && shouldDetachTextDrop(
                                                        layout = layout,
                                                        docX = dropCoords.first,
                                                        docY = dropCoords.second,
                                                        textPadStartPx = textPadStartPx,
                                                        textOriginYPx = latestTextOriginYPx,
                                                        textContentHeightPx = textContentHeightPx
                                                    )
                                                    if (droppedOutsideText && dropCoords != null) {
                                                        val s = minOf(dragSnapshotSelStart, dragSnapshotSelEnd).coerceIn(0, dragSnapshotText.length)
                                                        val e = maxOf(dragSnapshotSelStart, dragSnapshotSelEnd).coerceIn(0, dragSnapshotText.length)
                                                        val detached = if (s < e) dragSnapshotText.substring(s, e).trim() else ""
                                                        if (detached.isNotEmpty()) {
                                                            val (remaining, safeCursor) = removeTextRangeCleanly(dragSnapshotText, s, e)
                                                            if (latestEditBodyIfCurrent(activeNoteId, dragSnapshotText, remaining)) {
                                                                textFieldValue = TextFieldValue(remaining, TextRange(safeCursor))
                                                                lastEmittedBody = remaining
                                                                latestOnDetachSelectedTextToBox(
                                                                    detached,
                                                                    dropCoords.first.coerceAtLeast(24f),
                                                                    dropCoords.second.coerceAtLeast(24f)
                                                                )
                                                                latestOnShowStatus("Placed selected text freely on page.")
                                                            }
                                                        }
                                                    } else {
                                                        val drop = textDropOffset
                                                        if (drop != null) {
                                                            val moved = TextDragReorderHelper.moveSelectedRange(
                                                                dragSnapshotText,
                                                                dragSnapshotSelStart,
                                                                dragSnapshotSelEnd,
                                                                drop
                                                            )
                                                            if (moved.text != dragSnapshotText && latestEditBodyIfCurrent(activeNoteId, dragSnapshotText, moved.text)) {
                                                                textFieldValue = TextFieldValue(
                                                                    moved.text,
                                                                    TextRange(moved.newSelectionEnd)
                                                                )
                                                                lastEmittedBody = moved.text
                                                                latestOnShowStatus("Moved selected text.")
                                                            }
                                                        }
                                                    }
                                                } finally {
                                                    isDraggingSelectedText = false
                                                    textDropOffset = null
                                                    dragGhostPosInSurface = null
                                                }
                                            }
                                        }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DragIndicator,
                                        contentDescription = "Drag selected text",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        val moved = TextDragReorderHelper.moveSelectedWordLeft(
                                            textFieldValue.text,
                                            textFieldValue.selection.start,
                                            textFieldValue.selection.end
                                        )
                                        if (moved.text != textFieldValue.text && latestEditBodyIfCurrent(activeNoteId, textFieldValue.text, moved.text)) {
                                            textFieldValue = TextFieldValue(
                                                moved.text,
                                                TextRange(moved.newSelectionEnd)
                                            )
                                            lastEmittedBody = moved.text
                                            latestOnShowStatus("Moved selected word left.")
                                        }
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Move selected word left",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        val moved = TextDragReorderHelper.moveSelectedWordRight(
                                            textFieldValue.text,
                                            textFieldValue.selection.start,
                                            textFieldValue.selection.end
                                        )
                                        if (moved.text != textFieldValue.text && latestEditBodyIfCurrent(activeNoteId, textFieldValue.text, moved.text)) {
                                            textFieldValue = TextFieldValue(
                                                moved.text,
                                                TextRange(moved.newSelectionEnd)
                                            )
                                            lastEmittedBody = moved.text
                                            latestOnShowStatus("Moved selected word right.")
                                        }
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = "Move selected word right",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        val moved = TextDragReorderHelper.moveSelectedTextUpOneLine(
                                            textFieldValue.text,
                                            textFieldValue.selection.start,
                                            textFieldValue.selection.end
                                        )
                                        if (moved.text != textFieldValue.text && latestEditBodyIfCurrent(activeNoteId, textFieldValue.text, moved.text)) {
                                            textFieldValue = TextFieldValue(
                                                moved.text,
                                                TextRange(moved.newSelectionEnd)
                                            )
                                            lastEmittedBody = moved.text
                                            latestOnShowStatus("Moved selected word up one line.")
                                        }
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ArrowUpward,
                                        contentDescription = "Move selected word up one line",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        val moved = TextDragReorderHelper.moveSelectedTextDownOneLine(
                                            textFieldValue.text,
                                            textFieldValue.selection.start,
                                            textFieldValue.selection.end
                                        )
                                        if (moved.text != textFieldValue.text && latestEditBodyIfCurrent(activeNoteId, textFieldValue.text, moved.text)) {
                                            textFieldValue = TextFieldValue(
                                                moved.text,
                                                TextRange(moved.newSelectionEnd)
                                            )
                                            lastEmittedBody = moved.text
                                            latestOnShowStatus("Moved selected word down one line.")
                                        }
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ArrowDownward,
                                        contentDescription = "Move selected word down one line",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            val currentText = textFieldValue.text
                                            val start = minOf(
                                                textFieldValue.selection.start,
                                                textFieldValue.selection.end
                                            ).coerceIn(0, currentText.length)
                                            val end = maxOf(
                                                textFieldValue.selection.start,
                                                textFieldValue.selection.end
                                            ).coerceIn(0, currentText.length)
                                            if (start < end) {
                                                val selectedText = currentText.substring(start, end).trim()
                                                if (selectedText.isNotEmpty()) {
                                                    val cursorRect = runCatching {
                                                        textLayoutResult?.getCursorRect(start)
                                                    }.getOrNull()
                                                    val docX = cursorRect?.let { (it.left + textPadStartPx).coerceAtLeast(24f) }
                                                    val docY = cursorRect?.let { (it.top + textOriginYPx).coerceAtLeast(24f) }
                                                    var remaining = currentText.removeRange(start, end)
                                                    var newCursor = start
                                                    if (start > 0 && start < remaining.length &&
                                                        remaining[start - 1] == ' ' && remaining[start] == ' '
                                                    ) {
                                                        remaining = remaining.removeRange(start, start + 1)
                                                    } else if (start > 0 && start < remaining.length &&
                                                        remaining[start - 1] == '\n' && remaining[start] == '\n'
                                                    ) {
                                                        remaining = remaining.removeRange(start, start + 1)
                                                    } else if (start == 0 && remaining.startsWith('\n')) {
                                                        remaining = remaining.removePrefix("\n")
                                                    } else if (start == remaining.length && remaining.endsWith('\n')) {
                                                        remaining = remaining.removeSuffix("\n")
                                                        newCursor = remaining.length
                                                    }
                                                    val safeCursor = newCursor.coerceIn(0, remaining.length)
                                                    textFieldValue = TextFieldValue(remaining, TextRange(safeCursor))
                                                    lastEmittedBody = remaining
                                                    latestOnBodyChange(remaining)
                                                    latestOnDetachSelectedTextToBox(selectedText, docX, docY)
                                                    latestOnShowStatus("Moved selected text to floating box.")
                                                }
                                            }
                                        }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.TextFields,
                                            contentDescription = "Detach selected text to floating box",
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "→ Box",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = {
                                        val currentText = textFieldValue.text
                                        val start = minOf(textFieldValue.selection.start, textFieldValue.selection.end).coerceIn(0, currentText.length)
                                        val end = maxOf(textFieldValue.selection.start, textFieldValue.selection.end).coerceIn(0, currentText.length)
                                        if (start < end) {
                                            var remaining = currentText.removeRange(start, end)
                                            var newCursor = start
                                            if (start > 0 && start < remaining.length && remaining[start - 1] == ' ' && remaining[start] == ' ') {
                                                remaining = remaining.removeRange(start, start + 1)
                                            } else if (start > 0 && remaining[start - 1] == ' ' && (start == remaining.length || remaining[start] == '\n')) {
                                                remaining = remaining.removeRange(start - 1, start)
                                                newCursor = start - 1
                                            } else if (start > 0 && start < remaining.length && remaining[start - 1] == '\n' && remaining[start] == '\n') {
                                                remaining = remaining.removeRange(start, start + 1)
                                            } else if (start == 0 && remaining.startsWith('\n')) {
                                                remaining = remaining.removePrefix("\n")
                                            } else if (start == remaining.length && remaining.endsWith('\n')) {
                                                remaining = remaining.removeSuffix("\n")
                                                newCursor = remaining.length
                                            }
                                            if (latestEditBodyIfCurrent(activeNoteId, currentText, remaining)) {
                                                val safeCursor = newCursor.coerceIn(0, remaining.length)
                                                textFieldValue = TextFieldValue(remaining, TextRange(safeCursor))
                                                lastEmittedBody = remaining
                                                latestOnShowStatus("Deleted selected text.")
                                            }
                                        }
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete selected text",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        val cursor = textFieldValue.selection.end.coerceIn(0, textFieldValue.text.length)
                                        textFieldValue = textFieldValue.copy(selection = TextRange(cursor))
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear text selection",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                }

                // Floating Ghost Preview Pill while dragging selected text
                val ghostPos = dragGhostPosInSurface
                if (isDraggingSelectedText && ghostPos != null) {
                    val ghostLabel = dragSnapshotText.substring(
                        minOf(dragSnapshotSelStart, dragSnapshotSelEnd).coerceIn(0, dragSnapshotText.length),
                        maxOf(dragSnapshotSelStart, dragSnapshotSelEnd).coerceIn(0, dragSnapshotText.length)
                    ).trim().take(28)
                    if (ghostLabel.isNotEmpty()) {
                        val ghostDoc = CanvasZoomHelper.screenToDoc(
                            ghostPos.x,
                            ghostPos.y,
                            pageHorizontalScrollState.value.toFloat(),
                            pageScrollState.value.toFloat(),
                            latestCanvasZoom
                        )
                        val isFreeformPreview = shouldDetachTextDrop(
                            layout = latestTextLayout,
                            docX = ghostDoc.first,
                            docY = ghostDoc.second,
                            textPadStartPx = textPadStartPx,
                            textOriginYPx = latestTextOriginYPx,
                            textContentHeightPx = textContentHeightPx
                        )
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = if (isFreeformPreview) {
                                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            } else null,
                            shadowElevation = 6.dp,
                            modifier = Modifier.offset {
                                IntOffset(
                                    (ghostPos.x - 40f).roundToInt().coerceAtLeast(8),
                                    (ghostPos.y - 54f).roundToInt().coerceAtLeast(8)
                                )
                            }
                        ) {
                            Text(
                                text = if (isFreeformPreview) "Place here: $ghostLabel" else ghostLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Floating Lasso Action Bar (Recolor, Duplicate, To Text, Delete, Done)
                val showLassoActionBar = toolMode == InkToolMode.LASSO &&
                    lassoSelectedIndices.isNotEmpty() && !lassoDragging
                androidx.compose.animation.AnimatedVisibility(
                    visible = showLassoActionBar,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shadowElevation = 6.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState(), flingBehavior = ToolbarInteraction)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${lassoSelectedIndices.size} selected",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            inkPalette.take(5).forEach { argb ->
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                        .clickable {
                                            onRecolorSelectedStrokes(lassoSelectedIndices, argb)
                                        }
                                )
                            }
                            if (lassoSelectedIndices.isNotEmpty() && lassoSelectedIndices.all {
                                    it in strokes.indices && strokes[it].isShape
                                }) {
                                listOf(-15f, 15f, 90f).forEach { degrees ->
                                    TextButton(onClick = { onRotateShapes(lassoSelectedIndices, degrees) },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                                        Text(if (degrees < 0f) "↶ 15°" else "↷ ${degrees.toInt()}°")
                                    }
                                }
                            }
                            IconButton(
                                onClick = {
                                    onDuplicateSelectedStrokes(lassoSelectedIndices) { newIndices ->
                                        if (newIndices.isNotEmpty()) {
                                            lassoSelectedIndices = newIndices
                                        }
                                    }
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = "Duplicate selected strokes",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    val targets = lassoSelectedIndices
                                    lassoSelectedIndices = emptySet()
                                    onConvertSelectedStrokes(targets)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.AutoFixHigh,
                                    contentDescription = "Convert selected strokes to text",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            if (computedPageCount > 1) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { showLassoMoveToPageDialog = true }
                                ) {
                                    Text(
                                        text = "Page ↗",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    val targets = lassoSelectedIndices
                                    lassoSelectedIndices = emptySet()
                                    onDeleteSelectedStrokes(targets)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Delete selected strokes",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { lassoSelectedIndices = emptySet() },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Done with lasso selection",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Floating Shape Action Bar (Recolor, Duplicate, Delete, Done) when a shape is selected outside Lasso
                val showShapeActionBar = !showLassoActionBar && selectedShapeIndices.isNotEmpty()
                androidx.compose.animation.AnimatedVisibility(
                    visible = showShapeActionBar,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shadowElevation = 6.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState(), flingBehavior = ToolbarInteraction)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Shape · resize or rotate",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            inkPalette.take(5).forEach { argb ->
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                        .clickable {
                                            onRecolorSelectedStrokes(selectedShapeIndices, argb)
                                        }
                                )
                            }
                            listOf(-15f, 15f, 90f).forEach { degrees ->
                                TextButton(onClick = { onRotateShapes(selectedShapeIndices, degrees) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                                    Text(if (degrees < 0f) "↶ 15°" else "↷ ${degrees.toInt()}°")
                                }
                            }
                            IconButton(
                                onClick = {
                                    onDuplicateSelectedStrokes(selectedShapeIndices) { newIndices ->
                                        if (newIndices.isNotEmpty()) {
                                            selectedShapeIndices = newIndices
                                        }
                                    }
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = "Duplicate selected shape",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    val targets = selectedShapeIndices
                                    selectedShapeIndices = emptySet()
                                    onDeleteSelectedStrokes(targets)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Delete selected shape",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { selectedShapeIndices = emptySet() },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Done resizing shape",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Floating Live Handwriting / Math Preview Bar (Double-tap to convert or solve)
                // The recognizer clears its result at every pen-up. Keep the controls
                // mounted during the next recognition pass without retaining stale text.
                var previewShown by remember(activeNoteId, hasHandwritingStrokes) { mutableStateOf(false) }
                LaunchedEffect(hasMeaningfulPreview, hasHandwritingStrokes) {
                    if (hasHandwritingStrokes && hasMeaningfulPreview) previewShown = true
                }
                val showLivePreviewBanner = !showLassoActionBar && !showShapeActionBar && (
                    (hasHandwritingStrokes && (hasMeaningfulPreview || toolMode == InkToolMode.MATH ||
                        (previewShown && toolMode == InkToolMode.PEN) || isConverting || isPolishingHandwriting)) ||
                        detectedTableLabel != null
                    )
                androidx.compose.animation.AnimatedVisibility(
                    visible = showLivePreviewBanner,
                    enter = androidx.compose.animation.EnterTransition.None,
                    exit = androidx.compose.animation.ExitTransition.None,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 16.dp, end = 68.dp, top = 12.dp, bottom = 12.dp)
                ) {
                    val isMathMode = toolMode == InkToolMode.MATH
                    val showMathResult = isMathMode && mathSolutionPreview.isNotBlank()
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (showMathResult) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(pendingInsertOffset, toolMode) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        val target = pendingInsertOffset
                                        pendingInsertOffset = null
                                        val phrase = currentConversion()
                                        if (phrase != null) latestOnAutoConvertHandwriting(phrase)
                                        else onDoubleTapConvert(target, toolMode == InkToolMode.MATH, null)
                                    }
                                )
                            }
                    ) {
                        val contentColor = if (showMathResult) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        }
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isConverting || isPolishingHandwriting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    when {
                                        detectedTableLabel != null -> Icons.Default.GridOn
                                        isMathMode -> Icons.Default.Calculate
                                        else -> Icons.Default.AutoFixHigh
                                    },
                                    contentDescription = null,
                                    tint = if (showMathResult) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when {
                                        detectedTableLabel != null -> detectedTableLabel
                                        showMathResult -> mathSolutionPreview
                                        livePreview.isNotBlank() -> livePreview
                                        isMathMode && !isPreviewLoading -> "Review handwritten math"
                                        isMathMode -> "Recognizing math expression..."
                                        else -> "Handwriting"
                                    },
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = contentColor,
                                    minLines = 2,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        detectedTableLabel != null -> "Double-tap for interactive table, or insert as Markdown"
                                        showMathResult -> "Tap Edit to review and add the solution"
                                        isMathMode && livePreview.isBlank() && !isPreviewLoading -> "Tap Edit to read a stacked fraction"
                                        isMathMode -> "Math mode • Double-tap here or on ink to solve & insert"
                                        pendingInsertOffset != null -> "Live preview • Double-tap to insert at caret"
                                        else -> "Live preview • Double-tap a phrase to convert only it, or Keep as Ink"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = contentColor.copy(alpha = 0.78f)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            if (detectedTableLabel != null) {
                                OutlinedButton(
                                    onClick = onConvertTableToCanvas,
                                    enabled = !isConverting && !isPolishingHandwriting,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    border = BorderStroke(1.dp, contentColor.copy(alpha = 0.65f)),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Icon(
                                        Icons.Default.GridOn,
                                        contentDescription = null,
                                        tint = contentColor,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Convert Table",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = contentColor,
                                        maxLines = 1
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                OutlinedButton(
                                    onClick = onConvertTableToMarkdown,
                                    enabled = !isConverting && !isPolishingHandwriting,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    border = BorderStroke(1.dp, contentColor.copy(alpha = 0.45f)),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Icon(
                                        Icons.Default.GridOn,
                                        contentDescription = null,
                                        tint = contentColor,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "MD Table",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = contentColor,
                                        maxLines = 1
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                            }
                            if (detectedTableLabel == null) {
                                IconButton(enabled = (livePreview.isNotBlank() || isMathMode) &&
                                    !isPreviewLoading && !isConverting && !isPolishingHandwriting, onClick = {
                                    autoConvertJob?.cancel()
                                    review = ReviewSource(isMathMode, livePreview, strokes.toList())
                                }) {
                                    Icon(Icons.Default.Edit, if (isMathMode) "Review calculation" else "Review handwriting", tint = contentColor)
                                }
                            }
                            if (canPolishWithAi) {
                                OutlinedButton(
                                    onClick = { onPolishHandwritingWithAi(density.density) },
                                    enabled = !isPolishingHandwriting && !isConverting,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    border = BorderStroke(1.dp, contentColor.copy(alpha = 0.45f)),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    if (isPolishingHandwriting) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp,
                                            color = contentColor
                                        )
                                        Spacer(Modifier.width(4.dp))
                                    }
                                    Text(
                                        text = "✨ AI",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = contentColor,
                                        maxLines = 1
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                            }
                            OutlinedButton(
                                onClick = { latestOnKeepHandwritingAsInk() },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                border = BorderStroke(1.dp, contentColor.copy(alpha = 0.45f)),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(
                                    Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = contentColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Keep as Ink",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = contentColor,
                                    maxLines = 1
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            IconButton(
                                onClick = { confirmClear = true },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.DeleteSweep,
                                    contentDescription = "Clear all ink in this note",
                                    tint = contentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Floating Zoom Control Pill (visible whenever zoom != 100%, positioned BottomStart to stay clear of bottom-right AI button)
                val hasOtherBottomBanner = showLassoActionBar || showShapeActionBar
                val zoomPillBottomPadding by animateDpAsState(
                    targetValue = CanvasZoomHelper.zoomPillBottomPaddingDp(
                        hasLivePreviewBanner = showLivePreviewBanner,
                        hasBottomDockOverlay = hasOtherBottomBanner
                    ).dp,
                    label = "zoomPillBottomPadding"
                )
                if (abs(canvasZoom - 1f) > 0.02f) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (eInkMode) {
                            MaterialTheme.colorScheme.surfaceVariant
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.94f)
                        },
                        shadowElevation = if (eInkMode) 1.dp else 4.dp,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 14.dp, bottom = zoomPillBottomPadding)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    canvasZoom = CanvasZoomHelper.clampZoom(canvasZoom - 0.25f)
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Remove,
                                    contentDescription = "Zoom out",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = CanvasZoomHelper.zoomPercentLabel(canvasZoom),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        canvasZoom = CanvasZoomHelper.DEFAULT_ZOOM
                                        coroutineScope.launch {
                                            pageHorizontalScrollState.scrollTo(0)
                                        }
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                            IconButton(
                                onClick = {
                                    canvasZoom = CanvasZoomHelper.clampZoom(canvasZoom + 0.25f)
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "Zoom in",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (isPaged) {
                HorizontalDivider(thickness = 0.5.dp)
                PageThumbnailStrip(
                    pageCount = computedPageCount,
                    currentPageIndex = currentPageIndex,
                    onSelectPage = { idx ->
                        coroutineScope.launch {
                            pageScrollState.animateScrollTo((idx * pageStridePx * canvasZoom).roundToInt())
                        }
                    },
                    onAddPage = {
                        val targetIndex = computedPageCount
                        manualPageCount = computedPageCount + 1
                        coroutineScope.launch {
                            pageScrollState.animateScrollTo((targetIndex * pageStridePx * canvasZoom).roundToInt())
                        }
                    },
                    modifier = Modifier.padding(start = 8.dp, end = 68.dp, top = 6.dp, bottom = 6.dp)
                )
            }
        }
    }
}

private fun DrawScope.drawPaperTemplate(
    template: PaperTemplate,
    eInkMode: Boolean = false,
    eInkTone: EInkTone = EInkTone.PAPER,
    darkMode: Boolean = false,
    visibleTopPx: Float = 0f,
    visibleBottomPx: Float = Float.POSITIVE_INFINITY
) {
    val useObsidianDark = AdaptiveInkColorPolicy.resolveIsDarkPaper(
        isDarkPaperTemplate = template == PaperTemplate.DARK,
        darkMode = darkMode,
        eInkMode = eInkMode
    )
    val paperBg = when {
        eInkMode -> Color(eInkTone.paperBg)
        useObsidianDark -> Color(0xFF1A1A1E)
        else -> Color(0xFFFCFBF8)
    }
    val ruledLineColor = when {
        eInkMode -> Color(eInkTone.ruledLine)
        useObsidianDark -> Color(0xFF28282E)
        else -> Color(0xFFE6E3DA)
    }
    val marginLineColor = when {
        eInkMode -> Color(0x664A4843)
        useObsidianDark -> Color(0x44CF6679)
        else -> Color(0x33D32F2F)
    }

    when (template) {
        PaperTemplate.RULED -> {
            drawRect(color = paperBg)
            val lineSpacing = 36.dp.toPx()
            val yRange = PaperViewportCuller.computeLineRange(
                stepPx = lineSpacing,
                totalSpanPx = size.height,
                visibleStartPx = visibleTopPx,
                visibleEndPx = visibleBottomPx
            )
            if (!yRange.isEmpty) {
                for (i in yRange.startIndex..yRange.endIndex) {
                    val y = i * lineSpacing
                    if (y < size.height) {
                        drawLine(
                            color = ruledLineColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.2f
                        )
                    }
                }
            }
            val marginX = 56.dp.toPx()
            if (marginX < size.width) {
                drawLine(
                    color = marginLineColor,
                    start = Offset(marginX, 0f),
                    end = Offset(marginX, size.height),
                    strokeWidth = 1.5f
                )
            }
        }

        PaperTemplate.GRID -> {
            drawRect(color = paperBg)
            val gridStep = 28.dp.toPx()
            val gridColor = when {
                eInkMode -> Color(eInkTone.ruledLine)
                useObsidianDark -> Color(0xFF28282E)
                else -> Color(0xFFE4E2DA)
            }
            val yRange = PaperViewportCuller.computeLineRange(
                stepPx = gridStep,
                totalSpanPx = size.height,
                visibleStartPx = visibleTopPx,
                visibleEndPx = visibleBottomPx
            )
            if (!yRange.isEmpty) {
                for (i in yRange.startIndex..yRange.endIndex) {
                    val y = i * gridStep
                    if (y < size.height) {
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.1f
                        )
                    }
                }
            }
            val xRange = PaperViewportCuller.computeLineRange(
                stepPx = gridStep,
                totalSpanPx = size.width
            )
            if (!xRange.isEmpty) {
                for (i in xRange.startIndex..xRange.endIndex) {
                    val x = i * gridStep
                    if (x < size.width) {
                        drawLine(
                            color = gridColor,
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = 1.1f
                        )
                    }
                }
            }
        }

        PaperTemplate.DOTS -> {
            drawRect(color = paperBg)
            val dotStep = 24.dp.toPx()
            val dotColor = when {
                eInkMode -> Color(eInkTone.ruledLine)
                useObsidianDark -> Color(0xFF34343D)
                else -> Color(0xFFC8C5BC)
            }
            val dotRadius = 1.6f
            val yRange = PaperViewportCuller.computeLineRange(
                stepPx = dotStep,
                totalSpanPx = size.height,
                visibleStartPx = visibleTopPx,
                visibleEndPx = visibleBottomPx
            )
            val xRange = PaperViewportCuller.computeLineRange(
                stepPx = dotStep,
                totalSpanPx = size.width
            )
            if (!yRange.isEmpty && !xRange.isEmpty) {
                for (row in yRange.startIndex..yRange.endIndex) {
                    val y = row * dotStep
                    if (y >= size.height) continue
                    for (col in xRange.startIndex..xRange.endIndex) {
                        val x = col * dotStep
                        if (x >= size.width) continue
                        drawCircle(
                            color = dotColor,
                            radius = dotRadius,
                            center = Offset(x, y)
                        )
                    }
                }
            }
        }

        PaperTemplate.BLANK -> {
            drawRect(color = paperBg)
        }

        PaperTemplate.CORNELL -> {
            drawRect(color = paperBg)
            val headerY = 72.dp.toPx()
            val cueX = 150.dp.toPx().coerceAtMost(size.width * 0.35f)
            val summaryY = (size.height - 160.dp.toPx()).coerceAtLeast(headerY + 240.dp.toPx())
            val lineSpacing = 36.dp.toPx()

            val bodySpan = (summaryY - headerY).coerceAtLeast(0f)
            if (bodySpan > 0f && visibleBottomPx > headerY && visibleTopPx < summaryY) {
                val yRange = PaperViewportCuller.computeLineRange(
                    stepPx = lineSpacing,
                    totalSpanPx = bodySpan,
                    visibleStartPx = (visibleTopPx - headerY).coerceAtLeast(0f),
                    visibleEndPx = if (visibleBottomPx.isFinite()) (visibleBottomPx - headerY).coerceAtLeast(0f) else bodySpan
                )
                if (!yRange.isEmpty) {
                    for (i in yRange.startIndex..yRange.endIndex) {
                        val y = headerY + i * lineSpacing
                        if (y < summaryY) {
                            drawLine(
                                color = ruledLineColor,
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1.2f
                            )
                        }
                    }
                }
            }
            val cornellHeaderColor = when {
                eInkMode -> Color(0x664A4843)
                useObsidianDark -> Color(0x55CF6679)
                else -> Color(0x55C62828)
            }
            val cornellSummaryColor = when {
                eInkMode -> Color(0x664A4843)
                useObsidianDark -> Color(0x558AB4F8)
                else -> Color(0x553F51B5)
            }
            drawLine(
                color = cornellHeaderColor,
                start = Offset(0f, headerY),
                end = Offset(size.width, headerY),
                strokeWidth = 1.8f
            )
            drawLine(
                color = cornellHeaderColor,
                start = Offset(cueX, headerY),
                end = Offset(cueX, summaryY),
                strokeWidth = 1.8f
            )
            drawLine(
                color = cornellSummaryColor,
                start = Offset(0f, summaryY),
                end = Offset(size.width, summaryY),
                strokeWidth = 1.8f
            )
        }

        PaperTemplate.DARK -> {
            val darkBg = if (eInkMode) paperBg else Color(0xFF1A1A1E)
            val darkLine = if (eInkMode) ruledLineColor else Color(0xFF28282E)
            drawRect(color = darkBg)
            val lineSpacing = 36.dp.toPx()
            val yRange = PaperViewportCuller.computeLineRange(
                stepPx = lineSpacing,
                totalSpanPx = size.height,
                visibleStartPx = visibleTopPx,
                visibleEndPx = visibleBottomPx
            )
            if (!yRange.isEmpty) {
                for (i in yRange.startIndex..yRange.endIndex) {
                    val y = i * lineSpacing
                    if (y < size.height) {
                        drawLine(
                            color = darkLine,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.2f
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PenShortcutsHelpDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Stylus Gestures & Shortcuts") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("• Pen only: swipe with one finger to scroll, or use two fingers to pan or zoom. Choose Type to tap text and cards. The next pen contact locks touch again.")
                Text("• Double-tap ink or preview bar: Convert handwriting to text (or solve equation in Math mode).")
                Text("• Draw mode: Freehand sketches preserved separately from handwriting-to-text OCR.")
                Text("• Pen → Ink gestures: circle ink to select or scratch across ink to erase whole strokes. Choose Keep mark to write instead.")
                Text("• Pen Shortcuts: scratch back and forth over handwriting to erase it. Undo restores the strokes. Enable Ink gestures for confirmation. Scratch a typed word to erase it directly. In tables a scribble clears both ink and cell text.")
                Text("• Auto shapes is shared by Pen and Draw. Draw a line or close a triangle, rectangle, oval or diamond in one stroke. Lift the pen near the starting point. Pen only fits large stylus marks. Undo removes the result.")
                Text("• Move: tap the outline with the pen to delete one shape. Drag to reposition it.")
                Text("• Shapes: Line and Arrow support a ruler in page dp and a protractor measured counterclockwise from the right. Snap length every 10 dp or angle every 15°.")
                Text("• Move: drag an image or text box by its body with a pen or finger. Drag handwriting or a typed word with the pen. Choose Type to edit text.")
                Text("• Vertical line (|) over text: Insert a space between characters/words.")
                Text("• Return gesture (↓ then ←) over text: Insert a new line.")
                Text("• Write-to-Text: tap the text with your pen to set the cursor, then write. Otherwise, the first stroke chooses the nearest text position. Use a floating text box to place text anywhere.")
                Text("• Caret (^) between words: Set insertion point, then write & double-tap to insert words in between.")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Got it") }
        }
    )
}

// Guide marks belong only to the live overlay. They never enter the ink cache or undo stack.
private fun DrawScope.drawAngleGuide(preview: ShapeDrag.Result, paint: android.graphics.Paint, zoom: Float) {
    val start = preview.stroke.points.first()
    val tip = preview.stroke.points[1]
    val unit = 1.dp.toPx() / zoom.coerceAtLeast(0.01f)
    val origin = Offset(start.x, start.y)
    val end = Offset(tip.x, tip.y)
    if (preview.showProtractor) drawPageProtractor(origin, end, unit, paint)
    val length = preview.lengthDp
    if (length != null) drawPageRuler(origin, end, unit, length)
    val label = if (length == null) "${preview.angleDegrees}°" else
        "${kotlin.math.round(length * 10f) / 10f} dp  ·  ${preview.angleDegrees}°"
    paint.textSize = 13f * unit
    val half = maxOf(23f * unit, paint.measureText(label) * .5f + 9f * unit)
    // Keep the badge beside steep lines and above shallow lines, clear of the stroke.
    val midX = (start.x + tip.x) / 2f
    val midY = (start.y + tip.y) / 2f
    val steep = abs(tip.y - start.y) > abs(tip.x - start.x)
    val labelX = if (!steep) midX else if (midX < 2 * half + 18f * unit) midX + half + 18f * unit else midX - half - 18f * unit
    val labelY = if (steep) midY else if (midY < 44f * unit) midY + 30f * unit else midY - 30f * unit
    val centerX = labelX.coerceIn(half, maxOf(half, size.width - half))
    val centerY = labelY.coerceIn(13f * unit, maxOf(13f * unit, size.height - 13f * unit))
    val ink = Color(0xFF18334A)
    drawCircle(Color.White, 7f * unit, Offset(tip.x, tip.y), style = Stroke(4f * unit))
    drawCircle(ink, 7f * unit, Offset(tip.x, tip.y), style = Stroke(2f * unit))
    drawRoundRect(
        color = ink,
        topLeft = Offset(centerX - half, centerY - 12f * unit),
        size = Size(2 * half, 24f * unit),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f * unit)
    )
    drawContext.canvas.nativeCanvas.drawText(label, centerX, centerY + 4.5f * unit, paint)
}

private fun normalizePressure(raw: Float): Float {
    if (!raw.isFinite() || raw <= 0f) return 0.5f
    return raw.coerceIn(0.2f, 1.5f)
}

private fun DrawScope.drawInkStroke(stroke: InkStroke, pooledPath: Path, isDarkCanvas: Boolean = false) {
    val pts = stroke.points
    if (pts.isEmpty()) return

    val resolvedArgb = AdaptiveInkColorPolicy.resolveStrokeDisplayColor(
        stroke.colorArgb,
        isDarkCanvas,
        stroke.isHighlighter
    )
    val baseColor = Color(resolvedArgb).copy(alpha = if (stroke.isHighlighter) 0.35f else 1f)

    if (pts.size == 1) {
        val pt = pts[0]
        if (!pt.x.isFinite() || !pt.y.isFinite()) return
        val dotWidth = VariablePressureNib.computeSegmentWidth(
            baseWidth = stroke.strokeWidth,
            pressure = pt.pressure,
            isHighlighter = stroke.isHighlighter,
            isShape = stroke.isShape
        )
        drawCircle(color = baseColor, radius = dotWidth * 0.5f, center = Offset(pt.x, pt.y))
        return
    }

    if (stroke.isShape || stroke.isHighlighter) {
        pooledPath.reset()
        var started = false
        var prevX = 0f
        var prevY = 0f
        for (i in pts.indices) {
            val pt = pts[i]
            if (!pt.x.isFinite() || !pt.y.isFinite()) continue
            if (!started) {
                pooledPath.moveTo(pt.x, pt.y)
                prevX = pt.x
                prevY = pt.y
                started = true
            } else if (stroke.isShape) {
                pooledPath.lineTo(pt.x, pt.y)
                prevX = pt.x
                prevY = pt.y
            } else {
                pooledPath.quadraticTo(
                    prevX,
                    prevY,
                    (prevX + pt.x) * 0.5f,
                    (prevY + pt.y) * 0.5f
                )
                prevX = pt.x
                prevY = pt.y
            }
        }
        if (started) {
            drawPath(
                path = pooledPath,
                color = baseColor,
                style = Stroke(width = stroke.strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
        return
    }

    val segments = VariablePressureNib.buildVariablePressureSegments(stroke)
    for (segment in segments) {
        drawLine(
            color = baseColor,
            start = Offset(segment.x0, segment.y0),
            end = Offset(segment.x1, segment.y1),
            strokeWidth = segment.width,
            cap = StrokeCap.Round
        )
    }
}

internal fun isPointInTableExteriorResizeHandle(
    docX: Float,
    docY: Float,
    tableRightPx: Float,
    tableBottomPx: Float,
    handleSizePx: Float
): Boolean {
    if (!docX.isFinite() || !docY.isFinite() || !handleSizePx.isFinite() || handleSizePx <= 0f) return false
    return docX in tableRightPx..(tableRightPx + handleSizePx) &&
        docY in tableBottomPx..(tableBottomPx + handleSizePx)
}


internal fun isFreeformTextDrop(
    docX: Float,
    docY: Float,
    textPadStartPx: Float,
    textOriginYPx: Float,
    textContentHeightPx: Float,
    lineRightPx: Float,
    outsideMarginYPx: Float = 24f,
    pastLineEndMarginPx: Float = 44f
): Boolean {
    if (!docX.isFinite() || !docY.isFinite()) return false
    if (docY < textOriginYPx - outsideMarginYPx || docY > textOriginYPx + textContentHeightPx + outsideMarginYPx) {
        return true
    }
    return docX > textPadStartPx + lineRightPx + pastLineEndMarginPx
}

private fun shouldDetachTextDrop(
    layout: TextLayoutResult?,
    docX: Float,
    docY: Float,
    textPadStartPx: Float,
    textOriginYPx: Float,
    textContentHeightPx: Float
): Boolean {
    if (layout == null) return false
    val ty = (docY - textOriginYPx).coerceIn(0f, layout.size.height.toFloat().coerceAtLeast(0f))
    val lineIdx = layout.getLineForVerticalPosition(ty)
    val lineRight = runCatching { layout.getLineRight(lineIdx) }.getOrDefault(layout.size.width.toFloat())
    return isFreeformTextDrop(
        docX = docX,
        docY = docY,
        textPadStartPx = textPadStartPx,
        textOriginYPx = textOriginYPx,
        textContentHeightPx = textContentHeightPx,
        lineRightPx = lineRight
    )
}

internal fun removeTextRangeCleanly(text: String, rawStart: Int, rawEnd: Int): Pair<String, Int> {
    val s = minOf(rawStart, rawEnd).coerceIn(0, text.length)
    val e = maxOf(rawStart, rawEnd).coerceIn(0, text.length)
    if (s >= e) return text to s
    var remaining = text.removeRange(s, e)
    var newCursor = s
    if (s > 0 && s < remaining.length && remaining[s - 1] == ' ' && remaining[s] == ' ') {
        remaining = remaining.removeRange(s, s + 1)
    } else if (s > 0 && remaining[s - 1] == ' ' && (s == remaining.length || remaining[s] == '\n')) {
        remaining = remaining.removeRange(s - 1, s)
        newCursor = s - 1
    } else if (s > 0 && s < remaining.length && remaining[s - 1] == '\n' && remaining[s] == '\n') {
        remaining = remaining.removeRange(s, s + 1)
    } else if (s == 0 && remaining.startsWith('\n')) {
        remaining = remaining.removePrefix("\n")
    } else if (s == remaining.length && remaining.endsWith('\n')) {
        remaining = remaining.removeSuffix("\n")
        newCursor = remaining.length
    }
    return remaining to newCursor.coerceIn(0, remaining.length)
}

private data class ReviewSource(val math: Boolean, val preview: String? = null, val ink: List<InkStroke> = emptyList())
