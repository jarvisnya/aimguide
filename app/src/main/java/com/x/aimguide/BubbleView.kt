package com.x.aimguide

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View

/**
 * Bubble kecil yang bisa digeser; tap untuk toggle garis.
 * Window terpisah, boleh menerima sentuhan.
 */
class BubbleView(c: Context) : View(c) {

    var active: Boolean = true
        set(v) { field = v; invalidate() }

    var onTap: (() -> Unit)? = null
    var onDrag: ((Float, Float) -> Unit)? = null

    private val ring = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
        isAntiAlias = true
    }
    private val dot = Paint().apply {
        style = Paint.Style.FILL
        isAntiAlias = true
    }
    private val cross = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        isAntiAlias = true
    }

    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var moved = false
    private val slop = 16f

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX; downY = e.rawY
                lastX = downX; lastY = downY
                moved = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.rawX - lastX
                val dy = e.rawY - lastY
                if (Math.abs(e.rawX - downX) > slop || Math.abs(e.rawY - downY) > slop) moved = true
                if (moved) {
                    lastX = e.rawX; lastY = e.rawY
                    onDrag?.invoke(dx, dy)
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!moved) onTap?.invoke()
                return true
            }
        }
        return false
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val rad = minOf(cx, cy) - 8f

        dot.color = if (active) Color.parseColor("#CC00110A") else Color.parseColor("#AA331111")
        canvas.drawCircle(cx, cy, rad, dot)

        ring.color = if (active) Color.parseColor("#00FF66") else Color.parseColor("#FF5555")
        canvas.drawCircle(cx, cy, rad, ring)

        cross.color = if (active) Color.parseColor("#00FF66") else Color.parseColor("#FF5555")
        canvas.drawLine(cx - rad * 0.45f, cy, cx + rad * 0.45f, cy, cross)
        canvas.drawLine(cx, cy - rad * 0.45f, cx, cy + rad * 0.45f, cross)
    }
}
