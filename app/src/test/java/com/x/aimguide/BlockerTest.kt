package com.x.aimguide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * Uji deteksi bola penghalang. Ini yang membedakan "garis saja" dengan
 * bantuan bidik yang bisa dipercaya: kalau ada bola di jalur, harus dilaporkan.
 */
class BlockerTest {

    private val R = 20f

    /** Tidak ada penghalang: valid, blockDist = -1. */
    @Test
    fun noBlockerIsClean() {
        val r = ManualAim.solve(100f, 200f, 300f, 200f, 500f, 200f, R)
        assertTrue(r.valid)
        assertEquals(-1f, r.blockDist, 0.01f)
        assertEquals(-1f, r.targetBlockDist, 0.01f)
    }

    /** Bola tepat di tengah jalur cue->ghost harus menghalangi. */
    @Test
    fun blockerOnAimPathIsDetected() {
        // jalur bidik: (100,200) -> (260,200). Taruh bola di (180,200).
        val r = ManualAim.solve(
            100f, 200f, 300f, 200f, 500f, 200f, R,
            blockers = listOf(ManualAim.Blocker(180f, 200f))
        )
        assertTrue("jarak ke jalur = 0 < 2R", r.blockDist > 0f)
        assertFalse("harus tidak valid", r.valid)
        assertTrue(r.reason.contains("terhalang"))
        assertEquals(80f, r.blockDist, 1f)   // 180-100
    }

    /** Bola jauh dari jalur tidak boleh dianggap menghalangi. */
    @Test
    fun blockerOffPathIsIgnored() {
        // 3R di atas jalur bidik: masih terlalu dekat? 2R = 40, jadi 60 aman
        val r = ManualAim.solve(
            100f, 200f, 300f, 200f, 500f, 200f, R,
            blockers = listOf(ManualAim.Blocker(180f, 260f))
        )
        assertTrue("harus valid, jalur bersih", r.valid)
        assertEquals(-1f, r.blockDist, 0.01f)
    }

    /** Bola tepat di batas 2R dianggap menghalangi (bola bersentuhan). */
    @Test
    fun blockerAtTwoRadiiBoundaryBlocks() {
        val r = ManualAim.solve(
            100f, 200f, 300f, 200f, 500f, 200f, R,
            blockers = listOf(ManualAim.Blocker(180f, 200f + 1.9f * R))
        )
        assertTrue("1.9R < 2R, harus menghalangi", r.blockDist > 0f)
    }

    @Test
    fun blockerJustOutsideBoundaryIsClean() {
        val r = ManualAim.solve(
            100f, 200f, 300f, 200f, 500f, 200f, R,
            blockers = listOf(ManualAim.Blocker(180f, 200f + 2.1f * R))
        )
        assertEquals(-1f, r.blockDist, 0.01f)
    }

    /** Bola target sendiri tidak boleh dianggap penghalang. */
    @Test
    fun targetItselfIsNotABlocker() {
        val r = ManualAim.solve(
            100f, 200f, 300f, 200f, 500f, 200f, R,
            blockers = listOf(ManualAim.Blocker(300f, 200f))
        )
        assertEquals(-1f, r.blockDist, 0.01f)
    }

    /** Bola putih sendiri juga bukan penghalang. */
    @Test
    fun cueItselfIsNotABlocker() {
        val r = ManualAim.solve(
            100f, 200f, 300f, 200f, 500f, 200f, R,
            blockers = listOf(ManualAim.Blocker(100f, 200f))
        )
        assertEquals(-1f, r.blockDist, 0.01f)
    }

    /** Bola di jalur target->pocket harus dilaporkan terpisah. */
    @Test
    fun blockerOnTargetPathReportedSeparately() {
        // jalur target: K(280,200) -> P(500,200). Taruh bola di (400,200).
        // Jalur bidik (100,200)->(260,200) tidak tersentuh.
        val r = ManualAim.solve(
            100f, 200f, 300f, 200f, 500f, 200f, R,
            blockers = listOf(ManualAim.Blocker(400f, 200f))
        )
        assertEquals("jalur bidik harus bersih", -1f, r.blockDist, 0.01f)
        assertTrue("jalur target harus terhalang", r.targetBlockDist > 0f)
        // terhalang di jalur target saja tetap boleh dibidik, tapi diberi tahu
        assertTrue("masih valid karena cue bisa masuk", r.valid)
        assertTrue(r.reason.contains("jalur target"))
    }

    /** Penghalang terdekat yang dilaporkan, bukan yang terjauh. */
    @Test
    fun nearestBlockerDistanceReported() {
        val r = ManualAim.solve(
            100f, 200f, 300f, 200f, 500f, 200f, R,
            blockers = listOf(
                ManualAim.Blocker(230f, 200f),   // 130 dari cue
                ManualAim.Blocker(160f, 200f)    // 60 dari cue
            )
        )
        assertEquals(60f, r.blockDist, 1f)
    }

    /**
     * Geometri penting: ghost ada di 260, jadi bola yang pusatnya di 260
     * adalah ghost itu sendiri — tidak ada bola nyata di sana. Bola nyata
     * yang menghalangi harus di ANTARA cue dan ghost.
     */
    @Test
    fun blockerBetweenCueAndGhostDetected() {
        val r = ManualAim.solve(
            100f, 200f, 300f, 200f, 500f, 200f, R,
            blockers = listOf(ManualAim.Blocker(200f, 200f))
        )
        assertTrue(r.blockDist > 0f)
        assertEquals(100f, r.blockDist, 1f)
    }

    /** Blocker di belakang cue tidak menghalangi. */
    @Test
    fun blockerBehindCueIsIgnored() {
        val r = ManualAim.solve(
            100f, 200f, 300f, 200f, 500f, 200f, R,
            blockers = listOf(ManualAim.Blocker(20f, 200f))
        )
        // titik (20,200) diproyeksikan ke segmen (100..260) -> t<0 -> clamp ke 100
        // jarak = 80 > 2R=40, jadi aman
        assertEquals(-1f, r.blockDist, 0.01f)
    }
}
