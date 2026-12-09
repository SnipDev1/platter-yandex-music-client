package com.platter.music

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowRgb565
import com.platter.music.data.local.AppPreferences
import com.platter.music.data.local.OfflineCoverCoilInterceptor
import com.platter.music.data.local.PlatterDatabase
import com.platter.music.data.local.createAndroidPlatterDatabase
import com.platter.music.data.repository.MusicRepository
import com.platter.music.data.update.AppUpdater
import com.platter.music.data.update.ReleaseUpdate
import com.platter.music.domain.ListeningRecap
import com.platter.music.playback.AndroidMedia3PlaybackBackend
import com.platter.music.playback.PlaybackController
import com.platter.music.playback.ScrubAudioBuffer
import com.platter.music.platform.AndroidCoverAccentExtractor
import com.platter.music.platform.AndroidKeyValueStore
import com.platter.music.platform.AndroidLocalAudioCoverFetcher
import com.platter.music.platform.AndroidLocalAudioProvider
import com.platter.music.platform.AndroidMediaHelper
import com.platter.music.platform.AndroidPlatformPaths
import com.platter.music.platform.AndroidSecureTokenStore
import com.platter.music.platform.AndroidVinylAudioOutput
import com.platter.music.platform.PlatformUiActions
import com.platter.music.platform.ShareOutcome
import com.platter.music.ui.theme.PlatterStrings
import java.io.File
import okio.Path.Companion.toOkioPath

@OptIn(UnstableApi::class)
class PlatterApp : Application() {
    lateinit var container: PlatterContainer
        private set

    val preferences: AppPreferences get() = container.preferences
    val database: PlatterDatabase get() = container.database
    val repository: MusicRepository get() = container.repository
    val scrubAudioBuffer: ScrubAudioBuffer get() = container.scrubAudioBuffer
    val playbackController: PlaybackController get() = container.playbackController

