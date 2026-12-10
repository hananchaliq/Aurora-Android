# Aurora Music — Android (`v1.4.0`)

**Aurora** untuk Android adalah aplikasi pemutar musik native **Kotlin + Jetpack Compose + Material 3 + Media3 ExoPlayer + AGSL `RuntimeShader`** bebas iklan dengan paritas visual, animasi hidup, dan fitur 1:1 bersama **Aurora iOS** dan **Aurora Windows** (skema rilis serentak SemVer `v1.4.0`).

## Fitur Utama (`v1.4.0`)
- **AGSL `RuntimeShader` Liquid Glass + Animasi Hidup 1:1 iOS**: Optik Snell's Law iOS 26 (`refraction: 13`, `chromatic: 6`, `bezelWidth: 20%`, `barBlur: 7px`, `tintOpacity: 38%`, `saturation: 220%`), latar belakang foto album blur hidup, 3D swipe cover + double-tap heart burst, scrubber interaktif shimmer, dan transisi spring halus.
- **Media3 ExoPlayer + 12 Template Audio FX Auralys, DSP Soft Limiter & Persistensi Atomik**: Real-time PCM `AuroraSpatialAudioProcessor` (8D Audio rotasi 360°, 4-comb Hall Reverb stereo & mono, Filter Lo-Fi / Underwater, `tanh` soft-clipping limiter), 5-Band Hardware Equalizer dengan lifecycle audio-session aman, Mood Slowed / Nightcore, Crossfade halus (`0–8 dtk`), Radio Autoplay, Sleep Timer, SponsorBlock, penyimpanan pengaturan crash-safe atomik, dan unduhan Offline `.m4a` / `.webm` terverifikasi.
- **YouTube Music Ad-Free & 3-Mode Spotify Smart Shuffle**: Login WebView YouTube Music terenkripsi (`EncryptedSharedPreferences`), sinkronisasi riwayat, lagu disukai & Cloud Vault 3-perangkat, serta `Acak Pintar ✨`.
- **Lirik Karaoke Hidup + Dynamic Island + Ketuk-ke-Detik + Terjemahan + Chord Gitar**: Lirik sinkron per kata LRCLIB dengan kalibrasi timing offset terpadu (Full Player & Dynamic Island), auto-scale slowed/sped-up, ketuk baris mana saja langsung lompat & putar, terjemahan `ID`/`EN`, dan Chord gitar interaktif.
- **Poster 3D AI Studio (1–5 Lagu + Live Video Export)**: Subject cutout AI on-device (ML Kit Subject & Selfie Segmentation), kartu 3D Liquid Glass, stiker emoji, watermark transparan, serta ekspor PNG & Video MP4 + Musik via `MediaCodec` + `MediaMuxer`.
- **Impor Playlist Spotify Cepat (Paralel Terkendali) & Dengar Bersama (LAN `AUR-XXXX`)**.

## Build via Gradle / GitHub Actions
```bash
gradle testDebugUnitTest
gradle assembleRelease
```
APK output (R8 minified & signed): `Aurora-Android-v1.4.0.apk` + `Aurora-Android-v1.4.0.apk.sha256`.
