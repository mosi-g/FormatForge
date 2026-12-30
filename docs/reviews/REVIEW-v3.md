# FormatForge v3 (1.1.1) — FFmpegKitConfig error fix

## Symptom
On mosi's phone, converting a 1638.4 MB MKV to AVI failed immediately with
only `com.arthenica.ffmpegkit.FFmpegKitConfig` shown.

## Root cause
`FFmpegKitConfig` needs the `smart-exception` jars at runtime
(`com.arthenica:smart-exception-common:0.2.1` and
`com.arthenica:smart-exception-java:0.2.1`). The maintained fork's POM does
not reliably pull them in, so the first FFmpeg call died with
`NoClassDefFoundError` naming `FFmpegKitConfig`, and the UI showed only
`e.message`, which for that error is just the class name. R8 was not the
cause (minify was off), but keep rules were missing for the future.

## Fixes
- Both smart-exception dependencies declared explicitly (pinned 0.2.1).
- `app/proguard-rules.pro`: keep `com.arthenica.ffmpegkit.**` and
  `com.arthenica.smartexception.**`; wired into the release build type so
  enabling minification later cannot strip/rename them.
- Error status now shows exception type + message + cause, so a screenshot
  is enough to diagnose next time.
- Files over 1 GB show a warning that on-device conversion takes a while
  and needs free space (the input is copied to cache first).
- Version bumped to 1.1.1 (3).

## Verification here
Kotlin syntax check on the changed file (only expected unresolved-import
cascade without the Android classpath); XML untouched. Full build is not
possible in this environment.

## Phone test
1. Install the new debug APK, pick the same MKV, convert to AVI.
2. Conversion should start (progress moves) instead of the class error.
3. If it still fails, the error line now shows the exception type and
   cause; screenshot that.
4. Also try a small file first to confirm the pipeline end to end, and
   check free storage: a 1.6 GB input needs roughly input + output space
   in cache/Downloads.

## Theme pass (mosi: «تمش هم یه دستی بکش»)
- Explicit dark/light color schemes with high-contrast text on background
  and surface (the screenshot showed low-contrast text on dark).
- Screen sits on a themed Surface; picked-file info and status messages
  are in Cards; section titles are semibold titleMedium; selected chips
  use the secondary-container colors so the chosen format/quality is
  obvious in both themes. Layout stays a single light scrolling column.
