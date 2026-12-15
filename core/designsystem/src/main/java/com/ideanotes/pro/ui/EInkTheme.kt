package com.ideanotes.pro.ui

import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import java.util.Random
import kotlin.math.pow
import kotlinx.coroutines.delay

/**
 * Pure-Kotlin E-Ink / matte e-paper color palette and WCAG contrast utilities.
 */
object EInkPalette {
    const val PAPER_BG = 0xFFF4F1EAL
    const val SURFACE_CARD = 0xFFEBE7DEL
    const val SURFACE_VARIANT = 0xFFE2DDD2L
    const val INK_PRIMARY = 0xFF141414L
    const val INK_SECONDARY = 0xFF4A4843L
    const val HAIRLINE_BORDER = 0xFFB8B3A8L
    const val RULED_LINE = 0xFFD4CFC3L

    /**
     * Computes standard sRGB WCAG 2.x relative luminance in [0.0, 1.0] for an ARGB color.
     */
    fun relativeLuminance(argb: Long): Double {
        val r = linearizeChannel(((argb shr 16) and 0xFFL).toDouble() / 255.0)
        val g = linearizeChannel(((argb shr 8) and 0xFFL).toDouble() / 255.0)
        val b = linearizeChannel((argb and 0xFFL).toDouble() / 255.0)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /**
     * Computes the symmetric WCAG contrast ratio `(L1 + 0.05) / (L2 + 0.05)` in [1.0, 21.0].
     */
    fun contrastRatio(fgArgb: Long, bgArgb: Long): Double {
        val l1 = relativeLuminance(fgArgb)
        val l2 = relativeLuminance(bgArgb)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun linearizeChannel(channel: Double): Double {
        return if (channel <= 0.04045) {
            channel / 12.92
        } else {
            ((channel + 0.055) / 1.055).pow(2.4)
        }
    }
}

/**
 * Calm Obsidian-inspired matte charcoal palette for dark mode.
 */
object ObsidianDarkPalette {
    const val BG_CANVAS = 0xFF161618L
    const val BG_SIDEBAR = 0xFF1E1E21L
    const val BG_ELEVATED = 0xFF26262AL
    const val BORDER_SUBTLE = 0xFF333338L
    const val ACCENT_PRIMARY = 0xFF8B7CF6L
    const val ACCENT_CONTAINER = 0xFF2D2847L
    const val TEXT_PRIMARY = 0xFFE6E6EAL
    const val TEXT_SECONDARY = 0xFF9A9AA4L
}

/**
 * Selectable E-Ink paper & frontlight tone presets inspired by reflective e-paper tablets.
 */
enum class EInkTone(
    val label: String,
    val paperBg: Long,
    val cardBg: Long,
    val surfaceVariant: Long,
    val ruledLine: Long,
    val warmthOverlayArgb: Long
) {
    PAPER(
        label = "Paper",
        paperBg = 0xFFEAE8E1L,
        cardBg = 0xFFDFDDD5L,
        surfaceVariant = 0xFFD5D2C9L,
        ruledLine = 0xFFC5C2B8L,
        warmthOverlayArgb = 0x00000000L
    ),
    WARM(
        label = "Warm",
        paperBg = 0xFFECE6D8L,
        cardBg = 0xFFE1DAC9L,
        surfaceVariant = 0xFFD6CEBCL,
        ruledLine = 0xFFC5BDAAL,
        warmthOverlayArgb = 0x16D4A359L
    ),
    AMBER(
        label = "Amber",
        paperBg = 0xFFE8DCC5L,
        cardBg = 0xFFDDD0B6L,
        surfaceVariant = 0xFFD2C3A6L,
        ruledLine = 0xFFC0B193L,
        warmthOverlayArgb = 0x26C98A32L
    );

    fun next(): EInkTone = entries[(ordinal + 1) % entries.size]
}

/**
 * Immutable UI display preferences for the IdeaNotes Pro workspace.
 */
data class WorkspaceDisplayPrefs(
    val eInkMode: Boolean = false,
    val minimalistMode: Boolean = true,
    val sidebarOpen: Boolean = false,
    val aiPanelOpen: Boolean = false
) {
    fun toggleEInk(): WorkspaceDisplayPrefs = copy(eInkMode = !eInkMode)

    fun toggleMinimalist(): WorkspaceDisplayPrefs = copy(minimalistMode = !minimalistMode)
}

/**
 * Immutable active E-Ink display state exposed via [LocalEInkDisplayState] inside [EInkDisplaySurface].
 */
data class EInkDisplayState(
    val eInkMode: Boolean = false,
    val eInkTone: EInkTone = EInkTone.PAPER
)

val LocalEInkDisplayState = compositionLocalOf { EInkDisplayState() }

val ObsidianDarkColorScheme = darkColorScheme(
    primary = Color(ObsidianDarkPalette.ACCENT_PRIMARY),
    onPrimary = Color(ObsidianDarkPalette.BG_CANVAS),
    primaryContainer = Color(ObsidianDarkPalette.ACCENT_CONTAINER),
    onPrimaryContainer = Color(ObsidianDarkPalette.TEXT_PRIMARY),
    secondary = Color(ObsidianDarkPalette.TEXT_SECONDARY),
    onSecondary = Color(ObsidianDarkPalette.BG_CANVAS),
    secondaryContainer = Color(ObsidianDarkPalette.BG_ELEVATED),
    onSecondaryContainer = Color(ObsidianDarkPalette.TEXT_PRIMARY),
    tertiary = Color(ObsidianDarkPalette.ACCENT_PRIMARY),
    onTertiary = Color(ObsidianDarkPalette.BG_CANVAS),
    tertiaryContainer = Color(ObsidianDarkPalette.ACCENT_CONTAINER),
    onTertiaryContainer = Color(ObsidianDarkPalette.TEXT_PRIMARY),
    background = Color(ObsidianDarkPalette.BG_CANVAS),
    onBackground = Color(ObsidianDarkPalette.TEXT_PRIMARY),
    surface = Color(ObsidianDarkPalette.BG_CANVAS),
    onSurface = Color(ObsidianDarkPalette.TEXT_PRIMARY),
    surfaceVariant = Color(ObsidianDarkPalette.BG_SIDEBAR),
    onSurfaceVariant = Color(ObsidianDarkPalette.TEXT_SECONDARY),
    surfaceContainerLowest = Color(0xFF121214L),
    surfaceContainerLow = Color(ObsidianDarkPalette.BG_CANVAS),
    surfaceContainer = Color(ObsidianDarkPalette.BG_SIDEBAR),
    surfaceContainerHigh = Color(ObsidianDarkPalette.BG_ELEVATED),
    surfaceContainerHighest = Color(0xFF2E2E33L),
    outline = Color(ObsidianDarkPalette.BORDER_SUBTLE),
    outlineVariant = Color(ObsidianDarkPalette.BORDER_SUBTLE),
    error = Color(0xFFF28B82L),
    onError = Color(0xFF3B0907L),
    errorContainer = Color(0xFF5C1D1AL),
    onErrorContainer = Color(0xFFFFDAD6L)
)

val PaperLightColorScheme = lightColorScheme(
    primary = Color(0xFF5B4FE9L),
    onPrimary = Color(0xFFFFFFFFL),
    primaryContainer = Color(0xFFEAE7FDL),
    onPrimaryContainer = Color(0xFF1F194DL),
    secondary = Color(0xFF5E5E68L),
    onSecondary = Color(0xFFFFFFFFL),
    secondaryContainer = Color(0xFFECECF0L),
    onSecondaryContainer = Color(0xFF1E1E24L),
    tertiary = Color(0xFF5B4FE9L),
    onTertiary = Color(0xFFFFFFFFL),
    tertiaryContainer = Color(0xFFEAE7FDL),
    onTertiaryContainer = Color(0xFF1F194DL),
    background = Color(0xFFFAFAFAL),
    onBackground = Color(0xFF1A1A1FL),
    surface = Color(0xFFFAFAFAL),
    onSurface = Color(0xFF1A1A1FL),
    surfaceVariant = Color(0xFFF1F1F4L),
    onSurfaceVariant = Color(0xFF5E5E68L),
    surfaceContainerLowest = Color(0xFFFFFFFFL),
    surfaceContainerLow = Color(0xFFF7F7F9L),
    surfaceContainer = Color(0xFFF1F1F4L),
    surfaceContainerHigh = Color(0xFFECECF0L),
    surfaceContainerHighest = Color(0xFFE6E6ECL),
    outline = Color(0xFFD8D8E0L),
    outlineVariant = Color(0xFFE6E6ECL),
    error = Color(0xFFB3261EL),
    onError = Color(0xFFFFFFFFL),
    errorContainer = Color(0xFFF9DEDCL),
    onErrorContainer = Color(0xFF410E0BL)
)

val EInkColorScheme = lightColorScheme(
    primary = Color(EInkPalette.INK_PRIMARY),
    onPrimary = Color(EInkPalette.PAPER_BG),
    primaryContainer = Color(EInkPalette.SURFACE_VARIANT),
    onPrimaryContainer = Color(EInkPalette.INK_PRIMARY),
    secondary = Color(EInkPalette.INK_SECONDARY),
    onSecondary = Color(EInkPalette.PAPER_BG),
    secondaryContainer = Color(EInkPalette.SURFACE_CARD),
    onSecondaryContainer = Color(EInkPalette.INK_PRIMARY),
    tertiary = Color(EInkPalette.INK_SECONDARY),
    onTertiary = Color(EInkPalette.PAPER_BG),
    tertiaryContainer = Color(EInkPalette.SURFACE_VARIANT),
    onTertiaryContainer = Color(EInkPalette.INK_PRIMARY),
    background = Color(EInkPalette.PAPER_BG),
    onBackground = Color(EInkPalette.INK_PRIMARY),
    surface = Color(EInkPalette.PAPER_BG),
    onSurface = Color(EInkPalette.INK_PRIMARY),
    surfaceVariant = Color(EInkPalette.SURFACE_CARD),
    onSurfaceVariant = Color(EInkPalette.INK_SECONDARY),
    surfaceContainerLowest = Color(0xFFF8F6F0L),
    surfaceContainerLow = Color(EInkPalette.PAPER_BG),
    surfaceContainer = Color(EInkPalette.SURFACE_CARD),
    surfaceContainerHigh = Color(EInkPalette.SURFACE_VARIANT),
    surfaceContainerHighest = Color(EInkPalette.RULED_LINE),
    outline = Color(EInkPalette.HAIRLINE_BORDER),
    outlineVariant = Color(EInkPalette.RULED_LINE),
    error = Color(EInkPalette.INK_PRIMARY),
    onError = Color(EInkPalette.PAPER_BG),
    errorContainer = Color(EInkPalette.SURFACE_VARIANT),
    onErrorContainer = Color(EInkPalette.INK_PRIMARY)
)

fun eInkColorSchemeFor(tone: EInkTone): ColorScheme = lightColorScheme(
    primary = Color(EInkPalette.INK_PRIMARY),
    onPrimary = Color(tone.paperBg),
    primaryContainer = Color(tone.surfaceVariant),
    onPrimaryContainer = Color(EInkPalette.INK_PRIMARY),
    secondary = Color(EInkPalette.INK_SECONDARY),
    onSecondary = Color(tone.paperBg),
    secondaryContainer = Color(tone.cardBg),
    onSecondaryContainer = Color(EInkPalette.INK_PRIMARY),
    tertiary = Color(EInkPalette.INK_SECONDARY),
    onTertiary = Color(tone.paperBg),
    tertiaryContainer = Color(tone.surfaceVariant),
    onTertiaryContainer = Color(EInkPalette.INK_PRIMARY),
    background = Color(tone.paperBg),
    onBackground = Color(EInkPalette.INK_PRIMARY),
    surface = Color(tone.paperBg),
    onSurface = Color(EInkPalette.INK_PRIMARY),
    surfaceVariant = Color(tone.cardBg),
    onSurfaceVariant = Color(EInkPalette.INK_SECONDARY),
    surfaceContainerLowest = Color(tone.paperBg),
    surfaceContainerLow = Color(tone.paperBg),
    surfaceContainer = Color(tone.cardBg),
    surfaceContainerHigh = Color(tone.surfaceVariant),
    surfaceContainerHighest = Color(tone.ruledLine),
    outline = Color(EInkPalette.HAIRLINE_BORDER),
    outlineVariant = Color(tone.ruledLine),
    error = Color(EInkPalette.INK_PRIMARY),
    onError = Color(tone.paperBg),
    errorContainer = Color(tone.surfaceVariant),
    onErrorContainer = Color(EInkPalette.INK_PRIMARY)
)

val EInkTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = 0.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.2.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.15.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    )
)

