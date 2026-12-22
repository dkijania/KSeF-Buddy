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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime

class ReminderPlannerTest {

    private val classifier = PaymentClassifier()
    private val planner = ReminderPlanner()
    private val due = TODAY.plusDays(10)
    private val invoice = testInvoice(1, dueDates = listOf(due))

    private fun assessment(
        decision: LocalDecision = LocalDecision(),
        target: BuddyInvoice = invoice,
        today: LocalDate = TODAY,
        localId: String = "local-1",
    ) = classifier.assess(StoredInvoice(localId, target), decision, today)

    private fun on(
        day: LocalDate,
        settings: ReminderSettings = ReminderSettings(),
        decision: LocalDecision = LocalDecision(),
        target: BuddyInvoice = invoice,
    ): List<BuddyReminder> = planner.remindersOn(assessment(decision, target), settings, day)

    private fun reminder(
        day: LocalDate,
        type: ReminderType,
        days: Int,
        time: LocalTime = ReminderSettings.DEFAULT_TIME,
        isCustom: Boolean = false,
    ) = BuddyReminder("local-1", day.atTime(time), type, days, isCustom)

    @Test
    fun defaultRules_sevenThreeOneDayBeforeDueDayAndDailyAfter() {
        assertEquals(
            listOf(reminder(due.plusDays(-7), ReminderType.PAYMENT_UPCOMING, 7)),
            on(due.plusDays(-7)),
        )
        assertEquals(
            listOf(reminder(due.plusDays(-3), ReminderType.PAYMENT_UPCOMING, 3)),
            on(due.plusDays(-3)),
        )
        assertEquals(
            listOf(reminder(due.plusDays(-1), ReminderType.PAYMENT_UPCOMING, 1)),
            on(due.plusDays(-1)),
        )
        assertEquals(listOf(reminder(due, ReminderType.PAYMENT_DUE_TODAY, 0)), on(due))
        assertEquals(
            listOf(reminder(due.plusDays(1), ReminderType.PAYMENT_OVERDUE, 1)),
            on(due.plusDays(1)),
        )
        assertEquals(
            listOf(reminder(due.plusDays(9), ReminderType.PAYMENT_OVERDUE, 9)),
            on(due.plusDays(9)),
        )
    }

    @Test
    fun noReminderOnDaysNotSelected() {
        listOf(-14, -8, -6, -5, -4, -2).forEach { offset ->
            assertTrue(on(due.plusDays(offset)).isEmpty(), "offset $offset")
        }
    }

    @Test
    fun customTimeAndDays_areUsed() {
        val settings =
            ReminderSettings(time = LocalTime(7, 15), daysBefore = setOf(14, 2), onDueDay = false)

        assertEquals(
            listOf(
                reminder(
                    due.plusDays(-14),
                    ReminderType.PAYMENT_UPCOMING,
                    14,
                    time = LocalTime(7, 15),
                )
            ),
            on(due.plusDays(-14), settings),
        )
        assertEquals(1, on(due.plusDays(-2), settings).size)
        assertTrue(on(due.plusDays(-7), settings).isEmpty())
        assertTrue(on(due, settings).isEmpty())
    }

    @Test
    fun overdueRepeat_everyThreeDaysWeeklyAndOff() {
        val every3 = ReminderSettings(overdueRepeat = OverdueRepeat.EVERY_3_DAYS)
        val remindedDays3 = (1..10).filter { on(due.plusDays(it), every3).isNotEmpty() }
        assertEquals(listOf(1, 4, 7, 10), remindedDays3)

        val weekly = ReminderSettings(overdueRepeat = OverdueRepeat.WEEKLY)
        val remindedWeekly = (1..15).filter { on(due.plusDays(it), weekly).isNotEmpty() }
        assertEquals(listOf(1, 8, 15), remindedWeekly)

        val off = ReminderSettings(overdueRepeat = OverdueRepeat.OFF)
        assertTrue((1..10).all { on(due.plusDays(it), off).isEmpty() })
    }

    @Test
    fun mainSwitchOff_disablesAutomaticButKeepsCustom() {
        val custom = due.plusDays(-5).atTime(18, 0)
        val settings = ReminderSettings(enabled = false)
        val decision = LocalDecision(customReminders = listOf(custom))

        assertTrue(on(due, settings, decision).isEmpty())
        assertEquals(
            listOf(
                reminder(
                    custom.date,
                    ReminderType.PAYMENT_UPCOMING,
                    5,
                    time = LocalTime(18, 0),
                    isCustom = true,
                )
            ),
            on(custom.date, settings, decision),
        )
    }

    @Test
    fun autoRemindersOffForInvoice_keepsOnlyCustom() {
        val custom = due.atTime(16, 45)
        val decision = LocalDecision(customReminders = listOf(custom), autoRemindersOff = true)

        assertEquals(
            listOf(
                reminder(
                    due,
                    ReminderType.PAYMENT_DUE_TODAY,
                    0,
                    time = LocalTime(16, 45),
                    isCustom = true,
                )
            ),
            on(due, decision = decision),
        )
        assertTrue(on(due.plusDays(-1), decision = decision).isEmpty())
    }

