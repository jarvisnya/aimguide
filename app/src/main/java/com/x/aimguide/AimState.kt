package com.x.aimguide

/**
 * Posisi handle + opsi tampilan, dibagi antara overlay pasif dan handle
 * yang bisa disentuh. Disimpan ke SharedPreferences supaya tetap ada
 * setelah service restart.
 *
 * Model penentuan meja: SATU persegi, seperti crop foto. User menggeser
 * 4 sudut persegi itu di atas meja game, lalu 6 mulut pocket diturunkan
 * otomatis oleh [TableGeom]. Akibatnya tidak ada lagi handle pocket yang
 * harus digeser satu per satu — cukup 2 bola (C dan T).
 *
 * Handle:
 *   [0] C  = pusat bola putih
 *   [1] T  = pusat bola target
 *   [2] TL = sudut kiri-atas meja
 *   [3] TR = sudut kanan-atas meja
 *   [4] BL = sudut kiri-bawah meja
 *   [5] BR = sudut kanan-bawah meja
 *   [6..9] B1..B4 = bola penghalang (opsional)
 */
class AimState {

    companion object {
        const val CUE = 0
        const val TGT = 1
        const val TL = 2
        const val TR = 3
        const val BL = 4
        const val BR = 5
        const val BLOCKER_FIRST = 6
        const val BLOCKER_COUNT = 4
        const val HANDLE_COUNT = BLOCKER_FIRST + BLOCKER_COUNT   // 10

        /** Index pocket otomatis: -1 = pilih sendiri yang terbaik. */
        const val POCKET_AUTO = -1
    }

    @Volatile var cueX: Float = -1f
    @Volatile var cueY: Float = -1f
    @Volatile var tgtX: Float = -1f
    @Volatile var tgtY: Float = -1f

    /** Persegi meja. -1 di semua sudut = belum diatur. */
    @Volatile var tlX: Float = -1f
    @Volatile var tlY: Float = -1f
    @Volatile var trX: Float = -1f
    @Volatile var trY: Float = -1f
    @Volatile var blX: Float = -1f
    @Volatile var blY: Float = -1f
    @Volatile var brX: Float = -1f
    @Volatile var brY: Float = -1f

    /** Pocket yang dikunci user lewat menu; -1 = otomatis. */
    @Volatile var pocketLock: Int = POCKET_AUTO

    /** Pusat bola penghalang. -1 = belum dipakai. */
    val blockerX = FloatArray(BLOCKER_COUNT) { -1f }
    val blockerY = FloatArray(BLOCKER_COUNT) { -1f }

    @Volatile var ballR: Float = 30f

    /** Garis diperpanjang sampai rail (fitur "long line"). */
    @Volatile var longLine: Boolean = true

    /** Lintasan setelah kontak + pantulan (fitur "antenna"). */
    @Volatile var showBank: Boolean = true

    /** Berapa pantulan yang digambar. */
    @Volatile var bankCount: Int = 1

    /**
     * Panel info (HUD) sekarang punya window sendiri, jadi bisa dipindah
     * dan diubah ukurannya. -1 = belum pernah digeser, service akan taruh
     * di pojok kiri-atas.
     */
    @Volatile var hudX: Float = -1f
    @Volatile var hudY: Float = -1f

    /** Skala teks panel: 1.0 = ukuran normal. */
    @Volatile var hudScale: Float = 1f

    /** Panel info ditampilkan atau tidak (tombol HUD di menu). */
    @Volatile var hudShow: Boolean = true

    /** [0] cue, [1] target, [2..5] sudut meja, [6..] blocker */
    @Volatile var active: Int = 0

    var onChanged: (() -> Unit)? = null

    // ---------------------------------------------------------------- rect

    /** Persegi meja dari 4 sudut. Sudut tidak harus rapi: dirapikan di sini. */
    fun tableRect(): TableGeom.Rect {
        if (tlX < 0f || brX < 0f) return TableGeom.Rect(0f, 0f, 0f, 0f)
        val l = minOf(tlX, blX)
        val t = minOf(tlY, trY)
        val r = maxOf(trX, brX)
        val b = maxOf(blY, brY)
        return TableGeom.Rect(l, t, r, b)
    }

    fun tableSet(): Boolean = tlX >= 0f && trX >= 0f && blX >= 0f && brX >= 0f

    /** Geser satu sudut; dua sudut bersebelahan ikut menyesuaikan sumbu lain. */
    fun moveCorner(i: Int, x: Float, y: Float) {
        when (i) {
            TL -> { tlX = x; tlY = y; trY = y; blX = x }
            TR -> { trX = x; trY = y; tlY = y; brX = x }
            BL -> { blX = x; blY = y; brY = y; tlX = x }
            BR -> { brX = x; brY = y; trX = x; blY = y }
        }
        onChanged?.invoke()
    }

    fun pockets(): List<Pair<Float, Float>> = TableGeom.pockets(tableRect())

    fun pocketNames(): List<String> = TableGeom.pocketNames(tableRect())

    // -------------------------------------------------------------- handle

    fun placed(): Boolean = cueX >= 0f && tgtX >= 0f && tableSet()

    fun blockerUsed(i: Int): Boolean =
        i >= 0 && i < BLOCKER_COUNT && blockerX[i] >= 0f

    fun anyBlocker(): Boolean = (0 until BLOCKER_COUNT).any { blockerX[it] >= 0f }

