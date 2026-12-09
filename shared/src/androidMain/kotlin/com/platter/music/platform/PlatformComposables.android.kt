package com.platter.music.platform

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil3.request.ImageRequest
import coil3.request.allowRgb565
import com.platter.music.ui.auth.extractTokenFromOAuthRedirect
import com.platter.music.ui.components.BEAT_RIPPLES_AGSL_SHADER
import com.platter.music.ui.components.DISC_RIM_FIRE_AGSL_SHADER
import com.platter.music.ui.components.FIRE_AGSL_SHADER
import com.platter.music.ui.components.FallbackBeatWaterRipplesCanvas
import com.platter.music.ui.components.FallbackCanvasFireOverlay
import com.platter.music.ui.components.FallbackVinylRimFireRing
import com.platter.music.ui.components.FireStyle
import com.platter.music.ui.components.LocalSharedFireClock
import com.platter.music.ui.components.MAX_WATER_RIPPLES
import com.platter.music.ui.components.computeWaterRippleParams
import com.platter.music.ui.components.smoothExp
import com.platter.music.ui.theme.LIQUID_GLASS_AGSL_SHADER
import com.platter.music.ui.theme.LiquidGlassBackdrop
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.resolveLiquidGlassCornerRadii
import com.platter.music.platform.LocalPlatterAnimationsActive
import kotlin.math.PI

@Composable
actual fun PlatformBackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
) {
    BackHandler(enabled = enabled, onBack = onBack)
}

@Composable
actual fun platformDynamicColorScheme(darkTheme: Boolean): ColorScheme? {
    val context = LocalContext.current
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        null
    }
}

