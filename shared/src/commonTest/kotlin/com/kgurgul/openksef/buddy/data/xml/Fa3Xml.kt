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

/**
 * Syntetyczne faktury FA(3) do testów: struktura zgodna ze schematem w zakresie, który czyta
 * parser. Wszystkie dane są fikcyjne.
 */
object Fa3Xml {
    const val FA3_NAMESPACE = "http://crd.gov.pl/wzor/2025/06/25/13775/"

    /**
     * @param prefix gdy podany, elementy mają prefiks przestrzeni nazw (np. `tns:Fa`) zamiast
     *   przestrzeni domyślnej
     */
    fun invoice(
        platnosc: String = "",
        rodzaj: String = "VAT",
        p15: String = "1230.00",
        waluta: String = "PLN",
        p1: String = "2026-12-01",
        kodSystemowy: String = "FA (3)",
        extraFa: String = "",
        prefix: String? = null,
    ): String {
        fun t(name: String) = if (prefix == null) name else "$prefix:$name"
        val ns =
            if (prefix == null) "xmlns=\"$FA3_NAMESPACE\"" else "xmlns:$prefix=\"$FA3_NAMESPACE\""
        val body =
            """
            <${t("Naglowek")}>
              <${t("KodFormularza")} kodSystemowy="$kodSystemowy" wersjaSchemy="1-0E">FA</${t("KodFormularza")}>
              <${t("WariantFormularza")}>3</${t("WariantFormularza")}>
              <${t("DataWytworzeniaFa")}>2026-12-01T10:00:00Z</${t("DataWytworzeniaFa")}>
            </${t("Naglowek")}>
            <${t("Podmiot1")}>
              <${t("DaneIdentyfikacyjne")}>
                <${t("NIP")}>1111111111</${t("NIP")}>
                <${t("Nazwa")}>Fikcyjny Dostawca &amp; Syn</${t("Nazwa")}>
              </${t("DaneIdentyfikacyjne")}>
            </${t("Podmiot1")}>
            <${t("Podmiot2")}>
              <${t("DaneIdentyfikacyjne")}>
                <${t("NIP")}>2222222222</${t("NIP")}>
                <${t("Nazwa")}>Fikcyjny Nabywca</${t("Nazwa")}>
              </${t("DaneIdentyfikacyjne")}>
            </${t("Podmiot2")}>
            <${t("Fa")}>
              <${t("KodWaluty")}>$waluta</${t("KodWaluty")}>
              <${t("P_1")}>$p1</${t("P_1")}>
              <${t("P_2")}>FV/TEST/1</${t("P_2")}>
              <${t("P_15")}>$p15</${t("P_15")}>
              <${t("RodzajFaktury")}>$rodzaj</${t("RodzajFaktury")}>
              ${prefixed(extraFa, prefix)}
              ${prefixed(platnosc, prefix)}
            </${t("Fa")}>
            """
                .trimIndent()
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<${t("Faktura")} $ns>\n$body\n</${t("Faktura")}>"
    }

    /**
     * Dodaje prefiks do znaczników fragmentu (fragmenty testowe nie mają atrybutów ani tekstu z
     * `<`).
     */
    private fun prefixed(fragment: String, prefix: String?): String =
        if (prefix == null) fragment
        else
            fragment
                .replace("</", "\u0000")
                .replace("<", "<$prefix:")
                .replace("\u0000", "</$prefix:")

    fun platnosc(vararg parts: String): String = "<Platnosc>${parts.joinToString("")}</Platnosc>"

    fun termin(date: String): String = "<TerminPlatnosci><Termin>$date</Termin></TerminPlatnosci>"

    fun terminOpis(ilosc: String, jednostka: String, zdarzenie: String): String =
        "<TerminPlatnosci><TerminOpis><Ilosc>$ilosc</Ilosc><Jednostka>$jednostka</Jednostka>" +
            "<ZdarzeniePoczatkowe>$zdarzenie</ZdarzeniePoczatkowe></TerminOpis></TerminPlatnosci>"

    fun zaplacono(date: String): String = "<Zaplacono>1</Zaplacono><DataZaplaty>$date</DataZaplaty>"

    fun zaplataCzesciowa(znacznik: String, vararg payments: Pair<String, String>): String =
        "<ZnacznikZaplatyCzesciowej>$znacznik</ZnacznikZaplatyCzesciowej>" +
            payments.joinToString("") { (amount, date) ->
                "<ZaplataCzesciowa><KwotaZaplatyCzesciowej>$amount</KwotaZaplatyCzesciowej>" +
                    "<DataZaplatyCzesciowej>$date</DataZaplatyCzesciowej></ZaplataCzesciowa>"
            }

    fun korekta(nrKsef: String): String =
        "<DaneFaKorygowanej><DataWystFaKorygowanej>2026-11-01</DataWystFaKorygowanej>" +
            "<NrFaKorygowanej>FV/TEST/0</NrFaKorygowanej><NrKSeF>1</NrKSeF>" +
            "<NrKSeFFaKorygowanej>$nrKsef</NrKSeFFaKorygowanej></DaneFaKorygowanej>"
}
