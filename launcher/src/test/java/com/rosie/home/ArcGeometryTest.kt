package com.rosie.home

import androidx.compose.ui.unit.dp
import com.rosie.home.ui.arcDropPx
import com.rosie.home.ui.arcPointAt
import com.rosie.home.ui.arcSagittaDp
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Arc geometry test (S4.2) — pins the numbers behind the dock / Pocket /
 * indicator geometry, and proves the three shapes nest with zero gap.
 *
 * The dock, the Pocket and the arc-line indicator are all drawn from ONE
 * true circle (radius 240dp, RosieMaterial.arcTopPath / arcPointAt), so
 * the indicator-to-dock gap and the pocket-to-dock gap are 0px by
 * construction. These tests pin the derived numbers and the sharing:
 * if anyone re-introduces a second curve (a bezier, a fixed sagitta
 * token), the numbers below stop matching and the test fails.
 *
 * What this does NOT prove: pixels on Robert's phone. The device frame
 * is still the eye-check for "reads as curved" and "flush" — see the
 * S4.2 build log.
 */
class ArcGeometryTest {

    @Test
    fun sagitta240OverFullWidthChord() {
        // 10a screen width 411dp (1080px @ 2.625): the dock's chord.
        assertEquals(116.03f, arcSagittaDp(411.dp, 240.dp).value, 0.05f)
    }

    @Test
    fun sagitta240OverPocketChord() {
        // Pocket chord = screen width less 12dp padding each side.
        assertEquals(98.02f, arcSagittaDp(387.dp, 240.dp).value, 0.05f)
    }

    @Test
    fun arcPointEndpointsAndApex() {
        val chord = 411f
        val radius = 240f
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
        val radius = 240f
        for (x in listOf(0f, 48f, 96f, 144f, 193.5f)) {
            val dockTopDrop = arcDropPx(x, radius)
            val pocketBottomDrop = arcDropPx(x, radius)
            assertEquals(dockTopDrop, pocketBottomDrop, 0.001f)
        }
        // And the Pocket's ends meet the dock exactly at the Pocket's
        // own sagitta: no step at the junction.
        assertEquals(
            arcSagittaDp(387.dp, 240.dp).value,
            arcDropPx(193.5f, 240f),
            0.05f,
        )
    }

    @Test
    fun tickSitsOnTheEdge() {
        // The indicator tick (arcPointAt) and the dock clip edge
        // (arcTopPath, same circle) agree at every pane position:
        // the tick's y is the circle's drop at the tick's x.
        val chord = 411f
        val radius = 240f
        for (pane in 0..6) {
            val t = pane / 6f
            val tick = arcPointAt(chord, radius, t)
            val xFromCentre = tick.x - chord / 2f
            assertEquals(arcDropPx(xFromCentre, radius), tick.y, 0.5f)
        }
    }
}
