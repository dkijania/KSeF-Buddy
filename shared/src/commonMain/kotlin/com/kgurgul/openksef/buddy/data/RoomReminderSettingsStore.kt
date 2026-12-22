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

import com.kgurgul.openksef.buddy.data.db.BuddyDao
import com.kgurgul.openksef.buddy.data.db.BuddyJson
import com.kgurgul.openksef.buddy.data.db.BuddyReminderSettingsEntity
import com.kgurgul.openksef.buddy.data.db.SettingsPayload
import com.kgurgul.openksef.buddy.data.db.toDomain
import com.kgurgul.openksef.buddy.data.db.toPayload
import com.kgurgul.openksef.buddy.domain.ReminderSettings
import com.kgurgul.openksef.buddy.domain.ReminderSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Ustawienia przypomnień profilu w Room. Nie zawierają danych faktur, więc są zapisane jako jawny
 * JSON; wiersz jest jednak przypisany do kluczowanego skrótu profilu, nie do jego kontekstu.
 *
 * Uszkodzony wpis daje wartości domyślne (przypomnienia dalej działają); nadpisuje go dopiero
 * zmiana ustawień przez użytkownika.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RoomReminderSettingsStore(
    private val dao: BuddyDao,
    private val cipher: BuddyCipher,
    private val profiles: BuddyProfileProvider,
    scope: CoroutineScope,
) : ReminderSettingsStore {

    constructor(
        dao: BuddyDao,
        cipher: BuddyCipher,
        profile: BuddyProfile,
        scope: CoroutineScope,
    ) : this(dao, cipher, InMemoryBuddyProfileProvider(profile), scope)

    private val writeLock = Mutex()

    private val profileKeys = BuddyProfileKeys(cipher, profiles)

    private suspend fun profileKey(): String = profileKeys.current()

    override val settings: StateFlow<ReminderSettings> =
        profileKeys.keys
            .flatMapLatest { key -> if (key == null) flowOf(null) else dao.observeSettings(key) }
            .map { it.toSettings() }
            .catch { emit(ReminderSettings()) }
            .stateIn(scope, SharingStarted.Eagerly, ReminderSettings())

    override suspend fun current(): ReminderSettings = dao.settings(profileKey()).toSettings()

    override suspend fun update(transform: (ReminderSettings) -> ReminderSettings) {
        writeLock.withLock {
            val key = profileKey()
            val updated = transform(dao.settings(key).toSettings())
            dao.upsertSettings(
                BuddyReminderSettingsEntity(
                    profileId = key,
                    json =
                        BuddyJson.encodeToString(SettingsPayload.serializer(), updated.toPayload()),
                )
            )
        }
    }

    private fun BuddyReminderSettingsEntity?.toSettings(): ReminderSettings =
        if (this == null) ReminderSettings()
        else
            runCatching {
                    BuddyJson.decodeFromString(SettingsPayload.serializer(), json).toDomain()
                }
                .getOrDefault(ReminderSettings())
}
