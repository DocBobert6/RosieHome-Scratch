package com.rosie.home.data

import android.content.Context
import com.rosie.home.ui.RosieTokens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * S1 layout repository (manual DI — one repository, built in MainActivity).
 * Owns Room + the seed stamp. Seeding is idempotent: it runs only when
 * the stored stamp differs from DATABASE_VERSION, or when a previous
 * seed inserted 0 starters into an empty DB (S4.4 — a 0-insert seed is
 * never stamped as done), so a restore, a re-install, or a second
 * launch can never duplicate the starter set.
 */
class LayoutRepository(context: Context) {
    private val appContext = context.applicationContext
    private val db = LayoutDatabase.open(appContext)
    private val dao = db.homeItemDao()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val items: Flow<List<HomeItem>> = dao.observeAll()

    /** Seed the starter set on first run (or after a schema bump). Returns what was seeded.
     *
     * S4.4 seed-stamp rule (S4.3 diagnosis 1b): a seed that resolved
     * NOTHING must NOT be stamped as done. S4.1 stamped a 0-insert
     * seed (stamp=2, 0 starters), so the starter set could never
     * appear on that device again in any S4.x build. Now: the stamp is
     * written only when at least one starter resolved, the inserted
     * count is recorded (Prefs.KEY_SEED_INSERTED_COUNT), and a stamped
     * seed with 0 inserted AND an empty DB re-runs on the next launch
     * — which is exactly the state Robert's phone is in. A stamped
     * seed that inserted >0, or a DB that already holds placed items
     * (the user has arranged apps — never re-add starters on top),
     * still counts as done. No DATABASE_VERSION bump: no schema
     * change, so no migration is needed. */
    fun seedIfNeeded(onDone: (List<StarterSet.ResolvedStarter>, Boolean) -> Unit) {
        scope.launch {
            val stamp = Prefs.seedSchemaVersion(appContext)
            val seededCount = Prefs.seedInsertedCount(appContext)
            val existingCount = dao.count()
            val alreadyDone = stamp == DATABASE_VERSION &&
                (seededCount > 0 || existingCount > 0)
            if (alreadyDone) {
                withContext(Dispatchers.Main) { onDone(emptyList(), false) }
                return@launch
            }
            if (stamp == DATABASE_VERSION) {
                SeedLog.log(
                    "SEED re-running: previous seed inserted $seededCount with " +
                        "$existingCount items placed — not stamped as done",
                )
            }
            val resolved = StarterSet.resolve(appContext)
            val existing = dao.getAll()
            val known = existing.map { it.componentName }.toSet()
            val toInsert = resolved
                .filter { it.componentName !in known }
                .mapIndexed { idx, starter ->
                    // S2: starter set sits on the centre pane's bottom row
                    // (cells 12–15 of the 4×4 grid); orderIndex is global
                    // (pane*16 + cell) so ordering survives across panes.
                    val cell = RosieTokens.STARTER_FIRST_CELL + idx
                    HomeItem(
                        componentName = starter.componentName,
                        userSerial = starter.userSerial,
                        orderIndex = RosieTokens.HOME_PANE * RosieTokens.CELLS_PER_PANE + cell,
                        location = "home",
                        pane = RosieTokens.HOME_PANE,
                        cell = cell,
                        label = starter.label,
                    )
                }
            if (toInsert.isNotEmpty()) dao.insertAll(toInsert)
            Prefs.setSeedInsertedCount(appContext, toInsert.size)
            if (resolved.isNotEmpty()) {
                Prefs.markSeeded(appContext, DATABASE_VERSION)
            } else {
                // 0 resolved: do NOT stamp — the seed retries next launch.
                SeedLog.log("SEED done: 0 resolved — NOT stamping, will retry next launch")
            }
            SeedLog.log("SEED done: ${toInsert.size} inserted, ${resolved.size - toInsert.size} already present, stamp=$DATABASE_VERSION")
            withContext(Dispatchers.Main) { onDone(resolved, true) }
        }
    }

    /** Replace the whole layout with a parsed backup (restore). Dedupe already done by the parser. */
    fun restore(items: List<HomeItem>, onDone: (Boolean) -> Unit) {
        scope.launch {
            dao.deleteAll()
            if (items.isNotEmpty()) dao.insertAll(items)
            // Mark seeded so the starter set is not re-added on top of the restore.
            Prefs.markSeeded(appContext, DATABASE_VERSION)
            withContext(Dispatchers.Main) { onDone(true) }
        }
    }

