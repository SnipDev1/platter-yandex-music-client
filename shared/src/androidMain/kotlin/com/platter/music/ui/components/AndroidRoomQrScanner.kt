package com.platter.music.ui.components

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.platter.music.playback.RoomSyncRules
import com.platter.music.ui.theme.LocalPlatterStrings
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
actual fun RoomQrScanDialog(
    onDecoded: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val strings = LocalPlatterStrings.current
    val colorScheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val latestOnDecoded by rememberUpdatedState(onDecoded)

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var scanError by remember { mutableStateOf<String?>(null) }
    var handled by remember { mutableStateOf(false) }
    var deniedPermanently by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            deniedPermanently = false
        } else {
            val activity = context as? Activity
            deniedPermanently = activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
        }
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val decoded = withContext(Dispatchers.IO) { decodeQrFromContentUri(context.contentResolver, uri) }
            val valid = decoded?.let { RoomSyncRules.parseRoomCodeInput(it) }
            if (valid != null) {
                handled = true
                latestOnDecoded(valid)
            } else {
                scanError = strings.roomQrNotRecognizedMsg
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            if (hasCameraPermission) {
                val previewView = remember {
                    PreviewView(context).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                }
                val handledRef = remember { java.util.concurrent.atomic.AtomicBoolean(false) }

                DisposableEffect(previewView, lifecycleOwner) {
                    val analysisExecutor = Executors.newSingleThreadExecutor()
                    var disposed = false
                    val providerFuture = ProcessCameraProvider.getInstance(context)
                    var cameraProviderRef: ProcessCameraProvider? = null
                    val listener = Runnable {
                        val provider = runCatching { providerFuture.get() }.getOrNull() ?: return@Runnable
                        if (disposed) {
                            runCatching { provider.unbindAll() }
                            return@Runnable
                        }
                        cameraProviderRef = provider
                        val preview = Preview.Builder().build().apply {
                            surfaceProvider = previewView.surfaceProvider
                        }
                        val analysisScratch = QrFrameScratch()
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .apply {
                                setAnalyzer(analysisExecutor) { proxy ->
                                    analyzeCameraFrame(proxy, analysisScratch)?.let { text ->
                                        val valid = RoomSyncRules.parseRoomCodeInput(text)
                                        if (valid != null && handledRef.compareAndSet(false, true)) {
                                            ContextCompat.getMainExecutor(context).execute {
                                                latestOnDecoded(valid)
                                            }
                                        }
                                    }
                                }
                            }
                        runCatching {
                            provider.unbindAll()
                            provider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                analysis,
                            )
                        }
                    }
                    providerFuture.addListener(listener, ContextCompat.getMainExecutor(context))
                    onDispose {
                        disposed = true
                        runCatching { cameraProviderRef?.unbindAll() }
                        analysisExecutor.shutdown()
                    }
                }

                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize(),
                )

                // Viewfinder framing box
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(236.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .border(2.5.dp, colorScheme.primary, RoundedCornerShape(24.dp)),
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colorScheme.surface,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(40.dp),
                        )
                        Text(
                            text = strings.roomQrCameraPermissionMsg,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                        Button(
                            onClick = {
                                if (deniedPermanently) {
                                    val intent = Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.fromParts("package", context.packageName, null),
                                    )
                                    runCatching { context.startActivity(intent) }
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = if (deniedPermanently) strings.settingsTitle else strings.roomQrAllowCameraAction,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            // Top close bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.55f),
                ) {
                    Text(
                        text = strings.roomScanQrAction,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = strings.close,
                        tint = Color.White,
                    )
                }
            }

            // Bottom hint + gallery fallback
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (hasCameraPermission) {
                    Text(
                        text = strings.roomQrScannerHint,
                        color = Color.White.copy(alpha = 0.9f),
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                    )
                }
                if (!scanError.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colorScheme.errorContainer,
                    ) {
                        Text(
                            text = scanError.orEmpty(),
                            color = colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        scanError = null
                        galleryPickerLauncher.launch("image/*")
                    },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(strings.roomQrPickImageAction, color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private class QrFrameScratch {
    var yBytes = ByteArray(0)
    var rowBuf = ByteArray(0)
}

private fun analyzeCameraFrame(proxy: ImageProxy, scratch: QrFrameScratch): String? {
    try {
        val w = proxy.width
        val h = proxy.height
        val plane = proxy.planes.firstOrNull() ?: return null
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val buf = plane.buffer
        val needed = w * h
        val yBytes = if (scratch.yBytes.size >= needed) {
            scratch.yBytes
        } else {
            ByteArray(needed).also { scratch.yBytes = it }
        }
        if (pixelStride == 1 && rowStride == w && buf.remaining() >= needed) {
            buf.get(yBytes, 0, needed)
        } else {
            val rowBuf = if (scratch.rowBuf.size >= rowStride) {
                scratch.rowBuf
            } else {
                ByteArray(rowStride).also { scratch.rowBuf = it }
            }
            for (y in 0 until h) {
                val len = minOf(buf.remaining(), rowStride)
                if (len <= 0) break
                buf.get(rowBuf, 0, len)
                if (pixelStride == 1) {
                    System.arraycopy(rowBuf, 0, yBytes, y * w, minOf(w, len))
                } else {
                    var x = 0
                    while (x < w && x * pixelStride < len) {
                        yBytes[y * w + x] = rowBuf[x * pixelStride]
                        x++
                    }
                }
            }
        }
        return RoomQrCodec.decodeFromYPlane(w, h, yBytes)
    } finally {
        proxy.close()
    }
}

private fun decodeQrFromContentUri(
    resolver: android.content.ContentResolver,
    uri: Uri,
): String? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
    var sampleSize = 1
    while (maxDim / sampleSize > 1600) sampleSize *= 2

    val opts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        ?: return@runCatching null
    try {
        val pixels = IntArray(bmp.width * bmp.height)
        bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        RoomQrCodec.decodeFromArgb(bmp.width, bmp.height, pixels)
    } finally {
        bmp.recycle()
    }
}.getOrNull()
