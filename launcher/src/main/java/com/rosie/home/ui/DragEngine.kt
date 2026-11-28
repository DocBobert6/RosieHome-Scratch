package com.rosie.home.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

/**
 * S2 drag target registry + resolution rule (plan §4; ported from the
 * S0 spike's DragEngine — same rule, production module).
 *
 * Rule (decided): one registered target per rect; the topmost visible
 * target whose rect contains the drop point wins; ties break
 * pocket > workspace cell > dock. One log line is written per
 * registration (first sighting only) and per drop, by the caller.
 *
 * Pure logic, no Android framework dependency.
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
     *
     * S4.4 (drag hijack): the registry is append-only — rects are never
     * unregistered — so a "pocket" rect from an earlier open session is
     * still in the map after the Pocket closes, and it overlaps the
     * bottom workspace rows once the workspace expands back. A stale
     * pocket rect must NOT steal a drop aimed at a cell: POCKET-kind
     * targets only compete when [pocketOpen] is true at drop time.
     * The Pocket still wins (priority 0) for points genuinely inside
     * its rect while it is open.
     */
    fun resolve(targets: List<Target>, point: Offset, pocketOpen: Boolean): Target? {
        return targets
            .filter { it.rect.contains(point) }
            .filter { it.kind != TargetKind.POCKET || pocketOpen }
            .minByOrNull { priority(it.kind) }
    }

    /** Overload for callers that do not track pocket state (self-test probes). */
    fun resolve(targets: List<Target>, point: Offset): Target? =
        resolve(targets, point, pocketOpen = true)

    /** Pager wrap index: page -> pane index 0..6 (centre Home = 3). */
    fun paneIndex(page: Int): Int = ((page % RosieTokens.PANE_COUNT) + RosieTokens.PANE_COUNT) % RosieTokens.PANE_COUNT
}
