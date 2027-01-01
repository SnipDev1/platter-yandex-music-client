package com.platter.music.platform

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.Typeface
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.allowRgb565
import coil3.request.transformations
import coil3.size.Size as CoilSize
import coil3.transform.Transformation
import com.platter.music.ui.auth.extractTokenFromOAuthRedirect
import com.platter.music.ui.components.DISC_RING_MID_FRAC
import com.platter.music.ui.components.DISC_RING_WIDTH_FRAC
import com.platter.music.ui.components.DiscMedalStyle
import com.platter.music.ui.components.FallbackLivingLightAuroraCanvas
import com.platter.music.ui.components.FallbackOrbitalSatinRimCanvas
import com.platter.music.ui.components.LIVING_LIGHT_AURORA_AGSL_SHADER
import com.platter.music.ui.components.SATIN_DUAL_RIM_AGSL_SHADER
import com.platter.music.ui.components.VINYL_DISC_AGSL_SHADER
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
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.ui.holiday.HOLIDAY_BLIZZARD_STORM_AGSL
import com.platter.music.ui.holiday.HOLIDAY_BUTTON_ICE_AGSL
import com.platter.music.ui.holiday.HOLIDAY_CRYSTAL_VINYL_AGSL
import com.platter.music.ui.holiday.HOLIDAY_DISC_FROST_AGSL
import com.platter.music.ui.holiday.HOLIDAY_FROST_VIGNETTE_AGSL
import com.platter.music.ui.holiday.HOLIDAY_RECAP_AURORA_AGSL
import com.platter.music.ui.holiday.nextHolidayFrostSeed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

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
        dynamicDarkColorScheme(context)
    } else {
        null
    }
}

@ChecksSdkIntAtLeast(api = Build.VERSION_CODES.S)
actual fun supportsAmbientImageBlur(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

actual fun usesLiveAmbientCoverBlur(): Boolean = false

actual fun Modifier.platformAmbientBlur(radius: Dp): Modifier = this.blur(radius)

actual fun ImageRequest.Builder.platformDisableRgb565(): ImageRequest.Builder = this.allowRgb565(false)

actual fun ImageRequest.Builder.platformAmbientCoverBlur(radiusPx: Int): ImageRequest.Builder =
    this.allowHardware(false).transformations(AndroidAmbientBoxBlurTransformation(radiusPx))

private class AndroidAmbientBoxBlurTransformation(
    private val radiusPx: Int,
) : Transformation() {
    override val cacheKey: String = "platter_ambient_box_blur_r$radiusPx"

    override suspend fun transform(input: Bitmap, size: CoilSize): Bitmap {
        val w = input.width
        val h = input.height
        if (w <= 1 || h <= 1 || radiusPx <= 0) return input
        val argb = if (input.config == Bitmap.Config.ARGB_8888) {
            input
        } else {
            input.copy(Bitmap.Config.ARGB_8888, false) ?: return input
        }
        val pixels = IntArray(w * h)
        argb.getPixels(pixels, 0, w, 0, 0, w, h)
        if (argb !== input) {
            argb.recycle()
        }
        boxBlurArgbPixels(pixels, w, h, radiusPx)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }
}

private class CachedAndroidGlassEffect(
    var w: Int = -1,
    var h: Int = -1,
    var lastBackdropRef: LiquidGlassBackdrop? = null,
    var lastSourceVersion: Int = -1,
    var lastUsedSharedBlur: Boolean = false,
    var lastDx: Float = Float.NaN,
    var lastDy: Float = Float.NaN,
    var lastRecordedW: Int = -1,
    var lastRecordedH: Int = -1,
    var lastPanelScale: Float = 1f,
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
    var glareAngleRad: Float = 0f,
    var darkEdgeFactor: Float = -1f,
    var effect: androidx.compose.ui.graphics.RenderEffect? = null,
    var lastRecordNanos: Long = 0L,
    var lastWasStaticLayer: Boolean = false,
    var lastStaticBitmap0: Any? = null,
    var staticBitmapShader0: BitmapShader? = null,
    var lastStaticBitmap1: Any? = null,
    var staticBitmapShader1: BitmapShader? = null,
    val staticMatrix: Matrix = Matrix(),
    val directPaint: Paint = Paint().apply { isAntiAlias = true },
) {
    fun resolveStaticBitmapShader(bmp: Bitmap): BitmapShader {
        if (lastStaticBitmap0 === bmp && staticBitmapShader0 != null) return staticBitmapShader0!!
        if (lastStaticBitmap1 === bmp && staticBitmapShader1 != null) return staticBitmapShader1!!
        val created = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            filterMode = BitmapShader.FILTER_MODE_LINEAR
        }
        lastStaticBitmap1 = lastStaticBitmap0
        staticBitmapShader1 = staticBitmapShader0
        lastStaticBitmap0 = bmp
        staticBitmapShader0 = created
        return created
    }
}

