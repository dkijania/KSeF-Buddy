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

import com.kgurgul.openksef.buddy.domain.BuddyAppearance
import com.kgurgul.openksef.buddy.domain.BuddyAppearanceStore
import com.kgurgul.openksef.buddy.domain.BuddyViewMode
import com.kgurgul.openksef.buddy.domain.InMemoryBuddyAppearanceStore
import com.kgurgul.openksef.buddy.ui.welcome.BuddyWelcomeEvent
import com.kgurgul.openksef.buddy.ui.welcome.BuddyWelcomeViewModel
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class BuddyWelcomeViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun start_savesNameAndViewAndMarksWelcomeDone() = runTest {
        val store = InMemoryBuddyAppearanceStore()
        val viewModel = BuddyWelcomeViewModel(store)
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.onNameChange("  Ola\n")
        viewModel.onViewModeSelect(BuddyViewMode.CALENDAR)
        advanceUntilIdle()
        // Przed „Zaczynamy” nic nie jest zapisane.
        assertEquals(BuddyAppearance(), store.appearance.value)
        assertEquals("Ola", viewModel.uiState.value.name)
        assertEquals(BuddyViewMode.CALENDAR, viewModel.uiState.value.viewMode)

        viewModel.onStartClick()

        assertEquals(BuddyWelcomeEvent.Finished, viewModel.events.first())
        val saved = store.appearance.value
        assertEquals("Ola", saved.name)
        assertEquals(BuddyViewMode.CALENDAR, saved.viewMode)
        assertTrue(saved.welcomeDone)
    }

    @Test
    fun afterUpdate_prefillsSavedChoices_andEmptyNameIsAllowed() = runTest {
        val store =
            InMemoryBuddyAppearanceStore(
                BuddyAppearance(name = "Ola", viewMode = BuddyViewMode.CALENDAR)
            )
        val viewModel = BuddyWelcomeViewModel(store)
        backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()
        assertEquals("Ola", viewModel.uiState.value.name)
        assertEquals(BuddyViewMode.CALENDAR, viewModel.uiState.value.viewMode)

        viewModel.onNameChange("   ")
        viewModel.onStartClick()

        assertEquals(BuddyWelcomeEvent.Finished, viewModel.events.first())
        assertEquals("", store.appearance.value.name)
        assertTrue(store.appearance.value.welcomeDone)
    }

    @Test
    fun saveFailure_stillContinues_andWelcomeShowsAgainNextTime() = runTest {
        val store = FailingAppearanceStore()
        val viewModel = BuddyWelcomeViewModel(store)
        backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.onStartClick()

        assertEquals(BuddyWelcomeEvent.Finished, viewModel.events.first())
        assertFalse(store.appearance.value.welcomeDone)
    }

    private class FailingAppearanceStore : BuddyAppearanceStore {
        override val appearance: StateFlow<BuddyAppearance> = MutableStateFlow(BuddyAppearance())

        override suspend fun update(transform: (BuddyAppearance) -> BuddyAppearance) {
            throw IllegalStateException("zapis niedostępny")
        }
    }
}
