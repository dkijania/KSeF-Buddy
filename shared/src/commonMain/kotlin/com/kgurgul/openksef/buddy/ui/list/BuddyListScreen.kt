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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kgurgul.openksef.buddy.domain.BuddySection
import com.kgurgul.openksef.buddy.domain.BuddyViewMode
import com.kgurgul.openksef.buddy.domain.CalendarRange
import com.kgurgul.openksef.buddy.domain.SyncProblem
import com.kgurgul.openksef.buddy.ui.BuddyTopBar
import com.kgurgul.openksef.buddy.ui.DeleteDataDialog
import com.kgurgul.openksef.buddy.ui.StatusTone
import com.kgurgul.openksef.buddy.ui.StorageUnavailableCard
import com.kgurgul.openksef.buddy.ui.rememberNotificationPermissionRequester
import com.kgurgul.openksef.buddy.ui.rememberOpenNotificationSettings
import com.kgurgul.openksef.buddy.ui.resolve
import com.kgurgul.openksef.buddy.ui.sectionTitle
import com.kgurgul.openksef.buddy.ui.statusTone
import com.kgurgul.openksef.common.ObserveAsEvents
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import openksef.shared.generated.resources.Res
import openksef.shared.generated.resources.buddy_action_enable_notifications
import openksef.shared.generated.resources.buddy_action_repeat_import
import openksef.shared.generated.resources.buddy_action_simulate_invoice
import openksef.shared.generated.resources.buddy_action_undo
import openksef.shared.generated.resources.buddy_greeting
import openksef.shared.generated.resources.buddy_greeting_name
import openksef.shared.generated.resources.buddy_greeting_subtitle
import openksef.shared.generated.resources.buddy_notifications_off_body
import openksef.shared.generated.resources.buddy_notifications_off_title
import openksef.shared.generated.resources.buddy_sample_data_banner
import openksef.shared.generated.resources.buddy_sample_data_hint
import openksef.shared.generated.resources.buddy_scope_hint
import openksef.shared.generated.resources.buddy_section_empty
import openksef.shared.generated.resources.buddy_section_ignored_hide
import openksef.shared.generated.resources.buddy_section_ignored_show
import openksef.shared.generated.resources.buddy_swipe_hint
import openksef.shared.generated.resources.buddy_title
import openksef.shared.generated.resources.buddy_view_calendar
import openksef.shared.generated.resources.buddy_view_list
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

@Composable
fun BuddyListScreen(
    viewModel: BuddyListViewModel,
    onInvoiceClick: (localId: String) -> Unit,
    onOpenLogin: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // Snackbar w osobnej korutynie: zdarzenia nie czekają, aż poprzedni zniknie, a nowy komunikat
    // od razu zastępuje stary. Dzięki temu „Cofnij” zawsze dotyczy ostatniego gestu.
    val snackbarScope = rememberCoroutineScope()
    var snackbarJob by remember { mutableStateOf<Job?>(null) }
    fun showSnackbar(block: suspend () -> Unit) {
        snackbarJob?.cancel()
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarJob = snackbarScope.launch { block() }
    }
    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is BuddyListEvent.ShowMessage -> {
                val message = event.message.resolve()
                showSnackbar { snackbarHostState.showSnackbar(message) }
            }
            is BuddyListEvent.ShowUndo -> {
                val message = event.message.resolve()
                val undoLabel = getString(Res.string.buddy_action_undo)
                showSnackbar {
                    val result =
                        snackbarHostState.showSnackbar(
                            message = message,
                            actionLabel = undoLabel,
                            duration = SnackbarDuration.Long,
                        )
                    if (result == SnackbarResult.ActionPerformed) viewModel.onUndoClick(event.undo)
                }
            }
            BuddyListEvent.OpenLogin -> onOpenLogin()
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
                onSwipeRestore = viewModel::onSwipeRestore,
                onIgnoredSectionToggle = viewModel::onIgnoredSectionToggle,
                onInitialReviewConfirm = viewModel::onInitialReviewConfirm,
                onExtendHistoryClick = viewModel::onExtendHistoryClick,
                onReconnectClick = viewModel::onReconnectClick,
            ),
    )
}

