# FormatForge — review

New Android app from scratch in `~/workspace/converter-app/`
(Kotlin + Compose, ARM64-only, applicationId `com.formatforge.app`, v1.0.0).

## What it does
- Real conversion, never rename: every job decodes and re-encodes with
  FFmpeg (libx264/AAC, VP9/Opus for WebM, libmp3lame, libvorbis, FLAC,
  PNG/WebP/JPEG). No stream-copy anywhere.
- Input type is detected from magic bytes, not the file name; the output
  is verified from its content before saving, so a wrong-format result
  fails loudly instead of pretending.
- Video MP4/MKV/WebM/MOV out + audio extraction; image JPG/PNG/WebP out
  with HEIC input detected; audio MP3/M4A/OGG/FLAC/WAV.
- Compression modes: near-lossless (CRF 16), balanced (CRF 23), maximum
  (CRF 30); image quality and audio bitrate scale the same way. Honest
  note in UI: absolute lossless only for PNG/FLAC/WAV/lossless WebP;
  otherwise "no visible loss". Size before/after is shown.
- SAF picker, MediaStore save to Downloads/FormatForge, progress from
  FFmpeg statistics, cancel, clear errors. No INTERNET permission:
  fully offline.

## Dependency
`dev.ffmpegkit-maintained:ffmpeg-kit-full-gpl:8.1.7` (pinned). The
original arthenica FFmpegKit was retired and its artifacts removed from
Maven Central in April 2025; this is the maintained drop-in fork with the
same API. GPL variant for libx264, so the app is GPL-3.0 (see README).

## Verification here
- Pure logic (`ConvertLogic.kt`) compiled with kotlinc and a harness ran:
  ALL PASS (sniffing, re-encode command, no stream-copy).
- MainActivity syntax scan: no syntax errors (unresolved Android/Compose
  references expected without the SDK classpath).
- XML files well-formed; workflow YAML valid; actions SHA-pinned.
- Unit tests in `app/src/test/.../ConvertLogicTest.kt` (run in CI).

## Not proven here — CI/device checklist
Full Gradle build cannot run in this environment (dependency downloads
blocked), so no APK was built here; output is source.
1. Run the `debug-apk` workflow: unit tests + assembleDebug must pass,
   including resolving the FFmpegKit fork artifact.
2. On phone: convert mkv→mp4, mp4→mp3 (extract), heic/jpg→webp,
   wav→flac; check each output opens and its real format matches.
3. Compress a large video in each mode; compare size/quality.
4. Cancel mid-conversion; confirm no partial file is saved.
5. Confirm output lands in Downloads/FormatForge and plays in gallery.
