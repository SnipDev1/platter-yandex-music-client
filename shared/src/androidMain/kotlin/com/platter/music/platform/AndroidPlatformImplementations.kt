package com.platter.music.platform

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Size as AndroidSize
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.palette.graphics.Palette
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.Uri as CoilUri
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.pxOrElse
import coil3.toBitmap
import com.platter.music.domain.ListeningRecap
import com.platter.music.domain.model.Track
import com.platter.music.playback.extractCoverPaletteFromArgbPixels
import com.platter.music.ui.components.recapEllipsize
import com.platter.music.ui.theme.PlatterStrings
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.KeyStore
import java.security.MessageDigest
import java.security.UnrecoverableKeyException
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.AEADBadTagException
import javax.crypto.BadPaddingException
import javax.crypto.Cipher
import javax.crypto.IllegalBlockSizeException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class AndroidPlatformPaths(context: Context) : PlatformPaths {
    private val appContext = context.applicationContext
    override val filesDir: File get() = appContext.filesDir
    override val cacheDir: File get() = appContext.cacheDir
}

class AndroidKeyValueStore(
    context: Context,
    prefsName: String = "platter_app_prefs",
) : KeyValueStore {
    private val prefs = context.applicationContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    override fun getString(key: String, defaultValue: String?): String? =
        prefs.getString(key, defaultValue)

    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        prefs.getBoolean(key, defaultValue)

    override fun putBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }

    override fun getLong(key: String, defaultValue: Long): Long =
        prefs.getLong(key, defaultValue)

    override fun putLong(key: String, value: Long) {
        prefs.edit().putLong(key, value).apply()
    }

    override fun getStringSet(key: String, defaultValue: Set<String>): Set<String> =
        prefs.getStringSet(key, defaultValue)?.toSet() ?: defaultValue

    override fun putStringSet(key: String, value: Set<String>) {
        prefs.edit().putStringSet(key, value).apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }
}

class AndroidSecureTokenStore(context: Context) : SecureTokenStore {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var cachedToken: String? = null

    @Volatile
    private var cachedStatsJwt: String? = null

    @Volatile
    private var cachedStatsUid: Long = 0L

    @Volatile
    private var cachedStatsExpiresAtMs: Long = 0L

    override fun saveToken(token: String) {
        val trimmed = token.trim()
        require(trimmed.isNotEmpty()) { "Token cannot be empty" }
        val encoded = encryptString(trimmed)
        prefs.edit().putString(KEY_TOKEN_ENC, encoded).apply()
        cachedToken = trimmed
    }

    override fun getToken(): String? {
        cachedToken?.let { return it }
        val encoded = prefs.getString(KEY_TOKEN_ENC, null) ?: return null
        return when (val result = decryptStringDetailed(encoded)) {
            is DecryptResult.Ok -> {
                cachedToken = result.value
                result.value
            }
            DecryptResult.PermanentFailure -> {
                prefs.edit().remove(KEY_TOKEN_ENC).apply()
                null
            }
            DecryptResult.TransientFailure -> null
        }
    }

    override fun hasStoredToken(): Boolean =
        cachedToken != null || !prefs.getString(KEY_TOKEN_ENC, null).isNullOrBlank()

    override fun clearToken() {
        cachedToken = null
        prefs.edit().remove(KEY_TOKEN_ENC).apply()
        clearStatsSession()
    }

    override fun saveStatsSession(uid: Long, jwt: String) {
        saveStatsSession(uid, jwt, 0L)
    }

    override fun saveStatsSession(uid: Long, jwt: String, expiresAtMs: Long) {
        val trimmed = jwt.trim()
        if (uid <= 0L || trimmed.isEmpty()) return
        val encoded = encryptString(trimmed)
        prefs.edit()
            .putString(KEY_STATS_JWT_ENC, encoded)
            .putLong(KEY_STATS_UID, uid)
            .putLong(KEY_STATS_EXPIRES_AT, expiresAtMs)
            .apply()
        cachedStatsUid = uid
        cachedStatsJwt = trimmed
        cachedStatsExpiresAtMs = expiresAtMs
    }

