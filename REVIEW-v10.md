# FormatForge v10 — cleanup and polish

Version 1.4.0 (versionCode 10), from mosi's uploaded
`FormatForge-main` zip (2026-12-30), request: «اینو تمیز و مرتب و
خوشکل کن».

## Base diff vs v9

The upload was v9 (1.3.0/9) plus three newer things, all kept:
a `LICENSE` file, a tidier `.gitignore` (keystore/OS sections),
and a surrogate-pair-safe filename byte cap in `ConvertLogic.kt`.
It lacked `REVIEW-v7.md`/`REVIEW-v9.md`; nothing else regressed.

## Cleanup

- Past reviews moved from repo root to `docs/reviews/`; root now
  holds only README, DESIGN, LICENSE and build files.
- No dead code, duplicate strings, unused strings, or unused
  dependencies found (checked mechanically); nothing removed
  that was load-bearing. No INTERNET permission (comment only).
- README/DESIGN updated to match the polished UI.

## UI polish (forge identity kept)

- Step headings: the step number is now a filled amber badge
  beside the heading instead of inline text.
- Header mark larger (56dp) with a hairline amber border.
- Pick button full width 52dp, Convert 56dp, both large radius.
- Empty state: one quiet hint line before a file is picked
  (new `no_file_hint` string, en/fa).
- Picked-file card: quiet surface with hairline outline instead
  of the heavier variant fill.
- Status card: amber primary-container for success with matching
  on-color, error container unchanged for failures.
- Chips get vertical spacing when they wrap; page padding and
  section spacing regularized (20dp sides, 16dp rhythm).
- Theme: `outlineVariant` tokens both modes, extra-large shape,
  titleLarge/labelMedium type steps.
- Launcher icon: faceted diamond (light/shadow faces) over the
  anvil bar, same safe zone, vector only.

Every control and conversion path is unchanged; the simple
file-access row stays as mosi asked.

## Verification here

- Pure-logic tests compiled and run with real code + a JUnit
  stub: 24 tests passed (ConvertLogicTest + EngineTest).
- kotlinc parse scan of changed Kotlin (MainActivity, Theme):
  no syntax errors.
- XML: 11 files parse; strings 45 en / 45 fa, no duplicates, no
  locale gaps, no unused keys. YAML workflow and TOML catalog
  parse.
- Full Gradle build still blocked here by distribution-download
  SSL; not claimed. CI/phone is the proof.

## Phone proof still needed

- CI debug-apk green, install, light + dark + fa RTL look.
- Convert one video, one image, one audio; AMR output; fast
  mode remux and hardware paths; permission row behavior.
