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

package com.kgurgul.openksef.buddy.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Faktura Buddy'ego. Jawne są tylko losowy [id], [profileId] i [lookupKey] (HMAC numeru KSeF w
 * profilu); dane dokumentu leżą w zaszyfrowanym [payload].
 */
@Entity(
    tableName = "buddy_invoice",
    indices = [Index(value = ["profileId", "lookupKey"], unique = true)],
)
class BuddyInvoiceEntity(
    @PrimaryKey val id: String,
    val profileId: String,
    val lookupKey: String,
    val payload: ByteArray,
    /** Kolejność dodania; tylko do stabilnego porządku, bez znaczenia biznesowego. */
    val position: Long,
)

/** Decyzja lokalna pod kluczem faktury, zapisana osobno od dokumentu. */
@Entity(tableName = "buddy_decision")
class BuddyDecisionEntity(@PrimaryKey val invoiceId: String, val payload: ByteArray)

/** Ustawienia przypomnień profilu (bez danych faktur, więc jawny JSON). */
@Entity(tableName = "buddy_reminder_settings")
class BuddyReminderSettingsEntity(@PrimaryKey val profileId: String, val json: String)

/** Doręczone powiadomienie; klucz zawiera tylko losowy id faktury i dzień albo godzinę. */
@Entity(tableName = "buddy_notification_event", primaryKeys = ["profileId", "eventKey"])
class BuddyNotificationEventEntity(val profileId: String, val eventKey: String, val day: String)

/**
 * Stan odświeżania profilu: znaczniki czasu i [details] (JSON: kursor HWM, zakres historii,
 * problem). Bez danych faktur.
 */
@Entity(tableName = "buddy_sync_state")
class BuddySyncStateEntity(
    @PrimaryKey val profileId: String,
    val lastAttemptAt: Long?,
    val lastSuccessAt: Long?,
    val lastFailureAt: Long?,
    val firstImportDone: Boolean,
    @ColumnInfo(defaultValue = "{}") val details: String = "{}",
)

/**
 * Wpis dziennika zdarzeń: rodzaj, liczba i kod HTTP. Bez treści odpowiedzi KSeF i bez danych
 * faktur.
 */
@Entity(tableName = "buddy_audit", indices = [Index("profileId")])
class BuddyAuditEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: String,
    val at: Long,
    val event: String,
    val count: Int?,
    val code: Int?,
)

@Dao
abstract class BuddyDao {

    @Query("SELECT * FROM buddy_invoice WHERE profileId = :profileId ORDER BY position")
    abstract fun observeInvoices(profileId: String): Flow<List<BuddyInvoiceEntity>>

    @Query(
        "SELECT d.* FROM buddy_decision d INNER JOIN buddy_invoice i ON i.id = d.invoiceId " +
            "WHERE i.profileId = :profileId"
    )
    abstract fun observeDecisions(profileId: String): Flow<List<BuddyDecisionEntity>>

    @Query("SELECT * FROM buddy_invoice WHERE profileId = :profileId")
    abstract suspend fun invoices(profileId: String): List<BuddyInvoiceEntity>

    @Query("SELECT COALESCE(MAX(position), 0) FROM buddy_invoice")
    abstract suspend fun maxPosition(): Long

    @Query("SELECT COUNT(*) FROM buddy_invoice WHERE id = :id AND profileId = :profileId")
    abstract suspend fun countInvoice(id: String, profileId: String): Int

    @Insert abstract suspend fun insertInvoices(invoices: List<BuddyInvoiceEntity>)

    @Update abstract suspend fun updateInvoices(invoices: List<BuddyInvoiceEntity>)

    /** Import w jednej transakcji: albo wszystkie faktury, albo żadna. */
    @Transaction
    open suspend fun applyImport(
        toInsert: List<BuddyInvoiceEntity>,
        toUpdate: List<BuddyInvoiceEntity>,
    ) {
        if (toInsert.isNotEmpty()) insertInvoices(toInsert)
        if (toUpdate.isNotEmpty()) updateInvoices(toUpdate)
    }

    @Query("SELECT * FROM buddy_decision WHERE invoiceId = :invoiceId")
    abstract suspend fun decision(invoiceId: String): BuddyDecisionEntity?

    @Upsert abstract suspend fun upsertDecision(decision: BuddyDecisionEntity)

    @Query("DELETE FROM buddy_decision WHERE invoiceId = :invoiceId")
    abstract suspend fun deleteDecision(invoiceId: String)

