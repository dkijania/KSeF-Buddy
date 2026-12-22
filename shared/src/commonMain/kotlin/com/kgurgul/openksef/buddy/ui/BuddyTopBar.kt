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

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import openksef.shared.generated.resources.Res
import openksef.shared.generated.resources.buddy_about_open
import openksef.shared.generated.resources.buddy_logo
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Otwiera ekran „O aplikacji”; null, gdy nawigacja go nie udostępnia (np. w testach). */
val LocalOpenBuddyAbout = staticCompositionLocalOf<(() -> Unit)?> { null }

/**
 * Górny pasek ekranów Buddy'ego: logo, tytuł i przycisk „O aplikacji”. Jasne tło zamiast mocnego
 * koloru akcentu, żeby ekran był spokojniejszy dla oka.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuddyTopBar(
    title: String,
    navigationIcon: (@Composable () -> Unit)? = null,
    showAbout: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val openAbout = LocalOpenBuddyAbout.current.takeIf { showAbout }
    TopAppBar(
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (navigationIcon == null) {
                    Image(
                        painter = painterResource(Res.drawable.buddy_logo),
                        contentDescription = null,
                        modifier =
                            Modifier.padding(end = 10.dp)
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp)),
                    )
                }
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        navigationIcon = { navigationIcon?.invoke() },
        actions = {
            actions()
            if (openAbout != null) {
                IconButton(onClick = openAbout) {
                    Icon(
                        Icons.Outlined.Info,
                        contentDescription = stringResource(Res.string.buddy_about_open),
                    )
                }
            }
        },
        colors =
            TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                titleContentColor = MaterialTheme.colorScheme.onSurface,
                navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
    )
}
