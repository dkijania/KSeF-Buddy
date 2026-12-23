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

package com.kgurgul.openksef.buddy.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kgurgul.openksef.buddy.data.BuddyDebugActions
import com.kgurgul.openksef.buddy.data.BuddyInvoiceSource
import com.kgurgul.openksef.buddy.data.BuddyStorageUnavailableException
import com.kgurgul.openksef.buddy.data.ksef.KsefSyncEngine.Companion.parseInstantOrNull
import com.kgurgul.openksef.buddy.domain.BuddyAppearanceStore
import com.kgurgul.openksef.buddy.domain.BuddyBackgroundPolicy
import com.kgurgul.openksef.buddy.domain.BuddyCalendar
import com.kgurgul.openksef.buddy.domain.BuddyNotifier
import com.kgurgul.openksef.buddy.domain.BuddyReminderRefresher
import com.kgurgul.openksef.buddy.domain.BuddySection
import com.kgurgul.openksef.buddy.domain.BuddySyncStateStore
import com.kgurgul.openksef.buddy.domain.BuddyViewMode
import com.kgurgul.openksef.buddy.domain.CalendarBuilder
import com.kgurgul.openksef.buddy.domain.CalendarModel
import com.kgurgul.openksef.buddy.domain.CalendarRange
import com.kgurgul.openksef.buddy.domain.DeleteBuddyDataInteractor
import com.kgurgul.openksef.buddy.domain.DocumentStatus
import com.kgurgul.openksef.buddy.domain.ImportBuddyInvoicesInteractor
import com.kgurgul.openksef.buddy.domain.InvoiceAssessment
import com.kgurgul.openksef.buddy.domain.KSEF_DOCUMENTS_PER_HOUR
import com.kgurgul.openksef.buddy.domain.ObserveBuddyInvoicesInteractor
import com.kgurgul.openksef.buddy.domain.ReviewReason
import com.kgurgul.openksef.buddy.domain.SyncProblem
import com.kgurgul.openksef.buddy.domain.UpdateInvoiceDecisionInteractor
import com.kgurgul.openksef.buddy.domain.UpdateInvoiceDecisionInteractor.Params
import com.kgurgul.openksef.buddy.domain.nextDocumentSlotAt
import com.kgurgul.openksef.common.UiText
import com.kgurgul.openksef.domain.invoke
import com.kgurgul.openksef.domain.observe
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import openksef.shared.generated.resources.Res
import openksef.shared.generated.resources.buddy_data_deleted
import openksef.shared.generated.resources.buddy_delete_failed
import openksef.shared.generated.resources.buddy_import_failed
import openksef.shared.generated.resources.buddy_import_result
import openksef.shared.generated.resources.buddy_paid_mark_cleared
import openksef.shared.generated.resources.buddy_storage_unavailable_short
import openksef.shared.generated.resources.buddy_swipe_ignored
import openksef.shared.generated.resources.buddy_swipe_marked_paid
import openksef.shared.generated.resources.buddy_unignored
import org.jetbrains.compose.resources.StringResource

/** Sekcja listy; [items] są już posortowane od najpilniejszych. */
data class BuddySectionUi(val section: BuddySection, val items: List<InvoiceAssessment>) {
    val count: Int
        get() = items.size
}

/**
 * Kalendarz z wybranym dniem.
 *
 * @property selectedInvoices faktury z terminem w wybranym dniu
 */
data class BuddyCalendarUi(
    val model: CalendarModel,
    val selectedDate: LocalDate?,
    val selectedInvoices: List<InvoiceAssessment>,
)

/**
 * @property calendar model kalendarza; null w trybie listy
 * @property isSampleData źródło podaje dane przykładowe (baner „Dane przykładowe”)
 * @property hasDebugActions dostępne akcje demo (tylko build debug)
 * @property storageUnavailable zapisanych danych nie da się odczytać (np. utracony klucz); dane nie
 *   zostały usunięte, a użytkownik decyduje, czy ponowić próbę, czy je usunąć
 * @property showDeleteConfirmation widoczne pytanie o usunięcie danych z telefonu
 * @property lastRefreshAt ostatnie udane odświeżenie (także w tle); null, gdy jeszcze nie było
 * @property isDataStale od dawna brak udanego odświeżenia; Android mógł wstrzymać pracę w tle
 * @property notificationsAllowed system pozwala pokazać przypomnienia
 * @property ignoredExpanded rozwinięta sekcja „Zignorowane” (domyślnie zwinięta)
 * @property userName imię z profilu do powitania; puste, gdy nie podano
 * @property lastAttemptAt ostatnia próba odświeżenia, także nieudana
 * @property syncProblem problem ostatniej synchronizacji z KSeF; null, gdy jej nie było
 * @property pendingDocuments faktury z samymi metadanymi, czekające na pobranie XML
 * @property documentsTotal faktury (bez zignorowanych), których treść pobieramy lub pobraliśmy
 * @property nextDocumentsAt limit godzinowy KSeF wyczerpany: od tej chwili kolejna porcja
 * @property missingDueDates faktury bez terminu do sprawdzenia
 * @property initialReviewPending po pierwszym imporcie przypomnienia czekają na przejrzenie listy
 * @property historyFrom początek pobranej historii (data zapisu w KSeF)
 */
