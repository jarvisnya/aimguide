package com.x.aimguide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * Geometri mode manual. Semua skenario pakai angka bulat supaya hasilnya
 * bisa diperiksa tangan.
 */
class ManualAimTest {

    private val R = 20f

    /** Kasus paling sederhana: semuanya segaris horizontal. */
    @Test
    fun straightShotGhostSitsBehindTarget() {
        // C(100,200) T(300,200) P(500,200)  R=20
        val r = ManualAim.solve(100f, 200f, 300f, 200f, 500f, 200f, R)
        assertTrue(r.reason, r.valid)
        // u = (1,0), G = T - 2R*u = (260,200)
        assertEquals(260f, r.gx, 0.01f)
        assertEquals(200f, r.gy, 0.01f)
        // lurus sempurna -> cut 0
        assertEquals(0f, r.cut, 0.01f)
        // arah bidik 0 derajat (ke kanan layar)
        assertEquals(0f, r.aimDeg, 0.01f)
        assertEquals(160f, r.cueDist, 0.01f)   // 260-100
        assertEquals(200f, r.targetDist, 0.01f)
    }

    /** Cut 45 derajat: cue ditempatkan tegak lurus terhadap garis target->pocket. */
    @Test
    fun cutAngleMatchesGeometry() {
        // T(400,300) P(600,300) -> u = (1,0), G = (360,300)
        // C di (360, 100): d = normalize(G-C) = (0,1) -> sudut ke u = 90
        // supaya 45, geser C sehingga d membentuk 45 dari u
        // d harus (cos45, sin45) = (0.7071, 0.7071) dari C menuju G(360,300)
        // C = G - k*d  -> ambil k = 200
        val dx = 0.70710678f
        val dy = 0.70710678f
        val gx = 360f
        val gy = 300f
        val k = 200f
        val cx = gx - k * dx
        val cy = gy - k * dy
        val r = ManualAim.solve(cx, cy, 400f, 300f, 600f, 300f, R)
        assertTrue(r.reason, r.valid)
        assertEquals(45f, r.cut, 0.5f)
        assertEquals(gx, r.gx, 0.01f)
        assertEquals(gy, r.gy, 0.01f)
    }

    /** Cue di sisi yang salah: arah bidik menjauhi pocket -> harus ditolak. */
    @Test
    fun rejectsBackwardsAim() {
        // C di kanan target, pocket juga di kanan -> cue harus memukul dari kiri
        val r = ManualAim.solve(500f, 200f, 300f, 200f, 600f, 200f, R)
        assertFalse(r.valid)
        assertTrue(r.reason.contains("datar") || r.reason.contains("menjauhi"))
    }

    /** Target menempel di mulut pocket -> tidak masuk akal. */
    @Test
    fun rejectsTargetOnPocket() {
        val r = ManualAim.solve(100f, 200f, 300f, 200f, 305f, 200f, R)
        assertFalse(r.valid)
        assertTrue(r.reason.contains("terlalu dekat"))
    }

    /** Cue sudah di posisi ghost -> tidak perlu menembak. */
    @Test
    fun rejectsCueAlreadyAtGhost() {
        val r = ManualAim.solve(260f, 200f, 300f, 200f, 500f, 200f, R)
        assertFalse(r.valid)
        assertTrue(r.reason.contains("menyentuh"))
    }

    /** Radius 0 harus ditolak, bukan crash. */
    @Test
    fun rejectsZeroRadius() {
        val r = ManualAim.solve(100f, 200f, 300f, 200f, 500f, 200f, 0f)
        assertFalse(r.valid)
    }

    /**
     * Cut mendekati 90 derajat ditolak.
     *
     * Ada DUA guard: `dot <= 0.02` menangkap kasus nyaris tegak lurus
     * sebelum sudut dihitung, dan `cut > MAX_CUT (88)` menangkap sisanya.
     * Untuk cut tepat 89 derajat, dot = cos(89°) = 0.0175 sehingga guard
     * pertama yang menang. Yang penting hasilnya tetap tidak valid.
     */
    @Test
    fun nearPerpendicularCutIsRejected() {
        // G = (360,300). d harus hampir tegak lurus u=(1,0).
        // d = (cos89°, sin89°) -> C = G - 300*d
        val deg = Math.toRadians(89.0)
        val gx = 360f
        val gy = 300f
        val cx = gx - 300f * Math.cos(deg).toFloat()
        val cy = gy - 300f * Math.sin(deg).toFloat()
        val r = ManualAim.solve(cx, cy, 400f, 300f, 600f, 300f, 20f)
        assertFalse("cut 89° harus invalid, reason='${r.reason}'", r.valid)
        assertTrue("harus ada alasan", r.reason.isNotEmpty())
    }

    /** Cut 85 derajat masih di bawah batas, jadi harus VALID tapi ditandai besar. */
    @Test
    fun eightyFiveDegreeCutStillValid() {
        val deg = Math.toRadians(85.0)
        val gx = 360f
        val gy = 300f
        val cx = gx - 300f * Math.cos(deg).toFloat()
        val cy = gy - 300f * Math.sin(deg).toFloat()
        val r = ManualAim.solve(cx, cy, 400f, 300f, 600f, 300f, 20f)
        assertTrue("cut 85° harusnya valid, reason='${r.reason}'", r.valid)
        assertEquals(85f, r.cut, 0.5f)
        assertTrue("cut besar harus skor rendah", ManualAim.score(r) < 0.35f)
    }

