package com.x.aimguide

/**
 * Posisi handle + opsi tampilan, dibagi antara overlay pasif dan handle
 * yang bisa disentuh. Disimpan ke SharedPreferences supaya tetap ada
 * setelah service restart.
 *
 * Handle:
 *   [0] C = pusat bola putih
 *   [1] T = pusat bola target
 *   [2] P = mulut pocket
 *   [3..6] B = bola penghalang (opsional, boleh tidak dipakai)
 */
class AimState {

    companion object {
        const val CUE = 0
        const val TGT = 1
        const val POCKET = 2
        const val BLOCKER_FIRST = 3
        const val BLOCKER_COUNT = 4
        const val HANDLE_COUNT = BLOCKER_FIRST + BLOCKER_COUNT   // 7
    }

    @Volatile var cueX: Float = -1f
    @Volatile var cueY: Float = -1f
    @Volatile var tgtX: Float = -1f
    @Volatile var tgtY: Float = -1f
    @Volatile var pocketX: Float = -1f
    @Volatile var pocketY: Float = -1f

    /** Pusat bola penghalang. -1 = belum dipakai. */
    val blockerX = FloatArray(BLOCKER_COUNT) { -1f }
    val blockerY = FloatArray(BLOCKER_COUNT) { -1f }

    @Volatile var ballR: Float = 30f

    /** Batas meja yang dipakai untuk memantulkan garis. */
    @Volatile var tableL: Float = 0f
    @Volatile var tableT: Float = 0f
    @Volatile var tableR: Float = 0f
    @Volatile var tableB: Float = 0f

    /** Garis diperpanjang sampai rail (fitur "long line"). */
    @Volatile var longLine: Boolean = true

    /** Lintasan setelah kontak + pantulan (fitur "antenna"). */
    @Volatile var showBank: Boolean = true

    /** Berapa pantulan yang digambar. */
    @Volatile var bankCount: Int = 1

    /** [0] cue, [1] target, [2] pocket, [3..] blocker */
    @Volatile var active: Int = 0

    var onChanged: (() -> Unit)? = null

    fun placed(): Boolean = cueX >= 0f && tgtX >= 0f && pocketX >= 0f

    fun blockerUsed(i: Int): Boolean =
        i >= 0 && i < BLOCKER_COUNT && blockerX[i] >= 0f

    fun anyBlocker(): Boolean = (0 until BLOCKER_COUNT).any { blockerX[it] >= 0f }

    fun posOf(i: Int): Pair<Float, Float> = when (i) {
        CUE -> cueX to cueY
        TGT -> tgtX to tgtY
        POCKET -> pocketX to pocketY
        else -> {
            val bi = i - BLOCKER_FIRST
            if (bi in 0 until BLOCKER_COUNT) blockerX[bi] to blockerY[bi]
            else -1f to -1f
        }
    }

    fun moveTo(i: Int, x: Float, y: Float) {
        when (i) {
            CUE -> { cueX = x; cueY = y }
            TGT -> { tgtX = x; tgtY = y }
            POCKET -> { pocketX = x; pocketY = y }
            else -> {
                val bi = i - BLOCKER_FIRST
                if (bi in 0 until BLOCKER_COUNT) { blockerX[bi] = x; blockerY[bi] = y }
            }
        }
        onChanged?.invoke()
    }

    /** Tampilkan / sembunyikan satu bola penghalang. */
    fun toggleBlocker(i: Int, w: Int, h: Int) {
        if (i !in 0 until BLOCKER_COUNT) return
        if (blockerX[i] >= 0f) {
            blockerX[i] = -1f; blockerY[i] = -1f
        } else {
            // sebar default di sekitar tengah meja
            blockerX[i] = w * (0.40f + 0.08f * i)
            blockerY[i] = h * (0.38f + 0.05f * i)
        }
        onChanged?.invoke()
    }

    fun clearBlockers() {
        for (i in 0 until BLOCKER_COUNT) { blockerX[i] = -1f; blockerY[i] = -1f }
        onChanged?.invoke()
    }

    fun blockers(): List<ManualAim.Blocker> =
        (0 until BLOCKER_COUNT)
            .filter { blockerX[it] >= 0f }
            .map { ManualAim.Blocker(blockerX[it], blockerY[it]) }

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
        return ManualAim.solve(cueX, cueY, tgtX, tgtY, pocketX, pocketY, ballR, blockers())
    }

    fun save(ctx: android.content.Context) {
        val e = ctx.getSharedPreferences(Config.PREFS, android.content.Context.MODE_PRIVATE)
            .edit()
            .putFloat("h_cx", cueX).putFloat("h_cy", cueY)
            .putFloat("h_tx", tgtX).putFloat("h_ty", tgtY)
            .putFloat("h_px", pocketX).putFloat("h_py", pocketY)
            .putFloat("h_r", ballR)
            .putBoolean("h_long", longLine)
            .putBoolean("h_bank", showBank)
            .putInt("h_bankn", bankCount)
        for (i in 0 until BLOCKER_COUNT) {
            e.putFloat("h_bx$i", blockerX[i]).putFloat("h_by$i", blockerY[i])
        }
        e.apply()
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
        longLine = p.getBoolean("h_long", true)
        showBank = p.getBoolean("h_bank", true)
        bankCount = p.getInt("h_bankn", 1)
        for (i in 0 until BLOCKER_COUNT) {
            blockerX[i] = p.getFloat("h_bx$i", -1f)
            blockerY[i] = p.getFloat("h_by$i", -1f)
        }
    }

    /**
     * Skala semua posisi setelah rotasi layar atau ganti device.
     * Handle penghalang yang belum dipakai (-1) dibiarkan.
     */
    fun rescale(oldW: Int, oldH: Int, newW: Int, newH: Int) {
        if (oldW <= 0 || oldH <= 0) return
        val sx = newW.toFloat() / oldW
        val sy = newH.toFloat() / oldH
        fun sc(v: Float, s: Float) = if (v < 0f) v else v * s
        cueX = sc(cueX, sx); cueY = sc(cueY, sy)
        tgtX = sc(tgtX, sx); tgtY = sc(tgtY, sy)
        pocketX = sc(pocketX, sx); pocketY = sc(pocketY, sy)
        for (i in 0 until BLOCKER_COUNT) {
            blockerX[i] = sc(blockerX[i], sx)
            blockerY[i] = sc(blockerY[i], sy)
        }
        onChanged?.invoke()
    }

    fun reset() {
        cueX = -1f; cueY = -1f
        tgtX = -1f; tgtY = -1f
        pocketX = -1f; pocketY = -1f
        clearBlockers()
        onChanged?.invoke()
    }
}
