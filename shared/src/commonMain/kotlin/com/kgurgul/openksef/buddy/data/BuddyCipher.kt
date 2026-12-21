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

/**
 * Szyfrowanie rekordów Buddy'ego. Implementacje używają Tink (AEAD AES-256-GCM i HMAC-SHA256); na
 * Androidzie klucze są zaszyfrowane kluczem głównym z Android Keystore. Nie implementujemy własnej
 * kryptografii.
 *
 * Każda metoda zgłasza [BuddyStorageUnavailableException], gdy klucza nie da się użyć. Dane nie są
 * wtedy kasowane ani zapisywane jawnie.
 */
interface BuddyCipher {
    /** Szyfruje [plaintext]; [associatedData] wiąże szyfrogram z rekordem (np. jego id). */
    fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray

    fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray

    /**
     * Deterministyczny, kluczowany skrót (HMAC) do indeksu równości. Pozwala wykryć duplikat bez
     * zapisywania numeru KSeF jawnie.
     */
    fun lookupKey(value: String): String

    /**
     * Usuwa klucze Buddy'ego (również klucz główny w Keystore). Wywoływane tylko przy świadomym
     * usunięciu danych przez użytkownika; kolejne użycie tworzy nowe klucze.
     */
    fun resetKeys()
}

/** Klucz szyfrujący jest niedostępny albo dane nie dają się odszyfrować. */
class BuddyStorageUnavailableException(cause: Throwable? = null) :
    Exception("Buddy storage key unavailable", cause)

/** Domyślny szyfr platformy. */
expect fun defaultBuddyCipher(): BuddyCipher

internal fun ByteArray.toHex(): String =
    joinToString(separator = "") { byte -> (byte.toInt() and 0xFF).toString(16).padStart(2, '0') }
