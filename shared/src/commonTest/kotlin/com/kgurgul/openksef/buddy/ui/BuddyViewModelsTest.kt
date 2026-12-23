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

package com.kgurgul.openksef.buddy.ui

import com.kgurgul.openksef.buddy.FakeBuddyNotifier
import com.kgurgul.openksef.buddy.FakeBuddySource
import com.kgurgul.openksef.buddy.TODAY
import com.kgurgul.openksef.buddy.calendarAt
import com.kgurgul.openksef.buddy.data.BuddyDebugActions
import com.kgurgul.openksef.buddy.data.BuddyInvoiceStore
import com.kgurgul.openksef.buddy.data.BuddyStorageUnavailableException
import com.kgurgul.openksef.buddy.data.InMemoryBuddyInvoiceStore
import com.kgurgul.openksef.buddy.domain.AccentColor
import com.kgurgul.openksef.buddy.domain.BuddyAppearance
import com.kgurgul.openksef.buddy.domain.BuddySection
import com.kgurgul.openksef.buddy.domain.BuddyViewMode
import com.kgurgul.openksef.buddy.domain.CalendarRange
import com.kgurgul.openksef.buddy.domain.CheckInvoiceReminderInteractor
import com.kgurgul.openksef.buddy.domain.DeleteBuddyDataInteractor
import com.kgurgul.openksef.buddy.domain.DocumentStatus
import com.kgurgul.openksef.buddy.domain.ImportBuddyInvoicesInteractor
import com.kgurgul.openksef.buddy.domain.InMemoryBuddyAppearanceStore
import com.kgurgul.openksef.buddy.domain.InMemoryBuddyNotificationLog
import com.kgurgul.openksef.buddy.domain.InMemoryBuddySyncStateStore
import com.kgurgul.openksef.buddy.domain.InMemoryReminderSettingsStore
import com.kgurgul.openksef.buddy.domain.KSEF_DOCUMENTS_PER_HOUR
import com.kgurgul.openksef.buddy.domain.ObserveBuddyInvoicesInteractor
import com.kgurgul.openksef.buddy.domain.OverdueRepeat
import com.kgurgul.openksef.buddy.domain.PaymentClassifier
import com.kgurgul.openksef.buddy.domain.ReminderPlanner
import com.kgurgul.openksef.buddy.domain.ReminderSettings
import com.kgurgul.openksef.buddy.domain.ReminderType
import com.kgurgul.openksef.buddy.domain.StoredInvoice
import com.kgurgul.openksef.buddy.domain.ThemeMode
import com.kgurgul.openksef.buddy.domain.UpdateInvoiceDecisionInteractor
import com.kgurgul.openksef.buddy.plusDays
import com.kgurgul.openksef.buddy.sixCaseInvoices
import com.kgurgul.openksef.buddy.ui.detail.BuddyDetailEvent
import com.kgurgul.openksef.buddy.ui.detail.BuddyDetailViewModel
import com.kgurgul.openksef.buddy.ui.list.BuddyListEvent
import com.kgurgul.openksef.buddy.ui.list.BuddyListUiState
import com.kgurgul.openksef.buddy.ui.list.BuddyListViewModel
import com.kgurgul.openksef.buddy.ui.list.BuddyUndo
import com.kgurgul.openksef.buddy.ui.settings.BuddyReminderSettingsViewModel
import com.kgurgul.openksef.common.TestDispatchersProvider
import com.kgurgul.openksef.common.UiText
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import openksef.shared.generated.resources.Res
import openksef.shared.generated.resources.buddy_data_deleted
import openksef.shared.generated.resources.buddy_import_failed
import openksef.shared.generated.resources.buddy_import_result
import openksef.shared.generated.resources.buddy_manual_due_set
import openksef.shared.generated.resources.buddy_marked_paid
import openksef.shared.generated.resources.buddy_paid_mark_cleared
import openksef.shared.generated.resources.buddy_reminder_added
import openksef.shared.generated.resources.buddy_reminder_blocked
import openksef.shared.generated.resources.buddy_reminder_in_past
import openksef.shared.generated.resources.buddy_reminder_not_due
import openksef.shared.generated.resources.buddy_reminder_shown
import openksef.shared.generated.resources.buddy_storage_unavailable_short
import openksef.shared.generated.resources.buddy_swipe_ignored
import openksef.shared.generated.resources.buddy_swipe_marked_paid
import openksef.shared.generated.resources.buddy_unignored

