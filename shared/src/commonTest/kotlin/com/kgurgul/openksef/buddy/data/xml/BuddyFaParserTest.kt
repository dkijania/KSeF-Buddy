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

import com.kgurgul.openksef.buddy.TODAY
import com.kgurgul.openksef.buddy.data.xml.BuddyFaParser.Failure
import com.kgurgul.openksef.buddy.data.xml.BuddyFaParser.Result
import com.kgurgul.openksef.buddy.data.xml.Fa3Xml.invoice
import com.kgurgul.openksef.buddy.data.xml.Fa3Xml.korekta
import com.kgurgul.openksef.buddy.data.xml.Fa3Xml.platnosc
import com.kgurgul.openksef.buddy.data.xml.Fa3Xml.termin
import com.kgurgul.openksef.buddy.data.xml.Fa3Xml.terminOpis
import com.kgurgul.openksef.buddy.data.xml.Fa3Xml.zaplacono
import com.kgurgul.openksef.buddy.data.xml.Fa3Xml.zaplataCzesciowa
import com.kgurgul.openksef.buddy.domain.BuddyInvoice
import com.kgurgul.openksef.buddy.domain.BuddyInvoiceKind
import com.kgurgul.openksef.buddy.domain.DocumentStatus
import com.kgurgul.openksef.buddy.domain.PaymentDataProblem
import com.kgurgul.openksef.domain.money.Money
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class BuddyFaParserTest {

    private fun parsed(xml: String): BuddyInvoice {
        val result = BuddyFaParser.parse(xml, KSEF)
        assertIs<Result.Parsed>(result, "Oczekiwano poprawnego odczytu, jest $result")
        return result.invoice
    }

    private fun failure(xml: String): Failure {
        val result = BuddyFaParser.parse(xml, KSEF)
        assertIs<Result.Failed>(result)
        return result.failure
    }

    // --- Wiersze tabeli z planu (etap 2) ---

    @Test
    fun singleDueDate_isRead() {
        val invoice = parsed(invoice(platnosc(termin("2026-12-28"))))
        assertEquals(listOf(LocalDate(2026, 12, 28)), invoice.payment.dueDates)
        assertEquals(LocalDate(2026, 12, 28), invoice.payment.singleDueDate)
        assertFalse(invoice.payment.paidInFull)
        assertTrue(invoice.payment.problems.isEmpty())
    }

    @Test
    fun noPaymentSection_hasNoDueDate() {
        val invoice = parsed(invoice())
        assertTrue(invoice.payment.dueDates.isEmpty())
        assertTrue(invoice.payment.dueDescriptions.isEmpty())
    }

    @Test
    fun terminOpis_isKeptAsDescriptionWithoutDate() {
        val invoice = parsed(invoice(platnosc(terminOpis("14", "dni", "od dostawy"))))
        assertTrue(invoice.payment.dueDates.isEmpty())
        assertEquals(listOf("14 dni od: od dostawy"), invoice.payment.dueDescriptions)
    }

    @Test
    fun invalidDueDate_isReportedAsProblemNotGuessed() {
        val invoice = parsed(invoice(platnosc(termin("2026-02-30"))))
        assertTrue(invoice.payment.dueDates.isEmpty())
        assertEquals(setOf(PaymentDataProblem.INVALID_DUE_DATE), invoice.payment.problems)
    }

    @Test
    fun multipleDueDates_areAllKeptInDocumentOrder() {
        val invoice = parsed(invoice(platnosc(termin("2027-01-31"), termin("2026-12-31"))))
        assertEquals(
            listOf(LocalDate(2027, 1, 31), LocalDate(2026, 12, 31)),
            invoice.payment.dueDates,
        )
        assertNull(invoice.payment.singleDueDate)
    }

    @Test
    fun zaplacono_meansPaidInFullWithDate() {
        val invoice = parsed(invoice(platnosc(zaplacono("2026-12-02"))))
        assertTrue(invoice.payment.paidInFull)
        assertEquals(LocalDate(2026, 12, 2), invoice.payment.paymentDate)
    }

    @Test
    fun partialFlag2_meansPaidInFullByInstalments() {
        val invoice =
            parsed(
                invoice(
                    platnosc(
                        zaplataCzesciowa("2", "600.00" to "2026-12-02", "630.00" to "2026-12-05")
                    )
                )
            )
        assertTrue(invoice.payment.paidInFull)
        assertFalse(invoice.payment.partiallyPaid)
        assertEquals(LocalDate(2026, 12, 5), invoice.payment.paymentDate)
        assertEquals(Money.fromMinorUnits(123_000), invoice.payment.partiallyPaidAmount)
    }

    @Test
    fun partialFlag1_meansPartiallyPaid() {
        val invoice =
            parsed(
                invoice(
                    platnosc(
                        zaplataCzesciowa("1", "200.00" to "2026-12-02"),
                        termin("2026-12-28"),
                    )
                )
            )
        assertTrue(invoice.payment.partiallyPaid)
        assertFalse(invoice.payment.paidInFull)
        assertEquals(Money.fromMinorUnits(20_000), invoice.payment.partiallyPaidAmount)
    }

    @Test
    fun correction_isRecognisedWithUnambiguousLink() {
        val invoice =
            parsed(
                invoice(platnosc(termin("2026-12-28")), rodzaj = "KOR", extraFa = korekta("K-1"))
            )
        assertEquals(BuddyInvoiceKind.CORRECTION, invoice.kind)
        assertEquals("K-1", invoice.correctedKsefNumber)
    }

    @Test
    fun correctionOfSeveralInvoices_hasNoSingleLink() {
        val invoice = parsed(invoice(rodzaj = "KOR", extraFa = korekta("K-1") + korekta("K-2")))
        assertNull(invoice.correctedKsefNumber)
    }

    @Test
    fun advanceAndSettlement_areRecognised() {
        assertEquals(BuddyInvoiceKind.ADVANCE, parsed(invoice(rodzaj = "ZAL")).kind)
        assertEquals(BuddyInvoiceKind.SETTLEMENT, parsed(invoice(rodzaj = "ROZ")).kind)
        assertEquals(BuddyInvoiceKind.CORRECTION, parsed(invoice(rodzaj = "KOR_ZAL")).kind)
        assertEquals(BuddyInvoiceKind.REGULAR, parsed(invoice(rodzaj = "UPR")).kind)
    }

    @Test
    fun nonPositiveAmount_isReadAsIs() {
        assertEquals(Money.ZERO, parsed(invoice(p15 = "0.00")).grossAmount)
        assertEquals(Money.fromMinorUnits(-1050), parsed(invoice(p15 = "-10.50")).grossAmount)
    }

    @Test
    fun conflictingFlags_areReported() {
        val both = parsed(invoice(platnosc(zaplacono("2026-12-02"), zaplataCzesciowa("1"))))
        assertTrue(PaymentDataProblem.CONFLICTING_FLAGS in both.payment.problems)
        val unknown =
            parsed(invoice(platnosc("<ZnacznikZaplatyCzesciowej>3</ZnacznikZaplatyCzesciowej>")))
        assertTrue(PaymentDataProblem.CONFLICTING_FLAGS in unknown.payment.problems)
    }

    @Test
    fun parseError_keepsMetadataAsUnsupportedFormat() {
        val metadata = metadata()
        val result = BuddyFaParser.applyDocument(metadata, "<Faktura><Fa>")
        assertEquals(DocumentStatus.UNSUPPORTED, result.documentStatus)
        assertEquals(metadata.invoiceNumber, result.invoiceNumber)
        assertEquals(metadata.grossAmount, result.grossAmount)
    }

    @Test
    fun applyDocument_replacesMetadataWithDocumentData() {
        val result =
            BuddyFaParser.applyDocument(metadata(), invoice(platnosc(termin("2026-12-28"))))
        assertEquals(DocumentStatus.LOADED, result.documentStatus)
        assertEquals(BuddyFaParser.VERSION, result.parserVersion)
        assertEquals(KSEF, result.ksefNumber)
        assertEquals(LocalDate(2026, 12, 28), result.payment.singleDueDate)
        assertEquals("Fikcyjny Dostawca & Syn", result.sellerName)
        assertEquals("1111111111", result.sellerNip)
    }

    // --- Przestrzenie nazw ---

    @Test
    fun prefixedNamespace_isReadLikeDefaultNamespace() {
        val plain =
            parsed(
                invoice(
                    platnosc(termin("2026-12-28"), zaplataCzesciowa("1", "1.00" to "2026-12-01"))
                )
            )
        val prefixed =
            parsed(
                invoice(
                    platnosc(termin("2026-12-28"), zaplataCzesciowa("1", "1.00" to "2026-12-01")),
                    prefix = "tns",
                )
            )
        assertEquals(plain, prefixed)
    }

    // --- Przypadki brzegowe ---

    @Test
    fun leapDay_isValidOnlyInLeapYear() {
        assertEquals(
            LocalDate(2028, 2, 29),
            parsed(invoice(platnosc(termin("2028-02-29")))).payment.singleDueDate,
        )
        assertTrue(
            PaymentDataProblem.INVALID_DUE_DATE in
                parsed(invoice(platnosc(termin("2027-02-29")))).payment.problems
        )
    }

    @Test
    fun dateWithTimeOrOddFormat_isNotAccepted() {
        for (raw in listOf("2026-12-28T00:00:00", "28.12.2026", "2026-1-5", "")) {
            val payment = parsed(invoice(platnosc(termin(raw)))).payment
            assertTrue(payment.dueDates.isEmpty(), raw)
        }
    }

    @Test
    fun euroInvoice_keepsCurrency() {
        val invoice = parsed(invoice(platnosc(termin("2026-12-28")), waluta = "EUR", p15 = "99.99"))
        assertEquals("EUR", invoice.currency)
        assertEquals(Money.fromMinorUnits(9_999), invoice.grossAmount)
    }

    @Test
    fun invalidAmount_failsInsteadOfGuessing() {
        assertEquals(Failure.MISSING_REQUIRED_FIELDS, failure(invoice(p15 = "1 230,00")))
        assertEquals(Failure.MISSING_REQUIRED_FIELDS, failure(invoice(p15 = "12.345")))
        assertEquals(Failure.MISSING_REQUIRED_FIELDS, failure(invoice(p15 = "1e3")))
    }

    @Test
    fun malformedXml_fails() {
        assertEquals(Failure.MALFORMED, failure("<Faktura><Fa></Faktura>"))
        assertEquals(Failure.MALFORMED, failure("<Faktura>"))
        assertEquals(Failure.MALFORMED, failure("nie xml"))
        assertEquals(Failure.MALFORMED, failure(invoice() + "<Faktura/>"))
        assertEquals(Failure.MALFORMED, failure("<Faktura><!-- bez końca"))
        // Liczba znaczników się zgadza, ale nazwy nie: tryb ścisły odrzuca.
        val mismatched = invoice(platnosc(termin("2026-12-28"))).replace("</Platnosc>", "</Inny>")
        assertEquals(Failure.MALFORMED, failure(mismatched))
    }

    @Test
    fun dtdAndEntityDeclarations_areRejected() {
        val xxe =
            "<?xml version=\"1.0\"?><!DOCTYPE Faktura [<!ENTITY x SYSTEM \"file:///etc/passwd\">]>" +
                invoice().substringAfter("?>")
        assertEquals(Failure.MALFORMED, failure(xxe))
        val externalDtd =
            "<?xml version=\"1.0\"?><!DOCTYPE Faktura SYSTEM \"http://example.invalid/fa.dtd\">" +
                invoice().substringAfter("?>")
        assertEquals(Failure.MALFORMED, failure(externalDtd))
        val unknownEntity = invoice(platnosc(termin("2026-12-28"))).replace("FV/TEST/1", "&x;")
        assertEquals("&x;", parsed(unknownEntity).invoiceNumber)
    }

    @Test
    fun deepNesting_isRejected() {
        val deep =
            "<Faktura>" +
                "<a>".repeat(BuddyFaParser.MAX_DEPTH) +
                "</a>".repeat(BuddyFaParser.MAX_DEPTH) +
                "</Faktura>"
        assertEquals(Failure.MALFORMED, failure(deep))
    }

    @Test
    fun oversizedDocument_isRejectedBeforeParsing() {
        val big =
            invoice(
                extraFa =
                    "<DodatkowyOpis>" + "x".repeat(BuddyFaParser.MAX_XML_CHARS) + "</DodatkowyOpis>"
            )
        assertEquals(Failure.TOO_LARGE, failure(big))
    }

    @Test
    fun otherSchemaOrRoot_isUnsupported() {
        assertEquals(Failure.UNSUPPORTED_SCHEMA, failure(invoice(kodSystemowy = "FA_RR (1)")))
        assertEquals(Failure.UNSUPPORTED_SCHEMA, failure("<Inny><Fa/></Inny>"))
        assertEquals(Failure.UNSUPPORTED_SCHEMA, failure(invoice(rodzaj = "NOWY")))
        assertEquals(LocalDate(2026, 12, 1), parsed(invoice(kodSystemowy = "FA (2)")).issueDate)
    }

    @Test
    fun missingIssueDateOrFa_isMissingRequiredFields() {
        assertEquals(Failure.MISSING_REQUIRED_FIELDS, failure(invoice(p1 = "")))
        val full = invoice()
        val noFa = full.substringBefore("<Fa>") + full.substringAfter("</Fa>")
        assertEquals(Failure.MISSING_REQUIRED_FIELDS, failure(noFa))
    }

    @Test
    fun legacyMiniXml_isStillLenient() {
        // Upstream PDF korzysta z trybu pobłażliwego; tryb ścisły go nie zmienia.
        val doc =
            com.kgurgul.openksef.domain.pdf.InvoiceXmlParser.parse(
                "<Faktura><Fa><P_2>X</P_2></Fa></Inna>"
            )
        assertEquals("X", doc.invoiceNumber)
    }

    private fun metadata() =
        BuddyInvoice(
            ksefNumber = KSEF,
            invoiceNumber = "FV/META/1",
            sellerName = "Z metadanych",
            sellerNip = "1111111111",
            issueDate = TODAY,
            grossAmount = Money.fromMinorUnits(10_000),
            currency = "PLN",
            documentStatus = DocumentStatus.PENDING,
        )

    private companion object {
        const val KSEF = "1111111111-20261201-0000AA-00"
    }
}
