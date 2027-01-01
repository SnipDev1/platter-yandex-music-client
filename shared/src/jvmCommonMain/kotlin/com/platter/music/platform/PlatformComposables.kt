package com.platter.music.platform

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.ColorScheme
import kotlinx.coroutines.flow.Flow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.PlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.platter.music.ui.components.DiscMedalStyle
import com.platter.music.ui.theme.LiquidGlassBackdrop

val LocalPlatformUiActions = staticCompositionLocalOf<PlatformUiActions> {
    error("LocalPlatformUiActions not provided")
}

val LocalPlatterAnimationsActive = compositionLocalOf { true }

@Composable
expect fun PlatformBackHandler(
    enabled: Boolean = true,
    onBack: () -> Unit,
)

@Composable
expect fun platformDynamicColorScheme(darkTheme: Boolean): ColorScheme?

expect fun supportsAmbientImageBlur(): Boolean

expect fun usesLiveAmbientCoverBlur(): Boolean

expect fun Modifier.platformAmbientBlur(radius: Dp): Modifier

expect fun ImageRequest.Builder.platformDisableRgb565(): ImageRequest.Builder

expect fun ImageRequest.Builder.platformAmbientCoverBlur(radiusPx: Int = 12): ImageRequest.Builder

/** Shared 160px blurred ambient backdrop request used identically by cover pre-warmers and Player background. */
fun buildAmbientCoverImageRequest(
    context: PlatformContext,
    url: String,
): ImageRequest = ImageRequest.Builder(context)
    .data(url)
    .size(160)
    .platformDisableRgb565()
    .platformAmbientCoverBlur(12)
    .crossfade(false)
    .build()

/**
 * Fast 3-pass separable clamped box blur for small ambient artwork bitmaps (approximates Gaussian
 * blur off the UI thread so full-screen RenderEffect blurs are unnecessary).
 */
internal fun boxBlurArgbPixels(
    pixels: IntArray,
    width: Int,
    height: Int,
    radius: Int,
) {
    if (width <= 1 || height <= 1 || radius <= 0 || pixels.size < width * height) return
    val tmp = IntArray(width * height)
    val r = radius.coerceAtMost(maxOf(width, height))
    val window = r * 2 + 1

    repeat(3) {
        for (y in 0 until height) {
            val rowOffset = y * width
            var aSum = 0
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (k in -r..r) {
                val px = pixels[rowOffset + k.coerceIn(0, width - 1)]
                aSum += (px ushr 24) and 0xFF
                rSum += (px ushr 16) and 0xFF
                gSum += (px ushr 8) and 0xFF
                bSum += px and 0xFF
            }
            for (x in 0 until width) {
                tmp[rowOffset + x] =
                    ((aSum / window) shl 24) or
                        ((rSum / window) shl 16) or
                        ((gSum / window) shl 8) or
                        (bSum / window)
                val addPx = pixels[rowOffset + (x + r + 1).coerceIn(0, width - 1)]
                val subPx = pixels[rowOffset + (x - r).coerceIn(0, width - 1)]
                aSum += ((addPx ushr 24) and 0xFF) - ((subPx ushr 24) and 0xFF)
                rSum += ((addPx ushr 16) and 0xFF) - ((subPx ushr 16) and 0xFF)
                gSum += ((addPx ushr 8) and 0xFF) - ((subPx ushr 8) and 0xFF)
                bSum += (addPx and 0xFF) - (subPx and 0xFF)
            }
        }
        for (x in 0 until width) {
            var aSum = 0
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (k in -r..r) {
                val px = tmp[k.coerceIn(0, height - 1) * width + x]
                aSum += (px ushr 24) and 0xFF
                rSum += (px ushr 16) and 0xFF
                gSum += (px ushr 8) and 0xFF
                bSum += px and 0xFF
            }
            for (y in 0 until height) {
                pixels[y * width + x] =
                    ((aSum / window) shl 24) or
                        ((rSum / window) shl 16) or
                        ((gSum / window) shl 8) or
                        (bSum / window)
                val addPx = tmp[(y + r + 1).coerceIn(0, height - 1) * width + x]
                val subPx = tmp[(y - r).coerceIn(0, height - 1) * width + x]
                aSum += ((addPx ushr 24) and 0xFF) - ((subPx ushr 24) and 0xFF)
                rSum += ((addPx ushr 16) and 0xFF) - ((subPx ushr 16) and 0xFF)
                gSum += ((addPx ushr 8) and 0xFF) - ((subPx ushr 8) and 0xFF)
                bSum += (addPx and 0xFF) - (subPx and 0xFF)
            }
        }
    }
}

