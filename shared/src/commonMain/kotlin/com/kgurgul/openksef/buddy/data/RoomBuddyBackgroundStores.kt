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
import com.kgurgul.openksef.buddy.data.db.BuddyNotificationEventEntity
import com.kgurgul.openksef.buddy.data.db.BuddySyncStateEntity
import com.kgurgul.openksef.buddy.domain.BuddyNotificationLog
import com.kgurgul.openksef.buddy.domain.BuddySyncState
import com.kgurgul.openksef.buddy.domain.BuddySyncStateStore
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate

/** Rejestr doręczonych powiadomień profilu w Room. */
class RoomBuddyNotificationLog(
    private val dao: BuddyDao,
    private val cipher: BuddyCipher,
    private val profile: BuddyProfile,
) : BuddyNotificationLog {

    private fun profileKey(): String = cipher.lookupKey(profile.lookupValue)

    override suspend fun delivered(keys: Collection<String>): Set<String> {
        if (keys.isEmpty()) return emptySet()
        val key = profileKey()
        return keys.distinct().chunked(MAX_QUERY_ARGS).flatMapTo(mutableSetOf()) { chunk ->
            dao.deliveredEvents(key, chunk)
        }
    }

    override suspend fun markDelivered(keys: Collection<String>, day: LocalDate) {
        if (keys.isEmpty()) return
        val key = profileKey()
        dao.upsertEvents(
            keys.distinct().map { BuddyNotificationEventEntity(key, it, day.toString()) }
        )
    }

    override suspend fun prune(before: LocalDate) {
        dao.pruneEvents(profileKey(), before.toString())
    }

    override suspend fun clear() {
        dao.deleteEventsOfProfile(profileKey())
    }

    private companion object {
        const val MAX_QUERY_ARGS = 500
    }
}

/** Stan odświeżania profilu w Room. */
@OptIn(ExperimentalCoroutinesApi::class)
class RoomBuddySyncStateStore(
    private val dao: BuddyDao,
    private val cipher: BuddyCipher,
    private val profile: BuddyProfile,
    scope: CoroutineScope,
) : BuddySyncStateStore {

    private val writeLock = Mutex()

    private fun profileKey(): String = cipher.lookupKey(profile.lookupValue)

    override val state: StateFlow<BuddySyncState> = flow {
        emit(profileKey())
    }
        .flatMapLatest { key -> dao.observeSyncState(key) }
        .map { it.toDomain() }
        .catch { emit(BuddySyncState()) }
        .stateIn(scope, SharingStarted.Eagerly, BuddySyncState())

    override suspend fun current(): BuddySyncState = dao.syncState(profileKey()).toDomain()

    override suspend fun update(transform: (BuddySyncState) -> BuddySyncState) {
        writeLock.withLock {
            val key = profileKey()
            val updated = transform(dao.syncState(key).toDomain())
            dao.upsertSyncState(
                BuddySyncStateEntity(
                    profileId = key,
                    lastAttemptAt = updated.lastAttemptAt?.toEpochMilliseconds(),
                    lastSuccessAt = updated.lastSuccessAt?.toEpochMilliseconds(),
                    lastFailureAt = updated.lastFailureAt?.toEpochMilliseconds(),
                    firstImportDone = updated.firstImportDone,
                )
            )
        }
    }

    override suspend fun clear() {
        writeLock.withLock { dao.deleteSyncStateOfProfile(profileKey()) }
    }

    private fun BuddySyncStateEntity?.toDomain(): BuddySyncState =
        if (this == null) BuddySyncState()
        else
            BuddySyncState(
                lastAttemptAt = lastAttemptAt?.let(Instant::fromEpochMilliseconds),
                lastSuccessAt = lastSuccessAt?.let(Instant::fromEpochMilliseconds),
                lastFailureAt = lastFailureAt?.let(Instant::fromEpochMilliseconds),
                firstImportDone = firstImportDone,
            )
}
