package com.rosie.home.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.geometry.Offset
import com.rosie.home.model.RosieApp
import kotlin.math.abs

/**
 * S4.6 pure logic — no Android framework, no Compose runtime. Every
 * function here is covered by S46LogicTest so the gates can be
 * discrimination-tested against the unfixed behaviour (same pattern as
 * S45Logic / S45LogicTest).
 */

/**
 * S4.6 hero width (audit issue 1): the hero is a FIXED 347dp wide,
 * centred in the page — the S4.5 pager `contentPadding` (40dp each
 * side) narrowed the page to 331dp and the fillMaxWidth hero shrank
 * to 265.6dp with it. The overflow per side into the peek zones.
 * Negative when the hero is narrower than the page (not our case).
 */
fun heroOverflowPerSideDp(
    pageWidthDp: Float,
    heroWidthDp: Float = RosieTokens.HERO_WIDTH_DP.value,
): Float = (heroWidthDp - pageWidthDp) / 2f

/** S4.6 tilt (audit issue 4): the eased rotation/scale/alpha for one pane. */
data class TiltValues(val rotationY: Float, val scale: Float, val alpha: Float)

/**
 * Ease the tilt mapping with FastOutSlowInEasing on |offset| — the
 * S4.5 mapping drove rotationY/scale/alpha directly and linearly from
 * the raw page offset, so the tilt moved at a constant rate while the
 * pager's own snap animation eased. The angle stays 18° and the value
 * still tracks the finger (no spring on the value itself).
 * Endpoints are exact: offset 0 -> no tilt; |offset| 1 -> 18° / 0.92 / 0.75.
 */
fun easedTilt(pageOffset: Float): TiltValues {
    val eased = FastOutSlowInEasing.transform(abs(pageOffset).coerceIn(0f, 1f))
    val sign = if (pageOffset < 0f) -1f else 1f
    return TiltValues(
        rotationY = -18f * sign * eased,
        scale = 1f - 0.08f * eased,
        alpha = 1f - 0.25f * eased,
    )
}

/**
 * S4.6 indicator (audit issue 5): the current page is a thicker SEGMENT
 * of the arc line itself — no dot. The segment spans 1/7 of the arc
 * centred on the page's tick: from (paneIndex - 0.5) / 6 to
 * (paneIndex + 0.5) / 6 of the arc fraction, clamped at the ends (page
 * 0 and page 6 get a half-segment at the arc ends). Returns (t0, t1)
 * in arc-fraction units for arcPointAt / arcTopAngles.
 */
fun indicatorSegmentRange(
    paneIndex: Int,
    paneCount: Int = RosieTokens.PANE_COUNT,
): Pair<Float, Float> {
    val t0 = ((paneIndex - 0.5f) / (paneCount - 1)).coerceIn(0f, 1f)
    val t1 = ((paneIndex + 0.5f) / (paneCount - 1)).coerceIn(0f, 1f)
    return t0 to t1
}

/**
 * S4.6 Pocket laid-out gate (audit issue 7): the dock's LAID-OUT top
 * minus the Pocket strip's LAID-OUT top must equal band + sagitta —
 * the Pocket's layout height in the shared section Box, used once as
 * the dock's placement. Returns the deviation in px (0 when the arcs
 * meet). This is the quantity the S4.5 shared-coordinate gate could
 * never see: it pinned the arc FUNCTIONS given an assumed dock top,
 * while the S4.5 device frame showed the laid-out Pocket sitting
 * ~11dp high (measured gap 103dp vs 92.33dp expected — a +10.67dp
 * deviation this function returns for those rects). The gate asserts
 * on laid-out rects (S46WiredTest), and Diagnostics prints the
 * measured deviation on device. No "0px by construction" claim is
 * made anywhere: the number is measured, and the device frame is the
 * proof.
 */
fun pocketDockLaidOutDeviationPx(
    pocketStripTopPx: Float,
    dockTopPx: Float,
    bandPx: Float,
    sagittaPx: Float,
): Float = (dockTopPx - pocketStripTopPx) - (bandPx + sagittaPx)

/**
 * S4.6 row-local gesture handlers, shared by drawer rows, workspace
 * cells and Pocket items (audit issue 6). One long-press, two outcomes
 * — the pending-menu machinery from S4.5 (200ms window, 8dp
 * discriminator) is unchanged; only where the long-press is DETECTED
 * moves: from the root detectDragGesturesAfterLongPress (which never
 * fired on device in S4.1–S4.5 — the row's own clickable won the
 * press race) to a row-local detectDragGesturesAfterLongPress on the
 * row itself, next to the row's own combinedClickable tap.
 */
data class RowGestureHandlers(
    val onTap: (RosieApp) -> Unit,
    val onLongPressStart: (RosieApp, String, Int, Int, Offset) -> Unit,
    val onDrag: (Offset) -> Unit,
    val onDragEnd: () -> Unit,
    val onDragCancel: () -> Unit,
)
