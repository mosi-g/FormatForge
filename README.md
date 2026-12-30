<p align="center">
  <img src="docs/assets/icon.png" width="112" alt="FormatForge">
</p>

<h1 align="center">FormatForge</h1>

<p align="center"><b>Real conversion, right on your phone.</b><br>
An offline format converter for Android — video, image and audio, decoded and re-encoded for real.</p>

<p align="center">
  <a href="https://github.com/mosi-g/FormatForge/releases"><b>Download</b></a> ·
  <a href="#quick-start">Quick start</a> ·
  <a href="#formats">Formats</a> ·
  <a href="#subtitles">Subtitles</a> ·
  <a href="#building">Build</a>
</p>

<!-- VIDEO: attach FormatForge-explainer-small.mp4 here in the GitHub README
     editor (must be under 10MB) so it plays inline via the user-attachments
     link GitHub inserts. Poster fallback if inline attach is not possible:
     link a poster image to docs/FormatForge-diagram-explainer.mp4 instead. -->

<p align="center">
  <b>▶ Watch the one-minute explainer</b> — how FormatForge works, narrated by Pari.
</p>

---

Most "converter" apps just rename the extension and hope. FormatForge is maintained by **mosi** and actually converts: it detects the real input format from the file content, decodes and re-encodes with FFmpeg, then proves the output format from the file before saving it.

- **35 output formats:** 14 video, 10 image, 11 audio — plus audio extraction from video.
- **Real conversion:** decode and re-encode, never a renamed extension.
- **Subtitles preserved:** MKV keeps every track, MP4/WebM convert the text, nothing is dropped silently.
- **Compression:** three modes, with the size shown honestly before and after.
- **Fully offline:** no INTERNET permission, no uploads, no account, no analytics.
- **Fast mode:** when the source codecs already fit the target container, only the container changes.

## Quick start

> [!IMPORTANT]
> **Use the `arm64-v8a` (or universal) APK on real phones.** The pinned FFmpegKit build ships native libraries only for arm64-v8a and x86_64, so the `armeabi-v7a` and `x86` APKs install and open but cannot convert — the app says so instead of crashing. Use `x86_64` on emulators.

1. Download the APK for your device from [Releases](https://github.com/mosi-g/FormatForge/releases) and install it.
2. Pick a video, image or audio file with the system file picker.
3. Choose the output format and, if you want it smaller, a compression mode.
4. Convert. The result lands in the `FormatForge` folder under Pictures, Movies or Music, with progress and cancel along the way.

Optional all-files access lets the app read a file from any folder without copying it first; without it, the system picker still works. The permission prompt is the simple, ordinary kind.

## Formats

<details>
<summary><b>All 35 output formats</b></summary>

| Kind | Outputs |
|---|---|
| Video (14) | MP4 · MKV · WebM · MOV · AVI · 3GP · TS · GIF (animated) · WMV · FLV · MPG · M4V · OGV · VOB, plus audio extraction |
| Image (10) | JPG · PNG · WebP · BMP · TIFF · GIF · ICO · TGA · PPM · JP2 |
| Audio (11) | MP3 · M4A · AAC · OGG · Opus · FLAC · WAV · AIFF · WMA · AMR · SPX |

HEIC and AVIF inputs are detected and converted. They are not offered as outputs: the bundled FFmpeg has no real HEIC/AVIF encoder, and FormatForge does not fake one.

</details>

## Subtitles

Subtitles are preserved, and the app tells you what will happen before you convert:

| Target | Subtitles |
|---|---|
| MKV | every track copied (text and bitmap), attachments kept |
| MP4 / MOV / M4V / 3GP | text subtitles converted to mov_text; bitmap dropped with a warning |
| WebM | text subtitles converted to WebVTT; bitmap dropped with a warning |
| TS | DVB bitmap subtitles copied |
| MPG / VOB | DVD bitmap subtitles copied |
| AVI / FLV / WMV / OGV / GIF | cannot carry subtitles — warned before converting, MKV suggested, drop reported in the result |

All audio tracks are kept too, with language and default/forced flags where the container allows. Nothing is dropped silently.

## Compression

Three modes: no visible loss, balanced, and maximum compression. Absolute "no quality loss" is only possible for lossless targets (PNG, BMP, TIFF, TGA, PPM, FLAC, WAV, AIFF, lossless WebP) — the app says so honestly and shows the size before and after.

**Fast mode** is on by default: if the source codecs already fit the target container, only the container changes and the original picture and sound are kept. Otherwise it tries the phone's hardware encoder, then a fast software encode, then the full encode. Maximum compression always re-encodes. The result message names the method that was used.

## Privacy

- **Fully offline:** the app has no INTERNET permission. Nothing is uploaded, ever.
- **No account, no analytics.** Backups are disabled; the app stores no user data of its own.
- **Your files stay yours:** conversion happens on-device and outputs go to your own Pictures / Movies / Music folders.

## Known limits

- The `armeabi-v7a` and `x86` APKs cannot convert (no FFmpeg native libraries for those ABIs in the pinned FFmpegKit build); the app shows a clear message and disables Convert. Use arm64 or universal on real phones, x86_64 on emulators.
- No HEIC/AVIF output — no real encoder in the bundled FFmpeg.
- AMR output depends on the bundled libopencore encoder and still needs on-device confirmation.
- `MANAGE_EXTERNAL_STORAGE` is restricted on Google Play; this build is meant for direct / GitHub distribution. The app works without it through the system picker.
- Debug APKs from CI are signed with an ephemeral debug key, so they do not install over each other.

## Building

JDK 17 and the included Gradle wrapper (8.11.1):

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Or push to GitHub and run the `debug-apk` workflow; the `FormatForge-debug-apks` artifact contains arm64-v8a, armeabi-v7a, x86, x86_64 and universal debug APKs. Dependency versions live in `gradle/libs.versions.toml`.

## Credits and license

FormatForge converts with FFmpeg via the maintained FFmpegKit fork, pinned: `dev.ffmpegkit-maintained:ffmpeg-kit-full-gpl:8.1.7`. The GPL variant provides libx264, so FormatForge is licensed under [GPL-3.0](LICENSE).

Current version: 1.5.0.
