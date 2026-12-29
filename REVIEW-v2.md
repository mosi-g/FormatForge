# FormatForge v2 — review (more formats)

mosi asked: «فرمت های بیشتری بزار مثلا mp4به Avi» + «هرچی بیشتر بهتر».
Version bumped to 1.1.0 (versionCode 2). Same real decode+re-encode rule,
no stream-copy, output verified from content (`Sniffer.matches`).

## Final format list (output)
- Video (14): MP4, MKV, WebM, MOV, **AVI** (MPEG-4 + MP3), **3GP**
  (H.264 + AAC), **TS** (MPEG-TS, H.264 + AAC), **GIF** animated
  (palettegen/paletteuse; fps/width/colors scale with quality), **WMV**
  (WMV2 + WMA2 in ASF), **FLV** (FLV1 + MP3), **MPG** (MPEG-2 + MP2),
  **M4V** (H.264 + AAC), **OGV** (Theora + Vorbis), **VOB** (MPEG-2 + AC-3).
  Video input can also extract to every audio format below.
- Image (10): JPG, PNG, WebP, **BMP**, **TIFF** (LZW/deflate), **GIF**
  (still), **ICO** (≤256px), **TGA** (RLE at max compression), **PPM**,
  **JP2** (JPEG 2000).
- Audio (11): MP3, M4A, **AAC** (ADTS), OGG (Vorbis), **Opus** (libopus),
  FLAC, WAV, **AIFF** (PCM BE), **WMA** (WMA2 in ASF), **AMR**
  (libopencore_amrnb, 8 kHz mono, 12.2/10.2/7.95 kbps by quality),
  **SPX** (libspeex).

Input detection is by magic bytes for all of the above, plus HEIC and
AVIF inputs (ftyp brand) which convert to the image outputs. Ogg
subtype (Opus/Theora/Speex/Vorbis) is read from the first packet header.
Head read raised 16 → 512 bytes (needed for MPEG-TS sync check at
188/376 and Ogg headers). ASF (WMV/WMA) shares one GUID; kind falls
back to MIME, defaulting to video. TGA has no magic bytes: input kind
falls back to MIME, output is verified by successful encode + non-empty.

Every new format has three-level compression parameters (CRF/qscale/
bitrate/palette/quality as applicable), fa/en UI strings
(`formats_note`), and unit tests (sniffing, AVI re-encode, every catalog
format × every quality builds a re-encode command with no `copy`,
animated-GIF palette, content matching).

## Rejected, honestly
- **AVIF output: not added.** It needs an AV1 encoder (libaom). The
  original FFmpegKit full-gpl package explicitly excludes libaom, and
  the maintained fork's library list for 8.1.7 could not be verified
  here, so adding it would risk a fake/broken option. AVIF *input* is
  detected and converts out. Revisit if the fork confirms libaom.
- **HEIC output: not added** (no libheif encoder in FFmpegKit).
- **RM/SWF/WEBP-animated output: not added** (no usable encoder/muxer
  path in this FFmpeg build).

## Verification here
- ConvertLogic compiled with kotlinc; a harness generated the exact
  command for every catalog format (35 jobs: 14 video + 10 image +
  11 audio) and ran them with the local FFmpeg on generated samples:
  **34/35 succeeded** and every output sniffed back as its target
  format (`matches=true`), including MP4→AVI.
- The one local failure is AMR: this machine's FFmpeg lacks
  libopencore_amrnb. The full-gpl FFmpegKit package includes
  opencore-amr (per the FFmpegKit package table), so AMR is expected
  to work on device — but that is **not proven here**.
- GIF/ICO initially failed locally due to unquoted filter graphs;
  fixed by quoting `-vf` arguments, then passed.
- MainActivity + ConvertLogic syntax scan clean (only expected
  unresolved Android/Compose references); XML well-formed.

## Not proven — CI/device checklist
Full Gradle build cannot run here; output is source, no APK built.
1. `debug-apk` workflow: unit tests + assembleDebug pass.
2. On phone: MP4→AVI, MP4→GIF, MP4→TS, JPG→BMP/TIFF, WAV→Opus/WMA/AMR;
   each output opens and its real format matches. AMR especially.
3. ASF input (WMV/WMA) kind detection; TGA input via picker.
