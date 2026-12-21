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

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.kgurgul.openksef.buddy.domain.AndroidBuddyNotifier
import com.kgurgul.openksef.buddy.ui.BuddyDeepLinks
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {

    private val buddyDeepLinks: BuddyDeepLinks by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // Koin startuje w BuddyApplication. Po odtworzeniu aktywności intencja była już obsłużona.
        if (savedInstanceState == null) handleBuddyIntent(intent)

        setContent { App() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleBuddyIntent(intent)
    }

    /** Kliknięte powiadomienie Buddy'ego: otwórz listę albo szczegóły faktury. */
    private fun handleBuddyIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(AndroidBuddyNotifier.EXTRA_OPEN_LIST, false) == true) {
            intent.removeExtra(AndroidBuddyNotifier.EXTRA_OPEN_LIST)
            buddyDeepLinks.openList()
            return
        }
        val localId = intent?.getStringExtra(AndroidBuddyNotifier.EXTRA_LOCAL_ID) ?: return
        intent.removeExtra(AndroidBuddyNotifier.EXTRA_LOCAL_ID)
        buddyDeepLinks.openInvoice(localId)
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
