package com.x.aimguide

import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Geometri bidik MANUAL: tanpa deteksi gambar sama sekali.
 *
 * User menaruh tiga lingkaran di atas game:
 *   C = pusat bola putih (cue)
 *   T = pusat bola target
 *   P = mulut pocket tujuan
 *
 * Lalu dihitung:
 *
 *   u  = normalize(P - T)            arah bola target harus berjalan
 *   G  = T - 2R * u                  posisi PUSAT bola putih saat kontak
 *                                    (ghost ball / titik perhentian bidik)
 *   d  = normalize(G - C)            arah bidik
 *   cut = sudut antara d dan u       makin kecil makin mudah
 *
 * Kontak bola putih menyentuh bola target di:
 *   K = T - R * u
 *
 * Setelah kontak (stun / tanpa spin), bola putih bergerak tegak lurus
 * terhadap arah bola target:
 *   v_perp = d - (d.u)u
 * sehingga pada tembakan lurus bola putih BERHENTI.
 *
 * Semua argumen dalam SATU ruang koordinat (px layar). Murni fungsi,
 * bisa dites di JVM tanpa Android.
 */
object ManualAim {

    data class Result(
        val cx: Float, val cy: Float,
        val tx: Float, val ty: Float,
        val gx: Float, val gy: Float,      // ghost ball = pusat cue saat kontak
        val px: Float, val py: Float,
        val kx: Float, val ky: Float,      // titik sentuh di permukaan bola target
        val tanX: Float, val tanY: Float,  // arah cue ball setelah kontak (unit)
        val cut: Float,                    // derajat
        val aimDeg: Float,                 // arah bidik, derajat, 0 = kanan, 90 = bawah-layar
        val cueDist: Float,                // jarak cue -> ghost
        val targetDist: Float,             // jarak target -> pocket
        val valid: Boolean,
        val reason: String,
        /** jarak bola putih yang menghalangi ke garis bidik, -1 kalau tidak ada */
        val blockDist: Float = -1f,
        /** jarak bola penghalang ke jalur target->pocket, -1 kalau tidak ada */
        val targetBlockDist: Float = -1f
    )

    /** Batas sudut potong. Di atas ini secara praktik tidak masuk. */
    const val MAX_CUT = 88f

    /**
     * Bola penghalang: posisi pusat yang sudah diketahui user.
     * Dipakai untuk memeriksa apakah jalur bidik atau jalur target terhalang.
     */
    data class Blocker(val x: Float, val y: Float)

