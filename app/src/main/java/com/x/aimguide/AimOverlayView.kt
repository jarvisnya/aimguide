package com.x.aimguide

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import kotlin.math.hypot

/**
 * Window PASIF layar penuh: hanya menggambar, tembus sentuh
 * (FLAG_NOT_TOUCHABLE diatur service). Tidak pernah menerima input,
 * jadi game di bawah tetap dapat semua tap dan drag.
 *
 * Menggambar:
 *  - garis bidik C -> ghost, diperpanjang sampai rail ("long line")
 *  - lingkaran ghost = titik perhentian bidik
 *  - jalur target -> pocket
 *  - lintasan bola putih setelah kontak + pantulan ("antenna")
 *  - tanda bola penghalang yang menghalangi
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
    /** Garis perpanjangan ke rail: lebih tipis dan lebih redup. */
    private val longLinePaint = Paint().apply {
        color = Color.parseColor("#8000E676"); strokeWidth = 3f
        style = Paint.Style.STROKE; isAntiAlias = true
        pathEffect = DashPathEffect(floatArrayOf(20f, 12f), 0f)
    }
    /** Pantulan: cyan, makin redup tiap pantulan. */
    private val bankPaint = Paint().apply {
        color = Color.parseColor("#FF40C4FF"); strokeWidth = 3f
        style = Paint.Style.STROKE; isAntiAlias = true
        pathEffect = DashPathEffect(floatArrayOf(16f, 12f), 0f)
    }
    private val blockPaint = Paint().apply {
        color = Color.parseColor("#FFFF1744"); strokeWidth = 5f
        style = Paint.Style.STROKE; isAntiAlias = true
    }
    private val blockerFill = Paint().apply {
        color = Color.parseColor("#40FF1744"); style = Paint.Style.FILL; isAntiAlias = true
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

    private val tableRect = RectF()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val st = state ?: return
        if (!show || !st.placed()) { drawHint(canvas, st); return }

        val r = st.solve()
        val rr = st.ballR

        // batas meja: pakai kalau sudah diisi, kalau belum pakai seluruh layar
        tableRect.set(
            if (st.tableR > st.tableL) st.tableL else 0f,
            if (st.tableB > st.tableT) st.tableT else 0f,
            if (st.tableR > st.tableL) st.tableR else width.toFloat(),
            if (st.tableB > st.tableT) st.tableB else height.toFloat()
        )

        if (r.valid) {
            // arah target -> pocket
            canvas.drawLine(r.tx, r.ty, r.px, r.py, targetLine)

            // arah bidik: cue -> ghost (titik perhentian bidik)
            canvas.drawLine(r.cx, r.cy, r.gx, r.gy, aimLine)

            // LONG LINE: lanjutkan arah bidik sampai rail
            if (st.longLine) {
                val (dx, dy) = Rays.norm(r.gx - r.cx, r.gy - r.cy)
                // mulai dari ghost supaya tidak menumpuk garis utama
                val hit = Rays.clipRay(
                    r.gx, r.gy, dx, dy,
                    tableRect.left, tableRect.top, tableRect.right, tableRect.bottom
                )
                if (hit != null) {
                    canvas.drawLine(r.gx, r.gy, hit.first, hit.second, longLinePaint)
                }
            }

            // lingkar ghost: di sini pusat bola putih HARUS berhenti saat kontak
            canvas.drawCircle(r.gx, r.gy, rr, ghostPaint)

            // titik sentuh di permukaan bola target
            canvas.drawCircle(r.kx, r.ky, 6f, aimLine)

            // ANTENNA: arah cue setelah kontak + pantulan
            if (st.showBank) {
                if (r.tanX != 0f || r.tanY != 0f) {
                    val segs = Rays.bankPath(
                        r.gx, r.gy, r.tanX, r.tanY,
                        tableRect.left, tableRect.top, tableRect.right, tableRect.bottom,
                        st.bankCount, maxLen = 2200f
                    )
                    for ((i, s) in segs.withIndex()) {
                        // makin jauh makin redup
                        bankPaint.alpha = (255 - i * 70).coerceAtLeast(90)
                        canvas.drawLine(s.x1, s.y1, s.x2, s.y2, bankPaint)
                    }
                    bankPaint.alpha = 255
                } else {
                    // stun: bola putih berhenti
                    canvas.drawText(
                        "stun", r.gx + rr + 12f, r.gy + 8f, small
                    )
                }
            }
        } else if (r.reason.isNotEmpty()) {
            canvas.drawCircle(r.gx, r.gy, rr, ghostPaint)
        }

        // tanda penghalang: bola yang menghalangi jalur
        drawBlockers(canvas, st, r, rr)

        drawHud(canvas, r)
    }

    private fun drawBlockers(
        canvas: Canvas, st: AimState, r: ManualAim.Result, rr: Float
    ) {
        val bs = st.blockers()
        if (bs.isEmpty()) return

        for (b in bs) {
            canvas.drawCircle(b.x, b.y, rr, blockerFill)
            canvas.drawCircle(b.x, b.y, rr, blockPaint)

            // garis X kalau bola ini benar-benar menghalangi salah satu jalur
            val blocksAim = r.blockDist > 0f &&
                ManualAim.pointSegDist(b.x, b.y, r.cx, r.cy, r.gx, r.gy) < 2f * rr
            val blocksTgt = r.targetBlockDist > 0f &&
                ManualAim.pointSegDist(b.x, b.y, r.kx, r.ky, r.px, r.py) < 2f * rr

            if (blocksAim || blocksTgt) {
                val d = rr * 0.6f
                canvas.drawLine(b.x - d, b.y - d, b.x + d, b.y + d, blockPaint)
                canvas.drawLine(b.x - d, b.y + d, b.x + d, b.y - d, blockPaint)
            }
        }
    }

    private fun drawHint(canvas: Canvas, st: AimState) {
        panel.alpha = 210
        canvas.drawRoundRect(24f, 24f, 24f + 620f, 24f + 86f, 14f, 14f, panel)
        small.color = Color.WHITE
        canvas.drawText("Tarik lingkaran C, T, P di atas meja", 44f, 76f, small)
        small.color = Color.parseColor("#88FFFFFF")
    }

    private fun drawHud(canvas: Canvas, r: ManualAim.Result) {
        val left = 24f
        val top = 24f
        val cw = 400f
        val chh = if (r.valid) 250f else 196f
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

        var y = top + 188f
        if (r.targetBlockDist > 0f) {
            small.color = Color.parseColor("#FF1744")
            canvas.drawText("jalur target terhalang", left + 18f, y, small)
            y += 30f
        }
        if (r.cut > 60f) {
            small.color = Color.parseColor("#FFC400")
            canvas.drawText("cut tipis, pelan", left + 18f, y, small)
        }
    }
}
