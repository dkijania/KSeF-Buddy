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

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Środowisko danych. Dane różnych środowisk nigdy się nie mieszają. */
enum class BuddyEnvironment {
    /** Lokalne demo w buildzie debug, bez sieci. */
    DEMO,
    TEST,
    /** Środowisko przedprodukcyjne MF (api-demo); inne niż lokalne [DEMO]. */
    KSEF_DEMO,
    PRODUCTION,
}

/**
 * Profil firmy: środowisko i kontekst (np. NIP firmy w KSeF). Do bazy trafia tylko kluczowany skrót
 * profilu, nie sam kontekst.
 */
data class BuddyProfile(val environment: BuddyEnvironment, val context: String) {
    /** Wartość, z której [BuddyCipher.lookupKey] liczy identyfikator profilu w bazie. */
    internal val lookupValue: String
        get() = "profile|${environment.name}|$context"

    override fun toString(): String = "BuddyProfile(${environment.name})"

    companion object {
        val DEMO = BuddyProfile(BuddyEnvironment.DEMO, "demo")
    }
}

/** Generacja profilu zmieniła się w trakcie pracy (wylogowanie, inna firma, usunięcie danych). */
class BuddyProfileChangedException : Exception("Profil zmienił się w trakcie pracy")

/**
 * Aktywny profil Buddy'ego: lokalne demo albo firma zalogowana do KSeF. Magazyny zawsze czytają i
 * zapisują dane aktywnego profilu.
 *
 * [generation] rośnie przy każdej zmianie profilu i przy usunięciu danych. Synchronizacja
 * zapamiętuje generację na starcie i sprawdza ją przed każdym zapisem i alertem, więc zadanie
 * rozpoczęte przed wylogowaniem niczego nie przywróci.
 */
interface BuddyProfileProvider {
    /**
     * Aktywny profil; null, gdy nie wybrano demo ani nie zalogowano firmy. Emituje po wczytaniu.
     */
    val profiles: Flow<BuddyProfile?>

    /** Ostatnio znany profil, bez czekania na odczyt z dysku. */
    val currentOrNull: BuddyProfile?

    val generation: Long

    /** Profil po wczytaniu stanu z dysku. */
    suspend fun current(): BuddyProfile?

    suspend fun activate(profile: BuddyProfile)

    suspend fun deactivate()

    /** Unieważnia trwające zadania bez zmiany profilu (np. po usunięciu danych). */
    fun invalidate()
}

/** Profil aktywny albo [BuddyNoActiveProfileException]. */
suspend fun BuddyProfileProvider.require(): BuddyProfile =
    current() ?: throw BuddyNoActiveProfileException()

/** Rzuca [BuddyProfileChangedException], gdy od [expected] zmieniła się generacja. */
fun BuddyProfileProvider.ensureGeneration(expected: Long) {
    if (generation != expected) throw BuddyProfileChangedException()
}

class BuddyNoActiveProfileException : Exception("Brak aktywnego profilu")

/** Profil w pamięci; w testach i w trybie demo bez zapisu na dysku. */
class InMemoryBuddyProfileProvider(initial: BuddyProfile? = BuddyProfile.DEMO) :
    BuddyProfileProvider {
    private val state = MutableStateFlow(initial)
    private var gen = 0L

    override val profiles: Flow<BuddyProfile?> = state
    override val currentOrNull: BuddyProfile?
        get() = state.value

    override val generation: Long
        get() = gen

    override suspend fun current(): BuddyProfile? = state.value

    override suspend fun activate(profile: BuddyProfile) {
        gen++
        state.value = profile
    }

    override suspend fun deactivate() {
        gen++
        state.value = null
    }

    override fun invalidate() {
        gen++
    }
}

/** Klucze profilu w bazie liczone z aktywnego profilu, z pamięcią podręczną ostatniego wyniku. */
internal class BuddyProfileKeys(
    private val cipher: BuddyCipher,
    private val profiles: BuddyProfileProvider,
) {
    private var cache: Pair<BuddyProfile, String>? = null

    fun keyOf(profile: BuddyProfile): String =
        cache?.takeIf { it.first == profile }?.second
            ?: cipher.lookupKey(profile.lookupValue).also { cache = profile to it }

    suspend fun current(): String = keyOf(profiles.require())

    /**
     * Klucz aktywnego profilu albo null, gdy nikt nie jest zalogowany (np. pierwsze uruchomienie po
     * aktualizacji). Odczyty w tle zwracają wtedy wartości domyślne zamiast wyjątku.
     */
    suspend fun currentOrNull(): String? = profiles.current()?.let(::keyOf)

    /** Klucz aktywnego profilu; null, gdy profilu brak. */
    val keys: Flow<String?> =
        profiles.profiles.map { profile -> profile?.let(::keyOf) }.distinctUntilChanged()

    fun reset() {
        cache = null
    }
}
