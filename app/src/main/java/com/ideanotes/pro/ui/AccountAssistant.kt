package com.ideanotes.pro.ui

import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPasteGo
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.ideanotes.pro.ai.*
import com.ideanotes.pro.extensions.CustomAiActionExtension

internal enum class StudyPreset(val label: String, val instruction: String) {
    QUIZ("Quiz", "Ask me one question at a time about the supplied material. Wait for my answer, give feedback, then continue for up to five questions."),
    CARDS("Flashcards", "Using only the supplied material, create up to eight flashcards. Return only one Question :: Answer pair per line, with no headings or numbering."),
    MATH("Check math", "Check each step of the supplied calculation, including units and signs. Identify the first error and show a corrected derivation. Flag ambiguous handwriting instead of guessing."),
    OUTLINE("Outline", "Turn the supplied material into a Markdown study outline with headings and short bullets. Separate open questions from confirmed facts.")
}

// Switch the leading preset while retaining any instructions or excerpt the user typed.
internal fun StudyPreset.applyToDraft(draft: String): String {
    val active = StudyPreset.entries.firstOrNull {
        draft == it.instruction || draft.startsWith(it.instruction + "\n\n")
    }
    val remainder = when {
        active == null -> draft
        active.instruction == draft -> ""
        else -> draft.drop(active.instruction.length + 2)
    }
    return if (remainder.isBlank()) instruction else "$instruction\n\n$remainder"
}

