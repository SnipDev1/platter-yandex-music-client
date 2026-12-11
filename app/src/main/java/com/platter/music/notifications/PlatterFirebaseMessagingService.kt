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
        val title = data["title"]?.takeIf { it.isNotBlank() }
            ?: message.notification?.title
            ?: "Platter"
        val body = data["body"]?.takeIf { it.isNotBlank() }
            ?: message.notification?.body
            ?: return
        val channelId = data["channel_id"] ?: PlatterNotificationHelper.CHANNEL_SOCIAL
        val deepLink = data["deep_link"]
        val eventId = data["event_id"]?.takeIf { it.isNotBlank() }
        val notifId = abs((eventId ?: deepLink ?: message.messageId ?: "$channelId:$title:$body").hashCode())
        PlatterNotificationHelper.showNotification(
            context = this,
            id = notifId,
            channelId = channelId,
            title = title,
            body = body,
            deepLink = deepLink,
            eventId = eventId,
        )
    }
}
