package com.x.aimguide

/**
 * Satu-satunya tempat nilai kalibrasi. Tidak ada logika di sini.
 * Nilai final dibaca dari SharedPreferences saat service start;
 * konstanta di bawah hanya fallback.
 */
object Config {

    const val PREFS = "aimguide_calib"
    const val K_RADIUS = "ball_radius_capture_px"
    const val K_POCKETS = "pockets_screen_norm"
    const val K_AIM_W = "aim_w"
    const val K_AIM_H = "aim_h"

    /**
     * Skala capture. 0.35 terlalu kecil: pada frame 1600x720 terukur radius
     * bola hanya 14.5 px, dan di capture 0.35x jadi ~5 px — di bawah ambang
     * deteksi yang bisa diandalkan. 1.0 = resolusi penuh.
     */
    const val CAPTURE_SCALE = 1.0f

    /**
     * Radius bola di ruang CAPTURE (px).
     * Terukur dari frame asli 1600x720: jarak pusat bertetangga 29 px -> R=14.5.
     * Kalau layar device lain, skala linear terhadap lebar layar:
     *   R = 14.5 * (screenW / 1600)
     */
    const val DEFAULT_BALL_R = 14.5f

    /** radius bola minimal/maksimal relatif terhadap ballR saat filter blob. */
    const val R_MIN_FACTOR = 0.55f
    const val R_MAX_FACTOR = 1.70f
    const val CIRCULARITY_MIN = 0.55f

    /** ambang sudut potong. di atas ini shot dibuang. */
    const val MAX_CUT_DEG = 85.0f

    /** toleransi blockage dalam px ruang capture. */
    const val BLOCK_EPS = 2.0f

    /** fps proses maksimum. */
    const val TARGET_FPS = 5

    /**
     * 6 pocket dalam koordinat ternormalisasi (0..1) terhadap lebar/tinggi layar.
     * Default: layout meja 8 Ball Pool portrait. Urutan tidak penting.
     */
    val DEFAULT_POCKETS_NORM: List<Pair<Float, Float>> = listOf(
        0.065f to 0.088f,
        0.500f to 0.062f,
        0.935f to 0.088f,
        0.065f to 0.437f,
        0.500f to 0.463f,
        0.935f to 0.437f
    )
}
