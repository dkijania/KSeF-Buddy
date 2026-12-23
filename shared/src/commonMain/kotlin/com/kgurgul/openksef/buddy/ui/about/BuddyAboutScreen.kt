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

package com.kgurgul.openksef.buddy.ui.about

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kgurgul.openksef.buddy.data.BuddyEnvironment
import com.kgurgul.openksef.buddy.domain.AuditEntry
import com.kgurgul.openksef.buddy.domain.AuditEvent
import com.kgurgul.openksef.buddy.domain.BuddyCalendar
import com.kgurgul.openksef.buddy.domain.BuddyDiagnostics
import com.kgurgul.openksef.buddy.domain.SyncProblem
import com.kgurgul.openksef.buddy.ui.BuddyTopBar
import com.kgurgul.openksef.buddy.ui.formatDateTime
import com.kgurgul.openksef.common.ObserveAsEvents
import com.kgurgul.openksef.ui.components.BackNavigationIconButton
import kotlinx.datetime.toLocalDateTime
import openksef.shared.generated.resources.Res
import openksef.shared.generated.resources.buddy_about_audit_empty
import openksef.shared.generated.resources.buddy_about_audit_title
import openksef.shared.generated.resources.buddy_about_copied
import openksef.shared.generated.resources.buddy_about_copy
import openksef.shared.generated.resources.buddy_about_diagnostics_hint
import openksef.shared.generated.resources.buddy_about_diagnostics_title
import openksef.shared.generated.resources.buddy_about_license_body
import openksef.shared.generated.resources.buddy_about_license_full
import openksef.shared.generated.resources.buddy_about_license_hide
import openksef.shared.generated.resources.buddy_about_license_show
import openksef.shared.generated.resources.buddy_about_license_title
import openksef.shared.generated.resources.buddy_about_mode_auto
import openksef.shared.generated.resources.buddy_about_mode_on_open
import openksef.shared.generated.resources.buddy_about_never
import openksef.shared.generated.resources.buddy_about_no
import openksef.shared.generated.resources.buddy_about_no_profile
import openksef.shared.generated.resources.buddy_about_row_environment
import openksef.shared.generated.resources.buddy_about_row_failed
import openksef.shared.generated.resources.buddy_about_row_invoices
import openksef.shared.generated.resources.buddy_about_row_last_attempt
import openksef.shared.generated.resources.buddy_about_row_last_failure
import openksef.shared.generated.resources.buddy_about_row_last_success
import openksef.shared.generated.resources.buddy_about_row_mode
import openksef.shared.generated.resources.buddy_about_row_notifications
import openksef.shared.generated.resources.buddy_about_row_pending
import openksef.shared.generated.resources.buddy_about_row_platform
import openksef.shared.generated.resources.buddy_about_row_problem
import openksef.shared.generated.resources.buddy_about_row_versions
import openksef.shared.generated.resources.buddy_about_tagline
import openksef.shared.generated.resources.buddy_about_title
import openksef.shared.generated.resources.buddy_about_version
import openksef.shared.generated.resources.buddy_about_yes
import openksef.shared.generated.resources.buddy_audit_auth_required
import openksef.shared.generated.resources.buddy_audit_background_skipped
import openksef.shared.generated.resources.buddy_audit_cursor_advanced
import openksef.shared.generated.resources.buddy_audit_data_deleted
import openksef.shared.generated.resources.buddy_audit_document_failed
import openksef.shared.generated.resources.buddy_audit_document_unreadable
import openksef.shared.generated.resources.buddy_audit_documents_deferred
import openksef.shared.generated.resources.buddy_audit_documents_loaded
import openksef.shared.generated.resources.buddy_audit_error
import openksef.shared.generated.resources.buddy_audit_forbidden
import openksef.shared.generated.resources.buddy_audit_history_requested
import openksef.shared.generated.resources.buddy_audit_logged_out
import openksef.shared.generated.resources.buddy_audit_metadata_page
import openksef.shared.generated.resources.buddy_audit_network_error
import openksef.shared.generated.resources.buddy_audit_no_progress
import openksef.shared.generated.resources.buddy_audit_profile_changed
import openksef.shared.generated.resources.buddy_audit_rate_limited
import openksef.shared.generated.resources.buddy_audit_server_error
import openksef.shared.generated.resources.buddy_audit_session_opened
import openksef.shared.generated.resources.buddy_audit_sync_finished
import openksef.shared.generated.resources.buddy_audit_sync_incomplete
import openksef.shared.generated.resources.buddy_audit_sync_started
import openksef.shared.generated.resources.buddy_audit_window_restarted
import openksef.shared.generated.resources.buddy_logo
import openksef.shared.generated.resources.buddy_profile_env_demo
import openksef.shared.generated.resources.buddy_profile_env_ksef_demo
import openksef.shared.generated.resources.buddy_profile_env_production
import openksef.shared.generated.resources.buddy_profile_env_test
import openksef.shared.generated.resources.buddy_sync_problem_documents
import openksef.shared.generated.resources.buddy_sync_problem_forbidden
import openksef.shared.generated.resources.buddy_sync_problem_incomplete
import openksef.shared.generated.resources.buddy_sync_problem_network
import openksef.shared.generated.resources.buddy_sync_problem_no_progress
import openksef.shared.generated.resources.buddy_sync_problem_rate_limited
import openksef.shared.generated.resources.buddy_sync_problem_reconnect
import openksef.shared.generated.resources.buddy_sync_problem_server
import openksef.shared.generated.resources.buddy_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun BuddyAboutScreen(viewModel: BuddyAboutViewModel, onNavigateBack: () -> Unit) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    @Suppress("DEPRECATION") val clipboard = LocalClipboardManager.current
    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is BuddyAboutEvent.CopyReport -> {
                clipboard.setText(AnnotatedString(event.report))
                snackbarHostState.showSnackbar(getString(Res.string.buddy_about_copied))
            }
        }
    }
    BuddyAboutScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onNavigateBack = onNavigateBack,
        onLicenseToggle = viewModel::onLicenseToggle,
        onCopyReportClick = viewModel::onCopyReportClick,
    )
}

