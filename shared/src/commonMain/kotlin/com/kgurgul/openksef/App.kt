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

package com.kgurgul.openksef

// Zmodyfikowano na potrzeby KSeF Buddy (2026). Zob. NOTICE.

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kgurgul.openksef.buddy.domain.BuddyAppearanceStore
import com.kgurgul.openksef.buddy.domain.ThemeMode
import com.kgurgul.openksef.buddy.ui.SystemBarsAppearance
import com.kgurgul.openksef.buddy.ui.themeAccent
import com.kgurgul.openksef.domain.biometric.RegisterBiometricHost
import com.kgurgul.openksef.ui.navigation.AppNavigation
import com.kgurgul.openksef.ui.theme.OpenKsefTheme
import org.koin.compose.koinInject

@Composable
fun App() {
    RegisterBiometricHost()
    // Motyw i kolor akcentu wybrane w profilu KSeF Buddy.
    val appearanceStore = koinInject<BuddyAppearanceStore>()
    val appearance by appearanceStore.appearance.collectAsStateWithLifecycle()
    val darkTheme =
        when (appearance.themeMode) {
            ThemeMode.SYSTEM -> isSystemInDarkTheme()
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }
    SystemBarsAppearance(darkTheme)
    OpenKsefTheme(darkTheme = darkTheme, accent = themeAccent(appearance.accent)) {
        AppNavigation()
    }
}
