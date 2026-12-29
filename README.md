# FormatForge

Real on-device format converter for Android (ARM64). It truly decodes and
re-encodes with FFmpeg — it never just renames the extension — and it proves
the output format from the file content before saving.

## Features
- Video: MP4 / MKV / WebM / MOV / AVI / 3GP / TS / GIF (animated) / WMV /
  FLV / MPG / M4V / OGV / VOB out, plus audio extraction.
- Image: JPG / PNG / WebP / BMP / TIFF / GIF / ICO / TGA / PPM / JP2 out;
  HEIC and AVIF inputs are detected and converted.
- Audio: MP3 / M4A / AAC / OGG / Opus / FLAC / WAV / AIFF / WMA / AMR / SPX.
- Compression modes: near-lossless, balanced, maximum compression.
  Absolute "no quality loss" is only possible for lossless targets
  (PNG, BMP, TIFF, TGA, PPM, FLAC, WAV, AIFF, lossless WebP); other modes are "no visible loss" or
  controlled loss. The app shows size before/after.
- Fully offline: no INTERNET permission, nothing is uploaded.
- Pick via the system file picker (SAF), save to Downloads/FormatForge
  via MediaStore, progress bar and cancel.

## Build
Push to GitHub and run the `debug-apk` workflow, or locally with JDK 17:
`gradle :app:assembleDebug` (Gradle 8.11.1). The debug APK is signed with
an ephemeral debug key.

## Dependency and license
FFmpeg via the maintained FFmpegKit fork, pinned:
`dev.ffmpegkit-maintained:ffmpeg-kit-full-gpl:8.1.7`
(the original arthenica artifacts were removed from Maven Central in
April 2025). The GPL variant provides libx264, so this app is GPL-3.0.
