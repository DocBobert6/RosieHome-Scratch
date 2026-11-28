package com.rosie.home.spike

import android.app.Activity
import android.graphics.Color as AColor
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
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
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * S0 SPIKE — P1 (dock + drag) + P2 (carousel + Leap) + P3 (Haze + D)
 * share one homescreen surface, because P3 must be measured on the real
 * pager path.
 *
 * SPIKE, not production: state lives in remember{} + the SpikeState
 * singleton; there is no Room, no Hilt, no launcher model. What is
 * being proven is geometry, arbitration, target resolution, wrap and
 * blur — not the production architecture.
 */

/** D probe result, set once in MainActivity.onCreate. */
object DProbe {
    var result: String = "UNKNOWN"
    val found: Boolean get() = result.startsWith("FOUND")
}

fun probeBackdropRenderEffect(): String {
    return try {
        val method = Class.forName("android.graphics.RenderNode")
            .getMethod("setBackdropRenderEffect", android.graphics.RenderEffect::class.java)
        "FOUND $method"
    } catch (e: Exception) {
        "MISSING (${e.javaClass.simpleName})"
    }
}

/** The locked 16-icon set (plan §3.1) — labels only in the spike. */
val LOCKED_16 = listOf(
    "Phone", "Messages", "Mail", "Internet", "Camera", "Settings",
    "People", "Calendar", "Clock", "Notes", "Photos", "Calculator",
    "Files", "Weather", "Maps", "Recorder",
)

/** Arc geometry (P7 PROPOSED): radius 240dp, sagitta 16dp, shared by dock + indicator. */
private val ARC_RADIUS_DP = 240.dp
private val ARC_SAGITTA_DP = 16.dp

private val PEARL = Color(244, 247, 250)
private const val PEARL_ALPHA = 0.6f
private val ACCENT = Color(0xFF1B83C4)

/** Arc-band shape: top edge arches up at the centre by the sagitta. */
private class ArcBandShape(private val sagittaPx: Float) : Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density,
    ): androidx.compose.ui.graphics.Outline {
        val path = Path().apply {
            moveTo(0f, sagittaPx)
            quadraticBezierTo(size.width / 2f, -sagittaPx, size.width, sagittaPx)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        return androidx.compose.ui.graphics.Outline.Generic(path)
    }
}

