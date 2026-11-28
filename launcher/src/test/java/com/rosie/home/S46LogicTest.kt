package com.rosie.home

import androidx.compose.ui.unit.dp
import com.rosie.home.ui.easedTilt
import com.rosie.home.ui.heroOverflowPerSideDp
import com.rosie.home.ui.indicatorSegmentRange
import com.rosie.home.ui.pocketDockLaidOutDeviationPx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * S4.6 pure-logic tests (plain JUnit — no Android framework beyond Dp).
 *
 * Discrimination: easedTilt's endpoints are exact and the easing is
 * pinned by inequalities against the linear mapping (a linear
 * implementation fails the 0.1 and 0.5 pins); indicatorSegmentRange's
 * tiling is pinned by the segment-width and adjacency checks (a
 * dot-at-tick implementation has no segment at all); the laid-out
 * deviation is pinned by the S4.5 MEASURED rects failing it (the
 * shared-coordinate gate passed those same numbers — that is the
 * blind spot this gate closes).
 */
class S46LogicTest {

    // --- hero width ---------------------------------------------------

    @Test
    fun heroWidthIs347dp() {
        assertEquals(347f, com.rosie.home.ui.RosieTokens.HERO_WIDTH_DP.value, 0.001f)
    }

    @Test
    fun heroOverflowsNarrowedPageBy8dpPerSide() {
        // S4.5 page: 411dp - 2×40dp peek = 331dp. The 347dp hero
        // overflows it by 8dp per side into the peek zones.
        assertEquals(8f, heroOverflowPerSideDp(331f), 0.001f)
    }

    @Test
    fun heroWouldHaveFitTheUnpaddedPage() {
        // Without the peek padding the page is 411dp and the hero
        // would sit centred with 32dp of margin per side.
        assertEquals(-32f, heroOverflowPerSideDp(411f), 0.001f)
    }

    // --- tilt easing ----------------------------------------------------

    @Test
    fun easedTiltEndpointsAreExact() {
        // Component-wise with a delta, NOT data-class equality:
        // easedTilt(0f) computes -18f * 1f * 0f = -0.0f, and
        // Float.equals(-0.0f, 0.0f) is FALSE even though -0.0f == 0.0f
        // (data-class equals uses equals()). The -0.0f is harmless on
        // device; the test must not trip on it.
        val zero = easedTilt(0f)
        assertEquals(0f, zero.rotationY, 0.001f)
        assertEquals(1f, zero.scale, 0.001f)
        assertEquals(1f, zero.alpha, 0.001f)
        val one = easedTilt(1f)
        assertEquals(-18f, one.rotationY, 0.001f)
        assertEquals(0.92f, one.scale, 0.001f)
        assertEquals(0.75f, one.alpha, 0.001f)
        val negOne = easedTilt(-1f)
        assertEquals(18f, negOne.rotationY, 0.001f)
        assertEquals(0.92f, negOne.scale, 0.001f)
        assertEquals(0.75f, negOne.alpha, 0.001f)
    }

    @Test
    fun easedTiltIsSymmetric() {
        for (offset in listOf(0.1f, 0.25f, 0.5f, 0.75f, 0.9f)) {
            val pos = easedTilt(offset)
            val neg = easedTilt(-offset)
            assertEquals(-pos.rotationY, neg.rotationY, 0.001f)
            assertEquals(pos.scale, neg.scale, 0.001f)
            assertEquals(pos.alpha, neg.alpha, 0.001f)
        }
    }

    @Test
    fun easedTiltIsMonotoneInOffset() {
        var prev = easedTilt(0f)
        for (offset in listOf(0.1f, 0.25f, 0.5f, 0.75f, 1f)) {
            val cur = easedTilt(offset)
            assertTrue("rotationY must grow with |offset|", cur.rotationY < prev.rotationY)
            assertTrue("scale must shrink with |offset|", cur.scale < prev.scale)
            assertTrue("alpha must shrink with |offset|", cur.alpha < prev.alpha)
            prev = cur
        }
    }

    @Test
    fun easedTiltDiffersFromLinear() {
        // FastOutSlowIn starts SLOWER than linear (|rotationY| at
        // 0.1 is well under the linear 1.8°) and runs FASTER through
        // the middle (|rotationY| at 0.5 is well over the linear 9°).
        // A linear mapping (the S4.5 bug) fails both pins.
        val small = easedTilt(0.1f)
        assertTrue("eased 0.1 rotationY ${small.rotationY} is not < linear 1.8", -small.rotationY < 1.8f)
        assertTrue("eased 0.1 rotationY ${small.rotationY} is not > 0", -small.rotationY > 0f)
        val mid = easedTilt(0.5f)
        assertTrue("eased 0.5 rotationY ${mid.rotationY} is not > linear 9", -mid.rotationY > 9f)
        assertTrue("eased 0.5 rotationY ${mid.rotationY} is not < 18", -mid.rotationY < 18f)
    }

