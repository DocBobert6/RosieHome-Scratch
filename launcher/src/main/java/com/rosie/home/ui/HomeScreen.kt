package com.rosie.home.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.ColorDrawable
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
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
import androidx.compose.ui.graphics.Path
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
import androidx.compose.ui.platform.testTag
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
import androidx.core.net.toUri
import com.rosie.home.R
import com.rosie.home.data.HomeItem
import com.rosie.home.data.LayoutRepository
import com.rosie.home.data.Prefs
import com.rosie.home.model.AppModel
import com.rosie.home.model.RosieApp
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.hazeGlass
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
 *   S4.4: a drag NEVER changes the layout — the drawer stays open at
 *   drag start (it dismisses only once the drag has moved 24dp, i.e.
 *   once it has actually left the drawer), the Pocket never opens or
 *   closes on drag start, and the Edit/Remove pills float as an
 *   overlay instead of taking space in the Column — so the workspace
 *   geometry is frozen for the whole drag and a cell aimed at stays
 *   under the finger. The Pocket wins a drop only for points
 *   genuinely inside its rect while it is open (a stale pocket rect
 *   from an earlier session cannot steal a bottom-row drop).
 * - Basic drawer: alphabetical, search at top, launch, drag-to-home.
 *   No prediction row, no ranking engine.
 * - Edit / Remove pills float ABOVE the dock while dragging (overlay
 *   — they take no layout space, so the grid never moves); predictive
 *   back (BackHandler + enableOnBackInvokedCallback in the manifest).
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
    // S4.6: Pocket/dock sagitta, hoisted — the Pocket section, the drag
    // pills and the Diagnostics pocket-layout line all share this one
    // value (it was computed inline at two call sites before).
    val pocketSagittaDp = arcSagittaDp(
        LocalConfiguration.current.screenWidthDp.dp,
        RosieTokens.ARC_RADIUS_DP,
    )

    // --- layout state (Room is the single source of truth) --------------
    val layoutItems by repository.items.collectAsState(initial = emptyList())
    val homeItems = remember(layoutItems) { layoutItems.filter { it.location == "home" } }
    val pocketItems = remember(layoutItems) { layoutItems.filter { it.location == "pocket" }.sortedBy { it.orderIndex } }
    val byComponent = remember(apps) { apps.associateBy { it.component.flattenToString() } }
    val densityDpi = context.resources.displayMetrics.densityDpi
    // S4.4: icons load OFF the composition thread, one getActivityList
    // per profile, cached by component (AppModel.loadIcons) — the S4.3
    // code did one IPC query per app inside a remember() on the
    // composition thread, and every app still came back a letter tile
    // for a step nobody could pin (iconFor null vs toBitmap throwing
    // vs staleness). The load result is surfaced here — counts + first
    // failure in Diagnostics and the event log — so the next failure
    // is diagnosable on device without logcat. No "icons will load"
    // claim is made anywhere: the counts say what loaded.
    var iconBitmaps by remember { mutableStateOf<Map<String, Bitmap?>>(emptyMap()) }
    var iconStats by remember { mutableStateOf("Icons: loading…") }
    LaunchedEffect(apps, densityDpi) {
        val result = withContext(Dispatchers.IO) { appModel.loadIcons(apps, densityDpi) }
        iconBitmaps = result.bitmaps
        iconStats = "Icons: ${result.summary}"
        onLog("ICONS ${result.summary}")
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

    // --- S4.5 popup menu: one long-press, two outcomes ---------------
    // The row-local long-press (onRowLongPressStart, S4.6) does NOT
    // start a drag — it records a PENDING menu candidate and opens a
    // 200ms window: move > 8dp -> drag (existing S4.4 behaviour, chip
    // appears); still held at expiry -> menu opens; lift before expiry
    // -> menu opens on release. See pendingMenuOutcome (S45Logic).
    var appMenu by remember { mutableStateOf<AppMenuTarget?>(null) }
    var pendingApp by remember { mutableStateOf<RosieApp?>(null) }
    var pendingSource by remember { mutableStateOf<String?>(null) }
    var pendingPane by remember { mutableStateOf(-1) }
    var pendingCell by remember { mutableStateOf(-1) }
    var pendingStartOffset by remember { mutableStateOf(Offset.Zero) }
    var pendingJob by remember { mutableStateOf<Job?>(null) }
    // S4.5 ring picker: which ring slot (0–3) the AppPickerSheet is editing.
    var ringPickerSlot by remember { mutableStateOf<Int?>(null) }

    // --- S4.4 Phone picker: the Phone pill opens the dialer the user
    //     CHOSE, not a MATCH_DEFAULT_ONLY guess (D7 — fixed chrome,
    //     never a model item, never a prediction). No stored choice
    //     yet -> the pill opens a picker sheet; long-press on the pill
    //     re-opens the picker any time. Zero dialers -> the sheet
    //     offers a Play Store search, never a bare toast. The choice
    //     is a flattened "package/class" in DataStore
    //     (Prefs.KEY_PHONE_APP_COMPONENT).
    var phonePickerOpen by remember { mutableStateOf(false) }
    var dialerCandidates by remember { mutableStateOf<List<RosieApp>>(emptyList()) }
    var savedPhoneComponent by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        savedPhoneComponent = Prefs.phoneAppComponent(context)
    }
    LaunchedEffect(apps) {
        dialerCandidates = withContext(Dispatchers.IO) { appModel.queryDialers() }
    }
    // The saved choice, resolved to a live launcher app. The package
    // fallback covers a dialer whose launcher activity class changed
    // across an update (the stored component no longer lists, but the
    // package still has a launcher activity).
    val phoneApp = remember(apps, savedPhoneComponent, dialerCandidates) {
        val saved = savedPhoneComponent
        when {
            saved == null -> null
            byComponent[saved] != null -> byComponent[saved]
            else -> dialerCandidates.firstOrNull { it.component.packageName == saved.substringBefore("/") }
        }
    }
    val savedPhoneLabel = remember(phoneApp, savedPhoneComponent) {
        phoneApp?.label?.toString()
            ?: savedPhoneComponent?.substringBefore("/")
    }
    // S4.5 (issue 4): log the saved choice at startup so the next
    // report can distinguish "choice lost" from "choice never made".
    // No behaviour change: a saved choice still opens directly and the
    // picker never re-asks within one install. A fresh uninstall wipes
    // DataStore, so the picker asks once on a brand-new install —
    // expected, not a bug.
    var phoneStartupLogged by remember { mutableStateOf(false) }
    LaunchedEffect(savedPhoneComponent, apps) {
        if (!phoneStartupLogged && apps.isNotEmpty()) {
            phoneStartupLogged = true
            onLog("PHONE saved choice: ${savedPhoneLabel ?: "none"}")
        }
    }
    fun onPhoneTap() {
        val chosen = phoneApp
        if (chosen != null) {
            onLaunchApp(chosen)
            onLog("PHONE opened ${chosen.label} (saved choice)")
        } else {
            phonePickerOpen = true
            onLog("PHONE no saved choice — picker opened (${dialerCandidates.size} dialers)")
        }
    }
    fun onPickPhone(app: RosieApp) {
        val component = app.component.flattenToString()
        savedPhoneComponent = component
        scope.launch { Prefs.setPhoneAppComponent(context, component) }
        phonePickerOpen = false
        onLaunchApp(app)
        onLog("PHONE choice saved: ${app.label} $component")
    }
    fun onClearPhoneChoice() {
        savedPhoneComponent = null
        scope.launch { Prefs.setPhoneAppComponent(context, null) }
        onLog("PHONE saved choice cleared — next tap opens the picker")
    }
    fun onSearchPlayStoreDialer() {
        val market = android.content.Intent(
            android.content.Intent.ACTION_VIEW,
            "market://search?q=dialer&c=apps".toUri(),
        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        val web = android.content.Intent(
            android.content.Intent.ACTION_VIEW,
            "https://play.google.com/store/search?q=dialer&c=apps".toUri(),
        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(market)
            onLog("PHONE Play Store dialer search opened (market://)")
        } catch (e: Exception) {
            try {
                context.startActivity(web)
                onLog("PHONE Play Store dialer search opened (web fallback)")
            } catch (e2: Exception) {
                onLog("PHONE Play Store search failed — no store app (${e2.javaClass.simpleName})")
            }
        }
    }

    // --- S4 ring Easter egg: 4 shortcut slots (Phone / Messages /
    //     Camera / Clock), resolved at runtime; a slot that does not
    //     resolve is shown greyed out and does nothing. The Phone slot
    //     shows the saved choice, or the first dialer when no choice
    //     is stored yet (the pill itself still asks — the ring is a
    //     display, the pill is the chooser). ---------------------------
    var ringOpen by remember { mutableStateOf(false) }
    // S4.5 (issue 7): ring slots are user-settable. Four DataStore keys
    // (Prefs.KEY_RING_SLOT_0..3, flattened "package/class"); a saved
    // slot overrides its default, absent = default. Slot 0 defaults to
    // the saved Phone choice (or first dialer); 1–3 default to
    // Messages / Camera / Clock. Ring slot 0 and the Phone pill choice
    // are INDEPENDENT once slot 0 is edited — changing a ring shortcut
    // never changes what the Phone pill opens.
    var ringSlotComponents by remember { mutableStateOf<List<String?>>(listOf(null, null, null, null)) }
    LaunchedEffect(Unit) {
        ringSlotComponents = (0..3).map { Prefs.ringSlot(context, it) }
    }
    fun onPickRingSlot(slot: Int, app: RosieApp) {
        val component = app.component.flattenToString()
        ringSlotComponents = ringSlotComponents.toMutableList().also { it[slot] = component }
        scope.launch { Prefs.setRingSlot(context, slot, component) }
        ringPickerSlot = null
        onLog("RING slot $slot set to ${app.label} $component (Phone pill choice unchanged)")
    }
    fun onResetRingSlot(slot: Int) {
        ringSlotComponents = ringSlotComponents.toMutableList().also { it[slot] = null }
        scope.launch { Prefs.setRingSlot(context, slot, null) }
        ringPickerSlot = null
        onLog("RING slot $slot reset to default")
    }
    val ringShortcuts = remember(apps, phoneApp, dialerCandidates, ringSlotComponents) {
        val phoneDefault = phoneApp ?: dialerCandidates.firstOrNull()
        val messagesDefault = resolveMessagesComponent(context)?.let { byComponent[it] }
        val cameraDefault = resolveCameraComponent(context)?.let { byComponent[it] }
        val clockDefault = resolveClockComponent(context)?.let { byComponent[it] }
        val defaults = listOf(phoneDefault, messagesDefault, cameraDefault, clockDefault)
        val labels = listOf("Phone", "Messages", "Camera", "Clock")
        labels.mapIndexed { index, label ->
            // A saved component that no longer resolves yields null:
            // the slot renders greyed and never launches (long-press
            // still opens the picker, so it is never stuck).
            RingShortcut(label, resolveRingSlotApp(ringSlotComponents.getOrNull(index), defaults[index], byComponent))
        }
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
        // S4.5 (issue 6): surface the tilt state at startup, so a
        // future "I don't see it" can be answered from the log.
        onLog("TILT ${if (!signals.reduceMotion) "on" else "off"} (reduceMotion=${signals.reduceMotion})")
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
    // S4.4: the dock + Pocket glass is RECTANGULAR (dockGlassStyle ->
    // RoundedCornerShape(0.dp)) — the S4.3 RoundedCornerShape(50) is
    // what rounded the dock's bottom corners on device (Haze draws
    // only inside the shape it is given; the clip cannot add the
    // square corners back). The clip (RosieArcShape) defines the whole
    // visible outline now.
    val dockStyle = remember(dark, tier) {
        dockGlassStyle(dark, tier)
    }
    // S4.4: the Phone pill is a subtle frost pill again (mock
    // .dock .centre / D-S30) — same dock material, slightly more blur,
    // thin white border — NOT the S4.1 blue capsule and NOT nothing.
    val pillStyle = remember(dark, tier) {
        rosiePhonePillStyle(dark, tier)
    }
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
        val winner = DragEngine.resolve(probe, Offset(50f, 50f), pocketOpen = true)
        onLog("DRAG-SELFTEST overlap pocket-vs-cell-vs-dock winner=${winner?.id} (expect pocket)")
        // S4.4: same point, Pocket closed — the stale pocket rect must
        // not steal the drop; the cell wins.
        val winnerClosed = DragEngine.resolve(probe, Offset(50f, 50f), pocketOpen = false)
        onLog("DRAG-SELFTEST pocket-closed winner=${winnerClosed?.id} (expect cell:3:12)")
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
    // S4.5 menu: back dismisses it.
    BackHandler(enabled = appMenu != null) {
        appMenu = null
        onLog("MENU dismissed (back)")
    }

    // --- drag handling (S4.6: row-local detection; the drag state itself
    //     still lives here, at HomeScreen level, so a drag survives drawer
    //     dismissal) -------------------------------------------------------
    // S4.4 (drag hijack, S4.3 diagnosis 1a): a drag NEVER changes the
    // layout at drag start. The drawer stays OPEN and the Pocket stays
    // exactly as it was — no dismiss, no auto-open, no workspace
    // shrink, no pills appearing — so the geometry under the finger
    // cannot move mid-drag. The drawer dismisses only once the drag
    // has actually LEFT it (moved 24dp from the start point — see
    // onRowDragMove below), revealing the frozen workspace; the
    // Pocket opens only from its dock button, or when the dragged chip
    // hovers the Pocket/dock area (i.e. the drop resolves there).
    // dragStartOffset is the anchor for that 24dp "left the drawer" test.
    var dragStartOffset by remember { mutableStateOf(Offset.Zero) }
    val dragDismissThresholdPx = with(density) { 24.dp.toPx() }
    fun beginDrag(app: RosieApp, source: String, pane: Int, cell: Int, offset: Offset) {
        dragging = true
        dragApp = app
        dragSource = source
        dragOriginPane = pane
        dragOriginCell = cell
        dragOffset = offset
        dragStartOffset = offset
        when (source) {
            "drawer" -> onLog("DRAG start app=${app.label} source=drawer — drawer stays OPEN, pocket unchanged (pocketOpen=$pocketOpen)")
            "pocket" -> onLog("DRAG start app=${app.label} source=pocket — pocket stays OPEN")
            else -> onLog("DRAG start app=${app.label} source=workspace pane=$pane cell=$cell — pocket unchanged (pocketOpen=$pocketOpen)")
        }
    }
    // --- S4.5 popup-menu actions (issue 3) ---------------------------
    // Every choice is logged. All writes go through the existing
    // repository methods — no new DB work.
    fun openAppMenu(app: RosieApp, source: String, pane: Int, cell: Int) {
        appMenu = AppMenuTarget(app, source, pane, cell)
        onLog("MENU opened app=${app.label} source=$source")
    }
    fun placeAppOnHome(app: RosieApp): Boolean {
        val currentPane = DragEngine.paneIndex(pagerState.currentPage)
        val target = firstFreeCell(placedCells.keys, currentPane)
        if (target == null) {
            Toast.makeText(context, "No free cells", Toast.LENGTH_SHORT).show()
            onLog("MENU ${app.label} Add to home — NO free cells on any pane")
            return false
        }
        repository.moveToWorkspace(
            app.component.flattenToString(), 0L, app.label.toString(),
            target.first, target.second,
        )
        onLog("MENU ${app.label} Add to home -> pane=${target.first} cell=${target.second}")
        return true
    }
    fun onMenuAppInfo(app: RosieApp) {
        val intent = android.content.Intent(
            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            "package:${app.component.packageName}".toUri(),
        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
            onLog("MENU ${app.label} App info opened")
        } catch (e: Exception) {
            onLog("MENU ${app.label} App info failed (${e.javaClass.simpleName})")
        }
    }
    fun onMenuUninstall(app: RosieApp) {
        val intent = android.content.Intent(
            android.content.Intent.ACTION_DELETE,
            "package:${app.component.packageName}".toUri(),
        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
            onLog("MENU ${app.label} Uninstall requested")
        } catch (e: Exception) {
            onLog("MENU ${app.label} Uninstall failed (${e.javaClass.simpleName})")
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
        val winner = DragEngine.resolve(targets, point, pocketOpen)
        // S4.4: the Pocket's state is FROZEN during a drag — no drag
        // callback ever sets pocketOpen — so the geometry at drop time
        // is the geometry at drag-start time. Log the fact at the drop.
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
                // S4.5: a long-press drag that drops to no target must
                // not fail silently — bounce-back AND a one-line hint
                // (the drag gesture is undiscoverable as it stands).
                rejectMsg = "Long-press, hold, then drag onto a cell"
                onLog("DROP ${app.label} -> no target — cancelled, bounce-back to origin + hint shown")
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

    // --- S4.6 row-local long-press (audit issue 6): the four callbacks
    // below are the SAME pending-menu / drag machinery S4.5 built
    // (200ms window, 8dp discriminator, drawer dismisses at 24dp) —
    // only the DETECTION moved. The root detectDragGesturesAfterLongPress
    // is REMOVED: it never fired on device in S4.1–S4.5 (the row's own
    // clickable won the press race — which also explains why no drag
    // has ever been recorded). Each row now carries its own
    // detectDragGesturesAfterLongPress + combinedClickable tap (see
    // RowGestureHandlers / the row sites below), so the long-press is
    // detected where the finger is. A long-press on empty space now
    // does nothing at all (the old "DRAG start on empty space" log
    // line goes away with the root detector). The callbacks close over
    // remembered state, so the row-local pointerInput blocks that
    // capture them stay correct across recompositions.
    fun onRowLongPressStart(app: RosieApp, source: String, pane: Int, cell: Int, offset: Offset) {
        pendingApp = app
        pendingSource = source
        pendingPane = pane
        pendingCell = cell
        pendingStartOffset = offset
        dragOffset = offset
        onLog(
            "DRAG long-press pending app=${app.label} source=$source (row-local) " +
                "(200ms: move >8dp to drag, hold for menu)",
        )
        pendingJob?.cancel()
        pendingJob = scope.launch {
            delay(200)
            val a = pendingApp
            val src = pendingSource
            val p = pendingPane
            val c = pendingCell
            if (a != null && src != null && !dragging) {
                pendingApp = null
                pendingSource = null
                pendingPane = -1
                pendingCell = -1
                openAppMenu(a, src, p, c)
            }
        }
    }
    fun onRowDragMove(dragAmount: Offset) {
        dragOffset += dragAmount
        val pending = pendingApp
        if (pending != null) {
            val movedDp = (dragOffset - pendingStartOffset).getDistance() / density.density
            if (pendingMenuOutcome(movedDp) == PendingMenuOutcome.DRAG) {
                val src = pendingSource ?: "drawer"
                val pane = pendingPane
                val cell = pendingCell
                pendingJob?.cancel()
                pendingJob = null
                pendingApp = null
                pendingSource = null
                pendingPane = -1
                pendingCell = -1
                beginDrag(pending, src, pane, cell, dragOffset)
            }
            // Still pending and under 8dp: keep waiting — the 200ms
            // timer (or the lift) opens the menu.
        } else if (dragging && dragSource == "drawer" && drawerOpen) {
            // S4.4: a drawer drag leaves the drawer only once it has
            // MOVED — 24dp from the start point. Dismissing here (not
            // at drag start) reveals the frozen workspace under the
            // finger; the Pocket stays exactly as it was.
            val moved = (dragOffset - dragStartOffset).getDistance()
            if (moved > dragDismissThresholdPx) {
                drawerOpen = false
                onLog(
                    "DRAWER dismissed mid-drag (drag left the drawer, " +
                        "moved ${moved.roundToInt()}px) — pocket stays " +
                        "closed, workspace frozen",
                )
            }
        }
    }
    fun onRowDragEnd() {
        val pending = pendingApp
        if (pending != null) {
            // Finger lifted before the 200ms window expired: the menu
            // opens on release.
            pendingJob?.cancel()
            pendingJob = null
            val src = pendingSource ?: "drawer"
            val pane = pendingPane
            val cell = pendingCell
            pendingApp = null
            pendingSource = null
            pendingPane = -1
            pendingCell = -1
            openAppMenu(pending, src, pane, cell)
        } else {
            endDrag()
        }
    }
    fun onRowDragCancel() {
        pendingJob?.cancel()
        pendingJob = null
        pendingApp = null
        pendingSource = null
        dragging = false
        dragApp = null
        onLog("DRAG cancelled — bounce-back")
    }
    // One shared handler set for the three row sources (drawer /
    // workspace / Pocket) — passed down to DrawerOverlay, WorkspacePane
    // and PocketStrip. The tap is the row's own combinedClickable (the
    // long-press detector's onDragStart carries the app + source).
    val rowGestures = RowGestureHandlers(
        onTap = { app -> onLaunchApp(app) },
        onLongPressStart = { app, source, pane, cell, offset ->
            onRowLongPressStart(app, source, pane, cell, offset)
        },
        onDrag = { dragAmount -> onRowDragMove(dragAmount) },
        onDragEnd = { onRowDragEnd() },
        onDragCancel = { onRowDragCancel() },
    )

    // --- S4.6 Pocket instrumentation (audit issue 7): the three laid-out
    // rects — section container, Pocket strip, dock — in root coords,
    // read from the same registrations the drag engine uses. The
    // deviation is the MEASURED laid-out gap, never a construction
    // claim (S4.5's shared-coordinate gate pinned the arc functions
    // given an assumed dock top, while the device frame showed the
    // laid-out Pocket sitting ~11dp high). The line is shown in
    // Diagnostics and logged when the Pocket opens, so the next frame
    // can be checked against numbers.
    val pocketSectionRect = registry["pocketSection"]
    val pocketStripRect = registry["pocket"]
    val dockRect = registry["dock"]
    val pocketLayoutLine = if (pocketOpen && pocketStripRect != null && dockRect != null) {
        val deviationPx = pocketDockLaidOutDeviationPx(
            pocketStripRect.top,
            dockRect.top,
            with(density) { RosieTokens.DOCK_HEIGHT_DP.toPx() },
            with(density) { pocketSagittaDp.toPx() },
        )
        val gapDp = (dockRect.top - pocketStripRect.top) / density.density
        val expectDp = RosieTokens.DOCK_HEIGHT_DP.value + pocketSagittaDp.value
        "POCKET-LAYOUT section top=${pocketSectionRect?.top?.roundToInt() ?: -1}px " +
            "strip top=${pocketStripRect.top.roundToInt()}px dock top=${dockRect.top.roundToInt()}px " +
            "gap=${"%.1f".format(gapDp)}dp (expect ${"%.1f".format(expectDp)}dp, " +
            "deviation ${"%.1f".format(deviationPx / density.density)}dp) · " +
            "strip bottom=${pocketStripRect.bottom.roundToInt()}px " +
            "dock bottom=${dockRect.bottom.roundToInt()}px"
    } else if (pocketOpen) {
        "POCKET-LAYOUT measuring… (strip/dock rects not registered yet)"
    } else {
        ""
    }
    LaunchedEffect(pocketOpen, pocketStripRect, dockRect) {
        if (pocketLayoutLine.startsWith("POCKET-LAYOUT section")) onLog(pocketLayoutLine)
    }

    Box(
        Modifier.fillMaxSize(),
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

        // S4.6 (immersive, NEW DECISION by Robert — supersedes the
        // plan's status-bar decision, plan §3.1): the status bar is
        // hidden, so the hero top is a FIXED floor of 30dp (~y80px) —
        // just below the punch-hole camera — NOT derived from the
        // status bar: max(status-bar inset, 30dp), so it holds whether
        // the bars are hidden or transiently shown. S4.3 (D-S7): the
        // dock sits FLUSH at the screen bottom — there is NO
        // navigationBarsPadding on this Column any more, so no bottom
        // inset lifts the dock. The wallpaper behind keeps drawing
        // edge-to-edge (it is a sibling Box with no insets).
        val statusBarTopDp = with(density) { WindowInsets.statusBars.getTop(density).toDp() }
        val heroTopPadding = maxOf(statusBarTopDp, 30.dp)
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = heroTopPadding),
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
                    // S4.6: scrolling also yields while a row long-press
                    // is pending — the pending drag must not fight the
                    // pager for the finger (same guard as the drawer
                    // list and the Pocket row below).
                    userScrollEnabled = !dragging && pendingApp == null,
                    // S4.5 (issue 6): 40dp of horizontal peek so the
                    // neighbouring panes show — tilted — at rest. The
                    // tilt (18°, scale 0.92, alpha 0.75) existed in
                    // code but was invisible at rest: with no peek only
                    // the current page was visible and the tilt lived
                    // only mid-swipe. Angle/cameraDistance unchanged —
                    // one thing at a time, so Robert judges the peek alone.
                    contentPadding = PaddingValues(horizontal = 40.dp),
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
                                // S4.6 (audit issue 4): the mapping is EASED
                                // (FastOutSlowInEasing on |offset| — see
                                // easedTilt in S46Logic), 18° kept, finger
                                // tracking kept (no spring on the value).
                                val tilt = !signals.reduceMotion
                                val eased = if (tilt) easedTilt(pageOffset) else TiltValues(0f, 1f, 1f)
                                rotationY = eased.rotationY
                                cameraDistance = 12f * density.density
                                transformOrigin = TransformOrigin(0.5f, 0.5f)
                                scaleX = eased.scale
                                scaleY = eased.scale
                                alpha = eased.alpha
                            },
                    ) {
                        WorkspacePane(
                            pane = idx,
                            placedCells = placedCells,
                            byComponent = byComponent,
                            iconBitmaps = iconBitmaps,
                            appModel = appModel,
                            rowGestures = rowGestures,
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
                        )
                    }
                }
            }

            // --- Pocket + dock (S4.6, audit issue 7): ONE overlapping
            // section Box with EXPLICIT placement — no overflow
            // assumption. The Pocket strip is laid out at the section
            // top with its FULL drawn height (band + 2×sagitta,
            // 116.66dp at full width); the dock is placed at y =
            // band + sagitta (92.33dp — the Pocket's layout height,
            // used ONCE as the dock's placement). The shape's internal
            // bottom-arc offset (band + sagitta, in the Pocket's own
            // frame) and the dock's placement (band + sagitta, in the
            // section frame) are the SAME shared point in different
            // frames — not two layout offsets. The S4.5 double-count
            // warning was about a −sagitta dock offset ON TOP OF the
            // band+sagitta shape offset; there is no −sagitta offset
            // here, and no child overflows its parent (the S4.5
            // requiredHeight trick is gone: the section is tall enough
            // to contain the full drawn strip). Section height is
            // 2×(band+sagitta) = 184.66dp. The laid-out rects are
            // instrumented (pocketLayoutLine, Diagnostics) and the
            // gate asserts on them — the measured laid-out deviation
            // is reported, never a "0px by construction" claim.
            // The Pocket still matches the home dock exactly in shape
            // and size (Robert's rule): same chord, same radius, same
            // band height — the strip IS the dock's shape, shifted up.
            if (pocketOpen) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height((RosieTokens.DOCK_HEIGHT_DP + pocketSagittaDp) * 2)
                        .onGloballyPositioned { coords ->
                            register("pocketSection", DragEngine.TargetKind.POCKET, coords.boundsInRoot())
                        },
                ) {
                    PocketStrip(
                        pocketItems = pocketItems,
                        byComponent = byComponent,
                        iconBitmaps = iconBitmaps,
                        hazeState = hazeState,
                        dark = dark,
                        dockStyle = dockStyle,
                        dimScrim = dimScrim,
                        rowGestures = rowGestures,
                        scrollEnabled = pendingApp == null,
                        onRegisterPocket = { rect -> register("pocket", DragEngine.TargetKind.POCKET, rect) },
                        onRegisterItem = { id, rect -> register(id, DragEngine.TargetKind.POCKET, rect) },
                    )
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(RosieTokens.DOCK_HEIGHT_DP + pocketSagittaDp)
                            .offset(y = RosieTokens.DOCK_HEIGHT_DP + pocketSagittaDp),
                    ) {
                        RosieDock(
                            hazeState = hazeState,
                            dark = dark,
                            dockStyle = dockStyle,
                            pillStyle = pillStyle,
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
                            onLaunchPhone = { onPhoneTap() },
                            onPhoneLongPress = {
                                phonePickerOpen = true
                                onLog("PHONE picker opened (long-press on the Phone pill)")
                            },
                            onRegister = { id, kind, rect -> register(id, kind, rect) },
                            onLog = onLog,
                        )
                    }
                }
            } else {
                // --- Rosie dock: custom Layout, self-measured. The arc
                //     LINE page indicator is drawn ON the dock's top edge
                //     inside RosieDock (D-S29, S4.2) — it is not a separate
                //     element stacked above the dock any more; it is drawn
                //     from the same arcTopPath as the clip.
                RosieDock(
                    hazeState = hazeState,
                    dark = dark,
                    dockStyle = dockStyle,
                    pillStyle = pillStyle,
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
                    onLaunchPhone = { onPhoneTap() },
                    onPhoneLongPress = {
                        phonePickerOpen = true
                        onLog("PHONE picker opened (long-press on the Phone pill)")
                    },
                    onRegister = { id, kind, rect -> register(id, kind, rect) },
                    onLog = onLog,
                )
            }
        }

        // --- Edit / Remove pills while dragging: an OVERLAY, not a
        //     Column child (S4.4). In S4.3 they lived in the Column
        //     flow, so they appeared mid-drag and took their height
        //     straight off the workspace — the grid shrank under the
        //     finger and the drop point moved. Floating above the dock
        //     they take no layout space, so the workspace geometry is
        //     frozen for the whole drag — and they stay registered drop
        //     targets (a cell under a pill still wins: cell priority 1
        //     beats pill priority 2). Drawn after the Column but before
        //     the drawer overlay, so they stay hidden while the drawer
        //     is still open and appear the moment it dismisses.
        if (dragging) {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = RosieTokens.DOCK_HEIGHT_DP + pocketSagittaDp + 8.dp)
                    .padding(horizontal = 16.dp),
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

        // --- drawer overlay (dismisses once a drag has left it) -----------
        if (drawerOpen) {
            DrawerOverlay(
                apps = filteredApps,
                query = drawerQuery,
                onQueryChange = { drawerQuery = it },
                iconBitmaps = iconBitmaps,
                hazeState = hazeState,
                dark = dark,
                drawerStyle = drawerStyle,
                rowGestures = rowGestures,
                // S4.6: the drawer list yields while a row long-press
                // is pending, so the pending drag does not fight the
                // list scroll for the finger.
                scrollEnabled = pendingApp == null,
                onRegister = { id, rect -> register(id, DragEngine.TargetKind.WORKSPACE_CELL, rect) },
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
                iconStats = iconStats,
                savedPhoneLabel = savedPhoneLabel,
                tiltOn = !signals.reduceMotion,
                pocketLayoutText = pocketLayoutLine,
                reduceMotion = signals.reduceMotion,
                onOpenPhonePicker = {
                    phonePickerOpen = true
                    onLog("PHONE picker opened (diagnostics)")
                },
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
                onEditSlot = { index ->
                    ringPickerSlot = index
                    onLog("RING slot $index picker opened (long-press on chip)")
                },
                onDismiss = { ringOpen = false },
                onLog = onLog,
            )
        }

        // --- S4.4 Phone picker sheet (in-window overlay, like the
        //     drawer — no drag handoff to break, so no Dialog needed).
        if (phonePickerOpen) {
            AppPickerSheet(
                title = "Choose phone app",
                hint = "The Phone button opens the app you choose. Long-press Phone anytime to change it.",
                candidates = dialerCandidates,
                iconBitmaps = iconBitmaps,
                savedComponent = savedPhoneComponent,
                savedPhoneLabel = savedPhoneLabel,
                dark = dark,
                drawerStyle = drawerStyle,
                hazeState = hazeState,
                onPick = { app -> onPickPhone(app) },
                onClearSaved = { onClearPhoneChoice() },
                onSearchPlayStore = { onSearchPlayStoreDialer() },
                onClose = {
                    phonePickerOpen = false
                    onLog("PHONE picker closed without choosing")
                },
            )
        }

        // --- S4.5 ring slot picker: same sheet, all apps + search.
        val editingRingSlot = ringPickerSlot
        if (editingRingSlot != null) {
            val slotLabel = listOf("Phone", "Messages", "Camera", "Clock").getOrElse(editingRingSlot) { "Ring" }
            AppPickerSheet(
                title = "Choose shortcut for $slotLabel",
                hint = "Tap an app to set this ring shortcut. Reset to default restores the $slotLabel shortcut.",
                candidates = apps,
                iconBitmaps = iconBitmaps,
                savedComponent = ringSlotComponents.getOrNull(editingRingSlot),
                savedPhoneLabel = ringShortcuts.getOrNull(editingRingSlot)?.app?.label?.toString(),
                dark = dark,
                drawerStyle = drawerStyle,
                hazeState = hazeState,
                onPick = { app -> onPickRingSlot(editingRingSlot, app) },
                onResetDefault = { onResetRingSlot(editingRingSlot) },
                searchable = true,
                onClose = {
                    ringPickerSlot = null
                    onLog("RING slot $editingRingSlot picker closed without choosing")
                },
            )
        }

        // --- S4.5 long-press popup menu (drawer / homescreen / Pocket).
        val menu = appMenu
        if (menu != null) {
            AppMenuSheet(
                target = menu,
                dark = dark,
                drawerStyle = drawerStyle,
                hazeState = hazeState,
                isOnHome = homeItems.any { it.componentName == menu.app.component.flattenToString() },
                isInPocket = pocketItems.any { it.componentName == menu.app.component.flattenToString() },
                onAddToHome = {
                    appMenu = null
                    onLog("MENU ${menu.app.label} chose Add to home (source=${menu.source})")
                    placeAppOnHome(menu.app)
                },
                onAddToPocket = {
                    appMenu = null
                    val component = menu.app.component.flattenToString()
                    if (!canAddToPocket(pocketItems.map { it.componentName }.toSet(), component)) {
                        onLog("MENU ${menu.app.label} Add to Pocket — already in pocket, no duplicate")
                    } else {
                        repository.addToPocket(component, 0L, menu.app.label.toString())
                        onLog("MENU ${menu.app.label} Add to Pocket (placed)")
                    }
                },
                onRemoveFromHome = {
                    appMenu = null
                    repository.removeFromWorkspace(menu.app.component.flattenToString())
                    onLog("MENU ${menu.app.label} Remove from home")
                },
                onMoveToPocket = {
                    appMenu = null
                    val component = menu.app.component.flattenToString()
                    repository.removeFromWorkspace(component)
                    if (canAddToPocket(pocketItems.map { it.componentName }.toSet(), component)) {
                        repository.addToPocket(component, 0L, menu.app.label.toString())
                    }
                    onLog("MENU ${menu.app.label} Move to Pocket")
                },
                onMoveToHome = {
                    appMenu = null
                    onLog("MENU ${menu.app.label} chose Move to home (source=${menu.source})")
                    if (placeAppOnHome(menu.app)) {
                        repository.removeFromPocket(menu.app.component.flattenToString())
                    }
                },
                onRemoveFromPocket = {
                    appMenu = null
                    repository.removeFromPocket(menu.app.component.flattenToString())
                    onLog("MENU ${menu.app.label} Remove from Pocket")
                },
                onRename = {
                    appMenu = null
                    renameTarget = menu.app
                    renameOrigin = if (menu.source == "pocket") "pocket" else "home"
                    renameText = menu.app.label.toString()
                    onLog("MENU ${menu.app.label} Rename opened")
                },
                onAppInfo = {
                    appMenu = null
                    onMenuAppInfo(menu.app)
                },
                onUninstall = {
                    appMenu = null
                    onMenuUninstall(menu.app)
                },
                onClose = {
                    appMenu = null
                    onLog("MENU dismissed (tap outside) app=${menu.app.label}")
                },
            )
        }

        // --- drag floating chip ---------------------------------------------
        // S4.5: the chip offset was -28 RAW PIXELS; the chip is 56dp
        // (147px on the 10a), so it trailed ~45px below-right of the
        // finger. -28.dp.toPx() centres it on the finger.
        if (dragging && dragApp != null) {
            val app = dragApp!!
            Box(
                Modifier
                    .offset { IntOffset((dragOffset.x - with(density) { 28.dp.toPx() }).roundToInt(), (dragOffset.y - with(density) { 28.dp.toPx() }).roundToInt()) }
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
 * S4.4 Phone picker sheet, generalised in S4.5 to AppPickerSheet:
 * the Phone picker is this sheet restricted to dialers (title +
 * hint + Clear + Play Store search); the ring editor is the same
 * sheet over all apps with search + a "Reset to default" row. One
 * sheet, not two — the dialer filter is a parameter (the caller
 * chooses the candidate list).
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
private fun AppPickerSheet(
    title: String,
    hint: String,
    candidates: List<RosieApp>,
    iconBitmaps: Map<String, Bitmap?>,
    savedComponent: String?,
    savedPhoneLabel: String?,
    dark: Boolean,
    drawerStyle: GlassStyle?,
    hazeState: HazeState,
    onPick: (RosieApp) -> Unit,
    onClearSaved: (() -> Unit)? = null,
    onSearchPlayStore: (() -> Unit)? = null,
    onResetDefault: (() -> Unit)? = null,
    searchable: Boolean = false,
    onClose: () -> Unit,
) {
    val labelColor = if (dark) Color.White else RosieTokens.SLOT_LABEL
    val hintColor = if (dark) Color(0xFFB9C4CE) else Color(0xFF44505A)
    var query by remember { mutableStateOf("") }
    val shownCandidates = remember(candidates, query, searchable) {
        if (!searchable || query.isBlank()) candidates
        else candidates.filter { it.label.toString().contains(query, ignoreCase = true) }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable { onClose() },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .clip(RoundedCornerShape(24.dp))
                .then(
                    if (drawerStyle != null) {
                        Modifier.hazeGlass(input = HazeInput.Backdrop(hazeState), style = drawerStyle)
                    } else {
                        Modifier.background(
                            if (dark) RosieTokens.FALLBACK_FILL_DARK else RosieTokens.FALLBACK_FILL,
                        )
                    },
                )
                .clickable(
                    // Consume taps inside the sheet (no ripple, no
                    // action) so they do not fall through to the
                    // scrim's dismiss handler below.
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { }
                .padding(20.dp),
        ) {
            Column {
                Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = labelColor)
                Text(
                    hint,
                    fontSize = 12.sp,
                    color = hintColor,
                )
                if (searchable) {
                    Spacer(Modifier.height(8.dp))
                    TextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search apps") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (savedComponent != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            "Saved: ${savedPhoneLabel ?: savedComponent.substringBefore("/")}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = labelColor,
                        )
                        if (onClearSaved != null) {
                            TextButton(onClick = onClearSaved) { Text("Clear") }
                        }
                    }
                }
                if (onResetDefault != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            "Saved slot overrides its default.",
                            fontSize = 13.sp,
                            color = labelColor,
                        )
                        TextButton(onClick = onResetDefault) { Text("Reset to default") }
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (shownCandidates.isEmpty()) {
                    if (onSearchPlayStore != null) {
                        Text(
                            "No dialer app is installed on this phone.",
                            fontSize = 14.sp,
                            color = labelColor,
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = onSearchPlayStore) { Text("Search Play Store for a dialer") }
                    } else {
                        Text(
                            "No apps match “$query”.",
                            fontSize = 14.sp,
                            color = labelColor,
                        )
                    }
                } else {
                    for (app in shownCandidates) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onPick(app) }
                                .padding(vertical = 8.dp),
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
                            Column {
                                Text(app.label.toString(), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = labelColor)
                                Text(app.component.packageName, fontSize = 11.sp, color = hintColor)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(onClick = onClose) { Text("Close") }
                }
            }
        }
    }
}

