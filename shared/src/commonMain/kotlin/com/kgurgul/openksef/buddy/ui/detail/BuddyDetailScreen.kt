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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAlarm
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kgurgul.openksef.buddy.domain.BuddyInvoiceKind
import com.kgurgul.openksef.buddy.domain.BuddySection
import com.kgurgul.openksef.buddy.domain.InvoiceAssessment
import com.kgurgul.openksef.buddy.domain.StatusSource
import com.kgurgul.openksef.buddy.ui.BuddyTopBar
import com.kgurgul.openksef.buddy.ui.dueLabelText
import com.kgurgul.openksef.buddy.ui.formatAmount
import com.kgurgul.openksef.buddy.ui.formatDate
import com.kgurgul.openksef.buddy.ui.formatDateTime
import com.kgurgul.openksef.buddy.ui.rememberNotificationPermissionRequester
import com.kgurgul.openksef.buddy.ui.reminderText
import com.kgurgul.openksef.buddy.ui.resolve
import com.kgurgul.openksef.buddy.ui.sectionTitle
import com.kgurgul.openksef.buddy.ui.statusText
import com.kgurgul.openksef.common.ObserveAsEvents
import com.kgurgul.openksef.ui.components.BackNavigationIconButton
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import openksef.shared.generated.resources.Res
import openksef.shared.generated.resources.buddy_action_add_reminder
import openksef.shared.generated.resources.buddy_action_change_manual_due
import openksef.shared.generated.resources.buddy_action_check_reminder
import openksef.shared.generated.resources.buddy_action_clear_manual_due
import openksef.shared.generated.resources.buddy_action_clear_paid_mark
import openksef.shared.generated.resources.buddy_action_ignore
import openksef.shared.generated.resources.buddy_action_mark_paid
import openksef.shared.generated.resources.buddy_action_remove_reminder
import openksef.shared.generated.resources.buddy_action_set_manual_due
import openksef.shared.generated.resources.buddy_action_unignore
import openksef.shared.generated.resources.buddy_detail_auto_reminders
import openksef.shared.generated.resources.buddy_detail_auto_reminders_global_off
import openksef.shared.generated.resources.buddy_detail_auto_reminders_hint
import openksef.shared.generated.resources.buddy_detail_corrected
import openksef.shared.generated.resources.buddy_detail_custom_reminder_past
import openksef.shared.generated.resources.buddy_detail_custom_reminders
import openksef.shared.generated.resources.buddy_detail_due_description
import openksef.shared.generated.resources.buddy_detail_due_from_document
import openksef.shared.generated.resources.buddy_detail_due_none
import openksef.shared.generated.resources.buddy_detail_ignored_no_reminders
import openksef.shared.generated.resources.buddy_detail_invoice_number
import openksef.shared.generated.resources.buddy_detail_issue_date
import openksef.shared.generated.resources.buddy_detail_ksef_number
import openksef.shared.generated.resources.buddy_detail_manual_due
import openksef.shared.generated.resources.buddy_detail_manual_due_hint
import openksef.shared.generated.resources.buddy_detail_marked_paid_at
import openksef.shared.generated.resources.buddy_detail_next_reminder
import openksef.shared.generated.resources.buddy_detail_nip
import openksef.shared.generated.resources.buddy_detail_no_next_reminder
import openksef.shared.generated.resources.buddy_detail_not_found
import openksef.shared.generated.resources.buddy_detail_paid_no_reminders
import openksef.shared.generated.resources.buddy_detail_partially_paid_amount
import openksef.shared.generated.resources.buddy_detail_payment_date
import openksef.shared.generated.resources.buddy_detail_section_due
import openksef.shared.generated.resources.buddy_detail_section_reminders
import openksef.shared.generated.resources.buddy_detail_section_status
import openksef.shared.generated.resources.buddy_detail_status_source_document
import openksef.shared.generated.resources.buddy_detail_status_source_user
import openksef.shared.generated.resources.buddy_detail_title
import openksef.shared.generated.resources.buddy_dialog_cancel
import openksef.shared.generated.resources.buddy_dialog_next
import openksef.shared.generated.resources.buddy_dialog_ok
import openksef.shared.generated.resources.buddy_mark_paid_hint
import openksef.shared.generated.resources.buddy_note_hint
import openksef.shared.generated.resources.buddy_note_placeholder
import openksef.shared.generated.resources.buddy_note_save
import openksef.shared.generated.resources.buddy_note_title
import openksef.shared.generated.resources.buddy_time_picker_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun BuddyDetailScreen(viewModel: BuddyDetailViewModel, onNavigateBack: () -> Unit) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is BuddyDetailEvent.ShowMessage ->
                snackbarHostState.showSnackbar(event.message.resolve())
        }
    }

    // Odmowa zgody nie blokuje akcji: ViewModel pokaże wtedy, że powiadomienie jest wyłączone.
    val requestPermissionThenCheck = rememberNotificationPermissionRequester {
        viewModel.onCheckReminderClick()
    }

    BuddyDetailScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        actions =
            BuddyDetailActions(
                onNavigateBack = onNavigateBack,
                onMarkPaidClick = viewModel::onMarkPaidClick,
                onClearPaidMarkClick = viewModel::onClearPaidMarkClick,
                onAddCustomReminder = viewModel::onAddCustomReminder,
                onRemoveCustomReminderClick = viewModel::onRemoveCustomReminderClick,
                onAutoRemindersChange = viewModel::onAutoRemindersChange,
                onCheckReminderClick = requestPermissionThenCheck,
                onManualDueDateSelected = viewModel::onManualDueDateSelected,
                onManualDueDateClearClick = viewModel::onManualDueDateClearClick,
                onIgnoreClick = viewModel::onIgnoreClick,
                onUnignoreClick = viewModel::onUnignoreClick,
                onNoteChange = viewModel::onNoteChange,
                onNoteSave = viewModel::onNoteSave,
            ),
    )
}

