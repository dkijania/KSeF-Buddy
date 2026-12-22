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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kgurgul.openksef.buddy.data.BuddyEnvironment
import com.kgurgul.openksef.buddy.domain.AccentColor
import com.kgurgul.openksef.buddy.domain.BuddyViewMode
import com.kgurgul.openksef.buddy.domain.ThemeMode
import com.kgurgul.openksef.buddy.ui.BuddyTopBar
import com.kgurgul.openksef.buddy.ui.DeleteDataDialog
import com.kgurgul.openksef.buddy.ui.list.initialOf
import com.kgurgul.openksef.buddy.ui.resolve
import com.kgurgul.openksef.buddy.ui.themeAccent
import com.kgurgul.openksef.common.ObserveAsEvents
import openksef.shared.generated.resources.Res
import openksef.shared.generated.resources.buddy_accent_blue
import openksef.shared.generated.resources.buddy_accent_green
import openksef.shared.generated.resources.buddy_accent_orange
import openksef.shared.generated.resources.buddy_accent_pink
import openksef.shared.generated.resources.buddy_accent_purple
import openksef.shared.generated.resources.buddy_accent_teal
import openksef.shared.generated.resources.buddy_action_delete_data
import openksef.shared.generated.resources.buddy_dialog_cancel
import openksef.shared.generated.resources.buddy_logout_body
import openksef.shared.generated.resources.buddy_logout_title
import openksef.shared.generated.resources.buddy_profile_about_you
import openksef.shared.generated.resources.buddy_profile_accent
import openksef.shared.generated.resources.buddy_profile_account
import openksef.shared.generated.resources.buddy_profile_appearance
import openksef.shared.generated.resources.buddy_profile_change_token
import openksef.shared.generated.resources.buddy_profile_data
import openksef.shared.generated.resources.buddy_profile_data_hint
import openksef.shared.generated.resources.buddy_profile_env_demo
import openksef.shared.generated.resources.buddy_profile_env_ksef_demo
import openksef.shared.generated.resources.buddy_profile_env_production
import openksef.shared.generated.resources.buddy_profile_env_test
import openksef.shared.generated.resources.buddy_profile_login_with_token
import openksef.shared.generated.resources.buddy_profile_logout
import openksef.shared.generated.resources.buddy_profile_logout_hint
import openksef.shared.generated.resources.buddy_profile_name_hint
import openksef.shared.generated.resources.buddy_profile_name_label
import openksef.shared.generated.resources.buddy_profile_sync_hint
import openksef.shared.generated.resources.buddy_profile_sync_title
import openksef.shared.generated.resources.buddy_profile_theme
import openksef.shared.generated.resources.buddy_profile_theme_dark
import openksef.shared.generated.resources.buddy_profile_theme_light
import openksef.shared.generated.resources.buddy_profile_theme_system
import openksef.shared.generated.resources.buddy_profile_title
import openksef.shared.generated.resources.buddy_profile_token_guide
import openksef.shared.generated.resources.buddy_profile_token_hint
import openksef.shared.generated.resources.buddy_profile_view_mode
import openksef.shared.generated.resources.buddy_profile_you
import openksef.shared.generated.resources.buddy_view_calendar
import openksef.shared.generated.resources.buddy_view_list
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun BuddyProfileScreen(
    viewModel: BuddyProfileViewModel,
    onOpenLogin: () -> Unit,
    onTokenGuideClick: () -> Unit,
    onLoggedOut: () -> Unit = onOpenLogin,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is BuddyProfileEvent.ShowMessage ->
                snackbarHostState.showSnackbar(event.message.resolve())
            BuddyProfileEvent.OpenLogin -> onOpenLogin()
            BuddyProfileEvent.LoggedOut -> onLoggedOut()
        }
    }
    BuddyProfileScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        actions =
            BuddyProfileActions(
                onNameChange = viewModel::onNameChange,
                onThemeModeSelect = viewModel::onThemeModeSelect,
                onAccentSelect = viewModel::onAccentSelect,
                onViewModeSelect = viewModel::onViewModeSelect,
                onChangeTokenClick = viewModel::onChangeTokenClick,
                onTokenGuideClick = onTokenGuideClick,
                onDeleteDataClick = viewModel::onDeleteDataClick,
                onDeleteDataConfirm = viewModel::onDeleteDataConfirm,
                onDeleteDataDismiss = viewModel::onDeleteDataDismiss,
                onAutomaticSyncChange = viewModel::onAutomaticSyncChange,
                onLogoutClick = viewModel::onLogoutClick,
                onLogoutConfirm = viewModel::onLogoutConfirm,
                onLogoutDismiss = viewModel::onLogoutDismiss,
            ),
    )
}

