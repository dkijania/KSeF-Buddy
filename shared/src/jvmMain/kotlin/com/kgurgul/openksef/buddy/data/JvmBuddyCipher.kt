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

import com.google.crypto.tink.Aead
import com.google.crypto.tink.InsecureSecretKeyAccess
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.Mac
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.TinkJsonProtoKeysetFormat
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.mac.MacConfig
import java.io.File

/**
 * Tink na desktopie. JVM nie ma przenośnego magazynu kluczy systemu, więc klucze leżą w pliku obok
 * bazy (jak token upstreamu). Ścieżka Buddy na desktopie nie ma jeszcze źródła faktur; ta klasa
 * służy też testom. Dla [keysetDir] == null klucze żyją tylko w pamięci.
 */
class JvmBuddyCipher(private val keysetDir: File?) : BuddyCipher {

    private var cachedAead: Aead? = null
    private var cachedMac: Mac? = null

    private val aead: Aead
        @Synchronized
        get() =
            cachedAead
                ?: run {
                    AeadConfig.register()
                    handle(AEAD_FILE, "AES256_GCM")
                        .getPrimitive(RegistryConfiguration.get(), Aead::class.java)
                }
                    .also { cachedAead = it }

    private val mac: Mac
        @Synchronized
        get() =
            cachedMac
                ?: run {
                    MacConfig.register()
                    handle(MAC_FILE, "HMAC_SHA256_256BITTAG")
                        .getPrimitive(RegistryConfiguration.get(), Mac::class.java)
                }
                    .also { cachedMac = it }

    @Synchronized
    override fun resetKeys() {
        cachedAead = null
        cachedMac = null
        keysetDir?.let { dir ->
            File(dir, AEAD_FILE).delete()
            File(dir, MAC_FILE).delete()
        }
    }

    private fun handle(fileName: String, template: String): KeysetHandle {
        val file = keysetDir?.let { File(it, fileName) }
        if (file != null && file.exists()) {
            return TinkJsonProtoKeysetFormat.parseKeyset(
                file.readText(),
                InsecureSecretKeyAccess.get(),
            )
        }
        val handle = KeysetHandle.generateNew(KeyTemplates.get(template))
        if (file != null) {
            file.parentFile?.mkdirs()
            file.writeText(
                TinkJsonProtoKeysetFormat.serializeKeyset(handle, InsecureSecretKeyAccess.get())
            )
        }
        return handle
    }

    override fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray = guarded {
        aead.encrypt(plaintext, associatedData)
    }

    override fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray = guarded {
        aead.decrypt(ciphertext, associatedData)
    }

    override fun lookupKey(value: String): String = guarded {
        mac.computeMac(value.encodeToByteArray()).toHex()
    }

    private inline fun <T> guarded(block: () -> T): T =
        try {
            block()
        } catch (e: Exception) {
            throw BuddyStorageUnavailableException(e)
        }

    private companion object {
        const val AEAD_FILE = "buddy_aead_keyset.json"
        const val MAC_FILE = "buddy_mac_keyset.json"
    }
}

actual fun defaultBuddyCipher(): BuddyCipher =
    JvmBuddyCipher(File(System.getProperty("user.home"), ".openksef/buddy"))
