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

package com.kgurgul.openksef.data.local.db

// Zmodyfikowano na potrzeby KSeF Buddy (2026). Zob. NOTICE.

import androidx.room.AutoMigration
import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.TypeConverters
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.kgurgul.openksef.buddy.data.db.BuddyAuditEntity
import com.kgurgul.openksef.buddy.data.db.BuddyDao
import com.kgurgul.openksef.buddy.data.db.BuddyDecisionEntity
import com.kgurgul.openksef.buddy.data.db.BuddyInvoiceEntity
import com.kgurgul.openksef.buddy.data.db.BuddyNotificationEventEntity
import com.kgurgul.openksef.buddy.data.db.BuddyReminderSettingsEntity
import com.kgurgul.openksef.buddy.data.db.BuddySyncStateEntity
import kotlinx.coroutines.Dispatchers

const val DATABASE_FILE_NAME = "openksef.db"

@Database(
    entities =
        [
            InvoiceTemplateEntity::class,
            SellerConfigEntity::class,
            BuddyInvoiceEntity::class,
            BuddyDecisionEntity::class,
            BuddyReminderSettingsEntity::class,
            BuddyNotificationEventEntity::class,
            BuddySyncStateEntity::class,
            BuddyAuditEntity::class,
        ],
    version = 5,
    // 1 -> 2: seller bank account and EU buyer identification of templates.
    // 2 -> 3: KSeF Buddy tables (only adds tables; no destructive migration).
    // 3 -> 4: KSeF Buddy notification log and sync state (only adds tables).
    // 4 -> 5: KSeF Buddy sync details column (default '{}') and audit table (only adds).
    autoMigrations =
        [
            AutoMigration(from = 1, to = 2),
            AutoMigration(from = 2, to = 3),
            AutoMigration(from = 3, to = 4),
            AutoMigration(from = 4, to = 5),
        ],
)
@TypeConverters(InvoiceTemplateItemConverter::class)
@ConstructedBy(AppDatabaseConstructor::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun invoiceTemplateDao(): InvoiceTemplateDao

    abstract fun sellerConfigDao(): SellerConfigDao

    abstract fun buddyDao(): BuddyDao
}

// The compiler generates the `actual` implementations per platform.
@Suppress(
    "KotlinNoActualForExpect",
    "NO_ACTUAL_FOR_EXPECT",
    "EXPECT_ACTUAL_CLASSIFIERS_ARE_IN_BETA",
)
expect object AppDatabaseConstructor : RoomDatabaseConstructor<AppDatabase> {
    override fun initialize(): AppDatabase
}

/** Platform specific [RoomDatabase.Builder] pointing at the on-disk database file. */
expect fun getDatabaseBuilder(): RoomDatabase.Builder<AppDatabase>

fun getRoomDatabase(builder: RoomDatabase.Builder<AppDatabase>): AppDatabase =
    builder.setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.Default).build()
