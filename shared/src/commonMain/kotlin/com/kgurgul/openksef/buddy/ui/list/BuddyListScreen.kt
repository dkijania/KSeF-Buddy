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

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kgurgul.openksef.buddy.domain.BuddyCalendar
import com.kgurgul.openksef.buddy.domain.BuddySection
import com.kgurgul.openksef.buddy.domain.CalendarRange
import com.kgurgul.openksef.buddy.domain.InvoiceAssessment
import com.kgurgul.openksef.buddy.ui.DeleteDataDialog
import com.kgurgul.openksef.buddy.ui.StorageUnavailableCard
import com.kgurgul.openksef.buddy.ui.dueLabelText
import com.kgurgul.openksef.buddy.ui.formatAmount
import com.kgurgul.openksef.buddy.ui.formatDate
import com.kgurgul.openksef.buddy.ui.formatDateTime
import com.kgurgul.openksef.buddy.ui.rememberNotificationPermissionRequester
import com.kgurgul.openksef.buddy.ui.rememberOpenNotificationSettings
import com.kgurgul.openksef.buddy.ui.resolve
import com.kgurgul.openksef.buddy.ui.sectionColor
import com.kgurgul.openksef.buddy.ui.sectionTitle
import com.kgurgul.openksef.buddy.ui.statusText
import com.kgurgul.openksef.common.ObserveAsEvents
import com.kgurgul.openksef.ui.components.PrimaryTopAppBar
import kotlin.time.Instant
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime
import openksef.shared.generated.resources.Res
import openksef.shared.generated.resources.buddy_action_delete_data
import openksef.shared.generated.resources.buddy_action_enable_notifications
import openksef.shared.generated.resources.buddy_action_reminder_settings
import openksef.shared.generated.resources.buddy_action_repeat_import
import openksef.shared.generated.resources.buddy_action_simulate_invoice
import openksef.shared.generated.resources.buddy_action_undo
import openksef.shared.generated.resources.buddy_data_stale
import openksef.shared.generated.resources.buddy_last_refresh
import openksef.shared.generated.resources.buddy_last_refresh_never
import openksef.shared.generated.resources.buddy_notifications_off_body
import openksef.shared.generated.resources.buddy_notifications_off_title
import openksef.shared.generated.resources.buddy_row_due
import openksef.shared.generated.resources.buddy_row_no_due
import openksef.shared.generated.resources.buddy_row_reminder
import openksef.shared.generated.resources.buddy_sample_data_banner
import openksef.shared.generated.resources.buddy_sample_data_hint
import openksef.shared.generated.resources.buddy_scope_hint
import openksef.shared.generated.resources.buddy_section_empty
import openksef.shared.generated.resources.buddy_section_ignored_hide
import openksef.shared.generated.resources.buddy_section_ignored_show
import openksef.shared.generated.resources.buddy_section_with_count
import openksef.shared.generated.resources.buddy_swipe_hint
import openksef.shared.generated.resources.buddy_swipe_ignore_label
import openksef.shared.generated.resources.buddy_swipe_paid_label
import openksef.shared.generated.resources.buddy_title
import openksef.shared.generated.resources.buddy_view_calendar
import openksef.shared.generated.resources.buddy_view_list
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

@Composable
fun BuddyListScreen(
    viewModel: BuddyListViewModel,
    onInvoiceClick: (localId: String) -> Unit,
    onReminderSettingsClick: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is BuddyListEvent.ShowMessage -> {
                snackbarHostState.showSnackbar(event.message.resolve())
            }
            is BuddyListEvent.ShowUndo -> {
                snackbarHostState.currentSnackbarData?.dismiss()
                val result =
                    snackbarHostState.showSnackbar(
                        message = event.message.resolve(),
                        actionLabel = getString(Res.string.buddy_action_undo),
                        duration = SnackbarDuration.Long,
                    )
                if (result == SnackbarResult.ActionPerformed) viewModel.onUndoClick(event.undo)
            }
        }
    }

    LifecycleResumeEffect(Unit) {
        viewModel.onNotificationStatusCheck()
        onPauseOrDispose {}
    }
    val openNotificationSettings = rememberOpenNotificationSettings()
    val requestNotifications = rememberNotificationPermissionRequester { granted ->
        if (granted) viewModel.onNotificationStatusCheck() else openNotificationSettings()
    }

    BuddyListScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        actions =
            BuddyListActions(
                onInvoiceClick = onInvoiceClick,
                onReminderSettingsClick = onReminderSettingsClick,
                onRepeatImportClick = viewModel::onRepeatImportClick,
                onSimulateNewInvoiceClick = viewModel::onSimulateNewInvoiceClick,
                onViewModeChange = viewModel::onViewModeChange,
                onCalendarRangeChange = viewModel::onCalendarRangeChange,
                onPreviousPeriodClick = viewModel::onPreviousPeriodClick,
                onNextPeriodClick = viewModel::onNextPeriodClick,
                onTodayClick = viewModel::onTodayClick,
                onDayClick = viewModel::onDayClick,
                onRetryStorageClick = viewModel::onRetryStorageClick,
                onDeleteDataClick = viewModel::onDeleteDataClick,
                onDeleteDataConfirm = viewModel::onDeleteDataConfirm,
                onDeleteDataDismiss = viewModel::onDeleteDataDismiss,
                onEnableNotificationsClick = requestNotifications,
                onSwipeMarkPaid = viewModel::onSwipeMarkPaid,
                onSwipeIgnore = viewModel::onSwipeIgnore,
                onIgnoredSectionToggle = viewModel::onIgnoredSectionToggle,
            ),
    )
}

