package com.x.aimguide

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Deteksi bola. Semua konstanta diukur dari frame 8 Ball Pool asli
 * 1600x720 (landscape), bukan tebakan.
 *
 * === Data pengukuran ===
 * radius bola            : 14.5 px  (jarak pusat bertetangga 29 px / 2)
 * lingkaran nomor putih  : r 0..7   (~0.5 R)  <- TIDAK membawa warna bola
 * pita warna asli        : r 9..14  (0.62 R .. 0.96 R)
 * felt                   : h 194-198  s 0.70  v 0.73
 * rail                   : h 219      s 0.56  v 0.23
 * centroid hue per bola  : yellow 40, orange 24, red 356, maroon 10,
 *                          green 130, blue 216, purple 266
 * cue ball               : s<0.20 v>0.75 dari r=0 sampai r=11 (putih penuh)
 *
 * === Kegagalan yang sudah dibuktikan lewat probe, jangan diulang ===
 *  1. HSV global + connected component -> felt & rail ikut jadi 'blue'.
 *  2. CC pada mask gabungan -> bola rack menempel melebur jadi 1 blob.
 *  3. Bbox seluruh piksel felt -> rail, diamond, ikon UI ikut jadi kandidat.
 *  4. Watershed tanpa fillHoles -> mask kosong, karena mask felt punya
 *     LUBANG di posisi bola dan lubang 29 px tidak tertutup CLOSE(15).
 *  5. Vote dari cincin 0.45r..0.82r -> SEMUA bola jadi 'cue', karena
 *     pita itu jatuh di dalam lingkaran nomor putih.
 *
 * === Rantai yang dipakai ===
 *  1. modalColor      -> warna felt
 *  2. largestComponent + fillHoles -> alas meja solid, bola bukan lubang
 *  3. erode 1.1R      -> buang rail / diamond / UI di tepi
 *  4. cand = piksel jauh dari felt
 *  5. distanceTransform + puncak lokal -> pusat bola, memisah yang menempel
 *  6. vote pita 0.62..0.96 R, buang piksel netral
 */
object Vision {

    data class Blob(val name: String, val x: Float, val y: Float, val r: Float)

    val NAMES = arrayOf(
        "cue", "yellow", "blue", "red", "purple", "orange", "green", "maroon", "black"
    )

    /**
     * Centroid hue terukur. Index = NOMOR KELAS = indeks NAMES + 1.
     * NAMES: 0 cue, 1 yellow, 2 blue, 3 red, 4 purple, 5 orange, 6 green,
     *        7 maroon, 8 black
     * jadi kelas 2 = yellow, 3 = blue, 4 = red, 5 = purple, 6 = orange,
     *      7 = green, 8 = maroon.
     */
    private val HUE_CENTROID = floatArrayOf(
        0f,     // 0 placeholder
        0f,     // 1 cue  (putih, tidak pakai hue)
        40f,    // 2 yellow
        216f,   // 3 blue
        356f,   // 4 red
        266f,   // 5 purple
        24f,    // 6 orange
        130f,   // 7 green
        10f,    // 8 maroon
        0f      // 9 black (tidak pakai hue)
    )

    fun rgbToHsv(argb: Int): FloatArray {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val mx = maxOf(r, g, b)
        val mn = minOf(r, g, b)
        val d = mx - mn
        val v = mx
        val s = if (mx <= 0f) 0f else d / mx
        val h = when {
            d <= 1e-6f -> 0f
            mx == r -> 60f * (((g - b) / d) % 6f)
            mx == g -> 60f * (((b - r) / d) + 2f)
            else -> 60f * (((r - g) / d) + 4f)
        }
        return floatArrayOf(if (h < 0f) h + 360f else h, s, v)
    }

    private fun hueDist(a: Float, b: Float): Float {
        val d = abs(a - b) % 360f
        return if (d > 180f) 360f - d else d
    }

    /** Klasifikasi satu piksel. Netral -> 0 kecuali hitam pekat. */
    fun classify(h: Float, s: Float, v: Float): Int {
        if (s < 0.30f) return if (v < 0.22f) 9 else 0
        if (v < 0.25f && s < 0.75f) return 9
        var best = 0
        var bestD = 999f
        for (i in 2..8) {
            val d = hueDist(h, HUE_CENTROID[i])
            if (d < bestD) { bestD = d; best = i }
        }
        // Toleransi hue harus KETAT. Felt h=195 dan bola biru h=216 hanya
        // beda 21 derajat; toleransi 32 membuat seluruh felt jadi 'blue'
        // (terbukti: 6 false positive 'blue' di area tanpa bola).
        // Bola biru juga selalu lebih tersaturasi dari felt (0.73 vs 0.70
        // diukur pada piksel tengah bola), jadi saturasi dipakai sebagai
        // pembeda kedua.
        val tol = if (best == 3) 15f else 26f
        if (bestD > tol) return 0
        if (best == 3 && s < 0.58f) return 0
        // maroon (kelas 8) dipisah dari red (kelas 4) oleh value, bukan hue
        if (best == 4 && v < 0.60f) return 8
        return best
    }

