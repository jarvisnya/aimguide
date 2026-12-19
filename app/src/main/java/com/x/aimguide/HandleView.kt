package com.x.aimguide

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot

/**
 * Satu handle yang bisa digeser. Setiap handle punya WINDOW SENDIRI yang
 * kecil dan touchable, sehingga:
 *   - sentuhan di luar handle tetap sampai ke game (window pasif yang
 *     menggambar garis bertipe NOT_TOUCHABLE)
 *   - drag handle tertangkap penuh tanpa perlu toggle flag full-screen
 *     (toggling terbukti bikin tap hilang / flicker)
 *
 * index 0..5 = C, T, TL, TR, BL, BR; index 6..9 = bola penghalang B1..B4
 *
 * Sudut meja digambar sebagai sudut siku (bukan lingkaran penuh) supaya
 * beda jelas dari handle bola.
 */
class HandleView(
    c: Context,
    private val state: AimState,
    private val index: Int
) : View(c) {

    var onDragged: (() -> Unit)? = null
    var onDragEnd: (() -> Unit)? = null

    private val isCorner = index in AimState.TL..AimState.BR

    private val label = when (index) {
        AimState.CUE -> "C"
        AimState.TGT -> "T"
        AimState.TL -> ""
        AimState.TR -> ""
        AimState.BL -> ""
        AimState.BR -> ""
        else -> "B${index - AimState.BLOCKER_FIRST + 1}"
    }
    private val ringColor = when (index) {
        AimState.CUE -> Color.parseColor("#4FC3F7")
        AimState.TGT -> Color.parseColor("#FFC400")
        AimState.TL, AimState.TR, AimState.BL, AimState.BR -> Color.parseColor("#B0FFFFFF")
        else -> Color.parseColor("#FF7043")
    }

    private val ring = Paint().apply {
        color = ringColor
        strokeWidth = 5f
        style = Paint.Style.STROKE
        isAntiAlias = true
    }
    private val fill = Paint().apply {
        color = Color.parseColor("#55000000")
        style = Paint.Style.FILL
        isAntiAlias = true
    }
    private val txt = Paint().apply {
        color = Color.WHITE
        textSize = 26f
        isAntiAlias = true
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        setShadowLayer(6f, 0f, 0f, Color.BLACK)
    }

    private var lastRawX = 0f
    private var lastRawY = 0f

    /** Ukuran visual handle di dalam window. */
    fun visualRadius(): Float = state.ballR

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) / 2f - 10f
        ring.color = ringColor

        if (isCorner) {
            // siku: dua sisi bertemu di titik tengah, menandai sudut meja
            val arm = r * 0.85f
            val off = r * 0.35f
            val lx = cx - off
            val ty = cy - off
            canvas.drawLine(lx, ty, lx + arm, ty, ring)          // horizontal
            canvas.drawLine(lx, ty, lx, ty + arm, ring)          // vertikal
            canvas.drawLine(cx, cy, cx + arm * 0.55f, cy + arm * 0.55f, ring) // diagonal
            canvas.drawCircle(cx, cy, 5f, ring)
        } else {
            canvas.drawCircle(cx, cy, r, fill)
            canvas.drawCircle(cx, cy, r, ring)
            // tanda titik tengah yang presisi
            canvas.drawCircle(cx, cy, 4f, ring)
            canvas.drawText(label, cx, cy - r + 38f, txt)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastRawX = e.rawX; lastRawY = e.rawY
                state.active = index
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.rawX - lastRawX
                val dy = e.rawY - lastRawY
                lastRawX = e.rawX
                lastRawY = e.rawY
                val (px, py) = state.posOf(index)
                state.moveTo(index, px + dx, py + dy)
                onDragged?.invoke()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                onDragEnd?.invoke()
                return true
            }
        }
        return false
    }
}
