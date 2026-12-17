package com.platter.music.ui.theme

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.platter.music.domain.model.AppLanguage
import com.platter.music.domain.model.ThemeMode
import com.platter.music.platform.platformDynamicColorScheme
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

@Immutable
data class PlatterDeckColors(
    val plinthSurface: Color,
    val platterRim: Color,
    val strobeTicks: Color,
    val vinylBody: Color,
    val vinylGrooveDark: Color,
    val vinylGrooveLight: Color,
    val vinylOuterRim: Color,
    val tonearmSilver: Color,
    val tonearmPivotCap: Color,
    val tonearmCounterweight: Color,
    val tonearmHeadshell: Color,
    val restPostSocket: Color,
    val spindleHole: Color,
    val isDark: Boolean,
)

private val DarkDeckColors = PlatterDeckColors(
    plinthSurface = Color(0xFF16181C),
    platterRim = Color(0xFF23272F),
    strobeTicks = Color(0xFF434A57),
    vinylBody = Color(0xFF0A0B0D),
    vinylGrooveDark = Color(0xFF14171C),
    vinylGrooveLight = Color(0xFF1F232A),
    vinylOuterRim = Color(0xFF2D323B),
    tonearmSilver = Color(0xFFD6DBE4),
    tonearmPivotCap = Color(0xFFD5DAE3),
    tonearmCounterweight = Color(0xFF3E4450),
    tonearmHeadshell = Color(0xFF1F232B),
    restPostSocket = Color(0xFF262A32),
    spindleHole = Color(0xFF0E0F11),
    isDark = true,
)

private val LightDeckColors = PlatterDeckColors(
    plinthSurface = Color(0xFFF1F2F6),
    platterRim = Color(0xFFD4D8E2),
    strobeTicks = Color(0xFF8D94A3),
    vinylBody = Color(0xFF0E1014),
    vinylGrooveDark = Color(0xFF1E222A),
    vinylGrooveLight = Color(0xFF2A303B),
    vinylOuterRim = Color(0xFF3A414E),
    tonearmSilver = Color(0xFF4E5562),
    tonearmPivotCap = Color(0xFFE5E8F0),
    tonearmCounterweight = Color(0xFF636A78),
    tonearmHeadshell = Color(0xFF2A2E38),
    restPostSocket = Color(0xFFDCE0E8),
    spindleHole = Color(0xFFF1F2F6),
    isDark = false,
)

/** Live draw-phase theme colors updated at frame rate during swipe/track transitions. */
@Immutable
data class PlatterLiveAccent(
    val primary: Color = Color(0xFFF6F7FA),
    val secondary: Color = Color(0xFFD0D4DE),
    val onPrimary: Color = Color(0xFF0A0B0E),
    val onSurface: Color = Color(0xFFF6F7FA),
    val onSurfaceVariant: Color = Color(0xFFA0A6B4),
    val effectiveBackdrop: Color = Color(0xFF0A0B0E),
    val background: Color = Color(0xFF0A0B0E),
    val darkMix: Float = 1f,
    val coverWhiteness: Float = 0f,
)

val LocalPlatterDeckColors = staticCompositionLocalOf { DarkDeckColors }

val LocalPlatterLiveAccentProvider = staticCompositionLocalOf<(() -> PlatterLiveAccent)?> { null }

/** Vector icon tinted strictly in draw phase for 120Hz swipe recoloring without recompositions. */
@Composable
fun LiveTintedIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    tintProvider: () -> Color,
    modifier: Modifier = Modifier,
) {
    val painter = rememberVectorPainter(imageVector)
    val a11yMod = if (contentDescription != null) {
        modifier.semantics { this.contentDescription = contentDescription }
    } else {
        modifier
    }
    Box(
        modifier = a11yMod.drawBehind {
            with(painter) {
                draw(size, colorFilter = ColorFilter.tint(tintProvider()))
            }
        },
    )
}

/** Text whose foreground color updates in draw phase via [ColorProducer] without recompositions. */
@Composable
fun LiveTintedText(
    text: String,
    colorProvider: () -> Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = style,
        color = ColorProducer { colorProvider() },
        maxLines = maxLines,
        overflow = overflow,
    )
}

/** Interpolates effective dark theme blend continuously across live disc swipes. */
fun resolveLiveSwipeDarkMix(
    currentIsDark: Boolean,
    neighborCoverIsLight: Boolean?,
    autoThemeFromCover: Boolean,
    swipeFraction: Float,
    curMixOverride: Float? = null,
): Float {
    val startMix = (curMixOverride ?: if (currentIsDark) 1f else 0f).coerceIn(0f, 1f)
    val targetIsDark = when {
        autoThemeFromCover && neighborCoverIsLight != null -> !neighborCoverIsLight
        else -> currentIsDark
    }
    val targetMix = if (targetIsDark) 1f else 0f
    return startMix + (targetMix - startMix) * swipeFraction.coerceIn(0f, 1f)
}

