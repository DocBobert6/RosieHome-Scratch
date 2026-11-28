package com.rosie.home.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.rosie.home.ui.RosieTokens
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * S1 preferences (DataStore). Holds flags only — the layout itself lives
 * in Room. The seed stamp records which DB schema version the Room seed
 * was written for: seeding re-runs only when the stamp differs from
 * DATABASE_VERSION, so a restore or a re-install never duplicates the
 * starter set.
 */
val Context.rosieDataStore: DataStore<Preferences> by preferencesDataStore(name = "rosie_prefs")

object Prefs {
    val KEY_LAYOUT_SEED_SCHEMA_VERSION = intPreferencesKey("layout_seed_schema_version")
    val KEY_HOME_ROLE_ASKED = booleanPreferencesKey("home_role_asked")
    val KEY_ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
    /** S3 wallpaper choice: 0 = W1 calibration, 1 = W2 photo (default), 2 = W3 pearl gradient. */
    val KEY_WALLPAPER = intPreferencesKey("wallpaper_choice")
    /** S4 flip-clock visibility: true = shown (default), false = hidden. Position is locked either way. */
    val KEY_CLOCK_VISIBLE = booleanPreferencesKey("clock_visible")
    /** S4.4 Phone picker: flattened "package/class" of the dialer the user chose, or absent. */
    val KEY_PHONE_APP_COMPONENT = stringPreferencesKey("phone_app_component")
    /** S4.4 seed bookkeeping: how many starters the last seed run inserted.
     * A seed that inserted 0 must NOT count as done (see LayoutRepository) —
     * without this, a 0-insert seed (S4.1) stamps the schema version and the
     * starter set can never appear on that device again. */
    val KEY_SEED_INSERTED_COUNT = intPreferencesKey("layout_seed_inserted_count")
    /** S4.5 ring slots: flattened "package/class" per slot, or absent
     * (= use the slot's default resolver). Slot 0 defaults to the saved
     * Phone choice (or first dialer); 1–3 default to Messages / Camera /
     * Clock. A saved slot is INDEPENDENT of the Phone pill choice
     * (KEY_PHONE_APP_COMPONENT) once set — changing slot 0 never changes
     * what the Phone pill opens. */
    val KEY_RING_SLOT_0 = stringPreferencesKey("ring_slot_0")
    val KEY_RING_SLOT_1 = stringPreferencesKey("ring_slot_1")
    val KEY_RING_SLOT_2 = stringPreferencesKey("ring_slot_2")
    val KEY_RING_SLOT_3 = stringPreferencesKey("ring_slot_3")

    suspend fun seedSchemaVersion(context: Context): Int =
        context.rosieDataStore.data.map { it[KEY_LAYOUT_SEED_SCHEMA_VERSION] ?: 0 }.first()

    suspend fun markSeeded(context: Context, schemaVersion: Int) {
        context.rosieDataStore.edit { it[KEY_LAYOUT_SEED_SCHEMA_VERSION] = schemaVersion }
    }

    suspend fun homeRoleAsked(context: Context): Boolean =
        context.rosieDataStore.data.map { it[KEY_HOME_ROLE_ASKED] ?: false }.first()

    suspend fun markHomeRoleAsked(context: Context) {
        context.rosieDataStore.edit { it[KEY_HOME_ROLE_ASKED] = true }
    }

    suspend fun onboardingDone(context: Context): Boolean =
        context.rosieDataStore.data.map { it[KEY_ONBOARDING_DONE] ?: false }.first()

    suspend fun markOnboardingDone(context: Context) {
        context.rosieDataStore.edit { it[KEY_ONBOARDING_DONE] = true }
    }

    suspend fun wallpaperChoice(context: Context): Int =
        context.rosieDataStore.data.map { it[KEY_WALLPAPER] ?: RosieTokens.WALLPAPER_W2 }.first()

    suspend fun setWallpaperChoice(context: Context, choice: Int) {
        context.rosieDataStore.edit { it[KEY_WALLPAPER] = choice }
    }

    suspend fun clockVisible(context: Context): Boolean =
        context.rosieDataStore.data.map { it[KEY_CLOCK_VISIBLE] ?: true }.first()

    suspend fun setClockVisible(context: Context, visible: Boolean) {
        context.rosieDataStore.edit { it[KEY_CLOCK_VISIBLE] = visible }
    }

    suspend fun phoneAppComponent(context: Context): String? =
        context.rosieDataStore.data.map { it[KEY_PHONE_APP_COMPONENT] }.first()

    suspend fun setPhoneAppComponent(context: Context, component: String?) {
        context.rosieDataStore.edit {
            if (component == null) it.remove(KEY_PHONE_APP_COMPONENT)
            else it[KEY_PHONE_APP_COMPONENT] = component
        }
    }

    suspend fun seedInsertedCount(context: Context): Int =
        context.rosieDataStore.data.map { it[KEY_SEED_INSERTED_COUNT] ?: 0 }.first()

    suspend fun setSeedInsertedCount(context: Context, count: Int) {
        context.rosieDataStore.edit { it[KEY_SEED_INSERTED_COUNT] = count }
    }

    private fun ringSlotKey(index: Int) = when (index) {
        0 -> KEY_RING_SLOT_0
        1 -> KEY_RING_SLOT_1
        2 -> KEY_RING_SLOT_2
        else -> KEY_RING_SLOT_3
    }

    /** S4.5: saved ring-slot component ("package/class"), or null = default. */
    suspend fun ringSlot(context: Context, index: Int): String? =
        context.rosieDataStore.data.map { it[ringSlotKey(index)] }.first()

    suspend fun setRingSlot(context: Context, index: Int, component: String?) {
        context.rosieDataStore.edit {
            if (component == null) it.remove(ringSlotKey(index))
            else it[ringSlotKey(index)] = component
        }
    }
}
