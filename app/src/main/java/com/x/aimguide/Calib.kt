package com.x.aimguide

import android.content.Context
import android.graphics.Point

/**
 * Baca/tulis nilai kalibrasi ke SharedPreferences.
 * Pocket disimpan ternormalisasi (0..1) supaya tetap valid lintas resolusi.
 */
object Calib {

    fun ballR(ctx: Context): Float = prefs(ctx)
        .getFloat(Config.K_RADIUS, Config.DEFAULT_BALL_R)

    fun setBallR(ctx: Context, v: Float) = prefs(ctx).edit()
        .putFloat(Config.K_RADIUS, v).apply()

    fun pocketsNorm(ctx: Context): List<Pair<Float, Float>> {
        val raw = prefs(ctx).getString(Config.K_POCKETS, null) ?: return Config.DEFAULT_POCKETS_NORM
        val parsed = raw.split(';').mapNotNull { s ->
            val p = s.split(',')
            if (p.size != 2) null else {
                val x = p[0].toFloatOrNull()
                val y = p[1].toFloatOrNull()
                if (x == null || y == null) null else x to y
            }
        }
        return if (parsed.size == 6) parsed else Config.DEFAULT_POCKETS_NORM
    }

    fun setPocketsNorm(ctx: Context, pts: List<Pair<Float, Float>>) {
        val raw = pts.joinToString(";") { "${it.first},${it.second}" }
        prefs(ctx).edit().putString(Config.K_POCKETS, raw).apply()
    }

    // ---- Mode MANUAL ----

    /**
     * Radius lingkaran yang digambar user untuk bola putih dan bola target.
     * Skala linear terhadap lebar layar supaya konsisten di device lain.
     * Default: 0.021 * lebar layar (di 1600 px -> 33.6 px, cocok dengan
     * radius bola terukur 14.5 px pada frame 1600x720 bila capture 1x).
     */
    fun handleRadius(ctx: Context, screenW: Int): Float {
        val stored = prefs(ctx).getFloat("key_handle_r", -1f)
        if (stored > 0f) return stored
        return (screenW * 0.021f).coerceAtLeast(18f)
    }

    fun setHandleRadius(ctx: Context, r: Float) {
        prefs(ctx).edit().putFloat("key_handle_r", r).apply()
    }

    /** Pocket di ruang layar untuk ukuran layar tertentu. */
    fun pocketsScreen(ctx: Context, screenW: Int, screenH: Int): List<Pair<Float, Float>> =
        pocketsNorm(ctx).map { (x, y) -> x * screenW to y * screenH }

    fun reset(ctx: Context) {
        prefs(ctx).edit().clear().apply()
    }

    private fun prefs(ctx: Context) =
        ctx.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE)
}
