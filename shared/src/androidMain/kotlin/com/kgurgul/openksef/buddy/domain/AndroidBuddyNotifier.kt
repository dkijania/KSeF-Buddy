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

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.kgurgul.openksef.buddy.ui.formatAmount
import com.kgurgul.openksef.shared.R
import org.koin.mp.KoinPlatform

/**
 * Lokalne powiadomienia na Androidzie. Treść z danymi faktury jest prywatna; na zablokowanym
 * ekranie widać tylko ogólną wersję publiczną. Kliknięcie otwiera aplikację z identyfikatorem
 * technicznym faktury ([EXTRA_LOCAL_ID]); oznaczenie zapłaty jest dostępne tylko w aplikacji.
 */
class AndroidBuddyNotifier(private val context: Context) : BuddyNotifier {

    private val manager = NotificationManagerCompat.from(context)

    override fun canPostNotifications(): Boolean = canPost(CHANNEL_PAYMENT_DUE)

    private fun canPost(channelId: String): Boolean {
        val permissionGranted =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
        if (!permissionGranted || !manager.areNotificationsEnabled()) return false
        val channel = manager.getNotificationChannel(channelId) ?: return true
        return channel.importance != NotificationManager.IMPORTANCE_NONE
    }

    override fun showReminder(reminder: BuddyReminder, assessment: InvoiceAssessment): Boolean {
        ensureChannels()
        if (!canPostNotifications()) return false

        val invoice = assessment.invoice
        val amount = formatAmount(invoice.grossAmount, invoice.currency)
        val resources = context.resources
        val title =
            when (reminder.type) {
                ReminderType.PAYMENT_DUE_TODAY ->
                    resources.getString(R.string.buddy_notification_due_today)
                ReminderType.PAYMENT_UPCOMING ->
                    resources.getQuantityString(
                        R.plurals.buddy_notification_due_in_days,
                        reminder.days,
                        reminder.days,
                    )
                ReminderType.PAYMENT_OVERDUE ->
                    resources.getQuantityString(
                        R.plurals.buddy_notification_overdue,
                        reminder.days,
                        reminder.days,
                    )
                ReminderType.CHECK_DOCUMENT ->
                    resources.getString(R.string.buddy_notification_check_document)
            }
        val text =
            if (reminder.type == ReminderType.CHECK_DOCUMENT) {
                resources.getString(
                    R.string.buddy_notification_text_check,
                    invoice.sellerName,
                    amount,
                )
            } else {
                resources.getString(R.string.buddy_notification_text, invoice.sellerName, amount)
            }

        val notification =
            NotificationCompat.Builder(context, CHANNEL_PAYMENT_DUE)
                .setSmallIcon(R.drawable.ic_buddy_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion(CHANNEL_PAYMENT_DUE))
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .setContentIntent(openInvoiceIntent(reminder.localId))
                .build()

        return post(notificationId(reminder.localId), notification)
    }

