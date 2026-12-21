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

package com.kgurgul.openksef.buddy

import android.app.Application
import com.kgurgul.openksef.buddy.background.BuddyBackgroundStarter
import com.kgurgul.openksef.buddy.variant.buddyVariantModule
import com.kgurgul.openksef.data.di.androidModule
import com.kgurgul.openksef.di.appModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.mp.KoinPlatform

/**
 * Uruchamia DI raz na proces. Wcześniej Koin startował w `MainActivity.onCreate`, więc nowa
 * instancja aktywności (np. otwarta z powiadomienia) próbowałaby uruchomić go drugi raz.
 */
class BuddyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@BuddyApplication)
            modules(appModule, androidModule, buddyVariantModule)
        }
        // Przypomnienia w tle: zadania WorkManager i przeplanowanie po każdej zmianie danych.
        BuddyBackgroundStarter.start(KoinPlatform.getKoin())
    }
}
