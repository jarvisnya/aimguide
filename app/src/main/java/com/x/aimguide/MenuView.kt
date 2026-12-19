package com.x.aimguide

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View

/**
 * Panel menu ringkas: 2 baris tombol, ditaruh di bagian BAWAH layar
 * supaya tidak menutupi meja.
 *
 * Baris 1: AUTO 1..6            -> pilih pocket tujuan
 * Baris 2: B1..B4 LONG BANK CLR TBL -> opsi tampilan
 *
 * Kode yang dikirim ke service memakai index 0-based ("B0", "P0") supaya
 * tidak ada salah hitung; labelnya tetap 1-based supaya enak dibaca.
 */
class MenuView(c: Context) : View(c) {

    var state: AimState? = null
    var onCommand: ((String) -> Unit)? = null
    var onClose: (() -> Unit)? = null

    private class Btn(val code: String, val label: String, val row: Int, val col: Int)

    private val buttons = listOf(
        Btn("AUTO", "AUTO", 0, 0),
        Btn("P0", "1", 0, 1),
        Btn("P1", "2", 0, 2),
        Btn("P2", "3", 0, 3),
        Btn("P3", "4", 0, 4),
        Btn("P4", "5", 0, 5),
        Btn("P5", "6", 0, 6),
        Btn("HUD", "HUD", 0, 7),
        Btn("B0", "B1", 1, 0),
        Btn("B1", "B2", 1, 1),
        Btn("B2", "B3", 1, 2),
        Btn("B3", "B4", 1, 3),
        Btn("LONG", "LONG", 1, 4),
        Btn("BANK", "BANK", 1, 5),
        Btn("CLR", "CLR", 1, 6),
        Btn("TBL", "TBL", 1, 7)
    )

    private val cols = 8
    private val rows = 2

    private val bg = Paint().apply {
        color = Color.parseColor("#E60B0F0C"); isAntiAlias = true
    }
    private val cell = Paint().apply {
        color = Color.parseColor("#33FFFFFF"); isAntiAlias = true
    }
    private val cellOn = Paint().apply {
        color = Color.parseColor("#3300E676"); isAntiAlias = true
    }
    private val cellEdge = Paint().apply {
        color = Color.parseColor("#40FFFFFF"); style = Paint.Style.STROKE
        strokeWidth = 2f; isAntiAlias = true
    }
    private val cellEdgeOn = Paint().apply {
        color = Color.parseColor("#FF00E676"); style = Paint.Style.STROKE
        strokeWidth = 3f; isAntiAlias = true
    }
    private val txt = Paint().apply {
        color = Color.WHITE; textSize = 30f; isAntiAlias = true
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val txtOn = Paint().apply {
        color = Color.parseColor("#00E676"); textSize = 30f; isAntiAlias = true
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val caption = Paint().apply {
        color = Color.parseColor("#90FFFFFF"); textSize = 21f; isAntiAlias = true
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
    }

    private val rect = RectF()
    private var downCode: String? = null

    private val padX = 14f
    private val padTop = 46f
    private val padBot = 12f

    override fun onDraw(canvas: Canvas) {
        val st = state
        val w = width.toFloat()
        val h = height.toFloat()

        canvas.drawRoundRect(4f, 4f, w - 4f, h - 4f, 18f, 18f, bg)
        canvas.drawText("pocket  \u2192  pilih 1-6", padX + 4f, 32f, caption)

        val cw = (w - 2 * padX) / cols
        val ch = (h - padTop - padBot) / rows

        for (b in buttons) {
            val l = padX + b.col * cw
            val t = padTop + b.row * ch
            val r = l + cw - 6f
            val bo = t + ch - 8f
            rect.set(l, t, r, bo)

            val on = isOn(st, b.code)
            canvas.drawRoundRect(rect, 10f, 10f, if (on) cellOn else cell)
            canvas.drawRoundRect(rect, 10f, 10f, if (on) cellEdgeOn else cellEdge)

            val cx = (l + r) / 2f
            val cy = (t + bo) / 2f + 10f
            canvas.drawText(b.label, cx, cy, if (on) txtOn else txt)
        }
    }

    /** Status tombol supaya user tahu mana yang sedang aktif. */
    private fun isOn(st: AimState?, code: String): Boolean {
        st ?: return false
        return when {
            code == "AUTO" -> st.pocketLock == AimState.POCKET_AUTO
            code.startsWith("P") -> st.pocketLock == (code.drop(1).toIntOrNull() ?: -99)
            code.startsWith("B") -> {
                val bi = code.drop(1).toIntOrNull() ?: -1
                bi in 0 until AimState.BLOCKER_COUNT && st.blockerX[bi] >= 0f
            }
            code == "LONG" -> st.longLine
            code == "BANK" -> st.showBank
            code == "HUD" -> st.hudShow
            else -> false
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val w = width.toFloat()
        val h = height.toFloat()
        val cw = (w - 2 * padX) / cols
        val ch = (h - padTop - padBot) / rows

        fun hitAt(x: Float, y: Float): String? {
            for (b in buttons) {
                val l = padX + b.col * cw
                val t = padTop + b.row * ch
                if (x >= l && x <= l + cw - 6f && y >= t && y <= t + ch - 8f) {
                    return b.code
                }
            }
            return null
        }

        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downCode = hitAt(e.x, e.y)
                return true
            }
            MotionEvent.ACTION_UP -> {
                val up = hitAt(e.x, e.y)
                if (up != null && up == downCode) {
                    onCommand?.invoke(up)
                    invalidate()
                } else if (up == null && downCode == null) {
                    // tap di luar tombol = tutup menu
                    onClose?.invoke()
                }
                downCode = null
                return true
            }
            MotionEvent.ACTION_CANCEL -> { downCode = null; return true }
        }
        return false
    }
}
