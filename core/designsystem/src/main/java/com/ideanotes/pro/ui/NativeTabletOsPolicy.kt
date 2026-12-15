package com.ideanotes.pro.ui

/**
 * Pure-JVM Android tablet OS integration policies (lock-screen privacy, incoming share/intent
 * routing, drag-and-drop payload classification, and multi-window launch flags).
 */
object LockScreenPrivacyPolicy {

    data class LockScreenLaunchDecision(
        val isLockedLaunch: Boolean,
        val isolateFromVault: Boolean,
        val showUnlockForLibraryChip: Boolean,
        val preferredStylusMode: Boolean
    )

    fun evaluate(
        action: String?,
        isDeviceLocked: Boolean,
        useStylusExtra: Boolean
    ): LockScreenLaunchDecision {
        return if (isDeviceLocked) {
            LockScreenLaunchDecision(
                isLockedLaunch = true,
                isolateFromVault = true,
                showUnlockForLibraryChip = true,
                preferredStylusMode = useStylusExtra || action == "android.intent.action.CREATE_NOTE"
            )
        } else {
            LockScreenLaunchDecision(
                isLockedLaunch = false,
                isolateFromVault = false,
                showUnlockForLibraryChip = false,
                preferredStylusMode = useStylusExtra
            )
        }
    }
}

enum class IncomingPayloadKind {
    CREATE_NOTE,
    LOCK_SCREEN_QUICK_NOTE,
    SHARE_TEXT,
    SHARE_SINGLE_IMAGE,
    SHARE_MULTIPLE_IMAGES,
    OPEN_PDF,
    OPEN_MARKDOWN,
    OPEN_NOTE_ID,
    NONE
}

data class IncomingOsRoute(
    val kind: IncomingPayloadKind,
    val noteId: Long? = null,
    val isLockScreenSafe: Boolean = false
)

object IncomingOsPayloadPolicy {

    fun resolveRoute(
        action: String?,
        mimeType: String?,
        hasSingleStream: Boolean,
        hasMultipleStreams: Boolean,
        hasText: Boolean,
        explicitNoteId: Long?,
        isDeviceLocked: Boolean
    ): IncomingOsRoute {
        if (isDeviceLocked) {
            return IncomingOsRoute(
                kind = IncomingPayloadKind.LOCK_SCREEN_QUICK_NOTE,
                noteId = null,
                isLockScreenSafe = true
            )
        }
        if (explicitNoteId != null && explicitNoteId > 0L) {
            return IncomingOsRoute(
                kind = IncomingPayloadKind.OPEN_NOTE_ID,
                noteId = explicitNoteId
            )
        }

        val normalizedMime = mimeType?.trim()?.lowercase()
        return when (action) {
            "android.intent.action.CREATE_NOTE" -> IncomingOsRoute(IncomingPayloadKind.CREATE_NOTE)
            "android.intent.action.SEND_MULTIPLE" -> {
                if (normalizedMime?.startsWith("image/") == true && hasMultipleStreams) {
                    IncomingOsRoute(IncomingPayloadKind.SHARE_MULTIPLE_IMAGES)
                } else {
                    IncomingOsRoute(IncomingPayloadKind.NONE)
                }
            }
            "android.intent.action.SEND" -> when {
                normalizedMime == "application/pdf" && hasSingleStream ->
                    IncomingOsRoute(IncomingPayloadKind.OPEN_PDF)
                normalizedMime?.startsWith("image/") == true && hasSingleStream ->
                    IncomingOsRoute(IncomingPayloadKind.SHARE_SINGLE_IMAGE)
                normalizedMime?.startsWith("text/") == true && hasText ->
                    IncomingOsRoute(IncomingPayloadKind.SHARE_TEXT)
                else -> IncomingOsRoute(IncomingPayloadKind.NONE)
            }
            "android.intent.action.VIEW" -> when {
                normalizedMime == "application/pdf" ->
                    IncomingOsRoute(IncomingPayloadKind.OPEN_PDF)
                normalizedMime == "text/markdown" ||
                    normalizedMime == "text/x-markdown" ||
                    normalizedMime == "text/plain" ->
                    IncomingOsRoute(IncomingPayloadKind.OPEN_MARKDOWN)
                else -> IncomingOsRoute(IncomingPayloadKind.NONE)
            }
            else -> IncomingOsRoute(IncomingPayloadKind.NONE)
        }
    }
}

enum class DropAction {
    INSERT_TEXT,
    INSERT_IMAGE,
    IMPORT_PDF,
    IGNORE
}

object DragAndDropPayloadPolicy {

    fun classifyDrop(
        mimeTypes: List<String>,
        hasText: Boolean,
        hasUri: Boolean
    ): DropAction {
        val normalized = mimeTypes.map { it.trim().lowercase() }
        return when {
            hasUri && normalized.any { it == "application/pdf" } -> DropAction.IMPORT_PDF
            hasUri && normalized.any { it.startsWith("image/") } -> DropAction.INSERT_IMAGE
            hasText || normalized.any { it.startsWith("text/") } -> DropAction.INSERT_TEXT
            else -> DropAction.IGNORE
        }
    }
}

object MultiWindowLaunchPolicy {
    const val EXTRA_OPEN_NOTE_ID = "com.ideanotes.pro.extra.OPEN_NOTE_ID"
    const val EXTRA_LOCK_SCREEN_QUICK_NOTE = "com.ideanotes.pro.extra.LOCK_SCREEN_QUICK_NOTE"
    const val FLAG_NEW_TASK = 0x10000000
    const val FLAG_MULTIPLE_TASK = 0x08000000
    const val FLAG_LAUNCH_ADJACENT = 0x00001000

    fun buildAdjacentWindowFlags(): Int = FLAG_NEW_TASK or FLAG_MULTIPLE_TASK or FLAG_LAUNCH_ADJACENT
}

object StylusHandwritingRoutingPolicy {

    const val AUTO_CONVERT_IDLE_DELAY_MS: Long = 850L

    fun shouldDelegateToOsHandwriting(
        osHandwritingMode: Boolean,
        isPenTool: Boolean,
        isMoveMode: Boolean,
        isLassoMode: Boolean,
        isEraserPointer: Boolean = false,
        isOsHandwritingAvailable: Boolean = true
    ): Boolean = false

    fun shouldEnableAutoHandwritingOnCanvas(
        osHandwritingMode: Boolean,
        isPenTool: Boolean,
        isOsHandwritingAvailable: Boolean = true
    ): Boolean = false

    fun shouldShowOsHandwritingSettingsHint(
        osHandwritingMode: Boolean,
        isOsHandwritingAvailable: Boolean
    ): Boolean = false

    fun shouldAutoConvertStrokesToText(
        osHandwritingMode: Boolean,
        isPenTool: Boolean,
        isMoveMode: Boolean = false,
        isLassoMode: Boolean = false,
        isEraserPointer: Boolean = false
    ): Boolean = osHandwritingMode && isPenTool && !isMoveMode && !isLassoMode && !isEraserPointer

    fun dockModeLabel(osHandwritingMode: Boolean): String =
        if (osHandwritingMode) "Write-to-Text" else "Draw Ink"
}
