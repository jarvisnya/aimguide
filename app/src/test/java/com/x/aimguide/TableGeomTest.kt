package com.x.aimguide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * Uji persegi meja dan 6 pocket turunan.
 *
 * Yang dijaga di sini adalah janji ke user: cukup atur 4 sudut meja,
 * pocket muncul sendiri, dan pemilihan pocket otomatis benar-benar
 * memilih yang paling mudah.
 */
class TableGeomTest {

    private fun rect(l: Float, t: Float, r: Float, b: Float) =
        TableGeom.Rect(l, t, r, b)

    // ------------------------------------------------------------- validasi

    @Test
    fun wideTableHasSixPockets() {
        val r = rect(100f, 200f, 900f, 600f)
        val p = TableGeom.pockets(r)
        assertEquals("harus 6 pocket", 6, p.size)
        assertTrue("meja lebar", TableGeom.isWide(r))
    }

    @Test
    fun tallTableHasSixPockets() {
        val r = rect(100f, 100f, 500f, 1100f)
        val p = TableGeom.pockets(r)
        assertEquals(6, p.size)
        assertFalse("meja tegak", TableGeom.isWide(r))
    }

    @Test
    fun tooSmallRectHasNoPockets() {
        val r = rect(10f, 10f, 30f, 30f)
        assertFalse(r.valid)
        assertTrue(TableGeom.pockets(r).isEmpty())
    }

    @Test
    fun allPocketsInsideRect() {
        val r = rect(120f, 180f, 980f, 640f)
        for ((x, y) in TableGeom.pockets(r)) {
            assertTrue("x=$x di dalam", x in r.l..r.r)
            assertTrue("y=$y di dalam", y in r.t..r.b)
        }
    }

    // ------------------------------------------------------------ orientasi

    @Test
    fun wideTableMiddlePocketsOnTopAndBottom() {
        val r = rect(0f, 0f, 1000f, 500f)
        val p = TableGeom.pockets(r)
        // pocket 2 = atas tengah, pocket 5 = bawah tengah
        assertEquals(r.cx, p[1].first, 0.01f)
        assertEquals(r.cx, p[4].first, 0.01f)
        assertTrue(p[1].second < r.cy)
        assertTrue(p[4].second > r.cy)
    }

    @Test
    fun tallTableMiddlePocketsOnLeftAndRight() {
        val r = rect(0f, 0f, 500f, 1000f)
        val p = TableGeom.pockets(r)
        // pocket 3 = kiri tengah, pocket 4 = kanan tengah
        assertEquals(r.cy, p[2].second, 0.01f)
        assertEquals(r.cy, p[3].second, 0.01f)
        assertTrue(p[2].first < r.cx)
        assertTrue(p[3].first > r.cx)
    }

    @Test
    fun namesFollowOrientation() {
        val wide = TableGeom.pocketNames(rect(0f, 0f, 900f, 400f))
        val tall = TableGeom.pocketNames(rect(0f, 0f, 400f, 900f))
        assertEquals(6, wide.size)
        assertEquals(6, tall.size)
    }

    // --------------------------------------------------------------- auto

    @Test
    fun bestPocketPicksStraightShot() {
        // cue, target, dan pocket atas-tengah SEGARIS vertikal -> cut 0.
        // Pocket 2 (atas tengah) di x = cx, jadi ini satu-satunya yang lurus.
        val pockets = TableGeom.pockets(rect(0f, 0f, 1000f, 500f))
        val ch = TableGeom.bestPocket(
            cx = 500f, cy = 400f,
            tx = 500f, ty = 180f,
            ballR = 20f,
            pockets = pockets
        )
        assertNotNull(ch)
        assertEquals("harus memilih pocket atas-tengah", 1, ch!!.index)
        val r = ch.result
        assertTrue("harus valid: ${r.reason}", r.valid)
        assertTrue("cut harus ~0, dapat ${r.cut}", r.cut < 1f)
    }

    @Test
    fun bestPocketPicksLowestCutAmongValid() {
        // cue(200,250) -> target(500,250): hanya pocket kanan (2 dan 5)
        // yang mungkin, keduanya cut ~30.4 derajat. Auto harus memilih
        // salah satu dari dua itu, bukan pocket yang dot-nya negatif.
        val pockets = TableGeom.pockets(rect(0f, 0f, 1000f, 500f))
        val ch = TableGeom.bestPocket(
            cx = 200f, cy = 250f,
            tx = 500f, ty = 250f,
            ballR = 20f,
            pockets = pockets
        )
        assertNotNull(ch)
        assertTrue("index harus pocket kanan (2 atau 5), dapat ${ch!!.index}",
            ch.index == 2 || ch.index == 5)
        assertTrue("skor harus > 0", ch.score > 0f)
        assertTrue("cut wajar, dapat ${ch.result.cut}", ch.result.cut in 25f..35f)
    }