    override fun getStatsJwt(expectedUid: Long): String? {
        if (expectedUid <= 0L) return null
        if (cachedStatsUid == expectedUid && !cachedStatsJwt.isNullOrBlank()) {
            return cachedStatsJwt
        }
        val storedUid = prefs.getLong(KEY_STATS_UID, 0L)
        if (storedUid != expectedUid) return null
        val encoded = prefs.getString(KEY_STATS_JWT_ENC, null) ?: return null
        return when (val result = decryptStringDetailed(encoded)) {
            is DecryptResult.Ok -> {
                cachedStatsUid = expectedUid
                cachedStatsJwt = result.value
                cachedStatsExpiresAtMs = prefs.getLong(KEY_STATS_EXPIRES_AT, 0L)
                result.value
            }
            DecryptResult.PermanentFailure -> {
                clearStatsSession()
                null
            }
            DecryptResult.TransientFailure -> null
        }
    }

    override fun getStatsJwtExpiresAtMs(expectedUid: Long): Long {
        if (expectedUid <= 0L) return 0L
        if (cachedStatsUid == expectedUid && cachedStatsExpiresAtMs > 0L) {
            return cachedStatsExpiresAtMs
        }
        val storedUid = prefs.getLong(KEY_STATS_UID, 0L)
        if (storedUid != expectedUid) return 0L
        return prefs.getLong(KEY_STATS_EXPIRES_AT, 0L)
    }

    override fun clearStatsSession() {
        cachedStatsUid = 0L
        cachedStatsJwt = null
        cachedStatsExpiresAtMs = 0L
        prefs.edit()
            .remove(KEY_STATS_JWT_ENC)
            .remove(KEY_STATS_UID)
            .remove(KEY_STATS_EXPIRES_AT)
            .apply()
    }

    private sealed interface DecryptResult {
        data class Ok(val value: String) : DecryptResult
        data object PermanentFailure : DecryptResult
        data object TransientFailure : DecryptResult
    }

    private fun encryptString(plaintext: String): String {
        val plainBytes = plaintext.toByteArray(Charsets.UTF_8)
        for (attempt in 0..1) {
            try {
                val key = getOrCreateKey(forceRecreate = attempt > 0)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, key)
                val iv = cipher.iv
                val encrypted = cipher.doFinal(plainBytes)
                val payload = ByteArray(iv.size + encrypted.size).apply {
                    System.arraycopy(iv, 0, this, 0, iv.size)
                    System.arraycopy(encrypted, 0, this, iv.size, encrypted.size)
                }
                return Base64.encodeToString(payload, Base64.NO_WRAP)
            } catch (e: UnrecoverableKeyException) {
                if (attempt == 1) throw e
            } catch (e: KeyPermanentlyInvalidatedException) {
                if (attempt == 1) throw e
            }
        }
        error("Unable to encrypt token")
    }

    private fun decryptStringDetailed(encoded: String): DecryptResult {
        val payload = try {
            Base64.decode(encoded, Base64.NO_WRAP)
        } catch (_: IllegalArgumentException) {
            return DecryptResult.PermanentFailure
        }
        if (payload.size <= GCM_IV_LENGTH) return DecryptResult.PermanentFailure
        val iv = payload.copyOfRange(0, GCM_IV_LENGTH)
        val ciphertext = payload.copyOfRange(GCM_IV_LENGTH, payload.size)
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(forceRecreate = false), GCMParameterSpec(128, iv))
            DecryptResult.Ok(String(cipher.doFinal(ciphertext), Charsets.UTF_8))
        } catch (_: AEADBadTagException) {
            DecryptResult.PermanentFailure
        } catch (_: BadPaddingException) {
            DecryptResult.PermanentFailure
        } catch (_: IllegalBlockSizeException) {
            DecryptResult.PermanentFailure
        } catch (_: KeyPermanentlyInvalidatedException) {
            DecryptResult.PermanentFailure
        } catch (_: UnrecoverableKeyException) {
            DecryptResult.PermanentFailure
        } catch (_: IllegalArgumentException) {
            DecryptResult.PermanentFailure
        } catch (_: Throwable) {
            // Transient Android KeyStore daemon / IPC failure: do not erase encrypted token on disk.
            DecryptResult.TransientFailure
        }
    }

    @Synchronized
    private fun getOrCreateKey(forceRecreate: Boolean = false): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (forceRecreate) {
            runCatching { keyStore.deleteEntry(KEY_ALIAS) }
        } else {
            val existing = runCatching { keyStore.getKey(KEY_ALIAS, null) as? SecretKey }.getOrNull()
            if (existing != null) return existing
            if (keyStore.containsAlias(KEY_ALIAS)) {
                runCatching { keyStore.deleteEntry(KEY_ALIAS) }
            }
        }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val PREFS_NAME = "platter_secure_prefs"
        const val KEY_TOKEN_ENC = "oauth_token_enc"
        const val KEY_STATS_JWT_ENC = "stats_jwt_enc"
        const val KEY_STATS_UID = "stats_jwt_uid"
        const val KEY_STATS_EXPIRES_AT = "stats_jwt_expires_at_ms"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "platter_oauth_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_IV_LENGTH = 12
    }
}

