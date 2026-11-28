package com.rosie.home

import android.app.Activity
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.rosie.home.crash.CrashExport
import com.rosie.home.data.Backup
import com.rosie.home.data.DATABASE_VERSION
import com.rosie.home.data.LayoutRepository
import com.rosie.home.data.Prefs
import com.rosie.home.data.SeedLog
import com.rosie.home.model.AppModel
import com.rosie.home.model.RosieApp
import com.rosie.home.ui.HomeScreen
import com.rosie.home.ui.RosieTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * S1 — Launcher core. Single Activity, HOME intent + RoleManager
 * ROLE_HOME flow (checks BOTH role-held and preferred activity, with a
 * Settings fallback), LauncherApps model, Room-seeded starter set.
 *
 * NOT in S1 (S2–S4): 7-pane carousel, Rosie dock, Pocket, drawer,
 * material, flip clock. This is the shell those stages build on.
 */
class MainActivity : ComponentActivity() {

    private lateinit var appModel: AppModel
    private lateinit var repository: LayoutRepository

    private val apps = mutableStateListOf<RosieApp>()
    private var homeRoleHeld by mutableStateOf<Boolean?>(null)
    private var preferredHome by mutableStateOf<Boolean?>(null)
    private var onboardingDone by mutableStateOf(false)
    private var seedRan by mutableStateOf(false)
    private var wallpaperChoice by mutableStateOf(RosieTokens.WALLPAPER_W2)
    private var clockVisible by mutableStateOf(true)
    private var statusLine by mutableStateOf("Starting…")
    private val eventLog = mutableStateListOf<String>()

