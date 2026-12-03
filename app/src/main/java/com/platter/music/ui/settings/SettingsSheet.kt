package com.platter.music.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.platter.music.data.local.AppSettings
import com.platter.music.domain.model.AudioQuality
import com.platter.music.domain.model.ThemeMode

@Composable
fun SettingsScreen(
    settings: AppSettings,
    offlineBytes: Long,
    currentVersion: String,
    isCheckingUpdate: Boolean,
    onCheckUpdates: () -> Unit,
    onOpenRecap: () -> Unit = {},
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectQuality: (AudioQuality) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleNeedleSound: (Boolean) -> Unit,
    onToggleCrackle: (Boolean) -> Unit,
    onClearOffline: () -> Unit,
    onClearCloudStats: () -> Unit = {},
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    var confirmClearCloud by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 760.dp)
            .padding(PaddingValues(horizontal = 16.dp, vertical = 12.dp)),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "НАСТРОЙКИ",
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.primary,
        )

        // Account card
        settings.accountInfo?.let { acc ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(acc.displayName, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(
                            text = if (acc.hasPlus) "Яндекс Плюс активен · Lossless доступен" else "Базовый аккаунт",
                            fontSize = 12.sp,
                            color = if (acc.hasPlus) colorScheme.primary else colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = onLogout) {
                        Text("Выйти", color = colorScheme.error)
                    }
                }
            }
        }

        // Theme selector
        Text("Тема оформления", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, colorScheme.outline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(modifier = Modifier.padding(4.dp)) {
                ThemeMode.entries.forEach { mode ->
                    val selected = settings.themeMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (selected) colorScheme.primary else Color.Transparent)
                            .clickable { onSelectThemeMode(mode) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = mode.label,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Audio Quality selector
        Text("Качество звука", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AudioQuality.entries.forEach { quality ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectQuality(quality) },
                    shape = RoundedCornerShape(12.dp),
                    color = colorScheme.surfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        if (settings.audioQuality == quality) colorScheme.primary else colorScheme.outline,
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = settings.audioQuality == quality,
                            onClick = { onSelectQuality(quality) },
                            colors = RadioButtonDefaults.colors(selectedColor = colorScheme.primary),
                        )
                        Text(quality.label, fontSize = 14.sp, color = colorScheme.onSurface)
                    }
                }
            }
        }

        // Tactile & Sound toggles
        SettingToggleRow(
            title = "Виброотклик",
            subtitle = "Тактильная отдача при перемотке и управлении",
            checked = settings.hapticsEnabled,
            onCheckedChange = onToggleHaptics,
        )
        SettingToggleRow(
            title = "Звуки проигрывателя",
            subtitle = "Звук иглы и эффект перемотки",
            checked = settings.needleSoundEnabled,
            onCheckedChange = onToggleNeedleSound,
        )
        SettingToggleRow(
            title = "Фоновый шум винила",
            subtitle = "Лёгкий треск во время воспроизведения",
            checked = settings.vinylCrackleEnabled,
            onCheckedChange = onToggleCrackle,
        )

        // Offline Storage
        val mb = offlineBytes / (1024.0 * 1024.0)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text("Скачанные треки", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(
                    text = "%.1f МБ на устройстве".format(mb),
                    fontSize = 12.sp,
                    color = colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = onClearOffline,
                enabled = offlineBytes > 0L,
                border = BorderStroke(1.dp, colorScheme.outline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.onSurface),
            ) {
                Text("Очистить")
            }
        }

        // Listening Recap panel launcher
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Итоги прослушиваний", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(
                    text = "Карточка с топом треков и артистов за месяц, год и всё время",
                    fontSize = 12.sp,
                    color = colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = onOpenRecap,
                border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.primary),
            ) {
                Text("Открыть")
            }
        }

        // Cloud Listening Stats reset
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Облачная статистика", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(
                    text = "Счётчики прослушиваний и топ артистов на сервере",
                    fontSize = 12.sp,
                    color = colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = { confirmClearCloud = true },
                border = BorderStroke(1.dp, colorScheme.error.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.error),
            ) {
                Text("Сбросить")
            }
        }

        // App Version & GitHub Releases Check
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text("Обновления", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(
                    text = "Версия $currentVersion",
                    fontSize = 12.sp,
                    color = colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = onCheckUpdates,
                enabled = !isCheckingUpdate,
                border = BorderStroke(1.dp, colorScheme.outline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.onSurface),
            ) {
                if (isCheckingUpdate) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = colorScheme.primary,
                    )
                } else {
                    Text("Проверить")
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
    }

    if (confirmClearCloud) {
        AlertDialog(
            onDismissRequest = { confirmClearCloud = false },
            containerColor = colorScheme.surface,
            title = { Text("Сбросить статистику?", color = colorScheme.onSurface) },
            text = {
                Text(
                    "Все сохранённые счётчики прослушиваний, графики по месяцам и топ артистов будут удалены с сервера и устройства.",
                    color = colorScheme.onSurfaceVariant,
                    fontSize = 14.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearCloud = false
                        onClearCloudStats()
                    },
                ) {
                    Text("Удалить", color = colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearCloud = false }) {
                    Text("Отмена", color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontSize = 14.sp, color = colorScheme.onSurface)
            Text(subtitle, fontSize = 12.sp, color = colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colorScheme.onPrimary,
                checkedTrackColor = colorScheme.primary,
                uncheckedThumbColor = colorScheme.onSurfaceVariant,
                uncheckedTrackColor = colorScheme.surfaceVariant,
            ),
        )
    }
}
