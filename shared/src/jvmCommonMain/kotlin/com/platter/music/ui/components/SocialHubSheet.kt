package com.platter.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddToQueue
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HeadsetOff
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Reply
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import com.platter.music.data.api.ChatAttachmentDto
import com.platter.music.data.api.ChatImageUploadResponseDto
import com.platter.music.data.api.ChatMemberDto
import com.platter.music.data.api.ChatMessageDto
import com.platter.music.data.api.ChatMessagesPageDto
import com.platter.music.data.api.ChatReactionDto
import com.platter.music.data.api.ChatSummaryDto
import com.platter.music.data.api.CommonTrackDto
import com.platter.music.data.api.FriendInboxItemDto
import com.platter.music.data.api.FriendNowPlayingDto
import com.platter.music.data.api.FriendPrivacySettings
import com.platter.music.data.api.FriendRequestItemDto
import com.platter.music.data.api.FriendSearchResultDto
import com.platter.music.data.api.FriendSelfProfileDto
import com.platter.music.data.api.FriendSummaryDto
import com.platter.music.data.api.FriendsLinkRules
import com.platter.music.data.api.UserPublicProfileDto
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.formatYandexCoverUrl
import com.platter.music.playback.FriendLoadedProfile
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
import com.platter.music.ui.theme.modalGlassContainerColor
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

sealed interface SocialDrawerRoute {
    data object Home : SocialDrawerRoute
    data object Room : SocialDrawerRoute
    data object Notifications : SocialDrawerRoute
    data class Chat(val chatId: Long) : SocialDrawerRoute
    data class GroupSettings(val chatId: Long) : SocialDrawerRoute
    data object CreateGroup : SocialDrawerRoute
    data object AddFriend : SocialDrawerRoute
    data class FriendProfile(
        val friendUid: Long,
        val fallbackName: String,
        val fallbackHandle: String? = null,
    ) : SocialDrawerRoute
    data object EditProfile : SocialDrawerRoute
    data object Privacy : SocialDrawerRoute
}

