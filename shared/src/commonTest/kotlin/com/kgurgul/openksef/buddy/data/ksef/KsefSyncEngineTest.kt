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

package com.kgurgul.openksef.buddy.data.ksef

import com.kgurgul.openksef.buddy.FixedClock
import com.kgurgul.openksef.buddy.TODAY
import com.kgurgul.openksef.buddy.data.BuddyEnvironment
import com.kgurgul.openksef.buddy.data.BuddyProfile
import com.kgurgul.openksef.buddy.data.BuddyProfileChangedException
import com.kgurgul.openksef.buddy.data.InMemoryBuddyInvoiceStore
import com.kgurgul.openksef.buddy.data.InMemoryBuddyProfileProvider
import com.kgurgul.openksef.buddy.data.xml.Fa3Xml
import com.kgurgul.openksef.buddy.domain.AuditEvent
import com.kgurgul.openksef.buddy.domain.BuddyCalendar
import com.kgurgul.openksef.buddy.domain.DocumentStatus
import com.kgurgul.openksef.buddy.domain.InMemoryBuddyAuditLog
import com.kgurgul.openksef.buddy.domain.InMemoryBuddySyncStateStore
import com.kgurgul.openksef.buddy.domain.SyncProblem
import com.kgurgul.openksef.buddy.domain.nextDocumentSlotAt
import com.kgurgul.openksef.buddy.warsawInstant
import com.kgurgul.openksef.domain.money.Money
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest

/**
 * Synchronizacja z podstawionymi odpowiedziami KSeF. Dane są fikcyjne. Opóźnienia (Retry-After,
 * odstępy) liczy wirtualny zegar testu.
 */
class KsefSyncEngineTest {

    private val now = warsawInstant(TODAY, 12)
    private val clock = FixedClock(now)
    private val calendar = BuddyCalendar(clock, BuddyCalendar.WARSAW)
    private val profile = BuddyProfile(BuddyEnvironment.TEST, "1111111111")
    private val profiles = InMemoryBuddyProfileProvider(profile)
    private val store = InMemoryBuddyInvoiceStore()
    private val syncState = InMemoryBuddySyncStateStore()
    private val audit = InMemoryBuddyAuditLog()
    private val gateway = FakeGateway()

    private fun engine(policy: KsefSyncPolicy = KsefSyncPolicy()) =
        KsefSyncEngine(gateway, syncState, profiles, audit, calendar, policy)

    private val start = (now - 30.days).toString()
    private val hwm1 = (now - 1.hours).toString()
    private val hwm2 = now.toString()

    private fun meta(n: Int, storedAt: String = (now - 2.days).toString()) =
        RemoteInvoiceMeta(
            ksefNumber = "KSEF-$n",
            invoiceNumber = "FV/$n",
            sellerName = "Dostawca $n",
            sellerNip = "0000000000",
            issueDate = TODAY,
            permanentStorageDate = storedAt,
            grossAmount = Money(100_00),
            currency = "PLN",
            invoiceType = "Vat",
        )

    private fun page(
        vararg items: RemoteInvoiceMeta,
        hasMore: Boolean = false,
        hwm: String? = hwm1,
        truncated: Boolean = false,
    ) = MetadataPage(items.toList(), hasMore = hasMore, isTruncated = truncated, hwm = hwm)

    private fun xml() = Fa3Xml.invoice()

    private suspend fun statusOf(n: Int): DocumentStatus =
        store.invoices.first().single { it.invoice.ksefNumber == "KSEF-$n" }.invoice.documentStatus

    @Test
    fun emptyPage_firstImport_movesCursorToHwm() = runTest {
        gateway.pages += { page() }

        val result = engine().run(store)

        assertTrue(result.complete)
        assertTrue(result.added.isEmpty())
        val call = gateway.queries.single()
        assertEquals(start, call.from)
        assertNull(call.to)
        assertEquals(0, call.offset)
        val state = syncState.current()
        assertEquals(hwm1, state.cursor)
        assertEquals(start, state.historyFrom)
        assertNull(state.problem)
    }

