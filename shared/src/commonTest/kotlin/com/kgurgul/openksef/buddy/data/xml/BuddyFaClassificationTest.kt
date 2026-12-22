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

package com.kgurgul.openksef.buddy.data.xml

import com.kgurgul.openksef.buddy.FixedClock
import com.kgurgul.openksef.buddy.TODAY
import com.kgurgul.openksef.buddy.data.xml.Fa3Xml.invoice
import com.kgurgul.openksef.buddy.data.xml.Fa3Xml.korekta
import com.kgurgul.openksef.buddy.data.xml.Fa3Xml.platnosc
import com.kgurgul.openksef.buddy.data.xml.Fa3Xml.termin
import com.kgurgul.openksef.buddy.data.xml.Fa3Xml.terminOpis
import com.kgurgul.openksef.buddy.data.xml.Fa3Xml.zaplacono
import com.kgurgul.openksef.buddy.data.xml.Fa3Xml.zaplataCzesciowa
import com.kgurgul.openksef.buddy.domain.BuddyCalendar
import com.kgurgul.openksef.buddy.domain.BuddyInvoice
import com.kgurgul.openksef.buddy.domain.BuddySection
import com.kgurgul.openksef.buddy.domain.DocumentStatus
import com.kgurgul.openksef.buddy.domain.DueLabel
import com.kgurgul.openksef.buddy.domain.InvoiceAssessment
import com.kgurgul.openksef.buddy.domain.LocalDecision
import com.kgurgul.openksef.buddy.domain.PaymentClassifier
import com.kgurgul.openksef.buddy.domain.ReviewReason
import com.kgurgul.openksef.buddy.domain.StatusSource
import com.kgurgul.openksef.buddy.domain.StoredInvoice
import com.kgurgul.openksef.domain.money.Money
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.datetime.LocalDate

/** Decyzje dla dokumentów odczytanych z XML: jeden test na wiersz tabeli z planu (etap 2). */
class BuddyFaClassificationTest {

    private val classifier = PaymentClassifier()

    private fun assess(
        xml: String,
        today: LocalDate = TODAY,
        decision: LocalDecision = LocalDecision(),
    ): InvoiceAssessment {
        val result = BuddyFaParser.parse(xml, "KSEF-1")
        assertIs<BuddyFaParser.Result.Parsed>(result)
        return classifier.assess(StoredInvoice("id-1", result.invoice), decision, today)
    }

    private fun assertToCheck(reason: ReviewReason, assessment: InvoiceAssessment) {
        assertEquals(BuddySection.TO_CHECK, assessment.section)
        assertEquals(StatusSource.NEEDS_REVIEW, assessment.statusSource)
        assertEquals(reason, assessment.reviewReason)
    }

    @Test
    fun row_singleFutureDueDate_isToPayWithoutPaymentConfirmation() {
        val a = assess(invoice(platnosc(termin("2026-12-28"))))
        assertEquals(BuddySection.TO_PAY, a.section)
        assertEquals(StatusSource.NO_PAYMENT_CONFIRMATION, a.statusSource)
        assertEquals(DueLabel.InDays(7), a.dueLabel)
    }

    @Test
    fun row_singlePastDueDate_isOverdue() {
        val a = assess(invoice(platnosc(termin("2026-12-19"))))
        assertEquals(BuddySection.OVERDUE, a.section)
        assertEquals(DueLabel.DaysOverdue(2), a.dueLabel)
    }

    @Test
    fun row_noDueDate_needsReview() {
        assertToCheck(ReviewReason.NO_DUE_DATE, assess(invoice()))
    }

    @Test
    fun row_terminOpisOnly_needsReview() {
        assertToCheck(
            ReviewReason.NO_DUE_DATE,
            assess(invoice(platnosc(terminOpis("14", "dni", "od dostawy")))),
        )
    }

