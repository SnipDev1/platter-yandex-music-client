package com.platter.music.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.platter.music.data.api.LrcParser
import com.platter.music.domain.model.LrcLine
import com.platter.music.domain.model.LyricsResult
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.formatDurationMs
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Translucent lyrics overlay matching the exact turntable plinth bounds over the blurred deck.
 */
@Composable
fun LyricsOverlay(
    lyricsResult: LyricsResult,
    isLoading: Boolean,
    positionMs: Long = -1L,
    positionMsFlow: StateFlow<Long>? = null,
    onSeekToMs: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current

    Surface(
        modifier = modifier
            .fillMaxWidth(0.96f)
            .fillMaxHeight(0.92f),
        shape = RoundedCornerShape(26.dp),
        color = colorScheme.surface.copy(alpha = 0.62f),
        border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.65f)),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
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
                    val listState = rememberLazyListState()

                    LaunchedEffect(activeIdx) {
                        if (activeIdx >= 0) {
                            listState.animateScrollToItem(
                                index = (activeIdx - 2).coerceAtLeast(0),
                            )
                        }
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(
                            items = lyricsResult.lines,
                            key = { idx, line -> "${idx}_${line.timeMs}" },
                            contentType = { _, _ -> "lyricLine" },
                        ) { idx, line ->
                            LyricLineRow(
                                line = line,
                                isActive = idx == activeIdx,
                                onSeekToMs = onSeekToMs,
                            )
                        }
                    }
                }
                lyricsResult is LyricsResult.Plain -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                    ) {
                        Text(
                            text = lyricsResult.text,
                            fontSize = 15.sp,
                            lineHeight = 24.sp,
                            color = colorScheme.onSurface.copy(alpha = 0.9f),
                        )
                    }
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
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
    onSeekToMs: (Long) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val textColor by animateColorAsState(
        targetValue = if (isActive) colorScheme.onSurface else colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
        label = "lyricLineColor",
    )
    val timeLabel = remember(line.timeMs) { formatDurationMs(line.timeMs) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (isActive) colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent,
            )
            .clickable { onSeekToMs(line.timeMs) }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = timeLabel,
            style = MaterialTheme.typography.labelSmall,
            color = if (isActive) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
        )
        Text(
            text = line.text,
            fontSize = if (isActive) 18.sp else 15.sp,
            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
            lineHeight = 24.sp,
            color = textColor,
        )
    }
}
