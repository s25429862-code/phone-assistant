package com.example.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.view.View

/** Draws a box around an item on the screen and an arrow pointing to it. */
class ArrowView(context: Context, private val box: Rect) : View(context) {
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 61, 90)
        style = Paint.Style.STROKE
        strokeWidth = 5 * resources.displayMetrics.density
    }
    private val fill = Paint(line).apply { style = Paint.Style.FILL }

    override fun onDraw(canvas: Canvas) {
        // The box is in screen positions, so allow for where this layer starts.
        val start = IntArray(2).also { getLocationOnScreen(it) }
        canvas.translate(-start[0].toFloat(), -start[1].toFloat())
        canvas.drawRect(box, line)

        val dp = resources.displayMetrics.density
        val x = box.exactCenterX()
        // Come from below if the item is near the top, otherwise from above.
        val side = if (box.top < 160 * dp) 1 else -1
        val tip = (if (side == 1) box.bottom else box.top).toFloat() + side * 4 * dp
        val neck = tip + side * 28 * dp
        canvas.drawLine(x, tip + side * 100 * dp, x, neck, line)
        canvas.drawPath(Path().apply {
            moveTo(x, tip)
            lineTo(x - 18 * dp, neck)
            lineTo(x + 18 * dp, neck)
            close()
        }, fill)
    }
}