    private val launcherAppsCallback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: android.os.UserHandle) = reloadApps("package removed: $packageName")
        override fun onPackageAdded(packageName: String, user: android.os.UserHandle) = reloadApps("package added: $packageName")
        override fun onPackageChanged(packageName: String, user: android.os.UserHandle) = reloadApps("package changed: $packageName")
        override fun onPackagesAvailable(packageNames: Array<String>, user: android.os.UserHandle, replacing: Boolean) = reloadApps("packages available")
        override fun onPackagesUnavailable(packageNames: Array<String>, user: android.os.UserHandle, replacing: Boolean) = reloadApps("packages unavailable")
    }

    private val roleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        refreshHomeRole("after role prompt")
        lifecycleScope.launch { Prefs.markHomeRoleAsked(this@MainActivity) }
    }

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) {
            logEvent("BACKUP export cancelled")
            return@registerForActivityResult
        }
        lifecycleScope.launch {
            val json = withContext(Dispatchers.IO) { Backup.exportJson(repository.currentItems()) }
            try {
                contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                statusLine = "Backup exported"
                logEvent("BACKUP exported to ${uri.lastPathSegment}")
            } catch (e: Exception) {
                statusLine = "Backup export failed: ${e.message}"
                logEvent("BACKUP export ERR ${e.javaClass.simpleName}")
            }
        }
    }

    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) {
            logEvent("RESTORE import cancelled")
            return@registerForActivityResult
        }
        lifecycleScope.launch {
            val text = withContext(Dispatchers.IO) {
                try {
                    contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
                } catch (e: Exception) {
                    null
                }
            }
            if (text == null) {
                statusLine = "Restore failed: could not read file"
                logEvent("RESTORE read ERR")
                return@launch
            }
            val result = Backup.parseRestore(text)
            if (!result.ok) {
                statusLine = "Restore failed: ${result.error}"
                logEvent("RESTORE parse ERR ${result.error}")
                return@launch
            }
            repository.restore(result.items) {
                statusLine = "Restored ${result.imported} apps (${result.duplicatesSkipped} duplicates skipped)"
                logEvent("RESTORE ok imported=${result.imported} dupes=${result.duplicatesSkipped}")
            }
        }
    }

    private val exportCrashLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val text = CrashExport.readCrash(this) ?: return@registerForActivityResult
        lifecycleScope.launch {
            try {
                contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
                statusLine = "Crash log exported"
                logEvent("CRASH exported to ${uri.lastPathSegment}")
            } catch (e: Exception) {
                statusLine = "Crash export failed: ${e.message}"
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // S4.6 immersive (NEW DECISION by Robert — supersedes the plan's
        // status-bar decision, plan §3.1): Rosie Home is immersive full
        // screen — status bar + navigation/gesture bar hidden, hero
        // clock is the time. Re-hidden on every resume (a transient
        // reveal must not stick).
        hideSystemBars()
        logEvent("IMMERSIVE system bars hidden (transient-by-swipe) — hero clock is the time")
        appModel = AppModel(this)
        repository = LayoutRepository(this)

        appModel.registerCallback(launcherAppsCallback)
        reloadApps("launch")
        refreshHomeRole("launch")

        repository.seedIfNeeded { resolved, ran ->
            seedRan = ran
            if (ran) {
                logEvent("SEED seeded ${resolved.size} starters (Phone/Messages/Camera/Clock as resolvable)")
                reloadApps("after seed")
            } else {
                logEvent("SEED already stamped (schema $DATABASE_VERSION) — no re-seed")
            }
        }

        lifecycleScope.launch {
            onboardingDone = Prefs.onboardingDone(this@MainActivity)
            wallpaperChoice = Prefs.wallpaperChoice(this@MainActivity)
            clockVisible = Prefs.clockVisible(this@MainActivity)
            val asked = Prefs.homeRoleAsked(this@MainActivity)
            // First run: ask for the Home role up front (S1 gate item —
            // the 2.3 prompt was device-unproven; this is the same flow,
            // now in production code).
            if (!asked && homeRoleHeld == false) {
                requestHomeRole()
            }
        }

        if (CrashExport.hasCrash(this)) {
            statusLine = "A previous crash was saved — export it below"
            logEvent("CRASH previous crash file present")
        }

        setContent {
            // S4.2: the M3 primary is Rosie blue #1b83c4 (D-S6) in both
            // themes — the baseline M3 purple leaked into "Set as Home"
            // and the search underline because no colorScheme was ever
            // set (the app ran on M3 defaults). Only primary is
            // overridden; the rest stays baseline M3.
            MaterialTheme(
                colorScheme = if (isSystemInDarkTheme()) {
                    darkColorScheme(primary = RosieTokens.ACCENT)
                } else {
                    lightColorScheme(primary = RosieTokens.ACCENT)
                },
            ) {
            HomeScreen(
                apps = apps,
                homeRoleHeld = homeRoleHeld,
                preferredHome = preferredHome,
                onboardingDone = onboardingDone,
                seedRan = seedRan,
                statusLine = statusLine,
                eventLog = eventLog.toList(),
                seedLog = SeedLog.snapshot(),
                privateAppsHidden = appModel.privateAppsHidden,
                profilesSeen = appModel.profilesSeen,
                hasCrash = CrashExport.hasCrash(this),
                wallpaperChoice = wallpaperChoice,
                onWallpaperChange = { choice ->
                    wallpaperChoice = choice
                    lifecycleScope.launch { Prefs.setWallpaperChoice(this@MainActivity, choice) }
                    logEvent("WALLPAPER choice=$choice (0=W1 calibration, 1=W2 photo, 2=W3 pearl)")
                },
                clockVisible = clockVisible,
                onClockVisibleChange = { visible ->
                    clockVisible = visible
                    lifecycleScope.launch { Prefs.setClockVisible(this@MainActivity, visible) }
                    logEvent("CLOCK visible=$visible (drawer footer toggle, persisted)")
                },
                repository = repository,
                appModel = appModel,
                onRequestHomeRole = { requestHomeRole() },
                onOpenHomeSettings = { openHomeSettings() },
                onFinishOnboarding = {
                    onboardingDone = true
                    lifecycleScope.launch { Prefs.markOnboardingDone(this@MainActivity) }
                },
                onExportBackup = { exportBackupLauncher.launch("rosie-backup.json") },
                onImportBackup = { importBackupLauncher.launch(arrayOf("application/json")) },
                onExportCrash = { exportCrashLauncher.launch("rosie-last-crash.txt") },
                onLaunchApp = { app ->
                    if (!appModel.launch(app)) {
                        Toast.makeText(this, "Could not launch ${app.label}", Toast.LENGTH_SHORT).show()
                        logEvent("LAUNCH failed ${app.label}")
                    }
                },
                onLog = { logEvent(it) },
            )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        refreshHomeRole("resume")
    }

    /**
     * S4.6 immersive: hide the status bars + navigation bars, transient
     * by swipe (BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE — an edge swipe
     * reveals the bars temporarily; system navigation gestures — back,
     * Home, recents — keep working, the gesture pill is hidden at rest).
     * Content draws edge-to-edge (setDecorFitsSystemWindows false).
     * Trade-offs, stated plainly: the hero clock is the only time
     * display and battery % is visible only on a transient reveal;
     * the notification shade needs two swipes (first reveals the
     * status bar, second opens the shade); the red recording pill is
     * a SYSTEM overlay and will still show during recordings.
     */
    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.navigationBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    override fun onDestroy() {
        try {
            appModel.unregisterCallback(launcherAppsCallback)
        } catch (ignored: Exception) {
        }
        super.onDestroy()
    }

    private fun logEvent(line: String) {
        eventLog.add(0, line)
        if (eventLog.size > 30) eventLog.removeAt(eventLog.lastIndex)
    }

    private fun reloadApps(reason: String) {
        lifecycleScope.launch(Dispatchers.IO) {
            val loaded = appModel.loadApps()
            withContext(Dispatchers.Main) {
                apps.clear()
                apps.addAll(loaded)
                // S4.2: the drawer status line said "Starting…" forever
                // because nothing ever set it after load. It now reads
                // "Ready" once the model is loaded — but only from the
                // initial state, so a later backup/crash message is
                // never clobbered by a package-change reload.
                if (statusLine == "Starting…") statusLine = "Ready"
            }
            logEvent("APPS loaded ${loaded.size} (profiles=${appModel.profilesSeen}, private hidden=${appModel.privateAppsHidden}) — $reason")
        }
    }

    /** Home role: check BOTH RoleManager role-held AND preferred activity. */
    private fun refreshHomeRole(reason: String) {
        val rm = getSystemService(RoleManager::class.java)
        val held = try {
            rm?.isRoleHeld(RoleManager.ROLE_HOME) == true
        } catch (e: Exception) {
            false
        }
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val preferred = try {
            packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName == packageName
        } catch (e: Exception) {
            false
        }
        homeRoleHeld = held
        preferredHome = preferred
        logEvent("HOME-ROLE held=$held preferred=$preferred ($reason)")
    }

    private fun requestHomeRole() {
        try {
            val rm = getSystemService(RoleManager::class.java)
            if (rm == null) {
                statusLine = "RoleManager unavailable — use Home settings"
                return
            }
            if (rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                refreshHomeRole("already held")
                return
            }
            val intent = rm.createRequestRoleIntent(RoleManager.ROLE_HOME)
            logEvent("HOME-ROLE launching system prompt…")
            roleLauncher.launch(intent)
        } catch (e: Exception) {
            statusLine = "Home-role prompt failed: ${e.message}"
            logEvent("HOME-ROLE ERR ${e.javaClass.simpleName}")
        }
    }

    /** Settings fallback when the role prompt cannot be used. */
    private fun openHomeSettings() {
        try {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        } catch (e: Exception) {
            Toast.makeText(this, "Could not open Home settings", Toast.LENGTH_SHORT).show()
        }
    }
}