@ChecksSdkIntAtLeast(api = Build.VERSION_CODES.S)
actual fun supportsAmbientImageBlur(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

actual fun Modifier.platformAmbientBlur(radius: Dp): Modifier = this.blur(radius)

actual fun ImageRequest.Builder.platformDisableRgb565(): ImageRequest.Builder = this.allowRgb565(false)

private class CachedAndroidGlassEffect(
    var w: Int = -1,
    var h: Int = -1,
    var lastBackdropVersion: Int = -1,
    var lastDx: Float = Float.NaN,
    var lastDy: Float = Float.NaN,
    var lastRecordedW: Int = -1,
    var lastRecordedH: Int = -1,
    val cornerRadii: FloatArray = FloatArray(4) { -1f },
    val liveCornerRadii: FloatArray = FloatArray(4),
    var densityValue: Float = -1f,
    var tintArgb: Int = 0,
    var thicknessPx: Float = -1f,
    var blurPx: Float = -1f,
    var isDark: Boolean = true,
    var refractionFactor: Float = -1f,
    var dispersion: Float = -1f,
    var glareFactor: Float = -1f,
    var fresnelFactor: Float = -1f,
    var glareAngleRad: Float = 0f,
    var darkEdgeFactor: Float = -1f,
    var cachedBlurPx: Float = -1f,
    var cachedBlurEffect: RenderEffect? = null,
    var effect: androidx.compose.ui.graphics.RenderEffect? = null,
)

@Composable
actual fun rememberPlatformLiquidGlassModifier(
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
    translationOffsetProvider: (() -> Offset)?,
): Modifier? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || backdrop == null) {
        return null
    }
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val panelLayer = rememberGraphicsLayer()
    val runtimeShader = remember { RuntimeShader(LIQUID_GLASS_AGSL_SHADER) }
    val cachedEffect = remember { CachedAndroidGlassEffect() }
    var panelBasePos by remember { mutableStateOf(Offset.Zero) }
    val latestTranslationOffsetProvider by rememberUpdatedState(translationOffsetProvider)

    val cornerPx = with(density) { cornerRadius.toPx() }
    val blurPx = with(density) { blurRadius.toPx() }
    val thicknessPx = with(density) { refractionThickness.toPx() }
    val densityValue = density.density
    val tintArgb = effectiveTint.toArgb()

    DisposableEffect(panelLayer) {
        onDispose {
            panelLayer.renderEffect = null
            cachedEffect.effect = null
            cachedEffect.cachedBlurEffect = null
        }
    }

    return Modifier
        .onGloballyPositioned { coords ->
            val currentOffset = latestTranslationOffsetProvider?.invoke() ?: Offset.Zero
            val basePos = coords.positionInRoot() - currentOffset
            if (kotlin.math.abs(basePos.x - panelBasePos.x) > 0.5f || kotlin.math.abs(basePos.y - panelBasePos.y) > 0.5f) {
                panelBasePos = basePos
            }
        }
        .clip(shape)
        .drawWithContent {
            @Suppress("UNUSED_VARIABLE")
            val backdropVersion = backdrop.frameVersion
            val w = size.width.toInt()
            val h = size.height.toInt()
            val sourceReady = backdrop.isReady &&
                backdrop.layer.size.width > 0 &&
                backdrop.layer.size.height > 0 &&
                w > 1 && h > 1

            if (sourceReady) {
                val livePos = panelBasePos + (latestTranslationOffsetProvider?.invoke() ?: Offset.Zero)
                val dx = livePos.x - backdrop.rootPosition.x
                val dy = livePos.y - backdrop.rootPosition.y

                if (
                    cachedEffect.lastBackdropVersion != backdropVersion ||
                    cachedEffect.lastRecordedW != w ||
                    cachedEffect.lastRecordedH != h ||
                    kotlin.math.abs(dx - cachedEffect.lastDx) > 0.25f ||
                    kotlin.math.abs(dy - cachedEffect.lastDy) > 0.25f
                ) {
                    panelLayer.record(size = IntSize(w, h)) {
                        translate(left = -dx, top = -dy) {
                            drawLayer(backdrop.layer)
                        }
                    }
                    cachedEffect.lastBackdropVersion = backdropVersion
                    cachedEffect.lastRecordedW = w
                    cachedEffect.lastRecordedH = h
                    cachedEffect.lastDx = dx
                    cachedEffect.lastDy = dy
                }

                resolveLiquidGlassCornerRadii(
                    shape = shape,
                    fallbackPx = cornerPx,
                    size = size,
                    density = density,
                    layoutDirection = layoutDirection,
                    out = cachedEffect.liveCornerRadii,
                )
                val radiiChanged = cachedEffect.cornerRadii[0] != cachedEffect.liveCornerRadii[0] ||
                    cachedEffect.cornerRadii[1] != cachedEffect.liveCornerRadii[1] ||
                    cachedEffect.cornerRadii[2] != cachedEffect.liveCornerRadii[2] ||
                    cachedEffect.cornerRadii[3] != cachedEffect.liveCornerRadii[3]

                val paramsChanged = cachedEffect.effect == null ||
                    cachedEffect.w != w ||
                    cachedEffect.h != h ||
                    radiiChanged ||
                    cachedEffect.densityValue != densityValue ||
                    cachedEffect.tintArgb != tintArgb ||
                    cachedEffect.thicknessPx != thicknessPx ||
                    cachedEffect.blurPx != blurPx ||
                    cachedEffect.isDark != isDark ||
                    cachedEffect.refractionFactor != refractionFactor ||
                    cachedEffect.dispersion != dispersion ||
                    cachedEffect.glareFactor != glareFactor ||
                    cachedEffect.fresnelFactor != fresnelFactor ||
                    cachedEffect.glareAngleRad != glareAngleRad ||
                    cachedEffect.darkEdgeFactor != darkEdgeFactor
                if (paramsChanged) {
                    val radii = cachedEffect.liveCornerRadii
                    runtimeShader.setFloatUniform("u_resolution", size.width, size.height)
                    runtimeShader.setFloatUniform("u_cornerRadii", radii[0], radii[1], radii[2], radii[3])
                    runtimeShader.setFloatUniform("u_density", densityValue)
                    runtimeShader.setFloatUniform(
                        "u_tint",
                        effectiveTint.red,
                        effectiveTint.green,
                        effectiveTint.blue,
                        effectiveTint.alpha,
                    )
                    runtimeShader.setFloatUniform("u_refThickness", thicknessPx)
                    runtimeShader.setFloatUniform("u_refFactor", refractionFactor)
                    runtimeShader.setFloatUniform("u_refDispersion", dispersion)
                    runtimeShader.setFloatUniform("u_fresnelFactor", fresnelFactor)
                    runtimeShader.setFloatUniform("u_glareFactor", glareFactor)
                    runtimeShader.setFloatUniform("u_glareAngle", glareAngleRad)
                    runtimeShader.setFloatUniform("u_darkEdgeFactor", darkEdgeFactor)
                    runtimeShader.setFloatUniform("u_isDark", if (isDark) 1f else 0f)

                    val shaderEffect = RenderEffect.createRuntimeShaderEffect(runtimeShader, "u_bg")
                    val composedEffect = if (blurPx > 0.5f) {
                        val blurEffect = if (cachedEffect.cachedBlurEffect != null && cachedEffect.cachedBlurPx == blurPx) {
                            cachedEffect.cachedBlurEffect!!
                        } else {
                            RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP).also {
                                cachedEffect.cachedBlurEffect = it
                                cachedEffect.cachedBlurPx = blurPx
                            }
                        }
                        RenderEffect.createChainEffect(shaderEffect, blurEffect)
                    } else {
                        cachedEffect.cachedBlurEffect = null
                        cachedEffect.cachedBlurPx = -1f
                        shaderEffect
                    }
                    val nextComposeEffect = composedEffect.asComposeRenderEffect()
                    cachedEffect.w = w
                    cachedEffect.h = h
                    cachedEffect.cornerRadii[0] = radii[0]
                    cachedEffect.cornerRadii[1] = radii[1]
                    cachedEffect.cornerRadii[2] = radii[2]
                    cachedEffect.cornerRadii[3] = radii[3]
                    cachedEffect.densityValue = densityValue
                    cachedEffect.tintArgb = tintArgb
                    cachedEffect.thicknessPx = thicknessPx
                    cachedEffect.blurPx = blurPx
                    cachedEffect.isDark = isDark
                    cachedEffect.refractionFactor = refractionFactor
                    cachedEffect.dispersion = dispersion
                    cachedEffect.glareFactor = glareFactor
                    cachedEffect.fresnelFactor = fresnelFactor
                    cachedEffect.glareAngleRad = glareAngleRad
                    cachedEffect.darkEdgeFactor = darkEdgeFactor
                    cachedEffect.effect = nextComposeEffect
                    panelLayer.renderEffect = nextComposeEffect
                }
                if (panelLayer.renderEffect !== cachedEffect.effect) {
                    panelLayer.renderEffect = cachedEffect.effect
                }
                drawLayer(panelLayer)
            } else {
                drawRect(color = effectiveTint)
            }

            drawContent()
        }
}

