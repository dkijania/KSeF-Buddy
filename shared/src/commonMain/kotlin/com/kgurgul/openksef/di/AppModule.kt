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

package com.kgurgul.openksef.di

// Zmodyfikowano na potrzeby KSeF Buddy (2026). Zob. NOTICE.

import com.kgurgul.openksef.buddy.data.BuddyCipher
import com.kgurgul.openksef.buddy.data.BuddyInvoiceSource
import com.kgurgul.openksef.buddy.data.BuddyInvoiceStore
import com.kgurgul.openksef.buddy.data.DataStoreBuddyAppearanceStore
import com.kgurgul.openksef.buddy.data.RoomBuddyInvoiceStore
import com.kgurgul.openksef.buddy.data.RoomBuddyNotificationLog
import com.kgurgul.openksef.buddy.data.RoomBuddySyncStateStore
import com.kgurgul.openksef.buddy.data.RoomReminderSettingsStore
import com.kgurgul.openksef.buddy.data.createBuddyAppearanceDataStore
import com.kgurgul.openksef.buddy.data.defaultBuddyCipher
import com.kgurgul.openksef.buddy.domain.BackgroundSyncInteractor
import com.kgurgul.openksef.buddy.domain.BuddyAppearanceStore
import com.kgurgul.openksef.buddy.domain.BuddyBackgroundScheduler
import com.kgurgul.openksef.buddy.domain.BuddyCalendar
import com.kgurgul.openksef.buddy.domain.BuddyNotificationLog
import com.kgurgul.openksef.buddy.domain.BuddyNotifier
import com.kgurgul.openksef.buddy.domain.BuddyReminderCoordinator
import com.kgurgul.openksef.buddy.domain.BuddySessionCloser
import com.kgurgul.openksef.buddy.domain.BuddySyncStateStore
import com.kgurgul.openksef.buddy.domain.CheckInvoiceReminderInteractor
import com.kgurgul.openksef.buddy.domain.DeleteBuddyDataInteractor
import com.kgurgul.openksef.buddy.domain.DeliverDueRemindersInteractor
import com.kgurgul.openksef.buddy.domain.DueReminderFinder
import com.kgurgul.openksef.buddy.domain.ImportBuddyInvoicesInteractor
import com.kgurgul.openksef.buddy.domain.ObserveBuddyInvoicesInteractor
import com.kgurgul.openksef.buddy.domain.PaymentClassifier
import com.kgurgul.openksef.buddy.domain.ReminderPlanner
import com.kgurgul.openksef.buddy.domain.ReminderSettingsStore
import com.kgurgul.openksef.buddy.domain.RescheduleRemindersInteractor
import com.kgurgul.openksef.buddy.domain.UpdateInvoiceDecisionInteractor
import com.kgurgul.openksef.buddy.domain.defaultBuddyBackgroundScheduler
import com.kgurgul.openksef.buddy.domain.defaultBuddyNotifier
import com.kgurgul.openksef.buddy.ui.BuddyDeepLinks
import com.kgurgul.openksef.buddy.ui.detail.BuddyDetailViewModel
import com.kgurgul.openksef.buddy.ui.list.BuddyListViewModel
import com.kgurgul.openksef.buddy.ui.profile.BuddyProfileViewModel
import com.kgurgul.openksef.buddy.ui.settings.BuddyReminderSettingsViewModel
import com.kgurgul.openksef.common.DefaultDispatchersProvider
import com.kgurgul.openksef.common.IDispatchersProvider
import com.kgurgul.openksef.data.SessionEventBus
import com.kgurgul.openksef.data.SessionHolder
import com.kgurgul.openksef.data.local.TokenStore
import com.kgurgul.openksef.data.local.createDataStore
import com.kgurgul.openksef.data.local.db.AppDatabase
import com.kgurgul.openksef.data.local.db.getDatabaseBuilder
import com.kgurgul.openksef.data.local.db.getRoomDatabase
import com.kgurgul.openksef.data.local.defaultSecureTokenStorage
import com.kgurgul.openksef.data.remote.KsefApi
import com.kgurgul.openksef.data.remote.KsefApiClient
import com.kgurgul.openksef.data.remote.KsefAuthenticator
import com.kgurgul.openksef.data.remote.defaultKsefCrypto
import com.kgurgul.openksef.data.repository.InvoiceTemplateRepository
import com.kgurgul.openksef.data.repository.KsefRepository
import com.kgurgul.openksef.data.repository.RoomInvoiceTemplateRepository
import com.kgurgul.openksef.data.repository.RoomSellerConfigRepository
import com.kgurgul.openksef.data.repository.SellerConfigRepository
import com.kgurgul.openksef.domain.biometric.BiometricAuthenticator
import com.kgurgul.openksef.domain.biometric.defaultBiometricAuthenticator
import com.kgurgul.openksef.domain.invoke
import com.kgurgul.openksef.domain.observable.InvoiceTemplatesObservable
import com.kgurgul.openksef.domain.observable.SellerConfigObservable
import com.kgurgul.openksef.domain.observable.SessionExpiredObservable
import com.kgurgul.openksef.domain.pdf.InvoicePdfExporter
import com.kgurgul.openksef.domain.pdf.InvoicePdfSharer
import com.kgurgul.openksef.domain.pdf.KsefWebPdfRenderer
import com.kgurgul.openksef.domain.pdf.defaultInvoicePdfExporter
import com.kgurgul.openksef.domain.pdf.defaultInvoicePdfSharer
import com.kgurgul.openksef.domain.pdf.defaultKsefWebPdfRenderer
import com.kgurgul.openksef.domain.result.AuthenticateBiometricInteractor
import com.kgurgul.openksef.domain.result.CloseSessionInteractor
import com.kgurgul.openksef.domain.result.DeleteInvoiceTemplateInteractor
import com.kgurgul.openksef.domain.result.GetInvoiceInteractor
import com.kgurgul.openksef.domain.result.GetInvoicesInteractor
import com.kgurgul.openksef.domain.result.GetSavedCredentialsInteractor
import com.kgurgul.openksef.domain.result.GetSessionEnvironmentInteractor
import com.kgurgul.openksef.domain.result.GetSessionNipInteractor
import com.kgurgul.openksef.domain.result.InitSessionInteractor
import com.kgurgul.openksef.domain.result.IsBiometricAvailableInteractor
import com.kgurgul.openksef.domain.result.PersistCredentialsInteractor
import com.kgurgul.openksef.domain.result.SaveInvoiceTemplateInteractor
import com.kgurgul.openksef.domain.result.SaveSellerConfigInteractor
import com.kgurgul.openksef.domain.result.SendInvoiceInteractor
import com.kgurgul.openksef.domain.result.SetEnvironmentInteractor
import com.kgurgul.openksef.ui.invoicedetail.InvoiceDetailViewModel
import com.kgurgul.openksef.ui.invoices.InvoiceListViewModel
import com.kgurgul.openksef.ui.login.LoginViewModel
import com.kgurgul.openksef.ui.main.MainViewModel
import com.kgurgul.openksef.ui.sendinvoice.SendInvoiceViewModel
import com.kgurgul.openksef.ui.settings.SellerConfigViewModel
import com.kgurgul.openksef.ui.settings.SettingsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.bind
import org.koin.dsl.module

