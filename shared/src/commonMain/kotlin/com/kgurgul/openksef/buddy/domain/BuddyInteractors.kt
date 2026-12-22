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
import com.kgurgul.openksef.buddy.data.BuddyNoActiveProfileException
import com.kgurgul.openksef.buddy.data.BuddyProfileChangedException
import com.kgurgul.openksef.buddy.data.BuddyProfileProvider
import com.kgurgul.openksef.buddy.data.BuddyStorageUnavailableException
import com.kgurgul.openksef.buddy.data.ImportResult
import com.kgurgul.openksef.common.IDispatchersProvider
import com.kgurgul.openksef.domain.ImmutableInteractor
import com.kgurgul.openksef.domain.ResultInteractor
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

/**
 * Strumień ocen wszystkich faktur, posortowanych od najpilniejszych, na bieżący dzień w Warszawie.
 */
class ObserveBuddyInvoicesInteractor(
    dispatchersProvider: IDispatchersProvider,
    private val store: BuddyInvoiceStore,
    private val classifier: PaymentClassifier,
    private val calendar: BuddyCalendar,
) : ImmutableInteractor<Unit, List<InvoiceAssessment>>() {

    override val dispatcher = dispatchersProvider.default

    override fun createObservable(params: Unit): Flow<List<InvoiceAssessment>> =
        combine(store.invoices, store.decisions) { invoices, decisions ->
            classifier.assessAll(invoices, decisions, calendar.today())
        }
}

/**
 * Dla ekranów pomocniczych (szczegóły, ustawienia): przy niedostępnym kluczu pokazuj brak danych
 * zamiast błędu. Stan wymagający działania pokazuje lista.
 */
fun Flow<List<InvoiceAssessment>>.emptyWhenStorageUnavailable(): Flow<List<InvoiceAssessment>> =
    catch { e ->
        if (e is BuddyStorageUnavailableException) emit(emptyList()) else throw e
    }

