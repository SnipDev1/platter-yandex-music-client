package com.platter.music

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.platter.music.data.api.ArtistPageData
import com.platter.music.data.api.GlobalSearchResults
import com.platter.music.data.update.AppUpdater
import com.platter.music.data.update.ReleaseUpdate
import com.platter.music.domain.model.Crate
import com.platter.music.domain.model.CrateType
import com.platter.music.domain.model.ThemeMode
import com.platter.music.domain.model.Track
import com.platter.music.ui.artist.ArtistScreen
import com.platter.music.ui.auth.AuthScreen
import com.platter.music.ui.collection.CollectionScreen
import com.platter.music.ui.player.PlayerScreen
import com.platter.music.ui.player.RecordCrateSheet
import com.platter.music.ui.search.SearchScreen
import com.platter.music.ui.settings.SettingsSheet
import com.platter.music.ui.theme.LocalPlatterDeckColors
import com.platter.music.ui.theme.PlatterTheme
import kotlinx.coroutines.launch

private enum class PlatterTab(val title: String) {
    PLAYER("Плеер"),
    COLLECTION("Коллекция"),
    SEARCH("Поиск"),
}

class MainActivity : ComponentActivity() {
    private val notifLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val app = application as PlatterApp

        setContent {
            val settings by app.preferences.settings.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val isDarkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }

            LaunchedEffect(isDarkTheme) {
                val style = if (isDarkTheme) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT,
                    )
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            PlatterTheme(darkTheme = isDarkTheme) {
                PlatterRoot(app = app)
            }
        }
    }
}

