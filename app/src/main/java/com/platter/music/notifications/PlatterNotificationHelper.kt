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
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.platter.music.MainActivity
import com.platter.music.PlatterApp
import com.platter.music.R
import com.platter.music.domain.model.AppLanguage
import com.platter.music.ui.theme.PlatterStrings
import com.platter.music.ui.theme.resolveStrings
import kotlin.math.abs

object PlatterNotificationHelper {
    const val CHANNEL_CHAT = "platter_chat"
    const val CHANNEL_REACTIONS = "platter_reactions"
    const val CHANNEL_SOCIAL = "platter_social"

    const val ACTION_REPLY = "com.platter.music.notifications.ACTION_REPLY"
    const val ACTION_MARK_READ = "com.platter.music.notifications.ACTION_MARK_READ"
    const val ACTION_ACCEPT_FRIEND = "com.platter.music.notifications.ACTION_ACCEPT_FRIEND"
    const val KEY_TEXT_REPLY = "key_text_reply"

    const val EXTRA_CHAT_ID = "extra_chat_id"
    const val EXTRA_MESSAGE_ID = "extra_message_id"
    const val EXTRA_NOTIF_ID = "extra_notif_id"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_REQUESTER_UID = "extra_requester_uid"

    private const val DEDUP_TTL_MS = 30_000L
    private const val DEDUP_MAX_SIZE = 128
    private const val MAX_CHAT_HISTORY_CHATS = 32
    private const val MAX_CHAT_HISTORY_MESSAGES = 8

    private data class ChatNotifEntry(
        val sender: String,
        val text: String,
        val timestampMs: Long,
        val isSelf: Boolean,
    )

    @Volatile
    private var channelsReady = false

