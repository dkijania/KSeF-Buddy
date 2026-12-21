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

package com.kgurgul.openksef.buddy.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kgurgul.openksef.buddy.data.BuddyDebugActions
import com.kgurgul.openksef.buddy.domain.BuddyCalendar
import com.kgurgul.openksef.buddy.domain.CheckInvoiceReminderInteractor
import com.kgurgul.openksef.buddy.domain.InvoiceAssessment
import com.kgurgul.openksef.buddy.domain.ObserveBuddyInvoicesInteractor
import com.kgurgul.openksef.buddy.domain.ReminderCheckResult
import com.kgurgul.openksef.buddy.domain.UpdateInvoiceDecisionInteractor
import com.kgurgul.openksef.buddy.domain.UpdateInvoiceDecisionInteractor.Params
import com.kgurgul.openksef.common.UiText
import com.kgurgul.openksef.domain.observe
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toLocalDateTime
import openksef.shared.generated.resources.Res
import openksef.shared.generated.resources.buddy_marked_paid
import openksef.shared.generated.resources.buddy_paid_mark_cleared
import openksef.shared.generated.resources.buddy_reminder_blocked
import openksef.shared.generated.resources.buddy_reminder_cleared
import openksef.shared.generated.resources.buddy_reminder_not_due
import openksef.shared.generated.resources.buddy_reminder_set
import openksef.shared.generated.resources.buddy_reminder_shown

/**
 * @property assessment ocena faktury; null, gdy dane jeszcze się ładują albo faktury nie ma
 * @property markedPaidAt czas oznaczenia zapłaty w strefie Europe/Warsaw
 */
data class BuddyDetailUiState(
    val isLoading: Boolean = true,
    val assessment: InvoiceAssessment? = null,
    val markedPaidAt: LocalDateTime? = null,
    val hasDebugActions: Boolean = false,
) {
    val isNotFound: Boolean
        get() = !isLoading && assessment == null
}

sealed interface BuddyDetailEvent {
    data class ShowMessage(val message: UiText) : BuddyDetailEvent
}

class BuddyDetailViewModel(
    private val localId: String,
    observeBuddyInvoicesInteractor: ObserveBuddyInvoicesInteractor,
    private val updateInvoiceDecisionInteractor: UpdateInvoiceDecisionInteractor,
    private val checkInvoiceReminderInteractor: CheckInvoiceReminderInteractor,
    private val calendar: BuddyCalendar,
    debugActions: BuddyDebugActions?,
) : ViewModel() {

    private val hasDebugActions = debugActions != null

    val uiState: StateFlow<BuddyDetailUiState> =
        observeBuddyInvoicesInteractor
            .observe()
            .map { assessments ->
                val assessment = assessments.firstOrNull { it.localId == localId }
                BuddyDetailUiState(
                    isLoading = false,
                    assessment = assessment,
                    markedPaidAt =
                        assessment?.decision?.markedPaidAt?.toLocalDateTime(calendar.timeZone),
                    hasDebugActions = hasDebugActions,
                )
            }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                BuddyDetailUiState(hasDebugActions = hasDebugActions),
            )

    private val eventChannel = Channel<BuddyDetailEvent>(Channel.BUFFERED)
    val events: Flow<BuddyDetailEvent> = eventChannel.receiveAsFlow()

    fun onMarkPaidClick() {
        update(Params.MarkPaid(localId), Res.string.buddy_marked_paid)
    }

    /** Cofa ręczne oznaczenie; status wraca do tego, co wynika z dokumentu. */
    fun onClearPaidMarkClick() {
        update(Params.ClearPaidMark(localId), Res.string.buddy_paid_mark_cleared)
    }

    /** Ustawia ręczny termin przypomnienia; termin z dokumentu zostaje bez zmian. */
    fun onReminderDateSelected(date: LocalDate) {
        update(Params.SetReminderDate(localId, date), Res.string.buddy_reminder_set)
    }

    fun onClearReminderDateClick() {
        update(Params.SetReminderDate(localId, null), Res.string.buddy_reminder_cleared)
    }

    /** Debug: stosuje reguły przypomnień do tej faktury i pokazuje prawdziwe powiadomienie. */
    fun onCheckReminderClick() {
        if (!hasDebugActions) return
        viewModelScope.launch {
            val message =
                when (checkInvoiceReminderInteractor(localId)) {
                    is ReminderCheckResult.Shown -> Res.string.buddy_reminder_shown
                    is ReminderCheckResult.Blocked -> Res.string.buddy_reminder_blocked
                    ReminderCheckResult.NotDueToday,
                    ReminderCheckResult.InvoiceNotFound -> Res.string.buddy_reminder_not_due
                }
            eventChannel.send(BuddyDetailEvent.ShowMessage(UiText.Resource(message)))
        }
    }

    private fun update(
        params: Params,
        message: org.jetbrains.compose.resources.StringResource,
    ) {
        viewModelScope.launch {
            updateInvoiceDecisionInteractor(params)
            eventChannel.send(BuddyDetailEvent.ShowMessage(UiText.Resource(message)))
        }
    }
}
