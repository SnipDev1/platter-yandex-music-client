package com.platter.music.platform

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.request.ImageRequest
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.friwi.jcefmaven.CefAppBuilder
import me.friwi.jcefmaven.EnumProgress
import me.friwi.jcefmaven.MavenCefAppHandlerAdapter
import org.cef.CefApp
import org.cef.browser.CefBrowser
import org.cef.browser.CefFrame
import org.cef.handler.CefDisplayHandlerAdapter
import org.cef.handler.CefRequestHandlerAdapter
import org.cef.network.CefCookieManager
import org.cef.network.CefRequest
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Paint as SkiaPaint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skiko.GraphicsApi
import org.jetbrains.skiko.SkiaLayer
import java.awt.BorderLayout
import java.awt.Container
import java.awt.Window as AwtWindow
import java.io.File
import javax.swing.JPanel
import javax.swing.SwingUtilities
import kotlin.math.PI

class DesktopBackDispatcher {
    private val handlers = mutableListOf<() -> Unit>()

    fun register(handler: () -> Unit): () -> Unit {
        handlers.add(handler)
        return { handlers.remove(handler) }
    }

    fun dispatch(): Boolean {
        val top = handlers.lastOrNull() ?: return false
        top()
        return true
    }
}

val LocalDesktopBackDispatcher = staticCompositionLocalOf<DesktopBackDispatcher?> { null }
val LocalDesktopJcefDir = staticCompositionLocalOf { DesktopPlatformPaths().jcefDir }

@Composable
actual fun PlatformBackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
) {
    val dispatcher = LocalDesktopBackDispatcher.current ?: return
    val currentOnBack by rememberUpdatedState(onBack)
    DisposableEffect(dispatcher, enabled) {
        if (!enabled) {
            onDispose {}
        } else {
            val unregister = dispatcher.register { currentOnBack() }
            onDispose { unregister() }
        }
    }
}

@Composable
actual fun platformDynamicColorScheme(darkTheme: Boolean): ColorScheme? = null

internal var desktopSoftwareRenderDetected by mutableStateOf(false)
    private set

internal fun isSoftwareGraphicsApi(api: GraphicsApi): Boolean =
    api == GraphicsApi.SOFTWARE_FAST ||
        api == GraphicsApi.SOFTWARE_COMPAT

private fun findSkiaLayer(container: Container?): SkiaLayer? {
    if (container == null) return null
    for (i in 0 until container.componentCount) {
        val child = container.getComponent(i)
        if (child is SkiaLayer) return child
        if (child is Container) {
            findSkiaLayer(child)?.let { return it }
        }
    }
    return null
}

fun updateDesktopSoftwareRenderFromWindow(window: AwtWindow?): Boolean {
    val api = findSkiaLayer(window)?.renderApi ?: return false
    if (api != GraphicsApi.UNKNOWN) {
        desktopSoftwareRenderDetected = isSoftwareGraphicsApi(api)
        return true
    }
    return false
}

actual fun supportsAmbientImageBlur(): Boolean = !desktopSoftwareRenderDetected

actual fun Modifier.platformAmbientBlur(radius: Dp): Modifier =
    if (desktopSoftwareRenderDetected) this else this.blur(radius)

actual fun ImageRequest.Builder.platformDisableRgb565(): ImageRequest.Builder = this

internal object DesktopShaderCache {
    @Volatile
    var hasShaderCompileFailure: Boolean = false
        private set

    val liquidGlassEffect: RuntimeEffect? by lazy { compileShader("liquid_glass", LIQUID_GLASS_AGSL_SHADER) }
    val fireEffect: RuntimeEffect? by lazy { compileShader("fire", FIRE_AGSL_SHADER) }
    val discRimFireEffect: RuntimeEffect? by lazy { compileShader("disc_rim_fire", DISC_RIM_FIRE_AGSL_SHADER) }
    val beatRipplesEffect: RuntimeEffect? by lazy { compileShader("beat_ripples", BEAT_RIPPLES_AGSL_SHADER) }

    private fun compileShader(name: String, sksl: String): RuntimeEffect? = runCatching {
        RuntimeEffect.makeForShader(sksl)
    }.onFailure { err ->
        hasShaderCompileFailure = true
        System.err.println("Platter shader compilation failed ($name): ${err.message}")
    }.getOrNull()
}

