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

package com.kgurgul.openksef.buddy.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.kgurgul.openksef.buddy.domain.BuddyReminder
import com.kgurgul.openksef.buddy.domain.BuddySection
import com.kgurgul.openksef.buddy.domain.DueLabel
import com.kgurgul.openksef.buddy.domain.InvoiceAssessment
import com.kgurgul.openksef.buddy.domain.ReminderType
import com.kgurgul.openksef.buddy.domain.ReviewReason
import com.kgurgul.openksef.buddy.domain.StatusSource
import com.kgurgul.openksef.common.UiText
import com.kgurgul.openksef.domain.date.DateFormatter
import com.kgurgul.openksef.domain.money.Money
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import openksef.shared.generated.resources.Res
import openksef.shared.generated.resources.buddy_due_in_days
import openksef.shared.generated.resources.buddy_due_overdue_days
import openksef.shared.generated.resources.buddy_due_today
import openksef.shared.generated.resources.buddy_reason_advance
import openksef.shared.generated.resources.buddy_reason_awaiting_document
import openksef.shared.generated.resources.buddy_reason_conflicting
import openksef.shared.generated.resources.buddy_reason_correction
import openksef.shared.generated.resources.buddy_reason_fetch_failed
import openksef.shared.generated.resources.buddy_reason_invalid_due_date
import openksef.shared.generated.resources.buddy_reason_multiple_due_dates
import openksef.shared.generated.resources.buddy_reason_no_due_date
import openksef.shared.generated.resources.buddy_reason_non_positive
import openksef.shared.generated.resources.buddy_reason_partially_paid
import openksef.shared.generated.resources.buddy_reason_unsupported
import openksef.shared.generated.resources.buddy_reminder_at
import openksef.shared.generated.resources.buddy_reminder_before
import openksef.shared.generated.resources.buddy_reminder_check
import openksef.shared.generated.resources.buddy_reminder_custom
import openksef.shared.generated.resources.buddy_reminder_due_day
import openksef.shared.generated.resources.buddy_section_ignored
import openksef.shared.generated.resources.buddy_section_overdue
import openksef.shared.generated.resources.buddy_section_paid
import openksef.shared.generated.resources.buddy_section_to_check
import openksef.shared.generated.resources.buddy_section_to_pay
import openksef.shared.generated.resources.buddy_status_document_paid
import openksef.shared.generated.resources.buddy_status_ignored
import openksef.shared.generated.resources.buddy_status_marked_paid
import openksef.shared.generated.resources.buddy_status_no_confirmation
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Kwota z kodem waluty, np. „1 234,50 EUR”. Kwot w różnych walutach nigdy nie sumujemy. */
fun formatAmount(amount: Money, currency: String): String =
    "${amount.toFormattedString(currencyCode = currency, hideCurrencySymbol = true)} $currency"

fun formatDate(date: LocalDate): String = DateFormatter.format(date.toString())

/** Godzina w formacie 24-godzinnym, np. „09:05”. */
fun formatTime(time: LocalTime): String =
    "${time.hour.toString().padStart(2, '0')}:${time.minute.toString().padStart(2, '0')}"

@Composable
fun formatDateTime(at: LocalDateTime): String =
    stringResource(Res.string.buddy_reminder_at, formatDate(at.date), formatTime(at.time))

/** Np. „23.12.2026, 09:00 · 3 dni przed terminem” albo „… · Twoje przypomnienie”. */
@Composable
fun reminderText(reminder: BuddyReminder): String {
    val kind =
        when (reminder.type) {
            ReminderType.PAYMENT_UPCOMING ->
                pluralStringResource(
                    Res.plurals.buddy_reminder_before,
                    reminder.days,
                    reminder.days,
                )
            ReminderType.PAYMENT_DUE_TODAY -> stringResource(Res.string.buddy_reminder_due_day)
            ReminderType.PAYMENT_OVERDUE ->
                pluralStringResource(
                    Res.plurals.buddy_due_overdue_days,
                    reminder.days,
                    reminder.days,
                )
            ReminderType.CHECK_DOCUMENT -> stringResource(Res.string.buddy_reminder_check)
        }
    val parts = buildList {
        add(formatDateTime(reminder.at))
        if (reminder.isCustom) add(stringResource(Res.string.buddy_reminder_custom))
        add(kind)
    }
    return parts.joinToString(" · ")
}

