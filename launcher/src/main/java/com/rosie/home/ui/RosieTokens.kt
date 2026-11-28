package com.rosie.home.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * S3 Rosie tokens (PROPOSED values from S0_DECISION_RECORD.md P7 —
 * nothing here is presented as locked by Robert).
 *
 * Dock bar height = icon + 2×6dp = 68dp (~1.21× icon; 2.2 device-proven
 * 180px). Arc: ONE true circle, radius 240dp (S4.2 — the plan's number;
 * the old ARC_SAGITTA_DP = 16dp token is deleted because a 240dp radius
 * and a 16dp sagitta cannot both describe the same curve over a ~400dp
 * chord). The sagitta is DERIVED from the radius and the actual chord
 * (see ui/RosieMaterial.kt arcSagittaDp): ~116dp over the full-width
 * 411dp dock chord, ~98dp over the 387dp Pocket chord — so the dock is
 * 68 + ~116dp tall and the Pocket 68 + ~98dp. Robert has NOT picked a
 * curvature number himself; 240dp is the plan's written token and this
 * is his eye-check (S4.2 build log). Accent #1b83c4 is for
 * glyphs/highlights only — NEVER the Phone pill fill (D-S30).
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
    val ARC_RADIUS_DP = 240.dp
    // No ARC_SAGITTA_DP token: the sagitta is derived from ARC_RADIUS_DP
    // and the actual chord width (RosieMaterial.arcSagittaDp). A fixed
    // sagitta token disagreed with the radius (16dp vs ~116dp) and the
    // drawn curve followed the token, not the radius (S4.1 audit §3.3).
    val ACCENT = Color(0xFF1B83C4)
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

    /** Phone pill (S4.2): no separate fill any more — the pill is white
     *  handset + white "Phone" drawn directly on the dock glass, with no
     *  lighter capsule of its own (S4.1 audit §3.3). These tokens are
     *  deleted with the capsule; the dock material IS the pill material. */

    val SLOT_LABEL = Color(0xFF16324A)
    val PAGE_BEHIND = Color(0xFF0A0A0B)

    /** S4 flip clock: digit size 64sp (S4.2 — Robert's eye: 56sp read too
     *  short; no number was locked in the plan, 64sp is the builder's
     *  pick for his eye-check), tile radius 24dp. */
    const val FLIP_CLOCK_DIGIT_SP = 64
    val CLOCK_TILE_RADIUS_DP = 24.dp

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
