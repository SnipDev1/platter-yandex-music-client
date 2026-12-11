package com.platter.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.platter.music.data.api.ChatSummaryDto
import com.platter.music.data.api.FriendNowPlayingDto
import com.platter.music.data.api.FriendRequestItemDto
import com.platter.music.data.api.FriendSearchResultDto
import com.platter.music.data.api.FriendSelfProfileDto
import com.platter.music.data.api.FriendSummaryDto
import com.platter.music.data.api.FriendsLinkRules
import com.platter.music.domain.model.Track
import com.platter.music.playback.FriendsUiState
import com.platter.music.playback.ListeningRoomState
import com.platter.music.playback.ParticipantPermissionOverrides
import com.platter.music.playback.RoomPermissions
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.platform.PlatterHaptic
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.glassSheetScrimColor
import com.platter.music.ui.theme.liquidGlass
import kotlinx.coroutines.launch

@Composable
fun SocialHubSheet(
    initialTab: Int = 0, // 0 = Chats, 1 = Friends, 2 = Room
    friendsState: FriendsUiState,
    prefilledFriendCode: String? = null,
    roomState: ListeningRoomState,
    prefilledRoomJoinCode: String? = null,
    glassTint: Color = Color.Transparent,
    onRefreshFriends: () -> Unit,
    onSearchFriends: (String) -> Unit,
    onSendFriendRequest: suspend (targetUid: Long?, query: String?) -> Result<Any>,
    onAcceptFriendRequest: suspend (uid: Long) -> Result<Any>,
    onDeclineFriendRequest: suspend (uid: Long) -> Result<Any>,
    onUpdateMyProfile: suspend (displayName: String?, handle: String?) -> Result<Any>,
    onUploadAvatar: suspend (ByteArray) -> Result<FriendSelfProfileDto>,
    onResetAvatar: suspend () -> Result<FriendSelfProfileDto>,
    onMarkInboxRead: () -> Unit,
    onOpenFriendProfile: (FriendSummaryDto) -> Unit,
    onOpenFriendPrivacy: () -> Unit,
    onOpenChat: (Long) -> Unit,
    onStartDmChat: suspend (Long) -> Result<ChatSummaryDto>,
    onCreateGroupChat: suspend (title: String, memberUids: List<Long>) -> Result<ChatSummaryDto>,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onEnqueueTrack: (Track) -> Unit,
    onSendReaction: suspend (friendUid: Long, emoji: String, trackId: String?, trackTitle: String) -> Result<Unit>,
    onCreateRoom: suspend (guestPermissions: RoomPermissions) -> Result<ListeningRoomState>,
    onJoinRoom: suspend (codeOrLink: String) -> Result<ListeningRoomState>,
    onLeaveOrCloseRoom: () -> Unit,
    onTransferHost: (targetDeviceId: String) -> Unit,
    onUpdateGuestPermissions: (permissions: RoomPermissions) -> Unit,
    onUpdateParticipantPermissions: (targetDeviceId: String, overrides: ParticipantPermissionOverrides) -> Unit,
    onUpdateNickname: (nickname: String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var activeTab by remember(initialTab, prefilledRoomJoinCode, prefilledFriendCode) {
        mutableIntStateOf(
            when {
                !prefilledRoomJoinCode.isNullOrBlank() -> 2
                !prefilledFriendCode.isNullOrBlank() -> 1
                else -> initialTab.coerceIn(0, 2)
            },
        )
    }

    var searchQuery by remember(prefilledFriendCode) { mutableStateOf(prefilledFriendCode.orEmpty()) }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showMyQrDialog by remember { mutableStateOf(false) }
    var showFriendQrScanner by remember { mutableStateOf(false) }
    var noticeBanner by remember { mutableStateOf<String?>(null) }

    val openAnim = remember { Animatable(0f) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var panelWidthPx by remember { mutableFloatStateOf(with(density) { 360.dp.toPx() }) }
    var isClosing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onRefreshFriends()
        openAnim.animateTo(1f, spring(dampingRatio = 0.88f, stiffness = 360f))
    }

    LaunchedEffect(activeTab, friendsState.unreadInboxCount) {
        if (activeTab == 0 && friendsState.unreadInboxCount > 0) {
            onMarkInboxRead()
        }
    }

    val closeDrawer: () -> Unit = {
        if (!isClosing) {
            isClosing = true
            scope.launch {
                openAnim.animateTo(0f, tween(200, easing = FastOutSlowInEasing))
                onDismiss()
            }
        }
    }

    PlatformBackHandler(onBack = closeDrawer)

    val effectiveTint = if (glassTint != Color.Transparent) glassTint else colorScheme.surface
    val cardBg = if (deckColors.isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.56f)
    val cardBorder = if (deckColors.isDark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.65f)
    val drawerShape = remember { RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp) }

    val dragFraction = (-dragOffsetX / panelWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
    val scrimFraction = (openAnim.value * (1f - dragFraction)).coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(glassSheetScrimColor(deckColors.isDark).copy(alpha = 0.52f * scrimFraction))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = closeDrawer,
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        val drawerMaxWidth = (maxWidth * 0.90f).coerceAtMost(420.dp)

        Box(
            modifier = Modifier
                .width(drawerMaxWidth)
                .fillMaxHeight()
                .onSizeChanged { if (it.width > 0) panelWidthPx = it.width.toFloat() }
                .pointerInput(Unit) {
                    val velocityTracker = VelocityTracker()
                    detectHorizontalDragGestures(
                        onDragStart = {
                            isDragging = true
                            velocityTracker.resetTracking()
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            dragOffsetX = (dragOffsetX + dragAmount).coerceAtMost(0f)
                        },
                        onDragEnd = {
                            isDragging = false
                            val vx = velocityTracker.calculateVelocity().x
                            if (dragOffsetX < -panelWidthPx * 0.30f || vx < -650f) {
                                closeDrawer()
                            } else {
                                dragOffsetX = 0f
                            }
                        },
                        onDragCancel = {
                            isDragging = false
                            dragOffsetX = 0f
                        },
                    )
                }
                .liquidGlass(
                    cornerRadius = 28.dp,
                    isDark = deckColors.isDark,
                    tint = effectiveTint,
                    strong = true,
                    useContentBackdrop = true,
                    blurRadius = 14.dp,
                    refractionThickness = 18.dp,
                    dispersion = 4.2f,
                    glareFactor = 0.16f,
                    fresnelFactor = 0.08f,
                    shapeOverride = drawerShape,
                    translationOffsetProvider = {
                        val f = openAnim.value.coerceIn(0f, 1f)
                        Offset(-(1f - f) * panelWidthPx + dragOffsetX, 0f)
                    },
                    backdropMinIntervalMs = if (isDragging) 16L else 48L,
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                // Header: profile avatar + actions + close
                SocialDrawerHeader(
                    me = friendsState.me,
                    hasFriends = friendsState.friends.isNotEmpty(),
                    onOpenEditProfile = {
                        uiActions.triggerHaptic(PlatterHaptic.LIGHT_TAP)
                        showEditProfileDialog = true
                    },
                    onCopyInvite = {
                        val url = friendsState.me?.shareUrl?.takeIf { it.isNotBlank() } ?: return@SocialDrawerHeader
                        uiActions.triggerHaptic(PlatterHaptic.LIGHT_TAP)
                        uiActions.copyToClipboard("Platter", url)
                        noticeBanner = strings.friendsInviteLinkCopiedMsg
                    },
                    onShowQr = {
                        uiActions.triggerHaptic(PlatterHaptic.LIGHT_TAP)
                        showMyQrDialog = true
                    },
                    onNewGroup = {
                        uiActions.triggerHaptic(PlatterHaptic.LIGHT_TAP)
                        showCreateGroupDialog = true
                    },
                    onOpenPrivacy = {
                        uiActions.triggerHaptic(PlatterHaptic.LIGHT_TAP)
                        onOpenFriendPrivacy()
                    },
                    onClose = closeDrawer,
                )

                Spacer(Modifier.height(10.dp))

                // 3-Tab Switcher: Чаты | Друзья | Комната
                SocialTabsBar(
                    activeTab = activeTab,
                    unreadChatsCount = friendsState.unreadChatsCount,
                    incomingRequestsCount = friendsState.incoming.size,
                    roomActive = roomState.isActive,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    onSelectTab = { tab ->
                        uiActions.triggerHaptic(PlatterHaptic.LIGHT_TAP)
                        activeTab = tab
                    },
                )

                AnimatedVisibility(visible = !noticeBanner.isNullOrBlank()) {
                    noticeBanner?.let { msg ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colorScheme.primary.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = strings.close,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { noticeBanner = null },
                                    tint = colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (activeTab) {
                        0 -> ChatsTabBody(
                            chats = friendsState.chats,
                            friendsCount = friendsState.friends.size,
                            isLoading = friendsState.isLoading,
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            onOpenChat = { chatId ->
                                uiActions.triggerHaptic(PlatterHaptic.LIGHT_TAP)
                                onOpenChat(chatId)
                            },
                            onCreateGroup = { showCreateGroupDialog = true },
                            onGoToFriends = { activeTab = 1 },
                        )

                        1 -> FriendsTabBody(
                            friendsState = friendsState,
                            searchQuery = searchQuery,
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            onQueryChange = { q ->
                                searchQuery = q
                                if (q.trim().length >= 2) {
                                    onSearchFriends(q.trim())
                                }
                            },
                            onSubmitAddOrSearch = {
                                val raw = searchQuery.trim()
                                if (raw.isEmpty()) return@FriendsTabBody
                                scope.launch {
                                    val code = FriendsLinkRules.parseFriendCodeInput(raw)
                                    if (code != null) {
                                        val res = onSendFriendRequest(null, code)
                                        if (res.isSuccess) {
                                            uiActions.triggerHaptic(PlatterHaptic.SUCCESS)
                                            searchQuery = ""
                                            noticeBanner = strings.friendsRequestedStatus
                                        } else {
                                            uiActions.triggerHaptic(PlatterHaptic.ERROR)
                                            noticeBanner = strings.friendUserNotFoundMsg
                                        }
                                    } else {
                                        onSearchFriends(raw)
                                    }
                                }
                            },
                            onScanQr = { showFriendQrScanner = true },
                            onSendRequest = { uid, query ->
                                scope.launch {
                                    val res = onSendFriendRequest(uid, query)
                                    if (res.isSuccess) {
                                        uiActions.triggerHaptic(PlatterHaptic.SUCCESS)
                                        noticeBanner = strings.friendsRequestedStatus
                                    } else {
                                        uiActions.triggerHaptic(PlatterHaptic.ERROR)
                                    }
                                }
                            },
                            onAcceptRequest = { uid ->
                                scope.launch {
                                    val res = onAcceptFriendRequest(uid)
                                    if (res.isSuccess) uiActions.triggerHaptic(PlatterHaptic.SUCCESS)
                                }
                            },
                            onDeclineRequest = { uid ->
                                scope.launch {
                                    onDeclineFriendRequest(uid)
                                    uiActions.triggerHaptic(PlatterHaptic.LIGHT_TAP)
                                }
                            },
                            onOpenFriendProfile = onOpenFriendProfile,
                            onOpenDmChat = { fUid ->
                                scope.launch {
                                    uiActions.triggerHaptic(PlatterHaptic.LIGHT_TAP)
                                    val res = onStartDmChat(fUid)
                                    res.getOrNull()?.let { chat ->
                                        onOpenChat(chat.id)
                                    }
                                }
                            },
                            onPlayFriendTrack = { np ->
                                val tr = np.toPlayableTrack()
                                onPlayTrack(tr, listOf(tr))
                            },
                            onJoinRoom = { code ->
                                scope.launch {
                                    val res = onJoinRoom(code)
                                    if (res.isSuccess) {
                                        uiActions.triggerHaptic(PlatterHaptic.SUCCESS)
                                        activeTab = 2
                                    }
                                }
                            },
                            onSendReaction = { fUid, emoji, trackId, title ->
                                scope.launch {
                                    val res = onSendReaction(fUid, emoji, trackId, title)
                                    if (res.isSuccess) {
                                        uiActions.triggerHaptic(PlatterHaptic.MESSAGE_SENT)
                                        noticeBanner = strings.reactionSentMsg(emoji)
                                    }
                                }
                            },
                        )

                        else -> ListeningRoomSheetBody(
                            roomState = roomState,
                            prefilledJoinCode = prefilledRoomJoinCode,
                            scrollState = rememberScrollState(),
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            onCreateRoom = onCreateRoom,
                            onJoinRoom = onJoinRoom,
                            onLeaveOrCloseRoom = onLeaveOrCloseRoom,
                            onTransferHost = onTransferHost,
                            onUpdateGuestPermissions = onUpdateGuestPermissions,
                            onUpdateParticipantPermissions = onUpdateParticipantPermissions,
                            onUpdateNickname = onUpdateNickname,
                            onDismiss = closeDrawer,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }

    if (showCreateGroupDialog) {
        CreateGroupChatDialog(
            friends = friendsState.friends,
            onCreate = { title, memberUids ->
                onCreateGroupChat(title, memberUids).also { res ->
                    res.getOrNull()?.let { created ->
                        uiActions.triggerHaptic(PlatterHaptic.SUCCESS)
                        onOpenChat(created.id)
                    }
                }
            },
            onDismiss = { showCreateGroupDialog = false },
        )
    }

    if (showEditProfileDialog) {
        EditSelfProfileDialog(
            me = friendsState.me,
            isUpdating = friendsState.isUpdatingProfile,
            onPickAndUploadAvatar = {
                uiActions.pickPlaylistCoverImage { pickResult ->
                    val bytes = pickResult?.getOrNull() ?: return@pickPlaylistCoverImage
                    scope.launch {
                        val res = onUploadAvatar(bytes)
                        if (res.isSuccess) {
                            uiActions.triggerHaptic(PlatterHaptic.SUCCESS)
                            noticeBanner = strings.avatarUpdatedMsg
                        } else {
                            uiActions.triggerHaptic(PlatterHaptic.ERROR)
                            noticeBanner = res.exceptionOrNull()?.message
                        }
                    }
                }
            },
            onResetAvatar = {
                scope.launch {
                    val res = onResetAvatar()
                    if (res.isSuccess) {
                        uiActions.triggerHaptic(PlatterHaptic.LIGHT_TAP)
                        noticeBanner = strings.avatarUpdatedMsg
                    }
                }
            },
            onSave = { name, handle ->
                scope.launch {
                    val res = onUpdateMyProfile(name, handle)
                    if (res.isSuccess) {
                        uiActions.triggerHaptic(PlatterHaptic.SUCCESS)
                        showEditProfileDialog = false
                    } else {
                        uiActions.triggerHaptic(PlatterHaptic.ERROR)
                        val msg = res.exceptionOrNull()?.message.orEmpty()
                        noticeBanner = if (msg.contains("handle", ignoreCase = true) || msg.contains("taken", ignoreCase = true)) {
                            strings.friendsHandleTakenMsg
                        } else {
                            msg.ifBlank { strings.syncFailedMsg }
                        }
                    }
                }
            },
            onDismiss = { showEditProfileDialog = false },
        )
    }

    if (showMyQrDialog) {
        val me = friendsState.me
        val shareContent = me?.shareUrl?.takeIf { it.isNotBlank() } ?: me?.deepLink.orEmpty()
        AlertDialog(
            onDismissRequest = { showMyQrDialog = false },
            title = { Text(me?.displayName?.ifBlank { "Platter" } ?: "Platter", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (shareContent.isNotBlank()) {
                        RoomQrCodeCanvas(
                            content = shareContent,
                            modifier = Modifier.size(200.dp),
                        )
                    }
                    me?.handle?.takeIf { it.isNotBlank() }?.let { h ->
                        Text("@$h", style = MaterialTheme.typography.titleSmall, color = colorScheme.primary)
                    }
                    me?.friendCode?.takeIf { it.isNotBlank() }?.let { c ->
                        Text(c, style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (shareContent.isNotBlank()) {
                            uiActions.shareText("Platter", shareContent)
                        }
                    },
                ) { Text(strings.roomShareInviteAction) }
            },
            dismissButton = {
                TextButton(onClick = { showMyQrDialog = false }) { Text(strings.close) }
            },
        )
    }

    if (showFriendQrScanner) {
        RoomQrScanDialog(
            onDecoded = { raw ->
                showFriendQrScanner = false
                val code = FriendsLinkRules.parseFriendCodeInput(raw) ?: raw.trim()
                if (code.isNotBlank()) {
                    searchQuery = code
                    activeTab = 1
                    scope.launch {
                        val res = onSendFriendRequest(null, code)
                        if (res.isSuccess) {
                            uiActions.triggerHaptic(PlatterHaptic.SUCCESS)
                            searchQuery = ""
                            noticeBanner = strings.friendsRequestedStatus
                        } else {
                            uiActions.triggerHaptic(PlatterHaptic.ERROR)
                            noticeBanner = strings.friendUserNotFoundMsg
                        }
                    }
                }
            },
            onDismiss = { showFriendQrScanner = false },
        )
    }
}

@Composable
private fun SocialDrawerHeader(
    me: FriendSelfProfileDto?,
    hasFriends: Boolean,
    onOpenEditProfile: () -> Unit,
    onCopyInvite: () -> Unit,
    onShowQr: () -> Unit,
    onNewGroup: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onClose: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onOpenEditProfile),
        ) {
            FriendInitialsAvatar(
                displayName = me?.displayName?.ifBlank { "Me" } ?: "Me",
                avatarUrl = me?.avatarUrl,
                isOnline = true,
                sizeDp = 44,
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onOpenEditProfile)
                .padding(horizontal = 4.dp, vertical = 2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = me?.displayName?.ifBlank { "Platter" } ?: "Platter",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = strings.friendsEditProfileTitle,
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
            }
            val sub = buildString {
                me?.handle?.takeIf { it.isNotBlank() }?.let { append("@$it · ") }
                me?.friendCode?.takeIf { it.isNotBlank() }?.let { append(it) }
            }.ifBlank { strings.friendsOnlineLabel }
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (hasFriends) {
            IconButton(onClick = onNewGroup, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.Groups, contentDescription = strings.newGroupChatAction, modifier = Modifier.size(19.dp))
            }
        }
        IconButton(onClick = onShowQr, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Rounded.QrCode2, contentDescription = strings.roomShowQrAction, modifier = Modifier.size(19.dp))
        }
        IconButton(onClick = onCopyInvite, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Rounded.ContentCopy, contentDescription = strings.roomCopyCodeDesc, modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onOpenPrivacy, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Rounded.Lock, contentDescription = strings.friendsPrivacyTitle, modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Rounded.Close, contentDescription = strings.close, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun SocialTabsBar(
    activeTab: Int,
    unreadChatsCount: Int,
    incomingRequestsCount: Int,
    roomActive: Boolean,
    cardBg: Color,
    cardBorder: Color,
    onSelectTab: (Int) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val tabs = listOf(
        Triple(0, strings.chatsTabTitle, unreadChatsCount),
        Triple(1, strings.socialHubFriendsTab, incomingRequestsCount),
        Triple(2, strings.socialHubRoomTab, 0),
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cardBg,
        border = BorderStroke(1.dp, cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            tabs.forEach { (idx, label, badge) ->
                val selected = activeTab == idx
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) colorScheme.primary else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectTab(idx) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) colorScheme.onPrimary else colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (badge > 0) {
                            Spacer(Modifier.width(5.dp))
                            Surface(
                                shape = CircleShape,
                                color = if (selected) colorScheme.onPrimary else colorScheme.primary,
                            ) {
                                Text(
                                    text = if (badge > 99) "99+" else badge.toString(),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) colorScheme.primary else colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                )
                            }
                        } else if (idx == 2 && roomActive) {
                            Spacer(Modifier.width(5.dp))
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) colorScheme.onPrimary else colorScheme.primary),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatsTabBody(
    chats: List<ChatSummaryDto>,
    friendsCount: Int,
    isLoading: Boolean,
    cardBg: Color,
    cardBorder: Color,
    onOpenChat: (Long) -> Unit,
    onCreateGroup: () -> Unit,
    onGoToFriends: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (friendsCount > 0) {
            OutlinedButton(
                onClick = onCreateGroup,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(strings.newGroupChatAction, fontWeight = FontWeight.SemiBold)
            }
        }

        if (chats.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = cardBg,
                border = BorderStroke(1.dp, cardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.ChatBubbleOutline,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(30.dp),
                        )
                        Text(
                            text = strings.chatsEmptyHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = onGoToFriends,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text(strings.socialHubFriendsTab)
                        }
                    }
                }
            }
        } else {
            chats.forEach { chat ->
                val isGroup = chat.kind == "group"
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardBg,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (chat.unreadCount > 0) colorScheme.primary.copy(alpha = 0.5f) else cardBorder,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onOpenChat(chat.id) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (isGroup) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(colorScheme.primary.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Groups, contentDescription = null, tint = colorScheme.primary)
                            }
                        } else {
                            FriendInitialsAvatar(
                                displayName = chat.title.ifBlank { "?" },
                                avatarUrl = chat.avatarUrl,
                                isOnline = chat.isOnline,
                                sizeDp = 46,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = chat.title.ifBlank { "Chat #${chat.id}" },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (isGroup) {
                                    Text(
                                        text = strings.chatMembersCountLabel(chat.membersCount),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            val last = chat.lastMessage
                            val previewText = when {
                                last?.attachment != null && last.text.isNotBlank() -> "${last.attachment.title} · ${last.text}"
                                last?.attachment != null -> "♪ ${last.attachment.title}"
                                !last?.text.isNullOrBlank() -> last!!.text
                                chat.isOnline -> strings.friendsOnlineLabel
                                else -> strings.friendsOfflineLabel
                            }
                            Text(
                                text = previewText,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (last == null && chat.isOnline) colorScheme.primary else colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (chat.unreadCount > 0) {
                            Surface(
                                shape = CircleShape,
                                color = colorScheme.primary,
                            ) {
                                Text(
                                    text = if (chat.unreadCount > 99) "99+" else chat.unreadCount.toString(),
                                    color = colorScheme.onPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FriendsTabBody(
    friendsState: FriendsUiState,
    searchQuery: String,
    cardBg: Color,
    cardBorder: Color,
    onQueryChange: (String) -> Unit,
    onSubmitAddOrSearch: () -> Unit,
    onScanQr: () -> Unit,
    onSendRequest: (uid: Long?, query: String?) -> Unit,
    onAcceptRequest: (Long) -> Unit,
    onDeclineRequest: (Long) -> Unit,
    onOpenFriendProfile: (FriendSummaryDto) -> Unit,
    onOpenDmChat: (Long) -> Unit,
    onPlayFriendTrack: (FriendNowPlayingDto) -> Unit,
    onJoinRoom: (String) -> Unit,
    onSendReaction: (friendUid: Long, emoji: String, trackId: String?, trackTitle: String) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Add / Search row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onQueryChange,
                placeholder = { Text(strings.friendsAddPlaceholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmitAddOrSearch() }),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.weight(1f).trackTextInputFocus(),
            )
            IconButton(onClick = onSubmitAddOrSearch) {
                Icon(Icons.Rounded.Add, contentDescription = strings.friendsAddAction, tint = colorScheme.primary)
            }
            IconButton(onClick = onScanQr) {
                Icon(Icons.Rounded.QrCodeScanner, contentDescription = strings.roomScanQrAction)
            }
        }

        // Search results
        if (searchQuery.trim().length >= 2 && friendsState.searchResults.isNotEmpty()) {
            friendsState.searchResults.forEach { res ->
                SearchResultCard(
                    item = res,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    onSendRequest = { onSendRequest(res.uid, null) },
                )
            }
        }

        // Incoming requests
        if (friendsState.incoming.isNotEmpty()) {
            Text(
                text = strings.friendsRequestsIncomingTitle,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colorScheme.primary,
            )
            friendsState.incoming.forEach { req ->
                FriendRequestCard(
                    req = req,
                    isIncoming = true,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    onAccept = { onAcceptRequest(req.uid) },
                    onDecline = { onDeclineRequest(req.uid) },
                )
            }
        }

        // Friends list (online first)
        val sortedFriends = remember(friendsState.friends) {
            friendsState.friends.sortedWith(
                compareByDescending<FriendSummaryDto> { it.isOnline }
                    .thenByDescending { it.nowPlaying != null }
                    .thenBy { it.displayName.lowercase() },
            )
        }

        if (sortedFriends.isEmpty() && friendsState.incoming.isEmpty() && friendsState.outgoing.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = cardBg,
                border = BorderStroke(1.dp, cardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = strings.friendsEmptyHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            sortedFriends.forEach { friend ->
                FriendDrawerCard(
                    friend = friend,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    onOpenProfile = { onOpenFriendProfile(friend) },
                    onOpenDmChat = { onOpenDmChat(friend.uid) },
                    onPlayNowPlaying = { np -> onPlayFriendTrack(np) },
                    onJoinRoom = { code -> onJoinRoom(code) },
                    onReact = { emoji ->
                        val np = friend.nowPlaying
                        onSendReaction(friend.uid, emoji, np?.trackId, np?.title.orEmpty())
                    },
                )
            }
        }

        // Outgoing requests
        if (friendsState.outgoing.isNotEmpty()) {
            Text(
                text = strings.friendsRequestsOutgoingTitle,
                style = MaterialTheme.typography.labelLarge,
                color = colorScheme.onSurfaceVariant,
            )
            friendsState.outgoing.forEach { req ->
                FriendRequestCard(
                    req = req,
                    isIncoming = false,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    onAccept = {},
                    onDecline = { onDeclineRequest(req.uid) },
                )
            }
        }
    }
}

@Composable
private fun SearchResultCard(
    item: FriendSearchResultDto,
    cardBg: Color,
    cardBorder: Color,
    onSendRequest: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = BorderStroke(1.dp, cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FriendInitialsAvatar(
                displayName = item.displayName,
                avatarUrl = item.avatarUrl,
                isOnline = false,
                sizeDp = 38,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(item.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                item.handle?.takeIf { it.isNotBlank() }?.let { h ->
                    Text("@$h", style = MaterialTheme.typography.labelSmall, color = colorScheme.onSurfaceVariant)
                }
            }
            when (item.relation) {
                "friend" -> Text(strings.friendsAcceptedStatus, style = MaterialTheme.typography.labelSmall, color = colorScheme.primary)
                "outgoing" -> Text(strings.friendsRequestedStatus, style = MaterialTheme.typography.labelSmall, color = colorScheme.onSurfaceVariant)
                else -> Button(
                    onClick = onSendRequest,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Text(strings.friendsAddAction, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun FriendRequestCard(
    req: FriendRequestItemDto,
    isIncoming: Boolean,
    cardBg: Color,
    cardBorder: Color,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = BorderStroke(1.dp, if (isIncoming) colorScheme.primary.copy(alpha = 0.45f) else cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FriendInitialsAvatar(
                displayName = req.displayName,
                avatarUrl = req.avatarUrl,
                isOnline = false,
                sizeDp = 38,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(req.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                req.handle?.takeIf { it.isNotBlank() }?.let { h ->
                    Text("@$h", style = MaterialTheme.typography.labelSmall, color = colorScheme.onSurfaceVariant)
                }
            }
            if (isIncoming) {
                Button(
                    onClick = onAccept,
                    colors = ButtonDefaults.buttonColors(containerColor = colorScheme.primary, contentColor = colorScheme.onPrimary),
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = strings.friendsAcceptAction, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.friendsAcceptAction, fontSize = 12.sp)
                }
            }
            IconButton(onClick = onDecline, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = strings.cancel, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun FriendDrawerCard(
    friend: FriendSummaryDto,
    cardBg: Color,
    cardBorder: Color,
    onOpenProfile: () -> Unit,
    onOpenDmChat: () -> Unit,
    onPlayNowPlaying: (FriendNowPlayingDto) -> Unit,
    onJoinRoom: (String) -> Unit,
    onReact: (String) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val np = friend.nowPlaying

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cardBg,
        border = BorderStroke(
            width = 1.dp,
            color = if (friend.isOnline) colorScheme.primary.copy(alpha = 0.42f) else cardBorder,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpenProfile),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FriendInitialsAvatar(
                    displayName = friend.displayName,
                    avatarUrl = friend.avatarUrl,
                    isOnline = friend.isOnline,
                    sizeDp = 44,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = friend.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        friend.handle?.takeIf { it.isNotBlank() }?.let { h ->
                            Text(
                                text = "@$h",
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    val statusLine = when {
                        np != null && friend.isOnline && !np.paused -> "${strings.friendsLiveNowPrefix}${np.title} — ${np.artists}"
                        np != null -> "${strings.friendsLastTrackPrefix}${np.title} — ${np.artists}"
                        friend.isOnline -> strings.friendsOnlineLabel
                        else -> strings.friendsOfflineLabel
                    }
                    Text(
                        text = statusLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (friend.isOnline) colorScheme.primary else colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (np != null) {
                    IconButton(
                        onClick = { onPlayNowPlaying(np) },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = strings.playPlaylistAction, tint = colorScheme.primary)
                    }
                }
                IconButton(
                    onClick = onOpenDmChat,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = strings.writeMessageAction, tint = colorScheme.primary)
                }
            }

            if (np != null || !friend.activeRoomCode.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (np != null) {
                        listOf("🔥", "❤️", "🎧", "✨").forEach { emoji ->
                            Surface(
                                shape = CircleShape,
                                color = Color.Transparent,
                                border = BorderStroke(1.dp, cardBorder),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onReact(emoji) },
                            ) {
                                Text(
                                    text = emoji,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    friend.activeRoomCode?.takeIf { it.isNotBlank() && friend.allowRoomInvites }?.let { code ->
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.primary.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { onJoinRoom(code) },
                        ) {
                            Text(
                                text = strings.friendsJoinRoomCta,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditSelfProfileDialog(
    me: FriendSelfProfileDto?,
    isUpdating: Boolean,
    onPickAndUploadAvatar: () -> Unit,
    onResetAvatar: () -> Unit,
    onSave: (displayName: String?, handle: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    var nameDraft by remember(me?.displayName) { mutableStateOf(me?.displayName.orEmpty()) }
    var handleDraft by remember(me?.handle) { mutableStateOf(me?.handle.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.friendsEditProfileTitle, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                FriendInitialsAvatar(
                    displayName = nameDraft.ifBlank { me?.displayName.orEmpty() },
                    avatarUrl = me?.avatarUrl,
                    isOnline = true,
                    sizeDp = 72,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onPickAndUploadAvatar,
                        enabled = !isUpdating,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.changeAvatarAction, fontSize = 12.sp)
                    }
                    if (!me?.avatarUrl.isNullOrBlank()) {
                        TextButton(
                            onClick = onResetAvatar,
                            enabled = !isUpdating,
                        ) {
                            Text(strings.resetAvatarAction, fontSize = 12.sp, color = colorScheme.onSurfaceVariant)
                        }
                    }
                }
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it.take(40) },
                    label = { Text(strings.friendsDisplayNameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().trackTextInputFocus(),
                )
                OutlinedTextField(
                    value = handleDraft,
                    onValueChange = { handleDraft = it.lowercase().filter { ch -> ch.isLetterOrDigit() || ch == '_' }.take(24) },
                    label = { Text(strings.friendsHandleLabel) },
                    supportingText = { Text(strings.friendsHandleHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().trackTextInputFocus(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isUpdating,
                onClick = {
                    onSave(
                        nameDraft.trim().takeIf { it.isNotEmpty() },
                        handleDraft.trim().takeIf { it.isNotEmpty() },
                    )
                },
            ) {
                if (isUpdating) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text(strings.apply, color = colorScheme.primary)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}

private fun FriendNowPlayingDto.toPlayableTrack(): Track = Track(
    id = trackId,
    albumId = albumId,
    title = title,
    artists = artists,
    durationMs = 0L,
    coverUri = coverUri,
)
