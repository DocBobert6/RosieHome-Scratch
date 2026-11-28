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

    fun isPrivateProfile(handle: UserHandle): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        return try {
            userManager.isPrivateProfile(handle)
        } catch (e: Exception) {
            false
        }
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
            val isWork = try {
                userManager.isManagedProfile(handle)
            } catch (e: Exception) {
                false
            }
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

    fun iconFor(app: RosieApp, densityDpi: Int): android.graphics.drawable.Drawable? {
        return try {
            launcherApps.getActivityList(null, app.user)
                .firstOrNull { it.componentName == app.component }
                ?.getIcon(densityDpi)
        } catch (e: Exception) {
            null
        }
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