private class CachedDesktopGlassEffect(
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
    var glareAngleRad: Float = -1f,
    var darkEdgeFactor: Float = -1f,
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
    if (desktopSoftwareRenderDetected) return null
    val effect = DesktopShaderCache.liquidGlassEffect
    if (backdrop == null || effect == null) return null

    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val panelLayer = rememberGraphicsLayer()
    val cachedEffect = remember { CachedDesktopGlassEffect() }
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
                    val composeEffect = runCatching {
                        val builder = RuntimeShaderBuilder(effect)
                        var blurFilter: ImageFilter? = null
                        try {
                            builder.uniform("u_resolution", size.width, size.height)
                            builder.uniform("u_cornerRadii", radii[0], radii[1], radii[2], radii[3])
                            builder.uniform("u_density", densityValue)
                            builder.uniform(
                                "u_tint",
                                effectiveTint.red,
                                effectiveTint.green,
                                effectiveTint.blue,
                                effectiveTint.alpha,
                            )
                            builder.uniform("u_refThickness", thicknessPx)
                            builder.uniform("u_refFactor", refractionFactor)
                            builder.uniform("u_refDispersion", dispersion)
                            builder.uniform("u_fresnelFactor", fresnelFactor)
                            builder.uniform("u_glareFactor", glareFactor)
                            builder.uniform("u_glareAngle", glareAngleRad)
                            builder.uniform("u_darkEdgeFactor", darkEdgeFactor)
                            builder.uniform("u_isDark", if (isDark) 1f else 0f)
                            blurFilter = if (blurPx > 0.5f) {
                                ImageFilter.makeBlur(blurPx, blurPx, FilterTileMode.CLAMP, null, null)
                            } else {
                                null
                            }
                            ImageFilter.makeRuntimeShader(
                                runtimeShaderBuilder = builder,
                                shaderName = "u_bg",
                                input = blurFilter,
                            ).asComposeRenderEffect()
                        } finally {
                            blurFilter?.close()
                            builder.close()
                        }
                    }.getOrNull()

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
                    cachedEffect.effect = composeEffect
                    panelLayer.renderEffect = composeEffect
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

@Composable
actual fun PlatformFireOverlay(
    modifier: Modifier,
    style: FireStyle,
    energyProvider: () -> Float,
    subtle: Boolean,
    featherBottom: Boolean,
    edgeToEdge: Boolean,
) {
    val effect = DesktopShaderCache.fireEffect
    if (effect == null || desktopSoftwareRenderDetected) {
        FallbackCanvasFireOverlay(
            modifier = modifier,
            style = style,
            energyProvider = energyProvider,
            subtle = subtle,
            featherBottom = featherBottom,
            edgeToEdge = edgeToEdge,
        )
        return
    }

    val animationsActive = LocalPlatterAnimationsActive.current
    val sharedClock = LocalSharedFireClock.current
    val builder = remember(effect) { RuntimeShaderBuilder(effect) }
    val skiaPaint = remember { SkiaPaint().apply { isAntiAlias = true } }
    var localTimeSec by remember { mutableFloatStateOf(0f) }
    var localSmoothedEnergy by remember { mutableFloatStateOf(0f) }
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
                    localTimeSec = (localTimeSec + dt) % 3600f
                    val raw = latestEnergyProvider().coerceIn(0f, 1f)
                    localSmoothedEnergy = smoothExp(localSmoothedEnergy, raw, ratePerSec = 9.0f, dtSec = dt)
                }
            }
        }
    }

    DisposableEffect(skiaPaint, builder) {
        onDispose {
            runCatching { skiaPaint.close() }
            runCatching { builder.close() }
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
            timeSec = localTimeSec
            smoothedEnergy = localSmoothedEnergy
        }
        if (size.width <= 1f || size.height <= 1f) return@Canvas
        builder.uniform("iResolution", size.width, size.height)
        builder.uniform("iTime", timeSec)
        builder.uniform("iEnergy", smoothedEnergy)
        builder.uniform("iPalette", paletteVal)
        builder.uniform("iIntensity", intensityVal)
        builder.uniform("iFeatherBottom", featherBottomVal)
        builder.uniform("iEdgeFeather", edgeFeatherVal)
        val shader = builder.makeShader()
        try {
            skiaPaint.shader = shader
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRect(org.jetbrains.skia.Rect.makeWH(size.width, size.height), skiaPaint)
            }
        } finally {
            skiaPaint.shader = null
            shader.close()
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
    val effect = DesktopShaderCache.discRimFireEffect
    if (effect == null || desktopSoftwareRenderDetected) {
        FallbackVinylRimFireRing(
            platterCenter = platterCenter,
            platterRadius = platterRadius,
            platterAngleProvider = platterAngleProvider,
            style = style,
            energyProvider = energyProvider,
            modifier = modifier,
        )
        return
    }

    val animationsActive = LocalPlatterAnimationsActive.current
    var timeSec by remember { mutableFloatStateOf(0f) }
    var smoothedEnergy by remember { mutableFloatStateOf(0f) }
    var smoothedSpinVel by remember { mutableFloatStateOf(0f) }
    var spinDriftRad by remember { mutableFloatStateOf(0f) }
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
                timeSec = (timeSec + dt) % 3600f

                val curAngle = latestAngleProvider()
                val deltaDeg = ((curAngle - lastAngle + 540f) % 360f) - 180f
                lastAngle = curAngle
                val deltaRad = Math.toRadians(deltaDeg.toDouble()).toFloat()
                spinDriftRad = ((spinDriftRad + deltaRad * 0.16f) % twoPi + twoPi) % twoPi
                val instRadSec = deltaRad / dt
                smoothedSpinVel = smoothExp(smoothedSpinVel, instRadSec.coerceIn(-10f, 10f), ratePerSec = 14f, dtSec = dt)
                smoothedEnergy = smoothExp(smoothedEnergy, latestEnergyProvider().coerceIn(0f, 1f), ratePerSec = 9.0f, dtSec = dt)
            }
        }
    }

    val paletteVal = when (style) {
        FireStyle.POPULAR_RED -> 0f
        FireStyle.PERSONAL_BLUE -> 1f
        FireStyle.BOTH_MIXED -> 2f
    }

    val builder = remember(effect) { RuntimeShaderBuilder(effect) }
    val skiaPaint = remember { SkiaPaint().apply { isAntiAlias = true; mode = PaintMode.STROKE } }
    DisposableEffect(skiaPaint, builder) {
        onDispose {
            runCatching { skiaPaint.close() }
            runCatching { builder.close() }
        }
    }

    Canvas(modifier = modifier) {
        if (size.width <= 1f || size.height <= 1f || platterRadius <= 1f) return@Canvas
        val bleed = platterRadius * 0.16f
        val totalW = size.width + bleed * 2f
        val totalH = size.height + bleed * 2f
        val cx = platterCenter.x + bleed
        val cy = platterCenter.y + bleed
        builder.uniform("iResolution", totalW, totalH)
        builder.uniform("iCenter", cx, cy)
        builder.uniform("iRadius", platterRadius)
        builder.uniform("iTime", timeSec)
        builder.uniform("iSpinRad", spinDriftRad)
        builder.uniform("iSpinVel", smoothedSpinVel)
        builder.uniform("iEnergy", smoothedEnergy)
        builder.uniform("iPalette", paletteVal)

        val shader = builder.makeShader()
        try {
            skiaPaint.shader = shader
            skiaPaint.strokeWidth = platterRadius * 0.20f
            translate(left = -bleed, top = -bleed) {
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawCircle(cx, cy, platterRadius * 1.045f, skiaPaint)
                }
            }
        } finally {
            skiaPaint.shader = null
            shader.close()
        }
    }
}

