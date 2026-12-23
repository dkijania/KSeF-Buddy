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

import com.kgurgul.openksef.buddy.data.db.BuddyAuditEntity
import com.kgurgul.openksef.buddy.data.db.BuddyDao
import com.kgurgul.openksef.buddy.data.db.BuddyJson
import com.kgurgul.openksef.buddy.data.db.BuddyNotificationEventEntity
import com.kgurgul.openksef.buddy.data.db.BuddySyncStateEntity
import com.kgurgul.openksef.buddy.data.db.SyncDetailsPayload
import com.kgurgul.openksef.buddy.domain.AuditEntry
import com.kgurgul.openksef.buddy.domain.AuditEvent
import com.kgurgul.openksef.buddy.domain.BuddyAuditLog
import com.kgurgul.openksef.buddy.domain.BuddyNotificationLog
import com.kgurgul.openksef.buddy.domain.BuddySyncState
import com.kgurgul.openksef.buddy.domain.BuddySyncStateStore
import com.kgurgul.openksef.buddy.domain.SyncProblem
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate

/** Rejestr doręczonych powiadomień profilu w Room. */
class RoomBuddyNotificationLog(
    private val dao: BuddyDao,
    private val cipher: BuddyCipher,
    private val profiles: BuddyProfileProvider,
) : BuddyNotificationLog {

    constructor(
        dao: BuddyDao,
        cipher: BuddyCipher,
        profile: BuddyProfile,
    ) : this(dao, cipher, InMemoryBuddyProfileProvider(profile))

    private val profileKeys = BuddyProfileKeys(cipher, profiles)

    override suspend fun delivered(keys: Collection<String>): Set<String> {
        if (keys.isEmpty()) return emptySet()
        val key = profileKeys.currentOrNull() ?: return emptySet()
        return keys.distinct().chunked(MAX_QUERY_ARGS).flatMapTo(mutableSetOf()) { chunk ->
            dao.deliveredEvents(key, chunk)
        }
    }

    override suspend fun markDelivered(keys: Collection<String>, day: LocalDate) {
        if (keys.isEmpty()) return
        val key = profileKeys.currentOrNull() ?: return
        dao.upsertEvents(
            keys.distinct().map { BuddyNotificationEventEntity(key, it, day.toString()) }
        )
    }

    override suspend fun prune(before: LocalDate) {
        val key = profileKeys.currentOrNull() ?: return
        dao.pruneEvents(key, before.toString())
    }

    override suspend fun clear() {
        val key = profileKeys.currentOrNull() ?: return
        dao.deleteEventsOfProfile(key)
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
    private val profiles: BuddyProfileProvider,
    scope: CoroutineScope,
) : BuddySyncStateStore {

    constructor(
        dao: BuddyDao,
        cipher: BuddyCipher,
        profile: BuddyProfile,
        scope: CoroutineScope,
    ) : this(dao, cipher, InMemoryBuddyProfileProvider(profile), scope)

    private val writeLock = Mutex()

    private val profileKeys = BuddyProfileKeys(cipher, profiles)

    override val state: StateFlow<BuddySyncState> =
        profileKeys.keys
            .flatMapLatest { key -> if (key == null) flowOf(null) else dao.observeSyncState(key) }
            .map { it.toDomain() }
            .catch { emit(BuddySyncState()) }
            .stateIn(scope, SharingStarted.Eagerly, BuddySyncState())

    override suspend fun current(): BuddySyncState =
        profileKeys.currentOrNull()?.let { dao.syncState(it) }.toDomain()

    override suspend fun update(transform: (BuddySyncState) -> BuddySyncState) {
        writeLock.withLock {
            // Bez aktywnego profilu nie ma czyjego stanu zapisać (np. wylogowanie w trakcie).
            val key = profileKeys.currentOrNull() ?: return
            val updated = transform(dao.syncState(key).toDomain())
            dao.upsertSyncState(
                BuddySyncStateEntity(
                    profileId = key,
                    lastAttemptAt = updated.lastAttemptAt?.toEpochMilliseconds(),
                    lastSuccessAt = updated.lastSuccessAt?.toEpochMilliseconds(),
                    lastFailureAt = updated.lastFailureAt?.toEpochMilliseconds(),
                    firstImportDone = updated.firstImportDone,
                    details =
                        BuddyJson.encodeToString(
                            SyncDetailsPayload.serializer(),
                            SyncDetailsPayload(
                                cursor = updated.cursor,
                                historyFrom = updated.historyFrom,
                                historyRequestedFrom = updated.historyRequestedFrom,
                                initialReviewPending = updated.initialReviewPending,
                                problem = updated.problem?.name,
                                documentFetches =
                                    updated.documentFetches.map { it.toEpochMilliseconds() },
                            ),
                        ),
                )
            )
        }
    }

    override suspend fun clear() {
        writeLock.withLock {
            val key = profileKeys.currentOrNull() ?: return
            dao.deleteSyncStateOfProfile(key)
        }
    }

    private fun BuddySyncStateEntity?.toDomain(): BuddySyncState {
        if (this == null) return BuddySyncState()
        // Uszkodzone szczegóły dają pusty kursor: następny przebieg zacznie od historii, a
        // deduplikacja po numerze KSeF nie doda faktur drugi raz.
        val extra = runCatching {
            BuddyJson.decodeFromString(SyncDetailsPayload.serializer(), details)
        }
            .getOrDefault(SyncDetailsPayload())
        return BuddySyncState(
            lastAttemptAt = lastAttemptAt?.let(Instant::fromEpochMilliseconds),
            lastSuccessAt = lastSuccessAt?.let(Instant::fromEpochMilliseconds),
            lastFailureAt = lastFailureAt?.let(Instant::fromEpochMilliseconds),
            firstImportDone = firstImportDone,
            cursor = extra.cursor,
            historyFrom = extra.historyFrom,
            historyRequestedFrom = extra.historyRequestedFrom,
            initialReviewPending = extra.initialReviewPending,
            problem = SyncProblem.entries.firstOrNull { it.name == extra.problem },
            documentFetches = extra.documentFetches.map(Instant::fromEpochMilliseconds),
        )
    }
}

/** Dziennik zdarzeń profilu w Room; trzyma [BuddyAuditLog.MAX_ENTRIES] ostatnich wpisów. */
@OptIn(ExperimentalCoroutinesApi::class)
class RoomBuddyAuditLog(
    private val dao: BuddyDao,
    private val cipher: BuddyCipher,
    private val profiles: BuddyProfileProvider,
) : BuddyAuditLog {

    private val profileKeys = BuddyProfileKeys(cipher, profiles)

    override val entries: Flow<List<AuditEntry>> =
        profileKeys.keys.flatMapLatest { key ->
            if (key == null) flowOf(emptyList())
            else
                dao.observeAudit(key, BuddyAuditLog.MAX_ENTRIES).map { rows ->
                    rows.mapNotNull { row ->
                        val event =
                            AuditEvent.entries.firstOrNull { it.name == row.event }
                                ?: return@mapNotNull null
                        AuditEntry(
                            Instant.fromEpochMilliseconds(row.at),
                            event,
                            row.count,
                            row.code,
                        )
                    }
                }
        }

    override suspend fun record(entry: AuditEntry) {
        // Zdarzenia bez profilu nie mają właściciela: pomijamy je zamiast przerywać pracę.
        val key = profileKeys.currentOrNull() ?: return
        dao.insertAudit(
            BuddyAuditEntity(
                profileId = key,
                at = entry.at.toEpochMilliseconds(),
                event = entry.event.name,
                count = entry.count,
                code = entry.code,
            )
        )
        dao.pruneAudit(key, BuddyAuditLog.MAX_ENTRIES)
    }

    override suspend fun clear() {
        val key = profileKeys.currentOrNull() ?: return
        dao.deleteAuditOfProfile(key)
    }
}
