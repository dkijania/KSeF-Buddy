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
import com.kgurgul.openksef.buddy.data.xml.BuddyFaParser
import com.kgurgul.openksef.buddy.domain.BuddyCalendar
import com.kgurgul.openksef.buddy.domain.BuddyInvoice
import com.kgurgul.openksef.buddy.domain.DocumentStatus
import com.kgurgul.openksef.domain.money.Money
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/**
 * Fikcyjne faktury zakupowe tylko dla buildu debug. Każda powstaje z syntetycznego XML FA(3) i
 * przechodzi przez ten sam parser co dokumenty z KSeF, więc demo pokazuje wszystkie reguły etapu 2.
 * Daty liczone względem „dziś” w Warszawie z wstrzykniętego zegara. Nazwy, NIP-y i numery są
 * wymyślone i celowo nierealne (NIP-y z samych zer). Plik leży w `src/debug`, więc nie trafia do
 * release.
 */
class DemoInvoiceSource(private val calendar: BuddyCalendar) :
    BuddyInvoiceSource, BuddyDebugActions {

    override val isSampleData: Boolean = true

    override val profile: BuddyProfile = BuddyProfile.DEMO

    private val simulatedCount = MutableStateFlow(0)

    override suspend fun fetchReceivedInvoices(): List<BuddyInvoice> {
        val today = calendar.today()
        return (baseInvoices(today) + (1..simulatedCount.value).map { simulatedInvoice(it, today) })
            .map { it.toInvoice() }
    }

    override fun addSimulatedInvoice() {
        simulatedCount.update { it + 1 }
    }

    /** Metadane jak z listy KSeF i treść dokumentu (XML albo uszkodzony tekst). */
    private data class DemoDocument(
        val number: Int,
        val invoiceNumber: String,
        val seller: String,
        val issueDate: LocalDate,
        val amount: Long,
        val platnosc: String,
        val currency: String = "PLN",
        val rodzaj: String = "VAT",
        val correctedKsefNumber: String? = null,
        val brokenContent: Boolean = false,
    ) {
        fun toInvoice(): BuddyInvoice {
            val metadata =
                BuddyInvoice(
                    ksefNumber = ksefNumber(number),
                    invoiceNumber = invoiceNumber,
                    sellerName = seller,
                    sellerNip = nip(number),
                    issueDate = issueDate,
                    grossAmount = Money(amount),
                    currency = currency,
                    documentStatus = DocumentStatus.PENDING,
                )
            val content = if (brokenContent) "<Faktura><Fa><P_2>uszkodzony" else xml()
            return BuddyFaParser.applyDocument(metadata, content)
        }

        private fun xml(): String {
            val correction =
                correctedKsefNumber
                    ?.let {
                        "<DaneFaKorygowanej><DataWystFaKorygowanej>$issueDate</DataWystFaKorygowanej>" +
                            "<NrFaKorygowanej>DEMO</NrFaKorygowanej><NrKSeF>1</NrKSeF>" +
                            "<NrKSeFFaKorygowanej>$it</NrKSeFFaKorygowanej></DaneFaKorygowanej>"
                    }
                    .orEmpty()
            return """<?xml version="1.0" encoding="UTF-8"?>
<Faktura xmlns="http://crd.gov.pl/wzor/2025/06/25/13775/">
<Naglowek><KodFormularza kodSystemowy="FA (3)" wersjaSchemy="1-0E">FA</KodFormularza>
<WariantFormularza>3</WariantFormularza></Naglowek>
<Podmiot1><DaneIdentyfikacyjne><NIP>${nip(number)}</NIP><Nazwa>$seller</Nazwa></DaneIdentyfikacyjne></Podmiot1>
<Podmiot2><DaneIdentyfikacyjne><NIP>0000000000</NIP><Nazwa>Nabywca Demo</Nazwa></DaneIdentyfikacyjne></Podmiot2>
<Fa><KodWaluty>$currency</KodWaluty><P_1>$issueDate</P_1><P_2>$invoiceNumber</P_2>
<P_15>${Money(amount).toPlainString()}</P_15><RodzajFaktury>$rodzaj</RodzajFaktury>
$correction<Platnosc>$platnosc</Platnosc></Fa>
</Faktura>"""
        }
    }

    private fun baseInvoices(today: LocalDate): List<DemoDocument> =
        listOf(
            DemoDocument(
                number = 1,
                invoiceNumber = "FV/2026/12/014",
                seller = "Biuro Rachunkowe Przykład Sp. z o.o.",
                issueDate = today.plusDays(-16),
                amount = 1_230_00,
                platnosc = termin(today.plusDays(-2)),
            ),
            DemoDocument(
                number = 2,
                invoiceNumber = "118/12/2026",
                seller = "Hurtownia Papiernicza Demo",
                issueDate = today.plusDays(-7),
                amount = 456_78,
                platnosc = termin(today),
            ),
            DemoDocument(
                number = 3,
                invoiceNumber = "E/2026/0042",
                seller = "Energia Testowa S.A.",
                issueDate = today.plusDays(-4),
                amount = 3_210_55,
                platnosc = termin(today.plusDays(3)),
            ),
            DemoDocument(
                number = 4,
                invoiceNumber = "SK/77/2026",
                seller = "Serwis Komputerowy Fikcja",
                issueDate = today.plusDays(-3),
                amount = 199_00,
                platnosc = "<FormaPlatnosci>6</FormaPlatnosci>",
            ),
            DemoDocument(
                number = 5,
                invoiceNumber = "DW-2026-311",
                seller = "Drukarnia Wzorcowa",
                issueDate = today.plusDays(-10),
                amount = 89_90,
                platnosc =
                    "<Zaplacono>1</Zaplacono><DataZaplaty>${today.plusDays(-10)}</DataZaplaty>",
            ),
            DemoDocument(
                number = 6,
                invoiceNumber = "KOR/2026/12/002",
                seller = "Biuro Rachunkowe Przykład Sp. z o.o.",
                issueDate = today.plusDays(-1),
                amount = -246_00,
                rodzaj = "KOR",
                platnosc = termin(today.plusDays(12)),
                correctedKsefNumber = ksefNumber(1),
            ),
            DemoDocument(
                number = 7,
                invoiceNumber = "INV-2026-1207",
                seller = "Software Example GmbH",
                issueDate = today.plusDays(-5),
                amount = 120_00,
                currency = "EUR",
                platnosc = termin(today.plusDays(10)),
            ),
            // Etap 2: raty z dwoma terminami (podane w odwrotnej kolejności).
            DemoDocument(
                number = 8,
                invoiceNumber = "TR/12/2026/5",
                seller = "Transport Próbny",
                issueDate = today.plusDays(-2),
                amount = 2_400_00,
                platnosc = termin(today.plusDays(30)) + termin(today.plusDays(5)),
            ),
            // Etap 2: zapłata częściowa (ZnacznikZaplatyCzesciowej=1).
            DemoDocument(
                number = 9,
                invoiceNumber = "MT/2026/88",
                seller = "Meble Testowe",
                issueDate = today.plusDays(-6),
                amount = 2_000_00,
                platnosc =
                    "<ZnacznikZaplatyCzesciowej>1</ZnacznikZaplatyCzesciowej>" +
                        "<ZaplataCzesciowa><KwotaZaplatyCzesciowej>500.00</KwotaZaplatyCzesciowej>" +
                        "<DataZaplatyCzesciowej>${today.plusDays(-6)}</DataZaplatyCzesciowej>" +
                        "</ZaplataCzesciowa>" +
                        termin(today.plusDays(8)),
            ),
            // Etap 2: termin opisowy bez daty.
            DemoDocument(
                number = 10,
                invoiceNumber = "UP/2026/12/1",
                seller = "Usługi Przykładowe",
                issueDate = today.plusDays(-1),
                amount = 615_00,
                platnosc =
                    "<TerminPlatnosci><TerminOpis><Ilosc>14</Ilosc><Jednostka>dni</Jednostka>" +
                        "<ZdarzeniePoczatkowe>doręczenia faktury</ZdarzeniePoczatkowe>" +
                        "</TerminOpis></TerminPlatnosci>",
            ),
            // Etap 2: dokument, którego nie da się odczytać; metadane zostają na liście.
            DemoDocument(
                number = 11,
                invoiceNumber = "XX/2026/1",
                seller = "Dostawca Nieczytelny",
                issueDate = today.plusDays(-2),
                amount = 50_00,
                platnosc = "",
                brokenContent = true,
            ),
        )

    private fun simulatedInvoice(index: Int, today: LocalDate): DemoDocument =
        DemoDocument(
            number = SIMULATED_OFFSET + index,
            invoiceNumber = "SYM/$index/2026",
            seller = "Nowy Dostawca Demo $index",
            issueDate = today,
            amount = 100_00L * index + 99,
            platnosc = termin(today.plusDays(7)),
        )

    private fun termin(date: LocalDate): String =
        "<TerminPlatnosci><Termin>$date</Termin></TerminPlatnosci>"

    private fun LocalDate.plusDays(days: Int): LocalDate = plus(days, DateTimeUnit.DAY)

    companion object {
        private const val SIMULATED_OFFSET = 100

        /** Stały numer, niezależny od daty: powtórny import tego samego dokumentu to duplikat. */
        fun ksefNumber(number: Int): String =
            "DEMO-0000000000-${number.toString().padStart(6, '0')}"

        private fun nip(number: Int): String = "000000000${number % 10}"
    }
}
