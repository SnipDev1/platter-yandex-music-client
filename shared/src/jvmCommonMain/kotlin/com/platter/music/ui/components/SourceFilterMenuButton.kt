package com.platter.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.platter.music.domain.model.SearchSourceFilter
import com.platter.music.platform.PlatformBackHandler
import com.platter.music.ui.theme.LiquidGlassBackdrop
import com.platter.music.ui.theme.LocalModerateGlass
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.liquidGlass
import com.platter.music.ui.theme.modalGlassContainerColor

private val SC_ACCENT = Color(0xFFFF5500)

private class SourceFilterMenuPositionProvider(
    private val gapPx: Int,
    private val edgeMarginPx: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val fitsBelow = anchorBounds.bottom + gapPx + popupContentSize.height + edgeMarginPx <= windowSize.height
        val rawY = if (fitsBelow) {
            anchorBounds.bottom + gapPx
        } else {
            anchorBounds.top - gapPx - popupContentSize.height
        }
        val rawX = if (layoutDirection == LayoutDirection.Rtl) {
            anchorBounds.right - popupContentSize.width
        } else {
            anchorBounds.left
        }
        val maxX = (windowSize.width - popupContentSize.width - edgeMarginPx).coerceAtLeast(edgeMarginPx)
        val maxY = (windowSize.height - popupContentSize.height - edgeMarginPx).coerceAtLeast(edgeMarginPx)
        return IntOffset(
            x = rawX.coerceIn(edgeMarginPx, maxX),
            y = rawY.coerceIn(edgeMarginPx, maxY),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SourceFilterMenuButton(
    selectedFilter: SearchSourceFilter,
    onSelectFilter: (SearchSourceFilter) -> Unit,
    explicitBackdrop: LiquidGlassBackdrop? = null,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val moderateGlass = LocalModerateGlass.current
    val strings = LocalPlatterStrings.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    var menuExpanded by remember { mutableStateOf(false) }

    val (activeLabel, activeIcon, activeTint) = when (selectedFilter) {
        SearchSourceFilter.ALL -> Triple(strings.sourceAll, Icons.Rounded.LibraryMusic, colorScheme.primary)
        SearchSourceFilter.YANDEX -> Triple(strings.sourceYandex, Icons.Rounded.Album, colorScheme.primary)
        SearchSourceFilter.SOUNDCLOUD -> Triple(strings.sourceSoundCloud, Icons.Rounded.GraphicEq, SC_ACCENT)
    }
    val chevronRotation by animateFloatAsState(
        targetValue = if (menuExpanded) 180f else 0f,
        animationSpec = tween(160),
        label = "sourceChevron",
    )

    PlatformBackHandler(enabled = menuExpanded) {
        menuExpanded = false
    }

    Box(modifier = modifier) {
        val pillTint = if (selectedFilter == SearchSourceFilter.ALL) Color.Transparent else activeTint
        val borderColor = if (selectedFilter == SearchSourceFilter.ALL) {
            Color.White.copy(alpha = if (deckColors.isDark) 0.18f else 0.55f)
        } else {
            activeTint.copy(alpha = 0.72f)
        }

        Row(
            modifier = Modifier
                .height(28.dp)
                .liquidGlass(
                    cornerRadius = 14.dp,
                    isDark = deckColors.isDark,
                    tint = pillTint,
                    strong = selectedFilter != SearchSourceFilter.ALL,
                    blurRadius = if (explicitBackdrop != null) 10.dp else 0.dp,
                    refractionThickness = 11.dp,
                    dispersion = 3.6f,
                    shapeOverride = CircleShape,
                    explicitBackdrop = explicitBackdrop,
                    backdropMinIntervalMs = 60L,
                )
                .border(0.85.dp, borderColor, CircleShape)
                .combinedClickable(
                    role = Role.DropdownList,
                    onClick = { menuExpanded = !menuExpanded },
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuExpanded = true
                    },
                )
                .padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = activeIcon,
                contentDescription = null,
                tint = if (selectedFilter == SearchSourceFilter.ALL) colorScheme.onSurfaceVariant else activeTint,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = activeLabel,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (selectedFilter == SearchSourceFilter.ALL) colorScheme.onSurface else activeTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = if (selectedFilter == SearchSourceFilter.ALL) colorScheme.onSurfaceVariant else activeTint,
                modifier = Modifier
                    .size(14.dp)
                    .graphicsLayer { rotationZ = chevronRotation },
            )
        }

        if (menuExpanded) {
            val positionProvider = remember(density) {
                with(density) {
                    SourceFilterMenuPositionProvider(
                        gapPx = 6.dp.roundToPx(),
                        edgeMarginPx = 8.dp.roundToPx(),
                    )
                }
            }
            Popup(
                popupPositionProvider = positionProvider,
                onDismissRequest = { menuExpanded = false },
                properties = PopupProperties(focusable = true),
            ) {
                val menuShape = RoundedCornerShape(16.dp)
                AnimatedVisibility(
                    visible = true,
                    enter = fadeIn(tween(140)) + scaleIn(
                        initialScale = 0.90f,
                        transformOrigin = TransformOrigin(0.25f, 0f),
                        animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMedium),
                    ),
                    exit = fadeOut(tween(110)) + scaleOut(
                        targetScale = 0.92f,
                        transformOrigin = TransformOrigin(0.25f, 0f),
                        animationSpec = tween(110),
                    ),
                ) {
                    Surface(
                        shape = menuShape,
                        color = modalGlassContainerColor(deckColors.isDark, moderateGlass),
                        border = BorderStroke(
                            width = 0.85.dp,
                            color = Color.White.copy(alpha = if (deckColors.isDark) 0.16f else 0.58f),
                        ),
                        shadowElevation = 14.dp,
                        modifier = Modifier
                            .widthIn(min = 146.dp, max = 180.dp)
                            .liquidGlass(
                                cornerRadius = 16.dp,
                                isDark = deckColors.isDark,
                                tint = activeTint.copy(alpha = 0.20f),
                                strong = true,
                                useContentBackdrop = false,
                                blurRadius = 0.dp,
                                refractionThickness = 14.dp,
                                dispersion = 4.0f,
                                glareFactor = 0.20f,
                                fresnelFactor = 0.08f,
                                shapeOverride = menuShape,
                            ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            val options = listOf(
                                Triple(SearchSourceFilter.ALL, strings.sourceAll, Icons.Rounded.LibraryMusic to colorScheme.primary),
                                Triple(SearchSourceFilter.YANDEX, strings.sourceYandex, Icons.Rounded.Album to colorScheme.primary),
                                Triple(SearchSourceFilter.SOUNDCLOUD, strings.sourceSoundCloud, Icons.Rounded.GraphicEq to SC_ACCENT),
                            )
                            options.forEach { (option, label, iconAndTint) ->
                                SourceFilterMenuItem(
                                    icon = iconAndTint.first,
                                    label = label,
                                    accentTint = iconAndTint.second,
                                    active = selectedFilter == option,
                                    isDark = deckColors.isDark,
                                    onClick = {
                                        menuExpanded = false
                                        onSelectFilter(option)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceFilterMenuItem(
    icon: ImageVector,
    label: String,
    accentTint: Color,
    active: Boolean,
    isDark: Boolean,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val itemShape = RoundedCornerShape(12.dp)
    val contentTint = if (active) accentTint else colorScheme.onSurface
    val rowBg = if (active) {
        accentTint.copy(alpha = if (isDark) 0.22f else 0.14f)
    } else {
        Color.Transparent
    }
    val rowBorder = if (active) {
        Modifier.border(0.85.dp, accentTint.copy(alpha = 0.48f), itemShape)
    } else {
        Modifier
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(itemShape)
            .background(rowBg)
            .then(rowBorder)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(
                    if (active) {
                        accentTint.copy(alpha = if (isDark) 0.26f else 0.18f)
                    } else {
                        Color.White.copy(alpha = if (isDark) 0.08f else 0.42f)
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentTint,
                modifier = Modifier.size(13.dp),
            )
        }
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = contentTint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (active) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = accentTint,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}
