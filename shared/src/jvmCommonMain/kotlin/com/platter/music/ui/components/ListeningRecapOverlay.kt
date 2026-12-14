package com.platter.music.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.platter.music.domain.ListeningRecap
import com.platter.music.domain.ListeningRecapCalculator
import com.platter.music.domain.ListeningStatsCalculator
import com.platter.music.domain.PlayStatsPeriod
import com.platter.music.domain.RecapAlbumEntry
import com.platter.music.domain.RecapArtistEntry
import com.platter.music.domain.RecapTrackEntry
import com.platter.music.domain.model.Track
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.PlatterDeckColors
import com.platter.music.ui.theme.PlatterStrings
import kotlinx.coroutines.launch

@Composable
fun ListeningRecapOverlay(
    selectedPeriod: PlayStatsPeriod,
    recap: ListeningRecap,
    isLoading: Boolean,
    errorMessage: String? = null,
    onRetry: () -> Unit = {},
    personalTopTrackIds: Set<String>,
    audioEnergyProvider: () -> Float = { 0f },
    onSelectPeriod: (PlayStatsPeriod) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onOpenArtist: (Long, String) -> Unit,
    onStartWaveByArtist: (Long, String) -> Unit,
    onStartMyWave: () -> Unit,
    onOpenAlbum: (String) -> Unit = {},
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PlatformBackHandler(onBack = onDismiss)

    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val slideTitles = strings.recapSlideTitles
    val uiActions = LocalPlatformUiActions.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { slideTitles.size })
    var isSharing by remember { mutableStateOf(false) }

    fun triggerShare() {
        if (isSharing || recap.totalPlays <= 0) return
        scope.launch {
            isSharing = true
            val topCoverUrl = recap.topTracks.firstOrNull()?.coverUrl ?: recap.topArtists.firstOrNull()?.coverUrl
            val localizedPeriod = strings.statsPeriodFull(recap.period)
            val localizedRange = strings.localizedPeriodRange(recap.period, recap.periodRangeLabel)
            val summaryText = buildString {
                appendLine("Platter · $localizedPeriod ($localizedRange)")
                appendLine("${strings.formatPlaysCount(recap.totalPlays)} · ≈ ${strings.formatListeningTime(recap.estimatedMinutes)}")
                recap.topArtists.firstOrNull()?.let { appendLine("${strings.recapTopArtistLabel}: ${it.name}") }
                recap.topTracks.firstOrNull()?.let { appendLine("${strings.recapTopTrackLabel}: ${it.title} — ${it.artists} (${it.plays})") }
            }.trim()
            uiActions.shareRecapPoster(
                recap = recap,
                strings = strings,
                coverUrl = topCoverUrl,
                bgColor = colorScheme.background.toArgb(),
                surfaceColor = colorScheme.surface.toArgb(),
                surfaceVariantColor = colorScheme.surfaceVariant.toArgb(),
                primaryColor = colorScheme.primary.toArgb(),
                onPrimaryColor = colorScheme.onPrimary.toArgb(),
                onSurfaceColor = colorScheme.onSurface.toArgb(),
                mutedColor = colorScheme.onSurfaceVariant.toArgb(),
                outlineColor = colorScheme.outline.toArgb(),
                vinylBodyColor = deckColors.vinylBody.toArgb(),
                summaryText = summaryText,
            )
            isSharing = false
        }
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        color = colorScheme.background,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            colorScheme.primary.copy(alpha = if (deckColors.isDark) 0.18f else 0.11f),
                            colorScheme.background,
                            colorScheme.background,
                        ),
                    ),
                )
                .systemBarsPadding()
                .displayCutoutPadding(),
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isLandscape = maxWidth > maxHeight && maxWidth >= 520.dp

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = if (isLandscape) 20.dp else 16.dp, vertical = if (isLandscape) 6.dp else 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Header + Period Switcher (compact inline row in landscape, stacked in portrait)
                    if (isLandscape) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RecapTitleBadge()
                            RecapPeriodSwitcher(
                                selectedPeriod = selectedPeriod,
                                onSelectPeriod = onSelectPeriod,
                                modifier = Modifier.weight(1f).widthIn(max = 360.dp),
                            )
                            RecapHeaderActions(
                                canShare = recap.totalPlays > 0,
                                isSharing = isSharing,
                                onShare = ::triggerShare,
                                onDismiss = onDismiss,
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            RecapTitleBadge()
                            RecapHeaderActions(
                                canShare = recap.totalPlays > 0,
                                isSharing = isSharing,
                                onShare = ::triggerShare,
                                onDismiss = onDismiss,
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        RecapPeriodSwitcher(
                            selectedPeriod = selectedPeriod,
                            onSelectPeriod = onSelectPeriod,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Spacer(modifier = Modifier.height(if (isLandscape) 8.dp else 10.dp))

                    // Interactive Story Progress Bars
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 780.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        slideTitles.forEachIndexed { idx, label ->
                            val selected = pagerState.currentPage == idx
                            val passed = pagerState.currentPage >= idx
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { scope.launch { pagerState.animateScrollToPage(idx) } }
                                    .padding(vertical = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (passed) colorScheme.primary else colorScheme.outline.copy(alpha = 0.6f),
                                        ),
                                )
                                if (!isLandscape || selected) {
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = label,
                                        fontSize = 10.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) colorScheme.primary else colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(if (isLandscape) 6.dp else 10.dp))

                    // Main Content Area
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            isLoading && (recap.totalPlays == 0 || recap.period != selectedPeriod) -> {
                                CircularProgressIndicator(color = colorScheme.primary)
                            }
                            !isLoading && !errorMessage.isNullOrBlank() && recap.totalPlays == 0 -> {
                                Column(
                                    modifier = Modifier.padding(horizontal = 24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = errorMessage,
                                        color = colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        fontSize = 14.sp,
                                    )
                                    OutlinedButton(onClick = onRetry, shape = CircleShape) {
                                        Text(strings.retryAction, color = colorScheme.primary)
                                    }
                                }
                            }
                            recap.totalPlays == 0 -> {
                                RecapEmptyState(
                                    selectedPeriod = selectedPeriod,
                                    onTryAllTime = { onSelectPeriod(PlayStatsPeriod.ALL_TIME) },
                                    onStartWave = {
                                        onDismiss()
                                        onStartMyWave()
                                    },
                                )
                            }
                            else -> {
                                HorizontalPager(
                                    state = pagerState,
                                    modifier = Modifier.fillMaxSize(),
                                ) { page ->
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        val contentModifier = Modifier
                                            .fillMaxSize()
                                            .widthIn(max = 880.dp)
                                        when (page) {
                                            0 -> RecapOverviewSlide(
                                                recap = recap,
                                                isLandscape = isLandscape,
                                                modifier = contentModifier,
                                            )
                                            1 -> RecapHabitsSlide(
                                                recap = recap,
                                                isLandscape = isLandscape,
                                                modifier = contentModifier,
                                            )
                                            2 -> RecapTopArtistSlide(
                                                recap = recap,
                                                isLandscape = isLandscape,
                                                onOpenArtist = { aid, name ->
                                                    onDismiss()
                                                    onOpenArtist(aid, name)
                                                },
                                                onStartWave = { aid, name ->
                                                    onDismiss()
                                                    onStartWaveByArtist(aid, name)
                                                },
                                                modifier = contentModifier,
                                            )
                                            3 -> RecapTopTracksSlide(
                                                recap = recap,
                                                isLandscape = isLandscape,
                                                personalTopTrackIds = personalTopTrackIds,
                                                audioEnergyProvider = audioEnergyProvider,
                                                onPlayEntry = { entry ->
                                                    val playable = recap.topTracks.mapNotNull { it.track }
                                                    val target = entry.track ?: return@RecapTopTracksSlide
                                                    onDismiss()
                                                    onPlayTrack(target, playable.ifEmpty { listOf(target) })
                                                },
                                                modifier = contentModifier,
                                            )
                                            4 -> RecapDiscoveryTasteSlide(
                                                recap = recap,
                                                isLandscape = isLandscape,
                                                personalTopTrackIds = personalTopTrackIds,
                                                audioEnergyProvider = audioEnergyProvider,
                                                onOpenAlbum = { albumId ->
                                                    onDismiss()
                                                    onOpenAlbum(albumId)
                                                },
                                                onPlayTrack = { target, list ->
                                                    onDismiss()
                                                    onPlayTrack(target, list)
                                                },
                                                modifier = contentModifier,
                                            )
                                            else -> RecapPosterSlide(
                                                recap = recap,
                                                deckColors = deckColors,
                                                isLandscape = isLandscape,
                                                isSharing = isSharing,
                                                onShare = ::triggerShare,
                                                modifier = contentModifier,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Bottom Slide Controls
                    if (recap.totalPlays > 0) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 880.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (pagerState.currentPage > 0) {
                                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                                    } else {
                                        onDismiss()
                                    }
                                },
                                border = BorderStroke(1.dp, colorScheme.outline),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            ) {
                                if (pagerState.currentPage > 0) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp), tint = colorScheme.onSurface)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.back, color = colorScheme.onSurface, fontSize = 13.sp)
                                } else {
                                    Text(strings.close, color = colorScheme.onSurface, fontSize = 13.sp)
                                }
                            }

                            Text(
                                text = "${pagerState.currentPage + 1} / ${slideTitles.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.onSurfaceVariant,
                            )

                            if (pagerState.currentPage < slideTitles.lastIndex) {
                                Button(
                                    onClick = {
                                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colorScheme.primary,
                                        contentColor = colorScheme.onPrimary,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                ) {
                                    Text(strings.recapNextCta, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            } else {
                                Button(
                                    onClick = ::triggerShare,
                                    enabled = !isSharing,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colorScheme.primary,
                                        contentColor = colorScheme.onPrimary,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isSharing) strings.recapPreparing else strings.recapShareCta, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
private fun RecapTitleBadge() {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            shape = CircleShape,
            color = colorScheme.primary.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.4f)),
            modifier = Modifier.size(34.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(18.dp))
            }
        }
        Column {
            Text(strings.recapHeaderCaps, style = MaterialTheme.typography.labelSmall, color = colorScheme.primary)
            Text(strings.recapYourStats, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colorScheme.onBackground)
        }
    }
}

