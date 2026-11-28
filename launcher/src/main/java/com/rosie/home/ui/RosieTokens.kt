package com.rosie.home.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * S3 Rosie tokens (PROPOSED values from S0_DECISION_RECORD.md P7 —
 * nothing here is presented as locked by Robert).
 *
 * Dock bar height = icon + 2×6dp = 68dp (~1.21× icon; 2.2 device-proven
 * 180px). Arc: ONE true circle, radius 880dp (S4.3 — Robert's option A).
 * RADIUS AND SAGITTA ARE DIFFERENT THINGS: the radius is the circle the
 * arc is cut from, the sagitta is how far that circle rises over the
 * dock's chord — and the sagitta is DERIVED from the radius and the
 * actual chord (see ui/RosieMaterial.kt arcSagittaDp), never tokenised
 * on its own. 880dp gives ~24dp of rise over the full-width 411dp dock
 * chord (the lab mock's 24px, inside the 2011 photos' shallow band),
 * so the dock is 68 + ~24 = ~92dp tall at the centre, ~10% of the
 * 923dp screen, and holds the full 68dp bar at the edges — a BAR with
 * a shallow arc on its top edge only, NOT a lens, NOT a capsule, NOT
 * thin pointed tips. The Pocket's 411dp chord (full-width, S4.5 — the
 * 12dp inset is gone) gives the same ~24.33dp of rise, so the Pocket
 * is ~92dp tall at its layout height. The S4.2 token (240dp as a circle
 * radius) was the bug: it gave 116dp of rise and a 188dp-tall dome
 * (S4_2_DOCK_MEASUREMENT.md). Accent #1b83c4 is for glyphs/highlights
 * only — NEVER the Phone pill fill (D-S30).
 *
 * S3 MATERIAL (real Haze glass — see ui/RosieMaterial.kt for the
 * token -> GlassStyle mapping, tiers and signals): the dock, Pocket,
 * drawer sheet and Phone pill wear GlassStyle.clear over the
 * launcher-drawn wallpaper. FALLBACK_FILL below is the Tier-3
 * near-opaque fill — a DEGRADATION fallback only (blur off /
 * transparency reduced), never presented as the material.
 */
object RosieTokens {
    val ICON_DP = 56.dp
    const val DOCK_PAD_DP = 6
    val DOCK_HEIGHT_DP = (56 + 2 * DOCK_PAD_DP).dp // 68dp
    val ARC_RADIUS_DP = 880.dp
    // No ARC_SAGITTA_DP token: the sagitta is derived from ARC_RADIUS_DP
    // and the actual chord width (RosieMaterial.arcSagittaDp). A fixed
    // sagitta token disagreed with the radius (16dp vs ~116dp) and the
    // drawn curve followed the token, not the radius (S4.1 audit §3.3).
    // And a radius token must never be read as a sagitta: 240dp AS A
    // RADIUS gave 116dp of rise (S4.2). 880dp as a radius gives ~24dp
    // of rise over the 411dp dock chord (S4.3, option A).
    val ACCENT = Color(0xFF1B83C4)
    /** S4.5 indicator: PEARL darkened ~10% (light) / FLINT lightened (dark).
     * The arc line + current-pane dot wear these, never ACCENT. */
    val INDICATOR_LIGHT = Color(0xFFDCDEE1)
    val INDICATOR_DARK = Color(0xFF242424)
    val PEARL = Color(0xFFF4F7FA)

    /** Dark Rosie (Flint, D-S9): dead neutral rgb(22,22,22). Blacks allowed in dark only. */
    val FLINT = Color(0xFF161616)

    /** Wallpaper choices: 0 = W1 calibration, 1 = W2 photo (default), 2 = W3 pearl gradient. */
    const val WALLPAPER_W1 = 0
    const val WALLPAPER_W2 = 1
    const val WALLPAPER_W3 = 2

    /**
     * Tier 3 fallback fill: near-opaque pearl. Used ONLY when the
     * material tier resolves to OPAQUE (blur off / transparency
     * reduced) — a degradation, NOT the Rosie material.
     */
    val FALLBACK_FILL = Color(0xFFF4F7FA).copy(alpha = 0.97f)

    /** Tier 3 fallback fill, dark: near-opaque Flint. */
    val FALLBACK_FILL_DARK = Color(0xFF161616).copy(alpha = 0.97f)

    /** Phone pill (S4.4): the subtle frost pill is back (mock
     *  .dock .centre / D-S30) — same dock material, slightly more
     *  blur, thin white border. Its style lives in
     *  ui/RosieMaterial.kt rosiePhonePillStyle (blur 24dp light /
     *  22dp dark, tint alpha 0.72 / 0.88) — NEVER a blue fill. The S4.2
     *  removal ("no separate capsule") was the wrong read of the mock. */

    val SLOT_LABEL = Color(0xFF16324A)
    val PAGE_BEHIND = Color(0xFF0A0A0B)

    /** S4 flip clock: digit size 64sp (S4.2 — Robert's eye: 56sp read too
     *  short; no number was locked in the plan, 64sp is the builder's
     *  pick for his eye-check), tile radius 24dp. */
    const val FLIP_CLOCK_DIGIT_SP = 64
    val CLOCK_TILE_RADIUS_DP = 24.dp

    /** S4.6 hero width (audit issue 1): the hero tile is a FIXED 347dp
     *  wide, centred in the page — the width it had in S4.1–S4.4
     *  (measured 345.5dp on the S4.1 frame). The S4.5 pager
     *  contentPadding (40dp each side) narrowed the page to 331dp and
     *  the fillMaxWidth hero shrank to 265.6dp with it, wrapping the
     *  weather lines and the "PM". 347dp overflows the 331dp page by
     *  8dp per side into the 40dp peek zones — harmless, it is a
     *  floating tile over wallpaper. S46LogicTest pins the number and
     *  the overflow; S46WiredTest pins the laid-out width. */
    val HERO_WIDTH_DP = 347.dp

    /** S4 flip animation: 180 ms total (90 ms away + swap + 90 ms back). */
    const val FLIP_ANIMATION_MS = 180

    /** S4 ring Easter egg (D-S12): 650 ms hold on the flip clock. */
    const val RING_HOLD_MS = 650L

    /** 7 panes, centre pane (index 3) is Home. Pager is 7×201 virtual pages. */
    const val PANE_COUNT = 7
    const val HOME_PANE = 3
    const val PAGER_REPEATS = 201
    const val PAGER_HOME_PAGE = HOME_PANE + (PAGER_REPEATS / 2) * PANE_COUNT // 703

    /** Workspace grid: 4 columns × 4 rows = 16 cells per pane. */
    const val GRID_COLS = 4
    const val GRID_ROWS = 4
    const val CELLS_PER_PANE = GRID_COLS * GRID_ROWS // 16

    /** Starter set lives on the centre pane's bottom row (cells 12–15). */
    const val STARTER_FIRST_CELL = 12
}
