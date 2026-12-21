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
import com.kgurgul.openksef.buddy.data.InMemoryBuddyInvoiceStore
import com.kgurgul.openksef.buddy.domain.BuddySection
import com.kgurgul.openksef.buddy.domain.CheckInvoiceReminderInteractor
import com.kgurgul.openksef.buddy.domain.ImportBuddyInvoicesInteractor
import com.kgurgul.openksef.buddy.domain.ObserveBuddyInvoicesInteractor
import com.kgurgul.openksef.buddy.domain.PaymentClassifier
import com.kgurgul.openksef.buddy.domain.ReminderPolicy
import com.kgurgul.openksef.buddy.domain.ReminderType
import com.kgurgul.openksef.buddy.domain.UpdateInvoiceDecisionInteractor
import com.kgurgul.openksef.buddy.plusDays
import com.kgurgul.openksef.buddy.sixCaseInvoices
import com.kgurgul.openksef.buddy.ui.detail.BuddyDetailEvent
import com.kgurgul.openksef.buddy.ui.detail.BuddyDetailViewModel
import com.kgurgul.openksef.buddy.ui.list.BuddyListEvent
import com.kgurgul.openksef.buddy.ui.list.BuddyListViewModel
import com.kgurgul.openksef.common.TestDispatchersProvider
import com.kgurgul.openksef.common.UiText
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import openksef.shared.generated.resources.Res
import openksef.shared.generated.resources.buddy_import_failed
import openksef.shared.generated.resources.buddy_import_result
import openksef.shared.generated.resources.buddy_marked_paid
import openksef.shared.generated.resources.buddy_reminder_blocked
import openksef.shared.generated.resources.buddy_reminder_not_due
import openksef.shared.generated.resources.buddy_reminder_shown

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

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun observe() = ObserveBuddyInvoicesInteractor(dispatchers, store, classifier, calendar)

    private fun listViewModel(debugActions: BuddyDebugActions? = source) =
        BuddyListViewModel(
            observeBuddyInvoicesInteractor = observe(),
            importBuddyInvoicesInteractor =
                ImportBuddyInvoicesInteractor(dispatchers, source, store),
            source = source,
            debugActions = debugActions,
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
                    ReminderPolicy(),
                    notifier,
                    calendar,
                ),
            calendar = calendar,
            debugActions = debugActions,
        )

    /** localId faktury o podanym numerze KSeF (po imporcie). */
    private fun localIdOf(ksefNumber: String): String =
        store.invoices.value.first { it.invoice.ksefNumber == ksefNumber }.localId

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
            ),
            state.sections.associate { it.section to it.count },
        )
        assertEquals(
            listOf("KSEF-2", "KSEF-3"),
            state.sections[1].items.map { it.invoice.ksefNumber },
        )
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
    fun detail_reminderDate_keepsDocumentDueDate() = runTest {
        val list = listViewModel()
        backgroundScope.launch { list.uiState.collect {} }
        val viewModel = detailViewModel(localIdOf("KSEF-3"))
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.onReminderDateSelected(TODAY.plusDays(1))
        advanceUntilIdle()

        val assessment = viewModel.uiState.value.assessment
        assertEquals(TODAY.plusDays(3), assessment?.documentDueDate)
        assertEquals(TODAY.plusDays(1), assessment?.reminderDate)

        viewModel.onClearReminderDateClick()
        advanceUntilIdle()

        assertEquals(TODAY.plusDays(3), viewModel.uiState.value.assessment?.reminderDate)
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
