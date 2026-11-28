package com.rosie.home

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.rosie.home.crash.RosieApp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Startup gate — PERMANENT, never remove to get a build green.
 * Same class of guard as HowlingDog's MainActivityStartupTest: green CI
 * and ordinary APK checks missed a launch death before (there: a
 * >255-register composable rejected by ART; here: S4, below).
 *
 * S4 regression (2026-11-28, 30 identical device crashes): the manifest
 * declared android:name=".RosieApp" (com.rosie.home.RosieApp) but the
 * Application class lives at com.rosie.home.crash.RosieApp. The app died
 * in Application instantiation — ClassNotFoundException — before any
 * activity, Room, DataStore, or Haze code ever ran, and the crash handler
 * itself could never report it. The manifest-to-dex script
 * (tools/check_manifest_dex.py) is the deterministic guard for the name;
 * this test is the launch proof: the Application must instantiate from
 * the manifest, and MainActivity must reach its home screen.
 *
 * Pinned to emulated SDK 35, as in HowlingDog: Robolectric's SDK 36
 * shadows are new enough that the pin costs nothing (the launch path is
 * what is under test) and avoids failure modes unrelated to the app.
 * Requires testOptions.unitTests.isIncludeAndroidResources = true, or
 * Robolectric never gets the resource table (Marlow lesson, 2026-11-26).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StartupGateTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun applicationIsCrashRosieApp() {
        // The exact S4 failure: the manifest's Application class must be
        // the one that exists. Under Robolectric the Application is
        // instantiated from the manifest, so a wrong name fails here
        // before any device ever sees it.
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertTrue(
            "Application must be com.rosie.home.crash.RosieApp, was ${app.javaClass.name}",
            app is RosieApp,
        )
    }

    @Test
    fun activityLaunchesAndShowsOnboarding() {
        // First launch (fresh Robolectric install): the onboarding card
        // is on the home pane. Reaching it means Application ->
        // MainActivity.onCreate (LauncherApps, Room seed, DataStore,
        // Home-role check) -> HomeScreen composition all ran without
        // crashing.
        composeRule.onNodeWithText("Welcome to Rosie Home").assertIsDisplayed()
    }
}
