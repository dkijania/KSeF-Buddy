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

import com.kgurgul.openksef.buddy.data.BuddyInvoiceSource
import com.kgurgul.openksef.buddy.data.BuddyInvoiceStore
import com.kgurgul.openksef.buddy.data.BuddyStorageUnavailableException
import com.kgurgul.openksef.common.IDispatchersProvider
import com.kgurgul.openksef.common.KsefLogger
import com.kgurgul.openksef.common.toSafeLogDescription
import com.kgurgul.openksef.domain.ResultInteractor
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant

/** Zasady pracy w tle. */
object BuddyBackgroundPolicy {
    /** Po tym czasie bez udanego odświeżenia dane uznajemy za możliwie nieaktualne. */
    val STALE_AFTER: Duration = 24.hours

    /** Jak długo trzymamy klucze doręczonych powiadomień. */
    const val LOG_RETENTION_DAYS = 14

    /** Klucz zdarzenia: automatyczny monit raz dziennie na dokument, własny raz na godzinę. */
    fun eventKey(reminder: BuddyReminder): String =
        if (reminder.isCustom) "custom|${reminder.localId}|${reminder.at}"
        else "auto|${reminder.localId}|${reminder.at.date}"

    fun syncProblemKey(day: kotlinx.datetime.LocalDate): String = "sync-problem|$day"
}

/**
 * Wspólny odczyt: aktualne oceny faktur, ustawienia i przypomnienia dzisiejsze, które już przypadły
 * (godzina minęła), a nie zostały doręczone. Wszystko liczone od nowa przy każdym uruchomieniu,
 * więc zapłata, wyciszenie i zmiana terminu są uwzględnione przed wysłaniem.
 */
class DueReminderFinder(
    private val store: BuddyInvoiceStore,
    private val classifier: PaymentClassifier,
    private val planner: ReminderPlanner,
    private val settingsStore: ReminderSettingsStore,
    private val log: BuddyNotificationLog,
    /** Po pierwszym imporcie z KSeF przypomnienia czekają na przejrzenie listy. */
    private val syncState: BuddySyncStateStore? = null,
) {
    class Snapshot(
        val now: LocalDateTime,
        val assessments: List<InvoiceAssessment>,
        val settings: ReminderSettings,
        val pending: List<DueReminder>,
    )

    suspend fun snapshot(now: LocalDateTime): Snapshot {
        val today = now.date
        val assessments =
            classifier.assessAll(store.invoices.first(), store.decisions.first(), today)
        val reviewPending = syncState?.current()?.initialReviewPending == true
        val settings =
            settingsStore.current().let { if (reviewPending) it.copy(enabled = false) else it }
        val due = assessments.flatMap { assessment ->
            planner
                .remindersOn(assessment, settings, today)
                .filter { it.at <= now }
                .map { DueReminder(it, assessment) }
        }
        val delivered = log.delivered(due.map { BuddyBackgroundPolicy.eventKey(it.reminder) })
        return Snapshot(
            now = now,
            assessments = assessments,
            settings = settings,
            pending = due.filter { BuddyBackgroundPolicy.eventKey(it.reminder) !in delivered },
        )
    }
}

/**
 * @property notifiedLocalIds faktury, o których właśnie powiadomiono
 * @property blocked przypomnienia przypadały, ale system nie pozwolił ich pokazać (brak zgody,
 *   wyłączony kanał); nie są zapisane jako doręczone
 */
data class DeliveryOutcome(
    val notifiedLocalIds: Set<String> = emptySet(),
    val blocked: Boolean = false,
)

/**
 * Wysyła przypomnienia, które już przypadły. Dla jednej faktury najwyżej jeden monit automatyczny
 * dziennie; po kilku dniach przerwy liczy się tylko dzień bieżący, więc nie ma serii zaległych
 * alarmów. Kilka faktur naraz daje jedno zbiorcze powiadomienie.
 */
