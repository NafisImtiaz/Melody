---
description: Melody canonical Turnstile + synchronized feather animation rules, Frame-0 flicker prevention, Light/Dark mode parity, and Landscape layout optimization.
---

# Canonical Animation System Rules (Turnstile + Synchronized Feather) (Permanent)
Whenever creating or modifying **any** screen, dialog, sheet, tab, list, slider, control, or transition in Melody, strictly follow the project's single canonical animation system in `app/src/main/java/com/melody/app/ui/metro/MetroAnimations.kt`. Never invent ad-hoc slide/fade/bounce animations or duplicate animation styles.

## 1. Allowed Animation Types (Single `turnstile` Option)
- `MetroAnimationType` contains exactly 4 entries in order: **`TURNSTILE` (`"turnstile"`, default)**, `CLASSIC` (`"classic"`), `ZOOM` (`"zoom"`), and `FADE` (`"fade"`).
- **Never re-introduce a second Turnstile variant** (e.g. `TURNSTILE_WHOLE_PAGE` / `"turnstile – whole page"`). Keep legacy `"turnstile_whole_page"` / `"TURNSTILE_WHOLE_PAGE"` keys migrating cleanly to `TURNSTILE` in `MetroAnimationType.fromKey(...)` and backup JSON import (`MelodyViewModel.kt`).
- Always respect `LocalMetroAnimationsEnabled.current` and `LocalMetroMotionConfig.current` (use `motionConfig.scaleDuration(...)` / `motionConfig.scaleDelay(...)` and snap immediately to settled `1f` states when disabled).

## 2. Whole-Page 3D Turnstile Hinge (`TurnstileTransition` in `MainActivity.kt`)
- All screen-to-screen navigation flows through the single `TurnstileTransition` host in `MainActivity.kt`. Never stack competing `AnimatedContent` page transitions around full-screen routes.
- **Outer container always performs the full deep whole-page 3D hinge** on `TURNSTILE` (both enter and exit, even when inner rows also feather):
  - Hinge & perspective: `TransformOrigin(-0.1f, 0.5f)`, `TURNSTILE_PAGE_CAMERA_DISTANCE = 8.0f * density`, `clip = false`.
  - **Forward Exit:** `rotationY = -58f * p`, `translationX = -0.18f * w * p`, `alpha = alphaAnim.value`.
  - **Forward Enter:** `rotationY = 74f * (1f - p)`, `translationX = 0.16f * w * (1f - p)`, `scaleX = scaleY = 0.95f + 0.05f * p`, `alpha = alphaAnim.value`.
  - **Back Exit:** `rotationY = 82f * p`, `translationX = 0.12f * w * p`, `scaleX = scaleY = 1f - 0.08f * p`, `alpha = alphaAnim.value`.
  - **Back Enter:** `rotationY = -64f * (1f - p)`, `translationX = -0.18f * w * (1f - p)`, `alpha = alphaAnim.value`.
- **Canonical WP8 pacing & curves (do not drift without explicit user request):**
  - Forward: `240ms` out (`240ms` opaque + `0ms` fade hard-cut) → `55ms` dark gap → `460ms` in (`24ms` enter alpha ramp).
  - Back: `260ms` out (`260ms` opaque + `0ms` fade hard-cut) → `50ms` dark gap → `500ms` in (`24ms` enter alpha ramp).
  - Easing: `TurnstileAccelerateEasing = CubicBezierEasing(0.45f, 0.0f, 0.85f, 0.55f)` on exit; `TurnstileDecelerateEasing = CubicBezierEasing(0.18f, 0.72f, 0.28f, 1.0f)` on enter.
  - Decoupled Bottom App Bar icon drop/rise: `95ms` drop / `140ms` enter delay / `95ms` rise / `48dp` vertical offset.
  - Non-Turnstile styles stay distinct and supported: `CLASSIC` (`220ms`/`440ms` horizontal slide), `ZOOM` (`220ms`/`440ms` centered scale+fade), `FADE` (`200ms`/`320ms` opacity cross-fade, zero AppBar vertical drop).
- Keep the incoming screen pre-composed at `alpha = 0f` during `TurnstilePhase.Exiting` so layout completes before frame 1 of `TurnstilePhase.Entering`.
- **Input blocking during active transitions:** On the `TurnstileTransition` slot `Box`, consume pointer events at `PointerEventPass.Initial` whenever `phase != TurnstilePhase.Idle`, except on the incoming (`!isOutgoing`) slot once `phase == TurnstilePhase.Entering && animProgress.value >= 0.85f && currentTargetState == activeState` (checked inside `awaitPointerEventScope` for zero per-frame recompositions). Taps accepted during that unlocked Enter tail re-lock further input and wait for the remaining Enter tail to finish cleanly before handing off to the next Exit.

