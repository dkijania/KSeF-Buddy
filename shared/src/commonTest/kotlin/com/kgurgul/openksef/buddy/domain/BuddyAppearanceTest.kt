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

package com.kgurgul.openksef.buddy.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class BuddyAppearanceTest {

    @Test
    fun cleanName_removesControlCharsAndRepeatedSpaces() {
        assertEquals("Anna Maria ", BuddyAppearance.cleanName("  Anna\t\t Maria \n"))
        assertEquals("Ola", BuddyAppearance.cleanName("O\u0000la"))
        assertEquals("", BuddyAppearance.cleanName("   "))
    }

    @Test
    fun cleanName_limitsLength() {
        val long = "Ż".repeat(100)
        assertEquals(BuddyAppearance.MAX_NAME_LENGTH, BuddyAppearance.cleanName(long).length)
    }

    @Test
    fun inMemoryStore_updateAndReset() =
        kotlinx.coroutines.test.runTest {
            val store = InMemoryBuddyAppearanceStore()
            store.update { it.copy(name = "Ola", accent = AccentColor.PURPLE) }
            assertEquals(
                BuddyAppearance(name = "Ola", accent = AccentColor.PURPLE),
                store.appearance.value,
            )
            store.reset()
            assertEquals(BuddyAppearance(), store.appearance.value)
        }
}