class DeliverDueRemindersInteractor(
    dispatchersProvider: IDispatchersProvider,
    private val finder: DueReminderFinder,
    private val log: BuddyNotificationLog,
    private val notifier: BuddyNotifier,
    private val calendar: BuddyCalendar,
) : ResultInteractor<Unit, DeliveryOutcome>() {

    override val dispatcher = dispatchersProvider.io

    // Alarm i zadanie WorkManager mogą ruszyć w tej samej chwili: jedno doręczenie naraz.
    override suspend fun doWork(params: Unit): DeliveryOutcome = deliveryLock.withLock { deliver() }

    private suspend fun deliver(): DeliveryOutcome {
        val now = calendar.nowLocal()
        log.prune(now.date.minus(BuddyBackgroundPolicy.LOG_RETENTION_DAYS, DateTimeUnit.DAY))
        val pending = finder.snapshot(now).pending
        if (pending.isEmpty()) return DeliveryOutcome()

        // Jedno powiadomienie na fakturę: najpóźniejsze z przypadających dziś.
        val perInvoice =
            pending
                .groupBy { it.reminder.localId }
                .values
                .map { group ->
                    group.maxBy { it.reminder.at }
                }
        val shown =
            if (perInvoice.size == 1) {
                val single = perInvoice.single()
                // Własne przypomnienie ma zadźwięczeć, nawet gdy poprzednie jeszcze wisi.
                if (single.reminder.isCustom) notifier.cancel(single.reminder.localId)
                notifier.showReminder(single.reminder, single.assessment)
            } else {
                notifier.showSummary(perInvoice)
            }
        if (!shown) return DeliveryOutcome(blocked = true)

        log.markDelivered(pending.map { BuddyBackgroundPolicy.eventKey(it.reminder) }, now.date)
        return DeliveryOutcome(notifiedLocalIds = perInvoice.map { it.reminder.localId }.toSet())
    }

    private companion object {
        val deliveryLock = Mutex()
    }
}

/**
 * Wynik planowania.
 *
 * @property nextCheckAt kiedy ma się odbyć najbliższe sprawdzenie; null, gdy nic nie czeka
 */
data class ReminderCheckPlan(val nextCheckAt: LocalDateTime?, val immediate: Boolean = false)

/**
 * Planuje jednorazowe sprawdzenie na godzinę najbliższego niedoręczonego przypomnienia. Zadanie
 * okresowe i tak działa co około godzinę, więc to tylko przyspiesza doręczenie.
 */
class RescheduleRemindersInteractor(
    dispatchersProvider: IDispatchersProvider,
    private val finder: DueReminderFinder,
    private val planner: ReminderPlanner,
    private val log: BuddyNotificationLog,
    private val notifier: BuddyNotifier,
    private val scheduler: BuddyBackgroundScheduler,
    private val calendar: BuddyCalendar,
) : ResultInteractor<Unit, ReminderCheckPlan>() {

    override val dispatcher = dispatchersProvider.io

    override suspend fun doWork(params: Unit): ReminderCheckPlan {
        val snapshot = finder.snapshot(calendar.nowLocal())
        val now = snapshot.now
        // Coś przypada teraz: sprawdź od razu. Bez zgody nie zapętlamy; czeka zadanie okresowe.
        if (snapshot.pending.isNotEmpty() && notifier.canPostNotifications()) {
            scheduler.scheduleReminderCheck(Duration.ZERO)
            return ReminderCheckPlan(nextCheckAt = now, immediate = true)
        }
        val candidates =
            planner
                .upcoming(snapshot.assessments, snapshot.settings, now)
                .filter { it.at > now }
                .take(MAX_CANDIDATES)
        val delivered = log.delivered(candidates.map(BuddyBackgroundPolicy::eventKey))
        val next = candidates.firstOrNull { BuddyBackgroundPolicy.eventKey(it) !in delivered }
        if (next == null) {
            scheduler.cancelReminderCheck()
            return ReminderCheckPlan(nextCheckAt = null)
        }
        val delay = next.at.toInstant(calendar.timeZone) - calendar.now()
        scheduler.scheduleReminderCheck(delay.coerceAtLeast(Duration.ZERO))
        return ReminderCheckPlan(nextCheckAt = next.at)
    }

    private companion object {
        const val MAX_CANDIDATES = 50
    }
}

/**
 * @property imported liczba nowych dokumentów; null, gdy pobranie się nie udało
 * @property newInvoicesNotified ile nowych faktur zgłoszono osobnym powiadomieniem
 */
data class BackgroundSyncOutcome(
    val imported: Int?,
    val delivery: DeliveryOutcome,
    val newInvoicesNotified: Int = 0,
    val syncProblemNotified: Boolean = false,
)

/**
 * Synchronizacja w tle: pobiera dokumenty, wysyła przypadające przypomnienia i zgłasza nowe faktury
 * jednym powiadomieniem. Faktura, o której właśnie przypomniano, nie jest drugi raz zgłaszana jako
 * nowa. Pierwszy import nie zgłasza „nowych” faktur.
 */