    @Test
    fun twoPagesWithDuplicate_keepsUpperBoundAndDeduplicates() = runTest {
        gateway.pages += { page(meta(1), meta(2), hasMore = true) }
        gateway.pages += { page(meta(2), meta(3), hwm = hwm2) }
        gateway.xml = { xml() }

        val result = engine().run(store)

        assertEquals(
            listOf("KSEF-1", "KSEF-2", "KSEF-3"),
            result.added.map { it.invoice.ksefNumber },
        )
        assertEquals(1, result.alreadyKnown)
        assertEquals(listOf(0, 1), gateway.queries.map { it.offset })
        // Górna granica stała dla wszystkich stron jednego przebiegu (HWM z pierwszej strony).
        assertEquals(hwm1, gateway.queries[1].to)
        assertEquals(hwm1, syncState.current().cursor)
        assertEquals(3, store.invoices.first().size)
    }

    @Test
    fun repeatedBoundary_doesNotDuplicateOrDowngradeLoadedDocument() = runTest {
        gateway.pages += { page(meta(1, storedAt = hwm1)) }
        gateway.xml = { xml() }
        engine().run(store)
        assertEquals(DocumentStatus.LOADED, statusOf(1))

        // Kolejny przebieg zaczyna od kursora; faktura na granicy wraca jeszcze raz.
        gateway.pages += { page(meta(1, storedAt = hwm1)) }
        val second = engine().run(store)

        assertEquals(hwm1, gateway.queries.last().from)
        assertTrue(second.added.isEmpty())
        assertEquals(1, second.alreadyKnown)
        assertEquals(1, store.invoices.first().size)
        assertEquals(DocumentStatus.LOADED, statusOf(1))
        assertEquals(1, gateway.downloads.size)
    }

    @Test
    fun delayedWrite_isPickedUpFromHwmNotFromPhoneClock() = runTest {
        gateway.pages += { page(hwm = hwm1) }
        engine().run(store)
        assertEquals(hwm1, syncState.current().cursor)

        // Faktura zapisana w KSeF później, z datą po poprzedniej granicy.
        clock.instant = now + 1.hours
        gateway.pages += { page(meta(5, storedAt = (now - 30.minutes).toString()), hwm = hwm2) }
        gateway.xml = { xml() }
        val result = engine().run(store)

        assertEquals(hwm1, gateway.queries.last().from)
        assertEquals(listOf("KSEF-5"), result.added.map { it.invoice.ksefNumber })
        assertEquals(hwm2, syncState.current().cursor)
    }

    @Test
    fun missingHwm_keepsCursorAndReportsIncomplete() = runTest {
        gateway.pages += { page(meta(1), hwm = null) }
        gateway.xml = { xml() }

        val result = engine().run(store)

        assertFalse(result.complete)
        assertNull(syncState.current().cursor)
        assertEquals(SyncProblem.INCOMPLETE, syncState.current().problem)
        assertEquals(1, result.added.size)
    }

    @Test
    fun truncation_narrowsWindowAndRestartsPaging() = runTest {
        val t1 = (now - 20.days).toString()
        gateway.pages += {
            page(
                meta(1, storedAt = (now - 25.days).toString()),
                meta(2, storedAt = t1),
                hasMore = true,
                truncated = true,
            )
        }
        gateway.pages += { page(meta(2, storedAt = t1), meta(3)) }
        gateway.xml = { xml() }

        val result = engine().run(store)

        assertTrue(result.complete)
        assertEquals(t1, gateway.queries[1].from)
        assertEquals(0, gateway.queries[1].offset)
        assertEquals(3, result.added.size)
        assertTrue(audit.all.any { it.event == AuditEvent.WINDOW_RESTARTED })
    }

    @Test
    fun truncationWithoutProgress_keepsCursorAndFails() = runTest {
        gateway.pages += { page(meta(1, storedAt = start), truncated = true, hasMore = true) }

        val error = assertFailsWith<BuddySyncException> { engine().run(store) }

        assertEquals(SyncProblem.NO_PROGRESS, error.problem)
        assertNull(syncState.current().cursor)
        assertEquals(SyncProblem.NO_PROGRESS, syncState.current().problem)
        // Strona przed błędem jest zapisana; następny przebieg jej nie zdubluje.
        assertEquals(1, store.invoices.first().size)
    }

