---
description: Melody Windows Phone 8 / Metro typography, font weights, sizing tokens, casing grammar, and text opacity hierarchy.
---

# Typography & Font System Rules (Windows Phone 8 / Metro) (Permanent)
Apply these rules whenever creating or editing any Compose UI screen, component, dialog, or setting in Melody.

## 1. Typeface & Weights (`MetroFontFamily` — Selawik)
- **Always use `MetroFontFamily`** (via `MaterialTheme.typography.*` or shared `Metro*Style` tokens in `MetroTheme.kt`). Never use `FontFamily.Default`, `FontFamily.SansSerif`, `FontFamily.Monospace`, or XML font overrides.
- **Keep `PlatformTextStyle(includeFontPadding = false)`** on every custom `TextStyle`.
- **Weight discipline (authentic WP8 hierarchy):**
  - `FontWeight.Light` (`300`): Panorama hero title (`displayLarge`, `78.sp`), expanded app bar / drawer items (`titleLarge`, `20.sp`), and lyrics (`MetroLyricsSyncedStyle` / `MetroLyricsStaticStyle`) only.
  - `MetroSemiLight` (`FontWeight(350)`): All other large display/header roles—`displayMedium` (`38.sp`), `headlineLarge` (`32.sp`), `headlineMedium` (`26.sp`), `headlineSmall` (`22.sp`), and `MetroPivotTabStyle` (`56.sp`).
  - `FontWeight.Normal` (`400`): List titles (`titleMedium`, `16.sp`), settings row titles (`MetroSettingTitleStyle`, `18.sp`), body (`bodyLarge`, `14.sp`), metadata (`bodyMedium`, `13.sp`), captions (`bodySmall`, `12.sp`), and app bar icon hints (`labelSmall`, `11.sp`).
  - `FontWeight.SemiBold` (`600`): Structural anchors only—eyebrows (`MetroEyebrowStyle`), mini-player title (`titleSmall`), buttons/tiles (`labelLarge`), codec/status badges (`labelMedium`), and accented/highlighted metadata.
- **Forbidden weights:**
  - **Never use `FontWeight.Bold`** in UI screens, eyebrows, buttons, or inline badges (use `FontWeight.SemiBold` instead).
  - **Never use `FontWeight.ExtraLight` or `FontWeight.Thin`** (not mapped in `MetroFontFamily`).
  - **Never use `FontWeight.Medium`** (aliases to `Regular` and adds no visual distinction).

## 2. Role & Size Tokens (No Ad-Hoc `.sp` Overrides)
Use the theme tokens directly instead of calling `.copy(fontSize = ...)` or inventing local styles:

| UI Role | Required Style | Size / Line Height | Weight |
| --- | --- | --- | --- |
| Panorama App Title | `MaterialTheme.typography.displayLarge` | `78.sp / 82.sp` (`-2.0.sp` tracking) | `Light` |
| Pivot Tab Headers | `MetroPivotTabStyle` | `56.sp / 60.sp` (`-1.0.sp` tracking) | `MetroSemiLight` |
| Panorama Section Headers | `MaterialTheme.typography.displayMedium` | `38.sp / 42.sp` | `MetroSemiLight` |
| Sub-Screen Page Titles | `MaterialTheme.typography.headlineLarge` | `32.sp / 36.sp` | `MetroSemiLight` |
| Primary Hub List Items | `MaterialTheme.typography.headlineMedium` | `26.sp / 32.sp` | `MetroSemiLight` |
| Track Title / Context Menu | `MaterialTheme.typography.headlineSmall` | `22.sp / 28.sp` | `MetroSemiLight` |
| App Bar Drawer / Hex Readout | `MaterialTheme.typography.titleLarge` | `20.sp / 26.sp` | `Light` |
| Settings Row Title | `MetroSettingTitleStyle` | `18.sp / 24.sp` | `Normal` |
| Standard List Item Title | `MaterialTheme.typography.titleMedium` | `16.sp / 21.sp` | `Normal` |
| Mini-Player Title | `MaterialTheme.typography.titleSmall` | `14.sp / 18.sp` | `SemiBold` |
| Body Copy / Dialog Buttons | `MaterialTheme.typography.bodyLarge` | `14.sp / 20.sp` | `Normal` |
| Subtitles / Secondary Metadata | `MaterialTheme.typography.bodyMedium` | `13.sp / 18.sp` | `Normal` |
| Compact Captions / Timestamps | `MaterialTheme.typography.bodySmall` | `12.sp / 16.sp` | `Normal` |
| Outlined Action / CTA Buttons | `MaterialTheme.typography.labelLarge` | `12.sp / 15.sp` (`0.8.sp`) | `SemiBold` |
| Screen & Section Eyebrows | `MetroEyebrowStyle` | `11.sp / 14.sp` (`1.2.sp`) | `SemiBold` |
| Codec / Status Badges | `MaterialTheme.typography.labelMedium` | `11.sp / 14.sp` (`0.8.sp`) | `SemiBold` |
| App Bar Hints / Scale Ticks | `MaterialTheme.typography.labelSmall` | `11.sp / 14.sp` (`0.2.sp`) | `Normal` |
| Synced / Static Lyrics | `MetroLyricsSyncedStyle` / `MetroLyricsStaticStyle` | `24.sp / 32.sp` & `22.sp / 30.sp` | `Light` |