private val DESKTOP_RIPPLE_UNIFORM_NAMES = arrayOf(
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
    val effect = DesktopShaderCache.beatRipplesEffect
    if (effect == null || desktopSoftwareRenderDetected) {
        FallbackBeatWaterRipplesCanvas(
            ringDataProvider = ringDataProvider,
            ringCountProvider = ringCountProvider,
            frameTickProvider = frameTickProvider,
            originPxProvider = originPxProvider,
            rippleColor = rippleColor,
            isDark = isDark,
            modifier = modifier,
        )
        return
    }

    val builder = remember(effect) { RuntimeShaderBuilder(effect) }
    val skiaPaint = remember { SkiaPaint().apply { isAntiAlias = true } }
    val ringParams = remember { FloatArray(MAX_WATER_RIPPLES * 4) }

    DisposableEffect(skiaPaint, builder) {
        onDispose {
            runCatching { skiaPaint.close() }
            runCatching { builder.close() }
        }
    }

    Canvas(modifier = modifier) {
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTickProvider()
        val count = ringCountProvider().coerceIn(0, MAX_WATER_RIPPLES)
        if (count <= 0 || size.width <= 1f || size.height <= 1f) return@Canvas
        val center = originPxProvider()
        computeWaterRippleParams(ringDataProvider(), count, size.width, size.height, ringParams)

        builder.uniform("u_center", center.x, center.y)
        builder.uniform("u_rippleColor", rippleColor.red, rippleColor.green, rippleColor.blue)
        builder.uniform("u_isDark", if (isDark) 1f else 0f)
        for (i in 0 until MAX_WATER_RIPPLES) {
            val p = i * 4
            builder.uniform(
                DESKTOP_RIPPLE_UNIFORM_NAMES[i],
                ringParams[p],
                ringParams[p + 1],
                ringParams[p + 2],
                ringParams[p + 3],
            )
        }
        val shader = builder.makeShader()
        try {
            skiaPaint.shader = shader
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRect(org.jetbrains.skia.Rect.makeWH(size.width, size.height), skiaPaint)
            }
        } finally {
            skiaPaint.shader = null
            shader.close()
        }
    }
}

