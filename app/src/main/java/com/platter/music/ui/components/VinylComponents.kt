package com.platter.music.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.platter.music.ui.theme.LocalPlatterDeckColors

/**
 * Crossed-out heart icon used for track dislike action, matching the Like heart icon proportions.
 */
@Composable
fun CrossedHeartIcon(
    isDisliked: Boolean,
    tint: Color,
    modifier: Modifier = Modifier.size(24.dp),
) {
    Box(
        modifier = modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isDisliked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = "Не нравится",
            tint = tint,
            modifier = Modifier.fillMaxSize(),
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val start = Offset(size.width * 0.16f, size.height * 0.16f)
            val end = Offset(size.width * 0.84f, size.height * 0.84f)
            drawLine(
                color = Color.Black,
                start = start,
                end = end,
                strokeWidth = 3.8.dp.toPx(),
                cap = StrokeCap.Round,
                blendMode = BlendMode.Clear,
            )
            drawLine(
                color = tint,
                start = start,
                end = end,
                strokeWidth = 2.1.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

/**
 * Lightweight vinyl sleeve cover with a glossy black grooved record sliding out to the right.
 * Uses a single downsampled AsyncImage + Canvas label for smooth 120fps scrolling in large lists.
 */
@Composable
fun VinylTrackCover(
    coverUrl: String?,
    size: Dp,
    isActive: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val totalWidth = size * 1.46f
    val discDiameter = size * 0.93f
    val discLeftOffset = size * 0.525f

    val imageModel = remember(coverUrl, context) {
        coverUrl?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(180)
                .crossfade(false)
                .build()
        }
    }

    Box(
        modifier = modifier
            .width(totalWidth)
            .size(width = totalWidth, height = size),
        contentAlignment = Alignment.CenterStart,
    ) {
        // Emerging vinyl record on the right (drawn cleanly in one Canvas pass)
        Canvas(
            modifier = Modifier
                .offset(x = discLeftOffset)
                .size(discDiameter),
        ) {
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            val r = this.size.minDimension / 2f

            drawCircle(
                color = deckColors.vinylBody,
                radius = r,
                center = c,
            )

            val grooveCount = 10
            for (i in 0..grooveCount) {
                val frac = 0.42f + (i.toFloat() / grooveCount) * 0.53f
                drawCircle(
                    color = if (i % 3 == 0) deckColors.vinylGrooveLight else deckColors.vinylGrooveDark,
                    radius = r * frac,
                    center = c,
                    style = Stroke(width = 0.65.dp.toPx()),
                )
            }

            drawCircle(
                brush = Brush.sweepGradient(
                    0.00f to Color.Transparent,
                    0.06f to Color.White.copy(alpha = 0.14f),
                    0.16f to Color.Transparent,
                    0.50f to Color.Transparent,
                    0.56f to Color.White.copy(alpha = 0.11f),
                    0.66f to Color.Transparent,
                    1.00f to Color.Transparent,
                    center = c,
                ),
                radius = r * 0.97f,
                center = c,
            )

            drawCircle(
                color = deckColors.vinylOuterRim,
                radius = r,
                center = c,
                style = Stroke(width = 0.8.dp.toPx()),
            )

            // Peeking center label
            drawCircle(
                color = if (isActive) colorScheme.primary else Color(0xFF9E7B5B),
                radius = r * 0.35f,
                center = c,
            )
        }

        // Square jacket on the left
        Surface(
            modifier = Modifier.size(size),
            shape = RoundedCornerShape(3.dp),
            color = colorScheme.surfaceVariant,
            shadowElevation = 5.dp,
            border = BorderStroke(
                width = if (isActive) 1.dp else 0.6.dp,
                color = if (isActive) colorScheme.primary else colorScheme.outline.copy(alpha = 0.6f),
            ),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (imageModel != null) {
                    AsyncImage(
                        model = imageModel,
                        contentDescription = "Обложка трека",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Album,
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(size * 0.45f),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(1.5.dp)
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = 0.10f)),
                )
            }
        }
    }
}
