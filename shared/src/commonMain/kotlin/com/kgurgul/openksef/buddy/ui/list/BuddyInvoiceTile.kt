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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kgurgul.openksef.buddy.domain.BuddySection
import com.kgurgul.openksef.buddy.domain.InvoiceAssessment
import com.kgurgul.openksef.buddy.ui.StatusTone
import com.kgurgul.openksef.buddy.ui.dueLabelText
import com.kgurgul.openksef.buddy.ui.formatAmount
import com.kgurgul.openksef.buddy.ui.formatDate
import com.kgurgul.openksef.buddy.ui.formatDateTime
import com.kgurgul.openksef.buddy.ui.statusText
import com.kgurgul.openksef.buddy.ui.statusTone
import kotlinx.coroutines.launch
import openksef.shared.generated.resources.Res
import openksef.shared.generated.resources.buddy_note_indicator
import openksef.shared.generated.resources.buddy_pill_check
import openksef.shared.generated.resources.buddy_pill_ignored
import openksef.shared.generated.resources.buddy_pill_paid
import openksef.shared.generated.resources.buddy_row_due
import openksef.shared.generated.resources.buddy_row_no_due
import openksef.shared.generated.resources.buddy_swipe_ignore_label
import openksef.shared.generated.resources.buddy_swipe_paid_label
import openksef.shared.generated.resources.buddy_swipe_restore_label
import openksef.shared.generated.resources.buddy_swipe_unpaid_label
import org.jetbrains.compose.resources.stringResource

/** Faktura czeka na decyzję: gest w prawo = zapłacona, w lewo = ignoruj. */
internal val BuddySection.isActive: Boolean
    get() =
        this == BuddySection.OVERDUE || this == BuddySection.TO_PAY || this == BuddySection.TO_CHECK

private enum class SwipeAction {
    MARK_PAID,
    IGNORE,
    RESTORE,
    CLEAR_PAID,
}

/** Akcje gestów dla wiersza: (w prawo, w lewo). */
private fun swipeActionsOf(assessment: InvoiceAssessment): Pair<SwipeAction?, SwipeAction?> =
    when {
        assessment.section.isActive -> SwipeAction.MARK_PAID to SwipeAction.IGNORE
        assessment.section == BuddySection.IGNORED -> SwipeAction.RESTORE to null
        // Tylko oznaczenie zrobione na telefonie; zapłaty z dokumentu nie da się cofnąć gestem.
        assessment.section == BuddySection.PAID && assessment.decision.isMarkedPaid ->
            null to SwipeAction.CLEAR_PAID
        else -> null to null
    }

/**
 * Wiersz z gestami. Na fakturach czekających: w prawo zapłacona, w lewo ignoruj. Na zignorowanych:
 * w prawo przywróć. Na oznaczonych przez Ciebie jako zapłacone: w lewo cofnij oznaczenie. Te same
 * akcje są dostępne dla czytników ekranu.
 */
@Composable
internal fun SwipeableInvoiceRow(assessment: InvoiceAssessment, actions: BuddyListActions) {
    val localId = assessment.localId
    val (rightAction, leftAction) = swipeActionsOf(assessment)
    if (rightAction == null && leftAction == null) {
        InvoiceRow(assessment = assessment, onClick = { actions.onInvoiceClick(localId) })
        return
    }
    fun run(action: SwipeAction) {
        when (action) {
            SwipeAction.MARK_PAID -> actions.onSwipeMarkPaid(localId)
            SwipeAction.IGNORE -> actions.onSwipeIgnore(localId)
            SwipeAction.RESTORE,
            SwipeAction.CLEAR_PAID -> actions.onSwipeRestore(localId)
        }
    }
    val state = rememberSwipeToDismissBoxState()
    val scope = rememberCoroutineScope()
    // Wiersz z nowym stanem (np. po „Cofnij”) zawsze startuje na swoim miejscu.
    LaunchedEffect(assessment.section, assessment.decision) {
        if (state.currentValue != SwipeToDismissBoxValue.Settled) {
            state.snapTo(SwipeToDismissBoxValue.Settled)
        }
    }
    val labels = listOfNotNull(rightAction, leftAction).associateWith { swipeLabel(it) }
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            val action =
                when (state.dismissDirection) {
                    SwipeToDismissBoxValue.StartToEnd -> rightAction
                    SwipeToDismissBoxValue.EndToStart -> leftAction
                    SwipeToDismissBoxValue.Settled -> null
                }
            if (action != null) {
                SwipeBackground(
                    action = action,
                    label = labels.getValue(action),
                    alignEnd = state.dismissDirection == SwipeToDismissBoxValue.EndToStart,
                )
            }
        },
        enableDismissFromStartToEnd = rightAction != null,
        enableDismissFromEndToStart = leftAction != null,
        modifier =
            Modifier.semantics {
                customActions = labels.map { (action, label) ->
                    CustomAccessibilityAction(label) {
                        run(action)
                        true
                    }
                }
            },
        onDismiss = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> rightAction?.let(::run)
                SwipeToDismissBoxValue.EndToStart -> leftAction?.let(::run)
                SwipeToDismissBoxValue.Settled -> Unit
            }
            scope.launch { state.reset() }
        },
    ) {
        InvoiceRow(assessment = assessment, onClick = { actions.onInvoiceClick(localId) })
    }
}

