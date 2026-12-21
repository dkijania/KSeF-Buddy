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

package com.kgurgul.openksef.ui.navigation

// Zmodyfikowano na potrzeby KSeF Buddy (2026). Zob. NOTICE.

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.kgurgul.openksef.buddy.data.BuddyDebugActions
import com.kgurgul.openksef.buddy.data.BuddyInvoiceSource
import com.kgurgul.openksef.buddy.ui.BuddyDeepLinks
import com.kgurgul.openksef.buddy.ui.detail.BuddyDetailScreen
import com.kgurgul.openksef.buddy.ui.detail.BuddyDetailViewModel
import com.kgurgul.openksef.buddy.ui.guide.TokenGuideScreen
import com.kgurgul.openksef.buddy.ui.list.BuddyListScreen
import com.kgurgul.openksef.buddy.ui.list.BuddyListViewModel
import com.kgurgul.openksef.buddy.ui.settings.BuddyReminderSettingsScreen
import com.kgurgul.openksef.buddy.ui.settings.BuddyReminderSettingsViewModel
import com.kgurgul.openksef.common.ObserveAsEvents
import com.kgurgul.openksef.ui.invoicedetail.InvoiceDetailScreen
import com.kgurgul.openksef.ui.invoicedetail.InvoiceDetailViewModel
import com.kgurgul.openksef.ui.invoices.InvoiceListScreen
import com.kgurgul.openksef.ui.invoices.InvoiceListViewModel
import com.kgurgul.openksef.ui.login.LoginScreen
import com.kgurgul.openksef.ui.login.LoginViewModel
import com.kgurgul.openksef.ui.main.MainEvent
import com.kgurgul.openksef.ui.main.MainViewModel
import com.kgurgul.openksef.ui.sendinvoice.SendInvoiceScreen
import com.kgurgul.openksef.ui.sendinvoice.SendInvoiceViewModel
import com.kgurgul.openksef.ui.settings.SellerConfigScreen
import com.kgurgul.openksef.ui.settings.SellerConfigViewModel
import com.kgurgul.openksef.ui.settings.SettingsScreen
import com.kgurgul.openksef.ui.settings.SettingsViewModel
import kotlinx.serialization.Serializable
import org.koin.compose.getKoin
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

// Navigation keys
/**
 * [autoLogin] is true only for the app-start entry, so remembered credentials sign in automatically
 * once — logout and session-expiry redirects show the form instead.
 */
@Serializable data class LoginKey(val autoLogin: Boolean = false) : NavKey

@Serializable data object InvoiceListKey : NavKey

@Serializable data class InvoiceDetailKey(val ksefRef: String) : NavKey

@Serializable data object SendInvoiceKey : NavKey

@Serializable data object SettingsKey : NavKey

@Serializable data object SellerConfigKey : NavKey

/** Lista faktur zakupowych KSeF Buddy. */
@Serializable data object BuddyListKey : NavKey

/** Szczegóły faktury Buddy; [localId] to losowy identyfikator techniczny, nie numer faktury. */
@Serializable data class BuddyDetailKey(val localId: String) : NavKey

/** Ustawienia przypomnień Buddy. */
@Serializable data object BuddyReminderSettingsKey : NavKey

/** Przewodnik „Jak zdobyć token KSeF”. */
@Serializable data object TokenGuideKey : NavKey

