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

package com.kgurgul.openksef.buddy.data.ksef

import com.kgurgul.openksef.buddy.data.BuddyEnvironment
import com.kgurgul.openksef.buddy.data.BuddyInvoiceSource
import com.kgurgul.openksef.buddy.data.BuddyInvoiceStore
import com.kgurgul.openksef.buddy.data.BuddyProfile
import com.kgurgul.openksef.buddy.data.BuddyProfileProvider
import com.kgurgul.openksef.buddy.data.ImportResult
import com.kgurgul.openksef.buddy.domain.BuddyAppearanceStore
import com.kgurgul.openksef.buddy.domain.BuddyInvoice

/** Faktury otrzymane z KSeF dla zalogowanej firmy. */
class KsefBuddySource(
    private val engine: KsefSyncEngine,
    private val profiles: BuddyProfileProvider,
    private val session: BuddyKsefSession,
    private val preferences: BuddyAppearanceStore,
) : BuddyInvoiceSource {

    override val isSampleData: Boolean = false

    override val profile: BuddyProfile
        get() = profiles.currentOrNull ?: NONE

    override suspend fun fetchReceivedInvoices(): List<BuddyInvoice> =
        throw UnsupportedOperationException("KSeF synchronizuje przez importInto")

    override suspend fun importInto(store: BuddyInvoiceStore): ImportResult = engine.run(store)

    /**
     * W tle synchronizujemy, gdy użytkowniczka wybrała tryb automatyczny albo sesja i tak jest
     * aktywna (aplikacja otwarta). W trybie „po otwarciu aplikacji” zapamiętany token nie jest
     * używany bez jej udziału.
     */
    override suspend fun canSyncInBackground(): Boolean {
        val current = profiles.current() ?: return false
        return preferences.appearance.value.automaticSync || session.isActiveFor(current)
    }

    private companion object {
        val NONE = BuddyProfile(BuddyEnvironment.TEST, "")
    }
}

/**
 * Źródło dla aktywnego profilu: lokalne demo (tylko debug) albo KSeF. Ekrany i praca w tle znają
 * tylko ten jeden interfejs.
 */
class BuddySourceRouter(
    private val profiles: BuddyProfileProvider,
    private val demo: BuddyInvoiceSource?,
    private val ksef: BuddyInvoiceSource,
) : BuddyInvoiceSource {

    private fun active(): BuddyInvoiceSource =
        if (profiles.currentOrNull?.environment == BuddyEnvironment.DEMO && demo != null) demo
        else ksef

    private suspend fun activeLoaded(): BuddyInvoiceSource =
        if (profiles.current()?.environment == BuddyEnvironment.DEMO && demo != null) demo else ksef

    override val isSampleData: Boolean
        get() = active().isSampleData

    override val profile: BuddyProfile
        get() = profiles.currentOrNull ?: active().profile

    override suspend fun fetchReceivedInvoices(): List<BuddyInvoice> =
        activeLoaded().fetchReceivedInvoices()

    override suspend fun importInto(store: BuddyInvoiceStore): ImportResult {
        if (profiles.current() == null)
            throw com.kgurgul.openksef.buddy.data.BuddyNoActiveProfileException()
        return activeLoaded().importInto(store)
    }

    override suspend fun canSyncInBackground(): Boolean =
        profiles.current() != null && activeLoaded().canSyncInBackground()
}
