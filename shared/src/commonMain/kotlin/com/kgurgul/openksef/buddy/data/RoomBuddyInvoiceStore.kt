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
import com.kgurgul.openksef.buddy.data.db.BuddyDecisionEntity
import com.kgurgul.openksef.buddy.data.db.BuddyInvoiceEntity
import com.kgurgul.openksef.buddy.data.db.BuddyJson
import com.kgurgul.openksef.buddy.data.db.DecisionPayload
import com.kgurgul.openksef.buddy.data.db.InvoicePayload
import com.kgurgul.openksef.buddy.data.db.decodeOrUnavailable
import com.kgurgul.openksef.buddy.data.db.toDomain
import com.kgurgul.openksef.buddy.data.db.toPayload
import com.kgurgul.openksef.buddy.domain.BuddyInvoice
import com.kgurgul.openksef.buddy.domain.LocalDecision
import com.kgurgul.openksef.buddy.domain.StoredInvoice
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

/**
 * Trwały magazyn faktur w Room. Każdy rekord to zaszyfrowany ładunek (Tink AEAD) związany danymi
 * powiązanymi z profilem i id rekordu, więc rekordu nie da się podstawić w innym profilu. Jawne są
 * tylko losowe id, skrót profilu i kluczowany skrót numeru KSeF do deduplikacji.
 *
 * Gdy klucz jest niedostępny, przepływy i operacje zgłaszają [BuddyStorageUnavailableException];
 * magazyn niczego wtedy nie kasuje.
 */
@OptIn(ExperimentalUuidApi::class, ExperimentalCoroutinesApi::class)
class RoomBuddyInvoiceStore(
    private val dao: BuddyDao,
    private val cipher: BuddyCipher,
    private val profiles: BuddyProfileProvider,
    private val newId: () -> String = { Uuid.random().toString() },
) : BuddyInvoiceStore {

    /** Magazyn stale związany z jednym profilem (testy, migracje). */
    constructor(
        dao: BuddyDao,
        cipher: BuddyCipher,
        profile: BuddyProfile,
        newId: () -> String = { Uuid.random().toString() },
    ) : this(dao, cipher, InMemoryBuddyProfileProvider(profile), newId)

    private val writeLock = Mutex()

    private val profileKeys = BuddyProfileKeys(cipher, profiles)

    private suspend fun profileKey(): String = profileKeys.current()

    override val invoices: Flow<List<StoredInvoice>> =
        profileKeys.keys.flatMapLatest { key ->
            if (key == null) flowOf(emptyList())
            else dao.observeInvoices(key).map { rows -> rows.map { it.decrypt(key) } }
        }

    override val decisions: Flow<Map<String, LocalDecision>> =
        profileKeys.keys.flatMapLatest { key ->
            if (key == null) flowOf(emptyMap())
            else
                dao.observeDecisions(key).map { rows ->
                    rows.associate { it.invoiceId to it.decrypt(key) }
                }
        }

    override suspend fun upsert(invoices: List<BuddyInvoice>): ImportResult = writeLock.withLock {
        val key = profileKey()
        val existing = dao.invoices(key).associateBy { it.lookupKey }
        var position = dao.maxPosition()
        val toInsert = mutableListOf<BuddyInvoiceEntity>()
        val toUpdate = mutableListOf<BuddyInvoiceEntity>()
        val added = mutableListOf<StoredInvoice>()
        invoices
            .distinctBy { it.ksefNumber }
            .forEach { invoice ->
                val lookup = cipher.lookupKey("invoice|$key|${invoice.ksefNumber}")
                val known = existing[lookup]
                if (known == null) {
                    val id = newId()
                    toInsert += invoice.toEntity(id, key, lookup, ++position)
                    added += StoredInvoice(localId = id, invoice = invoice)
                } else {
                    toUpdate += invoice.toEntity(known.id, key, lookup, known.position)
                }
            }
        dao.applyImport(toInsert, toUpdate)
        ImportResult(added = added, alreadyKnown = toUpdate.size)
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
        writeLock.withLock {
            // Bez aktywnego profilu nie ma danych firmy do usunięcia.
            if (profiles.current() == null) return
            val key =
                try {
                    profileKey()
                } catch (e: BuddyStorageUnavailableException) {
                    null
                }
            if (key != null) {
                dao.deleteInvoiceData(key)
            } else {
                dao.deleteAllBuddyData()
                cipher.resetKeys()
                profileKeys.reset()
            }
        }
    }

    private suspend fun updateDecision(localId: String, change: (LocalDecision) -> LocalDecision) {
        writeLock.withLock {
            // Po wylogowaniu decyzje nie mają adresata; ekran faktury i tak jest już zamknięty.
            val key = profileKeys.currentOrNull() ?: return
            require(dao.countInvoice(localId, key) > 0) { "Unknown invoice" }
            val current = dao.decision(localId)?.decrypt(key) ?: LocalDecision()
            val updated = change(current)
            if (updated == LocalDecision()) {
                dao.deleteDecision(localId)
            } else {
                val json =
                    BuddyJson.encodeToString(DecisionPayload.serializer(), updated.toPayload())
                dao.upsertDecision(
                    BuddyDecisionEntity(
                        invoiceId = localId,
                        payload =
                            cipher.encrypt(json.encodeToByteArray(), decisionAad(key, localId)),
                    )
                )
            }
        }
    }

    private fun BuddyInvoice.toEntity(id: String, key: String, lookup: String, position: Long) =
        BuddyInvoiceEntity(
            id = id,
            profileId = key,
            lookupKey = lookup,
            payload =
                cipher.encrypt(
                    BuddyJson.encodeToString(InvoicePayload.serializer(), toPayload())
                        .encodeToByteArray(),
                    invoiceAad(key, id),
                ),
            position = position,
        )

    private fun BuddyInvoiceEntity.decrypt(key: String): StoredInvoice = decodeOrUnavailable {
        val json = cipher.decrypt(payload, invoiceAad(key, id)).decodeToString()
        StoredInvoice(
            localId = id,
            invoice = BuddyJson.decodeFromString(InvoicePayload.serializer(), json).toDomain(),
        )
    }

    private fun BuddyDecisionEntity.decrypt(key: String): LocalDecision = decodeOrUnavailable {
        val json = cipher.decrypt(payload, decisionAad(key, invoiceId)).decodeToString()
        BuddyJson.decodeFromString(DecisionPayload.serializer(), json).toDomain()
    }

    private fun invoiceAad(key: String, id: String) = "buddy.invoice|$key|$id".encodeToByteArray()

    private fun decisionAad(key: String, id: String) = "buddy.decision|$key|$id".encodeToByteArray()
}
