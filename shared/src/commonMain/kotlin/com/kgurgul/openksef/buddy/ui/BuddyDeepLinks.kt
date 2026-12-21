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

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Prośby o otwarcie szczegółów faktury spoza kompozycji, np. po kliknięciu powiadomienia. Platforma
 * zgłasza identyfikator techniczny, a nawigacja go zużywa.
 */
class BuddyDeepLinks {
    private val _pendingInvoice = MutableStateFlow<String?>(null)
    val pendingInvoice: StateFlow<String?> = _pendingInvoice

    fun openInvoice(localId: String) {
        _pendingInvoice.value = localId
    }

    fun consume(localId: String) {
        _pendingInvoice.compareAndSet(localId, null)
    }

    private val _pendingList = MutableStateFlow(false)

    /** Prośba o otwarcie listy faktur (powiadomienie zbiorcze). */
    val pendingList: StateFlow<Boolean> = _pendingList

    fun openList() {
        _pendingList.value = true
    }

    fun consumeList() {
        _pendingList.value = false
    }
}
