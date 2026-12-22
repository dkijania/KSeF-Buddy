/*
 * Copyright KG Soft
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

package com.kgurgul.openksef.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color

/** Kolory akcentu dla jednego trybu (jasny albo ciemny). */
data class AccentTones(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
)

/** Akcent w obu trybach. Pozostałe kolory schematu (tła, błędy) się nie zmieniają. */
data class ThemeAccent(val light: AccentTones, val dark: AccentTones) {
    companion object {
        // Stonowane odcienie (mniejsze nasycenie), łagodniejsze dla oka niż pełne kolory Material.
        val Blue =
            ThemeAccent(
                light = tones(0xFF4A6FA5, 0xFFFFFFFF, 0xFFDCE6F5, 0xFF14304F),
                dark = tones(0xFFA9C2E6, 0xFF16304F, 0xFF2E4566, 0xFFDCE6F5),
            )
        val Teal =
            ThemeAccent(
                light = tones(0xFF3E7C80, 0xFFFFFFFF, 0xFFD3ECEC, 0xFF0E3436),
                dark = tones(0xFF9CCFD1, 0xFF0E3436, 0xFF2B4E50, 0xFFD3ECEC),
            )
        val Green =
            ThemeAccent(
                light = tones(0xFF4C7D5E, 0xFFFFFFFF, 0xFFD8EBDD, 0xFF143420),
                dark = tones(0xFFA9CDB3, 0xFF143420, 0xFF2F4B38, 0xFFD8EBDD),
            )
        val Purple =
            ThemeAccent(
                light = tones(0xFF73639E, 0xFFFFFFFF, 0xFFE6E0F3, 0xFF2A2045),
                dark = tones(0xFFC7BCE3, 0xFF2A2045, 0xFF463C63, 0xFFE6E0F3),
            )
        val Pink =
            ThemeAccent(
                light = tones(0xFF9C5874, 0xFFFFFFFF, 0xFFF5DEE6, 0xFF3D1828),
                dark = tones(0xFFE3B2C4, 0xFF3D1828, 0xFF5E3446, 0xFFF5DEE6),
            )
        val Orange =
            ThemeAccent(
                light = tones(0xFF9A6236, 0xFFFFFFFF, 0xFFF4E2D3, 0xFF3A1F08),
                dark = tones(0xFFE3BE9E, 0xFF3A1F08, 0xFF5A3E26, 0xFFF4E2D3),
            )

        private fun tones(primary: Long, onPrimary: Long, container: Long, onContainer: Long) =
            AccentTones(Color(primary), Color(onPrimary), Color(container), Color(onContainer))
    }
}

/**
 * Nakłada akcent na schemat. Kontener drugorzędny (np. wskaźnik w dolnym pasku) dostaje odcień
 * akcentu, żeby całość była spójna.
 */
internal fun ColorScheme.withAccent(tones: AccentTones): ColorScheme =
    copy(
        primary = tones.primary,
        onPrimary = tones.onPrimary,
        primaryContainer = tones.primaryContainer,
        onPrimaryContainer = tones.onPrimaryContainer,
        secondaryContainer = tones.primaryContainer,
        onSecondaryContainer = tones.onPrimaryContainer,
        surfaceTint = tones.primary,
    )
