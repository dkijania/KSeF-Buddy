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

    override fun canPostNotifications(): Boolean {
        val permissionGranted =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
        if (!permissionGranted || !manager.areNotificationsEnabled()) return false
        val channel = manager.getNotificationChannel(CHANNEL_PAYMENT_DUE) ?: return true
        return channel.importance != NotificationManager.IMPORTANCE_NONE
    }

    override fun showReminder(reminder: BuddyReminder, assessment: InvoiceAssessment): Boolean {
        ensureChannel()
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

        val publicVersion =
            NotificationCompat.Builder(context, CHANNEL_PAYMENT_DUE)
                .setSmallIcon(R.drawable.ic_buddy_notification)
                .setContentTitle(resources.getString(R.string.buddy_notification_public_title))
                .setContentText(resources.getString(R.string.buddy_notification_public_text))
                .build()

        val notification =
            NotificationCompat.Builder(context, CHANNEL_PAYMENT_DUE)
                .setSmallIcon(R.drawable.ic_buddy_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion)
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .setContentIntent(openInvoiceIntent(reminder.localId))
                .build()

        return try {
            manager.notify(notificationId(reminder.localId), notification)
            true
        } catch (_: SecurityException) {
            // Zgoda cofnięta między sprawdzeniem a wysłaniem: nie traktujemy jako doręczone.
            false
        }
    }

    override fun cancel(localId: String) {
        manager.cancel(notificationId(localId))
    }

    override fun cancelAll() {
        manager.cancelAll()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel =
            NotificationChannel(
                    CHANNEL_PAYMENT_DUE,
                    context.getString(R.string.buddy_channel_payment_due),
                    NotificationManager.IMPORTANCE_DEFAULT,
                )
                .apply {
                    description = context.getString(R.string.buddy_channel_payment_due_description)
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
                }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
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

        /** Identyfikator techniczny faktury przekazywany w intencji z powiadomienia. */
        const val EXTRA_LOCAL_ID = "com.kgurgul.openksef.buddy.LOCAL_ID"

        /** Stabilny identyfikator powiadomienia dla faktury: ponowne wysłanie zastępuje stare. */
        fun notificationId(localId: String): Int = localId.hashCode()
    }
}

actual fun defaultBuddyNotifier(): BuddyNotifier =
    AndroidBuddyNotifier(KoinPlatform.getKoin().get<Context>())
