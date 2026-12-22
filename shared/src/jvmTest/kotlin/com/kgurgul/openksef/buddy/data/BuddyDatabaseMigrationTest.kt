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

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.kgurgul.openksef.buddy.testInvoice
import com.kgurgul.openksef.data.local.db.AppDatabase
import com.kgurgul.openksef.data.local.db.getRoomDatabase
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Migracje 2 -> 3 -> 4 -> 5 dodają tabele i kolumny Buddy'ego i zostawiają dane (bez destrukcji).
 */
class BuddyDatabaseMigrationTest {

    private val dir: File = Files.createTempDirectory("buddy-migration").toFile()
    private val dbFile = File(dir, "migration.db")

    private val helper =
        MigrationTestHelper(
            schemaDirectoryPath = File("schemas").toPath(),
            databasePath = dbFile.toPath(),
            driver = BundledSQLiteDriver(),
            databaseClass = AppDatabase::class,
        )

    @AfterTest
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `migrations 2 to 5 keep existing data and add buddy tables`() {
        helper.createDatabase(2).apply {
            execSQL(
                "INSERT INTO seller_config (id, name, address, bankAccount, bankSwift, bankName) " +
                    "VALUES (0, 'Fikcyjny Sprzedawca', 'ul. Testowa 1', '', '', '')"
            )
            close()
        }

        helper.runMigrationsAndValidate(5).close()

        val db = getRoomDatabase(Room.databaseBuilder<AppDatabase>(name = dbFile.absolutePath))
        try {
            runBlocking {
                assertEquals("Fikcyjny Sprzedawca", db.sellerConfigDao().get().first()?.name)
                val store =
                    RoomBuddyInvoiceStore(
                        db.buddyDao(),
                        JvmBuddyCipher(File(dir, "keys")),
                        BuddyProfile.DEMO,
                    )
                store.upsert(listOf(testInvoice(1)))
                assertEquals(1, store.invoices.first().size)
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun `migration 4 to 5 keeps sync state and adds details and audit`() {
        helper.createDatabase(4).apply {
            execSQL(
                "INSERT INTO buddy_sync_state " +
                    "(profileId, lastAttemptAt, lastSuccessAt, lastFailureAt, firstImportDone) " +
                    "VALUES ('profil-testowy', 1000, 1000, NULL, 1)"
            )
            close()
        }

        helper.runMigrationsAndValidate(5).close()

        val db = getRoomDatabase(Room.databaseBuilder<AppDatabase>(name = dbFile.absolutePath))
        try {
            runBlocking {
                val state = db.buddyDao().syncState("profil-testowy")
                assertEquals(true, state?.firstImportDone)
                assertEquals("{}", state?.details)
                assertEquals(0, db.buddyDao().observeAudit("profil-testowy", 10).first().size)
            }
        } finally {
            db.close()
        }
    }
}
