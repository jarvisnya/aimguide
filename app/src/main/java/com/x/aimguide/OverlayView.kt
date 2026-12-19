package com.x.aimguide

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

/**
 * Window overlay layar penuh, tembus sentuh.
 * Hanya menggambar; tidak menerima input.
 */
class OverlayView(c: Context) : View(c) {

    var aim: Pipeline.Aim? = null
        set(v) { field = v; invalidate() }

    var show: Boolean = true
        set(v) { field = v; invalidate() }

    @Volatile var fps: Int = 0

    private val cueLine = Paint().apply {
        color = Color.parseColor("#00FF66")
        strokeWidth = 7f
        style = Paint.Style.STROKE
        isAntiAlias = true
    }
    private val ghostCircle = Paint().apply {
        color = Color.parseColor("#00FF66")
        strokeWidth = 4f
        style = Paint.Style.STROKE
        isAntiAlias = true
    }
    private val targetLine = Paint().apply {
        color = Color.parseColor("#FFC400")
        strokeWidth = 5f
        style = Paint.Style.STROKE
        isAntiAlias = true
    }
    private val label = Paint().apply {
        color = Color.parseColor("#00FF66")
        textSize = 34f
        isAntiAlias = true
        setShadowLayer(6f, 0f, 0f, Color.BLACK)
    }
    private val hud = Paint().apply {
        color = Color.parseColor("#88FFFFFF")
        textSize = 26f
        isAntiAlias = true
    }

    var ghostRadiusPx: Float = 26f

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!show) return
        val a = aim ?: return

        canvas.drawLine(a.cx, a.cy, a.gx, a.gy, cueLine)
        canvas.drawCircle(a.gx, a.gy, ghostRadiusPx, ghostCircle)
        canvas.drawLine(a.tx, a.ty, a.px, a.py, targetLine)
        canvas.drawText("cut %.1f°".format(a.cut), a.gx + 26f, a.gy - 26f, label)
        if (fps > 0) canvas.drawText("${fps}fps", 24f, height - 32f, hud)
    }
}
