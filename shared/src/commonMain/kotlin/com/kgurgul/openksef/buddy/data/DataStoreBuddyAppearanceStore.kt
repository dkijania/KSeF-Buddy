/*
 * Copyright 2026 dkijania (KSeF Buddy)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.kgurgul.openksef.buddy.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.kgurgul.openksef.buddy.domain.AccentColor
import com.kgurgul.openksef.buddy.domain.BuddyAppearance
import com.kgurgul.openksef.buddy.domain.BuddyAppearanceStore
import com.kgurgul.openksef.buddy.domain.BuddyViewMode
import com.kgurgul.openksef.buddy.domain.CalendarRange
import com.kgurgul.openksef.buddy.domain.ThemeMode
import com.kgurgul.openksef.data.local.dataStorePath
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import okio.Path.Companion.toPath

/**
 * Wygląd zapisany w osobnym pliku preferencji, obok ustawień logowania. Wylogowanie
 * (`TokenStore.clear`) go nie usuwa. Plik nie zawiera danych faktur ani tokenu.
 */
class DataStoreBuddyAppearanceStore(
    private val dataStore: DataStore<Preferences>,
    scope: CoroutineScope,
) : BuddyAppearanceStore {

    override val appearance: StateFlow<BuddyAppearance> =
        dataStore.data
            .map { prefs ->
                prefs.toAppearance()
            }
            // Uszkodzony plik nie blokuje aplikacji: zostaje wygląd domyślny.
            .catch { emit(BuddyAppearance()) }
            .stateIn(scope, SharingStarted.Eagerly, BuddyAppearance())

    override suspend fun current(): BuddyAppearance =
        try {
            dataStore.data.first().toAppearance()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            BuddyAppearance()
        }

    override suspend fun update(transform: (BuddyAppearance) -> BuddyAppearance) {
        dataStore.edit { prefs ->
            val updated = transform(prefs.toAppearance())
            val name = BuddyAppearance.cleanName(updated.name).trim()
            if (name.isEmpty()) prefs.remove(NAME) else prefs[NAME] = name
            prefs[THEME] = updated.themeMode.name
            prefs[ACCENT] = updated.accent.name
            prefs[AUTO_SYNC] = updated.automaticSync
            prefs[VIEW_MODE] = updated.viewMode.name
            prefs[CALENDAR_RANGE] = updated.calendarRange.name
            prefs[WELCOME_DONE] = updated.welcomeDone
        }
    }

    private fun Preferences.toAppearance() =
        BuddyAppearance(
            name = this[NAME].orEmpty(),
            themeMode = enumOrDefault(this[THEME], ThemeMode.SYSTEM),
            accent = enumOrDefault(this[ACCENT], AccentColor.BLUE),
            automaticSync = this[AUTO_SYNC] == true,
            viewMode = enumOrDefault(this[VIEW_MODE], BuddyViewMode.LIST),
            calendarRange = enumOrDefault(this[CALENDAR_RANGE], CalendarRange.MONTH),
            welcomeDone = this[WELCOME_DONE] == true,
        )

    private companion object {
        val NAME = stringPreferencesKey("buddy_name")
        val THEME = stringPreferencesKey("buddy_theme_mode")
        val ACCENT = stringPreferencesKey("buddy_accent")
        val AUTO_SYNC = booleanPreferencesKey("buddy_automatic_sync")
        val VIEW_MODE = stringPreferencesKey("buddy_view_mode")
        val CALENDAR_RANGE = stringPreferencesKey("buddy_calendar_range")
        val WELCOME_DONE = booleanPreferencesKey("buddy_welcome_done")

        inline fun <reified T : Enum<T>> enumOrDefault(value: String?, default: T): T =
            enumValues<T>().firstOrNull { it.name == value } ?: default
    }
}

internal const val BUDDY_APPEARANCE_FILE_NAME = "buddy_appearance.preferences_pb"

internal const val BUDDY_PROFILE_FILE_NAME = "buddy_profile.preferences_pb"

/** Aktywny profil Buddy'ego (środowisko i kontekst), obok preferencji aplikacji. */
fun createBuddyProfileDataStore(): DataStore<Preferences> =
    PreferenceDataStoreFactory.createWithPath(
        produceFile = {
            val main = dataStorePath()
            val dir = main.substringBeforeLast('/', missingDelimiterValue = ".")
            "$dir/$BUDDY_PROFILE_FILE_NAME".toPath()
        }
    )

/** Plik w tym samym katalogu co preferencje aplikacji. */
fun createBuddyAppearanceDataStore(): DataStore<Preferences> =
    PreferenceDataStoreFactory.createWithPath(
        produceFile = {
            val main = dataStorePath()
            val dir = main.substringBeforeLast('/', missingDelimiterValue = ".")
            "$dir/$BUDDY_APPEARANCE_FILE_NAME".toPath()
        }
    )