/** Pobiera faktury ze źródła i zapisuje je lokalnie; duplikaty są pomijane, decyzje zostają. */
class ImportBuddyInvoicesInteractor(
    dispatchersProvider: IDispatchersProvider,
    private val source: BuddyInvoiceSource,
    private val store: BuddyInvoiceStore,
    private val syncState: BuddySyncStateStore,
    private val calendar: BuddyCalendar,
) : ResultInteractor<Unit, Result<ImportResult>>() {

    override val dispatcher = dispatchersProvider.io

    override suspend fun doWork(params: Unit): Result<ImportResult> {
        val attemptAt = calendar.now()
        val result =
            try {
                Result.success(source.importInto(store))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        // Po wylogowaniu lub zmianie firmy nic nie zapisujemy: stan należy już do innego profilu.
        val error = result.exceptionOrNull()
        if (error is BuddyProfileChangedException || error is BuddyNoActiveProfileException) {
            return result
        }
        // Stan odświeżania jest pomocniczy: jego błąd nie zmienia wyniku importu.
        runCatching {
            syncState.update { state ->
                val imported = result.getOrNull()
                if (imported != null) {
                    state.copy(
                        lastAttemptAt = attemptAt,
                        lastSuccessAt = attemptAt,
                        firstImportDone = state.firstImportDone || imported.complete,
                    )
                } else {
                    state.copy(lastAttemptAt = attemptAt, lastFailureAt = attemptAt)
                }
            }
        }
        return result
    }
}

/** Zmiany decyzji lokalnej: oznaczenie zapłaty, cofnięcie i przypomnienia faktury. */
class UpdateInvoiceDecisionInteractor(
    dispatchersProvider: IDispatchersProvider,
    private val store: BuddyInvoiceStore,
    private val notifier: BuddyNotifier,
    private val calendar: BuddyCalendar,
) : ResultInteractor<UpdateInvoiceDecisionInteractor.Params, Unit>() {

    sealed interface Params {
        val localId: String

        data class MarkPaid(override val localId: String) : Params

        data class ClearPaidMark(override val localId: String) : Params

        data class AddCustomReminder(override val localId: String, val at: LocalDateTime) : Params

        data class RemoveCustomReminder(override val localId: String, val at: LocalDateTime) :
            Params

        data class SetAutoReminders(override val localId: String, val enabled: Boolean) : Params

        /** Ręczny termin przypomnień „Sprawdź dokument”; null usuwa. */
        data class SetManualDueDate(override val localId: String, val date: LocalDate?) : Params

        data class Ignore(override val localId: String) : Params

        data class Unignore(override val localId: String) : Params

        data class SetNote(override val localId: String, val note: String) : Params
    }

    override val dispatcher = dispatchersProvider.io

    override suspend fun doWork(params: Params) {
        when (params) {
            is Params.MarkPaid -> {
                store.markPaid(params.localId, calendar.now())
                // Po zapłacie aktywny alert od razu znika.
                notifier.cancel(params.localId)
            }
            is Params.ClearPaidMark -> store.clearPaidMark(params.localId)
            is Params.AddCustomReminder -> store.addCustomReminder(params.localId, params.at)
            is Params.RemoveCustomReminder -> {
                store.removeCustomReminder(params.localId, params.at)
                notifier.cancel(params.localId)
            }
            is Params.SetAutoReminders -> {
                store.setAutoRemindersOff(params.localId, off = !params.enabled)
                if (!params.enabled) notifier.cancel(params.localId)
            }
            is Params.SetManualDueDate -> store.setManualDueDate(params.localId, params.date)
            is Params.Ignore -> {
                store.setIgnored(params.localId, calendar.now())
                notifier.cancel(params.localId)
            }
            is Params.Unignore -> store.setIgnored(params.localId, null)
            is Params.SetNote ->
                store.setNote(params.localId, InvoiceNote.clean(params.note).trim())
        }
    }
}

/**
 * „Usuń dane z telefonu”: usuwa faktury, decyzje, ustawienia, rejestr powiadomień, stan odświeżania
 * profilu, imię i wygląd oraz aktywne alerty. Nie dotyka KSeF ani danych w innych aplikacjach.
 * Wywoływane wyłącznie po potwierdzeniu w UI.
 */
class DeleteBuddyDataInteractor(
    dispatchersProvider: IDispatchersProvider,
    private val store: BuddyInvoiceStore,
    private val settingsStore: ReminderSettingsStore,
    private val notifier: BuddyNotifier,
    private val log: BuddyNotificationLog,
    private val syncState: BuddySyncStateStore,
    private val appearanceStore: BuddyAppearanceStore,
    /** Przerywa trwającą synchronizację, żeby nie dopisała danych po usunięciu. */
    private val profiles: BuddyProfileProvider? = null,
    private val audit: BuddyAuditLog? = null,
    private val calendar: BuddyCalendar? = null,
) : ResultInteractor<Unit, Result<Unit>>() {

    override val dispatcher = dispatchersProvider.io

    override suspend fun doWork(params: Unit): Result<Unit> =
        try {
            profiles?.invalidate()
            notifier.cancelAll()
            store.deleteProfileData()
            settingsStore.update { ReminderSettings() }
            log.clear()
            syncState.clear()
            appearanceStore.reset()
            if (audit != null && calendar != null) {
                audit.recordQuietly(AuditEntry(calendar.now(), AuditEvent.DATA_DELETED))
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
}

/** Wynik ręcznego sprawdzenia przypomnienia dla jednej faktury. */
sealed interface ReminderCheckResult {
    data class Shown(val reminder: BuddyReminder) : ReminderCheckResult

    /** Ani reguły, ani własne przypomnienia nie przewidują dziś przypomnienia tej faktury. */
    data object NotDueToday : ReminderCheckResult

    /** Przypomnienie przysługuje, ale system nie pozwolił pokazać powiadomienia. */
    data class Blocked(val reminder: BuddyReminder) : ReminderCheckResult

    data object InvoiceNotFound : ReminderCheckResult
}

/**
 * Sprawdza plan przypomnień wybranej faktury na dziś i pokazuje pierwsze z nich jako prawdziwe
 * lokalne powiadomienie. Używane przez debugową akcję „Sprawdź przypomnienie”; pomija tylko
 * godzinę, o której przypomnienie byłoby wysłane.
 */
class CheckInvoiceReminderInteractor(
    dispatchersProvider: IDispatchersProvider,
    private val store: BuddyInvoiceStore,
    private val classifier: PaymentClassifier,
    private val planner: ReminderPlanner,
    private val settingsStore: ReminderSettingsStore,
    private val notifier: BuddyNotifier,
    private val calendar: BuddyCalendar,
) : ResultInteractor<String, ReminderCheckResult>() {

    override val dispatcher = dispatchersProvider.io

    override suspend fun doWork(params: String): ReminderCheckResult {
        val stored =
            store.invoices.first().firstOrNull { it.localId == params }
                ?: return ReminderCheckResult.InvoiceNotFound
        val decision = store.decisions.first()[params] ?: LocalDecision()
        val today = calendar.today()
        val assessment = classifier.assess(stored, decision, today)
        val reminder =
            planner.remindersOn(assessment, settingsStore.current(), today).firstOrNull()
                ?: return ReminderCheckResult.NotDueToday
        return if (notifier.showReminder(reminder, assessment)) {
            ReminderCheckResult.Shown(reminder)
        } else {
            ReminderCheckResult.Blocked(reminder)
        }
    }
}
