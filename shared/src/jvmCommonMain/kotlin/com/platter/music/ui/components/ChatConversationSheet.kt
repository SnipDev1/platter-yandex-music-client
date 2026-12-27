package com.platter.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddToQueue
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.platter.music.data.api.ChatAttachmentDto
import com.platter.music.data.api.ChatMessageDto
import com.platter.music.data.api.ChatMessagesPageDto
import com.platter.music.data.api.ChatSummaryDto
import com.platter.music.data.api.FriendSummaryDto
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.formatYandexCoverUrl
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.glassSheetScrimColor
import com.platter.music.ui.theme.liquidGlass
import com.platter.music.ui.theme.modalGlassContainerColor
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

private val CHAT_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val CHAT_DAY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM")

internal fun formatChatTimestamp(ms: Long): String {
    if (ms <= 0L) return ""
    return runCatching {
        CHAT_TIME_FORMATTER.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
    }.getOrDefault("")
}

internal fun chatDayKey(ms: Long): Long {
    if (ms <= 0L) return -1L
    return runCatching {
        Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
    }.getOrDefault(-1L)
}

internal fun formatChatDayLabel(
    ms: Long,
    todayLabel: String,
    yesterdayLabel: String,
): String {
    if (ms <= 0L) return ""
    return runCatching {
        val zone = ZoneId.systemDefault()
        val msgDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
        val today = java.time.LocalDate.now(zone)
        when (msgDate) {
            today -> todayLabel
            today.minusDays(1) -> yesterdayLabel
            else -> CHAT_DAY_FORMATTER.format(msgDate)
        }
    }.getOrDefault("")
}

fun Track.toChatAttachment(): ChatAttachmentDto = ChatAttachmentDto(
    type = "track",
    id = id,
    title = title,
    subtitle = artists,
    coverUri = coverUri,
    albumId = albumId,
    durationMs = durationMs,
)

fun Crate.toChatAttachment(): ChatAttachmentDto? = when (type) {
    CrateType.ALBUM -> {
        val aid = ownerUid ?: id.removePrefix("alb_").toLongOrNull()
        ChatAttachmentDto(
            type = "album",
            id = (aid ?: id).toString(),
            title = title,
            subtitle = subtitle,
            coverUri = coverUri,
            ownerUid = aid,
            trackCount = trackCount,
        )
    }
    CrateType.USER_PLAYLIST, CrateType.SMART_PLAYLIST, CrateType.LIKES -> {
        val resolvedKind = if (type == CrateType.LIKES) 3 else kind
        val resolvedOwner = ownerUid
        if (resolvedKind != null && resolvedOwner != null) {
            ChatAttachmentDto(
                type = "playlist",
                id = "${resolvedOwner}_$resolvedKind",
                title = title,
                subtitle = subtitle,
                coverUri = coverUri,
                ownerUid = resolvedOwner,
                kind = resolvedKind,
                trackCount = trackCount,
            )
        } else {
            null
        }
    }
    else -> null
}

internal fun ChatAttachmentDto.toTrack(): Track = Track(
    id = id,
    albumId = albumId,
    title = title,
    artists = subtitle,
    durationMs = durationMs,
    coverUri = coverUri,
)

internal fun ChatAttachmentDto.toCrate(): Crate = when (type) {
    "album" -> {
        val aid = ownerUid ?: id.toLongOrNull()
        Crate(
            id = "alb_${aid ?: id}",
            type = CrateType.ALBUM,
            title = title,
            subtitle = subtitle,
            coverUri = coverUri,
            trackCount = trackCount,
            ownerUid = aid,
        )
    }
    else -> Crate(
        id = if (kind == 3) "friend_likes_${ownerUid ?: 0L}" else "friend_pl_${ownerUid ?: 0L}_${kind ?: 0}",
        type = CrateType.USER_PLAYLIST,
        title = title,
        subtitle = subtitle,
        coverUri = coverUri,
        trackCount = trackCount,
        ownerUid = ownerUid,
        kind = kind,
    )
}

