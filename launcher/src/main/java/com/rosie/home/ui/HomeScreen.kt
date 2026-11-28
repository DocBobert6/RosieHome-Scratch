package com.rosie.home.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rosie.home.data.HomeItem
import com.rosie.home.data.LayoutRepository
import com.rosie.home.model.AppModel
import com.rosie.home.model.RosieApp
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
 *   icon + 2×6dp (68dp), flush-bottom arc band (radius 240dp /
 *   sagitta 16dp), three fixed chrome slots with non-overlapping rects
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
 * MATERIAL NOTE (S2, say plainly): the dock and Pocket wear a PLAIN
 * near-opaque fallback fill (Tier 3) here. Real Haze material is S3;
 * the fallback is NOT presented as the material.
 *
 * S1 flows kept working: Home-role flow, backup/restore, crash export,
 * maroon-rose icon — their controls now live in the drawer footer.
 */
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
    val iconBitmaps = remember(apps, densityDpi) {
        apps.associate { it.component.flattenToString() to appModel.iconFor(it, densityDpi)?.toBitmap() }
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
                    onLog("DROP ${app.label} -> EDIT: rename dialog opened")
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
        Column(Modifier.fillMaxSize().background(RosieTokens.PEARL)) {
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
                                rotationY = pageOffset * -18f
                                cameraDistance = 12f * density.density
                                transformOrigin = TransformOrigin(0.5f, 0.5f)
                                scaleX = 1f - 0.08f * abs(pageOffset)
                                scaleY = 1f - 0.08f * abs(pageOffset)
                                alpha = 1f - 0.25f * abs(pageOffset).coerceIn(0f, 1f)
                            },
                    ) {
                        WorkspacePane(
                            pane = idx,
                            placedCells = placedCells,
                            byComponent = byComponent,
                            iconBitmaps = iconBitmaps,
                            appModel = appModel,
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
                    onRegisterPocket = { rect -> register("pocket", DragEngine.TargetKind.POCKET, rect) },
                    onRegisterItem = { id, rect -> register(id, DragEngine.TargetKind.POCKET, rect) },
                    onLaunchApp = onLaunchApp,
                )
            }

            // --- Arc-line indicator: FLUSH with the top of the dock, same
            //     curve, zero gap; HIDDEN while the Pocket is open (D-S29).
            if (!pocketOpen) {
                ArcIndicator(paneIndex = DragEngine.paneIndex(pagerState.currentPage))
            }

            // --- Rosie dock: custom Layout, self-measured ------------------
            RosieDock(
                phoneApp = phoneApp,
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
                onRegister = { id, rect -> register(id, DragEngine.TargetKind.WORKSPACE_CELL, rect) },
                onLaunchApp = onLaunchApp,
                onClose = {
                    drawerOpen = false
                    onLog("DRAWER closed")
                },
                onCheckSlots = { checkSlots() },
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
                onRequestHomeRole = onRequestHomeRole,
                onOpenHomeSettings = onOpenHomeSettings,
                onExportBackup = onExportBackup,
                onImportBackup = onImportBackup,
                onExportCrash = onExportCrash,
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

        // --- rename dialog (Edit pill) --------------------------------------
        if (renameTarget != null) {
            AlertDialog(
                onDismissRequest = { renameTarget = null },
                title = { Text("Rename ${renameTarget!!.label}") },
                text = {
                    TextField(
                        value = renameText,
                        onValueChange = { renameText = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        val target = renameTarget!!
                        if (renameText.isNotBlank()) {
                            repository.renameItem(target.component.flattenToString(), renameOrigin, renameText.trim())
                            onLog("RENAME ${target.label} -> ${renameText.trim()} ($renameOrigin)")
                        }
                        renameTarget = null
                    }) { Text("Save") }
                },
                dismissButton = {
                    TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
                },
            )
        }
    }
}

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

