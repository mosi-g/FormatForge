# FormatForge v5 (1.1.3) — All-files access

mosi: «فقط مسیر فایده نداره، باید به کل حافظه دسترسی داشته باشه، فایل
انتخابی ممکنه هر جایی باشه» — the picked file may live anywhere, so the
app needs access to the whole storage, not just a fixed save path.

## What changed
- Manifest: `MANAGE_EXTERNAL_STORAGE` added (plus
  `requestLegacyExternalStorage` for old Android). No INTERNET.
- UI: an "All-files access" card explains in fa/en why it is needed
  (file may be anywhere; read directly without an extra copy) and, on
  Android 11+, a button opens the system settings screen
  (`ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION`, falling back to the
  general all-files screen). Status refreshes on resume, so returning
  from Settings shows it on.
- Honest note in UI and here: Google Play restricts
  `MANAGE_EXTERNAL_STORAGE`; this suits direct/GitHub distribution.
- SAF fallback: Pick file is never blocked by permissions. Without
  all-files access the system picker still opens any file the user
  chooses, and conversion streams it through cache.
- No extra copy / no memory blow-up:
  - Input: the real path is resolved when possible (external-storage
    document id incl. SD card, MediaStore DATA column, file:// Uri)
    and FFmpeg reads the original in place. Otherwise the SAF copy is
    streamed with a 1 MB buffer; the file is never loaded into memory.
    The cache copy is deleted after conversion.
  - Output: with all-files access FFmpeg writes directly into
    Pictures/Movies/Music `/FormatForge` (temp name, renamed after the
    content verification, unique name if it exists, media scan
    broadcast). Without it, cache + MediaStore with the per-kind
    relative path from v4, so the Download-directory error cannot recur.

## Verification
Manifest XML valid. kotlinc syntax scan on MainActivity: no syntax
errors (unresolved-import cascade only, no Android classpath here).
Full build only in GitHub CI. On phone: grant all-files access from the
new card, convert a large file from an arbitrary folder (e.g. Download
or SD card) and check no long copy step; revoke it and confirm picking
and converting still works via SAF; check output lands in
Pictures/Movies/Music `/FormatForge`.