class AndroidLocalAudioProvider(context: Context) : LocalAudioProvider {
    private val appContext = context.applicationContext

    override fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, requiredAudioPermission()) == PackageManager.PERMISSION_GRANTED

    override fun scanDeviceAudio(): List<Track> {
        if (!hasPermission()) return emptyList()
        val tracks = mutableListOf<Track>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 10000"
        val sortOrder = "${MediaStore.Audio.Media.DATE_MODIFIED} DESC"
        val albumArtBase = Uri.parse("content://media/external/audio/albumart")

        runCatching {
            appContext.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: continue
                    val rawArtist = cursor.getString(artistCol)?.takeIf {
                        it.isNotBlank() && it != "<unknown>"
                    } ?: "Неизвестный исполнитель"
                    val album = cursor.getString(albumCol)?.takeIf {
                        it.isNotBlank() && it != "<unknown>"
                    }
                    val albumId = cursor.getLong(albumIdCol)
                    val durationMs = cursor.getLong(durCol).coerceAtLeast(0L)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        mediaId,
                    )
                    val artUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        contentUri.toString()
                    } else {
                        ContentUris.withAppendedId(albumArtBase, albumId).toString()
                    }

                    tracks += Track(
                        id = "local_$mediaId",
                        albumId = albumId.toString(),
                        title = title,
                        artists = rawArtist,
                        albumTitle = album,
                        durationMs = durationMs,
                        coverUri = artUri,
                        localUri = contentUri.toString(),
                    )
                }
            }
        }
        return tracks
    }

    companion object {
        fun requiredAudioPermission(): String = if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }
}

/**
 * Loads embedded artwork for MediaStore audio URIs via [ContentResolver.loadThumbnail] on Android 10+
 * instead of the deprecated `content://media/external/audio/albumart` table.
 */
