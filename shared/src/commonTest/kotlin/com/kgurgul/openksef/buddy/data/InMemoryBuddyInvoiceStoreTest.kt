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

import com.kgurgul.openksef.buddy.TODAY
import com.kgurgul.openksef.buddy.domain.LocalDecision
import com.kgurgul.openksef.buddy.plusDays
import com.kgurgul.openksef.buddy.testInvoice
import com.kgurgul.openksef.buddy.warsawInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class InMemoryBuddyInvoiceStoreTest {

    private var nextId = 0
    private val store = InMemoryBuddyInvoiceStore(newId = { "local-${++nextId}" })

    @Test
    fun firstImport_addsAllWithStableLocalIds() = runTest {
        val result = store.upsert(listOf(testInvoice(1), testInvoice(2)))

        assertEquals(listOf("local-1", "local-2"), result.added.map { it.localId })
        assertEquals(0, result.alreadyKnown)
        assertEquals(2, store.invoices.value.size)
    }

    @Test
    fun repeatedImport_doesNotDuplicateAndKeepsLocalId() = runTest {
        store.upsert(listOf(testInvoice(1)))

        val result = store.upsert(listOf(testInvoice(1), testInvoice(1)))

        assertTrue(result.added.isEmpty())
        assertEquals(1, result.alreadyKnown)
        assertEquals(listOf("local-1"), store.invoices.value.map { it.localId })
    }

    @Test
    fun repeatedImport_neverChangesLocalDecision() = runTest {
        store.upsert(listOf(testInvoice(1, dueDates = listOf(TODAY))))
        val paidAt = warsawInstant(TODAY)
        store.markPaid("local-1", paidAt)
        store.setReminderDate("local-1", TODAY.plusDays(2))

        // Wystawca „zmienił” dane, a import przychodzi ponownie.
        store.upsert(listOf(testInvoice(1, dueDates = listOf(TODAY.plusDays(5)))))

        assertEquals(
            LocalDecision(markedPaidAt = paidAt, reminderDate = TODAY.plusDays(2)),
            store.decisions.value["local-1"],
        )
        assertEquals(
            listOf(TODAY.plusDays(5)),
            store.invoices.value.single().invoice.payment.dueDates,
        )
    }

    @Test
    fun clearPaidMark_keepsManualReminderDate() = runTest {
        store.upsert(listOf(testInvoice(1)))
        store.markPaid("local-1", warsawInstant(TODAY))
        store.setReminderDate("local-1", TODAY)

        store.clearPaidMark("local-1")

        assertEquals(LocalDecision(reminderDate = TODAY), store.decisions.value["local-1"])
    }

    @Test
    fun emptyDecision_isRemoved() = runTest {
        store.upsert(listOf(testInvoice(1)))
        store.setReminderDate("local-1", TODAY)

        store.setReminderDate("local-1", null)

        assertTrue(store.decisions.value.isEmpty())
    }

    @Test
    fun decisionForUnknownInvoice_isRejected() = runTest {
        assertFailsWith<IllegalArgumentException> {
            store.markPaid("missing", warsawInstant(TODAY))
        }
    }
}