@Composable
fun AppNavigation() {
    val backStack = remember { mutableStateListOf<Any>(LoginKey(autoLogin = true)) }

    val mainViewModel = koinViewModel<MainViewModel>()

    // Ścieżka Buddy istnieje tylko, gdy DI dostarcza źródło faktur (na razie: demo w debug).
    val koin = getKoin()
    val isBuddyAvailable = remember { koin.getOrNull<BuddyInvoiceSource>() != null }
    val isBuddyDemoAvailable = remember { koin.getOrNull<BuddyDebugActions>() != null }
    val buddyDeepLinks = koinInject<BuddyDeepLinks>()
    val pendingBuddyInvoice by buddyDeepLinks.pendingInvoice.collectAsState()
    LaunchedEffect(pendingBuddyInvoice) {
        val localId = pendingBuddyInvoice ?: return@LaunchedEffect
        if (isBuddyAvailable) {
            backStack.clear()
            backStack.add(BuddyListKey)
            backStack.add(BuddyDetailKey(localId))
        }
        buddyDeepLinks.consume(localId)
    }
    val pendingBuddyList by buddyDeepLinks.pendingList.collectAsState()
    LaunchedEffect(pendingBuddyList) {
        if (!pendingBuddyList) return@LaunchedEffect
        if (isBuddyAvailable) {
            backStack.clear()
            backStack.add(BuddyListKey)
        }
        buddyDeepLinks.consumeList()
    }

    ObserveAsEvents(mainViewModel.events) { event ->
        when (event) {
            MainEvent.SessionExpired -> {
                backStack.clear()
                backStack.add(LoginKey())
            }
        }
    }

    val entries =
        rememberDecoratedNavEntries(
            backStack = backStack,
            entryDecorators =
                listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                    remember { navEntryKeyNavEntryDecorator() },
                ),
            entryProvider =
                entryProvider {
                    entry<LoginKey> { key ->
                        val viewModel =
                            koinViewModel<LoginViewModel> { parametersOf(key.autoLogin) }
                        LoginScreen(
                            viewModel = viewModel,
                            onLoginSuccess = {
                                backStack.clear()
                                backStack.add(InvoiceListKey)
                            },
                            onDemoClick =
                                if (isBuddyDemoAvailable) {
                                    {
                                        backStack.clear()
                                        backStack.add(BuddyListKey)
                                    }
                                } else {
                                    null
                                },
                            onTokenGuideClick = { backStack.add(TokenGuideKey) },
                        )
                    }

                    entry<TokenGuideKey> {
                        TokenGuideScreen(onClose = { backStack.removeLastOrNull() })
                    }

                    entry<InvoiceListKey> {
                        val viewModel = koinViewModel<InvoiceListViewModel>()
                        InvoiceListScreen(
                            viewModel = viewModel,
                            onInvoiceClick = { ksefRef ->
                                backStack.add(InvoiceDetailKey(ksefRef))
                            },
                            onSendInvoiceClick = { backStack.add(SendInvoiceKey) },
                            onSettingsClick = { backStack.add(SettingsKey) },
                            onLoggedOut = {
                                backStack.clear()
                                backStack.add(LoginKey())
                            },
                        )
                    }

                    entry<InvoiceDetailKey> { key ->
                        val viewModel =
                            koinViewModel<InvoiceDetailViewModel>(key = key.ksefRef) {
                                parametersOf(key.ksefRef)
                            }
                        InvoiceDetailScreen(
                            viewModel = viewModel,
                            onNavigateBack = { backStack.removeLastOrNull() },
                        )
                    }

                    entry<SendInvoiceKey> {
                        val viewModel = koinViewModel<SendInvoiceViewModel>()
                        SendInvoiceScreen(
                            viewModel = viewModel,
                            onNavigateBack = { backStack.removeLastOrNull() },
                        )
                    }

                    entry<SettingsKey> {
                        val viewModel = koinViewModel<SettingsViewModel>()
                        SettingsScreen(
                            viewModel = viewModel,
                            onNavigateBack = { backStack.removeLastOrNull() },
                            onSellerConfigClick = { backStack.add(SellerConfigKey) },
                        )
                    }

                    entry<BuddyListKey> {
                        BuddyListScreen(
                            viewModel = koinViewModel<BuddyListViewModel>(),
                            onInvoiceClick = { localId -> backStack.add(BuddyDetailKey(localId)) },
                            onReminderSettingsClick = { backStack.add(BuddyReminderSettingsKey) },
                        )
                    }

                    entry<BuddyReminderSettingsKey> {
                        BuddyReminderSettingsScreen(
                            viewModel = koinViewModel<BuddyReminderSettingsViewModel>(),
                            onNavigateBack = { backStack.removeLastOrNull() },
                            onInvoiceClick = { localId -> backStack.add(BuddyDetailKey(localId)) },
                        )
                    }

                    entry<BuddyDetailKey> { key ->
                        val viewModel =
                            koinViewModel<BuddyDetailViewModel>(key = key.localId) {
                                parametersOf(key.localId)
                            }
                        BuddyDetailScreen(
                            viewModel = viewModel,
                            onNavigateBack = { backStack.removeLastOrNull() },
                        )
                    }

                    entry<SellerConfigKey> {
                        val viewModel = koinViewModel<SellerConfigViewModel>()
                        SellerConfigScreen(
                            viewModel = viewModel,
                            onNavigateBack = { backStack.removeLastOrNull() },
                        )
                    }
                },
        )

    NativeNavigationContainer {
        CompositionLocalProvider(LocalTopEntryKey provides entries.lastOrNull()?.contentKey) {
            NavDisplay(
                entries = entries,
                modifier = Modifier.fillMaxSize().fullScreenBackGesture(),
                onBack = { backStack.removeLastOrNull() },
            )
        }
    }
}

/**
 * While the platform lays its bars out down a side of the window, e.g. on iPhone Duo, the screens
 * keep clear of the safe area at the sides, so nothing of them is drawn behind the bars.
 */
@Composable
private fun NativeNavigationContainer(content: @Composable () -> Unit) {
    val areBarsVertical = LocalNativeNavigation.current?.insets?.areBarsVertical == true
    Box(
        modifier =
            Modifier.fillMaxSize()
                .then(
                    if (areBarsVertical) {
                        Modifier.background(MaterialTheme.colorScheme.background)
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
                            )
                    } else {
                        Modifier
                    }
                )
    ) {
        content()
    }
}