@Composable
expect fun rememberPlatformLiquidGlassModifier(
    backdrop: LiquidGlassBackdrop?,
    fallbackBackdrop: LiquidGlassBackdrop? = null,
    cornerRadius: Dp,
    isDark: Boolean,
    effectiveTint: Color,
    blurRadius: Dp,
    refractionThickness: Dp,
    refractionFactor: Float,
    dispersion: Float,
    glareFactor: Float,
    fresnelFactor: Float,
    glareAngleRad: Float,
    darkEdgeFactor: Float,
    shape: Shape,
    translationOffsetProvider: (() -> Offset)? = null,
    backdropMinIntervalMs: Long = 0L,
    freezeBackdropProvider: (() -> Boolean)? = null,
    restingRootPositionProvider: (() -> Offset)? = null,
    liveGlassStyleProvider: (() -> Pair<Color, Float>)? = null,
): Modifier?

expect fun updatePlatformStaticAmbientBackdrop(
    backdrop: LiquidGlassBackdrop,
    sourceWidthPx: Float,
    sourceHeightPx: Float,
    backgroundColor: Color,
    topColor: Color,
    midColor: Color,
    intensity: Float,
    isDark: Boolean,
    baseIsDark: Boolean,
    coverImage: Any?,
    hasTrackBackdrop: Boolean,
    coverAlpha: Float = if (isDark) 0.44f else 0.30f,
    overlayCoverImage: Any? = null,
    overlayCoverAlpha: Float = 0f,
    topGradAlpha: Float = if (baseIsDark) 0.66f else 0.46f,
    midGradAlpha: Float = if (baseIsDark) 0.42f else 0.28f,
    lowGradAlpha: Float = if (baseIsDark) 0.16f else 0.10f,
)

@Composable
expect fun rememberPlatformTiltLightOffset(enabled: Boolean): State<Offset>

@Composable
expect fun PlatformVinylDiscSurface(
    platterCenter: Offset,
    platterRadius: Float,
    platterAngleProvider: () -> Float,
    medalStyle: DiscMedalStyle?,
    lightTiltProvider: () -> Offset,
    isDark: Boolean,
    envColor: Color = Color(0xFF8AB4F8),
    envSecondaryColor: Color = envColor,
    coverWhiteness: Float = 0f,
    translationXProvider: () -> Float = { 0f },
    freezeBackdropProvider: () -> Boolean = { false },
    fixedBackdropOriginInRoot: Offset? = null,
    shaderSlot: Int = 0,
    modifier: Modifier = Modifier,
)

@Composable
expect fun PlatformVinylSpindleOverlay(
    platterCenter: Offset,
    spindleOuterRadius: Float,
    lightTiltProvider: () -> Offset,
    modifier: Modifier = Modifier,
)

@Composable
expect fun PlatformEngravedRingText(
    unitText: String,
    inkColor: Color,
    reliefColor: Color,
    isDark: Boolean,
    isDiamond: Boolean,
    platterCenter: Offset,
    platterRadius: Float,
    platterAngleProvider: () -> Float,
    modifier: Modifier = Modifier,
)

expect fun loadPlatformMiniVinylBitmap(): ImageBitmap?

@Composable
expect fun PlatformLivingLightAuroraCanvas(
    frameTickProvider: () -> Int,
    timeSecProvider: () -> Float,
    bassProvider: () -> Float,
    midProvider: () -> Float,
    highProvider: () -> Float,
    bassPulseProvider: () -> Float,
    energyProvider: () -> Float,
    intensityProvider: () -> Float,
    originPxProvider: () -> Offset,
    primaryColorProvider: () -> Color,
    secondaryColorProvider: () -> Color,
    isDark: Boolean,
    coverWhiteness: Float,
    modifier: Modifier,
)

@Composable
expect fun PlatformOrbitalSatinRimCanvas(
    frameTickProvider: () -> Int,
    menuFlipProgressProvider: () -> Float,
    alphaProvider: () -> Float,
    thetaProvider: () -> Float,
    bassPulseProvider: () -> Float,
    midPulseProvider: () -> Float,
    highPulseProvider: () -> Float,
    energyProvider: () -> Float,
    colorsProvider: () -> Triple<Color, Color, Color>,
    discDiameterFraction: Float,
    modifier: Modifier,
)

