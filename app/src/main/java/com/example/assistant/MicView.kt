package com.example.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** The Jarvis microphone: spinning rings, and bars that move with your voice. */
class MicView(context: Context) : View(context) {
    /** Loudness from 0 to 1. */
    var level = 0f
    var listening = false
        set(value) {
            field = value
            if (!value) level = 0f
            invalidate()
        }

    /** The home screen leaves the voice bars out. */
    var bars = true

    private val dp = resources.displayMetrics.density
    private val cyan = Color.rgb(70, 215, 255)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onMeasure(widthSpec: Int, heightSpec: Int) =
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), ((if (bars) 220 else 175) * dp).toInt())

    override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) {
        glow.shader = RadialGradient(w / 2f, 85 * dp, 90 * dp,
            Color.argb(120, 0, 200, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
    }

    private fun line(width: Float, color: Int) = paint.apply {
        style = Paint.Style.STROKE
        strokeWidth = width * dp
        this.color = color
    }

    private fun fill(color: Int) = paint.apply {
        style = Paint.Style.FILL
        this.color = color
    }

    override fun onDraw(canvas: Canvas) {
        val x = width / 2f
        val y = 85 * dp
        val time = SystemClock.uptimeMillis()
        canvas.drawCircle(x, y, 90 * dp, glow)

        canvas.drawCircle(x, y, 66 * dp, line(1.5f, Color.rgb(40, 110, 150)))
        val turn = if (listening) (time % 6000) * 0.06f else 0f
        val r = 58 * dp
        for (i in 0 until 6) {
            canvas.drawArc(x - r, y - r, x + r, y + r, turn + i * 60, 36f, false, line(3.5f, cyan))
        }
        canvas.drawCircle(x, y, 44 * dp, fill(Color.rgb(16, 60, 90)))
        canvas.drawCircle(x, y, 44 * dp, line(2f, cyan))

        // The microphone itself.
        val white = Color.rgb(240, 252, 255)
        canvas.drawRoundRect(x - 10 * dp, y - 25 * dp, x + 10 * dp, y + 7 * dp,
            10 * dp, 10 * dp, fill(white))
        line(3.5f, white)
        canvas.drawArc(x - 17 * dp, y - 18 * dp, x + 17 * dp, y + 16 * dp, 0f, 180f, false, paint)
        canvas.drawLine(x, y + 16 * dp, x, y + 25 * dp, paint)
        canvas.drawLine(x - 10 * dp, y + 25 * dp, x + 10 * dp, y + 25 * dp, paint)

        // Voice bars.
        line(3f, cyan)
        if (bars) for (i in 0 until 25) {
            val shape = sin(PI * (i + 1) / 26).toFloat()
            val wave = abs(sin(i * 0.7 + time / 150.0)).toFloat()
            val half = (2 + 20 * level * shape * wave) * dp
            val barX = x + (i - 12) * 7 * dp
            canvas.drawLine(barX, 190 * dp - half, barX, 190 * dp + half, paint)
        }

        if (listening) postInvalidateOnAnimation()
    }
}