    @Query("SELECT * FROM buddy_reminder_settings WHERE profileId = :profileId")
    abstract fun observeSettings(profileId: String): Flow<BuddyReminderSettingsEntity?>

    @Query("SELECT * FROM buddy_reminder_settings WHERE profileId = :profileId")
    abstract suspend fun settings(profileId: String): BuddyReminderSettingsEntity?

    @Upsert abstract suspend fun upsertSettings(settings: BuddyReminderSettingsEntity)

    @Query(
        "DELETE FROM buddy_decision WHERE invoiceId IN " +
            "(SELECT id FROM buddy_invoice WHERE profileId = :profileId)"
    )
    abstract suspend fun deleteDecisionsOfProfile(profileId: String)

    @Query("DELETE FROM buddy_invoice WHERE profileId = :profileId")
    abstract suspend fun deleteInvoicesOfProfile(profileId: String)

    @Query("DELETE FROM buddy_reminder_settings WHERE profileId = :profileId")
    abstract suspend fun deleteSettingsOfProfile(profileId: String)

    @Query(
        "SELECT eventKey FROM buddy_notification_event " +
            "WHERE profileId = :profileId AND eventKey IN (:keys)"
    )
    abstract suspend fun deliveredEvents(profileId: String, keys: List<String>): List<String>

    @Upsert abstract suspend fun upsertEvents(events: List<BuddyNotificationEventEntity>)

    @Query("DELETE FROM buddy_notification_event WHERE profileId = :profileId AND day < :before")
    abstract suspend fun pruneEvents(profileId: String, before: String)

    @Query("DELETE FROM buddy_notification_event WHERE profileId = :profileId")
    abstract suspend fun deleteEventsOfProfile(profileId: String)

    @Query("SELECT * FROM buddy_sync_state WHERE profileId = :profileId")
    abstract fun observeSyncState(profileId: String): Flow<BuddySyncStateEntity?>

    @Query("SELECT * FROM buddy_sync_state WHERE profileId = :profileId")
    abstract suspend fun syncState(profileId: String): BuddySyncStateEntity?

    @Upsert abstract suspend fun upsertSyncState(state: BuddySyncStateEntity)

    @Query("DELETE FROM buddy_sync_state WHERE profileId = :profileId")
    abstract suspend fun deleteSyncStateOfProfile(profileId: String)

    @Query("SELECT * FROM buddy_audit WHERE profileId = :profileId ORDER BY id DESC LIMIT :limit")
    abstract fun observeAudit(profileId: String, limit: Int): Flow<List<BuddyAuditEntity>>

    @Insert abstract suspend fun insertAudit(entry: BuddyAuditEntity)

    @Query(
        "DELETE FROM buddy_audit WHERE profileId = :profileId AND id NOT IN " +
            "(SELECT id FROM buddy_audit WHERE profileId = :profileId ORDER BY id DESC LIMIT :keep)"
    )
    abstract suspend fun pruneAudit(profileId: String, keep: Int)

    @Query("DELETE FROM buddy_audit WHERE profileId = :profileId")
    abstract suspend fun deleteAuditOfProfile(profileId: String)

    @Query("DELETE FROM buddy_audit") abstract suspend fun deleteAllAudit()

    @Query("DELETE FROM buddy_notification_event") abstract suspend fun deleteAllEvents()

    @Query("DELETE FROM buddy_sync_state") abstract suspend fun deleteAllSyncStates()

    @Query("DELETE FROM buddy_decision") abstract suspend fun deleteAllDecisions()

    @Query("DELETE FROM buddy_invoice") abstract suspend fun deleteAllInvoices()

    @Query("DELETE FROM buddy_reminder_settings") abstract suspend fun deleteAllSettings()

    /** Usuwa wszystkie dane Buddy'ego, gdy nie da się ich przypisać do profilu (brak klucza). */
    @Transaction
    open suspend fun deleteAllBuddyData() {
        deleteAllDecisions()
        deleteAllInvoices()
        deleteAllSettings()
        deleteAllEvents()
        deleteAllSyncStates()
        deleteAllAudit()
    }

    /** Usuwa wszystkie dane profilu: faktury, decyzje, ustawienia, powiadomienia, stan. */
    @Transaction
    open suspend fun deleteInvoiceData(profileId: String) {
        deleteDecisionsOfProfile(profileId)
        deleteInvoicesOfProfile(profileId)
        deleteSettingsOfProfile(profileId)
        deleteEventsOfProfile(profileId)
        deleteSyncStateOfProfile(profileId)
        deleteAuditOfProfile(profileId)
    }
}