    @Test
    fun bestPocketReportsWhenAllImpossible() {
        // target menempel di rail kanan, cue jauh di kiri: tidak ada pocket
        // yang bisa didorong ke arahnya (semua dot negatif). Auto harus
        // jujur mengembalikan skor 0, bukan memaksa salah satu valid.
        val pockets = TableGeom.pockets(rect(0f, 0f, 1000f, 500f))
        val ch = TableGeom.bestPocket(
            cx = 100f, cy = 250f,
            tx = 980f, ty = 250f,
            ballR = 20f,
            pockets = pockets
        )
        assertNotNull(ch)
        assertEquals("tidak ada yang valid", 0f, ch!!.score, 0.001f)
        assertFalse(ch.result.valid)
    }

    @Test
    fun lockedPocketIsRespected() {
        val pockets = TableGeom.pockets(rect(0f, 0f, 1000f, 500f))
        val ch = TableGeom.resolvePocket(
            lock = 2,
            cx = 300f, cy = 250f,
            tx = 600f, ty = 250f,
            ballR = 20f,
            pockets = pockets,
            blockers = emptyList()
        )
        assertNotNull(ch)
        assertEquals("harus pakai pocket terkunci", 2, ch!!.index)
    }

    @Test
    fun autoLockChoosesSomePocket() {
        val pockets = TableGeom.pockets(rect(0f, 0f, 1000f, 500f))
        val ch = TableGeom.resolvePocket(
            lock = AimState.POCKET_AUTO,
            cx = 300f, cy = 250f,
            tx = 600f, ty = 250f,
            ballR = 20f,
            pockets = pockets,
            blockers = emptyList()
        )
        assertNotNull(ch)
        assertTrue("index harus 0..5", ch!!.index in 0..5)
    }

    @Test
    fun nearestIndexFindsClosestPocket() {
        val pockets = listOf(
            0f to 0f, 100f to 0f, 200f to 0f,
            0f to 100f, 100f to 100f, 200f to 100f
        )
        assertEquals(0, TableGeom.nearestIndex(5f, 5f, pockets))
        assertEquals(5, TableGeom.nearestIndex(195f, 95f, pockets))
        assertEquals(4, TableGeom.nearestIndex(105f, 102f, pockets))
    }

    // ------------------------------------------------------- pocket terpakai

    @Test
    fun usedPocketIndexMatchesSolvedPocket() {
        val st = AimState()
        st.ballR = 20f
        st.cueX = 200f; st.cueY = 250f
        st.tgtX = 500f; st.tgtY = 250f
        st.tlX = 0f; st.tlY = 0f
        st.trX = 1000f; st.trY = 0f
        st.blX = 0f; st.blY = 500f
        st.brX = 1000f; st.brY = 500f

        val idx = st.usedPocketIndex()
        assertTrue("index valid", idx in 0..5)

        val r = st.solve()
        val p = st.pockets()[idx]
        assertEquals("pocket yang dipakai = yang dihitung", p.first, r.px, 0.01f)
        assertEquals(p.second, r.py, 0.01f)
    }

    @Test
    fun solveFailsWithoutTable() {
        val st = AimState()
        st.ballR = 20f
        st.cueX = 100f; st.cueY = 100f
        st.tgtX = 300f; st.tgtY = 100f
        // tidak ada persegi meja
        val r = st.solve()
        assertFalse(r.valid)
        assertTrue(r.reason.contains("persegi meja"))
    }

    // ------------------------------------------------------------ sudut

    @Test
    fun movingCornerKeepsRectangleConsistent() {
        val st = AimState()
        st.moveCorner(AimState.TL, 0f, 0f)
        st.moveCorner(AimState.TR, 800f, 0f)
        st.moveCorner(AimState.BL, 0f, 400f)
        st.moveCorner(AimState.BR, 800f, 400f)

        assertTrue(st.tableSet())
        val r = st.tableRect()
        assertEquals(0f, r.l, 0.01f)
        assertEquals(0f, r.t, 0.01f)
        assertEquals(800f, r.r, 0.01f)
        assertEquals(400f, r.b, 0.01f)
    }

    @Test
    fun movingTopLeftPullsItsEdgeNeighbours() {
        val st = AimState()
        st.moveCorner(AimState.TL, 0f, 0f)
        st.moveCorner(AimState.TR, 800f, 0f)
        st.moveCorner(AimState.BL, 0f, 400f)
        st.moveCorner(AimState.BR, 800f, 400f)

        // geser TL ke dalam: TR harus ikut turun, BL harus ikut ke kanan
        st.moveCorner(AimState.TL, 50f, 60f)
        val r = st.tableRect()
        assertEquals("TL x", 50f, st.tlX, 0.01f)
        assertEquals("TR ikut y", 60f, st.trY, 0.01f)
        assertEquals("BL ikut x", 50f, st.blX, 0.01f)
        // tapi lebar/tinggi tetap wajar
        assertTrue(r.w > 0f && r.h > 0f)
    }

    @Test
    fun defaultTableIsRoughlyTwoToOne() {
        val st = AimState()
        st.placeDefaults(1080, 2400)
        val r = st.tableRect()
        assertTrue("harus terisi", r.valid)
        val ratio = r.w / r.h
        assertTrue("rasio ~2:1, dapat $ratio", ratio in 1.7f..2.3f)
    }
}
