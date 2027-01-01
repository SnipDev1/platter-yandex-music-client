package com.platter.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.platter.music.domain.AlbumListeningStats
import com.platter.music.domain.ArtistListeningStats
import com.platter.music.domain.ListeningStatsCalculator
import com.platter.music.domain.ListeningStatsSnapshot
import com.platter.music.domain.MonthlyBucket
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.TrackDetailedAnalytics
import com.platter.music.domain.TrackListeningStats
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.Track
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.platform.PlatformBackHandler
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import com.platter.music.ui.theme.LocalModerateGlass
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.glassSheetScrimColor
import com.platter.music.ui.theme.liquidGlass
import com.platter.music.ui.theme.liquidGlassSurface
import com.platter.music.ui.theme.modalGlassContainerColor
import java.util.Locale
import androidx.compose.ui.input.pointer.util.VelocityTracker
import com.platter.music.platform.desktopRightClick
import com.platter.music.ui.theme.formatDurationMs
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private fun formatRibbonCount(count: Int): String = when {
    count >= 10_000 -> "${count / 1000}K"
    count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1000f)
    else -> count.toString()
}

private fun ribbonColorsForCount(count: Int): Triple<Color, Color, Color> = when {
    count >= 100 -> Triple(Color(0xFFB46BFF), Color(0xFF6929B0), Color.White) // Royal Amethyst
    count >= 40 -> Triple(Color(0xFFFF5252), Color(0xFFA31515), Color.White)  // Ruby Crimson
    count >= 15 -> Triple(Color(0xFFEAF4FF), Color(0xFF9AC2E4), Color(0xFF0E233A)) // Optical Crystal
    count >= 5 -> Triple(Color(0xFFAEC0D4), Color(0xFF5C6C7E), Color(0xFF0E141B))  // Brushed Silver
    count >= 1 -> Triple(Color(0xFFF6CB47), Color(0xFFB37D0D), Color(0xFF1D1402))  // Metallic Gold
    else -> Triple(Color(0xFF4A4A54), Color(0xFF2D2D34), Color(0xFFD0D0DA))   // Graphite
}

enum class RibbonCorner {
    TOP_START,
    TOP_END,
}

/**
 * Hit-test strictly inside the drawn diagonal ribbon strip (outerEdge 0.26..innerEdge 0.75 + ~2% cushion)
 * so empty pixels inside the bounding square pass clicks through to underlying covers/rows.
 */
internal fun isPointInRibbonBand(
    x: Float,
    y: Float,
    sizePx: Float,
    corner: RibbonCorner,
): Boolean {
    if (sizePx <= 0f || x !in 0f..sizePx || y !in 0f..sizePx) return false
    val dx = if (corner == RibbonCorner.TOP_END) sizePx - x else x
    val diagonalOffset = dx + y
    return diagonalOffset in (sizePx * 0.24f)..(sizePx * 0.78f)
}

/**
 * Realistic diagonal corner ribbon placed at TopStart or TopEnd of a cover or turntable deck.
 * Renders the period label ("мес", "год", "всё") subtly as part of the ribbon background texture
 * so the play count number gets full centered breathing room.
 */
