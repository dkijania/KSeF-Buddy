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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kgurgul.openksef.buddy.domain.BuddyInvoiceKind
import com.kgurgul.openksef.buddy.domain.BuddySection
import com.kgurgul.openksef.buddy.domain.InvoiceAssessment
import com.kgurgul.openksef.buddy.domain.StatusSource
import com.kgurgul.openksef.buddy.ui.dueLabelText
import com.kgurgul.openksef.buddy.ui.formatAmount
import com.kgurgul.openksef.buddy.ui.formatDate
import com.kgurgul.openksef.buddy.ui.rememberNotificationPermissionRequester
import com.kgurgul.openksef.buddy.ui.resolve
import com.kgurgul.openksef.buddy.ui.sectionTitle
import com.kgurgul.openksef.buddy.ui.statusText
import com.kgurgul.openksef.common.ObserveAsEvents
import com.kgurgul.openksef.ui.components.BackNavigationIconButton
import com.kgurgul.openksef.ui.components.PrimaryTopAppBar
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import openksef.shared.generated.resources.Res
import openksef.shared.generated.resources.buddy_action_check_reminder
import openksef.shared.generated.resources.buddy_action_clear_paid_mark
import openksef.shared.generated.resources.buddy_action_clear_reminder
import openksef.shared.generated.resources.buddy_action_mark_paid
import openksef.shared.generated.resources.buddy_action_set_reminder
import openksef.shared.generated.resources.buddy_detail_corrected
import openksef.shared.generated.resources.buddy_detail_due_description
import openksef.shared.generated.resources.buddy_detail_due_from_document
import openksef.shared.generated.resources.buddy_detail_due_none
import openksef.shared.generated.resources.buddy_detail_invoice_number
import openksef.shared.generated.resources.buddy_detail_issue_date
import openksef.shared.generated.resources.buddy_detail_ksef_number
import openksef.shared.generated.resources.buddy_detail_marked_paid_at
import openksef.shared.generated.resources.buddy_detail_nip
import openksef.shared.generated.resources.buddy_detail_not_found
import openksef.shared.generated.resources.buddy_detail_payment_date
import openksef.shared.generated.resources.buddy_detail_reminder_auto
import openksef.shared.generated.resources.buddy_detail_reminder_manual
import openksef.shared.generated.resources.buddy_detail_reminder_none
import openksef.shared.generated.resources.buddy_detail_section_due
import openksef.shared.generated.resources.buddy_detail_section_status
import openksef.shared.generated.resources.buddy_detail_status_source_document
import openksef.shared.generated.resources.buddy_detail_status_source_user
import openksef.shared.generated.resources.buddy_detail_title
import openksef.shared.generated.resources.buddy_dialog_cancel
import openksef.shared.generated.resources.buddy_dialog_ok
import openksef.shared.generated.resources.buddy_mark_paid_hint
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
        onNavigateBack = onNavigateBack,
        onMarkPaidClick = viewModel::onMarkPaidClick,
        onClearPaidMarkClick = viewModel::onClearPaidMarkClick,
        onReminderDateSelected = viewModel::onReminderDateSelected,
        onClearReminderDateClick = viewModel::onClearReminderDateClick,
        onCheckReminderClick = requestPermissionThenCheck,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuddyDetailScreen(
    uiState: BuddyDetailUiState,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    onMarkPaidClick: () -> Unit,
    onClearPaidMarkClick: () -> Unit,
    onReminderDateSelected: (LocalDate) -> Unit,
    onClearReminderDateClick: () -> Unit,
    onCheckReminderClick: () -> Unit,
) {
    var showDatePicker by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            PrimaryTopAppBar(
                title = stringResource(Res.string.buddy_detail_title),
                navigationIcon = { BackNavigationIconButton(onClick = onNavigateBack) },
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
                    DueCard(assessment)
                    StatusCard(assessment, uiState.markedPaidAt)
                    Actions(
                        assessment = assessment,
                        hasDebugActions = uiState.hasDebugActions,
                        onMarkPaidClick = onMarkPaidClick,
                        onClearPaidMarkClick = onClearPaidMarkClick,
                        onSetReminderClick = { showDatePicker = true },
                        onClearReminderDateClick = onClearReminderDateClick,
                        onCheckReminderClick = onCheckReminderClick,
                    )
                }
            }
        }
    }

    val assessment = uiState.assessment
    if (showDatePicker && assessment != null) {
        val initial = assessment.reminderDate ?: assessment.documentDueDate
        val state =
            rememberDatePickerState(
                initialSelectedDateMillis =
                    initial?.atStartOfDayIn(TimeZone.UTC)?.toEpochMilliseconds()
            )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { millis ->
                            // DatePicker podaje północ UTC wybranego dnia.
                            onReminderDateSelected(
                                Instant.fromEpochMilliseconds(millis)
                                    .toLocalDateTime(TimeZone.UTC)
                                    .date
                            )
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(stringResource(Res.string.buddy_dialog_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(Res.string.buddy_dialog_cancel))
                }
            },
        ) {
            DatePicker(state = state)
        }
    }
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
private fun DueCard(assessment: InvoiceAssessment) {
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
        HorizontalDivider()
        val manual = assessment.decision.reminderDate
        Text(
            text =
                when {
                    manual != null ->
                        stringResource(Res.string.buddy_detail_reminder_manual, formatDate(manual))
                    assessment.reminderDate != null ->
                        stringResource(Res.string.buddy_detail_reminder_auto)
                    else -> stringResource(Res.string.buddy_detail_reminder_none)
                },
            style = MaterialTheme.typography.bodySmall,
        )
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
            val time = "${formatDate(it.date)} ${it.hour.pad()}:${it.minute.pad()}"
            Text(stringResource(Res.string.buddy_detail_marked_paid_at, time))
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
private fun Actions(
    assessment: InvoiceAssessment,
    hasDebugActions: Boolean,
    onMarkPaidClick: () -> Unit,
    onClearPaidMarkClick: () -> Unit,
    onSetReminderClick: () -> Unit,
    onClearReminderDateClick: () -> Unit,
    onCheckReminderClick: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (assessment.decision.isMarkedPaid) {
            OutlinedButton(onClick = onClearPaidMarkClick, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.buddy_action_clear_paid_mark))
            }
        } else if (assessment.section != BuddySection.PAID) {
            Button(onClick = onMarkPaidClick, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.buddy_action_mark_paid))
            }
        }
        Text(
            text = stringResource(Res.string.buddy_mark_paid_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (assessment.section != BuddySection.PAID) {
            OutlinedButton(onClick = onSetReminderClick, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.buddy_action_set_reminder))
            }
        }
        if (assessment.decision.reminderDate != null) {
            TextButton(onClick = onClearReminderDateClick, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.buddy_action_clear_reminder))
            }
        }
        if (hasDebugActions) {
            OutlinedButton(onClick = onCheckReminderClick, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.buddy_action_check_reminder))
            }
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
private fun LabeledValue(label: org.jetbrains.compose.resources.StringResource, value: String) {
    Column {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun Int.pad(): String = toString().padStart(2, '0')
