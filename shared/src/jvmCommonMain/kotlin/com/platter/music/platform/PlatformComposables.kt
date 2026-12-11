package com.platter.music.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import coil3.request.ImageRequest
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

expect fun Modifier.platformAmbientBlur(radius: Dp): Modifier

expect fun ImageRequest.Builder.platformDisableRgb565(): ImageRequest.Builder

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
): Modifier?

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
    modifier: Modifier = Modifier,
)

@Composable
expect fun PlatformVinylSpindleOverlay(
    platterCenter: Offset,
    spindleOuterRadius: Float,
    lightTiltProvider: () -> Offset,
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
    primaryColor: Color,
    secondaryColor: Color,
    highlightColor: Color,
    isDark: Boolean,
    coverWhiteness: Float,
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

expect fun tracksKeyboardShortcutFocus(): Boolean
