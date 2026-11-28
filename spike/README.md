# Rosie Home — S0 De-Risking Spike (SPIKE, not production code)

**Version:** `0.1.0-s0` · **Package:** `com.rosie.home.spike` · **Module:** `:spike`
**Repo:** DocBobert6/RosieHome-Scratch, branch `main`. **Stack (pinned):** AGP 9.5.0,
Gradle 9.6.0, Kotlin 2.4.21 (AGP built-in — NEVER apply `org.jetbrains.kotlin.android`),
Compose 1.12.1, androidx material3 1.5.0, Haze 2.1.0. minSdk 31, targetSdk 37, compileSdk 37.

Do NOT build S1 production code from this module. It exists to earn (or refuse)
the right to build: every probe has a numeric threshold in
`../scratch/S0_DECISION_RECORD.md`, and device results stay UNPROVEN until
Robert runs this APK on his Pixel 10a and returns screenshots.

## What is in the APK

One APK, all probes, on-screen probe selector + log panel (mode, SDK, results)
on every screen. Full log also in logcat under tag `RosieSpike`.

| Probe | What it does |
|---|---|
| P1 Dock + drag | Compose dock as a self-measuring custom `Layout` (flush-bottom arc band, radius 240dp / sagitta 16dp, bar = icon 56dp + 2×6dp = 68dp; All Apps left / Phone pill centre in dock material, never blue / Pocket right). Pocket sibling ABOVE the dock, empty by default, "Drag apps here", workspace shrinks while open. Own DragEngine with explicit logged target registry; long-press + movement claims the pointer, pager/drawer scroll locked out during drag; resolution pocket > workspace cell > dock; one log line per registration/drop. Drawer→pocket and workspace→pocket are SEPARATE probes (5 attempts each, counters on screen). Drop on an occupied cell is rejected with visible feedback + bounce-back, never stacked. Pocket stays OPEN during a drag (no drag callback ever closes it). |
| P2 Carousel + Leap | HorizontalPager, 7 panes, centre = Home, last wraps to first; 3D tilt via `graphicsLayer` (`rotationY`, `cameraDistance = 12 × density`, `TransformOrigin(0.5, 0.5)`). Arc-line indicator FLUSH with the top of the dock, same curve, hidden while Pocket is open. Leap zooms out to 7 placeholder thumbnails (opaque content over Rosie scrim). AUTO-WRAP ×10 button: 10 boundary crossings with the indicator checked each time. |
| P3 Haze + D | One Haze surface over the LAUNCHER-DRAWN wallpaper (fallback adopted from the blur experiment: system wallpaper NEVER read for blur). Wallpaper registered with `hazeSource`, translated with the pager offset. OFFSET 0 / 0.5 buttons set a deterministic pager offset for screenshots; measure with `tools/analyze_blur.py` (same thresholds as the experiment: dock edge ≥8px, checker ≤40%). D probe: runtime reflection for `RenderNode.setBackdropRenderEffect`, logged FOUND/MISSING at startup; if FOUND, D MODE shows a frame over the system wallpaper (`FLAG_SHOW_WALLPAPER` + platform-backdrop flag) — tiered enhancement only, v1 never depends on it. |
| P4 Widget host | One real system widget via AndroidView + AppWidgetHostView (allocate → `bindAppWidgetIdIfAllowed()` → system bind UI), resize, rotationY, restore after process death (widget id in SharedPreferences; kill the app and relaunch — a `WIDGET RESTORED` line is the pass), collection-widget scroll verdict buttons (manual, never faked). |
| P5 System | Work-profile check (honest N/A if none), Home-role prompt via RoleManager, cold Home-press timing (onCreate → first frame, ≤3s), 120 Hz frame timing during pager swipe (Choreographer p95, ≤12ms), backup→restore round-trip in-app (seed, back up, restore, verify no duplication / empty dock). |
| P6 2.3 mechanism | Named mechanism (M2 shadowed-resource / wrong-copy visual layer — the proven F2 pattern) with evidence, alternatives, and the discriminating test (apktool-decode APK #10's dock drawable + confirm installed versionCode + one spike frame). |
| P7 Tokens | Haze token→style mapping + S0 token table (PROPOSED values only, dp + alpha with gradient stops, lab→dp conversion per token), in-app and in `S0_DECISION_RECORD.md`. Resolves the §3.2 mismatches (GlassStyle.clear + dimming layer, highlights must not chase the finger, fixed pearl tint). |

## How to run it (device)

See `../scratch/S0_BUILD_LOG.md` for the full device-run instructions and
screenshot naming scheme. Short version: install, tap each probe, follow the
on-screen banner, screenshot with the log panel visible, name files
`<probe>-<what>-<n>.png`.

## What the spike deliberately does NOT do

No Room, no Hilt, no launcher model, no production architecture — state lives
in `remember{}` + the `SpikeState` singleton. No `:app` (experiment) code was
modified except shared build plumbing (see `S0_BUILD_LOG.md`): `settings.gradle.kts`
(now includes `:spike`) and `.github/workflows/ci.yml` (now builds `:spike` too
and uploads the `spike-debug-apk` artifact).

## Credits / sources

- Wallpaper-blur experiment: `WALLPAPER_BLUR_EXPERIMENT.md`, `EXP_DEVICE_ANALYSIS.md`,
  `EXP_BUILD_LOG.md` (same stack pins, same Haze style starting point, same
  W1 calibration geometry so `tools/analyze_blur.py` measures P3 frames).
- W2 "photo" wallpaper is drawn in-app (gradient sky/hills/sun) — no bundled
  photo asset; the spike wallpaper is still Rosie-drawn, per the fallback.
