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

/** Przypomnienie, które właśnie przypada, razem z oceną faktury. */
data class DueReminder(val reminder: BuddyReminder, val assessment: InvoiceAssessment)

/** Lokalne powiadomienia Buddy'ego. Na platformach bez wsparcia wszystkie operacje są pustymi. */
interface BuddyNotifier {
    /** True, gdy system pozwala aplikacji pokazywać powiadomienia (zgoda i włączony kanał). */
    fun canPostNotifications(): Boolean

    /**
     * Pokazuje przypomnienie dla faktury. Zwraca false, gdy system nie pozwala go pokazać: takie
     * przypomnienie nie jest traktowane jako doręczone.
     */
    fun showReminder(reminder: BuddyReminder, assessment: InvoiceAssessment): Boolean

    /**
     * Jedno zbiorcze powiadomienie dla kilku faktur naraz; kliknięcie otwiera listę. Zwraca false,
     * gdy system nie pozwala go pokazać.
     */
    fun showSummary(items: List<DueReminder>): Boolean

    /** Kanał „Nowe faktury”: [count] nowych dokumentów po synchronizacji w tle. */
    fun showNewInvoices(count: Int): Boolean

    /** Kanał „Problemy z połączeniem”: dane dawno nieodświeżone. */
    fun showSyncProblem(): Boolean

    /** Usuwa aktywne powiadomienie faktury, np. po oznaczeniu zapłaty. */
    fun cancel(localId: String)

    /** Usuwa wszystkie aktywne powiadomienia Buddy'ego (wylogowanie, usunięcie danych). */
    fun cancelAll()
}

/** Implementacja dla platform bez powiadomień Buddy'ego (desktop, iOS). */
object NoOpBuddyNotifier : BuddyNotifier {
    override fun canPostNotifications(): Boolean = false

    override fun showReminder(reminder: BuddyReminder, assessment: InvoiceAssessment): Boolean =
        false

    override fun showSummary(items: List<DueReminder>): Boolean = false

    override fun showNewInvoices(count: Int): Boolean = false

    override fun showSyncProblem(): Boolean = false

    override fun cancel(localId: String) = Unit

    override fun cancelAll() = Unit
}

expect fun defaultBuddyNotifier(): BuddyNotifier
