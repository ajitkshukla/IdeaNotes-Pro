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

object WebAiSideSheetLauncher {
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
    ): Intent {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(service.url))
        val sessionBundle = Bundle().apply {
            putBinder(WebAiSideSheetPolicy.EXTRA_SESSION, null)
        }
        intent.putExtras(sessionBundle)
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
    ): Result<String> {
        val screenWidthPx = context.resources.displayMetrics.widthPixels
        val preferredPackage = findInstalledChromePackage(context.packageManager)

        val primaryIntent = buildSideSheetIntent(
            service = service,
            screenWidthPx = screenWidthPx,
            toolbarColorInt = toolbarColorInt,
            preferredPackage = preferredPackage,
        ).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        return try {
            context.startActivity(primaryIntent)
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
            ).apply {
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            try {
                context.startActivity(fallbackIntent)
                Result.success("Opened ${service.displayName} side-by-side.")
            } catch (fallbackError: Exception) {
                Result.failure(fallbackError)
            }
        }
    }

    private fun findInstalledChromePackage(packageManager: PackageManager): String? {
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