private class AndroidFireShaderState {
    var timeSec = 0f
    var smoothedEnergy = 0f
    var lastResW = -1f
    var lastResH = -1f
    var lastPalette = -1f
    var lastIntensity = -1f
    var lastFeatherBottom = -1f
    var lastEdgeFeather = -1f
}

@Composable
actual fun PlatformFireOverlay(
    modifier: Modifier,
    style: FireStyle,
    energyProvider: () -> Float,
    subtle: Boolean,
    featherBottom: Boolean,
    edgeToEdge: Boolean,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        AgslFireOverlay(
            modifier = modifier,
            style = style,
            energyProvider = energyProvider,
            subtle = subtle,
            featherBottom = featherBottom,
            edgeToEdge = edgeToEdge,
        )
    } else {
        FallbackCanvasFireOverlay(
            modifier = modifier,
            style = style,
            energyProvider = energyProvider,
            subtle = subtle,
            featherBottom = featherBottom,
            edgeToEdge = edgeToEdge,
        )
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslFireOverlay(
    modifier: Modifier,
    style: FireStyle,
    energyProvider: () -> Float,
    subtle: Boolean,
    featherBottom: Boolean,
    edgeToEdge: Boolean,
) {
    val animationsActive = LocalPlatterAnimationsActive.current
    val sharedClock = LocalSharedFireClock.current
    val shader = remember { RuntimeShader(FIRE_AGSL_SHADER) }
    val nativePaint = remember { Paint() }
    val anim = remember { AndroidFireShaderState() }
    var localFrameTick by remember { mutableIntStateOf(0) }
    val latestEnergyProvider by rememberUpdatedState(energyProvider)

    if (sharedClock != null) {
        DisposableEffect(sharedClock, animationsActive) {
            if (animationsActive) {
                sharedClock.acquire()
                onDispose { sharedClock.release() }
            } else {
                onDispose { }
            }
        }
    } else {
        LaunchedEffect(animationsActive) {
            if (!animationsActive) return@LaunchedEffect
            var lastNanos = 0L
            while (true) {
                withFrameNanos { nanos ->
                    val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) / 1_000_000_000.0f).coerceIn(0.001f, 0.05f)
                    lastNanos = nanos
                    anim.timeSec = (anim.timeSec + dt) % 3600f
                    val raw = latestEnergyProvider().coerceIn(0f, 1f)
                    anim.smoothedEnergy = smoothExp(anim.smoothedEnergy, raw, ratePerSec = 9.0f, dtSec = dt)
                    localFrameTick++
                }
            }
        }
    }

    val paletteVal = when (style) {
        FireStyle.POPULAR_RED -> 0f
        FireStyle.PERSONAL_BLUE -> 1f
        FireStyle.BOTH_MIXED -> 2f
    }
    val intensityVal = if (subtle) 0.48f else 1.0f
    val featherBottomVal = if (featherBottom) 1f else 0f
    val edgeFeatherVal = if (edgeToEdge) 0.06f else 0.18f
    Canvas(modifier = modifier) {
        val timeSec: Float
        val smoothedEnergy: Float
        if (sharedClock != null) {
            if (animationsActive) {
                @Suppress("UNUSED_VARIABLE")
                val tick = sharedClock.frameTick
            }
            timeSec = sharedClock.timeSec
            smoothedEnergy = sharedClock.smoothedEnergy
        } else {
            @Suppress("UNUSED_VARIABLE")
            val tick = localFrameTick
            timeSec = anim.timeSec
            smoothedEnergy = anim.smoothedEnergy
        }
        if (size.width <= 1f || size.height <= 1f) return@Canvas
        if (anim.lastResW != size.width || anim.lastResH != size.height) {
            shader.setFloatUniform("iResolution", size.width, size.height)
            anim.lastResW = size.width
            anim.lastResH = size.height
        }
        if (anim.lastPalette != paletteVal) {
            shader.setFloatUniform("iPalette", paletteVal)
            anim.lastPalette = paletteVal
        }
        if (anim.lastIntensity != intensityVal) {
            shader.setFloatUniform("iIntensity", intensityVal)
            anim.lastIntensity = intensityVal
        }
        if (anim.lastFeatherBottom != featherBottomVal) {
            shader.setFloatUniform("iFeatherBottom", featherBottomVal)
            anim.lastFeatherBottom = featherBottomVal
        }
        if (anim.lastEdgeFeather != edgeFeatherVal) {
            shader.setFloatUniform("iEdgeFeather", edgeFeatherVal)
            anim.lastEdgeFeather = edgeFeatherVal
        }
        shader.setFloatUniform("iTime", timeSec)
        shader.setFloatUniform("iEnergy", smoothedEnergy)
        nativePaint.shader = null
        nativePaint.shader = shader
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, nativePaint)
        }
    }
}