/** Akcje ekranu listy zebrane w jedną klasę, żeby bezstanowy ekran miał krótką sygnaturę. */
data class BuddyListActions(
    val onInvoiceClick: (localId: String) -> Unit = {},
    val onReminderSettingsClick: () -> Unit = {},
    val onRepeatImportClick: () -> Unit = {},
    val onSimulateNewInvoiceClick: () -> Unit = {},
    val onViewModeChange: (BuddyViewMode) -> Unit = {},
    val onCalendarRangeChange: (CalendarRange) -> Unit = {},
    val onPreviousPeriodClick: () -> Unit = {},
    val onNextPeriodClick: () -> Unit = {},
    val onTodayClick: () -> Unit = {},
    val onDayClick: (LocalDate) -> Unit = {},
    val onRetryStorageClick: () -> Unit = {},
    val onDeleteDataClick: () -> Unit = {},
    val onDeleteDataConfirm: () -> Unit = {},
    val onDeleteDataDismiss: () -> Unit = {},
    val onEnableNotificationsClick: () -> Unit = {},
    val onSwipeMarkPaid: (localId: String) -> Unit = {},
    val onSwipeIgnore: (localId: String) -> Unit = {},
    val onIgnoredSectionToggle: () -> Unit = {},
)

@Composable
fun BuddyListScreen(
    uiState: BuddyListUiState,
    snackbarHostState: SnackbarHostState,
    actions: BuddyListActions,
) {
    Scaffold(
        topBar = {
            PrimaryTopAppBar(
                title = stringResource(Res.string.buddy_title),
                actions = {
                    IconButton(onClick = actions.onReminderSettingsClick) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription =
                                stringResource(Res.string.buddy_action_reminder_settings),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (uiState.isSampleData) {
                item(key = "sample") { SampleDataBanner() }
            }
            if (uiState.hasDebugActions) {
                item(key = "debug") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = actions.onSimulateNewInvoiceClick,
                            enabled = !uiState.isImporting,
                        ) {
                            Text(stringResource(Res.string.buddy_action_simulate_invoice))
                        }
                        OutlinedButton(
                            onClick = actions.onRepeatImportClick,
                            enabled = !uiState.isImporting,
                        ) {
                            Text(stringResource(Res.string.buddy_action_repeat_import))
                        }
                    }
                }
            }
            if (!uiState.notificationsAllowed) {
                item(key = "notifications-off") {
                    NotificationsOffCard(onEnableClick = actions.onEnableNotificationsClick)
                }
            }
            item(key = "refresh-state") {
                RefreshState(lastRefreshAt = uiState.lastRefreshAt, isStale = uiState.isDataStale)
            }
            item(key = "view-mode") {
                ViewModeSwitch(selected = uiState.viewMode, onChange = actions.onViewModeChange)
            }
            if (uiState.isImporting || uiState.isLoading) {
                item(key = "progress") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            }
            val calendar = uiState.calendar
            if (uiState.storageUnavailable) {
                item(key = "storage-unavailable") {
                    StorageUnavailableCard(
                        onRetryClick = actions.onRetryStorageClick,
                        onDeleteClick = actions.onDeleteDataClick,
                    )
                }
            } else if (uiState.viewMode == BuddyViewMode.CALENDAR && calendar != null) {
                calendarItems(calendar = calendar, actions = actions)
            } else {
                sectionItems(uiState.sections, uiState.ignoredExpanded, actions)
            }
            item(key = "scope") {
                Text(
                    text =
                        stringResource(Res.string.buddy_swipe_hint) +
                            "\n\n" +
                            stringResource(Res.string.buddy_scope_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 16.dp),
                )
            }
            if (!uiState.storageUnavailable) {
                item(key = "delete-data") {
                    TextButton(onClick = actions.onDeleteDataClick) {
                        Text(
                            text = stringResource(Res.string.buddy_action_delete_data),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
    if (uiState.showDeleteConfirmation) {
        DeleteDataDialog(
            onConfirm = actions.onDeleteDataConfirm,
            onDismiss = actions.onDeleteDataDismiss,
        )
    }
}

private fun LazyListScope.sectionItems(
    sections: List<BuddySectionUi>,
    ignoredExpanded: Boolean,
    actions: BuddyListActions,
) {
    sections.forEach { section ->
        val isIgnored = section.section == BuddySection.IGNORED
        // Pusta sekcja „Zignorowane” nie zajmuje miejsca; pełna jest domyślnie zwinięta.
        if (isIgnored && section.items.isEmpty()) return@forEach
        item(key = "header-${section.section}") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier.fillMaxWidth()
                        .padding(top = 12.dp)
                        .then(
                            if (isIgnored)
                                Modifier.clickable(onClick = actions.onIgnoredSectionToggle)
                            else Modifier
                        ),
            ) {
                Text(
                    text =
                        stringResource(
                            Res.string.buddy_section_with_count,
                            sectionTitle(section.section),
                            section.count,
                        ),
                    style = MaterialTheme.typography.titleMedium,
                    color = sectionColor(section.section),
                    modifier = Modifier.weight(1f),
                )
                if (isIgnored) {
                    Text(
                        text =
                            stringResource(
                                if (ignoredExpanded) Res.string.buddy_section_ignored_hide
                                else Res.string.buddy_section_ignored_show
                            ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        if (isIgnored && !ignoredExpanded) return@forEach
        if (section.items.isEmpty()) {
            item(key = "empty-${section.section}") {
                Text(
                    text = stringResource(Res.string.buddy_section_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(section.items, key = { it.localId }) { assessment ->
            if (section.section.isSwipeable) {
                SwipeableInvoiceRow(assessment = assessment, actions = actions)
            } else {
                InvoiceRow(
                    assessment = assessment,
                    onClick = { actions.onInvoiceClick(assessment.localId) },
                )
            }
        }
    }
}

@Composable
private fun ViewModeSwitch(selected: BuddyViewMode, onChange: (BuddyViewMode) -> Unit) {
    val modes = BuddyViewMode.entries
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        modes.forEachIndexed { index, mode ->
            SegmentedButton(
                shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                onClick = { onChange(mode) },
                selected = mode == selected,
                label = {
                    Text(
                        stringResource(
                            when (mode) {
                                BuddyViewMode.LIST -> Res.string.buddy_view_list
                                BuddyViewMode.CALENDAR -> Res.string.buddy_view_calendar
                            }
                        )
                    )
                },
            )
        }
    }
}

@Composable
private fun NotificationsOffCard(onEnableClick: () -> Unit) {
    Card(
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            )
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(
                text = stringResource(Res.string.buddy_notifications_off_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(Res.string.buddy_notifications_off_body),
                style = MaterialTheme.typography.bodySmall,
            )
            Button(onClick = onEnableClick, modifier = Modifier.padding(top = 8.dp)) {
                Text(stringResource(Res.string.buddy_action_enable_notifications))
            }
        }
    }
}

@Composable
private fun RefreshState(lastRefreshAt: Instant?, isStale: Boolean) {
    Column {
        Text(
            text =
                if (lastRefreshAt == null) {
                    stringResource(Res.string.buddy_last_refresh_never)
                } else {
                    stringResource(
                        Res.string.buddy_last_refresh,
                        formatDateTime(lastRefreshAt.toLocalDateTime(BuddyCalendar.WARSAW)),
                    )
                },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (isStale) {
            Text(
                text = stringResource(Res.string.buddy_data_stale),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun SampleDataBanner() {
    Card(
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            )
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(
                text = stringResource(Res.string.buddy_sample_data_banner),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(Res.string.buddy_sample_data_hint),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** Gesty działają tylko na fakturach, które jeszcze czekają na decyzję. */
private val BuddySection.isSwipeable: Boolean
    get() =
        this == BuddySection.OVERDUE || this == BuddySection.TO_PAY || this == BuddySection.TO_CHECK

/**
 * Wiersz z gestami: w prawo (od początku do końca) oznacza jako zapłaconą, w lewo ignoruje. Te same
 * akcje są dostępne dla czytników ekranu jako akcje niestandardowe.
 */
@Composable
private fun SwipeableInvoiceRow(assessment: InvoiceAssessment, actions: BuddyListActions) {
    val localId = assessment.localId
    val state = rememberSwipeToDismissBoxState()
    val scope = rememberCoroutineScope()
    val paidLabel = stringResource(Res.string.buddy_swipe_paid_label)
    val ignoreLabel = stringResource(Res.string.buddy_swipe_ignore_label)
    SwipeToDismissBox(
        state = state,
        backgroundContent = { SwipeBackground(state.dismissDirection) },
        modifier =
            Modifier.semantics {
                customActions =
                    listOf(
                        CustomAccessibilityAction(paidLabel) {
                            actions.onSwipeMarkPaid(localId)
                            true
                        },
                        CustomAccessibilityAction(ignoreLabel) {
                            actions.onSwipeIgnore(localId)
                            true
                        },
                    )
            },
        onDismiss = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> actions.onSwipeMarkPaid(localId)
                SwipeToDismissBoxValue.EndToStart -> actions.onSwipeIgnore(localId)
                SwipeToDismissBoxValue.Settled -> Unit
            }
            // Wiersz zostaje na liście pod tym samym kluczem (np. w „Zapłacone”), więc wraca na
            // miejsce; po „Cofnij” pojawi się z powrotem w swojej sekcji.
            scope.launch { state.reset() }
        },
    ) {
        InvoiceRow(assessment = assessment, onClick = { actions.onInvoiceClick(localId) })
    }
}

@Composable
private fun SwipeBackground(direction: SwipeToDismissBoxValue) {
    val (color, icon, label, alignment) =
        when (direction) {
            SwipeToDismissBoxValue.StartToEnd ->
                SwipeVisual(
                    MaterialTheme.colorScheme.primaryContainer,
                    Icons.Filled.CheckCircle,
                    stringResource(Res.string.buddy_swipe_paid_label),
                    Alignment.CenterStart,
                )
            SwipeToDismissBoxValue.EndToStart ->
                SwipeVisual(
                    MaterialTheme.colorScheme.surfaceVariant,
                    Icons.Filled.VisibilityOff,
                    stringResource(Res.string.buddy_swipe_ignore_label),
                    Alignment.CenterEnd,
                )
            SwipeToDismissBoxValue.Settled -> return
        }
    Box(
        modifier =
            Modifier.fillMaxSize()
                .clip(CardDefaults.shape)
                .background(color)
                .padding(horizontal = 20.dp),
        contentAlignment = alignment,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null)
            Text(label, modifier = Modifier.padding(start = 8.dp), fontWeight = FontWeight.SemiBold)
        }
    }
}

private data class SwipeVisual(
    val color: Color,
    val icon: ImageVector,
    val label: String,
    val alignment: Alignment,
)

@Composable
internal fun InvoiceRow(assessment: InvoiceAssessment, onClick: () -> Unit) {
    val invoice = assessment.invoice
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = invoice.sellerName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = formatAmount(invoice.grossAmount, invoice.currency),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            Text(
                text = invoice.invoiceNumber,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = dueLine(assessment),
                style = MaterialTheme.typography.bodyMedium,
                color = sectionColor(assessment.section),
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                text = statusText(assessment),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun dueLine(assessment: InvoiceAssessment): String {
    val dueDate = assessment.documentDueDate
    val nextCustom = assessment.nextCustomReminder
    val parts = buildList {
        if (dueDate != null) {
            val label = assessment.dueLabel
            val showLabel =
                label != null &&
                    (assessment.section == BuddySection.TO_PAY ||
                        assessment.section == BuddySection.OVERDUE)
            add(
                stringResource(Res.string.buddy_row_due, formatDate(dueDate)) +
                    if (showLabel) " · ${dueLabelText(label)}" else ""
            )
        } else {
            add(stringResource(Res.string.buddy_row_no_due))
        }
        if (nextCustom != null && assessment.section != BuddySection.PAID) {
            add(stringResource(Res.string.buddy_row_reminder, formatDateTime(nextCustom)))
        }
    }
    return parts.joinToString(separator = " · ")
}
