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
import com.kgurgul.openksef.buddy.data.BuddyEnvironment
import com.kgurgul.openksef.buddy.data.BuddyInvoiceStore
import com.kgurgul.openksef.buddy.data.BuddyProfile
import com.kgurgul.openksef.buddy.data.InMemoryBuddyInvoiceStore
import com.kgurgul.openksef.buddy.domain.AccentColor
import com.kgurgul.openksef.buddy.domain.BuddyAppearance
import com.kgurgul.openksef.buddy.domain.BuddySessionCloser
import com.kgurgul.openksef.buddy.domain.BuddyViewMode
import com.kgurgul.openksef.buddy.domain.DeleteBuddyDataInteractor
import com.kgurgul.openksef.buddy.domain.InMemoryBuddyAppearanceStore
import com.kgurgul.openksef.buddy.domain.InMemoryBuddyNotificationLog
import com.kgurgul.openksef.buddy.domain.InMemoryBuddySyncStateStore
import com.kgurgul.openksef.buddy.domain.InMemoryReminderSettingsStore
import com.kgurgul.openksef.buddy.domain.ThemeMode
import com.kgurgul.openksef.buddy.ui.profile.BuddyProfileEvent
import com.kgurgul.openksef.buddy.ui.profile.BuddyProfileViewModel
import com.kgurgul.openksef.common.TestDispatchersProvider
import com.kgurgul.openksef.common.UiText
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
import openksef.shared.generated.resources.buddy_data_deleted
import openksef.shared.generated.resources.buddy_delete_failed

@OptIn(ExperimentalCoroutinesApi::class)
class BuddyProfileViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val dispatchers = TestDispatchersProvider(testDispatcher)
    private val appearanceStore = InMemoryBuddyAppearanceStore()
    private val store = InMemoryBuddyInvoiceStore()
    private var closedSessions = 0
    private var closeFailure: Exception? = null
    private val sessionCloser = BuddySessionCloser {
        closedSessions++
        closeFailure?.let { throw it }
    }

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(
        profile: BuddyProfile = BuddyProfile.DEMO,
        from: BuddyInvoiceStore = store,
    ) =
        BuddyProfileViewModel(
            appearanceStore = appearanceStore,
            deleteBuddyDataInteractor =
                DeleteBuddyDataInteractor(
                    dispatchers,
                    from,
                    InMemoryReminderSettingsStore(),
                    FakeBuddyNotifier(),
                    InMemoryBuddyNotificationLog(),
                    InMemoryBuddySyncStateStore(),
                    appearanceStore,
                ),
            sessionCloser = sessionCloser,
            source = FakeBuddySource(profile = profile),
        )

    @Test
    fun viewModeSelect_isSavedAsStartView() = runTest {
        val viewModel = viewModel()
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.onViewModeSelect(BuddyViewMode.CALENDAR)
        advanceUntilIdle()

        assertEquals(BuddyViewMode.CALENDAR, appearanceStore.appearance.value.viewMode)
        assertEquals(BuddyViewMode.CALENDAR, viewModel.uiState.value.viewMode)
    }

    @Test
    fun initialState_showsSavedAppearanceAndEnvironment() = runTest {
        appearanceStore.update {
            it.copy(name = "Ola", themeMode = ThemeMode.DARK, accent = AccentColor.TEAL)
        }
        val vm = viewModel(BuddyProfile(BuddyEnvironment.TEST, "fikcyjny"))
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals("Ola", state.name)
        assertEquals(ThemeMode.DARK, state.themeMode)
        assertEquals(AccentColor.TEAL, state.accent)
        assertEquals(BuddyEnvironment.TEST, state.environment)
        assertFalse(state.isDemo)
    }

    @Test
    fun nameChange_keepsTypedTextAndSavesTrimmedName() = runTest {
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        vm.onNameChange("  Anna ")
        advanceUntilIdle()

        // W polu zostaje spacja na końcu, żeby dało się dopisać drugie imię.
        assertEquals("Anna ", vm.uiState.value.name)
        assertEquals("Anna", appearanceStore.appearance.value.name)

        vm.onNameChange("Anna Maria\n" + "x".repeat(50))
        advanceUntilIdle()
        assertEquals(BuddyAppearance.MAX_NAME_LENGTH, vm.uiState.value.name.length)
        assertFalse(appearanceStore.appearance.value.name.contains('\n'))
    }

    @Test
    fun themeAndAccentSelection_areSaved() = runTest {
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        vm.onThemeModeSelect(ThemeMode.LIGHT)
        vm.onAccentSelect(AccentColor.ORANGE)
        advanceUntilIdle()

        assertEquals(ThemeMode.LIGHT, appearanceStore.appearance.value.themeMode)
        assertEquals(AccentColor.ORANGE, appearanceStore.appearance.value.accent)
        assertEquals(ThemeMode.LIGHT, vm.uiState.value.themeMode)
        assertEquals(AccentColor.ORANGE, vm.uiState.value.accent)
    }

    @Test
    fun changeToken_closesSessionAndOpensLogin() = runTest {
        val vm = viewModel()

        vm.onChangeTokenClick()

        assertEquals(BuddyProfileEvent.OpenLogin, vm.events.first())
        assertEquals(1, closedSessions)
        assertFalse(vm.uiState.value.isClosingSession)
    }

    @Test
    fun changeToken_failedSessionClose_stillOpensLogin() = runTest {
        closeFailure = IllegalStateException("brak sieci")
        val vm = viewModel()

        vm.onChangeTokenClick()

        assertEquals(BuddyProfileEvent.OpenLogin, vm.events.first())
    }

    @Test
    fun deleteData_needsConfirmation() = runTest {
        appearanceStore.update { it.copy(name = "Ola", accent = AccentColor.GREEN) }
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        vm.onDeleteDataClick()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.showDeleteConfirmation)
        vm.onDeleteDataDismiss()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.showDeleteConfirmation)
        assertEquals("Ola", appearanceStore.appearance.value.name)

        vm.onDeleteDataClick()
        vm.onDeleteDataConfirm()

        assertEquals(
            BuddyProfileEvent.ShowMessage(UiText.Resource(Res.string.buddy_data_deleted)),
            vm.events.first(),
        )
        advanceUntilIdle()
        assertFalse(vm.uiState.value.showDeleteConfirmation)
        assertEquals(BuddyAppearance(), appearanceStore.appearance.value)
        assertEquals("", vm.uiState.value.name)
    }

    @Test
    fun deleteData_failure_keepsAppearanceAndReportsError() = runTest {
        appearanceStore.update { it.copy(name = "Ola") }
        val failing =
            object : BuddyInvoiceStore by store {
                override suspend fun deleteProfileData() {
                    throw IllegalStateException("magazyn niedostępny")
                }
            }
        val vm = viewModel(from = failing)

        vm.onDeleteDataConfirm()

        assertEquals(
            BuddyProfileEvent.ShowMessage(UiText.Resource(Res.string.buddy_delete_failed)),
            vm.events.first(),
        )
        assertEquals("Ola", appearanceStore.appearance.value.name)
    }
}
