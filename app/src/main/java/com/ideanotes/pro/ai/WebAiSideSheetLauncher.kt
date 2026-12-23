package com.ideanotes.pro.ai

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.browser.customtabs.CustomTabsIntent
import androidx.browser.customtabs.CustomTabsSession
import com.ideanotes.pro.ui.MultiWindowLaunchPolicy

object WebAiSideSheetLauncher {
    const val GEMINI_APP_PACKAGE = "com.google.android.apps.bard"

    private val CHROME_PACKAGES = listOf(
        "com.android.chrome",
        "com.chrome.beta",
        "com.chrome.dev",
        "com.brave.browser",
        "com.microsoft.emmx",
    )

    fun copyPromptToClipboard(context: Context, label: String, text: String): Boolean {
        if (text.isBlank()) return false
        return try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return false
            clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
            true
        } catch (_: Exception) {
            false
        }
    }

    fun buildSideSheetIntent(
        service: WebAiService,
        screenWidthPx: Int,
        toolbarColorInt: Int,
        preferredPackage: String? = null,
        session: CustomTabsSession? = null,
    ): Intent {
        val intent = if (session != null) {
            CustomTabsIntent.Builder(session).build().intent.apply {
                action = Intent.ACTION_VIEW
                data = Uri.parse(service.url)
            }
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse(service.url)).also { fallback ->
                val sessionBundle = Bundle().apply {
                    putBinder(WebAiSideSheetPolicy.EXTRA_SESSION, null)
                }
                fallback.putExtras(sessionBundle)
            }
        }
        intent.putExtra(
            WebAiSideSheetPolicy.EXTRA_INITIAL_ACTIVITY_WIDTH_PX,
            WebAiSideSheetPolicy.computeSideSheetWidthPx(screenWidthPx),
        )
        intent.putExtra(
            WebAiSideSheetPolicy.EXTRA_SIDE_SHEET_BREAKPOINT_DP,
            WebAiSideSheetPolicy.SIDE_SHEET_BREAKPOINT_DP,
        )
        intent.putExtra(WebAiSideSheetPolicy.EXTRA_SIDE_SHEET_ENABLE_MAXIMIZATION, true)
        intent.putExtra(
            WebAiSideSheetPolicy.EXTRA_SIDE_SHEET_DECORATION_TYPE,
            WebAiSideSheetPolicy.SIDE_SHEET_DECORATION_DIVIDER,
        )
        intent.putExtra(
            WebAiSideSheetPolicy.EXTRA_SIDE_SHEET_POSITION,
            WebAiSideSheetPolicy.SIDE_SHEET_POSITION_END,
        )
        intent.putExtra(WebAiSideSheetPolicy.EXTRA_TOOLBAR_COLOR, toolbarColorInt)
        intent.putExtra(WebAiSideSheetPolicy.EXTRA_SHOW_TITLE, 1)
        intent.putExtra(WebAiSideSheetPolicy.EXTRA_CLOSE_BUTTON_POSITION, 2)

        if (preferredPackage != null) {
            intent.setPackage(preferredPackage)
        }
        return intent
    }

    fun launchSideSheet(
        context: Context,
        service: WebAiService,
        toolbarColorInt: Int,
        session: CustomTabsSession? = null,
        launchIntent: ((Intent) -> Unit)? = null,
    ): Result<String> {
        val screenWidthPx = context.resources.displayMetrics.widthPixels
        val preferredPackage = findInstalledChromePackage(context.packageManager)

        val primaryIntent = buildSideSheetIntent(
            service = service,
            screenWidthPx = screenWidthPx,
            toolbarColorInt = toolbarColorInt,
            preferredPackage = preferredPackage,
            session = session,
        ).apply {
            if (context !is Activity && launchIntent == null) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        val dispatch: (Intent) -> Unit = launchIntent ?: { intent -> context.startActivity(intent) }

        return try {
            dispatch(primaryIntent)
            Result.success("Opened ${service.displayName} side-by-side.")
        } catch (primaryError: Exception) {
            if (preferredPackage == null) {
                return Result.failure(primaryError)
            }
            val fallbackIntent = buildSideSheetIntent(
                service = service,
                screenWidthPx = screenWidthPx,
                toolbarColorInt = toolbarColorInt,
                preferredPackage = null,
                session = session,
            ).apply {
                if (context !is Activity && launchIntent == null) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            try {
                dispatch(fallbackIntent)
                Result.success("Opened ${service.displayName} side-by-side.")
            } catch (fallbackError: Exception) {
                Result.failure(fallbackError)
            }
        }
    }

    fun isGeminiAppInstalled(packageManager: PackageManager): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(GEMINI_APP_PACKAGE, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(GEMINI_APP_PACKAGE, 0)
            }
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun buildSendToGeminiAppIntent(text: String): Intent {
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            setPackage(GEMINI_APP_PACKAGE)
            addFlags(MultiWindowLaunchPolicy.buildAdjacentWindowFlags())
        }
    }

    fun launchGeminiAppAdjacent(context: Context, text: String): Result<String> {
        if (!isGeminiAppInstalled(context.packageManager)) {
            return Result.failure(IllegalStateException("Google Gemini app is not installed."))
        }
        val intent = if (text.isNotBlank()) {
            buildSendToGeminiAppIntent(text)
        } else {
            context.packageManager.getLaunchIntentForPackage(GEMINI_APP_PACKAGE)?.apply {
                addFlags(MultiWindowLaunchPolicy.buildAdjacentWindowFlags())
            } ?: return Result.failure(IllegalStateException("Unable to launch Google Gemini app."))
        }
        return try {
            context.startActivity(intent)
            Result.success(
                if (text.isNotBlank()) {
                    "Sent note to Gemini app side-by-side."
                } else {
                    "Opened Gemini app side-by-side."
                }
            )
        } catch (err: Exception) {
            Result.failure(err)
        }
    }

    internal fun findInstalledChromePackage(packageManager: PackageManager): String? {
        for (pkg in CHROME_PACKAGES) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.getPackageInfo(pkg, 0)
                }
                return pkg
            } catch (_: PackageManager.NameNotFoundException) {
                // Package not installed; continue checking fallbacks.
            }
        }
        return null
    }
}
