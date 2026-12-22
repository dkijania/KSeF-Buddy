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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PhonelinkLock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kgurgul.openksef.ui.components.PrimaryTopAppBar
import kotlinx.coroutines.launch
import openksef.shared.generated.resources.Res
import openksef.shared.generated.resources.buddy_token_guide_1_body
import openksef.shared.generated.resources.buddy_token_guide_1_title
import openksef.shared.generated.resources.buddy_token_guide_2_body
import openksef.shared.generated.resources.buddy_token_guide_2_title
import openksef.shared.generated.resources.buddy_token_guide_3_body
import openksef.shared.generated.resources.buddy_token_guide_3_title
import openksef.shared.generated.resources.buddy_token_guide_4_body
import openksef.shared.generated.resources.buddy_token_guide_4_title
import openksef.shared.generated.resources.buddy_token_guide_5_body
import openksef.shared.generated.resources.buddy_token_guide_5_title
import openksef.shared.generated.resources.buddy_token_guide_6_body
import openksef.shared.generated.resources.buddy_token_guide_6_title
import openksef.shared.generated.resources.buddy_token_guide_back
import openksef.shared.generated.resources.buddy_token_guide_disclaimer
import openksef.shared.generated.resources.buddy_token_guide_done
import openksef.shared.generated.resources.buddy_token_guide_next
import openksef.shared.generated.resources.buddy_token_guide_step
import openksef.shared.generated.resources.buddy_token_guide_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private data class GuidePage(
    val icon: ImageVector,
    val title: StringResource,
    val body: StringResource,
)

private val PAGES =
    listOf(
        GuidePage(
            Icons.Filled.Key,
            Res.string.buddy_token_guide_1_title,
            Res.string.buddy_token_guide_1_body,
        ),
        GuidePage(
            Icons.AutoMirrored.Filled.Login,
            Res.string.buddy_token_guide_2_title,
            Res.string.buddy_token_guide_2_body,
        ),
        GuidePage(
            Icons.Filled.Add,
            Res.string.buddy_token_guide_3_title,
            Res.string.buddy_token_guide_3_body,
        ),
        GuidePage(
            Icons.Filled.Visibility,
            Res.string.buddy_token_guide_4_title,
            Res.string.buddy_token_guide_4_body,
        ),
        GuidePage(
            Icons.Filled.ContentCopy,
            Res.string.buddy_token_guide_5_title,
            Res.string.buddy_token_guide_5_body,
        ),
        GuidePage(
            Icons.Filled.PhonelinkLock,
            Res.string.buddy_token_guide_6_title,
            Res.string.buddy_token_guide_6_body,
        ),
    )

/**
 * Karuzela „Jak zdobyć token KSeF”. Treść statyczna, bez stanu poza pozycją strony, więc bez
 * ViewModelu. Zaleca token tylko z uprawnieniem do przeglądania faktur.
 */
@Composable
fun TokenGuideScreen(onClose: () -> Unit) {
    val pagerState = rememberPagerState(pageCount = { PAGES.size })
    val scope = rememberCoroutineScope()
    val isLast = pagerState.currentPage == PAGES.lastIndex

    Scaffold(
        topBar = {
            PrimaryTopAppBar(
                title = stringResource(Res.string.buddy_token_guide_title),
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            HorizontalPager(state = pagerState, modifier = Modifier.weight(1f)) { index ->
                GuidePageContent(page = PAGES[index], index = index)
            }
            PageIndicator(count = PAGES.size, current = pagerState.currentPage)
            Text(
                text = rememberLinkedText(stringResource(Res.string.buddy_token_guide_disclaimer)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                    },
                    enabled = pagerState.currentPage > 0,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(Res.string.buddy_token_guide_back))
                }
                Button(
                    onClick = {
                        if (isLast) {
                            onClose()
                        } else {
                            scope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage + 1)
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        stringResource(
                            if (isLast) Res.string.buddy_token_guide_done
                            else Res.string.buddy_token_guide_next
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun GuidePageContent(page: GuidePage, index: Int) {
    Column(
        modifier =
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(32.dp))
        Box(
            modifier =
                Modifier.size(96.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = page.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(48.dp),
            )
        }
        Spacer(Modifier.height(24.dp))
        Text(
            text = stringResource(Res.string.buddy_token_guide_step, index + 1, PAGES.size),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = stringResource(page.title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp),
        )
        Text(
            text = rememberLinkedText(stringResource(page.body)),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 16.dp),
        )
    }
}

@Composable
private fun PageIndicator(count: Int, current: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        repeat(count) { index ->
            Box(
                modifier =
                    Modifier.padding(horizontal = 4.dp)
                        .size(if (index == current) 10.dp else 8.dp)
                        .background(
                            if (index == current) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant,
                            CircleShape,
                        )
            )
        }
    }
}