@OptIn(ExperimentalCoroutinesApi::class)
class BuddyViewModelsTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val dispatchers = TestDispatchersProvider(testDispatcher)
    private var nextId = 0
    private val store = InMemoryBuddyInvoiceStore(newId = { "local-${++nextId}" })
    private val notifier = FakeBuddyNotifier()
    private val calendar = calendarAt()
    private val classifier = PaymentClassifier()
    private val source = FakeBuddySource(sixCaseInvoices())
    private val settingsStore = InMemoryReminderSettingsStore()
    private val planner = ReminderPlanner()
    private val syncState = InMemoryBuddySyncStateStore()
    private val notificationLog = InMemoryBuddyNotificationLog()
    private val appearanceStore = InMemoryBuddyAppearanceStore()

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun observe(from: BuddyInvoiceStore = store) =
        ObserveBuddyInvoicesInteractor(dispatchers, from, classifier, calendar)

    private var refreshRequests = 0

    private fun listViewModel(
        debugActions: BuddyDebugActions? = source,
        from: BuddyInvoiceStore = store,
    ) =
        BuddyListViewModel(
            observeBuddyInvoicesInteractor = observe(from),
            importBuddyInvoicesInteractor =
                ImportBuddyInvoicesInteractor(dispatchers, source, from, syncState, calendar),
            deleteBuddyDataInteractor =
                DeleteBuddyDataInteractor(
                    dispatchers,
                    from,
                    settingsStore,
                    notifier,
                    notificationLog,
                    syncState,
                    appearanceStore,
                ),
            updateInvoiceDecisionInteractor =
                UpdateInvoiceDecisionInteractor(dispatchers, from, notifier, calendar),
            syncStateStore = syncState,
            notifier = notifier,
            source = source,
            calendar = calendar,
            appearanceStore = appearanceStore,
            debugActions = debugActions,
            reminderRefresher = { refreshRequests++ },
        )

    private fun detailViewModel(localId: String, debugActions: BuddyDebugActions? = source) =
        BuddyDetailViewModel(
            localId = localId,
            observeBuddyInvoicesInteractor = observe(),
            updateInvoiceDecisionInteractor =
                UpdateInvoiceDecisionInteractor(dispatchers, store, notifier, calendar),
            checkInvoiceReminderInteractor =
                CheckInvoiceReminderInteractor(
                    dispatchers,
                    store,
                    classifier,
                    planner,
                    settingsStore,
                    notifier,
                    calendar,
                ),
            settingsStore = settingsStore,
            planner = planner,
            calendar = calendar,
            debugActions = debugActions,
        )

    /** localId faktury o podanym numerze KSeF (po imporcie). */
    private fun localIdOf(ksefNumber: String): String =
        store.invoices.value.first { it.invoice.ksefNumber == ksefNumber }.localId

    @Test
    fun list_documentsProgress_continuesByItselfAfterHourlyLimit() = runTest {
        source.invoices =
            sixCaseInvoices().mapIndexed { index, invoice ->
                if (index < 2) invoice.copy(documentStatus = DocumentStatus.PENDING) else invoice
            }
        val now = calendar.now()
        // Limit godzinowy KSeF wyczerpany 10 minut temu.
        syncState.update {
            it.copy(documentFetches = List(KSEF_DOCUMENTS_PER_HOUR) { now - 10.minutes })
        }
        val viewModel = listViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        testScheduler.runCurrent()

        val state = viewModel.uiState.value
        assertEquals(2, state.pendingDocuments)
        assertEquals(6, state.documentsTotal)
        assertEquals(now + 50.minutes, state.nextDocumentsAt)
        assertEquals(1, source.fetchCalls)

        // Ekran otwarty: kolejna porcja rusza sama po zwolnieniu limitu, bez „Odśwież”.
        testScheduler.advanceTimeBy(50.minutes)
        testScheduler.runCurrent()
        assertEquals(1, source.fetchCalls)
        testScheduler.advanceTimeBy(11.seconds)
        testScheduler.runCurrent()
        assertEquals(2, source.fetchCalls)
    }

    @Test
    fun list_importsOnStartAndShowsSectionsWithCounts() = runTest {
        val viewModel = listViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }

        val state = viewModel.uiState.first { !it.isLoading && !it.isImporting }

        assertTrue(state.isSampleData)
        assertTrue(state.hasDebugActions)
        assertEquals(
            mapOf(
                BuddySection.OVERDUE to 1,
                BuddySection.TO_PAY to 2,
                BuddySection.TO_CHECK to 2,
                BuddySection.PAID to 1,
                BuddySection.IGNORED to 0,
            ),
            state.sections.associate { it.section to it.count },
        )
        assertEquals(
            listOf("KSEF-2", "KSEF-3"),
            state.sections[1].items.map { it.invoice.ksefNumber },
        )
    }

    @Test
    fun list_unavailableKey_showsActionableStateWithoutDeletingAndRetryRecovers() = runTest {
        val locked = LockableStore(store)
        val viewModel = listViewModel(from = locked)
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.uiState.first { !it.isLoading && !it.isImporting }

        locked.unavailable = true
        viewModel.onRetryStorageClick()
        val broken = viewModel.uiState.first { it.storageUnavailable }

        assertTrue(broken.sections.all { it.items.isEmpty() })
        assertEquals(6, store.invoices.value.size, "nothing is deleted")

        locked.unavailable = false
        viewModel.onRetryStorageClick()
        val recovered = viewModel.uiState.first { !it.storageUnavailable }
        assertEquals(6, recovered.sections.sumOf { it.count })
    }

    @Test
    fun list_deleteData_requiresConfirmationAndClearsDataSettingsAndAlerts() = runTest {
        val viewModel = listViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.uiState.first { !it.isLoading && !it.isImporting }
        store.markPaid(localIdOf("KSEF-2"), TODAY.atTime(9, 0).toInstant(TimeZone.UTC))
        settingsStore.update { it.copy(time = LocalTime(7, 0)) }

        viewModel.onDeleteDataClick()
        assertTrue(viewModel.uiState.value.showDeleteConfirmation)
        viewModel.onDeleteDataDismiss()
        assertFalse(viewModel.uiState.value.showDeleteConfirmation)
        assertEquals(6, store.invoices.value.size)

        viewModel.onDeleteDataClick()
        viewModel.onDeleteDataConfirm()

        assertEquals(
            BuddyListEvent.ShowMessage(UiText.Resource(Res.string.buddy_data_deleted)),
            viewModel.events.first(),
        )
        assertFalse(viewModel.uiState.value.showDeleteConfirmation)
        assertTrue(store.invoices.value.isEmpty())
        assertTrue(store.decisions.value.isEmpty())
        assertEquals(ReminderSettings(), settingsStore.settings.value)
        assertEquals(1, notifier.cancelledAll)
    }

    @Test
    fun list_notificationsBlocked_showsBannerUntilAllowed() = runTest {
        notifier.allowed = false
        val viewModel = listViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        assertFalse(viewModel.uiState.first { !it.isLoading }.notificationsAllowed)

        assertEquals(0, refreshRequests)
        notifier.allowed = true
        viewModel.onNotificationStatusCheck()

        assertTrue(viewModel.uiState.value.notificationsAllowed)
        // Zgoda udzielona: plan przypomnień przeliczony od razu, nie po godzinie.
        assertEquals(1, refreshRequests)
        viewModel.onNotificationStatusCheck()
        assertEquals(1, refreshRequests)
    }

    @Test
    fun list_showsLastRefreshAndWarnsWhenDataIsStale() = runTest {
        val viewModel = listViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        val fresh = viewModel.uiState.first { !it.isLoading && !it.isImporting }
        assertEquals(calendar.now(), fresh.lastRefreshAt)
        assertFalse(fresh.isDataStale)

        syncState.update { it.copy(lastSuccessAt = calendar.now() - 25.hours) }

        assertTrue(viewModel.uiState.first { it.isDataStale }.isDataStale)
    }

    @Test
    fun list_repeatImport_doesNotDuplicateAndReportsCounts() = runTest {
        val viewModel = listViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.onRepeatImportClick()

        assertEquals(
            BuddyListEvent.ShowMessage(
                UiText.Resource(Res.string.buddy_import_result, listOf(0, 6))
            ),
            viewModel.events.first(),
        )
        assertEquals(6, store.invoices.value.size)
    }

    @Test
    fun list_simulateNewInvoice_addsOneDocument() = runTest {
        val viewModel = listViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.onSimulateNewInvoiceClick()

        assertEquals(
            BuddyListEvent.ShowMessage(
                UiText.Resource(Res.string.buddy_import_result, listOf(1, 6))
            ),
            viewModel.events.first(),
        )
        val state = viewModel.uiState.first { it.sections.sumOf { s -> s.count } == 7 }
        assertEquals(3, state.sections.first { it.section == BuddySection.TO_PAY }.count)
    }

    @Test
    fun list_withoutDebugActions_hidesDemoAndIgnoresSimulation() = runTest {
        val viewModel = listViewModel(debugActions = null)
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.onSimulateNewInvoiceClick()

        assertFalse(viewModel.uiState.value.hasDebugActions)
        assertEquals(0, source.simulated)
    }

    @Test
    fun list_importFailure_showsMessageAndKeepsList() = runTest {
        source.failure = IllegalStateException("offline")
        val viewModel = listViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.onRepeatImportClick()

        assertEquals(
            BuddyListEvent.ShowMessage(UiText.Resource(Res.string.buddy_import_failed)),
            viewModel.events.first(),
        )
    }

    private fun sectionOf(state: BuddyListUiState, ksefNumber: String): BuddySection? =
        state.sections
            .firstOrNull { section ->
                section.items.any { it.invoice.ksefNumber == ksefNumber }
            }
            ?.section

    @Test
    fun list_swipeRight_marksPaidWithUndo() = runTest {
        val viewModel = listViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.uiState.first { !it.isLoading && !it.isImporting }
        val localId = localIdOf("KSEF-1")

        viewModel.onSwipeMarkPaid(localId)

        assertEquals(
            BuddyListEvent.ShowUndo(
                UiText.Resource(Res.string.buddy_swipe_marked_paid),
                BuddyUndo.MarkedPaid(localId),
            ),
            viewModel.events.first(),
        )
        assertEquals(BuddySection.PAID, sectionOf(viewModel.uiState.value, "KSEF-1"))
        assertEquals(listOf(localId), notifier.cancelled)

        viewModel.onUndoClick(BuddyUndo.MarkedPaid(localId))
        advanceUntilIdle()

        assertEquals(BuddySection.OVERDUE, sectionOf(viewModel.uiState.value, "KSEF-1"))
    }

    @Test
    fun list_swipeLeft_ignoresWithoutRemindersAndUndoRestores() = runTest {
        val viewModel = listViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.uiState.first { !it.isLoading && !it.isImporting }
        val localId = localIdOf("KSEF-2")

        viewModel.onSwipeIgnore(localId)

        assertEquals(
            BuddyListEvent.ShowUndo(
                UiText.Resource(Res.string.buddy_swipe_ignored),
                BuddyUndo.Ignored(localId),
            ),
            viewModel.events.first(),
        )
        val state = viewModel.uiState.value
        assertEquals(BuddySection.IGNORED, sectionOf(state, "KSEF-2"))
        assertEquals(BuddySection.IGNORED, state.sections.last().section)
        assertFalse(state.ignoredExpanded)
        assertEquals(listOf(localId), notifier.cancelled)
        val ignored = state.sections.last().items.single()
        assertTrue(
            planner
                .upcoming(listOf(ignored), settingsStore.settings.value, calendar.nowLocal())
                .isEmpty()
        )

        viewModel.onIgnoredSectionToggle()
        assertTrue(viewModel.uiState.value.ignoredExpanded)

        viewModel.onUndoClick(BuddyUndo.Ignored(localId))
        advanceUntilIdle()

        assertEquals(BuddySection.TO_PAY, sectionOf(viewModel.uiState.value, "KSEF-2"))
    }

    @Test
    fun list_swipeRestore_unignoresOrClearsOwnPaidMark() = runTest {
        val viewModel = listViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.uiState.first { !it.isLoading && !it.isImporting }
        val ignoredId = localIdOf("KSEF-2")
        val paidId = localIdOf("KSEF-3")
        viewModel.onSwipeIgnore(ignoredId)
        viewModel.events.first()
        viewModel.onSwipeMarkPaid(paidId)
        viewModel.events.first()
        advanceUntilIdle()
        assertEquals(BuddySection.IGNORED, sectionOf(viewModel.uiState.value, "KSEF-2"))
        assertEquals(BuddySection.PAID, sectionOf(viewModel.uiState.value, "KSEF-3"))

        viewModel.onSwipeRestore(ignoredId)
        assertEquals(
            BuddyListEvent.ShowMessage(UiText.Resource(Res.string.buddy_unignored)),
            viewModel.events.first(),
        )
        viewModel.onSwipeRestore(paidId)
        assertEquals(
            BuddyListEvent.ShowMessage(UiText.Resource(Res.string.buddy_paid_mark_cleared)),
            viewModel.events.first(),
        )
        advanceUntilIdle()

        assertEquals(BuddySection.TO_PAY, sectionOf(viewModel.uiState.value, "KSEF-2"))
        assertTrue(sectionOf(viewModel.uiState.value, "KSEF-3")!!.isWaiting())
        assertTrue(store.decisions.value.values.none { it.isIgnored || it.isMarkedPaid })
    }

    @Test
    fun list_swipeRestore_onDocumentPaidOrActive_doesNothing() = runTest {
        val viewModel = listViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.uiState.first { !it.isLoading && !it.isImporting }
        val before = viewModel.uiState.value.sections

        // KSEF-5 zapłacona według dokumentu, KSEF-2 czeka na zapłatę: brak decyzji do cofnięcia.
        viewModel.onSwipeRestore(localIdOf("KSEF-5"))
        viewModel.onSwipeRestore(localIdOf("KSEF-2"))
        viewModel.onSwipeRestore("unknown")
        advanceUntilIdle()

        assertEquals(before, viewModel.uiState.value.sections)
        assertTrue(store.decisions.value.isEmpty())
    }

    @Test
    fun list_greetingUsesProfileName() = runTest {
        val viewModel = listViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.uiState.first { !it.isLoading && !it.isImporting }
        assertEquals("", viewModel.uiState.value.userName)

        appearanceStore.update { it.copy(name = "Ola") }

        assertEquals("Ola", viewModel.uiState.first { it.userName.isNotEmpty() }.userName)
    }

    @Test
    fun list_deleteData_alsoResetsNameAndAppearance() = runTest {
        appearanceStore.update {
            it.copy(name = "Ola", themeMode = ThemeMode.DARK, accent = AccentColor.PINK)
        }
        val viewModel = listViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.uiState.first { !it.isLoading && !it.isImporting }

        viewModel.onDeleteDataConfirm()
        advanceUntilIdle()

        assertEquals(BuddyAppearance(), appearanceStore.appearance.value)
    }

    @Test
    fun list_swipeOnPaidOrUnknown_doesNothing() = runTest {
        val viewModel = listViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.uiState.first { !it.isLoading && !it.isImporting }

        viewModel.onSwipeIgnore(localIdOf("KSEF-5"))
        viewModel.onSwipeMarkPaid("unknown")
        advanceUntilIdle()

        assertEquals(BuddySection.PAID, sectionOf(viewModel.uiState.value, "KSEF-5"))
        assertTrue(store.decisions.value.isEmpty())
    }

    @Test
    fun list_swipeWithUnavailableStorage_showsMessageWithoutUndo() = runTest {
        val viewModel = listViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        val localId = localIdOf("KSEF-1")
        val failing = WriteLockedStore(store)
        val locked =
            BuddyListViewModel(
                observeBuddyInvoicesInteractor = observe(),
                importBuddyInvoicesInteractor =
                    ImportBuddyInvoicesInteractor(dispatchers, source, store, syncState, calendar),
                deleteBuddyDataInteractor =
                    DeleteBuddyDataInteractor(
                        dispatchers,
                        store,
                        settingsStore,
                        notifier,
                        notificationLog,
                        syncState,
                        appearanceStore,
                    ),
                updateInvoiceDecisionInteractor =
                    UpdateInvoiceDecisionInteractor(dispatchers, failing, notifier, calendar),
                syncStateStore = syncState,
                notifier = notifier,
                source = source,
                calendar = calendar,
                appearanceStore = appearanceStore,
                debugActions = source,
            )
        backgroundScope.launch { locked.uiState.collect {} }
        locked.uiState.first { !it.isLoading && !it.isImporting }

        locked.onSwipeMarkPaid(localId)

        assertEquals(
            BuddyListEvent.ShowMessage(UiText.Resource(Res.string.buddy_storage_unavailable_short)),
            locked.events.first(),
        )
    }

    @Test
    fun detail_ignoreAndRestore() = runTest {
        val list = listViewModel()
        backgroundScope.launch { list.uiState.collect {} }
        val viewModel = detailViewModel(localIdOf("KSEF-3"))
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.uiState.first { it.assessment != null }

        viewModel.onIgnoreClick()
        advanceUntilIdle()
        assertEquals(BuddySection.IGNORED, viewModel.uiState.value.assessment?.section)
        assertNull(viewModel.uiState.value.nextReminder)

        viewModel.onUnignoreClick()
        advanceUntilIdle()
        assertEquals(BuddySection.TO_PAY, viewModel.uiState.value.assessment?.section)
    }

    @Test
    fun detail_manualDueDate_drivesCheckRemindersOnly() = runTest {
        val list = listViewModel()
        backgroundScope.launch { list.uiState.collect {} }
        val viewModel = detailViewModel(localIdOf("KSEF-4"))
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.uiState.first { it.assessment != null }
        assertNull(viewModel.uiState.value.nextReminder)

        viewModel.onManualDueDateSelected(TODAY.plusDays(3))

        assertEquals(
            BuddyDetailEvent.ShowMessage(UiText.Resource(Res.string.buddy_manual_due_set)),
            viewModel.events.first(),
        )
        advanceUntilIdle()
        val state = viewModel.uiState.value
        assertEquals(BuddySection.TO_CHECK, state.assessment?.section)
        assertNull(state.assessment?.documentDueDate)
        assertEquals(TODAY.plusDays(3), state.assessment?.decision?.manualDueDate)
        assertEquals(ReminderType.CHECK_DOCUMENT, state.nextReminder?.type)

        viewModel.onManualDueDateClearClick()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.assessment?.decision?.manualDueDate)
        assertNull(viewModel.uiState.value.nextReminder)
    }

    @Test
    fun detail_markPaid_movesToPaidCancelsAlertAndSurvivesReimport() = runTest {
        val list = listViewModel()
        backgroundScope.launch { list.uiState.collect {} }
        val localId = localIdOf("KSEF-2")
        val viewModel = detailViewModel(localId)
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.onMarkPaidClick()

        assertEquals(
            BuddyDetailEvent.ShowMessage(UiText.Resource(Res.string.buddy_marked_paid)),
            viewModel.events.first(),
        )
        advanceUntilIdle()
        assertEquals(BuddySection.PAID, viewModel.uiState.value.assessment?.section)
        assertEquals(10, viewModel.uiState.value.markedPaidAt?.hour)
        assertEquals(listOf(localId), notifier.cancelled)

        list.onRepeatImportClick()
        advanceUntilIdle()

        assertEquals(BuddySection.PAID, viewModel.uiState.value.assessment?.section)
    }

    @Test
    fun detail_clearPaidMark_returnsToSectionFromDocument() = runTest {
        val list = listViewModel()
        backgroundScope.launch { list.uiState.collect {} }
        val viewModel = detailViewModel(localIdOf("KSEF-1"))
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.onMarkPaidClick()
        viewModel.onClearPaidMarkClick()
        advanceUntilIdle()

        assertEquals(BuddySection.OVERDUE, viewModel.uiState.value.assessment?.section)
        assertNull(viewModel.uiState.value.markedPaidAt)
    }

    @Test
    fun detail_customReminder_addRemoveAndNextReminder() = runTest {
        val list = listViewModel()
        backgroundScope.launch { list.uiState.collect {} }
        val viewModel = detailViewModel(localIdOf("KSEF-3"))
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.uiState.first { it.assessment != null }
        advanceUntilIdle()

        // Termin 24.12; reguła „3 dni przed” była dziś o 9:00, jest 10:00, więc następna to 23.12.
        assertEquals(TODAY.plusDays(2).atTime(9, 0), viewModel.uiState.value.nextReminder?.at)

        viewModel.onAddCustomReminder(TODAY.plusDays(1), LocalTime(12, 0))
        assertEquals(
            BuddyDetailEvent.ShowMessage(UiText.Resource(Res.string.buddy_reminder_added)),
            viewModel.events.first(),
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(TODAY.plusDays(3), state.assessment?.documentDueDate)
        assertEquals(TODAY.plusDays(1).atTime(12, 0), state.nextReminder?.at)
        assertTrue(state.nextReminder?.isCustom == true)
        assertEquals(listOf(TODAY.plusDays(1).atTime(12, 0)), state.customReminders.map { it.at })
        assertFalse(state.customReminders.single().isPast)

        viewModel.onRemoveCustomReminderClick(TODAY.plusDays(1).atTime(12, 0))
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.customReminders.isEmpty())
        assertEquals(TODAY.plusDays(2).atTime(9, 0), viewModel.uiState.value.nextReminder?.at)
    }

    @Test
    fun detail_customReminderInPast_isRejected() = runTest {
        val list = listViewModel()
        backgroundScope.launch { list.uiState.collect {} }
        val viewModel = detailViewModel(localIdOf("KSEF-3"))
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.uiState.first { it.assessment != null }

        viewModel.onAddCustomReminder(TODAY, LocalTime(9, 0))

        assertEquals(
            BuddyDetailEvent.ShowMessage(UiText.Resource(Res.string.buddy_reminder_in_past)),
            viewModel.events.first(),
        )
        assertNull(store.decisions.value[localIdOf("KSEF-3")])
    }

    @Test
    fun detail_autoReminders_perInvoiceAndGlobalSwitch() = runTest {
        val list = listViewModel()
        backgroundScope.launch { list.uiState.collect {} }
        val viewModel = detailViewModel(localIdOf("KSEF-3"))
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.uiState.first { it.assessment != null }

        viewModel.onAutoRemindersChange(false)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.autoRemindersEnabled)
        assertNull(viewModel.uiState.value.nextReminder)
        assertEquals(listOf(localIdOf("KSEF-3")), notifier.cancelled)

        viewModel.onAutoRemindersChange(true)
        settingsStore.update { it.copy(enabled = false) }
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.autoRemindersEnabled)
        assertFalse(viewModel.uiState.value.globalRemindersEnabled)
        assertNull(viewModel.uiState.value.nextReminder)
    }

    @Test
    fun list_calendarMonth_marksDueDatesAndPinsUnpaidOutside() = runTest {
        val viewModel = listViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.uiState.first { !it.isLoading && !it.isImporting }

        viewModel.onViewModeChange(BuddyViewMode.CALENDAR)
        val calendarUi = viewModel.uiState.value.calendar!!

        assertEquals(CalendarRange.MONTH, calendarUi.model.range)
        // Grudzień 2026: od poniedziałku 30.11 do niedzieli 3.01.2027.
        assertEquals(LocalDate(2026, 11, 30), calendarUi.model.start)
        assertEquals(LocalDate(2027, 1, 3), calendarUi.model.end)
        assertEquals(5, calendarUi.model.weeks.size)
        // Domyślnie wybrany jest dzisiejszy dzień z fakturą „dziś”.
        assertEquals(TODAY, calendarUi.selectedDate)
        assertEquals(listOf("KSEF-2"), calendarUi.selectedInvoices.map { it.invoice.ksefNumber })
        // Bez jednego terminu: nie mieszczą się w żadnym dniu, więc są na górze.
        assertEquals(
            listOf("KSEF-4", "KSEF-6"),
            calendarUi.model.outsideUnpaid.map { it.invoice.ksefNumber },
        )
    }

    @Test
    fun list_calendarWeek_navigationAndDaySelection() = runTest {
        val viewModel = listViewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.uiState.first { !it.isLoading && !it.isImporting }
        viewModel.onViewModeChange(BuddyViewMode.CALENDAR)

        viewModel.onCalendarRangeChange(CalendarRange.WEEK)
        val model = viewModel.uiState.value.calendar!!.model
        assertEquals(TODAY, model.start)
        assertEquals(
            listOf("KSEF-1", "KSEF-4", "KSEF-6"),
            model.outsideUnpaid.map { it.invoice.ksefNumber },
        )

        viewModel.onNextPeriodClick()
        var calendarUi = viewModel.uiState.value.calendar!!
        assertEquals(TODAY.plusDays(7), calendarUi.model.start)
        assertNull(calendarUi.selectedDate)
        assertEquals(
            listOf("KSEF-1", "KSEF-2", "KSEF-3", "KSEF-4", "KSEF-6"),
            calendarUi.model.outsideUnpaid.map { it.invoice.ksefNumber },
        )

        viewModel.onTodayClick()
        viewModel.onDayClick(TODAY.plusDays(3))
        calendarUi = viewModel.uiState.value.calendar!!
        assertEquals(TODAY, calendarUi.model.start)
        assertEquals(listOf("KSEF-3"), calendarUi.selectedInvoices.map { it.invoice.ksefNumber })

        viewModel.onDayClick(TODAY.plusDays(3))
        assertNull(viewModel.uiState.value.calendar!!.selectedDate)

        viewModel.onViewModeChange(BuddyViewMode.LIST)
        assertNull(viewModel.uiState.value.calendar)
    }

    @Test
    fun list_viewModeAndRange_areSavedForNextLaunch() = runTest {
        val first = listViewModel()
        backgroundScope.launch { first.uiState.collect {} }
        first.uiState.first { !it.isLoading && !it.isImporting }
        first.onViewModeChange(BuddyViewMode.CALENDAR)
        first.onCalendarRangeChange(CalendarRange.WEEK)

        assertEquals(BuddyViewMode.CALENDAR, appearanceStore.appearance.value.viewMode)
        assertEquals(CalendarRange.WEEK, appearanceStore.appearance.value.calendarRange)

        // Ponowne uruchomienie: nowy ViewModel startuje w zapisanym widoku.
        val next = listViewModel()
        backgroundScope.launch { next.uiState.collect {} }
        val state = next.uiState.first { !it.isLoading && !it.isImporting }
        assertEquals(BuddyViewMode.CALENDAR, state.viewMode)
        assertEquals(CalendarRange.WEEK, state.calendar!!.model.range)
    }

    @Test
    fun settings_changesUpdatePlanPreview() = runTest {
        val list = listViewModel()
        backgroundScope.launch { list.uiState.collect {} }
        val viewModel = BuddyReminderSettingsViewModel(observe(), settingsStore, planner, calendar)
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        // Dzisiejsze przypomnienia o 9:00 już minęły (jest 10:00).
        assertEquals(
            TODAY.plusDays(1).atTime(9, 0),
            viewModel.uiState.value.upcoming.first().reminder.at,
        )

        viewModel.onTimeSelected(LocalTime(18, 0))
        advanceUntilIdle()
        assertEquals(TODAY.atTime(18, 0), viewModel.uiState.value.upcoming.first().reminder.at)
        assertTrue(
            viewModel.uiState.value.upcoming.size <= BuddyReminderSettingsViewModel.PREVIEW_LIMIT
        )

        viewModel.onDayBeforeClick(3)
        viewModel.onDayBeforeClick(14)
        viewModel.onDueDayChange(false)
        viewModel.onOverdueRepeatSelected(OverdueRepeat.WEEKLY)
        viewModel.onRemindToCheckChange(false)
        advanceUntilIdle()
        assertEquals(
            ReminderSettings(
                time = LocalTime(18, 0),
                daysBefore = setOf(7, 1, 14),
                onDueDay = false,
                overdueRepeat = OverdueRepeat.WEEKLY,
                remindToCheck = false,
            ),
            viewModel.uiState.value.settings,
        )

        viewModel.onEnabledChange(false)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.upcoming.isEmpty())

        viewModel.onRestoreDefaultsClick()
        advanceUntilIdle()
        assertEquals(ReminderSettings(), viewModel.uiState.value.settings)
    }

    @Test
    fun detail_checkReminder_showsNotificationForDueToday() = runTest {
        val list = listViewModel()
        backgroundScope.launch { list.uiState.collect {} }
        val viewModel = detailViewModel(localIdOf("KSEF-2"))

        viewModel.onCheckReminderClick()

        assertEquals(
            BuddyDetailEvent.ShowMessage(UiText.Resource(Res.string.buddy_reminder_shown)),
            viewModel.events.first(),
        )
        assertEquals(ReminderType.PAYMENT_DUE_TODAY, notifier.shown.single().type)
    }

    @Test
    fun detail_checkReminder_reportsBlockedAndNotDue() = runTest {
        val list = listViewModel()
        backgroundScope.launch { list.uiState.collect {} }
        notifier.allowed = false
        val dueToday = detailViewModel(localIdOf("KSEF-2"))
        val noRule = detailViewModel(localIdOf("KSEF-4"))

        dueToday.onCheckReminderClick()
        noRule.onCheckReminderClick()

        assertEquals(
            BuddyDetailEvent.ShowMessage(UiText.Resource(Res.string.buddy_reminder_blocked)),
            dueToday.events.first(),
        )
        assertEquals(
            BuddyDetailEvent.ShowMessage(UiText.Resource(Res.string.buddy_reminder_not_due)),
            noRule.events.first(),
        )
    }

    @Test
    fun detail_withoutDebugActions_ignoresReminderCheck() = runTest {
        val list = listViewModel()
        backgroundScope.launch { list.uiState.collect {} }
        val viewModel = detailViewModel(localIdOf("KSEF-2"), debugActions = null)

        viewModel.onCheckReminderClick()
        advanceUntilIdle()

        assertTrue(notifier.shown.isEmpty())
        assertFalse(viewModel.uiState.value.hasDebugActions)
    }

    @Test
    fun detail_unknownInvoice_isNotFound() = runTest {
        val viewModel = detailViewModel("missing")
        backgroundScope.launch { viewModel.uiState.collect {} }

        val state = viewModel.uiState.first { !it.isLoading }

        assertTrue(state.isNotFound)
    }
}

/** Magazyn, którego odczyt można „zablokować” jak przy utraconym kluczu. */
private class LockableStore(private val delegate: InMemoryBuddyInvoiceStore) :
    BuddyInvoiceStore by delegate {
    var unavailable = false

    override val invoices: Flow<List<StoredInvoice>> = flow {
        if (unavailable) throw BuddyStorageUnavailableException()
        emitAll(delegate.invoices)
    }
}

/** Odczyt działa, zapis decyzji nie (np. klucz utracony w trakcie). */
private class WriteLockedStore(private val delegate: InMemoryBuddyInvoiceStore) :
    BuddyInvoiceStore by delegate {
    override suspend fun markPaid(localId: String, at: kotlin.time.Instant) {
        throw BuddyStorageUnavailableException()
    }
}

private fun BuddySection.isWaiting(): Boolean =
    this == BuddySection.OVERDUE || this == BuddySection.TO_PAY || this == BuddySection.TO_CHECK
