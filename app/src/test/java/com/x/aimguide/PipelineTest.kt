package com.x.aimguide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PipelineTest {

    private val R = 9f

    @Test
    fun headOnStraightShot() {
        val blobs = listOf(
            Vision.Blob("cue", 100f, 500f, R),
            Vision.Blob("red", 500f, 500f, R)
        )
        val aim = Pipeline.best(blobs, listOf(900f to 500f), R, scale = 1f)
        assertNotNull(aim)
        aim!!
        assertEquals(482f, aim.gx, 1.5f)   // T - 2R = 500 - 18
        assertEquals(500f, aim.gy, 1.5f)
        assertTrue("cut harus ~0, dapat ${aim.cut}", aim.cut < 2f)
    }

    @Test
    fun cutAngleMatchesGeometry() {
        // ghost ball di offset 20 derajat dari garis cue->target
        val tx = 600f; val ty = 400f
        val pockets = listOf(1000f to 400f)
        // cue ditempatkan agar sudut potong ~30 deg
        val angle = Math.toRadians(150.0)
        val cx = tx + (400f * Math.cos(angle)).toFloat()
        val cy = ty + (400f * Math.sin(angle)).toFloat()
        val blobs = listOf(
            Vision.Blob("cue", cx, cy, R),
            Vision.Blob("blue", tx, ty, R)
        )
        val aim = Pipeline.best(blobs, pockets, R, scale = 1f)
        assertNotNull(aim)
        assertTrue("cut masuk akal: ${aim!!.cut}", aim.cut in 1f..85f)
    }

    @Test
    fun blockedByMiddleBall() {
        val blobs = listOf(
            Vision.Blob("cue", 100f, 500f, R),
            Vision.Blob("red", 500f, 500f, R),
            Vision.Blob("black", 300f, 500f, R)   // tepat di jalur cue->ghost
        )
        val aim = Pipeline.best(blobs, listOf(900f to 500f), R, scale = 1f)
        assertNull("shot harus tertutup", aim)
    }

    @Test
    fun pocketBlockedByBallNearTarget() {
        val blobs = listOf(
            Vision.Blob("cue", 100f, 500f, R),
            Vision.Blob("red", 500f, 500f, R),
            Vision.Blob("green", 700f, 500f, R)   // antara target dan pocket
        )
        val aim = Pipeline.best(blobs, listOf(900f to 500f), R, scale = 1f)
        assertNull(aim)
    }

    @Test
    fun noCueBallReturnsNull() {
        val blobs = listOf(Vision.Blob("red", 500f, 500f, R))
        assertNull(Pipeline.best(blobs, listOf(900f to 500f), R, scale = 1f))
    }

    @Test
    fun scaleIsApplied() {
        // skenario sama, tapi capture 0.5x: koordinat capture separuh, pocket screen penuh
        val s = 0.5f
        val blobs = listOf(
            Vision.Blob("cue", 50f, 250f, R),
            Vision.Blob("red", 250f, 250f, R)
        )
        val aim = Pipeline.best(blobs, listOf(900f to 500f), R, scale = s)
        assertNotNull(aim)
        // ghost di capture x=232 -> screen 464
        assertEquals(464f, aim!!.gx, 2f)
    }

    @Test
    fun distSegBasic() {
        assertEquals(0f, Pipeline.distSeg(5f, 0f, 0f, 0f, 10f, 0f), 1e-4f)
        assertEquals(5f, Pipeline.distSeg(5f, 5f, 0f, 0f, 10f, 0f), 1e-4f)
        assertEquals(5f, Pipeline.distSeg(-5f, 0f, 0f, 0f, 10f, 0f), 1e-4f)
    }
}