/**
 * Flexcil-style embedded in-app WebView side panel for Google Gemini, ChatGPT, Claude,
 * and Perplexity with a draggable left-edge resize handle, compact provider switcher,
 * 1-tap note copy / reply insert, file upload support, and optional Study Prompt Builder.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun AccountAssistant(
    service: WebAiService,
    onSelect: (WebAiService) -> Unit,
    question: String,
    onQuestion: (String) -> Unit,
    includeNote: Boolean,
    onInclude: (Boolean) -> Unit,
    title: String,
    body: String,
    actions: List<CustomAiActionExtension>,
    open: (WebAiService, String?) -> Unit,
    previewReply: (String) -> Unit,
    otherModels: () -> Unit,
    close: () -> Unit,
    onStatus: (String) -> Unit = {},
    onOpenSideSheet: ((WebAiService, Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    var panelWidthDp by rememberSaveable { mutableFloatStateOf(390f) }
    var serviceMenuExpanded by remember { mutableStateOf(false) }
    var showPromptTools by remember { mutableStateOf(false) }
    var showPreview by remember(service, includeNote) { mutableStateOf(false) }
    var paste by remember { mutableStateOf(false) }
    var reply by remember { mutableStateOf("") }
    var inlineStatus by remember { mutableStateOf<String?>(null) }
    var dismissGeminiAppTip by rememberSaveable { mutableStateOf(false) }
    var forceGeminiWebView by rememberSaveable { mutableStateOf(false) }
    val geminiAppInstalled = remember(context) {
        WebAiSideSheetLauncher.isGeminiAppInstalled(context.packageManager)
    }
    val launchNativeGemini: () -> Unit = {
        val notePayload = if (title.isBlank() && body.isBlank()) {
            ""
        } else {
            WebAiSideSheetPolicy.buildNotePromptClipboardPayload(title, body)
        }
        val res = WebAiSideSheetLauncher.launchGeminiAppAdjacent(context, notePayload)
        res.onSuccess { msg ->
            onStatus(msg)
            close()
        }.onFailure { err ->
            inlineStatus = err.message ?: "Could not open Gemini app."
        }
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var lastLoadedService by remember { mutableStateOf<WebAiService?>(null) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var mainFrameError by remember { mutableStateOf<String?>(null) }
    var fileUploadCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    val fileChooserLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        val cb = fileUploadCallback
        fileUploadCallback = null
        if (cb != null) {
            cb.onReceiveValue(if (uri != null) arrayOf(uri) else null)
        }
    }

    LaunchedEffect(inlineStatus) {
        if (inlineStatus != null) {
            kotlinx.coroutines.delay(2400L)
            inlineStatus = null
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            fileUploadCallback?.onReceiveValue(null)
            fileUploadCallback = null
            webViewRef?.stopLoading()
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    val payload = remember(question, title, body, includeNote) {
        accountPrompt(question, title, body, includeNote)
    }

    if (paste) {
        AlertDialog(
            onDismissRequest = { paste = false },
            title = { Text("Bring back a reply") },
            text = {
                OutlinedTextField(
                    value = reply,
                    onValueChange = { reply = it },
                    label = { Text("Paste the reply here") },
                    minLines = 3,
                    maxLines = 8
                )
            },
            confirmButton = {
                TextButton(
                    enabled = reply.isNotBlank(),
                    onClick = {
                        previewReply(reply.trim())
                        reply = ""
                        paste = false
                    }
                ) { Text("Preview") }
            },
            dismissButton = {
                TextButton(onClick = { paste = false }) { Text("Cancel") }
            }
        )
    }

    Row(modifier = Modifier.width(panelWidthDp.dp).fillMaxHeight()) {
        // Flexcil-style left-edge drag handle to resize the panel smoothly
        Box(
            modifier = Modifier
                .width(10.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        panelWidthDp = (panelWidthDp - dragAmount / density).coerceIn(280f, 620f)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(44.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
        }

        Surface(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Compact Flexcil-style header: Provider dropdown ▾ + quick actions + ×
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        TextButton(
                            onClick = { serviceMenuExpanded = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Text(
                                text = service.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = "Switch AI service",
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = serviceMenuExpanded,
                            onDismissRequest = { serviceMenuExpanded = false }
                        ) {
                            WebAiService.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = option.displayName,
                                            fontWeight = if (option == service) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        serviceMenuExpanded = false
                                        onSelect(option)
                                    }
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(if (showPromptTools) "Hide Prompt Builder" else "Study Prompt Builder…") },
                                leadingIcon = { Icon(Icons.Default.Tune, null, Modifier.size(18.dp)) },
                                onClick = {
                                    serviceMenuExpanded = false
                                    showPromptTools = !showPromptTools
                                }
                            )
                            if (geminiAppInstalled) {
                                DropdownMenuItem(
                                    text = { Text("Send Note to Gemini App") },
                                    leadingIcon = { Icon(Icons.Default.OpenInNew, null, Modifier.size(18.dp)) },
                                    onClick = {
                                        serviceMenuExpanded = false
                                        launchNativeGemini()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Pop Out in Chrome Side-Sheet") },
                                leadingIcon = { Icon(Icons.Default.OpenInNew, null, Modifier.size(18.dp)) },
                                onClick = {
                                    serviceMenuExpanded = false
                                    open(service, null)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Offline / API Key Assistant") },
                                leadingIcon = { Icon(Icons.Default.Settings, null, Modifier.size(18.dp)) },
                                onClick = {
                                    serviceMenuExpanded = false
                                    otherModels()
                                }
                            )
                        }
                    }

                    if (canGoBack) {
                        IconButton(
                            onClick = { webViewRef?.goBack() },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }

                    if (service == WebAiService.GEMINI && geminiAppInstalled) {
                        IconButton(
                            onClick = launchNativeGemini,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.OpenInNew,
                                contentDescription = "Send note to Gemini app",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            val notePayload = WebAiSideSheetPolicy.buildNotePromptClipboardPayload(title, body)
                            if (notePayload.isBlank()) {
                                inlineStatus = "No typed note text to copy yet."
                            } else {
                                val ok = WebAiSideSheetLauncher.copyPromptToClipboard(
                                    context,
                                    "IdeaNotes Note",
                                    notePayload
                                )
                                inlineStatus = if (ok) "Note copied — paste in ${service.shortLabel}." else "Could not copy note."
                            }
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy active note to clipboard",
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    if (title.isNotBlank() || body.isNotBlank()) {
                        TextButton(
                            onClick = {
                                val noteText = WebAiSideSheetPolicy.buildNotePromptClipboardPayload(title, body)
                                val ok = WebAiSideSheetLauncher.copyPromptToClipboard(
                                    context,
                                    "IdeaNotes Note",
                                    noteText
                                )
                                inlineStatus = if (ok) {
                                    "Note copied — paste in ${service.shortLabel}."
                                } else {
                                    "Could not copy note."
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text("Send", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    IconButton(
                        onClick = {
                            val clipText = runCatching {
                                val cm = context.getSystemService(ClipboardManager::class.java)
                                val desc = cm?.primaryClipDescription
                                if (desc?.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true) {
                                    null
                                } else {
                                    cm?.primaryClip?.takeIf { it.itemCount == 1 }?.getItemAt(0)?.text?.toString()?.trim()
                                }
                            }.getOrNull()
                            if (!clipText.isNullOrBlank()) {
                                previewReply(clipText)
                                inlineStatus = "Ready to insert copied reply."
                            } else {
                                paste = true
                            }
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentPasteGo,
                            contentDescription = "Insert copied reply into note",
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            mainFrameError = null
                            webViewRef?.reload()
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reload ${service.shortLabel}",
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    IconButton(
                        onClick = close,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close ${service.shortLabel}",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (loadProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { loadProgress / 100f },
                        modifier = Modifier.fillMaxWidth().height(2.dp)
                    )
                }

                if (inlineStatus != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = inlineStatus.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (service == WebAiService.GEMINI && geminiAppInstalled && !dismissGeminiAppTip) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Use signed-in Gemini app side-by-side",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            TextButton(
                                onClick = launchNativeGemini,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text("Open", style = MaterialTheme.typography.labelSmall)
                            }
                            IconButton(
                                onClick = { dismissGeminiAppTip = true },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Dismiss Gemini app tip",
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }

                // Expandable Study Prompt Builder (hidden by default so WebView fills the panel like Flexcil)
                if (showPromptTools) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                StudyPreset.entries.forEach { item ->
                                    SuggestionChip(
                                        onClick = { onQuestion(item.applyToDraft(question)) },
                                        label = { Text(item.label, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                                AiQuickAction.entries.forEach { item ->
                                    SuggestionChip(
                                        onClick = { onQuestion(item.instruction) },
                                        label = { Text(item.label, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                                actions.forEach { item ->
                                    SuggestionChip(
                                        onClick = { onQuestion(item.prompt) },
                                        label = { Text(item.label, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = question,
                                onValueChange = onQuestion,
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 2,
                                maxLines = 4,
                                label = { Text("Draft prompt for ${service.shortLabel}") }
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = includeNote, onCheckedChange = onInclude)
                                Text("Include note text", style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.weight(1f))
                                if (payload.isNotBlank() && payload.length <= MAX_WEB_PROMPT) {
                                    TextButton(onClick = { showPreview = !showPreview }) {
                                        Text(if (showPreview) "Hide" else "Preview")
                                    }
                                }
                            }
                            if (showPreview && payload.isNotBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = payload,
                                        modifier = Modifier.padding(8.dp),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            if (payload.length > MAX_WEB_PROMPT) {
                                Text(
                                    text = "Too much text (max 12,000 characters).",
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = payload.isNotBlank() && payload.length <= MAX_WEB_PROMPT,
                                    onClick = {
                                        val ok = WebAiSideSheetLauncher.copyPromptToClipboard(
                                            context,
                                            "IdeaNotes AI Prompt",
                                            payload
                                        )
                                        inlineStatus = if (ok) "Prompt copied — paste below." else "Could not copy prompt."
                                        if (ok) showPromptTools = false
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Copy Prompt") }
                                OutlinedButton(onClick = { paste = true }) { Text("Paste Reply") }
                            }
                        }
                    }
                    HorizontalDivider()
                }

                if (mainFrameError != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = mainFrameError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            TextButton(onClick = {
                                mainFrameError = null
                                webViewRef?.reload()
                            }) { Text("Retry") }
                            TextButton(onClick = { open(service, null) }) { Text("Browser") }
                        }
                    }
                }

                // Embedded WebView (for ChatGPT/Claude/Perplexity). Google blocks full Gemini chat input in WebView,
                // so default to a crisp Launch Card offering Chrome 45% Side Sheet, native Gemini split, or AI Agent mode.
                if (service == WebAiService.GEMINI && !forceGeminiWebView) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Google Gemini",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Google isolates gemini.google.com from third-party apps. Send your note straight to the Gemini App, open the Chrome Side Sheet (copies note for Paste), or use the in-app AI Notes Agent with a free API key / local model for direct read & edit.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                val hasNote = title.isNotBlank() || body.isNotBlank()
                                if (onOpenSideSheet != null) {
                                    onOpenSideSheet(WebAiService.GEMINI, hasNote)
                                } else {
                                    val notePayload = if (hasNote) {
                                        WebAiSideSheetPolicy.buildNotePromptClipboardPayload(title, body)
                                    } else null
                                    open(WebAiService.GEMINI, notePayload)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Copy Note & Open Side Sheet (45%)")
                        }
                        if (geminiAppInstalled) {
                            FilledTonalButton(
                                onClick = launchNativeGemini,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Send Note to Gemini App (50/50 Split)")
                            }
                        }
                        OutlinedButton(
                            onClick = otherModels,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("AI Notes Agent (Direct Read/Edit)")
                        }
                        TextButton(onClick = { forceGeminiWebView = true }) {
                            Text("Try embedded web view anyway", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                } else AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                databaseEnabled = true
                                loadWithOverviewMode = true
                                useWideViewPort = true
                                setSupportZoom(true)
                                builtInZoomControls = true
                                displayZoomControls = false
                                mediaPlaybackRequiresUserGesture = false
                                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            }
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = newProgress
                                }

                                override fun onShowFileChooser(
                                    webView: WebView?,
                                    filePathCallback: ValueCallback<Array<Uri>>?,
                                    fileChooserParams: FileChooserParams?
                                ): Boolean {
                                    fileUploadCallback?.onReceiveValue(null)
                                    fileUploadCallback = filePathCallback
                                    return try {
                                        val mime = fileChooserParams?.acceptTypes
                                            ?.firstOrNull { it.contains('/') }
                                            ?: "*/*"
                                        fileChooserLauncher.launch(mime)
                                        true
                                    } catch (_: Exception) {
                                        fileUploadCallback?.onReceiveValue(null)
                                        fileUploadCallback = null
                                        false
                                    }
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val url = request?.url ?: return false
                                    val scheme = url.scheme?.lowercase().orEmpty()
                                    if (scheme == "http" || scheme == "https") {
                                        return false
                                    }
                                    return try {
                                        ctx.startActivity(Intent(Intent.ACTION_VIEW, url))
                                        true
                                    } catch (_: Exception) {
                                        true
                                    }
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    canGoBack = view?.canGoBack() == true
                                    loadProgress = 100
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        mainFrameError = error?.description?.toString()
                                            ?.takeIf { it.isNotBlank() }
                                            ?: "Unable to load ${service.displayName}."
                                    }
                                }
                            }
                            webViewRef = this
                            lastLoadedService = service
                            loadUrl(service.url)
                        }
                    },
                    update = { view ->
                        if (lastLoadedService != service) {
                            lastLoadedService = service
                            mainFrameError = null
                            view.loadUrl(service.url)
                        }
                    }
                )
            }
        }
    }
}