@Composable
actual fun PlatformVinylRimFireRing(
    platterCenter: Offset,
    platterRadius: Float,
    platterAngleProvider: () -> Float,
    style: FireStyle,
    energyProvider: () -> Float,
    modifier: Modifier,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        AgslVinylRimFireRing(
            platterCenter = platterCenter,
            platterRadius = platterRadius,
            platterAngleProvider = platterAngleProvider,
            style = style,
            energyProvider = energyProvider,
            modifier = modifier,
        )
    } else {
        FallbackVinylRimFireRing(
            platterCenter = platterCenter,
            platterRadius = platterRadius,
            platterAngleProvider = platterAngleProvider,
            style = style,
            energyProvider = energyProvider,
            modifier = modifier,
        )
    }
}

private class AndroidRimFireAnimState {
    var timeSec = 0f
    var smoothedEnergy = 0f
    var smoothedSpinVel = 0f
    var spinDriftRad = 0f
    var lastResW = -1f
    var lastResH = -1f
    var lastCenterX = Float.NaN
    var lastCenterY = Float.NaN
    var lastRadius = -1f
    var lastPalette = -1f
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslVinylRimFireRing(
    platterCenter: Offset,
    platterRadius: Float,
    platterAngleProvider: () -> Float,
    style: FireStyle,
    energyProvider: () -> Float,
    modifier: Modifier,
) {
    val animationsActive = LocalPlatterAnimationsActive.current
    val anim = remember { AndroidRimFireAnimState() }
    var frameTick by remember { mutableIntStateOf(0) }
    val latestAngleProvider by rememberUpdatedState(platterAngleProvider)
    val latestEnergyProvider by rememberUpdatedState(energyProvider)

    LaunchedEffect(animationsActive) {
        if (!animationsActive) return@LaunchedEffect
        var lastNanos = 0L
        var lastAngle = latestAngleProvider()
        val twoPi = (2.0 * PI).toFloat()
        while (true) {
            withFrameNanos { nanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) / 1_000_000_000.0f).coerceIn(0.001f, 0.05f)
                lastNanos = nanos
                anim.timeSec = (anim.timeSec + dt) % 3600f

                val curAngle = latestAngleProvider()
                val deltaDeg = ((curAngle - lastAngle + 540f) % 360f) - 180f
                lastAngle = curAngle
                val deltaRad = Math.toRadians(deltaDeg.toDouble()).toFloat()
                anim.spinDriftRad = ((anim.spinDriftRad + deltaRad * 0.16f) % twoPi + twoPi) % twoPi
                val instRadSec = deltaRad / dt
                anim.smoothedSpinVel = smoothExp(anim.smoothedSpinVel, instRadSec.coerceIn(-10f, 10f), ratePerSec = 14f, dtSec = dt)
                anim.smoothedEnergy = smoothExp(anim.smoothedEnergy, latestEnergyProvider().coerceIn(0f, 1f), ratePerSec = 9.0f, dtSec = dt)
                frameTick++
            }
        }
    }

    val paletteVal = when (style) {
        FireStyle.POPULAR_RED -> 0f
        FireStyle.PERSONAL_BLUE -> 1f
        FireStyle.BOTH_MIXED -> 2f
    }

    val shader = remember { RuntimeShader(DISC_RIM_FIRE_AGSL_SHADER) }
    val nativePaint = remember { Paint().apply { this.style = Paint.Style.STROKE } }
    Canvas(modifier = modifier) {
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTick
        if (size.width <= 1f || size.height <= 1f || platterRadius <= 1f) return@Canvas
        val bleed = platterRadius * 0.16f
        val totalW = size.width + bleed * 2f
        val totalH = size.height + bleed * 2f
        val cx = platterCenter.x + bleed
        val cy = platterCenter.y + bleed
        if (anim.lastResW != totalW || anim.lastResH != totalH) {
            shader.setFloatUniform("iResolution", totalW, totalH)
            anim.lastResW = totalW
            anim.lastResH = totalH
        }
        if (anim.lastCenterX != cx || anim.lastCenterY != cy) {
            shader.setFloatUniform("iCenter", cx, cy)
            anim.lastCenterX = cx
            anim.lastCenterY = cy
        }
        if (anim.lastRadius != platterRadius) {
            shader.setFloatUniform("iRadius", platterRadius)
            anim.lastRadius = platterRadius
        }
        if (anim.lastPalette != paletteVal) {
            shader.setFloatUniform("iPalette", paletteVal)
            anim.lastPalette = paletteVal
        }
        shader.setFloatUniform("iTime", anim.timeSec)
        shader.setFloatUniform("iSpinRad", anim.spinDriftRad)
        shader.setFloatUniform("iSpinVel", anim.smoothedSpinVel)
        shader.setFloatUniform("iEnergy", anim.smoothedEnergy)
        nativePaint.shader = shader
        nativePaint.strokeWidth = platterRadius * 0.20f
        translate(left = -bleed, top = -bleed) {
            drawIntoCanvas { canvas ->
                // Draw as an annular ring over the rim band so GPU skips disc interior & square corners (~80% fewer fragments).
                canvas.nativeCanvas.drawCircle(cx, cy, platterRadius * 1.045f, nativePaint)
            }
        }
    }
}

