package com.platter.music.platform

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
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
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.composed
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.request.ImageRequest
import com.platter.music.ui.auth.extractTokenFromOAuthRedirect
import com.platter.music.ui.components.DISC_RING_MID_FRAC
import com.platter.music.ui.components.DISC_RING_WIDTH_FRAC
import com.platter.music.ui.components.DiscMedalStyle
import com.platter.music.ui.components.FallbackLivingLightAuroraCanvas
import com.platter.music.ui.components.FallbackOrbitalSatinRimCanvas
import com.platter.music.ui.components.LIVING_LIGHT_AURORA_AGSL_SHADER
import com.platter.music.ui.components.SATIN_DUAL_RIM_AGSL_SHADER
import com.platter.music.ui.components.VINYL_DISC_AGSL_SHADER
import com.platter.music.ui.components.VINYL_DISC_REFRACT_AGSL_SHADER
import com.platter.music.ui.components.VINYL_SPINDLE_AGSL_SHADER
import com.platter.music.ui.components.computeAuroraHighlightColor
import com.platter.music.ui.components.drawFallbackVinylDisc
import com.platter.music.ui.components.drawFallbackVinylSpindle
import com.platter.music.ui.components.smoothExp
import com.platter.music.ui.player.FallbackMoodBackdropCanvas
import com.platter.music.ui.player.MOOD_OVERLAY_AGSL_SHADER
import com.platter.music.ui.player.RAINDROP_FX_COMPOSE_AGSL_SHADER
import com.platter.music.ui.player.RaindropFxOptions
import com.platter.music.ui.player.RaindropFxSimulator
import com.platter.music.ui.player.bakeRaindropFxNormalPixels
import com.platter.music.ui.theme.LIQUID_GLASS_AGSL_SHADER
import com.platter.music.ui.theme.LiquidGlassBackdrop
import com.platter.music.ui.theme.LocalGlassBgBackdrop
import com.platter.music.ui.theme.LocalGlassDiscBackdrop
import com.platter.music.ui.theme.LocalModerateGlass
import com.platter.music.ui.theme.LocalPlatterLiveAccentProvider
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.resolveLiquidGlassCornerRadii
import com.platter.music.ui.holiday.HOLIDAY_BLIZZARD_STORM_AGSL
import com.platter.music.ui.holiday.HOLIDAY_BUTTON_ICE_AGSL
import com.platter.music.ui.holiday.HOLIDAY_CRYSTAL_VINYL_AGSL
import com.platter.music.ui.holiday.HOLIDAY_DISC_FROST_AGSL
import com.platter.music.ui.holiday.HOLIDAY_FROST_VIGNETTE_AGSL
import com.platter.music.ui.holiday.HOLIDAY_RECAP_AURORA_AGSL
import com.platter.music.ui.holiday.nextHolidayFrostSeed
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
import org.jetbrains.skia.Matrix33
import org.jetbrains.skia.Paint as SkiaPaint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.Rect as SkiaRect
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Shader as SkiaShader
import org.jetbrains.skia.Surface as SkiaSurface
import org.jetbrains.skiko.GraphicsApi
import org.jetbrains.skiko.SkiaLayer
import java.awt.BorderLayout
import java.awt.Container
import java.awt.Window as AwtWindow
import java.io.File
import javax.swing.JPanel
import javax.swing.SwingUtilities
import kotlin.math.PI
import kotlin.math.roundToInt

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

actual fun usesLiveAmbientCoverBlur(): Boolean = supportsAmbientImageBlur()

actual fun Modifier.platformAmbientBlur(radius: Dp): Modifier =
    if (desktopSoftwareRenderDetected) this else this.blur(radius)

actual fun ImageRequest.Builder.platformDisableRgb565(): ImageRequest.Builder = this

actual fun ImageRequest.Builder.platformAmbientCoverBlur(radiusPx: Int): ImageRequest.Builder = this

internal object DesktopShaderCache {
    @Volatile
    var hasShaderCompileFailure: Boolean = false
        private set

    val liquidGlassEffect: RuntimeEffect? by lazy { compileShader("liquid_glass", LIQUID_GLASS_AGSL_SHADER) }
    val vinylDiscEffect: RuntimeEffect? by lazy { compileShader("vinyl_disc", VINYL_DISC_AGSL_SHADER) }
    val vinylDiscRefractEffect: RuntimeEffect? by lazy { compileShader("vinyl_disc_refract", VINYL_DISC_REFRACT_AGSL_SHADER) }
    val vinylSpindleEffect: RuntimeEffect? by lazy { compileShader("vinyl_spindle", VINYL_SPINDLE_AGSL_SHADER) }
    val livingLightAuroraEffect: RuntimeEffect? by lazy { compileShader("living_light_aurora", LIVING_LIGHT_AURORA_AGSL_SHADER) }
    val orbitalSatinRimEffect: RuntimeEffect? by lazy { compileShader("orbital_satin_rim", SATIN_DUAL_RIM_AGSL_SHADER) }
    val holidayFrostVignetteEffect: RuntimeEffect? by lazy { compileShader("holiday_frost_vignette", HOLIDAY_FROST_VIGNETTE_AGSL) }
    val holidayButtonIceEffect: RuntimeEffect? by lazy { compileShader("holiday_button_ice", HOLIDAY_BUTTON_ICE_AGSL) }
    val holidayBlizzardEffect: RuntimeEffect? by lazy { compileShader("holiday_blizzard", HOLIDAY_BLIZZARD_STORM_AGSL) }
    val holidayRecapAuroraEffect: RuntimeEffect? by lazy { compileShader("holiday_recap_aurora", HOLIDAY_RECAP_AURORA_AGSL) }
    val holidayCrystalVinylEffect: RuntimeEffect? by lazy { compileShader("holiday_crystal_vinyl", HOLIDAY_CRYSTAL_VINYL_AGSL) }
    val holidayDiscFrostEffect: RuntimeEffect? by lazy { compileShader("holiday_disc_frost", HOLIDAY_DISC_FROST_AGSL) }
    val moodBackdropEffect: RuntimeEffect? by lazy { compileShader("mood_backdrop", MOOD_OVERLAY_AGSL_SHADER) }
    val raindropFxComposeEffect: RuntimeEffect? by lazy { compileShader("raindrop_fx_compose", RAINDROP_FX_COMPOSE_AGSL_SHADER) }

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
    var darkMix: Float = -1f,
    var refractionFactor: Float = -1f,
    var dispersion: Float = -1f,
    var glareFactor: Float = -1f,
    var fresnelFactor: Float = -1f,
    var glareAngleRad: Float = -1f,
    var darkEdgeFactor: Float = -1f,
    var effect: androidx.compose.ui.graphics.RenderEffect? = null,
    var lastRecordNanos: Long = 0L,
    val directPaint: SkiaPaint = SkiaPaint().apply { isAntiAlias = true },
    var cachedStaticImage: SkiaImage? = null,
    var cachedStaticShader: SkiaShader? = null,
    var cachedStaticDx: Float = Float.NaN,
    var cachedStaticDy: Float = Float.NaN,
    var cachedStaticSrcW: Float = Float.NaN,
    var cachedStaticSrcH: Float = Float.NaN,
    var cachedStaticBuilder: RuntimeShaderBuilder? = null,
    var cachedStaticEffectRef: RuntimeEffect? = null,
)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.ensureDesktopSharedBlurredBackdrop(
    backdrop: LiquidGlassBackdrop,
    blurPx: Float,
    minIntervalMs: Long,
): Boolean {
    val srcW = backdrop.layer.size.width
    val srcH = backdrop.layer.size.height
    if (srcW <= 1 || srcH <= 1 || blurPx <= 0.5f) return false

    val blurScale = 0.36f
    val bucketBlurPx = if (blurPx in 6.dp.toPx()..18.dp.toPx()) 12.dp.toPx() else blurPx
    val bw = (srcW * blurScale).roundToInt().coerceAtLeast(2)
    val bh = (srcH * blurScale).roundToInt().coerceAtLeast(2)
    val sx = bw.toFloat() / srcW.toFloat()
    val sy = bh.toFloat() / srcH.toFloat()
    val scaledBlurPx = (bucketBlurPx * blurScale).coerceAtLeast(1f)

    if (backdrop.cachedBlurComposeEffect == null ||
        kotlin.math.abs(backdrop.cachedBlurRadiusPx - bucketBlurPx) > maxOf(backdrop.cachedBlurRadiusPx, bucketBlurPx) * 0.45f
    ) {
        backdrop.cachedBlurComposeEffect = runCatching {
            ImageFilter.makeBlur(scaledBlurPx, scaledBlurPx, FilterTileMode.CLAMP, null, null).asComposeRenderEffect()
        }.getOrNull() ?: return false
        backdrop.cachedBlurRadiusPx = bucketBlurPx
    }
    if (backdrop.blurredLayer.renderEffect !== backdrop.cachedBlurComposeEffect) {
        backdrop.blurredLayer.renderEffect = backdrop.cachedBlurComposeEffect
    }

    val version = backdrop.frameVersion
    val nowNs = if (minIntervalMs > 0L) System.nanoTime() else 0L
    val neverRecorded = backdrop.blurredVersion < 0
    val sizeChanged = backdrop.blurredWidth != bw ||
        backdrop.blurredHeight != bh ||
        backdrop.blurredSourceWidth != srcW ||
        backdrop.blurredSourceHeight != srcH
    val radiusChanged = kotlin.math.abs(backdrop.blurredRadiusPx - bucketBlurPx) > maxOf(backdrop.blurredRadiusPx, bucketBlurPx) * 0.45f
    val versionChanged = backdrop.blurredVersion != version
    val intervalElapsed = neverRecorded ||
        minIntervalMs <= 0L ||
        backdrop.lastBlurRecordNanos == 0L ||
        (nowNs - backdrop.lastBlurRecordNanos) >= minIntervalMs * 1_000_000L

    if (neverRecorded || sizeChanged || radiusChanged || (versionChanged && intervalElapsed)) {
        backdrop.blurredLayer.record(size = IntSize(bw, bh)) {
            scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                drawLayer(backdrop.layer)
            }
        }
        backdrop.blurredWidth = bw
        backdrop.blurredHeight = bh
        backdrop.blurredSourceWidth = srcW
        backdrop.blurredSourceHeight = srcH
        backdrop.blurredRadiusPx = bucketBlurPx
        backdrop.blurredVersion = version
        backdrop.lastBlurRecordNanos = nowNs
    }
    return true
}

