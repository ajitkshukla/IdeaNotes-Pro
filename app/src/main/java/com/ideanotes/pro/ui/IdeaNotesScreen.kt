package com.ideanotes.pro.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VerticalSplit
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.ViewCompact
import androidx.compose.material.icons.filled.ViewDay
import androidx.compose.material.icons.filled.ViewSidebar
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import kotlinx.coroutines.ensureActive
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ideanotes.pro.ai.LocalLlmCatalog
import com.ideanotes.pro.ai.WebAiService
import com.ideanotes.pro.ai.WebAiSideSheetLauncher
import com.ideanotes.pro.ai.WebAiSideSheetPolicy
import com.ideanotes.pro.cloud.AiBackendMode
import com.ideanotes.pro.cloud.AppSettings
import com.ideanotes.pro.cloud.AppSettingsStore
import com.ideanotes.pro.cloud.CloudAiProvider
import android.net.Uri
import com.ideanotes.pro.data.AttachmentEntity
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.pdf.PdfDocumentAnnotations
import java.io.File
import com.ideanotes.pro.data.NoteEntity
import com.ideanotes.pro.data.PaperTemplate
import com.ideanotes.pro.extensions.CoreExtensionId
import com.ideanotes.pro.knowledge.countWordsAndChars
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.lazy.rememberLazyListState
import com.ideanotes.pro.knowledge.extractWikiLinks
import com.ideanotes.pro.markdown.KnowledgeGraphDialog
import com.ideanotes.pro.markdown.MarkdownPreviewView

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IdeaNotesScreen(
    viewModel: NotesViewModel,
    onStartDictation: () -> Unit,
    onPickImage: () -> Unit,
    onPickVideo: () -> Unit,
    onPickAudio: () -> Unit,
    onToggleRecordAudio: () -> Unit,
    onBackupDrive: () -> Unit,
    onRestoreDrive: () -> Unit,
    onImportPdf: () -> Unit,
    onExportPdf: () -> Unit,
    onExportMarkdown: () -> Unit,
    onExportMarkdownArchive: () -> Unit = {},
    onImportText: () -> Unit = {},
    onImportFolder: () -> Unit = {},
    onExportText: () -> Unit = {},
    onImportExtensionJson: () -> Unit = {},
    onExportSampleExtensionJson: () -> Unit = {},
    onImportLocalModelTask: () -> Unit = {},
    isDictating: Boolean = false,
    dictationPartialText: String = "",
    eInkMode: Boolean = false,
    eInkTone: EInkTone = EInkTone.PAPER,
    darkMode: Boolean = false,
    minimalistMode: Boolean = true,
    onToggleEInkMode: () -> Unit = {},
    onCycleEInkTone: () -> Unit = {},
    onToggleDarkMode: () -> Unit = {},
    onToggleMinimalistMode: () -> Unit = {},
    isDefaultNotesApp: Boolean = false,
    onRequestDefaultNotesRole: () -> Unit = {},
    onPasteClipboardImage: () -> Unit = {},
    hardwareToggleEraserTrigger: Int = 0,
    hardwarePageTurnTrigger: Int = 0,
    hardwarePageTurnDirection: Int = 0,
    dynamicColor: Boolean = true,
    onToggleDynamicColor: () -> Unit = {},
    isLockScreenMode: Boolean = false,
    onRequestUnlockForLibrary: () -> Unit = {},
    onOpenInNewWindow: () -> Unit = {},
    onCaptureScreenForNote: () -> Unit = {},
    onDropText: (String) -> Unit = {},
    onDropImageUri: (String) -> Unit = {},
    onDropPdfUri: (String) -> Unit = {},
    osHandwritingMode: Boolean = true,
    onToggleOsHandwritingMode: () -> Unit = {},
    osHandwritingAvailable: Boolean = true,
    onOpenStylusSettings: () -> Unit = {},
    onOpenPdfDocument: (AttachmentEntity) -> Unit = {},
    onClosePdfDocument: () -> Unit = {},
    onExportAnnotatedPdf: (File, PdfDocumentAnnotations) -> Unit = { _, _ -> },
    isFullScreen: Boolean = false,
    onToggleFullScreen: () -> Unit = {},
    onSnipPdfRegionToNote: (imageUri: String, pageNumber: Int) -> Unit = { _, _ -> },
    onInsertPdfTextToNote: (text: String, pageNumber: Int) -> Unit = { _, _ -> },
    onAccountPrompt: (WebAiService, String?) -> Unit = { _, _ -> },
    onPreviewAccountReply: (String) -> Unit = {},
    selectedWebAi: WebAiService = WebAiService.GEMINI,
    onSelectWebAi: (WebAiService) -> Unit = {},
    onLaunchWebAiSideSheet: (WebAiService, Boolean) -> Unit = { _, _ -> },
    onAskWebAiWithPdfPage: (pdfName: String, pageNumber: Int, pageText: String) -> Unit = { _, _, _ -> },
    pendingAiReply: String? = null,
    onApplyAiReplyAppend: () -> Unit = {},
    onApplyAiReplyNewNote: () -> Unit = {},
    onApplyAiReplyReplace: () -> Unit = {},
    onDismissAiReply: () -> Unit = {},
    openEditorTrigger: Int = 0
) {
    val notes by viewModel.notes.collectAsState()
    val state by viewModel.uiState.collectAsState()
    val attachments by viewModel.activeAttachments.collectAsState()
    val splitReferenceAttachments by viewModel.splitReferenceAttachments.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val availableFolders by viewModel.availableFolders.collectAsState()
    val availableTags by viewModel.availableTags.collectAsState()
    val knowledgeGraph by viewModel.knowledgeGraph.collectAsState()
    val enabledCoreExtensions by viewModel.enabledCoreExtensions.collectAsState()
    val customExtensionPacks by viewModel.customExtensionPacks.collectAsState()
    val activeTemplates by viewModel.activeTemplates.collectAsState()
    val activeCustomAiActions by viewModel.activeCustomAiActions.collectAsState()
    val flashcards by viewModel.flashcards.collectAsState()
    val flashcardProgress by viewModel.flashcardProgress.collectAsState()
    val pomodoroState by viewModel.pomodoroState.collectAsState()
    val dataviewSummary by viewModel.dataviewSummary.collectAsState()
    val localLlmDownloadState by viewModel.localLlmDownloadState.collectAsState()
    val installedLocalModelIds by viewModel.installedLocalModelIds.collectAsState()
    val activeLocalModelId by viewModel.activeLocalModelId.collectAsState()

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showAiPanel by remember { mutableStateOf(false) }
    val canvasInput = remember(state.activeNoteId) { mutableStateOf(CanvasInputMode.WRITING) }
    val canType = canvasInput.value == CanvasInputMode.TYPING
    val titleFocusRequester = remember { FocusRequester() }
    val titleKeyboard = LocalSoftwareKeyboardController.current
    var requestTitleFocus by remember(state.activeNoteId) { mutableStateOf(false) }
    var titleFieldFocused by remember(state.activeNoteId) { mutableStateOf(false) }
    LaunchedEffect(canType, requestTitleFocus, isFullScreen) {
        if (!canType || isFullScreen) {
            requestTitleFocus = false
            titleFieldFocused = false
        } else if (requestTitleFocus) {
            titleFocusRequester.requestFocus()
            titleKeyboard?.show()
        }
    }
    var useAccount by rememberSaveable(settings.aiBackendMode, settings.hasCloudConfig) {
        mutableStateOf(com.ideanotes.pro.ai.useAccountByDefault(
            settings.aiBackendMode == AiBackendMode.LOCAL_ON_DEVICE, settings.hasCloudConfig
        ))
    }
    var accountQuestion by remember(state.activeNoteId, isLockScreenMode) { mutableStateOf("") }
    var includeNote by remember(state.activeNoteId, selectedWebAi, isLockScreenMode) { mutableStateOf(false) }
    var showHome by rememberSaveable { mutableStateOf(!isLockScreenMode) }
    var lastEditorTrigger by rememberSaveable { mutableStateOf(openEditorTrigger) }
    LaunchedEffect(openEditorTrigger) {
        if (openEditorTrigger != lastEditorTrigger) {
            lastEditorTrigger = openEditorTrigger
            showHome = false
        }
    }
    var lastPdfAttachmentId by rememberSaveable { mutableStateOf(state.activePdfAttachment?.id) }
    LaunchedEffect(state.activePdfAttachment?.id) {
        val currentPdfId = state.activePdfAttachment?.id
        if (currentPdfId != null && currentPdfId != lastPdfAttachmentId) {
            showHome = false
        }
        lastPdfAttachmentId = currentPdfId
    }
    var showSidebar by rememberSaveable { mutableStateOf(false) }
    var splitReferenceOnLeft by rememberSaveable { mutableStateOf(true) }
    BackHandler(enabled = state.isMarkdownPreview) {
        viewModel.toggleMarkdownPreview(false)
    }
    BackHandler(enabled = !showHome && !isLockScreenMode && !isFullScreen && !state.isMarkdownPreview) {
        if (state.activePdfAttachment != null) {
            onClosePdfDocument()
        } else {
            showHome = true
        }
    }
    var renameTarget by remember(state.activeNoteId, isLockScreenMode) { mutableStateOf<RenameTarget?>(null) }
    val ambiguousTitle by viewModel.ambiguousWikiTitle.collectAsState()
    LaunchedEffect(ambiguousTitle, isLockScreenMode) {
        if (isLockScreenMode && ambiguousTitle != null) viewModel.clearWikiChoice()
    }
    var showMentions by remember(state.activeNoteId, isLockScreenMode) { mutableStateOf(false) }
    var showLinkDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showExtensionsHub by remember { mutableStateOf(false) }
    var showFlashcards by remember { mutableStateOf(false) }
    var showDataview by remember { mutableStateOf(false) }
    var showTemplatePicker by remember { mutableStateOf(false) }
    var folderMenuExpanded by remember { mutableStateOf(false) }
    var templateMenuExpanded by remember { mutableStateOf(false) }
    var exportMenuExpanded by remember { mutableStateOf(false) }
    var moreMenuExpanded by remember { mutableStateOf(false) }
    var insertMenuExpanded by remember { mutableStateOf(false) }
    var pomodoroMenuExpanded by remember { mutableStateOf(false) }
    var pendingDelete by remember(state.activeNoteId, state.isSyncingDrive) { mutableStateOf<Long?>(null) }
    var pendingPdfRemoval by remember(state.activeNoteId) { mutableStateOf<Long?>(null) }
    var showReplaceAiReplyConfirm by remember(state.activeNoteId, pendingAiReply) { mutableStateOf(false) }
    var showBackupPrompt by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current

    LaunchedEffect(isLockScreenMode) {
        if (isLockScreenMode) {
            showHome = false
            showSidebar = false
            showAiPanel = false
        }
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)
        viewModel.clearStatus()
    }

    val search = remember(searchQuery, state.selectedFolder, state.selectedTag) {
        NoteSearch(searchQuery, state.selectedFolder, state.selectedTag)
    }
    // Ink autosaves emit a new list. Only a new search should clear the visible rows.
    val filteredNotes = if (searchQuery.isBlank() && state.selectedFolder == "All" && state.selectedTag == null) {
        notes
    } else key(search) {
        androidx.compose.runtime.produceState<List<NoteEntity>?>(null, notes) {
            if (value == null && searchQuery.isNotBlank()) kotlinx.coroutines.delay(120L)
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                notes.filter { note ->
                    ensureActive()
                    search.matches(note)
                }
            }
        }.value
    }

    val referenceNote = remember(notes, state.splitReferenceNoteId) {
        notes.firstOrNull { it.id == state.splitReferenceNoteId }
    }
    val outgoingWikiLinks = remember(state.body) { extractWikiLinks(state.body) }
    val incomingBacklinks = remember(knowledgeGraph, state.activeNoteId) {
        state.activeNoteId?.let { knowledgeGraph.backlinks[it] }.orEmpty()
    }
    val (wordCount, charCount) = remember(state.body) { countWordsAndChars(state.body) }

    val dailyNotesEnabled = CoreExtensionId.DAILY_NOTES.id in enabledCoreExtensions
    val pomodoroEnabled = CoreExtensionId.POMODORO_TIMER.id in enabledCoreExtensions
    val flashcardsEnabled = CoreExtensionId.FLASHCARDS.id in enabledCoreExtensions
    val templatesEnabled = CoreExtensionId.TEMPLATES.id in enabledCoreExtensions
    val dataviewEnabled = CoreExtensionId.DATAVIEW.id in enabledCoreExtensions

    EInkDisplaySurface(
        eInkMode = eInkMode,
        eInkTone = eInkTone,
        refreshPulseKey = "${state.activeNoteId}_${state.isPaged}"
    ) {
        if (showLinkDialog) {
            AddLinkDialog(
                onDismiss = { showLinkDialog = false },
                onConfirm = { url, label ->
                    viewModel.addAttachment(AttachmentType.LINK, url, label)
                    showLinkDialog = false
                }
            )
        }

        if (showSettingsDialog) {
            SettingsDialog(
                current = settings,
                noteCount = notes.size,
                folderCount = (availableFolders.size - 1).coerceAtLeast(1),
                eInkMode = eInkMode,
                eInkTone = eInkTone,
                darkMode = darkMode,
                dynamicColor = dynamicColor,
                minimalistMode = minimalistMode,
                osHandwritingMode = osHandwritingMode,
                osHandwritingAvailable = osHandwritingAvailable,
                isDefaultNotesApp = isDefaultNotesApp,
                pomodoroFocusMinutes = pomodoroState.effectiveFocusMinutes,
                pomodoroBreakMinutes = pomodoroState.effectiveBreakMinutes,
                onToggleDarkMode = onToggleDarkMode,
                onToggleDynamicColor = onToggleDynamicColor,
                onToggleEInkMode = onToggleEInkMode,
                onCycleEInkTone = onCycleEInkTone,
                onToggleMinimalistMode = onToggleMinimalistMode,
                onToggleOsHandwritingMode = onToggleOsHandwritingMode,
                onRequestDefaultNotesRole = onRequestDefaultNotesRole,
                onSetPomodoroCustomMinutes = { f, b -> viewModel.setPomodoroCustomMinutes(f, b) },
                onOpenExtensions = {
                    showSettingsDialog = false
                    showExtensionsHub = true
                },
                onOpenTemplates = {
                    showSettingsDialog = false
                    showTemplatePicker = true
                },
                onBackup = {
                    showSettingsDialog = false
                    showBackupPrompt = true
                },
                onRestore = {
                    showSettingsDialog = false
                    onRestoreDrive()
                },
                onExportArchive = {
                    showSettingsDialog = false
                    onExportMarkdownArchive()
                },
                onImportText = {
                    showSettingsDialog = false
                    onImportText()
                },
                useGemini = {
                    showSettingsDialog = false
                    onSelectWebAi(WebAiService.GEMINI)
                    useAccount = true
                    showAiPanel = true
                    onAccountPrompt(WebAiService.GEMINI, null)
                },
                onDismiss = { showSettingsDialog = false },
                onSave = { provider, key, model, customBaseUrl, webSearchEnabled ->
                    viewModel.updateAiSettings(provider, key, model, customBaseUrl, webSearchEnabled)
                    showSettingsDialog = false
                }
            )
        }

        if (showNewFolderDialog) {
            NewFolderDialog(
                onDismiss = { showNewFolderDialog = false },
                onConfirm = { newFolder ->
                    viewModel.updateNoteFolder(newFolder)
                    showNewFolderDialog = false
                }
            )
        }

        if (!isLockScreenMode) {
            renameTarget?.let { original ->
                RenameLinksDialog(original, notes, incomingBacklinks.size, onDismiss = { renameTarget = null }) { title ->
                    renameTarget = null
                    viewModel.renameWithLinks(original.id, original.title, title)
                }
            }
            ambiguousTitle?.let { title ->
                WikiChoiceDialog(title, notes, onDismiss = { viewModel.clearWikiChoice() }) { id ->
                    viewModel.clearWikiChoice()
                    viewModel.selectNoteById(id)
                }
            }
        }
        if (showMentions && !isLockScreenMode) {
            state.activeNoteId?.let { id ->
                MentionsDialog(notes, id, state.title, open = {
                    showMentions = false
                    viewModel.selectNoteById(it)
                }, close = { showMentions = false })
            }
        }

        if (state.showKnowledgeGraph) {
            KnowledgeGraphDialog(
                graph = knowledgeGraph,
                activeNoteId = state.activeNoteId,
                onSelectNote = { noteId ->
                    viewModel.selectNoteById(noteId)
                    viewModel.toggleKnowledgeGraph(false)
                    showHome = false
                },
                onDismiss = { viewModel.toggleKnowledgeGraph(false) }
            )
        }

        if (showExtensionsHub) {
            ExtensionsHubDialog(
                enabledCoreIds = enabledCoreExtensions,
                customPacks = customExtensionPacks,
                onToggleCoreExtension = { viewModel.toggleCoreExtension(it) },
                onToggleCustomPack = { viewModel.toggleCustomPack(it) },
                onRemoveCustomPack = { viewModel.removeCustomPack(it) },
                onInstallStarterStudyPack = { viewModel.installStarterStudyPack() },
                onImportExtensionJson = onImportExtensionJson,
                onExportSamplePackJson = onExportSampleExtensionJson,
                onDismiss = { showExtensionsHub = false },
                installedLocalModelIds = installedLocalModelIds,
                activeLocalModelId = activeLocalModelId,
                localDownloadState = localLlmDownloadState,
                customModelSizeBytes = viewModel.getInstalledLocalModelSizeBytes(LocalLlmCatalog.CUSTOM_IMPORTED_ID),
                onDownloadLocalModel = { viewModel.downloadLocalModel(it) },
                onCancelLocalModelDownload = { viewModel.cancelLocalModelDownload() },
                onSelectLocalModel = { viewModel.selectLocalModel(it) },
                onDeleteLocalModel = { viewModel.deleteLocalModel(it) },
                onImportLocalModelTask = onImportLocalModelTask,
                isDefaultNotesApp = isDefaultNotesApp,
                onRequestDefaultNotesRole = onRequestDefaultNotesRole,
                onPasteClipboardImage = onPasteClipboardImage
            )
        }

        if (showFlashcards) {
            FlashcardsStudyDialog(
                cards = flashcards,
                sm2States = flashcardProgress,
                onReviewCard = { cardId, rating -> viewModel.recordFlashcardReview(cardId, rating) },
                onGenerateWithAi = {
                    showFlashcards = false
                    showHome = false
                    showAiPanel = true
                    val instruction = "Generate 6 concise active-recall flashcards from this note formatted strictly as 'Question :: Answer', one per line."
                    if (useAccount) {
                        accountQuestion = instruction
                        includeNote = false
                    } else viewModel.askAi(instruction)
                },
                onJumpToNote = { noteId ->
                    viewModel.selectNoteById(noteId)
                    showFlashcards = false
                    showHome = false
                },
                onDismiss = { showFlashcards = false }
            )
        }

        if (showDataview) {
            DataviewDashboardDialog(
                summary = dataviewSummary,
                onOpenNote = { noteId ->
                    viewModel.selectNoteById(noteId)
                    showDataview = false
                    showHome = false
                },
                onDismiss = { showDataview = false }
            )
        }

        if (showTemplatePicker) {
            TemplatePickerDialog(
                templates = activeTemplates,
                onSelectTemplate = { template ->
                    if (showHome && !isLockScreenMode) {
                        viewModel.createNoteFromTemplate(template)
                        showHome = false
                    } else {
                        viewModel.insertTemplate(template)
                    }
                    showTemplatePicker = false
                },
                onDismiss = { showTemplatePicker = false }
            )
        }

        pendingDelete?.let { id ->
            notes.firstOrNull { it.id == id }?.let { note ->
                val title = if (id == state.activeNoteId) state.title else note.title
                ConfirmRemoval(
                    "Delete note?", title.ifBlank { "Untitled Note" },
                    "The note, handwriting and attachment links will be deleted permanently.",
                    "Delete", { pendingDelete = null }
                ) {
                    pendingDelete = null
                    viewModel.deleteNote(note)
                }
            }
        }
        pendingPdfRemoval?.let { id ->
            attachments.firstOrNull { it.id == id && it.noteId == state.activeNoteId }?.let { pdf ->
                ConfirmRemoval(
                    "Remove PDF?", pdf.label.ifBlank { "PDF document" },
                    "This removes the PDF link from this note.", "Remove", { pendingPdfRemoval = null }
                ) {
                    pendingPdfRemoval = null
                    viewModel.removeAttachment(pdf)
                }
            }
        }
        if (showBackupPrompt && !isLockScreenMode) {
            AlertDialog(
                onDismissRequest = { showBackupPrompt = false },
                title = { Text("Back up all notes") },
                text = {
                    Text(
                        "Save a new, unencrypted JSON file in a private location. The limit is 16 MiB.\n\n" +
                            "The backup includes notes, handwriting and attachment details. " +
                            "Keep separate copies of linked media and PDF files."
                    )
                },
                confirmButton = {
                    TextButton(
                        enabled = !state.isSyncingDrive,
                        onClick = {
                            showBackupPrompt = false
                            onBackupDrive()
                        }
                    ) { Text("Choose location") }
                },
                dismissButton = {
                    TextButton(onClick = { showBackupPrompt = false }) { Text("Cancel") }
                }
            )
        }

        if (showReplaceAiReplyConfirm && !pendingAiReply.isNullOrBlank()) {
            AlertDialog(
                onDismissRequest = { showReplaceAiReplyConfirm = false },
                title = { Text("Replace Note Content?") },
                text = {
                    Text("This will replace the current note body with the copied AI reply.")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showReplaceAiReplyConfirm = false
                            onApplyAiReplyReplace()
                        }
                    ) {
                        Text("Replace")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showReplaceAiReplyConfirm = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        Scaffold(
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.imePadding()
                ) { data ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(WorkspaceErgonomicsPolicy.PILL_CORNER_DP.dp),
                            color = MaterialTheme.colorScheme.inverseSurface,
                            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                            tonalElevation = if (eInkMode) 0.dp else 4.dp,
                            shadowElevation = if (eInkMode) 0.dp else 6.dp
                        ) {
                            Text(
                                text = data.visuals.message,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
        ) {
        if (showHome && !isLockScreenMode) {
            LibraryHomeScreen(
                    allNotes = notes,
                    notes = filteredNotes.orEmpty(),
                    searching = filteredNotes == null,
                    search = search,
                    activeNoteId = state.activeNoteId,
                    searchQuery = searchQuery,
                    availableFolders = availableFolders,
                    selectedFolder = state.selectedFolder,
                    availableTags = availableTags,
                    selectedTag = state.selectedTag,
                    openTasksTotal = dataviewSummary.openTasks.size,
                    isSyncingDrive = state.isSyncingDrive,
                    eInkMode = eInkMode,
                    darkMode = darkMode,
                    dailyNotesEnabled = dailyNotesEnabled,
                    templatesEnabled = templatesEnabled,
                    flashcardsEnabled = flashcardsEnabled,
                    dataviewEnabled = dataviewEnabled,
                    onSearchChange = { searchQuery = it },
                    onSelectFolder = { viewModel.selectFolderFilter(it) },
                    onSelectTag = { tag ->
                        viewModel.selectTagFilter(if (state.selectedTag == tag) null else tag)
                    },
                    onResetFilters = {
                        searchQuery = ""
                        viewModel.selectFolderFilter("All")
                        viewModel.selectTagFilter(null)
                    },
                    onResumeLastNote = { showHome = false },
                    onNewNote = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.createNewNote()
                        showHome = false
                    },
                    onImportPdf = onImportPdf,
                    onOpenDailyNote = {
                        viewModel.openOrCreateDailyNote()
                        showHome = false
                    },
                    onOpenTemplates = { showTemplatePicker = true },
                    onOpenFlashcards = { showFlashcards = true },
                    onOpenDataview = { showDataview = true },
                    onOpenGraph = { viewModel.toggleKnowledgeGraph(true) },
                    onOpenGemini = {
                        onSelectWebAi(WebAiService.GEMINI)
                        showHome = false
                        showAiPanel = true
                    },
                    onOpenExtensions = { showExtensionsHub = true },
                    onOpenSettings = { showSettingsDialog = true },
                    onBackupDrive = { showBackupPrompt = true },
                    onRestoreDrive = onRestoreDrive,
                    onToggleEInkMode = onToggleEInkMode,
                    onToggleDarkMode = onToggleDarkMode,
                    onSelectNote = { note ->
                        viewModel.selectNote(note)
                        showHome = false
                    },
                    onTogglePinNote = { viewModel.togglePinNote(it) },
                    onDeleteNote = { pendingDelete = it.id }
                )
        } else {
            AnimatedVisibility(
                visible = !isFullScreen && !isLockScreenMode && showSidebar && !state.isSplitView,
                enter = slideInHorizontally() + fadeIn(),
                exit = slideOutHorizontally() + fadeOut()
            ) {
                Row(modifier = Modifier.fillMaxHeight()) {
                NotesSidebar(
                    notes = filteredNotes.orEmpty(),
                    searching = filteredNotes == null,
                    search = search,
                    onReset = {
                        searchQuery = ""
                        viewModel.selectFolderFilter("All")
                        viewModel.selectTagFilter(null)
                    },
                    activeNoteId = state.activeNoteId,
                    searchQuery = searchQuery,
                    availableFolders = availableFolders,
                    selectedFolder = state.selectedFolder,
                    availableTags = availableTags,
                    selectedTag = state.selectedTag,
                    isSyncingDrive = state.isSyncingDrive,
                    dailyNotesEnabled = dailyNotesEnabled,
                    flashcardsEnabled = flashcardsEnabled,
                    dataviewEnabled = dataviewEnabled,
                    onSearchChange = { searchQuery = it },
                    onSelectFolder = { viewModel.selectFolderFilter(it) },
                    onSelectTag = { tag ->
                        viewModel.selectTagFilter(if (state.selectedTag == tag) null else tag)
                    },
                    onOpenExtensions = { showExtensionsHub = true },
                    onOpenDailyNote = { viewModel.openOrCreateDailyNote() },
                    onOpenFlashcards = { showFlashcards = true },
                    onOpenDataview = { showDataview = true },
                    onOpenGraph = { viewModel.toggleKnowledgeGraph(true) },
                    onNewNote = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.createNewNote()
                    },
                    onOpenSettings = { showSettingsDialog = true },
                    onSelectNote = { viewModel.selectNote(it) },
                    onTogglePinNote = { viewModel.togglePinNote(it) },
                    onDeleteNote = { pendingDelete = it.id },
                    onBackupDrive = { showBackupPrompt = true },
                    onRestoreDrive = onRestoreDrive
                )

                VerticalDivider()
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            horizontal = if (isFullScreen) 0.dp else 4.dp,
                            vertical = if (isFullScreen) 0.dp else 2.dp
                        )
                ) {
                    if (!isFullScreen) {
                        // Unified Slim Flexcil-Style Single-Row Header (~40dp) — maximizes writing space
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 40.dp)
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (!isLockScreenMode) {
                                IconButton(
                                    onClick = { showHome = true },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Home,
                                        contentDescription = "Library home",
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { showSidebar = !showSidebar },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Menu,
                                        contentDescription = "Toggle notes sidebar",
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 6.dp)
                                    .then(if (!canType) Modifier.clickable {
                                        requestTitleFocus = true
                                        canvasInput.value = CanvasInputMode.TYPING
                                    } else Modifier),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (!canType || state.title.isEmpty()) {
                                    Text(
                                        text = state.title.ifEmpty { "Tap to add a title" },
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (canType) BasicTextField(
                                    value = state.title,
                                    onValueChange = { viewModel.updateTitle(it) },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(titleFocusRequester)
                                        .onFocusChanged { focusState ->
                                            titleFieldFocused = focusState.isFocused
                                            if (focusState.isFocused) {
                                                requestTitleFocus = false
                                            }
                                        }
                                )
                            }

                            // Compact Folder chip
                            Box {
                                Surface(
                                    onClick = { folderMenuExpanded = true },
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Folder,
                                            contentDescription = "Folder",
                                            modifier = Modifier.size(13.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = state.folder,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = folderMenuExpanded,
                                    onDismissRequest = { folderMenuExpanded = false }
                                ) {
                                    availableFolders.filter { it != "All" }.forEach { folderName ->
                                        DropdownMenuItem(
                                            text = { Text(folderName) },
                                            leadingIcon = { Icon(Icons.Default.Folder, null, Modifier.size(18.dp)) },
                                            onClick = {
                                                folderMenuExpanded = false
                                                viewModel.updateNoteFolder(folderName)
                                            }
                                        )
                                    }
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("New folder...") },
                                        leadingIcon = { Icon(Icons.Default.CreateNewFolder, null, Modifier.size(18.dp)) },
                                        onClick = {
                                            folderMenuExpanded = false
                                            showNewFolderDialog = true
                                        }
                                    )
                                }
                            }

                            // + Insert dropdown (media, PDF, voice memo, links, templates, screenshot)
                            Box {
                                IconButton(
                                    onClick = { insertMenuExpanded = true },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "Insert media or attachment",
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = insertMenuExpanded,
                                    onDismissRequest = { insertMenuExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Insert Image") },
                                        leadingIcon = { Icon(Icons.Default.Image, null, Modifier.size(18.dp)) },
                                        onClick = {
                                            insertMenuExpanded = false
                                            onPickImage()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Insert Video") },
                                        leadingIcon = { Icon(Icons.Default.Videocam, null, Modifier.size(18.dp)) },
                                        onClick = {
                                            insertMenuExpanded = false
                                            onPickVideo()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Attach Audio") },
                                        leadingIcon = { Icon(Icons.Default.Audiotrack, null, Modifier.size(18.dp)) },
                                        onClick = {
                                            insertMenuExpanded = false
                                            onPickAudio()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(if (state.isRecordingAudio) "Stop Voice Memo" else "Record Voice Memo")
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (state.isRecordingAudio) Icons.Default.StopCircle else Icons.Default.Mic,
                                                contentDescription = null,
                                                tint = if (state.isRecordingAudio) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            insertMenuExpanded = false
                                            onToggleRecordAudio()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Import PDF") },
                                        leadingIcon = { Icon(Icons.Default.UploadFile, null, Modifier.size(18.dp)) },
                                        onClick = {
                                            insertMenuExpanded = false
                                            onImportPdf()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Add Link") },
                                        leadingIcon = { Icon(Icons.Default.Link, null, Modifier.size(18.dp)) },
                                        onClick = {
                                            insertMenuExpanded = false
                                            showLinkDialog = true
                                        }
                                    )
                                    if (templatesEnabled) {
                                        DropdownMenuItem(
                                            text = { Text("Smart Templates") },
                                            leadingIcon = { Icon(Icons.Default.Description, null, Modifier.size(18.dp)) },
                                            onClick = {
                                                insertMenuExpanded = false
                                                showTemplatePicker = true
                                            }
                                        )
                                    }
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Capture Screen to Note") },
                                        leadingIcon = { Icon(Icons.Default.Image, null, Modifier.size(18.dp)) },
                                        onClick = {
                                            insertMenuExpanded = false
                                            onCaptureScreenForNote()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Paste Screenshot") },
                                        leadingIcon = { Icon(Icons.Default.ContentPaste, null, Modifier.size(18.dp)) },
                                        onClick = {
                                            insertMenuExpanded = false
                                            onPasteClipboardImage()
                                        }
                                    )
                                }
                            }

                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onStartDictation()
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = if (isDictating) Icons.Default.StopCircle else Icons.Default.Mic,
                                    contentDescription = if (isDictating) "Stop dictation" else "Speech to text",
                                    tint = if (isDictating) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            }

                            IconButton(
                                onClick = { viewModel.toggleSplitView() },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VerticalSplit,
                                    contentDescription = if (state.isSplitView) "Close split view" else "Split view",
                                    tint = if (state.isSplitView) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            }

                            // Compact Pomodoro Study Timer dropdown trigger
                            if (pomodoroEnabled) {
                                Box {
                                    if (pomodoroState.isRunning) {
                                        Surface(
                                            onClick = { pomodoroMenuExpanded = true },
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Timer,
                                                    contentDescription = "Focus timer",
                                                    modifier = Modifier.size(14.dp),
                                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                                Text(
                                                    text = formatCountdown(pomodoroState.remainingSeconds),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                            }
                                        }
                                    } else {
                                        IconButton(
                                            onClick = { pomodoroMenuExpanded = true },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Timer,
                                                contentDescription = "Focus timer",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = pomodoroMenuExpanded,
                                        onDismissRequest = { pomodoroMenuExpanded = false }
                                    ) {
                                        Box(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                                            PomodoroTimerPill(
                                                onPhaseFinished = { msg -> viewModel.showStatus(msg) },
                                                state = pomodoroState,
                                                onToggleRunning = { viewModel.togglePomodoroRunning() },
                                                onToggleMode = { viewModel.togglePomodoroMode() },
                                                onReset = { viewModel.resetPomodoro() },
                                                onSetCustomMinutes = { focus, brk -> viewModel.setPomodoroCustomMinutes(focus, brk) }
                                            )
                                        }
                                    }
                                }
                            }

                            Surface(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleEInkMode()
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = if (eInkMode) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                        contentDescription = null,
                                        tint = if (eInkMode) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "E-Ink",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (eInkMode) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }

                            if (eInkMode) {
                                Surface(
                                    onClick = onCycleEInkTone,
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = eInkTone.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            IconButton(
                                onClick = onToggleDarkMode,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = if (darkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                                    contentDescription = if (darkMode) "Switch to light mode" else "Switch to dark mode",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            }

                            IconButton(
                                onClick = onToggleFullScreen,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = if (isFullScreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                    contentDescription = if (isFullScreen) "Exit full screen" else "Full screen",
                                    modifier = Modifier.size(19.dp)
                                )
                            }

                            // 1-tap exit from Markdown Preview back to the canvas editor
                            if (state.isMarkdownPreview) {
                                Surface(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.toggleMarkdownPreview(false)
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.EditNote,
                                            contentDescription = "Edit note",
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Edit",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            // Flexcil-style Embedded Gemini Side Panel toggle pill
                            if (!isLockScreenMode) {
                                Surface(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showAiPanel = !showAiPanel
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (showAiPanel) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = "Toggle ${selectedWebAi.displayName} panel",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = selectedWebAi.shortLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Medium,
                                            color = if (showAiPanel) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            if (!minimalistMode) {
                                IconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onLaunchWebAiSideSheet(selectedWebAi, true)
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ViewSidebar,
                                        contentDescription = "Open Web AI Side Sheet",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            Box {
                                IconButton(
                                    onClick = { moreMenuExpanded = true },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "More note options",
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                DropdownMenu(
                                    expanded = moreMenuExpanded,
                                    onDismissRequest = { moreMenuExpanded = false },
                                    modifier = Modifier.heightIn(max = 520.dp)
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "$wordCount words · $charCount chars",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        },
                                        enabled = false,
                                        onClick = {}
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Open Web AI Side Sheet") },
                                        leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = "Open Web AI Side Sheet", modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            moreMenuExpanded = false
                                            onLaunchWebAiSideSheet(selectedWebAi, true)
                                        }
                                    )
                                    if (WebAiSideSheetLauncher.isGeminiAppInstalled(context.packageManager)) {
                                        DropdownMenuItem(
                                            text = { Text("Send Note to Gemini App") },
                                            leadingIcon = { Icon(Icons.Default.OpenInFull, contentDescription = "Send Note to Gemini App", modifier = Modifier.size(18.dp)) },
                                            onClick = {
                                                moreMenuExpanded = false
                                                val payload = if (state.title.isBlank() && state.body.isBlank()) {
                                                    ""
                                                } else {
                                                    WebAiSideSheetPolicy.buildNotePromptClipboardPayload(state.title, state.body)
                                                }
                                                val res = WebAiSideSheetLauncher.launchGeminiAppAdjacent(context, payload)
                                                viewModel.showStatus(res.getOrElse { it.message ?: "Could not open Gemini app." })
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Paper: ${state.paperTemplate.label}") },
                                        leadingIcon = { Icon(Icons.Default.GridOn, null, Modifier.size(18.dp)) },
                                        onClick = {
                                            moreMenuExpanded = false
                                            templateMenuExpanded = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(if (state.isPaged) "Switch to Infinite Scroll" else "Switch to Paged Mode")
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (state.isPaged) Icons.Default.ViewDay else Icons.Default.AutoStories,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            moreMenuExpanded = false
                                            viewModel.togglePagedMode()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(if (state.isMarkdownPreview) "Edit Note" else "Markdown Preview")
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (state.isMarkdownPreview) Icons.Default.EditNote else Icons.Default.Visibility,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            moreMenuExpanded = false
                                            viewModel.toggleMarkdownPreview()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (state.isPinned) "Unpin Note" else "Pin Note") },
                                        leadingIcon = { Icon(Icons.Default.PushPin, null, Modifier.size(18.dp)) },
                                        onClick = {
                                            moreMenuExpanded = false
                                            viewModel.togglePinActiveNote()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Write-to-Text (Pen): ${if (osHandwritingMode) "On" else "Off"}") },
                                        leadingIcon = { Icon(Icons.Default.EditNote, null, Modifier.size(18.dp)) },
                                        onClick = {
                                            moreMenuExpanded = false
                                            onToggleOsHandwritingMode()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Material You Dynamic Color: ${if (dynamicColor) "On" else "Off"}") },
                                        leadingIcon = { Icon(Icons.Default.Style, null, Modifier.size(18.dp)) },
                                        onClick = {
                                            moreMenuExpanded = false
                                            onToggleDynamicColor()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (minimalistMode) "Show Pen Mode Chip in Dock" else "Ultra-Minimal Dock") },
                                        leadingIcon = { Icon(Icons.Default.ViewCompact, null, Modifier.size(18.dp)) },
                                        onClick = {
                                            moreMenuExpanded = false
                                            onToggleMinimalistMode()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Open in New Window") },
                                        leadingIcon = { Icon(Icons.Default.OpenInFull, null, Modifier.size(18.dp)) },
                                        onClick = {
                                            moreMenuExpanded = false
                                            onOpenInNewWindow()
                                        }
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Import text or Markdown") },
                                        leadingIcon = { Icon(Icons.Default.UploadFile, null, Modifier.size(18.dp)) },
                                        onClick = {
                                            moreMenuExpanded = false
                                            onImportText()
                                        }
                                    )
                                    if (!isLockScreenMode) {
                                        DropdownMenuItem(
                                            text = { Text("Import text folder…") },
                                            leadingIcon = { Icon(Icons.Default.Folder, null, Modifier.size(18.dp)) },
                                            enabled = !state.isSyncingDrive && !state.isRecordingAudio,
                                            onClick = {
                                                moreMenuExpanded = false
                                                onImportFolder()
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Export plain text (.txt)") },
                                        leadingIcon = { Icon(Icons.Default.Description, null, Modifier.size(18.dp)) },
                                        onClick = {
                                            moreMenuExpanded = false
                                            onExportText()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Export PDF") },
                                        leadingIcon = { Icon(Icons.Default.PictureAsPdf, null, Modifier.size(18.dp)) },
                                        onClick = {
                                            moreMenuExpanded = false
                                            onExportPdf()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Export Markdown (.md)") },
                                        leadingIcon = { Icon(Icons.Default.Description, null, Modifier.size(18.dp)) },
                                        onClick = {
                                            moreMenuExpanded = false
                                            onExportMarkdown()
                                        }
                                    )
                                    if (!isLockScreenMode) {
                                        DropdownMenuItem(
                                            text = { Text("Export all note text (.zip)") },
                                            leadingIcon = { Icon(Icons.Default.Folder, null, Modifier.size(18.dp)) },
                                            onClick = {
                                                moreMenuExpanded = false
                                                onExportMarkdownArchive()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Unlinked mentions") },
                                            enabled = state.activeNoteId != null && state.title.isNotBlank(),
                                            leadingIcon = { Icon(Icons.Default.Search, null, Modifier.size(18.dp)) },
                                            onClick = {
                                                moreMenuExpanded = false
                                                showMentions = true
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Rename and update links") },
                                            enabled = state.activeNoteId != null && state.title.isNotBlank(),
                                            leadingIcon = { Icon(Icons.Default.EditNote, null, Modifier.size(18.dp)) },
                                            onClick = {
                                                moreMenuExpanded = false
                                                state.activeNoteId?.let { renameTarget = RenameTarget(it, state.title) }
                                            }
                                        )
                                    }
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Extensions Hub") },
                                        leadingIcon = { Icon(Icons.Default.Extension, null, Modifier.size(18.dp)) },
                                        onClick = {
                                            moreMenuExpanded = false
                                            showExtensionsHub = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("AI & App Settings") },
                                        leadingIcon = { Icon(Icons.Default.Settings, null, Modifier.size(18.dp)) },
                                        onClick = {
                                            moreMenuExpanded = false
                                            showSettingsDialog = true
                                        }
                                    )
                                }

                                DropdownMenu(
                                    expanded = templateMenuExpanded,
                                    onDismissRequest = { templateMenuExpanded = false }
                                ) {
                                    PaperTemplate.entries.forEach { template ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = template.label,
                                                    fontWeight = if (template == state.paperTemplate) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            onClick = {
                                                templateMenuExpanded = false
                                                viewModel.updatePaperTemplate(template)
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(2.dp))
                    }

                    // Main Editor Pane: Single or Side-by-Side Split View
                    val activeEditorPane: @Composable (Modifier) -> Unit = { paneModifier ->
                        val activePdf = state.activePdfAttachment
                        if (activePdf != null) {
                            val resolvedPath = Uri.parse(activePdf.uriOrUrl).path ?: activePdf.uriOrUrl
                            val pdfFile = remember(resolvedPath) { File(resolvedPath) }
                            PdfDocumentAnnotatorPane(
                                pdfFile = pdfFile,
                                displayName = activePdf.label.ifBlank { pdfFile.name },
                                onClose = onClosePdfDocument,
                                onExportAnnotatedPdf = onExportAnnotatedPdf,
                                onShowStatus = { msg -> viewModel.showStatus(msg) },
                                isFullScreen = isFullScreen,
                                onToggleFullScreen = onToggleFullScreen,
                                onSnipRegionToNote = onSnipPdfRegionToNote,
                                onInsertTextToNote = onInsertPdfTextToNote,
                                selectedWebAi = selectedWebAi,
                                onAskWebAiWithPage = { pdfName, pageNumber, pageText ->
                                    val payload = WebAiSideSheetPolicy.buildPdfPromptClipboardPayload(
                                        pdfName = pdfName,
                                        pageNumber = pageNumber,
                                        pageText = pageText
                                    )
                                    if (payload.isNotBlank()) {
                                        WebAiSideSheetLauncher.copyPromptToClipboard(
                                            context,
                                            "IdeaNotes PDF Page",
                                            payload
                                        )
                                        viewModel.showStatus("Page $pageNumber copied — paste into ${selectedWebAi.shortLabel}.")
                                    } else {
                                        viewModel.showStatus("Opened ${selectedWebAi.shortLabel} (Page $pageNumber had no embedded text).")
                                    }
                                    useAccount = true
                                    showAiPanel = true
                                },
                                pendingClipboardAiReply = pendingAiReply,
                                onConsumeClipboardAiReplyAsPdfNote = onDismissAiReply,
                                darkMode = darkMode && !eInkMode,
                                modifier = paneModifier
                            )
                        } else if (state.isMarkdownPreview) {
                            val previewObjects = remember(attachments) {
                                PreviewObjectsPolicy.extract(attachments)
                            }
                            Surface(
                                modifier = paneModifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)),
                                shape = RoundedCornerShape(12.dp),
                                tonalElevation = if (eInkMode) 0.dp else 1.dp
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                        .padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    if (state.body.isNotBlank() || previewObjects.isEmpty) {
                                        MarkdownPreviewView(
                                            markdown = state.body,
                                            onWikiLinkClick = { title ->
                                                viewModel.openOrCreateWikiLink(title)
                                                viewModel.toggleMarkdownPreview(false)
                                            },
                                            onTagClick = { tag ->
                                                viewModel.selectTagFilter(tag)
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    if (previewObjects.textBoxes.isNotEmpty()) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        Text(
                                            text = "Floating Notes (${previewObjects.textBoxes.size})",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        previewObjects.textBoxes.forEach { boxText ->
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                                border = androidx.compose.foundation.BorderStroke(
                                                    1.dp,
                                                    MaterialTheme.colorScheme.outlineVariant
                                                ),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = boxText,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.padding(14.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (previewObjects.tables.isNotEmpty()) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        Text(
                                            text = "Tables (${previewObjects.tables.size})",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        previewObjects.tables.forEach { tableItem ->
                                            val data = tableItem.data
                                            val colWidthsDp = remember(data) {
                                                List(data.cols) { col ->
                                                    val maxLen = (0 until data.rows).maxOfOrNull { row ->
                                                        data.cells.getOrNull(row)?.getOrNull(col)?.length ?: 0
                                                    } ?: 0
                                                    (maxLen * 8 + 28).coerceIn(120, 260).dp
                                                }
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState())
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .border(
                                                            1.dp,
                                                            MaterialTheme.colorScheme.outlineVariant,
                                                            RoundedCornerShape(8.dp)
                                                        )
                                                ) {
                                                    for (r in 0 until data.rows) {
                                                        val isHeader = r == 0
                                                        Row(
                                                            modifier = Modifier
                                                                .background(
                                                                    if (isHeader) {
                                                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                                                    } else {
                                                                        MaterialTheme.colorScheme.surface
                                                                    }
                                                                )
                                                        ) {
                                                            for (c in 0 until data.cols) {
                                                                val cellText = data.cells.getOrNull(r)?.getOrNull(c).orEmpty()
                                                                Box(
                                                                    modifier = Modifier
                                                                        .width(colWidthsDp[c])
                                                                        .border(
                                                                            0.5.dp,
                                                                            MaterialTheme.colorScheme.outlineVariant
                                                                        )
                                                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                                                ) {
                                                                    Text(
                                                                        text = cellText,
                                                                        style = MaterialTheme.typography.bodySmall,
                                                                        fontWeight = if (isHeader) FontWeight.SemiBold else FontWeight.Normal,
                                                                        color = MaterialTheme.colorScheme.onSurface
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
                            }
                        } else {
                            val pdfAttachments = remember(attachments) {
                                attachments.filter {
                                    it.type.equals(AttachmentType.PDF_DOCUMENT.name, ignoreCase = true)
                                }
                            }
                            Column(modifier = paneModifier) {
                                if (pdfAttachments.isNotEmpty()) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            for (att in pdfAttachments) {
                                                AssistChip(
                                                    onClick = { onOpenPdfDocument(att) },
                                                    leadingIcon = {
                                                        Icon(
                                                            imageVector = Icons.Default.PictureAsPdf,
                                                            contentDescription = "Open PDF",
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    },
                                                    label = {
                                                        Text(
                                                            text = "PDF: ${att.label}",
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    },
                                                    trailingIcon = {
                                                        IconButton(
                                                            onClick = { pendingPdfRemoval = att.id },
                                                            modifier = Modifier.size(20.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.Close,
                                                                contentDescription = "Remove PDF",
                                                                modifier = Modifier.size(14.dp)
                                                            )
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                                key(state.activeNoteId) {
                                UnifiedNoteCanvas(
                                    canvasInput = canvasInput,
                                bodyText = state.body,
                                 dictationCaretOffset = state.dictationCaretOffset.takeIf { isDictating },
                                onBodyChange = { viewModel.updateBody(it) },
                                onEditBodyIfCurrent = viewModel::editBodyIfCurrent,
                                onAppendReviewedCopy = viewModel::appendReviewedCopy,
                                onReadFraction = viewModel::recognizeFraction,
                                paperTemplate = state.paperTemplate,
                                attachments = attachments,
                                playingAudioUri = state.playingAudioUri,
                                onToggleAudio = { viewModel.toggleAudioPlayback(it) },
                                onUpdateAttachment = { viewModel.updateAttachment(it) },
                                onCropAttachment = { attachment, crop -> viewModel.cropAndSaveAttachment(attachment, crop) },
                                onDeleteAttachment = { viewModel.removeAttachment(it) },
                                onAddTextBox = { x, y -> viewModel.addTextBox(posX = x, posY = y) },
                                onAddTable = { viewModel.addCanvasTable() },
                                onAddTableAt = { x, y -> viewModel.addCanvasTable(posX = x, posY = y) },
                                onUpdateTableData = { att, data -> viewModel.updateCanvasTableData(att, data) },
                                onScribbleClearTableCell = { cx, cy, d -> viewModel.clearTableCellAt(cx, cy, d) },
                                onDetachSelectedTextToBox = { text, x, y ->
                                    viewModel.addTextBox(initialText = text, posX = x, posY = y)
                                },
                                onMergeTextBoxToNote = { box ->
                                    val boxText = box.uriOrUrl.trim()
                                    if (boxText.isNotEmpty()) {
                                        val updatedBody = if (state.body.isNotBlank()) {
                                            "${state.body}\n$boxText"
                                        } else {
                                            boxText
                                        }
                                        viewModel.updateBody(updatedBody)
                                    }
                                    viewModel.removeAttachment(box)
                                    viewModel.showStatus("Returned text box to note.")
                                },
                                onPointerPositionChanged = { x, y -> viewModel.updatePointerPosition(x, y) },
                                onCursorOffsetChanged = { viewModel.updateCursorOffset(it) },
                                strokes = state.strokes,
                                stylusOnlyPalmRejection = state.stylusOnlyPalmRejection,
                                livePreview = state.liveHandwritingPreview,
                                mathSolutionPreview = state.mathSolutionPreview,
                                isPreviewLoading = state.isPreviewLoading,
                                isConverting = state.isConvertingHandwriting,
                                canUndo = state.canUndo,
                                canRedo = state.canRedo,
                                onTogglePalmRejection = { viewModel.togglePalmRejection() },
                                onStrokeCompleted = { viewModel.addStroke(it) },
                                onEraseAt = { x, y, r -> viewModel.eraseAt(x, y, r) },
                                onBeginEraseTransaction = viewModel::beginEraseTransaction,
                                onEraseAtInTransaction = viewModel::eraseAtInTransaction,
                                 onPartialEraseAtInTransaction = viewModel::erasePartiallyInTransaction,
                                onEndEraseTransaction = viewModel::endEraseTransaction,
                                onEraseInBounds = { bounds -> viewModel.eraseInBounds(bounds) },
                                onFindStrokeGroup = { x, y -> viewModel.findStrokeGroupAt(x, y) },
                                onMoveStrokes = { indices, dx, dy -> viewModel.moveStrokes(indices, dx, dy) },
                                onResizeStrokes = viewModel::resizeStrokes,
                                 onRotateShapes = viewModel::rotateShapes,
                                onUndo = { viewModel.undoStroke() },
                                onRedo = { viewModel.redoStroke() },
                                onClear = { viewModel.clearStrokes() },
                                onDoubleTapConvert = { offset, isMath, targetIndices ->
                                    viewModel.commitHandwritingPreview(offset, isMath, targetIndices)
                                },
                                onAutoConvertHandwriting = { offset ->
                                    viewModel.commitHandwritingPreview(
                                        insertAtOffset = offset.target.offset,
                                        isMathMode = false,
                                        targetStrokeIndices = null,
                                        forceFreshRecognition = true,
                                        pen = offset
                                    )
                                },
                                onFindOcrClusterAt = { x, y -> viewModel.findOcrClusterAt(x, y) },
                                onKeepHandwritingAsInk = { viewModel.keepPendingHandwritingAsInk() },
                                onShowStatus = { msg -> viewModel.showStatus(msg) },
                                isPaged = state.isPaged,
                                activeNoteId = state.activeNoteId,
                                onInkGestureCurrent = viewModel::isCurrentGestureInk,
                                onDeleteSelectedStrokes = { viewModel.deleteSelectedStrokes(it) },
                                onRecolorSelectedStrokes = { indices, colorArgb ->
                                    viewModel.recolorSelectedStrokes(indices, colorArgb)
                                },
                                onDuplicateSelectedStrokes = { indices, onDone ->
                                    viewModel.duplicateSelectedStrokes(indices, onDone)
                                },
                                onConvertSelectedStrokes = { viewModel.convertSelectedStrokesToText(it) },
                                eInkMode = eInkMode,
                                eInkTone = eInkTone,
                                detectedTableLabel = state.detectedTable?.let { "Table (${it.rows} × ${it.cols})" },
                                onConvertTableToCanvas = { viewModel.convertDetectedTableToCanvasTable() },
                                onConvertTableToMarkdown = { viewModel.insertDetectedTableAsMarkdown() },
                                isPolishingHandwriting = state.isPolishingHandwriting,
                                canPolishWithAi = installedLocalModelIds.isNotEmpty() || settings.hasCloudConfig,
                                onPolishHandwritingWithAi = { density -> viewModel.polishAndInsertHandwriting(density) },
                                minimalistMode = minimalistMode,
                                darkMode = darkMode,
                                hardwareToggleEraserTrigger = hardwareToggleEraserTrigger,
                                hardwarePageTurnTrigger = hardwarePageTurnTrigger,
                                hardwarePageTurnDirection = hardwarePageTurnDirection,
                                onDropText = onDropText,
                                onDropImageUri = onDropImageUri,
                                onDropPdfUri = onDropPdfUri,
                                osHandwritingMode = osHandwritingMode,
                                onToggleOsHandwritingMode = onToggleOsHandwritingMode,
                                osHandwritingAvailable = osHandwritingAvailable,
                                onOpenStylusSettings = onOpenStylusSettings,
                                suppressBodyFocus = requestTitleFocus || titleFieldFocused,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            )
                            }
                            }
                        }
                    }

                    // Lock-Screen Privacy Quick Note Banner (above canvas so it never overlaps the ink toolbar)
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isLockScreenMode,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                onClick = onRequestUnlockForLibrary,
                                shape = RoundedCornerShape(WorkspaceErgonomicsPolicy.PILL_CORNER_DP.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                tonalElevation = if (eInkMode) 0.dp else 3.dp,
                                shadowElevation = if (eInkMode) 0.dp else 4.dp,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = "Unlock for Library",
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Lock-Screen Quick Note · Unlock for Library",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize()
                        ) {
                            val renderSplitReference: @Composable () -> Unit = {
                                SplitReferenceNotePane(
                                    allNotes = notes,
                                    referenceNote = referenceNote,
                                    referenceAttachments = splitReferenceAttachments,
                                    onSelectReferenceNote = { viewModel.selectSplitReferenceNote(it) },
                                    onSwapPanes = {
                                        splitReferenceOnLeft = !splitReferenceOnLeft
                                        viewModel.showStatus(
                                            if (splitReferenceOnLeft) "Moved reference note to left."
                                            else "Moved reference note to right."
                                        )
                                    },
                                    onMakeEditable = { viewModel.swapSplitPanes() },
                                    onCloseSplit = { viewModel.toggleSplitView() },
                                    onWikiLinkClick = { title -> viewModel.openOrCreateWikiLink(title) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                            }
                            if (state.isSplitView && splitReferenceOnLeft) {
                                renderSplitReference()
                                VerticalDivider(
                                    thickness = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            ) {
                                activeEditorPane(Modifier.fillMaxSize())
                            }
                            if (state.isSplitView && !splitReferenceOnLeft) {
                                VerticalDivider(
                                    thickness = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                                renderSplitReference()
                            }
                        }

                        // Floating Dictation Pill Overlay (floats cleanly above bottom status bar)
                        androidx.compose.animation.AnimatedVisibility(
                            visible = isDictating,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 52.dp, start = 16.dp, end = 16.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(WorkspaceErgonomicsPolicy.PILL_CORNER_DP.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                shadowElevation = if (eInkMode) 0.dp else 4.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Mic,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (dictationPartialText.isNotBlank()) {
                                            "Dictating live… $dictationPartialText"
                                        } else {
                                            "Dictating live… Speak — words insert at cursor"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    FilledTonalButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onStartDictation()
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp).semantics {
                                            contentDescription = "Stop dictation"
                                        }
                                    ) {
                                        Text("Done")
                                    }
                                }
                            }
                        }

                        // Floating Voice Memo Recording Pill Overlay (floats cleanly above bottom status bar)
                        androidx.compose.animation.AnimatedVisibility(
                            visible = state.isRecordingAudio,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 52.dp, start = 16.dp, end = 16.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(WorkspaceErgonomicsPolicy.PILL_CORNER_DP.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                shadowElevation = if (eInkMode) 0.dp else 4.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Mic,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Recording voice memo…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    FilledTonalButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onToggleRecordAudio()
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Stop & Save")
                                    }
                                }
                            }
                        }

                        // Floating Exit Full Screen Pill in Note Editor (when not in PDF annotator)
                        if (isFullScreen && state.activePdfAttachment == null) {
                            Surface(
                                onClick = onToggleFullScreen,
                                shape = RoundedCornerShape(WorkspaceErgonomicsPolicy.PILL_CORNER_DP.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                tonalElevation = if (eInkMode) 0.dp else 4.dp,
                                shadowElevation = if (eInkMode) 0.dp else 6.dp,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FullscreenExit,
                                        contentDescription = "Exit Full Screen",
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Exit Full Screen",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }

                    }

                    if (!isFullScreen && (outgoingWikiLinks.isNotEmpty() || incomingBacklinks.isNotEmpty())) {
                        Spacer(Modifier.height(6.dp))

                        // Editor Footer: Outgoing [[WikiLinks]], Incoming Backlinks, and Live Word/Char Count
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 60.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .horizontalScroll(rememberScrollState()),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (outgoingWikiLinks.isNotEmpty()) {
                                        Text(
                                            text = "Links:",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        outgoingWikiLinks.forEach { targetTitle ->
                                            AssistChip(
                                                onClick = { viewModel.openOrCreateWikiLink(targetTitle) },
                                                label = { Text("[[$targetTitle]]", style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }
                                    if (incomingBacklinks.isNotEmpty()) {
                                        Text(
                                            text = "Backlinks:",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        incomingBacklinks.forEach { sourceNote ->
                                            AssistChip(
                                                onClick = { viewModel.selectNote(sourceNote) },
                                                label = {
                                                    Text(
                                                        text = sourceNote.title.ifBlank { "Untitled" },
                                                        style = MaterialTheme.typography.labelSmall
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(14.dp))
                                                }
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = "$wordCount words · $charCount chars",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Floating "Apply AI Reply" Bridge Bar when returning from Web AI Side Sheet with copied reply
                if (!pendingAiReply.isNullOrBlank()) {
                    val previewSnippet = remember(pendingAiReply) {
                        pendingAiReply.replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        tonalElevation = 6.dp,
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(start = 16.dp, end = 64.dp, bottom = 16.dp)
                            .widthIn(max = 560.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = previewSnippet,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = onDismissAiReply,
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Dismiss AI reply",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = onApplyAiReplyAppend,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text("Append", style = MaterialTheme.typography.labelMedium)
                                }
                                OutlinedButton(
                                    onClick = onApplyAiReplyNewNote,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text("New Note", style = MaterialTheme.typography.labelMedium)
                                }
                                TextButton(
                                    onClick = { showReplaceAiReplyConfirm = true },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("Replace", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }

                // Compact Floating AI Assistant Toggle FAB at Bottom-Right (hidden while AI panel is open or locked)
                if (!showAiPanel && !isLockScreenMode) {
                    SmallFloatingActionButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showAiPanel = true
                        },
                        shape = CircleShape,
                        containerColor = if (eInkMode) {
                            MaterialTheme.colorScheme.surfaceVariant
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        contentColor = if (eInkMode) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        elevation = if (eInkMode) {
                            FloatingActionButtonDefaults.elevation(
                                defaultElevation = 0.dp,
                                pressedElevation = 0.dp,
                                focusedElevation = 0.dp,
                                hoveredElevation = 0.dp
                            )
                        } else {
                            FloatingActionButtonDefaults.elevation()
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 14.dp, bottom = 14.dp)
                            .size(42.dp)
                            .then(
                                if (eInkMode) {
                                    Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "Toggle AI Assistant",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = showAiPanel && !isLockScreenMode,
                enter = slideInHorizontally { it / 2 } + fadeIn(),
                exit = slideOutHorizontally { it / 2 } + fadeOut()
            ) {
                Row(modifier = Modifier.fillMaxHeight()) {
                VerticalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                if (useAccount) {
                    AccountAssistant(
                        service = selectedWebAi,
                        onSelect = onSelectWebAi,
                        question = accountQuestion,
                        onQuestion = { accountQuestion = it },
                        includeNote = includeNote,
                        onInclude = { includeNote = it },
                        title = state.title,
                        body = state.body,
                        actions = activeCustomAiActions,
                        open = onAccountPrompt,
                        previewReply = onPreviewAccountReply,
                        otherModels = { useAccount = false },
                        close = { showAiPanel = false },
                        onStatus = { viewModel.showStatus(it) },
                        onOpenSideSheet = onLaunchWebAiSideSheet
                    )
                } else AiAssistantPanel(
                    onAccountMode = { useAccount = true },
                    response = state.aiResponse,
                    isLoading = state.aiLoading,
                    aiError = state.aiError,
                    activeNoteId = state.activeNoteId,
                    lastPrompt = state.lastAiPrompt,
                    onAsk = { viewModel.askAi(it) },
                    onCancelRequest = { viewModel.cancelAiRequest() },
                    onRetryRequest = { viewModel.retryLastAiRequest() },
                    onDismissError = { viewModel.dismissAiError() },
                    onInsertIntoNote = { viewModel.appendToBody(it) },
                    onClose = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showAiPanel = false
                    },
                    aiBackendMode = settings.aiBackendMode,
                    hasInstalledLocalModel = installedLocalModelIds.isNotEmpty(),
                    onToggleBackendMode = {
                        val nextMode = if (settings.aiBackendMode == AiBackendMode.LOCAL_ON_DEVICE) {
                            AiBackendMode.GEMINI_CLOUD
                        } else {
                            AiBackendMode.LOCAL_ON_DEVICE
                        }
                        if (nextMode == AiBackendMode.LOCAL_ON_DEVICE && installedLocalModelIds.isEmpty()) {
                            showExtensionsHub = true
                        } else {
                            viewModel.setAiBackendMode(nextMode)
                        }
                    },
                    onOpenInstallLocalAi = { showExtensionsHub = true },
                    webSearchEnabled = settings.webSearchEnabled,
                    activeCloudProviderLabel = settings.cloudProvider.displayName,
                    activeModelLabel = if (settings.aiBackendMode == AiBackendMode.LOCAL_ON_DEVICE) {
                        activeLocalModelId?.takeIf { it.isNotBlank() }
                            ?.let { LocalLlmCatalog.formatDisplayLabel(it) }
                            .orEmpty()
                    } else {
                        settings.preferredModel
                    },
                    onToggleWebSearch = { viewModel.toggleWebSearch() },
                    onOpenAiSettings = { showSettingsDialog = true },
                    customAiActions = activeCustomAiActions,
                    selectedWebAi = selectedWebAi,
                    onSelectWebAi = onSelectWebAi,
                    onLaunchWebAiSideSheet = onLaunchWebAiSideSheet,
                    onExecuteAgentAction = { action ->
                        viewModel.executeAgentAction(action) { id -> pendingDelete = id }
                    },
                    proposedActions = state.proposedAgentActions,
                    modifier = Modifier
                        .width(320.dp)
                        .fillMaxHeight()
                )
                }
            }
        }
        }
        }
    }
}

@Composable
private fun ConfirmRemoval(
    heading: String, name: String, detail: String, action: String,
    dismiss: () -> Unit, confirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(heading) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(detail)
            }
        },
        confirmButton = {
            TextButton(onClick = confirm) { Text(action, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } }
    )
}

@Composable
private fun NewFolderDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var folderName by rememberSaveable { mutableStateOf("") }
    val reserved = folderName.trim().equals("All", ignoreCase = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move to New Folder") },
        text = {
            OutlinedTextField(
                value = folderName,
                onValueChange = { folderName = it },
                label = { Text("Folder name") },
                isError = reserved,
                supportingText = { if (reserved) Text("Choose another name. All shows every folder.") },
                placeholder = { Text("e.g., Projects, Lectures") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = folderName.trim()
                    if (trimmed.isNotEmpty()) onConfirm(trimmed)
                },
                enabled = folderName.isNotBlank() && !reserved
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsDialog(
    useGemini: () -> Unit,
    current: AppSettings,
    noteCount: Int = 0,
    folderCount: Int = 1,
    eInkMode: Boolean = false,
    eInkTone: EInkTone = EInkTone.PAPER,
    darkMode: Boolean = false,
    dynamicColor: Boolean = true,
    minimalistMode: Boolean = true,
    osHandwritingMode: Boolean = true,
    osHandwritingAvailable: Boolean = true,
    isDefaultNotesApp: Boolean = false,
    pomodoroFocusMinutes: Int = 25,
    pomodoroBreakMinutes: Int = 5,
    onToggleDarkMode: () -> Unit = {},
    onToggleDynamicColor: () -> Unit = {},
    onToggleEInkMode: () -> Unit = {},
    onCycleEInkTone: () -> Unit = {},
    onToggleMinimalistMode: () -> Unit = {},
    onToggleOsHandwritingMode: () -> Unit = {},
    onRequestDefaultNotesRole: () -> Unit = {},
    onSetPomodoroCustomMinutes: (Int, Int) -> Unit = { _, _ -> },
    onOpenExtensions: () -> Unit = {},
    onOpenTemplates: () -> Unit = {},
    onBackup: () -> Unit = {},
    onRestore: () -> Unit = {},
    onExportArchive: () -> Unit = {},
    onImportText: () -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (
        provider: CloudAiProvider,
        apiKey: String,
        model: String,
        customBaseUrl: String,
        webSearchEnabled: Boolean
    ) -> Unit
) {
    var activeTab by remember { mutableStateOf("General") }
    var selectedProvider by remember(current) { mutableStateOf(current.cloudProvider) }
    // Keep provider drafts separate and in memory only while this dialog is open.
    val providerKeys = remember(current) { androidx.compose.runtime.mutableStateMapOf(current.cloudProvider to current.geminiApiKey) }
    val apiKey = providerKeys[selectedProvider].orEmpty()
    var selectedModel by remember(current) { mutableStateOf(current.preferredModel) }
    var customBaseUrl by remember(current) { mutableStateOf(current.cloudBaseUrl) }
    var webSearchEnabled by remember(current) { mutableStateOf(current.webSearchEnabled) }
    var focusDraft by remember(pomodoroFocusMinutes) { mutableStateOf(pomodoroFocusMinutes.toString()) }
    var breakDraft by remember(pomodoroBreakMinutes) { mutableStateOf(pomodoroBreakMinutes.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Settings") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(460.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("General", "Editor", "Data", "AI").forEach { tab ->
                        FilterChip(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            label = { Text(tab) }
                        )
                    }
                }
                HorizontalDivider()

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                when (activeTab) {
                    "General" -> {
                        SettingsToggleRow("Dark Mode", "Use dark theme across Home and Editor", darkMode) { onToggleDarkMode() }
                        SettingsToggleRow("Material You Dynamic Color", "Match tablet wallpaper palette", dynamicColor) { onToggleDynamicColor() }
                        SettingsToggleRow("E-Ink Mode", "Flat contrast reading & writing theme", eInkMode) { onToggleEInkMode() }
                        if (eInkMode) {
                            OutlinedButton(onClick = onCycleEInkTone, modifier = Modifier.fillMaxWidth()) {
                                Text("E-Ink Tone: ${eInkTone.label} (Tap to cycle)")
                            }
                        }
                        SettingsToggleRow("Ultra-Minimal Dock", "Hide extra header shortcuts for more space", minimalistMode) { onToggleMinimalistMode() }
                        HorizontalDivider()
                        OutlinedButton(
                            onClick = onRequestDefaultNotesRole,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (isDefaultNotesApp) "Default Notes App: Enabled" else "Set as Default Notes App")
                        }
                        OutlinedButton(
                            onClick = onOpenExtensions,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Extensions & On-Device AI Models")
                        }
                    }

                    "Editor" -> {
                        SettingsToggleRow(
                            "OS Write-to-Text (Pen)",
                            if (osHandwritingAvailable) "System stylus handwriting IME" else "Not available on this device",
                            osHandwritingMode
                        ) { onToggleOsHandwritingMode() }
                        HorizontalDivider()
                        Text("Custom Focus Timer (Pomodoro)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = focusDraft,
                                onValueChange = { focusDraft = it.filter(Char::isDigit).take(3) },
                                label = { Text("Focus (min)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = breakDraft,
                                onValueChange = { breakDraft = it.filter(Char::isDigit).take(2) },
                                label = { Text("Break (min)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                val f = focusDraft.toIntOrNull()?.coerceIn(1, 180) ?: 25
                                val b = breakDraft.toIntOrNull()?.coerceIn(1, 60) ?: 5
                                onSetPomodoroCustomMinutes(f, b)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Apply Timer Duration") }
                        HorizontalDivider()
                        OutlinedButton(onClick = onOpenTemplates, modifier = Modifier.fillMaxWidth()) {
                            Text("Browse Smart Templates")
                        }
                    }

                    "Data" -> {
                        Text(
                            text = DisplayLabelPolicy.formatLibrarySummary(noteCount, folderCount),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = onBackup, modifier = Modifier.fillMaxWidth()) {
                            Text("Back up all notes (.json)")
                        }
                        OutlinedButton(onClick = onRestore, modifier = Modifier.fillMaxWidth()) {
                            Text("Restore Backup")
                        }
                        OutlinedButton(onClick = onExportArchive, modifier = Modifier.fillMaxWidth()) {
                            Text("Export all note text (.zip)")
                        }
                        OutlinedButton(onClick = onImportText, modifier = Modifier.fillMaxWidth()) {
                            Text("Import text or Markdown")
                        }
                    }

                    else -> {
                        Button(onClick = useGemini, modifier = Modifier.fillMaxWidth()) {
                            Text("Open Gemini / Sign in with Google")
                        }
                        Text("Use your Google account in the browser. No API key is needed. The settings below are for optional API providers.",
                            style = MaterialTheme.typography.bodySmall)
                        Text("Cloud AI Provider", style = MaterialTheme.typography.labelMedium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CloudAiProvider.entries.forEach { provider ->
                                FilterChip(
                                    selected = selectedProvider == provider,
                                    onClick = {
                                        selectedProvider = provider
                                        if (provider.freeModels.none { it.id == selectedModel }) {
                                            selectedModel = provider.defaultModel
                                        }

                                    },
                                    label = { Text(provider.displayName) }
                                )
                            }
                        }

                    Text(
                        text = selectedProvider.signupHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { providerKeys[selectedProvider] = it },
                        label = { Text("${selectedProvider.displayName} API Key") },
                        supportingText = if (!selectedProvider.requiresApiKey) {
                            { Text("Optional for local / self-hosted endpoints") }
                        } else {
                            null
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (selectedProvider != current.cloudProvider && current.geminiApiKey.isNotBlank()) {
                        Text("Saving replaces the previous provider’s key. Enter a key for this provider if needed.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    Text("Best Free Models", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        selectedProvider.freeModels.forEach { preset ->
                            FilterChip(
                                selected = selectedModel == preset.id,
                                onClick = { selectedModel = preset.id },
                                label = { Text("${preset.label} · ${preset.badge}") }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = selectedModel,
                        onValueChange = { selectedModel = it },
                        label = { Text("Model ID") },
                        placeholder = { Text(selectedProvider.defaultModel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (selectedProvider == CloudAiProvider.CUSTOM_OPENAI) {
                        OutlinedTextField(
                            value = customBaseUrl,
                            onValueChange = { customBaseUrl = it },
                            label = { Text("Base URL") },
                            placeholder = { Text(selectedProvider.defaultBaseUrl) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    HorizontalDivider()

                    SettingsToggleRow(
                        title = "Live Web Search (Local + Cloud)",
                        subtitle = "Fetches current web results before answering",
                        checked = webSearchEnabled,
                        onToggle = { webSearchEnabled = !webSearchEnabled }
                    )
                    }
                }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(selectedProvider, apiKey, selectedModel, customBaseUrl, webSearchEnabled)
                }
            ) {
                Text(if (activeTab == "AI") "Save" else "Done")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle() }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = { onToggle() }
        )
    }
}

@Composable
private fun NotesSidebar(
    searching: Boolean,
    search: NoteSearch,
    onReset: () -> Unit,
    notes: List<NoteEntity>,
    activeNoteId: Long?,
    searchQuery: String,
    availableFolders: List<String>,
    selectedFolder: String,
    availableTags: List<String>,
    selectedTag: String?,
    isSyncingDrive: Boolean,
    dailyNotesEnabled: Boolean,
    flashcardsEnabled: Boolean,
    dataviewEnabled: Boolean,
    onSearchChange: (String) -> Unit,
    onSelectFolder: (String) -> Unit,
    onSelectTag: (String) -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenDailyNote: () -> Unit,
    onOpenFlashcards: () -> Unit,
    onOpenDataview: () -> Unit,
    onOpenGraph: () -> Unit,
    onNewNote: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectNote: (NoteEntity) -> Unit,
    onTogglePinNote: (Long) -> Unit,
    onDeleteNote: (NoteEntity) -> Unit,
    onBackupDrive: () -> Unit,
    onRestoreDrive: () -> Unit
) {
    var searchHelp by remember { mutableStateOf(false) }
    if (searchHelp) {
        AlertDialog(
            onDismissRequest = { searchHelp = false },
            title = { Text("Search notes") },
            text = {
                Text("""Combine filters with spaces. Use quotes for phrases and a minus to exclude a word or filter.

title:"Field notes" -draft -"old copy"
folder:Trips tag:travel
body:"train ticket"
link:"Project plan"
is:pinned has:ink
has:task
has:link -has:tag
is:untitled
folder:Work/*

The /* suffix includes subfolders. Tasks match open Markdown checkboxes. Links match the target title, including links with aliases.""", modifier = Modifier.verticalScroll(rememberScrollState()))
            },
            confirmButton = { TextButton(onClick = { searchHelp = false }) { Text("Close") } }
        )
    }
    Surface(
        modifier = Modifier
            .width(304.dp)
            .fillMaxHeight(),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "IdeaNotes Pro",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(onClick = onOpenExtensions, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Default.Extension,
                        contentDescription = "Extensions",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onOpenGraph, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.Hub, contentDescription = "Knowledge Graph", modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onOpenSettings, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.Settings, contentDescription = "Settings", modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onNewNote, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.Add, contentDescription = "New note", modifier = Modifier.size(20.dp))
                }
            }

            if (dailyNotesEnabled || flashcardsEnabled || dataviewEnabled) {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (dailyNotesEnabled) {
                        AssistChip(
                            onClick = onOpenDailyNote,
                            label = { Text("Today", style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Icon(Icons.Default.Today, contentDescription = "Daily Note", modifier = Modifier.size(15.dp))
                            }
                        )
                    }
                    if (flashcardsEnabled) {
                        AssistChip(
                            onClick = onOpenFlashcards,
                            label = { Text("Cards", style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Icon(Icons.Default.Style, contentDescription = "Flashcards", modifier = Modifier.size(15.dp))
                            }
                        )
                    }
                    if (dataviewEnabled) {
                        AssistChip(
                            onClick = onOpenDataview,
                            label = { Text("Tasks", style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Icon(Icons.Default.Dashboard, contentDescription = "Dataview Tasks", modifier = Modifier.size(15.dp))
                            }
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search filters and examples",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp).clickable { searchHelp = true }.padding(6.dp)
                    )
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search notes...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Search notes" }
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Folder Filter Chips Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                availableFolders.forEach { folder ->
                    FilterChip(
                        selected = selectedFolder.equals(folder, ignoreCase = true),
                        onClick = { onSelectFolder(folder) },
                        label = { Text(folder, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            // #Tag Filter Chips Row (shown when tags exist)
            if (availableTags.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    availableTags.forEach { tag ->
                        FilterChip(
                            selected = selectedTag?.equals(tag, ignoreCase = true) == true,
                            onClick = { onSelectTag(tag) },
                            label = { Text(tag.removePrefix("#"), style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = {
                                Icon(Icons.Default.Tag, contentDescription = null, modifier = Modifier.size(14.dp))
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            val filtering = searchQuery.isNotBlank() || selectedFolder != "All" || selectedTag != null
            val listState = rememberLazyListState()
            LaunchedEffect(search) { listState.scrollToItem(0) }
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (filtering || notes.isEmpty()) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                when {
                                    searching -> "Searching…"
                                    !filtering -> "Tap + to create your first note"
                                    notes.isEmpty() -> "No matching notes"
                                    notes.size == 1 -> "1 match"
                                    else -> "${notes.size} matches"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.weight(1f)
                            )
                            if (filtering) TextButton(onClick = onReset) { Text("Reset filters") }
                        }
                    }
                }
                items(notes, key = { it.id }) { note ->
                    val isSelected = note.id == activeNoteId
                    Surface(
                        onClick = { onSelectNote(note) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth().semantics { selected = isSelected }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = note.title.ifBlank { "Untitled Note" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(4.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                                    ) {
                                        Text(
                                            text = note.folder.ifBlank { "General" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = remember(note.body, search) { search.preview(note.body) },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onTogglePinNote(note.id) },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    Icons.Default.PushPin,
                                    contentDescription = if (note.isPinned) "Unpin note" else "Pin note",
                                    tint = if (note.isPinned) {
                                        MaterialTheme.colorScheme.primary
                                    } else if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                    },
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            IconButton(
                                onClick = { onDeleteNote(note) },
                                enabled = !isSyncingDrive,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Delete ${note.title.ifBlank { "untitled note" }}",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isSyncingDrive) {
                        "Transferring…"
                    } else {
                        DisplayLabelPolicy.formatLibrarySummary(notes.size, availableFolders.size - 1)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onBackupDrive,
                    enabled = !isSyncingDrive,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudUpload,
                        contentDescription = "Back up notes to storage or Drive",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onRestoreDrive,
                    enabled = !isSyncingDrive,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudDownload,
                        contentDescription = "Restore Backup",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