private val AMBIENT_GRAD_STOPS = floatArrayOf(0f, 0.38f, 0.76f, 1f)
private val ambientScratchLock = Any()
private val ambientCoverPaint = Paint().apply { isFilterBitmap = true }
private val ambientGradPaint = Paint()
private val ambientRectF = RectF()
private val ambientGradColors = IntArray(4)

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
    val bw = 104
    val bh = (bw * sourceHeightPx / sourceWidthPx).roundToInt().coerceIn(48, 260)
    val pool = backdrop.staticBitmapPool
    val nextSlot = (backdrop.staticBitmapPoolIndex + 1) % pool.size
    val existing = pool[nextSlot] as? Bitmap
    val bmp = if (existing != null &&
        !existing.isRecycled &&
        existing.isMutable &&
        existing.width == bw &&
        existing.height == bh &&
        existing.config == Bitmap.Config.ARGB_8888
    ) {
        existing
    } else {
        Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
    }
    pool[nextSlot] = bmp
    backdrop.staticBitmapPoolIndex = nextSlot
    synchronized(ambientScratchLock) {
        val canvas = AndroidCanvas(bmp)
        canvas.drawColor(backgroundColor.toArgb())

        fun drawScaledCover(img: Any?, alphaVal: Float) {
            val coverBmp = (img as? coil3.BitmapImage)?.bitmap ?: return
            if (coverBmp.isRecycled || coverBmp.width <= 1 || coverBmp.height <= 1 || alphaVal <= 0.002f) return
            val srcW = coverBmp.width.toFloat()
            val srcH = coverBmp.height.toFloat()
            val cropScale = maxOf(bw / srcW, bh / srcH) * 1.18f
            val drawW = srcW * cropScale
            val drawH = srcH * cropScale
            val left = (bw - drawW) * 0.5f
            val top = (bh - drawH) * 0.5f
            ambientCoverPaint.alpha = (alphaVal * 255f).roundToInt().coerceIn(0, 255)
            ambientRectF.set(left, top, left + drawW, top + drawH)
            canvas.drawBitmap(coverBmp, null, ambientRectF, ambientCoverPaint)
        }

        if (hasTrackBackdrop) {
            drawScaledCover(coverImage, coverAlpha * intensity)
            drawScaledCover(overlayCoverImage, overlayCoverAlpha * intensity)
        }

        ambientGradColors[0] = topColor.copy(alpha = (topGradAlpha * intensity).coerceIn(0f, 1f)).toArgb()
        ambientGradColors[1] = midColor.copy(alpha = (midGradAlpha * intensity).coerceIn(0f, 1f)).toArgb()
        ambientGradColors[2] = midColor.copy(alpha = (lowGradAlpha * intensity).coerceIn(0f, 1f)).toArgb()
        val bgLuma = backgroundColor.red * 0.299f + backgroundColor.green * 0.587f + backgroundColor.blue * 0.114f
        val bottomFadeAlpha = 0.60f + 0.22f * ((0.55f - bgLuma) / 0.45f).coerceIn(0f, 1f)
        ambientGradColors[3] = backgroundColor.copy(alpha = bottomFadeAlpha).toArgb()
        ambientGradPaint.shader = LinearGradient(
            0f,
            0f,
            0f,
            bh.toFloat(),
            ambientGradColors,
            AMBIENT_GRAD_STOPS,
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, bw.toFloat(), bh.toFloat(), ambientGradPaint)
        ambientGradPaint.shader = null
    }
    bmp.prepareToDraw()

    Snapshot.withoutReadObservation {
        backdrop.staticBitmap = bmp
        backdrop.staticBitmapWidth = bw
        backdrop.staticBitmapHeight = bh
        backdrop.staticSourceWidth = sourceWidthPx
        backdrop.staticSourceHeight = sourceHeightPx
        backdrop.staticBitmapVersion += 1
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun androidx.compose.ui.graphics.drawscope.DrawScope.ensureAndroidSharedBlurredBackdrop(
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
        abs(backdrop.cachedBlurRadiusPx - bucketBlurPx) > maxOf(backdrop.cachedBlurRadiusPx, bucketBlurPx) * 0.45f
    ) {
        backdrop.cachedBlurComposeEffect =
            RenderEffect.createBlurEffect(scaledBlurPx, scaledBlurPx, Shader.TileMode.CLAMP)
                .asComposeRenderEffect()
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
    val radiusChanged = abs(backdrop.blurredRadiusPx - bucketBlurPx) > maxOf(backdrop.blurredRadiusPx, bucketBlurPx) * 0.45f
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
        backdrop.blurredVersion = version
        backdrop.blurredWidth = bw
        backdrop.blurredHeight = bh
        backdrop.blurredSourceWidth = srcW
        backdrop.blurredSourceHeight = srcH
        backdrop.blurredScale = sx
        backdrop.blurredRadiusPx = bucketBlurPx
        backdrop.lastBlurRecordNanos = nowNs
    }
    return backdrop.blurredWidth > 1 && backdrop.blurredHeight > 1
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
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || backdrop == null) {
        return null
    }
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val cornerPx = with(density) { cornerRadius.toPx() }
    val blurPx = with(density) { blurRadius.toPx() }
    val thicknessPx = with(density) { refractionThickness.toPx() }
    val densityValue = density.density
    val baseTintArgb = effectiveTint.toArgb()
    val baseDarkMix = if (isDark) 1f else 0f

    val graphicsContext = LocalGraphicsContext.current
    val panelLayerRef = remember { arrayOfNulls<GraphicsLayer>(1) }
    val flattenedLayerRef = remember { arrayOfNulls<GraphicsLayer>(1) }
    val runtimeShader = remember { RuntimeShader(LIQUID_GLASS_AGSL_SHADER) }
    val cachedEffect = remember { CachedAndroidGlassEffect() }
    var panelBasePos by remember { mutableStateOf(Offset.Zero) }
    val latestTranslationOffsetProvider by rememberUpdatedState(translationOffsetProvider)
    val latestRestingRootPositionProvider by rememberUpdatedState(restingRootPositionProvider)
    val latestLiveGlassStyleProvider by rememberUpdatedState(liveGlassStyleProvider)

    DisposableEffect(graphicsContext) {
        onDispose {
            flattenedLayerRef[0]?.let { layer ->
                layer.renderEffect = null
                graphicsContext.releaseGraphicsLayer(layer)
                flattenedLayerRef[0] = null
            }
            panelLayerRef[0]?.let { layer ->
                layer.renderEffect = null
                graphicsContext.releaseGraphicsLayer(layer)
                panelLayerRef[0] = null
            }
            cachedEffect.lastBackdropRef = null
            cachedEffect.directPaint.shader = null
            cachedEffect.effect = null
            cachedEffect.staticBitmapShader0 = null
            cachedEffect.lastStaticBitmap0 = null
            cachedEffect.staticBitmapShader1 = null
            cachedEffect.lastStaticBitmap1 = null
        }
    }

    val posDeadzone = if (blurPx <= 0.5f) 1.5f else 0.5f
    return Modifier
        .onGloballyPositioned { coords ->
            val currentOffset = latestTranslationOffsetProvider?.invoke() ?: Offset.Zero
            val basePos = coords.positionInRoot() - currentOffset
            if (abs(basePos.x - panelBasePos.x) > posDeadzone || abs(basePos.y - panelBasePos.y) > posDeadzone) {
                panelBasePos = basePos
            }
        }
        .clip(shape)
        .drawWithContent {
            val w = size.width.toInt()
            val h = size.height.toInt()
            val primaryReady = (backdrop.isReady &&
                backdrop.layer.size.width > 0 &&
                backdrop.layer.size.height > 0) ||
                (blurPx <= 0.5f && backdrop.staticBitmap is Bitmap)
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

                val staticBmp = activeBackdrop.staticBitmap as? Bitmap
                if (staticBmp != null &&
                    !staticBmp.isRecycled &&
                    effectiveBlurPx <= 0.5f &&
                    activeBackdrop.staticSourceWidth > 1f &&
                    activeBackdrop.staticSourceHeight > 1f
                ) {
                    val staticVer = activeBackdrop.staticBitmapVersion
                    val panelLayer = panelLayerRef[0] ?: graphicsContext.createGraphicsLayer().also {
                        it.compositingStrategy = CompositingStrategy.Offscreen
                        panelLayerRef[0] = it
                    }
                    if (panelLayer.renderEffect != null) {
                        panelLayer.renderEffect = null
                        cachedEffect.effect = null
                    }
                    if (panelLayer.compositingStrategy != CompositingStrategy.Offscreen) {
                        panelLayer.compositingStrategy = CompositingStrategy.Offscreen
                    }

                    resolveLiquidGlassCornerRadii(
                        shape = shape,
                        fallbackPx = cornerPx,
                        size = size,
                        density = density,
                        layoutDirection = layoutDirection,
                        out = cachedEffect.liveCornerRadii,
                    )
                    val staticScale = if (minOf(w, h) >= 96f * densityValue) 0.75f else 1f
                    val sw = ceil(w * staticScale).toInt().coerceAtLeast(2)
                    val sh = ceil(h * staticScale).toInt().coerceAtLeast(2)
                    val psx = sw.toFloat() / w.toFloat()
                    val psy = sh.toFloat() / h.toFloat()
                    val effScale = (psx + psy) * 0.5f
                    val scaleChanged = cachedEffect.lastPanelScale != staticScale
                    val radiiChanged = cachedEffect.cornerRadii[0] != cachedEffect.liveCornerRadii[0] ||
                        cachedEffect.cornerRadii[1] != cachedEffect.liveCornerRadii[1] ||
                        cachedEffect.cornerRadii[2] != cachedEffect.liveCornerRadii[2] ||
                        cachedEffect.cornerRadii[3] != cachedEffect.liveCornerRadii[3]
                    val paramsChanged = scaleChanged ||
                        cachedEffect.w != w ||
                        cachedEffect.h != h ||
                        radiiChanged ||
                        cachedEffect.densityValue != densityValue ||
                        cachedEffect.tintArgb != drawTintArgb ||
                        cachedEffect.thicknessPx != thicknessPx ||
                        abs(cachedEffect.darkMix - drawDarkMix) > 0.02f ||
                        cachedEffect.refractionFactor != refractionFactor ||
                        cachedEffect.dispersion != dispersion ||
                        cachedEffect.glareFactor != glareFactor ||
                        cachedEffect.fresnelFactor != fresnelFactor ||
                        cachedEffect.glareAngleRad != glareAngleRad ||
                        cachedEffect.darkEdgeFactor != darkEdgeFactor
                    val staticGeomDirty = !cachedEffect.lastWasStaticLayer ||
                        cachedEffect.lastBackdropRef !== activeBackdrop ||
                        scaleChanged ||
                        cachedEffect.lastRecordedW != w ||
                        cachedEffect.lastRecordedH != h ||
                        radiiChanged ||
                        cachedEffect.densityValue != densityValue ||
                        cachedEffect.thicknessPx != thicknessPx ||
                        cachedEffect.refractionFactor != refractionFactor ||
                        cachedEffect.dispersion != dispersion ||
                        cachedEffect.glareFactor != glareFactor ||
                        cachedEffect.fresnelFactor != fresnelFactor ||
                        cachedEffect.glareAngleRad != glareAngleRad ||
                        cachedEffect.darkEdgeFactor != darkEdgeFactor
                    val staticColorOrPosDirty = cachedEffect.lastSourceVersion != staticVer ||
                        cachedEffect.tintArgb != drawTintArgb ||
                        abs(cachedEffect.darkMix - drawDarkMix) > 0.02f ||
                        abs(dx - cachedEffect.lastDx) > 12f ||
                        abs(dy - cachedEffect.lastDy) > 12f
                    val nowNs = if (!staticGeomDirty && staticColorOrPosDirty) System.nanoTime() else 0L
                    val staticDirty = staticGeomDirty ||
                        (staticColorOrPosDirty && (cachedEffect.lastRecordNanos == 0L || (nowNs - cachedEffect.lastRecordNanos) >= 24_000_000L))
                    if (staticDirty) {
                        val bgShader = cachedEffect.resolveStaticBitmapShader(staticBmp)
                        cachedEffect.staticMatrix.setScale(
                            activeBackdrop.staticSourceWidth / activeBackdrop.staticBitmapWidth.toFloat(),
                            activeBackdrop.staticSourceHeight / activeBackdrop.staticBitmapHeight.toFloat(),
                        )
                        cachedEffect.staticMatrix.postTranslate(-dx, -dy)
                        if (sw != w || sh != h) {
                            cachedEffect.staticMatrix.postScale(psx, psy)
                        }
                        bgShader.setLocalMatrix(cachedEffect.staticMatrix)
                        if (paramsChanged) {
                            val radii = cachedEffect.liveCornerRadii
                            runtimeShader.setFloatUniform("u_resolution", sw.toFloat(), sh.toFloat())
                            runtimeShader.setFloatUniform(
                                "u_cornerRadii",
                                radii[0] * effScale,
                                radii[1] * effScale,
                                radii[2] * effScale,
                                radii[3] * effScale,
                            )
                            runtimeShader.setFloatUniform("u_density", densityValue * effScale)
                            runtimeShader.setFloatUniform(
                                "u_tint",
                                drawTint.red,
                                drawTint.green,
                                drawTint.blue,
                                drawTint.alpha,
                            )
                            runtimeShader.setFloatUniform("u_refThickness", thicknessPx * effScale)
                            runtimeShader.setFloatUniform("u_refFactor", refractionFactor)
                            runtimeShader.setFloatUniform("u_refDispersion", dispersion)
                            runtimeShader.setFloatUniform("u_fresnelFactor", fresnelFactor)
                            runtimeShader.setFloatUniform("u_glareFactor", glareFactor)
                            runtimeShader.setFloatUniform("u_glareAngle", glareAngleRad)
                            runtimeShader.setFloatUniform("u_darkEdgeFactor", darkEdgeFactor)
                            runtimeShader.setFloatUniform("u_isDark", drawDarkMix)
                            cachedEffect.lastPanelScale = staticScale
                            cachedEffect.w = w
                            cachedEffect.h = h
                            cachedEffect.cornerRadii[0] = radii[0]
                            cachedEffect.cornerRadii[1] = radii[1]
                            cachedEffect.cornerRadii[2] = radii[2]
                            cachedEffect.cornerRadii[3] = radii[3]
                            cachedEffect.densityValue = densityValue
                            cachedEffect.tintArgb = drawTintArgb
                            cachedEffect.thicknessPx = thicknessPx
                            cachedEffect.darkMix = drawDarkMix
                            cachedEffect.refractionFactor = refractionFactor
                            cachedEffect.dispersion = dispersion
                            cachedEffect.glareFactor = glareFactor
                            cachedEffect.fresnelFactor = fresnelFactor
                            cachedEffect.glareAngleRad = glareAngleRad
                            cachedEffect.darkEdgeFactor = darkEdgeFactor
                        }
                        runtimeShader.setInputShader("u_bg", bgShader)
                        cachedEffect.directPaint.shader = null
                        cachedEffect.directPaint.shader = runtimeShader
                        panelLayer.record(size = IntSize(sw, sh)) {
                            drawIntoCanvas { canvas ->
                                canvas.nativeCanvas.drawRect(0f, 0f, sw.toFloat(), sh.toFloat(), cachedEffect.directPaint)
                            }
                        }
                        cachedEffect.lastWasStaticLayer = true
                        cachedEffect.lastPanelScale = staticScale
                        cachedEffect.lastBackdropRef = activeBackdrop
                        cachedEffect.lastSourceVersion = staticVer
                        cachedEffect.lastRecordedW = w
                        cachedEffect.lastRecordedH = h
                        cachedEffect.lastDx = dx
                        cachedEffect.lastDy = dy
                        cachedEffect.lastRecordNanos = if (nowNs != 0L) nowNs else System.nanoTime()
                    }
                    if (sw != w || sh != h) {
                        scale(scaleX = size.width / sw.toFloat(), scaleY = size.height / sh.toFloat(), pivot = Offset.Zero) {
                            drawLayer(panelLayer)
                        }
                    } else {
                        drawLayer(panelLayer)
                    }
                    drawContent()
                    return@drawWithContent
                }

                val panelLayer = panelLayerRef[0] ?: graphicsContext.createGraphicsLayer().also {
                    panelLayerRef[0] = it
                }
                val usedSharedBlur = if (effectiveBlurPx > 0.5f) {
                    ensureAndroidSharedBlurredBackdrop(
                        backdrop = activeBackdrop,
                        blurPx = effectiveBlurPx,
                        minIntervalMs = backdropMinIntervalMs,
                    )
                } else {
                    false
                }

                val panelScale = if (usedSharedBlur && effectiveBlurPx > 0.5f && minOf(w, h) >= 120f * densityValue) 0.5f else 1f
                val pw = (w * panelScale).roundToInt().coerceAtLeast(2)
                val ph = (h * panelScale).roundToInt().coerceAtLeast(2)
                val scaleChanged = cachedEffect.lastPanelScale != panelScale
                if (panelLayer.compositingStrategy != CompositingStrategy.Offscreen) {
                    panelLayer.compositingStrategy = CompositingStrategy.Offscreen
                }

                @Suppress("UNUSED_VARIABLE")
                val sourceVersion = if (usedSharedBlur) activeBackdrop.blurredVersion else activeBackdrop.frameVersion
                val nowNs = if (!usedSharedBlur && backdropMinIntervalMs > 0L) System.nanoTime() else 0L
                val geometryOrSourceChanged = cachedEffect.lastWasStaticLayer ||
                    cachedEffect.lastBackdropRef !== activeBackdrop ||
                    cachedEffect.lastUsedSharedBlur != usedSharedBlur ||
                    scaleChanged ||
                    cachedEffect.lastRecordedW != w ||
                    cachedEffect.lastRecordedH != h ||
                    abs(dx - cachedEffect.lastDx) > 0.25f ||
                    abs(dy - cachedEffect.lastDy) > 0.25f
                val versionChanged = cachedEffect.lastSourceVersion != sourceVersion
                val intervalElapsed = usedSharedBlur ||
                    backdropMinIntervalMs <= 0L ||
                    cachedEffect.lastRecordNanos == 0L ||
                    (nowNs - cachedEffect.lastRecordNanos) >= backdropMinIntervalMs * 1_000_000L

                var layerDirty = false
                if (geometryOrSourceChanged || (versionChanged && intervalElapsed)) {
                    layerDirty = true
                    if (usedSharedBlur && activeBackdrop.blurredSourceWidth > 0 && activeBackdrop.blurredSourceHeight > 0) {
                        val sx = activeBackdrop.blurredWidth.toFloat() / activeBackdrop.blurredSourceWidth.toFloat()
                        val sy = activeBackdrop.blurredHeight.toFloat() / activeBackdrop.blurredSourceHeight.toFloat()
                        val psx = pw.toFloat() / w.toFloat()
                        val psy = ph.toFloat() / h.toFloat()
                        panelLayer.record(size = IntSize(pw, ph)) {
                            scale(scaleX = psx, scaleY = psy, pivot = Offset.Zero) {
                                translate(left = -dx, top = -dy) {
                                    scale(scaleX = 1f / sx, scaleY = 1f / sy, pivot = Offset.Zero) {
                                        drawLayer(activeBackdrop.blurredLayer)
                                    }
                                }
                            }
                        }
                    } else {
                        panelLayer.record(size = IntSize(pw, ph)) {
                            translate(left = -dx, top = -dy) {
                                drawLayer(activeBackdrop.layer)
                            }
                        }
                    }
                    cachedEffect.lastWasStaticLayer = false
                    cachedEffect.lastBackdropRef = activeBackdrop
                    cachedEffect.lastSourceVersion = sourceVersion
                    cachedEffect.lastUsedSharedBlur = usedSharedBlur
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
                    scaleChanged ||
                    cachedEffect.w != w ||
                    cachedEffect.h != h ||
                    radiiChanged ||
                    cachedEffect.densityValue != densityValue ||
                    cachedEffect.tintArgb != drawTintArgb ||
                    cachedEffect.thicknessPx != thicknessPx ||
                    cachedEffect.blurPx != blurPx ||
                    abs(cachedEffect.darkMix - drawDarkMix) > 0.02f ||
                    cachedEffect.refractionFactor != refractionFactor ||
                    cachedEffect.dispersion != dispersion ||
                    cachedEffect.glareFactor != glareFactor ||
                    cachedEffect.fresnelFactor != fresnelFactor ||
                    cachedEffect.glareAngleRad != glareAngleRad ||
                    cachedEffect.darkEdgeFactor != darkEdgeFactor
                if (paramsChanged) {
                    val radii = cachedEffect.liveCornerRadii
                    val psx = pw.toFloat() / w.toFloat()
                    val psy = ph.toFloat() / h.toFloat()
                    val effScale = (psx + psy) * 0.5f
                    runtimeShader.setFloatUniform("u_resolution", pw.toFloat(), ph.toFloat())
                    runtimeShader.setFloatUniform("u_cornerRadii", radii[0] * effScale, radii[1] * effScale, radii[2] * effScale, radii[3] * effScale)
                    runtimeShader.setFloatUniform("u_density", densityValue * effScale)
                    runtimeShader.setFloatUniform(
                        "u_tint",
                        drawTint.red,
                        drawTint.green,
                        drawTint.blue,
                        drawTint.alpha,
                    )
                    runtimeShader.setFloatUniform("u_refThickness", thicknessPx * effScale)
                    runtimeShader.setFloatUniform("u_refFactor", refractionFactor)
                    runtimeShader.setFloatUniform("u_refDispersion", dispersion)
                    runtimeShader.setFloatUniform("u_fresnelFactor", fresnelFactor)
                    runtimeShader.setFloatUniform("u_glareFactor", glareFactor)
                    runtimeShader.setFloatUniform("u_glareAngle", glareAngleRad)
                    runtimeShader.setFloatUniform("u_darkEdgeFactor", darkEdgeFactor)
                    runtimeShader.setFloatUniform("u_isDark", drawDarkMix)

                    val nextComposeEffect = RenderEffect.createRuntimeShaderEffect(runtimeShader, "u_bg")
                        .asComposeRenderEffect()
                    cachedEffect.lastPanelScale = panelScale
                    cachedEffect.w = w
                    cachedEffect.h = h
                    cachedEffect.cornerRadii[0] = radii[0]
                    cachedEffect.cornerRadii[1] = radii[1]
                    cachedEffect.cornerRadii[2] = radii[2]
                    cachedEffect.cornerRadii[3] = radii[3]
                    cachedEffect.densityValue = densityValue
                    cachedEffect.tintArgb = drawTintArgb
                    cachedEffect.thicknessPx = thicknessPx
                    cachedEffect.blurPx = blurPx
                    cachedEffect.darkMix = drawDarkMix
                    cachedEffect.refractionFactor = refractionFactor
                    cachedEffect.dispersion = dispersion
                    cachedEffect.glareFactor = glareFactor
                    cachedEffect.fresnelFactor = fresnelFactor
                    cachedEffect.glareAngleRad = glareAngleRad
                    cachedEffect.darkEdgeFactor = darkEdgeFactor
                    cachedEffect.effect = nextComposeEffect
                    panelLayer.renderEffect = nextComposeEffect
                    layerDirty = true
                }
                if (panelLayer.renderEffect !== cachedEffect.effect) {
                    panelLayer.renderEffect = cachedEffect.effect
                }
                if (panelScale < 1f) {
                    // Flatten RenderEffect into a second GPU Offscreen layer so child scrolls skip re-blurring with zero toImageBitmap() flicker.
                    val flatLayer = flattenedLayerRef[0] ?: graphicsContext.createGraphicsLayer().also {
                        it.compositingStrategy = CompositingStrategy.Offscreen
                        flattenedLayerRef[0] = it
                    }
                    if (layerDirty || flatLayer.size.width != pw || flatLayer.size.height != ph) {
                        flatLayer.record(size = IntSize(pw, ph)) {
                            drawLayer(panelLayer)
                        }
                    }
                    scale(scaleX = size.width / pw.toFloat(), scaleY = size.height / ph.toFloat(), pivot = Offset.Zero) {
                        drawLayer(flatLayer)
                    }
                } else {
                    drawLayer(panelLayer)
                }
            } else {
                drawRect(color = drawTint)
            }

            drawContent()
        }
}

