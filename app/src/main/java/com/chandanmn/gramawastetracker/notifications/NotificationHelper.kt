package com.chandanmn.gramawastetracker.notifications

import android.Manifest
import android.app.Notification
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
import com.chandanmn.gramawastetracker.MainActivity
import com.chandanmn.gramawastetracker.R
import com.chandanmn.gramawastetracker.service.DriverTrackingService

object NotificationHelper {
    const val NEARBY_CHANNEL_ID = "nearby_alerts"
    const val DRIVER_CHANNEL_ID = "driver_tracking"
    const val FCM_CHANNEL_ID = "panchayat_messages"
    const val NEARBY_SERVICE_ID = 1601
    const val DRIVER_SERVICE_ID = 1602
    const val ACTION_STOP_DRIVER_SERVICE = "STOP_DRIVER_TRACKING"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        val channels = listOf(
            NotificationChannel(
                NEARBY_CHANNEL_ID,
                "Nearby tractor alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts residents when Kachara Gaadi is nearby."
            },
            NotificationChannel(
                DRIVER_CHANNEL_ID,
                "Driver live tracking",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps driver GPS sharing active."
            },
            NotificationChannel(
                FCM_CHANNEL_ID,
                "Panchayat messages",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Messages and updates from Panchayat."
            }
        )
        manager.createNotificationChannels(channels)
    }

    fun foregroundNotification(
        context: Context,
        channelId: String,
        title: String,
        message: String,
        isDriver: Boolean = false
    ): Notification {
        val builder = baseBuilder(context, channelId, title, message)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        if (isDriver) {
            val stopIntent = Intent(context, DriverTrackingService::class.java).apply {
                action = ACTION_STOP_DRIVER_SERVICE
            }
            val stopPendingIntent = PendingIntent.getService(
                context, 1, stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(R.drawable.ic_notification, "Stop Tracking", stopPendingIntent)
        }

        return builder.build()
    }

    fun showNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        message: String
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val notification = baseBuilder(context, channelId, title, message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    private fun baseBuilder(
        context: Context,
        channelId: String,
        title: String,
        message: String
    ): NotificationCompat.Builder {
        val intent = Intent(context, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(pendingIntent)
    }
}
