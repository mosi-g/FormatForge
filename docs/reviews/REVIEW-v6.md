# FormatForge v6 (1.1.4) — simple file-access row

mosi said the all-files access card did not need to be big — other apps
just say it simply. Done:

- The large card with the long fa/en explanation is gone.
- In its place: one simple row, "دسترسی به فایل‌ها / File access",
  with a small "دادن دسترسی / Grant" button, and one short line under
  it only while access is off: "برای خواندن فایل از هر پوشه‌ای /
  To read files from any folder".
- When access is on, the row just reads "دسترسی به فایل‌ها فعال است ✅
  / File access is on" and the button and hint disappear.
- Permission behavior unchanged: `MANAGE_EXTERNAL_STORAGE` request via
  system settings, SAF picker fallback when not granted, direct-path
  reading for large files. The Google Play restriction note moved out
  of the UI; it remains in the README/report.
- Version bumped to 1.1.4 (6).

Checks here: XML files valid; kotlinc on MainActivity shows only the
expected unresolved-import cascade without the Android classpath, no
syntax errors. Full build still only proven in CI; on the phone, check
the row looks simple and the Grant button still opens system settings.
