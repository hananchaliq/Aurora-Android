# Aurora Music — Android (`v1.5.0`)

**Aurora** untuk Android adalah aplikasi pemutar musik native **Kotlin + Jetpack Compose + Material 3 + Media3 ExoPlayer + AGSL `RuntimeShader`** bebas iklan dengan paritas visual, protokol sinkronisasi lintas OS, dan fitur 1:1 bersama **Aurora iOS** dan **Aurora Windows** (skema rilis serentak SemVer `v1.5.0`).

## Fitur Utama (`v1.5.0`)
- **`AURORA_SYNC_V2:` Cross-OS Cloud Sync (Raw Deflate RFC 1951)**: Sinkronisasi 1-akun YouTube Music identik antar Android, iOS, dan Windows untuk **Streak Harian**, **Riwayat Pemutaran** (deduplikasi per menit, hingga 60 di vault & 150 lokal), dan **Playlist Kustom** lengkap dengan tombstones (`deletedPlaylistIds` & `removedPlaylistTracks`) serta kompatibilitas mundur `AURORA_SYNC_V1:`.
- **Spotify Dual-Source Catalog + Playlist Builder Kustom**: Pencarian paralel **`Semua` | `YT Music` | `Spotify`** tanpa API key pengguna dengan pemutaran 1-ketuk bebas iklan; pembuatan & pengelolaan playlist kustom lengkap (kolase 4-cover otomatis, rename, tambah lagu via pencarian cepat, atur urutan ↑/↓, hapus, dan sheet cepat **"Tambah ke Playlist"** dari baris lagu & Full Player).
- **Cross-OS Listen Together Zero-Gap (Internet & LAN WebSocket)**: Mode **Internet (`aurora.naan.my.id/api/listen`)** 1-ketuk menghasilkan kode `AUR-XXXX` + tautan undangan + deep link `aurora-sync://listen?room=AUR-XXXX`, dilengkapi kompensasi NTP clock offset & **micro speed-nudge (`0.985x–1.015x`)** tanpa patah-patah, serta **LAN WebSocket (`ws://<ip>:41729`)** lintas platform.
- **WA iOS Liquid Glass + Optimasi RAM 4–6 GB + Android System Dynamic Island**: Navigasi Liquid Glass dengan 0% GPU/CPU saat diam, overlay **Dynamic Island iPhone 15 Pro** beat-reactive berbasis RMS bass `AuroraSpatialAudioProcessor`, **Live Photo 3D v2** (subject contact shadow, animasi hidup halus, cutout AI berpresisi tinggi), lirik multi-sumber 3-tier, dan animasi api streak ala TikTok.
- **Swipe Gesture Cepat, Batch Download Offline + Auto-Limit Storage & Auto-Update Banner**: Geser kanan untuk *Putar Berikutnya*, geser kiri untuk *Suka / Tambah ke Playlist*, tombol **Unduh Semua** paralel terbatas (`2` unduhan bersamaan) dengan batas penyimpanan otomatis (`200 MB / 500 MB / 1 GB / Tanpa Batas`), serta notifikasi pembaruan otomatis dalam aplikasi.

## Build via Gradle / GitHub Actions
```bash
gradle testDebugUnitTest
gradle assembleRelease
```
APK output (R8 minified & signed): `Aurora-Android-v1.5.0.apk` + `Aurora-Android-v1.5.0.apk.sha256`.
