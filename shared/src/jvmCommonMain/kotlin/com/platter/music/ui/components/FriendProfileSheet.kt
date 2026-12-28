package com.platter.music.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.Track
import com.platter.music.domain.model.formatYandexCoverUrl
import com.platter.music.playback.FriendLoadedProfile
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.ui.components.platterJellyOverscroll
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.glassSheetScrimColor
import com.platter.music.ui.theme.liquidGlass
import kotlinx.coroutines.launch

internal val FRIEND_REACTION_EMOJIS = listOf(
    "🔥", "❤️", "🤯", "🎧", "⚡", "✨",
    "👏", "😭", "🤘", "💎", "😂", "😮",
    "🎉", "👍", "👎", "🙏", "🥳", "💜",
)

@Composable
internal fun FriendInitialsAvatar(
    displayName: String,
    avatarUrl: String?,
    isOnline: Boolean,
    sizeDp: Int = 46,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val formattedUrl = remember(avatarUrl) {
        val raw = avatarUrl?.trim().takeIf { !it.isNullOrEmpty() } ?: return@remember null
        if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
            raw
        } else {
            formatYandexCoverUrl(raw, 200)
        }
    }
    val initial = remember(displayName) {
        displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    }
    val innerAvatarModifier = Modifier
        .fillMaxSize()
        .clip(CircleShape)
        .background(colorScheme.primary.copy(alpha = if (deckColors.isDark) 0.22f else 0.16f))
        .border(
            1.4.dp,
            if (isOnline) colorScheme.primary else Color.White.copy(alpha = if (deckColors.isDark) 0.24f else 0.72f),
            CircleShape,
        )
        .let { base -> if (onClick != null) base.clickable(onClick = onClick) else base }
    Box(modifier = modifier.size(sizeDp.dp)) {
        Box(
            modifier = innerAvatarModifier,
            contentAlignment = Alignment.Center,
        ) {
            if (formattedUrl != null) {
                AsyncImage(
                    model = formattedUrl,
                    contentDescription = displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = initial,
                    fontSize = (sizeDp * 0.40f).sp,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.primary,
                )
            }
        }
        if (isOnline) {
            val dotSizeDp = (sizeDp * 0.26f).coerceIn(10f, 14f)
            val edgeOffset = if (sizeDp >= 56) 1.dp else 2.dp
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = edgeOffset, y = edgeOffset)
                    .size(dotSizeDp.dp)
                    .clip(CircleShape)
                    .background(colorScheme.primary)
                    .border(1.8.dp, if (deckColors.isDark) Color(0xFF10131C) else Color.White, CircleShape),
            )
        }
    }
}