@Composable
fun PlayCountCornerRibbon(
    count: Int,
    period: PlayStatsPeriod,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 54.dp,
    compact: Boolean = false,
    corner: RibbonCorner = RibbonCorner.TOP_END,
    beatPulseProvider: () -> Float = { 0f },
    beatGlowColor: Color = Color.Transparent,
) {
    val strings = LocalPlatterStrings.current
    val (topCol, botCol, textCol) = remember(count) { ribbonColorsForCount(count) }
    val countStr = remember(count) { formatRibbonCount(count) }
    val periodWatermark = remember(period, strings) {
        strings.statsPeriodShort(period).lowercase(Locale.getDefault())
    }
    val textMeasurer = rememberTextMeasurer(cacheSize = 16)
    var isPressed by remember { mutableStateOf(false) }
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    val viewConfiguration = LocalViewConfiguration.current

    Box(
        modifier = modifier
            .size(size)
            .semantics {
                role = Role.Button
                contentDescription = "$countStr ${strings.statsPeriodShort(period)}"
            }
            .pointerInput(corner) {
                val touchSlop = viewConfiguration.touchSlop
                val longPressTimeoutMs = viewConfiguration.longPressTimeoutMillis
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val boxSize = this.size.width.toFloat()
                    if (!isPointInRibbonBand(down.position.x, down.position.y, boxSize, corner)) {
                        return@awaitEachGesture
                    }
                    down.consume()
                    isPressed = true
                    val startPos = down.position
                    val deadline = (System.nanoTime() / 1_000_000L) + longPressTimeoutMs
                    try {
                        while (true) {
                            val remaining = (deadline - (System.nanoTime() / 1_000_000L)).coerceAtLeast(1L)
                            val event = withTimeoutOrNull(remaining) {
                                awaitPointerEvent()
                            }
                            if (event == null) {
                                isPressed = false
                                currentOnLongClick()
                                do {
                                    val upEvent = awaitPointerEvent()
                                    upEvent.changes.forEach { it.consume() }
                                } while (upEvent.changes.any { it.pressed })
                                break
                            }
                            val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                            if (change == null || change.isConsumed) {
                                isPressed = false
                                break
                            }
                            if (!change.pressed) {
                                change.consume()
                                isPressed = false
                                if (isPointInRibbonBand(change.position.x, change.position.y, boxSize, corner)) {
                                    currentOnClick()
                                }
                                break
                            }
                            if ((change.position - startPos).getDistance() > touchSlop) {
                                isPressed = false
                                break
                            }
                        }
                    } finally {
                        isPressed = false
                    }
                }
            },
    ) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = this.size.width
                    val outerEdge = w * 0.26f
                    val innerEdge = w * 0.75f
                    val fold = w * 0.055f

                    fun mx(xFromRightCornerSpace: Float): Float =
                        if (corner == RibbonCorner.TOP_END) xFromRightCornerSpace else w - xFromRightCornerSpace

                    val leftFold = Path().apply {
                        moveTo(mx(w - innerEdge - fold), 0f)
                        lineTo(mx(w - innerEdge), 0f)
                        lineTo(mx(w - innerEdge), fold)
                        close()
                    }
                    val rightFold = Path().apply {
                        moveTo(mx(w), innerEdge - fold)
                        lineTo(mx(w), innerEdge)
                        lineTo(mx(w - fold), innerEdge - fold)
                        close()
                    }
                    val flapCol = Color.Black.copy(alpha = 0.45f)

                    val shadowPath = Path().apply {
                        moveTo(mx(w - innerEdge), 1.5.dp.toPx())
                        lineTo(mx(w - outerEdge), 1.5.dp.toPx())
                        lineTo(mx(w - 1.5.dp.toPx()), outerEdge)
                        lineTo(mx(w - 1.5.dp.toPx()), innerEdge)
                        close()
                    }
                    val shadowColor = Color.Black.copy(alpha = 0.34f)

                    val ribbonPath = Path().apply {
                        moveTo(mx(w - innerEdge), 0f)
                        lineTo(mx(w - outerEdge), 0f)
                        lineTo(mx(w), outerEdge)
                        lineTo(mx(w), innerEdge)
                        close()
                    }
                    val isDiamondRibbon = count in 15..39
                    val ribbonBrush = if (isDiamondRibbon) {
                        Brush.linearGradient(
                            0.00f to Color(0xFFB8D4F0),
                            0.28f to Color(0xFFF9FCFF),
                            0.55f to Color(0xFFDCEBF8),
                            0.80f to Color(0xFFF3F8FE),
                            1.00f to Color(0xFF96BAE0),
                            start = Offset.Zero,
                            end = Offset(w, w),
                        )
                    } else {
                        Brush.linearGradient(colors = listOf(topCol, botCol))
                    }
                    val diamondFacetA = if (isDiamondRibbon) {
                        Path().apply {
                            moveTo(mx(w - innerEdge), 0f)
                            lineTo(mx(w - (outerEdge + innerEdge) * 0.5f), 0f)
                            lineTo(mx(w - outerEdge * 0.6f), innerEdge * 0.62f)
                            close()
                        }
                    } else {
                        null
                    }
                    val diamondFacetB = if (isDiamondRibbon) {
                        Path().apply {
                            moveTo(mx(w - outerEdge), 0f)
                            lineTo(mx(w), outerEdge)
                            lineTo(mx(w - (outerEdge + innerEdge) * 0.42f), (outerEdge + innerEdge) * 0.42f)
                            close()
                        }
                    } else {
                        null
                    }
                    val midOffset = (outerEdge + innerEdge) * 0.5f
                    val cx = mx(w - midOffset * 0.5f)
                    val cy = midOffset * 0.5f
                    val rotDeg = if (corner == RibbonCorner.TOP_END) 45f else -45f

                    val watermarkPx = (w * 0.13f).coerceAtLeast(3.8.dp.toPx())
                    val watermarkCol = textCol.copy(alpha = 0.25f)
                    val watermarkLayout = textMeasurer.measure(
                        text = periodWatermark,
                        style = TextStyle(
                            color = watermarkCol,
                            fontSize = watermarkPx.toSp(),
                            fontWeight = FontWeight.Bold,
                        ),
                        softWrap = false,
                        maxLines = 1,
                    )
                    val wingX = w * 0.22f
                    val bandY = w * 0.088f
                    val wmHalfW = watermarkLayout.size.width / 2f
                    val wmHalfH = watermarkLayout.size.height / 2f
                    val watermarkOffsets = arrayOf(
                        Offset(cx - wingX - wmHalfW, cy - bandY - wmHalfH),
                        Offset(cx + wingX - wmHalfW, cy - bandY - wmHalfH),
                        Offset(cx - wingX - wmHalfW, cy + bandY - wmHalfH),
                        Offset(cx + wingX - wmHalfW, cy + bandY - wmHalfH),
                        Offset(cx - wmHalfW, cy - w * 0.102f - wmHalfH),
                        Offset(cx - wmHalfW, cy + w * 0.102f - wmHalfH),
                    )

                    val countPx = when {
                        compact && countStr.length >= 4 -> w * 0.175f
                        compact && countStr.length == 3 -> w * 0.205f
                        compact -> w * 0.24f
                        countStr.length >= 4 -> w * 0.195f
                        countStr.length == 3 -> w * 0.23f
                        else -> w * 0.265f
                    }
                    val countShadow = if (textCol == Color.White) {
                        Shadow(
                            color = Color.Black.copy(alpha = 96f / 255f),
                            offset = Offset(0f, 1f),
                            blurRadius = 2.5f,
                        )
                    } else {
                        null
                    }
                    val countLayout = textMeasurer.measure(
                        text = countStr,
                        style = TextStyle(
                            color = textCol,
                            fontSize = countPx.toSp(),
                            fontWeight = FontWeight.Bold,
                            shadow = countShadow,
                        ),
                        softWrap = false,
                        maxLines = 1,
                    )
                    val countTopLeft = Offset(
                        x = cx - countLayout.size.width / 2f,
                        y = cy - countLayout.size.height / 2f,
                    )

                    val topSeamStart = Offset(mx(w - outerEdge), 0.7.dp.toPx())
                    val topSeamEnd = Offset(mx(w - 0.7.dp.toPx()), outerEdge)
                    val botSeamStart = Offset(mx(w - innerEdge), 0.7.dp.toPx())
                    val botSeamEnd = Offset(mx(w - 0.7.dp.toPx()), innerEdge)
                    val seamStrokePx = 0.8.dp.toPx()
                    val halfStroke = 0.75.dp.toPx()

                    onDrawBehind {
                        drawPath(leftFold, color = flapCol)
                        drawPath(rightFold, color = flapCol)
                        drawPath(shadowPath, color = shadowColor)

                        clipPath(ribbonPath) {
                            drawPath(path = ribbonPath, brush = ribbonBrush)
                            if (diamondFacetA != null && diamondFacetB != null) {
                                drawPath(path = diamondFacetA, color = Color.White.copy(alpha = 0.34f))
                                drawPath(path = diamondFacetB, color = Color(0xFF67E8F9).copy(alpha = 0.24f))
                            }
                            if (isPressed) {
                                drawPath(path = ribbonPath, color = Color.White.copy(alpha = 0.24f))
                            }
                            rotate(degrees = rotDeg, pivot = Offset(cx, cy)) {
                                for (pos in watermarkOffsets) {
                                    drawText(textLayoutResult = watermarkLayout, topLeft = pos)
                                }
                            }
                        }

                        drawLine(
                            color = Color.White.copy(alpha = 0.32f),
                            start = topSeamStart,
                            end = topSeamEnd,
                            strokeWidth = seamStrokePx,
                        )
                        drawLine(
                            color = Color.Black.copy(alpha = 0.25f),
                            start = botSeamStart,
                            end = botSeamEnd,
                            strokeWidth = seamStrokePx,
                        )

                        val beat = beatPulseProvider().coerceIn(0f, 1f)
                        if (beat > 0.02f && beatGlowColor.alpha > 0.01f) {
                            val softAlpha = (0.36f * beat).coerceIn(0f, 0.42f)
                            val softWidth = (1.6.dp + 3.2.dp * beat).toPx()
                            val coreAlpha = (0.88f * beat).coerceIn(0f, 0.90f)
                            val coreWidth = (1.0.dp + 1.0.dp * beat).toPx()

                            drawLine(
                                color = beatGlowColor.copy(alpha = softAlpha),
                                start = Offset(mx(w - innerEdge), halfStroke),
                                end = Offset(mx(w - outerEdge), halfStroke),
                                strokeWidth = softWidth,
                                cap = StrokeCap.Round,
                            )
                            drawLine(
                                color = beatGlowColor.copy(alpha = coreAlpha),
                                start = Offset(mx(w - innerEdge), halfStroke),
                                end = Offset(mx(w - outerEdge), halfStroke),
                                strokeWidth = coreWidth,
                                cap = StrokeCap.Round,
                            )

                            drawLine(
                                color = beatGlowColor.copy(alpha = softAlpha),
                                start = Offset(mx(w - halfStroke), outerEdge),
                                end = Offset(mx(w - halfStroke), innerEdge),
                                strokeWidth = softWidth,
                                cap = StrokeCap.Round,
                            )
                            drawLine(
                                color = beatGlowColor.copy(alpha = coreAlpha),
                                start = Offset(mx(w - halfStroke), outerEdge),
                                end = Offset(mx(w - halfStroke), innerEdge),
                                strokeWidth = coreWidth,
                                cap = StrokeCap.Round,
                            )

                            drawLine(
                                color = beatGlowColor.copy(alpha = softAlpha * 0.85f),
                                start = Offset(mx(w - outerEdge), halfStroke),
                                end = Offset(mx(w - halfStroke), outerEdge),
                                strokeWidth = softWidth * 0.85f,
                                cap = StrokeCap.Round,
                            )
                            drawLine(
                                color = beatGlowColor.copy(alpha = coreAlpha * 0.82f),
                                start = Offset(mx(w - outerEdge), halfStroke),
                                end = Offset(mx(w - halfStroke), outerEdge),
                                strokeWidth = coreWidth * 0.85f,
                                cap = StrokeCap.Round,
                            )
                        }

                        rotate(degrees = rotDeg, pivot = Offset(cx, cy)) {
                            drawText(textLayoutResult = countLayout, topLeft = countTopLeft)
                        }
                    }
                },
        )
    }
}

