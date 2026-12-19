package com.platter.music.ui.player

import com.platter.music.platform.PlatformBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineStart
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.WavePreset
import com.platter.music.domain.model.WaveSourceMode
import com.platter.music.domain.model.WaveTuning
import com.platter.music.ui.components.rememberVerticalSheetSwipeState
import com.platter.music.ui.components.trackTextInputFocus
import com.platter.music.ui.theme.GlassCircleButton
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.glassSheetScrimColor
import com.platter.music.ui.theme.liquidGlass
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WaveTunerSheet(
    currentTuning: WaveTuning,
    presets: List<WavePreset> = emptyList(),
    anchorCapsuleBounds: Rect? = null,
    onOpenProgressChanged: ((Float) -> Unit)? = null,
    onSavePreset: (name: String, tuning: WaveTuning) -> Unit = { _, _ -> },
    onDeletePreset: (presetId: String) -> Unit = {},
    showWaveSourceSelector: Boolean = false,
    waveSourceMode: WaveSourceMode = WaveSourceMode.AUTO,
    onSelectWaveSourceMode: (WaveSourceMode) -> Unit = {},
    onApply: (WaveTuning) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var mood by remember { mutableStateOf(currentTuning.moodEnergy) }
    var diversity by remember { mutableStateOf(currentTuning.diversity) }
    var language by remember { mutableStateOf(currentTuning.language) }
    var showSaveInput by remember { mutableStateOf(false) }
    var presetNameDraft by remember { mutableStateOf("") }
    val scrollState = rememberScrollState()
    val hasAnyFilter = mood != null || diversity != null || language != null

    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val latestOnOpenProgressChanged by rememberUpdatedState(onOpenProgressChanged)

    if (anchorCapsuleBounds != null && anchorCapsuleBounds.width > 10f) {
        val dismissThresholdPx = with(density) { 68.dp.toPx() }
        val flingVelThresholdPx = with(density) { 320.dp.toPx() }
        val expandAnim = remember { Animatable(0f) }
        var dragShrinkPx by remember { mutableFloatStateOf(0f) }
        var fullDrawerHeightPx by remember { mutableFloatStateOf(320f) }
        var isDismissing by remember { mutableStateOf(false) }

        val visibleFracProvider: () -> Float = {
            val height = fullDrawerHeightPx.coerceAtLeast(1f)
            val dragFrac = (dragShrinkPx / height).coerceIn(0f, 1f)
            (expandAnim.value * (1f - dragFrac)).coerceIn(0f, 1f)
        }

        val triggerDismiss: () -> Unit = {
            if (!isDismissing) {
                isDismissing = true
                scope.launch {
                    val startFrac = visibleFracProvider()
                    expandAnim.snapTo(startFrac)
                    dragShrinkPx = 0f
                    expandAnim.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.94f, stiffness = 230f),
                    )
                    latestOnOpenProgressChanged?.invoke(0f)
                    latestOnDismiss()
                }
            }
        }

        PlatformBackHandler(onBack = triggerDismiss)
        LaunchedEffect(Unit) {
            withFrameNanos { }
            expandAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.92f, stiffness = 200f),
            )
        }
        LaunchedEffect(Unit) {
            snapshotFlow { visibleFracProvider() }.collect { frac ->
                latestOnOpenProgressChanged?.invoke(frac)
            }
        }

        val waveNestedScroll = remember(dismissThresholdPx, flingVelThresholdPx) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (source == NestedScrollSource.UserInput && dragShrinkPx > 0f && available.y > 0f) {
                        val consumed = minOf(available.y, dragShrinkPx)
                        dragShrinkPx = (dragShrinkPx - consumed).coerceAtLeast(0f)
                        return Offset(0f, consumed)
                    }
                    return Offset.Zero
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (source == NestedScrollSource.UserInput && !scrollState.canScrollForward && available.y < 0f) {
                        dragShrinkPx = (dragShrinkPx - available.y).coerceIn(0f, fullDrawerHeightPx)
                        return Offset(0f, available.y)
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (dragShrinkPx > 0f) {
                        if (dragShrinkPx >= dismissThresholdPx || -available.y >= flingVelThresholdPx) {
                            triggerDismiss()
                        } else {
                            val anim = Animatable(dragShrinkPx)
                            anim.animateTo(0f, tween(280, easing = FastOutSlowInEasing)) {
                                dragShrinkPx = value
                            }
                        }
                        return available
                    }
                    return Velocity.Zero
                }
            }
        }

        val baseScrim = glassSheetScrimColor(deckColors.isDark)
        var overlayRootOrigin by remember { mutableStateOf(Offset.Zero) }

        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    val p = coords.positionInRoot()
                    if (p != overlayRootOrigin) overlayRootOrigin = p
                },
        ) {
            val maxBodyHeightDp = (maxHeight * 0.68f).coerceIn(220.dp, 540.dp)
            val containerW = with(density) { maxWidth.toPx() }
            val sidePadPx = with(density) { 14.dp.toPx() }
            val maxIslandW = minOf((containerW - sidePadPx * 2f).coerceAtLeast(160f), with(density) { 560.dp.toPx() })
            val maxIslandWDp = with(density) { maxIslandW.toDp() }
            val targetLeft = (containerW - maxIslandW) * 0.5f
            val localRect = anchorCapsuleBounds.translate(-overlayRootOrigin)
            val startLeft = localRect.left
            val startRight = localRect.right
            val topY = localRect.top
            val headerHeightDp = with(density) { localRect.height.toDp() }.coerceIn(36.dp, 52.dp)
            val startW = (startRight - startLeft).coerceIn(96f, maxIslandW)
            val startWDp = with(density) { startW.toDp() }
            val capsuleCenterX = (startLeft + startRight) * 0.5f
            val targetCenterX = (targetLeft + targetLeft + maxIslandW) * 0.5f
            val headerHeightPx = with(density) { headerHeightDp.toPx() }
            val expandedHeaderHeightPx = maxOf(headerHeightPx, with(density) { 52.dp.toPx() })
            val islandShape = remember { RoundedCornerShape(24.dp) }

            val curWidthPxProvider: () -> Float = {
                startW + (maxIslandW - startW) * visibleFracProvider()
            }
            val curLeftPxProvider: () -> Float = {
                val f = visibleFracProvider()
                val w = startW + (maxIslandW - startW) * f
                val cx = capsuleCenterX + (targetCenterX - capsuleCenterX) * f
                cx - w * 0.5f
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawRect(baseScrim.copy(alpha = baseScrim.alpha * 0.65f * visibleFracProvider()))
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = triggerDismiss,
                    ),
            )

            Box(
                modifier = Modifier
                    .offset { IntOffset(targetLeft.roundToInt(), topY.roundToInt()) }
                    .widthIn(max = maxIslandWDp)
                    .graphicsLayer {
                        translationX = curLeftPxProvider() - targetLeft
                        alpha = (visibleFracProvider() * 8f).coerceIn(0f, 1f)
                    }
                    .nestedScroll(waveNestedScroll),
            ) {
                Surface(
                    modifier = Modifier
                        .layout { measurable, constraints ->
                            val maxW = maxIslandW.roundToInt().coerceIn(96, constraints.maxWidth.coerceAtLeast(96))
                            val curW = curWidthPxProvider().roundToInt().coerceIn(96, maxW)
                            val placeable = measurable.measure(constraints.copy(minWidth = curW, maxWidth = curW))
                            layout(placeable.width, placeable.height) {
                                placeable.place(0, 0)
                            }
                        }
                        .liquidGlass(
                            cornerRadius = 24.dp,
                            isDark = deckColors.isDark,
                            tint = colorScheme.primary,
                            strong = false,
                            useContentBackdrop = true,
                            blurRadius = 12.dp,
                            refractionThickness = 16.dp,
                            dispersion = 4.4f,
                            shapeOverride = islandShape,
                            translationOffsetProvider = { Offset(curLeftPxProvider() - targetLeft, 0f) },
                            backdropMinIntervalMs = 50L,
                            frostReferenceSizeProvider = {
                                Size(maxIslandW, (expandedHeaderHeightPx + fullDrawerHeightPx).coerceAtLeast(expandedHeaderHeightPx))
                            },
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                    shape = islandShape,
                    color = Color.Transparent,
                    contentColor = colorScheme.onSurface,
                    shadowElevation = 0.dp,
                ) {
                    val extraFrostColor = if (deckColors.isDark) Color(0xFF0E1118) else Color.White
                    Column(
                        modifier = Modifier
                            .clipToBounds()
                            .drawBehind {
                                val extraAlpha = visibleFracProvider() * 0.22f
                                if (extraAlpha > 0.002f) {
                                    drawRect(extraFrostColor.copy(alpha = extraAlpha))
                                }
                            }
                            .layout { measurable, constraints ->
                                val fullW = maxIslandW.roundToInt().coerceAtLeast(96)
                                val placeable = measurable.measure(
                                    Constraints(
                                        minWidth = fullW,
                                        maxWidth = fullW,
                                        minHeight = constraints.minHeight,
                                        maxHeight = constraints.maxHeight,
                                    ),
                                )
                                val hostW = constraints.maxWidth.coerceAtLeast(1)
                                layout(hostW, placeable.height) {
                                    placeable.place((hostW - placeable.width) / 2, 0)
                                }
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .layout { measurable, constraints ->
                                    val targetH = (headerHeightPx + (expandedHeaderHeightPx - headerHeightPx) * visibleFracProvider())
                                        .roundToInt()
                                        .coerceAtLeast(1)
                                    val placeable = measurable.measure(constraints.copy(minHeight = targetH, maxHeight = targetH))
                                    layout(placeable.width, targetH) { placeable.place(0, 0) }
                                }
                                .clickable(enabled = !isDismissing, onClick = triggerDismiss),
                        ) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(horizontal = 46.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(7.dp))
                                Column(
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = strings.myWaveTitle,
                                        fontSize = 13.5.sp,
                                        lineHeight = 15.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        text = strings.waveTunerRecSettings,
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                            IconButton(
                                onClick = triggerDismiss,
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = 10.dp)
                                    .size(34.dp)
                                    .graphicsLayer {
                                        alpha = ((visibleFracProvider() - 0.16f) / 0.54f).coerceIn(0f, 1f)
                                    },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = strings.close,
                                    tint = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clipToBounds()
                                .layout { measurable, constraints ->
                                    val placeable = measurable.measure(constraints)
                                    val naturalH = placeable.height.coerceAtLeast(1)
                                    fullDrawerHeightPx = naturalH.toFloat()
                                    val clippedH = (naturalH * visibleFracProvider()).roundToInt().coerceIn(0, naturalH)
                                    layout(placeable.width, clippedH) {
                                        placeable.place(0, 0)
                                    }
                                }
                                .graphicsLayer {
                                    alpha = (visibleFracProvider() * 1.45f).coerceIn(0f, 1f)
                                },
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(colorScheme.outline.copy(alpha = 0.16f)),
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = maxBodyHeightDp)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                            ) {
                                WaveTunerControlsBody(
                                    mood = mood,
                                    diversity = diversity,
                                    language = language,
                                    showSaveInput = showSaveInput,
                                    presetNameDraft = presetNameDraft,
                                    presets = presets,
                                    hasAnyFilter = hasAnyFilter,
                                    scrollState = scrollState,
                                    onMoodChange = { mood = it },
                                    onDiversityChange = { diversity = it },
                                    onLanguageChange = { language = it },
                                    onShowSaveInputChange = { showSaveInput = it },
                                    onPresetNameDraftChange = { presetNameDraft = it },
                                    onReset = {
                                        mood = null
                                        diversity = null
                                        language = null
                                    },
                                    onSavePreset = onSavePreset,
                                    onDeletePreset = onDeletePreset,
                                    showWaveSourceSelector = showWaveSourceSelector,
                                    waveSourceMode = waveSourceMode,
                                    onSelectWaveSourceMode = onSelectWaveSourceMode,
                                    onApply = {
                                        onApply(WaveTuning(moodEnergy = mood, diversity = diversity, language = language))
                                        triggerDismiss()
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }
        return
    }

    var entered by remember { mutableStateOf(false) }
    var isExiting by remember { mutableStateOf(false) }
    val swipeState = rememberVerticalSheetSwipeState(
        isAtTop = { scrollState.value == 0 },
        isScrollInProgress = { scrollState.isScrollInProgress },
        onDismiss = onDismiss,
    )

    val triggerDismiss: () -> Unit = {
        if (!isExiting && !swipeState.isDismissing) {
            isExiting = true
            entered = false
            scope.launch {
                delay(175L)
                onDismiss()
            }
        }
    }
    PlatformBackHandler(onBack = triggerDismiss)
    LaunchedEffect(Unit) { entered = true }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val maxSheetH = (maxHeight * 0.88f).coerceAtLeast(320.dp)
        AnimatedVisibility(
            visible = entered,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(glassSheetScrimColor(deckColors.isDark))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = triggerDismiss,
                    ),
            )
        }

        AnimatedVisibility(
            visible = entered,
            enter = slideInVertically(tween(240)) { it / 2 } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(170)) { it / 2 } + fadeOut(tween(150)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .nestedScroll(swipeState.nestedScrollConnection)
                    .onSizeChanged { swipeState.sheetHeightPx = it.height.toFloat() },
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxSheetH)
                        .graphicsLayer { translationY = swipeState.dragOffsetY.value.coerceAtLeast(0f) }
                        .liquidGlass(
                            cornerRadius = 28.dp,
                            isDark = deckColors.isDark,
                            tint = colorScheme.primary,
                            strong = true,
                            useContentBackdrop = true,
                            blurRadius = 16.dp,
                            refractionThickness = 18.dp,
                            dispersion = 4.4f,
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                    shape = RoundedCornerShape(28.dp),
                    color = Color.Transparent,
                    contentColor = colorScheme.onBackground,
                    shadowElevation = 0.dp,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(swipeState.handleDragModifier)
                                .padding(bottom = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(36.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(colorScheme.outline.copy(alpha = 0.7f)),
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = strings.crateTypeLabel(CrateType.MY_WAVE),
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.primary,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = strings.waveTunerRecSettings,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onBackground,
                                textAlign = TextAlign.Center,
                            )
                        }

                        WaveTunerControlsBody(
                            mood = mood,
                            diversity = diversity,
                            language = language,
                            showSaveInput = showSaveInput,
                            presetNameDraft = presetNameDraft,
                            presets = presets,
                            hasAnyFilter = hasAnyFilter,
                            scrollState = scrollState,
                            onMoodChange = { mood = it },
                            onDiversityChange = { diversity = it },
                            onLanguageChange = { language = it },
                            onShowSaveInputChange = { showSaveInput = it },
                            onPresetNameDraftChange = { presetNameDraft = it },
                            onReset = {
                                mood = null
                                diversity = null
                                language = null
                            },
                            onSavePreset = onSavePreset,
                            onDeletePreset = onDeletePreset,
                            showWaveSourceSelector = showWaveSourceSelector,
                            waveSourceMode = waveSourceMode,
                            onSelectWaveSourceMode = onSelectWaveSourceMode,
                            onApply = {
                                onApply(WaveTuning(moodEnergy = mood, diversity = diversity, language = language))
                                triggerDismiss()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WaveTunerControlsBody(
    mood: String?,
    diversity: String?,
    language: String?,
    showSaveInput: Boolean,
    presetNameDraft: String,
    presets: List<WavePreset>,
    hasAnyFilter: Boolean,
    scrollState: androidx.compose.foundation.ScrollState,
    onMoodChange: (String?) -> Unit,
    onDiversityChange: (String?) -> Unit,
    onLanguageChange: (String?) -> Unit,
    onShowSaveInputChange: (Boolean) -> Unit,
    onPresetNameDraftChange: (String) -> Unit,
    onReset: () -> Unit,
    onSavePreset: (name: String, tuning: WaveTuning) -> Unit,
    onDeletePreset: (presetId: String) -> Unit,
    showWaveSourceSelector: Boolean = false,
    waveSourceMode: WaveSourceMode = WaveSourceMode.AUTO,
    onSelectWaveSourceMode: (WaveSourceMode) -> Unit = {},
    onApply: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (showWaveSourceSelector) {
                TunerGroupCard(title = strings.waveSourceTitle) {
                    val modes = listOf(
                        WaveSourceMode.AUTO to strings.waveSourceAuto,
                        WaveSourceMode.YANDEX to strings.sourceYandex,
                        WaveSourceMode.SOUNDCLOUD to strings.sourceSoundCloud,
                        WaveSourceMode.MIX to strings.waveSourceMix,
                    )
                    modes.forEach { (mode, label) ->
                        TunerPill(
                            label = label,
                            selected = waveSourceMode == mode,
                            onClick = { onSelectWaveSourceMode(mode) },
                        )
                    }
                }
            }
            TunerGroupCard(title = strings.waveTunerMood) {
                val moods = listOf(
                    null to strings.moodAny,
                    "active" to strings.moodActive,
                    "fun" to strings.moodFun,
                    "calm" to strings.moodCalm,
                    "sad" to strings.moodSad,
                )
                moods.forEach { (value, label) ->
                    TunerPill(label = label, selected = mood == value, onClick = { onMoodChange(value) })
                }
            }

            TunerGroupCard(title = strings.waveTunerDiversity) {
                val diversities = listOf(
                    null to strings.divAuto,
                    "favorite" to strings.divFavorite,
                    "popular" to strings.divPopular,
                    "discover" to strings.divDiscover,
                )
                diversities.forEach { (value, label) ->
                    TunerPill(label = label, selected = diversity == value, onClick = { onDiversityChange(value) })
                }
            }

            TunerGroupCard(title = strings.waveTunerVocalLang) {
                val langs = listOf(
                    null to strings.vocalAny,
                    "russian" to strings.vocalRussian,
                    "not-russian" to strings.vocalForeign,
                    "without-words" to strings.vocalInstrumental,
                )
                langs.forEach { (value, label) ->
                    TunerPill(label = label, selected = language == value, onClick = { onLanguageChange(value) })
                }
            }

            TunerGroupCard(title = strings.wavePresetsTitle) {
                val currentDraftTuning = WaveTuning(moodEnergy = mood, diversity = diversity, language = language)
                presets.forEach { preset ->
                    val isSelected = preset.tuning == currentDraftTuning
                    val fill = when {
                        isSelected -> colorScheme.primary.copy(alpha = 0.90f)
                        deckColors.isDark -> Color.White.copy(alpha = 0.09f)
                        else -> Color.White.copy(alpha = 0.62f)
                    }
                    val strokeColor = if (isSelected) {
                        colorScheme.primary
                    } else {
                        Color.White.copy(alpha = if (deckColors.isDark) 0.18f else 0.68f)
                    }
                    Surface(
                        onClick = {
                            onMoodChange(preset.tuning.moodEnergy)
                            onDiversityChange(preset.tuning.diversity)
                            onLanguageChange(preset.tuning.language)
                        },
                        shape = CircleShape,
                        color = fill,
                        border = BorderStroke(0.9.dp, strokeColor),
                        shadowElevation = 0.dp,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(start = 13.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                        ) {
                            Text(
                                text = preset.name,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) colorScheme.onPrimary else colorScheme.onSurface,
                            )
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .clickable { onDeletePreset(preset.id) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = strings.delete,
                                    tint = if (isSelected) colorScheme.onPrimary.copy(alpha = 0.85f) else colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }
                }

                if (!showSaveInput && hasAnyFilter) {
                    Surface(
                        onClick = {
                            val defaultParts = listOfNotNull(
                                when (mood) {
                                    "active" -> strings.moodActive
                                    "fun" -> strings.moodFun
                                    "calm" -> strings.moodCalm
                                    "sad" -> strings.moodSad
                                    else -> null
                                },
                                when (diversity) {
                                    "favorite" -> strings.divFavorite
                                    "popular" -> strings.divPopular
                                    "discover" -> strings.divDiscover
                                    else -> null
                                },
                                when (language) {
                                    "russian" -> strings.vocalRussian
                                    "not-russian" -> strings.vocalForeign
                                    "without-words" -> strings.vocalInstrumental
                                    else -> null
                                },
                            )
                            onPresetNameDraftChange(defaultParts.joinToString(" · ").ifBlank { strings.myWaveTitle })
                            onShowSaveInputChange(true)
                        },
                        shape = CircleShape,
                        color = colorScheme.primary.copy(alpha = 0.16f),
                        border = BorderStroke(0.9.dp, colorScheme.primary.copy(alpha = 0.55f)),
                        shadowElevation = 0.dp,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdd,
                                contentDescription = null,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = strings.wavePresetSaveAction,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = colorScheme.primary,
                            )
                        }
                    }
                } else if (presets.isEmpty() && !showSaveInput) {
                    Text(
                        text = strings.wavePresetEmptyHint,
                        fontSize = 12.sp,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            if (showSaveInput) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = presetNameDraft,
                        onValueChange = { if (it.length <= 60) onPresetNameDraftChange(it) },
                        placeholder = { Text(strings.wavePresetNamePlaceholder, fontSize = 13.sp) },
                        singleLine = true,
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .trackTextInputFocus(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White.copy(alpha = if (deckColors.isDark) 0.10f else 0.56f),
                            unfocusedContainerColor = Color.White.copy(alpha = if (deckColors.isDark) 0.07f else 0.42f),
                            focusedBorderColor = colorScheme.primary,
                            unfocusedBorderColor = Color.White.copy(alpha = if (deckColors.isDark) 0.16f else 0.50f),
                            focusedTextColor = colorScheme.onSurface,
                            unfocusedTextColor = colorScheme.onSurface,
                        ),
                    )
                    IconButton(
                        onClick = {
                            val trimmed = presetNameDraft.trim()
                            if (trimmed.isNotEmpty()) {
                                onSavePreset(
                                    trimmed,
                                    WaveTuning(moodEnergy = mood, diversity = diversity, language = language),
                                )
                                onShowSaveInputChange(false)
                            }
                        },
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = strings.wavePresetSaveAction, tint = colorScheme.primary)
                    }
                    IconButton(onClick = { onShowSaveInputChange(false) }) {
                        Icon(Icons.Rounded.Close, contentDescription = strings.cancel, tint = colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (hasAnyFilter) {
                GlassCircleButton(
                    onClick = onReset,
                    size = 46.dp,
                    useSurfaceFallback = true,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = strings.waveTunerReset,
                        tint = colorScheme.onBackground,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Button(
                onClick = onApply,
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colorScheme.primary,
                    contentColor = colorScheme.onPrimary,
                ),
            ) {
                Text(strings.playDesc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TunerGroupCard(
    title: String,
    content: @Composable () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = Color.White.copy(alpha = if (deckColors.isDark) 0.06f else 0.42f),
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.56f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun TunerPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val fill = when {
        selected -> colorScheme.primary.copy(alpha = 0.90f)
        deckColors.isDark -> Color.White.copy(alpha = 0.09f)
        else -> Color.White.copy(alpha = 0.62f)
    }
    val strokeColor = if (selected) {
        colorScheme.primary
    } else {
        Color.White.copy(alpha = if (deckColors.isDark) 0.18f else 0.68f)
    }
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = fill,
        border = BorderStroke(0.9.dp, strokeColor),
        shadowElevation = 0.dp,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) colorScheme.onPrimary else colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp),
        )
    }
}
