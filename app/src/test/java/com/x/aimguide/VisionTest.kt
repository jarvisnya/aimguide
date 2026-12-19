package com.x.aimguide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/**
 * Test Vision terhadap kondisi yang terukur di frame asli 1600x720:
 * radius bola 14.5 px, felt rgb(58,153,187), bola punya lingkaran nomor
 * putih di tengah (r <= 0.5R) yang TIDAK boleh dipakai vote warna.
 */
class VisionTest {

    private fun argb(r: Int, g: Int, b: Int) =
        (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    private val BALL_R = 14
    private val FELT = argb(58, 153, 187)          // terukur dari frame asli

    /**
     * Kanvas meja + bola, digambar seperti game:
     *  - badan warna penuh
     *  - lingkaran nomor putih di tengah radius 0.5R
     *  - highlight putih kecil di kiri atas
     */
    private fun table(
        w: Int, h: Int,
        balls: List<Triple<Int, Int, Triple<Int, Int, Int>>>
    ): IntArray {
        val px = IntArray(w * h) { FELT }
        for ((bx, by, c) in balls) {
            val r = BALL_R
            for (y in (by - r)..(by + r)) {
                if (y < 0 || y >= h) continue
                for (x in (bx - r)..(bx + r)) {
                    if (x < 0 || x >= w) continue
                    val dx = x - bx
                    val dy = y - by
                    if (dx * dx + dy * dy > r * r) continue
                    px[y * w + x] = argb(c.first, c.second, c.third)
                }
            }
            val nr = (r * 0.50f).toInt()
            for (y in (by - nr)..(by + nr)) {
                if (y < 0 || y >= h) continue
                for (x in (bx - nr)..(bx + nr)) {
                    if (x < 0 || x >= w) continue
                    val dx = x - bx
                    val dy = y - by
                    if (dx * dx + dy * dy > nr * nr) continue
                    px[y * w + x] = argb(248, 248, 246)
                }
            }
            val hx = bx - (r * 0.45f).toInt()
            val hy = by - (r * 0.45f).toInt()
            for (y in (hy - 2)..(hy + 2)) {
                for (x in (hx - 2)..(hx + 2)) {
                    if (x < 0 || y < 0 || x >= w || y >= h) continue
                    px[y * w + x] = argb(255, 255, 255)
                }
            }
        }
        return px
    }

    private fun find(px: IntArray, w: Int, h: Int) =
        Vision.findBalls(px, w, h, BALL_R.toFloat())

    @Test
    fun hsvConversionSanity() {
        val white = Vision.rgbToHsv(argb(255, 255, 255))
        assertEquals(0f, white[1], 0.02f)
        assertEquals(1f, white[2], 0.02f)

        val red = Vision.rgbToHsv(argb(255, 0, 0))
        assertTrue(red[0] < 1f || red[0] > 359f)
        assertEquals(1f, red[1], 0.02f)

        assertEquals(120f, Vision.rgbToHsv(argb(0, 255, 0))[0], 1f)
        assertEquals(240f, Vision.rgbToHsv(argb(0, 0, 255))[0], 1f)
    }

    @Test
    fun classifyUsesMeasuredCentroids() {
        // centroid terukur: yellow 40, orange 24, red 356, maroon 10,
        // green 130, blue 216, purple 266
        assertEquals(2, Vision.classify(40f, 0.90f, 0.90f))    // yellow
        assertEquals(6, Vision.classify(24f, 0.90f, 0.85f))    // orange
        assertEquals(4, Vision.classify(356f, 0.90f, 0.85f))   // red
        assertEquals(7, Vision.classify(130f, 0.85f, 0.50f))   // green
        assertEquals(3, Vision.classify(216f, 0.75f, 0.70f))   // blue
        assertEquals(5, Vision.classify(266f, 0.75f, 0.50f))   // purple
        // maroon = merah dengan value rendah
        assertEquals(8, Vision.classify(10f, 0.90f, 0.34f))
        // hitam
        assertEquals(9, Vision.classify(0f, 0.10f, 0.04f))
        // netral terang = bukan kelas warna (cue ditangani voteBand)
        assertEquals(0, Vision.classify(200f, 0.10f, 0.90f))
    }

    @Test
    fun detectsSingleCueBall() {
        val w = 400; val h = 300
        val px = table(w, h, listOf(Triple(200, 150, Triple(250, 250, 250))))
        val blobs = find(px, w, h)
        assertEquals(
            "harus tepat 1 blob: ${blobs.map { "${it.name}@${it.x},${it.y}" }}",
            1, blobs.size
        )
        assertEquals("cue", blobs[0].name)
        assertEquals(200f, blobs[0].x, 3f)
        assertEquals(150f, blobs[0].y, 3f)
    }

    @Test
    fun detectsAllColorsSeparately() {
        val w = 500; val h = 400
        val px = table(w, h, listOf(
            Triple(80, 100, Triple(255, 255, 255)),   // cue
            Triple(180, 100, Triple(225, 200, 40)),   // yellow
            Triple(280, 100, Triple(40, 110, 200)),   // blue
            Triple(380, 100, Triple(200, 45, 50)),    // red
            Triple(80, 250, Triple(35, 150, 55)),     // green
            Triple(180, 250, Triple(70, 40, 130)),    // purple
            Triple(280, 250, Triple(230, 125, 40)),   // orange
            Triple(380, 250, Triple(15, 15, 15))      // black
        ))
        val blobs = find(px, w, h)
        assertEquals(
            "semua 8 harus terdeteksi: ${blobs.map { it.name }}",
            8, blobs.size
        )
        val names = blobs.map { it.name }.toSet()
        for (n in listOf("cue", "yellow", "blue", "red", "green", "purple", "orange", "black")) {
            assertTrue("$n harus ada, dapat $names", names.contains(n))
        }
    }

    /**
     * Kasus kritis: bola MENEMPEL seperti rack 8 Ball Pool.
     * Jarak pusat = 2R. CC gabungan akan melebur; distance transform harus
     * memisahkan.
     */
    @Test
    fun separatesTouchingBalls() {
        val w = 500; val h = 400
        val dx = (BALL_R * 2 * cos(0.0)).toInt()
        val dy = (BALL_R * 2 * sin(0.0)).toInt()
        val cx = 150; val cy = 200
        val px = table(w, h, listOf(
            Triple(cx, cy, Triple(255, 255, 255)),
            Triple(cx + dx, cy + dy, Triple(225, 200, 40)),
            Triple(cx + 2 * dx, cy + 2 * dy, Triple(40, 110, 200)),
            Triple(cx + 3 * dx, cy + 3 * dy, Triple(200, 45, 50))
        ))
        val blobs = find(px, w, h)
        assertTrue(
            "4 bola menempel harus jadi >=3 blob terpisah, dapat ${blobs.size}: " +
                blobs.map { "${it.name}@${it.x.toInt()},${it.y.toInt()}" },
            blobs.size >= 3
        )
        assertTrue("cue terdeteksi", blobs.map { it.name }.contains("cue"))
    }

    @Test
    fun ignoresTinyNoise() {
        val w = 300; val h = 200
        val px = table(w, h, emptyList())
        px[50 * w + 50] = argb(255, 255, 255)
        px[51 * w + 51] = argb(255, 255, 255)
        val blobs = find(px, w, h)
        assertTrue("noise 2px tidak boleh jadi blob", blobs.isEmpty())
    }

    @Test
    fun emptyTableReturnsEmpty() {
        val w = 300; val h = 200
        val blobs = find(table(w, h, emptyList()), w, h)
        assertTrue("meja kosong", blobs.isEmpty())
    }

    @Test
    fun ballRadiusReportedNearTruth() {
        val w = 400; val h = 300
        val px = table(w, h, listOf(Triple(200, 150, Triple(225, 200, 40))))
        val blobs = find(px, w, h)
        assertEquals(1, blobs.size)
        assertTrue(
            "radius harus dekat ${BALL_R}px, dapat ${blobs[0].r}",
            blobs[0].r in (BALL_R * 0.70f)..(BALL_R * 1.35f)
        )
    }
}
