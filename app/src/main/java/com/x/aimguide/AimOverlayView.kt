package com.x.aimguide

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View

/**
 * Window PASIF layar penuh: hanya menggambar, tembus sentuh
 * (FLAG_NOT_TOUCHABLE diatur service). Tidak pernah menerima input,
 * jadi game di bawah tetap dapat semua tap dan drag.
 *
 * Menggambar:
 *  - persegi meja (gaya crop foto) + 6 mulut pocket hasil turunan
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

    /** Sorot pocket yang sedang dipakai, lebih besar dari yang lain. */
    var showPocketLabels: Boolean = true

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
    /** Batas meja: garis tipis putus-putus, tidak boleh mengganggu pandangan. */
    private val tablePaint = Paint().apply {
        color = Color.parseColor("#66FFFFFF"); strokeWidth = 2f
        style = Paint.Style.STROKE; isAntiAlias = true
        pathEffect = DashPathEffect(floatArrayOf(14f, 12f), 0f)
    }
    /** Pocket yang tidak dipakai: abu-abu kecil. */
    private val pocketIdle = Paint().apply {
        color = Color.parseColor("#70FFFFFF"); strokeWidth = 2f
        style = Paint.Style.STROKE; isAntiAlias = true
    }
    /** Pocket terpilih: kuning tebal. */
    private val pocketOn = Paint().apply {
        color = Color.parseColor("#FFFFC400"); strokeWidth = 4f
        style = Paint.Style.STROKE; isAntiAlias = true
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
    private val tiny = Paint().apply {
        color = Color.WHITE; textSize = 19f; isAntiAlias = true
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        setShadowLayer(5f, 0f, 0f, Color.BLACK)
    }

    private val tableRect = RectF()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val st = state ?: return
        if (!show) return

        val rect = st.tableRect()
        val pockets = st.pockets()
        val used = st.usedPocketIndex()

        // batas meja: dari persegi user, fallback seluruh layar
        if (rect.valid) {
            tableRect.set(rect.l, rect.t, rect.r, rect.b)
        } else {
            tableRect.set(0f, 0f, width.toFloat(), height.toFloat())
        }

        // Bingkai meja + pocket selalu tampil supaya user bisa menyetel
        // persegi walau bola belum ditaruh.
        drawTable(canvas, rect, pockets, used)

        if (!st.placed()) {
            drawHint(canvas, st)
            return
        }

        val r = st.solve()
        val rr = st.ballR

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
                    canvas.drawText("stun", r.gx + rr + 12f, r.gy + 8f, small)
                }
            }
        } else if (r.reason.isNotEmpty()) {
            canvas.drawCircle(r.gx, r.gy, rr, ghostPaint)
        }

        // tanda penghalang: bola yang menghalangi jalur
        drawBlockers(canvas, st, r, rr)

        drawHud(canvas, st, r, used)
    }

    /**
     * Bingkai meja + 6 pocket. Pocket yang dipakai diberi cincin kuning
     * dan label, sisanya titik kecil supaya tidak menutupi meja.
     */
    private fun drawTable(
        canvas: Canvas,
        rect: TableGeom.Rect,
        pockets: List<Pair<Float, Float>>,
        used: Int
    ) {
        if (!rect.valid) return

        canvas.drawRect(rect.l, rect.t, rect.r, rect.b, tablePaint)

        val names = TableGeom.pocketNames(rect)
        for ((i, p) in pockets.withIndex()) {
            val on = i == used
            val rad = if (on) 22f else 13f
            canvas.drawCircle(p.first, p.second, rad, if (on) pocketOn else pocketIdle)
            if (on) canvas.drawCircle(p.first, p.second, rad * 0.45f, pocketOn)

            if (showPocketLabels && on) {
                tiny.color = Color.parseColor("#FFC400")
                drawLabel(canvas, names.getOrElse(i) { "P${i + 1}" }, p.first, p.second + rad + 20f)
                tiny.color = Color.WHITE
            }
        }
    }

    /** Teks dengan latar gelap supaya terbaca di atas felt terang. */
    private fun drawLabel(canvas: Canvas, text: String, x: Float, y: Float) {
        val w = tiny.measureText(text) + 12f
        canvas.drawRoundRect(x - w / 2f, y - 16f, x + w / 2f, y + 5f, 6f, 6f, panel)
        canvas.drawText(text, x, y, tiny)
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
        canvas.drawRoundRect(24f, 24f, 24f + 700f, 24f + 86f, 14f, 14f, panel)
        small.color = Color.WHITE
        val msg = if (!st.tableSet()) "Setel 4 sudut meja, lalu geser C dan T"
        else "Geser C (bola putih) dan T (bola target)"
        canvas.drawText(msg, 44f, 76f, small)
        small.color = Color.parseColor("#88FFFFFF")
        panel.alpha = 255
    }

    private fun drawHud(
        canvas: Canvas,
        st: AimState,
        r: ManualAim.Result,
        used: Int
    ) {
        val left = 24f
        val top = 24f
        val cw = 430f
        val chh = if (r.valid) 286f else 200f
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

        val names = st.pocketNames()
        val pname = if (used >= 0) names.getOrElse(used) { "P${used + 1}" } else "-"
        val auto = if (st.pocketLock == AimState.POCKET_AUTO) " (auto)" else ""

        small.color = Color.parseColor("#B0FFFFFF")
        canvas.drawText("pocket $pname$auto", left + 18f, top + 92f, small)
        canvas.drawText("bidik %.0f°".format(r.aimDeg), left + 18f, top + 124f, small)
        canvas.drawText("cue→ghost %.0f".format(r.cueDist), left + 18f, top + 156f, small)
        canvas.drawText("tgt→pocket %.0f".format(r.targetDist), left + 18f, top + 188f, small)

        var y = top + 220f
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