actual fun updatePlatformStaticAmbientBackdrop(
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
    coverAlpha: Float,
    overlayCoverImage: Any?,
    overlayCoverAlpha: Float,
    topGradAlpha: Float,
    midGradAlpha: Float,
    lowGradAlpha: Float,
) {
    if (sourceWidthPx <= 1f || sourceHeightPx <= 1f) return
    val bw = 160
    val bh = (bw * sourceHeightPx / sourceWidthPx).roundToInt().coerceIn(64, 400)
    val surface = SkiaSurface.makeRasterN32Premul(bw, bh)
    try {
        val canvas = surface.canvas
        canvas.clear(backgroundColor.toArgb())

        fun drawScaledBlurCover(imgAny: Any?, alphaVal: Float) {
            val skiaBmp = (imgAny as? coil3.BitmapImage)?.bitmap ?: return
            if (skiaBmp.width <= 1 || skiaBmp.height <= 1 || alphaVal <= 0.002f) return
            val img = SkiaImage.makeFromBitmap(skiaBmp)
            try {
                val srcW = img.width.toFloat()
                val srcH = img.height.toFloat()
                val cropScale = maxOf(bw / srcW, bh / srcH) * 1.18f
                val drawW = srcW * cropScale
                val drawH = srcH * cropScale
                val left = (bw - drawW) * 0.5f
                val top = (bh - drawH) * 0.5f
                val sigma = (34f * (bw / sourceWidthPx)).coerceIn(2f, 18f)
                val blur = ImageFilter.makeBlur(sigma, sigma, FilterTileMode.CLAMP, null, null)
                val p = SkiaPaint().apply {
                    this.alpha = (alphaVal * 255f).roundToInt().coerceIn(0, 255)
                    imageFilter = blur
                }
                canvas.drawImageRect(
                    img,
                    SkiaRect.makeWH(srcW, srcH),
                    SkiaRect.makeXYWH(left, top, drawW, drawH),
                    SamplingMode.LINEAR,
                    p,
                    false,
                )
                p.close()
                blur.close()
            } finally {
                img.close()
            }
        }

        if (hasTrackBackdrop) {
            drawScaledBlurCover(coverImage, coverAlpha * intensity)
            drawScaledBlurCover(overlayCoverImage, overlayCoverAlpha * intensity)
        }

        val bgLuma = backgroundColor.red * 0.299f + backgroundColor.green * 0.587f + backgroundColor.blue * 0.114f
        val bottomFadeAlpha = 0.60f + 0.22f * ((0.55f - bgLuma) / 0.45f).coerceIn(0f, 1f)
        val gradColors = intArrayOf(
            topColor.copy(alpha = (topGradAlpha * intensity).coerceIn(0f, 1f)).toArgb(),
            midColor.copy(alpha = (midGradAlpha * intensity).coerceIn(0f, 1f)).toArgb(),
            midColor.copy(alpha = (lowGradAlpha * intensity).coerceIn(0f, 1f)).toArgb(),
            backgroundColor.copy(alpha = bottomFadeAlpha).toArgb(),
        )
        val gradShader = SkiaShader.makeLinearGradient(
            0f, 0f, 0f, bh.toFloat(),
            gradColors,
            floatArrayOf(0f, 0.38f, 0.76f, 1f),
        )
        val gradPaint = SkiaPaint().apply { shader = gradShader }
        canvas.drawRect(SkiaRect.makeWH(bw.toFloat(), bh.toFloat()), gradPaint)
        gradPaint.close()
        gradShader.close()

        val snapshot = surface.makeImageSnapshot()
        val pool = backdrop.staticBitmapPool
        val nextSlot = (backdrop.staticBitmapPoolIndex + 1) % pool.size
        val evicted = pool[nextSlot] as? SkiaImage
        pool[nextSlot] = snapshot
        backdrop.staticBitmapPoolIndex = nextSlot
        Snapshot.withoutReadObservation {
            backdrop.staticBitmap = snapshot
            backdrop.staticBitmapWidth = bw
            backdrop.staticBitmapHeight = bh
            backdrop.staticSourceWidth = sourceWidthPx
            backdrop.staticSourceHeight = sourceHeightPx
            backdrop.staticBitmapVersion += 1
        }
        if (evicted != null && evicted !== snapshot) {
            runCatching { evicted.close() }
        }
    } finally {
        surface.close()
    }
}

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
    liveGlassStyleProvider: (() -> Pair<Color, Float>)?,
): Modifier? {
    if (desktopSoftwareRenderDetected) return null
    val effect = DesktopShaderCache.liquidGlassEffect
    if (backdrop == null || effect == null) return null

    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val cornerPx = with(density) { cornerRadius.toPx() }
    val blurPx = with(density) { blurRadius.toPx() }
    val thicknessPx = with(density) { refractionThickness.toPx() }
    val densityValue = density.density
    val baseTintArgb = effectiveTint.toArgb()
    val baseDarkMix = if (isDark) 1f else 0f

    val panelLayer = rememberGraphicsLayer()
    val cachedEffect = remember { CachedDesktopGlassEffect() }
    var panelBasePos by remember { mutableStateOf(Offset.Zero) }
    val latestTranslationOffsetProvider by rememberUpdatedState(translationOffsetProvider)
    val latestRestingRootPositionProvider by rememberUpdatedState(restingRootPositionProvider)
    val latestLiveGlassStyleProvider by rememberUpdatedState(liveGlassStyleProvider)

    DisposableEffect(panelLayer, cachedEffect) {
        onDispose {
            panelLayer.renderEffect = null
            cachedEffect.effect = null
            runCatching { cachedEffect.cachedStaticShader?.close() }
            cachedEffect.cachedStaticShader = null
            cachedEffect.cachedStaticImage = null
            runCatching { cachedEffect.cachedStaticBuilder?.close() }
            cachedEffect.cachedStaticBuilder = null
            cachedEffect.cachedStaticEffectRef = null
            runCatching { cachedEffect.directPaint.close() }
        }
    }

    val posDeadzone = if (blurPx <= 0.5f) 1.5f else 0.5f
    return Modifier
        .onGloballyPositioned { coords ->
            val currentOffset = latestTranslationOffsetProvider?.invoke() ?: Offset.Zero
            val basePos = coords.positionInRoot() - currentOffset
            if (kotlin.math.abs(basePos.x - panelBasePos.x) > posDeadzone || kotlin.math.abs(basePos.y - panelBasePos.y) > posDeadzone) {
                panelBasePos = basePos
            }
        }
        .clip(shape)
        .drawWithContent {
            val w = size.width.toInt()
            val h = size.height.toInt()
            val primaryReady = (backdrop.isReady && backdrop.layer.size.width > 0 && backdrop.layer.size.height > 0) ||
                (blurPx <= 0.5f && backdrop.staticBitmap is SkiaImage)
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

            val liveGlass = latestLiveGlassStyleProvider?.invoke()
            val drawTint = liveGlass?.first ?: effectiveTint
            val drawDarkMix = liveGlass?.second ?: baseDarkMix
            val drawTintArgb = if (liveGlass != null) drawTint.toArgb() else baseTintArgb

            if (activeBackdrop != null && w > 1 && h > 1) {
                val usingFallback = activeBackdrop !== backdrop
                val effectiveBlurPx = if (usingFallback) 0f else blurPx
                val resting = latestRestingRootPositionProvider?.invoke()
                val basePos = if (resting != null && resting.isSpecified) resting else panelBasePos
                val livePos = basePos + (latestTranslationOffsetProvider?.invoke() ?: Offset.Zero)
                val dx = livePos.x - activeBackdrop.rootPosition.x
                val dy = livePos.y - activeBackdrop.rootPosition.y

                val staticImg = activeBackdrop.staticBitmap as? SkiaImage
                if (staticImg != null &&
                    !staticImg.isClosed &&
                    effectiveBlurPx <= 0.5f &&
                    activeBackdrop.staticSourceWidth > 1f &&
                    activeBackdrop.staticSourceHeight > 1f
                ) {
                    @Suppress("UNUSED_VARIABLE")
                    val _ver = activeBackdrop.staticBitmapVersion
                    if (panelLayer.renderEffect != null) {
                        panelLayer.renderEffect = null
                        cachedEffect.effect = null
                    }
                    resolveLiquidGlassCornerRadii(
                        shape = shape,
                        fallbackPx = cornerPx,
                        size = size,
                        density = density,
                        layoutDirection = layoutDirection,
                        out = cachedEffect.liveCornerRadii,
                    )
                    val radii = cachedEffect.liveCornerRadii
                    val matrixDirty = cachedEffect.cachedStaticShader == null ||
                        cachedEffect.cachedStaticImage !== staticImg ||
                        kotlin.math.abs(cachedEffect.cachedStaticDx - dx) > 0.25f ||
                        kotlin.math.abs(cachedEffect.cachedStaticDy - dy) > 0.25f ||
                        cachedEffect.cachedStaticSrcW != activeBackdrop.staticSourceWidth ||
                        cachedEffect.cachedStaticSrcH != activeBackdrop.staticSourceHeight
                    if (matrixDirty) {
                        runCatching { cachedEffect.cachedStaticShader?.close() }
                        val sx = activeBackdrop.staticSourceWidth / activeBackdrop.staticBitmapWidth.toFloat()
                        val sy = activeBackdrop.staticSourceHeight / activeBackdrop.staticBitmapHeight.toFloat()
                        val mat = Matrix33.makeTranslate(-dx, -dy).makeConcat(Matrix33.makeScale(sx, sy))
                        cachedEffect.cachedStaticShader = staticImg.makeShader(
                            FilterTileMode.CLAMP,
                            FilterTileMode.CLAMP,
                            SamplingMode.LINEAR,
                            mat,
                        )
                        cachedEffect.cachedStaticImage = staticImg
                        cachedEffect.cachedStaticDx = dx
                        cachedEffect.cachedStaticDy = dy
                        cachedEffect.cachedStaticSrcW = activeBackdrop.staticSourceWidth
                        cachedEffect.cachedStaticSrcH = activeBackdrop.staticSourceHeight
                    }
                    val bgShader = cachedEffect.cachedStaticShader
                    if (bgShader != null) {
                        val builder = if (cachedEffect.cachedStaticEffectRef === effect && cachedEffect.cachedStaticBuilder != null) {
                            cachedEffect.cachedStaticBuilder!!
                        } else {
                            runCatching { cachedEffect.cachedStaticBuilder?.close() }
                            RuntimeShaderBuilder(effect).also {
                                cachedEffect.cachedStaticBuilder = it
                                cachedEffect.cachedStaticEffectRef = effect
                            }
                        }
                        var glassShader: SkiaShader? = null
                        try {
                            builder.child("u_bg", bgShader)
                            builder.uniform("u_resolution", size.width, size.height)
                            builder.uniform("u_cornerRadii", radii[0], radii[1], radii[2], radii[3])
                            builder.uniform("u_density", densityValue)
                            builder.uniform(
                                "u_tint",
                                drawTint.red,
                                drawTint.green,
                                drawTint.blue,
                                drawTint.alpha,
                            )
                            builder.uniform("u_refThickness", thicknessPx)
                            builder.uniform("u_refFactor", refractionFactor)
                            builder.uniform("u_refDispersion", dispersion)
                            builder.uniform("u_fresnelFactor", fresnelFactor)
                            builder.uniform("u_glareFactor", glareFactor)
                            builder.uniform("u_glareAngle", glareAngleRad)
                            builder.uniform("u_darkEdgeFactor", darkEdgeFactor)
                            builder.uniform("u_isDark", drawDarkMix)
                            glassShader = builder.makeShader()
                            cachedEffect.directPaint.shader = glassShader
                            drawIntoCanvas { canvas ->
                                canvas.nativeCanvas.drawRect(SkiaRect.makeWH(size.width, size.height), cachedEffect.directPaint)
                            }
                            cachedEffect.directPaint.shader = null
                        } finally {
                            glassShader?.close()
                        }
                    } else {
                        drawRect(color = drawTint)
                    }
                    drawContent()
                    return@drawWithContent
                }

                val usedSharedBlur = if (effectiveBlurPx > 0.5f) {
                    ensureDesktopSharedBlurredBackdrop(
                        backdrop = activeBackdrop,
                        blurPx = effectiveBlurPx,
                        minIntervalMs = backdropMinIntervalMs,
                    )
                } else {
                    false
                }
                val backdropVersion = if (usedSharedBlur) activeBackdrop.blurredVersion else activeBackdrop.frameVersion
                val nowNs = if (!usedSharedBlur && backdropMinIntervalMs > 0L) System.nanoTime() else 0L
                val geometryOrSizeChanged = cachedEffect.lastBackdropRef !== activeBackdrop ||
                    cachedEffect.lastRecordedW != w ||
                    cachedEffect.lastRecordedH != h ||
                    kotlin.math.abs(dx - cachedEffect.lastDx) > 0.25f ||
                    kotlin.math.abs(dy - cachedEffect.lastDy) > 0.25f
                val versionChanged = cachedEffect.lastBackdropVersion != backdropVersion
                val intervalElapsed = usedSharedBlur ||
                    backdropMinIntervalMs <= 0L ||
                    cachedEffect.lastRecordNanos == 0L ||
                    (nowNs - cachedEffect.lastRecordNanos) >= backdropMinIntervalMs * 1_000_000L

                if (geometryOrSizeChanged || (versionChanged && intervalElapsed)) {
                    if (usedSharedBlur && activeBackdrop.blurredSourceWidth > 0 && activeBackdrop.blurredSourceHeight > 0) {
                        val sx = activeBackdrop.blurredWidth.toFloat() / activeBackdrop.blurredSourceWidth.toFloat()
                        val sy = activeBackdrop.blurredHeight.toFloat() / activeBackdrop.blurredSourceHeight.toFloat()
                        panelLayer.record(size = IntSize(w, h)) {
                            translate(left = -dx, top = -dy) {
                                scale(scaleX = 1f / sx, scaleY = 1f / sy, pivot = Offset.Zero) {
                                    drawLayer(activeBackdrop.blurredLayer)
                                }
                            }
                        }
                    } else {
                        panelLayer.record(size = IntSize(w, h)) {
                            translate(left = -dx, top = -dy) {
                                drawLayer(activeBackdrop.layer)
                            }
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
                    cachedEffect.tintArgb != drawTintArgb ||
                    cachedEffect.thicknessPx != thicknessPx ||
                    cachedEffect.blurPx != effectiveBlurPx ||
                    kotlin.math.abs(cachedEffect.darkMix - drawDarkMix) > 0.02f ||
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
                                drawTint.red,
                                drawTint.green,
                                drawTint.blue,
                                drawTint.alpha,
                            )
                            builder.uniform("u_refThickness", thicknessPx)
                            builder.uniform("u_refFactor", refractionFactor)
                            builder.uniform("u_refDispersion", dispersion)
                            builder.uniform("u_fresnelFactor", fresnelFactor)
                            builder.uniform("u_glareFactor", glareFactor)
                            builder.uniform("u_glareAngle", glareAngleRad)
                            builder.uniform("u_darkEdgeFactor", darkEdgeFactor)
                            builder.uniform("u_isDark", drawDarkMix)
                            blurFilter = if (effectiveBlurPx > 0.5f && !usedSharedBlur) {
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
                    cachedEffect.tintArgb = drawTintArgb
                    cachedEffect.thicknessPx = thicknessPx
                    cachedEffect.blurPx = effectiveBlurPx
                    cachedEffect.darkMix = drawDarkMix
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
                drawRect(color = drawTint)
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
        DiscMedalStyle.GOLD -> "textures/ring_gold.png"
        DiscMedalStyle.SILVER -> "textures/ring_silver.png"
        DiscMedalStyle.DIAMOND -> "textures/ring_diamond.png"
    }

    fun ringNormalPath(style: DiscMedalStyle?): String =
        if (style == DiscMedalStyle.DIAMOND) "textures/ring_diamond_normal.png" else "textures/ring_normal.png"

    val hasFullShaders: Boolean
        get() = listOf(
            "textures/vinyl_albedo.png",
            "textures/vinyl_normal.png",
            "textures/ring_normal.png",
            "textures/ring_diamond_normal.png",
            "textures/ring_gold.png",
            "textures/ring_silver.png",
            "textures/ring_diamond.png",
        ).all { DesktopVinylTextureCache::class.java.classLoader.getResource(it) != null }

    val hasSpindleShaders: Boolean
        get() = DesktopVinylTextureCache::class.java.classLoader.getResource("textures/spindle_albedo.png") != null &&
            DesktopVinylTextureCache::class.java.classLoader.getResource("textures/spindle_normal.png") != null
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
    fixedBackdropOriginInRoot: Offset?,
    shaderSlot: Int,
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
    val discBlurScale = 0.5f
    val blurPx = with(density) { 14.dp.toPx() }
    val cachedBlurEffect = remember(blurPx) {
        if (blurPx > 0.5f) {
            ImageFilter.makeBlur(blurPx * discBlurScale, blurPx * discBlurScale, FilterTileMode.CLAMP, null, null)
                .asComposeRenderEffect()
        } else {
            null
        }
    }
    val blurredDiscLayer = rememberGraphicsLayer()
    val discBackdropLayer = rememberGraphicsLayer()
    LaunchedEffect(blurredDiscLayer, cachedBlurEffect) {
        blurredDiscLayer.renderEffect = cachedBlurEffect
    }
    val cacheInt = remember { intArrayOf(-1, -1, -1) }
    val cachePos = remember { floatArrayOf(Float.NaN, Float.NaN) }
    val lastRecordNanos = remember { longArrayOf(0L) }
    val lastShaderState = remember { floatArrayOf(Float.NaN, Float.NaN, Float.NaN, Float.NaN, Float.NaN, Float.NaN, Float.NaN) }
    val lastShaderColors = remember { intArrayOf(0, 0) }
    val cachedComposeRefractEffect = remember { arrayOf<androidx.compose.ui.graphics.RenderEffect?>(null) }
    var discBasePos by remember { mutableStateOf(Offset.Zero) }
    val latestTranslationX by rememberUpdatedState(translationXProvider)
    val builder = remember(effect) { RuntimeShaderBuilder(effect) }
    val rfBuilder = remember(refractEffect) { refractEffect?.let(::RuntimeShaderBuilder) }
    val skiaPaint = remember { SkiaPaint().apply { isAntiAlias = true } }
    DisposableEffect(skiaPaint, builder, rfBuilder, discBackdropLayer, blurredDiscLayer, cachedBlurEffect) {
        onDispose {
            discBackdropLayer.renderEffect = null
            blurredDiscLayer.renderEffect = null
            cachedComposeRefractEffect[0] = null
            runCatching { skiaPaint.close() }
            runCatching { builder.close() }
            runCatching { rfBuilder?.close() }
        }
    }

    val ringMode = when (medalStyle) {
        DiscMedalStyle.GOLD -> 1f
        DiscMedalStyle.SILVER -> 2f
        DiscMedalStyle.DIAMOND -> 3f
        null -> 0f
    }

    Canvas(
        modifier = modifier.onGloballyPositioned { coords ->
            if (fixedBackdropOriginInRoot == null) {
                val base = coords.positionInRoot() - Offset(latestTranslationX(), 0f)
                if (kotlin.math.abs(base.x - discBasePos.x) > 0.5f || kotlin.math.abs(base.y - discBasePos.y) > 0.5f) {
                    discBasePos = base
                }
            }
        },
    ) {
        val w = size.width.toInt()
        val h = size.height.toInt()
        if (w <= 1 || h <= 1 || platterRadius <= 1f) return@Canvas
        val vAlb = DesktopVinylTextureCache.shader("textures/vinyl_albedo.png") ?: return@Canvas
        val vNorm = DesktopVinylTextureCache.shader("textures/vinyl_normal.png") ?: return@Canvas
        val rNorm = DesktopVinylTextureCache.shader(DesktopVinylTextureCache.ringNormalPath(medalStyle)) ?: return@Canvas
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

        if (canRefract && rfBuilder != null) {
            val backdrop = activeBackdrop!!
            val version = backdrop.frameVersion
            // Sample backdrop at the resting deck origin (never shifted by swipe translationX) so off-screen discs never bake a vertical edge seam.
            val dx = ((fixedBackdropOriginInRoot?.x ?: discBasePos.x) - backdrop.rootPosition.x)
                .coerceIn(0f, (backdrop.layer.size.width - w).coerceAtLeast(0).toFloat())
            val dy = ((fixedBackdropOriginInRoot?.y ?: discBasePos.y) - backdrop.rootPosition.y)
                .coerceIn(0f, (backdrop.layer.size.height - h).coerceAtLeast(0).toFloat())
            val geomChanged = cacheInt[1] != w ||
                cacheInt[2] != h ||
                kotlin.math.abs(dx - cachePos[0]) > 2.5f ||
                kotlin.math.abs(dy - cachePos[1]) > 2.5f
            val nowNs = System.nanoTime()
            val neverRecorded = cacheInt[0] == -1
            val frozen = freezeBackdropProvider?.invoke() == true
            val intervalElapsed = lastRecordNanos[0] == 0L || (nowNs - lastRecordNanos[0]) >= 24_000_000L
            if (neverRecorded || (!frozen && (geomChanged || (cacheInt[0] != version && intervalElapsed)))) {
                val bw = (w * discBlurScale).roundToInt().coerceAtLeast(2)
                val bh = (h * discBlurScale).roundToInt().coerceAtLeast(2)
                val sx = bw.toFloat() / w.toFloat()
                val sy = bh.toFloat() / h.toFloat()
                blurredDiscLayer.record(size = IntSize(bw, bh)) {
                    scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                        translate(left = -dx, top = -dy) {
                            drawLayer(backdrop.layer)
                        }
                    }
                }
                discBackdropLayer.record(size = IntSize(w, h)) {
                    scale(scaleX = 1f / sx, scaleY = 1f / sy, pivot = Offset.Zero) {
                        drawLayer(blurredDiscLayer)
                    }
                }
                cacheInt[0] = version
                cacheInt[1] = w
                cacheInt[2] = h
                cachePos[0] = dx
                cachePos[1] = dy
                lastRecordNanos[0] = nowNs
            }
            val envPrimaryArgb = envColor.toArgb()
            val envSecondaryArgb = envSecondaryColor.toArgb()
            val darkFlag = if (isDark) 1f else 0f
            val whiteVal = coverWhiteness.coerceIn(0f, 1f)
            val shaderDirty = cachedComposeRefractEffect[0] == null ||
                geomChanged ||
                kotlin.math.abs(lastShaderState[0] - angleRad) > 0.0005f ||
                kotlin.math.abs(lastShaderState[1] - tilt.x) > 0.002f ||
                kotlin.math.abs(lastShaderState[2] - tilt.y) > 0.002f ||
                lastShaderState[3] != ringMode ||
                lastShaderState[4] != darkFlag ||
                kotlin.math.abs(lastShaderState[5] - whiteVal) > 0.005f ||
                lastShaderState[6] != platterRadius ||
                lastShaderColors[0] != envPrimaryArgb ||
                lastShaderColors[1] != envSecondaryArgb
            if (shaderDirty) {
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
                rfBuilder.uniform("uIsDark", darkFlag)
                rfBuilder.uniform("uEnvPrimary", envColor.red, envColor.green, envColor.blue)
                rfBuilder.uniform("uEnvSecondary", envSecondaryColor.red, envSecondaryColor.green, envSecondaryColor.blue)
                rfBuilder.uniform("uWhiteRainbow", whiteVal)
                val nextEffect = ImageFilter.makeRuntimeShader(
                    runtimeShaderBuilder = rfBuilder,
                    shaderName = "u_bg",
                    input = null,
                ).asComposeRenderEffect()
                lastShaderState[0] = angleRad
                lastShaderState[1] = tilt.x
                lastShaderState[2] = tilt.y
                lastShaderState[3] = ringMode
                lastShaderState[4] = darkFlag
                lastShaderState[5] = whiteVal
                lastShaderState[6] = platterRadius
                lastShaderColors[0] = envPrimaryArgb
                lastShaderColors[1] = envSecondaryArgb
                cachedComposeRefractEffect[0] = nextEffect
                discBackdropLayer.renderEffect = nextEffect
            }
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

@Composable
actual fun PlatformLivingLightAuroraCanvas(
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
) {
    val auroraEffect = DesktopShaderCache.livingLightAuroraEffect
    if (auroraEffect == null || desktopSoftwareRenderDetected) {
        FallbackLivingLightAuroraCanvas(
            frameTickProvider = frameTickProvider,
            timeSecProvider = timeSecProvider,
            bassProvider = bassProvider,
            midProvider = midProvider,
            highProvider = highProvider,
            bassPulseProvider = bassPulseProvider,
            energyProvider = energyProvider,
            intensityProvider = intensityProvider,
            originPxProvider = originPxProvider,
            primaryColorProvider = primaryColorProvider,
            secondaryColorProvider = secondaryColorProvider,
            isDark = isDark,
            coverWhiteness = coverWhiteness,
            modifier = modifier,
        )
        return
    }

    val auroraBuilder = remember(auroraEffect) { RuntimeShaderBuilder(auroraEffect) }
    val auroraLayer = rememberGraphicsLayer()
    remember(auroraLayer) {
        auroraLayer.compositingStrategy = CompositingStrategy.Offscreen
    }
    val skiaPaint = remember { SkiaPaint().apply { isAntiAlias = true } }
    val liveAccentProvider = LocalPlatterLiveAccentProvider.current

    DisposableEffect(skiaPaint, auroraBuilder, auroraLayer) {
        onDispose {
            auroraLayer.renderEffect = null
            runCatching { skiaPaint.close() }
            runCatching { auroraBuilder.close() }
        }
    }

    Canvas(modifier = modifier) {
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTickProvider()
        val intensity = intensityProvider()
        if (intensity <= 0.008f || size.width <= 1f || size.height <= 1f) return@Canvas
        val primaryColor = primaryColorProvider()
        val secondaryColor = secondaryColorProvider()
        val live = liveAccentProvider?.invoke()
        val liveDarkMix = live?.darkMix ?: if (isDark) 1f else 0f
        val liveWhiteness = live?.coverWhiteness ?: coverWhiteness
        val highlightColor = computeAuroraHighlightColor(primaryColor, secondaryColor, liveDarkMix >= 0.5f, liveWhiteness)

        // Quarter-res nebula aurora blurred softly over the full viewport
        val downscale = 0.25f
        val dw = (size.width * downscale).roundToInt().coerceAtLeast(2)
        val dh = (size.height * downscale).roundToInt().coerceAtLeast(2)
        val sx = dw.toFloat() / size.width
        val sy = dh.toFloat() / size.height

        val center = originPxProvider()
        auroraBuilder.uniform("u_resolution", dw.toFloat(), dh.toFloat())
        auroraBuilder.uniform("u_center", center.x * sx, center.y * sy)
        auroraBuilder.uniform("u_primary", primaryColor.red, primaryColor.green, primaryColor.blue)
        auroraBuilder.uniform("u_secondary", secondaryColor.red, secondaryColor.green, secondaryColor.blue)
        auroraBuilder.uniform("u_highlight", highlightColor.red, highlightColor.green, highlightColor.blue)
        auroraBuilder.uniform("u_time", timeSecProvider())
        auroraBuilder.uniform("u_bass", bassProvider())
        auroraBuilder.uniform("u_mid", midProvider())
        auroraBuilder.uniform("u_high", highProvider())
        auroraBuilder.uniform("u_bassPulse", bassPulseProvider())
        auroraBuilder.uniform("u_energy", energyProvider())
        auroraBuilder.uniform("u_isDark", liveDarkMix)
        auroraBuilder.uniform("u_coverWhiteness", liveWhiteness)
        auroraBuilder.uniform("u_intensity", intensity)

        val shader = auroraBuilder.makeShader()
        try {
            skiaPaint.shader = shader
            auroraLayer.record(size = IntSize(dw, dh)) {
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawRect(org.jetbrains.skia.Rect.makeWH(dw.toFloat(), dh.toFloat()), skiaPaint)
                }
            }
            scale(scaleX = 1f / sx, scaleY = 1f / sy, pivot = Offset.Zero) {
                drawLayer(auroraLayer)
            }
        } finally {
            skiaPaint.shader = null
            shader.close()
        }
    }
}

@Composable
actual fun PlatformOrbitalSatinRimCanvas(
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
) {
    val effect = DesktopShaderCache.orbitalSatinRimEffect
    if (effect == null || desktopSoftwareRenderDetected) {
        FallbackOrbitalSatinRimCanvas(
            frameTickProvider = frameTickProvider,
            menuFlipProgressProvider = menuFlipProgressProvider,
            alphaProvider = alphaProvider,
            thetaProvider = thetaProvider,
            bassPulseProvider = bassPulseProvider,
            midPulseProvider = midPulseProvider,
            highPulseProvider = highPulseProvider,
            energyProvider = energyProvider,
            colorsProvider = colorsProvider,
            discDiameterFraction = discDiameterFraction,
            modifier = modifier,
        )
        return
    }
    val builder = remember(effect) { RuntimeShaderBuilder(effect) }
    val skiaPaint = remember { SkiaPaint().apply { isAntiAlias = true } }
    DisposableEffect(builder, skiaPaint) {
        onDispose {
            runCatching { skiaPaint.close() }
            runCatching { builder.close() }
        }
    }
    Canvas(modifier = modifier) {
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTickProvider()
        if (menuFlipProgressProvider().coerceIn(0f, 1f) >= 0.5f) return@Canvas
        val alpha = alphaProvider().coerceIn(0f, 1f)
        if (alpha <= 0.006f || size.width <= 1f || size.height <= 1f) return@Canvas
        val (pri, sec, hi) = colorsProvider()
        val discR = minOf(size.width, size.height) * discDiameterFraction * 0.475f
        builder.uniform("u_center", size.width * 0.5f, size.height * 0.5f)
        builder.uniform("u_discR", discR)
        builder.uniform("u_theta", thetaProvider())
        builder.uniform("u_bassP", bassPulseProvider())
        builder.uniform("u_midP", midPulseProvider())
        builder.uniform("u_highP", highPulseProvider())
        builder.uniform("u_energy", energyProvider())
        builder.uniform("u_alpha", alpha)
        builder.uniform("u_pri", pri.red, pri.green, pri.blue)
        builder.uniform("u_sec", sec.red, sec.green, sec.blue)
        builder.uniform("u_hi", hi.red, hi.green, hi.blue)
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

private fun splitGraphemes(text: String): List<String> {
    if (text.isEmpty()) return emptyList()
    val bi = java.text.BreakIterator.getCharacterInstance()
    bi.setText(text)
    val out = ArrayList<String>(text.length)
    var start = bi.first()
    var end = bi.next()
    while (end != java.text.BreakIterator.DONE) {
        out += text.substring(start, end)
        start = end
        end = bi.next()
    }
    return out
}

@Composable
actual fun PlatformEngravedRingText(
    unitText: String,
    inkColor: Color,
    reliefColor: Color,
    isDark: Boolean,
    isDiamond: Boolean,
    platterCenter: Offset,
    platterRadius: Float,
    platterAngleProvider: () -> Float,
    modifier: Modifier,
) {
    val textMeasurer = rememberTextMeasurer(cacheSize = 128)
    val engravingLayer = rememberGraphicsLayer()
    remember(engravingLayer) {
        engravingLayer.compositingStrategy = CompositingStrategy.Offscreen
    }

    androidx.compose.runtime.key(unitText, inkColor.toArgb(), reliefColor.toArgb(), isDark, isDiamond) {
        Spacer(
            modifier = modifier.drawWithCache {
                val ringRadius = platterRadius * DISC_RING_MID_FRAC
                val ringThicknessPx = platterRadius * DISC_RING_WIDTH_FRAC
                val circumference = (2.0 * kotlin.math.PI * ringRadius).toFloat().coerceAtLeast(1f)
                val minFontPx = minOf(4.dp.toPx(), ringThicknessPx * 0.36f)
                val maxFontPx = minOf(9.5.dp.toPx(), ringThicknessPx * 0.56f)
                var fontPx = minOf(platterRadius * 0.023f, maxFontPx).coerceAtLeast(minFontPx)
                val baseSpacing = fontPx * (if (isDiamond) 0.14f else 0.11f)
                val cycleGraphemes = splitGraphemes("$unitText ★ ")

                data class GlyphLayouts(
                    val fill: TextLayoutResult,
                    val relief: TextLayoutResult,
                )

                fun measureUnique(px: Float): Map<String, GlyphLayouts> {
                    val inkStyle = TextStyle(
                        color = inkColor,
                        fontSize = px.toSp(),
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.sp,
                    )
                    val reliefStyle = inkStyle.copy(color = reliefColor)
                    val map = HashMap<String, GlyphLayouts>(cycleGraphemes.size)
                    for (g in cycleGraphemes) {
                        if (!map.containsKey(g)) {
                            map[g] = GlyphLayouts(
                                fill = textMeasurer.measure(g, inkStyle),
                                relief = textMeasurer.measure(g, reliefStyle),
                            )
                        }
                    }
                    return map
                }

                var glyphs = measureUnique(fontPx)
                var singleCycleRawW = cycleGraphemes.sumOf { glyphs[it]!!.fill.size.width.toDouble() }.toFloat()
                var singleCycleTotalW = singleCycleRawW + baseSpacing * cycleGraphemes.size
                if (singleCycleTotalW > circumference * 0.90f && singleCycleTotalW > 1f) {
                    fontPx = (fontPx * (circumference * 0.86f / singleCycleTotalW)).coerceAtLeast(minFontPx)
                    glyphs = measureUnique(fontPx)
                    singleCycleRawW = cycleGraphemes.sumOf { glyphs[it]!!.fill.size.width.toDouble() }.toFloat()
                    singleCycleTotalW = singleCycleRawW + (fontPx * 0.10f) * cycleGraphemes.size
                }

                val repeatCount = if (singleCycleTotalW > 1f) {
                    kotlin.math.floor((circumference / singleCycleTotalW).toDouble()).toInt().coerceAtLeast(1)
                } else {
                    1
                }
                val totalGlyphs = cycleGraphemes.size * repeatCount
                val totalGlyphW = singleCycleRawW * repeatCount
                val exactSpacing = ((circumference - totalGlyphW) / totalGlyphs.coerceAtLeast(1)).coerceAtLeast(0.4f)

                val placements = ArrayList<Pair<GlyphLayouts, Float>>(totalGlyphs)
                var cursor = 0f
                repeat(repeatCount) {
                    for (g in cycleGraphemes) {
                        val layouts = glyphs[g]!!
                        val w = layouts.fill.size.width.toFloat()
                        if (cursor + w > circumference + 2f) break
                        val centerArc = cursor + w * 0.5f
                        val thetaDeg = -90f + (centerArc / circumference) * 360f
                        placements.add(layouts to thetaDeg)
                        cursor += w + exactSpacing
                    }
                }

                // Anchor vertical position on reference Cyrillic/Latin baseline so fallback symbols align evenly.
                val refGlyph = textMeasurer.measure(
                    "А",
                    TextStyle(fontSize = fontPx.toSp(), fontWeight = FontWeight.Bold),
                )
                val refTopFromBaseline = refGlyph.size.height * 0.5f - refGlyph.firstBaseline

                val lw = size.width.toInt().coerceAtLeast(1)
                val lh = size.height.toInt().coerceAtLeast(1)
                val outerR = (ringRadius + ringThicknessPx * 0.65f + fontPx).coerceAtMost(platterRadius)
                val boxSide = kotlin.math.ceil(outerR * 2f + 8f).toInt().coerceAtLeast(4)
                val half = boxSide * 0.5f
                if (lw > 1 && lh > 1 && platterRadius > 1f) {
                    val debossDir = if (isDark) -1f else 1f
                    val debossX = fontPx * 0.032f * debossDir
                    val debossY = fontPx * 0.038f * debossDir
                    engravingLayer.record(size = IntSize(boxSide, boxSide)) {
                        for ((layouts, thetaDeg) in placements) {
                            val thetaRad = Math.toRadians(thetaDeg.toDouble())
                            val gx = half + kotlin.math.cos(thetaRad).toFloat() * ringRadius
                            val gy = half + kotlin.math.sin(thetaRad).toFloat() * ringRadius
                            val glyphHalfW = layouts.fill.size.width * 0.5f
                            val glyphOffsetY = layouts.fill.firstBaseline + refTopFromBaseline
                            val rx = gx + debossX
                            val ry = gy + debossY
                            rotate(degrees = thetaDeg + 90f, pivot = Offset(rx, ry)) {
                                drawText(
                                    layouts.relief,
                                    topLeft = Offset(rx - glyphHalfW, ry - glyphOffsetY),
                                )
                            }
                            rotate(degrees = thetaDeg + 90f, pivot = Offset(gx, gy)) {
                                drawText(
                                    layouts.fill,
                                    topLeft = Offset(gx - glyphHalfW, gy - glyphOffsetY),
                                )
                            }
                        }
                    }
                }

                onDrawBehind {
                    if (lw > 1 && lh > 1 && platterRadius > 1f) {
                        rotate(degrees = platterAngleProvider(), pivot = platterCenter) {
                            translate(left = platterCenter.x - half, top = platterCenter.y - half) {
                                drawLayer(engravingLayer)
                            }
                        }
                    }
                }
            },
        )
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

@Composable
actual fun PlatformVerticalScrollbar(
    listState: LazyListState,
    modifier: Modifier,
) {
    VerticalScrollbar(
        adapter = rememberScrollbarAdapter(listState),
        modifier = modifier,
    )
}

@Composable
actual fun PlatformVerticalScrollbar(
    scrollState: ScrollState,
    modifier: Modifier,
) {
    VerticalScrollbar(
        adapter = rememberScrollbarAdapter(scrollState),
        modifier = modifier,
    )
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
actual fun Modifier.desktopRightClick(onRightClick: () -> Unit): Modifier =
    this.onPointerEvent(PointerEventType.Press) { event ->
        if (event.buttons.isSecondaryPressed) {
            onRightClick()
            event.changes.forEach { it.consume() }
        }
    }

@Composable
actual fun PlatformHolidayFrostVignette(
    isDark: Boolean,
    timeSecProvider: () -> Float,
    modifier: Modifier,
) {
    val effect = DesktopShaderCache.holidayFrostVignetteEffect
    val builder = remember(effect) { effect?.let(::RuntimeShaderBuilder) }
    val skiaPaint = remember { SkiaPaint().apply { isAntiAlias = true } }
    val vignetteLayer = if (builder != null && !desktopSoftwareRenderDetected) rememberGraphicsLayer() else null
    remember(vignetteLayer) {
        vignetteLayer?.compositingStrategy = CompositingStrategy.Offscreen
    }
    val cacheKey = remember { IntArray(6) { -1 } }
    val lastColorBakeNs = remember { longArrayOf(0L) }
    val liveAccentProvider = LocalPlatterLiveAccentProvider.current
    val fallbackScheme = MaterialTheme.colorScheme
    DisposableEffect(builder, skiaPaint) {
        onDispose {
            runCatching { skiaPaint.close() }
            runCatching { builder?.close() }
        }
    }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f) return@Canvas
        val live = liveAccentProvider?.invoke()
        val darkMix = live?.darkMix ?: if (isDark) 1f else 0f
        val envPri = live?.primary ?: fallbackScheme.primary
        val envSec = live?.secondary ?: fallbackScheme.secondary
        val baseFrost = lerp(Color(0xFF28598A), Color(0xFFC5EBFF), darkMix)
        val envFrost = lerp(
            lerp(envPri, Color(0xFF1F3852), 0.22f),
            lerp(envPri, Color.White, 0.28f),
            darkMix,
        )
        val frostColor = lerp(baseFrost, envFrost, 0.62f)
        if (builder != null && !desktopSoftwareRenderDetected && vignetteLayer != null) {
            val scaleFactor = 0.4f
            val bw = (w * scaleFactor).roundToInt().coerceAtLeast(2)
            val bh = (h * scaleFactor).roundToInt().coerceAtLeast(2)
            val tVal = timeSecProvider()
            val darkQ = (darkMix * 15f).roundToInt()
            val priQ = com.platter.music.ui.holiday.quantizeRgb4(envPri)
            val secQ = com.platter.music.ui.holiday.quantizeRgb4(envSec)
            val timeQ = (tVal * 10f).roundToInt()
            val layoutChanged = cacheKey[0] != bw || cacheKey[1] != bh || cacheKey[2] != darkQ || cacheKey[5] != timeQ
            val colorChanged = cacheKey[3] != priQ || cacheKey[4] != secQ
            val nowNs = if (!layoutChanged && colorChanged) System.nanoTime() else 0L
            if (layoutChanged || (colorChanged && (lastColorBakeNs[0] == 0L || (nowNs - lastColorBakeNs[0]) >= 120_000_000L))) {
                val baseWarm = lerp(Color(0xFF5A9AD0), Color(0xFFE6F4FF), darkMix)
                val envWarm = lerp(envSec, lerp(envSec, Color.White, 0.24f), darkMix)
                val warmTint = lerp(baseWarm, envWarm, 0.68f)
                builder.uniform("u_resolution", bw.toFloat(), bh.toFloat())
                builder.uniform("u_time", tVal)
                builder.uniform("u_frostColor", frostColor.red, frostColor.green, frostColor.blue)
                builder.uniform("u_warmTint", warmTint.red, warmTint.green, warmTint.blue)
                builder.uniform("u_strength", 0.96f + (0.88f - 0.96f) * darkMix)
                builder.uniform("u_warmMix", 0.44f)
                val shader = builder.makeShader()
                try {
                    skiaPaint.shader = shader
                    vignetteLayer.record(size = IntSize(bw, bh)) {
                        drawIntoCanvas { canvas ->
                            canvas.nativeCanvas.drawRect(SkiaRect.makeWH(bw.toFloat(), bh.toFloat()), skiaPaint)
                        }
                    }
                } finally {
                    skiaPaint.shader = null
                    shader.close()
                }
                cacheKey[0] = bw
                cacheKey[1] = bh
                cacheKey[2] = darkQ
                cacheKey[3] = priQ
                cacheKey[4] = secQ
                cacheKey[5] = timeQ
                lastColorBakeNs[0] = if (nowNs != 0L) nowNs else System.nanoTime()
            }
            scale(scaleX = w / bw.toFloat(), scaleY = h / bh.toFloat(), pivot = Offset.Zero) {
                drawLayer(vignetteLayer)
            }
        } else {
            drawRect(
                brush = Brush.radialGradient(
                    0.55f to Color.Transparent,
                    1f to frostColor.copy(alpha = 0.14f),
                    center = Offset(w * 0.5f, h * 0.5f),
                    radius = maxOf(w, h) * 0.78f,
                ),
            )
        }
    }
}

@Composable
actual fun PlatformHolidayBlizzardShader(
    progressProvider: () -> Float,
    originNorm: Offset,
    isDark: Boolean,
    timeSecProvider: () -> Float,
    modifier: Modifier,
) {
    val effect = DesktopShaderCache.holidayBlizzardEffect
    val builder = remember(effect) { effect?.let(::RuntimeShaderBuilder) }
    val skiaPaint = remember { SkiaPaint().apply { isAntiAlias = true } }
    DisposableEffect(builder, skiaPaint) {
        onDispose {
            runCatching { skiaPaint.close() }
            runCatching { builder?.close() }
        }
    }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val p = progressProvider().coerceIn(0f, 1f)
        if (w <= 2f || h <= 2f || p <= 0.001f || p >= 0.999f) return@Canvas
        if (builder != null && !desktopSoftwareRenderDetected) {
            builder.uniform("u_resolution", w, h)
            builder.uniform("u_origin", originNorm.x.coerceIn(0.05f, 0.95f), originNorm.y.coerceIn(0.05f, 0.95f))
            builder.uniform("u_progress", p)
            builder.uniform("u_time", timeSecProvider())
            builder.uniform("u_isDark", if (isDark) 1f else 0f)
            val shader = builder.makeShader()
            skiaPaint.shader = shader
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRect(SkiaRect.makeWH(w, h), skiaPaint)
            }
            skiaPaint.shader = null
            shader.close()
        } else {
            val whiteout = kotlin.math.sin((p * PI)).toFloat().coerceIn(0f, 1f)
            drawRect(color = Color(0xFFEAF6FF).copy(alpha = whiteout * 0.88f))
        }
    }
}

@Composable
actual fun PlatformHolidayAuroraCanvas(
    primaryColor: Color,
    secondaryColor: Color,
    isDark: Boolean,
    timeSecProvider: () -> Float,
    modifier: Modifier,
) {
    val effect = DesktopShaderCache.holidayRecapAuroraEffect
    val builder = remember(effect) { effect?.let(::RuntimeShaderBuilder) }
    val skiaPaint = remember { SkiaPaint().apply { isAntiAlias = true } }
    DisposableEffect(builder, skiaPaint) {
        onDispose {
            runCatching { skiaPaint.close() }
            runCatching { builder?.close() }
        }
    }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f) return@Canvas
        if (builder != null && !desktopSoftwareRenderDetected) {
            builder.uniform("u_resolution", w, h)
            builder.uniform("u_time", timeSecProvider())
            builder.uniform("u_primary", primaryColor.red, primaryColor.green, primaryColor.blue)
            builder.uniform("u_secondary", secondaryColor.red, secondaryColor.green, secondaryColor.blue)
            builder.uniform("u_isDark", if (isDark) 1f else 0f)
            val shader = builder.makeShader()
            skiaPaint.shader = shader
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRect(SkiaRect.makeWH(w, h), skiaPaint)
            }
            skiaPaint.shader = null
            shader.close()
        } else {
            val a = if (isDark) 0.34f else 0.18f
            drawCircle(
                brush = Brush.radialGradient(
                    0f to Color(0xFF28F0C4).copy(alpha = a),
                    1f to Color.Transparent,
                    center = Offset(w * 0.35f, h * 0.28f),
                    radius = maxOf(w, h) * 0.55f,
                ),
                radius = maxOf(w, h) * 0.55f,
                center = Offset(w * 0.35f, h * 0.28f),
            )
        }
    }
}

@Composable
actual fun PlatformCrystalVinylCanvas(
    accent: Color,
    secondary: Color,
    isDark: Boolean,
    timeSecProvider: () -> Float,
    modifier: Modifier,
) {
    val effect = DesktopShaderCache.holidayCrystalVinylEffect
    val builder = remember(effect) { effect?.let(::RuntimeShaderBuilder) }
    val skiaPaint = remember { SkiaPaint().apply { isAntiAlias = true } }
    DisposableEffect(builder, skiaPaint) {
        onDispose {
            runCatching { skiaPaint.close() }
            runCatching { builder?.close() }
        }
    }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f) return@Canvas
        if (builder != null && !desktopSoftwareRenderDetected) {
            builder.uniform("u_resolution", w, h)
            builder.uniform("u_time", timeSecProvider())
            builder.uniform("u_accent", accent.red, accent.green, accent.blue)
            builder.uniform("u_secondary", secondary.red, secondary.green, secondary.blue)
            builder.uniform("u_isDark", if (isDark) 1f else 0f)
            val shader = builder.makeShader()
            skiaPaint.shader = shader
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRect(SkiaRect.makeWH(w, h), skiaPaint)
            }
            skiaPaint.shader = null
            shader.close()
        } else {
            val r = minOf(w, h) * 0.468f
            val c = Offset(w * 0.5f, h * 0.5f)
            drawCircle(color = accent.copy(alpha = 0.14f), radius = r, center = c)
            drawCircle(
                brush = Brush.sweepGradient(listOf(Color.White, accent, secondary, Color.White), center = c),
                radius = r,
                center = c,
                style = Stroke(width = 2.dp.toPx()),
            )
        }
    }
}

