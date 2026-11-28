package com.rosie.home.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * S1 layout repository (manual DI — one repository, built in MainActivity).
 * Owns Room + the seed stamp. Seeding is idempotent: it runs only when
 * the stored stamp differs from DATABASE_VERSION, so a restore, a
 * re-install, or a second launch can never duplicate the starter set.
 */
class LayoutRepository(context: Context) {
    private val appContext = context.applicationContext
    private val db = LayoutDatabase.open(appContext)
    private val dao = db.homeItemDao()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val items: Flow<List<HomeItem>> = dao.observeAll()

    /** Seed the starter set on first run (or after a schema bump). Returns what was seeded. */
    fun seedIfNeeded(onDone: (List<StarterSet.ResolvedStarter>, Boolean) -> Unit) {
        scope.launch {
            val stamp = Prefs.seedSchemaVersion(appContext)
            if (stamp == DATABASE_VERSION) {
                withContext(Dispatchers.Main) { onDone(emptyList(), false) }
                return@launch
            }
            val resolved = StarterSet.resolve(appContext)
            val existing = dao.getAll()
            val known = existing.map { it.componentName }.toSet()
            val toInsert = resolved
                .filter { it.componentName !in known }
                .mapIndexed { idx, starter ->
                    HomeItem(
                        componentName = starter.componentName,
                        userSerial = starter.userSerial,
                        orderIndex = (existing.maxOfOrNull { it.orderIndex } ?: -1) + 1 + idx,
                        location = "home",
                        label = starter.label,
                    )
                }
            if (toInsert.isNotEmpty()) dao.insertAll(toInsert)
            Prefs.markSeeded(appContext, DATABASE_VERSION)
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

    suspend fun currentItems(): List<HomeItem> = dao.getAll()
}
