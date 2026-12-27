package com.platter.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.platter.music.data.api.RztClient
import com.platter.music.data.api.RztLookupState
import com.platter.music.data.api.RztMatchType
import com.platter.music.data.api.RztReleaseInfo
import com.platter.music.data.api.RztReview
import com.platter.music.domain.model.Track
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.platform.PlatformRztWebView
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings

@Composable
fun RztReleaseScreen(
    track: Track,
    lookupState: RztLookupState,
    onRetryLookup: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PlatformBackHandler(onBack = onDismiss)

    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current

    val activeUrl = when (lookupState) {
        is RztLookupState.Found -> lookupState.release.url
        is RztLookupState.CaptchaRequired -> lookupState.searchUrl
        is RztLookupState.NotFound -> lookupState.searchUrl
        is RztLookupState.Unavailable -> lookupState.searchUrl
        else -> RztClient.buildPreferredWebUrl(track)
    }

    var showWebMode by remember(track.id) {
        mutableStateOf(
            lookupState is RztLookupState.CaptchaRequired ||
                lookupState is RztLookupState.Unavailable,
        )
    }
    var webUrl by remember(track.id) { mutableStateOf(activeUrl) }
    LaunchedEffect(lookupState) {
        when (lookupState) {
            is RztLookupState.Found -> {
                webUrl = lookupState.release.url
                showWebMode = false
            }
            is RztLookupState.CaptchaRequired -> {
                webUrl = lookupState.searchUrl
                showWebMode = true
            }
            is RztLookupState.Unavailable -> {
                webUrl = lookupState.searchUrl
                showWebMode = true
            }
            is RztLookupState.NotFound -> {
                webUrl = lookupState.searchUrl
            }
            else -> Unit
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
                            colorScheme.primary.copy(alpha = if (deckColors.isDark) 0.16f else 0.10f),
                            colorScheme.background,
                            colorScheme.background,
                        ),
                    ),
                )
                .systemBarsPadding()
                .displayCutoutPadding(),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = strings.back,
                                tint = colorScheme.onBackground,
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.rztTitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.primary,
                            )
                            Text(
                                text = track.title,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (showWebMode) {
                            IconButton(
                                onClick = {
                                    webUrl = RztClient.buildSearchUrl(track.artists, track.title, track.albumTitle)
                                },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = strings.searchDesc,
                                    tint = colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        if (lookupState is RztLookupState.Found) {
                            Surface(
                                shape = CircleShape,
                                color = colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, colorScheme.outline),
                            ) {
                                Row(modifier = Modifier.padding(2.dp)) {
                                    listOf(false to strings.rztNativeTab, true to strings.rztWebTab).forEach { (isWeb, lbl) ->
                                        val selected = showWebMode == isWeb
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(if (selected) colorScheme.primary else Color.Transparent)
                                                .clickable { showWebMode = isWeb }
                                                .padding(horizontal = 10.dp, vertical = 5.dp),
                                        ) {
                                            Text(
                                                text = lbl,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (selected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { uiActions.openExternalUrl(if (showWebMode) webUrl else activeUrl) },
                            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.5f)),
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = strings.rztOpenOnSite,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.primary,
                            )
                        }
                    }
                }

                HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.4f))

                when {
                    showWebMode || lookupState is RztLookupState.CaptchaRequired -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (lookupState is RztLookupState.CaptchaRequired) {
                                Surface(
                                    color = colorScheme.primary.copy(alpha = 0.12f),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            text = strings.rztCaptchaHint,
                                            fontSize = 12.sp,
                                            color = colorScheme.onSurface,
                                            modifier = Modifier.weight(1f),
                                        )
                                        IconButton(onClick = onRetryLookup, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = strings.retryAction, tint = colorScheme.primary)
                                        }
                                    }
                                }
                            }
                            PlatformRztWebView(
                                url = webUrl,
                                onCookiesUpdated = { onRetryLookup() },
                                onPageUrlChanged = { newUrl -> webUrl = newUrl },
                                modifier = Modifier.fillMaxWidth().weight(1f),
                            )
                        }
                    }

                    lookupState is RztLookupState.Loading || lookupState is RztLookupState.Idle -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                CircularProgressIndicator(color = colorScheme.primary)
                                Text(strings.rztLoadingHint, fontSize = 13.5.sp, color = colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    lookupState is RztLookupState.Found -> {
                        RztNativeReleaseBody(
                            release = lookupState.release,
                            matchType = lookupState.matchType,
                            track = track,
                            onOpenSite = { uiActions.openExternalUrl(lookupState.release.url) },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    else -> {
                        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = colorScheme.surface,
                                border = BorderStroke(1.dp, colorScheme.outline),
                                modifier = Modifier.widthIn(max = 420.dp),
                            ) {
                                Column(
                                    modifier = Modifier.padding(22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = strings.rztNotFoundHint,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colorScheme.onSurface,
                                        textAlign = TextAlign.Center,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OutlinedButton(onClick = onRetryLookup, shape = CircleShape) {
                                            Text(strings.retryAction, color = colorScheme.onSurface)
                                        }
                                        Button(
                                            onClick = { showWebMode = true },
                                            shape = CircleShape,
                                            colors = ButtonDefaults.buttonColors(containerColor = colorScheme.primary, contentColor = colorScheme.onPrimary),
                                        ) {
                                            Text(strings.rztOpenOnSite)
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

@Composable
private fun RztNativeReleaseBody(
    release: RztReleaseInfo,
    matchType: RztMatchType,
    track: Track,
    onOpenSite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (matchType == RztMatchType.ALBUM) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.primary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.4f)),
                ) {
                    Text(
                        text = strings.rztAlbumMatchBadge,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }

            // Cover + Title + 90-point Score Hero
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = colorScheme.surface,
                border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(78.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Album, contentDescription = null, tint = colorScheme.onSurfaceVariant, modifier = Modifier.size(30.dp))
                            val cov = release.coverUrl ?: track.coverUrl(400)
                            if (!cov.isNullOrBlank()) {
                                AsyncImage(
                                    model = cov,
                                    contentDescription = release.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = release.title,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = release.artist.ifBlank { track.artists },
                                fontSize = 13.5.sp,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        release.totalScore?.let { score ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = colorScheme.primary.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.45f)),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = score.toString(),
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = colorScheme.primary,
                                    )
                                    Text(
                                        text = "/ 90",
                                        fontSize = 11.sp,
                                        color = colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    if (release.flomasterScore != null || release.communityScore != null) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            release.flomasterScore?.let { sc ->
                                RztScoreBadgeTile(strings.rztFlomasterScore, "$sc / 90", Modifier.weight(1f))
                            }
                            release.communityScore?.let { sc ->
                                RztScoreBadgeTile(strings.rztCommunityScore, "$sc / 90", Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // Criteria breakdown
            if (release.criteria.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colorScheme.surface,
                    border = BorderStroke(1.dp, colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(strings.rztCriteriaTitle, style = MaterialTheme.typography.labelSmall, color = colorScheme.primary)
                        release.criteria.forEach { crit ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(crit.name, fontSize = 13.sp, color = colorScheme.onSurface)
                                    Text("${crit.score} / ${crit.maxScore}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colorScheme.primary)
                                }
                                LinearProgressIndicator(
                                    progress = { (crit.score.toFloat() / crit.maxScore.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                                    color = colorScheme.primary,
                                    trackColor = colorScheme.surfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Reviews list
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colorScheme.surface,
                border = BorderStroke(1.dp, colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.rztReviewsTitle, style = MaterialTheme.typography.labelSmall, color = colorScheme.primary)
                    if (release.reviews.isEmpty()) {
                        Text(strings.rztNoReviews, fontSize = 13.sp, color = colorScheme.onSurfaceVariant)
                        OutlinedButton(onClick = onOpenSite, shape = CircleShape) {
                            Text(strings.rztOpenOnSite, color = colorScheme.primary)
                        }
                    } else {
                        release.reviews.forEachIndexed { idx, rev ->
                            if (idx > 0) HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.35f))
                            RztReviewCard(review = rev)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RztScoreBadgeTile(label: String, value: String, modifier: Modifier = Modifier) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, colorScheme.outline),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, fontSize = 11.sp, color = colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colorScheme.onSurface)
        }
    }
}

@Composable
private fun RztReviewCard(review: RztReview) {
    val colorScheme = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    val needsToggle = review.text.length > 220

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (needsToggle) Modifier.clickable { expanded = !expanded } else Modifier)
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                Text(review.author, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                review.date?.let { d ->
                    Text(d, fontSize = 11.sp, color = colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
            review.score?.let { sc ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Icon(Icons.Rounded.Star, contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(14.dp))
                    Text(sc.toString(), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colorScheme.primary)
                }
            }
        }
        Text(
            text = review.text,
            fontSize = 13.sp,
            color = colorScheme.onSurface.copy(alpha = 0.88f),
            maxLines = if (expanded || !needsToggle) Int.MAX_VALUE else 4,
            overflow = TextOverflow.Ellipsis,
        )
        AnimatedVisibility(
            visible = needsToggle,
            enter = PlatterMotion.ExpandEnter,
            exit = PlatterMotion.ExpandExit,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
