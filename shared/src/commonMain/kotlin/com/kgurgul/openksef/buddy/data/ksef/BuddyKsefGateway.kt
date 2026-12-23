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

package com.kgurgul.openksef.buddy.data.ksef

import com.kgurgul.openksef.buddy.domain.KSEF_DOCUMENTS_PER_HOUR
import com.kgurgul.openksef.domain.money.Money
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlinx.datetime.LocalDate

/** Metadane faktury otrzymanej (rola nabywcy) z `POST /invoices/query/metadata`. */
data class RemoteInvoiceMeta(
    val ksefNumber: String,
    val invoiceNumber: String,
    val sellerName: String,
    val sellerNip: String,
    val issueDate: LocalDate?,
    /** Data trwałego zapisu w KSeF, w pełnej precyzji z odpowiedzi. */
    val permanentStorageDate: String?,
    val grossAmount: Money,
    val currency: String,
    /** Rodzaj z KSeF: `Vat`, `Kor`, `Zal`, `Roz`, `Upr`, `KorZal`, `KorRoz`... */
    val invoiceType: String?,
)

/**
 * @property hwm granica kompletności (`permanentStorageHwmDate`); null, gdy KSeF jej nie podał
 * @property isTruncated osiągnięto limit rekordów dla jednego zestawu filtrów
 */
data class MetadataPage(
    val items: List<RemoteInvoiceMeta>,
    val hasMore: Boolean,
    val isTruncated: Boolean,
    val hwm: String?,
)

/**
 * Wąski dostęp do KSeF dla synchronizacji: tylko odczyt faktur otrzymanych. Implementacja dba o
 * sesję; błędy zamienia na [BuddyKsefException].
 */
interface BuddyKsefGateway {
    /**
     * Strona metadanych faktur otrzymanych (`Subject2`) według daty trwałego zapisu, rosnąco,
     * ograniczona do HWM.
     *
     * @param from początek okna (włącznie)
     * @param to koniec okna; null oznacza „do HWM”
     */
    suspend fun queryReceived(
        from: String,
        to: String?,
        pageOffset: Int,
        pageSize: Int,
    ): MetadataPage

    /** Treść XML faktury. */
    suspend fun downloadXml(ksefNumber: String): String
}

/** Błąd komunikacji z KSeF bez treści odpowiedzi (może zawierać dane dokumentów). */
class BuddyKsefException(
    val kind: Kind,
    val httpStatus: Int? = null,
    val retryAfterSeconds: Int? = null,
) : Exception("KSeF: $kind${httpStatus?.let { " ($it)" }.orEmpty()}") {
    enum class Kind {
        /** 401 lub brak poświadczeń: trzeba zalogować się ponownie. */
        UNAUTHORIZED,
        /** 403: brak uprawnień. */
        FORBIDDEN,
        /** 429. */
        RATE_LIMITED,
        /** 404: dokument niedostępny. */
        NOT_FOUND,
        /** Inny błąd 4xx: zapytanie odrzucone. */
        REJECTED,
        /** 5xx. */
        SERVER,
        /** Brak internetu, przekroczony czas, zerwane połączenie. */
        NETWORK,
    }
}

/**
 * Założenia synchronizacji. Limity KSeF (pobieranie metadanych 20/h, faktur 64/h i 16/min) są
 * współdzielone przez wszystkie aplikacje firmy, więc jeden przebieg używa tylko ich części.
 */
data class KsefSyncPolicy(
    /** Pierwszy import: tyle wstecz według daty trwałego zapisu. */
    val initialHistory: Duration = 30.days,
    /** Najdłuższe okno jednego zapytania (KSeF przyjmuje do 100 dni). */
    val maxWindow: Duration = 90.days,
    val pageSize: Int = 100,
    /** Zapytania o metadane na jeden przebieg. */
    val maxMetadataRequests: Int = 8,
    /** Pobrania XML na jeden przebieg; reszta czeka w kolejce. */
    val maxDocumentsPerRun: Int = 60,
    /** Pobrania XML na godzinę (okno ruchome), zob. [KSEF_DOCUMENTS_PER_HOUR]. */
    val documentsPerHour: Int = KSEF_DOCUMENTS_PER_HOUR,
    /** Odstęp między pobraniami XML (15 na minutę przy limicie 16). */
    val documentSpacing: Duration = 4.seconds,
    /** Na 429 czekamy w tym samym przebiegu najwyżej tyle; dłużej oznacza „dokończ później”. */
    val maxInlineRetryAfter: Duration = 60.seconds,
    /** Ponowienia po błędzie sieci lub 5xx z narastającym odstępem. */
    val transientRetries: Int = 2,
    val transientBackoff: Duration = 2.seconds,
)