private val RIPPLE_UNIFORM_NAMES = arrayOf(
    "u_ring0", "u_ring1", "u_ring2", "u_ring3", "u_ring4", "u_ring5", "u_ring6",
)

@Composable
actual fun PlatformBeatWaterRipplesCanvas(
    ringDataProvider: () -> FloatArray,
    ringCountProvider: () -> Int,
    frameTickProvider: () -> Int,
    originPxProvider: () -> Offset,
    rippleColor: Color,
    isDark: Boolean,
    modifier: Modifier,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        AgslBeatWaterRipplesCanvas(
            ringDataProvider = ringDataProvider,
            ringCountProvider = ringCountProvider,
            frameTickProvider = frameTickProvider,
            originPxProvider = originPxProvider,
            rippleColor = rippleColor,
            isDark = isDark,
            modifier = modifier,
        )
    } else {
        FallbackBeatWaterRipplesCanvas(
            ringDataProvider = ringDataProvider,
            ringCountProvider = ringCountProvider,
            frameTickProvider = frameTickProvider,
            originPxProvider = originPxProvider,
            rippleColor = rippleColor,
            isDark = isDark,
            modifier = modifier,
        )
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslBeatWaterRipplesCanvas(
    ringDataProvider: () -> FloatArray,
    ringCountProvider: () -> Int,
    frameTickProvider: () -> Int,
    originPxProvider: () -> Offset,
    rippleColor: Color,
    isDark: Boolean,
    modifier: Modifier,
) {
    val shader = remember { RuntimeShader(BEAT_RIPPLES_AGSL_SHADER) }
    val nativePaint = remember { Paint() }
    val ringParams = remember { FloatArray(MAX_WATER_RIPPLES * 4) }

    Canvas(modifier = modifier) {
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTickProvider()
        val count = ringCountProvider().coerceIn(0, MAX_WATER_RIPPLES)
        if (count <= 0 || size.width <= 1f || size.height <= 1f) return@Canvas
        val center = originPxProvider()
        computeWaterRippleParams(ringDataProvider(), count, size.width, size.height, ringParams)

        shader.setFloatUniform("u_center", center.x, center.y)
        shader.setFloatUniform("u_rippleColor", rippleColor.red, rippleColor.green, rippleColor.blue)
        shader.setFloatUniform("u_isDark", if (isDark) 1f else 0f)
        for (i in 0 until MAX_WATER_RIPPLES) {
            val p = i * 4
            shader.setFloatUniform(
                RIPPLE_UNIFORM_NAMES[i],
                ringParams[p],
                ringParams[p + 1],
                ringParams[p + 2],
                ringParams[p + 3],
            )
        }
        nativePaint.shader = null
        nativePaint.shader = shader
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, nativePaint)
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
actual fun PlatformOAuthWebView(
    oauthUrl: String,
    onTokenCaptured: (String) -> Unit,
    onClose: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val latestOnTokenCaptured by rememberUpdatedState(onTokenCaptured)
    val latestOnClose by rememberUpdatedState(onClose)
    var captured by remember { mutableStateOf(false) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    PlatformBackHandler(
        onBack = {
            val wv = webViewRef
            if (wv != null && wv.canGoBack()) {
                loadError = null
                wv.goBack()
            } else {
                latestOnClose()
            }
        },
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background)
            .systemBarsPadding()
            .imePadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = strings.yandexIdLoginTitle,
                color = colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                modifier = Modifier.padding(start = 8.dp),
            )
            IconButton(onClick = latestOnClose) {
                Icon(Icons.Rounded.Close, contentDescription = strings.close, tint = colorScheme.onSurface)
            }
        }
        if (loadProgress in 1..99) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = colorScheme.primary,
                trackColor = colorScheme.surfaceVariant,
            )
        }

        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(colorScheme.background.toArgb())
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            private fun inspectUrl(url: String?): Boolean {
                                if (captured || url.isNullOrBlank()) return false
                                val token = extractTokenFromOAuthRedirect(url)
                                if (!token.isNullOrBlank()) {
                                    captured = true
                                    runCatching {
                                        val cm = CookieManager.getInstance()
                                        cm.removeAllCookies(null)
                                        cm.flush()
                                    }
                                    latestOnTokenCaptured(token)
                                    return true
                                }
                                return false
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean {
                                val raw = request?.url?.toString() ?: return false
                                if (inspectUrl(raw)) return true
                                val scheme = request.url?.scheme?.lowercase()
                                if (scheme != "https" && scheme != "http") {
                                    // Swallow non-http custom schemes (yandexauth://, intent://) so Chromium never flashes ERR_UNKNOWN_URL_SCHEME.
                                    return true
                                }
                                return false
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                loadError = null
                                inspectUrl(url)
                            }

                            override fun doUpdateVisitedHistory(
                                view: WebView?,
                                url: String?,
                                isReload: Boolean,
                            ) {
                                inspectUrl(url)
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?,
                            ) {
                                if (request?.isForMainFrame == true && !captured) {
                                    loadError = error?.description?.toString()?.takeIf { it.isNotBlank() }
                                        ?: strings.retryAction
                                }
                            }
                        }
                        webViewRef = this
                        loadUrl(oauthUrl)
                    }
                },
                onRelease = { view ->
                    if (webViewRef === view) webViewRef = null
                    view.stopLoading()
                    view.webChromeClient = null
                    view.webViewClient = WebViewClient()
                    view.destroy()
                },
            )

            if (loadError != null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colorScheme.background)
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = loadError.orEmpty(),
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 14.sp,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = {
                            loadError = null
                            webViewRef?.loadUrl(oauthUrl)
                        },
                    ) {
                        Text(strings.retryAction)
                    }
                }
            }
        }
    }
}

