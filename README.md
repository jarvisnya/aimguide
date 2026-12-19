# AimGuide — overlay garis bantu bidik (8 Ball Pool)

APK Android pihak ketiga: window melayang di atas game yang menghitung
**ghost ball** dan **sudut potong** dari titik yang kamu tentukan sendiri.

Cukup **dua bola** (C dan T) — meja diatur sekali lewat 4 sudut, dan
6 mulut pocket muncul otomatis dari persegi itu.

Tanpa root. Tanpa input injection. Tanpa permission INTERNET.

## Yang baru di v1.5 — panel info bisa dipindah & di-pinch

Panel info (cut/pocket/bidik) sekarang **window terpisah**, bukan bagian dari
overlay pasif. Akibatnya bisa disentuh:

| Gestur | Fungsi |
|---|---|
| geser satu jari | pindahkan panel ke mana saja |
| cubit dua jari | perbesar / perkecil teks (0,6x – 2,5x) |
| tap | sembunyikan panel; nyalakan lagi lewat tombol `HUD` di menu |

Posisi dan skala tersimpan, jadi tidak perlu diatur ulang tiap buka app.
Tombol `HUD` di menu juga berfungsi sebagai on/off panel.

**Lingkaran C dan T sekarang selalu tampil.** Dulu keduanya ikut hilang saat
garis bidik disembunyikan lewat bubble, sehingga terkesan "lingkaran tidak
muncul". Sekarang hanya garis bantu, sudut meja, dan bola penghalang yang
ikut toggle — C dan T tetap di tempatnya.

**Ikon bubble diganti logo** (huruf M ungu + orbit) dan dibuat lebih kecil
dari ring (0,72 x diameter dalam), bubble sendiri turun dari 132 px ke 112 px.

## Yang baru di v1.4 — meja diatur seperti crop foto

Dulu kamu harus menggeser handle **P** (mulut pocket) satu per satu ke pocket
yang mau dibidik. Sekarang:

1. Geser **4 sudut meja** (handle siku putih) mengelilingi meja game —
   persis seperti menarik kotak crop di aplikasi foto.
2. Keenam mulut pocket langsung muncul, dihitung dari persegi itu.
3. Geser **C** dan **T** saja. Selesai.

Pocket terbaik dipilih otomatis (bisa dikunci lewat menu kalau mau). Jadi
tidak ada lagi mengatur P manual, dan tidak ada salah taruh pocket.

Orientasi meja dideteksi dari bentuk persegi: kalau lebar > tinggi, pocket
tengah ada di sisi atas/bawah (meja rebah). Kalau tinggi ≥ lebar, pocket
tengah pindah ke kiri/kanan (meja tegak).

## Kenapa mode manual

Deteksi otomatis lewat `MediaProjection` sudah dicoba dan **gagal pada bola
yang menempel**: pada frame 1600×720 radius bola cuma 14.5 px, dan badan
berwarna bola hanya pita ~5 px di antara lingkaran nomor putih dan tepi blur.
JPEG memfragmentasinya, sehingga 9 bola rack melebur jadi satu klaster
123×74 px. Erosi 8–15 px sudah disweep, tidak ada yang memisahkan.

Mode manual menghapus seluruh masalah itu: **kamu** yang menaruh titik, jadi
tidak ada deteksi gambar yang bisa salah.

## Cara pakai (mode manual)

1. Buka AimGuide → **Mulai mode manual** → izinkan *Display over other apps*
2. Buka 8 Ball Pool
3. **Setel meja sekali**: geser 4 handle siku putih ke 4 sudut meja game
4. Geser **C** (biru) = pusat bola putih, **T** (kuning) = pusat bola target
5. Baca hasil di pojok kiri atas

Pocket tidak perlu digeser. Keenam mulut muncul dari persegi di langkah 3.

### Menu opsi (tekan lama bubble, 0,55 detik)

Panel muncul di **bawah** layar supaya tidak menutupi meja.

| Tombol | Fungsi |
|---|---|
| `AUTO` | pocket dipilih otomatis, ambil sudut potong terkecil |
| `1`..`6` | kunci pocket tertentu |
| `HUD` | tampilkan / sembunyikan panel info |
| `B1`..`B4` | aktif/nonaktifkan bola penghalang. Muncul handle oranye yang bisa digeser. Bola di jalur bidik akan memblokir (garis jadi **TIDAK VALID**), bola di jalur target hanya diberi peringatan. |
| `LONG` | garis bidik diperpanjang sampai rail (garis hijau putus-putus) |
| `BANK` | lintasan bola putih setelah kontak + pantulan (garis cyan) |
| `CLR` | hapus semua bola penghalang |
| `TBL` | kembalikan persegi meja ke posisi awal |

