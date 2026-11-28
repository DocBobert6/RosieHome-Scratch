package com.rosie.home.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.rosie.home.R
import com.rosie.home.data.HomeItem
import com.rosie.home.data.LayoutRepository
import com.rosie.home.model.AppModel
import com.rosie.home.model.RosieApp
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.hazeGlass
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * S2 homescreen — the real Rosie homescreen (plan §3 S2).
 *
 * - 7-pane HorizontalPager, centre pane = Home, last wraps to first;
 *   3D carousel tilt (one tilt per pane: rotationY + cameraDistance +
 *   TransformOrigin named explicitly).
 * - Workspace grid per pane (4×4, S1 Room layout; starter set on the
 *   centre pane's bottom row, cells 12–15).
 * - Rosie dock as a self-measuring Compose custom Layout: bar =
 *   icon + 2×6dp (68dp), flush-bottom arc band (true 880dp-radius
 *   circle, sagitta derived from the chord — ~24dp full-width, S4.3),
 *   three fixed chrome slots with non-overlapping rects
 *   (All Apps left / Phone pill centre / Pocket right).
 * - Arc LINE page indicator FLUSH with the top of the dock (zero gap,
 *   EXACT SAME curve as the dock's arched top edge), HIDDEN while the
 *   Pocket is open (D-S29). Indication only, never a scrubber.
 * - Dock Pocket: second dock ABOVE the main dock, same height, empty
 *   by default ("Drag apps here"), 4 shown, horizontally scrollable,
 *   drag-to-add, long-press reorder/remove. The workspace SHRINKS while
 *   the Pocket is open (the pager is weight(1f) in the Column, so the
 *   Pocket's height comes straight off the workspace — measured and
 *   logged on toggle).
 * - Drag engine: explicit target registry + resolution rule
 *   pocket > workspace cell > dock, one log line per registration
 *   (first sighting) and per drop. Drop on an occupied cell is
 *   REJECTED with feedback + bounce-back, never silently stacked.
 *   The Pocket stays OPEN during a drag (the 2.2 bug must not recur).
 * - Basic drawer: alphabetical, search at top, launch, drag-to-home.
 *   No prediction row, no ranking engine.
 * - Edit / Remove pills at the bottom while dragging; predictive back
 *   (BackHandler + enableOnBackInvokedCallback in the manifest).
 *
 * MATERIAL (S3, real Rosie material): one HazeState per screen; the
 * dock, Pocket, drawer sheet and Phone pill wear GlassStyle.clear over
 * the LAUNCHER-DRAWN wallpaper (W1 calibration / W2 photo / W3 pearl
 * gradient), translated with the pager offset (D-S18). Light Rosie +
 * Dark Rosie (Flint) follow the system Light/Dark setting. Quality
 * tiers are wired to real signals (see RosieMaterial.kt); when blur is
 * off or transparency is reduced the Tier-3 near-opaque fallback
 * engages — and the log says plainly that it is a degradation, not the
 * material. Dialogs use Window.setBackgroundBlurRadius (80 px) on the
 * dialog window. A hidden Material diagnostics screen (drawer footer)
 * shows the current tier, blur radius, tint and Haze flag.
 *
 * S4 — Flip clock + weather hero (see ui/FlipClock.kt): split-flap clock
 * on a Rosie tile on the centre (Home) pane, centred above the workspace
 * grid; tap clock -> Clock app, tap weather -> forecast app (demo data
 * only, no network); 650 ms long-press on the clock opens the ring
 * Easter egg (cosmetic only). Position locked, visibility toggleable
 * off from the drawer footer (persisted in DataStore).
 *
 * S1 flows kept working: Home-role flow, backup/restore, crash export,
 * maroon-rose icon — their controls now live in the drawer footer.
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
fun HomeScreen(
    apps: List<RosieApp>,
    homeRoleHeld: Boolean?,
    preferredHome: Boolean?,
    onboardingDone: Boolean,
    seedRan: Boolean,
    statusLine: String,
    eventLog: List<String>,
    seedLog: List<String>,
    privateAppsHidden: Int,
    profilesSeen: Int,
    hasCrash: Boolean,
    wallpaperChoice: Int,
    onWallpaperChange: (Int) -> Unit,
    clockVisible: Boolean,
    onClockVisibleChange: (Boolean) -> Unit,
    repository: LayoutRepository,
    appModel: AppModel,
    onRequestHomeRole: () -> Unit,
    onOpenHomeSettings: () -> Unit,
    onFinishOnboarding: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onExportCrash: () -> Unit,
    onLaunchApp: (RosieApp) -> Unit,
    onLog: (String) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val screenWidthPx = with(density) {
        LocalConfiguration.current.screenWidthDp.dp.toPx()
    }

    // --- layout state (Room is the single source of truth) --------------
    val layoutItems by repository.items.collectAsState(initial = emptyList())
    val homeItems = remember(layoutItems) { layoutItems.filter { it.location == "home" } }
    val pocketItems = remember(layoutItems) { layoutItems.filter { it.location == "pocket" }.sortedBy { it.orderIndex } }
    val byComponent = remember(apps) { apps.associateBy { it.component.flattenToString() } }
    val densityDpi = context.resources.displayMetrics.densityDpi
    // S4.2: icon load failures are logged, not silently letter-tiled.
    // iconFor logs the getIcon step (AppModel); the toBitmap step logs
    // here — the S4.1 audit could not pin which step failed because
    // neither logged anything.
    val iconBitmaps = remember(apps, densityDpi) {
        apps.associate { app ->
            app.component.flattenToString() to try {
                appModel.iconFor(app, densityDpi)?.toBitmap()
            } catch (e: Exception) {
                android.util.Log.d(
                    "RosieIcons",
                    "toBitmap FAILED ${app.label} (${app.component.flattenToString()}): ${e.javaClass.simpleName}",
                )
                null
            }
        }
    }

    // Unplaced home items (cell == -1: S1 DB rows / v1 backup restores)
    // display in the first free cells of the centre pane, bottom row first.
    val placedCells: Map<Pair<Int, Int>, HomeItem> = remember(homeItems) {
        val map = mutableMapOf<Pair<Int, Int>, HomeItem>()
        val free = (RosieTokens.STARTER_FIRST_CELL until RosieTokens.CELLS_PER_PANE).toMutableList()
        for (item in homeItems) {
            if (item.cell in 0 until RosieTokens.CELLS_PER_PANE) {
                map[item.pane to item.cell] = item
            }
        }
        for (item in homeItems) {
            if (item.cell !in 0 until RosieTokens.CELLS_PER_PANE) {
                val cell = free.firstOrNull { (RosieTokens.HOME_PANE to it) !in map } ?: continue
                free.remove(cell)
                map[RosieTokens.HOME_PANE to cell] = item
            }
        }
        map
    }

    // --- pager: 7 panes × 201, centre page 703 = Home (index 3) ---------
    val pagerState = rememberPagerState(
        initialPage = RosieTokens.PAGER_HOME_PAGE,
        pageCount = { RosieTokens.PANE_COUNT * RosieTokens.PAGER_REPEATS },
    )
    var prevPane by remember { mutableStateOf(RosieTokens.HOME_PANE) }

    // --- UI state ---------------------------------------------------------
    var pocketOpen by remember { mutableStateOf(false) }
    var drawerOpen by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var dragApp by remember { mutableStateOf<RosieApp?>(null) }
    var dragSource by remember { mutableStateOf<String?>(null) } // drawer|workspace|pocket
    var dragOriginPane by remember { mutableStateOf(-1) }
    var dragOriginCell by remember { mutableStateOf(-1) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var rejectMsg by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<RosieApp?>(null) }
    var renameOrigin by remember { mutableStateOf("home") }
    var renameText by remember { mutableStateOf("") }
    var drawerQuery by remember { mutableStateOf("") }
    var rejectedDrops by remember { mutableStateOf(0) }

    // Phone pill: resolved at runtime via ACTION_DIAL (D7 — fixed chrome,
    // never a model item, never a prediction). Never a blue fill (D-S30).
    val phoneApp = remember(apps) {
        val component = StarterSetPhone.resolve(context)
        component?.let { byComponent[it] }
    }

    // --- S4 ring Easter egg: 4 shortcut slots (Phone / Messages /
    //     Camera / Clock), resolved at runtime; a slot that does not
    //     resolve is shown greyed out and does nothing. ---------------
    var ringOpen by remember { mutableStateOf(false) }
    val ringShortcuts = remember(apps) {
        val phone = StarterSetPhone.resolve(context)?.let { byComponent[it] }
        val messages = resolveMessagesComponent(context)?.let { byComponent[it] }
        val camera = resolveCameraComponent(context)?.let { byComponent[it] }
        val clock = resolveClockComponent(context)?.let { byComponent[it] }
        listOf(
            RingShortcut("Phone", phone),
            RingShortcut("Messages", messages),
            RingShortcut("Camera", camera),
            RingShortcut("Clock", clock),
        )
    }
    LaunchedEffect(ringShortcuts) {
        val resolved = ringShortcuts.count { it.app != null }
        onLog(
            "RING shortcuts resolved $resolved/4: " +
                ringShortcuts.joinToString { "${it.label}=${if (it.app != null) "yes" else "NO"}" },
        )
    }

    // --- S4 tap targets: Clock app + weather/forecast app. --------------
    // Clock: AlarmClock intent first; fall back to any installed app
    // labelled "Clock". Weather: CATEGORY_APP_WEATHER first; fall back
    // to any installed app whose label/package mentions weather. If
    // nothing resolves, the tap does nothing and the log says so — no
    // fake forecast screen is ever shown.
    fun openClockApp() {
        val clockComponent = resolveClockComponent(context)
        val clockApp = clockComponent?.let { byComponent[it] }
            ?: apps.firstOrNull { it.label.toString().equals("Clock", ignoreCase = true) }
        if (clockApp != null) {
            onLaunchApp(clockApp)
            onLog("CLOCK opened ${clockApp.label}")
        } else {
            android.widget.Toast.makeText(context, "No Clock app found", android.widget.Toast.LENGTH_SHORT).show()
            onLog("CLOCK no Clock app resolves on this device — tap does nothing")
        }
    }
    fun openWeatherApp() {
        val weatherIntent = android.content.Intent(android.content.Intent.ACTION_MAIN)
            .addCategory("android.intent.category.APP_WEATHER")
        val weatherComponent = resolveComponent(context, weatherIntent)
        val weatherApp = weatherComponent?.let { byComponent[it] }
            ?: apps.firstOrNull {
                it.label.toString().contains("weather", ignoreCase = true) ||
                    it.component.packageName.contains("weather", ignoreCase = true)
            }
        if (weatherApp != null) {
            onLaunchApp(weatherApp)
            onLog("WEATHER opened ${weatherApp.label}")
        } else {
            android.widget.Toast.makeText(context, "No weather app installed", android.widget.Toast.LENGTH_SHORT).show()
            onLog("WEATHER no weather app resolves on this device — tap does nothing (no fake forecast shown)")
        }
    }

    // --- S3 material: one HazeState per screen --------------------------
    // Light Rosie / Dark Rosie (Flint) follow the SYSTEM setting (S8's
    // theme picker is later — for S3 there is no picker).
    val dark = isSystemInDarkTheme()
    val hazeState = rememberHazeState()
    var forceOpaque by remember { mutableStateOf(false) }
    var signals by remember { mutableStateOf(readMaterialSignals(context)) }
    // Tier is derived from the live signals + the diagnostics override,
    // so it is never a stale capture.
    val tier = resolveTier(signals, forceOpaque)
    var diagnosticsOpen by remember { mutableStateOf(false) }

    // Re-read the real signals every 5 s (Battery Saver / thermal /
    // window-blur toggles can change while Rosie runs); log tier changes.
    LaunchedEffect(Unit) {
        onLog("MATERIAL signals: ${signals.describe()}")
        var last = signals
        while (true) {
            delay(5000)
            val fresh = readMaterialSignals(context)
            if (fresh != last) {
                last = fresh
                signals = fresh
            }
        }
    }
    LaunchedEffect(tier) {
        onLog("MATERIAL tier=${tier.name} (${tier.label()}) style: ${styleSummary(dark, tier)}")
        if (tier == MaterialTier.OPAQUE) {
            onLog("MATERIAL Tier-3 fallback engaged — DEGRADATION, not the material")
        }
    }

    // Glass styles (S0 P7 mapping). Null when tier == OPAQUE — the caller
    // must use the Tier-3 fallback fill instead (and say so).
    val dockStyle = remember(dark, tier) {
        rosieGlassStyle(dark, tier, RoundedCornerShape(50))
    }
    // (S4.2: no pillStyle any more — the Phone pill has no separate
    // capsule; it is white handset + white "Phone" on the dock glass.)
    val drawerStyle = remember(dark, tier) { rosieDrawerStyle(dark, tier) }
    // S4 clock tile: same glass family, 24dp tile radius (S0 P7).
    val clockStyle = remember(dark, tier) {
        rosieGlassStyle(dark, tier, RoundedCornerShape(RosieTokens.CLOCK_TILE_RADIUS_DP))
    }

    // --- launcher-drawn wallpaper (the only thing Haze ever sees) --------
    // W2 photo is the default; W1 is the calibration pattern, W3 a pearl
    // gradient. Only the current wallpaper is held in memory.
    val wallpaperBitmap = remember(wallpaperChoice) {
        when (wallpaperChoice) {
            RosieTokens.WALLPAPER_W1 -> WallpaperArt.generateW1()
            RosieTokens.WALLPAPER_W3 -> WallpaperArt.generateW3()
            else -> BitmapFactory.decodeResource(context.resources, R.drawable.w2_photo)
        }
    }

    // Wallpaper scrolls with the panes (D-S18): the 2160 px-wide art is
    // two panes wide, so it translates at half the pager offset. The
    // shift is clamped to the art's bounds — after ~2 panes of drift the
    // wallpaper stops moving rather than sliding off-screen (the pager
    // itself is 7x201 virtual pages, so the raw offset is unbounded).
    val totalOffsetPages: Float =
        (pagerState.currentPage - RosieTokens.PAGER_HOME_PAGE) + pagerState.currentPageOffsetFraction
    val shiftPx = (totalOffsetPages * screenWidthPx * 0.5f)
        .coerceIn(0f, (WallpaperArt.WIDTH - screenWidthPx).coerceAtLeast(0f))
    // Dock-zone luminance, re-sampled when the wallpaper or the page
    // bucket (nearest half-page) changes — never per frame.
    val pageBucket = (totalOffsetPages * 2f).roundToInt()
    val dockLuminance = remember(wallpaperBitmap, pageBucket) {
        dockZoneLuminance(wallpaperBitmap, shiftPx, screenWidthPx, density.density)
    }
    val dimScrim = dockLuminance > DIM_LUMINANCE_THRESHOLD
    LaunchedEffect(wallpaperChoice, pageBucket) {
        onLog(
            "WALLPAPER choice=$wallpaperChoice dockLuminance=${"%.2f".format(dockLuminance)} " +
                "scrim=$dimScrim (threshold $DIM_LUMINANCE_THRESHOLD)",
        )
    }

    // --- target registry: id -> rect in ROOT coords ----------------------
    // (boundsInRoot matches the root pointerInput offsets; boundsInWindow
    // would be off by the status-bar height.)
    val registry = remember { mutableStateMapOf<String, Rect>() }
    val registryKind = remember { mutableStateMapOf<String, DragEngine.TargetKind>() }
    fun register(id: String, kind: DragEngine.TargetKind, rect: Rect) {
        val old = registry[id]
        registry[id] = rect
        registryKind[id] = kind
        if (old == null) onLog("REGISTER $id kind=$kind rect=${rect.toRectString()}")
    }

    // --- DragEngine self-check: prove the rule can be observed -----------
    LaunchedEffect(Unit) {
        val probe = listOf(
            DragEngine.Target("pocket", DragEngine.TargetKind.POCKET, Rect(0f, 0f, 100f, 100f)),
            DragEngine.Target("cell:3:12", DragEngine.TargetKind.WORKSPACE_CELL, Rect(0f, 0f, 100f, 100f)),
            DragEngine.Target("dock", DragEngine.TargetKind.DOCK, Rect(0f, 0f, 100f, 100f)),
        )
        val winner = DragEngine.resolve(probe, Offset(50f, 50f))
        onLog("DRAG-SELFTEST overlap pocket-vs-cell-vs-dock winner=${winner?.id} (expect pocket)")
    }

    // --- wrap tracking ----------------------------------------------------
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { page ->
            val idx = DragEngine.paneIndex(page)
            if (idx != prevPane) {
                val wrapped = (prevPane == 6 && idx == 0) || (prevPane == 0 && idx == 6)
                if (wrapped) onLog("WRAP prev=$prevPane now=$idx indicator=$idx OK")
                prevPane = idx
            }
        }
    }

    // --- reject banner auto-clear -----------------------------------------
    LaunchedEffect(rejectMsg) {
        if (rejectMsg != null) {
            delay(2000)
            rejectMsg = null
        }
    }

    // --- edge paging while dragging (move items across panes) -------------
    val edgePx = with(density) { 48.dp.toPx() }
    LaunchedEffect(dragging) {
        if (!dragging) return@LaunchedEffect
        while (dragging) {
            delay(120)
            when {
                dragOffset.x < edgePx -> {
                    val target = (pagerState.currentPage - 1).coerceAtLeast(0)
                    if (target != pagerState.currentPage) {
                        pagerState.animateScrollToPage(target)
                        onLog("DRAG edge-page left -> pane ${DragEngine.paneIndex(target)}")
                        delay(400)
                    }
                }
                dragOffset.x > screenWidthPx - edgePx -> {
                    val target = (pagerState.currentPage + 1)
                        .coerceAtMost(RosieTokens.PANE_COUNT * RosieTokens.PAGER_REPEATS - 1)
                    if (target != pagerState.currentPage) {
                        pagerState.animateScrollToPage(target)
                        onLog("DRAG edge-page right -> pane ${DragEngine.paneIndex(target)}")
                        delay(400)
                    }
                }
            }
        }
    }

    // --- predictive back: drawer first, then Pocket -----------------------
    BackHandler(enabled = drawerOpen) {
        drawerOpen = false
        onLog("BACK drawer closed (predictive back)")
    }
    BackHandler(enabled = pocketOpen && !drawerOpen) {
        pocketOpen = false
        onLog("BACK pocket closed (predictive back)")
    }
    // S4 ring: back dismisses it (tap elsewhere does too).
    BackHandler(enabled = ringOpen) {
        ringOpen = false
        onLog("RING dismissed (back)")
    }

    // --- drag handling (root-level: survives drawer dismissal) ------------
    fun startDrag(offset: Offset) {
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
        when {
            drawerHit != null -> {
                val app = byComponent[drawerHit.key.removePrefix("drawer:")] ?: return
                dragging = true
                dragApp = app
                dragSource = "drawer"
                dragOffset = offset
                // Drawer dismisses MID-DRAG; the Pocket opens on the homescreen.
                drawerOpen = false
                pocketOpen = true
                onLog("DRAG start app=${app.label} source=drawer — drawer dismissed mid-drag, pocket OPEN")
            }
            pocketHit != null -> {
                val app = byComponent[pocketHit.key.removePrefix("pocketitem:")] ?: return
                dragging = true
                dragApp = app
                dragSource = "pocket"
                dragOffset = offset
                pocketOpen = true
                onLog("DRAG start app=${app.label} source=pocket — pocket stays OPEN")
            }
            cellHit != null -> {
                val parts = cellHit.key.split(":")
                val pane = parts.getOrNull(1)?.toIntOrNull() ?: return
                val cell = parts.getOrNull(2)?.toIntOrNull() ?: return
                val item = placedCells[pane to cell] ?: run {
                    onLog("DRAG start on empty cell $pane:$cell — no drag")
                    return
                }
                val app = byComponent[item.componentName] ?: return
                dragging = true
                dragApp = app
                dragSource = "workspace"
                dragOriginPane = pane
                dragOriginCell = cell
                dragOffset = offset
                pocketOpen = true
                onLog("DRAG start app=${app.label} source=workspace pane=$pane cell=$cell — pocket OPEN")
            }
            else -> {
                onLog("DRAG start on empty space — no drag")
                return
            }
        }
    }

    fun endDrag() {
        if (!dragging) return
        val app = dragApp ?: return
        val point = dragOffset
        val targets = registry.entries.mapNotNull { (id, rect) ->
            val kind = registryKind[id] ?: return@mapNotNull null
            if (id == "pocket" || id.startsWith("cell:") || id == "dock" ||
                id == "editpill" || id == "removepill" || id.startsWith("pocketitem:")
            ) {
                DragEngine.Target(id, kind, rect)
            } else {
                null
            }
        }
        val winner = DragEngine.resolve(targets, point)
        // Pocket stays OPEN during the whole drag by construction: no drag
        // callback ever sets pocketOpen=false. Log the fact at the drop.
        onLog(
            "DROP app=${app.label} source=$dragSource point=${point.x.roundToInt()},${point.y.roundToInt()} " +
                "winner=${winner?.id ?: "none"} pocketOpen=$pocketOpen",
        )
        val component = app.component.flattenToString()
        when {
            winner?.id == "pocket" -> {
                if (pocketItems.any { it.componentName == component }) {
                    onLog("DROP ${app.label} already in pocket — no duplicate (dedup)")
                } else {
                    repository.addToPocket(component, 0L, app.label.toString())
                    if (dragSource == "workspace") repository.removeFromWorkspace(component)
                    onLog("DROP ${app.label} -> POCKET (placed)")
                }
            }
            winner?.id?.startsWith("pocketitem:") == true -> {
                val before = winner.id.removePrefix("pocketitem:")
                val current = pocketItems.map { it.componentName }
                val desired = current.filter { it != component }.toMutableList()
                val at = desired.indexOf(before).coerceAtLeast(0)
                desired.add(at, component)
                if (dragSource == "pocket") {
                    repository.reorderPocket(desired)
                    onLog("DROP ${app.label} -> POCKET reorder before $before")
                } else {
                    repository.placeInPocket(component, 0L, app.label.toString(), desired)
                    if (dragSource == "workspace") repository.removeFromWorkspace(component)
                    onLog("DROP ${app.label} -> POCKET at position $at")
                }
            }
            winner?.id?.startsWith("cell:") == true -> {
                val parts = winner.id.split(":")
                val pane = parts.getOrNull(1)?.toIntOrNull()
                val cell = parts.getOrNull(2)?.toIntOrNull()
                if (pane == null || cell == null) {
                    onLog("DROP ${app.label} -> cell? unparsed — bounce-back")
                } else {
                    val occupant = placedCells[pane to cell]
                    if (occupant != null && occupant.componentName != component) {
                        rejectedDrops++
                        val occupantLabel = byComponent[occupant.componentName]?.label ?: occupant.label
                        rejectMsg = "Cell occupied by $occupantLabel — drop rejected"
                        onLog("DROP ${app.label} -> cell $pane:$cell OCCUPIED by $occupantLabel — REJECTED + bounce-back (never stacked)")
                        Toast.makeText(context, "That cell is occupied", Toast.LENGTH_SHORT).show()
                    } else {
                        repository.moveToWorkspace(component, 0L, app.label.toString(), pane, cell)
                        onLog("DROP ${app.label} -> workspace pane=$pane cell=$cell (placed)")
                    }
                }
            }
            winner?.id == "editpill" -> {
                if (dragSource == "drawer") {
                    onLog("DROP ${app.label} -> EDIT: drawer app is not placed — bounce-back")
                } else {
                    renameTarget = app
                    renameOrigin = if (dragSource == "pocket") "pocket" else "home"
                    renameText = app.label.toString()
                    onLog("DROP ${app.label} -> EDIT: rename dialog opened (window blur ${DIALOG_BLUR_RADIUS_PX}px, crossBlur=${signals.crossWindowBlurEnabled})")
                }
            }
            winner?.id == "removepill" -> {
                if (dragSource == "workspace") repository.removeFromWorkspace(component)
                if (dragSource == "pocket") repository.removeFromPocket(component)
                if (dragSource == "drawer") {
                    onLog("DROP ${app.label} -> REMOVE: drawer app is not placed — bounce-back")
                } else {
                    onLog("DROP ${app.label} -> REMOVE (removed from $dragSource)")
                }
            }
            winner?.id == "dock" -> {
                onLog("DROP ${app.label} -> DOCK: fixed chrome, not a drop target — bounce-back")
            }
            else -> {
                onLog("DROP ${app.label} -> no target — cancelled, bounce-back to origin")
            }
        }
        dragging = false
        dragApp = null
        dragSource = null
        dragOriginPane = -1
        dragOriginCell = -1
    }

    fun checkSlots() {
        val appsSlot = registry["slot:apps"]
        val phoneSlot = registry["slot:phone"]
        val pocketSlot = registry["slot:pocket"]
        if (appsSlot == null || phoneSlot == null || pocketSlot == null) {
            onLog("CHECK SLOTS FAIL: not all slots registered yet")
            return
        }
        val overlap = appsSlot.overlaps(phoneSlot) || phoneSlot.overlaps(pocketSlot) || appsSlot.overlaps(pocketSlot)
        val heightOk = abs((appsSlot.height / density.density) - RosieTokens.DOCK_HEIGHT_DP.value) <= 4
        onLog(
            "CHECK SLOTS apps=${appsSlot.toRectString()} phone=${phoneSlot.toRectString()} " +
                "pocket=${pocketSlot.toRectString()} overlap=$overlap heightOk=$heightOk " +
                if (!overlap && heightOk) "PASS" else "FAIL",
        )
    }

    // --- workspace shrink measurement -------------------------------------
    var lastWorkspaceHeight by remember { mutableStateOf(0) }
    fun onWorkspaceMeasured(heightPx: Int) {
        if (lastWorkspaceHeight != 0 && heightPx != lastWorkspaceHeight) {
            onLog(
                "WORKSPACE height $lastWorkspaceHeight -> $heightPx px " +
                    "(delta ${heightPx - lastWorkspaceHeight}) pocketOpen=$pocketOpen",
            )
        }
        lastWorkspaceHeight = heightPx
    }

    val filteredApps = remember(apps, drawerQuery) {
        if (drawerQuery.isBlank()) apps
        else apps.filter { it.label.toString().contains(drawerQuery, ignoreCase = true) }
    }

    Box(
        Modifier
            .fillMaxSize()
            // Stable key on purpose: `dragging` and `drawerOpen` both
            // change MID-DRAG (drag start opens the pocket / dismisses the
            // drawer). Keying on them would restart — and cancel — the
            // in-progress gesture.
            .pointerInput(Unit) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { offset -> startDrag(offset) },
                    onDragEnd = { endDrag() },
                    onDragCancel = {
                        dragging = false
                        dragApp = null
                        onLog("DRAG cancelled — bounce-back")
                    },
                    onDrag = { _, dragAmount -> dragOffset += dragAmount },
                )
            },
    ) {
        // --- launcher-drawn wallpaper: the Haze source, translated with
        //     the pager offset (D-S18). The system wallpaper is NEVER
        //     read for blur — this art is the only thing Haze ever sees.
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
                    .offset { IntOffset(-shiftPx.roundToInt(), 0) },
            )
        }

        Column(
            Modifier
                .fillMaxSize()
                // S4.2 (audit R8 + gesture-bar overlap): the content
                // starts BELOW the status bar. S4.3 (D-S7): the dock
                // sits FLUSH at the screen bottom — there is NO
                // navigationBarsPadding on this Column any more, so no
                // bottom inset lifts the dock and no grass shows under
                // it; the system gesture bar sits ON the dock glass.
                // The wallpaper behind keeps drawing edge-to-edge (it
                // is a sibling Box with no insets). Hero top lands at
                // status-bar + the pane's 8dp — ~y100px on the 10a,
                // vs y25px before S4.2.
                .statusBarsPadding(),
        ) {
            // --- onboarding (first run) ----------------------------------
            if (!onboardingDone) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                        .background(Color(0xFFE8F3FB), RoundedCornerShape(16.dp))
                        .padding(14.dp),
                ) {
                    Column {
                        Text("Welcome to Rosie Home", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Tap below to make Rosie your Home app — Android will ask you to confirm.",
                            fontSize = 14.sp,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                onRequestHomeRole()
                                onFinishOnboarding()
                            }) { Text("Set Rosie as Home") }
                            OutlinedButton(onClick = onFinishOnboarding) { Text("Later") }
                        }
                    }
                }
            }

            // --- reject feedback -----------------------------------------
            if (rejectMsg != null) {
                Text(
                    rejectMsg!!,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFB3261E))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }

            // --- carousel: 7 panes, centre = Home, 3D tilt ---------------
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onGloballyPositioned { coords -> onWorkspaceMeasured(coords.size.height) },
            ) {
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = !dragging,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    val idx = DragEngine.paneIndex(page)
                    val pageOffset = (page - pagerState.currentPage) + pagerState.currentPageOffsetFraction
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                // 3D tilt: one tilt per pane (plan §3 S2).
                                // cameraDistance + TransformOrigin named explicitly.
                                // Reduce Motion (animation scale 0) flattens the
                                // pager — the tilt is motion, the glass is not.
                                val tilt = !signals.reduceMotion
                                rotationY = if (tilt) pageOffset * -18f else 0f
                                cameraDistance = 12f * density.density
                                transformOrigin = TransformOrigin(0.5f, 0.5f)
                                scaleX = if (tilt) 1f - 0.08f * abs(pageOffset) else 1f
                                scaleY = if (tilt) 1f - 0.08f * abs(pageOffset) else 1f
                                alpha = if (tilt) 1f - 0.25f * abs(pageOffset).coerceIn(0f, 1f) else 1f
                            },
                    ) {
                        WorkspacePane(
                            pane = idx,
                            placedCells = placedCells,
                            byComponent = byComponent,
                            iconBitmaps = iconBitmaps,
                            appModel = appModel,
                            hero = if (clockVisible) {
                                {
                                    FlipClockHero(
                                        hazeState = hazeState,
                                        dark = dark,
                                        clockStyle = clockStyle,
                                        dimScrim = dimScrim,
                                        onOpenClock = { openClockApp() },
                                        onOpenWeather = { openWeatherApp() },
                                        // S4.2: the ring closes the
                                        // Pocket when it opens (audit
                                        // item 15 — no more ring over an
                                        // open Pocket).
                                        onRingOpen = {
                                            if (pocketOpen) {
                                                pocketOpen = false
                                                onLog("RING opened — pocket closed")
                                            }
                                            ringOpen = true
                                        },
                                        onLog = onLog,
                                    )
                                }
                            } else {
                                null
                            },
                            onRegister = { id, rect -> register(id, DragEngine.TargetKind.WORKSPACE_CELL, rect) },
                            onLaunchApp = onLaunchApp,
                        )
                    }
                }
            }

            // --- Edit / Remove pills while dragging ------------------------
            if (dragging) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                ) {
                    Box(
                        Modifier
                            .background(Color(0xFF16324A), RoundedCornerShape(50))
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                            .onGloballyPositioned { coords ->
                                register("editpill", DragEngine.TargetKind.DOCK, coords.boundsInRoot())
                            },
                        contentAlignment = Alignment.Center,
                    ) { Text("Edit", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                    Box(
                        Modifier
                            .background(Color(0xFFB3261E), RoundedCornerShape(50))
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                            .onGloballyPositioned { coords ->
                                register("removepill", DragEngine.TargetKind.DOCK, coords.boundsInRoot())
                            },
                        contentAlignment = Alignment.Center,
                    ) { Text("Remove", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                }
            }

            // --- Pocket: sibling ABOVE the dock; workspace shrinks while open.
            if (pocketOpen) {
                PocketStrip(
                    pocketItems = pocketItems,
                    byComponent = byComponent,
                    iconBitmaps = iconBitmaps,
                    hazeState = hazeState,
                    dark = dark,
                    dockStyle = dockStyle,
                    dimScrim = dimScrim,
                    onRegisterPocket = { rect -> register("pocket", DragEngine.TargetKind.POCKET, rect) },
                    onRegisterItem = { id, rect -> register(id, DragEngine.TargetKind.POCKET, rect) },
                    onLaunchApp = onLaunchApp,
                )
            }

            // --- Rosie dock: custom Layout, self-measured. The arc
            //     LINE page indicator is drawn ON the dock's top edge
            //     inside RosieDock (D-S29, S4.2) — it is not a separate
            //     element stacked above the dock any more, so the
            //     indicator-to-dock gap is 0px by construction.
            RosieDock(
                phoneApp = phoneApp,
                hazeState = hazeState,
                dark = dark,
                dockStyle = dockStyle,
                dimScrim = dimScrim,
                showIndicator = !pocketOpen,
                paneIndex = DragEngine.paneIndex(pagerState.currentPage),
                onOpenDrawer = {
                    drawerOpen = true
                    onLog("DRAWER opened from dock")
                },
                onTogglePocket = {
                    pocketOpen = !pocketOpen
                    onLog("POCKET open=$pocketOpen (dock button)")
                },
                onLaunchPhone = {
                    phoneApp?.let(onLaunchApp)
                        ?: Toast.makeText(context, "No phone app found", Toast.LENGTH_SHORT).show()
                },
                onRegister = { id, kind, rect -> register(id, kind, rect) },
            )
        }

        // --- drawer overlay (dismisses mid-drag) ---------------------------
        if (drawerOpen) {
            DrawerOverlay(
                apps = filteredApps,
                query = drawerQuery,
                onQueryChange = { drawerQuery = it },
                iconBitmaps = iconBitmaps,
                hazeState = hazeState,
                dark = dark,
                drawerStyle = drawerStyle,
                onRegister = { id, rect -> register(id, DragEngine.TargetKind.WORKSPACE_CELL, rect) },
                onLaunchApp = onLaunchApp,
                onClose = {
                    drawerOpen = false
                    onLog("DRAWER closed")
                },
                onOpenDiagnostics = {
                    diagnosticsOpen = true
                    onLog("DIAGNOSTICS opened")
                },
                clockVisible = clockVisible,
                onClockVisibleChange = onClockVisibleChange,
                onRequestHomeRole = onRequestHomeRole,
                onOpenHomeSettings = onOpenHomeSettings,
            )
        }

        // --- hidden diagnostics screen (for Robert's eye, not a
        //     settings screen): current tier, blur radius, tint, Haze
        //     flag — and, since S4.2, everything that used to be the
        //     drawer footer (Home-role lines, app count, seed status,
        //     status line, backup/crash export, slot check, log dump).
        //     The product drawer keeps only product controls.
        if (diagnosticsOpen) {
            MaterialDiagnostics(
                dark = dark,
                tier = tier,
                signals = signals,
                dockLuminance = dockLuminance,
                dimScrim = dimScrim,
                wallpaperChoice = wallpaperChoice,
                onWallpaperChange = onWallpaperChange,
                forceOpaque = forceOpaque,
                onForceOpaqueChange = { value ->
                    forceOpaque = value
                    onLog("MATERIAL force Tier-3 fallback=$value (diagnostics switch)")
                },
                hazeState = hazeState,
                drawerStyle = drawerStyle,
                homeRoleHeld = homeRoleHeld,
                preferredHome = preferredHome,
                statusLine = statusLine,
                eventLog = eventLog,
                seedLog = seedLog,
                privateAppsHidden = privateAppsHidden,
                profilesSeen = profilesSeen,
                hasCrash = hasCrash,
                seedRan = seedRan,
                appCount = apps.size,
                onCheckSlots = { checkSlots() },
                onExportBackup = onExportBackup,
                onImportBackup = onImportBackup,
                onExportCrash = onExportCrash,
                onClose = {
                    diagnosticsOpen = false
                    onLog("DIAGNOSTICS closed")
                },
                onLog = onLog,
            )
        }

        // --- S4 ring Easter egg overlay (cosmetic only) ------------------
        if (ringOpen) {
            RingOverlay(
                shortcuts = ringShortcuts,
                iconBitmaps = iconBitmaps,
                onLaunch = { app, via ->
                    ringOpen = false
                    onLaunchApp(app)
                    onLog("RING launched ${app.label} via $via")
                },
                onDismiss = { ringOpen = false },
                onLog = onLog,
            )
        }

        // --- drag floating chip ---------------------------------------------
        if (dragging && dragApp != null) {
            val app = dragApp!!
            Box(
                Modifier
                    .offset { IntOffset(dragOffset.x.roundToInt() - 28, dragOffset.y.roundToInt() - 28) }
                    .size(56.dp)
                    .background(RosieTokens.ACCENT, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                val bitmap = iconBitmaps[app.component.flattenToString()]
                if (bitmap != null) {
                    Image(bitmap = bitmap.asImageBitmap(), contentDescription = app.label.toString(), modifier = Modifier.size(48.dp))
                } else {
                    Text(app.label.take(2).toString().uppercase(), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // --- rename dialog (Edit pill): own window, blurred behind it ----
        if (renameTarget != null) {
            RenameDialog(
                dark = dark,
                crossBlur = signals.crossWindowBlurEnabled,
                title = "Rename ${renameTarget!!.label}",
                text = renameText,
                onTextChange = { renameText = it },
                onSave = {
                    val target = renameTarget!!
                    if (renameText.isNotBlank()) {
                        repository.renameItem(target.component.flattenToString(), renameOrigin, renameText.trim())
                        onLog("RENAME ${target.label} -> ${renameText.trim()} ($renameOrigin)")
                    }
                    renameTarget = null
                },
                onDismiss = { renameTarget = null },
            )
        }
    }
}

/**
 * Rename dialog (Edit pill): a real Dialog — its own window — so the
 * launcher behind it is blurred with Window.setBackgroundBlurRadius
 * (80 px, plan S3), the C-mode mechanism confined to the dialog window.
 * Haze cannot blur across windows, so the dialog surface itself is a
 * translucent pearl/Flint tint over the system-blurred launcher. When
 * cross-window blur is off the radius is a no-op and the dialog is just
 * the translucent surface — the dialog says which, on its face.
 */
@Composable
private fun RenameDialog(
    dark: Boolean,
    crossBlur: Boolean,
    title: String,
    text: String,
    onTextChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.setBackgroundBlurRadius(DIALOG_BLUR_RADIUS_PX)
            window?.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
        }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(
                    if (dark) RosieTokens.FLINT.copy(alpha = 0.88f)
                    else RosieTokens.PEARL.copy(alpha = 0.88f),
                )
                .padding(20.dp),
        ) {
            Column {
                Text(
                    title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (dark) Color.White else RosieTokens.SLOT_LABEL,
                )
                Text(
                    "Dialog window blur: ${DIALOG_BLUR_RADIUS_PX}px (cross-window blur ${if (crossBlur) "on" else "OFF — surface only"})",
                    fontSize = 11.sp,
                    color = if (dark) Color(0xFFB9C4CE) else Color(0xFF44505A),
                )
                Spacer(Modifier.height(12.dp))
                TextField(
                    value = text,
                    onValueChange = onTextChange,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    TextButton(onClick = onSave) { Text("Save") }
                }
            }
        }
    }
}

/**
 * Hidden diagnostics screen — for Robert's eye, NOT a settings screen.
 * Shows the current tier, blur radius, tint, Haze flag and every tier
 * signal, the wallpaper switcher, and a force-Tier-3 switch so the
 * degradation fallback can be looked at on demand. Since S4.2 it also
 * holds everything that used to be the drawer footer (Home-role lines,
 * app count, seed status, status line, backup/crash export, slot check,
 * log dump) — the product drawer no longer shows any of it.
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
private fun MaterialDiagnostics(
    dark: Boolean,
    tier: MaterialTier,
    signals: MaterialSignals,
    dockLuminance: Float,
    dimScrim: Boolean,
    wallpaperChoice: Int,
    onWallpaperChange: (Int) -> Unit,
    forceOpaque: Boolean,
    onForceOpaqueChange: (Boolean) -> Unit,
    hazeState: HazeState,
    drawerStyle: GlassStyle?,
    homeRoleHeld: Boolean?,
    preferredHome: Boolean?,
    statusLine: String,
    eventLog: List<String>,
    seedLog: List<String>,
    privateAppsHidden: Int,
    profilesSeen: Int,
    hasCrash: Boolean,
    seedRan: Boolean,
    appCount: Int,
    onCheckSlots: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onExportCrash: () -> Unit,
    onClose: () -> Unit,
    onLog: (String) -> Unit,
) {
    val labelColor = if (dark) Color.White else RosieTokens.SLOT_LABEL
    val hintColor = if (dark) Color(0xFFB9C4CE) else Color(0xFF44505A)
    Box(
        Modifier
            .fillMaxSize()
            .then(
                if (drawerStyle != null) {
                    Modifier.hazeGlass(input = HazeInput.Backdrop(hazeState), style = drawerStyle)
                } else {
                    Modifier.background(
                        if (dark) RosieTokens.FALLBACK_FILL_DARK else RosieTokens.FALLBACK_FILL,
                    )
                },
            ),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(16.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Material diagnostics", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = RosieTokens.ACCENT)
                OutlinedButton(onClick = onClose) { Text("Close") }
            }
            Spacer(Modifier.height(4.dp))
            Text("Hidden screen for Robert's eye — not a settings screen.", fontSize = 12.sp, color = hintColor)
            Spacer(Modifier.height(12.dp))
            Text("Tier: ${tier.name} — ${tier.label()}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = labelColor)
            Text("Style: ${styleSummary(dark, tier)}", fontSize = 13.sp, color = labelColor)
            Text("Haze flag (cross-window blur enabled): ${signals.crossWindowBlurEnabled}", fontSize = 13.sp, color = labelColor)
            Text("Dark mode (system): $dark — Flint #161616 in dark, Pearl #F4F7FA in light", fontSize = 13.sp, color = labelColor)
            Text(
                "Dock-zone luminance: ${"%.2f".format(dockLuminance)} — dim scrim (35% black): ${if (dimScrim) "ON" else "off"}",
                fontSize = 13.sp,
                color = labelColor,
            )
            Text("Dialog blur: ${DIALOG_BLUR_RADIUS_PX}px (Window.setBackgroundBlurRadius)", fontSize = 13.sp, color = labelColor)
            Spacer(Modifier.height(8.dp))
            Text("Signals: ${signals.describe()}", fontSize = 13.sp, color = labelColor)
            Text(
                "Android has no Reduce Transparency toggle — the wired equivalents are disable-window-blurs + cross-window blur (see log).",
                fontSize = 12.sp,
                color = hintColor,
            )
            Spacer(Modifier.height(12.dp))
            Text("Wallpaper", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = labelColor)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onWallpaperChange(RosieTokens.WALLPAPER_W1); onLog("WALLPAPER -> W1 calibration") }) {
                    Text(if (wallpaperChoice == RosieTokens.WALLPAPER_W1) "W1 ●" else "W1")
                }
                OutlinedButton(onClick = { onWallpaperChange(RosieTokens.WALLPAPER_W2); onLog("WALLPAPER -> W2 photo") }) {
                    Text(if (wallpaperChoice == RosieTokens.WALLPAPER_W2) "W2 photo ●" else "W2 photo")
                }
                OutlinedButton(onClick = { onWallpaperChange(RosieTokens.WALLPAPER_W3); onLog("WALLPAPER -> W3 pearl") }) {
                    Text(if (wallpaperChoice == RosieTokens.WALLPAPER_W3) "W3 ●" else "W3")
                }
            }
            Text(
                "W1 = calibration pattern (blur measuring tool). W2 = mountain-lake photo (default). W3 = plain pearl gradient.",
                fontSize = 12.sp,
                color = hintColor,
            )
            Spacer(Modifier.height(12.dp))
            Text("Fallback test", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = labelColor)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onForceOpaqueChange(!forceOpaque) }) {
                    Text(if (forceOpaque) "Tier-3 fallback FORCED — tap to restore glass" else "Force Tier-3 fallback")
                }
            }
            Text(
                "Forcing Tier 3 shows the near-opaque degradation fallback. It is NOT the material — turn it off to see the real glass again.",
                fontSize = 12.sp,
                color = hintColor,
            )
            Spacer(Modifier.height(12.dp))
            // --- Launcher state (moved here from the drawer footer, S4.2) ---
            Text("Rosie — 0.1.0-s4.2", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = labelColor)
            Text("Home role held: ${homeRoleHeld?.toString() ?: "…"}", fontSize = 13.sp, color = labelColor)
            Text("Preferred Home: ${preferredHome?.toString() ?: "…"}", fontSize = 13.sp, color = labelColor)
            Text("Apps listed: $appCount (profiles: $profilesSeen, private-space hidden: $privateAppsHidden)", fontSize = 13.sp, color = labelColor)
            Text("Starter set seeded this run: $seedRan", fontSize = 13.sp, color = labelColor)
            Text(statusLine, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = labelColor)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onExportBackup) { Text("Export backup") }
                OutlinedButton(onClick = onImportBackup) { Text("Import backup") }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onExportCrash, enabled = hasCrash) {
                    Text(if (hasCrash) "Export last crash" else "No crash saved")
                }
                OutlinedButton(onClick = onCheckSlots) { Text("Check dock slots") }
            }
            Spacer(Modifier.height(12.dp))
            Text("Log", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = labelColor)
            for (line in eventLog.take(8)) {
                Text(line, fontSize = 11.sp, color = hintColor)
            }
            if (seedLog.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                for (line in seedLog.takeLast(4)) {
                    Text(line, fontSize = 11.sp, color = hintColor)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** One workspace pane: 4×4 grid of cells (empty cells are drop targets too). */
@Composable
private fun WorkspacePane(
    pane: Int,
    placedCells: Map<Pair<Int, Int>, HomeItem>,
    byComponent: Map<String, RosieApp>,
    iconBitmaps: Map<String, Bitmap?>,
    appModel: AppModel,
    hero: (@Composable () -> Unit)? = null,
    onRegister: (String, Rect) -> Unit,
    onLaunchApp: (RosieApp) -> Unit,
) {
    // Icon labels sit directly on the wallpaper (no glass): white with a
    // soft shadow, so they read over bright and dark art alike. (On the
    // W1 calibration pattern white-on-white stripes are unreadable by
    // construction — that wallpaper is a measuring tool, not a look.)
    val labelStyle = TextStyle(
        color = Color.White,
        shadow = Shadow(
            color = Color.Black.copy(alpha = 0.45f),
            offset = Offset(0f, 2f),
            blurRadius = 4f,
        ),
    )
    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // S4 hero: the flip clock + weather tile sits CENTRED on the
        // Home pane, above the workspace grid. Other panes show just
        // the grid — no labels (S4.2, audit R9: the "Pane N" /
        // "Pane 0 — News feed (v2)" debug labels are deleted; the
        // carousel is identified by the arc indicator only).
        if (pane == RosieTokens.HOME_PANE) {
            if (hero != null) {
                hero()
                Spacer(Modifier.height(8.dp))
            }
        }
        for (row in 0 until RosieTokens.GRID_ROWS) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                for (col in 0 until RosieTokens.GRID_COLS) {
                    val cell = row * RosieTokens.GRID_COLS + col
                    val item = placedCells[pane to cell]
                    val app = item?.let { byComponent[it.componentName] }
                    val label = when {
                        item == null -> ""
                        item.label.isNotEmpty() -> item.label
                        app != null -> app.label.toString()
                        else -> item.componentName.substringAfterLast("/")
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .size(72.dp, 84.dp)
                            .onGloballyPositioned { coords ->
                                onRegister("cell:$pane:$cell", coords.boundsInRoot())
                            }
                            .clickable(enabled = app != null) { app?.let(onLaunchApp) },
                    ) {
                        val bitmap = app?.let { iconBitmaps[it.component.flattenToString()] }
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = label,
                                modifier = Modifier.size(56.dp),
                            )
                        } else if (app != null) {
                            Box(
                                Modifier
                                    .size(56.dp)
                                    .background(RosieTokens.ACCENT, RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(label.take(1), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Spacer(Modifier.size(56.dp))
                        }
                        Spacer(Modifier.height(4.dp))
                        if (app != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    label,
                                    style = labelStyle.copy(fontSize = 12.sp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                                if (app.isWorkProfile) {
                                    Text(
                                        " (work)",
                                        style = labelStyle.copy(
                                            fontSize = 10.sp,
                                            color = Color.White.copy(alpha = 0.8f),
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The Dock Pocket: second dock ABOVE the main dock, same height, empty by default.
 *
 * S4.2 geometry (audit R2): the Pocket is an ARC BAND — top edge and
 * bottom edge are the same 880dp circle, 68dp apart (RosieArcBandShape).
 * Its bottom edge IS the dock's top edge (same circle, apexes touching),
 * so it nests onto the dock with zero gap at every x. Total height =
 * 68dp + the sagitta over its 387dp chord (~21.5dp) = ~90dp.
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
private fun PocketStrip(
    pocketItems: List<HomeItem>,
    byComponent: Map<String, RosieApp>,
    iconBitmaps: Map<String, Bitmap?>,
    hazeState: HazeState,
    dark: Boolean,
    dockStyle: GlassStyle?,
    dimScrim: Boolean,
    onRegisterPocket: (Rect) -> Unit,
    onRegisterItem: (String, Rect) -> Unit,
    onLaunchApp: (RosieApp) -> Unit,
) {
    val density = LocalDensity.current
    val labelColor = if (dark) Color.White else RosieTokens.SLOT_LABEL
    // Pocket chord = screen width less its 12dp side padding; the
    // sagitta (and therefore the height) is derived from that chord.
    val chordDp = LocalConfiguration.current.screenWidthDp.dp - 24.dp
    val sagittaDp = arcSagittaDp(chordDp, RosieTokens.ARC_RADIUS_DP)
    val radiusPx = with(density) { RosieTokens.ARC_RADIUS_DP.toPx() }
    val bandPx = with(density) { RosieTokens.DOCK_HEIGHT_DP.toPx() }
    Box(
        Modifier
            .fillMaxWidth()
            .height(RosieTokens.DOCK_HEIGHT_DP + sagittaDp)
            .padding(horizontal = 12.dp)
            .clip(RosieArcBandShape(radiusPx, bandPx))
            // Bright-content dimming: a 35% black scrim UNDER the glass
            // when the wallpaper behind the dock is bright (S0 P7).
            .then(
                if (dimScrim) Modifier.background(Color.Black.copy(alpha = DIM_SCRIM_ALPHA))
                else Modifier,
            )
            .onGloballyPositioned { coords -> onRegisterPocket(coords.boundsInRoot()) },
        contentAlignment = Alignment.Center,
    ) {
        // The material: real Haze glass — or the Tier-3 near-opaque
        // fallback when the tier is OPAQUE (a degradation, not the
        // material; the log says so when it engages).
        Box(
            Modifier
                .fillMaxSize()
                .then(
                    if (dockStyle != null) {
                        Modifier.hazeGlass(input = HazeInput.Backdrop(hazeState), style = dockStyle)
                    } else {
                        Modifier.background(
                            if (dark) RosieTokens.FALLBACK_FILL_DARK else RosieTokens.FALLBACK_FILL,
                        )
                    },
                ),
        )
        // Rim highlight following the Pocket's TOP arc (S4.2): Haze's
        // own refraction band follows a rounded rect, not the arc, so
        // the visible rim is drawn by hand from the same circle.
        Canvas(Modifier.fillMaxSize()) {
            val arc = arcTopPath(size, radiusPx)
            // 3px inside the edge: the clip would cut a stroke centred
            // on the edge itself, so the rim sits just inside it.
            translate(left = 0f, top = 3.dp.toPx()) {
                drawPath(arc, color = Color.White.copy(alpha = 0.35f), style = Stroke(width = 1.dp.toPx()))
            }
        }
        if (pocketItems.isEmpty()) {
            Text(
                "Drag apps here",
                color = labelColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
        } else {
            LazyRow(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(pocketItems, key = { it.componentName }) { item ->
                    val app = byComponent[item.componentName]
                    val label = if (item.label.isNotEmpty()) item.label else app?.label?.toString() ?: ""
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .onGloballyPositioned { coords ->
                                onRegisterItem("pocketitem:${item.componentName}", coords.boundsInRoot())
                            }
                            .clickable(enabled = app != null) { app?.let(onLaunchApp) },
                    ) {
                        val bitmap = app?.let { iconBitmaps[it.component.flattenToString()] }
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = label,
                                modifier = Modifier.size(56.dp),
                            )
                        } else {
                            Box(
                                Modifier
                                    .size(56.dp)
                                    .background(RosieTokens.ACCENT, RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(label.take(1), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text(label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = labelColor)
                    }
                }
            }
        }
    }
}

/**
 * The Rosie dock: custom Layout, self-measured. Bar = icon + 2×6dp
 * (68dp) + the TRUE-circle arc band (880dp radius -> ~24dp sagitta
 * over the full-width chord, S4.3), flush at the bottom of the screen
 * (D-S7 — the gesture bar sits on the dock, not in grass below it).
 * Three fixed chrome slots, each exactly one third of the width —
 * non-overlapping by construction. All Apps left, Phone pill centre
 * (white handset + white "Phone" on the dock glass, no separate
 * capsule — D-S30 / S4.2), Pocket right.
 *
 * Arc LINE page indicator (D-S29): drawn ON the dock's top edge by the
 * Canvas below — same circle as the clip (arcTopPath), so the gap is
 * 0px by construction; HIDDEN while the Pocket is open. Indication
 * only, never a scrubber. The rim highlight is also drawn here by
 * hand (Haze's refraction band follows a rounded rect, not the arc —
 * RosieMaterial.kt).
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
private fun RosieDock(
    phoneApp: RosieApp?,
    hazeState: HazeState,
    dark: Boolean,
    dockStyle: GlassStyle?,
    dimScrim: Boolean,
    showIndicator: Boolean,
    paneIndex: Int,
    onOpenDrawer: () -> Unit,
    onTogglePocket: () -> Unit,
    onLaunchPhone: () -> Unit,
    onRegister: (String, DragEngine.TargetKind, Rect) -> Unit,
) {
    val density = LocalDensity.current
    val labelColor = if (dark) Color.White else RosieTokens.SLOT_LABEL
    // Dock chord = full screen width; the sagitta (and therefore the
    // dock height) is derived from the 880dp radius and that chord.
    val sagittaDp = arcSagittaDp(LocalConfiguration.current.screenWidthDp.dp, RosieTokens.ARC_RADIUS_DP)
    val radiusPx = with(density) { RosieTokens.ARC_RADIUS_DP.toPx() }
    Box(
        Modifier
            .fillMaxWidth()
            .height(RosieTokens.DOCK_HEIGHT_DP + sagittaDp)
            .onGloballyPositioned { coords ->
                onRegister("dock", DragEngine.TargetKind.DOCK, coords.boundsInRoot())
            },
    ) {
        // Arc band: same shape as the indicator's curve, flush bottom.
        // The glass shape IS the arc (one shape, one truth) — the rim
        // refraction band follows the visible edge. Bright-content
        // dimming sits under the glass; the Tier-3 fallback replaces the
        // glass only when the tier is OPAQUE (a degradation, not the
        // material).
        Box(
            Modifier
                .fillMaxSize()
                .clip(RosieArcShape(radiusPx))
                .then(
                    if (dimScrim) Modifier.background(Color.Black.copy(alpha = DIM_SCRIM_ALPHA))
                    else Modifier,
                ),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .then(
                        if (dockStyle != null) {
                            Modifier.hazeGlass(input = HazeInput.Backdrop(hazeState), style = dockStyle)
                        } else {
                            Modifier.background(
                                if (dark) RosieTokens.FALLBACK_FILL_DARK else RosieTokens.FALLBACK_FILL,
                            )
                        },
                    ),
            )
        }
        // Arc-line indicator + rim, drawn ON the dock's top edge
        // (unclipped overlay — the clip above would cut a stroke
        // centred on the edge itself).
        if (showIndicator) {
            Canvas(Modifier.fillMaxSize()) {
                val arc = arcTopPath(size, radiusPx)
                // Rim highlight just inside the edge.
                translate(left = 0f, top = 3.dp.toPx()) {
                    drawPath(arc, color = Color.White.copy(alpha = 0.35f), style = Stroke(width = 1.dp.toPx()))
                }
                // Indicator line ON the edge: same circle as the clip.
                drawPath(arc, color = RosieTokens.ACCENT, style = Stroke(width = 2.dp.toPx()))
                val t = paneIndex / 6f
                val tick = arcPointAt(size.width, radiusPx, t)
                drawCircle(color = RosieTokens.ACCENT, radius = 5.dp.toPx(), center = tick)
            }
        }
        // Slots sit at the bottom of the band (below the arch rise).
        Layout(
            content = {
                // All Apps — left (fixed chrome).
                Box(
                    Modifier
                        .onGloballyPositioned { coords ->
                            onRegister("slot:apps", DragEngine.TargetKind.DOCK, coords.boundsInRoot())
                        }
                        .clickable(onClick = onOpenDrawer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Apps", color = labelColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                // Phone pill — centre (fixed chrome). S4.2: white
                // handset + white "Phone" drawn directly on the dock
                // glass (Hybrid Lab mock) — NO separate lighter
                // capsule, NO blue text. The dock material IS the pill.
                Box(
                    Modifier
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .onGloballyPositioned { coords ->
                            onRegister("slot:phone", DragEngine.TargetKind.DOCK, coords.boundsInRoot())
                        }
                        .clickable(onClick = onLaunchPhone),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_phone_handset),
                            contentDescription = "Phone",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Phone",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                // Pocket — right (fixed chrome).
                Box(
                    Modifier
                        .onGloballyPositioned { coords ->
                            onRegister("slot:pocket", DragEngine.TargetKind.DOCK, coords.boundsInRoot())
                        }
                        .clickable(onClick = onTogglePocket),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Pocket", color = labelColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(RosieTokens.DOCK_HEIGHT_DP)
                .offset { IntOffset(0, with(density) { sagittaDp.toPx() }.roundToInt()) },
        ) { measurables, constraints ->
            // Self-measuring: bar height = icon + 2×6dp, three fixed slots,
            // no shared container, no external sizing object.
            val heightPx = with(density) { RosieTokens.DOCK_HEIGHT_DP.toPx() }.roundToInt()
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

/** Basic drawer: alphabetical list, search at top, launch, drag-to-home.
 *
 * S4.2: the drawer is the PRODUCT drawer — app list, search, flip-clock
 * toggle, Set as Home. The diagnostics footer (version / Home-role
 * lines / app count / seed status / status line / backup+crash export /
 * slot check / log dump) moved to the hidden diagnostics screen; the
 * only diagnostics trace left here is the button that opens it.
 * Personalize (S8/v2) will own these controls eventually; until then
 * they stay here so Robert can reach them.
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
private fun DrawerOverlay(
    apps: List<RosieApp>,
    query: String,
    onQueryChange: (String) -> Unit,
    iconBitmaps: Map<String, Bitmap?>,
    hazeState: HazeState,
    dark: Boolean,
    drawerStyle: GlassStyle?,
    onRegister: (String, Rect) -> Unit,
    onLaunchApp: (RosieApp) -> Unit,
    onClose: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    clockVisible: Boolean,
    onClockVisibleChange: (Boolean) -> Unit,
    onRequestHomeRole: () -> Unit,
    onOpenHomeSettings: () -> Unit,
) {
    // The drawer stays an IN-WINDOW overlay (the drag handoff needs the
    // root pointerInput to see drawer drags — a Dialog window would break
    // it), so it wears the same in-window Haze glass as the dock, over
    // the same launcher-drawn wallpaper. Dialogs, which are their own
    // windows, use Window.setBackgroundBlurRadius instead (see
    // RenameDialog).
    val labelColor = if (dark) Color.White else RosieTokens.SLOT_LABEL
    val hintColor = if (dark) Color(0xFFB9C4CE) else Color(0xFF44505A)
    Box(
        Modifier
            .fillMaxSize()
            .then(
                if (drawerStyle != null) {
                    Modifier.hazeGlass(input = HazeInput.Backdrop(hazeState), style = drawerStyle)
                } else {
                    Modifier.background(
                        if (dark) RosieTokens.FALLBACK_FILL_DARK else RosieTokens.FALLBACK_FILL,
                    )
                },
            ),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(16.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("All apps", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = RosieTokens.ACCENT)
                OutlinedButton(onClick = onClose) { Text("Close") }
            }
            Spacer(Modifier.height(8.dp))
            TextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search apps") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Long-press an app and drag — the drawer dismisses mid-drag and the Pocket opens.",
                fontSize = 12.sp,
                color = hintColor,
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(apps, key = { it.component.flattenToString() }) { app ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                onRegister("drawer:${app.component.flattenToString()}", coords.boundsInRoot())
                            }
                            .clickable { onLaunchApp(app) }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val bitmap = iconBitmaps[app.component.flattenToString()]
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = app.label.toString(),
                                modifier = Modifier.size(40.dp),
                            )
                        } else {
                            Box(
                                Modifier
                                    .size(40.dp)
                                    .background(RosieTokens.ACCENT, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(app.label.take(1).toString(), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(app.label.toString(), fontSize = 15.sp, color = labelColor)
                        if (app.isWorkProfile) {
                            Text(" (work)", fontSize = 11.sp, color = hintColor)
                        }
                    }
                }
                if (apps.isEmpty()) {
                    item {
                        Text("No apps match “$query”.", fontSize = 14.sp, color = hintColor)
                    }
                }
                // --- Rosie controls (product controls only, S4.2) ------
                // The diagnostics footer used to live here; it now lives
                // in the hidden diagnostics screen. What stays: the
                // flip-clock toggle and Set as Home / Home settings.
                item {
                    Spacer(Modifier.height(16.dp))
                    // S4: flip-clock visibility toggle (position is locked;
                    // the clock can only be shown or hidden, never moved).
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onClockVisibleChange(!clockVisible) }) {
                            Text(if (clockVisible) "Flip clock: On — tap to hide" else "Flip clock: Off — tap to show")
                        }
                    }
                    Text(
                        "Flip clock: position locked, long-press the clock for the ring.",
                        fontSize = 12.sp,
                        color = hintColor,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onRequestHomeRole) { Text("Set as Home") }
                        OutlinedButton(onClick = onOpenHomeSettings) { Text("Home settings") }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onOpenDiagnostics) { Text("Diagnostics") }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

/** Resolve the device's phone app component at runtime (ACTION_DIAL) — D7. */
private object StarterSetPhone {
    fun resolve(context: android.content.Context): String? {
        return try {
            val intent = android.content.Intent(android.content.Intent.ACTION_DIAL)
            val info = context.packageManager.resolveActivity(
                intent,
                android.content.pm.PackageManager.MATCH_DEFAULT_ONLY,
            )?.activityInfo ?: return null
            "${info.packageName}/${info.name}"
        } catch (e: Exception) {
            null
        }
    }
}

private fun Drawable.toBitmap(): Bitmap {
    val width = intrinsicWidth.takeIf { it > 0 } ?: 96
    val height = intrinsicHeight.takeIf { it > 0 } ?: 96
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    setBounds(0, 0, width, height)
    draw(canvas)
    return bitmap
}

private fun Rect.toRectString(): String =
    "${left.roundToInt()},${top.roundToInt()},${right.roundToInt()},${bottom.roundToInt()}"