@Composable
fun SocialHubSheet(
    initialTab: Int = 0, // 0 = Friends+Chats, 1 = Room
    initialRoute: SocialDrawerRoute = SocialDrawerRoute.Home,
    routeEpoch: Int = 0,
    friendsState: FriendsUiState,
    prefilledFriendCode: String? = null,
    roomState: ListeningRoomState,
    prefilledRoomJoinCode: String? = null,
    currentTrack: Track? = null,
    queueTracks: List<Track> = emptyList(),
    userCrates: List<Crate> = emptyList(),
    accountUid: Long? = null,
    glassTint: Color = Color.Transparent,
    hapticsEnabled: Boolean = true,
    onRefreshFriends: () -> Unit,
    onMarkInboxRead: () -> Unit = {},
    onOpenTrackComments: ((Track) -> Unit)? = null,
    onLongPressTrack: ((Track) -> Unit)? = null,
    onDragTracksToQueueStart: ((List<Track>, Offset) -> Unit)? = null,
    onDragTracksToQueueMove: ((Offset) -> Unit)? = null,
    onDragTracksToQueueEnd: ((List<Track>, Offset) -> Unit)? = null,
    onDragTracksToQueueCancel: (() -> Unit)? = null,
    onSearchFriends: (String) -> Unit,
    onSendFriendRequest: suspend (targetUid: Long?, query: String?) -> Result<Any>,
    onAcceptFriendRequest: suspend (uid: Long) -> Result<Any>,
    onDeclineFriendRequest: suspend (uid: Long) -> Result<Any>,
    onRemoveFriend: suspend (uid: Long) -> Result<Any>,
    onUpdateMyProfile: suspend (displayName: String?, handle: String?) -> Result<Any>,
    onUploadAvatar: suspend (ByteArray) -> Result<FriendSelfProfileDto>,
    onResetAvatar: suspend () -> Result<FriendSelfProfileDto>,
    onUpdatePrivacy: suspend (FriendPrivacySettings) -> Unit,
    onToggleHiddenPlaylist: suspend (Int) -> Unit,
    onLoadFriendProfile: suspend (Long) -> Result<FriendLoadedProfile>,
    onOpenChat: (Long) -> Unit,
    onCloseChat: () -> Unit = {},
    onStartDmChat: suspend (Long) -> Result<ChatSummaryDto>,
    onCreateGroupChat: suspend (title: String, memberUids: List<Long>) -> Result<ChatSummaryDto>,
    onUploadChatAvatar: suspend (chatId: Long, jpegBytes: ByteArray) -> Result<ChatSummaryDto>,
    onUploadChatImage: suspend (chatId: Long, imageBytes: ByteArray) -> Result<ChatImageUploadResponseDto>,
    onUpdateGroupChat: suspend (chatId: Long, title: String) -> Result<ChatSummaryDto>,
    onAddGroupMembers: suspend (chatId: Long, memberUids: List<Long>) -> Result<ChatSummaryDto>,
    onUpdateGroupMemberRole: suspend (chatId: Long, targetUid: Long, role: String) -> Result<Unit>,
    onKickGroupMember: suspend (chatId: Long, targetUid: Long) -> Result<Unit>,
    onBindGroupRoom: suspend (chatId: Long, roomCode: String?) -> Result<ChatSummaryDto>,
    onLeaveChat: suspend (chatId: Long) -> Result<Unit>,
    onGetChatDraft: (chatId: Long) -> String,
    onSaveChatDraft: (chatId: Long, text: String) -> Unit,
    onSendChatMessage: suspend (chatId: Long, text: String, attachment: ChatAttachmentDto?, replyToMessageId: Long?) -> Result<ChatMessageDto>,
    onDeleteChatMessage: suspend (chatId: Long, messageId: Long) -> Result<Unit>,
    onToggleChatReaction: suspend (chatId: Long, messageId: Long, emoji: String) -> Result<List<ChatReactionDto>>,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onEnqueueTrack: (Track) -> Unit,
    onPlayFriendWave: (seeds: List<String>, title: String) -> Unit,
    onOpenArtist: (artistId: Long, name: String) -> Unit,
    onOpenCrate: (Crate) -> Unit,
    onOpenAlbum: ((albumId: String) -> Unit)? = null,
    onLoadPublicProfile: (suspend (Long) -> Result<UserPublicProfileDto>)? = null,
    onSendFriendRequestToUid: (suspend (Long) -> Result<Any>)? = null,
    onSendReaction: suspend (friendUid: Long, emoji: String, trackId: String?, trackTitle: String) -> Result<Any>,
    onInviteFriendToRoom: suspend (friendUid: Long, roomCode: String) -> Result<Any>,
    onCreateRoom: suspend (guestPermissions: RoomPermissions) -> Result<ListeningRoomState>,
    onJoinRoom: suspend (codeOrLink: String) -> Result<ListeningRoomState>,
    onLeaveOrCloseRoom: () -> Unit,
    onTransferHost: (targetDeviceId: String) -> Unit,
    onUpdateGuestPermissions: (permissions: RoomPermissions) -> Unit,
    onUpdateParticipantPermissions: (targetDeviceId: String, overrides: ParticipantPermissionOverrides) -> Unit,
    onUpdateNickname: (nickname: String) -> Unit,
    onSettledChanged: (Boolean) -> Unit = {},
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    var filterQuery by remember { mutableStateOf("") }

    val routeStack = remember {
        mutableStateListOf<SocialDrawerRoute>().apply {
            add(SocialDrawerRoute.Home)
            if (initialRoute != SocialDrawerRoute.Home) {
                add(initialRoute)
            } else if (!prefilledRoomJoinCode.isNullOrBlank() || initialTab == 1) {
                add(SocialDrawerRoute.Room)
            }
        }
    }
    val currentRoute = routeStack.lastOrNull() ?: SocialDrawerRoute.Home

    fun pushRoute(route: SocialDrawerRoute) {
        if (currentRoute == route) return
        if (route is SocialDrawerRoute.Chat) {
            onOpenChat(route.chatId)
        }
        routeStack.add(route)
    }

    fun popRouteOrClose(closeFn: () -> Unit) {
        if (routeStack.size > 1) {
            val popped = routeStack.removeAt(routeStack.lastIndex)
            if (popped is SocialDrawerRoute.Chat && routeStack.lastOrNull() !is SocialDrawerRoute.Chat) {
                onCloseChat()
            }
        } else {
            closeFn()
        }
    }

    LaunchedEffect(initialRoute, initialTab, prefilledRoomJoinCode, routeEpoch) {
        if (initialRoute != SocialDrawerRoute.Home) {
            if (initialRoute is SocialDrawerRoute.Chat) {
                onOpenChat(initialRoute.chatId)
            }
            if (routeStack.lastOrNull() != initialRoute) {
                routeStack.add(initialRoute)
            }
        } else if (!prefilledRoomJoinCode.isNullOrBlank() || initialTab == 1) {
            if (routeStack.lastOrNull() != SocialDrawerRoute.Room) {
                routeStack.add(SocialDrawerRoute.Room)
            }
        }
    }

    LaunchedEffect(filterQuery) {
        val clean = filterQuery.trim()
        if (clean.length >= 2) {
            delay(280L)
            onSearchFriends(clean)
        }
    }

    LaunchedEffect(prefilledFriendCode) {
        if (!prefilledFriendCode.isNullOrBlank() && currentRoute == SocialDrawerRoute.Home) {
            routeStack.add(SocialDrawerRoute.AddFriend)
        }
    }

    var showMoreMenu by remember { mutableStateOf(false) }
    var showMyQrDialog by remember { mutableStateOf(false) }
    var noticeBanner by remember { mutableStateOf<String?>(null) }

    val openAnim = remember { Animatable(0f) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var panelWidthPx by remember { mutableFloatStateOf(with(density) { 360.dp.toPx() }) }
    var isClosing by remember { mutableStateOf(false) }
    val drawerSettled by remember {
        derivedStateOf { !isDragging && !isClosing && openAnim.value >= 0.999f }
    }
    LaunchedEffect(drawerSettled) {
        onSettledChanged(drawerSettled)
    }
    DisposableEffect(Unit) {
        onDispose { onSettledChanged(false) }
    }

    LaunchedEffect(currentRoute) {
        if (currentRoute != SocialDrawerRoute.Home) {
            dragOffsetX = 0f
            isDragging = false
        }
    }

    LaunchedEffect(Unit) {
        onRefreshFriends()
        openAnim.animateTo(1f, spring(dampingRatio = 0.92f, stiffness = 205f))
    }

    val closeDrawer: () -> Unit = {
        if (!isClosing) {
            isClosing = true
            scope.launch {
                openAnim.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
                onDismiss()
            }
        }
    }

    PlatformBackHandler(
        onBack = {
            when {
                showMoreMenu -> showMoreMenu = false
                routeStack.size > 1 -> popRouteOrClose(closeDrawer)
                else -> closeDrawer()
            }
        },
    )

    val effectiveTint = if (glassTint != Color.Transparent) glassTint else colorScheme.surface
    val cardBg = if (deckColors.isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.54f)
    val cardBorder = Color.White.copy(alpha = if (deckColors.isDark) 0.16f else 0.62f)
    val extraFrostColor = if (deckColors.isDark) Color(0xFF0A0D16) else Color(0xFFF6F8FC)
    val drawerShape = remember { RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp) }
    val baseScrimColor = remember(deckColors.isDark) { glassSheetScrimColor(deckColors.isDark) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                val dragFraction = (-dragOffsetX / panelWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                val scrimFraction = (openAnim.value * (1f - dragFraction)).coerceIn(0f, 1f)
                drawRect(baseScrimColor.copy(alpha = 0.50f * scrimFraction))
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = closeDrawer,
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        val drawerMaxWidth = (maxWidth * 0.90f).coerceAtMost(420.dp)
        val translationXProvider: () -> Float = {
            -(1f - openAnim.value.coerceIn(0f, 1f)) * panelWidthPx + dragOffsetX.coerceAtMost(0f)
        }

        Box(
            modifier = Modifier
                .width(drawerMaxWidth)
                .fillMaxHeight()
                .onSizeChanged { if (it.width > 0) panelWidthPx = it.width.toFloat() }
                .then(
                    if (currentRoute == SocialDrawerRoute.Home) {
                        Modifier.pointerInput(Unit) {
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
                                    if (dragOffsetX < -panelWidthPx * 0.28f || vx < -650f) {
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
                    } else {
                        Modifier
                    },
                )
                .graphicsLayer {
                    translationX = translationXProvider()
                    alpha = (openAnim.value * 4f).coerceIn(0f, 1f)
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
                    translationOffsetProvider = { Offset(translationXProvider(), 0f) },
                    restingRootPositionProvider = { Offset.Zero },
                    backdropMinIntervalMs = if (drawerSettled) 64L else 32L,
                )
                .drawBehind {
                    val dragFraction = (-dragOffsetX / panelWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val extraAlpha = openAnim.value.coerceIn(0f, 1f) * (1f - dragFraction) * 0.13f
                    if (extraAlpha > 0.002f) {
                        drawRect(extraFrostColor.copy(alpha = extraAlpha))
                    }
                }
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
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                noticeBanner?.let { banner ->
                    LaunchedEffect(banner) {
                        kotlinx.coroutines.delay(2_200L)
                        if (noticeBanner == banner) noticeBanner = null
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colorScheme.primary.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                    ) {
                        Text(
                            text = banner,
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.primary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }

                when (val route = currentRoute) {
                    SocialDrawerRoute.Home -> {
                        SocialHomeHeader(
                            me = friendsState.me,
                            searchQuery = filterQuery,
                            bellUnreadCount = friendsState.unreadInboxCount + friendsState.incoming.size,
                            roomIsActive = roomState.isActive,
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            onSearchQueryChange = { filterQuery = it },
                            onOpenEditProfile = {
                                uiActions.triggerHaptic(PlatterHaptic.LIGHT_TAP)
                                pushRoute(SocialDrawerRoute.EditProfile)
                            },
                            onOpenNotifications = {
                                uiActions.triggerHaptic(PlatterHaptic.LIGHT_TAP)
                                pushRoute(SocialDrawerRoute.Notifications)
                            },
                            onOpenMenu = {
                                uiActions.triggerHaptic(PlatterHaptic.LIGHT_TAP)
                                showMoreMenu = true
                            },
                        )

                        Spacer(Modifier.height(10.dp))

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        ) {
                            UnifiedFriendsChatsTab(
                                friendsState = friendsState,
                                filterQuery = filterQuery,
                                cardBg = cardBg,
                                cardBorder = cardBorder,
                                onGetChatDraft = onGetChatDraft,
                                onAcceptRequest = { uid ->
                                    scope.launch {
                                        val r = onAcceptFriendRequest(uid)
                                        if (r.isSuccess) {
                                            uiActions.triggerHaptic(PlatterHaptic.SUCCESS)
                                        }
                                    }
                                },
                                onDeclineRequest = { uid -> scope.launch { onDeclineFriendRequest(uid) } },
                                onSendFriendRequest = { uid ->
                                    scope.launch {
                                        onSendFriendRequest(uid, null).onSuccess {
                                            uiActions.triggerHaptic(PlatterHaptic.SUCCESS)
                                            noticeBanner = strings.friendsRequestedStatus
                                        }.onFailure { err ->
                                            noticeBanner = err.localizedMessage
                                        }
                                    }
                                },
                                onOpenChat = { chatId -> pushRoute(SocialDrawerRoute.Chat(chatId)) },
                                onOpenOrCreateDm = { friend ->
                                    scope.launch {
                                        val existing = friendsState.chats.firstOrNull {
                                            it.kind == "dm" && it.otherUid == friend.uid
                                        }
                                        if (existing != null) {
                                            pushRoute(SocialDrawerRoute.Chat(existing.id))
                                        } else {
                                            onStartDmChat(friend.uid).onSuccess { summary ->
                                                pushRoute(SocialDrawerRoute.Chat(summary.id))
                                            }.onFailure { err ->
                                                noticeBanner = err.localizedMessage
                                            }
                                        }
                                    }
                                },
                                onOpenFriendProfile = { friend ->
                                    pushRoute(
                                        SocialDrawerRoute.FriendProfile(
                                            friendUid = friend.uid,
                                            fallbackName = friend.displayName,
                                            fallbackHandle = friend.handle,
                                        ),
                                    )
                                },
                                onOpenGroupSettings = { chatId ->
                                    pushRoute(SocialDrawerRoute.GroupSettings(chatId))
                                },
                                onPlayFriendNowPlaying = { np ->
                                    val tr = np.toPlayableTrack()
                                    onPlayTrack(tr, listOf(tr))
                                    closeDrawer()
                                },
                                onOpenAddFriend = { pushRoute(SocialDrawerRoute.AddFriend) },
                            )
                        }
                    }

                    SocialDrawerRoute.Room -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            DrawerTopSubHeader(
                                title = strings.socialHubRoomTab,
                                cardBg = cardBg,
                                cardBorder = cardBorder,
                                onBack = { popRouteOrClose(closeDrawer) },
                            )
                            Spacer(Modifier.height(10.dp))
                            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                                ListeningRoomSheetBody(
                                    roomState = roomState,
                                    prefilledJoinCode = prefilledRoomJoinCode,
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
                                    onOpenUserProfile = { uid, name ->
                                        pushRoute(SocialDrawerRoute.FriendProfile(uid, name, null))
                                    },
                                )
                            }
                        }
                    }

                    SocialDrawerRoute.Notifications -> {
                        InPlaceNotificationsScreen(
                            friendsState = friendsState,
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            onBack = { popRouteOrClose(closeDrawer) },
                            onMarkRead = onMarkInboxRead,
                            onAcceptRequest = { uid ->
                                scope.launch {
                                    onAcceptFriendRequest(uid).onSuccess {
                                        uiActions.triggerHaptic(PlatterHaptic.SUCCESS)
                                    }
                                }
                            },
                            onDeclineRequest = { uid -> scope.launch { onDeclineFriendRequest(uid) } },
                            onPlaySharedTrack = { tr ->
                                onPlayTrack(tr, listOf(tr))
                                closeDrawer()
                            },
                            onOpenTrackComments = { tr ->
                                closeDrawer()
                                onOpenTrackComments?.invoke(tr)
                            },
                            onJoinRoom = { code ->
                                scope.launch {
                                    onJoinRoom(code).onSuccess {
                                        routeStack.clear()
                                        routeStack.add(SocialDrawerRoute.Home)
                                        routeStack.add(SocialDrawerRoute.Room)
                                    }.onFailure { err ->
                                        noticeBanner = err.localizedMessage
                                    }
                                }
                            },
                            onOpenFriendProfile = { uid, name, handle ->
                                pushRoute(SocialDrawerRoute.FriendProfile(uid, name, handle))
                            },
                        )
                    }

                    is SocialDrawerRoute.Chat -> {
                        InPlaceChatScreen(
                            chatId = route.chatId,
                            myUid = friendsState.me?.uid ?: accountUid ?: 0L,
                            friendsState = friendsState,
                            roomState = roomState,
                            currentTrack = currentTrack,
                            queueTracks = queueTracks,
                            userCrates = userCrates,
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            onBack = { popRouteOrClose(closeDrawer) },
                            onLoadChat = { onOpenChat(route.chatId) },
                            onGetChatDraft = onGetChatDraft,
                            onSaveChatDraft = onSaveChatDraft,
                            onSendMessage = { text, att, replyId ->
                                onSendChatMessage(route.chatId, text, att, replyId)
                            },
                            onUploadChatImage = { bytes -> onUploadChatImage(route.chatId, bytes) },
                            onForwardToTarget = { targetChatId, targetFriendUid, msg ->
                                val resolvedId = targetChatId ?: if (targetFriendUid != null) {
                                    onStartDmChat(targetFriendUid).getOrNull()?.id
                                } else {
                                    null
                                }
                                if (resolvedId == null) {
                                    Result.failure(IllegalStateException("Target chat unavailable"))
                                } else {
                                    onSendChatMessage(resolvedId, msg.text, msg.attachment, null)
                                }
                            },
                            onNotice = { noticeBanner = it },
                            onDeleteMessage = { msgId -> onDeleteChatMessage(route.chatId, msgId) },
                            onToggleReaction = { msgId, emoji ->
                                onToggleChatReaction(route.chatId, msgId, emoji)
                            },
                            onPlayTrack = { tr ->
                                onPlayTrack(tr, listOf(tr))
                                closeDrawer()
                            },
                            onEnqueueTrack = onEnqueueTrack,
                            onOpenCrate = { crate ->
                                closeDrawer()
                                onOpenCrate(crate)
                            },
                            onJoinRoom = { code ->
                                scope.launch {
                                    onJoinRoom(code).onSuccess {
                                        routeStack.clear()
                                        routeStack.add(SocialDrawerRoute.Home)
                                        routeStack.add(SocialDrawerRoute.Room)
                                    }.onFailure { err ->
                                        noticeBanner = err.localizedMessage
                                    }
                                }
                            },
                            onStartGroupRoom = {
                                scope.launch {
                                    val targetCode = if (roomState.isActive && roomState.code.isNotBlank()) {
                                        roomState.code
                                    } else {
                                        onCreateRoom(RoomPermissions()).getOrNull()?.code
                                    }
                                    if (!targetCode.isNullOrBlank()) {
                                        onBindGroupRoom(route.chatId, targetCode).onFailure {
                                            noticeBanner = it.localizedMessage
                                        }
                                    }
                                }
                            },
                            onInviteFriendToRoom = { friendUid ->
                                scope.launch {
                                    val targetCode = if (roomState.isActive && roomState.code.isNotBlank()) {
                                        roomState.code
                                    } else {
                                        onCreateRoom(RoomPermissions()).getOrNull()?.code
                                    }
                                    if (!targetCode.isNullOrBlank()) {
                                        onInviteFriendToRoom(friendUid, targetCode).onSuccess {
                                            noticeBanner = strings.roomCopyCodeAction
                                        }.onFailure { err ->
                                            noticeBanner = err.localizedMessage
                                        }
                                    }
                                }
                            },
                            onOpenFriendProfile = { uid, name, handle ->
                                pushRoute(SocialDrawerRoute.FriendProfile(uid, name, handle))
                            },
                            onOpenGroupSettings = {
                                pushRoute(SocialDrawerRoute.GroupSettings(route.chatId))
                            },
                        )
                    }

                    is SocialDrawerRoute.GroupSettings -> {
                        InPlaceGroupSettingsScreen(
                            chatId = route.chatId,
                            myUid = friendsState.me?.uid ?: accountUid ?: 0L,
                            friendsState = friendsState,
                            roomState = roomState,
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            onBack = { popRouteOrClose(closeDrawer) },
                            onUploadChatAvatar = { bytes -> onUploadChatAvatar(route.chatId, bytes) },
                            onUpdateGroupTitle = { title -> onUpdateGroupChat(route.chatId, title) },
                            onAddMembers = { uids -> onAddGroupMembers(route.chatId, uids) },
                            onUpdateMemberRole = { targetUid, role ->
                                onUpdateGroupMemberRole(route.chatId, targetUid, role)
                            },
                            onKickMember = { targetUid -> onKickGroupMember(route.chatId, targetUid) },
                            onBindGroupRoom = { code -> onBindGroupRoom(route.chatId, code) },
                            onCreateRoom = onCreateRoom,
                            onJoinRoom = { code ->
                                scope.launch {
                                    onJoinRoom(code).onSuccess {
                                        routeStack.clear()
                                        routeStack.add(SocialDrawerRoute.Home)
                                        routeStack.add(SocialDrawerRoute.Room)
                                    }
                                }
                            },
                            onLeaveGroup = {
                                scope.launch {
                                    onLeaveChat(route.chatId).onSuccess {
                                        routeStack.clear()
                                        routeStack.add(SocialDrawerRoute.Home)
                                    }
                                }
                            },
                            onOpenMemberProfile = { uid, name, handle ->
                                pushRoute(SocialDrawerRoute.FriendProfile(uid, name, handle))
                            },
                            onNotice = { noticeBanner = it },
                        )
                    }

                    SocialDrawerRoute.CreateGroup -> {
                        InPlaceCreateGroupScreen(
                            friends = friendsState.friends,
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            onBack = { popRouteOrClose(closeDrawer) },
                            onCreateGroup = { title, memberUids, avatarBytes ->
                                scope.launch {
                                    onCreateGroupChat(title, memberUids).onSuccess { summary ->
                                        if (avatarBytes != null) {
                                            onUploadChatAvatar(summary.id, avatarBytes)
                                        }
                                        routeStack.removeAt(routeStack.lastIndex)
                                        pushRoute(SocialDrawerRoute.Chat(summary.id))
                                    }.onFailure { err ->
                                        noticeBanner = err.localizedMessage
                                    }
                                }
                            },
                        )
                    }

                    SocialDrawerRoute.AddFriend -> {
                        InPlaceAddFriendScreen(
                            friendsState = friendsState,
                            initialQuery = prefilledFriendCode.orEmpty(),
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            onBack = { popRouteOrClose(closeDrawer) },
                            onSearchFriends = onSearchFriends,
                            onSendRequest = { uid, q ->
                                scope.launch {
                                    onSendFriendRequest(uid, q).onSuccess {
                                        uiActions.triggerHaptic(PlatterHaptic.SUCCESS)
                                        noticeBanner = strings.friendsRequestedStatus
                                    }.onFailure { err ->
                                        noticeBanner = err.localizedMessage
                                    }
                                }
                            },
                            onCopyInvite = {
                                val url = friendsState.me?.shareUrl?.takeIf { it.isNotBlank() }
                                if (url != null) {
                                    uiActions.copyToClipboard("Platter", url)
                                    noticeBanner = strings.friendsInviteLinkCopiedMsg
                                }
                            },
                            onShowMyQr = { showMyQrDialog = true },
                        )
                    }

                    is SocialDrawerRoute.FriendProfile -> {
                        InPlaceFriendProfileScreen(
                            friendUid = route.friendUid,
                            myUid = friendsState.me?.uid ?: accountUid ?: 0L,
                            fallbackName = route.fallbackName,
                            fallbackHandle = route.fallbackHandle,
                            friendsState = friendsState,
                            roomState = roomState,
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            onBack = { popRouteOrClose(closeDrawer) },
                            onLoadProfile = onLoadFriendProfile,
                            onLoadPublicProfile = onLoadPublicProfile,
                            onAddFriend = { uid ->
                                val res = onSendFriendRequestToUid?.invoke(uid) ?: onSendFriendRequest(uid, null)
                                res.onSuccess {
                                    uiActions.triggerHaptic(PlatterHaptic.SUCCESS)
                                }.onFailure { err ->
                                    noticeBanner = err.localizedMessage
                                }
                            },
                            onAcceptFriend = { uid ->
                                onAcceptFriendRequest(uid).onSuccess {
                                    uiActions.triggerHaptic(PlatterHaptic.SUCCESS)
                                }.onFailure { err ->
                                    noticeBanner = err.localizedMessage
                                }
                            },
                            onOpenChat = {
                                scope.launch {
                                    val existing = friendsState.chats.firstOrNull {
                                        it.kind == "dm" && it.otherUid == route.friendUid
                                    }
                                    if (existing != null) {
                                        pushRoute(SocialDrawerRoute.Chat(existing.id))
                                    } else {
                                        onStartDmChat(route.friendUid).onSuccess { summary ->
                                            pushRoute(SocialDrawerRoute.Chat(summary.id))
                                        }.onFailure { err ->
                                            noticeBanner = err.localizedMessage
                                        }
                                    }
                                }
                            },
                            onInviteToRoom = {
                                scope.launch {
                                    val code = if (roomState.isActive && roomState.code.isNotBlank()) {
                                        roomState.code
                                    } else {
                                        onCreateRoom(RoomPermissions()).getOrNull()?.code
                                    }
                                    if (!code.isNullOrBlank()) {
                                        onInviteFriendToRoom(route.friendUid, code).onSuccess {
                                            uiActions.triggerHaptic(PlatterHaptic.SUCCESS)
                                            noticeBanner = strings.roomCopyCodeAction
                                        }
                                    }
                                }
                            },
                            onRemoveFriend = {
                                scope.launch {
                                    onRemoveFriend(route.friendUid).onSuccess {
                                        popRouteOrClose(closeDrawer)
                                    }
                                }
                            },
                            onPlayTrack = { tr, list ->
                                onPlayTrack(tr, list)
                                closeDrawer()
                            },
                            onEnqueueTrack = onEnqueueTrack,
                            hapticsEnabled = hapticsEnabled,
                            onLongPressTrack = onLongPressTrack,
                            onDragTracksToQueueStart = onDragTracksToQueueStart,
                            onDragTracksToQueueMove = onDragTracksToQueueMove,
                            onDragTracksToQueueEnd = onDragTracksToQueueEnd,
                            onDragTracksToQueueCancel = onDragTracksToQueueCancel,
                            onPlayFriendWave = { seeds, title ->
                                closeDrawer()
                                onPlayFriendWave(seeds, title)
                            },
                            onOpenArtist = { aid, name ->
                                closeDrawer()
                                onOpenArtist(aid, name)
                            },
                            onOpenCrate = { pl ->
                                closeDrawer()
                                onOpenCrate(pl)
                            },
                            onOpenAlbum = onOpenAlbum?.let { openAlb ->
                                { aid ->
                                    closeDrawer()
                                    openAlb(aid)
                                }
                            },
                            onJoinRoom = { code ->
                                scope.launch {
                                    onJoinRoom(code).onSuccess {
                                        routeStack.clear()
                                        routeStack.add(SocialDrawerRoute.Home)
                                        routeStack.add(SocialDrawerRoute.Room)
                                    }
                                }
                            },
                            onSendReaction = { emoji, tid, title ->
                                scope.launch {
                                    onSendReaction(route.friendUid, emoji, tid, title).onSuccess {
                                        uiActions.triggerHaptic(PlatterHaptic.SUCCESS)
                                    }.onFailure { err ->
                                        noticeBanner = err.localizedMessage ?: strings.reactionFailedMsg
                                    }
                                }
                            },
                        )
                    }

                    SocialDrawerRoute.EditProfile -> {
                        InPlaceEditProfileScreen(
                            me = friendsState.me,
                            isUpdating = friendsState.isUpdatingProfile,
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            onBack = { popRouteOrClose(closeDrawer) },
                            onPickAndUploadAvatar = {
                                uiActions.pickPlaylistCoverImage { pickResult ->
                                    val bytes = pickResult?.getOrNull() ?: return@pickPlaylistCoverImage
                                    scope.launch {
                                        onUploadAvatar(bytes).onSuccess {
                                            uiActions.triggerHaptic(PlatterHaptic.SUCCESS)
                                            noticeBanner = strings.avatarUpdatedMsg
                                        }.onFailure { err ->
                                            uiActions.triggerHaptic(PlatterHaptic.ERROR)
                                            noticeBanner = err.localizedMessage
                                        }
                                    }
                                }
                            },
                            onResetAvatar = {
                                scope.launch {
                                    onResetAvatar().onSuccess {
                                        noticeBanner = strings.avatarUpdatedMsg
                                    }
                                }
                            },
                            onSave = { name, handle ->
                                scope.launch {
                                    onUpdateMyProfile(name, handle).onSuccess {
                                        popRouteOrClose(closeDrawer)
                                    }.onFailure { err ->
                                        noticeBanner = err.localizedMessage
                                    }
                                }
                            },
                        )
                    }

                    SocialDrawerRoute.Privacy -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            DrawerTopSubHeader(
                                title = strings.friendsPrivacyTitle,
                                cardBg = cardBg,
                                cardBorder = cardBorder,
                                onBack = { popRouteOrClose(closeDrawer) },
                            )
                            Spacer(Modifier.height(10.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                FriendPrivacySettingsContent(
                                    privacy = friendsState.me?.privacy ?: FriendPrivacySettings(),
                                    userCrates = userCrates,
                                    accountUid = accountUid,
                                    onUpdatePrivacy = { next -> scope.launch { onUpdatePrivacy(next) } },
                                    onToggleHiddenPlaylist = { kind -> scope.launch { onToggleHiddenPlaylist(kind) } },
                                )
                            }
                        }
                    }
                }
            }

            // 1-tap Liquid Glass 3-dot popup menu (styled like RepeatHoldMenuCard)
            if (showMoreMenu) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { showMoreMenu = false },
                        ),
                )
            }
            AnimatedVisibility(
                visible = showMoreMenu,
                enter = fadeIn(tween(150)) + scaleIn(
                    initialScale = 0.88f,
                    transformOrigin = TransformOrigin(1f, 0f),
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium),
                ),
                exit = fadeOut(tween(120)) + scaleOut(
                    targetScale = 0.90f,
                    transformOrigin = TransformOrigin(1f, 0f),
                    animationSpec = tween(120),
                ),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 56.dp, end = 14.dp),
            ) {
                SocialThreeDotMenuCard(
                    roomIsActive = roomState.isActive,
                    onOpenRoom = {
                        showMoreMenu = false
                        pushRoute(SocialDrawerRoute.Room)
                    },
                    onCreateGroup = {
                        showMoreMenu = false
                        pushRoute(SocialDrawerRoute.CreateGroup)
                    },
                    onAddFriend = {
                        showMoreMenu = false
                        pushRoute(SocialDrawerRoute.AddFriend)
                    },
                    onCopyInvite = {
                        showMoreMenu = false
                        val url = friendsState.me?.shareUrl?.takeIf { it.isNotBlank() }
                        if (url != null) {
                            uiActions.copyToClipboard("Platter", url)
                            noticeBanner = strings.friendsInviteLinkCopiedMsg
                        }
                    },
                    onMyQr = {
                        showMoreMenu = false
                        showMyQrDialog = true
                    },
                    onOpenPrivacy = {
                        showMoreMenu = false
                        pushRoute(SocialDrawerRoute.Privacy)
                    },
                    onEditProfile = {
                        showMoreMenu = false
                        pushRoute(SocialDrawerRoute.EditProfile)
                    },
                )
            }
        }
    }

    if (showMyQrDialog) {
        val me = friendsState.me
        val qrContent = me?.shareUrl?.ifBlank { null }
            ?: me?.friendCode?.let { "platter://friend/$it" }
            ?: "platter://open"
        AlertDialog(
            onDismissRequest = { showMyQrDialog = false },
            containerColor = modalGlassContainerColor(deckColors.isDark, false),
            title = { Text(me?.displayName ?: strings.socialHubFriendsTab, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    RoomQrCodeCanvas(
                        content = qrContent,
                        modifier = Modifier.size(210.dp),
                    )
                    me?.friendCode?.takeIf { it.isNotBlank() }?.let { code ->
                        Text(
                            text = code,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = colorScheme.primary,
                        )
                    }
                    me?.handle?.takeIf { it.isNotBlank() }?.let { h ->
                        Text(
                            text = "@$h",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        uiActions.copyToClipboard("Platter", qrContent)
                        showMyQrDialog = false
                        noticeBanner = strings.friendsInviteLinkCopiedMsg
                    },
                ) {
                    Text(strings.socialCopyInviteAction, color = colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showMyQrDialog = false }) {
                    Text(strings.close)
                }
            },
        )
    }
}

