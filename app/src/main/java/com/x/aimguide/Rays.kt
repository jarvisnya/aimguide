package com.x.aimguide

import kotlin.math.hypot

/**
 * Matematika sinar: potong garis ke batas meja, lalu pantulkan.
 *
 * Dipakai untuk dua fitur yang di video itu disebut "long line" dan
 * "antenna": memperpanjang garis bidik sampai rail, dan memperlihatkan
 * lintasan setelah kontak beserta satu pantulan.
 *
 * Murni fungsi, tanpa Android, bisa dites di JVM.
 */
object Rays {

    data class Seg(val x1: Float, val y1: Float, val x2: Float, val y2: Float)

    /** Sisi rail yang kena. */
    const val NONE = -1
    const val LEFT = 0
    const val RIGHT = 1
    const val TOP = 2
    const val BOTTOM = 3

    /**
     * Potong sinar (x,y) arah (dx,dy) ke persegi [l,t,r,b].
     * Mengembalikan titik tembus dan sisi yang kena, atau null kalau
     * arahnya nol atau keluar.
     */
    fun clipRay(
        x: Float, y: Float, dx: Float, dy: Float,
        l: Float, t: Float, r: Float, b: Float
    ): Triple<Float, Float, Int>? {
        val noX = dx > -1e-6f && dx < 1e-6f
        val noY = dy > -1e-6f && dy < 1e-6f
        if (noX && noY) return null

        var tx = Float.POSITIVE_INFINITY
        var sideX = NONE
        if (dx > 1e-6f) {
            tx = (r - x) / dx; sideX = RIGHT
        } else if (dx < -1e-6f) {
            tx = (l - x) / dx; sideX = LEFT
        }

        var ty = Float.POSITIVE_INFINITY
        var sideY = NONE
        if (dy > 1e-6f) {
            ty = (b - y) / dy; sideY = BOTTOM
        } else if (dy < -1e-6f) {
            ty = (t - y) / dy; sideY = TOP
        }

        val tt = minOf(tx, ty)
        // tt <= 0 berarti sinar mulai tepat di tepi dan mengarah keluar:
        // tidak ada lintasan di dalam meja, jadi bukan tabrakan.
        if (tt.isInfinite() || tt <= 1e-4f) return null

        val ex = x + dx * tt
        val ey = y + dy * tt
        val side = if (tx <= ty) sideX else sideY
        return Triple(ex, ey, side)
    }

    /** Balik arah setelah menabrak sisi tertentu. */
    fun reflect(dx: Float, dy: Float, side: Int): Pair<Float, Float> = when (side) {
        LEFT, RIGHT -> -dx to dy
        TOP, BOTTOM -> dx to -dy
        else -> dx to dy
    }

    /**
     * Lintasan dengan pantulan.
     *
     * @param bounces jumlah pantulan maksimum (0 = berhenti di rail pertama)
     * @param maxLen  batas total panjang lintasan, supaya tidak menggambar
     *                puluhan segmen pendek saat sudut hampir sejajar rail
     */
    fun bankPath(
        x: Float, y: Float, dx: Float, dy: Float,
        l: Float, t: Float, r: Float, b: Float,
        bounces: Int,
        maxLen: Float
    ): List<Seg> {
        val out = ArrayList<Seg>(bounces + 1)
        var cx = x
        var cy = y
        var vx = dx
        var vy = dy
        var travelled = 0f

        for (i in 0..bounces) {
            val hit = clipRay(cx, cy, vx, vy, l, t, r, b) ?: break
            val ex = hit.first
            val ey = hit.second
            val segLen = hypot(ex - cx, ey - cy)
            if (segLen < 1e-3f) break

            if (travelled + segLen > maxLen) {
                val remain = maxLen - travelled
                if (remain > 1e-3f) {
                    val k = remain / segLen
                    out.add(Seg(cx, cy, cx + (ex - cx) * k, cy + (ey - cy) * k))
                }
                break
            }

            out.add(Seg(cx, cy, ex, ey))
            travelled += segLen

            val nd = reflect(vx, vy, hit.third)
            vx = nd.first
            vy = nd.second
            if (vx > -1e-6f && vx < 1e-6f && vy > -1e-6f && vy < 1e-6f) break

            // geser sedikit ke dalam supaya tidak menembak titik yang sama
            cx = ex + vx * 0.5f
            cy = ey + vy * 0.5f
        }
        return out
    }

    /** Normalisasi vektor; (0,0) kalau panjangnya nol. */
    fun norm(x: Float, y: Float): Pair<Float, Float> {
        val n = hypot(x, y)
        return if (n < 1e-6f) 0f to 0f else x / n to y / n
    }
}