    /** Titik sentuh K ada di permukaan bola target, sejauh R dari pusatnya. */
    @Test
    fun touchingPointOnTargetSurface() {
        val r = ManualAim.solve(100f, 200f, 300f, 200f, 500f, 200f, R)
        assertTrue(r.valid)
        // K = T - R*u = (280,200)
        assertEquals(280f, r.kx, 0.01f)
        assertEquals(200f, r.ky, 0.01f)
        val d = hypot(r.kx - r.tx, r.ky - r.ty)
        assertEquals(R, d, 0.01f)
    }

    /** Jarak ghost ke target selalu 2R. */
    @Test
    fun ghostIsAlwaysTwoRadiiFromTarget() {
        val cases = listOf(
            Triple(100f, 200f, 500f to 200f),
            Triple(120f, 380f, 700f to 260f),
            Triple(300f, 120f, 640f to 420f),
            Triple(150f, 420f, 800f to 300f)
        )
        for ((cx, cy, p) in cases) {
            val r = ManualAim.solve(cx, cy, 400f, 300f, p.first, p.second, R)
            if (!r.valid) continue
            val d = hypot(r.gx - r.tx, r.gy - r.ty)
            assertEquals("ghost harus 2R dari target", 2 * R, d, 0.05f)
        }
    }

    /**
     * Tembakan LURUS: bola putih berhenti di titik kontak (stun).
     *
     * Fisika: v_perp = d - (d·u)u. Saat d == u, v_perp = 0. Jadi tangent
     * harus nol, bukan menyimpang ke samping.
     */
    @Test
    fun straightShotCueBallStuns() {
        val r = ManualAim.solve(100f, 200f, 300f, 200f, 500f, 200f, R)
        assertTrue(r.reason, r.valid)
        assertEquals(0f, r.cut, 0.01f)
        assertEquals("lurus -> cue berhenti, tanX harus 0", 0f, r.tanX, 0.01f)
        assertEquals(0f, r.tanY, 0.01f)
    }

    /**
     * Tembakan cut: bola putih lanjut tegak lurus garis pusat, ke sisi
     * yang berlawanan dengan arah datang.
     */
    @Test
    fun cutShotCueBallDeflectsPerpendicular() {
        val dx = 0.70710678f
        val dy = 0.70710678f
        val gx = 360f
        val gy = 300f
        // cue datang dari kiri-atas menuju ghost, cut 45 terhadap u=(1,0)
        val r = ManualAim.solve(gx - 200f * dx, gy - 200f * dy, 400f, 300f, 600f, 300f, R)
        assertTrue(r.reason, r.valid)
        assertEquals(45f, r.cut, 0.5f)

        // tangent tegak lurus u=(1,0)
        val dotWithU = r.tanX * 1f + r.tanY * 0f
        assertEquals("tangent harus tegak lurus u", 0f, dotWithU, 0.01f)
        assertEquals(1f, kotlin.math.hypot(r.tanX, r.tanY), 0.01f)

        // arah datang dari kiri-atas -> sisa gerak harus ke kanan-bawah,
        // yaitu berlawanan tanda dengan datangnya
        assertTrue("tanY harus positif (ke bawah layar), dapat ${r.tanY}", r.tanY > 0.5f)
    }

    @Test
    fun nearestPocketPicksClosest() {
        val pockets = listOf(100f to 100f, 900f to 900f, 500f to 500f)
        val p = ManualAim.nearestPocket(480f, 520f, pockets)
        assertNotNull(p)
        assertEquals(500f, p!!.first, 0.01f)
        assertEquals(500f, p.second, 0.01f)
    }

    @Test
    fun scorePrefersStraightAndClose() {
        val straight = ManualAim.solve(100f, 200f, 300f, 200f, 500f, 200f, R)
        val thin = ManualAim.solve(360f - 60f, 300f - 60f, 400f, 300f, 600f, 300f, R)
        assertTrue(
            "lurus harus lebih tinggi dari tipis",
            ManualAim.score(straight) > ManualAim.score(thin)
        )
        assertTrue("invalid harus skor 0", ManualAim.score(
            ManualAim.solve(100f, 200f, 300f, 200f, 305f, 200f, R)
        ) == 0f)
    }

    @Test
    fun pointSegDistBasic() {
        assertEquals(0f, ManualAim.pointSegDist(5f, 0f, 0f, 0f, 10f, 0f), 1e-4f)
        assertEquals(5f, ManualAim.pointSegDist(5f, 5f, 0f, 0f, 10f, 0f), 1e-4f)
        assertEquals(5f, ManualAim.pointSegDist(-5f, 0f, 0f, 0f, 10f, 0f), 1e-4f)
    }

    /** Vertical pocket: u = (0,-1), ghost harus di bawah target. */
    @Test
    fun verticalPocketWorks() {
        // T(400,400) P(400,100) -> u = (0,-1), G = (400, 400+2R)
        val r = ManualAim.solve(400f, 700f, 400f, 400f, 400f, 100f, R)
        assertTrue(r.reason, r.valid)
        assertEquals(400f, r.gx, 0.01f)
        assertEquals(440f, r.gy, 0.01f)
        assertEquals(0f, r.cut, 0.01f)
    }
}
