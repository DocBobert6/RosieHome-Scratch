package com.rosie.home.ui

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.os.PowerManager
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.OpticalSizeValue

/**
 * S3 — Rosie material: one Haze implementation, token -> GlassStyle
 * mapping from S0 P7, quality tiers wired to REAL signals.
 *
 * The mapping (S0_DECISION_RECORD.md P7, PROPOSED starting values):
 * - Dock / Pocket / drawer sheet: GlassStyle.clear (NOT regular —
 *   regular fully diffuses large centres, the opposite of the lab's
 *   legible frosted centre), refractionStrength 0.40, heightFraction
 *   0.15, blur Fixed(20dp) light / Fixed(18dp) dark, pearl tint
 *   rgb(244,247,250) alpha 0.60 light / Flint rgb(22,22,22) alpha 0.82
 *   dark, specular 0.48 light / 0.42 dark, interaction lighting DISABLED
 *   (highlight must not chase the finger).
 * - Dark: GlassStyle.clear + the Haze docs' legacy-dark overrides
 *   (specularIntensity 0.42, edgeShadow black 0.25, ambientResponse
 *   0.22, contrast 0.12, whitePoint -0.18, chromaMultiplier 1.0) —
 *   Clear uses its light response in both appearances, so it must NOT
 *   be used as-is in dark.
 * - Phone pill: same family, blur 24dp light / 22dp dark, tint alpha
 *   0.72 light / 0.88 dark — in dock material, NEVER a blue fill (D-S30).
 * - Bright content: Clear's 0.7dp black outline + 1dp light band are NOT
 *   the lab rim (Haze 2.1.0 has NO edgeOutline API), so a 35% dark
 *   dimming layer is drawn as a translucent black scrim UNDER the glass
 *   when the wallpaper luminance behind the dock is high
 *   (dockZoneLuminance > 0.55).
 *
 * Quality tiers (wired to real signals — see readMaterialSignals):
 * - FULL: the material above.
 * - REDUCED (Battery Saver / severe thermal / low memory / high-contrast
 *   text): blur radius halved, tint alpha raised — the material, stepped
 *   down, still glass.
 * - OPAQUE (cross-window blur off, or the developer "disable window
 *   blurs" option on, or the diagnostics force-fallback switch):
 *   Tier-3 near-opaque fallback fill. THIS IS A DEGRADATION, NOT THE
 *   MATERIAL — it is never presented as the material, and the log says
 *   so every time it engages.
 *
 * Reduce Transparency: Android has NO Reduce Transparency system toggle
 * (that is an iOS setting). The wired equivalents are the developer
 * "disable window blurs" option + WindowManager.isCrossWindowBlurEnabled,
 * and Haze 2.1.0 itself obscures background detail when reduced
 * transparency is set. Do not claim a Reduce Transparency toggle was
 * read — it does not exist on this device.
 * Reduce Motion: Settings.Global TRANSITION_ANIMATION_SCALE == 0 disables
 * the carousel tilt (the pager goes flat); it does not change the glass.
 * Increase Contrast: the wired signal is the "High contrast text"
 * accessibility setting — it steps the tier down to REDUCED.
 * Native backdrop (pre-spike case D): UNTESTED on device, so NO
 * native-backdrop tier is built. The launcher-drawn path is the only path.
 */
enum class MaterialTier {
    FULL, REDUCED, OPAQUE;

    fun label(): String = when (this) {
        FULL -> "FULL — real Rosie glass"
        REDUCED -> "REDUCED — stepped-down glass (blur halved, tint raised)"
        OPAQUE -> "TIER-3 FALLBACK — near-opaque fill (DEGRADATION, not the material)"
    }
}

data class MaterialSignals(
    val crossWindowBlurEnabled: Boolean,
    val disableWindowBlurs: Boolean,
    val powerSave: Boolean,
    val thermalSevere: Boolean,
    val lowMemory: Boolean,
    val highContrastText: Boolean,
    val reduceMotion: Boolean,
    val apiLevel: Int,
) {
    fun describe(): String =
        "XBLUR=$crossWindowBlurEnabled noWinBlur=$disableWindowBlurs " +
            "battSave=$powerSave thermalSevere=$thermalSevere lowMem=$lowMemory " +
            "hiContrast=$highContrastText reduceMotion=$reduceMotion api=$apiLevel"
}

