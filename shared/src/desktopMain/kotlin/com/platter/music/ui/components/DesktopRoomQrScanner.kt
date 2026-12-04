package com.platter.music.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.platter.music.playback.RoomSyncRules
import com.platter.music.ui.theme.LocalPlatterStrings
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Image
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.image.BufferedImage
import java.io.File
import java.io.FilenameFilter
import javax.imageio.ImageIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
actual fun RoomQrScanDialog(
    onDecoded: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalPlatterStrings.current
    val colorScheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(strings.roomScanQrAction, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = strings.roomQrDesktopHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = {
                        errorMsg = null
                        scope.launch {
                            val raw = withContext(Dispatchers.IO) { readQrFromSystemClipboard() }
                            val parsed = raw?.let { RoomSyncRules.parseRoomCodeInput(it) }
                            if (parsed != null) {
                                onDecoded(parsed)
                            } else {
                                errorMsg = strings.roomQrNotRecognizedMsg
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(strings.roomQrPasteClipboardAction, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = {
                        errorMsg = null
                        scope.launch {
                            val raw = withContext(Dispatchers.IO) { pickImageAndDecodeQr() }
                            val parsed = raw?.let { RoomSyncRules.parseRoomCodeInput(it) }
                            if (parsed != null) {
                                onDecoded(parsed)
                            } else if (raw != null || errorMsg == null) {
                                // Only show error if a file was picked and failed, or keep clean on cancel
                                if (raw != null) errorMsg = strings.roomQrNotRecognizedMsg
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(strings.roomQrPickImageAction, fontWeight = FontWeight.SemiBold)
                }
                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg.orEmpty(),
                        color = colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        },
    )
}

private fun decodeBufferedImage(img: BufferedImage): String? {
    val w = img.width
    val h = img.height
    if (w <= 0 || h <= 0) return null
    val pixels = IntArray(w * h)
    img.getRGB(0, 0, w, h, pixels, 0, w)
    return RoomQrCodec.decodeFromArgb(w, h, pixels)
}

private fun readQrFromSystemClipboard(): String? = runCatching {
    val clipboard = Toolkit.getDefaultToolkit().systemClipboard
    val contents = clipboard.getContents(null) ?: return null
    if (contents.isDataFlavorSupported(DataFlavor.imageFlavor)) {
        val awtImg = contents.getTransferData(DataFlavor.imageFlavor) as? Image
        if (awtImg != null) {
            val w = awtImg.getWidth(null)
            val h = awtImg.getHeight(null)
            if (w > 0 && h > 0) {
                val buf = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
                val g = buf.createGraphics()
                try {
                    g.drawImage(awtImg, 0, 0, null)
                } finally {
                    g.dispose()
                }
                decodeBufferedImage(buf)?.let { return it }
            }
        }
    }
    if (contents.isDataFlavorSupported(DataFlavor.stringFlavor)) {
        val str = contents.getTransferData(DataFlavor.stringFlavor) as? String
        if (!str.isNullOrBlank()) return str.trim()
    }
    null
}.getOrNull()

private fun pickImageAndDecodeQr(): String? {
    val dialog = FileDialog(null as Frame?, "QR Code", FileDialog.LOAD)
    dialog.filenameFilter = FilenameFilter { _, name ->
        val lower = name.lowercase()
        lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".webp") || lower.endsWith(".bmp")
    }
    dialog.isVisible = true
    val file = dialog.file ?: return null
    val selected = File(dialog.directory ?: ".", file)
    if (!selected.isFile) return ""
    return runCatching {
        val img = ImageIO.read(selected) ?: return@runCatching ""
        decodeBufferedImage(img).orEmpty()
    }.getOrDefault("")
}