object DesktopOAuthBrowserHost {
    private val mutex = Mutex()

    @Volatile
    private var app: CefApp? = null

    @Volatile
    private var disposed: Boolean = false

    suspend fun acquire(
        installDir: File,
        onProgress: (EnumProgress, Float) -> Unit,
    ): CefApp? {
        if (disposed) return null
        app?.let { return it }
        return mutex.withLock {
            if (disposed) return null
            app?.let { return it }
            withContext(Dispatchers.IO) {
                runCatching {
                    installDir.mkdirs()
                    val builder = CefAppBuilder().apply {
                        setInstallDir(installDir)
                        cefSettings.windowless_rendering_enabled = false
                        addJcefArgs("--disable-extensions", "--disable-background-networking", "--renderer-process-limit=1")
                        if (DesktopOs.isLinux) {
                            addJcefArgs("--no-sandbox", "--disable-gpu-sandbox")
                        }
                        setAppHandler(object : MavenCefAppHandlerAdapter() {})
                        setProgressHandler { state, percent ->
                            onProgress(state, percent)
                        }
                    }
                    builder.build().also { built ->
                        if (disposed) {
                            runCatching { built.dispose() }
                            return@runCatching null
                        }
                        app = built
                        built
                    }
                }.getOrNull()
            }
        }
    }

    fun clearCookies() {
        if (app == null) return
        runCatching {
            val manager = CefCookieManager.getGlobalManager()
            manager?.deleteCookies("", "")
            manager?.flushStore(null)
        }
    }

    fun disposeIfInitialized() {
        disposed = true
        val existing = app
        app = null
        if (existing != null) {
            runCatching { existing.dispose() }
        }
    }
}

