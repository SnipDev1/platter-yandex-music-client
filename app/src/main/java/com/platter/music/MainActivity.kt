package com.platter.music

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var pendingPermissionCallback: ((Boolean) -> Unit)? = null
    private var pendingCoverCallback: ((Result<ByteArray>?) -> Unit)? = null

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
        pendingCoverCallback = null
        if (cb == null) return@registerForActivityResult
        if (uri == null) {
            cb(null)
            return@registerForActivityResult
        }
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    AndroidMediaHelper.decodeCenteredSquareJpeg(contentResolver, uri)
                }
            }
            cb(result)
        }
    }

    private var unregisterDisplayListener: (() -> Unit)? = null
    private var isResumedState by mutableStateOf(true)
    private var registeredAudioPermCallback: (((Boolean) -> Unit) -> Unit)? = null
    private var registeredCoverCallback: (((Result<ByteArray>?) -> Unit) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        applyPreferredHighRefreshRate()
        unregisterDisplayListener = registerHighRefreshDisplayListener()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val app = application as PlatterApp
        val audioCb: ((Boolean) -> Unit) -> Unit = { onResult ->
            pendingPermissionCallback = onResult
            audioPermissionLauncher.launch(AndroidLocalAudioProvider.requiredAudioPermission())
        }
        val coverCb: ((Result<ByteArray>?) -> Unit) -> Unit = { onResult ->
            pendingCoverCallback = onResult
            coverPickerLauncher.launch("image/*")
        }
        registeredAudioPermCallback = audioCb
        registeredCoverCallback = coverCb
        app.requestAudioPermissionCallback = audioCb
        app.pickCoverImageCallback = coverCb
        handleRoomIntent(app, intent)

        setContent {
            CompositionLocalProvider(LocalPlatterAnimationsActive provides isResumedState) {
                PlatterAppScreen(
                    container = app.container,
                    onEffectiveDarkChanged = { effectiveBarsDark ->
                        val style = if (effectiveBarsDark) {
                            SystemBarStyle.dark(Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                        }
                        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        isResumedState = true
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
            ?: intent?.getStringExtra(Intent.EXTRA_TEXT)
            ?: return
        app.playbackController.queuePendingExternalLink(raw)
    }

    override fun onStop() {
        (application as PlatterApp).playbackController.persistLocalSnapshotNow()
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
        unregisterDisplayListener?.invoke()
        unregisterDisplayListener = null
        super.onDestroy()
    }
}
