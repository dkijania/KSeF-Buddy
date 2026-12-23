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

import com.kgurgul.openksef.buddy.data.BuddyInvoiceStore
import com.kgurgul.openksef.buddy.data.BuddyProfileProvider
import com.kgurgul.openksef.buddy.data.ImportResult
import com.kgurgul.openksef.buddy.data.ensureGeneration
import com.kgurgul.openksef.buddy.data.xml.BuddyFaParser
import com.kgurgul.openksef.buddy.domain.AuditEntry
import com.kgurgul.openksef.buddy.domain.AuditEvent
import com.kgurgul.openksef.buddy.domain.BuddyAuditLog
import com.kgurgul.openksef.buddy.domain.BuddyCalendar
import com.kgurgul.openksef.buddy.domain.BuddyInvoice
import com.kgurgul.openksef.buddy.domain.BuddyInvoiceKind
import com.kgurgul.openksef.buddy.domain.BuddySyncStateStore
import com.kgurgul.openksef.buddy.domain.DocumentStatus
import com.kgurgul.openksef.buddy.domain.StoredInvoice
import com.kgurgul.openksef.buddy.domain.SyncProblem
import com.kgurgul.openksef.buddy.domain.recentDocumentFetches
import com.kgurgul.openksef.buddy.domain.recordQuietly
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.toLocalDateTime

/** Synchronizacja przerwana z powodu [problem]; zapisane wcześniej strony zostają. */
class BuddySyncException(val problem: SyncProblem, cause: Throwable? = null) :
    Exception("Synchronizacja: $problem", cause)

/**
 * Przyrostowa synchronizacja faktur otrzymanych z KSeF.
 *
 * 1. Metadane: `Subject2`, data `PermanentStorage`, rosnąco, ograniczone do HWM. Pierwszy przebieg
 *    zaczyna [KsefSyncPolicy.initialHistory] wstecz, kolejne od zapisanego kursora. Górna granica
 *    jest stała dla wszystkich stron jednego okna (HWM z pierwszej strony albo koniec okna).
 * 2. Każda strona trafia do magazynu od razu; nowe faktury mają status [DocumentStatus.PENDING], co
 *    jest zarazem trwałą kolejką pobierania XML.
 * 3. Kursor przesuwa się dopiero po przejściu całego okna i tylko do granicy potwierdzonej przez
 *    KSeF. Przy obcięciu (`isTruncated`) okno zaczyna się od ostatniej daty zapisu, a stronicowanie
 *    od nowa; brak postępu przerywa przebieg bez ruszania kursora.
 * 4. Kolejka XML: niezależna od kursora, z odstępem między pobraniami i godzinnym budżetem
 *    zapamiętanym między przebiegami (limit KSeF), Retry-After dla 429, narastającą przerwą dla
 *    sieci i 5xx; 403 i błędny dokument nie są ponawiane bez końca.
 *
 * Przed każdym zapisem sprawdzana jest generacja profilu: po wylogowaniu lub zmianie firmy przebieg
 * kończy się bez zapisu. Jednocześnie działa najwyżej jeden przebieg.
 */
