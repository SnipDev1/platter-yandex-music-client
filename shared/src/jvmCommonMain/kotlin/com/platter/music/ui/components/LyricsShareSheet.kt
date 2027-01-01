package com.platter.music.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.Track
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.platform.ShareOutcome
import com.platter.music.platform.buildAmbientCoverImageRequest
import com.platter.music.platform.encodeToPngBytes
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.glassSheetScrimColor
import com.platter.music.ui.theme.liquidGlass
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

internal const val MAX_SHARE_LYRIC_LINES = 5

private const val BG_BLURRED_COVER = 0
private const val BG_COVER_GRADIENT = 1
private const val BG_OBSIDIAN = 2
private const val BG_SOFT_LIGHT = 3
private const val BG_SUNSET = 4
private const val BG_OCEAN = 5
private const val BG_VIOLET = 6
private const val BG_EMERALD = 7
private const val BG_CUSTOM_PHOTO = 8

private enum class LyricsShareStep { SELECT, PREVIEW }
internal enum class ShareCardMode { SONG, LYRICS }
private enum class CustomizerTab { BACKGROUND, STICKERS, STYLE }
private enum class ShareFontSize(val label: String, val spValue: Float, val lineHeightValue: Float) {
    SMALL("S", 16f, 21f),
    MEDIUM("M", 19.5f, 25f),
    LARGE("L", 23f, 29f),
}

@Immutable
private data class PlacedLyricsSticker(
    val id: Int,
    val emoji: String,
    val xFrac: Float,
    val yFrac: Float,
)

@Immutable
private data class CardBgSwatch(
    val id: Int,
    val colors: List<Color>,
    val isLight: Boolean,
)

private val LYRICS_SHARE_STICKERS = listOf(
    "✨", "🔥", "❤️", "💖", "🌙", "🌸", "💫", "🎵",
    "🎧", "☁️", "🦋", "🌈", "💎", "⚡", "🪩", "💯",
)

internal fun extractShareableLyricLines(lyricsResult: LyricsResult): List<String> = when (lyricsResult) {
    is LyricsResult.Synced -> lyricsResult.lines.map { it.text.trim() }.filter { it.isNotEmpty() }
    is LyricsResult.Plain -> lyricsResult.text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    else -> emptyList()
}

internal fun toggleLyricLineSelection(
    selected: Set<Int>,
    index: Int,
    maxLines: Int = MAX_SHARE_LYRIC_LINES,
): Set<Int> {
    if (index < 0) return selected
    return if (index in selected) {
        selected - index
    } else if (selected.size < maxLines) {
        selected + index
    } else {
        selected
    }
}

internal fun formatSelectedLyricsQuote(
    lines: List<String>,
    selected: Set<Int>,
): String {
    val sorted = selected.sorted().filter { it in lines.indices }
    if (sorted.isEmpty()) return ""
    val out = ArrayList<String>(sorted.size * 2)
    for (i in sorted.indices) {
        if (i > 0 && sorted[i] > sorted[i - 1] + 1) {
            out.add("…")
        }
        out.add(lines[sorted[i]])
    }
    return out.joinToString("\n")
}

internal fun mapRootDropToCardFraction(
    dropInRoot: Offset,
    cardBoundsInRoot: Rect,
): Pair<Float, Float>? {
    if (cardBoundsInRoot.width <= 1f || cardBoundsInRoot.height <= 1f) return null
    if (!cardBoundsInRoot.contains(dropInRoot)) return null
    val fx = ((dropInRoot.x - cardBoundsInRoot.left) / cardBoundsInRoot.width).coerceIn(0.06f, 0.94f)
    val fy = ((dropInRoot.y - cardBoundsInRoot.top) / cardBoundsInRoot.height).coerceIn(0.06f, 0.94f)
    return fx to fy
}

internal fun formatLyricsCardFileName(
    track: Track,
    timestampSec: Long = System.currentTimeMillis() / 1000L,
): String {
    val slug = track.title
        .lowercase()
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')
        .take(28)
        .ifBlank { track.id.replace(Regex("[^a-zA-Z0-9]+"), "_").take(16).ifBlank { "track" } }
    return "platter_lyrics_${slug}_$timestampSec.png"
}

