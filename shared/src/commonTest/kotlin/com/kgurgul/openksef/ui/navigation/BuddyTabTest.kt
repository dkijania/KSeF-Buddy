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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BuddyTabTest {

    @Test
    fun tabOf_onlyForTabScreens() {
        assertEquals(BuddyTab.INVOICES, BuddyTab.of(BuddyListKey))
        assertEquals(BuddyTab.REMINDERS, BuddyTab.of(BuddyReminderSettingsKey))
        assertEquals(BuddyTab.PROFILE, BuddyTab.of(BuddyProfileKey))
        assertNull(BuddyTab.of(BuddyDetailKey("local-1")))
        assertNull(BuddyTab.of(TokenGuideKey))
        assertNull(BuddyTab.of(null))
    }

    @Test
    fun selectTab_keepsInvoiceListAtTheBottom() {
        val backStack = mutableListOf<Any>(BuddyListKey)

        backStack.selectBuddyTab(BuddyTab.PROFILE)
        assertEquals(listOf<Any>(BuddyListKey, BuddyProfileKey), backStack)

        backStack.add(TokenGuideKey)
        backStack.selectBuddyTab(BuddyTab.REMINDERS)
        assertEquals(listOf<Any>(BuddyListKey, BuddyReminderSettingsKey), backStack)

        backStack.add(BuddyDetailKey("local-1"))
        backStack.selectBuddyTab(BuddyTab.INVOICES)
        assertEquals(listOf<Any>(BuddyListKey), backStack)
    }

    @Test
    fun selectTab_withoutInvoiceList_startsFromIt() {
        val backStack = mutableListOf<Any>(TokenGuideKey)

        backStack.selectBuddyTab(BuddyTab.PROFILE)

        assertEquals(listOf<Any>(BuddyListKey, BuddyProfileKey), backStack)
    }
}