    @Test
    fun interruptionBetweenPages_savesFirstPageAndKeepsCursor() = runTest {
        gateway.pages += { page(meta(1), meta(2), hasMore = true) }
        repeat(3) { gateway.pages += { throw BuddyKsefException(BuddyKsefException.Kind.NETWORK) } }

        val error = assertFailsWith<BuddySyncException> { engine().run(store) }

        assertEquals(SyncProblem.NETWORK, error.problem)
        assertNull(syncState.current().cursor)
        assertEquals(DocumentStatus.PENDING, statusOf(1))

        // Ponowienie zaczyna od tego samego miejsca i nie dubluje faktur.
        gateway.pages += { page(meta(1), meta(2), meta(3)) }
        gateway.xml = { xml() }
        val retry = engine().run(store)
        assertEquals(start, gateway.queries.last().from)
        assertEquals(listOf("KSEF-3"), retry.added.map { it.invoice.ksefNumber })
        assertEquals(3, store.invoices.first().size)
        assertEquals(hwm1, syncState.current().cursor)
    }

    @Test
    fun interruptionAfterMetadataWrite_queueSurvivesAndIsRetriedIndependently() = runTest {
        gateway.pages += { page(meta(1), meta(2)) }
        gateway.xml = { throw BuddyKsefException(BuddyKsefException.Kind.NETWORK) }

        val result = engine().run(store)

        // Metadane i kursor zapisane; dokumenty czekają w trwałej kolejce (status PENDING).
        assertTrue(result.complete)
        assertEquals(hwm1, syncState.current().cursor)
        assertEquals(DocumentStatus.PENDING, statusOf(1))
        assertEquals(SyncProblem.NETWORK, syncState.current().problem)

        gateway.pages += { page(hwm = hwm1) }
        gateway.xml = { xml() }
        engine().run(store)
        assertEquals(DocumentStatus.LOADED, statusOf(1))
        assertEquals(DocumentStatus.LOADED, statusOf(2))
        assertNull(syncState.current().problem)
    }

    @Test
    fun unauthorized_requiresReconnect() = runTest {
        gateway.pages += { throw BuddyKsefException(BuddyKsefException.Kind.UNAUTHORIZED, 401) }

        val error = assertFailsWith<BuddySyncException> { engine().run(store) }

        assertEquals(SyncProblem.NEEDS_RECONNECT, error.problem)
        assertEquals(1, gateway.queries.size)
        assertTrue(audit.all.any { it.event == AuditEvent.AUTH_REQUIRED && it.code == 401 })
    }

    @Test
    fun forbidden_isNotRetried() = runTest {
        gateway.pages += { throw BuddyKsefException(BuddyKsefException.Kind.FORBIDDEN, 403) }

        val error = assertFailsWith<BuddySyncException> { engine().run(store) }

        assertEquals(SyncProblem.FORBIDDEN, error.problem)
        assertEquals(1, gateway.queries.size)
    }

    @Test
    fun rateLimitedShortly_waitsRetryAfterAndContinues() = runTest {
        gateway.pages += { throw BuddyKsefException(BuddyKsefException.Kind.RATE_LIMITED, 429, 30) }
        gateway.pages += { page() }

        val result = engine().run(store)

        assertTrue(result.complete)
        assertEquals(30_000, currentTime)
        assertEquals(2, gateway.queries.size)
    }

    @Test
    fun rateLimitedLong_stopsWithoutWaiting() = runTest {
        gateway.pages += {
            throw BuddyKsefException(BuddyKsefException.Kind.RATE_LIMITED, 429, 3600)
        }

        val error = assertFailsWith<BuddySyncException> { engine().run(store) }

        assertEquals(SyncProblem.RATE_LIMITED, error.problem)
        assertEquals(0, currentTime)
        assertNull(syncState.current().cursor)
    }

    @Test
    fun serverError_retriesWithGrowingBackoff() = runTest {
        gateway.pages += { throw BuddyKsefException(BuddyKsefException.Kind.SERVER, 503) }
        gateway.pages += { throw BuddyKsefException(BuddyKsefException.Kind.SERVER, 503) }
        gateway.pages += { page() }

        engine().run(store)

        // 2 s, potem 4 s.
        assertEquals(6_000, currentTime)
        assertEquals(hwm1, syncState.current().cursor)
    }

