package com.rosie.home.spike

import androidx.compose.ui.geometry.Rect

/**
 * S0 SPIKE — drag target registry + resolution rule (plan §4).
 *
 * Pure logic, no Android framework dependency, so the in-app self-test
 * (SelfTest.kt) can prove the rule fails on a wrong implementation
 * before trusting it on device.
 *
 * Rule (decided, plan §4): one registered target per rect; the topmost
 * visible target whose rect contains the drop point wins; ties break
 * pocket > workspace cell > dock. A log line is written per registration
 * and per drop (in HomeScreen.kt, which owns the registry).
 */
object DragEngine {

    /** Priority order for tie-breaking: lower number wins. */
    fun priority(kind: TargetKind): Int = when (kind) {
        TargetKind.POCKET -> 0
        TargetKind.WORKSPACE_CELL -> 1
        TargetKind.DOCK -> 2
    }

    enum class TargetKind { POCKET, WORKSPACE_CELL, DOCK }

    data class Target(val id: String, val kind: TargetKind, val rect: Rect)

    /**
     * Resolve a drop point against the registered targets.
     * Returns the winning target, or null when no target contains the point.
     */
    fun resolve(targets: List<Target>, point: androidx.compose.ui.geometry.Offset): Target? {
        return targets
            .filter { it.rect.contains(point) }
            .minByOrNull { priority(it.kind) }
    }

    /** Pager wrap index: page -> pane index 0..6 (centre Home = 3). */
    fun paneIndex(page: Int): Int = ((page % 7) + 7) % 7

    /** Dock bar height (dp): icon 56dp + 2×6dp, plan §4 / 2.2 measurement. */
    const val ICON_DP = 56
    const val DOCK_PAD_DP = 6
    const val DOCK_HEIGHT_DP = ICON_DP + 2 * DOCK_PAD_DP // 68dp ≈ 1.21× icon
}
