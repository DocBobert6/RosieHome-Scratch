package com.rosie.home.data

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.provider.MediaStore
import androidx.core.net.toUri
import com.rosie.home.model.resolveLauncherComponentForIntent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * S1 starter set + backup/restore (plan §3 S1, D-S22 Rosie-only format).
 *
 * First-run starter set — Phone, Messages, Camera, Clock (decided
 * 2026-11-27) — seeded IN CODE, verified by the seed stamp in DataStore.
 * Each starter app is resolved at runtime via a system intent, then
 * confirmed to exist in the LauncherApps activity list for the current
 * user. No package name is ever hardcoded; no XML default layout exists
 * (the default_workspace_*.xml mechanism is abandoned — plan §2).
 * An app that cannot be resolved on this device is skipped and reported,
 * never faked into the grid.
 */
object StarterSet {
    /** Intent that resolves to the device's phone app. */
    private fun phoneIntent() = Intent(Intent.ACTION_DIAL)

    /** Intent that resolves to the device's messaging app. */
    private fun messagesIntent(): Intent =
        Intent(Intent.ACTION_SENDTO, "smsto:".toUri())

    /** Intent that resolves to the device's camera app. */
    private fun cameraIntent() = Intent(MediaStore.ACTION_IMAGE_CAPTURE)

    /** Intent that resolves to the device's clock app. */
    private fun clockIntent() = Intent(AlarmClock.ACTION_SHOW_ALARMS)

    data class ResolvedStarter(val label: String, val componentName: String, val userSerial: Long)

    /** Resolve the four starters against the live system. Returns only what resolved.
     * S4.4 (R-A): resolves with queryIntentActivities intersected with
     * the LauncherApps list BY PACKAGE (see
     * model.resolveLauncherComponentForIntent) — never
     * MATCH_DEFAULT_ONLY, which returns null when no default is set
     * and reads as "not resolvable" although the app is installed.
     * The returned component is always a LAUNCHER activity, so the
     * seed's byComponent lookup can never miss it. */
    suspend fun resolve(context: Context): List<ResolvedStarter> =
        withContext(Dispatchers.IO) {
            val out = mutableListOf<ResolvedStarter>()
            val candidates = listOf(
                "Phone" to phoneIntent(),
                "Messages" to messagesIntent(),
                "Camera" to cameraIntent(),
                "Clock" to clockIntent(),
            )
            for ((label, intent) in candidates) {
                val component = resolveLauncherComponentForIntent(context, intent)
                if (component == null) {
                    SeedLog.log("SEED $label: not resolvable on this device — skipped")
                    continue
                }
                out.add(ResolvedStarter(label, component, 0L))
                SeedLog.log("SEED $label: $component")
            }
            out
        }
}

/** In-memory seed log, shown on the homescreen status card. */
object SeedLog {
    private val lines = mutableListOf<String>()
    fun log(line: String) {
        synchronized(lines) {
            lines.add(line)
            if (lines.size > 40) lines.removeAt(0)
        }
    }
    fun snapshot(): List<String> = synchronized(lines) { lines.toList() }
}

/**
 * Backup/restore in Rosie's own format (D-S22 — Rosie only, no fork
 * import). One JSON document, versioned. Restore replaces the whole
 * layout (dedupe by component+user+location, order-index preserved), so
 * restoring twice never duplicates and the dock — fixed chrome, never
 * in the backup — can never come back empty.
 */
object Backup {
    const val FORMAT_VERSION = 2

    fun exportJson(items: List<HomeItem>): String {
        val arr = JSONArray()
        for (item in items) {
            arr.put(
                JSONObject()
                    .put("component", item.componentName)
                    .put("userSerial", item.userSerial)
                    .put("orderIndex", item.orderIndex)
                    .put("location", item.location)
                    .put("pane", item.pane)
                    .put("cell", item.cell)
                    .put("label", item.label),
            )
        }
        return JSONObject()
            .put("format", "rosie-home-backup")
            .put("version", FORMAT_VERSION)
            .put("items", arr)
            .toString(2)
    }

    data class RestoreResult(
        val imported: Int,
        val duplicatesSkipped: Int,
        val ok: Boolean,
        val error: String? = null,
        val items: List<HomeItem> = emptyList(),
    )

    /** Parse + dedupe a backup document into HomeItems (order-index kept). */
    fun parseRestore(json: String): RestoreResult {
        return try {
            val root = JSONObject(json)
            if (root.optString("format") != "rosie-home-backup") {
                return RestoreResult(0, 0, false, "not a Rosie Home backup")
            }
            // S2: v1 backups (no pane/cell) are still accepted — their
            // items land unplaced (cell=-1) and the homescreen assigns
            // them the first free cells on the centre pane.
            if (root.optInt("version", -1) !in listOf(1, FORMAT_VERSION)) {
                return RestoreResult(0, 0, false, "unsupported backup version ${root.optInt("version", -1)}")
            }
            val arr = root.getJSONArray("items")
            val seen = mutableSetOf<String>()
            val items = mutableListOf<HomeItem>()
            var dupes = 0
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val key = "${o.getString("component")}|${o.optLong("userSerial", 0)}|${o.optString("location", "home")}"
                if (!seen.add(key)) {
                    dupes++
                    continue
                }
                items.add(
                    HomeItem(
                        componentName = o.getString("component"),
                        userSerial = o.optLong("userSerial", 0),
                        orderIndex = o.optInt("orderIndex", items.size),
                        location = o.optString("location", "home"),
                        pane = o.optInt("pane", 3),
                        cell = o.optInt("cell", -1),
                        label = o.optString("label", ""),
                    ),
                )
            }
            // Re-number order indexes densely, preserving file order.
            val renumbered = items.sortedBy { it.orderIndex }
                .mapIndexed { idx, it -> it.copy(orderIndex = idx) }
            RestoreResult(renumbered.size, dupes, true, items = renumbered)
        } catch (e: Exception) {
            RestoreResult(0, 0, false, "${e.javaClass.simpleName}: ${e.message}")
        }
    }
}
