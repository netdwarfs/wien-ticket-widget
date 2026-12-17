package at.wien.ticketwidget.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.MultiFormatWriter
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.File

data class DecodedBarcode(
    val content: String,
    val kind: BarcodeKind,
)

object BarcodeEngine {

    fun encodeMatrix(
        payload: String,
        kind: BarcodeKind,
        sizePx: Int,
    ): BitMatrix? {
        if (payload.isBlank() || kind == BarcodeKind.IMAGE_ONLY) return null
        val format = when (kind) {
            BarcodeKind.AZTEC -> BarcodeFormat.AZTEC
            BarcodeKind.QR_CODE -> BarcodeFormat.QR_CODE
            BarcodeKind.IMAGE_ONLY -> return null
        }
        val hints = mutableMapOf<EncodeHintType, Any>(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.MARGIN to 1,
        )
        if (format == BarcodeFormat.QR_CODE) {
            hints[EncodeHintType.ERROR_CORRECTION] = ErrorCorrectionLevel.M
        }
        return runCatching {
            MultiFormatWriter().encode(payload, format, sizePx, sizePx, hints)
        }.getOrNull()
    }

    fun generateBarcodeBitmap(
        pass: TicketPass,
        sizePx: Int = 420,
    ): Bitmap? {
        if (pass.barcodeKind == BarcodeKind.IMAGE_ONLY && !pass.barcodeImagePath.isNullOrBlank()) {
            loadBitmapFromPath(pass.barcodeImagePath, sizePx)?.let { return it }
        }
        val matrix = encodeMatrix(pass.barcodePayload, pass.barcodeKind, sizePx)
        if (matrix != null) {
            return matrixToBitmap(matrix)
        }
        if (!pass.barcodeImagePath.isNullOrBlank()) {
            return loadBitmapFromPath(pass.barcodeImagePath, sizePx)
        }
        return null
    }

    private fun matrixToBitmap(matrix: BitMatrix): Bitmap {
        val width = matrix.width
        val height = matrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val offset = y * width
            for (x in 0 until width) {
                pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }

    fun loadBitmapFromPath(path: String, maxSizePx: Int = 512): Bitmap? {
        val file = File(path)
        if (!file.exists()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxSizePx * 2 ||
                bounds.outHeight / sampleSize > maxSizePx * 2
            ) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeFile(path, opts)
        }.getOrNull()
    }

    /**
     * Attempts to detect a QR or Aztec code from an imported screenshot (e.g., from WienMobil or ÖBB).
     * Tries the full image and a center-cropped region at normalized dimensions for high reliability.
     */
    fun decodeBarcodeFromBitmap(source: Bitmap): DecodedBarcode? {
        val candidates = buildList {
            add(scaleDownIfNeeded(source, 1200))
            // Center square crop often isolates the barcode on mobile ticket screenshots
            val minSide = minOf(source.width, source.height)
            if (source.height > source.width) {
                val top = ((source.height - minSide) * 0.42f).toInt().coerceAtLeast(0)
                val cropH = minSide.coerceAtMost(source.height - top)
                if (cropH > 100) {
                    add(scaleDownIfNeeded(Bitmap.createBitmap(source, 0, top, source.width, cropH), 900))
                }
            }
        }

        val hints = mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.POSSIBLE_FORMATS to listOf(
                BarcodeFormat.AZTEC,
                BarcodeFormat.QR_CODE,
                BarcodeFormat.DATA_MATRIX,
                BarcodeFormat.PDF_417,
            ),
        )
        val reader = MultiFormatReader().apply { setHints(hints) }

        for (candidate in candidates) {
            val decoded = runCatching {
                val w = candidate.width
                val h = candidate.height
                val pixels = IntArray(w * h)
                candidate.getPixels(pixels, 0, w, 0, 0, w, h)
                val luminance = RGBLuminanceSource(w, h, pixels)
                val binary = BinaryBitmap(HybridBinarizer(luminance))
                reader.decodeWithState(binary)
            }.getOrNull()

            if (decoded != null && !decoded.text.isNullOrBlank()) {
                val kind = when (decoded.barcodeFormat) {
                    BarcodeFormat.AZTEC -> BarcodeKind.AZTEC
                    else -> BarcodeKind.QR_CODE
                }
                return DecodedBarcode(content = decoded.text, kind = kind)
            }
        }
        return null
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / longest.toFloat()
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1),
            true,
        )
    }
}
