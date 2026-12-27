package com.ideanotes.pro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ideanotes.pro.ai.AiQuickAction
import com.ideanotes.pro.ai.WebAiService
import com.ideanotes.pro.ai.LocalLlmCatalog
import com.ideanotes.pro.ai.NotesAgentAction
import com.ideanotes.pro.ai.NotesAgentPolicy
import com.ideanotes.pro.cloud.AiBackendMode
import com.ideanotes.pro.extensions.CustomAiActionExtension
import com.ideanotes.pro.markdown.MarkdownPreviewView

object AiPanelLayoutPolicy {
    fun shouldShowQuickActions(isKeyboardVisible: Boolean, actionsExpanded: Boolean): Boolean =
        !isKeyboardVisible && actionsExpanded

    fun shouldShowLocalAiInstallBanner(hasInstalledLocalModel: Boolean, isKeyboardVisible: Boolean): Boolean =
        !hasInstalledLocalModel && !isKeyboardVisible

    fun shouldShowAppendButton(
        response: String,
        isLoading: Boolean,
        isKeyboardVisible: Boolean,
        aiError: String? = null
    ): Boolean = response.isNotBlank() && aiError.isNullOrBlank() && !isLoading && !isKeyboardVisible

    fun formatModelLabel(rawLabel: String, aiBackendMode: AiBackendMode): String {
        val trimmed = rawLabel.trim()
        if (trimmed.isEmpty()) return ""
        if (aiBackendMode == AiBackendMode.LOCAL_ON_DEVICE) {
            val baseName = trimmed.substringAfterLast('/').substringAfterLast('\\')
            val matched = LocalLlmCatalog.MODELS.firstOrNull { spec ->
                spec.id.equals(trimmed, ignoreCase = true) ||
                    spec.filename.equals(baseName, ignoreCase = true) ||
                    spec.displayName.equals(trimmed, ignoreCase = true)
            }
            if (matched != null) return matched.displayName
            if (trimmed.equals(LocalLlmCatalog.CUSTOM_IMPORTED_ID, ignoreCase = true) ||
                baseName.equals(LocalLlmCatalog.CUSTOM_IMPORTED_FILENAME, ignoreCase = true)
            ) {
                return LocalLlmCatalog.customImportedSpec().displayName
            }
            return baseName
                .removeSuffix(".task")
                .removeSuffix(".litertlm")
                .removeSuffix(".bin")
                .replace('_', ' ')
                .replace('-', ' ')
                .trim()
                .ifEmpty { "Local Model" }
        }
        return trimmed
    }

    fun compactProviderBadge(
        aiBackendMode: AiBackendMode,
        activeCloudProviderLabel: String
    ): String {
        if (aiBackendMode == AiBackendMode.LOCAL_ON_DEVICE) return "Local"
        val trimmed = activeCloudProviderLabel.trim()
        return when {
            trimmed.equals("Google Gemini", ignoreCase = true) -> "Gemini"
            trimmed.equals("OpenCode Zen", ignoreCase = true) -> "Zen"
            trimmed.equals("Custom OpenAI", ignoreCase = true) -> "Custom"
            trimmed.isEmpty() -> "Cloud"
            else -> trimmed
        }
    }
}

