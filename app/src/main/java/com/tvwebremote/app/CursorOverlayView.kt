package com.tvwebremote.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

class CursorOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var cursorX: Float = 400f
        private set
    var cursorY: Float = 240f
        private set

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E638BDF8")
        style = Paint.Style.FILL
    }

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
    }

    private val centerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F172A")
        style = Paint.Style.FILL
    }

    fun setPosition(x: Float, y: Float) {
        cursorX = x.coerceIn(0f, width.toFloat().coerceAtLeast(1f))
        cursorY = y.coerceIn(0f, height.toFloat().coerceAtLeast(1f))
        invalidate()
    }

    fun moveBy(dx: Float, dy: Float) {
        setPosition(cursorX + dx, cursorY + dy)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (oldw == 0 && oldh == 0 && w > 0 && h > 0) {
            cursorX = w / 2f
            cursorY = h / 2f
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val radius = 15f
        canvas.drawCircle(cursorX, cursorY, radius, fillPaint)
        canvas.drawCircle(cursorX, cursorY, radius, strokePaint)
        canvas.drawCircle(cursorX, cursorY, 3.5f, centerDotPaint)
    }
}
