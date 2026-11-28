package com.rosie.home

import android.content.ComponentName
import android.content.Context
import android.os.Process
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.core.app.ApplicationProvider
import com.rosie.home.data.LayoutRepository
import com.rosie.home.data.Prefs
import com.rosie.home.model.AppModel
import com.rosie.home.model.RosieApp
import com.rosie.home.ui.HomeScreen
import com.rosie.home.ui.RosieTokens
import com.rosie.home.ui.arcSagittaDp
import com.rosie.home.ui.pocketDockLaidOutDeviationPx
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * S4.6 wired-path tests — the S4.5 audit's core complaint was that
 * the S4.5 tests proved pure functions while the device failed on the
 * WIRED path (the Phone pill's pressHold wiring, the drawer row's
 * clickable winning the press race). These tests render the real
 * HomeScreen and drive the real composables:
 *
 * - Phone: the saved DataStore choice is set, the pill is tapped, and
 *   the launch dispatch + picker state are asserted (not the pure
 *   phoneTapAction — S45LogicTest still covers that).
 * - Menu/drag: a drawer row is long-pressed and the menu opening (and,
 *   with a move, the drag starting) is asserted on the real row.
 * - Hero: the laid-out hero width is asserted from the composed rect.
 * - Pocket: the laid-out strip/dock rects are asserted against the
 *   band+sagitta construction.
 *
 * The launch itself is observed at the onLaunchApp dispatch (the
 * LauncherApps IPC behind AppModel.launch is device-proven only, and
 * is not asserted here — the test pins that the tap reaches the
 * launch, which is the path that failed).
 *
 * Robolectric runner (like StartupGateTest): HomeScreen constructs
 * RosieApp / LayoutRepository / AppModel, which need framework
 * classes. Requires testOptions.unitTests.isIncludeAndroidResources
 * = true (the wallpaper bitmap decodes from resources).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class S46WiredTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var appModel: AppModel
    private lateinit var repository: LayoutRepository
    private val launches = mutableListOf<RosieApp>()
    private val logLines = mutableListOf<String>()

    private fun dialer() = RosieApp(
        ComponentName(
            "com.google.android.dialer",
            "com.google.android.dialer.DialtactsActivity",
        ),
        "Phone", Process.myUserHandle(), false,
    )

    private fun otherApp() = RosieApp(
        ComponentName("com.example.other", ".Main"),
        "Other App", Process.myUserHandle(), false,
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        appModel = AppModel(context)
        repository = LayoutRepository(context)
    }

    private fun render(apps: List<RosieApp>, savedPhone: String? = null) {
        // The saved choice is seeded BEFORE composition: HomeScreen
        // reads it once in a LaunchedEffect on launch.
        runBlocking { Prefs.setPhoneAppComponent(context, savedPhone) }
        launches.clear()
        logLines.clear()
        composeRule.setContent {
            HomeScreen(
                apps = apps,
                homeRoleHeld = true,
                preferredHome = true,
                onboardingDone = true,
                seedRan = false,
                statusLine = "Ready",
                eventLog = emptyList(),
                seedLog = emptyList(),
                privateAppsHidden = 0,
                profilesSeen = 1,
                hasCrash = false,
                wallpaperChoice = RosieTokens.WALLPAPER_W2,
                onWallpaperChange = {},
                clockVisible = true,
                onClockVisibleChange = {},
                repository = repository,
                appModel = appModel,
                onRequestHomeRole = {},
                onOpenHomeSettings = {},
                onFinishOnboarding = {},
                onExportBackup = {},
                onImportBackup = {},
                onExportCrash = {},
                onLaunchApp = { launches.add(it) },
                onLog = { logLines.add(it) },
            )
        }
        composeRule.waitForIdle()
    }

    // --- Phone wired path (audit issue 2) -------------------------------

    @Test
    fun phoneTapWithSavedChoiceLaunchesDialerPickerStaysClosed() {
        val dialer = dialer()
        render(listOf(dialer, otherApp()), savedPhone = dialer.component.flattenToString())
        // The pill is a pressHold detector (no semantics click action),
        // so the tap goes through touch injection, not performClick.
        composeRule.onNodeWithText("Phone").performTouchInput { click() }
        composeRule.waitForIdle()
        assertEquals("tap must launch the saved dialer", listOf(dialer), launches)
        composeRule.onNodeWithText("Choose phone app").assertDoesNotExist()
        assertTrue(
            "tap must log the saved-choice branch, got: $logLines",
            logLines.any { it == "PHONE opened Phone (saved choice)" },
        )
    }

    @Test
    fun phoneTapWithNoSavedChoiceOpensPicker() {
        val dialer = dialer()
        render(listOf(dialer, otherApp()), savedPhone = null)
        composeRule.onNodeWithText("Phone").performTouchInput { click() }
        composeRule.waitForIdle()
        assertTrue("no launch without a saved choice", launches.isEmpty())
        composeRule.onNodeWithText("Choose phone app").assertIsDisplayed()
        assertTrue(
            "tap must log the no-saved-choice branch, got: $logLines",
            logLines.any { it.startsWith("PHONE no saved choice") },
        )
    }

    // --- Drawer row long-press (audit issue 6) --------------------------

    private fun openDrawerWithApps() {
        render(listOf(dialer(), otherApp()))
        composeRule.onNodeWithText("Apps").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Other App").assertIsDisplayed()
    }

    @Test
    fun drawerRowLongPressOpensMenu() {
        openDrawerWithApps()
        // Hold the row down across two injection blocks: the 500ms
        // long-press timeout is a MAIN-clock delay, and the main clock
        // does not advance during performTouchInput (advanceEventTime
        // only moves the event clock — CI 46196800454 proved
        // longClick() never fires the detector here). Advancing the
        // main clock 700ms fires the long-press (500ms) and then the
        // 200ms pending timer, so the menu opens while still held.
        composeRule.onNodeWithText("Other App").performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(700)
        // No second injection block: the menu is already open, and
        // re-querying "Other App" would be ambiguous (drawer row +
        // menu title). The finger stays down; the menu is asserted
        // as-is. (CI 46198703106: the up() block crashed on the
        // ambiguous lookup, not on the menu.)
        composeRule.waitForIdle()
        println("S46-DIAG menu logLines=$logLines")
        composeRule.onNodeWithText("Add to home").assertIsDisplayed()
        assertTrue(
            "long-press must log the row-local pending line, got: $logLines",
            logLines.any { it.contains("DRAG long-press pending") && it.contains("(row-local)") },
        )
        assertTrue(
            "menu must log its open, got: $logLines",
            logLines.any { it == "MENU opened app=Other App source=drawer" },
        )
    }

    @Test
    fun drawerRowLongPressDragStartsDrag() {
        openDrawerWithApps()
        composeRule.onNodeWithText("Other App").performTouchInput { down(center) }
        // 600ms: past the 500ms long-press (pending) but before the
        // 200ms pending timer would open the menu at 700ms — the move
        // below must win the race and start the drag instead.
        composeRule.mainClock.advanceTimeBy(600)
        // Let the scroll-disable recomposition land (pendingApp set ->
        // LazyColumn userScrollEnabled=false) WITHOUT advancing the
        // clock past the 700ms menu timer: runOnIdle settles current
        // work only. Without this, the list's armed scroll detector
        // can consume the move first (CI 46198703106: pending logged,
        // then "DRAG cancelled").
        composeRule.runOnIdle {}
        // Vertical, downward: the real device gesture (drag the app out of
        // the drawer). The earlier "DRAG cancelled" on a vertical move (CI
        // 46199862569) was NOT the list scroll eating it — it was the row's
        // own combinedClickable: a non-null onLongClick makes
        // detectTapGestures call consumeUntilUp() after 500ms, which eats
        // every later move before the drag detector sees it. The rows now
        // pass no onLongClick, so the move reaches the drag loop; the
        // scroll-disable guard (scrollEnabled = pendingApp == null, landed
        // via runOnIdle above) keeps the list from consuming it.
        composeRule.onNodeWithText("Other App").performTouchInput {
            moveBy(Offset(0f, 120f))
            up()
        }
        composeRule.waitForIdle()
        assertTrue(
            "long-press + move must start a drag, got: $logLines",
            logLines.any { it.startsWith("DRAG start app=Other App source=drawer") },
        )
    }

    @Test
    fun workspaceCellLongPressDragStartsDrag() {
        val other = otherApp()
        render(listOf(dialer(), other))
        // Cell 0, not 12: in the 320x470 Robolectric screen the
        // grid is squeezed and the bottom row (cell 12) measures
        // zero height (CI 46199392255 diagnostic:
        // DpRect(56, 379, 128, 379)) — the down would land on the
        // dock boundary, not the cell. Cell 0 has a real rect there.
        repository.moveToWorkspace(
            other.component.flattenToString(), 0L, "Other App",
            RosieTokens.HOME_PANE, 0,
        )
        composeRule.waitUntil(5000) {
            composeRule.onAllNodesWithText("Other App").fetchSemanticsNodes().isNotEmpty()
        }
        println(
            "S46-DIAG workspace cell bounds=" +
                composeRule.onNodeWithText("Other App").getUnclippedBoundsInRoot(),
        )
        composeRule.onNodeWithText("Other App").performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.runOnIdle {}
        composeRule.onNodeWithText("Other App").performTouchInput {
            moveBy(Offset(0f, 120f))
            up()
        }
        composeRule.waitForIdle()
        assertTrue(
            "workspace long-press + move must start a drag, got: $logLines",
            logLines.any { it.startsWith("DRAG start app=Other App source=workspace") },
        )
    }

    // --- Hero width (audit issue 1) --------------------------------------

    @Test
    fun heroWidthIs347dpCentredOnThePage() {
        render(listOf(dialer(), otherApp()))
        // getBoundsInRoot() is root-CLIPPED: the 347dp hero
        // overflows the ~320dp Robolectric screen and would read
        // ~320. The laid-out width is the unclipped bounds.
        val bounds = composeRule.onNodeWithTag("heroTile").getUnclippedBoundsInRoot()
        assertEquals(347f, bounds.width.value, 2f)
        // Centred on the page (which is centred in the viewport):
        // the hero centre is the screen centre.
        val rootWidth = composeRule.onRoot().getUnclippedBoundsInRoot().width
        assertEquals(rootWidth.value / 2f, ((bounds.left + bounds.right) / 2).value, 2f)
    }

    // --- Pocket laid-out rects (audit issue 7) ---------------------------

    @Test
    fun pocketLaidOutRectsMeet() {
        render(listOf(dialer(), otherApp()))
        composeRule.onNodeWithText("Pocket").performClick()
        composeRule.waitForIdle()
        val density = composeRule.density.density
        val strip = composeRule.onNodeWithTag("pocketStrip").getBoundsInRoot()
        val dock = composeRule.onNodeWithTag("rosieDock").getBoundsInRoot()
        // The chord is the laid-out dock width (fillMaxWidth) — the
        // same width the composition used for the sagitta.
        val chordDp = dock.width.value
        val sagittaDp = arcSagittaDp(
            chordDp.dp, RosieTokens.ARC_RADIUS_DP,
        ).value
        val bandDp = RosieTokens.DOCK_HEIGHT_DP.value
        // The dock's laid-out top is band + sagitta below the strip's.
        assertEquals(
            bandDp + sagittaDp, (dock.top - strip.top).value, 1f,
        )
        // Second relation: the dock bottom sits one bar (68dp) below
        // the strip bottom (strip is band + 2×sagitta tall, dock is
        // band + sagitta, both ending at the section bottom).
        assertEquals(bandDp, (dock.bottom - strip.bottom).value, 1f)
        // The deviation helper agrees with the laid-out rects (its
        // inputs are px, so the Dp values are scaled by density).
        assertEquals(
            0f,
            pocketDockLaidOutDeviationPx(
                strip.top.value * density, dock.top.value * density,
                bandDp * density, sagittaDp * density,
            ),
            1f * density,
        )
    }
}
