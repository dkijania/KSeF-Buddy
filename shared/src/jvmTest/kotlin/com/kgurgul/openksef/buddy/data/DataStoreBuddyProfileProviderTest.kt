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

package com.kgurgul.openksef.buddy.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.Path.Companion.toOkioPath

class DataStoreBuddyProfileProviderTest {

    private val dir = kotlin.io.path.createTempDirectory("buddy-profile").toFile()
    private val scopes = mutableListOf<CoroutineScope>()
    private val firm = BuddyProfile(BuddyEnvironment.KSEF_DEMO, "1111111111")

    @AfterTest
    fun tearDown() {
        scopes.forEach { it.cancel() }
        dir.deleteRecursively()
    }

    private fun newScope() = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it }

    private fun provider(scope: CoroutineScope) =
        DataStoreBuddyProfileProvider(
            PreferenceDataStoreFactory.createWithPath(scope = scope) {
                File(dir, BUDDY_PROFILE_FILE_NAME).toOkioPath()
            },
            scope,
        )

    @Test
    fun activeProfile_survivesRestart_andGenerationChanges() = runBlocking {
        val firstScope = newScope()
        val first = provider(firstScope)
        assertNull(withTimeout(10_000) { first.current() })
        val start = first.generation

        first.activate(firm)
        assertEquals(firm, first.currentOrNull)
        assertTrue(first.generation > start)
        val afterActivate = first.generation
        first.activate(firm)
        // Ten sam profil drugi raz nie przerywa trwającej synchronizacji.
        assertEquals(afterActivate, first.generation)
        firstScope.coroutineContext.job.cancelAndJoin()

        val secondScope = newScope()
        val second = provider(secondScope)
        assertEquals(firm, withTimeout(10_000) { second.current() })

        second.deactivate()
        assertNull(second.currentOrNull)
        second.invalidate()
        assertTrue(second.generation >= 2)
    }
}