enum class NativeThemeMode {
    E_INK,
    DYNAMIC_DARK,
    DYNAMIC_LIGHT,
    OBSIDIAN_DARK,
    PAPER_LIGHT
}

object NativeThemePolicy {
    fun resolveThemeMode(
        eInkMode: Boolean,
        dynamicColorEnabled: Boolean,
        darkMode: Boolean,
        sdkInt: Int
    ): NativeThemeMode {
        if (eInkMode) return NativeThemeMode.E_INK
        if (dynamicColorEnabled && sdkInt >= 31) {
            return if (darkMode) NativeThemeMode.DYNAMIC_DARK else NativeThemeMode.DYNAMIC_LIGHT
        }
        return if (darkMode) NativeThemeMode.OBSIDIAN_DARK else NativeThemeMode.PAPER_LIGHT
    }
}

@Composable
fun IdeaNotesTheme(
    eInkMode: Boolean,
    eInkTone: EInkTone = EInkTone.PAPER,
    darkMode: Boolean = false,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val themeMode = NativeThemePolicy.resolveThemeMode(
        eInkMode = eInkMode,
        dynamicColorEnabled = dynamicColor,
        darkMode = darkMode,
        sdkInt = Build.VERSION.SDK_INT
    )
    val colorScheme = when (themeMode) {
        NativeThemeMode.E_INK -> eInkColorSchemeFor(eInkTone)
        NativeThemeMode.DYNAMIC_DARK -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                dynamicDarkColorScheme(context)
            } else {
                ObsidianDarkColorScheme
            }
        }
        NativeThemeMode.DYNAMIC_LIGHT -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                dynamicLightColorScheme(context)
            } else {
                PaperLightColorScheme
            }
        }
        NativeThemeMode.OBSIDIAN_DARK -> ObsidianDarkColorScheme
        NativeThemeMode.PAPER_LIGHT -> PaperLightColorScheme
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = if (eInkMode) EInkTypography else Typography(),
        content = content
    )
}

