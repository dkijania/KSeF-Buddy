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

import android.content.Context
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.Mac
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import com.google.crypto.tink.mac.MacConfig
import java.security.KeyStore
import org.koin.mp.KoinPlatform

/**
 * Tink z kluczami w SharedPreferences zaszyfrowanymi kluczem głównym z Android Keystore. Pliki
 * kluczy są wykluczone z kopii zapasowej i transferu urządzeń (data_extraction_rules).
 */
class AndroidBuddyCipher(context: Context) : BuddyCipher {

    private val appContext = context.applicationContext

    @Volatile private var cachedAead: Aead? = null
    @Volatile private var cachedMac: Mac? = null

    private val aead: Aead
        get() =
            cachedAead
                ?: synchronized(this) {
                    cachedAead
                        ?: run {
                            AeadConfig.register()
                            keysetManager(AEAD_KEYSET, "AES256_GCM")
                                .keysetHandle
                                .getPrimitive(Aead::class.java)
                        }
                            .also { cachedAead = it }
                }

    private val mac: Mac
        get() =
            cachedMac
                ?: synchronized(this) {
                    cachedMac
                        ?: run {
                            MacConfig.register()
                            keysetManager(MAC_KEYSET, "HMAC_SHA256_256BITTAG")
                                .keysetHandle
                                .getPrimitive(Mac::class.java)
                        }
                            .also { cachedMac = it }
                }

    private fun keysetManager(name: String, template: String): AndroidKeysetManager =
        AndroidKeysetManager.Builder()
            .withSharedPref(appContext, name, KEYSET_PREF_FILE)
            .withKeyTemplate(KeyTemplates.get(template))
            .withMasterKeyUri(MASTER_KEY_URI)
            .build()

    override fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray = guarded {
        aead.encrypt(plaintext, associatedData)
    }

    override fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray = guarded {
        aead.decrypt(ciphertext, associatedData)
    }

    override fun lookupKey(value: String): String = guarded {
        mac.computeMac(value.encodeToByteArray()).toHex()
    }

    override fun resetKeys() {
        synchronized(this) {
            cachedAead = null
            cachedMac = null
            appContext
                .getSharedPreferences(KEYSET_PREF_FILE, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .commit()
            runCatching {
                KeyStore.getInstance("AndroidKeyStore").apply {
                    load(null)
                    deleteEntry(MASTER_KEY_ALIAS)
                }
            }
        }
    }

    private inline fun <T> guarded(block: () -> T): T =
        try {
            block()
        } catch (e: BuddyStorageUnavailableException) {
            throw e
        } catch (e: Exception) {
            throw BuddyStorageUnavailableException(e)
        }

    private companion object {
        const val KEYSET_PREF_FILE = "buddy_keysets"
        const val AEAD_KEYSET = "buddy_aead_keyset"
        const val MAC_KEYSET = "buddy_mac_keyset"
        const val MASTER_KEY_ALIAS = "buddy_master_key"
        const val MASTER_KEY_URI = "android-keystore://$MASTER_KEY_ALIAS"
    }
}

actual fun defaultBuddyCipher(): BuddyCipher =
    AndroidBuddyCipher(KoinPlatform.getKoin().get<Context>())