    fun posOf(i: Int): Pair<Float, Float> = when (i) {
        CUE -> cueX to cueY
        TGT -> tgtX to tgtY
        TL -> tlX to tlY
        TR -> trX to trY
        BL -> blX to blY
        BR -> brX to brY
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
            TL, TR, BL, BR -> { moveCorner(i, x, y); return }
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

    // --------------------------------------------------------------- setup

    /**
     * Nilai awal. Persegi meja sengaja dibuat mengikuti bentuk meja 8 Ball
     * Pool (kira-kira 2:1) supaya user tinggal menyetel tepinya, bukan
     * menggambar dari nol.
     */
    fun placeDefaults(w: Int, h: Int) {
        if (cueX < 0f) { cueX = w * 0.28f; cueY = h * 0.50f }
        if (tgtX < 0f) { tgtX = w * 0.60f; tgtY = h * 0.50f }

        if (!tableSet()) {
            // margin 6% supaya handle sudut tidak menyentuh tepi layar
            val mx = w * 0.06f
            val my = h * 0.06f
            val availW = w - 2f * mx
            val availH = h - 2f * my
            val ratio = 2.0f
            var tw = availW
            var th = tw / ratio
            if (th > availH) { th = availH; tw = th * ratio }
            val l = mx + (availW - tw) * 0.5f
            val t = my + (availH - th) * 0.5f
            tlX = l; tlY = t
            trX = l + tw; trY = t
            blX = l; blY = t + th
            brX = l + tw; brY = t + th
        }
        onChanged?.invoke()
    }

    /** Pusatkan persegi meja pada layar dengan rasio tetap. */
    fun resetTable(w: Int, h: Int) {
        tlX = -1f; trX = -1f; blX = -1f; brX = -1f
        tableSet0()
        placeDefaults(w, h)
    }

    private fun tableSet0() {
        tlY = -1f; trY = -1f; blY = -1f; brY = -1f
    }

    // --------------------------------------------------------------- solve

    fun solve(): ManualAim.Result {
        if (!placed()) {
            return ManualAim.solve(0f, 0f, 1f, 1f, 2f, 2f, ballR)
                .copy(valid = false, reason = "taruh bola C, T dan persegi meja dulu")
        }
        val ch = TableGeom.resolvePocket(
            pocketLock, cueX, cueY, tgtX, tgtY, ballR, pockets(), blockers()
        )
        return ch?.result ?: ManualAim.solve(cueX, cueY, tgtX, tgtY, cueX, cueY, ballR)
            .copy(valid = false, reason = "persegi meja belum valid")
    }

    /** Index pocket yang benar-benar dipakai (untuk HUD). */
    fun usedPocketIndex(): Int {
        if (!placed()) return -1
        if (pocketLock >= 0) return pocketLock
        return TableGeom.resolvePocket(
            pocketLock, cueX, cueY, tgtX, tgtY, ballR, pockets(), blockers()
        )?.index ?: -1
    }

    // ----------------------------------------------------------- persist

    fun save(ctx: android.content.Context) {
        val e = ctx.getSharedPreferences(Config.PREFS, android.content.Context.MODE_PRIVATE)
            .edit()
            .putFloat("h_cx", cueX).putFloat("h_cy", cueY)
            .putFloat("h_tx", tgtX).putFloat("h_ty", tgtY)
            .putFloat("h_tlx", tlX).putFloat("h_tly", tlY)
            .putFloat("h_trx", trX).putFloat("h_try", trY)
            .putFloat("h_blx", blX).putFloat("h_bly", blY)
            .putFloat("h_brx", brX).putFloat("h_bry", brY)
            .putInt("h_plock", pocketLock)
            .putFloat("h_r", ballR)
            .putBoolean("h_long", longLine)
            .putBoolean("h_bank", showBank)
            .putInt("h_bankn", bankCount)
            .putFloat("h_hudx", hudX).putFloat("h_hudy", hudY)
            .putFloat("h_huds", hudScale)
            .putBoolean("h_hudon", hudShow)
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
        tlX = p.getFloat("h_tlx", -1f)
        tlY = p.getFloat("h_tly", -1f)
        trX = p.getFloat("h_trx", -1f)
        trY = p.getFloat("h_try", -1f)
        blX = p.getFloat("h_blx", -1f)
        blY = p.getFloat("h_bly", -1f)
        brX = p.getFloat("h_brx", -1f)
        brY = p.getFloat("h_bry", -1f)
        pocketLock = p.getInt("h_plock", POCKET_AUTO)
        ballR = p.getFloat("h_r", 30f)
        longLine = p.getBoolean("h_long", true)
        showBank = p.getBoolean("h_bank", true)
        bankCount = p.getInt("h_bankn", 1)
        hudX = p.getFloat("h_hudx", -1f)
        hudY = p.getFloat("h_hudy", -1f)
        hudScale = p.getFloat("h_huds", 1f).coerceIn(0.6f, 2.5f)
        hudShow = p.getBoolean("h_hudon", true)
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
        tlX = sc(tlX, sx); tlY = sc(tlY, sy)
        trX = sc(trX, sx); trY = sc(trY, sy)
        blX = sc(blX, sx); blY = sc(blY, sy)
        brX = sc(brX, sx); brY = sc(brY, sy)
        for (i in 0 until BLOCKER_COUNT) {
            blockerX[i] = sc(blockerX[i], sx)
            blockerY[i] = sc(blockerY[i], sy)
        }
        onChanged?.invoke()
    }

    fun reset() {
        cueX = -1f; cueY = -1f
        tgtX = -1f; tgtY = -1f
        tlX = -1f; tlY = -1f
        trX = -1f; trY = -1f
        blX = -1f; blY = -1f
        brX = -1f; brY = -1f
        pocketLock = POCKET_AUTO
        clearBlockers()
        onChanged?.invoke()
    }
}
