package com.rosie.home

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.rosie.home.ui.DragEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * DragEngine resolution test (S4.4) — pins the Pocket-priority rule
 * against the drag hijack (S4.3 diagnosis 1a): the Pocket wins a drop
 * ONLY for points genuinely inside its rect WHILE it is open. The
 * target registry is append-only, so a "pocket" rect from an earlier
 * open session is still in the map after the Pocket closes — and it
 * overlaps the bottom workspace rows once the workspace expands back.
 * A stale pocket rect must not steal a bottom-row drop.
 *
 * Discrimination: the pocket-closed cases below FAIL on the old
 * resolve() (no pocketOpen parameter — the pocket always won any
 * overlap). Removing the `|| pocketOpen` filter from the production
 * resolve() makes pocketClosedCellWinsOverStalePocketRect and
 * pocketClosedPointOnlyInPocketResolvesToNothing fail.
 */
class DragEngineTest {

    /** Pocket rect overlapping the first bottom-row cell rect, dock below. */
    private fun overlappingTargets() = listOf(
        DragEngine.Target("pocket", DragEngine.TargetKind.POCKET, Rect(0f, 800f, 1080f, 1000f)),
        DragEngine.Target("cell:3:12", DragEngine.TargetKind.WORKSPACE_CELL, Rect(0f, 800f, 270f, 1000f)),
        DragEngine.Target("dock", DragEngine.TargetKind.DOCK, Rect(0f, 1900f, 1080f, 2100f)),
    )

    @Test
    fun pocketWinsInsideItsRectWhenOpen() {
        val winner = DragEngine.resolve(overlappingTargets(), Offset(100f, 900f), pocketOpen = true)
        assertEquals("pocket", winner?.id)
    }

    @Test
    fun pocketClosedCellWinsOverStalePocketRect() {
        // Same point, Pocket closed: the cell wins, not the stale pocket rect.
        val winner = DragEngine.resolve(overlappingTargets(), Offset(100f, 900f), pocketOpen = false)
        assertEquals("cell:3:12", winner?.id)
    }

    @Test
    fun pocketClosedPointOnlyInPocketResolvesToNothing() {
        // Point inside ONLY the (stale) pocket rect, Pocket closed: no target.
        val winner = DragEngine.resolve(overlappingTargets(), Offset(600f, 900f), pocketOpen = false)
        assertNull(winner)
    }

    @Test
    fun pocketOpenPointOnlyInPocketResolvesToPocket() {
        val winner = DragEngine.resolve(overlappingTargets(), Offset(600f, 900f), pocketOpen = true)
        assertEquals("pocket", winner?.id)
    }

    @Test
    fun dockWinsWhenOnlyDockContainsPoint() {
        val winner = DragEngine.resolve(overlappingTargets(), Offset(540f, 2000f), pocketOpen = false)
        assertEquals("dock", winner?.id)
    }

    @Test
    fun noTargetWhenPointIsOutsideEveryRect() {
        val winner = DragEngine.resolve(overlappingTargets(), Offset(540f, 1500f), pocketOpen = true)
        assertNull(winner)
    }
}
