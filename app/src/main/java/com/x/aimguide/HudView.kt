package com.x.aimguide

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot

/**
 * Panel info (HUD) sebagai WINDOW SENDIRI, bukan digambar di overlay.
 *
 * Kenapa dipisah: user ingin panelnya bisa dipindah ke mana saja dan
 * diperbesar/diperkecil. Kalau tetap di dalam overlay yang
 * FLAG_NOT_TOUCHABLE, panel tidak mungkin menerima sentuhan sama sekali.
 *
 * Interaksi:
 *  - satu jari geser  -> pindahkan panel
 *  - dua jari cubit   -> ubah skala teks (0.6x .. 2.5x)
 *  - tap              -> sembunyikan sebentar (tap lagi untuk muncul)
 *
 * Ukuran window dihitung dari skala supaya teks tidak pernah terpotong.
 */
class HudView(c: Context, private val state: AimState) : View(c) {

    var onMoved: ((Float, Float) -> Unit)? = null
    var onScaled: ((Float) -> Unit)? = null
    var onDragEnd: (() -> Unit)? = null
    var onTap: (() -> Unit)? = null

    private val panel = Paint().apply {
        color = Color.parseColor("#D9000000")
        style = Paint.Style.FILL
        isAntiAlias = true
    }
    private val edge = Paint().apply {
        color = Color.parseColor("#5500E676")
        style = Paint.Style.STROKE
        strokeWidth = 2f
        isAntiAlias = true
    }
    private val big = Paint().apply {
        color = Color.parseColor("#00E676")
        textSize = 40f
        isAntiAlias = true
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        setShadowLayer(8f, 0f, 0f, Color.BLACK)
    }
    private val small = Paint().apply {
        color = Color.WHITE
        textSize = 25f
        isAntiAlias = true
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        setShadowLayer(6f, 0f, 0f, Color.BLACK)
    }
    private val grip = Paint().apply {
        color = Color.parseColor("#8000E676")
        style = Paint.Style.STROKE
        strokeWidth = 3f
        isAntiAlias = true
    }

    // --- gestur
    private var lastX = 0f
    private var lastY = 0f
    private var downX = 0f
    private var downY = 0f
    private var moved = false
    private var pinchStart = 0f
    private var scaleStart = 1f
    private var twoFinger = false

    /** Ukuran teks mengikuti skala; dipakai service untuk hitung window. */
    fun applyScale() {
        val s = state.hudScale
        big.textSize = 40f * s
        small.textSize = 25f * s
        invalidate()
        requestLayout()
    }

    /** Lebar/tinggi yang dibutuhkan untuk isi saat ini. */
    fun measureContent(): Pair<Int, Int> {
        val s = state.hudScale
        val r = state.solve()
        val lines = if (r.valid) 5 else 2
        val needW = if (r.valid) 460f * s else 560f * s
        val needH = (70f + lines * 32f) * s
        return needW.toInt() to needH.toInt()
    }

    override fun onDraw(canvas: Canvas) {
        val s = state.hudScale
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawRoundRect(2f, 2f, w - 2f, h - 2f, 14f * s, 14f * s, panel)
        canvas.drawRoundRect(2f, 2f, w - 2f, h - 2f, 14f * s, 14f * s, edge)

        // pegangan kecil di kanan-atas: tanda panel bisa digeser
        val g = 10f * s
        canvas.drawLine(w - g * 3f, g * 1.4f, w - g * 1.4f, g * 1.4f, grip)
        canvas.drawLine(w - g * 3f, g * 2.2f, w - g * 1.4f, g * 2.2f, grip)

        val left = 16f * s
        val r = state.solve()
        val top = 18f * s

        if (!r.valid) {
            big.color = Color.parseColor("#FF5252")
            big.textSize = 40f * s
            canvas.drawText("TIDAK VALID", left, top + 40f * s, big)
            small.textSize = 25f * s
            small.color = Color.WHITE
            canvas.drawText(r.reason.take(26), left, top + 82f * s, small)
            return
        }

        big.color = when {
            r.cut < 30f -> Color.parseColor("#00E676")
            r.cut < 60f -> Color.parseColor("#FFC400")
            else -> Color.parseColor("#FF5252")
        }
        big.textSize = 40f * s
        canvas.drawText("cut %.1f°".format(r.cut), left, top + 40f * s, big)

        val names = state.pocketNames()
        val used = state.usedPocketIndex()
        val pname = if (used >= 0) names.getOrElse(used) { "P${used + 1}" } else "-"
        val auto = if (state.pocketLock == AimState.POCKET_AUTO) " (auto)" else ""

        small.textSize = 25f * s
        small.color = Color.parseColor("#B0FFFFFF")
        var y = top + 78f * s
        val step = 32f * s
        canvas.drawText("pocket $pname$auto", left, y, small); y += step
        canvas.drawText("bidik %.0f°".format(r.aimDeg), left, y, small); y += step
        canvas.drawText("cue→ghost %.0f".format(r.cueDist), left, y, small); y += step
        canvas.drawText("tgt→pocket %.0f".format(r.targetDist), left, y, small); y += step

        if (r.targetBlockDist > 0f) {
            small.color = Color.parseColor("#FF1744")
            canvas.drawText("jalur target terhalang", left, y, small)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = e.rawX; lastY = e.rawY
                downX = e.rawX; downY = e.rawY
                moved = false
                twoFinger = false
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (e.pointerCount >= 2) {
                    twoFinger = true
                    pinchStart = span(e)
                    scaleStart = state.hudScale
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (twoFinger && e.pointerCount >= 2) {
                    val now = span(e)
                    if (pinchStart > 8f && now > 8f) {
                        val next = (scaleStart * (now / pinchStart)).coerceIn(0.6f, 2.5f)
                        if (kotlin.math.abs(next - state.hudScale) > 0.01f) {
                            state.hudScale = next
                            applyScale()
                            onScaled?.invoke(next)
                        }
                    }
                    return true
                }
                val dx = e.rawX - lastX
                val dy = e.rawY - lastY
                if (hypot(e.rawX - downX, e.rawY - downY) > 18f) moved = true
                lastX = e.rawX; lastY = e.rawY
                if (moved) onMoved?.invoke(dx, dy)
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> return true

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!moved && !twoFinger) onTap?.invoke()
                else if (moved) onDragEnd?.invoke()
                twoFinger = false
                return true
            }
        }
        return false
    }

    private fun span(e: MotionEvent): Float {
        if (e.pointerCount < 2) return 0f
        return hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1))
    }
}
