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

package com.kgurgul.openksef.buddy.ui.welcome

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kgurgul.openksef.buddy.domain.BuddySection
import com.kgurgul.openksef.buddy.domain.BuddyViewMode
import com.kgurgul.openksef.buddy.ui.statusTone
import com.kgurgul.openksef.common.ObserveAsEvents
import openksef.shared.generated.resources.Res
import openksef.shared.generated.resources.buddy_logo
import openksef.shared.generated.resources.buddy_profile_name_label
import openksef.shared.generated.resources.buddy_view_calendar
import openksef.shared.generated.resources.buddy_view_list
import openksef.shared.generated.resources.buddy_welcome_change_later
import openksef.shared.generated.resources.buddy_welcome_name_hint
import openksef.shared.generated.resources.buddy_welcome_name_question
import openksef.shared.generated.resources.buddy_welcome_start
import openksef.shared.generated.resources.buddy_welcome_start_named
import openksef.shared.generated.resources.buddy_welcome_subtitle
import openksef.shared.generated.resources.buddy_welcome_title
import openksef.shared.generated.resources.buddy_welcome_view_calendar_body
import openksef.shared.generated.resources.buddy_welcome_view_list_body
import openksef.shared.generated.resources.buddy_welcome_view_question
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun BuddyWelcomeScreen(viewModel: BuddyWelcomeViewModel, onFinished: () -> Unit) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            BuddyWelcomeEvent.Finished -> onFinished()
        }
    }
    BuddyWelcomeScreen(
        uiState = uiState,
        onNameChange = viewModel::onNameChange,
        onViewModeSelect = viewModel::onViewModeSelect,
        onStartClick = viewModel::onStartClick,
    )
}

@Composable
fun BuddyWelcomeScreen(
    uiState: BuddyWelcomeUiState,
    onNameChange: (String) -> Unit,
    onViewModeSelect: (BuddyViewMode) -> Unit,
    onStartClick: () -> Unit,
) {
    Scaffold { padding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier =
                Modifier.fillMaxSize()
                    .padding(padding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier.size(104.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
            ) {
                Image(
                    painter = painterResource(Res.drawable.buddy_logo),
                    contentDescription = null,
                    modifier = Modifier.size(84.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(Res.string.buddy_welcome_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(Res.string.buddy_welcome_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            SectionTitle(stringResource(Res.string.buddy_welcome_name_question))
            OutlinedTextField(
                value = uiState.name,
                onValueChange = onNameChange,
                singleLine = true,
                label = { Text(stringResource(Res.string.buddy_profile_name_label)) },
                supportingText = { Text(stringResource(Res.string.buddy_welcome_name_hint)) },
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done,
                    ),
                modifier = Modifier.fillMaxWidth(),
            )

            SectionTitle(stringResource(Res.string.buddy_welcome_view_question))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ViewChoiceCard(
                    title = stringResource(Res.string.buddy_view_list),
                    body = stringResource(Res.string.buddy_welcome_view_list_body),
                    selected = uiState.viewMode == BuddyViewMode.LIST,
                    onClick = { onViewModeSelect(BuddyViewMode.LIST) },
                    modifier = Modifier.weight(1f),
                ) {
                    ListIllustration()
                }
                ViewChoiceCard(
                    title = stringResource(Res.string.buddy_view_calendar),
                    body = stringResource(Res.string.buddy_welcome_view_calendar_body),
                    selected = uiState.viewMode == BuddyViewMode.CALENDAR,
                    onClick = { onViewModeSelect(BuddyViewMode.CALENDAR) },
                    modifier = Modifier.weight(1f),
                ) {
                    CalendarIllustration()
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(Res.string.buddy_welcome_change_later),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            val name = uiState.name.trim()
            Button(
                onClick = onStartClick,
                enabled = !uiState.isSaving,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text(
                    if (name.isEmpty()) stringResource(Res.string.buddy_welcome_start)
                    else stringResource(Res.string.buddy_welcome_start_named, name)
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 8.dp),
    )
}

/** Karta wyboru z ilustracją; zaznaczona ma obramowanie w kolorze akcentu i znacznik. */
@Composable
private fun ViewChoiceCard(
    title: String,
    body: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    illustration: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Surface(
        shape = shape,
        color = if (selected) colors.secondaryContainer else colors.surfaceContainerLow,
        border =
            if (selected) BorderStroke(2.dp, colors.primary)
            else BorderStroke(1.dp, colors.outlineVariant),
        modifier =
            modifier.clip(shape).selectable(selected = selected, role = Role.RadioButton) {
                onClick()
            },
    ) {
        Column(Modifier.padding(12.dp)) {
            Box {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surface,
                    modifier = Modifier.fillMaxWidth().aspectRatio(0.9f),
                ) {
                    Box(Modifier.padding(10.dp)) { illustration() }
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier =
                            Modifier.align(Alignment.TopEnd)
                                .padding(6.dp)
                                .background(colors.surface, CircleShape),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

/** Miniatura listy: trzy kafelki w kolorach statusów (po terminie, dziś, później). */
@Composable
private fun ListIllustration() {
    val rows =
        listOf(
            statusTone(BuddySection.OVERDUE),
            statusTone(BuddySection.TO_PAY),
            statusTone(BuddySection.PAID),
            statusTone(BuddySection.TO_CHECK),
        )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEachIndexed { index, tone ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(tone.container)
                        .padding(6.dp),
            ) {
                Box(Modifier.size(14.dp).clip(CircleShape).background(tone.content))
                Spacer(Modifier.width(6.dp))
                Column(Modifier.weight(1f)) {
                    Bar(width = if (index % 2 == 0) 0.85f else 0.65f, height = 5.dp, tone.content)
                    Spacer(Modifier.height(3.dp))
                    Bar(width = 0.45f, height = 4.dp, tone.content.copy(alpha = 0.45f))
                }
            }
        }
    }
}

/**
 * Miniatura kalendarza: siatka dni z kolorowymi kropkami terminów i zaznaczonym dniem dzisiejszym.
 */
@Composable
private fun CalendarIllustration() {
    val colors = MaterialTheme.colorScheme
    val overdue = statusTone(BuddySection.OVERDUE).content
    val soon = statusTone(BuddySection.TO_PAY).content
    val paid = statusTone(BuddySection.PAID).content
    // Dzień (0..34) → kolor kropki.
    val dots =
        mapOf(
            2 to overdue,
            8 to paid,
            11 to soon,
            12 to soon,
            17 to colors.primary,
            24 to soon,
            30 to colors.primary,
        )
    val today = 11
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Bar(width = 0.5f, height = 6.dp, colors.onSurfaceVariant.copy(alpha = 0.5f))
        Spacer(Modifier.height(2.dp))
        repeat(5) { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(7) { weekday ->
                    val day = week * 7 + weekday
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier =
                            Modifier.weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (day == today) colors.primaryContainer
                                    else colors.surfaceContainerHighest
                                ),
                    ) {
                        dots[day]?.let { dot ->
                            Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Bar(width: Float, height: Dp, color: Color) {
    Box(Modifier.fillMaxWidth(width).height(height).clip(RoundedCornerShape(50)).background(color))
}
