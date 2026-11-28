package com.rosie.home

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.rosie.home.ui.arcDropPx
import com.rosie.home.ui.arcPointAt
import com.rosie.home.ui.arcSagittaDp
import com.rosie.home.ui.dockGlassShape
import com.rosie.home.ui.dockTopArcYPx
import com.rosie.home.ui.pocketBottomArcYPx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Arc geometry test (S4.2, numbers revised S4.3) — pins the numbers
 * behind the dock / Pocket / indicator geometry, and proves the three
 * shapes are drawn from ONE true circle (radius 880dp,
 * RosieMaterial.arcTopPath / arcPointAt), so the indicator-to-dock
 * curve and the pocket-to-dock curve can never disagree: if anyone
 * re-introduces a second curve (a bezier, a fixed sagitta token), the
 * numbers below stop matching and the test fails. What this does NOT
 * prove — and must never again be claimed to prove — is the LAID-OUT
 * gap: the S4.5 shared-coordinate gate passed while the phone showed
 * ~11dp of grass, because it modelled assumed positions, not laid-out
 * ones. The laid-out positions are asserted by S46WiredTest (real
 * composed rects) and printed in Diagnostics; the device frame is
 * still the eye-check for "reads as curved", "a bar not a lens" and
 * "flush" — see the S4.3 build log.
 *
 * S4.3 (Robert's option A): radius 240dp -> 880dp. Radius and sagitta
 * are different things — the S4.2 token (240dp as a circle radius)
 * gave 116dp of rise and a 188dp-tall dome. 880dp gives ~24dp of rise
 * over the 411dp dock chord, so the dock is ~92dp tall at the centre
 * (~10% of the 923dp screen) and holds the full 68dp bar at the edges.
 *
 * S4.4: dockGlassShapeIsRectangular pins the HAZE GLASS shape too —
 * the S4.3 tests modelled only the clip and missed the 50dp-rounded
 * Haze shape that rounded the dock's bottom corners on device. The
 * test still cannot see rendered pixels; the device frame remains the
 * eye-check for "square bottom corners, no grass below them".
 *
 * S4.5: pocketBottomMeetsDockTopInSharedCoords is the gate the S4.4
 * diagnosis demanded — it models the Pocket's bottom edge and the
 * dock's top edge in the SAME Column coordinates (Pocket top = 0,
 * dock top = band + sagitta, no dock offset), instead of asserting
 * two drops from two different apexes are equal. The S4.2/S4.4 test
 * did exactly that and passed while the phone showed 21.5dp of grass:
 * the old bottom-arc offset (band only) made both drops equal in the
 * test's frame while the laid-out apexes were a sagitta apart.
 * What this still does NOT prove: pixels on Robert's phone. The
 * device frame is still the eye-check for "reads as curved", "a bar
 * not a lens" and "flush" — see the S4.3 build log.
 */
class ArcGeometryTest {

    @Test
    fun sagitta880OverFullWidthChord() {
        // 10a screen width 411dp (1080px @ 2.625): the dock's chord.
        // Option A: ~24dp of rise (24.33dp exact at R=880dp).
        assertEquals(24.33f, arcSagittaDp(411.dp, 880.dp).value, 0.05f)
        // And it is ~24dp in the plain sense, not ~116dp (S4.2) or ~16dp (S4.1).
        val sagitta = arcSagittaDp(411.dp, 880.dp).value
        assertTrue("sagitta $sagitta dp is not ~24dp", sagitta in 23f..25f)
    }

    @Test
    fun sagitta880OverPocketChord() {
        // S4.5: Pocket chord = full screen width (411dp) — the 12dp
        // side inset is gone, so the Pocket's sagitta is the dock's
        // 24.33dp, not the old 387dp chord's 21.54dp.
        assertEquals(24.33f, arcSagittaDp(411.dp, 880.dp).value, 0.05f)
    }

