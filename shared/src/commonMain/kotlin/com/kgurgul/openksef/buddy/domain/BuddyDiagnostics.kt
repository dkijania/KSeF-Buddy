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

import com.kgurgul.openksef.buddy.data.BuddyEnvironment
import kotlinx.datetime.toLocalDateTime

/** Wersja i rodzaj buildu; dostarcza aplikacja (Android) albo wartość domyślna. */
data class BuddyAppInfo(
    val versionName: String = "?",
    val buildType: String = "?",
    val platform: String = "?",
)

/**
 * Migawka diagnostyczna do ekranu „O aplikacji” i do skopiowania przy zgłaszaniu błędu. Zawiera
 * tylko liczby, daty techniczne i rodzaje zdarzeń: bez NIP, numerów, nazw i kwot.
 */
data class BuddyDiagnostics(
    val appInfo: BuddyAppInfo = BuddyAppInfo(),
    val environment: BuddyEnvironment? = null,
    val sync: BuddySyncState = BuddySyncState(),
    val invoiceCount: Int = 0,
    val pendingDocuments: Int = 0,
    val failedDocuments: Int = 0,
    val unsupportedDocuments: Int = 0,
    val automaticSync: Boolean = false,
    val notificationsAllowed: Boolean = true,
    val audit: List<AuditEntry> = emptyList(),
) {
    /** Tekst do schowka; czytelny dla człowieka i bez danych faktur. */
    fun toReport(maxAuditEntries: Int = 50): String = buildString {
        appendLine("KSeF Buddy ${appInfo.versionName} (${appInfo.buildType})")
        appendLine("Platforma: ${appInfo.platform}")
        appendLine("Baza: v$DATABASE_VERSION, parser FA: v$PARSER_VERSION")
        appendLine("Środowisko: ${environment?.name ?: "brak profilu"}")
        appendLine("Synchronizacja w tle: ${if (automaticSync) "automatyczna" else "po otwarciu"}")
        appendLine("Powiadomienia dozwolone: ${if (notificationsAllowed) "tak" else "nie"}")
        appendLine("Ostatni sukces: ${sync.lastSuccessAt.format()}")
        appendLine("Ostatnia próba: ${sync.lastAttemptAt.format()}")
        appendLine("Ostatni błąd: ${sync.lastFailureAt.format()}")
        appendLine("Problem: ${sync.problem?.name ?: "-"}")
        appendLine("Pierwszy import: ${if (sync.firstImportDone) "zakończony" else "nie"}")
        appendLine("Przegląd po imporcie: ${if (sync.initialReviewPending) "czeka" else "-"}")
        appendLine("Kursor (HWM): ${sync.cursor ?: "-"}")
        appendLine("Historia od: ${sync.historyFrom ?: "-"}")
        appendLine(
            "Faktury: $invoiceCount, czeka na XML: $pendingDocuments, " +
                "błąd pobrania: $failedDocuments, nieobsługiwany format: $unsupportedDocuments"
        )
        appendLine("Dziennik (najnowsze):")
        audit.take(maxAuditEntries).forEach { entry ->
            append("  ").append(entry.at.format()).append(' ').append(entry.event.name)
            entry.count?.let { append(" n=").append(it) }
            entry.code?.let { append(" http=").append(it) }
            appendLine()
        }
    }

    private fun kotlin.time.Instant?.format(): String =
        this?.toLocalDateTime(BuddyCalendar.WARSAW)?.let { time ->
            "${time.date} ${time.hour.pad()}:${time.minute.pad()}:${time.second.pad()}"
        } ?: "-"

    private fun Int.pad(): String = toString().padStart(2, '0')

    companion object {
        const val DATABASE_VERSION = 5
        const val PARSER_VERSION = com.kgurgul.openksef.buddy.data.xml.BuddyFaParser.VERSION
    }
}
