package com.platter.music.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.platter.music.MainActivity
import com.platter.music.R
import kotlin.math.abs

object PlatterNotificationHelper {
    const val CHANNEL_CHAT = "platter_chat"
    const val CHANNEL_REACTIONS = "platter_reactions"
    const val CHANNEL_SOCIAL = "platter_social"

    private const val DEDUP_TTL_MS = 30_000L
    private const val DEDUP_MAX_SIZE = 128

    @Volatile
    private var channelsReady = false

    private val recentEventIds = object : LinkedHashMap<String, Long>(64, 0.75f, false) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean =
            size > DEDUP_MAX_SIZE
    }

    private fun isDuplicateEvent(eventId: String?): Boolean {
        val clean = eventId?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        val now = System.currentTimeMillis()
        synchronized(recentEventIds) {
            val prev = recentEventIds[clean]
            if (prev != null && (now - prev) < DEDUP_TTL_MS) {
                return true
            }
            recentEventIds[clean] = now
            return false
        }
    }

    fun ensureChannels(context: Context) {
        if (channelsReady || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channels = listOf(
            NotificationChannel(
                CHANNEL_CHAT,
                "Чаты и треки",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Личные и групповые сообщения от друзей"
                enableVibration(true)
            },
            NotificationChannel(
                CHANNEL_REACTIONS,
                "Реакции друзей",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Эмодзи-реакции на то, что вы слушаете"
                enableVibration(true)
            },
            NotificationChannel(
                CHANNEL_SOCIAL,
                "Друзья и комнаты",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Заявки в друзья и приглашения в комнаты"
            },
        )
        nm.createNotificationChannels(channels)
        channelsReady = true
    }

    fun showNotification(
        context: Context,
        id: Int,
        channelId: String,
        title: String,
        body: String,
        deepLink: String? = null,
        eventId: String? = null,
    ) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        if (isDuplicateEvent(eventId)) {
            return
        }
        val resolvedNotifId = if (id != 0) {
            abs(id)
        } else {
            abs((eventId ?: deepLink ?: "$channelId:$title:$body").hashCode())
        }
        ensureChannels(context)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!deepLink.isNullOrBlank()) {
                action = Intent.ACTION_VIEW
                data = Uri.parse(deepLink)
                putExtra("deep_link", deepLink)
            }
        }
        val pi = PendingIntent.getActivity(
            context,
            resolvedNotifId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val resolvedChannel = when (channelId) {
            CHANNEL_CHAT, CHANNEL_REACTIONS, CHANNEL_SOCIAL -> channelId
            else -> CHANNEL_SOCIAL
        }
        val notification = NotificationCompat.Builder(context, resolvedChannel)
            .setSmallIcon(R.drawable.ic_notification_platter)
            .setContentTitle(title.ifBlank { "Platter" })
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(
                if (resolvedChannel == CHANNEL_CHAT) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT,
            )
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(resolvedNotifId, notification)
        }
    }
}