private val FallbackDarkScheme = darkColorScheme(
    primary = Color(0xFFF4F5F7),
    onPrimary = Color(0xFF0E0F11),
    secondary = Color(0xFFD6DBE4),
    onSecondary = Color(0xFF0E0F11),
    background = Color(0xFF0E0F11),
    onBackground = Color(0xFFF4F5F7),
    surface = Color(0xFF16181C),
    onSurface = Color(0xFFF4F5F7),
    surfaceVariant = Color(0xFF1E2127),
    onSurfaceVariant = Color(0xFF8E95A2),
    outline = Color(0xFF2B2F37),
    error = Color(0xFFE5484D),
)

private val FallbackLightScheme = lightColorScheme(
    primary = Color(0xFF181B22),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF4E5562),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF8F9FA),
    onBackground = Color(0xFF14161A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF14161A),
    surfaceVariant = Color(0xFFECEEF2),
    onSurfaceVariant = Color(0xFF5D6472),
    outline = Color(0xFFD5D9E2),
    error = Color(0xFFD9383A),
)

private val PlatterTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        letterSpacing = (-0.1).sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.8.sp,
        fontFeatureSettings = "tnum",
    ),
)

internal fun deckColorsFor(isDark: Boolean): PlatterDeckColors =
    if (isDark) DarkDeckColors else LightDeckColors

/** WCAG relative contrast ratio between two opaque/composited colors. */
fun computeContrastRatio(fg: Color, bg: Color): Float {
    val l1 = fg.luminance()
    val l2 = bg.luminance()
    return (max(l1, l2) + 0.05f) / (min(l1, l2) + 0.05f)
}

/** Approximates the weighted backdrop color across the screen after vertical cover gradients. */
fun computeEffectiveBackdropColor(
    baseBackground: Color,
    topColor: Color,
    midColor: Color,
    topAlpha: Float,
    midAlpha: Float,
    lowAlpha: Float,
): Color {
    val top = topColor.copy(alpha = topAlpha.coerceIn(0f, 1f)).compositeOver(baseBackground)
    val mid = midColor.copy(alpha = midAlpha.coerceIn(0f, 1f)).compositeOver(baseBackground)
    val low = midColor.copy(alpha = lowAlpha.coerceIn(0f, 1f)).compositeOver(baseBackground)
    return Color(
        red = top.red * 0.35f + mid.red * 0.45f + low.red * 0.20f,
        green = top.green * 0.35f + mid.green * 0.45f + low.green * 0.20f,
        blue = top.blue * 0.35f + mid.blue * 0.45f + low.blue * 0.20f,
        alpha = 1f,
    )
}

fun isBackdropDark(effectiveBackdrop: Color): Boolean = effectiveBackdrop.luminance() < 0.22f

/** Lifts or darkens an accent color in HSL space (preserving hue and chroma) until it meets [minContrast] on [background]. */
fun ensureReadableAccent(
    accent: Color,
    background: Color,
    preferLightForeground: Boolean,
    minContrast: Float = 3.8f,
): Color {
    val r = accent.red.coerceIn(0f, 1f)
    val g = accent.green.coerceIn(0f, 1f)
    val b = accent.blue.coerceIn(0f, 1f)
    val maxC = maxOf(r, g, b)
    val minC = minOf(r, g, b)
    val delta = maxC - minC
    val l0 = (maxC + minC) * 0.5f

    if (delta >= 0.05f) {
        val sat0 = if (l0 > 0.5f) delta / (2f - maxC - minC) else delta / (maxC + minC)
        if (computeContrastRatio(accent, background) >= minContrast && (sat0 >= 0.68f || sat0 < 0.08f)) {
            return accent
        }
        val hue = when (maxC) {
            r -> ((g - b) / delta + (if (g < b) 6f else 0f)) / 6f
            g -> ((b - r) / delta + 2f) / 6f
            else -> ((r - g) / delta + 4f) / 6f
        }
        val richSat = if (sat0 >= 0.08f) maxOf(sat0, 0.72f).coerceAtMost(1f) else sat0
        val saturatedStart = hslToComposeColor(hue, richSat, l0)
        if (computeContrastRatio(saturatedStart, background) >= minContrast) {
            return saturatedStart
        }
        val targetL = if (preferLightForeground) 0.86f else 0.22f
        for (step in 1..20) {
            val candL = l0 + (targetL - l0) * (step / 20f)
            val candidate = hslToComposeColor(hue, richSat, candL)
            if (computeContrastRatio(candidate, background) >= minContrast) {
                return candidate
            }
        }
    } else if (computeContrastRatio(accent, background) >= minContrast) {
        return accent
    }

    val fallbackTarget = if (preferLightForeground) Color(0xFFF6F7FA) else Color(0xFF14161A)
    for (step in 1..16) {
        val candidate = lerp(accent, fallbackTarget, step / 16f)
        if (computeContrastRatio(candidate, background) >= minContrast) return candidate
    }
    return fallbackTarget
}