    @Test
    fun automaticAndCustomOnSameDay_sortedByTime() {
        val early = due.atTime(7, 0)
        val reminders = on(due, decision = LocalDecision(customReminders = listOf(early)))

        assertEquals(listOf(early, due.atTime(9, 0)), reminders.map { it.at })
        assertEquals(listOf(true, false), reminders.map { it.isCustom })
    }

    @Test
    fun paidInvoice_hasNoRemindersAtAll() {
        val decision =
            LocalDecision(
                markedPaidAt = warsawInstant(TODAY),
                customReminders = listOf(due.atTime(9, 0)),
            )

        assertTrue(on(due, decision = decision).isEmpty())
        assertTrue(
            on(due, target = testInvoice(2, dueDates = listOf(due), paidInFull = true)).isEmpty()
        )
    }

    @Test
    fun documentToCheck_withDueDateUsesRulesAsCheckDocument() {
        val correction =
            testInvoice(
                6,
                dueDates = listOf(due),
                kind = BuddyInvoiceKind.CORRECTION,
                amount = -50_00,
            )

        assertEquals(
            listOf(reminder(due, ReminderType.CHECK_DOCUMENT, 0)),
            on(due, target = correction),
        )
        assertTrue(on(due, ReminderSettings(remindToCheck = false), target = correction).isEmpty())
    }

    @Test
    fun documentWithoutDueDate_onlyCustomReminders() {
        val noDue = testInvoice(4)
        val custom = TODAY.plusDays(2).atTime(12, 0)

        assertTrue(on(TODAY, target = noDue).isEmpty())
        assertEquals(
            listOf(
                reminder(
                    custom.date,
                    ReminderType.CHECK_DOCUMENT,
                    0,
                    time = LocalTime(12, 0),
                    isCustom = true,
                )
            ),
            on(
                custom.date,
                decision = LocalDecision(customReminders = listOf(custom)),
                target = noDue,
            ),
        )
    }

    @Test
    fun ignoredInvoice_hasNoRemindersAtAll() {
        val decision =
            LocalDecision(
                ignoredAt = warsawInstant(TODAY),
                customReminders = listOf(due.atTime(LocalTime(8, 0))),
            )
        assertTrue(on(due, decision = decision).isEmpty())
        assertTrue(on(due.plusDays(1), decision = decision).isEmpty())
    }

    @Test
    fun manualDueDate_givesCheckDocumentRemindersByRules() {
        val noDate = testInvoice(2)
        val manual = TODAY.plusDays(7)
        val decision = LocalDecision(manualDueDate = manual)
        assertEquals(
            listOf(reminder(manual, ReminderType.CHECK_DOCUMENT, 0)),
            on(manual, decision = decision, target = noDate),
        )
        assertEquals(
            listOf(reminder(TODAY, ReminderType.CHECK_DOCUMENT, 0)),
            on(TODAY, decision = decision, target = noDate),
        )
        assertTrue(on(TODAY.plusDays(1), decision = decision, target = noDate).isEmpty())
    }

    @Test
    fun manualDueDate_neverOverridesDocumentDueDate() {
        val decision = LocalDecision(manualDueDate = TODAY.plusDays(1))
        assertEquals(due, assessment(decision).reminderBaseDate)
        assertTrue(on(TODAY.plusDays(1), decision = decision).isEmpty())
    }

    @Test
    fun nextFor_skipsRemindersEarlierToday() {
        val assessment = assessment()
        val sevenBefore = due.plusDays(-7)

        assertEquals(
            sevenBefore.atTime(9, 0),
            planner.nextFor(assessment, ReminderSettings(), sevenBefore.atTime(8, 59))?.at,
        )
        assertEquals(
            due.plusDays(-3).atTime(9, 0),
            planner.nextFor(assessment, ReminderSettings(), sevenBefore.atTime(9, 1))?.at,
        )
        assertNull(
            planner.nextFor(
                assessment,
                ReminderSettings(enabled = false),
                sevenBefore.atTime(9, 1),
            )
        )
    }

    @Test
    fun upcoming_mergesInvoicesInTimeOrder() {
        val first = assessment()
        val second =
            assessment(
                target = testInvoice(2, dueDates = listOf(TODAY.plusDays(1))),
                decision = LocalDecision(customReminders = listOf(TODAY.atTime(15, 0))),
                localId = "local-2",
            )

        val upcoming =
            planner.upcoming(listOf(first, second), ReminderSettings(), TODAY.atTime(10, 0), 3)

        assertEquals(
            listOf(
                "local-2" to TODAY.atTime(15, 0),
                "local-2" to TODAY.plusDays(1).atTime(9, 0),
                // Druga faktura po terminie przypomina codziennie.
                "local-2" to TODAY.plusDays(2).atTime(9, 0),
                "local-1" to due.plusDays(-7).atTime(9, 0),
                "local-2" to TODAY.plusDays(3).atTime(9, 0),
            ),
            upcoming.map { it.localId to it.at },
        )
    }
}
