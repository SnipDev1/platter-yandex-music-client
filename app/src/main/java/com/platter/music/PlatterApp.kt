package com.platter.music

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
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
import com.platter.music.platform.PlatterHaptic
import com.platter.music.platform.ShareOutcome
import com.platter.music.platform.buildAmbientCoverImageRequest
import com.platter.music.ui.theme.PlatterStrings
import java.io.File
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.platter.music.notifications.PlatterNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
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
            LeastRecentlyUsedCacheEvictor(512L * 1024L * 1024L),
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

    @Volatile
    internal var pickChatImageCallback: ((onResult: (Result<ByteArray>?) -> Unit) -> Unit)? = null

    private val pushScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var cachedPushToken: String? = null

    fun onFcmTokenRefreshed(token: String) {
        val clean = token.trim().takeIf { it.isNotEmpty() } ?: return
        cachedPushToken = clean
        if (::container.isInitialized && container.repository.hasToken()) {
            pushScope.launch {
                val devId = container.preferences.getOrCreateDeviceId()
                runCatching { container.friendsApi.registerPushToken(devId, clean, "android") }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        com.platter.music.platform.initPlatformRztContext(this)
        pushScope.launch {
            com.platter.music.platform.preloadAndroidVinylTextures()
        }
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

            override fun pickChatImage(onResult: (Result<ByteArray>?) -> Unit) {
                val cb = pickChatImageCallback
                if (cb != null) {
                    cb(onResult)
                } else {
                    pickPlaylistCoverImage(onResult)
                }
            }

            override fun copyToClipboard(label: String, text: String) {
                AndroidMediaHelper.copyToClipboard(this@PlatterApp, label, text)
            }

            override fun shareText(title: String, text: String): Boolean =
                AndroidMediaHelper.shareText(this@PlatterApp, title, text)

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
                    pushScope.launch {
                        runCatching { loader.diskCache?.clear() }
                        runCatching {
                            mediaSimpleCache.keys.toList().forEach { key ->
                                runCatching { mediaSimpleCache.removeResource(key) }
                            }
                        }
                    }
                }
            }

            override fun vibrateHoldStep(intensity: Float) {
                if (!container.preferences.settings.value.hapticsEnabled) return
                runCatching {
                    val vib = resolveVibrator() ?: return
                    if (!vib.hasVibrator()) return
                    val p = intensity.coerceIn(0f, 1f)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                        vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)
                    ) {
                        val comp = VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, (0.28f + p * 0.72f).coerceIn(0.15f, 1f))
                            .compose()
                        vib.vibrate(comp)
                        return
                    }
                    val durationMs = (10L + p * 14L).toLong()
                    val amplitude = if (vib.hasAmplitudeControl()) {
                        (36 + p * 205f).toInt().coerceIn(1, 255)
                    } else {
                        VibrationEffect.DEFAULT_AMPLITUDE
                    }
                    vib.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
                }
            }

            override fun vibrateActionBurst() {
                triggerHaptic(PlatterHaptic.SUCCESS)
            }

            override fun triggerHaptic(type: PlatterHaptic) {
                if (!container.preferences.settings.value.hapticsEnabled) return
                runCatching {
                    val vib = resolveVibrator() ?: return
                    if (!vib.hasVibrator()) return
                    val supportsPrimitives = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                    when (type) {
                        PlatterHaptic.LIGHT_TAP -> {
                            if (supportsPrimitives && vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK)) {
                                vib.vibrate(
                                    VibrationEffect.startComposition()
                                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.55f)
                                        .compose(),
                                )
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                vib.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
                            } else {
                                vib.vibrate(VibrationEffect.createOneShot(10L, if (vib.hasAmplitudeControl()) 90 else VibrationEffect.DEFAULT_AMPLITUDE))
                            }
                        }
                        PlatterHaptic.TICK -> {
                            if (supportsPrimitives && vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)) {
                                vib.vibrate(
                                    VibrationEffect.startComposition()
                                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.65f)
                                        .compose(),
                                )
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                vib.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
                            } else {
                                vib.vibrate(VibrationEffect.createOneShot(8L, if (vib.hasAmplitudeControl()) 110 else VibrationEffect.DEFAULT_AMPLITUDE))
                            }
                        }
                        PlatterHaptic.MEDIUM_CLICK -> {
                            if (supportsPrimitives && vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)) {
                                vib.vibrate(
                                    VibrationEffect.startComposition()
                                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.85f)
                                        .compose(),
                                )
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                vib.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
                            } else {
                                vib.vibrate(VibrationEffect.createOneShot(16L, if (vib.hasAmplitudeControl()) 150 else VibrationEffect.DEFAULT_AMPLITUDE))
                            }
                        }
                        PlatterHaptic.HEAVY_THUD -> {
                            if (supportsPrimitives && vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_THUD)) {
                                vib.vibrate(
                                    VibrationEffect.startComposition()
                                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.92f)
                                        .compose(),
                                )
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                vib.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
                            } else {
                                vib.vibrate(VibrationEffect.createOneShot(24L, if (vib.hasAmplitudeControl()) 210 else VibrationEffect.DEFAULT_AMPLITUDE))
                            }
                        }
                        PlatterHaptic.SUCCESS -> {
                            if (supportsPrimitives &&
                                vib.areAllPrimitivesSupported(
                                    VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
                                    VibrationEffect.Composition.PRIMITIVE_CLICK,
                                )
                            ) {
                                vib.vibrate(
                                    VibrationEffect.startComposition()
                                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.72f)
                                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f, 18)
                                        .compose(),
                                )
                            } else if (vib.hasAmplitudeControl()) {
                                vib.vibrate(VibrationEffect.createWaveform(longArrayOf(0L, 24L, 22L, 42L), intArrayOf(0, 175, 0, 255), -1))
                            } else {
                                vib.vibrate(VibrationEffect.createOneShot(45L, VibrationEffect.DEFAULT_AMPLITUDE))
                            }
                        }
                        PlatterHaptic.ERROR -> {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                vib.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK))
                            } else if (vib.hasAmplitudeControl()) {
                                vib.vibrate(VibrationEffect.createWaveform(longArrayOf(0L, 28L, 38L, 28L), intArrayOf(0, 210, 0, 210), -1))
                            } else {
                                vib.vibrate(VibrationEffect.createOneShot(60L, VibrationEffect.DEFAULT_AMPLITUDE))
                            }
                        }
                        PlatterHaptic.REACTION_RECEIVED -> {
                            if (supportsPrimitives &&
                                vib.areAllPrimitivesSupported(
                                    VibrationEffect.Composition.PRIMITIVE_CLICK,
                                    VibrationEffect.Composition.PRIMITIVE_THUD,
                                )
                            ) {
                                vib.vibrate(
                                    VibrationEffect.startComposition()
                                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.85f)
                                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 1.0f, 55)
                                        .compose(),
                                )
                            } else if (vib.hasAmplitudeControl()) {
                                vib.vibrate(VibrationEffect.createWaveform(longArrayOf(0L, 28L, 45L, 55L), intArrayOf(0, 190, 0, 255), -1))
                            } else {
                                vib.vibrate(VibrationEffect.createOneShot(75L, VibrationEffect.DEFAULT_AMPLITUDE))
                            }
                        }
                        PlatterHaptic.MESSAGE_SENT -> {
                            if (supportsPrimitives && vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)) {
                                vib.vibrate(
                                    VibrationEffect.startComposition()
                                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.62f)
                                        .compose(),
                                )
                            } else {
                                vib.vibrate(VibrationEffect.createOneShot(12L, if (vib.hasAmplitudeControl()) 125 else VibrationEffect.DEFAULT_AMPLITUDE))
                            }
                        }
                    }
                }
            }

            override fun getPushDeviceToken(): String? = cachedPushToken

            override fun showLocalNotification(
                id: Int,
                channel: String,
                title: String,
                body: String,
                deepLink: String?,
                eventId: String?,
                kind: String?,
                chatId: Long,
                messageId: Long,
                senderName: String?,
                requesterUid: Long,
                roomCode: String?,
            ) {
                PlatterNotificationHelper.showNotification(
                    context = this@PlatterApp,
                    id = id,
                    channelId = channel,
                    title = title,
                    body = body,
                    deepLink = deepLink,
                    eventId = eventId,
                    kind = kind,
                    chatId = chatId,
                    messageId = messageId,
                    senderName = senderName,
                    requesterUid = requesterUid,
                    roomCode = roomCode,
                )
            }

            override fun cancelChatNotification(chatId: Long) {
                PlatterNotificationHelper.cancelChatNotification(this@PlatterApp, chatId)
            }

            override fun supportsBatteryOptimizationPrompt(): Boolean = true

            override fun isIgnoringBatteryOptimizations(): Boolean {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
                return pm.isIgnoringBatteryOptimizations(packageName)
            }

            override fun requestIgnoreBatteryOptimizations() {
                runCatching {
                    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    startActivity(intent)
                }.onFailure {
                    runCatching {
                        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", packageName, null)
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        startActivity(fallback)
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

            override suspend fun savePngImage(
                fileName: String,
                pngBytes: ByteArray,
            ): String? = AndroidMediaHelper.savePngImage(this@PlatterApp, fileName, pngBytes)

            override suspend fun sharePngImage(
                fileName: String,
                pngBytes: ByteArray,
                title: String,
                caption: String,
            ): ShareOutcome? = AndroidMediaHelper.sharePngImage(this@PlatterApp, fileName, pngBytes, title, caption)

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

            override fun copyLocalAudioToTempFile(uriString: String, destFile: File, maxBytes: Long): Boolean {
                return runCatching {
                    val uri = Uri.parse(uriString)
                    val input = contentResolver.openInputStream(uri) ?: return@runCatching false
                    input.use { src ->
                        destFile.outputStream().use { dst ->
                            val buf = ByteArray(64 * 1024)
                            var total = 0L
                            while (true) {
                                val n = src.read(buf)
                                if (n < 0) break
                                total += n
                                if (total > maxBytes) {
                                    runCatching { destFile.delete() }
                                    return@runCatching false
                                }
                                dst.write(buf, 0, n)
                            }
                        }
                    }
                    destFile.isFile && destFile.length() > 16L
                }.getOrDefault(false)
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
                    add(
                        OfflineCoverCoilInterceptor(
                            offlineManager = container.offlineManager,
                            diskCacheProvider = { runCatching { SingletonImageLoader.get(context).diskCache }.getOrNull() },
                        ),
                    )
                    add(AndroidLocalAudioCoverFetcher.Factory(context))
                    add(OkHttpNetworkFetcherFactory(callFactory = { container.api.httpClient }))
                }
                .memoryCache {
                    MemoryCache.Builder()
                        .maxSizePercent(context, 0.14)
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
                val targetSize = when {
                    url.endsWith("/200x200", ignoreCase = true) -> 200
                    url.endsWith("/300x300", ignoreCase = true) -> 300
                    else -> 600
                }
                loader.enqueue(
                    ImageRequest.Builder(this)
                        .data(url)
                        .size(targetSize)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .build(),
                )
            }
            urls.firstOrNull()?.let { ambientUrl ->
                loader.enqueue(buildAmbientCoverImageRequest(this, ambientUrl))
            }
        }

        PlatterNotificationHelper.ensureChannels(this)
        runCatching {
            if (FirebaseApp.getApps(this).isNotEmpty()) {
                FirebaseMessaging.getInstance().token.addOnSuccessListener { tok ->
                    if (!tok.isNullOrBlank()) {
                        onFcmTokenRefreshed(tok)
                    }
                }
            }
        }
    }
}
