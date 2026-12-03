package com.platter.music.ui.theme

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.platter.music.domain.model.AppLanguage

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

val LocalPlatterDeckColors = staticCompositionLocalOf { DarkDeckColors }

private val FallbackDarkScheme = darkColorScheme(
    primary = Color(0xFFFF5A26),
    onPrimary = Color(0xFFF4F5F7),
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
    primary = Color(0xFFD9481A),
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

@Composable
fun PlatterTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    appLanguage: AppLanguage = AppLanguage.SYSTEM,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> FallbackDarkScheme
        else -> FallbackLightScheme
    }
    val deckColors = if (darkTheme) DarkDeckColors else LightDeckColors
    val strings = if (resolveEffectiveRussian(appLanguage)) RussianStrings else EnglishStrings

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
    return "%d:%02d".format(min, sec)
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

/**
 * Translucent liquid-glass surface treatment with frosted gradient body and specular rim highlight.
 */
fun Modifier.liquidGlass(
    shape: Shape,
    isDark: Boolean,
    tint: Color = Color.Transparent,
    strong: Boolean = false,
): Modifier {
    val base = if (isDark) {
        Color(0xFF13161E).copy(alpha = if (strong) 0.62f else 0.36f)
    } else {
        Color.White.copy(alpha = if (strong) 0.72f else 0.46f)
    }
    val topSheen = Color.White.copy(alpha = if (isDark) (if (strong) 0.16f else 0.14f) else 0.36f)
    val bottomGlint = if (tint.alpha > 0.01f) {
        tint.copy(alpha = if (isDark) 0.18f else 0.14f)
    } else {
        Color.White.copy(alpha = if (isDark) 0.06f else 0.22f)
    }
    val borderBrush = Brush.linearGradient(
        0.0f to Color.White.copy(alpha = if (isDark) 0.38f else 0.90f),
        0.5f to Color.White.copy(alpha = if (isDark) 0.10f else 0.38f),
        1.0f to Color.White.copy(alpha = if (isDark) 0.24f else 0.68f),
    )
    return this
        .clip(shape)
        .background(
            brush = Brush.verticalGradient(
                0.00f to topSheen.compositeOver(base),
                0.42f to base,
                1.00f to bottomGlint.compositeOver(base),
            ),
            shape = shape,
        )
        .border(width = 1.dp, brush = borderBrush, shape = shape)
}
