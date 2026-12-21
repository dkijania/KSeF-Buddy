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

package com.kgurgul.openksef.buddy.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.datetime.LocalTime

/** Jak często przypominać o fakturze po terminie. */
enum class OverdueRepeat(val everyDays: Int?) {
    DAILY(1),
    EVERY_3_DAYS(3),
    WEEKLY(7),
    OFF(null),
}

/**
 * Reguły automatycznych przypomnień (założenia projektowe, nie wymagania MF). Godzina jest czasem
 * polskim. Własne przypomnienia faktury działają niezależnie od tych reguł.
 *
 * @property enabled główny wyłącznik przypomnień automatycznych
 * @property daysBefore ile dni przed terminem przypominać, wartości z [DAYS_BEFORE_OPTIONS]
 * @property remindToCheck czy faktury „do sprawdzenia” z terminem też dostają przypomnienia
 */
data class ReminderSettings(
    val enabled: Boolean = true,
    val time: LocalTime = DEFAULT_TIME,
    val daysBefore: Set<Int> = DEFAULT_DAYS_BEFORE,
    val onDueDay: Boolean = true,
    val overdueRepeat: OverdueRepeat = OverdueRepeat.DAILY,
    val remindToCheck: Boolean = true,
) {
    companion object {
        val DEFAULT_TIME = LocalTime(hour = 9, minute = 0)
        val DEFAULT_DAYS_BEFORE = setOf(7, 3, 1)
        val DAYS_BEFORE_OPTIONS = listOf(14, 7, 3, 2, 1)
    }
}

/** Ustawienia przypomnień. Etap 3 zastąpi pamięć trwałym zapisem za tym samym interfejsem. */
interface ReminderSettingsStore {
    /** Ustawienia do UI; przed pierwszym odczytem z dysku może to być wartość domyślna. */
    val settings: StateFlow<ReminderSettings>

    /** Aktualne zapisane ustawienia, do pracy w tle. */
    suspend fun current(): ReminderSettings = settings.value

    suspend fun update(transform: (ReminderSettings) -> ReminderSettings)
}

class InMemoryReminderSettingsStore(initial: ReminderSettings = ReminderSettings()) :
    ReminderSettingsStore {

    private val _settings = MutableStateFlow(initial)
    override val settings: StateFlow<ReminderSettings> = _settings

    override suspend fun update(transform: (ReminderSettings) -> ReminderSettings) {
        _settings.update(transform)
    }
}
