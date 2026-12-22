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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kgurgul.openksef.buddy.domain.CalendarDay
import com.kgurgul.openksef.buddy.domain.CalendarModel
import com.kgurgul.openksef.buddy.domain.CalendarRange
import com.kgurgul.openksef.buddy.ui.formatDate
import com.kgurgul.openksef.buddy.ui.sectionColor
import kotlinx.datetime.LocalDate
import openksef.shared.generated.resources.Res
import openksef.shared.generated.resources.buddy_calendar_day_empty
import openksef.shared.generated.resources.buddy_calendar_day_title
import openksef.shared.generated.resources.buddy_calendar_legend
import openksef.shared.generated.resources.buddy_calendar_month_title
import openksef.shared.generated.resources.buddy_calendar_next
import openksef.shared.generated.resources.buddy_calendar_outside_hint
import openksef.shared.generated.resources.buddy_calendar_outside_title
import openksef.shared.generated.resources.buddy_calendar_previous
import openksef.shared.generated.resources.buddy_calendar_range_title
import openksef.shared.generated.resources.buddy_calendar_select_day
import openksef.shared.generated.resources.buddy_calendar_today
import openksef.shared.generated.resources.buddy_month_names
import openksef.shared.generated.resources.buddy_range_month
import openksef.shared.generated.resources.buddy_range_two_weeks
import openksef.shared.generated.resources.buddy_range_week
import openksef.shared.generated.resources.buddy_weekdays_short
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

private const val MAX_DOTS = 3

/**
 * Widok kalendarza w liście: na górze nieopłacone poza widocznym okresem, potem zakres, siatka dni
 * i faktury wybranego dnia.
 */
internal fun LazyListScope.calendarItems(calendar: BuddyCalendarUi, actions: BuddyListActions) {
    val model = calendar.model
    if (model.outsideUnpaid.isNotEmpty()) {
        item(key = "outside-header") { OutsideHeader(count = model.outsideUnpaid.size) }
        items(model.outsideUnpaid, key = { "outside-${it.localId}" }) { assessment ->
            InvoiceRow(
                assessment = assessment,
                onClick = { actions.onInvoiceClick(assessment.localId) },
            )
        }
    }
    item(key = "calendar-range") {
        RangeSwitch(selected = model.range, onChange = actions.onCalendarRangeChange)
    }
    item(key = "calendar-header") {
        PeriodHeader(
            model = model,
            onPrevious = actions.onPreviousPeriodClick,
            onNext = actions.onNextPeriodClick,
            onToday = actions.onTodayClick,
        )
    }
    item(key = "calendar-grid") {
        CalendarGrid(
            model = model,
            selectedDate = calendar.selectedDate,
            onDayClick = actions.onDayClick,
        )
    }
    item(key = "calendar-legend") {
        Text(
            text = stringResource(Res.string.buddy_calendar_legend),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    val selected = calendar.selectedDate
    item(key = "calendar-day-title") {
        Text(
            text =
                if (selected != null) {
                    stringResource(Res.string.buddy_calendar_day_title, formatDate(selected))
                } else {
                    stringResource(Res.string.buddy_calendar_select_day)
                },
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
    if (selected != null && calendar.selectedInvoices.isEmpty()) {
        item(key = "calendar-day-empty") {
            Text(
                text = stringResource(Res.string.buddy_calendar_day_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    items(calendar.selectedInvoices, key = { "day-${it.localId}" }) { assessment ->
        InvoiceRow(
            assessment = assessment,
            onClick = { actions.onInvoiceClick(assessment.localId) },
        )
    }
}

@Composable
private fun OutsideHeader(count: Int) {
    Card(
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(
                text = stringResource(Res.string.buddy_calendar_outside_title, count),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(Res.string.buddy_calendar_outside_hint),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun RangeSwitch(selected: CalendarRange, onChange: (CalendarRange) -> Unit) {
    val ranges = CalendarRange.entries
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        ranges.forEachIndexed { index, range ->
            SegmentedButton(
                shape = SegmentedButtonDefaults.itemShape(index = index, count = ranges.size),
                onClick = { onChange(range) },
                selected = range == selected,
                label = {
                    Text(
                        text =
                            stringResource(
                                when (range) {
                                    CalendarRange.WEEK -> Res.string.buddy_range_week
                                    CalendarRange.TWO_WEEKS -> Res.string.buddy_range_two_weeks
                                    CalendarRange.MONTH -> Res.string.buddy_range_month
                                }
                            ),
                        maxLines = 1,
                    )
                },
            )
        }
    }
}

@Composable
private fun PeriodHeader(
    model: CalendarModel,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
) {
    val title =
        if (model.range == CalendarRange.MONTH) {
            val months = stringArrayResource(Res.array.buddy_month_names)
            stringResource(
                Res.string.buddy_calendar_month_title,
                months[model.anchor.month.ordinal],
                model.anchor.year,
            )
        } else {
            stringResource(
                Res.string.buddy_calendar_range_title,
                formatDate(model.start),
                formatDate(model.end),
            )
        }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        IconButton(onClick = onPrevious) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = stringResource(Res.string.buddy_calendar_previous),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onNext) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(Res.string.buddy_calendar_next),
            )
        }
        TextButton(onClick = onToday) { Text(stringResource(Res.string.buddy_calendar_today)) }
    }
}

@Composable
private fun CalendarGrid(
    model: CalendarModel,
    selectedDate: LocalDate?,
    onDayClick: (LocalDate) -> Unit,
) {
    val weekdays = stringArrayResource(Res.array.buddy_weekdays_short)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            weekdays.forEach { name ->
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        model.weeks.forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    DayCell(
                        day = day,
                        isSelected = day.date == selectedDate,
                        onClick = { onDayClick(day.date) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    day: CalendarDay,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(8.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
            modifier
                .padding(2.dp)
                .height(62.dp)
                .then(
                    if (isSelected) Modifier.background(colors.secondaryContainer, shape)
                    else Modifier
                )
                .then(if (day.isToday) Modifier.border(1.dp, colors.primary, shape) else Modifier)
                .clickable(onClick = onClick)
                .padding(top = 4.dp),
    ) {
        Text(
            text = day.date.day.toString(),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
            color = if (day.isInFocus) colors.onSurface else colors.outline,
        )
        Spacer(Modifier.height(4.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            day.invoices.take(MAX_DOTS).forEach { assessment ->
                Box(
                    Modifier.size(DOT_SIZE)
                        .background(sectionColor(assessment.section), CircleShape)
                )
            }
            if (day.invoices.size > MAX_DOTS) {
                Text(
                    text = "+${day.invoices.size - MAX_DOTS}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        if (day.reminderCount > 0) {
            Spacer(Modifier.width(2.dp))
            Icon(
                imageVector = Icons.Filled.Notifications,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

/** Kropka statusu faktury w dniu kalendarza: wyraźna, ale trzy mieszczą się w wąskiej kolumnie. */
private val DOT_SIZE = 10.dp
