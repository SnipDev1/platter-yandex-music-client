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
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.platter.music.platform.AndroidLocalAudioProvider
import com.platter.music.platform.AndroidMediaHelper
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
        app.requestAudioPermissionCallback = { onResult ->
            pendingPermissionCallback = onResult
            audioPermissionLauncher.launch(AndroidLocalAudioProvider.requiredAudioPermission())
        }
        app.pickCoverImageCallback = { onResult ->
            pendingCoverCallback = onResult
            coverPickerLauncher.launch("image/*")
        }
        handleRoomIntent(app, intent)

        setContent {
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

    override fun onResume() {
        super.onResume()
        applyPreferredHighRefreshRate()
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
        app.requestAudioPermissionCallback = null
        app.pickCoverImageCallback = null
        unregisterDisplayListener?.invoke()
        unregisterDisplayListener = null
        super.onDestroy()
    }
}
