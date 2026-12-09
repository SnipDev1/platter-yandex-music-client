package com.platter.music.ui.player

import com.platter.music.platform.PlatformBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.WavePreset
import com.platter.music.domain.model.WaveTuning
import com.platter.music.ui.components.rememberVerticalSheetSwipeState
import com.platter.music.ui.components.trackTextInputFocus
import com.platter.music.ui.theme.GlassCircleButton
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.glassSheetScrimColor
import com.platter.music.ui.theme.liquidGlass
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WaveTunerSheet(
    currentTuning: WaveTuning,
    presets: List<WavePreset> = emptyList(),
    onSavePreset: (name: String, tuning: WaveTuning) -> Unit = { _, _ -> },
    onDeletePreset: (presetId: String) -> Unit = {},
    onApply: (WaveTuning) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val scope = rememberCoroutineScope()

    var mood by remember { mutableStateOf(currentTuning.moodEnergy) }
    var diversity by remember { mutableStateOf(currentTuning.diversity) }
    var language by remember { mutableStateOf(currentTuning.language) }
    var showSaveInput by remember { mutableStateOf(false) }
    var presetNameDraft by remember { mutableStateOf("") }
    var entered by remember { mutableStateOf(false) }
    var isExiting by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val swipeState = rememberVerticalSheetSwipeState(
        isAtTop = { scrollState.value == 0 },
        isScrollInProgress = { scrollState.isScrollInProgress },
        onDismiss = onDismiss,
    )

    val triggerDismiss: () -> Unit = {
        if (!isExiting && !swipeState.isDismissing) {
            isExiting = true
            entered = false
            scope.launch {
                delay(175L)
                onDismiss()
            }
        }
    }
    PlatformBackHandler(onBack = triggerDismiss)
    LaunchedEffect(Unit) { entered = true }

    val hasAnyFilter = mood != null || diversity != null || language != null

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val maxSheetH = (maxHeight * 0.88f).coerceAtLeast(320.dp)
        AnimatedVisibility(
            visible = entered,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(glassSheetScrimColor(deckColors.isDark))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = triggerDismiss,
                    ),
            )
        }

        AnimatedVisibility(
            visible = entered,
            enter = slideInVertically(tween(240)) { it / 2 } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(170)) { it / 2 } + fadeOut(tween(150)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .nestedScroll(swipeState.nestedScrollConnection)
                    .onSizeChanged { swipeState.sheetHeightPx = it.height.toFloat() },
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxSheetH)
                        .graphicsLayer { translationY = swipeState.dragOffsetY.value.coerceAtLeast(0f) }
                        .liquidGlass(
                            cornerRadius = 28.dp,
                            isDark = deckColors.isDark,
                            tint = colorScheme.primary,
                            strong = true,
                            useContentBackdrop = true,
                            blurRadius = 16.dp,
                            refractionThickness = 18.dp,
                            dispersion = 4.4f,
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                    shape = RoundedCornerShape(28.dp),
                    color = Color.Transparent,
                    contentColor = colorScheme.onBackground,
                    shadowElevation = 0.dp,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(swipeState.handleDragModifier)
                                .padding(bottom = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(36.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(colorScheme.outline.copy(alpha = 0.7f)),
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = strings.crateTypeLabel(CrateType.MY_WAVE),
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.primary,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = strings.waveTunerRecSettings,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onBackground,
                                textAlign = TextAlign.Center,
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScroll(scrollState),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {

                    TunerGroupCard(title = strings.waveTunerMood) {
                        val moods = listOf(
                            null to strings.moodAny,
                            "active" to strings.moodActive,
                            "fun" to strings.moodFun,
                            "calm" to strings.moodCalm,
                            "sad" to strings.moodSad,
                        )
                        moods.forEach { (value, label) ->
                            TunerPill(label = label, selected = mood == value, onClick = { mood = value })
                        }
                    }

                    TunerGroupCard(title = strings.waveTunerDiversity) {
                        val diversities = listOf(
                            null to strings.divAuto,
                            "favorite" to strings.divFavorite,
                            "popular" to strings.divPopular,
                            "discover" to strings.divDiscover,
                        )
                        diversities.forEach { (value, label) ->
                            TunerPill(label = label, selected = diversity == value, onClick = { diversity = value })
                        }
                    }

                    TunerGroupCard(title = strings.waveTunerVocalLang) {
                        val langs = listOf(
                            null to strings.vocalAny,
                            "russian" to strings.vocalRussian,
                            "not-russian" to strings.vocalForeign,
                            "without-words" to strings.vocalInstrumental,
                        )
                        langs.forEach { (value, label) ->
                            TunerPill(label = label, selected = language == value, onClick = { language = value })
                        }
                    }

                    TunerGroupCard(title = strings.wavePresetsTitle) {
                        val currentDraftTuning = WaveTuning(moodEnergy = mood, diversity = diversity, language = language)
                        presets.forEach { preset ->
                            val isSelected = preset.tuning == currentDraftTuning
                            val fill = when {
                                isSelected -> colorScheme.primary.copy(alpha = 0.90f)
                                deckColors.isDark -> Color.White.copy(alpha = 0.09f)
                                else -> Color.White.copy(alpha = 0.62f)
                            }
                            val strokeColor = if (isSelected) {
                                colorScheme.primary
                            } else {
                                Color.White.copy(alpha = if (deckColors.isDark) 0.18f else 0.68f)
                            }
                            Surface(
                                onClick = {
                                    mood = preset.tuning.moodEnergy
                                    diversity = preset.tuning.diversity
                                    language = preset.tuning.language
                                },
                                shape = CircleShape,
                                color = fill,
                                border = BorderStroke(0.9.dp, strokeColor),
                                shadowElevation = 0.dp,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(start = 13.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                                ) {
                                    Text(
                                        text = preset.name,
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (isSelected) colorScheme.onPrimary else colorScheme.onSurface,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .clickable { onDeletePreset(preset.id) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = strings.delete,
                                            tint = if (isSelected) colorScheme.onPrimary.copy(alpha = 0.85f) else colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(13.dp),
                                        )
                                    }
                                }
                            }
                        }

                        if (!showSaveInput && hasAnyFilter) {
                            Surface(
                                onClick = {
                                    val defaultParts = listOfNotNull(
                                        when (mood) {
                                            "active" -> strings.moodActive
                                            "fun" -> strings.moodFun
                                            "calm" -> strings.moodCalm
                                            "sad" -> strings.moodSad
                                            else -> null
                                        },
                                        when (diversity) {
                                            "favorite" -> strings.divFavorite
                                            "popular" -> strings.divPopular
                                            "discover" -> strings.divDiscover
                                            else -> null
                                        },
                                        when (language) {
                                            "russian" -> strings.vocalRussian
                                            "not-russian" -> strings.vocalForeign
                                            "without-words" -> strings.vocalInstrumental
                                            else -> null
                                        },
                                    )
                                    presetNameDraft = defaultParts.joinToString(" · ").ifBlank { strings.myWaveTitle }
                                    showSaveInput = true
                                },
                                shape = CircleShape,
                                color = colorScheme.primary.copy(alpha = 0.16f),
                                border = BorderStroke(0.9.dp, colorScheme.primary.copy(alpha = 0.55f)),
                                shadowElevation = 0.dp,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.BookmarkAdd,
                                        contentDescription = null,
                                        tint = colorScheme.primary,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = strings.wavePresetSaveAction,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = colorScheme.primary,
                                    )
                                }
                            }
                        } else if (presets.isEmpty() && !showSaveInput) {
                            Text(
                                text = strings.wavePresetEmptyHint,
                                fontSize = 12.sp,
                                color = colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    if (showSaveInput) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = presetNameDraft,
                                onValueChange = { if (it.length <= 60) presetNameDraft = it },
                                placeholder = { Text(strings.wavePresetNamePlaceholder, fontSize = 13.sp) },
                                singleLine = true,
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .trackTextInputFocus(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.White.copy(alpha = if (deckColors.isDark) 0.10f else 0.56f),
                                    unfocusedContainerColor = Color.White.copy(alpha = if (deckColors.isDark) 0.07f else 0.42f),
                                    focusedBorderColor = colorScheme.primary,
                                    unfocusedBorderColor = Color.White.copy(alpha = if (deckColors.isDark) 0.16f else 0.50f),
                                    focusedTextColor = colorScheme.onSurface,
                                    unfocusedTextColor = colorScheme.onSurface,
                                ),
                            )
                            IconButton(
                                onClick = {
                                    val trimmed = presetNameDraft.trim()
                                    if (trimmed.isNotEmpty()) {
                                        onSavePreset(
                                            trimmed,
                                            WaveTuning(moodEnergy = mood, diversity = diversity, language = language),
                                        )
                                        showSaveInput = false
                                    }
                                },
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = strings.wavePresetSaveAction, tint = colorScheme.primary)
                            }
                            IconButton(onClick = { showSaveInput = false }) {
                                Icon(Icons.Rounded.Close, contentDescription = strings.cancel, tint = colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (hasAnyFilter) {
                            GlassCircleButton(
                                onClick = {
                                    mood = null
                                    diversity = null
                                    language = null
                                },
                                size = 46.dp,
                                useSurfaceFallback = true,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RestartAlt,
                                    contentDescription = strings.waveTunerReset,
                                    tint = colorScheme.onBackground,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Button(
                            onClick = {
                                onApply(WaveTuning(moodEnergy = mood, diversity = diversity, language = language))
                                triggerDismiss()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colorScheme.primary,
                                contentColor = colorScheme.onPrimary,
                            ),
                        ) {
                            Text(strings.apply, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    }
                }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TunerGroupCard(
    title: String,
    content: @Composable () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = Color.White.copy(alpha = if (deckColors.isDark) 0.06f else 0.42f),
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = if (deckColors.isDark) 0.14f else 0.56f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun TunerPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val fill = when {
        selected -> colorScheme.primary.copy(alpha = 0.90f)
        deckColors.isDark -> Color.White.copy(alpha = 0.09f)
        else -> Color.White.copy(alpha = 0.62f)
    }
    val strokeColor = if (selected) {
        colorScheme.primary
    } else {
        Color.White.copy(alpha = if (deckColors.isDark) 0.18f else 0.68f)
    }
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = fill,
        border = BorderStroke(0.9.dp, strokeColor),
        shadowElevation = 0.dp,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) colorScheme.onPrimary else colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp),
        )
    }
}
