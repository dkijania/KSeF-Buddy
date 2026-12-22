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

package com.kgurgul.openksef.buddy.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kgurgul.openksef.buddy.domain.OverdueRepeat
import com.kgurgul.openksef.buddy.domain.ReminderSettings
import com.kgurgul.openksef.buddy.ui.detail.ReminderTimePicker
import com.kgurgul.openksef.buddy.ui.formatTime
import com.kgurgul.openksef.buddy.ui.reminderText
import com.kgurgul.openksef.ui.components.BackNavigationIconButton
import com.kgurgul.openksef.ui.components.PrimaryTopAppBar
import kotlinx.datetime.LocalTime
import openksef.shared.generated.resources.Res
import openksef.shared.generated.resources.buddy_overdue_daily
import openksef.shared.generated.resources.buddy_overdue_every_3_days
import openksef.shared.generated.resources.buddy_overdue_off
import openksef.shared.generated.resources.buddy_overdue_weekly
import openksef.shared.generated.resources.buddy_settings_background_note
import openksef.shared.generated.resources.buddy_settings_days_before
import openksef.shared.generated.resources.buddy_settings_days_chip
import openksef.shared.generated.resources.buddy_settings_due_day
import openksef.shared.generated.resources.buddy_settings_enabled
import openksef.shared.generated.resources.buddy_settings_enabled_hint
import openksef.shared.generated.resources.buddy_settings_overdue
import openksef.shared.generated.resources.buddy_settings_restore
import openksef.shared.generated.resources.buddy_settings_time
import openksef.shared.generated.resources.buddy_settings_time_hint
import openksef.shared.generated.resources.buddy_settings_title
import openksef.shared.generated.resources.buddy_settings_to_check
import openksef.shared.generated.resources.buddy_settings_to_check_hint
import openksef.shared.generated.resources.buddy_settings_upcoming
import openksef.shared.generated.resources.buddy_settings_upcoming_empty
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun BuddyReminderSettingsScreen(
    viewModel: BuddyReminderSettingsViewModel,
    onNavigateBack: (() -> Unit)?,
    onInvoiceClick: (localId: String) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    BuddyReminderSettingsScreen(
        uiState = uiState,
        actions =
            ReminderSettingsActions(
                onNavigateBack = onNavigateBack,
                onInvoiceClick = onInvoiceClick,
                onEnabledChange = viewModel::onEnabledChange,
                onTimeSelected = viewModel::onTimeSelected,
                onDayBeforeClick = viewModel::onDayBeforeClick,
                onDueDayChange = viewModel::onDueDayChange,
                onOverdueRepeatSelected = viewModel::onOverdueRepeatSelected,
                onRemindToCheckChange = viewModel::onRemindToCheckChange,
                onRestoreDefaultsClick = viewModel::onRestoreDefaultsClick,
            ),
    )
}

data class ReminderSettingsActions(
    /** Strzałka wstecz; null, gdy ekran jest zakładką dolnego paska. */
    val onNavigateBack: (() -> Unit)? = null,
    val onInvoiceClick: (localId: String) -> Unit = {},
    val onEnabledChange: (Boolean) -> Unit = {},
    val onTimeSelected: (LocalTime) -> Unit = {},
    val onDayBeforeClick: (Int) -> Unit = {},
    val onDueDayChange: (Boolean) -> Unit = {},
    val onOverdueRepeatSelected: (OverdueRepeat) -> Unit = {},
    val onRemindToCheckChange: (Boolean) -> Unit = {},
    val onRestoreDefaultsClick: () -> Unit = {},
)

