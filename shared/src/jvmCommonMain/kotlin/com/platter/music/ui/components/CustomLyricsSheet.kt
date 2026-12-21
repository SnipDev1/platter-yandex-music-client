package com.platter.music.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.platter.music.data.api.CustomLyricsEntryDto
import com.platter.music.data.api.LrcParser
import com.platter.music.domain.model.LrcLine
import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.LyricsSourceKind
import com.platter.music.domain.model.Track
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.liquidGlass

@Composable
fun CustomLyricsSheet(
    track: Track,
    entries: List<CustomLyricsEntryDto>,
    isLoading: Boolean,
    errorMessage: String?,
    hasOverride: Boolean,
    onApplyEntry: (CustomLyricsEntryDto) -> Unit,
    onForkEntry: (LyricsResult) -> Unit,
    onVoteEntry: (entryId: Long, vote: Int) -> Unit,
    onDeleteEntry: (entryId: Long) -> Unit,
    onWriteOwn: () -> Unit,
    onResetToOriginal: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    var expandedId by remember(track.id) { mutableStateOf<Long?>(null) }

    PlatformBackHandler(onBack = onDismiss)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (deckColors.isDark) 0.62f else 0.36f))
            .clickable(onClick = onDismiss)
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colorScheme.surface.copy(alpha = if (deckColors.isDark) 0.94f else 0.96f),
            border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .clickable(enabled = false) {}
                .liquidGlass(
                    cornerRadius = 24.dp,
                    isDark = deckColors.isDark,
                    useContentBackdrop = false,
                    refractionThickness = 14.dp,
                ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.customLyricsTitle(),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                        )
                        Text(
                            text = "${track.title} · ${track.artists}",
                            fontSize = 12.sp,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = strings.close)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onWriteOwn,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.lyricsWriteOwnCta(), fontSize = 12.5.sp)
                    }
                    if (hasOverride) {
                        OutlinedButton(
                            onClick = {
                                onResetToOriginal()
                                onDismiss()
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(strings.lyricsResetToOriginalAction(), fontSize = 12.sp)
                        }
                    }
                }

                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.dp)
                        }
                    }
                    errorMessage != null -> {
                        Text(
                            text = errorMessage,
                            fontSize = 13.sp,
                            color = colorScheme.error,
                        )
                    }
                    entries.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = strings.lyricsEmptyCommunityHint(),
                                fontSize = 13.sp,
                                color = colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 400.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(items = entries, key = { it.id }) { entry ->
                                val isExpanded = expandedId == entry.id
                                val authorLabel = entry.authorHandle?.takeIf { it.isNotBlank() }?.let { "@$it" }
                                    ?: entry.authorName.ifBlank { "User" }
                                val previewText = remember(entry.id, isExpanded) {
                                    if (entry.isSynced) {
                                        val limit = if (isExpanded) 24 else 5
                                        LrcParser.format(entry.lines.take(limit).map { LrcLine(it.timeMs, it.text) })
                                    } else {
                                        entry.fullText
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (entry.isSelected) colorScheme.primary.copy(alpha = 0.14f) else colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (entry.isSelected) colorScheme.primary.copy(alpha = 0.6f) else colorScheme.outline.copy(alpha = 0.35f),
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { expandedId = if (isExpanded) null else entry.id },
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Text(
                                                        text = authorLabel,
                                                        fontSize = 13.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = colorScheme.onSurface,
                                                    )
                                                    Text(
                                                        text = if (entry.isSynced) strings.lyricsSyncedBadge() else strings.lyricsPlainBadge(),
                                                        fontSize = 10.5.sp,
                                                        color = colorScheme.primary,
                                                    )
                                                }
                                                if (entry.note.isNotBlank()) {
                                                    Text(
                                                        text = entry.note,
                                                        fontSize = 11.5.sp,
                                                        color = colorScheme.onSurfaceVariant,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            // Rating controls (disabled on own entry)
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                IconButton(
                                                    onClick = { onVoteEntry(entry.id, if (entry.myVote == 1) 0 else 1) },
                                                    enabled = !entry.isMine,
                                                    modifier = Modifier.size(30.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.KeyboardArrowUp,
                                                        contentDescription = null,
                                                        tint = if (entry.myVote == 1) colorScheme.primary else colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                                Text(
                                                    text = entry.score.toString(),
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colorScheme.onSurface,
                                                )
                                                IconButton(
                                                    onClick = { onVoteEntry(entry.id, if (entry.myVote == -1) 0 else -1) },
                                                    enabled = !entry.isMine,
                                                    modifier = Modifier.size(30.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.KeyboardArrowDown,
                                                        contentDescription = null,
                                                        tint = if (entry.myVote == -1) colorScheme.error else colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }
                                        }

                                        Text(
                                            text = previewText,
                                            fontSize = 12.sp,
                                            color = colorScheme.onSurfaceVariant,
                                            maxLines = if (isExpanded) 18 else 3,
                                            overflow = TextOverflow.Ellipsis,
                                        )

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            if (entry.isMine) {
                                                IconButton(
                                                    onClick = { onDeleteEntry(entry.id) },
                                                    modifier = Modifier.size(32.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Delete,
                                                        contentDescription = null,
                                                        tint = colorScheme.error,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                }
                                            }
                                            TextButton(
                                                onClick = {
                                                    val asLyrics = if (entry.isSynced) {
                                                        LyricsResult.Synced(
                                                            lines = entry.lines.map { LrcLine(it.timeMs, it.text) },
                                                            sourceKind = LyricsSourceKind.PERSONAL,
                                                        )
                                                    } else {
                                                        LyricsResult.Plain(
                                                            text = entry.fullText,
                                                            sourceKind = LyricsSourceKind.PERSONAL,
                                                        )
                                                    }
                                                    onForkEntry(asLyrics)
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            ) {
                                                Text(strings.lyricsUseAsBaseAction(), fontSize = 12.sp)
                                            }
                                            Button(
                                                onClick = {
                                                    onApplyEntry(entry)
                                                    onDismiss()
                                                },
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            ) {
                                                Text(strings.lyricsApplyAction(), fontSize = 12.sp)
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
    }
}
