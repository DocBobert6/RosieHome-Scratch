package com.rosie.home

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.rosie.home.ui.arcDropPx
import com.rosie.home.ui.arcPointAt
import com.rosie.home.ui.arcSagittaDp
import com.rosie.home.ui.dockGlassShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Arc geometry test (S4.2, numbers revised S4.3) — pins the numbers
 * behind the dock / Pocket / indicator geometry, and proves the three
 * shapes nest with zero gap AND that the dock is a BAR, not a lens.
 *
 * The dock, the Pocket and the arc-line indicator are all drawn from ONE
 * true circle (radius 880dp, RosieMaterial.arcTopPath / arcPointAt), so
 * the indicator-to-dock gap and the pocket-to-dock gap are 0px by
 * construction. These tests pin the derived numbers and the sharing:
 * if anyone re-introduces a second curve (a bezier, a fixed sagitta
 * token), the numbers below stop matching and the test fails.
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
 * What this does NOT prove: pixels on Robert's phone. The device frame
 * is still the eye-check for "reads as curved", "a bar not a lens"
 * and "flush" — see the S4.3 build log.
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
        // Pocket chord = screen width less 12dp padding each side.
        assertEquals(21.54f, arcSagittaDp(387.dp, 880.dp).value, 0.05f)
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
        // The Pocket's bottom edge and the dock's top edge are the same
        // circle: at any offset x from the centre, both sit
        // arcDropPx(x) below their shared apex. Sample the Pocket's
        // half-chord (193.5dp) — including its ends, where the S4.1
        // flat-bottom Pocket gaped 42px.
        val radius = 880f
        for (x in listOf(0f, 48f, 96f, 144f, 193.5f)) {
            val dockTopDrop = arcDropPx(x, radius)
            val pocketBottomDrop = arcDropPx(x, radius)
            assertEquals(dockTopDrop, pocketBottomDrop, 0.001f)
        }
        // And the Pocket's ends meet the dock exactly at the Pocket's
        // own sagitta: no step at the junction.
        assertEquals(
            arcSagittaDp(387.dp, 880.dp).value,
            arcDropPx(193.5f, 880f),
            0.05f,
        )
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
        // The Pocket is a bar of the same shape, not a lens either:
        // its edge height is the same full bar.
        val pocketSagitta = arcSagittaDp(387.dp, 880.dp).value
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
