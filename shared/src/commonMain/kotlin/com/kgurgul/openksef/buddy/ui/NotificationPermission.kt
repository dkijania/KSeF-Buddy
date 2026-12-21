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

import androidx.compose.runtime.Composable

/**
 * Zwraca funkcję, która prosi o zgodę na powiadomienia (Android 13+) i wywołuje [onResult]. Gdy
 * zgoda nie jest potrzebna albo już jest, [onResult] dostaje od razu wynik. Odmowa niczego nie
 * blokuje: lista i szczegóły działają bez powiadomień.
 */
@Composable
expect fun rememberNotificationPermissionRequester(onResult: (granted: Boolean) -> Unit): () -> Unit

/** Zwraca funkcję otwierającą systemowe ustawienia powiadomień aplikacji (po odmowie zgody). */
@Composable expect fun rememberOpenNotificationSettings(): () -> Unit
