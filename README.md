# AimGuide — overlay garis bantu bidik (8 Ball Pool)

APK Android pihak ketiga: window melayang yang membaca layar lewat
`MediaProjection`, mendeteksi bola, menghitung ghost-ball, dan menggambar
garis bidik di atas game. Pola sama seperti app screen-recorder.

Tanpa input injection. Tanpa root. Tanpa permission INTERNET.

## Download APK (siap install)

[**Releases → v1.0**](https://github.com/jarvisnya/aimguide/releases/tag/v1.0)

| File | Ukuran | Keterangan |
|---|---|---|
| `AimGuide-v1.0-release.apk` | 47 KB | signed v2, R8 minified |
| `AimGuide-v1.0-debug.apk` | 892 KB | debug |

```bash
adb install -r AimGuide-v1.0-release.apk
```

Atau unduh di HP lalu buka file APK (izinkan "Install unknown apps").

Signature SHA-256: `2d77b2bd348f3988fc56f635721c34920151ac839d92a6c5646405c314fb7355`

## Build dari source

```bash
./gradlew testDebugUnitTest    # 17 test
./gradlew assembleDebug
./gradlew assembleRelease      # butuh keystore.properties
```

Kebutuhan: JDK 17+, Android SDK platform 36, build-tools 36.0.0.

### Signing

`keystore.properties` **tidak** ada di repo (gitignored). Tanpa file itu
`assembleRelease` tetap jalan tapi menghasilkan APK unsigned. Formatnya:

```properties
storeFile=/path/ke/aimguide.jks
storePassword=...
keyAlias=aimguide
keyPassword=...
```

## Pakai

1. Buka **AimGuide** → **Mulai overlay**.
2. Izinkan *Display over other apps*.
3. Izinkan *Screen capture* (dialog sistem MediaProjection).
4. Buka 8 Ball Pool. Garis hijau = arah cue ball, kuning = jalur bola target.
5. Bubble di kiri layar: tap = on/off, drag = pindah posisi.

## Kalibrasi (wajib sekali per device)

Default `ballR` dan 6 titik pocket hanya perkiraan. Tanpa kalibrasi garis
akan meleset.

1. Screenshot meja game (Power + Volume Down), simpan ke galeri.
2. AimGuide → **Kalibrasi** → **Pilih gambar**.
3. Geser 6 handle kuning ke mulut pocket.
4. **Radius + / -** sampai lingkaran merah pas diameter bola.
5. **Simpan**. Nilai masuk SharedPreferences (`aimguide_calib`).

Kalau garis masih meleset: radius terlalu besar/kecil, atau titik pocket
bergeser. Ulangi langkah 3–4.

## Arsitektur

| File | Isi |
|---|---|
| `Config.kt` | semua konstanta kalibrasi + default. Tanpa logika. |
| `Calib.kt` | baca/tulis SharedPreferences, pocket ternormalisasi 0..1. |
| `Vision.kt` | RGB→HSV, `classify` 9 kelas warna, flood-fill iteratif → `List<Blob>`. |
| `Pipeline.kt` | ghost-ball, cut angle, blockage, konversi capture↔screen. |
| `GuideService.kt` | foreground service, VirtualDisplay 0.35x, ImageReader, throttle 5 fps. |
| `OverlayView.kt` | window `TYPE_APPLICATION_OVERLAY`, `NOT_TOUCHABLE`, gambar garis. |
| `BubbleView.kt` | window terpisah, drag + tap toggle. |
| `CalibrationActivity.kt` | UI geser 6 pocket + atur radius. |
| `MainActivity.kt` | rantai izin overlay → notifikasi → MediaProjection. |

Alur data:

```
VirtualDisplay (0.35x) -> ImageReader RGBA_8888 -> Bitmap -> IntArray
  -> Vision.findBalls (ruang capture)
  -> Pipeline.best (pocket screen * scale)
  -> OverlayView.aim (ruang screen)
```

Rumus geometri (jangan diubah tanpa ubah test):

```
u = normalize(P - T)
G = T - 2R*u
d = normalize(G - C)
cut = acos(clamp(dot(d,u), -1, 1))
blocked = distSeg(other, C, G) < 2R-EPS  ||  distSeg(other, T, P) < 2R-EPS
```

## Data kalibrasi terukur (frame asli 1600x720 landscape)

Semua konstanta di `Vision.kt` berasal dari pengukuran, bukan tebakan:

| Item | Nilai terukur |
|---|---|
| Resolusi frame | 1600x720 landscape |
| Playfield | `(367,161)` 936x489 |
| Radius bola | **14.5 px** (jarak pusat bertetangga 29 px / 2) |
| Lingkaran nomor putih | r 0..7 px (±0.5 R) — **tidak** membawa warna |
| Pita warna asli | r 9..14 px (0.62 R .. 0.96 R) |
| Felt | rgb(56,152,184) h195 s0.70 v0.72 |
| Rail/background | rgb(24,40,56) h219 s0.56 v0.23 |
| Centroid hue | yellow 40, orange 24, red 356, maroon 10, green 130, blue 216, purple 266 |
| Cue ball | s<0.20 v>0.75 dari r=0 sampai r=11 |

## Batasan yang diketahui

- `Config.CAPTURE_SCALE = 1.0`. Nilai 0.35 yang dipakai di draft awal
  **terbukti terlalu kecil**: radius bola jadi ~5 px di capture, di bawah
  ambang deteksi yang bisa diandalkan.
- **Rak bola menempel belum bisa dipisah pada frame JPEG WhatsApp.**
  Terukur: 9 bola rack melebur jadi satu klaster 123x74 px (area 4082).
  Erosi 8..15 px sudah disweep, tidak ada yang memisahkan — sebabnya badan
  berwarna bola hanya pita ~5 px di antara lingkaran nomor dan tepi blur,
  dan JPEG memfragmentasinya. Perlu frame PNG resolusi penuh
  (`adb exec-out screencap -p`), di mana radius bola ~33 px dan pita warna
  ~17 px.
- Cue ball terdeteksi andal (terverifikasi di dua frame asli).
- `Vision.classify` memakai toleransi hue ketat (15° untuk biru, 26° untuk
  lain) karena felt h195 dan bola biru h216 hanya beda 21°. Bola biru juga
  butuh s≥0.58 untuk membedakannya dari felt.
- Rotate layar saat service jalan belum di-handle penuh: `screenOrientation`
  activity dikunci portrait, tapi service tidak re-create VirtualDisplay.
- Release APK unsigned → harus di-`apksigner` manual sebelum install.

## Test

17 test, semuanya lulus (`./gradlew testDebugUnitTest`):

| Suite | Isi |
|---|---|
| `PipelineTest` | 7 test geometri: head-on, cut angle, blockage, skala, distSeg |
| `VisionTest` | 8 test pada kanvas sintetis bergaya frame asli: nomor putih 0.5R, highlight, warna menempel |
| `RealFrameTest` | 2 test pada JPEG asli di `src/test/resources/`; assert cue ball + tidak ada spam false positive |

## Risiko

Overlay screenshot aktif + pola pemakaian tidak wajar terdeteksi mudah oleh
anti-cheat game. Konsekuensi: ban akun. Pakai hanya untuk eksperimen pribadi
di akun buangan.