/**
 * S4.5 long-press popup menu: one shared sheet for drawer / homescreen /
 * Pocket. The option set depends on the source (only actions the
 * launcher can actually do). Dismisses on tap-outside (scrim), back
 * (BackHandler in HomeScreen), or after a choice. Every choice is
 * logged by the caller.
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
private fun AppMenuSheet(
    target: AppMenuTarget,
    dark: Boolean,
    drawerStyle: GlassStyle?,
    hazeState: HazeState,
    isOnHome: Boolean,
    isInPocket: Boolean,
    onAddToHome: () -> Unit,
    onAddToPocket: () -> Unit,
    onRemoveFromHome: () -> Unit,
    onMoveToPocket: () -> Unit,
    onMoveToHome: () -> Unit,
    onRemoveFromPocket: () -> Unit,
    onRename: () -> Unit,
    onAppInfo: () -> Unit,
    onUninstall: () -> Unit,
    onClose: () -> Unit,
) {
    val labelColor = if (dark) Color.White else RosieTokens.SLOT_LABEL
    val hintColor = if (dark) Color(0xFFB9C4CE) else Color(0xFF44505A)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable { onClose() },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .clip(RoundedCornerShape(24.dp))
                .then(
                    if (drawerStyle != null) {
                        Modifier.hazeGlass(input = HazeInput.Backdrop(hazeState), style = drawerStyle)
                    } else {
                        Modifier.background(
                            if (dark) RosieTokens.FALLBACK_FILL_DARK else RosieTokens.FALLBACK_FILL,
                        )
                    },
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { }
                .padding(20.dp),
        ) {
            Column {
                Text(target.app.label.toString(), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = labelColor)
                Text(target.app.component.packageName, fontSize = 12.sp, color = hintColor)
                Spacer(Modifier.height(12.dp))
                when (target.source) {
                    "drawer" -> {
                        MenuRow("Add to home", enabled = !isOnHome, disabledNote = "Already on home", labelColor = labelColor, onClick = onAddToHome)
                        MenuRow("Add to Pocket", enabled = !isInPocket, disabledNote = "Already in Pocket", labelColor = labelColor, onClick = onAddToPocket)
                        MenuRow("App info", enabled = true, labelColor = labelColor, onClick = onAppInfo)
                        MenuRow("Uninstall", enabled = true, labelColor = labelColor, onClick = onUninstall)
                    }
                    "workspace" -> {
                        MenuRow("Remove from home", enabled = true, labelColor = labelColor, onClick = onRemoveFromHome)
                        MenuRow("Move to Pocket", enabled = true, labelColor = labelColor, onClick = onMoveToPocket)
                        MenuRow("Rename", enabled = true, labelColor = labelColor, onClick = onRename)
                        MenuRow("App info", enabled = true, labelColor = labelColor, onClick = onAppInfo)
                    }
                    else -> { // pocket
                        MenuRow("Remove from Pocket", enabled = true, labelColor = labelColor, onClick = onRemoveFromPocket)
                        MenuRow("Move to home", enabled = true, labelColor = labelColor, onClick = onMoveToHome)
                        MenuRow("App info", enabled = true, labelColor = labelColor, onClick = onAppInfo)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(onClick = onClose) { Text("Close") }
                }
            }
        }
    }
}

@Composable
private fun MenuRow(
    text: String,
    enabled: Boolean,
    labelColor: Color,
    onClick: () -> Unit,
    disabledNote: String? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = if (enabled) labelColor else labelColor.copy(alpha = 0.45f),
        )
        if (!enabled && disabledNote != null) {
            Text(disabledNote, fontSize = 12.sp, color = labelColor.copy(alpha = 0.6f))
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
    iconStats: String,
    savedPhoneLabel: String?,
    tiltOn: Boolean,
    reduceMotion: Boolean,
    pocketLayoutText: String,
    onOpenPhonePicker: () -> Unit,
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
            // S4.5 (issue 6): tilt state on the face of Diagnostics.
            Text("3D tilt: ${if (tiltOn) "on" else "off"} (reduceMotion=$reduceMotion) — 40dp peek, 18°", fontSize = 13.sp, color = labelColor)
            // S4.6: the measured Pocket laid-out rects (see HomeScreen
            // pocketLayoutLine) — the number, not a construction claim.
            if (pocketLayoutText.isNotEmpty()) {
                Text(pocketLayoutText, fontSize = 13.sp, color = labelColor)
            }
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
            Text("Rosie — 0.1.0-s4.6", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = labelColor)
            Text("Home role held: ${homeRoleHeld?.toString() ?: "…"}", fontSize = 13.sp, color = labelColor)
            Text("Preferred Home: ${preferredHome?.toString() ?: "…"}", fontSize = 13.sp, color = labelColor)
            Text("Apps listed: $appCount (profiles: $profilesSeen, private-space hidden: $privateAppsHidden)", fontSize = 13.sp, color = labelColor)
            // S4.4: icon-load counts + first failure, on device — the
            // step that pins a letter-tile drawer without logcat.
            Text(iconStats, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = labelColor)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Phone app: ${savedPhoneLabel ?: "none chosen yet"}",
                    fontSize = 13.sp,
                    color = labelColor,
                )
                OutlinedButton(onClick = onOpenPhonePicker) { Text("Change phone app") }
            }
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
    rowGestures: RowGestureHandlers,
    hero: (@Composable () -> Unit)? = null,
    onRegister: (String, Rect) -> Unit,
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
                // S4.6: the hero is a fixed 347dp tile centred in the
                // PAGE — this wrapper Box centres it on the Column's
                // centre, which is the page's centre (the Column is
                // itself centred by its 16dp side padding), so the
                // tile overflows the 331dp page by 8dp per side into
                // the peek zones, as the audit prescribes.
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { hero() }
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
                    // S4.6: the row-local gesture (audit issue 6) — the
                    // cell's own long-press detector + tap. rowRect is
                    // the cell's laid-out rect in root coords, for the
                    // drag machinery (which works in root coords).
                    var rowRect by remember { mutableStateOf<Rect?>(null) }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .size(72.dp, 84.dp)
                            .onGloballyPositioned { coords ->
                                rowRect = coords.boundsInRoot()
                                onRegister("cell:$pane:$cell", coords.boundsInRoot())
                            }
                            .then(
                                if (app != null) {
                                    Modifier
                                        .pointerInput(app.component.flattenToString()) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = { offset ->
                                                    rowGestures.onLongPressStart(
                                                        app, "workspace", pane, cell,
                                                        (rowRect?.topLeft ?: Offset.Zero) + offset,
                                                    )
                                                },
                                                onDragEnd = { rowGestures.onDragEnd() },
                                                onDragCancel = { rowGestures.onDragCancel() },
                                                onDrag = { _, dragAmount -> rowGestures.onDrag(dragAmount) },
                                            )
                                        }
                                        .combinedClickable(
                                            onClick = { rowGestures.onTap(app) },
// NO onLongClick here — it must stay null. A non-null
                                            // onLongClick makes detectTapGestures run its
                                            // long-press path, which calls consumeUntilUp()
                                            // after 500ms and eats every later move, so the
                                            // drag detector above sees a consumed change
                                            // and cancels ("DRAG cancelled" in CI
                                            // 46199862569). With onLongClick null the tap
                                            // detector only waits for the up, and the drag
                                            // detector's consumption of the up after a
                                            // long-press or drag suppresses the tap.
                                        )
                                } else Modifier
                            ),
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
 * Geometry: the Pocket is an ARC BAND whose bottom edge is the SAME
 * 880dp circle as the dock's top edge, shifted down by bandPx + sagitta
 * (RosieArcBandShape). The Pocket is FULL-WIDTH (411dp chord, same as
 * the dock — the 12dp side inset from S4.2 was a builder choice, never
 * Robert-approved, and it left the Pocket's ends floating in grass).
 * Its drawn height is bandPx + 2 × sagitta (116.66dp).
 *
 * S4.6 (audit issue 7): the strip is laid out at the top of the
 * shared Pocket/dock section Box with that full drawn height — no
 * overflow, no requiredHeight trick — and the dock is placed at
 * band + sagitta below it. Whether the two arcs meet is asserted on
 * the LAID-OUT rects (S46WiredTest + the Diagnostics POCKET-LAYOUT
 * line), not on a construction claim: the S4.5 shared-coordinate gate
 * pinned the arc functions and still missed the ~11dp laid-out gap
 * the S4.5 device frame showed. The measured deviation is what is
 * reported; the device frame is the real proof.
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
    rowGestures: RowGestureHandlers,
    scrollEnabled: Boolean,
    onRegisterPocket: (Rect) -> Unit,
    onRegisterItem: (String, Rect) -> Unit,
) {
    val density = LocalDensity.current
    val labelColor = if (dark) Color.White else RosieTokens.SLOT_LABEL
    // Pocket chord = the full screen width, same as the dock (S4.5 —
    // no 12dp side inset any more); the sagitta (and therefore the
    // height) is derived from that chord.
    val chordDp = LocalConfiguration.current.screenWidthDp.dp
    val sagittaDp = arcSagittaDp(chordDp, RosieTokens.ARC_RADIUS_DP)
    val radiusPx = with(density) { RosieTokens.ARC_RADIUS_DP.toPx() }
    val bandPx = with(density) { RosieTokens.DOCK_HEIGHT_DP.toPx() }
    Box(
        Modifier
            .fillMaxWidth()
            // S4.6: plain height, not requiredHeight — the S4.5
            // requiredHeight overflow (a 116.66dp drawn box in a
            // 92.33dp wrapper) is gone with the explicit section Box:
            // the parent is tall enough to contain the full drawn
            // band, so the strip is laid out where it is drawn.
            .height(RosieTokens.DOCK_HEIGHT_DP + sagittaDp * 2)
            .testTag("pocketStrip")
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
                // S4.6: the Pocket row yields while a row long-press
                // is pending, so the pending drag does not fight the
                // row scroll for the finger.
                userScrollEnabled = scrollEnabled,
            ) {
                items(pocketItems, key = { it.componentName }) { item ->
                    val app = byComponent[item.componentName]
                    val label = if (item.label.isNotEmpty()) item.label else app?.label?.toString() ?: ""
                    // S4.6: the row-local gesture (audit issue 6).
                    var rowRect by remember { mutableStateOf<Rect?>(null) }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .onGloballyPositioned { coords ->
                                rowRect = coords.boundsInRoot()
                                onRegisterItem("pocketitem:${item.componentName}", coords.boundsInRoot())
                            }
                            .then(
                                if (app != null) {
                                    Modifier
                                        .pointerInput(item.componentName) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = { offset ->
                                                    rowGestures.onLongPressStart(
                                                        app, "pocket", -1, -1,
                                                        (rowRect?.topLeft ?: Offset.Zero) + offset,
                                                    )
                                                },
                                                onDragEnd = { rowGestures.onDragEnd() },
                                                onDragCancel = { rowGestures.onDragCancel() },
                                                onDrag = { _, dragAmount -> rowGestures.onDrag(dragAmount) },
                                            )
                                        }
                                        .combinedClickable(
                                            onClick = { rowGestures.onTap(app) },
                                            // NO onLongClick — it must stay null (see the
                                            // workspace cell: a non-null onLongClick makes
                                            // detectTapGestures consumeUntilUp() after
                                            // 500ms and eat every later move, cancelling
                                            // the drag detector above).
                                        )
                                } else Modifier
                            ),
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
 * (subtle frost pill in dock material, slightly more blur, thin white
 * border, white handset + white "Phone" — mock .dock .centre / D-S30,
 * S4.4), Pocket right.
 *
 * S4.4 labels: ONE treatment for all three slots — white text. The
 * Phone label reads on its frost pill; Apps/Pocket sit on a subtle
 * dark scrim pill so white stays legible on pale glass in light mode
 * (in S4.3 Apps/Pocket were dark navy and Phone white and washed out
 * — inconsistent). No new colour is invented: white + black scrim.
 *
 * Arc LINE page indicator (D-S29): drawn ON the dock's top edge by the
 * Canvas below — same circle as the clip (arcTopPath); HIDDEN while the
 * Pocket is open. Indication only, never a scrubber. The rim highlight
 * is also drawn here by hand (Haze's refraction band follows a rounded
 * rect, not the arc — RosieMaterial.kt).
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
private fun RosieDock(
    hazeState: HazeState,
    dark: Boolean,
    dockStyle: GlassStyle?,
    pillStyle: GlassStyle?,
    dimScrim: Boolean,
    showIndicator: Boolean,
    paneIndex: Int,
    onOpenDrawer: () -> Unit,
    onTogglePocket: () -> Unit,
    onLaunchPhone: () -> Unit,
    onPhoneLongPress: () -> Unit,
    onRegister: (String, DragEngine.TargetKind, Rect) -> Unit,
    onLog: (String) -> Unit,
) {
    val density = LocalDensity.current
    val moveThresholdPx = with(density) { 24.dp.toPx() }
    // S4.6: the Phone pill's hold affordance — set at 300ms into a
    // hold, cleared on release / long-press (see the pill below).
    var phoneHolding by remember { mutableStateOf(false) }
    // Dock chord = full screen width; the sagitta (and therefore the
    // dock height) is derived from the 880dp radius and that chord.
    val sagittaDp = arcSagittaDp(LocalConfiguration.current.screenWidthDp.dp, RosieTokens.ARC_RADIUS_DP)
    val radiusPx = with(density) { RosieTokens.ARC_RADIUS_DP.toPx() }
    Box(
        Modifier
            .fillMaxWidth()
            .height(RosieTokens.DOCK_HEIGHT_DP + sagittaDp)
            .testTag("rosieDock")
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
                // S4.5 (issue 5): the indicator is NOT blue any more.
                // Line + segment wear the dock's own glass tints,
                // slightly darker in light mode / lighter in dark mode.
                // S4.6 (audit issue 5): NO DOT — the 10dp dot read as
                // a bold spot on the 2dp line. The current page is a
                // thicker SEGMENT (5dp) of the line itself, spanning
                // that page's 1/7 of the arc (indicatorSegmentRange),
                // drawn as a sub-path of the same circle.
                val indicatorColor = if (dark) RosieTokens.INDICATOR_DARK else RosieTokens.INDICATOR_LIGHT
                drawPath(arc, color = indicatorColor, style = Stroke(width = 2.dp.toPx()))
                val (segT0, segT1) = indicatorSegmentRange(paneIndex)
                val (arcStart, arcSweep) = arcTopAngles(size.width, radiusPx)
                val segment = Path().apply {
                    val p0 = arcPointAt(size.width, radiusPx, segT0)
                    moveTo(p0.x, p0.y)
                    arcTo(
                        rect = Rect(
                            size.width / 2f - radiusPx, 0f,
                            size.width / 2f + radiusPx, 2f * radiusPx,
                        ),
                        startAngleDegrees = arcStart + segT0 * arcSweep,
                        sweepAngleDegrees = (segT1 - segT0) * arcSweep,
                        forceMoveTo = false,
                    )
                }
                drawPath(segment, color = indicatorColor, style = Stroke(width = 5.dp.toPx()))
            }
        }
        // Slots sit at the bottom of the band (below the arch rise).
        Layout(
            content = {
                // All Apps — left (fixed chrome). S4.4: white label on
                // a subtle dark scrim pill — the same white treatment
                // as the other two slots, kept legible on pale glass.
                Box(
                    Modifier
                        .onGloballyPositioned { coords ->
                            onRegister("slot:apps", DragEngine.TargetKind.DOCK, coords.boundsInRoot())
                        }
                        .clickable(onClick = onOpenDrawer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Apps",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                // Phone pill — centre (fixed chrome). S4.4: the subtle
                // frost pill is back (mock .dock .centre / D-S30) —
                // same dock material, slightly more blur (pillStyle),
                // thin white border, white handset + white "Phone".
                // NOT the S4.1 blue capsule and NOT nothing. Tap opens
                // the chosen dialer (or the picker); 650 ms hold
                // re-opens the picker (pressHold — the same hold
                // detector the flip clock's ring uses).
                // S4.6 (audit issue 2): the tap and the long-press are
                // SPLIT by an affordance, not by two detectors (two
                // detectors on one node would re-introduce the
                // consumption race the row-local fix removes): one
                // pressHold, tap = release before 650 ms, hold = the
                // picker — but at 300 ms the pill TINTS and the log
                // says so, so a slow tap is warned before it can
                // become a picker, and a release before 650 ms still
                // calls. The wired-path test (S46WiredTest) pins the
                // tap; the tap-path logs ("PHONE opened … (saved
                // choice)" / "PHONE no saved choice" / "PHONE picker
                // opened (long-press)") settle H1 vs H2 on device.
                Box(
                    Modifier
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .onGloballyPositioned { coords ->
                            onRegister("slot:phone", DragEngine.TargetKind.DOCK, coords.boundsInRoot())
                        }
                        .clip(RoundedCornerShape(50))
                        .then(
                            if (pillStyle != null) {
                                Modifier.hazeGlass(input = HazeInput.Backdrop(hazeState), style = pillStyle)
                            } else {
                                Modifier.background(
                                    if (dark) RosieTokens.FALLBACK_FILL_DARK else RosieTokens.FALLBACK_FILL,
                                )
                            },
                        )
                        .then(
                            if (phoneHolding) {
                                Modifier.background(Color.White.copy(alpha = 0.28f), RoundedCornerShape(50))
                            } else Modifier
                        )
                        .border(
                            1.dp,
                            Color.White.copy(alpha = if (phoneHolding) 1f else 0.55f),
                            RoundedCornerShape(50),
                        )
                        .pressHold(
                            holdMs = RosieTokens.RING_HOLD_MS,
                            moveThresholdPx = moveThresholdPx,
                            onTap = onLaunchPhone,
                            onLongPress = onPhoneLongPress,
                            affordanceMs = 300L,
                            onHoldAffordance = {
                                phoneHolding = true
                                onLog("PHONE hold affordance (300ms — keep holding to change, release to call)")
                            },
                            onHoldEnd = { phoneHolding = false },
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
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
                // Pocket — right (fixed chrome). S4.4: same white +
                // dark scrim pill treatment as Apps.
                Box(
                    Modifier
                        .onGloballyPositioned { coords ->
                            onRegister("slot:pocket", DragEngine.TargetKind.DOCK, coords.boundsInRoot())
                        }
                        .clickable(onClick = onTogglePocket),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Pocket",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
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
    rowGestures: RowGestureHandlers,
    scrollEnabled: Boolean,
    onRegister: (String, Rect) -> Unit,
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
                "Long-press an app for options (Add to home / Add to Pocket) — or hold, then drag it onto a homescreen cell. The drawer stays open until the drag leaves it, the Pocket never opens on its own, and the workspace never moves while you drag.",
                fontSize = 12.sp,
                color = hintColor,
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                // S4.6: the list yields while a row long-press is
                // pending, so the pending drag does not fight the
                // list scroll for the finger.
                userScrollEnabled = scrollEnabled,
            ) {
                items(apps, key = { it.component.flattenToString() }) { app ->
                    // S4.6: the row-local gesture (audit issue 6) —
                    // long-press reliably opens the menu / starts a
                    // drag, a plain tap still launches. The row's
                    // laid-out rect (root coords) converts the
                    // detector's row-local offset for the drag
                    // machinery. The menu open is logged by
                    // onRowLongPressStart ("DRAG long-press pending …
                    // (row-local)") and by openAppMenu ("MENU opened"),
                    // both visible in Diagnostics — that is the
                    // drawer-long-press observability line.
                    var rowRect by remember { mutableStateOf<Rect?>(null) }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                rowRect = coords.boundsInRoot()
                                onRegister("drawer:${app.component.flattenToString()}", coords.boundsInRoot())
                            }
                            .pointerInput(app.component.flattenToString()) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { offset ->
                                        rowGestures.onLongPressStart(
                                            app, "drawer", -1, -1,
                                            (rowRect?.topLeft ?: Offset.Zero) + offset,
                                        )
                                    },
                                    onDragEnd = { rowGestures.onDragEnd() },
                                    onDragCancel = { rowGestures.onDragCancel() },
                                    onDrag = { _, dragAmount -> rowGestures.onDrag(dragAmount) },
                                )
                            }
                            .combinedClickable(
                                onClick = { rowGestures.onTap(app) },
                                // NO onLongClick here — it must stay null. A non-null
                                // onLongClick makes detectTapGestures run its
                                // long-press path, which calls consumeUntilUp()
                                // after 500ms and eats every later move, so the
                                // drag detector above sees a consumed change
                                // and cancels ("DRAG cancelled" in CI
                                // 46199862569). With onLongClick null the tap
                                // detector only waits for the up, and the drag
                                // detector's consumption of the up after a
                                // long-press or drag suppresses the tap.
                            )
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

private fun Rect.toRectString(): String =
    "${left.roundToInt()},${top.roundToInt()},${right.roundToInt()},${bottom.roundToInt()}"