@Composable
fun BuddyReminderSettingsScreen(
    uiState: BuddyReminderSettingsUiState,
    actions: ReminderSettingsActions,
) {
    var showTimePicker by remember { mutableStateOf(false) }
    val settings = uiState.settings

    Scaffold(
        topBar = {
            PrimaryTopAppBar(
                title = stringResource(Res.string.buddy_settings_title),
                navigationIcon =
                    actions.onNavigateBack?.let { onBack ->
                        { BackNavigationIconButton(onClick = onBack) }
                    },
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "note") {
                Card(
                    colors =
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                ) {
                    Text(
                        text = stringResource(Res.string.buddy_settings_background_note),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
            item(key = "rules") {
                RulesCard(settings, actions, onTimeClick = { showTimePicker = true })
            }
            item(key = "upcoming-title") {
                Text(
                    text = stringResource(Res.string.buddy_settings_upcoming),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            if (!uiState.isLoading && uiState.upcoming.isEmpty()) {
                item(key = "upcoming-empty") {
                    Text(
                        text = stringResource(Res.string.buddy_settings_upcoming_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(
                uiState.upcoming,
                key = { "${it.reminder.localId}-${it.reminder.at}-${it.reminder.isCustom}" },
            ) { upcoming ->
                Card(
                    onClick = { actions.onInvoiceClick(upcoming.assessment.localId) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            text = upcoming.assessment.invoice.sellerName,
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = reminderText(upcoming.reminder),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            item(key = "restore") {
                TextButton(
                    onClick = actions.onRestoreDefaultsClick,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(Res.string.buddy_settings_restore))
                }
            }
        }
    }

    if (showTimePicker) {
        ReminderTimePicker(
            initial = settings.time,
            onDismiss = { showTimePicker = false },
            onTimeSelected = {
                showTimePicker = false
                actions.onTimeSelected(it)
            },
        )
    }
}

@Composable
private fun RulesCard(
    settings: ReminderSettings,
    actions: ReminderSettingsActions,
    onTimeClick: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SwitchRow(
                title = stringResource(Res.string.buddy_settings_enabled),
                hint = stringResource(Res.string.buddy_settings_enabled_hint),
                checked = settings.enabled,
                onChange = actions.onEnabledChange,
            )
            HorizontalDivider()
            val enabled = settings.enabled
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onTimeClick),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(Res.string.buddy_settings_time))
                    Text(
                        text = stringResource(Res.string.buddy_settings_time_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = formatTime(settings.time),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color =
                        if (enabled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(stringResource(Res.string.buddy_settings_days_before))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReminderSettings.DAYS_BEFORE_OPTIONS.forEach { days ->
                    FilterChip(
                        selected = days in settings.daysBefore,
                        onClick = { actions.onDayBeforeClick(days) },
                        enabled = enabled,
                        label = {
                            Text(
                                pluralStringResource(
                                    Res.plurals.buddy_settings_days_chip,
                                    days,
                                    days,
                                )
                            )
                        },
                    )
                }
            }
            SwitchRow(
                title = stringResource(Res.string.buddy_settings_due_day),
                checked = settings.onDueDay,
                enabled = enabled,
                onChange = actions.onDueDayChange,
            )
            Text(stringResource(Res.string.buddy_settings_overdue))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OverdueRepeat.entries.forEach { repeat ->
                    FilterChip(
                        selected = settings.overdueRepeat == repeat,
                        onClick = { actions.onOverdueRepeatSelected(repeat) },
                        enabled = enabled,
                        label = {
                            Text(
                                stringResource(
                                    when (repeat) {
                                        OverdueRepeat.DAILY -> Res.string.buddy_overdue_daily
                                        OverdueRepeat.EVERY_3_DAYS ->
                                            Res.string.buddy_overdue_every_3_days
                                        OverdueRepeat.WEEKLY -> Res.string.buddy_overdue_weekly
                                        OverdueRepeat.OFF -> Res.string.buddy_overdue_off
                                    }
                                )
                            )
                        },
                    )
                }
            }
            SwitchRow(
                title = stringResource(Res.string.buddy_settings_to_check),
                hint = stringResource(Res.string.buddy_settings_to_check_hint),
                checked = settings.remindToCheck,
                enabled = enabled,
                onChange = actions.onRemindToCheckChange,
            )
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    hint: String? = null,
    enabled: Boolean = true,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(title)
            hint?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}
