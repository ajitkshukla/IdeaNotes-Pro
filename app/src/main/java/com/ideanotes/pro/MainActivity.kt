package com.ideanotes.pro

import android.Manifest
import android.app.KeyguardManager
import android.app.role.RoleManager
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.speech.SpeechRecognizer
import android.view.KeyEvent
import android.view.ViewTreeObserver
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsServiceConnection
import androidx.browser.customtabs.CustomTabsSession
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.ideanotes.pro.ai.WebAiReturn
import com.ideanotes.pro.ai.prepareWebAiPrompt
import com.ideanotes.pro.ai.WebAiService
import com.ideanotes.pro.ai.WebAiSideSheetLauncher
import com.ideanotes.pro.ai.WebAiSideSheetPolicy
import com.ideanotes.pro.cloud.DriveBackupManager
import com.ideanotes.pro.data.AttachmentType
import com.ideanotes.pro.extensions.CoreExtensionId
import com.ideanotes.pro.ink.StylusHardwareAction
import com.ideanotes.pro.ink.StylusShortcutRouter
import com.ideanotes.pro.os.WidgetNoteSnapshotStore
import com.ideanotes.pro.pdf.PdfDocumentAnnotations
import com.ideanotes.pro.pdf.PdfNoteEngine
import com.ideanotes.pro.ui.DisplayPreferencesStore
import com.ideanotes.pro.ui.EInkTone
import com.ideanotes.pro.ui.IdeaNotesScreen
import com.ideanotes.pro.ui.IdeaNotesTheme
import com.ideanotes.pro.ui.IncomingOsPayloadPolicy
import com.ideanotes.pro.ui.IncomingPayloadKind
import com.ideanotes.pro.ui.LockScreenPrivacyPolicy
import com.ideanotes.pro.ui.MultiWindowLaunchPolicy
import com.ideanotes.pro.ui.NotesViewModel
import com.ideanotes.pro.voice.ContinuousDictationController
import com.ideanotes.pro.voice.VoiceDictationHelper
import java.io.File
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val viewModel: NotesViewModel by viewModels()

    private lateinit var displayPrefs: DisplayPreferencesStore
    private var eInkMode by mutableStateOf(false)
    private var eInkTone by mutableStateOf(EInkTone.PAPER)
    private var minimalistMode by mutableStateOf(true)
    private var darkMode by mutableStateOf(true)
    private var dynamicColor by mutableStateOf(true)
    private var osHandwritingMode by mutableStateOf(true)
    private var osHandwritingAvailable by mutableStateOf(true)
    private var isLockScreenMode by mutableStateOf(false)

    private var isDefaultNotesApp by mutableStateOf(false)
    private var hardwareToggleEraserTrigger by mutableIntStateOf(0)
    private var hardwarePageTurnTrigger by mutableIntStateOf(0)
    private var hardwarePageTurnDirection by mutableIntStateOf(0)
    private var openEditorTrigger by mutableIntStateOf(0)
    private var customTabsSession: CustomTabsSession? = null
    private var customTabsConnection: CustomTabsServiceConnection? = null
    private var customTabsBound = false

    private val webAiSideSheetLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { }

    private var isDictating by mutableStateOf(false)
    private var dictationPartialText by mutableStateOf("")
    private val microphone = MicrophoneHandoff()
    private var awaitingDictationResult = false
    private var permissionRequest: MicrophoneHandoff.Request? = null
    private lateinit var continuousDictation: ContinuousDictationController

    private val roleRequestLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        refreshDefaultNotesRoleStatus()
    }

    private val captureContentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val uri = result.data?.data
            if (uri != null) {
                lifecycleScope.launch {
                    val destUri = withContext(Dispatchers.IO) {
                        copyUriToInternalCapture(uri)
                    }
                    if (destUri != null) {
                        viewModel.addAttachment(
                            AttachmentType.IMAGE,
                            destUri.toString(),
                            "Screen Capture"
                        )
                        viewModel.showStatus("Screen capture added to note.")
                    } else {
                        viewModel.showStatus("Unable to import screen capture.")
                    }
                }
            }
        }
    }

    private val dictationLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        awaitingDictationResult = false
        val spoken = VoiceDictationHelper.extractTranscript(result.resultCode, result.data)
        if (!spoken.isNullOrBlank()) {
            val formatted = VoiceDictationHelper.formatSpokenText(spoken)
            if (formatted.isNotEmpty()) {
                viewModel.commitFallbackDictation(formatted)
            }
        } else if (result.resultCode == RESULT_OK) {
            viewModel.showStatus("No speech detected. Tap the mic to try again.")
        }
    }

    private val recordAudioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val request = permissionRequest
        permissionRequest = null
        if (request != null && microphone.pending === request) {
            if (granted) {
                continueMicRequest(request)
            } else if (consumeMicRequest(request)) {
                if (request.target == MicrophoneHandoff.Target.DICTATION) {
                    launchFallbackDictation()
                } else {
                    viewModel.showStatus("To record a memo, allow microphone access in app settings.")
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        displayPrefs = DisplayPreferencesStore(this)
        eInkMode = displayPrefs.isEInkMode()
        eInkTone = displayPrefs.getEInkTone()
        minimalistMode = displayPrefs.isMinimalistMode()
        darkMode = displayPrefs.isDarkMode()
        dynamicColor = displayPrefs.isDynamicColorEnabled()
        osHandwritingMode = displayPrefs.isOsHandwritingMode()

        val initialLightSystemBars = eInkMode || !darkMode
        val initialBarStyle = if (initialLightSystemBars) {
            SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        } else {
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        }
        enableEdgeToEdge(
            statusBarStyle = initialBarStyle,
            navigationBarStyle = initialBarStyle
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        refreshDefaultNotesRoleStatus()
        refreshOsHandwritingAvailability()

        continuousDictation = ContinuousDictationController(
            context = this,
            onPartialTranscript = { partial ->
                dictationPartialText = partial
                if (isDictating && partial.isNotEmpty()) {
                    viewModel.updateDictationPartial(partial)
                }
            },
            onFinalSegment = { segment ->
                viewModel.commitDictationSegment(segment)
            },
            onListeningChanged = { active ->
                isDictating = active
                if (!active) {
                    dictationPartialText = ""
                    viewModel.endDictationSession()
                }
            },
            onError = { message ->
                viewModel.showStatus(message)
            },
            onUnavailableFallback = {
                launchFallbackDictation()
            }
        )

        setContent {
            val currentUiState by viewModel.uiState.collectAsState()
            LaunchedEffect(currentUiState.activeNoteId, currentUiState.title, currentUiState.body, isLockScreenMode) {
                if (!isLockScreenMode) {
                    val activeId = currentUiState.activeNoteId
                    if (activeId != null && activeId > 0L) {
                        WidgetNoteSnapshotStore.saveLatestNote(
                            this@MainActivity,
                            activeId,
                            currentUiState.title,
                            currentUiState.body
                        )
                    }
                }
            }

            LaunchedEffect(currentUiState.activeNoteId) {
                if (isDictating) {
                    continuousDictation.stop()
                }
            }

            IdeaNotesTheme(
                eInkMode = eInkMode,
                eInkTone = eInkTone,
                darkMode = darkMode,
                dynamicColor = dynamicColor
            ) {
                LaunchedEffect(eInkMode, darkMode) {
                    val lightSystemBars = eInkMode || !darkMode
                    val barStyle = if (lightSystemBars) {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    } else {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    }
                    enableEdgeToEdge(
                        statusBarStyle = barStyle,
                        navigationBarStyle = barStyle
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        window.isNavigationBarContrastEnforced = false
                    }
                    val insetsController = WindowCompat.getInsetsController(window, window.decorView)
                    insetsController.isAppearanceLightStatusBars = lightSystemBars
                    insetsController.isAppearanceLightNavigationBars = lightSystemBars
                }

                var isFullScreen by rememberSaveable { mutableStateOf(false) }

                LaunchedEffect(isFullScreen) {
                    val insetsController = WindowCompat.getInsetsController(window, window.decorView)
                    if (isFullScreen) {
                        insetsController.systemBarsBehavior =
                            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        insetsController.hide(WindowInsetsCompat.Type.systemBars())
                    } else {
                        insetsController.show(WindowInsetsCompat.Type.systemBars())
                    }
                }

                var selectedWebAiName by rememberSaveable { mutableStateOf(WebAiService.GEMINI.name) }
                val selectedWebAi = remember(selectedWebAiName) { WebAiService.fromName(selectedWebAiName) }
                var lastSentAiClipboardText by remember(isLockScreenMode) { mutableStateOf<String?>(null) }
                var lastDismissedClipboardText by remember(isLockScreenMode) { mutableStateOf<String?>(null) }
                var pendingAiReply by remember(isLockScreenMode) { mutableStateOf<String?>(null) }
                val webAiReturn = remember { WebAiReturn() }
                val replySave by viewModel.replySave.collectAsState()
                LaunchedEffect(replySave) {
                    val saved = replySave ?: return@LaunchedEffect
                    if (saved.completed) {
                        if (pendingAiReply == saved.reply) {
                            lastDismissedClipboardText = saved.reply
                            pendingAiReply = null
                        }
                        viewModel.consumeReplySave(saved)
                    }
                }
                val toolbarColorInt = MaterialTheme.colorScheme.surface.toArgb()

                fun launchWebAiWithOptionalPayload(
                    service: WebAiService,
                    payload: String?,
                    statusMsg: String
                ) {
                    val ready = prepareWebAiPrompt(payload) { prompt ->
                        WebAiSideSheetLauncher.copyPromptToClipboard(
                            this@MainActivity, "IdeaNotes AI Prompt", prompt
                        )
                    }
                    if (!ready) {
                        webAiReturn.cancel()
                        viewModel.showStatus("Couldn’t copy the prompt. Try again before pasting into chat.")
                        return
                    }
                    if (!payload.isNullOrBlank()) lastSentAiClipboardText = payload.trim()
                    // Signing in alone never authorizes reading clipboard contents.
                    if (payload.isNullOrBlank()) webAiReturn.cancel()
                    else webAiReturn.start(System.currentTimeMillis())
                    val result = WebAiSideSheetLauncher.launchSideSheet(
                        context = this@MainActivity,
                        service = service,
                        toolbarColorInt = toolbarColorInt,
                        session = customTabsSession,
                        launchIntent = { intent -> webAiSideSheetLauncher.launch(intent) }
                    )
                    result.onSuccess {
                        if (!payload.isNullOrBlank()) {
                            Toast.makeText(
                                this@MainActivity,
                                "Note copied — tap Paste in ${service.shortLabel} chat.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                        viewModel.showStatus(statusMsg)
                    }.onFailure { err ->
                        webAiReturn.cancel()
                        viewModel.showStatus(
                            "Unable to open ${service.displayName}: ${err.message ?: "No browser available"}"
                        )
                    }
                }

                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    // ON_RESUME can precede window focus. Keep the original return timestamp
                    // so waiting for focus cannot admit a later clipboard change.
                    var onFocus: Runnable? = null
                    val focusListener = ViewTreeObserver.OnWindowFocusChangeListener { focused ->
                        if (focused) onFocus?.run()
                    }
                    window.decorView.viewTreeObserver.addOnWindowFocusChangeListener(focusListener)
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_PAUSE) {
                            // A second departure invalidates a deferred read from the first return.
                            onFocus = null
                            if (!webAiReturn.awaiting) webAiReturn.cancel()
                        }
                        val awaitingWebAiReturn = webAiReturn.awaiting
                        if (event == Lifecycle.Event.ON_RESUME && awaitingWebAiReturn) {
                            val trip = webAiReturn.resume(System.currentTimeMillis())
                                ?: return@LifecycleEventObserver
                            val checkReply = Runnable {
                                if (!hasWindowFocus() || !webAiReturn.consume(trip)) return@Runnable
                                onFocus = null
                                val clipText = try {
                                    val clipboard = getSystemService(ClipboardManager::class.java) ?: return@Runnable
                                    val description = clipboard.primaryClipDescription ?: return@Runnable
                                    if (!trip.accepts(description.timestamp,
                                            description.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true)
                                    ) return@Runnable
                                    val clip = clipboard.primaryClip ?: return@Runnable
                                    if (clip.description.timestamp != description.timestamp || clip.itemCount != 1 ||
                                        clip.description.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true
                                    ) return@Runnable
                                    // Do not open a URI or resolve an intent to guess at a reply.
                                    clip.getItemAt(0).text?.toString()?.trim()
                                } catch (_: SecurityException) {
                                    null
                                }
                                if (!clipText.isNullOrBlank() &&
                                    clipText != lastSentAiClipboardText &&
                                    clipText != lastDismissedClipboardText
                                ) {
                                    pendingAiReply = clipText
                                }
                            }
                            onFocus = checkReply
                            window.decorView.post(checkReply)
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        onFocus = null
                        window.decorView.viewTreeObserver.removeOnWindowFocusChangeListener(focusListener)
                        webAiReturn.cancel()
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                val imagePicker = rememberLauncherForActivityResult(
                    ActivityResultContracts.PickVisualMedia()
                ) { uri ->
                    if (uri != null) {
                        if (persistReadPermission(uri)) {
                            viewModel.addAttachment(
                                AttachmentType.IMAGE,
                                uri.toString(),
                                uri.lastPathSegment ?: "Image"
                            )
                        } else {
                            lifecycleScope.launch {
                                val copied = withContext(Dispatchers.IO) {
                                    copyUriToInternalMedia(uri, "image", "jpg")
                                }
                                if (copied != null) {
                                    val (localUri, displayName) = copied
                                    viewModel.addAttachment(
                                        AttachmentType.IMAGE,
                                        localUri.toString(),
                                        displayName
                                    )
                                } else {
                                    viewModel.showStatus("Unable to import selected image.")
                                }
                            }
                        }
                    }
                }

                val videoPicker = rememberLauncherForActivityResult(
                    ActivityResultContracts.PickVisualMedia()
                ) { uri ->
                    if (uri != null) {
                        if (persistReadPermission(uri)) {
                            viewModel.addAttachment(
                                AttachmentType.VIDEO,
                                uri.toString(),
                                uri.lastPathSegment ?: "Video"
                            )
                        } else {
                            lifecycleScope.launch {
                                val copied = withContext(Dispatchers.IO) {
                                    copyUriToInternalMedia(uri, "video", "mp4")
                                }
                                if (copied != null) {
                                    val (localUri, displayName) = copied
                                    viewModel.addAttachment(
                                        AttachmentType.VIDEO,
                                        localUri.toString(),
                                        displayName
                                    )
                                } else {
                                    viewModel.showStatus("Unable to import selected video.")
                                }
                            }
                        }
                    }
                }

                val audioPicker = rememberLauncherForActivityResult(
                    ActivityResultContracts.GetContent()
                ) { uri ->
                    if (uri != null) {
                        lifecycleScope.launch {
                            val copied = withContext(Dispatchers.IO) {
                                copyUriToInternalAudio(uri)
                            }
                            if (copied != null) {
                                val (localUri, displayName) = copied
                                viewModel.addAttachment(
                                    AttachmentType.AUDIO,
                                    localUri.toString(),
                                    displayName
                                )
                                viewModel.showStatus("Attached audio: $displayName")
                            } else {
                                viewModel.showStatus("Unable to import audio file.")
                            }
                        }
                    }
                }

                // Zero-config Google Drive backup via Android Storage Access Framework
                val backupFileLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.CreateDocument(DriveBackupManager.BACKUP_MIME_TYPE)
                ) { uri ->
                    if (uri != null) {
                        viewModel.exportBackupToUri(uri)
                    }
                }

                var pendingRestore by remember { mutableStateOf<Uri?>(null) }
                val restoreFileLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument()
                ) { uri ->
                    pendingRestore = uri?.takeUnless { isLockScreenMode }
                }

                if (!isLockScreenMode) pendingRestore?.let { selected ->
                    AlertDialog(
                        onDismissRequest = { pendingRestore = null },
                        title = { Text("Restore this backup?") },
                        text = {
                            Text(
                                "Matching note and attachment IDs will be overwritten, even if your edits are newer. " +
                                    "Other notes stay on this device. Make a fresh backup first if you need a copy.\n\n" +
                                    "Choose a trusted IdeaNotes JSON file up to 16 MiB. " +
                                    "Linked media and PDFs still need their original files."
                            )
                        },
                        confirmButton = {
                            TextButton(
                                enabled = !currentUiState.isSyncingDrive,
                                onClick = {
                                    pendingRestore = null
                                    viewModel.importBackupFromUri(selected)
                                }
                            ) { Text("Restore") }
                        },
                        dismissButton = {
                            TextButton(onClick = { pendingRestore = null }) { Text("Cancel") }
                        }
                    )
                }

                // PDF Import (renders PDF pages as annotatable images)
                val importPdfLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        importPdfFromUri(uri)
                    }
                }

                // PDF Export (renders title, body, embedded images, and vector ink strokes)
                val exportPdfLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.CreateDocument("application/pdf")
                ) { uri ->
                    if (uri != null) {
                        val snapshot = viewModel.uiState.value
                        val attachmentsSnapshot = viewModel.activeAttachments.value
                        viewModel.showStatus("Exporting note to PDF...")
                        lifecycleScope.launch {
                            val result = withContext(Dispatchers.IO) {
                                PdfNoteEngine.exportNoteToPdf(
                                    context = this@MainActivity,
                                    destinationUri = uri,
                                    title = snapshot.title,
                                    body = snapshot.body,
                                    strokes = snapshot.strokes,
                                    attachments = attachmentsSnapshot
                                )
                            }
                            result.onSuccess {
                                viewModel.showStatus("Exported note as PDF.")
                            }.onFailure { err ->
                                viewModel.showStatus("PDF export failed: ${err.message}")
                            }
                        }
                    }
                }

                // Annotated 500+ Page PDF Export
                var pendingPdfExport by remember { mutableStateOf<Pair<File, PdfDocumentAnnotations>?>(null) }
                val exportAnnotatedPdfLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.CreateDocument("application/pdf")
                ) { uri ->
                    val exportPayload = pendingPdfExport
                    pendingPdfExport = null
                    if (uri != null && exportPayload != null) {
                        val (sourceFile, annotations) = exportPayload
                        viewModel.showStatus("Exporting annotated PDF...")
                        lifecycleScope.launch {
                            val result = withContext(Dispatchers.IO) {
                                PdfNoteEngine.exportAnnotatedPdf(
                                    context = this@MainActivity,
                                    sourcePdfFile = sourceFile,
                                    annotations = annotations,
                                    destinationUri = uri,
                                    onProgress = { exported, total ->
                                        if (exported == total || exported % 25 == 0) {
                                            viewModel.showStatus("Exporting annotated PDF ($exported / $total pages)...")
                                        }
                                    }
                                )
                            }
                            result.onSuccess { totalPages ->
                                viewModel.showStatus("Exported annotated PDF ($totalPages pages).")
                            }.onFailure { err ->
                                viewModel.showStatus("Annotated PDF export failed: ${err.message}")
                            }
                        }
                    }
                }

                val folderImporter = viewModel.folderImport
                val folderState by folderImporter.state.collectAsState()
                val folderLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocumentTree()
                ) { tree ->
                    if (tree != null && !isLockScreenMode && !isDeviceKeyguardLocked()) {
                        viewModel.readTextFolder(tree)
                    }
                }
                LaunchedEffect(isLockScreenMode) {
                    if (isLockScreenMode) folderImporter.dismiss()
                }
                // A scan may complete while locked. Re-evaluate the keyguard on resume
                // even if no other editor or folder state has changed.
                val folderLifecycle by lifecycleOwner.lifecycle.currentStateFlow.collectAsState()
                if (folderLifecycle == Lifecycle.State.RESUMED && !isLockScreenMode && !isDeviceKeyguardLocked()) {
                    folderState?.let { step ->
                        com.ideanotes.pro.ui.FolderImportDialog(step, folderImporter) {
                            !isLockScreenMode && !isDeviceKeyguardLocked() &&
                                lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                        }
                    }
                }

                val importTextLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument()
                ) { uri -> viewModel.finishTextImport(uri?.takeUnless { isLockScreenMode }) }

                val exportTextLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.CreateDocument("text/plain")
                ) { uri -> viewModel.finishTextCopy(uri?.takeUnless { isLockScreenMode }, markdown = false) }

                val exportMarkdownLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.CreateDocument("text/markdown")
                ) { uri -> viewModel.finishTextCopy(uri?.takeUnless { isLockScreenMode }, markdown = true) }

                var confirmArchive by remember(isLockScreenMode) { mutableStateOf(false) }
                val archiveLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.CreateDocument("application/zip")
                ) { uri ->
                    viewModel.finishMarkdownArchive(uri?.takeUnless { isLockScreenMode || isDeviceKeyguardLocked() })
                }

                if (confirmArchive && !isLockScreenMode) {
                    AlertDialog(
                        onDismissRequest = { confirmArchive = false },
                        title = { Text("Export all note text?") },
                        text = {
                            Text("This unencrypted ZIP contains every folder, title and text body, including notes outside the current search. Ink and attachments are excluded. Use Backup for recovery.")
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                confirmArchive = false
                                lifecycleScope.launch {
                                    if (isLockScreenMode || isDeviceKeyguardLocked()) return@launch
                                    if (!viewModel.prepareMarkdownArchive()) return@launch
                                    if (isLockScreenMode || isDeviceKeyguardLocked() ||
                                        !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                                    ) {
                                        viewModel.finishMarkdownArchive(null)
                                        return@launch
                                    }
                                    try {
                                        archiveLauncher.launch("IdeaNotes-Markdown-${System.currentTimeMillis()}.zip")
                                    } catch (_: Exception) {
                                        viewModel.finishMarkdownArchive(null)
                                        viewModel.showStatus("Could not open the file picker. Try again.")
                                    }
                                }
                            }) { Text("Choose destination") }
                        },
                        dismissButton = {
                            TextButton(onClick = { confirmArchive = false }) { Text("Cancel") }
                        }
                    )
                }

                fun exportCopy(markdown: Boolean) {
                    if (isLockScreenMode) return
                    val note = viewModel.uiState.value
                    if (!viewModel.pendingTextCopy.capture(note)) {
                        viewModel.showStatus("Open a note and finish any pending export first.")
                        return
                    }
                    try {
                        val base = suggestedExportBaseName(note.title)
                        if (markdown) exportMarkdownLauncher.launch("$base.md")
                        else exportTextLauncher.launch("$base.txt")
                    } catch (_: Exception) {
                        viewModel.pendingTextCopy.take()
                        viewModel.showStatus("Could not open the file picker. Try again.")
                    }
                }

                // Custom Extension Pack (.json) Import
                val importExtensionJsonLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        lifecycleScope.launch {
                            val result = withContext(Dispatchers.IO) {
                                runCatching {
                                    contentResolver.openInputStream(uri)
                                        ?.bufferedReader(Charsets.UTF_8)
                                        ?.use { it.readText() }
                                        ?: error("Unable to open selected extension file.")
                                }
                            }
                            result.onSuccess { raw ->
                                viewModel.importExtensionPackJson(raw)
                            }.onFailure { err ->
                                viewModel.showStatus("Extension import failed: ${err.message}")
                            }
                        }
                    }
                }

                // On-Device Local AI (.task) Model Import
                val importLocalModelTaskLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        viewModel.importLocalModelFromUri(uri)
                    }
                }

                // Sample Custom Extension Pack (.json) Export
                val exportSampleExtensionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.CreateDocument("application/json")
                ) { uri ->
                    if (uri != null) {
                        val sampleJson = viewModel.exportSampleExtensionPackJson()
                        lifecycleScope.launch {
                            val result = withContext(Dispatchers.IO) {
                                runCatching {
                                    val out = openTruncatingOutputStream(uri)
                                        ?: error("Unable to open destination file.")
                                    out.use { stream ->
                                        stream.write(sampleJson.toByteArray(Charsets.UTF_8))
                                        stream.flush()
                                    }
                                }
                            }
                            result.onSuccess {
                                viewModel.showStatus("Exported sample extension pack (.json).")
                            }.onFailure { err ->
                                viewModel.showStatus("Extension export failed: ${err.message}")
                            }
                        }
                    }
                }

                IdeaNotesScreen(
                    viewModel = viewModel,
                    openEditorTrigger = openEditorTrigger,
                    onStartDictation = {
                        if (isDictating) {
                            continuousDictation.stop()
                            viewModel.showStatus("Dictation stopped.")
                        } else {
                            requestMicrophone(MicrophoneHandoff.Target.DICTATION)
                        }
                    },
                    onPickImage = {
                        imagePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onPickVideo = {
                        videoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    onPickAudio = {
                        audioPicker.launch("audio/*")
                    },
                    onToggleRecordAudio = {
                        if (viewModel.uiState.value.isRecordingAudio) {
                            viewModel.toggleAudioRecording()
                        } else {
                            requestMicrophone(MicrophoneHandoff.Target.MEMO)
                        }
                    },
                    onBackupDrive = {
                        backupFileLauncher.launch(DriveBackupManager.suggestedBackupFilename())
                    },
                    onRestoreDrive = {
                        restoreFileLauncher.launch(DriveBackupManager.RESTORE_MIME_TYPES)
                    },
                    onImportPdf = {
                        importPdfLauncher.launch(arrayOf("application/pdf"))
                    },
                    onExportPdf = {
                        exportPdfLauncher.launch("${suggestedExportBaseName(viewModel.uiState.value.title)}.pdf")
                    },
                    onImportFolder = {
                        if (!isLockScreenMode && !isDeviceKeyguardLocked() && folderState == null) {
                            try {
                                folderLauncher.launch(null)
                            } catch (_: Exception) {
                                viewModel.showStatus("Could not open the Android folder picker.")
                            }
                        }
                    },
                    onImportText = {
                        if (!isLockScreenMode && viewModel.beginTextImport()) {
                            try {
                                importTextLauncher.launch(arrayOf("text/plain", "text/markdown", "text/x-markdown", "application/octet-stream"))
                            } catch (_: Exception) {
                                viewModel.finishTextImport(null)
                                viewModel.showStatus("Could not open the file picker. Try again.")
                            }
                        }
                    },
                    onExportText = { exportCopy(markdown = false) },
                    onExportMarkdownArchive = { if (!isLockScreenMode) confirmArchive = true },
                    onExportMarkdown = { exportCopy(markdown = true) },
                    onImportExtensionJson = {
                        importExtensionJsonLauncher.launch(arrayOf("application/json", "text/plain"))
                    },
                    onExportSampleExtensionJson = {
                        exportSampleExtensionLauncher.launch("ideanotes-study-extension.json")
                    },
                    onImportLocalModelTask = {
                        importLocalModelTaskLauncher.launch(arrayOf("*/*"))
                    },
                    isDictating = isDictating,
                    dictationPartialText = dictationPartialText,
                    eInkMode = eInkMode,
                    eInkTone = eInkTone,
                    minimalistMode = minimalistMode,
                    darkMode = darkMode,
                    onToggleDarkMode = {
                        if (eInkMode) {
                            eInkMode = false
                            displayPrefs.setEInkMode(false)
                            darkMode = false
                            displayPrefs.setDarkMode(false)
                            viewModel.showStatus("Light mode enabled.")
                        } else {
                            darkMode = !darkMode
                            displayPrefs.setDarkMode(darkMode)
                            viewModel.showStatus(if (darkMode) "Dark mode enabled." else "Light mode enabled.")
                        }
                    },
                    onToggleEInkMode = {
                        eInkMode = !eInkMode
                        displayPrefs.setEInkMode(eInkMode)
                        viewModel.showStatus(
                            if (eInkMode) {
                                "E-Ink paper mode enabled."
                            } else if (darkMode) {
                                "Obsidian Dark mode enabled."
                            } else {
                                "Light mode enabled."
                            }
                        )
                    },
                    onCycleEInkTone = {
                        eInkTone = eInkTone.next()
                        displayPrefs.setEInkTone(eInkTone)
                        viewModel.showStatus("E-Ink tone: ${eInkTone.label}")
                    },
                    onToggleMinimalistMode = {
                        minimalistMode = !minimalistMode
                        displayPrefs.setMinimalistMode(minimalistMode)
                        viewModel.showStatus(
                            if (minimalistMode) "Minimalist view enabled." else "Full toolbar view enabled."
                        )
                    },
                    isDefaultNotesApp = isDefaultNotesApp,
                    onRequestDefaultNotesRole = { requestDefaultNotesRole() },
                    onPasteClipboardImage = { pasteClipboardImage() },
                    hardwareToggleEraserTrigger = hardwareToggleEraserTrigger,
                    hardwarePageTurnTrigger = hardwarePageTurnTrigger,
                    hardwarePageTurnDirection = hardwarePageTurnDirection,
                    dynamicColor = dynamicColor,
                    onToggleDynamicColor = {
                        dynamicColor = !dynamicColor
                        displayPrefs.setDynamicColorEnabled(dynamicColor)
                        viewModel.showStatus(
                            if (dynamicColor) "Material You Dynamic Color enabled." else "Static theme palette enabled."
                        )
                    },
                    isLockScreenMode = isLockScreenMode,
                    onRequestUnlockForLibrary = { requestKeyguardUnlock() },
                    onOpenInNewWindow = { openInAdjacentWindow() },
                    onCaptureScreenForNote = { launchScreenCaptureForNote() },
                    onDropText = { dropped ->
                        viewModel.appendToBody(dropped)
                        viewModel.showStatus("Dropped text added to note.")
                    },
                    onDropImageUri = { uriStr -> importDroppedImage(Uri.parse(uriStr)) },
                    onDropPdfUri = { uriStr -> importPdfFromUri(Uri.parse(uriStr)) },
                    osHandwritingMode = osHandwritingMode,
                    onToggleOsHandwritingMode = {
                        osHandwritingMode = !osHandwritingMode
                        displayPrefs.setOsHandwritingMode(osHandwritingMode)
                        viewModel.showStatus(
                            if (osHandwritingMode) {
                                "Write-to-Text enabled — write with your pen to auto-convert into typed text."
                            } else {
                                "Draw Ink mode enabled — pen strokes stay as freeform ink."
                            }
                        )
                    },
                    osHandwritingAvailable = osHandwritingAvailable,
                    onOpenStylusSettings = { openStylusHandwritingSettings() },
                    onOpenPdfDocument = { viewModel.openPdfDocument(it) },
                    onClosePdfDocument = { viewModel.closePdfDocument() },
                    onExportAnnotatedPdf = { file, annotations ->
                        pendingPdfExport = file to annotations
                        exportAnnotatedPdfLauncher.launch(
                            "${suggestedExportBaseName(file.nameWithoutExtension)}_annotated.pdf"
                        )
                    },
                    isFullScreen = isFullScreen,
                    onToggleFullScreen = { isFullScreen = !isFullScreen },
                    onSnipPdfRegionToNote = { uri, pageNum ->
                        viewModel.addAttachment(AttachmentType.IMAGE, uri, "PDF p.$pageNum Snip")
                        viewModel.showStatus("Added PDF p.$pageNum screenshot to note.")
                    },
                    onInsertPdfTextToNote = { text, pageNum ->
                        if (text.isNotBlank()) {
                            viewModel.appendToBody("\n> [PDF p.$pageNum]\n$text\n")
                            viewModel.showStatus("Pasted PDF p.$pageNum text to note.")
                        }
                    },
                    onAccountPrompt = { service, payload ->
                        if (!isLockScreenMode) launchWebAiWithOptionalPayload(
                            service, payload,
                            if (payload == null) "Sign in on the ${service.shortLabel} site if prompted."
                            else "Prompt copied. Paste and send it in ${service.shortLabel}."
                        )
                    },
                    onPreviewAccountReply = { text ->
                        webAiReturn.cancel()
                        pendingAiReply = text
                    },
                    selectedWebAi = selectedWebAi,
                    onSelectWebAi = { service ->
                        selectedWebAiName = service.name
                    },
                    onLaunchWebAiSideSheet = { service, includeCurrentNote ->
                        selectedWebAiName = service.name
                        val payload = if (includeCurrentNote) {
                            val snap = viewModel.uiState.value
                            WebAiSideSheetPolicy.buildNotePromptClipboardPayload(snap.title, snap.body)
                        } else {
                            null
                        }
                        val statusMsg = if (!payload.isNullOrBlank()) {
                            "Note copied — tap Paste in ${service.shortLabel} (or use AI Agent in-app for direct access)."
                        } else {
                            "Opened ${service.shortLabel} side-by-side."
                        }
                        launchWebAiWithOptionalPayload(service, payload, statusMsg)
                    },
                    onAskWebAiWithPdfPage = { pdfName, pageNumber, pageText ->
                        val payload = WebAiSideSheetPolicy.buildPdfPromptClipboardPayload(
                            pdfName = pdfName,
                            pageNumber = pageNumber,
                            pageText = pageText
                        )
                        val statusMsg = if (payload.isNotBlank()) {
                            "Page $pageNumber copied — tap Paste in ${selectedWebAi.shortLabel}."
                        } else {
                            "Opened ${selectedWebAi.shortLabel} side-by-side (Page $pageNumber had no embedded text)."
                        }
                        launchWebAiWithOptionalPayload(selectedWebAi, payload.ifBlank { null }, statusMsg)
                    },
                    pendingAiReply = pendingAiReply.takeIf { replySave == null },
                    onApplyAiReplyAppend = {
                        val reply = pendingAiReply
                        if (!reply.isNullOrBlank()) {
                            viewModel.appendToBody("\n$reply\n")
                            lastDismissedClipboardText = reply
                            pendingAiReply = null
                            webAiReturn.cancel()
                            viewModel.showStatus("Appended AI reply to note.")
                        }
                    },
                    onApplyAiReplyNewNote = {
                        val reply = pendingAiReply
                        if (!reply.isNullOrBlank()) {
                            webAiReturn.cancel()
                            viewModel.createNoteFromAiReply(reply)
                        }
                    },
                    onApplyAiReplyReplace = {
                        val reply = pendingAiReply
                        if (!reply.isNullOrBlank()) {
                            viewModel.updateBody(reply)
                            lastDismissedClipboardText = reply
                            pendingAiReply = null
                            webAiReturn.cancel()
                            viewModel.showStatus("Replaced note body with AI reply.")
                        }
                    },
                    onDismissAiReply = {
                        lastDismissedClipboardText = pendingAiReply
                        pendingAiReply = null
                        webAiReturn.cancel()
                    }
                )
            }
        }

        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }
    }

    override fun onResume() {
        super.onResume()
        refreshDefaultNotesRoleStatus()
        refreshOsHandwritingAvailability()
        if (!isDeviceKeyguardLocked()) {
            isLockScreenMode = false
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val stylusProEnabled = CoreExtensionId.STYLUS_PRO.id in viewModel.enabledCoreExtensions.value
        val isPaged = viewModel.uiState.value.isPaged
        val isImeVisible = ViewCompat.getRootWindowInsets(window.decorView)
            ?.isVisible(WindowInsetsCompat.Type.ime()) == true
        val action = StylusShortcutRouter.resolveAction(
            keyCode = keyCode,
            stylusProEnabled = stylusProEnabled,
            isPagedMode = isPaged,
            isTextInputFocused = isImeVisible
        )
        return when (action) {
            StylusHardwareAction.TOGGLE_PEN_ERASER -> {
                hardwareToggleEraserTrigger++
                true
            }
            StylusHardwareAction.UNDO_STROKE -> {
                viewModel.undoStroke()
                viewModel.showStatus("Stylus button: Undo")
                true
            }
            StylusHardwareAction.NEXT_PAGE -> {
                hardwarePageTurnDirection = 1
                hardwarePageTurnTrigger++
                viewModel.showStatus("Next page")
                true
            }
            StylusHardwareAction.PREVIOUS_PAGE -> {
                hardwarePageTurnDirection = -1
                hardwarePageTurnTrigger++
                viewModel.showStatus("Previous page")
                true
            }
            null -> super.onKeyDown(keyCode, event)
        }
    }

    override fun onStart() {
        super.onStart()
        microphone.onStart()
        bindCustomTabsForSideSheet()
    }

    private fun bindCustomTabsForSideSheet() {
        if (customTabsBound) return
        val pkg = WebAiSideSheetLauncher.findInstalledChromePackage(packageManager)
            ?: CustomTabsClient.getPackageName(this, null)
            ?: return
        val connection = object : CustomTabsServiceConnection() {
            override fun onCustomTabsServiceConnected(name: ComponentName, client: CustomTabsClient) {
                client.warmup(0L)
                customTabsSession = client.newSession(null)
            }

            override fun onServiceDisconnected(name: ComponentName) {
                customTabsSession = null
            }
        }
        val bound = runCatching {
            CustomTabsClient.bindCustomTabsService(this, pkg, connection)
        }.getOrDefault(false)
        if (bound) {
            customTabsConnection = connection
            customTabsBound = true
        }
    }

    override fun onStop() {
        microphone.onStop()
        viewModel.flushAutosaveNow()
        if (::continuousDictation.isInitialized && continuousDictation.isActive) {
            continuousDictation.stop()
        }
        if (viewModel.uiState.value.isRecordingAudio) viewModel.toggleAudioRecording()
        super.onStop()
    }

    override fun onDestroy() {
        if (customTabsBound) {
            customTabsConnection?.let { conn -> runCatching { unbindService(conn) } }
            customTabsConnection = null
            customTabsSession = null
            customTabsBound = false
        }
        if (::continuousDictation.isInitialized) {
            continuousDictation.destroy()
        }
        super.onDestroy()
    }

    private fun refreshDefaultNotesRoleStatus() {
        isDefaultNotesApp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val roleManager = getSystemService(RoleManager::class.java)
            roleManager?.isRoleHeld(RoleManager.ROLE_NOTES) == true
        } else {
            false
        }
    }

    private fun refreshOsHandwritingAvailability() {
        osHandwritingAvailable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                ?.isStylusHandwritingAvailable == true
        } else {
            false
        }
    }

    private fun openStylusHandwritingSettings() {
        val opened = runCatching {
            startActivity(Intent(android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS))
        }.isSuccess
        if (!opened) {
            runCatching {
                startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
            }
        }
    }

    private fun requestDefaultNotesRole() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val roleManager = getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_NOTES)) {
                runCatching {
                    roleRequestLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_NOTES))
                }.onFailure {
                    viewModel.showStatus("Set IdeaNotes Pro as your default Notes app in Android Settings.")
                }
                return
            }
        }
        viewModel.showStatus("Set IdeaNotes Pro as your default Notes app in Android Settings.")
    }

    private fun isDeviceKeyguardLocked(): Boolean =
        getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

    private fun requestKeyguardUnlock() {
        val keyguardManager = getSystemService(KeyguardManager::class.java) ?: return
        keyguardManager.requestDismissKeyguard(
            this,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    isLockScreenMode = false
                    viewModel.showStatus("Unlocked — full library available.")
                }
            }
        )
    }

    private fun openInAdjacentWindow() {
        runCatching {
            val launchIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(MultiWindowLaunchPolicy.buildAdjacentWindowFlags())
                viewModel.uiState.value.activeNoteId?.let { activeId ->
                    putExtra(MultiWindowLaunchPolicy.EXTRA_OPEN_NOTE_ID, activeId)
                }
            }
            startActivity(launchIntent)
        }.onFailure {
            viewModel.showStatus("Multi-window launch unavailable on this display.")
        }
    }

    private fun launchScreenCaptureForNote() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val launched = runCatching {
                captureContentLauncher.launch(
                    Intent("android.intent.action.LAUNCH_CAPTURE_CONTENT_ACTIVITY_FOR_NOTE")
                )
            }.isSuccess
            if (launched) return
        }
        pasteClipboardImage()
    }

    private fun importPdfFromUri(uri: Uri) {
        viewModel.showStatus("Importing PDF document...")
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                PdfNoteEngine.importPdfDocumentFile(this@MainActivity, uri)
            }
            result.onSuccess { doc ->
                viewModel.importPdfDocument(doc.fileUri, doc.displayName, doc.pageCount)
            }.onFailure { err ->
                viewModel.showStatus("PDF import failed: ${err.message}")
            }
        }
    }

    private fun importDroppedImage(uri: Uri) {
        lifecycleScope.launch {
            val destUri = withContext(Dispatchers.IO) {
                copyUriToInternalCapture(uri)
            }
            if (destUri != null) {
                viewModel.addAttachment(
                    AttachmentType.IMAGE,
                    destUri.toString(),
                    "Dropped Image"
                )
                viewModel.showStatus("Dropped image added to note.")
            } else {
                viewModel.showStatus("Unable to import dropped image.")
            }
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        lifecycleScope.launch {
            viewModel.awaitInitialized()
            val locked = isDeviceKeyguardLocked()
            val useStylus = intent.getBooleanExtra("android.intent.extra.USE_STYLUS_MODE", false)
            val explicitNoteId = intent.getLongExtra(MultiWindowLaunchPolicy.EXTRA_OPEN_NOTE_ID, -1L)
                .takeIf { it > 0L }

            val singleStreamUri = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }) ?: intent.data

            val multiStreamUris = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
            }.orEmpty()

            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
            val resolvedMimeType = intent.type
                ?: singleStreamUri?.let { uri -> runCatching { contentResolver.getType(uri) }.getOrNull() }

            isLockScreenMode = LockScreenPrivacyPolicy.evaluate(
                action = intent.action,
                isDeviceLocked = locked,
                useStylusExtra = useStylus
            ).isolateFromVault

            val route = IncomingOsPayloadPolicy.resolveRoute(
                action = intent.action,
                mimeType = resolvedMimeType,
                hasSingleStream = singleStreamUri != null,
                hasMultipleStreams = multiStreamUris.isNotEmpty(),
                hasText = !sharedText.isNullOrEmpty(),
                explicitNoteId = explicitNoteId,
                isDeviceLocked = locked
            )

            when (route.kind) {
                IncomingPayloadKind.LOCK_SCREEN_QUICK_NOTE -> {
                    openEditorTrigger++
                    viewModel.createNewNote()
                    viewModel.showStatus("Lock-screen quick note ready.")
                }
                IncomingPayloadKind.OPEN_NOTE_ID -> {
                    openEditorTrigger++
                    route.noteId?.let { viewModel.selectNoteById(it) }
                }
                IncomingPayloadKind.CREATE_NOTE -> {
                    openEditorTrigger++
                    viewModel.createNewNote()
                    viewModel.showStatus("New quick note ready.")
                }
                IncomingPayloadKind.SHARE_TEXT -> {
                    if (!sharedText.isNullOrEmpty()) {
                        openEditorTrigger++
                        viewModel.appendToBody(sharedText)
                        viewModel.showStatus("Shared text added to note.")
                    }
                }
                IncomingPayloadKind.SHARE_SINGLE_IMAGE -> {
                    openEditorTrigger++
                    singleStreamUri?.let { streamUri ->
                        val destUri = withContext(Dispatchers.IO) {
                            copyUriToInternalCapture(streamUri)
                        }
                        if (destUri != null) {
                            viewModel.addAttachment(
                                AttachmentType.IMAGE,
                                destUri.toString(),
                                "Screenshot Capture"
                            )
                            viewModel.showStatus("Screenshot added to note canvas.")
                        } else {
                            viewModel.showStatus("Unable to import shared screenshot.")
                        }
                    }
                }
                IncomingPayloadKind.SHARE_MULTIPLE_IMAGES -> {
                    if (multiStreamUris.isNotEmpty()) {
                        openEditorTrigger++
                        var importedCount = 0
                        for (streamUri in multiStreamUris) {
                            val destUri = withContext(Dispatchers.IO) {
                                copyUriToInternalCapture(streamUri)
                            }
                            if (destUri != null) {
                                viewModel.addAttachment(
                                    AttachmentType.IMAGE,
                                    destUri.toString(),
                                    "Shared Image"
                                )
                                importedCount++
                            }
                        }
                        if (importedCount > 0) {
                            viewModel.showStatus("Added $importedCount shared images to note.")
                        } else {
                            viewModel.showStatus("Unable to import shared images.")
                        }
                    }
                }
                IncomingPayloadKind.OPEN_PDF -> {
                    openEditorTrigger++
                    singleStreamUri?.let { importPdfFromUri(it) }
                }
                IncomingPayloadKind.OPEN_MARKDOWN -> {
                    val dataUri = intent.data ?: singleStreamUri
                    if (dataUri != null) {
                        openEditorTrigger++
                        val contentResult = withContext(Dispatchers.IO) {
                            runCatching {
                                contentResolver.openInputStream(dataUri)
                                    ?.bufferedReader(Charsets.UTF_8)
                                    ?.use { it.readText() }
                                    ?: error("Unable to open text file.")
                            }
                        }
                        contentResult.onSuccess { rawText ->
                            val trimmed = rawText.trim()
                            if (trimmed.isNotEmpty()) {
                                viewModel.appendToBody(trimmed)
                                viewModel.showStatus("Imported Markdown/text file into note.")
                            } else {
                                viewModel.showStatus("Selected file was empty.")
                            }
                        }.onFailure { err ->
                            viewModel.showStatus("Failed to open text file: ${err.message}")
                        }
                    }
                }
                IncomingPayloadKind.NONE -> Unit
            }
        }
    }

    private fun pasteClipboardImage() {
        val clipboard = getSystemService(ClipboardManager::class.java)
        val clip = clipboard?.primaryClip
        if (clip == null || clip.itemCount == 0) {
            viewModel.showStatus("No image found on clipboard — take a Partial Screenshot and tap Copy.")
            return
        }
        val description = clip.description
        val hasImageMime = (0 until description.mimeTypeCount).any { idx ->
            description.getMimeType(idx).startsWith("image/")
        }
        val item = clip.getItemAt(0)
        val itemUri = item.uri
        val itemMimeType = itemUri?.let { uri -> runCatching { contentResolver.getType(uri) }.getOrNull() }
        if (itemUri != null && (hasImageMime || itemMimeType?.startsWith("image/") == true)) {
            lifecycleScope.launch {
                val destUri = withContext(Dispatchers.IO) {
                    copyUriToInternalCapture(itemUri)
                }
                if (destUri != null) {
                    viewModel.addAttachment(
                        AttachmentType.IMAGE,
                        destUri.toString(),
                        "Screenshot Capture"
                    )
                    viewModel.showStatus("Pasted screenshot onto canvas.")
                } else {
                    viewModel.showStatus("No image found on clipboard — take a Partial Screenshot and tap Copy.")
                }
            }
            return
        }
        val pastedText = item.coerceToText(this)?.toString()?.trim()
        if (!pastedText.isNullOrEmpty()) {
            viewModel.appendToBody(pastedText)
            viewModel.showStatus("Pasted text into note.")
            return
        }
        viewModel.showStatus("No image found on clipboard — take a Partial Screenshot and tap Copy.")
    }

    private fun copyUriToInternalCapture(sourceUri: Uri): Uri? = runCatching {
        val capturesDir = File(filesDir, "shared_captures").apply { mkdirs() }
        val destFile = File(capturesDir, "capture_${System.currentTimeMillis()}_${System.nanoTime()}.png")
        val input = contentResolver.openInputStream(sourceUri) ?: return null
        input.use { inStream ->
            destFile.outputStream().use { outStream ->
                inStream.copyTo(outStream)
                outStream.flush()
            }
        }
        Uri.fromFile(destFile)
    }.getOrNull()

    private fun copyUriToInternalAudio(sourceUri: Uri): Pair<Uri, String>? = runCatching {
        val displayName = contentResolver.query(
            sourceUri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIdx >= 0 && cursor.moveToFirst()) {
                cursor.getString(nameIdx)?.trim()?.takeIf { it.isNotEmpty() }
            } else {
                null
            }
        } ?: sourceUri.lastPathSegment
            ?.substringAfterLast('/')
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "Audio clip"

        val ext = displayName.substringAfterLast('.', "")
            .lowercase()
            .filter { it.isLetterOrDigit() }
            .takeIf { it.isNotEmpty() && it.length <= 8 }
            ?: "m4a"

        val audioDir = File(filesDir, "audio_notes").apply { mkdirs() }
        val destFile = File(audioDir, "audio_${System.currentTimeMillis()}_${System.nanoTime()}.$ext")
        val input = contentResolver.openInputStream(sourceUri) ?: return null
        input.use { inStream ->
            destFile.outputStream().use { outStream ->
                inStream.copyTo(outStream)
                outStream.flush()
            }
        }
        Uri.fromFile(destFile) to displayName
    }.getOrNull()

    private fun requestMicrophone(target: MicrophoneHandoff.Target) {
        if (permissionRequest != null || awaitingDictationResult) return
        val request = microphone.reserve(target, viewModel.uiState.value.activeNoteId) ?: return
        if (target == MicrophoneHandoff.Target.DICTATION) viewModel.beginDictationSession()
        if ((target == MicrophoneHandoff.Target.DICTATION && !SpeechRecognizer.isRecognitionAvailable(this)) ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        ) {
            continueMicRequest(request)
        } else {
            permissionRequest = request
            if (!microphone.launchPermission(request) {
                    recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }) {
                permissionRequest = null
                viewModel.showStatus("Could not request microphone access. Check app permissions and retry.")
            }
        }
    }

    private fun continueMicRequest(request: MicrophoneHandoff.Request) {
        if (request.noteId != viewModel.uiState.value.activeNoteId || isFinishing || isDestroyed) {
            consumeMicRequest(request)
            return
        }
        when (request.target) {
            MicrophoneHandoff.Target.DICTATION -> startContinuousDictationSafely()
            MicrophoneHandoff.Target.MEMO -> toggleVoiceMemoSafely()
        }
    }

    private fun consumeMicRequest(request: MicrophoneHandoff.Request): Boolean =
        microphone.consume(request, viewModel.uiState.value.activeNoteId) &&
            !isFinishing && !isDestroyed && !isDictating && !viewModel.uiState.value.isRecordingAudio

    private fun startContinuousDictationSafely() {
        val request = microphone.pending ?: return
        if (viewModel.uiState.value.isMarkdownPreview) {
            viewModel.toggleMarkdownPreview(false)
        }
        val wasRecording = viewModel.uiState.value.isRecordingAudio
        if (wasRecording) {
            viewModel.toggleAudioRecording()
        }
        viewModel.uiState.value.playingAudioUri?.let { playingUri ->
            viewModel.toggleAudioPlayback(playingUri)
        }
        val startAction = {
            if (viewModel.isDictationRequestCurrent()) {
                continuousDictation.start()
                if (continuousDictation.isActive) {
                    viewModel.showStatus("Dictating live — tap Done when finished.")
                }
            }
        }
        if (wasRecording) {
            window.decorView.postDelayed({
                if (consumeMicRequest(request)) startAction()
            }, 300L)
        } else if (consumeMicRequest(request)) {
            startAction()
        }
    }

    private fun toggleVoiceMemoSafely() {
        val request = microphone.pending ?: return
        if (isDictating) {
            continuousDictation.stop()
            window.decorView.postDelayed({
                if (consumeMicRequest(request)) viewModel.toggleAudioRecording()
            }, 300L)
        } else if (consumeMicRequest(request)) {
            viewModel.toggleAudioRecording()
        }
    }

    private fun launchFallbackDictation() {
        if (!viewModel.beginFallbackDictation()) return
        awaitingDictationResult = true
        runCatching {
            dictationLauncher.launch(VoiceDictationHelper.buildDictationIntent(callingPackage = packageName))
        }.onFailure {
            awaitingDictationResult = false
            viewModel.showStatus("Enable a speech recognition service in Settings, then try again.")
        }
    }

    private fun openTruncatingOutputStream(uri: Uri): OutputStream? =
        runCatching { contentResolver.openOutputStream(uri, "wt") }.getOrNull()
            ?: runCatching { contentResolver.openOutputStream(uri, "w") }.getOrNull()
            ?: contentResolver.openOutputStream(uri)

    private fun copyUriToInternalMedia(
        sourceUri: Uri,
        defaultPrefix: String,
        defaultExt: String
    ): Pair<Uri, String>? = runCatching {
        val fallbackLabel = defaultPrefix.replaceFirstChar { it.uppercase() }
        val displayName = runCatching {
            contentResolver.query(
                sourceUri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIdx >= 0 && cursor.moveToFirst()) {
                    cursor.getString(nameIdx)?.trim()?.takeIf { it.isNotEmpty() }
                } else {
                    null
                }
            }
        }.getOrNull()
            ?: sourceUri.lastPathSegment
                ?.substringAfterLast('/')
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
            ?: fallbackLabel

        val ext = displayName.substringAfterLast('.', "")
            .lowercase()
            .filter { it.isLetterOrDigit() }
            .takeIf { it.isNotEmpty() && it.length <= 8 }
            ?: defaultExt

        val mediaDir = File(filesDir, "media_attachments").apply { mkdirs() }
        val destFile = File(mediaDir, "${defaultPrefix}_${System.currentTimeMillis()}_${System.nanoTime()}.$ext")
        val input = contentResolver.openInputStream(sourceUri) ?: return null
        try {
            input.use { inStream ->
                destFile.outputStream().use { outStream ->
                    inStream.copyTo(outStream)
                    outStream.flush()
                }
            }
        } catch (t: Throwable) {
            runCatching { destFile.delete() }
            throw t
        }
        Uri.fromFile(destFile) to displayName
    }.getOrNull()

    private fun persistReadPermission(uri: Uri): Boolean = runCatching {
        contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION
        )
        true
    }.getOrDefault(false)

    private fun suggestedExportBaseName(rawTitle: String): String {
        val cleaned = rawTitle.trim()
            .replace(Regex("[^A-Za-z0-9._ -]"), "")
            .replace(Regex("\\s+"), "_")
            .take(48)
        return cleaned.ifEmpty { "IdeaNote" }
    }
}
