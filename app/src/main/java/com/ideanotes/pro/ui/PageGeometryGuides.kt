package com.ideanotes.pro.ui

import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.cos
import kotlin.math.sin

private val guideBlue = Color(0xFF056B87)

// Coordinates stay in document space. The thickness and type remain legible at any zoom.
internal fun DrawScope.drawPageRuler(start: Offset, end: Offset, unit: Float, lengthDp: Float) {
    val distance = (end - start).getDistance()
    if (!distance.isFinite() || distance <= 0f || !lengthDp.isFinite() || lengthDp <= 0f) return
    val direction = (end - start) / distance
    val normal = Offset(-direction.y, direction.x) * unit
    val base = start + normal * 8f
    val far = end + normal * 8f
    drawLine(Color.White, base, far, 3f * unit)
    drawLine(guideBlue, base, far, unit)
    // Coarsen intervals when zoomed out. Bound work even for unusually long pages.
    var interval = 10f
    while (interval * distance / lengthDp < 5f * unit || lengthDp / interval > 512) interval *= 2f
    for (tick in 0..(lengthDp / interval).toInt()) {
        val p = base + direction * (tick * interval / lengthDp * distance)
        val q = p + normal * (if (tick % 5 == 0) 10f else 5f)
        drawLine(Color.White, p, q, 3f * unit)
        drawLine(guideBlue, p, q, unit)
    }
}

internal fun DrawScope.drawPageProtractor(start: Offset, end: Offset, unit: Float, paint: Paint) {
    val radius = 78f * unit
    drawCircle(Color(0xD218334A), radius, start, style = Stroke(24f * unit))
    paint.textSize = 10f * unit
    for (degrees in 0 until 360 step 5) {
        val angle = Math.toRadians(degrees.toDouble())
        val direction = Offset(cos(angle).toFloat(), -sin(angle).toFloat()) * unit
        val mark = if (degrees % 15 == 0) 9f else 4f
        drawLine(Color.White, start + direction * (89f - mark), start + direction * 89f, unit)
        if (degrees % 45 == 0) {
            val label = start + direction * 73f
            drawContext.canvas.nativeCanvas.drawText("$degrees", label.x, label.y + 3f * unit, paint)
        }
    }
    val ray = end - start
    val length = ray.getDistance()
    if (length.isFinite() && length > 0f) {
        val direction = ray / length
        drawLine(Color(0xFFFFCA63), start + direction * (66f * unit), start + direction * (91f * unit), 3f * unit)
    }
}