actual fun readPlatformRztCookies(): String? = runCatching {
    CookieManager.getInstance().getCookie("https://risazatvorchestvo.com")?.takeIf { it.isNotBlank() }
}.getOrNull()

@SuppressLint("SetJavaScriptEnabled")
@Composable
actual fun PlatformRztWebView(
    url: String,
    onCookiesUpdated: (String) -> Unit,
    onPageUrlChanged: (String) -> Unit,
    modifier: Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    var loadError by remember(url) { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val latestOnCookies by rememberUpdatedState(onCookiesUpdated)
    val latestOnUrl by rememberUpdatedState(onPageUrlChanged)

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    runCatching {
                        val cm = CookieManager.getInstance()
                        cm.setAcceptCookie(true)
                        cm.setAcceptThirdPartyCookies(this, true)
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, pageUrl: String?) {
                            val resolved = pageUrl.orEmpty()
                            if (resolved.isNotBlank()) latestOnUrl(resolved)
                            if (resolved.contains("risazatvorchestvo.com", ignoreCase = true) &&
                                !resolved.contains("showcaptcha", ignoreCase = true)
                            ) {
                                runCatching { CookieManager.getInstance().flush() }
                                readPlatformRztCookies()?.let(latestOnCookies)
                            }
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?,
                        ) {
                            if (request?.isForMainFrame == true) {
                                loadError = error?.description?.toString()?.takeIf { it.isNotBlank() }
                                    ?: strings.retryAction
                            }
                        }
                    }
                    webViewRef = this
                    loadUrl(url)
                }
            },
            onRelease = { view ->
                if (webViewRef === view) webViewRef = null
                view.stopLoading()
                view.webViewClient = WebViewClient()
                view.destroy()
            },
        )

        if (loadError != null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colorScheme.background)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(text = loadError.orEmpty(), color = colorScheme.onSurfaceVariant, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = {
                        loadError = null
                        webViewRef?.loadUrl(url)
                    },
                ) {
                    Text(strings.retryAction)
                }
            }
        }
    }
}

actual fun tracksKeyboardShortcutFocus(): Boolean = false