@Composable
actual fun Modifier.platformHolidayButtonFrost(
    shape: Shape,
    cornerRadius: Dp,
    elementIsDark: Boolean,
    isStrong: Boolean,
    referenceSizeProvider: (() -> Size)?,
): Modifier {
    val effect = DesktopShaderCache.holidayButtonIceEffect
    val builder = remember(effect) { effect?.let(::RuntimeShaderBuilder) }
    val skiaPaint = remember { SkiaPaint().apply { isAntiAlias = true } }
    val frostLayer = rememberGraphicsLayer()
    val frostKey = remember { FloatArray(10) { Float.NaN } }
    val stableSeed = remember { nextHolidayFrostSeed() }
    val clipOutlinePath = remember { Path() }
    val liveAccentProvider = LocalPlatterLiveAccentProvider.current
    val fallbackScheme = MaterialTheme.colorScheme
    DisposableEffect(builder, skiaPaint) {
        onDispose {
            runCatching { skiaPaint.close() }
            runCatching { builder?.close() }
        }
    }
    return this.drawWithContent {
        drawContent()
        val w = size.width
        val h = size.height
        val minValidPx = 10.dp.toPx()
        if (w < minValidPx || h < minValidPx) return@drawWithContent
        val outline = shape.createOutline(size, layoutDirection, this)
        clipOutlinePath.reset()
        clipOutlinePath.addOutline(outline)

        val refSz = referenceSizeProvider?.invoke()
        val useRef = refSz != null && refSz != Size.Unspecified && refSz.width >= minValidPx && refSz.height >= minValidPx
        val shaderW = if (useRef) refSz!!.width else w
        val shaderH = if (useRef) refSz!!.height else h
        val sx = w / shaderW
        val sy = h / shaderH
        val needScale = useRef && (kotlin.math.abs(sx - 1f) > 0.001f || kotlin.math.abs(sy - 1f) > 0.001f)

        val maxCornerPx = (minOf(shaderW, shaderH) * 0.5f).coerceAtLeast(0.5f)
        val tr: Float
        val br: Float
        val tl: Float
        val bl: Float
        if (needScale) {
            val fb = cornerRadius.toPx().coerceIn(0.5f, maxCornerPx)
            tr = fb; br = fb; tl = fb; bl = fb
        } else {
            when (outline) {
                is Outline.Rounded -> {
                    val rr = outline.roundRect
                    tr = rr.topRightCornerRadius.x.coerceIn(0.5f, maxCornerPx)
                    br = rr.bottomRightCornerRadius.x.coerceIn(0.5f, maxCornerPx)
                    tl = rr.topLeftCornerRadius.x.coerceIn(0.5f, maxCornerPx)
                    bl = rr.bottomLeftCornerRadius.x.coerceIn(0.5f, maxCornerPx)
                }
                is Outline.Rectangle -> {
                    tr = 0.5f; br = 0.5f; tl = 0.5f; bl = 0.5f
                }
                else -> {
                    val fb = cornerRadius.toPx().coerceIn(0.5f, maxCornerPx)
                    tr = fb; br = fb; tl = fb; bl = fb
                }
            }
        }
        val live = liveAccentProvider?.invoke()
        val darkMix = live?.darkMix ?: if (elementIsDark) 1f else 0f
        val envPri = live?.primary ?: fallbackScheme.primary
        val envSec = live?.secondary ?: fallbackScheme.secondary

        clipPath(clipOutlinePath) {
            if (builder != null && !desktopSoftwareRenderDetected) {
                val bandPx = (if (isStrong) 5.8f else 4.8f).dp.toPx().coerceAtMost(minOf(shaderW, shaderH) * 0.36f)
                val darkQ = (darkMix * 16f).roundToInt().toFloat()
                val priQ = com.platter.music.ui.holiday.quantizeRgb4(envPri).toFloat()
                val secQ = com.platter.music.ui.holiday.quantizeRgb4(envSec).toFloat()
                val lw = shaderW.roundToInt().coerceAtLeast(1)
                val lh = shaderH.roundToInt().coerceAtLeast(1)
                val dirty = frostKey[0] != lw.toFloat() ||
                    frostKey[1] != lh.toFloat() ||
                    frostKey[2] != tr ||
                    frostKey[3] != br ||
                    frostKey[4] != tl ||
                    frostKey[5] != bl ||
                    frostKey[6] != darkQ ||
                    frostKey[7] != priQ ||
                    frostKey[8] != secQ ||
                    frostKey[9] != bandPx
                if (dirty) {
                    builder.uniform("u_resolution", shaderW, shaderH)
                    builder.uniform("u_cornerRadii", tr, br, tl, bl)
                    builder.uniform("u_isDark", darkMix)
                    builder.uniform("u_density", density)
                    builder.uniform("u_iceBandPx", bandPx)
                    builder.uniform("u_frostStrength", 0.62f)
                    builder.uniform("u_warmGlow", 0.36f)
                    builder.uniform("u_glacierMix", 0.62f)
                    builder.uniform("u_seed", stableSeed)
                    builder.uniform("u_envPrimary", envPri.red, envPri.green, envPri.blue)
                    builder.uniform("u_envSecondary", envSec.red, envSec.green, envSec.blue)
                    val shader = builder.makeShader()
                    try {
                        skiaPaint.shader = shader
                        frostLayer.record(size = IntSize(lw, lh)) {
                            drawIntoCanvas { canvas ->
                                canvas.nativeCanvas.drawRect(SkiaRect.makeWH(lw.toFloat(), lh.toFloat()), skiaPaint)
                            }
                        }
                    } finally {
                        skiaPaint.shader = null
                        shader.close()
                    }
                    frostKey[0] = lw.toFloat()
                    frostKey[1] = lh.toFloat()
                    frostKey[2] = tr
                    frostKey[3] = br
                    frostKey[4] = tl
                    frostKey[5] = bl
                    frostKey[6] = darkQ
                    frostKey[7] = priQ
                    frostKey[8] = secQ
                    frostKey[9] = bandPx
                }
                if (needScale) {
                    scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                        drawLayer(frostLayer)
                    }
                } else {
                    drawLayer(frostLayer)
                }
            } else {
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to lerp(Color.White, envPri, 0.35f).copy(alpha = 0.28f + (0.16f - 0.28f) * darkMix),
                        0.32f to Color.Transparent,
                    ),
                )
            }
        }
    }
}

