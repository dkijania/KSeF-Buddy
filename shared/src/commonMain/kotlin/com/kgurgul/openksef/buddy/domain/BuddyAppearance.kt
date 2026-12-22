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

/** Jasny, ciemny albo zgodny z ustawieniem telefonu. */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

/** Kolor akcentu aplikacji wybierany w profilu. */
enum class AccentColor {
    BLUE,
    TEAL,
    GREEN,
    PURPLE,
    PINK,
    ORANGE,
}

/** Jak pokazać faktury na pierwszej zakładce. */
enum class BuddyViewMode {
    LIST,
    CALENDAR,
}

/**
 * Wygląd i sposób zwracania się do użytkowniczki. Dotyczy telefonu, nie profilu KSeF, i nie zawiera
 * danych faktur.
 *
 * @property name imię lub pseudonim do powitania; pusty, gdy nie podano
 * @property automaticSync praca w tle może sama łączyć się z KSeF zapamiętanym tokenem; inaczej
 *   dane odświeżają się po otwarciu aplikacji
 * @property viewMode lista albo kalendarz; zapamiętany wybór, także z ekranu powitalnego
 * @property calendarRange zakres kalendarza (tydzień, dwa tygodnie, miesiąc)
 * @property welcomeDone ekran powitalny już przejrzany (imię i widok wybrane albo pominięte)
 */
data class BuddyAppearance(
    val name: String = "",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accent: AccentColor = AccentColor.BLUE,
    val automaticSync: Boolean = false,
    val viewMode: BuddyViewMode = BuddyViewMode.LIST,
    val calendarRange: CalendarRange = CalendarRange.MONTH,
    val welcomeDone: Boolean = false,
) {
    companion object {
        const val MAX_NAME_LENGTH = 30

        /** Usuwa znaki sterujące i nadmiarowe spacje, przycina do [MAX_NAME_LENGTH]. */
        fun cleanName(raw: String): String {
            val result = StringBuilder()
            for (char in raw) {
                if (char.isISOControl()) continue
                val isSpace = char.isWhitespace()
                // Bez spacji na początku i bez kilku spacji z rzędu.
                if (isSpace && (result.isEmpty() || result.last() == ' ')) continue
                result.append(if (isSpace) ' ' else char)
                if (result.length == MAX_NAME_LENGTH) break
            }
            return result.toString()
        }
    }
}

interface BuddyAppearanceStore {
    /** Do UI; przed odczytem pliku to wartość domyślna. */
    val appearance: StateFlow<BuddyAppearance>

    /** Zapisany wygląd, po odczycie pliku (np. decyzja o ekranie powitalnym). */
    suspend fun current(): BuddyAppearance = appearance.value

    suspend fun update(transform: (BuddyAppearance) -> BuddyAppearance)

    suspend fun reset() = update { BuddyAppearance() }
}

class InMemoryBuddyAppearanceStore(initial: BuddyAppearance = BuddyAppearance()) :
    BuddyAppearanceStore {
    private val state = MutableStateFlow(initial)
    override val appearance: StateFlow<BuddyAppearance> = state

    override suspend fun update(transform: (BuddyAppearance) -> BuddyAppearance) {
        state.update(transform)
    }
}
