package com.rosie.home.spike

/**
 * S0 SPIKE — P7: Haze token→style mapping + S0 token table.
 *
 * PROPOSED values only — nothing here is locked; Robert has not decided
 * the open variances. Lab "%" tokens are incommensurable across labs
 * (Hybrid specular 60% renders as a ~54%-alpha hard top line; Dark
 * specular 45% renders as a 115° diagonal wash at 9% alpha), and neither
 * lab actually refracts anything — both fake rim/specular with borders,
 * insets and gradients. So every row states its lab→dp conversion.
 *
 * Unit rule (plan §3.1): lab px are CSS px on a 360 px-wide web phone;
 * the 10a is 1080×2424 (density ~2.625, 420 dpi bucket). A lab value in
 * px converts to dp as px × (360 / 1080) × density… in practice the
 * honest conversion is px_lab × 3 (web-phone scale) ÷ density 2.625 ≈
 * px_lab × 1.14 dp — i.e. lab px ≈ dp at this size, within rounding.
 * Radii were therefore taken ≈1:1 (lab 24 px → 24 dp) and blur was
 * PROVEN by the experiment's 12/20/28 dp sweep (20 dp chosen), not by
 * arithmetic. Where the labs disagree, the row names both values and
 * the PROPOSED pick, with the reason.
 */
object TokenTable {

    data class TokenRow(
        val token: String,
        val labValue: String,
        val proposedDp: String?,
        val proposedAlpha: String?,
        val conversion: String,
    )

    data class HazeRow(
        val surface: String,
        val glassStyle: String,
        val optics: String,
        val tint: String,
        val pointerResponse: String,
    )

