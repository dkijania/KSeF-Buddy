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
import com.kgurgul.openksef.buddy.domain.BuddySection
import com.kgurgul.openksef.buddy.domain.ImportBuddyInvoicesInteractor
import com.kgurgul.openksef.buddy.domain.InvoiceAssessment
import com.kgurgul.openksef.buddy.domain.ObserveBuddyInvoicesInteractor
import com.kgurgul.openksef.common.UiText
import com.kgurgul.openksef.domain.invoke
import com.kgurgul.openksef.domain.observe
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
import openksef.shared.generated.resources.buddy_import_failed
import openksef.shared.generated.resources.buddy_import_result

/** Sekcja listy; [items] są już posortowane od najpilniejszych. */
data class BuddySectionUi(val section: BuddySection, val items: List<InvoiceAssessment>) {
    val count: Int
        get() = items.size
}

/**
 * @property isSampleData źródło podaje dane przykładowe (baner „Dane przykładowe”)
 * @property hasDebugActions dostępne akcje demo (tylko build debug)
 */
data class BuddyListUiState(
    val sections: List<BuddySectionUi> =
        BuddySection.entries.map { BuddySectionUi(it, emptyList()) },
    val isLoading: Boolean = true,
    val isImporting: Boolean = false,
    val isSampleData: Boolean = false,
    val hasDebugActions: Boolean = false,
)

sealed interface BuddyListEvent {
    data class ShowMessage(val message: UiText) : BuddyListEvent
}

class BuddyListViewModel(
    observeBuddyInvoicesInteractor: ObserveBuddyInvoicesInteractor,
    private val importBuddyInvoicesInteractor: ImportBuddyInvoicesInteractor,
    source: BuddyInvoiceSource,
    private val debugActions: BuddyDebugActions?,
) : ViewModel() {

    private val isImporting = MutableStateFlow(false)
    private val staticState =
        BuddyListUiState(isSampleData = source.isSampleData, hasDebugActions = debugActions != null)

    val uiState: StateFlow<BuddyListUiState> =
        combine(observeBuddyInvoicesInteractor.observe(), isImporting) { assessments, importing ->
                staticState.copy(
                    sections =
                        BuddySection.entries.map { section ->
                            BuddySectionUi(section, assessments.filter { it.section == section })
                        },
                    isLoading = false,
                    isImporting = importing,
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
