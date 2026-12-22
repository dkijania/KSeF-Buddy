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

package com.kgurgul.openksef.buddy.ui

import com.kgurgul.openksef.buddy.ui.guide.GuideLink
import com.kgurgul.openksef.buddy.ui.guide.findGuideLinks
import kotlin.test.Test
import kotlin.test.assertEquals

class GuideLinksTest {

    @Test
    fun govDomain_becomesHttpsLink_withoutTrailingDot() {
        val text = "Oficjalne informacje: ksef.podatki.gov.pl."
        val links = findGuideLinks(text)

        assertEquals(listOf(GuideLink(22..40, "https://ksef.podatki.gov.pl/")), links)
        assertEquals("ksef.podatki.gov.pl", text.substring(links.single().range))
    }

    @Test
    fun parenthesesAndRepeats_areFound() {
        val text = "(adres znajdziesz na ksef.podatki.gov.pl) i znowu ksef.podatki.gov.pl"

        assertEquals(2, findGuideLinks(text).size)
    }

    @Test
    fun otherDomains_areNotLinked() {
        assertEquals(emptyList(), findGuideLinks("example.com, ksef.gov.pl.evil.com, nogov.pl"))
    }
}