@Composable
actual fun PlatformOAuthWebView(
    oauthUrl: String,
    onTokenCaptured: (String) -> Unit,
    onClose: () -> Unit,
) {
    PlatformBackHandler(onBack = onClose)
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    val jcefDir = LocalDesktopJcefDir.current
    val currentOnToken by rememberUpdatedState(onTokenCaptured)

    val capturedRef = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    var progressLabel by remember { mutableStateOf<String?>(null) }
    var progressPct by remember { mutableFloatStateOf(0f) }
    var cefApp by remember { mutableStateOf<CefApp?>(null) }
    var loadFailed by remember { mutableStateOf(false) }
    var retryNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(jcefDir, retryNonce) {
        loadFailed = false
        val acquired = DesktopOAuthBrowserHost.acquire(jcefDir) { state, pct ->
            val label = state.name.lowercase().replaceFirstChar { it.uppercase() }
            val normPct = (pct / 100f).coerceIn(0f, 1f)
            SwingUtilities.invokeLater {
                progressLabel = label
                progressPct = normPct
            }
        }
        if (acquired == null) {
            loadFailed = true
        } else {
            cefApp = acquired
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colorScheme.surface)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = strings.yandexIdLoginTitle,
                color = colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { uiActions.openExternalUrl(oauthUrl) }) {
                    Icon(Icons.Rounded.OpenInBrowser, contentDescription = null)
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    Text(strings.openInBrowserFallback)
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = strings.close, tint = colorScheme.onSurface)
                }
            }
        }

        val activeApp = cefApp
        when {
            loadFailed -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        modifier = Modifier.widthIn(max = 420.dp).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = strings.jcefUnavailableMsg,
                            color = colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                        )
                        Button(onClick = { uiActions.openExternalUrl(oauthUrl) }) {
                            Icon(Icons.Rounded.OpenInBrowser, contentDescription = null)
                            Spacer(Modifier.padding(horizontal = 4.dp))
                            Text(strings.openInBrowserFallback)
                        }
                        OutlinedButton(onClick = { retryNonce++ }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                        }
                    }
                }
            }

            activeApp == null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        modifier = Modifier.widthIn(max = 420.dp).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = strings.jcefPreparingMsg,
                            color = colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                        )
                        LinearProgressIndicator(
                            progress = { if (progressPct > 0f) progressPct else 0.15f },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                        )
                        progressLabel?.let { lbl ->
                            Text(lbl, color = colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = { uiActions.openExternalUrl(oauthUrl) }) {
                            Text(strings.openInBrowserFallback)
                        }
                    }
                }
            }

            else -> {
                val clientAndBrowser = remember(activeApp, oauthUrl) {
                    val client = activeApp.createClient()
                    fun handleUrl(url: String?): Boolean {
                        if (capturedRef.get() || url.isNullOrBlank()) return false
                        val token = extractTokenFromOAuthRedirect(url)
                        if (!token.isNullOrBlank() && capturedRef.compareAndSet(false, true)) {
                            SwingUtilities.invokeLater {
                                currentOnToken(token)
                            }
                            return true
                        }
                        return false
                    }
                    client.addDisplayHandler(object : CefDisplayHandlerAdapter() {
                        override fun onAddressChange(browser: CefBrowser?, frame: CefFrame?, url: String?) {
                            handleUrl(url)
                        }
                    })
                    client.addRequestHandler(object : CefRequestHandlerAdapter() {
                        override fun onBeforeBrowse(
                            browser: CefBrowser?,
                            frame: CefFrame?,
                            request: CefRequest?,
                            userGesture: Boolean,
                            isRedirect: Boolean,
                        ): Boolean = handleUrl(request?.url)
                    })
                    val browser = client.createBrowser(oauthUrl, false, false)
                    client to browser
                }

                DisposableEffect(clientAndBrowser) {
                    onDispose {
                        runCatching { clientAndBrowser.second.close(true) }
                        runCatching { clientAndBrowser.first.dispose() }
                    }
                }

                SwingPanel(
                    modifier = Modifier.fillMaxSize(),
                    factory = {
                        JPanel(BorderLayout()).apply {
                            add(clientAndBrowser.second.uiComponent, BorderLayout.CENTER)
                        }
                    },
                )
            }
        }
    }
}

actual fun readPlatformRztCookies(): String? = null

@Composable
actual fun PlatformRztWebView(
    url: String,
    onCookiesUpdated: (String) -> Unit,
    onPageUrlChanged: (String) -> Unit,
    modifier: Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    Box(
        modifier = modifier.fillMaxSize().background(colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 420.dp).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = strings.rztCaptchaHint,
                color = colorScheme.onSurfaceVariant,
                fontSize = 13.5.sp,
                textAlign = TextAlign.Center,
            )
            Button(onClick = { uiActions.openExternalUrl(url) }) {
                Icon(Icons.Rounded.OpenInBrowser, contentDescription = null)
                Spacer(Modifier.padding(horizontal = 4.dp))
                Text(strings.rztOpenOnSite)
            }
        }
    }
}

actual fun tracksKeyboardShortcutFocus(): Boolean = true