@Composable
fun ChatConversationSheet(
    myUid: Long,
    chatPage: ChatMessagesPageDto?,
    isLoading: Boolean,
    glassTint: Color = Color.Transparent,
    currentTrack: Track?,
    queueTracks: List<Track>,
    userCrates: List<Crate>,
    onSendMessage: suspend (text: String, attachment: ChatAttachmentDto?) -> Result<ChatMessageDto>,
    onPlayTrack: (Track) -> Unit,
    onEnqueueTrack: (Track) -> Unit,
    onOpenCrate: (Crate) -> Unit,
    onJoinRoom: (String) -> Unit,
    onOpenFriendProfile: (Long, String, String?) -> Unit,
    onLeaveGroup: (suspend () -> Result<Unit>)? = null,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var draft by remember { mutableStateOf("") }
    var showAttachPicker by remember { mutableStateOf(false) }
    var attachTab by remember { mutableIntStateOf(0) }
    var isSending by remember { mutableStateOf(false) }
    var showMembersDialog by remember { mutableStateOf(false) }

    val openAnim = remember { Animatable(0f) }
    val dragOffsetX = remember { Animatable(0f) }
    var isExiting by remember { mutableStateOf(false) }
    var sheetWidthPx by remember { mutableFloatStateOf(with(density) { 420.dp.toPx() }) }
    val dismissThresholdPx = with(density) { 78.dp.toPx() }
    val latestOnDismiss by rememberUpdatedState(onDismiss)

    val triggerDismiss: () -> Unit = {
        if (!isExiting) {
            isExiting = true
            scope.launch {
                openAnim.animateTo(0f, PlatterMotion.CloseSpring)
                latestOnDismiss()
            }
        }
    }
    PlatformBackHandler {
        if (showAttachPicker) {
            showAttachPicker = false
        } else {
            triggerDismiss()
        }
    }
    LaunchedEffect(Unit) {
        withFrameNanosDummy()
        openAnim.animateTo(1f, PlatterMotion.OpenSpring)
    }

    val leftSwipeModifier = Modifier.pointerInput(dismissThresholdPx) {
        val velTracker = VelocityTracker()
        detectHorizontalDragGestures(
            onDragStart = { velTracker.resetTracking() },
            onDragCancel = {
                if (!isExiting) {
                    scope.launch { dragOffsetX.animateTo(0f, spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow)) }
                }
            },
            onDragEnd = {
                val vx = velTracker.calculateVelocity().x
                val draggedLeft = -dragOffsetX.value
                if (draggedLeft >= dismissThresholdPx || (vx <= -480f && draggedLeft > 16f)) {
                    if (!isExiting) {
                        isExiting = true
                        scope.launch {
                            dragOffsetX.animateTo(-sheetWidthPx.coerceAtLeast(320f), tween(170, easing = FastOutSlowInEasing))
                            latestOnDismiss()
                        }
                    }
                } else {
                    scope.launch { dragOffsetX.animateTo(0f, spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow)) }
                }
            },
        ) { change, dragAmount ->
            val next = (dragOffsetX.value + dragAmount).coerceAtMost(0f)
            if (!isExiting && (dragAmount < 0f || dragOffsetX.value < 0f)) {
                change.consume()
                velTracker.addPosition(change.uptimeMillis, change.position)
                scope.launch(start = CoroutineStart.UNDISPATCHED) { dragOffsetX.snapTo(next) }
            }
        }
    }

    val chat = chatPage?.chat
    val isGroup = chat?.kind == "group"
    val sheetShape = remember { RoundedCornerShape(24.dp) }
    val baseScrim = glassSheetScrimColor(deckColors.isDark)
    val effectiveTint = if (glassTint != Color.Transparent) glassTint else colorScheme.primary
    val cardBg = if (deckColors.isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.50f)
    val cardBorder = if (deckColors.isDark) Color.White.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.58f)

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.CenterStart,
    ) {
        val maxSheetH = (maxHeight * 0.90f).coerceAtLeast(360.dp)
        val maxSheetW = (maxWidth * 0.94f).coerceAtMost(560.dp)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val dragFrac = (-dragOffsetX.value / sheetWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val openFrac = (openAnim.value * (1f - dragFrac)).coerceIn(0f, 1f)
                    drawRect(baseScrim.copy(alpha = baseScrim.alpha * 0.55f * openFrac))
                }
                .clickable(
                    enabled = !isExiting,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = triggerDismiss,
                ),
        )

        Box(
            modifier = Modifier
                .width(maxSheetW)
                .height(maxSheetH)
                .imePadding()
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .onSizeChanged { sheetWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                .graphicsLayer {
                    val hiddenOffset = -(sheetWidthPx.coerceAtLeast(320f) + 40f)
                    translationX = hiddenOffset * (1f - openAnim.value) + dragOffsetX.value
                    alpha = openAnim.value.coerceIn(0f, 1f)
                }
                .then(leftSwipeModifier)
                .liquidGlass(
                    cornerRadius = 24.dp,
                    isDark = deckColors.isDark,
                    tint = effectiveTint,
                    strong = true,
                    useContentBackdrop = true,
                    refractionThickness = 18.dp,
                    dispersion = 4.6f,
                    glareFactor = 0.42f,
                    shapeOverride = sheetShape,
                    backdropMinIntervalMs = if (openAnim.value >= 0.999f && kotlin.math.abs(dragOffsetX.value) < 0.5f) 2_000L else 32L,
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    IconButton(onClick = triggerDismiss) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back)
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = chat != null) {
                                if (chat != null && !isGroup && chat.otherUid != null) {
                                    onOpenFriendProfile(chat.otherUid, chat.title, null)
                                } else if (isGroup) {
                                    showMembersDialog = true
                                }
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FriendInitialsAvatar(
                            displayName = chat?.title ?: "...",
                            avatarUrl = chat?.avatarUrl,
                            isOnline = chat?.isOnline == true,
                            sizeDp = 40,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = chat?.title ?: "...",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = when {
                                    chat?.kind == "group" -> strings.chatMembersCountLabel(chat.membersCount)
                                    chat?.isOnline == true -> strings.friendsOnlineLabel
                                    else -> strings.friendsOfflineLabel
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (chat?.isOnline == true) colorScheme.primary else colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    IconButton(onClick = triggerDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = strings.close)
                    }
                }

                // Messages list
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    val messages = remember(chatPage?.messages) {
                        chatPage?.messages.orEmpty().distinctBy { it.id }
                    }
                    if (isLoading && messages.isEmpty()) {
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.Center),
                            color = colorScheme.primary,
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            reverseLayout = true,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(messages, key = { it.id }) { msg ->
                                val isMine = msg.senderUid == myUid
                                ChatBubbleItem(
                                    msg = msg,
                                    isMine = isMine,
                                    isGroup = isGroup,
                                    cardBg = cardBg,
                                    cardBorder = cardBorder,
                                    onPlayTrack = onPlayTrack,
                                    onEnqueueTrack = onEnqueueTrack,
                                    onOpenCrate = onOpenCrate,
                                    onJoinRoom = onJoinRoom,
                                )
                            }
                        }
                    }
                }

                // Media attachment tray
                AnimatedVisibility(
                    visible = showAttachPicker,
                    enter = PlatterMotion.ExpandEnter,
                    exit = PlatterMotion.ExpandExit,
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = cardBg,
                        border = BorderStroke(1.dp, cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(
                                    strings.attachFromQueueLabel,
                                    strings.playlistsSection,
                                    strings.albumsSection,
                                ).forEachIndexed { idx, label ->
                                    val selected = attachTab == idx
                                    Surface(
                                        shape = CircleShape,
                                        color = if (selected) colorScheme.primary else Color.Transparent,
                                        border = BorderStroke(1.dp, if (selected) colorScheme.primary else cardBorder),
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable { attachTab = idx },
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (selected) colorScheme.onPrimary else colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        )
                                    }
                                }
                            }
                            LazyColumn(
                                modifier = Modifier.heightIn(max = 176.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                when (attachTab) {
                                    0 -> {
                                        val candidates = buildList {
                                            currentTrack?.let { add(it) }
                                            queueTracks.filter { it.id != currentTrack?.id }.forEach { add(it) }
                                        }.distinctBy { it.id }.take(16)
                                        itemsIndexed(candidates, key = { idx, tr -> "tr_${idx}_${tr.id}" }) { _, tr ->
                                            AttachCandidateRow(
                                                title = tr.title,
                                                subtitle = tr.artists,
                                                coverUrl = tr.coverUrl(100),
                                                isCurrent = tr.id == currentTrack?.id,
                                                onClick = {
                                                    showAttachPicker = false
                                                    scope.launch { onSendMessage(draft, tr.toChatAttachment()); draft = "" }
                                                },
                                            )
                                        }
                                    }
                                    1 -> {
                                        val pls = userCrates.filter {
                                            it.type == CrateType.USER_PLAYLIST || it.type == CrateType.LIKES
                                        }.distinctBy { it.id }
                                        itemsIndexed(pls, key = { idx, pl -> "pl_${idx}_${pl.id}" }) { _, pl ->
                                            AttachCandidateRow(
                                                title = strings.crateTitle(pl),
                                                subtitle = strings.formatTrackCount(pl.trackCount),
                                                coverUrl = pl.coverUrl(100),
                                                onClick = {
                                                    val att = pl.toChatAttachment() ?: return@AttachCandidateRow
                                                    showAttachPicker = false
                                                    scope.launch { onSendMessage(draft, att); draft = "" }
                                                },
                                            )
                                        }
                                    }
                                    else -> {
                                        val albs = userCrates.filter { it.type == CrateType.ALBUM }.distinctBy { it.id }
                                        itemsIndexed(albs, key = { idx, alb -> "alb_${idx}_${alb.id}" }) { _, alb ->
                                            AttachCandidateRow(
                                                title = alb.title,
                                                subtitle = alb.subtitle,
                                                coverUrl = alb.coverUrl(100),
                                                onClick = {
                                                    val att = alb.toChatAttachment() ?: return@AttachCandidateRow
                                                    showAttachPicker = false
                                                    scope.launch { onSendMessage(draft, att); draft = "" }
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Composer bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (showAttachPicker) colorScheme.primary else cardBg,
                        border = BorderStroke(1.dp, if (showAttachPicker) colorScheme.primary else cardBorder),
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .clickable { showAttachPicker = !showAttachPicker },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (showAttachPicker) Icons.Rounded.Close else Icons.Rounded.Add,
                                contentDescription = null,
                                tint = if (showAttachPicker) colorScheme.onPrimary else colorScheme.onSurface,
                            )
                        }
                    }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it.take(1000) },
                        placeholder = { Text(strings.chatMessageHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                val text = draft.trim()
                                if (text.isNotEmpty() && !isSending) {
                                    isSending = true
                                    draft = ""
                                    scope.launch {
                                        onSendMessage(text, null)
                                        isSending = false
                                    }
                                }
                            },
                        ),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.weight(1f).trackTextInputFocus(),
                    )
                    Surface(
                        shape = CircleShape,
                        color = if (draft.isNotBlank()) colorScheme.primary else cardBg,
                        border = BorderStroke(1.dp, if (draft.isNotBlank()) colorScheme.primary else cardBorder),
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .clickable(enabled = draft.isNotBlank() && !isSending) {
                                val text = draft.trim()
                                if (text.isNotEmpty()) {
                                    isSending = true
                                    draft = ""
                                    scope.launch {
                                        onSendMessage(text, null)
                                        isSending = false
                                    }
                                }
                            },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = null,
                                tint = if (draft.isNotBlank()) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showMembersDialog && chatPage != null) {
        AlertDialog(
            onDismissRequest = { showMembersDialog = false },
            title = { Text(chatPage.chat.title, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    chatPage.members.forEach { m ->
                        val canOpen = m.uid != myUid
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .then(
                                    if (canOpen) {
                                        Modifier.clickable {
                                            showMembersDialog = false
                                            onOpenFriendProfile(m.uid, m.displayName, m.handle)
                                        }
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            FriendInitialsAvatar(
                                displayName = m.displayName,
                                avatarUrl = m.avatarUrl,
                                isOnline = m.isOnline,
                                sizeDp = 34,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(m.displayName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                m.handle?.let {
                                    Text("@$it", style = MaterialTheme.typography.labelSmall, color = colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (onLeaveGroup != null) {
                    TextButton(
                        onClick = {
                            showMembersDialog = false
                            scope.launch {
                                val res = onLeaveGroup()
                                if (res.isSuccess) triggerDismiss()
                            }
                        },
                    ) {
                        Text(strings.chatLeaveGroupAction, color = colorScheme.error)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showMembersDialog = false }) {
                    Text(strings.close)
                }
            },
        )
    }
}

private suspend fun withFrameNanosDummy() {
    androidx.compose.runtime.withFrameNanos { }
}

@Composable
private fun ChatBubbleItem(
    msg: ChatMessageDto,
    isMine: Boolean,
    isGroup: Boolean,
    cardBg: Color,
    cardBorder: Color,
    onPlayTrack: (Track) -> Unit,
    onEnqueueTrack: (Track) -> Unit,
    onOpenCrate: (Crate) -> Unit,
    onJoinRoom: (String) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val bubbleBg = if (isMine) colorScheme.primary.copy(alpha = 0.22f) else cardBg
    val bubbleBorder = if (isMine) colorScheme.primary.copy(alpha = 0.45f) else cardBorder

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (!isMine && isGroup) {
            FriendInitialsAvatar(
                displayName = msg.senderName,
                avatarUrl = msg.senderAvatarUrl,
                isOnline = false,
                sizeDp = 28,
            )
            Spacer(Modifier.width(6.dp))
        }
        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isMine) 16.dp else 4.dp,
                bottomEnd = if (isMine) 4.dp else 16.dp,
            ),
            color = bubbleBg,
            border = BorderStroke(1.dp, bubbleBorder),
            modifier = Modifier.widthIn(max = 310.dp),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (!isMine && isGroup) {
                    Text(
                        text = msg.senderName,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.primary,
                    )
                }
                msg.attachment?.let { att ->
                    val cov = formatYandexCoverUrl(att.coverUri, 200)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colorScheme.surface.copy(alpha = 0.45f),
                        border = BorderStroke(0.8.dp, cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                when (att.type) {
                                    "track" -> onPlayTrack(att.toTrack())
                                    "playlist", "album" -> onOpenCrate(att.toCrate())
                                    "room_invite" -> att.roomCode?.let(onJoinRoom)
                                }
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (cov != null) {
                                    AsyncImage(
                                        model = cov,
                                        contentDescription = att.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(
                                        imageVector = when (att.type) {
                                            "playlist" -> Icons.Rounded.LibraryMusic
                                            "album" -> Icons.Rounded.Album
                                            "room_invite" -> Icons.Rounded.Groups
                                            else -> Icons.Rounded.MusicNote
                                        },
                                        contentDescription = null,
                                        tint = colorScheme.primary,
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = att.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = when (att.type) {
                                        "playlist" -> if (att.trackCount > 0) strings.formatTrackCount(att.trackCount) else strings.playlistsSection
                                        "album" -> att.subtitle.ifBlank { strings.albumsSection }
                                        else -> att.subtitle
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (att.type == "track") {
                                IconButton(
                                    onClick = { onEnqueueTrack(att.toTrack()) },
                                    modifier = Modifier.size(30.dp),
                                ) {
                                    Icon(Icons.Rounded.AddToQueue, contentDescription = strings.addToQueueAction, modifier = Modifier.size(18.dp))
                                }
                            }
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                if (msg.text.isNotBlank()) {
                    Text(
                        text = msg.text,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                val ts = formatChatTimestamp(msg.createdAtMs)
                if (ts.isNotEmpty()) {
                    Text(
                        text = ts,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.End),
                    )
                }
            }
        }
    }
}

@Composable
private fun AttachCandidateRow(
    title: String,
    subtitle: String,
    coverUrl: String?,
    isCurrent: Boolean = false,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (coverUrl != null) {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(18.dp))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (isCurrent) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun CreateGroupChatDialog(
    friends: List<FriendSummaryDto>,
    onCreate: suspend (title: String, memberUids: List<Long>) -> Result<Any>,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val scope = rememberCoroutineScope()
    var titleDraft by remember { mutableStateOf("") }
    val selectedUids = remember { mutableStateListOf<Long>() }
    var isCreating by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.newGroupChatAction, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = titleDraft,
                    onValueChange = { titleDraft = it.take(60) },
                    label = { Text(strings.groupChatTitleHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().trackTextInputFocus(),
                )
                Text(strings.selectFriendsForGroup, style = MaterialTheme.typography.labelMedium, color = colorScheme.onSurfaceVariant)
                val uniqueDialogFriends = remember(friends) { friends.distinctBy { it.uid } }
                LazyColumn(
                    modifier = Modifier.heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(uniqueDialogFriends, key = { it.uid }) { fr ->
                        val checked = selectedUids.contains(fr.uid)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (checked) colorScheme.primary.copy(alpha = 0.16f) else colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, if (checked) colorScheme.primary else colorScheme.outline.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    if (checked) selectedUids.remove(fr.uid) else selectedUids.add(fr.uid)
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                FriendInitialsAvatar(
                                    displayName = fr.displayName,
                                    avatarUrl = fr.avatarUrl,
                                    isOnline = fr.isOnline,
                                    sizeDp = 32,
                                )
                                Text(fr.displayName, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = titleDraft.trim().isNotEmpty() && selectedUids.isNotEmpty() && !isCreating,
                onClick = {
                    isCreating = true
                    scope.launch {
                        val res = onCreate(titleDraft.trim(), selectedUids.toList())
                        isCreating = false
                        if (res.isSuccess) onDismiss()
                    }
                },
            ) {
                Text(strings.createGroupAction, color = colorScheme.primary)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        },
    )
}

@Composable
fun ShareToChatDialog(
    attachment: ChatAttachmentDto,
    chats: List<ChatSummaryDto>,
    friends: List<FriendSummaryDto>,
    onSend: (chatId: Long?, friendUid: Long?, note: String, targetName: String) -> Unit,
    onSystemShare: (() -> Unit)? = null,
    onOpenFriendsHub: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    var noteDraft by remember(attachment.id, attachment.type) { mutableStateOf("") }

    val dmByFriendUid = remember(chats) {
        chats.filter { it.kind == "dm" && it.otherUid != null }.associateBy { it.otherUid!! }
    }
    val groupChats = remember(chats) { chats.filter { it.kind == "group" }.distinctBy { it.id } }
    val uniqueFriends = remember(friends) { friends.distinctBy { it.uid } }
    val rowBg = if (deckColors.isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.56f)
    val rowBorder = Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.58f)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = modalGlassContainerColor(deckColors.isDark, false),
        title = { Text(strings.sendToChatAction, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (attachment.subtitle.isNotBlank()) {
                        "${attachment.subtitle} — ${attachment.title}"
                    } else {
                        attachment.title
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (onSystemShare != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colorScheme.primary.copy(alpha = if (deckColors.isDark) 0.18f else 0.14f),
                        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.42f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onDismiss()
                                onSystemShare()
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = strings.shareAction,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = strings.shareAction,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.primary,
                            )
                        }
                    }
                }
                if (groupChats.isEmpty() && friends.isEmpty()) {
                    Text(
                        text = strings.friendsEmptyHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                } else {
                    OutlinedTextField(
                        value = noteDraft,
                        onValueChange = { noteDraft = it.take(160) },
                        placeholder = { Text(strings.shareTrackMessageHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().trackTextInputFocus(),
                    )
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(groupChats, key = { "grp_${it.id}" }) { chat ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = rowBg,
                                border = BorderStroke(1.dp, rowBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onSend(chat.id, null, noteDraft, chat.title) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    FriendInitialsAvatar(
                                        displayName = chat.title,
                                        avatarUrl = chat.avatarUrl,
                                        isOnline = chat.isOnline,
                                        sizeDp = 34,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(chat.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            strings.chatMembersCountLabel(chat.membersCount),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                        items(uniqueFriends, key = { "fr_${it.uid}" }) { friend ->
                            val existingDmId = dmByFriendUid[friend.uid]?.id
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = rowBg,
                                border = BorderStroke(1.dp, rowBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onSend(existingDmId, friend.uid, noteDraft, friend.displayName) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    FriendInitialsAvatar(
                                        displayName = friend.displayName,
                                        avatarUrl = friend.avatarUrl,
                                        isOnline = friend.isOnline,
                                        sizeDp = 34,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(friend.displayName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        friend.handle?.let {
                                            Text("@$it", style = MaterialTheme.typography.labelSmall, color = colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (groupChats.isEmpty() && friends.isEmpty()) {
                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenFriendsHub()
                    },
                ) {
                    Text(strings.socialHubFriendsTab, color = colorScheme.primary)
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text(strings.close, color = colorScheme.primary)
                }
            }
        },
    )
}
