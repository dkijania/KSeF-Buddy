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

package com.kgurgul.openksef.buddy.ui.welcome

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kgurgul.openksef.buddy.domain.BuddyAppearance
import com.kgurgul.openksef.buddy.domain.BuddyAppearanceStore
import com.kgurgul.openksef.buddy.domain.BuddyViewMode
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * @property name imię w polu (jeszcze niezapisane)
 * @property viewMode wybrany widok faktur
 * @property isSaving zapis w toku; przycisk nieaktywny, żeby nie zapisać dwa razy
 */
data class BuddyWelcomeUiState(
    val name: String = "",
    val viewMode: BuddyViewMode = BuddyViewMode.LIST,
    val isSaving: Boolean = false,
)

sealed interface BuddyWelcomeEvent {
    /** Wybory zapisane: dalej do logowania. */
    data object Finished : BuddyWelcomeEvent
}

/**
 * Pierwsze uruchomienie: imię i widok faktur. Nic nie jest zapisywane przed „Zaczynamy”, a po
 * zapisie ekran już się nie pokaże (zmiany potem w profilu). Po aktualizacji aplikacji podpowiada
 * wcześniej zapisane imię i widok.
 */
class BuddyWelcomeViewModel(private val appearanceStore: BuddyAppearanceStore) : ViewModel() {

    private data class Draft(
        val name: String? = null,
        val viewMode: BuddyViewMode? = null,
        val isSaving: Boolean = false,
    )

    private val draft = MutableStateFlow(Draft())

    val uiState: StateFlow<BuddyWelcomeUiState> =
        combine(appearanceStore.appearance, draft) { appearance, draft ->
                BuddyWelcomeUiState(
                    name = draft.name ?: appearance.name,
                    viewMode = draft.viewMode ?: appearance.viewMode,
                    isSaving = draft.isSaving,
                )
            }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                BuddyWelcomeUiState(),
            )

    private val eventChannel = Channel<BuddyWelcomeEvent>(Channel.BUFFERED)
    val events: Flow<BuddyWelcomeEvent> = eventChannel.receiveAsFlow()

    fun onNameChange(raw: String) {
        draft.update { it.copy(name = BuddyAppearance.cleanName(raw)) }
    }

    fun onViewModeSelect(mode: BuddyViewMode) {
        draft.update { it.copy(viewMode = mode) }
    }

    fun onStartClick() {
        val current = draft.value
        if (current.isSaving) return
        val saved = appearanceStore.appearance.value
        val name = (current.name ?: saved.name).trim()
        val viewMode = current.viewMode ?: saved.viewMode
        draft.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            try {
                appearanceStore.update {
                    it.copy(name = name, viewMode = viewMode, welcomeDone = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Nieudany zapis nie zatrzymuje na powitaniu: pokaże się przy następnym starcie.
            }
            eventChannel.send(BuddyWelcomeEvent.Finished)
        }
    }
}
