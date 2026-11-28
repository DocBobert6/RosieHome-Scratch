# Rosie Home — Wallpaper-Blur Experiment App

> **S0 SPIKE (2026-11-28):** the de-risking spike lives in the `:spike`
> module (`spike/README.md`, package `com.rosie.home.spike`, version
> `0.1.0-s0`) — one APK with all probes P1–P7. The experiment app below
> (`:app`) is unchanged. Build log: `~/workspace/rosie-home/scratch/S0_BUILD_LOG.md`.
> Decision record: `~/workspace/rosie-home/scratch/S0_DECISION_RECORD.md`.

One-day pre-spike for the Rosie Home scratch build (Blocker 1). Settles on
the real Pixel 10a whether the signature Rosie material — one frosted Haze
2.1 glass dock over the wallpaper — can exist at all, and if not, which
fallback v1 ships with.

Full spec: `~/workspace/rosie-home/scratch/WALLPAPER_BLUR_EXPERIMENT.md`
(§1–§10). This repo is the test app only — **no launcher production code,
no S0**. Source is original code written for this experiment; no Lawnchair
code is copied.

## What it is

Single module, single Activity (`com.rosie.home.blurexp`), Kotlin +
Jetpack Compose, `minSdk 31`, `compileSdk 37`, `targetSdk 37`,
Haze **2.1.0** (`haze`, `haze-blur`, `haze-glass`). Debug-signed APK only.

One screen, same layout in every mode: full-screen background, dummy
icons + flip-clock placeholder, Rosie dock capsule bar at the bottom
(68 dp ≈ 1.2× icon height). An on-screen segmented control switches modes
A / B1 / B2 / C1 / C2 / C3 / D / T1 / E — no rebuild or reinstall. A
toggleable log panel (top-left, monospace) shows SDK_INT, RELEASE, build
fingerprint (short form), `isCrossWindowBlurEnabled`, mode, Haze flag,
radius, `WallpaperColors` hex, and the measured dock rect. Every screenshot
must include the log panel legible.

## Modes

| Mode | Background | Dock | What it proves |
|---|---|---|---|
| A | App-drawn W1/W2 image (`hazeSource`) | `hazeGlass`, `GlassStyle.clear`, radii 12/20/28 dp, pearl tint rgb(244,247,250) @ 60%, interaction lighting disabled | Control — Haze works at all; the reference render |
| B1 | Real system wallpaper (`windowShowWallpaper`), no drawn image | Same glass, `HazeFeatureFlags` off (default) | Plan's stated design, flag off. Expected FAIL (provably sharp) |
| B2 | Real system wallpaper | Same glass, flag on | Same, native path eligible. Expected FAIL below 37.2 |
| C1 | Real system wallpaper | Plain translucent capsule, NO Haze; `Window.setBackgroundBlurRadius` 40/80/120 px; no window background drawable | Whole-window system blur, no drawable |
| C2 | Same | Same, full-screen translucent drawable | Whole-window blur, AOSP-recommended shape |
| C3 | Same | Same, dock-shaped drawable (custom `DockShapeDrawable`, fixed dock rect) | Only variant that could confine blur to the dock |
| D | Real system wallpaper | Same glass as B, flag on | SDK 37.2 native backdrop — **only if the D probe says FOUND**; otherwise NOT TESTABLE |
| T1 | App-drawn image (mode A only) | Same glass, tint FIXED pearl / SEED primary / 50-50 MIX | Tint decision (recommendation: FIXED pearl) |
| E | System wallpaper | Plain capsule | Negative controls: E1 `getDrawable()`, E2 `WallpaperColors`, E3 `PixelCopy` scope |

Scroll test: in modes A/T1, drag the background horizontally (or use the
OFF 0 / OFF 0.5 chips) — the image translates up to half a pane; the blur
must track it. **Known limitation, recorded honestly:** in modes B/C/D the
background is the real system wallpaper, which the app cannot translate —
there is no public API for it, and the experiment forbids hidden APIs
(except the single D reflection probe). The log panel says "SCROLL N/A —
system wallpaper" in those modes. Scroll-tracking for B/C/D can only be
judged once a real launcher pager scrolls the system wallpaper.

Negative controls for C (required): Battery Saver ON must turn the blur
off; Developer options → "Allow window-level blurs" OFF must turn it off.
Record both with screenshots. The app shows Battery Saver state in the log
panel (`BATT-SAVE`); the developer option has no public read API — check
it in Settings and note it with the screenshot.

Case D note: no `compileSdk` 37.2 build is attempted. AGP 9.5 documents
API 37.0 as its maximum supported level, so a 37.2 platform build is not
available from this toolchain. The runtime reflection probe
(`RenderNode.setBackdropRenderEffect`) is the evidence instead, per the
plan's own fallback wording.

## Wallpapers

- **W1 — calibration pattern**, generated in-app at 2160×2424 (two panes
  wide): mid-grey field; black/white vertical stripes every 270 px from
  y=700 (step edges — x=540 behind the dock centre at offset 0, x=1080 at
  offset 0.5); saturated colour blocks (red/green/blue/yellow) y=1300–1650;
  4 px checkerboard patches y=2050–2424 straddling the dock's top edge.
