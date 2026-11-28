package com.rosie.home.model

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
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
     * S4.4 icon cache, keyed by flattened component. Only successful
     * bitmaps are cached — a failed load is re-attempted on the next
     * pass instead of being frozen as a permanent letter tile. Pruned
     * to the current app list on every loadIcons pass, so uninstalled
     * apps never accumulate bitmaps here.
     */
    private val iconBitmapCache = mutableMapOf<String, Bitmap>()

    /**
     * S4.4: load every app's icon bitmap in ONE pass. ONE
     * `getActivityList` per profile (the S4.3 code did one IPC query
     * per app, per composition — 100+ queries on the composition
     * thread), on the caller's thread (the caller runs this off the
     * composition thread — see HomeScreen). Fallback chain per app,
     * each step logged (tag RosieIcons) and the FIRST failure kept in
     * the result so Diagnostics can pin the step on device:
     *   1. Rosie custom icon from the mapping table (empty in S4.4 —
     *      S5b owns the artwork; the lookup still runs, so the table
     *      is wired, not dead code).
     *   2. LauncherActivityInfo.getIcon(densityDpi).
     *   3. PackageManager.getActivityIcon(component).
     *   4. PackageManager.getApplicationIcon(package).
     * Step 5, toBitmapSafe, guards the AdaptiveIconDrawable
     * intrinsic-size failure (intrinsic -1/0/oversized). The letter
     * tile stays only as the last-resort fallback in the UI when all
     * of the above fail — it must never be the normal case again.
     */
    fun loadIcons(apps: List<RosieApp>, densityDpi: Int): IconLoadResult {
        val pm = context.packageManager
        val wanted = apps.map { it.component.flattenToString() }.toSet()
        synchronized(iconBitmapCache) {
            iconBitmapCache.keys.retainAll(wanted)
        }
        // One getActivityList per profile -> component -> info.
        val infoByComponent = mutableMapOf<String, android.content.pm.LauncherActivityInfo>()
        val profiles = try {
            userManager.userProfiles
        } catch (e: Exception) {
            listOf(Process.myUserHandle())
        }
        for (handle in profiles) {
            val list = try {
                launcherApps.getActivityList(null, handle)
            } catch (e: Exception) {
                android.util.Log.d(
                    "RosieIcons",
                    "loadIcons: getActivityList threw ${e.javaClass.simpleName} for profile $handle",
                )
                continue
            }
            for (info in list) {
                infoByComponent.putIfAbsent(info.componentName.flattenToString(), info)
            }
        }
        val out = mutableMapOf<String, Bitmap?>()
        var firstFailure: String? = null
        for (app in apps) {
            val key = app.component.flattenToString()
            val cached = synchronized(iconBitmapCache) { iconBitmapCache[key] }
            if (cached != null) {
                out[key] = cached
                continue
            }
            // Per-app failure reason: only promoted to firstFailure if
            // the app ends with NO bitmap (a step that fails but is
            // rescued by a later fallback is not a failure).
            var appFailure: String? = null
            var drawable: Drawable? = null
            var step = "no icon source"
            // 1. Rosie custom icon (mapping table — empty in S4.4).
            val customRes = RosieIconMap.customIconResFor(app.label.toString())
            if (customRes != null) {
                drawable = try {
                    context.getDrawable(customRes)
                } catch (e: Exception) {
                    appFailure = "custom icon res $customRes threw ${e.javaClass.simpleName}"
                    null
                }
                if (drawable != null) step = "custom"
            }
            // 2. LauncherActivityInfo.getIcon.
            if (drawable == null) {
                val info = infoByComponent[key]
                if (info == null) {
                    appFailure = "no LauncherActivityInfo"
                } else {
                    var threw: Exception? = null
                    drawable = try {
                        info.getIcon(densityDpi)
                    } catch (e: Exception) {
                        threw = e
                        null
                    }
                    when {
                        threw != null -> appFailure = "getIcon threw ${threw.javaClass.simpleName}"
                        drawable == null -> appFailure = "getIcon returned null"
                        else -> step = "launcher"
                    }
                }
            }
            // 3. PackageManager activity icon.
            if (drawable == null) {
                drawable = try {
                    pm.getActivityIcon(app.component)
                } catch (e: Exception) {
                    null
                }
                if (drawable != null) step = "pm-activity"
            }
            // 4. PackageManager application icon.
            if (drawable == null) {
                drawable = try {
                    pm.getApplicationIcon(app.component.packageName)
                } catch (e: Exception) {
                    appFailure = "all icon sources failed (${appFailure ?: e.javaClass.simpleName})"
                    null
                }
                if (drawable != null) step = "pm-app"
            }
            val bitmap = drawable?.toBitmapSafe()
            if (bitmap == null) {
                if (drawable != null) appFailure = "toBitmapSafe failed (step=$step)"
                if (appFailure != null) {
                    if (firstFailure == null) {
                        firstFailure = "$appFailure for ${app.label} ($key)"
                    }
                    android.util.Log.d("RosieIcons", "loadIcons: $appFailure for ${app.label}")
                }
                out[key] = null
            } else {
                out[key] = bitmap
                synchronized(iconBitmapCache) { iconBitmapCache[key] = bitmap }
            }
        }
        val loaded = out.values.count { it != null }
        android.util.Log.d("RosieIcons", "loadIcons: loaded $loaded/${apps.size} (first failure: ${firstFailure ?: "none"})")
        return IconLoadResult(out, loaded, apps.size, firstFailure)
    }

    /**
     * S4.4 Phone picker source: dialer-capable apps, from
     * `queryIntentActivities(ACTION_DIAL, 0)` intersected with the
     * LauncherApps list BY PACKAGE (not exact activity — the DIAL
     * handler need not be a launcher activity itself). One entry per
     * package, sorted by label. Zero entries means no dialer is
     * installed — the picker then shows a Play Store search, never a
     * bare toast.
     */
    fun queryDialers(): List<RosieApp> {
        val pm = context.packageManager
        val dialable = try {
            pm.queryIntentActivities(Intent(Intent.ACTION_DIAL), 0)
        } catch (e: Exception) {
            emptyList()
        }
        if (dialable.isEmpty()) return emptyList()
        val packages = dialable.mapNotNull { it.activityInfo?.packageName }.toSet()
        return loadApps()
            .filter { it.component.packageName in packages }
            .distinctBy { it.component.packageName }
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

/**
 * S4.4: resolve an intent to a LAUNCHER activity's flattened
 * "package/class" string, or null. Uses
 * `queryIntentActivities(intent, 0)` intersected with the
 * LauncherApps list BY PACKAGE — never `MATCH_DEFAULT_ONLY`
 * (R-A, S4.3 diagnosis): MATCH_DEFAULT_ONLY returns null when no
 * default is set, which is not the same as "no app installed",
 * and it can resolve to a non-launcher activity that the
 * byComponent lookup then misses. The package intersection fixes
 * both: any handler package with a launcher activity resolves to
 * that launcher activity. The first query result (system-preferred
 * order) whose package has a launcher activity wins.
 * Top-level so Backup.StarterSet and the FlipClock resolvers share
 * the one implementation.
 */
fun resolveLauncherComponentForIntent(context: Context, intent: Intent): String? {
    val pm = context.packageManager
    val candidates = try {
        pm.queryIntentActivities(intent, 0)
    } catch (e: Exception) {
        return null
    } ?: return null
    if (candidates.isEmpty()) return null
    val launcherApps =
        context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
            ?: return null
    val userManager =
        context.getSystemService(Context.USER_SERVICE) as? UserManager
    val profiles = try {
        userManager?.userProfiles ?: listOf(Process.myUserHandle())
    } catch (e: Exception) {
        listOf(Process.myUserHandle())
    }
    val byPackage = mutableMapOf<String, String>()
    for (handle in profiles) {
        val list = try {
            launcherApps.getActivityList(null, handle)
        } catch (e: Exception) {
            continue
        }
        for (info in list) {
            byPackage.putIfAbsent(
                info.componentName.packageName,
                info.componentName.flattenToString(),
            )
        }
    }
    for (resolveInfo in candidates) {
        val pkg = resolveInfo.activityInfo?.packageName ?: continue
        byPackage[pkg]?.let { return it }
    }
    return null
}

/**
 * S4.4: draw any icon drawable into a bitmap, or null on failure.
 * AdaptiveIconDrawable reports an intrinsic size of -1 (and some
 * icons report 0 or an oversized intrinsic); both used to flow
 * into Bitmap.createBitmap unguarded. The size is clamped to
 * 1..512px and the draw is guarded, so a bad drawable fails one
 * app's icon instead of the whole load.
 */
fun Drawable.toBitmapSafe(sizePx: Int = 96): Bitmap? {
    return try {
        val w = intrinsicWidth.takeIf { it > 0 }?.coerceIn(1, 512) ?: sizePx
        val h = intrinsicHeight.takeIf { it > 0 }?.coerceIn(1, 512) ?: sizePx
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        // mutate() first: a drawable from getDrawable() can be a
        // shared constant-state instance — never move its bounds
        // for anyone else.
        mutate()
        setBounds(0, 0, w, h)
        draw(canvas)
        bitmap
    } catch (e: Exception) {
        android.util.Log.d(
            "RosieIcons",
            "toBitmapSafe FAILED (${e.javaClass.simpleName})",
        )
        null
    }
}

/** Result of one icon load pass: the bitmaps plus the counts and the
 * first failure, so the step is pinned on device (Diagnostics +
 * event log), not only in logcat that nobody reads. */
data class IconLoadResult(
    val bitmaps: Map<String, Bitmap?>,
    val loaded: Int,
    val total: Int,
    /** e.g. "getIcon threw SecurityException for Foo" — null when all loaded. */
    val firstFailure: String?,
) {
    val summary: String
        get() = "loaded $loaded/$total" +
            (firstFailure?.let { ", first failure: $it" } ?: ", no failures")
}