@Composable
private fun RecapHeaderActions(
    canShare: Boolean,
    isSharing: Boolean,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (canShare) {
            IconButton(onClick = onShare, enabled = !isSharing) {
                if (isSharing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = colorScheme.primary)
                } else {
                    Icon(Icons.Rounded.Share, contentDescription = strings.recapShareChooserTitle, tint = colorScheme.primary)
                }
            }
        }
        IconButton(onClick = onDismiss) {
            Icon(Icons.Rounded.Close, contentDescription = strings.close, tint = colorScheme.onBackground)
        }
    }
}

@Composable
private fun RecapPeriodSwitcher(
    selectedPeriod: PlayStatsPeriod,
    onSelectPeriod: (PlayStatsPeriod) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, colorScheme.outline),
        modifier = modifier,
    ) {
        Row(modifier = Modifier.padding(3.dp)) {
            PlayStatsPeriod.entries.forEach { period ->
                val selected = period == selectedPeriod
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) colorScheme.primary else Color.Transparent)
                        .clickable { onSelectPeriod(period) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = strings.statsPeriodFull(period),
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun RecapEmptyState(
    selectedPeriod: PlayStatsPeriod,
    onTryAllTime: () -> Unit,
    onStartWave: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colorScheme.surface,
        border = BorderStroke(1.dp, colorScheme.outline),
        modifier = Modifier.widthIn(max = 460.dp),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(42.dp))
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = strings.recapEmptyTitle,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = strings.recapEmptyBody,
                fontSize = 13.sp,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (selectedPeriod != PlayStatsPeriod.ALL_TIME) {
                    OutlinedButton(onClick = onTryAllTime, border = BorderStroke(1.dp, colorScheme.outline)) {
                        Text(strings.statsAllTimeFull, color = colorScheme.onSurface)
                    }
                }
                Button(
                    onClick = onStartWave,
                    colors = ButtonDefaults.buttonColors(containerColor = colorScheme.primary, contentColor = colorScheme.onPrimary),
                ) {
                    Text(strings.myWaveTitle)
                }
            }
        }
    }
}

