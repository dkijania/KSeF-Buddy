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

import com.kgurgul.openksef.buddy.domain.BuddyInvoice
import com.kgurgul.openksef.buddy.domain.LocalDecision
import com.kgurgul.openksef.buddy.domain.StoredInvoice
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

/**
 * @property added faktury, których numeru KSeF wcześniej nie było
 * @property alreadyKnown faktury pominięte jako duplikaty (ten sam numer KSeF)
 * @property alertable nowe faktury, o których wolno powiadomić; bez pierwszego importu i historii
 * @property complete przebieg doszedł do granicy kompletności (pierwszy import uznajemy za gotowy)
 */
data class ImportResult(
    val added: List<StoredInvoice>,
    val alreadyKnown: Int,
    val alertable: List<StoredInvoice> = added,
    val complete: Boolean = true,
)

/**
 * Lokalny magazyn faktur i decyzji. Faktury i decyzje są zapisane osobno: import aktualizuje tylko
 * dane dokumentu i nigdy nie zmienia oznaczenia zapłaty ani przypomnień.
 */
interface BuddyInvoiceStore {
    val invoices: Flow<List<StoredInvoice>>
    val decisions: Flow<Map<String, LocalDecision>>

    /** Dodaje nowe faktury i aktualizuje dane znanych; deduplikacja po numerze KSeF. */
    suspend fun upsert(invoices: List<BuddyInvoice>): ImportResult

    suspend fun markPaid(localId: String, at: Instant)

    suspend fun clearPaidMark(localId: String)

    /** Dodaje własne przypomnienie; to samo [at] drugi raz nic nie zmienia. */
    suspend fun addCustomReminder(localId: String, at: LocalDateTime)

    suspend fun removeCustomReminder(localId: String, at: LocalDateTime)

    /** Włącza albo wyłącza automatyczne przypomnienia tylko dla tej faktury. */
    suspend fun setAutoRemindersOff(localId: String, off: Boolean)

    /** Ręczny termin przypomnień dla dokumentu bez jednoznacznego terminu; null usuwa. */
    suspend fun setManualDueDate(localId: String, date: LocalDate?)

    /** Ignoruje fakturę od [at]; null przywraca. */
    suspend fun setIgnored(localId: String, at: Instant?)

    /** Notatka do faktury (szyfrowana jak pozostałe decyzje); pusty tekst usuwa. */
    suspend fun setNote(localId: String, note: String)

    /**
     * Usuwa faktury, decyzje i ustawienia profilu. Gdy klucz jest niedostępny, a więc danych i tak
     * nie da się odczytać, usuwa wszystkie dane Buddy'ego i tworzy nowe klucze.
     */
    suspend fun deleteProfileData()
}

/**
 * Magazyn w pamięci procesu. W etapie 1 wystarcza dla demo; po zabiciu procesu dane znikają. Etap 3
 * zastąpi go zaszyfrowanym Room za tym samym interfejsem.
 */
@OptIn(ExperimentalUuidApi::class)
class InMemoryBuddyInvoiceStore(private val newId: () -> String = { Uuid.random().toString() }) :
    BuddyInvoiceStore {

    private val _invoices = MutableStateFlow<List<StoredInvoice>>(emptyList())
    private val _decisions = MutableStateFlow<Map<String, LocalDecision>>(emptyMap())

    override val invoices: StateFlow<List<StoredInvoice>> = _invoices
    override val decisions: StateFlow<Map<String, LocalDecision>> = _decisions

    override suspend fun upsert(invoices: List<BuddyInvoice>): ImportResult {
        val added = mutableListOf<StoredInvoice>()
        var alreadyKnown = 0
        _invoices.update { current ->
            val byKsef = current.associateByTo(LinkedHashMap()) { it.invoice.ksefNumber }
            added.clear()
            alreadyKnown = 0
            invoices
                .distinctBy { it.ksefNumber }
                .forEach { invoice ->
                    val existing = byKsef[invoice.ksefNumber]
                    if (existing == null) {
                        val stored = StoredInvoice(localId = newId(), invoice = invoice)
                        byKsef[invoice.ksefNumber] = stored
                        added += stored
                    } else {
                        byKsef[invoice.ksefNumber] = existing.copy(invoice = invoice)
                        alreadyKnown++
                    }
                }
            byKsef.values.toList()
        }
        return ImportResult(added = added.toList(), alreadyKnown = alreadyKnown)
    }

    override suspend fun markPaid(localId: String, at: Instant) {
        updateDecision(localId) { it.copy(markedPaidAt = at) }
    }

    override suspend fun clearPaidMark(localId: String) {
        updateDecision(localId) { it.copy(markedPaidAt = null) }
    }

    override suspend fun addCustomReminder(localId: String, at: LocalDateTime) {
        updateDecision(localId) {
            it.copy(customReminders = (it.customReminders + at).distinct().sorted())
        }
    }

    override suspend fun removeCustomReminder(localId: String, at: LocalDateTime) {
        updateDecision(localId) { it.copy(customReminders = it.customReminders - at) }
    }

    override suspend fun setAutoRemindersOff(localId: String, off: Boolean) {
        updateDecision(localId) { it.copy(autoRemindersOff = off) }
    }

    override suspend fun setManualDueDate(localId: String, date: LocalDate?) {
        updateDecision(localId) { it.copy(manualDueDate = date) }
    }

    override suspend fun setIgnored(localId: String, at: Instant?) {
        updateDecision(localId) { it.copy(ignoredAt = at) }
    }

    override suspend fun setNote(localId: String, note: String) {
        updateDecision(localId) { it.copy(note = note) }
    }

    override suspend fun deleteProfileData() {
        _invoices.value = emptyList()
        _decisions.value = emptyMap()
    }

    private fun updateDecision(localId: String, change: (LocalDecision) -> LocalDecision) {
        require(_invoices.value.any { it.localId == localId }) { "Unknown invoice" }
        _decisions.update { decisions ->
            val updated = change(decisions[localId] ?: LocalDecision())
            if (updated == LocalDecision()) decisions - localId
            else decisions + (localId to updated)
        }
    }
}