/** One workspace pane: 4×4 grid of cells (empty cells are drop targets too). */
@Composable
private fun WorkspacePane(
    pane: Int,
    placedCells: Map<Pair<Int, Int>, HomeItem>,
    byComponent: Map<String, RosieApp>,
    iconBitmaps: Map<String, Bitmap?>,
    appModel: AppModel,
    onRegister: (String, Rect) -> Unit,
    onLaunchApp: (RosieApp) -> Unit,
) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (pane == RosieTokens.HOME_PANE) {
            Text(
                "HOME — flip clock + weather hero arrives in S4",
                color = Color(0xFF44505A),
                fontSize = 11.sp,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        } else {
            Text(
                "Pane $pane${if (pane == 0) " — News feed (v2)" else ""}",
                color = Color(0xFF44505A),
                fontSize = 11.sp,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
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
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    color = Color(0xFF16324A),
                                )
                                if (app.isWorkProfile) {
                                    Text(" (work)", fontSize = 10.sp, color = Color(0xFF8A94A0))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The Dock Pocket: second dock ABOVE the main dock, same height, empty by default. */
@Composable
private fun PocketStrip(
    pocketItems: List<HomeItem>,
    byComponent: Map<String, RosieApp>,
    iconBitmaps: Map<String, Bitmap?>,
    onRegisterPocket: (Rect) -> Unit,
    onRegisterItem: (String, Rect) -> Unit,
    onLaunchApp: (RosieApp) -> Unit,
) {
    val density = LocalDensity.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(RosieTokens.DOCK_HEIGHT_DP + RosieTokens.ARC_SAGITTA_DP)
            .padding(horizontal = 12.dp)
            .clip(ArcBandShape(with(density) { RosieTokens.ARC_SAGITTA_DP.toPx() }))
            // S2 Tier 3 fallback fill — near-opaque pearl, NOT the Haze material (S3).
            .background(RosieTokens.FALLBACK_FILL)
            .onGloballyPositioned { coords -> onRegisterPocket(coords.boundsInRoot()) },
        contentAlignment = Alignment.Center,
    ) {
        if (pocketItems.isEmpty()) {
            Text(
                "Drag apps here",
                color = RosieTokens.SLOT_LABEL,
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
                        Text(label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = RosieTokens.SLOT_LABEL)
                    }
                }
            }
        }
    }
}

/**
 * Arc LINE page indicator (D-S29): FLUSH with the top of the dock —
 * zero gap, EXACT SAME curve as the dock's arched top edge (same
 * radius/sagitta, same quadratic bezier), with a progress tick on the
 * arc at the current pane. Indication only, never a scrubber.
 */
@Composable
private fun ArcIndicator(paneIndex: Int) {
    val density = LocalDensity.current
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(RosieTokens.ARC_SAGITTA_DP + 4.dp),
    ) {
        val sag = with(density) { RosieTokens.ARC_SAGITTA_DP.toPx() }
        val p0 = Offset(0f, sag)
        val control = Offset(size.width / 2f, -sag)
        val p2 = Offset(size.width, sag)
        val path = Path().apply {
            moveTo(p0.x, p0.y)
            quadraticBezierTo(control.x, control.y, p2.x, p2.y)
        }
        drawPath(path, color = RosieTokens.ACCENT, style = Stroke(width = 2.dp.toPx()))
        val t = paneIndex / 6f
        val tick = DragEngine.bezierPoint(p0, control, p2, t)
        drawCircle(color = RosieTokens.ACCENT, radius = 5.dp.toPx(), center = tick)
    }
}

/**
 * The Rosie dock: custom Layout, self-measured. Bar = icon + 2×6dp
 * (68dp) + the 16dp arc sagitta, flush at the bottom. Three fixed
 * chrome slots, each exactly one third of the width — non-overlapping
 * by construction. All Apps left, Phone pill centre (in dock material,
 * NEVER a blue fill — D-S30), Pocket right.
 */
