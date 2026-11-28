package com.rosie.home.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.provider.AlarmClock
import android.provider.MediaStore
import android.text.format.DateFormat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.pointerInput
// NOTE: awaitPointerEventScope is a member of PointerInputScope and
// awaitPointerEvent a member of AwaitPointerEventScope — neither is
// imported (CI 46173969108: importing them from ui.input.pointer is
// an "Unresolved reference" error). Only awaitFirstDown needs an
// import, from foundation.gestures.
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.rosie.home.model.RosieApp
import com.rosie.home.model.resolveLauncherComponentForIntent
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.hazeGlass
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * S4 — Flip clock + weather hero (plan §3 S4).
 *
 * - Split-flap clock on a Rosie tile (radius 24dp, S0 P7): digits flip
 *   on minute change, 180 ms total (90 ms away + swap + 90 ms back).
 *   Live system time: ticks to the next minute boundary, and re-reads
 *   on TIMEZONE_CHANGED / TIME_SET.
 * - Digits NEVER black (D-S10 reworded): light = themed blue #1b83c4
 *   on white flap tiles; dark = white digits on dark tiles.
 * - Tap clock -> system Clock app; tap weather -> forecast/weather app
 *   (resolved via PackageManager / LauncherApps; if no weather app
 *   resolves, the tap does nothing and the log says so — no fake
 *   forecast screen is ever shown).
 * - Weather strip: DEMO values only in Phase 1 — no network calls
 *   anywhere in the launcher (no INTERNET permission in the manifest).
 *   Demo set (decided in S4, from the labs' shared demo set):
 *   54°F / Partly cloudy / H 61° L 44° / Dry Ridge / Thu Nov 26.
 *   The plan mock's 73°F set is NOT used. The strip says DEMO on its face.
 * - Position LOCKED (no drag-to-move on the clock — it is not a drag
 *   source; the root drag engine never starts a drag from the hero).
 *   Visibility is toggleable off (drawer footer switch, persisted in
 *   DataStore) — the toggle lives in HomeScreen/DrawerOverlay, not here.
 * - Ring Easter egg (D-S12, 650 ms hold): long-press the clock, the ring
 *   pops up with 4 shortcut slots (Phone / Messages / Camera / Clock);
 *   drag a shortcut toward the centre to open it (tap also opens it);
 *   dismisses on release outside / tap elsewhere / back. Cosmetic only —
 *   no lockscreen, no security effect.
 * - Full-screen weather animation: SKIPPED in S4 (opt-in, not needed
 *   for the presentable build). Said plainly in the build log.
 *
 * DEVICE-UNPROVEN (all of it): flip timing/legibility, ring hold timing
 * + drag-to-open, weather tap behaviour, clock toggle — Robert's eye
 * decides, never CI or logs.
 */

/** Demo weather set, decided in S4: the labs' shared demo set (see header). */
object DemoWeather {
    const val TEMP_F = "54°F"
    const val CONDITION = "Partly cloudy"
    const val HIGH_LOW = "H 61°  L 44°"
    const val PLACE = "Dry Ridge"
    const val DATE = "Thu Nov 26"
}

/** One ring slot: a starter app, or null when it does not resolve on this device. */
data class RingShortcut(val label: String, val app: RosieApp?)

/**
 * Resolve an intent to a LAUNCHER activity's "package/class" component
 * string, or null. S4.4 (R-A): queryIntentActivities intersected with
 * the LauncherApps list BY PACKAGE — never MATCH_DEFAULT_ONLY, which
 * returns null when no default is set (not the same as "no app
 * installed") and can resolve to a non-launcher activity the
 * byComponent lookup then misses. One shared implementation in the
 * model layer; this is just the UI-side name for it.
 */
fun resolveComponent(context: Context, intent: Intent): String? =
    resolveLauncherComponentForIntent(context, intent)

/** Resolve the system Clock app (AlarmClock) — the clock-tap target. */
fun resolveClockComponent(context: Context): String? =
    resolveComponent(context, Intent(AlarmClock.ACTION_SHOW_ALARMS))

/** Resolve the system Camera app — a ring slot. */
fun resolveCameraComponent(context: Context): String? =
    resolveComponent(context, Intent(MediaStore.ACTION_IMAGE_CAPTURE))

/** Resolve the default messaging app — a ring slot. */
fun resolveMessagesComponent(context: Context): String? =
    resolveComponent(
        context,
        Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("sms:")),
    )

