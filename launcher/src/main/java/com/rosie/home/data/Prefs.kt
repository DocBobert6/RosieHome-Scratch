package com.rosie.home.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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
}
