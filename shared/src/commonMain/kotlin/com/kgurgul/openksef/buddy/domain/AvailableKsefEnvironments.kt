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

import com.kgurgul.openksef.domain.model.KsefEnvironment

/**
 * Środowiska KSeF dostępne na ekranie logowania. Wersja dla użytkowniczki (release) ma tylko
 * produkcję; TEST i DEMO zostają w wersji deweloperskiej (debug).
 */
data class AvailableKsefEnvironments(val values: List<KsefEnvironment>) {
    init {
        require(values.isNotEmpty()) { "Potrzebne jest co najmniej jedno środowisko" }
    }

    companion object {
        val ALL = AvailableKsefEnvironments(KsefEnvironment.entries)
        val PRODUCTION_ONLY = AvailableKsefEnvironments(listOf(KsefEnvironment.PRODUCTION))
    }
}