    override fun showSummary(items: List<DueReminder>): Boolean {
        ensureChannels()
        if (!canPost(CHANNEL_PAYMENT_DUE)) return false
        val resources = context.resources
        val title =
            resources.getQuantityString(
                R.plurals.buddy_notification_summary_title,
                items.size,
                items.size,
            )
        // Szczegóły tylko w treści prywatnej (odblokowany telefon).
        val style = NotificationCompat.InboxStyle().setBigContentTitle(title)
        items.take(SUMMARY_LINES).forEach { item ->
            val invoice = item.assessment.invoice
            style.addLine(
                "${invoice.sellerName} · ${formatAmount(invoice.grossAmount, invoice.currency)}"
            )
        }
        val notification =
            NotificationCompat.Builder(context, CHANNEL_PAYMENT_DUE)
                .setSmallIcon(R.drawable.ic_buddy_notification)
                .setContentTitle(title)
                .setContentText(resources.getString(R.string.buddy_notification_summary_text))
                .setStyle(style)
                .setNumber(items.size)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion(CHANNEL_PAYMENT_DUE))
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .setContentIntent(openListIntent(SUMMARY_NOTIFICATION_ID))
                .build()
        return post(SUMMARY_NOTIFICATION_ID, notification)
    }

    override fun showNewInvoices(count: Int): Boolean {
        ensureChannels()
        if (!canPost(CHANNEL_NEW_INVOICES)) return false
        val resources = context.resources
        val notification =
            NotificationCompat.Builder(context, CHANNEL_NEW_INVOICES)
                .setSmallIcon(R.drawable.ic_buddy_notification)
                .setContentTitle(
                    resources.getQuantityString(
                        R.plurals.buddy_notification_new_invoices,
                        count,
                        count,
                    )
                )
                .setContentText(resources.getString(R.string.buddy_notification_new_invoices_text))
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion(CHANNEL_NEW_INVOICES))
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .setContentIntent(openListIntent(NEW_INVOICES_NOTIFICATION_ID))
                .build()
        return post(NEW_INVOICES_NOTIFICATION_ID, notification)
    }

    override fun showSyncProblem(): Boolean {
        ensureChannels()
        if (!canPost(CHANNEL_SYNC_PROBLEMS)) return false
        val resources = context.resources
        val notification =
            NotificationCompat.Builder(context, CHANNEL_SYNC_PROBLEMS)
                .setSmallIcon(R.drawable.ic_buddy_notification)
                .setContentTitle(
                    resources.getString(R.string.buddy_notification_sync_problem_title)
                )
                .setContentText(resources.getString(R.string.buddy_notification_sync_problem_text))
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion(CHANNEL_SYNC_PROBLEMS))
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .setContentIntent(openListIntent(SYNC_PROBLEM_NOTIFICATION_ID))
                .build()
        return post(SYNC_PROBLEM_NOTIFICATION_ID, notification)
    }

    /** Wersja na zablokowany ekran: bez kwot, nazw, NIP i numerów. */
    private fun publicVersion(channelId: String) =
        NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_buddy_notification)
            .setContentTitle(context.getString(R.string.buddy_notification_public_title))
            .setContentText(context.getString(R.string.buddy_notification_public_text))
            .build()

    private fun post(id: Int, notification: android.app.Notification): Boolean =
        try {
            manager.notify(id, notification)
            true
        } catch (_: SecurityException) {
            // Zgoda cofnięta między sprawdzeniem a wysłaniem: nie traktujemy jako doręczone.
            false
        }

    override fun cancel(localId: String) {
        manager.cancel(notificationId(localId))
    }

    override fun cancelAll() {
        manager.cancelAll()
    }

    private fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val system = context.getSystemService(NotificationManager::class.java)
        listOf(
                Triple(
                    CHANNEL_PAYMENT_DUE,
                    R.string.buddy_channel_payment_due,
                    R.string.buddy_channel_payment_due_description,
                ),
                Triple(
                    CHANNEL_NEW_INVOICES,
                    R.string.buddy_channel_new_invoices,
                    R.string.buddy_channel_new_invoices_description,
                ),
                Triple(
                    CHANNEL_SYNC_PROBLEMS,
                    R.string.buddy_channel_sync_problems,
                    R.string.buddy_channel_sync_problems_description,
                ),
            )
            .forEach { (id, name, description) ->
                val channel =
                    NotificationChannel(
                            id,
                            context.getString(name),
                            NotificationManager.IMPORTANCE_DEFAULT,
                        )
                        .apply {
                            this.description = context.getString(description)
                            lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
                        }
                system.createNotificationChannel(channel)
            }
    }

    private fun openListIntent(requestCode: Int): PendingIntent {
        val intent =
            (context.packageManager.getLaunchIntentForPackage(context.packageName) ?: Intent())
                .setPackage(context.packageName)
                .putExtra(EXTRA_OPEN_LIST, true)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun openInvoiceIntent(localId: String): PendingIntent {
        val intent =
            (context.packageManager.getLaunchIntentForPackage(context.packageName) ?: Intent())
                .setPackage(context.packageName)
                .putExtra(EXTRA_LOCAL_ID, localId)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            context,
            notificationId(localId),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    companion object {
        const val CHANNEL_PAYMENT_DUE = "buddy_payment_due"
        const val CHANNEL_NEW_INVOICES = "buddy_new_invoices"
        const val CHANNEL_SYNC_PROBLEMS = "buddy_sync_problems"

        /** Otwórz listę faktur (powiadomienie zbiorcze, nowe faktury, problem z połączeniem). */
        const val EXTRA_OPEN_LIST = "com.kgurgul.openksef.buddy.OPEN_LIST"

        const val SUMMARY_NOTIFICATION_ID = 0x0B0D_0001
        const val NEW_INVOICES_NOTIFICATION_ID = 0x0B0D_0002
        const val SYNC_PROBLEM_NOTIFICATION_ID = 0x0B0D_0003
        private const val SUMMARY_LINES = 5

        /** Identyfikator techniczny faktury przekazywany w intencji z powiadomienia. */
        const val EXTRA_LOCAL_ID = "com.kgurgul.openksef.buddy.LOCAL_ID"

        /** Stabilny identyfikator powiadomienia dla faktury: ponowne wysłanie zastępuje stare. */
        fun notificationId(localId: String): Int = localId.hashCode()
    }
}

actual fun defaultBuddyNotifier(): BuddyNotifier =
    AndroidBuddyNotifier(KoinPlatform.getKoin().get<Context>())
