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
import com.kgurgul.openksef.buddy.TODAY
import com.kgurgul.openksef.buddy.data.db.BuddyJson
import com.kgurgul.openksef.buddy.data.db.DecisionPayload
import com.kgurgul.openksef.buddy.data.db.InvoicePayload
import com.kgurgul.openksef.buddy.data.db.toDomain
import com.kgurgul.openksef.buddy.domain.DocumentStatus
import com.kgurgul.openksef.buddy.domain.LocalDecision
import com.kgurgul.openksef.buddy.domain.OverdueRepeat
import com.kgurgul.openksef.buddy.domain.PaymentDataProblem
import com.kgurgul.openksef.buddy.domain.ReminderSettings
import com.kgurgul.openksef.buddy.plusDays
import com.kgurgul.openksef.buddy.testInvoice
import com.kgurgul.openksef.data.local.db.AppDatabase
import com.kgurgul.openksef.data.local.db.getRoomDatabase
import com.kgurgul.openksef.domain.money.Money
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

/** Prawdziwy Room (bundled SQLite) w katalogu tymczasowym i prawdziwy Tink. Dane fikcyjne. */
class RoomBuddyInvoiceStoreTest {

    private val dir: File = Files.createTempDirectory("buddy-store").toFile()
    private val dbFile = File(dir, "test.db")
    private val keysDir = File(dir, "keys")
    private val opened = mutableListOf<AppDatabase>()
    private val scopes = mutableListOf<CoroutineScope>()

    @AfterTest
    fun tearDown() {
        // Najpierw obserwatorzy, potem baza: zamknięcie bazy pod aktywnym zapytaniem psuje SQLite.
        scopes.forEach { it.cancel() }
        opened.forEach { it.close() }
        dir.deleteRecursively()
    }

    private fun openDatabase(): AppDatabase =
        getRoomDatabase(Room.databaseBuilder<AppDatabase>(name = dbFile.absolutePath)).also {
            opened += it
        }

    private fun store(
        db: AppDatabase,
        profile: BuddyProfile = BuddyProfile.DEMO,
        cipher: BuddyCipher = JvmBuddyCipher(keysDir),
    ) = RoomBuddyInvoiceStore(db.buddyDao(), cipher, profile)

    private fun settingsStore(db: AppDatabase, profile: BuddyProfile = BuddyProfile.DEMO) =
        RoomReminderSettingsStore(
            db.buddyDao(),
            JvmBuddyCipher(keysDir),
            profile,
            CoroutineScope(SupervisorJob()).also { scopes += it },
        )

    private val reminder = LocalDateTime(TODAY.plusDays(2), LocalTime(8, 30))
    private val paidAt = Instant.parse("2026-12-20T09:15:00Z")

    @Test
    fun `invoices and decisions survive closing and reopening the database`(): Unit = runBlocking {
        val db = openDatabase()
        val first = store(db)
        val added = first.upsert(listOf(testInvoice(1, listOf(TODAY)), testInvoice(2))).added
        first.markPaid(added[0].localId, paidAt)
        first.addCustomReminder(added[1].localId, reminder)
        first.setAutoRemindersOff(added[1].localId, true)
        db.close()

        val reopened = store(openDatabase())
        val invoices = reopened.invoices.first()
        assertEquals(listOf("KSEF-1", "KSEF-2"), invoices.map { it.invoice.ksefNumber })
        assertEquals(testInvoice(1, listOf(TODAY)), invoices[0].invoice)
        val decisions = reopened.decisions.first()
        assertEquals(paidAt, decisions.getValue(added[0].localId).markedPaidAt)
        assertEquals(listOf(reminder), decisions.getValue(added[1].localId).customReminders)
        assertTrue(decisions.getValue(added[1].localId).autoRemindersOff)
    }

    @Test
    fun `re-import updates document data but never local decisions`(): Unit = runBlocking {
        val store = store(openDatabase())
        val id = store.upsert(listOf(testInvoice(1, listOf(TODAY)))).added.single().localId
        store.markPaid(id, paidAt)
        store.addCustomReminder(id, reminder)

        val result = store.upsert(listOf(testInvoice(1, listOf(TODAY.plusDays(5))), testInvoice(3)))

        assertEquals(1, result.alreadyKnown)
        assertEquals(listOf("KSEF-3"), result.added.map { it.invoice.ksefNumber })
        val invoices = store.invoices.first()
        assertEquals(id, invoices.first { it.invoice.ksefNumber == "KSEF-1" }.localId)
        assertEquals(
            listOf(TODAY.plusDays(5)),
            invoices.first { it.localId == id }.invoice.payment.dueDates,
        )
        val decision = store.decisions.first().getValue(id)
        assertEquals(paidAt, decision.markedPaidAt)
        assertEquals(listOf(reminder), decision.customReminders)
    }

