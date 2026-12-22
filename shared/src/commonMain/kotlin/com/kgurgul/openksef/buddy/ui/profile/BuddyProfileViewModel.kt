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

package com.kgurgul.openksef.buddy.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kgurgul.openksef.buddy.data.BuddyEnvironment
import com.kgurgul.openksef.buddy.data.BuddyInvoiceSource
import com.kgurgul.openksef.buddy.domain.AccentColor
import com.kgurgul.openksef.buddy.domain.BuddyAppearance
import com.kgurgul.openksef.buddy.domain.BuddyAppearanceStore
import com.kgurgul.openksef.buddy.domain.BuddySessionCloser
import com.kgurgul.openksef.buddy.domain.BuddyViewMode
import com.kgurgul.openksef.buddy.domain.DeleteBuddyDataInteractor
import com.kgurgul.openksef.buddy.domain.LogoutBuddyInteractor
import com.kgurgul.openksef.buddy.domain.ThemeMode
import com.kgurgul.openksef.common.UiText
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
import openksef.shared.generated.resources.Res
import openksef.shared.generated.resources.buddy_data_deleted
import openksef.shared.generated.resources.buddy_delete_failed

/**
 * @property name imię w polu edycji (to, co wpisano, także przed zapisem)
 * @property environment skąd pochodzą faktury: demo, KSeF testowy albo produkcyjny
 * @property isDemo dane przykładowe; zamiast „Zmień token” pokazujemy „Zaloguj się tokenem”
 */
data class BuddyProfileUiState(
    val name: String = "",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accent: AccentColor = AccentColor.BLUE,
    val environment: BuddyEnvironment = BuddyEnvironment.DEMO,
    val showDeleteConfirmation: Boolean = false,
    val showLogoutConfirmation: Boolean = false,
    val isClosingSession: Boolean = false,
    /** Praca w tle sama łączy się z KSeF zapamiętanym tokenem. */
    val automaticSync: Boolean = false,
    /** Widok faktur zapamiętany na następne uruchomienia. */
    val viewMode: BuddyViewMode = BuddyViewMode.LIST,
) {
    val isDemo: Boolean
        get() = environment == BuddyEnvironment.DEMO
}

sealed interface BuddyProfileEvent {
    data class ShowMessage(val message: UiText) : BuddyProfileEvent

    /** Przejście do formularza logowania, gdzie można podać nowy token. */
    data object OpenLogin : BuddyProfileEvent

    /** Po wylogowaniu: ekran logowania bez automatycznego logowania. */
    data object LoggedOut : BuddyProfileEvent
}

class BuddyProfileViewModel(
    private val appearanceStore: BuddyAppearanceStore,
    private val deleteBuddyDataInteractor: DeleteBuddyDataInteractor,
    private val sessionCloser: BuddySessionCloser,
    source: BuddyInvoiceSource,
    private val logout: LogoutBuddyInteractor? = null,
) : ViewModel() {

    private data class Flags(
        val showDeleteConfirmation: Boolean = false,
        val showLogoutConfirmation: Boolean = false,
        val isClosingSession: Boolean = false,
    )

    /** Tekst w polu imienia; null, dopóki użytkowniczka nic nie zmieniła. */
    private val nameDraft = MutableStateFlow<String?>(null)
    private val flags = MutableStateFlow(Flags())
    private val environment = source.profile.environment

    val uiState: StateFlow<BuddyProfileUiState> =
        combine(appearanceStore.appearance, nameDraft, flags) { appearance, draft, flags ->
                BuddyProfileUiState(
                    name = draft ?: appearance.name,
                    themeMode = appearance.themeMode,
                    accent = appearance.accent,
                    environment = environment,
                    showDeleteConfirmation = flags.showDeleteConfirmation,
                    showLogoutConfirmation = flags.showLogoutConfirmation,
                    isClosingSession = flags.isClosingSession,
                    automaticSync = appearance.automaticSync,
                    viewMode = appearance.viewMode,
                )
            }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                BuddyProfileUiState(environment = environment),
            )

    private val eventChannel = Channel<BuddyProfileEvent>(Channel.BUFFERED)
    val events: Flow<BuddyProfileEvent> = eventChannel.receiveAsFlow()

    fun onNameChange(raw: String) {
        val name = BuddyAppearance.cleanName(raw)
        nameDraft.value = name
        viewModelScope.launch { appearanceStore.update { it.copy(name = name.trim()) } }
    }

    fun onThemeModeSelect(mode: ThemeMode) {
        viewModelScope.launch { appearanceStore.update { it.copy(themeMode = mode) } }
    }

    fun onViewModeSelect(mode: BuddyViewMode) {
        viewModelScope.launch { appearanceStore.update { it.copy(viewMode = mode) } }
    }

    fun onAccentSelect(accent: AccentColor) {
        viewModelScope.launch { appearanceStore.update { it.copy(accent = accent) } }
    }

    /** Kończy sesję (jeśli jest) i otwiera formularz logowania, gdzie można wkleić nowy token. */
    fun onChangeTokenClick() {
        if (flags.value.isClosingSession) return
        flags.update { it.copy(isClosingSession = true) }
        viewModelScope.launch {
            // Brak sesji albo sieci nie blokuje zmiany tokenu.
            runCatching { sessionCloser.closeSession() }
            flags.update { it.copy(isClosingSession = false) }
            eventChannel.send(BuddyProfileEvent.OpenLogin)
        }
    }

    /** Świadomy wybór: synchronizacja w tle tokenem z telefonu albo tylko po otwarciu aplikacji. */
    fun onAutomaticSyncChange(enabled: Boolean) {
        viewModelScope.launch { appearanceStore.update { it.copy(automaticSync = enabled) } }
    }

    fun onLogoutClick() {
        flags.update { it.copy(showLogoutConfirmation = true) }
    }

    fun onLogoutDismiss() {
        flags.update { it.copy(showLogoutConfirmation = false) }
    }

    /** Kończy sesję i zapomina token; zaszyfrowane dane firmy zostają na telefonie. */
    fun onLogoutConfirm() {
        if (flags.value.isClosingSession) return
        flags.update { it.copy(showLogoutConfirmation = false, isClosingSession = true) }
        viewModelScope.launch {
            if (logout != null) logout.invoke() else runCatching { sessionCloser.closeSession() }
            flags.update { it.copy(isClosingSession = false) }
            eventChannel.send(BuddyProfileEvent.LoggedOut)
        }
    }

    fun onDeleteDataClick() {
        flags.update { it.copy(showDeleteConfirmation = true) }
    }

    fun onDeleteDataDismiss() {
        flags.update { it.copy(showDeleteConfirmation = false) }
    }

    /** Usuwa faktury, decyzje, przypomnienia oraz imię i wygląd zapisane na telefonie. */
    fun onDeleteDataConfirm() {
        flags.update { it.copy(showDeleteConfirmation = false) }
        viewModelScope.launch {
            val result = deleteBuddyDataInteractor(Unit)
            if (result.isSuccess) nameDraft.value = null
            val message =
                if (result.isSuccess) Res.string.buddy_data_deleted
                else Res.string.buddy_delete_failed
            eventChannel.send(BuddyProfileEvent.ShowMessage(UiText.Resource(message)))
        }
    }
}