private object AndroidVinylTextureCache {
    private val lock = Any()
    private val bitmapCache = HashMap<String, Bitmap?>()
    private val imageBitmapCache = HashMap<String, ImageBitmap?>()
    private val shaderCache = HashMap<String, BitmapShader?>()
    private val discRuntimeShaderCache = HashMap<Int, RuntimeShader?>()

    @Volatile
    private var preloadedOnce: Boolean = false

    const val TEX_SIZE = 768f
    const val SPINDLE_TEX_SIZE = 256f

    private fun loadBitmap(path: String): Bitmap? {
        synchronized(lock) {
            if (bitmapCache.containsKey(path)) return bitmapCache[path]
        }
        val bmp = runCatching {
            val stream = AndroidVinylTextureCache::class.java.classLoader?.getResourceAsStream(path)
                ?: return@runCatching null
            val opts = BitmapFactory.Options().apply {
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            stream.use { BitmapFactory.decodeStream(it, null, opts) }
        }.getOrNull()
        synchronized(lock) {
            if (!bitmapCache.containsKey(path)) {
                bitmapCache[path] = bmp
            }
            return bitmapCache[path]
        }
    }

    fun imageBitmap(path: String): ImageBitmap? {
        synchronized(lock) {
            if (imageBitmapCache.containsKey(path)) return imageBitmapCache[path]
        }
        val ib = loadBitmap(path)?.asImageBitmap()
        synchronized(lock) {
            if (!imageBitmapCache.containsKey(path)) {
                imageBitmapCache[path] = ib
            }
            return imageBitmapCache[path]
        }
    }

    fun shader(path: String): BitmapShader? {
        synchronized(lock) {
            if (shaderCache.containsKey(path)) return shaderCache[path]
        }
        val bmp = loadBitmap(path) ?: run {
            synchronized(lock) { shaderCache.putIfAbsent(path, null) }
            return null
        }
        val sh = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                filterMode = BitmapShader.FILTER_MODE_LINEAR
            }
        }
        synchronized(lock) {
            if (!shaderCache.containsKey(path)) {
                shaderCache[path] = sh
            }
            return shaderCache[path]
        }
    }

    fun ringPath(style: DiscMedalStyle): String = when (style) {
        DiscMedalStyle.GOLD -> "textures/ring_gold.png"
        DiscMedalStyle.SILVER -> "textures/ring_silver.png"
        DiscMedalStyle.DIAMOND -> "textures/ring_diamond.png"
    }

    fun ringNormalPath(style: DiscMedalStyle?): String =
        if (style == DiscMedalStyle.DIAMOND) "textures/ring_diamond_normal.png" else "textures/ring_normal.png"

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun discRuntimeShader(slot: Int): RuntimeShader? {
        synchronized(lock) {
            if (discRuntimeShaderCache.containsKey(slot)) return discRuntimeShaderCache[slot]
        }
        val compiled = runCatching { RuntimeShader(VINYL_DISC_AGSL_SHADER) }.getOrNull()
        synchronized(lock) {
            if (!discRuntimeShaderCache.containsKey(slot)) {
                discRuntimeShaderCache[slot] = compiled
            }
            return discRuntimeShaderCache[slot]
        }
    }

    fun preloadAll() {
        val paths = listOf(
            "textures/vinyl_albedo.png",
            "textures/vinyl_normal.png",
            "textures/ring_normal.png",
            "textures/spindle_albedo.png",
            "textures/spindle_normal.png",
            "textures/vinyl_albedo_mini.png",
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            for (p in paths) {
                if (p.endsWith("_mini.png")) imageBitmap(p) else shader(p)
            }
            discRuntimeShader(0)
        } else {
            for (p in paths) {
                if (!p.endsWith("_normal.png")) imageBitmap(p)
            }
        }
        preloadedOnce = true
    }

    val isPreloaded: Boolean
        get() = preloadedOnce

    val hasFullShaders: Boolean
        get() = listOf(
            "textures/vinyl_albedo.png",
            "textures/vinyl_normal.png",
            "textures/ring_normal.png",
            "textures/ring_diamond_normal.png",
            "textures/ring_gold.png",
            "textures/ring_silver.png",
            "textures/ring_diamond.png",
        ).all { AndroidVinylTextureCache::class.java.classLoader?.getResource(it) != null }

    val hasSpindleShaders: Boolean
        get() = AndroidVinylTextureCache::class.java.classLoader?.getResource("textures/spindle_albedo.png") != null &&
            AndroidVinylTextureCache::class.java.classLoader?.getResource("textures/spindle_normal.png") != null
}

fun preloadAndroidVinylTextures() {
    AndroidVinylTextureCache.preloadAll()
}

private val ZeroTiltOffsetState: State<Offset> = mutableStateOf(Offset.Zero)

