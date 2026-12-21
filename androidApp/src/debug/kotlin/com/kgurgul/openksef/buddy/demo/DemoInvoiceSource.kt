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

import com.kgurgul.openksef.buddy.data.BuddyDebugActions
import com.kgurgul.openksef.buddy.data.BuddyInvoiceSource
import com.kgurgul.openksef.buddy.data.BuddyProfile
import com.kgurgul.openksef.buddy.domain.BuddyCalendar
import com.kgurgul.openksef.buddy.domain.BuddyInvoice
import com.kgurgul.openksef.buddy.domain.BuddyInvoiceKind
import com.kgurgul.openksef.buddy.domain.DocumentPayment
import com.kgurgul.openksef.domain.money.Money
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/**
 * Fikcyjne faktury zakupowe tylko dla buildu debug. Daty liczone względem „dziś” w Warszawie z
 * wstrzykniętego zegara. Nazwy, NIP-y i numery są wymyślone i celowo nierealne (NIP-y z samych
 * zer). Plik leży w `src/debug`, więc nie trafia do release.
 */
class DemoInvoiceSource(private val calendar: BuddyCalendar) :
    BuddyInvoiceSource, BuddyDebugActions {

    override val isSampleData: Boolean = true

    override val profile: BuddyProfile = BuddyProfile.DEMO

    private val simulatedCount = MutableStateFlow(0)

    override suspend fun fetchReceivedInvoices(): List<BuddyInvoice> {
        val today = calendar.today()
        return baseInvoices(today) + (1..simulatedCount.value).map { simulatedInvoice(it, today) }
    }

    override fun addSimulatedInvoice() {
        simulatedCount.update { it + 1 }
    }

    private fun baseInvoices(today: LocalDate): List<BuddyInvoice> =
        listOf(
            invoice(
                number = 1,
                invoiceNumber = "FV/2026/12/014",
                seller = "Biuro Rachunkowe Przykład Sp. z o.o.",
                issueDate = today.plusDays(-16),
                amount = 1_230_00,
                payment = DocumentPayment(dueDates = listOf(today.plusDays(-2))),
            ),
            invoice(
                number = 2,
                invoiceNumber = "118/12/2026",
                seller = "Hurtownia Papiernicza Demo",
                issueDate = today.plusDays(-7),
                amount = 456_78,
                payment = DocumentPayment(dueDates = listOf(today)),
            ),
            invoice(
                number = 3,
                invoiceNumber = "E/2026/0042",
                seller = "Energia Testowa S.A.",
                issueDate = today.plusDays(-4),
                amount = 3_210_55,
                payment = DocumentPayment(dueDates = listOf(today.plusDays(3))),
            ),
            invoice(
                number = 4,
                invoiceNumber = "SK/77/2026",
                seller = "Serwis Komputerowy Fikcja",
                issueDate = today.plusDays(-3),
                amount = 199_00,
                payment = DocumentPayment(),
            ),
            invoice(
                number = 5,
                invoiceNumber = "DW-2026-311",
                seller = "Drukarnia Wzorcowa",
                issueDate = today.plusDays(-10),
                amount = 89_90,
                payment = DocumentPayment(paidInFull = true, paymentDate = today.plusDays(-10)),
            ),
            invoice(
                number = 6,
                invoiceNumber = "KOR/2026/12/002",
                seller = "Biuro Rachunkowe Przykład Sp. z o.o.",
                issueDate = today.plusDays(-1),
                amount = -246_00,
                kind = BuddyInvoiceKind.CORRECTION,
                payment = DocumentPayment(dueDates = listOf(today.plusDays(12))),
                correctedKsefNumber = ksefNumber(1),
            ),
            invoice(
                number = 7,
                invoiceNumber = "INV-2026-1207",
                seller = "Software Example GmbH",
                issueDate = today.plusDays(-5),
                amount = 120_00,
                currency = "EUR",
                payment = DocumentPayment(dueDates = listOf(today.plusDays(10))),
            ),
        )

    private fun simulatedInvoice(index: Int, today: LocalDate): BuddyInvoice =
        invoice(
            number = SIMULATED_OFFSET + index,
            invoiceNumber = "SYM/$index/2026",
            seller = "Nowy Dostawca Demo $index",
            issueDate = today,
            amount = 100_00L * index + 99,
            payment = DocumentPayment(dueDates = listOf(today.plusDays(7))),
        )

    private fun invoice(
        number: Int,
        invoiceNumber: String,
        seller: String,
        issueDate: LocalDate,
        amount: Long,
        payment: DocumentPayment,
        currency: String = "PLN",
        kind: BuddyInvoiceKind = BuddyInvoiceKind.REGULAR,
        correctedKsefNumber: String? = null,
    ) =
        BuddyInvoice(
            ksefNumber = ksefNumber(number),
            invoiceNumber = invoiceNumber,
            sellerName = seller,
            sellerNip = "000000000${number % 10}",
            issueDate = issueDate,
            grossAmount = Money(amount),
            currency = currency,
            kind = kind,
            payment = payment,
            correctedKsefNumber = correctedKsefNumber,
        )

    private fun LocalDate.plusDays(days: Int): LocalDate = plus(days, DateTimeUnit.DAY)

    companion object {
        private const val SIMULATED_OFFSET = 100

        /** Stały numer, niezależny od daty: powtórny import tego samego dokumentu to duplikat. */
        fun ksefNumber(number: Int): String =
            "DEMO-0000000000-${number.toString().padStart(6, '0')}"
    }
}