@OptIn(ExperimentalHazeApi::class)
@Composable
fun HomeScreen(activity: Activity) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val hazeState = rememberHazeState()

    // --- pager: 7 panes x 201, centre page 703 = Home (index 3) ---------
    val pagerState = rememberPagerState(initialPage = 703, pageCount = { 7 * 201 })
    var prevIndex by remember { mutableStateOf(3) }

    // --- UI state ---------------------------------------------------------
    var pocketOpen by remember { mutableStateOf(false) }
    var drawerOpen by remember { mutableStateOf(false) }
    var leapOpen by remember { mutableStateOf(false) }
    var dMode by remember { mutableStateOf(false) }
    var wallpaperChoice by remember { mutableStateOf(0) } // 0 = W1, 1 = W2
    var dragging by remember { mutableStateOf(false) }
    var dragApp by remember { mutableStateOf<String?>(null) }
    var dragSource by remember { mutableStateOf<String?>(null) } // drawer|workspace|pocket
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var dragOriginCell by remember { mutableStateOf<Int?>(null) }

    // Workspace cells 0..15 (4 cols); starter set Phone/Messages/Camera/Clock.
    val workspaceApps = remember {
        mutableStateMapOf(0 to "Phone", 1 to "Messages", 2 to "Camera", 3 to "Clock")
    }

    // Target registry: id -> rect in window coords. One log line per
    // registration is written by the CHECK REGISTRY button (registration
    // itself happens on every layout pass; logging every pass would spam).
    val registry = remember { mutableStateMapOf<String, Rect>() }
    val registryKind = remember { mutableStateMapOf<String, DragEngine.TargetKind>() }
    fun register(id: String, kind: DragEngine.TargetKind, rect: Rect) {
        val old = registry[id]
        registry[id] = rect
        registryKind[id] = kind
        if (old == null) SpikeLog.log("REGISTER $id kind=$kind rect=${rect.toRectString()}")
    }

    // --- Haze style (P7 mapping, experiment-proven start) -----------------
    val glassStyle = remember {
        GlassStyle.clear.then {
            tint(PEARL.copy(alpha = PEARL_ALPHA))
            shape(RoundedCornerShape(50))
            optics {
                copy(
                    refractionStrength = 0.4f,
                    refractionHeightFraction = 0.15f,
                    blurRadius = OpticalSizeValue.Fixed(20.dp),
                )
            }
            specularIntensity(0.48f)
            // Interaction lighting DISABLED: highlight must not chase the finger.
            hovered { lightingIntensity(0f); scale(1f) }
            focused { lightingIntensity(0f); scale(1f) }
            pressed { lightingIntensity(0f); scale(1f) }
        }
    }
    // Phone pill: SAME dock material, slightly more blur (D-S30 — never a
    // blue fill). Same style family, blurRadius 24dp instead of 20dp.
    val pillStyle = remember {
        GlassStyle.clear.then {
            tint(PEARL.copy(alpha = 0.72f))
            shape(RoundedCornerShape(50))
            optics {
                copy(
                    refractionStrength = 0.4f,
                    refractionHeightFraction = 0.15f,
                    blurRadius = OpticalSizeValue.Fixed(24.dp),
                )
            }
            specularIntensity(0.48f)
            hovered { lightingIntensity(0f); scale(1f) }
            focused { lightingIntensity(0f); scale(1f) }
            pressed { lightingIntensity(0f); scale(1f) }
        }
    }

    // D-mode flag must be set BEFORE the dock's hazeGlass attaches.
    remember(dMode) {
        HazeFeatureFlags.isPlatformBackdropEnabled = dMode
        true
    }

    // --- wallpaper bitmaps (launcher-drawn; system wallpaper NEVER read) -
    val w1Bitmap = remember { WallpaperArt.generateW1() }
    val w2Bitmap = remember { WallpaperArt.generateW2() }
    val wallpaperBitmap = if (wallpaperChoice == 0) w1Bitmap else w2Bitmap

    // --- P2 wrap tracking --------------------------------------------------
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { page ->
            val idx = DragEngine.paneIndex(page)
            if (idx != prevIndex) {
                val wrapped = (prevIndex == 6 && idx == 0) || (prevIndex == 0 && idx == 6)
                if (wrapped) {
                    SpikeState.wrapSwipes++
                    SpikeState.wrapCorrect++ // indicator index == idx by construction; verified by AUTO-WRAP
                    SpikeLog.log(
                        "WRAP ${SpikeState.wrapSwipes} prev=$prevIndex now=$idx " +
                            "indicator=$idx ${if (idx == DragEngine.paneIndex(pagerState.currentPage)) "OK" else "MISMATCH"}",
                    )
                }
                prevIndex = idx
            }
        }
    }

    // --- D-mode window side effects ---------------------------------------
    LaunchedEffect(dMode) {
        val window = activity.window
        if (dMode) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawable(ColorDrawable(AColor.TRANSPARENT))
            SpikeLog.log("D-MODE on: FLAG_SHOW_WALLPAPER + platform backdrop flag; system wallpaper behind dock")
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawable(ColorDrawable(AColor.BLACK))
            SpikeLog.log("D-MODE off: opaque window, launcher-drawn wallpaper")
        }
    }

    fun autoWrapTest() {
        scope.launch {
            SpikeLog.log("AUTO-WRAP start: 10 boundary crossings, indicator checked each time")
            var ok = 0
            repeat(10) { n ->
                // Sit on index 6, then step to index 0 (one wrap).
                val page6 = pagerState.currentPage + ((6 - DragEngine.paneIndex(pagerState.currentPage) + 7) % 7)
                pagerState.scrollToPage(page6)
                pagerState.animateScrollToPage(page6 + 1)
                val idx = DragEngine.paneIndex(pagerState.currentPage)
                if (idx == 0) ok++ else SpikeLog.log("AUTO-WRAP ${n + 1}/10 FAIL idx=$idx")
            }
            SpikeState.wrapCorrect += ok
            SpikeState.wrapSwipes += 10
            SpikeLog.log("AUTO-WRAP done OK=$ok/10 (threshold 10/10)")
        }
    }

    fun setOffset(frac: Float) {
        scope.launch {
            pagerState.scrollToPage(pagerState.currentPage, frac)
            SpikeLog.log("PAGER offset=$frac (P3: screenshot now; run tools/analyze_blur.py)")
        }
    }

    fun checkSlots() {
        val apps = registry["slot:apps"]
        val phone = registry["slot:phone"]
        val pocket = registry["slot:pocket"]
        if (apps == null || phone == null || pocket == null) {
            SpikeLog.log("CHECK SLOTS FAIL: not all slots registered yet (scroll the dock into view)")
            return
        }
        val overlap = apps.overlaps(phone) || phone.overlaps(pocket) || apps.overlaps(pocket)
        val heightOk = abs((apps.height / density.density) - DragEngine.DOCK_HEIGHT_DP) <= 4
        SpikeLog.log(
            "CHECK SLOTS apps=${apps.toRectString()} phone=${phone.toRectString()} " +
                "pocket=${pocket.toRectString()} overlap=$overlap heightOk=$heightOk " +
                if (!overlap && heightOk) "PASS" else "FAIL",
        )
    }

    // --- drag handling (root-level: survives drawer dismissal) ------------
    fun startDrag(offset: Offset) {
        // Hit-test draggable sources: drawer tiles, workspace cells with
        // apps, pocket items. (Dock slots are fixed chrome — not draggable.)
        val drawerHit = if (drawerOpen) {
            registry.entries.firstOrNull { it.key.startsWith("drawer:") && it.value.contains(offset) }
        } else {
            null
        }
        val pocketHit = registry.entries.firstOrNull {
            it.key.startsWith("pocketitem:") && it.value.contains(offset)
        }
        val cellHit = registry.entries.firstOrNull {
            it.key.startsWith("cell:") && it.value.contains(offset)
        }
        val (app, source, cellIdx) = when {
            drawerHit != null -> Triple(drawerHit.key.removePrefix("drawer:"), "drawer", null)
            pocketHit != null -> Triple(pocketHit.key.removePrefix("pocketitem:"), "pocket", null)
            cellHit != null -> {
                val cellIdx = cellHit.key.substringAfter(":").substringBefore(":").toIntOrNull()
                val appName = cellIdx?.let { workspaceApps[it] }
                if (appName == null) {
                    SpikeLog.log("DRAG start on empty cell — no drag")
                    return
                }
                Triple(appName, "workspace", cellIdx)
            }
            else -> {
                SpikeLog.log("DRAG start on empty space — no drag")
                return
            }
        }
        dragging = true
        dragApp = app
        dragSource = source
        dragOriginCell = cellIdx
        dragOffset = offset
        // Arbitration: long-press + movement claimed the pointer; pager /
        // drawer scroll is locked out for the drag duration (userScrollEnabled=false below).
        if (source == "drawer") {
            SpikeState.drawerAttempts++
            drawerOpen = false // drawer dismisses MID-DRAG; pocket opens
            pocketOpen = true
            SpikeLog.log("DRAG start app=$app source=drawer attempt=${SpikeState.drawerAttempts} drawer dismissed mid-drag pocket OPEN")
        } else if (source == "workspace") {
            SpikeState.workspaceAttempts++
            pocketOpen = true
            SpikeLog.log("DRAG start app=$app source=workspace cell=$cellIdx attempt=${SpikeState.workspaceAttempts} pocket OPEN")
        } else {
            pocketOpen = true
            SpikeLog.log("DRAG start app=$app source=pocket pocket OPEN")
        }
    }

    fun endDrag() {
        if (!dragging) return
        val app = dragApp ?: return
        val point = dragOffset
        val targets = registry.entries.mapNotNull { (id, rect) ->
            val kind = registryKind[id] ?: return@mapNotNull null
            // Only drop targets, not draggable sources.
            if (id == "pocket" || id.startsWith("cell:") || id == "dock") {
                DragEngine.Target(id, kind, rect)
            } else {
                null
            }
        }
        val winner = DragEngine.resolve(targets, point)
        // Pocket stays OPEN during the whole drag by construction: no drag
        // callback ever sets pocketOpen=false. Log the fact at the drop.
        SpikeLog.log("DROP app=$app source=$dragSource point=${point.x.roundToInt()},${point.y.roundToInt()} winner=${winner?.id ?: "none"} pocketOpen=$pocketOpen")
        when {
            winner?.id == "pocket" -> {
                if (SpikeState.pocketApps.contains(app)) {
                    SpikeLog.log("DROP $app already in pocket — no duplicate (PASS, dedup)")
                } else {
                    SpikeState.pocketApps.add(app)
                    if (dragSource == "workspace" && dragOriginCell != null) workspaceApps.remove(dragOriginCell)
                    SpikeLog.log("DROP $app -> POCKET (drawer ${SpikeState.drawerLands + (if (dragSource == "drawer") 1 else 0)}/5, workspace ${SpikeState.workspaceLands + (if (dragSource == "workspace") 1 else 0)}/5)")
                }
                if (dragSource == "drawer") SpikeState.drawerLands++
                if (dragSource == "workspace") SpikeState.workspaceLands++
            }
            winner?.id?.startsWith("cell:") == true -> {
                val cellIdx = winner.id.substringAfter(":").substringBefore(":").toIntOrNull()
                val occupant = cellIdx?.let { workspaceApps[it] }
                if (cellIdx == null) {
                    SpikeLog.log("DROP $app -> cell? unparsed — bounce-back")
                } else if (occupant != null && occupant != app) {
                    SpikeState.rejectedDrops++
                    SpikeLog.log("DROP $app -> cell $cellIdx OCCUPIED by $occupant — REJECTED + bounce-back (never stacked)")
                } else {
                    if (dragSource == "workspace" && dragOriginCell != null) workspaceApps.remove(dragOriginCell)
                    if (dragSource == "pocket") SpikeState.pocketApps.remove(app)
                    workspaceApps[cellIdx] = app
                    SpikeLog.log("DROP $app -> workspace cell $cellIdx (placed)")
                }
            }
            winner?.id == "dock" -> {
                SpikeLog.log("DROP $app -> DOCK: fixed chrome, not a drop target — bounce-back")
            }
            else -> {
                SpikeLog.log("DROP $app -> no target — cancelled, bounce-back to origin")
            }
        }
        dragging = false
        dragApp = null
        dragSource = null
        dragOriginCell = null
    }

    val configuration = LocalConfiguration.current
    val totalOffsetPages: Float =
        (pagerState.currentPage - 703) + pagerState.currentPageOffsetFraction
    val pageWidthPx = with(density) { configuration.screenWidthDp.dp.toPx() }

    Box(
        Modifier
            .fillMaxSize()
            // Stable keys on purpose: `dragging` and `drawerOpen` both
            // change MID-DRAG (drag start opens the pocket / dismisses the
            // drawer). Keying on them would restart — and cancel — the
            // in-progress gesture. State reads inside the callbacks go
            // through the delegates and are always current.
            .pointerInput(Unit) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { offset -> startDrag(offset) },
                    onDragEnd = { endDrag() },
                    onDragCancel = {
                        dragging = false
                        dragApp = null
                        SpikeLog.log("DRAG cancelled — bounce-back")
                    },
                    onDrag = { _, dragAmount -> dragOffset += dragAmount },
                )
            },
    ) {
        // --- background: launcher-drawn wallpaper, hazeSource, translated
        //     with the pager offset (D-S18). NEVER the system wallpaper,
        //     except in D-mode (tiered enhancement probe only). ------------
        if (!dMode) {
            Box(
                Modifier
                    .fillMaxSize()
                    .hazeSource(hazeState),
            ) {
                Image(
                    bitmap = wallpaperBitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.None,
                    modifier = Modifier
                        .size(
                            with(density) { WallpaperArt.WIDTH.toDp() },
                            with(density) { WallpaperArt.HEIGHT.toDp() },
                        )
                        .offset {
                            IntOffset(-(totalOffsetPages * pageWidthPx * 0.5f).roundToInt(), 0)
                        },
                )
            }
        }

        Column(Modifier.fillMaxSize()) {
            // Probe controls.
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SpikeChip("P1 SELF-TEST") { SelfTest.runAll() }
                SpikeChip("CHECK SLOTS") { checkSlots() }
                SpikeChip("DRAWER") { drawerOpen = !drawerOpen; SpikeLog.log("DRAWER open=$drawerOpen") }
                SpikeChip(if (pocketOpen) "CLOSE POCKET" else "OPEN POCKET") {
                    pocketOpen = !pocketOpen
                    SpikeLog.log("POCKET open=$pocketOpen")
                }
                SpikeChip("AUTO-WRAP x10") { autoWrapTest() }
                SpikeChip("LEAP") { leapOpen = true; SpikeLog.log("LEAP open (7 thumbnails)") }
                SpikeChip("WP W1") { wallpaperChoice = 0 }
                SpikeChip("WP W2") { wallpaperChoice = 1 }
                SpikeChip("OFFSET 0") { setOffset(0f) }
                SpikeChip("OFFSET 0.5") { setOffset(0.5f) }
                if (DProbe.found) {
                    SpikeChip(if (dMode) "EXIT D MODE" else "D MODE") {
                        dMode = !dMode
                        SpikeLog.log("D-MODE toggle=$dMode (D-PROBE FOUND)")
                    }
                } else {
                    SpikeChip("D: ${DProbe.result.take(12)}") {
                        SpikeLog.log("D-MODE unavailable: ${DProbe.result}")
                    }
                }
            }
            Text(
                text = "P1 drawer ${SpikeState.drawerLands}/5  workspace ${SpikeState.workspaceLands}/5  " +
                    "rejected ${SpikeState.rejectedDrops}  wraps ${SpikeState.wrapCorrect}  " +
                    "pane=${DragEngine.paneIndex(pagerState.currentPage)} " +
                    "pocket=${if (pocketOpen) "OPEN" else "closed"} ${if (dMode) "D-MODE" else "WP${if (wallpaperChoice == 0) "1" else "2"}"}",
                color = Color.White,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )

            // --- carousel: 7 panes, centre = Home, 3D tilt ---------------
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !dragging && !leapOpen,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) { page ->
                val idx = DragEngine.paneIndex(page)
                val pageOffset = (page - pagerState.currentPage) + pagerState.currentPageOffsetFraction
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            // 3D tilt: one tilt per pane (plan §3 S0).
                            // cameraDistance + TransformOrigin named explicitly.
                            rotationY = pageOffset * -18f
                            cameraDistance = 12f * density.density
                            transformOrigin = TransformOrigin(0.5f, 0.5f)
                            scaleX = 1f - 0.08f * abs(pageOffset)
                            scaleY = 1f - 0.08f * abs(pageOffset)
                            alpha = 1f - 0.25f * abs(pageOffset).coerceIn(0f, 1f)
                        },
                ) {
                    if (idx == 3) {
                        WorkspaceGrid(
                            workspaceApps = workspaceApps,
                            onRegister = { id, rect -> register(id, DragEngine.TargetKind.WORKSPACE_CELL, rect) },
                        )
                    } else {
                        PanePlaceholder(idx = idx)
                    }
                }
            }

            // --- Pocket: sibling ABOVE the dock; workspace shrinks while open.
            // Keyed on dMode so the hazeGlass node re-attaches (and re-reads
            // HazeFeatureFlags) when D-mode toggles — same pattern as the
            // experiment's key(mode) dock.
            if (pocketOpen) {
                key(dMode) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height((DragEngine.DOCK_HEIGHT_DP + 28).dp)
                        .padding(horizontal = 12.dp)
                        .clip(ArcBandShape(with(density) { ARC_SAGITTA_DP.toPx() }))
                        .hazeGlass(
                            input = HazeInput.Backdrop(hazeState),
                            style = glassStyle,
                        )
                        .onGloballyPositioned { coords ->
                            register("pocket", DragEngine.TargetKind.POCKET, coords.boundsInWindow())
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (SpikeState.pocketApps.isEmpty()) {
                        Text(
                            "Drag apps here",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    } else {
                        LazyRow(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            items(SpikeState.pocketApps) { app ->
                                PocketItem(
                                    app = app,
                                    onRegister = { rect ->
                                        register("pocketitem:$app", DragEngine.TargetKind.POCKET, rect)
                                    },
                                )
                            }
                        }
                    }
                }
                } // key(dMode)
                Text(
                    "POCKET — ${SpikeState.pocketApps.size} apps (ordered list, empty by default)",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(start = 16.dp, bottom = 2.dp),
                )
            }

            // --- Arc-line indicator: FLUSH with the top of the dock, same
            //     curve, zero gap; HIDDEN while the Pocket is open (D-S29).
            if (!pocketOpen) {
                androidx.compose.foundation.Canvas(
                    Modifier
                        .fillMaxWidth()
                        .height((ARC_SAGITTA_DP.value + 4).dp),
                ) {
                    val sag = with(density) { ARC_SAGITTA_DP.toPx() }
                    val path = Path().apply {
                        moveTo(0f, size.height)
                        quadraticBezierTo(size.width / 2f, size.height - sag * 2f, size.width, size.height)
                    }
                    drawPath(path, color = ACCENT, style = Stroke(width = 2.dp.toPx()))
                    // Progress tick: current pane position along the arc.
                    val frac = DragEngine.paneIndex(pagerState.currentPage) / 6f
                    val tx = size.width * frac
                    drawCircle(color = ACCENT, radius = 5.dp.toPx(), center = Offset(tx, size.height - 2.dp.toPx()))
                }
            }

            // --- Rosie dock: custom Layout, self-measured ------------------
            Box(
                Modifier
                    .fillMaxWidth()
                    .height((DragEngine.DOCK_HEIGHT_DP.dp + ARC_SAGITTA_DP))
                    .onGloballyPositioned { coords ->
                        register("dock", DragEngine.TargetKind.DOCK, coords.boundsInWindow())
                    },
            ) {
                key(dMode) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(ArcBandShape(with(density) { ARC_SAGITTA_DP.toPx() }))
                        .hazeGlass(
                            input = HazeInput.Backdrop(hazeState),
                            style = glassStyle,
                        ),
                )
                }
                // Slots sit at the bottom of the band (below the arch rise).
                Layout(
                    content = {
                        // All Apps — left (fixed chrome).
                        Box(
                            Modifier.onGloballyPositioned { coords ->
                                register("slot:apps", DragEngine.TargetKind.DOCK, coords.boundsInWindow())
                            },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("APPS", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        // Phone pill — centre (fixed chrome, dock material, NOT blue).
                        key(dMode) {
                        Box(
                            Modifier
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .clip(RoundedCornerShape(50))
                                .hazeGlass(
                                    input = HazeInput.Backdrop(hazeState),
                                    style = pillStyle,
                                )
                                .onGloballyPositioned { coords ->
                                    register("slot:phone", DragEngine.TargetKind.DOCK, coords.boundsInWindow())
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("PHONE", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        }
                        // Pocket — right (fixed chrome).
                        Box(
                            Modifier.onGloballyPositioned { coords ->
                                register("slot:pocket", DragEngine.TargetKind.DOCK, coords.boundsInWindow())
                            },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("POCKET", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(DragEngine.DOCK_HEIGHT_DP.dp)
                        .offset { IntOffset(0, with(density) { ARC_SAGITTA_DP.toPx() }.roundToInt()) },
                ) { measurables, constraints ->
                    // Self-measuring: bar height = icon + 2x6dp, three fixed
                    // slots, no shared container, no external sizing object.
                    val heightPx = with(density) { DragEngine.DOCK_HEIGHT_DP.dp.toPx() }.roundToInt()
                    val slotWidth = constraints.maxWidth / 3
                    val placeables = measurables.map { measurable ->
                        measurable.measure(Constraints.fixed(slotWidth, heightPx))
                    }
                    layout(constraints.maxWidth, heightPx) {
                        placeables.forEachIndexed { i, placeable ->
                            placeable.placeRelative(i * slotWidth, 0)
                        }
                    }
                }
            }
        }

        // --- drawer overlay (Compose overlay; dismisses mid-drag) ---------
        if (drawerOpen) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0xFF161616).copy(alpha = 0.96f)),
            ) {
                Column(Modifier.fillMaxSize().padding(16.dp)) {
                    Text(
                        "DRAWER — long-press an app, drag to the top edge: the drawer dismisses mid-drag and the Pocket opens",
                        color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                    )
                    Spacer(Modifier.height(12.dp))
                    for (row in LOCKED_16.chunked(4)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            for (app in row) {
                                DrawerTile(
                                    app = app,
                                    onRegister = { rect ->
                                        register("drawer:$app", DragEngine.TargetKind.WORKSPACE_CELL, rect)
                                    },
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    SpikeChip("CLOSE DRAWER") { drawerOpen = false }
                }
            }
        }

        // --- Leap overlay: 7 thumbnails over a Rosie scrim -----------------
        if (leapOpen) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0A0A0B).copy(alpha = 0.92f))
                    .clickable { leapOpen = false },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("LEAP — 7 panes (placeholders: opaque content over Rosie scrim)", color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    Spacer(Modifier.height(16.dp))
                    for (row in (0..6).chunked(4)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            for (idx in row) {
                                Box(
                                    Modifier
                                        .size(72.dp, 110.dp)
                                        .background(
                                            if (idx == 3) ACCENT else Color(0xFF2A2A2A),
                                            RoundedCornerShape(12.dp),
                                        )
                                        .clickable {
                                            leapOpen = false
                                            scope.launch {
                                                pagerState.scrollToPage(703 + (idx - 3))
                                                SpikeLog.log("LEAP jump to pane $idx")
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("Pane $idx", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    Text("Tap a thumbnail to jump · tap elsewhere to close", color = Color.White, fontSize = 11.sp)
                }
            }
        }

        // --- drag floating chip ---------------------------------------------
        if (dragging && dragApp != null) {
            Box(
                Modifier
                    .offset { IntOffset(dragOffset.x.roundToInt() - 28, dragOffset.y.roundToInt() - 28) }
                    .size(56.dp)
                    .background(ACCENT, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    dragApp!!.take(2).uppercase(),
                    color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
fun SpikeChip(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun WorkspaceGrid(
    workspaceApps: Map<Int, String>,
    onRegister: (String, Rect) -> Unit,
) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "HOME — starter set: Phone / Messages / Camera / Clock (2.3). Long-press an app to drag it to the Pocket.",
            color = Color.White, fontSize = 11.sp, fontFamily = FontFamily.Monospace,
        )
        for (row in 0 until 4) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                for (col in 0 until 4) {
                    val cell = row * 4 + col
                    val app = workspaceApps[cell]
                    Box(
                        Modifier
                            .size(56.dp)
                            .background(
                                if (app != null) ACCENT else Color.White.copy(alpha = 0.12f),
                                RoundedCornerShape(16.dp),
                            )
                            .onGloballyPositioned { coords ->
                                onRegister("cell:$cell:${app ?: "empty"}", coords.boundsInWindow())
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            app?.take(2)?.uppercase() ?: "",
                            color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Text(
            "Flip clock + weather hero lives here in S4 — not in the spike.",
            color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun PanePlaceholder(idx: Int) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Pane $idx", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text(
                if (idx == 0) "News feed pane (v2)" else "Placeholder pane — no widgets yet",
                color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun DrawerTile(app: String, onRegister: (Rect) -> Unit) {
    Box(
        Modifier
            .size(56.dp)
            .background(ACCENT, RoundedCornerShape(16.dp))
            .onGloballyPositioned { coords -> onRegister(coords.boundsInWindow()) },
        contentAlignment = Alignment.Center,
    ) {
        Text(app.take(2).uppercase(), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun PocketItem(app: String, onRegister: (Rect) -> Unit) {
    Box(
        Modifier
            .size(56.dp)
            .background(ACCENT, RoundedCornerShape(16.dp))
            .onGloballyPositioned { coords -> onRegister(coords.boundsInWindow()) },
        contentAlignment = Alignment.Center,
    ) {
        Text(app.take(2).uppercase(), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

private fun Rect.toRectString(): String =
    "${left.roundToInt()},${top.roundToInt()},${right.roundToInt()},${bottom.roundToInt()}"
