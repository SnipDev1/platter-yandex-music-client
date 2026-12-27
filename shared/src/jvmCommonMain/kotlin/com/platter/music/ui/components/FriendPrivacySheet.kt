package com.platter.music.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.platter.music.data.api.FriendPrivacySettings
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.glassSheetScrimColor
import com.platter.music.ui.theme.liquidGlass
import kotlinx.coroutines.launch

@Composable
fun FriendPrivacySettingsContent(
    privacy: FriendPrivacySettings,
    userCrates: List<Crate>,
    accountUid: Long?,
    onUpdatePrivacy: (FriendPrivacySettings) -> Unit,
    onToggleHiddenPlaylist: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    var playlistsExpanded by remember { mutableStateOf(false) }

    val hideablePlaylists = remember(userCrates, accountUid) {
        buildList {
            userCrates.firstOrNull { it.type == CrateType.LIKES }?.let { likes ->
                add(3 to strings.crateTitle(likes))
            } ?: add(3 to strings.likesTitle)
            userCrates.forEach { c ->
                val kind = c.kind ?: return@forEach
                val owner = c.ownerUid ?: accountUid
                if (c.type == CrateType.USER_PLAYLIST && kind > 0 && (accountUid == null || owner == accountUid)) {
                    add(kind to strings.crateTitle(c))
                }
            }
        }.distinctBy { it.first }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PrivacyToggleRow(
            label = strings.friendsPrivacyShowNowPlaying,
            checked = privacy.showNowPlaying,
            onCheckedChange = { onUpdatePrivacy(privacy.copy(showNowPlaying = it)) },
        )
        PrivacyToggleRow(
            label = strings.friendsPrivacyShowStats,
            checked = privacy.showStats,
            onCheckedChange = { onUpdatePrivacy(privacy.copy(showStats = it)) },
        )
        PrivacyToggleRow(
            label = strings.friendsPrivacyShowPlaylists,
            checked = privacy.showPlaylists,
            onCheckedChange = { onUpdatePrivacy(privacy.copy(showPlaylists = it)) },
        )
        PrivacyToggleRow(
            label = strings.friendsPrivacyAllowWave,
            checked = privacy.allowWave,
            onCheckedChange = { onUpdatePrivacy(privacy.copy(allowWave = it)) },
        )
        PrivacyToggleRow(
            label = strings.friendsPrivacyAllowRoomInvites,
            checked = privacy.allowRoomInvites,
            onCheckedChange = { onUpdatePrivacy(privacy.copy(allowRoomInvites = it)) },
        )
        PrivacyToggleRow(
            label = strings.friendsPrivacySearchable,
            checked = privacy.searchableByHandle,
            onCheckedChange = { onUpdatePrivacy(privacy.copy(searchableByHandle = it)) },
        )

        if (hideablePlaylists.isNotEmpty()) {
            HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.22f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { playlistsExpanded = !playlistsExpanded }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val hiddenCount = privacy.hiddenPlaylistKinds.count { k -> hideablePlaylists.any { it.first == k } }
                Text(
                    text = if (hiddenCount > 0) {
                        "${strings.friendsHiddenPlaylistsTitle} ($hiddenCount)"
                    } else {
                        strings.friendsHiddenPlaylistsTitle
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (playlistsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            AnimatedVisibility(
                visible = playlistsExpanded,
                enter = PlatterMotion.ExpandEnter,
                exit = PlatterMotion.ExpandExit,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    hideablePlaylists.forEach { (kind, title) ->
                        val isHidden = kind in privacy.hiddenPlaylistKinds
                        PrivacyToggleRow(
                            label = title,
                            checked = isHidden,
                            onCheckedChange = { onToggleHiddenPlaylist(kind) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
fun FriendPrivacySheet(
    privacy: FriendPrivacySettings,
    userCrates: List<Crate>,
    accountUid: Long?,
    glassTint: Color = Color.Transparent,
    onUpdatePrivacy: (FriendPrivacySettings) -> Unit,
    onToggleHiddenPlaylist: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val scope = rememberCoroutineScope()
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
        val maxSheetH = (maxHeight * 0.82f).coerceAtLeast(320.dp)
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
                .widthIn(max = 560.dp)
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
                        Box(
                            modifier = Modifier
                                .width(36.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(colorScheme.outline.copy(alpha = 0.6f)),
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(scrollState)
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = colorScheme.primary.copy(alpha = 0.18f),
                                modifier = Modifier.size(36.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            Text(
                                text = strings.friendsPrivacyTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = cardBg,
                            border = BorderStroke(1.dp, cardBorder),
                        ) {
                            FriendPrivacySettingsContent(
                                privacy = privacy,
                                userCrates = userCrates,
                                accountUid = accountUid,
                                onUpdatePrivacy = onUpdatePrivacy,
                                onToggleHiddenPlaylist = onToggleHiddenPlaylist,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}