    private val recentEventIds = object : LinkedHashMap<String, Long>(64, 0.75f, false) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean =
            size > DEDUP_MAX_SIZE
    }

    private val chatHistory = object : LinkedHashMap<Long, ArrayDeque<ChatNotifEntry>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, ArrayDeque<ChatNotifEntry>>?): Boolean =
            size > MAX_CHAT_HISTORY_CHATS
    }

    fun chatNotificationId(chatId: Long): Int =
        300_000 + abs((chatId.hashCode() % 100_000))

    private fun resolveAppStrings(context: Context): PlatterStrings {
        val lang = runCatching {
            (context.applicationContext as? PlatterApp)?.preferences?.settings?.value?.appLanguage
        }.getOrNull() ?: AppLanguage.SYSTEM
        return resolveStrings(lang)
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
        kind: String? = null,
        chatId: Long = 0L,
        messageId: Long = 0L,
        senderName: String? = null,
        requesterUid: Long = 0L,
        roomCode: String? = null,
    ) {
        if (channelId == CHANNEL_REACTIONS || kind == "reaction") {
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        if (isDuplicateEvent(eventId)) {
            return
        }
        val resolvedNotifId = when {
            chatId > 0L -> chatNotificationId(chatId)
            id != 0 -> abs(id)
            else -> abs((eventId ?: deepLink ?: "$channelId:$title:$body").hashCode())
        }
        val resolvedTitle = title.ifBlank { "Platter" }
        val resolvedChannel = when (channelId) {
            CHANNEL_CHAT, CHANNEL_SOCIAL -> channelId
            else -> CHANNEL_SOCIAL
        }
        if (resolvedChannel == CHANNEL_CHAT && chatId > 0L) {
            val sender = senderName?.takeIf { it.isNotBlank() } ?: resolvedTitle
            val historySnapshot = appendChatHistory(
                chatId = chatId,
                entry = ChatNotifEntry(
                    sender = sender,
                    text = body,
                    timestampMs = System.currentTimeMillis(),
                    isSelf = false,
                ),
            )
            postChatNotification(
                context = context,
                notifId = resolvedNotifId,
                chatId = chatId,
                messageId = messageId,
                title = resolvedTitle,
                senderName = sender,
                deepLink = deepLink ?: "platter://chat/$chatId",
                entries = historySnapshot,
                onlyAlertOnce = false,
            )
            return
        }

        ensureChannels(context)
        val strings = resolveAppStrings(context)
        val pi = createContentIntent(context, resolvedNotifId, deepLink)
        val builder = NotificationCompat.Builder(context, resolvedChannel)
            .setSmallIcon(R.drawable.ic_notification_platter)
            .setContentTitle(resolvedTitle)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(
                if (resolvedChannel == CHANNEL_CHAT) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT,
            )

        if (kind == "request" && requesterUid > 0L) {
            val acceptIntent = Intent(context, PlatterNotificationActionReceiver::class.java).apply {
                action = ACTION_ACCEPT_FRIEND
                putExtra(EXTRA_REQUESTER_UID, requesterUid)
                putExtra(EXTRA_NOTIF_ID, resolvedNotifId)
            }
            val acceptPi = PendingIntent.getBroadcast(
                context,
                resolvedNotifId * 10 + 3,
                acceptIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(
                R.drawable.ic_notification_platter,
                strings.notifAcceptAction,
                acceptPi,
            )
        }

        val cleanRoom = roomCode?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanRoom != null) {
            val joinPi = createContentIntent(
                context = context,
                requestCode = resolvedNotifId * 10 + 4,
                deepLink = "platter://room/$cleanRoom",
            )
            builder.addAction(
                R.drawable.ic_notification_platter,
                strings.notifJoinRoomAction,
                joinPi,
            )
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(resolvedNotifId, builder.build())
        }
    }

    fun appendSelfReplyToChatNotification(
        context: Context,
        chatId: Long,
        title: String,
        replyText: String,
    ) {
        if (chatId <= 0L || replyText.isBlank()) return
        val historySnapshot = appendChatHistory(
            chatId = chatId,
            entry = ChatNotifEntry(
                sender = "Me",
                text = replyText,
                timestampMs = System.currentTimeMillis(),
                isSelf = true,
            ),
        )
        postChatNotification(
            context = context,
            notifId = chatNotificationId(chatId),
            chatId = chatId,
            messageId = 0L,
            title = title.ifBlank { "Platter" },
            senderName = null,
            deepLink = "platter://chat/$chatId",
            entries = historySnapshot,
            onlyAlertOnce = true,
        )
    }

    fun cancelChatNotification(context: Context, chatId: Long) {
        if (chatId <= 0L) return
        synchronized(chatHistory) {
            chatHistory.remove(chatId)
        }
        runCatching {
            val nmCompat = NotificationManagerCompat.from(context)
            nmCompat.cancel(chatNotificationId(chatId))
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.activeNotifications?.forEach { sbn ->
                if (sbn.notification.extras?.getLong(EXTRA_CHAT_ID, 0L) == chatId) {
                    nmCompat.cancel(sbn.tag, sbn.id)
                }
            }
        }
    }

    private fun appendChatHistory(chatId: Long, entry: ChatNotifEntry): List<ChatNotifEntry> {
        synchronized(chatHistory) {
            val queue = chatHistory.getOrPut(chatId) { ArrayDeque() }
            queue.addLast(entry)
            while (queue.size > MAX_CHAT_HISTORY_MESSAGES) {
                queue.removeFirst()
            }
            return queue.toList()
        }
    }

    private fun createContentIntent(
        context: Context,
        requestCode: Int,
        deepLink: String?,
    ): PendingIntent {
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!deepLink.isNullOrBlank()) {
                action = Intent.ACTION_VIEW
                data = Uri.parse(deepLink)
                putExtra("deep_link", deepLink)
            }
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun postChatNotification(
        context: Context,
        notifId: Int,
        chatId: Long,
        messageId: Long,
        title: String,
        senderName: String?,
        deepLink: String,
        entries: List<ChatNotifEntry>,
        onlyAlertOnce: Boolean,
    ) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannels(context)
        val strings = resolveAppStrings(context)
        val mePerson = Person.Builder().setName("Me").build()
        val style = NotificationCompat.MessagingStyle(mePerson)
        if (senderName != null && !title.equals(senderName, ignoreCase = true)) {
            style.conversationTitle = title
            style.isGroupConversation = true
        }
        entries.forEach { entry ->
            val person = if (entry.isSelf) {
                null
            } else {
                Person.Builder().setName(entry.sender).build()
            }
            style.addMessage(entry.text, entry.timestampMs, person)
        }

        val replyIntent = Intent(context, PlatterNotificationActionReceiver::class.java).apply {
            action = ACTION_REPLY
            putExtra(EXTRA_CHAT_ID, chatId)
            putExtra(EXTRA_MESSAGE_ID, messageId)
            putExtra(EXTRA_NOTIF_ID, notifId)
            putExtra(EXTRA_TITLE, title)
        }
        val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val replyPi = PendingIntent.getBroadcast(
            context,
            notifId * 10 + 1,
            replyIntent,
            replyFlags,
        )
        val remoteInput = RemoteInput.Builder(KEY_TEXT_REPLY)
            .setLabel(strings.notifReplyAction)
            .build()
        val replyAction = NotificationCompat.Action.Builder(
            R.drawable.ic_notification_platter,
            strings.notifReplyAction,
            replyPi,
        )
            .addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(true)
            .build()

        val markReadIntent = Intent(context, PlatterNotificationActionReceiver::class.java).apply {
            action = ACTION_MARK_READ
            putExtra(EXTRA_CHAT_ID, chatId)
            putExtra(EXTRA_MESSAGE_ID, messageId)
            putExtra(EXTRA_NOTIF_ID, notifId)
        }
        val markReadPi = PendingIntent.getBroadcast(
            context,
            notifId * 10 + 2,
            markReadIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val markReadAction = NotificationCompat.Action.Builder(
            R.drawable.ic_notification_platter,
            strings.notifMarkReadAction,
            markReadPi,
        ).build()

        val latestText = entries.lastOrNull()?.text.orEmpty()
        val notification = NotificationCompat.Builder(context, CHANNEL_CHAT)
            .setSmallIcon(R.drawable.ic_notification_platter)
            .setContentTitle(title)
            .setContentText(latestText)
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setOnlyAlertOnce(onlyAlertOnce)
            .setContentIntent(createContentIntent(context, notifId, deepLink))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addExtras(Bundle().apply { putLong(EXTRA_CHAT_ID, chatId) })
            .addAction(replyAction)
            .addAction(markReadAction)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
    }
}