    @Test
    fun `stage 2 fields survive reopening`(): Unit = runBlocking {
        val db = openDatabase()
        val parsed =
            testInvoice(1).let {
                it.copy(
                    payment =
                        it.payment.copy(
                            dueDescriptions = listOf("14 dni od: dostawy"),
                            partiallyPaid = true,
                            partiallyPaidAmount = Money.fromMinorUnits(500_00),
                            problems = setOf(PaymentDataProblem.INVALID_DUE_DATE),
                        ),
                    documentStatus = DocumentStatus.LOADED,
                    parserVersion = 1,
                )
            }
        val unsupported = testInvoice(2).copy(documentStatus = DocumentStatus.UNSUPPORTED)
        val first = store(db)
        val added = first.upsert(listOf(parsed, unsupported)).added
        first.setManualDueDate(added[0].localId, TODAY.plusDays(4))
        first.setIgnored(added[1].localId, paidAt)
        db.close()

        val reopened = store(openDatabase())
        val invoices = reopened.invoices.first().map { it.invoice }
        assertEquals(listOf(parsed, unsupported), invoices)
        val decisions = reopened.decisions.first()
        assertEquals(TODAY.plusDays(4), decisions.getValue(added[0].localId).manualDueDate)
        assertEquals(paidAt, decisions.getValue(added[1].localId).ignoredAt)

        reopened.setIgnored(added[1].localId, null)
        reopened.setManualDueDate(added[0].localId, null)
        assertTrue(reopened.decisions.first().isEmpty())
    }

    @Test
    fun `payloads written before stage 2 are still readable`() {
        val oldInvoice =
            """{"v":1,"ksefNumber":"K-1","invoiceNumber":"FV/1","sellerName":"Fikcyjny",""" +
                """"sellerNip":"1111111111","issueDate":"2026-12-01","grossMinor":12300,""" +
                """"currency":"PLN","kind":"REGULAR","dueDates":["2026-12-28"]}"""
        val invoice = BuddyJson.decodeFromString<InvoicePayload>(oldInvoice).toDomain()
        assertEquals(DocumentStatus.LOADED, invoice.documentStatus)
        assertEquals(0, invoice.parserVersion)
        assertTrue(invoice.payment.problems.isEmpty())
        assertEquals(null, invoice.payment.partiallyPaidAmount)

        val oldDecision = """{"v":1,"markedPaidAt":null,"customReminders":[]}"""
        val decision = BuddyJson.decodeFromString<DecisionPayload>(oldDecision).toDomain()
        assertEquals(LocalDecision(), decision)

        // Wartość z nowszej wersji aplikacji nie psuje odczytu: dokument trafia do sprawdzenia.
        val newer = oldInvoice.replace("}", ""","documentStatus":"FUTURE","problems":["X"]}""")
        val fromNewer = BuddyJson.decodeFromString<InvoicePayload>(newer).toDomain()
        assertEquals(DocumentStatus.UNSUPPORTED, fromNewer.documentStatus)
        assertEquals(setOf(PaymentDataProblem.CONFLICTING_FLAGS), fromNewer.payment.problems)
    }

    @Test
    fun `empty decision is removed and unknown invoice is rejected`(): Unit = runBlocking {
        val store = store(openDatabase())
        val id = store.upsert(listOf(testInvoice(1))).added.single().localId
        store.markPaid(id, paidAt)
        store.clearPaidMark(id)
        assertTrue(store.decisions.first().isEmpty())
        assertFailsWith<IllegalArgumentException> { store.markPaid("nope", paidAt) }
    }

    @Test
    fun `profiles do not see each other's documents or decisions`(): Unit = runBlocking {
        val db = openDatabase()
        val demo = store(db, BuddyProfile.DEMO)
        val test = store(db, BuddyProfile(BuddyEnvironment.TEST, "1111111111"))
        val prod = store(db, BuddyProfile(BuddyEnvironment.PRODUCTION, "1111111111"))
        val demoId = demo.upsert(listOf(testInvoice(1), testInvoice(2))).added.first().localId
        demo.markPaid(demoId, paidAt)

        // Ten sam numer KSeF w innym profilu to osobny dokument.
        val testResult = test.upsert(listOf(testInvoice(1)))

        assertEquals(1, testResult.added.size)
        assertEquals(listOf("KSEF-1"), test.invoices.first().map { it.invoice.ksefNumber })
        assertTrue(test.decisions.first().isEmpty())
        assertTrue(prod.invoices.first().isEmpty())
        assertFailsWith<IllegalArgumentException> { test.markPaid(demoId, paidAt) }
        assertEquals(2, demo.invoices.first().size)
    }

