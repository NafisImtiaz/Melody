# Melody Project Rules

## Home Panorama Title Parallax Invariant (Permanent)
- The top `"melody"` title in `MetroPanoramaScaffold` (`app/src/main/java/com/melody/app/ui/metro/MetroComponents.kt`) must move **slowly** horizontally across the Home Panorama tabs (`WP8_PARALLAX_TITLE_SWIPE_RATIO` must remain slow, at most `0.15f`).
- On the last Home Panorama tab (`recently added`, `page = pageCount - 1`), **at least the last 2.5 characters** of `"melody"` (`PANORAMA_TITLE_MIN_VISIBLE_CHARS = 2.5f`, floored at `PANORAMA_TITLE_MIN_VISIBLE_FRACTION = 0.45f` of the measured title width) must remain visible inside the viewport.
- This visibility guarantee must hold across **all** screen widths, font scales, overscroll states, and `MetroParallaxStrength` presets (`NORMAL`, `STRONG`, `STRONGER`).
- Never compute the Home Panorama title's `translationX` purely from an unbounded `pageStride * ratio * parallaxMultiplier` product; always route it through `computePanoramaTitleSwipeOffsetPx(...)` and keep its regression test in `MetroPivotMathTest.kt` passing.

## Smooth List Scrolling & No Stretch Overscroll Invariant (Permanent)
- Always keep `LocalOverscrollConfiguration provides null` in `MetroTheme` (`app/src/main/java/com/melody/app/ui/metro/MetroTheme.kt`). Never re-enable Android 12+'s default `StretchOverscrollEffect`, which stretches lists on fast fling impact and causes a visible jump/snap-back after a delay at the top and bottom edges.
- Never write to Compose `MutableState` inside `onSizeChanged` or touch-down `pointerInput` on scrollable list rows (use plain non-state holders such as `IntArray` / `FloatArray` instead), and never structurally add/remove `Modifier.graphicsLayer` on press-tilt state changes (`Modifier.metroTilt`).
- Keep `Modifier.metroListEntrance` (`app/src/main/java/com/melody/app/ui/metro/MetroAnimations.kt`) short-circuited before `composed { ... }` when `!enabled || index > 8`, skip entrance animations when `TurnstilePhase.Idle` on initial composition, and read animation progress only inside `graphicsLayer` so fast scrolling up or down never replays delayed animations or triggers per-frame row recomposition.
