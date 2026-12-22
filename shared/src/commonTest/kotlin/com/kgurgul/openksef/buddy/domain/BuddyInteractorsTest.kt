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

import com.kgurgul.openksef.buddy.FakeBuddyNotifier
import com.kgurgul.openksef.buddy.FakeBuddySource
import com.kgurgul.openksef.buddy.TODAY
import com.kgurgul.openksef.buddy.calendarAt
import com.kgurgul.openksef.buddy.data.InMemoryBuddyInvoiceStore
import com.kgurgul.openksef.buddy.plusDays
import com.kgurgul.openksef.buddy.testInvoice
import com.kgurgul.openksef.common.TestDispatchersProvider
import com.kgurgul.openksef.domain.invoke
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime

@OptIn(ExperimentalCoroutinesApi::class)
class BuddyInteractorsTest {

    private val dispatchers = TestDispatchersProvider(UnconfinedTestDispatcher())
    private var nextId = 0
    private val store = InMemoryBuddyInvoiceStore(newId = { "local-${++nextId}" })
    private val notifier = FakeBuddyNotifier()
    private val calendar = calendarAt()
    private val source = FakeBuddySource(listOf(testInvoice(1, dueDates = listOf(TODAY))))

    private val import =
        ImportBuddyInvoicesInteractor(
            dispatchers,
            source,
            store,
            InMemoryBuddySyncStateStore(),
            calendar,
        )
    private val settingsStore = InMemoryReminderSettingsStore()
    private val update = UpdateInvoiceDecisionInteractor(dispatchers, store, notifier, calendar)
    private val check =
        CheckInvoiceReminderInteractor(
            dispatchers,
            store,
            PaymentClassifier(),
            ReminderPlanner(),
            settingsStore,
            notifier,
            calendar,
        )

    @Test
    fun import_reportsNewAndKnownDocuments() = runTest {
        val first = import().getOrThrow()
        val second = import().getOrThrow()

        assertEquals(1, first.added.size)
        assertEquals(0, second.added.size)
        assertEquals(1, second.alreadyKnown)
    }

    @Test
    fun import_failure_isReturnedAndStoreUntouched() = runTest {
        source.failure = IllegalStateException("offline")

        val result = import()

        assertTrue(result.isFailure)
        assertTrue(store.invoices.value.isEmpty())
    }

    @Test
    fun markPaid_savesDecisionAndCancelsActiveAlert() = runTest {
        import()

        update(UpdateInvoiceDecisionInteractor.Params.MarkPaid("local-1"))

        assertEquals(calendar.now(), store.decisions.value["local-1"]?.markedPaidAt)
        assertEquals(listOf("local-1"), notifier.cancelled)
    }

    @Test
    fun checkReminder_dueToday_showsNotification() = runTest {
        import()

        val result = check("local-1")

        assertEquals(
            ReminderCheckResult.Shown(
                BuddyReminder("local-1", TODAY.atTime(9, 0), ReminderType.PAYMENT_DUE_TODAY, 0)
            ),
            result,
        )
        assertEquals(1, notifier.shown.size)
    }

    @Test
    fun checkReminder_withoutPermission_isBlockedNotDelivered() = runTest {
        import()
        notifier.allowed = false

        assertIs<ReminderCheckResult.Blocked>(check("local-1"))
        assertTrue(notifier.shown.isEmpty())
    }

    @Test
    fun checkReminder_afterMarkPaid_hasNothingToShow() = runTest {
        import()
        update(UpdateInvoiceDecisionInteractor.Params.MarkPaid("local-1"))

        assertEquals(ReminderCheckResult.NotDueToday, check("local-1"))
    }

    @Test
    fun checkReminder_dayWithoutRule_andUnknownInvoice() = runTest {
        source.invoices = listOf(testInvoice(2, dueDates = listOf(TODAY.plusDays(5))))
        import()

        assertEquals(ReminderCheckResult.NotDueToday, check("local-1"))
        assertEquals(ReminderCheckResult.InvoiceNotFound, check("missing"))
    }

    @Test
    fun checkReminder_usesCurrentSettingsAndCustomReminders() = runTest {
        source.invoices = listOf(testInvoice(2, dueDates = listOf(TODAY.plusDays(5))))
        import()
        settingsStore.update { it.copy(daysBefore = setOf(5), time = LocalTime(7, 30)) }

        assertEquals(
            ReminderCheckResult.Shown(
                BuddyReminder("local-1", TODAY.atTime(7, 30), ReminderType.PAYMENT_UPCOMING, 5)
            ),
            check("local-1"),
        )

        settingsStore.update { ReminderSettings(enabled = false) }
        assertEquals(ReminderCheckResult.NotDueToday, check("local-1"))

        update(
            UpdateInvoiceDecisionInteractor.Params.AddCustomReminder(
                "local-1",
                TODAY.atTime(20, 0),
            )
        )
        assertEquals(
            ReminderCheckResult.Shown(
                BuddyReminder(
                    "local-1",
                    TODAY.atTime(20, 0),
                    ReminderType.PAYMENT_UPCOMING,
                    5,
                    isCustom = true,
                )
            ),
            check("local-1"),
        )
    }

    @Test
    fun customReminders_addRemoveAndAutoSwitch_cancelAlertsWhenReduced() = runTest {
        import()
        val at = TODAY.plusDays(1).atTime(8, 0)

        update(UpdateInvoiceDecisionInteractor.Params.AddCustomReminder("local-1", at))
        assertEquals(listOf(at), store.decisions.value["local-1"]?.customReminders)
        assertTrue(notifier.cancelled.isEmpty())

        update(UpdateInvoiceDecisionInteractor.Params.RemoveCustomReminder("local-1", at))
        assertEquals(null, store.decisions.value["local-1"])
        assertEquals(listOf("local-1"), notifier.cancelled)

        update(UpdateInvoiceDecisionInteractor.Params.SetAutoReminders("local-1", enabled = false))
        assertEquals(true, store.decisions.value["local-1"]?.autoRemindersOff)
        assertEquals(listOf("local-1", "local-1"), notifier.cancelled)

        update(UpdateInvoiceDecisionInteractor.Params.SetAutoReminders("local-1", enabled = true))
        assertEquals(null, store.decisions.value["local-1"])
        assertEquals(2, notifier.cancelled.size)
    }

    @Test
    fun ignoreAndManualDueDate_areLocalDecisions() = runTest {
        import()

        update(UpdateInvoiceDecisionInteractor.Params.Ignore("local-1"))
        assertEquals(calendar.now(), store.decisions.value["local-1"]?.ignoredAt)
        assertEquals(listOf("local-1"), notifier.cancelled)

        update(UpdateInvoiceDecisionInteractor.Params.Unignore("local-1"))
        assertEquals(null, store.decisions.value["local-1"])

        update(
            UpdateInvoiceDecisionInteractor.Params.SetManualDueDate("local-1", TODAY.plusDays(5))
        )
        assertEquals(TODAY.plusDays(5), store.decisions.value["local-1"]?.manualDueDate)
        update(UpdateInvoiceDecisionInteractor.Params.SetManualDueDate("local-1", null))
        assertEquals(null, store.decisions.value["local-1"])
    }
}