/** Akcje ekranu szczegółów zebrane w jedną klasę. */
data class BuddyDetailActions(
    val onNavigateBack: () -> Unit = {},
    val onMarkPaidClick: () -> Unit = {},
    val onClearPaidMarkClick: () -> Unit = {},
    val onAddCustomReminder: (LocalDate, LocalTime) -> Unit = { _, _ -> },
    val onRemoveCustomReminderClick: (LocalDateTime) -> Unit = {},
    val onAutoRemindersChange: (Boolean) -> Unit = {},
    val onCheckReminderClick: () -> Unit = {},
    val onManualDueDateSelected: (LocalDate) -> Unit = {},
    val onManualDueDateClearClick: () -> Unit = {},
    val onIgnoreClick: () -> Unit = {},
    val onUnignoreClick: () -> Unit = {},
    val onNoteChange: (String) -> Unit = {},
    val onNoteSave: () -> Unit = {},
)

@Composable
fun BuddyDetailScreen(
    uiState: BuddyDetailUiState,
    snackbarHostState: SnackbarHostState,
    actions: BuddyDetailActions,
) {
    // Dodawanie przypomnienia w dwóch krokach: najpierw dzień, potem godzina.
    var showDatePicker by remember { mutableStateOf(false) }
    var pendingDate by remember { mutableStateOf<LocalDate?>(null) }
    var showManualDuePicker by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            BuddyTopBar(
                title = stringResource(Res.string.buddy_detail_title),
                navigationIcon = { BackNavigationIconButton(onClick = actions.onNavigateBack) },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val assessment = uiState.assessment
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                uiState.isNotFound -> Text(stringResource(Res.string.buddy_detail_not_found))
                assessment != null -> {
                    DocumentCard(assessment)
                    DueCard(
                        assessment = assessment,
                        actions = actions,
                        onPickManualDue = { showManualDuePicker = true },
                    )
                    StatusCard(assessment, uiState.markedPaidAt)
                    PaidActions(assessment, actions)
                    NoteCard(uiState = uiState, actions = actions)
                    RemindersCard(
                        uiState = uiState,
                        assessment = assessment,
                        actions = actions,
                        onAddClick = { showDatePicker = true },
                    )
                    if (uiState.hasDebugActions) {
                        OutlinedButton(
                            onClick = actions.onCheckReminderClick,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(Res.string.buddy_action_check_reminder))
                        }
                    }
                }
            }
        }
    }

    val assessment = uiState.assessment
    if (showDatePicker && assessment != null) {
        ReminderDatePicker(
            initial = uiState.nextReminder?.at?.date ?: assessment.documentDueDate,
            onDismiss = { showDatePicker = false },
            onDateSelected = { date ->
                showDatePicker = false
                pendingDate = date
            },
        )
    }
    if (showManualDuePicker && assessment != null) {
        ReminderDatePicker(
            initial = assessment.decision.manualDueDate,
            confirmLabel = Res.string.buddy_dialog_ok,
            onDismiss = { showManualDuePicker = false },
            onDateSelected = { date ->
                showManualDuePicker = false
                actions.onManualDueDateSelected(date)
            },
        )
    }
    pendingDate?.let { date ->
        ReminderTimePicker(
            initial = uiState.defaultReminderTime,
            onDismiss = { pendingDate = null },
            onTimeSelected = { time ->
                pendingDate = null
                actions.onAddCustomReminder(date, time)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderDatePicker(
    initial: LocalDate?,
    confirmLabel: StringResource = Res.string.buddy_dialog_next,
    onDismiss: () -> Unit,
    onDateSelected: (LocalDate) -> Unit,
) {
    val state =
        rememberDatePickerState(
            initialSelectedDateMillis = initial?.atStartOfDayIn(TimeZone.UTC)?.toEpochMilliseconds()
        )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    // DatePicker podaje północ UTC wybranego dnia.
                    state.selectedDateMillis?.let { millis ->
                        onDateSelected(
                            Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.UTC).date
                        )
                    } ?: onDismiss()
                }
            ) {
                Text(stringResource(confirmLabel))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.buddy_dialog_cancel)) }
        },
    ) {
        DatePicker(state = state)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReminderTimePicker(
    initial: LocalTime,
    onDismiss: () -> Unit,
    onTimeSelected: (LocalTime) -> Unit,
) {
    val state =
        rememberTimePickerState(
            initialHour = initial.hour,
            initialMinute = initial.minute,
            is24Hour = true,
        )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.buddy_time_picker_title)) },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = { onTimeSelected(LocalTime(state.hour, state.minute)) }) {
                Text(stringResource(Res.string.buddy_dialog_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.buddy_dialog_cancel)) }
        },
    )
}

