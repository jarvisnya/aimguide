package com.x.aimguide

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View

/**
 * Panel menu kecil yang muncul saat bubble ditekan lama.
 * Tombol: B1..B4 (bola penghalang), LONG, BANK, CLR.
 *
 * Panel ini window sendiri dan touchable; menutup sendiri setelah satu
 * pilihan ditekan, supaya tidak menutupi meja terus-menerus.
 */
class MenuView(c: Context) : View(c) {

    var state: AimState? = null

    var onClose: (() -> Unit)? = null

    /** Aksi yang dipilih: "B0".."B3", "LONG", "BANK", "CLR". */
    var onCommand: ((String) -> Unit)? = null

    private val label = Paint().apply {
        color = Color.WHITE; textSize = 30f; isAntiAlias = true
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val onPaint = Paint().apply {
        color = Color.parseColor("#CC00E676"); style = Paint.Style.FILL; isAntiAlias = true
    }
    private val offPaint = Paint().apply {
        color = Color.parseColor("#CC2A2A2A"); style = Paint.Style.FILL; isAntiAlias = true
    }
    private val edge = Paint().apply {
        color = Color.parseColor("#FF00E676"); style = Paint.Style.STROKE
        strokeWidth = 3f; isAntiAlias = true
    }

    /** Definisi tombol: kode, label, rect. Diisi di onSizeChanged. */
    private data class Btn(val code: String, val text: String, val r: RectF)

    private var btns: List<Btn> = emptyList()
    private var pressed = -1

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        val cols = 4
        val pad = 10f
        val cw = (w - pad * (cols + 1)) / cols
        val ch = (h - pad * 3) / 2f

        val codes = listOf("B1", "B2", "B3", "B4", "LONG", "BANK", "CLR", "")
        val texts = listOf("B1", "B2", "B3", "B4", "LONG", "BANK", "CLR", "")
        val out = ArrayList<Btn>(8)
        for (i in 0 until 8) {
            val col = i % cols
            val row = i / cols
            val l = pad + col * (cw + pad)
            val t = pad + row * (ch + pad)
            out.add(Btn(codes[i], texts[i], RectF(l, t, l + cw, t + ch)))
        }
        btns = out
    }

    override fun onDraw(canvas: Canvas) {
        val st = state
        for ((i, b) in btns.withIndex()) {
            if (b.code.isEmpty()) continue
            val isOn = when (b.code) {
                "LONG" -> st?.longLine == true
                "BANK" -> st?.showBank == true
                "CLR" -> false
                else -> {
                    val bi = b.code.drop(1).toIntOrNull()?.minus(1) ?: -1
                    bi >= 0 && (st?.blockerUsed(bi) == true)
                }
            }
            val fill = if (i == pressed) edge else if (isOn) onPaint else offPaint
            canvas.drawRoundRect(b.r, 12f, 12f, fill)
            if (isOn) canvas.drawRoundRect(b.r, 12f, 12f, edge)
            label.color = if (isOn) Color.parseColor("#00120A") else Color.WHITE
            canvas.drawText(b.text, b.r.centerX(), b.r.centerY() + 10f, label)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = e.x
        val y = e.y
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressed = btns.indexOfFirst { it.code.isNotEmpty() && it.r.contains(x, y) }
                invalidate()
                return pressed >= 0
            }
            MotionEvent.ACTION_UP -> {
                val i = btns.indexOfFirst { it.code.isNotEmpty() && it.r.contains(x, y) }
                if (i >= 0 && i == pressed) {
                    val code = btns[i].code
                    onCommand?.invoke(
                        when (code) {
                            "LONG" -> "LONG"
                            "BANK" -> "BANK"
                            "CLR" -> "CLR"
                            else -> "B" + (code.drop(1).toInt() - 1)
                        }
                    )
                }
                pressed = -1
                invalidate()
                onClose?.invoke()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                pressed = -1
                invalidate()
                onClose?.invoke()
                return true
            }
        }
        return false
    }
}
