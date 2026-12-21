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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import openksef.shared.generated.resources.Res
import openksef.shared.generated.resources.buddy_action_delete
import openksef.shared.generated.resources.buddy_action_delete_data
import openksef.shared.generated.resources.buddy_action_retry
import openksef.shared.generated.resources.buddy_delete_data_body
import openksef.shared.generated.resources.buddy_delete_data_title
import openksef.shared.generated.resources.buddy_dialog_cancel
import openksef.shared.generated.resources.buddy_storage_unavailable_body
import openksef.shared.generated.resources.buddy_storage_unavailable_title
import org.jetbrains.compose.resources.stringResource

/** Stan wymagający działania: dane są, ale nie da się ich odszyfrować. Nic nie jest kasowane. */
@Composable
internal fun StorageUnavailableCard(onRetryClick: () -> Unit, onDeleteClick: () -> Unit) {
    Card(
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(Res.string.buddy_storage_unavailable_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(Res.string.buddy_storage_unavailable_body),
                style = MaterialTheme.typography.bodyMedium,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onRetryClick) {
                    Text(stringResource(Res.string.buddy_action_retry))
                }
                OutlinedButton(onClick = onDeleteClick) {
                    Text(stringResource(Res.string.buddy_action_delete_data))
                }
            }
        }
    }
}

/** Potwierdzenie usunięcia danych z telefonu. */
@Composable
internal fun DeleteDataDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.buddy_delete_data_title)) },
        text = { Text(stringResource(Res.string.buddy_delete_data_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(Res.string.buddy_action_delete),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.buddy_dialog_cancel)) }
        },
    )
}
