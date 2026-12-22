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
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Aktywny profil zapisany w pliku preferencji Buddy'ego: środowisko i kontekst (NIP własnej firmy,
 * ten sam, który logowanie zapisuje przy „Zapamiętaj”). Bez tokenu i bez danych faktur.
 */
class DataStoreBuddyProfileProvider(
    private val dataStore: DataStore<Preferences>,
    scope: CoroutineScope,
) : BuddyProfileProvider {

    /** null: jeszcze nie wczytano; Loaded(null): brak aktywnego profilu. */
    private class Loaded(val profile: BuddyProfile?)

    private val state = MutableStateFlow<Loaded?>(null)
    private var gen = 0L

    init {
        scope.launch {
            dataStore.data
                .map { prefs -> prefs.toProfile() }
                .catch { emit(null) }
                .collect { profile -> state.value = Loaded(profile) }
        }
    }

    override val profiles: Flow<BuddyProfile?> =
        state.filterNotNull().map { it.profile }.distinctUntilChanged()

    override val currentOrNull: BuddyProfile?
        get() = state.value?.profile

    override val generation: Long
        get() = gen

    override suspend fun current(): BuddyProfile? = state.filterNotNull().first().profile

    override suspend fun activate(profile: BuddyProfile) {
        if (current() != profile) gen++
        state.value = Loaded(profile)
        dataStore.edit { prefs ->
            prefs[ENVIRONMENT] = profile.environment.name
            prefs[CONTEXT] = profile.context
        }
    }

    override suspend fun deactivate() {
        gen++
        state.value = Loaded(null)
        dataStore.edit { prefs ->
            prefs.remove(ENVIRONMENT)
            prefs.remove(CONTEXT)
        }
    }

    override fun invalidate() {
        gen++
    }

    private fun Preferences.toProfile(): BuddyProfile? {
        val environment =
            BuddyEnvironment.entries.firstOrNull { it.name == this[ENVIRONMENT] } ?: return null
        val context = this[CONTEXT] ?: return null
        return BuddyProfile(environment, context)
    }

    private companion object {
        val ENVIRONMENT = stringPreferencesKey("buddy_profile_environment")
        val CONTEXT = stringPreferencesKey("buddy_profile_context")
    }
}
