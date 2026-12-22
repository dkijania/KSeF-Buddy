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

package com.kgurgul.openksef.buddy.data

import androidx.room.Room
import com.kgurgul.openksef.buddy.FakeBuddyNotifier
import com.kgurgul.openksef.buddy.TODAY
import com.kgurgul.openksef.buddy.calendarAt
import com.kgurgul.openksef.buddy.domain.AuditEntry
import com.kgurgul.openksef.buddy.domain.AuditEvent
import com.kgurgul.openksef.buddy.domain.BuddyAuditLog
import com.kgurgul.openksef.buddy.domain.BuddyBackgroundScheduler
import com.kgurgul.openksef.buddy.domain.BuddySyncState
import com.kgurgul.openksef.buddy.domain.DueReminderFinder
import com.kgurgul.openksef.buddy.domain.PaymentClassifier
import com.kgurgul.openksef.buddy.domain.ReminderPlanner
import com.kgurgul.openksef.buddy.domain.ReminderSettings
import com.kgurgul.openksef.buddy.domain.RescheduleRemindersInteractor
import com.kgurgul.openksef.buddy.domain.SyncProblem
import com.kgurgul.openksef.buddy.testInvoice
import com.kgurgul.openksef.common.TestDispatchersProvider
import com.kgurgul.openksef.data.local.db.AppDatabase
import com.kgurgul.openksef.data.local.db.getRoomDatabase
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** Stan synchronizacji, dziennik, notatki i przełączanie profilu na prawdziwym Room i Tink. */
class RoomBuddySyncAndAuditTest {

    private val dir: File = Files.createTempDirectory("buddy-sync").toFile()
    private val opened = mutableListOf<AppDatabase>()
    private val scopes = mutableListOf<CoroutineScope>()
    private val cipher = JvmBuddyCipher(File(dir, "keys"))
    private val firm = BuddyProfile(BuddyEnvironment.TEST, "1111111111")
    private val otherFirm = BuddyProfile(BuddyEnvironment.TEST, "2222222222")

    @AfterTest
    fun tearDown() {
        scopes.forEach { it.cancel() }
        opened.forEach { it.close() }
        dir.deleteRecursively()
    }

    private fun db(): AppDatabase =
        getRoomDatabase(Room.databaseBuilder<AppDatabase>(name = File(dir, "test.db").absolutePath))
            .also { opened += it }

    private fun scope() = CoroutineScope(SupervisorJob()).also { scopes += it }

    @Test
    fun syncDetails_surviveReopen() = runBlocking {
        val profiles = InMemoryBuddyProfileProvider(firm)
        val store = RoomBuddySyncStateStore(db().buddyDao(), cipher, profiles, scope())
        store.update {
            it.copy(
                cursor = "2026-12-21T10:15:30.123456+00:00",
                historyFrom = "2026-11-21T10:00:00Z",
                initialReviewPending = true,
                problem = SyncProblem.RATE_LIMITED,
                firstImportDone = true,
            )
        }

        val reopened = RoomBuddySyncStateStore(db().buddyDao(), cipher, profiles, scope())
        val state = reopened.current()

        assertEquals("2026-12-21T10:15:30.123456+00:00", state.cursor)
        assertEquals("2026-11-21T10:00:00Z", state.historyFrom)
        assertTrue(state.initialReviewPending)
        assertEquals(SyncProblem.RATE_LIMITED, state.problem)
        assertTrue(state.firstImportDone)
    }

    @Test
    fun auditLog_isPerProfileNewestFirstAndCapped() = runBlocking {
        val profiles = InMemoryBuddyProfileProvider(firm)
        val audit = RoomBuddyAuditLog(db().buddyDao(), cipher, profiles)
        repeat(BuddyAuditLog.MAX_ENTRIES + 5) { i ->
            audit.record(
                AuditEntry(
                    Instant.fromEpochSeconds(i.toLong()),
                    AuditEvent.METADATA_PAGE,
                    count = i,
                )
            )
        }
        audit.record(
            AuditEntry(Instant.fromEpochSeconds(10_000), AuditEvent.SERVER_ERROR, code = 503)
        )

        val entries = audit.entries.first()
        assertEquals(BuddyAuditLog.MAX_ENTRIES, entries.size)
        assertEquals(AuditEvent.SERVER_ERROR, entries.first().event)
        assertEquals(503, entries.first().code)

        profiles.activate(otherFirm)
        assertTrue(audit.entries.first().isEmpty())
    }

    @Test
    fun deleteProfileData_removesAuditOfThatProfileOnly() = runBlocking {
        val database = db()
        val profiles = InMemoryBuddyProfileProvider(firm)
        val audit = RoomBuddyAuditLog(database.buddyDao(), cipher, profiles)
        val store = RoomBuddyInvoiceStore(database.buddyDao(), cipher, profiles)
        audit.record(AuditEntry(Instant.fromEpochSeconds(1), AuditEvent.SYNC_STARTED))
        profiles.activate(otherFirm)
        audit.record(AuditEntry(Instant.fromEpochSeconds(2), AuditEvent.SYNC_STARTED))
        profiles.activate(firm)

        store.deleteProfileData()

        assertTrue(audit.entries.first().isEmpty())
        profiles.activate(otherFirm)
        assertEquals(1, audit.entries.first().size)
    }

