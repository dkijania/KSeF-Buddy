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

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.kgurgul.openksef.buddy.domain.AccentColor
import com.kgurgul.openksef.buddy.domain.BuddyAppearance
import com.kgurgul.openksef.buddy.domain.BuddyViewMode
import com.kgurgul.openksef.buddy.domain.CalendarRange
import com.kgurgul.openksef.buddy.domain.ThemeMode
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.Path.Companion.toOkioPath

class DataStoreBuddyAppearanceStoreTest {

    private val dir = createTempDirectory()
    private val scopes = mutableListOf<CoroutineScope>()

    private fun createTempDirectory(): File =
        kotlin.io.path.createTempDirectory("buddy-appearance").toFile()

    @AfterTest
    fun tearDown() {
        scopes.forEach { it.cancel() }
        dir.deleteRecursively()
    }

    private fun dataStore(scope: CoroutineScope) =
        PreferenceDataStoreFactory.createWithPath(scope = scope) {
            File(dir, BUDDY_APPEARANCE_FILE_NAME).toOkioPath()
        }

    private fun newScope() = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it }

    @Test
    fun savedAppearance_survivesNewStoreInstance() = runBlocking {
        val firstScope = newScope()
        val first = DataStoreBuddyAppearanceStore(dataStore(firstScope), firstScope)
        first.update {
            it.copy(
                name = "  Ola\n",
                themeMode = ThemeMode.DARK,
                accent = AccentColor.PINK,
                viewMode = BuddyViewMode.CALENDAR,
                calendarRange = CalendarRange.WEEK,
                welcomeDone = true,
            )
        }
        val expected =
            BuddyAppearance(
                name = "Ola",
                themeMode = ThemeMode.DARK,
                accent = AccentColor.PINK,
                viewMode = BuddyViewMode.CALENDAR,
                calendarRange = CalendarRange.WEEK,
                welcomeDone = true,
            )
        assertEquals(expected, first.appearance.first { it == expected })
        // DataStore pozwala na jedną instancję na plik: najpierw zamykamy pierwszą.
        firstScope.coroutineContext.job.cancelAndJoin()

        val secondScope = newScope()
        val second = DataStoreBuddyAppearanceStore(dataStore(secondScope), secondScope)
        assertEquals(expected, withTimeout(10_000) { second.appearance.first { it == expected } })
        // Odczyt do decyzji o ekranie powitalnym czyta plik, nie wartość domyślną.
        assertEquals(expected, second.current())

        second.reset()
        assertEquals(BuddyAppearance(), second.appearance.first { it == BuddyAppearance() })
    }

    @Test
    fun unknownStoredValues_fallBackToDefaults() = runBlocking {
        val scope = newScope()
        val dataStore = dataStore(scope)
        dataStore.edit {
            it[stringPreferencesKey("buddy_theme_mode")] = "NEON"
            it[stringPreferencesKey("buddy_accent")] = "GOLD"
            it[stringPreferencesKey("buddy_name")] = "Ola"
        }
        val store = DataStoreBuddyAppearanceStore(dataStore, scope)

        val appearance = store.appearance.first { it.name == "Ola" }

        assertEquals(ThemeMode.SYSTEM, appearance.themeMode)
        assertEquals(AccentColor.BLUE, appearance.accent)
        assertEquals(BuddyViewMode.LIST, appearance.viewMode)
        assertEquals(false, store.current().welcomeDone)
    }
}
