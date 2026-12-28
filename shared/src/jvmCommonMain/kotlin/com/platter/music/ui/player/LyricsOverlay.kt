package com.platter.music.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import com.platter.music.ui.components.platterJellyOverscroll
import com.platter.music.ui.components.rememberPlatterFlingBehavior
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.platter.music.data.api.LrcParser
import com.platter.music.domain.model.LrcLine
import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.LyricsSourceKind
import com.platter.music.playback.ServerAsrState
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.formatDurationMs
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Extracts clean copyable lyrics text without LRC timestamps. */
fun extractCopyableLyrics(lyricsResult: LyricsResult): String = when (lyricsResult) {
    is LyricsResult.Synced -> lyricsResult.lines
        .joinToString("\n") { it.text.trimEnd() }
        .trim()
    is LyricsResult.Plain -> lyricsResult.text.trim()
    LyricsResult.Unavailable -> ""
}

/**
 * Lyrics overlay over the turntable deck (circular Liquid Glass) or inside a regular container.
 */
@Composable
fun LyricsOverlay(
    lyricsResult: LyricsResult,
    isLoading: Boolean,
    positionMs: Long = -1L,
    positionMsFlow: StateFlow<Long>? = null,
    onSeekToMs: ((Long) -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    asrState: ServerAsrState = ServerAsrState.Idle,
    onRecognizeLyrics: (() -> Unit)? = null,
    onCancelRecognizeLyrics: (() -> Unit)? = null,
    onEditLyrics: (() -> Unit)? = null,
    onOpenCustomLyrics: (() -> Unit)? = null,
    containerColor: Color? = null,
    circular: Boolean = false,
    tintColor: Color = Color.Unspecified,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val density = LocalDensity.current
    val resolvedTint = if (tintColor != Color.Unspecified) tintColor else colorScheme.primary

    val surfaceMod = if (circular) {
        val scrimBase = if (deckColors.isDark) {
            lerp(Color(0xFF070B12), resolvedTint, 0.14f)
        } else {
            lerp(Color(0xFFF6F9FC), resolvedTint, 0.08f)
        }
        val centerAlpha = if (deckColors.isDark) 0.62f else 0.74f
        val midAlpha = if (deckColors.isDark) 0.50f else 0.62f
        val edgeAlpha = if (deckColors.isDark) 0.24f else 0.28f
        modifier
            .clip(CircleShape)
            .drawWithCache {
                val radius = (size.minDimension * 0.5f).coerceAtLeast(1f)
                val radialBrush = Brush.radialGradient(
                    0.00f to scrimBase.copy(alpha = centerAlpha),
                    0.56f to scrimBase.copy(alpha = midAlpha),
                    0.86f to scrimBase.copy(alpha = edgeAlpha),
                    1.00f to Color.Transparent,
                    center = Offset(size.width * 0.5f, size.height * 0.5f),
                    radius = radius,
                )
                onDrawBehind {
                    drawRect(brush = radialBrush)
                }
            }
    } else {
        modifier
    }

    Surface(
        modifier = surfaceMod,
        shape = if (circular) CircleShape else RoundedCornerShape(22.dp),
        color = Color.Transparent,
        border = null,
        shadowElevation = 0.dp,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val hPad = if (circular) maxWidth * 0.13f else 18.dp
            val vPad = if (circular) maxHeight * 0.42f else 20.dp
            val viewportFallbackPx = remember(maxHeight, density) {
                with(density) { maxHeight.toPx() }
            }
            val defaultItemHeightPx = remember(density) {
                with(density) { 42.dp.toPx() }
            }
            val fadeMaskModifier = remember(circular) {
                val topStop = if (circular) 0.20f else 0.08f
                val bottomStop = if (circular) 0.80f else 0.92f
                Modifier
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithCache {
                        val maskBrush = Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            topStop to Color.Black,
                            bottomStop to Color.Black,
                            1.0f to Color.Transparent,
                        )
                        onDrawWithContent {
                            drawContent()
                            drawRect(brush = maskBrush, blendMode = BlendMode.DstIn)
                        }
                    }
            }
            val circularShadowStyle = remember(deckColors.isDark) {
                TextStyle(
                    shadow = Shadow(
                        color = if (deckColors.isDark) Color.Black.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.85f),
                        offset = Offset(0f, 1.5f),
                        blurRadius = 8f,
                    ),
                )
            }

            when {
                isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            color = colorScheme.primary,
                            strokeWidth = 2.dp,
                        )
                    }
                }
                lyricsResult is LyricsResult.Synced -> {
                    val activeIdx = if (positionMsFlow != null) {
                        val activeIdxFlow = remember(lyricsResult.lines, positionMsFlow) {
                            positionMsFlow
                                .map { LrcParser.findActiveLineIndex(lyricsResult.lines, it) }
                                .distinctUntilChanged()
                        }
                        val flowIdx by activeIdxFlow.collectAsStateWithLifecycle(
                            initialValue = LrcParser.findActiveLineIndex(lyricsResult.lines, positionMsFlow.value),
                        )
                        flowIdx
                    } else {
                        LrcParser.findActiveLineIndex(lyricsResult.lines, positionMs)
                    }
                    val listState = androidx.compose.runtime.key(lyricsResult) { rememberLazyListState() }
                    var lastManualScrollAtMs by remember(lyricsResult) { mutableLongStateOf(0L) }
                    val manualScrollDetector = remember {
                        object : NestedScrollConnection {
                            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                                if (source == NestedScrollSource.UserInput && abs(available.y) > 0.5f) {
                                    lastManualScrollAtMs = System.nanoTime() / 1_000_000L
                                }
                                return Offset.Zero
                            }
                        }
                    }

                    LaunchedEffect(activeIdx, circular, viewportFallbackPx) {
                        if (activeIdx >= 0) {
                            val elapsedSinceScroll = (System.nanoTime() / 1_000_000L) - lastManualScrollAtMs
                            if (elapsedSinceScroll < 3_500L && lastManualScrollAtMs > 0L) {
                                delay((3_500L - elapsedSinceScroll).coerceAtLeast(0L))
                            }
                            if (circular) {
                                suspend fun centerVisibleItem(): Boolean {
                                    val info = listState.layoutInfo
                                    val visibleItem = info.visibleItemsInfo.firstOrNull { it.index == activeIdx } ?: return false
                                    val viewportMid = (info.viewportStartOffset + info.viewportEndOffset) * 0.5f
                                    val itemMid = visibleItem.offset + visibleItem.size * 0.5f
                                    val delta = itemMid - viewportMid
                                    if (abs(delta) > 1.5f) {
                                        listState.animateScrollBy(
                                            value = delta,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = 190f,
                                            ),
                                        )
                                    }
                                    return true
                                }
                                if (!centerVisibleItem()) {
                                    val info = listState.layoutInfo
                                    val viewportH = info.viewportSize.height.takeIf { it > 0 }?.toFloat()
                                        ?: viewportFallbackPx
                                    val initialOffset = -((viewportH - defaultItemHeightPx) * 0.5f - info.beforeContentPadding).roundToInt()
                                    listState.animateScrollToItem(
                                        index = activeIdx,
                                        scrollOffset = initialOffset,
                                    )
                                    withFrameNanos { }
                                    centerVisibleItem()
                                }
                            } else {
                                listState.animateScrollToItem(
                                    index = (activeIdx - 2).coerceAtLeast(0),
                                )
                            }
                        }
                    }

                    val listContent: @Composable () -> Unit = {
                        LazyColumn(
                            state = listState,
                            flingBehavior = rememberPlatterFlingBehavior(),
                            modifier = Modifier
                                .fillMaxSize()
                                .platterJellyOverscroll()
                                .nestedScroll(manualScrollDetector)
                                .then(fadeMaskModifier),
                            contentPadding = PaddingValues(horizontal = hPad, vertical = vPad),
                            verticalArrangement = Arrangement.spacedBy(if (circular) 10.dp else 12.dp),
                        ) {
                            itemsIndexed(
                                items = lyricsResult.lines,
                                key = { idx, line -> "${idx}_${line.timeMs}" },
                                contentType = { _, _ -> "lyricLine" },
                            ) { idx, line ->
                                LyricLineRow(
                                    line = line,
                                    isActive = idx == activeIdx,
                                    circular = circular,
                                    distanceFromActive = if (activeIdx >= 0) abs(idx - activeIdx) else Int.MAX_VALUE,
                                    circularShadowStyle = circularShadowStyle,
                                    onSeekToMs = onSeekToMs,
                                )
                            }
                        }
                    }
                    if (!circular) {
                        SelectionContainer { listContent() }
                    } else {
                        listContent()
                    }
                }
                lyricsResult is LyricsResult.Plain -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(fadeMaskModifier)
                            .platterJellyOverscroll()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = hPad, vertical = vPad),
                        horizontalAlignment = if (circular) Alignment.CenterHorizontally else Alignment.Start,
                    ) {
                        Text(
                            text = lyricsResult.text,
                            fontSize = if (circular) 15.5.sp else 15.sp,
                            lineHeight = 24.sp,
                            textAlign = if (circular) TextAlign.Center else TextAlign.Start,
                            color = colorScheme.onSurface.copy(alpha = if (circular) 0.96f else 0.92f),
                            style = if (circular) circularShadowStyle else TextStyle.Default,
                        )
                    }
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(if (circular) 32.dp else 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = strings.lyricsUnavailable,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = strings.lyricsUnavailableSub,
                                fontSize = 13.sp,
                                color = colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            val activePreparing = asrState as? ServerAsrState.Preparing
                            val activeUploading = asrState as? ServerAsrState.Uploading
                            val activeQueued = asrState as? ServerAsrState.Queued
                            val activeProcessing = asrState as? ServerAsrState.Processing
                            val activeError = asrState as? ServerAsrState.Error
                            when {
                                activePreparing != null || activeUploading != null || activeQueued != null || activeProcessing != null -> {
                                    val statusText = when {
                                        activePreparing != null -> strings.lyricsPreparingServerMsg()
                                        activeUploading != null -> strings.lyricsUploadingServerMsg(activeUploading.progressPct)
                                        activeQueued != null -> strings.lyricsQueueStatusMsg(activeQueued.position, activeQueued.queueTotal, activeQueued.etaSeconds)
                                        activeProcessing != null -> strings.lyricsProcessingStatusMsg(activeProcessing.progressPct, activeProcessing.etaSeconds)
                                        else -> ""
                                    }
                                    val barProgress = when {
                                        activeUploading != null -> activeUploading.progressPct / 100f
                                        activeProcessing != null -> activeProcessing.progressPct / 100f
                                        else -> null
                                    }
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Text(
                                        text = statusText,
                                        fontSize = 12.5.sp,
                                        color = colorScheme.primary,
                                        textAlign = TextAlign.Center,
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    if (barProgress != null) {
                                        LinearProgressIndicator(
                                            progress = { barProgress.coerceIn(0f, 1f) },
                                            modifier = Modifier
                                                .fillMaxWidth(0.72f)
                                                .height(4.dp)
                                                .clip(CircleShape),
                                            color = colorScheme.primary,
                                            trackColor = colorScheme.outline.copy(alpha = 0.35f),
                                        )
                                    } else {
                                        LinearProgressIndicator(
                                            modifier = Modifier
                                                .fillMaxWidth(0.72f)
                                                .height(4.dp)
                                                .clip(CircleShape),
                                            color = colorScheme.primary,
                                            trackColor = colorScheme.outline.copy(alpha = 0.35f),
                                        )
                                    }
                                    if (onCancelRecognizeLyrics != null) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        TextButton(onClick = onCancelRecognizeLyrics) {
                                            Text(strings.cancel, fontSize = 12.5.sp, color = colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                                else -> {
                                    if (activeError != null) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = activeError.message,
                                            fontSize = 11.5.sp,
                                            color = colorScheme.error,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                        )
                                    }
                                    if (onRecognizeLyrics != null) {
                                        Spacer(modifier = Modifier.height(14.dp))
                                        OutlinedButton(
                                            onClick = onRecognizeLyrics,
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.primary),
                                            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.55f)),
                                        ) {
                                            Text(strings.recognizeLyricsBtn())
                                        }
                                    }
                                    if (onEditLyrics != null) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        TextButton(onClick = onEditLyrics) {
                                            Text(strings.addLyricsManuallyAction(), fontSize = 12.5.sp, color = colorScheme.onSurface)
                                        }
                                    }
                                    if (onOpenCustomLyrics != null) {
                                        TextButton(onClick = onOpenCustomLyrics) {
                                            Text(strings.customLyricsTitle(), fontSize = 12.5.sp, color = colorScheme.primary)
                                        }
                                    }
                                    if (onRetry != null) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        TextButton(onClick = onRetry) {
                                            Text(strings.retryAction, color = colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            val sourceCaption = when (lyricsResult) {
                is LyricsResult.Synced -> when (lyricsResult.sourceKind) {
                    LyricsSourceKind.PERSONAL -> strings.lyricsSourceMine()
                    LyricsSourceKind.CUSTOM -> "Custom · ${lyricsResult.sourceLabel.orEmpty()}".trimEnd(' ', '·')
                    LyricsSourceKind.AI -> "AI"
                    LyricsSourceKind.LRCLIB -> "LRCLIB"
                    LyricsSourceKind.OFFICIAL -> null
                }
                is LyricsResult.Plain -> when (lyricsResult.sourceKind) {
                    LyricsSourceKind.PERSONAL -> strings.lyricsSourceMine()
                    LyricsSourceKind.CUSTOM -> "Custom · ${lyricsResult.sourceLabel.orEmpty()}".trimEnd(' ', '·')
                    LyricsSourceKind.AI -> "AI"
                    LyricsSourceKind.LRCLIB -> "LRCLIB"
                    LyricsSourceKind.OFFICIAL -> null
                }
                LyricsResult.Unavailable -> null
            }
            if ((lyricsResult is LyricsResult.Synced || lyricsResult is LyricsResult.Plain) && (onEditLyrics != null || onOpenCustomLyrics != null || sourceCaption != null || !circular)) {
                val clipboard = LocalClipboardManager.current
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = if (circular) 18.dp else 4.dp, start = 12.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (sourceCaption != null) {
                        Text(
                            text = sourceCaption,
                            fontSize = 10.5.sp,
                            color = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        )
                    }
                    if (!circular) {
                        val copyText = remember(lyricsResult) { extractCopyableLyrics(lyricsResult) }
                        if (copyText.isNotEmpty()) {
                            IconButton(
                                onClick = { clipboard.setText(AnnotatedString(copyText)) },
                                modifier = Modifier.size(26.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = strings.copyLyricsAction,
                                    tint = colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                    if (onEditLyrics != null) {
                        IconButton(
                            onClick = onEditLyrics,
                            modifier = Modifier.size(26.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = strings.editLyricsAction(),
                                tint = colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    if (onOpenCustomLyrics != null) {
                        IconButton(
                            onClick = onOpenCustomLyrics,
                            modifier = Modifier.size(26.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lyrics,
                                contentDescription = strings.customLyricsTitle(),
                                tint = colorScheme.primary.copy(alpha = 0.82f),
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricLineRow(
    line: LrcLine,
    isActive: Boolean,
    circular: Boolean,
    distanceFromActive: Int,
    circularShadowStyle: TextStyle,
    onSeekToMs: ((Long) -> Unit)?,
) {
    val colorScheme = MaterialTheme.colorScheme
    if (circular) {
        val targetAlpha = when {
            isActive -> 1f
            distanceFromActive == 1 -> 0.68f
            else -> 0.38f
        }
        val lineAlphaState = animateFloatAsState(
            targetValue = targetAlpha,
            animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing),
            label = "lyricLineAlpha",
        )
        val lineScaleState = animateFloatAsState(
            targetValue = when {
                isActive -> 1.06f
                distanceFromActive == 1 -> 0.86f
                else -> 0.78f
            },
            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 240f),
            label = "lyricLineScale",
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .then(
                    if (onSeekToMs != null) Modifier.clickable { onSeekToMs(line.timeMs) } else Modifier,
                )
                .padding(horizontal = 10.dp, vertical = 7.dp)
                .graphicsLayer {
                    val s = lineScaleState.value
                    scaleX = s
                    scaleY = s
                    alpha = lineAlphaState.value
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = line.text,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 25.sp,
                textAlign = TextAlign.Center,
                color = colorScheme.onSurface,
                style = circularShadowStyle,
            )
        }
    } else {
        val targetTextColor = if (isActive) colorScheme.onSurface else colorScheme.onSurfaceVariant.copy(alpha = 0.74f)
        val textColor by animateColorAsState(
            targetValue = targetTextColor,
            animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing),
            label = "lyricLineColor",
        )
        val timeLabel = remember(line.timeMs) { formatDurationMs(line.timeMs) }
        val lineScaleState = animateFloatAsState(
            targetValue = if (isActive) 1.04f else 0.88f,
            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
            label = "listLyricScale",
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (isActive) colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent,
                )
                .then(
                    if (onSeekToMs != null) Modifier.clickable { onSeekToMs(line.timeMs) } else Modifier,
                )
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DisableSelection {
                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isActive) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                )
            }
            // Fixed fontSize/fontWeight avoids TextLayout relayout jitter when active lyric line advances.
            Text(
                text = line.text,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 24.sp,
                color = textColor,
                modifier = Modifier.graphicsLayer {
                    val s = lineScaleState.value
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0f, 0.5f)
                },
            )
        }
    }
}
