package com.platter.music

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.platter.music.platform.AndroidLocalAudioProvider
import com.platter.music.platform.AndroidMediaHelper
import com.platter.music.platform.LocalPlatterAnimationsActive
import com.platter.music.ui.PlatterAppScreen
import com.platter.music.ui.theme.applyPreferredHighRefreshRate
import com.platter.music.ui.theme.registerHighRefreshDisplayListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

class MainActivity : ComponentActivity() {
    private var pendingPermissionCallback: ((Boolean) -> Unit)? = null
    private var pendingCoverCallback: ((Result<ByteArray>?) -> Unit)? = null
    private var pendingImagePreserveAspect: Boolean = false
    private var countedAsStarted: Boolean = false

    private val notifLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val cb = pendingPermissionCallback
        pendingPermissionCallback = null
        cb?.invoke(granted)
    }

    private val coverPickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        val cb = pendingCoverCallback
        val preserveAspect = pendingImagePreserveAspect
        pendingCoverCallback = null
        pendingImagePreserveAspect = false
        if (cb == null) return@registerForActivityResult
        if (uri == null) {
            cb(null)
            return@registerForActivityResult
        }
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    if (preserveAspect) {
                        AndroidMediaHelper.decodeCompressedChatJpeg(contentResolver, uri)
                    } else {
                        AndroidMediaHelper.decodeCenteredSquareJpeg(contentResolver, uri)
                    }
                }
            }
            cb(result)
        }
    }

    private var unregisterDisplayListener: (() -> Unit)? = null
    private var isResumedState by mutableStateOf(true)
    private var animationsEnabledState by mutableStateOf(true)
    private var registeredAudioPermCallback: (((Boolean) -> Unit) -> Unit)? = null
    private var registeredCoverCallback: (((Result<ByteArray>?) -> Unit) -> Unit)? = null
    private var registeredChatImageCallback: (((Result<ByteArray>?) -> Unit) -> Unit)? = null

    private fun isAnimatorEnabled(): Boolean = runCatching {
        Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }.getOrDefault(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        applyPreferredHighRefreshRate()
        animationsEnabledState = isAnimatorEnabled()
        unregisterDisplayListener = registerHighRefreshDisplayListener()

        val app = application as PlatterApp
        val audioCb: ((Boolean) -> Unit) -> Unit = { onResult ->
            pendingPermissionCallback = onResult
            audioPermissionLauncher.launch(AndroidLocalAudioProvider.requiredAudioPermission())
        }
        val coverCb: ((Result<ByteArray>?) -> Unit) -> Unit = { onResult ->
            pendingCoverCallback = onResult
            pendingImagePreserveAspect = false
            coverPickerLauncher.launch("image/*")
        }
        val chatImgCb: ((Result<ByteArray>?) -> Unit) -> Unit = { onResult ->
            pendingCoverCallback = onResult
            pendingImagePreserveAspect = true
            coverPickerLauncher.launch("image/*")
        }
        registeredAudioPermCallback = audioCb
        registeredCoverCallback = coverCb
        registeredChatImageCallback = chatImgCb
        app.requestAudioPermissionCallback = audioCb
        app.pickCoverImageCallback = coverCb
        app.pickChatImageCallback = chatImgCb
        if (savedInstanceState == null && (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) {
            handleRoomIntent(app, intent)
        }

        setContent {
            var requestedNotifPermission by rememberSaveable { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                app.playbackController.state
                    .map { it.isPlaying || app.repository.hasToken() }
                    .distinctUntilChanged()
                    .collect { shouldPrompt ->
                        if (shouldPrompt && !requestedNotifPermission) {
                            requestedNotifPermission = true
                            if (Build.VERSION.SDK_INT >= 33 &&
                                ContextCompat.checkSelfPermission(
                                    this@MainActivity,
                                    Manifest.permission.POST_NOTIFICATIONS,
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    }
            }
            CompositionLocalProvider(LocalPlatterAnimationsActive provides (isResumedState && animationsEnabledState)) {
                PlatterAppScreen(
                    container = app.container,
                    onEffectiveDarkChanged = { effectiveBarsDark ->
                        val style = if (effectiveBarsDark) {
                            SystemBarStyle.dark(Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(Color.TRANSPARENT, Color.argb(0x80, 0x1B, 0x1B, 0x1B))
                        }
                        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                    },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (!countedAsStarted) {
            countedAsStarted = true
            startedActivities.incrementAndGet()
        }
        (application as PlatterApp).playbackController.setAppInForeground(true)
    }

    override fun onResume() {
        super.onResume()
        isResumedState = true
        animationsEnabledState = isAnimatorEnabled()
        (application as PlatterApp).playbackController.setAppInForeground(true)
        applyPreferredHighRefreshRate()
    }

    override fun onPause() {
        isResumedState = false
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleRoomIntent(application as PlatterApp, intent)
    }

    private fun handleRoomIntent(app: PlatterApp, intent: Intent?) {
        val raw = intent?.dataString
            ?: intent?.getStringExtra("deep_link")
            ?: intent?.getStringExtra(Intent.EXTRA_TEXT)
            ?: return
        app.playbackController.queuePendingExternalLink(raw)
    }

    override fun onStop() {
        val controller = (application as PlatterApp).playbackController
        val remainingStarted = if (countedAsStarted) {
            countedAsStarted = false
            startedActivities.decrementAndGet().coerceAtLeast(0)
        } else {
            startedActivities.get()
        }
        if (remainingStarted == 0) {
            controller.setAppInForeground(false)
        }
        controller.persistLocalSnapshotNow()
        super.onStop()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyPreferredHighRefreshRate()
        }
    }

    override fun onDestroy() {
        val app = application as PlatterApp
        if (app.requestAudioPermissionCallback === registeredAudioPermCallback) {
            app.requestAudioPermissionCallback = null
        }
        if (app.pickCoverImageCallback === registeredCoverCallback) {
            app.pickCoverImageCallback = null
        }
        if (app.pickChatImageCallback === registeredChatImageCallback) {
            app.pickChatImageCallback = null
        }
        unregisterDisplayListener?.invoke()
        unregisterDisplayListener = null
        super.onDestroy()
    }

    private companion object {
        val startedActivities = AtomicInteger(0)
    }
}
