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

import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn

/**
 * Jedno źródło „teraz” i „dziś” dla Buddy'ego. Dzień kalendarzowy zawsze według czasu w Warszawie,
 * niezależnie od strefy ustawionej w telefonie. Zegar jest wstrzykiwany, więc testy i demo mogą go
 * podmienić.
 */
class BuddyCalendar(
    private val clock: Clock = Clock.System,
    val timeZone: TimeZone = WARSAW,
) {
    fun now(): Instant = clock.now()

    fun today(): LocalDate = clock.todayIn(timeZone)

    /** Bieżąca data i godzina w Warszawie. */
    fun nowLocal(): LocalDateTime = clock.now().toLocalDateTime(timeZone)

    companion object {
        val WARSAW: TimeZone = TimeZone.of("Europe/Warsaw")
    }
}