    @Test
    fun `database files contain no plain invoice data`(): Unit = runBlocking {
        val db = openDatabase()
        val store = store(db, BuddyProfile(BuddyEnvironment.TEST, "5250001009"))
        val invoice =
            testInvoice(7, listOf(TODAY), sellerName = "Fikcyjna Hurtownia Testowa")
                .copy(
                    ksefNumber = "5250001009-20261221-ABCDEF123456-7A",
                    invoiceNumber = "FV/TEST/2026/987654",
                    sellerNip = "9876543210",
                    currency = "PLN",
                )
        val id = store.upsert(listOf(invoice)).added.single().localId
        store.addCustomReminder(id, reminder)
        store.invoices.first()
        db.close()

        val bytes =
            dir.listFiles()!!
                .filter { it.isFile }
                .fold(ByteArray(0)) { acc, f -> acc + f.readBytes() }
        val content = String(bytes, Charsets.ISO_8859_1)
        listOf(
                "Fikcyjna Hurtownia",
                "Hurtownia",
                "5250001009",
                "ABCDEF123456",
                "FV/TEST",
                "987654",
                "9876543210",
                "2026-12-23T08:30",
            )
            .forEach { secret -> assertFalse(content.contains(secret), "found: $secret") }
        // Sanity: plik bazy faktycznie zawiera nasze tabele.
        assertTrue(content.contains("buddy_invoice"))
    }

    @Test
    fun `unavailable key reports an error and keeps the data`(): Unit = runBlocking {
        val db = openDatabase()
        store(db).upsert(listOf(testInvoice(1), testInvoice(2)))

        // Inne klucze (np. po utracie klucza z Keystore): odczyt się nie udaje.
        val otherKeys = JvmBuddyCipher(File(dir, "other-keys"))
        val broken = RoomBuddyInvoiceStore(db.buddyDao(), otherKeys, BuddyProfile.DEMO)
        assertTrue(broken.invoices.first().isEmpty(), "another key sees another profile id")

        val wrongAead =
            object : BuddyCipher by JvmBuddyCipher(keysDir) {
                override fun decrypt(ciphertext: ByteArray, associatedData: ByteArray) =
                    throw BuddyStorageUnavailableException()
            }
        val failing = RoomBuddyInvoiceStore(db.buddyDao(), wrongAead, BuddyProfile.DEMO)
        assertFailsWith<BuddyStorageUnavailableException> { failing.invoices.first() }

        // Nic nie zostało skasowane ani nadpisane.
        assertEquals(2, store(db).invoices.first().size)
    }

    @Test
    fun `deleting profile data removes only that profile`(): Unit = runBlocking {
        val db = openDatabase()
        val demo = store(db)
        val test = store(db, BuddyProfile(BuddyEnvironment.TEST, "1111111111"))
        val id = demo.upsert(listOf(testInvoice(1))).added.single().localId
        demo.markPaid(id, paidAt)
        test.upsert(listOf(testInvoice(2)))

        demo.deleteProfileData()

        assertTrue(demo.invoices.first().isEmpty())
        assertTrue(demo.decisions.first().isEmpty())
        assertEquals(1, test.invoices.first().size)
    }

    @Test
    fun `reminder settings persist per profile`(): Unit = runBlocking {
        val db = openDatabase()
        val custom =
            ReminderSettings(
                time = LocalTime(7, 45),
                daysBefore = setOf(14, 2),
                onDueDay = false,
                overdueRepeat = OverdueRepeat.WEEKLY,
                remindToCheck = false,
            )
        settingsStore(db).update { custom }
        scopes.forEach { it.cancel() }
        db.close()

        val reopened = openDatabase()
        assertEquals(custom, settingsStore(reopened).current())
        val fromFlow = settingsStore(reopened).settings.first { it == custom }
        assertEquals(custom, fromFlow)
        assertEquals(
            ReminderSettings(),
            settingsStore(reopened, BuddyProfile(BuddyEnvironment.TEST, "1")).current(),
        )
    }

    @Test
    fun `notification log and sync state persist per profile and are deleted with data`(): Unit =
        runBlocking {
            val db = openDatabase()
            val cipher = JvmBuddyCipher(keysDir)
            val log = RoomBuddyNotificationLog(db.buddyDao(), cipher, BuddyProfile.DEMO)
            val otherLog =
                RoomBuddyNotificationLog(
                    db.buddyDao(),
                    cipher,
                    BuddyProfile(BuddyEnvironment.TEST, "1"),
                )
            log.markDelivered(listOf("auto|a|2026-12-20", "auto|a|2026-12-21"), TODAY)
            log.markDelivered(listOf("old"), TODAY.plusDays(-30))
            val sync =
                RoomBuddySyncStateStore(
                    db.buddyDao(),
                    cipher,
                    BuddyProfile.DEMO,
                    CoroutineScope(SupervisorJob()).also { scopes += it },
                )
            sync.update { it.copy(lastSuccessAt = paidAt, firstImportDone = true) }

            assertEquals(
                setOf("auto|a|2026-12-21", "old"),
                log.delivered(listOf("auto|a|2026-12-21", "old", "missing")),
            )
            assertTrue(otherLog.delivered(listOf("old")).isEmpty())
            log.prune(TODAY.plusDays(-14))
            assertTrue(log.delivered(listOf("old")).isEmpty())
            assertEquals(paidAt, sync.current().lastSuccessAt)
            assertTrue(sync.current().firstImportDone)

            store(db).deleteProfileData()

            assertTrue(log.delivered(listOf("auto|a|2026-12-21")).isEmpty())
            assertEquals(com.kgurgul.openksef.buddy.domain.BuddySyncState(), sync.current())
        }
}
