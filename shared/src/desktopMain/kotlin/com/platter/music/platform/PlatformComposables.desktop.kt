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
import androidx.compose.runtime.State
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
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toComposeImageBitmap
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
import com.platter.music.ui.components.DiscMedalStyle
import com.platter.music.ui.components.FallbackBeatWaterRipplesCanvas
import com.platter.music.ui.components.MAX_WATER_RIPPLES
import com.platter.music.ui.components.VINYL_DISC_AGSL_SHADER
import com.platter.music.ui.components.VINYL_DISC_REFRACT_AGSL_SHADER
import com.platter.music.ui.components.VINYL_SPINDLE_AGSL_SHADER
import com.platter.music.ui.components.WATER_SURFACE_REFRACT_AGSL_SHADER
import com.platter.music.ui.components.computeWaterRippleParams
import com.platter.music.ui.components.drawFallbackVinylDisc
import com.platter.music.ui.components.drawFallbackVinylSpindle
import com.platter.music.ui.components.smoothExp
import com.platter.music.ui.theme.LIQUID_GLASS_AGSL_SHADER
import com.platter.music.ui.theme.LiquidGlassBackdrop
import com.platter.music.ui.theme.LocalGlassBgBackdrop
import com.platter.music.ui.theme.LocalGlassDiscBackdrop
import com.platter.music.ui.theme.LocalModerateGlass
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
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Paint as SkiaPaint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Shader as SkiaShader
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
    val vinylDiscEffect: RuntimeEffect? by lazy { compileShader("vinyl_disc", VINYL_DISC_AGSL_SHADER) }
    val vinylDiscRefractEffect: RuntimeEffect? by lazy { compileShader("vinyl_disc_refract", VINYL_DISC_REFRACT_AGSL_SHADER) }
    val vinylSpindleEffect: RuntimeEffect? by lazy { compileShader("vinyl_spindle", VINYL_SPINDLE_AGSL_SHADER) }
    val beatRipplesEffect: RuntimeEffect? by lazy { compileShader("beat_ripples", BEAT_RIPPLES_AGSL_SHADER) }
    val waterRefractEffect: RuntimeEffect? by lazy { compileShader("water_refract", WATER_SURFACE_REFRACT_AGSL_SHADER) }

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
    var lastBackdropRef: LiquidGlassBackdrop? = null,
    var lastBackdropVersion: Int = -1,
    var lastUsingFallback: Boolean = false,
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
    var lastRecordNanos: Long = 0L,
)

