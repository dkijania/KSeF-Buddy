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

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import com.kgurgul.openksef.buddy.FakeBuddyNotifier
import com.kgurgul.openksef.buddy.FakeBuddySource
import com.kgurgul.openksef.buddy.TODAY
import com.kgurgul.openksef.buddy.calendarAt
import com.kgurgul.openksef.buddy.data.InMemoryBuddyInvoiceStore
import com.kgurgul.openksef.buddy.domain.BuddySection
import com.kgurgul.openksef.buddy.domain.DeleteBuddyDataInteractor
import com.kgurgul.openksef.buddy.domain.ImportBuddyInvoicesInteractor
import com.kgurgul.openksef.buddy.domain.InMemoryBuddyAppearanceStore
import com.kgurgul.openksef.buddy.domain.InMemoryBuddyNotificationLog
import com.kgurgul.openksef.buddy.domain.InMemoryBuddySyncStateStore
import com.kgurgul.openksef.buddy.domain.InMemoryReminderSettingsStore
import com.kgurgul.openksef.buddy.domain.InvoiceAssessment
import com.kgurgul.openksef.buddy.domain.ObserveBuddyInvoicesInteractor
import com.kgurgul.openksef.buddy.domain.PaymentClassifier
import com.kgurgul.openksef.buddy.domain.UpdateInvoiceDecisionInteractor
import com.kgurgul.openksef.buddy.plusDays
import com.kgurgul.openksef.buddy.testInvoice
import com.kgurgul.openksef.buddy.ui.list.BuddyListActions
import com.kgurgul.openksef.buddy.ui.list.BuddyListScreen
import com.kgurgul.openksef.buddy.ui.list.BuddyListUiState
import com.kgurgul.openksef.buddy.ui.list.BuddyListViewModel
import com.kgurgul.openksef.buddy.ui.list.BuddySectionUi
import com.kgurgul.openksef.common.TestDispatchersProvider
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers

/**
 * Gesty na prawdziwym ekranie listy (Compose na desktopie, bez emulatora): przesunięcie, snackbar
 * „Cofnij” i powrót wiersza na miejsce.
 */
@OptIn(ExperimentalTestApi::class)
class BuddyListSwipeUiTest {

    private val calendar = calendarAt()
    private val dispatchers = TestDispatchersProvider(Dispatchers.Unconfined)
    private var nextId = 0
    private val store = InMemoryBuddyInvoiceStore(newId = { "local-${++nextId}" })
    private val notifier = FakeBuddyNotifier()
    private val source =
        FakeBuddySource(
            listOf(
                testInvoice(1, dueDates = listOf(TODAY.plusDays(3)), sellerName = "Dostawca Alfa"),
                testInvoice(2, dueDates = listOf(TODAY.plusDays(5)), sellerName = "Dostawca Beta"),
            )
        )

    private fun viewModel(): BuddyListViewModel {
        val syncState = InMemoryBuddySyncStateStore()
        return BuddyListViewModel(
            observeBuddyInvoicesInteractor =
                ObserveBuddyInvoicesInteractor(dispatchers, store, PaymentClassifier(), calendar),
            importBuddyInvoicesInteractor =
                ImportBuddyInvoicesInteractor(dispatchers, source, store, syncState, calendar),
            deleteBuddyDataInteractor =
                DeleteBuddyDataInteractor(
                    dispatchers,
                    store,
                    InMemoryReminderSettingsStore(),
                    notifier,
                    InMemoryBuddyNotificationLog(),
                    syncState,
                    InMemoryBuddyAppearanceStore(),
                ),
            updateInvoiceDecisionInteractor =
                UpdateInvoiceDecisionInteractor(dispatchers, store, notifier, calendar),
            syncStateStore = syncState,
            notifier = notifier,
            source = source,
            calendar = calendar,
            appearanceStore = InMemoryBuddyAppearanceStore(),
            debugActions = null,
        )
    }

