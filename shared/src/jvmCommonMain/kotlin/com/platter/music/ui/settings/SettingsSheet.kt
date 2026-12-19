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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.platter.music.data.api.FriendPrivacySettings
import com.platter.music.data.local.AppSettings
import com.platter.music.data.repository.FckCensorStatus
import com.platter.music.domain.model.AppLanguage
import com.platter.music.domain.model.AudioQuality
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.SoundCloudRoutingMode
import com.platter.music.domain.model.ThemeMode
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.platter.music.platform.LocalPlatformUiActions
import com.platter.music.ui.components.FriendPrivacySettingsContent
import com.platter.music.ui.components.trackTextInputFocus
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.LocalPlatterStrings
import com.platter.music.ui.theme.liquidGlass

@Composable
fun SettingsScreen(
    settings: AppSettings,
    offlineBytes: Long,
    currentVersion: String,
    isCheckingUpdate: Boolean,
    onCheckUpdates: () -> Unit,
    onOpenRecap: () -> Unit = {},
    onToggleHolidayTheme: (Boolean) -> Unit = {},
    onOpenHolidayRecap: () -> Unit = {},
    onReplayHolidayBlizzard: () -> Unit = {},
    onSelectThemeMode: (ThemeMode) -> Unit,
    onToggleCoverAccent: (Boolean) -> Unit = {},
    onToggleAutoThemeFromCover: (Boolean) -> Unit = {},
    onSelectLanguage: (AppLanguage) -> Unit = {},
    onToggleModerateGlass: (Boolean) -> Unit = {},
    onSelectQuality: (AudioQuality) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleNeedleSound: (Boolean) -> Unit,
    onToggleCrackle: (Boolean) -> Unit,
    onToggleTiltLighting: (Boolean) -> Unit = {},
    onToggleBpmDiscSpeed: (Boolean) -> Unit = {},
    onToggleAutoSyncDevices: (Boolean) -> Unit = {},
    onToggleCloudStats: (Boolean) -> Unit = {},
    onToggleAutoPreloadQueue: (Boolean) -> Unit = {},
    onSelectAutoPreloadCount: (Int) -> Unit = {},
    onToggleAutoPreloadWifiOnly: (Boolean) -> Unit = {},
    fckCensorStatus: FckCensorStatus = FckCensorStatus(),
    onToggleFckCensor: (Boolean) -> Unit = {},
    onRefreshFckCensor: () -> Unit = {},
    onSetFckCensorMirror: (String) -> Unit = {},
    onClearOffline: () -> Unit,
    onClearCloudStats: () -> Unit = {},
    onRescanLocalMusic: () -> Unit = {},
    friendPrivacy: FriendPrivacySettings? = null,
    userCrates: List<Crate> = emptyList(),
    onUpdateFriendPrivacy: (FriendPrivacySettings) -> Unit = {},
    onToggleHiddenPlaylist: (Int) -> Unit = {},
    hasYandexAuth: Boolean = true,
    hasSoundCloudAuth: Boolean = false,
    isConnectingYandex: Boolean = false,
    isConnectingSoundCloud: Boolean = false,
    onConnectYandex: () -> Unit = {},
    onDisconnectYandex: () -> Unit = {},
    onConnectSoundCloud: () -> Unit = {},
    onDisconnectSoundCloud: () -> Unit = {},
    onSelectSoundCloudRouting: (SoundCloudRoutingMode) -> Unit = {},
    onSetSoundCloudProxyUrl: (String) -> Unit = {},
    onTestSoundCloudConnection: (suspend () -> Result<String>)? = null,
    onToggleSoundCloudGoFallback: (Boolean) -> Unit = {},
    onLogout: () -> Unit,
    topContentPadding: Dp = 12.dp,
    bottomContentPadding: Dp = 16.dp,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val deckColors = LocalPlatterDeckColors.current
    val strings = LocalPlatterStrings.current
    val uiActions = LocalPlatformUiActions.current
    val scope = rememberCoroutineScope()
    var confirmClearCloud by remember { mutableStateOf(false) }
    var confirmClearOffline by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }
    var scProxyDraft by remember(settings.soundCloudProxyUrl) { mutableStateOf(settings.soundCloudProxyUrl) }
    var scTestStatus by remember { mutableStateOf<String?>(null) }
    var isTestingSc by remember { mutableStateOf(false) }
    var minimizeToTray by remember { mutableStateOf(uiActions.isMinimizeToTrayEnabled()) }
    var localMusicFolders by remember { mutableStateOf(uiActions.getLocalMusicFolders()) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 760.dp)
            .padding(
                PaddingValues(
                    start = 16.dp,
                    top = topContentPadding,
                    end = 16.dp,
                    bottom = bottomContentPadding,
                ),
            ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = strings.settingsCaps,
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.primary,
        )

        // Account card (always render Log Out so user is never trapped if profile hasn't loaded)
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.Transparent,
            shadowElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(
                    cornerRadius = 22.dp,
                    isDark = deckColors.isDark,
                    useContentBackdrop = false,
                    refractionThickness = 14.dp,
                ),
        ) {
            val acc = settings.accountInfo
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = acc?.displayName ?: "Яндекс Музыка",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (acc != null) {
                        Text(
                            text = if (acc.hasPlus) strings.plusActiveLossless else strings.basicAccount,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (acc.hasPlus) colorScheme.primary else colorScheme.onSurfaceVariant,
                        )
                    }
                }
                TextButton(onClick = { confirmLogout = true }) {
                    Text(strings.logOut, color = colorScheme.error)
                }
            }
        }

        // Music Services card (Yandex Music + SoundCloud + Routing + Go+ Fallback)
        Text(strings.musicServicesSection, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.Transparent,
            shadowElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(
                    cornerRadius = 22.dp,
                    isDark = deckColors.isDark,
                    useContentBackdrop = false,
                    refractionThickness = 14.dp,
                ),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(strings.yandexMusic, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(
                            text = if (hasYandexAuth) {
                                "${strings.connectedLabel}${settings.accountInfo?.login?.takeIf { it.isNotBlank() && !hasSoundCloudAuth || hasYandexAuth }?.let { " · $it" }.orEmpty()}"
                            } else {
                                strings.notConnectedLabel
                            },
                            fontSize = 12.sp,
                            color = if (hasYandexAuth) colorScheme.primary else colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (hasYandexAuth) {
                        if (hasSoundCloudAuth) {
                            TextButton(onClick = onDisconnectYandex) {
                                Text(strings.disconnectAction, color = colorScheme.error)
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = onConnectYandex,
                            enabled = !isConnectingYandex,
                            shape = CircleShape,
                        ) {
                            if (isConnectingYandex) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Text(strings.connectAction)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(strings.soundCloudName, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        val scUser = settings.soundCloudAccountInfo?.username
                        Text(
                            text = if (hasSoundCloudAuth) {
                                "${strings.connectedLabel}${scUser?.let { " · @$it" }.orEmpty()}"
                            } else {
                                strings.notConnectedLabel
                            },
                            fontSize = 12.sp,
                            color = if (hasSoundCloudAuth) Color(0xFFFF5500) else colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (hasSoundCloudAuth) {
                        if (hasYandexAuth) {
                            TextButton(onClick = onDisconnectSoundCloud) {
                                Text(strings.disconnectAction, color = colorScheme.error)
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = onConnectSoundCloud,
                            enabled = !isConnectingSoundCloud,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, Color(0xFFFF5500).copy(alpha = 0.6f)),
                        ) {
                            if (isConnectingSoundCloud) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = Color(0xFFFF5500),
                                )
                            } else {
                                Text(strings.connectAction, color = Color(0xFFFF5500))
                            }
                        }
                    }
                }

                Text(
                    text = strings.scRoutingTitle,
                    fontSize = 12.5.sp,
                    color = colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(4.dp),
                ) {
                    val routingModes = listOf(
                        SoundCloudRoutingMode.DIRECT to strings.scRoutingDirect,
                        SoundCloudRoutingMode.PLATTER_RELAY to strings.scRoutingRelay,
                        SoundCloudRoutingMode.CUSTOM_PROXY to strings.scRoutingProxy,
                    )
                    routingModes.forEach { (mode, label) ->
                        val selected = settings.soundCloudRoutingMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(if (selected) Color(0xFFFF5500).copy(alpha = 0.90f) else Color.Transparent)
                                .clickable { onSelectSoundCloudRouting(mode) }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) Color.White else colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (settings.soundCloudRoutingMode == SoundCloudRoutingMode.CUSTOM_PROXY) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = scProxyDraft,
                            onValueChange = { scProxyDraft = it },
                            label = { Text(strings.scProxyUrlLabel, fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f).trackTextInputFocus(),
                        )
                        OutlinedButton(
                            onClick = { onSetSoundCloudProxyUrl(scProxyDraft) },
                            shape = CircleShape,
                        ) {
                            Text(strings.apply)
                        }
                    }
                }

                if (onTestSoundCloudConnection != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = scTestStatus ?: "SoundCloud API",
                            fontSize = 12.sp,
                            color = colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        OutlinedButton(
                            enabled = !isTestingSc,
                            onClick = {
                                scope.launch {
                                    isTestingSc = true
                                    val res = onTestSoundCloudConnection.invoke()
                                    scTestStatus = res.getOrElse { it.localizedMessage ?: "Error" }
                                    isTestingSc = false
                                }
                            },
                            shape = CircleShape,
                        ) {
                            Text(if (isTestingSc) "…" else strings.scTestConnection)
                        }
                    }
                }
            }
        }

        SettingToggleRow(
            title = strings.scGoFallbackTitle,
            subtitle = strings.scGoFallbackSubtitle,
            checked = settings.soundCloudGoFallbackEnabled,
            onCheckedChange = onToggleSoundCloudGoFallback,
        )

        // Theme selector
        Text(strings.themeSection, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Surface(
            shape = CircleShape,
            color = Color.Transparent,
            shadowElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(
                    cornerRadius = 50.dp,
                    isDark = deckColors.isDark,
                    useContentBackdrop = false,
                    refractionThickness = 14.dp,
                    shapeOverride = CircleShape,
                ),
        ) {
            Row(modifier = Modifier.padding(4.dp)) {
                ThemeMode.entries.forEach { mode ->
                    val selected = settings.themeMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (selected) colorScheme.primary.copy(alpha = 0.88f) else Color.Transparent)
                            .clickable { onSelectThemeMode(mode) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = strings.themeLabel(mode),
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        SettingToggleRow(
            title = strings.coverAccentTitle,
            subtitle = strings.coverAccentSubtitle,
            checked = settings.coverAccentEnabled,
            onCheckedChange = onToggleCoverAccent,
        )
        SettingToggleRow(
            title = strings.autoThemeFromCoverTitle,
            subtitle = strings.autoThemeFromCoverSubtitle,
            checked = settings.autoThemeFromCover,
            onCheckedChange = onToggleAutoThemeFromCover,
        )
        SettingToggleRow(
            title = "Новогоднее оформление 2026",
            subtitle = "Еловые ветки, гирлянда, снег и наледь на кнопках",
            checked = settings.holidayThemeEnabled,
            onCheckedChange = onToggleHolidayTheme,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onOpenHolidayRecap,
                shape = CircleShape,
                modifier = Modifier.weight(1f),
            ) {
                Text("Итоги 2026", fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = onReplayHolidayBlizzard,
                shape = CircleShape,
                modifier = Modifier.weight(1f),
            ) {
                Text("Снежная буря", fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        // Language selector
        Text(strings.languageSection, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Surface(
            shape = CircleShape,
            color = Color.Transparent,
            shadowElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(
                    cornerRadius = 50.dp,
                    isDark = deckColors.isDark,
                    useContentBackdrop = false,
                    refractionThickness = 14.dp,
                    shapeOverride = CircleShape,
                ),
        ) {
            Row(modifier = Modifier.padding(4.dp)) {
                AppLanguage.entries.forEach { lang ->
                    val selected = settings.appLanguage == lang
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (selected) colorScheme.primary.copy(alpha = 0.88f) else Color.Transparent)
                            .clickable { onSelectLanguage(lang) }
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = strings.languageLabel(lang),
                            fontSize = 11.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Glass transparency selector
        Text(strings.glassStyleSection, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Surface(
            shape = CircleShape,
            color = Color.Transparent,
            shadowElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(
                    cornerRadius = 50.dp,
                    isDark = deckColors.isDark,
                    useContentBackdrop = false,
                    refractionThickness = 14.dp,
                    shapeOverride = CircleShape,
                ),
        ) {
            Row(modifier = Modifier.padding(4.dp)) {
                listOf(false to strings.glassFull, true to strings.glassModerate).forEach { (isModerate, label) ->
                    val selected = settings.moderateGlassEnabled == isModerate
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (selected) colorScheme.primary.copy(alpha = 0.88f) else Color.Transparent)
                            .clickable { onToggleModerateGlass(isModerate) }
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Audio Quality selector
        Text(strings.audioQualitySection, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AudioQuality.entries.forEach { quality ->
                val selected = settings.audioQuality == quality
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(
                            cornerRadius = 22.dp,
                            isDark = deckColors.isDark,
                            tint = if (selected) colorScheme.primary else Color.Transparent,
                            useContentBackdrop = false,
                            refractionThickness = 14.dp,
                        )
                        .clickable { onSelectQuality(quality) },
                    shape = RoundedCornerShape(22.dp),
                    color = Color.Transparent,
                    shadowElevation = 0.dp,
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
                        Text(strings.qualityLabel(quality), fontSize = 14.sp, color = colorScheme.onSurface)
                    }
                }
            }
        }

        // Tactile & Sound toggles
        SettingToggleRow(
            title = strings.hapticsTitle,
            subtitle = strings.hapticsSubtitle,
            checked = settings.hapticsEnabled,
            onCheckedChange = onToggleHaptics,
        )
        SettingToggleRow(
            title = strings.deckSoundsTitle,
            subtitle = strings.deckSoundsSubtitle,
            checked = settings.needleSoundEnabled,
            onCheckedChange = onToggleNeedleSound,
        )
        SettingToggleRow(
            title = strings.vinylCrackleTitle,
            subtitle = strings.vinylCrackleSubtitle,
            checked = settings.vinylCrackleEnabled,
            onCheckedChange = onToggleCrackle,
        )
        if (!uiActions.isDesktop) {
            SettingToggleRow(
                title = strings.tiltLightingTitle,
                subtitle = strings.tiltLightingSubtitle,
                checked = settings.tiltLightingEnabled,
                onCheckedChange = onToggleTiltLighting,
            )
        }
        SettingToggleRow(
            title = strings.bpmDiscSpeedTitle,
            subtitle = strings.bpmDiscSpeedSubtitle,
            checked = settings.bpmDiscSpeedEnabled,
            onCheckedChange = onToggleBpmDiscSpeed,
        )
        SettingToggleRow(
            title = strings.autoSyncDevicesTitle,
            subtitle = strings.autoSyncDevicesSubtitle,
            checked = settings.autoSyncAcrossDevices,
            onCheckedChange = onToggleAutoSyncDevices,
        )
        SettingToggleRow(
            title = strings.cloudStatsSyncTitle,
            subtitle = strings.cloudStatsSyncSubtitle,
            checked = settings.cloudStatsEnabled,
            onCheckedChange = onToggleCloudStats,
        )
        SettingToggleRow(
            title = strings.fckCensorTitle,
            subtitle = strings.fckCensorSubtitle,
            checked = settings.fckCensorEnabled,
            onCheckedChange = onToggleFckCensor,
        )
        if (settings.fckCensorEnabled) {
            var mirrorDraft by remember(settings.fckCensorMirrorUrl) { mutableStateOf(settings.fckCensorMirrorUrl) }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(
                        cornerRadius = 18.dp,
                        isDark = deckColors.isDark,
                        tint = colorScheme.primary.copy(alpha = 0.25f),
                        useContentBackdrop = false,
                        refractionThickness = 12.dp,
                    ),
                shape = RoundedCornerShape(18.dp),
                color = Color.Transparent,
                shadowElevation = 0.dp,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = strings.fckCensorStatusSummary(
                                    audioCount = fckCensorStatus.replacementsCount,
                                    tracksCount = fckCensorStatus.tracksCount,
                                    albumsCount = fckCensorStatus.albumsCount,
                                ),
                                fontSize = 12.sp,
                                color = colorScheme.onSurfaceVariant,
                            )
                            fckCensorStatus.lastError?.takeIf { it.isNotBlank() }?.let { err ->
                                Text(
                                    text = err,
                                    fontSize = 11.5.sp,
                                    color = colorScheme.error,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onRefreshFckCensor,
                            enabled = !fckCensorStatus.isRefreshing,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            if (fckCensorStatus.isRefreshing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = colorScheme.primary,
                                )
                            } else {
                                Text(strings.fckCensorRefreshAction, fontSize = 12.sp)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = mirrorDraft,
                            onValueChange = { mirrorDraft = it },
                            singleLine = true,
                            label = { Text(strings.fckCensorMirrorLabel, fontSize = 12.sp) },
                            placeholder = { Text("https://raw.githubusercontent.com/...", fontSize = 12.sp) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).trackTextInputFocus(),
                        )
                        if (mirrorDraft.trim() != settings.fckCensorMirrorUrl.trim()) {
                            OutlinedButton(
                                onClick = {
                                    onSetFckCensorMirror(mirrorDraft)
                                    onRefreshFckCensor()
                                },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Text(strings.fckCensorMirrorSave, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        if (uiActions.supportsBatteryOptimizationPrompt()) {
            var ignoringBattery by remember { mutableStateOf(uiActions.isIgnoringBatteryOptimizations()) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(strings.batteryOptimizationTitle, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(
                        text = if (ignoringBattery) {
                            strings.batteryOptimizationUnrestricted
                        } else {
                            strings.batteryOptimizationHint
                        },
                        fontSize = 12.sp,
                        color = if (ignoringBattery) colorScheme.primary else colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(
                    onClick = {
                        uiActions.requestIgnoreBatteryOptimizations()
                        ignoringBattery = uiActions.isIgnoringBatteryOptimizations()
                    },
                    shape = CircleShape,
                    border = BorderStroke(
                        1.dp,
                        if (ignoringBattery) colorScheme.outline else colorScheme.primary.copy(alpha = 0.65f),
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = if (ignoringBattery) colorScheme.onSurface else colorScheme.primary,
                    ),
                ) {
                    Text(strings.configureAction)
                }
            }
        }

        if (uiActions.supportsTraySetting() || uiActions.supportsCustomMusicFolders()) {
            Text(strings.desktopSettingsSection, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            if (uiActions.supportsTraySetting()) {
                SettingToggleRow(
                    title = strings.minimizeToTrayTitle,
                    subtitle = strings.minimizeToTraySubtitle,
                    checked = minimizeToTray,
                    onCheckedChange = { enabled ->
                        minimizeToTray = enabled
                        uiActions.setMinimizeToTrayEnabled(enabled)
                    },
                )
            }
            if (uiActions.supportsCustomMusicFolders()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.Transparent,
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(
                            cornerRadius = 18.dp,
                            isDark = deckColors.isDark,
                            useContentBackdrop = false,
                            refractionThickness = 14.dp,
                        ),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = strings.localMusicFoldersTitle,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 10.dp),
                            )
                            OutlinedButton(
                                onClick = {
                                    uiActions.addLocalMusicFolder { updated ->
                                        localMusicFolders = updated
                                        onRescanLocalMusic()
                                    }
                                },
                                shape = CircleShape,
                                border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.65f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.primary),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text(strings.addFolderAction, fontSize = 12.sp)
                            }
                        }
                        localMusicFolders.forEach { folderPath ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = folderPath,
                                    fontSize = 12.sp,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = {
                                        localMusicFolders = uiActions.removeLocalMusicFolder(folderPath)
                                        onRescanLocalMusic()
                                    },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = strings.delete,
                                        tint = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (friendPrivacy != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = strings.friendsPrivacyTitle.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.primary,
            )
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.Transparent,
                shadowElevation = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(
                        cornerRadius = 22.dp,
                        isDark = deckColors.isDark,
                        useContentBackdrop = false,
                        refractionThickness = 14.dp,
                    ),
            ) {
                FriendPrivacySettingsContent(
                    privacy = friendPrivacy,
                    userCrates = userCrates,
                    accountUid = settings.accountInfo?.uid,
                    onUpdatePrivacy = onUpdateFriendPrivacy,
                    onToggleHiddenPlaylist = onToggleHiddenPlaylist,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }

        // Metro Auto-Preload Queue Settings
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.Transparent,
            shadowElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(
                    cornerRadius = 22.dp,
                    isDark = deckColors.isDark,
                    useContentBackdrop = false,
                    refractionThickness = 14.dp,
                ),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SettingToggleRow(
                    title = strings.autoPreloadTitle,
                    subtitle = strings.autoPreloadSubtitle(settings.autoPreloadTrackCount),
                    checked = settings.autoPreloadQueueEnabled,
                    onCheckedChange = onToggleAutoPreloadQueue,
                )
                if (settings.autoPreloadQueueEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = strings.autoPreloadCountLabel,
                            fontSize = 13.sp,
                            color = colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(3, 5, 10).forEach { count ->
                                val selected = settings.autoPreloadTrackCount == count
                                Surface(
                                    onClick = { onSelectAutoPreloadCount(count) },
                                    shape = CircleShape,
                                    color = if (selected) {
                                        colorScheme.primary.copy(alpha = 0.22f)
                                    } else {
                                        Color.Transparent
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) colorScheme.primary else colorScheme.outline.copy(alpha = 0.45f),
                                    ),
                                ) {
                                    Text(
                                        text = "$count",
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) colorScheme.primary else colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                    }
                    SettingToggleRow(
                        title = strings.autoPreloadWifiOnlyLabel,
                        subtitle = "",
                        checked = settings.autoPreloadWifiOnly,
                        onCheckedChange = onToggleAutoPreloadWifiOnly,
                    )
                }
            }
        }

        // Offline Storage
        val mb = offlineBytes / (1024.0 * 1024.0)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    strings.downloadedTracksTitle,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = strings.mbOnDevice.format(mb),
                    fontSize = 12.sp,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedButton(
                onClick = { confirmClearOffline = true },
                enabled = offlineBytes > 0L,
                shape = CircleShape,
                border = BorderStroke(1.dp, colorScheme.outline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.onSurface),
            ) {
                Text(strings.clear)
            }
        }

        // Listening Recap panel launcher
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(strings.listeningRecapTitle, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(
                    text = strings.listeningRecapSubtitle,
                    fontSize = 12.sp,
                    color = colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = onOpenRecap,
                shape = CircleShape,
                border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.primary),
            ) {
                Text(strings.open)
            }
        }

        // Cloud Listening Stats reset
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(strings.cloudStatsTitle, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(
                    text = strings.cloudStatsSubtitle,
                    fontSize = 12.sp,
                    color = colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = { confirmClearCloud = true },
                shape = CircleShape,
                border = BorderStroke(1.dp, colorScheme.error.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.error),
            ) {
                Text(strings.reset)
            }
        }

        // App Version & GitHub Releases Check
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    strings.updatesTitle,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${strings.versionPrefix} $currentVersion",
                    fontSize = 12.sp,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedButton(
                onClick = onCheckUpdates,
                enabled = !isCheckingUpdate,
                shape = CircleShape,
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
                    Text(strings.checkUpdates)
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
            title = { Text(strings.resetStatsDialogTitle, color = colorScheme.onSurface) },
            text = {
                Text(
                    strings.resetStatsDialogBody,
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
                    Text(strings.delete, color = colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearCloud = false }) {
                    Text(strings.cancel, color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    if (confirmClearOffline) {
        AlertDialog(
            onDismissRequest = { confirmClearOffline = false },
            containerColor = colorScheme.surface,
            title = { Text(strings.downloadedTracksTitle, color = colorScheme.onSurface) },
            text = {
                Text(
                    strings.mbOnDevice.format(offlineBytes / (1024.0 * 1024.0)),
                    color = colorScheme.onSurfaceVariant,
                    fontSize = 14.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearOffline = false
                        onClearOffline()
                    },
                ) {
                    Text(strings.clear, color = colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearOffline = false }) {
                    Text(strings.cancel, color = colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            containerColor = colorScheme.surface,
            title = { Text(strings.logOut, color = colorScheme.onSurface) },
            text = {
                Text(
                    settings.accountInfo?.displayName ?: "",
                    color = colorScheme.onSurfaceVariant,
                    fontSize = 14.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmLogout = false
                        onLogout()
                    },
                ) {
                    Text(strings.logOut, color = colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) {
                    Text(strings.cancel, color = colorScheme.onSurfaceVariant)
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
            if (subtitle.isNotBlank()) {
                Text(subtitle, fontSize = 12.sp, color = colorScheme.onSurfaceVariant)
            }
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