    // --- indicator segment ----------------------------------------------

    @Test
    fun indicatorSegmentsAreOneSeventhWide() {
        // Interior panes span a full seventh of the arc. The end
        // panes are clamped at the arc ends and span half a seventh
        // each — that is the clamp, not a gap (the tiling test pins
        // that the halves meet their neighbours exactly).
        for (pane in 1..5) {
            val (t0, t1) = indicatorSegmentRange(pane)
            assertEquals("pane $pane segment width", 1f / 6f, t1 - t0, 0.001f)
        }
        assertEquals("pane 0 is a half segment", 1f / 12f,
            indicatorSegmentRange(0).second - indicatorSegmentRange(0).first, 0.001f)
        assertEquals("pane 6 is a half segment", 1f / 12f,
            indicatorSegmentRange(6).second - indicatorSegmentRange(6).first, 0.001f)
    }

    @Test
    fun indicatorSegmentsTileTheArcWithoutGaps() {
        for (pane in 0 until 6) {
            val (_, t1) = indicatorSegmentRange(pane)
            val (nextT0, _) = indicatorSegmentRange(pane + 1)
            assertEquals("pane $pane end must meet pane ${pane + 1} start", t1, nextT0, 0.001f)
        }
        assertEquals(0f, indicatorSegmentRange(0).first, 0.001f)
        assertEquals(1f, indicatorSegmentRange(6).second, 0.001f)
    }

    @Test
    fun indicatorSegmentCentresAreThePaneTicks() {
        // Interior panes only: the end panes are clamped half-segments
        // whose centres sit at 1/24 and 23/24, not at 0 and 1.
        for (pane in 1..5) {
            val (t0, t1) = indicatorSegmentRange(pane)
            assertEquals("pane $pane centre", pane / 6f, (t0 + t1) / 2f, 0.001f)
        }
        val first = indicatorSegmentRange(0)
        assertEquals(1f / 24f, (first.first + first.second) / 2f, 0.001f)
        val last = indicatorSegmentRange(6)
        assertEquals(1f - 1f / 24f, (last.first + last.second) / 2f, 0.001f)
    }

    @Test
    fun indicatorEndPanesGetHalfSegments() {
        // Page 0 and page 6 are clamped at the arc ends: half a
        // segment each, not a full one centred off the arc.
        val first = indicatorSegmentRange(0)
        assertEquals(0f, first.first, 0.001f)
        assertEquals(1f / 12f, first.second, 0.001f)
        val last = indicatorSegmentRange(6)
        assertEquals(1f - 1f / 12f, last.first, 0.001f)
        assertEquals(1f, last.second, 0.001f)
    }

    // --- Pocket laid-out deviation ---------------------------------------

    @Test
    fun laidOutDeviationIsZeroForTheS46Construction() {
        // 10a numbers: band 68dp, sagitta 24.33dp, dock top =
        // strip top + band + sagitta.
        val density = 2.625f
        val bandPx = 68f * density
        val sagittaPx = 24.33f * density
        val stripTop = 1000f
        val dockTop = stripTop + bandPx + sagittaPx
        assertEquals(0f, pocketDockLaidOutDeviationPx(stripTop, dockTop, bandPx, sagittaPx), 0.5f)
    }

    @Test
    fun laidOutDeviationFailsTheS45MeasuredRects() {
        // S4.5 device frame (screenshot 147061): Pocket strip top
        // 728dp, dock top 831dp — a 103dp gap against 92.33dp
        // expected. The S4.5 shared-coordinate gate PASSED the
        // construction that produced these rects; this gate must
        // FAIL them by ~10.67dp, or it has the same blind spot.
        val density = 2.625f
        val bandPx = 68f * density
        val sagittaPx = 24.33f * density
        val deviationDp = pocketDockLaidOutDeviationPx(
            728f * density, 831f * density, bandPx, sagittaPx,
        ) / density
        assertEquals(10.67f, deviationDp, 0.05f)
        assertTrue("S4.5 rects must fail the laid-out gate", deviationDp > 0.5f)
    }

    @Test
    fun laidOutDeviationCatchesTheDockOffsetVariant() {
        // A −sagitta dock offset (the S4.5 brief's other
        // prescription) puts the dock top a sagitta too HIGH.
        val density = 2.625f
        val bandPx = 68f * density
        val sagittaPx = 24.33f * density
        val stripTop = 1000f
        val dockTop = stripTop + bandPx // dock offset −sagitta
        val deviationDp = pocketDockLaidOutDeviationPx(
            stripTop, dockTop, bandPx, sagittaPx,
        ) / density
        assertEquals(-24.33f, deviationDp, 0.05f)
    }
}
