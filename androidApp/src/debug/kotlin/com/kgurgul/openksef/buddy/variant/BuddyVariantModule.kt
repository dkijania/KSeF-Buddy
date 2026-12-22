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

package com.kgurgul.openksef.buddy.variant

import com.kgurgul.openksef.buddy.data.BuddyDebugActions
import com.kgurgul.openksef.buddy.data.BuddyDemoSource
import com.kgurgul.openksef.buddy.data.BuddyInvoiceSource
import com.kgurgul.openksef.buddy.demo.DemoInvoiceSource
import org.koin.dsl.module

/**
 * Debug: lokalne źródło demo (przycisk „Demo” na ekranie logowania). Nic nie łączy się z siecią. Po
 * zalogowaniu tokenem dane pochodzą z KSeF.
 */
val buddyVariantModule = module {
    single { DemoInvoiceSource(get()) }
    single<BuddyInvoiceSource>(BuddyDemoSource) { get<DemoInvoiceSource>() }
    single<BuddyDebugActions> { get<DemoInvoiceSource>() }
}
