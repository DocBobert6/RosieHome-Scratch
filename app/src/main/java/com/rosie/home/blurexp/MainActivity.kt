package com.rosie.home.blurexp

import android.app.Activity
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AColor
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import android.view.PixelCopy
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeFeatureFlags
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.OpticalSizeValue
import dev.chrisbanes.haze.glass.hazeGlass
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import androidx.compose.material3.Text
import kotlin.math.roundToInt

// Experiment plan: WALLPAPER_BLUR_EXPERIMENT.md (2026-11-28).
// One screen, one Activity. Modes switch on screen; no rebuild/reinstall.
// Same layout in every mode — only the background source and the blur
// mechanism change, so the pixel comparison is fair.

private const val TAG = "BlurExp"

/** Fixed pearl tint, plan D-S9 / §6: rgb(244,247,250), lab frost alpha 60%. */
private val PEARL = Color(244, 247, 250)
private const val PEARL_ALPHA = 0.6f

private enum class ExpMode(val label: String) {
    A("A"),
    B1("B1"),
    B2("B2"),
    C1("C1"),
    C2("C2"),
    C3("C3"),
    D("D"),
    T1("T1"),
    E("E"),
}

private enum class WallpaperChoice { W1, W2 }
private enum class TintVariant { FIXED, SEED, MIX }

private val ExpMode.isC: Boolean get() = this == ExpMode.C1 || this == ExpMode.C2 || this == ExpMode.C3
private val ExpMode.isHazeDock: Boolean
    get() = this == ExpMode.A || this == ExpMode.B1 || this == ExpMode.B2 ||
        this == ExpMode.D || this == ExpMode.T1
/** Modes where the app draws its own wallpaper image (Haze source exists). */
private val ExpMode.isDrawnWallpaper: Boolean get() = this == ExpMode.A || this == ExpMode.T1

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dProbe = probeBackdropRenderEffect()
        Log.i(TAG, "D-PROBE $dProbe SDK=${Build.VERSION.SDK_INT} REL=${Build.VERSION.RELEASE} FP=${Build.FINGERPRINT}")
        setContent { BlurExpApp(activity = this, dProbe = dProbe) }
    }
}

/**
 * Case D gate (§4.4): the single documented reflection probe in this app.
 * Returns FOUND or MISSING. No compileSdk 37.2 build is attempted: AGP 9.5
 * documents API 37.0 as its maximum supported level, so a 37.2 platform
 * build is not available from this toolchain — recorded here verbatim, and
 * the probe is the evidence instead.
 */
private fun probeBackdropRenderEffect(): String {
    return try {
        val method = Class.forName("android.graphics.RenderNode")
            .getMethod("setBackdropRenderEffect", android.graphics.RenderEffect::class.java)
        "FOUND $method"
    } catch (e: Exception) {
        "MISSING (${e.javaClass.simpleName})"
    }
}

