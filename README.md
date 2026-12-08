# Aurora Music — Android (`v1.1.0`)

**Aurora** untuk Android adalah aplikasi pemutar musik native **Kotlin + Jetpack Compose + Material 3 + Media3 ExoPlayer + AGSL `RuntimeShader`** bebas iklan dengan paritas visual, animasi hidup, dan fitur 1:1 bersama **Aurora iOS** dan **Aurora Windows** (skema rilis serentak SemVer `v1.1.0`).

## Fitur Utama (`v1.1.0`)
- **AGSL `RuntimeShader` Liquid Glass + Animasi Hidup 1:1 iOS**: Optik Snell's Law iOS 26 (`refraction: 13`, `chromatic: 6`, `bezelWidth: 20%`, `barBlur: 7px`, `tintOpacity: 38%`, `saturation: 220%`), latar belakang foto album blur hidup, 3D swipe cover + double-tap heart burst, scrubber interaktif shimmer, dan transisi spring halus.
- **Media3 ExoPlayer + 12 Template Audio FX Auralys & 8D DSP**: Real-time PCM `AuroraSpatialAudioProcessor` (8D Audio rotasi 360°, 4-comb Hall Reverb, Filter Lo-Fi / Underwater), 5-Band Hardware Equalizer, Mood Slowed / Nightcore, Crossfade, Sleep Timer, SponsorBlock, dan unduhan Offline `.m4a`.
- **YouTube Music Ad-Free & 3-Mode Spotify Smart Shuffle**: Login WebView YouTube Music terenkripsi (`EncryptedSharedPreferences`), sinkronisasi riwayat & lagu disukai, serta `Acak Pintar ✨`.
- **Lirik Karaoke Hidup + Ketuk-ke-Detik + Terjemahan + Chord Gitar**: Lirik sinkron per kata LRCLIB dengan auto-scale slowed/sped-up & auto-sync lirik polos, ketuk baris mana saja langsung lompat & putar, terjemahan `ID`/`EN`, dan Chord gitar interaktif.
- **Auvalys & Aurora Poster Studio (12 Template Kustom + Watermark Ikon Transparan)**: Template faithful **Auvalys Card** + 11 template kreatif (`Aurora 3D`, `Fotolive`, `Lyric Cinema`, `Cassette`, `Vinyl`, `CD Y2K`, `Polaroid`, `Magazine`, `Struk`, `Lockscreen 26`, `Neon Aura`), kustom teks/blur/warna/rasio (`9:16`, `4:5`, `1:1`), watermark ikon transparan di kanan tengah bawah, ekspor PNG & Video MP4 + Musik via `MediaCodec` + `MediaMuxer`.
- **Impor Playlist Spotify Gratis & Dengar Bersama (LAN `AUR-XXXX`)**.

## Build via Gradle / GitHub Actions
```bash
gradle testDebugUnitTest
gradle assembleDebug
```
APK output: `Aurora-Android-v1.1.0.apk`.
