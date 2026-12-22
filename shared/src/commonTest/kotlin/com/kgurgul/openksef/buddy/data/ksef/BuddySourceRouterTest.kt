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

import com.kgurgul.openksef.buddy.FakeBuddySource
import com.kgurgul.openksef.buddy.calendarAt
import com.kgurgul.openksef.buddy.data.BuddyEnvironment
import com.kgurgul.openksef.buddy.data.BuddyNoActiveProfileException
import com.kgurgul.openksef.buddy.data.BuddyProfile
import com.kgurgul.openksef.buddy.data.InMemoryBuddyInvoiceStore
import com.kgurgul.openksef.buddy.data.InMemoryBuddyProfileProvider
import com.kgurgul.openksef.buddy.domain.InMemoryBuddyAppearanceStore
import com.kgurgul.openksef.buddy.domain.InMemoryBuddyAuditLog
import com.kgurgul.openksef.buddy.domain.InMemoryBuddySyncStateStore
import com.kgurgul.openksef.buddy.testInvoice
import com.kgurgul.openksef.domain.model.KsefEnvironment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** Wybór źródła dla aktywnego profilu i świadomy tryb pracy w tle. */
class BuddySourceRouterTest {

    private val firm = BuddyProfile(BuddyEnvironment.TEST, "1111111111")
    private val demo = FakeBuddySource(listOf(testInvoice(1)))
    private val ksef = FakeBuddySource(listOf(testInvoice(2), testInvoice(3)), isSampleData = false)

    @Test
    fun demoProfile_usesDemoSource_firmUsesKsef() = runTest {
        val profiles = InMemoryBuddyProfileProvider(BuddyProfile.DEMO)
        val router = BuddySourceRouter(profiles, demo, ksef)
        val store = InMemoryBuddyInvoiceStore()

        assertTrue(router.isSampleData)
        assertEquals(1, router.importInto(store).added.size)

        profiles.activate(firm)
        assertFalse(router.isSampleData)
        assertEquals(firm, router.profile)
        assertEquals(2, router.importInto(InMemoryBuddyInvoiceStore()).added.size)
    }

    @Test
    fun releaseWithoutDemo_alwaysUsesKsef() = runTest {
        val router = BuddySourceRouter(InMemoryBuddyProfileProvider(BuddyProfile.DEMO), null, ksef)

        assertFalse(router.isSampleData)
    }

    @Test
    fun noActiveProfile_importFailsAndBackgroundIsSkipped() = runTest {
        val router = BuddySourceRouter(InMemoryBuddyProfileProvider(null), demo, ksef)

        assertFailsWith<BuddyNoActiveProfileException> {
            router.importInto(InMemoryBuddyInvoiceStore())
        }
        assertFalse(router.canSyncInBackground())
    }

    @Test
    fun ksefBackground_requiresAutomaticModeOrActiveSession() = runTest {
        val profiles = InMemoryBuddyProfileProvider(firm)
        val appearance = InMemoryBuddyAppearanceStore()
        var sessionActive = false
        val session =
            object : BuddyKsefSession {
                override fun isActiveFor(profile: BuddyProfile) = sessionActive

                override suspend fun ensure(profile: BuddyProfile) = Unit
            }
        val engine =
            KsefSyncEngine(
                gateway =
                    object : BuddyKsefGateway {
                        override suspend fun queryReceived(
                            from: String,
                            to: String?,
                            pageOffset: Int,
                            pageSize: Int,
                        ) = MetadataPage(emptyList(), false, false, null)

                        override suspend fun downloadXml(ksefNumber: String) = ""
                    },
                syncState = InMemoryBuddySyncStateStore(),
                profiles = profiles,
                audit = InMemoryBuddyAuditLog(),
                calendar = calendarAt(),
            )
        val source = KsefBuddySource(engine, profiles, session, appearance)

        // Domyślnie: tylko po otwarciu aplikacji, bez użycia tokenu w tle.
        assertFalse(source.canSyncInBackground())
        sessionActive = true
        assertTrue(source.canSyncInBackground())
        sessionActive = false
        appearance.update { it.copy(automaticSync = true) }
        assertTrue(source.canSyncInBackground())
        profiles.deactivate()
        assertFalse(source.canSyncInBackground())
    }

    @Test
    fun environmentMapping_keepsMfDemoSeparateFromLocalDemo() {
        assertEquals(BuddyEnvironment.TEST, KsefEnvironment.TEST.toBuddyEnvironment())
        assertEquals(BuddyEnvironment.KSEF_DEMO, KsefEnvironment.DEMO.toBuddyEnvironment())
        assertEquals(BuddyEnvironment.PRODUCTION, KsefEnvironment.PRODUCTION.toBuddyEnvironment())
        assertEquals(
            BuddyProfile(BuddyEnvironment.KSEF_DEMO, "1111111111"),
            ksefProfile(KsefEnvironment.DEMO, "1111111111"),
        )
    }

    @Test
    fun credentials_toStringHidesToken() {
        val credentials = KsefCredentials(KsefEnvironment.TEST, "1111111111", "tajny-token")
        assertFalse("tajny" in credentials.toString())
        assertFalse("1111111111" in credentials.toString())
    }
}
