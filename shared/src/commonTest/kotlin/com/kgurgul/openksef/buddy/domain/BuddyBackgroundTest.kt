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
import com.kgurgul.openksef.buddy.FixedClock
import com.kgurgul.openksef.buddy.TODAY
import com.kgurgul.openksef.buddy.data.InMemoryBuddyInvoiceStore
import com.kgurgul.openksef.buddy.plusDays
import com.kgurgul.openksef.buddy.testInvoice
import com.kgurgul.openksef.buddy.warsawInstant
import com.kgurgul.openksef.common.TestDispatchersProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime

/**
 * Przypomnienia w tle z zegarem testowym. D to termin faktury; domyślne ustawienia: 09:00, 7, 3 i 1
 * dzień przed, w dniu terminu i codziennie po terminie.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BuddyBackgroundTest {

    private val dispatchers = TestDispatchersProvider(UnconfinedTestDispatcher())
    private val clock = FixedClock(warsawInstant(TODAY))
    private val calendar = BuddyCalendar(clock, BuddyCalendar.WARSAW)
    private var nextId = 0
    private val store = InMemoryBuddyInvoiceStore(newId = { "local-${++nextId}" })
    private val notifier = FakeBuddyNotifier()
    private val settingsStore = InMemoryReminderSettingsStore()
    private val log = InMemoryBuddyNotificationLog()
    private val syncState = InMemoryBuddySyncStateStore()
    private val audit = InMemoryBuddyAuditLog()
    private val scheduler = FakeScheduler()
    private val planner = ReminderPlanner()
    private val finder = DueReminderFinder(store, PaymentClassifier(), planner, settingsStore, log)
    private val deliver =
        DeliverDueRemindersInteractor(dispatchers, finder, log, notifier, calendar)
    private val reschedule =
        RescheduleRemindersInteractor(
            dispatchers,
            finder,
            planner,
            log,
            notifier,
            scheduler,
            calendar,
        )
    private val source = FakeBuddySource()
    private val sync =
        BackgroundSyncInteractor(
            dispatchers,
            source,
            audit,
            ImportBuddyInvoicesInteractor(dispatchers, source, store, syncState, calendar),
            deliver,
            syncState,
            log,
            notifier,
            calendar,
        )

    /** D = 2027-01-04 (poniedziałek), dwa tygodnie od TODAY. */
    private val dueDate: LocalDate = TODAY.plusDays(14)

    private fun setNow(date: LocalDate, hour: Int = 10, minute: Int = 0) {
        clock.instant = warsawInstant(date, hour, minute)
    }

    private suspend fun addInvoice(id: Int, due: LocalDate = dueDate): String =
        store.upsert(listOf(testInvoice(id, dueDates = listOf(due)))).added.single().localId

    @Test
    fun clock_remindsOnDminus7_3_1_D_andDplus1_andNotOnOtherDays() = runTest {
        addInvoice(1)
        val expected =
            mapOf(
                -8 to null,
                -7 to ReminderType.PAYMENT_UPCOMING,
                -6 to null,
                -4 to null,
                -3 to ReminderType.PAYMENT_UPCOMING,
                -2 to null,
                -1 to ReminderType.PAYMENT_UPCOMING,
                0 to ReminderType.PAYMENT_DUE_TODAY,
                1 to ReminderType.PAYMENT_OVERDUE,
            )
        expected.forEach { (offset, type) ->
            notifier.shown.clear()
            setNow(dueDate.plusDays(offset))
            deliver(Unit)
            assertEquals(type, notifier.shown.singleOrNull()?.type, "D$offset")
            if (type == null) assertTrue(notifier.shown.isEmpty(), "D$offset")
        }
    }

    @Test
    fun clock_daysAreCountedByWarsawCalendarNotMilliseconds() = runTest {
        addInvoice(1)
        // 23:30 w Warszawie dzień przed D-7: jeszcze nie ma przypomnienia (to D-8).
        setNow(dueDate.plusDays(-8), hour = 23, minute = 30)
        deliver(Unit)
        assertTrue(notifier.shown.isEmpty())
        // Godzinę później jest już D-7 (00:30), ale przed 09:00: nadal nic.
        setNow(dueDate.plusDays(-7), hour = 0, minute = 30)
        deliver(Unit)
        assertTrue(notifier.shown.isEmpty())
        setNow(dueDate.plusDays(-7), hour = 9, minute = 0)
        deliver(Unit)
        assertEquals(7, notifier.shown.single().days)
    }

    @Test
    fun sameDay_repeatedRuns_sendOneReminderPerInvoice() = runTest {
        addInvoice(1)
        setNow(dueDate, hour = 9, minute = 5)
        deliver(Unit)
        setNow(dueDate, hour = 12)
        deliver(Unit)
        setNow(dueDate, hour = 18)
        val outcome = deliver(Unit)

        assertEquals(1, notifier.shown.size)
        assertTrue(outcome.notifiedLocalIds.isEmpty())
    }

    @Test
    fun afterSeveralDaysPause_onlyCurrentReminderIsSent() = runTest {
        addInvoice(1)
        // Telefon „spał” od D-7 do D+3: jedno bieżące przypomnienie, bez serii zaległych.
        setNow(dueDate.plusDays(3))
        deliver(Unit)

        assertEquals(1, notifier.shown.size)
        assertEquals(ReminderType.PAYMENT_OVERDUE, notifier.shown.single().type)
        assertEquals(3, notifier.shown.single().days)
    }

    @Test
    fun notificationsBlocked_isNotRecordedAsDelivered_andIsSentLaterThatDay() = runTest {
        addInvoice(1)
        setNow(dueDate)
        notifier.allowed = false

        val blocked = deliver(Unit)

        assertTrue(blocked.blocked)
        assertTrue(log.keys.isEmpty())

        notifier.allowed = true
        setNow(dueDate, hour = 15)
        deliver(Unit)
        assertEquals(ReminderType.PAYMENT_DUE_TODAY, notifier.shown.single().type)
    }

    @Test
    fun paidOrMutedInvoice_isRecheckedBeforeSending() = runTest {
        val paid = addInvoice(1)
        val muted = addInvoice(2)
        store.markPaid(paid, clock.now())
        store.setAutoRemindersOff(muted, true)
        setNow(dueDate)

        deliver(Unit)

        assertTrue(notifier.shown.isEmpty())
        assertTrue(notifier.summaries.isEmpty())
    }

    @Test
    fun severalInvoicesDue_giveOneSummaryAlert() = runTest {
        addInvoice(1)
        addInvoice(2)
        addInvoice(3, due = dueDate.plusDays(3))
        setNow(dueDate)

        val outcome = deliver(Unit)

        assertTrue(notifier.shown.isEmpty())
        assertEquals(1, notifier.summaries.size)
        // D dla dwóch faktur i D-3 dla trzeciej.
        assertEquals(3, notifier.summaries.single().size)
        assertEquals(3, outcome.notifiedLocalIds.size)

        deliver(Unit)
        assertEquals(1, notifier.summaries.size, "no second summary the same day")
    }

    @Test
    fun customReminder_atHour_isSentSeparatelyFromDailyReminder() = runTest {
        val id = addInvoice(1)
        store.addCustomReminder(id, dueDate.atTime(14, 30))
        setNow(dueDate, hour = 10)
        deliver(Unit)
        assertEquals(listOf(false), notifier.shown.map { it.isCustom })

        setNow(dueDate, hour = 14, minute = 0)
        deliver(Unit)
        assertEquals(1, notifier.shown.size, "custom reminder not yet due")

        setNow(dueDate, hour = 14, minute = 31)
        deliver(Unit)
        assertEquals(listOf(false, true), notifier.shown.map { it.isCustom })
        assertEquals(listOf(id), notifier.cancelled, "re-alert for the explicit reminder")
    }

    @Test
    fun reschedule_targetsNextUndeliveredReminder() = runTest {
        addInvoice(1)
        setNow(dueDate.plusDays(-7), hour = 8)

        val plan = reschedule(Unit)

        assertEquals(dueDate.plusDays(-7).atTime(9, 0), plan.nextCheckAt)
        assertEquals(1.hours, scheduler.delays.last())

        setNow(dueDate.plusDays(-7), hour = 9, minute = 2)
        val immediate = reschedule(Unit)
        assertTrue(immediate.immediate)
        assertEquals(Duration.ZERO, scheduler.delays.last())

        deliver(Unit)
        val afterDelivery = reschedule(Unit)
        assertEquals(dueDate.plusDays(-3).atTime(9, 0), afterDelivery.nextCheckAt)
    }

    @Test
    fun reschedule_customReminderTimeIsPlannedToTheMinute() = runTest {
        val id = addInvoice(1, due = dueDate.plusDays(30))
        setNow(TODAY, hour = 10)
        store.addCustomReminder(id, LocalDateTime(TODAY, LocalTime(16, 45)))

        val plan = reschedule(Unit)

        assertEquals(LocalDateTime(TODAY, LocalTime(16, 45)), plan.nextCheckAt)
        assertEquals(6.hours + 45.minutes, scheduler.delays.last())
    }

    @Test
    fun reschedule_withNothingAhead_cancelsOneTimeCheck_andBlockedDoesNotLoop() = runTest {
        val plan = reschedule(Unit)
        assertNull(plan.nextCheckAt)
        assertEquals(1, scheduler.cancelled)

        addInvoice(1)
        setNow(dueDate)
        notifier.allowed = false
        val blocked = reschedule(Unit)
        assertFalse(blocked.immediate)
        assertEquals(dueDate.plusDays(1).atTime(9, 0), blocked.nextCheckAt)
    }

    @Test
    fun sync_firstImportIsSilent_laterNewInvoicesGiveOneAlert() = runTest {
        source.invoices = listOf(testInvoice(1, dueDates = listOf(dueDate)))
        sync(Unit)
        assertTrue(notifier.newInvoices.isEmpty())
        assertTrue(syncState.state.value.firstImportDone)

        source.invoices =
            source.invoices +
                testInvoice(2, dueDates = listOf(dueDate)) +
                testInvoice(3, dueDates = listOf(dueDate))
        val outcome = sync(Unit)

        assertEquals(2, outcome.imported)
        assertEquals(listOf(2), notifier.newInvoices)
    }

    @Test
    fun sync_newInvoiceThatNeedsAttentionToday_isCombinedWithReminder() = runTest {
        source.invoices = listOf(testInvoice(1, dueDates = listOf(dueDate)))
        sync(Unit)

        setNow(dueDate)
        source.invoices = source.invoices + testInvoice(2, dueDates = listOf(dueDate.plusDays(20)))
        // Faktura 1 ma dziś termin, faktura 2 jest nowa, ale bez przypomnienia.
        sync(Unit)
        assertEquals(listOf(1), notifier.newInvoices)
        assertEquals(1, notifier.shown.size)

        // Nowa faktura po terminie: przypomnienie ją obejmuje, bez osobnego „nowa faktura”.
        setNow(dueDate.plusDays(1))
        source.invoices = source.invoices + testInvoice(3, dueDates = listOf(dueDate))
        val outcome = sync(Unit)
        assertEquals(listOf(1), notifier.newInvoices)
        assertEquals(1, outcome.imported)
        assertEquals(0, outcome.newInvoicesNotified)
    }

    @Test
    fun sync_failure_keepsOfflineReminders_andReportsStaleDataOncePerDay() = runTest {
        source.invoices = listOf(testInvoice(1, dueDates = listOf(dueDate)))
        sync(Unit)
        source.failure = IllegalStateException("offline")

        setNow(TODAY, hour = 20)
        val fresh = sync(Unit)
        assertFalse(fresh.syncProblemNotified, "less than 24h since last success")

        setNow(dueDate)
        val stale = sync(Unit)
        assertNull(stale.imported)
        assertTrue(stale.syncProblemNotified)
        assertEquals(ReminderType.PAYMENT_DUE_TODAY, notifier.shown.single().type)

        setNow(dueDate, hour = 16)
        sync(Unit)
        assertEquals(1, notifier.syncProblems)
        val state = syncState.state.first()
        assertEquals(warsawInstant(dueDate, 16), state.lastFailureAt)
        assertEquals(warsawInstant(TODAY), state.lastSuccessAt)
    }

    @Test
    fun coordinator_registersPeriodicWork_andReschedulesAfterChanges() = runTest {
        BuddyReminderCoordinator(store, settingsStore, reschedule, scheduler, backgroundScope)
            .start()
        advanceTimeBy(1_000)
        assertEquals(1, scheduler.periodic)
        val before = scheduler.delays.size + scheduler.cancelled

        val id = addInvoice(1, due = dueDate.plusDays(30))
        store.addCustomReminder(id, LocalDateTime(TODAY, LocalTime(16, 45)))
        advanceTimeBy(1_000)

        assertTrue(scheduler.delays.size + scheduler.cancelled > before)
        assertEquals(6.hours + 45.minutes, scheduler.delays.last())

        settingsStore.update { it.copy(enabled = false) }
        store.removeCustomReminder(id, LocalDateTime(TODAY, LocalTime(16, 45)))
        advanceTimeBy(1_000)
        assertNull(reschedule(Unit).nextCheckAt)
    }

    @Test
    fun coordinator_refreshAfterPermissionGranted_checksDueRemindersImmediately() = runTest {
        // Demo z telefonu: faktury zaimportowane, przypomnienie z 9:00 już przypadło, ale zgody
        // jeszcze nie było, więc plan wskazał dopiero przyszłe przypomnienie.
        addInvoice(1)
        setNow(dueDate)
        notifier.allowed = false
        val coordinator =
            BuddyReminderCoordinator(store, settingsStore, reschedule, scheduler, backgroundScope)
        coordinator.start()
        advanceTimeBy(1_000)
        assertTrue(scheduler.delays.none { it == Duration.ZERO })

        // Zgoda udzielona: bez zmiany danych przeliczenie musi zajść i tak.
        notifier.allowed = true
        coordinator.refresh()
        advanceTimeBy(1_000)

        assertEquals(Duration.ZERO, scheduler.delays.last())
    }

    @Test
    fun deleteData_clearsLogAndSyncState() = runTest {
        addInvoice(1)
        setNow(dueDate)
        deliver(Unit)
        syncState.update { it.copy(firstImportDone = true, lastSuccessAt = clock.now()) }

        DeleteBuddyDataInteractor(
            dispatchers,
            store,
            settingsStore,
            notifier,
            log,
            syncState,
            InMemoryBuddyAppearanceStore(),
        )(Unit)

        assertTrue(log.keys.isEmpty())
        assertEquals(BuddySyncState(), syncState.state.value)
        assertEquals(1, notifier.cancelledAll)
    }

    @Test
    fun sync_onOpenMode_skipsKsefButStillDeliversReminders() = runTest {
        source.invoices = listOf(testInvoice(1, dueDates = listOf(dueDate)))
        sync(Unit)
        source.canSync = false
        source.invoices = source.invoices + testInvoice(2, dueDates = listOf(dueDate))

        setNow(dueDate, hour = 10)
        val outcome = sync(Unit)

        assertNull(outcome.imported)
        assertEquals(1, store.invoices.value.size)
        assertEquals(1, notifier.shown.size)
        assertTrue(audit.all.any { it.event == AuditEvent.BACKGROUND_SKIPPED })
    }

    @Test
    fun finder_waitsForReviewAfterFirstImport() = runTest {
        store.upsert(listOf(testInvoice(1, dueDates = listOf(dueDate))))
        setNow(dueDate, hour = 10)
        val gated =
            DueReminderFinder(store, PaymentClassifier(), planner, settingsStore, log, syncState)

        syncState.update { it.copy(initialReviewPending = true) }
        assertTrue(gated.snapshot(calendar.nowLocal()).pending.isEmpty())

        syncState.update { it.copy(initialReviewPending = false) }
        assertEquals(1, gated.snapshot(calendar.nowLocal()).pending.size)
    }
}

private class FakeScheduler : BuddyBackgroundScheduler {
    var periodic = 0
    val delays = mutableListOf<Duration>()
    var cancelled = 0

    override fun ensurePeriodicWork() {
        periodic++
    }

    override fun scheduleReminderCheck(delay: Duration) {
        delays += delay
    }

    override fun cancelReminderCheck() {
        cancelled++
    }

    override fun cancelAll() = Unit
}
