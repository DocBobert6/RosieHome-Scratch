package com.rosie.home.model

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager

/**
 * S1 app model, on LauncherApps (plan §1/§2 bucket (a) — framework API,
 * never raw PackageManager). Per-profile lists, live callbacks,
 * work-profile badges. Private-space apps (D-S17) are hidden from the
 * model entirely — never listed, never launched.
 */
data class RosieApp(
    val component: ComponentName,
    val label: CharSequence,
    val user: UserHandle,
    val isWorkProfile: Boolean,
)

class AppModel(private val context: Context) {
    private val launcherApps =
        context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val userManager =
        context.getSystemService(Context.USER_SERVICE) as UserManager

    /** Number of private-space apps hidden on the last load (status line). */
    var privateAppsHidden: Int = 0
        private set

    /** Number of profiles seen on the last load. */
    var profilesSeen: Int = 0
        private set

    /**
     * Private-space detection (D-S17). There is NO public API for this:
     * `UserManager.isPrivateProfile(UserHandle)` is hidden (@SystemApi) and
     * does not resolve against SDK 37 (CI 46169146734 proved it). So this
     * is reflection with a graceful fallback: if the hidden method is
     * absent or blocked, the profile is treated as NOT private and its
     * apps are shown — a documented limitation, never a crash. When the
     * private space is locked, `getActivityList` returns nothing for it
     * anyway, so the visible window is only the unlocked state.
     */
    fun isPrivateProfile(handle: UserHandle): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        return try {
            val method = userManager.javaClass.getMethod("isPrivateProfile", UserHandle::class.java)
            method.isAccessible = true
            method.invoke(userManager, handle) as? Boolean ?: false
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Work-profile detection. `UserManager.isManagedProfile()` takes NO
     * argument (it describes the calling user only — CI 46169146734) and
     * there is no public per-handle variant, so: any profile that is
     * neither the current user nor the private profile is treated as the
     * work profile. On a phone that is exactly the managed-profile case.
     */
    fun isWorkProfile(handle: UserHandle): Boolean {
        if (handle == Process.myUserHandle()) return false
        return !isPrivateProfile(handle)
    }

    /** All launchable apps for the current user + work profile, private space excluded. */
    fun loadApps(): List<RosieApp> {
        val out = mutableListOf<RosieApp>()
        var hidden = 0
        val profiles = try {
            userManager.userProfiles
        } catch (e: Exception) {
            listOf(Process.myUserHandle())
        }
        profilesSeen = profiles.size
        for (handle in profiles) {
            val activities = try {
                launcherApps.getActivityList(null, handle)
            } catch (e: Exception) {
                continue
            }
            if (isPrivateProfile(handle)) {
                // D-S17: private-space apps are hidden from the model entirely.
                hidden += activities.size
                continue
            }
            val isWork = isWorkProfile(handle)
            for (info in activities) {
                out.add(RosieApp(info.componentName, info.label, handle, isWork))
            }
        }
        privateAppsHidden = hidden
        return out.sortedBy { it.label.toString().lowercase() }
    }

    /** Work-profile badge icon for an app, or null. */
    fun badgedIcon(app: RosieApp, densityDpi: Int): android.graphics.drawable.Drawable? {
        if (!app.isWorkProfile) return null
        return try {
            val info = launcherApps.getActivityList(null, app.user)
                .firstOrNull { it.componentName == app.component }
                ?: return null
            val icon = info.getIcon(densityDpi)
            context.packageManager.getUserBadgedIcon(icon, app.user)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * S4.2: every failure step logs (tag RosieIcons). The S4.1 audit
     * could not pin why drawer icons were letter tiles because this
     * function swallowed all three failure modes silently: no matching
     * LauncherActivityInfo, getIcon returning null, and toBitmap
     * throwing (logged by the caller in HomeScreen).
     */
    fun iconFor(app: RosieApp, densityDpi: Int): android.graphics.drawable.Drawable? {
        val info = try {
            launcherApps.getActivityList(null, app.user)
                .firstOrNull { it.componentName == app.component }
        } catch (e: Exception) {
            android.util.Log.d(
                "RosieIcons",
                "iconFor ${app.label}: getActivityList threw ${e.javaClass.simpleName}",
            )
            return null
        }
        if (info == null) {
            android.util.Log.d(
                "RosieIcons",
                "iconFor ${app.label}: no LauncherActivityInfo for ${app.component.flattenToString()}",
            )
            return null
        }
        val icon = try {
            info.getIcon(densityDpi)
        } catch (e: Exception) {
            android.util.Log.d(
                "RosieIcons",
                "iconFor ${app.label}: getIcon threw ${e.javaClass.simpleName}",
            )
            null
        }
        if (icon == null) {
            android.util.Log.d("RosieIcons", "iconFor ${app.label}: getIcon returned null")
        }
        return icon
    }

    fun launch(app: RosieApp): Boolean {
        return try {
            launcherApps.startMainActivity(app.component, app.user, null, null)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun registerCallback(callback: LauncherApps.Callback) {
        launcherApps.registerCallback(callback)
    }

    fun unregisterCallback(callback: LauncherApps.Callback) {
        launcherApps.unregisterCallback(callback)
    }
}
