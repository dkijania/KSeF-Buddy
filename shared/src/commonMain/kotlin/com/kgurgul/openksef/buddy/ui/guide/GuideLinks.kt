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

package com.kgurgul.openksef.buddy.ui.guide

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration

/** Adres w tekście: zakres znaków i URL, który otworzy przeglądarka. */
data class GuideLink(val range: IntRange, val url: String)

// Tylko domeny rządowe (gov.pl): instrukcja nie powinna prowadzić nigdzie indziej.
private val GOV_DOMAIN = Regex("""(?<![\w.-])(?:[a-z0-9-]+\.)+gov\.pl(?!\.?[\w-])""")

/** Znajduje w tekście adresy w domenie gov.pl i zamienia je na linki https. */
fun findGuideLinks(text: String): List<GuideLink> =
    GOV_DOMAIN.findAll(text).map { GuideLink(it.range, "https://${it.value}/") }.toList()

/** Tekst z klikalnymi adresami; kliknięcie otwiera przeglądarkę systemową. */
@Composable
fun rememberLinkedText(text: String): AnnotatedString {
    val linkColor = MaterialTheme.colorScheme.primary
    return remember(text, linkColor) {
        val styles =
            TextLinkStyles(
                style =
                    SpanStyle(
                        color = linkColor,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline,
                    )
            )
        buildAnnotatedString {
            append(text)
            findGuideLinks(text).forEach { link ->
                addLink(
                    LinkAnnotation.Url(link.url, styles),
                    link.range.first,
                    link.range.last + 1,
                )
            }
        }
    }
}
