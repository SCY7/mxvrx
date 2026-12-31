# MXG

A clean-room, open-source Android video player pairing a **Rust core playback engine** (`libmxvrx_core.so`, NDK 27.3, 16 KB page aligned) with a **Liquid Glass Material 3 frontend** (Kotlin + Jetpack Compose), optimized for both **Android phones and tablets**.

## Highlights (v0.2.0)

- **Rust Core (`rust-core/`)** — compiled to `arm64-v8a` & `x86_64` with panic-safe JNI (`std::panic::catch_unwind`):
  - **HW / HW+ / SW / AUTO Decoder Supervisor (`decoder.rs`)**: smart starting tier selection with automatic failover (`HW → HW+ → SW`) preserving exact position, speed, and pitch.
  - **Dual Subtitle & Structure Engine (`subtitle.rs`)**: SRT, WebVTT, and SSA/ASS parser with `O(log n)` lookup, timing offsets, overlap avoidance, dialogue seek, and **subtitle-based intro/outro & scene chapter detection**.
  - **Real-Time Audio DSP (`audio_dsp.rs`)**: 10-band biquad peaking EQ, Night Mode compressor, stereo balance, and **0–200% soft-limited volume boost**.
  - **Atomic Persistence (`storage.rs`)**: temp-file → `fsync` → atomic rename JSON history & bookmarks store.

- **Android App (`android-app/`)** — Kotlin + Jetpack Compose + Media3/ExoPlayer + bundled Jellyfin FFmpeg Audio:
  - **Liquid Glass Redesign**: layered translucent surfaces, specular hairline borders, ambient backdrop, **Nested Folders** hierarchical tree view with breadcrumbs, and **Multi-Select** batch actions (move, copy, share, pin, hide, delete).
  - **Player Upgrades**: **Sonic pitch preservation** (zero distortion at 2×+) + manual **Pitch control**, **0%–100% overlay opacity**, **pinch-to-zoom out (35%–400%)**, **YouTube-style live seek preview thumbnails** with `CLOSEST_SYNC` fast scrubbing, **Dynamic Ambient Mode** glow, compact **top long-press FF pill**, **long-press Aspect Ratio menu**, **long-press 0.05× Speed & Pitch slider**, **Background Playback** foreground service (`MxgMediaService` with lock-screen MediaStyle controls), and **"End of video"** sleep timer.
  - **Chapters & Language Priority**: binary **MKV EBML** + **MP4 `chpl`** + sidecar (`.chapters.txt`/`.cue`) + subtitle-derived chapters, plus deterministic ISO-639-1/2/name audio & subtitle language matching (`LanguageMatcher`).
  - **Subtitles Rework**: full styling (font style, size, text/bg color, opacity, outline, vertical position) applied to **both** external and embedded `SubtitleView`, lifting smoothly upward when controls appear.
  - **Consistent In-Place Updates**: signed via `keystore.properties` (local) or GitHub Actions Secrets (CI) so builds update directly without uninstalling.

## Build

```bash
# 1. Test & cross-compile the Rust core for Android
./scripts/build_rust_android.sh

# 2. Run JVM unit tests & build the debug APK
cd android-app && gradle :app:testDebugUnitTest :app:assembleDebug
```

## Signing Configuration

Signing credentials are never committed to this repository. Supply them using either:
- **Local builds:** create `android-app/keystore.properties` (ignored by Git) with `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`.
- **CI builds:** configure repository secrets `MXG_KEYSTORE_BASE64`, `MXG_STORE_PASSWORD`, `MXG_KEY_ALIAS`, and `MXG_KEY_PASSWORD`.

## Attribution

- Frontend UI/UX inspired by [Riteshp2001/mpvRx](https://github.com/Riteshp2001/mpvRx).

## License

Clean-room original implementation licensed under **AGPL-3.0-or-later** (see [LICENSE](LICENSE)). Contains no proprietary third-party APK code or binaries.