data class BuddyListUiState(
    val sections: List<BuddySectionUi> =
        BuddySection.entries.map { BuddySectionUi(it, emptyList()) },
    val isLoading: Boolean = true,
    val isImporting: Boolean = false,
    val isSampleData: Boolean = false,
    val hasDebugActions: Boolean = false,
    val viewMode: BuddyViewMode = BuddyViewMode.LIST,
    val calendar: BuddyCalendarUi? = null,
    val storageUnavailable: Boolean = false,
    val showDeleteConfirmation: Boolean = false,
    val lastRefreshAt: Instant? = null,
    val isDataStale: Boolean = false,
    val notificationsAllowed: Boolean = true,
    val ignoredExpanded: Boolean = false,
    val userName: String = "",
    val lastAttemptAt: Instant? = null,
    val syncProblem: SyncProblem? = null,
    val pendingDocuments: Int = 0,
    val documentsTotal: Int = 0,
    val nextDocumentsAt: Instant? = null,
    val missingDueDates: Int = 0,
    val initialReviewPending: Boolean = false,
    val historyFrom: Instant? = null,
)

/** Działanie gestu, które można cofnąć ze snackbara. */
sealed interface BuddyUndo {
    val localId: String

    data class MarkedPaid(override val localId: String) : BuddyUndo

    data class Ignored(override val localId: String) : BuddyUndo
}

sealed interface BuddyListEvent {
    data class ShowMessage(val message: UiText) : BuddyListEvent

    /** Komunikat z akcją „Cofnij”. */
    data class ShowUndo(val message: UiText, val undo: BuddyUndo) : BuddyListEvent

    /** Ponowne połączenie z KSeF (ekran logowania). */
    data object OpenLogin : BuddyListEvent
}

/** Zapas po zwolnieniu limitu, zanim ruszy kolejna porcja (różnice zegarów). */
private val LIMIT_MARGIN = 10.seconds

/** Krok rozszerzania historii o starsze faktury. */
internal const val HISTORY_STEP_DAYS = 30

/** Odczyt magazynu: dane albo informacja, że klucz jest niedostępny. */
private sealed interface StoreRead {
    data class Data(val assessments: List<InvoiceAssessment>) : StoreRead

    data object Unavailable : StoreRead
}

