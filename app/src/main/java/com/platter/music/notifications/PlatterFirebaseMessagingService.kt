package com.platter.music.notifications

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.platter.music.PlatterApp
import kotlin.math.abs

class PlatterFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val app = applicationContext as? PlatterApp ?: return
        app.onFcmTokenRefreshed(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val app = applicationContext as? PlatterApp ?: return
        if (app.playbackController.isAppInForeground) {
            return
        }
        val data = message.data
        val title = message.notification?.title
            ?: data["title"]
            ?: "Platter"
        val body = message.notification?.body
            ?: data["body"]
            ?: return
        val channelId = data["channel_id"] ?: PlatterNotificationHelper.CHANNEL_SOCIAL
        val deepLink = data["deep_link"]
        val notifId = abs((message.messageId ?: "$channelId:$title:$body").hashCode())
        PlatterNotificationHelper.showNotification(
            context = this,
            id = notifId,
            channelId = channelId,
            title = title,
            body = body,
            deepLink = deepLink,
        )
    }
}
