# FormatForge v11 — subtitles preserved + multi-arch APKs

Version 1.5.0 (versionCode 11, per-ABI offsets below). From v10
(1.4.0/10). mosi, 2026-12-30: «اپ فرمت اگر میتونی کاری کن که
زیرنویس ها رو پاک نکنه» + workflows build arm64, armv7, x86 and
universal APKs.

## Subtitles

Root cause: no explicit `-map`, so FFmpeg's default stream
selection kept one audio track and dropped subtitles and
attachments; fast remux mapped only `0:v:0` + `0:a:0?`.

Now every video conversion (full, fast, hardware, remux) maps the
first video, all audio tracks the container can hold, subtitles
per container, metadata and chapters:

| Target | Subtitles |
|---|---|
| MKV | copy all (SRT/ASS/PGS/DVD/DVB…), attachments kept |
| MP4 / MOV / M4V / 3GP | text → mov_text; bitmap dropped + warned |
| WebM | text → WebVTT (ASS styling lost); bitmap dropped + warned |
| TS | DVB bitmap copy only |
| MPG / VOB | DVD bitmap copy only |
| AVI / FLV / WMV / OGV / GIF | cannot carry subtitles in FFmpeg; dropped + warned, MKV suggested |

Language/title metadata and default/forced dispositions ride with
the mapped streams (MP4 keeps language + disposition, drops the
title tag; MKV/WebM keep title too).

Honesty in UI (fa/en): when the picked file's real path is
readable it is probed at pick time and the note under the format
chips says kept / converted / partially dropped (count, choose
MKV) / dropped / none. When it cannot be probed yet, the note
says what would happen. After conversion the output is probed and
the result line reports kept/dropped subtitle counts. If probing
failed entirely, subtitles are mapped generically with one final
no-subtitle fallback attempt so conversion still succeeds, and the
result reports the drop. Nothing is dropped silently.

## Multi-arch APKs

ABI splits: armeabi-v7a, arm64-v8a, x86, x86_64 + universal
(`isUniversalApk`), splits as the only ABI mechanism (no
`ndk.abiFilters`). Per-ABI versionCodes: base 11 → universal 11,
armeabi-v7a 111, arm64-v8a 112, x86 113, x86_64 114.
Workflow uploads `FormatForge-debug-apks` with
`FormatForge-1.5.0-<abi>-debug.apk` for all five.

Verified from the pinned AAR itself (downloaded
`dev.ffmpegkit-maintained:ffmpeg-kit-full-gpl:8.1.7`, listed
`jni/`): native libraries exist only for arm64-v8a and x86_64.
There is no armeabi-v7a or x86 FFmpeg in this AAR. Those two APKs
therefore install and open but cannot convert; the app checks the
process ABI and shows a clear fa/en message with the Convert
button disabled instead of crashing with UnsatisfiedLinkError.
Use arm64 (or universal) on real phones, x86_64 on emulators.

## Verification here

- Local FFmpeg 9.1 subtitle proof: built a sample MKV (H.264, two
  AAC tracks eng/fra, SRT eng default, ASS fas forced, one
  attachment), ran the app's exact command templates:
  - MKV: both audio, subrip + ass copied, attachment kept,
    language/title/disposition preserved.
  - MP4: both audio, two mov_text, language + disposition kept,
    title dropped by the muxer.
  - WebM (VP9): both audio, two WebVTT, metadata preserved.
  - AVI: converts with both audio, no subtitle stream (container
    limit, warned in UI).
  - Container rejection confirmed for AVI/FLV/WMV/OGV subtitle
    streams and text→bitmap conversion (TS/MPG/VOB).
- Pure-logic tests compiled and run with real JUnit: 27 passed
  (24 before + subtitle plan matrix, command maps, unknown-sub
  fallback).
- kotlinc parse scan of changed Kotlin: no syntax errors.
  XML 11 files parse; strings 56 en / 56 fa, no duplicates.
  YAML/TOML parse. No INTERNET permission (comment only).
- Full Gradle build still blocked here by distribution-download
  SSL; not claimed. CI/phone is the proof, especially the splits
  output names, per-ABI versionCodes, and FFmpegKit subtitle
  encoders (mov_text/WebVTT) in the Android build.

## Phone proof still needed

- CI debug-apk green with five APKs; install arm64 over v10.
- Convert an MKV with subtitles to MKV, MP4 and WebM; check
  subtitle tracks in a player. Convert to AVI and see the warning
  before and the dropped note after.
- Fast mode remux with subtitles; AMR; permission row.
