package com.ideanotes.pro

import androidx.compose.ui.graphics.asAndroidBitmap
import com.ideanotes.pro.ink.CommittedInkBitmapCache
import com.ideanotes.pro.ink.InkPoint
import com.ideanotes.pro.ink.InkStroke
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class InkFrameBitmapTest {
    @Test fun submittedImageIsNeverClearedOrRecycledWhenASecondImageIsRendered() {
        val cache = CommittedInkBitmapCache()
        val stroke = InkStroke(0xFF123456L, 3f, points = listOf(InkPoint(4f, 4f, 1L)))
        val first = requireNotNull(cache.getOrRender(listOf(stroke), emptySet(), 32, 32))
        assertSame(first, cache.getOrRender(listOf(stroke), emptySet(), 32, 32))
        val next = requireNotNull(cache.getOrRender(listOf(stroke, stroke), emptySet(), 32, 32))
        assertNotSame(first.asAndroidBitmap(), next.asAndroidBitmap())
        assertFalse(first.asAndroidBitmap().isRecycled)
        assertEquals(2, cache.renderCount)
        cache.recycle()
    }
}