@Composable
private fun SocialHomeHeader(
    me: FriendSelfProfileDto?,
    searchQuery: String,
    bellUnreadCount: Int,
    roomIsActive: Boolean,
    cardBg: Color,
    cardBorder: Color,
    onSearchQueryChange: (String) -> Unit,
    onOpenEditProfile: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenMenu: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FriendInitialsAvatar(
            displayName = me?.displayName?.ifBlank { "?" } ?: "?",
            avatarUrl = me?.avatarUrl,
            isOnline = true,
            sizeDp = 36,
            onClick = onOpenEditProfile,
        )

        GlassSearchBar(
            query = searchQuery,
            placeholder = strings.socialSearchFriendsHint,
            cardBg = cardBg,
            cardBorder = cardBorder,
            compact = true,
            modifier = Modifier.weight(1f),
            onQueryChange = onSearchQueryChange,
        )

        Box {
            GlassIconCircle(
                icon = Icons.Rounded.Notifications,
                contentDescription = strings.notificationsTitle,
                cardBg = if (bellUnreadCount > 0) colorScheme.primary.copy(alpha = 0.18f) else cardBg,
                cardBorder = if (bellUnreadCount > 0) colorScheme.primary.copy(alpha = 0.45f) else cardBorder,
                tint = if (bellUnreadCount > 0) colorScheme.primary else colorScheme.onSurface,
                onClick = onOpenNotifications,
            )
            if (bellUnreadCount > 0) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.primary,
                    modifier = Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-3).dp),
                ) {
                    Text(
                        text = bellUnreadCount.coerceAtMost(99).toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 4.5.dp, vertical = 1.dp),
                    )
                }
            }
        }

        Box {
            GlassIconCircle(
                icon = Icons.Rounded.MoreVert,
                contentDescription = strings.socialMoreMenuDesc,
                cardBg = cardBg,
                cardBorder = cardBorder,
                tint = colorScheme.onSurface,
                onClick = onOpenMenu,
            )
            if (roomIsActive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-1).dp, y = 1.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(colorScheme.primary),
                )
            }
        }
    }
}

@Composable
private fun SocialThreeDotMenuCard(
    roomIsActive: Boolean,
    onOpenRoom: () -> Unit,
    onCreateGroup: () -> Unit,
    onAddFriend: () -> Unit,
    onCopyInvite: () -> Unit,
    onMyQr: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onEditProfile: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val menuShape = RoundedCornerShape(22.dp)

    Surface(
        shape = menuShape,
        color = Color.Transparent,
        border = BorderStroke(
            width = 0.9.dp,
            color = Color.White.copy(alpha = if (deckColors.isDark) 0.16f else 0.58f),
        ),
        shadowElevation = 0.dp,
        modifier = Modifier
            .widthIn(min = 210.dp, max = 270.dp)
            .liquidGlass(
                cornerRadius = 22.dp,
                isDark = deckColors.isDark,
                tint = colorScheme.primary.copy(alpha = 0.22f),
                strong = true,
                useContentBackdrop = false,
                blurRadius = 18.dp,
                refractionThickness = 18.dp,
                dispersion = 4.4f,
                glareFactor = 0.22f,
                fresnelFactor = 0.08f,
                shapeOverride = menuShape,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            SocialMenuPopupItem(Icons.Rounded.Headphones, strings.socialHubRoomTab, onOpenRoom, highlight = roomIsActive)
            SocialMenuPopupItem(Icons.Rounded.Groups, strings.socialCreateGroupAction, onCreateGroup)
            SocialMenuPopupItem(Icons.Rounded.PersonAdd, strings.socialAddFriendAction, onAddFriend)
            SocialMenuPopupItem(Icons.Rounded.ContentCopy, strings.socialCopyInviteAction, onCopyInvite)
            SocialMenuPopupItem(Icons.Rounded.QrCode2, strings.socialMyQrAction, onMyQr)
            SocialMenuPopupItem(Icons.Rounded.Lock, strings.friendsPrivacyTitle, onOpenPrivacy)
            SocialMenuPopupItem(Icons.Rounded.Edit, strings.friendsEditProfileTitle, onEditProfile)
        }
    }
}

@Composable
private fun SocialMenuPopupItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    highlight: Boolean = false,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (highlight) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(colorScheme.primary),
            )
        }
    }
}

private sealed interface UnifiedSocialEntry {
    val key: String
    val sortUnread: Int
    val sortOnline: Boolean
    val sortTsMs: Long
    val sortName: String

    data class GroupChatEntry(val chat: ChatSummaryDto, val draft: String) : UnifiedSocialEntry {
        override val key: String get() = "grp_${chat.id}"
        override val sortUnread: Int get() = chat.unreadCount
        override val sortOnline: Boolean get() = chat.isOnline
        override val sortTsMs: Long get() = chat.updatedAtMs
        override val sortName: String get() = chat.title
    }

    data class FriendEntry(
        val friend: FriendSummaryDto,
        val dmChat: ChatSummaryDto?,
        val draft: String,
    ) : UnifiedSocialEntry {
        override val key: String get() = "fr_${friend.uid}"
        override val sortUnread: Int get() = dmChat?.unreadCount ?: 0
        override val sortOnline: Boolean get() = friend.isOnline
        override val sortTsMs: Long get() = dmChat?.updatedAtMs ?: friend.nowPlaying?.updatedAtMs ?: 0L
        override val sortName: String get() = friend.displayName
    }

    data class ExtraDmEntry(val chat: ChatSummaryDto, val draft: String) : UnifiedSocialEntry {
        override val key: String get() = "dm_${chat.id}"
        override val sortUnread: Int get() = chat.unreadCount
        override val sortOnline: Boolean get() = chat.isOnline
        override val sortTsMs: Long get() = chat.updatedAtMs
        override val sortName: String get() = chat.title
    }
}

@Composable
private fun UnifiedFriendsChatsTab(
    friendsState: FriendsUiState,
    filterQuery: String,
    cardBg: Color,
    cardBorder: Color,
    onGetChatDraft: (Long) -> String,
    onAcceptRequest: (Long) -> Unit,
    onDeclineRequest: (Long) -> Unit,
    onSendFriendRequest: (Long) -> Unit,
    onOpenChat: (Long) -> Unit,
    onCloseChat: () -> Unit = {},
    onOpenOrCreateDm: (FriendSummaryDto) -> Unit,
    onOpenFriendProfile: (FriendSummaryDto) -> Unit,
    onOpenGroupSettings: (Long) -> Unit,
    onPlayFriendNowPlaying: (FriendNowPlayingDto) -> Unit,
    onOpenAddFriend: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val trimmedQuery = filterQuery.trim()
    val showGlobalSearch = trimmedQuery.length >= 2

    val dmByFriendUid = remember(friendsState.chats) {
        friendsState.chats.filter { it.kind == "dm" && it.otherUid != null }.associateBy { it.otherUid!! }
    }
    val friendUids = remember(friendsState.friends) {
        friendsState.friends.map { it.uid }.toSet()
    }
    val globalSearchHits = remember(friendsState.searchResults, friendUids, showGlobalSearch) {
        if (!showGlobalSearch) emptyList() else friendsState.searchResults.filter { it.uid !in friendUids }
    }

    val entries = remember(friendsState.friends, friendsState.chats, filterQuery) {
        val q = filterQuery.trim().lowercase()
        val combined = buildList {
            friendsState.chats.filter { it.kind == "group" }.forEach { chat ->
                add(UnifiedSocialEntry.GroupChatEntry(chat, onGetChatDraft(chat.id)))
            }
            friendsState.friends.forEach { friend ->
                val dm = dmByFriendUid[friend.uid]
                add(UnifiedSocialEntry.FriendEntry(friend, dm, dm?.let { onGetChatDraft(it.id) }.orEmpty()))
            }
            friendsState.chats
                .filter { it.kind == "dm" && (it.otherUid == null || it.otherUid !in friendUids) }
                .forEach { dm ->
                    add(UnifiedSocialEntry.ExtraDmEntry(dm, onGetChatDraft(dm.id)))
                }
        }
        val filtered = if (q.isEmpty()) {
            combined
        } else {
            combined.filter { entry ->
                when (entry) {
                    is UnifiedSocialEntry.GroupChatEntry -> entry.chat.title.lowercase().contains(q)
                    is UnifiedSocialEntry.FriendEntry ->
                        entry.friend.displayName.lowercase().contains(q) ||
                            (entry.friend.handle?.lowercase()?.contains(q) == true) ||
                            (entry.friend.nowPlaying?.title?.lowercase()?.contains(q) == true)
                    is UnifiedSocialEntry.ExtraDmEntry -> entry.chat.title.lowercase().contains(q)
                }
            }
        }
        filtered.sortedWith(
            compareByDescending<UnifiedSocialEntry> { it.sortUnread > 0 }
                .thenByDescending { it.sortUnread }
                .thenByDescending { it.sortOnline }
                .thenByDescending { it.sortTsMs }
                .thenBy { it.sortName.lowercase() },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 14.dp),
    ) {

        if (friendsState.incoming.isNotEmpty()) {
            item(key = "incoming_header") {
                Text(
                    text = strings.friendsRequestsIncomingTitle,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.primary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            items(friendsState.incoming, key = { "req_${it.uid}" }, contentType = { "incomingRequest" }) { req ->
                IncomingRequestCompactRow(
                    item = req,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    onAccept = { onAcceptRequest(req.uid) },
                    onDecline = { onDeclineRequest(req.uid) },
                )
            }
        }

        if (friendsState.isLoading && entries.isEmpty()) {
            item(key = "loading") {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = colorScheme.primary, modifier = Modifier.size(26.dp))
                }
            }
        } else if (entries.isEmpty() && !showGlobalSearch) {
            item(key = "empty") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(onClick = onOpenAddFriend),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PersonAdd,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = strings.friendsEmptyHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(entries, key = { it.key }, contentType = { "chatListEntry" }) { entry ->
                when (entry) {
                    is UnifiedSocialEntry.GroupChatEntry -> {
                        val chat = entry.chat
                        val subtitle = when {
                            entry.draft.isNotBlank() -> "${strings.chatDraftPrefix}${entry.draft}"
                            chat.activeRoomCode != null -> strings.groupRoomActiveBanner(chat.activeRoomCode)
                            chat.lastMessage != null -> {
                                val lm = chat.lastMessage
                                val preview = lm.text.ifBlank { lm.attachment?.title.orEmpty() }
                                if (lm.senderName.isNotBlank()) "${lm.senderName}: $preview" else preview
                            }
                            else -> strings.chatMembersCountLabel(chat.membersCount)
                        }
                        val accentSub = entry.draft.isNotBlank() || chat.activeRoomCode != null
                        UnifiedSocialRow(
                            title = chat.title,
                            subtitle = subtitle,
                            avatarUrl = chat.avatarUrl,
                            isOnline = chat.isOnline,
                            unreadCount = chat.unreadCount,
                            accentSubtitle = accentSub,
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            onRowClick = { onOpenChat(chat.id) },
                            onAvatarClick = { onOpenGroupSettings(chat.id) },
                            trailingAction = {
                                if (chat.activeRoomCode != null) {
                                    GlassIconCircle(
                                        icon = Icons.Rounded.Groups,
                                        contentDescription = strings.groupJoinActiveRoomAction,
                                        cardBg = colorScheme.primary.copy(alpha = 0.16f),
                                        cardBorder = colorScheme.primary.copy(alpha = 0.40f),
                                        tint = colorScheme.primary,
                                        sizeDp = 32,
                                        iconSizeDp = 17,
                                        onClick = { onOpenChat(chat.id) },
                                    )
                                }
                            },
                        )
                    }

                    is UnifiedSocialEntry.FriendEntry -> {
                        val friend = entry.friend
                        val np = friend.nowPlaying
                        val lastMsg = entry.dmChat?.lastMessage
                        val subtitle = when {
                            entry.draft.isNotBlank() -> "${strings.chatDraftPrefix}${entry.draft}"
                            np != null -> if (np.artists.isNotBlank()) "${np.artists} — ${np.title}" else np.title
                            lastMsg != null -> lastMsg.text.ifBlank { lastMsg.attachment?.title.orEmpty() }
                            friend.handle != null -> "@${friend.handle}"
                            friend.isOnline -> strings.friendsOnlineLabel
                            else -> strings.friendsOfflineLabel
                        }
                        val accentSub = entry.draft.isNotBlank() || (np != null && !np.paused)
                        UnifiedSocialRow(
                            title = friend.displayName,
                            subtitle = subtitle,
                            avatarUrl = friend.avatarUrl,
                            isOnline = friend.isOnline,
                            unreadCount = entry.dmChat?.unreadCount ?: 0,
                            accentSubtitle = accentSub,
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            onRowClick = { onOpenOrCreateDm(friend) },
                            onAvatarClick = { onOpenFriendProfile(friend) },
                            trailingAction = {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (np != null) {
                                        GlassIconCircle(
                                            icon = Icons.Rounded.PlayArrow,
                                            contentDescription = strings.recapPlayCta,
                                            cardBg = colorScheme.primary.copy(alpha = 0.16f),
                                            cardBorder = colorScheme.primary.copy(alpha = 0.40f),
                                            tint = colorScheme.primary,
                                            sizeDp = 32,
                                            iconSizeDp = 17,
                                            onClick = { onPlayFriendNowPlaying(np) },
                                        )
                                    }
                                    GlassIconCircle(
                                        icon = Icons.Rounded.Person,
                                        contentDescription = friend.displayName,
                                        cardBg = cardBg,
                                        cardBorder = cardBorder,
                                        tint = colorScheme.onSurfaceVariant,
                                        sizeDp = 32,
                                        iconSizeDp = 16,
                                        onClick = { onOpenFriendProfile(friend) },
                                    )
                                }
                            },
                        )
                    }

                    is UnifiedSocialEntry.ExtraDmEntry -> {
                        val chat = entry.chat
                        val subtitle = when {
                            entry.draft.isNotBlank() -> "${strings.chatDraftPrefix}${entry.draft}"
                            chat.lastMessage != null -> chat.lastMessage.text.ifBlank { chat.lastMessage.attachment?.title.orEmpty() }
                            chat.isOnline -> strings.friendsOnlineLabel
                            else -> strings.friendsOfflineLabel
                        }
                        UnifiedSocialRow(
                            title = chat.title,
                            subtitle = subtitle,
                            avatarUrl = chat.avatarUrl,
                            isOnline = chat.isOnline,
                            unreadCount = chat.unreadCount,
                            accentSubtitle = entry.draft.isNotBlank(),
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            onRowClick = { onOpenChat(chat.id) },
                            onAvatarClick = { onOpenChat(chat.id) },
                        )
                    }
                }
            }
        }

        if (showGlobalSearch && (friendsState.isSearching || globalSearchHits.isNotEmpty())) {
            item(key = "global_search_header") {
                Text(
                    text = strings.socialGlobalSearchTitle,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.primary,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            if (friendsState.isSearching && globalSearchHits.isEmpty()) {
                item(key = "global_searching") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = colorScheme.primary)
                    }
                }
            }
            items(globalSearchHits, key = { "gsr_${it.uid}" }, contentType = { "globalSearchHit" }) { item ->
                FriendSearchCompactRow(
                    item = item,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    onAdd = { onSendFriendRequest(item.uid) },
                )
            }
        }
    }
}