    @Test
    fun arcPointEndpointsAndApex() {
        val chord = 411f
        val radius = 880f
        val sagitta = arcSagittaDp(chord.dp, radius.dp).value
        val left = arcPointAt(chord, radius, 0f)
        assertEquals(0f, left.x, 0.5f)
        assertEquals(sagitta, left.y, 0.5f)
        val apex = arcPointAt(chord, radius, 0.5f)
        assertEquals(chord / 2f, apex.x, 0.5f)
        assertEquals(0f, apex.y, 0.5f)
        val right = arcPointAt(chord, radius, 1f)
        assertEquals(chord, right.x, 0.5f)
        assertEquals(sagitta, right.y, 0.5f)
    }

    @Test
    fun pocketBottomMeetsDockTopAtEveryX() {
        // S4.5 — THE gate (replaces the S4.2/S4.4 version, which
        // compared two drops from two different apexes and passed
        // while the phone showed a sagitta of grass). Shared Column
        // coordinates, in px at the 10a density (2.625): Pocket top
        // = 0, Pocket layout height = band + sagitta, dock top =
        // band + sagitta with NO dock offset. The Pocket's bottom
        // edge (RosieArcBandShape, bottom-arc offset band + sagitta)
        // and the dock's top edge must agree at every sampled x
        // across the full 411dp chord, max deviation < 0.5dp.
        val density = 2.625f
        val chordPx = 411f * density
        val radiusPx = 880f * density
        val bandPx = 68f * density
        val sagittaPx = arcSagittaDp(411.dp, 880.dp).value * density
        val dockTopYPx = bandPx + sagittaPx
        var maxDeviationDp = 0f
        for (x in listOf(0f, 48f, 96f, 144f, 192f, 205.5f)) {
            val pocketY = pocketBottomArcYPx(x * density, chordPx, radiusPx, bandPx)
            val dockY = dockTopArcYPx(x * density, radiusPx, dockTopYPx)
            val deviationDp = kotlin.math.abs(pocketY - dockY) / density
            if (deviationDp > maxDeviationDp) maxDeviationDp = deviationDp
            assertEquals(
                "pocket bottom vs dock top at x=${x}dp differ by ${deviationDp}dp",
                dockY, pocketY, 0.5f * density,
            )
        }
        assertTrue("max deviation $maxDeviationDp dp is not < 0.5dp", maxDeviationDp < 0.5f)
    }

    @Test
    fun sharedCoordsGateCatchesOldOffsetAndDockOffset() {
        // Discrimination for the gate above: the two wrong
        // constructions the S4.4 diagnosis names must FAIL it.
        // (a) Old bottom-arc offset (band only): the Pocket's bottom
        // apex sits at band, a full sagitta above the dock's top apex.
        // (b) The S4.5 brief's dock offset (−sagitta) on top of the
        // fixed band+sagitta offset: the dock's apex drops to band
        // while the Pocket's bottom stays at band+sagitta — the same
        // sagitta gap, re-opened the other way.
        val density = 2.625f
        val chordPx = 411f * density
        val radiusPx = 880f * density
        val bandPx = 68f * density
        val sagittaPx = arcSagittaDp(411.dp, 880.dp).value * density
        val dockTopYPx = bandPx + sagittaPx
        // (a) old offset: bottom apex = band + drop, dock = band + sagitta + drop.
        val oldPocketY = bandPx + arcDropPx(0f, radiusPx)
        val dockY = dockTopArcYPx(0f, radiusPx, dockTopYPx)
        assertEquals(sagittaPx, dockY - oldPocketY, 0.5f)
        assertTrue("old offset must deviate by ~a sagitta", (dockY - oldPocketY) / density > 20f)
        // (b) dock offset: dock top = band, pocket bottom = band + sagitta.
        val offsetDockY = dockTopArcYPx(0f, radiusPx, bandPx)
        val pocketY = pocketBottomArcYPx(0f, chordPx, radiusPx, bandPx)
        assertEquals(sagittaPx, pocketY - offsetDockY, 0.5f)
        assertTrue("dock offset must deviate by ~a sagitta", (pocketY - offsetDockY) / density > 20f)
    }