@Composable
private fun RecapOverviewSlide(
    recap: ListeningRecap,
    isLandscape: Boolean,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val heroCard: @Composable (Modifier) -> Unit = { m ->
        Surface(
            modifier = m,
            shape = RoundedCornerShape(22.dp),
            color = colorScheme.surface,
            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.45f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            listOf(colorScheme.primary.copy(alpha = 0.16f), colorScheme.surface),
                        ),
                    )
                    .padding(18.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = strings.localizedPeriodRange(recap.period, recap.periodRangeLabel).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        recap.periodDeltaPercent?.let { delta ->
                            val sign = if (delta >= 0) "+" else ""
                            val deltaColor = if (delta >= 0) colorScheme.primary else colorScheme.error
                            Surface(
                                shape = CircleShape,
                                color = deltaColor.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, deltaColor.copy(alpha = 0.35f)),
                            ) {
                                Text(
                                    text = "$sign$delta%",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = deltaColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = strings.formatPlaysCount(recap.totalPlays),
                        fontSize = if (isLandscape) 26.sp else 30.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colorScheme.onSurface,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(16.dp))
                        val timeText = if (recap.actualListenedMinutes > 0) {
                            strings.formatListeningTime(recap.estimatedMinutes)
                        } else {
                            strings.formatRecapTimePhrase(recap.estimatedMinutes)
                        }
                        Text(
                            text = timeText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                    recap.timeOfDayVibe?.let { vibe ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, colorScheme.outline),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(strings.vibeTitle(vibe), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.primary)
                                Text(strings.vibeSubtitle(vibe), fontSize = 11.5.sp, color = colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    val detailsCard: @Composable (Modifier) -> Unit = { m ->
        Column(modifier = m, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RecapMetricTile(strings.recapMetricsTracks, recap.uniqueTracks.toString(), Modifier.weight(1f))
                RecapMetricTile(strings.recapMetricsArtists, recap.uniqueArtists.toString(), Modifier.weight(1f))
                val thirdLabel = if (recap.peakMonth != null) strings.recapMetricsPeak else strings.recapMetricsDays
                val thirdValue = recap.peakMonth?.let { strings.monthFull(it.monthIndex) } ?: recap.activeDays.coerceAtLeast(1).toString()
                RecapMetricTile(thirdLabel, thirdValue, Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RecapMetricTile(strings.recapMetricsDays, recap.activeDays.coerceAtLeast(1).toString(), Modifier.weight(1f))
                RecapMetricTile(strings.recapAvgPerDayLabel, strings.formatListeningTime(recap.avgMinutesPerActiveDay), Modifier.weight(1f))
                RecapMetricTile(strings.recapDiversityLabel, "${recap.diversityPercent}%", Modifier.weight(1f))
            }
            if (recap.monthlyActivity.any { it.count > 0.0 }) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = colorScheme.surface,
                    border = BorderStroke(1.dp, colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = strings.recapMonthlyActivityCaps,
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.primary,
                        )
                        MonthlyStreamsChart(
                            buckets = recap.monthlyActivity,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }

    if (isLandscape) {
        Row(
            modifier = modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                heroCard(Modifier.fillMaxWidth())
            }
            Box(modifier = Modifier.weight(1.1f).verticalScroll(rememberScrollState())) {
                detailsCard(Modifier.fillMaxWidth())
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            heroCard(Modifier.fillMaxWidth())
            detailsCard(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun RecapMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = colorScheme.surface,
        border = BorderStroke(1.dp, colorScheme.outline),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = label,
                fontSize = 11.sp,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RecapHabitsSlide(
    recap: ListeningRecap,
    isLandscape: Boolean,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current

    val rhythmCard: @Composable (Modifier) -> Unit = { m ->
        Column(modifier = m, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RecapMetricTile(strings.recapStreakLabel, "${recap.currentStreakDays}", Modifier.weight(1f))
                RecapMetricTile(strings.recapBestStreakLabel, "${recap.longestStreakDays}", Modifier.weight(1f))
                val peakHrStr = recap.peakHour?.let { h -> "${h.toString().padStart(2, '0')}:00" } ?: "—"
                RecapMetricTile(strings.recapPeakHourLabel, peakHrStr, Modifier.weight(1f))
            }
            if (recap.hourlyCounts.any { it > 0 }) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colorScheme.surface,
                    border = BorderStroke(1.dp, colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(strings.recapHoursHeaderCaps, style = MaterialTheme.typography.labelSmall, color = colorScheme.primary)
                        HourlyRhythmBarChart(counts = recap.hourlyCounts, peakHour = recap.peakHour)
                    }
                }
            }
            if (recap.weekdayCounts.any { it > 0 }) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colorScheme.surface,
                    border = BorderStroke(1.dp, colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(strings.recapWeekdaysHeaderCaps, style = MaterialTheme.typography.labelSmall, color = colorScheme.primary)
                            recap.peakWeekdayIndex?.let { idx ->
                                Text(
                                    text = "${strings.recapPeakDayLabel}: ${strings.weekdayNamesShort.getOrElse(idx) { "" }}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        WeekdayRhythmBarChart(
                            counts = recap.weekdayCounts,
                            labels = strings.weekdayNamesShort,
                            peakIndex = recap.peakWeekdayIndex,
                        )
                    }
                }
            }
        }
    }

    val depthCard: @Composable (Modifier) -> Unit = { m ->
        Surface(
            modifier = m,
            shape = RoundedCornerShape(18.dp),
            color = colorScheme.surface,
            border = BorderStroke(1.dp, colorScheme.outline),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(strings.recapDepthHeaderCaps, style = MaterialTheme.typography.labelSmall, color = colorScheme.primary)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RecapMetricTile(
                        strings.recapCompletionLabel,
                        recap.avgCompletionPercent?.let { "$it%" } ?: "—",
                        Modifier.weight(1f),
                    )
                    RecapMetricTile(
                        strings.recapSkipsLabel,
                        recap.skipRatePercent?.let { "${recap.skipCount} ($it%)" } ?: recap.skipCount.toString(),
                        Modifier.weight(1f),
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RecapMetricTile(
                        strings.recapSessionsLabel,
                        recap.sessionCount.toString(),
                        Modifier.weight(1f),
                    )
                    RecapMetricTile(
                        strings.recapMarathonLabel,
                        if (recap.longestSessionMinutes > 0) strings.formatListeningTime(recap.longestSessionMinutes) else "—",
                        Modifier.weight(1f),
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RecapMetricTile(
                        strings.recapAvgDurationLabel,
                        if (recap.avgTrackDurationSec > 0) strings.formatDurationSecLabel(recap.avgTrackDurationSec) else "—",
                        Modifier.weight(1f),
                    )
                    RecapMetricTile(
                        strings.recapAvgPerDayLabel,
                        "${recap.avgPlaysPerActiveDay} tr",
                        Modifier.weight(1f),
                    )
                }
            }
        }
    }

    if (isLandscape) {
        Row(
            modifier = modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(modifier = Modifier.weight(1.1f).verticalScroll(rememberScrollState())) { rhythmCard(Modifier.fillMaxWidth()) }
            Box(modifier = Modifier.weight(0.9f).verticalScroll(rememberScrollState())) { depthCard(Modifier.fillMaxWidth()) }
        }
    } else {
        Column(
            modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            rhythmCard(Modifier.fillMaxWidth())
            depthCard(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun HourlyRhythmBarChart(
    counts: List<Int>,
    peakHour: Int?,
) {
    val colorScheme = MaterialTheme.colorScheme
    var selectedHour by remember(counts) { mutableIntStateOf(peakHour ?: 18) }
    val maxCount = (counts.maxOrNull() ?: 1).coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(72.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            for (h in 0 until 24) {
                val c = counts.getOrElse(h) { 0 }
                val frac = (c.toFloat() / maxCount.toFloat()).coerceIn(0f, 1f)
                val isSelected = selectedHour == h
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { selectedHour = h },
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.76f)
                            .fillMaxHeight(if (c > 0) 0.14f + 0.86f * frac else 0.08f)
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .background(
                                when {
                                    isSelected -> colorScheme.primary
                                    c > 0 -> colorScheme.primary.copy(alpha = 0.42f)
                                    else -> colorScheme.outline.copy(alpha = 0.35f)
                                },
                            ),
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            listOf("00", "06", "12", "18", "23").forEach { lbl ->
                Text(lbl, fontSize = 10.sp, color = colorScheme.onSurfaceVariant)
            }
        }
        val selCount = counts.getOrElse(selectedHour) { 0 }
        Text(
            text = "${selectedHour.toString().padStart(2, '0')}:00 · $selCount",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = colorScheme.primary,
        )
    }
}

@Composable
private fun WeekdayRhythmBarChart(
    counts: List<Int>,
    labels: List<String>,
    peakIndex: Int?,
) {
    val colorScheme = MaterialTheme.colorScheme
    val maxCount = (counts.maxOrNull() ?: 1).coerceAtLeast(1)
    Row(
        modifier = Modifier.fillMaxWidth().height(84.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        for (i in 0 until 7) {
            val c = counts.getOrElse(i) { 0 }
            val frac = (c.toFloat() / maxCount.toFloat()).coerceIn(0f, 1f)
            val isPeak = i == peakIndex
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                if (c > 0) {
                    Text(
                        text = c.toString(),
                        fontSize = 10.sp,
                        fontWeight = if (isPeak) FontWeight.Bold else FontWeight.Normal,
                        color = if (isPeak) colorScheme.primary else colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.65f)
                        .height((10f + 38f * frac).dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (isPeak) colorScheme.primary else colorScheme.primary.copy(alpha = if (c > 0) 0.42f else 0.14f),
                        ),
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = labels.getOrElse(i) { "" },
                    fontSize = 11.sp,
                    fontWeight = if (isPeak) FontWeight.Bold else FontWeight.Medium,
                    color = if (isPeak) colorScheme.primary else colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RecapDiscoveryTasteSlide(
    recap: ListeningRecap,
    isLandscape: Boolean,
    personalTopTrackIds: Set<String>,
    audioEnergyProvider: () -> Float,
    onOpenAlbum: (String) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    var showAllAlbums by remember(recap) { mutableStateOf(false) }

    val discoveryAndRepeat: @Composable (Modifier) -> Unit = { m ->
        Column(modifier = m, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colorScheme.surface,
                border = BorderStroke(1.dp, colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.recapDiscoveryCaps, style = MaterialTheme.typography.labelSmall, color = colorScheme.primary)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RecapMetricTile(
                            strings.recapNewTracksLabel,
                            "${recap.newTracksDiscovered} (${recap.newTracksPercent}%)",
                            Modifier.weight(1f),
                        )
                        RecapMetricTile(
                            strings.recapNewArtistsLabel,
                            recap.newArtistsDiscovered.toString(),
                            Modifier.weight(1f),
                        )
                        RecapMetricTile(
                            strings.recapDiversityLabel,
                            "${recap.diversityPercent}%",
                            Modifier.weight(1f),
                        )
                    }
                }
            }

            recap.repeatChampion?.let { rep ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colorScheme.surface,
                    border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.42f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = rep.track != null) {
                                rep.track?.let { tr -> onPlayTrack(tr, listOf(tr)) }
                            }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Star, contentDescription = null, tint = colorScheme.primary.copy(alpha = 0.45f))
                            if (!rep.coverUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = rep.coverUrl,
                                    contentDescription = rep.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.recapRepeatCaps, style = MaterialTheme.typography.labelSmall, color = colorScheme.primary)
                            Text(rep.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(rep.artists, fontSize = 12.sp, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${rep.maxDayPlays}x", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = colorScheme.primary)
                            Text("${rep.totalPlays} total", fontSize = 11.sp, color = colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    val albumsAndForgotten: @Composable (Modifier) -> Unit = { m ->
        Column(modifier = m, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (recap.topAlbums.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colorScheme.surface,
                    border = BorderStroke(1.dp, colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(strings.recapTopAlbumsCaps, style = MaterialTheme.typography.labelSmall, color = colorScheme.primary)
                            if (recap.topAlbums.size > 5) {
                                Surface(
                                    onClick = { showAllAlbums = !showAllAlbums },
                                    shape = CircleShape,
                                    color = colorScheme.primary.copy(alpha = 0.12f),
                                ) {
                                    Text(
                                        text = if (showAllAlbums) strings.showLessLabel else "${strings.allCountPrefix} (${recap.topAlbums.size})",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                        val visibleAlbums = if (showAllAlbums) recap.topAlbums else recap.topAlbums.take(5)
                        visibleAlbums.forEach { album ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onOpenAlbum(album.albumId) }
                                    .padding(vertical = 4.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text("${album.rank}", fontWeight = FontWeight.Bold, color = colorScheme.primary, modifier = Modifier.width(18.dp))
                                Box(
                                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(8.dp)).background(colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Album, contentDescription = null, tint = colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                    if (!album.coverUrl.isNullOrBlank()) {
                                        AsyncImage(model = album.coverUrl, contentDescription = album.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(album.title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(album.artists, fontSize = 11.5.sp, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text("${album.plays}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colorScheme.primary)
                            }
                        }
                    }
                }
            }

            if (recap.forgottenFavorites.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colorScheme.surface,
                    border = BorderStroke(1.dp, colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(strings.recapForgottenCaps, style = MaterialTheme.typography.labelSmall, color = colorScheme.primary)
                        val playable = recap.forgottenFavorites.mapNotNull { it.track }
                        recap.forgottenFavorites.forEach { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = entry.track != null) {
                                        entry.track?.let { tr -> onPlayTrack(tr, playable.ifEmpty { listOf(tr) }) }
                                    }
                                    .padding(vertical = 4.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                VinylTrackCover(
                                    coverUrl = entry.coverUrl,
                                    size = 38.dp,
                                    isPersonalTop = personalTopTrackIds.contains(entry.trackId),
                                    playCount = entry.plays,
                                    audioEnergyProvider = audioEnergyProvider,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(entry.artists, fontSize = 11.5.sp, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text("${entry.plays}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }

    if (isLandscape) {
        Row(
            modifier = modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(modifier = Modifier.weight(0.95f).verticalScroll(rememberScrollState())) { discoveryAndRepeat(Modifier.fillMaxWidth()) }
            Box(modifier = Modifier.weight(1.05f).verticalScroll(rememberScrollState())) { albumsAndForgotten(Modifier.fillMaxWidth()) }
        }
    } else {
        Column(
            modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            discoveryAndRepeat(Modifier.fillMaxWidth())
            albumsAndForgotten(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun RecapTopArtistSlide(
    recap: ListeningRecap,
    isLandscape: Boolean,
    onOpenArtist: (Long, String) -> Unit,
    onStartWave: (Long, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val top = recap.topArtists.firstOrNull()
    if (top == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(strings.recapNoArtistData, color = colorScheme.onSurfaceVariant)
        }
        return
    }

    val spotlightCard: @Composable (Modifier) -> Unit = { m ->
        Surface(
            modifier = m,
            shape = RoundedCornerShape(22.dp),
            color = colorScheme.surface,
            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.45f)),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(strings.recapTopArtistCaps, style = MaterialTheme.typography.labelSmall, color = colorScheme.primary)
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = CircleShape,
                    color = colorScheme.surfaceVariant,
                    border = BorderStroke(2.dp, colorScheme.primary),
                    modifier = Modifier.size(if (isLandscape) 86.dp else 104.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (top.coverUrl != null) {
                            AsyncImage(
                                model = top.coverUrl,
                                contentDescription = top.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(Icons.Rounded.Person, contentDescription = null, tint = colorScheme.onSurfaceVariant, modifier = Modifier.size(44.dp))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = top.name,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = strings.formatArtistStreamsLine(ListeningStatsCalculator.formatWeightedStreams(top.weightedStreams), top.sharePercent),
                    fontSize = 12.5.sp,
                    color = colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onOpenArtist(top.artistId, top.name) },
                        border = BorderStroke(1.dp, colorScheme.outline),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(strings.recapToArtist, fontSize = 12.sp, color = colorScheme.onSurface)
                    }
                    Button(
                        onClick = { onStartWave(top.artistId, top.name) },
                        colors = ButtonDefaults.buttonColors(containerColor = colorScheme.primary, contentColor = colorScheme.onPrimary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.recapWaveShort, fontSize = 12.sp)
                    }
                }
            }
        }
    }

    val runnersCard: @Composable (Modifier) -> Unit = { m ->
        Surface(
            modifier = m,
            shape = RoundedCornerShape(20.dp),
            color = colorScheme.surface,
            border = BorderStroke(1.dp, colorScheme.outline),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(strings.recapTopArtistsCaps, style = MaterialTheme.typography.labelSmall, color = colorScheme.primary)
                recap.topArtists.forEach { art ->
                    RecapArtistRow(art = art, onClick = { onOpenArtist(art.artistId, art.name) })
                }
            }
        }
    }

    if (isLandscape) {
        Row(
            modifier = modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(0.95f).verticalScroll(rememberScrollState())) {
                spotlightCard(Modifier.fillMaxWidth())
            }
            Box(modifier = Modifier.weight(1.1f).verticalScroll(rememberScrollState())) {
                runnersCard(Modifier.fillMaxWidth())
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            spotlightCard(Modifier.fillMaxWidth())
            if (recap.topArtists.size > 1) {
                runnersCard(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun RecapArtistRow(
    art: RecapArtistEntry,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "#${art.rank}",
            style = MaterialTheme.typography.labelSmall,
            color = if (art.rank == 1) colorScheme.primary else colorScheme.onSurfaceVariant,
            modifier = Modifier.width(26.dp),
        )
        Surface(
            shape = CircleShape,
            color = colorScheme.surfaceVariant,
            modifier = Modifier.size(34.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (art.coverUrl != null) {
                    AsyncImage(model = art.coverUrl, contentDescription = art.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(Icons.Rounded.Person, contentDescription = null, tint = colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = art.name,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = ListeningStatsCalculator.formatWeightedStreams(art.weightedStreams),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = colorScheme.primary,
        )
    }
}

@Composable
private fun RecapTopTracksSlide(
    recap: ListeningRecap,
    isLandscape: Boolean,
    personalTopTrackIds: Set<String>,
    audioEnergyProvider: () -> Float,
    onPlayEntry: (RecapTrackEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    var showAllTracks by remember(recap) { mutableStateOf(false) }
    val top = recap.topTracks.firstOrNull()
    if (top == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(strings.recapNoTracksPeriod, color = colorScheme.onSurfaceVariant)
        }
        return
    }

    val heroTrackCard: @Composable (Modifier) -> Unit = { m ->
        Surface(
            modifier = m.clickable(enabled = top.track != null) { onPlayEntry(top) },
            shape = RoundedCornerShape(22.dp),
            color = colorScheme.surface,
            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.45f)),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(strings.recapTopTrackCaps, style = MaterialTheme.typography.labelSmall, color = colorScheme.primary)
                Spacer(modifier = Modifier.height(10.dp))
                VinylTrackCover(
                    coverUrl = top.coverUrl,
                    size = if (isLandscape) 86.dp else 104.dp,
                    isPopular = top.track?.isPopular == true,
                    isPersonalTop = top.isPersonalTop || personalTopTrackIds.contains(top.trackId),
                    playCount = top.plays,
                    playStatsPeriod = recap.period,
                    showCornerRibbon = false,
                    audioEnergyProvider = audioEnergyProvider,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = top.title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${top.artists} · ${strings.formatPlaysCount(top.plays)}",
                    fontSize = 12.5.sp,
                    color = colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (top.track != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { onPlayEntry(top) },
                        colors = ButtonDefaults.buttonColors(containerColor = colorScheme.primary, contentColor = colorScheme.onPrimary),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.recapPlayCta, fontSize = 12.5.sp)
                    }
                }
            }
        }
    }

    val trackListCard: @Composable (Modifier) -> Unit = { m ->
        Surface(
            modifier = m,
            shape = RoundedCornerShape(20.dp),
            color = colorScheme.surface,
            border = BorderStroke(1.dp, colorScheme.outline),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(strings.recapTopTracksCaps, style = MaterialTheme.typography.labelSmall, color = colorScheme.primary)
                    if (recap.topTracks.size > 5) {
                        Surface(
                            onClick = { showAllTracks = !showAllTracks },
                            shape = CircleShape,
                            color = colorScheme.primary.copy(alpha = 0.12f),
                        ) {
                            Text(
                                text = if (showAllTracks) strings.showLessLabel else "${strings.allCountPrefix} (${recap.topTracks.size})",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
                val visibleTracks = if (showAllTracks) recap.topTracks else recap.topTracks.take(5)
                visibleTracks.forEach { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = entry.track != null) { onPlayEntry(entry) }
                            .padding(vertical = 4.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "#${entry.rank}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (entry.rank == 1) colorScheme.primary else colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(26.dp),
                        )
                        VinylTrackCover(
                            coverUrl = entry.coverUrl,
                            size = 38.dp,
                            isPopular = entry.track?.isPopular == true,
                            isPersonalTop = entry.isPersonalTop,
                            playCount = entry.plays,
                            playStatsPeriod = recap.period,
                            showCornerRibbon = false,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = entry.artists,
                                fontSize = 11.5.sp,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = "${entry.plays}",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.primary,
                        )
                    }
                }
            }
        }
    }

    if (isLandscape) {
        Row(
            modifier = modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(0.9f).verticalScroll(rememberScrollState())) {
                heroTrackCard(Modifier.fillMaxWidth())
            }
            Box(modifier = Modifier.weight(1.15f).verticalScroll(rememberScrollState())) {
                trackListCard(Modifier.fillMaxWidth())
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            heroTrackCard(Modifier.fillMaxWidth())
            if (recap.topTracks.size > 1) {
                trackListCard(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun RecapPosterSlide(
    recap: ListeningRecap,
    deckColors: PlatterDeckColors,
    isLandscape: Boolean,
    isSharing: Boolean,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val topTrack = recap.topTracks.firstOrNull()
    val topArtist = recap.topArtists.firstOrNull()

    val posterCard: @Composable (Modifier) -> Unit = { m ->
        Surface(
            modifier = m.widthIn(max = 460.dp),
            shape = RoundedCornerShape(24.dp),
            color = colorScheme.surface,
            border = BorderStroke(1.5.dp, colorScheme.primary.copy(alpha = 0.55f)),
            shadowElevation = 6.dp,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                colorScheme.primary.copy(alpha = if (deckColors.isDark) 0.22f else 0.14f),
                                colorScheme.surface,
                                colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            ),
                        ),
                    )
                    .padding(18.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text("PLATTER · ${strings.statsPeriodFull(recap.period).uppercase()}", style = MaterialTheme.typography.labelSmall, color = colorScheme.primary)
                            Text(strings.localizedPeriodRange(recap.period, recap.periodRangeLabel), fontSize = 12.sp, color = colorScheme.onSurfaceVariant)
                        }
                        Canvas(modifier = Modifier.size(34.dp)) {
                            val c = Offset(size.width / 2f, size.height / 2f)
                            val r = size.minDimension / 2f
                            drawCircle(color = deckColors.vinylBody, radius = r, center = c)
                            drawCircle(color = deckColors.vinylGrooveLight, radius = r * 0.72f, center = c, style = Stroke(1.dp.toPx()))
                            drawCircle(color = colorScheme.primary, radius = r * 0.30f, center = c)
                            drawCircle(color = deckColors.spindleHole, radius = r * 0.08f, center = c)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, colorScheme.outline),
                            modifier = Modifier.size(68.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                val cover = topTrack?.coverUrl ?: topArtist?.coverUrl
                                if (cover != null) {
                                    AsyncImage(model = cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                } else {
                                    Icon(Icons.Rounded.Album, contentDescription = null, tint = colorScheme.onSurfaceVariant, modifier = Modifier.size(30.dp))
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${strings.formatPlaysCount(recap.totalPlays)} · ${strings.formatListeningTime(recap.estimatedMinutes)}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = colorScheme.primary,
                            )
                            if (topArtist != null) {
                                Text(
                                    text = "${strings.recapTopArtistLabel}: ${topArtist.name}",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (topTrack != null) {
                                Text(
                                    text = "${strings.recapTopTrackLabel}: ${topTrack.title}",
                                    fontSize = 12.5.sp,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    if (recap.topTracks.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(strings.recapKeyTracksCaps, style = MaterialTheme.typography.labelSmall, color = colorScheme.primary)
                            recap.topTracks.take(3).forEach { entry ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "${entry.rank}. ${entry.title} — ${entry.artists}",
                                        fontSize = 12.5.sp,
                                        color = colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                                    )
                                    Text(
                                        text = "${entry.plays}",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RecapMetricTile(strings.recapMetricsTracks, recap.uniqueTracks.toString(), Modifier.weight(1f))
                        RecapMetricTile(strings.recapMetricsArtists, recap.uniqueArtists.toString(), Modifier.weight(1f))
                        recap.timeOfDayVibe?.let {
                            RecapMetricTile(strings.recapMetricsVibe, strings.vibeTitle(it).substringBefore(' '), Modifier.weight(1f))
                        } ?: RecapMetricTile(strings.recapMetricsDays, recap.activeDays.coerceAtLeast(1).toString(), Modifier.weight(1f))
                    }
                }
            }
        }
    }

    if (isLandscape) {
        Row(
            modifier = modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.weight(1.2f).verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center,
            ) {
                posterCard(Modifier.fillMaxWidth())
            }
            Column(
                modifier = Modifier.weight(0.8f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(34.dp))
                Text(
                    text = strings.recapCardReady,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = strings.recapCardShareHint,
                    fontSize = 12.5.sp,
                    color = colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Button(
                    onClick = onShare,
                    enabled = !isSharing,
                    colors = ButtonDefaults.buttonColors(containerColor = colorScheme.primary, contentColor = colorScheme.onPrimary),
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isSharing) strings.recapCreatingPoster else strings.recapShareCardCta)
                }
            }
        }
        } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            posterCard(Modifier.fillMaxWidth())
        }
    }
}

internal fun recapEllipsize(text: String, maxChars: Int): String =
    if (text.length <= maxChars) text else text.take((maxChars - 1).coerceAtLeast(1)) + "…"