private fun hslToComposeColor(h: Float, s: Float, l: Float): Color {
    if (s <= 0.001f) return Color(l, l, l, 1f)
    fun hueToRgb(p: Float, q: Float, tRaw: Float): Float {
        var t = tRaw
        if (t < 0f) t += 1f
        if (t > 1f) t -= 1f
        return when {
            t < 1f / 6f -> p + (q - p) * 6f * t
            t < 0.5f -> q
            t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
            else -> p
        }
    }
    val q = if (l < 0.5f) l * (1f + s) else l + s - l * s
    val p = 2f * l - q
    return Color(
        red = hueToRgb(p, q, h + 1f / 3f).coerceIn(0f, 1f),
        green = hueToRgb(p, q, h).coerceIn(0f, 1f),
        blue = hueToRgb(p, q, h - 1f / 3f).coerceIn(0f, 1f),
        alpha = 1f,
    )
}

fun computeCoverWhiteness(
    meanLuma: Float,
    meanChroma: Float,
    whitePixelFraction: Float,
): Float {
    val lumaRamp = ((meanLuma - 0.72f) / 0.20f).coerceIn(0f, 1f)
    val whiteFracRamp = ((whitePixelFraction - 0.42f) / 0.40f).coerceIn(0f, 1f)
    val lowChromaFactor = 1f - ((meanChroma - 0.08f) / 0.16f).coerceIn(0f, 1f)
    return (lumaRamp * whiteFracRamp * lowChromaFactor).coerceIn(0f, 1f)
}

fun resolveEffectiveDarkTheme(
    themeMode: ThemeMode,
    systemDark: Boolean,
    autoThemeFromCover: Boolean,
    coverIsLight: Boolean?,
): Boolean = when {
    autoThemeFromCover && coverIsLight != null -> !coverIsLight
    themeMode == ThemeMode.DARK -> true
    themeMode == ThemeMode.LIGHT -> false
    else -> systemDark
}

/** Adapts text, secondary text, outline, and primary accent colors for contrast against [effectiveBackdrop]. */
fun adaptColorSchemeForBackdrop(
    base: ColorScheme,
    effectiveBackdrop: Color,
    accentOverride: Color? = null,
    secondaryOverride: Color? = null,
): Pair<ColorScheme, Boolean> {
    val darkBackdrop = isBackdropDark(effectiveBackdrop)
    val onBg = if (darkBackdrop) Color(0xFFF5F6FA) else Color(0xFF111318)
    val onSurfVar = if (darkBackdrop) Color(0xFFC2C9D6) else Color(0xFF424A59)
    val baseOutline = if (darkBackdrop) Color(0xFF4B5263) else Color(0xFF8C94A6)
    val readablePrimary = ensureReadableAccent(
        accent = accentOverride ?: base.primary,
        background = effectiveBackdrop,
        preferLightForeground = darkBackdrop,
        minContrast = 4.5f,
    )
    val readableSecondary = ensureReadableAccent(
        accent = secondaryOverride ?: accentOverride ?: base.secondary,
        background = effectiveBackdrop,
        preferLightForeground = darkBackdrop,
        minContrast = 3.2f,
    )
    val onPrimary = if (computeContrastRatio(Color.White, readablePrimary) >= computeContrastRatio(Color(0xFF0E1015), readablePrimary)) {
        Color.White
    } else {
        Color(0xFF0E1015)
    }
    val hasCoverAccent = accentOverride != null
    val primaryContainer = if (hasCoverAccent) {
        lerp(effectiveBackdrop, readablePrimary, if (darkBackdrop) 0.34f else 0.24f)
    } else {
        base.primaryContainer
    }
    val secondaryContainer = if (hasCoverAccent || secondaryOverride != null) {
        lerp(effectiveBackdrop, readableSecondary, if (darkBackdrop) 0.28f else 0.20f)
    } else {
        base.secondaryContainer
    }
    val polarityBase = if (darkBackdrop) FallbackDarkScheme else FallbackLightScheme
    val baseMatchesPolarity = (base.surface.luminance() < 0.22f) == darkBackdrop
    val adaptedBackground = if (baseMatchesPolarity) base.background else polarityBase.background
    val adaptedSurface = if (baseMatchesPolarity) base.surface else polarityBase.surface
    val baseSurfaceVariant = if (baseMatchesPolarity) base.surfaceVariant else polarityBase.surfaceVariant
    val surfaceVariant = if (hasCoverAccent) {
        lerp(baseSurfaceVariant, readablePrimary, if (darkBackdrop) 0.14f else 0.10f)
    } else {
        baseSurfaceVariant
    }
    val outline = if (hasCoverAccent) {
        lerp(baseOutline, readablePrimary, if (darkBackdrop) 0.30f else 0.24f)
    } else {
        baseOutline
    }
    return base.copy(
        background = adaptedBackground,
        surface = adaptedSurface,
        onBackground = onBg,
        onSurface = onBg,
        onSurfaceVariant = onSurfVar,
        primary = readablePrimary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onBg,
        secondary = readableSecondary,
        secondaryContainer = secondaryContainer,
        surfaceVariant = surfaceVariant,
        outline = outline,
    ) to darkBackdrop
}