@Composable
private fun RosieDock(
    phoneApp: RosieApp?,
    onOpenDrawer: () -> Unit,
    onTogglePocket: () -> Unit,
    onLaunchPhone: () -> Unit,
    onRegister: (String, DragEngine.TargetKind, Rect) -> Unit,
) {
    val density = LocalDensity.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(RosieTokens.DOCK_HEIGHT_DP + RosieTokens.ARC_SAGITTA_DP)
            .onGloballyPositioned { coords ->
                onRegister("dock", DragEngine.TargetKind.DOCK, coords.boundsInRoot())
            },
    ) {
        // Arc band: same shape as the indicator's curve, flush bottom.
        // S2 Tier 3 fallback fill — near-opaque pearl, NOT Haze (S3).
        Box(
            Modifier
                .fillMaxSize()
                .clip(ArcBandShape(with(density) { RosieTokens.ARC_SAGITTA_DP.toPx() }))
                .background(RosieTokens.FALLBACK_FILL),
        )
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
                    Text("Apps", color = RosieTokens.SLOT_LABEL, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                // Phone pill — centre (fixed chrome, dock material, NOT blue).
                Box(
                    Modifier
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(RosieTokens.PHONE_PILL_FILL)
                        .onGloballyPositioned { coords ->
                            onRegister("slot:phone", DragEngine.TargetKind.DOCK, coords.boundsInRoot())
                        }
                        .clickable(onClick = onLaunchPhone),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Phone",
                        color = RosieTokens.ACCENT,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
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
                    Text("Pocket", color = RosieTokens.SLOT_LABEL, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(RosieTokens.DOCK_HEIGHT_DP)
                .offset { IntOffset(0, with(density) { RosieTokens.ARC_SAGITTA_DP.toPx() }.roundToInt()) },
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

/** Basic drawer: alphabetical list, search at top, launch, drag-to-home. */
@Composable
private fun DrawerOverlay(
    apps: List<RosieApp>,
    query: String,
    onQueryChange: (String) -> Unit,
    iconBitmaps: Map<String, Bitmap?>,
    onRegister: (String, Rect) -> Unit,
    onLaunchApp: (RosieApp) -> Unit,
    onClose: () -> Unit,
    onCheckSlots: () -> Unit,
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
    onRequestHomeRole: () -> Unit,
    onOpenHomeSettings: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onExportCrash: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(RosieTokens.PEARL.copy(alpha = 0.98f)),
    ) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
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
                color = Color(0xFF44505A),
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
                        Text(app.label.toString(), fontSize = 15.sp, color = RosieTokens.SLOT_LABEL)
                        if (app.isWorkProfile) {
                            Text(" (work)", fontSize = 11.sp, color = Color(0xFF8A94A0))
                        }
                    }
                }
                if (apps.isEmpty()) {
                    item {
                        Text("No apps match “$query”.", fontSize = 14.sp, color = Color(0xFF44505A))
                    }
                }
                // --- Rosie controls (S1 flows, kept working) --------------
                item {
                    Spacer(Modifier.height(16.dp))
                    Text("Rosie — 0.1.0-s2", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("Home role held: ${homeRoleHeld?.toString() ?: "…"}", fontSize = 13.sp)
                    Text("Preferred Home: ${preferredHome?.toString() ?: "…"}", fontSize = 13.sp)
                    Text("Apps listed: $appCount (profiles: $profilesSeen, private-space hidden: $privateAppsHidden)", fontSize = 13.sp)
                    Text("Starter set seeded this run: $seedRan", fontSize = 13.sp)
                    Text(statusLine, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onRequestHomeRole) { Text("Set as Home") }
                        OutlinedButton(onClick = onOpenHomeSettings) { Text("Home settings") }
                    }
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
                    Text("Log", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    for (line in eventLog.take(8)) {
                        Text(line, fontSize = 11.sp, color = Color(0xFF44505A))
                    }
                    if (seedLog.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        for (line in seedLog.takeLast(4)) {
                            Text(line, fontSize = 11.sp, color = Color(0xFF44505A))
                        }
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