    private fun androidx.compose.ui.test.ComposeUiTest.showList() {
        val viewModel = viewModel()
        setContent {
            MaterialTheme {
                BuddyListScreen(
                    viewModel = viewModel,
                    onInvoiceClick = {},
                )
            }
        }
        waitUntil(timeoutMillis = 5_000) {
            onAllNodes(hasText("Dostawca Alfa")).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun androidx.compose.ui.test.ComposeUiTest.undo() {
        waitUntil(timeoutMillis = 5_000) {
            onAllNodes(hasText("Cofnij")).fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithText("Cofnij").performClick()
    }

    @Test
    fun swipeLeftThenUndo_bringsIgnoredRowBackIntoView() = runComposeUiTest {
        showList()

        onNodeWithText("Dostawca Alfa").performTouchInput { swipeLeft() }
        waitUntil(timeoutMillis = 5_000) { store.decisions.value.values.any { it.isIgnored } }
        // Sekcja „Zignorowane” jest zwinięta: wiersz znika z listy.
        waitUntil(timeoutMillis = 5_000) {
            onAllNodes(hasText("Dostawca Alfa")).fetchSemanticsNodes().isEmpty()
        }

        undo()

        waitUntil(timeoutMillis = 5_000) { store.decisions.value.isEmpty() }
        waitForIdle()
        mainClock.advanceTimeBy(2_000)
        waitForIdle()
        onNodeWithText("Dostawca Alfa").assertIsDisplayed()
    }

    /** Zignorowaną fakturę przywraca też gest w prawo w rozwiniętej sekcji „Zignorowane”. */
    @Test
    fun ignoredRow_swipeRight_restoresIt() = runComposeUiTest {
        showList()
        onNodeWithText("Dostawca Alfa").performTouchInput { swipeLeft() }
        waitUntil(timeoutMillis = 5_000) { store.decisions.value.values.any { it.isIgnored } }
        waitUntil(timeoutMillis = 5_000) {
            onAllNodes(hasText("Dostawca Alfa")).fetchSemanticsNodes().isEmpty()
        }

        onNode(hasScrollAction()).performScrollToNode(hasText(IGNORED_SHOW))
        onNodeWithText(IGNORED_SHOW).performClick()
        waitForIdle()
        // Sekcja „Zignorowane” jest na dole listy, pod kartą powitalną i innymi fakturami.
        onNode(hasScrollAction()).performScrollToNode(hasText("Dostawca Alfa"))
        onNodeWithText("Dostawca Alfa").performTouchInput { swipeRight() }

        waitUntil(timeoutMillis = 5_000) { store.decisions.value.values.none { it.isIgnored } }
        waitForIdle()
        onNodeWithText("Dostawca Alfa").assertIsDisplayed()
    }

    @Test
    fun swipeRightThenUndo_bringsRowBackIntoView() = runComposeUiTest {
        showList()

        onNodeWithText("Dostawca Beta").performTouchInput { swipeRight() }
        waitUntil(timeoutMillis = 5_000) { store.decisions.value.values.any { it.isMarkedPaid } }

        undo()

        waitUntil(timeoutMillis = 5_000) { store.decisions.value.isEmpty() }
        waitForIdle()
        onNodeWithText("Dostawca Beta").assertIsDisplayed()
    }

    /** Dwa gesty pod rząd: „Cofnij” dotyczy ostatniego, a nie pierwszego. */
    @Test
    fun undoAfterTwoSwipes_undoesTheLastOne() = runComposeUiTest {
        showList()
        // Czas jak na telefonie: między gestami mija sekunda, a snackbar trwa 10 s.
        mainClock.autoAdvance = false

        onNodeWithText("Dostawca Beta").performTouchInput { swipeRight() }
        mainClock.advanceTimeBy(1_000)
        onNodeWithText("Dostawca Alfa").performTouchInput { swipeLeft() }
        mainClock.advanceTimeBy(1_000)
        assertTrue(store.decisions.value.values.any { it.isIgnored })
        assertTrue(store.decisions.value.values.any { it.isMarkedPaid })

        onNodeWithText("Cofnij").performClick()
        mainClock.advanceTimeBy(1_000)

        assertTrue(store.decisions.value.values.none { it.isIgnored }, "Cofnięto nie ten gest")
        assertTrue(store.decisions.value.values.single().isMarkedPaid)
        onNodeWithText("Dostawca Alfa").assertIsDisplayed()
    }

    /**
     * Na telefonie decyzja może dotrzeć do listy, zanim wiersz wróci na miejsce po geście. Tu
     * zmiana stanu jest natychmiastowa (w tej samej klatce co gest).
     */
    @Test
    fun immediateStateChange_swipeLeftThenRestore_rowIsNotLeftSwipedAway() = runComposeUiTest {
        val alfa =
            classify(
                testInvoice(1, dueDates = listOf(TODAY.plusDays(3)), sellerName = "Dostawca Alfa"),
                "a",
            )
        val ignoredAlfa = classify(alfa.invoice, "a", ignored = true)
        val beta =
            classify(
                testInvoice(2, dueDates = listOf(TODAY.plusDays(5)), sellerName = "Dostawca Beta"),
                "b",
            )
        fun stateOf(vararg items: InvoiceAssessment) =
            BuddyListUiState(
                sections =
                    BuddySection.entries.map { s ->
                        BuddySectionUi(s, items.filter { it.section == s })
                    },
                isLoading = false,
            )
        var uiState by mutableStateOf(stateOf(alfa, beta))
        setContent {
            MaterialTheme {
                BuddyListScreen(
                    uiState = uiState,
                    snackbarHostState = remember { SnackbarHostState() },
                    actions =
                        BuddyListActions(onSwipeIgnore = { uiState = stateOf(ignoredAlfa, beta) }),
                )
            }
        }

        onNodeWithText("Dostawca Alfa").performTouchInput { swipeLeft() }
        waitUntil(timeoutMillis = 5_000) {
            onAllNodes(hasText("Dostawca Alfa")).fetchSemanticsNodes().isEmpty()
        }

        uiState = stateOf(alfa, beta)
        waitForIdle()

        val bounds = onNodeWithText("Dostawca Alfa").fetchSemanticsNode().boundsInRoot
        assertTrue(bounds.left in 0f..40f, "Wiersz po przywróceniu jest przesunięty: $bounds")
    }

    private fun classify(
        invoice: com.kgurgul.openksef.buddy.domain.BuddyInvoice,
        id: String,
        ignored: Boolean = false,
    ) =
        PaymentClassifier()
            .assess(
                com.kgurgul.openksef.buddy.domain.StoredInvoice(id, invoice),
                com.kgurgul.openksef.buddy.domain.LocalDecision(
                    ignoredAt = if (ignored) kotlin.time.Instant.fromEpochSeconds(1) else null
                ),
                TODAY,
            )

    private companion object {
        const val IGNORED_SHOW = "Pokaż zignorowane"
    }
}
