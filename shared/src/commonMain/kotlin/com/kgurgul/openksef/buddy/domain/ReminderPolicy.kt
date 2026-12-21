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
import kotlinx.datetime.LocalTime
import kotlinx.datetime.daysUntil

/** Rodzaj przypomnienia. Dokumentów do sprawdzenia nigdy nie opisujemy jako zaległości. */
enum class ReminderType {
    PAYMENT_UPCOMING,
    PAYMENT_DUE_TODAY,
    PAYMENT_OVERDUE,
    CHECK_DOCUMENT,
}

/**
 * Przypomnienie dla jednej faktury w danym dniu.
 *
 * @property days dni do daty przypomnienia (dodatnie), 0 w dniu terminu, dni po terminie (dodatnie)
 *   dla [ReminderType.PAYMENT_OVERDUE]
 */
data class BuddyReminder(val localId: String, val type: ReminderType, val days: Int)

/**
 * Reguły przypomnień (założenia projektowe, nie wymagania MF): 7, 3 i 1 dzień przed terminem, w
 * dniu terminu i codziennie po nim, od [startTime] czasu polskiego. Zapłacone faktury nie dostają
 * przypomnień. Data przypomnienia to ręcznie ustawiony termin albo, bez niego, termin z dokumentu.
 */
class ReminderPolicy(
    private val daysBefore: Set<Int> = DEFAULT_DAYS_BEFORE,
    val startTime: LocalTime = DEFAULT_START_TIME,
) {

    fun reminderFor(assessment: InvoiceAssessment, today: LocalDate): BuddyReminder? {
        if (assessment.section == BuddySection.PAID) return null
        val reminderDate = assessment.reminderDate ?: return null
        val days = today.daysUntil(reminderDate)
        if (days > 0 && days !in daysBefore) return null

        val type =
            when {
                assessment.section == BuddySection.TO_CHECK -> ReminderType.CHECK_DOCUMENT
                days > 0 -> ReminderType.PAYMENT_UPCOMING
                days == 0 -> ReminderType.PAYMENT_DUE_TODAY
                else -> ReminderType.PAYMENT_OVERDUE
            }
        val shownDays = if (type == ReminderType.PAYMENT_OVERDUE) -days else days
        return BuddyReminder(localId = assessment.localId, type = type, days = shownDays)
    }

    /** Czy o tej porze dnia (czas w Warszawie) wolno już wysyłać przypomnienia. */
    fun isReminderTime(localTime: LocalTime): Boolean = localTime >= startTime

    companion object {
        val DEFAULT_DAYS_BEFORE = setOf(7, 3, 1)
        val DEFAULT_START_TIME = LocalTime(hour = 9, minute = 0)
    }
}
