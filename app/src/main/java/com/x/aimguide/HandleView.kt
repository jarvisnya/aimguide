package com.x.aimguide

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Satu handle yang bisa digeser. Setiap handle punya WINDOW SENDIRI yang
 * kecil dan touchable, sehingga:
 *   - sentuhan di luar handle tetap sampai ke game (window pasif yang
 *     menggambar garis bertipe NOT_TOUCHABLE)
 *   - drag handle tertangkap penuh tanpa perlu toggle flag full-screen
 *     (toggling terbukti bikin tap hilang / flicker)
 */
class HandleView(
    c: Context,
    private val state: AimState,
    private val index: Int
) : View(c) {

    var onDragged: (() -> Unit)? = null
    var onDragEnd: (() -> Unit)? = null

    private val label = when (index) {
        0 -> "C"
        1 -> "T"
        else -> "P"
    }
    private val ringColor = when (index) {
        0 -> Color.parseColor("#4FC3F7")
        1 -> Color.parseColor("#FFC400")
        else -> Color.parseColor("#FF5252")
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
        textSize = 30f
        isAntiAlias = true
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        setShadowLayer(6f, 0f, 0f, Color.BLACK)
    }

    private var downRawX = 0f
    private var downRawY = 0f
    private var lastRawX = 0f
    private var lastRawY = 0f

    /** Ukuran visual handle di dalam window. */
    fun visualRadius(): Float = state.ballR

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) / 2f - 10f
        canvas.drawCircle(cx, cy, r, fill)

        ring.color = ringColor
        canvas.drawCircle(cx, cy, r, ring)

        // tanda titik tengah yang presisi
        canvas.drawCircle(cx, cy, 4f, ring)

        canvas.drawText(label, cx, cy - r + 44f, txt)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = e.rawX; downRawY = e.rawY
                lastRawX = downRawX; lastRawY = downRawY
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

    /** Posisi window dihitung dari titik logis dikurangi setengah ukuran. */
    fun windowX(): Int {
        val (x, _) = state.posOf(index)
        return (x - width / 2f).roundToInt()
    }

    fun windowY(): Int {
        val (_, y) = state.posOf(index)
        return (y - height / 2f).roundToInt()
    }
}
