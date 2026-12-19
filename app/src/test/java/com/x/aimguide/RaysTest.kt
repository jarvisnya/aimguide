package com.x.aimguide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * Uji potong sinar ke rail + pantulan. Ini yang dipakai fitur "long line"
 * dan "antenna" dari konsep video.
 */
class RaysTest {

    private val l = 0f
    private val t = 0f
    private val r = 1000f
    private val b = 500f

    /** Sinar mendatar ke kanan dari tengah: harus kena rail kanan. */
    @Test
    fun horizontalHitsRightRail() {
        val hit = Rays.clipRay(100f, 250f, 1f, 0f, l, t, r, b)
        assertNotNull(hit)
        assertEquals(1000f, hit!!.first, 0.01f)
        assertEquals(250f, hit.second, 0.01f)
        assertEquals(Rays.RIGHT, hit.third)
    }

    @Test
    fun horizontalLeftHitsLeftRail() {
        val hit = Rays.clipRay(100f, 250f, -1f, 0f, l, t, r, b)!!
        assertEquals(0f, hit.first, 0.01f)
        assertEquals(Rays.LEFT, hit.third)
    }

    @Test
    fun verticalDownHitsBottomRail() {
        val hit = Rays.clipRay(500f, 100f, 0f, 1f, l, t, r, b)!!
        assertEquals(500f, hit.first, 0.01f)
        assertEquals(500f, hit.second, 0.01f)
        assertEquals(Rays.BOTTOM, hit.third)
    }

    @Test
    fun verticalUpHitsTopRail() {
        val hit = Rays.clipRay(500f, 100f, 0f, -1f, l, t, r, b)!!
        assertEquals(0f, hit.second, 0.01f)
        assertEquals(Rays.TOP, hit.third)
    }

    /** Diagonal 45 derajat dari pojok kiri-atas harus kena pojok kanan-bawah. */
    @Test
    fun diagonalHitsCorner() {
        // dari (0,0) arah (1,1) -> x capai 1000 dulu (t=1000), y capai 500 (t=500)
        // jadi kena bottom di (500,500)
        val hit = Rays.clipRay(0f, 0f, 1f, 1f, l, t, r, b)!!
        assertEquals(500f, hit.first, 0.01f)
        assertEquals(500f, hit.second, 0.01f)
        assertEquals(Rays.BOTTOM, hit.third)
    }

    @Test
    fun zeroVectorReturnsNull() {
        assertNull(Rays.clipRay(500f, 250f, 0f, 0f, l, t, r, b))
    }

    /** Arah keluar dari kotak (mulai di tepi, menuju luar) harus null. */
    @Test
    fun outwardRayReturnsNull() {
        assertNull(Rays.clipRay(1000f, 250f, 1f, 0f, l, t, r, b))
    }

    @Test
    fun reflectFlipsCorrectAxis() {
        assertEquals(-1f to 0.5f, Rays.reflect(1f, 0.5f, Rays.RIGHT))
        assertEquals(1f to 0.5f, Rays.reflect(-1f, 0.5f, Rays.LEFT))
        assertEquals(0.3f to -0.9f, Rays.reflect(0.3f, 0.9f, Rays.BOTTOM))
        assertEquals(0.3f to 0.9f, Rays.reflect(0.3f, -0.9f, Rays.TOP))
    }

    /** Satu pantulan: 2 segmen, segmen kedua arahnya sudah dibalik. */
    @Test
    fun oneBounceGivesTwoSegments() {
        val segs = Rays.bankPath(100f, 250f, 1f, 0f, l, t, r, b, bounces = 1, maxLen = 5000f)
        assertEquals(2, segs.size)
        // segmen 1: (100,250) -> (1000,250)
        assertEquals(100f, segs[0].x1, 0.01f)
        assertEquals(1000f, segs[0].x2, 0.01f)
        // segmen 2: balik ke kiri
        assertEquals(1000f, segs[1].x1, 0.5f)
        assertTrue("segmen 2 harus bergerak ke kiri", segs[1].x2 < segs[1].x1)
    }

    /** Tanpa pantulan: 1 segmen saja, berhenti di rail. */
    @Test
    fun zeroBounceGivesOneSegment() {
        val segs = Rays.bankPath(100f, 250f, 1f, 0f, l, t, r, b, bounces = 0, maxLen = 5000f)
        assertEquals(1, segs.size)
        assertEquals(1000f, segs[0].x2, 0.01f)
    }

    /** maxLen harus memotong lintasan, bukan mengabaikannya. */
    @Test
    fun maxLenTruncates() {
        val segs = Rays.bankPath(100f, 250f, 1f, 0f, l, t, r, b, bounces = 3, maxLen = 300f)
        assertTrue("harus ada segmen", segs.isNotEmpty())
        val total = segs.sumOf { hypot(it.x2 - it.x1, it.y2 - it.y1).toDouble() }.toFloat()
        assertEquals(300f, total, 1f)
    }

    /** Semua segmen harus tetap di dalam meja. */
    @Test
    fun allSegmentsStayInsideTable() {
        val segs = Rays.bankPath(500f, 250f, 0.6f, 0.8f, l, t, r, b, bounces = 4, maxLen = 4000f)
        for (s in segs) {
            assertTrue("x1=${s.x1}", s.x1 >= l - 1f && s.x1 <= r + 1f)
            assertTrue("x2=${s.x2}", s.x2 >= l - 1f && s.x2 <= r + 1f)
            assertTrue("y1=${s.y1}", s.y1 >= t - 1f && s.y1 <= b + 1f)
            assertTrue("y2=${s.y2}", s.y2 >= t - 1f && s.y2 <= b + 1f)
        }
    }

    /** Pantulan tidak boleh berhenti terlalu cepat karena mentok di titik sama. */
    @Test
    fun fourBouncesGiveFiveSegments() {
        val segs = Rays.bankPath(500f, 250f, 0.8f, 0.6f, l, t, r, b, bounces = 4, maxLen = 4000f)
        assertEquals(5, segs.size)
    }

    @Test
    fun normHandlesZero() {
        assertEquals(0f to 0f, Rays.norm(0f, 0f))
        val (x, y) = Rays.norm(3f, 4f)
        assertEquals(0.6f, x, 1e-4f)
        assertEquals(0.8f, y, 1e-4f)
    }
}
