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

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus

/** Rodzaj przypomnienia. Dokumentów do sprawdzenia nigdy nie opisujemy jako zaległości. */
enum class ReminderType {
    PAYMENT_UPCOMING,
    PAYMENT_DUE_TODAY,
    PAYMENT_OVERDUE,
    CHECK_DOCUMENT,
}

/**
 * Jedno zaplanowane przypomnienie faktury.
 *
 * @property at data i godzina w Warszawie
 * @property days dni do terminu (dodatnie), 0 w dniu terminu, dni po terminie (dodatnie) dla
 *   [ReminderType.PAYMENT_OVERDUE]; 0 dla [ReminderType.CHECK_DOCUMENT]
 * @property isCustom true dla przypomnienia ustawionego ręcznie dla tej faktury
 */
data class BuddyReminder(
    val localId: String,
    val at: LocalDateTime,
    val type: ReminderType,
    val days: Int,
    val isCustom: Boolean = false,
)

/**
 * Wylicza przypomnienia z [ReminderSettings] i decyzji lokalnej. Zapłacone i zignorowane faktury
 * nie dostają żadnych przypomnień, także własnych. Reguły automatyczne liczą się od terminu z
 * dokumentu; faktura bez jednego terminu przypomina własnymi przypomnieniami albo od terminu
 * wybranego ręcznie, zawsze jako „Sprawdź dokument”.
 */
class ReminderPlanner {

    /** Przypomnienia faktury w danym dniu, posortowane po godzinie. */
    fun remindersOn(
        assessment: InvoiceAssessment,
        settings: ReminderSettings,
        date: LocalDate,
    ): List<BuddyReminder> {
        if (assessment.section == BuddySection.PAID || assessment.section == BuddySection.IGNORED) {
            return emptyList()
        }
        val custom =
            assessment.decision.customReminders
                .filter { it.date == date }
                .map { reminder(assessment, it, isCustom = true) }
        val automatic =
            if (isAutomaticOn(assessment, settings, date)) {
                listOf(reminder(assessment, date.atTime(settings.time), isCustom = false))
            } else {
                emptyList()
            }
        return (automatic + custom).distinctBy { it.at }.sortedBy { it.at }
    }

    /** Najbliższe przypomnienia od [from] włącznie, w horyzoncie [horizonDays] dni. */
    fun upcoming(
        assessments: List<InvoiceAssessment>,
        settings: ReminderSettings,
        from: LocalDateTime,
        horizonDays: Int = DEFAULT_HORIZON_DAYS,
    ): List<BuddyReminder> =
        (0..horizonDays)
            .flatMap { offset ->
                val date = from.date.plus(offset, DateTimeUnit.DAY)
                assessments.flatMap { remindersOn(it, settings, date) }
            }
            .filter { it.at >= from }
            .sortedWith(compareBy<BuddyReminder> { it.at }.thenBy { it.localId })

    /** Najbliższe przypomnienie jednej faktury od [from] włącznie. */
    fun nextFor(
        assessment: InvoiceAssessment,
        settings: ReminderSettings,
        from: LocalDateTime,
        horizonDays: Int = DEFAULT_HORIZON_DAYS,
    ): BuddyReminder? =
        (0..horizonDays).firstNotNullOfOrNull { offset ->
            remindersOn(assessment, settings, from.date.plus(offset, DateTimeUnit.DAY))
                .firstOrNull { it.at >= from }
        }

    private fun isAutomaticOn(
        assessment: InvoiceAssessment,
        settings: ReminderSettings,
        date: LocalDate,
    ): Boolean {
        if (!settings.enabled || assessment.decision.autoRemindersOff) return false
        if (assessment.section == BuddySection.TO_CHECK && !settings.remindToCheck) return false
        val dueDate = assessment.reminderBaseDate ?: return false
        val days = date.daysUntil(dueDate)
        return when {
            days > 0 -> days in settings.daysBefore
            days == 0 -> settings.onDueDay
            else -> {
                val every = settings.overdueRepeat.everyDays ?: return false
                // Pierwszy dzień po terminie zawsze, potem co [every] dni.
                (-days - 1) % every == 0
            }
        }
    }

    private fun reminder(
        assessment: InvoiceAssessment,
        at: LocalDateTime,
        isCustom: Boolean,
    ): BuddyReminder {
        val dueDate = assessment.reminderBaseDate
        val days = dueDate?.let { at.date.daysUntil(it) }
        val type =
            when {
                assessment.section == BuddySection.TO_CHECK || days == null ->
                    ReminderType.CHECK_DOCUMENT
                days > 0 -> ReminderType.PAYMENT_UPCOMING
                days == 0 -> ReminderType.PAYMENT_DUE_TODAY
                else -> ReminderType.PAYMENT_OVERDUE
            }
        val shownDays =
            when {
                days == null || type == ReminderType.CHECK_DOCUMENT -> 0
                type == ReminderType.PAYMENT_OVERDUE -> -days
                else -> days
            }
        return BuddyReminder(
            localId = assessment.localId,
            at = at,
            type = type,
            days = shownDays,
            isCustom = isCustom,
        )
    }

    companion object {
        const val DEFAULT_HORIZON_DAYS = 60
    }
}