data class BuddyProfileActions(
    val onNameChange: (String) -> Unit = {},
    val onThemeModeSelect: (ThemeMode) -> Unit = {},
    val onAccentSelect: (AccentColor) -> Unit = {},
    val onViewModeSelect: (BuddyViewMode) -> Unit = {},
    val onChangeTokenClick: () -> Unit = {},
    val onTokenGuideClick: () -> Unit = {},
    val onDeleteDataClick: () -> Unit = {},
    val onDeleteDataConfirm: () -> Unit = {},
    val onDeleteDataDismiss: () -> Unit = {},
    val onAutomaticSyncChange: (Boolean) -> Unit = {},
    val onLogoutClick: () -> Unit = {},
    val onLogoutConfirm: () -> Unit = {},
    val onLogoutDismiss: () -> Unit = {},
)

@Composable
fun BuddyProfileScreen(
    uiState: BuddyProfileUiState,
    snackbarHostState: SnackbarHostState,
    actions: BuddyProfileActions,
) {
    Scaffold(
        topBar = { BuddyTopBar(title = stringResource(Res.string.buddy_profile_title)) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ProfileHeader(uiState)
            SectionCard(title = stringResource(Res.string.buddy_profile_about_you)) {
                OutlinedTextField(
                    value = uiState.name,
                    onValueChange = actions.onNameChange,
                    singleLine = true,
                    label = { Text(stringResource(Res.string.buddy_profile_name_label)) },
                    supportingText = { Text(stringResource(Res.string.buddy_profile_name_hint)) },
                    keyboardOptions =
                        KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Done,
                        ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            SectionCard(title = stringResource(Res.string.buddy_profile_appearance)) {
                Text(
                    stringResource(Res.string.buddy_profile_theme),
                    style = MaterialTheme.typography.labelLarge,
                )
                ThemeModeSelector(uiState.themeMode, actions.onThemeModeSelect)
                Text(
                    stringResource(Res.string.buddy_profile_accent),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 8.dp),
                )
                AccentSelector(uiState.accent, actions.onAccentSelect)
                Text(
                    stringResource(Res.string.buddy_profile_view_mode),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 8.dp),
                )
                ViewModeSelector(uiState.viewMode, actions.onViewModeSelect)
            }
            SectionCard(title = stringResource(Res.string.buddy_profile_account)) {
                Text(
                    stringResource(Res.string.buddy_profile_token_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = actions.onChangeTokenClick,
                    enabled = !uiState.isClosingSession,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                ) {
                    Icon(Icons.Filled.Key, contentDescription = null)
                    Text(
                        stringResource(
                            if (uiState.isDemo) Res.string.buddy_profile_login_with_token
                            else Res.string.buddy_profile_change_token
                        ),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                TextButton(onClick = actions.onTokenGuideClick) {
                    Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null)
                    Text(
                        stringResource(Res.string.buddy_profile_token_guide),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                if (!uiState.isDemo) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(Res.string.buddy_profile_sync_title),
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Text(
                                stringResource(Res.string.buddy_profile_sync_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = uiState.automaticSync,
                            onCheckedChange = actions.onAutomaticSyncChange,
                            modifier = Modifier.padding(start = 12.dp),
                        )
                    }
                    Text(
                        stringResource(Res.string.buddy_profile_logout_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    OutlinedButton(
                        onClick = actions.onLogoutClick,
                        enabled = !uiState.isClosingSession,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                        Text(
                            stringResource(Res.string.buddy_profile_logout),
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
            SectionCard(title = stringResource(Res.string.buddy_profile_data)) {
                Text(
                    stringResource(Res.string.buddy_profile_data_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = actions.onDeleteDataClick,
                    colors =
                        ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                ) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = null)
                    Text(
                        stringResource(Res.string.buddy_action_delete_data),
                        modifier = Modifier.padding(start = 8.dp),
                    )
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
    if (uiState.showLogoutConfirmation) {
        AlertDialog(
            onDismissRequest = actions.onLogoutDismiss,
            title = { Text(stringResource(Res.string.buddy_logout_title)) },
            text = { Text(stringResource(Res.string.buddy_logout_body)) },
            confirmButton = {
                TextButton(onClick = actions.onLogoutConfirm) {
                    Text(stringResource(Res.string.buddy_profile_logout))
                }
            },
            dismissButton = {
                TextButton(onClick = actions.onLogoutDismiss) {
                    Text(stringResource(Res.string.buddy_dialog_cancel))
                }
            },
        )
    }
}

@Composable
private fun ProfileHeader(uiState: BuddyProfileUiState) {
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    ) {
        Box(
            modifier = Modifier.size(64.dp).clip(CircleShape).background(scheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            if (uiState.name.isBlank()) {
                Icon(
                    Icons.Filled.Person,
                    contentDescription = null,
                    tint = scheme.onPrimary,
                    modifier = Modifier.size(36.dp),
                )
            } else {
                Text(
                    initialOf(uiState.name),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = scheme.onPrimary,
                )
            }
        }
        Column(Modifier.padding(start = 16.dp)) {
            Text(
                text = uiState.name.ifBlank { stringResource(Res.string.buddy_profile_you) },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text =
                    stringResource(
                        when (uiState.environment) {
                            BuddyEnvironment.DEMO -> Res.string.buddy_profile_env_demo
                            BuddyEnvironment.TEST -> Res.string.buddy_profile_env_test
                            BuddyEnvironment.KSEF_DEMO -> Res.string.buddy_profile_env_ksef_demo
                            BuddyEnvironment.PRODUCTION -> Res.string.buddy_profile_env_production
                        }
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            content()
        }
    }
}

@Composable
private fun ThemeModeSelector(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    val modes = ThemeMode.entries
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        modes.forEachIndexed { index, mode ->
            SegmentedButton(
                shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                onClick = { onSelect(mode) },
                selected = mode == selected,
                label = {
                    Text(
                        stringResource(
                            when (mode) {
                                ThemeMode.SYSTEM -> Res.string.buddy_profile_theme_system
                                ThemeMode.LIGHT -> Res.string.buddy_profile_theme_light
                                ThemeMode.DARK -> Res.string.buddy_profile_theme_dark
                            }
                        )
                    )
                },
            )
        }
    }
}

@Composable
private fun ViewModeSelector(selected: BuddyViewMode, onSelect: (BuddyViewMode) -> Unit) {
    val modes = BuddyViewMode.entries
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        modes.forEachIndexed { index, mode ->
            SegmentedButton(
                shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                onClick = { onSelect(mode) },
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccentSelector(selected: AccentColor, onSelect: (AccentColor) -> Unit) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AccentColor.entries.forEach { accent ->
            val tones = themeAccent(accent).let { if (dark) it.dark else it.light }
            val isSelected = accent == selected
            val name = stringResource(accentName(accent))
            Box(
                modifier =
                    Modifier.size(38.dp)
                        .clip(CircleShape)
                        .background(tones.primary)
                        .then(
                            if (isSelected) {
                                Modifier.border(
                                    3.dp,
                                    MaterialTheme.colorScheme.onSurface,
                                    CircleShape,
                                )
                            } else {
                                Modifier
                            }
                        )
                        .clickable(role = Role.RadioButton) { onSelect(accent) }
                        .semantics {
                            contentDescription = name
                            this.selected = isSelected
                        },
                contentAlignment = Alignment.Center,
            ) {
                if (isSelected) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = tones.onPrimary)
                }
            }
        }
    }
}

private fun accentName(accent: AccentColor): StringResource =
    when (accent) {
        AccentColor.BLUE -> Res.string.buddy_accent_blue
        AccentColor.TEAL -> Res.string.buddy_accent_teal
        AccentColor.GREEN -> Res.string.buddy_accent_green
        AccentColor.PURPLE -> Res.string.buddy_accent_purple
        AccentColor.PINK -> Res.string.buddy_accent_pink
        AccentColor.ORANGE -> Res.string.buddy_accent_orange
    }