    @Test
    fun row_invalidDueDate_needsReview() {
        assertToCheck(
            ReviewReason.INVALID_DUE_DATE,
            assess(invoice(platnosc(termin("2026-13-01")))),
        )
    }

    @Test
    fun row_invalidAndValidDueDate_stillNeedsReview() {
        assertToCheck(
            ReviewReason.INVALID_DUE_DATE,
            assess(invoice(platnosc(termin("2026-12-28"), termin("2026-12-32")))),
        )
    }

    @Test
    fun row_multipleDueDates_needReview_evenInReverseOrder() {
        val a = assess(invoice(platnosc(termin("2027-01-31"), termin("2026-12-31"))))
        assertToCheck(ReviewReason.MULTIPLE_DUE_DATES, a)
        assertNull(a.documentDueDate)
    }

    @Test
    fun row_zaplacono_isPaidAccordingToDocument() {
        val a = assess(invoice(platnosc(zaplacono("2026-12-02"), termin("2026-12-10"))))
        assertEquals(BuddySection.PAID, a.section)
        assertEquals(StatusSource.DOCUMENT_PAID, a.statusSource)
    }

    @Test
    fun row_partialFlag2_isPaidAccordingToDocument() {
        val a = assess(invoice(platnosc(zaplataCzesciowa("2", "1230.00" to "2026-12-02"))))
        assertEquals(BuddySection.PAID, a.section)
        assertEquals(StatusSource.DOCUMENT_PAID, a.statusSource)
    }

    @Test
    fun row_partialFlag1_needsReview() {
        assertToCheck(
            ReviewReason.PARTIALLY_PAID,
            assess(
                invoice(
                    platnosc(zaplataCzesciowa("1", "100.00" to "2026-12-02"), termin("2026-12-28"))
                )
            ),
        )
    }

    @Test
    fun row_correction_needsReviewEvenIfMarkedPaidInDocument() {
        assertToCheck(
            ReviewReason.CORRECTION,
            assess(
                invoice(platnosc(zaplacono("2026-12-02")), rodzaj = "KOR", extraFa = korekta("K-1"))
            ),
        )
    }

    @Test
    fun row_advanceAndSettlement_needReview() {
        assertToCheck(
            ReviewReason.ADVANCE_OR_SETTLEMENT,
            assess(invoice(platnosc(termin("2026-12-28")), rodzaj = "ZAL")),
        )
        assertToCheck(
            ReviewReason.ADVANCE_OR_SETTLEMENT,
            assess(invoice(platnosc(termin("2026-12-28")), rodzaj = "ROZ")),
        )
    }

    @Test
    fun row_nonPositiveAmount_needsReview() {
        assertToCheck(
            ReviewReason.NON_POSITIVE_AMOUNT,
            assess(invoice(platnosc(termin("2026-12-28")), p15 = "0.00")),
        )
    }

    @Test
    fun row_conflictingFlags_needReviewBeforePaid() {
        assertToCheck(
            ReviewReason.CONFLICTING_PAYMENT_FLAGS,
            assess(invoice(platnosc(zaplacono("2026-12-02"), zaplataCzesciowa("1")))),
        )
    }

    @Test
    fun row_parseErrorAndMissingDocument_needReviewWithOwnReason() {
        val metadata =
            BuddyInvoice(
                ksefNumber = "KSEF-2",
                invoiceNumber = "FV/2",
                sellerName = "Fikcyjny",
                sellerNip = "1111111111",
                issueDate = TODAY,
                grossAmount = Money.fromMinorUnits(100),
                currency = "PLN",
            )
        fun check(invoice: BuddyInvoice) =
            classifier.assess(StoredInvoice("x", invoice), LocalDecision(), TODAY)
        assertToCheck(
            ReviewReason.UNSUPPORTED_FORMAT,
            check(BuddyFaParser.applyDocument(metadata, "<zly")),
        )
        assertToCheck(
            ReviewReason.AWAITING_DOCUMENT,
            check(metadata.copy(documentStatus = DocumentStatus.PENDING)),
        )
        assertToCheck(
            ReviewReason.DOCUMENT_FETCH_FAILED,
            check(metadata.copy(documentStatus = DocumentStatus.FETCH_FAILED)),
        )
    }