val appModule = module {
    // Data
    single { createDataStore() }
    single {
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            prettyPrint = false
            encodeDefaults = true
            // Optional request fields are omitted instead of being sent as explicit nulls.
            explicitNulls = false
        }
    }
    single { defaultSecureTokenStorage() }
    singleOf(::TokenStore)
    singleOf(::SessionHolder)
    singleOf(::SessionEventBus)
    single { defaultKsefCrypto() }
    single { KsefAuthenticator.create(json = get(), crypto = get()) }
    single {
        KsefApiClient.create(
            sessionHolder = get(),
            json = get(),
            sessionEventBus = get(),
            tokenStore = get(),
            authenticator = get(),
        )
    }
    singleOf(::KsefApi)
    singleOf(::KsefRepository)
    single { getRoomDatabase(getDatabaseBuilder()) }
    single { get<AppDatabase>().invoiceTemplateDao() }
    single<InvoiceTemplateRepository> { RoomInvoiceTemplateRepository(get()) }
    single { get<AppDatabase>().sellerConfigDao() }
    single<SellerConfigRepository> { RoomSellerConfigRepository(get()) }

    // Domain
    single<IDispatchersProvider> { DefaultDispatchersProvider() }
    single<BiometricAuthenticator> { defaultBiometricAuthenticator() }
    single<InvoicePdfExporter> { defaultInvoicePdfExporter() }
    single<KsefWebPdfRenderer> { defaultKsefWebPdfRenderer() }
    single<InvoicePdfSharer> { defaultInvoicePdfSharer() }
    factoryOf(::SellerConfigObservable)
    factoryOf(::InvoiceTemplatesObservable)
    factoryOf(::SessionExpiredObservable)
    factoryOf(::InitSessionInteractor)
    factoryOf(::CloseSessionInteractor)
    factoryOf(::GetInvoicesInteractor)
    factoryOf(::GetInvoiceInteractor)
    factoryOf(::SendInvoiceInteractor)
    factoryOf(::SetEnvironmentInteractor)
    factoryOf(::GetSavedCredentialsInteractor)
    factoryOf(::PersistCredentialsInteractor)
    factoryOf(::SaveSellerConfigInteractor)
    factoryOf(::SaveInvoiceTemplateInteractor)
    factoryOf(::DeleteInvoiceTemplateInteractor)
    factoryOf(::GetSessionNipInteractor)
    factoryOf(::GetSessionEnvironmentInteractor)
    factoryOf(::IsBiometricAvailableInteractor)
    factoryOf(::AuthenticateBiometricInteractor)

    // ViewModels
    viewModelOf(::MainViewModel)
    viewModel { params -> LoginViewModel(params.get(), get(), get(), get(), get(), get(), get()) }
    viewModelOf(::InvoiceListViewModel)
    viewModel { params -> InvoiceDetailViewModel(params.get(), get(), get(), get(), get()) }
    viewModelOf(::SendInvoiceViewModel)
    viewModelOf(::SellerConfigViewModel)
    viewModelOf(::SettingsViewModel)

    // KSeF Buddy. Źródło faktur (BuddyInvoiceSource) i akcje debug (BuddyDebugActions) dostarcza
    // moduł wariantu builda; bez źródła ścieżka Buddy jest niedostępna.
    // Wygląd (imię, motyw, kolor) jest potrzebny zawsze, także przed wyborem źródła faktur.
    single<BuddyAppearanceStore> {
        DataStoreBuddyAppearanceStore(
            createBuddyAppearanceDataStore(),
            CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
    }
    single {
        val closeSession = get<CloseSessionInteractor>()
        BuddySessionCloser { closeSession() }
    }
    single { BuddyCalendar() }
    single { PaymentClassifier() }
    single { ReminderPlanner() }
    single { get<AppDatabase>().buddyDao() }
    single<BuddyCipher> { defaultBuddyCipher() }
    // Profil wynika ze źródła faktur (demo albo KSeF); bez źródła ścieżka Buddy jest niedostępna.
    single { get<BuddyInvoiceSource>().profile }
    single { RoomBuddyInvoiceStore(get(), get(), get()) } bind BuddyInvoiceStore::class
    single<ReminderSettingsStore> {
        RoomReminderSettingsStore(get(), get(), get(), CoroutineScope(SupervisorJob()))
    }
    single<BuddyNotificationLog> { RoomBuddyNotificationLog(get(), get(), get()) }
    single<BuddySyncStateStore> {
        RoomBuddySyncStateStore(get(), get(), get(), CoroutineScope(SupervisorJob()))
    }
    single<BuddyBackgroundScheduler> { defaultBuddyBackgroundScheduler() }
    factoryOf(::DueReminderFinder)
    factoryOf(::DeliverDueRemindersInteractor)
    factoryOf(::RescheduleRemindersInteractor)
    factoryOf(::BackgroundSyncInteractor)
    single {
        BuddyReminderCoordinator(
            get(),
            get(),
            get(),
            get(),
            CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
    }
    single<BuddyNotifier> { defaultBuddyNotifier() }
    single { BuddyDeepLinks() }
    factoryOf(::ObserveBuddyInvoicesInteractor)
    factoryOf(::ImportBuddyInvoicesInteractor)
    factoryOf(::DeleteBuddyDataInteractor)
    factoryOf(::UpdateInvoiceDecisionInteractor)
    factoryOf(::CheckInvoiceReminderInteractor)
    viewModel {
        BuddyListViewModel(
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            getOrNull(),
        )
    }
    viewModel { params ->
        BuddyDetailViewModel(params.get(), get(), get(), get(), get(), get(), get(), getOrNull())
    }
    viewModelOf(::BuddyReminderSettingsViewModel)
    viewModelOf(::BuddyProfileViewModel)
}
