package com.rosie.home

import android.content.ComponentName
import android.os.Process
import com.rosie.home.model.RosieApp
import com.rosie.home.ui.PendingMenuOutcome
import com.rosie.home.ui.PhoneTapAction
import com.rosie.home.ui.canAddToPocket
import com.rosie.home.ui.firstFreeCell
import com.rosie.home.ui.pendingMenuOutcome
import com.rosie.home.ui.phoneTapAction
import com.rosie.home.ui.resolveRingSlotApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * S4.5 pure-logic tests — first-free-cell placement, the pending-menu
 * discriminator, Pocket dedup, Phone tap regression, ring slot
 * resolution. All pure (no Android framework beyond ComponentName /
 * UserHandle), run by :launcher:testDebugUnitTest.
 *
 * Discrimination: firstFreeCell's fallback order is pinned by the
 * full-pane cases (a current-pane-only scan would return null on a
 * full current pane); pendingMenuOutcome's 8dp threshold is pinned by
 * the 8.0 vs 8.1 cases; phoneTapAction's picker path is pinned by the
 * no-choice case; resolveRingSlotApp's uninstalled case is pinned by
 * a saved component absent from byComponent returning null.
 *
 * Robolectric runner (like StartupGateTest): the tests construct
 * RosieApp, whose ComponentName/UserHandle are Android framework
 * classes — plain unit-test stubs throw on them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class S45LogicTest {

    private fun app(pkg: String, cls: String, label: String) =
        RosieApp(ComponentName(pkg, cls), label, Process.myUserHandle(), false)

    private fun flat(app: RosieApp) = app.component.flattenToString()

    // --- firstFreeCell ------------------------------------------------

    @Test
    fun firstFreeCellEmptyCurrentPaneIsCellZero() {
        assertEquals(3 to 0, firstFreeCell(emptySet(), currentPane = 3))
    }

    @Test
    fun firstFreeCellSkipsOccupiedCellsInOrder() {
        val occupied = setOf(3 to 0, 3 to 1, 3 to 2)
        assertEquals(3 to 3, firstFreeCell(occupied, currentPane = 3))
    }

    @Test
    fun firstFreeCellFullCurrentPaneFallsBackToHomePane() {
        val occupied = (0 until 16).map { 5 to it }.toSet()
        assertEquals(3 to 0, firstFreeCell(occupied, currentPane = 5))
    }

    @Test
    fun firstFreeCellFullCurrentAndHomeFallsBackToNextPane() {
        val occupied = ((0 until 16).map { 5 to it } + (0 until 16).map { 3 to it }).toSet()
        assertEquals(0 to 0, firstFreeCell(occupied, currentPane = 5))
    }

    @Test
    fun firstFreeCellAllPanesFullIsNull() {
        val occupied = (0 until 7).flatMap { pane -> (0 until 16).map { pane to it } }.toSet()
        assertNull(firstFreeCell(occupied, currentPane = 3))
    }

    @Test
    fun firstFreeCellCurrentPaneIsHomePaneDoesNotDoubleScan() {
        // Current pane IS Home: first free cell is on pane 3 itself.
        val occupied = (0 until 16).map { 3 to it }.toSet()
        assertEquals(0 to 0, firstFreeCell(occupied, currentPane = 3))
    }

    // --- pending-menu discriminator -----------------------------------

    @Test
    fun pendingMenuStillnessOpensMenu() {
        assertEquals(PendingMenuOutcome.MENU, pendingMenuOutcome(0f))
        assertEquals(PendingMenuOutcome.MENU, pendingMenuOutcome(8f))
    }

    @Test
    fun pendingMenuMoveOver8dpDrags() {
        assertEquals(PendingMenuOutcome.DRAG, pendingMenuOutcome(8.1f))
        assertEquals(PendingMenuOutcome.DRAG, pendingMenuOutcome(50f))
    }

    // --- Pocket dedup ---------------------------------------------------

    @Test
    fun pocketDedupRejectsDuplicate() {
        val pocket = setOf("com.example.app/.Main")
        assertFalse(canAddToPocket(pocket, "com.example.app/.Main"))
        assertTrue(canAddToPocket(pocket, "com.other.app/.Main"))
    }

    // --- Phone tap regression (issue 4, no behaviour change) -----------

    @Test
    fun phoneTapWithSavedChoiceLaunchesDirectlyPickerNeverOpens() {
        val dialer = app("com.dialer", ".Dial", "Dialer")
        val byComponent = mapOf(flat(dialer) to dialer)
        val action = phoneTapAction(flat(dialer), byComponent, listOf(dialer))
        assertTrue(action is PhoneTapAction.Launch)
        assertEquals(dialer, (action as PhoneTapAction.Launch).app)
    }

    @Test
    fun phoneTapWithNoChoiceOpensPicker() {
        val dialer = app("com.dialer", ".Dial", "Dialer")
        val action = phoneTapAction(null, emptyMap(), listOf(dialer))
        assertEquals(PhoneTapAction.OpenPicker, action)
    }

    @Test
    fun phoneTapSavedComponentWithChangedClassFallsBackByPackage() {
        val dialer = app("com.dialer", ".NewDialActivity", "Dialer")
        val byComponent = mapOf(flat(dialer) to dialer)
        // Stored class is stale; the package still has a launcher activity.
        val action = phoneTapAction("com.dialer/.OldDialActivity", byComponent, listOf(dialer))
        assertTrue(action is PhoneTapAction.Launch)
        assertEquals(dialer, (action as PhoneTapAction.Launch).app)
    }

    @Test
    fun phoneTapSavedComponentFullyGoneOpensPicker() {
        val action = phoneTapAction("com.gone/.Main", emptyMap(), emptyList())
        assertEquals(PhoneTapAction.OpenPicker, action)
    }

    // --- Ring slots (issue 7) ------------------------------------------

    @Test
    fun ringSavedSlotOverridesDefault() {
        val chosen = app("com.chosen", ".Main", "Chosen")
        val def = app("com.def", ".Main", "Default")
        val byComponent = mapOf(flat(chosen) to chosen, flat(def) to def)
        assertEquals(chosen, resolveRingSlotApp(flat(chosen), def, byComponent))
    }

    @Test
    fun ringNoSavedSlotUsesDefault() {
        val def = app("com.def", ".Main", "Default")
        val byComponent = mapOf(flat(def) to def)
        assertEquals(def, resolveRingSlotApp(null, def, byComponent))
    }

    @Test
    fun ringUninstalledSavedSlotRendersGreyedNeverLaunches() {
        // Saved component no longer resolves: null — the slot renders
        // greyed and tap/drag do nothing (long-press still re-picks).
        val def = app("com.def", ".Main", "Default")
        val byComponent = mapOf(flat(def) to def)
        assertNull(resolveRingSlotApp("com.uninstalled/.Main", def, byComponent))
    }
}