@Composable
actual fun rememberPlatformLiquidGlassModifier(
    backdrop: LiquidGlassBackdrop?,
    fallbackBackdrop: LiquidGlassBackdrop?,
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
    backdropMinIntervalMs: Long,
    freezeBackdropProvider: (() -> Boolean)?,
    restingRootPositionProvider: (() -> Offset)?,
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
    val latestRestingRootPositionProvider by rememberUpdatedState(restingRootPositionProvider)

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
            val w = size.width.toInt()
            val h = size.height.toInt()
            val primaryReady = backdrop.isReady &&
                backdrop.layer.size.width > 0 &&
                backdrop.layer.size.height > 0
            val fallbackReady = !primaryReady &&
                fallbackBackdrop != null &&
                fallbackBackdrop !== backdrop &&
                fallbackBackdrop.isReady &&
                fallbackBackdrop.layer.size.width > 0 &&
                fallbackBackdrop.layer.size.height > 0
            val activeBackdrop = when {
                primaryReady -> backdrop
                fallbackReady -> fallbackBackdrop
                else -> null
            }

            if (activeBackdrop != null && w > 1 && h > 1) {
                val usingFallback = activeBackdrop !== backdrop
                val effectiveBlurPx = if (usingFallback) 0f else blurPx
                val backdropVersion = activeBackdrop.frameVersion
                val resting = latestRestingRootPositionProvider?.invoke()
                val basePos = if (resting != null && resting.isSpecified) resting else panelBasePos
                val livePos = basePos + (latestTranslationOffsetProvider?.invoke() ?: Offset.Zero)
                val dx = livePos.x - activeBackdrop.rootPosition.x
                val dy = livePos.y - activeBackdrop.rootPosition.y

                val nowNs = if (backdropMinIntervalMs > 0L) System.nanoTime() else 0L
                val geometryOrSizeChanged = cachedEffect.lastBackdropRef !== activeBackdrop ||
                    cachedEffect.lastRecordedW != w ||
                    cachedEffect.lastRecordedH != h ||
                    kotlin.math.abs(dx - cachedEffect.lastDx) > 0.25f ||
                    kotlin.math.abs(dy - cachedEffect.lastDy) > 0.25f
                val versionChanged = cachedEffect.lastBackdropVersion != backdropVersion
                val intervalElapsed = backdropMinIntervalMs <= 0L ||
                    cachedEffect.lastRecordNanos == 0L ||
                    (nowNs - cachedEffect.lastRecordNanos) >= backdropMinIntervalMs * 1_000_000L

                if (geometryOrSizeChanged || (versionChanged && intervalElapsed)) {
                    panelLayer.record(size = IntSize(w, h)) {
                        translate(left = -dx, top = -dy) {
                            drawLayer(activeBackdrop.layer)
                        }
                    }
                    cachedEffect.lastBackdropRef = activeBackdrop
                    cachedEffect.lastBackdropVersion = backdropVersion
                    cachedEffect.lastRecordedW = w
                    cachedEffect.lastRecordedH = h
                    cachedEffect.lastDx = dx
                    cachedEffect.lastDy = dy
                    cachedEffect.lastRecordNanos = nowNs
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
                    cachedEffect.lastUsingFallback != usingFallback ||
                    cachedEffect.w != w ||
                    cachedEffect.h != h ||
                    radiiChanged ||
                    cachedEffect.densityValue != densityValue ||
                    cachedEffect.tintArgb != tintArgb ||
                    cachedEffect.thicknessPx != thicknessPx ||
                    cachedEffect.blurPx != effectiveBlurPx ||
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
                            blurFilter = if (effectiveBlurPx > 0.5f) {
                                ImageFilter.makeBlur(effectiveBlurPx, effectiveBlurPx, FilterTileMode.CLAMP, null, null)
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

                    cachedEffect.lastUsingFallback = usingFallback
                    cachedEffect.w = w
                    cachedEffect.h = h
                    cachedEffect.cornerRadii[0] = radii[0]
                    cachedEffect.cornerRadii[1] = radii[1]
                    cachedEffect.cornerRadii[2] = radii[2]
                    cachedEffect.cornerRadii[3] = radii[3]
                    cachedEffect.densityValue = densityValue
                    cachedEffect.tintArgb = tintArgb
                    cachedEffect.thicknessPx = thicknessPx
                    cachedEffect.blurPx = effectiveBlurPx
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

internal object DesktopVinylTextureCache {
    private val lock = Any()
    private val skiaImages = HashMap<String, SkiaImage?>()
    private val skiaShaders = HashMap<String, SkiaShader?>()
    private val composeBitmaps = HashMap<String, ImageBitmap?>()

    const val TEX_SIZE = 768f
    const val SPINDLE_TEX_SIZE = 256f

    private fun loadImage(path: String): SkiaImage? = synchronized(lock) {
        if (skiaImages.containsKey(path)) return skiaImages[path]
        val img = runCatching {
            val stream = DesktopVinylTextureCache::class.java.classLoader?.getResourceAsStream(path)
                ?: return@runCatching null
            val bytes = stream.use { it.readBytes() }
            SkiaImage.makeFromEncoded(bytes)
        }.getOrNull()
        skiaImages[path] = img
        img
    }

    fun shader(path: String): SkiaShader? = synchronized(lock) {
        if (skiaShaders.containsKey(path)) return skiaShaders[path]
        val sh = loadImage(path)?.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR, null)
        skiaShaders[path] = sh
        sh
    }

    fun imageBitmap(path: String): ImageBitmap? = synchronized(lock) {
        if (composeBitmaps.containsKey(path)) return composeBitmaps[path]
        val ib = loadImage(path)?.toComposeImageBitmap()
        composeBitmaps[path] = ib
        ib
    }

    fun ringPath(style: DiscMedalStyle): String = when (style) {
        DiscMedalStyle.BRONZE -> "textures/ring_bronze.png"
        DiscMedalStyle.SILVER -> "textures/ring_silver.png"
        DiscMedalStyle.GOLD -> "textures/ring_gold.png"
    }

    val hasFullShaders: Boolean
        get() = shader("textures/vinyl_albedo.png") != null &&
            shader("textures/vinyl_normal.png") != null &&
            shader("textures/ring_normal.png") != null &&
            shader("textures/ring_bronze.png") != null &&
            shader("textures/ring_silver.png") != null &&
            shader("textures/ring_gold.png") != null

    val hasSpindleShaders: Boolean
        get() = shader("textures/spindle_albedo.png") != null &&
            shader("textures/spindle_normal.png") != null
}

private val DesktopZeroTiltState: State<Offset> = mutableStateOf(Offset.Zero)

@Composable
actual fun rememberPlatformTiltLightOffset(enabled: Boolean): State<Offset> = DesktopZeroTiltState

actual fun loadPlatformMiniVinylBitmap(): ImageBitmap? =
    DesktopVinylTextureCache.imageBitmap("textures/vinyl_albedo_mini.png")

@Composable
actual fun PlatformVinylDiscSurface(
    platterCenter: Offset,
    platterRadius: Float,
    platterAngleProvider: () -> Float,
    medalStyle: DiscMedalStyle?,
    lightTiltProvider: () -> Offset,
    isDark: Boolean,
    envColor: Color,
    envSecondaryColor: Color,
    coverWhiteness: Float,
    translationXProvider: () -> Float,
    freezeBackdropProvider: () -> Boolean,
    modifier: Modifier,
) {
    val effect = DesktopShaderCache.vinylDiscEffect
    if (effect == null || desktopSoftwareRenderDetected || !DesktopVinylTextureCache.hasFullShaders) {
        val vinylBmp = remember { DesktopVinylTextureCache.imageBitmap("textures/vinyl_albedo.png") }
        val ringBmp = remember(medalStyle) {
            medalStyle?.let { DesktopVinylTextureCache.imageBitmap(DesktopVinylTextureCache.ringPath(it)) }
        }
        Canvas(modifier = modifier) {
            drawFallbackVinylDisc(
                vinylBitmap = vinylBmp,
                ringBitmap = ringBmp,
                platterCenter = platterCenter,
                platterRadius = platterRadius,
                angleDeg = platterAngleProvider(),
                medalStyle = medalStyle,
                lightTilt = lightTiltProvider(),
                envColor = envColor,
                envSecondaryColor = envSecondaryColor,
                isDark = isDark,
                whiteRainbow = coverWhiteness,
            )
        }
        return
    }

    val moderateGlass = LocalModerateGlass.current
    val discBackdrop = LocalGlassDiscBackdrop.current
    val bgBackdrop = LocalGlassBgBackdrop.current
    val refractEffect = DesktopShaderCache.vinylDiscRefractEffect
    val density = LocalDensity.current
    val blurPx = with(density) { 14.dp.toPx() }
    val cachedBlurFilter = remember(blurPx) {
        if (blurPx > 0.5f) ImageFilter.makeBlur(blurPx, blurPx, FilterTileMode.CLAMP, null, null) else null
    }
    val discBackdropLayer = rememberGraphicsLayer()
    val cacheInt = remember { intArrayOf(-1, -1, -1) }
    val cachePos = remember { floatArrayOf(Float.NaN, Float.NaN) }
    val lastRecordNanos = remember { longArrayOf(0L) }
    var discBasePos by remember { mutableStateOf(Offset.Zero) }
    val latestTranslationX by rememberUpdatedState(translationXProvider)
    val builder = remember(effect) { RuntimeShaderBuilder(effect) }
    val skiaPaint = remember { SkiaPaint().apply { isAntiAlias = true } }
    DisposableEffect(skiaPaint, builder, discBackdropLayer, cachedBlurFilter) {
        onDispose {
            discBackdropLayer.renderEffect = null
            runCatching { cachedBlurFilter?.close() }
            runCatching { skiaPaint.close() }
            runCatching { builder.close() }
        }
    }

    val ringMode = when (medalStyle) {
        DiscMedalStyle.BRONZE -> 1f
        DiscMedalStyle.SILVER -> 2f
        DiscMedalStyle.GOLD -> 3f
        null -> 0f
    }

    Canvas(
        modifier = modifier.onGloballyPositioned { coords ->
            val base = coords.positionInRoot() - Offset(latestTranslationX(), 0f)
            if (kotlin.math.abs(base.x - discBasePos.x) > 0.5f || kotlin.math.abs(base.y - discBasePos.y) > 0.5f) {
                discBasePos = base
            }
        },
    ) {
        val w = size.width.toInt()
        val h = size.height.toInt()
        if (w <= 1 || h <= 1 || platterRadius <= 1f) return@Canvas
        val vAlb = DesktopVinylTextureCache.shader("textures/vinyl_albedo.png") ?: return@Canvas
        val vNorm = DesktopVinylTextureCache.shader("textures/vinyl_normal.png") ?: return@Canvas
        val rNorm = DesktopVinylTextureCache.shader("textures/ring_normal.png") ?: return@Canvas
        val rAlb = medalStyle?.let { DesktopVinylTextureCache.shader(DesktopVinylTextureCache.ringPath(it)) } ?: vAlb

        val angleRad = Math.toRadians(platterAngleProvider().toDouble()).toFloat()
        val tilt = lightTiltProvider()

        val activeBackdrop = discBackdrop?.takeIf {
            it.isReady && it.layer.size.width > 0 && it.layer.size.height > 0
        } ?: bgBackdrop?.takeIf {
            it.isReady && it.layer.size.width > 0 && it.layer.size.height > 0
        }
        val canRefract = !moderateGlass &&
            refractEffect != null &&
            activeBackdrop != null

        if (canRefract) {
            val backdrop = activeBackdrop!!
            val rfEffect = refractEffect!!
            val version = backdrop.frameVersion
            val dx = (discBasePos.x + latestTranslationX()) - backdrop.rootPosition.x
            val dy = discBasePos.y - backdrop.rootPosition.y
            val geomChanged = cacheInt[1] != w ||
                cacheInt[2] != h ||
                kotlin.math.abs(dx - cachePos[0]) > 0.5f ||
                kotlin.math.abs(dy - cachePos[1]) > 0.5f
            val nowNs = System.nanoTime()
            val intervalElapsed = lastRecordNanos[0] == 0L || (nowNs - lastRecordNanos[0]) >= 32_000_000L
            if (geomChanged || (cacheInt[0] != version && intervalElapsed)) {
                discBackdropLayer.record(size = IntSize(w, h)) {
                    translate(left = -dx, top = -dy) {
                        drawLayer(backdrop.layer)
                    }
                }
                cacheInt[0] = version
                cacheInt[1] = w
                cacheInt[2] = h
                cachePos[0] = dx
                cachePos[1] = dy
                lastRecordNanos[0] = nowNs
            }
            val rfBuilder = RuntimeShaderBuilder(rfEffect)
            val composeEffect = try {
                rfBuilder.child("uVinylAlbedo", vAlb)
                rfBuilder.child("uVinylNormal", vNorm)
                rfBuilder.child("uRingAlbedo", rAlb)
                rfBuilder.child("uRingNormal", rNorm)
                rfBuilder.uniform("u_resolution", size.width, size.height)
                rfBuilder.uniform("uCenter", platterCenter.x, platterCenter.y)
                rfBuilder.uniform("uRadius", platterRadius)
                rfBuilder.uniform("uTexSize", DesktopVinylTextureCache.TEX_SIZE)
                rfBuilder.uniform("uAngleRad", angleRad)
                rfBuilder.uniform("uLightTilt", tilt.x, tilt.y)
                rfBuilder.uniform("uRingMode", ringMode)
                rfBuilder.uniform("uIsDark", if (isDark) 1f else 0f)
                rfBuilder.uniform("uEnvPrimary", envColor.red, envColor.green, envColor.blue)
                rfBuilder.uniform("uEnvSecondary", envSecondaryColor.red, envSecondaryColor.green, envSecondaryColor.blue)
                rfBuilder.uniform("uWhiteRainbow", coverWhiteness.coerceIn(0f, 1f))
                ImageFilter.makeRuntimeShader(
                    runtimeShaderBuilder = rfBuilder,
                    shaderName = "u_bg",
                    input = cachedBlurFilter,
                ).asComposeRenderEffect()
            } finally {
                rfBuilder.close()
            }
            discBackdropLayer.renderEffect = composeEffect
            drawLayer(discBackdropLayer)
        } else {
            builder.child("uVinylAlbedo", vAlb)
            builder.child("uVinylNormal", vNorm)
            builder.child("uRingAlbedo", rAlb)
            builder.child("uRingNormal", rNorm)
            builder.uniform("uCenter", platterCenter.x, platterCenter.y)
            builder.uniform("uRadius", platterRadius)
            builder.uniform("uTexSize", DesktopVinylTextureCache.TEX_SIZE)
            builder.uniform("uAngleRad", angleRad)
            builder.uniform("uLightTilt", tilt.x, tilt.y)
            builder.uniform("uRingMode", ringMode)
            builder.uniform("uIsDark", if (isDark) 1f else 0f)
            builder.uniform("uEnvColor", envColor.red, envColor.green, envColor.blue)
            builder.uniform("uEnvSecondary", envSecondaryColor.red, envSecondaryColor.green, envSecondaryColor.blue)
            builder.uniform("uWhiteRainbow", coverWhiteness.coerceIn(0f, 1f))

            val shader = builder.makeShader()
            val boundR = platterRadius * 1.015f
            try {
                skiaPaint.shader = shader
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawRect(
                        org.jetbrains.skia.Rect.makeLTRB(
                            platterCenter.x - boundR,
                            platterCenter.y - boundR,
                            platterCenter.x + boundR,
                            platterCenter.y + boundR,
                        ),
                        skiaPaint,
                    )
                }
            } finally {
                skiaPaint.shader = null
                shader.close()
            }
        }
    }
}

@Composable
actual fun PlatformVinylSpindleOverlay(
    platterCenter: Offset,
    spindleOuterRadius: Float,
    lightTiltProvider: () -> Offset,
    modifier: Modifier,
) {
    val effect = DesktopShaderCache.vinylSpindleEffect
    if (effect == null || desktopSoftwareRenderDetected || !DesktopVinylTextureCache.hasSpindleShaders) {
        val spindleBmp = remember { DesktopVinylTextureCache.imageBitmap("textures/spindle_albedo.png") }
        Canvas(modifier = modifier) {
            drawFallbackVinylSpindle(
                spindleBitmap = spindleBmp,
                platterCenter = platterCenter,
                spindleOuterRadius = spindleOuterRadius,
                lightTilt = lightTiltProvider(),
            )
        }
        return
    }

    val builder = remember(effect) { RuntimeShaderBuilder(effect) }
    val skiaPaint = remember { SkiaPaint().apply { isAntiAlias = true } }
    DisposableEffect(skiaPaint, builder) {
        onDispose {
            runCatching { skiaPaint.close() }
            runCatching { builder.close() }
        }
    }

    Canvas(modifier = modifier) {
        if (size.width <= 1f || size.height <= 1f || spindleOuterRadius <= 1f) return@Canvas
        val spAlb = DesktopVinylTextureCache.shader("textures/spindle_albedo.png") ?: return@Canvas
        val spNorm = DesktopVinylTextureCache.shader("textures/spindle_normal.png") ?: return@Canvas
        val tilt = lightTiltProvider()

        builder.child("uSpindleAlbedo", spAlb)
        builder.child("uSpindleNormal", spNorm)
        builder.uniform("uCenter", platterCenter.x, platterCenter.y)
        builder.uniform("uRadius", spindleOuterRadius)
        builder.uniform("uTexSize", DesktopVinylTextureCache.SPINDLE_TEX_SIZE)
        builder.uniform("uLightTilt", tilt.x, tilt.y)

        val shader = builder.makeShader()
        val boundR = spindleOuterRadius * 1.04f
        try {
            skiaPaint.shader = shader
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRect(
                    org.jetbrains.skia.Rect.makeLTRB(
                        platterCenter.x - boundR,
                        platterCenter.y - boundR,
                        platterCenter.x + boundR,
                        platterCenter.y + boundR,
                    ),
                    skiaPaint,
                )
            }
        } finally {
            skiaPaint.shader = null
            shader.close()
        }
    }
}

private val DESKTOP_RIPPLE_UNIFORM_NAMES = arrayOf(
    "u_ring0", "u_ring1", "u_ring2", "u_ring3", "u_ring4", "u_ring5", "u_ring6", "u_ring7",
)

@Composable
actual fun PlatformBeatWaterRipplesCanvas(
    ringDataProvider: () -> FloatArray,
    ringCountProvider: () -> Int,
    frameTickProvider: () -> Int,
    timeSecProvider: () -> Float,
    energyProvider: () -> Float,
    highEnergyProvider: () -> Float,
    originPxProvider: () -> Offset,
    rippleColor: Color,
    isDark: Boolean,
    modifier: Modifier,
) {
    val overlayEffect = DesktopShaderCache.beatRipplesEffect
    val refractEffect = DesktopShaderCache.waterRefractEffect
    if (overlayEffect == null || desktopSoftwareRenderDetected) {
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

    val moderateGlass = LocalModerateGlass.current
    val bgBackdrop = LocalGlassBgBackdrop.current
    val waterLayer = rememberGraphicsLayer()
    val layerCacheState = remember { intArrayOf(-1, -1, -1) }
    val overlayBuilder = remember(overlayEffect) { RuntimeShaderBuilder(overlayEffect) }
    val skiaPaint = remember { SkiaPaint().apply { isAntiAlias = true } }
    val ringParams = remember { FloatArray(MAX_WATER_RIPPLES * 4) }

    DisposableEffect(skiaPaint, overlayBuilder) {
        onDispose {
            runCatching { skiaPaint.close() }
            runCatching { overlayBuilder.close() }
        }
    }

    Canvas(modifier = modifier) {
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTickProvider()
        val w = size.width.toInt()
        val h = size.height.toInt()
        val count = ringCountProvider().coerceIn(0, MAX_WATER_RIPPLES)
        val energy = energyProvider()
        if ((count <= 0 && energy < 0.015f) || w <= 1 || h <= 1) return@Canvas

        val center = originPxProvider()
        val timeSec = timeSecProvider()
        val highEnergy = highEnergyProvider()
        computeWaterRippleParams(ringDataProvider(), count, size.width, size.height, ringParams)

        val canRefract = !moderateGlass &&
            refractEffect != null &&
            bgBackdrop != null &&
            bgBackdrop.isReady &&
            bgBackdrop.layer.size.width > 0 &&
            bgBackdrop.layer.size.height > 0

        if (canRefract) {
            val backdrop = bgBackdrop!!
            val effect = refractEffect!!
            @Suppress("UNUSED_VARIABLE")
            val version = backdrop.frameVersion
            if (layerCacheState[0] != version || layerCacheState[1] != w || layerCacheState[2] != h) {
                waterLayer.record(size = IntSize(w, h)) {
                    drawLayer(backdrop.layer)
                }
                layerCacheState[0] = version
                layerCacheState[1] = w
                layerCacheState[2] = h
            }
            val builder = RuntimeShaderBuilder(effect)
            val composeEffect = try {
                builder.uniform("u_resolution", size.width, size.height)
                builder.uniform("u_center", center.x, center.y)
                builder.uniform("u_rippleColor", rippleColor.red, rippleColor.green, rippleColor.blue)
                builder.uniform("u_isDark", if (isDark) 1f else 0f)
                builder.uniform("u_time", timeSec)
                builder.uniform("u_energy", energy)
                builder.uniform("u_highEnergy", highEnergy)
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
                ImageFilter.makeRuntimeShader(
                    runtimeShaderBuilder = builder,
                    shaderName = "u_bg",
                    input = null,
                ).asComposeRenderEffect()
            } finally {
                builder.close()
            }
            waterLayer.renderEffect = composeEffect
            drawLayer(waterLayer)
        } else {
            overlayBuilder.uniform("u_center", center.x, center.y)
            overlayBuilder.uniform("u_rippleColor", rippleColor.red, rippleColor.green, rippleColor.blue)
            overlayBuilder.uniform("u_isDark", if (isDark) 1f else 0f)
            overlayBuilder.uniform("u_time", timeSec)
            overlayBuilder.uniform("u_energy", energy)
            overlayBuilder.uniform("u_highEnergy", highEnergy)
            for (i in 0 until MAX_WATER_RIPPLES) {
                val p = i * 4
                overlayBuilder.uniform(
                    DESKTOP_RIPPLE_UNIFORM_NAMES[i],
                    ringParams[p],
                    ringParams[p + 1],
                    ringParams[p + 2],
                    ringParams[p + 3],
                )
            }
            val shader = overlayBuilder.makeShader()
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

actual fun readPlatformRztUserAgent(): String? =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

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
