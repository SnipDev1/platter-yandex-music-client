package com.platter.music.ui.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.platter.music.platform.PlatformOAuthWebView
import com.platter.music.ui.components.PlatterMotion
import com.platter.music.ui.components.trackTextInputFocus
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings

private const val YANDEX_OAUTH_URL =
    "https://oauth.yandex.ru/authorize?response_type=token&client_id=23cabbbdc6cd418abb4b39c32c41195d"

@Composable
fun AuthScreen(
    isLoading: Boolean,
    errorMessage: String?,
    onSubmitToken: (String) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    var showWebView by remember { mutableStateOf(false) }
    var showManualInput by remember { mutableStateOf(false) }
    var manualToken by remember { mutableStateOf("") }

    if (showWebView) {
        PlatformOAuthWebView(
            oauthUrl = YANDEX_OAUTH_URL,
            onTokenCaptured = { token ->
                showWebView = false
                onSubmitToken(token)
            },
            onClose = { showWebView = false },
        )
        return
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background)
            .systemBarsPadding()
            .displayCutoutPadding()
            .imePadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        val isLandscape = maxWidth > maxHeight && maxWidth >= 520.dp

        val brandBlock: @Composable (Modifier) -> Unit = { m ->
            Column(
                modifier = m,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Canvas(modifier = Modifier.size(if (isLandscape) 96.dp else 120.dp)) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val r = size.minDimension / 2f
                    drawCircle(color = deckColors.vinylBody, radius = r, center = c)
                    drawCircle(
                        color = colorScheme.outline,
                        radius = r,
                        center = c,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                    for (ring in listOf(0.84f, 0.70f, 0.56f, 0.42f)) {
                        drawCircle(
                            color = deckColors.vinylGrooveLight,
                            radius = r * ring,
                            center = c,
                            style = Stroke(width = 1.dp.toPx()),
                        )
                    }
                    drawCircle(color = colorScheme.primary, radius = r * 0.25f, center = c)
                    drawCircle(color = deckColors.spindleHole, radius = r * 0.06f, center = c)
                }

                Spacer(modifier = Modifier.height(if (isLandscape) 16.dp else 28.dp))

                Text(
                    text = "PLATTER",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 6.sp,
                    color = colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = strings.authTagline,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center,
                    color = colorScheme.onSurfaceVariant,
                )
            }
        }

        val loginActionsBlock: @Composable (Modifier) -> Unit = { m ->
            Column(
                modifier = m,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Button(
                    onClick = { showWebView = true },
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary,
                    ),
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = colorScheme.onPrimary,
                        )
                    } else {
                        Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null)
                        Spacer(modifier = Modifier.size(10.dp))
                        Text(strings.signInYandexId, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                TextButton(onClick = { showManualInput = !showManualInput }) {
                    Icon(
                        Icons.Rounded.Key,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = if (showManualInput) strings.hideManualToken else strings.enterManualToken,
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                }

                AnimatedVisibility(
                    visible = showManualInput,
                    enter = PlatterMotion.ExpandEnter,
                    exit = PlatterMotion.ExpandExit,
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = colorScheme.surface,
                        border = BorderStroke(1.dp, colorScheme.outline),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            OutlinedTextField(
                                value = manualToken,
                                onValueChange = { manualToken = it },
                                label = { Text(strings.oauthTokenLabel) },
                                placeholder = { Text("y0_AgAAA...") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    imeAction = ImeAction.Done,
                                    autoCorrectEnabled = false,
                                    keyboardType = KeyboardType.Ascii,
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        if (!isLoading && manualToken.isNotBlank()) {
                                            val cleaned = extractTokenIfUrl(manualToken)
                                            if (cleaned.isNotBlank()) onSubmitToken(cleaned)
                                        }
                                    },
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .trackTextInputFocus(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = colorScheme.primary,
                                    unfocusedBorderColor = colorScheme.outline,
                                    focusedTextColor = colorScheme.onSurface,
                                    unfocusedTextColor = colorScheme.onSurface,
                                ),
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedButton(
                                onClick = {
                                    val cleaned = extractTokenIfUrl(manualToken)
                                    if (cleaned.isNotBlank()) onSubmitToken(cleaned)
                                },
                                enabled = !isLoading && manualToken.isNotBlank(),
                                modifier = Modifier.fillMaxWidth(),
                                border = BorderStroke(1.dp, colorScheme.outline),
                            ) {
                                Text(strings.connectAccount, color = colorScheme.onSurface)
                            }
                        }
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colorScheme.error.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, colorScheme.error.copy(alpha = 0.4f)),
                    ) {
                        Text(
                            text = errorMessage,
                            color = colorScheme.onBackground,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }

        if (isLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 820.dp)
                    .verticalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                brandBlock(Modifier.weight(1f))
                loginActionsBlock(Modifier.weight(1f))
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                brandBlock(Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(36.dp))
                loginActionsBlock(Modifier.fillMaxWidth())
            }
        }
    }
}

internal fun extractTokenFromOAuthRedirect(url: String): String? {
    val parsed = runCatching { java.net.URI(url.trim()) }.getOrNull() ?: return null
    if (!parsed.scheme.equals("https", ignoreCase = true)) return null
    val host = parsed.host?.lowercase().orEmpty()
    val isAllowedYandexHost = host == "oauth.yandex.ru" ||
        host == "music.yandex.ru" ||
        host == "passport.yandex.ru" ||
        host == "yandex.ru" ||
        host == "ya.ru" ||
        host.endsWith(".yandex.ru") ||
        host.endsWith(".yandex.com") ||
        host.endsWith(".yandex.by") ||
        host.endsWith(".yandex.kz") ||
        host.endsWith(".yandex.uz") ||
        host.endsWith(".ya.ru")
    if (!isAllowedYandexHost) return null
    val match = Regex("""[#&?]access_token=([^&\s]+)""").find(url)
    return match?.groupValues?.getOrNull(1)
}

private fun extractTokenIfUrl(input: String): String {
    val trimmed = input.trim()
    return extractTokenFromOAuthRedirect(trimmed) ?: trimmed
}
