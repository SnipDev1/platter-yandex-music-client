package com.platter.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.platter.music.playback.ListeningRoomState
import com.platter.music.playback.ParticipantPermissionOverrides
import com.platter.music.playback.RoomConnectionState
import com.platter.music.playback.RoomParticipantUi
import com.platter.music.playback.RoomPermission
import com.platter.music.playback.RoomPermissions
import com.platter.music.playback.RoomPlaybackStatus
import com.platter.music.playback.RoomSyncRules
import com.platter.music.ui.components.trackTextInputFocus
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.glassSheetScrimColor
import com.platter.music.ui.theme.liquidGlass
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ListeningRoomSheet(
    roomState: ListeningRoomState,
    prefilledJoinCode: String? = null,
    glassTint: Color = Color.Transparent,
    onCreateRoom: suspend (guestPermissions: RoomPermissions) -> Result<ListeningRoomState>,
    onJoinRoom: suspend (codeOrLink: String) -> Result<ListeningRoomState>,
    onLeaveOrCloseRoom: () -> Unit,
    onTransferHost: (targetDeviceId: String) -> Unit,
    onUpdateGuestPermissions: (permissions: RoomPermissions) -> Unit,
    onUpdateParticipantPermissions: (targetDeviceId: String, overrides: ParticipantPermissionOverrides) -> Unit,
    onUpdateNickname: (nickname: String) -> Unit,
    onDismiss: () -> Unit,
    onOpenUserProfile: ((uid: Long, displayName: String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val scope = rememberCoroutineScope()

    val cardBg = if (deckColors.isDark) {
        Color.White.copy(alpha = 0.07f)
    } else {
        Color.White.copy(alpha = 0.44f)
    }
    val cardBorder = if (deckColors.isDark) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color.White.copy(alpha = 0.56f)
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

    val effectiveTint = if (glassTint != Color.Transparent) {
        glassTint
    } else {
        colorScheme.primary
    }
    val islandShape = RoundedCornerShape(24.dp)
    val baseScrim = glassSheetScrimColor(deckColors.isDark)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxSheetH = (maxHeight * 0.86f).coerceAtLeast(320.dp)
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

                    ListeningRoomSheetBody(
                        roomState = roomState,
                        prefilledJoinCode = prefilledJoinCode,
                        scrollState = scrollState,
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
                        onOpenUserProfile = onOpenUserProfile,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ListeningRoomSheetBody(
    roomState: ListeningRoomState,
    prefilledJoinCode: String? = null,
    scrollState: ScrollState = rememberScrollState(),
    cardBg: Color,
    cardBorder: Color,
    onCreateRoom: suspend (guestPermissions: RoomPermissions) -> Result<ListeningRoomState>,
    onJoinRoom: suspend (codeOrLink: String) -> Result<ListeningRoomState>,
    onLeaveOrCloseRoom: () -> Unit,
    onTransferHost: (targetDeviceId: String) -> Unit,
    onUpdateGuestPermissions: (permissions: RoomPermissions) -> Unit,
    onUpdateParticipantPermissions: (targetDeviceId: String, overrides: ParticipantPermissionOverrides) -> Unit,
    onUpdateNickname: (nickname: String) -> Unit,
    onDismiss: () -> Unit,
    onOpenUserProfile: ((uid: Long, displayName: String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    val scope = rememberCoroutineScope()

    var nicknameInput by remember(roomState.myNickname) { mutableStateOf(roomState.myNickname) }
    var joinInput by remember(prefilledJoinCode) { mutableStateOf(normalizeRoomCodeDraft(prefilledJoinCode.orEmpty())) }
    var createGuestPermissions by remember { mutableStateOf(RoomPermissions()) }
    var createAdvancedExpanded by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var copiedBanner by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var showQrDialog by remember { mutableStateOf(false) }
    var confirmTransferTarget by remember { mutableStateOf<RoomParticipantUi?>(null) }
    var editingParticipantDeviceId by remember { mutableStateOf<String?>(null) }

    fun submitJoin(raw: String) {
        if (isBusy) return
        val parsed = RoomSyncRules.parseRoomCodeInput(raw)
        if (parsed == null) {
            errorMessage = strings.roomInvalidCodeMsg
            return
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
    }

    LaunchedEffect(copiedBanner) {
        if (copiedBanner) {
            delay(1_800L)
            copiedBanner = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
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
            }

            // Display Name Editor (glass capsule)
            Surface(
                shape = RoundedCornerShape(18.dp),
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.roomNicknameLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                        )
                        Box(modifier = Modifier.fillMaxWidth().padding(top = 2.dp)) {
                            if (nicknameInput.isEmpty()) {
                                Text(
                                    text = strings.roomNicknameLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                )
                            }
                            BasicTextField(
                                value = nicknameInput,
                                onValueChange = { nicknameInput = it.take(40) },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium,
                                ),
                                cursorBrush = SolidColor(colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .trackTextInputFocus(),
                            )
                        }
                    }
                    if (nicknameInput.trim().isNotEmpty() && nicknameInput.trim() != roomState.myNickname) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.primary.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .clickable { onUpdateNickname(nicknameInput.trim()) },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = strings.roomSaveNameAction,
                                    tint = colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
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
                        PermissionSwitchRow(
                            label = strings.roomPermissionLabel(RoomPermission.ENQUEUE),
                            checked = createGuestPermissions.enqueue,
                            onCheckedChange = { createGuestPermissions = createGuestPermissions.withPermission(RoomPermission.ENQUEUE, it) },
                        )
                        val extraPerms = remember {
                            RoomPermission.entries.filter { it != RoomPermission.ENQUEUE }
                        }
                        val extraEnabledCount = extraPerms.count { createGuestPermissions.isAllowed(it) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { createAdvancedExpanded = !createAdvancedExpanded }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = if (extraEnabledCount > 0) {
                                    "${strings.roomExtraPermissionsExpandLabel} ($extraEnabledCount/${extraPerms.size})"
                                } else {
                                    strings.roomExtraPermissionsExpandLabel
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                            )
                            Icon(
                                imageVector = if (createAdvancedExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        AnimatedVisibility(
                            visible = createAdvancedExpanded,
                            enter = PlatterMotion.ExpandEnter,
                            exit = PlatterMotion.ExpandExit,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                extraPerms.forEach { perm ->
                                    PermissionSwitchRow(
                                        label = strings.roomPermissionLabel(perm),
                                        checked = createGuestPermissions.isAllowed(perm),
                                        onCheckedChange = {
                                            createGuestPermissions = createGuestPermissions.withPermission(perm, it)
                                        },
                                    )
                                }
                            }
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
                                    val res = onCreateRoom(createGuestPermissions)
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
                        Text(
                            text = strings.roomCodeHint,
                            style = MaterialTheme.typography.labelMedium,
                            color = colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                RoomCodeSixCellInput(
                                    value = joinInput,
                                    enabled = !isBusy,
                                    onValueChange = { raw ->
                                        joinInput = normalizeRoomCodeDraft(raw)
                                        errorMessage = null
                                    },
                                    onSubmit = { submitJoin(joinInput) },
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = if (deckColors.isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, cardBorder),
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = !isBusy) {
                                        errorMessage = null
                                        showQrScanner = true
                                    },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.QrCodeScanner,
                                        contentDescription = strings.roomScanQrAction,
                                        tint = colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                        Button(
                            onClick = { submitJoin(joinInput) },
                            enabled = !isBusy && joinInput.length == 6,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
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
                                listOf(
                                    Triple(Icons.Rounded.QrCode2, strings.roomShowQrAction) { showQrDialog = true },
                                    Triple(
                                        if (copiedBanner) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                        strings.roomCopyCodeDesc,
                                    ) {
                                        uiActions.copyToClipboard("Platter Room Code", roomState.code)
                                        copiedBanner = true
                                    },
                                    Triple(Icons.Rounded.Share, strings.roomShareInviteAction) {
                                        val opened = uiActions.shareText(
                                            title = strings.roomShareInviteAction,
                                            text = strings.roomShareText(roomState.code, roomState.shareUrl),
                                        )
                                        if (!opened) copiedBanner = true
                                    },
                                ).forEach { (vec, desc, action) ->
                                    Surface(
                                        shape = CircleShape,
                                        color = if (deckColors.isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.65f),
                                        border = BorderStroke(1.dp, cardBorder),
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .clickable(onClick = action),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = vec,
                                                contentDescription = desc,
                                                tint = if (vec == Icons.Rounded.Check) colorScheme.primary else colorScheme.onSurface,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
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
                            HostOfflineCountdownBanner(
                                deadlineMs = roomState.hostCloseDeadlineMs,
                                isDark = deckColors.isDark,
                                messageBuilder = strings::roomHostOfflineBannerMsg,
                            )
                        }

                        // Room-wide guest permissions (host) or my effective permissions summary (participant)
                        if (roomState.isHost) {
                            var pendingDefaults by remember(roomState.code) {
                                mutableStateOf(roomState.resolvedGuestPermissions)
                            }
                            LaunchedEffect(roomState.resolvedGuestPermissions) {
                                pendingDefaults = roomState.resolvedGuestPermissions
                            }
                            val enabledCount = RoomPermission.entries.count { pendingDefaults.isAllowed(it) }
                            HorizontalDivider(color = cardBorder)
                            Text(
                                text = "${strings.roomPermissionsSectionLabel} ($enabledCount/${RoomPermission.entries.size})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onSurface,
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                RoomPermission.entries.forEach { perm ->
                                    PermissionSwitchRow(
                                        label = strings.roomPermissionLabel(perm),
                                        checked = pendingDefaults.isAllowed(perm),
                                        onCheckedChange = { checked ->
                                            val updated = pendingDefaults.withPermission(perm, checked)
                                            pendingDefaults = updated
                                            onUpdateGuestPermissions(updated)
                                        },
                                    )
                                }
                            }
                        } else {
                            val myPerms = roomState.myEffectivePermissions
                            val badges = strings.formatRoomPermissionsBadges(myPerms)
                            HorizontalDivider(color = cardBorder)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = if (badges.isEmpty()) colorScheme.onSurfaceVariant else colorScheme.primary,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = if (badges.isEmpty()) strings.roomNoExtraRightsHint else strings.roomMyRightsHeader,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (badges.isEmpty()) colorScheme.onSurfaceVariant else colorScheme.onSurface,
                                    )
                                }
                                if (badges.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        badges.forEach { badge ->
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = colorScheme.primary.copy(alpha = 0.14f),
                                            ) {
                                                Text(
                                                    text = badge,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colorScheme.primary,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                                )
                                            }
                                        }
                                    }
                                }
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
                            val canEditParticipant = roomState.isHost && !participant.isHost
                            val canOpenProfile = !isMe && participant.uid > 0L && onOpenUserProfile != null
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .then(
                                        when {
                                            canOpenProfile -> Modifier.clickable {
                                                onOpenUserProfile?.invoke(participant.uid, participant.nickname)
                                            }
                                            canEditParticipant -> Modifier.clickable {
                                                editingParticipantDeviceId = participant.deviceId
                                            }
                                            else -> Modifier
                                        },
                                    )
                                    .padding(vertical = 3.dp, horizontal = 2.dp),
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
                                                if (participant.isOnline) colorScheme.primary else Color.Gray.copy(alpha = 0.5f),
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
                                            if (!participant.isHost && participant.overrides.hasAnyOverride()) {
                                                add(strings.roomCustomRightsBadge)
                                            }
                                        }
                                        if (tags.isNotEmpty()) {
                                            Text(
                                                text = tags.joinToString(" · "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (participant.isHost) colorScheme.primary else colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        if (!participant.isHost) {
                                            val permBadges = strings.formatRoomPermissionsBadges(participant.permissions)
                                            Text(
                                                text = if (permBadges.isEmpty()) {
                                                    strings.roomNoExtraRightsHint
                                                } else {
                                                    permBadges.joinToString(" · ")
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (permBadges.isEmpty()) {
                                                    colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                                                } else {
                                                    colorScheme.primary
                                                },
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                if (canEditParticipant) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { editingParticipantDeviceId = participant.deviceId },
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Tune,
                                                contentDescription = strings.roomManagePermissionsAction,
                                                tint = colorScheme.primary,
                                                modifier = Modifier.size(19.dp),
                                            )
                                        }
                                        if (participant.isOnline) {
                                            IconButton(
                                                onClick = { confirmTransferTarget = participant },
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.SwapHoriz,
                                                    contentDescription = strings.roomMakeHostAction,
                                                    tint = colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(19.dp),
                                                )
                                            }
                                        }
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

    if (showQrDialog && roomState.isActive) {
        val qrContent = roomState.shareUrl.ifBlank { "platter://room/${roomState.code}" }
        AlertDialog(
            onDismissRequest = { showQrDialog = false },
            title = {
                Text(strings.roomShowQrAction, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RoomQrCodeCanvas(
                        content = qrContent,
                        modifier = Modifier.size(220.dp),
                    )
                    Text(
                        text = roomState.code.chunked(3).joinToString(" "),
                        style = MaterialTheme.typography.headlineSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showQrDialog = false }) {
                    Text(strings.roomDoneAction)
                }
            },
        )
    }

    if (showQrScanner && !roomState.isActive) {
        RoomQrScanDialog(
            onDecoded = { decoded ->
                val parsed = RoomSyncRules.parseRoomCodeInput(decoded)
                if (parsed == null) {
                    showQrScanner = false
                    errorMessage = strings.roomQrNotRecognizedMsg
                } else {
                    showQrScanner = false
                    joinInput = parsed
                    submitJoin(parsed)
                }
            },
            onDismiss = { showQrScanner = false },
        )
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
                OutlinedButton(
                    onClick = { confirmTransferTarget = null },
                ) {
                    Text(strings.cancel)
                }
            },
        )
    }

    val editingTarget = editingParticipantDeviceId?.let { devId ->
        roomState.participants.firstOrNull { it.deviceId == devId && !it.isHost }
    }
    if (roomState.isHost && editingTarget != null) {
        ParticipantPermissionsDialog(
            participant = editingTarget,
            roomDefaults = roomState.resolvedGuestPermissions,
            onUpdateOverrides = { updated ->
                onUpdateParticipantPermissions(editingTarget.deviceId, updated)
            },
            onDismiss = { editingParticipantDeviceId = null },
        )
    }
}

@Composable
private fun PermissionSwitchRow(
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
private fun ParticipantPermissionsDialog(
    participant: RoomParticipantUi,
    roomDefaults: RoomPermissions,
    onUpdateOverrides: (ParticipantPermissionOverrides) -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    var draftOverrides by remember(participant.deviceId) { mutableStateOf(participant.overrides) }
    LaunchedEffect(participant.overrides) {
        draftOverrides = participant.overrides
    }
    val triOptions: List<Pair<Boolean?, String>> = listOf(
        null to strings.roomOverrideAutoLabel,
        true to strings.roomOverrideAllowLabel,
        false to strings.roomOverrideDenyLabel,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = strings.roomParticipantPermissionsTitle(participant.nickname),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RoomPermission.entries.forEach { perm ->
                    val overrideVal = draftOverrides.overrideFor(perm)
                    val effective = overrideVal ?: roomDefaults.isAllowed(perm)
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = strings.roomPermissionLabel(perm),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                            )
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (effective) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                    ),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            triOptions.forEach { (value, label) ->
                                val selected = overrideVal == value
                                val pillBg = when {
                                    !selected -> colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    value == true -> colorScheme.primary.copy(alpha = 0.22f)
                                    value == false -> colorScheme.error.copy(alpha = 0.22f)
                                    else -> colorScheme.primary.copy(alpha = 0.20f)
                                }
                                val pillTextColor = when {
                                    !selected -> colorScheme.onSurfaceVariant
                                    value == true -> colorScheme.primary
                                    value == false -> colorScheme.error
                                    else -> colorScheme.primary
                                }
                                Surface(
                                    shape = RoundedCornerShape(9.dp),
                                    color = pillBg,
                                    border = if (selected) BorderStroke(1.dp, pillTextColor.copy(alpha = 0.55f)) else null,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(9.dp))
                                        .clickable {
                                            val updated = draftOverrides.withOverride(perm, value)
                                            draftOverrides = updated
                                            onUpdateOverrides(updated)
                                        },
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = pillTextColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(
                        onClick = {
                            val updated = ParticipantPermissionOverrides(
                                enqueue = true,
                                playback = true,
                                skip = true,
                                editQueue = true,
                                changeSource = true,
                            )
                            draftOverrides = updated
                            onUpdateOverrides(updated)
                        },
                    ) {
                        Text(strings.roomGrantAllAction)
                    }
                    TextButton(
                        enabled = draftOverrides.hasAnyOverride(),
                        onClick = {
                            val cleared = ParticipantPermissionOverrides()
                            draftOverrides = cleared
                            onUpdateOverrides(cleared)
                        },
                    ) {
                        Text(strings.roomResetOverridesAction)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.roomDoneAction)
            }
        },
    )
}

@Composable
private fun RoomCodeSixCellInput(
    value: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val activeIndex = value.length.coerceAtMost(5)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = true,
        interactionSource = interactionSource,
        textStyle = TextStyle(
            color = Color.Transparent,
            fontSize = 20.sp,
            textAlign = TextAlign.Center,
        ),
        cursorBrush = SolidColor(Color.Transparent),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(
            onDone = {
                if (value.length == 6) onSubmit()
            },
        ),
        modifier = modifier
            .fillMaxWidth()
            .trackTextInputFocus(),
        decorationBox = { innerTextField ->
            Box(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    repeat(6) { index ->
                        val ch = value.getOrNull(index)
                        val isCurrentCell = isFocused && (
                            (value.length < 6 && index == value.length) ||
                                (value.length == 6 && index == 5)
                            )
                        val borderColor = when {
                            isCurrentCell -> colorScheme.primary
                            ch != null -> colorScheme.primary.copy(alpha = 0.55f)
                            else -> colorScheme.outline.copy(alpha = 0.45f)
                        }
                        val bgColor = when {
                            ch != null -> colorScheme.primaryContainer.copy(alpha = 0.24f)
                            isCurrentCell -> colorScheme.surfaceVariant.copy(alpha = 0.6f)
                            else -> colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(bgColor)
                                .border(
                                    width = if (isCurrentCell) 2.dp else 1.2.dp,
                                    color = borderColor,
                                    shape = RoundedCornerShape(12.dp),
                                ),
                        ) {
                            if (ch != null) {
                                Text(
                                    text = ch.toString(),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                )
                            } else if (isFocused && index == activeIndex) {
                                Box(
                                    modifier = Modifier
                                        .width(2.dp)
                                        .height(22.dp)
                                        .clip(CircleShape)
                                        .background(colorScheme.primary),
                                )
                            }
                        }
                    }
                }
                Box(modifier = Modifier.matchParentSize()) {
                    innerTextField()
                }
            }
        },
    )
}

private val ROOM_LINK_CODE_REGEX = Regex("(?:platter://room/|/r/)([A-Za-z0-9]{6})", RegexOption.IGNORE_CASE)

private fun normalizeRoomCodeDraft(raw: String): String {
    val linkMatch = ROOM_LINK_CODE_REGEX.find(raw)
    if (linkMatch != null) {
        return linkMatch.groupValues[1].uppercase()
    }
    return raw.filter { it.isLetterOrDigit() }.uppercase().take(6)
}

@Composable
private fun HostOfflineCountdownBanner(
    deadlineMs: Long,
    isDark: Boolean,
    messageBuilder: (Int) -> String,
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(deadlineMs) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(400L)
        }
    }
    val secLeft = (((deadlineMs - nowMs) + 999L) / 1000L).coerceIn(0L, 30L).toInt()
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFFFFA000).copy(alpha = if (isDark) 0.18f else 0.14f),
    ) {
        Text(
            text = messageBuilder(secLeft),
            color = if (isDark) Color(0xFFFFB74D) else Color(0xFF9A5B00),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}