class AndroidLocalAudioCoverFetcher(
    private val appContext: Context,
    private val contentUri: Uri,
    private val options: Options,
) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val w = options.size.width.pxOrElse { 400 }.coerceIn(64, 600)
        val h = options.size.height.pxOrElse { 400 }.coerceIn(64, 600)
        val bitmap = withContext(Dispatchers.IO) {
            val thumb = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    appContext.contentResolver.loadThumbnail(contentUri, AndroidSize(w, h), null)
                }.getOrNull()
            } else {
                null
            }
            thumb ?: run {
                val retriever = android.media.MediaMetadataRetriever()
                try {
                    retriever.setDataSource(appContext, contentUri)
                    val artBytes = retriever.embeddedPicture
                        ?: error("No embedded artwork for $contentUri")
                    val opts = android.graphics.BitmapFactory.Options().apply {
                        inJustDecodeBounds = true
                    }
                    android.graphics.BitmapFactory.decodeByteArray(artBytes, 0, artBytes.size, opts)
                    var sample = 1
                    val reqMax = maxOf(w, h)
                    while (opts.outWidth / (sample * 2) >= reqMax && opts.outHeight / (sample * 2) >= reqMax) {
                        sample *= 2
                    }
                    val decodeOpts = android.graphics.BitmapFactory.Options().apply {
                        inSampleSize = sample
                    }
                    android.graphics.BitmapFactory.decodeByteArray(artBytes, 0, artBytes.size, decodeOpts)
                        ?: error("Failed to decode embedded artwork")
                } finally {
                    runCatching { retriever.release() }
                }
            }
        }
        return ImageFetchResult(
            image = bitmap.asImage(),
            isSampled = true,
            dataSource = DataSource.DISK,
        )
    }

    class Factory(context: Context) : Fetcher.Factory<CoilUri> {
        private val appContext = context.applicationContext

        override fun create(data: CoilUri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
            val raw = data.toString()
            if (!raw.startsWith("content://media/external/audio/media/") &&
                !raw.startsWith("content://media/external_primary/audio/media/")
            ) {
                return null
            }
            return AndroidLocalAudioCoverFetcher(appContext, Uri.parse(raw), options)
        }
    }
}

class AndroidVinylAudioOutput : VinylAudioOutput {
    @Volatile
    private var crackleTrack: AudioTrack? = null

    private var oneShotTrack: AudioTrack? = null
    private var oneShotBufferBytes: Int = 0
    private var oneShotSampleRate: Int = 0

    @Synchronized
    override fun playOneShot(samples: ShortArray, sampleRate: Int, gain: Float) {
        if (samples.isEmpty()) return
        val neededBytes = samples.size * 2
        try {
            var track = oneShotTrack
            if (track == null || oneShotBufferBytes != neededBytes || oneShotSampleRate != sampleRate) {
                track?.let { old ->
                    runCatching { old.stop() }
                    runCatching { old.release() }
                }
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setBufferSizeInBytes(neededBytes)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                oneShotTrack = track
                oneShotBufferBytes = neededBytes
                oneShotSampleRate = sampleRate
            } else {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    runCatching { track.pause() }
                }
                runCatching { track.flush() }
                runCatching { track.reloadStaticData() }
            }
            track.write(samples, 0, samples.size)
            track.setVolume(gain.coerceIn(0f, 1f))
            track.play()
        } catch (_: Throwable) {
            oneShotTrack?.let { old ->
                runCatching { old.stop() }
                runCatching { old.release() }
            }
            oneShotTrack = null
            oneShotBufferBytes = 0
        }
    }

    @Synchronized
    override fun startCrackleLoop(samples: ShortArray, sampleRate: Int, volume: Float) {
        if (crackleTrack != null) return
        var track: AudioTrack? = null
        try {
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(samples.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(samples, 0, samples.size)
            track.setLoopPoints(0, samples.size, -1)
            track.setVolume(volume.coerceIn(0f, 1f))
            track.play()
            crackleTrack = track
            track = null
        } catch (_: Throwable) {
        } finally {
            track?.let {
                runCatching { it.stop() }
                runCatching { it.release() }
            }
        }
    }

    @Synchronized
    override fun updateCrackleVolume(volume: Float) {
        runCatching { crackleTrack?.setVolume(volume.coerceIn(0f, 1f)) }
    }

    @Synchronized
    override fun stopCrackleLoop() {
        crackleTrack?.let { track ->
            runCatching {
                track.stop()
                track.release()
            }
        }
        crackleTrack = null
    }

    override fun openScrubStream(sampleRate: Int): VinylAudioOutput.ScrubStream? {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(1024)

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build().also { it.play() }
        }.getOrNull() ?: return null

        val closed = AtomicBoolean(false)
        val writeLock = Any()
        return object : VinylAudioOutput.ScrubStream {
            override fun writePcm16(samples: ShortArray, count: Int) {
                if (closed.get() || count <= 0) return
                synchronized(writeLock) {
                    if (closed.get()) return
                    runCatching { track.write(samples, 0, count) }
                }
            }

            override fun close() {
                if (!closed.compareAndSet(false, true)) return
                runCatching { track.pause() }
                runCatching { track.flush() }
                synchronized(writeLock) {
                    runCatching { track.stop() }
                    runCatching { track.release() }
                }
            }
        }
    }
}