    val mediaSimpleCache: SimpleCache by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        SimpleCache(
            File(cacheDir, "media_cache"),
            LeastRecentlyUsedCacheEvictor(256L * 1024L * 1024L),
            StandaloneDatabaseProvider(this),
        )
    }

    @Volatile
    var onServiceSyncTrackState: ((isLiked: Boolean, isDisliked: Boolean, hasNext: Boolean, hasPrev: Boolean) -> Unit)? = null

    @Volatile
    var onServiceTimelineReset: ((positionMs: Long) -> Unit)? = null

    @Volatile
    var onServiceAutoTransition: ((mediaId: String) -> Unit)? = null

    @Volatile
    internal var requestAudioPermissionCallback: ((onResult: (Boolean) -> Unit) -> Unit)? = null

    @Volatile
    internal var pickCoverImageCallback: ((onResult: (Result<ByteArray>?) -> Unit) -> Unit)? = null

    override fun onCreate() {
        super.onCreate()
        com.platter.music.platform.initPlatformRztContext(this)
        val paths = AndroidPlatformPaths(this)
        val tokenStore = AndroidSecureTokenStore(this)
        val keyValueStore = AndroidKeyValueStore(this)
        val database = createAndroidPlatterDatabase(this)
        val localAudioProvider = AndroidLocalAudioProvider(this)
        val vinylOutput = AndroidVinylAudioOutput()
        val backend = AndroidMedia3PlaybackBackend(this)
        val coverExtractor = AndroidCoverAccentExtractor(this)

        val uiActions = object : PlatformUiActions {
            override val appVersionName: String = BuildConfig.VERSION_NAME
            override val isDesktop: Boolean = false
            override val deviceDisplayName: String = run {
                val model = android.os.Build.MODEL?.trim().orEmpty()
                val brand = android.os.Build.MANUFACTURER?.trim().orEmpty()
                when {
                    model.isBlank() -> brand.ifBlank { "Android" }
                    brand.isBlank() || model.startsWith(brand, ignoreCase = true) -> model
                    else -> "$brand $model"
                }
            }

            override fun hasLocalAudioPermission(): Boolean = localAudioProvider.hasPermission()

            override fun requestLocalAudioPermission(onResult: (Boolean) -> Unit) {
                val cb = requestAudioPermissionCallback
                if (cb != null) {
                    cb(onResult)
                } else {
                    onResult(hasLocalAudioPermission())
                }
            }

            override fun pickPlaylistCoverImage(onResult: (Result<ByteArray>?) -> Unit) {
                val cb = pickCoverImageCallback
                if (cb != null) {
                    cb(onResult)
                } else {
                    onResult(null)
                }
            }

            override fun copyToClipboard(label: String, text: String) {
                AndroidMediaHelper.copyToClipboard(this@PlatterApp, label, text)
            }

            override fun shareText(title: String, text: String): Boolean {
                AndroidMediaHelper.shareText(this@PlatterApp, title, text)
                return true
            }

            override fun openExternalUrl(url: String) {
                AndroidMediaHelper.openExternalUrl(this@PlatterApp, url)
            }

            override fun clearOAuthSession() {
                runCatching {
                    val cookieManager = android.webkit.CookieManager.getInstance()
                    cookieManager.removeAllCookies(null)
                    cookieManager.flush()
                }
                runCatching {
                    val loader = SingletonImageLoader.get(this@PlatterApp)
                    loader.memoryCache?.clear()
                    loader.diskCache?.clear()
                }
                runCatching {
                    mediaSimpleCache.keys.toList().forEach { key ->
                        runCatching { mediaSimpleCache.removeResource(key) }
                    }
                }
            }

            override fun vibrateHoldStep(intensity: Float) {
                runCatching {
                    val vib = resolveVibrator() ?: return
                    if (!vib.hasVibrator()) return
                    val p = intensity.coerceIn(0f, 1f)
                    val durationMs = (12L + p * 16L).toLong()
                    val amplitude = if (vib.hasAmplitudeControl()) {
                        (28 + p * 215f).toInt().coerceIn(1, 255)
                    } else {
                        VibrationEffect.DEFAULT_AMPLITUDE
                    }
                    vib.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
                }
            }

            override fun vibrateActionBurst() {
                runCatching {
                    val vib = resolveVibrator() ?: return
                    if (!vib.hasVibrator()) return
                    if (vib.hasAmplitudeControl()) {
                        vib.vibrate(
                            VibrationEffect.createWaveform(
                                longArrayOf(0L, 30L, 22L, 52L),
                                intArrayOf(0, 185, 0, 255),
                                -1,
                            ),
                        )
                    } else {
                        vib.vibrate(VibrationEffect.createOneShot(55L, VibrationEffect.DEFAULT_AMPLITUDE))
                    }
                }
            }

            private fun resolveVibrator(): Vibrator? =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }

            override suspend fun shareRecapPoster(
                recap: ListeningRecap,
                strings: PlatterStrings,
                coverUrl: String?,
                bgColor: Int,
                surfaceColor: Int,
                surfaceVariantColor: Int,
                primaryColor: Int,
                onPrimaryColor: Int,
                onSurfaceColor: Int,
                mutedColor: Int,
                outlineColor: Int,
                vinylBodyColor: Int,
                summaryText: String,
            ): ShareOutcome {
                AndroidMediaHelper.shareRecapPoster(
                    context = this@PlatterApp,
                    recap = recap,
                    strings = strings,
                    coverUrl = coverUrl,
                    bgColor = bgColor,
                    surfaceColor = surfaceColor,
                    surfaceVariantColor = surfaceVariantColor,
                    primaryColor = primaryColor,
                    onPrimaryColor = onPrimaryColor,
                    onSurfaceColor = onSurfaceColor,
                    mutedColor = mutedColor,
                    outlineColor = outlineColor,
                    vinylBodyColor = vinylBodyColor,
                    summaryText = summaryText,
                )
                return ShareOutcome.OpenedSystemShare
            }

            override suspend fun checkLatestUpdate(): ReleaseUpdate? =
                AppUpdater.checkLatestRelease(
                    currentVersion = BuildConfig.VERSION_NAME,
                    userAgent = "Platter-Android/${BuildConfig.VERSION_NAME}",
                    allowReleasePageFallback = false,
                    assetSelector = { assets ->
                        assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                    },
                )

            override suspend fun downloadAndApplyUpdate(
                update: ReleaseUpdate,
                onProgress: (Float) -> Unit,
            ): String? {
                val file = AppUpdater.downloadFile(
                    updatesDir = File(cacheDir, "updates"),
                    fileName = "platter-update.apk",
                    url = update.downloadUrl,
                    onProgress = onProgress,
                    expectedSizeBytes = update.sizeBytes,
                )
                AndroidMediaHelper.launchApkInstaller(this@PlatterApp, file)
                return null
            }
        }

        container = PlatterContainer(
            paths = paths,
            tokenStore = tokenStore,
            keyValueStore = keyValueStore,
            database = database,
            localAudioProvider = localAudioProvider,
            vinylAudioOutput = vinylOutput,
            playbackBackend = backend,
            coverAccentExtractor = coverExtractor,
            uiActions = uiActions,
        )

        SingletonImageLoader.setSafe { context ->
            ImageLoader.Builder(context)
                .allowRgb565(true)
                .components {
                    add(OfflineCoverCoilInterceptor(container.offlineManager))
                    add(AndroidLocalAudioCoverFetcher.Factory(context))
                    add(OkHttpNetworkFetcherFactory(callFactory = { container.api.httpClient }))
                }
                .memoryCache {
                    MemoryCache.Builder()
                        .maxSizePercent(context, 0.25)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(cacheDir.resolve("image_cache").toOkioPath())
                        .maxSizeBytes(128L * 1024L * 1024L)
                        .build()
                }
                .build()
        }

        container.repository.onWarmCoverUrls = { urls ->
            val loader = SingletonImageLoader.get(this)
            for (url in urls) {
                loader.enqueue(
                    ImageRequest.Builder(this)
                        .data(url)
                        .memoryCachePolicy(CachePolicy.DISABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .build(),
                )
            }
        }
    }
}
