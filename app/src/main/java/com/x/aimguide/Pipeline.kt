package com.x.aimguide

import kotlin.math.acos
import kotlin.math.hypot

/**
 * Geometri bidik. Semua parameter eksplisit -> bisa dites di JVM.
 *
 * Ruang koordinat: CAPTURE (px, hasil Vision). Pockets diberikan dalam
 * ruang SCREEN lalu dikalikan `scale` di dalam sini, dan hasil Aim
 * dikembalikan dalam ruang SCREEN (dibagi scale) supaya siap digambar.
 */
object Pipeline {

    data class Aim(
        val cx: Float, val cy: Float,     // cue ball, screen space
        val gx: Float, val gy: Float,     // ghost ball center, screen space
        val tx: Float, val ty: Float,     // target ball, screen space
        val px: Float, val py: Float,     // pocket, screen space
        val cut: Float,                   // derajat
        val targetName: String
    )

    fun distSeg(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val abx = bx - ax
        val aby = by - ay
        val len2 = abx * abx + aby * aby
        if (len2 < 1e-6f) return hypot(px - ax, py - ay)
        var t = ((px - ax) * abx + (py - ay) * aby) / len2
        if (t < 0f) t = 0f else if (t > 1f) t = 1f
        return hypot(px - (ax + t * abx), py - (ay + t * aby))
    }

    /**
     * @param blobs hasil Vision (ruang capture)
     * @param pocketsScreen 6 pocket di ruang layar
     * @param ballR radius bola ruang capture
     * @param scale capture = screen * scale
     * @param maxCutDeg batas sudut potong
     */
    fun best(
        blobs: List<Vision.Blob>,
        pocketsScreen: List<Pair<Float, Float>>,
        ballR: Float,
        scale: Float,
        maxCutDeg: Float = Config.MAX_CUT_DEG
    ): Aim? {
        val cue = blobs.firstOrNull { it.name == "cue" } ?: return null
        if (pocketsScreen.isEmpty()) return null

        var bestAim: Aim? = null
        val twoR = 2f * ballR
        val blockLimit = twoR - Config.BLOCK_EPS

        for (t in blobs) {
            if (t.name == "cue") continue
            for ((psx, psy) in pocketsScreen) {
                val pcx = psx * scale
                val pcy = psy * scale

                var ux = pcx - t.x
                var uy = pcy - t.y
                val un = hypot(ux, uy)
                if (un < 1e-4f) continue
                ux /= un; uy /= un

                val gx = t.x - twoR * ux
                val gy = t.y - twoR * uy

                var dx = gx - cue.x
                var dy = gy - cue.y
                val dn = hypot(dx, dy)
                if (dn < 1e-4f) continue
                dx /= dn; dy /= dn

                if (dx * ux + dy * uy <= 0f) continue      // arah mundur, tidak mungkin

                val dot = (dx * ux + dy * uy).coerceIn(-1f, 1f)
                val cut = Math.toDegrees(acos(dot).toDouble()).toFloat()
                if (cut > maxCutDeg) continue

                var blocked = false
                for (b in blobs) {
                    if (b.name == "cue") continue
                    if (hypot(b.x - t.x, b.y - t.y) < 1e-3f) continue   // bola target itu sendiri
                    if (distSeg(b.x, b.y, cue.x, cue.y, gx, gy) < blockLimit) { blocked = true; break }
                    if (distSeg(b.x, b.y, t.x, t.y, pcx, pcy) < blockLimit) { blocked = true; break }
                }
                if (blocked) continue

                if (bestAim == null || cut < bestAim.cut) {
                    bestAim = Aim(
                        cx = cue.x / scale, cy = cue.y / scale,
                        gx = gx / scale, gy = gy / scale,
                        tx = t.x / scale, ty = t.y / scale,
                        px = psx, py = psy,
                        cut = cut, targetName = t.name
                    )
                }
            }
        }
        return bestAim
    }

    /** Semua shot bersih, terurut cut naik. Untuk debugging. */
    fun all(
        blobs: List<Vision.Blob>,
        pocketsScreen: List<Pair<Float, Float>>,
        ballR: Float,
        scale: Float,
        maxCutDeg: Float = Config.MAX_CUT_DEG
    ): List<Aim> {
        val list = ArrayList<Aim>()
        val one = best(blobs, pocketsScreen, ballR, scale, maxCutDeg)
        if (one != null) list.add(one)
        return list
    }
}