/** Akcje ekranu listy zebrane w jedną klasę, żeby bezstanowy ekran miał krótką sygnaturę. */
data class BuddyListActions(
    val onInvoiceClick: (localId: String) -> Unit = {},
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
    val onSwipeRestore: (localId: String) -> Unit = {},
    val onIgnoredSectionToggle: () -> Unit = {},
    val onInitialReviewConfirm: () -> Unit = {},
    val onExtendHistoryClick: () -> Unit = {},
    val onReconnectClick: () -> Unit = {},
)

@Composable
fun BuddyListScreen(
    uiState: BuddyListUiState,
    snackbarHostState: SnackbarHostState,
    actions: BuddyListActions,
) {
    Scaffold(
        topBar = {
            BuddyTopBar(title = stringResource(Res.string.buddy_title))
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "summary") { SummaryCard(uiState) }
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
            val problem = uiState.syncProblem
            if (problem == SyncProblem.NEEDS_RECONNECT || problem == SyncProblem.FORBIDDEN) {
                item(key = "reconnect") {
                    ReconnectCard(problem = problem, onReconnectClick = actions.onReconnectClick)
                }
            }
            if (uiState.initialReviewPending) {
                item(key = "initial-review") {
                    InitialReviewCard(onConfirmClick = actions.onInitialReviewConfirm)
                }
            }
            item(key = "refresh-state") { SyncStatus(uiState = uiState, actions = actions) }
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
            SectionHeader(
                section = section,
                trailing =
                    if (isIgnored) {
                        stringResource(
                            if (ignoredExpanded) Res.string.buddy_section_ignored_hide
                            else Res.string.buddy_section_ignored_show
                        )
                    } else {
                        null
                    },
                onClick = if (isIgnored) actions.onIgnoredSectionToggle else null,
            )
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
            SwipeableInvoiceRow(assessment = assessment, actions = actions)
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

@Composable
private fun SectionHeader(section: BuddySectionUi, trailing: String?, onClick: (() -> Unit)?) {
    val tone = statusTone(section.section)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier.fillMaxWidth()
                .padding(top = 16.dp, bottom = 2.dp)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        val dot =
            if (section.section == BuddySection.TO_PAY) MaterialTheme.colorScheme.primary
            else tone.content
        Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
        Text(
            text = sectionTitle(section.section),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 8.dp),
        )
        Text(
            text = section.count.toString(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = tone.content,
            modifier =
                Modifier.padding(start = 8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(tone.container)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
        )
        Spacer(Modifier.weight(1f))
        if (trailing != null) {
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** Powitanie i liczniki najważniejszych sekcji na kolorowym tle akcentu. */
@Composable
private fun SummaryCard(uiState: BuddyListUiState) {
    val scheme = MaterialTheme.colorScheme
    val counts = uiState.sections.associate { it.section to it.count }
    // Pastelowe tło zamiast pełnego koloru akcentu: spokojniejsze dla oka.
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.linearGradient(
                        listOf(scheme.primaryContainer, scheme.primaryContainer.copy(alpha = 0.55f))
                    )
                )
                .padding(20.dp)
    ) {
        Text(
            text =
                if (uiState.userName.isBlank()) stringResource(Res.string.buddy_greeting)
                else stringResource(Res.string.buddy_greeting_name, uiState.userName),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = scheme.onPrimaryContainer,
        )
        Text(
            text = stringResource(Res.string.buddy_greeting_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onPrimaryContainer.copy(alpha = 0.8f),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(BuddySection.OVERDUE, BuddySection.TO_PAY, BuddySection.TO_CHECK).forEach {
                SummaryStat(
                    count = counts[it] ?: 0,
                    label = sectionTitle(it),
                    tone = statusTone(it),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SummaryStat(
    count: Int,
    label: String,
    tone: StatusTone,
    modifier: Modifier = Modifier,
) {
    val surface = MaterialTheme.colorScheme.surface
    Column(
        modifier =
            modifier
                .clip(RoundedCornerShape(16.dp))
                .background(surface.copy(alpha = 0.7f))
                .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = if (count > 0) tone.content else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