    @Test
    fun persistentServerError_stopsAfterRetries() = runTest {
        repeat(5) {
            gateway.pages += { throw BuddyKsefException(BuddyKsefException.Kind.SERVER, 500) }
        }

        val error = assertFailsWith<BuddySyncException> { engine().run(store) }

        assertEquals(SyncProblem.SERVER, error.problem)
        assertEquals(3, gateway.queries.size)
    }

    @Test
    fun badXml_marksUnsupportedOnceAndKeepsMetadata() = runTest {
        gateway.pages += { page(meta(1)) }
        gateway.xml = { "<Faktura><nie-zamknieta>" }

        engine().run(store)

        assertEquals(DocumentStatus.UNSUPPORTED, statusOf(1))
        assertEquals(SyncProblem.DOCUMENTS_FAILED, syncState.current().problem)

        // Zły dokument nie jest pobierany w kółko.
        gateway.pages += { page() }
        engine().run(store)
        assertEquals(1, gateway.downloads.size)
    }

    @Test
    fun missingDocument_marksFetchFailedAndContinuesQueue() = runTest {
        gateway.pages += { page(meta(1), meta(2)) }
        gateway.xml = { number ->
            if (number == "KSEF-1") throw BuddyKsefException(BuddyKsefException.Kind.NOT_FOUND, 404)
            xml()
        }

        engine().run(store)

        assertEquals(DocumentStatus.FETCH_FAILED, statusOf(1))
        assertEquals(DocumentStatus.LOADED, statusOf(2))
    }

    @Test
    fun hourlyLimit_isRememberedAcrossRuns_andFreesAfterAnHour() = runTest {
        gateway.pages += { page(meta(1), meta(2), meta(3), meta(4), meta(5)) }
        gateway.xml = { xml() }
        val policy = KsefSyncPolicy(documentsPerHour = 3)

        engine(policy).run(store)
        assertEquals(3, gateway.downloads.size)
        assertEquals(3, syncState.current().documentFetches.size)
        assertEquals(now + 1.hours, syncState.current().nextDocumentSlotAt(now, 3))

        // Ponowne odświeżenie w tej samej godzinie nie pyta KSeF o treść (bez 429).
        gateway.pages += { page() }
        val second = engine(policy).run(store)
        assertTrue(second.complete)
        assertEquals(3, gateway.downloads.size)
        assertNull(syncState.current().problem)
        assertTrue(audit.all.any { it.event == AuditEvent.DOCUMENTS_DEFERRED && it.count == 2 })

        // Po godzinie limit się zwalnia, a stare wpisy znikają z pamięci.
        clock.instant = now + 61.minutes
        gateway.pages += { page() }
        engine(policy).run(store)
        assertEquals(5, gateway.downloads.size)
        assertEquals(2, syncState.current().documentFetches.size)
        assertNull(syncState.current().nextDocumentSlotAt(clock.instant, 3))
    }

    @Test
    fun documentQueue_isPacedAndLimitedPerRun() = runTest {
        gateway.pages += { page(meta(1), meta(2), meta(3)) }
        gateway.xml = { xml() }

        engine(KsefSyncPolicy(maxDocumentsPerRun = 2)).run(store)

        assertEquals(2, gateway.downloads.size)
        assertEquals(4_000, currentTime)
        assertEquals(
            1,
            store.invoices.first().count { it.invoice.documentStatus == DocumentStatus.PENDING },
        )
    }

    @Test
    fun logoutDuringDownload_stopsWithoutWriting() = runTest {
        gateway.pages += { page(meta(1)) }
        gateway.xml = {
            profiles.deactivate()
            xml()
        }

        assertFailsWith<BuddyProfileChangedException> { engine().run(store) }

        assertEquals(DocumentStatus.PENDING, statusOf(1))
    }

    @Test
    fun cancellation_isPropagated() = runTest {
        gateway.pages += { page(meta(1)) }
        gateway.xml = { throw CancellationException("anulowano") }

        assertFailsWith<CancellationException> { engine().run(store) }

        assertEquals(DocumentStatus.PENDING, statusOf(1))
    }