internal fun platterBaseBackground(isDark: Boolean): Color =
    if (isDark) FallbackDarkScheme.background else FallbackLightScheme.background

internal fun platterBaseColorScheme(isDark: Boolean): ColorScheme =
    if (isDark) FallbackDarkScheme else FallbackLightScheme

internal fun lerpColorScheme(a: ColorScheme, b: ColorScheme, t: Float): ColorScheme {
    val f = t.coerceIn(0f, 1f)
    if (f <= 0.001f) return a
    if (f >= 0.999f) return b
    return a.copy(
        primary = lerp(a.primary, b.primary, f),
        onPrimary = lerp(a.onPrimary, b.onPrimary, f),
        primaryContainer = lerp(a.primaryContainer, b.primaryContainer, f),
        onPrimaryContainer = lerp(a.onPrimaryContainer, b.onPrimaryContainer, f),
        secondary = lerp(a.secondary, b.secondary, f),
        onSecondary = lerp(a.onSecondary, b.onSecondary, f),
        secondaryContainer = lerp(a.secondaryContainer, b.secondaryContainer, f),
        background = lerp(a.background, b.background, f),
        onBackground = lerp(a.onBackground, b.onBackground, f),
        surface = lerp(a.surface, b.surface, f),
        onSurface = lerp(a.onSurface, b.onSurface, f),
        surfaceVariant = lerp(a.surfaceVariant, b.surfaceVariant, f),
        onSurfaceVariant = lerp(a.onSurfaceVariant, b.onSurfaceVariant, f),
        outline = lerp(a.outline, b.outline, f),
    )
}

@Composable
fun PlatterTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    appLanguage: AppLanguage = AppLanguage.SYSTEM,
    useSystemDynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = (if (useSystemDynamicColor) platformDynamicColorScheme(darkTheme) else null)
        ?: if (darkTheme) FallbackDarkScheme else FallbackLightScheme
    val deckColors = if (darkTheme) DarkDeckColors else LightDeckColors
    val strings = resolveStrings(appLanguage)

    CompositionLocalProvider(
        LocalPlatterDeckColors provides deckColors,
        LocalPlatterStrings provides strings,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PlatterTypography,
            content = content,
        )
    }
}

fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.ROOT, "%d:%02d", min, sec)
}

fun formatTrackCount(count: Int): String {
    val absCount = kotlin.math.abs(count)
    val mod100 = absCount % 100
    val mod10 = absCount % 10
    val word = when {
        mod100 in 11..14 -> "треков"
        mod10 == 1 -> "трек"
        mod10 in 2..4 -> "трека"
        else -> "треков"
    }
    return "$count $word"
}

internal val PLATTER_MARQUEE_VELOCITY: Dp = 12.dp
internal const val PLATTER_MARQUEE_INITIAL_DELAY_MS: Int = 1_800
internal const val PLATTER_MARQUEE_REPEAT_DELAY_MS: Int = 2_400

internal fun Modifier.platterSlowMarquee(active: Boolean = true): Modifier =
    basicMarquee(
        iterations = if (active) Int.MAX_VALUE else 0,
        velocity = PLATTER_MARQUEE_VELOCITY,
        initialDelayMillis = PLATTER_MARQUEE_INITIAL_DELAY_MS,
        repeatDelayMillis = PLATTER_MARQUEE_REPEAT_DELAY_MS,
    )
