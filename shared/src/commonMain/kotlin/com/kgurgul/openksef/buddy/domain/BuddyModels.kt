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

import com.kgurgul.openksef.domain.money.Money
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

/** Rodzaj dokumentu; tylko [REGULAR] może automatycznie trafić do „Do zapłaty”. */
enum class BuddyInvoiceKind {
    REGULAR,
    CORRECTION,
    ADVANCE,
    SETTLEMENT,
}

/** Czy treść dokumentu (XML) jest dostępna. Brak XML nie oznacza braku terminu. */
enum class DocumentStatus {
    /** Dokument pobrany i odczytany. */
    LOADED,

    /** Znamy metadane z KSeF, czekamy na treść dokumentu. */
    PENDING,

    /** Pobranie treści się nie udało; można ponowić. */
    FETCH_FAILED,

    /** Treść jest, ale jej format nie jest obsługiwany albo jest uszkodzona. */
    UNSUPPORTED,
}

/** Niespójności danych płatności w dokumencie. */
enum class PaymentDataProblem {
    /** `TerminPlatnosci/Termin` nie jest poprawną datą. */
    INVALID_DUE_DATE,

    /** Sprzeczne znaczniki, np. `Zaplacono=1` razem ze `ZnacznikZaplatyCzesciowej=1`. */
    CONFLICTING_FLAGS,
}

/**
 * Dane płatności zadeklarowane przez wystawcę w dokumencie (`Fa/Platnosc`). Mówią, co stoi na
 * fakturze, a nie, czy przelew faktycznie wyszedł.
 *
 * @property dueDates wszystkie poprawne daty `TerminPlatnosci/Termin`, w kolejności z dokumentu
 * @property dueDescriptions opisy `TerminOpis` bez konkretnej daty
 * @property paidInFull `Zaplacono=1` albo `ZnacznikZaplatyCzesciowej=2`
 * @property partiallyPaid `ZnacznikZaplatyCzesciowej=1`
 * @property paymentDate data zapłaty podana na fakturze (`DataZaplaty`, przy ratach ostatnia)
 * @property partiallyPaidAmount suma `KwotaZaplatyCzesciowej`; nie jest saldem do zapłaty
 * @property problems niespójności wykryte w danych płatności
 */
data class DocumentPayment(
    val dueDates: List<LocalDate> = emptyList(),
    val dueDescriptions: List<String> = emptyList(),
    val paidInFull: Boolean = false,
    val partiallyPaid: Boolean = false,
    val paymentDate: LocalDate? = null,
    val partiallyPaidAmount: Money? = null,
    val problems: Set<PaymentDataProblem> = emptySet(),
) {
    /** Jedyny termin z dokumentu albo null, gdy terminu brak lub jest ich kilka różnych. */
    val singleDueDate: LocalDate?
        get() = dueDates.distinct().singleOrNull()
}

/**
 * Faktura zakupowa (rola nabywcy) w postaci potrzebnej Buddy'emu. Pochodzi ze źródła dokumentów
 * (KSeF albo lokalne demo) i nigdy nie zawiera decyzji użytkowniczki.
 *
 * @property ksefNumber numer KSeF; klucz deduplikacji przy ponownym imporcie
 */
data class BuddyInvoice(
    val ksefNumber: String,
    val invoiceNumber: String,
    val sellerName: String,
    val sellerNip: String,
    val issueDate: LocalDate,
    val grossAmount: Money,
    val currency: String,
    val kind: BuddyInvoiceKind = BuddyInvoiceKind.REGULAR,
    val payment: DocumentPayment = DocumentPayment(),
    /** Numer KSeF faktury korygowanej, gdy dokument jest korektą i powiązanie jest jednoznaczne. */
    val correctedKsefNumber: String? = null,
    val documentStatus: DocumentStatus = DocumentStatus.LOADED,
    /** Wersja parsera, który odczytał dokument; 0 dla danych spoza parsera. */
    val parserVersion: Int = 0,
)

/**
 * Faktura zapisana lokalnie. [localId] to losowy identyfikator techniczny, stabilny między
 * importami; tylko on trafia do nawigacji i powiadomień.
 */
data class StoredInvoice(val localId: String, val invoice: BuddyInvoice)

/**
 * Decyzje użytkowniczki zapisane tylko na tym telefonie, oddzielnie od dokumentu. Import nigdy ich
 * nie zmienia.
 *
 * @property markedPaidAt kiedy oznaczono fakturę jako zapłaconą; null, gdy nie oznaczono
 * @property customReminders własne przypomnienia (data i godzina w Warszawie), niezależne od reguł
 * @property autoRemindersOff wyłącza automatyczne przypomnienia tylko dla tej faktury
 * @property manualDueDate termin wybrany ręcznie dla dokumentu bez jednoznacznego terminu; służy
 *   tylko przypomnieniom „Sprawdź dokument”, nie zastępuje danych z dokumentu
 * @property ignoredAt kiedy fakturę zignorowano (gest w lewo); bez przypomnień, osobna sekcja
 */