    fun solve(
        cx: Float, cy: Float,
        tx: Float, ty: Float,
        px: Float, py: Float,
        ballR: Float,
        blockers: List<Blocker> = emptyList()
    ): Result {
        fun fail(reason: String) = Result(
            cx, cy, tx, ty, cx, cy, px, py, tx, ty, 0f, 0f,
            cut = 0f, aimDeg = 0f, cueDist = 0f, targetDist = 0f,
            valid = false, reason = reason
        )

        if (ballR <= 0f) return fail("radius bola belum diatur")

        // target -> pocket
        var ux = px - tx
        var uy = py - ty
        val un = hypot(ux, uy)
        if (un < ballR * 0.30f) return fail("bola target terlalu dekat dengan pocket")
        ux /= un
        uy /= un

        // ghost ball
        val gx = tx - 2f * ballR * ux
        val gy = ty - 2f * ballR * uy

        // cue -> ghost
        var dx = gx - cx
        var dy = gy - cy
        val dn = hypot(dx, dy)
        if (dn < ballR * 0.40f) return fail("bola putih sudah menyentuh titik bidik")
        dx /= dn
        dy /= dn

        // arah mundur: cue harus mendorong target ke arah pocket
        val dot = (dx * ux + dy * uy).coerceIn(-1f, 1f)
        if (dot <= 0.02f) return fail("sudut terlalu datar, arah bidik menjauhi pocket")

        val cut = Math.toDegrees(acos(dot.toDouble())).toFloat()
        val aimDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()

        // titik sentuh di permukaan bola target
        val kx = tx - ballR * ux
        val ky = ty - ballR * uy

        // Arah bola putih setelah kontak: komponen kecepatan yang TEGAK
        // LURUS terhadap garis pusat (u). Bukan sekadar ±perpendicular
        // sembarang — sisinya harus dari proyeksi arah datang.
        //
        //   v      = d                          (arah datang bola putih)
        //   v_perp = d - (d·u)·u                (sisa setelah sebagian
        //                                        dipindahkan ke bola target)
        //
        // Konsekuensi penting: pada tembakan LURUS (d == u), v_perp = 0,
        // jadi bola putih BERHENTI (stun). Bukan lanjut ke samping.
        val perpX = dx - dot * ux
        val perpY = dy - dot * uy
        val perpLen = hypot(perpX, perpY)
        val txv: Float
        val tvy: Float
        if (perpLen < 1e-4f) {
            txv = 0f
            tvy = 0f          // stun: bola putih berhenti di titik kontak
        } else {
            txv = perpX / perpLen
            tvy = perpY / perpLen
        }

        // ---- penghalang ----
        // Jalur bidik: dari pusat cue ke pusat ghost. Bola lain dianggap
        // menghalangi kalau pusatnya lebih dekat dari 2R ke segmen ini
        // (dua bola bersentuhan saat jarak pusat = 2R).
        var blockDist = -1f
        for (bl in blockers) {
            // abaikan bola target dan bola putih itu sendiri: keduanya
            // bukan penghalang bagi jalurnya sendiri
            if (hypot(bl.x - tx, bl.y - ty) < 0.5f * ballR) continue
            if (hypot(bl.x - cx, bl.y - cy) < 0.5f * ballR) continue
            val d = pointSegDist(bl.x, bl.y, cx, cy, gx, gy)
            if (d < 2f * ballR) {
                val along = hypot(bl.x - cx, bl.y - cy)
                if (blockDist < 0f || along < blockDist) blockDist = along
            }
        }

        // Jalur target -> pocket: sama, tapi mulai dari tepi bola target
        var targetBlockDist = -1f
        for (bl in blockers) {
            if (hypot(bl.x - tx, bl.y - ty) < 0.5f * ballR) continue
            if (hypot(bl.x - cx, bl.y - cy) < 0.5f * ballR) continue
            val d = pointSegDist(bl.x, bl.y, kx, ky, px, py)
            if (d < 2f * ballR) {
                val along = hypot(bl.x - kx, bl.y - ky)
                if (targetBlockDist < 0f || along < targetBlockDist) targetBlockDist = along
            }
        }

        val reason = when {
            cut > MAX_CUT -> "cut %.1f° terlalu tipis".format(cut)
            blockDist > 0f && targetBlockDist > 0f -> "jalur bidik & jalur target terhalang"
            blockDist > 0f -> "jalur bidik terhalang di %.0f px".format(blockDist)
            targetBlockDist > 0f -> "jalur target terhalang di %.0f px".format(targetBlockDist)
            else -> ""
        }

        return Result(
            cx = cx, cy = cy, tx = tx, ty = ty,
            gx = gx, gy = gy, px = px, py = py,
            kx = kx, ky = ky,
            tanX = txv, tanY = tvy,
            cut = cut, aimDeg = aimDeg,
            cueDist = dn, targetDist = un,
            valid = cut <= MAX_CUT && blockDist < 0f,
            reason = reason,
            blockDist = blockDist,
            targetBlockDist = targetBlockDist
        )
    }

    /**
     * Pocket terdekat dari bola target yang masih memberi cut masuk akal.
     * Dipakai untuk menaruh handle pocket pertama kali.
     */
    fun nearestPocket(
        tx: Float, ty: Float,
        pockets: List<Pair<Float, Float>>
    ): Pair<Float, Float>? {
        if (pockets.isEmpty()) return null
        return pockets.minByOrNull { (px, py) -> hypot(px - tx, py - ty) }
    }

    /**
     * Skor kelayakan 0..1 untuk memilih di antara beberapa pocket.
     * 1 = lurus sempurna dan dekat, 0 = tidak mungkin.
     */
    fun score(r: Result): Float {
        if (!r.valid) return 0f
        val anglePart = (1f - (r.cut / MAX_CUT)).coerceIn(0f, 1f)
        val distPart = (1f - (r.targetDist / 1400f)).coerceIn(0f, 1f)
        return 0.75f * anglePart + 0.25f * distPart
    }

    /** Jarak titik ke garis, dipakai untuk mendeteksi handle yang hampir segaris. */
    fun pointSegDist(
        px: Float, py: Float,
        ax: Float, ay: Float,
        bx: Float, by: Float
    ): Float {
        val abx = bx - ax
        val aby = by - ay
        val len2 = abx * abx + aby * aby
        if (len2 < 1e-6f) return hypot(px - ax, py - ay)
        var t = ((px - ax) * abx + (py - ay) * aby) / len2
        if (t < 0f) t = 0f else if (t > 1f) t = 1f
        return hypot(px - (ax + t * abx), py - (ay + t * aby))
    }

    /**
     * Titik perhentian bola putih setelah kontak, untuk menggambar
     * garis "ke mana cue lanjut".
     */
    fun stunEnd(r: Result): Pair<Float, Float> =
        (r.gx + r.tanX * 220f) to (r.gy + r.tanY * 220f)
}