@Composable
private fun swipeLabel(action: SwipeAction): String =
    stringResource(
        when (action) {
            SwipeAction.MARK_PAID -> Res.string.buddy_swipe_paid_label
            SwipeAction.IGNORE -> Res.string.buddy_swipe_ignore_label
            SwipeAction.RESTORE -> Res.string.buddy_swipe_restore_label
            SwipeAction.CLEAR_PAID -> Res.string.buddy_swipe_unpaid_label
        }
    )

@Composable
private fun SwipeBackground(action: SwipeAction, label: String, alignEnd: Boolean) {
    val tone: StatusTone
    val icon: ImageVector
    when (action) {
        SwipeAction.MARK_PAID -> {
            tone = statusTone(BuddySection.PAID)
            icon = Icons.Filled.CheckCircle
        }
        SwipeAction.IGNORE -> {
            tone = statusTone(BuddySection.IGNORED)
            icon = Icons.Filled.VisibilityOff
        }
        SwipeAction.RESTORE,
        SwipeAction.CLEAR_PAID -> {
            tone =
                StatusTone(
                    MaterialTheme.colorScheme.primaryContainer,
                    MaterialTheme.colorScheme.onPrimaryContainer,
                )
            icon = Icons.Filled.Restore
        }
    }
    Box(
        modifier =
            Modifier.fillMaxSize()
                .clip(CardDefaults.elevatedShape)
                .background(tone.container)
                .padding(horizontal = 20.dp),
        contentAlignment = if (alignEnd) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = tone.content)
            Text(
                text = label,
                color = tone.content,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

/**
 * Kafelek faktury: awatar dostawcy w kolorze statusu, kwota, termin w kolorowej pigułce i krótka
 * informacja (powód sprawdzenia albo najbliższe własne przypomnienie).
 */
@Composable
internal fun InvoiceRow(
    assessment: InvoiceAssessment,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val invoice = assessment.invoice
    val tone = statusTone(assessment.section, assessment.dueLabel)
    ElevatedCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        colors =
            CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SellerAvatar(name = invoice.sellerName, tone = tone)
            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = invoice.sellerName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${invoice.invoiceNumber} · ${dueText(assessment)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                InfoLine(assessment, tone)
                val note = assessment.decision.note
                if (note.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.AutoMirrored.Filled.StickyNote2,
                            contentDescription = stringResource(Res.string.buddy_note_indicator),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = note.lineSequence().first(),
                            style = MaterialTheme.typography.bodySmall,
                            fontStyle = FontStyle.Italic,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatAmount(invoice.grossAmount, invoice.currency),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                StatusPill(text = pillText(assessment), tone = tone)
            }
        }
    }
}

@Composable
private fun InfoLine(assessment: InvoiceAssessment, tone: StatusTone) {
    val nextCustom = assessment.nextCustomReminder
    when {
        assessment.section == BuddySection.TO_CHECK ->
            Text(
                text = statusText(assessment),
                style = MaterialTheme.typography.bodySmall,
                color = tone.content,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        nextCustom != null && assessment.section.isActive ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Alarm,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = formatDateTime(nextCustom),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        assessment.section == BuddySection.PAID || assessment.section == BuddySection.IGNORED ->
            Text(
                text = statusText(assessment),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
    }
}

@Composable
private fun dueText(assessment: InvoiceAssessment): String {
    val date = assessment.reminderBaseDate
    return if (date != null) {
        stringResource(Res.string.buddy_row_due, formatDate(date))
    } else {
        stringResource(Res.string.buddy_row_no_due)
    }
}

@Composable
private fun pillText(assessment: InvoiceAssessment): String {
    val label = assessment.dueLabel
    return when (assessment.section) {
        BuddySection.OVERDUE,
        BuddySection.TO_PAY ->
            if (label != null) dueLabelText(label) else stringResource(Res.string.buddy_pill_check)
        BuddySection.TO_CHECK -> stringResource(Res.string.buddy_pill_check)
        BuddySection.PAID -> stringResource(Res.string.buddy_pill_paid)
        BuddySection.IGNORED -> stringResource(Res.string.buddy_pill_ignored)
    }
}

@Composable
internal fun StatusPill(text: String, tone: StatusTone, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = tone.content,
        maxLines = 1,
        modifier =
            modifier
                .padding(top = 4.dp)
                .clip(RoundedCornerShape(50))
                .background(tone.container)
                .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

@Composable
private fun SellerAvatar(name: String, tone: StatusTone) {
    Box(
        modifier = Modifier.size(42.dp).clip(CircleShape).background(tone.container),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initialOf(name),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = tone.content,
        )
    }
}

/** Pierwsza litera nazwy dostawcy, np. „B” dla „Biuro Rachunkowe”. */
internal fun initialOf(name: String): String =
    name.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?"
