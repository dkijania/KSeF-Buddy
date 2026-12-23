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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kgurgul.openksef.buddy.domain.BuddyCalendar
import com.kgurgul.openksef.buddy.domain.SyncProblem
import com.kgurgul.openksef.buddy.ui.about.syncProblemText
import com.kgurgul.openksef.buddy.ui.formatDate
import com.kgurgul.openksef.buddy.ui.formatDateTime
import com.kgurgul.openksef.buddy.ui.formatTime
import kotlinx.datetime.toLocalDateTime
import openksef.shared.generated.resources.Res
import openksef.shared.generated.resources.buddy_data_stale
import openksef.shared.generated.resources.buddy_initial_review_body
import openksef.shared.generated.resources.buddy_initial_review_confirm
import openksef.shared.generated.resources.buddy_initial_review_title
import openksef.shared.generated.resources.buddy_last_refresh
import openksef.shared.generated.resources.buddy_last_refresh_never
import openksef.shared.generated.resources.buddy_sync_documents_next
import openksef.shared.generated.resources.buddy_sync_documents_progress
import openksef.shared.generated.resources.buddy_sync_documents_running
import openksef.shared.generated.resources.buddy_sync_documents_waiting
import openksef.shared.generated.resources.buddy_sync_extend_history
import openksef.shared.generated.resources.buddy_sync_last_attempt
import openksef.shared.generated.resources.buddy_sync_missing_due
import openksef.shared.generated.resources.buddy_sync_reconnect
import openksef.shared.generated.resources.buddy_sync_refresh
import org.jetbrains.compose.resources.stringResource

/**
 * Stan odświeżania: ostatni sukces i, osobno, ostatnia próba; problem z KSeF, kolejka dokumentów
 * oraz faktury bez terminu.
 */
@Composable
internal fun SyncStatus(uiState: BuddyListUiState, actions: BuddyListActions) {
    val problem = uiState.syncProblem
    val needsAction = problem == SyncProblem.NEEDS_RECONNECT || problem == SyncProblem.FORBIDDEN
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val lastSuccess = uiState.lastRefreshAt
        Text(
            text =
                if (lastSuccess == null) {
                    stringResource(Res.string.buddy_last_refresh_never)
                } else {
                    stringResource(
                        Res.string.buddy_last_refresh,
                        formatDateTime(lastSuccess.toLocalDateTime(BuddyCalendar.WARSAW)),
                    )
                },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val lastAttempt = uiState.lastAttemptAt
        if (lastAttempt != null && lastAttempt != lastSuccess) {
            Text(
                text =
                    stringResource(
                        Res.string.buddy_sync_last_attempt,
                        formatDateTime(lastAttempt.toLocalDateTime(BuddyCalendar.WARSAW)),
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (uiState.isDataStale) {
            Text(
                text = stringResource(Res.string.buddy_data_stale),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (problem != null && !needsAction) {
            Text(
                text = stringResource(syncProblemText(problem)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (uiState.pendingDocuments > 0) {
            DocumentsProgress(uiState)
        }
        if (uiState.missingDueDates > 0) {
            Text(
                text = stringResource(Res.string.buddy_sync_missing_due, uiState.missingDueDates),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!uiState.isSampleData) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = actions.onRepeatImportClick, enabled = !uiState.isImporting) {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                    Text(
                        stringResource(Res.string.buddy_sync_refresh),
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
                val historyFrom = uiState.historyFrom
                if (historyFrom != null) {
                    TextButton(
                        onClick = actions.onExtendHistoryClick,
                        enabled = !uiState.isImporting,
                    ) {
                        Icon(Icons.Filled.History, contentDescription = null)
                        Text(
                            stringResource(
                                Res.string.buddy_sync_extend_history,
                                formatDate(historyFrom.toLocalDateTime(BuddyCalendar.WARSAW).date),
                            ),
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Token wygasł, został cofnięty albo nie ma uprawnień: synchronizacja czeka na użytkowniczkę. */
@Composable
internal fun ReconnectCard(problem: SyncProblem, onReconnectClick: () -> Unit) {
    Card(
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(
                text = stringResource(syncProblemText(problem)),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Button(onClick = onReconnectClick, modifier = Modifier.padding(top = 8.dp)) {
                Text(stringResource(Res.string.buddy_sync_reconnect))
            }
        }
    }
}

/** Po pierwszym imporcie: przypomnienia czekają, aż użytkowniczka przejrzy listę. */
@Composable
internal fun InitialReviewCard(onConfirmClick: () -> Unit) {
    Card(
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            )
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(
                text = stringResource(Res.string.buddy_initial_review_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(Res.string.buddy_initial_review_body),
                style = MaterialTheme.typography.bodySmall,
            )
            Button(onClick = onConfirmClick, modifier = Modifier.padding(top = 8.dp)) {
                Text(stringResource(Res.string.buddy_initial_review_confirm))
            }
        }
    }
}

/**
 * Postęp pobierania treści faktur: „X z Y” i pasek. Metadane (kontrahent, kwota) są od razu, a
 * termin płatności jest tylko w treści, którą KSeF wydaje najwyżej 64 sztuki na godzinę.
 */
@Composable
private fun DocumentsProgress(uiState: BuddyListUiState) {
    val total = uiState.documentsTotal.coerceAtLeast(uiState.pendingDocuments)
    val loaded = total - uiState.pendingDocuments
    Spacer(Modifier.height(4.dp))
    Text(
        text = stringResource(Res.string.buddy_sync_documents_progress, loaded, total),
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
    )
    LinearProgressIndicator(
        progress = { if (total == 0) 0f else loaded.toFloat() / total },
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    )
    val next = uiState.nextDocumentsAt
    Text(
        text =
            when {
                next != null ->
                    stringResource(
                        Res.string.buddy_sync_documents_next,
                        formatTime(next.toLocalDateTime(BuddyCalendar.WARSAW).time),
                    )
                uiState.isImporting -> stringResource(Res.string.buddy_sync_documents_running)
                else -> stringResource(Res.string.buddy_sync_documents_waiting)
            },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(4.dp))
}
