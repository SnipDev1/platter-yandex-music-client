package com.platter.music.platform

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.platter.music.ui.auth.extractTokenFromOAuthRedirect
import com.platter.music.ui.components.DISC_RIM_FIRE_AGSL_SHADER
import com.platter.music.ui.components.FIRE_AGSL_SHADER
import com.platter.music.ui.components.FallbackCanvasFireOverlay
import com.platter.music.ui.components.FallbackVinylRimFireRing
import com.platter.music.ui.components.FireStyle
import com.platter.music.ui.components.smoothExp
import com.platter.music.ui.theme.LIQUID_GLASS_AGSL_SHADER
import com.platter.music.ui.theme.LiquidGlassBackdrop
import com.platter.music.ui.theme.LocalPlatterStrings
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

actual fun supportsAmbientImageBlur(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

actual fun Modifier.platformAmbientBlur(radius: Dp): Modifier = this.blur(radius)

private class CachedAndroidGlassEffect(
    var w: Int = -1,
    var h: Int = -1,
    var cornerPx: Float = -1f,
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

private class AndroidGlassPosRef(var value: Offset = Offset.Zero)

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
): Modifier? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || backdrop == null) {
        return null
    }
    return Modifier.composed {
        val density = LocalDensity.current
        val panelLayer = rememberGraphicsLayer()
        val runtimeShader = remember { RuntimeShader(LIQUID_GLASS_AGSL_SHADER) }
        val cachedEffect = remember { CachedAndroidGlassEffect() }
        val panelPosRef = remember { AndroidGlassPosRef() }

        val cornerPx = with(density) { cornerRadius.toPx() }
        val blurPx = with(density) { blurRadius.toPx() }
        val thicknessPx = with(density) { refractionThickness.toPx() }
        val tintArgb = effectiveTint.toArgb()

        DisposableEffect(panelLayer) {
            onDispose {
                panelLayer.renderEffect = null
                cachedEffect.effect = null
                cachedEffect.cachedBlurEffect = null
            }
        }

        this
            .onGloballyPositioned { coords ->
                panelPosRef.value = coords.positionInRoot()
            }
            .clip(shape)
            .drawWithContent {
                val w = size.width.toInt()
                val h = size.height.toInt()
                val sourceReady = backdrop.isReady &&
                    backdrop.layer.size.width > 0 &&
                    backdrop.layer.size.height > 0 &&
                    w > 1 && h > 1

                if (sourceReady) {
                    val panelPos = panelPosRef.value
                    val dx = panelPos.x - backdrop.rootPosition.x
                    val dy = panelPos.y - backdrop.rootPosition.y

                    panelLayer.record(size = IntSize(w, h)) {
                        translate(left = -dx, top = -dy) {
                            drawLayer(backdrop.layer)
                        }
                    }

                    val paramsChanged = cachedEffect.effect == null ||
                        cachedEffect.w != w ||
                        cachedEffect.h != h ||
                        cachedEffect.cornerPx != cornerPx ||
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
                        runtimeShader.setFloatUniform("u_resolution", size.width, size.height)
                        runtimeShader.setFloatUniform("u_cornerRadius", cornerPx)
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
                        val blurEffect = if (blurPx > 0.5f) {
                            val existing = cachedEffect.cachedBlurEffect
                            if (existing != null && cachedEffect.cachedBlurPx == blurPx) {
                                existing
                            } else {
                                RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP).also {
                                    cachedEffect.cachedBlurPx = blurPx
                                    cachedEffect.cachedBlurEffect = it
                                }
                            }
                        } else {
                            cachedEffect.cachedBlurPx = 0f
                            cachedEffect.cachedBlurEffect = null
                            null
                        }
                        val composedEffect = if (blurEffect != null) {
                            RenderEffect.createChainEffect(shaderEffect, blurEffect)
                        } else {
                            shaderEffect
                        }
                        val nextComposeEffect = composedEffect.asComposeRenderEffect()
                        cachedEffect.w = w
                        cachedEffect.h = h
                        cachedEffect.cornerPx = cornerPx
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
                    drawLayer(panelLayer)
                } else {
                    drawRect(color = effectiveTint)
                }

                drawContent()
            }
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
    circularOverflow: Boolean,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        AgslFireOverlay(
            modifier = modifier,
            style = style,
            energyProvider = energyProvider,
            subtle = subtle,
            featherBottom = featherBottom,
            edgeToEdge = edgeToEdge,
            circularOverflow = circularOverflow,
        )
    } else {
        FallbackCanvasFireOverlay(
            modifier = modifier,
            style = style,
            energyProvider = energyProvider,
            subtle = subtle,
            featherBottom = featherBottom,
            edgeToEdge = edgeToEdge,
            circularOverflow = circularOverflow,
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
    circularOverflow: Boolean,
) {
    val animationsActive = LocalPlatterAnimationsActive.current
    val shader = remember { RuntimeShader(FIRE_AGSL_SHADER) }
    val nativePaint = remember { Paint() }
    var timeSec by remember { mutableFloatStateOf(0f) }
    var smoothedEnergy by remember { mutableFloatStateOf(0f) }
    val latestEnergyProvider by rememberUpdatedState(energyProvider)

    LaunchedEffect(animationsActive) {
        if (!animationsActive) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) / 1_000_000_000.0f).coerceIn(0.001f, 0.05f)
                lastNanos = nanos
                timeSec += dt
                val raw = latestEnergyProvider().coerceIn(0f, 1f)
                smoothedEnergy = smoothExp(smoothedEnergy, raw, ratePerSec = 9.0f, dtSec = dt)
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
    val edgeFeatherVal = if (edgeToEdge) 0.0f else 0.032f
    val circularVal = if (circularOverflow) 1f else 0f
    Canvas(modifier = modifier) {
        if (size.width <= 1f || size.height <= 1f) return@Canvas
        shader.setFloatUniform("iResolution", size.width, size.height)
        shader.setFloatUniform("iTime", timeSec)
        shader.setFloatUniform("iEnergy", smoothedEnergy)
        shader.setFloatUniform("iPalette", paletteVal)
        shader.setFloatUniform("iIntensity", intensityVal)
        shader.setFloatUniform("iFeatherBottom", featherBottomVal)
        shader.setFloatUniform("iEdgeFeather", edgeFeatherVal)
        shader.setFloatUniform("iCircularOverflow", circularVal)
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
                anim.timeSec += dt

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
        val bleed = platterRadius * 0.25f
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
        nativePaint.shader = null
        nativePaint.shader = shader
        nativePaint.strokeWidth = platterRadius * 0.30f
        translate(left = -bleed, top = -bleed) {
            drawIntoCanvas { canvas ->
                // Draw as an annular ring over the rim band so GPU skips disc interior & square corners (~80% fewer fragments).
                canvas.nativeCanvas.drawCircle(cx, cy, platterRadius * 1.08f, nativePaint)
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
    var captured by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background)
            .systemBarsPadding(),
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
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = strings.close, tint = colorScheme.onSurface)
            }
        }

        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = object : WebViewClient() {
                        private fun inspectUrl(url: String?): Boolean {
                            if (captured || url.isNullOrBlank()) return false
                            val token = extractTokenFromOAuthRedirect(url)
                            if (!token.isNullOrBlank()) {
                                captured = true
                                onTokenCaptured(token)
                                return true
                            }
                            return false
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean = inspectUrl(request?.url?.toString())

                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            inspectUrl(url)
                        }

                        override fun doUpdateVisitedHistory(
                            view: WebView?,
                            url: String?,
                            isReload: Boolean,
                        ) {
                            inspectUrl(url)
                        }
                    }
                    loadUrl(oauthUrl)
                }
            },
            onRelease = { view ->
                view.stopLoading()
                view.webViewClient = WebViewClient()
                view.destroy()
            },
        )
    }
}