@Composable
fun AiAssistantPanel(
    response: String,
    isLoading: Boolean,
    onAsk: (String) -> Unit,
    onInsertIntoNote: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier.width(320.dp),
    aiBackendMode: AiBackendMode = AiBackendMode.LOCAL_ON_DEVICE,
    hasInstalledLocalModel: Boolean = false,
    onToggleBackendMode: () -> Unit = {},
    onOpenInstallLocalAi: () -> Unit = {},
    webSearchEnabled: Boolean = true,
    activeCloudProviderLabel: String = "Cloud",
    activeModelLabel: String = "",
    onToggleWebSearch: () -> Unit = {},
    onOpenAiSettings: () -> Unit = {},
    customAiActions: List<CustomAiActionExtension> = emptyList(),
    aiError: String? = null,
    onCancelRequest: () -> Unit = {},
    onRetryRequest: () -> Unit = {},
    onDismissError: () -> Unit = {},
    activeNoteId: Long? = null,
    lastPrompt: String = "",
    onAccountMode: () -> Unit = {},
    selectedWebAi: WebAiService = WebAiService.GEMINI,
    onSelectWebAi: (WebAiService) -> Unit = {},
    onLaunchWebAiSideSheet: (WebAiService, Boolean) -> Unit = { _, _ -> },
    onExecuteAgentAction: (NotesAgentAction) -> Unit = {}
) {
    val parsedReply = remember(response) { NotesAgentPolicy.parseResponse(response) }
    val displayResponse = parsedReply.displayText
    val proposedActions = parsedReply.actions
    var prompt by remember(activeNoteId) { mutableStateOf("") }
    var lastAskedQuestion by remember(activeNoteId) { mutableStateOf("") }
    var actionsExpanded by remember(activeNoteId) { mutableStateOf(response.isBlank()) }
    val displayedQuestion = lastPrompt.ifBlank { lastAskedQuestion }

    val isLocalActive = aiBackendMode == AiBackendMode.LOCAL_ON_DEVICE && hasInstalledLocalModel
    val isKeyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    val submitPrompt = {
        val submittedPrompt = prompt.trim()
        if (submittedPrompt.isNotEmpty() && !isLoading) {
            lastAskedQuestion = submittedPrompt
            onAsk(submittedPrompt)
            prompt = ""
        }
    }

    Surface(
        modifier = modifier.fillMaxHeight(),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // Calm Obsidian-style Single-Row Header (~44dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "AI",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Surface(
                    onClick = onToggleBackendMode,
                    shape = RoundedCornerShape(14.dp),
                    color = if (isLocalActive) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier.widthIn(max = 112.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (aiBackendMode == AiBackendMode.LOCAL_ON_DEVICE) {
                                Icons.Default.Memory
                            } else {
                                Icons.Default.Cloud
                            },
                            contentDescription = null,
                            tint = if (isLocalActive) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = AiPanelLayoutPolicy.compactProviderBadge(aiBackendMode, activeCloudProviderLabel),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isLocalActive) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = { actionsExpanded = !actionsExpanded },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = if (actionsExpanded) "Hide quick actions" else "Show quick actions",
                        tint = if (actionsExpanded) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(17.dp)
                    )
                }

                IconButton(
                    onClick = onOpenAiSettings,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "AI settings",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close AI panel",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            // Side-by-Side Web AI (No API Key) Card
            if (!isKeyboardVisible) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TextButton(onClick = onAccountMode) {
                            Text("Use account for questions & quick actions")
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Side-by-Side Web AI (No API Key)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            WebAiService.entries.forEach { service ->
                                FilterChip(
                                    selected = selectedWebAi == service,
                                    onClick = { onSelectWebAi(service) },
                                    label = {
                                        Text(
                                            text = service.shortLabel,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                )
                            }
                        }

                        Button(
                            onClick = { onLaunchWebAiSideSheet(selectedWebAi, false) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Open ${selectedWebAi.shortLabel} Side-by-Side",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = { onLaunchWebAiSideSheet(selectedWebAi, true) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Copy Note & Open ${selectedWebAi.shortLabel}",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Single Compact Horizontally-Scrollable Quick Actions Strip (Auto-Hides When Keyboard Opens)
            if (AiPanelLayoutPolicy.shouldShowQuickActions(isKeyboardVisible, actionsExpanded)) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AiQuickAction.entries.forEach { action ->
                        Surface(
                            onClick = {
                                lastAskedQuestion = action.label
                                onAsk(action.instruction)
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = action.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    customAiActions.forEach { action ->
                        Surface(
                            onClick = {
                                lastAskedQuestion = action.label
                                onAsk(action.prompt)
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Extension,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = action.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Compact Local AI Install Banner (Auto-Hides When Keyboard Opens)
            if (AiPanelLayoutPolicy.shouldShowLocalAiInstallBanner(hasInstalledLocalModel, isKeyboardVisible)) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    onClick = onOpenInstallLocalAi,
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Install Local AI Extension",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )

            // Clean Chat Transcript Area
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.surface,
                        RoundedCornerShape(10.dp)
                    )
                    .padding(10.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                if (displayedQuestion.isNotBlank() && (isLoading || response.isNotBlank() || !aiError.isNullOrBlank())) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "You",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = displayedQuestion,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                if (!aiError.isNullOrBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(16.dp)
                                )
                                Text(
                                    text = aiError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }
                                )
                                IconButton(
                                    onClick = onDismissError,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Dismiss AI error",
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = onRetryRequest,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Retry",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                when {
                    isLoading -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = if (isLocalActive) {
                                    if (webSearchEnabled) {
                                        "Searching web + Local AI..."
                                    } else {
                                        "Thinking on-device..."
                                    }
                                } else {
                                    if (webSearchEnabled) {
                                        "Searching web + $activeCloudProviderLabel..."
                                    } else {
                                        "Thinking with $activeCloudProviderLabel..."
                                    }
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = onCancelRequest,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Cancel",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                        if (displayResponse.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            MarkdownPreviewView(
                                markdown = displayResponse,
                                onWikiLinkClick = {},
                                onTagClick = {},
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    displayResponse.isBlank() && aiError.isNullOrBlank() -> {
                        val formattedModel = AiPanelLayoutPolicy.formatModelLabel(activeModelLabel, aiBackendMode)
                        val modelSuffix = formattedModel
                            .takeIf { it.isNotEmpty() }
                            ?.let { " ($it)" }
                            .orEmpty()
                        val webStatus = if (webSearchEnabled) {
                            "Live Web Search is ON."
                        } else {
                            "Live Web Search is OFF."
                        }
                        Text(
                            text = if (isLocalActive) {
                                "On-device Local AI$modelSuffix is ready. $webStatus Tap a quick action above or ask anything about this note."
                            } else {
                                "$activeCloudProviderLabel$modelSuffix is active. $webStatus Tap a quick action above or ask anything about the current note."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    displayResponse.isNotBlank() -> {
                        MarkdownPreviewView(
                            markdown = displayResponse,
                            onWikiLinkClick = {},
                            onTagClick = {},
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (proposedActions.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Proposed Actions",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    proposedActions.forEach { action ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = action.summary,
                                                style = MaterialTheme.typography.bodySmall,
                                                modifier = Modifier.weight(1f)
                                            )
                                            TextButton(
                                                onClick = { onExecuteAgentAction(action) },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = if (action is NotesAgentAction.DeleteNote) "Review" else "Apply",
                                                    color = if (action is NotesAgentAction.DeleteNote) {
                                                        MaterialTheme.colorScheme.error
                                                    } else {
                                                        MaterialTheme.colorScheme.primary
                                                    },
                                                    style = MaterialTheme.typography.labelMedium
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

            if (AiPanelLayoutPolicy.shouldShowAppendButton(displayResponse, isLoading, isKeyboardVisible, aiError)) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    onClick = { onInsertIntoNote(displayResponse) },
                    shape = RoundedCornerShape(17.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddCircleOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Append to Note",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Always-Visible Sleek Composer Bar
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onToggleWebSearch,
                        modifier = Modifier.size(48.dp).semantics {
                            stateDescription = if (webSearchEnabled) "On" else "Off"
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Public,
                            contentDescription = "Toggle live web search",
                            tint = if (webSearchEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (prompt.isEmpty()) {
                            Text(
                                text = "Ask AI...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }
                        BasicTextField(
                            value = prompt,
                            onValueChange = { prompt = it },
                            maxLines = 3,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { submitPrompt() }),
                            modifier = Modifier.fillMaxWidth().semantics {
                                contentDescription = "AI prompt"
                            }
                        )
                    }

                    val canSend = !isLoading && prompt.isNotBlank()
                    Surface(
                        onClick = submitPrompt,
                        enabled = canSend,
                        shape = CircleShape,
                        color = if (canSend) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            Color.Transparent
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send prompt",
                                tint = if (canSend) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                },
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
