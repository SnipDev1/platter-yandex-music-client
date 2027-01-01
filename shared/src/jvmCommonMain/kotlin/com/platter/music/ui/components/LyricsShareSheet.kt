package com.platter.music.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlin.math.roundToInt

internal const val MAX_SHARE_LYRIC_LINES = 8

private const val BG_COVER_GRADIENT = 0
private const val BG_OBSIDIAN = 1
private const val BG_SOFT_LIGHT = 2
private const val BG_BLURRED_COVER = 3
private const val BG_SUNSET = 4
private const val BG_OCEAN = 5
private const val BG_VIOLET = 6
private const val BG_EMERALD = 7
private const val BG_CUSTOM_PHOTO = 8

private enum class LyricsShareStep { SELECT, PREVIEW }
private enum class ShareCardMode { SONG, LYRICS }
private enum class CustomizerTab { BACKGROUND, STICKERS, STYLE }
private enum class ShareFontSize(val label: String, val spValue: Float, val lineHeightValue: Float) {
    SMALL("S", 17f, 23f),
    MEDIUM("M", 21f, 28f),
    LARGE("L", 25f, 32f),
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
    "✨", "🔥", "❤️", "💖", "🌙", "🌸",
    "💫", "🎵", "🎧", "☁️", "🦋", "🌈",
    "💎", "⚡", "🍃", "🪩", "🥹", "💯",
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
): String = selected.sorted().mapNotNull { lines.getOrNull(it) }.joinToString("\n")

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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LyricsShareSheet(
    track: Track,
    lyricsResult: LyricsResult,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    val scope = rememberCoroutineScope()

    val lines = remember(lyricsResult) { extractShareableLyricLines(lyricsResult) }
    var step by remember(track.id, lyricsResult) { mutableStateOf(LyricsShareStep.SELECT) }
    var selectedIndices by remember(track.id, lyricsResult) {
        mutableStateOf(
            if (lines.isNotEmpty()) (0 until minOf(3, lines.size)).toSet() else emptySet(),
        )
    }
    var cardMode by remember(track.id) { mutableStateOf(ShareCardMode.LYRICS) }
    var activeTab by remember { mutableStateOf(CustomizerTab.BACKGROUND) }
    var bgPreset by remember(track.id) { mutableIntStateOf(BG_COVER_GRADIENT) }
    var customPhotoBytes by remember(track.id) { mutableStateOf<ByteArray?>(null) }
    var photoDim by remember { mutableFloatStateOf(0.36f) }
    var textAlign by remember { mutableStateOf(TextAlign.Start) }
    var fontSize by remember { mutableStateOf(ShareFontSize.MEDIUM) }
    var stickers by remember(track.id) { mutableStateOf<List<PlacedLyricsSticker>>(emptyList()) }
    var nextStickerId by remember { mutableIntStateOf(1) }
    var isExporting by remember { mutableStateOf(false) }
    var isCapturingCard by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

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
        if (step == LyricsShareStep.PREVIEW) {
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
            delay(2600L)
            statusMessage = null
        }
    }

    val swatches = remember(colorScheme.primary, colorScheme.secondary) {
        val pri = colorScheme.primary
        val sec = colorScheme.secondary
        listOf(
            CardBgSwatch(BG_COVER_GRADIENT, listOf(lerp(pri, Color(0xFF151822), 0.34f), lerp(sec, Color(0xFF0C0E14), 0.56f)), isLight = pri.luminance() > 0.62f),
            CardBgSwatch(BG_OBSIDIAN, listOf(Color(0xFF23252C), Color(0xFF111216)), isLight = false),
            CardBgSwatch(BG_SOFT_LIGHT, listOf(Color(0xFFF3F4F6), Color(0xFFDCDFE5)), isLight = true),
            CardBgSwatch(BG_BLURRED_COVER, listOf(lerp(pri, Color(0xFF181A22), 0.45f), Color(0xFF0F1117)), isLight = false),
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
    val sheetShape = RoundedCornerShape(26.dp)
    val selectScroll = remember { androidx.compose.foundation.lazy.LazyListState() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = openAnim.value.coerceIn(0f, 1f) }
            .background(baseScrim.copy(alpha = 0.88f))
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
                .widthIn(max = 540.dp)
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                        .clickable {
                            if (step == LyricsShareStep.PREVIEW) step = LyricsShareStep.SELECT else triggerDismiss()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (uiActions.isDesktop && step == LyricsShareStep.SELECT) Icons.Rounded.Close else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = strings.close,
                        tint = colorScheme.onSurface,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = if (step == LyricsShareStep.SELECT) strings.lyricsShareSelectTitle else strings.lyricsShareAction,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (step == LyricsShareStep.SELECT) {
                        Text(
                            text = strings.lyricsLinesSelectedCount(selectedIndices.size, MAX_SHARE_LYRIC_LINES),
                            fontSize = 12.sp,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }

                Spacer(modifier = Modifier.size(38.dp))
            }

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    if (targetState == LyricsShareStep.PREVIEW) {
                        (slideInHorizontally { it / 4 } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally { -it / 4 } + fadeOut(tween(180)))
                    } else {
                        (slideInHorizontally { -it / 4 } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally { it / 4 } + fadeOut(tween(180)))
                    }
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                label = "lyricsShareStep",
            ) { currentStep ->
                if (currentStep == LyricsShareStep.SELECT) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = selectScroll,
                            modifier = Modifier
                                .fillMaxSize()
                                .platterJellyOverscroll(allowStartBounce = uiActions.isDesktop, allowEndBounce = true),
                            contentPadding = PaddingValues(top = 6.dp, bottom = 84.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            itemsIndexed(lines, key = { idx, _ -> idx }) { idx, line ->
                                val isSelected = idx in selectedIndices
                                val pillBg = if (isSelected) {
                                    Color.White.copy(alpha = 0.96f)
                                } else {
                                    Color.White.copy(alpha = 0.08f)
                                }
                                val pillFg = if (isSelected) {
                                    Color(0xFF14161A)
                                } else {
                                    Color.White.copy(alpha = 0.72f)
                                }
                                val pillBorder = if (isSelected) {
                                    BorderStroke(1.dp, Color.White)
                                } else {
                                    BorderStroke(0.7.dp, Color.White.copy(alpha = 0.12f))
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
                                    Text(
                                        text = line,
                                        fontSize = 18.sp,
                                        lineHeight = 23.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = pillFg,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                    )
                                }
                            }
                        }

                        // Continue pill
                        val canContinue = selectedIndices.isNotEmpty()
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 10.dp)
                                .clip(CircleShape)
                                .clickable(enabled = canContinue) {
                                    cardMode = ShareCardMode.LYRICS
                                    step = LyricsShareStep.PREVIEW
                                },
                            shape = CircleShape,
                            color = if (canContinue) Color.White else Color.White.copy(alpha = 0.22f),
                            shadowElevation = if (canContinue) 10.dp else 0.dp,
                        ) {
                            Text(
                                text = strings.lyricsShareContinue,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (canContinue) Color(0xFF14161A) else Color.White.copy(alpha = 0.55f),
                                modifier = Modifier.padding(horizontal = 28.dp, vertical = 12.dp),
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(modifier = Modifier.height(6.dp))

                        // Captured Share Card Preview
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
                            stickers = stickers,
                            isCapturing = isCapturingCard,
                            onMoveSticker = { id, newX, newY ->
                                stickers = stickers.map {
                                    if (it.id == id) it.copy(xFrac = newX.coerceIn(0.06f, 0.94f), yFrac = newY.coerceIn(0.06f, 0.94f)) else it
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .widthIn(max = 336.dp)
                                .drawWithContent {
                                    cardLayer.record {
                                        this@drawWithContent.drawContent()
                                    }
                                    drawLayer(cardLayer)
                                },
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // Song | Lyrics segmented toggle
                        Row(
                            modifier = Modifier
                                .width(236.dp)
                                .height(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.10f))
                                .border(0.8.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                                .padding(3.dp),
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
                                        .background(if (selected) Color.White else Color.Transparent)
                                        .clickable { cardMode = mode },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) Color(0xFF14161A) else colorScheme.onSurface,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }

                        if (cardMode == ShareCardMode.LYRICS) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .border(0.8.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                    .clickable { step = LyricsShareStep.SELECT }
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = null,
                                    tint = colorScheme.onSurface,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = strings.lyricsShareEditAction,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colorScheme.onSurface,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Customizer glass panel
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(
                                    cornerRadius = 22.dp,
                                    isDark = deckColors.isDark,
                                    tint = colorScheme.primary,
                                    strong = false,
                                    useContentBackdrop = false,
                                    blurRadius = 10.dp,
                                    refractionThickness = 10.dp,
                                    shapeOverride = RoundedCornerShape(22.dp),
                                ),
                            shape = RoundedCornerShape(22.dp),
                            color = Color.White.copy(alpha = 0.07f),
                            border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.14f)),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                // Tabs
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                                                .clip(CircleShape)
                                                .background(if (isTabActive) colorScheme.primary.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f))
                                                .border(
                                                    0.8.dp,
                                                    if (isTabActive) colorScheme.primary.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.10f),
                                                    CircleShape,
                                                )
                                                .clickable { activeTab = tab }
                                                .padding(horizontal = 8.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center,
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = null,
                                                tint = if (isTabActive) colorScheme.primary else colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(15.dp),
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = label,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isTabActive) colorScheme.onSurface else colorScheme.onSurfaceVariant,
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
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            // Custom photo picker chip
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (bgPreset == BG_CUSTOM_PHOTO) colorScheme.primary.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.10f),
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
                                            }

                                            swatches.forEach { sw ->
                                                val selected = bgPreset == sw.id
                                                Box(
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(CircleShape)
                                                        .background(Brush.linearGradient(sw.colors))
                                                        .border(
                                                            width = if (selected) 2.4.dp else 1.dp,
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
                                                            modifier = Modifier.size(18.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    CustomizerTab.STICKERS -> {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = strings.lyricsShareStickersHint,
                                                fontSize = 11.5.sp,
                                                color = colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (stickers.isNotEmpty()) {
                                                Row(
                                                    modifier = Modifier
                                                        .clip(CircleShape)
                                                        .clickable { stickers = emptyList() }
                                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.DeleteOutline,
                                                        contentDescription = null,
                                                        tint = colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(14.dp),
                                                    )
                                                    Text(
                                                        text = strings.lyricsShareClearStickers,
                                                        fontSize = 11.5.sp,
                                                        color = colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }
                                        }
                                        FlowRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            LYRICS_SHARE_STICKERS.forEach { emoji ->
                                                Box(
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(Color.White.copy(alpha = 0.08f))
                                                        .clickable {
                                                            val offsetIdx = stickers.size % 6
                                                            stickers = stickers + PlacedLyricsSticker(
                                                                id = nextStickerId++,
                                                                emoji = emoji,
                                                                xFrac = (0.76f - offsetIdx * 0.11f).coerceIn(0.18f, 0.86f),
                                                                yFrac = (0.20f + offsetIdx * 0.12f).coerceIn(0.18f, 0.84f),
                                                            )
                                                        },
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(text = emoji, fontSize = 20.sp)
                                                }
                                            }
                                        }
                                    }

                                    CustomizerTab.STYLE -> {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            listOf(
                                                TextAlign.Start to strings.lyricsShareAlignLeft,
                                                TextAlign.Center to strings.lyricsShareAlignCenter,
                                            ).forEach { (align, label) ->
                                                val sel = textAlign == align
                                                val fg = if (sel) Color(0xFF14161A) else colorScheme.onSurface
                                                Row(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(CircleShape)
                                                        .background(if (sel) Color.White else Color.White.copy(alpha = 0.08f))
                                                        .clickable { textAlign = align }
                                                        .padding(vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.Center,
                                                ) {
                                                    AlignLinesGlyph(
                                                        centered = align == TextAlign.Center,
                                                        tint = fg,
                                                        modifier = Modifier.size(15.dp),
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = label,
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = fg,
                                                    )
                                                }
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = strings.lyricsShareSizeLabel,
                                                fontSize = 12.sp,
                                                color = colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f),
                                            )
                                            ShareFontSize.entries.forEach { opt ->
                                                val sel = fontSize == opt
                                                Box(
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .clip(CircleShape)
                                                        .background(if (sel) Color.White else Color.White.copy(alpha = 0.08f))
                                                        .clickable { fontSize = opt },
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        text = opt.label,
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (sel) Color(0xFF14161A) else colorScheme.onSurface,
                                                    )
                                                }
                                            }
                                        }

                                        if (bgPreset == BG_CUSTOM_PHOTO || bgPreset == BG_BLURRED_COVER) {
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = strings.lyricsShareDimLabel,
                                                    fontSize = 12.sp,
                                                    color = colorScheme.onSurfaceVariant,
                                                )
                                                Slider(
                                                    value = photoDim,
                                                    onValueChange = { photoDim = it },
                                                    valueRange = 0f..0.72f,
                                                    colors = SliderDefaults.colors(
                                                        thumbColor = Color.White,
                                                        activeTrackColor = colorScheme.primary,
                                                        inactiveTrackColor = Color.White.copy(alpha = 0.18f),
                                                    ),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (statusMessage != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = CircleShape,
                                color = colorScheme.primary.copy(alpha = 0.22f),
                                border = BorderStroke(0.8.dp, colorScheme.primary.copy(alpha = 0.55f)),
                            ) {
                                Text(
                                    text = statusMessage.orEmpty(),
                                    fontSize = 12.sp,
                                    color = colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Bottom action bar: Copy link | Save | Share
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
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
                                containerColor = colorScheme.primary,
                                contentColor = colorScheme.onPrimary,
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
    }
}

@Composable
private fun AlignLinesGlyph(
    centered: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    androidx.compose.foundation.Canvas(modifier = modifier) {
        val sw = size.height * 0.13f
        val r = androidx.compose.ui.geometry.CornerRadius(sw * 0.5f, sw * 0.5f)
        val widths = floatArrayOf(1f, 0.66f, 0.86f)
        val ys = floatArrayOf(0.20f, 0.50f, 0.80f)
        for (i in 0..2) {
            val w = size.width * widths[i]
            val x = if (centered) (size.width - w) * 0.5f else 0f
            drawRoundRect(
                color = tint,
                topLeft = androidx.compose.ui.geometry.Offset(x, size.height * ys[i] - sw * 0.5f),
                size = androidx.compose.ui.geometry.Size(w, sw),
                cornerRadius = r,
            )
        }
    }
}

@Composable
private fun ShareActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    enabled: Boolean,
    isBusy: Boolean = false,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .widthIn(min = 76.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(CircleShape)
                .background(containerColor)
                .border(0.8.dp, Color.White.copy(alpha = 0.16f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (isBusy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = contentColor,
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentColor,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Text(
            text = label,
            fontSize = 11.5.sp,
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
    stickers: List<PlacedLyricsSticker>,
    isCapturing: Boolean,
    onMoveSticker: (id: Int, xFrac: Float, yFrac: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalPlatterStrings.current
    val context = LocalPlatformContext.current
    val density = LocalDensity.current
    val fgPrimary = if (useLightText) Color.White else Color(0xFF14161A)
    val fgMuted = if (useLightText) Color.White.copy(alpha = 0.74f) else Color(0xFF14161A).copy(alpha = 0.68f)
    val cardShape = RoundedCornerShape(24.dp)

    Surface(
        modifier = modifier.clip(cardShape),
        shape = cardShape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, if (useLightText) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)),
        shadowElevation = if (isCapturing) 0.dp else 18.dp,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(swatch.colors)),
        ) {
            val cardW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val cardH = constraints.maxHeight.toFloat().takeIf { it > 1f } ?: cardW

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
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (cardMode == ShareCardMode.SONG) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = if (textAlign == TextAlign.Center) Alignment.CenterHorizontally else Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.76f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(fgPrimary.copy(alpha = 0.08f))
                                .align(Alignment.CenterHorizontally),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Album,
                                contentDescription = null,
                                tint = fgMuted.copy(alpha = 0.45f),
                                modifier = Modifier.size(56.dp),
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
                                fontSize = 21.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = fgPrimary,
                                textAlign = textAlign,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (track.artists.isNotBlank()) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "${strings.lyricsShareSongSubtitlePrefix} · ${track.artists}",
                                    fontSize = 13.5.sp,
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
                    // Header row: mini cover + title + "Song · Artist"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(fgPrimary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Album,
                                contentDescription = null,
                                tint = fgMuted.copy(alpha = 0.55f),
                                modifier = Modifier.size(20.dp),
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
                                fontSize = 14.5.sp,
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
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = fgMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Bold lyrics quote
                    Text(
                        text = quote,
                        fontSize = fontSize.spValue.sp,
                        lineHeight = fontSize.lineHeightValue.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = fgPrimary,
                        textAlign = textAlign,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                    )
                }

                // Subtle Platter branding footer
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Album,
                        contentDescription = null,
                        tint = fgPrimary.copy(alpha = 0.85f),
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "Platter",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.3.sp,
                        color = fgPrimary.copy(alpha = 0.85f),
                    )
                }
            }

            // Draggable sticker layer inside card bounds
            val stickerSizePx = with(density) { 42.dp.toPx() }
            stickers.forEach { st ->
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (st.xFrac * cardW - stickerSizePx * 0.5f).roundToInt(),
                                y = (st.yFrac * cardH - stickerSizePx * 0.5f).roundToInt(),
                            )
                        }
                        .size(42.dp)
                        .pointerInput(st.id, cardW, cardH) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                val nx = st.xFrac + dragAmount.x / cardW
                                val ny = st.yFrac + dragAmount.y / cardH
                                onMoveSticker(st.id, nx, ny)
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