@Composable
private fun PlatterRoot(app: PlatterApp) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val colorScheme = MaterialTheme.colorScheme

    var isAuthenticated by remember { mutableStateOf(app.repository.hasToken()) }
    var isAuthenticating by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    var selectedTab by remember { mutableStateOf(PlatterTab.PLAYER) }
    var showSettings by remember { mutableStateOf(false) }
    var isSyncing by remember { mutableStateOf(false) }
    var lastAnimatedSwapEpoch by remember { mutableIntStateOf(0) }

    var openedCrate by remember { mutableStateOf<Crate?>(null) }
    var openedCrateTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var isCrateLoading by remember { mutableStateOf(false) }

    // Artist Page state
    var openedArtistId by remember { mutableStateOf<Long?>(null) }
    var openedArtistName by remember { mutableStateOf("") }
    var artistPageData by remember { mutableStateOf<ArtistPageData?>(null) }
    var artistTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var artistTracksPage by remember { mutableIntStateOf(0) }
    var artistHasMore by remember { mutableStateOf(true) }
    var isArtistLoading by remember { mutableStateOf(false) }
    var isArtistLoadingMore by remember { mutableStateOf(false) }

    var searchResults by remember { mutableStateOf<GlobalSearchResults?>(null) }
    var isSearching by remember { mutableStateOf(false) }

    // Auto-update state
    var availableUpdate by remember { mutableStateOf<ReleaseUpdate?>(null) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var updateDownloadProgress by remember { mutableFloatStateOf(0f) }

    val settings by app.preferences.settings.collectAsStateWithLifecycle()
    val playerState by app.playbackController.state.collectAsStateWithLifecycle()
    val crates by app.repository.cratesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val offlineIds by app.repository.offlineTrackIdsFlow.collectAsStateWithLifecycle(initialValue = emptySet())
    val downloadProgress by app.offlineManager.progress.collectAsStateWithLifecycle()
    val offlineBytes by app.offlineManager.totalOfflineBytes.collectAsStateWithLifecycle(initialValue = 0L)

    // Silent update check on startup
    LaunchedEffect(Unit) {
        runCatching { AppUpdater.checkLatestRelease(BuildConfig.VERSION_NAME) }
            .onSuccess { if (it != null) availableUpdate = it }
    }

    LaunchedEffect(isAuthenticated) {
        if (isAuthenticated) {
            isSyncing = true
            runCatching { app.repository.syncLibrary() }
            isSyncing = false
        }
    }

    LaunchedEffect(playerState.errorMessage) {
        val msg = playerState.errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        app.playbackController.clearError()
    }

    if (!isAuthenticated) {
        AuthScreen(
            isLoading = isAuthenticating,
            errorMessage = authError,
            onSubmitToken = { token ->
                scope.launch {
                    isAuthenticating = true
                    authError = null
                    runCatching { app.repository.authenticateWithToken(token) }
                        .onSuccess {
                            isAuthenticated = true
                            app.playbackController.playWave()
                        }
                        .onFailure { err ->
                            authError = err.localizedMessage ?: "Не удалось войти в Яндекс Музыку"
                        }
                    isAuthenticating = false
                }
            },
        )
        return
    }

    fun openArtist(artistId: Long, name: String) {
        openedArtistId = artistId
        openedArtistName = name
        artistPageData = null
        artistTracks = emptyList()
        artistTracksPage = 0
        artistHasMore = true
        isArtistLoading = true
        scope.launch {
            runCatching {
                val brief = app.repository.getArtistBriefInfo(artistId)
                val page0 = app.repository.getArtistTracksPage(artistId, page = 0, pageSize = 50)
                brief to page0
            }.onSuccess { (brief, page0) ->
                artistPageData = brief
                val merged = if (page0.isNotEmpty()) page0 else brief.popularTracks
                artistTracks = merged
                artistHasMore = page0.size >= 50
            }.onFailure { err ->
                snackbarHostState.showSnackbar(err.localizedMessage ?: "Не удалось загрузить исполнителя")
            }
            isArtistLoading = false
        }
    }

    fun loadMoreArtistTracks() {
        val aid = openedArtistId ?: return
        if (isArtistLoadingMore || !artistHasMore) return
        isArtistLoadingMore = true
        val nextPage = artistTracksPage + 1
        scope.launch {
            runCatching { app.repository.getArtistTracksPage(aid, page = nextPage, pageSize = 50) }
                .onSuccess { more ->
                    if (more.isNotEmpty()) {
                        val existing = artistTracks.mapTo(HashSet()) { it.id }
                        artistTracks = artistTracks + more.filter { existing.add(it.id) }
                        artistTracksPage = nextPage
                    }
                    artistHasMore = more.size >= 50
                }
            isArtistLoadingMore = false
        }
    }

    fun openCrate(crate: Crate) {
        if (crate.type == CrateType.MY_WAVE) {
            app.playbackController.playWave()
            selectedTab = PlatterTab.PLAYER
            return
        }
        if (crate.type == CrateType.ARTIST && crate.ownerUid != null) {
            openArtist(crate.ownerUid, crate.title)
            return
        }
        openedCrate = crate
        openedCrateTracks = emptyList()
        isCrateLoading = true
        scope.launch {
            // Fast cache-first render so large playlists appear immediately
            val cached = runCatching { app.repository.getCachedCrateTracks(crate) }.getOrDefault(emptyList())
            if (cached.isNotEmpty()) {
                openedCrateTracks = cached
                isCrateLoading = false
            }
            runCatching { app.repository.loadCrateTracks(crate) }
                .onSuccess { (updatedCrate, tracks) ->
                    openedCrate = updatedCrate
                    openedCrateTracks = tracks
                }
                .onFailure { err ->
                    if (cached.isEmpty()) {
                        snackbarHostState.showSnackbar(err.localizedMessage ?: "Не удалось открыть плейлист")
                    }
                }
            isCrateLoading = false
        }
    }

    fun startWaveFromCrate(crate: Crate) {
        val seeds = when (crate.type) {
            CrateType.ARTIST -> listOf("artist:${crate.ownerUid}")
            CrateType.ALBUM -> listOf("album:${crate.ownerUid}")
            CrateType.USER_PLAYLIST, CrateType.SMART_PLAYLIST ->
                if (crate.ownerUid != null && crate.kind != null) {
                    listOf("playlist:${crate.ownerUid}_${crate.kind}")
                } else {
                    listOf("user:onyourwave")
                }
            else -> crate.seeds.ifEmpty { listOf("user:onyourwave") }
        }
        app.playbackController.playWave(seeds = seeds, title = "Волна: ${crate.title}")
        selectedTab = PlatterTab.PLAYER
    }

    val deckColors = LocalPlatterDeckColors.current
    val coverPrimaryTarget = playerState.coverPrimaryArgb?.let(::Color) ?: colorScheme.primary
    val coverSecondaryTarget = playerState.coverSecondaryArgb?.let(::Color) ?: colorScheme.secondaryContainer
    val bgTopColor by animateColorAsState(
        targetValue = coverPrimaryTarget,
        animationSpec = tween(700),
        label = "playerBgTop",
    )
    val bgMidColor by animateColorAsState(
        targetValue = coverSecondaryTarget,
        animationSpec = tween(700),
        label = "playerBgMid",
    )
    val bgIntensity by animateFloatAsState(
        targetValue = if (selectedTab == PlatterTab.PLAYER && playerState.currentTrack != null) 1f else 0f,
        animationSpec = tween(450),
        label = "playerBgIntensity",
    )
    val topAlpha = (if (deckColors.isDark) 0.36f else 0.24f) * bgIntensity
    val midAlpha = (if (deckColors.isDark) 0.18f else 0.12f) * bgIntensity

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        bgTopColor.copy(alpha = topAlpha),
                        bgMidColor.copy(alpha = midAlpha),
                        colorScheme.background,
                    ),
                ),
            )
            .systemBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Minimalist Segmented Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colorScheme.surface,
                    border = BorderStroke(1.dp, colorScheme.outline),
                    modifier = Modifier.weight(1f),
                ) {
                    Row(modifier = Modifier.padding(4.dp)) {
                        PlatterTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) colorScheme.primary else Color.Transparent)
                                    .clickable { selectedTab = tab }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = tab.title,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                IconButton(
                    onClick = { showSettings = true },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        Icons.Rounded.Settings,
                        contentDescription = "Настройки",
                        tint = colorScheme.onBackground,
                    )
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                when (selectedTab) {
                    PlatterTab.PLAYER -> {
                        PlayerScreen(
                            playerState = playerState,
                            hapticsEnabled = settings.hapticsEnabled,
                            userPlaylists = crates.filter { it.type == CrateType.USER_PLAYLIST },
                            offlineTrackIds = offlineIds,
                            downloadProgress = downloadProgress,
                            lastAnimatedSwapEpoch = lastAnimatedSwapEpoch,
                            onSwapEpochAnimated = { lastAnimatedSwapEpoch = it },
                            onTogglePlayPause = { app.playbackController.togglePlayPause() },
                            onBeginScrub = { app.playbackController.beginPlatterScrub() },
                            onScrubPosition = { ms -> app.playbackController.updateScrubPosition(ms) },
                            onEndScrub = { ms -> app.playbackController.endPlatterScrub(ms) },
                            onScrubVelocity = { vel -> app.playbackController.updateScrubVelocity(vel) },
                            onCommitLiveSwipeNext = {
                                app.playbackController.commitLiveSwipeNext()
                                lastAnimatedSwapEpoch = app.playbackController.state.value.recordSwapEpoch
                            },
                            onCommitLiveSwipePrev = {
                                app.playbackController.commitLiveSwipePrev()
                                lastAnimatedSwapEpoch = app.playbackController.state.value.recordSwapEpoch
                            },
                            onSeekToMs = { ms -> app.playbackController.seekToMs(ms) },
                            onPrev = { app.playbackController.skipPrevious() },
                            onNext = { app.playbackController.skipNext() },
                            onToggleLike = { app.playbackController.toggleLikeCurrent() },
                            onToggleDislike = { app.playbackController.toggleDislikeCurrent() },
                            onSelectQueueIndex = { idx -> app.playbackController.selectQueueIndex(idx) },
                            onStartWave = { seeds, title, tuning ->
                                app.playbackController.playWave(seeds, title, tuning)
                            },
                            onAddToPlaylist = { playlist, track ->
                                scope.launch {
                                    runCatching { app.repository.addTrackToPlaylist(playlist, track) }
                                        .onSuccess {
                                            snackbarHostState.showSnackbar("Трек добавлен в «${playlist.title}»")
                                        }
                                        .onFailure { err ->
                                            snackbarHostState.showSnackbar(err.localizedMessage ?: "Ошибка добавления")
                                        }
                                }
                            },
                            onDownloadTrack = { track ->
                                app.offlineManager.enqueueTrack(track)
                                scope.launch { snackbarHostState.showSnackbar("Скачивание «${track.title}»…") }
                            },
                            onDownloadCrate = { tracks ->
                                app.offlineManager.enqueueCrate(tracks)
                                scope.launch { snackbarHostState.showSnackbar("Скачивание (${tracks.size})…") }
                            },
                            onStartWaveFromCrate = ::startWaveFromCrate,
                            onOpenArtist = ::openArtist,
                        )
                    }

                    PlatterTab.COLLECTION -> {
                        CollectionScreen(
                            crates = crates,
                            isSyncing = isSyncing,
                            offlineCount = offlineIds.size,
                            onRefreshSync = {
                                scope.launch {
                                    isSyncing = true
                                    runCatching { app.repository.syncLibrary() }
                                        .onFailure { err ->
                                            snackbarHostState.showSnackbar(err.localizedMessage ?: "Ошибка синхронизации")
                                        }
                                    isSyncing = false
                                }
                            },
                            onOpenCrate = ::openCrate,
                            onPlayMyWave = {
                                app.playbackController.playWave()
                                selectedTab = PlatterTab.PLAYER
                            },
                            onCreatePlaylist = { title ->
                                scope.launch {
                                    runCatching { app.repository.createPlaylist(title) }
                                        .onSuccess { snackbarHostState.showSnackbar("Плейлист «$title» создан") }
                                        .onFailure { err ->
                                            snackbarHostState.showSnackbar(err.localizedMessage ?: "Ошибка создания")
                                        }
                                }
                            },
                        )
                    }

                    PlatterTab.SEARCH -> {
                        SearchScreen(
                            results = searchResults,
                            isSearching = isSearching,
                            onSearch = { q, type ->
                                scope.launch {
                                    isSearching = true
                                    runCatching { app.repository.search(q, type) }
                                        .onSuccess { searchResults = it }
                                        .onFailure { err ->
                                            snackbarHostState.showSnackbar(err.localizedMessage ?: "Ошибка поиска")
                                        }
                                    isSearching = false
                                }
                            },
                            onPlayTrack = { track, all ->
                                val idx = all.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                val searchCrate = Crate(
                                    id = "crate_search",
                                    type = CrateType.SEARCH,
                                    title = "Результаты поиска",
                                    trackCount = all.size,
                                )
                                app.playbackController.playCrate(searchCrate, all, idx)
                                selectedTab = PlatterTab.PLAYER
                            },
                            onOpenCrate = ::openCrate,
                            onOpenArtist = ::openArtist,
                            onStartWaveByTrack = { track ->
                                app.playbackController.playWave(
                                    seeds = listOf("track:${track.id}"),
                                    title = "Волна: ${track.title}",
                                )
                                selectedTab = PlatterTab.PLAYER
                            },
                            onDownloadTrack = { track ->
                                app.offlineManager.enqueueTrack(track)
                                scope.launch { snackbarHostState.showSnackbar("Скачивание «${track.title}»…") }
                            },
                        )
                    }
                }
            }
        }

        // Fullscreen Artist Page overlay when opened
        if (openedArtistId != null) {
            ArtistScreen(
                artistName = openedArtistName,
                pageData = artistPageData,
                tracks = artistTracks,
                isLoading = isArtistLoading,
                isLoadingMore = isArtistLoadingMore,
                hasMoreTracks = artistHasMore,
                activeTrackId = playerState.currentTrack?.id,
                onBack = { openedArtistId = null },
                onPlayTrack = { idx, list ->
                    val artistCrate = Crate(
                        id = "art_${openedArtistId}",
                        type = CrateType.ARTIST,
                        title = artistPageData?.name ?: openedArtistName,
                        ownerUid = openedArtistId,
                        trackCount = list.size,
                    )
                    openedArtistId = null
                    app.playbackController.playCrate(artistCrate, list, idx)
                    selectedTab = PlatterTab.PLAYER
                },
                onStartWaveByArtist = { aid, name ->
                    openedArtistId = null
                    app.playbackController.playWave(
                        seeds = listOf("artist:$aid"),
                        title = "Волна: $name",
                    )
                    selectedTab = PlatterTab.PLAYER
                },
                onOpenAlbum = { album -> openCrate(album) },
                onOpenArtist = ::openArtist,
                onDownloadTrack = { track ->
                    app.offlineManager.enqueueTrack(track)
                    scope.launch { snackbarHostState.showSnackbar("Скачивание «${track.title}»…") }
                },
                onLoadMoreTracks = ::loadMoreArtistTracks,
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp),
        )
    }

    openedCrate?.let { crate ->
        RecordCrateSheet(
            crate = crate,
            tracks = openedCrateTracks,
            isLoading = isCrateLoading,
            activeTrackId = playerState.currentTrack?.id,
            offlineTrackIds = offlineIds,
            downloadProgress = downloadProgress,
            hapticsEnabled = settings.hapticsEnabled,
            onSelectTrack = { index, tracks ->
                openedCrate = null
                openedArtistId = null
                app.playbackController.playCrate(crate, tracks, index)
                selectedTab = PlatterTab.PLAYER
            },
            onDownloadCrate = { tracks ->
                app.offlineManager.enqueueCrate(tracks)
                scope.launch { snackbarHostState.showSnackbar("Скачивание «${crate.title}»…") }
            },
            onDownloadTrack = { track ->
                app.offlineManager.enqueueTrack(track)
            },
            onStartWaveFromCrate = { c ->
                openedCrate = null
                openedArtistId = null
                startWaveFromCrate(c)
            },
            onRemoveFromUserPlaylist = if (crate.type == CrateType.USER_PLAYLIST) {
                { index ->
                    scope.launch {
                        runCatching { app.repository.removeTrackFromPlaylist(crate, index) }
                            .onSuccess { updated ->
                                openedCrate = updated
                                openedCrateTracks = openedCrateTracks.toMutableList().also {
                                    if (index in it.indices) it.removeAt(index)
                                }
                            }
                            .onFailure { err ->
                                snackbarHostState.showSnackbar(err.localizedMessage ?: "Не удалось удалить трек")
                            }
                    }
                }
            } else {
                null
            },
            onDismiss = { openedCrate = null },
        )
    }

    if (showSettings) {
        SettingsSheet(
            settings = settings,
            offlineBytes = offlineBytes,
            currentVersion = BuildConfig.VERSION_NAME,
            isCheckingUpdate = isCheckingUpdate,
            onCheckUpdates = {
                scope.launch {
                    isCheckingUpdate = true
                    runCatching { AppUpdater.checkLatestRelease(BuildConfig.VERSION_NAME) }
                        .onSuccess { update ->
                            if (update != null) {
                                showSettings = false
                                availableUpdate = update
                            } else {
                                snackbarHostState.showSnackbar("Установлена последняя версия (${BuildConfig.VERSION_NAME})")
                            }
                        }
                        .onFailure {
                            snackbarHostState.showSnackbar("Не удалось проверить обновления")
                        }
                    isCheckingUpdate = false
                }
            },
            onSelectThemeMode = { app.preferences.setThemeMode(it) },
            onSelectQuality = { app.preferences.setAudioQuality(it) },
            onToggleHaptics = { app.preferences.setHapticsEnabled(it) },
            onToggleNeedleSound = { app.preferences.setNeedleSoundEnabled(it) },
            onToggleCrackle = { app.preferences.setVinylCrackleEnabled(it) },
            onClearOffline = { scope.launch { app.offlineManager.clearAll() } },
            onLogout = {
                scope.launch {
                    app.playbackController.liftTonearm()
                    app.repository.logout()
                    isAuthenticated = false
                }
            },
            onDismiss = { showSettings = false },
        )
    }

    availableUpdate?.let { update ->
        AlertDialog(
            onDismissRequest = { if (!isDownloadingUpdate) availableUpdate = null },
            containerColor = colorScheme.surface,
            title = {
                Text(
                    text = "Доступно обновление ${update.tagName}",
                    color = colorScheme.onSurface,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = update.releaseNotes,
                        fontSize = 13.sp,
                        color = colorScheme.onSurfaceVariant,
                    )
                    if (isDownloadingUpdate) {
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { updateDownloadProgress },
                            modifier = Modifier.fillMaxWidth(),
                            color = colorScheme.primary,
                        )
                        Text(
                            text = "Скачивание: ${(updateDownloadProgress * 100).toInt()}%",
                            fontSize = 12.sp,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isDownloadingUpdate,
                    onClick = {
                        scope.launch {
                            isDownloadingUpdate = true
                            updateDownloadProgress = 0f
                            runCatching {
                                val file = AppUpdater.downloadApk(context, update.apkDownloadUrl) { p ->
                                    updateDownloadProgress = p
                                }
                                AppUpdater.launchApkInstaller(context, file)
                            }.onFailure { err ->
                                snackbarHostState.showSnackbar(err.localizedMessage ?: "Ошибка загрузки обновления")
                            }
                            isDownloadingUpdate = false
                            availableUpdate = null
                        }
                    },
                ) {
                    Text(if (isDownloadingUpdate) "Загрузка…" else "Обновить", color = colorScheme.primary)
                }
            },
            dismissButton = {
                if (!isDownloadingUpdate) {
                    TextButton(onClick = { availableUpdate = null }) {
                        Text("Позже", color = colorScheme.onSurfaceVariant)
                    }
                }
            },
        )
    }
}