    /** S2: move an app to a workspace cell (from the drawer, another
     * cell, or the pocket). Any pocket row for the app is removed; any
     * existing home row for the app is replaced — one row per app. */
    fun moveToWorkspace(component: String, userSerial: Long, label: String, pane: Int, cell: Int) {
        scope.launch {
            dao.deleteByComponent(component, "pocket")
            dao.deleteByComponent(component, "home")
            dao.insert(
                HomeItem(
                    componentName = component,
                    userSerial = userSerial,
                    orderIndex = pane * RosieTokens.CELLS_PER_PANE + cell,
                    location = "home",
                    pane = pane,
                    cell = cell,
                    label = label,
                ),
            )
        }
    }

    /** S2: remove an app from the workspace (Remove pill / drag off). */
    fun removeFromWorkspace(component: String) {
        scope.launch { dao.deleteByComponent(component, "home") }
    }

    /** S2: add an app to the Pocket (appended at the end, deduped).
     * Returns nothing; the UI dedupes first and logs the outcome. */
    fun addToPocket(component: String, userSerial: Long, label: String) {
        scope.launch {
            val existing = dao.getByLocation("pocket")
            if (existing.any { it.componentName == component }) return@launch
            val order = (dao.maxPocketOrder() ?: -1) + 1
            dao.insert(
                HomeItem(
                    componentName = component,
                    userSerial = userSerial,
                    orderIndex = order,
                    location = "pocket",
                    pane = -1,
                    cell = -1,
                    label = label,
                ),
            )
        }
    }

    /** S2: place an app into the Pocket at an exact order in one write
     * (insert + renumber together, so a drop onto a pocket item can
     * never race the append). Any workspace row for the app stays —
     * the caller removes it. */
    fun placeInPocket(component: String, userSerial: Long, label: String, orderedComponents: List<String>) {
        scope.launch {
            dao.deleteByComponent(component, "pocket")
            val items = dao.getByLocation("pocket").associateBy { it.componentName }
            for ((idx, comp) in orderedComponents.withIndex()) {
                if (comp == component) continue
                val item = items[comp] ?: continue
                dao.updatePosition(item.id, -1, -1, idx, "pocket")
            }
            val at = orderedComponents.indexOf(component).coerceAtLeast(0)
            dao.insert(
                HomeItem(
                    componentName = component,
                    userSerial = userSerial,
                    orderIndex = at,
                    location = "pocket",
                    pane = -1,
                    cell = -1,
                    label = label,
                ),
            )
            // Renumber densely so the inserted row and the shifted rows agree.
            val all = dao.getByLocation("pocket")
            val byComp = all.associateBy { it.componentName }
            for ((idx, comp) in orderedComponents.withIndex()) {
                val item = byComp[comp] ?: continue
                dao.updatePosition(item.id, -1, -1, idx, "pocket")
            }
        }
    }

    /** S2: remove an app from the Pocket (Remove pill / drag out). */
    fun removeFromPocket(component: String) {
        scope.launch {
            dao.deleteByComponent(component, "pocket")
            renumberPocketLocked()
        }
    }

    /** S2: reorder the Pocket to the given component order (long-press drag). */
    fun reorderPocket(orderedComponents: List<String>) {
        scope.launch {
            val items = dao.getByLocation("pocket")
            val byComponent = items.associateBy { it.componentName }
            for ((idx, component) in orderedComponents.withIndex()) {
                val item = byComponent[component] ?: continue
                dao.updatePosition(item.id, -1, -1, idx, "pocket")
            }
        }
    }

    /** S2: rename a placed app's label snapshot (Edit pill). */
    fun renameItem(component: String, location: String, newLabel: String) {
        scope.launch { dao.updateLabel(component, location, newLabel) }
    }

    private suspend fun renumberPocketLocked() {
        val items = dao.getByLocation("pocket")
        for ((idx, item) in items.withIndex()) {
            dao.updatePosition(item.id, -1, -1, idx, "pocket")
        }
    }

    suspend fun currentItems(): List<HomeItem> = dao.getAll()
}
