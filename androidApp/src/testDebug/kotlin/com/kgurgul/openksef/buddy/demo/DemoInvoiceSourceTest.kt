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

package com.kgurgul.openksef.buddy.demo

import com.kgurgul.openksef.buddy.data.xml.BuddyFaParser
import com.kgurgul.openksef.buddy.domain.BuddyCalendar
import com.kgurgul.openksef.buddy.domain.BuddySection
import com.kgurgul.openksef.buddy.domain.DocumentStatus
import com.kgurgul.openksef.buddy.domain.DueLabel
import com.kgurgul.openksef.buddy.domain.PaymentClassifier
import com.kgurgul.openksef.buddy.domain.ReviewReason
import com.kgurgul.openksef.buddy.domain.StoredInvoice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking

class DemoInvoiceSourceTest {

    // 21.12.2026 09:15 UTC = 10:15 w Warszawie.
    private val calendar =
        BuddyCalendar(
            object : Clock {
                override fun now(): Instant = Instant.parse("2026-12-21T09:15:00Z")
            }
        )
    private val source = DemoInvoiceSource(calendar)

    private fun assess() = runBlocking {
        val today = calendar.today()
        PaymentClassifier()
            .assessAll(
                source.fetchReceivedInvoices().map { StoredInvoice(it.ksefNumber, it) },
                emptyMap(),
                today,
            )
    }

    @Test
    fun demoData_coversRequiredCases() {
        val bySection = assess().groupBy { it.section }

        assertEquals(1, bySection.getValue(BuddySection.OVERDUE).size)
        assertEquals(
            DueLabel.DaysOverdue(2),
            bySection.getValue(BuddySection.OVERDUE).single().dueLabel,
        )
        val toPay = bySection.getValue(BuddySection.TO_PAY)
        assertEquals(DueLabel.Today, toPay[0].dueLabel)
        assertEquals(DueLabel.InDays(3), toPay[1].dueLabel)
        assertEquals("EUR", toPay[2].invoice.currency)
        assertEquals(
            setOf(
                ReviewReason.NO_DUE_DATE,
                ReviewReason.CORRECTION,
                ReviewReason.MULTIPLE_DUE_DATES,
                ReviewReason.PARTIALLY_PAID,
                ReviewReason.UNSUPPORTED_FORMAT,
            ),
            bySection.getValue(BuddySection.TO_CHECK).mapNotNull { it.reviewReason }.toSet(),
        )
        assertEquals(6, bySection.getValue(BuddySection.TO_CHECK).size)
        assertEquals(1, bySection.getValue(BuddySection.PAID).size)
    }

    @Test
    fun demoDocuments_goThroughTheXmlParser() = runBlocking {
        val invoices = source.fetchReceivedInvoices()
        val unsupported = invoices.filter { it.documentStatus == DocumentStatus.UNSUPPORTED }
        assertEquals(listOf("XX/2026/1"), unsupported.map { it.invoiceNumber })
        assertTrue(
            invoices
                .filter { it.documentStatus == DocumentStatus.LOADED }
                .all { it.parserVersion == BuddyFaParser.VERSION }
        )
        val described = invoices.single { it.invoiceNumber == "UP/2026/12/1" }
        assertEquals(listOf("14 dni od: doręczenia faktury"), described.payment.dueDescriptions)
    }

    @Test
    fun repeatedFetch_returnsSameKsefNumbers() = runBlocking {
        val first = source.fetchReceivedInvoices().map { it.ksefNumber }
        val second = source.fetchReceivedInvoices().map { it.ksefNumber }

        assertEquals(first, second)
        assertEquals(first.size, first.toSet().size)
    }

    @Test
    fun simulatedInvoice_isNewAndDueInSevenDays() = runBlocking {
        val before = source.fetchReceivedInvoices().map { it.ksefNumber }.toSet()

        source.addSimulatedInvoice()
        val added = source.fetchReceivedInvoices().filter { it.ksefNumber !in before }

        assertEquals(1, added.size)
        assertTrue(added.single().sellerName.startsWith("Nowy Dostawca Demo"))
        assertEquals(
            DueLabel.InDays(7),
            PaymentClassifier()
                .assess(
                    StoredInvoice("x", added.single()),
                    com.kgurgul.openksef.buddy.domain.LocalDecision(),
                    calendar.today(),
                )
                .dueLabel,
        )
    }

    @Test
    fun demoNipsAreObviouslyFake() = runBlocking {
        assertTrue(source.fetchReceivedInvoices().all { it.sellerNip.startsWith("000000000") })
    }
}