@Composable
actual fun rememberPlatformTiltLightOffset(enabled: Boolean): State<Offset> {
    val animationsActive = LocalPlatterAnimationsActive.current
    if (!enabled || !animationsActive) return ZeroTiltOffsetState

    val context = LocalContext.current
    val tiltState = remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(context, enabled, animationsActive) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (manager == null || sensor == null) {
            tiltState.value = Offset.Zero
            return@DisposableEffect onDispose {}
        }
        val listener = object : SensorEventListener {
            var curX = 0f
            var curY = 0f
            var lastEmitNs = 0L
            override fun onSensorChanged(event: SensorEvent) {
                val nowNs = System.nanoTime()
                if (lastEmitNs != 0L && (nowNs - lastEmitNs) < 55_000_000L) return
                val tx = (-event.values[0] / 9.81f).coerceIn(-0.42f, 0.42f)
                val ty = ((event.values[1] - 4.5f) / 9.81f).coerceIn(-0.42f, 0.42f)
                curX += (tx - curX) * 0.16f
                curY += (ty - curY) * 0.16f
                val prev = tiltState.value
                if (abs(curX - prev.x) > 0.015f || abs(curY - prev.y) > 0.015f) {
                    lastEmitNs = nowNs
                    tiltState.value = Offset(curX, curY)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI, 60_000)
        onDispose {
            manager.unregisterListener(listener)
        }
    }
    return tiltState
}

actual fun loadPlatformMiniVinylBitmap(): ImageBitmap? =
    AndroidVinylTextureCache.imageBitmap("textures/vinyl_albedo_mini.png")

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
    val supportsAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    var texturesReady by remember { mutableStateOf(AndroidVinylTextureCache.isPreloaded) }
    LaunchedEffect(Unit) {
        if (!texturesReady) {
            withContext(Dispatchers.IO) { AndroidVinylTextureCache.preloadAll() }
            texturesReady = true
        }
    }
    val hasAgslShaders = supportsAgsl && remember(texturesReady) {
        if (texturesReady) AndroidVinylTextureCache.hasFullShaders else false
    }
    if (hasAgslShaders) {
        AgslVinylDiscSurface(
            platterCenter = platterCenter,
            platterRadius = platterRadius,
            platterAngleProvider = platterAngleProvider,
            medalStyle = medalStyle,
            lightTiltProvider = lightTiltProvider,
            isDark = isDark,
            envColor = envColor,
            envSecondaryColor = envSecondaryColor,
            coverWhiteness = coverWhiteness,
            translationXProvider = translationXProvider,
            freezeBackdropProvider = freezeBackdropProvider,
            fixedBackdropOriginInRoot = fixedBackdropOriginInRoot,
            shaderSlot = shaderSlot,
            modifier = modifier,
        )
    } else if (texturesReady) {
        FallbackAndroidVinylDiscSurface(
            platterCenter = platterCenter,
            platterRadius = platterRadius,
            platterAngleProvider = platterAngleProvider,
            medalStyle = medalStyle,
            lightTiltProvider = lightTiltProvider,
            envColor = envColor,
            envSecondaryColor = envSecondaryColor,
            isDark = isDark,
            coverWhiteness = coverWhiteness,
            modifier = modifier,
        )
    } else {
        Spacer(modifier = modifier)
    }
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
    val engravingLayer = rememberGraphicsLayer()
    remember(engravingLayer) {
        engravingLayer.compositingStrategy = CompositingStrategy.Offscreen
    }
    val density = LocalDensity.current

    key(unitText, inkColor.toArgb(), reliefColor.toArgb(), isDark, isDiamond) {
        Spacer(
            modifier = modifier.drawWithCache {
                val lw = size.width.toInt().coerceAtLeast(1)
                val lh = size.height.toInt().coerceAtLeast(1)
                val ringRadius = platterRadius * DISC_RING_MID_FRAC
                val ringThicknessPx = platterRadius * DISC_RING_WIDTH_FRAC
                val circumference = (2.0 * Math.PI * ringRadius).toFloat().coerceAtLeast(1f)
                val minFontPx = minOf(with(density) { 4.dp.toPx() }, ringThicknessPx * 0.36f)
                val maxFontPx = minOf(with(density) { 9.5.dp.toPx() }, ringThicknessPx * 0.56f)
                val baseFontPx = minOf(platterRadius * 0.023f, maxFontPx).coerceAtLeast(minFontPx)
                var fontPx = baseFontPx
                val cycle = "$unitText ★ "

                val outerR = (ringRadius + ringThicknessPx * 0.65f + fontPx).coerceAtMost(platterRadius)
                val boxSide = ceil(outerR * 2f + 8f).toInt().coerceAtLeast(4)
                val half = boxSide * 0.5f

                if (lw > 1 && lh > 1 && platterRadius > 1f && cycle.isNotBlank()) {
                    val paint = Paint(
                        Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG,
                    ).apply {
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        textSize = fontPx
                        letterSpacing = if (isDiamond) 0.14f else 0.11f
                    }
                    val cycleW0 = paint.measureText(cycle)
                    if (cycleW0 > circumference * 0.90f && cycleW0 > 1f) {
                        fontPx = (fontPx * (circumference * 0.86f / cycleW0)).coerceAtLeast(minFontPx)
                        paint.textSize = fontPx
                    }
                    val cycleW = paint.measureText(cycle).coerceAtLeast(1f)
                    val repeatCount = kotlin.math.floor((circumference / cycleW).toDouble()).toInt().coerceAtLeast(1)
                    val fullText = cycle.repeat(repeatCount)
                    val measuredW = paint.measureText(fullText)
                    val cpCount = Character.codePointCount(fullText, 0, fullText.length).coerceAtLeast(1)
                    if (measuredW > circumference * 0.985f && measuredW > 1f) {
                        fontPx = (fontPx * (circumference * 0.97f / measuredW)).coerceAtLeast(minFontPx)
                        paint.textSize = fontPx
                    } else {
                        val deltaEm = ((circumference * 0.992f - measuredW) / (cpCount * fontPx)).coerceIn(0f, 0.90f)
                        paint.letterSpacing += deltaEm
                    }

                    val fm = paint.fontMetrics
                    val vOffset = -(fm.ascent + fm.descent) * 0.5f
                    val debossDir = if (isDark) -1f else 1f
                    val debossX = fontPx * 0.032f * debossDir
                    val debossY = fontPx * 0.038f * debossDir

                    val circlePath = AndroidPath().apply {
                        addCircle(half, half, ringRadius, AndroidPath.Direction.CW)
                    }
                    val reliefPath = AndroidPath().apply {
                        addCircle(
                            half + debossX,
                            half + debossY,
                            ringRadius,
                            AndroidPath.Direction.CW,
                        )
                    }

                    engravingLayer.record(size = IntSize(boxSide, boxSide)) {
                        drawIntoCanvas { canvas ->
                            val nc = canvas.nativeCanvas
                            paint.color = reliefColor.toArgb()
                            nc.drawTextOnPath(fullText, reliefPath, 0f, vOffset, paint)
                            paint.color = inkColor.toArgb()
                            nc.drawTextOnPath(fullText, circlePath, 0f, vOffset, paint)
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

@Composable
private fun FallbackAndroidVinylDiscSurface(
    platterCenter: Offset,
    platterRadius: Float,
    platterAngleProvider: () -> Float,
    medalStyle: DiscMedalStyle?,
    lightTiltProvider: () -> Offset,
    envColor: Color,
    envSecondaryColor: Color,
    isDark: Boolean,
    coverWhiteness: Float,
    modifier: Modifier,
) {
    val vinylBmp = remember { AndroidVinylTextureCache.imageBitmap("textures/vinyl_albedo.png") }
    val ringBmp = remember(medalStyle) {
        medalStyle?.let { AndroidVinylTextureCache.imageBitmap(AndroidVinylTextureCache.ringPath(it)) }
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
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslVinylDiscSurface(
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
    val shader = remember(shaderSlot) { AndroidVinylTextureCache.discRuntimeShader(shaderSlot) }
    if (shader == null) {
        FallbackAndroidVinylDiscSurface(
            platterCenter = platterCenter,
            platterRadius = platterRadius,
            platterAngleProvider = platterAngleProvider,
            medalStyle = medalStyle,
            lightTiltProvider = lightTiltProvider,
            envColor = envColor,
            envSecondaryColor = envSecondaryColor,
            isDark = isDark,
            coverWhiteness = coverWhiteness,
            modifier = modifier,
        )
        return
    }
    val moderateGlass = LocalModerateGlass.current
    val discBackdrop = LocalGlassDiscBackdrop.current
    val bgBackdrop = LocalGlassBgBackdrop.current
    val density = LocalDensity.current
    val graphicsContext = LocalGraphicsContext.current
    val discLayerRef = remember { arrayOfNulls<GraphicsLayer>(1) }
    val lastAngleRef = remember { floatArrayOf(Float.NaN) }
    val steadyCountRef = remember { intArrayOf(0) }
    val staticKey = remember { IntArray(12) { Int.MIN_VALUE } }
    val localRingClipPath = remember { Path().apply { fillType = PathFillType.EvenOdd } }
    val localClipCache = remember { floatArrayOf(Float.NaN, Float.NaN) }
    var discBasePos by remember { mutableStateOf(Offset.Zero) }
    val ringClipPath = remember { Path().apply { fillType = PathFillType.EvenOdd } }
    val clipCache = remember { floatArrayOf(Float.NaN, Float.NaN, Float.NaN) }
    val latestTranslationX by rememberUpdatedState(translationXProvider)
    val liveAccentProvider = LocalPlatterLiveAccentProvider.current
    val nativePaint = remember {
        Paint().apply {
            isAntiAlias = true
            isFilterBitmap = true
        }
    }
    DisposableEffect(graphicsContext) {
        onDispose {
            discLayerRef[0]?.let { layer ->
                graphicsContext.releaseGraphicsLayer(layer)
                discLayerRef[0] = null
            }
            nativePaint.shader = null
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
                if (abs(base.x - discBasePos.x) > 0.5f || abs(base.y - discBasePos.y) > 0.5f) {
                    discBasePos = base
                }
            }
        },
    ) {
        val w = size.width.toInt()
        val h = size.height.toInt()
        if (w <= 1 || h <= 1 || platterRadius <= 1f) return@Canvas
        val vAlb = AndroidVinylTextureCache.shader("textures/vinyl_albedo.png") ?: return@Canvas
        val vNorm = AndroidVinylTextureCache.shader("textures/vinyl_normal.png") ?: return@Canvas
        val rNorm = AndroidVinylTextureCache.shader(AndroidVinylTextureCache.ringNormalPath(medalStyle)) ?: return@Canvas
        val rAlb = medalStyle?.let { AndroidVinylTextureCache.shader(AndroidVinylTextureCache.ringPath(it)) } ?: vAlb

        val angleDeg = platterAngleProvider()
        val angleRad = Math.toRadians(angleDeg.toDouble()).toFloat()
        val tilt = lightTiltProvider()
        val isStationary = !lastAngleRef[0].isNaN() && abs(angleDeg - lastAngleRef[0]) < 0.02f
        lastAngleRef[0] = angleDeg
        if (isStationary) {
            steadyCountRef[0] = (steadyCountRef[0] + 1).coerceAtMost(8)
        } else {
            steadyCountRef[0] = 0
        }

        val activeBackdrop = if (!moderateGlass) {
            discBackdrop?.takeIf {
                it.isReady && it.layer.size.width > 0 && it.layer.size.height > 0
            } ?: bgBackdrop?.takeIf {
                it.isReady && it.layer.size.width > 0 && it.layer.size.height > 0
            }
        } else {
            null
        }
        // Sample backdrop at the resting deck origin (never shifted by swipe translationX) so off-screen discs never bake a vertical edge seam.
        val dx = if (activeBackdrop != null) {
            val rawDx = (fixedBackdropOriginInRoot?.x ?: discBasePos.x) - activeBackdrop.rootPosition.x
            rawDx.coerceIn(0f, (activeBackdrop.layer.size.width - w).coerceAtLeast(0).toFloat())
        } else {
            0f
        }
        val dy = if (activeBackdrop != null) {
            val rawDy = (fixedBackdropOriginInRoot?.y ?: discBasePos.y) - activeBackdrop.rootPosition.y
            rawDy.coerceIn(0f, (activeBackdrop.layer.size.height - h).coerceAtLeast(0).toFloat())
        } else {
            0f
        }
        val liveAccent = liveAccentProvider?.invoke()
        val effectiveDarkMix = liveAccent?.darkMix ?: if (isDark) 1f else 0f
        val boundR = platterRadius * 1.015f

        if (steadyCountRef[0] >= 1) {
            // Cache resting/paused vinyl + refracted backdrop into an Offscreen layer so idle snowflakes don't re-run AGSL.
            val boxSide = ceil(boundR * 2f + 4f).toInt().coerceAtLeast(4)
            val half = boxSide * 0.5f
            val discLayer = discLayerRef[0] ?: graphicsContext.createGraphicsLayer().also {
                it.compositingStrategy = CompositingStrategy.Offscreen
                discLayerRef[0] = it
            }
            val k0 = boxSide
            val k1 = (angleDeg * 20f).roundToInt()
            val k2 = (tilt.x * 200f).roundToInt()
            val k3 = (tilt.y * 200f).roundToInt()
            val k4 = ringMode.toInt()
            val k5 = (effectiveDarkMix * 100f).roundToInt()
            val k6 = envColor.toArgb()
            val k7 = envSecondaryColor.toArgb()
            val k8 = (coverWhiteness * 100f).roundToInt()
            val k9 = activeBackdrop?.frameVersion ?: -1
            val k10 = dx.roundToInt()
            val k11 = dy.roundToInt()
            val frozen = freezeBackdropProvider() && staticKey[0] != Int.MIN_VALUE
            val dirty = !frozen && (
                staticKey[0] != k0 || staticKey[1] != k1 || staticKey[2] != k2 || staticKey[3] != k3 ||
                    staticKey[4] != k4 || staticKey[5] != k5 || staticKey[6] != k6 || staticKey[7] != k7 ||
                    staticKey[8] != k8 || staticKey[9] != k9 || staticKey[10] != k10 || staticKey[11] != k11
                )
            if (dirty) {
                if (activeBackdrop != null && (localClipCache[0] != half || localClipCache[1] != platterRadius)) {
                    localRingClipPath.reset()
                    val outerR = platterRadius * 0.996f
                    val innerR = platterRadius * 0.340f
                    localRingClipPath.addOval(Rect(half - outerR, half - outerR, half + outerR, half + outerR))
                    localRingClipPath.addOval(Rect(half - innerR, half - innerR, half + innerR, half + innerR))
                    localClipCache[0] = half
                    localClipCache[1] = platterRadius
                }
                shader.setInputShader("uVinylAlbedo", vAlb)
                shader.setInputShader("uVinylNormal", vNorm)
                shader.setInputShader("uRingAlbedo", rAlb)
                shader.setInputShader("uRingNormal", rNorm)
                shader.setFloatUniform("uCenter", half, half)
                shader.setFloatUniform("uRadius", platterRadius)
                shader.setFloatUniform("uTexSize", AndroidVinylTextureCache.TEX_SIZE)
                shader.setFloatUniform("uAngleRad", angleRad)
                shader.setFloatUniform("uLightTilt", tilt.x, tilt.y)
                shader.setFloatUniform("uRingMode", ringMode)
                shader.setFloatUniform("uIsDark", effectiveDarkMix)
                shader.setFloatUniform("uEnvColor", envColor.red, envColor.green, envColor.blue)
                shader.setFloatUniform("uEnvSecondary", envSecondaryColor.red, envSecondaryColor.green, envSecondaryColor.blue)
                shader.setFloatUniform("uWhiteRainbow", coverWhiteness.coerceIn(0f, 1f))
                nativePaint.shader = null
                nativePaint.shader = shader
                val shiftX = -(dx + platterCenter.x - half)
                val shiftY = -(dy + platterCenter.y - half)
                discLayer.record(size = IntSize(boxSide, boxSide)) {
                    if (activeBackdrop != null) {
                        clipPath(localRingClipPath) {
                            translate(left = shiftX, top = shiftY) {
                                drawLayer(activeBackdrop.layer)
                            }
                        }
                    }
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.drawRect(0f, 0f, boxSide.toFloat(), boxSide.toFloat(), nativePaint)
                    }
                }
                staticKey[0] = k0; staticKey[1] = k1; staticKey[2] = k2; staticKey[3] = k3
                staticKey[4] = k4; staticKey[5] = k5; staticKey[6] = k6; staticKey[7] = k7
                staticKey[8] = k8; staticKey[9] = k9; staticKey[10] = k10; staticKey[11] = k11
            }
            translate(left = platterCenter.x - half, top = platterCenter.y - half) {
                drawLayer(discLayer)
            }
            return@Canvas
        }

        if (activeBackdrop != null) {
            if (clipCache[0] != platterCenter.x || clipCache[1] != platterCenter.y || clipCache[2] != platterRadius) {
                ringClipPath.reset()
                val outerR = platterRadius * 0.996f
                val innerR = platterRadius * 0.340f
                ringClipPath.addOval(
                    Rect(
                        platterCenter.x - outerR,
                        platterCenter.y - outerR,
                        platterCenter.x + outerR,
                        platterCenter.y + outerR,
                    ),
                )
                ringClipPath.addOval(
                    Rect(
                        platterCenter.x - innerR,
                        platterCenter.y - innerR,
                        platterCenter.x + innerR,
                        platterCenter.y + innerR,
                    ),
                )
                clipCache[0] = platterCenter.x
                clipCache[1] = platterCenter.y
                clipCache[2] = platterRadius
            }

            // discBackdrop.layer already contains 160px blurred covers, smooth gradient, and 14f-blurred aurora;
            // drawing it directly avoids both the RenderEffect pass and any blur pop when the disc lands.
            clipPath(ringClipPath) {
                translate(left = -dx, top = -dy) {
                    drawLayer(activeBackdrop.layer)
                }
            }
        }

        // Draw spinning normal-mapped crystal vinyl directly onto native canvas (zero per-frame RenderEffect allocation)
        shader.setInputShader("uVinylAlbedo", vAlb)
        shader.setInputShader("uVinylNormal", vNorm)
        shader.setInputShader("uRingAlbedo", rAlb)
        shader.setInputShader("uRingNormal", rNorm)
        shader.setFloatUniform("uCenter", platterCenter.x, platterCenter.y)
        shader.setFloatUniform("uRadius", platterRadius)
        shader.setFloatUniform("uTexSize", AndroidVinylTextureCache.TEX_SIZE)
        shader.setFloatUniform("uAngleRad", angleRad)
        shader.setFloatUniform("uLightTilt", tilt.x, tilt.y)
        shader.setFloatUniform("uRingMode", ringMode)
        shader.setFloatUniform("uIsDark", effectiveDarkMix)
        shader.setFloatUniform("uEnvColor", envColor.red, envColor.green, envColor.blue)
        shader.setFloatUniform("uEnvSecondary", envSecondaryColor.red, envSecondaryColor.green, envSecondaryColor.blue)
        shader.setFloatUniform("uWhiteRainbow", coverWhiteness.coerceIn(0f, 1f))

        nativePaint.shader = null
        nativePaint.shader = shader
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRect(
                platterCenter.x - boundR,
                platterCenter.y - boundR,
                platterCenter.x + boundR,
                platterCenter.y + boundR,
                nativePaint,
            )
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
    val supportsAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    var texturesReady by remember { mutableStateOf(AndroidVinylTextureCache.isPreloaded) }
    LaunchedEffect(Unit) {
        if (!texturesReady) {
            withContext(Dispatchers.IO) { AndroidVinylTextureCache.preloadAll() }
            texturesReady = true
        }
    }
    val hasAgsl = supportsAgsl && remember(texturesReady) {
        if (texturesReady) AndroidVinylTextureCache.hasSpindleShaders else false
    }
    if (hasAgsl) {
        AgslVinylSpindleOverlay(
            platterCenter = platterCenter,
            spindleOuterRadius = spindleOuterRadius,
            lightTiltProvider = lightTiltProvider,
            modifier = modifier,
        )
    } else if (texturesReady) {
        val spindleBmp = remember { AndroidVinylTextureCache.imageBitmap("textures/spindle_albedo.png") }
        Canvas(modifier = modifier) {
            drawFallbackVinylSpindle(
                spindleBitmap = spindleBmp,
                platterCenter = platterCenter,
                spindleOuterRadius = spindleOuterRadius,
                lightTilt = lightTiltProvider(),
            )
        }
    } else {
        Spacer(modifier = modifier)
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslVinylSpindleOverlay(
    platterCenter: Offset,
    spindleOuterRadius: Float,
    lightTiltProvider: () -> Offset,
    modifier: Modifier,
) {
    val shader = remember { runCatching { RuntimeShader(VINYL_SPINDLE_AGSL_SHADER) }.getOrNull() }
    if (shader == null) {
        val spindleBmp = remember { AndroidVinylTextureCache.imageBitmap("textures/spindle_albedo.png") }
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
    val spindleLayer = rememberGraphicsLayer()
    remember(spindleLayer) {
        spindleLayer.compositingStrategy = CompositingStrategy.Offscreen
    }
    val cacheState = remember { floatArrayOf(Float.NaN, Float.NaN, Float.NaN, Float.NaN, Float.NaN) }
    val nativePaint = remember {
        Paint().apply {
            isAntiAlias = true
            isFilterBitmap = true
        }
    }
    Canvas(modifier = modifier) {
        val w = size.width.toInt()
        val h = size.height.toInt()
        if (w <= 1 || h <= 1 || spindleOuterRadius <= 1f) return@Canvas
        val spAlb = AndroidVinylTextureCache.shader("textures/spindle_albedo.png") ?: return@Canvas
        val spNorm = AndroidVinylTextureCache.shader("textures/spindle_normal.png") ?: return@Canvas
        val tilt = lightTiltProvider()

        val dirty = cacheState[0] != platterCenter.x ||
            cacheState[1] != platterCenter.y ||
            cacheState[2] != spindleOuterRadius ||
            abs(tilt.x - cacheState[3]) > 0.008f ||
            abs(tilt.y - cacheState[4]) > 0.008f

        val boundR = spindleOuterRadius * 1.04f
        val boxSide = ceil(boundR * 2f + 4f).toInt().coerceAtLeast(4)
        val half = boxSide * 0.5f

        if (dirty) {
            shader.setInputShader("uSpindleAlbedo", spAlb)
            shader.setInputShader("uSpindleNormal", spNorm)
            shader.setFloatUniform("uCenter", half, half)
            shader.setFloatUniform("uRadius", spindleOuterRadius)
            shader.setFloatUniform("uTexSize", AndroidVinylTextureCache.SPINDLE_TEX_SIZE)
            shader.setFloatUniform("uLightTilt", tilt.x, tilt.y)

            nativePaint.shader = null
            nativePaint.shader = shader
            spindleLayer.record(size = IntSize(boxSide, boxSide)) {
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawCircle(half, half, boundR, nativePaint)
                }
            }
            cacheState[0] = platterCenter.x
            cacheState[1] = platterCenter.y
            cacheState[2] = spindleOuterRadius
            cacheState[3] = tilt.x
            cacheState[4] = tilt.y
        }
        translate(left = platterCenter.x - half, top = platterCenter.y - half) {
            drawLayer(spindleLayer)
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
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        AgslLivingLightAuroraCanvas(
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
    } else {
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
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslLivingLightAuroraCanvas(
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
    val auroraShader = remember { RuntimeShader(LIVING_LIGHT_AURORA_AGSL_SHADER) }
    val auroraLayer = rememberGraphicsLayer()
    remember(auroraLayer) {
        auroraLayer.compositingStrategy = CompositingStrategy.Offscreen
    }
    val nativePaint = remember { Paint() }
    val liveAccentProvider = LocalPlatterLiveAccentProvider.current
    DisposableEffect(auroraLayer) {
        onDispose {
            auroraLayer.renderEffect = null
            nativePaint.shader = null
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

        // Quarter-res nebula aurora blurred softly over the full viewport while preserving beat reactivity
        val scale = 0.25f
        val dw = (size.width * scale).roundToInt().coerceAtLeast(2)
        val dh = (size.height * scale).roundToInt().coerceAtLeast(2)
        val sx = dw.toFloat() / size.width
        val sy = dh.toFloat() / size.height

        val center = originPxProvider()
        auroraShader.setFloatUniform("u_resolution", dw.toFloat(), dh.toFloat())
        auroraShader.setFloatUniform("u_center", center.x * sx, center.y * sy)
        auroraShader.setFloatUniform("u_primary", primaryColor.red, primaryColor.green, primaryColor.blue)
        auroraShader.setFloatUniform("u_secondary", secondaryColor.red, secondaryColor.green, secondaryColor.blue)
        auroraShader.setFloatUniform("u_highlight", highlightColor.red, highlightColor.green, highlightColor.blue)
        auroraShader.setFloatUniform("u_time", timeSecProvider())
        auroraShader.setFloatUniform("u_bass", bassProvider())
        auroraShader.setFloatUniform("u_mid", midProvider())
        auroraShader.setFloatUniform("u_high", highProvider())
        auroraShader.setFloatUniform("u_bassPulse", bassPulseProvider())
        auroraShader.setFloatUniform("u_energy", energyProvider())
        auroraShader.setFloatUniform("u_isDark", liveDarkMix)
        auroraShader.setFloatUniform("u_coverWhiteness", liveWhiteness)
        auroraShader.setFloatUniform("u_intensity", intensity)

        nativePaint.shader = null
        nativePaint.shader = auroraShader
        auroraLayer.record(size = IntSize(dw, dh)) {
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRect(0f, 0f, dw.toFloat(), dh.toFloat(), nativePaint)
            }
        }
        scale(scaleX = 1f / sx, scaleY = 1f / sy, pivot = Offset.Zero) {
            drawLayer(auroraLayer)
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
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        AgslOrbitalSatinRimCanvas(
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
    } else {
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
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslOrbitalSatinRimCanvas(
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
    val shader = remember { RuntimeShader(SATIN_DUAL_RIM_AGSL_SHADER) }
    val nativePaint = remember { Paint().apply { isAntiAlias = true } }
    DisposableEffect(Unit) {
        onDispose { nativePaint.shader = null }
    }
    Canvas(modifier = modifier) {
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTickProvider()
        if (menuFlipProgressProvider().coerceIn(0f, 1f) >= 0.5f) return@Canvas
        val alpha = alphaProvider().coerceIn(0f, 1f)
        if (alpha <= 0.006f || size.width <= 1f || size.height <= 1f) return@Canvas
        val (pri, sec, hi) = colorsProvider()
        val discR = minOf(size.width, size.height) * discDiameterFraction * 0.475f
        shader.setFloatUniform("u_center", size.width * 0.5f, size.height * 0.5f)
        shader.setFloatUniform("u_discR", discR)
        shader.setFloatUniform("u_theta", thetaProvider())
        shader.setFloatUniform("u_bassP", bassPulseProvider())
        shader.setFloatUniform("u_midP", midPulseProvider())
        shader.setFloatUniform("u_highP", highPulseProvider())
        shader.setFloatUniform("u_energy", energyProvider())
        shader.setFloatUniform("u_alpha", alpha)
        shader.setFloatUniform("u_pri", pri.red, pri.green, pri.blue)
        shader.setFloatUniform("u_sec", sec.red, sec.green, sec.blue)
        shader.setFloatUniform("u_hi", hi.red, hi.green, hi.blue)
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

@Volatile
private var androidAppContextRef: Context? = null

@Volatile
private var cachedRztUserAgent: String? = null

fun initPlatformRztContext(context: Context) {
    androidAppContextRef = context.applicationContext
}

actual fun readPlatformRztUserAgent(): String? {
    cachedRztUserAgent?.takeIf { it.isNotBlank() }?.let { return it }
    val ctx = androidAppContextRef ?: return null
    return runCatching { WebSettings.getDefaultUserAgent(ctx) }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
        ?.also { cachedRztUserAgent = it }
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
    var loadError by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var lastLoadedUrl by remember { mutableStateOf<String?>(null) }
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
                    settings.userAgentString?.takeIf { it.isNotBlank() }?.let { cachedRztUserAgent = it }
                    runCatching {
                        val cm = CookieManager.getInstance()
                        cm.setAcceptCookie(true)
                        cm.setAcceptThirdPartyCookies(this, true)
                    }
                    var sawCaptcha = url.contains("showcaptcha", ignoreCase = true)
                    var notifiedCookieOnce = false
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, pageUrl: String?) {
                            val resolved = pageUrl.orEmpty()
                            if (resolved.isNotBlank()) {
                                lastLoadedUrl = resolved
                                latestOnUrl(resolved)
                            }
                            if (resolved.contains("showcaptcha", ignoreCase = true)) {
                                sawCaptcha = true
                            } else if (sawCaptcha &&
                                !notifiedCookieOnce &&
                                resolved.contains("risazatvorchestvo.com", ignoreCase = true)
                            ) {
                                notifiedCookieOnce = true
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
                    lastLoadedUrl = url
                    loadUrl(url)
                }
            },
            update = { view ->
                if (url.isNotBlank() && lastLoadedUrl != url) {
                    lastLoadedUrl = url
                    loadError = null
                    view.loadUrl(url)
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

@Composable
actual fun PlatformVerticalScrollbar(
    listState: LazyListState,
    modifier: Modifier,
) = Unit

@Composable
actual fun PlatformVerticalScrollbar(
    scrollState: ScrollState,
    modifier: Modifier,
) = Unit

actual fun Modifier.desktopRightClick(onRightClick: () -> Unit): Modifier = this

private object AndroidHolidayShaderHelper {
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun compile(name: String, agsl: String): RuntimeShader? = runCatching {
        RuntimeShader(agsl)
    }.onFailure { err ->
        Log.w("PlatterHoliday", "AGSL compile failed ($name)", err)
    }.getOrNull()
}

private fun quantizeColorRgb4(color: Color): Int {
    val argb = color.toArgb()
    return (((argb ushr 20) and 0xF) shl 8) or (((argb ushr 12) and 0xF) shl 4) or ((argb ushr 4) and 0xF)
}

@Composable
actual fun PlatformHolidayFrostVignette(
    isDark: Boolean,
    timeSecProvider: () -> Float,
    modifier: Modifier,
) {
    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            AndroidHolidayShaderHelper.compile("frost_vignette", HOLIDAY_FROST_VIGNETTE_AGSL)
        } else {
            null
        }
    }
    val nativePaint = remember { Paint().apply { isAntiAlias = true } }
    val vignetteLayer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null) {
        rememberGraphicsLayer()
    } else {
        null
    }
    remember(vignetteLayer) {
        vignetteLayer?.compositingStrategy = CompositingStrategy.Offscreen
    }
    // Cache key: bw, bh, darkQ, priQ, secQ, timeQ
    val cacheKey = remember { IntArray(6) { -1 } }
    val lastColorBakeNs = remember { longArrayOf(0L) }
    val liveAccentProvider = LocalPlatterLiveAccentProvider.current
    val fallbackScheme = MaterialTheme.colorScheme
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null && vignetteLayer != null) {
            val scaleFactor = 0.4f
            val bw = (w * scaleFactor).roundToInt().coerceAtLeast(2)
            val bh = (h * scaleFactor).roundToInt().coerceAtLeast(2)
            val tVal = timeSecProvider()
            val darkQ = (darkMix * 15f).roundToInt()
            val priQ = quantizeColorRgb4(envPri)
            val secQ = quantizeColorRgb4(envSec)
            val timeQ = (tVal * 10f).roundToInt()
            val layoutChanged = cacheKey[0] != bw || cacheKey[1] != bh || cacheKey[5] != timeQ
            val colorChanged = cacheKey[2] != darkQ || cacheKey[3] != priQ || cacheKey[4] != secQ
            val nowNs = if (!layoutChanged && colorChanged) System.nanoTime() else 0L
            if (layoutChanged || (colorChanged && (lastColorBakeNs[0] == 0L || (nowNs - lastColorBakeNs[0]) >= 120_000_000L))) {
                val baseWarm = lerp(Color(0xFF5A9AD0), Color(0xFFE6F4FF), darkMix)
                val envWarm = lerp(envSec, lerp(envSec, Color.White, 0.24f), darkMix)
                val warmTint = lerp(baseWarm, envWarm, 0.68f)
                shader.setFloatUniform("u_resolution", bw.toFloat(), bh.toFloat())
                shader.setFloatUniform("u_time", tVal)
                shader.setFloatUniform("u_frostColor", frostColor.red, frostColor.green, frostColor.blue)
                shader.setFloatUniform("u_warmTint", warmTint.red, warmTint.green, warmTint.blue)
                shader.setFloatUniform("u_strength", 0.96f + (0.88f - 0.96f) * darkMix)
                shader.setFloatUniform("u_warmMix", 0.44f)
                nativePaint.shader = null
                nativePaint.shader = shader
                vignetteLayer.record(size = IntSize(bw, bh)) {
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.drawRect(0f, 0f, bw.toFloat(), bh.toFloat(), nativePaint)
                    }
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
    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            AndroidHolidayShaderHelper.compile("blizzard_storm", HOLIDAY_BLIZZARD_STORM_AGSL)
        } else {
            null
        }
    }
    val nativePaint = remember { Paint().apply { isAntiAlias = true } }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val p = progressProvider().coerceIn(0f, 1f)
        if (w <= 2f || h <= 2f || p <= 0.001f || p >= 0.999f) return@Canvas
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null) {
            shader.setFloatUniform("u_resolution", w, h)
            shader.setFloatUniform("u_origin", originNorm.x.coerceIn(0.05f, 0.95f), originNorm.y.coerceIn(0.05f, 0.95f))
            shader.setFloatUniform("u_progress", p)
            shader.setFloatUniform("u_time", timeSecProvider())
            shader.setFloatUniform("u_isDark", if (isDark) 1f else 0f)
            nativePaint.shader = null
            nativePaint.shader = shader
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRect(0f, 0f, w, h, nativePaint)
            }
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
    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            AndroidHolidayShaderHelper.compile("recap_aurora", HOLIDAY_RECAP_AURORA_AGSL)
        } else {
            null
        }
    }
    val nativePaint = remember { Paint().apply { isAntiAlias = true } }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f) return@Canvas
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null) {
            shader.setFloatUniform("u_resolution", w, h)
            shader.setFloatUniform("u_time", timeSecProvider())
            shader.setFloatUniform("u_primary", primaryColor.red, primaryColor.green, primaryColor.blue)
            shader.setFloatUniform("u_secondary", secondaryColor.red, secondaryColor.green, secondaryColor.blue)
            shader.setFloatUniform("u_isDark", if (isDark) 1f else 0f)
            nativePaint.shader = null
            nativePaint.shader = shader
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRect(0f, 0f, w, h, nativePaint)
            }
        } else {
            val a = if (isDark) 0.34f else 0.18f
            drawCircle(
                brush = Brush.radialGradient(
                    0f to Color(0xFF28F0C4).copy(alpha = a),
                    0.5f to primaryColor.copy(alpha = a * 0.6f),
                    1f to Color.Transparent,
                    center = Offset(w * 0.35f, h * 0.28f),
                    radius = maxOf(w, h) * 0.55f,
                ),
                radius = maxOf(w, h) * 0.55f,
                center = Offset(w * 0.35f, h * 0.28f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    0f to secondaryColor.copy(alpha = a * 0.9f),
                    1f to Color.Transparent,
                    center = Offset(w * 0.70f, h * 0.45f),
                    radius = maxOf(w, h) * 0.50f,
                ),
                radius = maxOf(w, h) * 0.50f,
                center = Offset(w * 0.70f, h * 0.45f),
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
    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            AndroidHolidayShaderHelper.compile("crystal_vinyl", HOLIDAY_CRYSTAL_VINYL_AGSL)
        } else {
            null
        }
    }
    val nativePaint = remember { Paint().apply { isAntiAlias = true } }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f) return@Canvas
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null) {
            shader.setFloatUniform("u_resolution", w, h)
            shader.setFloatUniform("u_time", timeSecProvider())
            shader.setFloatUniform("u_accent", accent.red, accent.green, accent.blue)
            shader.setFloatUniform("u_secondary", secondary.red, secondary.green, secondary.blue)
            shader.setFloatUniform("u_isDark", if (isDark) 1f else 0f)
            nativePaint.shader = null
            nativePaint.shader = shader
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRect(0f, 0f, w, h, nativePaint)
            }
        } else {
            val r = minOf(w, h) * 0.468f
            val c = Offset(w * 0.5f, h * 0.5f)
            drawCircle(color = accent.copy(alpha = 0.14f), radius = r, center = c)
            for (g in 1..10) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.12f),
                    radius = r * (0.46f + g * 0.048f),
                    center = c,
                    style = Stroke(width = 0.8.dp.toPx()),
                )
            }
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
    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            AndroidHolidayShaderHelper.compile("button_ice", HOLIDAY_BUTTON_ICE_AGSL)
        } else {
            null
        }
    }
    val nativePaint = remember { Paint().apply { isAntiAlias = true } }
    val stableSeed = remember { nextHolidayFrostSeed() }
    val clipOutlinePath = remember { Path() }
    val geomCache = remember { FloatArray(9) { Float.NaN } } // w, h, density, refW, refH, tr, br, tl, bl
    val liveAccentProvider = LocalPlatterLiveAccentProvider.current
    val fallbackScheme = MaterialTheme.colorScheme
    val graphicsContext = LocalGraphicsContext.current
    val frostLayerRef = remember { arrayOfNulls<GraphicsLayer>(1) }
    val frostCacheKey = remember { IntArray(7) { -1 } } // bw, bh, darkQ, priQ, secQ, strongFlag, radiiHash
    val lastFrostBakeNs = remember { longArrayOf(0L) }
    DisposableEffect(graphicsContext) {
        onDispose {
            frostLayerRef[0]?.let {
                graphicsContext.releaseGraphicsLayer(it)
                frostLayerRef[0] = null
            }
            nativePaint.shader = null
        }
    }
    return this.drawWithContent {
        drawContent()
        val w = size.width
        val h = size.height
        val minValidPx = 10.dp.toPx()
        if (w < minValidPx || h < minValidPx) return@drawWithContent

        val refSz = referenceSizeProvider?.invoke()
        val useRef = refSz != null && refSz != Size.Unspecified && refSz.width >= minValidPx && refSz.height >= minValidPx
        val shaderW = if (useRef) refSz!!.width else w
        val shaderH = if (useRef) refSz!!.height else h
        val sx = w / shaderW
        val sy = h / shaderH
        val needScale = useRef && (kotlin.math.abs(sx - 1f) > 0.001f || kotlin.math.abs(sy - 1f) > 0.001f)

        val isDynamicShape = shape !is CornerBasedShape && shape !== RectangleShape && shape !== CircleShape
        val tr: Float
        val br: Float
        val tl: Float
        val bl: Float
        val layoutDirty = geomCache[0] != w || geomCache[1] != h || geomCache[2] != density || geomCache[3] != shaderW || geomCache[4] != shaderH
        if (isDynamicShape || layoutDirty) {
            val outline = shape.createOutline(size, layoutDirection, this)
            val maxCornerPx = (minOf(shaderW, shaderH) * 0.5f).coerceAtLeast(0.5f)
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
            val radiiChanged = kotlin.math.abs(tr - geomCache[5]) > 0.5f ||
                kotlin.math.abs(br - geomCache[6]) > 0.5f ||
                kotlin.math.abs(tl - geomCache[7]) > 0.5f ||
                kotlin.math.abs(bl - geomCache[8]) > 0.5f
            if (layoutDirty || radiiChanged) {
                clipOutlinePath.reset()
                clipOutlinePath.addOutline(outline)
                geomCache[0] = w; geomCache[1] = h; geomCache[2] = density; geomCache[3] = shaderW; geomCache[4] = shaderH
                geomCache[5] = tr; geomCache[6] = br; geomCache[7] = tl; geomCache[8] = bl
            }
        } else {
            tr = geomCache[5]; br = geomCache[6]; tl = geomCache[7]; bl = geomCache[8]
        }
        val live = liveAccentProvider?.invoke()
        val darkMix = live?.darkMix ?: if (elementIsDark) 1f else 0f
        val envPri = live?.primary ?: fallbackScheme.primary
        val envSec = live?.secondary ?: fallbackScheme.secondary

        clipPath(clipOutlinePath) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null) {
                val bandPx = (if (isStrong) 5.8f else 4.8f).dp.toPx().coerceAtMost(minOf(shaderW, shaderH) * 0.36f)
                // Bake frost shader into an Offscreen GraphicsLayer (0.5x on panels >=96dp, 0.75x on buttons) to avoid per-frame snoise().
                val bakeScale = if (minOf(shaderW, shaderH) >= 96f * density) 0.5f else 0.75f
                val bw = ceil(shaderW * bakeScale).toInt().coerceAtLeast(2)
                val bh = ceil(shaderH * bakeScale).toInt().coerceAtLeast(2)
                val darkQ = (darkMix * 15f).roundToInt()
                val priQ = quantizeColorRgb4(envPri)
                val secQ = quantizeColorRgb4(envSec)
                val strongQ = if (isStrong) 1 else 0
                val radiiHash = ((tr.roundToInt() * 31 + br.roundToInt()) * 31 + tl.roundToInt()) * 31 + bl.roundToInt()
                val layer = frostLayerRef[0] ?: graphicsContext.createGraphicsLayer().also {
                    it.compositingStrategy = CompositingStrategy.Offscreen
                    frostLayerRef[0] = it
                }
                val layoutChanged = frostCacheKey[0] != bw || frostCacheKey[1] != bh || frostCacheKey[5] != strongQ || frostCacheKey[6] != radiiHash
                val colorChanged = frostCacheKey[2] != darkQ || frostCacheKey[3] != priQ || frostCacheKey[4] != secQ
                val nowNs = if (!layoutChanged && colorChanged) System.nanoTime() else 0L
                if (layoutChanged || (colorChanged && (lastFrostBakeNs[0] == 0L || (nowNs - lastFrostBakeNs[0]) >= 220_000_000L))) {
                    shader.setFloatUniform("u_resolution", bw.toFloat(), bh.toFloat())
                    shader.setFloatUniform("u_cornerRadii", tr * bakeScale, br * bakeScale, tl * bakeScale, bl * bakeScale)
                    shader.setFloatUniform("u_isDark", darkMix)
                    shader.setFloatUniform("u_density", density * bakeScale)
                    shader.setFloatUniform("u_iceBandPx", bandPx * bakeScale)
                    shader.setFloatUniform("u_frostStrength", 0.62f)
                    shader.setFloatUniform("u_warmGlow", 0.36f)
                    shader.setFloatUniform("u_glacierMix", 0.62f)
                    shader.setFloatUniform("u_seed", stableSeed)
                    shader.setFloatUniform("u_envPrimary", envPri.red, envPri.green, envPri.blue)
                    shader.setFloatUniform("u_envSecondary", envSec.red, envSec.green, envSec.blue)
                    nativePaint.shader = null
                    nativePaint.shader = shader
                    layer.record(size = IntSize(bw, bh)) {
                        drawIntoCanvas { canvas ->
                            canvas.nativeCanvas.drawRect(0f, 0f, bw.toFloat(), bh.toFloat(), nativePaint)
                        }
                    }
                    frostCacheKey[0] = bw; frostCacheKey[1] = bh; frostCacheKey[2] = darkQ
                    frostCacheKey[3] = priQ; frostCacheKey[4] = secQ; frostCacheKey[5] = strongQ; frostCacheKey[6] = radiiHash
                    lastFrostBakeNs[0] = if (nowNs != 0L) nowNs else System.nanoTime()
                }
                scale(scaleX = w / bw.toFloat(), scaleY = h / bh.toFloat(), pivot = Offset.Zero) {
                    drawLayer(layer)
                }
            } else {
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to lerp(Color.White, envPri, 0.35f).copy(alpha = 0.28f + (0.16f - 0.28f) * darkMix),
                        0.32f to Color.Transparent,
                        1f to lerp(Color(0xFF9CD8FF), envSec, 0.45f).copy(alpha = 0.11f + (0.08f - 0.11f) * darkMix),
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
    val shader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            AndroidHolidayShaderHelper.compile("disc_frost", HOLIDAY_DISC_FROST_AGSL)
        } else {
            null
        }
    }
    val nativePaint = remember { Paint().apply { isAntiAlias = true } }
    val frostLayer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null) {
        rememberGraphicsLayer()
    } else {
        null
    }
    remember(frostLayer) {
        frostLayer?.compositingStrategy = CompositingStrategy.Offscreen
    }
    // Cache key: sidePx, darkQ, priQ, secQ
    val cacheKey = remember { IntArray(4) { -1 } }
    val lastColorBakeNs = remember { longArrayOf(0L) }
    val liveAccentProvider = LocalPlatterLiveAccentProvider.current
    val fallbackScheme = MaterialTheme.colorScheme
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 2f || h <= 2f || platterRadius <= 2f) return@Canvas
        val live = liveAccentProvider?.invoke()
        val darkMix = live?.darkMix ?: if (isDark) 1f else 0f
        val envPri = live?.primary ?: fallbackScheme.primary
        val envSec = live?.secondary ?: fallbackScheme.secondary
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader != null && frostLayer != null) {
            // Bake noise shader at 0.5x disc diameter (16px bucket) once per size/palette bucket and rotate on GPU.
            val side = (((platterRadius.roundToInt() + 8) / 16) * 16).coerceAtLeast(16)
            val darkQ = (darkMix * 15f).roundToInt()
            val priQ = quantizeColorRgb4(envPri)
            val secQ = quantizeColorRgb4(envSec)
            val layoutChanged = cacheKey[0] != side
            val colorChanged = cacheKey[1] != darkQ || cacheKey[2] != priQ || cacheKey[3] != secQ
            val nowNs = if (!layoutChanged && colorChanged) System.nanoTime() else 0L
            if (layoutChanged || (colorChanged && (lastColorBakeNs[0] == 0L || (nowNs - lastColorBakeNs[0]) >= 120_000_000L))) {
                val half = side * 0.5f
                shader.setFloatUniform("u_center", half, half)
                shader.setFloatUniform("u_radius", half)
                shader.setFloatUniform("u_angleRad", 0f)
                shader.setFloatUniform("u_isDark", darkMix)
                shader.setFloatUniform("u_lightTilt", 0f, 0f)
                shader.setFloatUniform("u_envPrimary", envPri.red, envPri.green, envPri.blue)
                shader.setFloatUniform("u_envSecondary", envSec.red, envSec.green, envSec.blue)
                nativePaint.shader = null
                nativePaint.shader = shader
                frostLayer.record(size = IntSize(side, side)) {
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.drawRect(0f, 0f, side.toFloat(), side.toFloat(), nativePaint)
                    }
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
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        AgslMoodBackdropCanvas(
            frameTickProvider = frameTickProvider,
            slotCountProvider = slotCountProvider,
            slotMoodsProvider = slotMoodsProvider,
            slotWeightsProvider = slotWeightsProvider,
            slotHighPulsesProvider = slotHighPulsesProvider,
            timeSecProvider = timeSecProvider,
            energyProvider = energyProvider,
            bassPulseProvider = bassPulseProvider,
            alphaProvider = alphaProvider,
            primaryColorProvider = primaryColorProvider,
            secondaryColorProvider = secondaryColorProvider,
            modifier = modifier,
        )
    } else {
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
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslMoodBackdropCanvas(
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
    val shader = remember { RuntimeShader(MOOD_OVERLAY_AGSL_SHADER) }
    val nativePaint = remember { Paint().apply { isAntiAlias = true } }
    val moodLayer = rememberGraphicsLayer()
    DisposableEffect(Unit) {
        onDispose { nativePaint.shader = null }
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
                    // Exact convex linear crossfade for premultiplied shaders: SrcOver then Plus!
                    nativePaint.blendMode = if (drawn == 0) android.graphics.BlendMode.SRC_OVER else android.graphics.BlendMode.PLUS
                    shader.setFloatUniform("u_res", sw, sh)
                    shader.setFloatUniform("u_mode", moods[i].toFloat())
                    shader.setFloatUniform("u_time", t)
                    shader.setFloatUniform("u_energy", energy)
                    shader.setFloatUniform("u_bassP", bassP)
                    shader.setFloatUniform("u_highP", highs[i])
                    shader.setFloatUniform("u_alpha", vis * w)
                    shader.setFloatUniform("u_pri", pri.red, pri.green, pri.blue)
                    shader.setFloatUniform("u_sec", sec.red, sec.green, sec.blue)
                    shader.setFloatUniform("u_hi", hi.red, hi.green, hi.blue)
                    nativePaint.shader = shader
                    nc.drawRect(0f, 0f, sw, sh, nativePaint)
                    drawn++
                }
                nativePaint.blendMode = android.graphics.BlendMode.SRC_OVER
            }
        }
        scale(scaleX = size.width / sw, scaleY = size.height / sh, pivot = Offset.Zero) {
            drawLayer(moodLayer)
        }
    }
}

actual fun supportsRaindropFxShader(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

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
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        AgslRaindropFxCanvas(
            simulator = simulator,
            frameTickProvider = frameTickProvider,
            alphaProvider = alphaProvider,
            stormWeightProvider = stormWeightProvider,
            flashProvider = flashProvider,
            primaryColorProvider = primaryColorProvider,
            modifier = modifier,
        )
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslRaindropFxCanvas(
    simulator: RaindropFxSimulator,
    frameTickProvider: () -> Int,
    alphaProvider: () -> Float,
    stormWeightProvider: () -> Float,
    flashProvider: () -> Float,
    primaryColorProvider: () -> Color,
    modifier: Modifier,
) {
    val bgBackdrop = LocalGlassBgBackdrop.current
    val shader = remember { RuntimeShader(RAINDROP_FX_COMPOSE_AGSL_SHADER) }
    val normalBmp = remember {
        val sz = 128
        Bitmap.createBitmap(bakeRaindropFxNormalPixels(sz), sz, sz, Bitmap.Config.ARGB_8888)
    }
    val fallbackBgBmp = remember {
        Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.rgb(18, 22, 30))
        }
    }
    // 8 cached ColorMatrixColorFilters scaling the B channel to encode drop size cleanly with zero allocations.
    val sizeFilters = remember {
        Array(8) { bucket ->
            val scaleB = (0.14f + (bucket / 7f) * 0.86f).coerceIn(0.14f, 1.0f)
            android.graphics.ColorMatrixColorFilter(
                android.graphics.ColorMatrix(
                    floatArrayOf(
                        1f, 0f, 0f, 0f, 0f,
                        0f, 1f, 0f, 0f, 0f,
                        0f, 0f, scaleB, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                ),
            )
        }
    }
    val eraseMatrixFilter = remember {
        // Tighten alpha threshold so only the inner solid body of falling drops wipes tracks cleanly.
        android.graphics.ColorMatrixColorFilter(
            android.graphics.ColorMatrix(
                floatArrayOf(
                    1f, 0f, 0f, 0f, 0f,
                    0f, 1f, 0f, 0f, 0f,
                    0f, 0f, 1f, 0f, 0f,
                    0f, 0f, 0f, 1.9f, -155f,
                ),
            ),
        )
    }
    val drawPaint = remember { Paint().apply { isFilterBitmap = true; isAntiAlias = true } }
    val erasePaint = remember {
        Paint().apply {
            isFilterBitmap = true
            blendMode = android.graphics.BlendMode.DST_OUT
            colorFilter = eraseMatrixFilter
        }
    }
    val decayPaint = remember {
        Paint().apply {
            blendMode = android.graphics.BlendMode.DST_IN
            color = android.graphics.Color.argb(254, 255, 255, 255)
        }
    }
    val mistAddPaint = remember {
        Paint().apply { blendMode = android.graphics.BlendMode.SRC_OVER }
    }
    val composePaint = remember { Paint().apply { isAntiAlias = false } }
    val dstRect = remember { android.graphics.RectF() }
    val bgMatrix = remember { android.graphics.Matrix() }

    val stateRef = remember {
        object {
            var simW = 0
            var simH = 0
            var mistW = 0
            var mistH = 0
            var dropletBmp: Bitmap? = null
            var raindropBmp: Bitmap? = null
            var mistBmp: Bitmap? = null
            var dropletCanvas: android.graphics.Canvas? = null
            var raindropCanvas: android.graphics.Canvas? = null
            var mistCanvas: android.graphics.Canvas? = null
            var dropletShader: android.graphics.BitmapShader? = null
            var raindropShader: android.graphics.BitmapShader? = null
            var mistShader: android.graphics.BitmapShader? = null
            var lastBgBmp: Bitmap? = null
            var lastBgShader: android.graphics.BitmapShader? = null
            var lastResetGen = -1
            var fadeCounter = 0

            fun disposeBuffers() {
                dropletBmp?.let { if (!it.isRecycled) it.recycle() }
                raindropBmp?.let { if (!it.isRecycled) it.recycle() }
                mistBmp?.let { if (!it.isRecycled) it.recycle() }
                dropletBmp = null
                raindropBmp = null
                mistBmp = null
                dropletCanvas = null
                raindropCanvas = null
                mistCanvas = null
                dropletShader = null
                raindropShader = null
                mistShader = null
                simW = 0
                simH = 0
                mistW = 0
                mistH = 0
            }

            fun ensureBuffers(vw: Float, vh: Float, resetGen: Int) {
                val targetSimW = (vw * 0.42f).roundToInt().coerceIn(160, 460)
                val targetSimH = (targetSimW * (vh / vw.coerceAtLeast(1f))).roundToInt().coerceIn(160, 820)
                val targetMistW = (vw * 0.22f).roundToInt().coerceIn(96, 240)
                val targetMistH = (targetMistW * (vh / vw.coerceAtLeast(1f))).roundToInt().coerceIn(96, 420)
                if (dropletBmp == null || simW != targetSimW || simH != targetSimH || lastResetGen != resetGen) {
                    disposeBuffers()
                    simW = targetSimW
                    simH = targetSimH
                    mistW = targetMistW
                    mistH = targetMistH
                    val dBmp = Bitmap.createBitmap(simW, simH, Bitmap.Config.ARGB_8888)
                    val rBmp = Bitmap.createBitmap(simW, simH, Bitmap.Config.ARGB_8888)
                    val mBmp = Bitmap.createBitmap(mistW, mistH, Bitmap.Config.ARGB_8888)
                    dropletBmp = dBmp
                    raindropBmp = rBmp
                    mistBmp = mBmp
                    dropletCanvas = android.graphics.Canvas(dBmp)
                    raindropCanvas = android.graphics.Canvas(rBmp)
                    mistCanvas = android.graphics.Canvas(mBmp)
                    dropletShader = android.graphics.BitmapShader(dBmp, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP)
                    raindropShader = android.graphics.BitmapShader(rBmp, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP)
                    mistShader = android.graphics.BitmapShader(mBmp, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP)
                    lastResetGen = resetGen
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            composePaint.shader = null
            stateRef.disposeBuffers()
            if (!normalBmp.isRecycled) normalBmp.recycle()
            if (!fallbackBgBmp.isRecycled) fallbackBgBmp.recycle()
        }
    }

    Canvas(modifier = modifier) {
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTickProvider()
        val vis = alphaProvider().coerceIn(0f, 1f)
        if (vis <= 0.01f || size.width <= 1f || size.height <= 1f) return@Canvas

        stateRef.ensureBuffers(size.width, size.height, simulator.resetGeneration)
        val dCanvas = stateRef.dropletCanvas ?: return@Canvas
        val rCanvas = stateRef.raindropCanvas ?: return@Canvas
        val mCanvas = stateRef.mistCanvas ?: return@Canvas
        val rBmp = stateRef.raindropBmp ?: return@Canvas
        val sw = stateRef.simW.toFloat()
        val sh = stateRef.simH.toFloat()
        val mw = stateRef.mistW.toFloat()
        val mh = stateRef.mistH.toFloat()
        val scaleX = sw / simulator.refWidth.coerceAtLeast(1f)
        val scaleY = sh / simulator.refHeight.coerceAtLeast(1f)

        // Pre-seed condensation droplets & light mist immediately on first visible frame.
        if (simulator.consumeInitialSeedFlag()) {
            drawPaint.colorFilter = sizeFilters[1]
            for (i in 0 until 72) {
                val h1 = ((i * 73856093) xor 0x5bd1e995) and 0x7fffffff
                val h2 = ((i * 19349663) xor 0x27d4eb2d) and 0x7fffffff
                val h3 = ((i * 83492791) xor 0x165667b1) and 0x7fffffff
                val dx = (h1 % 10000) / 10000f * sw
                val dy = (h2 % 10000) / 10000f * sh
                val ds = (10f + (h3 % 10000) / 10000f * 18f) * scaleX
                dstRect.set(dx - ds * 0.5f, dy - ds * 0.5f, dx + ds * 0.5f, dy + ds * 0.5f)
                dCanvas.drawBitmap(normalBmp, null, dstRect, drawPaint)
            }
            mCanvas.drawColor(android.graphics.Color.argb(95, 255, 255, 255))
        }

        // Pass 1: Stamp newly condensed background micro-droplets + very slow saturation fade.
        stateRef.fadeCounter++
        if (stateRef.fadeCounter >= 6) {
            stateRef.fadeCounter = 0
            dCanvas.drawRect(0f, 0f, sw, sh, decayPaint)
        }
        drawPaint.colorFilter = sizeFilters[0]
        val emit = simulator.newDropletsCount
        for (i in 0 until emit) {
            val dx = simulator.newDropletX[i] * scaleX
            val dy = simulator.newDropletY[i] * scaleY
            val rad = simulator.newDropletSize[i] * scaleX * 0.52f
            dstRect.set(dx - rad, dy - rad, dx + rad, dy + rad)
            dCanvas.drawBitmap(normalBmp, null, dstRect, drawPaint)
        }

        // Pass 2: Accumulate mist alpha slowly over the pane.
        val mistStep = (simulator.mistDelta * 255f).roundToInt().coerceIn(0, 8)
        if (mistStep > 0) {
            mistAddPaint.color = android.graphics.Color.argb(mistStep, 255, 255, 255)
            mCanvas.drawRect(0f, 0f, mw, mh, mistAddPaint)
        }

        // Pass 3: Render dynamic simulated falling raindrops (normal RG + size bucket in B).
        rCanvas.drawColor(android.graphics.Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
        val drops = simulator.drops
        for (i in 0 until drops.size) {
            val d = drops[i]
            val rx = d.x * scaleX
            val ry = d.y * scaleY
            val halfW = (d.sizeX * scaleX * 0.52f).coerceAtLeast(1.5f)
            val halfH = (d.sizeY * scaleY * 0.52f).coerceAtLeast(1.5f)
            val bucket = ((d.sizeX / 96f) * 7f).roundToInt().coerceIn(0, 7)
            drawPaint.colorFilter = sizeFilters[bucket]
            dstRect.set(rx - halfW, ry - halfH, rx + halfW, ry + halfH)
            rCanvas.drawBitmap(normalBmp, null, dstRect, drawPaint)
        }
        drawPaint.colorFilter = null

        // Erase pass (raindrop-fx erase.glsl): wipe clear tracks through micro-droplets & mist behind falling drops.
        dCanvas.drawBitmap(rBmp, 0f, 0f, erasePaint)
        dstRect.set(0f, 0f, mw, mh)
        mCanvas.drawBitmap(rBmp, null, dstRect, erasePaint)

        // Pass 4: Bind live ambient backdrop (`u_bg`) + simulation textures & draw composed refraction shader.
        val liveBg = (bgBackdrop?.staticBitmap as? Bitmap)?.takeIf { !it.isRecycled && it.width > 1 && it.height > 1 }
            ?: fallbackBgBmp
        val bgShader = if (stateRef.lastBgBmp === liveBg && stateRef.lastBgShader != null) {
            stateRef.lastBgShader!!
        } else {
            android.graphics.BitmapShader(liveBg, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP).also {
                stateRef.lastBgBmp = liveBg
                stateRef.lastBgShader = it
            }
        }
        bgMatrix.setScale(size.width / liveBg.width.toFloat(), size.height / liveBg.height.toFloat())
        bgShader.setLocalMatrix(bgMatrix)

        val stormW = stormWeightProvider().coerceIn(0f, 1f)
        val pri = primaryColorProvider()
        val hi = lerp(pri, Color.White, 0.72f)
        val refractBase = RaindropFxOptions.Rain.refractBase + (RaindropFxOptions.Storm.refractBase - RaindropFxOptions.Rain.refractBase) * stormW
        val refractScale = RaindropFxOptions.Rain.refractScale + (RaindropFxOptions.Storm.refractScale - RaindropFxOptions.Rain.refractScale) * stormW
        val mistAlpha = RaindropFxOptions.Rain.mistAlpha + (RaindropFxOptions.Storm.mistAlpha - RaindropFxOptions.Rain.mistAlpha) * stormW

        shader.setInputShader("u_bg", bgShader)
        shader.setInputShader("u_raindropTex", stateRef.raindropShader!!)
        shader.setInputShader("u_dropletTex", stateRef.dropletShader!!)
        shader.setInputShader("u_mistTex", stateRef.mistShader!!)
        shader.setFloatUniform("u_res", size.width, size.height)
        shader.setFloatUniform("u_simScale", sw / size.width, sh / size.height)
        shader.setFloatUniform("u_mistScale", mw / size.width, mh / size.height)
        shader.setFloatUniform("u_alpha", vis)
        shader.setFloatUniform("u_refractBase", refractBase)
        shader.setFloatUniform("u_refractScale", refractScale)
        shader.setFloatUniform("u_mistAlpha", mistAlpha)
        shader.setFloatUniform("u_flash", flashProvider().coerceIn(0f, 1f))
        shader.setFloatUniform("u_pri", pri.red, pri.green, pri.blue)
        shader.setFloatUniform("u_hi", hi.red, hi.green, hi.blue)
        composePaint.shader = shader
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, composePaint)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
actual fun PlatformDisableSystemOverscroll(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalOverscrollConfiguration provides null, content = content)
}

actual fun androidx.compose.ui.graphics.ImageBitmap.encodeToPngBytes(): ByteArray? = runCatching {
    val src = android.graphics.Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(width * height)
    readPixels(pixels)
    src.setPixels(pixels, 0, width, 0, 0, width, height)
    try {
        java.io.ByteArrayOutputStream().use { out ->
            if (!src.compress(Bitmap.CompressFormat.PNG, 96, out)) return@runCatching null
            out.toByteArray()
        }
    } finally {
        if (!src.isRecycled) src.recycle()
    }
}.getOrNull()

actual fun createArgbImageBitmap(width: Int, height: Int, pixels: IntArray): androidx.compose.ui.graphics.ImageBitmap {
    val bmp = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    return bmp.asImageBitmap()
}
