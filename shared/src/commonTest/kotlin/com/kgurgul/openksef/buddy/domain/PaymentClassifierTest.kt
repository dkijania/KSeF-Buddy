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

import com.kgurgul.openksef.buddy.FixedClock
import com.kgurgul.openksef.buddy.TODAY
import com.kgurgul.openksef.buddy.calendarAt
import com.kgurgul.openksef.buddy.plusDays
import com.kgurgul.openksef.buddy.sixCaseInvoices
import com.kgurgul.openksef.buddy.testInvoice
import com.kgurgul.openksef.buddy.warsawInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atTime

class PaymentClassifierTest {

    private val classifier = PaymentClassifier()

    private fun assess(
        invoice: BuddyInvoice,
        decision: LocalDecision = LocalDecision(),
        today: LocalDate = TODAY,
    ) = classifier.assess(StoredInvoice("id-${invoice.ksefNumber}", invoice), decision, today)

    @Test
    fun dueTwoDaysAgo_isOverdueWithoutPaymentConfirmation() {
        val result = assess(testInvoice(1, dueDates = listOf(TODAY.plusDays(-2))))

        assertEquals(BuddySection.OVERDUE, result.section)
        assertEquals(StatusSource.NO_PAYMENT_CONFIRMATION, result.statusSource)
        assertEquals(-2, result.daysUntilDue)
        assertEquals(DueLabel.DaysOverdue(2), result.dueLabel)
    }

    @Test
    fun dueToday_isToPayWithTodayLabel() {
        val result = assess(testInvoice(2, dueDates = listOf(TODAY)))

        assertEquals(BuddySection.TO_PAY, result.section)
        assertEquals(DueLabel.Today, result.dueLabel)
    }

    @Test
    fun dueInThreeDays_isToPayWithInDaysLabel() {
        val result = assess(testInvoice(3, dueDates = listOf(TODAY.plusDays(3))))

        assertEquals(BuddySection.TO_PAY, result.section)
        assertEquals(DueLabel.InDays(3), result.dueLabel)
    }

    @Test
    fun noDueDate_needsReview() {
        val result = assess(testInvoice(4))

        assertEquals(BuddySection.TO_CHECK, result.section)
        assertEquals(ReviewReason.NO_DUE_DATE, result.reviewReason)
        assertNull(result.dueLabel)
    }

    @Test
    fun multipleDifferentDueDates_needReviewAndNoFirstInstalmentIsAssumed() {
        val result =
            assess(testInvoice(5, dueDates = listOf(TODAY.plusDays(20), TODAY.plusDays(5))))

        assertEquals(BuddySection.TO_CHECK, result.section)
        assertEquals(ReviewReason.MULTIPLE_DUE_DATES, result.reviewReason)
        assertNull(result.documentDueDate)
    }

    @Test
    fun sameDueDateRepeated_countsAsSingleDueDate() {
        val result = assess(testInvoice(5, dueDates = listOf(TODAY.plusDays(5), TODAY.plusDays(5))))

        assertEquals(BuddySection.TO_PAY, result.section)
        assertEquals(TODAY.plusDays(5), result.documentDueDate)
    }

    @Test
    fun paidAccordingToDocument_isPaidWithDocumentSource() {
        val result =
            assess(testInvoice(5, dueDates = listOf(TODAY.plusDays(-3)), paidInFull = true))

        assertEquals(BuddySection.PAID, result.section)
        assertEquals(StatusSource.DOCUMENT_PAID, result.statusSource)
    }

    @Test
    fun correction_needsReviewEvenWithDueDate() {
        val result =
            assess(
                testInvoice(
                    6,
                    dueDates = listOf(TODAY.plusDays(2)),
                    kind = BuddyInvoiceKind.CORRECTION,
                    amount = -50_00,
                )
            )

        assertEquals(BuddySection.TO_CHECK, result.section)
        assertEquals(ReviewReason.CORRECTION, result.reviewReason)
        // Termin z dokumentu jest pokazywany, ale nie uruchamia przypomnień o zapłacie.
        assertEquals(TODAY.plusDays(2), result.documentDueDate)
    }

    @Test
    fun partiallyPaidAndNonPositive_needReview() {
        assertEquals(
            ReviewReason.PARTIALLY_PAID,
            assess(testInvoice(7, dueDates = listOf(TODAY), partiallyPaid = true)).reviewReason,
        )
        assertEquals(
            ReviewReason.NON_POSITIVE_AMOUNT,
            assess(testInvoice(8, dueDates = listOf(TODAY), amount = 0)).reviewReason,
        )
        assertEquals(
            ReviewReason.ADVANCE_OR_SETTLEMENT,
            assess(testInvoice(9, dueDates = listOf(TODAY), kind = BuddyInvoiceKind.ADVANCE))
                .reviewReason,
        )
    }

