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
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.kgurgul.openksef.buddy.domain.AccentColor
import com.kgurgul.openksef.buddy.domain.BuddyAppearance
import com.kgurgul.openksef.buddy.domain.BuddyAppearanceStore
import com.kgurgul.openksef.buddy.domain.ThemeMode
import com.kgurgul.openksef.data.local.dataStorePath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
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
                BuddyAppearance(
                    name = prefs[NAME].orEmpty(),
                    themeMode = enumOrDefault(prefs[THEME], ThemeMode.SYSTEM),
                    accent = enumOrDefault(prefs[ACCENT], AccentColor.BLUE),
                )
            }
            // Uszkodzony plik nie blokuje aplikacji: zostaje wygląd domyślny.
            .catch { emit(BuddyAppearance()) }
            .stateIn(scope, SharingStarted.Eagerly, BuddyAppearance())

    override suspend fun update(transform: (BuddyAppearance) -> BuddyAppearance) {
        dataStore.edit { prefs ->
            val current =
                BuddyAppearance(
                    name = prefs[NAME].orEmpty(),
                    themeMode = enumOrDefault(prefs[THEME], ThemeMode.SYSTEM),
                    accent = enumOrDefault(prefs[ACCENT], AccentColor.BLUE),
                )
            val updated = transform(current)
            val name = BuddyAppearance.cleanName(updated.name).trim()
            if (name.isEmpty()) prefs.remove(NAME) else prefs[NAME] = name
            prefs[THEME] = updated.themeMode.name
            prefs[ACCENT] = updated.accent.name
        }
    }

    private companion object {
        val NAME = stringPreferencesKey("buddy_name")
        val THEME = stringPreferencesKey("buddy_theme_mode")
        val ACCENT = stringPreferencesKey("buddy_accent")

        inline fun <reified T : Enum<T>> enumOrDefault(value: String?, default: T): T =
            enumValues<T>().firstOrNull { it.name == value } ?: default
    }
}

internal const val BUDDY_APPEARANCE_FILE_NAME = "buddy_appearance.preferences_pb"

/** Plik w tym samym katalogu co preferencje aplikacji. */
fun createBuddyAppearanceDataStore(): DataStore<Preferences> =
    PreferenceDataStoreFactory.createWithPath(
        produceFile = {
            val main = dataStorePath()
            val dir = main.substringBeforeLast('/', missingDelimiterValue = ".")
            "$dir/$BUDDY_APPEARANCE_FILE_NAME".toPath()
        }
    )
