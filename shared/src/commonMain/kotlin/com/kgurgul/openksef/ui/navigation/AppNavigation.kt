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
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.kgurgul.openksef.buddy.data.BuddyDebugActions
import com.kgurgul.openksef.buddy.data.BuddyInvoiceSource
import com.kgurgul.openksef.buddy.data.BuddyProfile
import com.kgurgul.openksef.buddy.data.BuddyProfileProvider
import com.kgurgul.openksef.buddy.domain.BuddyAppearanceStore
import com.kgurgul.openksef.buddy.ui.BuddyDeepLinks
import com.kgurgul.openksef.buddy.ui.LocalOpenBuddyAbout
import com.kgurgul.openksef.buddy.ui.about.BuddyAboutScreen
import com.kgurgul.openksef.buddy.ui.about.BuddyAboutViewModel
import com.kgurgul.openksef.buddy.ui.detail.BuddyDetailScreen
import com.kgurgul.openksef.buddy.ui.detail.BuddyDetailViewModel
import com.kgurgul.openksef.buddy.ui.guide.TokenGuideScreen
import com.kgurgul.openksef.buddy.ui.list.BuddyListScreen
import com.kgurgul.openksef.buddy.ui.list.BuddyListViewModel
import com.kgurgul.openksef.buddy.ui.profile.BuddyProfileScreen
import com.kgurgul.openksef.buddy.ui.profile.BuddyProfileViewModel
import com.kgurgul.openksef.buddy.ui.settings.BuddyReminderSettingsScreen
import com.kgurgul.openksef.buddy.ui.settings.BuddyReminderSettingsViewModel
import com.kgurgul.openksef.buddy.ui.welcome.BuddyWelcomeScreen
import com.kgurgul.openksef.buddy.ui.welcome.BuddyWelcomeViewModel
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
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import openksef.shared.generated.resources.Res
import openksef.shared.generated.resources.buddy_tab_invoices
import openksef.shared.generated.resources.buddy_tab_profile
import openksef.shared.generated.resources.buddy_tab_reminders
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.getKoin
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

// Navigation keys
/**
 * [autoLogin] is true only for the app-start entry, so remembered credentials sign in automatically
 * once — logout and session-expiry redirects show the form instead.
 */
/** [newToken]: formularz do wpisania nowego tokenu, bez zapamiętanego (NIP zostaje). */
@Serializable
data class LoginKey(val autoLogin: Boolean = false, val newToken: Boolean = false) : NavKey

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

/** Profil Buddy: imię, wygląd, token, usuwanie danych. */
@Serializable data object BuddyProfileKey : NavKey

/** „O aplikacji”: wersja, licencja, diagnostyka i dziennik synchronizacji. */
@Serializable data object BuddyAboutKey : NavKey

/** Pierwsze uruchomienie: imię i widok faktur, przed logowaniem. */
@Serializable data object BuddyWelcomeKey : NavKey

@Composable
fun AppNavigation() {
    // Ścieżka Buddy: faktury z KSeF po zalogowaniu; lokalne demo tylko w buildzie debug.
    val koin = getKoin()
    val isBuddyAvailable = remember { koin.getOrNull<BuddyInvoiceSource>() != null }
    val appearanceStore = koinInject<BuddyAppearanceStore>()
    // Decyzja po odczycie pliku ustawień, żeby powitanie nie mignęło osobie, która je już widziała.
    val showWelcome by
        produceState<Boolean?>(initialValue = null) {
            value = isBuddyAvailable && !appearanceStore.current().welcomeDone
        }
    val startWithWelcome = showWelcome ?: return
    AppNavigationContent(isBuddyAvailable = isBuddyAvailable, startWithWelcome = startWithWelcome)
}