/**
 * Monthly vertical pill-bar chart adapted to Platter's light and dark theme tokens.
 */
@Composable
fun MonthlyStreamsChart(
    buckets: List<MonthlyBucket>,
    modifier: Modifier = Modifier,
) {
    if (buckets.isEmpty()) return
    val colorScheme = MaterialTheme.colorScheme
    val defaultPeakIdx = remember(buckets) {
        val best = buckets.indices.maxByOrNull { buckets[it].count } ?: 0
        if (buckets[best].count > 0.0) best else -1
    }
    var selectedIdx by remember(buckets) { mutableIntStateOf(defaultPeakIdx) }
    val maxVal = remember(buckets) { buckets.maxOf { it.count }.coerceAtLeast(1.0) }
    val maxBarDp = 88.dp
    val barWidthDp = if (buckets.size >= 11) 18.dp else 22.dp
    val emptyDotColor = colorScheme.outline.copy(alpha = 0.55f)
    val strings = LocalPlatterStrings.current

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom,
        ) {
            buckets.forEachIndexed { idx, bucket ->
                val isSelected = idx == selectedIdx && bucket.count > 0.0
                val pillColor = when {
                    bucket.count <= 0.0 -> emptyDotColor
                    isSelected -> colorScheme.primary
                    else -> colorScheme.primary.copy(alpha = 0.42f)
                }
                val weightedText = ListeningStatsCalculator.formatWeightedStreams(bucket.count)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .semantics(mergeDescendants = true) {
                            selected = isSelected
                            contentDescription = "${strings.monthFull(bucket.monthIndex)}: $weightedText"
                        }
                        .clickable(enabled = bucket.count > 0.0) { selectedIdx = idx },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (bucket.count > 0.0) {
                        Text(
                            text = ListeningStatsCalculator.formatWeightedStreams(bucket.count),
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) colorScheme.primary else colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val frac = (bucket.count / maxVal).toFloat().coerceIn(0f, 1f)
                        val pillHeight = barWidthDp + (maxBarDp - barWidthDp) * frac
                        Box(
                            modifier = Modifier
                                .width(barWidthDp)
                                .height(pillHeight)
                                .clip(CircleShape)
                                .background(pillColor),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(barWidthDp)
                                .clip(CircleShape)
                                .background(emptyDotColor),
                        )
                    }
                }
            }
        }
        val highlighted = buckets.getOrNull(selectedIdx)?.takeIf { it.count > 0.0 }
        if (highlighted != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = strings.monthFull(highlighted.monthIndex),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackStatsSheet(
    track: Track,
    stats: TrackListeningStats?,
    fallbackAllTimeCount: Int,
    detailed: TrackDetailedAnalytics? = null,
    audioStreamBadge: String? = null,
    onOpenRecap: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val weekCount = detailed?.weekCount ?: stats?.weekCount ?: 0
    val monthCount = detailed?.monthCount ?: stats?.monthCount ?: 0
    val yearCount = detailed?.yearCount ?: stats?.yearCount ?: 0
    val allTimeCount = maxOf(detailed?.allTimeCount ?: stats?.allTimeCount ?: 0, fallbackAllTimeCount)
    val buckets = (detailed?.monthlyBuckets ?: stats?.monthlyBuckets).orEmpty()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = modalGlassContainerColor(deckColors.isDark, LocalModerateGlass.current),
        scrimColor = glassSheetScrimColor(deckColors.isDark),
        contentColor = colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VinylTrackCover(
                    coverUrl = track.coverUrl(200),
                    size = 54.dp,
                    isPopular = track.isPopular,
                    playCount = allTimeCount,
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artists,
                        fontSize = 13.sp,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    onClick = {
                        onDismiss()
                        onOpenRecap()
                    },
                    shape = CircleShape,
                    color = Color.Transparent,
                    shadowElevation = 0.dp,
                    modifier = Modifier.liquidGlassSurface(
                        shape = CircleShape,
                        isDark = deckColors.isDark,
                        tint = colorScheme.primary,
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = strings.recapTitle,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.primary,
                        )
                    }
                }
            }

            if (!audioStreamBadge.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = strings.localizedStreamBadge(audioStreamBadge),
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.primary,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StatPeriodTile(label = strings.statsWeekFull, count = weekCount, modifier = Modifier.weight(1f))
                StatPeriodTile(label = strings.statsMonthFull, count = monthCount, modifier = Modifier.weight(1f))
                StatPeriodTile(label = strings.statsYearFull, count = yearCount, modifier = Modifier.weight(1f))
                StatPeriodTile(label = strings.statsAllTimeFull, count = allTimeCount, modifier = Modifier.weight(1f))
            }

            if (detailed != null && allTimeCount > 0) {
                Spacer(modifier = Modifier.height(10.dp))
                val dateFormatter = remember { DateTimeFormatter.ofPattern("dd.MM.yyyy") }
                val zone = remember { ZoneId.systemDefault() }
                val timeStr = (if (detailed.isEstimatedTime) "${strings.recapTimePrefix} " else "") +
                    strings.formatListeningTime(detailed.totalListenedMinutes)
                val rankStr = detailed.libraryRank?.let { "#$it" } ?: "—"
                val shareStr = "${detailed.librarySharePercent}%"
                val firstStr = detailed.firstPlayedAtMs.takeIf { it > 0L }?.let {
                    Instant.ofEpochMilli(it).atZone(zone).toLocalDate().format(dateFormatter)
                } ?: "—"
                val lastStr = detailed.lastPlayedAtMs.takeIf { it > 0L }?.let {
                    Instant.ofEpochMilli(it).atZone(zone).toLocalDate().format(dateFormatter)
                } ?: "—"

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TrackDetailPill(strings.trackTotalTimeLabel, timeStr, Modifier.weight(1f))
                        TrackDetailPill(strings.trackRankLabel, "$rankStr · $shareStr", Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TrackDetailPill(
                            strings.trackCompletionLabel,
                            detailed.avgCompletionPercent?.let { "$it%" } ?: "—",
                            Modifier.weight(1f),
                        )
                        TrackDetailPill(strings.trackSkipsLabel, detailed.skipCount.toString(), Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TrackDetailPill(strings.trackFirstPlayLabel, firstStr, Modifier.weight(1f))
                        TrackDetailPill(strings.trackLastPlayLabel, lastStr, Modifier.weight(1f))
                    }
                    if (detailed.peakDayEpochDay != null && detailed.peakDayPlays > 1) {
                        val peakDate = LocalDate.ofEpochDay(detailed.peakDayEpochDay).format(dateFormatter)
                        TrackDetailPill(
                            strings.trackPeakDayLabel,
                            "$peakDate · ${detailed.peakDayPlays}x",
                            Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = strings.monthlyPlaysCaps,
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.primary,
            )
            if (buckets.isNotEmpty() && buckets.any { it.count > 0.0 }) {
                MonthlyStreamsChart(
                    buckets = buckets,
                    modifier = Modifier.padding(top = 4.dp, bottom = 18.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 22.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = strings.noMonthlyStatsHint,
                        fontSize = 12.sp,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun StatPeriodTile(
    label: String,
    count: Int,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    Surface(
        modifier = modifier.liquidGlassSurface(
            shape = RoundedCornerShape(14.dp),
            isDark = deckColors.isDark,
        ),
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = count.toString(),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                fontSize = 10.sp,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TrackDetailPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    Surface(
        modifier = modifier.liquidGlassSurface(
            shape = RoundedCornerShape(12.dp),
            isDark = deckColors.isDark,
        ),
        shape = RoundedCornerShape(12.dp),
        color = Color.Transparent,
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                fontSize = 10.sp,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = value,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Top Artists analytics section matching Platter's light & dark surface language,
 * with quick entry into the full Listening Recap.
 */
@Composable
fun TopMoodSection(
    moods: List<com.platter.music.domain.model.MoodStatEntry>,
    period: PlayStatsPeriod,
    onShowAll: (() -> Unit)? = null,
) {
    if (moods.isEmpty()) return
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val primaryMood = moods.first()
    val totalPlays = moods.sumOf { it.plays }
    val totalTracks = moods.sumOf { it.tracks.size }
    val totalAi = moods.sumOf { it.groqTrackCount }
    val totalAuto = moods.sumOf { it.heuristicTrackCount }
    val previewMoods = moods.take(4)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(
                cornerRadius = 26.dp,
                isDark = deckColors.isDark,
                tint = colorScheme.primary,
                strong = false,
                useContentBackdrop = false,
                blurRadius = 0.dp,
                refractionThickness = 18.dp,
                dispersion = 4.4f,
            )
            .then(if (onShowAll != null) Modifier.clickable(onClick = onShowAll) else Modifier),
        shape = RoundedCornerShape(26.dp),
        color = Color.Transparent,
        border = BorderStroke(0.9.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.50f)),
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.topMoodTitle,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface,
                    )
                    Text(
                        text = "${strings.statsPeriodFull(period)} · ${strings.trackMoodLabel(primaryMood.mood)} (${primaryMood.sharePercent}%)",
                        fontSize = 12.sp,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
                if (onShowAll != null) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = if (deckColors.isDark) 0.08f else 0.44f),
                        border = BorderStroke(0.8.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.52f)),
                        modifier = Modifier.clip(CircleShape).clickable(onClick = onShowAll),
                    ) {
                        Text(
                            text = strings.topMoodDetailsAction,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                previewMoods.forEachIndexed { idx, entry ->
                    val frac = (entry.sharePercent / 100f).coerceIn(0.05f, 1f)
                    val accent = if (idx == 0) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = strings.trackMoodLabel(entry.mood),
                                fontSize = if (idx == 0) 14.sp else 12.5.sp,
                                fontWeight = if (idx == 0) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (idx == 0) colorScheme.onSurface else colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${entry.sharePercent}% · ${entry.plays}",
                                fontSize = 12.sp,
                                color = colorScheme.onSurfaceVariant,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (idx == 0) 7.dp else 5.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = if (deckColors.isDark) 0.10f else 0.34f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(frac)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(accent),
                            )
                        }
                    }
                }
            }

            Text(
                text = strings.topMoodMethodSummary(totalPlays, totalTracks, totalAi, totalAuto),
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AllMoodStatsSheet(
    moods: List<com.platter.music.domain.model.MoodStatEntry>,
    period: PlayStatsPeriod,
    personalTopTrackIds: Set<String> = emptySet(),
    offlineTrackIds: Set<String> = emptySet(),
    hapticsEnabled: Boolean = true,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onLongPressTrack: ((Track) -> Unit)? = null,
    onDragTracksToQueueStart: ((List<Track>, Offset) -> Unit)? = null,
    onDragTracksToQueueMove: ((Offset) -> Unit)? = null,
    onDragTracksToQueueEnd: ((List<Track>, Offset) -> Unit)? = null,
    onDragTracksToQueueCancel: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    val haptics = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val canScrollVertically = listState.canScrollForward || listState.canScrollBackward
    val totalPlays = moods.sumOf { it.plays }
    val totalTracks = moods.sumOf { it.tracks.size }
    val totalAi = moods.sumOf { it.groqTrackCount }
    val totalAuto = moods.sumOf { it.heuristicTrackCount }

    StatsGlassSheetFrame(
        title = strings.topMoodTitle,
        subtitle = "${strings.statsPeriodFull(period)} · $totalPlays",
        isAtTop = { !listState.canScrollBackward },
        isScrollInProgress = { listState.isScrollInProgress },
        canScrollVertically = { listState.canScrollForward || listState.canScrollBackward },
        onDismiss = onDismiss,
    ) { triggerDismiss ->
        LazyColumn(
            state = listState,
            userScrollEnabled = canScrollVertically,
            flingBehavior = rememberPlatterFlingBehavior(),
            modifier = Modifier
                .fillMaxSize()
                .platterJellyOverscroll(allowStartBounce = uiActions.isDesktop, allowEndBounce = true),
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "mood_method_summary") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = if (deckColors.isDark) 0.06f else 0.42f),
                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.12f else 0.48f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = strings.topMoodMethodSummary(totalPlays, totalTracks, totalAi, totalAuto),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }

            itemsIndexed(moods, key = { _, e -> e.mood.id }) { _, entry ->
                val queueList = remember(entry) { entry.tracks.map { it.track } }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White.copy(alpha = if (deckColors.isDark) 0.055f else 0.38f),
                    border = BorderStroke(0.8.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.12f else 0.46f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = strings.trackMoodLabel(entry.mood),
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = colorScheme.onSurface,
                            )
                            Text(
                                text = "${entry.sharePercent}% · ${entry.plays}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.primary,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp)
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = if (deckColors.isDark) 0.10f else 0.30f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth((entry.sharePercent / 100f).coerceIn(0.05f, 1f))
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(colorScheme.primary),
                            )
                        }
                        entry.tracks.take(8).forEachIndexed { idx, contrib ->
                            val track = contrib.track
                            val isOffline = offlineTrackIds.contains(track.id)
                            val isAi = contrib.source == "groq" || contrib.source == "groq_meta"
                            val releaseYear = track.year?.takeIf { it > 0 }
                            val durationText = formatDurationMs(track.durationMs)
                            val playTrackAction = {
                                triggerDismiss()
                                onPlayTrack(track, queueList)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .desktopRightClick {
                                        onLongPressTrack?.let { cb ->
                                            triggerDismiss()
                                            cb(track)
                                        }
                                    }
                                    .combinedClickable(
                                        onClick = playTrackAction,
                                        onLongClick = onLongPressTrack?.let { cb ->
                                            {
                                                if (hapticsEnabled) {
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                }
                                                triggerDismiss()
                                                cb(track)
                                            }
                                        },
                                    )
                                    .padding(vertical = 4.dp, horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                VerticalTrackIndexLabel(
                                    indexNumber = idx + 1,
                                    color = colorScheme.onSurfaceVariant,
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                VinylTrackCover(
                                    coverUrl = track.coverUrl(200),
                                    size = 46.dp,
                                    isPopular = track.isPopular,
                                    isPersonalTop = personalTopTrackIds.contains(track.id),
                                    playCount = contrib.plays,
                                    playStatsPeriod = period,
                                    showCornerRibbon = false,
                                    animateEffects = false,
                                    modifier = Modifier.trackCoverDragToQueue(
                                        track = track,
                                        hapticsEnabled = hapticsEnabled,
                                        onTap = playTrackAction,
                                        onDragStart = onDragTracksToQueueStart?.let { cb -> { pos -> cb(listOf(track), pos) } },
                                        onDragMove = onDragTracksToQueueMove,
                                        onDragEnd = onDragTracksToQueueEnd?.let { cb -> { pos -> cb(listOf(track), pos) } },
                                        onDragCancel = onDragTracksToQueueCancel,
                                    ),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = if (releaseYear != null) "$releaseYear · $durationText" else durationText,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 10.5.sp,
                                            color = colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                        Icon(
                                            imageVector = if (isOffline) DownloadedTrayIconVector else Icons.Rounded.Download,
                                            contentDescription = if (isOffline) strings.downloadedBadgeDesc else strings.notDownloadedDesc,
                                            tint = if (isOffline) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.34f),
                                            modifier = Modifier.size(12.dp),
                                        )
                                        Surface(
                                            shape = CircleShape,
                                            color = if (isAi) colorScheme.primary.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.08f),
                                        ) {
                                            Text(
                                                text = strings.moodSourceBadge(contrib.source),
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isAi) colorScheme.primary else colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = track.title,
                                        fontSize = 14.sp,
                                        lineHeight = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (track.artists.isNotBlank()) {
                                        Text(
                                            text = track.artists,
                                            fontSize = 12.sp,
                                            lineHeight = 14.sp,
                                            color = colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (onLongPressTrack != null) {
                                    IconButton(
                                        onClick = {
                                            triggerDismiss()
                                            onLongPressTrack(track)
                                        },
                                        modifier = Modifier.size(30.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.MoreVert,
                                            contentDescription = null,
                                            tint = colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                            modifier = Modifier.size(18.dp),
                                        )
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

@Composable
fun TopArtistsSection(
    snapshot: ListeningStatsSnapshot,
    onOpenArtist: (Long, String) -> Unit,
    onShowAll: () -> Unit,
    onOpenRecap: () -> Unit = {},
) {
    if (snapshot.topArtists.isEmpty()) return
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    var expandedArtistId by remember(snapshot) { mutableStateOf(snapshot.topArtists.firstOrNull()?.artistId) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(
                cornerRadius = 26.dp,
                isDark = deckColors.isDark,
                tint = colorScheme.primary,
                strong = false,
                useContentBackdrop = false,
                blurRadius = 0.dp,
                refractionThickness = 18.dp,
                dispersion = 4.4f,
            ),
        shape = RoundedCornerShape(26.dp),
        color = Color.Transparent,
        border = BorderStroke(0.9.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.50f)),
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.topArtistsTitle,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface,
                    )
                    if (snapshot.periodRangeLabel.isNotBlank()) {
                        Text(
                            text = strings.localizedPeriodRange(PlayStatsPeriod.YEAR, snapshot.periodRangeLabel),
                            fontSize = 12.sp,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Transparent,
                        shadowElevation = 0.dp,
                        modifier = Modifier
                            .liquidGlass(
                                cornerRadius = 50.dp,
                                isDark = deckColors.isDark,
                                tint = colorScheme.primary,
                                useContentBackdrop = false,
                                refractionThickness = 10.dp,
                                shapeOverride = CircleShape,
                            )
                            .clip(CircleShape)
                            .clickable(onClick = onOpenRecap),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = strings.recapTitle,
                                color = colorScheme.primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    if (snapshot.topArtists.size > 5) {
                        Surface(
                            onClick = onShowAll,
                            shape = CircleShape,
                            color = Color.White.copy(alpha = if (deckColors.isDark) 0.08f else 0.44f),
                            border = BorderStroke(0.8.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.54f)),
                            shadowElevation = 0.dp,
                        ) {
                            Text(
                                text = "${strings.allCountPrefix} (${snapshot.topArtists.size})",
                                color = colorScheme.primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = strings.weightedStreamsHint,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                color = colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("#", fontSize = 11.sp, color = colorScheme.onSurfaceVariant, modifier = Modifier.width(24.dp))
                Text(strings.artistColumn, fontSize = 11.sp, color = colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text(strings.streamsColumn, fontSize = 11.sp, color = colorScheme.onSurfaceVariant)
            }
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = Color.White.copy(alpha = if (deckColors.isDark) 0.10f else 0.34f),
            )

            snapshot.topArtists.take(5).forEachIndexed { idx, artist ->
                TopArtistRow(
                    rank = idx + 1,
                    artist = artist,
                    expanded = expandedArtistId == artist.artistId,
                    onToggleExpand = {
                        expandedArtistId = if (expandedArtistId == artist.artistId) null else artist.artistId
                    },
                    onOpenArtist = { onOpenArtist(artist.artistId, artist.name) },
                )
            }
        }
    }
}

@Composable
private fun TopArtistRow(
    rank: Int,
    artist: ArtistListeningStats,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onOpenArtist: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleExpand() }
                .padding(vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = rank.toString(),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = if (rank == 1) colorScheme.primary else colorScheme.onSurfaceVariant,
                modifier = Modifier.width(24.dp),
            )
            Surface(
                modifier = Modifier
                    .size(40.dp)
                    .clickable { onOpenArtist() },
                shape = CircleShape,
                color = colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, colorScheme.outline),
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val url = artist.coverUri?.let { raw ->
                        val sized = raw.replace("%%", "200x200")
                        if (sized.startsWith("http")) sized else "https://$sized"
                    }
                    if (url != null) {
                        AsyncImage(
                            model = url,
                            contentDescription = artist.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(Icons.Rounded.Person, contentDescription = null, tint = colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = artist.name,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .clickable { onOpenArtist() },
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = ListeningStatsCalculator.formatWeightedStreams(artist.weightedStreams),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = PlatterMotion.ExpandEnter,
            exit = PlatterMotion.ExpandExit,
        ) {
            MonthlyStreamsChart(
                buckets = artist.monthlyBuckets,
                modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
            )
        }
    }
}

sealed interface TopStatsOverlayRequest {
    data object Artists : TopStatsOverlayRequest
    data class Tracks(
        val period: PlayStatsPeriod,
        val tracksById: Map<String, Track>,
    ) : TopStatsOverlayRequest
    data class Albums(
        val period: PlayStatsPeriod,
        val tracksByAlbumId: Map<String, Track>,
        val savedAlbumsById: Map<String, Crate>,
    ) : TopStatsOverlayRequest
    data class Moods(
        val period: PlayStatsPeriod,
        val moods: List<com.platter.music.domain.model.MoodStatEntry>,
    ) : TopStatsOverlayRequest
}

val LocalOpenTopStatsOverlay = compositionLocalOf<((TopStatsOverlayRequest) -> Unit)?> { null }

/**
 * In-window liquid-glass sheet matching RecordCrateSheet (Likes/Playlists) styling:
 * centered title + subtle subtitle below, rounded glass card, drag-to-dismiss, and jelly overscroll.
 */
@Composable
private fun StatsGlassSheetFrame(
    title: String,
    subtitle: String?,
    isAtTop: () -> Boolean,
    isScrollInProgress: () -> Boolean,
    canScrollVertically: () -> Boolean = { true },
    onDismiss: () -> Unit,
    content: @Composable (triggerDismiss: () -> Unit) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val uiActions = LocalPlatformUiActions.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 80.dp.toPx() }
    val flingVelThresholdPx = with(density) { 260.dp.toPx() }
    val minFlingDragPx = with(density) { 8.dp.toPx() }
    val sheetProgress = remember { Animatable(0f) }
    var isDismissing by remember { mutableStateOf(false) }
    val latestCanScroll by rememberUpdatedState(canScrollVertically)
    val swipeState = rememberVerticalSheetSwipeState(
        isAtTop = isAtTop,
        isScrollInProgress = isScrollInProgress,
        onDismiss = onDismiss,
    )
    val triggerDismiss: () -> Unit = {
        if (!isDismissing && !swipeState.isDismissing) {
            isDismissing = true
            scope.launch {
                sheetProgress.animateTo(0f, tween(290, easing = FastOutSlowInEasing))
                onDismiss()
            }
        }
    }
    PlatformBackHandler(onBack = triggerDismiss)
    LaunchedEffect(Unit) {
        sheetProgress.animateTo(1f, spring(dampingRatio = 0.92f, stiffness = 200f))
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isLandscape = maxWidth > maxHeight && maxWidth >= 520.dp
        val sheetFraction = if (isLandscape) 0.86f else 0.91f
        val sheetHeightPx = with(density) { (maxHeight * sheetFraction).toPx().coerceAtLeast(1f) }
        LaunchedEffect(sheetHeightPx) {
            swipeState.sheetHeightPx = sheetHeightPx
        }
        val effectiveOpenProvider = {
            val dragFrac = (kotlin.math.abs(swipeState.dragOffsetY.value) / sheetHeightPx).coerceIn(0f, 1f)
            (sheetProgress.value * (1f - dragFrac)).coerceIn(0f, 1f)
        }
        val curSlideYProvider: () -> Float = {
            val openF = sheetProgress.value.coerceIn(0f, 1f)
            ((1f - openF) * sheetHeightPx + swipeState.dragOffsetY.value).coerceAtLeast(0f)
        }
        val sheetShape = if (isLandscape) RoundedCornerShape(24.dp) else RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        val baseScrim = glassSheetScrimColor(deckColors.isDark)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(baseScrim.copy(alpha = baseScrim.alpha * effectiveOpenProvider()))
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = triggerDismiss,
                ),
        )

        Box(
            modifier = Modifier
                .align(if (isLandscape) Alignment.Center else Alignment.BottomCenter)
                .nestedScroll(swipeState.nestedScrollConnection)
                .then(
                    if (!uiActions.isDesktop) {
                        Modifier.pointerInput(dismissThresholdPx, flingVelThresholdPx) {
                            val velTracker = VelocityTracker()
                            detectVerticalDragGestures(
                                onDragStart = {
                                    velTracker.resetTracking()
                                },
                                onDragEnd = {
                                    if (swipeState.dragOffsetY.value > 0f && !swipeState.isDismissing) {
                                        val vy = velTracker.calculateVelocity().y
                                        if (swipeState.dragOffsetY.value >= dismissThresholdPx ||
                                            (vy > flingVelThresholdPx && swipeState.dragOffsetY.value > minFlingDragPx)
                                        ) {
                                            swipeState.dismissFromDrag()
                                        } else {
                                            scope.launch {
                                                swipeState.dragOffsetY.animateTo(
                                                    targetValue = 0f,
                                                    animationSpec = spring(dampingRatio = 0.84f, stiffness = 320f),
                                                    initialVelocity = vy.coerceAtLeast(0f),
                                                )
                                            }
                                        }
                                    }
                                },
                                onDragCancel = {
                                    if (swipeState.dragOffsetY.value > 0f && !swipeState.isDismissing) {
                                        scope.launch {
                                            swipeState.dragOffsetY.animateTo(0f, spring(dampingRatio = 0.84f, stiffness = 320f))
                                        }
                                    }
                                },
                            ) { change, dragAmount ->
                                if (!latestCanScroll() || swipeState.dragOffsetY.value > 0f) {
                                    if (dragAmount > 0f || swipeState.dragOffsetY.value > 0f) {
                                        change.consume()
                                        velTracker.addPosition(change.uptimeMillis, change.position)
                                        val next = (swipeState.dragOffsetY.value + dragAmount).coerceAtLeast(0f)
                                        scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                            swipeState.dragOffsetY.snapTo(next)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
        ) {
            val sizeMod = if (isLandscape) {
                Modifier.fillMaxWidth(0.76f).widthIn(max = 600.dp).fillMaxHeight(sheetFraction)
            } else {
                Modifier.fillMaxWidth().widthIn(max = 820.dp).fillMaxHeight(sheetFraction).displayCutoutPadding()
            }
            Surface(
                modifier = sizeMod
                    .graphicsLayer {
                        translationY = curSlideYProvider()
                        alpha = sheetProgress.value.coerceIn(0f, 1f)
                    }
                    .liquidGlass(
                        cornerRadius = 24.dp,
                        isDark = deckColors.isDark,
                        tint = colorScheme.primary.copy(alpha = 0.45f),
                        strong = true,
                        useContentBackdrop = false,
                        blurRadius = 0.dp,
                        refractionThickness = 16.dp,
                        dispersion = 4.4f,
                        glareFactor = 0.16f,
                        fresnelFactor = 0.06f,
                        shapeOverride = sheetShape,
                        translationOffsetProvider = { Offset(0f, curSlideYProvider()) },
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                shape = sheetShape,
                color = Color.Transparent,
                contentColor = colorScheme.onBackground,
                shadowElevation = 0.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(swipeState.handleDragModifier)
                            .padding(horizontal = 18.dp)
                            .padding(top = 10.dp, bottom = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        SheetHandleOrDesktopClose(
                            onDismiss = triggerDismiss,
                            handleColor = colorScheme.outline.copy(alpha = 0.72f),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = title,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onBackground,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = subtitle,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = colorScheme.primary,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    Box(modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp)) {
                        content(triggerDismiss)
                    }
                }
            }
        }
    }
}

@Composable
fun AllTopArtistsSheet(
    snapshot: ListeningStatsSnapshot,
    onOpenArtist: (Long, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    val listState = rememberLazyListState()
    var expandedArtistId by remember(snapshot) { mutableStateOf(snapshot.topArtists.firstOrNull()?.artistId) }
    val subtitle = snapshot.periodRangeLabel.takeIf { it.isNotBlank() }?.let {
        strings.localizedPeriodRange(PlayStatsPeriod.YEAR, it)
    } ?: snapshot.topArtists.size.toString()

    StatsGlassSheetFrame(
        title = strings.topArtistsTitle,
        subtitle = subtitle,
        isAtTop = { !listState.canScrollBackward },
        isScrollInProgress = { listState.isScrollInProgress },
        canScrollVertically = { listState.canScrollForward || listState.canScrollBackward },
        onDismiss = onDismiss,
    ) { triggerDismiss ->
        LazyColumn(
            state = listState,
            userScrollEnabled = listState.canScrollForward || listState.canScrollBackward,
            flingBehavior = rememberPlatterFlingBehavior(),
            modifier = Modifier
                .fillMaxSize()
                .platterJellyOverscroll(allowStartBounce = uiActions.isDesktop, allowEndBounce = true),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            itemsIndexed(snapshot.topArtists, key = { _, a -> a.artistId }) { idx, artist ->
                TopArtistRow(
                    rank = idx + 1,
                    artist = artist,
                    expanded = expandedArtistId == artist.artistId,
                    onToggleExpand = {
                        expandedArtistId = if (expandedArtistId == artist.artistId) null else artist.artistId
                    },
                    onOpenArtist = {
                        triggerDismiss()
                        onOpenArtist(artist.artistId, artist.name)
                    },
                )
            }
        }
    }
}

private data class ResolvedTopTrack(
    val trackId: String,
    val title: String,
    val artists: String,
    val coverUrl: String?,
    val plays: Int,
    val track: Track?,
)

private fun buildTopTrackEntries(
    snapshot: ListeningStatsSnapshot,
    period: PlayStatsPeriod,
    tracksById: Map<String, Track>,
    limit: Int = 50,
): List<ResolvedTopTrack> {
    if (snapshot.trackStats.isEmpty()) return emptyList()
    return snapshot.trackStats.values
        .map { it to it.countFor(period).coerceAtLeast(if (period == PlayStatsPeriod.ALL_TIME) it.allTimeCount else 0) }
        .filter { it.second > 0 }
        .sortedWith(compareByDescending<Pair<TrackListeningStats, Int>> { it.second }.thenByDescending { it.first.allTimeCount })
        .take(limit)
        .mapNotNull { (st, plays) ->
            val tr = tracksById[st.trackId] ?: return@mapNotNull null
            ResolvedTopTrack(
                trackId = st.trackId,
                title = tr.title,
                artists = tr.artists,
                coverUrl = tr.coverUrl(200),
                plays = plays,
                track = tr,
            )
        }
}

private data class ResolvedTopAlbum(
    val albumId: String,
    val title: String,
    val subtitle: String,
    val coverUrl: String?,
    val plays: Int,
)

private fun buildTopAlbumEntries(
    snapshot: ListeningStatsSnapshot,
    period: PlayStatsPeriod,
    tracksByAlbumId: Map<String, Track>,
    savedAlbumsById: Map<String, Crate> = emptyMap(),
    limit: Int = 50,
): List<ResolvedTopAlbum> {
    val raw = snapshot.periodAnalytics[period]?.topAlbums?.takeIf { it.isNotEmpty() }
        ?: snapshot.periodAnalytics[PlayStatsPeriod.YEAR]?.topAlbums?.takeIf { it.isNotEmpty() }
        ?: snapshot.periodAnalytics[PlayStatsPeriod.ALL_TIME]?.topAlbums.orEmpty()
    if (raw.isEmpty()) return emptyList()
    return raw.take(limit).map { a: AlbumListeningStats ->
        val savedCrate = savedAlbumsById[a.albumId]
        val sample = tracksByAlbumId[a.albumId]
        val rawCover = a.coverUri ?: savedCrate?.coverUri ?: sample?.coverUri
        val cover = rawCover?.let { uri ->
            val sized = uri.replace("%%", "200x200")
            if (sized.startsWith("http")) sized else "https://$sized"
        }
        ResolvedTopAlbum(
            albumId = a.albumId,
            title = a.title?.takeIf { it.isNotBlank() }
                ?: savedCrate?.title?.takeIf { it.isNotBlank() }
                ?: sample?.albumTitle?.takeIf { it.isNotBlank() }
                ?: "Альбом #${a.albumId}",
            subtitle = savedCrate?.subtitle?.takeIf { it.isNotBlank() }
                ?: sample?.artists?.takeIf { it.isNotBlank() }
                ?: "",
            coverUrl = cover,
            plays = a.plays,
        )
    }
}

@Composable
private fun StatsShowAllChip(
    totalCount: Int,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.White.copy(alpha = if (deckColors.isDark) 0.08f else 0.44f),
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.54f)),
        shadowElevation = 0.dp,
    ) {
        Text(
            text = "${strings.allCountPrefix} ($totalCount)",
            color = colorScheme.primary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

@Composable
fun TopTracksSection(
    snapshot: ListeningStatsSnapshot,
    period: PlayStatsPeriod,
    tracksById: Map<String, Track>,
    personalTopTrackIds: Set<String> = emptySet(),
    hapticsEnabled: Boolean = true,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onLongPressTrack: ((Track) -> Unit)? = null,
    onDragTracksToQueueStart: ((List<Track>, Offset) -> Unit)? = null,
    onDragTracksToQueueMove: ((Offset) -> Unit)? = null,
    onDragTracksToQueueEnd: ((List<Track>, Offset) -> Unit)? = null,
    onDragTracksToQueueCancel: (() -> Unit)? = null,
    onShowAll: () -> Unit,
) {
    val entries = remember(snapshot, period, tracksById) { buildTopTrackEntries(snapshot, period, tracksById, limit = 50) }
    if (entries.isEmpty()) return
    val playableList = remember(entries) { entries.mapNotNull { it.track } }
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(
                cornerRadius = 26.dp,
                isDark = deckColors.isDark,
                tint = colorScheme.primary,
                strong = false,
                useContentBackdrop = false,
                blurRadius = 0.dp,
                refractionThickness = 18.dp,
                dispersion = 4.4f,
            ),
        shape = RoundedCornerShape(26.dp),
        color = Color.Transparent,
        border = BorderStroke(0.9.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.50f)),
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.topTracksTitle, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = colorScheme.onSurface)
                }
                if (entries.size > 5) {
                    StatsShowAllChip(totalCount = entries.size, onClick = onShowAll)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            entries.take(5).forEachIndexed { idx, entry ->
                TopTrackStatRow(
                    rank = idx + 1,
                    entry = entry,
                    period = period,
                    isPersonalTop = personalTopTrackIds.contains(entry.trackId),
                    hapticsEnabled = hapticsEnabled,
                    onClick = {
                        entry.track?.let { onPlayTrack(it, playableList.ifEmpty { listOf(it) }) }
                    },
                    onLongPress = onLongPressTrack?.let { cb -> { entry.track?.let(cb) } },
                    onDragToQueueStart = onDragTracksToQueueStart,
                    onDragToQueueMove = onDragTracksToQueueMove,
                    onDragToQueueEnd = onDragTracksToQueueEnd,
                    onDragToQueueCancel = onDragTracksToQueueCancel,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TopTrackStatRow(
    rank: Int,
    entry: ResolvedTopTrack,
    period: PlayStatsPeriod,
    isPersonalTop: Boolean,
    hapticsEnabled: Boolean = true,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    onDragToQueueStart: ((List<Track>, Offset) -> Unit)? = null,
    onDragToQueueMove: ((Offset) -> Unit)? = null,
    onDragToQueueEnd: ((List<Track>, Offset) -> Unit)? = null,
    onDragToQueueCancel: (() -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val track = entry.track
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                enabled = track != null,
                onClick = onClick,
                onLongClick = if (onLongPress != null && track != null) {
                    {
                        if (hapticsEnabled) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        onLongPress()
                    }
                } else {
                    null
                },
            )
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$rank",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = if (rank == 1) colorScheme.primary else colorScheme.onSurfaceVariant,
            modifier = Modifier.width(26.dp),
        )
        VinylTrackCover(
            coverUrl = entry.coverUrl,
            size = 40.dp,
            isPopular = track?.isPopular == true,
            isPersonalTop = isPersonalTop,
            playCount = entry.plays,
            playStatsPeriod = period,
            showCornerRibbon = false,
            modifier = if (track != null) {
                Modifier.trackCoverDragToQueue(
                    track = track,
                    hapticsEnabled = hapticsEnabled,
                    onTap = onClick,
                    onDragStart = onDragToQueueStart?.let { cb -> { pos -> cb(listOf(track), pos) } },
                    onDragMove = onDragToQueueMove,
                    onDragEnd = onDragToQueueEnd?.let { cb -> { pos -> cb(listOf(track), pos) } },
                    onDragCancel = onDragToQueueCancel,
                )
            } else {
                Modifier
            },
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(entry.title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(entry.artists, fontSize = 12.sp, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text("${entry.plays}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.primary)
    }
}

@Composable
fun AllTopTracksSheet(
    snapshot: ListeningStatsSnapshot,
    period: PlayStatsPeriod,
    tracksById: Map<String, Track>,
    personalTopTrackIds: Set<String> = emptySet(),
    hapticsEnabled: Boolean = true,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onLongPressTrack: ((Track) -> Unit)? = null,
    onDragTracksToQueueStart: ((List<Track>, Offset) -> Unit)? = null,
    onDragTracksToQueueMove: ((Offset) -> Unit)? = null,
    onDragTracksToQueueEnd: ((List<Track>, Offset) -> Unit)? = null,
    onDragTracksToQueueCancel: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val entries = remember(snapshot, period, tracksById) { buildTopTrackEntries(snapshot, period, tracksById, limit = 50) }
    val playableList = remember(entries) { entries.mapNotNull { it.track } }
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    val listState = rememberLazyListState()

    StatsGlassSheetFrame(
        title = strings.topTracksTitle,
        subtitle = strings.formatTrackCount(entries.size),
        isAtTop = { !listState.canScrollBackward },
        isScrollInProgress = { listState.isScrollInProgress },
        canScrollVertically = { listState.canScrollForward || listState.canScrollBackward },
        onDismiss = onDismiss,
    ) { triggerDismiss ->
        LazyColumn(
            state = listState,
            userScrollEnabled = listState.canScrollForward || listState.canScrollBackward,
            flingBehavior = rememberPlatterFlingBehavior(),
            modifier = Modifier
                .fillMaxSize()
                .platterJellyOverscroll(allowStartBounce = uiActions.isDesktop, allowEndBounce = true),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            itemsIndexed(entries, key = { _, e -> e.trackId }) { idx, entry ->
                TopTrackStatRow(
                    rank = idx + 1,
                    entry = entry,
                    period = period,
                    isPersonalTop = personalTopTrackIds.contains(entry.trackId),
                    hapticsEnabled = hapticsEnabled,
                    onClick = {
                        entry.track?.let {
                            triggerDismiss()
                            onPlayTrack(it, playableList.ifEmpty { listOf(it) })
                        }
                    },
                    onLongPress = onLongPressTrack?.let { cb ->
                        {
                            entry.track?.let { tr ->
                                triggerDismiss()
                                cb(tr)
                            }
                        }
                    },
                    onDragToQueueStart = onDragTracksToQueueStart,
                    onDragToQueueMove = onDragTracksToQueueMove,
                    onDragToQueueEnd = onDragTracksToQueueEnd,
                    onDragToQueueCancel = onDragTracksToQueueCancel,
                )
            }
        }
    }
}

@Composable
fun TopAlbumsSection(
    snapshot: ListeningStatsSnapshot,
    period: PlayStatsPeriod,
    tracksByAlbumId: Map<String, Track>,
    savedAlbumsById: Map<String, Crate> = emptyMap(),
    onOpenAlbum: (String) -> Unit,
    onShowAll: () -> Unit,
) {
    val entries = remember(snapshot, period, tracksByAlbumId, savedAlbumsById) {
        buildTopAlbumEntries(snapshot, period, tracksByAlbumId, savedAlbumsById, limit = 50)
    }
    if (entries.isEmpty()) return
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(
                cornerRadius = 26.dp,
                isDark = deckColors.isDark,
                tint = colorScheme.primary,
                strong = false,
                useContentBackdrop = false,
                blurRadius = 0.dp,
                refractionThickness = 18.dp,
                dispersion = 4.4f,
            ),
        shape = RoundedCornerShape(26.dp),
        color = Color.Transparent,
        border = BorderStroke(0.9.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.50f)),
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.topAlbumsTitle, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = colorScheme.onSurface)
                }
                if (entries.size > 5) {
                    StatsShowAllChip(totalCount = entries.size, onClick = onShowAll)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            entries.take(5).forEachIndexed { idx, album ->
                TopAlbumStatRow(rank = idx + 1, album = album, onClick = { onOpenAlbum(album.albumId) })
            }
        }
    }
}

@Composable
private fun TopAlbumStatRow(
    rank: Int,
    album: ResolvedTopAlbum,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$rank",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = if (rank == 1) colorScheme.primary else colorScheme.onSurfaceVariant,
            modifier = Modifier.width(26.dp),
        )
        Box(
            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(9.dp)).background(colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Album, contentDescription = null, tint = colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            if (!album.coverUrl.isNullOrBlank()) {
                AsyncImage(model = album.coverUrl, contentDescription = album.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(album.title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (album.subtitle.isNotBlank()) {
                Text(album.subtitle, fontSize = 12.sp, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text("${album.plays}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.primary)
    }
}

@Composable
fun AllTopAlbumsSheet(
    snapshot: ListeningStatsSnapshot,
    period: PlayStatsPeriod,
    tracksByAlbumId: Map<String, Track>,
    savedAlbumsById: Map<String, Crate> = emptyMap(),
    onOpenAlbum: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val entries = remember(snapshot, period, tracksByAlbumId, savedAlbumsById) {
        buildTopAlbumEntries(snapshot, period, tracksByAlbumId, savedAlbumsById, limit = 50)
    }
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    val listState = rememberLazyListState()

    StatsGlassSheetFrame(
        title = strings.topAlbumsTitle,
        subtitle = "${strings.statsPeriodFull(period)} · ${entries.size}",
        isAtTop = { !listState.canScrollBackward },
        isScrollInProgress = { listState.isScrollInProgress },
        canScrollVertically = { listState.canScrollForward || listState.canScrollBackward },
        onDismiss = onDismiss,
    ) { triggerDismiss ->
        LazyColumn(
            state = listState,
            userScrollEnabled = listState.canScrollForward || listState.canScrollBackward,
            flingBehavior = rememberPlatterFlingBehavior(),
            modifier = Modifier
                .fillMaxSize()
                .platterJellyOverscroll(allowStartBounce = uiActions.isDesktop, allowEndBounce = true),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            itemsIndexed(entries, key = { _, a -> a.albumId }) { idx, album ->
                TopAlbumStatRow(
                    rank = idx + 1,
                    album = album,
                    onClick = {
                        triggerDismiss()
                        onOpenAlbum(album.albumId)
                    },
                )
            }
        }
    }
}