class BackgroundSyncInteractor(
    dispatchersProvider: IDispatchersProvider,
    private val source: BuddyInvoiceSource,
    private val audit: BuddyAuditLog,
    private val importInvoices: ImportBuddyInvoicesInteractor,
    private val deliverReminders: DeliverDueRemindersInteractor,
    private val syncState: BuddySyncStateStore,
    private val log: BuddyNotificationLog,
    private val notifier: BuddyNotifier,
    private val calendar: BuddyCalendar,
) : ResultInteractor<Unit, BackgroundSyncOutcome>() {

    override val dispatcher = dispatchersProvider.io

    override suspend fun doWork(params: Unit): BackgroundSyncOutcome {
        val firstImportDone = syncState.current().firstImportDone
        // Tryb „po otwarciu aplikacji”: bez sesji nie używamy zapamiętanego tokenu w tle.
        // Przypomnienia z zapisanych danych działają dalej.
        if (!source.canSyncInBackground()) {
            audit.recordQuietly(AuditEntry(calendar.now(), AuditEvent.BACKGROUND_SKIPPED))
            return BackgroundSyncOutcome(imported = null, delivery = deliverReminders(Unit))
        }
        val result = importInvoices(Unit)
        val delivery = deliverReminders(Unit)
        val imported = result.getOrNull()
        if (imported == null) {
            return BackgroundSyncOutcome(
                imported = null,
                delivery = delivery,
                syncProblemNotified = notifySyncProblemIfStale(),
            )
        }
        // Pierwszy import i starsza historia nie dają alarmu „nowa faktura”.
        val fresh =
            imported.alertable.map { it.localId }.filterNot { it in delivery.notifiedLocalIds }
        val notified =
            if (firstImportDone && fresh.isNotEmpty() && notifier.showNewInvoices(fresh.size)) {
                fresh.size
            } else {
                0
            }
        return BackgroundSyncOutcome(
            imported = imported.added.size,
            delivery = delivery,
            newInvoicesNotified = notified,
        )
    }

    private suspend fun notifySyncProblemIfStale(): Boolean {
        val lastSuccess = syncState.current().lastSuccessAt
        val stale =
            lastSuccess == null || calendar.now() - lastSuccess > BuddyBackgroundPolicy.STALE_AFTER
        if (!stale) return false
        val key = BuddyBackgroundPolicy.syncProblemKey(calendar.today())
        if (log.delivered(listOf(key)).isNotEmpty()) return false
        if (!notifier.showSyncProblem()) return false
        log.markDelivered(listOf(key), calendar.today())
        return true
    }
}

/** Prośba o natychmiastowe przeliczenie planu przypomnień, np. po udzieleniu zgody. */
fun interface BuddyReminderRefresher {
    fun refresh()
}

/**
 * Działa w procesie aplikacji: po każdej zmianie faktur, decyzji lub ustawień przelicza najbliższe
 * sprawdzenie przypomnień. Dzięki temu nowe własne przypomnienie, zapłata czy zmiana godziny od
 * razu zmieniają plan pracy w tle. [refresh] wymusza przeliczenie bez zmiany danych: zgoda na
 * powiadomienia udzielona po imporcie nie jest zmianą danych, a bez tego dzisiejsze przypomnienie
 * czekałoby na zadanie okresowe (do około godziny).
 */
@OptIn(FlowPreview::class)
class BuddyReminderCoordinator(
    private val store: BuddyInvoiceStore,
    private val settingsStore: ReminderSettingsStore,
    private val reschedule: RescheduleRemindersInteractor,
    private val scheduler: BuddyBackgroundScheduler,
    private val scope: CoroutineScope,
) : BuddyReminderRefresher {
    private val refreshRequests = MutableStateFlow(0)

    override fun refresh() {
        refreshRequests.update { it + 1 }
    }

    fun start() {
        scheduler.ensurePeriodicWork()
        scope.launch {
            combine(
                    store.invoices,
                    store.decisions,
                    settingsStore.settings,
                    refreshRequests,
                ) { _, _, _, _ ->
                    Unit
                }
                .debounce(RESCHEDULE_DEBOUNCE_MS)
                .catch { e -> reportBackgroundFailure(e) }
                .collectLatest {
                    try {
                        reschedule(Unit)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: BuddyStorageUnavailableException) {
                        // Lista pokazuje stan wymagający działania; tu nie ma czego planować.
                    } catch (e: Exception) {
                        // Planowanie w tle nie może zamknąć aplikacji. Następna zmiana danych
                        // (albo zadanie okresowe WorkManager) spróbuje ponownie.
                        reportBackgroundFailure(e)
                    }
                }
        }
    }

    private fun reportBackgroundFailure(e: Throwable) {
        if (e is BuddyStorageUnavailableException) return
        // Tylko typ błędu: bez komunikatu, który mógłby zawierać dane faktur.
        KsefLogger.w { "Buddy reminders: ${e.toSafeLogDescription()}" }
    }

    private companion object {
        const val RESCHEDULE_DEBOUNCE_MS = 500L
    }
}
