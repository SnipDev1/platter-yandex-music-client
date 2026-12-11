package com.platter.music.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.platter.music.domain.model.formatYandexCoverUrl
import com.platter.music.playback.IncomingReactionBurst
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.liquidGlass
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.flow.SharedFlow

private data class ReactionParticle(
    val id: Long,
    val fromName: String,
    val avatarUrl: String?,
    val emoji: String,
    val startNanos: Long,
    val durationSec: Float,
    val xFrac: Float,
    val swayDp: Float,
    val swayFreq: Float,
    val startDelaySec: Float,
    val scaleBase: Float,
)

@Composable
fun IncomingReactionOverlay(
    reactionBursts: SharedFlow<IncomingReactionBurst>,
    modifier: Modifier = Modifier,
) {
    val strings = LocalPlatterStrings.current
    val deckColors = LocalPlatterDeckColors.current
    val colorScheme = MaterialTheme.colorScheme
    val animationsActive = LocalPlatterAnimationsActive.current
    val particles = remember { mutableStateListOf<ReactionParticle>() }
    val activeBanner = remember { mutableStateListOf<IncomingReactionBurst>() }
    val frameTimeSec = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(reactionBursts) {
        reactionBursts.collect { burst ->
            val nowNanos = System.nanoTime()
            val count = 7
            for (i in 0 until count) {
                val seed = ((burst.id + i * 31L) % 100L).toInt().let { if (it < 0) it + 100 else it }
                particles += ReactionParticle(
                    id = burst.id * 16L + i,
                    fromName = burst.fromName,
                    avatarUrl = burst.fromAvatarUrl,
                    emoji = burst.emoji,
                    startNanos = nowNanos,
                    durationSec = 2.8f + (seed % 5) * 0.25f,
                    xFrac = 0.12f + ((i + 0.5f) / count) * 0.76f + ((seed % 7) - 3) * 0.014f,
                    swayDp = 8f + (seed % 6) * 2.5f,
                    swayFreq = 1.6f + (seed % 4) * 0.35f,
                    startDelaySec = i * 0.13f,
                    scaleBase = 0.88f + (seed % 4) * 0.07f,
                )
            }
            activeBanner.clear()
            activeBanner += burst
        }
    }

    val hasAny = particles.isNotEmpty() || activeBanner.isNotEmpty()
    LaunchedEffect(hasAny, animationsActive) {
        if (!hasAny || !animationsActive) return@LaunchedEffect
        val epochNanos = System.nanoTime()
        while (particles.isNotEmpty() || activeBanner.isNotEmpty()) {
            withFrameNanos { nanos ->
                frameTimeSec.floatValue = (nanos - epochNanos) / 1_000_000_000.0f
                particles.removeAll { p ->
                    val elapsed = (nanos - p.startNanos) / 1_000_000_000.0f - p.startDelaySec
                    elapsed >= p.durationSec
                }
                val nowMs = System.currentTimeMillis()
                activeBanner.removeAll { nowMs - it.createdAtMs > 3_400L }
            }
        }
    }

    if (!hasAny) return

    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val currentClockNanos = System.nanoTime()

        particles.forEach { p ->
            val elapsed = (currentClockNanos - p.startNanos) / 1_000_000_000.0f - p.startDelaySec
            if (elapsed in 0f..p.durationSec) {
                val progress = (elapsed / p.durationSec).coerceIn(0f, 1f)
                val fadeIn = (progress / 0.14f).coerceIn(0f, 1f)
                val fadeOut = ((1f - progress) / 0.25f).coerceIn(0f, 1f)
                val alpha = (fadeIn * fadeOut).coerceIn(0f, 1f)
                val swayPx = sin(elapsed * p.swayFreq * PI.toFloat()) * with(density) { p.swayDp.dp.toPx() }
                val xPx = (widthPx * p.xFrac + swayPx - with(density) { 26.dp.toPx() }).coerceIn(0f, widthPx)
                val yPx = heightPx * (0.90f - progress * 0.72f)
                val scale = p.scaleBase * (0.76f + 0.28f * fadeIn)
                val formattedAvatar = p.avatarUrl?.let { raw ->
                    if (raw.startsWith("http", ignoreCase = true)) raw else formatYandexCoverUrl(raw, 200)
                }

                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .graphicsLayer {
                            translationX = xPx
                            translationY = yPx
                            scaleX = scale
                            scaleY = scale
                            this.alpha = alpha
                        },
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .align(Alignment.Center)
                            .clip(CircleShape)
                            .background(colorScheme.primary.copy(alpha = 0.25f))
                            .border(
                                1.5.dp,
                                Color.White.copy(alpha = if (deckColors.isDark) 0.55f else 0.85f),
                                CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (formattedAvatar != null) {
                            AsyncImage(
                                model = formattedAvatar,
                                contentDescription = p.fromName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                text = p.fromName.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (deckColors.isDark) Color(0xFF1A1E2B) else Color.White,
                        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = (-1).dp, y = (-1).dp)
                            .size(22.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(text = p.emoji, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Keep reading frameTimeSec so particle loop redraws each frame
        val banner = activeBanner.lastOrNull()
        val _tick = frameTimeSec.floatValue
        if (banner != null && _tick >= 0f) {
            Surface(
                shape = CircleShape,
                color = Color.Transparent,
                shadowElevation = 0.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 64.dp, start = 20.dp, end = 20.dp)
                    .liquidGlass(
                        cornerRadius = 24.dp,
                        isDark = deckColors.isDark,
                        tint = colorScheme.primary,
                        strong = true,
                        useContentBackdrop = false,
                    ),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FriendInitialsAvatar(
                        displayName = banner.fromName,
                        avatarUrl = banner.fromAvatarUrl,
                        isOnline = true,
                        sizeDp = 28,
                    )
                    Text(
                        text = strings.reactionReceivedToast(banner.fromName, banner.emoji, banner.trackTitle),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
