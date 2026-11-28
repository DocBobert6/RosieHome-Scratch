package com.rosie.home.ui

import com.rosie.home.model.RosieApp

/**
 * S4.5 pure logic — no Android framework, no Compose. Every function
 * here is covered by S45LogicTest so the gates can be
 * discrimination-tested against the unfixed behaviour.
 */

/** Hit-test result shared by the drag path and the pending-menu path (S4.5). */
data class AppHit(val app: RosieApp, val source: String, val pane: Int, val cell: Int)

/** Popup-menu target: the app, where it was long-pressed, and its pane/cell (-1 for drawer/pocket). */
data class AppMenuTarget(val app: RosieApp, val source: String, val pane: Int, val cell: Int)

/**
 * First free cell for "Add to home" / "Move to home" (S4.5, issue 3
 * placement rule): scan cells 0→15 on the current pane, then the Home
 * pane, then every other pane in index order. Returns (pane, cell) or
 * null when all 7 panes are full ("No free cells").
 */
fun firstFreeCell(
    occupied: Set<Pair<Int, Int>>,
    currentPane: Int,
    homePane: Int = RosieTokens.HOME_PANE,
    paneCount: Int = RosieTokens.PANE_COUNT,
    cellsPerPane: Int = RosieTokens.CELLS_PER_PANE,
): Pair<Int, Int>? {
    val order = buildList {
        add(currentPane)
        if (homePane != currentPane) add(homePane)
        for (pane in 0 until paneCount) {
            if (pane != currentPane && pane != homePane) add(pane)
        }
    }
    for (pane in order) {
        for (cell in 0 until cellsPerPane) {
            if ((pane to cell) !in occupied) return pane to cell
        }
    }
    return null
}

/** Pocket dedup (S4.5): false when the component is already in the Pocket. */
fun canAddToPocket(pocketComponents: Set<String>, component: String): Boolean =
    component !in pocketComponents

/**
 * Pending-menu discriminator (S4.5, issue 3): one long-press, two
 * outcomes. The long-press has fired; within the 200ms window a move
 * of more than 8dp means DRAG, stillness means MENU. A lift before the
 * window expires also means MENU (handled by the caller — the lift
 * path calls [PendingMenuOutcome.MENU] directly).
 */
enum class PendingMenuOutcome { DRAG, MENU }

fun pendingMenuOutcome(movedDp: Float, moveThresholdDp: Float = 8f): PendingMenuOutcome =
    if (movedDp > moveThresholdDp) PendingMenuOutcome.DRAG else PendingMenuOutcome.MENU

/**
 * Phone tap decision (S4.5, issue 4 — NO behaviour change, the code
 * was correct as written; this pins it). A saved choice that resolves
 * to a live launcher app launches directly and the picker never opens;
 * no saved choice (or a saved component that no longer resolves and
 * has no dialer package fallback) opens the picker.
 */
sealed interface PhoneTapAction {
    data class Launch(val app: RosieApp) : PhoneTapAction
    object OpenPicker : PhoneTapAction
}

fun phoneTapAction(
    savedComponent: String?,
    byComponent: Map<String, RosieApp>,
    dialerCandidates: List<RosieApp>,
): PhoneTapAction {
    if (savedComponent == null) return PhoneTapAction.OpenPicker
    byComponent[savedComponent]?.let { return PhoneTapAction.Launch(it) }
    // Package fallback: the dialer's launcher activity class changed
    // across an update, but the package still has a launcher activity.
    val pkg = savedComponent.substringBefore("/")
    dialerCandidates.firstOrNull { it.component.packageName == pkg }
        ?.let { return PhoneTapAction.Launch(it) }
    return PhoneTapAction.OpenPicker
}

/**
 * Ring slot resolution (S4.5, issue 7). A saved slot overrides its
 * default; a saved component that no longer resolves renders greyed
 * (null) and never launches — long-press still opens the picker, so
 * the slot is never stuck. No saved slot -> the default app.
 */
fun resolveRingSlotApp(
    savedComponent: String?,
    defaultApp: RosieApp?,
    byComponent: Map<String, RosieApp>,
): RosieApp? = if (savedComponent != null) byComponent[savedComponent] else defaultApp
