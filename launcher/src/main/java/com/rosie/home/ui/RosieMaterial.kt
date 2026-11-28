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
class RosieArcShape(private val sagittaPx: Float) : Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = Path().apply {
            moveTo(0f, sagittaPx)
            quadraticBezierTo(size.width / 2f, -sagittaPx, size.width, sagittaPx)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        return Outline.Generic(path)
    }
}

/**
 * The Rosie glass style for one surface. Returns null for OPAQUE — the
 * caller must use the Tier-3 fallback fill instead (and say so).
 * [shape] is the glass shape: Haze 2.1.0's `shape()` takes a
 * RoundedCornerShape ONLY (verified against the 2.1.0 AAR — there is no
 * general-Shape overload), so the dock/pocket use RoundedCornerShape(50)
 * exactly as the spike and the experiment did, while the VISIBLE outline
 * is the arc clip (RosieArcShape). The glass's own refraction band
 * therefore follows a rounded rect inside the arc clip, not the arc
 * itself — recorded honestly here; the device frame will show whether
 * the rim reads right. The drawer sheet is full-bleed: RoundedCornerShape(0).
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

/** Phone pill: same family as the dock glass, slightly more blur (S0 P7). */
fun rosiePillStyle(dark: Boolean, tier: MaterialTier): GlassStyle? {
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
 * the bottom 84dp band of the visible crop. [shiftPx] is the clamped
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
    val dockHeightPx = (84f * density).toInt().coerceAtLeast(1)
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
