package com.x.aimguide

/**
 * Posisi tiga handle, dibagi antara overlay pasif dan handle yang bisa
 * disentuh. Disimpan ke SharedPreferences supaya tetap ada setelah service
 * restart.
 */
class AimState {

    @Volatile var cueX: Float = -1f
    @Volatile var cueY: Float = -1f
    @Volatile var tgtX: Float = -1f
    @Volatile var tgtY: Float = -1f
    @Volatile var pocketX: Float = -1f
    @Volatile var pocketY: Float = -1f

    @Volatile var ballR: Float = 30f

    /** [0] cue, [1] target, [2] pocket */
    @Volatile var active: Int = 0

    var onChanged: (() -> Unit)? = null

    fun placed(): Boolean = cueX >= 0f && tgtX >= 0f && pocketX >= 0f

    fun posOf(i: Int): Pair<Float, Float> = when (i) {
        0 -> cueX to cueY
        1 -> tgtX to tgtY
        else -> pocketX to pocketY
    }

    fun moveTo(i: Int, x: Float, y: Float) {
        when (i) {
            0 -> { cueX = x; cueY = y }
            1 -> { tgtX = x; tgtY = y }
            else -> { pocketX = x; pocketY = y }
        }
        onChanged?.invoke()
    }

    fun placeDefaults(w: Int, h: Int) {
        if (cueX < 0f) { cueX = w * 0.28f; cueY = h * 0.50f }
        if (tgtX < 0f) { tgtX = w * 0.60f; tgtY = h * 0.50f }
        if (pocketX < 0f) { pocketX = w * 0.90f; pocketY = h * 0.30f }
        onChanged?.invoke()
    }

    fun solve(): ManualAim.Result {
        if (!placed()) {
            return ManualAim.solve(0f, 0f, 1f, 1f, 2f, 2f, ballR)
                .copy(valid = false, reason = "taruh C, T, P dulu")
        }
        return ManualAim.solve(cueX, cueY, tgtX, tgtY, pocketX, pocketY, ballR)
    }

    fun save(ctx: android.content.Context) {
        ctx.getSharedPreferences(Config.PREFS, android.content.Context.MODE_PRIVATE)
            .edit()
            .putFloat("h_cx", cueX).putFloat("h_cy", cueY)
            .putFloat("h_tx", tgtX).putFloat("h_ty", tgtY)
            .putFloat("h_px", pocketX).putFloat("h_py", pocketY)
            .putFloat("h_r", ballR)
            .apply()
    }

    fun load(ctx: android.content.Context) {
        val p = ctx.getSharedPreferences(Config.PREFS, android.content.Context.MODE_PRIVATE)
        cueX = p.getFloat("h_cx", -1f)
        cueY = p.getFloat("h_cy", -1f)
        tgtX = p.getFloat("h_tx", -1f)
        tgtY = p.getFloat("h_ty", -1f)
        pocketX = p.getFloat("h_px", -1f)
        pocketY = p.getFloat("h_py", -1f)
        ballR = p.getFloat("h_r", 30f)
    }

    fun reset() {
        cueX = -1f; cueY = -1f
        tgtX = -1f; tgtY = -1f
        pocketX = -1f; pocketY = -1f
        onChanged?.invoke()
    }
}