/**
 * Full-screen authentic E-Ink display compositor:
 * 1. Hardware monochrome + matte anti-glare ColorMatrix via RenderEffect (API 31+).
 * 2. Cached 128x128 procedural matte mineral paper-fiber grain + warm frontlight wash.
 * 3. Subtle 120ms E-Ink full-refresh settle pulse on note/page transitions.
 */
@Composable
fun EInkDisplaySurface(
    eInkMode: Boolean,
    eInkTone: EInkTone = EInkTone.PAPER,
    refreshPulseKey: Any? = null,
    content: @Composable () -> Unit
) {
    var initialized by remember { mutableStateOf(false) }
    var refreshFlash by remember { mutableStateOf(false) }
    var refreshFlashColor by remember { mutableStateOf(Color.Transparent) }

    LaunchedEffect(eInkMode, refreshPulseKey) {
        if (!initialized) {
            initialized = true
            return@LaunchedEffect
        }
        if (eInkMode) {
            refreshFlash = true
            refreshFlashColor = Color(0x2E141414)
            delay(75L)
            refreshFlashColor = Color(0x14F4F1EA)
            delay(45L)
            refreshFlash = false
            refreshFlashColor = Color.Transparent
        }
    }

    val displayState = remember(eInkMode, eInkTone) {
        EInkDisplayState(eInkMode = eInkMode, eInkTone = eInkTone)
    }

    CompositionLocalProvider(LocalEInkDisplayState provides displayState) {
        if (!eInkMode) {
            Box(modifier = Modifier.fillMaxSize()) {
                content()
            }
        } else {
            val eInkRenderEffect = remember {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val monochromeMatrix = ColorMatrix().apply {
                        setSaturation(0f)
                    }
                    val matteContrastMatrix = ColorMatrix(
                        floatArrayOf(
                            0.94f, 0f, 0f, 0f, 4f,
                            0f, 0.94f, 0f, 0f, 4f,
                            0f, 0f, 0.94f, 0f, 4f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    monochromeMatrix.postConcat(matteContrastMatrix)
                    RenderEffect.createColorFilterEffect(
                        ColorMatrixColorFilter(monochromeMatrix)
                    ).asComposeRenderEffect()
                } else {
                    null
                }
            }

            val paperGrain = remember { createPaperGrainBitmap(128) }
            val paperGrainBrush = remember(paperGrain) {
                ShaderBrush(ImageShader(paperGrain, TileMode.Repeated, TileMode.Repeated))
            }

            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (eInkRenderEffect != null) {
                                renderEffect = eInkRenderEffect
                            }
                        }
                ) {
                    content()
                }

                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(brush = paperGrainBrush, alpha = 0.065f)
                    if (eInkTone.warmthOverlayArgb != 0L) {
                        drawRect(color = Color(eInkTone.warmthOverlayArgb))
                    }
                }

                if (refreshFlash) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(color = refreshFlashColor)
                    }
                }
            }
        }
    }
}

private fun createPaperGrainBitmap(size: Int): ImageBitmap {
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(size * size)
    val rng = Random(42L)
    for (i in pixels.indices) {
        val roll = rng.nextInt(100)
        val shade = when {
            roll < 8 -> 110 + rng.nextInt(45)
            roll < 16 -> 220 + rng.nextInt(30)
            else -> 165 + rng.nextInt(45)
        }
        pixels[i] = (0xFF shl 24) or (shade shl 16) or (shade shl 8) or shade
    }
    bitmap.setPixels(pixels, 0, size, 0, 0, size, size)
    return bitmap.asImageBitmap()
}
