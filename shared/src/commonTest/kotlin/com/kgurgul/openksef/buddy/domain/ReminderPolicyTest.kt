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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

class ReminderPolicyTest {

    private val classifier = PaymentClassifier()
    private val policy = ReminderPolicy()
    private val due = TODAY.plusDays(10)
    private val invoice = testInvoice(1, dueDates = listOf(due))

    private fun reminderOn(
        day: LocalDate,
        decision: LocalDecision = LocalDecision(),
        target: BuddyInvoice = invoice,
    ): BuddyReminder? {
        val assessment = classifier.assess(StoredInvoice("local-1", target), decision, day)
        return policy.reminderFor(assessment, day)
    }

    @Test
    fun remindsSevenThreeAndOneDayBefore() {
        assertEquals(
            BuddyReminder("local-1", ReminderType.PAYMENT_UPCOMING, 7),
            reminderOn(due.plusDays(-7)),
        )
        assertEquals(
            BuddyReminder("local-1", ReminderType.PAYMENT_UPCOMING, 3),
            reminderOn(due.plusDays(-3)),
        )
        assertEquals(
            BuddyReminder("local-1", ReminderType.PAYMENT_UPCOMING, 1),
            reminderOn(due.plusDays(-1)),
        )
    }

    @Test
    fun remindsOnDueDateAndEveryDayAfter() {
        assertEquals(BuddyReminder("local-1", ReminderType.PAYMENT_DUE_TODAY, 0), reminderOn(due))
        assertEquals(
            BuddyReminder("local-1", ReminderType.PAYMENT_OVERDUE, 1),
            reminderOn(due.plusDays(1)),
        )
        assertEquals(
            BuddyReminder("local-1", ReminderType.PAYMENT_OVERDUE, 9),
            reminderOn(due.plusDays(9)),
        )
    }

    @Test
    fun noReminderOnOtherDaysBefore() {
        listOf(-8, -6, -5, -4, -2).forEach { offset ->
            assertNull(reminderOn(due.plusDays(offset)), "offset $offset")
        }
    }

    @Test
    fun paidInvoice_getsNoReminder() {
        assertNull(reminderOn(due, LocalDecision(markedPaidAt = warsawInstant(TODAY))))
        assertNull(
            reminderOn(due, target = testInvoice(2, dueDates = listOf(due), paidInFull = true))
        )
    }

    @Test
    fun manualReminderDate_drivesTheSchedule() {
        val manual = due.plusDays(-5)

        assertEquals(
            BuddyReminder("local-1", ReminderType.PAYMENT_DUE_TODAY, 0),
            reminderOn(manual, LocalDecision(reminderDate = manual)),
        )
        assertNull(reminderOn(due, LocalDecision(reminderDate = due.plusDays(4))))
    }

    @Test
    fun documentToCheck_remindsOnlyWithManualDateAndNeverAsOverdue() {
        val noDue = testInvoice(4)

        assertNull(reminderOn(TODAY, target = noDue))
        assertEquals(
            BuddyReminder("local-1", ReminderType.CHECK_DOCUMENT, 0),
            reminderOn(TODAY, LocalDecision(reminderDate = TODAY), noDue),
        )
        assertEquals(
            ReminderType.CHECK_DOCUMENT,
            reminderOn(TODAY.plusDays(2), LocalDecision(reminderDate = TODAY), noDue)?.type,
        )
    }

    @Test
    fun remindersStartAtNineWarsawTime() {
        assertFalse(policy.isReminderTime(LocalTime(8, 59)))
        assertTrue(policy.isReminderTime(LocalTime(9, 0)))
        assertTrue(policy.isReminderTime(LocalTime(18, 30)))
    }
}
