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
        val Blue =
            ThemeAccent(
                light = AccentTones(Blue600, Neutral0, Blue100, BlueOnContainer),
                dark = AccentTones(Blue300, Blue900, Blue700, Blue100),
            )
        val Teal =
            ThemeAccent(
                light =
                    AccentTones(Color(0xFF00696E), Neutral0, Color(0xFFB4EEF1), Color(0xFF002022)),
                dark =
                    AccentTones(
                        Color(0xFF80D4D9),
                        Color(0xFF00373A),
                        Color(0xFF004F53),
                        Color(0xFFB4EEF1),
                    ),
            )
        val Green =
            ThemeAccent(
                light =
                    AccentTones(Color(0xFF1B7F4B), Neutral0, Color(0xFFC4EED3), Color(0xFF00391D)),
                dark =
                    AccentTones(
                        Color(0xFF8AD6A8),
                        Color(0xFF00391D),
                        Color(0xFF005230),
                        Color(0xFFC4EED3),
                    ),
            )
        val Purple =
            ThemeAccent(
                light =
                    AccentTones(Color(0xFF6B4FBB), Neutral0, Color(0xFFE8DDFF), Color(0xFF22005D)),
                dark =
                    AccentTones(
                        Color(0xFFCFBCFF),
                        Color(0xFF381E72),
                        Color(0xFF4F378B),
                        Color(0xFFE8DDFF),
                    ),
            )
        val Pink =
            ThemeAccent(
                light =
                    AccentTones(Color(0xFFB0306A), Neutral0, Color(0xFFFFD9E3), Color(0xFF3E001F)),
                dark =
                    AccentTones(
                        Color(0xFFFFB0CB),
                        Color(0xFF5E1136),
                        Color(0xFF7D294D),
                        Color(0xFFFFD9E3),
                    ),
            )
        val Orange =
            ThemeAccent(
                light =
                    AccentTones(Color(0xFFA14D00), Neutral0, Color(0xFFFFDCC4), Color(0xFF341100)),
                dark =
                    AccentTones(
                        Color(0xFFFFB783),
                        Color(0xFF552100),
                        Color(0xFF793100),
                        Color(0xFFFFDCC4),
                    ),
            )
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