    val rows = listOf(
        TokenRow(
            "dock arc radius", "lab: flush arc band, no number",
            "240dp", "—",
            "PROPOSED: radius 240dp on a 360dp-wide phone gives sagitta " +
                "≈16dp (sagitta = R − √(R² − (w/2)²) = 240 − √(240²−180²) " +
                "≈ 16dp). Matches the 2011 reference arc by eye; the " +
                "number is a proposal for the frame test, not a lab value.",
        ),
        TokenRow(
            "dock arc sagitta", "lab: shallow arch, no number",
            "16dp", "—",
            "Derived from the 240dp radius above (same formula). Dock and " +
                "indicator SHARE radius + sagitta (D-S29).",
        ),
        TokenRow(
            "dock bar height", "2.2 device-proven 180px / 1.2× icon",
            "68dp", "—",
            "Icon 56dp + 2×6dp = 68dp ≈ 1.21× icon (plan §4). Lab px " +
                "≈ dp at 10a density (see header). Proven on device in 2.2.",
        ),
        TokenRow(
            "dock corner / capsule", "Hybrid 24px / Dark 20px",
            "24dp light / 20dp dark", "—",
            "Lab px taken ≈1:1 as dp (header rule). Flush-bottom arc band " +
                "supersedes 'full capsule' (plan §3.1).",
        ),
        TokenRow(
            "blur radius (light)", "lab blur 20px",
            "20dp", "—",
            "PROVEN by the experiment sweep (12/20/28dp): 20dp passed " +
                "60.18px edge / 0.105 checker (case A). Not arithmetic.",
        ),
        TokenRow(
            "blur radius (dark)", "lab blur 18px",
            "18dp", "—",
            "Dark Lab 18px ≈ 18dp (header rule); unproven on device — " +
                "dark frames still owed.",
        ),
        TokenRow(
            "frost (light)", "lab frost 60%",
            "—", "0.60",
            "Lab frost % is a CSS overlay alpha on the lab mock; carried " +
                "as the pearl tint alpha 0.60 in GlassStyle.clear tint. " +
                "Proven legible in experiment case A / T1-FIXED.",
        ),
        TokenRow(
            "frost (dark)", "Dark Lab frost 82% (Hybrid dark 66% superseded)",
            "—", "0.82",
            "Dark Lab wins (dedicated lab, D-S9). Hybrid Lab dark section " +
                "66% is superseded. Unproven on device.",
        ),
        TokenRow(
            "rim refraction (light)", "lab rim 46%",
            "edge band only", "0.46 equiv",
            "NO arithmetic conversion exists: rim % is a CSS border/inset " +
                "alpha, GlassOptics.refractionStrength is a 0–1 float. " +
                "PROPOSED mapping: refractionStrength 0.40, " +
                "refractionHeightFraction 0.15 (experiment §7 start). " +
                "Pick by side-by-side frame, not by math.",
        ),
        TokenRow(
            "rim refraction (dark)", "lab rim 50%",
            "edge band only", "0.50 equiv",
            "Same incommensurability. PROPOSED refractionStrength 0.45, " +
                "height fraction 0.15. Frame-proven in S0, not asserted.",
        ),
        TokenRow(
            "specular (light)", "lab specular 60% / research 'Haze 0.48'",
            "—", "0.48",
            "Three incompatible scales (lab 60%, Haze default 0.48, Dark " +
                "45%→9% wash). PROPOSED: specularIntensity 0.48 (Haze " +
                "default, experiment §7 start), interaction lighting " +
                "DISABLED (lightingIntensity 0, scale 1) so the highlight " +
                "never chases the finger. Rest-vs-pressed frames prove it.",
        ),
        TokenRow(
            "specular (dark)", "lab specular 45% (JS field; CSS renders 50%)",
            "—", "0.42",
            "Lab's own 45%-vs-50% conflict resolved to the JS field 45% " +
                "as the token; PROPOSED Haze specularIntensity 0.42 " +
                "(legacy-dark override per Haze docs). Frame-proven in S0.",
        ),
        TokenRow(
            "pearl tint (light)", "rgb(244,247,250)",
            "—", "0.60",
            "Fixed pearl tint (T1-FIXED adopted unless Robert picks " +
                "SEED/MIX). NOT a WallpaperColors seed — seeds yield " +
                "colours, not rgb(244,247,250).",
        ),
        TokenRow(
            "Flint surface (dark)", "rgb(22,22,22) rendered (D-S9)",
            "—", "1.00",
            "Rendered Flint value. The strip/CSS rgb(35,36,37) is " +
                "superseded. Blacks allowed in dark only.",
        ),
        TokenRow(
            "page behind", "#0a0a0b vs #0b0b0c — OPEN, 1pt apart",
            "—", "1.00",
            "PROPOSED pick: #0a0a0b (darker of the two; matches Flint " +
                "surface direction). Reason: 1pt apart is below the " +
                "just-noticeable difference on the 10a panel; pick the " +
                "darker so the page never reads lighter than the dock. " +
                "Robert has NOT decided this — proposal only.",
        ),
        TokenRow(
            "type: flip-clock digits", "labs 34px/40px digits; plan 56–72sp",
            "56sp", "—",
            "Plan §3 clock 56–72sp wins over lab CSS px (34px ≈ 39sp at " +
                "10a density — too small for a hero clock). PROPOSED 56sp " +
                "as the floor; S4 validates legibility on device.",
        ),
        TokenRow(
            "type: title / body / label", "plan 22sp / 14–16sp / 11–12sp",
            "22sp / 15sp / 11sp", "—",
            "Plan values adopted as proposed; no lab contradicts them. " +
                "Midpoints of the plan ranges.",
        ),
        TokenRow(
            "Mail orange (open variance)", "#f08c1e Icons / #f28c28 Dark / #f08a1d Hybrid",
            "—", "1.00",
            "PROPOSED pick: #f08c1e (Icons Lab — the canonical icon " +
                "source; plan §3.1 says the Icons Lab is canonical for " +
                "icons). The other two differ by ≤2 in one channel — " +
                "invisible on device. Robert has NOT decided.",
        ),
        TokenRow(
            "Internet blue (open variance)", "Icons #1b83c4 / Dark #2e7fc2 / Hybrid outline #1b83c4",
            "—", "1.00",
            "PROPOSED pick: #1b83c4 (accent, D-S6 — the only accent blue, " +
                "both themes). Dark #2e7fc2 is a lighter variant of the " +
                "same hue; superseded by D-S6. Robert has NOT decided the " +
                "Internet-blue variance separately.",
        ),
        TokenRow(
            "deep accent (open variance)", "#0f6396 proposed vs #14679c",
            "—", "1.00",
            "PROPOSED pick: #0f6396 (Hybrid Lab deep variant). #14679c " +
                "is the same hue 7% lighter — indistinguishable on the " +
                "10a. Robert has NOT decided.",
        ),
        TokenRow(
            "Photos mountain (open)", "green #3d9e50 (Dark Lab) vs blue",
            "—", "1.00",
            "PROPOSED pick: green #3d9e50 (Dark Lab mountains are green; " +
                "#57a8e8 is the Internet globe rim, not the mountains — " +
                "plan §3.1). Sun + green mountains, no flower (D-S13). " +
                "Robert has NOT decided.",
        ),
        TokenRow(
            "Photos gold (open)", "#d99a2b vs #d9a441",
            "—", "1.00",
            "PROPOSED pick: #d99a2b (Icons Lab value). #d9a441 is 5% " +
                "lighter in red — invisible on device. Robert has NOT decided.",
        ),
        TokenRow(
            "Calendar red / Calculator orange", "Calendar #e23b3b; Calculator orange equals key",
            "—", "1.00",
            "Adopted as proposed from plan §3.1 (no cross-lab variance " +
                "recorded for these two). Calculator orange: use Mail " +
                "orange #f08c1e for the equals key — one orange in the set.",
        ),
        TokenRow(
            "drawer sheet top radius", "plan 28dp top",
            "28dp", "—",
            "Plan §3.1 value; no lab contradicts. Proposed as-is.",
        ),
        TokenRow(
            "clock tile radius", "plan 24–28dp",
            "24dp", "—",
            "Floor of the plan range; flip tiles read better tighter. " +
                "Proposed.",
        ),
        TokenRow(
            "cards / small controls radius", "plan 16–20dp / 16dp continuous",
            "18dp / 16dp", "—",
            "Midpoint / plan value. Proposed.",
        ),
    )