@OptIn(ExperimentalCoroutinesApi::class)
class BuddyListViewModel(
    observeBuddyInvoicesInteractor: ObserveBuddyInvoicesInteractor,
    private val importBuddyInvoicesInteractor: ImportBuddyInvoicesInteractor,
    private val deleteBuddyDataInteractor: DeleteBuddyDataInteractor,
    private val updateInvoiceDecisionInteractor: UpdateInvoiceDecisionInteractor,
    private val syncStateStore: BuddySyncStateStore,
    private val notifier: BuddyNotifier,
    source: BuddyInvoiceSource,
    private val calendar: BuddyCalendar,
    private val appearanceStore: BuddyAppearanceStore,
    private val debugActions: BuddyDebugActions?,
    private val reminderRefresher: BuddyReminderRefresher? = null,
) : ViewModel() {

    /** Drobne przełączniki ekranu zebrane razem. */
    private data class Flags(
        val showDeleteConfirmation: Boolean = false,
        val notificationsAllowed: Boolean = true,
        val ignoredExpanded: Boolean = false,
    )

    /**
     * Wybór widoku; [anchor] null oznacza okres z dzisiejszym dniem. [mode] i [range] pochodzą z
     * zapisanego wyglądu (zostają po ponownym uruchomieniu), reszta tylko na czas ekranu.
     */
    private data class ViewSelection(
        val mode: BuddyViewMode = BuddyViewMode.LIST,
        val range: CalendarRange = CalendarRange.MONTH,
        val anchor: LocalDate? = null,
        val selectedDate: LocalDate? = null,
        val isSelectionSet: Boolean = false,
    )

    private val isImporting = MutableStateFlow(false)
    private val selection = MutableStateFlow(ViewSelection())
    private val selectionWithPreferences =
        combine(selection, appearanceStore.appearance) { current, appearance ->
            current.copy(mode = appearance.viewMode, range = appearance.calendarRange)
        }
    private val flags =
        MutableStateFlow(Flags(notificationsAllowed = notifier.canPostNotifications()))
    private val readAttempt = MutableStateFlow(0)

    private val storeRead: Flow<StoreRead> = readAttempt.flatMapLatest {
        observeBuddyInvoicesInteractor
            .observe()
            .map<List<InvoiceAssessment>, StoreRead> { StoreRead.Data(it) }
            .catch { e ->
                if (e is BuddyStorageUnavailableException) emit(StoreRead.Unavailable) else throw e
            }
    }
    private val staticState =
        BuddyListUiState(
            isSampleData = source.isSampleData,
            hasDebugActions = debugActions != null && source.isSampleData,
        )

    /** Flagi ekranu razem z imieniem, żeby `combine` miało najwyżej pięć źródeł. */
    private val flagsWithName =
        combine(flags, appearanceStore.appearance) { flags, appearance ->
            flags to appearance.name
        }

    val uiState: StateFlow<BuddyListUiState> =
        combine(
                storeRead,
                isImporting,
                selectionWithPreferences,
                flagsWithName,
                syncStateStore.state,
            ) { read, importing, selection, (flags, userName), sync ->
                val assessments = (read as? StoreRead.Data)?.assessments ?: emptyList()
                val pending = assessments.count {
                    it.invoice.documentStatus == DocumentStatus.PENDING &&
                        it.section != BuddySection.IGNORED
                }
                staticState.copy(
                    sections =
                        BuddySection.entries.map { section ->
                            BuddySectionUi(section, assessments.filter { it.section == section })
                        },
                    isLoading = false,
                    isImporting = importing,
                    viewMode = selection.mode,
                    calendar =
                        if (selection.mode == BuddyViewMode.CALENDAR) {
                            calendarUi(assessments, selection)
                        } else {
                            null
                        },
                    storageUnavailable = read is StoreRead.Unavailable,
                    showDeleteConfirmation = flags.showDeleteConfirmation,
                    lastRefreshAt = sync.lastSuccessAt,
                    isDataStale = isStale(sync.lastSuccessAt, sync.lastAttemptAt),
                    lastAttemptAt = sync.lastAttemptAt,
                    syncProblem = sync.problem,
                    pendingDocuments = pending,
                    documentsTotal = assessments.count { it.section != BuddySection.IGNORED },
                    nextDocumentsAt =
                        if (pending > 0) {
                            sync.nextDocumentSlotAt(calendar.now(), KSEF_DOCUMENTS_PER_HOUR)
                        } else {
                            null
                        },
                    // Tylko brak terminu: korekty, raty i zapłaty częściowe mają własne opisy.
                    missingDueDates =
                        assessments.count {
                            it.section == BuddySection.TO_CHECK &&
                                it.reviewReason == ReviewReason.NO_DUE_DATE
                        },
                    initialReviewPending = sync.initialReviewPending,
                    historyFrom = sync.historyFrom?.let { parseInstantOrNull(it) },
                    notificationsAllowed = flags.notificationsAllowed,
                    ignoredExpanded = flags.ignoredExpanded,
                    userName = userName,
                )
            }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                staticState,
            )

    private val eventChannel = Channel<BuddyListEvent>(Channel.BUFFERED)
    val events: Flow<BuddyListEvent> = eventChannel.receiveAsFlow()

    init {
        import(announce = false)
        continueAfterHourlyLimit()
    }

    /**
     * Gdy limit godzinowy KSeF wstrzymał pobieranie treści, a ekran jest otwarty, kolejna porcja
     * rusza sama, gdy zwolni się miejsce. Bez tego trzeba by pamiętać o „Odśwież”.
     */
    private fun continueAfterHourlyLimit() {
        viewModelScope.launch {
            syncStateStore.state
                .map { it.nextDocumentSlotAt(calendar.now(), KSEF_DOCUMENTS_PER_HOUR) }
                .distinctUntilChanged()
                .collectLatest { slot ->
                    val wait = (slot ?: return@collectLatest) - calendar.now()
                    if (!wait.isPositive()) return@collectLatest
                    delay(wait + LIMIT_MARGIN)
                    import(announce = false)
                }
        }
    }

    /** Wybór zapisany w ustawieniach: po ponownym uruchomieniu zostaje ten sam widok. */
    fun onViewModeChange(mode: BuddyViewMode) {
        viewModelScope.launch { appearanceStore.update { it.copy(viewMode = mode) } }
    }

    fun onCalendarRangeChange(range: CalendarRange) {
        viewModelScope.launch { appearanceStore.update { it.copy(calendarRange = range) } }
    }

    fun onPreviousPeriodClick() {
        shiftPeriod(-1)
    }

    fun onNextPeriodClick() {
        shiftPeriod(1)
    }

    fun onTodayClick() {
        selection.update { it.copy(anchor = null, selectedDate = null, isSelectionSet = false) }
    }

    /** Wybiera dzień; ponowne dotknięcie tego samego dnia zdejmuje wybór. */
    fun onDayClick(date: LocalDate) {
        selection.update { current ->
            val selected = currentSelectedDate(current)
            current.copy(
                selectedDate = if (selected == date) null else date,
                isSelectionSet = true,
            )
        }
    }

    private fun shiftPeriod(steps: Int) {
        selection.update { current ->
            val anchor = current.anchor ?: calendar.today()
            current.copy(
                anchor =
                    CalendarBuilder.shift(
                        anchor,
                        appearanceStore.appearance.value.calendarRange,
                        steps,
                    ),
                selectedDate = null,
                isSelectionSet = true,
            )
        }
    }

    /** Bez wyboru użytkowniczki zaznaczony jest dzisiejszy dzień. */
    private fun currentSelectedDate(selection: ViewSelection): LocalDate? =
        if (selection.isSelectionSet) selection.selectedDate else calendar.today()

    private fun calendarUi(
        assessments: List<InvoiceAssessment>,
        selection: ViewSelection,
    ): BuddyCalendarUi {
        val today = calendar.today()
        val model =
            CalendarBuilder.build(
                assessments = assessments,
                range = selection.range,
                anchor = selection.anchor ?: today,
                today = today,
            )
        val selected =
            currentSelectedDate(selection)?.takeIf { it >= model.start && it <= model.end }
        return BuddyCalendarUi(
            model = model,
            selectedDate = selected,
            selectedInvoices =
                selected?.let { date ->
                    assessments.filter {
                        it.section != BuddySection.IGNORED && it.reminderBaseDate == date
                    }
                } ?: emptyList(),
        )
    }

    /** Ponawia odczyt danych po błędzie klucza; niczego nie usuwa. */
    fun onRetryStorageClick() {
        readAttempt.update { it + 1 }
    }

    fun onDeleteDataClick() {
        flags.update { it.copy(showDeleteConfirmation = true) }
    }

    fun onDeleteDataDismiss() {
        flags.update { it.copy(showDeleteConfirmation = false) }
    }

    /** Po powrocie na ekran i po odpowiedzi na prośbę o zgodę: sprawdź, czy alerty dotrą. */
    fun onNotificationStatusCheck() {
        val allowed = notifier.canPostNotifications()
        val wasAllowed = flags.value.notificationsAllowed
        flags.update { it.copy(notificationsAllowed = allowed) }
        // Zgoda właśnie udzielona: przypomnienia, które już przypadły, idą od razu.
        if (allowed && !wasAllowed) reminderRefresher?.refresh()
    }

    /** Dane bez udanego odświeżenia od dawna; przed pierwszą próbą nie straszymy. */
    private fun isStale(lastSuccess: Instant?, lastAttempt: Instant?): Boolean {
        if (lastAttempt == null && lastSuccess == null) return false
        val reference = lastSuccess ?: return true
        return calendar.now() - reference > BuddyBackgroundPolicy.STALE_AFTER
    }

    fun onDeleteDataConfirm() {
        flags.update { it.copy(showDeleteConfirmation = false) }
        viewModelScope.launch {
            val message =
                deleteBuddyDataInteractor(Unit)
                    .fold(
                        onSuccess = { Res.string.buddy_data_deleted },
                        onFailure = { Res.string.buddy_delete_failed },
                    )
            readAttempt.update { it + 1 }
            eventChannel.send(BuddyListEvent.ShowMessage(UiText.Resource(message)))
        }
    }

    /** Gest w prawo: oznacza fakturę jako zapłaconą (z możliwością cofnięcia). */
    fun onSwipeMarkPaid(localId: String) {
        val assessment = assessmentOf(localId) ?: return
        if (assessment.section == BuddySection.PAID || assessment.section == BuddySection.IGNORED) {
            return
        }
        applyWithUndo(
            Params.MarkPaid(localId),
            BuddyUndo.MarkedPaid(localId),
            Res.string.buddy_swipe_marked_paid,
        )
    }

    /** Gest w lewo: ignoruje fakturę, bez przypomnień (z możliwością cofnięcia). */
    fun onSwipeIgnore(localId: String) {
        val assessment = assessmentOf(localId) ?: return
        if (assessment.section == BuddySection.PAID || assessment.section == BuddySection.IGNORED) {
            return
        }
        applyWithUndo(
            Params.Ignore(localId),
            BuddyUndo.Ignored(localId),
            Res.string.buddy_swipe_ignored,
        )
    }

    /**
     * Gest na fakturze już rozstrzygniętej: przywraca zignorowaną albo cofa ręczne oznaczenie
     * zapłaty. Zapłata zadeklarowana w dokumencie zostaje bez zmian.
     */
    fun onSwipeRestore(localId: String) {
        val assessment = assessmentOf(localId) ?: return
        val (params, message) =
            when {
                assessment.decision.isIgnored ->
                    Params.Unignore(localId) to Res.string.buddy_unignored
                assessment.decision.isMarkedPaid ->
                    Params.ClearPaidMark(localId) to Res.string.buddy_paid_mark_cleared
                else -> return
            }
        viewModelScope.launch {
            if (tryUpdate(params)) {
                eventChannel.send(BuddyListEvent.ShowMessage(UiText.Resource(message)))
            }
        }
    }

    fun onUndoClick(undo: BuddyUndo) {
        val params =
            when (undo) {
                is BuddyUndo.MarkedPaid -> Params.ClearPaidMark(undo.localId)
                is BuddyUndo.Ignored -> Params.Unignore(undo.localId)
            }
        viewModelScope.launch { tryUpdate(params) }
    }

    fun onIgnoredSectionToggle() {
        flags.update { it.copy(ignoredExpanded = !it.ignoredExpanded) }
    }

    private fun assessmentOf(localId: String): InvoiceAssessment? =
        uiState.value.sections.flatMap { it.items }.firstOrNull { it.localId == localId }

    private fun applyWithUndo(params: Params, undo: BuddyUndo, message: StringResource) {
        viewModelScope.launch {
            if (tryUpdate(params)) {
                eventChannel.send(BuddyListEvent.ShowUndo(UiText.Resource(message), undo))
            }
        }
    }

    /** Zapisuje decyzję; przy niedostępnym magazynie pokazuje komunikat i zwraca false. */
    private suspend fun tryUpdate(params: Params): Boolean =
        try {
            updateInvoiceDecisionInteractor(params)
            true
        } catch (_: BuddyStorageUnavailableException) {
            eventChannel.send(
                BuddyListEvent.ShowMessage(
                    UiText.Resource(Res.string.buddy_storage_unavailable_short)
                )
            )
            false
        }

    /** Lista po pierwszym imporcie przejrzana: od teraz działają przypomnienia. */
    fun onInitialReviewConfirm() {
        viewModelScope.launch {
            runCatching { syncStateStore.update { it.copy(initialReviewPending = false) } }
        }
    }

    /** Żądanie starszej historii: kolejne [HISTORY_STEP_DAYS] dni wstecz, bez alarmów. */
    fun onExtendHistoryClick() {
        viewModelScope.launch {
            val from = uiState.value.historyFrom ?: return@launch
            val requested = from - HISTORY_STEP_DAYS.days
            runCatching {
                syncStateStore.update { it.copy(historyRequestedFrom = requested.toString()) }
            }
            import(announce = true)
        }
    }

    fun onReconnectClick() {
        viewModelScope.launch { eventChannel.send(BuddyListEvent.OpenLogin) }
    }

    /** Ponawia import tych samych dokumentów; znane faktury nie są dublowane. */
    fun onRepeatImportClick() {
        import(announce = true)
    }

    fun onSimulateNewInvoiceClick() {
        debugActions?.addSimulatedInvoice() ?: return
        import(announce = true)
    }

    private fun import(announce: Boolean) {
        if (isImporting.value) return
        isImporting.value = true
        viewModelScope.launch {
            importBuddyInvoicesInteractor()
                .onSuccess { result ->
                    if (announce) {
                        eventChannel.send(
                            BuddyListEvent.ShowMessage(
                                UiText.Resource(
                                    Res.string.buddy_import_result,
                                    listOf(result.added.size, result.alreadyKnown),
                                )
                            )
                        )
                    }
                }
                .onFailure {
                    eventChannel.send(
                        BuddyListEvent.ShowMessage(UiText.Resource(Res.string.buddy_import_failed))
                    )
                }
            isImporting.update { false }
        }
    }
}