/** Notatka do faktury: bez znaków sterujących, najwyżej [MAX_LENGTH] znaków. */
object InvoiceNote {
    const val MAX_LENGTH = 500

    fun clean(raw: String): String =
        raw.filter { it == '\n' || !it.isISOControl() }.take(MAX_LENGTH)
}

data class LocalDecision(
    val markedPaidAt: Instant? = null,
    val customReminders: List<LocalDateTime> = emptyList(),
    val autoRemindersOff: Boolean = false,
    val manualDueDate: LocalDate? = null,
    val ignoredAt: Instant? = null,
    /** Notatka użytkowniczki, np. „zapłacone przelewem 12.03”; zapisana tylko na telefonie. */
    val note: String = "",
) {
    val isMarkedPaid: Boolean
        get() = markedPaidAt != null

    val isIgnored: Boolean
        get() = ignoredAt != null
}

enum class BuddySection {
    OVERDUE,
    TO_PAY,
    TO_CHECK,
    PAID,
    /** Zignorowane przez użytkowniczkę: bez przypomnień, na dole listy. */
    IGNORED,
}

/** Skąd pochodzi status widoczny przy fakturze. */
enum class StatusSource {
    /** Użytkowniczka oznaczyła fakturę jako zapłaconą na tym telefonie. */
    MARKED_BY_USER,

    /** Wystawca zadeklarował w dokumencie pełną zapłatę. */
    DOCUMENT_PAID,

    /** Dokument ma jeden termin i nic nie mówi o zapłacie: „Brak potwierdzenia zapłaty”. */
    NO_PAYMENT_CONFIRMATION,

    /** Dokument wymaga ręcznego sprawdzenia, powód w [ReviewReason]. */
    NEEDS_REVIEW,

    /** Użytkowniczka zignorowała fakturę na tym telefonie. */
    IGNORED_BY_USER,
}

/** Dlaczego dokument trafił do „Do sprawdzenia”. */
enum class ReviewReason {
    NO_DUE_DATE,
    MULTIPLE_DUE_DATES,
    PARTIALLY_PAID,
    CORRECTION,
    ADVANCE_OR_SETTLEMENT,
    NON_POSITIVE_AMOUNT,
    INVALID_DUE_DATE,
    CONFLICTING_PAYMENT_FLAGS,
    AWAITING_DOCUMENT,
    DOCUMENT_FETCH_FAILED,
    UNSUPPORTED_FORMAT,
}

/**
 * Względne określenie terminu: „dzisiaj”, „za 3 dni”, „2 dni po terminie”. Liczone w dniach
 * kalendarzowych strefy Europe/Warsaw.
 */
sealed interface DueLabel {
    data object Today : DueLabel

    data class InDays(val days: Int) : DueLabel

    data class DaysOverdue(val days: Int) : DueLabel

    companion object {
        fun of(daysUntilDue: Int): DueLabel =
            when {
                daysUntilDue == 0 -> Today
                daysUntilDue > 0 -> InDays(daysUntilDue)
                else -> DaysOverdue(-daysUntilDue)
            }
    }
}

/**
 * Wynik klasyfikacji jednej faktury na dany dzień.
 *
 * @property documentDueDate termin z dokumentu, gdy jest dokładnie jeden
 * @property daysUntilDue dni do terminu z dokumentu (ujemne po terminie); null bez jednego terminu
 */
data class InvoiceAssessment(
    val stored: StoredInvoice,
    val decision: LocalDecision,
    val section: BuddySection,
    val statusSource: StatusSource,
    val reviewReason: ReviewReason?,
    val documentDueDate: LocalDate?,
    /** Najbliższe własne przypomnienie od dziś, jeśli jest. */
    val nextCustomReminder: LocalDateTime?,
    val daysUntilDue: Int?,
) {
    val localId: String
        get() = stored.localId

    val invoice: BuddyInvoice
        get() = stored.invoice

    val dueLabel: DueLabel?
        get() = daysUntilDue?.let(DueLabel::of)

    /**
     * Data, od której liczą się automatyczne przypomnienia: termin z dokumentu, a bez niego termin
     * wybrany ręcznie (wtedy tylko „Sprawdź dokument”).
     */
    val reminderBaseDate: LocalDate?
        get() = documentDueDate ?: decision.manualDueDate
}
