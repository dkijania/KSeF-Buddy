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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kgurgul.openksef.buddy.data.BuddyInvoiceStore
import com.kgurgul.openksef.buddy.data.BuddyProfileProvider
import com.kgurgul.openksef.buddy.domain.BuddyAppInfo
import com.kgurgul.openksef.buddy.domain.BuddyAppearanceStore
import com.kgurgul.openksef.buddy.domain.BuddyAuditLog
import com.kgurgul.openksef.buddy.domain.BuddyDiagnostics
import com.kgurgul.openksef.buddy.domain.BuddyNotifier
import com.kgurgul.openksef.buddy.domain.BuddySyncStateStore
import com.kgurgul.openksef.buddy.domain.DocumentStatus
import com.kgurgul.openksef.buddy.domain.StoredInvoice
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BuddyAboutUiState(
    val diagnostics: BuddyDiagnostics = BuddyDiagnostics(),
    val showLicense: Boolean = false,
)

sealed interface BuddyAboutEvent {
    /** Raport diagnostyczny do schowka (bez danych faktur). */
    data class CopyReport(val report: String) : BuddyAboutEvent
}

class BuddyAboutViewModel(
    private val appInfo: BuddyAppInfo,
    private val profiles: BuddyProfileProvider,
    syncStateStore: BuddySyncStateStore,
    audit: BuddyAuditLog,
    store: BuddyInvoiceStore,
    appearanceStore: BuddyAppearanceStore,
    private val notifier: BuddyNotifier,
) : ViewModel() {

    private val showLicense = MutableStateFlow(false)
    private val invoices: Flow<List<StoredInvoice>> = store.invoices.catch { emit(emptyList()) }
    private val auditEntries = audit.entries.catch { emit(emptyList()) }

    private val diagnostics: Flow<BuddyDiagnostics> =
        combine(
            syncStateStore.state,
            invoices,
            auditEntries,
            appearanceStore.appearance,
            profiles.profiles,
        ) { sync, stored, entries, appearance, profile ->
            fun count(status: DocumentStatus) = stored.count { it.invoice.documentStatus == status }
            BuddyDiagnostics(
                appInfo = appInfo,
                environment = profile?.environment,
                sync = sync,
                invoiceCount = stored.size,
                pendingDocuments = count(DocumentStatus.PENDING),
                failedDocuments = count(DocumentStatus.FETCH_FAILED),
                unsupportedDocuments = count(DocumentStatus.UNSUPPORTED),
                automaticSync = appearance.automaticSync,
                notificationsAllowed = notifier.canPostNotifications(),
                audit = entries,
            )
        }

    val uiState: StateFlow<BuddyAboutUiState> =
        combine(diagnostics, showLicense) { diagnostics, license ->
                BuddyAboutUiState(diagnostics = diagnostics, showLicense = license)
            }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                BuddyAboutUiState(BuddyDiagnostics(appInfo = appInfo)),
            )

    private val eventChannel = Channel<BuddyAboutEvent>(Channel.BUFFERED)
    val events: Flow<BuddyAboutEvent> = eventChannel.receiveAsFlow()

    fun onLicenseToggle() {
        showLicense.value = !showLicense.value
    }

    fun onCopyReportClick() {
        viewModelScope.launch {
            eventChannel.send(BuddyAboutEvent.CopyReport(uiState.value.diagnostics.toReport()))
        }
    }
}
