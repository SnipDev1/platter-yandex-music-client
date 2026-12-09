package com.platter.music.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter

data class QrMatrix(
    val size: Int,
    val darkBits: BooleanArray,
)

object RoomQrCodec {
    private val decodeHints = mapOf(
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.CHARACTER_SET to "UTF-8",
    )
    private val decodeReader = ThreadLocal.withInitial { QRCodeReader() }

    fun encode(content: String): QrMatrix? {
        if (content.isBlank()) return null
        return runCatching {
            val matrix = QRCodeWriter().encode(
                content,
                BarcodeFormat.QR_CODE,
                0,
                0,
                mapOf(
                    EncodeHintType.MARGIN to 2,
                    EncodeHintType.CHARACTER_SET to "UTF-8",
                ),
            )
            val w = matrix.width
            val h = matrix.height
            if (w <= 0 || w != h) return@runCatching null
            val bits = BooleanArray(w * h)
            for (y in 0 until h) {
                val rowOff = y * w
                for (x in 0 until w) {
                    bits[rowOff + x] = matrix.get(x, y)
                }
            }
            QrMatrix(size = w, darkBits = bits)
        }.getOrNull()
    }

    fun decodeFromArgb(width: Int, height: Int, argbPixels: IntArray): String? {
        if (width <= 0 || height <= 0 || argbPixels.size < width * height) return null
        return decodeSource(RGBLuminanceSource(width, height, argbPixels))
    }

    fun decodeFromYPlane(width: Int, height: Int, yBytes: ByteArray): String? {
        if (width <= 0 || height <= 0 || yBytes.size < width * height) return null
        return decodeSource(
            PlanarYUVLuminanceSource(yBytes, width, height, 0, 0, width, height, false),
        )
    }

    private fun decodeSource(source: LuminanceSource): String? {
        val reader = decodeReader.get() ?: QRCodeReader()
        try {
            reader.reset()
            runCatching { reader.decode(BinaryBitmap(HybridBinarizer(source)), decodeHints).text }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?.let { return it.trim() }

            reader.reset()
            runCatching { reader.decode(BinaryBitmap(GlobalHistogramBinarizer(source)), decodeHints).text }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?.let { return it.trim() }

            val inv = runCatching { source.invert() }.getOrNull()
            if (inv != null) {
                reader.reset()
                runCatching { reader.decode(BinaryBitmap(HybridBinarizer(inv)), decodeHints).text }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?.let { return it.trim() }
            }
            return null
        } finally {
            reader.reset()
        }
    }
}

@Composable
fun RoomQrCodeCanvas(
    content: String,
    modifier: Modifier = Modifier,
) {
    val qr = remember(content) { RoomQrCodec.encode(content) }
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(Color.White)
            .border(1.dp, Color.Black.copy(alpha = 0.08f), shape)
            .padding(14.dp),
    ) {
        if (qr != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val count = qr.size
                val cell = minOf(size.width, size.height) / count.toFloat()
                val startX = (size.width - cell * count) / 2f
                val startY = (size.height - cell * count) / 2f
                for (y in 0 until count) {
                    val rowOff = y * count
                    for (x in 0 until count) {
                        if (qr.darkBits[rowOff + x]) {
                            drawRect(
                                color = Color(0xFF111318),
                                topLeft = Offset(startX + x * cell, startY + y * cell),
                                size = Size(cell + 0.35f, cell + 0.35f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
expect fun RoomQrScanDialog(
    onDecoded: (String) -> Unit,
    onDismiss: () -> Unit,
)