/** Read every tier signal from the real system state. Never faked. */
fun readMaterialSignals(context: Context): MaterialSignals {
    val resolver = context.contentResolver
    val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val crossBlur = try {
        windowManager?.isCrossWindowBlurEnabled ?: false
    } catch (e: Exception) {
        false
    }
    val noWinBlur = try {
        // Hidden API (no public Settings.Global constant) — the stable
        // AOSP key for the developer "Disable window blurs" option.
        Settings.Global.getInt(resolver, "disable_window_blurs", 0) == 1
    } catch (e: Exception) {
        false
    }
    val powerSave = try {
        powerManager?.isPowerSaveMode ?: false
    } catch (e: Exception) {
        false
    }
    val thermalSevere = try {
        val status = powerManager?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE
        status >= PowerManager.THERMAL_STATUS_SEVERE
    } catch (e: Exception) {
        false
    }
    val lowMemory = try {
        val info = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(info)
        (activityManager?.isLowRamDevice ?: false) || info.lowMemory
    } catch (e: Exception) {
        false
    }
    val highContrast = try {
        // Hidden API (no public Settings.Secure constant) — the stable
        // AOSP key for the "High contrast text" accessibility setting.
        Settings.Secure.getInt(
            resolver, "accessibility_high_text_contrast_enabled", 0,
        ) == 1
    } catch (e: Exception) {
        false
    }
    val reduceMotion = try {
        Settings.Global.getFloat(
            resolver, Settings.Global.TRANSITION_ANIMATION_SCALE, 1f,
        ) == 0f
    } catch (e: Exception) {
        false
    }
    return MaterialSignals(
        crossWindowBlurEnabled = crossBlur,
        disableWindowBlurs = noWinBlur,
        powerSave = powerSave,
        thermalSevere = thermalSevere,
        lowMemory = lowMemory,
        highContrastText = highContrast,
        reduceMotion = reduceMotion,
        apiLevel = android.os.Build.VERSION.SDK_INT,
    )
}

/** Tier resolution: blur-off / transparency-reduced -> OPAQUE (degradation). */
fun resolveTier(signals: MaterialSignals, forceOpaque: Boolean): MaterialTier {
    if (forceOpaque) return MaterialTier.OPAQUE
    if (!signals.crossWindowBlurEnabled || signals.disableWindowBlurs) return MaterialTier.OPAQUE
    if (signals.powerSave || signals.thermalSevere || signals.lowMemory || signals.highContrastText) {
        return MaterialTier.REDUCED
    }
    return MaterialTier.FULL
}

/** Dialogs / sheets: Window.setBackgroundBlurRadius (80 px, plan S3). */
const val DIALOG_BLUR_RADIUS_PX = 80

/** Bright-content dimming: scrim under the glass when dock-zone luminance is high. */
const val DIM_LUMINANCE_THRESHOLD = 0.55f
const val DIM_SCRIM_ALPHA = 0.35f

/** The dock's arched top edge, shared by the clip AND the glass shape (D-S29). */
fun arcSagittaDp(chord: androidx.compose.ui.unit.Dp, radius: androidx.compose.ui.unit.Dp): androidx.compose.ui.unit.Dp {
    val r = radius.value
    val half = chord.value / 2f
    require(half < r) { "chord $chord too wide for radius $radius" }
    return (r - kotlin.math.sqrt(r * r - half * half)).dp
}

/** Drop of the true-circle arc below its apex at [offsetFromCenterPx] from the centre. */
fun arcDropPx(offsetFromCenterPx: Float, radiusPx: Float): Float {
    val r = radiusPx
    val x = offsetFromCenterPx.coerceIn(-r, r)
    return r - kotlin.math.sqrt(r * r - x * x)
}

/** Sagitta of the true-circle arc over a chord [chordPx] wide (== drop at the chord end). */
fun arcSagittaPx(chordPx: Float, radiusPx: Float): Float =
    arcDropPx(chordPx / 2f, radiusPx)

/**
 * Start angle / sweep (degrees, Android canvas convention: 0 = 3 o'clock,
 * positive = clockwise) of the top arc over [chordPx] at radius [radiusPx].
 * Verified by hand: 411dp chord -> start 211.1 sweep 117.8; 387dp chord ->
 * start 216.3 sweep 107.5 (both pass through 270 = 12 o'clock, the apex).
 */
