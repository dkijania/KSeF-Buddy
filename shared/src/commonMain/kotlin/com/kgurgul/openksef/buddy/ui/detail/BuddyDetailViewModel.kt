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
import com.kgurgul.openksef.buddy.data.BuddyStorageUnavailableException
import com.kgurgul.openksef.buddy.domain.BuddyCalendar
import com.kgurgul.openksef.buddy.domain.BuddyReminder
import com.kgurgul.openksef.buddy.domain.CheckInvoiceReminderInteractor
import com.kgurgul.openksef.buddy.domain.InvoiceAssessment
import com.kgurgul.openksef.buddy.domain.InvoiceNote
import com.kgurgul.openksef.buddy.domain.ObserveBuddyInvoicesInteractor
import com.kgurgul.openksef.buddy.domain.ReminderCheckResult
import com.kgurgul.openksef.buddy.domain.ReminderPlanner
import com.kgurgul.openksef.buddy.domain.ReminderSettings
import com.kgurgul.openksef.buddy.domain.ReminderSettingsStore
import com.kgurgul.openksef.buddy.domain.UpdateInvoiceDecisionInteractor
import com.kgurgul.openksef.buddy.domain.UpdateInvoiceDecisionInteractor.Params
import com.kgurgul.openksef.buddy.domain.emptyWhenStorageUnavailable
import com.kgurgul.openksef.common.UiText
import com.kgurgul.openksef.domain.observe
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.toLocalDateTime
import openksef.shared.generated.resources.Res
import openksef.shared.generated.resources.buddy_auto_reminders_off
import openksef.shared.generated.resources.buddy_auto_reminders_on
import openksef.shared.generated.resources.buddy_ignored
import openksef.shared.generated.resources.buddy_manual_due_cleared
import openksef.shared.generated.resources.buddy_manual_due_set
import openksef.shared.generated.resources.buddy_marked_paid
import openksef.shared.generated.resources.buddy_note_saved
import openksef.shared.generated.resources.buddy_paid_mark_cleared
import openksef.shared.generated.resources.buddy_reminder_added
import openksef.shared.generated.resources.buddy_reminder_blocked
import openksef.shared.generated.resources.buddy_reminder_in_past
import openksef.shared.generated.resources.buddy_reminder_not_due
import openksef.shared.generated.resources.buddy_reminder_removed
import openksef.shared.generated.resources.buddy_reminder_shown
import openksef.shared.generated.resources.buddy_storage_unavailable_short
import openksef.shared.generated.resources.buddy_unignored
import org.jetbrains.compose.resources.StringResource

/** Własne przypomnienie faktury; [isPast] dla już minionych. */
data class CustomReminderUi(val at: LocalDateTime, val isPast: Boolean)

/**
 * @property assessment ocena faktury; null, gdy dane jeszcze się ładują albo faktury nie ma
 * @property markedPaidAt czas oznaczenia zapłaty w strefie Europe/Warsaw
 * @property nextReminder najbliższe przypomnienie (automatyczne albo własne)
 * @property autoRemindersEnabled automatyczne przypomnienia włączone dla tej faktury
 * @property globalRemindersEnabled automatyczne przypomnienia włączone w ustawieniach
 * @property defaultReminderTime godzina z ustawień, podpowiadana przy dodawaniu przypomnienia
 * @property note tekst w polu notatki (zapisany albo właśnie edytowany)
 * @property isNoteDirty notatka zmieniona, ale jeszcze nie zapisana
 */
