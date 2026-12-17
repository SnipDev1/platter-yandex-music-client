package com.platter.music.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.platter.music.PlatterApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PlatterNotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val app = context.applicationContext as? PlatterApp ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (action) {
                    PlatterNotificationHelper.ACTION_REPLY -> {
                        val chatId = intent.getLongExtra(PlatterNotificationHelper.EXTRA_CHAT_ID, 0L)
                        val messageId = intent.getLongExtra(PlatterNotificationHelper.EXTRA_MESSAGE_ID, 0L)
                        val title = intent.getStringExtra(PlatterNotificationHelper.EXTRA_TITLE) ?: "Platter"
                        val replyText = RemoteInput.getResultsFromIntent(intent)
                            ?.getCharSequence(PlatterNotificationHelper.KEY_TEXT_REPLY)
                            ?.toString()
                            ?.trim()
                            .orEmpty()
                        if (chatId > 0L && replyText.isNotEmpty()) {
                            runCatching {
                                if (messageId > 0L) {
                                    runCatching { app.container.friendsApi.markChatRead(chatId, messageId) }
                                }
                                val res = app.container.friendsController.sendChatMessage(
                                    chatId = chatId,
                                    text = replyText,
                                )
                                if (res.isSuccess) {
                                    PlatterNotificationHelper.appendSelfReplyToChatNotification(
                                        context = context,
                                        chatId = chatId,
                                        title = title,
                                        replyText = replyText,
                                    )
                                }
                            }
                        }
                    }

                    PlatterNotificationHelper.ACTION_MARK_READ -> {
                        val chatId = intent.getLongExtra(PlatterNotificationHelper.EXTRA_CHAT_ID, 0L)
                        val messageId = intent.getLongExtra(PlatterNotificationHelper.EXTRA_MESSAGE_ID, 0L)
                        val notifId = intent.getIntExtra(PlatterNotificationHelper.EXTRA_NOTIF_ID, 0)
                        if (chatId > 0L) {
                            if (messageId > 0L) {
                                runCatching { app.container.friendsApi.markChatRead(chatId, messageId) }
                            }
                            PlatterNotificationHelper.cancelChatNotification(context, chatId)
                            runCatching { app.container.friendsController.refreshAll(silent = true) }
                        } else if (notifId != 0) {
                            runCatching { NotificationManagerCompat.from(context).cancel(notifId) }
                        }
                    }

                    PlatterNotificationHelper.ACTION_ACCEPT_FRIEND -> {
                        val requesterUid = intent.getLongExtra(PlatterNotificationHelper.EXTRA_REQUESTER_UID, 0L)
                        val notifId = intent.getIntExtra(PlatterNotificationHelper.EXTRA_NOTIF_ID, 0)
                        if (requesterUid > 0L) {
                            val res = runCatching {
                                app.container.friendsController.acceptRequest(requesterUid)
                            }.getOrNull()
                            if (res?.isSuccess == true && notifId != 0) {
                                runCatching { NotificationManagerCompat.from(context).cancel(notifId) }
                            }
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