    /** Haze mapping — resolves the §3.2 mismatches explicitly. */
    val hazeRows = listOf(
        HazeRow(
            "dock",
            "GlassStyle.clear (NOT regular — regular fully diffuses " +
                "large centres, the opposite of the lab's legible frosted centre)",
            "refractionStrength 0.40, refractionHeightFraction 0.15, " +
                "blurRadius Fixed(20dp)",
            "pearl rgb(244,247,250) alpha 0.60",
            "DISABLED: hovered/focused/pressed { lightingIntensity(0f); scale(1f) } — highlight must not chase the finger",
        ),
        HazeRow(
            "pocket",
            "GlassStyle.clear, same as dock",
            "same optics as dock (one material, one HazeState per screen)",
            "pearl rgb(244,247,250) alpha 0.60",
            "DISABLED (same as dock)",
        ),
        HazeRow(
            "indicator",
            "no glass — accent line, not a surface",
            "n/a — drawn as a stroked path sharing the dock's arc " +
                "(radius 240dp, sagitta 16dp), flush with the dock top, zero gap (D-S29)",
            "accent #1b83c4, 2dp stroke",
            "n/a — indication only, never a scrubber",
        ),
        HazeRow(
            "dock (dark)",
            "GlassStyle.clear + legacy-dark overrides (Clear uses its " +
                "light response in both appearances — do NOT use as-is in dark)",
            "refractionStrength 0.45, blurRadius Fixed(18dp), " +
                "specularIntensity 0.42, darker edge/ambient per Haze docs",
            "Flint rgb(22,22,22) base",
            "DISABLED (same as light)",
        ),
        HazeRow(
            "dimming layer (bright content)",
            "Clear's 0.7dp black outline + 1dp light band are NOT the " +
                "lab rim — Haze 2.1.0 has NO edgeOutline API (arrives " +
                "post-2.1.0), so the outline cannot be removed in code",
            "35% dark dimming layer over bright content (plan §3.2) " +
                "applied as a translucent black scrim under the glass " +
                "when the wallpaper luminance behind the dock is high",
            "black alpha 0.35, conditional on bright content",
            "n/a",
        ),
    )
}