@Composable
private fun UnifiedSocialRow(
    title: String,
    subtitle: String,
    avatarUrl: String?,
    isOnline: Boolean,
    unreadCount: Int,
    accentSubtitle: Boolean,
    cardBg: Color,
    cardBorder: Color,
    onRowClick: () -> Unit,
    onAvatarClick: () -> Unit,
    trailingAction: (@Composable () -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cardBg,
        border = BorderStroke(
            width = 1.dp,
            color = if (unreadCount > 0 || isOnline) colorScheme.primary.copy(alpha = 0.34f) else cardBorder,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onRowClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FriendInitialsAvatar(
                displayName = title,
                avatarUrl = avatarUrl,
                isOnline = isOnline,
                sizeDp = 42,
                onClick = onAvatarClick,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (accentSubtitle) colorScheme.primary else colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (unreadCount > 0) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.primary,
                ) {
                    Text(
                        text = unreadCount.coerceAtMost(99).toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
            trailingAction?.invoke()
        }
    }
}

@Composable
private fun IncomingRequestCompactRow(
    item: FriendRequestItemDto,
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
        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FriendInitialsAvatar(
                displayName = item.displayName,
                avatarUrl = item.avatarUrl,
                isOnline = false,
                sizeDp = 36,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                item.handle?.let {
                    Text(
                        text = "@$it",
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            GlassIconCircle(
                icon = Icons.Rounded.Check,
                contentDescription = strings.friendsAcceptAction,
                cardBg = colorScheme.primary.copy(alpha = 0.20f),
                cardBorder = colorScheme.primary.copy(alpha = 0.45f),
                tint = colorScheme.primary,
                sizeDp = 32,
                iconSizeDp = 17,
                onClick = onAccept,
            )
            GlassIconCircle(
                icon = Icons.Rounded.Close,
                contentDescription = strings.cancel,
                cardBg = cardBg,
                cardBorder = cardBorder,
                tint = colorScheme.onSurfaceVariant,
                sizeDp = 32,
                iconSizeDp = 17,
                onClick = onDecline,
            )
        }
    }
}

private val TELEGRAM_CHAT_REACTIONS = listOf(
    "❤️", "🔥", "😂", "😮", "😢", "👍", "👎", "🎉", "🤯", "🎧", "⚡", "🙏",
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun InPlaceChatScreen(
    chatId: Long,
    myUid: Long,
    friendsState: FriendsUiState,
    roomState: ListeningRoomState,
    currentTrack: Track?,
    queueTracks: List<Track>,
    userCrates: List<Crate>,
    cardBg: Color,
    cardBorder: Color,
    onBack: () -> Unit,
    onLoadChat: () -> Unit,
    onGetChatDraft: (Long) -> String,
    onSaveChatDraft: (Long, String) -> Unit,
    onSendMessage: suspend (text: String, attachment: ChatAttachmentDto?, replyToMessageId: Long?) -> Result<ChatMessageDto>,
    onUploadChatImage: suspend (ByteArray) -> Result<ChatImageUploadResponseDto>,
    onForwardToTarget: suspend (targetChatId: Long?, targetFriendUid: Long?, msg: ChatMessageDto) -> Result<Any>,
    onNotice: (String?) -> Unit,
    onDeleteMessage: suspend (messageId: Long) -> Result<Unit>,
    onToggleReaction: suspend (messageId: Long, emoji: String) -> Result<List<ChatReactionDto>>,
    onPlayTrack: (Track) -> Unit,
    onEnqueueTrack: (Track) -> Unit,
    onOpenCrate: (Crate) -> Unit,
    onJoinRoom: (String) -> Unit,
    onStartGroupRoom: () -> Unit,
    onInviteFriendToRoom: (Long) -> Unit,
    onOpenFriendProfile: (uid: Long, name: String, handle: String?) -> Unit,
    onOpenGroupSettings: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val page: ChatMessagesPageDto? = friendsState.activeChatPage?.takeIf { it.chat.id == chatId }
    val summary = page?.chat ?: friendsState.chats.firstOrNull { it.id == chatId }
    val isGroup = summary?.kind == "group"
    val otherUid = summary?.otherUid
    val liveFriend = if (otherUid != null) friendsState.friends.firstOrNull { it.uid == otherUid } else null
    val isOnline = liveFriend?.isOnline ?: summary?.isOnline ?: false

    LaunchedEffect(chatId) {
        if (page == null) {
            onLoadChat()
        }
    }

    var draft by remember(chatId) { mutableStateOf(onGetChatDraft(chatId)) }
    var isSending by remember { mutableStateOf(false) }
    var isUploadingImage by remember { mutableStateOf(false) }
    var showAttachBar by remember { mutableStateOf(false) }
    var replyTarget by remember(chatId) { mutableStateOf<ChatMessageDto?>(null) }
    var contextMenuMsg by remember(chatId) { mutableStateOf<ChatMessageDto?>(null) }
    var forwardTargetMsg by remember(chatId) { mutableStateOf<ChatMessageDto?>(null) }
    var fullscreenImageUrl by remember(chatId) { mutableStateOf<String?>(null) }
    var highlightedMsgId by remember(chatId) { mutableStateOf<Long?>(null) }
    val listState = rememberLazyListState()

    val density = LocalDensity.current
    val bottomThresholdPx = with(density) { 48.dp.roundToPx() }
    val msgs = page?.messages.orEmpty()
    val uniqueMsgs = remember(msgs) { msgs.distinctBy { it.id } }
    val isAtBottom by remember(bottomThresholdPx) {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset <= bottomThresholdPx
        }
    }
    var wasAtBottomBeforeUpdate by remember(chatId) { mutableStateOf(true) }
    var lastTopMsgId by remember(chatId) { mutableLongStateOf(0L) }
    var unreadWhileScrolled by remember(chatId) { mutableIntStateOf(0) }

    fun scrollToBottomNow() {
        unreadWhileScrolled = 0
        scope.launch { listState.animateScrollToItem(0) }
    }

    LaunchedEffect(msgs.firstOrNull()?.id) {
        val newest = msgs.firstOrNull() ?: return@LaunchedEffect
        if (lastTopMsgId == 0L) {
            lastTopMsgId = newest.id
        } else if (newest.id > lastTopMsgId) {
            if (newest.senderUid == myUid || wasAtBottomBeforeUpdate || listState.firstVisibleItemIndex <= 1) {
                unreadWhileScrolled = 0
                listState.animateScrollToItem(0)
            } else {
                unreadWhileScrolled++
            }
            lastTopMsgId = newest.id
        }
    }
    LaunchedEffect(isAtBottom) {
        wasAtBottomBeforeUpdate = isAtBottom
        if (isAtBottom) unreadWhileScrolled = 0
    }
    LaunchedEffect(highlightedMsgId) {
        if (highlightedMsgId != null) {
            delay(1_150L)
            highlightedMsgId = null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Compact Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GlassIconCircle(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = strings.back,
                cardBg = cardBg,
                cardBorder = cardBorder,
                tint = colorScheme.onSurface,
                onClick = onBack,
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        if (isGroup) {
                            onOpenGroupSettings()
                        } else if (otherUid != null) {
                            onOpenFriendProfile(otherUid, summary?.title.orEmpty(), liveFriend?.handle)
                        }
                    }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FriendInitialsAvatar(
                        displayName = summary?.title ?: "?",
                        avatarUrl = summary?.avatarUrl ?: liveFriend?.avatarUrl,
                        isOnline = isOnline,
                        sizeDp = 36,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = summary?.title.orEmpty(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val sub = when {
                            isGroup && summary?.activeRoomCode != null -> strings.groupRoomActiveBanner(summary.activeRoomCode)
                            isGroup -> strings.chatMembersCountLabel(summary?.membersCount ?: 0)
                            isOnline -> liveFriend?.nowPlaying?.title ?: strings.friendsOnlineLabel
                            else -> strings.friendsOfflineLabel
                        }
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isOnline || summary?.activeRoomCode != null) colorScheme.primary else colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (isGroup) {
                GlassIconCircle(
                    icon = Icons.Rounded.Groups,
                    contentDescription = if (summary?.activeRoomCode != null) strings.groupJoinActiveRoomAction else strings.groupStartRoomAction,
                    cardBg = if (summary?.activeRoomCode != null) colorScheme.primary.copy(alpha = 0.20f) else cardBg,
                    cardBorder = if (summary?.activeRoomCode != null) colorScheme.primary.copy(alpha = 0.45f) else cardBorder,
                    tint = colorScheme.primary,
                    onClick = {
                        val activeCode = summary?.activeRoomCode
                        if (!activeCode.isNullOrBlank()) {
                            onJoinRoom(activeCode)
                        } else {
                            onStartGroupRoom()
                        }
                    },
                )
                GlassIconCircle(
                    icon = Icons.Rounded.MoreVert,
                    contentDescription = strings.groupSettingsTitle,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    tint = colorScheme.onSurface,
                    onClick = onOpenGroupSettings,
                )
            } else if (otherUid != null) {
                GlassIconCircle(
                    icon = Icons.Rounded.Groups,
                    contentDescription = strings.friendsInviteRoomCta,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    tint = colorScheme.primary,
                    onClick = { onInviteFriendToRoom(otherUid) },
                )
            }
        }

        val opaqueBase = if (deckColors.isDark) Color(0xFF1A1F2B) else Color(0xFFFFFFFF)
        val opaqueBorder = colorScheme.outlineVariant.copy(alpha = if (deckColors.isDark) 0.34f else 0.48f)
        // Active Group Room Banner
        val activeRoomCode = if (isGroup) summary?.activeRoomCode else null
        if (!activeRoomCode.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = androidx.compose.ui.graphics.lerp(opaqueBase, colorScheme.primary, if (deckColors.isDark) 0.22f else 0.14f),
                border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.42f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onJoinRoom(activeRoomCode) },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = strings.groupRoomActiveBanner(activeRoomCode),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.primary,
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = strings.groupJoinActiveRoomAction,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Messages list
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            if (friendsState.isLoadingChat && msgs.isEmpty()) {
                CircularProgressIndicator(
                    color = colorScheme.primary,
                    modifier = Modifier.align(Alignment.Center).size(26.dp),
                )
            } else {
                val membersByUid = remember(page?.members) {
                    page?.members?.associateBy { it.uid }.orEmpty()
                }
                LazyColumn(
                    state = listState,
                    reverseLayout = true,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(
                        items = uniqueMsgs,
                        key = { _, m -> m.id },
                        contentType = { _, m -> m.attachment?.type ?: "text" },
                    ) { idx, msg ->
                        val older = uniqueMsgs.getOrNull(idx + 1)
                        val newer = uniqueMsgs.getOrNull(idx - 1)
                        val msgDay = chatDayKey(msg.createdAtMs)
                        val olderDay = older?.let { chatDayKey(it.createdAtMs) } ?: -1L
                        val showDateDivider = older == null || (msgDay >= 0L && msgDay != olderDay)
                        val isGroupedWithOlder = !showDateDivider &&
                            older.senderUid == msg.senderUid &&
                            abs(msg.createdAtMs - older.createdAtMs) <= 180_000L
                        val isGroupedWithNewer = newer != null &&
                            chatDayKey(newer.createdAtMs) == msgDay &&
                            newer.senderUid == msg.senderUid &&
                            abs(newer.createdAtMs - msg.createdAtMs) <= 180_000L

                        val isMine = msg.senderUid == myUid
                        val canDelete = isMine || (isGroup && (summary?.myRole == "owner" || summary?.myRole == "admin"))
                        val memberAvatar = if (!isMine && isGroup && !isGroupedWithNewer) {
                            msg.senderAvatarUrl ?: membersByUid[msg.senderUid]?.avatarUrl
                        } else {
                            null
                        }

                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (showDateDivider) {
                                val dayLabel = formatChatDayLabel(
                                    msg.createdAtMs,
                                    strings.chatTodayLabel,
                                    strings.chatYesterdayLabel,
                                )
                                if (dayLabel.isNotBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = opaqueBase,
                                            border = BorderStroke(0.8.dp, opaqueBorder),
                                        ) {
                                            Text(
                                                text = dayLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            InPlaceChatMessageBubble(
                                msg = msg,
                                isMine = isMine,
                                isGroup = isGroup,
                                isFirstInGroup = !isGroupedWithOlder,
                                isLastInGroup = !isGroupedWithNewer,
                                senderAvatarUrl = memberAvatar,
                                isHighlighted = highlightedMsgId == msg.id,
                                cardBg = cardBg,
                                cardBorder = cardBorder,
                                onSwipeReply = {
                                    replyTarget = msg
                                },
                                onDoubleTapHeart = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    scope.launch { onToggleReaction(msg.id, "❤️") }
                                },
                                onLongPress = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    contextMenuMsg = msg
                                },
                                onTapReplyQuote = { repId ->
                                    val targetIdx = uniqueMsgs.indexOfFirst { it.id == repId }
                                    if (targetIdx >= 0) {
                                        highlightedMsgId = repId
                                        scope.launch { listState.animateScrollToItem(targetIdx) }
                                    }
                                },
                                onToggleReaction = { emoji ->
                                    scope.launch { onToggleReaction(msg.id, emoji) }
                                },
                                onOpenImage = { url -> fullscreenImageUrl = url },
                                onPlayTrack = onPlayTrack,
                                onEnqueueTrack = onEnqueueTrack,
                                onOpenCrate = onOpenCrate,
                                onJoinRoom = onJoinRoom,
                                onOpenSenderProfile = {
                                    onOpenFriendProfile(msg.senderUid, msg.senderName, null)
                                },
                            )
                        }
                    }
                }
            }

            // Scroll-to-bottom FAB with unread counter & new-message indicator glow
            androidx.compose.animation.AnimatedVisibility(
                visible = !isAtBottom && msgs.isNotEmpty(),
                enter = fadeIn() + scaleIn(initialScale = 0.85f),
                exit = fadeOut() + scaleOut(targetScale = 0.85f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 4.dp, bottom = 8.dp),
            ) {
                val hasUnreadIndicator = unreadWhileScrolled > 0
                Box {
                    GlassIconCircle(
                        icon = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = strings.chatScrollDownDesc,
                        cardBg = if (hasUnreadIndicator) colorScheme.primary.copy(alpha = 0.24f) else modalGlassContainerColor(deckColors.isDark, true),
                        cardBorder = if (hasUnreadIndicator) colorScheme.primary.copy(alpha = 0.72f) else cardBorder,
                        tint = if (hasUnreadIndicator) colorScheme.primary else colorScheme.onSurface,
                        sizeDp = 38,
                        iconSizeDp = 22,
                        onClick = { scrollToBottomNow() },
                    )
                    if (hasUnreadIndicator) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.primary,
                            modifier = Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-4).dp),
                        ) {
                            Text(
                                text = unreadWhileScrolled.coerceAtMost(99).toString(),
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
            }
        }

        // Music Attach Shelf
        AnimatedVisibility(visible = showAttachBar) {
            val attachQueueTracks = remember(queueTracks, currentTrack?.id) {
                buildMessengerAttachQueueTracks(queueTracks, currentTrack?.id, limit = 8)
            }
            val attachCrates = remember(userCrates) {
                buildMessengerAttachCrates(userCrates, limit = 10)
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = opaqueBase,
                border = BorderStroke(1.dp, opaqueBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        currentTrack?.let { tr ->
                            item(key = "cur_${tr.id}") {
                                AttachChip(
                                    icon = Icons.Rounded.MusicNote,
                                    label = "${strings.attachCurrentTrackLabel}: ${tr.title}",
                                    accent = true,
                                    onClick = {
                                        showAttachBar = false
                                        val txt = draft.trim()
                                        draft = ""
                                        onSaveChatDraft(chatId, "")
                                        scope.launch {
                                            onSendMessage(txt, tr.toChatAttachment(), replyTarget?.id).onSuccess {
                                                scrollToBottomNow()
                                            }
                                            replyTarget = null
                                        }
                                    },
                                )
                            }
                        }
                        itemsIndexed(attachQueueTracks, key = { idx, tr -> "q_${idx}_${tr.id}" }, contentType = { _, _ -> "attachTrack" }) { _, tr ->
                            AttachChip(
                                icon = Icons.Rounded.MusicNote,
                                label = tr.title,
                                accent = false,
                                onClick = {
                                    showAttachBar = false
                                    val txt = draft.trim()
                                    draft = ""
                                    onSaveChatDraft(chatId, "")
                                    scope.launch {
                                        onSendMessage(txt, tr.toChatAttachment(), replyTarget?.id).onSuccess {
                                            scrollToBottomNow()
                                        }
                                        replyTarget = null
                                    }
                                },
                            )
                        }
                        itemsIndexed(
                            attachCrates,
                            key = { idx, crate -> "cr_${idx}_${crate.id}" },
                        ) { _, crate ->
                            AttachChip(
                                icon = if (crate.type == CrateType.ALBUM) Icons.Rounded.Album else Icons.Rounded.LibraryMusic,
                                label = crate.title,
                                accent = false,
                                onClick = {
                                    val att = crate.toChatAttachment() ?: return@AttachChip
                                    showAttachBar = false
                                    val txt = draft.trim()
                                    draft = ""
                                    onSaveChatDraft(chatId, "")
                                    scope.launch {
                                        onSendMessage(txt, att, replyTarget?.id).onSuccess {
                                            scrollToBottomNow()
                                        }
                                        replyTarget = null
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        // Reply Banner above Composer
        replyTarget?.let { rep ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = androidx.compose.ui.graphics.lerp(opaqueBase, colorScheme.primary, if (deckColors.isDark) 0.18f else 0.12f),
                border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Reply,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = rep.senderName,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.primary,
                        )
                        Text(
                            text = rep.text.ifBlank { rep.attachment?.title.orEmpty() },
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = strings.close,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .clickable { replyTarget = null },
                    )
                }
            }
        }

        // Compact Glass Composer
        Spacer(Modifier.height(6.dp))
        Surface(
            shape = CircleShape,
            color = opaqueBase,
            border = BorderStroke(1.dp, opaqueBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                GlassIconCircle(
                    icon = Icons.Rounded.MusicNote,
                    contentDescription = strings.attachCurrentTrackLabel,
                    cardBg = if (showAttachBar) colorScheme.primary.copy(alpha = 0.22f) else Color.Transparent,
                    cardBorder = Color.Transparent,
                    tint = if (showAttachBar) colorScheme.primary else colorScheme.onSurfaceVariant,
                    sizeDp = 32,
                    iconSizeDp = 18,
                    onClick = { showAttachBar = !showAttachBar },
                )
                if (isUploadingImage) {
                    Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = colorScheme.primary,
                        )
                    }
                } else {
                    GlassIconCircle(
                        icon = Icons.Rounded.Image,
                        contentDescription = strings.chatSendPhotoDesc,
                        cardBg = Color.Transparent,
                        cardBorder = Color.Transparent,
                        tint = colorScheme.onSurfaceVariant,
                        sizeDp = 32,
                        iconSizeDp = 18,
                        onClick = {
                            uiActions.pickChatImage { pickResult ->
                                val bytes = pickResult?.getOrNull() ?: return@pickChatImage
                                scope.launch {
                                    isUploadingImage = true
                                    onUploadChatImage(bytes).onSuccess { uploaded ->
                                        val txt = draft.trim()
                                        val repId = replyTarget?.id
                                        draft = ""
                                        replyTarget = null
                                        onSaveChatDraft(chatId, "")
                                        val att = ChatAttachmentDto(
                                            type = "image",
                                            id = uploaded.imageId,
                                            title = strings.chatPhotoLabel,
                                            imageUrl = uploaded.imageUrl,
                                        )
                                        onSendMessage(txt, att, repId).onSuccess {
                                            scrollToBottomNow()
                                        }.onFailure {
                                            onNotice(it.localizedMessage)
                                        }
                                    }.onFailure { err ->
                                        onNotice(err.localizedMessage)
                                    }
                                    isUploadingImage = false
                                }
                            }
                        },
                    )
                }
                Box(modifier = Modifier.weight(1f).padding(horizontal = 2.dp)) {
                    if (draft.isEmpty()) {
                        Text(
                            text = strings.chatMessageHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        )
                    }
                    BasicTextField(
                        value = draft,
                        onValueChange = {
                            val clipped = it.take(1500)
                            draft = clipped
                            onSaveChatDraft(chatId, clipped)
                        },
                        maxLines = 4,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = colorScheme.onSurface),
                        cursorBrush = SolidColor(colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .trackTextInputFocus()
                            .onPreviewKeyEvent { ev ->
                                if (uiActions.isDesktop &&
                                    ev.type == KeyEventType.KeyDown &&
                                    (ev.key == Key.Enter || ev.key == Key.NumPadEnter) &&
                                    !ev.isShiftPressed
                                ) {
                                    if (!isSending && draft.isNotBlank()) {
                                        val txt = draft.trim()
                                        val repId = replyTarget?.id
                                        draft = ""
                                        replyTarget = null
                                        onSaveChatDraft(chatId, "")
                                        isSending = true
                                        scope.launch {
                                            onSendMessage(txt, null, repId).onSuccess {
                                                scrollToBottomNow()
                                            }.onFailure {
                                                draft = txt
                                                onSaveChatDraft(chatId, txt)
                                            }
                                            isSending = false
                                        }
                                    }
                                    true
                                } else {
                                    false
                                }
                            },
                    )
                }
                val canSend = !isSending && draft.isNotBlank()
                GlassIconCircle(
                    icon = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = strings.sendToChatAction,
                    cardBg = if (canSend) colorScheme.primary else Color.Transparent,
                    cardBorder = Color.Transparent,
                    tint = if (canSend) colorScheme.onPrimary else colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    sizeDp = 34,
                    iconSizeDp = 18,
                    onClick = {
                        if (!canSend) return@GlassIconCircle
                        val txt = draft.trim()
                        val repId = replyTarget?.id
                        draft = ""
                        replyTarget = null
                        onSaveChatDraft(chatId, "")
                        isSending = true
                        scope.launch {
                            onSendMessage(txt, null, repId).onSuccess {
                                scrollToBottomNow()
                            }.onFailure {
                                draft = txt
                                onSaveChatDraft(chatId, txt)
                            }
                            isSending = false
                        }
                    },
                )
            }
        }
    }

    // Long-press Telegram Liquid Glass Context Menu Overlay
    contextMenuMsg?.let { menuMsg ->
        val canDeleteMenu = menuMsg.senderUid == myUid || (isGroup && summary?.myRole in setOf("owner", "admin"))
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.44f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { contextMenuMsg = null },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.88f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = modalGlassContainerColor(deckColors.isDark, true),
                    border = BorderStroke(1.dp, cardBorder),
                ) {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TELEGRAM_CHAT_REACTIONS.forEach { emoji ->
                            val already = menuMsg.reactions.any { it.emoji == emoji && it.reactedByMe }
                            Surface(
                                shape = CircleShape,
                                color = if (already) colorScheme.primary.copy(alpha = 0.24f) else Color.Transparent,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        contextMenuMsg = null
                                        scope.launch { onToggleReaction(menuMsg.id, emoji) }
                                    },
                            ) {
                                Text(
                                    text = emoji,
                                    fontSize = 21.sp,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = modalGlassContainerColor(deckColors.isDark, true),
                    border = BorderStroke(1.dp, cardBorder),
                    modifier = Modifier.fillMaxWidth(0.84f),
                ) {
                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                        ChatContextMenuRow(
                            icon = Icons.Rounded.Reply,
                            label = strings.chatReplyAction,
                            tint = colorScheme.onSurface,
                            onClick = {
                                contextMenuMsg = null
                                replyTarget = menuMsg
                            },
                        )
                        if (menuMsg.text.isNotBlank()) {
                            ChatContextMenuRow(
                                icon = Icons.Rounded.ContentCopy,
                                label = strings.chatCopyAction,
                                tint = colorScheme.onSurface,
                                onClick = {
                                    contextMenuMsg = null
                                    uiActions.copyToClipboard("Platter Chat", menuMsg.text)
                                    onNotice(strings.chatCopiedMsg)
                                },
                            )
                        }
                        ChatContextMenuRow(
                            icon = Icons.Rounded.Share,
                            label = strings.chatForwardAction,
                            tint = colorScheme.onSurface,
                            onClick = {
                                contextMenuMsg = null
                                forwardTargetMsg = menuMsg
                            },
                        )
                        if (canDeleteMenu) {
                            HorizontalDivider(color = cardBorder.copy(alpha = 0.5f))
                            ChatContextMenuRow(
                                icon = Icons.Rounded.DeleteOutline,
                                label = strings.chatDeleteMessageAction,
                                tint = colorScheme.error,
                                onClick = {
                                    contextMenuMsg = null
                                    scope.launch { onDeleteMessage(menuMsg.id) }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    forwardTargetMsg?.let { fwdMsg ->
        val existingChatOtherUids = remember(friendsState.chats) {
            friendsState.chats.mapNotNull { it.otherUid }.toSet()
        }
        val forwardChats = remember(friendsState.chats, chatId) {
            friendsState.chats.filter { it.id != chatId }.distinctBy { it.id }
        }
        val extraFriends = remember(friendsState.friends, existingChatOtherUids) {
            friendsState.friends.filterNot { it.uid in existingChatOtherUids }.distinctBy { it.uid }
        }
        AlertDialog(
            onDismissRequest = { forwardTargetMsg = null },
            title = { Text(strings.chatForwardToTitle) },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(forwardChats, key = { "fc_${it.id}" }, contentType = { "forwardChat" }) { ch ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = cardBg,
                            border = BorderStroke(1.dp, cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    forwardTargetMsg = null
                                    scope.launch {
                                        onForwardToTarget(ch.id, null, fwdMsg).onSuccess {
                                            onNotice(strings.chatForwardedMsg)
                                        }.onFailure { err ->
                                            onNotice(err.localizedMessage)
                                        }
                                    }
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                FriendInitialsAvatar(
                                    displayName = ch.title,
                                    avatarUrl = ch.avatarUrl,
                                    isOnline = ch.isOnline,
                                    sizeDp = 34,
                                )
                                Text(ch.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    items(extraFriends, key = { "ff_${it.uid}" }, contentType = { "forwardFriend" }) { fr ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = cardBg,
                            border = BorderStroke(1.dp, cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    forwardTargetMsg = null
                                    scope.launch {
                                        onForwardToTarget(null, fr.uid, fwdMsg).onSuccess {
                                            onNotice(strings.chatForwardedMsg)
                                        }.onFailure { err ->
                                            onNotice(err.localizedMessage)
                                        }
                                    }
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                FriendInitialsAvatar(
                                    displayName = fr.displayName,
                                    avatarUrl = fr.avatarUrl,
                                    isOnline = fr.isOnline,
                                    sizeDp = 34,
                                )
                                Text(fr.displayName, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { forwardTargetMsg = null }) { Text(strings.cancel) }
            },
        )
    }

    fullscreenImageUrl?.let { imgUrl ->
        var imgScale by remember(imgUrl) { mutableFloatStateOf(1f) }
        var imgOffset by remember(imgUrl) { mutableStateOf(Offset.Zero) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .pointerInput(imgUrl) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (imgScale * zoom).coerceIn(1f, 3.8f)
                        imgScale = nextScale
                        imgOffset = if (nextScale > 1.02f) imgOffset + pan else Offset.Zero
                    }
                }
                .clickable {
                    if (imgScale <= 1.05f) fullscreenImageUrl = null else {
                        imgScale = 1f
                        imgOffset = Offset.Zero
                    }
                },
        ) {
            val viewerCtx = LocalPlatformContext.current
            val viewerReq = remember(imgUrl, viewerCtx) {
                ImageRequest.Builder(viewerCtx).data(imgUrl).size(1280).build()
            }
            AsyncImage(
                model = viewerReq,
                contentDescription = strings.chatPhotoLabel,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = imgScale
                        scaleY = imgScale
                        translationX = imgOffset.x
                        translationY = imgOffset.y
                    },
            )
            GlassIconCircle(
                icon = Icons.Rounded.Close,
                contentDescription = strings.close,
                cardBg = Color.Black.copy(alpha = 0.55f),
                cardBorder = Color.White.copy(alpha = 0.28f),
                tint = Color.White,
                sizeDp = 40,
                iconSizeDp = 22,
                onClick = { fullscreenImageUrl = null },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(14.dp),
            )
        }
    }
    }
}

@Composable
private fun ChatContextMenuRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = tint,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun InPlaceChatMessageBubble(
    msg: ChatMessageDto,
    isMine: Boolean,
    isGroup: Boolean,
    isFirstInGroup: Boolean,
    isLastInGroup: Boolean,
    senderAvatarUrl: String?,
    isHighlighted: Boolean,
    cardBg: Color,
    cardBorder: Color,
    onSwipeReply: () -> Unit,
    onDoubleTapHeart: () -> Unit,
    onLongPress: () -> Unit,
    onTapReplyQuote: (Long) -> Unit,
    onToggleReaction: (String) -> Unit,
    onOpenImage: (String) -> Unit,
    onPlayTrack: (Track) -> Unit,
    onEnqueueTrack: (Track) -> Unit,
    onOpenCrate: (Crate) -> Unit,
    onJoinRoom: (String) -> Unit,
    onOpenSenderProfile: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val swipeOffsetX = remember(msg.id) { Animatable(0f) }
    val replyThresholdPx = with(density) { 46.dp.toPx() }
    val maxSwipePx = with(density) { 68.dp.toPx() }
    val opaqueBase = if (deckColors.isDark) Color(0xFF1A1F2B) else Color(0xFFFFFFFF)
    val opaqueBorder = colorScheme.outlineVariant.copy(alpha = if (deckColors.isDark) 0.34f else 0.48f)
    val bubbleBg = when {
        isHighlighted -> androidx.compose.ui.graphics.lerp(opaqueBase, colorScheme.primary, if (deckColors.isDark) 0.46f else 0.30f)
        isMine -> androidx.compose.ui.graphics.lerp(opaqueBase, colorScheme.primary, if (deckColors.isDark) 0.30f else 0.16f)
        else -> androidx.compose.ui.graphics.lerp(opaqueBase, colorScheme.primary, if (deckColors.isDark) 0.24f else 0.14f)
    }
    val bubbleBorder = when {
        isHighlighted -> colorScheme.primary
        isMine -> colorScheme.primary.copy(alpha = 0.48f)
        else -> colorScheme.primary.copy(alpha = 0.38f)
    }
    val bubbleShape = remember(isMine, isFirstInGroup, isLastInGroup) {
        RoundedCornerShape(
            topStart = if (!isMine && !isFirstInGroup) 6.dp else 16.dp,
            topEnd = if (isMine && !isFirstInGroup) 6.dp else 16.dp,
            bottomStart = if (!isMine && isLastInGroup) 4.dp else if (!isMine) 6.dp else 16.dp,
            bottomEnd = if (isMine && isLastInGroup) 4.dp else if (isMine) 6.dp else 16.dp,
        )
    }

    val swipeModifier = Modifier.pointerInput(msg.id) {
        var triggeredHaptic = false
        detectHorizontalDragGestures(
            onDragStart = { triggeredHaptic = false },
            onHorizontalDrag = { change, dragAmount ->
                if (dragAmount < 0f || swipeOffsetX.value < -1f) {
                    change.consume()
                    val next = (swipeOffsetX.value + dragAmount).coerceIn(-maxSwipePx, 0f)
                    scope.launch { swipeOffsetX.snapTo(next) }
                    if (!triggeredHaptic && abs(next) >= replyThresholdPx) {
                        triggeredHaptic = true
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
            },
            onDragEnd = {
                val fired = abs(swipeOffsetX.value) >= replyThresholdPx
                scope.launch { swipeOffsetX.animateTo(0f, spring(stiffness = 480f, dampingRatio = 0.82f)) }
                if (fired) onSwipeReply()
            },
            onDragCancel = {
                scope.launch { swipeOffsetX.animateTo(0f, spring(stiffness = 480f, dampingRatio = 0.82f)) }
            },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = if (isLastInGroup) 6.dp else 0.dp)
            .then(swipeModifier),
    ) {
        val showReplyIcon by remember(replyThresholdPx) {
            derivedStateOf { abs(swipeOffsetX.value) > replyThresholdPx * 0.05f }
        }
        if (showReplyIcon) {
            val swipeFraction = (abs(swipeOffsetX.value) / replyThresholdPx).coerceIn(0f, 1f)
            Surface(
                shape = CircleShape,
                color = colorScheme.primary.copy(alpha = 0.20f * swipeFraction),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 6.dp)
                    .size(30.dp)
                    .graphicsLayer {
                        alpha = swipeFraction
                        scaleX = 0.72f + 0.28f * swipeFraction
                        scaleY = scaleX
                    },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Reply,
                        contentDescription = strings.chatReplyAction,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(swipeOffsetX.value.roundToInt(), 0) },
            horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Bottom,
        ) {
            if (!isMine && isGroup) {
                if (isLastInGroup) {
                    FriendInitialsAvatar(
                        displayName = msg.senderName,
                        avatarUrl = senderAvatarUrl,
                        isOnline = false,
                        sizeDp = 28,
                        modifier = Modifier.padding(end = 6.dp),
                        onClick = onOpenSenderProfile,
                    )
                } else {
                    Spacer(Modifier.width(34.dp))
                }
            }

            Column(
                horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
            ) {
                if (isGroup && !isMine && isFirstInGroup) {
                    Text(
                        text = msg.senderName,
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onOpenSenderProfile)
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }

                Surface(
                    shape = bubbleShape,
                    color = bubbleBg,
                    border = BorderStroke(1.dp, bubbleBorder),
                    modifier = Modifier
                        .widthIn(max = 304.dp)
                        .clip(bubbleShape)
                        .combinedClickable(
                            onClick = {},
                            onDoubleClick = onDoubleTapHeart,
                            onLongClick = onLongPress,
                        ),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        msg.replyTo?.let { rep ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(androidx.compose.ui.graphics.lerp(bubbleBg, colorScheme.primary, if (deckColors.isDark) 0.18f else 0.12f))
                                    .combinedClickable(
                                        onClick = { onTapReplyQuote(rep.id) },
                                        onDoubleClick = onDoubleTapHeart,
                                        onLongClick = onLongPress,
                                    )
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(2.5.dp)
                                        .height(22.dp)
                                        .clip(CircleShape)
                                        .background(colorScheme.primary),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rep.senderName,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colorScheme.primary,
                                        maxLines = 1,
                                    )
                                    Text(
                                        text = rep.text.ifBlank { rep.attachmentTitle.orEmpty() },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        msg.attachment?.let { att ->
                            if (att.type == "image" && !att.imageUrl.isNullOrBlank()) {
                                val thumbCtx = LocalPlatformContext.current
                                val thumbReq = remember(att.imageUrl, thumbCtx) {
                                    ImageRequest.Builder(thumbCtx).data(att.imageUrl).size(512).build()
                                }
                                AsyncImage(
                                    model = thumbReq,
                                    contentDescription = att.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .widthIn(min = 140.dp, max = 248.dp)
                                        .heightIn(min = 120.dp, max = 240.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colorScheme.surfaceVariant)
                                        .combinedClickable(
                                            onClick = { onOpenImage(att.imageUrl) },
                                            onDoubleClick = onDoubleTapHeart,
                                            onLongClick = onLongPress,
                                        ),
                                )
                            } else {
                                val cov = formatYandexCoverUrl(att.coverUri, 150)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = androidx.compose.ui.graphics.lerp(
                                        bubbleBg,
                                        if (deckColors.isDark) Color(0xFF252B3A) else Color(0xFFF0F4FA),
                                        0.78f,
                                    ),
                                    border = BorderStroke(0.8.dp, opaqueBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .combinedClickable(
                                            onClick = {
                                                when (att.type) {
                                                    "track" -> onPlayTrack(att.toTrack())
                                                    "room_invite" -> att.roomCode?.let(onJoinRoom)
                                                    else -> onOpenCrate(att.toCrate())
                                                }
                                            },
                                            onDoubleClick = onDoubleTapHeart,
                                            onLongClick = onLongPress,
                                        ),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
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
                                                        "room_invite" -> Icons.Rounded.Groups
                                                        "album" -> Icons.Rounded.Album
                                                        "playlist" -> Icons.Rounded.LibraryMusic
                                                        else -> Icons.Rounded.MusicNote
                                                    },
                                                    contentDescription = null,
                                                    tint = colorScheme.primary,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = att.title,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (att.subtitle.isNotBlank()) {
                                                Text(
                                                    text = att.subtitle,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        if (att.type == "track") {
                                            val listened = msg.listened == true
                                            Icon(
                                                imageVector = if (listened) Icons.Rounded.Headphones else Icons.Rounded.HeadsetOff,
                                                contentDescription = if (listened) strings.chatListenedDesc else strings.chatNotListenedDesc,
                                                tint = if (listened) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.62f),
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Icon(
                                                imageVector = Icons.Rounded.AddToQueue,
                                                contentDescription = strings.addToQueueAction,
                                                tint = colorScheme.onSurfaceVariant,
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clip(CircleShape)
                                                    .clickable { onEnqueueTrack(att.toTrack()) },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (msg.text.isNotBlank()) {
                            Text(
                                text = msg.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colorScheme.onSurface,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            Text(
                                text = formatChatTimestamp(msg.createdAtMs),
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                            )
                        }
                    }
                }

                if (msg.reactions.isNotEmpty()) {
                    Spacer(Modifier.height(3.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        msg.reactions.forEach { r ->
                            Surface(
                                shape = CircleShape,
                                color = if (r.reactedByMe) {
                                    androidx.compose.ui.graphics.lerp(opaqueBase, colorScheme.primary, if (deckColors.isDark) 0.32f else 0.18f)
                                } else {
                                    if (deckColors.isDark) Color(0xFF202636) else Color(0xFFF3F6FB)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (r.reactedByMe) colorScheme.primary.copy(alpha = 0.56f) else opaqueBorder,
                                ),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onToggleReaction(r.emoji) },
                            ) {
                                Text(
                                    text = if (r.count > 1) "${r.emoji} ${r.count}" else r.emoji,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (r.reactedByMe) colorScheme.primary else colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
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
private fun InPlaceGroupSettingsScreen(
    chatId: Long,
    myUid: Long,
    friendsState: FriendsUiState,
    roomState: ListeningRoomState,
    cardBg: Color,
    cardBorder: Color,
    onBack: () -> Unit,
    onUploadChatAvatar: suspend (ByteArray) -> Result<ChatSummaryDto>,
    onUpdateGroupTitle: suspend (String) -> Result<ChatSummaryDto>,
    onAddMembers: suspend (List<Long>) -> Result<ChatSummaryDto>,
    onUpdateMemberRole: suspend (targetUid: Long, role: String) -> Result<Unit>,
    onKickMember: suspend (targetUid: Long) -> Result<Unit>,
    onBindGroupRoom: suspend (roomCode: String?) -> Result<ChatSummaryDto>,
    onCreateRoom: suspend (guestPermissions: RoomPermissions) -> Result<ListeningRoomState>,
    onJoinRoom: (String) -> Unit,
    onLeaveGroup: () -> Unit,
    onOpenMemberProfile: (uid: Long, displayName: String, handle: String?) -> Unit = { _, _, _ -> },
    onNotice: (String?) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    val scope = rememberCoroutineScope()

    val page = friendsState.activeChatPage?.takeIf { it.chat.id == chatId }
    val summary = page?.chat ?: friendsState.chats.firstOrNull { it.id == chatId }
    val members = page?.members.orEmpty()
    val myRole = summary?.myRole ?: members.firstOrNull { it.uid == myUid }?.role ?: "member"
    val isOwner = myRole == "owner"
    val isAdmin = isOwner || myRole == "admin"

    var titleDraft by remember(summary?.title) { mutableStateOf(summary?.title.orEmpty()) }
    var showAddMembers by remember { mutableStateOf(false) }

    val memberUids = remember(members) { members.map { it.uid }.toSet() }
    val addableFriends = remember(friendsState.friends, memberUids) {
        friendsState.friends.filter { it.uid !in memberUids }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        DrawerTopSubHeader(
            title = strings.groupSettingsTitle,
            cardBg = cardBg,
            cardBorder = cardBorder,
            onBack = onBack,
        )
        Spacer(Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            item(key = "header_avatar_title") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, cardBorder),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .then(
                                    if (isAdmin) {
                                        Modifier.clickable {
                                            uiActions.pickPlaylistCoverImage { res ->
                                                val bytes = res?.getOrNull() ?: return@pickPlaylistCoverImage
                                                scope.launch {
                                                    onUploadChatAvatar(bytes).onSuccess {
                                                        onNotice(strings.avatarUpdatedMsg)
                                                    }.onFailure { err ->
                                                        onNotice(err.localizedMessage)
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        Modifier
                                    },
                                ),
                        ) {
                            FriendInitialsAvatar(
                                displayName = summary?.title ?: "?",
                                avatarUrl = summary?.avatarUrl,
                                isOnline = false,
                                sizeDp = 64,
                            )
                            if (isAdmin) {
                                Surface(
                                    shape = CircleShape,
                                    color = colorScheme.primary,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(22.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.PhotoLibrary,
                                            contentDescription = strings.changeAvatarAction,
                                            tint = colorScheme.onPrimary,
                                            modifier = Modifier.size(13.dp),
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.06f),
                                border = BorderStroke(1.dp, cardBorder),
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                    BasicTextField(
                                        value = titleDraft,
                                        onValueChange = { if (isAdmin) titleDraft = it.take(60) },
                                        readOnly = !isAdmin,
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            color = colorScheme.onSurface,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        cursorBrush = SolidColor(colorScheme.primary),
                                        modifier = Modifier.fillMaxWidth().trackTextInputFocus(),
                                    )
                                }
                            }
                            if (isAdmin && titleDraft.trim().isNotEmpty() && titleDraft.trim() != summary?.title) {
                                GlassIconCircle(
                                    icon = Icons.Rounded.Check,
                                    contentDescription = strings.apply,
                                    cardBg = colorScheme.primary.copy(alpha = 0.20f),
                                    cardBorder = colorScheme.primary.copy(alpha = 0.45f),
                                    tint = colorScheme.primary,
                                    onClick = {
                                        scope.launch { onUpdateGroupTitle(titleDraft.trim()) }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            item(key = "group_room_card") {
                val activeCode = summary?.activeRoomCode
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, if (activeCode != null) colorScheme.primary.copy(alpha = 0.42f) else cardBorder),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (!activeCode.isNullOrBlank()) strings.groupRoomActiveBanner(activeCode) else strings.groupStartRoomAction,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (!activeCode.isNullOrBlank()) colorScheme.primary else colorScheme.onSurface,
                            )
                        }
                        if (!activeCode.isNullOrBlank()) {
                            GlassIconCircle(
                                icon = Icons.Rounded.PlayArrow,
                                contentDescription = strings.groupJoinActiveRoomAction,
                                cardBg = colorScheme.primary.copy(alpha = 0.20f),
                                cardBorder = colorScheme.primary.copy(alpha = 0.45f),
                                tint = colorScheme.primary,
                                sizeDp = 34,
                                onClick = { onJoinRoom(activeCode) },
                            )
                            if (isAdmin) {
                                GlassIconCircle(
                                    icon = Icons.Rounded.Close,
                                    contentDescription = strings.groupClearRoomAction,
                                    cardBg = cardBg,
                                    cardBorder = cardBorder,
                                    tint = colorScheme.onSurfaceVariant,
                                    sizeDp = 34,
                                    onClick = { scope.launch { onBindGroupRoom(null) } },
                                )
                            }
                        } else {
                            GlassIconCircle(
                                icon = Icons.Rounded.GraphicEq,
                                contentDescription = strings.groupStartRoomAction,
                                cardBg = colorScheme.primary.copy(alpha = 0.20f),
                                cardBorder = colorScheme.primary.copy(alpha = 0.45f),
                                tint = colorScheme.primary,
                                sizeDp = 34,
                                onClick = {
                                    scope.launch {
                                        val code = if (roomState.isActive && roomState.code.isNotBlank()) {
                                            roomState.code
                                        } else {
                                            onCreateRoom(RoomPermissions()).getOrNull()?.code
                                        }
                                        if (!code.isNullOrBlank()) {
                                            onBindGroupRoom(code)
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }

            if (isAdmin && addableFriends.isNotEmpty()) {
                item(key = "add_members_toggle") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cardBg,
                        border = BorderStroke(1.dp, cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { showAddMembers = !showAddMembers },
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(18.dp))
                                    Text(strings.groupAddMembersTitle, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                }
                                Icon(if (showAddMembers) Icons.Rounded.Close else Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            if (showAddMembers) {
                                addableFriends.forEach { fr ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                scope.launch {
                                                    onAddMembers(listOf(fr.uid)).onSuccess { showAddMembers = false }
                                                }
                                            }
                                            .padding(vertical = 5.dp, horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        FriendInitialsAvatar(fr.displayName, fr.avatarUrl, fr.isOnline, sizeDp = 30)
                                        Text(fr.displayName, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Icon(Icons.Rounded.Add, contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            items(members, key = { "mem_${it.uid}" }, contentType = { "chatMember" }) { member ->
                val roleLabel = when (member.role) {
                    "owner" -> strings.groupRoleOwner
                    "admin" -> strings.groupRoleAdmin
                    else -> strings.groupRoleMember
                }
                val canKick = member.uid != myUid && (isOwner || (myRole == "admin" && member.role == "member"))
                val canOpenProfile = member.uid != myUid
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .then(
                            if (canOpenProfile) {
                                Modifier.clickable {
                                    onOpenMemberProfile(member.uid, member.displayName, member.handle)
                                }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FriendInitialsAvatar(
                            displayName = member.displayName,
                            avatarUrl = member.avatarUrl,
                            isOnline = member.isOnline,
                            sizeDp = 36,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = member.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = roleLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (member.role != "member") colorScheme.primary else colorScheme.onSurfaceVariant,
                            )
                        }
                        if (isOwner && member.uid != myUid && member.role != "owner") {
                            val nextRole = if (member.role == "admin") "member" else "admin"
                            GlassIconCircle(
                                icon = Icons.Rounded.Star,
                                contentDescription = if (member.role == "admin") strings.groupDemoteAdminAction else strings.groupPromoteAdminAction,
                                cardBg = if (member.role == "admin") colorScheme.primary.copy(alpha = 0.20f) else cardBg,
                                cardBorder = if (member.role == "admin") colorScheme.primary.copy(alpha = 0.45f) else cardBorder,
                                tint = if (member.role == "admin") colorScheme.primary else colorScheme.onSurfaceVariant,
                                sizeDp = 32,
                                iconSizeDp = 16,
                                onClick = { scope.launch { onUpdateMemberRole(member.uid, nextRole) } },
                            )
                        }
                        if (canKick) {
                            GlassIconCircle(
                                icon = Icons.Rounded.DeleteOutline,
                                contentDescription = strings.groupKickMemberAction,
                                cardBg = cardBg,
                                cardBorder = cardBorder,
                                tint = colorScheme.error,
                                sizeDp = 32,
                                iconSizeDp = 16,
                                onClick = { scope.launch { onKickMember(member.uid) } },
                            )
                        }
                    }
                }
            }

            item(key = "leave_group") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colorScheme.error.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, colorScheme.error.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onLeaveGroup),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                            contentDescription = null,
                            tint = colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = strings.chatLeaveGroupAction,
                            color = colorScheme.error,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InPlaceCreateGroupScreen(
    friends: List<FriendSummaryDto>,
    cardBg: Color,
    cardBorder: Color,
    onBack: () -> Unit,
    onCreateGroup: (title: String, memberUids: List<Long>, avatarBytes: ByteArray?) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current

    var title by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var selectedUids by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var pendingAvatarBytes by remember { mutableStateOf<ByteArray?>(null) }

    val filteredFriends = remember(friends, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) friends else friends.filter { it.displayName.lowercase().contains(q) }
    }
    val canCreate = title.trim().isNotEmpty() && selectedUids.isNotEmpty()

    Column(modifier = Modifier.fillMaxSize()) {
        DrawerTopSubHeader(
            title = strings.newGroupChatAction,
            cardBg = cardBg,
            cardBorder = cardBorder,
            onBack = onBack,
            trailing = {
                GlassIconCircle(
                    icon = Icons.Rounded.Check,
                    contentDescription = strings.apply,
                    cardBg = if (canCreate) colorScheme.primary.copy(alpha = 0.22f) else cardBg,
                    cardBorder = if (canCreate) colorScheme.primary.copy(alpha = 0.45f) else cardBorder,
                    tint = if (canCreate) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    onClick = {
                        if (canCreate) {
                            onCreateGroup(title.trim(), selectedUids.toList(), pendingAvatarBytes)
                        }
                    },
                )
            },
        )
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = if (pendingAvatarBytes != null) colorScheme.primary.copy(alpha = 0.22f) else cardBg,
                border = BorderStroke(1.dp, if (pendingAvatarBytes != null) colorScheme.primary else cardBorder),
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .clickable {
                        uiActions.pickPlaylistCoverImage { res ->
                            val bytes = res?.getOrNull() ?: return@pickPlaylistCoverImage
                            pendingAvatarBytes = bytes
                        }
                    },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (pendingAvatarBytes != null) Icons.Rounded.Check else Icons.Rounded.PhotoLibrary,
                        contentDescription = strings.changeAvatarAction,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = cardBg,
                border = BorderStroke(1.dp, cardBorder),
                modifier = Modifier.weight(1f),
            ) {
                Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
                    if (title.isEmpty()) {
                        Text(
                            text = strings.groupChatTitleHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        )
                    }
                    BasicTextField(
                        value = title,
                        onValueChange = { title = it.take(60) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        cursorBrush = SolidColor(colorScheme.primary),
                        modifier = Modifier.fillMaxWidth().trackTextInputFocus(),
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        GlassSearchBar(
            query = search,
            placeholder = strings.socialSearchFriendsHint,
            cardBg = cardBg,
            cardBorder = cardBorder,
            onQueryChange = { search = it },
        )
        Spacer(Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 14.dp),
        ) {
            items(filteredFriends, key = { it.uid }, contentType = { "friendRow" }) { friend ->
                val checked = selectedUids.contains(friend.uid)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (checked) colorScheme.primary.copy(alpha = 0.16f) else cardBg,
                    border = BorderStroke(1.dp, if (checked) colorScheme.primary.copy(alpha = 0.45f) else cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            selectedUids = if (checked) selectedUids - friend.uid else selectedUids + friend.uid
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FriendInitialsAvatar(friend.displayName, friend.avatarUrl, friend.isOnline, sizeDp = 36)
                        Text(
                            text = friend.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (checked) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InPlaceAddFriendScreen(
    friendsState: FriendsUiState,
    initialQuery: String,
    cardBg: Color,
    cardBorder: Color,
    onBack: () -> Unit,
    onSearchFriends: (String) -> Unit,
    onSendRequest: (targetUid: Long?, query: String?) -> Unit,
    onCopyInvite: () -> Unit,
    onShowMyQr: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    var showQrScanner by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        DrawerTopSubHeader(
            title = strings.socialAddFriendAction,
            cardBg = cardBg,
            cardBorder = cardBorder,
            onBack = onBack,
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassIconCircle(
                        icon = Icons.Rounded.QrCodeScanner,
                        contentDescription = strings.roomScanQrAction,
                        cardBg = cardBg,
                        cardBorder = cardBorder,
                        tint = colorScheme.primary,
                        onClick = { showQrScanner = true },
                    )
                    GlassIconCircle(
                        icon = Icons.Rounded.QrCode2,
                        contentDescription = strings.socialMyQrAction,
                        cardBg = cardBg,
                        cardBorder = cardBorder,
                        tint = colorScheme.onSurface,
                        onClick = onShowMyQr,
                    )
                    GlassIconCircle(
                        icon = Icons.Rounded.ContentCopy,
                        contentDescription = strings.socialCopyInviteAction,
                        cardBg = cardBg,
                        cardBorder = cardBorder,
                        tint = colorScheme.onSurface,
                        onClick = onCopyInvite,
                    )
                }
            },
        )
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(modifier = Modifier.weight(1f)) {
                GlassSearchBar(
                    query = query,
                    placeholder = strings.friendsAddPlaceholder,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    onQueryChange = {
                        query = it
                        if (it.trim().length >= 2) {
                            onSearchFriends(it)
                        }
                    },
                )
            }
            if (query.trim().isNotEmpty()) {
                GlassIconCircle(
                    icon = Icons.Rounded.PersonAdd,
                    contentDescription = strings.friendsAddAction,
                    cardBg = colorScheme.primary.copy(alpha = 0.20f),
                    cardBorder = colorScheme.primary.copy(alpha = 0.45f),
                    tint = colorScheme.primary,
                    sizeDp = 42,
                    onClick = {
                        val parsed = FriendsLinkRules.parseFriendCodeInput(query)
                        onSendRequest(null, parsed ?: query.trim())
                    },
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 14.dp),
        ) {
            if (friendsState.isSearching) {
                item(key = "searching") {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = colorScheme.primary)
                    }
                }
            }
            items(friendsState.searchResults, key = { "sr_${it.uid}" }, contentType = { "searchResult" }) { item ->
                FriendSearchCompactRow(
                    item = item,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    onAdd = { onSendRequest(item.uid, null) },
                )
            }
            if (friendsState.outgoing.isNotEmpty()) {
                item(key = "out_hdr") {
                    Text(
                        text = strings.friendsRequestsOutgoingTitle,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                items(friendsState.outgoing, key = { "out_${it.uid}" }, contentType = { "outgoingRequest" }) { req ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cardBg,
                        border = BorderStroke(1.dp, cardBorder),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            FriendInitialsAvatar(req.displayName, req.avatarUrl, false, sizeDp = 34)
                            Text(
                                text = req.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = strings.friendsRequestedStatus,
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showQrScanner) {
        RoomQrScanDialog(
            onDecoded = { decoded ->
                showQrScanner = false
                val code = FriendsLinkRules.parseFriendCodeInput(decoded) ?: decoded.trim()
                query = code
                onSendRequest(null, code)
            },
            onDismiss = { showQrScanner = false },
        )
    }
}

@Composable
private fun FriendSearchCompactRow(
    item: FriendSearchResultDto,
    cardBg: Color,
    cardBorder: Color,
    onAdd: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = BorderStroke(1.dp, cardBorder),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FriendInitialsAvatar(item.displayName, item.avatarUrl, false, sizeDp = 36)
            Column(modifier = Modifier.weight(1f)) {
                Text(item.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                item.handle?.let { Text("@$it", style = MaterialTheme.typography.labelSmall, color = colorScheme.onSurfaceVariant) }
            }
            if (item.relation == "none" || item.relation == "incoming_pending") {
                GlassIconCircle(
                    icon = Icons.Rounded.PersonAdd,
                    contentDescription = strings.friendsAddAction,
                    cardBg = colorScheme.primary.copy(alpha = 0.20f),
                    cardBorder = colorScheme.primary.copy(alpha = 0.45f),
                    tint = colorScheme.primary,
                    sizeDp = 32,
                    iconSizeDp = 17,
                    onClick = onAdd,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun InPlaceFriendProfileScreen(
    friendUid: Long,
    myUid: Long = 0L,
    fallbackName: String,
    fallbackHandle: String?,
    friendsState: FriendsUiState,
    roomState: ListeningRoomState,
    cardBg: Color,
    cardBorder: Color,
    onBack: () -> Unit,
    onLoadProfile: suspend (Long) -> Result<FriendLoadedProfile>,
    onLoadPublicProfile: (suspend (Long) -> Result<UserPublicProfileDto>)? = null,
    onAddFriend: suspend (Long) -> Result<Any> = { Result.failure(UnsupportedOperationException()) },
    onAcceptFriend: suspend (Long) -> Result<Any> = { Result.failure(UnsupportedOperationException()) },
    onOpenChat: () -> Unit,
    onInviteToRoom: () -> Unit,
    onRemoveFriend: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onEnqueueTrack: (Track) -> Unit,
    hapticsEnabled: Boolean = true,
    onLongPressTrack: ((Track) -> Unit)? = null,
    onDragTracksToQueueStart: ((List<Track>, Offset) -> Unit)? = null,
    onDragTracksToQueueMove: ((Offset) -> Unit)? = null,
    onDragTracksToQueueEnd: ((List<Track>, Offset) -> Unit)? = null,
    onDragTracksToQueueCancel: (() -> Unit)? = null,
    onPlayFriendWave: (seeds: List<String>, title: String) -> Unit,
    onOpenArtist: (Long, String) -> Unit,
    onOpenCrate: (Crate) -> Unit,
    onOpenAlbum: ((String) -> Unit)? = null,
    onJoinRoom: (String) -> Unit,
    onSendReaction: (emoji: String, trackId: String?, trackTitle: String) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val scope = rememberCoroutineScope()
    var loaded by remember(friendUid) { mutableStateOf<FriendLoadedProfile?>(null) }
    var publicProfile by remember(friendUid) { mutableStateOf<UserPublicProfileDto?>(null) }
    var friendshipStatusOverride by remember(friendUid) { mutableStateOf<String?>(null) }
    var isActionBusy by remember(friendUid) { mutableStateOf(false) }
    var isLoading by remember(friendUid) { mutableStateOf(true) }
    var confirmRemove by remember { mutableStateOf(false) }
    var showAllTopTracks by remember(friendUid) { mutableStateOf(false) }
    var showAllTopAlbums by remember(friendUid) { mutableStateOf(false) }

    val liveFriend = friendsState.friends.firstOrNull { it.uid == friendUid }

    LaunchedEffect(friendUid, liveFriend != null) {
        isLoading = true
        val friendData = onLoadProfile(friendUid).getOrNull()
        loaded = friendData
        if (friendData == null && onLoadPublicProfile != null) {
            publicProfile = onLoadPublicProfile(friendUid).getOrNull()
        }
        isLoading = false
    }

    val profile = loaded?.profile
    val isFriend = liveFriend != null || profile != null
    val effectiveFriendshipStatus = friendshipStatusOverride
        ?: if (isFriend) "accepted" else publicProfile?.friendshipStatus
        ?: if (friendUid == myUid && myUid > 0L) "self" else "none"
    val displayName = profile?.displayName?.ifBlank { null }
        ?: liveFriend?.displayName?.ifBlank { null }
        ?: publicProfile?.displayName?.ifBlank { null }
        ?: fallbackName
    val handle = profile?.handle ?: liveFriend?.handle ?: publicProfile?.handle ?: fallbackHandle
    val avatarUrl = profile?.avatarUrl ?: liveFriend?.avatarUrl ?: publicProfile?.avatarUrl
    val isOnline = liveFriend?.isOnline ?: profile?.isOnline ?: publicProfile?.isOnline ?: false

    Column(modifier = Modifier.fillMaxSize()) {
        DrawerTopSubHeader(
            title = displayName,
            cardBg = cardBg,
            cardBorder = cardBorder,
            onBack = onBack,
            trailing = {
                if (isFriend) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GlassIconCircle(
                            icon = Icons.Rounded.ChatBubbleOutline,
                            contentDescription = strings.writeMessageAction,
                            cardBg = colorScheme.primary.copy(alpha = 0.18f),
                            cardBorder = colorScheme.primary.copy(alpha = 0.42f),
                            tint = colorScheme.primary,
                            onClick = onOpenChat,
                        )
                        GlassIconCircle(
                            icon = Icons.Rounded.Groups,
                            contentDescription = strings.friendsInviteRoomCta,
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            tint = colorScheme.onSurface,
                            onClick = onInviteToRoom,
                        )
                        GlassIconCircle(
                            icon = Icons.Rounded.DeleteOutline,
                            contentDescription = strings.friendsRemoveCta,
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            tint = colorScheme.error,
                            onClick = { confirmRemove = true },
                        )
                    }
                }
            },
        )
        Spacer(Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            item(key = "hero") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, cardBorder),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        FriendInitialsAvatar(
                            displayName = displayName,
                            avatarUrl = avatarUrl,
                            isOnline = isOnline,
                            sizeDp = 52,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            val meta = buildList {
                                if (!handle.isNullOrBlank()) add("@$handle")
                                add(if (isOnline) strings.friendsOnlineLabel else strings.friendsOfflineLabel)
                            }
                            Text(
                                text = meta.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isOnline) colorScheme.primary else colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (isLoading && profile == null) {
                item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = colorScheme.primary)
                    }
                }
            } else if (profile != null) {
                profile.nowPlaying?.let { np ->
                    item(key = "now_playing") {
                        val npTrack = remember(np) { np.toPlayableTrack() }
                        val npHaptics = LocalHapticFeedback.current
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = cardBg,
                            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.36f)),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .combinedClickable(
                                            onClick = { onPlayTrack(npTrack, listOf(npTrack)) },
                                            onLongClick = onLongPressTrack?.let { cb ->
                                                {
                                                    if (hapticsEnabled) {
                                                        npHaptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    }
                                                    cb(npTrack)
                                                }
                                            },
                                        ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    val npCov = formatYandexCoverUrl(np.coverUri, 120)
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(colorScheme.surfaceVariant)
                                            .trackCoverDragToQueue(
                                                track = npTrack,
                                                hapticsEnabled = hapticsEnabled,
                                                onTap = { onPlayTrack(npTrack, listOf(npTrack)) },
                                                onDragStart = onDragTracksToQueueStart?.let { cb -> { pos -> cb(listOf(npTrack), pos) } },
                                                onDragMove = onDragTracksToQueueMove,
                                                onDragEnd = onDragTracksToQueueEnd?.let { cb -> { pos -> cb(listOf(npTrack), pos) } },
                                                onDragCancel = onDragTracksToQueueCancel,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (npCov != null) {
                                            AsyncImage(model = npCov, contentDescription = np.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                        } else {
                                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = colorScheme.primary)
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(np.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (np.artists.isNotBlank()) {
                                            Text(np.artists, style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = strings.recapPlayCta, tint = colorScheme.primary)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    FRIEND_REACTION_EMOJIS.forEach { emoji ->
                                        Surface(
                                            shape = CircleShape,
                                            color = colorScheme.primary.copy(alpha = 0.14f),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { onSendReaction(emoji, np.trackId, np.title) },
                                        ) {
                                            Text(emoji, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (profile.canPlayWave && profile.waveSeeds.isNotEmpty()) {
                    item(key = "friend_wave") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colorScheme.primary.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.42f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onPlayFriendWave(profile.waveSeeds, "${strings.friendWavePrefix}$displayName") },
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(strings.friendsWaveCta, fontWeight = FontWeight.SemiBold, color = colorScheme.primary)
                            }
                        }
                    }
                }

                val commonTracks = loaded?.hydratedCommonTracks.orEmpty()
                if (commonTracks.isNotEmpty()) {
                    val commonPlayList = commonTracks.map { it.first }
                    item(key = "common_tracks_hdr") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(strings.friendsCommonTracksSection, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = commonTracks.size.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                color = colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    items(commonTracks.take(15), key = { "fc_${it.first.id}" }, contentType = { "commonTrack" }) { (tr, meta) ->
                        FriendProfileTrackRow(
                            track = tr,
                            playsBadge = if (meta.reason == "liked") 0 else maxOf(meta.myPlays, meta.friendPlays),
                            isMutualLike = meta.reason == "liked",
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            hapticsEnabled = hapticsEnabled,
                            onPlay = { onPlayTrack(tr, commonPlayList) },
                            onLongPress = onLongPressTrack?.let { cb -> { cb(tr) } },
                            onDragToQueueStart = onDragTracksToQueueStart,
                            onDragToQueueMove = onDragTracksToQueueMove,
                            onDragToQueueEnd = onDragTracksToQueueEnd,
                            onDragToQueueCancel = onDragTracksToQueueCancel,
                            onEnqueue = { onEnqueueTrack(tr) },
                        )
                    }
                }

                if (profile.canSeeStats) {
                    val topTracks = loaded?.hydratedTopTracks.orEmpty()
                    if (topTracks.isNotEmpty()) {
                        item(key = "top_tracks_hdr") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(strings.friendsTopTracksSection, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    profile.tasteMatchPercent?.let { pct ->
                                        Text(strings.friendsTasteMatchLabel(pct), style = MaterialTheme.typography.labelSmall, color = colorScheme.primary, fontWeight = FontWeight.Bold)
                                    }
                                }
                                if (topTracks.size > 5) {
                                    Surface(
                                        onClick = { showAllTopTracks = !showAllTopTracks },
                                        shape = CircleShape,
                                        color = colorScheme.primary.copy(alpha = 0.14f),
                                    ) {
                                        Text(
                                            text = if (showAllTopTracks) strings.showLessLabel else "${strings.allCountPrefix} (${topTracks.size})",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                        val visibleTopTracks = if (showAllTopTracks) topTracks else topTracks.take(5)
                        items(visibleTopTracks, key = { "ft_${it.id}" }, contentType = { "friendTopTrack" }) { tr ->
                            val friendPlays = loaded?.friendTrackPlays?.get(tr.id) ?: 0
                            FriendProfileTrackRow(
                                track = tr,
                                playsBadge = friendPlays,
                                isMutualLike = false,
                                cardBg = cardBg,
                                cardBorder = cardBorder,
                                hapticsEnabled = hapticsEnabled,
                                onPlay = { onPlayTrack(tr, topTracks) },
                                onLongPress = onLongPressTrack?.let { cb -> { cb(tr) } },
                                onDragToQueueStart = onDragTracksToQueueStart,
                                onDragToQueueMove = onDragTracksToQueueMove,
                                onDragToQueueEnd = onDragTracksToQueueEnd,
                                onDragToQueueCancel = onDragTracksToQueueCancel,
                                onEnqueue = { onEnqueueTrack(tr) },
                            )
                        }
                    }

                    val topAlbums = loaded?.hydratedTopAlbums.orEmpty()
                    if (topAlbums.isNotEmpty()) {
                        item(key = "top_albums_hdr") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(strings.friendsTopAlbumsSection, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                if (topAlbums.size > 5) {
                                    Surface(
                                        onClick = { showAllTopAlbums = !showAllTopAlbums },
                                        shape = CircleShape,
                                        color = colorScheme.primary.copy(alpha = 0.14f),
                                    ) {
                                        Text(
                                            text = if (showAllTopAlbums) strings.showLessLabel else "${strings.allCountPrefix} (${topAlbums.size})",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                        val visibleTopAlbums = if (showAllTopAlbums) topAlbums else topAlbums.take(5)
                        items(visibleTopAlbums, key = { "fa_${it.albumId}" }, contentType = { "friendTopAlbum" }) { alb ->
                            val albCover = formatYandexCoverUrl(alb.coverUri, 120)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = cardBg,
                                border = BorderStroke(0.9.dp, cardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .then(
                                        if (onOpenAlbum != null) {
                                            Modifier.clickable { onOpenAlbum(alb.albumId) }
                                        } else {
                                            Modifier
                                        },
                                    ),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (albCover != null) {
                                            AsyncImage(model = albCover, contentDescription = alb.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                        } else {
                                            Icon(Icons.Rounded.Album, contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(alb.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (alb.artistLine.isNotBlank()) {
                                            Text(alb.artistLine, style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    if (alb.plays > 0) {
                                        Text("${alb.plays} ♪", style = MaterialTheme.typography.labelSmall, color = colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }

                if (profile.canSeePlaylists && profile.playlists.isNotEmpty()) {
                    item(key = "playlists_hdr") {
                        Text(strings.friendsPlaylistsSection, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    item(key = "playlists_row") {
                        val cratesList = remember(profile.playlists) {
                            profile.playlists.map { pl ->
                                Crate(
                                    id = if (pl.isLikes || pl.kind == 3) "friend_likes_${pl.ownerUid}" else "friend_pl_${pl.ownerUid}_${pl.kind}",
                                    type = CrateType.USER_PLAYLIST,
                                    title = pl.title,
                                    coverUri = pl.coverUri,
                                    trackCount = pl.trackCount,
                                    ownerUid = pl.ownerUid,
                                    kind = pl.kind,
                                    seeds = listOfNotNull(pl.playlistUuid?.takeIf { it.isNotBlank() }?.let { "uuid:$it" }),
                                    syncedTrackIds = pl.trackIds,
                                )
                            }.distinctBy { it.id }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(cratesList, key = { it.id }, contentType = { "friendPlaylist" }) { pl ->
                                val plCover = pl.coverUrl(200)
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = cardBg,
                                    border = BorderStroke(1.dp, cardBorder),
                                    modifier = Modifier
                                        .width(128.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable { onOpenCrate(pl) },
                                ) {
                                    Column(
                                        modifier = Modifier.padding(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(92.dp)
                                                .clip(RoundedCornerShape(11.dp))
                                                .background(colorScheme.surfaceVariant),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (plCover != null) {
                                                AsyncImage(
                                                    model = plCover,
                                                    contentDescription = pl.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Rounded.LibraryMusic,
                                                    contentDescription = null,
                                                    tint = colorScheme.primary,
                                                    modifier = Modifier.size(28.dp),
                                                )
                                            }
                                        }
                                        Text(pl.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(strings.formatTrackCount(pl.trackCount), style = MaterialTheme.typography.labelSmall, color = colorScheme.onSurfaceVariant, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (!isFriend && effectiveFriendshipStatus != "self") {
                item(key = "public_friend_cta") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = cardBg,
                        border = BorderStroke(1.dp, cardBorder),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = strings.publicProfileHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                            )
                            when (effectiveFriendshipStatus) {
                                "outgoing" -> {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                        border = BorderStroke(1.dp, cardBorder),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, tint = colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(strings.requestPendingLabel, fontWeight = FontWeight.SemiBold, color = colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                                "incoming" -> {
                                    Surface(
                                        onClick = {
                                            if (!isActionBusy) {
                                                isActionBusy = true
                                                scope.launch {
                                                    onAcceptFriend(friendUid).onSuccess {
                                                        friendshipStatusOverride = "accepted"
                                                        loaded = onLoadProfile(friendUid).getOrNull()
                                                    }
                                                    isActionBusy = false
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        color = colorScheme.primary,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, tint = colorScheme.onPrimary, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(strings.acceptRequestAction, fontWeight = FontWeight.SemiBold, color = colorScheme.onPrimary)
                                        }
                                    }
                                }
                                else -> {
                                    Surface(
                                        onClick = {
                                            if (!isActionBusy) {
                                                isActionBusy = true
                                                scope.launch {
                                                    onAddFriend(friendUid).onSuccess {
                                                        friendshipStatusOverride = "outgoing"
                                                    }
                                                    isActionBusy = false
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        color = colorScheme.primary,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = colorScheme.onPrimary, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(strings.addFriendAction, fontWeight = FontWeight.SemiBold, color = colorScheme.onPrimary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text(strings.friendsRemoveConfirmTitle(displayName)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmRemove = false
                        onRemoveFriend()
                    },
                ) {
                    Text(strings.friendsRemoveCta, color = colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = false }) { Text(strings.cancel) }
            },
        )
    }
}

@Composable
private fun InPlaceEditProfileScreen(
    me: FriendSelfProfileDto?,
    isUpdating: Boolean,
    cardBg: Color,
    cardBorder: Color,
    onBack: () -> Unit,
    onPickAndUploadAvatar: () -> Unit,
    onResetAvatar: () -> Unit,
    onSave: (displayName: String?, handle: String?) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    var nameDraft by remember(me?.displayName) { mutableStateOf(me?.displayName.orEmpty()) }
    var handleDraft by remember(me?.handle) { mutableStateOf(me?.handle.orEmpty()) }

    Column(modifier = Modifier.fillMaxSize()) {
        DrawerTopSubHeader(
            title = strings.friendsEditProfileTitle,
            cardBg = cardBg,
            cardBorder = cardBorder,
            onBack = onBack,
            trailing = {
                GlassIconCircle(
                    icon = Icons.Rounded.Check,
                    contentDescription = strings.apply,
                    cardBg = colorScheme.primary.copy(alpha = 0.20f),
                    cardBorder = colorScheme.primary.copy(alpha = 0.45f),
                    tint = colorScheme.primary,
                    onClick = {
                        if (!isUpdating) {
                            onSave(
                                nameDraft.trim().takeIf { it.isNotEmpty() },
                                handleDraft.trim().takeIf { it.isNotEmpty() },
                            )
                        }
                    },
                )
            },
        )
        Spacer(Modifier.height(14.dp))

        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FriendInitialsAvatar(
                displayName = nameDraft.ifBlank { me?.displayName.orEmpty() },
                avatarUrl = me?.avatarUrl,
                isOnline = true,
                sizeDp = 76,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassIconCircle(
                    icon = Icons.Rounded.PhotoLibrary,
                    contentDescription = strings.changeAvatarAction,
                    cardBg = colorScheme.primary.copy(alpha = 0.16f),
                    cardBorder = colorScheme.primary.copy(alpha = 0.40f),
                    tint = colorScheme.primary,
                    onClick = onPickAndUploadAvatar,
                )
                if (!me?.avatarUrl.isNullOrBlank()) {
                    GlassIconCircle(
                        icon = Icons.Rounded.DeleteOutline,
                        contentDescription = strings.resetAvatarAction,
                        cardBg = cardBg,
                        cardBorder = cardBorder,
                        tint = colorScheme.error,
                        onClick = onResetAvatar,
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = cardBg,
                border = BorderStroke(1.dp, cardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.friendsDisplayNameLabel, style = MaterialTheme.typography.labelSmall, color = colorScheme.onSurfaceVariant)
                    BasicTextField(
                        value = nameDraft,
                        onValueChange = { nameDraft = it.take(40) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = colorScheme.onSurface, fontWeight = FontWeight.Medium),
                        cursorBrush = SolidColor(colorScheme.primary),
                        modifier = Modifier.fillMaxWidth().trackTextInputFocus(),
                    )
                    HorizontalDivider(color = cardBorder)
                    Text(strings.friendsHandleLabel, style = MaterialTheme.typography.labelSmall, color = colorScheme.onSurfaceVariant)
                    BasicTextField(
                        value = handleDraft,
                        onValueChange = { handleDraft = it.lowercase().filter { ch -> ch.isLetterOrDigit() || ch == '_' }.take(24) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = colorScheme.onSurface),
                        cursorBrush = SolidColor(colorScheme.primary),
                        modifier = Modifier.fillMaxWidth().trackTextInputFocus(),
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerTopSubHeader(
    title: String,
    cardBg: Color,
    cardBorder: Color,
    onBack: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        GlassIconCircle(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = strings.back,
            cardBg = cardBg,
            cardBorder = cardBorder,
            tint = colorScheme.onSurface,
            onClick = onBack,
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}

@Composable
private fun GlassSearchBar(
    query: String,
    placeholder: String,
    cardBg: Color,
    cardBorder: Color,
    compact: Boolean = false,
    modifier: Modifier = Modifier.fillMaxWidth(),
    onQueryChange: (String) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    Surface(
        shape = CircleShape,
        color = cardBg,
        border = BorderStroke(1.dp, cardBorder),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 10.dp else 12.dp, vertical = if (compact) 7.5.dp else 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(color = colorScheme.onSurface),
                    cursorBrush = SolidColor(colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth().trackTextInputFocus(),
                )
            }
            if (query.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = strings.close,
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .clickable { onQueryChange("") },
                )
            }
        }
    }
}

internal fun buildMessengerAttachQueueTracks(
    queueTracks: List<Track>,
    currentTrackId: String?,
    limit: Int = 8,
): List<Track> {
    if (queueTracks.isEmpty() || limit <= 0) return emptyList()
    val curIdx = currentTrackId?.let { id -> queueTracks.indexOfFirst { it.id == id } } ?: -1
    val ordered = if (curIdx >= 0 && curIdx < queueTracks.lastIndex) {
        queueTracks.subList(curIdx + 1, queueTracks.size) + queueTracks.subList(0, curIdx)
    } else {
        queueTracks
    }
    return ordered
        .asSequence()
        .filter { currentTrackId == null || it.id != currentTrackId }
        .distinctBy { it.id }
        .take(limit)
        .toList()
}

internal fun buildMessengerAttachCrates(
    userCrates: List<Crate>,
    limit: Int = 10,
): List<Crate> {
    if (userCrates.isEmpty() || limit <= 0) return emptyList()
    return userCrates
        .asSequence()
        .filter { it.toChatAttachment() != null }
        .distinctBy { it.id }
        .take(limit)
        .toList()
}

@Composable
private fun AttachChip(
    icon: ImageVector,
    label: String,
    accent: Boolean,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = if (accent) colorScheme.primary.copy(alpha = 0.20f) else colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, if (accent) colorScheme.primary.copy(alpha = 0.45f) else colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (accent) colorScheme.primary else colorScheme.onSurface,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 140.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FriendProfileTrackRow(
    track: Track,
    playsBadge: Int,
    isMutualLike: Boolean,
    cardBg: Color,
    cardBorder: Color,
    hapticsEnabled: Boolean = true,
    onPlay: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    onDragToQueueStart: ((List<Track>, Offset) -> Unit)? = null,
    onDragToQueueMove: ((Offset) -> Unit)? = null,
    onDragToQueueEnd: ((List<Track>, Offset) -> Unit)? = null,
    onDragToQueueCancel: (() -> Unit)? = null,
    onEnqueue: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val haptics = LocalHapticFeedback.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = BorderStroke(1.dp, cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onPlay,
                onLongClick = onLongPress?.let { cb ->
                    {
                        if (hapticsEnabled) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        cb()
                    }
                },
            ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            VinylTrackCover(
                coverUrl = track.coverUrl(150),
                size = 44.dp,
                isActive = false,
                isPopular = track.isPopular,
                isPersonalTop = false,
                playCount = 0,
                modifier = Modifier.trackCoverDragToQueue(
                    track = track,
                    hapticsEnabled = hapticsEnabled,
                    onTap = onPlay,
                    onDragStart = onDragToQueueStart?.let { cb -> { pos -> cb(listOf(track), pos) } },
                    onDragMove = onDragToQueueMove,
                    onDragEnd = onDragToQueueEnd?.let { cb -> { pos -> cb(listOf(track), pos) } },
                    onDragCancel = onDragToQueueCancel,
                ),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val metaLine = buildString {
                    track.year?.takeIf { it > 0 }?.let { append(it) }
                    if (track.durationMs > 0L) {
                        if (isNotEmpty()) append(" · ")
                        append(com.platter.music.ui.theme.formatDurationMs(track.durationMs))
                    }
                    if (track.artists.isNotBlank()) {
                        if (isNotEmpty()) append(" · ")
                        append(track.artists)
                    }
                }
                if (metaLine.isNotBlank()) {
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (isMutualLike) {
                Surface(
                    shape = CircleShape,
                    color = LikedPink.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, LikedPink.copy(alpha = 0.36f)),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = strings.commonTrackLikedBadge,
                        tint = LikedPink,
                        modifier = Modifier.padding(6.dp).size(13.dp),
                    )
                }
            } else if (playsBadge > 0) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.primary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.32f)),
                ) {
                    Text(
                        text = "♪ $playsBadge",
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.AddToQueue,
                contentDescription = strings.addToQueueAction,
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onEnqueue),
            )
        }
    }
}

@Composable
private fun GlassIconCircle(
    icon: ImageVector,
    contentDescription: String,
    cardBg: Color,
    cardBorder: Color,
    tint: Color,
    sizeDp: Int = 36,
    iconSizeDp: Int = 18,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = cardBg,
        border = BorderStroke(1.dp, cardBorder),
        modifier = modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(iconSizeDp.dp),
            )
        }
    }
}

private fun FriendNowPlayingDto.toPlayableTrack(): Track = Track(
    id = trackId,
    albumId = albumId,
    title = title,
    artists = artists,
    durationMs = 0L,
    coverUri = coverUri,
)

internal data class BellNotificationEntry(
    val key: String,
    val primaryItem: FriendInboxItemDto,
    val emojis: List<String>,
    val count: Int,
)

private const val REACTION_GROUP_WINDOW_MS = 5 * 60_000L

/**
 * Collapses consecutive or nearby track reactions from the same friend on the same track
 * so reaction spam reads cleanly as a single aggregated bell notification item.
 */
internal fun groupBellNotifications(items: List<FriendInboxItemDto>): List<BellNotificationEntry> {
    if (items.isEmpty()) return emptyList()
    val result = mutableListOf<BellNotificationEntry>()
    val reactionGroupIdxByKey = HashMap<String, Int>()
    for (item in items) {
        if (item.kind == "reaction") {
            val trackKey = item.trackId?.takeIf { it.isNotBlank() } ?: item.trackTitle.trim()
            val gk = "${item.fromUid}|$trackKey"
            val existingIdx = reactionGroupIdxByKey[gk]
            if (existingIdx != null) {
                val existing = result[existingIdx]
                if (abs(existing.primaryItem.createdAtMs - item.createdAtMs) <= REACTION_GROUP_WINDOW_MS) {
                    val emoji = item.emoji?.trim()?.takeIf { it.isNotEmpty() }
                    val mergedEmojis = if (emoji != null && emoji !in existing.emojis) existing.emojis + emoji else existing.emojis
                    result[existingIdx] = existing.copy(emojis = mergedEmojis, count = existing.count + 1)
                    continue
                }
            }
            val initEmojis = item.emoji?.trim()?.takeIf { it.isNotEmpty() }?.let(::listOf).orEmpty()
            reactionGroupIdxByKey[gk] = result.size
            result.add(
                BellNotificationEntry(
                    key = "react_${item.id}",
                    primaryItem = item,
                    emojis = initEmojis,
                    count = 1,
                ),
            )
        } else {
            result.add(
                BellNotificationEntry(
                    key = "${item.kind}_${item.id}",
                    primaryItem = item,
                    emojis = emptyList(),
                    count = 1,
                ),
            )
        }
    }
    return result
}

@Composable
private fun InPlaceNotificationsScreen(
    friendsState: FriendsUiState,
    cardBg: Color,
    cardBorder: Color,
    onBack: () -> Unit,
    onMarkRead: () -> Unit,
    onAcceptRequest: (Long) -> Unit,
    onDeclineRequest: (Long) -> Unit,
    onPlaySharedTrack: (Track) -> Unit,
    onOpenTrackComments: (Track) -> Unit,
    onJoinRoom: (String) -> Unit,
    onOpenFriendProfile: (uid: Long, name: String, handle: String?) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val grouped = remember(friendsState.inbox) { groupBellNotifications(friendsState.inbox) }

    LaunchedEffect(Unit) {
        onMarkRead()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        DrawerTopSubHeader(
            title = strings.notificationsTitle,
            cardBg = cardBg,
            cardBorder = cardBorder,
            onBack = onBack,
        )
        Spacer(Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 14.dp),
        ) {
            if (friendsState.incoming.isNotEmpty()) {
                item(key = "notif_req_hdr") {
                    Text(
                        text = strings.friendsRequestsIncomingTitle,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.primary,
                    )
                }
                items(friendsState.incoming, key = { "notif_req_${it.uid}" }, contentType = { "notifRequest" }) { req ->
                    IncomingRequestCompactRow(
                        item = req,
                        cardBg = cardBg,
                        cardBorder = cardBorder,
                        onAccept = { onAcceptRequest(req.uid) },
                        onDecline = { onDeclineRequest(req.uid) },
                    )
                }
            }

            if (grouped.isEmpty() && friendsState.incoming.isEmpty()) {
                item(key = "notif_empty") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = cardBg,
                        border = BorderStroke(1.dp, cardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Notifications,
                                contentDescription = null,
                                tint = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                modifier = Modifier.size(28.dp),
                            )
                            Text(
                                text = strings.notificationsEmptyHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(grouped, key = { it.key }, contentType = { "notifItem" }) { entry ->
                    val item = entry.primaryItem
                    val subtitle = when (item.kind) {
                        "reaction" -> {
                            val em = entry.emojis.joinToString(" ").ifBlank { item.emoji ?: "🔥" }
                            val cnt = if (entry.count > 1) " ×${entry.count}" else ""
                            val trName = item.trackTitle.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                            "$em$cnt$trName"
                        }
                        "track_comment" -> {
                            val trTitle = item.trackTitle.takeIf { it.isNotBlank() }?.let { " «$it»" }.orEmpty()
                            val bodyQuote = item.message.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()
                            "${strings.friendInboxTrackCommentLabel}$trTitle$bodyQuote"
                        }
                        "track_share" -> {
                            val trName = item.track?.title?.takeIf { it.isNotBlank() } ?: item.trackTitle
                            val msg = item.message.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                            "${strings.friendInboxTrackShareLabel}: $trName$msg"
                        }
                        "room_invite" -> {
                            val code = item.roomCode.orEmpty()
                            "${strings.friendInboxRoomInviteLabel} $code".trim()
                        }
                        else -> item.message
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (!item.isRead) colorScheme.primary.copy(alpha = 0.10f) else cardBg,
                        border = BorderStroke(1.dp, if (!item.isRead) colorScheme.primary.copy(alpha = 0.36f) else cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                when (item.kind) {
                                    "track_share" -> item.track?.toDomain()?.let(onPlaySharedTrack)
                                    "track_comment" -> {
                                        val tr = item.track?.toDomain()
                                            ?: item.trackId?.takeIf { it.isNotBlank() }?.let { tid ->
                                                Track(id = tid, title = item.trackTitle.ifBlank { tid }, artists = "", durationMs = 0L)
                                            }
                                        if (tr != null) onOpenTrackComments(tr)
                                        else onOpenFriendProfile(item.fromUid, item.fromDisplayName, item.fromHandle)
                                    }
                                    "room_invite" -> item.roomCode?.takeIf { it.isNotBlank() }?.let(onJoinRoom)
                                    else -> onOpenFriendProfile(item.fromUid, item.fromDisplayName, item.fromHandle)
                                }
                            },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            FriendInitialsAvatar(
                                displayName = item.fromDisplayName,
                                avatarUrl = item.fromAvatarUrl,
                                isOnline = false,
                                sizeDp = 38,
                                onClick = { onOpenFriendProfile(item.fromUid, item.fromDisplayName, item.fromHandle) },
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = item.fromDisplayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    val timeTxt = formatChatTimestamp(item.createdAtMs)
                                    if (timeTxt.isNotBlank()) {
                                        Text(
                                            text = timeTxt,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
