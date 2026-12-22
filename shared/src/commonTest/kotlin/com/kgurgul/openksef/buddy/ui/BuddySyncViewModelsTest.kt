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
import com.kgurgul.openksef.buddy.calendarAt
import com.kgurgul.openksef.buddy.data.BuddyEnvironment
import com.kgurgul.openksef.buddy.data.BuddyProfile
import com.kgurgul.openksef.buddy.data.InMemoryBuddyInvoiceStore
import com.kgurgul.openksef.buddy.data.InMemoryBuddyProfileProvider
import com.kgurgul.openksef.buddy.domain.AuditEntry
import com.kgurgul.openksef.buddy.domain.AuditEvent
import com.kgurgul.openksef.buddy.domain.BuddyAppInfo
import com.kgurgul.openksef.buddy.domain.BuddySection
import com.kgurgul.openksef.buddy.domain.BuddySessionCloser
import com.kgurgul.openksef.buddy.domain.CheckInvoiceReminderInteractor
import com.kgurgul.openksef.buddy.domain.DeleteBuddyDataInteractor
import com.kgurgul.openksef.buddy.domain.DocumentStatus
import com.kgurgul.openksef.buddy.domain.ImportBuddyInvoicesInteractor
import com.kgurgul.openksef.buddy.domain.InMemoryBuddyAppearanceStore
import com.kgurgul.openksef.buddy.domain.InMemoryBuddyAuditLog
import com.kgurgul.openksef.buddy.domain.InMemoryBuddyNotificationLog
import com.kgurgul.openksef.buddy.domain.InMemoryBuddySyncStateStore
import com.kgurgul.openksef.buddy.domain.InMemoryReminderSettingsStore
import com.kgurgul.openksef.buddy.domain.InvoiceNote
import com.kgurgul.openksef.buddy.domain.LogoutBuddyInteractor
import com.kgurgul.openksef.buddy.domain.ObserveBuddyInvoicesInteractor
import com.kgurgul.openksef.buddy.domain.PaymentClassifier
import com.kgurgul.openksef.buddy.domain.ReminderPlanner
import com.kgurgul.openksef.buddy.domain.ReviewReason
import com.kgurgul.openksef.buddy.domain.SyncProblem
import com.kgurgul.openksef.buddy.domain.UpdateInvoiceDecisionInteractor
import com.kgurgul.openksef.buddy.sixCaseInvoices
import com.kgurgul.openksef.buddy.testInvoice
import com.kgurgul.openksef.buddy.ui.about.BuddyAboutEvent
import com.kgurgul.openksef.buddy.ui.about.BuddyAboutViewModel
import com.kgurgul.openksef.buddy.ui.detail.BuddyDetailViewModel
import com.kgurgul.openksef.buddy.ui.list.BuddyListEvent
import com.kgurgul.openksef.buddy.ui.list.BuddyListViewModel
import com.kgurgul.openksef.buddy.ui.profile.BuddyProfileEvent
import com.kgurgul.openksef.buddy.ui.profile.BuddyProfileViewModel
import com.kgurgul.openksef.common.TestDispatchersProvider
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** Etap 4 i uwagi: stan synchronizacji na liście, wylogowanie, notatki, „O aplikacji”. */
@OptIn(ExperimentalCoroutinesApi::class)
class BuddySyncViewModelsTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val dispatchers = TestDispatchersProvider(testDispatcher)
    private var nextId = 0
    private val store = InMemoryBuddyInvoiceStore(newId = { "local-${++nextId}" })
    private val notifier = FakeBuddyNotifier()
    private val calendar = calendarAt()
    private val classifier = PaymentClassifier()
    private val firm = BuddyProfile(BuddyEnvironment.TEST, "1111111111")
    private val source = FakeBuddySource(sixCaseInvoices(), isSampleData = false, profile = firm)
    private val settingsStore = InMemoryReminderSettingsStore()
    private val syncState = InMemoryBuddySyncStateStore()
    private val appearanceStore = InMemoryBuddyAppearanceStore()
    private val audit = InMemoryBuddyAuditLog()
    private val profiles = InMemoryBuddyProfileProvider(firm)

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun deleteInteractor() =
        DeleteBuddyDataInteractor(
            dispatchers,
            store,
            settingsStore,
            notifier,
            InMemoryBuddyNotificationLog(),
            syncState,
            appearanceStore,
            profiles,
            audit,
            calendar,
        )

    private fun listViewModel() =
        BuddyListViewModel(
            observeBuddyInvoicesInteractor =
                ObserveBuddyInvoicesInteractor(dispatchers, store, classifier, calendar),
            importBuddyInvoicesInteractor =
                ImportBuddyInvoicesInteractor(dispatchers, source, store, syncState, calendar),
            deleteBuddyDataInteractor = deleteInteractor(),
            updateInvoiceDecisionInteractor =
                UpdateInvoiceDecisionInteractor(dispatchers, store, notifier, calendar),
            syncStateStore = syncState,
            notifier = notifier,
            source = source,
            calendar = calendar,
            appearanceStore = appearanceStore,
            debugActions = source,
        )

    @Test
    fun list_showsSyncStatusAndHidesDemoActionsForKsef() = runTest {
        val failedAt = calendar.now()
        syncState.update {
            it.copy(
                lastSuccessAt = failedAt - 1.days,
                problem = SyncProblem.RATE_LIMITED,
                historyFrom = "2026-11-21T09:00:00Z",
            )
        }
        val pending = testInvoice(50).copy(documentStatus = DocumentStatus.PENDING)
        source.invoices = sixCaseInvoices() + pending
        val vm = listViewModel()
        backgroundScope.launch { vm.uiState.collect {} }

        val state = vm.uiState.first { !it.isLoading && !it.isImporting }

        assertFalse(state.isSampleData)
        assertFalse(state.hasDebugActions)
        assertEquals(1, state.pendingDocuments)
        // Licznik „bez terminu” nie obejmuje korekt, rat ani faktur czekających na XML.
        val toCheck = state.sections.first { it.section == BuddySection.TO_CHECK }.items
        assertEquals(
            toCheck.count { it.reviewReason == ReviewReason.NO_DUE_DATE },
            state.missingDueDates,
        )
        assertTrue(state.missingDueDates in 1 until toCheck.size)
        assertEquals(Instant.parse("2026-11-21T09:00:00Z"), state.historyFrom)
        // Ostatnia próba (teraz) różni się od ostatniego sukcesu.
        assertTrue(state.lastAttemptAt != null)
    }

    @Test
    fun list_initialReviewConfirm_enablesReminders() = runTest {
        syncState.update { it.copy(initialReviewPending = true) }
        val vm = listViewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        assertTrue(vm.uiState.first { !it.isImporting && !it.isLoading }.initialReviewPending)

        vm.onInitialReviewConfirm()
        advanceUntilIdle()

        assertFalse(syncState.current().initialReviewPending)
        assertFalse(vm.uiState.value.initialReviewPending)
    }

    @Test
    fun list_extendHistory_requestsThirtyDaysBeforeHistoryStart() = runTest {
        syncState.update { it.copy(historyFrom = "2026-11-21T09:00:00Z") }
        val vm = listViewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        vm.uiState.first { !it.isImporting && it.historyFrom != null }

        vm.onExtendHistoryClick()
        advanceUntilIdle()

        assertEquals("2026-10-22T09:00:00Z", syncState.current().historyRequestedFrom)
    }

    @Test
    fun list_reconnect_opensLogin() = runTest {
        val vm = listViewModel()

        vm.onReconnectClick()

        assertEquals(BuddyListEvent.OpenLogin, vm.events.first { it is BuddyListEvent.OpenLogin })
    }

    @Test
    fun list_failedImportKeepsLastSuccessSeparateFromAttempt() = runTest {
        val success = calendar.now() - 2.days
        syncState.update { it.copy(lastSuccessAt = success) }
        source.failure = IllegalStateException("bez sieci")
        val vm = listViewModel()
        backgroundScope.launch { vm.uiState.collect {} }

        val state = vm.uiState.first { !it.isImporting && it.lastAttemptAt == calendar.now() }

        assertEquals(success, state.lastRefreshAt)
    }

    private var closedSessions = 0
    private var forgotten = 0

    private fun logout() =
        LogoutBuddyInteractor(
            sessionCloser = BuddySessionCloser { closedSessions++ },
            credentials = { forgotten++ },
            notifier = notifier,
            profiles = profiles,
            audit = audit,
            calendar = calendar,
        )

    private fun profileViewModel() =
        BuddyProfileViewModel(
            appearanceStore = appearanceStore,
            deleteBuddyDataInteractor = deleteInteractor(),
            sessionCloser = BuddySessionCloser { closedSessions++ },
            source = source,
            logout = logout(),
        )

    @Test
    fun profile_logout_closesSessionForgetsTokenAndKeepsData() = runTest {
        store.upsert(sixCaseInvoices())
        val vm = profileViewModel()
        backgroundScope.launch { vm.uiState.collect {} }

        vm.onLogoutClick()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.showLogoutConfirmation)
        vm.onLogoutConfirm()

        assertEquals(BuddyProfileEvent.LoggedOut, vm.events.first())
        assertEquals(1, closedSessions)
        assertEquals(1, forgotten)
        assertEquals(1, notifier.cancelledAll)
        assertNull(profiles.current())
        assertEquals(sixCaseInvoices().size, store.invoices.value.size)
        assertTrue(audit.all.any { it.event == AuditEvent.LOGGED_OUT })
    }

    @Test
    fun profile_logoutDismiss_doesNothing() = runTest {
        val vm = profileViewModel()
        backgroundScope.launch { vm.uiState.collect {} }

        vm.onLogoutClick()
        vm.onLogoutDismiss()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.showLogoutConfirmation)
        assertEquals(0, forgotten)
        assertEquals(firm, profiles.current())
    }

    @Test
    fun profile_automaticSync_isConsciousChoiceDefaultOff() = runTest {
        val vm = profileViewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertFalse(vm.uiState.value.automaticSync)

        vm.onAutomaticSyncChange(true)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.automaticSync)
        assertTrue(appearanceStore.appearance.value.automaticSync)
    }

    @Test
    fun deleteData_invalidatesRunningSync() = runTest {
        val before = profiles.generation

        deleteInteractor()(Unit)

        assertTrue(profiles.generation > before)
        assertTrue(audit.all.any { it.event == AuditEvent.DATA_DELETED })
    }

    private fun detailViewModel(localId: String) =
        BuddyDetailViewModel(
            localId = localId,
            observeBuddyInvoicesInteractor =
                ObserveBuddyInvoicesInteractor(dispatchers, store, classifier, calendar),
            updateInvoiceDecisionInteractor =
                UpdateInvoiceDecisionInteractor(dispatchers, store, notifier, calendar),
            checkInvoiceReminderInteractor =
                CheckInvoiceReminderInteractor(
                    dispatchers,
                    store,
                    classifier,
                    ReminderPlanner(),
                    settingsStore,
                    notifier,
                    calendar,
                ),
            settingsStore = settingsStore,
            planner = ReminderPlanner(),
            calendar = calendar,
            debugActions = null,
        )

    @Test
    fun detail_noteIsEditedThenSavedTrimmed() = runTest {
        val localId = store.upsert(listOf(testInvoice(1))).added.single().localId
        val vm = detailViewModel(localId)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals("", vm.uiState.value.note)

        vm.onNoteChange("  zapłacone przelewem 12.03\u0007  ")
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isNoteDirty)
        assertEquals("  zapłacone przelewem 12.03  ", vm.uiState.value.note)

        vm.onNoteSave()
        advanceUntilIdle()

        assertEquals("zapłacone przelewem 12.03", store.decisions.value[localId]?.note)
        assertFalse(vm.uiState.value.isNoteDirty)
        assertEquals("zapłacone przelewem 12.03", vm.uiState.value.note)
    }

    @Test
    fun note_isLimitedAndKeepsLineBreaks() {
        val long = "a".repeat(InvoiceNote.MAX_LENGTH + 50)
        assertEquals(InvoiceNote.MAX_LENGTH, InvoiceNote.clean(long).length)
        assertEquals("linia 1\nlinia 2", InvoiceNote.clean("linia 1\nlinia 2"))
    }

    @Test
    fun about_showsDiagnosticsWithoutInvoiceData() = runTest {
        store.upsert(
            listOf(
                testInvoice(1, sellerName = "Tajny Dostawca"),
                testInvoice(2).copy(documentStatus = DocumentStatus.PENDING),
                testInvoice(3).copy(documentStatus = DocumentStatus.UNSUPPORTED),
            )
        )
        syncState.update { it.copy(problem = SyncProblem.SERVER, cursor = "2026-12-21T09:00:00Z") }
        audit.record(AuditEntry(calendar.now(), AuditEvent.SERVER_ERROR, code = 503))
        val vm =
            BuddyAboutViewModel(
                BuddyAppInfo("1.2.3", "debug", "Test"),
                profiles,
                syncState,
                audit,
                store,
                appearanceStore,
                notifier,
            )
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        val diagnostics = vm.uiState.value.diagnostics
        assertEquals(3, diagnostics.invoiceCount)
        assertEquals(1, diagnostics.pendingDocuments)
        assertEquals(1, diagnostics.unsupportedDocuments)
        assertEquals(BuddyEnvironment.TEST, diagnostics.environment)

        vm.onCopyReportClick()
        val report = (vm.events.first() as BuddyAboutEvent.CopyReport).report
        assertTrue("1.2.3" in report)
        assertTrue("SERVER_ERROR" in report && "http=503" in report)
        assertTrue("SERVER" in report)
        assertFalse("Tajny" in report)
        assertFalse("KSEF-1" in report)
        assertFalse("FV/1" in report)
        assertFalse("1111111111" in report)
    }

    @Test
    fun about_licenseToggle() = runTest {
        val vm =
            BuddyAboutViewModel(
                BuddyAppInfo(),
                profiles,
                syncState,
                audit,
                store,
                appearanceStore,
                notifier,
            )
        backgroundScope.launch { vm.uiState.collect {} }

        vm.onLicenseToggle()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.showLicense)
    }
}
