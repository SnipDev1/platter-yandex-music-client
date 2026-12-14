package com.platter.music.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.platter.music.playback.IncomingReactionBurst
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.liquidGlass
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.flow.SharedFlow

internal data class ReactionParticle(
    val id: Long,
    val fromName: String,
    val avatarUrl: String?,
    val emoji: String,
    var startNanos: Long,
    val durationSec: Float,
    val xFrac: Float,
    val swayDp: Float,
    val swayFreq: Float,
    val startDelaySec: Float,
    val scaleBase: Float,
)

@Stable
class IncomingReactionState internal constructor() {
    internal val particles = mutableStateListOf<ReactionParticle>()
    internal val activeBanner = mutableStateListOf<IncomingReactionBurst>()
    internal val frameNanosState = mutableLongStateOf(0L)
}

@Composable
fun rememberIncomingReactionState(
    reactionBursts: SharedFlow<IncomingReactionBurst>,
    onBackgroundFrameTick: (() -> Unit)? = null,
): IncomingReactionState {
    val state = remember { IncomingReactionState() }
    val animationsActive = LocalPlatterAnimationsActive.current
    val latestOnBgTick by rememberUpdatedState(onBackgroundFrameTick)

    LaunchedEffect(reactionBursts) {
        reactionBursts.collect { burst ->
            val count = 8
            for (i in 0 until count) {
                val seed = ((burst.id + i * 31L) % 100L).toInt().let { if (it < 0) it + 100 else it }
                state.particles += ReactionParticle(
                    id = burst.id * 16L + i,
                    fromName = burst.fromName,
                    avatarUrl = burst.fromAvatarUrl,
                    emoji = burst.emoji,
                    startNanos = -1L,
                    durationSec = 2.9f + (seed % 5) * 0.25f,
                    xFrac = 0.10f + ((i + 0.5f) / count) * 0.80f + ((seed % 7) - 3) * 0.014f,
                    swayDp = 10f + (seed % 6) * 2.5f,
                    swayFreq = 1.6f + (seed % 4) * 0.35f,
                    startDelaySec = i * 0.12f,
                    scaleBase = 0.94f + (seed % 4) * 0.08f,
                )
            }
            state.activeBanner.clear()
            state.activeBanner += burst
            latestOnBgTick?.invoke()
        }
    }

    val hasAny = state.particles.isNotEmpty() || state.activeBanner.isNotEmpty()
    LaunchedEffect(hasAny, animationsActive) {
        if (!hasAny) {
            latestOnBgTick?.invoke()
            return@LaunchedEffect
        }
        if (!animationsActive) {
            state.particles.clear()
            state.activeBanner.clear()
            latestOnBgTick?.invoke()
            return@LaunchedEffect
        }
        try {
            while (state.particles.isNotEmpty() || state.activeBanner.isNotEmpty()) {
                withFrameNanos { nanos ->
                    state.frameNanosState.longValue = nanos
                    var i = state.particles.lastIndex
                    while (i >= 0) {
                        val p = state.particles[i]
                        if (p.startNanos < 0L) {
                            p.startNanos = nanos
                        }
                        val elapsed = (nanos - p.startNanos) / 1_000_000_000.0f - p.startDelaySec
                        if (elapsed >= p.durationSec) {
                            state.particles.removeAt(i)
                        }
                        i--
                    }
                    val nowMs = System.currentTimeMillis()
                    state.activeBanner.removeAll { nowMs - it.createdAtMs > 3_400L }
                    if (state.particles.isNotEmpty()) {
                        latestOnBgTick?.invoke()
                    }
                }
            }
        } finally {
            latestOnBgTick?.invoke()
        }
    }

    return state
}

/**
 * Ambient blurred layer of incoming reaction bubbles rendered inside [discBackdrop]
 * alongside [FireworkBurstOverlay] so the transparent vinyl disc refracts it directly.
 */
@Composable
fun IncomingReactionBackgroundOverlay(
    state: IncomingReactionState,
    modifier: Modifier = Modifier,
) {
    val animationsActive = LocalPlatterAnimationsActive.current
    if (!animationsActive || state.particles.isEmpty()) return

    ReactionParticlesField(
        state = state,
        bubbleSizeDp = 76,
        emojiFontSizeSp = 48,
        modifier = modifier.fillMaxSize(),
    )
}

/**
 * Foreground Liquid Glass notification pill (and crisp fallback particles when off-player).
 */
@Composable
fun IncomingReactionToastOverlay(
    state: IncomingReactionState,
    showFallbackParticles: Boolean,
    modifier: Modifier = Modifier,
) {
    val strings = LocalPlatterStrings.current
    val deckColors = LocalPlatterDeckColors.current
    val colorScheme = MaterialTheme.colorScheme
    val animationsActive = LocalPlatterAnimationsActive.current
    val banner = state.activeBanner.lastOrNull()
    if ((!showFallbackParticles || state.particles.isEmpty()) && banner == null) return

    Box(modifier = modifier.fillMaxSize()) {
        if (showFallbackParticles && animationsActive && state.particles.isNotEmpty()) {
            ReactionParticlesField(
                state = state,
                bubbleSizeDp = 64,
                emojiFontSizeSp = 38,
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (banner != null) {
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

@Composable
private fun ReactionParticlesField(
    state: IncomingReactionState,
    bubbleSizeDp: Int,
    emojiFontSizeSp: Int,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val halfBubblePx = with(density) { (bubbleSizeDp * 0.5f).dp.toPx() }

        state.particles.forEach { p ->
            key(p.id) {
                val swayMaxPx = with(density) { p.swayDp.dp.toPx() }

                Box(
                    modifier = Modifier
                        .size(bubbleSizeDp.dp)
                        .graphicsLayer {
                            // Sample frame clock inside graphicsLayer so particle motion never recomposes nodes.
                            val currentClockNanos = state.frameNanosState.longValue
                            val effectiveStart = if (p.startNanos >= 0L) p.startNanos else currentClockNanos
                            val elapsed = (currentClockNanos - effectiveStart) / 1_000_000_000.0f - p.startDelaySec
                            if (elapsed !in 0f..p.durationSec) {
                                alpha = 0f
                                return@graphicsLayer
                            }
                            val progress = (elapsed / p.durationSec).coerceIn(0f, 1f)
                            val fadeIn = (progress / 0.14f).coerceIn(0f, 1f)
                            val fadeOut = ((1f - progress) / 0.25f).coerceIn(0f, 1f)
                            val scale = p.scaleBase * (0.76f + 0.28f * fadeIn)
                            val swayPx = sin(elapsed * p.swayFreq * PI.toFloat()) * swayMaxPx
                            translationX = (widthPx * p.xFrac + swayPx - halfBubblePx).coerceIn(0f, widthPx)
                            translationY = heightPx * (0.90f - progress * 0.72f)
                            scaleX = scale
                            scaleY = scale
                            alpha = (fadeIn * fadeOut).coerceIn(0f, 1f)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = p.emoji,
                        fontSize = emojiFontSizeSp.sp,
                    )
                }
            }
        }
    }
}
