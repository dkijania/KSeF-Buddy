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

import com.kgurgul.openksef.buddy.TODAY
import com.kgurgul.openksef.buddy.plusDays
import com.kgurgul.openksef.buddy.testInvoice
import com.kgurgul.openksef.buddy.warsawInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atTime

class BuddyCalendarViewTest {

    private val classifier = PaymentClassifier()

    private fun assess(
        id: Int,
        invoice: BuddyInvoice,
        decision: LocalDecision = LocalDecision(),
    ) = classifier.assess(StoredInvoice("local-$id", invoice), decision, TODAY)

    @Test
    fun bounds_weekAndTwoWeeksStartOnMonday() {
        val wednesday = LocalDate(2026, 12, 23)

        assertEquals(
            LocalDate(2026, 12, 21) to LocalDate(2026, 12, 27),
            CalendarBuilder.bounds(CalendarRange.WEEK, wednesday),
        )
        assertEquals(
            LocalDate(2026, 12, 21) to LocalDate(2027, 1, 3),
            CalendarBuilder.bounds(CalendarRange.TWO_WEEKS, wednesday),
        )
        // Niedziela należy do tygodnia, który zaczął się w poniedziałek przed nią.
        assertEquals(
            LocalDate(2026, 12, 21) to LocalDate(2026, 12, 27),
            CalendarBuilder.bounds(CalendarRange.WEEK, LocalDate(2026, 12, 27)),
        )
    }

    @Test
    fun bounds_monthCoversFullWeeks() {
        assertEquals(
            LocalDate(2026, 11, 30) to LocalDate(2027, 1, 3),
            CalendarBuilder.bounds(CalendarRange.MONTH, LocalDate(2026, 12, 15)),
        )
        // Luty 2027 zaczyna się w poniedziałek i kończy w niedzielę: dokładnie 4 tygodnie.
        assertEquals(
            LocalDate(2027, 2, 1) to LocalDate(2027, 2, 28),
            CalendarBuilder.bounds(CalendarRange.MONTH, LocalDate(2027, 2, 10)),
        )
    }

    @Test
    fun shift_movesByPeriod() {
        assertEquals(
            LocalDate(2026, 12, 14),
            CalendarBuilder.shift(TODAY, CalendarRange.WEEK, -1),
        )
        assertEquals(
            LocalDate(2027, 1, 4),
            CalendarBuilder.shift(TODAY, CalendarRange.TWO_WEEKS, 1),
        )
        // Z 31 stycznia o miesiąc dalej to luty, nie marzec.
        assertEquals(
            LocalDate(2027, 2, 1),
            CalendarBuilder.shift(LocalDate(2027, 1, 31), CalendarRange.MONTH, 1),
        )
        assertEquals(
            LocalDate(2026, 11, 1),
            CalendarBuilder.shift(TODAY, CalendarRange.MONTH, -1),
        )
    }

    @Test
    fun build_skipsIgnoredAndShowsManualDueDate() {
        val ignored =
            assess(
                1,
                testInvoice(1, dueDates = listOf(TODAY.plusDays(1))),
                LocalDecision(
                    ignoredAt = warsawInstant(TODAY),
                    customReminders = listOf(TODAY.plusDays(2).atTime(8, 0)),
                ),
            )
        val ignoredNoDue =
            assess(2, testInvoice(2), LocalDecision(ignoredAt = warsawInstant(TODAY)))
        val manual = assess(3, testInvoice(3), LocalDecision(manualDueDate = TODAY.plusDays(2)))

        val model =
            CalendarBuilder.build(
                listOf(ignored, ignoredNoDue, manual),
                CalendarRange.WEEK,
                TODAY,
                TODAY,
            )

        val days = model.weeks.flatten().associateBy { it.date }
        assertTrue(days.getValue(TODAY.plusDays(1)).invoices.isEmpty())
        assertEquals(0, days.getValue(TODAY.plusDays(2)).reminderCount)
        assertEquals(
            listOf("local-3"),
            days.getValue(TODAY.plusDays(2)).invoices.map { it.localId },
        )
        assertTrue(model.outsideUnpaid.isEmpty())
    }

    @Test
    fun build_placesInvoicesOnDueDaysAndPinsUnpaidOutside() {
        val overdue = assess(1, testInvoice(1, dueDates = listOf(TODAY.plusDays(-2))))
        val soon = assess(2, testInvoice(2, dueDates = listOf(TODAY.plusDays(3))))
        val later = assess(3, testInvoice(3, dueDates = listOf(TODAY.plusDays(30))))
        val noDue = assess(4, testInvoice(4))
        val paidOutside =
            assess(5, testInvoice(5, dueDates = listOf(TODAY.plusDays(-20)), paidInFull = true))
        val paidInside =
            assess(
                6,
                testInvoice(6, dueDates = listOf(TODAY.plusDays(1))),
                LocalDecision(
                    markedPaidAt = warsawInstant(TODAY),
                    customReminders = listOf(TODAY.plusDays(1).atTime(8, 0)),
                ),
            )
        val withReminder =
            assess(
                7,
                testInvoice(7, dueDates = listOf(TODAY.plusDays(40))),
                LocalDecision(customReminders = listOf(TODAY.plusDays(2).atTime(10, 0))),
            )

        val model =
            CalendarBuilder.build(
                listOf(overdue, soon, later, noDue, paidOutside, paidInside, withReminder),
                CalendarRange.WEEK,
                TODAY,
                TODAY,
            )

        val days = model.weeks.flatten().associateBy { it.date }
        assertEquals(7, days.size)
        assertTrue(days.getValue(TODAY).isToday)
        assertEquals(
            listOf("local-2"),
            days.getValue(TODAY.plusDays(3)).invoices.map { it.localId },
        )
        // Zapłacona faktura też jest w kalendarzu, ale jej przypomnienie już nie.
        assertEquals(
            listOf("local-6"),
            days.getValue(TODAY.plusDays(1)).invoices.map { it.localId },
        )
        assertEquals(0, days.getValue(TODAY.plusDays(1)).reminderCount)
        assertEquals(1, days.getValue(TODAY.plusDays(2)).reminderCount)
        assertEquals(
            listOf("local-1", "local-3", "local-4", "local-7"),
            model.outsideUnpaid.map { it.localId },
        )
        assertTrue(days.values.all { it.isInFocus })
    }

    @Test
    fun build_monthMarksDaysOfOtherMonthsAsOutOfFocus() {
        val model = CalendarBuilder.build(emptyList(), CalendarRange.MONTH, TODAY, TODAY)
        val first = model.weeks.first().first()
        val last = model.weeks.last().last()

        assertEquals(LocalDate(2026, 11, 30), first.date)
        assertFalse(first.isInFocus)
        assertFalse(last.isInFocus)
        assertTrue(
            model.weeks.flatten().filter { it.date.month == TODAY.month }.all { it.isInFocus }
        )
    }
}
