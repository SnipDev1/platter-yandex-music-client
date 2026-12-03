package com.platter.music.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.WaveTuning
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.liquidGlassSurface

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WaveTunerSheet(
    currentTuning: WaveTuning,
    onApply: (WaveTuning) -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    var mood by remember { mutableStateOf(currentTuning.moodEnergy) }
    var diversity by remember { mutableStateOf(currentTuning.diversity) }
    var language by remember { mutableStateOf(currentTuning.language) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (deckColors.isDark) {
            Color(0xFF141822).copy(alpha = 0.90f)
        } else {
            Color.White.copy(alpha = 0.92f)
        },
        contentColor = colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = strings.crateTypeLabel(CrateType.MY_WAVE),
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.primary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = strings.waveTunerRecSettings,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(18.dp))
            Text(strings.waveTunerMood, fontSize = 13.sp, color = colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val moods = listOf(
                    null to strings.moodAny,
                    "active" to strings.moodActive,
                    "fun" to strings.moodFun,
                    "calm" to strings.moodCalm,
                    "sad" to strings.moodSad,
                )
                moods.forEach { (value, label) ->
                    TunerChip(label = label, selected = mood == value, onClick = { mood = value })
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(strings.waveTunerDiversity, fontSize = 13.sp, color = colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val diversities = listOf(
                    null to strings.divAuto,
                    "favorite" to strings.divFavorite,
                    "popular" to strings.divPopular,
                    "discover" to strings.divDiscover,
                )
                diversities.forEach { (value, label) ->
                    TunerChip(label = label, selected = diversity == value, onClick = { diversity = value })
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(strings.waveTunerVocalLang, fontSize = 13.sp, color = colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val langs = listOf(
                    null to strings.vocalAny,
                    "russian" to strings.vocalRussian,
                    "not-russian" to strings.vocalForeign,
                    "without-words" to strings.vocalInstrumental,
                )
                langs.forEach { (value, label) ->
                    TunerChip(label = label, selected = language == value, onClick = { language = value })
                }
            }

            Spacer(modifier = Modifier.height(22.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = {
                        onApply(WaveTuning(moodEnergy = mood, diversity = diversity, language = language))
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary,
                    ),
                ) {
                    Text(strings.apply, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun TunerChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontSize = 13.sp) },
        shape = CircleShape,
        modifier = Modifier.liquidGlassSurface(
            shape = CircleShape,
            isDark = deckColors.isDark,
            tint = if (selected) colorScheme.primary else Color.Transparent,
        ),
        border = null,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = Color.Transparent,
            selectedLabelColor = colorScheme.primary,
            containerColor = Color.Transparent,
            labelColor = colorScheme.onSurfaceVariant,
        ),
    )
}
