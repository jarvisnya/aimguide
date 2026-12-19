package com.x.aimguide

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View

/**
 * Window PASIF layar penuh: hanya menggambar, tembus sentuh
 * (FLAG_NOT_TOUCHABLE diatur service). Tidak pernah menerima input,
 * jadi game di bawah tetap dapat semua tap dan drag.
 */
class AimOverlayView(c: Context) : View(c) {

    var state: AimState? = null
        set(v) { field = v; invalidate() }

    var show: Boolean = true
        set(v) { field = v; invalidate() }

    private val aimLine = Paint().apply {
        color = Color.parseColor("#00E676"); strokeWidth = 6f
        style = Paint.Style.STROKE; isAntiAlias = true
    }
    private val ghostPaint = Paint().apply {
        color = Color.parseColor("#00E676"); strokeWidth = 4f
        style = Paint.Style.STROKE; isAntiAlias = true
        pathEffect = DashPathEffect(floatArrayOf(12f, 10f), 0f)
    }
    private val targetLine = Paint().apply {
        color = Color.parseColor("#FFC400"); strokeWidth = 4f
        style = Paint.Style.STROKE; isAntiAlias = true
    }
    private val tangentLine = Paint().apply {
        color = Color.parseColor("#66FFFFFF"); strokeWidth = 3f
        style = Paint.Style.STROKE; isAntiAlias = true
        pathEffect = DashPathEffect(floatArrayOf(10f, 14f), 0f)
    }
    private val panel = Paint().apply {
        color = Color.parseColor("#CC000000"); style = Paint.Style.FILL; isAntiAlias = true
    }
    private val big = Paint().apply {
        color = Color.parseColor("#00E676"); textSize = 40f; isAntiAlias = true
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        setShadowLayer(8f, 0f, 0f, Color.BLACK)
    }
    private val small = Paint().apply {
        color = Color.WHITE; textSize = 25f; isAntiAlias = true
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        setShadowLayer(6f, 0f, 0f, Color.BLACK)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val st = state ?: return
        if (!show || !st.placed()) { drawHint(canvas, st); return }

        val r = st.solve()
        val rr = st.ballR

        if (r.valid) {
            // arah target -> pocket
            canvas.drawLine(r.tx, r.ty, r.px, r.py, targetLine)

            // arah bidik: cue -> ghost (titik perhentian bidik)
            canvas.drawLine(r.cx, r.cy, r.gx, r.gy, aimLine)

            // lingkar ghost: di sini pusat bola putih HARUS berhenti saat kontak
            canvas.drawCircle(r.gx, r.gy, rr, ghostPaint)

            // titik sentuh di permukaan bola target
            canvas.drawCircle(r.kx, r.ky, 6f, aimLine)

            // arah cue setelah kontak
            canvas.drawLine(r.gx, r.gy, r.gx + r.tanX * 220f, r.gy + r.tanY * 220f, tangentLine)
        } else if (r.reason.isNotEmpty()) {
            canvas.drawCircle(r.gx, r.gy, rr, ghostPaint)
        }

        drawHud(canvas, r)
    }

    private fun drawHint(canvas: Canvas, st: AimState) {
        panel.alpha = 210
        canvas.drawRoundRect(24f, 24f, 24f + 520f, 24f + 86f, 14f, 14f, panel)
        small.color = Color.WHITE
        canvas.drawText("Tarik lingkaran C, T, P di atas meja", 44f, 76f, small)
        small.color = Color.parseColor("#88FFFFFF")
    }

    private fun drawHud(canvas: Canvas, r: ManualAim.Result) {
        val left = 24f
        val top = 24f
        val cw = 360f
        val chh = 196f
        canvas.drawRoundRect(left, top, left + cw, top + chh, 14f, 14f, panel)

        if (!r.valid) {
            big.color = Color.parseColor("#FF5252")
            canvas.drawText("TIDAK VALID", left + 18f, top + 54f, big)
            small.color = Color.WHITE
            canvas.drawText(r.reason, left + 18f, top + 96f, small)
            big.color = Color.parseColor("#00E676")
            return
        }

        big.color = when {
            r.cut < 30f -> Color.parseColor("#00E676")
            r.cut < 60f -> Color.parseColor("#FFC400")
            else -> Color.parseColor("#FF5252")
        }
        canvas.drawText("cut %.1f°".format(r.cut), left + 18f, top + 54f, big)

        small.color = Color.parseColor("#B0FFFFFF")
        canvas.drawText("bidik %.0f°".format(r.aimDeg), left + 18f, top + 92f, small)
        canvas.drawText("cue→ghost %.0f".format(r.cueDist), left + 18f, top + 124f, small)
        canvas.drawText("tgt→pocket %.0f".format(r.targetDist), left + 18f, top + 156f, small)
        if (r.cut > 60f) {
            small.color = Color.parseColor("#FFC400")
            canvas.drawText("cut tipis, pelan", left + 18f, top + 186f, small)
        }
    }
}