- **W2 — real photo**, bundled as `w2_photo.jpg` (2160×2424 crop).

In modes B/C/D, set W1 or W2 as the **actual system wallpaper** with the
in-app "SET AS SYSTEM WP" button (setting is allowed; reading is what is
blocked). W1/W2 chips choose which one the button sets.

### W2 photo credit

"Zagedan Lakes, Mountain cirque, Caucasus Mountains" by Vyacheslav
Argenberg, licensed CC BY 4.0 (https://creativecommons.org/licenses/by/4.0),
via Wikimedia Commons. Cropped to 2160×2424 for this experiment; no other
changes.

## Measuring (pixel analysis, not eyeballing)

`tools/analyze_blur.py` (Pillow + NumPy only):

```
python3 tools/analyze_blur.py <screenshot.png> --out results.csv
```

Per screenshot it reports: step-edge 10–90% width behind the dock, on the
control scanline above the dock (same edge, no glass), and through the
icons zone (case-C discrimination); checkerboard Michelson contrast behind
vs above the dock. Defaults assume a 1080×2424 screenshot and the app's
documented dock geometry (top 2203, bottom 2382, edge x=540) — override
with `--dock-top/--dock-bottom/--edge-x` from the screenshot's log panel
(`DOCK l,t,r,b`) when they differ.

Pass thresholds (plan §3.2, both required): edge width ≥ 8 px **and**
checkerboard contrast ≤ 40% of the same patch outside the dock.

## How to run it on the Pixel 10a

1. Install the debug APK from the CI artifact (`blurexp-debug-apk`).
2. First screen: note the log panel — SDK_INT, RELEASE, fingerprint,
   and the D probe (`FOUND` / `MISSING`). Screenshot it.
3. **Case A first.** Mode A, W1, radius 20 dp, offset 0: wait 2 s, take a
   screenshot (`adb screencap` or the device screenshot function — record
   which). Then OFF 0.5, screenshot again. Repeat at 12 dp and 28 dp.
   Then switch to W2 and repeat (offset 0 and 0.5 at 20 dp). If A fails,
   stop — the Haze setup is broken, not the wallpaper.
4. **Case B.** Tap "SET AS SYSTEM WP" with W1 selected (mode B1). Run B1
   (offset N/A), screenshot. Switch to B2, screenshot. Repeat both with
   W2 as the system wallpaper. Expected: sharp edge, contrast ≥ 85% —
   a clean fail is the answer; do not re-run with different radii.
5. **Case C.** With W1 as system wallpaper: C1, C2, C3, each at 40, 80,
   120 px (9 screenshots). Repeat with W2 at 80 px only. Then the
   negative controls: Battery Saver ON → C2 at 80 px, screenshot (expect
   blur off); Battery Saver OFF → Developer options "Allow window-level
   blurs" OFF → C2 at 80 px, screenshot (expect blur off). Turn both back
   on afterwards.
6. **Case E.** Mode E → "RUN E CHECKS". Screenshot the results. Expected:
   E1 `SecurityException`, E2 colours read, E3 own-window only.
7. **T1.** Mode A, W1: FIXED, SEED, MIX — one screenshot each (same
   radius 20 dp, offset 0). Repeat with W2 if time allows. Robert judges
   the three; recommendation is FIXED pearl unless he picks a seed variant.
8. **Case D.** Only if the log panel says D-PROBE FOUND. Mode D, W1 as
   system wallpaper, offset N/A, screenshot; repeat with W2. If the probe
   says MISSING, write "NOT TESTABLE — device below 37.2" and stop; do
   not emulate it.
9. Send back: every screenshot named
   `<case>-<wallpaper>-<offset>-<radius>.png`, plus the device's SDK_INT /
   RELEASE / build fingerprint (from the first screenshot's log panel).

## Decision table (plan §10)

- A passes, B fails, C fails or whole-window-only, D not testable →
  **GO with the §5 fallback: launcher-drawn wallpaper only.**
- A passes, B fails, C3 passes dock-confined → GO with the fallback;
  C3 is a v2 candidate, not a v1 change.
- A passes, B fails, D passes → GO, tiered (launcher-drawn guaranteed,
  37.2 native tier in S3).
- A passes, B passes → STOP and find what is actually supplying the
  blur; do not silently proceed.
- A fails → **NO-GO.** Fix the Haze setup until A passes.
- D not testable → not a no-go; re-run D alone when the device takes
  the QPR2 OTA.

## Build

```
./gradlew assembleDebug
```

CI (`.github/workflows/ci.yml`): Zulu JDK 21 → Gradle 9.6.0 →
`assembleDebug` → uploads `app-debug.apk` as `blurexp-debug-apk`.
Local Gradle builds are impossible in this sandbox (Java TCP blocked);
CI is the only build route.

## What this app deliberately does NOT do

- No `MANAGE_EXTERNAL_STORAGE`, no live wallpaper, no network.
- No hidden APIs except the single documented D reflection probe.
- The dock's glass never blurs the dummy icons/clock: they are not
  `hazeSource` content, so a B/D pass cannot be faked by in-window
  content (plan §4 warning).
- No launcher code, no Home role, no S0. This is the experiment only.