@Composable
actual fun PlatformHolidayDiscFrostOverlay(
    platterCenter: Offset,
    platterRadius: Float,
    platterAngleProvider: () -> Float,
    lightTiltProvider: () -> Offset,
    isDark: Boolean,
    modifier: Modifier,
) {
    val effect = DesktopShaderCache.holidayDiscFrostEffect
    val builder = remember(effect) { effect?.let(::RuntimeShaderBuilder) }
    val skiaPaint = remember { SkiaPaint().apply { isAntiAlias = true } }
    val frostLayer = if (builder != null && !desktopSoftwareRenderDetected) rememberGraphicsLayer() else null
    remember(frostLayer) {
        frostLayer?.compositingStrategy = CompositingStrategy.Offscreen
    }
    val cacheKey = remember { IntArray(4) { -1 } }
    val lastColorBakeNs = remember { longArrayOf(0L) }
    val liveAccentProvider = LocalPlatterLiveAccentProvider.current
    val fallbackScheme = MaterialTheme.colorScheme
    DisposableEffect(builder, skiaPaint) {
        onDispose {
            runCatching { skiaPaint.close() }
            runCatching { builder?.close() }
        }
    }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f || platterRadius <= 2f) return@Canvas
        val live = liveAccentProvider?.invoke()
        val darkMix = live?.darkMix ?: if (isDark) 1f else 0f
        val envPri = live?.primary ?: fallbackScheme.primary
        val envSec = live?.secondary ?: fallbackScheme.secondary
        if (builder != null && !desktopSoftwareRenderDetected && frostLayer != null) {
            val side = (((platterRadius.roundToInt() + 8) / 16) * 16).coerceAtLeast(16)
            val darkQ = (darkMix * 15f).roundToInt()
            val priQ = com.platter.music.ui.holiday.quantizeRgb4(envPri)
            val secQ = com.platter.music.ui.holiday.quantizeRgb4(envSec)
            val layoutChanged = cacheKey[0] != side || cacheKey[1] != darkQ
            val colorChanged = cacheKey[2] != priQ || cacheKey[3] != secQ
            val nowNs = if (!layoutChanged && colorChanged) System.nanoTime() else 0L
            if (layoutChanged || (colorChanged && (lastColorBakeNs[0] == 0L || (nowNs - lastColorBakeNs[0]) >= 120_000_000L))) {
                val half = side * 0.5f
                builder.uniform("u_center", half, half)
                builder.uniform("u_radius", half)
                builder.uniform("u_angleRad", 0f)
                builder.uniform("u_isDark", darkMix)
                builder.uniform("u_lightTilt", 0f, 0f)
                builder.uniform("u_envPrimary", envPri.red, envPri.green, envPri.blue)
                builder.uniform("u_envSecondary", envSec.red, envSec.green, envSec.blue)
                val shader = builder.makeShader()
                try {
                    skiaPaint.shader = shader
                    frostLayer.record(size = IntSize(side, side)) {
                        drawIntoCanvas { canvas ->
                            canvas.nativeCanvas.drawRect(SkiaRect.makeWH(side.toFloat(), side.toFloat()), skiaPaint)
                        }
                    }
                } finally {
                    skiaPaint.shader = null
                    shader.close()
                }
                cacheKey[0] = side
                cacheKey[1] = darkQ
                cacheKey[2] = priQ
                cacheKey[3] = secQ
                lastColorBakeNs[0] = if (nowNs != 0L) nowNs else System.nanoTime()
            }
            val angleDeg = platterAngleProvider()
            val drawScale = (platterRadius * 2f) / side.toFloat()
            rotate(degrees = angleDeg, pivot = platterCenter) {
                translate(left = platterCenter.x - platterRadius, top = platterCenter.y - platterRadius) {
                    scale(scaleX = drawScale, scaleY = drawScale, pivot = Offset.Zero) {
                        drawLayer(frostLayer)
                    }
                }
            }
        } else {
            val frostR = platterRadius * 0.78f
            val frostW = platterRadius * 0.38f
            val frostTint = lerp(Color(0xFFD6EEFF), envPri, 0.45f)
            drawCircle(
                brush = Brush.radialGradient(
                    0.35f to Color.Transparent,
                    0.75f to frostTint.copy(alpha = 0.10f + (0.13f - 0.10f) * darkMix),
                    1.00f to Color.Transparent,
                    center = platterCenter,
                    radius = platterRadius * 0.99f,
                ),
                radius = frostR,
                center = platterCenter,
                style = Stroke(width = frostW),
            )
        }
    }
}