fun arcTopAngles(chordPx: Float, radiusPx: Float): Pair<Float, Float> {
    val sagitta = arcSagittaPx(chordPx, radiusPx)
    val start = Math.toDegrees(
        kotlin.math.atan2((sagitta - radiusPx).toDouble(), (-chordPx / 2f).toDouble()),
    ).toFloat().let { if (it < 0f) it + 360f else it }
    val end = Math.toDegrees(
        kotlin.math.atan2((sagitta - radiusPx).toDouble(), (chordPx / 2f).toDouble()),
    ).toFloat().let { if (it < 0f) it + 360f else it }
    return start to (end - start)
}

/**
 * Path of the dock's top edge: the true 880dp-radius circle over the
 * full width, apex at y=0, ends at y=sagitta. The indicator line, the
 * dock clip, and the Pocket's bottom edge are ALL drawn from this one
 * function. Whether the Pocket's bottom edge actually meets the dock's
 * top edge in the LAID-OUT section is asserted on the laid-out rects
 * (S46WiredTest + the Diagnostics POCKET-LAYOUT line, S4.6) — the
 * S4.5 shared-coordinate test pinned the arc functions given an
 * assumed dock top and still missed the ~11dp laid-out gap the S4.5
 * device frame showed, and the S4.2/S4.4 "0px by construction" claims
 * were wrong twice before that. The device frame is the real proof.
 * (ArcGeometryTest pins the numbers: 411dp chord -> 24.33dp sagitta.)
 */
fun arcTopPath(size: androidx.compose.ui.geometry.Size, radiusPx: Float): Path {
    val sagitta = arcSagittaPx(size.width, radiusPx)
    val (start, sweep) = arcTopAngles(size.width, radiusPx)
    return Path().apply {
        moveTo(0f, sagitta)
        arcTo(
            rect = androidx.compose.ui.geometry.Rect(
                size.width / 2f - radiusPx, 0f,
                size.width / 2f + radiusPx, 2f * radiusPx,
            ),
            startAngleDegrees = start,
            sweepAngleDegrees = sweep,
            forceMoveTo = false,
        )
    }
}

/**
 * Point on the dock's top edge at fraction [t] (0 = left end, 0.5 =
 * apex, 1 = right end), in dock-local coords (apex y=0). The arc-line
 * tick is placed with this — same circle as the clip, so the tick sits
 * exactly on the edge.
 */
fun arcPointAt(chordPx: Float, radiusPx: Float, t: Float): androidx.compose.ui.geometry.Offset {
    val (start, sweep) = arcTopAngles(chordPx, radiusPx)
    val angle = Math.toRadians((start + t.coerceIn(0f, 1f) * sweep).toDouble())
    return androidx.compose.ui.geometry.Offset(
        chordPx / 2f + radiusPx * kotlin.math.cos(angle).toFloat(),
        radiusPx + radiusPx * kotlin.math.sin(angle).toFloat(),
    )
}

/**
 * The dock's arched top edge as a Shape: a TRUE circle of [radiusPx],
 * not the old quadratic bezier. The sagitta is derived from the actual
 * width (880dp radius -> ~24dp over the full-width 411dp chord), so
 * the token and the drawn curve can never disagree again (S4.1 audit
 * §3.3: the 16dp token and the 240dp token described different curves).
 * The shape is a BAR, not a lens: the top edge is the shallow arc and
 * the sides drop STRAIGHT down from the arc ends to a FLAT bottom, so
 * the dock holds the full 68dp bar height at the screen edges (square
 * bottom corners, flush to the screen bottom) — it never tapers to
 * thin pointed tips. ArcGeometryTest pins the edge height.
 */
class RosieArcShape(private val radiusPx: Float) : Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = arcTopPath(size, radiusPx).apply {
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        return Outline.Generic(path)
    }
}