@Composable
fun BuddyAboutScreen(
    uiState: BuddyAboutUiState,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    onLicenseToggle: () -> Unit,
    onCopyReportClick: () -> Unit,
) {
    val diagnostics = uiState.diagnostics
    Scaffold(
        topBar = {
            BuddyTopBar(
                title = stringResource(Res.string.buddy_about_title),
                navigationIcon = { BackNavigationIconButton(onClick = onNavigateBack) },
                showAbout = false,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") { AppHeader(diagnostics) }
            item(key = "license") {
                AboutCard(stringResource(Res.string.buddy_about_license_title)) {
                    Text(
                        stringResource(Res.string.buddy_about_license_body),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TextButton(onClick = onLicenseToggle) {
                        Text(
                            stringResource(
                                if (uiState.showLicense) Res.string.buddy_about_license_hide
                                else Res.string.buddy_about_license_show
                            )
                        )
                    }
                    if (uiState.showLicense) {
                        Text(
                            stringResource(Res.string.buddy_about_license_full),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item(key = "diagnostics") {
                AboutCard(stringResource(Res.string.buddy_about_diagnostics_title)) {
                    Text(
                        stringResource(Res.string.buddy_about_diagnostics_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    DiagnosticsRows(diagnostics)
                    OutlinedButton(
                        onClick = onCopyReportClick,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null)
                        Text(
                            stringResource(Res.string.buddy_about_copy),
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
            item(key = "audit-title") {
                Text(
                    stringResource(Res.string.buddy_about_audit_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (diagnostics.audit.isEmpty()) {
                item(key = "audit-empty") {
                    Text(
                        stringResource(Res.string.buddy_about_audit_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(
                diagnostics.audit.take(AUDIT_VISIBLE),
                key = { "${it.at}-${it.event}-${it.hashCode()}" },
            ) {
                AuditRow(it)
            }
        }
    }
}

private const val AUDIT_VISIBLE = 100

@Composable
private fun AppHeader(diagnostics: BuddyDiagnostics) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(
            painter = painterResource(Res.drawable.buddy_logo),
            contentDescription = null,
            modifier = Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)),
        )
        Column(Modifier.padding(start = 16.dp)) {
            Text(
                stringResource(Res.string.buddy_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                stringResource(
                    Res.string.buddy_about_version,
                    diagnostics.appInfo.versionName,
                    diagnostics.appInfo.buildType,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(Res.string.buddy_about_tagline),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DiagnosticsRows(d: BuddyDiagnostics) {
    val never = stringResource(Res.string.buddy_about_never)
    val formatted =
        listOf(d.sync.lastSuccessAt, d.sync.lastAttemptAt, d.sync.lastFailureAt).map { at ->
            at?.let { formatDateTime(it.toLocalDateTime(BuddyCalendar.WARSAW)) } ?: never
        }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        InfoRow(Res.string.buddy_about_row_platform, d.appInfo.platform)
        InfoRow(Res.string.buddy_about_row_environment, environmentText(d.environment))
        InfoRow(
            Res.string.buddy_about_row_mode,
            stringResource(
                if (d.automaticSync) Res.string.buddy_about_mode_auto
                else Res.string.buddy_about_mode_on_open
            ),
        )
        InfoRow(Res.string.buddy_about_row_last_success, formatted[0])
        InfoRow(Res.string.buddy_about_row_last_attempt, formatted[1])
        InfoRow(Res.string.buddy_about_row_last_failure, formatted[2])
        InfoRow(
            Res.string.buddy_about_row_problem,
            d.sync.problem?.let { stringResource(syncProblemText(it)) } ?: "—",
        )
        InfoRow(Res.string.buddy_about_row_invoices, d.invoiceCount.toString())
        InfoRow(Res.string.buddy_about_row_pending, d.pendingDocuments.toString())
        InfoRow(
            Res.string.buddy_about_row_failed,
            "${d.failedDocuments} / ${d.unsupportedDocuments}",
        )
        InfoRow(
            Res.string.buddy_about_row_notifications,
            stringResource(
                if (d.notificationsAllowed) Res.string.buddy_about_yes
                else Res.string.buddy_about_no
            ),
        )
        InfoRow(
            Res.string.buddy_about_row_versions,
            "DB v${BuddyDiagnostics.DATABASE_VERSION}, FA v${BuddyDiagnostics.PARSER_VERSION}",
        )
    }
}

@Composable
private fun InfoRow(label: StringResource, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun AuditRow(entry: AuditEntry) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val local = entry.at.toLocalDateTime(BuddyCalendar.WARSAW)
            Text(
                // Sekundy pomagają odtworzyć kolejność zdarzeń jednego przebiegu.
                formatDateTime(local) + ":" + local.second.toString().padStart(2, '0'),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 8.dp),
            )
            val label = stringResource(auditEventText(entry.event))
            Text(
                buildString {
                    append(label)
                    entry.count?.let { append(" · ").append(it) }
                    entry.code?.let { append(" · HTTP ").append(it) }
                },
                style = MaterialTheme.typography.bodySmall,
                color =
                    if (entry.event.isError) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurface,
            )
        }
        HorizontalDivider(
            Modifier.padding(top = 6.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
    }
}

private val AuditEvent.isError: Boolean
    get() =
        when (this) {
            AuditEvent.SYNC_INCOMPLETE,
            AuditEvent.RATE_LIMITED,
            AuditEvent.NETWORK_ERROR,
            AuditEvent.SERVER_ERROR,
            AuditEvent.AUTH_REQUIRED,
            AuditEvent.FORBIDDEN,
            AuditEvent.NO_PROGRESS,
            AuditEvent.DOCUMENT_FAILED,
            AuditEvent.DOCUMENT_UNREADABLE,
            AuditEvent.ERROR -> true
            else -> false
        }

@Composable
private fun AboutCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors =
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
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
private fun environmentText(environment: BuddyEnvironment?): String =
    stringResource(
        when (environment) {
            null -> Res.string.buddy_about_no_profile
            BuddyEnvironment.DEMO -> Res.string.buddy_profile_env_demo
            BuddyEnvironment.TEST -> Res.string.buddy_profile_env_test
            BuddyEnvironment.KSEF_DEMO -> Res.string.buddy_profile_env_ksef_demo
            BuddyEnvironment.PRODUCTION -> Res.string.buddy_profile_env_production
        }
    )

internal fun syncProblemText(problem: SyncProblem): StringResource =
    when (problem) {
        SyncProblem.NEEDS_RECONNECT -> Res.string.buddy_sync_problem_reconnect
        SyncProblem.FORBIDDEN -> Res.string.buddy_sync_problem_forbidden
        SyncProblem.RATE_LIMITED -> Res.string.buddy_sync_problem_rate_limited
        SyncProblem.NETWORK -> Res.string.buddy_sync_problem_network
        SyncProblem.SERVER -> Res.string.buddy_sync_problem_server
        SyncProblem.INCOMPLETE -> Res.string.buddy_sync_problem_incomplete
        SyncProblem.NO_PROGRESS -> Res.string.buddy_sync_problem_no_progress
        SyncProblem.DOCUMENTS_FAILED -> Res.string.buddy_sync_problem_documents
    }

private fun auditEventText(event: AuditEvent): StringResource =
    when (event) {
        AuditEvent.SYNC_STARTED -> Res.string.buddy_audit_sync_started
        AuditEvent.SESSION_OPENED -> Res.string.buddy_audit_session_opened
        AuditEvent.METADATA_PAGE -> Res.string.buddy_audit_metadata_page
        AuditEvent.WINDOW_RESTARTED -> Res.string.buddy_audit_window_restarted
        AuditEvent.CURSOR_ADVANCED -> Res.string.buddy_audit_cursor_advanced
        AuditEvent.DOCUMENTS_LOADED -> Res.string.buddy_audit_documents_loaded
        AuditEvent.DOCUMENTS_DEFERRED -> Res.string.buddy_audit_documents_deferred
        AuditEvent.DOCUMENT_UNREADABLE -> Res.string.buddy_audit_document_unreadable
        AuditEvent.DOCUMENT_FAILED -> Res.string.buddy_audit_document_failed
        AuditEvent.SYNC_FINISHED -> Res.string.buddy_audit_sync_finished
        AuditEvent.SYNC_INCOMPLETE -> Res.string.buddy_audit_sync_incomplete
        AuditEvent.RATE_LIMITED -> Res.string.buddy_audit_rate_limited
        AuditEvent.NETWORK_ERROR -> Res.string.buddy_audit_network_error
        AuditEvent.SERVER_ERROR -> Res.string.buddy_audit_server_error
        AuditEvent.AUTH_REQUIRED -> Res.string.buddy_audit_auth_required
        AuditEvent.FORBIDDEN -> Res.string.buddy_audit_forbidden
        AuditEvent.NO_PROGRESS -> Res.string.buddy_audit_no_progress
        AuditEvent.PROFILE_CHANGED -> Res.string.buddy_audit_profile_changed
        AuditEvent.BACKGROUND_SKIPPED -> Res.string.buddy_audit_background_skipped
        AuditEvent.HISTORY_REQUESTED -> Res.string.buddy_audit_history_requested
        AuditEvent.DATA_DELETED -> Res.string.buddy_audit_data_deleted
        AuditEvent.LOGGED_OUT -> Res.string.buddy_audit_logged_out
        AuditEvent.ERROR -> Res.string.buddy_audit_error
    }
