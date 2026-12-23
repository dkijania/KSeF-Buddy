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

package com.kgurgul.openksef.buddy.data.db

import com.kgurgul.openksef.buddy.data.BuddyStorageUnavailableException
import com.kgurgul.openksef.buddy.domain.BuddyInvoice
import com.kgurgul.openksef.buddy.domain.BuddyInvoiceKind
import com.kgurgul.openksef.buddy.domain.DocumentPayment
import com.kgurgul.openksef.buddy.domain.DocumentStatus
import com.kgurgul.openksef.buddy.domain.LocalDecision
import com.kgurgul.openksef.buddy.domain.OverdueRepeat
import com.kgurgul.openksef.buddy.domain.PaymentDataProblem
import com.kgurgul.openksef.buddy.domain.ReminderSettings
import com.kgurgul.openksef.domain.money.Money
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/*
 * Ładunki zapisywane w bazie. Pola mają krótkie, stabilne nazwy niezależne od modelu domeny, a [v]
 * pozwala w przyszłości rozpoznać starszy format bez destrukcyjnej migracji.
 */

internal const val PAYLOAD_VERSION = 1

internal val BuddyJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

@Serializable
internal data class InvoicePayload(
    val v: Int = PAYLOAD_VERSION,
    val ksefNumber: String,
    val invoiceNumber: String,
    val sellerName: String,
    val sellerNip: String,
    val issueDate: String,
    val grossMinor: Long,
    val currency: String,
    val kind: String,
    val dueDates: List<String> = emptyList(),
    val dueDescriptions: List<String> = emptyList(),
    val paidInFull: Boolean = false,
    val partiallyPaid: Boolean = false,
    val paymentDate: String? = null,
    val correctedKsefNumber: String? = null,
    val partiallyPaidMinor: Long? = null,
    val problems: List<String> = emptyList(),
    val documentStatus: String = "LOADED",
    val parserVersion: Int = 0,
)

@Serializable
internal data class DecisionPayload(
    val v: Int = PAYLOAD_VERSION,
    val markedPaidAt: String? = null,
    val customReminders: List<String> = emptyList(),
    val autoRemindersOff: Boolean = false,
    val manualDueDate: String? = null,
    val ignoredAt: String? = null,
    val note: String = "",
)

/** Rozszerzony stan synchronizacji (kolumna `details`). */
@Serializable
internal data class SyncDetailsPayload(
    val cursor: String? = null,
    val historyFrom: String? = null,
    val historyRequestedFrom: String? = null,
    val initialReviewPending: Boolean = false,
    val problem: String? = null,
    /** Chwile pobrań XML z ostatniej godziny (epoch ms). */
    val documentFetches: List<Long> = emptyList(),
)

@Serializable
internal data class SettingsPayload(
    val v: Int = PAYLOAD_VERSION,
    val enabled: Boolean,
    val time: String,
    val daysBefore: List<Int>,
    val onDueDay: Boolean,
    val overdueRepeat: String,
    val remindToCheck: Boolean,
)

internal fun BuddyInvoice.toPayload() =
    InvoicePayload(
        ksefNumber = ksefNumber,
        invoiceNumber = invoiceNumber,
        sellerName = sellerName,
        sellerNip = sellerNip,
        issueDate = issueDate.toString(),
        grossMinor = grossAmount.minorUnits,
        currency = currency,
        kind = kind.name,
        dueDates = payment.dueDates.map { it.toString() },
        dueDescriptions = payment.dueDescriptions,
        paidInFull = payment.paidInFull,
        partiallyPaid = payment.partiallyPaid,
        paymentDate = payment.paymentDate?.toString(),
        correctedKsefNumber = correctedKsefNumber,
        partiallyPaidMinor = payment.partiallyPaidAmount?.minorUnits,
        problems = payment.problems.map { it.name }.sorted(),
        documentStatus = documentStatus.name,
        parserVersion = parserVersion,
    )

internal fun InvoicePayload.toDomain() =
    BuddyInvoice(
        ksefNumber = ksefNumber,
        invoiceNumber = invoiceNumber,
        sellerName = sellerName,
        sellerNip = sellerNip,
        issueDate = LocalDate.parse(issueDate),
        grossAmount = Money(grossMinor),
        currency = currency,
        // Nieznany rodzaj z nowszej wersji: bezpieczniej „do sprawdzenia” niż „zwykła”.
        kind =
            BuddyInvoiceKind.entries.firstOrNull { it.name == kind } ?: BuddyInvoiceKind.SETTLEMENT,
        payment =
            DocumentPayment(
                dueDates = dueDates.map(LocalDate::parse),
                dueDescriptions = dueDescriptions,
                paidInFull = paidInFull,
                partiallyPaid = partiallyPaid,
                paymentDate = paymentDate?.let(LocalDate::parse),
                partiallyPaidAmount = partiallyPaidMinor?.let(::Money),
                // Nieznany problem z nowszej wersji: traktujemy jak sprzeczne dane.
                problems =
                    problems
                        .map { name ->
                            PaymentDataProblem.entries.firstOrNull { it.name == name }
                                ?: PaymentDataProblem.CONFLICTING_FLAGS
                        }
                        .toSet(),
            ),
        correctedKsefNumber = correctedKsefNumber,
        documentStatus =
            DocumentStatus.entries.firstOrNull { it.name == documentStatus }
                ?: DocumentStatus.UNSUPPORTED,
        parserVersion = parserVersion,
    )

internal fun LocalDecision.toPayload() =
    DecisionPayload(
        markedPaidAt = markedPaidAt?.toString(),
        customReminders = customReminders.map { it.toString() },
        autoRemindersOff = autoRemindersOff,
        manualDueDate = manualDueDate?.toString(),
        ignoredAt = ignoredAt?.toString(),
        note = note,
    )

internal fun DecisionPayload.toDomain() =
    LocalDecision(
        markedPaidAt = markedPaidAt?.let(Instant::parse),
        customReminders = customReminders.map(LocalDateTime::parse),
        autoRemindersOff = autoRemindersOff,
        manualDueDate = manualDueDate?.let(LocalDate::parse),
        ignoredAt = ignoredAt?.let(Instant::parse),
        note = note,
    )

internal fun ReminderSettings.toPayload() =
    SettingsPayload(
        enabled = enabled,
        time = time.toString(),
        daysBefore = daysBefore.sorted(),
        onDueDay = onDueDay,
        overdueRepeat = overdueRepeat.name,
        remindToCheck = remindToCheck,
    )

internal fun SettingsPayload.toDomain() =
    ReminderSettings(
        enabled = enabled,
        time = LocalTime.parse(time),
        daysBefore = daysBefore.toSet(),
        onDueDay = onDueDay,
        overdueRepeat =
            OverdueRepeat.entries.firstOrNull { it.name == overdueRepeat } ?: OverdueRepeat.DAILY,
        remindToCheck = remindToCheck,
    )

/** Błąd formatu traktujemy jak niedostępne dane: bez kasowania i bez zgadywania. */
internal inline fun <T> decodeOrUnavailable(block: () -> T): T =
    try {
        block()
    } catch (e: BuddyStorageUnavailableException) {
        throw e
    } catch (e: Exception) {
        throw BuddyStorageUnavailableException(e)
    }
