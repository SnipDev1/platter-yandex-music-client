package com.platter.music.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddToQueue
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.platter.music.data.api.FriendSummaryDto
import com.platter.music.data.api.FriendsLinkRules
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.formatYandexCoverUrl
import com.platter.music.playback.FriendsUiState
import com.platter.music.playback.ListeningRoomState
import com.platter.music.playback.ParticipantPermissionOverrides
import com.platter.music.playback.RoomPermissions
import com.platter.music.playback.RoomSyncRules
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.glassSheetScrimColor
import com.platter.music.ui.theme.liquidGlass
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SocialHubSheet(
    initialTab: Int = 0, // 0 = Friends, 1 = Room
    friendsState: FriendsUiState,
    prefilledFriendCode: String? = null,
    roomState: ListeningRoomState,
    prefilledRoomJoinCode: String? = null,
    glassTint: Color = Color.Transparent,
    onRefreshFriends: suspend () -> Result<Unit>,
    onSearchFriends: suspend (String) -> Result<Any>,
    onSendFriendRequest: suspend (targetUid: Long?, query: String?) -> Result<String>,
    onAcceptFriendRequest: suspend (Long) -> Result<Unit>,
    onDeclineFriendRequest: suspend (Long) -> Result<Unit>,
    onUpdateMyProfile: suspend (displayName: String?, handle: String?) -> Result<Any>,
    onMarkInboxRead: suspend () -> Unit,
    onOpenFriendProfile: (FriendSummaryDto) -> Unit,
    onOpenFriendPrivacy: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onEnqueueTrack: (Track) -> Unit,
    onSendReaction: suspend (friendUid: Long, emoji: String, trackId: String?, trackTitle: String) -> Result<Unit>,
    onCreateRoom: suspend (RoomPermissions) -> Result<ListeningRoomState>,
    onJoinRoom: suspend (String) -> Result<ListeningRoomState>,
    onLeaveOrCloseRoom: () -> Unit,
    onTransferHost: (String) -> Unit,
    onUpdateGuestPermissions: (RoomPermissions) -> Unit,
    onUpdateParticipantPermissions: (String, ParticipantPermissionOverrides) -> Unit,
    onUpdateNickname: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember(initialTab, prefilledFriendCode, prefilledRoomJoinCode) {
        mutableIntStateOf(
            when {
                !prefilledFriendCode.isNullOrBlank() -> 0
                !prefilledRoomJoinCode.isNullOrBlank() -> 1
                else -> initialTab.coerceIn(0, 1)
            },
        )
    }

    val scrollState = rememberScrollState()
    val roomScrollState = rememberScrollState()
    val sheetProgress = remember { Animatable(0f) }
    var isExiting by remember { mutableStateOf(false) }
    val swipeState = rememberVerticalSheetSwipeState(
        isAtTop = {
            if (selectedTab == 0) scrollState.value == 0 else roomScrollState.value == 0
        },
        isScrollInProgress = {
            if (selectedTab == 0) scrollState.isScrollInProgress else roomScrollState.isScrollInProgress
        },
        onDismiss = onDismiss,
    )
    val triggerDismiss: () -> Unit = {
        if (!isExiting && !swipeState.isDismissing) {
            isExiting = true
            scope.launch {
                sheetProgress.animateTo(0f, tween(200, easing = FastOutSlowInEasing))
                onDismiss()
            }
        }
    }
    LaunchedEffect(Unit) {
        sheetProgress.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 360f))
    }
    LaunchedEffect(selectedTab) {
        if (selectedTab == 0) {
            onRefreshFriends()
            if (friendsState.unreadInboxCount > 0) {
                onMarkInboxRead()
            }
        }
    }
    PlatformBackHandler(onBack = triggerDismiss)

    val cardBg = if (deckColors.isDark) Color.White.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.44f)
    val cardBorder = if (deckColors.isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.56f)
    val effectiveTint = if (glassTint != Color.Transparent) glassTint else colorScheme.primary
    val islandShape = RoundedCornerShape(24.dp)
    val baseScrim = glassSheetScrimColor(deckColors.isDark)

    var searchQuery by remember(prefilledFriendCode) { mutableStateOf(prefilledFriendCode.orEmpty()) }
    var friendStatusMsg by remember { mutableStateOf<String?>(null) }
    var friendErrorMsg by remember { mutableStateOf<String?>(null) }
    var copiedInvite by remember { mutableStateOf(false) }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showMyQrDialog by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var isBusyFriendAction by remember { mutableStateOf(false) }

    LaunchedEffect(copiedInvite) {
        if (copiedInvite) {
            delay(1_800L)
            copiedInvite = false
        }
    }

    fun submitAddOrSearch(raw: String) {
        val q = raw.trim()
        if (q.isEmpty() || isBusyFriendAction) return
        friendErrorMsg = null
        friendStatusMsg = null
        val parsedCode = FriendsLinkRules.parseFriendCodeInput(q)
        if (parsedCode != null) {
            isBusyFriendAction = true
            scope.launch {
                val res = onSendFriendRequest(null, parsedCode)
                isBusyFriendAction = false
                res.onSuccess { status ->
                    searchQuery = ""
                    friendStatusMsg = if (status == "accepted") strings.friendsAcceptedStatus else strings.friendsRequestedStatus
                }.onFailure {
                    friendErrorMsg = strings.friendUserNotFoundMsg
                }
            }
        } else {
            scope.launch {
                onSearchFriends(q)
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxSheetH = (maxHeight * 0.88f).coerceAtLeast(360.dp)
        val slideHeightPx = with(LocalDensity.current) { maxSheetH.toPx().coerceAtLeast(1f) }
        val openFraction = {
            val dragFrac = (swipeState.dragOffsetY.value / slideHeightPx).coerceIn(0f, 1f)
            (sheetProgress.value * (1f - dragFrac)).coerceIn(0f, 1f)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(baseScrim.copy(alpha = baseScrim.alpha * 0.65f * openFraction()))
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = triggerDismiss,
                ),
        )

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .imePadding()
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                .fillMaxWidth()
                .widthIn(max = 580.dp)
                .heightIn(max = maxSheetH)
                .nestedScroll(swipeState.nestedScrollConnection)
                .onSizeChanged { swipeState.sheetHeightPx = it.height.toFloat() },
        ) {
            Surface(
                shape = islandShape,
                color = Color.Transparent,
                contentColor = colorScheme.onSurface,
                shadowElevation = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val f = sheetProgress.value.coerceIn(0f, 1f)
                        translationY = (1f - f) * slideHeightPx + swipeState.dragOffsetY.value.coerceAtLeast(0f)
                        alpha = f
                    }
                    .liquidGlass(
                        cornerRadius = 24.dp,
                        isDark = deckColors.isDark,
                        tint = effectiveTint,
                        strong = true,
                        useContentBackdrop = true,
                        blurRadius = 12.dp,
                        refractionThickness = 16.dp,
                        dispersion = 4.4f,
                        glareFactor = 0.16f,
                        fresnelFactor = 0.06f,
                        shapeOverride = islandShape,
                        translationOffsetProvider = {
                            val f = sheetProgress.value.coerceIn(0f, 1f)
                            Offset(0f, (1f - f) * slideHeightPx + swipeState.dragOffsetY.value.coerceAtLeast(0f))
                        },
                        backdropMinIntervalMs = 50L,
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(swipeState.handleDragModifier)
                            .padding(top = 10.dp, bottom = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(36.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(colorScheme.outline.copy(alpha = 0.6f)),
                        )
                    }

                    // Unified Friends | Room segmented tab pill
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 6.dp)
                            .clip(CircleShape)
                            .background(cardBg)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        @Composable
                        fun TabPill(
                            index: Int,
                            label: String,
                            badgeCount: Int = 0,
                            activeDot: Boolean = false,
                        ) {
                            val selected = selectedTab == index
                            Surface(
                                shape = CircleShape,
                                color = if (selected) colorScheme.primary else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .clickable { selectedTab = index },
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) colorScheme.onPrimary else colorScheme.onSurface,
                                    )
                                    if (badgeCount > 0) {
                                        Surface(
                                            shape = CircleShape,
                                            color = if (selected) colorScheme.onPrimary.copy(alpha = 0.22f) else colorScheme.primary,
                                        ) {
                                            Text(
                                                text = badgeCount.toString(),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (selected) colorScheme.onPrimary else colorScheme.onPrimary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                            )
                                        }
                                    } else if (activeDot) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(if (selected) colorScheme.onPrimary else Color(0xFF4CD964)),
                                        )
                                    }
                                }
                            }
                        }

                        TabPill(
                            index = 0,
                            label = strings.socialHubFriendsTab,
                            badgeCount = friendsState.badgeCount,
                        )
                        TabPill(
                            index = 1,
                            label = strings.socialHubRoomTab,
                            activeDot = roomState.isActive,
                        )
                    }

                    if (selectedTab == 1) {
                        ListeningRoomSheetBody(
                            roomState = roomState,
                            prefilledJoinCode = prefilledRoomJoinCode,
                            scrollState = roomScrollState,
                            cardBg = cardBg,
                            cardBorder = cardBorder,
                            onCreateRoom = onCreateRoom,
                            onJoinRoom = onJoinRoom,
                            onLeaveOrCloseRoom = onLeaveOrCloseRoom,
                            onTransferHost = onTransferHost,
                            onUpdateGuestPermissions = onUpdateGuestPermissions,
                            onUpdateParticipantPermissions = onUpdateParticipantPermissions,
                            onUpdateNickname = onUpdateNickname,
                            onDismiss = triggerDismiss,
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(scrollState)
                                .padding(horizontal = 18.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            val me = friendsState.me
                            // My Profile & Invite Card
                            if (me != null) {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = cardBg,
                                    border = BorderStroke(1.dp, cardBorder),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            FriendInitialsAvatar(
                                                displayName = me.displayName,
                                                avatarUrl = me.avatarUrl,
                                                isOnline = true,
                                                sizeDp = 42,
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = me.displayName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = buildString {
                                                        if (!me.handle.isNullOrBlank()) append("@${me.handle} · ")
                                                        append(me.friendCode)
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontFamily = FontFamily.Monospace,
                                                    color = colorScheme.primary,
                                                )
                                            }
                                            IconButton(onClick = { showEditProfileDialog = true }) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Edit,
                                                    contentDescription = strings.friendsEditProfileTitle,
                                                    modifier = Modifier.size(19.dp),
                                                )
                                            }
                                            IconButton(onClick = onOpenFriendPrivacy) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Lock,
                                                    contentDescription = strings.friendsPrivacyTitle,
                                                    modifier = Modifier.size(19.dp),
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    val url = me.shareUrl.ifBlank { me.deepLink }
                                                    uiActions.copyToClipboard("Platter Friend Invite", url)
                                                    copiedInvite = true
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Icon(
                                                    imageVector = if (copiedInvite) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Spacer(Modifier.width(5.dp))
                                                Text(
                                                    text = if (copiedInvite) strings.friendsInviteLinkCopiedMsg else strings.roomCopyCodeAction,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            IconButton(
                                                onClick = { showMyQrDialog = true },
                                            ) {
                                                Icon(Icons.Rounded.QrCode2, contentDescription = strings.roomShowQrAction)
                                            }
                                            IconButton(
                                                onClick = {
                                                    val url = me.shareUrl.ifBlank { me.deepLink }
                                                    uiActions.shareText(
                                                        title = me.displayName,
                                                        text = "${me.displayName} — Platter\n$url",
                                                    )
                                                },
                                            ) {
                                                Icon(Icons.Rounded.Share, contentDescription = strings.roomShareInviteAction)
                                            }
                                        }
                                    }
                                }
                            }

                            // Add / Search friend input
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = cardBg,
                                border = BorderStroke(1.dp, cardBorder),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        OutlinedTextField(
                                            value = searchQuery,
                                            onValueChange = { next ->
                                                searchQuery = next
                                                friendErrorMsg = null
                                                if (next.trim().length >= 2 && FriendsLinkRules.parseFriendCodeInput(next) == null) {
                                                    scope.launch { onSearchFriends(next.trim()) }
                                                }
                                            },
                                            placeholder = { Text(strings.friendsAddPlaceholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            singleLine = true,
                                            modifier = Modifier
                                                .weight(1f)
                                                .trackTextInputFocus(),
                                        )
                                        IconButton(onClick = { showQrScanner = true }) {
                                            Icon(Icons.Rounded.QrCodeScanner, contentDescription = strings.roomScanQrAction)
                                        }
                                        IconButton(
                                            enabled = searchQuery.isNotBlank() && !isBusyFriendAction,
                                            onClick = { submitAddOrSearch(searchQuery) },
                                        ) {
                                            if (isBusyFriendAction || friendsState.isSearching) {
                                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                            } else {
                                                Icon(Icons.Rounded.Search, contentDescription = strings.friendsAddAction)
                                            }
                                        }
                                    }

                                    friendStatusMsg?.let { msg ->
                                        Text(text = msg, style = MaterialTheme.typography.bodySmall, color = colorScheme.primary)
                                    }
                                    friendErrorMsg?.let { err ->
                                        Text(text = err, style = MaterialTheme.typography.bodySmall, color = colorScheme.error)
                                    }

                                    if (friendsState.searchResults.isNotEmpty() && searchQuery.isNotBlank()) {
                                        friendsState.searchResults.forEach { res ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                FriendInitialsAvatar(
                                                    displayName = res.displayName,
                                                    avatarUrl = res.avatarUrl,
                                                    isOnline = false,
                                                    sizeDp = 36,
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(res.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                                    res.handle?.let { h ->
                                                        Text("@$h", style = MaterialTheme.typography.labelSmall, color = colorScheme.onSurfaceVariant)
                                                    }
                                                }
                                                when (res.relation) {
                                                    "friend" -> Text(strings.friendsAcceptedStatus, style = MaterialTheme.typography.labelSmall, color = colorScheme.primary)
                                                    "outgoing" -> Text(strings.friendsRequestedStatus, style = MaterialTheme.typography.labelSmall, color = colorScheme.onSurfaceVariant)
                                                    "incoming" -> TextButton(onClick = { scope.launch { onAcceptFriendRequest(res.uid) } }) {
                                                        Text(strings.friendsAcceptAction)
                                                    }
                                                    else -> TextButton(onClick = { scope.launch { onSendFriendRequest(res.uid, null) } }) {
                                                        Text(strings.friendsAddAction)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Incoming Requests
                            if (friendsState.incoming.isNotEmpty()) {
                                Text(
                                    text = strings.friendsRequestsIncomingTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                friendsState.incoming.forEach { req ->
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = cardBg,
                                        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.35f)),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            FriendInitialsAvatar(req.displayName, req.avatarUrl, isOnline = false, sizeDp = 38)
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(req.displayName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                req.handle?.let {
                                                    Text("@$it", style = MaterialTheme.typography.labelSmall, color = colorScheme.onSurfaceVariant)
                                                }
                                            }
                                            IconButton(onClick = { scope.launch { onAcceptFriendRequest(req.uid) } }) {
                                                Icon(Icons.Rounded.Check, contentDescription = strings.friendsAcceptAction, tint = Color(0xFF4CD964))
                                            }
                                            IconButton(onClick = { scope.launch { onDeclineFriendRequest(req.uid) } }) {
                                                Icon(Icons.Rounded.Close, contentDescription = strings.cancel, tint = colorScheme.error)
                                            }
                                        }
                                    }
                                }
                            }

                            // Outgoing Requests
                            if (friendsState.outgoing.isNotEmpty()) {
                                Text(
                                    text = strings.friendsRequestsOutgoingTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                friendsState.outgoing.forEach { req ->
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = cardBg,
                                        border = BorderStroke(1.dp, cardBorder),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            FriendInitialsAvatar(req.displayName, req.avatarUrl, isOnline = false, sizeDp = 36)
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(req.displayName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(strings.friendsRequestedStatus, style = MaterialTheme.typography.labelSmall, color = colorScheme.onSurfaceVariant)
                                            }
                                            IconButton(onClick = { scope.launch { onDeclineFriendRequest(req.uid) } }) {
                                                Icon(Icons.Rounded.Close, contentDescription = strings.cancel)
                                            }
                                        }
                                    }
                                }
                            }

                            // Inbox
                            if (friendsState.inbox.isNotEmpty()) {
                                Text(
                                    text = strings.friendsInboxTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                friendsState.inbox.take(10).forEach { item ->
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = cardBg,
                                        border = BorderStroke(1.dp, cardBorder),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            FriendInitialsAvatar(item.fromDisplayName, item.fromAvatarUrl, isOnline = false, sizeDp = 36)
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = item.fromDisplayName,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                when (item.kind) {
                                                    "track_share" -> {
                                                        val trTitle = item.track?.title ?: item.trackTitle
                                                        Text(
                                                            text = "${strings.friendInboxTrackShareLabel}: $trTitle",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        if (item.message.isNotBlank()) {
                                                            Text(
                                                                text = "“${item.message}”",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = colorScheme.onSurfaceVariant,
                                                                maxLines = 2,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                        }
                                                    }
                                                    "reaction" -> {
                                                        val label = strings.friendInboxReactionLabel(item.emoji ?: "🔥")
                                                        Text(
                                                            text = if (item.trackTitle.isNotBlank()) "$label · ${item.trackTitle}" else label,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                    "room_invite" -> {
                                                        Text(
                                                            text = "${strings.friendInboxRoomInviteLabel} (${item.roomCode.orEmpty()})",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = colorScheme.primary,
                                                        )
                                                    }
                                                }
                                            }
                                            if (item.kind == "track_share" && item.track != null) {
                                                val domainTrack = remember(item.track) { item.track.toDomain() }
                                                IconButton(onClick = { onPlayTrack(domainTrack, listOf(domainTrack)) }) {
                                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = colorScheme.primary)
                                                }
                                                IconButton(onClick = { onEnqueueTrack(domainTrack) }) {
                                                    Icon(Icons.Rounded.AddToQueue, contentDescription = strings.addToQueueAction)
                                                }
                                            } else if (item.kind == "room_invite" && !item.roomCode.isNullOrBlank()) {
                                                TextButton(
                                                    onClick = {
                                                        scope.launch {
                                                            val res = onJoinRoom(item.roomCode)
                                                            if (res.isSuccess) selectedTab = 1
                                                        }
                                                    },
                                                ) {
                                                    Text(strings.friendsJoinRoomCta)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Friends List
                            Text(
                                text = "${strings.socialHubFriendsTab} (${friendsState.friends.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (friendsState.isLoading && friendsState.friends.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 20.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(color = colorScheme.primary)
                                }
                            } else if (friendsState.friends.isEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = cardBg,
                                    border = BorderStroke(1.dp, cardBorder),
                                ) {
                                    Text(
                                        text = strings.friendsEmptyHint,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(14.dp),
                                    )
                                }
                            } else {
                                friendsState.friends.forEach { friend ->
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = cardBg,
                                        border = BorderStroke(1.dp, cardBorder),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(18.dp))
                                            .clickable { onOpenFriendProfile(friend) },
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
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
                                                    Text(
                                                        text = friend.displayName,
                                                        style = MaterialTheme.typography.bodyLarge,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    val np = friend.nowPlaying
                                                    if (np != null) {
                                                        val prefix = if (np.paused) strings.friendsLastTrackPrefix else strings.friendsLiveNowPrefix
                                                        Text(
                                                            text = "$prefix${np.title}${if (np.artists.isNotBlank()) " — ${np.artists}" else ""}",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = if (!np.paused && friend.isOnline) colorScheme.primary else colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    } else if (!friend.handle.isNullOrBlank()) {
                                                        Text(
                                                            text = "@${friend.handle}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                }
                                                if (!friend.activeRoomCode.isNullOrBlank()) {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = colorScheme.primary.copy(alpha = 0.16f),
                                                        modifier = Modifier
                                                            .clip(CircleShape)
                                                            .clickable {
                                                                scope.launch {
                                                                    val res = onJoinRoom(friend.activeRoomCode)
                                                                    if (res.isSuccess) selectedTab = 1
                                                                }
                                                            },
                                                    ) {
                                                        Text(
                                                            text = strings.friendsJoinRoomCta,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = colorScheme.primary,
                                                            fontWeight = FontWeight.SemiBold,
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                        )
                                                    }
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                        contentDescription = null,
                                                        tint = colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }

                                            friend.nowPlaying?.let { np ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        listOf("🔥", "❤️", "🎧", "✨").forEach { emoji ->
                                                            Surface(
                                                                shape = CircleShape,
                                                                color = colorScheme.surfaceVariant.copy(alpha = 0.50f),
                                                                modifier = Modifier
                                                                    .clip(CircleShape)
                                                                    .clickable {
                                                                        scope.launch {
                                                                            val res = onSendReaction(friend.uid, emoji, np.trackId, np.title)
                                                                            if (res.isSuccess) {
                                                                                friendStatusMsg = strings.reactionSentMsg(emoji)
                                                                            }
                                                                        }
                                                                    },
                                                            ) {
                                                                Text(
                                                                    text = emoji,
                                                                    fontSize = 13.sp,
                                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                                )
                                                            }
                                                        }
                                                    }
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = colorScheme.primary.copy(alpha = 0.14f),
                                                        modifier = Modifier
                                                            .clip(CircleShape)
                                                            .clickable {
                                                                val tr = Track(
                                                                    id = np.trackId,
                                                                    albumId = np.albumId,
                                                                    title = np.title,
                                                                    artists = np.artists,
                                                                    durationMs = 0L,
                                                                    coverUri = np.coverUri,
                                                                )
                                                                onPlayTrack(tr, listOf(tr))
                                                            },
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.PlayArrow,
                                                            contentDescription = null,
                                                            tint = colorScheme.primary,
                                                            modifier = Modifier
                                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                                                .size(16.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                        }
                    }
                }
            }
        }
    }

    if (showEditProfileDialog) {
        val me = friendsState.me
        var draftName by remember(me?.displayName) { mutableStateOf(me?.displayName.orEmpty()) }
        var draftHandle by remember(me?.handle) { mutableStateOf(me?.handle.orEmpty()) }
        var handleErr by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showEditProfileDialog = false },
            title = { Text(strings.friendsEditProfileTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = { draftName = it.take(60) },
                        label = { Text(strings.friendsDisplayNameLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().trackTextInputFocus(),
                    )
                    OutlinedTextField(
                        value = draftHandle,
                        onValueChange = {
                            draftHandle = it.filter { ch -> ch.isLetterOrDigit() || ch == '_' }.take(24)
                            handleErr = null
                        },
                        label = { Text(strings.friendsHandleLabel) },
                        supportingText = { Text(handleErr ?: strings.friendsHandleHint) },
                        isError = handleErr != null,
                        prefix = { Text("@") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().trackTextInputFocus(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            val res = onUpdateMyProfile(draftName, draftHandle)
                            if (res.isSuccess) {
                                showEditProfileDialog = false
                            } else {
                                handleErr = if (res.exceptionOrNull()?.message?.contains("handle_taken") == true) {
                                    strings.friendsHandleTakenMsg
                                } else {
                                    strings.friendsHandleHint
                                }
                            }
                        }
                    },
                ) {
                    Text(strings.apply)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showEditProfileDialog = false }) {
                    Text(strings.cancel)
                }
            },
        )
    }

    if (showMyQrDialog && friendsState.me != null) {
        val me = friendsState.me
        val qrContent = me.shareUrl.ifBlank { me.deepLink }
        AlertDialog(
            onDismissRequest = { showMyQrDialog = false },
            title = { Text(strings.roomShowQrAction, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    RoomQrCodeCanvas(content = qrContent, modifier = Modifier.size(220.dp))
                    Text(
                        text = me.friendCode,
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showMyQrDialog = false }) {
                    Text(strings.close)
                }
            },
        )
    }

    if (showQrScanner) {
        RoomQrScanDialog(
            onDecoded = { decoded ->
                showQrScanner = false
                val friendCode = FriendsLinkRules.parseFriendCodeInput(decoded)
                val roomCode = RoomSyncRules.parseRoomCodeInput(decoded)
                when {
                    friendCode != null -> {
                        searchQuery = friendCode
                        submitAddOrSearch(friendCode)
                    }
                    roomCode != null -> {
                        selectedTab = 1
                        scope.launch { onJoinRoom(roomCode) }
                    }
                    else -> friendErrorMsg = strings.roomQrNotRecognizedMsg
                }
            },
            onDismiss = { showQrScanner = false },
        )
    }
}
