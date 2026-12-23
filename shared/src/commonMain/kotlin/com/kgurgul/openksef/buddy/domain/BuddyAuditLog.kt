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

package com.kgurgul.openksef.buddy.domain

import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Zdarzenie dziennika. Dziennik pomaga zrozumieć, co działo się z synchronizacją, i nie zawiera
 * danych faktur: tylko rodzaj zdarzenia, liczbę i kod HTTP. Treści odpowiedzi KSeF nie zapisujemy,
 * bo mogą zawierać numery dokumentów lub NIP.
 */
enum class AuditEvent {
    SYNC_STARTED,
    SESSION_OPENED,
    METADATA_PAGE,
    WINDOW_RESTARTED,
    CURSOR_ADVANCED,
    DOCUMENTS_LOADED,
    DOCUMENTS_DEFERRED,
    DOCUMENT_UNREADABLE,
    DOCUMENT_FAILED,
    SYNC_FINISHED,
    SYNC_INCOMPLETE,
    RATE_LIMITED,
    NETWORK_ERROR,
    SERVER_ERROR,
    AUTH_REQUIRED,
    FORBIDDEN,
    NO_PROGRESS,
    PROFILE_CHANGED,
    BACKGROUND_SKIPPED,
    HISTORY_REQUESTED,
    DATA_DELETED,
    LOGGED_OUT,
    ERROR,
}

/**
 * @property count liczba (np. faktur na stronie, pobranych dokumentów, sekund przerwy)
 * @property code kod HTTP, gdy dotyczy
 */
data class AuditEntry(
    val at: Instant,
    val event: AuditEvent,
    val count: Int? = null,
    val code: Int? = null,
)

interface BuddyAuditLog {
    /** Wpisy aktywnego profilu, od najnowszych. */
    val entries: Flow<List<AuditEntry>>

    suspend fun record(entry: AuditEntry)

    suspend fun clear()

    companion object {
        /** Dziennik trzyma tyle ostatnich wpisów na profil. */
        const val MAX_ENTRIES = 300
    }
}

/** Zapis do dziennika nie może przerwać synchronizacji. */
suspend fun BuddyAuditLog.recordQuietly(entry: AuditEntry) {
    try {
        record(entry)
    } catch (e: kotlin.coroutines.cancellation.CancellationException) {
        throw e
    } catch (_: Exception) {
        // Dziennik jest pomocniczy.
    }
}

class InMemoryBuddyAuditLog : BuddyAuditLog {
    private val state = MutableStateFlow<List<AuditEntry>>(emptyList())
    override val entries: Flow<List<AuditEntry>> = state

    val all: List<AuditEntry>
        get() = state.value

    override suspend fun record(entry: AuditEntry) {
        state.update { (listOf(entry) + it).take(BuddyAuditLog.MAX_ENTRIES) }
    }

    override suspend fun clear() {
        state.value = emptyList()
    }
}