@Composable
expect fun PlatformOAuthWebView(
    oauthUrl: String,
    onTokenCaptured: (String) -> Unit,
    onClose: () -> Unit,
)

expect fun readPlatformRztCookies(): String?

expect fun readPlatformRztUserAgent(): String?

@Composable
expect fun PlatformRztWebView(
    url: String,
    onCookiesUpdated: (String) -> Unit,
    onPageUrlChanged: (String) -> Unit = {},
    modifier: Modifier = Modifier,
)

@Composable
expect fun PlatformHolidayFrostVignette(
    isDark: Boolean,
    timeSecProvider: () -> Float,
    modifier: Modifier = Modifier,
)

@Composable
expect fun PlatformHolidayBlizzardShader(
    progressProvider: () -> Float,
    originNorm: Offset,
    isDark: Boolean,
    timeSecProvider: () -> Float,
    modifier: Modifier = Modifier,
)

@Composable
expect fun PlatformHolidayAuroraCanvas(
    primaryColor: Color,
    secondaryColor: Color,
    isDark: Boolean,
    timeSecProvider: () -> Float,
    modifier: Modifier = Modifier,
)

@Composable
expect fun PlatformCrystalVinylCanvas(
    accent: Color,
    secondary: Color,
    isDark: Boolean,
    timeSecProvider: () -> Float,
    modifier: Modifier = Modifier,
)

@Composable
expect fun Modifier.platformHolidayButtonFrost(
    shape: Shape,
    cornerRadius: Dp,
    elementIsDark: Boolean,
    isStrong: Boolean,
    referenceSizeProvider: (() -> Size)? = null,
): Modifier

@Composable
expect fun PlatformHolidayDiscFrostOverlay(
    platterCenter: Offset,
    platterRadius: Float,
    platterAngleProvider: () -> Float,
    lightTiltProvider: () -> Offset,
    isDark: Boolean,
    modifier: Modifier = Modifier,
)

@Composable
expect fun PlatformMoodBackdropCanvas(
    frameTickProvider: () -> Int,
    slotCountProvider: () -> Int,
    slotMoodsProvider: () -> IntArray,
    slotWeightsProvider: () -> FloatArray,
    slotHighPulsesProvider: () -> FloatArray,
    timeSecProvider: () -> Float,
    energyProvider: () -> Float,
    bassPulseProvider: () -> Float,
    alphaProvider: () -> Float,
    primaryColorProvider: () -> Color,
    secondaryColorProvider: () -> Color,
    modifier: Modifier = Modifier,
)

expect fun supportsRaindropFxShader(): Boolean

@Composable
expect fun PlatformRaindropFxCanvas(
    simulator: com.platter.music.ui.player.RaindropFxSimulator,
    frameTickProvider: () -> Int,
    alphaProvider: () -> Float,
    stormWeightProvider: () -> Float,
    flashProvider: () -> Float,
    primaryColorProvider: () -> Color,
    modifier: Modifier = Modifier,
)

expect fun tracksKeyboardShortcutFocus(): Boolean

enum class DesktopShortcutAction {
    OPEN_SEARCH,
    TAB_PLAYER,
    TAB_COLLECTION,
    OPEN_SETTINGS,
    TOGGLE_QUEUE,
    TOGGLE_LYRICS,
    TOGGLE_SHUFFLE,
    CYCLE_REPEAT,
}

val LocalDesktopShortcuts = staticCompositionLocalOf<Flow<DesktopShortcutAction>?> { null }
val LocalDesktopTitleBarInset = staticCompositionLocalOf { 0.dp }

@Composable
expect fun PlatformVerticalScrollbar(
    listState: LazyListState,
    modifier: Modifier = Modifier,
)

@Composable
expect fun PlatformVerticalScrollbar(
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
)

expect fun Modifier.desktopRightClick(onRightClick: () -> Unit): Modifier

@Composable
expect fun PlatformDisableSystemOverscroll(content: @Composable () -> Unit)

expect fun ImageBitmap.encodeToPngBytes(): ByteArray?

expect fun createArgbImageBitmap(width: Int, height: Int, pixels: IntArray): ImageBitmap
