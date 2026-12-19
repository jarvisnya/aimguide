package com.x.aimguide

import kotlin.math.hypot

/**
 * Geometri meja: satu persegi (seperti crop foto) menentukan seluruh meja,
 * lalu 6 mulut pocket diturunkan otomatis dari persegi itu.
 *
 * Konsekuensinya user hanya perlu mengatur 2 titik bola (C dan T) — pocket
 * tidak perlu digeser satu per satu.
 *
 * Orientasi dideteksi dari bentuk persegi:
 *   lebar > tinggi  -> meja rebah, pocket tengah di sisi atas & bawah
 *   tinggi >= lebar -> meja tegak, pocket tengah di sisi kiri & kanan
 */
object TableGeom {

    data class Rect(val l: Float, val t: Float, val r: Float, val b: Float) {

        val w: Float get() = r - l
        val h: Float get() = b - t
        val cx: Float get() = (l + r) * 0.5f
        val cy: Float get() = (t + b) * 0.5f

        /** Persegi harus punya luas yang masuk akal supaya tidak dibagi nol. */
        val valid: Boolean get() = w > 40f && h > 40f

        fun normalized(sw: Float, sh: Float) =
            Rect(l / sw, t / sh, r / sw, b / sh)

        fun scaled(sw: Float, sh: Float) =
            Rect(l * sw, t * sh, r * sw, b * sh)

        fun clampTo(sw: Float, sh: Float) = Rect(
            l.coerceIn(0f, sw), t.coerceIn(0f, sh),
            r.coerceIn(0f, sw), b.coerceIn(0f, sh)
        )
    }

    /**
     * Mulut pocket digeser sedikit ke dalam dari rail. Pocket asli berada
     * tepat di tepi, tapi titik tujuan bidik yang enak dipakai ada sedikit
     * di dalam mulut.
     */
    const val INSET_FRAC = 0.015f

    /** Nama pendek untuk HUD dan menu. */
    val NAMES_WIDE = listOf("K-A", "A-T", "K-A2", "K-B", "B-T", "K-B2")
    val NAMES_TALL = listOf("K-A", "Ka-A", "K-T", "Ka-T", "K-B", "Ka-B")

    fun isWide(rect: Rect): Boolean = rect.w >= rect.h

    /**
     * 6 titik pocket dari persegi meja. Urutan tetap supaya bisa dipilih
     * lewat menu (P1..P6).
     */
    fun pockets(rect: Rect): List<Pair<Float, Float>> {
        if (!rect.valid) return emptyList()

        val ix = rect.w * INSET_FRAC
        val iy = rect.h * INSET_FRAC

        return if (isWide(rect)) {
            listOf(
                (rect.l + ix) to (rect.t + iy),   // 1 kiri-atas
                rect.cx to (rect.t + iy),         // 2 atas-tengah
                (rect.r - ix) to (rect.t + iy),   // 3 kanan-atas
                (rect.l + ix) to (rect.b - iy),   // 4 kiri-bawah
                rect.cx to (rect.b - iy),         // 5 bawah-tengah
                (rect.r - ix) to (rect.b - iy)    // 6 kanan-bawah
            )
        } else {
            listOf(
                (rect.l + ix) to (rect.t + iy),   // 1 kiri-atas
                (rect.r - ix) to (rect.t + iy),   // 2 kanan-atas
                (rect.l + ix) to rect.cy,         // 3 kiri-tengah
                (rect.r - ix) to rect.cy,         // 4 kanan-tengah
                (rect.l + ix) to (rect.b - iy),   // 5 kiri-bawah
                (rect.r - ix) to (rect.b - iy)    // 6 kanan-bawah
            )
        }
    }

    fun pocketNames(rect: Rect): List<String> =
        if (isWide(rect)) NAMES_WIDE else NAMES_TALL

    /** Pocket terdekat dari satu titik; dipakai sebagai fallback. */
    fun nearestIndex(x: Float, y: Float, pockets: List<Pair<Float, Float>>): Int {
        if (pockets.isEmpty()) return -1
        var best = 0
        var bestD = Float.MAX_VALUE
        for ((i, p) in pockets.withIndex()) {
            val d = hypot(p.first - x, p.second - y)
            if (d < bestD) { bestD = d; best = i }
        }
        return best
    }

    data class Choice(
        val index: Int,
        val result: ManualAim.Result,
        val score: Float
    )

    /**
     * Pilih pocket yang memberi tembakan terbaik.
     *
     * Semua pocket dicoba lewat ManualAim.solve, lalu diambil skor tertinggi.
     * Kalau tidak ada yang valid, kembalikan pocket terdekat supaya user tetap
     * melihat alasan penolakannya (mis. "cut terlalu tipis").
     */
    fun bestPocket(
        cx: Float, cy: Float,
        tx: Float, ty: Float,
        ballR: Float,
        pockets: List<Pair<Float, Float>>,
        blockers: List<ManualAim.Blocker> = emptyList()
    ): Choice? {
        if (pockets.isEmpty()) return null

        var best: Choice? = null
        for ((i, p) in pockets.withIndex()) {
            val r = ManualAim.solve(cx, cy, tx, ty, p.first, p.second, ballR, blockers)
            val s = ManualAim.score(r)
            if (best == null || s > best.score) {
                best = Choice(i, r, s)
            }
        }
        if (best != null && best.score > 0f) return best

        // tidak ada yang valid: tampilkan yang paling dekat supaya alasannya jelas
        val ni = nearestIndex(tx, ty, pockets)
        val p = pockets[ni]
        return Choice(
            ni,
            ManualAim.solve(cx, cy, tx, ty, p.first, p.second, ballR, blockers),
            0f
        )
    }

    /** Pocket yang dipakai: index terkunci, atau hasil pilihan otomatis. */
    fun resolvePocket(
        lock: Int,
        cx: Float, cy: Float,
        tx: Float, ty: Float,
        ballR: Float,
        pockets: List<Pair<Float, Float>>,
        blockers: List<ManualAim.Blocker>
    ): Choice? {
        if (pockets.isEmpty()) return null
        if (lock in pockets.indices) {
            val p = pockets[lock]
            val r = ManualAim.solve(cx, cy, tx, ty, p.first, p.second, ballR, blockers)
            return Choice(lock, r, ManualAim.score(r))
        }
        return bestPocket(cx, cy, tx, ty, ballR, pockets, blockers)
    }
}