@Composable
actual fun PlatformMoodBackdropCanvas(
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
    modifier: Modifier,
) {
    val effect = DesktopShaderCache.moodBackdropEffect
    if (effect == null || desktopSoftwareRenderDetected) {
        FallbackMoodBackdropCanvas(
            frameTickProvider = frameTickProvider,
            slotMoodsProvider = slotMoodsProvider,
            slotWeightsProvider = slotWeightsProvider,
            slotCountProvider = slotCountProvider,
            timeSecProvider = timeSecProvider,
            alphaProvider = alphaProvider,
            primaryColorProvider = primaryColorProvider,
            secondaryColorProvider = secondaryColorProvider,
            modifier = modifier,
        )
        return
    }
    val builder = remember(effect) { RuntimeShaderBuilder(effect) }
    val skiaPaint = remember { SkiaPaint().apply { isAntiAlias = true } }
    val moodLayer = rememberGraphicsLayer()
    DisposableEffect(builder, skiaPaint) {
        onDispose {
            runCatching { skiaPaint.close() }
            runCatching { builder.close() }
        }
    }
    Canvas(modifier = modifier) {
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTickProvider()
        val vis = alphaProvider().coerceIn(0f, 1f)
        val count = slotCountProvider()
        if (vis <= 0.01f || count <= 0 || size.width <= 1f || size.height <= 1f) return@Canvas
        val moods = slotMoodsProvider()
        val weights = slotWeightsProvider()
        val highs = slotHighPulsesProvider()
        val pri = primaryColorProvider()
        val sec = secondaryColorProvider()
        val hi = lerp(pri, Color.White, 0.72f)
        val t = timeSecProvider()
        val energy = energyProvider()
        val bassP = bassPulseProvider()

        val scaledW = (size.width * 0.34f).roundToInt().coerceAtLeast(1)
        val scaledH = (size.height * 0.34f).roundToInt().coerceAtLeast(1)
        val sw = scaledW.toFloat()
        val sh = scaledH.toFloat()

        moodLayer.record(size = IntSize(scaledW, scaledH)) {
            drawIntoCanvas { canvas ->
                val nc = canvas.nativeCanvas
                var drawn = 0
                for (i in 0 until count) {
                    val w = weights[i]
                    if (w <= 0.005f || moods[i] < 0) continue
                    skiaPaint.blendMode = if (drawn == 0) org.jetbrains.skia.BlendMode.SRC_OVER else org.jetbrains.skia.BlendMode.PLUS
                    builder.uniform("u_res", sw, sh)
                    builder.uniform("u_mode", moods[i].toFloat())
                    builder.uniform("u_time", t)
                    builder.uniform("u_energy", energy)
                    builder.uniform("u_bassP", bassP)
                    builder.uniform("u_highP", highs[i])
                    builder.uniform("u_alpha", vis * w)
                    builder.uniform("u_pri", pri.red, pri.green, pri.blue)
                    builder.uniform("u_sec", sec.red, sec.green, sec.blue)
                    builder.uniform("u_hi", hi.red, hi.green, hi.blue)
                    val s = builder.makeShader()
                    try {
                        skiaPaint.shader = s
                        nc.drawRect(org.jetbrains.skia.Rect.makeWH(sw, sh), skiaPaint)
                    } finally {
                        skiaPaint.shader = null
                        s.close()
                    }
                    drawn++
                }
                skiaPaint.blendMode = org.jetbrains.skia.BlendMode.SRC_OVER
            }
        }
        scale(scaleX = size.width / sw, scaleY = size.height / sh, pivot = Offset.Zero) {
            drawLayer(moodLayer)
        }
    }
}