/**
 * Press-and-hold detector with an exact hold time (650 ms for the ring).
 * Tap = press + release before the hold fires without moving; long-press
 * = held [holdMs] without moving. Movement beyond [moveThresholdPx]
 * cancels both (a swipe starting on the hero stays a swipe).
 *
 * S4.6 affordance (Phone pill): when [affordanceMs] is set, the finger
 * still being down at that point fires [onHoldAffordance] (the pill
 * tints — the user sees the hold coming and can lift before 650 ms),
 * and releasing before [holdMs] still taps and fires [onHoldEnd] to
 * clear the tint. A release before the affordance point taps exactly
 * as before; without an affordance the behaviour is byte-for-byte the
 * old one (one phase, full [holdMs]). [affordanceMs] must be < [holdMs].
 */
/**
 * Wait for the finger to lift, but only up to [timeoutMs]: true on
 * release, null on timeout (finger still down). An extension on
 * AwaitPointerEventScope — NOT a local suspend fun inside
 * awaitPointerEventScope: a local suspend fun may not call
 * awaitPointerEvent() (restricted suspension — the member belongs to
 * the outer scope, not to the local fun), which is exactly the
 * compile error the first S4.6 push hit (CI 46195405876). The
 * two-phase pressHold calls this once per phase.
 */
private suspend fun AwaitPointerEventScope.awaitRelease(
    timeoutMs: Long,
    downPos: Offset,
    moveThresholdPx: Float,
    onMoved: () -> Unit,
): Boolean? = withTimeoutOrNull(timeoutMs) {
    var released = false
    while (!released) {
        val ev = awaitPointerEvent()
        for (change in ev.changes) {
            if ((change.position - downPos).getDistance() > moveThresholdPx) onMoved()
            if (!change.pressed) released = true
        }
    }
    true
}

fun Modifier.pressHold(
    holdMs: Long,
    moveThresholdPx: Float,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    affordanceMs: Long? = null,
    onHoldAffordance: (() -> Unit)? = null,
    onHoldEnd: (() -> Unit)? = null,
): Modifier = pointerInput(holdMs, moveThresholdPx, affordanceMs) {
    require(affordanceMs == null || affordanceMs in 1 until holdMs) {
        "pressHold affordanceMs ($affordanceMs) must be < holdMs ($holdMs)"
    }
    awaitPointerEventScope {
        while (true) {
            val down = awaitFirstDown()
            val downPos = down.position
            var moved = false
            // Wait for release, but only up to a deadline: if the
            // timeout fires first, the finger is still down.
            // (awaitRelease is the top-level extension above.)
            // Phase A (affordance only): release before the affordance
            // point is a plain tap, exactly as before.
            val affordAt = affordanceMs?.takeIf { onHoldAffordance != null }
            var afforded = false
            val releasedEarly = if (affordAt != null) {
                awaitRelease(affordAt, downPos, moveThresholdPx) { moved = true }
            } else null
            if (releasedEarly == true) {
                if (!moved) onTap()
                continue
            }
            if (affordAt != null && releasedEarly == null) {
                afforded = true
                onHoldAffordance?.invoke()
            }
            // Phase B: release before the hold time is STILL a tap
            // (the affordance warned, it did not commit); holding the
            // full time is the long-press. Wait for the finger to lift
            // before listening again.
            val remainingMs = if (affordAt != null) holdMs - affordAt else holdMs
            val releasedInTime = awaitRelease(remainingMs, downPos, moveThresholdPx) { moved = true }
            if (releasedInTime == null) {
                if (!moved) onLongPress()
                var released = false
                while (!released) {
                    val ev = awaitPointerEvent()
                    if (ev.changes.all { !it.pressed }) released = true
                }
                if (afforded) onHoldEnd?.invoke()
            } else {
                if (afforded) onHoldEnd?.invoke()
                if (!moved) onTap()
            }
        }
    }
}

/** One split-flap digit: the tile stays, the digit flips (180 ms total). */
@Composable
private fun FlapDigit(char: Char, digitColor: Color, dark: Boolean) {
    val density = LocalDensity.current
    var displayed by remember { mutableStateOf(char) }
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(char) {
        if (char != displayed) {
            // 90 ms away (edge-on, invisible), swap, 90 ms back = 180 ms.
            rotation.animateTo(-90f, tween(RosieTokens.FLIP_ANIMATION_MS / 2))
            displayed = char
            rotation.animateTo(0f, tween(RosieTokens.FLIP_ANIMATION_MS / 2))
        }
    }
    Box(
        Modifier
            .size(52.dp, 88.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (dark) Color(0xFF232323) else Color.White),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            displayed.toString(),
            fontSize = RosieTokens.FLIP_CLOCK_DIGIT_SP.sp,
            fontWeight = FontWeight.Bold,
            color = digitColor,
            modifier = Modifier.graphicsLayer {
                rotationX = rotation.value
                cameraDistance = 8f * density.density
            },
        )
        // Split-flap seam: a hairline across the middle of the tile.
        Box(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.Black.copy(alpha = 0.08f)),
        )
    }
}

