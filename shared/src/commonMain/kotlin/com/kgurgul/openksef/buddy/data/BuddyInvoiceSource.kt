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

package com.kgurgul.openksef.buddy.data

import com.kgurgul.openksef.buddy.domain.BuddyInvoice

/**
 * Wąski interfejs odczytu faktur zakupowych (rola nabywcy, KSeF `Subject2`) dla ekranów i workerów
 * Buddy'ego. Nie ma tu żadnej operacji wystawiania ani wysyłki faktur.
 *
 * Implementacje: lokalne demo (tylko build debug) i, w etapie 4, synchronizacja z KSeF.
 */
interface BuddyInvoiceSource {
    /** True, gdy źródło podaje dane przykładowe; ekran pokazuje wtedy baner „Dane przykładowe”. */
    val isSampleData: Boolean

    /** Profil, do którego należą dokumenty tego źródła. Dane innych profili są niewidoczne. */
    val profile: BuddyProfile

    /** Pobiera aktualny zestaw faktur otrzymanych. Może zwrócić dokumenty już znane. */
    suspend fun fetchReceivedInvoices(): List<BuddyInvoice>
}

/**
 * Akcje dostępne tylko w buildzie debug. W release nie ma implementacji, więc przyciski demo i
 * testowe przypomnienie się nie pojawiają.
 */
interface BuddyDebugActions {
    /** Dodaje do źródła demo nową fikcyjną fakturę, widoczną po kolejnym imporcie. */
    fun addSimulatedInvoice()
}