class AndroidCoverAccentExtractor(context: Context) : CoverAccentExtractor {
    private val appContext = context.applicationContext

    override suspend fun extractColors(coverUrl: String?): Pair<Int?, Int?> =
        extractPalette(coverUrl).let { it.primaryArgb to it.secondaryArgb }

    override suspend fun extractPalette(coverUrl: String?): CoverThemePalette {
        if (coverUrl.isNullOrBlank()) return CoverThemePalette(null, null, null)
        val req = ImageRequest.Builder(appContext)
            .data(coverUrl)
            .size(96)
            .memoryCachePolicy(CachePolicy.READ_ONLY)
            .allowHardware(false)
            .build()
        val result = SingletonImageLoader.get(appContext).execute(req) as? SuccessResult
            ?: return CoverThemePalette(null, null, null)
        val bitmap = result.image.toBitmap()
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return CoverThemePalette(null, null, null)
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        return extractCoverPaletteFromArgbPixels(pixels, w * h)
    }
}

object AndroidMediaHelper {
    fun copyToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun shareText(context: Context, title: String, text: String): Boolean {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(sendIntent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(chooser) }.isSuccess
    }

    fun openExternalUrl(context: Context, url: String) {
        val parsed = runCatching { Uri.parse(url.trim()) }.getOrNull() ?: return
        val scheme = parsed.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return
        val intent = Intent(Intent.ACTION_VIEW, parsed).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun decodeCenteredSquareJpeg(
        resolver: ContentResolver,
        uri: Uri,
        maxSizePx: Int = 800,
    ): ByteArray {
        val decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(resolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val minDim = minOf(info.size.width, info.size.height)
                if (minDim > maxSizePx * 2 && minDim > 0) {
                    val scale = (maxSizePx * 2f) / minDim.toFloat()
                    decoder.setTargetSize(
                        (info.size.width * scale).toInt().coerceAtLeast(1),
                        (info.size.height * scale).toInt().coerceAtLeast(1),
                    )
                }
            }
        } else {
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Unable to read image")
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sampleSize = 1
            val minSide = minOf(bounds.outWidth, bounds.outHeight)
            while (minSide > 0 && minSide / sampleSize > maxSizePx * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                ?: error("Unable to decode image")
        }

        var cropped: Bitmap? = null
        var scaled: Bitmap? = null
        return try {
            val side = minOf(decoded.width, decoded.height).coerceAtLeast(1)
            cropped = Bitmap.createBitmap(
                decoded,
                (decoded.width - side) / 2,
                (decoded.height - side) / 2,
                side,
                side,
            )
            if (cropped != decoded && !decoded.isRecycled) decoded.recycle()

            scaled = if (side > maxSizePx) {
                Bitmap.createScaledBitmap(cropped, maxSizePx, maxSizePx, true).also {
                    if (it != cropped && !cropped.isRecycled) cropped.recycle()
                }
            } else {
                cropped
            }

            ByteArrayOutputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
                out.toByteArray()
            }
        } finally {
            if (scaled != null && !scaled.isRecycled) scaled.recycle()
            if (cropped != null && cropped != scaled && !cropped.isRecycled) cropped.recycle()
            if (!decoded.isRecycled && decoded != cropped && decoded != scaled) decoded.recycle()
        }
    }

