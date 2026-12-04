package com.platter.music.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import com.platter.music.ui.components.FireStyle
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

@Composable
expect fun rememberPlatformLiquidGlassModifier(
    backdrop: LiquidGlassBackdrop?,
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
): Modifier?

@Composable
expect fun PlatformFireOverlay(
    modifier: Modifier,
    style: FireStyle,
    energyProvider: () -> Float,
    subtle: Boolean,
    featherBottom: Boolean,
    edgeToEdge: Boolean,
    circularOverflow: Boolean,
)

@Composable
expect fun PlatformVinylRimFireRing(
    platterCenter: Offset,
    platterRadius: Float,
    platterAngleProvider: () -> Float,
    style: FireStyle,
    energyProvider: () -> Float,
    modifier: Modifier,
)

@Composable
expect fun PlatformOAuthWebView(
    oauthUrl: String,
    onTokenCaptured: (String) -> Unit,
    onClose: () -> Unit,
)
