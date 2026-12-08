# Aurora Music — Android (`v1.0.1`)

**Aurora** untuk Android adalah aplikasi pemutar musik native **Kotlin + Jetpack Compose + Material 3 + Media3 ExoPlayer + AGSL `RuntimeShader`** bebas iklan dengan paritas fitur penuh bersama **Aurora iOS** dan **Aurora Windows** (skema rilis serentak SemVer `v1.0.1`).

## Fitur Utama
- **AGSL `RuntimeShader` Liquid Glass + Interactive Touch Ripple**: Optik Snell's Law iOS 26 (`refraction: 13`, `chromatic: 6`, `bezelWidth: 20%`, `barBlur: 7px`, `tintOpacity: 38%`, `saturation: 220%`) dengan lensa loupe melayang yang bisa digeser & diatur secara live.
- **Media3 ExoPlayer Background Service + 5-Band Equalizer**: Pemutaran latar belakang mulus, normalisasi durasi MP4 `1.0x`, zero-stall seek, 5-Band Hardware Equalizer + 8 preset, Mood Slowed / Nightcore, Crossfade, Sleep Timer, SponsorBlock, dan unduhan Offline `.m4a`.
- **YouTube Music Ad-Free & 3-Mode Spotify Smart Shuffle**: Login WebView YouTube Music terenkripsi (`EncryptedSharedPreferences`), sinkronisasi riwayat & lagu disukai, serta `Acak Pintar ✨` dengan badge rekomendasi pintar.
- **Lirik Karaoke + Terjemahan + Chord Gitar**: Lirik sinkron LRCLIB + 1-tap terjemahan `ID`/`EN` + Chord gitar interaktif dengan Transpose, Capo, Kunci Mudah, & Diagram Fretboard 6 senar.
- **Auvalys Poster & Video Studio (100% Native Android)**: 8 template viral TikTok, foto kustom, ekspor 1080p PNG ke Galeri, dan ekspor **Video MP4 1080p + potongan lagu** menggunakan hardware `MediaCodec` + `MediaMuxer`.
- **Impor Playlist Spotify Gratis & Dengar Bersama (LAN `AUR-XXXX`)**.

## Build via Gradle / GitHub Actions
```bash
gradle testDebugUnitTest
gradle assembleDebug
```
APK output: `Aurora-Android-v1.0.1.apk`.
