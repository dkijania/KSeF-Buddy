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

import com.kgurgul.openksef.buddy.domain.BuddyInvoice
import com.kgurgul.openksef.buddy.domain.BuddyInvoiceKind
import com.kgurgul.openksef.buddy.domain.DocumentPayment
import com.kgurgul.openksef.buddy.domain.DocumentStatus
import com.kgurgul.openksef.buddy.domain.PaymentDataProblem
import com.kgurgul.openksef.domain.money.Money
import com.kgurgul.openksef.domain.pdf.MiniXml
import com.kgurgul.openksef.domain.pdf.XmlNode
import kotlinx.datetime.LocalDate

/**
 * Odczyt danych płatności z ustrukturyzowanej faktury KSeF FA(3) (oraz zgodnej w tym zakresie
 * FA(2)). Czyta drzewo XML, nie wizualizację PDF ani tekst wyrażeniami regularnymi.
 *
 * Bezpieczeństwo: limit rozmiaru ([MAX_XML_CHARS]) i głębokości ([MAX_DEPTH]), bez DTD, encji
 * zewnętrznych i odwołań do sieci; parsowanie jest liniowe względem rozmiaru. Prefiksy i domyślna
 * przestrzeń nazw są obsługiwane (nazwy lokalne).
 *
 * Treść XML nie jest nigdzie zapisywana; do magazynu trafiają tylko wybrane pola.
 */
object BuddyFaParser {

    /** Zmieniaj przy każdej zmianie reguł; zapisywane przy fakturze. */
    const val VERSION = 1

    const val MAX_XML_CHARS = 5_000_000
    const val MAX_DEPTH = 32

    /** Dlaczego dokumentu nie udało się odczytać. */
    enum class Failure {
        TOO_LARGE,
        MALFORMED,
        UNSUPPORTED_SCHEMA,
        MISSING_REQUIRED_FIELDS,
    }

    sealed interface Result {
        data class Parsed(val invoice: BuddyInvoice) : Result

        data class Failed(val failure: Failure) : Result
    }

    /** Odczytuje dokument o numerze [ksefNumber] (numer pochodzi z KSeF, nie z treści). */
    fun parse(xml: String, ksefNumber: String): Result {
        if (xml.length > MAX_XML_CHARS) return Result.Failed(Failure.TOO_LARGE)
        val root =
            try {
                MiniXml.parseStrict(xml, MAX_DEPTH)
            } catch (_: IllegalStateException) {
                return Result.Failed(Failure.MALFORMED)
            }
        if (root.name != "Faktura" || !isSupportedSchema(root.child("Naglowek"))) {
            return Result.Failed(Failure.UNSUPPORTED_SCHEMA)
        }
        val fa = root.child("Fa") ?: return Result.Failed(Failure.MISSING_REQUIRED_FIELDS)
        val issueDate =
            parseDate(fa.childText("P_1")) ?: return Result.Failed(Failure.MISSING_REQUIRED_FIELDS)
        val gross =
            parseAmount(fa.childText("P_15"))
                ?: return Result.Failed(Failure.MISSING_REQUIRED_FIELDS)
        val kind =
            kindOf(fa.childText("RodzajFaktury"))
                ?: return Result.Failed(Failure.UNSUPPORTED_SCHEMA)
        val seller = root.child("Podmiot1")?.child("DaneIdentyfikacyjne")
        val corrected =
            fa.children("DaneFaKorygowanej").mapNotNull { it.childText("NrKSeFFaKorygowanej") }

        return Result.Parsed(
            BuddyInvoice(
                ksefNumber = ksefNumber,
                invoiceNumber = fa.childText("P_2").orEmpty(),
                sellerName = seller?.childText("Nazwa").orEmpty(),
                sellerNip = seller?.childText("NIP").orEmpty(),
                issueDate = issueDate,
                grossAmount = gross,
                currency = fa.childText("KodWaluty") ?: "PLN",
                kind = kind,
                payment = parsePayment(fa.child("Platnosc")),
                // Powiązanie tylko, gdy jednoznaczne (dokładnie jedna faktura korygowana).
                correctedKsefNumber = corrected.distinct().singleOrNull(),
                documentStatus = DocumentStatus.LOADED,
                parserVersion = VERSION,
            )
        )
    }

    /**
     * Łączy metadane z KSeF z treścią dokumentu. Gdy treści nie da się odczytać, metadane zostają
     * (lista dalej działa), a status mówi „Nieobsługiwany format”.
     */
    fun applyDocument(metadata: BuddyInvoice, xml: String): BuddyInvoice =
        when (val result = parse(xml, metadata.ksefNumber)) {
            is Result.Parsed -> result.invoice
            is Result.Failed ->
                metadata.copy(
                    documentStatus = DocumentStatus.UNSUPPORTED,
                    parserVersion = VERSION,
                )
        }

