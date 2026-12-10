package com.platter.music.platform

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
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
import androidx.compose.runtime.State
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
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
import com.platter.music.ui.components.DiscMedalStyle
import com.platter.music.ui.components.FallbackBeatWaterRipplesCanvas
import com.platter.music.ui.components.MAX_WATER_RIPPLES
import com.platter.music.ui.components.VINYL_DISC_AGSL_SHADER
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
import com.platter.music.platform.LocalPlatterAnimationsActive
import kotlin.math.PI
import kotlin.math.abs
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
    var lastUsedDownscaledBlur: Boolean = false,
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
    var cachedBlurWasScaled: Boolean = false,
    var cachedBlurEffect: RenderEffect? = null,
    var cachedScaledBlurComposeEffect: androidx.compose.ui.graphics.RenderEffect? = null,
    var effect: androidx.compose.ui.graphics.RenderEffect? = null,
    var lastRecordNanos: Long = 0L,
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
    backdropMinIntervalMs: Long,
    freezeBackdropProvider: (() -> Boolean)?,
): Modifier? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || backdrop == null) {
        return null
    }
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val panelLayer = rememberGraphicsLayer()
    val blurLayer = rememberGraphicsLayer()
    val runtimeShader = remember { RuntimeShader(LIQUID_GLASS_AGSL_SHADER) }
    val cachedEffect = remember { CachedAndroidGlassEffect() }
    var panelBasePos by remember { mutableStateOf(Offset.Zero) }
    val latestTranslationOffsetProvider by rememberUpdatedState(translationOffsetProvider)
    val latestFreezeBackdropProvider by rememberUpdatedState(freezeBackdropProvider)

    val cornerPx = with(density) { cornerRadius.toPx() }
    val blurPx = with(density) { blurRadius.toPx() }
    val thicknessPx = with(density) { refractionThickness.toPx() }
    val densityValue = density.density
    val tintArgb = effectiveTint.toArgb()

    DisposableEffect(panelLayer, blurLayer) {
        onDispose {
            panelLayer.renderEffect = null
            blurLayer.renderEffect = null
            cachedEffect.effect = null
            cachedEffect.cachedBlurEffect = null
            cachedEffect.cachedScaledBlurComposeEffect = null
        }
    }

    return Modifier
        .onGloballyPositioned { coords ->
            if (latestFreezeBackdropProvider?.invoke() == true && panelBasePos != Offset.Zero) {
                return@onGloballyPositioned
            }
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
                val useDownscaledPreBlur = blurPx > 0.5f && w >= 120 && h >= 100

                val nowNs = if (backdropMinIntervalMs > 0L) System.nanoTime() else 0L
                val geometryOrSizeChanged = cachedEffect.lastRecordedW != w ||
                    cachedEffect.lastRecordedH != h ||
                    cachedEffect.lastUsedDownscaledBlur != useDownscaledPreBlur ||
                    kotlin.math.abs(dx - cachedEffect.lastDx) > 0.25f ||
                    kotlin.math.abs(dy - cachedEffect.lastDy) > 0.25f
                val versionChanged = cachedEffect.lastBackdropVersion != backdropVersion
                val intervalElapsed = backdropMinIntervalMs <= 0L ||
                    cachedEffect.lastRecordNanos == 0L ||
                    (nowNs - cachedEffect.lastRecordNanos) >= backdropMinIntervalMs * 1_000_000L
                val isBackdropFrozen = latestFreezeBackdropProvider?.invoke() == true &&
                    cachedEffect.effect != null &&
                    cachedEffect.lastRecordedW == w &&
                    cachedEffect.lastRecordedH == h

                if (useDownscaledPreBlur) {
                    val blurScale = 0.38f
                    val bw = (w * blurScale).roundToInt().coerceAtLeast(2)
                    val bh = (h * blurScale).roundToInt().coerceAtLeast(2)
                    val sx = bw.toFloat() / w.toFloat()
                    val sy = bh.toFloat() / h.toFloat()
                    val scaledBlurPx = (blurPx * blurScale).coerceAtLeast(1f)
                    if (!cachedEffect.cachedBlurWasScaled ||
                        kotlin.math.abs(cachedEffect.cachedBlurPx - blurPx) > 0.25f ||
                        cachedEffect.cachedScaledBlurComposeEffect == null
                    ) {
                        val ce = RenderEffect.createBlurEffect(scaledBlurPx, scaledBlurPx, Shader.TileMode.CLAMP)
                            .asComposeRenderEffect()
                        cachedEffect.cachedBlurEffect = null
                        cachedEffect.cachedBlurWasScaled = true
                        cachedEffect.cachedBlurPx = blurPx
                        cachedEffect.cachedScaledBlurComposeEffect = ce
                    }
                    if (blurLayer.renderEffect !== cachedEffect.cachedScaledBlurComposeEffect) {
                        blurLayer.renderEffect = cachedEffect.cachedScaledBlurComposeEffect
                    }
                    if (!isBackdropFrozen && (geometryOrSizeChanged || (versionChanged && intervalElapsed))) {
                        blurLayer.record(size = IntSize(bw, bh)) {
                            scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                                translate(left = -dx, top = -dy) {
                                    drawLayer(backdrop.layer)
                                }
                            }
                        }
                        panelLayer.record(size = IntSize(w, h)) {
                            scale(scaleX = 1f / sx, scaleY = 1f / sy, pivot = Offset.Zero) {
                                drawLayer(blurLayer)
                            }
                        }
                        cachedEffect.lastBackdropVersion = backdropVersion
                        cachedEffect.lastRecordedW = w
                        cachedEffect.lastRecordedH = h
                        cachedEffect.lastUsedDownscaledBlur = true
                        cachedEffect.lastDx = dx
                        cachedEffect.lastDy = dy
                        cachedEffect.lastRecordNanos = nowNs
                    }
                } else {
                    if (!isBackdropFrozen && (geometryOrSizeChanged || (versionChanged && intervalElapsed))) {
                        panelLayer.record(size = IntSize(w, h)) {
                            translate(left = -dx, top = -dy) {
                                drawLayer(backdrop.layer)
                            }
                        }
                        cachedEffect.lastBackdropVersion = backdropVersion
                        cachedEffect.lastRecordedW = w
                        cachedEffect.lastRecordedH = h
                        cachedEffect.lastUsedDownscaledBlur = false
                        cachedEffect.lastDx = dx
                        cachedEffect.lastDy = dy
                        cachedEffect.lastRecordNanos = nowNs
                    }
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
                    cachedEffect.lastUsedDownscaledBlur != useDownscaledPreBlur ||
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
                    val composedEffect = if (!useDownscaledPreBlur && blurPx > 0.5f) {
                        val blurEffect = if (!cachedEffect.cachedBlurWasScaled &&
                            cachedEffect.cachedBlurEffect != null &&
                            cachedEffect.cachedBlurPx == blurPx
                        ) {
                            cachedEffect.cachedBlurEffect!!
                        } else {
                            RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP).also {
                                cachedEffect.cachedBlurEffect = it
                                cachedEffect.cachedBlurWasScaled = false
                                cachedEffect.cachedBlurPx = blurPx
                                cachedEffect.cachedScaledBlurComposeEffect = null
                            }
                        }
                        RenderEffect.createChainEffect(shaderEffect, blurEffect)
                    } else {
                        if (!useDownscaledPreBlur) {
                            cachedEffect.cachedBlurEffect = null
                            cachedEffect.cachedBlurWasScaled = false
                            cachedEffect.cachedBlurPx = -1f
                            cachedEffect.cachedScaledBlurComposeEffect = null
                        }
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

private object AndroidVinylTextureCache {
    private val lock = Any()
    private val bitmapCache = HashMap<String, Bitmap?>()
    private val imageBitmapCache = HashMap<String, ImageBitmap?>()
    private val shaderCache = HashMap<String, BitmapShader?>()

    const val TEX_SIZE = 768f
    const val SPINDLE_TEX_SIZE = 256f

    private fun loadBitmap(path: String): Bitmap? = synchronized(lock) {
        if (bitmapCache.containsKey(path)) return bitmapCache[path]
        val bmp = runCatching {
            val stream = AndroidVinylTextureCache::class.java.classLoader?.getResourceAsStream(path)
                ?: return@runCatching null
            val opts = BitmapFactory.Options().apply {
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            stream.use { BitmapFactory.decodeStream(it, null, opts) }
        }.getOrNull()
        bitmapCache[path] = bmp
        bmp
    }

    fun imageBitmap(path: String): ImageBitmap? = synchronized(lock) {
        if (imageBitmapCache.containsKey(path)) return imageBitmapCache[path]
        val ib = loadBitmap(path)?.asImageBitmap()
        imageBitmapCache[path] = ib
        ib
    }

    fun shader(path: String): BitmapShader? = synchronized(lock) {
        if (shaderCache.containsKey(path)) return shaderCache[path]
        val bmp = loadBitmap(path) ?: run {
            shaderCache[path] = null
            return null
        }
        val sh = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                filterMode = BitmapShader.FILTER_MODE_LINEAR
            }
        }
        shaderCache[path] = sh
        sh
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
            override fun onSensorChanged(event: SensorEvent) {
                val tx = (-event.values[0] / 9.81f).coerceIn(-0.42f, 0.42f)
                val ty = ((event.values[1] - 4.5f) / 9.81f).coerceIn(-0.42f, 0.42f)
                curX += (tx - curX) * 0.16f
                curY += (ty - curY) * 0.16f
                val prev = tiltState.value
                if (abs(curX - prev.x) > 0.002f || abs(curY - prev.y) > 0.002f) {
                    tiltState.value = Offset(curX, curY)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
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
    translationXProvider: () -> Float,
    freezeBackdropProvider: () -> Boolean,
    modifier: Modifier,
) {
    val hasAgslShaders = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        remember { AndroidVinylTextureCache.hasFullShaders }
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
            translationXProvider = translationXProvider,
            freezeBackdropProvider = freezeBackdropProvider,
            modifier = modifier,
        )
    } else {
        FallbackAndroidVinylDiscSurface(
            platterCenter = platterCenter,
            platterRadius = platterRadius,
            platterAngleProvider = platterAngleProvider,
            medalStyle = medalStyle,
            lightTiltProvider = lightTiltProvider,
            envColor = envColor,
            envSecondaryColor = envSecondaryColor,
            isDark = isDark,
            modifier = modifier,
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
    translationXProvider: () -> Float,
    freezeBackdropProvider: () -> Boolean,
    modifier: Modifier,
) {
    val shader = remember { runCatching { RuntimeShader(VINYL_DISC_AGSL_SHADER) }.getOrNull() }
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
            modifier = modifier,
        )
        return
    }
    val moderateGlass = LocalModerateGlass.current
    val discBackdrop = LocalGlassDiscBackdrop.current
    val bgBackdrop = LocalGlassBgBackdrop.current
    val density = LocalDensity.current
    val blurScale = 0.38f
    val blurPx = with(density) { 14.dp.toPx() }
    val scaledBlurComposeEffect = remember(blurPx) {
        val spx = (blurPx * blurScale).coerceAtLeast(1f)
        RenderEffect.createBlurEffect(spx, spx, Shader.TileMode.CLAMP).asComposeRenderEffect()
    }
    val blurredRingLayer = rememberGraphicsLayer()
    val cacheInt = remember { intArrayOf(-1, -1, -1) }
    val cachePos = remember { floatArrayOf(Float.NaN, Float.NaN) }
    val lastRecordNanos = remember { longArrayOf(0L) }
    var discBasePos by remember { mutableStateOf(Offset.Zero) }
    val ringClipPath = remember { Path().apply { fillType = PathFillType.EvenOdd } }
    val clipCache = remember { floatArrayOf(Float.NaN, Float.NaN, Float.NaN) }
    val latestTranslationX by rememberUpdatedState(translationXProvider)
    val latestFreezeBackdrop by rememberUpdatedState(freezeBackdropProvider)
    DisposableEffect(blurredRingLayer) {
        onDispose { blurredRingLayer.renderEffect = null }
    }
    val nativePaint = remember {
        Paint().apply {
            isAntiAlias = true
            isFilterBitmap = true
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
            if (latestFreezeBackdrop() && discBasePos != Offset.Zero) return@onGloballyPositioned
            val base = coords.positionInRoot() - Offset(latestTranslationX(), 0f)
            if (abs(base.x - discBasePos.x) > 0.5f || abs(base.y - discBasePos.y) > 0.5f) {
                discBasePos = base
            }
        },
    ) {
        val w = size.width.toInt()
        val h = size.height.toInt()
        if (w <= 1 || h <= 1 || platterRadius <= 1f) return@Canvas
        val vAlb = AndroidVinylTextureCache.shader("textures/vinyl_albedo.png") ?: return@Canvas
        val vNorm = AndroidVinylTextureCache.shader("textures/vinyl_normal.png") ?: return@Canvas
        val rNorm = AndroidVinylTextureCache.shader("textures/ring_normal.png") ?: return@Canvas
        val rAlb = medalStyle?.let { AndroidVinylTextureCache.shader(AndroidVinylTextureCache.ringPath(it)) } ?: vAlb

        val angleRad = Math.toRadians(platterAngleProvider().toDouble()).toFloat()
        val tilt = lightTiltProvider()

        val activeBackdrop = if (!moderateGlass) {
            discBackdrop?.takeIf {
                it.isReady && it.layer.size.width > 0 && it.layer.size.height > 0
            } ?: bgBackdrop?.takeIf {
                it.isReady && it.layer.size.width > 0 && it.layer.size.height > 0
            }
        } else {
            null
        }

        if (activeBackdrop != null) {
            val bw = (w * blurScale).roundToInt().coerceAtLeast(2)
            val bh = (h * blurScale).roundToInt().coerceAtLeast(2)
            val sx = bw.toFloat() / w.toFloat()
            val sy = bh.toFloat() / h.toFloat()
            if (blurredRingLayer.renderEffect !== scaledBlurComposeEffect) {
                blurredRingLayer.renderEffect = scaledBlurComposeEffect
            }
            val version = activeBackdrop.frameVersion
            val dx = (discBasePos.x + latestTranslationX()) - activeBackdrop.rootPosition.x
            val dy = discBasePos.y - activeBackdrop.rootPosition.y
            val geomChanged = cacheInt[1] != bw ||
                cacheInt[2] != bh ||
                abs(dx - cachePos[0]) > 0.5f ||
                abs(dy - cachePos[1]) > 0.5f
            val nowNs = System.nanoTime()
            val intervalElapsed = lastRecordNanos[0] == 0L || (nowNs - lastRecordNanos[0]) >= 64_000_000L
            val frozenDuringFlip = latestFreezeBackdrop() && cacheInt[1] == bw && cacheInt[2] == bh
            if (!frozenDuringFlip && (geomChanged || (cacheInt[0] != version && intervalElapsed))) {
                blurredRingLayer.record(size = IntSize(bw, bh)) {
                    scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                        translate(left = -dx, top = -dy) {
                            drawLayer(activeBackdrop.layer)
                        }
                    }
                }
                cacheInt[0] = version
                cacheInt[1] = bw
                cacheInt[2] = bh
                cachePos[0] = dx
                cachePos[1] = dy
                lastRecordNanos[0] = nowNs
            }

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

            clipPath(ringClipPath) {
                scale(scaleX = 1f / sx, scaleY = 1f / sy, pivot = Offset.Zero) {
                    drawLayer(blurredRingLayer)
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
        shader.setFloatUniform("uIsDark", if (isDark) 1f else 0f)
        shader.setFloatUniform("uEnvColor", envColor.red, envColor.green, envColor.blue)
        shader.setFloatUniform("uEnvSecondary", envSecondaryColor.red, envSecondaryColor.green, envSecondaryColor.blue)

        nativePaint.shader = null
        nativePaint.shader = shader
        val boundR = platterRadius * 1.015f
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
    val hasAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        remember { AndroidVinylTextureCache.hasSpindleShaders }
    if (hasAgsl) {
        AgslVinylSpindleOverlay(
            platterCenter = platterCenter,
            spindleOuterRadius = spindleOuterRadius,
            lightTiltProvider = lightTiltProvider,
            modifier = modifier,
        )
    } else {
        val spindleBmp = remember { AndroidVinylTextureCache.imageBitmap("textures/spindle_albedo.png") }
        Canvas(modifier = modifier) {
            drawFallbackVinylSpindle(
                spindleBitmap = spindleBmp,
                platterCenter = platterCenter,
                spindleOuterRadius = spindleOuterRadius,
                lightTilt = lightTiltProvider(),
            )
        }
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
    val nativePaint = remember {
        Paint().apply {
            isAntiAlias = true
            isFilterBitmap = true
        }
    }
    Canvas(modifier = modifier) {
        if (size.width <= 1f || size.height <= 1f || spindleOuterRadius <= 1f) return@Canvas
        val spAlb = AndroidVinylTextureCache.shader("textures/spindle_albedo.png") ?: return@Canvas
        val spNorm = AndroidVinylTextureCache.shader("textures/spindle_normal.png") ?: return@Canvas
        val tilt = lightTiltProvider()

        shader.setInputShader("uSpindleAlbedo", spAlb)
        shader.setInputShader("uSpindleNormal", spNorm)
        shader.setFloatUniform("uCenter", platterCenter.x, platterCenter.y)
        shader.setFloatUniform("uRadius", spindleOuterRadius)
        shader.setFloatUniform("uTexSize", AndroidVinylTextureCache.SPINDLE_TEX_SIZE)
        shader.setFloatUniform("uLightTilt", tilt.x, tilt.y)

        nativePaint.shader = null
        nativePaint.shader = shader
        val boundR = spindleOuterRadius * 1.04f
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

private val RIPPLE_UNIFORM_NAMES = arrayOf(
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
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        AgslBeatWaterRipplesCanvas(
            ringDataProvider = ringDataProvider,
            ringCountProvider = ringCountProvider,
            frameTickProvider = frameTickProvider,
            timeSecProvider = timeSecProvider,
            energyProvider = energyProvider,
            highEnergyProvider = highEnergyProvider,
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
    timeSecProvider: () -> Float,
    energyProvider: () -> Float,
    highEnergyProvider: () -> Float,
    originPxProvider: () -> Offset,
    rippleColor: Color,
    isDark: Boolean,
    modifier: Modifier,
) {
    val moderateGlass = LocalModerateGlass.current
    val bgBackdrop = LocalGlassBgBackdrop.current
    val refractShader = remember { runCatching { RuntimeShader(WATER_SURFACE_REFRACT_AGSL_SHADER) }.getOrNull() }
    val overlayShader = remember { RuntimeShader(BEAT_RIPPLES_AGSL_SHADER) }
    val waterLayer = rememberGraphicsLayer()
    val layerCacheState = remember { intArrayOf(-1, -1, -1) }
    val nativePaint = remember { Paint() }
    val ringParams = remember { FloatArray(MAX_WATER_RIPPLES * 4) }
    DisposableEffect(waterLayer) {
        onDispose { waterLayer.renderEffect = null }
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

        val canRefract = !moderateGlass &&
            refractShader != null &&
            bgBackdrop != null &&
            bgBackdrop.isReady &&
            bgBackdrop.layer.size.width > 0 &&
            bgBackdrop.layer.size.height > 0

        if (canRefract) {
            val backdrop = bgBackdrop!!
            val shader = refractShader!!
            // Run fullscreen refracting water shader at 0.45x scale (visually lossless over 34dp-blurred bg, ~5x fewer pixels)
            val waterScale = 0.45f
            val sw = (w * waterScale).roundToInt().coerceAtLeast(2)
            val sh = (h * waterScale).roundToInt().coerceAtLeast(2)
            val sx = sw.toFloat() / w.toFloat()
            val sy = sh.toFloat() / h.toFloat()
            @Suppress("UNUSED_VARIABLE")
            val version = backdrop.frameVersion
            if (layerCacheState[0] != version || layerCacheState[1] != sw || layerCacheState[2] != sh) {
                waterLayer.record(size = IntSize(sw, sh)) {
                    scale(scaleX = sx, scaleY = sy, pivot = Offset.Zero) {
                        drawLayer(backdrop.layer)
                    }
                }
                layerCacheState[0] = version
                layerCacheState[1] = sw
                layerCacheState[2] = sh
            }
            computeWaterRippleParams(ringDataProvider(), count, sw.toFloat(), sh.toFloat(), ringParams)
            shader.setFloatUniform("u_resolution", sw.toFloat(), sh.toFloat())
            shader.setFloatUniform("u_center", center.x * sx, center.y * sy)
            shader.setFloatUniform("u_rippleColor", rippleColor.red, rippleColor.green, rippleColor.blue)
            shader.setFloatUniform("u_isDark", if (isDark) 1f else 0f)
            shader.setFloatUniform("u_time", timeSec)
            shader.setFloatUniform("u_energy", energy)
            shader.setFloatUniform("u_highEnergy", highEnergy)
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
            waterLayer.renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "u_bg").asComposeRenderEffect()
            scale(scaleX = 1f / sx, scaleY = 1f / sy, pivot = Offset.Zero) {
                drawLayer(waterLayer)
            }
        } else {
            computeWaterRippleParams(ringDataProvider(), count, size.width, size.height, ringParams)
            overlayShader.setFloatUniform("u_center", center.x, center.y)
            overlayShader.setFloatUniform("u_rippleColor", rippleColor.red, rippleColor.green, rippleColor.blue)
            overlayShader.setFloatUniform("u_isDark", if (isDark) 1f else 0f)
            overlayShader.setFloatUniform("u_time", timeSec)
            overlayShader.setFloatUniform("u_energy", energy)
            overlayShader.setFloatUniform("u_highEnergy", highEnergy)
            for (i in 0 until MAX_WATER_RIPPLES) {
                val p = i * 4
                overlayShader.setFloatUniform(
                    RIPPLE_UNIFORM_NAMES[i],
                    ringParams[p],
                    ringParams[p + 1],
                    ringParams[p + 2],
                    ringParams[p + 3],
                )
            }
            nativePaint.shader = null
            nativePaint.shader = overlayShader
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, nativePaint)
            }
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
