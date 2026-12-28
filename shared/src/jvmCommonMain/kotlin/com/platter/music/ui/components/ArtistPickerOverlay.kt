package com.platter.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.platter.music.domain.model.ArtistRef
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.ui.theme.LocalModerateGlass
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.liquidGlass
import com.platter.music.ui.theme.modalGlassContainerColor
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class ArtistPickerMenuRequest(
    val artists: List<ArtistRef>,
    val anchorBounds: Rect,
    val popupAbove: Boolean = false,
    val onSelectArtist: (ArtistRef) -> Unit,
)

val LocalOpenArtistPickerMenu = staticCompositionLocalOf<((ArtistPickerMenuRequest) -> Unit)?> { null }

@Composable
fun ArtistPickerOverlayHost(
    request: ArtistPickerMenuRequest,
    resolveCachedAvatar: (Long) -> String?,
    fetchArtistAvatar: suspend (Long) -> String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var entered by remember(request) { mutableStateOf(false) }
    var isExiting by remember(request) { mutableStateOf(false) }
    var menuSize by remember { mutableStateOf(IntSize.Zero) }
    val avatarUrls = remember(request) { mutableStateMapOf<Long, String>() }

    val triggerDismiss: () -> Unit = {
        if (!isExiting) {
            isExiting = true
            entered = false
            scope.launch {
                delay(125L)
                onDismiss()
            }
        }
    }
    PlatformBackHandler(onBack = triggerDismiss)
    LaunchedEffect(request) {
        entered = true
        for (ref in request.artists) {
            if (ref.id <= 0L || avatarUrls.containsKey(ref.id)) continue
            resolveCachedAvatar(ref.id)?.let { avatarUrls[ref.id] = it }
        }
        request.artists.distinctBy { it.id }.filter { it.id > 0L && !avatarUrls.containsKey(it.id) }.forEach { ref ->
            launch {
                val url = runCatching { fetchArtistAvatar(ref.id) }.getOrNull()
                if (!url.isNullOrBlank()) {
                    avatarUrls[ref.id] = url
                }
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val windowW = constraints.maxWidth
        val windowH = constraints.maxHeight
        val layoutDir = LocalLayoutDirection.current
        val safeInsets = WindowInsets.safeDrawing
        val gapPx = with(density) { 10.dp.roundToPx() }
        val edgeMarginPx = with(density) { 12.dp.roundToPx() }
        val minX = safeInsets.getLeft(density, layoutDir) + edgeMarginPx
        val minY = safeInsets.getTop(density) + edgeMarginPx
        val endSafePx = safeInsets.getRight(density, layoutDir) + edgeMarginPx
        val bottomSafePx = safeInsets.getBottom(density) + edgeMarginPx
        val anchor = request.anchorBounds
        val measuredW = menuSize.width.takeIf { it > 0 } ?: with(density) { 260.dp.roundToPx() }
        val measuredH = menuSize.height.takeIf { it > 0 } ?: with(density) { 220.dp.roundToPx() }
        val maxX = (windowW - measuredW - endSafePx).coerceAtLeast(minX)
        val preferredX = if (anchor.center.x >= windowW / 2f) {
            anchor.right.roundToInt() - measuredW
        } else {
            anchor.left.roundToInt()
        }
        val x = preferredX.coerceIn(minX, maxX)
        val aboveY = anchor.top.roundToInt() - gapPx - measuredH
        val belowY = anchor.bottom.roundToInt() + gapPx
        val maxY = (windowH - measuredH - bottomSafePx).coerceAtLeast(minY)
        val resolvedAbove = if (request.popupAbove) {
            aboveY >= minY
        } else {
            belowY > maxY
        }
        val y = if (resolvedAbove) {
            aboveY.coerceIn(minY, maxY)
        } else {
            belowY.coerceIn(minY, maxY)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = triggerDismiss,
                ),
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(x, y) }
                .onSizeChanged { menuSize = it },
        ) {
            AnimatedVisibility(
                visible = entered,
                enter = fadeIn(tween(150)) + scaleIn(
                    initialScale = 0.88f,
                    transformOrigin = TransformOrigin(0.5f, if (resolvedAbove) 1f else 0f),
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium),
                ),
                exit = fadeOut(tween(120)) + scaleOut(
                    targetScale = 0.90f,
                    transformOrigin = TransformOrigin(0.5f, if (resolvedAbove) 1f else 0f),
                    animationSpec = tween(120),
                ),
            ) {
                ArtistPickerMenuCard(
                    artists = request.artists,
                    avatarUrls = avatarUrls,
                    useContentBackdrop = true,
                    onSelectArtist = { ref ->
                        triggerDismiss()
                        request.onSelectArtist(ref)
                    },
                )
            }
        }
    }
}

@Composable
internal fun ArtistPickerMenuCard(
    artists: List<ArtistRef>,
    avatarUrls: Map<Long, String>,
    useContentBackdrop: Boolean,
    onSelectArtist: (ArtistRef) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val moderateGlass = LocalModerateGlass.current
    val strings = LocalPlatterStrings.current
    val menuShape = RoundedCornerShape(22.dp)

    Surface(
        shape = menuShape,
        color = if (useContentBackdrop) {
            Color.Transparent
        } else {
            modalGlassContainerColor(deckColors.isDark, moderateGlass)
        },
        border = BorderStroke(
            width = 0.9.dp,
            color = Color.White.copy(alpha = if (deckColors.isDark) 0.16f else 0.58f),
        ),
        shadowElevation = if (useContentBackdrop) 0.dp else 18.dp,
        modifier = Modifier
            .widthIn(min = 228.dp, max = 300.dp)
            .liquidGlass(
                cornerRadius = 22.dp,
                isDark = deckColors.isDark,
                tint = colorScheme.primary.copy(alpha = 0.22f),
                strong = true,
                useContentBackdrop = useContentBackdrop,
                blurRadius = if (useContentBackdrop) 18.dp else 0.dp,
                refractionThickness = 18.dp,
                dispersion = 4.4f,
                glareFactor = 0.22f,
                fresnelFactor = 0.08f,
                shapeOverride = menuShape,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Groups,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = strings.artistsLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = artists.size.toString(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.primary,
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp)
                    .platterJellyOverscroll()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                artists.forEach { ref ->
                    val itemShape = RoundedCornerShape(15.dp)
                    val avatarUrl = avatarUrls[ref.id]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(itemShape)
                            .clickable { onSelectArtist(ref) }
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(colorScheme.primary.copy(alpha = if (deckColors.isDark) 0.22f else 0.16f))
                                .border(
                                    0.75.dp,
                                    Color.White.copy(alpha = if (deckColors.isDark) 0.18f else 0.45f),
                                    CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(17.dp),
                            )
                            if (!avatarUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = avatarUrl,
                                    contentDescription = ref.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                )
                            }
                        }
                        Text(
                            text = ref.name,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}