actual fun supportsRaindropFxShader(): Boolean =
    !desktopSoftwareRenderDetected && DesktopShaderCache.raindropFxComposeEffect != null

@Composable
actual fun PlatformRaindropFxCanvas(
    simulator: RaindropFxSimulator,
    frameTickProvider: () -> Int,
    alphaProvider: () -> Float,
    stormWeightProvider: () -> Float,
    flashProvider: () -> Float,
    primaryColorProvider: () -> Color,
    modifier: Modifier,
) {
    val effect = DesktopShaderCache.raindropFxComposeEffect ?: return
    if (desktopSoftwareRenderDetected) return
    val bgBackdrop = LocalGlassBgBackdrop.current
    val builder = remember(effect) { RuntimeShaderBuilder(effect) }
    val normalImg = remember {
        val sz = 128
        val px = bakeRaindropFxNormalPixels(sz)
        val bmp = org.jetbrains.skia.Bitmap()
        val info = org.jetbrains.skia.ImageInfo(sz, sz, org.jetbrains.skia.ColorType.BGRA_8888, org.jetbrains.skia.ColorAlphaType.UNPREMUL)
        bmp.allocPixels(info)
        val buf = java.nio.ByteBuffer.allocate(px.size * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        buf.asIntBuffer().put(px)
        bmp.installPixels(info, buf.array(), sz * 4)
        try {
            org.jetbrains.skia.Image.makeFromBitmap(bmp)
        } finally {
            bmp.close()
        }
    }
    val fallbackBgImg = remember {
        val surf = org.jetbrains.skia.Surface.makeRasterN32Premul(2, 2)
        try {
            surf.canvas.clear(org.jetbrains.skia.Color.makeRGB(18, 22, 30))
            surf.makeImageSnapshot()
        } finally {
            surf.close()
        }
    }
    val sizeFilters = remember {
        Array(8) { bucket ->
            val scaleB = (0.14f + (bucket / 7f) * 0.86f).coerceIn(0.14f, 1.0f)
            org.jetbrains.skia.ColorFilter.makeMatrix(
                org.jetbrains.skia.ColorMatrix(
                    1f, 0f, 0f, 0f, 0f,
                    0f, 1f, 0f, 0f, 0f,
                    0f, 0f, scaleB, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f,
                ),
            )
        }
    }
    val eraseFilter = remember {
        org.jetbrains.skia.ColorFilter.makeMatrix(
            org.jetbrains.skia.ColorMatrix(
                1f, 0f, 0f, 0f, 0f,
                0f, 1f, 0f, 0f, 0f,
                0f, 0f, 1f, 0f, 0f,
                0f, 0f, 0f, 1.9f, -0.608f,
            ),
        )
    }
    val drawPaint = remember { SkiaPaint().apply { isAntiAlias = true } }
    val erasePaint = remember {
        SkiaPaint().apply {
            blendMode = org.jetbrains.skia.BlendMode.DST_OUT
            colorFilter = eraseFilter
        }
    }
    val decayPaint = remember {
        SkiaPaint().apply {
            blendMode = org.jetbrains.skia.BlendMode.DST_IN
            color = org.jetbrains.skia.Color.makeARGB(254, 255, 255, 255)
        }
    }
    val mistAddPaint = remember { SkiaPaint() }
    val composePaint = remember { SkiaPaint().apply { isAntiAlias = false } }
    val normalSrc = remember { org.jetbrains.skia.Rect.makeWH(normalImg.width.toFloat(), normalImg.height.toFloat()) }

    val stateRef = remember {
        object {
            var simW = 0
            var simH = 0
            var mistW = 0
            var mistH = 0
            var dropletSurface: org.jetbrains.skia.Surface? = null
            var raindropSurface: org.jetbrains.skia.Surface? = null
            var mistSurface: org.jetbrains.skia.Surface? = null
            var lastResetGen = -1
            var fadeCounter = 0

            fun disposeSurfaces() {
                runCatching { dropletSurface?.close() }
                runCatching { raindropSurface?.close() }
                runCatching { mistSurface?.close() }
                dropletSurface = null
                raindropSurface = null
                mistSurface = null
                simW = 0
                simH = 0
                mistW = 0
                mistH = 0
            }

            fun ensureSurfaces(vw: Float, vh: Float, resetGen: Int) {
                val targetSimW = (vw * 0.42f).roundToInt().coerceIn(160, 480)
                val targetSimH = (targetSimW * (vh / vw.coerceAtLeast(1f))).roundToInt().coerceIn(160, 720)
                val targetMistW = (vw * 0.22f).roundToInt().coerceIn(96, 260)
                val targetMistH = (targetMistW * (vh / vw.coerceAtLeast(1f))).roundToInt().coerceIn(96, 400)
                if (dropletSurface == null || simW != targetSimW || simH != targetSimH || lastResetGen != resetGen) {
                    disposeSurfaces()
                    simW = targetSimW
                    simH = targetSimH
                    mistW = targetMistW
                    mistH = targetMistH
                    dropletSurface = org.jetbrains.skia.Surface.makeRasterN32Premul(simW, simH)
                    raindropSurface = org.jetbrains.skia.Surface.makeRasterN32Premul(simW, simH)
                    mistSurface = org.jetbrains.skia.Surface.makeRasterN32Premul(mistW, mistH)
                    dropletSurface?.canvas?.clear(0)
                    raindropSurface?.canvas?.clear(0)
                    mistSurface?.canvas?.clear(0)
                    lastResetGen = resetGen
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stateRef.disposeSurfaces()
            runCatching { normalImg.close() }
            runCatching { fallbackBgImg.close() }
            sizeFilters.forEach { runCatching { it.close() } }
            runCatching { eraseFilter.close() }
            runCatching { drawPaint.close() }
            runCatching { erasePaint.close() }
            runCatching { decayPaint.close() }
            runCatching { mistAddPaint.close() }
            runCatching { composePaint.close() }
            runCatching { builder.close() }
        }
    }

    Canvas(modifier = modifier) {
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTickProvider()
        val vis = alphaProvider().coerceIn(0f, 1f)
        if (vis <= 0.01f || size.width <= 1f || size.height <= 1f) return@Canvas

        stateRef.ensureSurfaces(size.width, size.height, simulator.resetGeneration)
        val dSurf = stateRef.dropletSurface ?: return@Canvas
        val rSurf = stateRef.raindropSurface ?: return@Canvas
        val mSurf = stateRef.mistSurface ?: return@Canvas
        val dCanvas = dSurf.canvas
        val rCanvas = rSurf.canvas
        val mCanvas = mSurf.canvas
        val sw = stateRef.simW.toFloat()
        val sh = stateRef.simH.toFloat()
        val mw = stateRef.mistW.toFloat()
        val mh = stateRef.mistH.toFloat()
        val scaleX = sw / simulator.refWidth.coerceAtLeast(1f)
        val scaleY = sh / simulator.refHeight.coerceAtLeast(1f)

        if (simulator.consumeInitialSeedFlag()) {
            drawPaint.colorFilter = sizeFilters[1]
            for (i in 0 until 72) {
                val h1 = ((i * 73856093) xor 0x5bd1e995) and 0x7fffffff
                val h2 = ((i * 19349663) xor 0x27d4eb2d) and 0x7fffffff
                val h3 = ((i * 83492791) xor 0x165667b1) and 0x7fffffff
                val dx = (h1 % 10000) / 10000f * sw
                val dy = (h2 % 10000) / 10000f * sh
                val ds = (10f + (h3 % 10000) / 10000f * 18f) * scaleX
                dCanvas.drawImageRect(normalImg, normalSrc, org.jetbrains.skia.Rect.makeLTRB(dx - ds * 0.5f, dy - ds * 0.5f, dx + ds * 0.5f, dy + ds * 0.5f), SamplingMode.LINEAR, drawPaint, true)
            }
            mCanvas.clear(org.jetbrains.skia.Color.makeARGB(95, 255, 255, 255))
        }

        stateRef.fadeCounter++
        if (stateRef.fadeCounter >= 6) {
            stateRef.fadeCounter = 0
            dCanvas.drawRect(org.jetbrains.skia.Rect.makeWH(sw, sh), decayPaint)
        }
        drawPaint.colorFilter = sizeFilters[0]
        val emit = simulator.newDropletsCount
        for (i in 0 until emit) {
            val dx = simulator.newDropletX[i] * scaleX
            val dy = simulator.newDropletY[i] * scaleY
            val rad = simulator.newDropletSize[i] * scaleX * 0.52f
            dCanvas.drawImageRect(normalImg, normalSrc, org.jetbrains.skia.Rect.makeLTRB(dx - rad, dy - rad, dx + rad, dy + rad), SamplingMode.LINEAR, drawPaint, true)
        }

        val mistStep = (simulator.mistDelta * 255f).roundToInt().coerceIn(0, 8)
        if (mistStep > 0) {
            mistAddPaint.color = org.jetbrains.skia.Color.makeARGB(mistStep, 255, 255, 255)
            mCanvas.drawRect(org.jetbrains.skia.Rect.makeWH(mw, mh), mistAddPaint)
        }

        rCanvas.clear(0)
        val drops = simulator.drops
        for (i in 0 until drops.size) {
            val d = drops[i]
            val rx = d.x * scaleX
            val ry = d.y * scaleY
            val halfW = (d.sizeX * scaleX * 0.52f).coerceAtLeast(1.5f)
            val halfH = (d.sizeY * scaleY * 0.52f).coerceAtLeast(1.5f)
            val bucket = ((d.sizeX / 96f) * 7f).roundToInt().coerceIn(0, 7)
            drawPaint.colorFilter = sizeFilters[bucket]
            rCanvas.drawImageRect(normalImg, normalSrc, org.jetbrains.skia.Rect.makeLTRB(rx - halfW, ry - halfH, rx + halfW, ry + halfH), SamplingMode.LINEAR, drawPaint, true)
        }
        drawPaint.colorFilter = null

        var rImg: SkiaImage? = null
        var dImg: SkiaImage? = null
        var mImg: SkiaImage? = null
        var bgShader: SkiaShader? = null
        var rShader: SkiaShader? = null
        var dShader: SkiaShader? = null
        var mShader: SkiaShader? = null
        var composedShader: SkiaShader? = null
        try {
            rImg = rSurf.makeImageSnapshot()
            // Erase trails in droplets and mist using dynamic raindrop silhouette.
            dCanvas.drawImage(rImg, 0f, 0f, erasePaint)
            mCanvas.drawImageRect(rImg, org.jetbrains.skia.Rect.makeWH(sw, sh), org.jetbrains.skia.Rect.makeWH(mw, mh), SamplingMode.LINEAR, erasePaint, true)
            dImg = dSurf.makeImageSnapshot()
            mImg = mSurf.makeImageSnapshot()

            val liveBg = (bgBackdrop?.staticBitmap as? SkiaImage)?.takeIf { !it.isClosed && it.width > 1 && it.height > 1 }
                ?: fallbackBgImg
            val bgMat = Matrix33.makeScale(size.width / liveBg.width.toFloat(), size.height / liveBg.height.toFloat())
            bgShader = liveBg.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR, bgMat)
            rShader = rImg.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR, null)
            dShader = dImg.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR, null)
            mShader = mImg.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR, null)

            val stormW = stormWeightProvider().coerceIn(0f, 1f)
            val pri = primaryColorProvider()
            val hi = lerp(pri, Color.White, 0.72f)
            val refractBase = RaindropFxOptions.Rain.refractBase + (RaindropFxOptions.Storm.refractBase - RaindropFxOptions.Rain.refractBase) * stormW
            val refractScale = RaindropFxOptions.Rain.refractScale + (RaindropFxOptions.Storm.refractScale - RaindropFxOptions.Rain.refractScale) * stormW
            val mistAlpha = RaindropFxOptions.Rain.mistAlpha + (RaindropFxOptions.Storm.mistAlpha - RaindropFxOptions.Rain.mistAlpha) * stormW

            builder.child("u_bg", bgShader)
            builder.child("u_raindropTex", rShader)
            builder.child("u_dropletTex", dShader)
            builder.child("u_mistTex", mShader)
            builder.uniform("u_res", size.width, size.height)
            builder.uniform("u_simScale", sw / size.width, sh / size.height)
            builder.uniform("u_mistScale", mw / size.width, mh / size.height)
            builder.uniform("u_alpha", vis)
            builder.uniform("u_refractBase", refractBase)
            builder.uniform("u_refractScale", refractScale)
            builder.uniform("u_mistAlpha", mistAlpha)
            builder.uniform("u_flash", flashProvider().coerceIn(0f, 1f))
            builder.uniform("u_pri", pri.red, pri.green, pri.blue)
            builder.uniform("u_hi", hi.red, hi.green, hi.blue)
            composedShader = builder.makeShader()
            composePaint.shader = composedShader
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRect(org.jetbrains.skia.Rect.makeWH(size.width, size.height), composePaint)
            }
        } finally {
            composePaint.shader = null
            runCatching { composedShader?.close() }
            runCatching { bgShader?.close() }
            runCatching { rShader?.close() }
            runCatching { dShader?.close() }
            runCatching { mShader?.close() }
            runCatching { rImg?.close() }
            runCatching { dImg?.close() }
            runCatching { mImg?.close() }
        }
    }
}

