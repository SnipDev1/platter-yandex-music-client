package com.platter.music.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.platter.music.playback.ListeningRoomState
import com.platter.music.playback.RoomConnectionState
import com.platter.music.playback.RoomParticipantUi
import com.platter.music.playback.RoomPlaybackStatus
import com.platter.music.playback.RoomSyncRules
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListeningRoomSheet(
    roomState: ListeningRoomState,
    prefilledJoinCode: String? = null,
    onCreateRoom: suspend (allowGuestsQueue: Boolean) -> Result<ListeningRoomState>,
    onJoinRoom: suspend (codeOrLink: String) -> Result<ListeningRoomState>,
    onLeaveOrCloseRoom: () -> Unit,
    onTransferHost: (targetDeviceId: String) -> Unit,
    onToggleAllowGuestsQueue: (enabled: Boolean) -> Unit,
    onUpdateNickname: (nickname: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var nicknameInput by remember(roomState.myNickname) { mutableStateOf(roomState.myNickname) }
    var joinInput by remember(prefilledJoinCode) { mutableStateOf(prefilledJoinCode.orEmpty()) }
    var createAllowGuestsQueue by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var copiedBanner by remember { mutableStateOf(false) }
    var confirmTransferTarget by remember { mutableStateOf<RoomParticipantUi?>(null) }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(roomState.isActive, roomState.hostOffline, roomState.hostCloseDeadlineMs) {
        while (roomState.isActive && roomState.hostOffline && roomState.hostCloseDeadlineMs != null) {
            nowMs = System.currentTimeMillis()
            delay(400L)
        }
    }

    LaunchedEffect(copiedBanner) {
        if (copiedBanner) {
            delay(1_800L)
            copiedBanner = false
        }
    }

    val cardBg = if (deckColors.isDark) {
        Color.White.copy(alpha = 0.06f)
    } else {
        Color.Black.copy(alpha = 0.04f)
    }
    val cardBorder = if (deckColors.isDark) {
        Color.White.copy(alpha = 0.12f)
    } else {
        Color.Black.copy(alpha = 0.09f)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (deckColors.isDark) {
            Color(0xFF141822).copy(alpha = 0.94f)
        } else {
            Color.White.copy(alpha = 0.95f)
        },
        contentColor = colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.primary.copy(alpha = 0.18f),
                        modifier = Modifier.size(40.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Groups,
                                contentDescription = null,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Column {
                        Text(
                            text = strings.roomTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = strings.roomSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = null)
                }
            }

            // Display Name Editor
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = cardBg,
                border = BorderStroke(1.dp, cardBorder),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = nicknameInput,
                        onValueChange = { nicknameInput = it.take(40) },
                        label = { Text(strings.roomNicknameLabel) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    if (nicknameInput.trim().isNotEmpty() && nicknameInput.trim() != roomState.myNickname) {
                        TextButton(
                            onClick = { onUpdateNickname(nicknameInput.trim()) },
                        ) {
                            Text(strings.roomSaveNameAction)
                        }
                    }
                }
            }

            if (!roomState.isActive) {
                // Create Room Card
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, cardBorder),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = strings.roomCreateSection,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { createAllowGuestsQueue = !createAllowGuestsQueue }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = strings.roomAllowGuestsQueueLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                            )
                            Switch(
                                checked = createAllowGuestsQueue,
                                onCheckedChange = { createAllowGuestsQueue = it },
                            )
                        }
                        Button(
                            onClick = {
                                if (isBusy) return@Button
                                errorMessage = null
                                val trimmedName = nicknameInput.trim()
                                if (trimmedName.isNotEmpty() && trimmedName != roomState.myNickname) {
                                    onUpdateNickname(trimmedName)
                                }
                                isBusy = true
                                scope.launch {
                                    val res = onCreateRoom(createAllowGuestsQueue)
                                    isBusy = false
                                    if (res.isFailure) {
                                        errorMessage = res.exceptionOrNull()?.localizedMessage ?: strings.syncFailedMsg
                                    }
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = colorScheme.onPrimary,
                                )
                            } else {
                                Text(strings.roomCreateAction, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                // Join Room Card
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, cardBorder),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = strings.roomJoinSection,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        OutlinedTextField(
                            value = joinInput,
                            onValueChange = {
                                joinInput = it
                                errorMessage = null
                            },
                            label = { Text(strings.roomCodeHint) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedButton(
                            onClick = {
                                if (isBusy) return@OutlinedButton
                                val parsed = RoomSyncRules.parseRoomCodeInput(joinInput)
                                if (parsed == null) {
                                    errorMessage = strings.roomInvalidCodeMsg
                                    return@OutlinedButton
                                }
                                val trimmedName = nicknameInput.trim()
                                if (trimmedName.isNotEmpty() && trimmedName != roomState.myNickname) {
                                    onUpdateNickname(trimmedName)
                                }
                                errorMessage = null
                                isBusy = true
                                scope.launch {
                                    val res = onJoinRoom(parsed)
                                    isBusy = false
                                    if (res.isFailure) {
                                        val msg = res.exceptionOrNull()?.message.orEmpty()
                                        errorMessage = if (msg.contains("not_found", ignoreCase = true)) {
                                            strings.roomNotFoundMsg
                                        } else {
                                            res.exceptionOrNull()?.localizedMessage ?: strings.roomNotFoundMsg
                                        }
                                    }
                                }
                            },
                            enabled = !isBusy && joinInput.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text(strings.roomJoinAction, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage.orEmpty(),
                        color = colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            } else {
                // Active Room Card: Code, Share & Live Status
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, cardBorder),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text(
                                    text = roomState.code,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 4.sp,
                                    color = colorScheme.primary,
                                )
                                val statusText = when {
                                    roomState.connectionState == RoomConnectionState.CONNECTING -> strings.roomStatusConnecting
                                    roomState.connectionState == RoomConnectionState.RECONNECTING -> strings.roomStatusReconnecting
                                    roomState.status == RoomPlaybackStatus.PREPARING -> strings.roomStatusPreparing
                                    else -> strings.roomStatusConnected
                                }
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                IconButton(
                                    onClick = {
                                        copyRoomCode(context, roomState.code)
                                        copiedBanner = true
                                    },
                                ) {
                                    Icon(
                                        imageVector = if (copiedBanner) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                        contentDescription = strings.roomCopyCodeAction,
                                        tint = if (copiedBanner) colorScheme.primary else colorScheme.onSurface,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        shareRoomInvite(
                                            context = context,
                                            title = strings.roomShareInviteAction,
                                            body = strings.roomShareText(roomState.code, roomState.shareUrl),
                                        )
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = strings.roomShareInviteAction,
                                    )
                                }
                            }
                        }

                        if (copiedBanner) {
                            Text(
                                text = strings.roomCopyCodeAction,
                                style = MaterialTheme.typography.labelMedium,
                                color = colorScheme.primary,
                            )
                        }

                        if (roomState.hostOffline && roomState.hostCloseDeadlineMs != null) {
                            val secLeft = (((roomState.hostCloseDeadlineMs - nowMs) + 999L) / 1000L).coerceIn(0L, 30L).toInt()
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFFFA000).copy(alpha = 0.18f),
                            ) {
                                Text(
                                    text = strings.roomHostOfflineBannerMsg(secLeft),
                                    color = Color(0xFFFFB74D),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                        }

                        // Queue permission toggle (host) or read-only banner (guest)
                        if (roomState.isHost) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onToggleAllowGuestsQueue(!roomState.allowGuestsQueue) }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = strings.roomAllowGuestsQueueLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp),
                                )
                                Switch(
                                    checked = roomState.allowGuestsQueue,
                                    onCheckedChange = onToggleAllowGuestsQueue,
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = if (roomState.allowGuestsQueue) {
                                        strings.roomGuestsQueueAllowedHint
                                    } else {
                                        strings.roomGuestsQueueLockedHint
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // Participants list
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, cardBorder),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "${strings.roomParticipantsHeader} (${roomState.participants.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        roomState.participants.forEach { participant ->
                            val isMe = participant.deviceId == roomState.myDeviceId
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (participant.isOnline) Color(0xFF4CD964) else Color.Gray.copy(alpha = 0.5f),
                                            ),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = participant.nickname,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isMe || participant.isHost) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val tags = buildList {
                                            if (participant.isHost) add(strings.roomHostBadge)
                                            if (isMe) add(strings.roomYouBadge)
                                            if (!participant.isOnline) add(strings.roomOfflineBadge)
                                        }
                                        if (tags.isNotEmpty()) {
                                            Text(
                                                text = tags.joinToString(" · "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (participant.isHost) colorScheme.primary else colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                                if (roomState.isHost && !participant.isHost && participant.isOnline) {
                                    TextButton(
                                        onClick = { confirmTransferTarget = participant },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SwapHoriz,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(strings.roomMakeHostAction, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }

                // Leave / Close Room Button
                OutlinedButton(
                    onClick = {
                        onLeaveOrCloseRoom()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.error),
                    border = BorderStroke(1.dp, colorScheme.error.copy(alpha = 0.45f)),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (roomState.isHost) strings.roomCloseAction else strings.roomLeaveAction,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
        }
    }

    confirmTransferTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmTransferTarget = null },
            title = { Text(strings.roomTransferConfirmTitle(target.nickname)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onTransferHost(target.deviceId)
                        confirmTransferTarget = null
                    },
                ) {
                    Text(strings.roomMakeHostAction)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmTransferTarget = null }) {
                    Text(strings.cancel)
                }
            },
        )
    }
}

private fun copyRoomCode(context: Context, code: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("Platter Room Code", code))
}

private fun shareRoomInvite(context: Context, title: String, body: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, body)
    }
    context.startActivity(Intent.createChooser(intent, title))
}
