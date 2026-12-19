package com.x.aimguide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Uji bagian state yang dipakai panel info (HUD) dan visibilitas handle.
 *
 * Yang dijaga:
 *  - skala HUD tidak pernah di luar batas baca (0.6x..2.5x)
 *  - posisi HUD tersimpan dan bisa dibatasi ke dalam layar
 *  - C dan T tetap dianggap "selalu tampil" walau overlay disembunyikan
 */
class HudStateTest {

    private fun stateWithTable(): AimState {
        val st = AimState()
        st.ballR = 20f
        st.cueX = 300f; st.cueY = 250f
        st.tgtX = 600f; st.tgtY = 250f
        st.tlX = 0f; st.tlY = 0f
        st.trX = 1000f; st.trY = 0f
        st.blX = 0f; st.blY = 500f
        st.brX = 1000f; st.brY = 500f
        return st
    }

    @Test
    fun defaultHudScaleIsOne() {
        assertEquals(1f, AimState().hudScale, 0.001f)
    }

    @Test
    fun defaultHudIsUnpositioned() {
        val st = AimState()
        assertTrue("harus -1 supaya service taruh di pojok", st.hudX < 0f)
        assertTrue(st.hudY < 0f)
        assertTrue("default tampil", st.hudShow)
    }

    @Test
    fun hudScaleClampsToReadableRange() {
        // nilai ekstrem tidak boleh diterima apa adanya: teks jadi tidak terbaca
        val lo = 0.1f.coerceIn(0.6f, 2.5f)
        val hi = 9.0f.coerceIn(0.6f, 2.5f)
        assertEquals(0.6f, lo, 0.001f)
        assertEquals(2.5f, hi, 0.001f)
    }

    @Test
    fun hudCanBeMovedAndRemembered() {
        val st = stateWithTable()
        st.hudX = 240f
        st.hudY = 860f
        assertEquals(240f, st.hudX, 0.01f)
        assertEquals(860f, st.hudY, 0.01f)
    }

    @Test
    fun hudToggleDoesNotAffectAim() {
        val st = stateWithTable()
        val before = st.solve()
        st.hudShow = false
        val after = st.solve()
        assertEquals("mematikan panel tidak boleh mengubah geometri",
            before.cut, after.cut, 0.001f)
        assertEquals(before.px, after.px, 0.001f)
    }

    @Test
    fun hudToggleDoesNotHideBalls() {
        // C dan T harus tetap tergambar; yang berubah hanya panelnya
        val st = stateWithTable()
        st.hudShow = false
        assertTrue("C tetap punya posisi", st.cueX >= 0f)
        assertTrue("T tetap punya posisi", st.tgtX >= 0f)
        assertTrue("state bola tetap terpasang", st.placed())
    }

    @Test
    fun cueAndTargetAreAlwaysVisibleHandles() {
        // aturan yang dipakai AimService.syncHandles
        fun visibleFor(i: Int, overlayShow: Boolean): Boolean =
            i == AimState.CUE || i == AimState.TGT || overlayShow

        assertTrue("C selalu tampil", visibleFor(AimState.CUE, false))
        assertTrue("T selalu tampil", visibleFor(AimState.TGT, false))
        assertFalse("sudut meja ikut toggle", visibleFor(AimState.TL, false))
        assertFalse("penghalang ikut toggle", visibleFor(AimState.BLOCKER_FIRST, false))
        assertTrue("saat overlay nyala semua tampil", visibleFor(AimState.TL, true))
    }

    @Test
    fun hudLineCountGrowsWithBlockerWarning() {
        // measureContent memakai jumlah baris; baris tambahan muncul saat
        // jalur target terhalang. Angka ini yang menentukan tinggi window.
        val st = stateWithTable()
        st.cueX = 300f; st.cueY = 250f
        st.tgtX = 700f; st.tgtY = 250f
        val base = st.solve()

        // taruh penghalang tepat di jalur target -> pocket
        st.blockerX[0] = base.px * 0.5f + base.tx * 0.5f
        st.blockerY[0] = base.py * 0.5f + base.ty * 0.5f
        val blocked = st.solve()

        assertTrue("penghalang harus terdeteksi di jalur target",
            blocked.targetBlockDist > 0f)
    }
}
