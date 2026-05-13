package com.chandanmn.gramawastetracker.service

import com.chandanmn.gramawastetracker.data.FirebaseRepository
import com.chandanmn.gramawastetracker.notifications.NotificationHelper
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class GramaFirebaseMessagingService : FirebaseMessagingService() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannels(this)
    }

    override fun onNewToken(token: String) {
        FirebaseRepository().registerFcmToken()
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val title = message.notification?.title
             ?: message.data["title"]
            ?: "Grama Waste Tracker"
        val body = message.notification?.body
            ?: message.data["body"]
            ?: "New Panchayat update received."

        NotificationHelper.showNotification(
            context = this,
            channelId = NotificationHelper.FCM_CHANNEL_ID,
            notificationId = 3601,
            title = title,
            message = body
        )
    }
}