- **Hard legibility floor:** Never use any `fontSize` smaller than `11.sp` (no `9.sp` or `10.sp` labels).
- **No duplicate screen-local styles:** If a new recurring typographic role is genuinely needed across screens, define it once in `MetroTheme.kt` and import it.

## 3. Casing Grammar
- **ALL CAPS:** Screen eyebrows (`MELODY`, `SETTINGS`, `PLAYLISTS`, `FOLDERS`, `ACCENTS`, `COLOR`), section eyebrows (`10-BAND GRAPHIC FADERS`, `PRESETS`, `REPLAYGAIN`, `GAIN & DYNAMICS`), and codec/status badges (`FLAC`, `DSD`, `COMING SOON`). Always paired with `MetroEyebrowStyle` or `labelMedium` / `labelLarge`.
- **all lowercase:** Panorama titles (`melody`), Panorama watermarks, Panorama section headers (`now playing`, `collection`), Pivot tabs (`albums`, `artists`, `tracks`), sub-screen page titles (`settings`, `equalizer`), settings labels/values (`follow system`, `light`, `cyan`, `viva magenta`), accent tile names, app bar hints/menu items, and dialog secondary actions (`later`, `cancel`).
- **Original / Sentence case:** User music metadata (track titles, artists, albums, playlists, folders), prose descriptions, and status explanations. Never force Title Case onto Metro settings enums or accent names. (Preserve exact PascalCase `TrueSource` per the TrueSource Branding Invariant.)

## 4. Text Opacity & Color Hierarchy
Use the 3-tier `LocalMetroColors.current` text ramp—do not invent ad-hoc `.copy(alpha = ...)` values on text:
1. **Primary (`100%`):** `colors.onBackground` — Active headers, primary titles, body copy.
2. **Secondary (`65%`):** `colors.onBackgroundMuted` — Subtitles, metadata, timestamps, section descriptions, non-accented eyebrows.
3. **Disabled / Inactive (`40%` dark / `30%` light):** `colors.onBackgroundDisabled` — Disabled controls, inactive synced lyrics, unavailable options, dimmed/inactive tab states.
4. **Accent / Inverted:** `colors.accent` for active highlights, selected states, and primary section eyebrows; `colors.onAccent` for text on solid accent surfaces.

## 5. Self-Check Before Finishing Any UI Edit
Before concluding a task, verify:
- Zero new `FontWeight.Bold`, `FontWeight.ExtraLight`, or `FontWeight.Medium` usages.
- Zero new hardcoded `fontSize = X.sp` overrides (especially `< 11.sp`).
- All eyebrows use `MetroEyebrowStyle` with `.uppercase()` text.
- All new enum labels, settings values, and display headers follow the casing grammar above.
- Inactive/disabled text uses `colors.onBackgroundDisabled` instead of inline alpha overrides.
