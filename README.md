# Dropfast (Droplist)

Pemutar YouTube Music native untuk **Android** (`android/`) dan **Windows Desktop** (`desktop/`). Dibangun tanpa WebView player utama agar ringan, hemat baterai, dan tetap responsif di 120 Hz.

## Unduhan

Unduh rilis terbaru dari halaman [Releases](https://github.com/FyarrAja/Droplist/releases/latest):

- **Android**: `dropfast-android.apk` (Android 8.0+ / API 26+, Release APK terkompresi R8 sekitar 2.7 MB)
- **Windows Desktop**: `dropfast.exe` (Windows 10/11 64-bit)
- **Checksum**: `SHA256SUMS.txt` (diverifikasi otomatis oleh updater aplikasi)

## Fitur Utama

### Android (`android/`)
- **Kotlin + Jetpack Compose + Media3 (ExoPlayer)** dengan playback latar belakang dan kontrol notifikasi/lockscreen.
- **Audio Engine**: 7-band Biquad DSP (`Auto`, `Flat`, `Hi-Fi`, `Bass`, `Vocal`, `Warm`, `Custom`), Bass Boost aman untuk speaker HP, Spatial Audio, dan normalisasi volume.
- **Tampilan Frosted Glass**: backdrop adaptif (`Artwork`, `Aurora`, `Ocean`, `Rose`, `Graphite`, atau wallpaper portrait HD dari Wallhaven/galeri) dengan dukungan `120 Hz`.
- **Home & Search**: rekomendasi Indie & R&B global (`Daniel Caesar`, `Rex Orange County`, `JVKE`, `SZA`) serta filter lagu AI/SEO spam dan regional di Home & Auto-Radio. Pencarian manual tetap bebas dengan cache LRU dan virtualisasi baris penuh.
- **Library Ringkas**: langsung menampilkan grid playlist (termasuk `Liked Music` dari akun YouTube Music) dan ringkasan statistik lagu disukai, playlist, serta jumlah putar.
- **Lirik Sinkron**: tampilan fokus penuh tanpa kartu MV; double-tap tepat di baris teks lirik untuk loncat waktu.
- **Auto-Update Dalam Aplikasi**: cek `releases/latest` di latar belakang saat dibuka, tampilkan notifikasi *Update tersedia*, unduh APK langsung di aplikasi, verifikasi `SHA256SUMS.txt`, lalu buka installer Android. Tersedia juga tombol manual di **Profil & Setelan > Sistem > Pembaruan Aplikasi**.

### Windows Desktop (`desktop/`)
- **Rust + egui/eframe + rodio/symphonia/opus-decoder** tanpa browser engine.
- **Antarmuka Glassmorphism**: scroll halus, tema backdrop/wallpaper, lirik sinkron, antrean, dan EQ.
- **Auto-Update Dalam Aplikasi**: cek `releases/latest` dari `FyarrAja/Droplist`, unduh `dropfast.exe`, verifikasi `SHA256SUMS.txt`, ganti binary secara atomik, dan restart otomatis tanpa membuka browser.

## Cara Build dari Source

### Android
Membutuhkan JDK 17+, Android SDK (`compileSdk 35`), dan Gradle 8.10.2.

```powershell
cd android
gradle assembleRelease --no-daemon
```

Hasil: `android/app/build/outputs/apk/release/app-release.apk`.

### Desktop (Windows)
Membutuhkan Rust toolchain 1.90+.

```powershell
cd desktop
cargo build --release
copy target\release\tubefast.exe dropfast.exe
```

## Mekanisme Rilis & Auto-Update

Setiap rilis baru di `FyarrAja/Droplist` menggunakan tag semver `vX.Y.Z` (lebih tinggi dari `versionName` Android / `version` di `desktop/Cargo.toml`) dan menyertakan tiga asset:

1. `dropfast-android.apk`
2. `dropfast.exe`
3. `SHA256SUMS.txt` (SHA-256 untuk kedua file di atas)

Baik versi Android maupun Desktop otomatis mendeteksi rilis terbaru, mengunduh langsung di dalam aplikasi, memverifikasi SHA-256, dan memasang pembaruan tanpa pengguna perlu membuka GitHub.

## Lisensi & Atribusi

Bagian `desktop/` dikembangkan berdasarkan basis proyek open-source `tubefast` berlisensi MIT (lihat `desktop/LICENSE`). Repository ini menyimpan kode sumber dan rilis Dropfast tanpa menyertakan kredensial, cookie, atau data akun pengguna.