    fun decodeCompressedChatJpeg(
        resolver: ContentResolver,
        uri: Uri,
        maxDimPx: Int = 1280,
    ): ByteArray {
        val decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(resolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val maxSide = maxOf(info.size.width, info.size.height)
                if (maxSide > maxDimPx && maxSide > 0) {
                    val scale = maxDimPx.toFloat() / maxSide.toFloat()
                    decoder.setTargetSize(
                        (info.size.width * scale).toInt().coerceAtLeast(1),
                        (info.size.height * scale).toInt().coerceAtLeast(1),
                    )
                }
            }
        } else {
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Unable to read image")
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sampleSize = 1
            val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
            while (maxSide > 0 && maxSide / sampleSize > maxDimPx * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                ?: error("Unable to decode image")
        }

        var scaled: Bitmap? = null
        return try {
            val curMax = maxOf(decoded.width, decoded.height)
            scaled = if (curMax > maxDimPx && curMax > 0) {
                val scale = maxDimPx.toFloat() / curMax.toFloat()
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(1),
                    (decoded.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
            } else {
                decoded
            }
            val out82 = ByteArrayOutputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                out.toByteArray()
            }
            if (out82.size <= 1_200_000) {
                out82
            } else {
                ByteArrayOutputStream().use { out ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 66, out)
                    out.toByteArray()
                }
            }
        } finally {
            if (scaled != null && scaled !== decoded && !scaled.isRecycled) scaled.recycle()
            if (!decoded.isRecycled) decoded.recycle()
        }
    }

    suspend fun shareRecapPoster(
        context: Context,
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
    ) {
        val coverBitmap = if (coverUrl != null) {
            withContext(Dispatchers.IO) {
                withTimeoutOrNull(2500L) {
                    runCatching {
                        val req = ImageRequest.Builder(context)
                            .data(coverUrl)
                            .size(256)
                            .memoryCachePolicy(CachePolicy.DISABLED)
                            .allowHardware(false)
                            .build()
                        val res = SingletonImageLoader.get(context).execute(req) as? SuccessResult
                        res?.image?.toBitmap()
                    }.getOrNull()
                }
            }
        } else {
            null
        }

        val imageUri = withContext(Dispatchers.IO) {
            var bmp: Bitmap? = null
            try {
                runCatching {
                    bmp = renderRecapPosterBitmap(
                        recap = recap,
                        strings = strings,
                        coverBitmap = coverBitmap,
                        bgColor = bgColor,
                        surfaceColor = surfaceColor,
                        surfaceVariantColor = surfaceVariantColor,
                        primaryColor = primaryColor,
                        onPrimaryColor = onPrimaryColor,
                        onSurfaceColor = onSurfaceColor,
                        mutedColor = mutedColor,
                        outlineColor = outlineColor,
                        vinylBodyColor = vinylBodyColor,
                    )
                    val dir = File(context.cacheDir, "recaps").apply { mkdirs() }
                    val outFile = File(dir, "platter_recap_${recap.period.name.lowercase()}.png")
                    FileOutputStream(outFile).use { fos ->
                        bmp!!.compress(Bitmap.CompressFormat.PNG, 96, fos)
                    }
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                }.getOrNull()
            } finally {
                if (bmp != null && !bmp!!.isRecycled) bmp!!.recycle()
                if (coverBitmap != null && !coverBitmap.isRecycled) coverBitmap.recycle()
            }
        }

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            if (imageUri != null) {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, imageUri)
                putExtra(Intent.EXTRA_TEXT, summaryText)
                clipData = ClipData.newRawUri(strings.recapShareChooserTitle, imageUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, summaryText)
            }
        }
        val chooser = Intent.createChooser(sendIntent, strings.recapShareChooserTitle).apply {
            if (imageUri != null) {
                clipData = ClipData.newRawUri(strings.recapShareChooserTitle, imageUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }

    suspend fun savePngImage(
        context: Context,
        fileName: String,
        pngBytes: ByteArray,
    ): String? = withContext(Dispatchers.IO) {
        if (pngBytes.isEmpty()) return@withContext null
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "platter_card.png" }
        val finalName = if (safeName.endsWith(".png", ignoreCase = true)) safeName else "$safeName.png"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val values = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, finalName)
                    put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "${android.os.Environment.DIRECTORY_PICTURES}/Platter")
                    put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching null
                val ok = runCatching {
                    resolver.openOutputStream(uri)?.use { it.write(pngBytes) } ?: error("No stream")
                }.isSuccess
                if (ok) {
                    values.clear()
                    values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    "Pictures/Platter/$finalName"
                } else {
                    resolver.delete(uri, null, null)
                    null
                }
            }.getOrNull()?.let { return@withContext it }
        }
        runCatching {
            val dir = File(context.filesDir, "shared_cards").apply { mkdirs() }
            val out = File(dir, finalName)
            out.writeBytes(pngBytes)
            out.absolutePath
        }.getOrNull()
    }

    suspend fun sharePngImage(
        context: Context,
        fileName: String,
        pngBytes: ByteArray,
        title: String,
        caption: String,
    ): ShareOutcome? {
        if (pngBytes.isEmpty()) return null
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "platter_card.png" }
        val finalName = if (safeName.endsWith(".png", ignoreCase = true)) safeName else "$safeName.png"
        val imageUri = withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(context.cacheDir, "shared_cards").apply { mkdirs() }
                val outFile = File(dir, finalName)
                outFile.writeBytes(pngBytes)
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            }.getOrNull()
        } ?: return null
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, imageUri)
            if (caption.isNotBlank()) putExtra(Intent.EXTRA_TEXT, caption)
            clipData = ClipData.newRawUri(title, imageUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, title).apply {
            clipData = ClipData.newRawUri(title, imageUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (runCatching { context.startActivity(chooser) }.isSuccess) {
            ShareOutcome.OpenedSystemShare
        } else {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun extractCertSha256Set(info: PackageInfo?): Set<String> {
        if (info == null) return emptySet()
        val sigs: Array<Signature>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.let { si ->
                if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
            }
        } else {
            info.signatures
        }
        if (sigs.isNullOrEmpty()) return emptySet()
        val md = MessageDigest.getInstance("SHA-256")
        return sigs.mapTo(HashSet()) { sig ->
            md.reset()
            md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }
    }

    @Suppress("DEPRECATION")
    private fun verifyUpdateApkMatchesApp(context: Context, apkFile: File): Boolean {
        val pm = context.packageManager
        val flag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val installedInfo = runCatching { pm.getPackageInfo(context.packageName, flag) }.getOrNull() ?: return false
        val archiveInfo = runCatching { pm.getPackageArchiveInfo(apkFile.absolutePath, flag) }.getOrNull() ?: return false
        if (archiveInfo.packageName != context.packageName) return false
        val installedCerts = extractCertSha256Set(installedInfo)
        val archiveCerts = extractCertSha256Set(archiveInfo)
        return installedCerts.isNotEmpty() && archiveCerts.any { it in installedCerts }
    }

    fun launchApkInstaller(context: Context, apkFile: File) {
        if (!verifyUpdateApkMatchesApp(context, apkFile)) {
            runCatching { apkFile.delete() }
            throw SecurityException("APK package or signing certificate mismatch")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(settingsIntent) }
            return
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun renderRecapPosterBitmap(
        recap: ListeningRecap,
        strings: PlatterStrings,
        coverBitmap: Bitmap?,
        bgColor: Int,
        surfaceColor: Int,
        surfaceVariantColor: Int,
        primaryColor: Int,
        onPrimaryColor: Int,
        onSurfaceColor: Int,
        mutedColor: Int,
        outlineColor: Int,
        vinylBodyColor: Int,
    ): Bitmap {
        val w = 1080
        val h = 1380
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                w.toFloat(),
                h.toFloat(),
                intArrayOf(bgColor, surfaceColor, bgColor),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        val cardRect = RectF(64f, 64f, w - 64f, h - 64f)
        c.drawRoundRect(cardRect, 48f, 48f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surfaceColor })
        c.drawRoundRect(
            cardRect,
            48f,
            48f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3f
                color = outlineColor
            },
        )

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
            textSize = 30f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = onSurfaceColor
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            textSize = 32f
        }

        c.drawText("PLATTER · ${strings.statsPeriodFull(recap.period).uppercase()}", 118f, 154f, labelPaint)
        c.drawText(strings.localizedPeriodRange(recap.period, recap.periodRangeLabel), 118f, 206f, subPaint)

        val discCx = w - 168f
        val discCy = 166f
        c.drawCircle(discCx, discCy, 54f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = vinylBodyColor })
        c.drawCircle(discCx, discCy, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primaryColor })
        c.drawCircle(discCx, discCy, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surfaceColor })

        c.drawText(strings.formatPlaysCount(recap.totalPlays), 118f, 314f, titlePaint)
        c.drawText(
            strings.formatRecapPosterHeroSub(recap.estimatedMinutes, recap.uniqueTracks, recap.uniqueArtists),
            118f,
            368f,
            subPaint,
        )

        val spotRect = RectF(118f, 420f, w - 118f, 670f)
        c.drawRoundRect(spotRect, 32f, 32f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surfaceVariantColor })
        val coverRect = RectF(146f, 448f, 340f, 642f)
        if (coverBitmap != null) {
            c.save()
            val path = Path().apply { addRoundRect(coverRect, 24f, 24f, Path.Direction.CW) }
            c.clipPath(path)
            c.drawBitmap(coverBitmap, null, coverRect, null)
            c.restore()
        } else {
            c.drawRoundRect(coverRect, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primaryColor })
            val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = onPrimaryColor
                textSize = 72f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.DEFAULT_BOLD
            }
            c.drawText("♪", coverRect.centerX(), coverRect.centerY() + 24f, notePaint)
        }

        val topArtist = recap.topArtists.firstOrNull()
        val topTrack = recap.topTracks.firstOrNull()
        val bodyBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = onSurfaceColor
            textSize = 38f
            typeface = Typeface.DEFAULT_BOLD
        }
        var spotY = 505f
        if (topArtist != null) {
            c.drawText(strings.recapTopArtistLabel, 374f, spotY, labelPaint)
            spotY += 46f
            c.drawText(recapEllipsize(topArtist.name, 22), 374f, spotY, bodyBold)
            spotY += 52f
        }
        if (topTrack != null) {
            c.drawText(recapEllipsize("${strings.recapTopTrackLabel}: ${topTrack.title}", 28), 374f, spotY, subPaint)
        }

        var y = 748f
        c.drawText(strings.recapKeyTracksCaps, 118f, y, labelPaint)
        y += 56f
        recap.topTracks.take(5).forEach { tr ->
            c.drawText("${tr.rank}. ${recapEllipsize("${tr.title} — ${tr.artists}", 36)}", 118f, y, bodyBold.apply { textSize = 33f })
            val countPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = primaryColor
                textSize = 34f
                textAlign = Paint.Align.RIGHT
                typeface = Typeface.DEFAULT_BOLD
            }
            c.drawText("${tr.plays}", (w - 118f), y, countPaint)
            y += 68f
        }

        recap.timeOfDayVibe?.let { vibe ->
            val vibeRect = RectF(118f, h - 220f, w - 118f, h - 116f)
            c.drawRoundRect(vibeRect, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surfaceVariantColor })
            c.drawText(strings.vibeTitle(vibe), 152f, h - 174f, labelPaint)
            c.drawText(recapEllipsize(strings.vibeSubtitle(vibe), 46), 152f, h - 134f, subPaint)
        }

        return bmp
    }
}
