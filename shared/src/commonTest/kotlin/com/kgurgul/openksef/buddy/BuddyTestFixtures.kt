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

package com.kgurgul.openksef.buddy

import com.kgurgul.openksef.buddy.data.BuddyDebugActions
import com.kgurgul.openksef.buddy.data.BuddyInvoiceSource
import com.kgurgul.openksef.buddy.data.BuddyProfile
import com.kgurgul.openksef.buddy.domain.BuddyCalendar
import com.kgurgul.openksef.buddy.domain.BuddyInvoice
import com.kgurgul.openksef.buddy.domain.BuddyInvoiceKind
import com.kgurgul.openksef.buddy.domain.BuddyNotifier
import com.kgurgul.openksef.buddy.domain.BuddyReminder
import com.kgurgul.openksef.buddy.domain.DocumentPayment
import com.kgurgul.openksef.buddy.domain.DueReminder
import com.kgurgul.openksef.buddy.domain.InvoiceAssessment
import com.kgurgul.openksef.domain.money.Money
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant

/** 21.12.2026, 10:00 w Warszawie. */
val TODAY: LocalDate = LocalDate(2026, 12, 21)

class FixedClock(var instant: Instant) : Clock {
    override fun now(): Instant = instant
}

fun warsawInstant(date: LocalDate, hour: Int = 10, minute: Int = 0): Instant =
    LocalDateTime(date.year, date.month, date.day, hour, minute).toInstant(BuddyCalendar.WARSAW)

fun calendarAt(date: LocalDate = TODAY, hour: Int = 10): BuddyCalendar =
    BuddyCalendar(FixedClock(warsawInstant(date, hour)), BuddyCalendar.WARSAW)

fun LocalDate.plusDays(days: Int): LocalDate = plus(days, DateTimeUnit.DAY)

fun testInvoice(
    id: Int,
    dueDates: List<LocalDate> = emptyList(),
    paidInFull: Boolean = false,
    partiallyPaid: Boolean = false,
    kind: BuddyInvoiceKind = BuddyInvoiceKind.REGULAR,
    amount: Long = 100_00,
    currency: String = "PLN",
    issueDate: LocalDate = TODAY.plusDays(-10),
    sellerName: String = "Dostawca $id",
) =
    BuddyInvoice(
        ksefNumber = "KSEF-$id",
        invoiceNumber = "FV/$id",
        sellerName = sellerName,
        sellerNip = "0000000000",
        issueDate = issueDate,
        grossAmount = Money(amount),
        currency = currency,
        kind = kind,
        payment =
            DocumentPayment(
                dueDates = dueDates,
                paidInFull = paidInFull,
                partiallyPaid = partiallyPaid,
            ),
    )

class FakeBuddyNotifier(var allowed: Boolean = true) : BuddyNotifier {
    val shown = mutableListOf<BuddyReminder>()
    val cancelled = mutableListOf<String>()

    override fun canPostNotifications(): Boolean = allowed

    override fun showReminder(reminder: BuddyReminder, assessment: InvoiceAssessment): Boolean {
        if (!allowed) return false
        shown += reminder
        return true
    }

    /** Każde zbiorcze powiadomienie jako lista przypomnień. */
    val summaries = mutableListOf<List<BuddyReminder>>()
    val newInvoices = mutableListOf<Int>()
    var syncProblems = 0

    override fun showSummary(items: List<DueReminder>): Boolean {
        if (!allowed) return false
        summaries += items.map { it.reminder }
        return true
    }

    override fun showNewInvoices(count: Int): Boolean {
        if (!allowed) return false
        newInvoices += count
        return true
    }

    override fun showSyncProblem(): Boolean {
        if (!allowed) return false
        syncProblems++
        return true
    }

    var cancelledAll = 0

    override fun cancel(localId: String) {
        cancelled += localId
    }

    override fun cancelAll() {
        cancelledAll++
    }
}

class FakeBuddySource(
    var invoices: List<BuddyInvoice> = emptyList(),
    override val isSampleData: Boolean = true,
    override val profile: BuddyProfile = BuddyProfile.DEMO,
) : BuddyInvoiceSource, BuddyDebugActions {
    var failure: Exception? = null
    var simulated = 0
    var canSync = true

    override suspend fun canSyncInBackground(): Boolean = canSync

    var fetchCalls = 0

    override suspend fun fetchReceivedInvoices(): List<BuddyInvoice> {
        fetchCalls++
        failure?.let { throw it }
        return invoices
    }

    override fun addSimulatedInvoice() {
        simulated++
        invoices = invoices + testInvoice(1000 + simulated, dueDates = listOf(TODAY.plusDays(7)))
    }
}

/** Fixture used across tests: the six demo-like cases relative to [TODAY]. */
fun sixCaseInvoices(): List<BuddyInvoice> =
    listOf(
        testInvoice(1, dueDates = listOf(TODAY.plusDays(-2))),
        testInvoice(2, dueDates = listOf(TODAY)),
        testInvoice(3, dueDates = listOf(TODAY.plusDays(3))),
        testInvoice(4),
        testInvoice(5, paidInFull = true),
        testInvoice(6, kind = BuddyInvoiceKind.CORRECTION, amount = -50_00),
    )