/**
 * The hero: flip clock on top (tap -> Clock, 650 ms hold -> ring),
 * demo weather strip below (tap -> weather app).
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
fun FlipClockHero(
    hazeState: HazeState,
    dark: Boolean,
    clockStyle: GlassStyle?,
    dimScrim: Boolean,
    onOpenClock: () -> Unit,
    onOpenWeather: () -> Unit,
    onRingOpen: () -> Unit,
    onLog: (String) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val digitColor = if (dark) Color.White else RosieTokens.ACCENT
    val labelColor = if (dark) Color.White else RosieTokens.SLOT_LABEL
    val hintColor = if (dark) Color(0xFFB9C4CE) else Color(0xFF44505A)

    // --- live system time: tick to the next minute boundary; re-read on
    //     timezone / time-set broadcasts. --------------------------------
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    var tzTick by remember { mutableStateOf(0) }
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                tzTick++
                onLog("CLOCK timezone/time changed (${intent?.action}) — re-reading time")
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    LaunchedEffect(tzTick) {
        nowMillis = System.currentTimeMillis()
        while (true) {
            val now = System.currentTimeMillis()
            val nextMinute = ((now / 60_000) + 1) * 60_000
            delay(nextMinute - now)
            nowMillis = System.currentTimeMillis()
        }
    }

    val local = LocalDateTime.ofInstant(Instant.ofEpochMilli(nowMillis), ZoneId.systemDefault())
    val is24Hour = DateFormat.is24HourFormat(context)
    val hour24 = local.hour
    val hour12 = (hour24 % 12).let { if (it == 0) 12 else it }
    val hourText = "%02d".format(if (is24Hour) hour24 else hour12)
    val minuteText = "%02d".format(local.minute)
    val amPm = if (hour24 < 12) "AM" else "PM"
    val moveThresholdPx = with(density) { 24.dp.toPx() }

    // S4.6 (audit issue 1): FIXED 347dp wide, centred in the page
    // (RosieTokens.HERO_WIDTH_DP) — NOT fillMaxWidth. The S4.5 pager
    // contentPadding (40dp each side) narrowed the page to 331dp and
    // the fillMaxWidth hero shrank to 265.6dp with it, wrapping the
    // weather lines and the "PM". 347dp overflows the 331dp page by
    // 8dp per side into the 40dp peek zones — harmless, it is a
    // floating tile over wallpaper. The centring is done by the
    // caller's wrapper Box (WorkspacePane); this Box only fixes the
    // width. REQUIRED width, not plain width(): a plain width(347.dp)
    // is still clamped by the page's incoming maxWidth constraint
    // (331dp on device, 240dp in the Robolectric harness) and would
    // measure the page width — the S46WiredTest unclipped-width check
    // caught exactly that (CI 46197707706). testTag "heroTile" is the
    // S46WiredTest width check.
    Box(
        Modifier
            .requiredWidth(RosieTokens.HERO_WIDTH_DP)
            .testTag("heroTile")
            .clip(RoundedCornerShape(RosieTokens.CLOCK_TILE_RADIUS_DP))
            .then(
                if (dimScrim) Modifier.background(Color.Black.copy(alpha = DIM_SCRIM_ALPHA))
                else Modifier,
            )
            .then(
                if (clockStyle != null) {
                    Modifier.hazeGlass(input = HazeInput.Backdrop(hazeState), style = clockStyle)
                } else {
                    Modifier.background(
                        if (dark) RosieTokens.FALLBACK_FILL_DARK else RosieTokens.FALLBACK_FILL,
                    )
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // --- clock row: tap -> Clock app, 650 ms hold -> ring. -------
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.pressHold(
                    holdMs = RosieTokens.RING_HOLD_MS,
                    moveThresholdPx = moveThresholdPx,
                    onTap = {
                        onLog("CLOCK tapped — opening Clock app")
                        onOpenClock()
                    },
                    onLongPress = {
                        onLog("RING opened — 650 ms hold on the flip clock")
                        onRingOpen()
                    },
                ),
            ) {
                FlapDigit(hourText[0], digitColor, dark)
                Spacer(Modifier.width(4.dp))
                FlapDigit(hourText[1], digitColor, dark)
                Text(
                    ":",
                    fontSize = RosieTokens.FLIP_CLOCK_DIGIT_SP.sp,
                    fontWeight = FontWeight.Bold,
                    color = digitColor,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
                FlapDigit(minuteText[0], digitColor, dark)
                Spacer(Modifier.width(4.dp))
                FlapDigit(minuteText[1], digitColor, dark)
                if (!is24Hour) {
                    Text(
                        amPm,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = digitColor,
                        // S4.6: never wrap — at 265.6dp wide the "PM"
                        // wrapped to "P"/"M" and overflowed the tile.
                        maxLines = 1,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
            // (S4.2: the "Long-press the clock for the ring · tap for
            // the Clock app" hint text is deleted from the product hero
            // — onboarding copy does not belong in the hero.)

            // --- weather strip: DEMO data, tap -> weather app. ------------
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (dark) Color.White.copy(alpha = 0.06f)
                        else Color.White.copy(alpha = 0.55f),
                    )
                    .pressHold(
                        holdMs = RosieTokens.RING_HOLD_MS,
                        moveThresholdPx = moveThresholdPx,
                        onTap = {
                            onLog("WEATHER tapped — opening forecast app (demo data shown)")
                            onOpenWeather()
                        },
                        onLongPress = { /* weather has no long-press action */ },
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        DemoWeather.TEMP_F,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = digitColor,
                    )
                    Column {
                        Text(
                            DemoWeather.CONDITION,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = labelColor,
                            maxLines = 1,
                        )
                        Text(
                            "${DemoWeather.HIGH_LOW}  ·  ${DemoWeather.PLACE}",
                            fontSize = 12.sp,
                            color = labelColor,
                            // S4.6: one line each — at 265.6dp wide both
                            // lines wrapped ("Dry / Ridge", "DEMO — /
                            // not live"). maxLines = 1 is the guard; at
                            // the restored 347dp they fit with room.
                            maxLines = 1,
                        )
                        Text(
                            "${DemoWeather.DATE}  ·  DEMO — not live",
                            fontSize = 11.sp,
                            color = hintColor,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/**
 * The ring Easter egg (D-S12): a circular ring with 4 shortcut slots,
 * centred on screen. Drag a shortcut toward the centre to open it
 * (a tap opens it too); tap anywhere else to dismiss. Cosmetic only —
 * no lockscreen, no security effect. Slots that do not resolve on this
 * device are shown greyed out and do nothing.
 */
@Composable
fun RingOverlay(
    shortcuts: List<RingShortcut>,
    iconBitmaps: Map<String, android.graphics.Bitmap?>,
    onLaunch: (RosieApp, String) -> Unit,
    onEditSlot: (Int) -> Unit,
    onDismiss: () -> Unit,
    onLog: (String) -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .clickable { onLog("RING dismissed (tap outside)"); onDismiss() },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // S4.5: one line, updated — long-press a shortcut to change it.
            Text(
                "Drag a shortcut to the centre to open it · Long-press a shortcut to change it",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Box(
                Modifier.size(300.dp),
                contentAlignment = Alignment.Center,
            ) {
                // The ring itself.
                Box(
                    Modifier
                        .size(220.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Rosie",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
                // 4 slots at the diagonals.
                val slots = listOf(
                    Offset(-88f, -88f), Offset(88f, -88f),
                    Offset(-88f, 88f), Offset(88f, 88f),
                )
                shortcuts.forEachIndexed { index, shortcut ->
                    val base = slots.getOrElse(index) { Offset(0f, 0f) }
                    RingChip(
                        shortcut = shortcut,
                        baseOffsetDp = base,
                        iconBitmap = shortcut.app?.let { iconBitmaps[it.component.flattenToString()] },
                        onLaunch = onLaunch,
                        // S4.5: long-press a chip (same 650ms hold as
                        // the clock) opens the picker for that slot —
                        // including a greyed-out uninstalled slot, so
                        // it is never stuck.
                        onLongPress = { onEditSlot(index) },
                        onLog = onLog,
                    )
                }
            }
        }
    }
}

/** Two-letter ring fallback label — Camera "Ca" vs Clock "Cl" must never collide. */
fun ringFallbackLabel(label: String): String = when (label) {
    "Phone" -> "Ph"
    "Messages" -> "Me"
    "Camera" -> "Ca"
    "Clock" -> "Cl"
    else -> label.take(2).uppercase()
}

@Composable
private fun RingChip(
    shortcut: RingShortcut,
    baseOffsetDp: Offset,
    iconBitmap: android.graphics.Bitmap?,
    onLaunch: (RosieApp, String) -> Unit,
    onLongPress: (() -> Unit)? = null,
    onLog: (String) -> Unit,
) {
    val density = LocalDensity.current
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    val basePx = with(density) { Offset(baseOffsetDp.x.dp.toPx(), baseOffsetDp.y.dp.toPx()) }
    // Distance from the ring centre, in px, before this drag.
    val baseDistance = basePx.getDistance()
    Box(
        Modifier
            .offset {
                IntOffset(
                    (basePx.x + dragOffset.x).roundToInt() - with(density) { 28.dp.toPx() }.roundToInt(),
                    (basePx.y + dragOffset.y).roundToInt() - with(density) { 28.dp.toPx() }.roundToInt(),
                )
            }
            .size(56.dp)
            // S4.5: 650ms hold opens the slot picker. pressHold's tap
            // is a no-op here — the tap gesture below owns taps — so a
            // quick tap never double-fires, and a 650ms hold fires the
            // picker (detectTapGestures will not fire onTap after its
            // own long-press timeout has passed).
            .pressHold(
                holdMs = RosieTokens.RING_HOLD_MS,
                moveThresholdPx = with(density) { 24.dp.toPx() },
                onTap = { },
                onLongPress = {
                    onLog("RING ${shortcut.label} long-press — opening slot picker")
                    onLongPress?.invoke()
                },
            )
            .pointerInput(shortcut.label) {
                detectTapGestures(
                    onTap = {
                        val app = shortcut.app
                        if (app != null) {
                            onLog("RING ${shortcut.label} opened via tap")
                            onLaunch(app, "tap")
                        } else {
                            onLog("RING ${shortcut.label} tapped — not installed on this device, nothing opens")
                        }
                    },
                )
            }
            .pointerInput(shortcut.label) {
                detectDragGestures(
                    onDrag = { _, dragAmount -> dragOffset += dragAmount },
                    onDragEnd = {
                        // Dragged toward the centre if the chip is now
                        // at least 40dp closer to the centre than it
                        // started. Anything less snaps back. The log
                        // names the REAL reason (S4.2 — the S4.1 log
                        // blamed distance when the app was null: the
                        // Messages drag cleared 40dp at 62dp and still
                        // snapped back because app == null).
                        val finalDistance = (basePx + dragOffset).getDistance()
                        val movedInwardDp = (baseDistance - finalDistance) / density.density
                        val app = shortcut.app
                        if (movedInwardDp > 40f && app != null) {
                            onLog("RING ${shortcut.label} opened via drag (inward ${movedInwardDp.roundToInt()}dp)")
                            onLaunch(app, "drag")
                        } else if (movedInwardDp > 40f) {
                            onLog(
                                "RING ${shortcut.label} drag ended inward ${movedInwardDp.roundToInt()}dp — " +
                                    "CLEARED the 40dp threshold but app == null (not installed/resolvable), snapped back",
                            )
                        } else {
                            onLog(
                                "RING ${shortcut.label} drag ended inward ${movedInwardDp.roundToInt()}dp — " +
                                    "under 40dp, snapped back (app=${if (app == null) "null" else "resolved"})",
                            )
                        }
                        dragOffset = Offset.Zero
                    },
                    onDragCancel = { dragOffset = Offset.Zero },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (shortcut.app != null) RosieTokens.ACCENT
                        else Color.Gray.copy(alpha = 0.5f),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (iconBitmap != null) {
                    Image(
                        bitmap = iconBitmap.asImageBitmap(),
                        contentDescription = shortcut.label,
                        modifier = Modifier.size(40.dp),
                    )
                } else {
                    // Letter fallback (S4.2): two letters, so Camera
                    // ("Ca") and Clock ("Cl") are never two identical
                    // "C" chips the way the S4.1 single-letter fallback
                    // made them. Icons are the normal case once the
                    // <queries> fix lets them load.
                    Text(
                        ringFallbackLabel(shortcut.label),
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Text(
                shortcut.label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

// (No trailing helpers — FlapDigit / pressHold / resolvers above are the whole file.)