    @Test
    fun firstImport_isSilentAndWaitsForReview_laterImportsAlert() = runTest {
        gateway.pages += { page(meta(1), meta(2)) }
        gateway.xml = { xml() }

        val first = engine().run(store)

        assertTrue(first.alertable.isEmpty())
        assertTrue(syncState.current().initialReviewPending)

        syncState.update { it.copy(firstImportDone = true, initialReviewPending = false) }
        gateway.pages += { page(meta(3, storedAt = hwm2), hwm = hwm2) }
        val next = engine().run(store)

        assertEquals(listOf("KSEF-3"), next.alertable.map { it.invoice.ksefNumber })
        assertFalse(syncState.current().initialReviewPending)
    }

    @Test
    fun extendHistory_fetchesOlderWindowWithoutAlerts() = runTest {
        gateway.pages += { page() }
        engine().run(store)
        syncState.update { it.copy(firstImportDone = true) }
        val older = (now - 60.days).toString()
        syncState.update { it.copy(historyRequestedFrom = older) }

        gateway.pages += { page(hwm = hwm1) }
        gateway.pages += { page(meta(9, storedAt = (now - 45.days).toString()), hwm = hwm1) }
        gateway.xml = { xml() }
        val result = engine().run(store)

        val historyCall = gateway.queries.last()
        assertEquals(older, historyCall.from)
        assertEquals(start, historyCall.to)
        assertEquals(listOf("KSEF-9"), result.added.map { it.invoice.ksefNumber })
        assertTrue(result.alertable.isEmpty())
        assertEquals(older, syncState.current().historyFrom)
        assertNull(syncState.current().historyRequestedFrom)
    }

    @Test
    fun metadataBudget_stopsWithoutMovingCursor() = runTest {
        repeat(3) { i -> gateway.pages += { page(meta(i + 1), hasMore = true) } }
        gateway.xml = { xml() }

        val result = engine(KsefSyncPolicy(maxMetadataRequests = 2)).run(store)

        assertFalse(result.complete)
        assertEquals(2, gateway.queries.size)
        assertNull(syncState.current().cursor)
        assertFalse(syncState.current().initialReviewPending)
    }

    @Test
    fun longGap_isSplitIntoWindows() = runTest {
        val old = (now - 200.days).toString()
        syncState.update { it.copy(cursor = old, historyFrom = old, firstImportDone = true) }
        gateway.pages += { page(hwm = hwm2) }
        gateway.pages += { page(hwm = hwm2) }
        gateway.pages += { page(hwm = hwm1) }

        val result = engine().run(store)

        assertTrue(result.complete)
        assertEquals(3, gateway.queries.size)
        assertEquals((now - 110.days).toString(), gateway.queries[0].to)
        assertEquals((now - 110.days).toString(), gateway.queries[1].from)
        assertNull(gateway.queries[2].to)
        assertEquals(hwm1, syncState.current().cursor)
    }

    @Test
    fun audit_containsNoInvoiceData() = runTest {
        gateway.pages += { page(meta(1)) }
        gateway.xml = { xml() }

        engine().run(store)

        val events = audit.all.map { it.event }
        assertTrue(AuditEvent.SYNC_STARTED in events)
        assertTrue(AuditEvent.METADATA_PAGE in events)
        assertTrue(AuditEvent.DOCUMENTS_LOADED in events)
        assertTrue(AuditEvent.SYNC_FINISHED in events)
        // Wpis ma tylko rodzaj, liczbę i kod: nie ma pola na numer ani nazwę.
        assertTrue(audit.all.all { it.toString().contains("KSEF-").not() })
    }

    private class Query(val from: String, val to: String?, val offset: Int)

    private class FakeGateway : BuddyKsefGateway {
        val pages = ArrayDeque<suspend () -> MetadataPage>()
        var xml: suspend (String) -> String = { error("XML nieoczekiwany") }
        val queries = mutableListOf<Query>()
        val downloads = mutableListOf<String>()

        override suspend fun queryReceived(
            from: String,
            to: String?,
            pageOffset: Int,
            pageSize: Int,
        ): MetadataPage {
            queries += Query(from, to, pageOffset)
            val next = pages.removeFirstOrNull() ?: error("Brak odpowiedzi dla strony $pageOffset")
            return next()
        }

        override suspend fun downloadXml(ksefNumber: String): String {
            downloads += ksefNumber
            return xml(ksefNumber)
        }
    }
}