@OptIn(ExperimentalHazeApi::class)
@Composable
private fun BlurExpApp(activity: Activity, dProbe: String) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val scope = rememberCoroutineScope()
    val wm = remember { context.getSystemService(Activity.WALLPAPER_SERVICE) as WallpaperManager }
    val windowManager = remember { context.getSystemService(Activity.WINDOW_SERVICE) as WindowManager }
    val powerManager = remember { context.getSystemService(Activity.POWER_SERVICE) as PowerManager }

    val hazeState = rememberHazeState()

    // --- state -------------------------------------------------------------
    var mode by remember { mutableStateOf(ExpMode.A) }
    var wallpaper by remember { mutableStateOf(WallpaperChoice.W1) }
    var radiusA by remember { mutableStateOf(20.dp) }
    var radiusC by remember { mutableStateOf(80) } // px, AOSP frosted ≈ 80
    var tintVariant by remember { mutableStateOf(TintVariant.FIXED) }
    var offsetFrac by remember { mutableStateOf(0f) } // 0..0.5 pane
    var logVisible by remember { mutableStateOf(true) }
    var pressedDock by remember { mutableStateOf(false) }
    var dockRect by remember { mutableStateOf<Rect?>(null) }
    var crossBlur by remember { mutableStateOf(false) }
    var batterySaver by remember { mutableStateOf(false) }
    var colorsLine by remember { mutableStateOf("WC ?") }
    var setWpResult by remember { mutableStateOf<String?>(null) }
    var eSummary by remember { mutableStateOf<String?>(null) }

    // --- bitmaps -----------------------------------------------------------
    val w1Bitmap = remember { WallpaperPattern.generateW1() }
    val w2Bitmap = remember {
        BitmapFactory.decodeResource(context.resources, R.drawable.w2_photo)
    }
    val currentBitmap: Bitmap = if (wallpaper == WallpaperChoice.W1) w1Bitmap else w2Bitmap

    // T1 seed colour: from the bitmap Rosie itself draws (mode A), not from
    // the system wallpaper — E2's system colours feed the same question for
    // the system-wallpaper modes, but the seed tint in mode A must match
    // the wallpaper actually on screen.
    val seedColor: Color? = remember(wallpaper) {
        try {
            // WallpaperColors.getPrimaryColor() returns android.graphics.Color
            // (not Int) — toArgb() bridges it to Compose Color.
            WallpaperColors.fromBitmap(currentBitmap)?.primaryColor?.let { Color(it.toArgb()) }
        } catch (e: Exception) {
            Log.w(TAG, "fromBitmap failed: $e")
            null
        }
    }
    val tintColor: Color = when (tintVariant) {
        TintVariant.FIXED -> PEARL.copy(alpha = PEARL_ALPHA)
        TintVariant.SEED -> (seedColor ?: PEARL).copy(alpha = PEARL_ALPHA)
        TintVariant.MIX -> mixColors(PEARL, seedColor ?: PEARL).copy(alpha = PEARL_ALPHA)
    }

    // --- Haze style (plan §7 starting point) -------------------------------
    // GlassStyle.clear (NOT regular: regular fully diffuses large surfaces).
    // Rim-only refraction via optics copy; specular 0.48; interaction
    // lighting disabled with explicit no-op responses (lighting 0, scale 1);
    // black outline removed (labs' rim is a light refraction, not a ring).
    val glassStyle = remember(radiusA, tintColor) {
        GlassStyle.clear.then {
            tint(tintColor)
            shape(RoundedCornerShape(50))
            optics {
                copy(
                    refractionStrength = 0.4f,
                    refractionHeightFraction = 0.15f,
                    blurRadius = OpticalSizeValue.Fixed(radiusA),
                )
            }
            specularIntensity(0.48f)
            // No edgeOutline call: Haze 2.1.0 has no edgeOutline API (it
            // arrives in a later release — the guide's edgeOutline /
            // rimHighlight are "Unreleased" post-2.1.0). Clear's built-in
            // 0.7 dp black outline will therefore be visible in the
            // experiment frames — record whether it reads as a dark ring.
            // S0 can revisit (clip workaround / later Haze) if it does.
            hovered { lightingIntensity(0f); scale(1f) }
            focused { lightingIntensity(0f); scale(1f) }
            pressed { lightingIntensity(0f); scale(1f) }
        }
    }

    // Haze native-backdrop flag (B2/D only). Must be set BEFORE the dock's
    // hazeGlass modifier attaches: remember() runs during composition, and
    // the dock below is keyed on mode so it re-attaches on every mode
    // change, after this write. Changing the flag never affects nodes that
    // are already attached — hence the key().
    val hazeFlagOn = mode == ExpMode.B2 || mode == ExpMode.D
    remember(mode) {
        HazeFeatureFlags.isPlatformBackdropEnabled = hazeFlagOn
        true
    }

    // Dock geometry, computed from the plan (§2.1: bar ≈1.2× icon height):
    // 68 dp bar, 16 dp margins. On the 10a (1080x2424) that is a 179 px bar
    // at y 2203..2382 — the same numbers the pixel script defaults to.
    // The measured rect (onGloballyPositioned) is shown in the log panel
    // and is ground truth for the analysis.
    val dockHeightPx = with(density) { 68.dp.toPx() }
    val dockMarginPx = with(density) { 16.dp.toPx() }
    val screenWPx = with(density) { configuration.screenWidthDp.dp.toPx() }
    val screenHPx = with(density) { configuration.screenHeightDp.dp.toPx() }
    val computedDockRect = RectF(
        dockMarginPx, screenHPx - dockMarginPx - dockHeightPx,
        screenWPx - dockMarginPx, screenHPx - dockMarginPx,
    )

    fun readWallpaperColors(): String {
        return try {
            val wc = wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
            if (wc == null) {
                "WC null"
            } else {
                // getPrimaryColor() returns android.graphics.Color;
                // secondary/tertiary are nullable Color.
                "WC #${wc.primaryColor.toArgb().toHex()} " +
                    "#${colorHex(wc.secondaryColor)} #${colorHex(wc.tertiaryColor)} " +
                    "hints=${wc.colorHints}"
            }
        } catch (e: Exception) {
            "WC ERR ${e.javaClass.simpleName}"
        }
    }

    // --- window side effects per mode --------------------------------------
    LaunchedEffect(mode, radiusC) {
        val window = activity.window
        if (mode.isC) {
            window.setBackgroundBlurRadius(radiusC)
            window.setBackgroundDrawable(
                when (mode) {
                    ExpMode.C1 -> null // fully transparent window
                    ExpMode.C2 -> ColorDrawable(AColor.argb(64, 255, 255, 255))
                    ExpMode.C3 -> DockShapeDrawable(computedDockRect, AColor.argb(64, 255, 255, 255))
                    else -> null
                },
            )
        } else {
            window.setBackgroundBlurRadius(0)
            window.setBackgroundDrawable(null)
        }
        crossBlur = try {
            windowManager.isCrossWindowBlurEnabled
        } catch (e: Exception) {
            false
        }
        batterySaver = try {
            powerManager.isPowerSaveMode
        } catch (e: Exception) {
            false
        }
        colorsLine = readWallpaperColors()
        Log.i(
            TAG,
            "MODE=$mode R=${if (mode.isC) "${radiusC}px" else "${radiusA.value.toInt()}dp"} " +
                "WP=$wallpaper OFF=$offsetFrac HAZE-FLAG=$hazeFlagOn XBLUR=$crossBlur " +
                "BATTSAVE=$batterySaver $colorsLine DOCK=$dockRect",
        )
    }

    fun runEChecks() {
        scope.launch {
            val e1 = withContext(Dispatchers.IO) { runE1(wm) }
            val e2 = readWallpaperColors()
            val e3 = runE3(activity)
            eSummary = "$e1 | $e2 | $e3"
            colorsLine = e2
            Log.i(TAG, "E-CHECKS $eSummary")
        }
    }

    fun setSystemWallpaper() {
        setWpResult = "SET-WP running…"
        scope.launch(Dispatchers.IO) {
            try {
                wm.setBitmap(currentBitmap, null, true, WallpaperManager.FLAG_SYSTEM)
                withContext(Dispatchers.Main) { setWpResult = "SET-WP OK $wallpaper" }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { setWpResult = "SET-WP ERR ${e.javaClass.simpleName}" }
            }
        }
    }

    val dockRectText = dockRect?.let {
        "${it.left.roundToInt()},${it.top.roundToInt()},${it.right.roundToInt()},${it.bottom.roundToInt()}"
    } ?: "measuring…"
    val logText = buildString {
        appendLine("SDK ${Build.VERSION.SDK_INT} REL ${Build.VERSION.RELEASE}")
        appendLine("FP …${Build.FINGERPRINT.takeLast(24)}")
        appendLine("XBLUR $crossBlur BATT-SAVE $batterySaver")
        appendLine(
            "MODE $mode R=${if (mode.isC) "${radiusC}px" else "${radiusA.value.toInt()}dp"} " +
                "WP=$wallpaper OFF=${"%.2f".format(offsetFrac)}",
        )
        appendLine("HAZE-FLAG ${if (hazeFlagOn) "on" else "off"} D-PROBE ${if (dProbe.startsWith("FOUND")) "FOUND" else "MISSING"}")
        appendLine(colorsLine)
        appendLine("DOCK $dockRectText PRESS=$pressedDock")
        if (mode == ExpMode.D && !dProbe.startsWith("FOUND")) {
            appendLine("D NOT TESTABLE — device below 37.2")
        }
        if (!mode.isDrawnWallpaper) {
            appendLine("SCROLL N/A — system wallpaper")
        }
        setWpResult?.let { appendLine(it) }
        eSummary?.let { appendLine(it) }
    }

    Box(Modifier.fillMaxSize()) {
        // --- background layer ----------------------------------------------
        // Mode A/T1 only: the app draws its own wallpaper image and
        // registers it with hazeSource. Nothing else is ever registered:
        // the dummy icons/clock are drawn AFTER the background and are NOT
        // hazeSource content — registering them would let Haze blur icons
        // into the dock and fake a pass (plan §4 case B warning).
        if (mode.isDrawnWallpaper) {
            Box(
                Modifier
                    .fillMaxSize()
                    .hazeSource(hazeState)
                    .pointerInput(wallpaper) {
                        detectHorizontalDragGestures { _, dragAmount ->
                            offsetFrac = (offsetFrac - dragAmount / size.width).coerceIn(0f, 0.5f)
                        }
                    },
            ) {
                Image(
                    bitmap = currentBitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.None,
                    modifier = Modifier
                        .size(
                            with(density) { WallpaperPattern.WIDTH.toDp() },
                            with(density) { WallpaperPattern.HEIGHT.toDp() },
                        )
                        .offset {
                            IntOffset(-(offsetFrac * screenWPx).roundToInt(), 0)
                        },
                )
            }
        }
        // Modes B/C/D/E: no in-window background at all — the only thing
        // behind the dock is the real system wallpaper surface, seen
        // through the transparent window (theme windowShowWallpaper).

        // --- foreground: same layout in every mode --------------------------
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            // Log panel (tap to hide; tap SHOW LOG to bring back).
            if (logVisible) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                        .background(Color.Black.copy(alpha = 0.78f))
                        .clickable { logVisible = false }
                        .padding(8.dp),
                ) {
                    Text(
                        text = logText,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 14.sp,
                    )
                }
            } else {
                Box(
                    Modifier
                        .padding(start = 8.dp)
                        .background(Color.Black.copy(alpha = 0.78f))
                        .clickable { logVisible = true }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text("SHOW LOG", color = Color.White, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
            }

            // Mode segmented control.
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (m in ExpMode.entries) {
                    Chip(m.label, selected = m == mode) { mode = m }
                }
            }

            // Sub-controls for the current mode.
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when (mode) {
                    ExpMode.A -> {
                        Text("RADIUS", color = Color.White, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        for (r in listOf(12.dp, 20.dp, 28.dp)) {
                            Chip("${r.value.toInt()}dp", selected = radiusA == r) { radiusA = r }
                        }
                        Text("WP", color = Color.White, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        for (w in WallpaperChoice.entries) {
                            Chip(w.name, selected = wallpaper == w) { wallpaper = w }
                        }
                        Chip("OFF 0", selected = offsetFrac == 0f) { offsetFrac = 0f }
                        Chip("OFF 0.5", selected = offsetFrac == 0.5f) { offsetFrac = 0.5f }
                    }
                    ExpMode.T1 -> {
                        Text("TINT", color = Color.White, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        Chip("FIXED", selected = tintVariant == TintVariant.FIXED) { tintVariant = TintVariant.FIXED }
                        Chip("SEED", selected = tintVariant == TintVariant.SEED) { tintVariant = TintVariant.SEED }
                        Chip("MIX", selected = tintVariant == TintVariant.MIX) { tintVariant = TintVariant.MIX }
                        for (w in WallpaperChoice.entries) {
                            Chip(w.name, selected = wallpaper == w) { wallpaper = w }
                        }
                        Chip("OFF 0", selected = offsetFrac == 0f) { offsetFrac = 0f }
                        Chip("OFF 0.5", selected = offsetFrac == 0.5f) { offsetFrac = 0.5f }
                    }
                    ExpMode.C1, ExpMode.C2, ExpMode.C3 -> {
                        Text("RADIUS", color = Color.White, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        for (r in listOf(40, 80, 120)) {
                            Chip("${r}px", selected = radiusC == r) { radiusC = r }
                        }
                        for (w in WallpaperChoice.entries) {
                            Chip(w.name, selected = wallpaper == w) { wallpaper = w }
                        }
                        Chip("SET AS SYSTEM WP", selected = false) { setSystemWallpaper() }
                    }
                    ExpMode.B1, ExpMode.B2, ExpMode.D -> {
                        for (w in WallpaperChoice.entries) {
                            Chip(w.name, selected = wallpaper == w) { wallpaper = w }
                        }
                        Chip("SET AS SYSTEM WP", selected = false) { setSystemWallpaper() }
                        if (mode == ExpMode.D && !dProbe.startsWith("FOUND")) {
                            Text(
                                "D NOT TESTABLE",
                                color = Color.Yellow,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    }
                    ExpMode.E -> {
                        Chip("RUN E CHECKS", selected = false) { runEChecks() }
                    }
                }
            }

            Spacer(Modifier.height(110.dp))

            // Flip-clock placeholder (solid tile: readable over any wallpaper).
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .background(Color(0xFF222222), RoundedCornerShape(12.dp))
                    .padding(horizontal = 28.dp, vertical = 12.dp),
            ) {
                Text(
                    "10:08",
                    color = Color.White,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                )
            }

            Spacer(Modifier.height(16.dp))

            // Dummy icons row (solid coloured tiles; labels inside the tile).
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                DummyIcon("PH", Color(0xFF1B83C4))
                DummyIcon("MS", Color(0xFF2E7FC2))
                DummyIcon("CA", Color(0xFF5A5A5A))
                DummyIcon("CL", Color(0xFF8A6D3B))
            }

            Spacer(Modifier.weight(1f))

            // --- Rosie dock: capsule bar, 68 dp (≈1.2× icon height) --------
            // Keyed on mode/radius/tint so the hazeGlass node re-attaches
            // (and re-reads HazeFeatureFlags) on every mode change.
            Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                key(mode, radiusA, tintVariant) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(68.dp)
                            .then(
                                if (mode.isHazeDock) {
                                    Modifier.hazeGlass(
                                        input = HazeInput.Backdrop(hazeState),
                                        style = glassStyle,
                                    )
                                } else {
                                    // Modes C/E: plain translucent capsule, NO Haze —
                                    // any blur measured behind it is the system's
                                    // alone (case C isolation).
                                    Modifier.background(
                                        PEARL.copy(alpha = 0.35f),
                                        RoundedCornerShape(50),
                                    )
                                },
                            )
                            .onGloballyPositioned { coords ->
                                // boundsInWindow() is not in this Compose
                                // version; position + size is equivalent.
                                val pos = coords.positionInWindow()
                                dockRect = Rect(
                                    pos.x, pos.y,
                                    pos.x + coords.size.width,
                                    pos.y + coords.size.height,
                                )
                            }
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        pressedDock = true
                                        tryAwaitRelease()
                                        pressedDock = false
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("APPS", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("PHONE", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("POCKET", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .background(
                if (selected) Color.White else Color.Black.copy(alpha = 0.65f),
                RoundedCornerShape(50),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) Color.Black else Color.White,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun DummyIcon(label: String, color: Color) {
    Box(
        Modifier
            .size(56.dp)
            .background(color, RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

private fun mixColors(a: Color, b: Color): Color {
    return Color(
        red = (a.red + b.red) / 2f,
        green = (a.green + b.green) / 2f,
        blue = (a.blue + b.blue) / 2f,
        alpha = 1f,
    )
}

private fun Int.toHex(): String = String.format("#%06X", this and 0xFFFFFF)

/** Hex for a framework Color, or "null" when absent (secondary/tertiary). */
private fun colorHex(c: AColor?): String = c?.toArgb()?.toHex() ?: "null"

/** E1 — getDrawable() negative control. Expected: SecurityException (plan C4). */
private fun runE1(wm: WallpaperManager): String {
    return try {
        val d = wm.getDrawable()
        if (d == null) {
            "E1 getDrawable()=null"
        } else {
            "E1 getDrawable() RETURNED ${d.javaClass.simpleName} " +
                "${d.intrinsicWidth}x${d.intrinsicHeight} (UNEXPECTED — see plan C4)"
        }
    } catch (e: SecurityException) {
        "E1 SecurityException (expected)"
    } catch (e: Exception) {
        "E1 ${e.javaClass.simpleName}: ${e.message}"
    }
}

/**
 * E3 — PixelCopy scope. Expected: captures only the app's own window
 * content, not the wallpaper surface (plan C4). The sampled pixels are
 * reported raw so the claim can be checked from the screenshot/log.
 */
private suspend fun runE3(activity: Activity): String =
    suspendCancellableCoroutine { cont ->
        val window = activity.window
        val vw = window.decorView.width
        val vh = window.decorView.height
        if (vw <= 0 || vh <= 0) {
            if (cont.isActive) cont.resume("E3 skip: window size 0")
            return@suspendCancellableCoroutine
        }
        val bmp = Bitmap.createBitmap(vw, vh, Bitmap.Config.ARGB_8888)
        PixelCopy.request(
            window,
            bmp,
            { result ->
                if (!cont.isActive) return@request
                if (result != PixelCopy.SUCCESS) {
                    cont.resume("E3 PixelCopy result=$result")
                    return@request
                }
                val p1 = bmp.getPixel(vw / 2, (vh * 0.42f).toInt())
                val p2 = bmp.getPixel(vw / 2, (vh * 0.95f).toInt())
                cont.resume(
                    "E3 ok ${vw}x$vh mid=#${p1.toHex()} dock=#${p2.toHex()} (own window only)",
                )
            },
            Handler(Looper.getMainLooper()),
        )
    }
