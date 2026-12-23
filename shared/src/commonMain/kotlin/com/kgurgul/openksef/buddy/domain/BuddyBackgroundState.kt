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

import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.datetime.LocalDate

/**
 * Rejestr wysłanych powiadomień. Klucz zdarzenia zawiera tylko losowy identyfikator techniczny
 * faktury i dzień albo godzinę, bez danych dokumentu.
 */
interface BuddyNotificationLog {
    /** Które z [keys] zostały już doręczone. */
    suspend fun delivered(keys: Collection<String>): Set<String>

    suspend fun markDelivered(keys: Collection<String>, day: LocalDate)

    /** Usuwa wpisy starsze niż [before]; nie są już potrzebne do deduplikacji. */
    suspend fun prune(before: LocalDate)

    suspend fun clear()
}

class InMemoryBuddyNotificationLog : BuddyNotificationLog {
    private val entries = MutableStateFlow<Map<String, LocalDate>>(emptyMap())

    val keys: Set<String>
        get() = entries.value.keys

    override suspend fun delivered(keys: Collection<String>): Set<String> =
        keys.filterTo(mutableSetOf()) { it in entries.value }

    override suspend fun markDelivered(keys: Collection<String>, day: LocalDate) {
        entries.update { current -> current + keys.associateWith { day } }
    }

    override suspend fun prune(before: LocalDate) {
        entries.update { current -> current.filterValues { it >= before } }
    }

    override suspend fun clear() {
        entries.value = emptyMap()
    }
}

/**
 * Stan odświeżania danych.
 *
 * @property firstImportDone pierwszy import się udał; później nowe dokumenty dają powiadomienie
 */
data class BuddySyncState(
    val lastAttemptAt: Instant? = null,
    val lastSuccessAt: Instant? = null,
    val lastFailureAt: Instant? = null,
    val firstImportDone: Boolean = false,
    /**
     * Granica kompletności (HWM) potwierdzona przez KSeF, w pełnej precyzji z odpowiedzi. Nigdy nie
     * pochodzi z zegara telefonu.
     */
    val cursor: String? = null,
    /** Początek pobranej historii (data trwałego zapisu w KSeF). */
    val historyFrom: String? = null,
    /** Prośba o starszą historię: pobierz okno od tej chwili do [historyFrom], bez alarmów. */
    val historyRequestedFrom: String? = null,
    /** Po pierwszym imporcie przypomnienia czekają, aż użytkowniczka przejrzy listę. */
    val initialReviewPending: Boolean = false,
    /** Ostatni problem synchronizacji; null po udanym przebiegu bez problemów. */
    val problem: SyncProblem? = null,
    /**
     * Chwile pobrań treści faktur z ostatniej godziny. KSeF liczy limit w oknie ruchomym 60 minut,
     * więc pamiętamy je między przebiegami i nie przekraczamy limitu (429 wydłuża blokadę).
     */
    val documentFetches: List<Instant> = emptyList(),
)

/**
 * Pobrania treści faktur na godzinę. KSeF na produkcji pozwala na 64 (GET
 * /invoices/ksef/{ksefNumber}: 8/s, 16/min, 64/h); zostawiamy zapas na ponowienia.
 */
const val KSEF_DOCUMENTS_PER_HOUR = 60

/** Okno, w którym KSeF liczy godzinny limit pobrań. */
val DOCUMENT_FETCH_WINDOW: Duration = 1.hours

/** Pobrania treści faktur w ostatniej godzinie. */
fun BuddySyncState.recentDocumentFetches(now: Instant): List<Instant> = documentFetches.filter {
    it > now - DOCUMENT_FETCH_WINDOW
}

/**
 * Kiedy zwolni się miejsce na kolejne pobranie przy limicie [perHour] na godzinę; null, gdy można
 * pobierać od razu.
 */
fun BuddySyncState.nextDocumentSlotAt(now: Instant, perHour: Int): Instant? {
    val recent = recentDocumentFetches(now).sorted()
    if (recent.size < perHour) return null
    return recent[recent.size - perHour] + DOCUMENT_FETCH_WINDOW
}

/** Problem synchronizacji widoczny na liście i w „O aplikacji”. Bez treści odpowiedzi KSeF. */
enum class SyncProblem {
    /** Trzeba zalogować się ponownie (brak zapamiętanego tokenu, wygasły lub cofnięty token). */
    NEEDS_RECONNECT,
    /** Token nie ma uprawnienia do odczytu faktur. */
    FORBIDDEN,
    /** KSeF poprosił o przerwę (429); dokończymy przy następnej synchronizacji. */
    RATE_LIMITED,
    /** Brak internetu albo przerwane połączenie. */
    NETWORK,
    /** Błąd po stronie KSeF (5xx). */
    SERVER,
    /** KSeF nie potwierdził granicy kompletności; kursor został na miejscu. */
    INCOMPLETE,
    /** Kolejne zapytania nie przesuwały się dalej; kursor został na miejscu. */
    NO_PROGRESS,
    /** Nie udało się pobrać lub odczytać części dokumentów. */
    DOCUMENTS_FAILED,
}

interface BuddySyncStateStore {
    val state: StateFlow<BuddySyncState>

    suspend fun current(): BuddySyncState = state.value

    suspend fun update(transform: (BuddySyncState) -> BuddySyncState)

    suspend fun clear()
}

class InMemoryBuddySyncStateStore(initial: BuddySyncState = BuddySyncState()) :
    BuddySyncStateStore {
    private val _state = MutableStateFlow(initial)
    override val state: StateFlow<BuddySyncState> = _state

    override suspend fun update(transform: (BuddySyncState) -> BuddySyncState) {
        _state.update(transform)
    }

    override suspend fun clear() {
        _state.value = BuddySyncState()
    }
}

/**
 * Planowanie pracy w tle. Android używa WorkManager: system może opóźnić zadanie (oszczędzanie
 * baterii, Doze), więc nie obiecujemy doręczenia o konkretnej minucie.
 */
interface BuddyBackgroundScheduler {
    /** Rejestruje idempotentnie okresowe zadania: synchronizację i sprawdzanie przypomnień. */
    fun ensurePeriodicWork()

    /** Planuje jednorazowe sprawdzenie przypomnień za [delay]; zastępuje poprzednie. */
    fun scheduleReminderCheck(delay: Duration)

    /** Usuwa zaplanowane jednorazowe sprawdzenie (nic nie czeka). */
    fun cancelReminderCheck()

    /** Zatrzymuje całą pracę w tle Buddy'ego. */
    fun cancelAll()
}

object NoOpBuddyBackgroundScheduler : BuddyBackgroundScheduler {
    override fun ensurePeriodicWork() = Unit

    override fun scheduleReminderCheck(delay: Duration) = Unit

    override fun cancelReminderCheck() = Unit

    override fun cancelAll() = Unit
}

expect fun defaultBuddyBackgroundScheduler(): BuddyBackgroundScheduler