/**
 * The Pocket as an arc BAND (S4.2, audit R2): top edge AND bottom edge
 * are the same 880dp circle. S4.5 (S4.4 diagnosis, pinned arithmetic):
 * the bottom circle is shifted down by bandPx + sagitta — NOT by
 * bandPx (68dp), which was the bug: with a bandPx shift the bottom
 * apex sat at pocketTop + 68dp while the dock's top apex sat at
 * pocketTop + 89.54dp, a full sagitta of grass at every x. With the
 * bandPx + sagitta shift the bottom apex lands on the dock's top apex
 * (S4.6: the Pocket strip is laid out at the top of the shared section
 * Box with its full drawn height bandPx + 2 × sagitta, and the dock is
 * placed at bandPx + sagitta below it — one explicit placement, no
 * overflow, no −sagitta dock offset; an offset of −sagitta on the dock
 * would put its apex at bandPx and re-open exactly the same sagitta
 * gap, so there is deliberately no such offset). The band's drawn
 * height is therefore bandPx + 2 × sagitta. Whether the arcs meet in
 * the laid-out section is asserted on the laid-out rects (S46WiredTest
 * + Diagnostics POCKET-LAYOUT line) — the measured deviation is
 * reported, never a construction claim.
 */
class RosieArcBandShape(private val radiusPx: Float, private val bandPx: Float) : Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val sagitta = arcSagittaPx(size.width, radiusPx)
        // Bottom edge: the same circle shifted down by bandPx + sagitta
        // — its centre is at (w/2, bandPx + sagitta + R), so from the
        // right end back to the left end the sweep is negative
        // (counter-clockwise through the top of that circle, i.e.
        // through y=bandPx + sagitta at the centre).
        val bottomStart = Math.toDegrees(
            kotlin.math.atan2((sagitta - radiusPx).toDouble(), (size.width / 2f).toDouble()),
        ).toFloat().let { if (it < 0f) it + 360f else it }
        val bottomEnd = Math.toDegrees(
            kotlin.math.atan2((sagitta - radiusPx).toDouble(), (-size.width / 2f).toDouble()),
        ).toFloat().let { if (it < 0f) it + 360f else it }
        val path = arcTopPath(size, radiusPx).apply {
            lineTo(size.width, bandPx + 2f * sagitta)
            arcTo(
                rect = androidx.compose.ui.geometry.Rect(
                    size.width / 2f - radiusPx, bandPx + sagitta,
                    size.width / 2f + radiusPx, bandPx + sagitta + 2f * radiusPx,
                ),
                startAngleDegrees = bottomStart,
                sweepAngleDegrees = bottomEnd - bottomStart,
                forceMoveTo = false,
            )
            close()
        }
        return Outline.Generic(path)
    }
}

/**
 * S4.5 shared-coordinate helpers for the Pocket/dock gate. Both take
 * x as the offset from the chord centre, in px.
 *
 * pocketBottomArcYPx: y of the Pocket's bottom edge in Pocket-local
 * coords (Pocket top = 0). The bottom arc's apex sits at
 * bandPx + sagitta, and it drops by arcDropPx(x) away from the centre.
 *
 * dockTopArcYPx: y of the dock's top edge in the SAME shared coords,
 * given [dockTopYPx] = the dock box's top in those coords. In the
 * S4.5 layout the Pocket's layout height is bandPx + sagitta and the
 * dock follows it with no offset, so dockTopYPx = bandPx + sagitta
 * and the two functions must agree at every x — that is the test.
 */
fun pocketBottomArcYPx(xFromCentrePx: Float, chordPx: Float, radiusPx: Float, bandPx: Float): Float {
    val sagitta = arcSagittaPx(chordPx, radiusPx)
    return bandPx + sagitta + arcDropPx(xFromCentrePx, radiusPx)
}

fun dockTopArcYPx(xFromCentrePx: Float, radiusPx: Float, dockTopYPx: Float): Float =
    dockTopYPx + arcDropPx(xFromCentrePx, radiusPx)

/**
 * S4.4 — the Haze glass shape for the dock AND the Pocket. It MUST be a
 * RECTANGLE: RoundedCornerShape(0.dp), all four corners 0dp.
 *
 * Why this function exists (the S4.3 lesson): the S4.3 geometry test
 * pinned only the CLIP's arithmetic (RosieArcShape: arc top + straight
 * sides + flat bottom), while the Haze glass shape was
 * RoundedCornerShape(50). Haze only draws its background/blur INSIDE
 * the shape it is given, so the visible outline is the intersection
 * clip ∩ Haze shape — and the dock's bottom corners rendered rounded
 * 50dp on Robert's phone while every test passed. The clip can only
 * remove, never add: with a rectangular glass shape the clip defines
 * the ENTIRE visible outline (arc top, vertical sides, flat bottom,
 * square corners). ArcGeometryTest.dockGlassShapeIsRectangular pins
 * this shape; the Pocket wears the same style (dockGlassStyle), so one
 * shape covers both.
 */
