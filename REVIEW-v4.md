# FormatForge v4 (1.1.2) — MediaStore save fix + file permissions

## Bug
WebP -> JPG failed with:
`IllegalArgumentException: Primary directory Download not allowed for
content://media/external/images/media; allowed directories are [DCIM, Pictures]`
Cause: output was inserted into the Images collection but with
`RELATIVE_PATH = Download/FormatForge`, which that collection rejects.

## Fix
Save path now matches the collection per output kind (API 29+):
- Image -> Images collection, `Pictures/FormatForge`
- Video -> Video collection, `Movies/FormatForge`
- Audio -> Audio collection, `Music/FormatForge`

## File permissions (requested by mosi)
- Manifest: `WRITE_EXTERNAL_STORAGE` (maxSdk 28), `READ_EXTERNAL_STORAGE`
  (maxSdk 32), `READ_MEDIA_IMAGES/VIDEO/AUDIO` (API 33+). No INTERNET.
- Runtime: tapping Pick file first checks and requests the permissions for
  the device's Android version; if denied, a clear fa/en message explains
  and points to Settings. Note: on API 29+ MediaStore saving of own files
  needs no permission, but media read access is still requested as asked.

## Verification
Manifest XML valid. kotlinc syntax check on MainActivity (no syntax errors;
unresolved-import cascade only without Android classpath). Full build only
in GitHub CI. On phone: convert WebP->JPG again (should save to
Pictures/FormatForge), a video (Movies/FormatForge) and audio
(Music/FormatForge), and check the permission prompt on first Pick.