@Composable
fun FriendProfileSheet(
    friendUid: Long,
    fallbackName: String,
    fallbackHandle: String?,
    activeRoomCode: String?,
    glassTint: Color = Color.Transparent,
    onLoadProfile: suspend (Long) -> Result<FriendLoadedProfile>,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onPlayFriendWave: (seeds: List<String>, title: String) -> Unit,
    onOpenArtist: (Long, String) -> Unit,
    onOpenPlaylist: (Crate) -> Unit,
    onJoinRoom: suspend (String) -> Result<Any>,
    onInviteToRoom: suspend (friendUid: Long) -> Result<Unit>,
    onOpenChat: (suspend (friendUid: Long) -> Result<Any>)? = null,
    onSendReaction: suspend (friendUid: Long, emoji: String, trackId: String?, trackTitle: String) -> Result<Unit>,
    onRemoveFriend: suspend (Long) -> Result<Unit>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val scope = rememberCoroutineScope()

    var loaded by remember(friendUid) { mutableStateOf<FriendLoadedProfile?>(null) }
    var isLoading by remember(friendUid) { mutableStateOf(true) }
    var loadError by remember(friendUid) { mutableStateOf<String?>(null) }
    var statusNotice by remember { mutableStateOf<String?>(null) }
    var confirmRemove by remember { mutableStateOf(false) }

    LaunchedEffect(friendUid) {
        isLoading = true
        loadError = null
        val res = onLoadProfile(friendUid)
        isLoading = false
        res.onSuccess { loaded = it }.onFailure { loadError = it.localizedMessage ?: strings.syncFailedMsg }
    }

    val scrollState = rememberScrollState()
    val sheetProgress = remember { Animatable(0f) }
    var isExiting by remember { mutableStateOf(false) }
    val swipeState = rememberVerticalSheetSwipeState(
        isAtTop = { scrollState.value == 0 },
        isScrollInProgress = { scrollState.isScrollInProgress },
        onDismiss = onDismiss,
    )
    val triggerDismiss: () -> Unit = {
        if (!isExiting && !swipeState.isDismissing) {
            isExiting = true
            scope.launch {
                sheetProgress.animateTo(0f, PlatterMotion.CloseSpring)
                onDismiss()
            }
        }
    }
    LaunchedEffect(Unit) {
        sheetProgress.animateTo(1f, PlatterMotion.OpenSpring)
    }
    PlatformBackHandler(onBack = triggerDismiss)

    val cardBg = if (deckColors.isDark) Color.White.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.44f)
    val cardBorder = if (deckColors.isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.56f)
    val effectiveTint = if (glassTint != Color.Transparent) glassTint else colorScheme.primary
    val islandShape = RoundedCornerShape(24.dp)
    val baseScrim = glassSheetScrimColor(deckColors.isDark)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxSheetH = (maxHeight * 0.86f).coerceAtLeast(360.dp)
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
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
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
                                SheetHandleOrDesktopClose(
                                    onDismiss = { triggerDismiss() },
                                    handleColor = colorScheme.outline.copy(alpha = 0.6f),
                                    handleWidth = 36.dp,
                                )
                    }

                    val profile = loaded?.profile
                    val displayName = profile?.displayName?.ifBlank { null } ?: fallbackName
                    val handle = profile?.handle ?: fallbackHandle
                    val isOnline = profile?.isOnline == true

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .platterJellyOverscroll(allowStartBounce = LocalPlatformUiActions.current.isDesktop, allowEndBounce = true)
                            .verticalScroll(scrollState)
                            .padding(horizontal = 18.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        // Profile Header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            FriendInitialsAvatar(
                                displayName = displayName,
                                avatarUrl = profile?.avatarUrl,
                                isOnline = isOnline,
                                sizeDp = 58,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = displayName,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val subParts = buildList {
                                    if (!handle.isNullOrBlank()) add("@$handle")
                                    add(if (isOnline) strings.friendsOnlineLabel else strings.friendsOfflineLabel)
                                }
                                Text(
                                    text = subParts.joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isOnline) colorScheme.primary else colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { confirmRemove = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = strings.friendsRemoveCta,
                                    tint = colorScheme.error.copy(alpha = 0.85f),
                                )
                            }
                        }

                        statusNotice?.let { note ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colorScheme.primary.copy(alpha = 0.16f),
                            ) {
                                Text(
                                    text = note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colorScheme.primary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                        }

                        if (isLoading && loaded == null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(color = colorScheme.primary)
                            }
                        } else if (loadError != null && loaded == null) {
                            Text(
                                text = loadError.orEmpty(),
                                color = colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        } else if (profile != null) {
                            // Live Now Playing card
                            profile.nowPlaying?.let { np ->
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = cardBg,
                                    border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.35f)),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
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
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            val npCover = formatYandexCoverUrl(np.coverUri, 120)
                                            Box(
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(colorScheme.surfaceVariant),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (npCover != null) {
                                                    AsyncImage(
                                                        model = npCover,
                                                        contentDescription = np.title,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize(),
                                                    )
                                                } else {
                                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = (if (np.paused) strings.friendsLastTrackPrefix else strings.friendsLiveNowPrefix) + np.title,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (np.artists.isNotBlank()) {
                                                    Text(
                                                        text = np.artists,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                                tint = colorScheme.primary,
                                            )
                                        }

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            FRIEND_REACTION_EMOJIS.forEach { emoji ->
                                                Surface(
                                                    shape = CircleShape,
                                                    color = colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                                    modifier = Modifier
                                                        .clip(CircleShape)
                                                        .clickable {
                                                            scope.launch {
                                                                val res = onSendReaction(friendUid, emoji, np.trackId, np.title)
                                                                res.onFailure { err ->
                                                                    statusNotice = err.localizedMessage ?: strings.reactionFailedMsg
                                                                }
                                                            }
                                                        },
                                                ) {
                                                    Text(
                                                        text = emoji,
                                                        fontSize = 15.sp,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Primary actions: Friend's Wave & Room Join / Invite
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (profile.canPlayWave) {
                                    Button(
                                        onClick = {
                                            val seeds = profile.waveSeeds.ifEmpty { listOf("playlist:${friendUid}_3") }
                                            onPlayFriendWave(seeds, "${strings.friendWavePrefix}$displayName")
                                            triggerDismiss()
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.GraphicEq,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = strings.friendsWaveCta,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (onOpenChat != null) {
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                val res = onOpenChat(friendUid)
                                                if (res.isSuccess) triggerDismiss()
                                            }
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ChatBubbleOutline,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = strings.writeMessageAction,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (profile.activeRoomCode != null) {
                                    OutlinedButton(
                                        onClick = {
                                            val code = profile.activeRoomCode
                                            scope.launch {
                                                val res = onJoinRoom(code)
                                                if (res.isSuccess) triggerDismiss()
                                            }
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Groups,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = strings.friendsJoinRoomCta,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                } else if (profile.canInviteRoom) {
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                val res = onInviteToRoom(friendUid)
                                                statusNotice = if (res.isSuccess) {
                                                    strings.friendsInviteSentMsg
                                                } else {
                                                    res.exceptionOrNull()?.localizedMessage ?: strings.syncFailedMsg
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Groups,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = strings.friendsInviteRoomCta,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }

                            // Taste match & stats
                            if (profile.canSeeStats) {
                                profile.tasteMatchPercent?.let { pct ->
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = cardBg,
                                        border = BorderStroke(1.dp, cardBorder),
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = strings.friendsTasteMatchLabel(pct),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colorScheme.primary,
                                                )
                                                if (profile.totalPlays > 0) {
                                                    Text(
                                                        text = "${profile.totalPlays} ♪",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }
                                            if (profile.commonArtists.isNotEmpty()) {
                                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    items(profile.commonArtists, key = { it.artistId }) { artist ->
                                                        Surface(
                                                            shape = CircleShape,
                                                            color = colorScheme.primary.copy(alpha = 0.14f),
                                                            modifier = Modifier
                                                                .clip(CircleShape)
                                                                .clickable {
                                                                    onOpenArtist(artist.artistId, artist.name)
                                                                    triggerDismiss()
                                                                },
                                                        ) {
                                                            Text(
                                                                text = artist.name,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = colorScheme.primary,
                                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Top Artists
                                if (profile.topArtists.isNotEmpty()) {
                                    Text(
                                        text = strings.friendsTopArtistsSection,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        contentPadding = PaddingValues(vertical = 2.dp),
                                    ) {
                                        items(profile.topArtists, key = { it.artistId }) { artist ->
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier
                                                    .width(72.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable {
                                                        onOpenArtist(artist.artistId, artist.name)
                                                        triggerDismiss()
                                                    }
                                                    .padding(4.dp),
                                            ) {
                                                val artUrl = formatYandexCoverUrl(artist.coverUri, 150)
                                                Box(
                                                    modifier = Modifier
                                                        .size(54.dp)
                                                        .clip(CircleShape)
                                                        .background(colorScheme.surfaceVariant),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    if (artUrl != null) {
                                                        AsyncImage(
                                                            model = artUrl,
                                                            contentDescription = artist.name,
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.fillMaxSize(),
                                                        )
                                                    } else {
                                                        Icon(Icons.Rounded.Person, contentDescription = null)
                                                    }
                                                }
                                                Spacer(Modifier.height(4.dp))
                                                Text(
                                                    text = artist.name,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }

                                // Top Tracks
                                val topTracks = loaded?.hydratedTopTracks.orEmpty()
                                var showAllTopTracks by remember(friendUid) { mutableStateOf(false) }
                                if (topTracks.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = strings.friendsTopTracksSection,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        if (topTracks.size > 5) {
                                            TextButton(
                                                onClick = { showAllTopTracks = !showAllTopTracks },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            ) {
                                                Text(
                                                    text = if (showAllTopTracks) strings.showLessLabel else "${strings.allCountPrefix} (${topTracks.size})",
                                                    style = MaterialTheme.typography.labelMedium,
                                                )
                                            }
                                        }
                                    }
                                    val visibleTracks = if (showAllTopTracks) topTracks else topTracks.take(5)
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        visibleTracks.forEach { tr ->
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = cardBg,
                                                border = BorderStroke(0.8.dp, cardBorder),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable { onPlayTrack(tr, topTracks) },
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                ) {
                                                    VinylTrackCover(
                                                        coverUrl = tr.coverUrl(150),
                                                        size = 42.dp,
                                                        isActive = false,
                                                        isPopular = tr.isPopular,
                                                        isPersonalTop = false,
                                                        playCount = 0,
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = tr.title,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            fontWeight = FontWeight.Medium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        val metaLine = buildString {
                                                            tr.year?.takeIf { it > 0 }?.let { append(it) }
                                                            if (tr.durationMs > 0L) {
                                                                if (isNotEmpty()) append(" · ")
                                                                append(com.platter.music.ui.theme.formatDurationMs(tr.durationMs))
                                                            }
                                                            if (tr.artists.isNotBlank()) {
                                                                if (isNotEmpty()) append(" · ")
                                                                append(tr.artists)
                                                            }
                                                        }
                                                        if (metaLine.isNotBlank()) {
                                                            Text(
                                                                text = metaLine,
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = colorScheme.onSurfaceVariant,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                        }
                                                    }
                                                    val friendPlays = loaded?.friendTrackPlays?.get(tr.id) ?: 0
                                                    if (friendPlays > 0) {
                                                        Text(
                                                            text = "$friendPlays ♪",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = colorScheme.primary,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Top Albums
                                val topAlbums = loaded?.hydratedTopAlbums.orEmpty()
                                var showAllTopAlbums by remember(friendUid) { mutableStateOf(false) }
                                if (topAlbums.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = strings.friendsTopAlbumsSection,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        if (topAlbums.size > 5) {
                                            TextButton(
                                                onClick = { showAllTopAlbums = !showAllTopAlbums },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            ) {
                                                Text(
                                                    text = if (showAllTopAlbums) strings.showLessLabel else "${strings.allCountPrefix} (${topAlbums.size})",
                                                    style = MaterialTheme.typography.labelMedium,
                                                )
                                            }
                                        }
                                    }
                                    val visibleAlbums = if (showAllTopAlbums) topAlbums else topAlbums.take(5)
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        visibleAlbums.forEach { alb ->
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = cardBg,
                                                border = BorderStroke(0.8.dp, cardBorder),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                ) {
                                                    val cov = formatYandexCoverUrl(alb.coverUri, 120)
                                                    Box(
                                                        modifier = Modifier
                                                            .size(38.dp)
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(colorScheme.surfaceVariant),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        if (cov != null) {
                                                            AsyncImage(
                                                                model = cov,
                                                                contentDescription = alb.title,
                                                                contentScale = ContentScale.Crop,
                                                                modifier = Modifier.fillMaxSize(),
                                                            )
                                                        } else {
                                                            Icon(Icons.Rounded.Album, contentDescription = null)
                                                        }
                                                    }
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = alb.title,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                            fontWeight = FontWeight.Medium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        if (alb.artistLine.isNotBlank()) {
                                                            Text(
                                                                text = alb.artistLine,
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = colorScheme.onSurfaceVariant,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                            )
                                                        }
                                                    }
                                                    if (alb.plays > 0) {
                                                        Text(
                                                            text = "${alb.plays} ♪",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = colorScheme.primary,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = cardBg,
                                    border = BorderStroke(1.dp, cardBorder),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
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
                                            text = strings.friendsHiddenStatsNotice,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }

                            // Friend's Playlists
                            if (profile.canSeePlaylists) {
                                val backendCrates = remember(profile.playlists) {
                                    profile.playlists.map { pl ->
                                        Crate(
                                            id = if (pl.isLikes || pl.kind == 3) {
                                                "friend_likes_${pl.ownerUid}"
                                            } else {
                                                "friend_pl_${pl.ownerUid}_${pl.kind}"
                                            },
                                            type = CrateType.USER_PLAYLIST,
                                            title = pl.title,
                                            coverUri = pl.coverUri,
                                            trackCount = pl.trackCount,
                                            ownerUid = pl.ownerUid,
                                            kind = pl.kind,
                                        )
                                    }
                                }
                                val playlistsToShow = if (backendCrates.isNotEmpty()) {
                                    backendCrates
                                } else {
                                    loaded?.supplementalPlaylists.orEmpty()
                                }
                                if (playlistsToShow.isNotEmpty()) {
                                    Text(
                                        text = strings.friendsPlaylistsSection,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        contentPadding = PaddingValues(vertical = 2.dp),
                                    ) {
                                        items(playlistsToShow, key = { it.id }) { pl ->
                                            Surface(
                                                shape = RoundedCornerShape(16.dp),
                                                color = cardBg,
                                                border = BorderStroke(1.dp, cardBorder),
                                                modifier = Modifier
                                                    .width(142.dp)
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .clickable {
                                                        onOpenPlaylist(pl)
                                                        triggerDismiss()
                                                    },
                                            ) {
                                                Column(modifier = Modifier.padding(10.dp)) {
                                                    val cov = pl.coverUrl(200)
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(110.dp)
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(colorScheme.surfaceVariant),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        if (cov != null) {
                                                            AsyncImage(
                                                                model = cov,
                                                                contentDescription = pl.title,
                                                                contentScale = ContentScale.Crop,
                                                                modifier = Modifier.fillMaxSize(),
                                                            )
                                                        } else {
                                                            Icon(
                                                                imageVector = Icons.Rounded.LibraryMusic,
                                                                contentDescription = null,
                                                                tint = colorScheme.primary,
                                                            )
                                                        }
                                                    }
                                                    Spacer(Modifier.height(6.dp))
                                                    Text(
                                                        text = pl.title,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    if (pl.trackCount > 0) {
                                                        Text(
                                                            text = strings.formatTrackCount(pl.trackCount),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    }

    if (confirmRemove) {
        val shownName = loaded?.profile?.displayName?.ifBlank { null } ?: fallbackName
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text(strings.friendsRemoveConfirmTitle(shownName)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmRemove = false
                        scope.launch {
                            val res = onRemoveFriend(friendUid)
                            if (res.isSuccess) triggerDismiss()
                        }
                    },
                ) {
                    Text(strings.delete, color = colorScheme.error)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { confirmRemove = false }) {
                    Text(strings.cancel)
                }
            },
        )
    }
}
