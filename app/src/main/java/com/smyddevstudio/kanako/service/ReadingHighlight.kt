package com.smyddevstudio.kanako.service

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint

/** Crisp paired light/dark underline on the Kanji itself, with soft fill when selected. */
internal fun drawReadingHighlight(
    canvas: Canvas,
    bounds: ReadingBounds,
    selected: Boolean,
    strokeWidth: Float,
    vertical: Boolean = false
) {
    if (bounds.isEmpty || !strokeWidth.isFinite() || strokeWidth <= 0f) return
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    if (selected) {
        paint.color = Color.argb(36, 255, 255, 255)
        val radius = strokeWidth * 3f
        canvas.drawRoundRect(
            bounds.left.toFloat(),
            bounds.top.toFloat(),
            bounds.right.toFloat(),
            bounds.bottom.toFloat(),
            radius,
            radius,
            paint
        )
    }
    val outerWidth = strokeWidth * if (selected) 3.5f else 2.25f
    val innerWidth = strokeWidth * if (selected) 1.75f else 1.1f
    paint.style = Paint.Style.STROKE
    paint.strokeCap = Paint.Cap.ROUND
    if (vertical) {
        val pad = minOf(strokeWidth, (bounds.bottom - bounds.top) / 6f)
        val x = bounds.right - outerWidth / 2f
        val startY = bounds.top + pad
        val endY = bounds.bottom - pad
        if (endY <= startY) return
        paint.strokeWidth = outerWidth
        paint.color = Color.argb(230, 20, 20, 20)
        canvas.drawLine(x, startY, x, endY, paint)
        paint.strokeWidth = innerWidth
        paint.color = Color.WHITE
        canvas.drawLine(x, startY, x, endY, paint)
    } else {
        val pad = minOf(strokeWidth, (bounds.right - bounds.left) / 6f)
        val y = bounds.bottom - outerWidth / 2f
        val startX = bounds.left + pad
        val endX = bounds.right - pad
        if (endX <= startX) return
        paint.strokeWidth = outerWidth
        paint.color = Color.argb(230, 20, 20, 20)
        canvas.drawLine(startX, y, endX, y, paint)
        paint.strokeWidth = innerWidth
        paint.color = Color.WHITE
        canvas.drawLine(startX, y, endX, y, paint)
    }
}
