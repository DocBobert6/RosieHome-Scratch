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
     */
    fun resolve(targets: List<Target>, point: Offset): Target? {
        return targets
            .filter { it.rect.contains(point) }
            .minByOrNull { priority(it.kind) }
    }

    /** Pager wrap index: page -> pane index 0..6 (centre Home = 3). */
    fun paneIndex(page: Int): Int = ((page % RosieTokens.PANE_COUNT) + RosieTokens.PANE_COUNT) % RosieTokens.PANE_COUNT

    /** Point on a quadratic bezier (p0, control, p2) at t — the arc tick. */
    fun bezierPoint(p0: Offset, control: Offset, p2: Offset, t: Float): Offset {
        val u = 1f - t
        return Offset(
            u * u * p0.x + 2f * u * t * control.x + t * t * p2.x,
            u * u * p0.y + 2f * u * t * control.y + t * t * p2.y,
        )
    }
}