    private fun isSupportedSchema(header: XmlNode?): Boolean {
        val code = header?.child("KodFormularza")?.attributes?.get("kodSystemowy") ?: return false
        val normalized = code.replace(" ", "").uppercase()
        return normalized == "FA(3)" || normalized == "FA(2)"
    }

    private fun kindOf(code: String?): BuddyInvoiceKind? =
        when (code) {
            null,
            "VAT",
            "UPR" -> BuddyInvoiceKind.REGULAR
            "KOR",
            "KOR_ZAL",
            "KOR_ROZ" -> BuddyInvoiceKind.CORRECTION
            "ZAL" -> BuddyInvoiceKind.ADVANCE
            "ROZ" -> BuddyInvoiceKind.SETTLEMENT
            else -> null
        }

    private fun parsePayment(node: XmlNode?): DocumentPayment {
        if (node == null) return DocumentPayment()
        val problems = mutableSetOf<PaymentDataProblem>()

        val paidFlag = node.childText("Zaplacono")
        val partialFlag = node.childText("ZnacznikZaplatyCzesciowej")
        if (paidFlag != null && paidFlag != "1") problems += PaymentDataProblem.CONFLICTING_FLAGS
        if (partialFlag != null && partialFlag != "1" && partialFlag != "2") {
            problems += PaymentDataProblem.CONFLICTING_FLAGS
        }
        if (paidFlag == "1" && partialFlag != null) problems += PaymentDataProblem.CONFLICTING_FLAGS

        val partials = node.children("ZaplataCzesciowa")
        val partialAmounts = partials.mapNotNull {
            parseAmount(it.childText("KwotaZaplatyCzesciowej"))
        }
        val partialDates = partials.mapNotNull { parseDate(it.childText("DataZaplatyCzesciowej")) }

        val dueDates = mutableListOf<LocalDate>()
        val descriptions = mutableListOf<String>()
        node.children("TerminPlatnosci").forEach { term ->
            val rawDate = term.childText("Termin")
            if (rawDate != null) {
                val date = parseDate(rawDate)
                if (date != null) {
                    dueDates += date
                } else {
                    problems += PaymentDataProblem.INVALID_DUE_DATE
                    descriptions += "Termin: $rawDate"
                }
            }
            describeTerm(term.child("TerminOpis"))?.let { descriptions += it }
        }

        return DocumentPayment(
            dueDates = dueDates,
            dueDescriptions = descriptions,
            paidInFull = paidFlag == "1" || partialFlag == "2",
            partiallyPaid = partialFlag == "1",
            paymentDate = parseDate(node.childText("DataZaplaty")) ?: partialDates.maxOrNull(),
            partiallyPaidAmount = partialAmounts.takeIf { it.isNotEmpty() }?.let { Money.sum(it) },
            problems = problems,
        )
    }

    /** FA(3): Ilosc, Jednostka, ZdarzeniePoczatkowe; FA(2): sam tekst. */
    private fun describeTerm(node: XmlNode?): String? {
        if (node == null) return null
        if (node.children.isEmpty()) return node.text.takeIf { it.isNotBlank() }
        val amount = node.childText("Ilosc")
        val unit = node.childText("Jednostka")
        val event = node.childText("ZdarzeniePoczatkowe")
        val period = listOfNotNull(amount, unit).joinToString(" ")
        return listOfNotNull(period.takeIf { it.isNotBlank() }, event?.let { "od: $it" })
            .joinToString(" ")
            .takeIf { it.isNotBlank() }
    }

    /**
     * Data w formacie RRRR-MM-DD, sprawdzana kalendarzowo (np. 29 lutego tylko w roku przestępnym).
     */
    internal fun parseDate(raw: String?): LocalDate? {
        val value = raw?.trim() ?: return null
        if (value.length != 10) return null
        return try {
            LocalDate.parse(value)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /** Kwota w formacie schematu: opcjonalny minus, cyfry, kropka i najwyżej 2 cyfry po niej. */
    internal fun parseAmount(raw: String?): Money? {
        val value = raw?.trim() ?: return null
        if (value.isEmpty()) return null
        val negative = value.startsWith('-')
        val digits = if (negative) value.drop(1) else value
        val parts = digits.split('.')
        if (parts.size > 2) return null
        val whole = parts[0]
        val fraction = parts.getOrElse(1) { "" }
        if (whole.isEmpty() || whole.length > 15 || !whole.all { it in '0'..'9' }) return null
        if (fraction.length > 2 || !fraction.all { it in '0'..'9' }) return null
        if (parts.size == 2 && fraction.isEmpty()) return null
        val minor = whole.toLong() * 100 + fraction.padEnd(2, '0').toLong()
        return Money.fromMinorUnits(if (negative) -minor else minor)
    }
}
