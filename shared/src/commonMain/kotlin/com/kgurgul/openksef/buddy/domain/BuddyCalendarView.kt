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
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** Zakres widoku kalendarza. */
enum class CalendarRange {
    WEEK,
    TWO_WEEKS,
    MONTH,
}

/**
 * Jeden dzień siatki kalendarza.
 *
 * @property isInFocus false dla dni z sąsiednich miesięcy dopełniających siatkę miesiąca
 * @property invoices faktury z terminem z dokumentu w tym dniu, od najpilniejszych
 * @property reminderCount liczba własnych przypomnień nieopłaconych faktur w tym dniu
 */
data class CalendarDay(
    val date: LocalDate,
    val isInFocus: Boolean,
    val isToday: Boolean,
    val invoices: List<InvoiceAssessment>,
    val reminderCount: Int,
)

/**
 * Widok kalendarza dla zakresu i dnia odniesienia.
 *
 * @property weeks tygodnie od poniedziałku do niedzieli
 * @property outsideUnpaid nieopłacone faktury z terminem poza [start]..[end] albo bez jednego
 *   terminu, od najpilniejszych; pokazywane nad siatką, żeby nic nie umknęło
 */
data class CalendarModel(
    val range: CalendarRange,
    val anchor: LocalDate,
    val start: LocalDate,
    val end: LocalDate,
    val weeks: List<List<CalendarDay>>,
    val outsideUnpaid: List<InvoiceAssessment>,
)

/** Buduje siatkę kalendarza. Tydzień zaczyna się w poniedziałek, jak w polskim kalendarzu. */
object CalendarBuilder {

    fun build(
        assessments: List<InvoiceAssessment>,
        range: CalendarRange,
        anchor: LocalDate,
        today: LocalDate,
    ): CalendarModel {
        val (start, end) = bounds(range, anchor)
        // Zignorowane nie pojawiają się w kalendarzu. Termin ręczny zaznaczamy jak termin.
        val visible = assessments.filter { it.section != BuddySection.IGNORED }
        val byDueDate =
            visible.filter { it.reminderBaseDate != null }.groupBy { it.reminderBaseDate }
        val remindersByDate =
            visible
                .filter { it.section != BuddySection.PAID }
                .flatMap { it.decision.customReminders }
                .groupingBy { it.date }
                .eachCount()
        val days =
            generateSequence(start) { it.plus(1, DateTimeUnit.DAY) }
                .takeWhile { it <= end }
                .map { date ->
                    CalendarDay(
                        date = date,
                        isInFocus = range != CalendarRange.MONTH || date.month == anchor.month,
                        isToday = date == today,
                        invoices = byDueDate[date].orEmpty(),
                        reminderCount = remindersByDate[date] ?: 0,
                    )
                }
                .toList()
        val outside = visible.filter { assessment ->
            val due = assessment.reminderBaseDate
            assessment.section != BuddySection.PAID && (due == null || due < start || due > end)
        }
        return CalendarModel(
            range = range,
            anchor = anchor,
            start = start,
            end = end,
            weeks = days.chunked(7),
            outsideUnpaid = outside,
        )
    }

    /** Dzień odniesienia po przesunięciu o [steps] okresów (ujemne: wstecz). */
    fun shift(anchor: LocalDate, range: CalendarRange, steps: Int): LocalDate =
        when (range) {
            CalendarRange.WEEK -> anchor.plus(7 * steps, DateTimeUnit.DAY)
            CalendarRange.TWO_WEEKS -> anchor.plus(14 * steps, DateTimeUnit.DAY)
            CalendarRange.MONTH -> firstOfMonth(anchor).plus(steps, DateTimeUnit.MONTH)
        }

    /** Pierwszy i ostatni dzień siatki (pełne tygodnie). */
    fun bounds(range: CalendarRange, anchor: LocalDate): Pair<LocalDate, LocalDate> =
        when (range) {
            CalendarRange.WEEK -> mondayOf(anchor).let { it to it.plus(6, DateTimeUnit.DAY) }
            CalendarRange.TWO_WEEKS -> mondayOf(anchor).let { it to it.plus(13, DateTimeUnit.DAY) }
            CalendarRange.MONTH -> {
                val first = firstOfMonth(anchor)
                val last = first.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY)
                mondayOf(first) to mondayOf(last).plus(6, DateTimeUnit.DAY)
            }
        }

    private fun firstOfMonth(date: LocalDate): LocalDate = LocalDate(date.year, date.month, 1)

    private fun mondayOf(date: LocalDate): LocalDate =
        date.minus(date.dayOfWeek.ordinal - DayOfWeek.MONDAY.ordinal, DateTimeUnit.DAY)
}
