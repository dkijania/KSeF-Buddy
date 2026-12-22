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

import com.kgurgul.openksef.buddy.data.BuddyProfileProvider

/**
 * Kończy sesję KSeF przed zmianą tokenu. Oddzielone od warstwy sieci, żeby profil dało się testować
 * bez KSeF.
 */
fun interface BuddySessionCloser {
    suspend fun closeSession()
}

/** Zapomina token KSeF zapamiętany na telefonie (nie dotyczy danych faktur). */
fun interface BuddyCredentialsForgetter {
    suspend fun forget()
}

/**
 * „Wyloguj”: kończy sesję, zapomina zapamiętany token, wyłącza powiadomienia i odpina profil.
 * Faktury, decyzje i notatki zostają zaszyfrowane na telefonie i wrócą po ponownym zalogowaniu do
 * tej samej firmy. Usunięcie danych to osobna akcja.
 */
class LogoutBuddyInteractor(
    private val sessionCloser: BuddySessionCloser,
    private val credentials: BuddyCredentialsForgetter,
    private val notifier: BuddyNotifier,
    private val profiles: BuddyProfileProvider,
    private val audit: BuddyAuditLog,
    private val calendar: BuddyCalendar,
) {
    suspend operator fun invoke() {
        audit.recordQuietly(AuditEntry(calendar.now(), AuditEvent.LOGGED_OUT))
        // Najpierw odcinamy trwającą synchronizację, potem sieć i token.
        profiles.deactivate()
        notifier.cancelAll()
        runCatching { sessionCloser.closeSession() }
        credentials.forget()
    }
}
