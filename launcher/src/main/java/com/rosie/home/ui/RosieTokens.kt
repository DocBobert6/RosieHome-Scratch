package com.rosie.home.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * S2 Rosie tokens (PROPOSED values from S0_DECISION_RECORD.md P7 —
 * nothing here is presented as locked by Robert).
 *
 * Dock bar height = icon + 2×6dp = 68dp (~1.21× icon; 2.2 device-proven
 * 180px). Arc radius 240dp / sagitta 16dp, SHARED by the dock's arched
 * top edge and the arc-line page indicator (D-S29). Accent #1b83c4 is
 * for glyphs/highlights only — NEVER the Phone pill fill (D-S30).
 *
 * S2 MATERIAL NOTE (say plainly): the dock and Pocket wear a PLAIN
 * near-opaque fallback fill (Tier 3) in S2. Real Haze material is S3.
 * The fallback below is NOT presented as the Rosie material.
 */
object RosieTokens {
    val ICON_DP = 56.dp
    const val DOCK_PAD_DP = 6
    val DOCK_HEIGHT_DP = (56 + 2 * DOCK_PAD_DP).dp // 68dp
    val ARC_RADIUS_DP = 240.dp
    val ARC_SAGITTA_DP = 16.dp
    val ACCENT = Color(0xFF1B83C4)
    val PEARL = Color(0xFFF4F7FA)

    /**
     * Tier 3 fallback fill (S2 only): near-opaque pearl. The dock and
     * Pocket are readable over anything, but there is NO blur, NO rim
     * refraction and NO specular here — that is S3's work.
     */
    val FALLBACK_FILL = Color(0xFFF4F7FA).copy(alpha = 0.97f)

    /** Phone pill fill: dock material, slightly deeper pearl — never blue (D-S30). */
    val PHONE_PILL_FILL = Color(0xFFE3EBF2).copy(alpha = 0.98f)

    val SLOT_LABEL = Color(0xFF16324A)
    val PAGE_BEHIND = Color(0xFF0A0A0B)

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