Tombol yang aktif berwarna hijau.

Yang digambar:

| Elemen | Arti |
|---|---|
| persegi putih putus-putus | batas meja (dari 4 sudut) |
| 6 titik di tepi persegi | mulut pocket hasil turunan; yang dipakai diberi cincin kuning + label |
| garis hijau `C → ghost` | arah bidik |
| lingkaran putus-putus hijau | **titik perhentian bidik** — posisi pusat bola putih saat menyentuh bola target |
| garis kuning `T → pocket` | jalur bola target ke pocket |
| titik hijau di tepi bola target | titik kontak |
| garis putih putus-putus | arah bola putih setelah kontak (`stun` kalau berhenti) |
| garis hijau putus-putus panjang | perpanjangan ke rail (`LONG`) |
| garis cyan | pantulan (`BANK`) |
| lingkaran oranye + X | bola penghalang yang menghalangi jalur |

HUD menampilkan `cut`, nama pocket (`(auto)` kalau dipilih otomatis), `bidik`
(derajat), jarak `cue→ghost` dan `tgt→pocket`.

Nama pocket mengikuti orientasi meja:

| Meja rebah (lebar > tinggi) | Meja tegak (tinggi ≥ lebar) |
|---|---|
| K-A, A-T, K-A2 (atas kiri→kanan) | K-A, Ka-A (atas kiri→kanan) |
| K-B, B-T, K-B2 (bawah kiri→kanan) | K-T, Ka-T (tengah kiri→kanan) |
| | K-B, Ka-B (bawah kiri→kanan) |

Bubble di kiri layar: tap = sembunyikan/tampilkan, drag = pindah.

### Warna `cut`

| Warna | Arti |
|---|---|
| hijau (`< 30°`) | mudah |
| kuning (`30–60°`) | wajar |
| merah (`> 60°`) | tipis, perlu pelan |

`cut > 88°` ditolak: garis menampilkan **TIDAK VALID** + alasannya.

## Rumus

```
P  = pocket dari persegi meja (6 pilihan, lihat TableGeom)
u  = normalize(P − T)          arah bola target harus berjalan
G  = T − 2R·u                  pusat bola putih saat kontak (ghost ball)
d  = normalize(G − C)          arah bidik
cut = acos(clamp(d·u, −1, 1))  sudut potong
K  = T − R·u                   titik sentuh di permukaan bola target
v_perp = d − (d·u)·u           sisa gerak bola putih setelah kontak
```

Pocket tidak disimpan sebagai titik, tapi **diturunkan** dari persegi meja:

```
inset = 0.015 × sisi
meja rebah: (L+ix,T+iy) (cx,T+iy) (R−ix,T+iy) | (L+ix,B−iy) (cx,B−iy) (R−ix,B−iy)
meja tegak: (L+ix,T+iy) (R−ix,T+iy) (L+ix,cy) (R−ix,cy) (L+ix,B−iy) (R−ix,B−iy)
```

Pocket yang dipakai = yang memberi `score` tertinggi:

```
score = 0.75 × (1 − cut/88) + 0.25 × (1 − dist/1400)
```


`v_perp = 0` saat `d == u`: pada tembakan lurus bola putih **berhenti** (stun),
bukan menyimpang ke samping. Ini yang digambar sebagai garis putus-putus putih.

## Download APK

Lihat halaman **[Releases](../../releases)**.

```bash
adb install -r AimGuide-v1.4-release.apk
```

Atau unduh di HP lalu buka file APK (izinkan "Install unknown apps").

## Build dari source

