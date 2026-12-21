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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kgurgul.openksef.buddy.data.BuddyStorageUnavailableException
import com.kgurgul.openksef.buddy.domain.BuddyCalendar
import com.kgurgul.openksef.buddy.domain.BuddyReminder
import com.kgurgul.openksef.buddy.domain.InvoiceAssessment
import com.kgurgul.openksef.buddy.domain.ObserveBuddyInvoicesInteractor
import com.kgurgul.openksef.buddy.domain.OverdueRepeat
import com.kgurgul.openksef.buddy.domain.ReminderPlanner
import com.kgurgul.openksef.buddy.domain.ReminderSettings
import com.kgurgul.openksef.buddy.domain.ReminderSettingsStore
import com.kgurgul.openksef.buddy.domain.emptyWhenStorageUnavailable
import com.kgurgul.openksef.domain.observe
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalTime

/** Najbliższe przypomnienie z fakturą, której dotyczy. */
data class UpcomingReminderUi(val reminder: BuddyReminder, val assessment: InvoiceAssessment)

/** @property upcoming najbliższe przypomnienia według bieżących ustawień, od najwcześniejszego */
data class BuddyReminderSettingsUiState(
    val isLoading: Boolean = true,
    val settings: ReminderSettings = ReminderSettings(),
    val upcoming: List<UpcomingReminderUi> = emptyList(),
)

class BuddyReminderSettingsViewModel(
    observeBuddyInvoicesInteractor: ObserveBuddyInvoicesInteractor,
    private val settingsStore: ReminderSettingsStore,
    private val planner: ReminderPlanner,
    private val calendar: BuddyCalendar,
) : ViewModel() {

    val uiState: StateFlow<BuddyReminderSettingsUiState> =
        combine(
                observeBuddyInvoicesInteractor.observe().emptyWhenStorageUnavailable(),
                settingsStore.settings,
            ) { assessments, settings ->
                val byId = assessments.associateBy { it.localId }
                BuddyReminderSettingsUiState(
                    isLoading = false,
                    settings = settings,
                    upcoming =
                        planner
                            .upcoming(
                                assessments,
                                settings,
                                calendar.nowLocal(),
                                horizonDays = PREVIEW_HORIZON_DAYS,
                            )
                            .take(PREVIEW_LIMIT)
                            .mapNotNull { reminder ->
                                byId[reminder.localId]?.let { UpcomingReminderUi(reminder, it) }
                            },
                )
            }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                BuddyReminderSettingsUiState(),
            )

    fun onEnabledChange(enabled: Boolean) = update { it.copy(enabled = enabled) }

    fun onTimeSelected(time: LocalTime) = update { it.copy(time = time) }

    /** Włącza albo wyłącza przypomnienie [days] dni przed terminem. */
    fun onDayBeforeClick(days: Int) = update {
        val current = it.daysBefore
        it.copy(daysBefore = if (days in current) current - days else current + days)
    }

    fun onDueDayChange(enabled: Boolean) = update { it.copy(onDueDay = enabled) }

    fun onOverdueRepeatSelected(repeat: OverdueRepeat) = update { it.copy(overdueRepeat = repeat) }

    fun onRemindToCheckChange(enabled: Boolean) = update { it.copy(remindToCheck = enabled) }

    fun onRestoreDefaultsClick() = update { ReminderSettings() }

    private fun update(transform: (ReminderSettings) -> ReminderSettings) {
        viewModelScope.launch {
            // Bez klucza nie da się przypisać ustawień do profilu; lista pokazuje wtedy stan błędu.
            try {
                settingsStore.update(transform)
            } catch (_: BuddyStorageUnavailableException) {}
        }
    }

    companion object {
        const val PREVIEW_HORIZON_DAYS = 31
        const val PREVIEW_LIMIT = 10
    }
}