fun dockGlassShape(): RoundedCornerShape = RoundedCornerShape(0.dp)

/** The dock + Pocket glass style: the same material as before, with the
 * rectangular Haze shape (see dockGlassShape). Null for OPAQUE tier. */
fun dockGlassStyle(dark: Boolean, tier: MaterialTier): GlassStyle? =
    rosieGlassStyle(dark, tier, dockGlassShape())

/**
 * Phone pill glass (D-S30 / mock `.dock .centre`): the SAME dock
 * material, slightly more blur (24dp light / 22dp dark), tint alpha
 * 0.72 light / 0.88 dark, capsule shape, thin white border drawn by the
 * caller. NEVER a blue fill. Null for OPAQUE tier (caller falls back
 * to the Tier-3 fill). The S4.2 pill removal ("no separate capsule")
 * was the wrong read of the mock: the mock HAS a subtle frost pill.
 */
fun rosiePhonePillStyle(dark: Boolean, tier: MaterialTier): GlassStyle? {
    if (tier == MaterialTier.OPAQUE) return null
    val reduced = tier == MaterialTier.REDUCED
    return if (!dark) {
        GlassStyle.clear.then {
            tint(RosieTokens.PEARL.copy(alpha = if (reduced) 0.82f else 0.72f))
            shape(RoundedCornerShape(50))
            optics {
                copy(
                    refractionStrength = 0.40f,
                    refractionHeightFraction = 0.15f,
                    blurRadius = OpticalSizeValue.Fixed(if (reduced) 12.dp else 24.dp),
                )
            }
            specularIntensity(0.48f)
            hovered { lightingIntensity(0f); scale(1f) }
            focused { lightingIntensity(0f); scale(1f) }
            pressed { lightingIntensity(0f); scale(1f) }
        }
    } else {
        GlassStyle.clear.then {
            tint(RosieTokens.FLINT.copy(alpha = if (reduced) 0.94f else 0.88f))
            shape(RoundedCornerShape(50))
            optics {
                copy(
                    refractionStrength = 0.45f,
                    refractionHeightFraction = 0.15f,
                    blurRadius = OpticalSizeValue.Fixed(if (reduced) 11.dp else 22.dp),
                )
            }
            specularIntensity(0.42f)
            edgeShadow(Color.Black.copy(alpha = 0.25f))
            ambientResponse(0.22f)
            contrast(0.12f)
            whitePoint(-0.18f)
            chromaMultiplier(1f)
            hovered { lightingIntensity(0f); scale(1f) }
            focused { lightingIntensity(0f); scale(1f) }
            pressed { lightingIntensity(0f); scale(1f) }
        }
    }
}

/**
 * The Rosie glass style for one surface. Returns null for OPAQUE — the
 * caller must use the Tier-3 fallback fill instead (and say so).
 * [shape] is the glass shape: Haze 2.1.0's `shape()` takes a
 * RoundedCornerShape ONLY (verified against the 2.1.0 AAR — there is no
 * general-Shape overload), so the dock/pocket pass dockGlassShape()
 * (a rectangle, 0dp corners — S4.4; the VISIBLE outline is the arc
 * clip, RosieArcShape) and the drawer sheet passes
 * RoundedCornerShape(0). The glass's own refraction band therefore
 * follows a rectangle inside the arc clip, not the arc itself — that
 * Haze limitation STANDS (no API to fix it). What S4.2 changes: the
 * VISIBLE rim is now drawn by hand as a light stroke following the
 * true arc (see RosieDock / PocketStrip in HomeScreen.kt), so the rim
 * the eye sees follows the arc even though Haze's internal refraction
 * band does not. The drawer sheet is full-bleed: RoundedCornerShape(0).
 */