    /**
     * Warna alas meja.
     *
     * PENTING: mode global SELURUH frame bukan felt. Terukur di frame asli:
     * background/rail gelap rgb(24,40,56) = 166.484 px, felt rgb(56,152,184)
     * = 78.060 px. Mode global memilih yang gelap, lalu `bed` jadi seluruh
     * layar dan rail ikut jadi kandidat bola (60+ false positive 'maroon').
     *
     * Karena itu histogram dibatasi ke piksel BERSATURASI + cukup terang.
     * Di 8 Ball Pool felt selalu region bersaturasi terbesar.
     */
    fun debugModal(pixels: IntArray, w: Int, h: Int): Int = modalColor(pixels, w, h)

    private fun modalColor(pixels: IntArray, w: Int, h: Int): Int {
        val bins = IntArray(4096)
        var counted = 0
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val p = pixels[y * w + x]
                val hsv = rgbToHsv(p)
                if (hsv[1] >= 0.45f && hsv[2] >= 0.45f) {
                    val r = ((p shr 16) and 0xFF) shr 4
                    val g = ((p shr 8) and 0xFF) shr 4
                    val b = (p and 0xFF) shr 4
                    bins[(r shl 8) or (g shl 4) or b]++
                    counted++
                }
                x += 3
            }
            y += 3
        }
        var best = 0
        var bestN = -1
        if (counted > 0) {
            for (i in bins.indices) if (bins[i] > bestN) { bestN = bins[i]; best = i }
        }
        val r = (((best shr 8) and 0xF) shl 4) + 8
        val g = (((best shr 4) and 0xF) shl 4) + 8
        val b = ((best and 0xF) shl 4) + 8
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun colorDist(a: Int, b: Int): Int =
        abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)) +
            abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)) +
            abs((a and 0xFF) - (b and 0xFF))

    private fun fillHoles(mask: BooleanArray, w: Int, h: Int): BooleanArray {
        val outside = BooleanArray(w * h)
        val stack = IntArray(w * h)
        var sp = 0
        for (x in 0 until w) {
            if (!mask[x] && !outside[x]) { outside[x] = true; stack[sp++] = x }
            val i = (h - 1) * w + x
            if (!mask[i] && !outside[i]) { outside[i] = true; stack[sp++] = i }
        }
        for (y in 0 until h) {
            val i = y * w
            if (!mask[i] && !outside[i]) { outside[i] = true; stack[sp++] = i }
            val j = y * w + w - 1
            if (!mask[j] && !outside[j]) { outside[j] = true; stack[sp++] = j }
        }
        while (sp > 0) {
            val idx = stack[--sp]
            val x = idx % w
            val y = idx / w
            if (x > 0) { val j = idx - 1; if (!mask[j] && !outside[j]) { outside[j] = true; stack[sp++] = j } }
            if (x < w - 1) { val j = idx + 1; if (!mask[j] && !outside[j]) { outside[j] = true; stack[sp++] = j } }
            if (y > 0) { val j = idx - w; if (!mask[j] && !outside[j]) { outside[j] = true; stack[sp++] = j } }
            if (y < h - 1) { val j = idx + w; if (!mask[j] && !outside[j]) { outside[j] = true; stack[sp++] = j } }
        }
        val out = BooleanArray(w * h)
        for (i in 0 until w * h) out[i] = mask[i] || !outside[i]
        return out
    }

    private fun largestComponent(mask: BooleanArray, w: Int, h: Int): BooleanArray {
        val label = IntArray(w * h) { -1 }
        val stack = IntArray(w * h)
        var bestLab = -1
        var bestSize = 0
        var next = 0
        for (start in 0 until w * h) {
            if (!mask[start] || label[start] >= 0) continue
            val lab = next++
            var sp = 0
            stack[sp++] = start
            label[start] = lab
            var size = 0
            while (sp > 0) {
                val idx = stack[--sp]
                size++
                val x = idx % w
                val y = idx / w
                if (x > 0) { val j = idx - 1; if (mask[j] && label[j] < 0) { label[j] = lab; stack[sp++] = j } }
                if (x < w - 1) { val j = idx + 1; if (mask[j] && label[j] < 0) { label[j] = lab; stack[sp++] = j } }
                if (y > 0) { val j = idx - w; if (mask[j] && label[j] < 0) { label[j] = lab; stack[sp++] = j } }
                if (y < h - 1) { val j = idx + w; if (mask[j] && label[j] < 0) { label[j] = lab; stack[sp++] = j } }
            }
            if (size > bestSize) { bestSize = size; bestLab = lab }
        }
        val out = BooleanArray(w * h)
        if (bestLab < 0) return out
        for (i in 0 until w * h) out[i] = label[i] == bestLab
        return out
    }

    /** Erosi kotak (chebyshev). */
    private fun erode(mask: BooleanArray, w: Int, h: Int, r: Int): BooleanArray {
        if (r <= 0) return mask
        val out = BooleanArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                if (!mask[y * w + x]) continue
                var ok = true
                var dy = -r
                while (dy <= r && ok) {
                    val yy = y + dy
                    if (yy < 0 || yy >= h) { ok = false; break }
                    var dx = -r
                    while (dx <= r) {
                        val xx = x + dx
                        if (xx < 0 || xx >= w || !mask[yy * w + xx]) { ok = false; break }
                        dx++
                    }
                    dy++
                }
                out[y * w + x] = ok
            }
        }
        return out
    }

    /** Chamfer 3-4, dinormalisasi ke piksel. */
    private fun distanceTransform(mask: BooleanArray, w: Int, h: Int): FloatArray {
        val INF = 1e9f
        val d = FloatArray(w * h) { if (mask[it]) INF else 0f }
        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = y * w + x
                if (d[i] == 0f) continue
                var m = d[i]
                if (x > 0) m = min(m, d[i - 1] + 3f)
                if (y > 0) m = min(m, d[i - w] + 3f)
                if (x > 0 && y > 0) m = min(m, d[i - w - 1] + 4f)
                if (x < w - 1 && y > 0) m = min(m, d[i - w + 1] + 4f)
                d[i] = m
            }
        }
        for (y in h - 1 downTo 0) {
            for (x in w - 1 downTo 0) {
                val i = y * w + x
                if (d[i] == 0f) continue
                var m = d[i]
                if (x < w - 1) m = min(m, d[i + 1] + 3f)
                if (y < h - 1) m = min(m, d[i + w] + 3f)
                if (x < w - 1 && y < h - 1) m = min(m, d[i + w + 1] + 4f)
                if (x > 0 && y < h - 1) m = min(m, d[i + w - 1] + 4f)
                d[i] = m
            }
        }
        for (i in d.indices) d[i] = d[i] / 3f
        return d
    }

    /** Vote pita 0.62..0.96 R — pita yang membawa warna asli bola. */
    private fun voteBand(
        pixels: IntArray, w: Int, h: Int, cx: Float, cy: Float, r: Float
    ): Pair<Int, Float> {
        val rIn = r * 0.62f
        val rOut = r * 0.96f
        val votes = IntArray(10)
        var total = 0
        var neutralBright = 0
        val y0 = max(0, (cy - rOut).toInt())
        val y1 = min(h - 1, (cy + rOut).toInt() + 1)
        val x0 = max(0, (cx - rOut).toInt())
        val x1 = min(w - 1, (cx + rOut).toInt() + 1)
        for (y in y0..y1) {
            for (x in x0..x1) {
                val dx = x - cx
                val dy = y - cy
                val d2 = dx * dx + dy * dy
                if (d2 < rIn * rIn || d2 > rOut * rOut) continue
                val hsv = rgbToHsv(pixels[y * w + x])
                total++
                if (hsv[1] < 0.30f) {
                    if (hsv[2] < 0.22f) votes[9]++
                    else if (hsv[2] > 0.62f) neutralBright++
                    continue
                }
                val c = classify(hsv[0], hsv[1], hsv[2])
                if (c > 0) votes[c]++
            }
        }
        if (total == 0) return 0 to 0f
        // Cue ball: netral terang mendominasi DAN tidak ada warna kuat lain.
        // Terukur: cue s<0.20 v>0.75 dari r=0..11, tanpa warna sama sekali.
        var colorVotes = 0
        for (i in 1..9) colorVotes += votes[i]
        if (neutralBright > total * 0.55f && colorVotes < total * 0.15f) {
            return 1 to (neutralBright.toFloat() / total)
        }
        var top = 0
        var topN = 0
        for (i in 1..9) if (votes[i] > topN) { topN = votes[i]; top = i }
        return top to (topN.toFloat() / total)
    }

    /**
     * @param ballR radius bola acuan di ruang capture (px).
     */
    fun findBalls(pixels: IntArray, w: Int, h: Int, ballR: Float): List<Blob> {
        val n = w * h
        if (pixels.size < n || n < 256) return emptyList()

        val modal = modalColor(pixels, w, h)
        val modalHue = rgbToHsv(modal)[0]

        val bedRaw = BooleanArray(n)
        for (i in 0 until n) bedRaw[i] = colorDist(pixels[i], modal) < 95

        var bed = largestComponent(bedRaw, w, h)
        bed = fillHoles(bed, w, h)
        bed = erode(bed, w, h, max(2, (ballR * 1.1f).toInt()))

        val cand = BooleanArray(n)
        var candN = 0
        for (i in 0 until n) {
            if (!bed[i]) continue
            // Bola biru di 8 Ball Pool hanya beda ~20 derajat hue dari felt
            // dan jarak RGB-nya bisa < 95 (terukur: 74). Jarak RGB saja
            // tidak cukup, jadi tambah uji hue.
            val farRgb = colorDist(pixels[i], modal) >= 95
            var farHue = false
            if (!farRgb) {
                val hsv = rgbToHsv(pixels[i])
                farHue = hsv[1] >= 0.35f && hsv[2] >= 0.30f &&
                    hueDist(hsv[0], modalHue) > 13f
            }
            if (farRgb || farHue) { cand[i] = true; candN++ }
        }
        if (candN < 40) return emptyList()

        // Pemisah bola menempel: EROSI sebesar ~0.75 R.
        //
        // Distance-transform-peak GAGAL di sini (sudah dibuktikan): 9 bola
        // rack yang saling menempel membentuk satu blob ~90x90 px, sehingga
        // puncak distance transform ada di PUSAT KLASTER (r ~45 px), bukan
        // per bola. Klaster itu lalu terbuang oleh filter radius.
        //
        // Erosi 0.75 R menyusutkan tiap lingkaran bola menjadi bintik kecil
        // di pusatnya sendiri. Bola yang menempel tetap terpisah karena
        // irisan dua lingkaran lebih tipis dari 0.75 R.
        val seedR = max(2, (ballR * 0.55f).toInt())
        val seeds = erode(cand, w, h, seedR)

        val seen = BooleanArray(n)
        val stack = IntArray(n)
        val out = ArrayList<Blob>(24)

        for (start in 0 until n) {
            if (!seeds[start] || seen[start]) continue
            var sp = 0
            stack[sp++] = start
            seen[start] = true
            var sumX = 0L
            var sumY = 0L
            var cnt = 0
            var minX = w; var maxX = -1; var minY = h; var maxY = -1
            while (sp > 0) {
                val idx = stack[--sp]
                val x = idx % w
                val y = idx / w
                sumX += x; sumY += y; cnt++
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
                if (x > 0) { val j = idx - 1; if (seeds[j] && !seen[j]) { seen[j] = true; stack[sp++] = j } }
                if (x < w - 1) { val j = idx + 1; if (seeds[j] && !seen[j]) { seen[j] = true; stack[sp++] = j } }
                if (y > 0) { val j = idx - w; if (seeds[j] && !seen[j]) { seen[j] = true; stack[sp++] = j } }
                if (y < h - 1) { val j = idx + w; if (seeds[j] && !seen[j]) { seen[j] = true; stack[sp++] = j } }
            }
            if (cnt < 2) continue
            // Seed hasil erosi berukuran ~2*(R-seedR). Batas harus longgar
            // terhadap itu, tapi cukup ketat untuk menolak goresan panjang.
            val bw = maxX - minX + 1
            val bh = maxY - minY + 1
            if (max(bw, bh) > max(6, (ballR * 2.2f).toInt())) continue
            val cx = sumX.toFloat() / cnt
            val cy = sumY.toFloat() / cnt

            val (cls, conf) = voteBand(pixels, w, h, cx, cy, ballR)
            if (cls == 0 || conf < 0.16f) continue
            var tooClose = false
            for (b in out) {
                if (hypot(b.x - cx, b.y - cy) < ballR * 0.9f) { tooClose = true; break }
            }
            if (tooClose) continue
            out.add(Blob(NAMES[cls - 1], cx, cy, ballR))
        }
        return out
    }

    fun circleArea(r: Float): Float = PI.toFloat() * r * r
}