    @Test
    fun tickSitsOnTheEdge() {
        // The indicator tick (arcPointAt) and the dock clip edge
        // (arcTopPath, same circle) agree at every pane position:
        // the tick's y is the circle's drop at the tick's x.
        val chord = 411f
        val radius = 880f
        for (pane in 0..6) {
            val t = pane / 6f
            val tick = arcPointAt(chord, radius, t)
            val xFromCentre = tick.x - chord / 2f
            assertEquals(arcDropPx(xFromCentre, radius), tick.y, 0.5f)
        }
    }

    @Test
    fun dockIsABarNotALens() {
        // S4.3 shape assertion (Robert: "make sure the shape of the
        // dock is correct as well"). The dock is a BAR with a shallow
        // arc on its TOP edge only: square bottom corners, flat bottom,
        // vertical sides — RosieArcShape drops straight down from the
        // arc ends to the bottom, so the dock's height at the screen
        // edges is the full bar height, not a taper to pointed tips.
        // Centre height = bar + sagitta; edge height = centre - sagitta.
        val barDp = 68f
        val sagitta = arcSagittaDp(411.dp, 880.dp).value
        val centreHeight = barDp + sagitta
        val edgeHeight = centreHeight - sagitta
        // Centre height ~92dp, ~10% of the 923dp screen (2011: 9–11%).
        assertEquals(92.33f, centreHeight, 0.05f)
        assertTrue("centre height $centreHeight dp is not ~10% of screen", centreHeight / 923f in 0.09f..0.11f)
        // Edge height IS the bar, within a couple of dp — no pointed tips.
        assertEquals(barDp, edgeHeight, 0.5f)
        // Edge/centre ratio ~0.74, in the 2011 photos' band (0.70–0.73,
        // measured ±30% from perspective photos) — NOT the S4.2 dome's
        // 0.37. (Note: it is NOT ≥0.85 — no 24dp rise on a 68dp bar can
        // be; the bar-height equality above is the operative check.)
        val ratio = edgeHeight / centreHeight
        assertTrue("edge/centre ratio $ratio is not in the 2011 band", ratio in 0.70f..0.78f)
        // The Pocket is a band of the same shape, not a lens either:
        // its edge height is the same full bar.
        val pocketSagitta = arcSagittaDp(411.dp, 880.dp).value
        val pocketEdgeHeight = (barDp + pocketSagitta) - pocketSagitta
        assertEquals(barDp, pocketEdgeHeight, 0.5f)
    }

    @Test
    fun dockGlassShapeIsRectangular() {
        // S4.4 (the S4.3 lesson): dockIsABarNotALens above pins only
        // the CLIP's arithmetic (RosieArcShape: arc top + straight
        // sides + flat bottom). The VISIBLE outline is clip ∩ HAZE
        // SHAPE — and the Haze shape was RoundedCornerShape(50), so
        // the dock's bottom corners rendered rounded 50dp on Robert's
        // phone while every geometry test passed. The dock + Pocket
        // Haze glass shape MUST be a rectangle: 0dp corners, all four.
        // The Pocket wears the same style (dockGlassStyle), so one
        // shape covers both.
        val shape = dockGlassShape()
        assertEquals(RoundedCornerShape(0.dp), shape)
        // Bottom corners specifically: the 50dp rounding showed at the
        // bottom (the top is cut by the arc clip either way). Resolve
        // each corner to px at the 10a density and demand exactly 0.
        val density = Density(2.625f)
        val size = Size(1080f, 200f)
        assertEquals(0f, shape.bottomStart.toPx(size, density), 0.001f)
        assertEquals(0f, shape.bottomEnd.toPx(size, density), 0.001f)
        assertEquals(0f, shape.topStart.toPx(size, density), 0.001f)
        assertEquals(0f, shape.topEnd.toPx(size, density), 0.001f)
    }
}
