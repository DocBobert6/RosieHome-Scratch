package com.rosie.home.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/**
 * S1 layout persistence (plan §3 S1): Room is the single source of truth
 * for layout. Every ordered list carries an explicit order-index column
 * (never a Set, never implicit row order). The seed state lives IN Room,
 * keyed on a DB schema-version stamp held in DataStore — not in DataStore
 * itself (see Prefs.KEY_LAYOUT_SEED_SCHEMA_VERSION).
 *
 * DB schema version: 2 (S2 adds `pane` + `cell` so a workspace item
 * knows which of the 7 panes and which of the 16 cells it sits in, and
 * so pocket items — location "pocket" — carry their order. Bump
 * DATABASE_VERSION (and the seed stamp) when the schema changes;
 * destructive migration is acceptable in S1/S2 — the layout is
 * re-seedable from code and restorable from a Rosie backup.
 */
const val DATABASE_VERSION = 2

@Entity(tableName = "home_items")
data class HomeItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Flattened ComponentName (package/class). Resolved at runtime, never a model item. */
    val componentName: String,
    /** UserHandle serial number (UserManager.getSerialNumberForUser); 0 = current user. */
    val userSerial: Long,
    /** Explicit position in the ordered list. */
    @ColumnInfo(name = "order_index") val orderIndex: Int,
    /** "home" in S1 (pocket/drawer locations are S2+; the column exists now). */
    val location: String = "home",
    /** S2: which of the 7 panes this workspace item sits on (3 = centre/Home; -1 for pocket). */
    val pane: Int = 3,
    /** S2: which of the 16 cells (0..15) on that pane; -1 = unplaced / pocket item. */
    val cell: Int = -1,
    /** Label snapshot at seed/restore time (display only; LauncherApps is the live label). */
    val label: String = "",
)

@Dao
interface HomeItemDao {
    @Query("SELECT * FROM home_items ORDER BY `order_index` ASC")
    fun observeAll(): Flow<List<HomeItem>>

    @Query("SELECT * FROM home_items ORDER BY `order_index` ASC")
    suspend fun getAll(): List<HomeItem>

    @Query("SELECT COUNT(*) FROM home_items")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<HomeItem>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: HomeItem): Long

    @Query("SELECT * FROM home_items WHERE location = :location ORDER BY `order_index` ASC")
    suspend fun getByLocation(location: String): List<HomeItem>

    @Query("UPDATE home_items SET pane = :pane, cell = :cell, `order_index` = :orderIndex, location = :location WHERE id = :id")
    suspend fun updatePosition(id: Long, pane: Int, cell: Int, orderIndex: Int, location: String)

    @Query("DELETE FROM home_items WHERE componentName = :component AND location = :location")
    suspend fun deleteByComponent(component: String, location: String)

    @Query("UPDATE home_items SET label = :label WHERE componentName = :component AND location = :location")
    suspend fun updateLabel(component: String, location: String, label: String)

    @Query("SELECT MAX(`order_index`) FROM home_items WHERE location = 'pocket'")
    suspend fun maxPocketOrder(): Int?

    @Query("DELETE FROM home_items")
    suspend fun deleteAll()
}

@Database(entities = [HomeItem::class], version = DATABASE_VERSION, exportSchema = false)
abstract class LayoutDatabase : RoomDatabase() {
    abstract fun homeItemDao(): HomeItemDao

    companion object {
        fun open(context: Context): LayoutDatabase =
            Room.databaseBuilder(context, LayoutDatabase::class.java, "rosie_layout.db")
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