## 3. Synchronized Mirrored Row Feather (`Modifier.metroListEntrance`)
- On vertical list/hub/detail screens (`SettingsScreen`, `TrackCollectionScreen`, `LibraryPivotScreen` rows, and any new list/settings/detail screen), wire visible top-level headers and rows sequentially with `Modifier.metroListEntrance(index = ...)`:
  - **Cap:** `MAX_FEATHER_INDEX = 15` (16 items: `0..15`). Always keep `if (!enabled || index > MAX_FEATHER_INDEX) return this` before `composed { ... }`.
  - **Split sections into individual rows:** When adding a new Settings category or detail page, assign sequential indices to the page header (`0`), section headers, and individual controls/rows (`1..15`) instead of wrapping an entire multi-control section inside a single `metroListEntrance`.
  - **Single shared linear clock:** Under `TURNSTILE`, `TurnstileTransition` drives one `enterTimeline` (`0f → 1f`, `LinearEasing`, same `enterMs` duration as `animProgress`) and exposes it via `LocalMetroTurnstileEnterProgress` plus direction via `LocalMetroTurnstileForward`. **Never** create per-row `Animatable`s, `LaunchedEffect`s, or `withFrameNanos {}` + `delay()` stagger loops under `TURNSTILE` — those cause frame drift and the `Exiting`-phase snap-to-`1f` bug.
  - **Mirrored directions (matching enter flow, zero stacked row rotation):**
    - **Forward enter (`isForward = true`):** right → left (`0f` `rotationY`, `+24dp → 0dp` `translationX` + alpha wave).
    - **Back enter (`isForward = false`):** left → right (`0f` `rotationY`, `-24dp → 0dp` `translationX` + alpha wave).
  - **Wave math (strictly inside `Modifier.graphicsLayer { ... }`):**
    - `rowStart = (rowIndex * 0.032f).coerceAtMost(1f - 0.52f)` (`0.48f` max)
    - `rawT = ((t - rowStart) / 0.52f).coerceIn(0f, 1f)`
    - `alpha = (rawT / 0.16f).coerceIn(0f, 1f)` (stays invisible until the row's turn in the wave)
    - `rp = TurnstileDecelerateEasing.transform(rawT)`
    - `TransformOrigin(0f, 0.5f)`, `cameraDistance = 8.0f * density`.
  - **Exit:** Under `TURNSTILE`, row exit feathering is **disabled** (`return@composed this` unless `turnstilePhase == TurnstilePhase.Entering && enterProgress != null`) so the outgoing screen leaves as one solid whole page.
  - **Zero-flicker horizontal pivot/pager headers (Frame-0 rule):**
    - Never attach `Modifier.metroListEntrance(...)` to `MetroPivotHeader` (tabs already own per-tab `graphicsLayer { alpha = ... }`; a second alpha-ramping 3D `saveLayer` flickers during Turnstile entry).
    - Never drive horizontal pivot/tab header alignment with `rememberScrollState()` + `onPlaced` `MutableState` counters (`placedCount`/`layoutVersion`) + `LaunchedEffect { scrollTo(...) }`, because Frame 0 flashes slot `0` before the coroutine jumps to the active tab. Measure slot offsets synchronously inside a custom `Layout` into plain `FloatArray`s and apply `translationX` inside `Modifier.graphicsLayer { clip = false; ... }` within a `clipToBounds()` container.
    - Keep `LocalMetroTurnstileEnterProgress provides null` on `HomePanoramaScreen` so offscreen `HorizontalPager` panes don't double-animate under Home's whole-page swing.

## 4. Cold-Start Launch, Micro-Interactions & Zero-Flicker Controls
- **Home cold-start entrance:** Keep the 2-stage WP8 Panorama entrance driven purely inside `Modifier.graphicsLayer { ... }` (`WP8_ENTRANCE_SCALE_ALPHA_MS = 260`, `WP8_ENTRANCE_GLIDE_MS = 720`, `WP8_ENTRANCE_BAR_DELAY_MS = 120L`, `WP8_ENTRANCE_BAR_MS = 95`, `WP8_ENTRANCE_INITIAL_SCALE = 0.86f`, glide ratios `0.85f` title / `0.55f` foreground / `0.18f` background).
- **Touch tilt:** Use `Modifier.metroTilt(...)` for interactive Metro rows, cards, tiles, and buttons instead of Material ripple or scale-bounce animations.
- **No frame-0 slider/fader thumb jumps:** Never initialize slider/fader track dimensions to `0`/`1` in `mutableIntStateOf` and update via `onSizeChanged` (which causes thumbs to jump/flicker from the edge during Turnstile enter). Compute thumb positions directly from layout `constraints` inside `.layout { ... }` (as in `MetroSlider`) or from known constant `dp` track dimensions (as in vertical EQ faders).
- **GPU-thread reads only:** Read all animated values (`enterProgress()`, `animProgress.value`, `alphaAnim.value`, `pagerState.currentPageOffsetFraction`) strictly inside `Modifier.graphicsLayer { ... }` so transitions cause zero per-frame recompositions or layout invalidations.

## 5. Pre-Finish Animation Self-Check
Before concluding any UI task with new screens, controls, or transitions, verify:
- Uses `TurnstileTransition` / `LocalMetroMotionConfig` / `LocalMetroAnimationsEnabled` (no ad-hoc page transitions or duplicate Turnstile styles).
- New list/settings/detail screens apply sequential `Modifier.metroListEntrance(index = 0..15)` to visible headers and individual rows (never wrapping giant multi-control sections or `MetroPivotHeader`).
- Zero per-row `Animatable`/`LaunchedEffect` stagger loops added under `TURNSTILE`.
- Zero `mutableIntStateOf(0)` + `onSizeChanged` frame-0 jumps on new sliders, faders, or progress thumbs.
- Horizontal pivot/tab headers compute positions synchronously in `Layout` and translate in `graphicsLayer` (no `rememberScrollState` + `LaunchedEffect` jump on Frame 0).
- Exit leaves cleanly as one solid whole page; enter respects mirrored direction (right→left forward, left→right back).

# Light & Dark Mode Parity Rule (Permanent)
Every new or modified screen, dialog, bottom sheet, card, badge, slider, toggle, empty state, and icon **must** work cleanly in **both Light Mode and Dark Mode** (including AMOLED pure black and elevated dark surface modes):
- Always read colors from `LocalMetroColors.current`: `background`, `surface`, `surfaceElevated`, `onBackground`, `onBackgroundMuted`, `onBackgroundDisabled`, `onAccent`, `onScrim`, `accent`, `border`, `appBarBackground`, `miniPlayerSurface`, `miniPlayerProgressTrack`, `miniPlayerHairline`, `ambientGradient`, and `isDark`.
- Never hardcode `Color.Black`, `Color.White`, `Color(0xFF1A1A1A)`, or fixed dark-only alpha hex colors for UI chrome, borders, cards, text, or icons (the sole exceptions are `onScrim` over dark artwork scrims or explicit `colors.isDark` branches).
- Ensure contrast and accent legibility in both themes (check text on `colors.accent` uses `colors.onAccent`, disabled controls use `colors.onBackgroundDisabled` / `colors.surfaceElevated`, and subtle tints/overlays branch on `colors.isDark` when needed).
- Verify system bar appearance (`enableEdgeToEdge` / `SystemBarStyle`) and splash/window backgrounds (`values/` Light `#FFFFFF` vs `values-night/` Dark `#000000`) remain matched when touching top-level chrome or theme code.

# Landscape / Horizontal View Optimization Rule (Permanent)
Melody treats **landscape (horizontal) orientation as a first-class layout**, optimized just as thoughtfully as portrait (vertical). Whenever adding or modifying any screen, dialog, sheet, or component:
- Check orientation using the shared `rememberIsCompactLandscape()` helper (`app/src/main/java/com/melody/app/ui/metro/MetroComponents.kt` — `screenWidthDp > screenHeightDp && screenHeightDp < 520`).
- **Use horizontal space intentionally:** Don't just stretch portrait stacks vertically where content gets clipped or requires excessive scrolling. Prefer balanced 2-column/side-by-side layouts (e.g. artwork + info/controls, compact grids with more columns, tighter vertical spacing, smaller hero/header typography tokens from `MetroTypography` such as `headlineMedium`/`headlineLarge` instead of tall portrait headers).
- **Respect chrome & safe areas:** Coordinate with `MainActivity.kt`'s `useVerticalAppBar` rail (`isCompactLandscape && hasAppBar`), `MetroLandscapeTopHeader` for pivot/tab screens, and proper `statusBarsPadding()` / `navigationBarsPadding()` / `displayCutout` clearance so no text, tab, button, or mini-player overlaps or gets cut off on short screens.
- **Scrollability & reachability:** Ensure dialogs, sheets, and form/settings screens scroll cleanly (`verticalScroll` / `LazyColumn` / `LazyVerticalGrid`) with compact top/bottom padding and bottom bar clearance so every control remains reachable in landscape.
- **Keep animations identical in landscape:** Whole-page Turnstile hinge, mirrored row feather (`0..15`), and `MetroSlider` frame-0 placement must work cleanly across both portrait and landscape widths without clipping or edge gaps.