```bash
./gradlew testDebugUnitTest    # 84 test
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

## Arsitektur

### Mode manual (default)

| File | Isi |
|---|---|
| `ManualAim.kt` | geometri murni: ghost ball, cut, titik kontak, tangent. Tanpa Android. |
| `TableGeom.kt` | persegi meja → 6 pocket, orientasi, skor, pemilihan pocket otomatis. Tanpa Android. |
| `Rays.kt` | potong sinar ke rail + lintasan pantul. Tanpa Android. |
| `AimState.kt` | posisi C/T + 4 sudut meja + radius + kunci pocket, disimpan ke SharedPreferences. |
| `HudView.kt` | panel info sebagai window **touchable** sendiri: drag untuk pindah, pinch untuk skala, tap untuk sembunyikan. |
| `AimOverlayView.kt` | window **pasif** layar penuh (`NOT_TOUCHABLE`) — hanya menggambar garis dan meja. |
| `HandleView.kt` | window kecil **touchable**, satu per handle. Sudut meja digambar sebagai siku. |
| `AimService.kt` | foreground service, pemilik semua window. Tanpa MediaProjection. |
| `MenuView.kt` | panel 2 baris di bawah layar: AUTO/1-6 dan B1-B4/LONG/BANK/CLR/TBL. |
| `BubbleView.kt` | toggle + drag posisi, tekan lama = menu. |
| `MainActivity.kt` | pemilih mode + rantai izin. |

Kenapa handle jadi window terpisah, bukan satu window penuh yang di-toggle
touchable-nya: toggling `FLAG_NOT_TOUCHABLE` pada window layar penuh membuat
tap hilang atau flicker tepat saat jari menyentuh. Dengan window kecil
terpisah, sentuhan di luar handle **selalu** sampai ke game, dan drag handle
tertangkap penuh.

### Mode otomatis (eksperimental)

| File | Isi |
|---|---|
| `Vision.kt` | HSV classify, largestComponent + fillHoles, erosi, vote pita 0.62–0.96R |
| `Pipeline.kt` | pemilihan shot dari hasil deteksi |
| `GuideService.kt` | MediaProjection + VirtualDisplay 1.0×, throttle 5 fps |
| `CalibrationActivity.kt` | geser 6 pocket + atur radius |

Butuh izin screen capture. Andal untuk **cue ball** saja; rak bola menempel
belum terpisah pada resolusi ini.

## Data kalibrasi terukur (frame asli 1600×720)

| Item | Nilai |
|---|---|
| Playfield | `(367,161)` 936×489 |
| Radius bola | **14.5 px** (jarak pusat bertetangga 29 px ÷ 2) |
| Lingkaran nomor putih | r 0–7 px (±0.5 R) — bukan warna bola |
| Pita warna asli | r 9–14 px (0.62 R – 0.96 R) |
| Felt | rgb(56,152,184) h195 s0.70 v0.72 |
| Rail | rgb(24,40,56) h219 s0.56 v0.23 |
| Centroid hue | yellow 40, orange 24, red 356, maroon 10, green 130, blue 216, purple 266 |

Mode manual **tidak butuh** angka-angka ini — hanya radius lingkaran handle,
default `0.021 × lebar layar`, disimpan lewat `Calib.setHandleRadius`.

## Batasan

- Mode manual: akurasi bergantung ketepatan menaruh C, T, dan 4 sudut meja.
  Radius handle menentukan besar ghost ball, jadi harus disesuaikan dengan
  ukuran bola game.
- Persegi meja mengasumsikan meja **persegi panjang sejajar layar**. Kalau
  kamera miring (perspektif), pocket hasil turunan akan bergeser sedikit.
- Pemilihan pocket otomatis memakai sudut potong + jarak saja; tidak
  memperhitungkan posisi bola lain kecuali yang sudah ditandai B1..B4.
- Bola penghalang harus diaktifkan manual lewat menu (B1..B4), maksimal 4.
  Kalau ada bola lain di jalur tapi belum ditandai, garis tetap digambar
  seolah jalur bersih.
- Pantulan (`BANK`) mengabaikan bola yang dilewati; hanya menghitung rail.
- Spin (english) tidak dihitung: semua perhitungan mengasumsikan tembakan
  tanpa spin, sehingga arah bola putih setelah kontak memakai `v_perp`.
- Mode otomatis: rak bola menempel belum terdeteksi.

## Test

84 test, semuanya lulus (`./gradlew testDebugUnitTest`):

| Suite | Isi |
|---|---|
| `HudStateTest` | 8 test (baru): default skala 1.0, batas skala 0.6–2.5, panel bisa dipindah, toggle HUD tidak mengubah geometri, C/T selalu tampil |
| `TableGeomTest` | 18 test: 6 pocket dari persegi, orientasi rebah/tegak, pocket di dalam batas, skor, pilih pocket terbaik, kunci pocket, geser sudut menjaga persegi |
| `ManualAimTest` | 16 test: ghost 2R dari target, cut 45°/85°/89°, stun lurus, tangent, pocket vertikal, guard input |
| `BlockerTest` | 11 test: deteksi bola penghalang di jalur bidik vs jalur target, batas 2R, cue/target tidak dihitung sebagai penghalang |
| `RaysTest` | 14 test: potong sinar ke 4 rail, pantulan, truncation `maxLen`, segmen tetap di dalam meja |
| `PipelineTest` | 7 test geometri mode otomatis |
| `VisionTest` | 8 test kanvas sintetis bergaya frame asli |
| `RealFrameTest` | 2 test pada JPEG asli; assert cue ball + tidak ada spam false positive |

## Peringatan

Overlay + pola pakai tidak wajar mudah terdeteksi anti-cheat game.
Konsekuensi: ban akun. Pakai di akun buangan.