@Composable
private fun DocumentCard(assessment: InvoiceAssessment) {
    val invoice = assessment.invoice
    InfoCard {
        Text(invoice.sellerName, style = MaterialTheme.typography.titleMedium)
        Text(
            text = formatAmount(invoice.grossAmount, invoice.currency),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
        )
        LabeledValue(Res.string.buddy_detail_nip, invoice.sellerNip)
        LabeledValue(Res.string.buddy_detail_invoice_number, invoice.invoiceNumber)
        LabeledValue(Res.string.buddy_detail_ksef_number, invoice.ksefNumber)
        LabeledValue(Res.string.buddy_detail_issue_date, formatDate(invoice.issueDate))
        invoice.correctedKsefNumber
            ?.takeIf { invoice.kind == BuddyInvoiceKind.CORRECTION }
            ?.let { LabeledValue(Res.string.buddy_detail_corrected, it) }
    }
}

@Composable
private fun DueCard(
    assessment: InvoiceAssessment,
    actions: BuddyDetailActions,
    onPickManualDue: () -> Unit,
) {
    val payment = assessment.invoice.payment
    InfoCard {
        Text(
            stringResource(Res.string.buddy_detail_section_due),
            style = MaterialTheme.typography.titleSmall,
        )
        if (payment.dueDates.isEmpty() && payment.dueDescriptions.isEmpty()) {
            Text(stringResource(Res.string.buddy_detail_due_none))
        }
        payment.dueDates.forEach { date ->
            val label =
                assessment.dueLabel
                    ?.takeIf { date == assessment.documentDueDate }
                    ?.let { " · ${dueLabelText(it)}" }
                    .orEmpty()
            Text(
                stringResource(Res.string.buddy_detail_due_from_document, formatDate(date)) + label
            )
        }
        payment.dueDescriptions.forEach {
            Text(stringResource(Res.string.buddy_detail_due_description, it))
        }
        payment.paymentDate?.let {
            Text(stringResource(Res.string.buddy_detail_payment_date, formatDate(it)))
        }
        payment.partiallyPaidAmount?.let {
            Text(
                stringResource(
                    Res.string.buddy_detail_partially_paid_amount,
                    formatAmount(it, assessment.invoice.currency),
                )
            )
        }
        if (assessment.section == BuddySection.TO_CHECK && assessment.documentDueDate == null) {
            ManualDueDate(assessment, actions, onPickManualDue)
        }
    }
}

/**
 * Termin wybrany ręcznie dla dokumentu bez jednoznacznego terminu. Uruchamia przypomnienia „Sprawdź
 * dokument”, ale nie udaje terminu z faktury.
 */
@Composable
private fun ManualDueDate(
    assessment: InvoiceAssessment,
    actions: BuddyDetailActions,
    onPickManualDue: () -> Unit,
) {
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
    val manual = assessment.decision.manualDueDate
    if (manual != null) {
        Text(
            stringResource(Res.string.buddy_detail_manual_due, formatDate(manual)),
            fontWeight = FontWeight.SemiBold,
        )
    }
    Text(
        text = stringResource(Res.string.buddy_detail_manual_due_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onPickManualDue) {
            Text(
                stringResource(
                    if (manual == null) Res.string.buddy_action_set_manual_due
                    else Res.string.buddy_action_change_manual_due
                )
            )
        }
        if (manual != null) {
            TextButton(onClick = actions.onManualDueDateClearClick) {
                Text(stringResource(Res.string.buddy_action_clear_manual_due))
            }
        }
    }
}