@Composable
fun dueLabelText(label: DueLabel): String =
    when (label) {
        DueLabel.Today -> stringResource(Res.string.buddy_due_today)
        is DueLabel.InDays ->
            pluralStringResource(Res.plurals.buddy_due_in_days, label.days, label.days)
        is DueLabel.DaysOverdue ->
            pluralStringResource(Res.plurals.buddy_due_overdue_days, label.days, label.days)
    }

@Composable
fun sectionTitle(section: BuddySection): String =
    stringResource(
        when (section) {
            BuddySection.OVERDUE -> Res.string.buddy_section_overdue
            BuddySection.TO_PAY -> Res.string.buddy_section_to_pay
            BuddySection.TO_CHECK -> Res.string.buddy_section_to_check
            BuddySection.PAID -> Res.string.buddy_section_paid
            BuddySection.IGNORED -> Res.string.buddy_section_ignored
        }
    )

@Composable
fun sectionColor(section: BuddySection): Color =
    when (section) {
        BuddySection.OVERDUE -> MaterialTheme.colorScheme.error
        BuddySection.TO_PAY -> MaterialTheme.colorScheme.primary
        BuddySection.TO_CHECK -> MaterialTheme.colorScheme.tertiary
        BuddySection.PAID -> MaterialTheme.colorScheme.onSurfaceVariant
        BuddySection.IGNORED -> MaterialTheme.colorScheme.outline
    }

/** Krótki opis statusu: decyzja użytkowniczki, dane z faktury albo powód sprawdzenia. */
@Composable
fun statusText(assessment: InvoiceAssessment): String =
    stringResource(
        when (assessment.statusSource) {
            StatusSource.MARKED_BY_USER -> Res.string.buddy_status_marked_paid
            StatusSource.DOCUMENT_PAID -> Res.string.buddy_status_document_paid
            StatusSource.NO_PAYMENT_CONFIRMATION -> Res.string.buddy_status_no_confirmation
            StatusSource.IGNORED_BY_USER -> Res.string.buddy_status_ignored
            StatusSource.NEEDS_REVIEW ->
                when (assessment.reviewReason) {
                    ReviewReason.MULTIPLE_DUE_DATES -> Res.string.buddy_reason_multiple_due_dates
                    ReviewReason.PARTIALLY_PAID -> Res.string.buddy_reason_partially_paid
                    ReviewReason.CORRECTION -> Res.string.buddy_reason_correction
                    ReviewReason.ADVANCE_OR_SETTLEMENT -> Res.string.buddy_reason_advance
                    ReviewReason.NON_POSITIVE_AMOUNT -> Res.string.buddy_reason_non_positive
                    ReviewReason.INVALID_DUE_DATE -> Res.string.buddy_reason_invalid_due_date
                    ReviewReason.CONFLICTING_PAYMENT_FLAGS -> Res.string.buddy_reason_conflicting
                    ReviewReason.AWAITING_DOCUMENT -> Res.string.buddy_reason_awaiting_document
                    ReviewReason.DOCUMENT_FETCH_FAILED -> Res.string.buddy_reason_fetch_failed
                    ReviewReason.UNSUPPORTED_FORMAT -> Res.string.buddy_reason_unsupported
                    ReviewReason.NO_DUE_DATE,
                    null -> Res.string.buddy_reason_no_due_date
                }
        }
    )

/** Tekst komunikatu poza kompozycją, np. dla snackbara wywołanego zdarzeniem z ViewModelu. */
suspend fun UiText.resolve(): String =
    when (this) {
        is UiText.Raw -> value
        is UiText.Resource -> getString(resource, *args.toTypedArray())
    }