@Composable
internal fun LyricsShareSheet(
    track: Track,
    lyricsResult: LyricsResult,
    initialMode: ShareCardMode = ShareCardMode.LYRICS,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val lines = remember(lyricsResult) { extractShareableLyricLines(lyricsResult) }
    val hasLyrics = lines.isNotEmpty()
    val startInLyrics = initialMode == ShareCardMode.LYRICS && hasLyrics

    var step by remember(track.id) {
        mutableStateOf(if (startInLyrics) LyricsShareStep.SELECT else LyricsShareStep.PREVIEW)
    }
    var selectedIndices by remember(track.id, lines) {
        mutableStateOf(
            if (lines.isNotEmpty()) (0 until minOf(3, lines.size)).toSet() else emptySet(),
        )
    }
    var cardMode by remember(track.id) {
        mutableStateOf(if (startInLyrics) ShareCardMode.LYRICS else ShareCardMode.SONG)
    }
    var activeTab by remember { mutableStateOf(CustomizerTab.BACKGROUND) }
    var bgPreset by remember(track.id) {
        mutableIntStateOf(if (track.coverUrl(200) != null) BG_BLURRED_COVER else BG_COVER_GRADIENT)
    }
    var customPhotoBytes by remember(track.id) { mutableStateOf<ByteArray?>(null) }
    var photoDim by remember { mutableFloatStateOf(0.36f) }
    var textAlign by remember { mutableStateOf(TextAlign.Start) }
    var fontSize by remember { mutableStateOf(ShareFontSize.MEDIUM) }
    var stickers by remember(track.id) { mutableStateOf<List<PlacedLyricsSticker>>(emptyList()) }
    var nextStickerId by remember { mutableIntStateOf(1) }
    var isExporting by remember { mutableStateOf(false) }
    var isCapturingCard by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    // Root-coordinate drag state for dragging stickers directly from the bottom tray onto the card.
    var rootOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var cardBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    var draggingTrayEmoji by remember { mutableStateOf<String?>(null) }
    var dragFingerInRoot by remember { mutableStateOf(Offset.Zero) }

    val openAnim = remember { Animatable(0f) }
    var isExiting by remember { mutableStateOf(false) }

    val triggerDismiss: () -> Unit = {
        if (!isExiting) {
            isExiting = true
            scope.launch {
                openAnim.animateTo(0f, tween(240, easing = FastOutSlowInEasing))
                onDismiss()
            }
        }
    }

    PlatformBackHandler {
        if (step == LyricsShareStep.PREVIEW && startInLyrics) {
            step = LyricsShareStep.SELECT
        } else {
            triggerDismiss()
        }
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        openAnim.animateTo(1f, spring(dampingRatio = 0.90f, stiffness = 240f))
    }
    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            delay(2400L)
            statusMessage = null
        }
    }

    // Order requested: custom upload first (separate leading button), then track cover, then auto-detected gradient, then presets.
    val swatches = remember(colorScheme.primary, colorScheme.secondary) {
        val pri = colorScheme.primary
        val sec = colorScheme.secondary
        listOf(
            CardBgSwatch(BG_BLURRED_COVER, listOf(lerp(pri, Color(0xFF181A22), 0.45f), Color(0xFF0F1117)), isLight = false),
            CardBgSwatch(BG_COVER_GRADIENT, listOf(lerp(pri, Color(0xFF151822), 0.34f), lerp(sec, Color(0xFF0C0E14), 0.56f)), isLight = pri.luminance() > 0.62f),
            CardBgSwatch(BG_OBSIDIAN, listOf(Color(0xFF23252C), Color(0xFF111216)), isLight = false),
            CardBgSwatch(BG_SOFT_LIGHT, listOf(Color(0xFFF3F4F6), Color(0xFFDCDFE5)), isLight = true),
            CardBgSwatch(BG_SUNSET, listOf(Color(0xFFB43C54), Color(0xFF531D3F)), isLight = false),
            CardBgSwatch(BG_OCEAN, listOf(Color(0xFF1E4E79), Color(0xFF0C223A)), isLight = false),
            CardBgSwatch(BG_VIOLET, listOf(Color(0xFF5B3B96), Color(0xFF23173E)), isLight = false),
            CardBgSwatch(BG_EMERALD, listOf(Color(0xFF1D6B5A), Color(0xFF0D2E28)), isLight = false),
        )
    }

    val activeSwatch = swatches.firstOrNull { it.id == bgPreset } ?: swatches.first()
    val useLightCardText = if (bgPreset == BG_CUSTOM_PHOTO || bgPreset == BG_BLURRED_COVER) true else !activeSwatch.isLight
    val quote = remember(lines, selectedIndices) { formatSelectedLyricsQuote(lines, selectedIndices) }
    val shareCaption = remember(track, quote, cardMode) {
        val base = buildTrackShareText(track)
        if (cardMode == ShareCardMode.LYRICS && quote.isNotBlank()) "«$quote»\n\n$base" else base
    }

    val cardLayer = rememberGraphicsLayer()
    val captureCardPng: suspend () -> ByteArray? = {
        isCapturingCard = true
        try {
            withFrameNanos { }
            withFrameNanos { }
            cardLayer.toImageBitmap().encodeToPngBytes()
        } catch (_: Throwable) {
            null
        } finally {
            isCapturingCard = false
        }
    }

    val baseScrim = glassSheetScrimColor(deckColors.isDark)
    val selectScroll = remember { LazyListState() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords -> rootOriginInRoot = coords.positionInRoot() }
            .graphicsLayer { alpha = openAnim.value.coerceIn(0f, 1f) }
            .background(baseScrim.copy(alpha = 0.90f))
            .clickable(
                enabled = !isExiting,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Compact top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                        .clickable {
                            if (step == LyricsShareStep.PREVIEW && startInLyrics) step = LyricsShareStep.SELECT else triggerDismiss()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (uiActions.isDesktop && step == LyricsShareStep.SELECT) Icons.Rounded.Close else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = strings.close,
                        tint = colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = if (step == LyricsShareStep.SELECT) strings.lyricsShareSelectTitle else strings.lyricsShareAction,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (step == LyricsShareStep.SELECT) {
                        Text(
                            text = strings.lyricsLinesSelectedCount(selectedIndices.size, MAX_SHARE_LYRIC_LINES),
                            fontSize = 11.5.sp,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }

                Spacer(modifier = Modifier.size(36.dp))
            }

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    if (targetState == LyricsShareStep.PREVIEW) {
                        (slideInHorizontally { it / 4 } + fadeIn(tween(200))) togetherWith
                            (slideOutHorizontally { -it / 4 } + fadeOut(tween(160)))
                    } else {
                        (slideInHorizontally { -it / 4 } + fadeIn(tween(200))) togetherWith
                            (slideOutHorizontally { it / 4 } + fadeOut(tween(160)))
                    }
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                label = "lyricsShareStep",
            ) { currentStep ->
                if (currentStep == LyricsShareStep.SELECT) {
                    Surface(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 4.dp, bottom = 2.dp)
                            .liquidGlass(
                                cornerRadius = 24.dp,
                                isDark = deckColors.isDark,
                                tint = Color.Transparent,
                                strong = false,
                                useContentBackdrop = false,
                                blurRadius = 10.dp,
                                refractionThickness = 12.dp,
                                shapeOverride = RoundedCornerShape(24.dp),
                            ),
                        shape = RoundedCornerShape(24.dp),
                        color = Color.White.copy(alpha = 0.045f),
                        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.13f)),
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    AsyncImage(
                                        model = track.coverUrl(200),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.White.copy(alpha = 0.08f)),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = track.title,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (track.artists.isNotBlank()) {
                                            Text(
                                                text = track.artists,
                                                fontSize = 12.sp,
                                                color = Color.White.copy(alpha = 0.62f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(0.7.dp)
                                        .background(Color.White.copy(alpha = 0.09f)),
                                )
                                LazyColumn(
                                    state = selectScroll,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .platterJellyOverscroll(allowStartBounce = uiActions.isDesktop, allowEndBounce = true),
                                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 78.dp),
                                    verticalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    itemsIndexed(lines, key = { idx, _ -> idx }) { idx, line ->
                                        val isSelected = idx in selectedIndices
                                        val pillBg = if (isSelected) {
                                            Color.White.copy(alpha = 0.17f)
                                        } else {
                                            Color.White.copy(alpha = 0.045f)
                                        }
                                        val pillFg = if (isSelected) {
                                            Color.White
                                        } else {
                                            Color.White.copy(alpha = 0.68f)
                                        }
                                        val pillBorder = if (isSelected) {
                                            BorderStroke(1.dp, Color.White.copy(alpha = 0.36f))
                                        } else {
                                            BorderStroke(0.7.dp, Color.White.copy(alpha = 0.10f))
                                        }
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(16.dp))
                                                .clickable {
                                                    selectedIndices = toggleLyricLineSelection(selectedIndices, idx)
                                                },
                                            shape = RoundedCornerShape(16.dp),
                                            color = pillBg,
                                            border = pillBorder,
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Text(
                                                    text = line,
                                                    fontSize = 15.5.sp,
                                                    lineHeight = 20.5.sp,
                                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                    color = pillFg,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .clip(CircleShape)
                                                        .background(if (isSelected) Color.White.copy(alpha = 0.90f) else Color.White.copy(alpha = 0.06f))
                                                        .border(
                                                            0.8.dp,
                                                            if (isSelected) Color.White else Color.White.copy(alpha = 0.18f),
                                                            CircleShape,
                                                        ),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    if (isSelected) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = null,
                                                            tint = Color(0xFF14161A),
                                                            modifier = Modifier.size(14.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            val canContinue = selectedIndices.isNotEmpty()
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 14.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = canContinue) {
                                        cardMode = ShareCardMode.LYRICS
                                        step = LyricsShareStep.PREVIEW
                                    },
                                shape = CircleShape,
                                color = if (canContinue) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f),
                                border = BorderStroke(
                                    0.9.dp,
                                    if (canContinue) Color.White.copy(alpha = 0.38f) else Color.White.copy(alpha = 0.14f),
                                ),
                                shadowElevation = 0.dp,
                            ) {
                                Text(
                                    text = strings.lyricsShareContinue,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (canContinue) Color.White else Color.White.copy(alpha = 0.45f),
                                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 11.dp),
                                )
                            }
                        }
                    }
                } else {
                    // Zero-scroll layout: card flexibly occupies remaining height while controls stay pinned cleanly below.
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BoxWithConstraints(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            val cardMaxH = (maxHeight - 4.dp).coerceAtLeast(180.dp)
                            val cardMaxW = minOf(maxWidth - 16.dp, 322.dp)
                            LyricsShareCardCanvas(
                                track = track,
                                quote = quote,
                                cardMode = cardMode,
                                bgPreset = bgPreset,
                                swatch = activeSwatch,
                                useLightText = useLightCardText,
                                customPhotoBytes = customPhotoBytes,
                                photoDim = photoDim,
                                textAlign = textAlign,
                                fontSize = fontSize,
                                maxCardHeight = cardMaxH,
                                stickers = stickers,
                                isCapturing = isCapturingCard,
                                isDropTargetActive = draggingTrayEmoji != null &&
                                    cardBoundsInRoot?.contains(dragFingerInRoot) == true,
                                onMoveSticker = { id, newX, newY ->
                                    stickers = stickers.map {
                                        if (it.id == id) it.copy(xFrac = newX, yFrac = newY) else it
                                    }
                                },
                                onReleaseSticker = { id ->
                                    val st = stickers.firstOrNull { it.id == id }
                                    if (st != null) {
                                        if (st.xFrac < -0.10f || st.xFrac > 1.10f || st.yFrac < -0.10f || st.yFrac > 1.10f) {
                                            stickers = stickers.filterNot { it.id == id }
                                        } else {
                                            stickers = stickers.map {
                                                if (it.id == id) {
                                                    it.copy(
                                                        xFrac = it.xFrac.coerceIn(0.06f, 0.94f),
                                                        yFrac = it.yFrac.coerceIn(0.06f, 0.94f),
                                                    )
                                                } else {
                                                    it
                                                }
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .widthIn(max = cardMaxW)
                                    .heightIn(max = cardMaxH)
                                    .onGloballyPositioned { coords ->
                                        cardBoundsInRoot = coords.boundsInRoot()
                                    }
                                    .drawWithContent {
                                        cardLayer.record {
                                            this@drawWithContent.drawContent()
                                        }
                                        drawLayer(cardLayer)
                                    },
                            )

                            if (statusMessage != null) {
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = 6.dp),
                                    shape = CircleShape,
                                    color = Color(0xDD14161A),
                                    border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.24f)),
                                ) {
                                    Text(
                                        text = statusMessage.orEmpty(),
                                        fontSize = 11.5.sp,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }

                        // Compact single row: Song | Lyrics toggle + Edit lyrics
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (hasLyrics) {
                                Row(
                                    modifier = Modifier
                                        .width(184.dp)
                                        .height(34.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.10f))
                                        .border(0.8.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                                        .padding(2.5.dp),
                                ) {
                                    listOf(
                                        ShareCardMode.SONG to strings.lyricsShareModeSong,
                                        ShareCardMode.LYRICS to strings.lyricsShareModeLyrics,
                                    ).forEach { (mode, label) ->
                                        val selected = cardMode == mode
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .clip(CircleShape)
                                                .background(if (selected) Color.White.copy(alpha = 0.18f) else Color.Transparent)
                                                .then(
                                                    if (selected) {
                                                        Modifier.border(0.8.dp, Color.White.copy(alpha = 0.32f), CircleShape)
                                                    } else {
                                                        Modifier
                                                    },
                                                )
                                                .clickable {
                                                    cardMode = mode
                                                    if (mode == ShareCardMode.LYRICS && selectedIndices.isEmpty()) {
                                                        selectedIndices = (0 until minOf(3, lines.size)).toSet()
                                                    }
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = label,
                                                fontSize = 12.5.sp,
                                                lineHeight = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (selected) Color.White else colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                            if (cardMode == ShareCardMode.LYRICS && hasLyrics) {
                                Row(
                                    modifier = Modifier
                                        .height(34.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.08f))
                                        .border(0.8.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                        .clickable { step = LyricsShareStep.SELECT }
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = null,
                                        tint = colorScheme.onSurface,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = strings.lyricsShareEditAction,
                                        fontSize = 12.sp,
                                        lineHeight = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colorScheme.onSurface,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }

                        // Compact glass customizer tray
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(
                                    cornerRadius = 20.dp,
                                    isDark = deckColors.isDark,
                                    tint = Color.Transparent,
                                    strong = false,
                                    useContentBackdrop = false,
                                    blurRadius = 10.dp,
                                    refractionThickness = 10.dp,
                                    shapeOverride = RoundedCornerShape(20.dp),
                                ),
                            shape = RoundedCornerShape(20.dp),
                            color = Color.White.copy(alpha = 0.06f),
                            border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.14f)),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    listOf(
                                        Triple(CustomizerTab.BACKGROUND, Icons.Rounded.AutoAwesome, strings.lyricsShareTabBackground),
                                        Triple(CustomizerTab.STICKERS, Icons.Rounded.Image, strings.lyricsShareTabStickers),
                                        Triple(CustomizerTab.STYLE, Icons.Rounded.Tune, strings.lyricsShareTabStyle),
                                    ).forEach { (tab, icon, label) ->
                                        val isTabActive = activeTab == tab
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(31.dp)
                                                .clip(CircleShape)
                                                .background(if (isTabActive) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.055f))
                                                .border(
                                                    0.8.dp,
                                                    if (isTabActive) Color.White.copy(alpha = 0.32f) else Color.White.copy(alpha = 0.10f),
                                                    CircleShape,
                                                )
                                                .clickable { activeTab = tab }
                                                .padding(horizontal = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center,
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = null,
                                                tint = if (isTabActive) Color.White else colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = label,
                                                fontSize = 11.5.sp,
                                                lineHeight = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isTabActive) Color.White else colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }

                                when (activeTab) {
                                    CustomizerTab.BACKGROUND -> {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            // 1. Custom photo upload
                                            Box(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (bgPreset == BG_CUSTOM_PHOTO) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.10f),
                                                    )
                                                    .border(
                                                        if (bgPreset == BG_CUSTOM_PHOTO) 2.2.dp else 1.dp,
                                                        if (bgPreset == BG_CUSTOM_PHOTO) Color.White else Color.White.copy(alpha = 0.28f),
                                                        CircleShape,
                                                    )
                                                    .clickable {
                                                        uiActions.pickPlaylistCoverImage { result ->
                                                            val bytes = result?.getOrNull()
                                                            if (bytes != null && bytes.isNotEmpty()) {
                                                                customPhotoBytes = bytes
                                                                bgPreset = BG_CUSTOM_PHOTO
                                                            }
                                                        }
                                                    },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (customPhotoBytes != null && bgPreset == BG_CUSTOM_PHOTO) {
                                                    AsyncImage(
                                                        model = customPhotoBytes,
                                                        contentDescription = strings.lyricsShareCustomPhoto,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Image,
                                                        contentDescription = strings.lyricsShareCustomPhoto,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }

                                            // 2. Track cover -> 3. Auto-detected gradient -> rest
                                            swatches.forEach { sw ->
                                                val selected = bgPreset == sw.id
                                                Box(
                                                    modifier = Modifier
                                                        .size(38.dp)
                                                        .clip(CircleShape)
                                                        .background(Brush.linearGradient(sw.colors))
                                                        .border(
                                                            width = if (selected) 2.3.dp else 1.dp,
                                                            color = if (selected) Color.White else Color.White.copy(alpha = 0.26f),
                                                            shape = CircleShape,
                                                        )
                                                        .clickable { bgPreset = sw.id },
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    if (sw.id == BG_BLURRED_COVER) {
                                                        track.coverUrl(200)?.let { url ->
                                                            AsyncImage(
                                                                model = url,
                                                                contentDescription = null,
                                                                contentScale = ContentScale.Crop,
                                                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                                                            )
                                                        }
                                                    }
                                                    if (selected) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = null,
                                                            tint = if (sw.isLight && sw.id != BG_BLURRED_COVER) Color(0xFF14161A) else Color.White,
                                                            modifier = Modifier.size(17.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    CustomizerTab.STICKERS -> {
                                        // 2 compact non-scrolling rows so dragging upward straight onto the card never conflicts with scrolling.
                                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = strings.lyricsShareStickersHint,
                                                    fontSize = 11.sp,
                                                    color = colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                if (stickers.isNotEmpty()) {
                                                    Row(
                                                        modifier = Modifier
                                                            .clip(CircleShape)
                                                            .clickable { stickers = emptyList() }
                                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.DeleteOutline,
                                                            contentDescription = null,
                                                            tint = colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(13.dp),
                                                        )
                                                        Text(
                                                            text = strings.lyricsShareClearStickers,
                                                            fontSize = 11.sp,
                                                            color = colorScheme.onSurfaceVariant,
                                                        )
                                                    }
                                                }
                                            }
                                            val rows = LYRICS_SHARE_STICKERS.chunked(8)
                                            rows.forEach { rowEmojis ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                ) {
                                                    rowEmojis.forEach { emoji ->
                                                        DraggableTraySticker(
                                                            emoji = emoji,
                                                            onDragStart = { startRoot ->
                                                                draggingTrayEmoji = emoji
                                                                dragFingerInRoot = startRoot
                                                            },
                                                            onDragMove = { curRoot ->
                                                                dragFingerInRoot = curRoot
                                                            },
                                                            onDragEnd = { endRoot ->
                                                                val bounds = cardBoundsInRoot
                                                                val mapped = bounds?.let { mapRootDropToCardFraction(endRoot, it) }
                                                                if (mapped != null) {
                                                                    stickers = stickers + PlacedLyricsSticker(
                                                                        id = nextStickerId++,
                                                                        emoji = emoji,
                                                                        xFrac = mapped.first,
                                                                        yFrac = mapped.second,
                                                                    )
                                                                }
                                                                draggingTrayEmoji = null
                                                            },
                                                            onDragCancel = {
                                                                draggingTrayEmoji = null
                                                            },
                                                            onTap = {
                                                                val slot = stickers.size % 6
                                                                stickers = stickers + PlacedLyricsSticker(
                                                                    id = nextStickerId++,
                                                                    emoji = emoji,
                                                                    xFrac = (0.80f - slot * 0.12f).coerceIn(0.16f, 0.86f),
                                                                    yFrac = (0.20f + (slot % 3) * 0.24f).coerceIn(0.16f, 0.84f),
                                                                )
                                                            },
                                                            modifier = Modifier.weight(1f),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    CustomizerTab.STYLE -> {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            listOf(
                                                TextAlign.Start to strings.lyricsShareAlignLeft,
                                                TextAlign.Center to strings.lyricsShareAlignCenter,
                                            ).forEach { (align, label) ->
                                                val sel = textAlign == align
                                                val fg = if (sel) Color.White else colorScheme.onSurfaceVariant
                                                Row(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(32.dp)
                                                        .clip(CircleShape)
                                                        .background(if (sel) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.055f))
                                                        .border(
                                                            0.8.dp,
                                                            if (sel) Color.White.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.10f),
                                                            CircleShape,
                                                        )
                                                        .clickable { textAlign = align }
                                                        .padding(horizontal = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.Center,
                                                ) {
                                                    AlignLinesGlyph(
                                                        centered = align == TextAlign.Center,
                                                        tint = fg,
                                                        modifier = Modifier.size(13.dp),
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = label,
                                                        fontSize = 11.5.sp,
                                                        lineHeight = 13.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = fg,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            ShareFontSize.entries.forEach { opt ->
                                                val sel = fontSize == opt
                                                Box(
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .clip(CircleShape)
                                                        .background(if (sel) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.055f))
                                                        .border(
                                                            0.8.dp,
                                                            if (sel) Color.White.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.10f),
                                                            CircleShape,
                                                        )
                                                        .clickable { fontSize = opt },
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        text = opt.label,
                                                        fontSize = 12.sp,
                                                        lineHeight = 13.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (sel) Color.White else colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }
                                        }

                                        if (bgPreset == BG_CUSTOM_PHOTO || bgPreset == BG_BLURRED_COVER) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().height(28.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Text(
                                                    text = strings.lyricsShareDimLabel,
                                                    fontSize = 11.sp,
                                                    color = colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                )
                                                Slider(
                                                    value = photoDim,
                                                    onValueChange = { photoDim = it },
                                                    valueRange = 0f..0.72f,
                                                    colors = SliderDefaults.colors(
                                                        thumbColor = Color.White,
                                                        activeTrackColor = Color.White.copy(alpha = 0.85f),
                                                        inactiveTrackColor = Color.White.copy(alpha = 0.18f),
                                                    ),
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Compact bottom action bar: Copy link | Save | Share
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 2.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ShareActionButton(
                                icon = Icons.Rounded.ContentCopy,
                                label = strings.lyricsShareCopyLink,
                                containerColor = Color.White.copy(alpha = 0.10f),
                                contentColor = Color.White,
                                enabled = !isExporting,
                                onClick = {
                                    uiActions.copyToClipboard(track.title, shareCaption)
                                    statusMessage = strings.lyricsShareLinkCopied
                                },
                            )
                            ShareActionButton(
                                icon = Icons.Rounded.Download,
                                label = strings.lyricsShareSaveAction,
                                containerColor = Color.White.copy(alpha = 0.10f),
                                contentColor = Color.White,
                                enabled = !isExporting,
                                isBusy = isExporting,
                                onClick = {
                                    scope.launch {
                                        isExporting = true
                                        try {
                                            val png = captureCardPng()
                                            if (png == null) {
                                                statusMessage = strings.lyricsCardExportFailedMsg
                                            } else {
                                                val saved = uiActions.savePngImage(formatLyricsCardFileName(track), png)
                                                statusMessage = if (saved != null) strings.lyricsCardSavedMsg(saved) else strings.lyricsCardExportFailedMsg
                                            }
                                        } finally {
                                            isExporting = false
                                        }
                                    }
                                },
                            )
                            ShareActionButton(
                                icon = Icons.Rounded.Share,
                                label = strings.lyricsShareSendAction,
                                containerColor = Color.White.copy(alpha = 0.22f),
                                contentColor = Color.White,
                                enabled = !isExporting,
                                isBusy = isExporting,
                                onClick = {
                                    scope.launch {
                                        isExporting = true
                                        try {
                                            val png = captureCardPng()
                                            if (png == null) {
                                                statusMessage = strings.lyricsCardExportFailedMsg
                                            } else {
                                                val outcome = uiActions.sharePngImage(
                                                    fileName = formatLyricsCardFileName(track),
                                                    pngBytes = png,
                                                    title = strings.lyricsShareAction,
                                                    caption = shareCaption,
                                                )
                                                when (outcome) {
                                                    is ShareOutcome.CopiedOrSaved -> statusMessage = outcome.message
                                                    ShareOutcome.OpenedSystemShare -> Unit
                                                    null -> statusMessage = strings.lyricsCardExportFailedMsg
                                                }
                                            }
                                        } finally {
                                            isExporting = false
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        // Floating sticker ghost while dragging directly from the bottom tray onto the card.
        val floatingEmoji = draggingTrayEmoji
        if (floatingEmoji != null) {
            val halfPx = with(density) { 26.dp.toPx() }
            val localX = dragFingerInRoot.x - rootOriginInRoot.x - halfPx
            val localY = dragFingerInRoot.y - rootOriginInRoot.y - halfPx
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .zIndex(20f)
                    .offset { IntOffset(localX.roundToInt(), localY.roundToInt()) }
                    .size(52.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = floatingEmoji, fontSize = 36.sp)
            }
        }
    }
}

@Composable
private fun DraggableTraySticker(
    emoji: String,
    onDragStart: (Offset) -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: (Offset) -> Unit,
    onDragCancel: () -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var originInRoot by remember { mutableStateOf(Offset.Zero) }
    val latestStart by rememberUpdatedState(onDragStart)
    val latestMove by rememberUpdatedState(onDragMove)
    val latestEnd by rememberUpdatedState(onDragEnd)
    val latestCancel by rememberUpdatedState(onDragCancel)
    val latestTap by rememberUpdatedState(onTap)

    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .onGloballyPositioned { coords -> originInRoot = coords.positionInRoot() }
            .pointerInput(emoji) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var dragged = false
                    var lastPos = originInRoot + down.position
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            lastPos = originInRoot + change.position
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            if (!dragged && hypot(change.position.x - down.position.x, change.position.y - down.position.y) > slop) {
                                dragged = true
                                latestStart(lastPos)
                            }
                            if (dragged) {
                                change.consume()
                                latestMove(lastPos)
                            }
                        }
                        if (dragged) latestEnd(lastPos) else latestTap()
                    } catch (_: Throwable) {
                        if (dragged) latestCancel()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(text = emoji, fontSize = 18.sp)
    }
}

@Composable
private fun AlignLinesGlyph(
    centered: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val sw = size.height * 0.14f
        val r = CornerRadius(sw * 0.5f, sw * 0.5f)
        val widths = floatArrayOf(1f, 0.66f, 0.86f)
        val ys = floatArrayOf(0.20f, 0.50f, 0.80f)
        for (i in 0..2) {
            val w = size.width * widths[i]
            val x = if (centered) (size.width - w) * 0.5f else 0f
            drawRoundRect(
                color = tint,
                topLeft = Offset(x, size.height * ys[i] - sw * 0.5f),
                size = Size(w, sw),
                cornerRadius = r,
            )
        }
    }
}

@Composable
private fun ShareActionButton(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    enabled: Boolean,
    isBusy: Boolean = false,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
            .widthIn(min = 74.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(containerColor)
                .border(0.8.dp, Color.White.copy(alpha = 0.16f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (isBusy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = contentColor,
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Text(
            text = label,
            fontSize = 11.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White.copy(alpha = 0.88f),
            maxLines = 1,
        )
    }
}

@Composable
private fun LyricsShareCardCanvas(
    track: Track,
    quote: String,
    cardMode: ShareCardMode,
    bgPreset: Int,
    swatch: CardBgSwatch,
    useLightText: Boolean,
    customPhotoBytes: ByteArray?,
    photoDim: Float,
    textAlign: TextAlign,
    fontSize: ShareFontSize,
    maxCardHeight: Dp,
    stickers: List<PlacedLyricsSticker>,
    isCapturing: Boolean,
    isDropTargetActive: Boolean,
    onMoveSticker: (id: Int, xFrac: Float, yFrac: Float) -> Unit,
    onReleaseSticker: (id: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalPlatterStrings.current
    val context = LocalPlatformContext.current
    val density = LocalDensity.current
    val fgPrimary = if (useLightText) Color.White else Color(0xFF14161A)
    val fgMuted = if (useLightText) Color.White.copy(alpha = 0.76f) else Color(0xFF14161A).copy(alpha = 0.68f)
    val cardShape = RoundedCornerShape(22.dp)
    var cardSizePx by remember { mutableStateOf(IntSize(1, 1)) }

    val borderStroke = when {
        isDropTargetActive && !isCapturing -> BorderStroke(2.dp, Color.White.copy(alpha = 0.90f))
        else -> BorderStroke(1.dp, if (useLightText) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f))
    }

    Surface(
        modifier = modifier
            .clip(cardShape)
            .onSizeChanged { cardSizePx = it },
        shape = cardShape,
        color = Color.Transparent,
        border = borderStroke,
        shadowElevation = if (isCapturing) 0.dp else 14.dp,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(swatch.colors)),
        ) {
            if (bgPreset == BG_CUSTOM_PHOTO && customPhotoBytes != null) {
                AsyncImage(
                    model = customPhotoBytes,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(Color.Black.copy(alpha = photoDim)),
                )
            } else if (bgPreset == BG_BLURRED_COVER) {
                val url = track.coverUrl(400)
                if (url != null) {
                    val req = remember(context, url) { buildAmbientCoverImageRequest(context, url) }
                    AsyncImage(
                        model = req,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                    )
                }
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(Color.Black.copy(alpha = photoDim)),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 15.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (cardMode == ShareCardMode.SONG) {
                    val coverCap = (maxCardHeight - 130.dp).coerceIn(108.dp, 224.dp)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = if (textAlign == TextAlign.Center) Alignment.CenterHorizontally else Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(coverCap)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(fgPrimary.copy(alpha = 0.08f))
                                .align(Alignment.CenterHorizontally),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Album,
                                contentDescription = null,
                                tint = fgMuted.copy(alpha = 0.45f),
                                modifier = Modifier.size(50.dp),
                            )
                            track.coverUrl(600)?.let { url ->
                                AsyncImage(
                                    model = url,
                                    contentDescription = track.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        Column(
                            horizontalAlignment = if (textAlign == TextAlign.Center) Alignment.CenterHorizontally else Alignment.Start,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = track.title,
                                fontSize = 19.sp,
                                lineHeight = 23.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = fgPrimary,
                                textAlign = textAlign,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (track.artists.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${strings.lyricsShareSongSubtitlePrefix} · ${track.artists}",
                                    fontSize = 12.5.sp,
                                    lineHeight = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = fgMuted,
                                    textAlign = textAlign,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(fgPrimary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Album,
                                contentDescription = null,
                                tint = fgMuted.copy(alpha = 0.55f),
                                modifier = Modifier.size(18.dp),
                            )
                            track.coverUrl(200)?.let { url ->
                                AsyncImage(
                                    model = url,
                                    contentDescription = track.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                fontSize = 14.sp,
                                lineHeight = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = fgPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val sub = if (track.artists.isNotBlank()) {
                                "${strings.lyricsShareSongSubtitlePrefix} · ${track.artists}"
                            } else {
                                strings.lyricsShareSongSubtitlePrefix
                            }
                            Text(
                                text = sub,
                                fontSize = 11.5.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = fgMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Text(
                        text = quote,
                        fontSize = fontSize.spValue.sp,
                        lineHeight = fontSize.lineHeightValue.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = fgPrimary,
                        textAlign = textAlign,
                        maxLines = 9,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Album,
                        contentDescription = null,
                        tint = fgPrimary.copy(alpha = 0.85f),
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "Platter",
                        fontSize = 11.5.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.3.sp,
                        color = fgPrimary.copy(alpha = 0.85f),
                    )
                }
            }

            // Draggable stickers layer using live remembered state & actual laid-out cardSizePx.
            val stickerSizePx = with(density) { 42.dp.toPx() }
            stickers.forEach { st ->
                val latestSt by rememberUpdatedState(st)
                val latestSize by rememberUpdatedState(cardSizePx)
                val latestMove by rememberUpdatedState(onMoveSticker)
                val latestRelease by rememberUpdatedState(onReleaseSticker)
                Box(
                    modifier = Modifier
                        .offset {
                            val cw = cardSizePx.width.coerceAtLeast(1)
                            val ch = cardSizePx.height.coerceAtLeast(1)
                            IntOffset(
                                x = (st.xFrac * cw - stickerSizePx * 0.5f).roundToInt(),
                                y = (st.yFrac * ch - stickerSizePx * 0.5f).roundToInt(),
                            )
                        }
                        .size(42.dp)
                        .pointerInput(st.id) {
                            detectDragGestures(
                                onDragEnd = { latestRelease(latestSt.id) },
                                onDragCancel = { latestRelease(latestSt.id) },
                            ) { change, dragAmount ->
                                change.consume()
                                val cw = latestSize.width.toFloat().coerceAtLeast(1f)
                                val ch = latestSize.height.toFloat().coerceAtLeast(1f)
                                latestMove(
                                    latestSt.id,
                                    latestSt.xFrac + dragAmount.x / cw,
                                    latestSt.yFrac + dragAmount.y / ch,
                                )
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = st.emoji, fontSize = 30.sp)
                }
            }
        }
    }
}