@Composable
private fun StatusCard(assessment: InvoiceAssessment, markedPaidAt: LocalDateTime?) {
    InfoCard {
        Text(
            stringResource(Res.string.buddy_detail_section_status),
            style = MaterialTheme.typography.titleSmall,
        )
        Text(sectionTitle(assessment.section), fontWeight = FontWeight.SemiBold)
        Text(statusText(assessment))
        markedPaidAt?.let {
            Text(stringResource(Res.string.buddy_detail_marked_paid_at, formatDateTime(it)))
        }
        Text(
            text =
                stringResource(
                    if (assessment.statusSource == StatusSource.MARKED_BY_USER) {
                        Res.string.buddy_detail_status_source_user
                    } else {
                        Res.string.buddy_detail_status_source_document
                    }
                ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PaidActions(assessment: InvoiceAssessment, actions: BuddyDetailActions) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (assessment.decision.isMarkedPaid) {
            OutlinedButton(
                onClick = actions.onClearPaidMarkClick,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(Res.string.buddy_action_clear_paid_mark))
            }
        } else if (assessment.section != BuddySection.PAID) {
            Button(onClick = actions.onMarkPaidClick, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.buddy_action_mark_paid))
            }
        }
        if (assessment.decision.isIgnored) {
            OutlinedButton(onClick = actions.onUnignoreClick, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.buddy_action_unignore))
            }
        } else if (assessment.section != BuddySection.PAID) {
            TextButton(onClick = actions.onIgnoreClick, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.buddy_action_ignore))
            }
        }
        Text(
            text = stringResource(Res.string.buddy_mark_paid_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RemindersCard(
    uiState: BuddyDetailUiState,
    assessment: InvoiceAssessment,
    actions: BuddyDetailActions,
    onAddClick: () -> Unit,
) {
    InfoCard {
        Text(
            stringResource(Res.string.buddy_detail_section_reminders),
            style = MaterialTheme.typography.titleSmall,
        )
        if (assessment.section == BuddySection.PAID) {
            Text(stringResource(Res.string.buddy_detail_paid_no_reminders))
            return@InfoCard
        }
        if (assessment.section == BuddySection.IGNORED) {
            Text(stringResource(Res.string.buddy_detail_ignored_no_reminders))
            return@InfoCard
        }
        val next = uiState.nextReminder
        Text(
            text =
                if (next != null) {
                    stringResource(Res.string.buddy_detail_next_reminder, reminderText(next))
                } else {
                    stringResource(Res.string.buddy_detail_no_next_reminder)
                },
            fontWeight = FontWeight.SemiBold,
        )
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.buddy_detail_auto_reminders))
                Text(
                    text =
                        stringResource(
                            if (uiState.globalRemindersEnabled) {
                                Res.string.buddy_detail_auto_reminders_hint
                            } else {
                                Res.string.buddy_detail_auto_reminders_global_off
                            }
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = uiState.autoRemindersEnabled && uiState.globalRemindersEnabled,
                onCheckedChange = actions.onAutoRemindersChange,
                enabled = uiState.globalRemindersEnabled,
            )
        }
        if (uiState.customReminders.isNotEmpty()) {
            Text(
                stringResource(Res.string.buddy_detail_custom_reminders),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = 8.dp),
            )
            uiState.customReminders.forEach { reminder ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val text = formatDateTime(reminder.at)
                    Text(
                        text =
                            if (reminder.isPast) {
                                stringResource(Res.string.buddy_detail_custom_reminder_past, text)
                            } else {
                                text
                            },
                        color =
                            if (reminder.isPast) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { actions.onRemoveCustomReminderClick(reminder.at) }) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription =
                                stringResource(Res.string.buddy_action_remove_reminder),
                        )
                    }
                }
            }
        }
        OutlinedButton(
            onClick = onAddClick,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        ) {
            Icon(Icons.Filled.AddAlarm, contentDescription = null)
            Text(
                stringResource(Res.string.buddy_action_add_reminder),
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

@Composable
private fun InfoCard(content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun LabeledValue(label: StringResource, value: String) {
    Column {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Notatka do faktury: zapisana tylko na telefonie, zaszyfrowana, nie trafia do KSeF. */
@Composable
private fun NoteCard(uiState: BuddyDetailUiState, actions: BuddyDetailActions) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                stringResource(Res.string.buddy_note_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            OutlinedTextField(
                value = uiState.note,
                onValueChange = actions.onNoteChange,
                placeholder = { Text(stringResource(Res.string.buddy_note_placeholder)) },
                supportingText = { Text(stringResource(Res.string.buddy_note_hint)) },
                minLines = 2,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth().testTag("buddy-note"),
            )
            if (uiState.isNoteDirty) {
                Button(onClick = actions.onNoteSave, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(Res.string.buddy_note_save))
                }
            }
        }
    }
}
