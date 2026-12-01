
package com.raksha.ai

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

object SpamNotificationHelper {

    const val CHANNEL_ID = "raksha_spam_alerts"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Spam recovery alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description =
                    "Alerts about potentially legitimate emails found in Spam"
            }

            val manager = context.getSystemService(
                NotificationManager::class.java
            )
            manager.createNotificationChannel(channel)
        }
    }

    fun show(
        context: Context,
        messageId: String,
        sender: String?,
        subject: String?
    ): Boolean {

        createChannel(context)

        if (
            Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }

        val notificationManager =
            NotificationManagerCompat.from(context)

        if (!notificationManager.areNotificationsEnabled()) {
            return false
        }

        val launchIntent =
            context.packageManager.getLaunchIntentForPackage(
                context.packageName
            )?.apply {
                flags =
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP

                putExtra("spam_message_id", messageId)
            }

        val pendingIntent = launchIntent?.let {
            PendingIntent.getActivity(
                context,
                messageId.hashCode(),
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or
                        PendingIntent.FLAG_IMMUTABLE
            )
        }

        val notificationText = listOfNotNull(
            sender?.takeIf { it.isNotBlank() },
            subject?.takeIf { it.isNotBlank() }
        ).joinToString(" — ")
            .ifBlank { "Tap RAKSHA AI to review the message." }

        val notification = NotificationCompat.Builder(
            context,
            CHANNEL_ID
        )
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle(
                "Potentially legitimate email found in Spam"
            )
            .setContentText(notificationText)
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "$notificationText\n\n" +
                            "RAKSHA AI considers this a possible false positive. " +
                            "Review the message before trusting it."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .apply {
                if (pendingIntent != null) {
                    setContentIntent(pendingIntent)
                }
            }
            .build()

        notificationManager.notify(
            messageId.hashCode(),
            notification
        )

        return true
    }
}
