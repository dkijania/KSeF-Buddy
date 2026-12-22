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

import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/**
 * Przypisuje fakturę do sekcji listy. Kolejność decyzji:
 * 1. ręczne oznaczenie zapłaty, potem ręczne zignorowanie,
 * 2. dostępność i spójność dokumentu, jego rodzaj (kwota, korekta, zaliczka, rozliczenie),
 * 3. pełna zapłata zadeklarowana w dokumencie,
 * 4. termin płatności.
 *
 * Brak potwierdzenia zapłaty nie oznacza długu: faktura z jednym terminem trafia do „Do zapłaty”
 * albo „Po terminie” z opisem „Brak potwierdzenia zapłaty”, a wszystko niejednoznaczne do „Do
 * sprawdzenia”. Własne przypomnienia nigdy nie zastępują terminu z dokumentu.
 */
class PaymentClassifier {

    fun assess(
        stored: StoredInvoice,
        decision: LocalDecision,
        today: LocalDate,
    ): InvoiceAssessment {
        val invoice = stored.invoice
        val payment = invoice.payment
        val documentDueDate = payment.singleDueDate
        // Dni kalendarzowe, bez dzielenia milisekund przez 24 h.
        val daysUntilDue = documentDueDate?.let { today.daysUntil(it) }

        fun result(section: BuddySection, source: StatusSource, reason: ReviewReason? = null) =
            InvoiceAssessment(
                stored = stored,
                decision = decision,
                section = section,
                statusSource = source,
                reviewReason = reason,
                documentDueDate = documentDueDate,
                nextCustomReminder =
                    decision.customReminders.filter { it.date >= today }.minOrNull(),
                daysUntilDue = daysUntilDue,
            )

        if (decision.isMarkedPaid) return result(BuddySection.PAID, StatusSource.MARKED_BY_USER)

        if (decision.isIgnored) return result(BuddySection.IGNORED, StatusSource.IGNORED_BY_USER)

        reviewReasonOf(invoice)?.let {
            return result(BuddySection.TO_CHECK, StatusSource.NEEDS_REVIEW, it)
        }

        if (payment.paidInFull) return result(BuddySection.PAID, StatusSource.DOCUMENT_PAID)

        if (payment.partiallyPaid) {
            return result(
                BuddySection.TO_CHECK,
                StatusSource.NEEDS_REVIEW,
                ReviewReason.PARTIALLY_PAID,
            )
        }

        if (PaymentDataProblem.INVALID_DUE_DATE in payment.problems) {
            return result(
                BuddySection.TO_CHECK,
                StatusSource.NEEDS_REVIEW,
                ReviewReason.INVALID_DUE_DATE,
            )
        }

        if (documentDueDate == null || daysUntilDue == null) {
            val reason =
                if (payment.dueDates.distinct().size > 1) {
                    ReviewReason.MULTIPLE_DUE_DATES
                } else {
                    ReviewReason.NO_DUE_DATE
                }
            return result(BuddySection.TO_CHECK, StatusSource.NEEDS_REVIEW, reason)
        }

        val section = if (daysUntilDue < 0) BuddySection.OVERDUE else BuddySection.TO_PAY
        return result(section, StatusSource.NO_PAYMENT_CONFIRMATION)
    }

    /** Klasyfikuje i sortuje: najpilniejsze na górze każdej sekcji, sekcje w kolejności enum. */
    fun assessAll(
        invoices: List<StoredInvoice>,
        decisions: Map<String, LocalDecision>,
        today: LocalDate,
    ): List<InvoiceAssessment> =
        invoices
            .map { assess(it, decisions[it.localId] ?: LocalDecision(), today) }
            .sortedWith(URGENCY_ORDER)

    private fun reviewReasonOf(invoice: BuddyInvoice): ReviewReason? =
        when {
            // Brak treści dokumentu to nie brak terminu: osobne powody.
            invoice.documentStatus == DocumentStatus.PENDING -> ReviewReason.AWAITING_DOCUMENT
            invoice.documentStatus == DocumentStatus.FETCH_FAILED ->
                ReviewReason.DOCUMENT_FETCH_FAILED
            invoice.documentStatus == DocumentStatus.UNSUPPORTED -> ReviewReason.UNSUPPORTED_FORMAT
            PaymentDataProblem.CONFLICTING_FLAGS in invoice.payment.problems ->
                ReviewReason.CONFLICTING_PAYMENT_FLAGS
            invoice.kind == BuddyInvoiceKind.CORRECTION -> ReviewReason.CORRECTION
            invoice.kind == BuddyInvoiceKind.ADVANCE ||
                invoice.kind == BuddyInvoiceKind.SETTLEMENT -> ReviewReason.ADVANCE_OR_SETTLEMENT
            !invoice.grossAmount.isPositive -> ReviewReason.NON_POSITIVE_AMOUNT
            else -> null
        }

    companion object {
        /**
         * Po terminie i do zapłaty: najwcześniejszy termin na górze. Do sprawdzenia: najbliższe
         * przypomnienie, potem najnowsze dokumenty. Zapłacone: najnowsze dokumenty na górze.
         */
        val URGENCY_ORDER: Comparator<InvoiceAssessment> =
            compareBy<InvoiceAssessment> { it.section.ordinal }
                .thenBy(nullsLast()) {
                    when (it.section) {
                        BuddySection.OVERDUE,
                        BuddySection.TO_PAY -> it.documentDueDate
                        BuddySection.TO_CHECK ->
                            listOfNotNull(it.nextCustomReminder?.date, it.reminderBaseDate)
                                .minOrNull()
                        BuddySection.PAID,
                        BuddySection.IGNORED -> null
                    }
                }
                .thenByDescending { it.invoice.issueDate }
                .thenBy { it.invoice.ksefNumber }
    }
}