class KsefSyncEngine(
    private val gateway: BuddyKsefGateway,
    private val syncState: BuddySyncStateStore,
    private val profiles: BuddyProfileProvider,
    private val audit: BuddyAuditLog,
    private val calendar: BuddyCalendar,
    private val policy: KsefSyncPolicy = KsefSyncPolicy(),
) {
    private val runLock = Mutex()

    suspend fun run(store: BuddyInvoiceStore): ImportResult = runLock.withLock {
        Run(store, profiles.generation).execute()
    }

    private inner class Run(private val store: BuddyInvoiceStore, private val generation: Long) {
        private val known = HashSet<String>()
        private val added = mutableListOf<StoredInvoice>()
        private val alertable = mutableListOf<StoredInvoice>()
        private var alreadyKnown = 0
        private var metadataRequests = 0
        private var budgetExhausted = false
        private var problem: SyncProblem? = null

        private fun guard() = profiles.ensureGeneration(generation)

        private suspend fun log(event: AuditEvent, count: Int? = null, code: Int? = null) {
            guard()
            audit.recordQuietly(AuditEntry(calendar.now(), event, count, code))
        }

        suspend fun execute(): ImportResult {
            log(AuditEvent.SYNC_STARTED)
            known += store.invoices.first().map { it.invoice.ksefNumber }
            val state = syncState.current()
            val initial = !state.firstImportDone
            val start =
                state.cursor
                    ?: state.historyFrom
                    ?: (calendar.now() - policy.initialHistory).toString()
            if (state.historyFrom == null) {
                guard()
                syncState.update { it.copy(historyFrom = start) }
            }
            val complete =
                try {
                    val forward = syncForward(start, silent = initial)
                    if (forward) syncRequestedHistory()
                    fetchDocuments()
                    forward
                } catch (e: BuddyKsefException) {
                    fail(problemOf(e), e)
                } catch (e: BuddySyncException) {
                    fail(e.problem, e)
                }
            guard()
            syncState.update { current ->
                current.copy(
                    problem = problem,
                    initialReviewPending =
                        current.initialReviewPending || (initial && complete && added.isNotEmpty()),
                )
            }
            log(
                if (complete) AuditEvent.SYNC_FINISHED else AuditEvent.SYNC_INCOMPLETE,
                count = added.size,
            )
            return ImportResult(
                added = added.toList(),
                alreadyKnown = alreadyKnown,
                alertable = alertable.toList(),
                complete = complete,
            )
        }

        private suspend fun fail(problem: SyncProblem, cause: Throwable): Nothing {
            guard()
            syncState.update { it.copy(problem = problem) }
            log(auditEventOf(problem), code = (cause as? BuddyKsefException)?.httpStatus)
            throw if (cause is BuddySyncException) cause else BuddySyncException(problem, cause)
        }

        /** Okna od [start] do HWM. True, gdy doszliśmy do granicy kompletności. */
        private suspend fun syncForward(start: String, silent: Boolean): Boolean {
            var cursor = start
            while (true) {
                val fromInstant = parseInstant(cursor)
                val windowEnd = fromInstant + policy.maxWindow
                val to = if (windowEnd < calendar.now()) windowEnd.toString() else null
                val confirmed = fetchWindow(cursor, to, silent) ?: return false
                if (parseInstant(confirmed) <= fromInstant) return true
                guard()
                syncState.update { it.copy(cursor = confirmed) }
                log(AuditEvent.CURSOR_ADVANCED)
                cursor = confirmed
                if (to == null || parseInstant(confirmed) < parseInstant(to)) return true
            }
        }

        /** Starsza historia na prośbę użytkowniczki: bez alarmów o „nowych” fakturach. */
        private suspend fun syncRequestedHistory() {
            val state = syncState.current()
            val from = state.historyRequestedFrom ?: return
            val to = state.historyFrom ?: return
            if (parseInstant(from) >= parseInstant(to)) {
                guard()
                syncState.update { it.copy(historyRequestedFrom = null) }
                return
            }
            val confirmed = fetchWindow(from, to, silent = true) ?: return
            if (parseInstant(confirmed) >= parseInstant(to)) {
                guard()
                syncState.update { it.copy(historyFrom = from, historyRequestedFrom = null) }
            }
        }

        /**
         * Przechodzi wszystkie strony okna. Zwraca granicę, do której okno jest kompletne, albo
         * null, gdy nie da się tego wykazać (brak HWM, wyczerpany limit zapytań).
         */
        private suspend fun fetchWindow(from: String, to: String?, silent: Boolean): String? {
            var pageFrom = from
            var offset = 0
            var upper = to
            var hwm: String? = null
            while (true) {
                if (metadataRequests >= policy.maxMetadataRequests) {
                    budgetExhausted = true
                    return null
                }
                metadataRequests++
                val page = withRetry {
                    gateway.queryReceived(pageFrom, upper, offset, policy.pageSize)
                }
                log(AuditEvent.METADATA_PAGE, count = page.items.size)
                if (hwm == null) hwm = page.hwm
                if (upper == null) upper = page.hwm
                save(page.items, silent)
                if (page.isTruncated) {
                    val last =
                        page.items
                            .mapNotNull { it.permanentStorageDate }
                            .maxByOrNull(::parseInstant)
                    if (last == null || parseInstant(last) <= parseInstant(pageFrom)) {
                        throw BuddySyncException(SyncProblem.NO_PROGRESS)
                    }
                    pageFrom = last
                    offset = 0
                    log(AuditEvent.WINDOW_RESTARTED)
                    continue
                }
                if (!page.hasMore) break
                offset++
            }
            val confirmedHwm = hwm
            val bound =
                when {
                    confirmedHwm == null -> null
                    to == null -> confirmedHwm
                    parseInstant(confirmedHwm) < parseInstant(to) -> confirmedHwm
                    else -> to
                }
            if (bound == null) problem = SyncProblem.INCOMPLETE
            return bound
        }

        private suspend fun save(items: List<RemoteInvoiceMeta>, silent: Boolean) {
            val fresh = items.filter { known.add(it.ksefNumber) }.map { it.toPendingInvoice() }
            alreadyKnown += items.size - fresh.size
            if (fresh.isEmpty()) return
            guard()
            val result = store.upsert(fresh)
            added += result.added
            if (!silent) alertable += result.added
        }

        /** Pobiera brakujące XML; przerwanie nie gubi kolejki (status PENDING zostaje). */
        private suspend fun fetchDocuments() {
            val queue =
                store.invoices
                    .first()
                    .filter { it.invoice.documentStatus == DocumentStatus.PENDING }
                    .sortedBy { it.invoice.issueDate }
            if (queue.isEmpty()) return
            val start = calendar.now()
            val recent = syncState.current().recentDocumentFetches(start)
            val budget = (policy.documentsPerHour - recent.size).coerceAtLeast(0)
            val pending = queue.take(minOf(policy.maxDocumentsPerRun, budget))
            if (queue.size > pending.size && pending.size < policy.maxDocumentsPerRun) {
                // Limit godzinowy KSeF: reszta w następnym przebiegu, bez błędu i bez 429.
                log(AuditEvent.DOCUMENTS_DEFERRED, count = queue.size - pending.size)
            }
            // Odstęp liczony także od pobrania z poprzedniego przebiegu (limit na minutę).
            recent.maxOrNull()?.let { last ->
                val wait = last + policy.documentSpacing - start
                if (wait.isPositive() && pending.isNotEmpty()) delay(wait)
            }
            var loaded = 0
            var unreadable = 0
            var failed = 0
            queue@ for ((index, stored) in pending.withIndex()) {
                if (index > 0) delay(policy.documentSpacing)
                val xml =
                    try {
                        withRetry {
                            recordDocumentFetch()
                            gateway.downloadXml(stored.invoice.ksefNumber)
                        }
                    } catch (e: BuddyKsefException) {
                        when (e.kind) {
                            BuddyKsefException.Kind.NOT_FOUND,
                            BuddyKsefException.Kind.REJECTED -> {
                                guard()
                                store.upsert(
                                    listOf(
                                        stored.invoice.copy(
                                            documentStatus = DocumentStatus.FETCH_FAILED
                                        )
                                    )
                                )
                                failed++
                                log(AuditEvent.DOCUMENT_FAILED, code = e.httpStatus)
                                continue@queue
                            }
                            else -> {
                                problem = problemOf(e)
                                log(auditEventOf(problemOf(e)), code = e.httpStatus)
                                break@queue
                            }
                        }
                    }
                val updated = BuddyFaParser.applyDocument(stored.invoice, xml)
                guard()
                store.upsert(listOf(updated))
                if (updated.documentStatus == DocumentStatus.UNSUPPORTED) unreadable++ else loaded++
            }
            if (loaded > 0) log(AuditEvent.DOCUMENTS_LOADED, count = loaded)
            if (unreadable > 0) log(AuditEvent.DOCUMENT_UNREADABLE, count = unreadable)
            if ((failed > 0 || unreadable > 0) && problem == null) {
                problem = SyncProblem.DOCUMENTS_FAILED
            }
        }

        /** Każda próba pobrania XML liczy się do limitu KSeF, także ponowienie. */
        private suspend fun recordDocumentFetch() {
            val now = calendar.now()
            guard()
            syncState.update { it.copy(documentFetches = it.recentDocumentFetches(now) + now) }
        }

        /** Krótkie 429 oraz przejściowe błędy sieci i 5xx ponawiamy w tym samym przebiegu. */
        private suspend fun <T> withRetry(block: suspend () -> T): T {
            var rateLimitWaits = 0
            var transientAttempts = 0
            while (true) {
                try {
                    return block()
                } catch (e: BuddyKsefException) {
                    when (e.kind) {
                        BuddyKsefException.Kind.RATE_LIMITED -> {
                            val wait = (e.retryAfterSeconds ?: DEFAULT_RETRY_AFTER_SECONDS).seconds
                            if (rateLimitWaits > 0 || wait > policy.maxInlineRetryAfter) throw e
                            log(AuditEvent.RATE_LIMITED, count = wait.inWholeSeconds.toInt())
                            rateLimitWaits++
                            delay(wait)
                        }
                        BuddyKsefException.Kind.NETWORK,
                        BuddyKsefException.Kind.SERVER -> {
                            if (transientAttempts >= policy.transientRetries) throw e
                            delay(policy.transientBackoff * (1 shl transientAttempts))
                            transientAttempts++
                        }
                        else -> throw e
                    }
                }
            }
        }

        private fun RemoteInvoiceMeta.toPendingInvoice(): BuddyInvoice =
            BuddyInvoice(
                ksefNumber = ksefNumber,
                invoiceNumber = invoiceNumber,
                sellerName = sellerName,
                sellerNip = sellerNip,
                issueDate =
                    issueDate
                        ?: permanentStorageDate
                            ?.let { parseInstantOrNull(it) }
                            ?.toLocalDateTime(BuddyCalendar.WARSAW)
                            ?.date
                        ?: calendar.today(),
                grossAmount = grossAmount,
                currency = currency,
                kind = kindOf(invoiceType),
                documentStatus = DocumentStatus.PENDING,
            )
    }

    private fun parseInstant(value: String): Instant =
        parseInstantOrNull(value) ?: throw BuddySyncException(SyncProblem.INCOMPLETE)

    companion object {
        private const val DEFAULT_RETRY_AFTER_SECONDS = 60

        internal fun parseInstantOrNull(value: String): Instant? =
            try {
                Instant.parse(value)
            } catch (_: IllegalArgumentException) {
                null
            }

        /** Rodzaj z metadanych; dokładny rodzaj i powiązania ustala potem parser XML. */
        internal fun kindOf(invoiceType: String?): BuddyInvoiceKind =
            when (invoiceType?.lowercase()) {
                "kor",
                "korzal",
                "korroz",
                "korpef" -> BuddyInvoiceKind.CORRECTION
                "zal" -> BuddyInvoiceKind.ADVANCE
                "roz" -> BuddyInvoiceKind.SETTLEMENT
                else -> BuddyInvoiceKind.REGULAR
            }

        fun problemOf(e: BuddyKsefException): SyncProblem =
            when (e.kind) {
                BuddyKsefException.Kind.UNAUTHORIZED -> SyncProblem.NEEDS_RECONNECT
                BuddyKsefException.Kind.FORBIDDEN -> SyncProblem.FORBIDDEN
                BuddyKsefException.Kind.RATE_LIMITED -> SyncProblem.RATE_LIMITED
                BuddyKsefException.Kind.NETWORK -> SyncProblem.NETWORK
                BuddyKsefException.Kind.SERVER -> SyncProblem.SERVER
                BuddyKsefException.Kind.NOT_FOUND,
                BuddyKsefException.Kind.REJECTED -> SyncProblem.INCOMPLETE
            }

        fun auditEventOf(problem: SyncProblem): AuditEvent =
            when (problem) {
                SyncProblem.NEEDS_RECONNECT -> AuditEvent.AUTH_REQUIRED
                SyncProblem.FORBIDDEN -> AuditEvent.FORBIDDEN
                SyncProblem.RATE_LIMITED -> AuditEvent.RATE_LIMITED
                SyncProblem.NETWORK -> AuditEvent.NETWORK_ERROR
                SyncProblem.SERVER -> AuditEvent.SERVER_ERROR
                SyncProblem.NO_PROGRESS -> AuditEvent.NO_PROGRESS
                SyncProblem.INCOMPLETE -> AuditEvent.SYNC_INCOMPLETE
                SyncProblem.DOCUMENTS_FAILED -> AuditEvent.DOCUMENT_FAILED
            }
    }
}