@Composable
private fun AppNavigationContent(isBuddyAvailable: Boolean, startWithWelcome: Boolean) {
    val backStack = remember {
        mutableStateListOf<Any>(
            if (startWithWelcome) BuddyWelcomeKey else LoginKey(autoLogin = true)
        )
    }

    val mainViewModel = koinViewModel<MainViewModel>()

    val koin = getKoin()
    val isBuddyDemoAvailable = remember { koin.getOrNull<BuddyDebugActions>() != null }
    val buddyProfiles = koinInject<BuddyProfileProvider>()
    val navigationScope = rememberCoroutineScope()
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
                    entry<BuddyWelcomeKey> {
                        BuddyWelcomeScreen(
                            viewModel = koinViewModel<BuddyWelcomeViewModel>(),
                            onFinished = {
                                backStack.clear()
                                backStack.add(LoginKey(autoLogin = true))
                            },
                        )
                    }
                    entry<LoginKey> { key ->
                        val viewModel =
                            koinViewModel<LoginViewModel> {
                                parametersOf(key.autoLogin, key.newToken)
                            }
                        LoginScreen(
                            viewModel = viewModel,
                            onLoginSuccess = {
                                // Profil firmy aktywuje LoginViewModel; lista pokazuje jej faktury.
                                backStack.clear()
                                backStack.add(
                                    if (isBuddyAvailable) BuddyListKey else InvoiceListKey
                                )
                            },
                            onDemoClick =
                                if (isBuddyDemoAvailable) {
                                    {
                                        navigationScope.launch {
                                            buddyProfiles.activate(BuddyProfile.DEMO)
                                            backStack.clear()
                                            backStack.add(BuddyListKey)
                                        }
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
                            onOpenLogin = {
                                backStack.clear()
                                backStack.add(LoginKey(newToken = true))
                            },
                        )
                    }

                    entry<BuddyReminderSettingsKey> {
                        BuddyReminderSettingsScreen(
                            viewModel = koinViewModel<BuddyReminderSettingsViewModel>(),
                            onNavigateBack = null,
                            onInvoiceClick = { localId -> backStack.add(BuddyDetailKey(localId)) },
                        )
                    }

                    entry<BuddyProfileKey> {
                        BuddyProfileScreen(
                            viewModel = koinViewModel<BuddyProfileViewModel>(),
                            onOpenLogin = {
                                backStack.clear()
                                backStack.add(LoginKey(newToken = true))
                            },
                            onTokenGuideClick = { backStack.add(TokenGuideKey) },
                            onLoggedOut = {
                                backStack.clear()
                                backStack.add(LoginKey())
                            },
                        )
                    }

                    entry<BuddyAboutKey> {
                        BuddyAboutScreen(
                            viewModel = koinViewModel<BuddyAboutViewModel>(),
                            onNavigateBack = { backStack.removeLastOrNull() },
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

    val currentTab = BuddyTab.of(backStack.lastOrNull())
    NativeNavigationContainer {
        CompositionLocalProvider(
            LocalTopEntryKey provides entries.lastOrNull()?.contentKey,
            LocalOpenBuddyAbout provides
                {
                    if (backStack.lastOrNull() != BuddyAboutKey) backStack.add(BuddyAboutKey)
                },
        ) {
            Scaffold(
                // Wcięcia systemowe obsługują ekrany; tu tylko miejsce na dolny pasek Buddy.
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (currentTab != null) {
                        BuddyBottomBar(
                            selected = currentTab,
                            onSelect = { tab -> backStack.selectBuddyTab(tab) },
                        )
                    }
                },
            ) { padding ->
                NavDisplay(
                    entries = entries,
                    modifier =
                        Modifier.fillMaxSize()
                            .padding(padding)
                            .consumeWindowInsets(padding)
                            .fullScreenBackGesture(),
                    onBack = { backStack.removeLastOrNull() },
                )
            }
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

/** Zakładki dolnego paska KSeF Buddy. */
internal enum class BuddyTab(val key: NavKey) {
    INVOICES(BuddyListKey),
    REMINDERS(BuddyReminderSettingsKey),
    PROFILE(BuddyProfileKey);

    companion object {
        /** Zakładka ekranu na szczycie stosu; null dla ekranów bez dolnego paska. */
        fun of(top: Any?): BuddyTab? = entries.firstOrNull { it.key == top }
    }
}

/**
 * Lista faktur zostaje na dole stosu, a inna zakładka leży nad nią. Dzięki temu „wstecz” z zakładki
 * wraca do faktur, a stan listy (ViewModel) przetrwa przełączanie.
 */
internal fun MutableList<Any>.selectBuddyTab(tab: BuddyTab) {
    if (lastOrNull() == tab.key) return
    val listIndex = indexOf(BuddyListKey)
    if (listIndex >= 0) {
        while (size > listIndex + 1) removeAt(lastIndex)
    } else {
        clear()
        add(BuddyListKey)
    }
    if (tab != BuddyTab.INVOICES) add(tab.key)
}

@Composable
internal fun BuddyBottomBar(selected: BuddyTab, onSelect: (BuddyTab) -> Unit) {
    NavigationBar {
        BuddyTab.entries.forEach { tab ->
            val label =
                stringResource(
                    when (tab) {
                        BuddyTab.INVOICES -> Res.string.buddy_tab_invoices
                        BuddyTab.REMINDERS -> Res.string.buddy_tab_reminders
                        BuddyTab.PROFILE -> Res.string.buddy_tab_profile
                    }
                )
            val isSelected = tab == selected
            NavigationBarItem(
                selected = isSelected,
                onClick = { onSelect(tab) },
                icon = {
                    Icon(
                        imageVector =
                            when (tab) {
                                BuddyTab.INVOICES ->
                                    if (isSelected) Icons.AutoMirrored.Filled.ReceiptLong
                                    else Icons.AutoMirrored.Outlined.ReceiptLong
                                BuddyTab.REMINDERS ->
                                    if (isSelected) Icons.Filled.Notifications
                                    else Icons.Outlined.Notifications
                                BuddyTab.PROFILE ->
                                    if (isSelected) Icons.Filled.Person else Icons.Outlined.Person
                            },
                        contentDescription = null,
                    )
                },
                label = { Text(label) },
            )
        }
    }
}
