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
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.kgurgul.openksef.buddy.background.BuddyBackgroundStarter
import com.kgurgul.openksef.buddy.domain.BuddyAppInfo
import com.kgurgul.openksef.buddy.variant.buddyVariantModule
import com.kgurgul.openksef.data.di.androidModule
import com.kgurgul.openksef.di.appModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.dsl.module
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
            modules(appModule, androidModule, buddyVariantModule, appInfoModule())
        }
        // Przypomnienia w tle: zadania WorkManager i przeplanowanie po każdej zmianie danych.
        BuddyBackgroundStarter.start(KoinPlatform.getKoin())
    }

    /** Wersja i rodzaj buildu do ekranu „O aplikacji”. */
    private fun appInfoModule() = module {
        val versionName =
            try {
                packageManager.getPackageInfo(packageName, 0).versionName
            } catch (_: PackageManager.NameNotFoundException) {
                null
            }
        val debuggable = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        single {
            BuddyAppInfo(
                versionName = versionName ?: "?",
                buildType = if (debuggable) "debug" else "release",
                platform = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            )
        }
    }
}