    @Test
    fun markedPaidByUser_overridesEverything() {
        val decision = LocalDecision(markedPaidAt = warsawInstant(TODAY))

        val overdue = assess(testInvoice(1, dueDates = listOf(TODAY.plusDays(-2))), decision)
        val correction = assess(testInvoice(6, kind = BuddyInvoiceKind.CORRECTION), decision)

        assertEquals(BuddySection.PAID, overdue.section)
        assertEquals(StatusSource.MARKED_BY_USER, overdue.statusSource)
        assertEquals(BuddySection.PAID, correction.section)
    }

    @Test
    fun clearingTheMark_restoresStateFromDocument() {
        val invoice = testInvoice(1, dueDates = listOf(TODAY.plusDays(-2)))
        val marked = assess(invoice, LocalDecision(markedPaidAt = warsawInstant(TODAY)))
        val cleared = assess(invoice, marked.decision.copy(markedPaidAt = null))

        assertEquals(BuddySection.PAID, marked.section)
        assertEquals(BuddySection.OVERDUE, cleared.section)
        assertEquals(StatusSource.NO_PAYMENT_CONFIRMATION, cleared.statusSource)
    }

    @Test
    fun customReminder_doesNotReplaceDocumentDueDate() {
        val reminder = TODAY.plusDays(1).atTime(10, 30)
        val result =
            assess(
                testInvoice(3, dueDates = listOf(TODAY.plusDays(3))),
                LocalDecision(customReminders = listOf(reminder)),
            )

        assertEquals(TODAY.plusDays(3), result.documentDueDate)
        assertEquals(reminder, result.nextCustomReminder)
        assertEquals(DueLabel.InDays(3), result.dueLabel)
        assertEquals(BuddySection.TO_PAY, result.section)
    }

    @Test
    fun nextCustomReminder_skipsPastDays() {
        val result =
            assess(
                testInvoice(4),
                LocalDecision(
                    customReminders =
                        listOf(TODAY.plusDays(-1).atTime(9, 0), TODAY.plusDays(2).atTime(8, 0))
                ),
            )

        assertEquals(BuddySection.TO_CHECK, result.section)
        assertEquals(TODAY.plusDays(2).atTime(8, 0), result.nextCustomReminder)
    }

    @Test
    fun assessAll_ordersSectionsAndMostUrgentFirst() {
        val invoices =
            sixCaseInvoices() +
                testInvoice(10, dueDates = listOf(TODAY.plusDays(-5))) +
                testInvoice(11, dueDates = listOf(TODAY.plusDays(1)))

        val result =
            classifier.assessAll(
                invoices.map { StoredInvoice("id-${it.ksefNumber}", it) },
                emptyMap(),
                TODAY,
            )

        assertEquals(
            listOf(
                "KSEF-10",
                "KSEF-1",
                "KSEF-2",
                "KSEF-11",
                "KSEF-3",
                "KSEF-4",
                "KSEF-6",
                "KSEF-5",
            ),
            result.map { it.invoice.ksefNumber },
        )
        assertEquals(
            listOf(
                BuddySection.OVERDUE,
                BuddySection.OVERDUE,
                BuddySection.TO_PAY,
                BuddySection.TO_PAY,
                BuddySection.TO_PAY,
                BuddySection.TO_CHECK,
                BuddySection.TO_CHECK,
                BuddySection.PAID,
            ),
            result.map { it.section },
        )
    }

    @Test
    fun euroInvoice_keepsItsCurrency() {
        val result = assess(testInvoice(12, dueDates = listOf(TODAY), currency = "EUR"))

        assertEquals("EUR", result.invoice.currency)
        assertEquals(BuddySection.TO_PAY, result.section)
    }

    @Test
    fun today_followsWarsawCalendarNotUtc() {
        // 21.12.2026 23:30 UTC to już 22.12.2026 00:30 w Warszawie.
        val clock = FixedClock(kotlin.time.Instant.parse("2026-12-21T23:30:00Z"))
        val calendar = BuddyCalendar(clock)

        assertEquals(LocalDate(2026, 12, 22), calendar.today())
        val result = assess(testInvoice(1, dueDates = listOf(TODAY)), today = calendar.today())
        assertEquals(BuddySection.OVERDUE, result.section)
        assertEquals(DueLabel.DaysOverdue(1), result.dueLabel)
    }

    @Test
    fun daysAcrossDaylightSavingChange_areCalendarDays() {
        // 29.03.2026 zmiana czasu na letni: doba ma 23 godziny, ale to nadal jeden dzień.
        val result =
            assess(
                testInvoice(1, dueDates = listOf(LocalDate(2026, 3, 30))),
                today = LocalDate(2026, 3, 28),
            )

        assertEquals(2, result.daysUntilDue)
    }

    @Test
    fun leapDay_isCountedAsCalendarDay() {
        val result =
            assess(
                testInvoice(1, dueDates = listOf(LocalDate(2028, 3, 1))),
                today = LocalDate(2028, 2, 28),
            )

        assertEquals(2, result.daysUntilDue)
    }

    @Test
    fun calendarAtHelper_usesWarsawZone() {
        assertEquals(TODAY, calendarAt(TODAY, hour = 0).today())
    }
}
