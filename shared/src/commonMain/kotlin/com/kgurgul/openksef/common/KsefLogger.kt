/*
 * Copyright KG Soft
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

package com.kgurgul.openksef.common

// Zmodyfikowano na potrzeby KSeF Buddy (2026). Zob. NOTICE.

import co.touchlab.kermit.Logger
import co.touchlab.kermit.NoTagFormatter
import co.touchlab.kermit.Severity
import co.touchlab.kermit.loggerConfigInit
import co.touchlab.kermit.platformLogWriter
import com.kgurgul.openksef.data.remote.KsefApiException

object KsefLogger :
    Logger(
        config = loggerConfigInit(platformLogWriter(NoTagFormatter), minSeverity = Severity.Info),
        tag = "LeafletLogger",
    )

/**
 * Opis błędu bezpieczny do zapisania w logach: typ wyjątku i, dla błędów KSeF, kod HTTP oraz kody
 * błędów. Celowo pomija komunikat, treść odpowiedzi, adres URL i stos wywołań, bo mogą zawierać
 * NIP, numery faktur albo fragmenty tokenów.
 */
fun Throwable.toSafeLogDescription(): String =
    when (this) {
        is KsefApiException ->
            buildString {
                append("KsefApiException(status=").append(statusCode)
                if (errorCodes.isNotEmpty()) append(", codes=").append(errorCodes.joinToString())
                reasonCode?.let { append(", reason=").append(it) }
                append(')')
            }
        else -> this::class.simpleName ?: "Throwable"
    }