fun rosieGlassStyle(dark: Boolean, tier: MaterialTier, shape: RoundedCornerShape): GlassStyle? {
    if (tier == MaterialTier.OPAQUE) return null
    val reduced = tier == MaterialTier.REDUCED
    return if (!dark) {
        GlassStyle.clear.then {
            tint(RosieTokens.PEARL.copy(alpha = if (reduced) 0.75f else 0.60f))
            shape(shape)
            optics {
                copy(
                    refractionStrength = 0.40f,
                    refractionHeightFraction = 0.15f,
                    blurRadius = OpticalSizeValue.Fixed(if (reduced) 10.dp else 20.dp),
                )
            }
            specularIntensity(0.48f)
            // Interaction lighting DISABLED: highlight must not chase the finger.
            hovered { lightingIntensity(0f); scale(1f) }
            focused { lightingIntensity(0f); scale(1f) }
            pressed { lightingIntensity(0f); scale(1f) }
        }
    } else {
        GlassStyle.clear.then {
            tint(RosieTokens.FLINT.copy(alpha = if (reduced) 0.90f else 0.82f))
            shape(shape)
            optics {
                copy(
                    refractionStrength = 0.45f,
                    refractionHeightFraction = 0.15f,
                    blurRadius = OpticalSizeValue.Fixed(if (reduced) 9.dp else 18.dp),
                )
            }
            // Legacy-dark overrides (Haze docs: reproduce the former dark
            // Clear response — Clear uses its light response otherwise).
            specularIntensity(0.42f)
            edgeShadow(Color.Black.copy(alpha = 0.25f))
            ambientResponse(0.22f)
            contrast(0.12f)
            whitePoint(-0.18f)
            chromaMultiplier(1f)
            hovered { lightingIntensity(0f); scale(1f) }
            focused { lightingIntensity(0f); scale(1f) }
            pressed { lightingIntensity(0f); scale(1f) }
        }
    }
}

/** Drawer sheet glass: same material, full-bleed rectangle shape. */
fun rosieDrawerStyle(dark: Boolean, tier: MaterialTier): GlassStyle? =
    rosieGlassStyle(dark, tier, RoundedCornerShape(0.dp))

/** One-line summary for the diagnostics screen and the log. */
fun styleSummary(dark: Boolean, tier: MaterialTier): String = when (tier) {
    MaterialTier.OPAQUE -> "Tier-3 fallback fill (OPAQUE — degradation, not the material)"
    MaterialTier.FULL -> if (!dark) {
        "GlassStyle.clear, blur 20dp, tint pearl #F4F7FA a0.60, rim 0.40, specular 0.48, lighting OFF"
    } else {
        "GlassStyle.clear + legacy-dark, blur 18dp, tint Flint #161616 a0.82, rim 0.45, specular 0.42, lighting OFF"
    }
    MaterialTier.REDUCED -> if (!dark) {
        "GlassStyle.clear, blur 10dp (halved), tint pearl #F4F7FA a0.75, rim 0.40, specular 0.48, lighting OFF"
    } else {
        "GlassStyle.clear + legacy-dark, blur 9dp (halved), tint Flint #161616 a0.90, rim 0.45, specular 0.42, lighting OFF"
    }
}

/**
 * Average relative luminance (0..1) of the wallpaper behind the dock:
 * the bottom 92dp band of the visible crop (the dock's own height:
 * 68dp bar + ~24dp arc rise, S4.3). [shiftPx] is the clamped
 * horizontal parallax shift (0..bitmapWidth-screenWidth); the dock zone
 * is unshifted vertically because the wallpaper is drawn 1:1 in px and
 * exactly screen-height tall. Sampled on a coarse grid — cheap enough to
 * run when the wallpaper or the page bucket changes, never per frame.
 */
fun dockZoneLuminance(
    bitmap: Bitmap,
    shiftPx: Float,
    screenWidthPx: Float,
    density: Float,
): Float {
    val dockHeightPx = (92f * density).toInt().coerceAtLeast(1)
    val y0 = (bitmap.height - dockHeightPx).coerceAtLeast(0)
    val x0 = shiftPx.toInt().coerceIn(0, (bitmap.width - 1).coerceAtLeast(0))
    val x1 = (x0 + screenWidthPx.toInt()).coerceAtMost(bitmap.width)
    if (x1 <= x0 || bitmap.height <= y0) return 0f
    var sum = 0.0
    var count = 0
    var y = y0
    while (y < bitmap.height) {
        var x = x0
        while (x < x1) {
            val pixel = bitmap.getPixel(x, y)
            val r = android.graphics.Color.red(pixel) / 255.0
            val g = android.graphics.Color.green(pixel) / 255.0
            val b = android.graphics.Color.blue(pixel) / 255.0
            sum += 0.2126 * r + 0.7152 * g + 0.0722 * b
            count++
            x += 32
        }
        y += 32
    }
    return if (count == 0) 0f else (sum / count).toFloat()
}