    @Test
    fun oneBrokenDocument_doesNotStopTheList() {
        val good = BuddyFaParser.parse(invoice(platnosc(termin("2026-12-28"))), "A")
        assertIs<BuddyFaParser.Result.Parsed>(good)
        val broken = BuddyFaParser.applyDocument(good.invoice.copy(ksefNumber = "B"), "<Faktura>")
        val list =
            classifier.assessAll(
                listOf(StoredInvoice("a", good.invoice), StoredInvoice("b", broken)),
                emptyMap(),
                TODAY,
            )
        assertEquals(listOf(BuddySection.TO_PAY, BuddySection.TO_CHECK), list.map { it.section })
    }

    @Test
    fun userDecisions_winOverDocument() {
        val xml = invoice(platnosc(termin("2026-12-19")))
        assertEquals(
            BuddySection.PAID,
            assess(xml, decision = LocalDecision(markedPaidAt = Instant.fromEpochSeconds(1)))
                .section,
        )
        assertEquals(
            BuddySection.IGNORED,
            assess(xml, decision = LocalDecision(ignoredAt = Instant.fromEpochSeconds(1))).section,
        )
    }

    @Test
    fun manualDueDate_onlyDrivesReminders_notTheSection() {
        val a = assess(invoice(), decision = LocalDecision(manualDueDate = LocalDate(2026, 12, 23)))
        assertToCheck(ReviewReason.NO_DUE_DATE, a)
        assertNull(a.documentDueDate)
        assertEquals(LocalDate(2026, 12, 23), a.reminderBaseDate)
    }

    @Test
    fun leapYearDueDate_countsCalendarDays() {
        val a = assess(invoice(platnosc(termin("2028-03-01"))), today = LocalDate(2028, 2, 28))
        assertEquals(DueLabel.InDays(2), a.dueLabel)
    }

    @Test
    fun dstChange_doesNotShiftDays() {
        // 28.03.2027 to zmiana czasu na letni w Polsce (doba ma 23 godziny).
        val spring = assess(invoice(platnosc(termin("2027-03-29"))), today = LocalDate(2027, 3, 27))
        assertEquals(DueLabel.InDays(2), spring.dueLabel)
        // 31.10.2027: zmiana na zimowy (doba ma 25 godzin).
        val autumn =
            assess(invoice(platnosc(termin("2027-11-01"))), today = LocalDate(2027, 10, 30))
        assertEquals(DueLabel.InDays(2), autumn.dueLabel)
    }

    @Test
    fun dayBoundary_usesWarsawMidnight() {
        val due = invoice(platnosc(termin("2026-12-28")))
        // 27.12, 23:30 UTC to już 28.12, 00:30 w Warszawie: termin jest „dzisiaj”.
        val calendar =
            BuddyCalendar(FixedClock(Instant.parse("2026-12-27T23:30:00Z")), BuddyCalendar.WARSAW)
        assertEquals(DueLabel.Today, assess(due, today = calendar.today()).dueLabel)
        // 27.12, 22:59 UTC to 23:59 w Warszawie: jeszcze 1 dzień.
        val before =
            BuddyCalendar(FixedClock(Instant.parse("2026-12-27T22:59:00Z")), BuddyCalendar.WARSAW)
        assertEquals(DueLabel.InDays(1), assess(due, today = before.today()).dueLabel)
    }

    @Test
    fun euroInvoice_isClassifiedLikePln() {
        val a = assess(invoice(platnosc(termin("2026-12-28")), waluta = "EUR"))
        assertEquals(BuddySection.TO_PAY, a.section)
        assertEquals("EUR", a.invoice.currency)
    }
}