@Composable
actual fun PlatformDisableSystemOverscroll(content: @Composable () -> Unit) {
    content()
}

actual fun androidx.compose.ui.graphics.ImageBitmap.encodeToPngBytes(): ByteArray? = runCatching {
    val pixels = IntArray(width * height)
    readPixels(pixels)
    val img = java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_ARGB)
    img.setRGB(0, 0, width, height, pixels, 0, width)
    java.io.ByteArrayOutputStream().use { out ->
        if (!javax.imageio.ImageIO.write(img, "png", out)) return@runCatching null
        out.toByteArray()
    }
}.getOrNull()

actual fun createArgbImageBitmap(width: Int, height: Int, pixels: IntArray): androidx.compose.ui.graphics.ImageBitmap {
    val bmp = org.jetbrains.skia.Bitmap()
    val info = org.jetbrains.skia.ImageInfo(
        width,
        height,
        org.jetbrains.skia.ColorType.BGRA_8888,
        org.jetbrains.skia.ColorAlphaType.UNPREMUL,
    )
    bmp.allocPixels(info)
    // Skia BGRA_8888 little-endian bytes match packed ARGB_8888 Ints (B, G, R, A).
    val bytes = java.nio.ByteBuffer.allocate(pixels.size * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
    bytes.asIntBuffer().put(pixels)
    bmp.installPixels(info, bytes.array(), width * 4)
    val img = org.jetbrains.skia.Image.makeFromBitmap(bmp)
    return try {
        img.toComposeImageBitmap()
    } finally {
        img.close()
        bmp.close()
    }
}