    @Test
    fun noteIsEncryptedAndSurvivesReopen() = runBlocking {
        val database = db()
        val profiles = InMemoryBuddyProfileProvider(firm)
        val store = RoomBuddyInvoiceStore(database.buddyDao(), cipher, profiles)
        val localId = store.upsert(listOf(testInvoice(1))).added.single().localId

        store.setNote(localId, "zapłacone przelewem 12.03")

        val raw = database.buddyDao().decision(localId)!!.payload.decodeToString()
        assertFalse("przelewem" in raw)
        val reopened = RoomBuddyInvoiceStore(db().buddyDao(), cipher, profiles)
        assertEquals("zapłacone przelewem 12.03", reopened.decisions.first()[localId]?.note)
    }

    @Test
    fun switchingProfile_showsOnlyThatFirmsInvoices() = runBlocking {
        val profiles = InMemoryBuddyProfileProvider(firm)
        val store = RoomBuddyInvoiceStore(db().buddyDao(), cipher, profiles)
        store.upsert(listOf(testInvoice(1)))

        profiles.activate(otherFirm)
        assertTrue(store.invoices.first().isEmpty())
        store.upsert(listOf(testInvoice(2), testInvoice(3)))
        assertEquals(2, store.invoices.first().size)

        profiles.deactivate()
        assertTrue(store.invoices.first().isEmpty())

        profiles.activate(firm)
        assertEquals(listOf("KSEF-1"), store.invoices.first().map { it.invoice.ksefNumber })
    }

    @Test
    fun noActiveProfile_hasEmptySyncState() = runBlocking {
        val profiles = InMemoryBuddyProfileProvider(null)
        val store = RoomBuddySyncStateStore(db().buddyDao(), cipher, profiles, scope())
        assertNull(store.state.value.cursor)
    }

    /**
     * Regresja: pierwsze uruchomienie po aktualizacji (brak aktywnego profilu). Planowanie
     * przypomnień przy starcie czytało stan synchronizacji i zamykało aplikację wyjątkiem.
     */
    @Test
    fun noActiveProfile_startupReminderPlanning_doesNotThrow() = runBlocking {
        val profiles = InMemoryBuddyProfileProvider(null)
        val dao = db().buddyDao()
        val invoices = RoomBuddyInvoiceStore(dao, cipher, profiles)
        val settings = RoomReminderSettingsStore(dao, cipher, profiles, scope())
        val log = RoomBuddyNotificationLog(dao, cipher, profiles)
        val sync = RoomBuddySyncStateStore(dao, cipher, profiles, scope())
        val audit = RoomBuddyAuditLog(dao, cipher, profiles)
        val calendar = calendarAt()
        val scheduler = RecordingScheduler()
        val finder =
            DueReminderFinder(invoices, PaymentClassifier(), ReminderPlanner(), settings, log, sync)
        val reschedule =
            RescheduleRemindersInteractor(
                TestDispatchersProvider(Dispatchers.Unconfined),
                finder,
                ReminderPlanner(),
                log,
                FakeBuddyNotifier(),
                scheduler,
                calendar,
            )

        assertTrue(finder.snapshot(calendar.nowLocal()).pending.isEmpty())
        reschedule(Unit)

        // Odczyty dają wartości domyślne, zapisy bez profilu nic nie robią.
        assertEquals(BuddySyncState(), sync.current())
        assertEquals(ReminderSettings(), settings.current())
        sync.update { it.copy(firstImportDone = true) }
        settings.update { it.copy(enabled = false) }
        log.markDelivered(listOf("k"), TODAY)
        assertTrue(log.delivered(listOf("k")).isEmpty())
        log.prune(TODAY)
        audit.record(AuditEntry(Instant.fromEpochSeconds(1), AuditEvent.SYNC_STARTED))
        audit.clear()
        sync.clear()
        invoices.setNote("brak", "notatka")
        invoices.deleteProfileData()
        assertTrue(audit.entries.first().isEmpty())

        // Po zalogowaniu wszystko działa dla nowej firmy, bez śladów zapisów sprzed logowania.
        profiles.activate(firm)
        assertEquals(BuddySyncState(), sync.current())
        assertEquals(ReminderSettings(), settings.current())
    }

    private class RecordingScheduler : BuddyBackgroundScheduler {
        var checks = 0

        override fun ensurePeriodicWork() = Unit

        override fun scheduleReminderCheck(delay: Duration) {
            checks++
        }

        override fun cancelReminderCheck() = Unit

        override fun cancelAll() = Unit
    }
}