data class BuddyDetailUiState(
    val isLoading: Boolean = true,
    val assessment: InvoiceAssessment? = null,
    val markedPaidAt: LocalDateTime? = null,
    val hasDebugActions: Boolean = false,
    val nextReminder: BuddyReminder? = null,
    val autoRemindersEnabled: Boolean = true,
    val globalRemindersEnabled: Boolean = true,
    val customReminders: List<CustomReminderUi> = emptyList(),
    val defaultReminderTime: LocalTime = ReminderSettings.DEFAULT_TIME,
    val note: String = "",
    val isNoteDirty: Boolean = false,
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
    settingsStore: ReminderSettingsStore,
    private val planner: ReminderPlanner,
    private val calendar: BuddyCalendar,
    debugActions: BuddyDebugActions?,
) : ViewModel() {

    private val hasDebugActions = debugActions != null

    /** Edytowana notatka; null, gdy pole pokazuje zapisany tekst. */
    private val noteDraft = MutableStateFlow<String?>(null)

    val uiState: StateFlow<BuddyDetailUiState> =
        combine(
                observeBuddyInvoicesInteractor.observe().emptyWhenStorageUnavailable(),
                settingsStore.settings,
                noteDraft,
            ) { assessments, settings, draft ->
                val assessment = assessments.firstOrNull { it.localId == localId }
                val now = calendar.nowLocal()
                BuddyDetailUiState(
                    isLoading = false,
                    assessment = assessment,
                    markedPaidAt =
                        assessment?.decision?.markedPaidAt?.toLocalDateTime(calendar.timeZone),
                    hasDebugActions = hasDebugActions,
                    nextReminder = assessment?.let { planner.nextFor(it, settings, now) },
                    autoRemindersEnabled = assessment?.decision?.autoRemindersOff != true,
                    globalRemindersEnabled = settings.enabled,
                    customReminders =
                        assessment?.decision?.customReminders.orEmpty().map {
                            CustomReminderUi(at = it, isPast = it < now)
                        },
                    defaultReminderTime = settings.time,
                    note = draft ?: assessment?.decision?.note.orEmpty(),
                    isNoteDirty =
                        draft != null && draft.trim() != assessment?.decision?.note.orEmpty(),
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

    /** Dodaje własne przypomnienie; termin z dokumentu zostaje bez zmian. */
    fun onAddCustomReminder(date: LocalDate, time: LocalTime) {
        val at = date.atTime(time)
        if (at <= calendar.nowLocal()) {
            viewModelScope.launch {
                eventChannel.send(
                    BuddyDetailEvent.ShowMessage(UiText.Resource(Res.string.buddy_reminder_in_past))
                )
            }
            return
        }
        update(Params.AddCustomReminder(localId, at), Res.string.buddy_reminder_added)
    }

    fun onRemoveCustomReminderClick(at: LocalDateTime) {
        update(Params.RemoveCustomReminder(localId, at), Res.string.buddy_reminder_removed)
    }

    /** Włącza albo wyłącza automatyczne przypomnienia tylko dla tej faktury. */
    /**
     * Ręczny termin dla dokumentu bez jednoznacznego terminu. Steruje tylko przypomnieniami
     * „Sprawdź dokument”; status i termin z dokumentu się nie zmieniają.
     */
    fun onManualDueDateSelected(date: LocalDate) {
        update(Params.SetManualDueDate(localId, date), Res.string.buddy_manual_due_set)
    }

    fun onManualDueDateClearClick() {
        update(Params.SetManualDueDate(localId, null), Res.string.buddy_manual_due_cleared)
    }

    /** Ignoruje fakturę: bez przypomnień, sekcja „Zignorowane”. */
    fun onNoteChange(raw: String) {
        noteDraft.value = InvoiceNote.clean(raw)
    }

    fun onNoteSave() {
        val draft = noteDraft.value ?: return
        viewModelScope.launch {
            val message =
                try {
                    updateInvoiceDecisionInteractor(Params.SetNote(localId, draft))
                    noteDraft.value = null
                    Res.string.buddy_note_saved
                } catch (_: BuddyStorageUnavailableException) {
                    Res.string.buddy_storage_unavailable_short
                }
            eventChannel.send(BuddyDetailEvent.ShowMessage(UiText.Resource(message)))
        }
    }

    fun onIgnoreClick() {
        update(Params.Ignore(localId), Res.string.buddy_ignored)
    }

    fun onUnignoreClick() {
        update(Params.Unignore(localId), Res.string.buddy_unignored)
    }

    fun onAutoRemindersChange(enabled: Boolean) {
        update(
            Params.SetAutoReminders(localId, enabled),
            if (enabled) Res.string.buddy_auto_reminders_on
            else Res.string.buddy_auto_reminders_off,
        )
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
        message: StringResource,
    ) {
        viewModelScope.launch {
            val result =
                try {
                    updateInvoiceDecisionInteractor(params)
                    message
                } catch (_: BuddyStorageUnavailableException) {
                    Res.string.buddy_storage_unavailable_short
                }
            eventChannel.send(BuddyDetailEvent.ShowMessage(UiText.Resource(result)))
        }
    }
}
