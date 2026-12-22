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

package com.kgurgul.openksef.buddy.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.kgurgul.openksef.buddy.domain.AccentColor
import com.kgurgul.openksef.buddy.domain.BuddySection
import com.kgurgul.openksef.buddy.domain.DueLabel
import com.kgurgul.openksef.ui.theme.ThemeAccent

fun themeAccent(accent: AccentColor): ThemeAccent =
    when (accent) {
        AccentColor.BLUE -> ThemeAccent.Blue
        AccentColor.TEAL -> ThemeAccent.Teal
        AccentColor.GREEN -> ThemeAccent.Green
        AccentColor.PURPLE -> ThemeAccent.Purple
        AccentColor.PINK -> ThemeAccent.Pink
        AccentColor.ORANGE -> ThemeAccent.Orange
    }

/** Tło i treść elementu w kolorze statusu (awatar, pigułka, licznik). */
@Immutable data class StatusTone(val container: Color, val content: Color)

/** Termin w ciągu tylu dni oznaczamy jako pilny (kolor pomarańczowy). */
const val SOON_DAYS = 3

/**
 * Kolor statusu niezależny od akcentu: czerwony po terminie, pomarańczowy dziś i wkrótce, akcent
 * dla dalszych terminów, bursztynowy do sprawdzenia, zielony dla zapłaconych, szary dla
 * zignorowanych.
 */
@Composable
fun statusTone(section: BuddySection, dueLabel: DueLabel? = null): StatusTone {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    fun tone(light: Pair<Long, Long>, night: Pair<Long, Long>): StatusTone {
        val (container, content) = if (dark) night else light
        return StatusTone(Color(container), Color(content))
    }
    return when (section) {
        BuddySection.OVERDUE -> tone(0xFFFFE1DE to 0xFFB3261E, 0xFF5C1A1A to 0xFFFFB4AB)
        BuddySection.TO_PAY ->
            if (dueLabel.isSoon()) {
                tone(0xFFFFE0C7 to 0xFF9A4500, 0xFF5A2D00 to 0xFFFFB77C)
            } else {
                StatusTone(scheme.primaryContainer, scheme.onPrimaryContainer)
            }
        BuddySection.TO_CHECK -> tone(0xFFFFF0C2 to 0xFF7A5900, 0xFF4D3A00 to 0xFFFFDF8F)
        BuddySection.PAID -> tone(0xFFDDF5E5 to 0xFF1B6B3A, 0xFF143D25 to 0xFF9BDDB2)
        BuddySection.IGNORED -> StatusTone(scheme.surfaceVariant, scheme.onSurfaceVariant)
    }
}

private fun DueLabel?.isSoon(): Boolean =
    this == DueLabel.Today || (this is DueLabel.InDays && days <= SOON_DAYS)
