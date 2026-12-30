# FormatForge

Real on-device format converter for Android. It converts with
FFmpeg and proves the output format from the file content before
saving — it never just renames the extension.

## Features

- Video out: MP4 / MKV / WebM / MOV / AVI / 3GP / TS / GIF (animated) /
  WMV / FLV / MPG / M4V / OGV / VOB, plus audio extraction.
- Image out: JPG / PNG / WebP / BMP / TIFF / GIF / ICO / TGA / PPM /
  JP2. HEIC and AVIF inputs are detected and converted; there is no
  real HEIC/AVIF encoder in the bundled FFmpeg, so they are not
  offered as outputs.
- Audio out: MP3 / M4A / AAC / OGG / Opus / FLAC / WAV / AIFF / WMA /
  AMR / SPX.
- The real input format is detected from magic bytes, not the name.
- Compression modes: no visible loss, balanced, maximum compression.
  Absolute "no quality loss" is only possible for lossless targets
  (PNG, BMP, TIFF, TGA, PPM, FLAC, WAV, AIFF, lossless WebP); the app
  says so honestly and shows size before/after.
- Subtitles are preserved: MKV keeps every subtitle track (text
  and bitmap) plus attachments; MP4/MOV/M4V/3GP keep text subtitles
  as mov_text; WebM keeps them as WebVTT; TS/MPG/VOB keep matching
  bitmap subtitles. Containers that cannot carry subtitles
  (AVI/FLV/WMV/OGV/GIF) say so in the app before converting and in
  the result — nothing is dropped silently. All audio tracks are
  kept too.
- Fast mode (on by default): if the source codecs already fit the
  target container, only the container changes and the original
  picture/sound is kept; otherwise it tries the phone's hardware
  encoder, then a fast software encode, then the full encode.
  Maximum compression always re-encodes. Turn fast mode off to force
  a codec change. The result message names the method that was used.
- Fully offline: no INTERNET permission, nothing is uploaded, no
  account, no analytics. Backups are disabled; the app stores no
  user data of its own.
- Pick via the system file picker (SAF). Optional all-files access
  lets it read a file from any folder without copying it first;
  without it, SAF still works. Output goes to the `FormatForge`
  folder under Pictures / Movies / Music, with progress and cancel.
- Persian and English UI from string resources, following the device
  language. Design tokens are documented in `DESIGN.md`.

## Build

JDK 17 and the included Gradle wrapper (8.11.1):

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Or push to GitHub and run the `debug-apk` workflow; the
`FormatForge-debug-apks` artifact contains arm64-v8a, armeabi-v7a,
x86, x86_64 and universal debug APKs. The debug APKs are signed
with an ephemeral debug key, so CI builds do not install over each
other. Note: the pinned FFmpegKit AAR ships native libraries only
for arm64-v8a and x86_64, so the armeabi-v7a and x86 APKs install
and open but cannot convert (the app says so); use arm64 or
universal on real phones.

Dependency versions live in `gradle/libs.versions.toml`.
Past version reviews live in `docs/reviews/`.

## Dependency and license

FFmpeg via the maintained FFmpegKit fork, pinned:
`dev.ffmpegkit-maintained:ffmpeg-kit-full-gpl:8.1.7`
(the original arthenica artifacts were removed from Maven Central in
April 2025). The GPL variant provides libx264, so this app is GPL-3.0.

## Known limits

- AMR output depends on the bundled libopencore encoder; it still
  needs an on-device confirmation.
- `MANAGE_EXTERNAL_STORAGE` is restricted on Google Play; this build
  is meant for direct / GitHub distribution. The app works without
  it through the system picker.
