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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.platter.music.data.api.LrcParser
import com.platter.music.domain.model.LrcLine
import com.platter.music.domain.model.LyricsResult
import com.platter.music.domain.model.LyricsSourceKind
import com.platter.music.domain.model.Track
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.liquidGlass
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private data class SyncedEditorRow(
    val id: Long,
    val timeMs: Long,
    val text: String,
)

@Composable
private fun StampTimeButton(
    positionMsFlow: StateFlow<Long>,
    enabled: Boolean,
    labelPrefix: String,
    onStampMs: (Long) -> Unit,
) {
    val decisecondFlow = remember(positionMsFlow) {
        positionMsFlow.map { (it.coerceAtLeast(0L) / 100L) * 100L }.distinctUntilChanged()
    }
    val stampMs by decisecondFlow.collectAsStateWithLifecycle(initialValue = positionMsFlow.value)
    val ts = remember(stampMs) { LrcParser.formatTimestamp(stampMs) }
    Button(
        onClick = { onStampMs(positionMsFlow.value.coerceAtLeast(0L)) },
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = "$labelPrefix [$ts]",
            fontSize = 12.sp,
            maxLines = 1,
        )
    }
}

@Composable
fun LyricsEditorSheet(
    track: Track,
    initialLyrics: LyricsResult,
    isPlaying: Boolean,
    positionMsFlow: StateFlow<Long>,
    onTogglePlayPause: () -> Unit,
    onSaveMine: (isSynced: Boolean, lines: List<LrcLine>, fullText: String) -> Unit,
    onSaveAndPublish: ((isSynced: Boolean, lines: List<LrcLine>, fullText: String, note: String) -> Unit)?,
    onResetToOriginal: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val isLocalTrack = track.id.startsWith("local_")
    var nextRowId by remember(track.id, initialLyrics) { mutableLongStateOf(0L) }
    fun newRow(timeMs: Long, text: String) = SyncedEditorRow(id = nextRowId++, timeMs = timeMs, text = text)

    val initialSyncedLines = remember(track.id, initialLyrics) {
        when (initialLyrics) {
            is LyricsResult.Synced -> initialLyrics.lines
            is LyricsResult.Plain -> initialLyrics.text.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .mapIndexed { idx, txt -> LrcLine(idx * 3_000L, txt) }
                .toList()
            LyricsResult.Unavailable -> emptyList()
        }
    }
    var selectedTab by remember(track.id, initialLyrics) {
        mutableIntStateOf(if (initialLyrics is LyricsResult.Synced) 1 else 0)
    }
    var plainText by remember(track.id, initialLyrics) {
        mutableStateOf(
            when (initialLyrics) {
                is LyricsResult.Synced -> LrcParser.format(initialLyrics.lines)
                is LyricsResult.Plain -> initialLyrics.text
                LyricsResult.Unavailable -> ""
            },
        )
    }
    var noteText by remember(track.id) { mutableStateOf("") }
    val syncedLines = remember(track.id, initialLyrics) {
        mutableStateListOf<SyncedEditorRow>().apply {
            initialSyncedLines.forEach { add(SyncedEditorRow(id = nextRowId++, timeMs = it.timeMs, text = it.text)) }
        }
    }
    var activeSyncIdx by remember(track.id) { mutableIntStateOf(0) }

    PlatformBackHandler(onBack = onDismiss)

    fun switchToSyncedFromPlain() {
        val parsed = LrcParser.parse(plainText)
        syncedLines.clear()
        if (parsed.isNotEmpty()) {
            parsed.forEach { syncedLines.add(newRow(it.timeMs, it.text)) }
        } else {
            val raw = plainText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
            raw.forEachIndexed { idx, line -> syncedLines.add(newRow(idx * 3_000L, line)) }
        }
        activeSyncIdx = 0
        selectedTab = 1
    }

    fun switchToPlainFromSynced() {
        if (syncedLines.isNotEmpty()) {
            plainText = LrcParser.format(syncedLines.map { LrcLine(it.timeMs, it.text) })
        }
        selectedTab = 0
    }

    fun buildPayload(): Triple<Boolean, List<LrcLine>, String>? {
        return if (selectedTab == 1) {
            val clean = syncedLines.filter { it.text.isNotBlank() }.map { LrcLine(it.timeMs, it.text) }.sortedBy { it.timeMs }
            if (clean.isEmpty()) null else Triple(true, clean, "")
        } else {
            val trimmed = plainText.trim()
            if (trimmed.isEmpty()) null else {
                val autoLrc = LrcParser.parse(trimmed)
                if (autoLrc.isNotEmpty()) {
                    Triple(true, autoLrc, "")
                } else {
                    Triple(false, emptyList(), trimmed)
                }
            }
        }
    }
    val hasValidPayload by remember(selectedTab, plainText) {
        derivedStateOf {
            if (selectedTab == 1) syncedLines.any { it.text.isNotBlank() } else plainText.isNotBlank()
        }
    }

    val canReset = onResetToOriginal != null && when (initialLyrics) {
        is LyricsResult.Synced -> initialLyrics.sourceKind == LyricsSourceKind.PERSONAL || initialLyrics.sourceKind == LyricsSourceKind.CUSTOM
        is LyricsResult.Plain -> initialLyrics.sourceKind == LyricsSourceKind.PERSONAL || initialLyrics.sourceKind == LyricsSourceKind.CUSTOM
        LyricsResult.Unavailable -> false
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (deckColors.isDark) 0.62f else 0.36f))
            .clickable(onClick = onDismiss)
            .imePadding()
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colorScheme.surface.copy(alpha = if (deckColors.isDark) 0.94f else 0.96f),
            border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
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
                            text = strings.editLyricsAction(),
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

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedTab == 0,
                        onClick = { if (selectedTab != 0) switchToPlainFromSynced() },
                        label = { Text(strings.lyricsTabPlain(), fontSize = 12.5.sp) },
                    )
                    FilterChip(
                        selected = selectedTab == 1,
                        onClick = { if (selectedTab != 1) switchToSyncedFromPlain() },
                        label = { Text(strings.lyricsTabSynced(), fontSize = 12.5.sp) },
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    if (canReset) {
                        TextButton(
                            onClick = {
                                onResetToOriginal?.invoke()
                                onDismiss()
                            },
                        ) {
                            Text(strings.lyricsResetToOriginalAction(), fontSize = 12.sp, color = colorScheme.error)
                        }
                    }
                }

                if (selectedTab == 0) {
                    OutlinedTextField(
                        value = plainText,
                        onValueChange = { plainText = it },
                        label = { Text("${strings.lyricsTabPlain()} / [mm:ss.xx] LRC") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                            .trackTextInputFocus(),
                        singleLine = false,
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(
                            onClick = onTogglePlayPause,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(colorScheme.primary.copy(alpha = 0.16f)),
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = colorScheme.primary,
                            )
                        }
                        StampTimeButton(
                            positionMsFlow = positionMsFlow,
                            enabled = syncedLines.isNotEmpty(),
                            labelPrefix = strings.lyricsStampTimeAction(),
                            onStampMs = { nowMs ->
                                if (syncedLines.isNotEmpty() && activeSyncIdx in syncedLines.indices) {
                                    syncedLines[activeSyncIdx] = syncedLines[activeSyncIdx].copy(timeMs = nowMs)
                                    if (activeSyncIdx < syncedLines.lastIndex) activeSyncIdx++
                                }
                            },
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        TextButton(
                            onClick = {
                                for (i in syncedLines.indices) {
                                    val r = syncedLines[i]
                                    syncedLines[i] = r.copy(timeMs = (r.timeMs - 200L).coerceAtLeast(0L))
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        ) { Text("-0.2s", fontSize = 11.sp) }
                        TextButton(
                            onClick = {
                                for (i in syncedLines.indices) {
                                    val r = syncedLines[i]
                                    syncedLines[i] = r.copy(timeMs = (r.timeMs + 200L).coerceAtLeast(0L))
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                        ) { Text("+0.2s", fontSize = 11.sp) }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(syncedLines, key = { it.id }) { row ->
                            val idx = syncedLines.indexOfFirst { it.id == row.id }
                            if (idx < 0) return@items
                            val isActive = idx == activeSyncIdx
                            val timeLabel = remember(row.timeMs) { LrcParser.formatTimestamp(row.timeMs) }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isActive) colorScheme.primary.copy(alpha = 0.14f) else colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                border = if (isActive) BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.55f)) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { activeSyncIdx = idx },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = timeLabel,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colorScheme.primary,
                                        modifier = Modifier.clickable {
                                            val curIdx = syncedLines.indexOfFirst { it.id == row.id }
                                            if (curIdx >= 0) {
                                                syncedLines[curIdx] = row.copy(timeMs = (row.timeMs + 100L).coerceAtLeast(0L))
                                            }
                                        },
                                    )
                                    OutlinedTextField(
                                        value = row.text,
                                        onValueChange = { next ->
                                            val curIdx = syncedLines.indexOfFirst { it.id == row.id }
                                            if (curIdx >= 0) syncedLines[curIdx] = row.copy(text = next)
                                        },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f).trackTextInputFocus(),
                                    )
                                    IconButton(
                                        onClick = {
                                            val curIdx = syncedLines.indexOfFirst { it.id == row.id }
                                            if (curIdx >= 0) {
                                                syncedLines.removeAt(curIdx)
                                                if (activeSyncIdx >= syncedLines.size) {
                                                    activeSyncIdx = (syncedLines.size - 1).coerceAtLeast(0)
                                                }
                                            }
                                        },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                        item(key = "add_row_btn") {
                            TextButton(
                                onClick = {
                                    syncedLines.add(newRow(positionMsFlow.value.coerceAtLeast(0L), ""))
                                    activeSyncIdx = syncedLines.lastIndex
                                },
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("+", fontSize = 12.sp)
                            }
                        }
                    }
                }

                if (!isLocalTrack && onSaveAndPublish != null) {
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { if (it.length <= 160) noteText = it },
                        label = { Text(strings.lyricsNoteLabel(), fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .trackTextInputFocus(),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = {
                            val payload = buildPayload()
                            if (payload != null) {
                                onSaveMine(payload.first, payload.second, payload.third)
                            }
                        },
                        enabled = hasValidPayload,
                    ) {
                        Text(strings.lyricsSaveMineAction(), fontSize = 12.5.sp)
                    }
                    if (!isLocalTrack && onSaveAndPublish != null) {
                        Button(
                            onClick = {
                                val payload = buildPayload()
                                if (payload != null) {
                                    onSaveAndPublish(payload.first, payload.second, payload.third, noteText)
                                }
                            },
                            enabled = hasValidPayload,
                        ) {
                            Text(strings.lyricsSaveAndPublishAction(), fontSize = 12.5.sp)
                        }
                    }
                }
            }
        }
    }
}
